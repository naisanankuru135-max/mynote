package com.mynote.app.data

internal val ERASER_WIDTH = 1f..60f

// Older installs persisted DRAW even when the stylus-only switch was set.
internal val AppSettings.effectiveFingerMode: FingerTouchMode
  get() = if (stylusOnlyDrawing && fingerTouchMode == FingerTouchMode.DRAW) FingerTouchMode.PAN else fingerTouchMode

internal fun AppSettings.withFingerMode(mode: FingerTouchMode) =
  copy(fingerTouchMode = mode, stylusOnlyDrawing = mode != FingerTouchMode.DRAW)

internal fun annotatedIds(pages: List<PageMeta>, source: String?, numbers: List<Int>): Set<String>? {
  if (numbers.isEmpty()) return null
  val wanted = numbers.toSet()
  val matches = pages.filter { it.pdfSourceFileName.orEmpty() == source.orEmpty() &&
    it.pdfPageIndex?.plus(1) in wanted }
  if (matches.size != wanted.size || matches.distinctBy { it.pdfPageIndex }.size != wanted.size) return null
  return matches.mapTo(linkedSetOf()) { it.id }
}

internal fun NotebookDocument.forExport(ids: Set<String>): NotebookDocument? {
  if (ids.isEmpty()) return this
  val selected = pages.filter { it.id in ids }
  if (selected.size != ids.size) return null
  return copy(pages = selected, meta = meta.copy(pageIds = selected.map { it.id }))
}

internal fun restoreBatch(live: List<PageMeta>, removed: List<PageMeta>): List<PageMeta> =
  live.toMutableList().apply {
    for (page in removed.sortedBy { it.removedFrom ?: Int.MAX_VALUE }) {
      add((page.removedFrom ?: size).coerceIn(0, size), page.copy(removedFrom = null, removedAt = null))
    }
  }

internal fun pngOptions(background: Boolean, cover: Boolean) = PdfExportOptions(
  includeBackground = background, includeTemplateLines = background, includeBackgroundDecors = background,
  includeTapes = cover, coverRevealedTapes = cover, jpegQuality = 95,
)
