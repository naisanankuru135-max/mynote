package com.mynote.app.data

import androidx.ink.brush.Brush
import androidx.ink.brush.BrushFamily
import androidx.ink.brush.StockBrushes
import androidx.ink.storage.decode
import androidx.ink.storage.encode
import androidx.ink.strokes.Stroke
import androidx.ink.strokes.StrokeInputBatch
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.Base64

/**
 * Converts between runtime [TimedStroke] instances and compact Base64-encoded [SerializedStroke]
 * records suitable for local-first storage and backup export.
 */
object StrokeSerialization {

  private val familyToToolType: Map<BrushFamily, PenToolType> = mapOf(
    StockBrushes.pressurePen() to PenToolType.FOUNTAIN_PEN,
    StockBrushes.marker() to PenToolType.BALLPOINT,
    StockBrushes.dashedLine() to PenToolType.DASHED_PEN,
    StockBrushes.highlighter() to PenToolType.HIGHLIGHTER,
  )

  fun serialize(timedStroke: TimedStroke): SerializedStroke {
    val stroke = timedStroke.stroke
    val bytes = ByteArrayOutputStream().use { out ->
      stroke.inputs.encode(out)
      out.toByteArray()
    }
    val toolType = timedStroke.toolTypeOverride
      ?: familyToToolType[stroke.brush.family]
      ?: PenToolType.BALLPOINT
    return SerializedStroke(
      inputsBase64 = Base64.getEncoder().encodeToString(bytes),
      brushSize = stroke.brush.size,
      colorLong = stroke.brush.colorLong,
      epsilon = stroke.brush.epsilon,
      toolType = toolType,
      timestampMs = timedStroke.timestampMs,
      groupId = timedStroke.groupId,
      anchorImageId = timedStroke.anchorImageId,
      customBrushId = timedStroke.customBrushId,
    )
  }

  fun deserialize(record: SerializedStroke): TimedStroke? {
    return try {
      val bytes = Base64.getDecoder().decode(record.inputsBase64)
      val inputs = ByteArrayInputStream(bytes).use { input ->
        StrokeInputBatch.decode(input)
      }
      val safeSize = record.brushSize.coerceAtLeast(0.1f)
      val safeEpsilon = record.epsilon.coerceIn(0.01f, safeSize)
      val brush = Brush.createWithColorLong(
        family = record.toolType.toBrushFamily(),
        colorLong = record.colorLong,
        size = safeSize,
        epsilon = safeEpsilon,
      )
      TimedStroke(
        stroke = Stroke(brush = brush, inputs = inputs),
        timestampMs = record.timestampMs,
        groupId = record.groupId,
        anchorImageId = record.anchorImageId,
        toolTypeOverride = record.toolType,
        customBrushId = record.customBrushId,
      )
    } catch (_: Exception) {
      null
    }
  }
}
