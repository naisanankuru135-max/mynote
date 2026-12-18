package com.mynote.app.ui.editor

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.material.icons.automirrored.filled.RotateRight
import androidx.compose.material.icons.automirrored.filled.StickyNote2
import androidx.compose.material.icons.automirrored.filled.WrapText
import androidx.compose.material.icons.filled.AccountTree
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Crop
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Functions
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Spellcheck
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke as ComposeStroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.mynote.app.data.ActionEntityDetector
import com.mynote.app.data.BackgroundDecorItem
import com.mynote.app.data.DetectedActionEntity
import com.mynote.app.data.EditorEditLayerMode
import com.mynote.app.data.FsrsRating
import com.mynote.app.data.InternalLinkItem
import com.mynote.app.data.PageMargin
import com.mynote.app.data.PageObjects
import com.mynote.app.data.PdfHighlightItem
import com.mynote.app.data.PdfHyperlinkRect
import com.mynote.app.data.PdfReferenceLink
import com.mynote.app.data.ShapeItem
import com.mynote.app.data.ShapeType
import com.mynote.app.data.StickyNoteItem
import com.mynote.app.data.TapeItem
import com.mynote.app.data.TextBoxItem
import java.io.File
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

data class LaserPoint(
  val worldPos: Offset,
  val createdAtMs: Long,
)

/**
 * Layer 4 over-ink interactive overlay:
 * - Over-ink objects (StickyNotes, Memorization Tapes)
 * - Transient guides/previews (preview shape/tape, lasso marquee, laser pointer, snap guides, vertical space)
 * - Unified 250ms long-press & tool-agnostic selection/move/resize frame ([CanvasObjectSelectionFrame])
 * - Background Decor edit handles (only in [EditorEditLayerMode.BACKGROUND])
 * - Straightedge Ruler, PDF hyperlinks, and Extended Lasso Action Bar.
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
  onRotateBackgroundDecor: (String, Float) -> Unit = { _, _ -> },
  onToggleBackgroundDecorTint: (String) -> Unit = {},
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
  selectedObjectId: String? = null,
  onSelectObject: (String?) -> Unit = {},
  onLongPressSelectObject: (String) -> Unit = {},
  onMoveShape: (String, Float, Float) -> Unit = { _, _, _ -> },
  onResizeShape: (String, Float, Float) -> Unit = { _, _, _ -> },
  onMoveTape: (String, Float, Float) -> Unit = { _, _, _ -> },
  onResizeTape: (String, Float, Float) -> Unit = { _, _, _ -> },
  onResizeTable: (String, Float, Float) -> Unit = { _, _, _ -> },
  onToggleTableTransparent: (String) -> Unit = {},
  onResizeTextBox: (String, Float) -> Unit = { _, _ -> },
  onDeleteTextBox: (String) -> Unit = {},
  onDeleteStickyNote: (String) -> Unit = {},
  onResizeStickyNote: (String, Float, Float) -> Unit = { _, _, _ -> },
  onEditTape: (TapeItem) -> Unit = {},
  onAddTableRow: (String) -> Unit = {},
  onRemoveTableRow: (String) -> Unit = {},
  onAddTableCol: (String) -> Unit = {},
  onRemoveTableCol: (String) -> Unit = {},
  onCreateConnector: (String) -> Unit = {},
  pageMargin: PageMargin = PageMargin(),
  effectivePageWidthDp: Float = pageWidthDp,
  effectivePageHeightDp: Float = 1123f,
  rulerOriginXDp: Float = 0f,
  rulerAngleDeg: Float = 0f,
  onMoveRulerDelta: (Float, Float) -> Unit = { _, dy -> onMoveRuler(dy) },
  onRotateRuler: (Float) -> Unit = {},
  isProtractorVisible: Boolean = false,
  protractorCenterDp: Offset = Offset(397f, 450f),
  protractorAngleDeg: Float = 45f,
  onMoveProtractor: (Float, Float) -> Unit = { _, _ -> },
  onRotateProtractor: (Float) -> Unit = {},
  isCompassVisible: Boolean = false,
  compassCenterDp: Offset = Offset(397f, 450f),
  compassRadiusDp: Float = 96f,
  onMoveCompass: (Float, Float) -> Unit = { _, _ -> },
  onResizeCompass: (Float) -> Unit = {},
  onStampCompassCircle: () -> Unit = {},
  hasCopiedLassoSelection: Boolean = false,
  onScaleRotateLassoSelection: (Float, Float) -> Unit = { _, _ -> },
  showLassoTransforms: Boolean = false,
  allowQuarterTurn: Boolean = false,
  onCopyLassoSelection: (Boolean) -> Unit = {},
  onPasteLassoSelection: () -> Unit = {},
  hideAllAnnotations: Boolean = false,
  onTapPdfHighlight: (PdfHighlightItem) -> Unit = {},
  onTapReferenceLink: (PdfReferenceLink) -> Unit = {},
  onTapActionEntity: (DetectedActionEntity) -> Unit = {},
  onCropImage: (String) -> Unit = {},
  onOcrImage: (String) -> Unit = {},
  onToggleAnchorInkToImage: (String) -> Unit = {},
  onFlipObject: (CanvasObjectKind, String, Boolean) -> Unit = { _, _, _ -> },
  onOpenAlignSheet: () -> Unit = {},
  onGroupObject: (CanvasObjectKind, String) -> Unit = { _, _ -> },
  onGenerateLassoQuiz: () -> Unit = {},
  onTapInternalLink: (InternalLinkItem) -> Unit = {},
  onOpenLinkedVideoFrame: (videoUri: String, timestampMs: Long) -> Unit = { _, _ -> },
  onCopyLassoMathLatex: () -> Unit = {},
  onApplyLassoPerspectiveWarp: (srcCornersWorld: List<Offset>, dstCornersWorld: List<Offset>) -> Unit = { _, _ -> },
  onGradeTapeRating: ((String, FsrsRating) -> Unit)? = null,
  onBeautifyLasso: () -> Unit = {},
  onReflowLassoToWidth: (targetWidthDp: Float) -> Unit = {},
  onSearchLassoInWikipedia: () -> Unit = {},
  onSolveLassoInStem: () -> Unit = {},
  onBeautifyDiagram: () -> Unit = {},
  onTapCommentThread: (com.mynote.app.data.PageCommentThread) -> Unit = {},
  onDeleteFillRegion: (String) -> Unit = {},
  onDeleteReferenceLink: (String) -> Unit = {},
) {
  @Suppress("UNUSED_EXPRESSION")
  resolveMediaFile
  @Suppress("UNUSED_EXPRESSION")
  resolveFontFile
  @Suppress("UNUSED_EXPRESSION")
  onMoveImageEnd

  val density = LocalDensity.current.density
  val scale = camera.zoom * density
  val haptic = LocalHapticFeedback.current

  val currentDensity by rememberUpdatedState(density)
  val currentHaptic by rememberUpdatedState(haptic)
  val currentScale by rememberUpdatedState(scale)
  val currentCamera by rememberUpdatedState(camera)
  val currentObjects by rememberUpdatedState(objects)
  val currentActiveTool by rememberUpdatedState(activeTool)
  val currentSelectedId by rememberUpdatedState(selectedObjectId)
  val currentEditLayerMode by rememberUpdatedState(editLayerMode)
  val currentIsReadingMode by rememberUpdatedState(isReadingMode)

  val currentOnSelectObject by rememberUpdatedState(onSelectObject)
  val currentOnLongPressSelect by rememberUpdatedState(onLongPressSelectObject)
  val currentOnMoveLasso by rememberUpdatedState(onMoveLassoSelection)
  val currentOnMoveLassoEnd by rememberUpdatedState(onMoveLassoSelectionEnd)
  val currentOnMoveRuler by rememberUpdatedState(onMoveRuler)
  val currentOnMoveRulerDelta by rememberUpdatedState(onMoveRulerDelta)
  val currentOnRotateRuler by rememberUpdatedState(onRotateRuler)
  val currentOnMoveProtractor by rememberUpdatedState(onMoveProtractor)
  val currentOnRotateProtractor by rememberUpdatedState(onRotateProtractor)
  val currentOnMoveCompass by rememberUpdatedState(onMoveCompass)
  val currentOnResizeCompass by rememberUpdatedState(onResizeCompass)
  val currentOnScaleRotateLasso by rememberUpdatedState(onScaleRotateLassoSelection)
  val currentOnReflowLassoToWidth by rememberUpdatedState(onReflowLassoToWidth)
  val currentSelectedBounds by rememberUpdatedState(selectedStrokeBoundsWorld)
  val currentOnCommitMove by rememberUpdatedState(onMoveTableEnd)

  val dispatchMove: (CanvasObjectKind, String, Float, Float) -> Unit = { kind, id, dx, dy ->
    when (kind) {
      CanvasObjectKind.IMAGE -> onMoveImage(id, dx, dy)
      CanvasObjectKind.TABLE -> onMoveTable(id, dx, dy)
      CanvasObjectKind.SHAPE -> onMoveShape(id, dx, dy)
      CanvasObjectKind.TEXT_BOX -> onMoveTextBox(id, dx, dy)
      CanvasObjectKind.STICKY_NOTE -> onMoveStickyNote(id, dx, dy)
      CanvasObjectKind.TAPE -> onMoveTape(id, dx, dy)
    }
  }

  val dispatchResize: (CanvasObjectKind, String, Float, Float) -> Unit = { kind, id, dw, dh ->
    when (kind) {
      CanvasObjectKind.IMAGE -> onResizeImage(id, dw, dh)
      CanvasObjectKind.TABLE -> onResizeTable(id, dw, dh)
      CanvasObjectKind.SHAPE -> onResizeShape(id, dw, dh)
      CanvasObjectKind.TEXT_BOX -> onResizeTextBox(id, dw)
      CanvasObjectKind.STICKY_NOTE -> onResizeStickyNote(id, dw, dh)
      CanvasObjectKind.TAPE -> onResizeTape(id, dw, dh)
    }
  }

  val dispatchDelete: (CanvasObjectKind, String) -> Unit = { kind, id ->
    when (kind) {
      CanvasObjectKind.IMAGE -> onDeleteImage(id)
      CanvasObjectKind.TABLE -> onDeleteTable(id)
      CanvasObjectKind.SHAPE -> onDeleteShape(id)
      CanvasObjectKind.TEXT_BOX -> onDeleteTextBox(id)
      CanvasObjectKind.STICKY_NOTE -> onDeleteStickyNote(id)
      CanvasObjectKind.TAPE -> onDeleteTape(id)
    }
  }

  val dispatchEditPrimary: (CanvasObjectKind, String) -> Unit = { kind, id ->
    when (kind) {
      CanvasObjectKind.TEXT_BOX -> objects.textBoxes.firstOrNull { it.id == id }?.let(onEditTextBox)
      CanvasObjectKind.STICKY_NOTE -> objects.stickyNotes.firstOrNull { it.id == id }?.let(onEditStickyNote)
      CanvasObjectKind.SHAPE -> objects.shapes.firstOrNull { it.id == id }?.let(onEditShapeLabel)
      CanvasObjectKind.TAPE -> objects.tapes.firstOrNull { it.id == id }?.let(onEditTape)
      CanvasObjectKind.TABLE -> onEditTableCell(id, 0, 0)
      else -> Unit
    }
  }

  val currentDispatchMove by rememberUpdatedState(dispatchMove)

  // 0a. Background object selection / long-press-drag hit test layer emitted as an independent
  // back sibling BEFORE BoxWithConstraints (not inside it) so foreground clicks inside BoxWithConstraints
  // stop hit-testing immediately without leaking to DrawingSurface, while empty-canvas taps fall through
  // this sibling cleanly into DrawingSurface underneath.
  Box(
    modifier = Modifier
      .fillMaxSize()
      .pointerInputWithSiblingFallthrough(key1 = Unit) {
        val touchSlop = viewConfiguration.touchSlop
        awaitEachGesture {
          val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
          val allowStylusSelect = currentActiveTool == EditorTool.PAN || currentActiveTool == EditorTool.LASSO
          if (currentIsReadingMode ||
            currentEditLayerMode != EditorEditLayerMode.CONTENT ||
            currentActiveTool == EditorTool.ERASER ||
            currentSelectedId != null ||
            down.type == PointerType.Eraser ||
            (down.type == PointerType.Stylus && !allowStylusSelect)
          ) {
            return@awaitEachGesture
          }

          val worldDown = currentCamera.screenToWorldPoint(down.position, currentDensity)
          val hit = CanvasObjectHitTester.hitTest(currentObjects, worldDown.x, worldDown.y)
            ?: return@awaitEachGesture

          val tool = currentActiveTool
          val isDirectSelectTool = tool == EditorTool.PAN ||
            tool == EditorTool.LASSO ||
            tool == EditorTool.SHAPE ||
            tool == EditorTool.TAPE
          val expectedType = down.type
          var movedDist = 0f
          var longPressed = false
          var dragging = false

          val timedOut = withTimeoutOrNull(250L) {
            while (true) {
              val ev = awaitPointerEvent(PointerEventPass.Initial)
              val pressed = ev.changes.filter { it.pressed }
              if (pressed.size >= 2 || pressed.any { it.type != expectedType }) {
                return@withTimeoutOrNull true
              }
              val main = ev.changes.firstOrNull { it.id == down.id } ?: ev.changes.firstOrNull()
              if (main == null || !main.pressed) {
                // Quick tap released before 250ms (Touch or Stylus in PAN/LASSO)
                if (isDirectSelectTool && movedDist < touchSlop &&
                  hit.kind != CanvasObjectKind.TAPE &&
                  hit.kind != CanvasObjectKind.STICKY_NOTE
                ) {
                  main?.consume()
                  currentOnSelectObject(hit.id)
                }
                return@withTimeoutOrNull true
              }
              val d = main.positionChange()
              movedDist += hypot(d.x, d.y)
              if (movedDist >= touchSlop) {
                if (tool == EditorTool.PAN && expectedType == PointerType.Stylus) {
                  // Stylus drag on an object in PAN mode immediately selects & moves it
                  main.consume()
                  currentOnSelectObject(hit.id)
                  longPressed = true
                }
                return@withTimeoutOrNull true
              }
            }
          }

          if (timedOut == null) {
            val stillSingle = currentEvent.changes.any {
              it.id == down.id && it.pressed && it.type == expectedType
            } && currentEvent.changes.count { it.pressed } == 1
            if (stillSingle) {
              longPressed = true
              currentEvent.changes.firstOrNull { it.id == down.id }?.consume()
              currentHaptic.performHapticFeedback(HapticFeedbackType.LongPress)
              currentOnLongPressSelect(hit.id)
            }
          }

          if (longPressed) {
            try {
              while (true) {
                val ev = awaitPointerEvent(PointerEventPass.Initial)
                val main = ev.changes.firstOrNull { it.id == down.id } ?: ev.changes.firstOrNull()
                if (main == null || !main.pressed || ev.changes.count { it.pressed } >= 2) {
                  break
                }
                main.consume()
                val d = main.positionChange()
                if (d != Offset.Zero) {
                  dragging = true
                  val s = currentScale.coerceAtLeast(0.02f)
                  currentDispatchMove(hit.kind, hit.id, d.x / s, d.y / s)
                }
              }
            } finally {
              if (dragging) currentOnCommitMove()
            }
          }
        }
      },
  )

  BoxWithConstraints(
    modifier = modifier
      .fillMaxSize()
      .clipToBounds(),
  ) {
    // 0. Background Decor interactive manipulation frames (ONLY rendered when BACKGROUND mode is ON; completely locked in CONTENT mode)
    if (!isReadingMode && editLayerMode == EditorEditLayerMode.BACKGROUND) {
      objects.backgroundDecors.forEach { decor ->
        BackgroundDecorEditHandle(
          decor = decor,
          camera = camera,
          density = density,
          isSelected = selectedBackgroundDecorId == decor.id,
          onSelect = { onSelectBackgroundDecor(decor.id) },
          onMove = { dx, dy -> onMoveBackgroundDecor(decor.id, dx, dy) },
          onMoveEnd = onMoveBackgroundDecorEnd,
          onResizeScale = { factor -> onResizeBackgroundDecor(decor.id, factor) },
          onRotateStep = { onRotateBackgroundDecor(decor.id, 15f) },
          onToggleTint = { onToggleBackgroundDecorTint(decor.id) },
          onToggleOpacity = {
            val nextAlpha = if (decor.opacity > 0.65f) 0.35f else 0.85f
            onUpdateBackgroundDecorOpacity(decor.id, nextAlpha)
          },
          onToggleClip = { onToggleBackgroundDecorClip(decor.id) },
          onDelete = { onDeleteBackgroundDecor(decor.id) },
        )
      }
    }

    // 1. Over-ink Transient Vector Overlays: Preview Shape/Tape, Snap Guides, Lasso Path, Selection Box, Vertical Space, Laser
    Canvas(modifier = Modifier.fillMaxSize()) {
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

    val allowObjectEdit = !isReadingMode && activeTool != EditorTool.PEN && activeTool != EditorTool.ERASER && !hideAllAnnotations
    val allowStickyExpand = activeTool != EditorTool.PEN && activeTool != EditorTool.ERASER && !hideAllAnnotations

    // 3. Over-Ink Collapsible Sticky Notes (rendered above ink)
    if (!hideAllAnnotations) {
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

      // 4. Over-Ink Memorization Tapes (rendered above ink so they mask handwritten answers)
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
          onGradeRating = onGradeTapeRating?.let { cb -> { rating -> cb(tape.id, rating) } },
        )
      }

      // 4b. Tappable PDF Text Highlights -> dictionary/translation/quiz popover (`R4-05`)
      if (objects.pdfHighlights.isNotEmpty() && activeTool != EditorTool.LASSO && !isReadingMode) {
        objects.pdfHighlights.forEach { hl ->
          val tl = camera.worldToScreenPoint(Offset(hl.rectLeftDp, hl.rectTopDp), density)
          val wDp = ((hl.rectRightDp - hl.rectLeftDp) * camera.zoom).coerceAtLeast(18f).dp
          val hDp = ((hl.rectBottomDp - hl.rectTopDp) * camera.zoom).coerceAtLeast(14f).dp
          Box(
            modifier = Modifier
              .offset { IntOffset(tl.x.roundToInt(), tl.y.roundToInt()) }
              .size(width = wDp, height = hDp)
              .clickable { onTapPdfHighlight(hl) },
          )
        }
      }

      // 4c. Tappable TextBox Action Entities (`G-11`: Dates/URLs/Phones) & Reference Links (`G-21`)
      if (allowObjectEdit && objects.textBoxes.isNotEmpty()) {
        objects.textBoxes.forEach { tb ->
          val entities = ActionEntityDetector.detectAll(tb.text).take(2)
          if (entities.isNotEmpty()) {
            val tl = camera.worldToScreenPoint(Offset(tb.x, tb.y), density)
            Row(
              horizontalArrangement = Arrangement.spacedBy(4.dp),
              modifier = Modifier.offset { IntOffset(tl.x.roundToInt(), (tl.y - 24f * density).roundToInt().coerceAtLeast(8)) },
            ) {
              entities.forEach { ent ->
                Surface(
                  onClick = { onTapActionEntity(ent) },
                  shape = RoundedCornerShape(10.dp),
                  color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.92f),
                  shadowElevation = 2.dp,
                ) {
                  Text(
                    text = "${ent.type.displayLabel}: ${ent.matchedText.take(16)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                  )
                }
              }
            }
          }
        }
      }

      if (objects.referenceLinks.isNotEmpty() && !isReadingMode) {
        @OptIn(ExperimentalFoundationApi::class)
        Column(
          verticalArrangement = Arrangement.spacedBy(4.dp),
          modifier = Modifier.align(Alignment.TopEnd).padding(top = 72.dp, end = 10.dp),
        ) {
          objects.referenceLinks.take(4).forEach { refLink ->
            val eraserMode = activeTool == EditorTool.ERASER
            Surface(
              shape = RoundedCornerShape(12.dp),
              color = if (eraserMode) MaterialTheme.colorScheme.error.copy(alpha = 0.92f) else Color(0xFF1E3A8A).copy(alpha = 0.88f),
              shadowElevation = 3.dp,
              modifier = Modifier.combinedClickable(
                onClick = {
                  if (eraserMode) onDeleteReferenceLink(refLink.id)
                  else onTapReferenceLink(refLink)
                },
                onLongClick = {
                  haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                  onDeleteReferenceLink(refLink.id)
                },
              ),
            ) {
              Text(
                text = if (eraserMode) "✕ 参照: p.${refLink.sourcePageIndex + 1} ${refLink.label.take(12)}" else "参照: p.${refLink.sourcePageIndex + 1} ${refLink.label.take(14)}",
                style = MaterialTheme.typography.labelSmall,
                color = Color.White,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
              )
            }
          }
        }
      }

      // 4d. Clickable Bidirectional Internal Links (`C-25`)
      if (objects.internalLinks.isNotEmpty() && !isReadingMode) {
        objects.internalLinks.forEach { link ->
          val sp = camera.worldToScreenPoint(Offset(link.sourceWorldX, link.sourceWorldY), density)
          Surface(
            onClick = { onTapInternalLink(link) },
            shape = RoundedCornerShape(10.dp),
            color = Color(0xFF0F766E).copy(alpha = 0.90f),
            shadowElevation = 3.dp,
            modifier = Modifier.offset { IntOffset(sp.x.roundToInt(), sp.y.roundToInt()) },
          ) {
            Text(
              text = "🔗 ${link.label.ifBlank { "P.${link.targetPageIndex + 1}" }}",
              style = MaterialTheme.typography.labelSmall,
              color = Color.White,
              modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            )
          }
        }
      }

      // 4e. Video Timestamp Resume badges on linked frame captures (`G-23`)
      if (activeTool != EditorTool.ERASER && !isReadingMode) {
        objects.images.filter { !it.linkedVideoUri.isNullOrBlank() && it.linkedVideoTimestampMs >= 0L }.forEach { img ->
          val sp = camera.worldToScreenPoint(Offset(img.x + 6f, img.y + 6f), density)
          val totalSec = img.linkedVideoTimestampMs / 1000L
          val label = String.format("▶ %02d:%02d 動画", totalSec / 60L, totalSec % 60L)
          Surface(
            onClick = { onOpenLinkedVideoFrame(img.linkedVideoUri!!, img.linkedVideoTimestampMs) },
            shape = RoundedCornerShape(10.dp),
            color = Color(0xFF1D4ED8).copy(alpha = 0.90f),
            shadowElevation = 3.dp,
            modifier = Modifier.offset { IntOffset(sp.x.roundToInt(), sp.y.roundToInt()) },
          ) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = Color.White, modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp))
          }
        }
      }

      // 4f. Co-Authoring Comment Pins (`G-38`)
      if (objects.comments.isNotEmpty() && activeTool != EditorTool.ERASER && !isReadingMode) {
        objects.comments.forEach { comment ->
          val sp = camera.worldToScreenPoint(Offset(comment.x, comment.y), density)
          Surface(
            onClick = { onTapCommentThread(comment) },
            shape = RoundedCornerShape(12.dp),
            color = if (comment.isResolved) Color(0xFF64748B).copy(alpha = 0.85f) else Color(0xFFF59E0B),
            shadowElevation = 4.dp,
            modifier = Modifier.offset { IntOffset(sp.x.roundToInt(), sp.y.roundToInt()) },
          ) {
            Text(
              text = if (comment.isResolved) "✓" else "💬 ${comment.body.take(10)}",
              style = MaterialTheme.typography.labelSmall,
              color = Color.White,
              modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
            )
          }
        }
      }
    }

    // 5. PDF Hyperlinks (clickable even in PEN mode via finger tap, margin-compensated for R1-20 & C-02)
    if (pageHyperlinks.isNotEmpty() && activeTool != EditorTool.ERASER && activeTool != EditorTool.LASSO) {
      pageHyperlinks.forEach { link ->
        val sx = effectivePageWidthDp / link.pageWidthPt.coerceAtLeast(1f)
        val sy = effectivePageHeightDp / link.pageHeightPt.coerceAtLeast(1f)
        val wx = pageMargin.leftDp + link.leftPt * sx
        val wy = pageMargin.topDp + link.topPt * sy
        val ww = ((link.rightPt - link.leftPt) * sx).coerceAtLeast(16f)
        val wh = ((link.bottomPt - link.topPt) * sy).coerceAtLeast(14f)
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

    // 6. Eraser Delete Chips for Under-Ink Objects & Polygon Vertex Handles
    if (activeTool == EditorTool.ERASER && !isReadingMode) {
      objects.shapes.forEach { shape ->
        val midWorld = Offset((shape.x1 + shape.x2) / 2f, (shape.y1 + shape.y2) / 2f)
        val sp = camera.worldToScreenPoint(midWorld, density)
        DeleteHandleChip(
          screenCenter = sp,
          density = density,
          contentDescription = "図形を削除",
          onClick = { onDeleteShape(shape.id) },
        )
      }
      objects.images.forEach { img ->
        val corner = camera.worldToScreenPoint(Offset(img.x + img.widthDp, img.y), density)
        DeleteHandleChip(
          screenCenter = corner,
          density = density,
          contentDescription = "画像削除",
          onClick = { onDeleteImage(img.id) },
        )
      }
      objects.tables.forEach { tbl ->
        val corner = camera.worldToScreenPoint(Offset(tbl.x + tbl.cols * tbl.cellWidthDp, tbl.y), density)
        DeleteHandleChip(
          screenCenter = corner,
          density = density,
          contentDescription = "表を削除",
          onClick = { onDeleteTable(tbl.id) },
        )
      }
      objects.textBoxes.forEach { tb ->
        val corner = camera.worldToScreenPoint(Offset(tb.x + tb.widthDp, tb.y), density)
        DeleteHandleChip(
          screenCenter = corner,
          density = density,
          contentDescription = "テキスト削除",
          onClick = { onDeleteTextBox(tb.id) },
        )
      }
      objects.fillRegions.forEach { region ->
        if (region.points.isNotEmpty()) {
          val cx = region.points.map { it.x }.average().toFloat()
          val cy = region.points.map { it.y }.average().toFloat()
          val center = camera.worldToScreenPoint(Offset(cx, cy), density)
          DeleteHandleChip(
            screenCenter = center,
            density = density,
            contentDescription = "塗り潰し削除",
            onClick = { onDeleteFillRegion(region.id) },
          )
        }
      }
    } else if (!isReadingMode && (allowObjectEdit || selectedObjectId != null)) {
      objects.shapes
        .filter { it.type == ShapeType.POLYGON && it.points.size >= 3 && (allowObjectEdit || it.id == selectedObjectId) }
        .forEach { shape ->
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

    // 7. Unified Selection Frame (move, resize, table cell edit & transparency toggle, delete, stylus fallthrough)
    if (!isReadingMode && editLayerMode == EditorEditLayerMode.CONTENT && activeTool != EditorTool.ERASER) {
      val selectedHit = CanvasObjectHitTester.findById(objects, selectedObjectId)
      if (selectedHit != null) {
        CanvasObjectSelectionFrame(
          hit = selectedHit,
          objects = objects,
          camera = camera,
          density = density,
          onMove = dispatchMove,
          onResize = dispatchResize,
          onMoveEnd = onMoveTableEnd,
          onDelete = dispatchDelete,
          onEditPrimary = dispatchEditPrimary,
          onEditTableCell = onEditTableCell,
          onToggleTableTransparent = onToggleTableTransparent,
          onAddTableRow = onAddTableRow,
          onRemoveTableRow = onRemoveTableRow,
          onAddTableCol = onAddTableCol,
          onRemoveTableCol = onRemoveTableCol,
          onDismiss = { onSelectObject(null) },
          onCreateConnector = onCreateConnector,
          onCropImage = onCropImage,
          onOcrImage = onOcrImage,
          onToggleAnchorInkToImage = onToggleAnchorInkToImage,
          onFlipHorizontal = { k, id -> onFlipObject(k, id, true) },
          onFlipVertical = { k, id -> onFlipObject(k, id, false) },
          onOpenAlignSheet = onOpenAlignSheet,
          onGroupObject = onGroupObject,
          containerWidthPx = constraints.maxWidth.toFloat(),
          containerHeightPx = constraints.maxHeight.toFloat(),
          maxBarWidthDp = maxWidth,
        )
      }
    }

    // 8. Lasso Selection Drag, Resize/Rotate Handles & Action Bar (Stylus + Finger via Initial pass)
    if (selectedStrokeBoundsWorld != null && !isReadingMode) {
      val tl = camera.worldToScreenPoint(Offset(selectedStrokeBoundsWorld.left, selectedStrokeBoundsWorld.top), density)
      val br = camera.worldToScreenPoint(Offset(selectedStrokeBoundsWorld.right, selectedStrokeBoundsWorld.bottom), density)
      val boxW = (br.x - tl.x).coerceAtLeast(48f)
      val boxH = (br.y - tl.y).coerceAtLeast(48f)

      // Selection body drag (both Stylus and Touch consumed on Initial pass so DrawingSurface never inks underneath)
      Box(
        modifier = Modifier
          .offset { IntOffset(tl.x.roundToInt(), tl.y.roundToInt()) }
          .testTag("lasso_selection_body")
          .size(width = (boxW / density).dp, height = (boxH / density).dp)
          .border(1.5.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(6.dp))
          .pointerInput(Unit) {
            awaitEachGesture {
              val down = awaitFirstDown(requireUnconsumed = true, pass = PointerEventPass.Initial)
              down.consume()
              while (true) {
                val ev = awaitPointerEvent(PointerEventPass.Initial)
                val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                if (!ch.pressed) {
                  ch.consume()
                  break
                }
                val delta = ch.positionChange()
                if (delta != Offset.Zero) {
                  currentOnMoveLasso(delta.x / currentScale, delta.y / currentScale)
                }
                ch.consume()
              }
              currentOnMoveLassoEnd()
            }
          },
      )

      // Bottom-right Scale Handle (sibling on top of body)
      Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.primaryContainer,
        border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary),
        modifier = Modifier
          .offset { IntOffset((tl.x + boxW - 13f * density).roundToInt(), (tl.y + boxH - 13f * density).roundToInt()) }
          .size(26.dp)
          .pointerInput(Unit) {
            awaitEachGesture {
              val down = awaitFirstDown(requireUnconsumed = true, pass = PointerEventPass.Initial)
              down.consume()
              while (true) {
                val ev = awaitPointerEvent(PointerEventPass.Initial)
                val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                if (!ch.pressed) {
                  ch.consume()
                  break
                }
                val drag = ch.positionChange()
                if (drag != Offset.Zero) {
                  val delta = (drag.x + drag.y) / (2f * currentScale * 120f)
                  currentOnScaleRotateLasso((1f + delta).coerceIn(0.85f, 1.15f), 0f)
                }
                ch.consume()
              }
              currentOnMoveLassoEnd()
            }
          },
      ) {
        Box(contentAlignment = Alignment.Center) {
          Icon(Icons.Default.OpenInFull, contentDescription = "拡縮", modifier = Modifier.size(14.dp))
        }
      }

      // Top-right Rotate Handle (sibling on top of body)
      Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.secondaryContainer,
        border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.secondary),
        modifier = Modifier
          .offset { IntOffset((tl.x + boxW - 13f * density).roundToInt(), (tl.y - 13f * density).roundToInt()) }
          .size(26.dp)
          .pointerInput(Unit) {
            awaitEachGesture {
              val down = awaitFirstDown(requireUnconsumed = true, pass = PointerEventPass.Initial)
              down.consume()
              while (true) {
                val ev = awaitPointerEvent(PointerEventPass.Initial)
                val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                if (!ch.pressed) {
                  ch.consume()
                  break
                }
                val drag = ch.positionChange()
                if (drag != Offset.Zero) {
                  val rad = (drag.x / currentScale) * 0.012f
                  currentOnScaleRotateLasso(1f, rad)
                }
                ch.consume()
              }
              currentOnMoveLassoEnd()
            }
          },
      ) {
        Box(contentAlignment = Alignment.Center) {
          Icon(Icons.AutoMirrored.Filled.RotateRight, contentDescription = "回転", modifier = Modifier.size(14.dp))
        }
      }

      // Middle-Right Smart Ink Reflow Width Handle (`G-02`, sibling on top of body)
      Surface(
        shape = RoundedCornerShape(10.dp),
        color = Color(0xFF06B6D4),
        border = BorderStroke(1.5.dp, Color.White),
        modifier = Modifier
          .offset { IntOffset((tl.x + boxW - 4f * density).roundToInt(), (tl.y + boxH / 2f - 12f * density).roundToInt()) }
          .pointerInput(Unit) {
            awaitEachGesture {
              val down = awaitFirstDown(requireUnconsumed = true, pass = PointerEventPass.Initial)
              down.consume()
              var liveReflowWidthDp = currentSelectedBounds?.width ?: 320f
              while (true) {
                val ev = awaitPointerEvent(PointerEventPass.Initial)
                val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                if (!ch.pressed) {
                  ch.consume()
                  break
                }
                val drag = ch.positionChange()
                if (drag != Offset.Zero) {
                  liveReflowWidthDp = (liveReflowWidthDp + drag.x / currentScale).coerceIn(140f, 900f)
                }
                ch.consume()
              }
              currentOnReflowLassoToWidth(liveReflowWidthDp)
            }
          },
      ) {
        Text(
          "⇄ 幅",
          style = MaterialTheme.typography.labelSmall,
          color = Color.White,
          modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
        )
      }

      var actionBarSizePx by remember { mutableStateOf(IntSize.Zero) }
      var showAiMenu by remember { mutableStateOf(false) }

      Surface(
        shape = RoundedCornerShape(18.dp),
        tonalElevation = 6.dp,
        shadowElevation = 6.dp,
        modifier = Modifier
          .offset {
            val padPx = 12f * density
            val topSafePx = 116f * density
            val containerW = constraints.maxWidth.toFloat()
            val containerH = constraints.maxHeight.toFloat()
            val barW = actionBarSizePx.width.toFloat().coerceAtLeast(240f * density)
            val barH = actionBarSizePx.height.toFloat().coerceAtLeast(48f * density)
            val clampedX = tl.x.coerceIn(padPx, (containerW - barW - padPx).coerceAtLeast(padPx))
            val aboveY = tl.y - barH - padPx
            val belowY = br.y + padPx
            val rawY = if (aboveY >= topSafePx) aboveY else belowY
            val clampedY = rawY.coerceIn(topSafePx, (containerH - barH - padPx).coerceAtLeast(topSafePx))
            IntOffset(clampedX.roundToInt(), clampedY.roundToInt())
          }
          .widthIn(max = (maxWidth - 24.dp).coerceAtLeast(180.dp))
          .onSizeChanged { actionBarSizePx = it }
          .testTag("lasso_action_bar")
          .pointerInput(Unit) {},
      ) {
        Row(
          modifier = Modifier
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 6.dp, vertical = 2.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          if (showLassoTransforms) {
            var transformMenu by remember { mutableStateOf(false) }
            TextButton(onClick = { transformMenu = true }) {
              Text("変形 ▾")
              DropdownMenu(expanded = transformMenu, onDismissRequest = { transformMenu = false }) {
                @Composable fun apply(label: String, scale: Float, angle: Float) {
                  DropdownMenuItem(text = { Text(label) }, onClick = {
                    transformMenu = false
                    onScaleRotateLassoSelection(scale, angle)
                    onMoveLassoSelectionEnd()
                  })
                }
                apply("10% 拡大", 1.1f, 0f)
                apply("10% 縮小", 0.9f, 0f)
                if (allowQuarterTurn) apply("右に90度回転", 1f, (Math.PI / 2).toFloat())
                if (allowQuarterTurn) apply("左に90度回転", 1f, (-Math.PI / 2).toFloat())
              }
            }
            IconButton(onClick = { onCopyLassoSelection(false) }, modifier = Modifier.size(48.dp)) {
              Icon(Icons.Default.ContentCopy, contentDescription = "コピー", modifier = Modifier.size(18.dp))
            }
            IconButton(onClick = { onCopyLassoSelection(true) }, modifier = Modifier.size(48.dp)) {
              Icon(Icons.Default.Crop, contentDescription = "切り取り", modifier = Modifier.size(18.dp))
            }
          }
          IconButton(onClick = onDuplicateLassoSelection, modifier = Modifier.size(48.dp)) {
            Icon(Icons.Default.Add, contentDescription = "複製", modifier = Modifier.size(18.dp))
          }
          IconButton(onClick = onDeleteLassoSelection, modifier = Modifier.size(48.dp)) {
            Icon(Icons.Default.Delete, contentDescription = "削除", modifier = Modifier.size(18.dp))
          }
          IconButton(onClick = onRestyleLasso, modifier = Modifier.size(48.dp)) {
            Icon(Icons.Default.Brush, contentDescription = "選択ペン色で変更", modifier = Modifier.size(18.dp))
          }
          TextButton(onClick = onConvertLassoToText) {
            Icon(Icons.Default.TextFields, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(3.dp))
            Text("活字化", style = MaterialTheme.typography.labelSmall)
          }
          Box {
            TextButton(onClick = { showAiMenu = true }) {
              Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(Modifier.width(3.dp))
              Text("AI・加工", style = MaterialTheme.typography.labelSmall)
              Icon(Icons.Default.ArrowDropDown, contentDescription = null, modifier = Modifier.size(16.dp))
            }
            DropdownMenu(
              expanded = showAiMenu,
              onDismissRequest = { showAiMenu = false },
            ) {
              DropdownMenuItem(
                text = { Text("美文字") },
                onClick = { showAiMenu = false; onBeautifyLasso() },
              )
              DropdownMenuItem(
                text = { Text("整列") },
                leadingIcon = { Icon(Icons.AutoMirrored.Filled.FormatAlignLeft, contentDescription = null, modifier = Modifier.size(18.dp)) },
                onClick = { showAiMenu = false; onAlignLasso() },
              )
              DropdownMenuItem(
                text = { Text("折返") },
                leadingIcon = { Icon(Icons.AutoMirrored.Filled.WrapText, contentDescription = null, modifier = Modifier.size(18.dp)) },
                onClick = { showAiMenu = false; onReflowLasso() },
              )
              DropdownMenuItem(
                text = { Text("スペルチェック") },
                leadingIcon = { Icon(Icons.Default.Spellcheck, contentDescription = null, modifier = Modifier.size(18.dp)) },
                onClick = { showAiMenu = false; onSpellCheckLasso() },
              )
              DropdownMenuItem(
                text = { Text("日本語翻訳") },
                leadingIcon = { Icon(Icons.Default.Translate, contentDescription = null, modifier = Modifier.size(18.dp)) },
                onClick = { showAiMenu = false; onTranslateLasso() },
              )
              DropdownMenuItem(
                text = { Text("理解を深める (AI解説)") },
                leadingIcon = { Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp)) },
                onClick = {
                  showAiMenu = false
                  onAnalyzeLassoWithAi("この選択範囲の手書き・図解をわかりやすく解説してください。")
                },
              )
              DropdownMenuItem(
                text = { Text("LaTeX 変換 (AI)") },
                leadingIcon = { Icon(Icons.Default.Functions, contentDescription = null, modifier = Modifier.size(18.dp)) },
                onClick = {
                  showAiMenu = false
                  onAnalyzeLassoWithAi("この手書き数式・記号をLaTeX形式に変換して説明してください。")
                },
              )
              DropdownMenuItem(
                text = { Text("LaTeX コピー") },
                onClick = { showAiMenu = false; onCopyLassoMathLatex() },
              )
              DropdownMenuItem(
                text = { Text("STEM 数理ソルバー") },
                onClick = { showAiMenu = false; onSolveLassoInStem() },
              )
              DropdownMenuItem(
                text = { Text("Wikipedia 検索") },
                onClick = { showAiMenu = false; onSearchLassoInWikipedia() },
              )
              DropdownMenuItem(
                text = { Text("Google 検索") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                onClick = { showAiMenu = false; onSearchLassoInGoogle() },
              )
              DropdownMenuItem(
                text = { Text("図解清書") },
                onClick = { showAiMenu = false; onBeautifyDiagram() },
              )
              DropdownMenuItem(
                text = { Text("遠近変形") },
                onClick = {
                  showAiMenu = false
                  val b = selectedStrokeBoundsWorld
                  val src = listOf(
                    Offset(b.left, b.top),
                    Offset(b.right, b.top),
                    Offset(b.right, b.bottom),
                    Offset(b.left, b.bottom),
                  )
                  val dx = b.width * 0.12f
                  val dst = listOf(
                    Offset(b.left + dx, b.top),
                    Offset(b.right - dx, b.top),
                    Offset(b.right, b.bottom),
                    Offset(b.left, b.bottom),
                  )
                  onApplyLassoPerspectiveWarp(src, dst)
                },
              )
              DropdownMenuItem(
                text = { Text("マップへ抜粋") },
                leadingIcon = { Icon(Icons.Default.AccountTree, contentDescription = null, modifier = Modifier.size(18.dp)) },
                onClick = { showAiMenu = false; onExtractLassoToMindMap() },
              )
              DropdownMenuItem(
                text = { Text("マイ図形登録") },
                leadingIcon = { Icon(Icons.Default.Star, contentDescription = null, modifier = Modifier.size(18.dp)) },
                onClick = { showAiMenu = false; onSaveLassoAsStamp() },
              )
              DropdownMenuItem(
                text = { Text("クイズ生成") },
                onClick = { showAiMenu = false; onGenerateLassoQuiz() },
              )
            }
          }
          IconButton(onClick = onClearLassoSelection, modifier = Modifier.size(48.dp)) {
            Icon(Icons.Default.Close, contentDescription = "選択解除", modifier = Modifier.size(18.dp))
          }
        }
      }
    }

    if (activeTool == EditorTool.LASSO && selectedStrokeBoundsWorld == null && hasCopiedLassoSelection && !isReadingMode) {
      Surface(
        onClick = onPasteLassoSelection,
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.primaryContainer,
        shadowElevation = 4.dp,
        modifier = Modifier
          .align(Alignment.TopCenter)
          .padding(top = 132.dp),
      ) {
        Text(
          "ここに貼り付け",
          style = MaterialTheme.typography.labelMedium,
          color = MaterialTheme.colorScheme.onPrimaryContainer,
          modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
        )
      }
    }

    // 9. Rotatable Snap Straightedge Ruler (R1-12)
    if (isRulerVisible && !isReadingMode) {
      val rulerPivot = camera.worldToScreenPoint(Offset(rulerOriginXDp + pageWidthDp * 0.5f, rulerYDp), density)
      var lengthFactor by remember { mutableStateOf(1f) }
      var fixed by remember { mutableStateOf(false) }
      val rulerW = (pageWidthDp * camera.zoom * lengthFactor).dp
      val rulerWpx = pageWidthDp * scale * lengthFactor
      Surface(
        shape = RoundedCornerShape(6.dp),
        color = Color(0xFFFFF8E1).copy(alpha = 0.90f),
        border = BorderStroke(1.5.dp, Color(0xFFB45309)),
        shadowElevation = 4.dp,
        modifier = Modifier
          .offset { IntOffset((rulerPivot.x - rulerWpx * 0.5f).roundToInt(), rulerPivot.y.roundToInt()) }
          .size(width = rulerW, height = 38.dp)
          .rotate(rulerAngleDeg)
          .pointerInput(fixed) {
            detectTransformGestures { _, pan, zoom, rotation ->
              if (!fixed) lengthFactor = (lengthFactor * zoom).coerceIn(.35f, 2f)
              currentOnMoveRulerDelta(pan.x / currentScale, pan.y / currentScale)
              if (!fixed && rotation != 0f) {
                currentOnRotateRuler(rotation)
              }
            }
          },
      ) {
        Box(modifier = Modifier.fillMaxSize()) {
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
          Text(if (fixed) "🔒" else "↻", Modifier.align(Alignment.CenterStart).padding(start=8.dp),
            color = Color(0xFF78350F),style = MaterialTheme.typography.titleLarge)
          Surface(
            color = Color(0xFF78350F),
            shape = RoundedCornerShape(6.dp),
            modifier = Modifier.align(Alignment.CenterEnd).padding(end = 6.dp),
          ) {
            Row {
              Text(if (fixed) "🔒 固定を解除" else "長さと角度を固定", color = Color.White,
                style = MaterialTheme.typography.labelSmall,
                modifier = Modifier.clickable { fixed = !fixed }.padding(6.dp))
              Text("${rulerAngleDeg.roundToInt()}° · 水平に戻す", color = Color.White,
                style = MaterialTheme.typography.labelSmall, modifier = Modifier.clickable {
                  fixed = false
                  lengthFactor = 1f
                  currentOnRotateRuler(-rulerAngleDeg)
                }.padding(6.dp))
            }
          }
        }
      }
    }

    // 10. Interactive Protractor Overlay (R4-03)
    if (isProtractorVisible && !isReadingMode) {
      var upper by remember { mutableStateOf(false) }
      val centerScreen = camera.worldToScreenPoint(protractorCenterDp, density)
      val sizeDp = 210f
      val sizePx = sizeDp * density
      Box(
        modifier = Modifier
          .offset { IntOffset((centerScreen.x - sizePx * 0.5f).roundToInt(), (centerScreen.y - sizePx * 0.5f).roundToInt()) }
          .size(sizeDp.dp)
          .pointerInput(Unit) {
            detectTransformGestures { _, pan, _, rotation ->
              currentOnMoveProtractor(pan.x / currentScale, pan.y / currentScale)
              if (rotation != 0f) currentOnRotateProtractor(rotation)
            }
          },
      ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
          val cx = size.width * 0.5f
          val cy = size.height * 0.5f
          val r = size.minDimension * 0.44f
          drawArc(
            color = Color(0xFFE0F2FE).copy(alpha = 0.72f),
            startAngle = 180f,
            sweepAngle = 180f,
            useCenter = true,
            topLeft = Offset(cx - r, cy - r),
            size = Size(r * 2f, r * 2f),
          )
          drawArc(
            color = Color(0xFF0284C7),
            startAngle = 180f,
            sweepAngle = 180f,
            useCenter = true,
            topLeft = Offset(cx - r, cy - r),
            size = Size(r * 2f, r * 2f),
            style = ComposeStroke(width = 2.dp.toPx()),
          )
          for (deg in 0..180 step 15) {
            val rad = Math.toRadians((180 + deg).toDouble())
            val inner = if (deg % 45 == 0) r * 0.78f else r * 0.88f
            drawLine(
              color = Color(0xFF0369A1),
              start = Offset((cx + inner * cos(rad)).toFloat(), (cy + inner * sin(rad)).toFloat()),
              end = Offset((cx + r * cos(rad)).toFloat(), (cy + r * sin(rad)).toFloat()),
              strokeWidth = if (deg % 45 == 0) 2f else 1.2f,
            )
          }
          val rayRad = Math.toRadians((-protractorAngleDeg).toDouble())
          drawLine(
            color = Color(0xFFDC2626),
            start = Offset(cx, cy),
            end = Offset((cx + r * 1.08f * cos(rayRad)).toFloat(), (cy + r * 1.08f * sin(rayRad)).toFloat()),
            strokeWidth = 2.5.dp.toPx(),
          )
        }
        Surface(
          shape = RoundedCornerShape(8.dp),
          color = Color(0xFF0369A1),
          modifier = Modifier.align(if (upper) Alignment.TopCenter else Alignment.BottomCenter).padding(vertical = 18.dp),
        ) {
          androidx.compose.foundation.layout.Row {
            Text(if (upper) "↓" else "↑", color = Color.White,modifier = Modifier.clickable { upper = !upper }.padding(8.dp))
            Text("−15°", color = Color.White, modifier = Modifier.clickable { currentOnRotateProtractor(-15f) }.padding(8.dp))
            Text("${protractorAngleDeg.roundToInt()}° ＋15°", color = Color.White,
              modifier = Modifier.clickable { currentOnRotateProtractor(15f) }.padding(8.dp))
            Text("水平", color = Color.White,
              modifier = Modifier.clickable { currentOnRotateProtractor(-protractorAngleDeg) }.padding(8.dp))
          }
        }
      }
    }

    // 11. Interactive Compass Overlay for Circle/Arc Drafting (R4-03)
    if (isCompassVisible && !isReadingMode) {
      val centerScreen = camera.worldToScreenPoint(compassCenterDp, density)
      var radiusLocked by remember { mutableStateOf(false) }
      val rPx = (compassRadiusDp * scale).coerceAtLeast(24f * density)
      Box(
        modifier = Modifier
          .offset { IntOffset((centerScreen.x - rPx).roundToInt(), (centerScreen.y - rPx).roundToInt()) }
          .size((rPx * 2f / density).dp),
      ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
          val cx = size.width * 0.5f
          val cy = size.height * 0.5f
          val radius = size.minDimension * 0.5f
          drawCircle(
            color = Color(0xFF7C3AED),
            radius = radius,
            center = Offset(cx, cy),
            style = ComposeStroke(
              width = 2.dp.toPx(),
              pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f), 0f),
            ),
          )
          drawCircle(color = Color(0xFF7C3AED), radius = 5.dp.toPx(), center = Offset(cx, cy))
          drawLine(Color(0xFF7C3AED), Offset(cx, cy), Offset(size.width, cy), strokeWidth = 1.5.dp.toPx())
        }
        // Center drag pivot
        Box(
          modifier = Modifier
            .align(Alignment.Center)
            .size(44.dp)
            .border(2.dp, Color(0xff7c3aed), CircleShape)
            .pointerInput(Unit) {
              detectDragGestures { change, drag ->
                change.consume()
                currentOnMoveCompass(drag.x / currentScale, drag.y / currentScale)
              }
            },
        )
        if (!radiusLocked) Surface(
          shape = RoundedCornerShape(6.dp),
          color = Color(0xFF7C3AED),
          modifier = Modifier
            .align(Alignment.CenterEnd)
            .size(36.dp)
            .pointerInput(Unit) {
              detectDragGestures { change, drag ->
                change.consume()
                currentOnResizeCompass(drag.x / currentScale)
              }
            },
        ) {
          Box(contentAlignment = Alignment.Center) {
            Icon(Icons.Default.OpenInFull, contentDescription = "半径変更", tint = Color.White, modifier = Modifier.size(13.dp))
          }
        }
        Surface(
          onClick = onStampCompassCircle,
          shape = RoundedCornerShape(10.dp),
          color = Color(0xFF7C3AED),
          modifier = Modifier.align(Alignment.BottomCenter),
        ) {
          Text(
            "円を描く",
            color = Color.White,
            style = MaterialTheme.typography.labelSmall,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
          )
        }
      }
      Surface(shape = RoundedCornerShape(8.dp), color = Color(0xFF54289D),
        modifier = Modifier.offset {
          IntOffset((centerScreen.x - 65f * density).roundToInt().coerceAtLeast(0),
            (centerScreen.y - rPx - 44f * density).roundToInt().coerceAtLeast(0))
        }.clickable { radiusLocked = !radiusLocked }) {
        Text("半径 ${compassRadiusDp.roundToInt()} dp · " + (if (radiusLocked) "固定中　解除" else "固定する"),
          color = Color.White, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(10.dp))
      }
    }
  }
}

@Composable
private fun DeleteHandleChip(
  screenCenter: Offset,
  density: Float,
  contentDescription: String,
  onClick: () -> Unit,
) {
  Surface(
    onClick = onClick,
    shape = CircleShape,
    color = MaterialTheme.colorScheme.errorContainer,
    shadowElevation = 2.dp,
    modifier = Modifier
      .offset { IntOffset((screenCenter.x - 13f * density).roundToInt(), (screenCenter.y - 13f * density).roundToInt()) }
      .size(26.dp),
  ) {
    Box(contentAlignment = Alignment.Center) {
      Icon(Icons.Default.Close, contentDescription = contentDescription, modifier = Modifier.size(14.dp))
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
  onGradeRating: ((FsrsRating) -> Unit)? = null,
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
        if (onGradeRating != null) {
          listOf(
            FsrsRating.AGAIN to Color(0xFFEF4444),
            FsrsRating.HARD to Color(0xFFF59E0B),
            FsrsRating.GOOD to Color(0xFF10B981),
            FsrsRating.EASY to Color(0xFF0284C7),
          ).forEach { (r, col) ->
            Surface(onClick = { onGradeRating(r) }, shape = RoundedCornerShape(8.dp), color = col) {
              Text(r.label, style = MaterialTheme.typography.labelSmall, color = Color.White, modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp))
            }
          }
        } else {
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
}

@Composable
private fun BackgroundDecorEditHandle(
  decor: BackgroundDecorItem,
  camera: CanvasCamera,
  density: Float,
  isSelected: Boolean,
  onSelect: () -> Unit,
  onMove: (Float, Float) -> Unit,
  onMoveEnd: () -> Unit,
  onResizeScale: (Float) -> Unit,
  onRotateStep: () -> Unit,
  onToggleTint: () -> Unit,
  onToggleOpacity: () -> Unit,
  onToggleClip: () -> Unit,
  onDelete: () -> Unit,
) {
  val currentScale by rememberUpdatedState(camera.zoom * density)
  val currentOnMove by rememberUpdatedState(onMove)
  val currentOnMoveEnd by rememberUpdatedState(onMoveEnd)
  val tl = camera.worldToScreenPoint(Offset(decor.x, decor.y), density)
  val wDp = (decor.widthDp * camera.zoom).coerceAtLeast(48f).dp
  val hDp = (decor.heightDp * camera.zoom).coerceAtLeast(36f).dp

  Box(
    modifier = Modifier
      .offset { IntOffset(tl.x.roundToInt(), tl.y.roundToInt()) }
      .size(width = wDp, height = hDp)
      .rotate(decor.rotationDegrees)
      .border(
        width = if (isSelected) 2.dp else 1.dp,
        color = if (isSelected) Color(0xFF047857) else Color(0xFF047857).copy(alpha = 0.5f),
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
      },
  ) {
    if (isSelected) {
      Row(
        modifier = Modifier
          .align(Alignment.TopEnd)
          .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.94f), RoundedCornerShape(10.dp))
          .horizontalScroll(rememberScrollState())
          .padding(horizontal = 4.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
      ) {
        IconButton(onClick = { onResizeScale(1.15f) }, modifier = Modifier.size(48.dp)) {
          Icon(Icons.Default.OpenInFull, contentDescription = "拡大", modifier = Modifier.size(14.dp))
        }
        IconButton(onClick = onRotateStep, modifier = Modifier.size(48.dp)) {
          Icon(Icons.AutoMirrored.Filled.RotateRight, contentDescription = "回転", modifier = Modifier.size(14.dp))
        }
        IconButton(onClick = onToggleTint, modifier = Modifier.size(48.dp)) {
          Icon(
            Icons.Default.Palette,
            contentDescription = "単色ティント切替",
            tint = if (decor.useTint) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(14.dp),
          )
        }
        IconButton(onClick = onToggleOpacity, modifier = Modifier.size(48.dp)) {
          Icon(Icons.Default.Visibility, contentDescription = "透明度切替", modifier = Modifier.size(14.dp))
        }
        IconButton(onClick = onToggleClip, modifier = Modifier.size(48.dp)) {
          Icon(
            Icons.Default.Crop,
            contentDescription = "ページ内クリップ",
            tint = if (decor.clipToPageBounds) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(14.dp),
          )
        }
        IconButton(onClick = onDelete, modifier = Modifier.size(48.dp)) {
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
