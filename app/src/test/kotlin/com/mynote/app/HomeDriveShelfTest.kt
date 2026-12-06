package com.mynote.app

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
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
}
