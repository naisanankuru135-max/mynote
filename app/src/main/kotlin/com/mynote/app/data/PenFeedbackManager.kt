package com.mynote.app.data

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.view.HapticFeedbackConstants
import android.view.KeyEvent
import android.view.View
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

/**
 * G-12: Synthesized pencil/pen paper-friction sound + subtle haptic click + S Pen Air Action mapper.
 * Zero external audio asset files needed — synthesizes crisp short paper grain bursts via PCM AudioTrack.
 */
enum class AirActionCommand(val displayName: String) {
  TOGGLE_PEN_ERASER("ペン / 消しゴム切替"),
  NEXT_PAGE("次のページへ"),
  PREV_PAGE("前のページへ"),
  UNDO("取り消す (Undo)"),
  TOGGLE_LASER("レーザーポインター切替"),
}

class PenFeedbackManager {

  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
  @Volatile private var lastGrainMs = 0L
  @Volatile private var lastHapticMs = 0L
  private val sampleRate = 16000
  private val tickSamples: ShortArray by lazy {
    // 22ms soft graphite paper-grain envelope
    val count = (sampleRate * 0.022f).toInt()
    val buf = ShortArray(count)
    val rng = Random(42)
    for (i in 0 until count) {
      val env = 1f - (i.toFloat() / count)
      val noise = (rng.nextFloat() * 2f - 1f) * 0.45f
      val tone = sin(2.0 * PI * 1950.0 * i / sampleRate).toFloat() * 0.25f
      buf[i] = ((noise + tone) * env * env * 3200f).toInt().coerceIn(-32767, 32767).toShort()
    }
    buf
  }

  fun onStylusMove(
    view: View?,
    velocityPxPerSec: Float,
    soundEnabled: Boolean,
    hapticEnabled: Boolean,
  ) {
    val now = System.currentTimeMillis()
    if (soundEnabled && velocityPxPerSec > 45f && now - lastGrainMs >= 42L) {
      lastGrainMs = now
      playPaperGrain(gain = (velocityPxPerSec / 1800f).coerceIn(0.25f, 1f))
    }
    if (hapticEnabled && view != null && now - lastHapticMs >= 55L && velocityPxPerSec > 80f) {
      lastHapticMs = now
      view.performHapticFeedback(
        HapticFeedbackConstants.CLOCK_TICK,
        HapticFeedbackConstants.FLAG_IGNORE_VIEW_SETTING,
      )
    }
  }

  fun onStylusDown(view: View?, soundEnabled: Boolean, hapticEnabled: Boolean) {
    if (hapticEnabled && view != null) {
      view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
    }
    if (soundEnabled) {
      playPaperGrain(0.85f)
    }
  }

  private fun playPaperGrain(gain: Float) {
    scope.launch {
      runCatching {
        val scaled = ShortArray(tickSamples.size) { i ->
          (tickSamples[i] * gain).toInt().coerceIn(-32767, 32767).toShort()
        }
        val minBuf = AudioTrack.getMinBufferSize(
          sampleRate,
          AudioFormat.CHANNEL_OUT_MONO,
          AudioFormat.ENCODING_PCM_16BIT,
        ).coerceAtLeast(scaled.size * 2)
        val track = AudioTrack.Builder()
          .setAudioAttributes(
            AudioAttributes.Builder()
              .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
              .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
              .build(),
          )
          .setAudioFormat(
            AudioFormat.Builder()
              .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
              .setSampleRate(sampleRate)
              .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
              .build(),
          )
          .setBufferSizeInBytes(minBuf)
          .setTransferMode(AudioTrack.MODE_STATIC)
          .build()
        track.write(scaled, 0, scaled.size)
        track.play()
        delay(32)
        track.stop()
        track.release()
      }
    }
  }

  fun release() {
    scope.cancel()
  }

  companion object {
    /**
     * Maps Samsung S Pen Air Action / Bluetooth stylus remote key events to editor commands (`G-12`).
     */
    fun mapAirActionKey(keyCode: Int): AirActionCommand? = when (keyCode) {
      KeyEvent.KEYCODE_STYLUS_BUTTON_PRIMARY,
      KeyEvent.KEYCODE_BUTTON_THUMBL,
      -> AirActionCommand.TOGGLE_PEN_ERASER
      KeyEvent.KEYCODE_PAGE_DOWN,
      KeyEvent.KEYCODE_DPAD_RIGHT,
      KeyEvent.KEYCODE_MEDIA_NEXT,
      -> AirActionCommand.NEXT_PAGE
      KeyEvent.KEYCODE_PAGE_UP,
      KeyEvent.KEYCODE_DPAD_LEFT,
      KeyEvent.KEYCODE_MEDIA_PREVIOUS,
      -> AirActionCommand.PREV_PAGE
      KeyEvent.KEYCODE_STYLUS_BUTTON_SECONDARY,
      KeyEvent.KEYCODE_BUTTON_B,
      -> AirActionCommand.UNDO
      KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE,
      KeyEvent.KEYCODE_CAMERA,
      -> AirActionCommand.TOGGLE_LASER
      else -> null
    }
  }
}
