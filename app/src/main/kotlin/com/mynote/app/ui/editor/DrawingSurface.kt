package com.mynote.app.ui.editor

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.node.DelegatingNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.PointerInputModifierNode
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.util.fastForEach
import androidx.core.graphics.withSave
import androidx.ink.authoring.compose.InProgressStrokes
import androidx.ink.brush.Brush
import androidx.ink.brush.StockBrushes
import androidx.ink.geometry.Intersection.intersects
import androidx.ink.geometry.MutableVec
import androidx.ink.rendering.android.canvas.CanvasStrokeRenderer
import androidx.ink.strokes.Stroke
import com.mynote.app.data.FingerTouchMode
import com.mynote.app.data.TimedStroke
import kotlin.math.abs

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
  isAudioSyncTapSeekActive: Boolean = false,
  onTapStrokeForAudioSeek: (Long) -> Unit = {},
  stripPages: List<StripPageStrokeLayer> = emptyList(),
  strokeRenderGeneration: Long = 0L,
  onPdfTextTap: (worldPos: Offset) -> Unit = {},
  onPointerDownOnCanvas: () -> Unit = {},
) {
  val density = LocalDensity.current.density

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
  val currentTapSeekActive by rememberUpdatedState(isAudioSyncTapSeekActive)
  val currentLayers by rememberUpdatedState(layers)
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
  val currentOnPdfTextTap by rememberUpdatedState(onPdfTextTap)
  val currentOnPointerDownOnCanvas by rememberUpdatedState(onPointerDownOnCanvas)
  val currentActiveToolState by rememberUpdatedState(activeTool)

  Box(
    modifier = modifier
      .fillMaxSize()
      .pointerInputWithSiblingFallthrough {
        awaitEachGesture {
          val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Main)
          if (!down.isConsumed &&
            currentActiveToolState != EditorTool.SHAPE &&
            currentActiveToolState != EditorTool.TAPE
          ) {
            currentOnPointerDownOnCanvas()
          }
        }
      },
  ) {
    // Layer 1: Dry ink across all visible layers (bottom-to-top) + Stylus Hover Cursor
    Canvas(modifier = Modifier.fillMaxSize()) {
      val nativeCanvas = drawContext.canvas.nativeCanvas
      val bounds = drawContext.size.toRect()

      fun drawLayerStrokes(
        combined: List<TimedStroke>,
        strokeMatrix: android.graphics.Matrix,
      ) {
        combined.fastForEach { timed ->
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
      }

      if (stripPages.isNotEmpty()) {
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
      } else {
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

    // Layer 2: Active tool input surface
    when (activeTool) {
      EditorTool.PAN -> {
        Box(
          modifier = Modifier
            .fillMaxSize()
            .pointerInput(Unit) {
              detectTransformGestures { centroid, pan, zoom, _ ->
                val effZoom = if (currentZoomLocked) 1f else zoom
                currentOnCameraTransform(centroid, pan, effZoom)
              }
            }
            .pointerInput(isAudioSyncTapSeekActive) {
              if (isAudioSyncTapSeekActive) {
                awaitEachGesture {
                  var startPos = Offset.Zero
                  var startTime = 0L
                  var moved = 0f
                  while (true) {
                    val ev = awaitPointerEvent()
                    val down = ev.changes.firstOrNull { it.pressed }
                    if (down != null) {
                      if (startTime == 0L) {
                        startTime = System.currentTimeMillis()
                        startPos = down.position
                      }
                      moved += (down.position - down.previousPosition).getDistance()
                    }
                    if (ev.changes.none { it.pressed }) {
                      if (moved < 18f && System.currentTimeMillis() - startTime < 350L) {
                        val world = currentCamera.screenToWorldPoint(startPos, density)
                        val pt = MutableVec(world.x, world.y)
                        val hit = currentLayers
                          .asReversed()
                          .filter { it.isVisible }
                          .flatMap { it.strokes }
                          .firstOrNull { timed -> timed.stroke.shape.intersects(pt, androidx.ink.geometry.AffineTransform.IDENTITY) }
                        if (hit != null) {
                          currentOnTapSeek(hit.timestampMs)
                        }
                      }
                      break
                    }
                  }
                }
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
                  currentOnEraseDrag(change.position.x, change.position.y)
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
              detectTransformGestures { centroid, pan, zoom, _ ->
                val effZoom = if (currentZoomLocked) 1f else zoom
                currentOnCameraTransform(centroid, pan, effZoom)
              }
            }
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
            pendingStrokes = pendingStrokes + newStrokes
            onStrokesFinished(newStrokes)
          },
        )

        Box(
          modifier = Modifier
            .fillMaxSize()
            .pointerInput(Unit) {
              awaitPointerEventScope {
                while (true) {
                  val ev = awaitPointerEvent(PointerEventPass.Initial)
                  val hoverStylus = ev.changes.firstOrNull {
                    !it.pressed && it.type == PointerType.Stylus
                  }
                  when (ev.type) {
                    PointerEventType.Move, PointerEventType.Enter -> {
                      if (hoverStylus != null) hoverScreenPos = hoverStylus.position
                    }
                    PointerEventType.Exit -> hoverScreenPos = null
                    PointerEventType.Press -> hoverScreenPos = null
                    else -> Unit
                  }
                }
              }
            }
            .pointerInputWithSiblingFallthrough {
              awaitEachGesture {
                var maxTouchPointers = 0
                var hadNonTouchPointer = false
                var totalMovement = 0f
                val startTime = System.currentTimeMillis()
                var erasingWithStylus = false
                var lassoingWithFinger = false

                while (true) {
                  val event = awaitPointerEvent(PointerEventPass.Initial)
                  val pressedChanges = event.changes.filter { it.pressed }
                  val pressedCount = pressedChanges.size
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

                  val eraserTip = pressedChanges.firstOrNull {
                    it.type == PointerType.Eraser ||
                      (it.type == PointerType.Stylus && event.buttons.isSecondaryPressed)
                  }
                  if (eraserTip != null) {
                    if (!erasingWithStylus) {
                      erasingWithStylus = true
                      currentOnEraseStart()
                    }
                    currentOnEraseDrag(eraserTip.position.x, eraserTip.position.y)
                    eraserTip.consume()
                  } else if (erasingWithStylus && pressedCount == 0) {
                    erasingWithStylus = false
                    currentOnEraseEnd()
                  }

                  val effectiveFingerMode = if (currentStylusOnly && currentFingerMode == FingerTouchMode.DRAW) {
                    FingerTouchMode.PAN
                  } else {
                    currentFingerMode
                  }

                  if (!stylusOrEraserActive && touchChanges.size == 1 && effectiveFingerMode == FingerTouchMode.LASSO) {
                    val tc = touchChanges.first()
                    val wp = currentCamera.screenToWorldPoint(tc.position, density)
                    if (!lassoingWithFinger) {
                      lassoingWithFinger = true
                      currentOnLassoStart(wp)
                    } else {
                      currentOnLassoDrag(wp)
                    }
                    tc.consume()
                  } else if (lassoingWithFinger && pressedCount == 0) {
                    lassoingWithFinger = false
                    currentOnLassoEnd()
                  }

                  if (!stylusOrEraserActive && touchChanges.size == 1 && effectiveFingerMode == FingerTouchMode.NONE) {
                    touchChanges.forEach { it.consume() }
                  }

                  val shouldPanOrZoom = !stylusOrEraserActive && !lassoingWithFinger &&
                    (touchChanges.size >= 2 || (effectiveFingerMode == FingerTouchMode.PAN && touchChanges.size == 1))
                  if (shouldPanOrZoom) {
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
                    val rawZoom = if (touchChanges.size >= 2 && !currentZoomLocked) {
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
                    if (pan != Offset.Zero || rawZoom != 1f) {
                      currentOnCameraTransform(centroid, pan, rawZoom)
                    }
                    touchChanges.forEach { it.consume() }
                  }

                  if (event.changes.none { it.pressed }) {
                    if (erasingWithStylus) {
                      erasingWithStylus = false
                      currentOnEraseEnd()
                    }
                    if (lassoingWithFinger) {
                      lassoingWithFinger = false
                      currentOnLassoEnd()
                    }
                    val elapsed = System.currentTimeMillis() - startTime
                    if (!hadNonTouchPointer && elapsed < 350L && totalMovement < 25f) {
                      if (maxTouchPointers == 2) currentOnTwoFingerTap()
                      else if (maxTouchPointers >= 3) currentOnThreeFingerTap()
                    } else if (!hadNonTouchPointer && currentTapSeekActive && maxTouchPointers == 1 &&
                      elapsed < 320L && totalMovement < 18f
                    ) {
                      val lastPos = event.changes.firstOrNull()?.position
                      if (lastPos != null) {
                        val world = currentCamera.screenToWorldPoint(lastPos, density)
                        val pt = MutableVec(world.x, world.y)
                        val hit = currentLayers
                          .asReversed()
                          .filter { it.isVisible }
                          .flatMap { it.strokes }
                          .firstOrNull { timed ->
                            timed.stroke.shape.intersects(pt, androidx.ink.geometry.AffineTransform.IDENTITY)
                          }
                        if (hit != null) {
                          currentOnTapSeek(hit.timestampMs)
                        }
                      }
                    }
                    break
                  }
                }
              }
            },
        )
      }
    }
  }
}

internal fun Modifier.pointerInputWithSiblingFallthrough(
  pointerInputEventHandler: PointerInputEventHandler,
): Modifier = this then PointerInputSiblingFallthroughElement(pointerInputEventHandler)

private class PointerInputSiblingFallthroughModifierNode(
  pointerInputEventHandler: PointerInputEventHandler,
) : PointerInputModifierNode, DelegatingNode() {

  var pointerInputEventHandler: PointerInputEventHandler
    get() = delegateNode.pointerInputEventHandler
    set(value) {
      delegateNode.pointerInputEventHandler = value
    }

  val delegateNode = delegate(
    SuspendingPointerInputModifierNode(pointerInputEventHandler),
  )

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

private data class PointerInputSiblingFallthroughElement(
  val pointerInputEventHandler: PointerInputEventHandler,
) : ModifierNodeElement<PointerInputSiblingFallthroughModifierNode>() {

  override fun create(): PointerInputSiblingFallthroughModifierNode =
    PointerInputSiblingFallthroughModifierNode(pointerInputEventHandler)

  override fun update(node: PointerInputSiblingFallthroughModifierNode) {
    node.pointerInputEventHandler = pointerInputEventHandler
  }

  override fun InspectorInfo.inspectableProperties() {
    name = "pointerInputWithSiblingFallthrough"
    properties["pointerInputEventHandler"] = pointerInputEventHandler
  }
}
