package com.mynote.app.ui.editor

import com.mynote.app.data.EraserSize
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.toRect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.drawscope.Stroke as ComposeStroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.withSaveLayer
import androidx.compose.ui.input.pointer.PointerEvent
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.PointerInputEventHandler
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.SuspendingPointerInputModifierNode
import androidx.compose.ui.input.pointer.isCtrlPressed
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.isTertiaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.node.DelegatingNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.PointerInputModifierNode
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.util.fastForEach
import androidx.core.graphics.withSave
import androidx.ink.brush.Brush
import androidx.ink.brush.InputToolType
import androidx.ink.brush.StockBrushes
import com.mynote.app.data.WritingLoad
import androidx.ink.geometry.Intersection.intersects
import androidx.ink.geometry.MutableVec
import androidx.ink.rendering.android.canvas.CanvasStrokeRenderer
import androidx.ink.strokes.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import com.mynote.app.data.FingerTouchMode
import com.mynote.app.data.PenFeedbackManager
import com.mynote.app.data.PenToolType
import com.mynote.app.data.ShapeGuideMode
import com.mynote.app.data.ShapeRecognizer
import com.mynote.app.data.SnapTargetResult
import com.mynote.app.data.StylusButtonAction
import com.mynote.app.data.TimedStroke
import kotlin.math.abs
import kotlin.math.hypot

enum class EditorTool(val label: String) {
  PEN("ペン"),
  ERASER("消しゴム"),
  LASSO("なげなわ"),
  SHAPE("図形"),
  TAPE("暗記テープ"),
  VERTICAL_SPACE("縦余白"),
  LASER("レーザー"),
  PDF_TEXT_EDIT("PDF文字"),
  PAN("移動"),
  FILL_REGION("塗潰"),
  NUDGE("押し曲げ"),
}

data class LayerRenderData(
  val id: String,
  val isVisible: Boolean,
  val opacity: Float,
  val isLocked: Boolean,
  val strokes: List<TimedStroke>,
)

data class StripPageStrokeLayer(
  val pageId: String,
  val topYDp: Float,
  val layers: List<LayerRenderData>,
  val pageHeightDp: Float = 1123f,
  val leftXDp: Float = 0f,
  val pageWidthDp: Float = Float.MAX_VALUE,
)

/**
 * Multi-layer Ink drawing surface supporting:
 * - Flicker-free wet/dry handoff
 * - Finger touch modes (Draw / Pan / Lasso / Disabled) + stylus side-button eraser & hover nib cursor
 * - Zoom lock flag (allows panning while preventing accidental pinch scaling)
 * - Cross-page Audio-to-Ink sync dimming + reverse tap-on-stroke audio seek
 * - Straightedge ruler overlay guide when drawing
 */
@Composable
fun DrawingSurface(
  layers: List<LayerRenderData>,
  activeLayerId: String,
  activeLayerLocked: Boolean,
  canvasStrokeRenderer: CanvasStrokeRenderer?,
  currentBrush: Brush?,
  activeTool: EditorTool,
  camera: CanvasCamera,
  smartInversion: Boolean,
  stylusOnlyDrawing: Boolean,
  audioSyncClipRange: LongRange?,
  audioSyncCutoffMs: Long?,
  onCameraTransform: (centroid: Offset, panDelta: Offset, zoomChange: Float) -> Unit,
  onStrokesFinished: (List<Stroke>) -> Unit,
  onEraseStart: () -> Unit,
  onEraseDrag: (screenX: Float, screenY: Float) -> Unit,
  onEraseEnd: () -> Unit,
  onLassoStart: (worldPos: Offset) -> Unit,
  onLassoDrag: (worldPos: Offset) -> Unit,
  onLassoEnd: () -> Unit,
  onShapeStart: (worldPos: Offset) -> Unit,
  onShapeDrag: (worldPos: Offset) -> Unit,
  onShapeEnd: () -> Unit,
  onTapeStart: (worldPos: Offset) -> Unit,
  onTapeDrag: (worldPos: Offset) -> Unit,
  onTapeEnd: () -> Unit,
  onVerticalSpaceStart: (world: Offset) -> Unit,
  onVerticalSpaceDrag: (deltaYDp: Float) -> Unit,
  onVerticalSpaceEnd: () -> Unit,
  onLaserPoint: (worldPos: Offset) -> Unit,
  onTwoFingerTap: () -> Unit,
  onThreeFingerTap: () -> Unit,
  modifier: Modifier = Modifier,
  fingerTouchMode: FingerTouchMode = FingerTouchMode.DRAW,
  isZoomLocked: Boolean = false,
  isCanvasLocked: Boolean = false,
  stylusPrimaryButtonAction: StylusButtonAction = StylusButtonAction.LASSO,
  stylusSecondaryButtonAction: StylusButtonAction = StylusButtonAction.ERASER,
  onStylusButtonAction: (StylusButtonAction) -> Unit = {},
  isAudioSyncTapSeekActive: Boolean = false,
  onTapStrokeForAudioSeek: (Long) -> Unit = {},
  stripPages: List<StripPageStrokeLayer> = emptyList(),
  strokeRenderGeneration: Long = 0L,
  onPdfTextTap: (worldPos: Offset) -> Unit = {},
  onWritingStart: () -> Unit = {},
  onRailProximity: (Offset?) -> Unit = {},
  onPointerDownOnCanvas: () -> Unit = {},
  hideAllAnnotations: Boolean = false,
  customEraserDiameter: Float = 0f,
  eraserSize: EraserSize = EraserSize.SMALL,
  pressureEraseEnabled: Boolean = true,
  onEraseDragWithPressure: ((screenX: Float, screenY: Float, pressure: Float) -> Unit)? = null,
  onFourFingerTap: () -> Unit = {},
  penSoundEnabled: Boolean = false,
  penHapticEnabled: Boolean = false,
  penFeedbackManager: PenFeedbackManager? = null,
  inkReplayCutoffMs: Long? = null,
  onMouseWheelScroll: (deltaY: Float) -> Unit = {},
  onMouseWheelZoom: (deltaY: Float, pointerScreenPos: Offset) -> Unit = { _, _ -> },
  activeShapeGuide: ShapeGuideMode? = null,
  magneticSnapTarget: SnapTargetResult? = null,
  onTapFloodFill: ((worldPos: Offset) -> Unit)? = null,
  onLongPressFloodFill: ((worldPos: Offset) -> Unit)? = null,
  customBrushes: List<com.mynote.app.data.CustomBrushProfile> = emptyList(),
  nudgeRadiusDp: Float = 36f,
  onNudgeDrag: (worldPos: Offset, deltaWorld: Offset, radiusDp: Float) -> Unit = { _, _, _ -> },
  onNudgeEnd: () -> Unit = {},
  onSwipePage: ((Int) -> Unit)? = null,
) {
  val density = LocalDensity.current.density
  val hostView = LocalView.current

  var pendingStrokes by remember(activeLayerId) { mutableStateOf<List<Stroke>>(emptyList()) }
  var hoverScreenPos by remember { mutableStateOf<Offset?>(null) }

  val activeStrokes = layers.firstOrNull { it.id == activeLayerId }?.strokes.orEmpty()
  var lastSeenGeneration by remember(activeLayerId) { mutableLongStateOf(strokeRenderGeneration) }
  SideEffect {
    if (strokeRenderGeneration != lastSeenGeneration) {
      lastSeenGeneration = strokeRenderGeneration
      pendingStrokes = emptyList()
    } else if (pendingStrokes.isNotEmpty()) {
      pendingStrokes = if (activeStrokes.isEmpty()) {
        pendingStrokes
      } else {
        pendingStrokes.filter { pending -> activeStrokes.none { it.stroke === pending } }
      }
    }
  }

  val worldToScreenAndroidMatrix = remember(camera, density) {
    camera.worldToScreenAndroidMatrix(density)
  }
  val screenToWorldComposeMatrix = remember(camera, density) {
    camera.screenToWorldComposeMatrix(density)
  }
  val identityComposeMatrix = remember { Matrix() }

  val layerPaint = remember { Paint() }
  val multiplyPaint = remember { Paint().apply { blendMode = BlendMode.Multiply } }
  val dimmedPaint = remember { Paint().apply { alpha = 0.22f } }

  val currentBrushState by rememberUpdatedState(currentBrush)
  val currentSwipePage by rememberUpdatedState(onSwipePage)
  val currentCamera by rememberUpdatedState(camera)
  val currentStylusOnly by rememberUpdatedState(stylusOnlyDrawing)
  val currentFingerMode by rememberUpdatedState(fingerTouchMode)
  val currentZoomLocked by rememberUpdatedState(isZoomLocked)
  val currentCanvasLocked by rememberUpdatedState(isCanvasLocked)
  val currentStylusPrimaryAct by rememberUpdatedState(stylusPrimaryButtonAction)
  val currentStylusSecondaryAct by rememberUpdatedState(stylusSecondaryButtonAction)
  val currentOnStylusButtonAct by rememberUpdatedState(onStylusButtonAction)
  val currentTapSeekActive by rememberUpdatedState(isAudioSyncTapSeekActive)
  val currentLayers by rememberUpdatedState(layers)
  val currentStripPages by rememberUpdatedState(stripPages)
  val currentOnTapSeek by rememberUpdatedState(onTapStrokeForAudioSeek)
  val currentOnCameraTransform by rememberUpdatedState(onCameraTransform)
  val currentOnEraseStart by rememberUpdatedState(onEraseStart)
  val currentOnEraseDrag by rememberUpdatedState(onEraseDrag)
  val currentOnEraseEnd by rememberUpdatedState(onEraseEnd)
  val currentOnLassoStart by rememberUpdatedState(onLassoStart)
  val currentOnLassoDrag by rememberUpdatedState(onLassoDrag)
  val currentOnLassoEnd by rememberUpdatedState(onLassoEnd)
  val currentOnShapeStart by rememberUpdatedState(onShapeStart)
  val currentOnShapeDrag by rememberUpdatedState(onShapeDrag)
  val currentOnShapeEnd by rememberUpdatedState(onShapeEnd)
  val currentOnTapeStart by rememberUpdatedState(onTapeStart)
  val currentOnTapeDrag by rememberUpdatedState(onTapeDrag)
  val currentOnTapeEnd by rememberUpdatedState(onTapeEnd)
  val currentOnVerticalSpaceStart by rememberUpdatedState(onVerticalSpaceStart)
  val currentOnVerticalSpaceDrag by rememberUpdatedState(onVerticalSpaceDrag)
  val currentOnVerticalSpaceEnd by rememberUpdatedState(onVerticalSpaceEnd)
  val currentOnLaserPoint by rememberUpdatedState(onLaserPoint)
  val currentOnTwoFingerTap by rememberUpdatedState(onTwoFingerTap)
  val currentOnThreeFingerTap by rememberUpdatedState(onThreeFingerTap)
  val currentOnFourFingerTap by rememberUpdatedState(onFourFingerTap)
  val currentOnEraseDragWithPressure by rememberUpdatedState(onEraseDragWithPressure)
  val currentPenSoundEnabled by rememberUpdatedState(penSoundEnabled)
  val currentPenHapticEnabled by rememberUpdatedState(penHapticEnabled)
  val currentFeedbackManager by rememberUpdatedState(penFeedbackManager)
  val currentOnPdfTextTap by rememberUpdatedState(onPdfTextTap)
  val railProximity by rememberUpdatedState(onRailProximity)
  val currentOnWritingStart by rememberUpdatedState(onWritingStart)
  val currentOnPointerDownOnCanvas by rememberUpdatedState(onPointerDownOnCanvas)
  val currentActiveToolState by rememberUpdatedState(activeTool)
  val currentActiveLayerLocked by rememberUpdatedState(activeLayerLocked)
  val currentOnStrokesFinished by rememberUpdatedState(onStrokesFinished)
  val currentDensity by rememberUpdatedState(density)
  var eraserCursor by remember { mutableStateOf<Pair<Offset, Float>?>(null) }
  val eraseSample by rememberUpdatedState<(Offset, Float) -> Unit> { position, pressure ->
    eraserCursor = position to pressure
    val handler = currentOnEraseDragWithPressure
    if (handler != null) handler(position.x, position.y, pressure)
    else currentOnEraseDrag(position.x, position.y)
  }
  val currentOnMouseWheelScroll by rememberUpdatedState(onMouseWheelScroll)
  val currentOnMouseWheelZoom by rememberUpdatedState(onMouseWheelZoom)
  val currentOnTapFloodFill by rememberUpdatedState(onTapFloodFill)
  val currentOnLongPressFloodFill by rememberUpdatedState(onLongPressFloodFill)
  val currentCustomBrushes by rememberUpdatedState(customBrushes)
  val currentOnNudgeDrag by rememberUpdatedState(onNudgeDrag)
  val currentOnNudgeEnd by rememberUpdatedState(onNudgeEnd)

  // Ink strokes are immutable. Reuse geometry across pan, zoom and append-only edits.
  val tiles = remember { if (android.os.Build.VERSION.SDK_INT >= 29) InkTiles() else null }
  var settled by remember { mutableStateOf(camera) }
  androidx.compose.runtime.LaunchedEffect(camera) {
    if (settled != camera) {
      kotlinx.coroutines.delay(100)
      settled = camera
    }
  }
  val customPaths = remember { java.util.WeakHashMap<Stroke, android.graphics.Path>() }
  val inkBounds = remember { java.util.WeakHashMap<Stroke, android.graphics.RectF>() }
  val highlighterFamily by remember { lazy(LazyThreadSafetyMode.NONE) { StockBrushes.highlighter() } }
  val customStrokePaint = remember {
    android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
      style = android.graphics.Paint.Style.STROKE
      strokeCap = android.graphics.Paint.Cap.ROUND
      strokeJoin = android.graphics.Paint.Join.ROUND
    }
  }

  val placement = remember { arrayOfNulls<androidx.compose.ui.layout.LayoutCoordinates>(1) }
  Box(modifier = modifier.fillMaxSize().onGloballyPositioned { placement[0] = it }) {
    val selfConsumedDownHolder = remember {
      object {
        var pointerId: PointerId? = null
      }
    }
    // Layer 1: Dry ink across all visible layers (bottom-to-top) + Stylus Hover Cursor
    Canvas(modifier = Modifier.fillMaxSize()) {
      val nativeCanvas = drawContext.canvas.nativeCanvas
      val tilePass = if (android.os.Build.VERSION.SDK_INT >= 29 && nativeCanvas.isHardwareAccelerated &&
        settled == camera && inkReplayCutoffMs == null && audioSyncCutoffMs == null && !hideAllAnnotations) tiles else null
      if (android.os.Build.VERSION.SDK_INT >= 29 && tiles != null) {
        WritingLoad.generation // request a draw when Android signals memory pressure
        tiles.begin(size.width.toInt(), size.height.toInt(), WritingLoad.budget())
      }
      val bounds = drawContext.size.toRect()
      var replayTipWorld: Offset? = null
      var replayTipMatrix: android.graphics.Matrix? = null

      fun drawCustomStyledStroke(
        timed: TimedStroke,
        strokeMatrix: android.graphics.Matrix,
      ): Boolean {
        val customProf = timed.customBrushId?.let { cid -> currentCustomBrushes.firstOrNull { it.id == cid } }
        if (customProf != null) {
          val pts = ShapeRecognizer.extractPoints(timed.stroke)
          if (pts.size < 2) return false
          val baseColorInt = timed.stroke.brush.colorLong.toInt()
          val r = android.graphics.Color.red(baseColorInt)
          val g = android.graphics.Color.green(baseColorInt)
          val b = android.graphics.Color.blue(baseColorInt)
          nativeCanvas.withSave {
            concat(strokeMatrix)
            customStrokePaint.style = android.graphics.Paint.Style.FILL
            customStrokePaint.pathEffect = null
            customStrokePaint.maskFilter = null
            pts.forEachIndexed { idx, pt ->
              val pFrac = kotlin.math.sin((idx.toFloat() / pts.lastIndex.coerceAtLeast(1)) * Math.PI).toFloat().coerceIn(0.2f, 1f)
              val dab = com.mynote.app.data.CustomBrushEngine.computeDabStyle(
                profile = customProf,
                pressure01 = pFrac,
                tiltRad = 0.25f,
                speedDpPerSec = 500f,
                pointIndex = idx,
              )
              val grainFactor = when (customProf.textureKind) {
                com.mynote.app.data.BrushTextureKind.DOT_SCREEN -> if (idx % 2 == 0) 1f else 0.35f
                com.mynote.app.data.BrushTextureKind.CHARCOAL_GRAIN -> 0.72f
                else -> 1f
              }
              customStrokePaint.color = android.graphics.Color.argb((dab.alpha * grainFactor * 255f).toInt().coerceIn(12, 255), r, g, b)
              val cx = pt.x + dab.offsetX
              val cy = pt.y + dab.offsetY
              when (customProf.stampShape) {
                com.mynote.app.data.BrushStampShape.SQUARE -> drawRect(cx - dab.radiusDp, cy - dab.radiusDp, cx + dab.radiusDp, cy + dab.radiusDp, customStrokePaint)
                com.mynote.app.data.BrushStampShape.ELLIPSE -> drawOval(cx - dab.radiusDp * 1.3f, cy - dab.radiusDp * 0.7f, cx + dab.radiusDp * 1.3f, cy + dab.radiusDp * 0.7f, customStrokePaint)
                else -> drawCircle(cx, cy, dab.radiusDp, customStrokePaint)
              }
            }
            customStrokePaint.style = android.graphics.Paint.Style.STROKE
          }
          return true
        }
        val tool = timed.effectiveToolType
        if (!tool.usesCustomRenderPass) return false
        val path = customPaths[timed.stroke] ?: run {
          val pts = ShapeRecognizer.extractPoints(timed.stroke)
          if (pts.size < 2) return false
          android.graphics.Path().apply {
            moveTo(pts[0].x, pts[0].y)
            for (i in 1 until pts.size) lineTo(pts[i].x, pts[i].y)
            if (pts.size <= 512 && customPaths.size < 384) customPaths[timed.stroke] = this
          }
        }
        val baseColorInt = timed.stroke.brush.colorLong.toInt()
        val rawSize = timed.stroke.brush.size.coerceAtLeast(0.1f)
        nativeCanvas.withSave {
          concat(strokeMatrix)
          customStrokePaint.pathEffect = null
          customStrokePaint.maskFilter = null
          customStrokePaint.clearShadowLayer()
          customStrokePaint.strokeCap = android.graphics.Paint.Cap.ROUND
          when (tool) {
            PenToolType.DOTTED_PEN -> {
              customStrokePaint.color = baseColorInt
              customStrokePaint.strokeWidth = rawSize
              customStrokePaint.pathEffect = android.graphics.DashPathEffect(floatArrayOf(0.5f, (rawSize * 2.4f).coerceAtLeast(2.5f)), 0f)
              drawPath(path, customStrokePaint)
            }
            PenToolType.PENCIL_FINE -> {
              val a = ((android.graphics.Color.alpha(baseColorInt)) * 0.72f).toInt().coerceIn(30, 230)
              customStrokePaint.color = android.graphics.Color.argb(
                a,
                android.graphics.Color.red(baseColorInt),
                android.graphics.Color.green(baseColorInt),
                android.graphics.Color.blue(baseColorInt),
              )
              customStrokePaint.strokeWidth = rawSize.coerceAtLeast(0.1f)
              drawPath(path, customStrokePaint)
            }
            PenToolType.WATERCOLOR -> {
              val r = android.graphics.Color.red(baseColorInt)
              val g = android.graphics.Color.green(baseColorInt)
              val b = android.graphics.Color.blue(baseColorInt)
              customStrokePaint.color = android.graphics.Color.argb(68, r, g, b)
              customStrokePaint.strokeWidth = rawSize * 1.35f
              customStrokePaint.maskFilter = android.graphics.BlurMaskFilter((rawSize * 0.35f).coerceAtLeast(1f), android.graphics.BlurMaskFilter.Blur.NORMAL)
              drawPath(path, customStrokePaint)
              customStrokePaint.maskFilter = null
              customStrokePaint.color = android.graphics.Color.argb(115, r, g, b)
              customStrokePaint.strokeWidth = rawSize * 0.85f
              drawPath(path, customStrokePaint)
            }
            PenToolType.AIRBRUSH -> {
              val a = ((android.graphics.Color.alpha(baseColorInt)) * 0.55f).toInt().coerceIn(40, 180)
              customStrokePaint.color = android.graphics.Color.argb(
                a,
                android.graphics.Color.red(baseColorInt),
                android.graphics.Color.green(baseColorInt),
                android.graphics.Color.blue(baseColorInt),
              )
              customStrokePaint.strokeWidth = rawSize * 1.6f
              customStrokePaint.maskFilter = android.graphics.BlurMaskFilter((rawSize * 0.85f).coerceAtLeast(2f), android.graphics.BlurMaskFilter.Blur.NORMAL)
              drawPath(path, customStrokePaint)
            }
            PenToolType.CHISEL -> {
              customStrokePaint.color = baseColorInt
              customStrokePaint.strokeCap = android.graphics.Paint.Cap.SQUARE
              customStrokePaint.strokeWidth = rawSize * 1.15f
              drawPath(path, customStrokePaint)
            }
            PenToolType.OUTLINE_GEL -> {
              customStrokePaint.color = baseColorInt
              customStrokePaint.strokeWidth = rawSize * 1.45f
              drawPath(path, customStrokePaint)
              customStrokePaint.color = android.graphics.Color.WHITE
              customStrokePaint.strokeWidth = (rawSize * 0.62f).coerceAtLeast(0.8f)
              drawPath(path, customStrokePaint)
            }
            PenToolType.SHADOW_GEL -> {
              val shOffset = (rawSize * 0.45f).coerceAtLeast(1.4f)
              customStrokePaint.color = android.graphics.Color.argb(90, 15, 23, 42)
              customStrokePaint.strokeWidth = rawSize
              withSave {
                translate(shOffset, shOffset)
                drawPath(path, customStrokePaint)
              }
              customStrokePaint.color = baseColorInt
              drawPath(path, customStrokePaint)
            }
            PenToolType.WIRE_PEN -> {
              customStrokePaint.color = baseColorInt
              customStrokePaint.strokeWidth = (rawSize / currentCamera.zoom.coerceAtLeast(CanvasCamera.MIN_ZOOM)).coerceIn(0.4f, 8f)
              drawPath(path, customStrokePaint)
            }
            else -> Unit
          }
          customStrokePaint.pathEffect = null
          customStrokePaint.maskFilter = null
        }
        return true
      }

      fun drawSingleStroke(
        timed: TimedStroke,
        strokeMatrix: android.graphics.Matrix,
      ) {
        if (inkReplayCutoffMs != null && timed.timestampMs > inkReplayCutoffMs) {
          return
        }
        if (inkReplayCutoffMs != null) {
          ShapeRecognizer.extractPoints(timed.stroke).lastOrNull()?.let { lastPt ->
            replayTipWorld = lastPt
            replayTipMatrix = strokeMatrix
          }
        }
        val stroke = timed.stroke
        val isFutureDuringSync = audioSyncClipRange != null &&
          audioSyncCutoffMs != null &&
          timed.timestampMs in audioSyncClipRange &&
          timed.timestampMs > audioSyncCutoffMs
        val needsMultiply = !isFutureDuringSync &&
          (stroke.brush.family == highlighterFamily || timed.effectiveToolType == PenToolType.WATERCOLOR) &&
          !smartInversion

        if (isFutureDuringSync || needsMultiply) {
          val specialPaint = if (isFutureDuringSync) dimmedPaint else multiplyPaint
          drawContext.canvas.withSaveLayer(bounds, specialPaint) {
            if (!drawCustomStyledStroke(timed, strokeMatrix)) {
              nativeCanvas.withSave {
                concat(strokeMatrix)
                canvasStrokeRenderer?.draw(
                  canvas = this,
                  stroke = stroke,
                  strokeToScreenTransform = strokeMatrix,
                )
              }
            }
          }
        } else if (!drawCustomStyledStroke(timed, strokeMatrix)) {
          nativeCanvas.withSave {
            concat(strokeMatrix)
            canvasStrokeRenderer?.draw(
              canvas = this,
              stroke = stroke,
              strokeToScreenTransform = strokeMatrix,
            )
          }
        }
      }

      fun drawLayerStrokes(
        combined: List<TimedStroke>,
        strokeMatrix: android.graphics.Matrix,
      ) {
        // Reject off-screen ink before allocating paths or blending layers.
        val viewport = android.graphics.RectF(0f, 0f, size.width, size.height)
        val inverse = android.graphics.Matrix()
        val canCull = strokeMatrix.invert(inverse) && inverse.mapRect(viewport) && inkReplayCutoffMs == null
        if (combined is InkChunks && canCull) {
          // Keep the two blend passes in the original order, including across chunk boundaries.
          for (block in combined.blocks) {
            val index = block.index()
            if (index.markerCount == 0 || !android.graphics.RectF.intersects(index.bounds, viewport)) continue
            for (n in 0 until index.markerCount) {
              val i = index.markers[n]
              if (index.visible(i, viewport)) drawSingleStroke(block.items[i], strokeMatrix)
            }
          }
          for (block in combined.blocks) {
            val index = block.index()
            if (index.normalCount == 0 || !android.graphics.RectF.intersects(index.bounds, viewport)) continue
            // Keep the growing tail live. The next full block is recorded exactly once.
            if (android.os.Build.VERSION.SDK_INT >= 29 && tilePass != null && canvasStrokeRenderer != null &&
              (block.items.size == InkChunks.BLOCK || block !== combined.blocks.last()) &&
              tilePass.draw(nativeCanvas, canvasStrokeRenderer, block, strokeMatrix)) continue
            for (n in 0 until index.normalCount) {
              val i = index.normal[n]
              if (index.visible(i, viewport)) drawSingleStroke(block.items[i], strokeMatrix)
            }
          }
          return
        }
        fun drawVisible(item: TimedStroke) {
          if (canCull && combined.size >= 80 && item.customBrushId == null) {
            val box = inkBounds[item.stroke] ?: item.stroke.shape.computeBoundingBox()?.let { b ->
              val m = item.stroke.brush.size * 4f + 8f
              android.graphics.RectF(b.xMin - m, b.yMin - m, b.xMax + m, b.yMax + m).also {
                if (inkBounds.size < 8192) inkBounds[item.stroke] = it
              }
            }
            if (box != null && !android.graphics.RectF.intersects(box, viewport)) return
          }
          drawSingleStroke(item, strokeMatrix)
        }
        // Under-ink highlighter pass (G-08): draw highlighters first with Multiply before regular ink
        combined.fastForEach { timed ->
          if (timed.stroke.brush.family == highlighterFamily) {
            drawVisible(timed)
          }
        }
        combined.fastForEach { timed ->
          if (timed.stroke.brush.family != highlighterFamily) {
            drawVisible(timed)
          }
        }
      }

      if (!hideAllAnnotations && stripPages.isNotEmpty()) {
        stripPages.fastForEach { pageEntry ->
          val pageMatrix = VerticalStripLayout.pageCameraFor(camera, pageEntry.topYDp, density, pageEntry.leftXDp)
            .worldToScreenAndroidMatrix(density)
          pageEntry.layers.fastForEach { layer ->
            if (!layer.isVisible || layer.strokes.isEmpty()) return@fastForEach
            val clampedOpacity = layer.opacity.coerceIn(0f, 1f)
            if (clampedOpacity < 0.999f) {
              layerPaint.alpha = clampedOpacity
              drawContext.canvas.withSaveLayer(bounds, layerPaint) {
                drawLayerStrokes(layer.strokes, pageMatrix)
              }
            } else {
              drawLayerStrokes(layer.strokes, pageMatrix)
            }
          }
        }
        if (pendingStrokes.isNotEmpty() && lastSeenGeneration == strokeRenderGeneration) {
          drawLayerStrokes(pendingStrokes.map { TimedStroke(it) }, worldToScreenAndroidMatrix)
        }
      } else if (!hideAllAnnotations) {
        layers.fastForEach { layer ->
          if (!layer.isVisible) return@fastForEach
          val baseList = layer.strokes
          val combined: List<TimedStroke> = if (layer.id == activeLayerId && pendingStrokes.isNotEmpty() && lastSeenGeneration == strokeRenderGeneration) {
            InkChunks.append(baseList, pendingStrokes
              .filter { pending -> baseList.none { it.stroke === pending } }
              .map { TimedStroke(it) })
          } else {
            baseList
          }
          if (combined.isEmpty()) return@fastForEach

          val clampedOpacity = layer.opacity.coerceIn(0f, 1f)
          if (clampedOpacity < 0.999f) {
            layerPaint.alpha = clampedOpacity
            drawContext.canvas.withSaveLayer(bounds, layerPaint) {
              drawLayerStrokes(combined, worldToScreenAndroidMatrix)
            }
          } else {
            drawLayerStrokes(combined, worldToScreenAndroidMatrix)
          }
        }
      }

      if (android.os.Build.VERSION.SDK_INT >= 29) tiles?.end()

      // G-28: Audio Ink Replay active nib tip
      val rTip = replayTipWorld
      val rMat = replayTipMatrix
      if (inkReplayCutoffMs != null && rTip != null && rMat != null) {
        val ptArr = floatArrayOf(rTip.x, rTip.y)
        rMat.mapPoints(ptArr)
        drawCircle(Color(0xFF06B6D4).copy(alpha = 0.25f), radius = 14f * density, center = Offset(ptArr[0], ptArr[1]))
        drawCircle(Color(0xFF0284C7), radius = 5f * density, center = Offset(ptArr[0], ptArr[1]))
      }

      // G-17: 5 Precision Drafting Shape Guides overlay
      activeShapeGuide?.let { guide ->
        val cx = size.width * 0.5f
        val cy = size.height * 0.5f
        val guideColor = Color(0xFF0284C7).copy(alpha = 0.55f)
        val strokeSt = ComposeStroke(width = 2f * density)
        when (guide) {
          ShapeGuideMode.LINE -> {
            drawLine(guideColor, Offset(cx - 220f * density, cy), Offset(cx + 220f * density, cy), strokeWidth = 2.4f * density)
          }
          ShapeGuideMode.CIRCLE_ARC -> {
            val r = 130f * density
            drawArc(guideColor, startAngle = 180f, sweepAngle = 210f, useCenter = false, topLeft = Offset(cx - r, cy - r), size = androidx.compose.ui.geometry.Size(r * 2f, r * 2f), style = strokeSt)
            drawCircle(guideColor, radius = 4f * density, center = Offset(cx, cy))
          }
          ShapeGuideMode.ANGLE -> {
            val r = 145f * density
            drawArc(guideColor, startAngle = 180f, sweepAngle = 180f, useCenter = true, topLeft = Offset(cx - r, cy - r), size = androidx.compose.ui.geometry.Size(r * 2f, r * 2f), style = strokeSt)
            for (deg in listOf(30, 45, 60, 90, 120, 135, 150)) {
              val rad = Math.toRadians((-deg).toDouble())
              drawLine(guideColor.copy(alpha = 0.4f), Offset(cx, cy), Offset(cx + (r * kotlin.math.cos(rad)).toFloat(), cy + (r * kotlin.math.sin(rad)).toFloat()), strokeWidth = 1.2f * density)
            }
          }
          ShapeGuideMode.ELLIPSE -> {
            val rx = 165f * density; val ry = 100f * density
            drawOval(guideColor, topLeft = Offset(cx - rx, cy - ry), size = androidx.compose.ui.geometry.Size(rx * 2f, ry * 2f), style = strokeSt)
          }
          ShapeGuideMode.RECTANGLE -> {
            val hw = 165f * density; val hh = 110f * density
            drawRect(guideColor, topLeft = Offset(cx - hw, cy - hh), size = androidx.compose.ui.geometry.Size(hw * 2f, hh * 2f), style = strokeSt)
          }
        }
      }

      // G-17: Magnetic Snap Point reticle
      magneticSnapTarget?.let { snap ->
        val sp = currentCamera.worldToScreenPoint(snap.point, density)
        drawCircle(Color(0xFFF59E0B), radius = 7f * density, center = sp, style = ComposeStroke(width = 2.2f * density))
        drawCircle(Color(0xFFFEF08A), radius = 2.5f * density, center = sp)
      }

    }

    // Layer 2a: Active tool input surface (Sibling 1)
    when (activeTool) {
      EditorTool.PAN -> {
        Box(
          modifier = Modifier
            .fillMaxSize()
            .pointerInput(Unit) {
              detectDragGestures { change, dragAmount ->
                if (!currentCanvasLocked) {
                  currentOnCameraTransform(change.position, dragAmount, 1f)
                }
                change.consume()
              }
            },
        )
      }

      EditorTool.ERASER -> if (!activeLayerLocked) {
        Box(
          modifier = Modifier.fillMaxSize().eraserGestures(
            stylusOnly = stylusOnlyDrawing,
            start = { currentOnEraseStart() },
            sample = { pos, pressure -> eraseSample(pos, pressure) },
            finish = {
              eraserCursor = null
              currentOnEraseEnd()
            },
          ),
        )
      }

      EditorTool.LASSO -> if (!activeLayerLocked) {
        Box(
          modifier = Modifier
            .fillMaxSize()
            .pointerInput(Unit) {
              detectDragGestures(
                onDragStart = { start ->
                  currentOnLassoStart(currentCamera.screenToWorldPoint(start, density))
                },
                onDragEnd = { currentOnLassoEnd() },
                onDragCancel = { currentOnLassoEnd() },
                onDrag = { change, _ ->
                  currentOnLassoDrag(currentCamera.screenToWorldPoint(change.position, density))
                  change.consume()
                },
              )
            },
        )
      }

      EditorTool.SHAPE -> if (!activeLayerLocked) {
        Box(
          modifier = Modifier
            .fillMaxSize()
            .pointerInput(Unit) {
              detectDragGestures(
                onDragStart = { start ->
                  currentOnShapeStart(currentCamera.screenToWorldPoint(start, density))
                },
                onDragEnd = { currentOnShapeEnd() },
                onDragCancel = { currentOnShapeEnd() },
                onDrag = { change, _ ->
                  currentOnShapeDrag(currentCamera.screenToWorldPoint(change.position, density))
                  change.consume()
                },
              )
            },
        )
      }

      EditorTool.TAPE -> {
        Box(
          modifier = Modifier
            .fillMaxSize()
            .pointerInput(Unit) {
              detectDragGestures(
                onDragStart = { start ->
                  currentOnTapeStart(currentCamera.screenToWorldPoint(start, density))
                },
                onDragEnd = { currentOnTapeEnd() },
                onDragCancel = { currentOnTapeEnd() },
                onDrag = { change, _ ->
                  currentOnTapeDrag(currentCamera.screenToWorldPoint(change.position, density))
                  change.consume()
                },
              )
            },
        )
      }

      EditorTool.VERTICAL_SPACE -> if (!activeLayerLocked) {
        Box(
          modifier = Modifier
            .fillMaxSize()
            .pointerInput(Unit) {
              detectDragGestures(
                onDragStart = { start ->
                  val world = currentCamera.screenToWorldPoint(start, density)
                  currentOnVerticalSpaceStart(world)
                },
                onDragEnd = { currentOnVerticalSpaceEnd() },
                onDragCancel = { currentOnVerticalSpaceEnd() },
                onDrag = { change, dragAmount ->
                  val scale = currentCamera.zoom * density
                  currentOnVerticalSpaceDrag(dragAmount.y / scale)
                  change.consume()
                },
              )
            },
        )
      }

      EditorTool.LASER -> {
        Box(
          modifier = Modifier
            .fillMaxSize()
            .pointerInput(Unit) {
              detectDragGestures(
                onDragStart = { start ->
                  currentOnLaserPoint(currentCamera.screenToWorldPoint(start, density))
                },
                onDrag = { change, _ ->
                  currentOnLaserPoint(currentCamera.screenToWorldPoint(change.position, density))
                  change.consume()
                },
              )
            },
        )
      }

      EditorTool.PDF_TEXT_EDIT -> {
        Box(
          modifier = Modifier
            .fillMaxSize()
            .pointerInput(Unit) {
              detectTapGestures { offset ->
                currentOnPdfTextTap(currentCamera.screenToWorldPoint(offset, density))
              }
            },
        )
      }

      EditorTool.FILL_REGION -> if (!activeLayerLocked) {
        Box(
          modifier = Modifier
            .fillMaxSize()
            .pointerInput(Unit) {
              detectTapGestures(
                onTap = { offset ->
                  currentOnTapFloodFill?.invoke(currentCamera.screenToWorldPoint(offset, density))
                },
                onLongPress = { offset ->
                  currentOnLongPressFloodFill?.invoke(currentCamera.screenToWorldPoint(offset, density))
                },
              )
            },
        )
      }

      EditorTool.NUDGE -> if (!activeLayerLocked) {
        Box(
          modifier = Modifier
            .fillMaxSize()
            .pointerInput(Unit) {
              detectDragGestures(
                onDrag = { change, drag ->
                  change.consume()
                  val wPos = currentCamera.screenToWorldPoint(change.position, density)
                  val s = (currentCamera.zoom * density).coerceAtLeast(0.02f)
                  currentOnNudgeDrag(wPos, Offset(drag.x / s, drag.y / s), nudgeRadiusDp)
                },
                onDragEnd = { currentOnNudgeEnd() },
                onDragCancel = { currentOnNudgeEnd() },
              )
            },
        )
      }

      EditorTool.PEN -> {
        val activeBrush = currentBrushState
        if (!activeLayerLocked && activeBrush != null) {
          GuardedInk(
            defaultBrush = activeBrush,
            nextBrush = { currentBrushState ?: activeBrush },
            pointerEventToWorldTransform = screenToWorldComposeMatrix,
            strokeToWorldTransform = identityComposeMatrix,
            onStrokesFinished = { newStrokes ->
              val allowFingerDrawing = !currentStylusOnly && currentFingerMode == FingerTouchMode.DRAW
              val accepted = if (allowFingerDrawing) {
                newStrokes
              } else {
                newStrokes.filter { it.inputs.getToolType() != InputToolType.TOUCH }
              }
              if (accepted.isNotEmpty()) {
                pendingStrokes = pendingStrokes + accepted
                currentOnStrokesFinished(accepted)
              }
            },
          )
        }
      }
    }

    // Layer 2b: Consolidated observer overlay (Sibling 2: hover + stylus buttons + multi-touch + finger pan)
    Box(
      modifier = Modifier
        .fillMaxSize()
        .pointerInputWithSiblingFallthrough(key1 = Unit) {
          var writingStarted = false
          try {
            awaitPointerEventScope {
            var pageDrag = Offset.Zero
            var gestureActive = false
            var maxTouchPointers = 0
            var hadNonTouchPointer = false
            var totalMovement = 0f
            var startTime = 0L
            var erasingWithStylus = false
            var lassoingWithStylus = false
            var lassoingWithFinger = false
            var firedStylusOneShot = false
            var firstTouchScreenPos: Offset? = null
            var lastStylusPos: Offset? = null
            var lastStylusTimeMs = 0L

            while (true) {
              val event = awaitPointerEvent(PointerEventPass.Initial)
              val pressedChanges = event.changes.filter { it.pressed }
              val pressedCount = pressedChanges.size
              if (pressedCount > 0 && currentActiveToolState == EditorTool.ERASER) WritingLoad.touch()

              if (pressedCount == 0) {
                if (writingStarted) {
                  writingStarted = false
                  WritingLoad.stop()
                  railProximity(null)
                }
                lastStylusPos = null
                if (gestureActive) {
                  if (erasingWithStylus) {
                    erasingWithStylus = false
                    eraserCursor = null
                    currentOnEraseEnd()
                  }
                  if (lassoingWithStylus) {
                    lassoingWithStylus = false
                    currentOnLassoEnd()
                  }
                  if (lassoingWithFinger) {
                    lassoingWithFinger = false
                    currentOnLassoEnd()
                  }
                  firedStylusOneShot = false
                  if (event.type == PointerEventType.Release && !currentCanvasLocked) {
                    val step = pageSwipeStep(pageDrag, currentDensity, maxTouchPointers, hadNonTouchPointer)
                    if (step != 0) currentSwipePage?.invoke(step)
                  }
                  val elapsed = System.currentTimeMillis() - startTime
                  if (!hadNonTouchPointer && elapsed < 380L && totalMovement < 28f) {
                    if (maxTouchPointers >= 4) currentOnFourFingerTap()
                    else if (maxTouchPointers == 3) currentOnThreeFingerTap()
                    else if (maxTouchPointers == 2) currentOnTwoFingerTap()
                    else if (currentTapSeekActive && maxTouchPointers == 1) {
                      val lastPos = firstTouchScreenPos ?: event.changes.firstOrNull()?.position
                      if (lastPos != null) {
                        findAudioSeekStrokeTimestamp(
                          screenPos = lastPos,
                          camera = currentCamera,
                          density = currentDensity,
                          stripPages = currentStripPages,
                          layers = currentLayers,
                        )?.let { currentOnTapSeek(it) }
                      }
                    }
                  }
                  gestureActive = false
                } else {
                  val hoverStylus = event.changes.firstOrNull { !it.pressed && it.type == PointerType.Stylus }
                  when (event.type) {
                    PointerEventType.Scroll -> {
                      val ch = event.changes.firstOrNull()
                      val deltaY = ch?.scrollDelta?.y ?: 0f
                      if (abs(deltaY) > 0.01f) {
                        val pos = ch?.position ?: Offset.Zero
                        if (event.keyboardModifiers.isCtrlPressed) {
                          currentOnMouseWheelZoom(deltaY, pos)
                        } else {
                          currentOnMouseWheelScroll(deltaY)
                        }
                      }
                    }
                    PointerEventType.Move, PointerEventType.Enter -> {
                      if (hoverStylus != null && (currentActiveToolState == EditorTool.PEN || currentActiveToolState == EditorTool.ERASER)) {
                        hoverScreenPos = hoverStylus.position
                      }
                    }
                    PointerEventType.Exit -> hoverScreenPos = null
                    else -> Unit
                  }
                }
                continue
              }

              if (!gestureActive) {
                gestureActive = true
                writingStarted = false
                pageDrag = Offset.Zero
                if (hoverScreenPos != null) hoverScreenPos = null
                maxTouchPointers = 0
                hadNonTouchPointer = false
                totalMovement = 0f
                startTime = System.currentTimeMillis()
                erasingWithStylus = false
                lassoingWithStylus = false
                lassoingWithFinger = false
                firedStylusOneShot = false
                firstTouchScreenPos = null
                selfConsumedDownHolder.pointerId = null
              }

              val touchChanges = pressedChanges.filter { it.type == PointerType.Touch }
              val stylusOrEraserActive = pressedChanges.any {
                it.type == PointerType.Stylus || it.type == PointerType.Eraser
              }
              if (pressedChanges.any { it.type != PointerType.Touch }) {
                hadNonTouchPointer = true
              }
              if (!stylusOrEraserActive && touchChanges.size > maxTouchPointers) {
                maxTouchPointers = touchChanges.size
              }
              if (firstTouchScreenPos == null && touchChanges.size == 1) {
                firstTouchScreenPos = touchChanges.first().position
              }

              if (!writingStarted && currentActiveToolState == EditorTool.PEN && !currentActiveLayerLocked &&
                !event.buttons.isSecondaryPressed && !event.buttons.isTertiaryPressed) {
                val stylus = pressedChanges.any { it.type == PointerType.Stylus }
                val fingerDraw = !hadNonTouchPointer && maxTouchPointers == 1 && !currentStylusOnly &&
                  currentFingerMode == FingerTouchMode.DRAW && touchChanges.size == 1 &&
                  (touchChanges.first().position - (firstTouchScreenPos ?: touchChanges.first().position)).getDistance() > 6f * currentDensity
                if (stylus || fingerDraw) {
                  writingStarted = true
                  WritingLoad.start()
                  currentOnWritingStart()
                }
              }

              if (writingStarted) {
                val pointer = pressedChanges.firstOrNull { it.type == PointerType.Stylus } ?: pressedChanges.first()
                railProximity(placement[0]?.takeIf { it.isAttached }?.localToRoot(pointer.position))
              }

              // 1. Generic Android Stylus tail eraser & barrel button actions (C-11)
              // Stylus events without pressed barrel buttons are NEVER consumed so InProgressStrokes receives them directly.
              val physicalEraser = pressedChanges.firstOrNull { it.type == PointerType.Eraser }
              val stylusPtr = pressedChanges.firstOrNull { it.type == PointerType.Stylus }
              val stylusBtnAct: StylusButtonAction? = when {
                physicalEraser != null -> StylusButtonAction.ERASER
                stylusPtr != null && event.buttons.isSecondaryPressed -> currentStylusSecondaryAct
                stylusPtr != null && event.buttons.isTertiaryPressed -> currentStylusPrimaryAct
                else -> null
              }
              val activeStylusChange = physicalEraser ?: stylusPtr
              if (stylusBtnAct != null && stylusBtnAct != StylusButtonAction.NONE && activeStylusChange != null && !activeStylusChange.isConsumed) {
                if (selfConsumedDownHolder.pointerId == null) {
                  selfConsumedDownHolder.pointerId = activeStylusChange.id
                }
                when (stylusBtnAct) {
                  StylusButtonAction.ERASER -> {
                    if (!erasingWithStylus) {
                      erasingWithStylus = true
                      currentOnEraseStart()
                    }
                    val pressure = activeStylusChange.pressure.takeIf { it > 0f } ?: 0.5f
                    eraseSample(activeStylusChange.position, pressure)
                    activeStylusChange.consume()
                  }
                  StylusButtonAction.LASSO -> {
                    val wp = currentCamera.screenToWorldPoint(activeStylusChange.position, currentDensity)
                    if (!lassoingWithStylus) {
                      lassoingWithStylus = true
                      currentOnLassoStart(wp)
                    } else {
                      currentOnLassoDrag(wp)
                    }
                    activeStylusChange.consume()
                  }
                  StylusButtonAction.PAN -> {
                    if (!currentCanvasLocked) {
                      val pan = activeStylusChange.position - activeStylusChange.previousPosition
                      if (pan != Offset.Zero) {
                        currentOnCameraTransform(activeStylusChange.position, pan, 1f)
                      }
                    }
                    activeStylusChange.consume()
                  }
                  StylusButtonAction.PREVIOUS_TOOL, StylusButtonAction.UNDO, StylusButtonAction.SWITCH_PEN -> {
                    if (!firedStylusOneShot) {
                      firedStylusOneShot = true
                      currentOnStylusButtonAct(stylusBtnAct)
                    }
                    activeStylusChange.consume()
                  }
                  StylusButtonAction.NONE -> Unit
                }
              } else if (stylusPtr != null && !stylusPtr.isConsumed) {
                if (selfConsumedDownHolder.pointerId == null) {
                  selfConsumedDownHolder.pointerId = stylusPtr.id
                }
                if (currentActiveToolState == EditorTool.PEN) {
                  // Passive sound/haptic feedback for stylus drawing — NEVER consumes stylus pointer!
                  val fm = currentFeedbackManager
                  if (fm != null && (currentPenSoundEnabled || currentPenHapticEnabled)) {
                    val nowMs = System.currentTimeMillis()
                    val prev = lastStylusPos
                    if (prev == null) {
                      fm.onStylusDown(hostView, currentPenSoundEnabled, currentPenHapticEnabled)
                    } else {
                      val dt = (nowMs - lastStylusTimeMs).coerceAtLeast(1L)
                      val dist = hypot(stylusPtr.position.x - prev.x, stylusPtr.position.y - prev.y)
                      val velocity = dist * 1000f / dt
                      fm.onStylusMove(hostView, velocity, currentPenSoundEnabled, currentPenHapticEnabled)
                    }
                    lastStylusPos = stylusPtr.position
                    lastStylusTimeMs = nowMs
                  }
                }
              }

              // Palm rejection while stylus or physical eraser is down (consumes touch only, never stylus)
              if (stylusOrEraserActive &&
                touchChanges.isNotEmpty() &&
                (currentStylusOnly || currentFingerMode != FingerTouchMode.DRAW)
              ) {
                touchChanges.forEach { it.consume() }
              }

              // 2. Unified 2+ finger zoom/pan/tap across ALL tools (R2-08, C-03, C-16)
              if (!stylusOrEraserActive && touchChanges.size >= 2) {
                val count = touchChanges.size.toFloat()
                var currSum = Offset.Zero
                var prevSum = Offset.Zero
                touchChanges.forEach { c ->
                  currSum += c.position
                  prevSum += c.previousPosition
                }
                val centroid = currSum / count
                val prevCentroid = prevSum / count
                val pan = centroid - prevCentroid
                val rawZoom = if (!currentZoomLocked && !currentCanvasLocked) {
                  var currDist = 0f
                  var prevDist = 0f
                  touchChanges.forEach { c ->
                    currDist += (c.position - centroid).getDistance()
                    prevDist += (c.previousPosition - prevCentroid).getDistance()
                  }
                  if (prevDist > 1f && currDist > 1f) currDist / prevDist else 1f
                } else {
                  1f
                }
                totalMovement += abs(pan.x) + abs(pan.y) + abs(1f - rawZoom) * 100f
                if (!currentCanvasLocked && (pan != Offset.Zero || rawZoom != 1f)) {
                  currentOnCameraTransform(centroid, pan, rawZoom)
                }
                touchChanges.forEach { it.consume() }
              } else if (!stylusOrEraserActive && touchChanges.size == 1) {
                val tc = touchChanges.first()
                if (!tc.isConsumed) {
                  val tool = currentActiveToolState
                  val effectiveFingerMode = when {
                    tool == EditorTool.PAN -> FingerTouchMode.PAN
                    tool == EditorTool.ERASER && currentStylusOnly -> FingerTouchMode.PAN
                    tool == EditorTool.PEN && currentStylusOnly && currentFingerMode == FingerTouchMode.DRAW -> FingerTouchMode.PAN
                    tool == EditorTool.PEN -> currentFingerMode
                    else -> FingerTouchMode.DRAW
                  }
                  when (effectiveFingerMode) {
                      FingerTouchMode.LASSO -> {
                        if (selfConsumedDownHolder.pointerId == null) {
                          selfConsumedDownHolder.pointerId = tc.id
                        }
                        if (!currentActiveLayerLocked) {
                          val wp = currentCamera.screenToWorldPoint(tc.position, currentDensity)
                          if (!lassoingWithFinger) {
                            lassoingWithFinger = true
                            currentOnLassoStart(wp)
                          } else {
                            currentOnLassoDrag(wp)
                          }
                        }
                        tc.consume()
                      }
                      FingerTouchMode.NONE -> {
                        if (selfConsumedDownHolder.pointerId == null) {
                          selfConsumedDownHolder.pointerId = tc.id
                        }
                        tc.consume()
                      }
                      FingerTouchMode.PAN -> {
                        if (selfConsumedDownHolder.pointerId == null) {
                          selfConsumedDownHolder.pointerId = tc.id
                        }
                        val pan = tc.position - tc.previousPosition
                        totalMovement += abs(pan.x) + abs(pan.y)
                        if (!currentCanvasLocked && pan != Offset.Zero) {
                          if (currentSwipePage != null && maxTouchPointers == 1 && !hadNonTouchPointer) {
                            pageDrag += pan
                          } else {
                            currentOnCameraTransform(tc.position, pan, 1f)
                          }
                        }
                        tc.consume()
                      }
                      FingerTouchMode.DRAW -> {
                        if (selfConsumedDownHolder.pointerId == null) {
                          selfConsumedDownHolder.pointerId = tc.id
                        }
                      }
                  }
                }
              }
            }
            }
          } finally {
            if (writingStarted) {
              WritingLoad.stop()
              railProximity(null)
            }
          }
        },
    )

    // Draw above the ink without making the cursor a pointer target.
    Canvas(Modifier.fillMaxSize().graphicsLayer()) {
      // Stylus hover cursor nib preview (Spec Item 23)
      hoverScreenPos?.takeIf { activeTool == EditorTool.PEN }?.let { hp ->
        val brushSize = currentBrushState?.size ?: 3f
        val radiusPx = ((brushSize * currentCamera.zoom * density) / 2f).coerceIn(3f, 36f)
        drawCircle(
          color = Color(0xFF0F766E).copy(alpha = 0.6f),
          radius = radiusPx,
          center = hp,
          style = ComposeStroke(width = 1.5f * density),
        )
      }
      val cursor = eraserCursor
      val center = cursor?.first ?: hoverScreenPos?.takeIf { activeTool == EditorTool.ERASER }
      if (center != null && !activeLayerLocked) {
        val radius = eraserSize.radiusPx(density, cursor?.second ?: 0.5f, pressureEraseEnabled, customEraserDiameter)
        drawCircle(Color.White, radius, center, style = ComposeStroke(width = 2f * density))
        drawCircle(Color(0xFF115E59), radius, center, style = ComposeStroke(width = density))
      }
    }

    // Layer 2c: Final-pass canvas pointer-down dismiss observer (sits on top of Layer 2b with sibling
    // fallthrough so Layer 2b, Layer 2a/InProgressStrokes, and Canvas all receive events untouched,
    // while still running on PointerEventPass.Final even when Layer 2a holds a non-fallthrough tool).
    Box(
      modifier = Modifier
        .fillMaxSize()
        .pointerInputWithSiblingFallthrough(key1 = "canvas_dismiss_final") {
          awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Final)
            val consumedBySelf = down.id == selfConsumedDownHolder.pointerId
            if ((!down.isConsumed || consumedBySelf) &&
              currentActiveToolState != EditorTool.SHAPE &&
              currentActiveToolState != EditorTool.TAPE
            ) {
              currentOnPointerDownOnCanvas()
            }
          }
        },
    )
  }
}

internal fun pageSwipeStep(drag: Offset, density: Float, fingers: Int, usedPen: Boolean): Int {
  if (usedPen || fingers != 1 || abs(drag.x) < 48f * density || abs(drag.x) <= abs(drag.y) * 1.5f) return 0
  return if (drag.x < 0f) 1 else -1
}

private fun findAudioSeekStrokeTimestamp(
  screenPos: Offset,
  camera: CanvasCamera,
  density: Float,
  stripPages: List<StripPageStrokeLayer>,
  layers: List<LayerRenderData>,
): Long? {
  val world = camera.screenToWorldPoint(screenPos, density)
  if (stripPages.isNotEmpty()) {
    val targetStrip = stripPages.firstOrNull {
      world.x in it.leftXDp..(it.leftXDp + it.pageWidthDp) && world.y in it.topYDp..(it.topYDp + it.pageHeightDp)
    }
    if (targetStrip != null) {
      val localPt = MutableVec(world.x - targetStrip.leftXDp, world.y - targetStrip.topYDp)
      return targetStrip.layers
        .asReversed()
        .filter { it.isVisible }
        .flatMap { it.strokes }
        .firstOrNull { timed -> timed.stroke.shape.intersects(localPt, androidx.ink.geometry.AffineTransform.IDENTITY) }
        ?.timestampMs
    }
  }
  val pt = MutableVec(world.x, world.y)
  return layers
    .asReversed()
    .filter { it.isVisible }
    .flatMap { it.strokes }
    .firstOrNull { timed -> timed.stroke.shape.intersects(pt, androidx.ink.geometry.AffineTransform.IDENTITY) }
    ?.timestampMs
}

internal fun Modifier.pointerInputWithSiblingFallthrough(
  key1: Any? = Unit,
  pointerInputEventHandler: PointerInputEventHandler,
): Modifier = this then PointerInputSiblingFallthroughElement(key1, pointerInputEventHandler)

private class PointerInputSiblingFallthroughModifierNode(
  private var lastKey: Any?,
  pointerInputEventHandler: PointerInputEventHandler,
) : PointerInputModifierNode, DelegatingNode() {

  val delegateNode = delegate(
    SuspendingPointerInputModifierNode(pointerInputEventHandler),
  )

  fun update(
    key1: Any?,
    pointerInputEventHandler: PointerInputEventHandler,
  ) {
    if (lastKey != key1) {
      lastKey = key1
      delegateNode.pointerInputEventHandler = pointerInputEventHandler
    }
  }

  override fun onPointerEvent(
    pointerEvent: PointerEvent,
    pass: PointerEventPass,
    bounds: IntSize,
  ) {
    delegateNode.onPointerEvent(pointerEvent, pass, bounds)
  }

  override fun onCancelPointerInput() {
    delegateNode.onCancelPointerInput()
  }

  override fun sharePointerInputWithSiblings(): Boolean = true
}

private class PointerInputSiblingFallthroughElement(
  val key1: Any?,
  val pointerInputEventHandler: PointerInputEventHandler,
) : ModifierNodeElement<PointerInputSiblingFallthroughModifierNode>() {

  override fun create(): PointerInputSiblingFallthroughModifierNode =
    PointerInputSiblingFallthroughModifierNode(key1, pointerInputEventHandler)

  override fun update(node: PointerInputSiblingFallthroughModifierNode) {
    node.update(key1, pointerInputEventHandler)
  }

  override fun equals(other: Any?): Boolean {
    if (this === other) return true
    if (other !is PointerInputSiblingFallthroughElement) return false
    return key1 == other.key1
  }

  override fun hashCode(): Int = key1?.hashCode() ?: 0

  override fun InspectorInfo.inspectableProperties() {
    name = "pointerInputWithSiblingFallthrough"
    properties["key1"] = key1
  }
}

// Delay touch until a tap or deliberate drag so the first finger of a pinch cannot erase.
internal fun Modifier.eraserGestures(
  stylusOnly: Boolean,
  start: () -> Unit,
  sample: (Offset, Float) -> Unit,
  finish: () -> Unit,
): Modifier = pointerInput(stylusOnly) {
  awaitEachGesture {
    val down = awaitFirstDown(requireUnconsumed = false)
    val touch = down.type == PointerType.Touch
    if (down.isConsumed || (touch && stylusOnly)) return@awaitEachGesture
    var started = false
    fun begin() {
      started = true
      start()
      sample(down.position, down.pressure.takeIf { it > 0f } ?: 0.5f)
    }
    try {
      if (!touch) begin()
      while (true) {
        val event = awaitPointerEvent()
        val change = event.changes.firstOrNull { it.id == down.id } ?: break
        if (change.isConsumed || (touch && event.changes.any { it.id != down.id && it.pressed })) break
        if (!change.pressed) {
          if (!started) begin()
          break
        }
        if (!started && (change.position - down.position).getDistance() < viewConfiguration.touchSlop) continue
        if (!started) begin()
        sample(change.position, change.pressure.takeIf { it > 0f } ?: 0.5f)
        change.consume()
      }
    } finally {
      if (started) finish()
    }
  }
}
