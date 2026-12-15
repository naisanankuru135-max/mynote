package com.mynote.app.data

import java.io.File
import java.nio.file.Files
import java.nio.file.attribute.BasicFileAttributes

/** Process-only index. No private text is copied to another file or a backup. */
internal class PageTextIndex(private val maxChars: Int = 1_000_000) {
  private data class Entry(val stamp: BasicFileAttributes, val text: List<String>, val weight: Int)
  private val entries = LinkedHashMap<String, Entry>(128, 0.75f, true)
  private var total = 0

  fun invalidate(file: File) {
    total -= entries.remove(file.path)?.weight ?: 0
  }

  fun clear() {
    entries.clear()
    total = 0
  }

  // Called under the repository I/O mutex. Keep fields separate for substring matching.
  fun fields(file: File, read: () -> PageObjects): List<String> {
    val stamp = Files.readAttributes(file.toPath(), BasicFileAttributes::class.java)
    entries[file.path]?.let { old ->
      if (old.stamp.lastModifiedTime() == stamp.lastModifiedTime() &&
        old.stamp.size() == stamp.size() && old.stamp.fileKey() == stamp.fileKey()) return old.text
    }
    invalidate(file)
    val objs = read()
    val text = buildList<String> {
      fun index(value: String) {
        if (value.isNotBlank()) add(notebookSearchKey(value))
      }
      objs.textBoxes.forEach { index(it.text) }
      objs.stickyNotes.forEach { index(it.title); index(it.body) }
      objs.tables.forEach { it.cells.forEach(::index) }
      objs.tapes.forEach { index(it.label) }
      objs.formFieldValues.values.forEach(::index)
      objs.pdfHighlights.forEach { index(it.extractedText); index(it.translatedText) }
      objs.shapes.forEach { index(it.labelText) }
      objs.referenceLinks.forEach { index(it.label); index(it.excerptText) }
      objs.internalLinks.forEach { index(it.label) }
      objs.pageTranslations.forEach { index(it.originalText); index(it.translatedText) }
      objs.comments.forEach { thread ->
        index(thread.body)
        thread.replies.forEach { index(it.text) }
      }
      objs.pdfTextEdits.forEach { index(it.newText) }
    }
    val weight = text.sumOf { it.length + 24 } + 128
    if (weight <= maxChars) {
      entries[file.path] = Entry(stamp, text, weight)
      total += weight
      while (total > maxChars || entries.size > 2048) {
        val iterator = entries.values.iterator()
        total -= iterator.next().weight
        iterator.remove()
      }
    }
    return text
  }
}
