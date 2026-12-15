package com.mynote.app.ui.editor

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.RotateRight
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FindReplace
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RestoreFromTrash
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AlertDialog
import com.mynote.app.ui.ActionPanel
import com.mynote.app.ui.ActionDialog
import com.mynote.app.ui.PanelAction
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.graphics.createBitmap
import androidx.core.graphics.withSave
import androidx.ink.authoring.compose.InProgressStrokes
import androidx.ink.brush.Brush
import androidx.ink.rendering.android.canvas.CanvasStrokeRenderer
import androidx.ink.strokes.Stroke
import com.mynote.app.data.ClipboardEntry
import com.mynote.app.data.CustomStamp
import com.mynote.app.data.CustomTemplateItem
import com.mynote.app.data.EraserMode
import com.mynote.app.data.FingerTouchMode
import com.mynote.app.data.NotebookMeta
import com.mynote.app.data.PageLayoutMode
import com.mynote.app.data.PageMeta
import com.mynote.app.data.PaperTemplate
import com.mynote.app.data.PaperTexture
import com.mynote.app.data.PAPER_BG_COLOR_PRESETS
import com.mynote.app.data.StylusButtonAction
import com.mynote.app.data.TimedStroke
import com.mynote.app.data.ToolbarPosition
import com.mynote.app.data.ToolbarSkin
import kotlinx.coroutines.delay
import java.net.URLEncoder
import kotlin.math.roundToInt

/**
 * Page Overview Grid + Soft-Delete Restore + Reorder + Jump-to-Page (Spec Item 8).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PageOverviewSheet(
  pages: List<PageMeta>,
  deletedPages: List<PageMeta>,
  currentPageIndex: Int,
  onDismiss: () -> Unit,
  onSelectPage: (Int) -> Unit,
  onDuplicatePage: (Int) -> Unit,
  onRotatePage: (Int) -> Unit,
  onReorderPage: (Int, Int) -> Unit,
  onDeletePage: (Int) -> Unit,
  onRestoreDeletedPage: (String) -> Unit,
  bookmarkedPageIndices: Set<Int> = emptySet(),
) {
  var jumpInput by remember { mutableStateOf("") }
  var bookmarkedOnly by remember { mutableStateOf(false) }
  val indexedPages = remember(pages, bookmarkedOnly, bookmarkedPageIndices) {
    pages.mapIndexedNotNull { idx, page ->
      if (!bookmarkedOnly || idx in bookmarkedPageIndices) idx to page else null
    }
  }

  ModalBottomSheet(onDismissRequest = onDismiss) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 18.dp, vertical = 8.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Text("ページ一覧 (${pages.size}P)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
        OutlinedTextField(
          value = jumpInput,
          onValueChange = { if (it.length <= 4 && it.all(Char::isDigit)) jumpInput = it },
          placeholder = { Text("1〜${pages.size}") },
          singleLine = true,
          modifier = Modifier.width(88.dp),
        )
        FilledTonalButton(
          enabled = jumpInput.toIntOrNull()?.let { it in 1..pages.size } == true,
          onClick = {
            jumpInput.toIntOrNull()?.let { p ->
              onSelectPage(p - 1)
              onDismiss()
            }
          },
        ) { Text("移動") }
      }

      Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        FilterChip(
          selected = !bookmarkedOnly,
          onClick = { bookmarkedOnly = false },
          label = { Text("すべて (${pages.size})") },
        )
        FilterChip(
          selected = bookmarkedOnly,
          onClick = { bookmarkedOnly = true },
          label = { Text("ブックマーク付きのみ (${bookmarkedPageIndices.size})") },
        )
      }

      LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = 148.dp),
        modifier = Modifier
          .fillMaxWidth()
          .heightIn(max = 360.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        itemsIndexed(indexedPages, key = { _, pair -> pair.second.id }) { _, pair ->
          val idx = pair.first
          val page = pair.second
          val isCurrent = idx == currentPageIndex
          Surface(
            onClick = {
              onSelectPage(idx)
              onDismiss()
            },
            shape = RoundedCornerShape(12.dp),
            color = if (isCurrent) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
            border = if (isCurrent) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null,
          ) {
            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Text(
                  text = if (page.isCoverPage) "表紙 (0P)" else "P.${idx + 1}",
                  fontWeight = FontWeight.Bold,
                  style = MaterialTheme.typography.labelLarge,
                )
                if (page.rotationDegrees != 0) {
                  Text("${page.rotationDegrees}°", style = MaterialTheme.typography.labelSmall)
                }
              }
              Text(
                text = if (page.pdfPageIndex != null) "PDFページ" else (page.templateOverride?.displayName ?: "通常ページ"),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
              Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                IconButton(
                  enabled = idx > 0,
                  onClick = { onReorderPage(idx, idx - 1) },
                  modifier = Modifier.size(28.dp),
                ) { Icon(Icons.Default.ChevronLeft, contentDescription = "左へ移動", modifier = Modifier.size(16.dp)) }
                IconButton(
                  enabled = idx < pages.lastIndex,
                  onClick = { onReorderPage(idx, idx + 1) },
                  modifier = Modifier.size(28.dp),
                ) { Icon(Icons.Default.ChevronRight, contentDescription = "右へ移動", modifier = Modifier.size(16.dp)) }
                IconButton(onClick = { onDuplicatePage(idx) }, modifier = Modifier.size(28.dp)) {
                  Icon(Icons.Default.ContentCopy, contentDescription = "複製", modifier = Modifier.size(15.dp))
                }
                if (isCurrent) {
                  IconButton(onClick = { onRotatePage(idx) }, modifier = Modifier.size(28.dp)) {
                    Icon(Icons.AutoMirrored.Filled.RotateRight, contentDescription = "90度回転", modifier = Modifier.size(16.dp))
                  }
                }
                IconButton(
                  enabled = pages.size > 1,
                  onClick = { onDeletePage(idx) },
                  modifier = Modifier.size(28.dp),
                ) { Icon(Icons.Default.Delete, contentDescription = "削除", modifier = Modifier.size(15.dp)) }
              }
            }
          }
        }
      }

      if (deletedPages.isNotEmpty()) {
        HorizontalDivider()
        Text("削除されたページ（ゴミ箱: ${deletedPages.size}件）", style = MaterialTheme.typography.labelLarge)
        Row(
          modifier = Modifier.horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          deletedPages.forEachIndexed { idx, dp ->
            FilledTonalButton(onClick = { onRestoreDeletedPage(dp.id) }) {
              Icon(Icons.Default.RestoreFromTrash, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(Modifier.width(4.dp))
              Text("削除ページ #${idx + 1} 復元")
            }
          }
        }
      }

      Spacer(Modifier.height(12.dp))
    }
  }
}

/**
 * In-Notebook Text, Handwriting-Index, & Transcript Search + Bulk Replace Sheet (Spec Item 13).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InNoteSearchSheet(
  results: List<InNoteSearchHit>,
  pending: Boolean = false,
  failed: Boolean = false,
  onSearch: (String) -> Unit,
  onReplaceAll: (find: String, replace: String, ignoreCase: Boolean) -> Unit,
  onJumpToPage: (Int) -> Unit,
  onDismiss: () -> Unit,
) {
  var query by remember { mutableStateOf("") }
  var replaceWith by remember { mutableStateOf("") }
  var ignoreCase by remember { mutableStateOf(true) }
  var replace by remember { mutableStateOf(false) }
  var confirm by remember { mutableStateOf(false) }
  if (confirm) {
    AlertDialog(onDismissRequest = { confirm = false },
      title = { Text(if (replaceWith.isEmpty()) "一致する文字を削除しますか？" else "全ページを置換しますか？") },
      text = { Text("テキスト・付箋・表の「${query.trim()}」を" +
        (if (replaceWith.isEmpty()) "削除します。" else "「$replaceWith」に変更します。") +
        "手書き・PDFのハイライト・コメント・録音は変わりません。") },
      confirmButton = {
        TextButton(onClick = {
          confirm = false
          onReplaceAll(query.trim(), replaceWith, ignoreCase)
          onDismiss()
        }) { Text(if (replaceWith.isEmpty()) "文字を削除" else "置換する") }
      },
      dismissButton = { TextButton(onClick = { confirm = false }) { Text("キャンセル") } })
  }
  ActionDialog(onDismiss) {
    Column(
      modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Text("ノート内検索", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
        TextButton(onClick = { replace = !replace }) { Text(if (replace) "置換を閉じる" else "置換") }
        IconButton(onClick = onDismiss) { Icon(Icons.Default.Close, "閉じる") }
      }
      OutlinedTextField(
        value = query, onValueChange = { query = it; onSearch(it) },
        label = { Text("キーワード") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
        leadingIcon = { Icon(Icons.Default.Search, null) },
        trailingIcon = { if (query.isNotEmpty()) IconButton(onClick = { query = ""; onSearch("") }) {
          Icon(Icons.Default.Close, "検索をクリア")
        } },
      )
      if (replace) {
        OutlinedTextField(value = replaceWith, onValueChange = { replaceWith = it },
          label = { Text("置換後の文字（空欄なら削除）") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        Row(verticalAlignment = Alignment.CenterVertically) {
          Text("英字の大小を区別しない", style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
          Switch(checked = ignoreCase, onCheckedChange = { ignoreCase = it })
        }
        FilledTonalButton(enabled = !pending && !failed && query.isNotBlank() && results.isNotEmpty(),
          onClick = { confirm = true }, modifier = Modifier.fillMaxWidth()) { Text("置換内容を確認") }
      }
      when {
        query.isBlank() -> Text("手書き認識済みの文字や付箋、録音の文字起こしなどを探せます。")
        pending -> LinearProgressIndicator(Modifier.fillMaxWidth())
        failed -> TextButton(onClick = { onSearch(query) }) { Text("検索できませんでした。再試行") }
        results.isEmpty() -> Text("一致する箇所がありません。短い言葉で検索してみてください。")
        else -> Text("検索結果　${results.size}件", style = MaterialTheme.typography.labelLarge)
      }
      if (query.isNotBlank()) androidx.compose.foundation.lazy.LazyColumn(
        modifier = Modifier.fillMaxWidth().heightIn(max = 420.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        items(results.size) { index ->
          val hit = results[index]
          Surface(
            onClick = {
              onJumpToPage(hit.pageIndex)
              onDismiss()
            },
            shape = RoundedCornerShape(10.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Column(modifier = Modifier.padding(10.dp)) {
              Text("P.${hit.pageIndex + 1} ・ ${hit.sourceLabel}", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
              Text(hit.snippet, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
          }
        }
      }
      Spacer(Modifier.height(12.dp))
    }
  }
}

/**
 * Gemini Image Generation (Nano Banana), Sketch-to-Illustration, SVG Diagrams, Paper Templates,
 * and Quiz/Anki CSV Generator (Spec Items 24 & 31).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GeminiStudioSheet(
  hasApiKey: Boolean,
  aiBusy: Boolean,
  aiResponseText: String?,
  hasQuizCsv: Boolean,
  onDismiss: () -> Unit,
  onGenerateImage: (String) -> Unit,
  onPolishSketch: (String) -> Unit,
  onGenerateSvgDiagram: (String) -> Unit,
  onGenerateSvgTemplate: (String) -> Unit,
  onGenerateQuiz: () -> Unit,
  onExportQuizCsv: () -> Unit,
) {
  var prompt by remember { mutableStateOf("") }

  ModalBottomSheet(onDismissRequest = onDismiss) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .verticalScroll(rememberScrollState())
        .padding(horizontal = 20.dp, vertical = 10.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Text("Gemini AI スタジオ（画像・SVG・暗記クイズ）", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
      if (!hasApiKey) {
        Text(
          "ホーム右上の⚙設定から Gemini API キーを登録してください。",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.error,
        )
      }

      OutlinedTextField(
        value = prompt,
        onValueChange = { prompt = it },
        label = { Text("生成したいイラスト・図解・用紙テンプレートの内容") },
        placeholder = { Text("例: 細胞分裂の図解 / かわいい勉強ステッカー / 英語単語帳テンプレート") },
        minLines = 2,
        modifier = Modifier.fillMaxWidth(),
      )

      Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        Button(
          enabled = hasApiKey && !aiBusy && prompt.isNotBlank(),
          onClick = { onGenerateImage(prompt) },
          modifier = Modifier.weight(1f),
        ) {
          Icon(Icons.Default.Image, contentDescription = null, modifier = Modifier.size(16.dp))
          Spacer(Modifier.width(4.dp))
          Text("AI画像生成")
        }
        FilledTonalButton(
          enabled = hasApiKey && !aiBusy,
          onClick = { onPolishSketch(prompt.ifBlank { "手書き図を綺麗な解説イラストに" }) },
          modifier = Modifier.weight(1f),
        ) {
          Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
          Spacer(Modifier.width(4.dp))
          Text("ラフ清書")
        }
      }

      Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        FilledTonalButton(
          enabled = hasApiKey && !aiBusy && prompt.isNotBlank(),
          onClick = { onGenerateSvgDiagram(prompt) },
          modifier = Modifier.weight(1f),
        ) { Text("SVG図解生成") }
        OutlinedButton(
          enabled = hasApiKey && !aiBusy && prompt.isNotBlank(),
          onClick = { onGenerateSvgTemplate(prompt) },
          modifier = Modifier.weight(1f),
        ) { Text("SVG用紙生成") }
      }

      HorizontalDivider()
      Text("暗記テープ＆ページからクイズ自動生成", style = MaterialTheme.typography.labelLarge)
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        Button(
          enabled = hasApiKey && !aiBusy,
          onClick = onGenerateQuiz,
          modifier = Modifier.weight(1f),
        ) { Text("一問一答＆Anki生成") }
        if (hasQuizCsv) {
          FilledTonalButton(onClick = onExportQuizCsv) {
            Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(4.dp))
            Text("Anki CSV")
          }
        }
      }

      if (aiBusy) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
          Text("Gemini 生成中...", style = MaterialTheme.typography.bodySmall)
        }
      }

      if (!aiResponseText.isNullOrBlank()) {
        Surface(
          shape = RoundedCornerShape(12.dp),
          color = MaterialTheme.colorScheme.surfaceVariant,
          modifier = Modifier.fillMaxWidth(),
        ) {
          Text(aiResponseText, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(12.dp))
        }
      }
      Spacer(Modifier.height(14.dp))
    }
  }
}

/**
 * Interactive Handwriting Timelapse Playback + GIF/MP4 Export Sheet (Spec Item 34).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TimelapseSheet(
  pageWidthDp: Float,
  pageHeightDp: Float,
  strokes: List<TimedStroke>,
  onExportGif: () -> Unit,
  onExportMp4: () -> Unit,
  onDismiss: () -> Unit,
) {
  val ordered = remember(strokes) { strokes.sortedBy { it.timestampMs } }
  var progressCount by remember { mutableIntStateOf(ordered.size) }
  var isPlaying by remember { mutableStateOf(false) }
  var speedMultiplier by remember { mutableFloatStateOf(2f) }
  val renderer = remember { CanvasStrokeRenderer.create() }

  LaunchedEffect(isPlaying, ordered.size, speedMultiplier) {
    if (!isPlaying || ordered.isEmpty()) return@LaunchedEffect
    if (progressCount >= ordered.size) progressCount = 0
    while (isPlaying && progressCount < ordered.size) {
      val step = speedMultiplier.roundToInt().coerceIn(1, 5)
      progressCount = (progressCount + step).coerceAtMost(ordered.size)
      delay(65L)
    }
    if (progressCount >= ordered.size) isPlaying = false
  }

  ModalBottomSheet(onDismissRequest = onDismiss) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 20.dp, vertical = 10.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Text("手書きタイムラプス再生 ＆ 動画書き出し (${ordered.size}画)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)

      Surface(
        shape = RoundedCornerShape(12.dp),
        color = Color(0xFFFFFEFB),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
          .fillMaxWidth()
          .height(220.dp),
      ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
          val scale = minOf(size.width / pageWidthDp.coerceAtLeast(1f), size.height / pageHeightDp.coerceAtLeast(1f))
          val matrix = android.graphics.Matrix().apply {
            setScale(scale, scale)
            postTranslate((size.width - pageWidthDp * scale) / 2f, (size.height - pageHeightDp * scale) / 2f)
          }
          val nc = drawContext.canvas.nativeCanvas
          for (i in 0 until progressCount.coerceIn(0, ordered.size)) {
            nc.withSave {
              concat(matrix)
              renderer.draw(canvas = this, stroke = ordered[i].stroke, strokeToScreenTransform = matrix)
            }
          }
        }
      }

      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        IconButton(onClick = { isPlaying = !isPlaying }) {
          Icon(if (isPlaying) Icons.Default.Stop else Icons.Default.PlayArrow, contentDescription = null)
        }
        Slider(
          value = progressCount.toFloat(),
          onValueChange = {
            isPlaying = false
            progressCount = it.roundToInt()
          },
          valueRange = 0f..ordered.size.coerceAtLeast(1).toFloat(),
          modifier = Modifier.weight(1f),
        )
        TextButton(onClick = { speedMultiplier = if (speedMultiplier >= 4f) 1f else speedMultiplier * 2f }) {
          Text("${speedMultiplier.toInt()}x")
        }
      }

      Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        Button(
          enabled = ordered.isNotEmpty(),
          onClick = { onDismiss(); onExportGif() },
          modifier = Modifier.weight(1f),
        ) { Text("GIF書き出し") }
        FilledTonalButton(
          enabled = ordered.isNotEmpty(),
          onClick = { onDismiss(); onExportMp4() },
          modifier = Modifier.weight(1f),
        ) { Text("MP4動画書き出し") }
      }
      Spacer(Modifier.height(12.dp))
    }
  }
}

/**
 * Floating Magnified Zoom Writing Box with auto-advance on right margin (Spec Item 11).
 */
@Composable
fun ZoomWritingBoxOverlay(
  worldRect: Rect,
  currentBrush: Brush,
  existingStrokes: List<TimedStroke>,
  strokeRenderer: CanvasStrokeRenderer,
  onStrokesFinished: (List<Stroke>) -> Unit,
  onAdvanceRight: () -> Unit,
  onCarriageReturn: () -> Unit,
  onMoveTarget: (Float, Float) -> Unit,
  onClose: () -> Unit,
  modifier: Modifier = Modifier,
) {
  var boxWidthPx by remember { mutableFloatStateOf(1f) }

  Surface(
    modifier = modifier
      .fillMaxWidth()
      .padding(horizontal = 14.dp, vertical = 10.dp),
    shape = RoundedCornerShape(18.dp),
    tonalElevation = 8.dp,
    shadowElevation = 8.dp,
    border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary),
  ) {
    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Text("拡大鏡（右端に書くと自動送り）", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
          TextButton(onClick = { onMoveTarget(-40f, 0f) }) { Text("←") }
          TextButton(onClick = { onMoveTarget(40f, 0f) }) { Text("→") }
          TextButton(onClick = onAdvanceRight) { Text("送り") }
          TextButton(onClick = onCarriageReturn) { Text("改行") }
          IconButton(onClick = onClose, modifier = Modifier.size(28.dp)) {
            Icon(Icons.Default.Close, contentDescription = "閉じる", modifier = Modifier.size(16.dp))
          }
        }
      }

      Box(
        modifier = Modifier
          .fillMaxWidth()
          .height(155.dp)
          .clip(RoundedCornerShape(12.dp))
          .background(Color(0xFFFFFEFB))
          .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(12.dp)),
      ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
          boxWidthPx = size.width.coerceAtLeast(1f)
          val zoom = size.width / worldRect.width.coerceAtLeast(1f)
          val m = android.graphics.Matrix().apply {
            setScale(zoom, zoom)
            postTranslate(-worldRect.left * zoom, -worldRect.top * zoom)
          }
          val nc = drawContext.canvas.nativeCanvas
          existingStrokes.forEach { timed ->
            nc.withSave {
              concat(m)
              strokeRenderer.draw(canvas = this, stroke = timed.stroke, strokeToScreenTransform = m)
            }
          }
          // Right-edge 20% auto-advance indicator
          val zoneX = size.width * 0.80f
          drawRect(
            color = Color(0xFF0F766E).copy(alpha = 0.08f),
            topLeft = Offset(zoneX, 0f),
            size = androidx.compose.ui.geometry.Size(size.width * 0.20f, size.height),
          )
        }

        val scale = (boxWidthPx / worldRect.width.coerceAtLeast(1f)).coerceAtLeast(0.1f)
        val screenToWorld = androidx.compose.ui.graphics.Matrix().apply {
          translate(worldRect.left, worldRect.top)
          scale(1f / scale, 1f / scale, 1f)
        }
        val identity = androidx.compose.ui.graphics.Matrix()
        InProgressStrokes(
          defaultBrush = currentBrush,
          nextBrush = { currentBrush },
          pointerEventToWorldTransform = screenToWorld,
          strokeToWorldTransform = identity,
          onStrokesFinished = { finished ->
            onStrokesFinished(finished)
            val hitsRightZone = finished.any { s ->
              val box = s.shape.computeBoundingBox()
              box != null && box.xMax >= worldRect.left + worldRect.width * 0.80f
            }
            if (hitsRightZone) onAdvanceRight()
          },
        )
      }
    }
  }
}

/**
 * In-App Google Search Side Panel WebView with instant Web Link Card & Snapshot Image insertion
 * into the active notebook page (Spec Item 27).
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun InAppGoogleSearchPanel(
  initialQuery: String,
  onInsertLinkBookmark: (title: String, url: String) -> Unit,
  onInsertScreenClip: (Bitmap) -> Unit,
  onClose: () -> Unit,
  modifier: Modifier = Modifier,
) {
  var searchText by remember(initialQuery) { mutableStateOf(initialQuery) }
  var webViewRef by remember { mutableStateOf<WebView?>(null) }
  var currentUrl by remember { mutableStateOf("https://www.google.com/search?q=${URLEncoder.encode(initialQuery, "UTF-8")}") }
  var currentTitle by remember { mutableStateOf(initialQuery.ifBlank { "Google検索" }) }
  var loadProgress by remember { mutableIntStateOf(100) }

  Surface(
    modifier = modifier
      .width(360.dp)
      .fillMaxHeight(),
    tonalElevation = 10.dp,
    shadowElevation = 10.dp,
    shape = RoundedCornerShape(topStart = 20.dp, bottomStart = 20.dp),
  ) {
    Column(modifier = Modifier.fillMaxSize()) {
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        IconButton(onClick = { webViewRef?.goBack() }, modifier = Modifier.size(32.dp)) {
          Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "戻る", modifier = Modifier.size(18.dp))
        }
        IconButton(onClick = { webViewRef?.goForward() }, modifier = Modifier.size(32.dp)) {
          Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = "進む", modifier = Modifier.size(18.dp))
        }
        OutlinedTextField(
          value = searchText,
          onValueChange = { searchText = it },
          singleLine = true,
          placeholder = { Text("Google検索...") },
          modifier = Modifier.weight(1f),
        )
        IconButton(
          onClick = {
            val url = "https://www.google.com/search?q=${URLEncoder.encode(searchText, "UTF-8")}"
            currentUrl = url
            webViewRef?.loadUrl(url)
          },
          modifier = Modifier.size(32.dp),
        ) {
          Icon(Icons.Default.Search, contentDescription = "検索", modifier = Modifier.size(18.dp))
        }
        IconButton(onClick = onClose, modifier = Modifier.size(32.dp)) {
          Icon(Icons.Default.Close, contentDescription = "閉じる", modifier = Modifier.size(18.dp))
        }
      }

      Row(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 10.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        FilledTonalButton(
          onClick = { onInsertLinkBookmark(currentTitle, currentUrl) },
          modifier = Modifier.weight(1f),
        ) {
          Icon(Icons.Default.Link, contentDescription = null, modifier = Modifier.size(16.dp))
          Spacer(Modifier.width(4.dp))
          Text("URLカード貼付", style = MaterialTheme.typography.labelSmall)
        }
        FilledTonalButton(
          onClick = {
            val wv = webViewRef ?: return@FilledTonalButton
            if (wv.width > 0 && wv.height > 0) {
              val bmp = createBitmap(wv.width, wv.height)
              val canvas = android.graphics.Canvas(bmp)
              wv.draw(canvas)
              onInsertScreenClip(bmp)
              bmp.recycle()
            }
          },
          modifier = Modifier.weight(1f),
        ) {
          Icon(Icons.Default.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(16.dp))
          Spacer(Modifier.width(4.dp))
          Text("画面貼付", style = MaterialTheme.typography.labelSmall)
        }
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
                val url = request?.url?.toString().orEmpty()
                return !url.startsWith("https://")
              }

              override fun onPageFinished(view: WebView?, url: String?) {
                if (!url.isNullOrBlank()) currentUrl = url
                view?.title?.takeIf { it.isNotBlank() }?.let { currentTitle = it }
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
 * Full "More Settings & Tools" modal bottom sheet consolidating advanced workflow controls
 * (Spec Items 1–3, 12, 15, 17, 18, 20, 24, 26, 29, 30, 33, 34).
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun EditorMoreMenuSheet(
  uiState: EditorUiState,
  extraActions: List<com.mynote.app.ui.PanelAction>,
  onDismiss: () -> Unit,
  onSetFingerMode: (FingerTouchMode) -> Unit,
  onSetEraserMode: (EraserMode) -> Unit,
  onRotatePage: () -> Unit,
  onSetPageLayout: (PageLayoutMode) -> Unit,
  onToggleZoomBox: () -> Unit,
  onToggleRuler: () -> Unit,
  onToggleConvertPen: () -> Unit,
  onToggleAllTapes: () -> Unit,
  onEditTitle: (String) -> Unit,
  onEditTags: (String) -> Unit,
  onSetTemplateCurrentOnly: (PaperTemplate) -> Unit,
  onSetTemplateDefault: (PaperTemplate) -> Unit,
  onSetPaperStyle: (PaperTexture, Long) -> Unit,
  onOpenCoverPage: () -> Unit,
  onOpenSplitNotePicker: () -> Unit,
  onTogglePresentationMirror: () -> Unit,
  isPresentationActive: Boolean,
  onToggleToolbarPosition: () -> Unit,
  onSetToolbarPosition: (ToolbarPosition) -> Unit = {},
  onToggleToolLabels: () -> Unit,
  onToggleOneHandedBar: () -> Unit,
  onOpenGeminiStudio: () -> Unit,
  onOpenTimelapse: () -> Unit,
  onOpenSearch: () -> Unit,
  onOpenWebSearch: () -> Unit,
  onInsertImage: () -> Unit,
  onInsertScan: () -> Unit,
  onImportAudio: () -> Unit,
  onInsertStamp: (CustomStamp) -> Unit,
  onPasteClipboard: (ClipboardEntry) -> Unit,
  onApplyCustomTemplate: (CustomTemplateItem) -> Unit,
  onAddPolygonTriangle: () -> Unit,
  onSetEyeCareStrength: (Float) -> Unit = {},
  onToggleOneHandedBarOnRight: () -> Unit = {},
  onSetStylusPrimaryAction: (StylusButtonAction) -> Unit = {},
  onSetStylusSecondaryAction: (StylusButtonAction) -> Unit = {},
  onSetStylusDoubleTapAction: (StylusButtonAction) -> Unit = {},
  onSetScribbleSensitivity: (Float) -> Unit = {},
  onToggleLeftHandedMode: () -> Unit = {},
  onSetAmbientVolume: (Float) -> Unit = {},
  isLandscape: Boolean = false,
  onSetOrientationToolbarPosition: (ToolbarPosition) -> Unit = { onSetToolbarPosition(it) },
  onToggleShowPageNumberHud: () -> Unit = {},
  onToggleShowQuickHud: () -> Unit = {},
  onToggleKeepPaperWhiteInDarkMode: () -> Unit = {},
  onTogglePersistentPageNavButtons: () -> Unit = {},
  onToggleFocusMode: () -> Unit = {},
  onSetToolbarSkin: (ToolbarSkin) -> Unit = {},
  onOpenCalculator: () -> Unit = {},
  onOpenAnnotationsSidebar: () -> Unit = {},
  onOpenAiWorkspace: () -> Unit = {},
  onOpenAlignSheet: () -> Unit = {},
  onOpenQuickAccessDrawer: () -> Unit = {},
  onExtractPdfPages: () -> Unit = {},
  onOpenV35ProHub: (String) -> Unit = {},
) {
  var titleEdit by remember(uiState.meta?.title) { mutableStateOf(uiState.meta?.title.orEmpty()) }
  var tagsEdit by remember(uiState.meta?.tags) { mutableStateOf(uiState.meta?.tags?.joinToString(", ").orEmpty()) }
  var applyTemplateCurrentOnly by remember { mutableStateOf(true) }

  var section by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("") }
  ActionDialog(onDismiss) {
    if (section.isEmpty()) {
      val actions = buildList {
        fun tool(group: String, label: String, featured: Boolean = false, keywords: String = "", run: () -> Unit) {
          add(PanelAction(group, label, keywords = keywords, featured = featured) { onDismiss(); run() })
        }
        fun setting(label: String, keywords: String, featured: Boolean = false) {
          add(PanelAction("設定", label, keywords = keywords, featured = featured) { section = label })
        }
        tool("表示・移動", "ノート内検索・置換", true, run = onOpenSearch)
        tool("表示・移動", "集中モード", true, "フォーカス 全画面", onToggleFocusMode)
        addAll(extraActions)
        setting("タイトル・タグ・用紙", "ノート名 変更 テンプレート 背景 スタンプ クリップボード スキン", true)
        setting("ペン・指・ページ表示", "消しゴム 文字変換 スクロール レイアウト")
        setting("ツールバー・操作設定", "位置 スタイラス 左利き 片手 ボタン 操作 HUD 環境音 アイケア", true)
        tool("表示・移動", "注釈一覧", run = onOpenAnnotationsSidebar)
        tool("表示・移動", "2ノート分割表示", keywords = "比較", run = onOpenSplitNotePicker)
        tool("表示・移動", "クイックアクセス", run = onOpenQuickAccessDrawer)
        tool("表示・移動", "拡大鏡", run = onToggleZoomBox)
        tool("表示・移動", "90°回転", run = onRotatePage)
        tool("編集・挿入", "画像・SVG挿入", run = onInsertImage)
        tool("編集・挿入", "書類スキャン", run = onInsertScan)
        tool("編集・挿入", "整列・均等配置", run = onOpenAlignSheet)
        tool("編集・挿入", if (uiState.isRulerVisible) "定規を隠す" else "定規を表示", run = onToggleRuler)
        tool("編集・挿入", "多角形を挿入", run = onAddPolygonTriangle)
        tool("編集・挿入", "PDFページ抽出", run = onExtractPdfPages)
        tool("学習・録音", "電卓", run = onOpenCalculator)
        tool("学習・録音", "Google検索・ミニブラウザ", run = onOpenWebSearch)
        tool("学習・録音", "音声を取り込む", keywords = "MP3", run = onImportAudio)
        tool("学習・録音", "テープ一括開閉", run = onToggleAllTapes)
        tool("ノート・用紙", "表紙を編集", run = onOpenCoverPage)
        tool("共有・連携", "タイムラプス", run = onOpenTimelapse)
        tool("共有・連携", if (isPresentationActive) "発表ミラー終了" else "外部発表ミラー", run = onTogglePresentationMirror)
        tool("AI", "Gemini AIスタジオ", run = onOpenGeminiStudio)
        tool("AI", "AIサイドパネル", keywords = "AI操作アシスタント", run = onOpenAiWorkspace)
        fun hub(group: String, label: String, id: String) = tool(group, label) { onOpenV35ProHub(id) }
        hub("学習・録音", "関数グラフ", "graph")
        hub("編集・挿入", "PDFフォーム・署名", "form_sig")
        hub("ノート・用紙", "バージョン履歴", "snapshots")
        hub("学習・録音", "全ノート検索・LaTeX", "ask_latex")
        hub("編集・挿入", "内部リンク", "links")
        hub("学習・録音", "動画講義学習", "video")
        hub("学習・録音", if (uiState.inkReplayActive) "インク再生停止" else "筆順インク再生", "ink_replay")
        hub("共有・連携", "カレンダー連携", "calendar")
        hub("AI", "AIスタジオ・プロ書出し", "pro_studio")
        hub("編集・挿入", "カスタムブラシ", "brush_studio")
        hub("編集・挿入", "CAD実寸縮尺", "cad_scale")
        hub("学習・録音", "STEM数式・化学・単位", "stem_solver")
        hub("編集・挿入", "図解清書・PPTX図形", "diagram_pptx")
        hub("共有・連携", "A4タイルPDF・Anki(.apkg)", "tile_anki")
        hub("共有・連携", "共同編集・ミラー・PC連携", "collab_mirror")
        hub("学習・録音", "Wikipedia事典", "wikipedia")
        hub("表示・移動", if (uiState.settings.einkModeEnabled) "E-Inkモード解除" else "E-Ink高コントラスト", "eink_toggle")
      }
      ActionPanel("機能と設定", "録音、定規、PDFなど", actions, onDismiss)
      return@ActionDialog
    }
    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
      IconButton(onClick = { section = "" }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "機能一覧へ") }
      Text(section, modifier = Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
      TextButton(onClick = onDismiss) { Text("閉じる") }
    }
    Column(
      modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      if (section == "ペン・指・ページ表示") {

        // Stylus / Finger Touch Mode & Dedicated Text-Conversion Pen & Eraser Mode
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
          Text("文字変換ペン（書いて1秒で活字化）", modifier = Modifier.weight(1f))
          Switch(checked = uiState.isConvertToTextPenActive, onCheckedChange = { onToggleConvertPen() })
        }

        Text("指タッチの動作（スタイラスと分離）", style = MaterialTheme.typography.labelLarge)
        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          FingerTouchMode.entries.forEach { m ->
            FilterChip(
              selected = uiState.settings.fingerTouchMode == m,
              onClick = { onSetFingerMode(m) },
              label = { Text(m.displayName) },
            )
          }
        }

        Text("消しゴムモード", style = MaterialTheme.typography.labelLarge)
        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          EraserMode.entries.forEach { em ->
            FilterChip(
              selected = uiState.eraserMode == em,
              onClick = { onSetEraserMode(em) },
              label = { Text(em.displayName) },
            )
          }
        }

        Text("スクロール＆ページ表示レイアウト", style = MaterialTheme.typography.labelLarge)
        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          PageLayoutMode.entries.forEach { lm ->
            FilterChip(
              selected = uiState.pageLayoutMode == lm,
              onClick = { onSetPageLayout(lm) },
              label = { Text(lm.displayName) },
            )
          }
        }

        HorizontalDivider()

      } else if (section == "ツールバー・操作設定") {
        // Toolbar Customization
        Text("ツールバー設定", style = MaterialTheme.typography.labelLarge)
        Row(
          modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          ToolbarPosition.entries.forEach { pos ->
            FilterChip(
              selected = uiState.settings.toolbarPosition == pos,
              onClick = { onSetToolbarPosition(pos) },
              label = { Text(pos.displayName) },
            )
          }
        }
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
          Text("ツール名ラベルを表示", modifier = Modifier.weight(1f))
          Switch(checked = uiState.settings.showToolLabels, onCheckedChange = { onToggleToolLabels() })
        }
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
          Text("片手用フローティングミニバー", modifier = Modifier.weight(1f))
          Switch(checked = uiState.settings.oneHandedFloatingBar, onCheckedChange = { onToggleOneHandedBar() })
        }
        if (uiState.settings.oneHandedFloatingBar) {
          Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("片手ミニバーを右側に配置", modifier = Modifier.weight(1f))
            Switch(checked = uiState.settings.oneHandedBarOnRight, onCheckedChange = { onToggleOneHandedBarOnRight() })
          }
        }
        Text(
          "現在の向き (${if (isLandscape) "横向き" else "縦向き"}) 専用ツールバー位置記憶",
          style = MaterialTheme.typography.labelLarge,
        )
        val orientationPos = if (isLandscape) uiState.settings.landscapeToolbarPosition else uiState.settings.portraitToolbarPosition
        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          ToolbarPosition.entries.forEach { pos ->
            FilterChip(
              selected = orientationPos == pos,
              onClick = { onSetOrientationToolbarPosition(pos) },
              label = { Text(pos.displayName) },
            )
          }
        }

        HorizontalDivider()

        // Stylus / Scribble / Canvas Accessibility & Display (C-11, C-12, C-16, C-17, C-21, C-22, R2-06, N-05)
        Text("スタイラス・操作・HUD カスタマイズ", style = MaterialTheme.typography.labelLarge)
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
          Text("左利きモード（左端拡大オフセット保護）", modifier = Modifier.weight(1f))
          Switch(checked = uiState.settings.leftHandedMode, onCheckedChange = { onToggleLeftHandedMode() })
        }
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
          Text("ダークUIでも白紙キャンバスを維持", modifier = Modifier.weight(1f))
          Switch(checked = uiState.settings.keepPaperWhiteInDarkMode, onCheckedChange = { onToggleKeepPaperWhiteInDarkMode() })
        }
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
          Text("ページ番号 HUD を表示", modifier = Modifier.weight(1f))
          Switch(checked = uiState.settings.showPageNumberHud, onCheckedChange = { onToggleShowPageNumberHud() })
        }
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
          Text("ズーム/操作クイック HUD を表示", modifier = Modifier.weight(1f))
          Switch(checked = uiState.settings.showQuickHud, onCheckedChange = { onToggleShowQuickHud() })
        }
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
          Text("画面端「前へ/次へ」ページ送りボタンを表示", modifier = Modifier.weight(1f))
          Switch(checked = uiState.settings.showPersistentPageNavButtons, onCheckedChange = { onTogglePersistentPageNavButtons() })
        }

        Text("塗りつぶし消しゴム感度: ${(uiState.settings.scribbleEraseSensitivity * 100).roundToInt()}%", style = MaterialTheme.typography.labelMedium)
        Slider(
          value = uiState.settings.scribbleEraseSensitivity,
          onValueChange = onSetScribbleSensitivity,
          valueRange = 0.1f..1f,
        )
        Text("アイケア温色フィルタ強度: ${(uiState.settings.eyeCareStrength * 100).roundToInt()}%", style = MaterialTheme.typography.labelMedium)
        Slider(
          value = uiState.settings.eyeCareStrength,
          onValueChange = onSetEyeCareStrength,
          valueRange = 0.05f..0.55f,
        )
        Text("環境音ボリューム: ${(uiState.settings.ambientSoundVolume * 100).roundToInt()}%", style = MaterialTheme.typography.labelMedium)
        Slider(
          value = uiState.settings.ambientSoundVolume,
          onValueChange = onSetAmbientVolume,
          valueRange = 0.05f..1f,
        )

        Text("スタイラス第1ボタン割当", style = MaterialTheme.typography.labelMedium)
        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          StylusButtonAction.entries.forEach { act ->
            FilterChip(
              selected = uiState.settings.stylusPrimaryButtonAction == act,
              onClick = { onSetStylusPrimaryAction(act) },
              label = { Text(act.displayName) },
            )
          }
        }
        Text("スタイラス第2ボタン割当", style = MaterialTheme.typography.labelMedium)
        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          StylusButtonAction.entries.forEach { act ->
            FilterChip(
              selected = uiState.settings.stylusSecondaryButtonAction == act,
              onClick = { onSetStylusSecondaryAction(act) },
              label = { Text(act.displayName) },
            )
          }
        }
        Text("「ペン」ボタンを2回タップしたとき", style = MaterialTheme.typography.labelMedium)
        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          StylusButtonAction.entries.forEach { act ->
            FilterChip(
              selected = uiState.settings.stylusDoubleTapAction == act,
              onClick = { onSetStylusDoubleTapAction(act) },
              label = { Text(act.displayName) },
            )
          }
        }

        HorizontalDivider()

      } else {
        // Title, Tags & Paper Template/Style
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedTextField(value = titleEdit, onValueChange = { titleEdit = it }, label = { Text("ノートタイトル") }, singleLine = true, modifier = Modifier.weight(1f))
          TextButton(onClick = { onEditTitle(titleEdit) }) { Text("変更") }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedTextField(value = tagsEdit, onValueChange = { tagsEdit = it }, label = { Text("タグ（カンマ区切り）") }, singleLine = true, modifier = Modifier.weight(1f))
          TextButton(onClick = { onEditTags(tagsEdit) }) { Text("反映") }
        }

        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
          Text(
            text = if (applyTemplateCurrentOnly) "テンプレート変更対象：このページのみ" else "テンプレート変更対象：ノートの標準",
            style = MaterialTheme.typography.labelLarge,
            modifier = Modifier.weight(1f),
          )
          Switch(checked = applyTemplateCurrentOnly, onCheckedChange = { applyTemplateCurrentOnly = it })
        }
        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          PaperTemplate.entries.forEach { t ->
            val currentT = uiState.currentPage?.templateOverride ?: uiState.meta?.template
            FilterChip(
              selected = currentT == t,
              onClick = {
                if (applyTemplateCurrentOnly) onSetTemplateCurrentOnly(t) else onSetTemplateDefault(t)
              },
              label = { Text(t.displayName) },
            )
          }
        }
        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          val currentBg = uiState.currentPage?.backgroundColorHex ?: uiState.meta?.paperBackgroundColorHex ?: PAPER_BG_COLOR_PRESETS.first()
          PaperTexture.entries.forEach { tex ->
            FilterChip(
              selected = (uiState.currentPage?.paperTexture ?: uiState.meta?.paperTexture) == tex,
              onClick = { onSetPaperStyle(tex, currentBg) },
              label = { Text(tex.displayName) },
            )
          }
        }

        Text("ツールバースキン", style = MaterialTheme.typography.labelLarge)
        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          ToolbarSkin.entries.forEach { skin ->
            FilterChip(
              selected = uiState.settings.toolbarSkin == skin,
              onClick = { onSetToolbarSkin(skin) },
              label = { Text(skin.displayName) },
            )
          }
        }

        if (uiState.customStamps.isNotEmpty()) {
          HorizontalDivider()
          val recentStamps = uiState.customStamps.filter { it.lastUsedAtMs > 0L }.sortedByDescending { it.lastUsedAtMs }
          if (recentStamps.isNotEmpty()) {
            Text("最近使ったスタンプ (${recentStamps.size})", style = MaterialTheme.typography.labelLarge)
            Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              recentStamps.take(8).forEach { st ->
                FilledTonalButton(onClick = { onDismiss(); onInsertStamp(st) }) {
                  Text(if (st.vectorStrokes.isNotEmpty()) "${st.name} [編集可]" else st.name)
                }
              }
            }
          }
          Text("マイ図形スタンプ (${uiState.customStamps.size})", style = MaterialTheme.typography.labelLarge)
          Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            uiState.customStamps.forEach { st ->
              FilledTonalButton(onClick = { onDismiss(); onInsertStamp(st) }) {
                Text(if (st.vectorStrokes.isNotEmpty()) "${st.name} [編集可]" else st.name)
              }
            }
          }
        }

        if (uiState.customTemplates.isNotEmpty()) {
          Text("保存済みAI用紙テンプレート", style = MaterialTheme.typography.labelLarge)
          Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            uiState.customTemplates.forEach { tmpl ->
              OutlinedButton(onClick = { onDismiss(); onApplyCustomTemplate(tmpl) }) { Text(tmpl.name) }
            }
          }
        }

        if (uiState.clipboardHistory.isNotEmpty()) {
          HorizontalDivider()
          Text("クリップボード履歴（タップで貼付）", style = MaterialTheme.typography.labelLarge)
          Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            uiState.clipboardHistory.take(8).forEach { entry ->
              OutlinedButton(onClick = { onDismiss(); onPasteClipboard(entry) }) {
                Text(entry.text.take(18), maxLines = 1, overflow = TextOverflow.Ellipsis)
              }
            }
          }
        }

      }
      Spacer(Modifier.height(16.dp))
    }
  }
}

@Composable
fun SplitNotebookPickerDialog(
  notebooks: List<NotebookMeta>,
  onDismiss: () -> Unit,
  onSelectNotebook: (String) -> Unit,
) {
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("2画面分割で開くノートを選択") },
    text = {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .heightIn(max = 320.dp)
          .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        if (notebooks.isEmpty()) {
          Text("他に開けるノートがありません。")
        } else {
          notebooks.filter { !it.isLocked }.forEach { meta ->
            Surface(
              onClick = { onSelectNotebook(meta.id) },
              shape = RoundedCornerShape(10.dp),
              color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
              modifier = Modifier.fillMaxWidth(),
            ) {
              Column(modifier = Modifier.padding(10.dp)) {
                Text(meta.title, fontWeight = FontWeight.SemiBold)
                Text("${if (meta.hasPdf) "PDF" else meta.template.displayName}・${meta.pageIds.size}P", style = MaterialTheme.typography.labelSmall)
              }
            }
          }
        }
      }
    },
    confirmButton = {},
    dismissButton = {
      TextButton(onClick = onDismiss) { Text("閉じる") }
    },
  )
}
