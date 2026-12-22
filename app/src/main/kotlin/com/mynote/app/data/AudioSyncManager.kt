package com.mynote.app.data

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.media.audiofx.NoiseSuppressor
import android.os.Build
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.ByteOrder
import kotlin.math.sqrt

data class AudioPlaybackState(
  val isRecording: Boolean = false,
  val pausedRecording:Boolean=false,
  val stopReason:String?=null,
  val recordingElapsedMs: Long = 0L,
  val recordingNotebookId: String? = null,
  val recordingPageIndex: Int = 0,
  val activeClipId: String? = null,
  val isPlaying: Boolean = false,
  val playbackPositionMs: Long = 0L,
  val playbackDurationMs: Long = 0L,
  val playbackSpeed: Float = 1.0f,
  val silenceSkipEnabled: Boolean = false,
  val noiseSuppressionEnabled: Boolean = true,
  val recordingBookmarks: List<AudioBookmark> = emptyList(),
)

/**
 * Ticket C-06: Global application-scoped audio holder so active recordings & playback
 * survive multi-notebook tab switches inside the editor.
 */
object GlobalAudioSessionHolder {
  private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
  @Volatile private var instance: AudioSyncManager? = null

  fun get(context: Context): AudioSyncManager =
    instance ?: synchronized(this) {
      instance ?: AudioSyncManager(context.applicationContext, appScope).also { instance = it }
    }
}

/**
 * Manages AAC audio recording (backed by [RecordingForegroundService], optional NoiseSuppressor,
 * timestamp bookmarks, and [AudioFocusRequest]) and synchronized playback with speed control,
 * ±10s skip, and silence skip (Tickets N-05, C-06, C-33).
 */
class AudioSyncManager(
  private val context: Context,
  private val scope: CoroutineScope,
) {
  private val _state = MutableStateFlow(AudioPlaybackState())
  val state: StateFlow<AudioPlaybackState> = _state.asStateFlow()

  private var recorder: MediaRecorder? = null
  private var player: MediaPlayer? = null
  private var tickerJob: Job? = null
  private var playPrepareJob: Job? = null
  private var pausedAt=0L
  private val gaps=mutableListOf<AudioGap>()
  private val peaks=mutableListOf<Int>()
  private var stride=1
  private var ticks=0
  private var peak=0
  private fun elapsed():Long = ((pausedAt.takeIf { it!=0L } ?: System.currentTimeMillis()) -
    recordingStartEpochMs - gaps.sumOf { it.end-it.start }).coerceAtLeast(0L)
  fun pauseRecording():Boolean {
    val r=recorder ?: return false
    return runCatching {
      if(pausedAt==0L) { r.pause(); pausedAt=System.currentTimeMillis() }
      else { r.resume(); gaps+=AudioGap(pausedAt,System.currentTimeMillis());pausedAt=0L }
      _state.update { it.copy(pausedRecording=pausedAt!=0L,recordingElapsedMs=elapsed()) }
    }.isSuccess
  }
  private var recordingStartEpochMs: Long = 0L
  private var recordingFile: File? = null
  private var recordingNotebookId: String? = null
  private var recordingPageIndex: Int = 0
  private var playbackFocusRequest: AudioFocusRequest? = null
  private var silentSpansMs: List<LongRange> = emptyList()

  private val focusListener = AudioManager.OnAudioFocusChangeListener { change ->
    if (change == AudioManager.AUDIOFOCUS_LOSS || change == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT) {
      val mp = player ?: return@OnAudioFocusChangeListener
      if (runCatching { mp.isPlaying }.getOrDefault(false)) {
        runCatching { mp.pause() }
        tickerJob?.cancel()
        _state.update { it.copy(isPlaying = false) }
      }
    }
  }

  private fun requestPlaybackFocus() {
    val am = context.getSystemService(AudioManager::class.java) ?: return
    val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
      .setAudioAttributes(
        AudioAttributes.Builder()
          .setUsage(AudioAttributes.USAGE_MEDIA)
          .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
          .build(),
      )
      .setOnAudioFocusChangeListener(focusListener)
      .build()
    playbackFocusRequest = req
    runCatching { am.requestAudioFocus(req) }
  }

  private fun abandonPlaybackFocus() {
    val req = playbackFocusRequest ?: return
    playbackFocusRequest = null
    val am = context.getSystemService(AudioManager::class.java) ?: return
    runCatching { am.abandonAudioFocusRequest(req) }
  }

  fun setNoiseSuppressionEnabled(enabled: Boolean) {
    _state.update { it.copy(noiseSuppressionEnabled = enabled) }
  }

  fun setSilenceSkipEnabled(enabled: Boolean) {
    _state.update { it.copy(silenceSkipEnabled = enabled) }
  }

  fun setPlaybackSpeed(speed: Float) {
    val clamped = speed.coerceIn(0.75f, 2.0f)
    _state.update { it.copy(playbackSpeed = clamped) }
    val mp = player ?: return
    runCatching {
      val wasPlaying = mp.isPlaying
      mp.playbackParams = mp.playbackParams.setSpeed(clamped)
      if (!wasPlaying && mp.isPlaying) {
        mp.pause()
      }
    }
  }

  fun skipByMs(deltaMs: Long) {
    val mp = player ?: return
    val dur = runCatching { mp.duration.toLong() }.getOrElse { _state.value.playbackDurationMs }
    val cur = runCatching { mp.currentPosition.toLong() }.getOrElse { _state.value.playbackPositionMs }
    val target = (cur + deltaMs).coerceIn(0L, dur.coerceAtLeast(0L))
    mp.seekTo(target.toInt())
    _state.update { it.copy(playbackPositionMs = target) }
  }

  fun addRecordingBookmark(label: String = ""): AudioBookmark? {
    if (!_state.value.isRecording) return null
    val offset = elapsed()
    val cleanLabel = label.trim().ifBlank {
      val sec = offset / 1000L
      "重要箇所 (%02d:%02d)".format(sec / 60L, sec % 60L)
    }
    val bm = AudioBookmark(offsetMs = offset, label = cleanLabel)
    _state.update { it.copy(recordingBookmarks = it.recordingBookmarks + bm) }
    return bm
  }

  fun startRecording(
    outputFile: File,
    notebookId: String? = null,
    pageIndex: Int = 0,
  ): Long {
    stopPlayback()
    stopRecorderInternal()
    outputFile.parentFile?.mkdirs()
    check((outputFile.parentFile?.usableSpace ?: Long.MAX_VALUE)>8L*1024*1024) {"録音には空き容量が必要です"}

    val suppressNoise = _state.value.noiseSuppressionEnabled && NoiseSuppressor.isAvailable()
    val mediaRecorder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
      MediaRecorder(context)
    } else {
      @Suppress("DEPRECATION")
      MediaRecorder()
    }
    try {
      mediaRecorder.apply {
        setAudioSource(
          if (suppressNoise) MediaRecorder.AudioSource.VOICE_COMMUNICATION
          else MediaRecorder.AudioSource.MIC,
        )
        setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
        setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
        setAudioSamplingRate(44100)
        setAudioEncodingBitRate(96000)
        setOnErrorListener { source,_,_ ->
          if(recorder===source) _state.update {it.copy(stopReason="端末が録音を中断しました")}
        }
        setOutputFile(outputFile.absolutePath)
        prepare()
        start()
      }
    } catch (e: Exception) {
      try {
        mediaRecorder.release()
      } catch (releaseEx: Exception) {
        android.util.Log.w("AudioSyncManager", "Failed to release MediaRecorder after start error", releaseEx)
      }
      throw e
    }

    RecordingForegroundService.start(context)
    recorder = mediaRecorder
    recordingFile = outputFile
    recordingNotebookId = notebookId
    recordingPageIndex = pageIndex
    pausedAt=0L
    gaps.clear()
    peaks.clear()
    stride=1
    ticks=0
    peak=0
    recordingStartEpochMs = System.currentTimeMillis()
    _state.update {
      it.copy(
        isRecording = true, pausedRecording=false,stopReason=null,
        recordingElapsedMs = 0L,
        recordingNotebookId = notebookId,
        recordingPageIndex = pageIndex,
        recordingBookmarks = emptyList(),
      )
    }

    tickerJob?.cancel()
    tickerJob = scope.launch(Dispatchers.Main) {
      while (isActive && _state.value.isRecording) {
        if((outputFile.parentFile?.usableSpace ?: Long.MAX_VALUE)<4L*1024*1024) {
          _state.update {it.copy(stopReason="空き容量が少ないため録音を終了しました")}
          break
        }
        if(pausedAt==0L) {
          peak=maxOf(peak,runCatching {mediaRecorder.maxAmplitude}.getOrDefault(0))
          if(++ticks>=stride) {
            peaks+=peak
            ticks=0
            peak=0
            if(peaks.size>=512) {
              val smaller=peaks.chunked(2).map { it.max() }
              peaks.clear(); peaks.addAll(smaller); stride*=2
            }
          }
        }
        _state.update {
          it.copy(recordingElapsedMs = elapsed())
        }
        // The recording clock displays whole seconds. Align updates without accumulating drift.
        delay(1000L - (System.currentTimeMillis() - recordingStartEpochMs).coerceAtLeast(0L) % 1000L)
      }
    }
    return recordingStartEpochMs
  }

  data class FinishedRecording(
    val file: File,
    val startedAtMs: Long,
    val durationMs: Long,
    val notebookId: String? = null,
    val pageIndex: Int = 0,
    val bookmarks: List<AudioBookmark> = emptyList(),
    val pauses:List<AudioGap>, val peaks:List<Int>,
  )

  fun stopRecording(): FinishedRecording? {
    val file = recordingFile ?: return null
    val nbId = recordingNotebookId
    val pIdx = recordingPageIndex
    val bms = _state.value.recordingBookmarks
    val duration = elapsed().coerceAtLeast(500L)
    val stoppedCleanly = stopRecorderInternal()
    tickerJob?.cancel()
    _state.update {
      it.copy(
        isRecording = false, pausedRecording=false, stopReason=null,
        recordingElapsedMs = 0L,
        recordingNotebookId = null,
        recordingPageIndex = 0,
        recordingBookmarks = emptyList(),
      )
    }
    recordingFile = null
    recordingNotebookId = null
    RecordingForegroundService.stop(context)
    if (!stoppedCleanly || !file.exists() || file.length() <= 0L) {
      if (file.exists() && file.length()==0L) file.delete()
      return null
    }
    return FinishedRecording(file, recordingStartEpochMs, duration, nbId, pIdx, bms,gaps.toList(),peaks.toList())
  }

  private fun stopRecorderInternal(): Boolean {
    val active = recorder ?: return false
    var ok = false
    try {
      active.stop()
      ok = true
      active.release()
    } catch (e: Exception) {
      android.util.Log.w("AudioSyncManager", "Failed to stop MediaRecorder cleanly", e)
      try {
        active.release()
      } catch (releaseEx: Exception) {
        android.util.Log.w("AudioSyncManager", "Failed to release MediaRecorder on stop failure", releaseEx)
      }
    } finally {
      recorder = null
    }
    return ok
  }

  fun playClip(clipId: String, file: File, startAtMs: Long = 0L) {
    stopPlayback()
    silentSpansMs = emptyList()
    playPrepareJob = scope.launch {
      val prepared = withContext(Dispatchers.IO) {
        if (!file.exists()) return@withContext null
        val mp = MediaPlayer()
        try {
          mp.setDataSource(file.absolutePath)
          mp.prepare()
          mp
        } catch (e: Exception) {
          android.util.Log.w("AudioSyncManager", "Failed to prepare MediaPlayer for clip $clipId", e)
          try {
            mp.release()
          } catch (releaseEx: Exception) {
            android.util.Log.w("AudioSyncManager", "Failed to release failed MediaPlayer", releaseEx)
          }
          null
        }
      } ?: return@launch

      if (!isActive) {
        try {
          prepared.release()
        } catch (e: Exception) {
          android.util.Log.w("AudioSyncManager", "Failed to release cancelled MediaPlayer", e)
        }
        return@launch
      }

      prepared.setOnCompletionListener { mp ->
        val finalDuration = runCatching { mp.duration.toLong() }.getOrElse { _state.value.playbackDurationMs }
        _state.update { it.copy(isPlaying = false, playbackPositionMs = finalDuration) }
        tickerJob?.cancel()
        abandonPlaybackFocus()
      }
      requestPlaybackFocus()
      val speed = _state.value.playbackSpeed
      if (speed != 1.0f) {
        runCatching { prepared.playbackParams = prepared.playbackParams.setSpeed(speed) }
      }
      if (startAtMs > 0L) prepared.seekTo(startAtMs.toInt())
      prepared.start()

      player = prepared
      _state.update {
        it.copy(
          activeClipId = clipId,
          isPlaying = true,
          playbackPositionMs = startAtMs,
          playbackDurationMs = prepared.duration.toLong(),
        )
      }

      // Compute silent spans in background for silence-skip mode (C-06)
      scope.launch(Dispatchers.IO) {
        val spans = detectSilentSpansFromAudioFile(file)
        if (player === prepared) {
          silentSpansMs = spans
        }
      }

      startPlaybackTicker(prepared)
    }
  }

  private fun startPlaybackTicker(mp: MediaPlayer) {
    tickerJob?.cancel()
    tickerJob = scope.launch(Dispatchers.Main) {
      while (isActive && player === mp) {
        val currentPlayer = player ?: break
        val playing = runCatching { currentPlayer.isPlaying }.getOrDefault(false)
        if (playing) {
          val pos = runCatching { currentPlayer.currentPosition.toLong() }.getOrNull()
          val dur = runCatching { currentPlayer.duration.toLong() }.getOrNull()
          if (pos != null && dur != null) {
            if (_state.value.silenceSkipEnabled && silentSpansMs.isNotEmpty()) {
              val hitSpan = silentSpansMs.firstOrNull { pos in it && (it.last - pos) > 350L }
              if (hitSpan != null && hitSpan.last < dur - 200L) {
                runCatching { currentPlayer.seekTo(hitSpan.last.toInt()) }
                _state.update { it.copy(playbackPositionMs = hitSpan.last, playbackDurationMs = dur) }
                delay(100L)
                continue
              }
            }
            _state.update { it.copy(playbackPositionMs = pos, playbackDurationMs = dur) }
          }
        }
        delay(100L)
      }
    }
  }

  fun togglePauseResume() {
    val mp = player ?: return
    if (mp.isPlaying) {
      mp.pause()
      tickerJob?.cancel()
      _state.update { it.copy(isPlaying = false) }
      abandonPlaybackFocus()
    } else {
      requestPlaybackFocus()
      val speed = _state.value.playbackSpeed
      if (speed != 1.0f) {
        runCatching { mp.playbackParams = mp.playbackParams.setSpeed(speed) }
      }
      mp.start()
      _state.update { it.copy(isPlaying = true) }
      startPlaybackTicker(mp)
    }
  }

  fun seekTo(positionMs: Long) {
    val mp = player ?: return
    val clamped = positionMs.coerceIn(0L, mp.duration.toLong().coerceAtLeast(0L))
    mp.seekTo(clamped.toInt())
    _state.update { it.copy(playbackPositionMs = clamped) }
  }

  fun stopPlayback() {
    playPrepareJob?.cancel()
    playPrepareJob = null
    tickerJob?.cancel()
    silentSpansMs = emptyList()
    try {
      player?.apply {
        if (isPlaying) stop()
        release()
      }
    } catch (e: Exception) {
      android.util.Log.w("AudioSyncManager", "Error while stopping audio playback", e)
    } finally {
      player = null
      abandonPlaybackFocus()
    }
    _state.update {
      it.copy(
        activeClipId = null,
        isPlaying = false,
        playbackPositionMs = 0L,
        playbackDurationMs = 0L,
      )
    }
  }

  fun release() {
    stopRecorderInternal()
    RecordingForegroundService.stop(context)
    stopPlayback()
  }

  companion object {
    /**
     * Pure-Kotlin silence span detector over signed 16-bit PCM mono/interleaved samples.
     */
    fun findSilentSpans(
      pcmSamples: ShortArray,
      sampleRate: Int,
      channels: Int = 1,
      thresholdRms: Double = 420.0,
      minDurationMs: Long = 1_200L,
    ): List<LongRange> {
      if (pcmSamples.isEmpty() || sampleRate <= 0 || channels <= 0) return emptyList()
      val windowFrames = (sampleRate / 20).coerceAtLeast(1) // 50ms windows
      val stepSamples = windowFrames * channels
      val minWindows = ((minDurationMs / 50L).toInt()).coerceAtLeast(2)

      val spans = mutableListOf<LongRange>()
      var silentRunStartWin = -1
      var winIdx = 0
      var offset = 0
      while (offset < pcmSamples.size) {
        val end = (offset + stepSamples).coerceAtMost(pcmSamples.size)
        var sumSq = 0.0
        var count = 0
        for (i in offset until end) {
          val v = pcmSamples[i].toDouble()
          sumSq += v * v
          count++
        }
        val rms = if (count > 0) sqrt(sumSq / count) else 0.0
        if (rms < thresholdRms) {
          if (silentRunStartWin < 0) silentRunStartWin = winIdx
        } else if (silentRunStartWin >= 0) {
          if (winIdx - silentRunStartWin >= minWindows) {
            val startMs = silentRunStartWin * 50L
            val endMs = winIdx * 50L - 150L
            if (endMs > startMs + 400L) spans.add(startMs..endMs)
          }
          silentRunStartWin = -1
        }
        winIdx++
        offset = end
      }
      if (silentRunStartWin >= 0 && winIdx - silentRunStartWin >= minWindows) {
        val startMs = silentRunStartWin * 50L
        val endMs = winIdx * 50L
        if (endMs > startMs + 400L) spans.add(startMs..endMs)
      }
      return spans
    }

    private fun detectSilentSpansFromAudioFile(file: File): List<LongRange> {
      val extractor = MediaExtractor()
      var codec: MediaCodec? = null
      return try {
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
        if (audioTrack < 0 || format == null) return emptyList()
        extractor.selectTrack(audioTrack)
        val mime = format.getString(MediaFormat.KEY_MIME) ?: return emptyList()
        val sampleRate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
        val channels = if (format.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
          format.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceAtLeast(1)
        } else 1

        codec = MediaCodec.createDecoderByType(mime).apply {
          configure(format, null, null, 0)
          start()
        }
        val info = MediaCodec.BufferInfo()
        val collected = ArrayList<Short>(sampleRate * channels * 10)
        val maxSamples = sampleRate * channels * 180 // cap pre-scan at first 3 min to stay lightweight
        var sawInputEos = false
        var sawOutputEos = false
        while (!sawOutputEos && collected.size < maxSamples) {
          if (!sawInputEos) {
            val inIdx = codec.dequeueInputBuffer(5_000L)
            if (inIdx >= 0) {
              val buf = codec.getInputBuffer(inIdx) ?: continue
              val size = extractor.readSampleData(buf, 0)
              if (size < 0) {
                codec.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                sawInputEos = true
              } else {
                codec.queueInputBuffer(inIdx, 0, size, extractor.sampleTime, 0)
                extractor.advance()
              }
            }
          }
          val outIdx = codec.dequeueOutputBuffer(info, 5_000L)
          if (outIdx >= 0) {
            if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) sawOutputEos = true
            val outBuf = codec.getOutputBuffer(outIdx)
            if (outBuf != null && info.size > 0) {
              outBuf.position(info.offset)
              outBuf.limit(info.offset + info.size)
              val shortBuf = outBuf.order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
              while (shortBuf.hasRemaining() && collected.size < maxSamples) {
                collected.add(shortBuf.get())
              }
            }
            codec.releaseOutputBuffer(outIdx, false)
          }
        }
        val arr = ShortArray(collected.size) { collected[it] }
        findSilentSpans(arr, sampleRate, channels)
      } catch (e: Exception) {
        android.util.Log.w("AudioSyncManager", "Silent-span PCM decode failed", e)
        emptyList()
      } finally {
        runCatching { codec?.stop() }
        runCatching { codec?.release() }
        runCatching { extractor.release() }
      }
    }
  }
}
