package com.mynote.app.ui.home

import android.media.MediaPlayer
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.mynote.app.data.FsrsRating
import com.mynote.app.data.NotebookMeta
import java.io.File

/**
 * G-26: Full Web Clipper dialog.
 */
@Composable
fun WebClipperDialog(
  destination: String,
  isBusy: Boolean,
  onClipUrl: (String) -> Unit,
  onDismiss: () -> Unit,
) {
  var urlInput by remember { mutableStateOf("https://") }
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("🌐 Web Clipper（記事丸ごとノート化）", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold) },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        val host = android.net.Uri.parse(urlInput.trim()).host
        if (!host.isNullOrBlank()) Text("出典　$host · 参照日 ${java.time.LocalDate.now()} ・ 本文のみ保存。画像とリンク先は未取得")
        Text("保存先　$destination\n記事本文から新しいPDFノートを作ります。URLだけを貼る場合は編集画面のブラウザを使えます。", style = MaterialTheme.typography.bodySmall)
        OutlinedTextField(
          value = urlInput,
          onValueChange = { urlInput = it },
          label = { Text("Web 記事 URL") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
      }
    },
    confirmButton = {
      Button(enabled = android.net.Uri.parse(urlInput.trim()).let { it.scheme in listOf("https", "http") && !it.host.isNullOrBlank() } && !isBusy, onClick = { onClipUrl(urlInput.trim()); onDismiss() }) {
        Text(if (isBusy) "抽出・PDF化中..." else "記事をノートとして保存")
      }
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text("閉じる") } },
  )
}

/**
 * G-33: Audio Overview Podcast Review Generator & Offline WAV Player dialog.
 */
@Composable
fun AudioOverviewDialog(
  notebooks: List<NotebookMeta>,
  isBusy: Boolean,
  generatedScript: String,
  generatedWavFile: File?,
  onGenerateOverview: (Set<String>) -> Unit,
  onDismiss: () -> Unit,
) {
  val selectedIds = remember { mutableStateListOf<String>() }
  var player by remember { mutableStateOf<MediaPlayer?>(null) }
  var isPlaying by remember { mutableStateOf(false) }
  var isPrepared by remember(generatedWavFile) { mutableStateOf(false) }

  DisposableEffect(generatedWavFile) {
    onDispose {
      runCatching { player?.release() }
      player = null
      isPlaying = false
      isPrepared = false
    }
  }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("🎙 AI 音声概要（ポッドキャスト復習）", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold) },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.verticalScroll(rememberScrollState())) {
        Text("通学中に聴いて復習したいノートを選択してください:", style = MaterialTheme.typography.bodySmall)
        if (notebooks.isEmpty()) Text("先にノートを作成するか、資料を取り込んでください。")
        var filter by remember { mutableStateOf("") }
        if (notebooks.size > 12) OutlinedTextField(filter,{ filter = it },label = { Text("ノートを探す") },singleLine = true)
        val choices = notebooks.filter { it.title.contains(filter.trim(),ignoreCase = true) }
        var limit by remember(filter) { mutableStateOf(12) }
        if (choices.isEmpty() && filter.isNotBlank()) TextButton({ filter = "" }) { Text("一致なし　検索を解除") }
        choices.take(limit).forEach { nb ->
          val checked = nb.id in selectedIds
          Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Checkbox(
              checked = checked,
              onCheckedChange = { c ->
                if (c) selectedIds += nb.id else selectedIds.remove(nb.id)
              },
            )
            Text(nb.title, style = MaterialTheme.typography.bodySmall, maxLines = 1)
          }
        }
        if (choices.size > limit) TextButton({ limit += 12 }) { Text("さらに表示") }
        Text("要約するノート　${selectedIds.size}冊")
        Text("生成時に通信します。先頭8ページまでの認識済み文字・テキスト・付箋と文書本文を使用。画像・録音・PDF原本は送りません。",style=MaterialTheme.typography.bodySmall)
        notebooks.filter { it.id in selectedIds }.forEach { book ->
          val n=book.pageIds.size
          Text(book.title + if(n==0) "　本文のみ" else "　P1〜${minOf(n,8)}" + if(n>8) "（P9〜$n は除外）" else "")
        }
        Button(
          enabled = selectedIds.isNotEmpty() && !isBusy,
          onClick = { onGenerateOverview(selectedIds.toSet()) },
          modifier = Modifier.fillMaxWidth(),
        ) {
          Text(if (isBusy) "ポッドキャスト台本・音声を生成中..." else "音声概要を生成する")
        }

        if (generatedWavFile != null && generatedWavFile.exists()) {
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            FilledTonalButton(onClick = {
              if (isPlaying) {
                runCatching { player?.pause() }
                isPlaying = false
              } else if (isPrepared && player != null) {
                runCatching {
                  player?.start()
                  isPlaying = true
                }
              } else {
                isPrepared = false
                runCatching { player?.release() }
                player = MediaPlayer().apply {
                  setDataSource(generatedWavFile.absolutePath)
                  setOnPreparedListener { mp ->
                    isPrepared = true
                    mp.start()
                    isPlaying = true
                  }
                  setOnCompletionListener { isPlaying = false }
                  setOnErrorListener { _, _, _ ->
                    isPlaying = false
                    isPrepared = false
                    true
                  }
                  prepareAsync()
                }
              }
            }) { Text(if (isPlaying) "⏸ 一時停止" else "▶ ポッドキャスト再生") }
          }
        }
        if (generatedScript.isNotBlank()) {
          HorizontalDivider()
          Text(generatedScript, style = MaterialTheme.typography.bodySmall)
        }
      }
    },
    confirmButton = { TextButton(onClick = onDismiss) { Text("閉じる") } },
  )
}

/**
 * G-42: Wear OS Companion Voice Memo Auto-Sync Control & Manual Watch Audio Import dialog.
 */
@Composable
fun WearVoiceSyncDialog(
  transferring: Boolean = false,
  retry: (() -> Unit)? = null,
  autoSyncEnabled: Boolean,
  onToggleAutoSync: (Boolean) -> Unit,
  onImportWatchAudioFile: () -> Unit,
  onSimulateQuickVoiceMemo: (title: String, transcript: String) -> Unit,
  onDismiss: () -> Unit,
) {
  var quickTitle by remember { mutableStateOf("") }
  var quickTranscript by remember { mutableStateOf("") }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("⌚ スマートウォッチ (Wear OS) 音声メモ連携", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold) },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.verticalScroll(rememberScrollState())) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
          Text("コンパニオン受信の自動ノート保存", modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
          Switch(checked = autoSyncEnabled, onCheckedChange = onToggleAutoSync)
        }
        val last = androidx.compose.ui.platform.LocalContext.current.getSharedPreferences("recent_actions", 0).getLong("watch", 0)
        val received = androidx.compose.ui.platform.LocalContext.current.getSharedPreferences("recent_actions", 0).getLong("watch_received", 0)
        Text("時計で送信待ちの録音は時計側で確認してください。以下はこの端末の状態です。")
        Text(if (transferring) "転送　音声ファイルを取り込み中…" else if (retry != null) "端末への保存待ち・再試行できます" else "転送　待機中")
        Text(if (received == 0L) "時計からの自動受信履歴なし" else "受信して端末に保存済み　" + java.text.DateFormat.getDateTimeInstance().format(java.util.Date(received)))
        Text(if (last == 0L) "音声ファイルの取込履歴なし" else "最終取込　" + java.text.DateFormat.getDateTimeInstance().format(java.util.Date(last)))
        if (retry != null) TextButton({ retry(); onDismiss() }) { Text("前回のファイルを再試行") }
        Text("Wear 端末の録音音声を取り込むと、日付見出し＋AI文字起こし付きで『Wear 音声メモ』へ保存されます。", style = MaterialTheme.typography.bodySmall)
        Button(onClick = { onImportWatchAudioFile(); onDismiss() }, modifier = Modifier.fillMaxWidth()) {
          Text("ウォッチ録音ファイルを手動取込")
        }
        HorizontalDivider()
        OutlinedTextField(value = quickTitle, onValueChange = { quickTitle = it }, label = { Text("手動で受け取るメモの件名") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(value = quickTranscript, onValueChange = { quickTranscript = it }, label = { Text("文字起こし本文") }, minLines = 2, modifier = Modifier.fillMaxWidth())
        FilledTonalButton(
          enabled = quickTranscript.isNotBlank(),
          onClick = {
            onSimulateQuickVoiceMemo(quickTitle.ifBlank { "移動中アイデア" }, quickTranscript)
            quickTitle = ""; quickTranscript = ""
          },
          modifier = Modifier.fillMaxWidth(),
        ) { Text("このメモを受信して保存") }
      }
    },
    confirmButton = { TextButton(onClick = onDismiss) { Text("閉じる") } },
  )
}

/**
 * G-13: Screen Off Memo & Translucent Floating Mini Memo Overlay launcher dialog.
 */
@Composable
fun ScreenOffAndOverlayControlDialog(
  hasOverlayPermission: Boolean,
  initialOpacity: Float,
  onSaveOpacity: (Float) -> Unit,
  onLaunchScreenOffMemo: () -> Unit,
  onRequestOverlayPermission: () -> Unit,
  onStartFloatingMiniMemo: () -> Unit,
  onStopFloatingMiniMemo: () -> Unit,
  onDismiss: () -> Unit,
) {
  var opacity by remember(initialOpacity) { mutableFloatStateOf(initialOpacity.coerceIn(0.25f, 1f)) }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("📝 オフ画面メモ ＆ 透過フローティングミニ窓", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold) },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.verticalScroll(rememberScrollState())) {
        val recent = androidx.compose.ui.platform.LocalContext.current.getSharedPreferences("recent_actions", 0)
        Text("各メモは指定ノートの新しいページに保存します。未保存の線は閉じる前に保存してください。")
        listOf("オフ画面メモ", "フローティングメモ").forEach { key ->
          Text("$key　" + recent.getString(key, "保存履歴なし"), style = MaterialTheme.typography.bodySmall)
        }
        var overlay by remember { mutableStateOf(false) }
        Row {
          TextButton({ overlay = false }) { Text("画面オフ") }
          TextButton({ overlay = true }) { Text("ほかのアプリの上") }
        }
        if (!overlay) {
        Text("画面オフで書く（黒い用紙）", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
        Button(onClick = { onLaunchScreenOffMemo(); onDismiss() }, modifier = Modifier.fillMaxWidth()) {
          Text("オフ画面メモ（黒画面即起動）を開く")
        }
        } else {
        Text("別のアプリを見ながら書く（重ねて表示する権限が必要）", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
        Text("ミニ窓透過度: ${(opacity * 100).toInt()}%", style = MaterialTheme.typography.bodySmall)
        Slider(value = opacity, onValueChange = { opacity = it }, valueRange = 0.25f..1f, onValueChangeFinished = { onSaveOpacity(opacity) })
        if (!hasOverlayPermission) {
          FilledTonalButton(onClick = onRequestOverlayPermission, modifier = Modifier.fillMaxWidth()) {
            Text("「他のアプリの上に重ねて表示」権限を許可する")
          }
        } else {
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            Button(onClick = { onStartFloatingMiniMemo(); onDismiss() }, modifier = Modifier.weight(1f)) { Text("ミニメモ窓を表示") }
            OutlinedButton(onClick = onStopFloatingMiniMemo, modifier = Modifier.weight(1f)) { Text("終了") }
          }
        }
        }
      }
    },
    confirmButton = { TextButton(onClick = onDismiss) { Text("閉じる") } },
  )
}

/**
 * N-08: 4-Rating FSRS Active Recall Review Control Bar with Retrievability % readout.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FsrsFourRatingRow(
  retrievabilityFraction: Float,
  onRate: (FsrsRating) -> Unit,
) {
  Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
    Text(
      "現在の記憶保持率 (Retrievability): ${(retrievabilityFraction * 100f).toInt()}%",
      style = MaterialTheme.typography.labelMedium,
      fontWeight = FontWeight.Bold,
    )
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
      listOf(
        FsrsRating.AGAIN to Color(0xFFDC2626),
        FsrsRating.HARD to Color(0xFFD97706),
        FsrsRating.GOOD to Color(0xFF059669),
        FsrsRating.EASY to Color(0xFF0284C7),
      ).forEach { (rating, col) ->
        Button(
          onClick = { onRate(rating) },
          colors = ButtonDefaults.buttonColors(containerColor = col),
          shape = RoundedCornerShape(10.dp),
        ) {
          Text("${rating.label} (${rating.stabilityFactorHint})", style = MaterialTheme.typography.labelSmall)
        }
      }
    }
  }
}
