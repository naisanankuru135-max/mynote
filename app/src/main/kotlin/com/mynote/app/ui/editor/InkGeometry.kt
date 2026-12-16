package com.mynote.app.ui.editor

import android.graphics.RectF
import androidx.compose.ui.geometry.Offset
import androidx.ink.brush.StockBrushes
import com.mynote.app.data.TimedStroke

/** World-space hierarchy. Conservative bounds are shared by rendering and hit testing.
 * Only an exact mesh / polygon test may remove or select a stroke. */
internal class InkGeometry(items: List<TimedStroke>) {
  val bounds = RectF()
  val boxes = Array(items.size) { RectF() }
  val markers = IntArray(items.size)
  val normal = IntArray(items.size)
  var markerCount = 0
  var normalCount = 0
  var recordable = true
  var samples = 0L

  init {
    val marker = StockBrushes.highlighter()
    for (i in items.indices) {
      val item = items[i]
      val stroke = item.stroke
      val geometry = stroke.shape.computeBoundingBox()
      val box = boxes[i]
      if (item.customBrushId != null || geometry == null || item.toolTypeOverride?.usesCustomRenderPass == true) {
        // Effects can extend beyond native meshes. Never cut a shadow, dab or texture.
        box.set(-Float.MAX_VALUE, -Float.MAX_VALUE, Float.MAX_VALUE, Float.MAX_VALUE)
        recordable = false
      } else {
        val margin = stroke.brush.size * 4f + 8f
        box.set(geometry.xMin - margin, geometry.yMin - margin, geometry.xMax + margin, geometry.yMax + margin)
      }
      bounds.union(box)
      if (stroke.brush.family == marker) markers[markerCount++] = i
      else normal[normalCount++] = i
      samples += stroke.inputs.size
    }
  }

  fun visible(i: Int, area: RectF) = RectF.intersects(boxes[i], area)
}

internal fun InkChunks.Block<TimedStroke>.index(): InkGeometry =
  geometry ?: InkGeometry(items).also { geometry = it }

internal fun prepareInk(strokes: List<TimedStroke>): List<TimedStroke> {
  val indexed = InkChunks.indexed(strokes)
  if (indexed is InkChunks) for (block in indexed.blocks) block.index()
  return indexed
}

internal fun List<TimedStroke>.visitCandidates(area: RectF, visit: (Int, TimedStroke) -> Unit) {
  if (this !is InkChunks) { forEachIndexed(visit); return }
  var offset = 0
  for (block in blocks) {
    val index = block.index()
    if (RectF.intersects(index.bounds, area)) {
      for (i in block.items.indices) if (index.visible(i, area)) visit(offset + i, block.items[i])
    }
    offset += block.items.size
  }
}

internal fun List<TimedStroke>.editNear(
  start: Offset, end: Offset, radius: Float,
  edit: (TimedStroke) -> List<TimedStroke>?,
): List<TimedStroke> {
  // A rotated eraser square can extend sqrt(2) times its radius along either axis.
  val pad = radius * 2f + 1f
  val area = RectF(minOf(start.x,end.x)-pad, minOf(start.y,end.y)-pad,
    maxOf(start.x,end.x)+pad, maxOf(start.y,end.y)+pad)
  fun change(items: List<TimedStroke>, index: InkGeometry?): List<TimedStroke>? {
    if (index != null && !RectF.intersects(index.bounds, area)) return null
    var result: MutableList<TimedStroke>? = null
    for (i in items.indices) {
      val item = items[i]
      val revised = if (index == null || index.visible(i, area)) edit(item) else null
      if (revised == null || revised.size == 1 && revised[0] === item) result?.add(item)
      else {
        val out = result ?: items.subList(0, i).toMutableList().also { result = it }
        out.addAll(revised)
      }
    }
    return result
  }
  val list = InkChunks.indexed(this)
  return if (list is InkChunks) list.transformBlocks { change(it.items, it.index()) }
    else change(list, null) ?: list
}
