package com.mynote.app

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.mynote.app.data.PageMeta
import com.mynote.app.data.PageObjects
import com.mynote.app.data.StickyNoteItem
import com.mynote.app.ui.editor.AnnotationsSidebarPanel
import com.mynote.app.ui.theme.MyNoteTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AnnotationTouchTest {
  @get:Rule val rule = createComposeRule()

  @Test fun touchIndexedPageAfterLoadingAnnotations() {
    val pages = List(4) { PageMeta(id = "p$it") }
    val objs = PageObjects(stickyNotes = listOf(StickyNoteItem(x = 0f, y = 0f, title = "重要")))
    var opened = -1
    rule.setContent {
      MyNoteTheme {
        AnnotationsSidebarPanel(pages, 0, PageObjects(), mapOf("p3" to objs), false,
          onJumpToPage = { opened = it }, onSummarizeHighlights = {}, onClose = {})
      }
    }
    rule.waitUntil(8000) { rule.onAllNodesWithText("4ページを開く").fetchSemanticsNodes().isNotEmpty() }
    rule.onNodeWithText("4ページを開く").assertIsDisplayed().performTouchInput { click() }
    rule.runOnIdle { assertEquals(3, opened); opened = -1 }
    rule.onNodeWithText("4ページ　1件").assertIsDisplayed().performTouchInput { click() }
    rule.runOnIdle { assertEquals(3, opened) }
  }
}
