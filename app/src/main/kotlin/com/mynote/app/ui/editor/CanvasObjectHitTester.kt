package com.mynote.app.ui.editor

import com.mynote.app.data.ImageItem
import com.mynote.app.data.PageObjects
import com.mynote.app.data.ShapeItem
import com.mynote.app.data.ShapeType
import com.mynote.app.data.StickyNoteItem
import com.mynote.app.data.TableItem
import com.mynote.app.data.TapeItem
import com.mynote.app.data.TextBoxItem
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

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

  private fun estimateWrappedLines(text: String, maxWidthDp: Float, fontSizeSp: Float): Int {
    if (text.isEmpty()) return 1
    val safeW = maxWidthDp.coerceAtLeast(32f)
    val safeFont = fontSizeSp.coerceAtLeast(8f)
    var totalLines = 0
    for (para in text.replace("\r\n", "\n").split('\n')) {
      if (para.isEmpty()) {
        totalLines += 1
        continue
      }
      var curWidth = 0f
      var paraLines = 1
      for (ch in para) {
        val chW = when {
          ch == ' ' -> safeFont * 0.34f
          ch.code >= 0x2E80 -> safeFont * 1.02f
          else -> safeFont * 0.58f
        }
        if (curWidth > 0f && curWidth + chW > safeW) {
          paraLines += 1
          curWidth = chW
        } else {
          curWidth += chW
        }
      }
      totalLines += paraLines
    }
    return totalLines.coerceAtLeast(1)
  }

  fun boundsOf(item: TextBoxItem): WorldBounds {
    val w = item.widthDp.coerceAtLeast(60f)
    val lineCount = estimateWrappedLines(item.text, w - 16f, item.fontSizeSp)
    val h = maxOf(40f, lineCount * item.fontSizeSp * 1.45f + 18f)
    return WorldBounds(item.x, item.y, item.x + w, item.y + h)
  }

  fun boundsOf(item: StickyNoteItem): WorldBounds {
    val w = if (item.isExpanded) item.widthDp.coerceIn(150f, 520f) else minOf(item.widthDp.coerceAtLeast(150f), 180f)
    val estimatedH = if (item.isExpanded) {
      val bodyLines = if (item.body.isNotBlank()) estimateWrappedLines(item.body, w - 24f, 12f).coerceIn(1, 20) else 0
      maxOf(68f, 44f + bodyLines * 17f)
    } else {
      44f
    }
    val h = if (item.isExpanded && item.heightDp > 44f) maxOf(item.heightDp, estimatedH) else estimatedH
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
    objects.images.asReversed().firstOrNull { hitsImage(it, worldX, worldY, slopDp) }?.let {
      return HitCanvasObject(it.id, CanvasObjectKind.IMAGE, boundsOf(it))
    }
    objects.shapes.asReversed().firstOrNull { hitsShape(it, worldX, worldY, slopDp) }?.let {
      return HitCanvasObject(it.id, CanvasObjectKind.SHAPE, boundsOf(it))
    }
    return null
  }

  private fun hitsImage(item: ImageItem, x: Float, y: Float, slopDp: Float): Boolean {
    val b = boundsOf(item)
    val deg = item.rotationDegrees % 360f
    if (deg == 0f) return b.contains(x, y, slopDp)
    val cx = (b.left + b.right) * 0.5f
    val cy = (b.top + b.bottom) * 0.5f
    val rad = Math.toRadians((-deg).toDouble())
    val cosA = cos(rad).toFloat()
    val sinA = sin(rad).toFloat()
    val dx = x - cx
    val dy = y - cy
    val lx = cx + dx * cosA - dy * sinA
    val ly = cy + dx * sinA + dy * cosA
    return b.contains(lx, ly, slopDp)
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
