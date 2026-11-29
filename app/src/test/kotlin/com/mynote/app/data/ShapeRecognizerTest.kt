package com.mynote.app.data

import androidx.compose.ui.geometry.Offset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.cos
import kotlin.math.sin

class ShapeRecognizerTest {

  @Test
  fun recognizePoints_detectsHorizontalLine() {
    val pts = (0..20).map { Offset(10f + it * 10f, 100f + (it % 2)) }
    val recognized = ShapeRecognizer.recognizePoints(pts, 0xFF000000L, 3f)
    assertNotNull(recognized)
    assertEquals(ShapeType.LINE, recognized!!.type)
  }

  @Test
  fun recognizePoints_detectsCircle() {
    val pts = (0..36).map { deg ->
      val rad = Math.toRadians(deg * 10.0)
      Offset((200.0 + 80.0 * cos(rad)).toFloat(), (200.0 + 80.0 * sin(rad)).toFloat())
    }
    val recognized = ShapeRecognizer.recognizePoints(pts, 0xFF1565C0L, 3f)
    assertNotNull(recognized)
    assertEquals(ShapeType.CIRCLE, recognized!!.type)
  }

  @Test
  fun isScratchOutPoints_detectsRapidBackAndForthZigZag() {
    val zigZag = listOf(
      Offset(0f, 0f),
      Offset(60f, 0f),
      Offset(5f, 10f),
      Offset(65f, 12f),
      Offset(5f, 22f),
      Offset(65f, 24f),
      Offset(5f, 34f),
      Offset(60f, 36f),
      Offset(5f, 44f),
      Offset(60f, 48f),
    )
    assertTrue(ShapeRecognizer.isScratchOutPoints(zigZag))

    val smoothLine = (0..12).map { Offset(it * 15f, 20f) }
    assertFalse(ShapeRecognizer.isScratchOutPoints(smoothLine))
  }

  @Test
  fun detectDwellHoldFromPoints_detectsStationaryTail() {
    val held = (0..10).mapIndexed { idx, x -> Offset(x * 12f, 50f) to (idx * 16L) } + listOf(
      Offset(121f, 51f) to 200L,
      Offset(121f, 51f) to 450L,
      Offset(120f, 50f) to 650L,
    )
    assertTrue(ShapeRecognizer.detectDwellHoldFromPoints(held, minHoldMs = 380L))

    val quick = (0..13).map { idx -> Offset(idx * 12f, 50f) to (idx * 16L) }
    assertFalse(ShapeRecognizer.detectDwellHoldFromPoints(quick, minHoldMs = 380L))
  }

  @Test
  fun findSurvivingIndexRuns_splitsPointsAroundErasedRadius() {
    val pts = (0..20).map { (it * 10f) to 50f }
    val runs = StrokeTransform.findSurvivingIndexRuns(pts, centerX = 100f, centerY = 50f, radiusDp = 25f)
    assertNotNull(runs)
    assertEquals(2, runs!!.size)
    assertTrue(pts[runs[0].last].first < 75f)
    assertTrue(pts[runs[1].first].first > 125f)

    val untouched = StrokeTransform.findSurvivingIndexRuns(pts, centerX = 500f, centerY = 500f, radiusDp = 25f)
    assertNull(untouched)
  }
}
