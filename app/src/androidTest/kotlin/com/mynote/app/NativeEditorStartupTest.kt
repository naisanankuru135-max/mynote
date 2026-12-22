package com.mynote.app

import android.content.Context
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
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
import com.mynote.app.ui.editor.GuardedInk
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

  private fun snapshot(name: String) {
    rule.waitForIdle()
    val instrumentation = androidx.test.platform.app.InstrumentationRegistry.getInstrumentation()
    val shot = instrumentation.uiAutomation.takeScreenshot() ?: return
    try {
      File(instrumentation.targetContext.cacheDir, "$name.png").outputStream().use {
        shot.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it)
      }
    } finally { shot.recycle() }
  }

  @Test fun narrowWritingBarKeepsAllFourPensInDarkMode() {
    val slots = com.mynote.app.ui.editor.penRail(com.mynote.app.data.defaultPenBox(), emptyList())
    val picked = mutableStateOf(slots.first().id)
    rule.setContent {
      MyNoteTheme(darkTheme = true) {
        androidx.compose.material3.Surface(Modifier.fillMaxSize()) {
          androidx.compose.foundation.layout.Box(contentAlignment = androidx.compose.ui.Alignment.Center) {
            androidx.compose.runtime.CompositionLocalProvider(
              androidx.compose.ui.platform.LocalConfiguration provides android.content.res.Configuration(
                androidx.compose.ui.platform.LocalConfiguration.current
              ).apply { screenWidthDp = 360 }
            ) {
              androidx.compose.foundation.layout.Box(Modifier.width(348.dp)) {
                com.mynote.app.ui.editor.EditorToolBar(com.mynote.app.ui.editor.EditorTool.PEN,
                  false, false, false, simple = true, mini = true, pens = slots, pickedId = picked.value,
                  onPick = { slot, _ -> picked.value = slot.id }, onSelectTool = {})
              }
            }
          }
        }
      }
    }
    for ((i, name) in listOf("万年筆 黒", "万年筆 青", "万年筆 赤", "蛍光ペン 黄").withIndex()) {
      val pen = rule.onNodeWithContentDescription(name, substring = true)
      pen.assertIsDisplayed().performTouchInput { click() }
      pen.assertIsSelected()
      org.junit.Assert.assertEquals(slots[i].id, picked.value)
    }
    snapshot("compact")
  }

  @Test fun homeTabsAndFavorites() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val repo = FileNotebookRepository(File(context.cacheDir, "home-ui-${UUID.randomUUID()}"))
    runBlocking {
      listOf("物理", "英語", "数学Ⅱ　微分積分").forEachIndexed { i, name ->
        val book = repo.createNotebook(name, NotebookMode.PAGED, PaperTemplate.GRID,
          listOf(0xff5965b1, 0xffbe7548, 0xff16675f)[i])
        if (i != 2) repo.togglePin(book.id) else {
          val doc = requireNotNull(repo.loadNotebookDocument(book.id))
          val pages = List(84) { com.mynote.app.data.PageMeta() }
          repo.saveNotebookDocument(doc.copy(pages = pages,
            meta = doc.meta.copy(lastViewedPageIndex = 31, pageIds = pages.map { it.id })))
          context.getSharedPreferences("recent_reading", 0).edit()
            .putLong(book.id, System.currentTimeMillis() - 720000L).apply()
        }
      }
    }
    rule.setContent { MyNoteTheme { NotebookListScreen(repo, onOpenNotebook = {}) } }
    rule.waitUntil(15000) { rule.onAllNodesWithTag("continue_note").fetchSemanticsNodes().isNotEmpty() }
    rule.onNodeWithText("すぐ書く").assertDoesNotExist()
    rule.onNodeWithText("PDF読込").assertDoesNotExist()
    rule.onNodeWithContentDescription("数学Ⅱ　微分積分をお気に入りに追加").performClick()
    rule.waitUntil(15000) { rule.onAllNodesWithContentDescription("数学Ⅱ　微分積分をお気に入りから外す").fetchSemanticsNodes().isNotEmpty() }
    rule.onNodeWithText("32 / 84").assertIsDisplayed()
    snapshot("home")
    rule.onNodeWithText("ライブラリ").performClick()
    rule.onNode(hasSetTextAction()).performTextInput("数学")
    rule.onNodeWithText("ホーム").performClick()
    rule.onNodeWithTag("continue_note").assertIsDisplayed()
    rule.onNodeWithText("学習").performClick()
    rule.onNodeWithText("今日の学習").assertIsDisplayed()
    rule.onNodeWithText("ホーム").performClick()
    rule.onNodeWithContentDescription("検索").performClick()
    rule.onNode(hasSetTextAction()).assertIsFocused()
  }

  @Test fun documentPasteUndoAndSwitch(){
    val context=ApplicationProvider.getApplicationContext<Context>()
    val repo=FileNotebookRepository(File(context.cacheDir,"text-${UUID.randomUUID()}"))
    val book=runBlocking{repo.createNotebookFromMarkdown("文章",listOf(com.mynote.app.data.DocumentBlock(text="元の段落")))}!!
    rule.setContent { MyNoteTheme { EditorScreen(book.id,repo,onBack={}) } }
    rule.waitUntil(20000){rule.onAllNodesWithTag("flowBody").fetchSemanticsNodes().isNotEmpty()}
    rule.onNodeWithTag("flowBody").assertTextEquals("元の段落")
    rule.onNodeWithTag("flowBody").performTextReplacement("日本語の貼り付け\n次の段落")
    rule.waitForIdle()
    rule.onNodeWithTag("flowBody").assertTextContains("次の段落",substring=true)
    rule.onNodeWithTag("flowUndo").performScrollTo().assertIsDisplayed().assertIsEnabled().performTouchInput { click() }
    rule.waitForIdle()
    rule.onNodeWithTag("flowBody").assertTextEquals("元の段落")
    rule.onNodeWithTag("flowRedo").performScrollTo().assertIsDisplayed().assertIsEnabled().performTouchInput { click() }
    rule.waitForIdle()
    rule.onNodeWithTag("flowBody").assertTextContains("日本語の貼り付け",substring=true)
    rule.onNodeWithTag("flowInk").performScrollTo().performClick()
    rule.waitUntil(15000){rule.onAllNodesWithText("本文に戻る").fetchSemanticsNodes().isNotEmpty()}
    rule.onNodeWithText("本文に戻る").performClick()
    rule.waitUntil(15000){rule.onAllNodesWithTag("flowBody").fetchSemanticsNodes().isNotEmpty()}
    rule.onNodeWithTag("flowBody").assertTextContains("日本語の貼り付け",substring=true)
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
      rule.waitUntil(15000) { rule.onAllNodesWithContentDescription("作成").fetchSemanticsNodes().isNotEmpty() }
      rule.onNodeWithContentDescription("作成").assertIsDisplayed().performClick()
      tap("ドキュメント形式")
      closeEditor()
      rule.waitUntil(15000) { rule.onAllNodesWithContentDescription("作成").fetchSemanticsNodes().isNotEmpty() }
      rule.onNodeWithContentDescription("作成").assertIsDisplayed().performClick()
      tap("方眼にすぐ書く")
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
    rule.onNodeWithText("万年筆").assertDoesNotExist()
    rule.onNodeWithText("蛍光").assertDoesNotExist()
    rule.onNodeWithContentDescription("蛍光ペン", substring = true).assertIsDisplayed().performTouchInput { click() }
    rule.onNodeWithContentDescription("蛍光ペン", substring = true).assertIsSelected()
    snapshot("pens")
    rule.onNodeWithText("1 / 4  ▾").performClick()
    rule.onNodeWithText("ページへ移動").assertIsDisplayed()
    rule.onNodeWithText("キャンセル").performClick()
    rule.onNodeWithContentDescription("ページ操作").performClick()
    rule.onNodeWithText("ページ表示　縦スクロール").performClick()
    rule.onNodeWithText("見開き2ページ").performScrollTo().performClick()
    awaitText("1–2 / 4  ▾")
    rule.onNodeWithContentDescription("次のページへ").performClick()
    awaitText("3–4 / 4  ▾")
    rule.onNodeWithContentDescription("次のページへ").assertDoesNotExist()
    rule.onNodeWithContentDescription("前のページへ").performClick()
    awaitText("1–2 / 4  ▾")
  }

  @Test fun emptyShelfShowsFirstStepsAtLargeText() {
    val width=mutableStateOf(320)
    rule.setContent {
      val density=androidx.compose.ui.platform.LocalDensity.current
      androidx.compose.runtime.CompositionLocalProvider(androidx.compose.ui.platform.LocalDensity provides
          androidx.compose.ui.unit.Density(density.density,2f)) {
        MyNoteTheme {
          androidx.compose.foundation.layout.Box(Modifier.width(width.value.dp)){
            com.mynote.app.ui.home.NotebookHome(emptyList(),emptyList(),emptyList(),{},{},{},{},{null},{null},null)
          }
        }
      }
    }
    for(w in listOf(320,360,600,840)){
      rule.runOnIdle { width.value=w }
      rule.onNodeWithText("方眼にすぐ書く",substring=true).performScrollTo().assertIsDisplayed()
      rule.onNodeWithText("PDFを取り込む",substring=true).assertIsDisplayed()
    }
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
    repeat(30) {
    rule.onNodeWithTag("continue_note").assertIsDisplayed().performTouchInput { click() }
    rule.waitUntil(15000) { rule.onAllNodesWithContentDescription("戻る").fetchSemanticsNodes().isNotEmpty() }
    rule.onNodeWithContentDescription("戻る").assertIsDisplayed().performTouchInput { click() }
    rule.waitUntil(15000) { rule.onAllNodesWithTag("continue_note").fetchSemanticsNodes().isNotEmpty() }
    rule.onNodeWithTag("continue_note").assertIsDisplayed()
    }
  }
}
