package com.mynote.app.ui.editor

import com.mynote.app.data.*

/** Copy only the stationery. Pages must never share an ink layer, PDF source or content ID. */
internal fun newSheet(meta: NotebookMeta?, previous: PageMeta?, template: PaperTemplate? = null,
  standard: Boolean = false): PageMeta {
  val base = previous?.takeUnless { it.isCoverPage || standard }
  val landscape = meta?.paperOrientation == PaperOrientation.LANDSCAPE
  val size = meta?.paperSize ?: PaperSize.A4
  val paper = template ?: meta?.nextPaper?.takeUnless { standard }
  return PageMeta(
    widthDp = base?.effectiveWidthDp ?: if (landscape) size.heightDp else size.widthDp,
    heightDp = base?.effectiveHeightDp ?: if (landscape) size.widthDp else size.heightDp,
    margin = base?.margin ?: PageMargin(),
    templateOverride = paper ?: base?.templateOverride?.takeIf { base.pdfPageIndex == null },
    backgroundColorHex = base?.backgroundColorHex,
    paperGradientEndHex = base?.paperGradientEndHex,
    paperGradientAngleDeg = base?.paperGradientAngleDeg ?: 135f,
    paperTexture = base?.paperTexture,
    showTemplateLines = paper != null || base?.showTemplateLines != false,
    gridLineColorHex = base?.gridLineColorHex,
    gridLineAlpha = base?.gridLineAlpha ?: 1f,
    gridLineSpacingDp = base?.gridLineSpacingDp ?: 28f,
    customSectionTitles = base?.customSectionTitles.orEmpty(),
    customSvgTemplate = base?.customSvgTemplate?.takeIf { paper == null && base.pdfPageIndex == null },
  )
}

internal fun EditorUiState.shiftAfterInsert(at: Int, count: Int): EditorUiState {
  fun shift(i: Int) = if (i >= at) i + count else i
  return copy(bookmarks = bookmarks.map { if (it.targetNotebookId != null && it.targetNotebookId != meta?.id) it else it.copy(pageIndex = shift(it.pageIndex)) },
    audioClips = audioClips.map { it.copy(pageIndex = shift(it.pageIndex)) },
    mindMapNodes = mindMapNodes.map { it.copy(sourcePageIndex = shift(it.sourcePageIndex)) },
    jumpBackStack = jumpBackStack.map { it.copy(pageIndex = shift(it.pageIndex)) },
    jumpForwardStack = jumpForwardStack.map { it.copy(pageIndex = shift(it.pageIndex)) })
}
