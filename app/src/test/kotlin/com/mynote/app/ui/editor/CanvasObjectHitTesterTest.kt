package com.mynote.app.ui.editor

import com.mynote.app.data.ImageItem
import com.mynote.app.data.PageObjects
import com.mynote.app.data.ShapeItem
import com.mynote.app.data.ShapeType
import com.mynote.app.data.StickyNoteItem
import com.mynote.app.data.TableItem
import com.mynote.app.data.TapeItem
import com.mynote.app.data.TextBoxItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class CanvasObjectHitTesterTest {

  @Test
  fun hitTest_respectsVisualLayerPriorityTopToBottom() {
    val objects = PageObjects(
      shapes = listOf(ShapeItem(id = "s1", type = ShapeType.RECTANGLE, x1 = 100f, y1 = 100f, x2 = 300f, y2 = 300f)),
      images = listOf(ImageItem(id = "img1", fileName = "a.png", x = 100f, y = 100f, widthDp = 200f, heightDp = 200f)),
      tables = listOf(TableItem(id = "tbl1", x = 100f, y = 100f, rows = 2, cols = 2)),
      textBoxes = listOf(TextBoxItem(id = "tb1", x = 100f, y = 100f, widthDp = 180f, text = "Hello")),
      stickyNotes = listOf(StickyNoteItem(id = "sn1", x = 100f, y = 100f, title = "Note", isExpanded = false)),
      tapes = listOf(TapeItem(id = "tp1", x = 100f, y = 100f, widthDp = 120f, heightDp = 36f)),
    )

    assertEquals(CanvasObjectKind.TAPE, CanvasObjectHitTester.hitTest(objects, 120f, 115f)?.kind)
    assertEquals(
      CanvasObjectKind.STICKY_NOTE,
      CanvasObjectHitTester.hitTest(objects.copy(tapes = emptyList()), 120f, 115f)?.kind,
    )
    assertEquals(
      CanvasObjectKind.TEXT_BOX,
      CanvasObjectHitTester.hitTest(objects.copy(tapes = emptyList(), stickyNotes = emptyList()), 120f, 115f)?.kind,
    )
    assertEquals(
      CanvasObjectKind.TABLE,
      CanvasObjectHitTester.hitTest(
        objects.copy(tapes = emptyList(), stickyNotes = emptyList(), textBoxes = emptyList()),
        120f,
        115f,
      )?.kind,
    )
    assertEquals(
      CanvasObjectKind.IMAGE,
      CanvasObjectHitTester.hitTest(
        objects.copy(tapes = emptyList(), stickyNotes = emptyList(), textBoxes = emptyList(), tables = emptyList()),
        120f,
        115f,
      )?.kind,
    )
    assertEquals(
      CanvasObjectKind.SHAPE,
      CanvasObjectHitTester.hitTest(
        PageObjects(shapes = objects.shapes),
        120f,
        115f,
      )?.kind,
    )
  }

  @Test
  fun hitTest_diagonalLine_hitsNearSegmentAndMissesEmptyCorner() {
    val line = ShapeItem(id = "line1", type = ShapeType.ARROW, x1 = 100f, y1 = 100f, x2 = 300f, y2 = 300f)
    val objects = PageObjects(shapes = listOf(line))

    val nearMidpoint = CanvasObjectHitTester.hitTest(objects, 200f, 205f)
    assertNotNull(nearMidpoint)
    assertEquals("line1", nearMidpoint!!.id)

    val farCorner = CanvasObjectHitTester.hitTest(objects, 290f, 110f)
    assertNull(farCorner)
  }

  @Test
  fun findById_resolvesAllSixObjectKinds() {
    val objects = PageObjects(
      shapes = listOf(ShapeItem(id = "s1", type = ShapeType.CIRCLE, x1 = 10f, y1 = 20f, x2 = 110f, y2 = 120f)),
      images = listOf(ImageItem(id = "i1", fileName = "x.png", x = 20f, y = 30f, widthDp = 200f, heightDp = 100f)),
      tables = listOf(TableItem(id = "t1", x = 30f, y = 40f, rows = 3, cols = 4, cellWidthDp = 50f, cellHeightDp = 30f)),
      textBoxes = listOf(TextBoxItem(id = "tb1", x = 40f, y = 50f, widthDp = 160f, text = "abc")),
      stickyNotes = listOf(StickyNoteItem(id = "sn1", x = 50f, y = 60f, title = "t")),
      tapes = listOf(TapeItem(id = "tp1", x = 60f, y = 70f, widthDp = 80f, heightDp = 28f)),
    )

    assertEquals(CanvasObjectKind.SHAPE, CanvasObjectHitTester.findById(objects, "s1")?.kind)
    assertEquals(CanvasObjectKind.IMAGE, CanvasObjectHitTester.findById(objects, "i1")?.kind)
    val tblHit = CanvasObjectHitTester.findById(objects, "t1")!!
    assertEquals(CanvasObjectKind.TABLE, tblHit.kind)
    assertEquals(200f, tblHit.bounds.width, 1e-3f)
    assertEquals(90f, tblHit.bounds.height, 1e-3f)
    assertEquals(CanvasObjectKind.TEXT_BOX, CanvasObjectHitTester.findById(objects, "tb1")?.kind)
    assertEquals(CanvasObjectKind.STICKY_NOTE, CanvasObjectHitTester.findById(objects, "sn1")?.kind)
    assertEquals(CanvasObjectKind.TAPE, CanvasObjectHitTester.findById(objects, "tp1")?.kind)
    assertNull(CanvasObjectHitTester.findById(objects, "missing"))
  }
}
