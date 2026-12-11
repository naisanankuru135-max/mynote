package com.mynote.app.data

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import androidx.core.content.ContextCompat
import com.k2fsa.sherpa.onnx.SileroVadModelConfig
import com.k2fsa.sherpa.onnx.Vad
import com.k2fsa.sherpa.onnx.VadModelConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.Locale

/**
 * 100% offline real-time Japanese speech transcriber backed by
 * [AudioRecord] -> Silero VAD -> Parakeet Kanaria v1.0 via sherpa-onnx.
 * Zero cloud transmission and zero dependency on Google's SpeechRecognizer service.
 */
class LiveSpeechTranscriber(private val context: Context) {

  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

  private val _isListening = MutableStateFlow(false)
  val isListening: StateFlow<Boolean> = _isListening.asStateFlow()

  private val _transcript = MutableStateFlow("")
  val transcript: StateFlow<String> = _transcript.asStateFlow()

  private val _statusHint = MutableStateFlow("待機中")
  val statusHint: StateFlow<String> = _statusHint.asStateFlow()

  private var captureJob: Job? = null

  fun start(@Suppress("UNUSED_PARAMETER") locale: Locale = Locale.JAPANESE) {
    if (_isListening.value) return
    val hasMicPermission = ContextCompat.checkSelfPermission(
      context,
      Manifest.permission.RECORD_AUDIO,
    ) == PackageManager.PERMISSION_GRANTED
    if (!hasMicPermission) {
      _statusHint.value = "マイク権限（RECORD_AUDIO）が許可されていません"
      return
    }
    val paths = KanariaModelManager.getInstalledPaths(context)
    if (paths == null) {
      _statusHint.value = "Kanaria v1.0 モデルが未ダウンロードです（設定またはここから取得できます）"
      return
    }

    _isListening.value = true
    _statusHint.value = "オフライン音声認識（Kanaria v1.0）待機中…"
    captureJob = scope.launch {
      runOfflineCaptureLoop(paths)
    }
  }

  fun stop() {
    if (!_isListening.value && captureJob == null) return
    _isListening.value = false
    captureJob?.cancel()
    captureJob = null
    _statusHint.value = "停止しました"
  }

  fun clear() {
    _transcript.value = ""
  }

  private fun appendLine(text: String) {
    if (text.isBlank()) return
    val current = _transcript.value
    _transcript.value = if (current.isBlank()) text else "$current\n$text"
  }

  private fun kotlinx.coroutines.CoroutineScope.runOfflineCaptureLoop(paths: KanariaModelPaths) {
    val sampleRate = KanariaOfflineTranscriber.TARGET_SAMPLE_RATE
    val windowSize = KanariaOfflineTranscriber.VAD_WINDOW_SIZE
    val minBufBytes = AudioRecord.getMinBufferSize(
      sampleRate,
      AudioFormat.CHANNEL_IN_MONO,
      AudioFormat.ENCODING_PCM_16BIT,
    ).coerceAtLeast(windowSize * 4 * 2)

    var recorder: AudioRecord? = null
    var vad: Vad? = null
    try {
      recorder = AudioRecord(
        MediaRecorder.AudioSource.VOICE_RECOGNITION,
        sampleRate,
        AudioFormat.CHANNEL_IN_MONO,
        AudioFormat.ENCODING_PCM_16BIT,
        minBufBytes,
      )
      if (recorder.state != AudioRecord.STATE_INITIALIZED) {
        _statusHint.value = "マイクの初期化に失敗しました"
        _isListening.value = false
        return
      }

      vad = Vad(
        assetManager = null,
        config = VadModelConfig(
          sileroVadModelConfig = SileroVadModelConfig(
            model = paths.vad.absolutePath,
            threshold = 0.5f,
            minSilenceDuration = 0.45f,
            minSpeechDuration = 0.25f,
            windowSize = windowSize,
            maxSpeechDuration = 20.0f,
          ),
          sampleRate = sampleRate,
          numThreads = 1,
          provider = "cpu",
          debug = false,
        ),
      )

      val pcmRead = ShortArray(windowSize)
      val floatWindow = FloatArray(windowSize)
      recorder.startRecording()
      _statusHint.value = "マイク入力を監視中（端末内処理）…"

      while (isActive && _isListening.value) {
        val readShorts = recorder.read(pcmRead, 0, windowSize)
        if (readShorts <= 0) continue
        for (i in 0 until readShorts) {
          floatWindow[i] = pcmRead[i] / 32768f
        }
        val activeWindow = if (readShorts == windowSize) floatWindow else {
          FloatArray(windowSize).also { System.arraycopy(floatWindow, 0, it, 0, readShorts) }
        }
        vad.acceptWaveform(activeWindow)
        if (vad.isSpeechDetected()) {
          _statusHint.value = "発話検出中…"
        }
        while (!vad.empty()) {
          val segment = vad.front()
          vad.pop()
          _statusHint.value = "Kanaria v1.0 で文字起こし中…"
          val text = KanariaOfflineTranscriber.decodeSingleUtterance(
            context = context,
            samples16kMono = segment.samples,
            useBeamSearch = false,
          )
          appendLine(text)
          _statusHint.value = "マイク入力を監視中（端末内処理）…"
        }
      }

      // Flush final buffered speech on graceful stop
      runCatching {
        vad.flush()
        while (!vad.empty()) {
          val segment = vad.front()
          vad.pop()
          val text = KanariaOfflineTranscriber.decodeSingleUtterance(
            context = context,
            samples16kMono = segment.samples,
            useBeamSearch = false,
          )
          appendLine(text)
        }
      }
    } catch (ce: CancellationException) {
      throw ce
    } catch (e: SecurityException) {
      android.util.Log.w("LiveSpeechTranscriber", "AudioRecord permission missing", e)
      _statusHint.value = "マイク権限がありません"
    } catch (e: Exception) {
      android.util.Log.w("LiveSpeechTranscriber", "Offline live ASR error", e)
      _statusHint.value = "文字起こしエラー: ${e.message ?: "不明"}"
    } finally {
      _isListening.value = false
      runCatching { recorder?.stop() }
      runCatching { recorder?.release() }
      runCatching { vad?.release() }
    }
  }
}
