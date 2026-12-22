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
  onRestoreBatch: (Set<String>) -> Unit = { it.forEach(onRestoreDeletedPage) },
  bookmarks: List<ExcerptBookmark> = emptyList(),
  readOnly: Boolean = false,
  onDuplicateMany: ((Set<String>) -> Unit)? = null,
  onDeleteMany: ((Set<String>) -> Unit)? = null,
  onExportMany: ((Set<String>) -> Unit)? = null,
  onBookmark: (() -> Unit)? = null,
  thumbnail: suspend (PageMeta) -> Bitmap? = { null },
) {
  val marksGrid = rememberLazyGridState()
  val pagesGrid = rememberLazyGridState(initialFirstVisibleItemIndex = currentPageIndex.coerceAtLeast(0))
  val permits = remember { Semaphore(1) }
  var mode by remember { mutableIntStateOf(if (readOnly && bookmarks.any { it.isOutlineHeading }) 2 else 0) }
  val grid = if (mode == 1) marksGrid else pagesGrid
  val inputs = remember { androidx.compose.runtime.mutableStateMapOf<Int,String>() }
  var input by remember(mode) { mutableStateOf(inputs[mode].orEmpty()) }
  androidx.compose.runtime.SideEffect { inputs[mode] = input }
  var selecting by remember { mutableStateOf(false) }
  var selected by remember { mutableStateOf(emptySet<String>()) }
  var deleting by remember { mutableStateOf<Set<String>?>(null) }
  var locating by remember(selected, selecting) { mutableStateOf(false) }
  var undoIds by remember { mutableStateOf(emptySet<String>()) }
  var dragging by remember { mutableStateOf<String?>(null) }
  var target by remember { mutableStateOf<String?>(null) }
  val scope = rememberCoroutineScope()
  val local = remember(bookmarks, pages.size) {
    bookmarks.filter { it.pageIndex in pages.indices && it.targetNotebookId == null }.sortedBy { it.pageIndex }
  }
  val marks = remember(local) { local.mapTo(mutableSetOf()) { it.pageIndex } }
  var filter by androidx.compose.runtime.saveable.rememberSaveable{mutableStateOf("")}
  val visible = remember(mode,marks,pages,local,filter) {
    val hits=local.filter{it.label.contains(filter,true)}.mapTo(hashSetOf()){it.pageIndex}
    pages.indices.filter { i ->
      val p=pages[i]
      (mode!=1 || i in marks) && (filter.isBlank()||i in hits||filter.toIntOrNull()==i+1||
        p.recognizedHandwritingText.contains(filter,true)||p.memoFor!=null&&"メモ".contains(filter)||
        p.pdfPageIndex!=null&&"PDF".contains(filter,true)||p.customSectionTitles.any{it.contains(filter,true)})
    }
  }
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
        listOf(0 to "すべて", 2 to "目次", 3 to "ゴミ箱").take(if (readOnly) 2 else 3).forEach { (index,label) ->
          FilterChip(selected = mode == index || index == 2 && mode == 1, onClick = {
            mode = index
          }, label = { Text(label) })
        }
        if (mode == 0) TextButton({ scope.launch { grid.scrollToItem(currentPageIndex.coerceAtLeast(0)) } }) { Text("現在地") }
      }
      if (mode == 1 || mode == 2) Row(verticalAlignment = Alignment.CenterVertically,modifier = Modifier.horizontalScroll(rememberScrollState())) {
        FilterChip(mode == 1, { mode = 1 }, { Text("しおり画像") })
        FilterChip(mode == 2, { mode = 2 }, { Text("しおり一覧") })
        if (!readOnly && onBookmark != null) TextButton(onClick = onBookmark) { Text("現在のページに追加") }
      }
      val remaining = undoIds.filterTo(mutableSetOf()) { id -> deletedPages.any { it.id == id } }
      if (remaining.isNotEmpty()) {
        TextButton(onClick = { onRestoreBatch(remaining); undoIds = emptySet() }) { Text("削除を元に戻す（残り${remaining.size}枚）") }
      }
      if (mode < 2) {
        if(!selecting)OutlinedTextField(filter,{filter=it},singleLine=true,label={Text("ページ・目次・しおり・メモを検索")},modifier=Modifier.fillMaxWidth())
        val maxPage = pages.size - (selected.size - 1).coerceAtLeast(0)
        val dest = input.toIntOrNull()?.takeIf { it in 1..maxPage }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          OutlinedTextField(value = input, onValueChange = { input = it.trim() }, singleLine = true,
            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number),
            label = { Text(if (selecting) "移動先（1〜$maxPage）" else "ページ（1〜$maxPage）") },
            isError = input.isNotBlank() && dest == null, modifier = Modifier.weight(1f))
          if (selecting && selected.isNotEmpty()) TextButton({ locating = !locating }) { Text(if (locating) "中止" else "画像で指定") }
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
          visible.isEmpty() -> if(filter.isNotEmpty())"該当するページはありません" else "しおりはありません。"
          locating -> "挿入先のページをタップしてください。選択したページをその前に移動します。"
          selecting && dest != null && selected.isNotEmpty() -> "移動後は${dest}〜${dest + selected.size - 1}ページ"
          selecting -> "移動後の先頭番号を指定。削除のみ20枚まで、1ページ以上残します。"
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
            var retry by remember { mutableIntStateOf(0) }
            var failed by remember(page) { mutableStateOf(false) }
            val image by produceState<Bitmap?>(null, page, retry) {
              failed = false
              kotlinx.coroutines.delay(90)
              value = try { permits.withPermit { thumbnail(page) } }
              catch (cancel: kotlinx.coroutines.CancellationException) { throw cancel }
              catch (_: Exception) { null }
              failed = value == null
            }
            val highlighted = if (dragging != null) target == page.id else if (selecting) chosen else active
            Surface(onClick = {
              if (locating && !chosen) {
                input = (pages.take(index).count { it.id !in selected } + 1).toString()
                locating = false
              } else if (!selecting) open(index)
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
                      if (failed) item("プレビューを再読み込み") { retry++ }
                      if (index > 0) item("前へ移動") { onMove(setOf(page.id), index - 1) }
                      if (index < pages.lastIndex) item("後ろへ移動") { onMove(setOf(page.id), index + 1) }
                      item("複製") { onDuplicatePage(index) }
                      item("90度回転") { onRotatePage(index) }
                      if (pages.size > 1) item("ゴミ箱に移動") { deleting = setOf(page.id) }
                    }
                  }
                }
              }
            }
          }
        }
        if (selecting && selected.isNotEmpty()) {
          Row(Modifier.horizontalScroll(rememberScrollState())) {
            if (onDuplicateMany != null) TextButton({ onDuplicateMany(selected); reset() }) { Text("複製") }
            if (onExportMany != null) TextButton({ onExportMany(selected); onDismiss() }) { Text("選択をPDFに") }
            if (onDeleteMany != null) TextButton({ deleting = selected },
              enabled = selected.size < pages.size && selected.size <= 20) { Text("ゴミ箱に移動") }
          }
          if (selected.size > 20 || selected.size == pages.size) Text("削除は一度に20枚まで。1ページ以上残してください。")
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
        Text("直近20枚を保持　${deletedPages.size} / 20")
        if (deletedPages.isEmpty()) Text("削除したページはありません。")
        androidx.compose.foundation.lazy.LazyColumn(Modifier.weight(1f)) {
          items(deletedPages.size, key = { deletedPages[it].id }) { i ->
            val entry = deletedPages[deletedPages.lastIndex - i]
            val image by produceState<Bitmap?>(null, entry) {
              kotlinx.coroutines.delay(120)
              try { value = permits.withPermit { thumbnail(entry) } }
              catch (cancel: kotlinx.coroutines.CancellationException) { throw cancel }
              catch (_: Exception) { value = null }
            }
            Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
              Box(Modifier.size(62.dp)) { image?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize()) } }
              Column(Modifier.weight(1f).padding(horizontal = 6.dp)) {
                Text(entry.removedFrom?.let { "元の${it + 1}ページ" } ?: "末尾に復元")
                entry.removedAt?.let { Text(java.text.DateFormat.getDateTimeInstance(3,3).format(java.util.Date(it)), style = MaterialTheme.typography.labelSmall) }
              }
              TextButton({ onRestoreDeletedPage(entry.id) }) { Text("復元") }
            }
          }
        }
      }
    }
    deleting?.let { ids ->
      AlertDialog(onDismissRequest = { deleting = null }, title = { Text("ページをゴミ箱に移しますか？") },
        text = {
          val displaced = deletedPages.take((deletedPages.size + ids.size - 20).coerceAtLeast(0))
          Text("${ids.size}枚を移動します。ゴミ箱には直近20枚を保持します。" +
            if (displaced.isEmpty()) "残り${20 - deletedPages.size - ids.size}枚です。"
            else "古い${displaced.size}枚（" + displaced.joinToString { it.removedFrom?.let { n -> "元${n + 1}ページ" } ?: "以前の削除分" } +
              "）は復元できなくなります。必要なら先にキャンセルして復元してください。")
        },
        confirmButton = { TextButton(onClick = {
          if (ids.size == 1) {
            val index = pages.indexOfFirst { it.id in ids }
            if (index >= 0 && pages.size > 1) { undoIds = ids.toSet(); onDeletePage(index) }
          } else { undoIds = ids.toSet(); onDeleteMany?.invoke(ids) }
          reset()
          deleting = null
        }) { Text("移動する") } }, dismissButton = { TextButton(onClick = { deleting = null }) { Text("キャンセル") } })
    }
  }
}
