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
      stroke = Stroke(brush = nextBrush, inputs = batch.toImmutable()),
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
    )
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
