package com.mynote.app.ui.editor

import com.mynote.app.data.LayerMeta
import com.mynote.app.data.PageMargin
import com.mynote.app.data.PageObjects
import com.mynote.app.data.TextBoxItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EditorHistoryManagerTest {

  private fun snapshot(
    layers: List<LayerMeta>,
    activeLayerId: String,
    objects: PageObjects = PageObjects(),
    margin: PageMargin = PageMargin(),
  ): PageUndoSnapshot = PageUndoSnapshot(
    pageId = "page-1",
    activeLayerId = activeLayerId,
    layers = layers,
    layerStrokes = layers.associate { it.id to emptyList() },
    pageObjects = objects,
    pageMargin = margin,
  )

  @Test
  fun undoRedo_restoresLayersObjectsAndMargin() {
    val manager = EditorHistoryManager(maxHistorySize = 5)
    val l1 = LayerMeta(id = "l1", name = "レイヤー 1")
    val l2 = LayerMeta(id = "l2", name = "レイヤー 2")

    val s0 = snapshot(layers = listOf(l1), activeLayerId = "l1")
    val s1 = snapshot(
      layers = listOf(l1, l2),
      activeLayerId = "l2",
      objects = PageObjects(textBoxes = listOf(TextBoxItem(id = "tb1", x = 10f, y = 20f, text = "Memo"))),
      margin = PageMargin(leftDp = 24f),
    )

    manager.reset(s0)
    assertFalse(manager.canUndo)
    assertFalse(manager.canRedo)

    manager.push(s1)
    assertTrue(manager.canUndo)
    assertFalse(manager.canRedo)

    val undone = manager.undo()
    assertEquals(listOf(l1), undone?.layers)
    assertEquals("l1", undone?.activeLayerId)
    assertTrue(undone?.pageObjects?.textBoxes?.isEmpty() == true)
    assertEquals(PageMargin(), undone?.pageMargin)
    assertTrue(manager.canRedo)

    val redone = manager.redo()
    assertEquals(listOf(l1, l2), redone?.layers)
    assertEquals("l2", redone?.activeLayerId)
    assertEquals(1, redone?.pageObjects?.textBoxes?.size)
    assertEquals(24f, redone?.pageMargin?.leftDp ?: 0f, 0.01f)
  }

  @Test
  fun pushAfterUndo_truncatesRedoBranchAndRespectsMaxSize() {
    val manager = EditorHistoryManager(maxHistorySize = 3)
    val l1 = LayerMeta(id = "l1", name = "レイヤー 1")
    val s0 = snapshot(listOf(l1), "l1", margin = PageMargin(topDp = 0f))
    val s1 = snapshot(listOf(l1), "l1", margin = PageMargin(topDp = 10f))
    val s2 = snapshot(listOf(l1), "l1", margin = PageMargin(topDp = 20f))
    val sBranch = snapshot(listOf(l1), "l1", margin = PageMargin(topDp = 99f))

    manager.reset(s0)
    manager.push(s1)
    manager.push(s2)

    assertEquals(10f, manager.undo()?.pageMargin?.topDp ?: -1f, 0.01f)
    assertTrue(manager.canRedo)

    // Pushing after undo discards s2
    manager.push(sBranch)
    assertFalse(manager.canRedo)
    assertEquals(99f, manager.current()?.pageMargin?.topDp ?: -1f, 0.01f)

    // Exceed maxHistorySize (3) -> oldest entry (s0) is evicted
    val s3 = snapshot(listOf(l1), "l1", margin = PageMargin(topDp = 30f))
    manager.push(s3)
    assertEquals(99f, manager.undo()?.pageMargin?.topDp ?: -1f, 0.01f)
    assertEquals(10f, manager.undo()?.pageMargin?.topDp ?: -1f, 0.01f)
    assertFalse(manager.canUndo)
    assertNull(manager.undo())
  }
}
