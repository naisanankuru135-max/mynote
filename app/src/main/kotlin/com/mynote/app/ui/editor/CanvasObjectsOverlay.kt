package com.mynote.app.ui.editor

import android.graphics.BitmapFactory
import android.graphics.Typeface
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.FormatAlignLeft
import androidx.compose.material.icons.automirrored.filled.StickyNote2
import androidx.compose.material.icons.automirrored.filled.WrapText
import androidx.compose.material.icons.filled.AccountTree
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Crop
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DragIndicator
import androidx.compose.material.icons.filled.Functions
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Spellcheck
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke as ComposeStroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mynote.app.data.BackgroundDecorItem
import com.mynote.app.data.EditorEditLayerMode
import com.mynote.app.data.ImageItem
import com.mynote.app.data.PageObjects
import com.mynote.app.data.PdfHyperlinkRect
import com.mynote.app.data.ShapeItem
import com.mynote.app.data.ShapeType
import com.mynote.app.data.StickyNoteItem
import com.mynote.app.data.SvgRenderer
import com.mynote.app.data.TableItem
import com.mynote.app.data.TapeItem
import com.mynote.app.data.TextBoxItem
import java.io.File
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

data class LaserPoint(
  val worldPos: Offset,
  val createdAtMs: Long,
)

/**
 * Renders and handles interactions for structured page objects:
 * - Images & crisp SVG graphics (draggable + corner resize handle)
 * - Expanded Shapes (Line, Rect, Circle, Arrow, Triangle, Diamond, Callout, Bracket, Axes, Polygon)
 * - Alignment Snap Guides (Spec Item 26)
 * - Memorization Tapes, Draggable TextBoxes (custom fonts!), Collapsible Sticky Notes, Tables
 * - Expanded Lasso Action Bar (Duplicate, Delete, ML Kit Type-Replace, Gemini AI Explain/LaTeX, Search, Save Stamp)
 * - Straightedge Ruler overlay (Spec Item 20)
 */
@Composable
fun CanvasObjectsOverlay(
  objects: PageObjects,
  camera: CanvasCamera,
  pageWidthDp: Float,
  activeTool: EditorTool,
  isReadingMode: Boolean,
  resolveMediaFile: (String) -> File,
  resolveFontFile: (String) -> File,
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
  snapGuideXWorld: Float? = null,
  snapGuideYWorld: Float? = null,
  isRulerVisible: Boolean = false,
  rulerYDp: Float = 320f,
  onMoveRuler: (Float) -> Unit = {},
  onMoveImage: (String, Float, Float) -> Unit = { _, _, _ -> },
  onResizeImage: (String, Float, Float) -> Unit = { _, _, _ -> },
  onMoveImageEnd: () -> Unit = {},
  onDeleteImage: (String) -> Unit = {},
  onMovePolygonVertex: (shapeId: String, vertexIdx: Int, newNormX: Float, newNormY: Float) -> Unit = { _, _, _, _ -> },
  onMovePolygonVertexEnd: () -> Unit = {},
  onConvertLassoToText: () -> Unit = {},
  onAnalyzeLassoWithAi: (String) -> Unit = {},
  onSearchLassoInGoogle: () -> Unit = {},
  onSaveLassoAsStamp: () -> Unit = {},
  editLayerMode: EditorEditLayerMode = EditorEditLayerMode.CONTENT,
  selectedBackgroundDecorId: String? = null,
  pageHyperlinks: List<PdfHyperlinkRect> = emptyList(),
  onSelectBackgroundDecor: (String?) -> Unit = {},
  onMoveBackgroundDecor: (String, Float, Float) -> Unit = { _, _, _ -> },
  onMoveBackgroundDecorEnd: () -> Unit = {},
  onResizeBackgroundDecor: (String, Float) -> Unit = { _, _ -> },
  onUpdateBackgroundDecorOpacity: (String, Float) -> Unit = { _, _ -> },
  onToggleBackgroundDecorClip: (String) -> Unit = {},
  onDeleteBackgroundDecor: (String) -> Unit = {},
  onEditShapeLabel: (ShapeItem) -> Unit = {},
  onGradeTape: (String, Boolean) -> Unit = { _, _ -> },
  onTapHyperlink: (PdfHyperlinkRect) -> Unit = {},
  onAlignLasso: () -> Unit = {},
  onReflowLasso: () -> Unit = {},
  onRestyleLasso: () -> Unit = {},
  onSpellCheckLasso: () -> Unit = {},
  onTranslateLasso: () -> Unit = {},
  onExtractLassoToMindMap: () -> Unit = {},
) {
  val density = LocalDensity.current.density
  val scale = camera.zoom * density
  val currentScale by rememberUpdatedState(scale)
  val currentOnMoveLasso by rememberUpdatedState(onMoveLassoSelection)
  val currentOnMoveLassoEnd by rememberUpdatedState(onMoveLassoSelectionEnd)
  val currentOnMoveRuler by rememberUpdatedState(onMoveRuler)

  Box(modifier = modifier.fillMaxSize().clipToBounds()) {
    // 0. Background Decor Layer (interactive in BACKGROUND mode, auto-locked in CONTENT mode)
    objects.backgroundDecors.forEach { decor ->
      BackgroundDecorOverlayItem(
        decor = decor,
        mediaFile = decor.fileName?.let(resolveMediaFile),
        camera = camera,
        density = density,
        isEditable = !isReadingMode && editLayerMode == EditorEditLayerMode.BACKGROUND,
        isSelected = selectedBackgroundDecorId == decor.id && editLayerMode == EditorEditLayerMode.BACKGROUND,
        onSelect = { onSelectBackgroundDecor(decor.id) },
        onMove = { dx, dy -> onMoveBackgroundDecor(decor.id, dx, dy) },
        onMoveEnd = onMoveBackgroundDecorEnd,
        onResizeScale = { factor -> onResizeBackgroundDecor(decor.id, factor) },
        onToggleOpacity = {
          val nextAlpha = if (decor.opacity > 0.65f) 0.45f else 0.92f
          onUpdateBackgroundDecorOpacity(decor.id, nextAlpha)
        },
        onToggleClip = { onToggleBackgroundDecorClip(decor.id) },
        onDelete = { onDeleteBackgroundDecor(decor.id) },
      )
    }

    // 1. Vector Shapes, Snap Guides, Preview Shape/Tape, Lasso Path, Selection Box, Vertical Space, Laser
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

      // Alignment Snap Guides (Spec Item 26)
      snapGuideXWorld?.let { gx ->
        val sx = gx * scale + camera.panX
        drawLine(
          color = Color(0xFF00BFA5),
          start = Offset(sx, 0f),
          end = Offset(sx, size.height),
          strokeWidth = 1.5f * density,
          pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 6f)),
        )
      }
      snapGuideYWorld?.let { gy ->
        val sy = gy * scale + camera.panY
        drawLine(
          color = Color(0xFF00BFA5),
          start = Offset(0f, sy),
          end = Offset(size.width, sy),
          strokeWidth = 1.5f * density,
          pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 6f)),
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
            size = Size(size.width, abs(targetSy - sy)),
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

    // 1b. Images & SVG Vector Stickers / Diagrams (Spec Items 7, 29, 31)
    objects.images.forEach { img ->
      ImageOverlayItem(
        item = img,
        mediaFile = resolveMediaFile(img.fileName),
        camera = camera,
        density = density,
        canEdit = allowObjectEdit,
        isEraser = activeTool == EditorTool.ERASER && !isReadingMode,
        onMove = { dx, dy -> onMoveImage(img.id, dx, dy) },
        onResize = { dw, dh -> onResizeImage(img.id, dw, dh) },
        onEditEnd = onMoveImageEnd,
        onDelete = { onDeleteImage(img.id) },
      )
    }

    // 2. Tables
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

    // 3. Text Boxes (with custom font support)
    objects.textBoxes.forEach { tb ->
      TextBoxOverlayItem(
        item = tb,
        fontFile = tb.customFontFileName?.let(resolveFontFile),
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

    // 5. Memorization Tapes (with FSRS ○/× active recall grading when revealed)
    objects.tapes.forEach { tape ->
      TapeOverlayItem(
        tape = tape,
        camera = camera,
        density = density,
        isEraser = activeTool == EditorTool.ERASER,
        onTap = {
          if (activeTool == EditorTool.ERASER) onDeleteTape(tape.id) else onToggleTapeReveal(tape.id)
        },
        onGrade = { remembered -> onGradeTape(tape.id, remembered) },
      )
    }

    // 5b. PDF Hyperlinks (clickable internal page jumps or external URLs)
    if (pageHyperlinks.isNotEmpty() && (isReadingMode || activeTool == EditorTool.PAN)) {
      pageHyperlinks.forEach { link ->
        val sx = pageWidthDp / link.pageWidthPt.coerceAtLeast(1f)
        val wx = link.leftPt * sx
        val wy = link.topPt * sx
        val ww = ((link.rightPt - link.leftPt) * sx).coerceAtLeast(16f)
        val wh = ((link.bottomPt - link.topPt) * sx).coerceAtLeast(14f)
        val tl = camera.worldToScreenPoint(Offset(wx, wy), density)
        Box(
          modifier = Modifier
            .offset { IntOffset(tl.x.roundToInt(), tl.y.roundToInt()) }
            .size(width = (ww * camera.zoom).dp, height = (wh * camera.zoom).dp)
            .background(Color(0xFF2563EB).copy(alpha = 0.08f), RoundedCornerShape(4.dp))
            .border(1.dp, Color(0xFF2563EB).copy(alpha = 0.35f), RoundedCornerShape(4.dp))
            .clickable { onTapHyperlink(link) },
        )
      }
    }

    // 5c. Shape Labels & Click-to-Edit Label overlay
    objects.shapes.forEach { shape ->
      val midWorld = Offset((shape.x1 + shape.x2) / 2f, (shape.y1 + shape.y2) / 2f)
      val sp = camera.worldToScreenPoint(midWorld, density)
      if (shape.labelText.isNotBlank() || allowObjectEdit) {
        if (shape.labelText.isNotBlank()) {
          Surface(
            shape = RoundedCornerShape(6.dp),
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
            modifier = Modifier
              .offset { IntOffset((sp.x - 42f * density).roundToInt(), (sp.y - 12f * density).roundToInt()) }
              .then(if (allowObjectEdit) Modifier.clickable { onEditShapeLabel(shape) } else Modifier),
          ) {
            Text(
              shape.labelText,
              style = MaterialTheme.typography.labelSmall,
              fontWeight = FontWeight.SemiBold,
              color = Color(shape.strokeColorHex),
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
              modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            )
          }
        } else if (allowObjectEdit && shape.type != ShapeType.LINE) {
          Box(
            modifier = Modifier
              .offset { IntOffset((sp.x - 16f * density).roundToInt(), (sp.y - 16f * density).roundToInt()) }
              .size(32.dp)
              .clickable { onEditShapeLabel(shape) },
          )
        }
      }
    }

    // 6. Shape delete chip in Eraser mode, or Polygon Vertex Handles in Pan/Shape/Lasso mode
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
    } else if (allowObjectEdit) {
      objects.shapes.filter { it.type == ShapeType.POLYGON && it.points.size >= 3 }.forEach { shape ->
        val left = minOf(shape.x1, shape.x2)
        val top = minOf(shape.y1, shape.y2)
        val w = abs(shape.x2 - shape.x1).coerceAtLeast(10f)
        val h = abs(shape.y2 - shape.y1).coerceAtLeast(10f)
        shape.points.forEachIndexed { vIdx, np ->
          val wx = left + np.x * w
          val wy = top + np.y * h
          val sp = camera.worldToScreenPoint(Offset(wx, wy), density)
          Box(
            modifier = Modifier
              .offset { IntOffset((sp.x - 10 * density).roundToInt(), (sp.y - 10 * density).roundToInt()) }
              .size(20.dp)
              .background(MaterialTheme.colorScheme.primary, CircleShape)
              .border(2.dp, Color.White, CircleShape)
              .pointerInput(shape.id, vIdx) {
                detectDragGestures(
                  onDragEnd = { onMovePolygonVertexEnd() },
                  onDrag = { change, drag ->
                    change.consume()
                    val dw = (drag.x / currentScale) / w
                    val dh = (drag.y / currentScale) / h
                    onMovePolygonVertex(shape.id, vIdx, (np.x + dw).coerceIn(0f, 1f), (np.y + dh).coerceIn(0f, 1f))
                  },
                )
              },
          )
        }
      }
    }

    // 7. Lasso Selection Drag Handle & Extended AI/OCR Action Bar (Spec Items 5, 21, 27, 29)
    if (activeTool == EditorTool.LASSO && selectedStrokeBoundsWorld != null) {
      val tl = camera.worldToScreenPoint(Offset(selectedStrokeBoundsWorld.left, selectedStrokeBoundsWorld.top), density)
      val br = camera.worldToScreenPoint(Offset(selectedStrokeBoundsWorld.right, selectedStrokeBoundsWorld.bottom), density)
      val boxW = (br.x - tl.x).coerceAtLeast(48f)
      val boxH = (br.y - tl.y).coerceAtLeast(48f)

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

      Surface(
        shape = RoundedCornerShape(18.dp),
        tonalElevation = 6.dp,
        shadowElevation = 6.dp,
        modifier = Modifier.offset {
          IntOffset(
            x = tl.x.roundToInt().coerceIn(12, 500),
            y = (tl.y - 54f * density).roundToInt().coerceAtLeast(16),
          )
        },
      ) {
        Row(
          modifier = Modifier
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 6.dp, vertical = 2.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          TextButton(onClick = onConvertLassoToText) {
            Icon(Icons.Default.TextFields, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(3.dp))
            Text("活字化", style = MaterialTheme.typography.labelSmall)
          }
          TextButton(onClick = onAlignLasso) {
            Icon(Icons.AutoMirrored.Filled.FormatAlignLeft, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(2.dp))
            Text("整列", style = MaterialTheme.typography.labelSmall)
          }
          TextButton(onClick = onReflowLasso) {
            Icon(Icons.AutoMirrored.Filled.WrapText, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(2.dp))
            Text("折返", style = MaterialTheme.typography.labelSmall)
          }
          IconButton(onClick = onRestyleLasso, modifier = Modifier.size(32.dp)) {
            Icon(Icons.Default.Brush, contentDescription = "選択ペン色で変更", modifier = Modifier.size(18.dp))
          }
          IconButton(onClick = onSpellCheckLasso, modifier = Modifier.size(32.dp)) {
            Icon(Icons.Default.Spellcheck, contentDescription = "スペルチェック", modifier = Modifier.size(18.dp))
          }
          IconButton(onClick = onTranslateLasso, modifier = Modifier.size(32.dp)) {
            Icon(Icons.Default.Translate, contentDescription = "日本語翻訳", modifier = Modifier.size(18.dp))
          }
          IconButton(onClick = onExtractLassoToMindMap, modifier = Modifier.size(32.dp)) {
            Icon(Icons.Default.AccountTree, contentDescription = "マップへ抜粋", modifier = Modifier.size(18.dp))
          }
          TextButton(onClick = { onAnalyzeLassoWithAi("この選択範囲の手書き・図解をわかりやすく解説してください。") }) {
            Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(3.dp))
            Text("理解を深める", style = MaterialTheme.typography.labelSmall)
          }
          IconButton(onClick = { onAnalyzeLassoWithAi("この手書き数式・記号をLaTeX形式に変換して説明してください。") }, modifier = Modifier.size(32.dp)) {
            Icon(Icons.Default.Functions, contentDescription = "LaTeX変換", modifier = Modifier.size(18.dp))
          }
          IconButton(onClick = onSearchLassoInGoogle, modifier = Modifier.size(32.dp)) {
            Icon(Icons.Default.Search, contentDescription = "Google検索", modifier = Modifier.size(18.dp))
          }
          IconButton(onClick = onSaveLassoAsStamp, modifier = Modifier.size(32.dp)) {
            Icon(Icons.Default.Star, contentDescription = "マイ図形登録", modifier = Modifier.size(18.dp))
          }
          IconButton(onClick = onDuplicateLassoSelection, modifier = Modifier.size(32.dp)) {
            Icon(Icons.Default.ContentCopy, contentDescription = "複製", modifier = Modifier.size(18.dp))
          }
          IconButton(onClick = onDeleteLassoSelection, modifier = Modifier.size(32.dp)) {
            Icon(Icons.Default.Delete, contentDescription = "削除", modifier = Modifier.size(18.dp))
          }
          IconButton(onClick = onClearLassoSelection, modifier = Modifier.size(32.dp)) {
            Icon(Icons.Default.Close, contentDescription = "選択解除", modifier = Modifier.size(18.dp))
          }
        }
      }
    }

    // 8. Draggable Straightedge Ruler Overlay (Spec Item 20)
    if (isRulerVisible && !isReadingMode) {
      val rulerLeft = camera.worldToScreenPoint(Offset(0f, rulerYDp), density)
      val rulerW = (pageWidthDp * camera.zoom).dp
      Surface(
        shape = RoundedCornerShape(6.dp),
        color = Color(0xFFFFF8E1).copy(alpha = 0.88f),
        border = BorderStroke(1.5.dp, Color(0xFFB45309)),
        shadowElevation = 4.dp,
        modifier = Modifier
          .offset { IntOffset(rulerLeft.x.roundToInt(), rulerLeft.y.roundToInt()) }
          .size(width = rulerW, height = 34.dp)
          .pointerInput(Unit) {
            detectDragGestures { change, drag ->
              change.consume()
              currentOnMoveRuler(drag.y / currentScale)
            }
          },
      ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
          val step = 12.dp.toPx()
          var x = step
          var idx = 1
          while (x < size.width) {
            val h = if (idx % 5 == 0) 14.dp.toPx() else 7.dp.toPx()
            drawLine(Color(0xFF78350F), Offset(x, 0f), Offset(x, h), strokeWidth = 1.5f)
            x += step
            idx++
          }
        }
      }
    }
  }
}

@Composable
private fun ImageOverlayItem(
  item: ImageItem,
  mediaFile: File,
  camera: CanvasCamera,
  density: Float,
  canEdit: Boolean,
  isEraser: Boolean,
  onMove: (Float, Float) -> Unit,
  onResize: (Float, Float) -> Unit,
  onEditEnd: () -> Unit,
  onDelete: () -> Unit,
) {
  val currentScale by rememberUpdatedState(camera.zoom * density)
  val currentOnMove by rememberUpdatedState(onMove)
  val currentOnResize by rememberUpdatedState(onResize)
  val currentOnEditEnd by rememberUpdatedState(onEditEnd)

  val tl = camera.worldToScreenPoint(Offset(item.x, item.y), density)
  val wDp = (item.widthDp * camera.zoom).coerceAtLeast(36f).dp
  val hDp = (item.heightDp * camera.zoom).coerceAtLeast(36f).dp

  val svgText = remember(item.id, item.isSvg, mediaFile.absolutePath, mediaFile.lastModified()) {
    if (item.isSvg && mediaFile.exists()) runCatching { mediaFile.readText() }.getOrNull() else null
  }
  val rasterBmp = remember(item.id, item.isSvg, mediaFile.absolutePath, mediaFile.lastModified()) {
    if (!item.isSvg && mediaFile.exists()) {
      runCatching { BitmapFactory.decodeFile(mediaFile.absolutePath)?.asImageBitmap() }.getOrNull()
    } else null
  }

  Box(
    modifier = Modifier
      .offset { IntOffset(tl.x.roundToInt(), tl.y.roundToInt()) }
      .size(width = wDp, height = hDp)
      .rotate(item.rotationDegrees)
      .then(
        if (canEdit) {
          Modifier
            .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f), RoundedCornerShape(4.dp))
            .pointerInput(item.id) {
              detectDragGestures(
                onDragEnd = { currentOnEditEnd() },
                onDragCancel = { currentOnEditEnd() },
                onDrag = { change, drag ->
                  change.consume()
                  currentOnMove(drag.x / currentScale, drag.y / currentScale)
                },
              )
            }
        } else Modifier,
      ),
  ) {
    if (svgText != null) {
      val renderBmp = remember(svgText, item.widthDp, item.heightDp) {
        SvgRenderer.renderToBitmap(
          svgContent = svgText,
          widthPx = (item.widthDp * 2f).roundToInt().coerceIn(64, 1200),
          heightPx = (item.heightDp * 2f).roundToInt().coerceIn(64, 1200),
        ).asImageBitmap()
      }
      Image(
        bitmap = renderBmp,
        contentDescription = item.caption,
        contentScale = ContentScale.Fit,
        alpha = item.opacity.coerceIn(0.1f, 1f),
        modifier = Modifier.fillMaxSize(),
      )
    } else if (rasterBmp != null) {
      Image(
        bitmap = rasterBmp,
        contentDescription = item.caption,
        contentScale = ContentScale.FillBounds,
        alpha = item.opacity.coerceIn(0.1f, 1f),
        modifier = Modifier.fillMaxSize(),
      )
    }

    if (canEdit || isEraser) {
      Surface(
        onClick = onDelete,
        shape = CircleShape,
        color = MaterialTheme.colorScheme.errorContainer,
        modifier = Modifier
          .align(Alignment.TopEnd)
          .padding(2.dp)
          .size(22.dp),
      ) {
        Box(contentAlignment = Alignment.Center) {
          Icon(Icons.Default.Close, contentDescription = "画像削除", modifier = Modifier.size(13.dp))
        }
      }
    }

    if (canEdit) {
      Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.primaryContainer,
        modifier = Modifier
          .align(Alignment.BottomEnd)
          .padding(2.dp)
          .size(22.dp)
          .pointerInput(item.id) {
            detectDragGestures(
              onDragEnd = { currentOnEditEnd() },
              onDragCancel = { currentOnEditEnd() },
              onDrag = { change, drag ->
                change.consume()
                currentOnResize(drag.x / currentScale, drag.y / currentScale)
              },
            )
          },
      ) {
        Box(contentAlignment = Alignment.Center) {
          Icon(Icons.Default.OpenInFull, contentDescription = "リサイズ", modifier = Modifier.size(12.dp))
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
  val left = minOf(p1.x, p2.x)
  val top = minOf(p1.y, p2.y)
  val right = maxOf(p1.x, p2.x)
  val bottom = maxOf(p1.y, p2.y)
  val tl = Offset(left, top)
  val sz = Size(right - left, bottom - top)

  when (s.type) {
    ShapeType.LINE -> drawLine(strokeColor, p1, p2, strokeWidth = strokeWidthPx, cap = StrokeCap.Round)
    ShapeType.RECTANGLE -> {
      drawRect(fillColor, topLeft = tl, size = sz)
      drawRect(strokeColor, topLeft = tl, size = sz, style = ComposeStroke(width = strokeWidthPx))
    }
    ShapeType.CIRCLE -> {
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
    ShapeType.TRIANGLE -> {
      val path = Path().apply {
        moveTo((left + right) / 2f, top)
        lineTo(right, bottom)
        lineTo(left, bottom)
        close()
      }
      drawPath(path, fillColor)
      drawPath(path, strokeColor, style = ComposeStroke(width = strokeWidthPx))
    }
    ShapeType.DIAMOND -> {
      val path = Path().apply {
        moveTo((left + right) / 2f, top)
        lineTo(right, (top + bottom) / 2f)
        lineTo((left + right) / 2f, bottom)
        lineTo(left, (top + bottom) / 2f)
        close()
      }
      drawPath(path, fillColor)
      drawPath(path, strokeColor, style = ComposeStroke(width = strokeWidthPx))
    }
    ShapeType.CALLOUT -> {
      val bubbleH = (sz.height * 0.78f).coerceAtLeast(10f)
      drawRoundRect(
        color = fillColor,
        topLeft = tl,
        size = Size(sz.width, bubbleH),
        cornerRadius = CornerRadius(12f * camera.zoom * density),
      )
      drawRoundRect(
        color = strokeColor,
        topLeft = tl,
        size = Size(sz.width, bubbleH),
        cornerRadius = CornerRadius(12f * camera.zoom * density),
        style = ComposeStroke(width = strokeWidthPx),
      )
      val tail = Path().apply {
        moveTo(left + sz.width * 0.2f, top + bubbleH)
        lineTo(left + sz.width * 0.14f, bottom)
        lineTo(left + sz.width * 0.36f, top + bubbleH)
      }
      drawPath(tail, fillColor)
      drawPath(tail, strokeColor, style = ComposeStroke(width = strokeWidthPx))
    }
    ShapeType.BRACKET -> {
      val path = Path().apply {
        val arm = minOf(16f * camera.zoom * density, sz.width * 0.35f)
        moveTo(right, top)
        lineTo(left, top)
        lineTo(left, bottom)
        lineTo(right, bottom)
        moveTo(left, (top + bottom) / 2f)
        lineTo((left - arm).coerceAtLeast(0f), (top + bottom) / 2f)
      }
      drawPath(path, strokeColor, style = ComposeStroke(width = strokeWidthPx))
    }
    ShapeType.COORDINATE_AXES -> {
      val cx = (left + right) / 2f
      val cy = (top + bottom) / 2f
      drawLine(strokeColor, Offset(left, cy), Offset(right, cy), strokeWidth = strokeWidthPx)
      drawLine(strokeColor, Offset(cx, bottom), Offset(cx, top), strokeWidth = strokeWidthPx)
      val ah = 8f * camera.zoom * density
      drawLine(strokeColor, Offset(right, cy), Offset(right - ah, cy - ah * 0.6f), strokeWidth = strokeWidthPx)
      drawLine(strokeColor, Offset(right, cy), Offset(right - ah, cy + ah * 0.6f), strokeWidth = strokeWidthPx)
      drawLine(strokeColor, Offset(cx, top), Offset(cx - ah * 0.6f, top + ah), strokeWidth = strokeWidthPx)
      drawLine(strokeColor, Offset(cx, top), Offset(cx + ah * 0.6f, top + ah), strokeWidth = strokeWidthPx)
    }
    ShapeType.POLYGON -> {
      if (s.points.size >= 3) {
        val path = Path()
        s.points.forEachIndexed { idx, np ->
          val px = left + np.x * sz.width
          val py = top + np.y * sz.height
          if (idx == 0) path.moveTo(px, py) else path.lineTo(px, py)
        }
        path.close()
        drawPath(path, fillColor)
        drawPath(path, strokeColor, style = ComposeStroke(width = strokeWidthPx))
      }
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
  onGrade: (Boolean) -> Unit = {},
) {
  val tl = camera.worldToScreenPoint(Offset(tape.x, tape.y), density)
  val wDp = (tape.widthDp * camera.zoom).dp
  val hDp = (tape.heightDp * camera.zoom).dp
  val color = Color(tape.colorHex)

  Box(modifier = Modifier.offset { IntOffset(tl.x.roundToInt(), tl.y.roundToInt()) }) {
    Surface(
      onClick = onTap,
      shape = RoundedCornerShape(6.dp),
      color = if (tape.isRevealed) color.copy(alpha = 0.14f) else color.copy(alpha = 0.94f),
      border = if (tape.isRevealed || isEraser) {
        BorderStroke(1.5.dp, if (isEraser) Color.Red else color)
      } else null,
      modifier = Modifier.size(width = wDp, height = hDp),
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
    if (tape.isRevealed && !isEraser) {
      Row(
        modifier = Modifier.offset { IntOffset(0, (hDp.value * density + 2f).roundToInt()) },
        horizontalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        Surface(
          onClick = { onGrade(true) },
          shape = RoundedCornerShape(8.dp),
          color = Color(0xFF10B981),
        ) {
          Text("○", style = MaterialTheme.typography.labelSmall, color = Color.White, modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp))
        }
        Surface(
          onClick = { onGrade(false) },
          shape = RoundedCornerShape(8.dp),
          color = Color(0xFFEF4444),
        ) {
          Text("×", style = MaterialTheme.typography.labelSmall, color = Color.White, modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp))
        }
      }
    }
  }
}

@Composable
private fun TextBoxOverlayItem(
  item: TextBoxItem,
  fontFile: File?,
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
  val customFontFamily = remember(fontFile?.absolutePath, fontFile?.lastModified()) {
    fontFile?.takeIf { it.exists() }?.let { f ->
      runCatching { FontFamily(Typeface.createFromFile(f)) }.getOrNull()
    }
  }

  Column(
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
    if (item.isTranslationOverlay) {
      Text(
        "翻訳ノート",
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.Bold,
        color = Color(0xFFB45309),
      )
    }
    Text(
      text = item.text,
      color = Color(item.textColorHex),
      fontFamily = customFontFamily,
      fontSize = (item.fontSizeSp * camera.zoom).coerceIn(8f, 48f).sp,
      lineHeight = (item.fontSizeSp * 1.35f * camera.zoom).coerceIn(11f, 64f).sp,
    )
    if (item.decorationUnderline) {
      Box(
        modifier = Modifier
          .padding(top = 2.dp)
          .widthIn(min = 48.dp, max = ((item.widthDp - 12f) * camera.zoom).coerceAtLeast(48f).dp)
          .size(height = (4f * camera.zoom).coerceIn(2f, 8f).dp, width = ((item.widthDp - 16f) * camera.zoom).coerceAtLeast(48f).dp)
          .background(Color(item.underlineColorHex), RoundedCornerShape(3.dp)),
      )
    }
  }
}

@Composable
private fun BackgroundDecorOverlayItem(
  decor: BackgroundDecorItem,
  mediaFile: File?,
  camera: CanvasCamera,
  density: Float,
  isEditable: Boolean,
  isSelected: Boolean,
  onSelect: () -> Unit,
  onMove: (Float, Float) -> Unit,
  onMoveEnd: () -> Unit,
  onResizeScale: (Float) -> Unit,
  onToggleOpacity: () -> Unit,
  onToggleClip: () -> Unit,
  onDelete: () -> Unit,
) {
  val currentScale by rememberUpdatedState(camera.zoom * density)
  val currentOnMove by rememberUpdatedState(onMove)
  val currentOnMoveEnd by rememberUpdatedState(onMoveEnd)
  val tl = camera.worldToScreenPoint(Offset(decor.x, decor.y), density)
  val wDp = (decor.widthDp * camera.zoom).coerceAtLeast(40f).dp
  val hDp = (decor.heightDp * camera.zoom).coerceAtLeast(32f).dp

  val renderBmp = remember(decor.id, decor.svgContent, mediaFile?.absolutePath, decor.widthDp, decor.heightDp) {
    val inline = decor.svgContent
    if (inline.isNotBlank()) {
      runCatching {
        SvgRenderer.renderToBitmap(
          inline,
          (decor.widthDp * 2f).roundToInt().coerceIn(64, 1200),
          (decor.heightDp * 2f).roundToInt().coerceIn(64, 1200),
        ).asImageBitmap()
      }.getOrNull()
    } else if (mediaFile != null && mediaFile.exists()) {
      runCatching { BitmapFactory.decodeFile(mediaFile.absolutePath)?.asImageBitmap() }.getOrNull()
    } else null
  }

  Box(
    modifier = Modifier
      .offset { IntOffset(tl.x.roundToInt(), tl.y.roundToInt()) }
      .size(width = wDp, height = hDp)
      .then(
        if (isEditable) {
          Modifier
            .border(
              width = if (isSelected) 2.dp else 1.dp,
              color = if (isSelected) Color(0xFF0EA5E9) else Color(0xFF0EA5E9).copy(alpha = 0.45f),
              shape = RoundedCornerShape(6.dp),
            )
            .clickable(onClick = onSelect)
            .pointerInput(decor.id) {
              detectDragGestures(
                onDragEnd = { currentOnMoveEnd() },
                onDragCancel = { currentOnMoveEnd() },
                onDrag = { change, drag ->
                  change.consume()
                  currentOnMove(drag.x / currentScale, drag.y / currentScale)
                },
              )
            }
        } else Modifier,
      ),
  ) {
    if (renderBmp != null) {
      Image(
        bitmap = renderBmp,
        contentDescription = null,
        contentScale = ContentScale.Fit,
        alpha = decor.opacity.coerceIn(0.1f, 1f),
        modifier = Modifier.fillMaxSize(),
      )
    }
    if (isEditable && isSelected) {
      Row(
        modifier = Modifier
          .align(Alignment.TopEnd)
          .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.92f), RoundedCornerShape(10.dp))
          .padding(horizontal = 4.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
      ) {
        IconButton(onClick = { onResizeScale(1.15f) }, modifier = Modifier.size(26.dp)) {
          Icon(Icons.Default.OpenInFull, contentDescription = "拡大", modifier = Modifier.size(14.dp))
        }
        IconButton(onClick = onToggleOpacity, modifier = Modifier.size(26.dp)) {
          Icon(Icons.Default.Visibility, contentDescription = "透明度切替", modifier = Modifier.size(14.dp))
        }
        IconButton(onClick = onToggleClip, modifier = Modifier.size(26.dp)) {
          Icon(
            Icons.Default.Crop,
            contentDescription = "ページ内クリップ",
            tint = if (decor.clipToPageBounds) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(14.dp),
          )
        }
        IconButton(onClick = onDelete, modifier = Modifier.size(26.dp)) {
          Icon(Icons.Default.Delete, contentDescription = "削除", modifier = Modifier.size(14.dp))
        }
      }
    }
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
        } else Modifier,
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
