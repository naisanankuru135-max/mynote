package com.mynote.app

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import com.mynote.app.ui.theme.MyNoteTheme
import com.mynote.app.ui.editor.EditorViewModel
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelProvider
import kotlinx.coroutines.flow.first
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w360dp-h720dp-mdpi")
class StartupTest {
  @get:Rule val rule = createComposeRule()

  @Test fun populatedShelfReturnsIntactWhenNativeInkIsUnavailable() {
    val app = org.robolectric.RuntimeEnvironment.getApplication()
    val repo = com.mynote.app.data.FileNotebookRepository.getInstance(app)
    kotlinx.coroutines.runBlocking {
      repo.refreshNotebooks()
      repeat(8) {
        repo.createNotebook("ノート $it", com.mynote.app.data.NotebookMode.PAGED,
          com.mynote.app.data.PaperTemplate.GRID, 0xFF3949AB)
      }
    }
    rule.setContent { MyNoteTheme { MainNavigation() } }
    rule.waitUntil(10000) { rule.onAllNodesWithTag("continue_note").fetchSemanticsNodes().isNotEmpty() }
    rule.onNodeWithTag("continue_note").assertIsDisplayed().performClick()
    // The desktop test runtime has no Android libink.so.
    rule.waitUntil(10000) { rule.onAllNodesWithText("一覧へ戻る").fetchSemanticsNodes().isNotEmpty() }
    rule.onNodeWithText("一覧へ戻る").assertIsDisplayed().performClick()
    rule.waitUntil(10000) { rule.onAllNodesWithTag("continue_note").fetchSemanticsNodes().isNotEmpty() }
    rule.onNodeWithTag("continue_note").assertIsDisplayed()
  }

  @Test fun editorLoadsPageAndReleasesStoreRepeatedly() {
    val app = org.robolectric.RuntimeEnvironment.getApplication()
    val repo = com.mynote.app.data.FileNotebookRepository(java.io.File(app.cacheDir, "editor-test"))
    repeat(8) { index ->
      val meta = kotlinx.coroutines.runBlocking {
        repo.createNotebook("再読込 $index", com.mynote.app.data.NotebookMode.PAGED,
          com.mynote.app.data.PaperTemplate.GRID, 0xFF3949AB)
      }
      val store = ViewModelStore()
      val vm = ViewModelProvider(store, EditorViewModel.Factory(app, repo, meta.id, isSystemDark = false))
        .get(EditorViewModel::class.java)
      try {
        // Dispatch continuations posted to Android's paused main looper after disk I/O.
        val main = org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper())
        rule.waitUntil(10000) {
          main.idle()
          !vm.uiState.value.isLoading
        }
        org.junit.Assert.assertEquals(meta.pageIds.first(), vm.uiState.value.currentPage?.id)
      } finally {
        store.clear()
      }
    }
  }

  @Test fun createAfterRepeatedDocumentAndNotebookVisits() {
    rule.setContent { MyNoteTheme { MainNavigation() } }
    fun tap(text: String) {
      rule.waitUntil(10000) { rule.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }
      val matcher = if (text == "ドキュメント形式") hasText(text) and hasAnyAncestor(isDialog()) else hasText(text)
      rule.onNode(matcher).assertIsDisplayed().performClick()
    }
    repeat(3) {
      rule.waitUntil(15000) { rule.onAllNodesWithContentDescription("作成").fetchSemanticsNodes().isNotEmpty() }
      rule.onNodeWithContentDescription("作成").assertIsDisplayed().performClick()
      tap("ドキュメント形式")
      tap("一覧へ戻る")
      rule.waitUntil(15000) { rule.onAllNodesWithContentDescription("作成").fetchSemanticsNodes().isNotEmpty() }
      rule.onNodeWithContentDescription("作成").assertIsDisplayed().performClick()
      tap("方眼にすぐ書く")
      tap("一覧へ戻る")
    }
    rule.waitUntil(10000) { rule.onAllNodesWithTag("drive_shelf_grid").fetchSemanticsNodes().isNotEmpty() }
    rule.onNodeWithTag("drive_shelf_grid").performScrollToIndex(0)
    rule.waitUntil(10000) { rule.onAllNodesWithTag("continue_note").fetchSemanticsNodes().isNotEmpty() }
    rule.onNodeWithTag("continue_note").assertIsDisplayed()
    val repo = com.mynote.app.data.FileNotebookRepository.getInstance(org.robolectric.RuntimeEnvironment.getApplication())
    val notes = kotlinx.coroutines.runBlocking { repo.notebooks.first() }
    org.junit.Assert.assertTrue(notes.count { it.mode == com.mynote.app.data.NotebookMode.DOCUMENT } >= 3)
    org.junit.Assert.assertTrue(notes.count { it.title.startsWith("メモ ") } >= 3)
  }

  @Test fun launchThroughNavigation() {
    rule.setContent { MyNoteTheme { MainNavigation() } }
    rule.waitUntil(10000) { rule.onAllNodesWithContentDescription("作成").fetchSemanticsNodes().isNotEmpty() }
    rule.onNodeWithContentDescription("作成").assertIsDisplayed()
    rule.onNodeWithText("すぐ書く").assertDoesNotExist()
  }
}
