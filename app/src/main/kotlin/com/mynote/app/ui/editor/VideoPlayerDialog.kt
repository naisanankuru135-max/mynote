package com.mynote.app.ui.editor

import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.widget.MediaController
import android.widget.VideoView
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.mynote.app.data.VideoAiAnalysisResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * G-23 & G-35: In-App Video Lecture Player & Exact-Timestamp Frame Capture + AI Summary/Flashcards.
 */
@Composable
fun VideoLectureStudyDialog(
  initialVideoUri: String,
  initialSeekMs: Long = 0L,
  isAiBusy: Boolean,
  aiAnalysis: VideoAiAnalysisResult?,
  onCaptureFrameAndInsert: (Bitmap, timestampMs: Long, videoUri: String) -> Unit,
  onRunAiAnalysis: (videoUriOrUrl: String) -> Unit,
  onInsertFlashcardTapes: (List<Pair<String, String>>) -> Unit,
  onPickLocalVideo: () -> Unit,
  onDismiss: () -> Unit,
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  var videoInput by remember(initialVideoUri) { mutableStateOf(initialVideoUri) }
  var source by remember(initialVideoUri) { mutableStateOf(initialVideoUri.trim()) }
  var ready by remember(source) { mutableStateOf(false) }
  var problem by remember(source) { mutableStateOf<String?>(null) }
  var videoViewRef by remember { mutableStateOf<VideoView?>(null) }
  var lastPosMs by remember(initialSeekMs) { mutableLongStateOf(initialSeekMs.coerceAtLeast(0L)) }
  var isCapturing by remember { mutableStateOf(false) }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = {
      Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Text("🎬 動画学習＆フレームキャプチャ", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
        IconButton(onClick = onDismiss) { Icon(Icons.Default.Close, contentDescription = "閉じる") }
      }
    },
    text = {
      Column(
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier
          .fillMaxWidth()
          .verticalScroll(rememberScrollState()),
      ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          OutlinedTextField(
            value = videoInput,
            enabled = !isCapturing,
            onValueChange = { videoInput = it },
            label = { Text("動画のリンクを貼付（YouTube対応）") },
            singleLine = true,
            modifier = Modifier.weight(1f),
          )
          FilledTonalButton(enabled = !isCapturing, onClick = onPickLocalVideo) { Text("端末から") }
        }

        if (lastPosMs > 0 && source == initialVideoUri) Text("前回のメモ　%d:%02d から再開".format(lastPosMs / 60000, lastPosMs / 1000 % 60))
        val youtube = videoInput.contains("youtube.com", true) || videoInput.contains("youtu.be", true)
        when {
          videoInput.isBlank() -> Text("端末の動画を選ぶと、再生位置を記録した画像を貼り付けられます。")
          youtube -> Text("YouTubeのリンクは要約に使えます。フレームを貼る場合は端末の動画を選んでください。")
          source != videoInput.trim() -> Button(onClick = { source = videoInput.trim() }) { Text("この動画を開く") }
        }
        if (!youtube && source.isNotEmpty() && source == videoInput.trim()) {
          LectureMarkers(source,videoViewRef)
          problem?.let { Text(it, color = MaterialTheme.colorScheme.error) }
          Surface(shape = RoundedCornerShape(10.dp), color = MaterialTheme.colorScheme.surfaceVariant) {
            Box(modifier = Modifier.fillMaxWidth().height(210.dp)) {
              AndroidView(
                factory = { ctx ->
                  VideoView(ctx).apply {
                    val mc = MediaController(ctx)
                    mc.setAnchorView(this)
                    setMediaController(mc)
                    setOnErrorListener { _, _, _ ->
                      ready = false
                      problem = "動画を開けませんでした。ファイルを選び直してください。"
                      true
                    }
                    setVideoURI(Uri.parse(source))
                    setOnPreparedListener { mp ->
                      ready = true
                      problem = null
                      if (source == initialVideoUri && initialSeekMs > 0L) seekTo(initialSeekMs.toInt())
                      start()
                    }
                    videoViewRef = this
                  }
                },
                onRelease = { vv ->
                  vv.stopPlayback()
                  if (videoViewRef === vv) {
                    videoViewRef = null
                    ready = false
                  }
                },
                update = { vv ->
                  videoViewRef = vv
                },
                modifier = Modifier.fillMaxWidth().height(210.dp),
              )
            }
          }

          Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            Button(
              enabled = !isCapturing && ready,
              onClick = {
                val vv = videoViewRef
                val posMs = (vv?.currentPosition?.toLong() ?: lastPosMs).coerceAtLeast(0L)
                vv?.pause()
                lastPosMs = posMs
                problem = null
                isCapturing = true
                scope.launch {
                  val bmp = withContext(Dispatchers.IO) {
                    val r = MediaMetadataRetriever()
                    try {
                      val uri = Uri.parse(source)
                      if (uri.scheme == "file" || uri.scheme == null) r.setDataSource(uri.path ?: source)
                      else r.setDataSource(context, uri)
                      if (android.os.Build.VERSION.SDK_INT >= 27) {
                        r.getScaledFrameAtTime(posMs * 1000L, MediaMetadataRetriever.OPTION_CLOSEST, 1920, 1920)
                      } else r.getFrameAtTime(posMs * 1000L, MediaMetadataRetriever.OPTION_CLOSEST)
                    } catch (_: Exception) {
                      null
                    } finally {
                      runCatching { r.release() }
                    }
                  }
                  isCapturing = false
                  if (bmp != null) {
                    try { onCaptureFrameAndInsert(bmp, posMs, source) } finally { bmp.recycle() }
                  } else problem = "画像を取得できません。再生位置を変えてお試しください。"
                }
              },
              modifier = Modifier.weight(1f),
            ) {
              Icon(Icons.Default.CameraAlt, contentDescription = null)
              Spacer(Modifier.width(4.dp))
              Text(if (isCapturing) "抽出中..." else "フレーム貼付 (位置連動)")
            }
          }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
          FilledTonalButton(
            enabled = videoInput.isNotBlank() && !isAiBusy,
            onClick = { onRunAiAnalysis(videoInput) },
            modifier = Modifier.weight(1f),
          ) {
            if (isAiBusy) CircularProgressIndicator(modifier = Modifier.height(16.dp).width(16.dp), strokeWidth = 2.dp)
            else Icon(Icons.Default.AutoAwesome, contentDescription = null)
            Spacer(Modifier.width(6.dp))
            Text("AI 要約＆暗記カード生成")
          }
        }

        aiAnalysis?.let { res ->
          Surface(shape = RoundedCornerShape(8.dp), tonalElevation = 1.dp, modifier = Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(10.dp)) {
              Text("AI 概要", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
              Text(res.overview, style = MaterialTheme.typography.bodySmall)
              if (res.chapters.isNotEmpty()) {
                Text("チャプター", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                res.chapters.forEach { ch ->
                  OutlinedButton(
                    onClick = {
                      videoViewRef?.seekTo(ch.timestampMs.toInt())
                      videoViewRef?.start()
                    },
                    modifier = Modifier.fillMaxWidth(),
                  ) {
                    Text("${ch.timestampLabel}  ${ch.title}", style = MaterialTheme.typography.labelSmall)
                  }
                }
              }
              if (res.flashcards.isNotEmpty()) {
                Button(onClick = { onInsertFlashcardTapes(res.flashcards) }, modifier = Modifier.fillMaxWidth()) {
                  Text("生成カード ${res.flashcards.size}件を赤シート付箋として貼付")
                }
              }
            }
          }
        }
      }
    },
    confirmButton = { TextButton(onClick = onDismiss) { Text("閉じる") } },
  )
}
