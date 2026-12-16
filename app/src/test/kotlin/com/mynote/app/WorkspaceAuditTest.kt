package com.mynote.app

import androidx.compose.material3.lightColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import com.mynote.app.data.*
import com.mynote.app.ui.editor.*
import com.mynote.app.ui.home.*
import com.mynote.app.ui.theme.*
import java.io.File
import java.util.UUID
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

class WorkspaceAuditTest {
  @Test fun railHidesOnlyAtItsOwnPositionAndRecovers() {
    val rail = WritingRail(12f)
    rail.move(Offset(930f,980f))
    rail.place(Rect(0f,900f,340f,990f))
    assertFalse(rail.covered)
    rail.place(Rect(700f,900f,1040f,990f))
    assertTrue(rail.covered)
    rail.move(Offset(800f,889f))
    assertTrue(rail.covered)
    rail.move(null)
    assertFalse(rail.covered)
    rail.clear()
    rail.move(Offset(800f,950f))
    assertFalse(rail.covered)
  }

  @Test fun presetAndCustomForegroundStayReadable() {
    assertEquals(0x77aaff, "#77aaFF".accentValue())
    assertNull("####33".accentValue())
    assertNull("ab123".accentValue())
    for (base in listOf(lightColorScheme(), darkColorScheme())) {
      assertEquals(base, base.withAccent(null))
      for (rgb in listOf(0,0xffffff,0xff00ff,0xffff00,0x553366)) {
        val scheme = base.withAccent(rgb)
        for ((a,b) in listOf(scheme.primary to scheme.onPrimary, scheme.primary to scheme.surface,
          scheme.primaryContainer to scheme.onPrimaryContainer)) {
          val x = a.luminance()
          val y = b.luminance()
          assertTrue((maxOf(x,y)+.05f)/(minOf(x,y)+.05f) >= 4.5f)
        }
      }
    }
  }

  @Test fun oldOrBrokenGroupOrderCannotLoseControls() {
    assertEquals(listOf("menu","pens","eraser","tools"), orderedGroups(listOf("menu","menu","stale")))
    assertEquals(toolGroups.keys.toList(), orderedGroups(emptyList()))
  }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w360dp-h720dp-mdpi")
class WorkspaceAuditUiTest {
  @get:Rule val rule = createComposeRule()

  @Test fun localInkSurvivesReopenWithoutRecoloringOtherBooks() {
    val app = RuntimeEnvironment.getApplication()
    val repo = FileNotebookRepository(File(app.cacheDir, "scope-${UUID.randomUUID()}"))
    fun book() = runBlocking { repo.createNotebook("学習", NotebookMode.PAGED, PaperTemplate.GRID, 0xff117777) }
    val first = book()
    val second = book()
    val main = org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper())
    fun visit(meta: NotebookMeta, use: (EditorViewModel) -> Unit) {
      val store = ViewModelStore()
      try {
        val vm = ViewModelProvider(store, EditorViewModel.Factory(app, repo, meta.id, isSystemDark = false))
          .get(EditorViewModel::class.java)
        rule.waitUntil(15000) { main.idle(); !vm.uiState.value.isLoading }
        assertNotNull(vm.uiState.value.meta)
        vm.selectPenSlot(0)
        use(vm)
      } finally { store.clear() }
    }
    val original = runBlocking { repo.loadPenBox().first() }
    visit(first) { vm ->
      vm.setFavoritePens(listOf(original.id), true)
      vm.updateSelectedPenSlot(PenToolType.HIGHLIGHTER, 0xffbbcc11, 17f, .4f)
      vm.flushPendingPersistence()
      rule.waitUntil(15000) { main.idle(); !vm.uiState.value.savingEdits }
    }
    visit(second) { assertEquals(original, it.uiState.value.currentSlot) }
    visit(first) {
      assertEquals(PenToolType.HIGHLIGHTER, it.uiState.value.currentSlot.toolType)
      assertEquals(17f, it.uiState.value.currentSlot.sizeDp, 0f)
      it.setFavoritePens(listOf(original.id), false)
      assertEquals(original, it.uiState.value.currentSlot)
    }
  }

  @Test fun draggingFolderBadgeChangesSiblingOrder() {
    val folders = listOf(NotebookFolder(id="a",name="数学"), NotebookFolder(id="b",name="英語"))
    var saved = emptyList<String>()
    rule.setContent {
      MyNoteTheme {
        DriveHomeShelfContent(folders, folders, emptyList(), emptyMap(), emptyMap(), null, true, true,
          onReorderFolders = { saved = it })
      }
    }
    val first = rule.onNodeWithTag("drag_folder_a", useUnmergedTree = true)
    val second = rule.onNodeWithTag("drag_folder_b", useUnmergedTree = true)
    val dy = second.fetchSemanticsNode().boundsInRoot.center.y - first.fetchSemanticsNode().boundsInRoot.center.y
    first.performTouchInput { swipe(center, center + Offset(0f,dy), 450) }
    assertEquals(listOf("b","a"),saved)
  }

  @Test fun longLibraryTitleAndButtonsHaveIndependentTouchTargets() {
    val note = NotebookMeta(id = "long", title = "数学Ⅱ・微分積分の練習問題".repeat(4))
    var opens = 0
    var pins = 0
    rule.setContent {
      MyNoteTheme {
        DriveHomeShelfContent(emptyList(), emptyList(), listOf(note), emptyMap(), emptyMap(), null, false, false,
          onOpenNotebookClick = { opens++ }, onTogglePin = { pins++ })
      }
    }
    rule.onNodeWithContentDescription("同期済み").assertDoesNotExist()
    val title = rule.onNodeWithText(note.title, useUnmergedTree = true)
    val star = rule.onNodeWithContentDescription("お気に入り")
    val menu = rule.onNodeWithContentDescription("メニュー")
    val bounds = title.fetchSemanticsNode().boundsInRoot
    val starBounds = star.fetchSemanticsNode().boundsInRoot
    assertTrue(bounds.right <= starBounds.left && starBounds.right <= menu.fetchSemanticsNode().boundsInRoot.left)
    star.performTouchInput { click() }
    assertEquals(1, pins)
    assertEquals(0, opens)
    title.performTouchInput { click() }
    assertEquals(1, opens)
    menu.performTouchInput { click() }
    rule.waitForIdle()
    assertEquals(1, opens)
    assertEquals(1, pins)
  }

  @Test fun libraryOffersCoverChangesAndHidesLockedFolderContents() {
    val folder = NotebookFolder(id = "private", name = "個人", isLocked = true)
    val note = NotebookMeta(id = "visible", title = "数学", coverStyle = CoverStyle.FIRST_PAGE_THUMBNAIL)
    val hidden = note.copy(id = "other", folderId = folder.id)
    val requests = mutableListOf<String>()
    var selected: String? = null
    rule.setContent {
      MyNoteTheme {
        DriveHomeShelfContent(emptyList(), listOf(folder), listOf(note, hidden), emptyMap(), emptyMap(), null, false, true,
          onLoadFirstPagePreview = { requests.add(it.id); null }, onChangeCover = { selected = it.id })
      }
    }
    rule.waitForIdle()
    assertEquals(listOf(note.id), requests)
    rule.onAllNodesWithContentDescription("メニュー")[0].performClick()
    rule.onNodeWithText("表紙を変更").performScrollTo().performClick()
    assertEquals(note.id, selected)
  }

  @Test fun groupOrderAppliesInMiniBar() {
    rule.setContent {
      MyNoteTheme {
        EditorToolBar(EditorTool.PEN, false, false, false, simple = true, mini = true,
          pens = penRail(defaultPenBox(), emptyList()), groupOrder = listOf("eraser","pens"), onSelectTool = {})
      }
    }
    val erase = rule.onNodeWithContentDescription("消去").fetchSemanticsNode().boundsInRoot
    val pen = rule.onNodeWithContentDescription("万年筆 黒", substring = true).fetchSemanticsNode().boundsInRoot
    assertTrue(erase.right <= pen.left)
    rule.onNodeWithText("万年筆").assertDoesNotExist()
    rule.onNodeWithText("蛍光").assertDoesNotExist()
    rule.onNodeWithContentDescription("蛍光ペン", substring = true).assertIsDisplayed()
  }
}
