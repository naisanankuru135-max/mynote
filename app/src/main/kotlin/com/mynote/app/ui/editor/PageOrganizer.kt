package com.mynote.app.ui.editor

import android.graphics.Bitmap
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mynote.app.data.ExcerptBookmark
import com.mynote.app.data.PageMeta
import com.mynote.app.ui.ActionDialog
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

/** Destination is the final zero-based index of the first moved page. */
internal fun movedPages(pages: List<PageMeta>, ids: Set<String>, destination: Int): List<PageMeta> {
  if (ids.isEmpty() || destination !in 0..(pages.size - ids.size)) return pages
  val (block, remaining) = pages.partition { it.id in ids }
  if (block.size != ids.size) return pages
  return buildList(pages.size) {
    addAll(remaining.subList(0, destination))
    addAll(block)
    addAll(remaining.subList(destination, remaining.size))
  }
}

@Composable
internal fun PageOverviewSheet(
  pages: List<PageMeta>,
  deletedPages: List<PageMeta>,
  currentPageIndex: Int,
  onDismiss: () -> Unit,
  onSelectPage: (Int) -> Unit,
  onDuplicatePage: (Int) -> Unit,
  onRotatePage: (Int) -> Unit,
  onMove: (Set<String>, Int) -> Unit,
  onDeletePage: (Int) -> Unit,
  onRestoreDeletedPage: (String) -> Unit,
  bookmarks: List<ExcerptBookmark> = emptyList(),
  readOnly: Boolean = false,
  thumbnail: suspend (PageMeta) -> Bitmap? = { null },
) {
  val grid = rememberLazyGridState(initialFirstVisibleItemIndex = currentPageIndex.coerceAtLeast(0))
  val permits = remember { Semaphore(1) }
  var mode by remember { mutableIntStateOf(if (readOnly && bookmarks.any { it.isOutlineHeading }) 2 else 0) }
  var input by remember { mutableStateOf("") }
  var selecting by remember { mutableStateOf(false) }
  var selected by remember { mutableStateOf(emptySet<String>()) }
  var deleting by remember { mutableStateOf<String?>(null) }
  var dragging by remember { mutableStateOf<String?>(null) }
  var target by remember { mutableStateOf<String?>(null) }
  val scope = rememberCoroutineScope()
  val local = remember(bookmarks, pages.size) {
    bookmarks.filter { it.pageIndex in pages.indices && it.targetNotebookId == null }.sortedBy { it.pageIndex }
  }
  val marks = remember(local) { local.mapTo(mutableSetOf()) { it.pageIndex } }
  val visible = remember(mode, marks, pages.size) { pages.indices.filter { mode != 1 || it in marks } }
  fun open(i: Int) { onSelectPage(i); onDismiss() }
  fun reset() { selecting = false; selected = emptySet(); input = "" }
  ActionDialog(onDismiss) {
    Column(Modifier.fillMaxSize().padding(horizontal = 12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Text(if (selecting) "選択中　${selected.size}枚" else "ページ一覧", Modifier.weight(1f),
          style = MaterialTheme.typography.titleMedium)
        if (!readOnly && mode == 0 && pages.size > 1) TextButton(onClick = { if (selecting) reset() else { input = ""; selecting = true } }) {
          Text(if (selecting) "解除" else "複数選択")
        }
        IconButton(onClick = onDismiss) { Icon(Icons.Default.Close, "閉じる") }
      }
      if (!selecting) Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        listOf("すべて", "しおり", "目次", "ゴミ箱").take(if (readOnly) 3 else 4).forEachIndexed { index, label ->
          FilterChip(selected = mode == index, onClick = {
            mode = index
            input = ""
            if (index < 2) scope.launch { grid.scrollToItem(if (index == 0) currentPageIndex else 0) }
          }, label = { Text(label) })
        }
      }
      if (mode < 2) {
        val maxPage = pages.size - (selected.size - 1).coerceAtLeast(0)
        val dest = input.toIntOrNull()?.takeIf { it in 1..maxPage }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          OutlinedTextField(value = input, onValueChange = { input = it.trim() }, singleLine = true,
            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number),
            label = { Text(if (selecting) "移動先（1〜$maxPage）" else "ページ（1〜$maxPage）") },
            isError = input.isNotBlank() && dest == null, modifier = Modifier.weight(1f))
          Button(enabled = dest != null && (!selecting || selected.isNotEmpty()), onClick = {
            if (dest != null) {
              if (!selecting) open(dest - 1) else {
                onMove(selected, dest - 1)
                reset()
                scope.launch { grid.scrollToItem(dest - 1) }
              }
            }
          }) { Text(if (selecting) "まとめて移動" else "開く") }
        }
        Text(when {
          visible.isEmpty() -> "しおりはありません。挿入メニューから追加できます。"
          selecting -> "ページを選び、移動後の先頭番号を入力します。"
          readOnly -> "読みたいページをタップしてください。"
          mode == 1 -> "しおりのあるページを表示しています。"
          dragging != null -> "移動したいページの上で離してください。"
          else -> "タップで開く　長押ししてドラッグで移動"
        }, style = MaterialTheme.typography.bodySmall)
        LazyVerticalGrid(columns = GridCells.Adaptive(126.dp), state = grid, modifier = Modifier.weight(1f),
          verticalArrangement = Arrangement.spacedBy(8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          items(visible, key = { pages[it].id }) { index ->
            val page = pages[index]
            val chosen = page.id in selected
            val active = index == currentPageIndex
            var menu by remember { mutableStateOf(false) }
            val image by produceState<Bitmap?>(null, page) {
              kotlinx.coroutines.delay(90)
              value = try { permits.withPermit { thumbnail(page) } }
              catch (cancel: kotlinx.coroutines.CancellationException) { throw cancel }
              catch (_: Exception) { null }
            }
            val highlighted = if (dragging != null) target == page.id else if (selecting) chosen else active
            Surface(onClick = {
              if (!selecting) open(index)
              else selected = if (chosen) selected - page.id else selected + page.id
            }, shape = RoundedCornerShape(14.dp),
              color = if (highlighted) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
              border = if (highlighted) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null,
              modifier = Modifier.animateItem().testTag("page_${page.id}").pointerInput(page.id, mode, selecting, pages) {
                if (readOnly || selecting || mode != 0) return@pointerInput
                var point = Offset.Zero
                detectDragGesturesAfterLongPress(
                  onDragStart = { start ->
                    val cell = grid.layoutInfo.visibleItemsInfo.find { it.key == page.id }
                    if (cell != null) {
                      point = start + Offset(cell.offset.x.toFloat(), cell.offset.y.toFloat())
                      dragging = page.id
                    }
                  },
                  onDrag = { change, delta ->
                    change.consume()
                    point += delta
                    target = grid.layoutInfo.visibleItemsInfo.find {
                      point.x >= it.offset.x && point.x < it.offset.x + it.size.width &&
                        point.y >= it.offset.y && point.y < it.offset.y + it.size.height
                    }?.key as? String
                  },
                  onDragCancel = { dragging = null; target = null },
                  onDragEnd = {
                    val destIndex = pages.indexOfFirst { it.id == target }
                    dragging = null; target = null
                    if (destIndex >= 0 && destIndex != index) onMove(setOf(page.id), destIndex)
                  },
                )
              }) {
              Column {
                Box(Modifier.fillMaxWidth().height(100.dp).padding(6.dp), contentAlignment = Alignment.Center) {
                  image?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize()) }
                    ?: Text(if (page.pdfPageIndex != null) "PDF" else page.templateOverride?.displayName ?: "ノート")
                }
                Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(start = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                  Text((if (chosen) "✓ " else if (active) "現在 " else "") + "${index + 1}" +
                    (if (page.isCoverPage) " 表紙" else if (page.rotationDegrees != 0) "  ${page.rotationDegrees}°" else ""),
                    Modifier.weight(1f), style = MaterialTheme.typography.labelLarge)
                  if (!readOnly && !selecting) Box {
                    IconButton(onClick = { menu = true }) { Icon(Icons.Default.MoreVert, "${index + 1}ページの操作") }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                      @Composable fun item(label: String, action: () -> Unit) {
                        DropdownMenuItem(text = { Text(label) }, onClick = { menu = false; action() })
                      }
                      if (index > 0) item("前へ移動") { onMove(setOf(page.id), index - 1) }
                      if (index < pages.lastIndex) item("後ろへ移動") { onMove(setOf(page.id), index + 1) }
                      item("複製") { onDuplicatePage(index) }
                      if (active) item("90度回転") { onRotatePage(index) }
                      if (pages.size > 1) item("ゴミ箱に移動") { deleting = page.id }
                    }
                  }
                }
              }
            }
          }
        }
      } else if (mode == 2) {
        OutlinedTextField(input, { input = it }, singleLine = true, label = { Text("目次・しおりを検索") }, modifier = Modifier.fillMaxWidth())
        val entries = remember(local, input) { local.filter { it.label.contains(input.trim(), true) } }
        if (entries.isEmpty()) Text(if (input.isBlank()) "目次はありません。しおりを追加するとここに表示されます。" else "一致する項目はありません。")
        androidx.compose.foundation.lazy.LazyColumn(Modifier.weight(1f)) {
          items(entries.size) { i ->
            val bm = entries[i]
            TextButton(onClick = { open(bm.pageIndex) }, modifier = Modifier.fillMaxWidth()) {
              Text(bm.label, Modifier.weight(1f).padding(start = (bm.outlineLevel - 1).coerceIn(0, 4).times(8).dp),
                maxLines = 2, overflow = TextOverflow.Ellipsis)
              Text("  ${bm.pageIndex + 1} ページ")
            }
          }
        }
      } else {
        if (deletedPages.isEmpty()) Text("削除したページはありません。")
        androidx.compose.foundation.lazy.LazyColumn(Modifier.weight(1f)) {
          items(deletedPages.size) { i ->
            OutlinedButton(onClick = { onRestoreDeletedPage(deletedPages[i].id) }, modifier = Modifier.fillMaxWidth()) {
              Text("削除ページ ${i + 1} を復元")
            }
          }
        }
      }
    }
    deleting?.let { id ->
      AlertDialog(onDismissRequest = { deleting = null }, title = { Text("ページをゴミ箱に移しますか？") },
        text = { Text("ページ一覧のゴミ箱から復元できます。") },
        confirmButton = { TextButton(onClick = {
          val index = pages.indexOfFirst { it.id == id }
          if (index >= 0 && pages.size > 1) onDeletePage(index)
          deleting = null
        }) { Text("移動する") } }, dismissButton = { TextButton(onClick = { deleting = null }) { Text("キャンセル") } })
    }
  }
}
