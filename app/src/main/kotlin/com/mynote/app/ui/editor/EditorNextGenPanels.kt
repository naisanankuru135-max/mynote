package com.mynote.app.ui.editor

import android.annotation.SuppressLint
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AccountTree
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DragIndicator
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.mynote.app.data.MindMapNode
import kotlin.math.roundToInt

/**
 * Item 08: Draggable pop-up mini scratchpad floating over the current page.
 */
@Composable
fun PopupMiniNoteOverlay(
  reviewCount: Int,
  onCard: (String, String) -> Unit,
  onReview: () -> Unit,
  noteText: String,
  onTextChange: (String) -> Unit,
  onInsertAsTextBox: () -> Unit,
  onClose: () -> Unit,
) {
  var offsetX by remember { mutableFloatStateOf(24f) }
  var offsetY by remember { mutableFloatStateOf(160f) }

  Surface(
    shape = RoundedCornerShape(16.dp),
    tonalElevation = 6.dp,
    shadowElevation = 10.dp,
    color = MaterialTheme.colorScheme.surface,
    modifier = Modifier
      .offset { IntOffset(offsetX.roundToInt(), offsetY.roundToInt()) }
      .width(290.dp),
  ) {
    Column(modifier = Modifier.padding(10.dp)) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
          .fillMaxWidth()
          .pointerInput(Unit) {
            detectDragGestures { change, drag ->
              change.consume()
              offsetX = (offsetX + drag.x).coerceIn(0f, 600f)
              offsetY = (offsetY + drag.y).coerceIn(60f, 900f)
            }
          },
      ) {
        Icon(Icons.Default.DragIndicator, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(modifier = Modifier.width(4.dp))
        Text(
          "ミニ暗記・メモ窓",
          style = MaterialTheme.typography.labelLarge,
          fontWeight = FontWeight.Bold,
          modifier = Modifier.weight(1f),
        )
        IconButton(onClick = onClose, modifier = Modifier.size(48.dp)) {
          Icon(Icons.Default.Close, contentDescription = "閉じる", modifier = Modifier.size(18.dp))
        }
      }
      Spacer(modifier = Modifier.height(4.dp))
      OutlinedTextField(
        value = noteText,
        onValueChange = onTextChange,
        placeholder = { Text("公式・用語のメモを書き留める…") },
        supportingText = { Text("このページに貼り付けると下書きは空になります") },
        minLines = 3,
        maxLines = 6,
        modifier = Modifier.fillMaxWidth(),
      )
      Spacer(modifier = Modifier.height(6.dp))
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.End,
      ) {
        var card by remember { mutableStateOf(false) }
        if (card) {
          var question by remember { mutableStateOf("") }
          var answer by remember { mutableStateOf(noteText.trim().takeIf { it.length <= 12 && !it.contains('\n') }.orEmpty()) }
          androidx.compose.material3.AlertDialog(onDismissRequest = { card = false }, title = { Text("暗記カードを作成") },
            text = {
              Column {
                OutlinedTextField(question, { question = it }, singleLine = true, label = { Text("問題（12文字まで）") }, isError = question.length > 12)
                OutlinedTextField(answer, { answer = it }, singleLine = true, label = { Text("答え（12文字まで）") }, isError = answer.length > 12)
                Text("このページに答えを隠して貼ります。メモは残ります。")
              }
            },
            confirmButton = { androidx.compose.material3.TextButton({
              card = false
              onCard(question.trim(), answer.trim())
            }, enabled = question.isNotBlank() && answer.isNotBlank() && question.length <= 12 && answer.length <= 12) { Text("1枚作成") } },
            dismissButton = { androidx.compose.material3.TextButton({ card = false }) { Text("キャンセル") } })
        }
        androidx.compose.material3.TextButton({ if (reviewCount == 0) card = true else onReview() }) {
          Text(if (reviewCount == 0) "暗記カード作成" else "答えを開閉 $reviewCount 件")
        }
        FilledTonalButton(
          onClick = onInsertAsTextBox,
          enabled = noteText.isNotBlank(),
        ) {
          Text("本文へ貼付")
        }
      }
    }
  }
}

/**
 * Item 20: Dedicated split-screen Mind Map attached to each PDF/notebook.
 * Every node carries a backlink to its source page for one-tap jumping.
 */
@Composable
fun PdfMindMapSidePanel(
  nodes: List<MindMapNode>,
  currentPageIndex: Int,
  onJumpToSource: (Int, Float) -> Unit,
  onAddNode: (title: String, excerpt: String, pageIndex: Int, parentId: String?) -> Unit,
  reconnect:(String)->Unit,
  onDeleteNode: (String) -> Unit,
  onClose: () -> Unit,
  modifier: Modifier = Modifier,
) {
  var titleInput by remember { mutableStateOf("") }
  var excerptInput by remember { mutableStateOf("") }
  var selectedNode by remember { mutableStateOf<String?>(null) }
  var selectedParentId by remember { mutableStateOf<String?>(null) }

  Surface(
    tonalElevation = 3.dp,
    shadowElevation = 6.dp,
    modifier = modifier
      .fillMaxHeight()
      .border(1.dp, MaterialTheme.colorScheme.outlineVariant),
  ) {
    Column(
      modifier = Modifier
        .fillMaxSize()
        .padding(top = 12.dp, start = 12.dp, end = 12.dp, bottom = 14.dp),
    ) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Default.AccountTree, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        Spacer(modifier = Modifier.width(6.dp))
        Text(
          "マインドマップ (${nodes.size})",
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.Bold,
          modifier = Modifier.weight(1f),
        )
        DockTools(onClose)
      }
      Text(
        "項目を押すと元のページへ、＋を押すとその下に枝を追加できます",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      Spacer(modifier = Modifier.height(8.dp))

      LazyColumn(
        modifier = Modifier
          .fillMaxWidth()
          .weight(1f),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        if (nodes.isEmpty()) {
          item {
            Text(
              "投げ縄選択から「マップへ抜粋」または下のフォームからカードを追加できます。",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.padding(vertical = 12.dp),
            )
          }
        }
        items(nodes, key = { it.id }) { node ->
          val ink = if (Color(node.colorHex).luminance() > .179f) Color.Black else Color.White
          val parentTitle = nodes.firstOrNull { it.id == node.parentId }?.title
          Surface(
            color = Color(node.colorHex),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
              .fillMaxWidth()
              .clickable { selectedNode = node.id; if(node.sourcePageIndex>=0) onJumpToSource(node.sourcePageIndex, node.sourceWorldY) },
          ) {
            Column(modifier = Modifier.padding(10.dp)) {
              Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                  (if (node.sourcePageIndex < 0) "参照元を削除済み" else "P.${node.sourcePageIndex + 1}") + (if (currentPageIndex == node.sourcePageIndex) " · 表示中" else "") + (if (node.id == selectedNode) " ✓" else ""),
                  style = MaterialTheme.typography.labelSmall,
                  fontWeight = FontWeight.Bold,
                  color = MaterialTheme.colorScheme.primary,
                  modifier = Modifier
                    .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.85f), RoundedCornerShape(4.dp))
                    .padding(horizontal = 6.dp, vertical = 2.dp),
                )
                if (nodes.size == 1) Text(if (selectedParentId == node.id) "下で入力" else "枝を追加 →",color=ink)
                if (!parentTitle.isNullOrBlank()) {
                  Spacer(modifier = Modifier.width(6.dp))
                  Text(
                    "↳ $parentTitle",
                    style = MaterialTheme.typography.labelSmall,
                    color = ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                  )
                } else {
                  Spacer(modifier = Modifier.weight(1f))
                }
                IconButton(
                  onClick = { selectedParentId = if (selectedParentId == node.id) null else node.id },
                  modifier = Modifier.size(48.dp),
                ) {
                  Icon(
                    if (selectedParentId == node.id) Icons.Default.Close else Icons.Default.Add,
                    contentDescription = if (selectedParentId == node.id) "親ノードを解除" else "この項目に枝を追加",
                    tint = ink,
                    modifier = Modifier.size(16.dp),
                  )
                }
                DeleteItem("カード", node.id, node.title) {
                  if (selectedParentId == node.id) selectedParentId = null
                  onDeleteNode(node.id)
                }
              }
              Spacer(modifier = Modifier.height(4.dp))
              if(node.sourcePageIndex<0 || selectedNode==node.id)
                TextButton({reconnect(node.id)}){Text("現在のページ P.${currentPageIndex+1} に再接続")}
              Text(
                node.title,
                fontWeight = FontWeight.Bold,
                color = ink,
              )
              if (node.excerptText.isNotBlank()) {
                Text(
                  node.excerptText,
                  style = MaterialTheme.typography.bodySmall,
                  color = ink,
                  maxLines = 3,
                  overflow = TextOverflow.Ellipsis,
                )
              }
            }
          }
        }
      }

      HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
      if (selectedParentId != null) {
        val pName = nodes.firstOrNull { it.id == selectedParentId }?.title.orEmpty()
        Text(
          "親ノード: $pName (タップして解除)",
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.primary,
          modifier = Modifier
            .clickable { selectedParentId = null }
            .padding(bottom = 4.dp),
        )
      }
      OutlinedTextField(
        value = titleInput,
        onValueChange = { titleInput = it },
        label = { Text("見出し (P.${currentPageIndex + 1}に紐付け)") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
      )
      Spacer(modifier = Modifier.height(4.dp))
      OutlinedTextField(
        value = excerptInput,
        onValueChange = { excerptInput = it },
        label = { Text("抜粋メモ（任意）") },
        maxLines = 2,
        modifier = Modifier.fillMaxWidth(),
      )
      Spacer(modifier = Modifier.height(6.dp))
      Button(
        onClick = {
          if (titleInput.isNotBlank()) {
            onAddNode(titleInput.trim(), excerptInput.trim(), currentPageIndex, selectedParentId)
            titleInput = ""
            excerptInput = ""
          }
        },
        enabled = titleInput.isNotBlank(),
        modifier = Modifier.align(Alignment.End),
      ) {
        Text(if (selectedParentId != null) "枝を追加" else if (nodes.isEmpty()) "最初の項目を作成" else "項目を追加")
      }
    }
  }
}

/**
 * Item 23: Integrated split-screen mini browser inside the editor.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun MiniBrowserSidePanel(
  initialQueryOrUrl: String,
  onPasteUrlToNote: (String) -> Unit,
  onClose: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val normalizeTarget: (String) -> String = { raw ->
    val trimmed = raw.trim()
    when {
      trimmed.isBlank() -> "https://ja.wikipedia.org/"
      trimmed.startsWith("http://") || trimmed.startsWith("https://") -> trimmed
      trimmed.contains('.') && !trimmed.contains(' ') -> "https://$trimmed"
      else -> "https://www.google.com/search?q=${java.net.URLEncoder.encode(trimmed, "UTF-8")}"
    }
  }

  var urlInput by remember(initialQueryOrUrl) { mutableStateOf(normalizeTarget(initialQueryOrUrl)) }
  var currentUrl by remember(initialQueryOrUrl) { mutableStateOf(normalizeTarget(initialQueryOrUrl)) }
  var webViewRef by remember { mutableStateOf<WebView?>(null) }
  var loadProgress by remember { mutableIntStateOf(100) }

  Surface(
    tonalElevation = 3.dp,
    shadowElevation = 6.dp,
    modifier = modifier
      .fillMaxHeight()
      .border(1.dp, MaterialTheme.colorScheme.outlineVariant),
  ) {
    Column(
      modifier = Modifier
        .fillMaxSize()
        .padding(top = 64.dp),
    ) {
      fun openAddress() {
        val dest = normalizeTarget(urlInput)
        currentUrl = dest
        webViewRef?.loadUrl(dest)
      }
      Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        OutlinedTextField(
          value = urlInput,
          onValueChange = { urlInput = it },
          singleLine = true,
          placeholder = { Text("URLまたは検索語") },
          keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(imeAction = androidx.compose.ui.text.input.ImeAction.Go),
          keyboardActions = androidx.compose.foundation.text.KeyboardActions(onGo = { openAddress() }),
          modifier = Modifier.weight(1f),
        )
        HintButton("開く", { openAddress() }) {
          Icon(Icons.Default.Refresh, contentDescription = "開く")
        }
      }
      Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        HintButton("戻る", { webViewRef?.goBack() }) {
          Icon(Icons.AutoMirrored.Filled.ArrowBack, "戻る")
        }
        Spacer(Modifier.weight(1f))
        HintButton("URLをノートへ貼付", { onPasteUrlToNote(webViewRef?.url ?: currentUrl) }) {
          Icon(Icons.Default.ContentCopy, "URLをノートへ貼付")
        }
        HintButton("閉じる", onClose) { Icon(Icons.Default.Close, "閉じる") }
      }

      if (loadProgress in 1..99) {
        LinearProgressIndicator(
          progress = { loadProgress / 100f },
          modifier = Modifier.fillMaxWidth().height(2.dp),
        )
      }

      AndroidView(
        factory = { ctx ->
          WebView(ctx).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.allowFileAccess = false
            settings.allowContentAccess = false
            settings.useWideViewPort = true
            settings.loadWithOverviewMode = true
            settings.builtInZoomControls = true
            settings.displayZoomControls = false
            webChromeClient = object : WebChromeClient() {
              override fun onProgressChanged(view: WebView?, newProgress: Int) {
                loadProgress = newProgress
              }
            }
            webViewClient = object : WebViewClient() {
              override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                val u = request?.url?.toString().orEmpty()
                if (u.startsWith("http://") || u.startsWith("https://")) {
                  urlInput = u
                  currentUrl = u
                  return false
                }
                return true
              }

              override fun onPageFinished(view: WebView?, url: String?) {
                if (!url.isNullOrBlank()) {
                  urlInput = url
                  currentUrl = url
                }
              }
            }
            loadUrl(currentUrl)
            webViewRef = this
          }
        },
        onRelease = { wv ->
          wv.stopLoading()
          wv.loadUrl("about:blank")
          wv.clearHistory()
          wv.removeAllViews()
          wv.destroy()
          if (webViewRef === wv) webViewRef = null
        },
        modifier = Modifier
          .fillMaxWidth()
          .weight(1f),
      )
    }
  }
}

/**
 * Item 32: On-device real-time Speech-to-Text caption panel with one-tap insertion and AI summary.
 */
@Composable
fun LiveCaptionSummaryPanel(
  isListening: Boolean,
  transcript: String,
  isSummarizing: Boolean,
  onStartStop: () -> Unit,
  onClear: () -> Unit,
  onInsertTranscriptToPage: () -> Unit,
  onSummarizeWithAi: () -> Unit,
  onClose: () -> Unit,
  statusHint: String = "",
  saveState: String = "",
  kanariaModelState: com.mynote.app.data.KanariaModelState = com.mynote.app.data.KanariaModelState(isInstalled = true),
  onDownloadModel: () -> Unit = {},
  onCancelDownload: () -> Unit = {},
  onGenerateQuiz: () -> Unit = {},
) {
  Surface(
    shape = RoundedCornerShape(16.dp),
    tonalElevation = 6.dp,
    shadowElevation = 8.dp,
    modifier = Modifier
      .fillMaxWidth()
      .padding(horizontal = 16.dp, vertical = 10.dp),
  ) {
    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
          Icons.Default.Mic,
          contentDescription = null,
          tint = if (isListening) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
        )
        Spacer(modifier = Modifier.width(6.dp))
        Column(modifier = Modifier.weight(1f)) {
          Text(
            if (isListening) "Kanaria v1.0 文字起こし中…" else "オフライン音声文字起こし (Kanaria v1.0)",
            fontWeight = FontWeight.Bold,
          )
          if (statusHint.isNotBlank()) {
            Text(
              text = statusHint,
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
        IconButton(onClick = onClose, modifier = Modifier.size(48.dp)) {
          Icon(Icons.Default.Close, contentDescription = "閉じる", modifier = Modifier.size(18.dp))
        }
      }

      var pasted by remember { mutableStateOf("") }
      if (transcript.isBlank()) pasted = ""
      Text(when {
        isListening -> "文字起こし中　停止して内容を確認"
        kanariaModelState.isDownloading -> "モデル準備中"
        !kanariaModelState.isInstalled -> "モデル未準備"
        else -> "停止中"
      })
      if (transcript.isNotBlank()) Text(when {
        pasted.isBlank() -> "今回の文字起こし　${transcript.length}文字"
        transcript.startsWith(pasted) -> "$saveState　${pasted.trim().length} / ${transcript.trim().length}文字"
        else -> "貼付後に内容が更新されています"
      },style=MaterialTheme.typography.bodySmall)
      if (!kanariaModelState.isInstalled) {
        val totalMb = (kanariaModelState.totalBytes / (1024 * 1024)).coerceAtLeast(1L)
        val dlMb = (kanariaModelState.downloadedBytes / (1024 * 1024))
        Surface(
          color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f),
          shape = RoundedCornerShape(10.dp),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (kanariaModelState.isDownloading) {
              LinearProgressIndicator(
                progress = { kanariaModelState.progressFraction },
                modifier = Modifier.fillMaxWidth(),
              )
              Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
              ) {
                Text("ダウンロード中: ${dlMb}/${totalMb} MB", style = MaterialTheme.typography.labelSmall)
                TextButton(onClick = onCancelDownload) { Text("キャンセル") }
              }
            } else {
              Text(
                "オフライン認識には Kanaria v1.0 モデル（約${totalMb}MB）の初回取得が必要です",
                style = MaterialTheme.typography.labelSmall,
              )
              kanariaModelState.errorMessage?.let { err ->
                Text(err, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
              }
              FilledTonalButton(onClick = onDownloadModel) {
                Text("モデルをダウンロード")
              }
            }
          }
        }
      }

      Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier
          .fillMaxWidth()
          .heightIn(min = 68.dp, max = 140.dp),
      ) {
        Text(
          transcript.ifBlank { "開始を押して話すと Kanaria v1.0 が端末内で文字起こしします…" },
          style = MaterialTheme.typography.bodySmall,
          color = if (transcript.isBlank()) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
          modifier = Modifier
            .verticalScroll(rememberScrollState())
            .padding(10.dp),
        )
      }

      FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        FilledTonalButton(
          onClick = onStartStop,
          enabled = isListening || kanariaModelState.isInstalled,
        ) {
          Icon(
            if (isListening) Icons.Default.Stop else Icons.Default.Mic,
            contentDescription = null,
            modifier = Modifier.size(16.dp),
          )
          Spacer(modifier = Modifier.width(4.dp))
          Text(if (isListening) "停止" else "開始")
        }
        OutlinedButton(onClick = { onInsertTranscriptToPage(); pasted = transcript }, enabled = transcript.isNotBlank() && saveState != "本文を保存中…") {
          Text("ページへ貼付")
        }
        Button(
          onClick = onSummarizeWithAi,
          enabled = transcript.isNotBlank() && !isSummarizing,
        ) {
          if (isSummarizing) {
            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
          } else {
            Text("AI要約")
          }
        }
        OutlinedButton(
          onClick = onGenerateQuiz,
          enabled = transcript.isNotBlank() && !isSummarizing,
        ) {
          Text("AI問題")
        }
        if (transcript.isNotBlank()) {
          TextButton(onClick = onClear) { Text("クリア") }
        }
      }
    }
  }
}

/**
 * Item 33: In-app AI Assistant bottom sheet powered by Gemini Function Calling.
 * Destructive actions require explicit confirmation; other executed actions support Undo.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AiAgentChatSheet(
  isRunning: Boolean,
  replyLog: List<String>,
  pendingDeleteConfirmation: Boolean,
  onSendPrompt: (String) -> Unit,
  onConfirmDeletePage: () -> Unit,
  onCancelDeletePage: () -> Unit,
  onUndoLast: () -> Unit,
  onDismiss: () -> Unit,
) {
  var prompt by remember { mutableStateOf("") }
  val quickSuggestions = listOf(
    "赤いペンに切り替えて",
    "次のページを方眼で挿入",
    "3行4列の表を作成",
    "ポモドーロ25分開始",
    "暗記テープを切り替え",
  )

  ModalBottomSheet(onDismissRequest = onDismiss) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .heightIn(min = 320.dp, max = 560.dp)
        .padding(horizontal = 20.dp, vertical = 8.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        Spacer(modifier = Modifier.width(8.dp))
        Text("AI操作アシスタント", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
        TextButton(onClick = onUndoLast) {
          Text("直前をUndo")
        }
      }

      FlowRow(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        quickSuggestions.forEach { chip ->
          AssistChip(
            onClick = { onSendPrompt(chip) },
            label = { Text(chip, maxLines = 1) },
          )
        }
      }

      LazyColumn(
        modifier = Modifier
          .fillMaxWidth()
          .weight(1f)
          .background(MaterialTheme.colorScheme.surfaceContainerLowest, RoundedCornerShape(12.dp))
          .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        if (replyLog.isEmpty()) {
          item {
            Text(
              "自然言語でアプリ内のツール切替・ページ追加・表挿入・分割検索などを実行できます。",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
        items(replyLog) { entry ->
          Text(entry, style = MaterialTheme.typography.bodySmall)
        }
      }

      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        OutlinedTextField(
          value = prompt,
          onValueChange = { prompt = it },
          placeholder = { Text("例: 2カラム比較の表を作って") },
          singleLine = true,
          modifier = Modifier.weight(1f),
        )
        Button(
          onClick = {
            if (prompt.isNotBlank()) {
              onSendPrompt(prompt.trim())
              prompt = ""
            }
          },
          enabled = prompt.isNotBlank() && !isRunning,
        ) {
          if (isRunning) {
            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
          } else {
            Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "送信")
          }
        }
      }
      Spacer(modifier = Modifier.height(10.dp))
    }
  }

  if (pendingDeleteConfirmation) {
    AlertDialog(
      onDismissRequest = onCancelDeletePage,
      title = { Text("ページ削除の確認") },
      text = { Text("AIアシスタントが「現在ページの削除」を提案しています。実行してよろしいですか？") },
      confirmButton = {
        Button(onClick = onConfirmDeletePage) { Text("削除する") }
      },
      dismissButton = {
        TextButton(onClick = onCancelDeletePage) { Text("キャンセル") }
      },
    )
  }
}

/**
 * Item 21: Cross-Notebook AI QA Dialog searching across all notebooks & PDFs with page citations.
 */
@Composable
fun CrossNotebookAiSheet(
  isQuerying: Boolean,
  answerText: String?,
  errorMessage: String?,
  onAskQuestion: (String) -> Unit,
  onDismiss: () -> Unit,
) {
  var question by remember { mutableStateOf("") }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        Spacer(modifier = Modifier.width(6.dp))
        Text("全ノート横断AI質問")
      }
    },
    text = {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .heightIn(max = 420.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        OutlinedTextField(
          value = question,
          onValueChange = { question = it },
          label = { Text("全ノート・PDFから質問する") },
          placeholder = { Text("例: 微分と積分の違いをまとめたページは？") },
          minLines = 2,
          maxLines = 3,
          modifier = Modifier.fillMaxWidth(),
        )
        errorMessage?.let {
          Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
        }
        if (isQuerying) {
          Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
            Text("全ノートを検索して回答を生成中…", style = MaterialTheme.typography.bodySmall)
          }
        }
        answerText?.let { ans ->
          Surface(
            color = MaterialTheme.colorScheme.surfaceContainerLowest,
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier
              .fillMaxWidth()
              .weight(1f, fill = false)
              .heightIn(max = 220.dp),
          ) {
            Text(
              ans,
              style = MaterialTheme.typography.bodySmall,
              modifier = Modifier
                .verticalScroll(rememberScrollState())
                .padding(10.dp),
            )
          }
        }
      }
    },
    confirmButton = {
      Button(
        onClick = { if (question.isNotBlank()) onAskQuestion(question.trim()) },
        enabled = question.isNotBlank() && !isQuerying,
      ) {
        Text("質問する")
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text("閉じる") }
    },
  )
}
