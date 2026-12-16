package com.mynote.app.ui.editor

import androidx.compose.ui.geometry.Offset
import com.mynote.app.data.PageMeta

data class PageStripMetric(
  val pageIndex: Int,
  val pageId: String,
  val topYDp: Float,
  val widthDp: Float,
  val heightDp: Float,
  val leftXDp: Float = 0f,
  val horizontal: Boolean = false,
) {
  val origin: Offset get() = Offset(leftXDp, topYDp)
  val start: Float get() = if (horizontal) leftXDp else topYDp
  val end: Float get() = if (horizontal) leftXDp + widthDp else bottomYDp
  val bottomYDp: Float get() = topYDp + heightDp
}

/** Convert page-local coordinates without rotating ink, objects or PDF content. */
internal fun CanvasCamera.inStrip(metric: PageStripMetric?, density: Float): CanvasCamera {
  if (metric == null) return this
  val scale = zoom * density
  return copy(panX = panX - metric.leftXDp * scale, panY = panY - metric.topYDp * scale)
}

/** Shared page geometry. The vertical API defaults keep existing callers and notebooks compatible. */
object VerticalStripLayout {

  const val PAGE_GAP_DP = 24f

  fun computeMetrics(
    pages: List<PageMeta>,
    gapDp: Float = PAGE_GAP_DP,
    horizontal: Boolean = false,
  ): List<PageStripMetric> {
    if (pages.isEmpty()) return emptyList()
    var cursor = 0f
    return pages.mapIndexed { idx, page ->
      val w = page.totalWidthDp.coerceAtLeast(160f)
      val h = page.totalHeightDp.coerceAtLeast(160f)
      val metric = PageStripMetric(
        pageIndex = idx,
        pageId = page.id,
        topYDp = if (horizontal) 0f else cursor,
        leftXDp = if (horizontal) cursor else 0f,
        horizontal = horizontal,
        widthDp = w,
        heightDp = h,
      )
      cursor += (if (horizontal) w else h) + gapDp
      metric
    }
  }

  fun totalHeightDp(metrics: List<PageStripMetric>): Float =
    metrics.lastOrNull()?.bottomYDp ?: 0f

  fun visiblePageIndices(
    metrics: List<PageStripMetric>,
    visibleTopWorldY: Float,
    visibleBottomWorldY: Float,
    bufferPages: Int = 1,
  ): IntRange {
    if (metrics.isEmpty()) return IntRange.EMPTY
    var first = lowerBound(metrics) { it.end >= visibleTopWorldY }
    var last = lowerBound(metrics) { it.start > visibleBottomWorldY } - 1
    if (first > last) {
      val nearest = findPageIndexAtY(metrics, (visibleTopWorldY + visibleBottomWorldY) / 2f)
      first = nearest
      last = nearest
    }
    return (first - bufferPages).coerceAtLeast(0)..(last + bufferPages).coerceAtMost(metrics.lastIndex)
  }

  fun findPageIndexAtY(
    metrics: List<PageStripMetric>,
    worldY: Float,
  ): Int {
    if (metrics.isEmpty()) return 0
    val next = lowerBound(metrics) { worldY <= it.end }
    if (next == 0 || next == metrics.size) return next.coerceAtMost(metrics.lastIndex)
    return if (worldY <= (metrics[next - 1].end + metrics[next].start) / 2f) next - 1 else next
  }

  private inline fun lowerBound(metrics: List<PageStripMetric>, matches: (PageStripMetric) -> Boolean): Int {
    var lo = 0
    var hi = metrics.size
    while (lo < hi) {
      val mid = (lo + hi) ushr 1
      if (matches(metrics[mid])) hi = mid else lo = mid + 1
    }
    return lo
  }

  fun centerPageIndex(
    metrics: List<PageStripMetric>,
    viewportCenterWorldY: Float,
  ): Int = findPageIndexAtY(metrics, viewportCenterWorldY)

  fun pageCameraFor(
    stripCamera: CanvasCamera,
    pageTopYDp: Float,
    density: Float,
    pageLeftXDp: Float = 0f,
  ): CanvasCamera {
    val scale = stripCamera.zoom * density
    return stripCamera.copy(panX = stripCamera.panX + pageLeftXDp * scale, panY = stripCamera.panY + pageTopYDp * scale)
  }
}
