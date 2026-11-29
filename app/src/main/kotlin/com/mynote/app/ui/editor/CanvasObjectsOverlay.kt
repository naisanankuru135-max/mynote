package com.mynote.app.ui.editor

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.StickyNote2
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DragIndicator
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke as ComposeStroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mynote.app.data.PageObjects
import com.mynote.app.data.ShapeItem
import com.mynote.app.data.ShapeType
import com.mynote.app.data.StickyNoteItem
import com.mynote.app.data.TableItem
import com.mynote.app.data.TapeItem
import com.mynote.app.data.TextBoxItem
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

data class LaserPoint(
  val worldPos: Offset,
  val createdAtMs: Long,
)

/**
 * Renders and handles interactions for structured page objects (Shapes, Memorization Tapes,
 * TextBoxes, Collapsible Sticky Notes, Tables with direct per-cell input), plus transient
 * Lasso selection, Vertical Space insertion guides, and Laser Pointer trails.
 */
@Composable
fun CanvasObjectsOverlay(
  objects: PageObjects,
  camera: CanvasCamera,
  activeTool: EditorTool,
  isReadingMode: Boolean,
  previewShape: ShapeItem?,
  previewTape: Rect?,
  lassoWorldPoints: List<Offset>,
  selectedStrokeBoundsWorld: Rect?,
  verticalSpaceGuideYDp: Float?,
  verticalSpaceDeltaYDp: Float,
  laserPoints: List<LaserPoint>,
  laserNowMs: Long,
  laserDurationMs: Long,
  onToggleTapeReveal: (String) -> Unit,
  onDeleteTape: (String) -> Unit,
  onMoveTextBox: (String, Float, Float) -> Unit,
  onMoveTextBoxEnd: () -> Unit,
  onEditTextBox: (TextBoxItem) -> Unit,
  onMoveStickyNote: (String, Float, Float) -> Unit,
  onMoveStickyNoteEnd: () -> Unit,
  onToggleStickyExpand: (String) -> Unit,
  onEditStickyNote: (StickyNoteItem) -> Unit,
  onMoveTable: (String, Float, Float) -> Unit,
  onMoveTableEnd: () -> Unit,
  onEditTableCell: (tableId: String, row: Int, col: Int) -> Unit,
  onDeleteTable: (String) -> Unit,
  onDeleteShape: (String) -> Unit,
  onMoveLassoSelection: (dxDp: Float, dyDp: Float) -> Unit,
  onMoveLassoSelectionEnd: () -> Unit,
  onDuplicateLassoSelection: () -> Unit,
  onDeleteLassoSelection: () -> Unit,
  onClearLassoSelection: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val density = LocalDensity.current.density
  val scale = camera.zoom * density
  val currentScale by rememberUpdatedState(scale)
  val currentOnMoveLasso by rememberUpdatedState(onMoveLassoSelection)
  val currentOnMoveLassoEnd by rememberUpdatedState(onMoveLassoSelectionEnd)

  Box(modifier = modifier.fillMaxSize()) {
    // 1. Vector Shapes, Preview Shape, Preview Tape, Lasso Path, Selection Box, Vertical Space Guide, Laser
    Canvas(modifier = Modifier.fillMaxSize()) {
      objects.shapes.forEach { shape ->
        drawShapeItem(shape, camera, density)
      }
      previewShape?.let { drawShapeItem(it, camera, density) }

      previewTape?.let { rect ->
        val tl = camera.worldToScreenPoint(Offset(rect.left, rect.top), density)
        drawRect(
          color = Color(0xFF26A69A).copy(alpha = 0.65f),
          topLeft = tl,
          size = Size(rect.width * scale, rect.height * scale),
        )
      }

      if (lassoWorldPoints.size >= 2) {
        val path = Path()
        lassoWorldPoints.forEachIndexed { idx, wp ->
          val sp = camera.worldToScreenPoint(wp, density)
          if (idx == 0) path.moveTo(sp.x, sp.y) else path.lineTo(sp.x, sp.y)
        }
        drawPath(
          path = path,
          color = Color(0xFF1565C0),
          style = ComposeStroke(
            width = 2.5f * density,
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f)),
          ),
        )
      }

      selectedStrokeBoundsWorld?.let { bounds ->
        val tl = camera.worldToScreenPoint(Offset(bounds.left, bounds.top), density)
        val br = camera.worldToScreenPoint(Offset(bounds.right, bounds.bottom), density)
        drawRect(
          color = Color(0xFF1565C0),
          topLeft = tl,
          size = Size((br.x - tl.x).coerceAtLeast(16f), (br.y - tl.y).coerceAtLeast(16f)),
          style = ComposeStroke(
            width = 2f * density,
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f)),
          ),
        )
      }

      verticalSpaceGuideYDp?.let { splitY ->
        val sy = splitY * scale + camera.panY
        val targetSy = (splitY + verticalSpaceDeltaYDp) * scale + camera.panY
        if (verticalSpaceDeltaYDp != 0f) {
          drawRect(
            color = Color(0xFF2962FF).copy(alpha = 0.14f),
            topLeft = Offset(0f, minOf(sy, targetSy)),
            size = Size(size.width, kotlin.math.abs(targetSy - sy)),
          )
        }
        drawLine(
          color = Color(0xFF2962FF),
          start = Offset(0f, targetSy),
          end = Offset(size.width, targetSy),
          strokeWidth = 2.5f * density,
          pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 8f)),
        )
      }

      if (laserPoints.size >= 2) {
        for (i in 1 until laserPoints.size) {
          val p0 = laserPoints[i - 1]
          val p1 = laserPoints[i]
          val age = (laserNowMs - p1.createdAtMs).coerceAtLeast(0L)
          if (age >= laserDurationMs) continue
          val alpha = (1f - age.toFloat() / laserDurationMs.toFloat()).coerceIn(0f, 1f)
          val sp0 = camera.worldToScreenPoint(p0.worldPos, density)
          val sp1 = camera.worldToScreenPoint(p1.worldPos, density)
          drawLine(
            color = Color(0xFFFF1744).copy(alpha = alpha * 0.45f),
            start = sp0,
            end = sp1,
            strokeWidth = 10f * density,
            cap = StrokeCap.Round,
          )
          drawLine(
            color = Color(0xFFFFEBEE).copy(alpha = alpha),
            start = sp0,
            end = sp1,
            strokeWidth = 3.5f * density,
            cap = StrokeCap.Round,
          )
        }
      }
    }

    val allowObjectEdit = !isReadingMode && activeTool != EditorTool.PEN && activeTool != EditorTool.ERASER
    val allowStickyExpand = activeTool != EditorTool.PEN && activeTool != EditorTool.ERASER

    // 2. Tables with direct per-cell text editing
    objects.tables.forEach { table ->
      TableOverlayItem(
        table = table,
        camera = camera,
        density = density,
        interactive = !isReadingMode && (activeTool == EditorTool.PAN || activeTool == EditorTool.ERASER || activeTool == EditorTool.LASSO),
        canEditCells = allowObjectEdit,
        isEraser = activeTool == EditorTool.ERASER,
        onMove = { dxDp, dyDp -> onMoveTable(table.id, dxDp, dyDp) },
        onMoveEnd = onMoveTableEnd,
        onEditCell = { r, c -> onEditTableCell(table.id, r, c) },
        onDelete = { onDeleteTable(table.id) },
      )
    }

    // 3. Text Boxes
    objects.textBoxes.forEach { tb ->
      TextBoxOverlayItem(
        item = tb,
        camera = camera,
        density = density,
        canEdit = allowObjectEdit,
        onMove = { dxDp, dyDp -> onMoveTextBox(tb.id, dxDp, dyDp) },
        onMoveEnd = onMoveTextBoxEnd,
        onClick = { onEditTextBox(tb) },
      )
    }

    // 4. Collapsible Sticky Notes
    objects.stickyNotes.forEach { sn ->
      StickyNoteOverlayItem(
        item = sn,
        camera = camera,
        density = density,
        canDragAndEdit = allowObjectEdit,
        canToggleExpand = allowStickyExpand,
        onMove = { dxDp, dyDp -> onMoveStickyNote(sn.id, dxDp, dyDp) },
        onMoveEnd = onMoveStickyNoteEnd,
        onToggleExpand = { onToggleStickyExpand(sn.id) },
        onEdit = { onEditStickyNote(sn) },
      )
    }

    // 5. Memorization Tapes (always tappable to reveal/hide in study & reading modes!)
    objects.tapes.forEach { tape ->
      TapeOverlayItem(
        tape = tape,
        camera = camera,
        density = density,
        isEraser = activeTool == EditorTool.ERASER,
        onTap = {
          if (activeTool == EditorTool.ERASER) onDeleteTape(tape.id) else onToggleTapeReveal(tape.id)
        },
      )
    }

    // 6. Shape delete chip when in Eraser mode
    if (activeTool == EditorTool.ERASER && objects.shapes.isNotEmpty()) {
      objects.shapes.forEach { shape ->
        val midWorld = Offset((shape.x1 + shape.x2) / 2f, (shape.y1 + shape.y2) / 2f)
        val sp = camera.worldToScreenPoint(midWorld, density)
        Surface(
          onClick = { onDeleteShape(shape.id) },
          shape = CircleShape,
          color = MaterialTheme.colorScheme.errorContainer,
          modifier = Modifier
            .offset { IntOffset((sp.x - 14 * density).roundToInt(), (sp.y - 14 * density).roundToInt()) }
            .size(28.dp),
        ) {
          Box(contentAlignment = Alignment.Center) {
            Icon(Icons.Default.Close, contentDescription = "図形を削除", modifier = Modifier.size(16.dp))
          }
        }
      }
    }

    // 7. Lasso Selection Drag Handle & Floating Action Bar
    if (activeTool == EditorTool.LASSO && selectedStrokeBoundsWorld != null) {
      val tl = camera.worldToScreenPoint(Offset(selectedStrokeBoundsWorld.left, selectedStrokeBoundsWorld.top), density)
      val br = camera.worldToScreenPoint(Offset(selectedStrokeBoundsWorld.right, selectedStrokeBoundsWorld.bottom), density)
      val boxW = (br.x - tl.x).coerceAtLeast(48f)
      val boxH = (br.y - tl.y).coerceAtLeast(48f)

      // Draggable selection hit region
      Box(
        modifier = Modifier
          .offset { IntOffset(tl.x.roundToInt(), tl.y.roundToInt()) }
          .size(width = (boxW / density).dp, height = (boxH / density).dp)
          .pointerInput(Unit) {
            detectDragGestures(
              onDragEnd = { currentOnMoveLassoEnd() },
              onDragCancel = { currentOnMoveLassoEnd() },
              onDrag = { change, dragAmount ->
                change.consume()
                currentOnMoveLasso(dragAmount.x / currentScale, dragAmount.y / currentScale)
              },
            )
          },
      )

      // Floating action bar above selection
      Surface(
        shape = RoundedCornerShape(18.dp),
        tonalElevation = 6.dp,
        shadowElevation = 6.dp,
        modifier = Modifier.offset {
          IntOffset(
            x = tl.x.roundToInt().coerceAtLeast(16),
            y = (tl.y - 54f * density).roundToInt().coerceAtLeast(16),
          )
        },
      ) {
        Row(
          modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          IconButton(onClick = onDuplicateLassoSelection, modifier = Modifier.size(34.dp)) {
            Icon(Icons.Default.ContentCopy, contentDescription = "複製", modifier = Modifier.size(18.dp))
          }
          IconButton(onClick = onDeleteLassoSelection, modifier = Modifier.size(34.dp)) {
            Icon(Icons.Default.Delete, contentDescription = "削除", modifier = Modifier.size(18.dp))
          }
          IconButton(onClick = onClearLassoSelection, modifier = Modifier.size(34.dp)) {
            Icon(Icons.Default.Close, contentDescription = "選択解除", modifier = Modifier.size(18.dp))
          }
        }
      }
    }
  }
}

private fun DrawScope.drawShapeItem(
  s: ShapeItem,
  camera: CanvasCamera,
  density: Float,
) {
  val p1 = camera.worldToScreenPoint(Offset(s.x1, s.y1), density)
  val p2 = camera.worldToScreenPoint(Offset(s.x2, s.y2), density)
  val strokeWidthPx = (s.strokeWidthDp * camera.zoom * density).coerceAtLeast(1.5f)
  val strokeColor = Color(s.strokeColorHex)
  val fillColor = Color(s.fillColorHex).copy(alpha = s.fillAlpha.coerceIn(0f, 1f))

  when (s.type) {
    ShapeType.LINE -> {
      drawLine(strokeColor, p1, p2, strokeWidth = strokeWidthPx, cap = StrokeCap.Round)
    }
    ShapeType.RECTANGLE -> {
      val tl = Offset(minOf(p1.x, p2.x), minOf(p1.y, p2.y))
      val sz = Size(kotlin.math.abs(p2.x - p1.x), kotlin.math.abs(p2.y - p1.y))
      drawRect(fillColor, topLeft = tl, size = sz)
      drawRect(strokeColor, topLeft = tl, size = sz, style = ComposeStroke(width = strokeWidthPx))
    }
    ShapeType.CIRCLE -> {
      val tl = Offset(minOf(p1.x, p2.x), minOf(p1.y, p2.y))
      val sz = Size(kotlin.math.abs(p2.x - p1.x), kotlin.math.abs(p2.y - p1.y))
      drawOval(fillColor, topLeft = tl, size = sz)
      drawOval(strokeColor, topLeft = tl, size = sz, style = ComposeStroke(width = strokeWidthPx))
    }
    ShapeType.ARROW -> {
      drawLine(strokeColor, p1, p2, strokeWidth = strokeWidthPx, cap = StrokeCap.Round)
      val angle = atan2((p2.y - p1.y).toDouble(), (p2.x - p1.x).toDouble())
      val head = (14f * camera.zoom * density).coerceAtLeast(10f)
      val a1 = Offset((p2.x - head * cos(angle - 0.45)).toFloat(), (p2.y - head * sin(angle - 0.45)).toFloat())
      val a2 = Offset((p2.x - head * cos(angle + 0.45)).toFloat(), (p2.y - head * sin(angle + 0.45)).toFloat())
      drawLine(strokeColor, p2, a1, strokeWidth = strokeWidthPx, cap = StrokeCap.Round)
      drawLine(strokeColor, p2, a2, strokeWidth = strokeWidthPx, cap = StrokeCap.Round)
    }
  }
}

@Composable
private fun TapeOverlayItem(
  tape: TapeItem,
  camera: CanvasCamera,
  density: Float,
  isEraser: Boolean,
  onTap: () -> Unit,
) {
  val tl = camera.worldToScreenPoint(Offset(tape.x, tape.y), density)
  val wDp = (tape.widthDp * camera.zoom).dp
  val hDp = (tape.heightDp * camera.zoom).dp
  val color = Color(tape.colorHex)

  Surface(
    onClick = onTap,
    shape = RoundedCornerShape(6.dp),
    color = if (tape.isRevealed) color.copy(alpha = 0.14f) else color.copy(alpha = 0.94f),
    border = if (tape.isRevealed || isEraser) {
      BorderStroke(1.5.dp, if (isEraser) Color.Red else color)
    } else null,
    modifier = Modifier
      .offset { IntOffset(tl.x.roundToInt(), tl.y.roundToInt()) }
      .size(width = wDp, height = hDp),
  ) {
    Box(contentAlignment = Alignment.CenterEnd, modifier = Modifier.padding(horizontal = 4.dp)) {
      Icon(
        imageVector = if (isEraser) Icons.Default.Close else if (tape.isRevealed) Icons.Default.Visibility else Icons.Default.VisibilityOff,
        contentDescription = null,
        tint = if (tape.isRevealed) color else Color.White.copy(alpha = 0.85f),
        modifier = Modifier.size(14.dp),
      )
    }
  }
}

@Composable
private fun TextBoxOverlayItem(
  item: TextBoxItem,
  camera: CanvasCamera,
  density: Float,
  canEdit: Boolean,
  onMove: (Float, Float) -> Unit,
  onMoveEnd: () -> Unit,
  onClick: () -> Unit,
) {
  val currentScale by rememberUpdatedState(camera.zoom * density)
  val currentOnMove by rememberUpdatedState(onMove)
  val currentOnMoveEnd by rememberUpdatedState(onMoveEnd)
  val tl = camera.worldToScreenPoint(Offset(item.x, item.y), density)
  val bg = if ((item.backgroundColorHex ushr 24) > 0) Color(item.backgroundColorHex) else Color.Transparent

  Box(
    modifier = Modifier
      .offset { IntOffset(tl.x.roundToInt(), tl.y.roundToInt()) }
      .widthIn(min = 60.dp, max = (item.widthDp * camera.zoom).dp)
      .background(bg, RoundedCornerShape(6.dp))
      .then(
        if (canEdit) {
          Modifier
            .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f), RoundedCornerShape(6.dp))
            .pointerInput(item.id) {
              detectDragGestures(
                onDragEnd = { currentOnMoveEnd() },
                onDragCancel = { currentOnMoveEnd() },
                onDrag = { change, drag ->
                  change.consume()
                  currentOnMove(drag.x / currentScale, drag.y / currentScale)
                },
              )
            }
            .clickable(onClick = onClick)
        } else Modifier,
      )
      .padding(6.dp),
  ) {
    Text(
      text = item.text,
      color = Color(item.textColorHex),
      fontSize = (item.fontSizeSp * camera.zoom).coerceIn(8f, 48f).sp,
      lineHeight = (item.fontSizeSp * 1.35f * camera.zoom).coerceIn(11f, 64f).sp,
    )
  }
}

@Composable
private fun StickyNoteOverlayItem(
  item: StickyNoteItem,
  camera: CanvasCamera,
  density: Float,
  canDragAndEdit: Boolean,
  canToggleExpand: Boolean,
  onMove: (Float, Float) -> Unit,
  onMoveEnd: () -> Unit,
  onToggleExpand: () -> Unit,
  onEdit: () -> Unit,
) {
  val currentScale by rememberUpdatedState(camera.zoom * density)
  val currentOnMove by rememberUpdatedState(onMove)
  val currentOnMoveEnd by rememberUpdatedState(onMoveEnd)
  val tl = camera.worldToScreenPoint(Offset(item.x, item.y), density)

  Surface(
    shape = RoundedCornerShape(10.dp),
    color = Color(item.colorHex),
    shadowElevation = 4.dp,
    border = BorderStroke(1.dp, Color.Black.copy(alpha = 0.15f)),
    modifier = Modifier
      .offset { IntOffset(tl.x.roundToInt(), tl.y.roundToInt()) }
      .widthIn(min = 120.dp, max = if (item.isExpanded) 260.dp else 180.dp)
      .then(
        if (canDragAndEdit) {
          Modifier.pointerInput(item.id) {
            detectDragGestures(
              onDragEnd = { currentOnMoveEnd() },
              onDragCancel = { currentOnMoveEnd() },
              onDrag = { change, drag ->
                change.consume()
                currentOnMove(drag.x / currentScale, drag.y / currentScale)
              },
            )
          }
        } else {
          Modifier
        },
      ),
  ) {
    Column(modifier = Modifier.padding(8.dp)) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        modifier = if (canToggleExpand) Modifier.clickable(onClick = onToggleExpand) else Modifier,
      ) {
        Icon(Icons.AutoMirrored.Filled.StickyNote2, contentDescription = null, tint = Color(0xFF5D4037), modifier = Modifier.size(16.dp))
        Text(
          text = item.title,
          style = MaterialTheme.typography.labelMedium,
          fontWeight = FontWeight.Bold,
          color = Color(0xFF3E2723),
          modifier = Modifier.weight(1f, fill = false),
        )
      }
      if (item.isExpanded) {
        Text(
          text = item.body.ifBlank { "(タップして編集)" },
          style = MaterialTheme.typography.bodySmall,
          color = Color(0xFF212121),
          modifier = Modifier
            .padding(top = 6.dp)
            .then(if (canDragAndEdit) Modifier.clickable(onClick = onEdit) else Modifier),
        )
      }
    }
  }
}

@Composable
private fun TableOverlayItem(
  table: TableItem,
  camera: CanvasCamera,
  density: Float,
  interactive: Boolean,
  canEditCells: Boolean,
  isEraser: Boolean,
  onMove: (Float, Float) -> Unit,
  onMoveEnd: () -> Unit,
  onEditCell: (Int, Int) -> Unit,
  onDelete: () -> Unit,
) {
  val currentScale by rememberUpdatedState(camera.zoom * density)
  val currentOnMove by rememberUpdatedState(onMove)
  val currentOnMoveEnd by rememberUpdatedState(onMoveEnd)
  val tl = camera.worldToScreenPoint(Offset(table.x, table.y), density)
  val cellW = (table.cellWidthDp * camera.zoom).dp
  val cellH = (table.cellHeightDp * camera.zoom).dp

  Column(
    modifier = Modifier
      .offset { IntOffset(tl.x.roundToInt(), tl.y.roundToInt()) },
  ) {
    if (interactive) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Surface(
          shape = RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp),
          color = MaterialTheme.colorScheme.secondaryContainer,
          modifier = Modifier.pointerInput(table.id) {
            detectDragGestures(
              onDragEnd = { currentOnMoveEnd() },
              onDragCancel = { currentOnMoveEnd() },
              onDrag = { change, drag ->
                change.consume()
                currentOnMove(drag.x / currentScale, drag.y / currentScale)
              },
            )
          },
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Icon(Icons.Default.DragIndicator, contentDescription = "移動", modifier = Modifier.size(14.dp))
            Text("表", style = MaterialTheme.typography.labelSmall)
          }
        }
        if (isEraser) {
          IconButton(onClick = onDelete, modifier = Modifier.size(22.dp)) {
            Icon(Icons.Default.Close, contentDescription = "表を削除", modifier = Modifier.size(14.dp))
          }
        }
      }
    }

    Column(
      modifier = Modifier.border(1.5.dp, Color(table.borderColorHex)),
    ) {
      for (r in 0 until table.rows) {
        Row {
          for (c in 0 until table.cols) {
            val text = table.cells.getOrNull(r * table.cols + c).orEmpty()
            Box(
              contentAlignment = Alignment.CenterStart,
              modifier = Modifier
                .size(width = cellW, height = cellH)
                .background(if (r == 0) Color(table.headerColorHex) else Color.White.copy(alpha = 0.85f))
                .border(0.75.dp, Color(table.borderColorHex))
                .then(if (canEditCells) Modifier.clickable { onEditCell(r, c) } else Modifier)
                .padding(horizontal = 6.dp, vertical = 2.dp),
            ) {
              Text(
                text = text,
                fontSize = (12f * camera.zoom).coerceIn(8f, 28f).sp,
                color = Color(0xFF1A1C1E),
                maxLines = 2,
              )
            }
          }
        }
      }
    }
  }
}
