package com.mynote.app.data

import androidx.compose.ui.geometry.Rect
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * G-02: Smart Ink Reflow Engine.
 * Groups handwritten strokes into paragraph-aware word clusters and wraps them dynamically
 * when the user drags the selection width handle or rotates the screen.
 */
object SmartInkReflowEngine {

  data class WordCluster(
    val strokeIndices: List<Int>,
    val bounds: Rect,
    val paragraphIndex: Int,
  )

  data class ReflowPlacement(
    val cluster: WordCluster,
    val dx: Float,
    val dy: Float,
  )

  /**
   * Clusters bounding boxes into horizontal lines, paragraphs, and word groups.
   */
  fun clusterBoxesIntoParagraphWords(boxes: List<Rect>): List<WordCluster> {
    val indexed = boxes.mapIndexedNotNull { idx, r -> if (r == Rect.Zero) null else idx to r }
    if (indexed.isEmpty()) return emptyList()

    val sortedH = indexed.map { it.second.height.coerceAtLeast(8f) }.sorted()
    val medianH = sortedH[sortedH.size / 2].coerceIn(10f, 120f)
    val lineYGapTol = medianH * 0.72f

    // Step 1: Partition into visual reading lines
    val lines = mutableListOf<MutableList<Pair<Int, Rect>>>()
    indexed.sortedBy { it.second.center.y }.forEach { pair ->
      val cy = pair.second.center.y
      val existing = lines.firstOrNull { line ->
        val avgY = line.map { it.second.center.y }.average().toFloat()
        abs(cy - avgY) <= lineYGapTol
      }
      if (existing != null) existing += pair else lines += mutableListOf(pair)
    }
    lines.sortBy { line -> line.map { it.second.center.y }.average() }

    // Step 2: Assign paragraph indices when vertical spacing exceeds 1.7 * medianH
    val lineTops = lines.map { line -> line.minOf { it.second.top } }
    val lineBottoms = lines.map { line -> line.maxOf { it.second.bottom } }
    val paraIndices = IntArray(lines.size)
    var currentPara = 0
    for (i in 1 until lines.size) {
      val vGap = lineTops[i] - lineBottoms[i - 1]
      if (vGap > medianH * 1.45f) currentPara++
      paraIndices[i] = currentPara
    }

    // Step 3: Within each line, join overlapping/tightly-spaced strokes into indivisible word/character clusters
    val wordGapThreshold = (medianH * 0.42f).coerceIn(8f, 36f)
    val clusters = mutableListOf<WordCluster>()
    lines.forEachIndexed { lineIdx, line ->
      val sortedX = line.sortedBy { it.second.left }
      var curIndices = mutableListOf(sortedX.first().first)
      var curBox = sortedX.first().second
      for (i in 1 until sortedX.size) {
        val (sIdx, r) = sortedX[i]
        val gap = r.left - curBox.right
        if (gap <= wordGapThreshold) {
          curIndices += sIdx
          curBox = Rect(
            min(curBox.left, r.left),
            min(curBox.top, r.top),
            max(curBox.right, r.right),
            max(curBox.bottom, r.bottom),
          )
        } else {
          clusters += WordCluster(curIndices.toList(), curBox, paraIndices[lineIdx])
          curIndices = mutableListOf(sIdx)
          curBox = r
        }
      }
      clusters += WordCluster(curIndices.toList(), curBox, paraIndices[lineIdx])
    }
    return clusters
  }

  /**
   * Computes translation deltas `(dx, dy)` wrapping word clusters to stay within [targetWidthDp].
   */
  fun computeReflowPlacements(
    clusters: List<WordCluster>,
    targetWidthDp: Float,
    originLeftDp: Float? = null,
    originTopDp: Float? = null,
    wordGapDp: Float = 12f,
    lineSpacingMultiplier: Float = 1.38f,
  ): List<ReflowPlacement> {
    if (clusters.isEmpty()) return emptyList()
    val startX = originLeftDp ?: clusters.minOf { it.bounds.left }
    val startY = originTopDp ?: clusters.minOf { it.bounds.top }
    val maxRight = startX + targetWidthDp.coerceAtLeast(120f)
    val medianH = clusters.map { it.bounds.height.coerceAtLeast(10f) }.sorted().let { it[it.size / 2] }
    val rowStep = (medianH * lineSpacingMultiplier).coerceAtLeast(22f)

    var cursorX = startX
    var baselineTopY = startY
    var prevPara = clusters.first().paragraphIndex
    val placements = ArrayList<ReflowPlacement>(clusters.size)

    clusters.forEach { cluster ->
      if (cluster.paragraphIndex != prevPara) {
        baselineTopY += rowStep * 1.45f
        cursorX = startX
        prevPara = cluster.paragraphIndex
      }
      val w = cluster.bounds.width.coerceAtLeast(4f)
      if (cursorX > startX && cursorX + w > maxRight) {
        cursorX = startX
        baselineTopY += rowStep
      }
      val dx = cursorX - cluster.bounds.left
      val dy = baselineTopY - cluster.bounds.top
      placements += ReflowPlacement(cluster, dx, dy)
      cursorX += w + wordGapDp
    }
    return placements
  }

  /**
   * Reflows handwritten [strokes] cleanly into [targetWidthDp].
   */
  fun reflowTimedStrokes(
    strokes: List<TimedStroke>,
    targetWidthDp: Float,
  ): List<TimedStroke> {
    if (strokes.size <= 1) return strokes
    val boxes = strokes.map { ts ->
      val b = ts.stroke.shape.computeBoundingBox()
      if (b == null) Rect.Zero else Rect(b.xMin, b.yMin, b.xMax, b.yMax)
    }
    val clusters = clusterBoxesIntoParagraphWords(boxes)
    if (clusters.isEmpty()) return strokes

    val placements = computeReflowPlacements(clusters, targetWidthDp)
    val deltaByStroke = HashMap<Int, Pair<Float, Float>>(strokes.size)
    placements.forEach { p ->
      p.cluster.strokeIndices.forEach { sIdx ->
        deltaByStroke[sIdx] = p.dx to p.dy
      }
    }
    return strokes.mapIndexed { idx, ts ->
      val d = deltaByStroke[idx]
      if (d == null || (abs(d.first) < 0.5f && abs(d.second) < 0.5f)) ts
      else StrokeTransform.transform(ts, dx = d.first, dy = d.second)
    }
  }
}
