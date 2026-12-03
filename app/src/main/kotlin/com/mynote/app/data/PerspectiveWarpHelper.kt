package com.mynote.app.data

import androidx.compose.ui.geometry.Offset
import androidx.ink.strokes.MutableStrokeInputBatch
import androidx.ink.strokes.Stroke
import androidx.ink.strokes.StrokeInput
import kotlin.math.abs

/**
 * G-10: Pure-Kotlin 2D Projective Homography solver for Freeform Perspective Warp / Skew / Distort.
 * Maps any 4 source corners (TL, TR, BR, BL) to arbitrary 4 destination corners via Gaussian elimination.
 */
object PerspectiveWarpHelper {

  /**
   * Computes a 3x3 row-major homography matrix mapping [src4] to [dst4].
   */
  fun computeHomography(src4: List<Offset>, dst4: List<Offset>): DoubleArray {
    require(src4.size == 4 && dst4.size == 4) { "Expected 4 source and 4 destination corners" }
    val a = Array(8) { DoubleArray(9) }
    for (i in 0 until 4) {
      val sx = src4[i].x.toDouble()
      val sy = src4[i].y.toDouble()
      val dx = dst4[i].x.toDouble()
      val dy = dst4[i].y.toDouble()
      val r1 = 2 * i
      a[r1][0] = sx; a[r1][1] = sy; a[r1][2] = 1.0
      a[r1][3] = 0.0; a[r1][4] = 0.0; a[r1][5] = 0.0
      a[r1][6] = -dx * sx; a[r1][7] = -dx * sy; a[r1][8] = dx

      val r2 = 2 * i + 1
      a[r2][0] = 0.0; a[r2][1] = 0.0; a[r2][2] = 0.0
      a[r2][3] = sx; a[r2][4] = sy; a[r2][5] = 1.0
      a[r2][6] = -dy * sx; a[r2][7] = -dy * sy; a[r2][8] = dy
    }

    // Gaussian elimination with partial pivoting
    for (col in 0 until 8) {
      var pivot = col
      for (row in col + 1 until 8) {
        if (abs(a[row][col]) > abs(a[pivot][col])) pivot = row
      }
      val tmp = a[col]; a[col] = a[pivot]; a[pivot] = tmp
      val denom = a[col][col]
      if (abs(denom) < 1e-10) {
        return doubleArrayOf(1.0, 0.0, 0.0, 0.0, 1.0, 0.0, 0.0, 0.0, 1.0)
      }
      for (j in col..8) a[col][j] /= denom
      for (row in 0 until 8) {
        if (row == col) continue
        val factor = a[row][col]
        for (j in col..8) a[row][j] -= factor * a[col][j]
      }
    }

    return doubleArrayOf(
      a[0][8], a[1][8], a[2][8],
      a[3][8], a[4][8], a[5][8],
      a[6][8], a[7][8], 1.0,
    )
  }

  fun transformPoint(h: DoubleArray, pt: Offset): Offset {
    val x = pt.x.toDouble()
    val y = pt.y.toDouble()
    val w = (h[6] * x + h[7] * y + h[8]).let { if (abs(it) < 1e-6) 1e-6 else it }
    val nx = (h[0] * x + h[1] * y + h[2]) / w
    val ny = (h[3] * x + h[4] * y + h[5]) / w
    return Offset(nx.toFloat(), ny.toFloat())
  }

  fun warpTimedStroke(timedStroke: TimedStroke, h: DoubleArray): TimedStroke {
    val src = timedStroke.stroke
    val inp = src.inputs
    if (inp.size <= 0) return timedStroke
    val reusable = StrokeInput()
    val batch = MutableStrokeInputBatch()
    for (i in 0 until inp.size) {
      inp.populate(i, reusable)
      val mapped = transformPoint(h, Offset(reusable.x, reusable.y))
      batch.add(
        type = reusable.toolType,
        x = mapped.x,
        y = mapped.y,
        elapsedTimeMillis = reusable.elapsedTimeMillis,
        strokeUnitLengthCm = reusable.strokeUnitLengthCm,
        pressure = reusable.pressure,
        tiltRadians = reusable.tiltRadians,
        orientationRadians = reusable.orientationRadians,
      )
    }
    return timedStroke.copy(stroke = Stroke(brush = src.brush, inputs = batch))
  }

  fun warpShape(shape: ShapeItem, h: DoubleArray): ShapeItem {
    val p1 = transformPoint(h, Offset(shape.x1, shape.y1))
    val p2 = transformPoint(h, Offset(shape.x2, shape.y2))
    return shape.copy(x1 = p1.x, y1 = p1.y, x2 = p2.x, y2 = p2.y)
  }
}
