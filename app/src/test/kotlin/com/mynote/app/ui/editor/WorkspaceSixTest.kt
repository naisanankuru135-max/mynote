package com.mynote.app.ui.editor

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import com.mynote.app.data.*
import com.mynote.app.ui.home.shelfOrder
import com.mynote.app.ui.theme.MyNoteTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File
import java.util.UUID

class WorkspaceSixTest {
  @Test fun timestampsAreAlwaysPresentEvenWhenSerializedImmediately() {
    val codec = kotlinx.serialization.json.Json
    repeat(32) {
      val note = NotebookMeta(title = "即時保存")
      val raw = codec.encodeToString(NotebookMeta.serializer(),note)
      assertTrue(raw.contains("\"createdAtMs\":${note.createdAtMs}"))
      assertTrue(raw.contains("\"updatedAtMs\":${note.updatedAtMs}"))
      assertEquals(note, codec.decodeFromString(NotebookMeta.serializer(), raw))
    }
  }

  @Test fun everyPageAppearsOnceInReadingAndExportOrder() {
    for (n in 1..81) for (cover in listOf(true,false)) for (rtl in listOf(true,false)) {
      val order = bookOrder(n,cover,rtl).toList()
      assertEquals((0 until n).toList(), order.flatten().sorted())
      if (cover) assertEquals(listOf(0),order.first())
      order.forEach { pair ->
        for (page in pair) assertEquals(pair.sorted(),bookRange(page,n,cover).toList())
      }
    }
  }

  @Test fun pairedCoordinatesAndBoundaries() {
    val pages = listOf(400f,595f,795f,600f).map { PageMeta(widthDp=it,heightDp=842f) }
    val placements = bookMetrics(pages,true,true,true)
    assertEquals(listOf(0f,795f,0f,0f),placements.map { it.leftXDp })
    val state = EditorUiState(meta = NotebookMeta(title="本", coverAlone=true, rightBinding=true),
      pageLayoutMode=PageLayoutMode.TWO_PAGE_SPREAD,pages=pages,currentPageIndex=2)
    assertEquals(1,state.startIndex)
    assertEquals(0,state.previousIndex)
    assertEquals(3,state.nextIndex)
    val camera = state.fitBook(1200f,900f,1f)
    assertTrue(camera.panX >= 0 && camera.panY >= 0)
    val limited = camera.copy(panX = -1e6f, panY = 1e6f).bounded(1200f,900f,1390f,842f,1f)
    assertTrue(limited.panX + 1390 * limited.zoom >= 600f)
    assertTrue(limited.panY < 450f)
  }

  @Test fun quickPensHandleDeletedCasesAndPreserveOrder() {
    val box = defaultPenBox()
    assertEquals(4,penRail(box,emptyList()).size)
    val small = visiblePens(penRail(box,emptyList()), 2, box[2].id)
    assertEquals(box[2].id, small.first().id)
    assertEquals(PenToolType.HIGHLIGHTER, small.last().toolType)
    assertEquals(PenToolType.HIGHLIGHTER,penRail(box,listOf("old")).last().toolType)
    assertEquals(listOf(box[3],box[1]),penRail(box,listOf(box[3].id,"stale",box[1].id,box[1].id)))
    assertEquals(listOf(3,1,2),reordered(listOf(1,2,3),2,0))
    assertEquals(listOf(1,2,3),reordered(listOf(1,2,3),0,-1))
    assertEquals(listOf("ピン留め","続きから","最近使ったノート","お知らせ"),shelfOrder("ピン留め|old|ピン留め"))
  }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], qualifiers = "w360dp-h720dp-mdpi")
class WorkspaceSixUiTest {
  @get:Rule val rule = createComposeRule()

  @Test fun penRailSelectsInOneTapAndRestoresTools() {
    val slots = penRail(defaultPenBox(),emptyList())
    var picked = ""
    var expanded = false
    rule.setContent { MyNoteTheme {
      EditorToolBar(EditorTool.PEN,false,false,false,simple=true,mini=true,pens=slots,
        onPick={ slot, _ -> picked=slot.id },onExpand={expanded=true},onSelectTool={})
    } }
    slots.forEach { slot ->
      val button = rule.onNodeWithContentDescription(slot.liveName(), substring = true)
      val bounds = button.fetchSemanticsNode().boundsInRoot
      assertTrue("${slot.liveName()} $bounds", bounds.left >= 0f && bounds.right <= 360f && bounds.width >= 48f)
      button.assertIsDisplayed().performTouchInput { click() }
      assertEquals(slot.id, picked)
    }
    rule.onNodeWithText("万年筆").assertDoesNotExist()
    rule.onNodeWithText("蛍光").assertDoesNotExist()
    rule.onNodeWithContentDescription("蛍光ペン", substring = true).assertIsDisplayed().performClick()
    assertEquals(slots.last().id, picked)
    rule.onNodeWithContentDescription(slots[2].label,substring=true).assertIsDisplayed().performClick()
    assertEquals(slots[2].id,picked)
    rule.onNodeWithContentDescription("道具を表示").performClick()
    assertTrue(expanded)
  }

  @Test fun rightBoundCoverAdvancesOnlyOne() {
    var target = -1
    rule.setContent { MyNoteTheme {
      ReadingPageBar(0,5,{target=it},layout=PageLayoutMode.TWO_PAGE_SPREAD,coverOnly=true,rtl=true)
    } }
    rule.onNodeWithText("1 / 5  ▾").assertIsDisplayed()
    rule.onNodeWithContentDescription("前のページ").assertIsNotEnabled()
    rule.onNodeWithContentDescription("次のページ").performClick()
    assertEquals(1,target)
  }

  @Test fun reorderKeepsSiblingsAndDoesNotMoveChildrenAcrossParents() = runBlocking {
    val repo = FileNotebookRepository(File(RuntimeEnvironment.getApplication().cacheDir,UUID.randomUUID().toString()))
    val first = repo.createFolder("A")
    val second = repo.createFolder("B")
    val child = repo.createFolder("C",parentId=first.id)
    repo.reorderFolders(listOf(second.id,first.id))
    val order = repo.folders.first()
    assertEquals(listOf("B","A","C"),order.map { it.name })
    repo.reorderFolders(listOf(child.id,second.id))
    assertEquals(order,repo.folders.first())
  }
}
