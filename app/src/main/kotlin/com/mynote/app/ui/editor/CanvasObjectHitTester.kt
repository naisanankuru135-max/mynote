package com.mynote.app.ui.editor

import com.mynote.app.data.ImageItem
import com.mynote.app.data.PageObjects
import com.mynote.app.data.ShapeItem
import com.mynote.app.data.ShapeType
import com.mynote.app.data.StickyNoteItem
import com.mynote.app.data.TableItem
import com.mynote.app.data.TapeItem
import com.mynote.app.data.TextBoxItem
import kotlin.math.hypot

enum class CanvasObjectKind {
  IMAGE,
  TABLE,
  SHAPE,
  TEXT_BOX,
  STICKY_NOTE,
  TAPE,
}

data class WorldBounds(
  val left: Float,
  val top: Float,
  val right: Float,
  val bottom: Float,
) {
  val width: Float get() = (right - left).coerceAtLeast(0f)
  val height: Float get() = (bottom - top).coerceAtLeast(0f)

  fun contains(x: Float, y: Float, slop: Float = 0f): Boolean =
    x >= left - slop && x <= right + slop && y >= top - slop && y <= bottom + slop
}

data class HitCanvasObject(
  val id: String,
  val kind: CanvasObjectKind,
  val bounds: WorldBounds,
)

/**
 * Pure Kotlin hit-tester and bounding-box resolver for all 6 page object types.
 */
object CanvasObjectHitTester {

  fun boundsOf(item: ImageItem): WorldBounds =
    WorldBounds(item.x, item.y, item.x + item.widthDp.coerceAtLeast(36f), item.y + item.heightDp.coerceAtLeast(36f))

  fun boundsOf(item: TableItem): WorldBounds =
    WorldBounds(
      item.x,
      item.y,
      item.x + (item.cols * item.cellWidthDp).coerceAtLeast(48f),
      item.y + (item.rows * item.cellHeightDp).coerceAtLeast(32f),
    )

  fun boundsOf(item: ShapeItem): WorldBounds {
    val l = minOf(item.x1, item.x2)
    val t = minOf(item.y1, item.y2)
    val r = maxOf(item.x1, item.x2)
    val b = maxOf(item.y1, item.y2)
    val padX = if ((r - l) < 24f) (24f - (r - l)) * 0.5f else 0f
    val padY = if ((b - t) < 24f) (24f - (b - t)) * 0.5f else 0f
    return WorldBounds(l - padX, t - padY, r + padX, b + padY)
  }

  fun boundsOf(item: TextBoxItem): WorldBounds {
    val lineCount = item.text.lines().size.coerceAtLeast(1)
    val w = item.widthDp.coerceAtLeast(60f)
    val h = maxOf(40f, lineCount * item.fontSizeSp * 1.45f + 16f)
    return WorldBounds(item.x, item.y, item.x + w, item.y + h)
  }

  fun boundsOf(item: StickyNoteItem): WorldBounds {
    val w = if (item.isExpanded) 220f else 150f
    val bodyLines = if (item.isExpanded && item.body.isNotBlank()) item.body.lines().size.coerceIn(1, 8) else 0
    val h = if (item.isExpanded) maxOf(68f, 44f + bodyLines * 18f) else 44f
    return WorldBounds(item.x, item.y, item.x + w, item.y + h)
  }

  fun boundsOf(item: TapeItem): WorldBounds =
    WorldBounds(item.x, item.y, item.x + item.widthDp.coerceAtLeast(36f), item.y + item.heightDp.coerceAtLeast(24f))

  fun findById(objects: PageObjects, id: String?): HitCanvasObject? {
    if (id.isNullOrBlank()) return null
    objects.tapes.firstOrNull { it.id == id }?.let { return HitCanvasObject(it.id, CanvasObjectKind.TAPE, boundsOf(it)) }
    objects.stickyNotes.firstOrNull { it.id == id }?.let { return HitCanvasObject(it.id, CanvasObjectKind.STICKY_NOTE, boundsOf(it)) }
    objects.textBoxes.firstOrNull { it.id == id }?.let { return HitCanvasObject(it.id, CanvasObjectKind.TEXT_BOX, boundsOf(it)) }
    objects.tables.firstOrNull { it.id == id }?.let { return HitCanvasObject(it.id, CanvasObjectKind.TABLE, boundsOf(it)) }
    objects.images.firstOrNull { it.id == id }?.let { return HitCanvasObject(it.id, CanvasObjectKind.IMAGE, boundsOf(it)) }
    objects.shapes.firstOrNull { it.id == id }?.let { return HitCanvasObject(it.id, CanvasObjectKind.SHAPE, boundsOf(it)) }
    return null
  }

  /**
   * Visual top-to-bottom hit test:
   * Tape -> StickyNote -> TextBox -> Table -> Image -> Shape.
   */
  fun hitTest(
    objects: PageObjects,
    worldX: Float,
    worldY: Float,
    slopDp: Float = 8f,
  ): HitCanvasObject? {
    objects.tapes.asReversed().firstOrNull { boundsOf(it).contains(worldX, worldY, slopDp) }?.let {
      return HitCanvasObject(it.id, CanvasObjectKind.TAPE, boundsOf(it))
    }
    objects.stickyNotes.asReversed().firstOrNull { boundsOf(it).contains(worldX, worldY, slopDp) }?.let {
      return HitCanvasObject(it.id, CanvasObjectKind.STICKY_NOTE, boundsOf(it))
    }
    objects.textBoxes.asReversed().firstOrNull { boundsOf(it).contains(worldX, worldY, slopDp) }?.let {
      return HitCanvasObject(it.id, CanvasObjectKind.TEXT_BOX, boundsOf(it))
    }
    objects.tables.asReversed().firstOrNull { boundsOf(it).contains(worldX, worldY, slopDp) }?.let {
      return HitCanvasObject(it.id, CanvasObjectKind.TABLE, boundsOf(it))
    }
    objects.images.asReversed().firstOrNull { boundsOf(it).contains(worldX, worldY, slopDp) }?.let {
      return HitCanvasObject(it.id, CanvasObjectKind.IMAGE, boundsOf(it))
    }
    objects.shapes.asReversed().firstOrNull { hitsShape(it, worldX, worldY, slopDp) }?.let {
      return HitCanvasObject(it.id, CanvasObjectKind.SHAPE, boundsOf(it))
    }
    return null
  }

  private fun hitsShape(s: ShapeItem, x: Float, y: Float, slopDp: Float): Boolean {
    if (s.type == ShapeType.LINE || s.type == ShapeType.ARROW) {
      val tol = maxOf(14f, s.strokeWidthDp + slopDp)
      return distanceToSegment(x, y, s.x1, s.y1, s.x2, s.y2) <= tol
    }
    return boundsOf(s).contains(x, y, slopDp)
  }

  internal fun distanceToSegment(
    px: Float,
    py: Float,
    x1: Float,
    y1: Float,
    x2: Float,
    y2: Float,
  ): Float {
    val dx = x2 - x1
    val dy = y2 - y1
    val lenSq = dx * dx + dy * dy
    if (lenSq <= 1e-6f) return hypot(px - x1, py - y1)
    val t = (((px - x1) * dx + (py - y1) * dy) / lenSq).coerceIn(0f, 1f)
    val projX = x1 + t * dx
    val projY = y1 + t * dy
    return hypot(px - projX, py - projY)
  }
}
