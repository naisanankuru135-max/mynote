package com.mynote.app.ui.home

import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import com.mynote.app.data.NotebookFolder
import com.mynote.app.ui.editor.reordered
import kotlin.math.roundToInt

internal val shelfSections = listOf("続きから", "ピン留め", "最近使ったノート", "お知らせ")
internal fun shelfOrder(raw: String) = (raw.split("|").filter { it in shelfSections } + shelfSections).distinct()

@Composable
internal fun ShelfLayoutDialog(initial: List<String>, hidden: Set<String>, folders: List<NotebookFolder>,
  save: (List<String>, Set<String>, List<String>) -> Unit, dismiss: () -> Unit) {
  var order by remember { mutableStateOf(initial) }
  var off by remember { mutableStateOf(hidden) }
  var folderOrder by remember(folders) { mutableStateOf(folders) }
  AlertDialog(onDismissRequest = dismiss, title = { Text("ホームの表示") },
    text = {
      Column(Modifier.verticalScroll(rememberScrollState())) {
        Text("右のつまみを上下にドラッグして並べ替えます。", style = MaterialTheme.typography.bodySmall)
        order.forEachIndexed { i, label ->
          SortHandle(i, order.size, if (label == "ピン留め") "お気に入り" else label, { j -> order = reordered(order, i, j) }) {
            Checkbox(label !in off, { yes -> off = if (yes) off - label else off + label })
          }
        }
        if (folderOrder.size > 1) {
          HorizontalDivider()
          Text("フォルダの順序", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(vertical = 10.dp))
          folderOrder.forEachIndexed { i, folder ->
            SortHandle(i, folderOrder.size, folder.name, { j -> folderOrder = reordered(folderOrder, i, j) }) {
              Icon(Icons.Default.Folder, null)
            }
          }
        }
        TextButton(onClick = { order = shelfSections; off = emptySet() }) { Text("表示項目を初期設定に戻す") }
      }
    }, confirmButton = { TextButton(onClick = { save(order, off, folderOrder.map { it.id }); dismiss() }) { Text("完了") } },
    dismissButton = { TextButton(onClick = dismiss) { Text("キャンセル") } })
}

@Composable
internal fun SortHandle(index: Int, count: Int, label: String, move: (Int) -> Unit, leading: @Composable () -> Unit) {
  var dy by remember { mutableFloatStateOf(0f) }
  val latest by rememberUpdatedState(move)
  val step = with(LocalDensity.current) { 56.dp.toPx() }
  Row(Modifier.fillMaxWidth().height(56.dp).graphicsLayer { translationY = dy }
    .background(if (dy != 0f) MaterialTheme.colorScheme.primaryContainer else androidx.compose.ui.graphics.Color.Transparent),
    verticalAlignment = Alignment.CenterVertically) {
    leading()
    Text(label, Modifier.weight(1f).padding(horizontal = 8.dp), maxLines = 1)
    Icon(Icons.Default.DragHandle, "$label の順序", Modifier.size(48.dp)
      .semantics { customActions = buildList {
        if (index > 0) add(CustomAccessibilityAction("上へ") { latest(index-1); true })
        if (index + 1 < count) add(CustomAccessibilityAction("下へ") { latest(index+1); true })
      } }
      .pointerInput(index,count) {
        detectDragGestures(onDragEnd = {
          latest((index + (dy / step).roundToInt()).coerceIn(0,count-1)); dy = 0f
        }, onDragCancel = { dy = 0f }) { change, delta -> change.consume(); dy += delta.y }
      }.padding(12.dp))
  }
}
