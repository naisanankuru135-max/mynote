package com.mynote.app.ui.editor

import androidx.compose.ui.geometry.Offset
import androidx.ink.strokes.*
import com.mynote.app.data.*

internal val EditorUiState.joined: Boolean get() = pageLayoutMode == PageLayoutMode.TWO_PAGE_SPREAD &&
  meta?.mode == NotebookMode.PAGED && meta.linkedSpread && foldComparePageIndex == null
internal val EditorUiState.leaves: IntRange get() = bookRange(currentPageIndex, pages.size, meta?.coverAlone == true)
internal val EditorUiState.displayRange: IntRange get() = if (joined) leaves else visibleStripRange
internal val EditorUiState.startIndex: Int get() = if (joined) leaves.first else currentPageIndex
internal val EditorUiState.nextIndex: Int get() = if (joined) leaves.last + 1 else currentPageIndex + pageLayoutMode.pageStep
internal val EditorUiState.previousIndex: Int get() = (startIndex - pageLayoutMode.pageStep).coerceAtLeast(0)

internal fun bookMetrics(pages: List<PageMeta>, cover: Boolean, rtl: Boolean, hidden: Boolean): List<PageStripMetric> =
  pages.mapIndexed { index, p ->
    val pair = bookRange(index, pages.size, cover)
    val left = if (rtl) pair.last else pair.first
    PageStripMetric(index, p.id, 0f, p.totalWidthDp, p.totalHeightDp,
      if (index == left) 0f else pages[left].totalWidthDp + if (hidden) 0f else 8f, true)
  }

internal fun EditorUiState.fitBook(width: Float, height: Float, density: Float): CanvasCamera {
  val pair = leaves
  val w = pair.sumOf { pages[it].totalWidthDp.toDouble() }.toFloat() +
    if (pair.first != pair.last && meta?.hideSpine == false) 8f else 0f
  val h = pair.maxOf { pages[it].totalHeightDp }
  val scale = minOf((width - 12f * density) / w, (height - minOf(148f * density, height * .34f)) / h)
    .coerceIn(CanvasCamera.MIN_ZOOM * density, CanvasCamera.MAX_ZOOM * density)
  return CanvasCamera(zoom = scale / density, panX = (width - scale * w) / 2, panY = (height - scale * h) / 2)
}

// Split at each spine crossing, including sparse samples and strokes that double back.
internal fun splitAtSpine(stroke: Stroke, spine: Float): List<Pair<Boolean, Stroke>> {
  val result = mutableListOf<Pair<Boolean, Stroke>>()
  val sample = StrokeInput()
  var batch = MutableStrokeInputBatch()
  var right = false
  var x = 0f
  var y = 0f
  var time = 0L
  fun add(px: Float, py: Float, t: Long) {
    batch.add(type = sample.toolType, x = px, y = py, elapsedTimeMillis = t,
      strokeUnitLengthCm = sample.strokeUnitLengthCm, pressure = sample.pressure,
      tiltRadians = sample.tiltRadians, orientationRadians = sample.orientationRadians)
  }
  fun finish() {
    if (batch.size > 0) result.add(right to Stroke(brush = stroke.brush, inputs = batch))
    batch = MutableStrokeInputBatch()
  }
  for (i in 0 until stroke.inputs.size) {
    stroke.inputs.populate(i, sample)
    val side = sample.x >= spine
    if (i > 0 && right != side) {
      val fraction = (spine - x) / (sample.x - x)
      val atY = y + fraction * (sample.y - y)
      val atTime = time + ((sample.elapsedTimeMillis - time) * fraction).toLong()
      if (x != spine) add(spine, atY, atTime)
      finish()
      if (sample.x != spine) add(spine, atY, atTime)
    }
    right = side
    x = sample.x
    y = sample.y
    time = sample.elapsedTimeMillis
    add(x, y, time)
  }
  finish()
  return result
}

internal fun CanvasCamera.bounded(width: Float, height: Float, worldWidth: Float, worldHeight: Float, density: Float): CanvasCamera {
  fun limit(pan: Float, viewport: Float, paper: Float): Float {
    val size = paper * density * zoom
    val edge = minOf(72f * density, viewport * .22f)
    return pan.coerceIn(minOf(viewport - size - edge, (viewport - size) / 2), maxOf(edge, (viewport - size) / 2))
  }
  return copy(panX = limit(panX, width, worldWidth), panY = limit(panY, height, worldHeight))
}
