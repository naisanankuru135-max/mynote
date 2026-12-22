package com.mynote.app.data

/**
 * N-10: Markdown (.md) bidirectional importer/exporter & dedicated Document Mode Undo/Redo history stack.
 * Compatible with knowledge bases using standard Markdown headings, checklists, tables, blockquotes,
 * YAML frontmatter, and [[wiki-link]] syntax.
 */
object DocumentMarkdownHelper {

  fun toMarkdown(
    title: String,
    blocks: List<DocumentBlock>,
    notebookId: String? = null,
    includeFrontmatter: Boolean = true,
  ): String = buildString {
    if (includeFrontmatter) {
      val safeTitle = title.replace("\"", "\\\"")
      appendLine("---")
      appendLine("title: \"$safeTitle\"")
      if (!notebookId.isNullOrBlank()) {
        appendLine("mynote_id: $notebookId")
      }
      appendLine("---")
      appendLine()
    }
    if (title.isNotBlank()) {
      appendLine("# ${title.trim()}")
      appendLine()
    }
    blocks.forEach { block ->
      when (block.type) {
        DocumentBlockType.HEADING_1 -> appendLine("# ${block.text}")
        DocumentBlockType.HEADING_2 -> appendLine("## ${block.text}")
        DocumentBlockType.PARAGRAPH -> appendLine(block.text)
        DocumentBlockType.BULLET -> appendLine("- ${block.text}")
        DocumentBlockType.CHECKLIST -> {
          val mark = if (block.checked) "x" else " "
          appendLine("- [$mark] ${block.text}")
        }
        DocumentBlockType.QUOTE -> {
          block.text.lines().forEach { line -> appendLine("> $line") }
        }
        DocumentBlockType.TABLE -> {
          val rows = block.tableRows.ifEmpty { listOf(listOf("項目", "内容")) }
          val colCount = rows.maxOf { it.size }.coerceAtLeast(1)
          rows.forEachIndexed { rIdx, row ->
            val padded = (0 until colCount).map { c -> markdownCell(row.getOrNull(c).orEmpty()) }
            appendLine("| ${padded.joinToString(" | ")} |")
            if (rIdx == 0) {
              appendLine("| ${(0 until colCount).joinToString(" | ") { "---" }} |")
            }
          }
        }
      }
      appendLine()
    }
  }.trimEnd() + "\n"

  fun fromMarkdown(markdownText: String): Pair<String?, List<DocumentBlock>> {
    val lines = markdownText.replace("\r\n", "\n").lines()
    var idx = 0
    var frontTitle: String? = null
    if (lines.firstOrNull()?.trim() == "---") {
      idx = 1
      while (idx < lines.size && lines[idx].trim() != "---") {
        val raw = lines[idx].trim()
        if (raw.startsWith("title:", ignoreCase = true)) {
          frontTitle = raw.substringAfter(':').trim().trim('"', '\'')
        }
        idx++
      }
      if (idx < lines.size && lines[idx].trim() == "---") idx++
    }

    val blocks = mutableListOf<DocumentBlock>()
    val tableBuffer = mutableListOf<List<String>>()

    fun flushTable() {
      if (tableBuffer.isNotEmpty()) {
        blocks += DocumentBlock(
          type = DocumentBlockType.TABLE,
          tableRows = tableBuffer.toList(),
        )
        tableBuffer.clear()
      }
    }

    var consumedFirstH1 = false
    while (idx < lines.size) {
      val line = lines[idx]
      val trimmed = line.trim()
      if (trimmed.isEmpty()) {
        flushTable()
        idx++
        continue
      }

      if (trimmed.startsWith("|") && trimmed.endsWith("|")) {
        val cells = parseCells(trimmed.removePrefix("|").removeSuffix("|"))
        val isSeparator = tableBuffer.size==1 && cells.all { it.isNotEmpty() && it.all { ch -> ch == '-' || ch == ':' } }
        if (!isSeparator) {
          tableBuffer += cells
        }
        idx++
        continue
      } else {
        flushTable()
      }

      when {
        trimmed.startsWith("### ") -> {
          blocks += DocumentBlock(type = DocumentBlockType.HEADING_2, text = trimmed.removePrefix("### ").trim())
        }
        trimmed.startsWith("## ") -> {
          blocks += DocumentBlock(type = DocumentBlockType.HEADING_2, text = trimmed.removePrefix("## ").trim())
        }
        trimmed.startsWith("# ") -> {
          val heading = trimmed.removePrefix("# ").trim()
          if (!consumedFirstH1 && (frontTitle==null || frontTitle==heading) && blocks.isEmpty()) {
            frontTitle = heading
            consumedFirstH1 = true
          } else {
            blocks += DocumentBlock(type = DocumentBlockType.HEADING_1, text = heading)
          }
        }
        trimmed.matches(Regex("^[-*]\\s+\\[[xX ]\\]\\s+.*$")) -> {
          val checked = trimmed.substringAfter("[").startsWith("x]",ignoreCase=true)
          val text = trimmed.replaceFirst(Regex("^[-*]\\s+\\[[xX ]\\]\\s+"), "")
          blocks += DocumentBlock(type = DocumentBlockType.CHECKLIST, text = text, checked = checked)
        }
        trimmed.startsWith("- ") || trimmed.startsWith("* ") -> {
          blocks += DocumentBlock(type = DocumentBlockType.BULLET, text = trimmed.drop(2).trim())
        }
        trimmed.startsWith("> ") || trimmed == ">" -> {
          val quoteLines = mutableListOf(trimmed.removePrefix(">").trimStart())
          while (idx + 1 < lines.size && lines[idx + 1].trim().startsWith(">")) {
            idx++
            quoteLines += lines[idx].trim().removePrefix(">").trimStart()
          }
          blocks += DocumentBlock(type = DocumentBlockType.QUOTE, text = quoteLines.joinToString("\n"))
        }
        else -> {
          blocks += DocumentBlock(type = DocumentBlockType.PARAGRAPH, text = line.trimEnd())
        }
      }
      idx++
    }
    flushTable()
    return frontTitle to blocks
  }

  /**
   * Extracts `[[target]]` wiki-style internal link targets from Markdown text or blocks.
   */
  fun extractWikiLinks(text: String): List<String> =
    Regex("\\[\\[([^\\]|]+)(?:\\|[^\\]]+)?\\]\\]")
      .findAll(text)
      .map { it.groupValues[1].trim() }
      .filter { it.isNotEmpty() }
      .distinct()
      .toList()
}

/**
 * Dedicated Undo/Redo stack for Document Mode block editing (`N-10`).
 */
class DocumentHistoryStack(private val maxDepth: Int = 60) {
  private val undoStack = ArrayDeque<List<DocumentBlock>>()
  private val redoStack = ArrayDeque<List<DocumentBlock>>()

  val canUndo: Boolean get() = undoStack.isNotEmpty()
  val canRedo: Boolean get() = redoStack.isNotEmpty()

  fun recordBeforeEdit(currentBlocks: List<DocumentBlock>) {
    if (undoStack.lastOrNull() == currentBlocks) return
    undoStack.addLast(currentBlocks)
    if (undoStack.size > maxDepth) undoStack.removeFirst()
    redoStack.clear()
  }

  fun undo(currentBlocks: List<DocumentBlock>): List<DocumentBlock>? {
    val prev = undoStack.removeLastOrNull() ?: return null
    redoStack.addLast(currentBlocks)
    return prev
  }

  fun redo(currentBlocks: List<DocumentBlock>): List<DocumentBlock>? {
    val next = redoStack.removeLastOrNull() ?: return null
    undoStack.addLast(currentBlocks)
    return next
  }

  fun clear() {
    undoStack.clear()
    redoStack.clear()
  }
}
