package com.mynote.app.ui.editor

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.*
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mynote.app.data.PageLayoutMode
import com.mynote.app.data.NotebookMode
import com.mynote.app.data.PaperStylePreset

internal val pageDisplayOrder = listOf(
  PageLayoutMode.VERTICAL_CONTINUOUS, PageLayoutMode.HORIZONTAL_CONTINUOUS, PageLayoutMode.SINGLE,
  PageLayoutMode.TWO_PAGE_SPREAD, PageLayoutMode.FOUR_PAGE_GRID,
)

internal fun PageLayoutMode.hint() = when (this) {
  PageLayoutMode.HORIZONTAL_CONTINUOUS -> "左右に動かして、隣のページまで続けて読む"
  PageLayoutMode.VERTICAL_CONTINUOUS -> "上下に動かして、続けて読む"
  PageLayoutMode.SINGLE -> "矢印で前後へ。閲覧中はページ全体が見えるときに左右スワイプでも移動"
  PageLayoutMode.TWO_PAGE_SPREAD -> "A4縦2枚をA3横のように並べ、2ページずつ送ります"
  PageLayoutMode.FOUR_PAGE_GRID -> "4ページをまとめて見渡す"
}

@Composable
internal fun LayoutChooser(current: PageLayoutMode, choose: (PageLayoutMode) -> Unit, dismiss: () -> Unit) {
  AlertDialog(onDismissRequest = dismiss, title = { Text("ページ表示") },
    text = {
      Column(Modifier.verticalScroll(rememberScrollState()).selectableGroup()) {
        pageDisplayOrder.forEach { mode ->
          Row(Modifier.fillMaxWidth().selectable(mode == current, role = androidx.compose.ui.semantics.Role.RadioButton) {
            choose(mode)
            dismiss()
          }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            RadioButton(selected = mode == current, onClick = null)
            Column(Modifier.padding(start = 12.dp)) {
              Text(mode.displayName, style = MaterialTheme.typography.titleSmall)
              Text(mode.hint(), style = MaterialTheme.typography.bodySmall)
            }
          }
        }
      }
    }, confirmButton = { TextButton(onClick = dismiss) { Text("閉じる") } })
}

@Composable
internal fun EditorTopBar(
  title: String,
  mode: NotebookMode,
  hasPdf: Boolean,
  pageIndex: Int,
  pageCount: Int,
  canUndo: Boolean,
  canRedo: Boolean,
  isRecording: Boolean,
  showPageNumberHud: Boolean,
  onBack: () -> Unit,
  onUndo: () -> Unit,
  onRedo: () -> Unit,
  onPrevPage: () -> Unit,
  onNextPage: () -> Unit,
  onOpenPageOverview: () -> Unit,
  onAddPage: () -> Unit,
  onInsertPageBefore: () -> Unit,
  onInsertPageGrid: () -> Unit,
  onToggleFoldCompare: () -> Unit,
  onOpenInsert: () -> Unit,
  onOpenExport: () -> Unit,
  onEnterReadingMode: () -> Unit,
  onSearch: () -> Unit,
  onFocus: () -> Unit,
  onStopRecord: () -> Unit,
  paperStylePresets: List<PaperStylePreset>,
  onInsertPaperPreset: (PaperStylePreset) -> Unit,
  onOpenMoreMenu: () -> Unit,
  onOpenTabs: (() -> Unit)? = null,
  simple: Boolean = false,
  coverOnly: Boolean = false,
  saving: Boolean = false,
  layout: PageLayoutMode = PageLayoutMode.VERTICAL_CONTINUOUS,
  onLayout: ((PageLayoutMode) -> Unit)? = null,
  elapsedMs: Long = 0,
  undoHint: String = "",
  redoHint: String = "",
  onJump: ((Int) -> Unit)? = null,
) {
  var allPaper by remember { mutableStateOf(false) }
  var pages by remember { mutableStateOf(false) }
  var jumpOpen by remember { mutableStateOf(false) }
  if (jumpOpen && onJump != null) PageJumpDialog(pageCount, onJump) { jumpOpen = false }
  var choosingLayout by remember { mutableStateOf(false) }
  if (choosingLayout && onLayout != null) LayoutChooser(layout, onLayout) { choosingLayout = false }
  Surface(shape = RoundedCornerShape(20.dp), tonalElevation = 3.dp, shadowElevation = 2.dp) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
      val display = if (coverOnly) PageLayoutMode.SINGLE else layout
      if (saving) LinearProgressIndicator(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(2.dp)
        .semantics { contentDescription = "保存中" })
      val paged = mode == NotebookMode.PAGED
      val drawing = mode != NotebookMode.DOCUMENT
      val headerWidth = maxWidth
      val room = headerWidth - (if (isRecording) 48.dp else 0.dp)
      Column {
      Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        HintButton("戻る", onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "戻る") }
        Box(Modifier.weight(1f)) {
          if (paged && onOpenTabs != null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
              TextButton(onClick = onOpenTabs, modifier = Modifier.weight(1f), contentPadding = PaddingValues(2.dp)) {
                Icon(Icons.Default.Tab, "ノート切替", Modifier.size(18.dp))
                Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis)
              }
              TextButton(onClick = { if (onJump == null) pages = true else jumpOpen = true }, contentPadding = PaddingValues(horizontal = 3.dp)) {
                Text(if (showPageNumberHud) display.pageLabel(pageIndex, pageCount) else "ページ ▾",
                  maxLines = 1, style = MaterialTheme.typography.labelMedium)
              }
              if (simple && room >= 398.dp) HintButton("ページ一覧を開く",onOpenPageOverview) { Icon(Icons.Default.GridView, "ページ一覧を開く") }
              if (onJump != null) HintButton("ページ操作", { pages = true }) { Icon(Icons.Default.ArrowDropDown, "ページ操作") }
            }
          } else Surface(onClick = { if (paged) pages = true else if (onOpenTabs != null) onOpenTabs() else onOpenMoreMenu() },
            shape = RoundedCornerShape(12.dp), color = androidx.compose.ui.graphics.Color.Transparent) {
            Column(Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(horizontal = 4.dp),
              verticalArrangement = Arrangement.Center) {
              Text(if (onOpenTabs != null) "$title ▾" else title, maxLines = 1, overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
              if (paged) Text(if (showPageNumberHud) display.pageLabel(pageIndex, pageCount) else "ページ ▾",
                maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelMedium,
                modifier = if (onJump == null) Modifier else Modifier.clickable { jumpOpen = true },
                color = MaterialTheme.colorScheme.primary)
            }
          }
          DropdownMenu(expanded = pages, onDismissRequest = { pages = false }) {
            @Composable
            fun item(label: String, enabled: Boolean = true, run: () -> Unit) {
              DropdownMenuItem(text = { Text(label) }, enabled = enabled, onClick = { pages = false; run() })
            }
            if (onLayout != null) item("ページ表示　${layout.displayName}") { choosingLayout = true }
            if (!simple && onOpenTabs != null) item("ノートの切り替え・比較", run = onOpenTabs)
            item("ページ一覧・並び替え", run = onOpenPageOverview)
            item("次にページを追加", run = onAddPage)
            item("前のページ", pageIndex > 0, onPrevPage)
            item("次のページ", pageIndex + display.pageStep < pageCount, onNextPage)
            item("このページの前に挿入", run = onInsertPageBefore)
            item("方眼ページを挿入", run = onInsertPageGrid)
            item("2ページを並べて比較", run = onToggleFoldCompare)
            paperStylePresets.take(if (allPaper) paperStylePresets.size else 2).forEach { preset ->
              item("マイ用紙で追加　${preset.name}") { onInsertPaperPreset(preset) }
            }
            if (paperStylePresets.size > 2) DropdownMenuItem(
              text = { Text(if (allPaper) "用紙を折りたたむ" else "すべての用紙（${paperStylePresets.size}）") },
              onClick = { allPaper = !allPaper })
            HorizontalDivider()
            if (simple || room < 700.dp || !drawing) item("挿入", run = onOpenInsert)
            if (!((!simple && room >= 332.dp) || (!drawing && room >= 220.dp))) item("ノート内検索", run = onSearch)
            if (simple || room < 590.dp) item("書き出し", run = onOpenExport)
            item("閲覧モード", run = onEnterReadingMode)
            item("集中モード", run = onFocus)
          }
        }

        if (paged && onLayout != null && room >= 540.dp) {
          TextButton({ choosingLayout = true }) {
            Text(when (display) {
              PageLayoutMode.VERTICAL_CONTINUOUS -> "縦"
              PageLayoutMode.HORIZONTAL_CONTINUOUS -> "横"
              PageLayoutMode.SINGLE -> "単頁"
              PageLayoutMode.TWO_PAGE_SPREAD -> "見開き"
              PageLayoutMode.FOUR_PAGE_GRID -> "4面"
            } + " ▾")
          }
        }
        if (isRecording) {
          HintButton("録音を停止", onClick = onStopRecord) {
            Icon(Icons.Default.Stop, "録音を停止", tint = MaterialTheme.colorScheme.error)
          }
        }
        if (drawing && room >= 200.dp) {
          HintButton("元に戻す　$undoHint", onClick = onUndo, enabled = canUndo) { Icon(Icons.AutoMirrored.Filled.Undo, "元に戻す") }
          if ((simple && headerWidth >= 300.dp) || (!simple && room >= 258.dp)) {
            HintButton("やり直し　$redoHint", onClick = onRedo, enabled = canRedo) { Icon(Icons.AutoMirrored.Filled.Redo, "やり直し") }
          }
        }
        if ((!simple && room >= 332.dp) || (!drawing && room >= 220.dp)) {
          HintButton("ノート内検索", onClick = onSearch) { Icon(Icons.Default.Search, "ノート内検索") }
        }
        if (!simple && room >= 405.dp) {
          HintButton(if (hasPdf) "閲覧モード" else "集中モード", onClick = if (hasPdf) onEnterReadingMode else onFocus) {
            Icon(Icons.Default.Fullscreen, if (hasPdf) "閲覧モード" else "集中モード")
          }
        }
        if (!simple && room >= 500.dp && paged) {
          HintButton("ページ一覧", onClick = onOpenPageOverview) { Icon(Icons.Default.GridView, "ページ一覧") }
          HintButton("ページを追加", onClick = onAddPage) { Icon(Icons.Default.Add, "ページを追加") }
        }
        if (!simple && room >= 590.dp) {
          HintButton("書き出し", onClick = onOpenExport) { Icon(Icons.Default.FileDownload, "書き出し") }
        }
        if (!simple && room >= 700.dp && drawing) {
          HintButton("挿入", onClick = onOpenInsert) { Icon(Icons.Default.AddBox, "挿入") }
        }
        HintButton("機能と設定", onClick = onOpenMoreMenu) { Icon(Icons.Default.MoreVert, "機能と設定") }
      }
      if (isRecording) Text("録音中　%d:%02d".format(elapsedMs / 60000, elapsedMs / 1000 % 60),
        Modifier.align(Alignment.End).padding(end = 14.dp), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.labelSmall)
      }
    }
  }
}

@Composable
internal fun ReadingPageBar(
  index: Int, count: Int, jump: (Int) -> Unit, modifier: Modifier = Modifier,
  onContents: (() -> Unit)? = null, onNotes: (() -> Unit)? = null,
  layout: PageLayoutMode = PageLayoutMode.VERTICAL_CONTINUOUS,
  onLayout: ((PageLayoutMode) -> Unit)? = null,
  coverOnly: Boolean = false, rtl: Boolean = false,
) {
  if (count < 2) return
  val display = if (coverOnly) PageLayoutMode.SINGLE else layout
  var editing by remember { mutableStateOf(false) }
  var choosingLayout by remember { mutableStateOf(false) }
  if (choosingLayout && onLayout != null) LayoutChooser(layout, onLayout) { choosingLayout = false }
  Surface(modifier = modifier, shape = RoundedCornerShape(28.dp), tonalElevation = 4.dp, shadowElevation = 2.dp) {
    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), verticalAlignment = Alignment.CenterVertically) {
      if (onContents != null) HintButton("目次とページ一覧", onClick = onContents) {
        Icon(Icons.Default.GridView, "目次とページ一覧")
      }
      @Composable fun arrow(left: Boolean) {
        val forward = left == rtl
        val target = if (forward) index + display.pageStep else (index - display.pageStep).coerceAtLeast(0)
        HintButton(if (forward) "次のページ" else "前のページ", enabled = target != index && target in 0 until count, onClick = { jump(target) }) {
          Icon(if (left) Icons.AutoMirrored.Filled.KeyboardArrowLeft else Icons.AutoMirrored.Filled.KeyboardArrowRight,
            if (forward) "次のページ" else "前のページ")
        }
      }
      arrow(true)
      TextButton(onClick = { editing = true }) { Text(display.pageLabel(index, count)) }
      arrow(false)
      if (onLayout != null) HintButton("ページ表示", onClick = { choosingLayout = true }) {
        Icon(Icons.Default.ViewCarousel, "ページ表示　${layout.displayName}")
      }
      if (onNotes != null) HintButton("注釈一覧", onClick = onNotes) {
        Icon(Icons.Default.Bookmarks, "注釈一覧")
      }
    }
  }
  if (editing) {
    PageJumpDialog(count, jump) { editing = false }
  }
}

@Composable
private fun PageJumpDialog(count: Int, jump: (Int) -> Unit, close: () -> Unit) {
  run {
    var number by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("") }
    val page = number.toIntOrNull()?.takeIf { it in 1..count }
    val focus = remember { androidx.compose.ui.focus.FocusRequester() }
    fun go() {
      if (page != null) {
        close()
        jump(page - 1)
      }
    }
    AlertDialog(
      onDismissRequest = close,
      title = { Text("ページへ移動") },
      text = {
        OutlinedTextField(value = number, onValueChange = { number = it.trim() },
          singleLine = true, label = { Text("ページ番号（1〜$count）") },
          isError = number.isNotEmpty() && page == null,
          supportingText = { if (page == null && number.isNotEmpty()) Text("1〜${count}の数字を入力してください") },
          keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
            keyboardType = androidx.compose.ui.text.input.KeyboardType.Number,
            imeAction = androidx.compose.ui.text.input.ImeAction.Go),
          keyboardActions = androidx.compose.foundation.text.KeyboardActions(onGo = { go() }),
          modifier = Modifier.focusRequester(focus))
        LaunchedEffect(Unit) { focus.requestFocus() }
      },
      confirmButton = { TextButton(enabled = page != null, onClick = ::go) { Text("移動") } },
      dismissButton = { TextButton(onClick = close) { Text("キャンセル") } },
    )
  }
}