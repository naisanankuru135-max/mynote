package com.mynote.app.data

import androidx.compose.ui.graphics.Color
import androidx.ink.brush.compose.composeColor
import androidx.ink.brush.compose.copyWithComposeColor
import androidx.ink.strokes.MutableStrokeInputBatch
import androidx.ink.strokes.Stroke
import androidx.ink.strokes.StrokeInput

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Pure vector geometry transformations for [TimedStroke] and [PageObjects]:
 * - Translating & scaling lasso-selected strokes
 * - Recoloring strokes
 * - Translating all strokes & objects when page margins change
 * - Shifting strokes & objects below a horizontal line for "Insert Vertical Space"
 */
object StrokeTransform {

  /**
   * Returns a new [TimedStroke] scaled and/or rotated around ([pivotX], [pivotY]), then translated by ([dx], [dy]).
   */
  fun transform(
    timedStroke: TimedStroke,
    dx: Float,
    dy: Float,
    scaleFactor: Float = 1f,
    pivotX: Float = 0f,
    pivotY: Float = 0f,
    rotationRad: Float = 0f,
  ): TimedStroke {
    val src = timedStroke.stroke
    val batch = MutableStrokeInputBatch()
    val reusable = StrokeInput()
    val cosR = if (rotationRad != 0f) cos(rotationRad) else 1f
    val sinR = if (rotationRad != 0f) sin(rotationRad) else 0f
    for (i in 0 until src.inputs.size) {
      src.inputs.populate(i, reusable)
      val sx = (reusable.x - pivotX) * scaleFactor
      val sy = (reusable.y - pivotY) * scaleFactor
      val rx = sx * cosR - sy * sinR
      val ry = sx * sinR + sy * cosR
      val nx = pivotX + rx + dx
      val ny = pivotY + ry + dy
      batch.add(
        type = reusable.toolType,
        x = nx,
        y = ny,
        elapsedTimeMillis = reusable.elapsedTimeMillis,
        strokeUnitLengthCm = reusable.strokeUnitLengthCm,
        pressure = reusable.pressure,
        tiltRadians = reusable.tiltRadians,
        orientationRadians = reusable.orientationRadians,
      )
    }
    val nextBrush = if (scaleFactor != 1f) {
      val nextSize = (src.brush.size * scaleFactor).coerceIn(0.5f, 64f)
      val nextEpsilon = src.brush.epsilon.coerceIn(0.01f, nextSize)
      src.brush.copy(size = nextSize, epsilon = nextEpsilon)
    } else {
      src.brush
    }
    return timedStroke.copy(
      stroke = Stroke(brush = nextBrush, inputs = batch),
    )
  }

  /**
   * Ray-Casting point-in-polygon hit check for accurate lasso selection (`R2-10`).
   */
  fun isPointInPolygon(
    x: Float,
    y: Float,
    polygon: List<Pair<Float, Float>>,
  ): Boolean {
    if (polygon.size < 3) return false
    var inside = false
    var j = polygon.lastIndex
    for (i in polygon.indices) {
      val (xi, yi) = polygon[i]
      val (xj, yj) = polygon[j]
      val crosses = (yi > y) != (yj > y)
      if (crosses) {
        val intersectX = (xj - xi) * (y - yi) / ((yj - yi).let { if (abs(it) < 1e-6f) 1e-6f else it }) + xi
        if (x < intersectX) {
          inside = !inside
        }
      }
      j = i
    }
    return inside
  }

  /**
   * Automatically snaps connector endpoints (`isConnector && (fromShapeId != null || toShapeId != null)`)
   * onto the perimeter edges of their connected shapes (`R4-01`).
   */
  fun syncConnectorEndpoints(shapes: List<ShapeItem>): List<ShapeItem> {
    if (shapes.none { it.isConnector && (it.fromShapeId != null || it.toShapeId != null) }) return shapes
    val byId = shapes.associateBy { it.id }

    fun shapeEdgeToward(shape: ShapeItem, targetX: Float, targetY: Float): Pair<Float, Float> {
      val l = minOf(shape.x1, shape.x2)
      val r = maxOf(shape.x1, shape.x2)
      val t = minOf(shape.y1, shape.y2)
      val b = maxOf(shape.y1, shape.y2)
      val cx = (l + r) * 0.5f
      val cy = (t + b) * 0.5f
      val hw = ((r - l) * 0.5f).coerceAtLeast(4f)
      val hh = ((b - t) * 0.5f).coerceAtLeast(4f)
      val dx = targetX - cx
      val dy = targetY - cy
      if (hypot(dx, dy) < 1e-3f) return cx to cy
      val scale = 1f / maxOf(abs(dx) / hw, abs(dy) / hh).coerceAtLeast(1e-4f)
      return (cx + dx * scale) to (cy + dy * scale)
    }

    return shapes.map { s ->
      if (!s.isConnector) return@map s
      val fromS = s.fromShapeId?.let { byId[it] }
      val toS = s.toShapeId?.let { byId[it] }
      if (fromS == null && toS == null) return@map s

      val fromCenter = fromS?.let { ((it.x1 + it.x2) * 0.5f) to ((it.y1 + it.y2) * 0.5f) }
      val toCenter = toS?.let { ((it.x1 + it.x2) * 0.5f) to ((it.y1 + it.y2) * 0.5f) }
      val (newX1, newY1) = if (fromS != null) {
        shapeEdgeToward(fromS, toCenter?.first ?: s.x2, toCenter?.second ?: s.y2)
      } else {
        s.x1 to s.y1
      }
      val (newX2, newY2) = if (toS != null) {
        shapeEdgeToward(toS, fromCenter?.first ?: s.x1, fromCenter?.second ?: s.y1)
      } else {
        s.x2 to s.y2
      }
      s.copy(x1 = newX1, y1 = newY1, x2 = newX2, y2 = newY2)
    }
  }

  /**
   * Translates all strokes in [strokes] by ([dxDp], [dyDp]), e.g. when expanding/trimming page margins.
   */
  fun translateStrokes(
    strokes: List<TimedStroke>,
    dxDp: Float,
    dyDp: Float,
  ): List<TimedStroke> {
    if (dxDp == 0f && dyDp == 0f) return strokes
    return strokes.map { transform(it, dx = dxDp, dy = dyDp) }
  }

  /**
   * Translates all structured [PageObjects] by ([dxDp], [dyDp]), e.g. when expanding/trimming page margins.
   */
  fun translateObjects(
    objects: PageObjects,
    dxDp: Float,
    dyDp: Float,
  ): PageObjects {
    if (dxDp == 0f && dyDp == 0f) return objects
    return PageObjects(
      shapes = objects.shapes.map { s ->
        s.copy(x1 = s.x1 + dxDp, y1 = s.y1 + dyDp, x2 = s.x2 + dxDp, y2 = s.y2 + dyDp)
      },
      tapes = objects.tapes.map { t ->
        t.copy(x = t.x + dxDp, y = t.y + dyDp)
      },
      textBoxes = objects.textBoxes.map { tb ->
        tb.copy(x = tb.x + dxDp, y = tb.y + dyDp)
      },
      stickyNotes = objects.stickyNotes.map { sn ->
        sn.copy(x = sn.x + dxDp, y = sn.y + dyDp)
      },
      tables = objects.tables.map { tbl ->
        tbl.copy(x = tbl.x + dxDp, y = tbl.y + dyDp)
      },
      images = objects.images.map { img ->
        img.copy(x = img.x + dxDp, y = img.y + dyDp)
      },
      pdfTextEdits = objects.pdfTextEdits,
      backgroundDecors = objects.backgroundDecors,
    )
  }

  /**
   * Shifts all strokes whose bounding box starts at or below [splitYDp] vertically by [deltaYDp].
   */
  fun shiftStrokesBelowY(
    strokes: List<TimedStroke>,
    splitYDp: Float,
    deltaYDp: Float,
  ): List<TimedStroke> {
    if (deltaYDp == 0f) return strokes
    return strokes.map { item ->
      val box = item.stroke.shape.computeBoundingBox()
      if (box != null && box.yMin >= splitYDp) {
        transform(item, dx = 0f, dy = deltaYDp)
      } else {
        item
      }
    }
  }

  /**
   * Shifts all structured [PageObjects] positioned at or below [splitYDp] vertically by [deltaYDp].
   */
  fun shiftObjectsBelowY(
    objects: PageObjects,
    splitYDp: Float,
    deltaYDp: Float,
  ): PageObjects {
    if (deltaYDp == 0f) return objects
    return PageObjects(
      shapes = objects.shapes.map { s ->
        if (minOf(s.y1, s.y2) >= splitYDp) s.copy(y1 = s.y1 + deltaYDp, y2 = s.y2 + deltaYDp) else s
      },
      tapes = objects.tapes.map { t ->
        if (t.y >= splitYDp) t.copy(y = t.y + deltaYDp) else t
      },
      textBoxes = objects.textBoxes.map { tb ->
        if (tb.y >= splitYDp) tb.copy(y = tb.y + deltaYDp) else tb
      },
      stickyNotes = objects.stickyNotes.map { sn ->
        if (sn.y >= splitYDp) sn.copy(y = sn.y + deltaYDp) else sn
      },
      tables = objects.tables.map { tbl ->
        if (tbl.y >= splitYDp) tbl.copy(y = tbl.y + deltaYDp) else tbl
      },
      images = objects.images.map { img ->
        if (img.y >= splitYDp) img.copy(y = img.y + deltaYDp) else img
      },
      pdfTextEdits = objects.pdfTextEdits,
      backgroundDecors = objects.backgroundDecors,
    )
  }

  /**
   * Returns surviving contiguous index ranges (each >= 2 points) outside [radiusDp] of
   * ([centerX], [centerY]), or `null` if no point intersected the eraser circle.
   */
  internal fun segmentIntersectsCircle(
    ax: Float,
    ay: Float,
    bx: Float,
    by: Float,
    centerX: Float,
    centerY: Float,
    radiusDp: Float,
  ): Boolean {
    val abx = bx - ax
    val aby = by - ay
    val lenSq = abx * abx + aby * aby
    val t = if (lenSq <= 1e-6f) 0f else (((centerX - ax) * abx + (centerY - ay) * aby) / lenSq).coerceIn(0f, 1f)
    val closestX = ax + t * abx
    val closestY = ay + t * aby
    val dx = closestX - centerX
    val dy = closestY - centerY
    return (dx * dx + dy * dy) <= radiusDp * radiusDp
  }

  /**
   * Splits a polyline into 0 or more surviving polylines by removing both vertices inside the eraser
   * circle AND segment spans intersecting it (ensuring fast 2-point strokes split cleanly).
   * Returns `null` if nothing touched the circle.
   */
  internal fun splitPolylineByCircle(
    points: List<Pair<Float, Float>>,
    centerX: Float,
    centerY: Float,
    radiusDp: Float,
  ) = splitBySweep(points, centerX, centerY, centerX, centerY, radiusDp)
    ?.map { part -> part.map { it.x to it.y } }

  internal data class CutPoint(val x: Float, val y: Float, val sourceIndex: Int, val fraction: Double)

  // A moving circular eraser covers a rectangle and two round ends. Intersect each
  // ink edge with all three in the eraser's coordinate system. The union is convex.
  internal fun splitBySweep(
    points: List<Pair<Float, Float>>,
    startX: Float, startY: Float, endX: Float, endY: Float, radius: Float,
  ): List<List<CutPoint>>? {
    if (points.size < 2 || radius <= 0f) return null
    val dx = endX.toDouble() - startX
    val dy = endY.toDouble() - startY
    val length = kotlin.math.hypot(dx, dy)
    val cos = if (length == 0.0) 1.0 else dx / length
    val sin = if (length == 0.0) 0.0 else dy / length
    val r = radius.toDouble()
    val parts = mutableListOf<List<CutPoint>>()
    var part = mutableListOf<CutPoint>()
    var changed = false
    fun finish() {
      if (part.size >= 2) parts.add(part)
      part = mutableListOf()
    }
    for (i in 0 until points.lastIndex) {
      val (ax, ay) = points[i]
      val (bx, by) = points[i + 1]
      val vx = bx.toDouble() - ax
      val vy = by.toDouble() - ay
      val x = (ax - startX) * cos + (ay - startY) * sin
      val y = (ay - startY) * cos - (ax - startX) * sin
      val u = vx * cos + vy * sin
      val v = vy * cos - vx * sin
      var enter = 1.0
      var exit = 0.0
      fun include(lo: Double, hi: Double) {
        val a = maxOf(0.0, lo)
        val b = minOf(1.0, hi)
        if (a < b) {
          enter = minOf(enter, a)
          exit = maxOf(exit, b)
        }
      }
      val speedSq = u * u + v * v
      fun cap(cx: Double) {
        val offset = x - cx
        if (speedSq == 0.0) {
          if (offset * offset + y * y < r * r) include(0.0, 1.0)
          return
        }
        val cross = offset * v - y * u
        val discriminant = r * r * speedSq - cross * cross
        if (discriminant <= 0.0) return
        val mid = -(offset * u + y * v) / speedSq
        val half = sqrt(discriminant) / speedSq
        include(mid - half, mid + half)
      }
      cap(0.0)
      if (length > 0.0) {
        cap(length)
        var lo = 0.0
        var hi = 1.0
        fun slab(origin: Double, delta: Double, min: Double, max: Double) {
          if (delta == 0.0) {
            if (origin <= min || origin >= max) hi = 0.0
          } else {
            val a = (min - origin) / delta
            val b = (max - origin) / delta
            lo = maxOf(lo, minOf(a, b))
            hi = minOf(hi, maxOf(a, b))
          }
        }
        slab(x, u, 0.0, length)
        slab(y, v, -r, r)
        include(lo, hi)
      }
      fun point(t: Double) = CutPoint((ax + vx * t).toFloat(), (ay + vy * t).toFloat(), i, t)
      if (enter < exit) {
        changed = true
        if (enter > 0.0) {
          if (part.isEmpty()) part.add(point(0.0))
          part.add(point(enter))
        }
        finish()
        if (exit < 1.0) {
          part.add(point(exit))
          part.add(point(1.0))
        }
      } else {
        if (part.isEmpty()) part.add(point(0.0))
        part.add(point(1.0))
      }
    }
    finish()
    return if (changed) parts else null
  }

  /**
   * Computes surviving vertex index runs for a polyline given an eraser circle centered at ([centerX], [centerY]).
   * Returns `null` if no vertex OR edge intersects the circle.
   */
  fun findSurvivingIndexRuns(
    points: List<Pair<Float, Float>>,
    centerX: Float,
    centerY: Float,
    radiusDp: Float,
  ): List<IntRange>? {
    if (points.size < 2) return null
    val rSq = radiusDp * radiusDp
    var removedAny = false
    val runs = mutableListOf<IntRange>()
    var runStart = -1
    for (i in points.indices) {
      val (px, py) = points[i]
      val dx = px - centerX
      val dy = py - centerY
      val vertexHit = (dx * dx + dy * dy) <= rSq
      val edgeHit = i > 0 && segmentIntersectsCircle(
        points[i - 1].first,
        points[i - 1].second,
        px,
        py,
        centerX,
        centerY,
        radiusDp,
      )
      if (vertexHit) {
        removedAny = true
        if (runStart >= 0 && (i - runStart) >= 2) {
          runs.add(runStart until i)
        }
        runStart = -1
      } else if (edgeHit && runStart >= 0) {
        removedAny = true
        if ((i - runStart) >= 2) {
          runs.add(runStart until i)
        }
        runStart = i
      } else if (runStart < 0) {
        runStart = i
      }
    }
    if (runStart >= 0 && (points.size - runStart) >= 2) {
      runs.add(runStart until points.size)
    }
    return if (!removedAny) null else runs
  }

  /**
   * Splits [timedStroke] by removing points & segment spans within [radiusDp] of center, returning 0 or
   * more surviving sub-strokes with at least 2 points each (Partial Segment Eraser).
   */
  fun erasePartialSegment(
    timedStroke: TimedStroke,
    centerX: Float,
    centerY: Float,
    radiusDp: Float,
    startX: Float = centerX,
    startY: Float = centerY,
  ): List<TimedStroke> {
    val src = timedStroke.stroke
    val inp = src.inputs
    if (inp.size == 1) {
      val point = StrokeInput().also { inp.populate(0, it) }
      return if (segmentIntersectsCircle(startX, startY, centerX, centerY, point.x, point.y, radiusDp))
        emptyList() else listOf(timedStroke)
    }
    val raw = Array(inp.size) { idx -> StrokeInput().also { inp.populate(idx, it) } }
    val parts = splitBySweep(raw.map { it.x to it.y }, startX, startY, centerX, centerY, radiusDp)
      ?: return listOf(timedStroke)
    fun time(point: CutPoint): Long {
      val a = raw[point.sourceIndex].elapsedTimeMillis
      val b = raw[point.sourceIndex + 1].elapsedTimeMillis
      return a + ((b - a) * point.fraction).toLong()
    }
    return parts.map { original ->
      val poly = trimRoundCaps(original, inp.size, src.brush.size / 2f)
      val batch = MutableStrokeInputBatch()
      val startTime = time(poly.first())
      for (point in poly) {
        val nearest = raw[point.sourceIndex + if (point.fraction < 0.5) 0 else 1]
        batch.add(
          type = nearest.toolType,
          x = point.x,
          y = point.y,
          elapsedTimeMillis = time(point) - startTime,
          strokeUnitLengthCm = nearest.strokeUnitLengthCm,
          pressure = nearest.pressure,
          tiltRadians = nearest.tiltRadians,
          orientationRadians = nearest.orientationRadians,
        )
      }
      timedStroke.copy(stroke = Stroke(brush = src.brush, inputs = batch))
    }
  }

  // Only trim freshly cut ends. Keep at least half of very short surviving marks.
  internal fun trimRoundCaps(points: List<CutPoint>, inputCount: Int, radius: Float): List<CutPoint> {
    val left = points.first().let { it.sourceIndex + it.fraction > 0.0 }
    val right = points.last().let { it.sourceIndex + it.fraction < inputCount - 1.0 }
    if ((!left && !right) || radius <= 0f) return points
    fun distance(a: CutPoint, b: CutPoint) = hypot(b.x - a.x, b.y - a.y)
    var length = 0f
    for (i in 1..points.lastIndex) length += distance(points[i - 1], points[i])
    val trim = minOf(radius, length / if (left && right) 4f else 2f)
    if (trim <= 0f) return points
    fun cut(line: List<CutPoint>): List<CutPoint> {
      var remaining = trim
      for (i in 1..line.lastIndex) {
        val a = line[i - 1]
        val b = line[i]
        val span = distance(a, b)
        if (span > remaining) {
          val t = remaining / span
          val first = a.sourceIndex + a.fraction
          val last = b.sourceIndex + b.fraction
          val index = first + (last - first) * t
          val edge = index.toInt().coerceIn(0, inputCount - 2)
          return listOf(CutPoint(a.x + (b.x - a.x) * t, a.y + (b.y - a.y) * t, edge, index - edge)) + line.drop(i)
        }
        remaining -= span
      }
      return line
    }
    val result = if (left) cut(points) else points
    return if (right) cut(result.asReversed()).asReversed() else result
  }

  /**
   * Recolors a stroke while preserving its current alpha (important for highlighters).
   */
  fun recolor(timedStroke: TimedStroke, newColorHex: Long): TimedStroke {
    val currentAlpha = timedStroke.stroke.brush.composeColor.alpha
    val updatedColor = Color(newColorHex).copy(alpha = currentAlpha)
    val updatedBrush = timedStroke.stroke.brush.copyWithComposeColor(color = updatedColor)
    return timedStroke.copy(stroke = timedStroke.stroke.copy(brush = updatedBrush))
  }
}
