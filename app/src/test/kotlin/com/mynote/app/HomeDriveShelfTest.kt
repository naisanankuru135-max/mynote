package com.mynote.app

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.mynote.app.data.FileNotebookRepository
import androidx.compose.runtime.collectAsState
import com.mynote.app.ui.home.NotebookListViewModel
import org.junit.rules.TemporaryFolder
import kotlinx.coroutines.runBlocking
import com.mynote.app.ui.home.pdfImportSummary
import com.mynote.app.data.NotebookFolder
import com.mynote.app.data.NotebookMeta
import com.mynote.app.data.NotebookSortOrder
import com.mynote.app.ui.home.DriveHomeShelfContent
import com.mynote.app.ui.home.NotebookFilter
import com.mynote.app.ui.home.NotebookListUiState
import com.mynote.app.ui.home.buildFolderBreadcrumb
import com.mynote.app.ui.home.computeHomeShelfSnapshot
import com.mynote.app.ui.theme.MyNoteTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w800dp-h1280dp-xhdpi")
class HomeDriveShelfTest {

  @get:Rule
  val composeTestRule = createComposeRule()

  private val lectureFolder = NotebookFolder(id = "f-lec", name = "講義", sortOrder = 0)
  private val mathFolder = NotebookFolder(id = "f-math", name = "数学", parentId = "f-lec", sortOrder = 1)
  private val archiveFolder = NotebookFolder(id = "f-arc", name = "アーカイブ", sortOrder = 2)
  private val onlySubParent = NotebookFolder(id = "f-parent", name = "学期", sortOrder = 3)
  private val onlySubChild = NotebookFolder(id = "f-child", name = "物理", parentId = "f-parent", sortOrder = 4)

  private val unfiledNote = NotebookMeta(
    id = "nb-root",
    title = "未分類ノート",
    folderId = null,
    isPinned = false,
    tags = listOf("日常"),
    updatedAtMs = 3000L,
  )
  private val lectureNote = NotebookMeta(
    id = "nb-lec",
    title = "講義ノート",
    folderId = "f-lec",
    isPinned = true,
    tags = listOf("重要"),
    updatedAtMs = 2000L,
  )
  private val mathNote = NotebookMeta(
    id = "nb-math",
    title = "数学ノート",
    folderId = "f-math",
    isPinned = false,
    tags = listOf("重要"),
    updatedAtMs = 1000L,
  )
  private val trashedNote = NotebookMeta(
    id = "nb-trash",
    title = "ゴミ箱ノート",
    folderId = "f-lec",
    deletedAtMs = 5000L,
    updatedAtMs = 500L,
  )

  private val sampleFolders = listOf(lectureFolder, mathFolder, archiveFolder, onlySubParent, onlySubChild)
  private val sampleActiveNotes = listOf(unfiledNote, lectureNote, mathNote)
  private val sampleTrashedNotes = listOf(trashedNote)

  @Test
  fun hierarchySnapshot_rootShowsOnlyRootFoldersAndUnfiledNotebooks() {
    val snap = computeHomeShelfSnapshot(
      active = sampleActiveNotes,
      trashed = sampleTrashedNotes,
      folders = listOf(lectureFolder, mathFolder),
      filter = NotebookFilter.ALL,
      query = "",
      selectedFolderId = null,
      selectedTag = null,
      sortOrder = NotebookSortOrder.UPDATED_DESC,
    )

    assertTrue(snap.isHierarchyMode)
    assertEquals(listOf("f-lec"), snap.visibleFolders.map { it.id })
    assertEquals(listOf("nb-root"), snap.notebooks.map { it.id })
    assertEquals(mapOf("f-lec" to 1, "f-math" to 1), snap.folderNotebookCounts)
    assertEquals(mapOf("f-lec" to 1), snap.folderSubfolderCounts)
  }

  @Test
  fun hierarchySnapshot_insideFolderShowsDirectSubfoldersAndDirectNotebooks() {
    val snapLecture = computeHomeShelfSnapshot(
      active = sampleActiveNotes,
      trashed = sampleTrashedNotes,
      folders = listOf(lectureFolder, mathFolder),
      filter = NotebookFilter.ALL,
      query = "",
      selectedFolderId = "f-lec",
      selectedTag = null,
      sortOrder = NotebookSortOrder.UPDATED_DESC,
    )

    assertTrue(snapLecture.isHierarchyMode)
    assertEquals(listOf("f-math"), snapLecture.visibleFolders.map { it.id })
    assertEquals(listOf("nb-lec"), snapLecture.notebooks.map { it.id })

    val snapSubfolderOnly = computeHomeShelfSnapshot(
      active = sampleActiveNotes,
      trashed = sampleTrashedNotes,
      folders = listOf(onlySubParent, onlySubChild),
      filter = NotebookFilter.ALL,
      query = "",
      selectedFolderId = "f-parent",
      selectedTag = null,
      sortOrder = NotebookSortOrder.UPDATED_DESC,
    )
    val uiState = NotebookListUiState(
      notebooks = snapSubfolderOnly.notebooks,
      visibleFolders = snapSubfolderOnly.visibleFolders,
    )
    assertEquals(1, snapSubfolderOnly.visibleFolders.size)
    assertTrue(snapSubfolderOnly.notebooks.isEmpty())
    assertFalse(uiState.isCurrentShelfEmpty)
  }

  @Test
  fun hierarchySnapshot_searchPinnedTagAndTrash_flattenAllHierarchiesAndHideFolders() {
    val byQuery = computeHomeShelfSnapshot(
      active = sampleActiveNotes,
      trashed = sampleTrashedNotes,
      folders = listOf(lectureFolder, mathFolder),
      filter = NotebookFilter.ALL,
      query = "ノート",
      selectedFolderId = "f-lec",
      selectedTag = null,
      sortOrder = NotebookSortOrder.UPDATED_DESC,
    )
    assertFalse(byQuery.isHierarchyMode)
    assertTrue(byQuery.visibleFolders.isEmpty())
    assertEquals(setOf("nb-root", "nb-lec", "nb-math"), byQuery.notebooks.map { it.id }.toSet())

    val byPinned = computeHomeShelfSnapshot(
      active = sampleActiveNotes,
      trashed = sampleTrashedNotes,
      folders = listOf(lectureFolder, mathFolder),
      filter = NotebookFilter.PINNED,
      query = "",
      selectedFolderId = null,
      selectedTag = null,
      sortOrder = NotebookSortOrder.UPDATED_DESC,
    )
    assertFalse(byPinned.isHierarchyMode)
    assertTrue(byPinned.visibleFolders.isEmpty())
    assertEquals(listOf("nb-lec"), byPinned.notebooks.map { it.id })

    val byTag = computeHomeShelfSnapshot(
      active = sampleActiveNotes,
      trashed = sampleTrashedNotes,
      folders = listOf(lectureFolder, mathFolder),
      filter = NotebookFilter.ALL,
      query = "",
      selectedFolderId = null,
      selectedTag = "重要",
      sortOrder = NotebookSortOrder.UPDATED_DESC,
    )
    assertFalse(byTag.isHierarchyMode)
    assertTrue(byTag.visibleFolders.isEmpty())
    assertEquals(setOf("nb-lec", "nb-math"), byTag.notebooks.map { it.id }.toSet())

    val byTrash = computeHomeShelfSnapshot(
      active = sampleActiveNotes,
      trashed = sampleTrashedNotes,
      folders = listOf(lectureFolder, mathFolder),
      filter = NotebookFilter.TRASH,
      query = "",
      selectedFolderId = "f-lec",
      selectedTag = null,
      sortOrder = NotebookSortOrder.UPDATED_DESC,
    )
    assertFalse(byTrash.isHierarchyMode)
    assertTrue(byTrash.visibleFolders.isEmpty())
    assertEquals(listOf("nb-trash"), byTrash.notebooks.map { it.id })
  }

  @Test
  fun buildFolderBreadcrumb_returnsRootToLeafOrder_andBreaksCycles() {
    val chain = buildFolderBreadcrumb("f-math", listOf(lectureFolder, mathFolder))
    assertEquals(listOf("講義", "数学"), chain.map { it.name })

    val cycA = NotebookFolder(id = "a", name = "A", parentId = "b")
    val cycB = NotebookFolder(id = "b", name = "B", parentId = "a")
    val cyclicChain = buildFolderBreadcrumb("b", listOf(cycA, cycB))
    assertEquals(listOf("a", "b"), cyclicChain.map { it.id })
  }

  @Test
  fun driveShelfUi_gridMode_navigateDownFoldersAndBackViaBreadcrumb() {
    val folders = listOf(lectureFolder, mathFolder)
    composeTestRule.setContent {
      var selectedFolderId by remember { mutableStateOf<String?>(null) }
      val snap = computeHomeShelfSnapshot(
        active = sampleActiveNotes,
        trashed = emptyList(),
        folders = folders,
        filter = NotebookFilter.ALL,
        query = "",
        selectedFolderId = selectedFolderId,
        selectedTag = null,
        sortOrder = NotebookSortOrder.UPDATED_DESC,
      )
      MyNoteTheme {
        Box(modifier = Modifier.fillMaxSize().testTag("home_root")) {
          DriveHomeShelfContent(
            visibleFolders = snap.visibleFolders,
            allFolders = snap.sortedFolders,
            notebooks = snap.notebooks,
            folderNotebookCounts = snap.folderNotebookCounts,
            folderSubfolderCounts = snap.folderSubfolderCounts,
            selectedFolderId = snap.effectiveFolderId,
            isHierarchyMode = snap.isHierarchyMode,
            isListView = false,
            onSelectFolder = { selectedFolderId = it },
            onOpenFolder = { selectedFolderId = it.id },
          )
        }
      }
    }

    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("folder_card_f-lec").assertIsDisplayed()
    composeTestRule.onNodeWithText("未分類ノート").assertIsDisplayed()
    composeTestRule.onNodeWithTag("drive_breadcrumb_bar").assertDoesNotExist()
    assertTrue(composeTestRule.onAllNodesWithText("講義ノート").fetchSemanticsNodes().isEmpty())

    // Open root folder "講義"
    composeTestRule.onNodeWithTag("folder_card_f-lec").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("drive_breadcrumb_bar").assertIsDisplayed()
    composeTestRule.onNodeWithTag("breadcrumb_root").assertIsDisplayed()
    composeTestRule.onNodeWithTag("breadcrumb_folder_f-lec").assertIsDisplayed()
    composeTestRule.onNodeWithTag("folder_card_f-math").assertIsDisplayed()
    composeTestRule.onNodeWithText("講義ノート").assertIsDisplayed()
    assertTrue(composeTestRule.onAllNodesWithText("未分類ノート").fetchSemanticsNodes().isEmpty())

    // Drill down into child folder "数学"
    composeTestRule.onNodeWithTag("folder_card_f-math").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("breadcrumb_folder_f-math").assertIsDisplayed()
    composeTestRule.onNodeWithText("数学ノート").assertIsDisplayed()

    // Jump back to root via breadcrumb
    composeTestRule.onNodeWithTag("breadcrumb_root").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("folder_card_f-lec").assertIsDisplayed()
    composeTestRule.onNodeWithText("未分類ノート").assertIsDisplayed()
    composeTestRule.onNodeWithTag("drive_breadcrumb_bar").assertDoesNotExist()
  }

  @Test
  fun driveShelfUi_subfolderOnlyFolder_doesNotShowEmptyShelf() {
    val folders = listOf(onlySubParent, onlySubChild)
    composeTestRule.setContent {
      var selectedFolderId by remember { mutableStateOf<String?>("f-parent") }
      val snap = computeHomeShelfSnapshot(
        active = sampleActiveNotes,
        trashed = emptyList(),
        folders = folders,
        filter = NotebookFilter.ALL,
        query = "",
        selectedFolderId = selectedFolderId,
        selectedTag = null,
        sortOrder = NotebookSortOrder.UPDATED_DESC,
      )
      MyNoteTheme {
        Box(modifier = Modifier.fillMaxSize()) {
          DriveHomeShelfContent(
            visibleFolders = snap.visibleFolders,
            allFolders = snap.sortedFolders,
            notebooks = snap.notebooks,
            folderNotebookCounts = snap.folderNotebookCounts,
            folderSubfolderCounts = snap.folderSubfolderCounts,
            selectedFolderId = snap.effectiveFolderId,
            isHierarchyMode = snap.isHierarchyMode,
            isListView = false,
            onSelectFolder = { selectedFolderId = it },
            onOpenFolder = { selectedFolderId = it.id },
          )
        }
      }
    }

    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("folder_card_f-child").assertIsDisplayed()
    assertTrue(composeTestRule.onAllNodesWithText("「学期」フォルダは空です").fetchSemanticsNodes().isEmpty())
  }

  @Test
  fun driveShelfUi_listMode_rendersUnifiedRowsAndFolderMenuActions() {
    var renamedId: String? = null
    var lockToggledId: String? = null
    var movedId: String? = null
    var movedUpFlag: Boolean? = null
    var deletedId: String? = null

    val snap = computeHomeShelfSnapshot(
      active = listOf(unfiledNote, lectureNote),
      trashed = emptyList(),
      folders = listOf(lectureFolder, mathFolder),
      filter = NotebookFilter.ALL,
      query = "",
      selectedFolderId = null,
      selectedTag = null,
      sortOrder = NotebookSortOrder.UPDATED_DESC,
    )

    composeTestRule.setContent {
      MyNoteTheme {
        Box(modifier = Modifier.fillMaxSize()) {
          DriveHomeShelfContent(
            visibleFolders = snap.visibleFolders,
            allFolders = snap.sortedFolders,
            notebooks = snap.notebooks,
            folderNotebookCounts = snap.folderNotebookCounts,
            folderSubfolderCounts = snap.folderSubfolderCounts,
            selectedFolderId = snap.effectiveFolderId,
            isHierarchyMode = snap.isHierarchyMode,
            isListView = true,
            onRenameFolder = { renamedId = it.id },
            onToggleFolderLock = { lockToggledId = it },
            onMoveFolderOrder = { id, up ->
              movedId = id
              movedUpFlag = up
            },
            onDeleteFolder = { deletedId = it.id },
          )
        }
      }
    }

    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("folder_row_f-lec").assertIsDisplayed()
    composeTestRule.onNodeWithTag("notebook_row_nb-root").assertIsDisplayed()

    composeTestRule.onNodeWithTag("folder_menu_f-lec").performClick()
    composeTestRule.onNodeWithText("名前を変更").performClick()
    assertEquals("f-lec", renamedId)

    composeTestRule.onNodeWithTag("folder_menu_f-lec").performClick()
    composeTestRule.onNodeWithText("フォルダをロック").performClick()
    assertEquals("f-lec", lockToggledId)

    composeTestRule.onNodeWithTag("folder_menu_f-lec").performClick()
    composeTestRule.onNodeWithText("前へ移動").performClick()
    assertEquals("f-lec", movedId)
    assertEquals(true, movedUpFlag)

    composeTestRule.onNodeWithTag("folder_menu_f-lec").performClick()
    composeTestRule.onNodeWithText("フォルダを削除").performClick()
    assertEquals("f-lec", deletedId)
  }

  @Test
  fun mixedWidthTermsMatchAcrossTitlesAndTags() {
    val note = NotebookMeta(title = "数学Ａ", tags = listOf("Exam/中間"))
    fun results(query: String) = computeHomeShelfSnapshot(
      active = listOf(note), trashed = emptyList(), folders = emptyList(),
      filter = NotebookFilter.ALL, query = query, selectedFolderId = null,
      selectedTag = null, sortOrder = NotebookSortOrder.UPDATED_DESC,
    ).notebooks
    assertEquals(listOf(note), results(" ＥＸＡＭ　数学a  "))
    assertTrue(results("数学 期末").isEmpty())
  }

  @Test
  fun pdfSummaryDistinguishesPartialAndTotalFailure() {
    assertTrue(pdfImportSummary(2, 3).contains("残り1冊"))
    assertTrue(pdfImportSummary(0, 1).contains("パスワード"))
    assertEquals("PDFを2冊読み込みました", pdfImportSummary(2, 2))
  }

  @Composable
  private fun shelf(
    notes: List<NotebookMeta> = emptyList(),
    filtered: Boolean = false,
    searching: Boolean = false,
    trash: Boolean = false,
    failed: Boolean = false,
    onRetry: () -> Unit = {},
    onWrite: () -> Unit = {},
    onReset: () -> Unit = {},
    onOpen: (NotebookMeta) -> Unit = {},
  ) {
    MyNoteTheme {
      DriveHomeShelfContent(
        visibleFolders = emptyList(), allFolders = emptyList(), notebooks = notes,
        folderNotebookCounts = emptyMap(), folderSubfolderCounts = emptyMap(),
        selectedFolderId = null, isHierarchyMode = !filtered && !trash, isListView = true,
        loadFailed = failed, onRetry = onRetry,
        homeNotes = notes.takeIf { it.isNotEmpty() && !filtered && !trash && !searching }, filtered = filtered, searching = searching, isTrash = trash,
        onQuickCreatePaged = onWrite, onResetFilters = onReset, onOpenNotebookClick = onOpen,
      )
    }
  }

  @Test
  @Config(qualifiers = "w320dp-h480dp-mdpi")
  fun smallPhoneEmptyShelfHasOneTapWritingAndReachableFolderCreation() {
    var writes = 0
    composeTestRule.setContent { shelf(onWrite = { writes++ }) }
    composeTestRule.onNodeWithText("すぐ書く").assertIsDisplayed().performClick()
    assertEquals(1, writes)
    composeTestRule.onNodeWithText("フォルダを作成").performScrollTo().assertIsDisplayed()
  }

  @Test
  fun emptySearchOffersResetInsteadOfCreatingUnrelatedNotebook() {
    var reset = false
    composeTestRule.setContent { shelf(filtered = true, onReset = { reset = true }) }
    composeTestRule.onNodeWithText("すぐ書く").assertDoesNotExist()
    composeTestRule.onNodeWithText("すべてのノートに戻る").performClick()
    assertTrue(reset)
  }

  @Test
  fun searchInProgressDoesNotAnnounceNoMatches() {
    composeTestRule.setContent { shelf(filtered = true, searching = true) }
    composeTestRule.onNodeWithText("本文を検索中…").assertIsDisplayed()
    composeTestRule.onNodeWithText("条件に合うノートがありません").assertDoesNotExist()
  }

  @Test
  fun emptyTrashCanReturnToLibrary() {
    var reset = false
    composeTestRule.setContent { shelf(trash = true, onReset = { reset = true }) }
    composeTestRule.onNodeWithText("ノート一覧に戻る").performClick()
    assertTrue(reset)
  }

  @Test
  fun continueSkipsLockedAndUsesLatestVisibleNote() {
    val notes = listOf(
      NotebookMeta(title = "新しい", updatedAtMs = 2),
      NotebookMeta(title = "ロック", updatedAtMs = 3, isLocked = true),
      NotebookMeta(title = "以前", updatedAtMs = 1),
    )
    var opened: String? = null
    composeTestRule.setContent { shelf(notes, onOpen = { opened = it.id }) }
    composeTestRule.onNodeWithTag("continue_note").performClick()
    assertEquals(notes.first().id, opened)
  }

  @Test
  fun loadErrorOffersRetryInsteadOfEmptyShelf() {
    var retried = false
    composeTestRule.setContent { shelf(failed = true, onRetry = { retried = true }) }
    composeTestRule.onNodeWithText("すぐ書く").assertDoesNotExist()
    composeTestRule.onNodeWithText("再読み込み").performClick()
    assertTrue(retried)
  }

  @Test
  fun filteredResultsNeverPromoteRecentNotes() {
    composeTestRule.setContent { shelf(notes = sampleActiveNotes, filtered = true) }
    composeTestRule.onNodeWithTag("continue_note").assertDoesNotExist()
  }

  @get:Rule
  val temporaryFolder = TemporaryFolder()

  @Test
  @Config(qualifiers = "w360dp-h640dp-mdpi")
  fun loadedHomeOpensNewPageFromPhoneFab() {
    val repository = FileNotebookRepository(temporaryFolder.newFolder())
    lateinit var model: NotebookListViewModel
    var opened by mutableStateOf<String?>(null)
    composeTestRule.runOnIdle { model = NotebookListViewModel(repository) }
    composeTestRule.setContent {
      val state by model.uiState.collectAsState()
      if (!state.isLoading) {
        MyNoteTheme {
          com.mynote.app.ui.home.NotebookListScreen(
            repository = repository, viewModel = model, onOpenNotebook = { opened = it },
          )
        }
      }
    }
    fun awaitHome(test: () -> Boolean) {
      composeTestRule.waitUntil(12000) {
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
        check(!model.uiState.value.shelfLoadFailed)
        test()
      }
    }
    awaitHome { !model.uiState.value.isLoading }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithText("すぐ書く").assertDoesNotExist()
    composeTestRule.onNodeWithText("PDF読込").assertDoesNotExist()
    val fab = composeTestRule.onNodeWithContentDescription("作成").assertIsDisplayed()
    val bounds = fab.fetchSemanticsNode().boundsInRoot
    val screen = composeTestRule.onRoot().fetchSemanticsNode().boundsInRoot
    check(bounds.center.x > screen.center.x && bounds.center.y > screen.center.y)
    fab.performClick()
    composeTestRule.onNodeWithText("方眼にすぐ書く").assertIsDisplayed().performClick()
    awaitHome { opened != null }
    val saved = runBlocking { repository.loadNotebookDocument(requireNotNull(opened)) }
    assertTrue(requireNotNull(saved).pages.isNotEmpty())
  }

  @Test
  @Config(qualifiers = "w360dp-h640dp-mdpi")
  fun viewModelWritesRealNoteAndUndoesTrash() {
    val repository = FileNotebookRepository(temporaryFolder.newFolder())
    lateinit var model: NotebookListViewModel
    var opened by mutableStateOf<String?>(null)
    composeTestRule.runOnIdle { model = NotebookListViewModel(repository) }
    composeTestRule.setContent {
      val state by model.uiState.collectAsState()
      androidx.compose.material3.Text(state.notebooks.size.toString())
    }
    fun waitForHome(condition: () -> Boolean) {
      composeTestRule.waitUntil(10000) {
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
        check(!model.uiState.value.shelfLoadFailed) { "Shelf initialization failed" }
        condition()
      }
    }
    waitForHome { !model.uiState.value.isLoading }
    composeTestRule.runOnIdle { model.quickWrite { opened = it } }
    waitForHome { opened != null }
    val id = requireNotNull(opened)
    val document = runBlocking { repository.loadNotebookDocument(id) }
    assertTrue(requireNotNull(document).meta.title.startsWith("メモ "))
    assertTrue(document.pages.isNotEmpty())
    composeTestRule.runOnIdle { model.moveToTrash(id) }
    waitForHome { model.uiState.value.undoTrashIds == listOf(id) && model.uiState.value.notebooks.none { it.id == id } }
    composeTestRule.runOnIdle { model.finishTrashNotice(model.uiState.value.undoTrashIds, undo = true) }
    waitForHome {
      model.uiState.value.undoTrashIds.isEmpty() && model.uiState.value.notebooks.any { it.id == id }
    }
    assertEquals(document.pages, runBlocking { repository.loadNotebookDocument(id) }?.pages)
  }
}
