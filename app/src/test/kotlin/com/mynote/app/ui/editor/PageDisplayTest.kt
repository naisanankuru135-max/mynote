package com.mynote.app.ui.editor

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import com.mynote.app.data.*
import com.mynote.app.ui.theme.MyNoteTheme
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

class PageDisplayGeometryTest {
  @Test fun horizontalUsesPageWidthsAndGapMidpoints() {
    val pages = listOf(320f, 800f, 260f, 590f).map { PageMeta(widthDp = it, heightDp = 900f) }
    val metrics = VerticalStripLayout.computeMetrics(pages, gapDp = 40f, horizontal = true)
    assertEquals(listOf(0f, 360f, 1200f, 1500f), metrics.map { it.leftXDp })
    assertTrue(metrics.all { it.topYDp == 0f })
    assertEquals(0, VerticalStripLayout.centerPageIndex(metrics, 340f))
    assertEquals(1, VerticalStripLayout.centerPageIndex(metrics, 341f))
    assertEquals(1..2, VerticalStripLayout.visiblePageIndices(metrics, 1100f, 1400f, 0))
    assertEquals(0..2, VerticalStripLayout.visiblePageIndices(metrics, 620f, 810f))
    assertEquals(3, VerticalStripLayout.centerPageIndex(metrics, 9999f))
  }

  @Test fun cameraAndPenCoordinatesRoundTripAcrossAxes() {
    val pages = List(6) { PageMeta(widthDp = 595f, heightDp = 842f) }
    val local = CanvasCamera(zoom = 1.5f, panX = 48f, panY = 95f)
    for (horizontal in listOf(false, true)) {
      val metric = VerticalStripLayout.computeMetrics(pages, horizontal = horizontal)[4]
      val camera = local.inStrip(metric, 2f)
      assertEquals(local, VerticalStripLayout.pageCameraFor(camera, metric.topYDp, 2f, metric.leftXDp))
      val point = Offset(124f, 345f)
      val screen = local.worldToScreenPoint(point, 2f)
      assertEquals(point, camera.screenToWorldPoint(screen, 2f) - metric.origin)
    }
  }

  @Test fun onlyDeliberateHorizontalFingerDragsTurnOnePage() {
    assertEquals(1, pageSwipeStep(Offset(-120f, 4f), 2f, 1, false))
    assertEquals(-1, pageSwipeStep(Offset(450f, 10f), 2f, 1, false))
    assertEquals(0, pageSwipeStep(Offset(-120f, 100f), 2f, 1, false))
    assertEquals(0, pageSwipeStep(Offset(90f, 0f), 2f, 1, false))
    assertEquals(0, pageSwipeStep(Offset(180f, 0f), 2f, 2, false))
    assertEquals(0, pageSwipeStep(Offset(180f, 0f), 2f, 1, true))
  }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], qualifiers = "w360dp-h720dp-mdpi")
class PageDisplayTest {
  @get:Rule val rule = createComposeRule()

  @Test fun chooseModesFromReadingBar() {
    val mode = androidx.compose.runtime.mutableStateOf(PageLayoutMode.VERTICAL_CONTINUOUS)
    rule.setContent { MyNoteTheme { ReadingPageBar(1, 4, {}, layout = mode.value, onLayout = { mode.value = it }) } }
    for (newMode in listOf(PageLayoutMode.HORIZONTAL_CONTINUOUS, PageLayoutMode.SINGLE, PageLayoutMode.VERTICAL_CONTINUOUS)) {
      rule.onNodeWithContentDescription("ページ表示　" + mode.value.displayName).performClick()
      rule.onNodeWithText(newMode.displayName).performScrollTo().performClick()
      rule.waitForIdle()
      assertEquals(newMode, mode.value)
      rule.onNodeWithText("2 / 4  ▾").assertIsDisplayed()
    }
  }

  @Test fun changeDirectionKeepPageAndRestorePerNotebook() {
    val app = RuntimeEnvironment.getApplication()
    val repo = FileNotebookRepository(File(app.cacheDir, "display-test"))
    val pages = List(5) { PageMeta(widthDp = 600f, heightDp = 800f) }
    val meta = runBlocking {
      val meta = repo.createNotebook("表示", NotebookMode.PAGED, PaperTemplate.GRID, 0xFF3949AB)
      repo.saveNotebookDocument(repo.loadNotebookDocument(meta.id)!!.copy(pages = pages))
      meta
    }
    val store = ViewModelStore()
    val vm = ViewModelProvider(store, EditorViewModel.Factory(app, repo, meta.id, 2, false))
      .get(EditorViewModel::class.java)
    val main = org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper())
    fun waitFor(test: () -> Boolean) = rule.waitUntil(12000) { main.idle(); test() }
    try {
      waitFor { !vm.uiState.value.isLoading }
      val fit = CanvasCamera.fitPageToViewport(600f, 900f, 600f, 800f, 1f, 48f)
      vm.setCamera(fit.inStrip(VerticalStripLayout.computeMetrics(pages)[2], 1f))
      vm.updateVerticalViewport(600f, 900f, 1f)
      vm.setPageLayoutMode(PageLayoutMode.HORIZONTAL_CONTINUOUS)
      assertEquals(2, vm.uiState.value.currentPageIndex)
      assertEquals(fit.panX - 1248f * fit.zoom, vm.uiState.value.camera.panX, 0.01f)
      vm.transformCamera(Offset.Zero, Offset(-624f * fit.zoom, 0f), 1f)
      waitFor { vm.uiState.value.currentPageIndex == 3 }
      vm.startLasso(Offset(3 * 624f + 20f, 72f))
      assertEquals(Offset(20f, 72f), vm.uiState.value.lassoWorldPoints.single())
      vm.setPageLayoutMode(PageLayoutMode.SINGLE)
      assertEquals(3, vm.uiState.value.currentPageIndex)
      assertEquals(fit, vm.uiState.value.camera)
      assertTrue(vm.uiState.value.stripLayerStrokes.size <= 1)
      vm.selectPage(4)
      waitFor { vm.uiState.value.currentPageIndex == 4 }
      vm.addBookmark("中央", Offset(300f, 400f))
      val bookmark = vm.uiState.value.bookmarks.last()
      vm.setPageLayoutMode(PageLayoutMode.HORIZONTAL_CONTINUOUS)
      vm.selectPage(3)
      waitFor { vm.uiState.value.currentPageIndex == 3 }
      vm.jumpToBookmark(bookmark, 600f, 900f, 1f)
      waitFor { vm.uiState.value.currentPageIndex == 4 }
      val center = vm.uiState.value.camera.screenToWorldPoint(Offset(300f, 450f), 1f)
      assertEquals(4 * 624f + 300f, center.x, 0.01f)
      vm.setPageLayoutMode(PageLayoutMode.SINGLE)
      vm.navigateBackFromJump()
      waitFor { vm.uiState.value.currentPageIndex == 3 }
      assertEquals(fit.panX, vm.uiState.value.camera.panX, 0.01f)
      vm.selectPage(4)
      waitFor { vm.uiState.value.currentPageIndex == 4 }
      vm.setPageLayoutMode(PageLayoutMode.HORIZONTAL_CONTINUOUS)
      vm.flushPendingPersistence()
      waitFor { runBlocking { repo.loadNotebookDocument(meta.id)?.meta?.lastPageLayout } == PageLayoutMode.HORIZONTAL_CONTINUOUS }
      assertEquals(4, runBlocking { repo.loadNotebookDocument(meta.id)!!.meta.lastViewedPageIndex })
    } finally {
      store.clear()
    }
  }
}
