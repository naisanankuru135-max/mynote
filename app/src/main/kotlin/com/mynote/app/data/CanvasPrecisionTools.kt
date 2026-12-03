package com.mynote.app.data

import androidx.compose.ui.geometry.Offset
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/**
 * G-14 & G-17: Precision CAD Magnetic Snap Engine (endpoints, midpoints, corners, intersections)
 * and Closed-Region Area-aware Fill helper.
 */
enum class SnapTargetKind(val label: String) {
  ENDPOINT("端点"),
  MIDPOINT("中点"),
  CORNER("角"),
  INTERSECTION("交点"),
}

data class SnapTargetResult(
  val point: Offset,
  val kind: SnapTargetKind,
)

object CanvasSnapEngine {

  private data class Segment(val a: Offset, val b: Offset)

  fun findBestSnap(
    cursorDp: Offset,
    shapes: List<ShapeItem>,
    strokes: List<TimedStroke> = emptyList(),
    snapRadiusDp: Float = 18f,
  ): SnapTargetResult? {
    val segments = mutableListOf<Segment>()
    val candidates = mutableListOf<SnapTargetResult>()

    shapes.forEach { s ->
      val p1 = Offset(s.x1, s.y1)
      val p2 = Offset(s.x2, s.y2)
      val mid = Offset((s.x1 + s.x2) / 2f, (s.y1 + s.y2) / 2f)
      when (s.type) {
        ShapeType.LINE, ShapeType.ARROW, ShapeType.DOUBLE_ARROW -> {
          candidates += SnapTargetResult(p1, SnapTargetKind.ENDPOINT)
          candidates += SnapTargetResult(p2, SnapTargetKind.ENDPOINT)
          candidates += SnapTargetResult(mid, SnapTargetKind.MIDPOINT)
          segments += Segment(p1, p2)
        }
        else -> {
          val tl = Offset(min(s.x1, s.x2), min(s.y1, s.y2))
          val tr = Offset(max(s.x1, s.x2), min(s.y1, s.y2))
          val br = Offset(max(s.x1, s.x2), max(s.y1, s.y2))
          val bl = Offset(min(s.x1, s.x2), max(s.y1, s.y2))
          candidates += SnapTargetResult(tl, SnapTargetKind.CORNER)
          candidates += SnapTargetResult(tr, SnapTargetKind.CORNER)
          candidates += SnapTargetResult(br, SnapTargetKind.CORNER)
          candidates += SnapTargetResult(bl, SnapTargetKind.CORNER)
          candidates += SnapTargetResult(mid, SnapTargetKind.MIDPOINT)
          segments += Segment(tl, tr)
          segments += Segment(tr, br)
          segments += Segment(br, bl)
          segments += Segment(bl, tl)
        }
      }
    }

    strokes.forEach { ts ->
      val pts = ShapeRecognizer.extractPoints(ts.stroke)
      if (pts.size >= 2) {
        candidates += SnapTargetResult(pts.first(), SnapTargetKind.ENDPOINT)
        candidates += SnapTargetResult(pts.last(), SnapTargetKind.ENDPOINT)
        candidates += SnapTargetResult(pts[pts.size / 2], SnapTargetKind.MIDPOINT)
        segments += Segment(pts.first(), pts.last())
      }
    }

    // Segment intersections (limited to first 60 segments for O(N^2) smoothness)
    val segSlice = segments.take(60)
    for (i in segSlice.indices) {
      for (j in (i + 1) until segSlice.size) {
        segmentIntersection(segSlice[i].a, segSlice[i].b, segSlice[j].a, segSlice[j].b)?.let { inter ->
          candidates += SnapTargetResult(inter, SnapTargetKind.INTERSECTION)
        }
      }
    }

    return candidates
      .map { it to hypot(it.point.x - cursorDp.x, it.point.y - cursorDp.y) }
      .filter { it.second <= snapRadiusDp }
      .minByOrNull { it.second }
      ?.first
  }

  fun segmentIntersection(p1: Offset, p2: Offset, p3: Offset, p4: Offset): Offset? {
    val x1 = p1.x; val y1 = p1.y; val x2 = p2.x; val y2 = p2.y
    val x3 = p3.x; val y3 = p3.y; val x4 = p4.x; val y4 = p4.y
    val denom = (x1 - x2) * (y3 - y4) - (y1 - y2) * (x3 - x4)
    if (abs(denom) < 1e-4f) return null
    val t = ((x1 - x3) * (y3 - y4) - (y1 - y3) * (x3 - x4)) / denom
    val u = -((x1 - x2) * (y1 - y3) - (y1 - y2) * (x1 - x3)) / denom
    if (t !in 0f..1f || u !in 0f..1f) return null
    return Offset(x1 + t * (x2 - x1), y1 + t * (y2 - y1))
  }
}

object ClosedRegionFiller {

  /**
   * Computes polygon area in dp^2 using the Shoelace formula.
   */
  fun computePolygonAreaDpSq(points: List<NormalizedPoint>): Float {
    if (points.size < 3) return 0f
    var sum = 0.0
    for (i in points.indices) {
      val curr = points[i]
      val next = points[(i + 1) % points.size]
      sum += curr.x.toDouble() * next.y.toDouble() - next.x.toDouble() * curr.y.toDouble()
    }
    return abs(sum / 2.0).toFloat()
  }

  /**
   * Converts dp^2 to cm^2 using the page's grid spacing (default 28dp = 0.5cm -> 56dp = 1cm).
   */
  fun dpSqToCm2(areaDpSq: Float, gridSpacingDp: Float = 28f): Float {
    val dpPerCm = (gridSpacingDp * 2f).coerceAtLeast(20f)
    return (areaDpSq / (dpPerCm * dpPerCm)).coerceAtLeast(0f)
  }

  fun pointInPolygon(x: Float, y: Float, poly: List<NormalizedPoint>): Boolean {
    if (poly.size < 3) return false
    var inside = false
    var j = poly.lastIndex
    for (i in poly.indices) {
      val xi = poly[i].x; val yi = poly[i].y
      val xj = poly[j].x; val yj = poly[j].y
      val intersect = ((yi > y) != (yj > y)) &&
        (x < (xj - xi) * (y - yi) / ((yj - yi).takeIf { abs(it) > 1e-6f } ?: 1e-6f) + xi)
      if (intersect) inside = !inside
      j = i
    }
    return inside
  }

  /**
   * Finds the smallest closed shape or near-closed stroke contour enclosing [tapWorldDp],
   * returning a [ClosedFillRegion] with computed `cm^2` area.
   */
  fun buildFillRegionAtPoint(
    tapWorldDp: Offset,
    shapes: List<ShapeItem>,
    strokes: List<TimedStroke>,
    fillColorHex: Long,
    gridSpacingDp: Float = 28f,
  ): ClosedFillRegion? {
    // 1. Check closed ink contours first (most specific user-drawn boundary)
    val matchingStrokePolys = strokes.mapNotNull { ts ->
      val pts = ShapeRecognizer.extractPoints(ts.stroke)
      if (pts.size < 8) return@mapNotNull null
      val closeDist = hypot(pts.first().x - pts.last().x, pts.first().y - pts.last().y)
      val minX = pts.minOf { it.x }; val maxX = pts.maxOf { it.x }
      val minY = pts.minOf { it.y }; val maxY = pts.maxOf { it.y }
      val diag = hypot(maxX - minX, maxY - minY)
      if (diag < 20f || closeDist > maxOf(42f, diag * 0.35f)) return@mapNotNull null
      val step = (pts.size / 48).coerceAtLeast(1)
      val poly = pts.filterIndexed { idx, _ -> idx % step == 0 }.map { NormalizedPoint(it.x, it.y) }
      if (!pointInPolygon(tapWorldDp.x, tapWorldDp.y, poly)) return@mapNotNull null
      val areaDpSq = computePolygonAreaDpSq(poly)
      poly to areaDpSq
    }.minByOrNull { it.second }

    if (matchingStrokePolys != null) {
      val cm2 = dpSqToCm2(matchingStrokePolys.second, gridSpacingDp)
      return ClosedFillRegion(
        points = matchingStrokePolys.first,
        fillColorHex = (fillColorHex and 0x00FFFFFFL) or 0x55000000L,
        areaCm2 = cm2,
      )
    }

    // 2. Fall back to bounding polygon of matching closed ShapeItem
    val matchingShape = shapes.lastOrNull { s ->
      val left = min(s.x1, s.x2); val right = max(s.x1, s.x2)
      val top = min(s.y1, s.y2); val bottom = max(s.y1, s.y2)
      tapWorldDp.x in left..right && tapWorldDp.y in top..bottom
    } ?: return null

    val left = min(matchingShape.x1, matchingShape.x2)
    val right = max(matchingShape.x1, matchingShape.x2)
    val top = min(matchingShape.y1, matchingShape.y2)
    val bottom = max(matchingShape.y1, matchingShape.y2)
    val poly = listOf(
      NormalizedPoint(left, top),
      NormalizedPoint(right, top),
      NormalizedPoint(right, bottom),
      NormalizedPoint(left, bottom),
    )
    val cm2 = dpSqToCm2(computePolygonAreaDpSq(poly), gridSpacingDp)
    return ClosedFillRegion(
      points = poly,
      fillColorHex = (fillColorHex and 0x00FFFFFFL) or 0x55000000L,
      areaCm2 = cm2,
    )
  }
}
