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
  ): List<List<Pair<Float, Float>>>? {
    if (points.size < 2) return null
    val rSq = radiusDp * radiusDp
    var touched = false
    val result = mutableListOf<MutableList<Pair<Float, Float>>>()
    var current = mutableListOf<Pair<Float, Float>>()

    fun isInside(x: Float, y: Float): Boolean {
      val dx = x - centerX
      val dy = y - centerY
      return (dx * dx + dy * dy) <= rSq
    }

    fun segmentCircleIntersections(
      ax: Float,
      ay: Float,
      bx: Float,
      by: Float,
    ): List<Float> {
      val fx = ax - centerX
      val fy = ay - centerY
      val dx = bx - ax
      val dy = by - ay
      val a = dx * dx + dy * dy
      if (a <= 1e-6f) return emptyList()
      val b = 2f * (fx * dx + fy * dy)
      val c = fx * fx + fy * fy - rSq
      val disc = b * b - 4f * a * c
      if (disc < 0f) return emptyList()
      val sqrtDisc = sqrt(disc)
      val t1 = (-b - sqrtDisc) / (2f * a)
      val t2 = (-b + sqrtDisc) / (2f * a)
      return buildList {
        if (t1 in 0f..1f) add(t1)
        if (t2 in 0f..1f && kotlin.math.abs(t2 - t1) > 1e-4f) add(t2)
      }.sorted()
    }

    if (!isInside(points[0].first, points[0].second)) {
      current.add(points[0])
    } else {
      touched = true
    }

    for (i in 1 until points.size) {
      val (ax, ay) = points[i - 1]
      val (bx, by) = points[i]
      val aIn = isInside(ax, ay)
      val bIn = isInside(bx, by)
      val ts = segmentCircleIntersections(ax, ay, bx, by)

      when {
        aIn && bIn -> {
          touched = true
        }
        !aIn && bIn -> {
          touched = true
          val tEnter = ts.firstOrNull()
          if (tEnter != null && tEnter > 1e-3f) {
            current.add((ax + (bx - ax) * tEnter) to (ay + (by - ay) * tEnter))
          }
          if (current.size >= 2) result.add(current)
          current = mutableListOf()
        }
        aIn && !bIn -> {
          touched = true
          val tExit = ts.lastOrNull()
          if (tExit != null && tExit < 1f - 1e-3f) {
            current.add((ax + (bx - ax) * tExit) to (ay + (by - ay) * tExit))
          }
          current.add(bx to by)
        }
        else -> {
          if (ts.size >= 2) {
            touched = true
            val tEnter = ts.first()
            val tExit = ts.last()
            if (tEnter > 1e-3f) {
              current.add((ax + (bx - ax) * tEnter) to (ay + (by - ay) * tEnter))
            }
            if (current.size >= 2) result.add(current)
            current = mutableListOf()
            if (tExit < 1f - 1e-3f) {
              current.add((ax + (bx - ax) * tExit) to (ay + (by - ay) * tExit))
            }
            current.add(bx to by)
          } else {
            current.add(bx to by)
          }
        }
      }
    }

    if (current.size >= 2) result.add(current)
    return if (!touched) null else result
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
  ): List<TimedStroke> {
    val src = timedStroke.stroke
    val inp = src.inputs
    if (inp.size == 1) {
      val point = StrokeInput().also { inp.populate(0, it) }
      return if (kotlin.math.hypot(point.x - centerX, point.y - centerY) <= radiusDp) emptyList()
      else listOf(timedStroke)
    }
    if (inp.size == 0) return listOf(timedStroke)

    val rawInputs = Array(inp.size) { idx -> StrokeInput().also { inp.populate(idx, it) } }
    val coords = rawInputs.map { it.x to it.y }
    val splitPolys = splitPolylineByCircle(coords, centerX, centerY, radiusDp) ?: return listOf(timedStroke)
    if (splitPolys.isEmpty()) return emptyList()

    val firstTemplate = rawInputs.first()
    val totalRawSpan = (rawInputs.last().elapsedTimeMillis - firstTemplate.elapsedTimeMillis).coerceAtLeast(1L)
    val totalArc = (1 until rawInputs.size).sumOf { idx ->
      kotlin.math.hypot(
        (rawInputs[idx].x - rawInputs[idx - 1].x).toDouble(),
        (rawInputs[idx].y - rawInputs[idx - 1].y).toDouble(),
      )
    }.toFloat().coerceAtLeast(1f)

    fun nearestInput(px: Float, py: Float): Pair<StrokeInput, Float> {
      var bestIdx = 0
      var bestDistSq = Float.POSITIVE_INFINITY
      for (i in rawInputs.indices) {
        val dx = rawInputs[i].x - px
        val dy = rawInputs[i].y - py
        val dSq = dx * dx + dy * dy
        if (dSq < bestDistSq) {
          bestDistSq = dSq
          bestIdx = i
        }
      }
      return rawInputs[bestIdx] to (bestIdx.toFloat() / (rawInputs.size - 1).coerceAtLeast(1))
    }

    return splitPolys.map { poly ->
      val batch = MutableStrokeInputBatch()
      val (_, tStart) = nearestInput(poly.first().first, poly.first().second)
      val baseElapsed = (tStart * totalRawSpan).toLong()
      var previousElapsed = 0L
      var runningPolyArc = 0f
      for (idx in poly.indices) {
        val (px, py) = poly[idx]
        if (idx > 0) {
          runningPolyArc += kotlin.math.hypot(px - poly[idx - 1].first, py - poly[idx - 1].second)
        }
        val (nearest, _) = nearestInput(px, py)
        val elapsed = ((runningPolyArc / totalArc) * totalRawSpan).toLong()
          .coerceAtLeast(nearest.elapsedTimeMillis - firstTemplate.elapsedTimeMillis - baseElapsed)
          .coerceAtLeast(previousElapsed)
        previousElapsed = elapsed
        batch.add(
          type = nearest.toolType,
          x = px,
          y = py,
          elapsedTimeMillis = elapsed,
          strokeUnitLengthCm = nearest.strokeUnitLengthCm,
          pressure = nearest.pressure,
          tiltRadians = nearest.tiltRadians,
          orientationRadians = nearest.orientationRadians,
        )
      }
      timedStroke.copy(stroke = Stroke(brush = src.brush, inputs = batch))
    }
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
