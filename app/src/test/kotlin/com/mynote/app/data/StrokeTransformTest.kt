package com.mynote.app.data

import org.junit.Assert.assertEquals
import org.junit.Test

class StrokeTransformTest {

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
}
