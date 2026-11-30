package com.mynote.app.ui.editor

import com.mynote.app.data.PageMeta

data class PageStripMetric(
  val pageIndex: Int,
  val pageId: String,
  val topYDp: Float,
  val widthDp: Float,
  val heightDp: Float,
) {
  val bottomYDp: Float get() = topYDp + heightDp
}

/**
 * Pure coordinate math for [com.mynote.app.data.PageLayoutMode.VERTICAL_CONTINUOUS]:
 * connects fixed-size pages vertically in one virtual canvas while preserving per-page
 * on-disk persistence and backward compatibility.
 */
object VerticalStripLayout {

  const val PAGE_GAP_DP = 24f

  fun computeMetrics(
    pages: List<PageMeta>,
    gapDp: Float = PAGE_GAP_DP,
  ): List<PageStripMetric> {
    if (pages.isEmpty()) return emptyList()
    var cursorY = 0f
    return pages.mapIndexed { idx, page ->
      val w = page.totalWidthDp.coerceAtLeast(160f)
      val h = page.totalHeightDp.coerceAtLeast(160f)
      val metric = PageStripMetric(
        pageIndex = idx,
        pageId = page.id,
        topYDp = cursorY,
        widthDp = w,
        heightDp = h,
      )
      cursorY += h + gapDp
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
    var first = -1
    var last = -1
    for (i in metrics.indices) {
      val m = metrics[i]
      if (m.bottomYDp >= visibleTopWorldY && m.topYDp <= visibleBottomWorldY) {
        if (first == -1) first = i
        last = i
      }
    }
    if (first == -1) {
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
    for (i in metrics.indices) {
      val m = metrics[i]
      if (worldY <= m.bottomYDp + PAGE_GAP_DP * 0.5f) {
        return i
      }
    }
    return metrics.lastIndex
  }

  fun centerPageIndex(
    metrics: List<PageStripMetric>,
    viewportCenterWorldY: Float,
  ): Int = findPageIndexAtY(metrics, viewportCenterWorldY)

  fun pageCameraFor(
    stripCamera: CanvasCamera,
    pageTopYDp: Float,
    density: Float,
  ): CanvasCamera {
    val scale = stripCamera.zoom * density
    return stripCamera.copy(panY = stripCamera.panY + pageTopYDp * scale)
  }
}
