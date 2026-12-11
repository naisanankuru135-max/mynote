package com.mynote.app.data

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import com.k2fsa.sherpa.onnx.FeatureConfig
import com.k2fsa.sherpa.onnx.OfflineModelConfig
import com.k2fsa.sherpa.onnx.OfflineRecognizer
import com.k2fsa.sherpa.onnx.OfflineRecognizerConfig
import com.k2fsa.sherpa.onnx.OfflineTransducerModelConfig
import com.k2fsa.sherpa.onnx.SileroVadModelConfig
import com.k2fsa.sherpa.onnx.Vad
import com.k2fsa.sherpa.onnx.VadModelConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.ByteOrder
import java.util.Locale

data class KanariaTranscriptSegment(
  val startMs: Long,
  val text: String,
)

data class KanariaTranscriptResult(
  val timestampedText: String,
  val plainText: String,
  val segments: List<KanariaTranscriptSegment>,
  val elapsedMs: Long,
)

/**
 * 100% offline Japanese ASR powered by Parakeet Kanaria v1.0 (INT8 RNN-T) + Silero VAD
 * via `sherpa-onnx` Android JNI.
 */
object KanariaOfflineTranscriber {

  const val TARGET_SAMPLE_RATE = 16_000
  const val VAD_WINDOW_SIZE = 512
  const val MIN_UTTERANCE_SAMPLES = 1_600 // 0.10s (>= Kanaria's 0.09s lower bound)
  const val MAX_UTTERANCE_SAMPLES = 480_000 // 30.0s (safely within Kanaria's 60s upper bound)

  private data class RecognizerCacheKey(
    val encoderPath: String,
    val encoderLastModified: Long,
    val useBeamSearch: Boolean,
  )

  private val recognizerLock = Any()
  private var cachedKey: RecognizerCacheKey? = null
  private var cachedRecognizer: OfflineRecognizer? = null

  fun releaseCache() {
    synchronized(recognizerLock) {
      runCatching { cachedRecognizer?.release() }
      cachedRecognizer = null
      cachedKey = null
    }
  }

  internal fun formatTimestampMmSs(ms: Long): String {
    val totalSec = (ms.coerceAtLeast(0L) / 1000L)
    val mins = totalSec / 60L
    val secs = totalSec % 60L
    return String.format(Locale.US, "%02d:%02d", mins, secs)
  }

  internal fun resampleTo16kMono(
    pcm16: ShortArray,
    sourceSampleRate: Int,
    channels: Int,
  ): FloatArray {
    if (pcm16.isEmpty() || sourceSampleRate <= 0) return FloatArray(0)
    val ch = channels.coerceAtLeast(1)
    val frameCount = pcm16.size / ch
    if (frameCount <= 0) return FloatArray(0)

    val mono = FloatArray(frameCount)
    if (ch == 1) {
      for (i in 0 until frameCount) {
        mono[i] = pcm16[i] / 32768f
      }
    } else {
      for (f in 0 until frameCount) {
        var sum = 0f
        val base = f * ch
        for (c in 0 until ch) {
          sum += pcm16[base + c] / 32768f
        }
        mono[f] = sum / ch
      }
    }

    if (sourceSampleRate == TARGET_SAMPLE_RATE) return mono

    val ratio = sourceSampleRate.toDouble() / TARGET_SAMPLE_RATE.toDouble()
    val outLen = ((frameCount.toDouble() * TARGET_SAMPLE_RATE) / sourceSampleRate).toInt().coerceAtLeast(1)
    val resampled = FloatArray(outLen)
    for (i in 0 until outLen) {
      val srcPos = i * ratio
      val idx0 = srcPos.toInt().coerceIn(0, frameCount - 1)
      val idx1 = (idx0 + 1).coerceAtMost(frameCount - 1)
      val frac = (srcPos - idx0).toFloat()
      resampled[i] = mono[idx0] * (1f - frac) + mono[idx1] * frac
    }
    return resampled
  }

  internal fun enforceKanariaSegmentBounds(
    samples: FloatArray,
    sampleRate: Int = TARGET_SAMPLE_RATE,
  ): List<FloatArray> {
    if (samples.size < MIN_UTTERANCE_SAMPLES) return emptyList()
    if (samples.size <= MAX_UTTERANCE_SAMPLES) return listOf(samples)
    val chunks = mutableListOf<FloatArray>()
    var offset = 0
    while (offset < samples.size) {
      val end = (offset + MAX_UTTERANCE_SAMPLES).coerceAtMost(samples.size)
      val slice = samples.copyOfRange(offset, end)
      if (slice.size >= MIN_UTTERANCE_SAMPLES) {
        chunks.add(slice)
      }
      offset = end
    }
    return chunks
  }

  internal fun normalizeTokenText(raw: String): String =
    raw.replace("\u2581", " ").replace(Regex("\\s+"), " ").trim()

  private fun getOrCreateRecognizer(
    paths: KanariaModelPaths,
    useBeamSearch: Boolean,
  ): OfflineRecognizer {
    val desiredKey = RecognizerCacheKey(
      encoderPath = paths.encoder.absolutePath,
      encoderLastModified = paths.encoder.lastModified(),
      useBeamSearch = useBeamSearch,
    )
    synchronized(recognizerLock) {
      val existing = cachedRecognizer
      if (existing != null && cachedKey == desiredKey) {
        return existing
      }
      runCatching { existing?.release() }
      cachedRecognizer = null
      cachedKey = null

      val numThreads = Runtime.getRuntime().availableProcessors().coerceIn(2, 4)
      val config = OfflineRecognizerConfig(
        featConfig = FeatureConfig(
          sampleRate = TARGET_SAMPLE_RATE,
          featureDim = 80,
          dither = 0.0f,
        ),
        modelConfig = OfflineModelConfig(
          transducer = OfflineTransducerModelConfig(
            encoder = paths.encoder.absolutePath,
            decoder = paths.decoder.absolutePath,
            joiner = paths.joiner.absolutePath,
          ),
          numThreads = numThreads,
          debug = false,
          provider = "cpu",
          tokens = paths.tokens.absolutePath,
        ),
        decodingMethod = if (useBeamSearch) "modified_beam_search" else "greedy_search",
        maxActivePaths = 4,
      )
      val created = OfflineRecognizer(assetManager = null, config = config)
      cachedRecognizer = created
      cachedKey = desiredKey
      return created
    }
  }

  fun decodeSingleUtterance(
    context: Context,
    samples16kMono: FloatArray,
    useBeamSearch: Boolean = false,
  ): String {
    val paths = KanariaModelManager.getInstalledPaths(context) ?: return ""
    val bounded = enforceKanariaSegmentBounds(samples16kMono)
    if (bounded.isEmpty()) return ""
    val recognizer = getOrCreateRecognizer(paths, useBeamSearch = useBeamSearch)
    val sb = StringBuilder()
    for (slice in bounded) {
      recognizer.createStream().use { stream ->
        stream.acceptWaveform(slice, TARGET_SAMPLE_RATE)
        recognizer.decode(stream)
        val txt = normalizeTokenText(recognizer.getResult(stream).text)
        if (txt.isNotBlank()) {
          if (sb.isNotEmpty()) sb.append(' ')
          sb.append(txt)
        }
      }
    }
    return sb.toString()
  }

  suspend fun transcribeAudioFile(
    context: Context,
    audioFile: File,
    useBeamSearch: Boolean = true,
    onProgress: (fraction: Float, partialTranscript: String) -> Unit = { _, _ -> },
  ): Result<KanariaTranscriptResult> = withContext(Dispatchers.IO) {
    val startMs = System.currentTimeMillis()
    val paths = KanariaModelManager.getInstalledPaths(context)
      ?: return@withContext Result.failure(
        IllegalStateException("Kanaria v1.0 音声認識モデルが未ダウンロードです。設定または音声パネルからダウンロードしてください。"),
      )
    if (!audioFile.exists() || audioFile.length() <= 0L) {
      return@withContext Result.failure(IllegalArgumentException("音声ファイルが見つかりません: ${audioFile.name}"))
    }

    var vad: Vad? = null
    try {
      val recognizer = getOrCreateRecognizer(paths, useBeamSearch = useBeamSearch)
      val vadConfig = VadModelConfig(
        sileroVadModelConfig = SileroVadModelConfig(
          model = paths.vad.absolutePath,
          threshold = 0.5f,
          minSilenceDuration = 0.5f,
          minSpeechDuration = 0.25f,
          windowSize = VAD_WINDOW_SIZE,
          maxSpeechDuration = 25.0f,
        ),
        sampleRate = TARGET_SAMPLE_RATE,
        numThreads = 1,
        provider = "cpu",
        debug = false,
      )
      vad = Vad(assetManager = null, config = vadConfig)

      val segments = mutableListOf<KanariaTranscriptSegment>()
      val pendingWindow = FloatArray(VAD_WINDOW_SIZE)
      var pendingCount = 0
      val fallbackTail = ArrayList<Float>(TARGET_SAMPLE_RATE * 10)

      fun drainReadyVadSegments(activeVad: Vad) {
        while (!activeVad.empty()) {
          val speechSeg = activeVad.front()
          activeVad.pop()
          val segStartMs = (speechSeg.start * 1000L) / TARGET_SAMPLE_RATE
          val slices = enforceKanariaSegmentBounds(speechSeg.samples)
          var sliceOffsetSamples = 0L
          for (slice in slices) {
            recognizer.createStream().use { stream ->
              stream.acceptWaveform(slice, TARGET_SAMPLE_RATE)
              recognizer.decode(stream)
              val text = normalizeTokenText(recognizer.getResult(stream).text)
              if (text.isNotBlank()) {
                val sliceStartMs = segStartMs + (sliceOffsetSamples * 1000L) / TARGET_SAMPLE_RATE
                segments.add(KanariaTranscriptSegment(sliceStartMs, text))
              }
            }
            sliceOffsetSamples += slice.size
          }
        }
      }

      val activeVad = checkNotNull(vad)
      decodeAudioFileStreaming16kMono(audioFile) { chunk, progressFraction ->
        if (fallbackTail.size < MAX_UTTERANCE_SAMPLES) {
          val remain = MAX_UTTERANCE_SAMPLES - fallbackTail.size
          val take = chunk.size.coerceAtMost(remain)
          for (i in 0 until take) fallbackTail.add(chunk[i])
        }
        var idx = 0
        while (idx < chunk.size) {
          val needed = VAD_WINDOW_SIZE - pendingCount
          val copyCount = minOf(needed, chunk.size - idx)
          System.arraycopy(chunk, idx, pendingWindow, pendingCount, copyCount)
          pendingCount += copyCount
          idx += copyCount
          if (pendingCount == VAD_WINDOW_SIZE) {
            activeVad.acceptWaveform(pendingWindow)
            pendingCount = 0
            drainReadyVadSegments(activeVad)
          }
        }
        onProgress(
          (progressFraction * 0.92f).coerceIn(0f, 0.92f),
          segments.joinToString("\n") { "[${formatTimestampMmSs(it.startMs)}] ${it.text}" },
        )
      }

      if (pendingCount > 0) {
        val padded = FloatArray(VAD_WINDOW_SIZE)
        System.arraycopy(pendingWindow, 0, padded, 0, pendingCount)
        activeVad.acceptWaveform(padded)
      }
      activeVad.flush()
      drainReadyVadSegments(activeVad)

      // Short or quiet clips (<250ms speech or low volume) fallback directly without VAD drop
      if (segments.isEmpty() && fallbackTail.size >= MIN_UTTERANCE_SAMPLES) {
        val rawSamples = FloatArray(fallbackTail.size) { fallbackTail[it] }
        for (slice in enforceKanariaSegmentBounds(rawSamples)) {
          recognizer.createStream().use { stream ->
            stream.acceptWaveform(slice, TARGET_SAMPLE_RATE)
            recognizer.decode(stream)
            val txt = normalizeTokenText(recognizer.getResult(stream).text)
            if (txt.isNotBlank()) {
              segments.add(KanariaTranscriptSegment(0L, txt))
            }
          }
        }
      }

      val timestampedText = segments.joinToString("\n") { "[${formatTimestampMmSs(it.startMs)}] ${it.text}" }
      val plainText = segments.joinToString("\n") { it.text }
      onProgress(1f, timestampedText)
      Result.success(
        KanariaTranscriptResult(
          timestampedText = timestampedText,
          plainText = plainText,
          segments = segments,
          elapsedMs = System.currentTimeMillis() - startMs,
        ),
      )
    } catch (ce: CancellationException) {
      throw ce
    } catch (e: Exception) {
      Result.failure(e)
    } finally {
      runCatching { vad?.release() }
    }
  }

  private suspend fun decodeAudioFileStreaming16kMono(
    file: File,
    onChunk: suspend (samples16kMono: FloatArray, progress: Float) -> Unit,
  ) {
    val extractor = MediaExtractor()
    var codec: MediaCodec? = null
    try {
      extractor.setDataSource(file.absolutePath)
      var audioTrack = -1
      var format: MediaFormat? = null
      for (i in 0 until extractor.trackCount) {
        val fmt = extractor.getTrackFormat(i)
        val mime = fmt.getString(MediaFormat.KEY_MIME).orEmpty()
        if (mime.startsWith("audio/")) {
          audioTrack = i
          format = fmt
          break
        }
      }
      if (audioTrack < 0 || format == null) {
        throw IllegalStateException("音声トラックが見つかりません")
      }
      extractor.selectTrack(audioTrack)
      val mime = format.getString(MediaFormat.KEY_MIME)
        ?: throw IllegalStateException("音声コーデック情報が取得できません")
      var sampleRate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
      var channels = if (format.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
        format.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceAtLeast(1)
      } else 1
      val durationUs = if (format.containsKey(MediaFormat.KEY_DURATION)) {
        format.getLong(MediaFormat.KEY_DURATION).coerceAtLeast(1L)
      } else 0L

      codec = MediaCodec.createDecoderByType(mime).apply {
        configure(format, null, null, 0)
        start()
      }
      val info = MediaCodec.BufferInfo()
      var sawInputEos = false
      var sawOutputEos = false

      while (!sawOutputEos) {
        currentCoroutineContext().ensureActive()
        if (!sawInputEos) {
          val inIdx = codec.dequeueInputBuffer(10_000L)
          if (inIdx >= 0) {
            val inBuf = codec.getInputBuffer(inIdx)
            if (inBuf != null) {
              val size = extractor.readSampleData(inBuf, 0)
              if (size < 0) {
                codec.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                sawInputEos = true
              } else {
                codec.queueInputBuffer(inIdx, 0, size, extractor.sampleTime, 0)
                extractor.advance()
              }
            }
          }
        }
        val outIdx = codec.dequeueOutputBuffer(info, 10_000L)
        if (outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
          val outFmt = codec.outputFormat
          if (outFmt.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
            sampleRate = outFmt.getInteger(MediaFormat.KEY_SAMPLE_RATE)
          }
          if (outFmt.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
            channels = outFmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceAtLeast(1)
          }
        } else if (outIdx >= 0) {
          if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) sawOutputEos = true
          val outBuf = codec.getOutputBuffer(outIdx)
          if (outBuf != null && info.size > 0) {
            outBuf.position(info.offset)
            outBuf.limit(info.offset + info.size)
            val shortBuf = outBuf.order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
            val pcm = ShortArray(shortBuf.remaining())
            shortBuf.get(pcm)
            val resampled = resampleTo16kMono(pcm, sampleRate, channels)
            if (resampled.isNotEmpty()) {
              val progress = if (durationUs > 0L) {
                (info.presentationTimeUs.toFloat() / durationUs.toFloat()).coerceIn(0f, 1f)
              } else 0.5f
              onChunk(resampled, progress)
            }
          }
          codec.releaseOutputBuffer(outIdx, false)
        }
      }
    } finally {
      runCatching { codec?.stop() }
      runCatching { codec?.release() }
      runCatching { extractor.release() }
    }
  }
}
