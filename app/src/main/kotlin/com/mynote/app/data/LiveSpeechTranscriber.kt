package com.mynote.app.data

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

/**
 * On-device Android [SpeechRecognizer] controller for real-time lecture captions (Item 20).
 * Uses exponential backoff on errors (Ticket R1-28) so intermittent offline/mic errors
 * never cause a 0ms infinite restart storm.
 */
class LiveSpeechTranscriber(private val context: Context) {

  private val _isListening = MutableStateFlow(false)
  val isListening: StateFlow<Boolean> = _isListening.asStateFlow()

  private val _transcript = MutableStateFlow("")
  val transcript: StateFlow<String> = _transcript.asStateFlow()

  private var committedText: String = ""
  private var partialText: String = ""
  private var recognizer: SpeechRecognizer? = null
  private var activeLocale: Locale = Locale.JAPANESE

  private val mainHandler = Handler(Looper.getMainLooper())
  private var pendingRestartRunnable: Runnable? = null
  private var consecutiveErrors: Int = 0

  fun start(locale: Locale = Locale.getDefault()) {
    if (!SpeechRecognizer.isRecognitionAvailable(context)) return
    cancelPendingRestart()
    consecutiveErrors = 0
    activeLocale = locale
    _isListening.value = true
    launchSession()
  }

  fun stop() {
    _isListening.value = false
    cancelPendingRestart()
    consecutiveErrors = 0
    runCatching { recognizer?.stopListening() }
    runCatching { recognizer?.destroy() }
    recognizer = null
    if (partialText.isNotBlank()) {
      committedText = "$committedText $partialText".trim()
      partialText = ""
      _transcript.value = committedText
    }
  }

  fun clear() {
    committedText = ""
    partialText = ""
    _transcript.value = ""
  }

  private fun cancelPendingRestart() {
    pendingRestartRunnable?.let { mainHandler.removeCallbacks(it) }
    pendingRestartRunnable = null
  }

  private fun launchSession() {
    if (!_isListening.value) return
    cancelPendingRestart()
    runCatching { recognizer?.destroy() }
    val sr = SpeechRecognizer.createSpeechRecognizer(context)
    recognizer = sr
    sr.setRecognitionListener(
      object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) = Unit
        override fun onBeginningOfSpeech() = Unit
        override fun onRmsChanged(rmsdB: Float) = Unit
        override fun onBufferReceived(buffer: ByteArray?) = Unit
        override fun onEndOfSpeech() = Unit
        override fun onEvent(eventType: Int, params: Bundle?) = Unit

        override fun onError(error: Int) {
          if (!_isListening.value || error == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS) {
            _isListening.value = false
            return
          }
          consecutiveErrors++
          if (consecutiveErrors > MAX_CONSECUTIVE_ERRORS) {
            _isListening.value = false
            return
          }
          val shift = (consecutiveErrors - 1).coerceAtMost(4)
          val backoffMs = (BASE_BACKOFF_MS shl shift).coerceAtMost(MAX_BACKOFF_MS)
          val runnable = Runnable {
            pendingRestartRunnable = null
            if (_isListening.value) launchSession()
          }
          pendingRestartRunnable = runnable
          mainHandler.postDelayed(runnable, backoffMs)
        }

        override fun onPartialResults(partialResults: Bundle?) {
          consecutiveErrors = 0
          val text = partialResults
            ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
            ?.firstOrNull()
            .orEmpty()
          partialText = text
          _transcript.value = "$committedText $partialText".trim()
        }

        override fun onResults(results: Bundle?) {
          consecutiveErrors = 0
          val finalSegment = results
            ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
            ?.firstOrNull()
            .orEmpty()
          if (finalSegment.isNotBlank()) {
            committedText = "$committedText\n$finalSegment".trim()
          }
          partialText = ""
          _transcript.value = committedText
          if (_isListening.value) {
            val runnable = Runnable {
              pendingRestartRunnable = null
              if (_isListening.value) launchSession()
            }
            pendingRestartRunnable = runnable
            mainHandler.postDelayed(runnable, 120L)
          }
        }
      },
    )
    val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
      putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
      putExtra(RecognizerIntent.EXTRA_LANGUAGE, activeLocale.toLanguageTag())
      putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
    }
    sr.startListening(intent)
  }

  companion object {
    private const val BASE_BACKOFF_MS = 500L
    private const val MAX_BACKOFF_MS = 5_000L
    private const val MAX_CONSECUTIVE_ERRORS = 8
  }
}
