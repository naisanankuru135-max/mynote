package com.mynote.app.ui.editor

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.clickable
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bookmarks
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mynote.app.data.PageMeta
import com.mynote.app.data.PageObjects

/**
 * C-08: Non-modal PDF Highlight & Annotation Index Sidebar.
 * Aggregates highlights, sticky notes, memorization tapes, and reference links by page order.
 */
enum class AnnotationSidebarFilter(val label: String) {
  ALL("すべて"), INK("手書き"), COMMENTS("コメント"),
  HIGHLIGHTS("ハイライト"),
  STICKIES("付箋"),
  TAPES("暗記テープ"),
  LINKS("参照リンク"),
}

private data class AnnotationRowEntry(
  val pageIndex: Int,
  val kindLabel: String,
  val previewText: String,
  val accentColor: Color,
  val kind: AnnotationSidebarFilter,
  val y: Float,
)

@Composable
fun AnnotationsSidebarPanel(
  pages: List<PageMeta>,
  currentPageIndex: Int,
  currentPageObjects: PageObjects,
  stripPageObjects: Map<String, PageObjects>,
  aiBusy: Boolean,
  loadObjects: suspend (String) -> PageObjects = { PageObjects() },
  onJumpToPage: (Int) -> Unit,
  onSummarizeHighlights: () -> Unit,
  onClose: () -> Unit,
  modifier: Modifier = Modifier,
  listState: androidx.compose.foundation.lazy.LazyListState = androidx.compose.foundation.lazy.rememberLazyListState(),
  inkSummary: suspend (PageMeta)->List<Pair<String,Float>> = { emptyList() },
  locate: ((Int, Float) -> Unit)? = null,
) {
  var filter by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(AnnotationSidebarFilter.ALL) }

  val focus = androidx.compose.ui.platform.LocalFocusManager.current
  var search by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("") }
  var retry by remember { mutableStateOf(0) }
  var busy by remember { mutableStateOf(true) }
  var incomplete by remember { mutableStateOf(false) }
  var allRows by remember { mutableStateOf(emptyList<AnnotationRowEntry>()) }
  androidx.compose.runtime.LaunchedEffect(pages, currentPageIndex, currentPageObjects, stripPageObjects, retry) {
    busy = true
    incomplete = false
    val result = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
      val list = mutableListOf<AnnotationRowEntry>()
      var failed = false
      pages.forEachIndexed { idx, p ->
        kotlinx.coroutines.yield()
        val objs = try {
          if (idx == currentPageIndex) currentPageObjects else stripPageObjects[p.id] ?: loadObjects(p.id)
        } catch (cancel: kotlinx.coroutines.CancellationException) {
          throw cancel
        } catch (_: Exception) {
          failed = true
          return@forEachIndexed
        }
        objs.comments.forEach { thread ->
          list += AnnotationRowEntry(idx,"コメント",thread.body.take(512),Color(0xff486652),AnnotationSidebarFilter.COMMENTS,thread.y)
          thread.replies.forEach { reply ->
            list += AnnotationRowEntry(idx,"返信",reply.text.take(512),Color(0xff486652),AnnotationSidebarFilter.COMMENTS,thread.y)
          }
        }
        objs.textBoxes.forEach { t ->
          list += AnnotationRowEntry(idx,"文章",t.text.take(512),Color(t.textColorHex),AnnotationSidebarFilter.COMMENTS,t.y)
        }
        try {
          inkSummary(p).forEach { (summary,y) ->
            list += AnnotationRowEntry(idx,"手書き",summary,Color(0xff4672ac),AnnotationSidebarFilter.INK,y)
          }
        } catch (cancel: kotlinx.coroutines.CancellationException) { throw cancel }
          catch (_: Exception) { failed = true }
        objs.pdfHighlights.forEach { hl ->
          list += AnnotationRowEntry(
            pageIndex = idx,
            kindLabel = hl.style.displayName,
            previewText = hl.extractedText.ifBlank { hl.translatedText }.ifBlank { "PDFハイライト" }.take(512),
            accentColor = Color(hl.colorHex),
            kind = AnnotationSidebarFilter.HIGHLIGHTS, y = hl.rectTopDp,
          )
        }
        objs.stickyNotes.forEach { sn ->
          list += AnnotationRowEntry(
            pageIndex = idx,
            kindLabel = "付箋",
            previewText = "${sn.title}　${sn.body}".trim(),
            accentColor = Color(sn.colorHex),
            kind = AnnotationSidebarFilter.STICKIES, y = sn.y,
          )
        }
        objs.tapes.forEach { tp ->
          list += AnnotationRowEntry(
            pageIndex = idx,
            kindLabel = if (tp.isRevealed) "テープ(表示)" else "テープ（非表示）",
            previewText = tp.label.ifBlank { "暗記項目" },
            accentColor = Color(tp.colorHex),
            kind = AnnotationSidebarFilter.TAPES, y = tp.y,
          )
        }
        objs.referenceLinks.forEach { rl ->
          list += AnnotationRowEntry(
            pageIndex = rl.sourcePageIndex,
            kindLabel = "参照リンク",
            previewText = rl.label.ifBlank { rl.excerptText },
            accentColor = Color(0xFF2563EB),
            kind = AnnotationSidebarFilter.LINKS, y = rl.sourceWorldY,
          )
        }
      }
      list to failed
    }
    allRows = result.first
    incomplete = result.second
    busy = false
  }
  val entries = remember(allRows, filter, search) {
    allRows.filter { (filter == AnnotationSidebarFilter.ALL || it.kind == filter) &&
      it.previewText.contains(search.trim(), ignoreCase = true) }
  }


  @Composable
  fun content() {
    Surface(
      shape = RoundedCornerShape(topStart = 16.dp, bottomStart = 16.dp),
      color = MaterialTheme.colorScheme.surface.copy(alpha = 0.97f),
      tonalElevation = 6.dp,
      shadowElevation = 8.dp,
      border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
      modifier = modifier.fillMaxSize(),
    ) {
      Column(
        modifier = Modifier
          .fillMaxSize()
          .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        val singlePage = entries.firstOrNull()?.pageIndex?.takeIf { idx ->
          !busy && !incomplete && entries.all { it.pageIndex == idx }
        }
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
          Icon(Icons.Filled.Bookmarks, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
          Spacer(Modifier.width(6.dp))
          Text("注釈一覧 (${entries.size})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
          DockTools(onClose)
        }
        if (singlePage != null) {
          androidx.compose.material3.Button(onClick = { onJumpToPage(singlePage); onClose() }) {
            Text("${singlePage + 1}ページを開く")
          }
        }

        Row(
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          modifier = Modifier.horizontalScroll(rememberScrollState()),
        ) {
          AnnotationSidebarFilter.entries.forEach { f ->
            FilterChip(
              selected = filter == f,
              onClick = { filter = f },
              label = { Text(f.label, style = MaterialTheme.typography.labelSmall) },
            )
          }
        }

        FilledTonalButton(
          onClick = onSummarizeHighlights,
          enabled = !aiBusy && entries.isNotEmpty(),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
          Spacer(Modifier.width(6.dp))
          Text(if (aiBusy) "AI要約生成中..." else "全注釈・ハイライトをAI要約")
        }

        HorizontalDivider()

        androidx.compose.material3.OutlinedTextField(search, { search = it }, singleLine = true,
          label = { Text("注釈を検索") }, modifier = Modifier.fillMaxWidth(),
          supportingText = { if (search.isNotBlank() && singlePage != null)
            Text("キーボードの検索でこのページへ移動") },
          keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(imeAction = androidx.compose.ui.text.input.ImeAction.Search),
          keyboardActions = androidx.compose.foundation.text.KeyboardActions(onSearch = {
            focus.clearFocus()
            if (search.isNotBlank() && singlePage != null) {
              onJumpToPage(singlePage)
              onClose()
            }
          }))
        if (busy) androidx.compose.material3.LinearProgressIndicator(Modifier.fillMaxWidth())
        if (incomplete) androidx.compose.material3.TextButton(onClick = { retry++ }) { Text("一部を読み込めませんでした。再試行") }
        if (entries.isEmpty() && !busy && !incomplete) {
          Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxSize()) {
            if (allRows.isNotEmpty()) androidx.compose.material3.TextButton(onClick = {
              filter = AnnotationSidebarFilter.ALL
              search = ""
            }) { Text("絞り込みを解除") }
            Text(
              if (allRows.isEmpty()) "ハイライトや付箋を追加するとここに並びます。" else "該当する注釈がありません。検索条件を変えてください。",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        } else {
          // A page is the destination. Group matching notes so the same page appears only once.
          val byPage = remember(entries) { entries.groupBy { it.pageIndex }.toList() }
          LazyColumn(Modifier.fillMaxWidth().weight(1f), state = listState, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(byPage, key = { it.first }) { (index, notes) ->
              val expanded = remember(index) { androidx.compose.runtime.mutableStateOf(true) }
              androidx.compose.material3.OutlinedButton(
                onClick = { onJumpToPage(index); onClose() },
                shape = RoundedCornerShape(14.dp),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(12.dp),
                modifier = Modifier.fillMaxWidth(),
              ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                  Text("${index + 1}ページ　${notes.size}件", style = MaterialTheme.typography.labelLarge)
                  Text(if (locate == null) "ページを開く ›" else "見出しでページを開く・注釈で該当位置へ", style = MaterialTheme.typography.labelSmall)
                  if (notes.size > 1) androidx.compose.material3.TextButton({ expanded.value = !expanded.value }) {
                    Text(if (expanded.value) "注釈を折りたたむ ∧" else "注釈を展開 ∨")
                  }
                  if (expanded.value) notes.forEach { row ->
                    Row(modifier = if (locate == null) Modifier else Modifier.fillMaxWidth().clickable {
                      locate(index, row.y)
                      onClose()
                    }, verticalAlignment = Alignment.CenterVertically) {
                      Box(Modifier.size(6.dp, 28.dp).background(row.accentColor, RoundedCornerShape(3.dp)))
                      Spacer(Modifier.width(8.dp))
                      Text("${row.kindLabel}　${row.previewText}", style = MaterialTheme.typography.bodySmall,
                        maxLines = 2, overflow = TextOverflow.Ellipsis, color = MaterialTheme.colorScheme.onSurface)
                    }
                  }
                }
              }
            }
          }
        }
      }
    }
  }
  content()
}