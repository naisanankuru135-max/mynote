package com.mynote.app.data

import kotlin.math.max
import kotlin.math.min

/**
 * C-23 / C-07: Pure-Kotlin object & group alignment, spacing distribution, and flip transformations.
 */
enum class ObjectAlignMode(val label: String) {
  LEFT("左揃え"),
  CENTER_H("左右中央"),
  RIGHT("右揃え"),
  TOP("上揃え"),
  CENTER_V("上下中央"),
  BOTTOM("下揃え"),
  DISTRIBUTE_H("水平等間隔"),
  DISTRIBUTE_V("垂直等間隔"),
}

data class ObjectBoundsDp(
  val key: String,
  val kind: String,
  val id: String,
  val left: Float,
  val top: Float,
  val right: Float,
  val bottom: Float,
) {
  val width: Float get() = (right - left).coerceAtLeast(1f)
  val height: Float get() = (bottom - top).coerceAtLeast(1f)
  val centerX: Float get() = (left + right) / 2f
  val centerY: Float get() = (top + bottom) / 2f
}

object ObjectLayoutHelper {

  fun collectBounds(objects: PageObjects, groupId: String? = null, targetIds: Set<String> = emptySet()): List<ObjectBoundsDp> {
    val out = mutableListOf<ObjectBoundsDp>()
    fun matches(id: String, grp: String?): Boolean {
      if (targetIds.isNotEmpty()) return id in targetIds
      if (groupId != null) return grp == groupId
      return true
    }
    objects.shapes.filter { matches(it.id, it.groupId) }.forEach { s ->
      out += ObjectBoundsDp("SHAPE:${s.id}", "SHAPE", s.id, min(s.x1, s.x2), min(s.y1, s.y2), max(s.x1, s.x2), max(s.y1, s.y2))
    }
    objects.images.filter { matches(it.id, it.groupId) }.forEach { img ->
      val rad=Math.toRadians(img.rotationDegrees.toDouble())
      val c=kotlin.math.abs(kotlin.math.cos(rad)).toFloat()
      val s=kotlin.math.abs(kotlin.math.sin(rad)).toFloat()
      val dx=(img.widthDp*(1-c)-img.heightDp*s)/2
      val dy=(img.heightDp*(1-c)-img.widthDp*s)/2
      out += ObjectBoundsDp("IMAGE:${img.id}", "IMAGE", img.id, img.x+dx, img.y+dy, img.x + img.widthDp-dx, img.y + img.heightDp-dy)
    }
    objects.textBoxes.filter { matches(it.id, it.groupId) }.forEach { tb ->
      out += ObjectBoundsDp("TEXT:${tb.id}", "TEXT", tb.id, tb.x, tb.y, tb.x + tb.widthDp, tb.y + max(36f, tb.fontSizeSp * 2.2f))
    }
    objects.stickyNotes.filter { matches(it.id, it.groupId) }.forEach { sn ->
      val h = if (sn.heightDp > 0f) sn.heightDp else 120f
      out += ObjectBoundsDp("STICKY:${sn.id}", "STICKY", sn.id, sn.x, sn.y, sn.x + sn.widthDp, sn.y + h)
    }
    objects.tables.filter { matches(it.id, it.groupId) }.forEach { tbl ->
      out += ObjectBoundsDp("TABLE:${tbl.id}", "TABLE", tbl.id, tbl.x, tbl.y, tbl.x + tbl.cols * tbl.cellWidthDp, tbl.y + tbl.rows * tbl.cellHeightDp)
    }
    objects.tapes.filter { matches(it.id, it.groupId) }.forEach { t ->
      out += ObjectBoundsDp("TAPE:${t.id}", "TAPE", t.id, t.x, t.y, t.x + t.widthDp, t.y + t.heightDp)
    }
    return out
  }

  /**
   * Computes per-object translation deltas (dxDp, dyDp) keyed by `"<KIND>:<id>"`.
   */
  fun computeAlignDeltas(
    bounds: List<ObjectBoundsDp>,
    mode: ObjectAlignMode,
    reference:ObjectBoundsDp?=null,
  ): Map<String, Pair<Float, Float>> {
    if (bounds.isEmpty() || bounds.size < 2 && reference==null) return emptyMap()
    val minLeft = reference?.left ?: bounds.minOf { it.left }
    val maxRight = reference?.right ?: bounds.maxOf { it.right }
    val minTop = reference?.top ?: bounds.minOf { it.top }
    val maxBottom = reference?.bottom ?: bounds.maxOf { it.bottom }
    val midX = (minLeft + maxRight) / 2f
    val midY = (minTop + maxBottom) / 2f

    return when (mode) {
      ObjectAlignMode.LEFT -> bounds.associate { it.key to (minLeft - it.left to 0f) }
      ObjectAlignMode.CENTER_H -> bounds.associate { it.key to (midX - it.centerX to 0f) }
      ObjectAlignMode.RIGHT -> bounds.associate { it.key to (maxRight - it.right to 0f) }
      ObjectAlignMode.TOP -> bounds.associate { it.key to (0f to minTop - it.top) }
      ObjectAlignMode.CENTER_V -> bounds.associate { it.key to (0f to midY - it.centerY) }
      ObjectAlignMode.BOTTOM -> bounds.associate { it.key to (0f to maxBottom - it.bottom) }
      ObjectAlignMode.DISTRIBUTE_H -> {
        if (bounds.size < 3) return emptyMap()
        val sorted = bounds.sortedBy { it.left }
        val totalSpan = maxRight - minLeft
        val occupied = sorted.sumOf { it.width.toDouble() }.toFloat()
        val gap = (totalSpan - occupied) / (sorted.size - 1)
        var cursor = minLeft
        val map = mutableMapOf<String, Pair<Float, Float>>()
        for (item in sorted) {
          map[item.key] = (cursor - item.left) to 0f
          cursor += item.width + gap
        }
        map
      }
      ObjectAlignMode.DISTRIBUTE_V -> {
        if (bounds.size < 3) return emptyMap()
        val sorted = bounds.sortedBy { it.top }
        val totalSpan = maxBottom - minTop
        val occupied = sorted.sumOf { it.height.toDouble() }.toFloat()
        val gap = (totalSpan - occupied) / (sorted.size - 1)
        var cursor = minTop
        val map = mutableMapOf<String, Pair<Float, Float>>()
        for (item in sorted) {
          map[item.key] = 0f to (cursor - item.top)
          cursor += item.height + gap
        }
        map
      }
    }
  }

  fun applyDeltas(objects: PageObjects, deltas: Map<String, Pair<Float, Float>>): PageObjects {
    if (deltas.isEmpty()) return objects
    return objects.copy(
      shapes = objects.shapes.map { s ->
        val d = deltas["SHAPE:${s.id}"] ?: return@map s
        s.copy(x1 = s.x1 + d.first, y1 = s.y1 + d.second, x2 = s.x2 + d.first, y2 = s.y2 + d.second)
      },
      images = objects.images.map { img ->
        val d = deltas["IMAGE:${img.id}"] ?: return@map img
        img.copy(x = img.x + d.first, y = img.y + d.second)
      },
      textBoxes = objects.textBoxes.map { tb ->
        val d = deltas["TEXT:${tb.id}"] ?: return@map tb
        tb.copy(x = tb.x + d.first, y = tb.y + d.second)
      },
      stickyNotes = objects.stickyNotes.map { sn ->
        val d = deltas["STICKY:${sn.id}"] ?: return@map sn
        sn.copy(x = sn.x + d.first, y = sn.y + d.second)
      },
      tables = objects.tables.map { tbl ->
        val d = deltas["TABLE:${tbl.id}"] ?: return@map tbl
        tbl.copy(x = tbl.x + d.first, y = tbl.y + d.second)
      },
      tapes = objects.tapes.map { t ->
        val d = deltas["TAPE:${t.id}"] ?: return@map t
        t.copy(x = t.x + d.first, y = t.y + d.second)
      },
    )
  }

  fun flipShape(shape: ShapeItem, horizontal: Boolean): ShapeItem = if (horizontal) {
    shape.copy(
      x1 = shape.x2,
      x2 = shape.x1,
      points = shape.points.map { NormalizedPoint(1f - it.x, it.y) },
    )
  } else {
    shape.copy(
      y1 = shape.y2,
      y2 = shape.y1,
      points = shape.points.map { NormalizedPoint(it.x, 1f - it.y) },
    )
  }
}
