package com.mynote.app.ui.editor

import com.mynote.app.data.PageLayoutMode
import com.mynote.app.data.PageMeta

internal fun PageLayoutMode.pageLabel(index: Int, count: Int): String {
  val last = (index + pageStep).coerceAtMost(count)
  val range = if (last > index + 1) "${index + 1}–$last" else "${index + 1}"
  return "$range / $count  ▾"
}

// The two local canvases share a scale and a top edge. Keep the spine at
// the inner edge of each pane, including when the pages have different sizes.
internal fun spreadCamera(
  width: Float, height: Float, density: Float, left: PageMeta, right: PageMeta?, rightPane: Boolean,
): CanvasCamera {
  val widest = maxOf(left.totalWidthDp, right?.totalWidthDp ?: 0f)
  val tallest = maxOf(left.totalHeightDp, right?.totalHeightDp ?: 0f)
  val margin = minOf(76f * density, height * 0.18f)
  val scale = minOf((width - 4f * density) / widest, (height - 2 * margin) / tallest)
    .coerceIn(CanvasCamera.MIN_ZOOM * density, CanvasCamera.MAX_ZOOM * density)
  return CanvasCamera(zoom = scale / density, panX = if (rightPane) 0f else width - left.totalWidthDp * scale,
    panY = (height - tallest * scale) / 2f)
}
