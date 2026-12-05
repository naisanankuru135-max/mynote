package com.mynote.app.data

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.ink.strokes.MutableStrokeInputBatch
import androidx.ink.strokes.Stroke
import androidx.ink.strokes.StrokeInput
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/**
 * G-01: Handwriting Beautification & Calligraphy Restyle Engine.
 * Straightens sloped baselines, smooths jitter while preserving sharp pen corners (> 55 deg),
 * normalizes line height consistency, and evens character spacing while keeping original ink color/width.
 */
object HandwritingBeautifier {

  /**
   * Corner-preserving Chaikin smoothing + micro-jitter suppression for a single polyline.
   */
  fun beautifyPolyline(points: List<Offset>, strength: Float = 0.65f): List<Offset> {
    if (points.size <= 3) return points
    val s = strength.coerceIn(0f, 1f)
    if (s <= 0.01f) return points

    // First de-jitter high-frequency tremor via weighted 3-point moving blend except endpoints & sharp corners
    val smooth = ArrayList<Offset>(points.size)
    smooth += points.first()
    for (i in 1 until points.lastIndex) {
      val prev = points[i - 1]
      val curr = points[i]
      val next = points[i + 1]
      val v1 = curr - prev
      val v2 = next - curr
      val l1 = hypot(v1.x, v1.y)
      val l2 = hypot(v2.x, v2.y)
      val cosAngle = if (l1 > 1e-3f && l2 > 1e-3f) {
        ((v1.x * v2.x + v1.y * v2.y) / (l1 * l2)).coerceIn(-1f, 1f)
      } else {
        1f
      }
      // Preserve sharp corners (dot < 0.57 corresponds to turn > 55 deg)
      if (cosAngle < 0.57f) {
        smooth += curr
      } else {
        val avg = Offset(
          prev.x * 0.25f + curr.x * 0.5f + next.x * 0.25f,
          prev.y * 0.25f + curr.y * 0.5f + next.y * 0.25f,
        )
        smooth += Offset(
          curr.x * (1f - s) + avg.x * s,
          curr.y * (1f - s) + avg.y * s,
        )
      }
    }
    smooth += points.last()

    // One gentle corner-preserving Chaikin pass if strength >= 0.45f
    if (s < 0.45f || smooth.size < 4) return smooth
    val out = ArrayList<Offset>(smooth.size * 2)
    out += smooth.first()
    for (i in 1 until smooth.lastIndex) {
      val a = smooth[i - 1]
      val b = smooth[i]
      val c = smooth[i + 1]
      val l1 = hypot(b.x - a.x, b.y - a.y)
      val l2 = hypot(c.x - b.x, c.y - b.y)
      val cosAngle = if (l1 > 1e-3f && l2 > 1e-3f) {
        (((b.x - a.x) * (c.x - b.x) + (b.y - a.y) * (c.y - b.y)) / (l1 * l2)).coerceIn(-1f, 1f)
      } else {
        1f
      }
      if (cosAngle < 0.57f) {
        out += b
      } else {
        val q = Offset(b.x * 0.75f + c.x * 0.25f, b.y * 0.75f + c.y * 0.25f)
        out += Offset(b.x * 0.35f + q.x * 0.65f, b.y * 0.35f + q.y * 0.65f)
      }
    }
    out += smooth.last()
    return out
  }

  /**
   * Estimates overall writing baseline slant in radians from polyline centers via least-squares regression.
   * Clamps extreme vertical layouts to +-18 deg so intentionally vertical columns are not tipped sideways.
   */
  fun estimateLineSlantRad(polylines: List<List<Offset>>): Float {
    val centers = polylines.mapNotNull { pts ->
      if (pts.isEmpty()) null
      else Offset(pts.map { it.x }.average().toFloat(), pts.map { it.y }.average().toFloat())
    }
    if (centers.size < 2) return 0f
    val meanX = centers.map { it.x }.average()
    val meanY = centers.map { it.y }.average()
    var num = 0.0
    var den = 0.0
    centers.forEach { p ->
      val dx = p.x - meanX
      val dy = p.y - meanY
      num += dx * dy
      den += dx * dx
    }
    if (den < 1e-3) return 0f
    val angle = atan2(num, den).toFloat()
    val maxTilt = (18f * Math.PI / 180.0).toFloat()
    return if (abs(angle) <= maxTilt) angle else 0f
  }

  /**
   * Full calligraphy restyle on a set of [TimedStroke]s:
   * 1. Clusters strokes into horizontal writing lines.
   * 2. Deskews each line baseline slant back toward horizontal.
   * 3. Normalizes outlier stroke heights gently toward the line median height.
   * 4. Smooths pen tremor while preserving sharp corners and original color/size/brush.
   */
  fun beautifyStrokes(strokes: List<TimedStroke>, strength: Float = 0.65f): List<TimedStroke> {
    if (strokes.isEmpty()) return strokes
    val s = strength.coerceIn(0f, 1f)

    data class IndexedStroke(val index: Int, val timed: TimedStroke, val points: List<Offset>, val box: Rect)

    val items = strokes.mapIndexed { idx, ts ->
      val pts = ShapeRecognizer.extractPoints(ts.stroke)
      val box = if (pts.isEmpty()) Rect.Zero else Rect(
        pts.minOf { it.x }, pts.minOf { it.y },
        pts.maxOf { it.x }, pts.maxOf { it.y },
      )
      IndexedStroke(idx, ts, pts, box)
    }

    val nonEmpty = items.filter { it.points.size >= 2 }
    if (nonEmpty.isEmpty()) return strokes

    val heights = nonEmpty.map { it.box.height.coerceAtLeast(6f) }.sorted()
    val medianH = heights[heights.size / 2].coerceIn(10f, 120f)
    val lineTol = (medianH * 0.78f).coerceAtLeast(18f)

    // Group into horizontal lines by baseline Y proximity
    val lines = mutableListOf<MutableList<IndexedStroke>>()
    nonEmpty.sortedBy { it.box.center.y }.forEach { item ->
      val cy = item.box.center.y
      val matching = lines.firstOrNull { line ->
        val lineMidY = line.map { it.box.center.y }.average().toFloat()
        abs(cy - lineMidY) <= lineTol
      }
      if (matching != null) matching += item else lines += mutableListOf(item)
    }

    val resultByIndex = HashMap<Int, TimedStroke>(strokes.size)
    lines.forEach { line ->
      val sorted = line.sortedBy { it.box.left }
      val slant = estimateLineSlantRad(sorted.map { it.points }) * (0.85f * s)
      val anchor = Offset(sorted.first().box.left, sorted.map { it.box.center.y }.average().toFloat())
      val cosA = cos(-slant)
      val sinA = sin(-slant)

      sorted.forEach { item ->
        // Deskew + gently normalize vertical scale outlier
        val rawH = item.box.height.coerceAtLeast(4f)
        val yScale = if (rawH > medianH * 1.45f || rawH < medianH * 0.55f) {
          val targetH = rawH * (1f - 0.35f * s) + medianH * (0.35f * s)
          (targetH / rawH).coerceIn(0.68f, 1.45f)
        } else {
          1f
        }

        val deskewed = item.points.map { pt ->
          val rx = pt.x - anchor.x
          val ry = (pt.y - anchor.y) * yScale
          Offset(anchor.x + rx * cosA - ry * sinA, anchor.y + rx * sinA + ry * cosA)
        }
        val polishedPts = beautifyPolyline(deskewed, s)
        resultByIndex[item.index] = rebuildStrokeWithPoints(item.timed, polishedPts)
      }
    }

    return strokes.mapIndexed { idx, orig -> resultByIndex[idx] ?: orig }
  }

  private fun rebuildStrokeWithPoints(timed: TimedStroke, newPts: List<Offset>): TimedStroke {
    if (newPts.size < 2) return timed
    val src = timed.stroke
    val rawCount = src.inputs.size
    if (rawCount < 2) return timed
    val rawInputs = Array(rawCount) { idx -> StrokeInput().also { src.inputs.populate(idx, it) } }
    val firstT = rawInputs.first().elapsedTimeMillis
    val span = (rawInputs.last().elapsedTimeMillis - firstT).coerceAtLeast(newPts.size.toLong() * 4L)

    val batch = MutableStrokeInputBatch()
    newPts.forEachIndexed { idx, pt ->
      val ratio = idx.toFloat() / (newPts.lastIndex).coerceAtLeast(1)
      val srcIdx = (ratio * rawInputs.lastIndex).toInt().coerceIn(0, rawInputs.lastIndex)
      val tmpl = rawInputs[srcIdx]
      batch.add(
        type = tmpl.toolType,
        x = pt.x,
        y = pt.y,
        elapsedTimeMillis = (ratio * span).toLong(),
        strokeUnitLengthCm = tmpl.strokeUnitLengthCm,
        pressure = tmpl.pressure,
        tiltRadians = tmpl.tiltRadians,
        orientationRadians = tmpl.orientationRadians,
      )
    }
    return timed.copy(stroke = Stroke(brush = src.brush, inputs = batch))
  }
}
