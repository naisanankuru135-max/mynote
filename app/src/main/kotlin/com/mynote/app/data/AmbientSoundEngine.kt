package com.mynote.app.data

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.random.Random

/**
 * Offline procedural focus sound synthesizer using [AudioTrack] with transient
 * [AudioFocusRequest] management and dynamic [volume01] control (Ticket N-05).
 */
class AmbientSoundEngine(
  private val scope: CoroutineScope,
  private val context: Context? = null,
) {

  private var playJob: Job? = null
  private var currentMode: AmbientSoundMode = AmbientSoundMode.OFF
  @Volatile private var volumeGain: Float = 0.5f
  private var focusRequest: AudioFocusRequest? = null

  private val focusListener = AudioManager.OnAudioFocusChangeListener { change ->
    if (change == AudioManager.AUDIOFOCUS_LOSS || change == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT) {
      stop()
    }
  }

  fun setVolume(volume01: Float) {
    volumeGain = volume01.coerceIn(0f, 1f)
  }

  fun setMode(mode: AmbientSoundMode, active: Boolean) {
    val effective = if (active) mode else AmbientSoundMode.OFF
    if (effective == currentMode && (effective == AmbientSoundMode.OFF || playJob?.isActive == true)) return
    stop()
    currentMode = effective
    if (effective == AmbientSoundMode.OFF) return

    requestAudioFocus()
    playJob = scope.launch(Dispatchers.IO) {
      val sampleRate = 22_050
      val bufSize = AudioTrack.getMinBufferSize(
        sampleRate,
        AudioFormat.CHANNEL_OUT_MONO,
        AudioFormat.ENCODING_PCM_16BIT,
      ).coerceAtLeast(2048)

      val track = runCatching {
        AudioTrack.Builder()
          .setAudioAttributes(
            AudioAttributes.Builder()
              .setUsage(AudioAttributes.USAGE_MEDIA)
              .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
              .build(),
          )
          .setAudioFormat(
            AudioFormat.Builder()
              .setSampleRate(sampleRate)
              .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
              .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
              .build(),
          )
          .setBufferSizeInBytes(bufSize * 2)
          .setTransferMode(AudioTrack.MODE_STREAM)
          .build()
      }.getOrNull() ?: return@launch

      val pcm = ShortArray(bufSize)
      val rng = Random(System.currentTimeMillis())
      var b0 = 0.0
      var b1 = 0.0
      var b2 = 0.0
      var sampleCounter = 0L

      try {
        track.play()
        while (isActive) {
          val gain = volumeGain.toDouble() * 1.4
          for (i in pcm.indices) {
            val white = rng.nextDouble() * 2.0 - 1.0
            val out: Double = when (effective) {
              AmbientSoundMode.WHITE_NOISE -> white * 0.14
              AmbientSoundMode.RAIN -> {
                b0 = 0.997 * b0 + white * 0.029
                b1 = 0.985 * b1 + white * 0.032
                val drop = if ((sampleCounter++ % 4100L) < 18L) white * 0.16 else 0.0
                (b0 + b1) * 1.4 + white * 0.05 + drop
              }
              AmbientSoundMode.CAFE -> {
                b0 = 0.9992 * b0 + white * 0.015
                b1 = 0.992 * b1 + white * 0.020
                b2 = 0.975 * b2 + white * 0.018
                (b0 + b1 + b2) * 1.15
              }
              AmbientSoundMode.OFF -> 0.0
            }
            pcm[i] = ((out * gain).coerceIn(-0.9, 0.9) * 32767.0).toInt().toShort()
          }
          track.write(pcm, 0, pcm.size)
        }
      } catch (_: Exception) {
      } finally {
        runCatching { track.stop() }
        runCatching { track.release() }
      }
    }
  }

  private fun requestAudioFocus() {
    val am = context?.getSystemService(AudioManager::class.java) ?: return
    val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
      .setAudioAttributes(
        AudioAttributes.Builder()
          .setUsage(AudioAttributes.USAGE_MEDIA)
          .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
          .build(),
      )
      .setOnAudioFocusChangeListener(focusListener)
      .build()
    focusRequest = req
    runCatching { am.requestAudioFocus(req) }
  }

  private fun abandonAudioFocus() {
    val req = focusRequest ?: return
    focusRequest = null
    val am = context?.getSystemService(AudioManager::class.java) ?: return
    runCatching { am.abandonAudioFocusRequest(req) }
  }

  fun stop() {
    playJob?.cancel()
    playJob = null
    currentMode = AmbientSoundMode.OFF
    abandonAudioFocus()
  }
}
