package com.mynote.app.ui.home
import androidx.compose.material.icons.filled.*

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.filled.CheckBoxOutlineBlank
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.Draw
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import com.mynote.app.ui.PanelAction
import com.mynote.app.ui.ActionPanel
import com.mynote.app.ui.ActionDialog
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.shape.CircleShape
import com.mynote.app.data.AppSettings
import com.mynote.app.data.COVER_COLOR_PRESETS
import com.mynote.app.data.DailyStudyMetric
import com.mynote.app.data.DueTapeItem
import com.mynote.app.data.FsrsRating
import com.mynote.app.data.FsrsScheduler
import com.mynote.app.data.NotebookDocument
import com.mynote.app.data.NotebookMeta
import com.mynote.app.data.SmartAccessBundle
import com.mynote.app.data.WebDavConfig
import com.mynote.app.data.WebDavProviderPreset
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

/**
 * Quick-Create bottom sheet shown on long-press of `+` or quick-launch tiles (Spec Item 16).
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun QuickCreateTileSheet(
  onDismiss: () -> Unit,
  onQuickCanvas: () -> Unit,
  onQuickDocument: () -> Unit = {},
  onQuickText: () -> Unit,
  onQuickAudio: () -> Unit,
  onImportPdf: () -> Unit,
  onDocumentScan: () -> Unit,
  onTakePhoto: () -> Unit,
  onCreateFolder: () -> Unit,
  onImportMultiPdf: () -> Unit = {},
  onCreateDiary: () -> Unit = {},
  onOpenSmartViews: () -> Unit = {},
  lastSummary: SmartAccessBundle? = null,
  onImportOfficeEpub: () -> Unit = {},
  onImportMarkdown: () -> Unit = {},
  onOpenWebClipper: () -> Unit = {},
  onOpenAudioOverview: () -> Unit = {},
  onOpenWearVoiceSync: () -> Unit = {},
  onOpenScreenOffOverlay: () -> Unit = {},
  onOpenCitationAsk: () -> Unit = {},
  onOpenEmailToNote: () -> Unit = {},
  onOpenEinkCompanion: () -> Unit = {},
  destination: String = "マイノート",
) {
  ActionDialog(onDismiss) {
    var fullPath by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    TextButton(onClick = { fullPath = !fullPath }) {
      Text("作成先　" + if (!fullPath && destination.length > 24) "…"+destination.takeLast(24) else destination)
    }
    ActionPanel("作成・取り込み", "PDF、録音、フォルダなど",
      listOf(
        PanelAction("ノートを作成", "方眼にすぐ書く", Icons.Default.GridOn, featured = true) { onDismiss(); onQuickCanvas() },
        PanelAction("ノートを作成", "用紙・表紙を選ぶ", Icons.Default.MenuBook, featured = true) { onDismiss(); onQuickText() },
        PanelAction("ノートを作成", "ドキュメント形式", Icons.Default.TextFields, featured = true) { onDismiss(); onQuickDocument() },
        PanelAction("ノートを作成", "音声録音ノート", Icons.Default.Mic) { onDismiss(); onQuickAudio() },
        PanelAction("ノートを作成", "フォルダ作成", Icons.Default.CreateNewFolder, featured = true) { onDismiss(); onCreateFolder() },
        PanelAction("ノートを作成", "デジタルダイアリー", Icons.Default.Draw) { onDismiss(); onCreateDiary() },
        PanelAction("ファイルを取り込む", "PDF読込", Icons.Default.PictureAsPdf, featured = true) { onDismiss(); onImportPdf() },
        PanelAction("ファイルを取り込む", "複数PDF一括", Icons.Default.PictureAsPdf) { onDismiss(); onImportMultiPdf() },
        PanelAction("ファイルを取り込む", "書類スキャン", Icons.Default.DocumentScanner, featured = true) { onDismiss(); onDocumentScan() },
        PanelAction("ファイルを取り込む", "カメラ撮影", Icons.Default.CameraAlt) { onDismiss(); onTakePhoto() },
        PanelAction("ファイルを取り込む", "Office / EPUB取込", Icons.Default.Description) { onDismiss(); onImportOfficeEpub() },
        PanelAction("ファイルを取り込む", "Markdown取込", Icons.Default.Code) { onDismiss(); onImportMarkdown() },
        PanelAction("ファイルを取り込む", "Webクリッパー", Icons.Default.Search) { onDismiss(); onOpenWebClipper() },
        PanelAction("ファイルを取り込む", "メール取込 (.eml/IMAP)", Icons.Default.TextFields) { onDismiss(); onOpenEmailToNote() },
        PanelAction("学習・整理", "スマート集約", Icons.Default.Dashboard, detail = (lastSummary?.let {
          "（前回）未完了${it.todos.size}・画像${it.photos.size}・録音${it.audios.size}・しおり${it.bookmarks.size}"
        } ?: "　未完了・画像・録音・しおり")) { onDismiss(); onOpenSmartViews() },
        PanelAction("学習・整理", "AI音声要約", Icons.Default.Mic) { onDismiss(); onOpenAudioOverview() },
        PanelAction("学習・整理", "引用AI検索", Icons.Default.FormatQuote) { onDismiss(); onOpenCitationAsk() },
        PanelAction("端末と連携", "ウォッチ音声同期", Icons.Default.Watch) { onDismiss(); onOpenWearVoiceSync() },
        PanelAction("端末と連携", "画面オフ・常駐メモ", Icons.Default.ScreenLockPortrait) { onDismiss(); onOpenScreenOffOverlay() },
        PanelAction("端末と連携", "E-Ink / PC・Web連携", Icons.Default.Computer) { onDismiss(); onOpenEinkCompanion() },
      ), onDismiss)
  }
}

/**
 * GitHub-style 12-week Study Contribution Heatmap & Dashboard (Spec Item 36).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StudyDashboardSheet(
  stats: List<DailyStudyMetric>,
  notebookCount: Int,
  dueCount: Int = 0,
  onCreate: (() -> Unit)? = null,
  onReview: () -> Unit = {},
  onBundle: () -> Unit = {},
  embedded: Boolean = false,
  onDismiss: () -> Unit,
) {
  val totalStrokes = stats.sumOf { it.strokeCount }
  val totalFocus = stats.sumOf { it.focusMinutes }
  val totalRec = stats.sumOf { it.recordingMinutes }
  val totalTapes = stats.sumOf { it.tapeReviewCount }
  val byDate = remember(stats) { stats.associateBy { it.dateKey } }

  val gridDays = remember(byDate) {
    val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    val cal = Calendar.getInstance()
    cal.add(Calendar.DAY_OF_YEAR, -83)
    (0 until 84).map {
      val key = fmt.format(cal.time)
      cal.add(Calendar.DAY_OF_YEAR, 1)
      byDate[key] ?: DailyStudyMetric(key)
    }
  }

  val primary = MaterialTheme.colorScheme.primary
  val surfaceVar = MaterialTheme.colorScheme.surfaceVariant

  val content: @Composable () -> Unit = {
    if (!embedded) Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
      Text("今日の学習", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
      TextButton(onClick = onDismiss) { Text("閉じる") }
    }
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .verticalScroll(rememberScrollState())
        .padding(horizontal = 20.dp, vertical = 10.dp).padding(bottom = if (embedded) 90.dp else 0.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      if (dueCount > 0) {
        Button(onClick = { onDismiss(); onReview() }, modifier = Modifier.fillMaxWidth()) {
          Text("復習を始める　${dueCount}件")
        }
      } else {
        Text(if (notebookCount == 0) "まずはノートを作って、覚えたい答えをテープで隠してみましょう。"
          else "今日の復習はありません。テープで隠した答えは復習の時期になるとここに表示されます。")
      }
      if (notebookCount == 0 && onCreate != null) Button(onCreate) { Text("ノート作成・PDF取込") }
      if (notebookCount > 0) {
        OutlinedButton(onClick = { onDismiss(); onBundle() }, modifier = Modifier.fillMaxWidth()) {
          Text(if (notebookCount == 1) "このノートからまとめを作る" else "複数のノートからまとめノートを作る")
        }
      }
      Text("過去12週間の記録", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        StatSummaryCard("筆記ストローク", "$totalStrokes", Modifier.weight(1f))
        StatSummaryCard("集中時間", "${totalFocus}分", Modifier.weight(1f))
        StatSummaryCard("暗記復習", "${totalTapes}回", Modifier.weight(1f))
        StatSummaryCard("総ノート", "${notebookCount}冊", Modifier.weight(1f))
      }

      if (totalRec > 0) {
        Text("累計音声記録: ${totalRec}分", style = MaterialTheme.typography.labelMedium)
      }

      Text("直近7日　筆記 ${gridDays.takeLast(7).sumOf { it.strokeCount }}本　集中 ${gridDays.takeLast(7).sumOf { it.focusMinutes }}分")
      var tappedDay by remember { mutableStateOf(-1) }
      Text("直近12週間の学習ヒートマップ", style = MaterialTheme.typography.labelLarge)
      Surface(
        shape = RoundedCornerShape(14.dp),
        color = surfaceVar.copy(alpha = 0.45f),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Canvas(
          modifier = Modifier
            .fillMaxWidth()
            .height(if (androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp >= 720) 210.dp else 146.dp)
            .padding(12.dp).pointerInput(Unit) {
              detectTapGestures { pos ->
                val gap = 4.dp.toPx()
                val cell = minOf((size.width - 11 * gap) / 12, (size.height - 6 * gap) / 7).coerceAtLeast(6f)
                val x = pos.x - (size.width - 12 * cell - 11 * gap)/2
                val col = (x / (cell + gap)).toInt()
                val row = (pos.y / (cell + gap)).toInt()
                if (x >= 0 && col in 0..11 && row in 0..6) tappedDay = col*7 + row
              }
            },
        ) {
          val cols = 12
          val rows = 7
          val gap = 4.dp.toPx()
          val cellSize = minOf(
            (size.width - gap * (cols - 1)) / cols,
            (size.height - gap * (rows - 1)) / rows,
          ).coerceAtLeast(6f)
          gridDays.forEachIndexed { idx, metric ->
            val col = idx / rows
            val row = idx % rows
            val score = metric.strokeCount + metric.focusMinutes * 15 + metric.tapeReviewCount * 20
            val color = when {
              score <= 0 -> surfaceVar
              score < 30 -> primary.copy(alpha = 0.28f)
              score < 100 -> primary.copy(alpha = 0.55f)
              score < 250 -> primary.copy(alpha = 0.80f)
              else -> primary
            }
            val left = (size.width - cols * cellSize - gap * (cols - 1)) / 2 + col * (cellSize + gap)
            val top = row * (cellSize + gap)
            drawRoundRect(
              color = color,
              topLeft = Offset(left, top),
              size = Size(cellSize, cellSize),
              cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx()),
            )
          }
        }
      }

      gridDays.getOrNull(tappedDay)?.let { day ->
        Text("${day.dateKey}　筆記 ${day.strokeCount}本　集中 ${day.focusMinutes}分　復習 ${day.tapeReviewCount}回")
      }
      Text("マスを押して日別に確認。右下が今日です。", style = MaterialTheme.typography.bodySmall)
      var daily by remember { mutableStateOf(false) }
      TextButton({ daily = !daily }) { Text(if (daily) "日別の記録を閉じる" else "日別の記録を確認") }
      if (daily) gridDays.asReversed().forEach { day ->
        val date = java.time.LocalDate.parse(day.dateKey)
        Text("${date.format(java.time.format.DateTimeFormatter.ofPattern("M/d（E）", Locale.JAPAN))}　筆記 ${day.strokeCount}本　集中 ${day.focusMinutes}分　復習 ${day.tapeReviewCount}回",
          style = MaterialTheme.typography.bodySmall)
      }
      Spacer(Modifier.height(12.dp))
    }
  }
  if (embedded) content() else ActionDialog(onDismiss) { content() }
}

@Composable
private fun StatSummaryCard(label: String, value: String, modifier: Modifier = Modifier) {
  Surface(
    shape = RoundedCornerShape(12.dp),
    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
    modifier = modifier,
  ) {
    Column(
      modifier = Modifier.padding(10.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
      Text(label, style = MaterialTheme.typography.labelSmall)
    }
  }
}

/**
 * Parses a human page-range expression like `"1-5, 12, 18-20"` into 0-based page indices
 * clamped to `0 until maxPages`. Supports Japanese punctuation (`、`, `，`, `〜`, `ー`, `－`).
 */
fun parsePageRangeExpression(input: String, maxPages: Int): Set<Int> {
  if (maxPages <= 0 || input.isBlank()) return emptySet()
  val normalized = input
    .replace('、', ',')
    .replace('，', ',')
    .replace('；', ',')
    .replace(';', ',')
    .replace('〜', '-')
    .replace('～', '-')
    .replace('ー', '-')
    .replace('－', '-')
    .replace('–', '-')
    .replace('—', '-')
    .replace('−', '-')
    .replace('　', ' ')
    .replace(Regex("""[ \t]*-[ \t]*"""), "-")
  val result = linkedSetOf<Int>()
  normalized.split(",", " ", "\t", "\n")
    .map { it.trim() }
    .filter { it.isNotEmpty() }
    .forEach { token ->
      if ('-' in token) {
        val parts = token.split('-', limit = 2)
        val a = parts.getOrNull(0)?.trim()?.toIntOrNull()
        val b = parts.getOrNull(1)?.trim()?.toIntOrNull()
        if (a != null && b != null && a > 0 && b > 0) {
          val start = minOf(a, b)
          val end = maxOf(a, b).coerceAtMost(maxPages)
          for (p in start..end) {
            result.add(p - 1)
          }
        }
      } else {
        val p = token.toIntOrNull()
        if (p != null && p in 1..maxPages) {
          result.add(p - 1)
        }
      }
    }
  return result
}

internal class StudyBundleSelection {
  val selectedPages = mutableStateMapOf<String, Set<Int>>()
  val selectionOrder = mutableStateListOf<String>()
  // Keep a notebook's position while a range is incomplete (e.g. "1-").
  private val pendingPositions = mutableMapOf<String, Int>()

  fun updateSelection(notebookId: String, nextSet: Set<Int>, editingRange: Boolean = false) {
    selectedPages[notebookId] = nextSet
    if (nextSet.isNotEmpty()) {
      val position = pendingPositions.remove(notebookId) ?: selectionOrder.size
      if (notebookId !in selectionOrder) {
        selectionOrder.add(position.coerceAtMost(selectionOrder.size), notebookId)
      }
    } else {
      val position = selectionOrder.indexOf(notebookId)
      if (!editingRange) pendingPositions.remove(notebookId)
      else if (position >= 0) pendingPositions[notebookId] = position
      selectionOrder.remove(notebookId)
    }
  }
}

/**
 * Multi-PDF / Multi-Notebook Page Extractor & Merger into one Exam Study Notebook (Spec Item 35 & v2.1).
 * Supports unlimited notebooks via accordion lazy-loading, full-page horizontal chips,
 * page-range expressions (e.g. `1-5, 12`), title search, and merge-order controls.
 */
@Composable
fun StudyBundleBuilderDialog(
  notebooks: List<NotebookMeta>,
  loadDocument: suspend (String) -> NotebookDocument?,
  onDismiss: () -> Unit,
  onCreateBundle: (title: String, selections: List<Pair<String, List<Int>>>) -> Unit,
) {
  val scope = rememberCoroutineScope()
  var title by remember { mutableStateOf("試験対策まとめノート") }
  var searchQuery by remember { mutableStateOf("") }
  val expandedIds = remember { mutableStateMapOf<String, Boolean>() }
  val loadingIds = remember { mutableStateMapOf<String, Boolean>() }
  val loadedDocs = remember { mutableStateMapOf<String, NotebookDocument>() }
  val selection = remember { StudyBundleSelection() }
  val selectedPages = selection.selectedPages
  val selectionOrder = selection.selectionOrder
  val rangeInputs = remember { mutableStateMapOf<String, String>() }

  fun ensureLoaded(notebookId: String, onLoaded: ((NotebookDocument) -> Unit)? = null) {
    val cached = loadedDocs[notebookId]
    if (cached != null) {
      onLoaded?.invoke(cached)
      return
    }
    if (loadingIds[notebookId] == true) return
    loadingIds[notebookId] = true
    scope.launch {
      try {
        loadDocument(notebookId)?.let { doc ->
          loadedDocs[notebookId] = doc
          onLoaded?.invoke(doc)
        }
      } finally {
        loadingIds[notebookId] = false
      }
    }
  }

  val filteredNotebooks = remember(notebooks, searchQuery) {
    val q = searchQuery.trim()
    notebooks.filter { !it.isLocked && (q.isEmpty() || it.title.contains(q, ignoreCase = true)) }
  }

  val orderedPairs = selectionOrder.mapNotNull { id ->
    val set = selectedPages[id].orEmpty()
    if (set.isEmpty()) null else id to set.sorted()
  }
  val totalSelectedPages = orderedPairs.sumOf { it.second.size }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("複数PDF/ノートページ統合") },
    text = {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .heightIn(max = 460.dp)
          .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        OutlinedTextField(
          value = title,
          onValueChange = { title = it },
          label = { Text("まとめノート名") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
          value = searchQuery,
          onValueChange = { searchQuery = it },
          placeholder = { Text("ノート名で絞り込み") },
          leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
        Text("取り込むページを選択（タップで展開・全ページ選択可）", style = MaterialTheme.typography.labelLarge)

        if (filteredNotebooks.isEmpty()) {
          Text(
            "該当するノートがありません。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }

        filteredNotebooks.forEach { meta ->
          val doc = loadedDocs[meta.id]
          val selSet = selectedPages[meta.id].orEmpty()
          val isExpanded = expandedIds[meta.id] == true
          val isLoading = loadingIds[meta.id] == true
          val pageCount = (doc?.pages?.size ?: meta.pageIds.size).coerceAtLeast(1)
          val orderIdx = selectionOrder.indexOf(meta.id)

          Surface(
            shape = RoundedCornerShape(10.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                IconButton(
                  onClick = {
                    val toggleTarget = if (selSet.size == pageCount) emptySet() else (0 until pageCount).toSet()
                    if (doc == null) {
                      ensureLoaded(meta.id) { loaded ->
                        val loadedCount = loaded.pages.size.coerceAtLeast(1)
                        selection.updateSelection(
                          meta.id,
                          if (selSet.size == loadedCount) emptySet() else (0 until loadedCount).toSet(),
                        )
                      }
                    } else {
                      selection.updateSelection(meta.id, toggleTarget)
                    }
                  },
                  modifier = Modifier.size(30.dp),
                ) {
                  Icon(
                    imageVector = if (selSet.isNotEmpty()) Icons.Default.CheckBox else Icons.Default.CheckBoxOutlineBlank,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                  )
                }
                Spacer(Modifier.width(4.dp))
                Column(
                  modifier = Modifier
                    .weight(1f)
                    .clickable {
                      val nextExp = !isExpanded
                      expandedIds[meta.id] = nextExp
                      if (nextExp) ensureLoaded(meta.id)
                    },
                ) {
                  Text(
                    text = "${meta.title} (${doc?.pages?.size ?: meta.pageIds.size}P)",
                    fontWeight = FontWeight.SemiBold,
                    style = MaterialTheme.typography.bodyMedium,
                  )
                  if (selSet.isNotEmpty()) {
                    Text(
                      text = "#${orderIdx + 1} ・ ${selSet.size}ページ選択中",
                      style = MaterialTheme.typography.labelSmall,
                      color = MaterialTheme.colorScheme.primary,
                    )
                  }
                }
                if (orderIdx >= 0 && selectionOrder.size > 1) {
                  IconButton(
                    enabled = orderIdx > 0,
                    onClick = {
                      if (orderIdx > 0) {
                        val tmp = selectionOrder[orderIdx - 1]
                        selectionOrder[orderIdx - 1] = selectionOrder[orderIdx]
                        selectionOrder[orderIdx] = tmp
                      }
                    },
                    modifier = Modifier.size(26.dp),
                  ) {
                    Icon(Icons.Default.ArrowUpward, contentDescription = "結合順を上へ", modifier = Modifier.size(16.dp))
                  }
                  IconButton(
                    enabled = orderIdx < selectionOrder.lastIndex,
                    onClick = {
                      if (orderIdx < selectionOrder.lastIndex) {
                        val tmp = selectionOrder[orderIdx + 1]
                        selectionOrder[orderIdx + 1] = selectionOrder[orderIdx]
                        selectionOrder[orderIdx] = tmp
                      }
                    },
                    modifier = Modifier.size(26.dp),
                  ) {
                    Icon(Icons.Default.ArrowDownward, contentDescription = "結合順を下へ", modifier = Modifier.size(16.dp))
                  }
                }
                IconButton(
                  onClick = {
                    val nextExp = !isExpanded
                    expandedIds[meta.id] = nextExp
                    if (nextExp) ensureLoaded(meta.id)
                  },
                  modifier = Modifier.size(28.dp),
                ) {
                  Icon(
                    imageVector = if (isExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    contentDescription = if (isExpanded) "折りたたむ" else "ページを展開",
                  )
                }
              }

              if (isExpanded) {
                when {
                  isLoading && doc == null -> {
                    Row(
                      verticalAlignment = Alignment.CenterVertically,
                      horizontalArrangement = Arrangement.spacedBy(8.dp),
                      modifier = Modifier.padding(start = 8.dp, top = 4.dp),
                    ) {
                      CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                      Text("ページ情報を読み込み中...", style = MaterialTheme.typography.labelSmall)
                    }
                  }
                  doc != null -> {
                    Row(
                      horizontalArrangement = Arrangement.spacedBy(6.dp),
                      verticalAlignment = Alignment.CenterVertically,
                    ) {
                      FilterChip(
                        selected = selSet.size == doc.pages.size,
                        onClick = { selection.updateSelection(meta.id, (0 until doc.pages.size).toSet()) },
                        label = { Text("全選択", style = MaterialTheme.typography.labelSmall) },
                      )
                      FilterChip(
                        selected = false,
                        onClick = { selection.updateSelection(meta.id, emptySet()) },
                        label = { Text("全解除", style = MaterialTheme.typography.labelSmall) },
                      )
                      FilterChip(
                        selected = false,
                        onClick = {
                          rangeInputs[meta.id] = ""
                          selection.updateSelection(meta.id, emptySet())
                        },
                        label = { Text("クリア", style = MaterialTheme.typography.labelSmall) },
                      )
                    }
                    Row(
                      verticalAlignment = Alignment.CenterVertically,
                      horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                      val rangeInput = rangeInputs[meta.id].orEmpty()
                      val parsedRange = remember(rangeInput, doc.pages.size) {
                        parsePageRangeExpression(rangeInput, doc.pages.size)
                      }
                      val invalidRange = rangeInput.isNotBlank() && parsedRange.isEmpty()
                      OutlinedTextField(
                        value = rangeInput,
                        isError = invalidRange,
                        supportingText = if (invalidRange) {
                          { Text("1〜${doc.pages.size}のページ番号を指定してください") }
                        } else null,
                        onValueChange = { expr ->
                          rangeInputs[meta.id] = expr
                          selection.updateSelection(meta.id, parsePageRangeExpression(expr, doc.pages.size), editingRange = true)
                        },
                        placeholder = { Text("例: 1-5, 12, 18-20", style = MaterialTheme.typography.labelSmall) },
                        label = { Text("ページ範囲指定", style = MaterialTheme.typography.labelSmall) },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                      )
                      TextButton(
                        onClick = {
                          selection.updateSelection(meta.id, parsedRange)
                        },
                      ) { Text("反映") }
                    }
                    val pageIndices = remember(doc.pages.size) { (0 until doc.pages.size).toList() }
                    LazyRow(
                      horizontalArrangement = Arrangement.spacedBy(4.dp),
                      modifier = Modifier.fillMaxWidth(),
                    ) {
                      items(pageIndices, key = { it }) { idx ->
                        val checked = idx in selSet
                        FilterChip(
                          selected = checked,
                          onClick = {
                            selection.updateSelection(meta.id, if (checked) selSet - idx else selSet + idx)
                          },
                          label = { Text("P.${idx + 1}", style = MaterialTheme.typography.labelSmall) },
                        )
                      }
                    }
                  }
                }
              }
            }
          }
        }
      }
    },
    confirmButton = {
      Button(
        enabled = orderedPairs.isNotEmpty(),
        onClick = { onCreateBundle(title, orderedPairs) },
      ) {
        Text("統合ノート作成（計 ${totalSelectedPages}P）")
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text("キャンセル") }
    },
  )
}

@Composable
fun EditTagsDialog(
  notebookTitle: String,
  initialTags: List<String>,
  onDismiss: () -> Unit,
  onSave: (String) -> Unit,
) {
  var text by remember(initialTags) { mutableStateOf(initialTags.joinToString(", ")) }
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("タグ編集: $notebookTitle") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
          value = text,
          onValueChange = { text = it },
          label = { Text("タグ（カンマ区切り・階層は / ）") },
          placeholder = { Text("例: 数学/微積, 試験対策") },
          modifier = Modifier.fillMaxWidth(),
        )
        Text(
          text = "「科目/単元」のようにスラッシュ区切りにするとサブタグとして整理できます。",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    },
    confirmButton = {
      TextButton(onClick = { onSave(text) }) { Text("保存") }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text("キャンセル") }
    },
  )
}

/**
 * Item 05: FSRS Today's Due Tape Review dialog accessible from the compact Home banner.
 */
@Composable
fun FsrsReviewDialog(
  dueTapes: List<DueTapeItem>,
  onGrade: (DueTapeItem, remembered: Boolean) -> Unit,
  onJumpToPage: (notebookId: String, pageIndex: Int) -> Unit,
  onDismiss: () -> Unit,
  onGradeRating: ((DueTapeItem, FsrsRating) -> Unit)? = null,
  preview: (suspend (DueTapeItem, Boolean) -> android.graphics.Bitmap?)? = null,
) {
  val current = dueTapes.firstOrNull()
  var answerRevealed by remember(current?.tape?.id) { mutableStateOf(false) }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("今日の復習 (FSRS・残り${dueTapes.size}件)") },
    text = {
      if (current == null) {
        Text("本日の復習予定テープはすべて完了しました！")
      } else {
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
          if (preview != null) androidx.compose.runtime.key(current.pageId, current.tape.id, answerRevealed) {
            val image by androidx.compose.runtime.produceState<android.graphics.Bitmap?>(null) {
              try { value = preview(current, answerRevealed) }
              catch (cancel: kotlinx.coroutines.CancellationException) { throw cancel }
              catch (_: Exception) { value = null }
              catch (_: OutOfMemoryError) { value = null }
            }
            image?.let { androidx.compose.foundation.Image(it.asImageBitmap(), if (answerRevealed) "解答" else "暗記テープの周辺",
              Modifier.fillMaxWidth().height(138.dp)) }
          }
          Text(
            "${current.notebookTitle} — P.${current.pageIndex + 1}",
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary,
          )
          Surface(
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
              Text(
                text = if (answerRevealed) {
                  current.tape.label.ifBlank { "(ラベル未入力の暗記テープ — ページで確認できます)" }
                } else {
                  "この箇所の内容を思い出してみましょう"
                },
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = if (answerRevealed) FontWeight.SemiBold else FontWeight.Normal,
              )
              Text(
                "正解 ${current.tape.correctCount}回 / 要復習 ${current.tape.wrongCount}回",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (!answerRevealed) {
              FilledTonalButton(onClick = { answerRevealed = true }) {
                Text("ラベル・答えを表示")
              }
            }
            TextButton(onClick = {
              onJumpToPage(current.notebookId, current.pageIndex)
            }) {
              Text("ノートで開く")
            }
          }
          if (answerRevealed && onGradeRating != null) {
            FsrsFourRatingRow(
              retrievabilityFraction = FsrsScheduler.retrievability(current.tape),
              onRate = { rating -> onGradeRating(current, rating) },
            )
          }
        }
      }
    },
    confirmButton = {
      if (current != null && answerRevealed && onGradeRating == null) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          FilledTonalButton(onClick = { onGrade(current, false) }) {
            Text("もう一度 (×)")
          }
          Button(onClick = { onGrade(current, true) }) {
            Text("覚えた (○)")
          }
        }
      } else if (current == null) {
        TextButton(onClick = onDismiss) { Text("完了") }
      }
    },
    dismissButton = {
      if (current != null) {
        TextButton(onClick = onDismiss) { Text("あとで") }
      }
    },
  )
}

/**
 * Ticket G-45: Cross-notebook Smart Access sheet aggregating unfinished To-Dos, photos, audios, and bookmarks.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SmartAccessSheet(
  bundle: SmartAccessBundle?,
  onJumpToPage: (notebookId: String, pageIndex: Int) -> Unit,
  onDismiss: () -> Unit,
) {
  var selectedTab by remember { mutableIntStateOf(0) }
  val tabs = listOf("未完了", "画像", "録音", "しおり")

  ModalBottomSheet(onDismissRequest = onDismiss) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 20.dp, vertical = 8.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Text("スマート集約　全ノートから探す", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
      Row(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.horizontalScroll(rememberScrollState()),
      ) {
        tabs.forEachIndexed { idx, label ->
          val count = when (idx) {
            0 -> bundle?.todos?.size ?: 0
            1 -> bundle?.photos?.size ?: 0
            2 -> bundle?.audios?.size ?: 0
            else -> bundle?.bookmarks?.size ?: 0
          }
          FilterChip(
            selected = selectedTab == idx,
            onClick = { selectedTab = idx },
            label = { Text("$label ($count)") },
          )
        }
      }

      Column(
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier
          .fillMaxWidth()
          .heightIn(min = 140.dp, max = 380.dp)
          .verticalScroll(rememberScrollState()),
      ) {
        if (bundle == null) {
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
            Text("ノートを検索・集約しています...")
          }
        } else {
          when (selectedTab) {
            0 -> {
              if (bundle.todos.isEmpty()) Text("未完了のTo-Doはありません。")
              bundle.todos.forEach { todo ->
                Surface(
                  onClick = { onDismiss(); onJumpToPage(todo.notebookId, todo.pageIndex) },
                  shape = RoundedCornerShape(10.dp),
                  color = MaterialTheme.colorScheme.surfaceVariant,
                  modifier = Modifier.fillMaxWidth(),
                ) {
                  Column(modifier = Modifier.padding(10.dp)) {
                    Text("☐ ${todo.text}", fontWeight = FontWeight.SemiBold)
                    Text("${todo.notebookTitle} · P.${todo.pageIndex + 1}", style = MaterialTheme.typography.labelSmall)
                  }
                }
              }
            }
            1 -> {
              if (bundle.photos.isEmpty()) Text("貼付された写真・図表はまだありません。")
              bundle.photos.forEach { photo ->
                Surface(
                  onClick = { onDismiss(); onJumpToPage(photo.notebookId, photo.pageIndex) },
                  shape = RoundedCornerShape(10.dp),
                  color = MaterialTheme.colorScheme.surfaceVariant,
                  modifier = Modifier.fillMaxWidth(),
                ) {
                  Column(modifier = Modifier.padding(10.dp)) {
                    Text("🖼 ${photo.fileName}", fontWeight = FontWeight.SemiBold)
                    Text("${photo.notebookTitle} · P.${photo.pageIndex + 1}", style = MaterialTheme.typography.labelSmall)
                  }
                }
              }
            }
            2 -> {
              if (bundle.audios.isEmpty()) Text("録音された音声はまだありません。")
              bundle.audios.forEach { audio ->
                Surface(
                  onClick = { onDismiss(); onJumpToPage(audio.notebookId, audio.clip.pageIndex) },
                  shape = RoundedCornerShape(10.dp),
                  color = MaterialTheme.colorScheme.surfaceVariant,
                  modifier = Modifier.fillMaxWidth(),
                ) {
                  Column(modifier = Modifier.padding(10.dp)) {
                    Text("🎙 ${audio.clip.title}", fontWeight = FontWeight.SemiBold)
                    Text("${audio.notebookTitle} · P.${audio.clip.pageIndex + 1}", style = MaterialTheme.typography.labelSmall)
                  }
                }
              }
            }
            else -> {
              if (bundle.bookmarks.isEmpty()) Text("ブックマーク・抜粋リンクはまだありません。")
              bundle.bookmarks.forEach { bm ->
                Surface(
                  onClick = { onDismiss(); onJumpToPage(bm.notebookId, bm.bookmark.pageIndex) },
                  shape = RoundedCornerShape(10.dp),
                  color = MaterialTheme.colorScheme.surfaceVariant,
                  modifier = Modifier.fillMaxWidth(),
                ) {
                  Column(modifier = Modifier.padding(10.dp)) {
                    Text("🔖 ${bm.bookmark.label}", fontWeight = FontWeight.SemiBold)
                    Text("${bm.notebookTitle} · P.${bm.bookmark.pageIndex + 1}", style = MaterialTheme.typography.labelSmall)
                  }
                }
              }
            }
          }
        }
      }
      Spacer(Modifier.height(12.dp))
    }
  }
}

/**
 * Ticket G-47: Auto-generated Annual + Monthly + Weekly Digital Diary Creation Dialog.
 */
@Composable
fun CreateDigitalDiaryDialog(
  onCreate: (year: Int, month: Int, monthCount: Int, includeWeekly: Boolean, coverColorHex: Long) -> Unit,
  onDismiss: () -> Unit,
) {
  val nowCal = remember { Calendar.getInstance() }
  var year by remember { mutableIntStateOf(nowCal.get(Calendar.YEAR)) }
  var month by remember { mutableIntStateOf(nowCal.get(Calendar.MONTH) + 1) }
  var monthCount by remember { mutableIntStateOf(12) }
  var includeWeekly by remember { mutableStateOf(true) }
  var coverColor by remember { mutableStateOf(COVER_COLOR_PRESETS.first()) }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("デジタルダイアリー自動生成") },
    text = {
      Column(
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.verticalScroll(rememberScrollState()),
      ) {
        val start = java.time.YearMonth.of(year, month)
        val weekly = if (includeWeekly) (0 until monthCount).sumOf { (start.plusMonths(it.toLong()).lengthOfMonth() + 6) / 7 } else 0
        Text("$start 〜 ${start.plusMonths(monthCount - 1L)}　合計${1 + monthCount + weekly}ページ")
        Text("開始年（2024〜2035）・月・期間を選ぶと年間・月間・週間ページが相互リンク付きで生成されます。", style = MaterialTheme.typography.bodySmall)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          FilterChip(selected = false, enabled = year > 2024, onClick = { year = (year - 1).coerceAtLeast(2024) }, label = { Text("${year - 1}年") })
          FilterChip(selected = true, onClick = {}, label = { Text("${year}年") })
          FilterChip(selected = false, enabled = year < 2035, onClick = { year = (year + 1).coerceAtMost(2035) }, label = { Text("${year + 1}年") })
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
          listOf(1, 4, 9, 10).forEach { m ->
            FilterChip(selected = month == m, onClick = { month = m }, label = { Text("${m}月始まり") })
          }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          listOf(3, 6, 12).forEach { c ->
            FilterChip(selected = monthCount == c, onClick = { monthCount = c }, label = { Text("${c}ヶ月間") })
          }
        }
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
          Text("週間計画ページを含める", modifier = Modifier.weight(1f))
          Switch(checked = includeWeekly, onCheckedChange = { includeWeekly = it })
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          COVER_COLOR_PRESETS.take(6).forEach { hex ->
            Box(
              modifier = Modifier
                .size(28.dp)
                .clip(CircleShape)
                .background(Color(hex))
                .border(if (coverColor == hex) 2.5.dp else 1.dp, if (coverColor == hex) MaterialTheme.colorScheme.primary else Color.Gray, CircleShape)
                .clickable { coverColor = hex },
            )
          }
        }
      }
    },
    confirmButton = {
      Button(onClick = { onCreate(year, month, monthCount, includeWeekly, coverColor) }) { Text("生成して開く") }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text("キャンセル") }
    },
  )
}

/**
 * Tickets C-05 & G-39: SAF / Syncthing folder sync & Multi-cloud WebDAV/Nextcloud/NAS backup dialog.
 */
@Composable
fun CloudAndLocalSyncDialog(
  settings: AppSettings,
  isWebDavBusy: Boolean,
  onLoadSavedPassword: suspend () -> String,
  onPickSafFolder: () -> Unit,
  onRunSafSyncNow: () -> Unit,
  onSaveWebDav: (WebDavConfig, String) -> Unit,
  onTestWebDav: (WebDavConfig, String) -> Unit,
  onRunWebDavBackupNow: (WebDavConfig, String) -> Unit,
  onDismiss: () -> Unit,
) {
  var preset by remember(settings.webDavConfig.preset) { mutableStateOf(settings.webDavConfig.preset) }
  var baseUrl by remember(settings.webDavConfig.baseUrl) { mutableStateOf(settings.webDavConfig.baseUrl) }
  var username by remember(settings.webDavConfig.username) { mutableStateOf(settings.webDavConfig.username) }
  var password by remember { mutableStateOf("") }
  var enabled by remember(settings.webDavConfig.enabled) { mutableStateOf(settings.webDavConfig.enabled) }

  LaunchedEffect(Unit) {
    val saved = onLoadSavedPassword()
    if (saved.isNotEmpty()) password = saved
  }

  fun currentConfig() = WebDavConfig(
    enabled = enabled,
    preset = preset,
    baseUrl = baseUrl.trim(),
    username = username.trim(),
    autoSyncOnSave = settings.webDavConfig.autoSyncOnSave,
    lastSyncAtMs = settings.webDavConfig.lastSyncAtMs,
  )

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("SAF ローカル / WebDAV・NAS マルチ同期") },
    text = {
      Column(
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.verticalScroll(rememberScrollState()),
      ) {
        Text("① 任意ローカルフォルダ (Syncthing / SAF 直接同期)", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
        Text(
          text = settings.safSyncTreeUri.ifBlank { "未選択（フォルダを指定するとZIPとPDF階層ミラーを書き出せます）" },
          style = MaterialTheme.typography.bodySmall,
          maxLines = 2,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          FilledTonalButton(onClick = onPickSafFolder) { Text("フォルダ選択") }
          Button(
            onClick = onRunSafSyncNow,
            enabled = settings.safSyncTreeUri.isNotBlank(),
          ) { Text("今すぐSAF同期") }
        }

        androidx.compose.material3.HorizontalDivider()
        Text("② WebDAV / Nextcloud / OneDrive / NAS バックアップ", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
          WebDavProviderPreset.entries.forEach { p ->
            FilterChip(
              selected = preset == p,
              onClick = {
                preset = p
                if (baseUrl.isBlank() || baseUrl == settings.webDavConfig.preset.defaultEndpoint) {
                  baseUrl = p.defaultEndpoint
                }
              },
              label = { Text(p.displayName, style = MaterialTheme.typography.labelSmall) },
            )
          }
        }
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
          Text("WebDAV 同期を有効化", modifier = Modifier.weight(1f))
          Switch(checked = enabled, onCheckedChange = { enabled = it })
        }
        OutlinedTextField(
          value = baseUrl,
          onValueChange = { baseUrl = it },
          label = { Text("WebDAV エンドポイント URL") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
          value = username,
          onValueChange = { username = it },
          label = { Text("ユーザー名") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
          value = password,
          onValueChange = { password = it },
          label = { Text("アプリパスワード / トークン") },
          visualTransformation = PasswordVisualTransformation(),
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedButton(
            onClick = { onTestWebDav(currentConfig(), password) },
            enabled = !isWebDavBusy && baseUrl.isNotBlank(),
          ) { Text("接続テスト") }
          Button(
            onClick = { onRunWebDavBackupNow(currentConfig(), password) },
            enabled = !isWebDavBusy && baseUrl.isNotBlank(),
          ) { Text(if (isWebDavBusy) "送信中..." else "バックアップ送信") }
        }
      }
    },
    confirmButton = {
      Button(onClick = {
        onSaveWebDav(currentConfig(), password)
        onDismiss()
      }) { Text("保存") }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text("閉じる") }
    },
  )
}
