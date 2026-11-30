package com.mynote.app.data

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

/**
 * On-device Android [SpeechRecognizer] controller for real-time lecture captions (Item 20).
 * Keeps transcripts in memory while automatically restarting continuous recognition segments.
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

  fun start(locale: Locale = Locale.getDefault()) {
    if (!SpeechRecognizer.isRecognitionAvailable(context)) return
    activeLocale = locale
    _isListening.value = true
    launchSession()
  }

  fun stop() {
    _isListening.value = false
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

  private fun launchSession() {
    if (!_isListening.value) return
    recognizer?.destroy()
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
          if (_isListening.value && error != SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS) {
            launchSession()
          } else {
            _isListening.value = false
          }
        }

        override fun onPartialResults(partialResults: Bundle?) {
          val text = partialResults
            ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
            ?.firstOrNull()
            .orEmpty()
          partialText = text
          _transcript.value = "$committedText $partialText".trim()
        }

        override fun onResults(results: Bundle?) {
          val finalSegment = results
            ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
            ?.firstOrNull()
            .orEmpty()
          if (finalSegment.isNotBlank()) {
            committedText = "$committedText\n$finalSegment".trim()
          }
          partialText = ""
          _transcript.value = committedText
          if (_isListening.value) launchSession()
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
}
