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

internal fun protectedHandout(hideAnswers: Boolean = true) =
  PdfExportOptions(includeTapes = hideAnswers, coverRevealedTapes = hideAnswers)

internal fun outputLastIndex(count: Int, spread: Boolean, cover: Boolean): Int =
  (if (spread) (count + 1 + if (cover) 1 else 0) / 2 else count).minus(1).coerceAtLeast(0)

internal fun pageRanges(pages: List<Int>): String = buildString {
  var i = 0
  while (i < pages.size) {
    val start = pages[i]
    while (i < pages.lastIndex && pages[i+1] == pages[i]+1) i++
    if (isNotEmpty()) append("、")
    append(start)
    if (pages[i] != start) append("〜").append(pages[i])
    i++
  }
}

/** Shared by insertion and the paper-scale preview. */
internal fun arrangePictures(images: List<ImageItem>, width: Float, height: Float, x: Float, y: Float): List<ImageItem> {
  if (images.isEmpty()) return emptyList()
  val total = images.sumOf { it.heightDp.toDouble() }.toFloat() + 8f * (images.size - 1)
  val fit = minOf(1f, (height - 40f) / total.coerceAtLeast(1f),
    (width - 32f) / images.maxOf { it.widthDp }.coerceAtLeast(1f)).coerceAtLeast(.0001f)
  var top = (y-total*fit/2f).coerceIn(16f, (height-total*fit-16f).coerceAtLeast(16f))
  return images.map { image ->
    val w = image.widthDp * fit
    image.copy(x = (x-w/2f).coerceIn(16f,(width-w-16f).coerceAtLeast(16f)), y = top,
      widthDp = w, heightDp = image.heightDp * fit).also { top += (image.heightDp+8f)*fit }
  }
}
