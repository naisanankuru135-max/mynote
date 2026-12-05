package com.mynote.app.data

import androidx.compose.ui.geometry.Offset
import androidx.ink.strokes.MutableStrokeInputBatch
import androidx.ink.strokes.Stroke
import androidx.ink.strokes.StrokeInput
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot

/**
 * G-05: Post-Stroke Editing Engine (Nudge Vector Deformer + Zero-Width Slice Tool).
 */
object StrokePostEditEngine {

  /**
   * Smoothly bends points of a polyline within [radiusDp] around [center] along [dragDelta]
   * using a raised-cosine kernel so curve continuity is preserved.
   */
  fun nudgePolyline(
    points: List<Offset>,
    center: Offset,
    dragDelta: Offset,
    radiusDp: Float,
  ): List<Offset> {
    if (points.size < 2 || radiusDp <= 1f || hypot(dragDelta.x, dragDelta.y) < 1e-4f) return points
    return points.map { pt ->
      val d = hypot(pt.x - center.x, pt.y - center.y)
      if (d >= radiusDp) {
        pt
      } else {
        val weight = 0.5f * (1f + cos(PI.toFloat() * d / radiusDp))
        Offset(pt.x + dragDelta.x * weight, pt.y + dragDelta.y * weight)
      }
    }
  }

  /**
   * Applies vector Nudge to [timedStroke], returning `null` if no point falls within [radiusDp].
   */
  fun nudgeTimedStroke(
    timedStroke: TimedStroke,
    center: Offset,
    dragDelta: Offset,
    radiusDp: Float,
  ): TimedStroke? {
    val src = timedStroke.stroke
    val n = src.inputs.size
    if (n < 2) return null

    var affected = false
    val inputs = Array(n) { idx -> StrokeInput().also { src.inputs.populate(idx, it) } }
    for (inp in inputs) {
      if (hypot(inp.x - center.x, inp.y - center.y) < radiusDp) {
        affected = true
        break
      }
    }
    if (!affected) return null

    val batch = MutableStrokeInputBatch()
    inputs.forEach { inp ->
      val d = hypot(inp.x - center.x, inp.y - center.y)
      val w = if (d < radiusDp) 0.5f * (1f + cos(PI.toFloat() * d / radiusDp)) else 0f
      batch.add(
        type = inp.toolType,
        x = inp.x + dragDelta.x * w,
        y = inp.y + dragDelta.y * w,
        elapsedTimeMillis = inp.elapsedTimeMillis,
        strokeUnitLengthCm = inp.strokeUnitLengthCm,
        pressure = inp.pressure,
        tiltRadians = inp.tiltRadians,
        orientationRadians = inp.orientationRadians,
      )
    }
    return timedStroke.copy(stroke = Stroke(brush = src.brush, inputs = batch))
  }

  /**
   * Computes intersection of two closed line segments `(a1-a2)` and `(b1-b2)`.
   */
  fun segmentIntersect(a1: Offset, a2: Offset, b1: Offset, b2: Offset): Offset? {
    val dx1 = a2.x - a1.x
    val dy1 = a2.y - a1.y
    val dx2 = b2.x - b1.x
    val dy2 = b2.y - b1.y
    val denom = dx1 * dy2 - dy1 * dx2
    if (abs(denom) < 1e-5f) return null
    val t = ((b1.x - a1.x) * dy2 - (b1.y - a1.y) * dx2) / denom
    val u = ((b1.x - a1.x) * dy1 - (b1.y - a1.y) * dx1) / denom
    if (t !in 0f..1f || u !in 0f..1f) return null
    return Offset(a1.x + t * dx1, a1.y + t * dy1)
  }

  /**
   * Zero-width vector slice: splits [points] cleanly at exact segment intersections with `(segA -> segB)`,
   * leaving zero physical gap (both sub-polylines share the exact cut point!).
   * Returns `null` if the blade segment does not cross the polyline.
   */
  fun slicePolylineBySegment(
    points: List<Offset>,
    segA: Offset,
    segB: Offset,
  ): List<List<Offset>>? {
    if (points.size < 2) return null
    var anyCut = false
    val result = mutableListOf<List<Offset>>()
    var current = mutableListOf(points.first())

    for (i in 1 until points.size) {
      val prev = points[i - 1]
      val next = points[i]
      val cut = segmentIntersect(prev, next, segA, segB)
      if (cut != null) {
        anyCut = true
        if (hypot(cut.x - current.last().x, cut.y - current.last().y) > 0.05f) {
          current.add(cut)
        }
        if (current.size >= 2) result += current
        current = mutableListOf(cut)
        if (hypot(next.x - cut.x, next.y - cut.y) > 0.05f) {
          current.add(next)
        }
      } else {
        current.add(next)
      }
    }
    if (current.size >= 2) result += current
    return if (!anyCut) null else result
  }

  /**
   * Zero-width slice on [TimedStroke]. Splits the stroke into independently selectable sub-strokes
   * with no removed pixels.
   */
  fun sliceTimedStrokeBySegment(
    timedStroke: TimedStroke,
    segA: Offset,
    segB: Offset,
  ): List<TimedStroke>? {
    val src = timedStroke.stroke
    val n = src.inputs.size
    if (n < 2) return null

    val rawInputs = Array(n) { idx -> StrokeInput().also { src.inputs.populate(idx, it) } }
    val pts = rawInputs.map { Offset(it.x, it.y) }
    val splitPolys = slicePolylineBySegment(pts, segA, segB) ?: return null
    if (splitPolys.isEmpty()) return null

    val firstT = rawInputs.first().elapsedTimeMillis
    val span = (rawInputs.last().elapsedTimeMillis - firstT).coerceAtLeast(1L)

    fun nearestInput(pt: Offset): StrokeInput {
      var best = rawInputs[0]
      var bestD = Float.POSITIVE_INFINITY
      for (inp in rawInputs) {
        val dx = inp.x - pt.x
        val dy = inp.y - pt.y
        val d2 = dx * dx + dy * dy
        if (d2 < bestD) {
          bestD = d2
          best = inp
        }
      }
      return best
    }

    return splitPolys.map { subPts ->
      val batch = MutableStrokeInputBatch()
      subPts.forEachIndexed { idx, p ->
        val tmpl = nearestInput(p)
        val elapsed = if (subPts.size > 1) (idx.toFloat() / subPts.lastIndex * span).toLong() else 0L
        batch.add(
          type = tmpl.toolType,
          x = p.x,
          y = p.y,
          elapsedTimeMillis = elapsed,
          strokeUnitLengthCm = tmpl.strokeUnitLengthCm,
          pressure = tmpl.pressure,
          tiltRadians = tmpl.tiltRadians,
          orientationRadians = tmpl.orientationRadians,
        )
      }
      timedStroke.copy(stroke = Stroke(brush = src.brush, inputs = batch))
    }
  }
}
