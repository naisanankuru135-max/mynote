package com.mynote.app

import androidx.compose.runtime.Composable
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import com.mynote.app.data.*
import com.mynote.app.ui.editor.*
import com.mynote.app.ui.theme.MyNoteTheme
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w360dp-h720dp-mdpi")
class EverydayUxTest {
  @get:Rule val rule = createComposeRule()
  private val pages = List(4) { PageMeta(id = "p$it") }

  @Composable
  private fun organizer(move: (Set<String>, Int) -> Unit = { _, _ -> }, open: (Int) -> Unit = {}) {
    MyNoteTheme {
      PageOverviewSheet(pages, emptyList(), 0, {}, open, {}, {}, move, {}, {},
        bookmarks = listOf(ExcerptBookmark(label = "第2章　波", pageIndex = 3, worldX = 0f, worldY = 0f)))
    }
  }

  @Test fun batchMoveKeepsOrderAndRejectsImpossibleStart() {
    var moved: List<PageMeta> = emptyList()
    rule.setContent { organizer(move = { ids, dest -> moved = movedPages(pages, ids, dest) }) }
    rule.onNodeWithText("複数選択").performClick()
    rule.onNodeWithTag("page_p2").performClick()
    rule.onNodeWithTag("page_p0").performClick()
    rule.onNode(hasSetTextAction()).performTextInput("4")
    rule.onNodeWithText("まとめて移動").assertIsNotEnabled()
    rule.onNode(hasSetTextAction()).performTextReplacement("3")
    rule.onNodeWithText("まとめて移動").performClick()
    assertEquals(listOf("p1", "p3", "p0", "p2"), moved.map { it.id })
  }

  @Test fun dragFirstPageToSecond() {
    var dest = -1
    rule.setContent { organizer(move = { _, i -> dest = i }) }
    val first = rule.onNodeWithTag("page_p0")
    val origin = first.fetchSemanticsNode().boundsInRoot.center
    val end = rule.onNodeWithTag("page_p1").fetchSemanticsNode().boundsInRoot.center
    first.performTouchInput {
      down(center)
      advanceEventTime(750)
      moveBy(Offset(1f, 0f))
      moveBy(end - origin)
      up()
    }
    assertEquals(1, dest)
  }

  @Test fun outlineCanFindAndJumpToChapter() {
    var target = -1
    rule.setContent { organizer(open = { target = it }) }
    rule.onNodeWithText("目次").performClick()
    rule.onNode(hasSetTextAction()).performTextInput("存在しない章")
    rule.onNodeWithText("一致する項目はありません。").assertIsDisplayed()
    rule.onNode(hasSetTextAction()).performTextReplacement("波")
    rule.onNodeWithText("第2章　波").performClick()
    assertEquals(3, target)
  }

  @Test fun annotationsReachUnopenedPagesWithoutReloadingVisibleOnes() {
    var target = -1
    val loaded = java.util.concurrent.CopyOnWriteArrayList<String>()
    rule.setContent {
      MyNoteTheme {
        AnnotationsSidebarPanel(pages, 0, PageObjects(), mapOf("p1" to PageObjects()), false,
          loadObjects = { id ->
            loaded.add(id)
            PageObjects(stickyNotes = listOf(StickyNoteItem(x = 0f, y = 0f, body = "復習$id")))
          }, onJumpToPage = { target = it }, onSummarizeHighlights = {}, onClose = {})
      }
    }
    rule.waitUntil(8000) { rule.onAllNodesWithText("復習p3", substring = true).fetchSemanticsNodes().isNotEmpty() }
    rule.onNode(hasSetTextAction()).performTextInput("p3")
    rule.onNodeWithText("復習p2", substring = true).assertDoesNotExist()
    rule.onNodeWithText("復習p3", substring = true).assertIsDisplayed()
    rule.onNodeWithText("4ページを開く").assertIsDisplayed().assertHasClickAction()
    rule.onNode(hasSetTextAction()).performImeAction()
    rule.waitForIdle()
    assertEquals(listOf("p2", "p3"), loaded.toList())
    assertEquals(3, target)
  }

  @Test fun annotationPageActionsAreAccessibleWithoutKeyboard() {
    var opened = -1
    val objs = PageObjects(stickyNotes = listOf(StickyNoteItem(x = 0f, y = 0f, title = "重要")))
    rule.setContent {
      MyNoteTheme {
        AnnotationsSidebarPanel(pages, 0, PageObjects(), mapOf("p3" to objs), false,
          onJumpToPage = { opened = it }, onSummarizeHighlights = {}, onClose = {})
      }
    }
    rule.waitUntil(8000) { rule.onAllNodesWithText("4ページを開く").fetchSemanticsNodes().isNotEmpty() }
    // Physical taps on both targets are covered separately in AnnotationTouchTest.
    for (label in listOf("4ページを開く", "4ページ　1件")) {
      rule.onNodeWithText(label).assertIsDisplayed()
        .performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
      rule.runOnIdle { assertEquals(3, opened); opened = -1 }
    }
  }

  @Test fun readerOffersChapterListWithoutEditingActions() {
    rule.setContent {
      MyNoteTheme {
        PageOverviewSheet(pages, emptyList(), 0, {}, {}, {}, {}, { _, _ -> }, {}, {}, readOnly = true,
          bookmarks = listOf(ExcerptBookmark(label = "序章", pageIndex = 0, worldX = 0f, worldY = 0f, isOutlineHeading = true)))
      }
    }
    rule.onNodeWithText("序章").assertIsDisplayed()
    rule.onNodeWithText("すべて").performClick()
    rule.onNodeWithTag("page_p0").assertIsDisplayed()
    rule.onNodeWithText("複数選択").assertDoesNotExist()
    rule.onNodeWithText("ゴミ箱").assertDoesNotExist()
    rule.onNodeWithContentDescription("1ページの操作").assertDoesNotExist()
  }

  @Test fun fingerDrawingIsAccessibleFromToolsOnPhone() {
    var switched = false
    rule.setContent {
      MyNoteTheme {
        EditorToolBar(activeTool = EditorTool.PEN, hasPdf = false, activeLayerLocked = false,
          showLabels = true, stylusOnlyDrawing = true, onToggleStylusOnlyDrawing = { switched = true },
          onSelectTool = {})
      }
    }
    rule.onNodeWithText("道具 ▾").performScrollTo().performClick()
    rule.onNodeWithText("指で描く").performClick()
    assertTrue(switched)
  }

  @Test fun centerPasteAccountsForSourceBoundsAndNegativeCoordinates() {
    val from = Rect(-180f, 440f, 20f, 520f)
    val target = Offset(103f, 66f)
    assertEquals(target, from.translate(pasteOffset(from, target)).center)
    assertEquals(Offset(28f, 28f), pasteOffset(from, null))
  }
}
