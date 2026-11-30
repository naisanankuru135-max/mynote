package com.mynote.app.ui.editor

import com.mynote.app.data.PageMeta
import org.junit.Assert.assertEquals
import org.junit.Test

class VerticalStripLayoutTest {

  private fun samplePages(count: Int): List<PageMeta> =
    List(count) { PageMeta(id = "p$it", widthDp = 794f, heightDp = 1123f) }

  @Test
  fun computeMetrics_stacksPagesWithGapAndComputesTotalHeight() {
    val pages = samplePages(3)
    val metrics = VerticalStripLayout.computeMetrics(pages, gapDp = 24f)
    assertEquals(3, metrics.size)
    assertEquals(0f, metrics[0].topYDp, 0.01f)
    assertEquals(1147f, metrics[1].topYDp, 0.01f)
    assertEquals(2294f, metrics[2].topYDp, 0.01f)
    assertEquals(3417f, VerticalStripLayout.totalHeightDp(metrics), 0.01f)
  }

  @Test
  fun visiblePageIndices_and_centerPageIndex_resolveCorrectly() {
    val metrics = VerticalStripLayout.computeMetrics(samplePages(10), gapDp = 24f)
    // Scroll to page 3..4 region
    val vis = VerticalStripLayout.visiblePageIndices(metrics, visibleTopWorldY = 3500f, visibleBottomWorldY = 4800f, bufferPages = 1)
    assertEquals(2..5, vis)
    assertEquals(3, VerticalStripLayout.centerPageIndex(metrics, viewportCenterWorldY = 4000f))
    assertEquals(0, VerticalStripLayout.findPageIndexAtY(metrics, -50f))
    assertEquals(9, VerticalStripLayout.findPageIndexAtY(metrics, 99999f))
  }

  @Test
  fun pageCameraFor_offsetsPanYByPageTop() {
    val stripCamera = CanvasCamera(zoom = 2f, panX = 10f, panY = -1000f)
    val pageCam = VerticalStripLayout.pageCameraFor(stripCamera, pageTopYDp = 1147f, density = 2f)
    // 1147 * 2 * 2 = 4588
    assertEquals(3588f, pageCam.panY, 0.01f)
    assertEquals(2f, pageCam.zoom, 0.001f)
  }
}
