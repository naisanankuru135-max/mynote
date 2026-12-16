package com.mynote.app.ui.editor

import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.RectF
import android.graphics.RenderNode
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.core.graphics.withSave
import androidx.ink.rendering.android.canvas.CanvasStrokeRenderer
import com.mynote.app.data.InkBudget
import com.mynote.app.data.TimedStroke
import java.util.IdentityHashMap

/**
 * Cache native vector draw commands, never scaled bitmaps. Each disjoint screen tile records
 * complete strokes with the same world matrix and integer clip. Nodes stay at the canvas origin
 * (including for tiles away from the origin) to preserve shader coordinates and antialiasing.
 * Each immutable block is one revision. A replacement cannot hit the previous revision.
 */
@RequiresApi(29)
internal class InkTiles {
  private class Entry(val matrix: Matrix, val tiles: List<RenderNode>, val cost: Long, var frame: Long)
  private val cache = IdentityHashMap<Any, Entry>()
  private var width = 0
  private var height = 0
  private var frame = 0L
  private var remaining = 0
  private var samples = 0L
  private var disabled = false
  internal var hits = 0
    private set
  internal val entries get() = cache.size

  fun begin(w: Int, h: Int, budget: InkBudget) {
    frame++
    if (width != w || height != h || budget.nodes == 0) cache.clear()
    width = w
    height = h
    remaining = if (disabled) 0 else budget.nodes
    samples = budget.samples
  }

  fun end() {
    val iterator = cache.values.iterator()
    while (iterator.hasNext()) if (iterator.next().frame != frame) iterator.remove()
    // Only drop references. A previously submitted frame can still reference these display lists.
  }

  fun draw(canvas: Canvas, renderer: CanvasStrokeRenderer, block: InkChunks.Block<TimedStroke>, matrix: Matrix): Boolean {
    if (remaining <= 0 || !canvas.isHardwareAccelerated || width <= 0 || height <= 0) return false
    val index = block.index()
    if (!index.recordable || index.normalCount == 0 || index.samples > samples) return false
    val saved = cache[block.token]
    val entry = if (saved != null && saved.matrix == matrix && saved.tiles.all { it.hasDisplayList() }) {
      hits++
      saved
    } else {
      val built = try {
        record(renderer, block, matrix, index)
      } catch (_: RuntimeException) {
        disabled = true
        remaining = 0
        null
      } catch (_: OutOfMemoryError) {
        cache.clear()
        disabled = true
        remaining = 0
        null
      } ?: return false
      cache[block.token] = built
      built
    }
    if (entry.tiles.size > remaining || entry.cost > samples) return false
    remaining -= entry.tiles.size
    samples -= entry.cost
    entry.frame = frame
    for (node in entry.tiles) canvas.drawRenderNode(node)
    return true
  }

  private fun record(renderer: CanvasStrokeRenderer, block: InkChunks.Block<TimedStroke>,
    matrix: Matrix, index: InkGeometry): Entry? {
    val edge = 640
    val cols = (width + edge - 1) / edge
    val rows = (height + edge - 1) / edge
    if (cols * rows !in 1..256) return null
    val groups = arrayOfNulls<MutableList<Int>>(cols * rows)
    val rect = RectF()
    var count = 0
    var cost = 0L
    for (n in 0 until index.normalCount) {
      val i = index.normal[n]
      matrix.mapRect(rect, index.boxes[i])
      if (!rect.intersect(0f, 0f, width.toFloat(), height.toFloat())) continue
      for (row in rect.top.toInt()/edge..minOf(rows-1, rect.bottom.toInt()/edge)) {
        for (col in rect.left.toInt()/edge..minOf(cols-1, rect.right.toInt()/edge)) {
          val key = row * cols + col
          val group = groups[key] ?: ArrayList<Int>().also { groups[key] = it; count++ }
          cost += block.items[i].stroke.inputs.size
          if (cost > samples || count > remaining) return null
          group.add(i)
        }
      }
    }
    if (count == 0) return null
    val tiles = ArrayList<RenderNode>(count)
    for (key in groups.indices) {
      val group = groups[key] ?: continue
      val left = key % cols * edge
      val top = key / cols * edge
      val node = RenderNode("MyNote ink tile")
      node.setPosition(0, 0, width, height)
      node.setClipToBounds(false)
      val recording = node.beginRecording()
      try {
        recording.clipRect(left, top, minOf(left + edge, width), minOf(top + edge, height))
        recording.withSave {
          concat(matrix)
          for (i in group) renderer.draw(canvas = this, stroke = block.items[i].stroke, strokeToScreenTransform = matrix)
        }
      } finally {
        node.endRecording()
      }
      tiles += node
    }
    return Entry(Matrix(matrix), tiles, cost, frame)
  }
}
