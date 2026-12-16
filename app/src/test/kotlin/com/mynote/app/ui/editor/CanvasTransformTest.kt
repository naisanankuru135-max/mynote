package com.mynote.app.ui.editor

import androidx.compose.ui.geometry.Offset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CanvasTransformTest {
  @Test fun inkInputLandsWithinHalfAPixelOfThePointerAtScreenEdges() {
    for (density in listOf(1f, 1.5f, 2.625f, 3.5f)) {
      for (zoom in listOf(.05f, .33f, 1f, 2.75f, 8f)) {
        val camera = CanvasCamera(zoom, -16431.75f, 5026.25f)
        val matrix = camera.screenToWorldComposeMatrix(density)
        for (pos in listOf(Offset(.5f,.5f), Offset(512.25f,900.5f), Offset(1439.5f,2559.5f))) {
          val rendered = camera.worldToScreenPoint(matrix.map(pos), density)
          assertTrue((rendered - pos).getDistance() < .5f)
        }
      }
    }
  }


  @Test
  fun screenToWorldAndBack_isConsistentAcrossZoomAndPan() {
    val camera = CanvasCamera(zoom = 2.5f, panX = 120f, panY = -45f)
    val density = 3.0f
    val originalWorld = Offset(42.5f, 88.25f)

    val screen = camera.worldToScreenPoint(originalWorld, density)
    val roundTripped = camera.screenToWorldPoint(screen, density)

    assertEquals(originalWorld.x, roundTripped.x, 0.001f)
    assertEquals(originalWorld.y, roundTripped.y, 0.001f)
  }

  @Test
  fun screenToWorldComposeMatrix_invertsWorldToScreenComposeMatrix() {
    val camera = CanvasCamera(zoom = 1.75f, panX = 80f, panY = 140f)
    val density = 2.0f
    val world = Offset(100f, 250f)

    val worldToScreen = camera.worldToScreenComposeMatrix(density)
    val screenToWorld = camera.screenToWorldComposeMatrix(density)

    val screenPoint = worldToScreen.map(world)
    val expectedScreen = camera.worldToScreenPoint(world, density)
    assertEquals(expectedScreen.x, screenPoint.x, 0.01f)
    assertEquals(expectedScreen.y, screenPoint.y, 0.01f)

    val backToWorld = screenToWorld.map(screenPoint)
    assertEquals(world.x, backToWorld.x, 0.01f)
    assertEquals(world.y, backToWorld.y, 0.01f)
  }

  @Test
  fun transformBy_keepsFocalCentroidFixedDuringZoom() {
    val camera = CanvasCamera(zoom = 1.0f, panX = 50f, panY = 60f)
    val density = 2.0f
    val centroid = Offset(300f, 400f)

    val worldAtCentroidBefore = camera.screenToWorldPoint(centroid, density)
    val zoomedCamera = camera.transformBy(centroid = centroid, panDelta = Offset.Zero, zoomChange = 2.0f)
    val worldAtCentroidAfter = zoomedCamera.screenToWorldPoint(centroid, density)

    assertEquals(2.0f, zoomedCamera.zoom, 0.001f)
    assertEquals(worldAtCentroidBefore.x, worldAtCentroidAfter.x, 0.01f)
    assertEquals(worldAtCentroidBefore.y, worldAtCentroidAfter.y, 0.01f)
  }

  @Test
  fun fitPageToViewport_centersPageWithinBounds() {
    val camera = CanvasCamera.fitPageToViewport(
      viewportWidthPx = 1600f,
      viewportHeightPx = 1000f,
      pageWidthDp = 794f,
      pageHeightDp = 1123f,
      density = 2.0f,
      paddingPx = 40f,
    )

    assertTrue(camera.zoom in CanvasCamera.MIN_ZOOM..CanvasCamera.MAX_ZOOM)
    assertTrue(camera.panX > 0f)
    assertTrue(camera.panY >= 40f)
  }

  @Test
  fun centerOnWorldPoint_placesTargetAtViewportCenter() {
    val camera = CanvasCamera(zoom = 2.0f, panX = 0f, panY = 0f)
    val density = 2.0f
    val target = Offset(150f, 300f)

    val centered = camera.centerOnWorldPoint(
      world = target,
      viewportWidthPx = 1200f,
      viewportHeightPx = 800f,
      density = density,
    )
    val screen = centered.worldToScreenPoint(target, density)

    assertEquals(600f, screen.x, 0.01f)
    assertEquals(400f, screen.y, 0.01f)
    assertEquals(2.0f, centered.zoom, 0.001f)
  }

  @Test
  fun transformBy_ignoresNonFiniteOrNonPositiveInputs() {
    val initial = CanvasCamera(zoom = 1.5f, panX = 30f, panY = -20f)
    assertEquals(initial, initial.transformBy(Offset(100f, 100f), Offset(5f, 5f), Float.NaN))
    assertEquals(initial, initial.transformBy(Offset(100f, 100f), Offset(5f, 5f), Float.POSITIVE_INFINITY))
    assertEquals(initial, initial.transformBy(Offset(100f, 100f), Offset(5f, 5f), 0f))
    assertEquals(initial, initial.transformBy(Offset(100f, 100f), Offset(5f, 5f), -1f))
    assertEquals(initial, initial.transformBy(Offset(Float.NaN, 100f), Offset.Zero, 1.2f))
    assertEquals(initial, initial.transformBy(Offset(100f, 100f), Offset(Float.POSITIVE_INFINITY, 0f), 1.2f))
  }

  @Test
  fun transformBy_allowsZoomOutDownToFivePercent() {
    assertEquals(0.05f, CanvasCamera.MIN_ZOOM, 0.0001f)
    val cam = CanvasCamera(zoom = 0.25f)
    val zoomedOut = cam.transformBy(Offset(400f, 400f), Offset.Zero, zoomChange = 0.2f)
    assertEquals(0.05f, zoomedOut.zoom, 0.0001f)
    val clamped = zoomedOut.transformBy(Offset(400f, 400f), Offset.Zero, zoomChange = 0.1f)
    assertEquals(0.05f, clamped.zoom, 0.0001f)
  }
}
