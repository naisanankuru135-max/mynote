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
  ALL("すべて"),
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
)

@Composable
fun AnnotationsSidebarPanel(
  pages: List<PageMeta>,
  currentPageIndex: Int,
  currentPageObjects: PageObjects,
  stripPageObjects: Map<String, PageObjects>,
  aiBusy: Boolean,
  onJumpToPage: (Int) -> Unit,
  onSummarizeHighlights: () -> Unit,
  onClose: () -> Unit,
  modifier: Modifier = Modifier,
) {
  var filter by remember { mutableStateOf(AnnotationSidebarFilter.ALL) }

  val entries = remember(pages, currentPageIndex, currentPageObjects, stripPageObjects, filter) {
    val list = mutableListOf<AnnotationRowEntry>()
    pages.forEachIndexed { idx, p ->
      val objs = if (idx == currentPageIndex) currentPageObjects else stripPageObjects[p.id] ?: PageObjects()
      if (filter == AnnotationSidebarFilter.ALL || filter == AnnotationSidebarFilter.HIGHLIGHTS) {
        objs.pdfHighlights.forEach { hl ->
          list += AnnotationRowEntry(
            pageIndex = idx,
            kindLabel = hl.style.displayName,
            previewText = hl.extractedText.ifBlank { hl.translatedText }.ifBlank { "PDFハイライト" },
            accentColor = Color(hl.colorHex),
            kind = AnnotationSidebarFilter.HIGHLIGHTS,
          )
        }
      }
      if (filter == AnnotationSidebarFilter.ALL || filter == AnnotationSidebarFilter.STICKIES) {
        objs.stickyNotes.forEach { sn ->
          list += AnnotationRowEntry(
            pageIndex = idx,
            kindLabel = "付箋",
            previewText = "${sn.title}: ${sn.body}".trim(),
            accentColor = Color(sn.colorHex),
            kind = AnnotationSidebarFilter.STICKIES,
          )
        }
      }
      if (filter == AnnotationSidebarFilter.ALL || filter == AnnotationSidebarFilter.TAPES) {
        objs.tapes.forEach { tp ->
          list += AnnotationRowEntry(
            pageIndex = idx,
            kindLabel = if (tp.isRevealed) "テープ(表示)" else "テープ(隠蔽)",
            previewText = tp.label.ifBlank { "暗記項目" },
            accentColor = Color(tp.colorHex),
            kind = AnnotationSidebarFilter.TAPES,
          )
        }
      }
      if (filter == AnnotationSidebarFilter.ALL || filter == AnnotationSidebarFilter.LINKS) {
        objs.referenceLinks.forEach { rl ->
          list += AnnotationRowEntry(
            pageIndex = idx,
            kindLabel = "参照リンク",
            previewText = rl.label.ifBlank { rl.excerptText },
            accentColor = Color(0xFF2563EB),
            kind = AnnotationSidebarFilter.LINKS,
          )
        }
      }
    }
    list
  }

  Surface(
    shape = RoundedCornerShape(topStart = 16.dp, bottomStart = 16.dp),
    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.97f),
    tonalElevation = 6.dp,
    shadowElevation = 8.dp,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    modifier = modifier
      .width(296.dp)
      .fillMaxHeight(),
  ) {
    Column(
      modifier = Modifier
        .fillMaxSize()
        .padding(12.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Icon(Icons.Filled.Bookmarks, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.width(6.dp))
        Text("注釈一覧 (${entries.size})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
        IconButton(onClick = onClose, modifier = Modifier.size(28.dp)) {
          Icon(Icons.Filled.Close, contentDescription = "閉じる", modifier = Modifier.size(18.dp))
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

      if (entries.isEmpty()) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
          Text(
            "表示中のページに注釈がまだありません。\n（ハイライト・付箋・暗記テープを追加するとここに一覧表示されます）",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      } else {
        LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
          items(entries) { row ->
            Surface(
              onClick = { onJumpToPage(row.pageIndex) },
              shape = RoundedCornerShape(10.dp),
              color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
              modifier = Modifier.fillMaxWidth(),
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(10.dp),
              ) {
                Box(
                  modifier = Modifier
                    .size(width = 6.dp, height = 34.dp)
                    .background(row.accentColor, RoundedCornerShape(3.dp)),
                )
                Spacer(Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                  Text(
                    "p.${row.pageIndex + 1} · ${row.kindLabel}",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                  )
                  Text(
                    row.previewText,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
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
