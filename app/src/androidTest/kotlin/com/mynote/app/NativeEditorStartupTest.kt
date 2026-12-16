package com.mynote.app

import android.content.Context
import android.os.SystemClock
import android.view.InputDevice
import android.view.MotionEvent
import android.view.View
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.platform.LocalView
import androidx.ink.brush.Brush
import androidx.ink.brush.StockBrushes
import androidx.ink.brush.compose.createWithComposeColor
import androidx.ink.authoring.compose.InProgressStrokes as GuardedInk
import java.util.concurrent.atomic.AtomicInteger
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.mynote.app.data.FileNotebookRepository
import com.mynote.app.data.NotebookMode
import com.mynote.app.data.PaperTemplate
import com.mynote.app.ui.editor.EditorScreen
import com.mynote.app.ui.home.NotebookListScreen
import com.mynote.app.ui.theme.MyNoteTheme
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class NativeEditorStartupTest {
  @get:Rule val rule = createComposeRule()

  @Test fun moveWithoutDownThenWriteOnFreshCanvas() {
    lateinit var view: View
    val completed = AtomicInteger()
    val brush = Brush.createWithComposeColor(StockBrushes.pressurePen(), Color.Black, 4f, 0.1f)
    rule.setContent {
      view = LocalView.current
      GuardedInk(brush, { brush }, Matrix(), Matrix()) { completed.addAndGet(it.size) }
    }
    rule.runOnIdle {
      // Bypass ViewGroup's routing of an ongoing gesture to the old screen.
      // The new Compose owner sees pressed=true on MOVE without a prior DOWN.
      val start = SystemClock.uptimeMillis() - 50
      fun send(action: Int, time: Long, x: Float) {
        val event = MotionEvent.obtain(start, start + time, action, x, view.height / 2f, 0)
        event.source = InputDevice.SOURCE_TOUCHSCREEN
        try {
          view.dispatchTouchEvent(event)
        } finally {
          event.recycle()
        }
      }
      send(MotionEvent.ACTION_MOVE, 0, 100f)
      send(MotionEvent.ACTION_UP, 5, 110f)
      send(MotionEvent.ACTION_DOWN, 10, 120f)
      send(MotionEvent.ACTION_MOVE, 25, 170f)
      send(MotionEvent.ACTION_UP, 40, 200f)
    }
    rule.waitUntil(15000) { completed.get() == 1 }
  }

  @Test fun createAfterLeavingDocumentsAndHandwriting() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val repo = FileNotebookRepository(File(context.cacheDir, "document-cycle-${UUID.randomUUID()}"))
    val open = mutableStateOf<String?>(null)
    rule.setContent {
      MyNoteTheme {
        val id = open.value
        if (id == null) NotebookListScreen(repo, onOpenNotebook = { open.value = it })
        else EditorScreen(id, repo, onBack = { open.value = null })
      }
    }
    fun tap(text: String) {
      rule.waitUntil(15000) { rule.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }
      val matcher = if (text == "ドキュメント形式") hasText(text) and hasAnyAncestor(isDialog()) else hasText(text)
      rule.onNode(matcher).assertIsDisplayed().performClick()
    }
    fun closeEditor() {
      rule.waitUntil(15000) { rule.onAllNodesWithContentDescription("戻る").fetchSemanticsNodes().isNotEmpty() }
      rule.onNodeWithContentDescription("戻る").assertIsDisplayed().performClick()
    }
    repeat(3) {
      tap("作成")
      tap("ドキュメント形式")
      closeEditor()
      tap("すぐ書く")
      closeEditor()
    }
    rule.waitUntil(15000) { rule.onAllNodesWithTag("drive_shelf_grid").fetchSemanticsNodes().isNotEmpty() }
    rule.onNodeWithTag("drive_shelf_grid").performScrollToIndex(0)
    rule.waitUntil(15000) { rule.onAllNodesWithTag("continue_note").fetchSemanticsNodes().isNotEmpty() }
    rule.onNodeWithTag("continue_note").assertIsDisplayed()
  }

  @Test fun chooseInkAndTurnAnActualSpreadFromTheHeader() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val repo = FileNotebookRepository(File(context.cacheDir, "spread-ui-${UUID.randomUUID()}"))
    val id = runBlocking {
      val meta = repo.createNotebook("数学演習", NotebookMode.PAGED, PaperTemplate.GRID, 0xFF16675F)
      val doc = requireNotNull(repo.loadNotebookDocument(meta.id))
      repo.saveNotebookDocument(doc.copy(pages = List(4) { com.mynote.app.data.PageMeta() }))
      meta.id
    }
    rule.setContent { MyNoteTheme { EditorScreen(id, repo, onBack = {}) } }
    fun awaitText(text: String) {
      rule.waitUntil(15000) { rule.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }
    }
    awaitText("1 / 4  ▾")
    val red = rule.onNodeWithContentDescription("万年筆 赤", substring = true)
    red.assertIsDisplayed().performTouchInput { click() }
    red.assertIsSelected()
    rule.onNodeWithText("1 / 4  ▾").performClick()
    rule.onNodeWithText("ページ表示　縦スクロール").performClick()
    rule.onNodeWithText("見開き2ページ").performScrollTo().performClick()
    awaitText("1–2 / 4  ▾")
    rule.onNodeWithContentDescription("次のページへ").performClick()
    awaitText("3–4 / 4  ▾")
    rule.onNodeWithContentDescription("次のページへ").assertDoesNotExist()
    rule.onNodeWithContentDescription("前のページへ").performClick()
    awaitText("1–2 / 4  ▾")
  }

  @Test fun tapRecentOpenNativeCanvasAndReturn() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val repo = FileNotebookRepository(File(context.cacheDir, "startup-test-${UUID.randomUUID()}"))
    runBlocking {
      repeat(8) { repo.createNotebook("ノート $it", NotebookMode.PAGED, PaperTemplate.GRID, 0xFF3949AB) }
    }
    val open = mutableStateOf<String?>(null)
    rule.setContent {
      MyNoteTheme {
        val id = open.value
        if (id == null) NotebookListScreen(repo, onOpenNotebook = { open.value = it })
        else EditorScreen(id, repo, onBack = { open.value = null })
      }
    }
    rule.waitUntil(15000) { rule.onAllNodesWithTag("continue_note").fetchSemanticsNodes().isNotEmpty() }
    rule.onNodeWithTag("continue_note").assertIsDisplayed().performTouchInput { click() }
    rule.waitUntil(15000) { rule.onAllNodesWithContentDescription("戻る").fetchSemanticsNodes().isNotEmpty() }
    rule.onNodeWithContentDescription("戻る").assertIsDisplayed().performTouchInput { click() }
    rule.waitUntil(15000) { rule.onAllNodesWithTag("continue_note").fetchSemanticsNodes().isNotEmpty() }
    rule.onNodeWithTag("continue_note").assertIsDisplayed()
  }
}
