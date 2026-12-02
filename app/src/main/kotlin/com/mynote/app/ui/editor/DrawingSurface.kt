package com.mynote.app.ui.editor

import androidx.compose.foundation.Canvas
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
import androidx.compose.ui.input.pointer.PointerInputEventHandler
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.SuspendingPointerInputModifierNode
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.isTertiaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.node.DelegatingNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.PointerInputModifierNode
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.util.fastForEach
import androidx.core.graphics.withSave
import androidx.ink.authoring.compose.InProgressStrokes
import androidx.ink.brush.Brush
import androidx.ink.brush.InputToolType
import androidx.ink.brush.StockBrushes
import androidx.ink.geometry.Intersection.intersects
import androidx.ink.geometry.MutableVec
import androidx.ink.rendering.android.canvas.CanvasStrokeRenderer
import androidx.ink.strokes.Stroke
import com.mynote.app.data.FingerTouchMode
import com.mynote.app.data.PenFeedbackManager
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
  canvasStrokeRenderer: CanvasStrokeRenderer,
  currentBrush: Brush,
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
  onVerticalSpaceStart: (worldY: Float) -> Unit,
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
  onPointerDownOnCanvas: () -> Unit = {},
  hideAllAnnotations: Boolean = false,
  onEraseDragWithPressure: ((screenX: Float, screenY: Float, pressure: Float) -> Unit)? = null,
  onFourFingerTap: () -> Unit = {},
  penSoundEnabled: Boolean = false,
  penHapticEnabled: Boolean = false,
  penFeedbackManager: PenFeedbackManager? = null,
) {
  val density = LocalDensity.current.density
  val hostView = LocalView.current

  var pendingStrokes by remember(activeLayerId) { mutableStateOf<List<Stroke>>(emptyList()) }
  var hoverScreenPos by remember { mutableStateOf<Offset?>(null) }

  val activeLayerRawStrokes = remember(layers, activeLayerId) {
    layers.firstOrNull { it.id == activeLayerId }?.strokes?.map { it.stroke } ?: emptyList()
  }

  var lastSeenGeneration by remember(activeLayerId) { mutableLongStateOf(strokeRenderGeneration) }
  SideEffect {
    if (strokeRenderGeneration != lastSeenGeneration) {
      lastSeenGeneration = strokeRenderGeneration
      pendingStrokes = emptyList()
    } else if (pendingStrokes.isNotEmpty()) {
      pendingStrokes = if (activeLayerRawStrokes.isEmpty()) {
        pendingStrokes
      } else {
        pendingStrokes.filter { pending -> activeLayerRawStrokes.none { it === pending } }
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
  val currentOnPointerDownOnCanvas by rememberUpdatedState(onPointerDownOnCanvas)
  val currentActiveToolState by rememberUpdatedState(activeTool)
  val currentActiveLayerLocked by rememberUpdatedState(activeLayerLocked)
  val currentOnStrokesFinished by rememberUpdatedState(onStrokesFinished)
  val currentDensity by rememberUpdatedState(density)

  Box(modifier = modifier.fillMaxSize()) {
    // Layer 1: Dry ink across all visible layers (bottom-to-top) + Stylus Hover Cursor
    Canvas(modifier = Modifier.fillMaxSize()) {
      val nativeCanvas = drawContext.canvas.nativeCanvas
      val bounds = drawContext.size.toRect()

      fun drawSingleStroke(
        timed: TimedStroke,
        strokeMatrix: android.graphics.Matrix,
      ) {
        val stroke = timed.stroke
        val isFutureDuringSync = audioSyncClipRange != null &&
          audioSyncCutoffMs != null &&
          timed.timestampMs in audioSyncClipRange &&
          timed.timestampMs > audioSyncCutoffMs
        val needsMultiply = !isFutureDuringSync &&
          stroke.brush.family == StockBrushes.highlighter() &&
          !smartInversion

        if (isFutureDuringSync || needsMultiply) {
          val specialPaint = if (isFutureDuringSync) dimmedPaint else multiplyPaint
          drawContext.canvas.withSaveLayer(bounds, specialPaint) {
            nativeCanvas.withSave {
              concat(strokeMatrix)
              canvasStrokeRenderer.draw(
                canvas = this,
                stroke = stroke,
                strokeToScreenTransform = strokeMatrix,
              )
            }
          }
        } else {
          nativeCanvas.withSave {
            concat(strokeMatrix)
            canvasStrokeRenderer.draw(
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
        // Under-ink highlighter pass (G-08): draw highlighters first with Multiply before regular ink
        combined.fastForEach { timed ->
          if (timed.stroke.brush.family == StockBrushes.highlighter()) {
            drawSingleStroke(timed, strokeMatrix)
          }
        }
        combined.fastForEach { timed ->
          if (timed.stroke.brush.family != StockBrushes.highlighter()) {
            drawSingleStroke(timed, strokeMatrix)
          }
        }
      }

      if (!hideAllAnnotations && stripPages.isNotEmpty()) {
        stripPages.fastForEach { pageEntry ->
          val pageMatrix = VerticalStripLayout.pageCameraFor(camera, pageEntry.topYDp, density)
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
        if (pendingStrokes.isNotEmpty()) {
          drawLayerStrokes(pendingStrokes.map { TimedStroke(it) }, worldToScreenAndroidMatrix)
        }
      } else if (!hideAllAnnotations) {
        layers.fastForEach { layer ->
          if (!layer.isVisible) return@fastForEach
          val baseList = layer.strokes
          val combined: List<TimedStroke> = if (layer.id == activeLayerId && pendingStrokes.isNotEmpty()) {
            baseList + pendingStrokes
              .filter { pending -> baseList.none { it.stroke === pending } }
              .map { TimedStroke(it) }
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

      // Stylus hover cursor nib preview (Spec Item 23)
      hoverScreenPos?.let { hp ->
        val radiusPx = ((currentBrushState.size * currentCamera.zoom * density) / 2f).coerceIn(3f, 36f)
        drawCircle(
          color = Color(0xFF0F766E).copy(alpha = 0.6f),
          radius = radiusPx,
          center = hp,
          style = ComposeStroke(width = 1.5f * density),
        )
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
          modifier = Modifier
            .fillMaxSize()
            .pointerInput(Unit) {
              detectDragGestures(
                onDragStart = { currentOnEraseStart() },
                onDragEnd = { currentOnEraseEnd() },
                onDragCancel = { currentOnEraseEnd() },
                onDrag = { change, _ ->
                  val pressure = change.pressure.takeIf { it > 0f } ?: 0.5f
                  val pressureHandler = currentOnEraseDragWithPressure
                  if (pressureHandler != null) {
                    pressureHandler(change.position.x, change.position.y, pressure)
                  } else {
                    currentOnEraseDrag(change.position.x, change.position.y)
                  }
                  change.consume()
                },
              )
            },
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
                  currentOnVerticalSpaceStart(world.y)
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

      EditorTool.PEN -> if (!activeLayerLocked) {
        InProgressStrokes(
          defaultBrush = currentBrushState,
          nextBrush = { currentBrushState },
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

    // Layer 2b: Consolidated observer overlay (Sibling 2: hover + stylus buttons + multi-touch + finger pan)
    Box(
      modifier = Modifier
        .fillMaxSize()
        .pointerInputWithSiblingFallthrough(key1 = Unit) {
          awaitPointerEventScope {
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

              if (pressedCount == 0) {
                lastStylusPos = null
                if (gestureActive) {
                  if (erasingWithStylus) {
                    erasingWithStylus = false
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
                    PointerEventType.Move, PointerEventType.Enter -> {
                      if (hoverStylus != null && currentActiveToolState == EditorTool.PEN) {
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
                if (pressedChanges.none { it.isConsumed } &&
                  currentActiveToolState != EditorTool.SHAPE &&
                  currentActiveToolState != EditorTool.TAPE
                ) {
                  currentOnPointerDownOnCanvas()
                }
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
              if (stylusBtnAct != null && stylusBtnAct != StylusButtonAction.NONE && activeStylusChange != null) {
                when (stylusBtnAct) {
                  StylusButtonAction.ERASER -> {
                    if (!erasingWithStylus) {
                      erasingWithStylus = true
                      currentOnEraseStart()
                    }
                    val pressure = activeStylusChange.pressure.takeIf { it > 0f } ?: 0.5f
                    val pressureHandler = currentOnEraseDragWithPressure
                    if (pressureHandler != null) {
                      pressureHandler(activeStylusChange.position.x, activeStylusChange.position.y, pressure)
                    } else {
                      currentOnEraseDrag(activeStylusChange.position.x, activeStylusChange.position.y)
                    }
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
                  StylusButtonAction.UNDO, StylusButtonAction.SWITCH_PEN -> {
                    if (!firedStylusOneShot) {
                      firedStylusOneShot = true
                      currentOnStylusButtonAct(stylusBtnAct)
                    }
                    activeStylusChange.consume()
                  }
                  StylusButtonAction.NONE -> Unit
                }
              } else if (stylusPtr != null && currentActiveToolState == EditorTool.PEN) {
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
                      tc.consume()
                    }
                    FingerTouchMode.PAN -> {
                      val pan = tc.position - tc.previousPosition
                      totalMovement += abs(pan.x) + abs(pan.y)
                      if (!currentCanvasLocked && pan != Offset.Zero) {
                        currentOnCameraTransform(tc.position, pan, 1f)
                      }
                      tc.consume()
                    }
                    FingerTouchMode.DRAW -> Unit
                  }
                }
              }
            }
          }
        },
    )
  }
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
    val targetStrip = stripPages.firstOrNull { world.y >= it.topYDp && world.y <= it.topYDp + it.pageHeightDp }
    if (targetStrip != null) {
      val localPt = MutableVec(world.x, world.y - targetStrip.topYDp)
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
