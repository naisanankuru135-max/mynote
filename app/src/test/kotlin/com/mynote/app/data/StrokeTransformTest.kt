package com.mynote.app.data

import org.junit.Assert.assertEquals
import org.junit.Test

class StrokeTransformTest {

  @Test
  fun fastDiagonalEraseCutsOnlyTheSweptBand() {
    val line = listOf(0f to 50f, 100f to 50f)
    val result = StrokeTransform.splitBySweep(line, 0f, 0f, 100f, 100f, 2f)!!
    assertEquals(2, result.size)
    assertEquals(47.17157f, result[0].last().x, 0.0001f)
    assertEquals(52.82843f, result[1].first().x, 0.0001f)
    val reversed = StrokeTransform.splitBySweep(line, 100f, 100f, 0f, 0f, 2f)!!
    assertEquals(result[0].last().x, reversed[0].last().x, 0.0001f)
  }

  @Test
  fun erasingAlongLineKeepsParallelNeighborAndRoundEndCorners() {
    val line = listOf(0f to 0f, 30f to 0f, 90f to 0f)
    assertEquals(null, StrokeTransform.splitBySweep(line, 10f, 4f, 50f, 4f, 4f))
    assertEquals(null, StrokeTransform.splitBySweep(line, 93f, 3f, 120f, 3f, 4f))
    val parts = StrokeTransform.splitBySweep(line, 10f, 0f, 50f, 0f, 4f)!!
    assertEquals(6f, parts.first().last().x, 0.001f)
    assertEquals(54f, parts.last().first().x, 0.001f)
    assertEquals(1, parts.last().first().sourceIndex)
    assertEquals(true, StrokeTransform.splitBySweep(line, 0f, 0f, 90f, 0f, 2f)!!.isEmpty())
  }

  @Test
  fun selfCrossingLineKeepsInputOrderAfterMultipleCuts() {
    val path = listOf(0f to 0f, 20f to 20f, 0f to 20f, 20f to 0f)
    val parts = StrokeTransform.splitBySweep(path, 10f, 10f, 10f, 10f, 2f)!!
    assertEquals(3, parts.size)
    val times = parts.flatten().map { it.sourceIndex + it.fraction }
    assertEquals(times.sorted(), times)
  }

  @Test
  fun sweepAgreesWithDistanceForManyPointSamples() {
    val rng = kotlin.random.Random(51)
    repeat(120) {
      val sx = rng.nextFloat() * 100
      val sy = rng.nextFloat() * 80
      val ex = rng.nextFloat() * 100
      val ey = rng.nextFloat() * 80
      val y = rng.nextFloat() * 80
      val line = listOf(0f to y, 100f to y)
      val parts = StrokeTransform.splitBySweep(line, sx, sy, ex, ey, 4f)
      for (x in 1..99) {
        val hit = StrokeTransform.segmentIntersectsCircle(sx, sy, ex, ey, x.toFloat(), y, 4f)
        val kept = parts == null || parts.any { x.toFloat() in it.first().x..it.last().x }
        assertEquals(!hit, kept)
      }
    }
  }

  @Test
  fun smallEraserLeavesNearbyInkAndBothEndsIntact() {
    val settings = AppSettings()
    assertEquals(EraserMode.PARTIAL_SEGMENT, settings.eraserMode)
    assertEquals(EraserSize.SMALL, settings.eraserSize)
    val radius = settings.eraserSize.radiusPx(2f, 0.5f, true) / 2f
    val line = listOf(0f to 0f, 40f to 0f)
    val pieces = StrokeTransform.splitPolylineByCircle(line, 20f, 0f, radius)!!
    assertEquals(2, pieces.size)
    assertEquals(16f, pieces.first().last().first, 0.001f)
    assertEquals(24f, pieces.last().first().first, 0.001f)
    assertEquals(null, StrokeTransform.splitPolylineByCircle(line, 20f, 5f, radius))
  }

  @Test
  fun eraserPressureAndDensityAreBounded() {
    assertEquals(5f, EraserSize.SMALL.radiusPx(1f, 3f, true), 0f)
    assertEquals(6f, EraserSize.FINE.radiusPx(3f, 1f, false), 0f)
    assertEquals(8f, EraserSize.SMALL.radiusPx(2f, Float.NaN, true), 0f)
    assertEquals(4, EraserSize.entries.map { it.radiusDp }.distinct().size)
  }

  @Test
  fun shiftObjectsBelowY_shiftsOnlyItemsAtOrBelowSplitLine() {
    val objects = PageObjects(
      shapes = listOf(
        ShapeItem(id = "s_above", type = ShapeType.RECTANGLE, x1 = 10f, y1 = 50f, x2 = 100f, y2 = 120f),
        ShapeItem(id = "s_below", type = ShapeType.LINE, x1 = 10f, y1 = 220f, x2 = 100f, y2 = 260f),
      ),
      tapes = listOf(
        TapeItem(id = "t_above", x = 20f, y = 100f, widthDp = 80f, heightDp = 24f),
        TapeItem(id = "t_below", x = 20f, y = 300f, widthDp = 80f, heightDp = 24f),
      ),
      textBoxes = listOf(
        TextBoxItem(id = "tb_above", x = 10f, y = 180f, text = "上"),
        TextBoxItem(id = "tb_below", x = 10f, y = 200f, text = "下"),
      ),
      stickyNotes = listOf(
        StickyNoteItem(id = "sn_below", x = 40f, y = 400f, title = "メモ"),
      ),
      tables = listOf(
        TableItem(id = "tbl_below", x = 50f, y = 500f, rows = 2, cols = 2, cells = listOf("a", "b", "c", "d")),
      ),
    )

    val shifted = StrokeTransform.shiftObjectsBelowY(objects, splitYDp = 200f, deltaYDp = 75f)

    assertEquals(50f, shifted.shapes[0].y1, 0.01f)
    assertEquals(295f, shifted.shapes[1].y1, 0.01f)
    assertEquals(335f, shifted.shapes[1].y2, 0.01f)

    assertEquals(100f, shifted.tapes[0].y, 0.01f)
    assertEquals(375f, shifted.tapes[1].y, 0.01f)

    assertEquals(180f, shifted.textBoxes[0].y, 0.01f)
    assertEquals(275f, shifted.textBoxes[1].y, 0.01f)

    assertEquals(475f, shifted.stickyNotes[0].y, 0.01f)
    assertEquals(575f, shifted.tables[0].y, 0.01f)
  }

  @Test
  fun translateObjects_shiftsAllItemsByMarginDelta() {
    val objects = PageObjects(
      shapes = listOf(ShapeItem(id = "s1", type = ShapeType.LINE, x1 = 10f, y1 = 20f, x2 = 50f, y2 = 60f)),
      tapes = listOf(TapeItem(id = "t1", x = 30f, y = 40f, widthDp = 80f, heightDp = 24f)),
      textBoxes = listOf(TextBoxItem(id = "tb1", x = 15f, y = 25f, text = "メモ")),
      stickyNotes = listOf(StickyNoteItem(id = "sn1", x = 40f, y = 50f, title = "付箋")),
      tables = listOf(TableItem(id = "tbl1", x = 60f, y = 70f, rows = 1, cols = 1, cells = listOf("A"))),
    )

    val moved = StrokeTransform.translateObjects(objects, dxDp = 25f, dyDp = -10f)

    assertEquals(35f, moved.shapes[0].x1, 0.01f)
    assertEquals(10f, moved.shapes[0].y1, 0.01f)
    assertEquals(75f, moved.shapes[0].x2, 0.01f)
    assertEquals(50f, moved.shapes[0].y2, 0.01f)
    assertEquals(55f, moved.tapes[0].x, 0.01f)
    assertEquals(30f, moved.tapes[0].y, 0.01f)
    assertEquals(40f, moved.textBoxes[0].x, 0.01f)
    assertEquals(15f, moved.textBoxes[0].y, 0.01f)
    assertEquals(65f, moved.stickyNotes[0].x, 0.01f)
    assertEquals(40f, moved.stickyNotes[0].y, 0.01f)
    assertEquals(85f, moved.tables[0].x, 0.01f)
    assertEquals(60f, moved.tables[0].y, 0.01f)
  }
}
