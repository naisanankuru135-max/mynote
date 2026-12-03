package com.mynote.app.data

import androidx.ink.brush.Brush
import androidx.ink.brush.InputToolType
import androidx.ink.brush.StockBrushes
import androidx.ink.brush.compose.createWithComposeColor
import androidx.compose.ui.graphics.Color
import androidx.ink.strokes.MutableStrokeInputBatch
import androidx.ink.strokes.Stroke
import kotlin.math.sin
import kotlin.random.Random

/**
 * G-30: Synthesizes organic handwritten-style vector [TimedStroke] paths from AI responses
 * so summaries and explanations blend naturally with handwritten notes on the canvas.
 */
object HandwrittenTextSynthesizer {

  fun synthesizeTextAsStrokes(
    text: String,
    originX: Float,
    originY: Float,
    maxWidthDp: Float = 620f,
    colorHex: Long = 0xFF1E3A8AL,
    lineHeightDp: Float = 26f,
    strokeSizeDp: Float = 1.9f,
    seed: Int = text.hashCode(),
  ): List<TimedStroke> {
    if (text.isBlank()) return emptyList()
    val rng = Random(seed)
    val brush = Brush.createWithComposeColor(
      family = StockBrushes.pressurePen(),
      color = Color(colorHex),
      size = strokeSizeDp.coerceIn(1.0f, 5f),
      epsilon = 0.04f,
    )

    val out = mutableListOf<TimedStroke>()
    var cursorX = originX
    var cursorY = originY
    var elapsed = 0L

    val lines = text.trim().lines()
    lines.forEach { rawLine ->
      val line = rawLine.trimEnd()
      if (line.isBlank()) {
        cursorY += lineHeightDp * 0.7f
        cursorX = originX
        return@forEach
      }
      var i = 0
      while (i < line.length) {
        val ch = line[i]
        val advance = if (ch.code > 0x2E80) 14f else if (ch == ' ') 6f else 9.5f
        if (cursorX + advance > originX + maxWidthDp) {
          cursorX = originX
          cursorY += lineHeightDp
        }
        if (!ch.isWhitespace()) {
          val w = (advance * 0.8f).coerceAtLeast(5f)
          val h = (lineHeightDp * 0.56f)
          val baseY = cursorY + lineHeightDp * 0.65f
          val glyphStrokes = buildCharacterMicroStrokes(ch, cursorX, baseY, w, h, rng)
          glyphStrokes.forEach { pts ->
            val batch = MutableStrokeInputBatch()
            pts.forEachIndexed { idx, (px, py) ->
              elapsed += 12L
              batch.add(
                type = InputToolType.STYLUS,
                x = px,
                y = py,
                elapsedTimeMillis = elapsed,
                pressure = (0.45f + 0.35f * sin(idx * 0.7)).toFloat(),
              )
            }
            out += TimedStroke(
              stroke = Stroke(brush = brush, inputs = batch),
              timestampMs = System.currentTimeMillis(),
              toolTypeOverride = PenToolType.FOUNTAIN_PEN,
            )
          }
        }
        cursorX += advance
        i++
      }
      cursorX = originX
      cursorY += lineHeightDp
    }
    return out
  }

  private fun buildCharacterMicroStrokes(
    ch: Char,
    x: Float,
    baseY: Float,
    w: Float,
    h: Float,
    rng: Random,
  ): List<List<Pair<Float, Float>>> {
    fun jit(): Float = (rng.nextFloat() - 0.5f) * 1.1f
    return when {
      ch in listOf('-', '−', 'ー', '・', '•') -> listOf(
        listOf((x + jit()) to (baseY - h * 0.45f + jit()), (x + w + jit()) to (baseY - h * 0.45f + jit())),
      )
      ch.code > 0x2E80 -> {
        // Organic stylized CJK/Kana multi-stroke cadence
        val top = baseY - h * 0.9f
        listOf(
          listOf((x + jit()) to (top + h * 0.25f + jit()), (x + w + jit()) to (top + h * 0.2f + jit())),
          listOf((x + w * 0.48f + jit()) to (top + jit()), (x + w * 0.44f + jit()) to (baseY + jit()), (x + w * 0.9f + jit()) to (baseY - h * 0.12f + jit())),
        )
      }
      ch.isUpperCase() || ch.isDigit() -> {
        val top = baseY - h * 0.92f
        listOf(
          listOf(
            (x + jit()) to (baseY + jit()),
            (x + w * 0.45f + jit()) to (top + jit()),
            (x + w * 0.95f + jit()) to (baseY - h * 0.1f + jit()),
          ),
        )
      }
      else -> {
        val mid = baseY - h * 0.58f
        listOf(
          listOf(
            (x + jit()) to (mid + h * 0.25f + jit()),
            (x + w * 0.5f + jit()) to (mid + jit()),
            (x + w * 0.92f + jit()) to (baseY + jit()),
          ),
        )
      }
    }
  }
}
