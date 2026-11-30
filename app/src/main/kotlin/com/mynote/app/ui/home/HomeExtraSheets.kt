package com.mynote.app.ui.home

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.mynote.app.data.DailyStudyMetric
import com.mynote.app.data.DueTapeItem
import com.mynote.app.data.NotebookDocument
import com.mynote.app.data.NotebookMeta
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
) {
  ModalBottomSheet(onDismissRequest = onDismiss) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 20.dp, vertical = 10.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Text("クイック作成", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
      FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        QuickTileItem(Icons.Default.Draw, "自由に描く") { onDismiss(); onQuickCanvas() }
        QuickTileItem(Icons.Default.TextFields, "ドキュメント形式") { onDismiss(); onQuickDocument() }
        QuickTileItem(Icons.Default.TextFields, "詳細作成") { onDismiss(); onQuickText() }
        QuickTileItem(Icons.Default.Mic, "音声録音ノート") { onDismiss(); onQuickAudio() }
        QuickTileItem(Icons.Default.PictureAsPdf, "PDF読込") { onDismiss(); onImportPdf() }
        QuickTileItem(Icons.Default.DocumentScanner, "書類スキャン") { onDismiss(); onDocumentScan() }
        QuickTileItem(Icons.Default.CameraAlt, "カメラ撮影") { onDismiss(); onTakePhoto() }
        QuickTileItem(Icons.Default.CreateNewFolder, "フォルダ作成") { onDismiss(); onCreateFolder() }
      }
      Spacer(Modifier.height(14.dp))
    }
  }
}

@Composable
private fun QuickTileItem(
  icon: ImageVector,
  label: String,
  onClick: () -> Unit,
) {
  FilledTonalButton(
    onClick = onClick,
    shape = RoundedCornerShape(14.dp),
  ) {
    Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp))
    Spacer(Modifier.width(6.dp))
    Text(label)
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

  ModalBottomSheet(onDismissRequest = onDismiss) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 20.dp, vertical = 10.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      Text("学習統計＆継続ヒートマップ", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)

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

      Text("直近12週間の学習ヒートマップ", style = MaterialTheme.typography.labelLarge)
      Surface(
        shape = RoundedCornerShape(14.dp),
        color = surfaceVar.copy(alpha = 0.45f),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Canvas(
          modifier = Modifier
            .fillMaxWidth()
            .height(126.dp)
            .padding(12.dp),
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
            val left = col * (cellSize + gap)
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

      Spacer(Modifier.height(12.dp))
    }
  }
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
    .trim()
  val result = linkedSetOf<Int>()
  normalized.split(",", " ", "\t", "\n")
    .map { it.trim() }
    .filter { it.isNotEmpty() }
    .forEach { token ->
      if ('-' in token) {
        val parts = token.split('-', limit = 2)
        val a = parts.getOrNull(0)?.trim()?.toIntOrNull()
        val b = parts.getOrNull(1)?.trim()?.toIntOrNull()
        if (a != null && b != null) {
          val start = minOf(a, b).coerceIn(1, maxPages)
          val end = maxOf(a, b).coerceIn(1, maxPages)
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
  val selectedPages = remember { mutableStateMapOf<String, Set<Int>>() }
  val selectionOrder = remember { mutableStateListOf<String>() }
  val rangeInputs = remember { mutableStateMapOf<String, String>() }

  fun updateSelection(notebookId: String, nextSet: Set<Int>) {
    selectedPages[notebookId] = nextSet
    if (nextSet.isNotEmpty()) {
      if (notebookId !in selectionOrder) selectionOrder.add(notebookId)
    } else {
      selectionOrder.remove(notebookId)
    }
  }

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
                        updateSelection(
                          meta.id,
                          if (selSet.size == loadedCount) emptySet() else (0 until loadedCount).toSet(),
                        )
                      }
                    } else {
                      updateSelection(meta.id, toggleTarget)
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
                        onClick = { updateSelection(meta.id, (0 until doc.pages.size).toSet()) },
                        label = { Text("全選択", style = MaterialTheme.typography.labelSmall) },
                      )
                      FilterChip(
                        selected = false,
                        onClick = { updateSelection(meta.id, emptySet()) },
                        label = { Text("全解除", style = MaterialTheme.typography.labelSmall) },
                      )
                      FilterChip(
                        selected = false,
                        onClick = {
                          rangeInputs[meta.id] = ""
                          updateSelection(meta.id, emptySet())
                        },
                        label = { Text("クリア", style = MaterialTheme.typography.labelSmall) },
                      )
                    }
                    Row(
                      verticalAlignment = Alignment.CenterVertically,
                      horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                      OutlinedTextField(
                        value = rangeInputs[meta.id].orEmpty(),
                        onValueChange = { expr ->
                          rangeInputs[meta.id] = expr
                          val parsed = parsePageRangeExpression(expr, doc.pages.size)
                          if (parsed.isNotEmpty()) {
                            updateSelection(meta.id, parsed)
                          }
                        },
                        placeholder = { Text("例: 1-5, 12, 18-20", style = MaterialTheme.typography.labelSmall) },
                        label = { Text("ページ範囲指定", style = MaterialTheme.typography.labelSmall) },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                      )
                      TextButton(
                        onClick = {
                          val parsed = parsePageRangeExpression(rangeInputs[meta.id].orEmpty(), doc.pages.size)
                          updateSelection(meta.id, parsed)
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
                            updateSelection(meta.id, if (checked) selSet - idx else selSet + idx)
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
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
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
              onDismiss()
              onJumpToPage(current.notebookId, current.pageIndex)
            }) {
              Text("ノートで開く")
            }
          }
        }
      }
    },
    confirmButton = {
      if (current != null) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          FilledTonalButton(onClick = { onGrade(current, false) }) {
            Text("もう一度 (×)")
          }
          Button(onClick = { onGrade(current, true) }) {
            Text("覚えた (○)")
          }
        }
      } else {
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
