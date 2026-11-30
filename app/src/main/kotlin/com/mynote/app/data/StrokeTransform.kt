package com.mynote.app.data

import androidx.compose.ui.graphics.Color
import androidx.ink.brush.compose.composeColor
import androidx.ink.brush.compose.copyWithComposeColor
import androidx.ink.strokes.MutableStrokeInputBatch
import androidx.ink.strokes.Stroke
import androidx.ink.strokes.StrokeInput

/**
 * Pure vector geometry transformations for [TimedStroke] and [PageObjects]:
 * - Translating & scaling lasso-selected strokes
 * - Recoloring strokes
 * - Translating all strokes & objects when page margins change
 * - Shifting strokes & objects below a horizontal line for "Insert Vertical Space"
 */
object StrokeTransform {

  /**
   * Returns a new [TimedStroke] translated by ([dx], [dy]) and optionally scaled around ([pivotX], [pivotY]).
   */
  fun transform(
    timedStroke: TimedStroke,
    dx: Float,
    dy: Float,
    scaleFactor: Float = 1f,
    pivotX: Float = 0f,
    pivotY: Float = 0f,
  ): TimedStroke {
    val src = timedStroke.stroke
    val batch = MutableStrokeInputBatch()
    val reusable = StrokeInput()
    for (i in 0 until src.inputs.size) {
      src.inputs.populate(i, reusable)
      val nx = pivotX + (reusable.x - pivotX) * scaleFactor + dx
      val ny = pivotY + (reusable.y - pivotY) * scaleFactor + dy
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
      val hit = (dx * dx + dy * dy) <= rSq
      if (hit) {
        removedAny = true
        if (runStart >= 0 && (i - runStart) >= 2) {
          runs.add(runStart until i)
        }
        runStart = -1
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
   * Splits [timedStroke] by removing points within [radiusDp] of [centerWorld], returning 0 or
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
    if (inp.size < 2) return listOf(timedStroke)

    val reusable = StrokeInput()
    val coords = List(inp.size) { i ->
      inp.populate(i, reusable)
      reusable.x to reusable.y
    }
    val runs = findSurvivingIndexRuns(coords, centerX, centerY, radiusDp) ?: return listOf(timedStroke)
    if (runs.isEmpty()) return emptyList()

    return runs.map { range ->
      val batch = MutableStrokeInputBatch()
      val firstInput = StrokeInput().also { inp.populate(range.first, it) }
      val baseElapsed = firstInput.elapsedTimeMillis
      for (idx in range) {
        val pt = StrokeInput().also { inp.populate(idx, it) }
        batch.add(
          type = pt.toolType,
          x = pt.x,
          y = pt.y,
          elapsedTimeMillis = (pt.elapsedTimeMillis - baseElapsed).coerceAtLeast(0L),
          strokeUnitLengthCm = pt.strokeUnitLengthCm,
          pressure = pt.pressure,
          tiltRadians = pt.tiltRadians,
          orientationRadians = pt.orientationRadians,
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
