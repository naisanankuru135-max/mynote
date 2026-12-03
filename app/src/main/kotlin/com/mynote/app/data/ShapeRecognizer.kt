package com.mynote.app.data

import androidx.compose.ui.geometry.Offset
import androidx.ink.brush.compose.composeColor
import androidx.ink.strokes.MutableStrokeInputBatch
import androidx.ink.strokes.Stroke
import androidx.ink.strokes.StrokeInput
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Pure-Kotlin geometric stroke recognizer & gesture detector:
 * - Hold-to-Shape (line, circle/ellipse, triangle, rectangle, arrow)
 * - Dwell detection at stroke end (~400ms stationary tip)
 * - Scratch-out zig-zag erase gesture detection
 * - Nearly horizontal/vertical highlighter auto-straightening
 */
object ShapeRecognizer {

  fun extractPoints(stroke: Stroke): List<Offset> {
    val inp = stroke.inputs
    if (inp.size <= 0) return emptyList()
    val reusable = StrokeInput()
    return List(inp.size) { i ->
      inp.populate(i, reusable)
      Offset(reusable.x, reusable.y)
    }
  }

  /**
   * Returns true if the user held the pen tip steady at the end of the stroke for at least
   * [minHoldMs] inside a [maxRadiusDp] circle while drawing a sufficiently long stroke.
   */
  fun detectDwellHold(
    stroke: Stroke,
    minHoldMs: Long = 380L,
    maxRadiusDp: Float = 10f,
  ): Boolean {
    val inp = stroke.inputs
    if (inp.size < 8) return false
    val reusable = StrokeInput()
    val timedPoints = List(inp.size) { i ->
      inp.populate(i, reusable)
      Offset(reusable.x, reusable.y) to reusable.elapsedTimeMillis
    }
    return detectDwellHoldFromPoints(timedPoints, minHoldMs, maxRadiusDp)
  }

  /**
   * Pure-Kotlin dwell detection operating on `(point, elapsedMs)` pairs (unit-testable without JNI).
   */
  fun detectDwellHoldFromPoints(
    timedPoints: List<Pair<Offset, Long>>,
    minHoldMs: Long = 380L,
    maxRadiusDp: Float = 10f,
  ): Boolean {
    if (timedPoints.size < 8) return false
    val (endPos, endTime) = timedPoints.last()
    val firstPos = timedPoints.first().first

    var minX = Float.POSITIVE_INFINITY
    var maxX = Float.NEGATIVE_INFINITY
    var minY = Float.POSITIVE_INFINITY
    var maxY = Float.NEGATIVE_INFINITY
    timedPoints.forEach { (p, _) ->
      if (p.x < minX) minX = p.x
      if (p.x > maxX) maxX = p.x
      if (p.y < minY) minY = p.y
      if (p.y > maxY) maxY = p.y
    }

    var stationaryStartMs = endTime
    for (i in timedPoints.lastIndex downTo 0) {
      val (p, t) = timedPoints[i]
      val dist = hypot(p.x - endPos.x, p.y - endPos.y)
      if (dist <= maxRadiusDp) {
        stationaryStartMs = t
      } else {
        break
      }
    }
    val span = hypot(maxX - minX, maxY - minY).coerceAtLeast(hypot(endPos.x - firstPos.x, endPos.y - firstPos.y))
    return span >= 32f && (endTime - stationaryStartMs) >= minHoldMs
  }

  /**
   * Classifies [stroke] points into a crisp [ShapeItem] if it resembles a line, arrow,
   * circle/ellipse, triangle, or rectangle.
   */
  fun recognizePoints(
    points: List<Offset>,
    colorHex: Long,
    strokeWidthDp: Float,
  ): ShapeItem? {
    if (points.size < 6) return null
    val minX = points.minOf { it.x }
    val maxX = points.maxOf { it.x }
    val minY = points.minOf { it.y }
    val maxY = points.maxOf { it.y }
    val width = maxX - minX
    val height = maxY - minY
    val diag = hypot(width, height)
    if (diag < 28f) return null

    var pathLen = 0f
    for (i in 1 until points.size) {
      pathLen += hypot(points[i].x - points[i - 1].x, points[i].y - points[i - 1].y)
    }
    if (pathLen < 24f) return null

    val start = points.first()
    val end = points.last()
    val chord = hypot(end.x - start.x, end.y - start.y)

    // 1. Straight line check (open stroke whose total length ~ chord length)
    if (chord > 24f && pathLen / chord <= 1.14f) {
      var sx = start.x
      var sy = start.y
      var ex = end.x
      var ey = end.y
      if (abs(ey - sy) < chord * 0.08f) {
        val avgY = (sy + ey) / 2f
        sy = avgY; ey = avgY
      } else if (abs(ex - sx) < chord * 0.08f) {
        val avgX = (sx + ex) / 2f
        sx = avgX; ex = avgX
      }
      return ShapeItem(
        type = ShapeType.LINE,
        x1 = sx,
        y1 = sy,
        x2 = ex,
        y2 = ey,
        strokeColorHex = colorHex,
        strokeWidthDp = strokeWidthDp.coerceIn(1.5f, 12f),
        fillColorHex = colorHex,
        fillAlpha = 0f,
      )
    }

    // 1c. Spiral check (open winding curve > 430 degrees around centroid)
    val closeDist = hypot(end.x - start.x, end.y - start.y)
    if (points.size >= 20 && closeDist > diag * 0.18f) {
      val cx = (minX + maxX) / 2f
      val cy = (minY + maxY) / 2f
      var totalAngle = 0.0
      var prevAngle = kotlin.math.atan2((points[0].y - cy).toDouble(), (points[0].x - cx).toDouble())
      for (i in 1 until points.size) {
        val ang = kotlin.math.atan2((points[i].y - cy).toDouble(), (points[i].x - cx).toDouble())
        var delta = ang - prevAngle
        while (delta > Math.PI) delta -= 2.0 * Math.PI
        while (delta < -Math.PI) delta += 2.0 * Math.PI
        totalAngle += delta
        prevAngle = ang
      }
      if (abs(totalAngle) >= Math.PI * 2.4 && pathLen > diag * 2.2f) {
        return ShapeItem(
          type = ShapeType.SPIRAL,
          x1 = minX,
          y1 = minY,
          x2 = maxX,
          y2 = maxY,
          strokeColorHex = colorHex,
          strokeWidthDp = strokeWidthDp.coerceIn(1.5f, 12f),
          fillColorHex = colorHex,
          fillAlpha = 0f,
        )
      }
    }

    // 1d. Open Parabola / Arc check (non-closed smooth curve)
    if (closeDist > maxOf(34f, diag * 0.30f) && points.size >= 10) {
      val monotonicX = (1 until points.size).count { points[it].x >= points[it - 1].x - 2f } >= (points.size * 0.85f).toInt()
        || (1 until points.size).count { points[it].x <= points[it - 1].x + 2f } >= (points.size * 0.85f).toInt()
      val endYDiff = abs(end.y - start.y)
      val midPt = points[points.size / 2]
      val sagitta = abs(midPt.y - (start.y + end.y) / 2f)
      if (monotonicX && sagitta >= height * 0.45f && endYDiff <= height * 0.40f && width >= 30f && height >= 20f) {
        val isInverted = midPt.y < (start.y + end.y) / 2f
        return ShapeItem(
          type = ShapeType.PARABOLA,
          x1 = minX,
          y1 = if (isInverted) maxY else minY,
          x2 = maxX,
          y2 = if (isInverted) minY else maxY,
          strokeColorHex = colorHex,
          strokeWidthDp = strokeWidthDp.coerceIn(1.5f, 12f),
          fillColorHex = colorHex,
          fillAlpha = 0f,
        )
      }
    }

    // 1b. Single-stroke Arrow check (open shaft + backward-pointing barb tail)
    if (points.size >= 8) {
      var tipIdx = -1
      var maxDistFromStart = 0f
      val minTipIdx = (points.size * 0.42f).toInt().coerceAtLeast(3)
      val maxTipIdx = (points.size - 2).coerceAtLeast(minTipIdx)
      for (idx in minTipIdx..maxTipIdx) {
        val d = hypot(points[idx].x - start.x, points[idx].y - start.y)
        if (d > maxDistFromStart) {
          maxDistFromStart = d
          tipIdx = idx
        }
      }
      if (tipIdx in 3 until points.size - 1 && maxDistFromStart >= 32f) {
        val tip = points[tipIdx]
        var shaftLen = 0f
        for (idx in 1..tipIdx) {
          shaftLen += hypot(points[idx].x - points[idx - 1].x, points[idx].y - points[idx - 1].y)
        }
        if (shaftLen / maxDistFromStart <= 1.20f) {
          val ux = (tip.x - start.x) / maxDistFromStart
          val uy = (tip.y - start.y) / maxDistFromStart
          val tailPts = points.subList(tipIdx + 1, points.size)
          var maxBarbLen = 0f
          var maxPerpOffset = 0f
          var hasAngledBackwardBarb = false
          var exceedsTailSpan = false
          val maxAllowedTailSpan = maxOf(22f, maxDistFromStart * 0.52f)
          for (p in tailPts) {
            val vx = p.x - tip.x
            val vy = p.y - tip.y
            val distFromTip = hypot(vx, vy)
            if (distFromTip > maxAllowedTailSpan) {
              exceedsTailSpan = true
              break
            }
            if (distFromTip > maxBarbLen) maxBarbLen = distFromTip
            if (distFromTip >= maxOf(10f, maxDistFromStart * 0.12f)) {
              // Dot against backward shaft vector (-ux, -uy)
              val cosBack = ((-ux * vx) + (-uy * vy)) / distFromTip
              val perp = abs(ux * vy - uy * vx)
              if (perp > maxPerpOffset) maxPerpOffset = perp
              if (cosBack in 0.25f..0.96f && perp >= 5f) {
                hasAngledBackwardBarb = true
              }
            }
          }
          if (!exceedsTailSpan && hasAngledBackwardBarb && maxBarbLen >= 10f && maxPerpOffset >= 5f) {
            var sx = start.x
            var sy = start.y
            var ex = tip.x
            var ey = tip.y
            if (abs(ey - sy) < maxDistFromStart * 0.08f) {
              val avgY = (sy + ey) / 2f
              sy = avgY; ey = avgY
            } else if (abs(ex - sx) < maxDistFromStart * 0.08f) {
              val avgX = (sx + ex) / 2f
              sx = avgX; ex = avgX
            }
            return ShapeItem(
              type = ShapeType.ARROW,
              x1 = sx,
              y1 = sy,
              x2 = ex,
              y2 = ey,
              strokeColorHex = colorHex,
              strokeWidthDp = strokeWidthDp.coerceIn(1.5f, 12f),
              fillColorHex = colorHex,
              fillAlpha = 0f,
            )
          }
        }
      }
    }

    // Closed-shape checks (G-14 expanded polygon, star, diamond, pentagon, hexagon, heart, right triangle)
    if (closeDist <= maxOf(36f, diag * 0.28f) && width >= 18f && height >= 18f) {
      val simplified = simplifyRdp(points, epsilon = (diag * 0.065f).coerceIn(6f, 22f))
      val vertexCount = if (simplified.size > 2 &&
        hypot(simplified.first().x - simplified.last().x, simplified.first().y - simplified.last().y) < diag * 0.2f
      ) {
        simplified.size - 1
      } else {
        simplified.size
      }

      val cx = (minX + maxX) / 2f
      val cy = (minY + maxY) / 2f
      val rx = (width / 2f).coerceAtLeast(1f)
      val ry = (height / 2f).coerceAtLeast(1f)
      val normalizedRadii = points.map { p ->
        val nx = (p.x - cx) / rx
        val ny = (p.y - cy) / ry
        hypot(nx, ny)
      }
      val meanR = normalizedRadii.average().toFloat()
      val stdR = sqrt(normalizedRadii.map { (it - meanR) * (it - meanR) }.average()).toFloat()

      val aspect = (width / height).coerceAtLeast(height / width)
      val vertices = simplified.take(vertexCount)
      val type = when {
        // 5-pointed Star check: 8..12 vertices with high radial oscillation around mean
        vertexCount in 8..12 && stdR >= 0.22f -> ShapeType.STAR
        stdR < 0.145f && vertexCount >= 5 -> if (aspect <= 1.18f) ShapeType.CIRCLE else ShapeType.ELLIPSE
        vertexCount == 3 -> {
          val hasRightAngle = vertices.size == 3 && (0..2).any { idx ->
            val a = vertices[(idx + 2) % 3]
            val b = vertices[idx]
            val c = vertices[(idx + 1) % 3]
            val v1x = a.x - b.x; val v1y = a.y - b.y
            val v2x = c.x - b.x; val v2y = c.y - b.y
            val d = hypot(v1x, v1y) * hypot(v2x, v2y)
            if (d > 1f) abs((v1x * v2x + v1y * v2y) / d) < 0.20f else false
          }
          if (hasRightAngle) ShapeType.RIGHT_TRIANGLE else ShapeType.TRIANGLE
        }
        vertexCount == 4 -> {
          // Distinguish DIAMOND (vertices near N/E/S/W edge midpoints) vs SQUARE vs RECTANGLE vs PARALLELOGRAM
          val nearMidEdges = vertices.count { v ->
            val nx = abs(v.x - cx) / rx
            val ny = abs(v.y - cy) / ry
            (nx > 0.72f && ny < 0.35f) || (ny > 0.72f && nx < 0.35f)
          }
          when {
            nearMidEdges >= 3 -> ShapeType.DIAMOND
            aspect <= 1.16f -> ShapeType.SQUARE
            else -> ShapeType.RECTANGLE
          }
        }
        vertexCount == 5 -> ShapeType.PENTAGON
        vertexCount == 6 -> ShapeType.HEXAGON
        stdR < 0.20f -> if (aspect <= 1.18f) ShapeType.CIRCLE else ShapeType.ELLIPSE
        else -> ShapeType.RECTANGLE
      }

      return ShapeItem(
        type = type,
        x1 = minX,
        y1 = minY,
        x2 = maxX,
        y2 = maxY,
        strokeColorHex = colorHex,
        strokeWidthDp = strokeWidthDp.coerceIn(1.5f, 12f),
        fillColorHex = colorHex,
        fillAlpha = 0.12f,
      )
    }

    // Arc fallback for smooth open curved strokes
    if (closeDist > maxOf(34f, diag * 0.28f) && pathLen / chord in 1.15f..2.2f) {
      return ShapeItem(
        type = ShapeType.ARC,
        x1 = minX,
        y1 = minY,
        x2 = maxX,
        y2 = maxY,
        strokeColorHex = colorHex,
        strokeWidthDp = strokeWidthDp.coerceIn(1.5f, 12f),
        fillColorHex = colorHex,
        fillAlpha = 0f,
      )
    }

    return null
  }

  fun recognizeStroke(stroke: Stroke): ShapeItem? {
    val c = stroke.brush.composeColor
    val argb = (
      (0xFF shl 24) or
        (((c.red * 255f).toInt() and 0xFF) shl 16) or
        (((c.green * 255f).toInt() and 0xFF) shl 8) or
        ((c.blue * 255f).toInt() and 0xFF)
      ).toLong() and 0xFFFFFFFFL
    val pts = extractPoints(stroke)
    return recognizePoints(pts, argb, stroke.brush.size)
  }

  /**
   * Detects rapid back-and-forth scribble/scratch-out strokes across all Android devices (`C-12`).
   * [sensitivity] in `0.2f..1.0f` adjusts reversal count & RDP simplification tolerance.
   */
  fun isScratchOutPoints(points: List<Offset>, sensitivity: Float = 0.55f): Boolean {
    val sens = sensitivity.coerceIn(0.2f, 1.0f)
    val minPts = if (sens >= 0.7f) 7 else 10
    if (points.size < minPts) return false
    val epsilon = (9f - sens * 5f).coerceIn(3.5f, 9f)
    val simplified = simplifyRdp(points, epsilon = epsilon)
    val reqReversals = when {
      sens >= 0.8f -> 2
      sens <= 0.35f -> 4
      else -> 3
    }
    if (simplified.size < reqReversals + 2) return false

    var reversals = 0
    for (i in 1 until simplified.size - 1) {
      val v1x = simplified[i].x - simplified[i - 1].x
      val v1y = simplified[i].y - simplified[i - 1].y
      val v2x = simplified[i + 1].x - simplified[i].x
      val v2y = simplified[i + 1].y - simplified[i].y
      val len1 = hypot(v1x, v1y)
      val len2 = hypot(v2x, v2y)
      if (len1 < 6f || len2 < 6f) continue
      val cosTheta = ((v1x * v2x + v1y * v2y) / (len1 * len2)).coerceIn(-1f, 1f)
      val angleDeg = Math.toDegrees(acos(cosTheta).toDouble())
      val angleThresh = 135.0 - sens * 20.0
      if (angleDeg >= angleThresh) {
        reversals++
      }
    }
    return reversals >= reqReversals
  }

  fun isScratchOutGesture(stroke: Stroke, sensitivity: Float = 0.55f): Boolean =
    isScratchOutPoints(extractPoints(stroke), sensitivity)

  /**
   * Projects stroke points within [thresholdDp] of an active rotated ruler edge cleanly onto the
   * ruler line (`R1-12`).
   */
  fun snapStrokeToRuler(
    stroke: Stroke,
    originX: Float,
    originY: Float,
    angleDeg: Float,
    thresholdDp: Float = 24f,
  ): Stroke {
    val inp = stroke.inputs
    if (inp.size < 2) return stroke
    val rad = Math.toRadians(angleDeg.toDouble())
    val ux = kotlin.math.cos(rad).toFloat()
    val uy = kotlin.math.sin(rad).toFloat()
    val reusable = StrokeInput()
    var sumPerp = 0f
    for (i in 0 until inp.size) {
      inp.populate(i, reusable)
      val vx = reusable.x - originX
      val vy = reusable.y - originY
      sumPerp += abs(ux * vy - uy * vx)
    }
    val avgPerp = sumPerp / inp.size.toFloat()
    if (avgPerp > thresholdDp) return stroke

    val batch = MutableStrokeInputBatch()
    for (i in 0 until inp.size) {
      inp.populate(i, reusable)
      val vx = reusable.x - originX
      val vy = reusable.y - originY
      val proj = vx * ux + vy * uy
      batch.add(
        type = reusable.toolType,
        x = originX + ux * proj,
        y = originY + uy * proj,
        elapsedTimeMillis = reusable.elapsedTimeMillis,
        strokeUnitLengthCm = reusable.strokeUnitLengthCm,
        pressure = reusable.pressure,
        tiltRadians = reusable.tiltRadians,
        orientationRadians = reusable.orientationRadians,
      )
    }
    return Stroke(brush = stroke.brush, inputs = batch)
  }

  /**
   * Auto-straightens nearly horizontal/vertical strokes (< 9° tilt and near-linear path).
   */
  fun straightenIfNearlyLinear(timedStroke: TimedStroke): TimedStroke {
    val src = timedStroke.stroke
    val inp = src.inputs
    if (inp.size < 4) return timedStroke
    val pts = extractPoints(src)
    val start = pts.first()
    val end = pts.last()
    val chord = hypot(end.x - start.x, end.y - start.y)
    if (chord < 36f) return timedStroke

    var pathLen = 0f
    for (i in 1 until pts.size) {
      pathLen += hypot(pts[i].x - pts[i - 1].x, pts[i].y - pts[i - 1].y)
    }
    if (pathLen / chord > 1.12f) return timedStroke

    val dx = abs(end.x - start.x)
    val dy = abs(end.y - start.y)
    val targetEndX: Float
    val targetEndY: Float
    val fixedStartX: Float
    val fixedStartY: Float
    if (dy <= dx * 0.16f) {
      val avgY = (start.y + end.y) / 2f
      fixedStartX = start.x; fixedStartY = avgY
      targetEndX = end.x; targetEndY = avgY
    } else if (dx <= dy * 0.16f) {
      val avgX = (start.x + end.x) / 2f
      fixedStartX = avgX; fixedStartY = start.y
      targetEndX = avgX; targetEndY = end.y
    } else {
      return timedStroke
    }

    val firstInput = StrokeInput().also { inp.populate(0, it) }
    val lastInput = StrokeInput().also { inp.populate(inp.size - 1, it) }
    val sampleInput = StrokeInput()
    var positivePressureSum = 0f
    var positivePressureCount = 0
    for (i in 0 until inp.size) {
      inp.populate(i, sampleInput)
      if (sampleInput.pressure >= 0f) {
        positivePressureSum += sampleInput.pressure
        positivePressureCount++
      }
    }
    val avgPressure = if (positivePressureCount > 0) (positivePressureSum / positivePressureCount) else firstInput.pressure
    val batch = MutableStrokeInputBatch()
    val steps = (chord / 12f).roundToInt().coerceIn(8, 32)
    for (step in 0..steps) {
      val t = step.toFloat() / steps.toFloat()
      val x = fixedStartX + (targetEndX - fixedStartX) * t
      val y = fixedStartY + (targetEndY - fixedStartY) * t
      val sampleIdx = ((inp.size - 1) * t).roundToInt().coerceIn(0, inp.size - 1)
      inp.populate(sampleIdx, sampleInput)
      val elapsed = (firstInput.elapsedTimeMillis + ((lastInput.elapsedTimeMillis - firstInput.elapsedTimeMillis) * t).toLong())
      val pressure = if (sampleInput.pressure >= 0f) sampleInput.pressure else avgPressure
      batch.add(
        type = firstInput.toolType,
        x = x,
        y = y,
        elapsedTimeMillis = elapsed,
        strokeUnitLengthCm = firstInput.strokeUnitLengthCm,
        pressure = pressure,
        tiltRadians = sampleInput.tiltRadians,
        orientationRadians = sampleInput.orientationRadians,
      )
    }
    return timedStroke.copy(stroke = androidx.ink.strokes.Stroke(src.brush, batch))
  }

  /**
   * C-31: Snaps predominantly horizontal highlighter strokes strictly flat (y = avgY)
   * even at wider hand slopes (< ~20°) when the horizontal-snap highlighter toggle is active.
   */
  fun snapHighlighterHorizontal(timedStroke: TimedStroke): TimedStroke {
    val src = timedStroke.stroke
    val inp = src.inputs
    if (inp.size < 3) return timedStroke
    val pts = extractPoints(src)
    val start = pts.first()
    val end = pts.last()
    val dx = abs(end.x - start.x)
    val dy = abs(end.y - start.y)
    if (dx < 24f || dy > dx * 0.36f) return timedStroke

    val avgY = pts.map { it.y }.average().toFloat()
    val firstInput = StrokeInput().also { inp.populate(0, it) }
    val lastInput = StrokeInput().also { inp.populate(inp.size - 1, it) }
    val sampleInput = StrokeInput()
    val batch = MutableStrokeInputBatch()
    val steps = (dx / 12f).roundToInt().coerceIn(8, 36)
    for (step in 0..steps) {
      val t = step.toFloat() / steps.toFloat()
      val x = start.x + (end.x - start.x) * t
      val sampleIdx = ((inp.size - 1) * t).roundToInt().coerceIn(0, inp.size - 1)
      inp.populate(sampleIdx, sampleInput)
      val elapsed = firstInput.elapsedTimeMillis + ((lastInput.elapsedTimeMillis - firstInput.elapsedTimeMillis) * t).toLong()
      batch.add(
        type = firstInput.toolType,
        x = x,
        y = avgY,
        elapsedTimeMillis = elapsed,
        strokeUnitLengthCm = firstInput.strokeUnitLengthCm,
        pressure = sampleInput.pressure.coerceAtLeast(0.5f),
        tiltRadians = sampleInput.tiltRadians,
        orientationRadians = sampleInput.orientationRadians,
      )
    }
    return timedStroke.copy(stroke = androidx.ink.strokes.Stroke(src.brush, batch))
  }

  private fun simplifyRdp(points: List<Offset>, epsilon: Float): List<Offset> {
    if (points.size <= 2) return points
    var maxDist = 0f
    var index = 0
    val start = points.first()
    val end = points.last()
    for (i in 1 until points.lastIndex) {
      val d = pointToSegmentDistance(points[i], start, end)
      if (d > maxDist) {
        maxDist = d
        index = i
      }
    }
    return if (maxDist > epsilon) {
      val left = simplifyRdp(points.subList(0, index + 1), epsilon)
      val right = simplifyRdp(points.subList(index, points.size), epsilon)
      left.dropLast(1) + right
    } else {
      listOf(start, end)
    }
  }

  private fun pointToSegmentDistance(p: Offset, a: Offset, b: Offset): Float {
    val dx = b.x - a.x
    val dy = b.y - a.y
    val lenSq = dx * dx + dy * dy
    if (lenSq <= 1e-6f) return hypot(p.x - a.x, p.y - a.y)
    val t = (((p.x - a.x) * dx + (p.y - a.y) * dy) / lenSq).coerceIn(0f, 1f)
    val px = a.x + t * dx
    val py = a.y + t * dy
    return hypot(p.x - px, p.y - py)
  }
}
