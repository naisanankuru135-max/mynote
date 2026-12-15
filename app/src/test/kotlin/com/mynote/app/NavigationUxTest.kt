package com.mynote.app

import androidx.compose.ui.test.*
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.test.junit4.createComposeRule
import com.mynote.app.data.NotebookMode
import com.mynote.app.ui.*
import com.mynote.app.ui.editor.*
import com.mynote.app.ui.home.*
import com.mynote.app.ui.theme.MyNoteTheme
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w320dp-h640dp-mdpi")
class NavigationUxTest {
  @get:Rule val rule = createComposeRule()

  @Test fun dockShowsAllFourActionsOnSmallPhone() {
    val taps = mutableListOf<String>()
    rule.setContent {
      MyNoteTheme {
        HomeActionBar(true, 12, { taps.add("write") }, { taps.add("pdf") }, { taps.add("create") }, { taps.add("study") })
      }
    }
    listOf("すぐ書く", "PDF読込", "作成", "復習 12件").forEach {
      rule.onNodeWithText(it).assertIsDisplayed().performClick()
    }
    assertEquals(listOf("write", "pdf", "create", "study"), taps)
  }

  @Test fun groupNavigationAndSearchCanRecoverFromNoMatches() {
    var launched = false
    rule.setContent {
      MyNoteTheme {
        ActionPanel("機能と設定", "探す", listOf(
          PanelAction("編集", "余白を追加", featured = true) {},
          PanelAction("学習", "録音開始", keywords = "MP3") { launched = true },
        )) {}
      }
    }
    rule.onNodeWithText("学習").performClick()
    rule.onNodeWithText("録音開始").assertIsDisplayed()
    rule.onNodeWithContentDescription("分類に戻る").performClick()
    val field = rule.onNode(hasSetTextAction())
    field.performTextInput("見つからない文字列")
    rule.onNodeWithText("すべての分類を見る").performClick()
    field.performTextInput("学習　ｍｐ３")
    rule.onNodeWithText("録音開始").performClick()
    assertTrue(launched)
  }

  private fun SemanticsNodeInteraction.tapInDialog() {
    assertIsDisplayed().assertIsEnabled().performClick()
  }

  @Test fun createSheetSearchReachesNestedImports() {
    var opened = false
    rule.setContent {
      MyNoteTheme {
        QuickCreateTileSheet(onDismiss = {}, onQuickCanvas = {}, onQuickText = {}, onQuickAudio = {},
          onImportPdf = {}, onDocumentScan = {}, onTakePhoto = {}, onCreateFolder = {},
          onImportMultiPdf = { opened = true })
      }
    }
    rule.onNode(hasSetTextAction()).performTextInput("複数pdf")
    rule.onNodeWithText("複数PDF一括").tapInDialog()
    assertTrue(opened)
  }

  @Test fun longTitleDoesNotPushEditingOrMenuOffScreen() {
    var menu = false
    var undo = false
    rule.setContent {
      MyNoteTheme {
        EditorTopBar("講義の非常に長いタイトル".repeat(8), NotebookMode.PAGED, true, 0, 89, true, true, false, true,
          onBack = {}, onUndo = { undo = true }, onRedo = {}, onPrevPage = {}, onNextPage = {},
          onOpenPageOverview = {}, onAddPage = {}, onInsertPageBefore = {}, onInsertPageGrid = {},
          onToggleFoldCompare = {}, onOpenInsert = {}, onOpenExport = {}, onEnterReadingMode = {},
          onSearch = {}, onFocus = {}, onStopRecord = {}, paperStylePresets = emptyList(),
          onInsertPaperPreset = {}, onOpenMoreMenu = { menu = true })
      }
    }
    rule.onNodeWithContentDescription("元に戻す").assertIsDisplayed().performClick()
    rule.onNodeWithContentDescription("機能と設定").assertIsDisplayed().performClick()
    assertTrue(menu && undo)
    rule.onNodeWithText("1 / 89  ▾").performClick()
    rule.onNodeWithText("前のページ").assertIsNotEnabled()
    rule.onNodeWithText("ページ一覧・並び替え").assertIsDisplayed()
  }

  @Test fun readerRejectsBadPageThenJumpsToLastPage() {
    var target = -1
    rule.setContent { MyNoteTheme { ReadingPageBar(0, 318, { target = it }) } }
    rule.onNodeWithContentDescription("前のページ").assertIsNotEnabled()
    rule.onNodeWithText("1 / 318  ▾").performClick()
    rule.onNode(hasSetTextAction()).performTextInput("319")
    rule.onNodeWithText("移動").assertIsNotEnabled()
    rule.onNode(hasSetTextAction()).performTextReplacement("318")
    rule.onNodeWithText("移動").performClick()
    assertEquals(317, target)
  }

  @Test fun searchDoesNotDeleteWithoutConfirmation() {
    var calls = 0
    rule.setContent {
      MyNoteTheme {
        InNoteSearchSheet(results = listOf(InNoteSearchHit(0, "付箋", "語句")), onSearch = {},
          onReplaceAll = { _, _, _ -> calls++ }, onJumpToPage = {}, onDismiss = {})
      }
    }
    rule.onNodeWithText("置換内容を確認").assertDoesNotExist()
    rule.onNode(hasSetTextAction()).performTextInput("語句")
    rule.onNodeWithText("置換").tapInDialog()
    rule.onNodeWithText("置換内容を確認").performScrollTo().tapInDialog()
    rule.onNodeWithText("キャンセル").performClick()
    assertEquals(0, calls)
    rule.onNodeWithText("置換内容を確認").performScrollTo().tapInDialog()
    rule.onNodeWithText("文字を削除").performClick()
    assertEquals(1, calls)
  }

  @Test fun optionSummaryPersistsWhenCollapsedAndErrorsRevealFields() {
    val error = androidx.compose.runtime.mutableStateOf<String?>(null)
    rule.setContent {
      MyNoteTheme {
        androidx.compose.foundation.layout.Column {
          OptionSection("ロック", "PIN設定済み", error.value) { androidx.compose.material3.Text("現在のPIN") }
        }
      }
    }
    rule.onNodeWithText("現在のPIN").assertDoesNotExist()
    rule.onNodeWithText("ロック").performClick()
    rule.onNodeWithText("現在のPIN").assertIsDisplayed()
    rule.onNodeWithText("ロック").performClick()
    rule.onNodeWithText("PIN設定済み").assertIsDisplayed()
    rule.runOnIdle { error.value = "入力を確認してください" }
    rule.onNodeWithText("入力を確認してください").assertIsDisplayed()
    rule.onNodeWithText("現在のPIN").assertIsDisplayed()
  }

  @Test fun studyDashboardExplainsEmptyReviewAndStartsDueSession() {
    val due = androidx.compose.runtime.mutableStateOf(0)
    var started = false
    rule.setContent {
      MyNoteTheme {
        StudyDashboardSheet(emptyList(), 1, dueCount = due.value, onReview = { started = true }, onDismiss = {})
      }
    }
    rule.onNodeWithText("今日の復習はありません", substring = true).assertIsDisplayed()
    rule.runOnIdle { due.value = 3 }
    rule.onNodeWithText("復習を始める　3件").tapInDialog()
    assertTrue(started)
  }

  @Test fun tapHomeCreateThenChoosePaperOnPhone() {
    var opened = false
    rule.setContent {
      MyNoteTheme {
        val sheet = remember { mutableStateOf(false) }
        androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.fillMaxSize(),
          contentAlignment = androidx.compose.ui.Alignment.BottomCenter) {
          HomeActionBar(true, 0, {}, {}, { sheet.value = true }, {})
          if (sheet.value) QuickCreateTileSheet(onDismiss = { sheet.value = false },
            onQuickCanvas = {}, onQuickText = { opened = true }, onQuickAudio = {}, onImportPdf = {},
            onDocumentScan = {}, onTakePhoto = {}, onCreateFolder = {})
        }
      }
    }
    rule.onNodeWithText("作成").performClick()
    rule.mainClock.advanceTimeBy(1000)
    rule.onNodeWithText("用紙・表紙を選ぶ").assertIsDisplayed().performTouchInput { click() }
    rule.waitForIdle()
    assertTrue(opened)
  }

  @Test fun searchSnippetShowsLateMatchInTranscript() {
    val excerpt = matchingExcerpt("前".repeat(500) + "MyNote" + "後".repeat(500), "mynote")!!
    assertTrue(excerpt.contains("MyNote"))
    assertTrue(excerpt.startsWith("…") && excerpt.endsWith("…"))
    assertNull(matchingExcerpt("講義", "数学"))
  }
}
