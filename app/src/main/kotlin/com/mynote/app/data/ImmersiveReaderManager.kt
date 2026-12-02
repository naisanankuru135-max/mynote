package com.mynote.app.data

import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.Locale

data class ImmersiveReaderState(
  val isActive: Boolean = false,
  val isSpeaking: Boolean = false,
  val lines: List<String> = emptyList(),
  val currentLineIndex: Int = 0,
  val speechRate: Float = 1.0f,
)

/**
 * Ticket G-36: Immersive Reader powered by Android TextToSpeech with sentence-level
 * focus tracking, speed control (0.75x - 1.75x), and prev/next navigation.
 */
class ImmersiveReaderManager(context: Context) {

  private val appContext = context.applicationContext
  private var tts: TextToSpeech? = null
  private var isReady = false

  private val _state = MutableStateFlow(ImmersiveReaderState())
  val state: StateFlow<ImmersiveReaderState> = _state.asStateFlow()

  private fun ensureTts(onReady: () -> Unit) {
    if (tts != null && isReady) {
      onReady()
      return
    }
    if (tts == null) {
      tts = TextToSpeech(appContext) { status ->
        isReady = status == TextToSpeech.SUCCESS
        if (isReady) {
          tts?.language = Locale.JAPANESE
          tts?.setOnUtteranceProgressListener(
            object : UtteranceProgressListener() {
              override fun onStart(utteranceId: String?) {}
              override fun onDone(utteranceId: String?) {
                val st = _state.value
                if (!st.isActive || !st.isSpeaking) return
                val next = st.currentLineIndex + 1
                if (next in st.lines.indices) {
                  speakLine(next)
                } else {
                  _state.update { it.copy(isSpeaking = false) }
                }
              }
              @Deprecated("Deprecated in Java")
              override fun onError(utteranceId: String?) {
                _state.update { it.copy(isSpeaking = false) }
              }
            },
          )
          onReady()
        }
      }
    }
  }

  fun openWithLines(rawLines: List<String>) {
    val split = splitReadableLines(rawLines)
    _state.value = ImmersiveReaderState(
      isActive = true,
      isSpeaking = false,
      lines = split,
      currentLineIndex = 0,
      speechRate = _state.value.speechRate,
    )
  }

  fun playPause() {
    val st = _state.value
    if (st.lines.isEmpty()) return
    if (st.isSpeaking) {
      runCatching { tts?.stop() }
      _state.update { it.copy(isSpeaking = false) }
    } else {
      ensureTts { speakLine(_state.value.currentLineIndex) }
    }
  }

  fun speakLine(index: Int) {
    val st = _state.value
    if (index !in st.lines.indices) return
    ensureTts {
      val line = _state.value.lines.getOrNull(index) ?: return@ensureTts
      _state.update { it.copy(currentLineIndex = index, isSpeaking = true) }
      tts?.setSpeechRate(_state.value.speechRate)
      tts?.speak(line, TextToSpeech.QUEUE_FLUSH, null, "line_$index")
    }
  }

  fun prevLine() {
    val idx = (_state.value.currentLineIndex - 1).coerceAtLeast(0)
    speakLine(idx)
  }

  fun nextLine() {
    val st = _state.value
    if (st.lines.isEmpty()) return
    val idx = (st.currentLineIndex + 1).coerceAtMost(st.lines.lastIndex)
    speakLine(idx)
  }

  fun setSpeechRate(rate: Float) {
    val safe = rate.coerceIn(0.6f, 2.0f)
    _state.update { it.copy(speechRate = safe) }
    if (_state.value.isSpeaking) {
      speakLine(_state.value.currentLineIndex)
    }
  }

  fun close() {
    runCatching { tts?.stop() }
    _state.update { it.copy(isActive = false, isSpeaking = false) }
  }

  fun shutdown() {
    runCatching {
      tts?.stop()
      tts?.shutdown()
    }
    tts = null
    isReady = false
  }

  companion object {
    fun splitReadableLines(rawBlocks: List<String>): List<String> =
      rawBlocks
        .flatMap { block -> block.split(Regex("[\\r\\n。！？.!?]+")) }
        .map { it.trim() }
        .filter { it.isNotEmpty() }
  }
}
