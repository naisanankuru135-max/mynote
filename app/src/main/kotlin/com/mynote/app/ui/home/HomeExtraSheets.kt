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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.filled.CheckBoxOutlineBlank
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.Draw
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import com.mynote.app.data.NotebookDocument
import com.mynote.app.data.NotebookMeta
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
 * Multi-PDF / Multi-Notebook Page Extractor & Merger into one Exam Study Notebook (Spec Item 35).
 */
@Composable
fun StudyBundleBuilderDialog(
  notebooks: List<NotebookMeta>,
  loadDocument: suspend (String) -> NotebookDocument?,
  onDismiss: () -> Unit,
  onCreateBundle: (title: String, selections: List<Pair<String, List<Int>>>) -> Unit,
) {
  var title by remember { mutableStateOf("試験対策まとめノート") }
  val loadedDocs = remember { mutableStateMapOf<String, NotebookDocument>() }
  val selectedPages = remember { mutableStateMapOf<String, Set<Int>>() }

  LaunchedEffect(notebooks) {
    notebooks.filter { !it.isLocked }.take(20).forEach { meta ->
      if (!loadedDocs.containsKey(meta.id)) {
        loadDocument(meta.id)?.let { doc -> loadedDocs[meta.id] = doc }
      }
    }
  }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("複数PDF/ノートページ統合") },
    text = {
      Column(
        modifier = Modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        OutlinedTextField(
          value = title,
          onValueChange = { title = it },
          label = { Text("まとめノート名") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
        Text("取り込むページを選択", style = MaterialTheme.typography.labelLarge)
        notebooks.filter { !it.isLocked }.forEach { meta ->
          val doc = loadedDocs[meta.id]
          val selSet = selectedPages[meta.id].orEmpty()
          Surface(
            shape = RoundedCornerShape(10.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
              Row(
                modifier = Modifier
                  .fillMaxWidth()
                  .clickable {
                    val pageCount = doc?.pages?.size ?: meta.pageIds.size.coerceAtLeast(1)
                    selectedPages[meta.id] = if (selSet.size == pageCount) {
                      emptySet()
                    } else {
                      (0 until pageCount).toSet()
                    }
                  },
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Icon(
                  imageVector = if (selSet.isNotEmpty()) Icons.Default.CheckBox else Icons.Default.CheckBoxOutlineBlank,
                  contentDescription = null,
                  tint = MaterialTheme.colorScheme.primary,
                )
                Spacer(Modifier.width(6.dp))
                Text("${meta.title} (${doc?.pages?.size ?: meta.pageIds.size}P)", fontWeight = FontWeight.SemiBold)
              }
              if (doc != null && doc.pages.size > 1) {
                Row(
                  horizontalArrangement = Arrangement.spacedBy(4.dp),
                  modifier = Modifier.padding(start = 24.dp),
                ) {
                  doc.pages.take(8).forEachIndexed { idx, _ ->
                    val checked = idx in selSet
                    Row(
                      verticalAlignment = Alignment.CenterVertically,
                      modifier = Modifier.clickable {
                        selectedPages[meta.id] = if (checked) selSet - idx else selSet + idx
                      },
                    ) {
                      Checkbox(
                        checked = checked,
                        onCheckedChange = { on ->
                          selectedPages[meta.id] = if (on) selSet + idx else selSet - idx
                        },
                        modifier = Modifier.size(22.dp),
                      )
                      Text("P${idx + 1}", style = MaterialTheme.typography.labelSmall)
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
      val pairs = selectedPages.entries
        .filter { it.value.isNotEmpty() }
        .map { it.key to it.value.sorted() }
      Button(
        enabled = pairs.isNotEmpty(),
        onClick = { onCreateBundle(title, pairs) },
      ) {
        Text("統合ノート作成")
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
