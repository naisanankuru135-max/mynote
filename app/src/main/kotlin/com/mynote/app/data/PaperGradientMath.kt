package com.mynote.app.data

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

data class GradientEndpoints(
  val startX: Float,
  val startY: Float,
  val endX: Float,
  val endY: Float,
)

/**
 * Computes matching linear gradient start/end coordinates inside `[left..left+width, top..top+height]`
 * for a given angle in degrees (`0°` left->right, `90°` top->bottom, `135°` top-left->bottom-right).
 */
object PaperGradientMath {

  fun endpoints(
    angleDeg: Float,
    left: Float,
    top: Float,
    width: Float,
    height: Float,
  ): GradientEndpoints {
    val rad = Math.toRadians(angleDeg.toDouble())
    val dx = cos(rad).toFloat()
    val dy = sin(rad).toFloat()
    val halfW = width * 0.5f
    val halfH = height * 0.5f
    val cx = left + halfW
    val cy = top + halfH
    val extentLen = abs(dx) * halfW + abs(dy) * halfH
    val extentX = dx * extentLen
    val extentY = dy * extentLen
    return GradientEndpoints(
      startX = cx - extentX,
      startY = cy - extentY,
      endX = cx + extentX,
      endY = cy + extentY,
    )
  }
}
