package com.mynote.app.ui.editor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.ui.input.pointer.pointerInput
import com.mynote.app.data.effectiveFingerMode

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import androidx.compose.material.icons.filled.OpenInNew
import android.webkit.WebViewClient
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.interaction.collectIsPressedAsState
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
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.graphics.createBitmap
import androidx.core.graphics.withSave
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
  onReplaceTargets: ((String, String, Boolean, Set<String>) -> Unit)? = null,
  onJumpToPage: (Int) -> Unit,
  onDismiss: () -> Unit,
) {
  var scope by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("すべて") }
  val matches=remember(results,scope){results.filter{scope=="すべて"||it.sourceLabel==scope||scope=="置換可能"&&it.editable}}
  var query by remember { mutableStateOf("") }
  var replaceWith by remember { mutableStateOf("") }
  var ignoreCase by remember { mutableStateOf(true) }
  var replace by remember { mutableStateOf(false) }
  var confirm by remember { mutableStateOf(false) }
  var excluded by remember(query, ignoreCase) { mutableStateOf(emptySet<String>()) }
  val eligible = remember(matches, ignoreCase) { matches.filter { it.editable && (ignoreCase || it.exactCase) } }
  val keys = remember(eligible) { eligible.mapNotNull { it.target }.toSet() }
  val selected = remember(keys, excluded) { keys - excluded }
  val replaceable = if (onReplaceTargets == null) eligible.size else selected.size
  if (confirm) {
    AlertDialog(onDismissRequest = { confirm = false },
      title = { Text(if (replaceWith.isEmpty()) "一致する文字を削除しますか？" else "選択した箇所を置換しますか？") },
      text = { Text("${replaceable}件のテキスト・付箋・表の「${query.trim()}」を" +
        (if (replaceWith.isEmpty()) "削除します。" else "「$replaceWith」に変更します。") +
        "手書き・PDFのハイライト・コメント・録音は変わりません。") },
      confirmButton = {
        TextButton(onClick = {
          confirm = false
          if (onReplaceTargets == null) onReplaceAll(query.trim(), replaceWith, ignoreCase)
          else if (selected.isNotEmpty()) onReplaceTargets(query.trim(), replaceWith, ignoreCase, selected)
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
      Row(Modifier.horizontalScroll(rememberScrollState())) {
        (listOf("すべて","置換可能")+results.map{it.sourceLabel}.distinct()).forEach{ label ->
          FilterChip(scope==label,{scope=label},{Text(label)})
        }
      }
      if (replace) {
        OutlinedTextField(value = replaceWith, onValueChange = { replaceWith = it },
          label = { Text("置換後の文字（空欄なら削除）") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        Row(verticalAlignment = Alignment.CenterVertically) {
          Text("英字の大小を区別しない", style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
          Switch(checked = ignoreCase, onCheckedChange = { ignoreCase = it })
        }
        if (onReplaceTargets != null && keys.isNotEmpty()) {
          TextButton(onClick = { excluded = if (selected.isEmpty()) emptySet() else keys }) {
            Text(if (selected.isEmpty()) "すべて選択" else "選択を解除（$replaceable 件）")
          }
        }
        FilledTonalButton(enabled = !pending && !failed && query.isNotBlank() && replaceable > 0,
          onClick = { confirm = true }, modifier = Modifier.fillMaxWidth()) { Text("置換内容を確認") }
      }
      when {
        query.isBlank() -> Text("手書き認識済みの文字や付箋、録音の文字起こしなどを探せます。")
        pending -> LinearProgressIndicator(Modifier.fillMaxWidth())
        failed -> TextButton(onClick = { onSearch(query) }) { Text("検索できませんでした。再試行") }
        matches.isEmpty() -> Text("一致する箇所がありません。短い言葉で検索してみてください。")
        else -> Text("検索結果　${matches.size}件" + if (replace) "　置換対象 $replaceable 件" else "", style = MaterialTheme.typography.labelLarge)
      }
      if (query.isNotBlank()) androidx.compose.foundation.lazy.LazyColumn(
        modifier = Modifier.fillMaxWidth().heightIn(max = 420.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        items(matches.size) { index ->
          val hit = matches[index]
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
              val key = hit.target
              val editable = hit.editable && (ignoreCase || hit.exactCase)
              val included = editable && (onReplaceTargets == null || key in selected)
              Row(verticalAlignment = Alignment.CenterVertically) {
                if (replace && editable && key != null && onReplaceTargets != null) {
                  androidx.compose.material3.Checkbox(checked = included, onCheckedChange = {
                    excluded = if (it) excluded - key else excluded + key
                  })
                }
                Text("P.${hit.pageIndex + 1} ・ ${hit.sourceLabel}" + when {
                  !replace -> ""
                  included -> "　置換対象"
                  editable -> "　除外"
                  else -> "　検索のみ"
                }, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
              }
              if (replace && included && query.isNotBlank()) {
                Text("変更後　" + hit.snippet.replace(query.trim(), replaceWith, ignoreCase).ifBlank { "（空欄）" },
                  color = MaterialTheme.colorScheme.primary, maxLines = 3, overflow = TextOverflow.Ellipsis)
              }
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
      Text("生成には通信が必要です。入力した指示と、機能に応じてページ画像や暗記テープを送信します。生成前に閉じると送信しません。")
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
  number:Int, total:Int, move:(Int)->Unit,
  onExportGif: (Int,Int,Int) -> Unit,
  onExportMp4: (Int,Int,Int) -> Unit,
  onDismiss: () -> Unit,
) {
  val full = remember(strokes) { strokes.sortedBy { it.timestampMs } }
  var span by remember(number,full){ mutableStateOf(0f..full.size.toFloat()) }
  val first=span.start.toInt()
  val last=span.endInclusive.toInt()
  val ordered=full.subList(first,last)
  var progressCount by remember(number,first,last) { mutableIntStateOf(ordered.size) }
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
        .verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 10.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Row {
        TextButton({isPlaying=false;move(number-1)},enabled=number>0){Text("前へ")}
        Text("P.${number+1}/$total",Modifier.padding(12.dp))
        TextButton({isPlaying=false;move(number+1)},enabled=number+1<total){Text("次へ")}
      }
      Text("表示レイヤーの線のみ。暗記テープの下も映ります。公開する範囲を選んでください。")
      if(full.isNotEmpty()) {
        androidx.compose.material3.RangeSlider(span,{span=it;isPlaying=false},valueRange=0f..full.size.toFloat())
        val fmt=java.text.SimpleDateFormat("HH:mm:ss",java.util.Locale.JAPAN)
        if(ordered.isNotEmpty()) Text("${fmt.format(java.util.Date(ordered.first().timestampMs))}〜${fmt.format(java.util.Date(ordered.last().timestampMs))}　${first+1}〜$last 画")
      } else Text("このページに表示中の手書きはありません")
      if (ordered.isNotEmpty()) {
        val seconds = (minOf(45, ordered.size) + 10) / 12f / speedMultiplier
        Text("GIFは動く画像、MP4は動画として保存します。")
        Text("MP4の目安　約%.1f秒 · %.1f MB".format(seconds, seconds * .1875f))
      }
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
          onClick = { onDismiss(); onExportGif(first,last,speedMultiplier.toInt()) },
          modifier = Modifier.weight(1f),
        ) { Text("GIF書き出し") }
        FilledTonalButton(
          enabled = ordered.isNotEmpty(),
          onClick = { onDismiss(); onExportMp4(first,last,speedMultiplier.toInt()) },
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
  margin:Float=40f,changeMargin:()->Unit={},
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
        Text("拡大鏡 ↔", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold,
          modifier = Modifier.pointerInput(Unit) {
            detectDragGestures { change, delta -> change.consume(); onMoveTarget(delta.x / density, delta.y / density) }
          })
        Row(Modifier.weight(1f).horizontalScroll(rememberScrollState()),horizontalArrangement = Arrangement.spacedBy(4.dp)) {
          listOf(-40f,40f).forEach { dx ->
            val presses = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
            val down by presses.collectIsPressedAsState()
            var repeating by remember { mutableStateOf(false) }
            androidx.compose.runtime.LaunchedEffect(down) {
              if (down) {
                repeating = false
                delay(400)
                repeating = true
                while (true) { onMoveTarget(dx,0f); delay(110) }
              }
            }
            TextButton(onClick = { if (!repeating) onMoveTarget(dx,0f); repeating = false }, interactionSource = presses) {
              Text(if (dx < 0) "←" else "→")
            }
          }
          TextButton(onClick = onAdvanceRight) { Text("送り") }
          TextButton(onClick = onCarriageReturn) { Text("改行") }
          TextButton(changeMargin){Text("余白 ${margin.toInt()}")}
          IconButton(onClick = onClose, modifier = Modifier.size(48.dp)) {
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
        GuardedInk(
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
  onQuote:(String)->Unit={},
  onInsertScreenClip: (Bitmap,String) -> Unit,
  onClose: () -> Unit,
  modifier: Modifier = Modifier,
) {
  var searchText by remember(initialQuery) { mutableStateOf(initialQuery) }
  var savedScroll by androidx.compose.runtime.saveable.rememberSaveable(initialQuery){mutableIntStateOf(0)}
  var webViewRef by remember { mutableStateOf<WebView?>(null) }
  var currentUrl by androidx.compose.runtime.saveable.rememberSaveable(initialQuery) { mutableStateOf("https://www.google.com/search?q=${URLEncoder.encode(initialQuery, "UTF-8")}") }
  var currentTitle by remember { mutableStateOf(initialQuery.ifBlank { "Google検索" }) }
  var canBack by remember { mutableStateOf(false) }
  var canForward by remember { mutableStateOf(false) }
  var failed by remember { mutableStateOf(false) }
  val focus = androidx.compose.ui.platform.LocalFocusManager.current
  val context = androidx.compose.ui.platform.LocalContext.current
  fun submit() {
    if (searchText.isBlank()) return
    focus.clearFocus()
    webViewRef?.loadUrl("https://www.google.com/search?q=${URLEncoder.encode(searchText.trim(), "UTF-8")}")
  }
  var loadProgress by remember { mutableIntStateOf(100) }

  Surface(
    modifier = modifier
      .fillMaxWidth()
      .fillMaxHeight(),
    tonalElevation = 10.dp,
    shadowElevation = 10.dp,
    shape = RoundedCornerShape(topStart = 20.dp, bottomStart = 20.dp),
  ) {
    Column(modifier = Modifier.fillMaxSize()) {
      Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = { webViewRef?.goBack() }, enabled = canBack) {
          Icon(Icons.AutoMirrored.Filled.ArrowBack, "戻る")
        }
        IconButton(onClick = { webViewRef?.goForward() }, enabled = canForward) {
          Icon(Icons.AutoMirrored.Filled.ArrowForward, "進む")
        }
        Spacer(Modifier.weight(1f))
        androidx.compose.material3.IconButton({
          runCatching {
            val uri = android.net.Uri.parse(currentUrl)
            require(uri.scheme in listOf("https", "http"))
            context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, uri))
          }.onFailure { android.widget.Toast.makeText(context, "ブラウザで開けません", android.widget.Toast.LENGTH_SHORT).show() }
        }) { Icon(Icons.Default.OpenInNew, "外部ブラウザで開く") }
        DockTools(onClose)
      }
      OutlinedTextField(searchText, { searchText = it }, singleLine = true,
        label = { Text("Google検索") },
        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(imeAction = androidx.compose.ui.text.input.ImeAction.Search),
        keyboardActions = androidx.compose.foundation.text.KeyboardActions(onSearch = { submit() }),
        trailingIcon = {
          IconButton(onClick = { submit() }, enabled = searchText.isNotBlank()) { Icon(Icons.Default.Search, "検索") }
        }, modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp))
      if (failed) TextButton(onClick = { webViewRef?.reload() }) { Text("読み込めませんでした。再読み込み") }

      TextButton({
        val url=currentUrl
        val title=currentTitle
        webViewRef?.evaluateJavascript("window.getSelection().toString()"){ raw ->
          val quote=runCatching{org.json.JSONArray("["+raw+"]").optString(0)}.getOrNull().orEmpty()
          if(quote.isNotBlank() && quote!="null")onQuote(quote.take(12000)+(if(quote.length>12000)"…（先頭12000文字）" else "")+"\n"+title+"\n"+url+"\n参照日 "+java.time.LocalDate.now())
          else android.widget.Toast.makeText(context,"記事の文字を長押しして範囲を選んでください",0).show()
        }
      }){Text("選択文を出典付きで引用")}
      Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal=10.dp,vertical=4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        FilledTonalButton(
          enabled = !failed && loadProgress == 100,
          onClick = { onInsertLinkBookmark(currentTitle, currentUrl) },
          modifier = Modifier.weight(1f),
        ) {
          Icon(Icons.Default.Link, contentDescription = null, modifier = Modifier.size(16.dp))
          Spacer(Modifier.width(4.dp))
          Text("URLを貼る", style = MaterialTheme.typography.labelSmall)
        }
        FilledTonalButton(enabled = !failed && loadProgress == 100,
          onClick = {
            val wv = webViewRef ?: return@FilledTonalButton
            if (wv.width > 0 && wv.height > 0) {
              val scale = minOf(1f, kotlin.math.sqrt(2_000_000f / wv.width / wv.height))
              try {
                val bmp = createBitmap((wv.width * scale).toInt().coerceAtLeast(1), (wv.height * scale).toInt().coerceAtLeast(1))
                try {
                  wv.draw(android.graphics.Canvas(bmp).apply { scale(scale, scale) })
                  onInsertScreenClip(bmp,"表示範囲のみ · $currentTitle · $currentUrl · 参照日 ${java.time.LocalDate.now()}")
                } finally { bmp.recycle() }
              } catch (_: OutOfMemoryError) {
                android.widget.Toast.makeText(context, "空きメモリが不足しています。URLカードをお試しください", android.widget.Toast.LENGTH_LONG).show()
              }
            }
          },
          modifier = Modifier.weight(1f),
        ) {
          Icon(Icons.Default.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(16.dp))
          Spacer(Modifier.width(4.dp))
          Text("表示範囲を画像で貼る", style = MaterialTheme.typography.labelSmall)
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
            val restoredScroll=savedScroll
            var first=true
            setOnScrollChangeListener { _,_,y,_,_->if(!first)savedScroll=y }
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

              override fun onPageStarted(view: WebView?, url: String?, favicon: android.graphics.Bitmap?) {
                failed = false
              }
              override fun onReceivedError(view: WebView, request: WebResourceRequest, error: android.webkit.WebResourceError) {
                if (request.isForMainFrame) failed = true
              }
              override fun onPageFinished(view: WebView?, url: String?) {
                canBack = view?.canGoBack() == true
                canForward = view?.canGoForward() == true
                if(first) {
                  first=false
                  if(url==currentUrl && restoredScroll>0)view?.post{view.scrollTo(0,restoredScroll)}
                }
                if (!url.isNullOrBlank() && url.startsWith("https://")) currentUrl = url
                view?.title?.takeIf { it.isNotBlank() }?.let { currentTitle = it }
              }
            }
            loadUrl(currentUrl)
            webViewRef = this
          }
        },
        onRelease = { wv ->
          wv.setOnScrollChangeListener(null)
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
  onAutomaticCover: () -> Unit = {},
  onPaperStudio: () -> Unit = {},
  onSetFilter: (com.mynote.app.data.EraserFilter) -> Unit = {},
  onSetFingerMode: (FingerTouchMode) -> Unit,
  onSetEraserMode: (EraserMode) -> Unit,
  onRotatePage: () -> Unit,
  onSetPageLayout: (PageLayoutMode) -> Unit,
  onToggleZoomBox: () -> Unit,
  onToggleRuler: () -> Unit,
  onAllPaper:(PaperTemplate)->Unit = {},
  onNextPaper: (PaperTemplate?) -> Unit = {},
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

  onToggleToolLabels: () -> Unit,
  onToggleOneHandedBar: () -> Unit,
  onOpenGeminiStudio: () -> Unit,
  onOpenTimelapse: () -> Unit,
  onOpenSearch: () -> Unit,
  onOpenWebSearch: () -> Unit,
  onInsertImage: () -> Unit,
  onInsertScan: () -> Unit,
  onImportAudio: () -> Unit,
  onPinMaterial:(Boolean)->Unit={},
  onReuseMaterial:(Boolean)->Unit={},
  onRepeatPlacement:(Boolean)->Unit={},
  onInsertStamp: (CustomStamp) -> Unit,
  onPasteClipboard: (ClipboardEntry) -> Unit,
  onApplyCustomTemplate: (CustomTemplateItem) -> Unit,
  onAddPolygonTriangle: () -> Unit,
  onSetEyeCareStrength: (Float) -> Unit = {},
  onToggleOneHandedBarOnRight: () -> Unit = {},
  onSetStylusPrimaryAction: (StylusButtonAction) -> Unit = {},
  onSetStylusSecondaryAction: (StylusButtonAction) -> Unit = {},
  onSimpleDoubleTap: (Boolean) -> Unit = {},
  onSetStylusDoubleTapAction: (StylusButtonAction) -> Unit = {},
  onSetScribbleSensitivity: (Float) -> Unit = {},
  onToggleLeftHandedMode: () -> Unit = {},
  onSetAmbientVolume: (Float) -> Unit = {},
  isLandscape: Boolean = false,
  onSetOrientationToolbarPosition: (Boolean, ToolbarPosition) -> Unit,
  onToggleShowPageNumberHud: () -> Unit = {},
  onWritingOptions: ((com.mynote.app.data.AppSettings) -> com.mynote.app.data.AppSettings) -> Unit = {},
  onBookOptions: (Boolean, Boolean, Boolean, Boolean) -> Unit = { _,_,_,_ -> },
  onToggleSimpleToolbar: () -> Unit = {},
  onToggleWritingFocus: () -> Unit = {},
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
  onRemoveClipboard: (ClipboardEntry) -> Unit = {},
  onOpenV35ProHub: (String) -> Unit = {},
) {
  val title = uiState.meta?.title.orEmpty()
  val tags = uiState.meta?.tags?.joinToString(", ").orEmpty()
  var titleEdit by androidx.compose.runtime.saveable.rememberSaveable(title) { mutableStateOf(title) }
  var tagsEdit by androidx.compose.runtime.saveable.rememberSaveable(tags) { mutableStateOf(tags) }
  var scopeIndex by androidx.compose.runtime.saveable.rememberSaveable { mutableIntStateOf(0) }
  val applyTemplateCurrentOnly = scopeIndex == 0

  var tag by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("") }
  var savedSection by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("") }
  val sectionId = storeFeature(savedSection)
  val section = editorSettings.firstOrNull { it.id==sectionId }?.title.orEmpty()
  var group by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("") }
  var query by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("") }
  var discard by remember { mutableStateOf(false) }
  val listState = androidx.compose.foundation.lazy.rememberLazyListState()
  fun leave(close: Boolean) {
    when {
      sectionId == "menu.003" && (titleEdit != title || tagsEdit != tags || tag.isNotBlank()) -> discard = true
      close -> onDismiss()
      section.isNotEmpty() -> savedSection = ""
      query.isNotEmpty() -> query = ""
      group.isNotEmpty() -> group = ""
      else -> onDismiss()
    }
  }
  if (discard) AlertDialog(onDismissRequest = { discard = false },
    title = { Text("変更を破棄しますか？") },
    confirmButton = { TextButton(onClick = {
      titleEdit = title
      tagsEdit = tags
      tag = ""
      discard = false
      savedSection = ""
    }) { Text("破棄して戻る") } },
    dismissButton = { TextButton(onClick = { discard = false }) { Text("編集を続ける") } })
  ActionDialog({ leave(false) }) {
    if (section.isEmpty()) {
      val actions = buildList {
        fun tool(group: String, label: String, featured: Boolean = false, keywords: String = "", run: () -> Unit) {
          add(PanelAction(group, label, keywords = keywords, featured = featured) { onDismiss(); run() })
        }
        tool("表示・移動", "ノート内検索・置換", true, run = onOpenSearch)
        tool("表示・移動", "集中モード", true, "フォーカス 全画面", onToggleFocusMode)
        addAll(extraActions)
        editorSettings.forEach{ entry->
          val aliases=optionHints.filter { it.section==entry.id }.joinToString(" "){it.terms+" "+it.reason}
          add(PanelAction("設定",entry.title,keywords=entry.terms+" "+aliases,featured=entry.featured){savedSection=entry.id})
        }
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
        tool("AI","AI作図スタジオ",keywords="画像 図解 生成 AIスタジオ") {onOpenV35ProHub("pro_studio")}
        tool("共有・連携", "プロ書出し", keywords = "Word PPTX DXF PSD SVG") { onOpenV35ProHub("pro_formats") }
        hub("編集・挿入", "カスタムブラシ", "brush_studio")
        hub("編集・挿入", "CAD実寸縮尺", "cad_scale")
        hub("学習・録音", "STEM数式・化学・単位", "stem_solver")
        hub("編集・挿入", "図解清書・PPTX図形", "diagram_pptx")
        tool("共有・連携","A4分割印刷",keywords="タイル PDF 印刷") { onOpenV35ProHub("tile_anki") }
        tool("共有・連携","Anki 暗記カード",keywords="apkg 単語帳 出力") { onOpenV35ProHub("anki_cards") }
        hub("共有・連携", "共同編集・ミラー・PC連携", "collab_mirror")
        hub("学習・録音", "Wikipedia事典", "wikipedia")
        hub("表示・移動", if (uiState.settings.einkModeEnabled) "E-Inkモード解除" else "E-Ink高コントラスト", "eink_toggle")
      }
      EditorDirectory(actions, uiState, group, { group = it }, query, { query = it }, listState, onDismiss, onWarmth = onSetEyeCareStrength) { guided ->
        onWritingOptions { it.copy(guideMode = guided) }
      }
      return@ActionDialog
    }
    fun addTag() {
      if (tag.isNotBlank()) tagsEdit = (tagsEdit.split(',', '、','，') + tag).map { it.trim() }.filter { it.isNotEmpty() }.distinct().joinToString(", ")
      tag = ""
    }
    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
      IconButton(onClick = { leave(false) }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "機能一覧へ") }
      Text(if (sectionId == "menu.004") "ペンと指" else section, modifier = Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
      if (sectionId == "menu.003") {
        TextButton({ leave(false) }) { Text("取消") }
        androidx.compose.material3.Button(enabled = titleEdit.isNotBlank() && (titleEdit != title || tagsEdit != tags || tag.isNotBlank()), onClick = {
          addTag()
          if (titleEdit != title) onEditTitle(titleEdit.trim())
          if (tagsEdit != tags) onEditTags(tagsEdit.replace('、', ',').replace('，', ','))
          savedSection = ""
        }) { Text("変更を保存") }
      } else TextButton(onClick = { leave(true) }) { Text("閉じる") }
    }
    val sectionScroll = androidx.compose.runtime.key(section) { rememberScrollState() }
    val needle = query.trim()
    var jumped by remember(section, needle) { mutableStateOf(false) }
    val matchHighlight = MaterialTheme.colorScheme.primaryContainer
    fun Modifier.anchor(terms: String): Modifier {
      val tagged=testTag(settingId(terms))
      if (!matchesSetting(needle, section, terms)) return tagged
      return tagged.onGloballyPositioned { coords ->
        if (!jumped) {
          jumped = true
          sectionScroll.dispatchRawDelta(coords.positionInParent().y - sectionScroll.value)
        }
      }.background(matchHighlight, RoundedCornerShape(8.dp))
    }
    Column(
      modifier = Modifier.fillMaxWidth().verticalScroll(sectionScroll).padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      val defaults = remember { com.mynote.app.data.AppSettings() }
      if(needle.isNotBlank()) optionHints.filter { hint ->
        hint.section==sectionId && !uiState.settings.showsOption(hint.id) &&
          matchesSetting(needle,section,hint.terms+" "+hint.reason)
      }.forEach { hint -> Text(hint.reason,Modifier.background(matchHighlight).padding(8.dp)) }
      if (sectionId != "menu.003") Text("変更はその場で反映されます", style = MaterialTheme.typography.labelSmall)
      if (sectionId in listOf("menu.004","tool72.3","tool72.2")) {
        if (sectionId == "menu.004") {

        // Stylus / Finger Touch Mode & Dedicated Text-Conversion Pen & Eraser Mode

        InputPractice(uiState.settings)
        Text("指で触れたときの動作", Modifier.anchor("タッチ パン 移動 なげなわ 無効 指で描く"), style = MaterialTheme.typography.labelLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          FingerTouchMode.entries.forEach { m ->
            FilterChip(
              selected = uiState.settings.effectiveFingerMode == m,
              onClick = { onSetFingerMode(m) },
              label = { Text(m.displayName) },
            )
          }
        }

        ResetSetting("指の動作", uiState.settings.effectiveFingerMode != defaults.effectiveFingerMode) { onSetFingerMode(defaults.effectiveFingerMode) }
        }
        if (sectionId == "menu.004") {
          Row {
            TextButton({ savedSection = "tool72.3" }) { Text("消しゴムの設定 ›") }
            TextButton({ savedSection = "tool72.2" }) { Text("ページ表示の設定 ›") }
          }
        }
        if (sectionId == "tool72.3") {
        Text("消す対象", Modifier.anchor("消す対象 フィルタ"))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          com.mynote.app.data.EraserFilter.entries.forEach { f ->
            FilterChip(uiState.eraserFilter == f, { onSetFilter(f) }, label = { Text(f.displayName) })
          }
        }
        Text("消し方の調整", Modifier.anchor("筆圧 ペンに戻る"))
        DefaultSwitch("筆圧で消す幅を変える", uiState.settings.pressureEraseEnabled, defaults.pressureEraseEnabled) {
          onWritingOptions { it.copy(pressureEraseEnabled = !it.pressureEraseEnabled) }
        }
        DefaultSwitch("消したらペンに戻る", uiState.settings.returnAfterErase, defaults.returnAfterErase) {
          onWritingOptions { it.copy(returnAfterErase = !it.returnAfterErase) }
        }
        Text("消しゴムモード", Modifier.anchor("部分消し 線全体 スライス"), style = MaterialTheme.typography.labelLarge)
        Text("細かい修正には「部分消し」。線を切り分けるだけなら「0幅スライス」を選びます。", style = MaterialTheme.typography.bodySmall)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          EraserMode.entries.forEach { em ->
            FilterChip(
              selected = uiState.eraserMode == em,
              onClick = { onSetEraserMode(em) },
              label = { Text(em.displayName) },
            )
          }
        }

        ResetSetting("消しゴム", uiState.eraserMode != defaults.eraserMode) { onSetEraserMode(defaults.eraserMode) }
        if (uiState.eraserMode != EraserMode.ZERO_WIDTH_SLICE) {
          val width = uiState.settings.customEraserDiameter.takeIf { it > 0 } ?: uiState.settings.eraserSize.radiusDp * 2
          var diameter by remember(width) { mutableStateOf(width) }
          Text("消す幅　${diameter.toInt()} dp", Modifier.anchor("消去幅 消し幅 消す幅 太さ"))
          Slider(value = diameter.coerceIn(1f, 60f), onValueChange = { diameter = kotlin.math.round(it) }, valueRange = com.mynote.app.data.ERASER_WIDTH,
            onValueChangeFinished = { onWritingOptions { it.copy(customEraserDiameter = diameter) } })
          InputPractice(uiState.settings,diameter)
          ResetSetting("消す幅", uiState.settings.customEraserDiameter > 0) { onWritingOptions { it.copy(customEraserDiameter = 0f) } }
        }
        HorizontalDivider()
        Text("ペンでこすって消す", Modifier.anchor("こすって 感度 往復"))
        Text("ペンで同じ線を往復します。消しゴムの幅とは別の設定です。",style = MaterialTheme.typography.bodySmall)
        val ink = MaterialTheme.colorScheme.primary
        androidx.compose.foundation.Canvas(Modifier.fillMaxWidth().height(38.dp)) {
          val w = size.width
          val h = size.height
          drawLine(ink.copy(alpha = .45f),androidx.compose.ui.geometry.Offset(w*.08f,h*.5f),androidx.compose.ui.geometry.Offset(w*.92f,h*.5f),4.dp.toPx())
          val path = androidx.compose.ui.graphics.Path().apply {
            moveTo(w*.22f,h*.22f)
            lineTo(w*.78f,h*.4f)
            lineTo(w*.22f,h*.6f)
            lineTo(w*.78f,h*.78f)
          }
          drawPath(path,ink,style = androidx.compose.ui.graphics.drawscope.Stroke(width = 2.dp.toPx()))
        }
        DefaultSwitch("こすって消す（線を往復）", uiState.settings.scratchOutToErase, defaults.scratchOutToErase) { onWritingOptions { it.copy(scratchOutToErase = !it.scratchOutToErase) } }
        SettingLevel("こすって消す感度（線を往復して塗りつぶす）", uiState.settings.scribbleEraseSensitivity, 0.1f..1f, defaults.scribbleEraseSensitivity, onSetScribbleSensitivity)
        }
        if (sectionId == "tool72.2") {
        Text("ページ表示", Modifier.anchor("横向き 横送り スクロール 1ページ 単ページ レイアウト"), style = MaterialTheme.typography.labelLarge)
        Text(uiState.pageLayoutMode.hint(), style = MaterialTheme.typography.bodySmall)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          pageDisplayOrder.forEach { lm ->
            FilterChip(
              selected = uiState.pageLayoutMode == lm,
              onClick = { onSetPageLayout(lm) },
              label = { Text(lm.displayName) },
            )
          }
        }

        ResetSetting("ページ表示", uiState.pageLayoutMode != com.mynote.app.data.PageLayoutMode.VERTICAL_CONTINUOUS) {
          onSetPageLayout(com.mynote.app.data.PageLayoutMode.VERTICAL_CONTINUOUS)
        }
        uiState.meta?.takeIf { it.mode == com.mynote.app.data.NotebookMode.PAGED }?.let { book ->
          Text("このノートの見開き", Modifier.anchor("見開き 綴じ 右開き 中央 表紙 A3"), style = MaterialTheme.typography.titleMedium)
          fun change(link: Boolean = book.linkedSpread, rtl: Boolean = book.rightBinding,
            cover: Boolean = book.coverAlone, hide: Boolean = book.hideSpine) = onBookOptions(link, rtl, cover, hide)
          DefaultSwitch("左右を一緒に拡大・移動", book.linkedSpread, true) { change(link = !book.linkedSpread) }
          if (book.linkedSpread) {
            DefaultSwitch("中央の余白をなくして両ページに書く", book.hideSpine, true) { change(hide = !book.hideSpine) }
            DefaultSwitch("表紙を1枚で表示", book.coverAlone, false) { change(cover = !book.coverAlone) }
            DefaultSwitch("右開き", book.rightBinding, false) { change(rtl = !book.rightBinding) }
            val pair = if (book.coverAlone) listOf(2,3) else listOf(1,2)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
              (if (book.rightBinding) pair.reversed() else pair).forEach { number ->
                Surface(Modifier.padding(horizontal = if (book.hideSpine) 0.dp else 4.dp).size(64.dp,80.dp),
                  color = MaterialTheme.colorScheme.primaryContainer) {
                  Box(contentAlignment = Alignment.Center) { Text("P.$number") }
                }
              }
            }
          }
          TextButton(onClick = { change(true,false,false,true) }) { Text("見開きの初期設定に戻す") }
        }
        }
        HorizontalDivider()

      } else if (sectionId == "menu.005") {
        ToolbarPreview(uiState)
        DefaultSwitch("上下2本にまとめる", uiState.settings.simpleToolbar, defaults.simpleToolbar, onToggleSimpleToolbar)
        DefaultSwitch("書き始めたら道具を隠す", uiState.settings.hideToolsWhileWriting, defaults.hideToolsWhileWriting, onToggleWritingFocus)
        if (uiState.settings.showsOption("setting.20")) {
          if (uiState.settings.showsOption("setting.19")) DefaultSwitch("筆記中もお気に入りペンを残す", uiState.settings.keepPenBar, defaults.keepPenBar) {
            onWritingOptions { it.copy(keepPenBar = !it.keepPenBar) }
          }
          Text("隠すまでの時間", Modifier.anchor("隠す 時間 自動"), style = MaterialTheme.typography.labelLarge)
          FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(0 to "すぐ", 700 to "0.7秒", 2000 to "2秒").forEach { (ms,label) ->
              FilterChip(selected = uiState.settings.focusDelayMs == ms, onClick = {
                onWritingOptions { it.copy(focusDelayMs = ms) }
              }, label = { Text(label) })
            }
          }
          ResetSetting("隠すまでの時間", uiState.settings.focusDelayMs != defaults.focusDelayMs) {
            onWritingOptions { it.copy(focusDelayMs = defaults.focusDelayMs) }
          }
          Surface(color = MaterialTheme.colorScheme.surfaceVariant, shape = RoundedCornerShape(12.dp)) {
            Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
              Column { Text("手動の集中"); Text("▤  用紙のみ") }
              Column { Text("自動で隠す"); Text(if (uiState.settings.keepPenBar && uiState.settings.simpleToolbar) "▤  ✎ ペンあり" else "▤  用紙のみ") }
            }
          }
          Text("自動で隠す場合のみペンを残せます。録音中は自動で隠れません。手動の集中モードは戻る操作で終了します。", style = MaterialTheme.typography.bodySmall)
        }
        Text("使い方の案内", Modifier.anchor("ガイド 初心者 上級者"))
        DefaultSwitch("機能一覧に使い方の説明を表示", uiState.settings.guideMode, defaults.guideMode) {
          onWritingOptions { it.copy(guideMode = !it.guideMode) }
        }
        TextButton(onClick = { onWritingOptions { it.copy(simpleToolbar = true, hideToolsWhileWriting = true,
          keepPenBar = true, focusDelayMs = 0) } }) { Text("表示と自動非表示を初期設定に戻す") }
        Text("バーの外観", Modifier.anchor("スキン 外観"), style = MaterialTheme.typography.labelLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          ToolbarSkin.entries.forEach { skin ->
            FilterChip(
              selected = uiState.settings.toolbarSkin == skin,
              onClick = { onSetToolbarSkin(skin) },
              label = { Text(skin.displayName) },
            )
          }
        }

        ResetSetting("スキン", uiState.settings.toolbarSkin != defaults.toolbarSkin) { onSetToolbarSkin(defaults.toolbarSkin) }
        if (uiState.settings.showsOption("setting.24")) TextButton(onClick = onToggleSimpleToolbar, modifier = Modifier.anchor("横向き 縦向き 位置")) {
          Text("簡易バーは下に固定中。詳細バーに変更して位置を選ぶ")
        }
        if (uiState.settings.showsOption("setting.44")) listOf(false, true).forEach { landscape ->
          val name = if (landscape) "横向き" else "縦向き"
          Text("$name のツールバー" + (if (isLandscape == landscape) "（現在）" else ""), Modifier.anchor("$name 位置"), style = MaterialTheme.typography.labelLarge)
          val selected = if (landscape) uiState.settings.landscapeToolbarPosition else uiState.settings.portraitToolbarPosition
          ResetSetting(name, selected != ToolbarPosition.BOTTOM) { onSetOrientationToolbarPosition(landscape, ToolbarPosition.BOTTOM) }
          FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            ToolbarPosition.entries.forEach { pos ->
              FilterChip(selected = selected == pos,
                onClick = { onSetOrientationToolbarPosition(landscape, pos) },
                label = { Text(pos.displayName) })
            }
          }
        }
        Text("ボタンと片手操作", Modifier.anchor("片手 ミニバー ラベル"), style = MaterialTheme.typography.labelLarge)
        DefaultSwitch("ツール名ラベルを表示", uiState.settings.showToolLabels, defaults.showToolLabels, onToggleToolLabels)
        DefaultSwitch("片手で使うミニバー", uiState.settings.oneHandedFloatingBar, defaults.oneHandedFloatingBar, onToggleOneHandedBar)
        if (uiState.settings.showsOption("setting.28")) {
          DefaultSwitch("片手ミニバーを右側に配置", uiState.settings.oneHandedBarOnRight, defaults.oneHandedBarOnRight, onToggleOneHandedBarOnRight)
        }

        HorizontalDivider()

        // Stylus / Scribble / Canvas Accessibility & Display (C-11, C-12, C-16, C-17, C-21, C-22, R2-06, N-05)
      } else if (sectionId == "menu.008") {
        Text(if (uiState.settings.oneHandedFloatingBar) "片手バー　" + (if (uiState.settings.oneHandedBarOnRight) "右側" else "左側") else "片手バー　オフ")
        HandPreview(uiState.settings.leftHandedMode, uiState.settings.oneHandedFloatingBar, uiState.settings.oneHandedBarOnRight)
        Text(if (uiState.settings.leftHandedMode) "ズーム　　｜　用紙　｜　　ペン色" else "ペン色　　｜　用紙　｜　　ズーム",
          modifier = Modifier.padding(12.dp), color = MaterialTheme.colorScheme.primary)
        Text("画面の色",Modifier.anchor("目に優しい 温色 アイケア フィルタ 強さ"))
        HorizontalDivider()
        Text("画面の色")
        SettingLevel("目に優しい温色フィルタの強さ", uiState.settings.eyeCareStrength, 0.05f..0.55f, defaults.eyeCareStrength, onSetEyeCareStrength)
        Text("操作する手と表示", Modifier.anchor("左利き HUD 白紙 ページ番号 ダーク ズーム"))
        DefaultSwitch("左利き用にペン色・ズーム・片手バー・ページ送り・パネルを左右反転", uiState.settings.leftHandedMode, defaults.leftHandedMode, onToggleLeftHandedMode)
        DefaultSwitch("ダークUIでも白紙キャンバスを維持", uiState.settings.keepPaperWhiteInDarkMode, defaults.keepPaperWhiteInDarkMode, onToggleKeepPaperWhiteInDarkMode)
        DefaultSwitch("ページ番号を表示", uiState.settings.showPageNumberHud, defaults.showPageNumberHud, onToggleShowPageNumberHud)
        if (uiState.settings.showsOption("setting.35")) DefaultSwitch("ズームとロックのボタンを表示", uiState.settings.showQuickHud, defaults.showQuickHud, onToggleShowQuickHud)
        DefaultSwitch("画面端「前へ/次へ」ページ送りボタンを表示", uiState.settings.showPersistentPageNavButtons, defaults.showPersistentPageNavButtons, onTogglePersistentPageNavButtons)

      } else if (sectionId == "menu.009") {
        Text("夜間の表示",Modifier.anchor("時間帯 減光 明るさ 夜間"))
        EveningOptions(uiState.settings,onWritingOptions)
        SettingLevel("こすって消す感度（線を往復して塗りつぶす）", uiState.settings.scribbleEraseSensitivity, 0.1f..1f, defaults.scribbleEraseSensitivity, onSetScribbleSensitivity)
        SettingLevel("目に優しい温色フィルタの強さ", uiState.settings.eyeCareStrength, 0.05f..0.55f, defaults.eyeCareStrength, onSetEyeCareStrength)
        DefaultSwitch("温色フィルタを適用", uiState.settings.eyeCareFilterEnabled, defaults.eyeCareFilterEnabled) {
          onWritingOptions { it.copy(eyeCareFilterEnabled = !it.eyeCareFilterEnabled) }
        }
        HorizontalDivider()
        Text("環境音",Modifier.anchor("環境音 音量 ボリューム"))
        SettingLevel("環境音の音量", uiState.settings.ambientSoundVolume, 0.05f..1f, defaults.ambientSoundVolume, onSetAmbientVolume)
      } else if (sectionId == "menu.010") {
        Text("下の枠にペン先を近づけてボタンを押すと番号を確認できます。")
        var pressed by remember { mutableStateOf(0) }
        StylusCheck { pressed = it }
        if (pressed == 0) Text("反応しない場合は、端末のペン設定でボタン操作をアプリに渡せるか確認してください。",style=MaterialTheme.typography.bodySmall)
        Text("スタイラス第1ボタン割当", Modifier.anchor("第1ボタン").background(if (pressed == 1) matchHighlight else Color.Transparent), style = MaterialTheme.typography.labelMedium)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          ResetSetting("第1ボタン", uiState.settings.stylusPrimaryButtonAction != defaults.stylusPrimaryButtonAction) {
            onSetStylusPrimaryAction(defaults.stylusPrimaryButtonAction)
          }
          StylusButtonAction.entries.forEach { act ->
            FilterChip(
              selected = uiState.settings.stylusPrimaryButtonAction == act,
              onClick = { onSetStylusPrimaryAction(act) },
              label = { Text(act.displayName) },
            )
          }
        }
        Text("スタイラス第2ボタン割当", Modifier.anchor("第2ボタン").background(if (pressed == 2) matchHighlight else Color.Transparent), style = MaterialTheme.typography.labelMedium)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          ResetSetting("第2ボタン", uiState.settings.stylusSecondaryButtonAction != defaults.stylusSecondaryButtonAction) {
            onSetStylusSecondaryAction(defaults.stylusSecondaryButtonAction)
          }
          StylusButtonAction.entries.forEach { act ->
            FilterChip(
              selected = uiState.settings.stylusSecondaryButtonAction == act,
              onClick = { onSetStylusSecondaryAction(act) },
              label = { Text(act.displayName) },
            )
          }
        }
        FilterChip(uiState.settings.simplePenDoubleTap, { onSimpleDoubleTap(!uiState.settings.simplePenDoubleTap) },
          { Text("簡易バーでも同じペンの2回タップを使う") })
        Text("「ペン」ボタンを2回タップしたとき", Modifier.anchor("ダブルタップ 2回タップ"), style = MaterialTheme.typography.labelMedium)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          ResetSetting("ダブルタップ", uiState.settings.stylusDoubleTapAction != defaults.stylusDoubleTapAction) {
            onSetStylusDoubleTapAction(defaults.stylusDoubleTapAction)
          }
          StylusButtonAction.entries.forEach { act ->
            FilterChip(
              selected = uiState.settings.stylusDoubleTapAction == act,
              onClick = { onSetStylusDoubleTapAction(act) },
              label = { Text(act.displayName) },
            )
          }
        }

        HorizontalDivider()

      } else if (sectionId == "menu.003") {
        OutlinedTextField(titleEdit, { titleEdit = it }, label = { Text("ノートタイトル") },
          singleLine = true, isError = titleEdit.isBlank(), modifier = Modifier.fillMaxWidth())
        ResetSetting("タイトル", titleEdit != title) { titleEdit = title }
        if (titleEdit.isBlank()) Text("タイトルを入力してください", color = MaterialTheme.colorScheme.error)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          (uiState.otherNotebooks.filterNot { it.isLocked }.flatMap { it.tags } + uiState.meta?.tags.orEmpty()).distinct().take(12).forEach { tag ->
            val current = tagsEdit.split(',', '、', '，').map { it.trim() }.filter { it.isNotEmpty() }
            FilterChip(tag in current, { tagsEdit = (if (tag in current) current - tag else current + tag).joinToString(", ") },
              label = { Text(tag) })
          }
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
          OutlinedTextField(tag, { tag = it }, modifier = Modifier.weight(1f), label = { Text("新しいタグ") }, singleLine = true,
            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(imeAction = androidx.compose.ui.text.input.ImeAction.Done),
            keyboardActions = androidx.compose.foundation.text.KeyboardActions(onDone = { addTag() }))
          TextButton({ addTag() },enabled = tag.isNotBlank()) { Text("追加") }
        }
        OutlinedTextField(tagsEdit, { tagsEdit = it }, label = { Text("タグ（カンマ区切り）") },
          singleLine = true, modifier = Modifier.fillMaxWidth())
        ResetSetting("タグ", tagsEdit != tags) { tagsEdit = tags }
      } else if (sectionId == "menu.006") {
        Text("罫線を変更する範囲", Modifier.anchor("横罫 方眼 無地"),style = MaterialTheme.typography.labelLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          listOf("このページ","次から","ノートの標準","全ページ").forEachIndexed { i,t ->
            FilterChip(scopeIndex == i,{ scopeIndex = i },{ Text(t) })
          }
        }
        val currentT = when (scopeIndex) {
          0 -> uiState.currentPage?.templateOverride ?: uiState.meta?.template
          1 -> uiState.meta?.nextPaper ?: uiState.currentPage?.templateOverride ?: uiState.meta?.template
          else -> uiState.meta?.template
        }
        var confirmPaper by remember {mutableStateOf<PaperTemplate?>(null)}
        confirmPaper?.let { t ->
          val affected=uiState.pages.count { !it.isCoverPage && it.pdfPageIndex==null }
          AlertDialog({confirmPaper=null},title={Text("全ページを「${t.displayName}」に変更？")},
            text={Text("表紙・PDFを除く $affected 枚の個別の罫線・SVG用紙も置き換えます。元に戻せません。")},
            confirmButton={TextButton({confirmPaper=null;onAllPaper(t)}){Text("変更")}},
            dismissButton={TextButton({confirmPaper=null}){Text("キャンセル")}})
        }
        fun applyPaper(t: PaperTemplate) {
          if(scopeIndex==3) { confirmPaper=t; return }
          when (scopeIndex) { 0 -> onSetTemplateCurrentOnly(t); 1 -> onNextPaper(t); else -> onSetTemplateDefault(t) }
        }
        if (uiState.meta?.nextPaper != null) TextButton({ onNextPaper(null) }) { Text("次からの指定を解除して、今の紙を引き継ぐ") }
        Text("PDF原稿は変更しません。PDFページ ${uiState.pages.count { it.pdfPageIndex != null }} 枚",style = MaterialTheme.typography.bodySmall)
        val texture = uiState.currentPage?.paperTexture ?: uiState.meta?.paperTexture ?: PaperTexture.PLAIN
        val bg = uiState.currentPage?.backgroundColorHex ?: uiState.meta?.paperBackgroundColorHex ?: PAPER_BG_COLOR_PRESETS.first()
        TextButton({ onAutomaticCover(); onDismiss() }) { Text("表紙を1ページ目の自動表示に戻す") }
        TextButton({ onDismiss(); onPaperStudio() }) { Text("背景色・罫線・グラデーションを詳しく編集") }
        if (scopeIndex == 2) {
          val affected = uiState.pages.count { it.templateOverride == null || it.id == uiState.currentPage?.id }
          Text("変更 $affected 枚　個別用紙を維持 ${uiState.pages.size-affected} 枚")
        }
        PaperSample(currentT ?: PaperTemplate.GRID, texture, bg)
        Text(if(scopeIndex==3) "表紙・PDF以外の個別用紙を含めて変更" else if (scopeIndex == 1) "今あるページは変えず、今後追加する紙に反映" else if (applyTemplateCurrentOnly) "${uiState.currentPageIndex + 1}ページ目だけに反映" else
          "現在のページ・標準用紙のページ・今後追加するページに反映。ほかの個別指定は維持します。", style = MaterialTheme.typography.bodySmall)
        ResetSetting("用紙", currentT != PaperTemplate.GRID) {
          applyPaper(PaperTemplate.GRID)
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          PaperTemplate.entries.forEach { t ->
            FilterChip(
              selected = currentT == t,
              onClick = {
                applyPaper(t)
              },
              label = { Text(t.displayName) },
            )
          }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          val currentBg = bg
          PaperTexture.entries.forEach { tex ->
            FilterChip(
              selected = (uiState.currentPage?.paperTexture ?: uiState.meta?.paperTexture) == tex,
              onClick = { onSetPaperStyle(tex, currentBg) },
              label = { Text(tex.displayName) },
            )
          }
        }

        ResetSetting("質感", texture != PaperTexture.PLAIN) { onSetPaperStyle(PaperTexture.PLAIN, bg) }
        Text("このページの背景色", style = MaterialTheme.typography.labelLarge)
        FlowRow {
          PAPER_BG_COLOR_PRESETS.forEachIndexed { index, hex ->
            FilterChip(selected = bg == hex, onClick = { onSetPaperStyle(texture, hex) },
              label = { Box(Modifier.size(24.dp).background(Color(hex))) },
              modifier = Modifier.semantics { contentDescription = "背景色 ${index+1}" })
          }
        }
        ResetSetting("背景色", bg != PAPER_BG_COLOR_PRESETS.first()) { onSetPaperStyle(texture, PAPER_BG_COLOR_PRESETS.first()) }
        if (uiState.customTemplates.isNotEmpty()) {
          Text("保存済みAI用紙テンプレート", style = MaterialTheme.typography.labelLarge)
          FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            uiState.customTemplates.forEach { tmpl ->
              OutlinedButton(onClick = { onDismiss(); onApplyCustomTemplate(tmpl) }) { Text(tmpl.name) }
            }
          }
        }

      } else if (sectionId == "menu.007") {
        val clipboard = androidx.compose.ui.platform.LocalClipboardManager.current
        var snippet by remember { mutableStateOf<String?>(null) }
        TextButton(onClick = {
          snippet = runCatching { clipboard.getText()?.text }.getOrNull().orEmpty()
        }) { Text("端末のコピー内容を確認") }
        snippet?.let { value ->
          when {
            value.isBlank() -> Text("貼り付けられる文字がありません。文字をコピーしてもう一度確認してください。")
            value.length > 20000 -> Text("長すぎるため、2万文字以内に分けてコピーしてください。")
            else -> {
              Text(value, maxLines = 4, overflow = TextOverflow.Ellipsis)
              FilledTonalButton(onClick = { onDismiss(); onPasteClipboard(ClipboardEntry(text = value)) }) {
                Text("${value.length}文字をこのページに貼り付け")
              }
            }
          }
        }
        if (uiState.customStamps.isEmpty()) Text("選択した図形をスタンプに登録すると、ここから使えます。")
        Row(Modifier.horizontalScroll(rememberScrollState())) {
          TextButton({onDismiss();onRepeatPlacement(false)},enabled=uiState.pageObjects.images.isNotEmpty()){Text("直前の画像を複製")}
          TextButton({onDismiss();onRepeatPlacement(true)},enabled=uiState.pageObjects.shapes.isNotEmpty()){Text("直前の図形を複製")}
        }
        for(shape in listOf(false,true)){
          val label=if(shape)"図形" else "画像"
          Row(Modifier.horizontalScroll(rememberScrollState())){
            TextButton({onPinMaterial(shape)},enabled=if(shape)uiState.pageObjects.shapes.isNotEmpty() else uiState.pageObjects.images.isNotEmpty()){
              Text("直前の${label}を固定")
            }
            TextButton({onDismiss();onReuseMaterial(shape)}){Text("固定した${label}を貼る")}
          }
        }
        Text("文字履歴")
        if (uiState.clipboardHistory.isEmpty()) Text("コピーした内容はここから貼り付けられます。")
        if (uiState.clipboardHistory.isNotEmpty()) {
          HorizontalDivider()
          Text("クリップボード履歴（${uiState.currentPageIndex + 1}ページに貼付）", style = MaterialTheme.typography.labelLarge)
          FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            uiState.clipboardHistory.forEach { entry ->
              Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                OutlinedButton(modifier = Modifier.weight(1f), onClick = { onDismiss(); onPasteClipboard(entry) }) {
                  Text(entry.text, maxLines = 3, overflow = TextOverflow.Ellipsis)
                }
                DeleteItem("履歴", entry.id, entry.text.take(18)) { onRemoveClipboard(entry) }
              }
            }
          }
        }
        if (uiState.customStamps.isNotEmpty()) {
          HorizontalDivider()
          val recentStamps = uiState.customStamps.filter { it.lastUsedAtMs > 0L }.sortedByDescending { it.lastUsedAtMs }
          if (recentStamps.isNotEmpty()) {
            Text("最近使ったスタンプ (${recentStamps.size})", style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              recentStamps.take(8).forEach { st ->
                FilledTonalButton(onClick = { onDismiss(); onInsertStamp(st) }) {
                  Text(if (st.vectorStrokes.isNotEmpty()) "${st.name} [編集可]" else st.name)
                }
              }
            }
          }
          Text("マイ図形スタンプ (${uiState.customStamps.size})", style = MaterialTheme.typography.labelLarge)
          FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            uiState.customStamps.forEach { st ->
              FilledTonalButton(onClick = { onDismiss(); onInsertStamp(st) }) {
                Text(if (st.vectorStrokes.isNotEmpty()) "${st.name} [編集可]" else st.name)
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
        var query by remember { mutableStateOf("") }
        OutlinedTextField(query, { query = it }, label = { Text("ノート名で検索") }, singleLine = true)
        val matches = notebooks.filter { !it.isLocked && it.title.contains(query.trim(), true) }
        if (matches.isEmpty()) {
          Text(if (query.isBlank()) "別のノートを作成するか、ロックを解除してください。" else "一致するノートがありません。検索語を短くしてみてください。")
        } else {
          matches.forEach { meta ->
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

@Composable
private fun StylusCheck(pressed: (Int) -> Unit) {
  var result by remember { mutableStateOf("ペンのボタンを確認") }
  androidx.compose.ui.viewinterop.AndroidView(
    modifier = Modifier.fillMaxWidth().height(64.dp),
    factory = { context ->
      android.widget.TextView(context).apply {
        gravity = android.view.Gravity.CENTER
        setBackgroundColor(0xffd9eee9.toInt())
        setTextColor(0xff153b39.toInt())
        fun check(e: android.view.MotionEvent): Boolean {
          when {
            e.getToolType(0)==android.view.MotionEvent.TOOL_TYPE_ERASER -> result="後端の消しゴム"
            e.isButtonPressed(android.view.MotionEvent.BUTTON_STYLUS_PRIMARY) -> result = "第1ボタン"
            e.isButtonPressed(android.view.MotionEvent.BUTTON_STYLUS_SECONDARY) -> result = "第2ボタン"
            else -> return false
          }
          pressed(when(result) { "第1ボタン" -> 1; "第2ボタン" -> 2; else -> 3 })
          return true
        }
        setOnGenericMotionListener { _, event -> check(event) }
        setOnHoverListener { _, event -> check(event) }
        setOnTouchListener { _, event -> check(event) }
      }
    }, update = { it.text = result })
}
