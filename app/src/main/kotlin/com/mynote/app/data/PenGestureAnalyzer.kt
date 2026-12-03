package com.mynote.app.data

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/**
 * G-09: Zero-Switch Pen Gesture Analyzer.
 * Recognizes direct authoring gestures without tool switching:
 * - Downward vertical strike -> split TextBox / insert newline
 * - Upward vertical strike -> join adjacent lines / remove blank gap
 * - Enclosing loop over PDF/canvas text -> convert to highlight
 * - Sharp L-shape bracket gesture -> rectangular PDF region capture
 */
enum class ZeroSwitchGestureKind(val label: String) {
  SPLIT_NEWLINE_DOWN("下向き縦線：改行分割"),
  JOIN_LINES_UP("上向き縦線：行結合"),
  ENCLOSE_HIGHLIGHT("囲み線：ハイライト変換"),
  L_SHAPE_CAPTURE("L字ジェスチャー：範囲切り抜き"),
}

data class ZeroSwitchGestureResult(
  val kind: ZeroSwitchGestureKind,
  val boundsWorldDp: Rect,
  val anchorPointDp: Offset,
)

object PenGestureAnalyzer {

  fun detectGesture(points: List<Offset>): ZeroSwitchGestureResult? {
    if (points.size < 6) return null
    val minX = points.minOf { it.x }; val maxX = points.maxOf { it.x }
    val minY = points.minOf { it.y }; val maxY = points.maxOf { it.y }
    val width = maxX - minX
    val height = maxY - minY
    val diag = hypot(width, height)
    if (diag < 26f) return null

    val start = points.first()
    val end = points.last()
    val dx = end.x - start.x
    val dy = end.y - start.y
    val chord = hypot(dx, dy)
    var pathLen = 0f
    for (i in 1 until points.size) {
      pathLen += hypot(points[i].x - points[i - 1].x, points[i].y - points[i - 1].y)
    }

    val bounds = Rect(minX, minY, maxX, maxY)

    // 1. Nearly straight vertical stroke -> Split Down or Join Up
    if (chord > 28f && pathLen / chord <= 1.22f && abs(dy) >= abs(dx) * 3.0f) {
      return if (dy > 0f) {
        ZeroSwitchGestureResult(ZeroSwitchGestureKind.SPLIT_NEWLINE_DOWN, bounds, Offset((start.x + end.x) / 2f, (start.y + end.y) / 2f))
      } else {
        ZeroSwitchGestureResult(ZeroSwitchGestureKind.JOIN_LINES_UP, bounds, Offset((start.x + end.x) / 2f, (start.y + end.y) / 2f))
      }
    }

    // 2. L-shape corner gesture (2 nearly orthogonal segments meeting at 70..115 deg, not closed)
    if (chord > 38f && width >= 30f && height >= 30f) {
      val cornerIdx = findSharpestTurnIndex(points)
      if (cornerIdx in 2..(points.lastIndex - 2)) {
        val v1 = points[cornerIdx] - start
        val v2 = end - points[cornerIdx]
        val l1 = hypot(v1.x, v1.y)
        val l2 = hypot(v2.x, v2.y)
        if (l1 >= 24f && l2 >= 24f) {
          val dot = (v1.x * v2.x + v1.y * v2.y) / (l1 * l2)
          if (abs(dot) <= 0.34f && pathLen / (l1 + l2) <= 1.24f) {
            return ZeroSwitchGestureResult(ZeroSwitchGestureKind.L_SHAPE_CAPTURE, bounds, points[cornerIdx])
          }
        }
      }
    }

    // 3. Closed loop over region -> Enclose highlight
    if (chord <= max(36f, diag * 0.28f) && width >= 22f && height >= 14f) {
      return ZeroSwitchGestureResult(ZeroSwitchGestureKind.ENCLOSE_HIGHLIGHT, bounds, Offset((minX + maxX) / 2f, (minY + maxY) / 2f))
    }

    return null
  }

  private fun findSharpestTurnIndex(points: List<Offset>): Int {
    var bestIdx = -1
    var bestCross = 0f
    val start = points.first()
    val end = points.last()
    val chordLen = hypot(end.x - start.x, end.y - start.y).coerceAtLeast(1f)
    for (i in 2 until points.lastIndex - 1) {
      val dist = abs((end.x - start.x) * (start.y - points[i].y) - (start.x - points[i].x) * (end.y - start.y)) / chordLen
      if (dist > bestCross) {
        bestCross = dist
        bestIdx = i
      }
    }
    return bestIdx
  }
}
