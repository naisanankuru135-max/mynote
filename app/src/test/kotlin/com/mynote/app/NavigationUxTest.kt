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

  @Test fun backupSheetUsesFilePickersWithoutAccountSetup() {
    var action = ""
    rule.setContent { MyNoteTheme {
      BackupSheet(NotebookListUiState(), onDismiss = {}, onShareAllToDrive = { action = "share" },
        onSaveBundleSaf = { action = "save" }, onImportFromPicker = { action = "restore" },
        onImportPdfFromPicker = { action = "pdf" }, onSetupSafAutoBackup = { action = "auto" })
    } }
    rule.onNodeWithText("Googleドライブと連携").assertDoesNotExist()
    for ((label, expected) in listOf("一括保存先を選択" to "save", "ZIPから復元" to "restore",
        "PDFファイルを選んで読み込む" to "pdf", "全冊のZIPをDriveアプリに共有" to "share")) {
      rule.onNodeWithText(label).performScrollTo().assertIsDisplayed().assertIsEnabled()
        .performClick()
      rule.runOnIdle { assertEquals(expected, action) }
    }
  }

  @Test fun singleFileSetupAndRecoveryAreReachableWithoutSigningIn() {
    val sync = com.mynote.app.data.SingleFileSync
    val saved = sync.status.value
    try {
      sync.status.value = com.mynote.app.data.VaultStatus()
      rule.setContent { MyNoteTheme { FileSyncDialog(com.mynote.app.data.FileNotebookRepository.getInstance(androidx.compose.ui.platform.LocalContext.current.applicationContext),{}) {} } }
      rule.onNodeWithText("同期フォルダを選ぶ").performScrollTo().assertIsDisplayed()
      rule.onNodeWithText("同じWi-Fiで2台をつなぐ").performScrollTo().tapInDialog()
      rule.onNodeWithText("この端末を親にする").performScrollTo().assertIsDisplayed()
      rule.onNodeWithText("子として接続し、全冊を統合").performScrollTo().assertIsNotEnabled()
      rule.onNodeWithText("WebDAVで自動同期").performScrollTo().tapInDialog()
      rule.onNodeWithText("診断して同期を開始").performScrollTo().assertIsNotEnabled()
      rule.onNodeWithText("同期ファイルを新規作成").performScrollTo().assertIsDisplayed()
      rule.onNodeWithText("既存の同期ファイルを開く").performScrollTo().assertIsDisplayed()
      rule.onNodeWithText("Wi-Fi接続時のみ").performScrollTo().assertIsDisplayed()
      rule.onNodeWithText("連携する").assertDoesNotExist()
      rule.runOnIdle {
        sync.status.value = com.mynote.app.data.VaultStatus(name = "sample.mynote",format = 1,failed = true,offerStream = true,message = "要確認")
      }
      rule.onNodeWithText("フォルダ同期に移行").performScrollTo().tapInDialog()
      rule.onNodeWithText("移行先を選ぶ").assertExists()
      rule.onNodeWithText("キャンセル").performClick()
      rule.onNodeWithText("互換モードで再試行").performScrollTo().tapInDialog()
      rule.onNodeWithText("互換モードを使いますか？").assertExists()
      rule.onNodeWithText("キャンセル").performClick()
      rule.runOnIdle { assertEquals(false,sync.status.value.stream) }
      rule.onNodeWithText("再試行").performScrollTo().assertIsDisplayed()
      rule.onNodeWithText("新形式のコピーを作成").performScrollTo().assertIsDisplayed()
      rule.runOnIdle { sync.status.value = sync.status.value.copy(format = 2) }
      rule.onNodeWithText("新形式のコピーを作成").assertDoesNotExist()
      rule.onNodeWithText("過去の版から復元").performScrollTo().assertIsDisplayed()
      rule.onNodeWithText("この端末の同期を解除").performScrollTo().tapInDialog()
      rule.onNodeWithText("戻る").performClick()
      rule.onNodeWithText("sample.mynote").assertExists()
      rule.runOnIdle {
        sync.status.value = com.mynote.app.data.VaultStatus(name="Sample",kind="folder",
          storage=com.mynote.app.data.StorageUsage(count=100,bytes=1048576,groups=3,pending=1))
      }
      rule.onNodeWithText("同期ストレージを管理").performScrollTo().tapInDialog()
      rule.onNodeWithText("統合済み 3 組　整理待ち 1 組").performScrollTo().assertIsDisplayed()
      rule.onNodeWithText("今すぐ同期して整理").performScrollTo().assertIsDisplayed()
      rule.onNodeWithText("同期ストレージを閉じる").performScrollTo().tapInDialog()
      rule.onNodeWithText("今すぐ同期して整理").assertDoesNotExist()
    } finally { sync.status.value = saved }
  }

  @Test fun dockShowsThreeDestinationsOnSmallPhone() {
    val taps = mutableListOf<ShelfTab>()
    rule.setContent { MyNoteTheme { ShelfNavigation(ShelfTab.HOME, 12) { taps.add(it) } } }
    listOf("ホーム", "ライブラリ", "学習").forEach {
      rule.onNodeWithText(it).assertIsDisplayed().performClick()
    }
    assertEquals(ShelfTab.entries.toList(), taps)
  }

  @Test fun homeRespectsReadingOrderAndPrivateFolders() {
    val hidden = com.mynote.app.data.NotebookFolder(name = "非公開", isLocked = true)
    val child = hidden.copy(id = "child", parentId = hidden.id, isLocked = false)
    fun book(id: String) = com.mynote.app.data.NotebookMeta(id = id, title = id, updatedAtMs = 200)
    val notes = listOf(book("old"), book("reading").copy(updatedAtMs = 1),
      book("private").copy(folderId = child.id), book("deleted").copy(deletedAtMs = 1),
      book("broken").copy(folderId = "missing"), book("locked").copy(isLocked = true))
    assertEquals(listOf("reading","old"), homeOrder(notes, listOf(hidden, child), mapOf("reading" to 50L)).map { it.id })
    assertEquals("12分前", since(720000))
    assertEquals("たった今", since(-100))
  }

  @Test fun recentOnlyShelfStillShowsTheOnlyBook() {
    val note = com.mynote.app.data.NotebookMeta(title = "微分積分", pageIds = listOf("first"))
    rule.setContent {
      MyNoteTheme {
        NotebookHome(listOf(note), emptyList(), listOf("最近使ったノート"), {}, {}, {}, {}, { null }, { null }, null)
      }
    }
    rule.onNodeWithTag("continue_note").assertDoesNotExist()
    rule.onNodeWithContentDescription("微分積分をお気に入りに追加").assertIsDisplayed()
  }

  @Test fun oneBookHasProgressAndCanBeStarredWithoutOpening() {
    val note = com.mynote.app.data.NotebookMeta(title = "微分積分", pageIds = List(84) { it.toString() },
      lastViewedPageIndex = 31)
    var opened = false
    val pinned = mutableStateOf(false)
    rule.setContent {
      MyNoteTheme {
        NotebookHome(listOf(note.copy(isPinned = pinned.value)), emptyList(), shelfSections, { opened = true },
          { pinned.value = !it.isPinned }, {}, {}, { null }, { null }, null)
      }
    }
    rule.onNodeWithText("32 / 84").assertIsDisplayed()
    rule.onNodeWithText("お気に入り").assertIsDisplayed()
    rule.onNodeWithText("最近使ったノート").assertDoesNotExist()
    val star = rule.onNodeWithContentDescription("微分積分をお気に入りに追加")
    val title = rule.onAllNodesWithText(note.title, useUnmergedTree = true).onLast()
    assertTrue(title.fetchSemanticsNode().boundsInRoot.right <= star.fetchSemanticsNode().boundsInRoot.left)
    star.performTouchInput { click() }
    rule.onAllNodesWithContentDescription("微分積分をお気に入りから外す").onFirst().assertIsDisplayed()
    assertTrue(pinned.value)
    assertFalse(opened)
    rule.onNodeWithTag("continue_note").performClick()
    assertTrue(opened)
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

  @Test fun clearingSelectionCannotReplaceEveryHit() {
    var changed: Set<String>? = null
    rule.setContent {
      MyNoteTheme {
        InNoteSearchSheet(results = listOf(InNoteSearchHit(0, "付箋", "語句", target = "a"),
          InNoteSearchHit(1, "表", "語句", target = "b")), onSearch = {},
          onReplaceAll = { _, _, _ -> fail("must not replace all") },
          onReplaceTargets = { _, _, _, keys -> changed = keys }, onJumpToPage = {}, onDismiss = {})
      }
    }
    rule.onNode(hasSetTextAction()).performTextInput("語句")
    rule.onNodeWithText("置換").tapInDialog()
    rule.onNodeWithText("選択を解除（2 件）").performScrollTo().tapInDialog()
    rule.onNodeWithText("置換内容を確認").assertIsNotEnabled()
    rule.onAllNodes(isToggleable())[1].performClick()
    rule.onNodeWithText("置換内容を確認").performScrollTo().tapInDialog()
    rule.onNodeWithText("文字を削除").performClick()
    assertEquals(setOf("a"), changed)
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
          CreateNoteButton { sheet.value = true }
          if (sheet.value) QuickCreateTileSheet(onDismiss = { sheet.value = false },
            onQuickCanvas = {}, onQuickText = { opened = true }, onQuickAudio = {}, onImportPdf = {},
            onDocumentScan = {}, onTakePhoto = {}, onCreateFolder = {})
        }
      }
    }
    rule.onNodeWithContentDescription("作成").performClick()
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
