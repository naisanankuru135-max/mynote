package com.mynote.app.ui.editor

import android.graphics.Matrix as AndroidMatrix
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Matrix as ComposeMatrix

/**
 * Camera state for panning and zooming a notebook page or infinite canvas.
 * World coordinates are expressed in density-independent pixels (1 world unit = 1 dp at 100% zoom).
 */
data class CanvasCamera(
  val zoom: Float = 1f,
  val panX: Float = 0f,
  val panY: Float = 0f,
) {
  /**
   * Returns an [AndroidMatrix] transforming world (dp) coordinates to screen (px) coordinates.
   */
  fun worldToScreenAndroidMatrix(density: Float): AndroidMatrix {
    val scale = zoom * density
    return AndroidMatrix().apply {
      setScale(scale, scale)
      postTranslate(panX, panY)
    }
  }

  /**
   * Returns a [ComposeMatrix] transforming world (dp) coordinates to screen (px) coordinates.
   */
  fun worldToScreenComposeMatrix(density: Float): ComposeMatrix {
    val scale = zoom * density
    return ComposeMatrix().apply {
      translate(panX, panY)
      scale(scale, scale, 1f)
    }
  }

  /**
   * Returns a [ComposeMatrix] transforming screen (px) pointer coordinates to world (dp) coordinates.
   */
  fun screenToWorldComposeMatrix(density: Float): ComposeMatrix {
    val invScale = 1f / (zoom * density).coerceAtLeast(1e-4f)
    return ComposeMatrix().apply {
      scale(invScale, invScale, 1f)
      translate(-panX, -panY)
    }
  }

  /**
   * Converts a screen-space pixel offset into a world-space (dp) offset.
   */
  fun screenToWorldPoint(screen: Offset, density: Float): Offset {
    val scale = (zoom * density).coerceAtLeast(1e-4f)
    return Offset(
      x = (screen.x - panX) / scale,
      y = (screen.y - panY) / scale,
    )
  }

  /**
   * Converts a world-space (dp) offset into a screen-space pixel offset.
   */
  fun worldToScreenPoint(world: Offset, density: Float): Offset {
    val scale = zoom * density
    return Offset(
      x = world.x * scale + panX,
      y = world.y * scale + panY,
    )
  }

  /**
   * Returns a camera with the same zoom centered on [world] inside the given viewport.
   */
  fun centerOnWorldPoint(
    world: Offset,
    viewportWidthPx: Float,
    viewportHeightPx: Float,
    density: Float,
  ): CanvasCamera {
    if (viewportWidthPx <= 0f || viewportHeightPx <= 0f || density <= 0f) return this
    val scale = zoom * density
    return copy(
      panX = viewportWidthPx / 2f - world.x * scale,
      panY = viewportHeightPx / 2f - world.y * scale,
    )
  }

  /**
   * Applies a focal-point zoom and pan delta while clamping zoom to [MIN_ZOOM]..[MAX_ZOOM].
   */
  fun transformBy(
    centroid: Offset,
    panDelta: Offset,
    zoomChange: Float,
    leftHandedMode: Boolean = false,
    viewportWidthPx: Float = 0f,
    pageWidthDp: Float = 0f,
    density: Float = 0f,
  ): CanvasCamera {
    if (!zoomChange.isFinite() || zoomChange <= 0f ||
      !centroid.x.isFinite() || !centroid.y.isFinite() ||
      !panDelta.x.isFinite() || !panDelta.y.isFinite()
    ) {
      return this
    }
    val nextZoom = (zoom * zoomChange).coerceIn(MIN_ZOOM, MAX_ZOOM)
    val effectiveRatio = nextZoom / zoom
    var nextPanX = centroid.x - (centroid.x - panX) * effectiveRatio + panDelta.x
    val nextPanY = centroid.y - (centroid.y - panY) * effectiveRatio + panDelta.y
    if (leftHandedMode && viewportWidthPx > 0f && pageWidthDp > 0f && density > 0f) {
      // Allow left-handed users zoomed in on the left margin to pan freely up to the center of the viewport
      // without snapping back rightwards.
      val maxLeftPan = viewportWidthPx * 0.75f
      val minRightPan = -(pageWidthDp * density * nextZoom) + viewportWidthPx * 0.25f
      nextPanX = nextPanX.coerceIn(minOf(minRightPan, maxLeftPan), maxLeftPan)
    }
    return CanvasCamera(
      zoom = nextZoom,
      panX = nextPanX,
      panY = nextPanY,
    )
  }

  companion object {
    const val MIN_ZOOM = 0.05f
    const val MAX_ZOOM = 8.0f

    fun fitPageToViewport(
      viewportWidthPx: Float,
      viewportHeightPx: Float,
      pageWidthDp: Float,
      pageHeightDp: Float,
      density: Float,
      paddingPx: Float = 32f,
    ): CanvasCamera {
      if (viewportWidthPx <= 0f || viewportHeightPx <= 0f || density <= 0f) return CanvasCamera()
      val availableW = (viewportWidthPx - paddingPx * 2f).coerceAtLeast(100f)
      val availableH = (viewportHeightPx - paddingPx * 2f).coerceAtLeast(100f)
      val scaleX = availableW / (pageWidthDp * density)
      val scaleY = availableH / (pageHeightDp * density)
      val fitZoom = minOf(scaleX, scaleY, 1.5f).coerceIn(MIN_ZOOM, MAX_ZOOM)
      val pagePixelW = pageWidthDp * density * fitZoom
      val pagePixelH = pageHeightDp * density * fitZoom
      val panX = (viewportWidthPx - pagePixelW) / 2f
      val panY = ((viewportHeightPx - pagePixelH) / 2f).coerceAtLeast(paddingPx)
      return CanvasCamera(zoom = fitZoom, panX = panX, panY = panY)
    }
  }
}
