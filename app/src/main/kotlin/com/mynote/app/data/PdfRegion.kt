package com.mynote.app.data

import kotlin.math.min
import kotlin.math.sqrt

internal data class PdfRegion(
  val left: Int, val top: Int, val width: Int, val height: Int,
  val fullWidth: Int, val fullHeight: Int, val pixelsWide: Int, val pixelsHigh: Int,
)

internal fun visiblePdfRegion(
  x: Int, y: Int, width: Int, height: Int, viewportWidth: Int, viewportHeight: Int,
  previewWidth: Int, budget: Int,
): PdfRegion? {
  if (width <= 0 || height <= 0 || viewportWidth <= 0 || viewportHeight <= 0 || budget <= 0) return null
  val left = maxOf(0, x)
  val top = maxOf(0, y)
  val w = minOf(x.toLong() + width, viewportWidth.toLong()) - left
  val h = minOf(y.toLong() + height, viewportHeight.toLong()) - top
  if (w <= 0 || h <= 0) return null
  val scale = min(1.0, min(4096.0 / maxOf(w, h), sqrt(budget.toDouble() / (w * h))))
  if (width * scale < previewWidth * 1.25) return null
  return PdfRegion(left, top, w.toInt(), h.toInt(), width, height,
    (w * scale).toInt().coerceAtLeast(1), (h * scale).toInt().coerceAtLeast(1))
}
