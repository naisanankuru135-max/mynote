package com.mynote.app.ui.editor

import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.RectF
import android.graphics.RenderNode
import androidx.annotation.RequiresApi
import androidx.core.graphics.withSave
import androidx.ink.rendering.android.canvas.CanvasStrokeRenderer
import com.mynote.app.data.InkBudget
import com.mynote.app.data.TimedStroke
import java.util.IdentityHashMap

/**
 * Cache native vector draw commands, never scaled bitmaps. Each run is owned by a screen
 * tile. A stroke crossing the boundary is recorded only once, in full, with a conservative
 * overlap. Do not clip paths or reorder intersecting ink even where adjacent tiles overlap.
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
    val edge = 640f
    val rect = RectF()
    val owner = RectF()
    // Keep chronological runs. Switching tiles closes a run instead of sorting by tile,
    // which could change the colour where semi-transparent strokes cross.
    val tiles = ArrayList<RenderNode>()
    var cost = 0L
    var start = 0
    while (start < index.normalCount) {
      val first = index.normal[start]
      matrix.mapRect(rect, index.boxes[first])
      if (!rect.intersect(0f, 0f, width.toFloat(), height.toFloat())) { start++; continue }
      if (tiles.size >= remaining) { remaining = 0; return null }
      val left = (rect.centerX() / edge).toInt() * edge
      val top = (rect.centerY() / edge).toInt() * edge
      owner.set(left, top, left + edge, top + edge)
      val node = RenderNode("MyNote ink tile")
      node.setPosition(0, 0, width, height)
      node.setClipToBounds(false)
      val recording = node.beginRecording()
      try {
        while (start < index.normalCount) {
          val i = index.normal[start]
          matrix.mapRect(rect, index.boxes[i])
          if (!rect.intersect(0f, 0f, width.toFloat(), height.toFloat())) { start++; continue }
          if (i != first && !RectF.intersects(owner, rect)) break
          val stroke = block.items[i].stroke
          cost += stroke.inputs.size
          recording.withSave {
            concat(matrix)
            renderer.draw(canvas = this, stroke = stroke, strokeToScreenTransform = matrix)
          }
          start++
        }
      } finally {
        node.endRecording()
      }
      tiles += node
    }
    if (tiles.isEmpty()) return null
    return Entry(Matrix(matrix), tiles, cost, frame)
  }
}
