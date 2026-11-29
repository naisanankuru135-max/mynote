package com.mynote.app.data

import android.content.Context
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
 * Manages AAC audio recording and synchronized playback for Audio-to-Ink Sync.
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

    recorder = mediaRecorder
    recordingFile = outputFile
    recordingStartEpochMs = System.currentTimeMillis()
    _state.value = AudioPlaybackState(isRecording = true, recordingElapsedMs = 0L)

    tickerJob?.cancel()
    tickerJob = scope.launch(Dispatchers.Main) {
      while (isActive && _state.value.isRecording) {
        _state.value = _state.value.copy(
          recordingElapsedMs = System.currentTimeMillis() - recordingStartEpochMs,
        )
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
    stopRecorderInternal()
    tickerJob?.cancel()
    _state.value = AudioPlaybackState()
    recordingFile = null
    return if (file.exists()) FinishedRecording(file, recordingStartEpochMs, duration) else null
  }

  private fun stopRecorderInternal() {
    try {
      recorder?.apply {
        stop()
        release()
      }
    } catch (_: Exception) {
      try {
        recorder?.release()
      } catch (_: Exception) {
      }
    } finally {
      recorder = null
    }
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

      prepared.setOnCompletionListener {
        _state.value = _state.value.copy(isPlaying = false, playbackPositionMs = prepared.duration.toLong())
        tickerJob?.cancel()
      }
      if (startAtMs > 0L) prepared.seekTo(startAtMs.toInt())
      prepared.start()

      player = prepared
      _state.value = AudioPlaybackState(
        activeClipId = clipId,
        isPlaying = true,
        playbackPositionMs = startAtMs,
        playbackDurationMs = prepared.duration.toLong(),
      )

      tickerJob?.cancel()
      tickerJob = scope.launch(Dispatchers.Main) {
        while (isActive && player === prepared) {
          val currentPlayer = player ?: break
          if (currentPlayer.isPlaying) {
            _state.value = _state.value.copy(
              playbackPositionMs = currentPlayer.currentPosition.toLong(),
              playbackDurationMs = currentPlayer.duration.toLong(),
            )
          }
          delay(100L)
        }
      }
    }
  }

  fun togglePauseResume() {
    val mp = player ?: return
    if (mp.isPlaying) {
      mp.pause()
      _state.value = _state.value.copy(isPlaying = false)
    } else {
      mp.start()
      _state.value = _state.value.copy(isPlaying = true)
    }
  }

  fun seekTo(positionMs: Long) {
    val mp = player ?: return
    val clamped = positionMs.coerceIn(0L, mp.duration.toLong().coerceAtLeast(0L))
    mp.seekTo(clamped.toInt())
    _state.value = _state.value.copy(playbackPositionMs = clamped)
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
    }
    _state.value = _state.value.copy(
      activeClipId = null,
      isPlaying = false,
      playbackPositionMs = 0L,
      playbackDurationMs = 0L,
    )
  }

  fun release() {
    stopRecorderInternal()
    stopPlayback()
  }
}
