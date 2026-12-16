package com.mynote.app.data

internal const val MIB = 1024 * 1024
internal fun displayCacheBytes(heap: Long = Runtime.getRuntime().maxMemory()): Int =
  (heap / 16).coerceIn(2L * MIB, 24L * MIB).toInt()

// Share at most a quarter of the heap between the displayed PDF pages.
// Reserve a slot for the page being rendered while the previous one is still drawn.
internal fun previewPixelBudget(count: Int, heap: Long = Runtime.getRuntime().maxMemory()): Int =
  (heap / 16 / (count.coerceAtLeast(1).toLong() + 1)).coerceIn(128L * 1024, 3L * MIB).toInt()

internal fun displayPageIds(pages: List<PageMeta>, index: Int, layout: PageLayoutMode, strip: IntRange): Set<String> {
  val range = when (layout) {
    PageLayoutMode.SINGLE -> index..index
    PageLayoutMode.TWO_PAGE_SPREAD -> index..index + 1
    PageLayoutMode.VERTICAL_CONTINUOUS, PageLayoutMode.HORIZONTAL_CONTINUOUS -> strip
    PageLayoutMode.FOUR_PAGE_GRID -> (index / 4 * 4).let { it..it + 3 }
  }
  return range.mapNotNullTo(mutableSetOf()) { pages.getOrNull(it)?.id }.apply {
    pages.getOrNull(index)?.let { add(it.id) }
  }
}
