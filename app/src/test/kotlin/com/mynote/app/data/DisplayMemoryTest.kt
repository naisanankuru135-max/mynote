package com.mynote.app.data

import org.junit.Assert.*
import org.junit.Test

class DisplayMemoryTest {
  private val pages = List(1000) { PageMeta(id = it.toString()) }

  @Test fun longNotebookDoesNotAccumulateVisitedPages() {
    for (layout in PageLayoutMode.entries) {
      var cache = emptySet<String>()
      for (index in pages.indices) {
        val keep = displayPageIds(pages, index, layout, index - 1..index + 1)
        cache = (cache + index.toString()).intersect(keep)
        assertTrue(index.toString() in cache)
        assertTrue(keep.size <= 4)
        if (layout == PageLayoutMode.SINGLE) assertEquals(1, cache.size)
      }
    }
  }

  @Test fun keepVisiblePagesAndActiveEditsEvenWhenZoomedOut() {
    assertEquals(setOf("8", "9", "10", "11"), displayPageIds(pages, 10, PageLayoutMode.FOUR_PAGE_GRID, 0..0))
    assertEquals(setOf("999"), displayPageIds(pages, 999, PageLayoutMode.TWO_PAGE_SPREAD, 0..0))
    val strip = displayPageIds(pages, 2, PageLayoutMode.VERTICAL_CONTINUOUS, 9..20)
    assertEquals(13, strip.size)
    assertTrue("2" in strip && "20" in strip)
  }

  @Test fun smallHeapAndMultiplePagesUseSmallerPreviews() {
    for (count in listOf(1, 2, 3, 4, 10, 20)) {
      val heap = 96L * MIB
      val budget = previewPixelBudget(count, heap)
      val (w, h) = pdfPreviewDimensions(595, 842, 1440, budget)
      assertTrue(w > 0 && h > 0 && w * h <= budget)
      assertTrue(w.toLong() * h * 4 * (count + 1) <= heap / 4)
    }
    assertEquals(6 * MIB, displayCacheBytes(96L * MIB))
    assertEquals(1440, pdfPreviewDimensions(595, 842, 1440, previewPixelBudget(3, 512L * MIB)).first)
  }
}
