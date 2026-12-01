package com.mynote.app.data

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.os.Build
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

data class AudioPlaybackState(
  val isRecording: Boolean = false,
  val recordingElapsedMs: Long = 0L,
  val activeClipId: String? = null,
  val isPlaying: Boolean = false,
  val playbackPositionMs: Long = 0L,
  val playbackDurationMs: Long = 0L,
)

/**
 * Manages AAC audio recording (backed by [RecordingForegroundService] and [AudioFocusRequest])
 * and synchronized playback for Audio-to-Ink Sync (Ticket N-05).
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
  private var recordingStartEpochMs: Long = 0L
  private var recordingFile: File? = null
  private var playbackFocusRequest: AudioFocusRequest? = null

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

  fun startRecording(outputFile: File): Long {
    stopPlayback()
    stopRecorderInternal()
    outputFile.parentFile?.mkdirs()

    val mediaRecorder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
      MediaRecorder(context)
    } else {
      @Suppress("DEPRECATION")
      MediaRecorder()
    }
    try {
      mediaRecorder.apply {
        setAudioSource(MediaRecorder.AudioSource.MIC)
        setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
        setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
        setAudioSamplingRate(44100)
        setAudioEncodingBitRate(96000)
        setOutputFile(outputFile.absolutePath)
        prepare()
        start()
      }
    } catch (e: Exception) {
      try {
        mediaRecorder.release()
      } catch (_: Exception) {
      }
      throw e
    }

    RecordingForegroundService.start(context)
    recorder = mediaRecorder
    recordingFile = outputFile
    recordingStartEpochMs = System.currentTimeMillis()
    _state.value = AudioPlaybackState(isRecording = true, recordingElapsedMs = 0L)

    tickerJob?.cancel()
    tickerJob = scope.launch(Dispatchers.Main) {
      while (isActive && _state.value.isRecording) {
        _state.update {
          it.copy(recordingElapsedMs = System.currentTimeMillis() - recordingStartEpochMs)
        }
        delay(200L)
      }
    }
    return recordingStartEpochMs
  }

  data class FinishedRecording(
    val file: File,
    val startedAtMs: Long,
    val durationMs: Long,
  )

  fun stopRecording(): FinishedRecording? {
    val file = recordingFile ?: return null
    val duration = (System.currentTimeMillis() - recordingStartEpochMs).coerceAtLeast(500L)
    val stoppedCleanly = stopRecorderInternal()
    tickerJob?.cancel()
    _state.update { AudioPlaybackState() }
    recordingFile = null
    RecordingForegroundService.stop(context)
    if (!stoppedCleanly || !file.exists() || file.length() <= 0L) {
      if (file.exists()) file.delete()
      return null
    }
    return FinishedRecording(file, recordingStartEpochMs, duration)
  }

  private fun stopRecorderInternal(): Boolean {
    val active = recorder ?: return false
    var ok = false
    try {
      active.stop()
      ok = true
      active.release()
    } catch (_: Exception) {
      try {
        active.release()
      } catch (_: Exception) {
      }
    } finally {
      recorder = null
    }
    return ok
  }

  fun playClip(clipId: String, file: File, startAtMs: Long = 0L) {
    stopPlayback()
    playPrepareJob = scope.launch {
      val prepared = withContext(Dispatchers.IO) {
        if (!file.exists()) return@withContext null
        val mp = MediaPlayer()
        try {
          mp.setDataSource(file.absolutePath)
          mp.prepare()
          mp
        } catch (_: Exception) {
          try {
            mp.release()
          } catch (_: Exception) {
          }
          null
        }
      } ?: return@launch

      if (!isActive) {
        try {
          prepared.release()
        } catch (_: Exception) {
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
      if (startAtMs > 0L) prepared.seekTo(startAtMs.toInt())
      prepared.start()

      player = prepared
      _state.update {
        AudioPlaybackState(
          activeClipId = clipId,
          isPlaying = true,
          playbackPositionMs = startAtMs,
          playbackDurationMs = prepared.duration.toLong(),
        )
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
    try {
      player?.apply {
        if (isPlaying) stop()
        release()
      }
    } catch (_: Exception) {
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
}
