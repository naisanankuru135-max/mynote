package com.mynote.app.ui.editor
import androidx.compose.material.icons.filled.MoreVert

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.filled.CheckBoxOutlineBlank
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mynote.app.data.DocumentBlock
import com.mynote.app.data.DocumentBlockType
import com.mynote.app.data.DocumentHistoryStack

/**
 * Structured block-based editor for [NotebookMode.DOCUMENT] ("ドキュメント形式", Item 10, N-10).
 * Supports headings, paragraphs, bullet points, checklists, quotes, editable tables,
 * dedicated block Undo/Redo history, and standard Markdown (.md) import/export.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DocumentEditorView(
  title: String,
  blocks: List<DocumentBlock>,
  onUpdateBlocks: (List<DocumentBlock>) -> Unit,
  modifier: Modifier = Modifier,
  onExportMarkdown: (() -> Unit)? = null,
  onImportMarkdown: (() -> Unit)? = null,
  documentId: String = title,
) {
  var selectedParagraph by remember(documentId) { mutableStateOf<String?>(null) }
  val history = remember(documentId) { DocumentHistoryStack() }
  var historyEpoch by remember { mutableStateOf(0) }

  fun commitBlocks(nextBlocks: List<DocumentBlock>) {
    history.recordBeforeEdit(blocks)
    historyEpoch++
    onUpdateBlocks(nextBlocks)
  }
  Box(
    modifier = modifier
      .fillMaxSize()
      .background(MaterialTheme.colorScheme.surfaceContainerLowest),
    contentAlignment = Alignment.TopCenter,
  ) {
    LazyColumn(
      modifier = Modifier
        .widthIn(max = 820.dp)
        .fillMaxSize()
        .padding(horizontal = 20.dp),
      contentPadding = PaddingValues(top = 84.dp, bottom = 110.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      item(key = "doc_header") {
        Column(modifier = Modifier.padding(bottom = 8.dp)) {
          Surface(
            color = MaterialTheme.colorScheme.primaryContainer,
            shape = RoundedCornerShape(6.dp),
          ) {
            Text(
              "ドキュメント形式",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onPrimaryContainer,
              modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
            )
          }
          Spacer(modifier = Modifier.height(6.dp))
          Text(
            title,
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
          )
          Spacer(modifier = Modifier.height(8.dp))
          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.fillMaxWidth(),
          ) {
            @Suppress("UNUSED_EXPRESSION")
            historyEpoch
            OutlinedButton(
              enabled = history.canUndo,
              onClick = {
                history.undo(blocks)?.let { prev ->
                  historyEpoch++
                  onUpdateBlocks(prev)
                }
              },
            ) {
              Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(Modifier.width(4.dp))
              Text("元に戻す", style = MaterialTheme.typography.labelSmall)
            }
            OutlinedButton(
              enabled = history.canRedo,
              onClick = {
                history.redo(blocks)?.let { nxt ->
                  historyEpoch++
                  onUpdateBlocks(nxt)
                }
              },
            ) {
              Icon(Icons.AutoMirrored.Filled.Redo, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(Modifier.width(4.dp))
              Text("やり直す", style = MaterialTheme.typography.labelSmall)
            }
            if (onExportMarkdown != null) {
              FilledTonalButton(onClick = onExportMarkdown) {
                Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text(".md 書出し", style = MaterialTheme.typography.labelSmall)
              }
            }
            if (onImportMarkdown != null) {
              OutlinedButton(onClick = onImportMarkdown) {
                Icon(Icons.Default.Upload, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text(".md 取込", style = MaterialTheme.typography.labelSmall)
              }
            }
          }
          HorizontalDivider(modifier = Modifier.padding(top = 10.dp))
        }
      }

      if (blocks.isEmpty()) {
        item(key = "doc_empty_hint") {
          Surface(
            shape = RoundedCornerShape(12.dp),
            tonalElevation = 1.dp,
            modifier = Modifier
              .fillMaxWidth()
              .clickable {
                commitBlocks(
                  listOf(
                    DocumentBlock(type = DocumentBlockType.HEADING_1, text = "新しいセクション"),
                    DocumentBlock(type = DocumentBlockType.PARAGRAPH, text = ""),
                  ),
                )
              },
          ) {
            Text(
              "タップまたは下の＋ボタンでブロックを追加できます（見出し・箇条書き・チェックリスト・引用・表）",
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.padding(16.dp),
            )
          }
        }
      }

      itemsIndexed(blocks, key = { _, b -> b.id }) { index, block ->
        DocumentBlockRow(
          block = block, selected = selectedParagraph == block.id, select = { selectedParagraph = block.id },
          canMoveUp = index > 0,
          canMoveDown = index < blocks.lastIndex,
          onChange = { updated ->
            commitBlocks(blocks.toMutableList().apply { set(index, updated) })
          },
          onInsert = { type -> commitBlocks(blocks.toMutableList().apply { add(index + 1, DocumentBlock(type = type, text = "")) }) },
          onType = { nextType ->
            val migrated = if (nextType == DocumentBlockType.TABLE && block.tableRows.isEmpty()) {
              block.copy(
                type = nextType,
                tableRows = listOf(listOf("項目", "内容"), listOf("", "")),
              )
            } else {
              block.copy(type = nextType)
            }
            commitBlocks(blocks.toMutableList().apply { set(index, migrated) })
          },
          onMoveUp = {
            if (index > 0) {
              val copy = blocks.toMutableList()
              val tmp = copy[index - 1]
              copy[index - 1] = copy[index]
              copy[index] = tmp
              commitBlocks(copy)
            }
          },
          onMoveDown = {
            if (index < blocks.lastIndex) {
              val copy = blocks.toMutableList()
              val tmp = copy[index + 1]
              copy[index + 1] = copy[index]
              copy[index] = tmp
              commitBlocks(copy)
            }
          },
          onDelete = {
            commitBlocks(blocks.filterIndexed { i, _ -> i != index })
          },
        )
      }

      item(key = "doc_add_bar") {
        Spacer(modifier = Modifier.height(10.dp))
        Surface(
          shape = RoundedCornerShape(14.dp),
          tonalElevation = 2.dp,
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(modifier = Modifier.padding(12.dp)) {
            Text(
              "ブロックを追加",
              style = MaterialTheme.typography.labelMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(6.dp))
            FlowRow(
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
              DocumentBlockType.entries.forEach { t ->
                AssistChip(
                  onClick = {
                    val newBlock = if (t == DocumentBlockType.TABLE) {
                      DocumentBlock(
                        type = t,
                        tableRows = listOf(listOf("見出し1", "見出し2"), listOf("", "")),
                      )
                    } else {
                      DocumentBlock(type = t, text = "")
                    }
                    commitBlocks(blocks + newBlock)
                  },
                  leadingIcon = {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                  },
                  label = { Text(t.displayName) },
                )
              }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun DocumentBlockRow(
  selected: Boolean, select: () -> Unit,
  block: DocumentBlock,
  canMoveUp: Boolean,
  canMoveDown: Boolean,
  onChange: (DocumentBlock) -> Unit,
  onType: (DocumentBlockType) -> Unit,
  onInsert: (DocumentBlockType) -> Unit,
  onMoveUp: () -> Unit,
  onMoveDown: () -> Unit,
  onDelete: () -> Unit,
) {
  Surface(
    shape = RoundedCornerShape(12.dp),
    color = if (block.type == DocumentBlockType.QUOTE) {
      MaterialTheme.colorScheme.surfaceContainerLow
    } else {
      MaterialTheme.colorScheme.surface
    },
    tonalElevation = if (block.type == DocumentBlockType.QUOTE) 1.dp else 0.dp,
    modifier = Modifier
      .fillMaxWidth()
      .onFocusChanged { if (it.hasFocus) select() }.border(1.dp, if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f), RoundedCornerShape(12.dp)),
  ) {
    Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        var menu by remember { mutableStateOf("") }
        Box(Modifier.weight(1f)) {
          androidx.compose.material3.TextButton({ menu = "type" }) {
            Text(block.type.displayName + " ▾", maxLines = 1)
          }
          androidx.compose.material3.DropdownMenu(expanded = menu.isNotEmpty(), onDismissRequest = { menu = "" }) {
            DocumentBlockType.entries.forEach { choice ->
              androidx.compose.material3.DropdownMenuItem(text = {
                Text((if (menu == "add") "下に追加　" else "") + choice.displayName)
              }, onClick = { if (menu == "add") onInsert(choice) else onType(choice); menu = "" })
            }
          }
        }
        if (!selected) androidx.compose.material3.TextButton(select) { Text("編集") }
        if (selected) IconButton(onClick = { menu = "add" }) { Icon(Icons.Default.Add, "下に追加") }
        if (selected) Box {
          var actions by remember(block.id) { mutableStateOf(false) }
          IconButton(onClick = { actions = true }) { Icon(Icons.Default.MoreVert, "段落を移動・削除") }
          androidx.compose.material3.DropdownMenu(expanded = actions, onDismissRequest = { actions = false }) {
            listOf(Triple("上へ", canMoveUp, onMoveUp), Triple("下へ", canMoveDown, onMoveDown),
              Triple("削除", true, onDelete)).forEach { (name, enabled, run) ->
              androidx.compose.material3.DropdownMenuItem(text = { Text(name) }, enabled = enabled, onClick = { actions = false; run() })
            }
          }
        }
      }

      Spacer(modifier = Modifier.height(6.dp))

      if (block.type == DocumentBlockType.TABLE) {
        val rows = block.tableRows.ifEmpty { listOf(listOf("列1", "列2"), listOf("", "")) }
        Column(Modifier.horizontalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(4.dp)) {
          rows.forEachIndexed { rIdx, rowCells ->
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
              rowCells.forEachIndexed { cIdx, cellText ->
                Box(
                  modifier = Modifier
                    .width(144.dp)
                    .background(
                      if (rIdx == 0) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
                      else MaterialTheme.colorScheme.surfaceContainerLowest,
                      RoundedCornerShape(6.dp),
                    )
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(6.dp))
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                ) {
                  BasicTextField(
                    value = cellText,
                    onValueChange = { nv ->
                      val nextRows = rows.mapIndexed { ri, r ->
                        if (ri != rIdx) r else r.mapIndexed { ci, c -> if (ci == cIdx) nv else c }
                      }
                      onChange(block.copy(tableRows = nextRows))
                    },
                    textStyle = TextStyle(
                      fontSize = 13.sp,
                      fontWeight = if (rIdx == 0) FontWeight.SemiBold else FontWeight.Normal,
                      color = MaterialTheme.colorScheme.onSurface,
                    ),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    modifier = Modifier.fillMaxWidth(),
                  )
                }
              }
            }
          }
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AssistChip(
              onClick = {
                val cols = rows.firstOrNull()?.size ?: 2
                onChange(block.copy(tableRows = rows + listOf(List(cols) { "" })))
              },
              label = { Text("+行") },
            )
            AssistChip(
              onClick = {
                onChange(block.copy(tableRows = rows.map { it + "" }))
              },
              label = { Text("+列") },
            )
          }
        }
      } else {
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.Top,
        ) {
          when (block.type) {
            DocumentBlockType.BULLET -> {
              Text(
                "•",
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(end = 8.dp, top = 1.dp),
              )
            }
            DocumentBlockType.CHECKLIST -> {
              Checkbox(
                checked = block.checked,
                onCheckedChange = { onChange(block.copy(checked = it)) },
                modifier = Modifier
                  .size(24.dp)
                  .padding(end = 6.dp),
              )
            }
            DocumentBlockType.QUOTE -> {
              Box(
                modifier = Modifier
                  .width(4.dp)
                  .height(26.dp)
                  .background(MaterialTheme.colorScheme.primary, RoundedCornerShape(2.dp)),
              )
              Spacer(modifier = Modifier.width(8.dp))
            }
            else -> Unit
          }

          val textStyle = when (block.type) {
            DocumentBlockType.HEADING_1 -> TextStyle(
              fontSize = 22.sp,
              fontWeight = FontWeight.Bold,
              color = MaterialTheme.colorScheme.onSurface,
            )
            DocumentBlockType.HEADING_2 -> TextStyle(
              fontSize = 18.sp,
              fontWeight = FontWeight.SemiBold,
              color = MaterialTheme.colorScheme.onSurface,
            )
            DocumentBlockType.CHECKLIST -> TextStyle(
              fontSize = 15.sp,
              color = if (block.checked) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
              textDecoration = if (block.checked) TextDecoration.LineThrough else TextDecoration.None,
            )
            DocumentBlockType.QUOTE -> TextStyle(
              fontSize = 15.sp,
              fontStyle = FontStyle.Italic,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            else -> TextStyle(
              fontSize = 15.sp,
              color = MaterialTheme.colorScheme.onSurface,
            )
          }

          Box(modifier = Modifier.weight(1f)) {
            if (block.text.isEmpty()) {
              Text(
                "${block.type.displayName} を入力…",
                style = textStyle.copy(color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)),
              )
            }
            BasicTextField(
              value = block.text,
              onValueChange = { onChange(block.copy(text = it)) },
              textStyle = textStyle,
              cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
              modifier = Modifier.fillMaxWidth(),
            )
          }
        }
      }
    }
  }
}
