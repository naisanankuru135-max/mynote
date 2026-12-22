package com.mynote.app.ui.editor

import androidx.compose.ui.geometry.Offset
import androidx.compose.foundation.layout.width
import androidx.compose.ui.unit.dp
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
  @Test fun a4PairFitsAsOneLandscapeSheetWithNoInnerMargin() {
    val portrait = PageMeta(widthDp = 595f, heightDp = 842f)
    val small = PageMeta(widthDp = 420f, heightDp = 595f)
    for ((width, height) in listOf(180f to 720f, 600f to 780f, 1200f to 900f)) {
      val left = spreadCamera(width, height, 1f, portrait, portrait, false)
      val right = spreadCamera(width, height, 1f, portrait, portrait, true)
      assertEquals(left.zoom, right.zoom, 0.001f)
      assertEquals(left.panY, right.panY, 0.001f)
      assertEquals(width, left.panX + 595f * left.zoom, 0.001f)
      assertEquals(0f, right.panX, 0.001f)
      assertTrue(left.panX >= 0 && left.panY >= 0)
      assertTrue(left.panY + 842f * left.zoom <= height)
      assertEquals(left.zoom, spreadCamera(width, height, 1f, portrait, small, true).zoom, 0.001f)
    }
    assertEquals("5 / 5  ▾", PageLayoutMode.TWO_PAGE_SPREAD.pageLabel(4, 5))
  }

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

  @Test fun spreadReaderTurnsPairsAndStopsOnLastSinglePage() {
    val index = androidx.compose.runtime.mutableStateOf(0)
    rule.setContent { MyNoteTheme {
      ReadingPageBar(index.value, 5, { index.value = it }, layout = PageLayoutMode.TWO_PAGE_SPREAD)
    } }
    rule.onNodeWithText("1–2 / 5  ▾").assertIsDisplayed()
    rule.onNodeWithContentDescription("次のページ").performClick()
    rule.onNodeWithText("3–4 / 5  ▾").assertIsDisplayed()
    rule.onNodeWithContentDescription("次のページ").performClick()
    rule.onNodeWithText("5 / 5  ▾").assertIsDisplayed()
    rule.onNodeWithContentDescription("次のページ").assertIsNotEnabled()
    rule.onNodeWithContentDescription("前のページ").performClick()
    rule.onNodeWithText("3–4 / 5  ▾").assertIsDisplayed()
  }

  @Test fun allSevenTargetsFitWithoutScrollingAndEraserKeepsTheMenuStill() {
    val tool = androidx.compose.runtime.mutableStateOf(EditorTool.PEN)
    val pens = penRail(defaultPenBox(), emptyList())
    assertEquals(4, pens.size)
    rule.setContent { MyNoteTheme {
      EditorToolBar(activeTool = tool.value, hasPdf = false, activeLayerLocked = false,
        showLabels = true, compact = true, simple = true, availableWidth = 358,
        pens = pens, pickedId = pens.first().id, favorites = listOf("LASSO","SHAPE"),
        onSelectTool = { tool.value = it })
    } }
    val menu = rule.onNodeWithContentDescription("道具と挿入")
    val start = menu.fetchSemanticsNode().boundsInRoot
    val plus = rule.onNodeWithContentDescription("挿入")
    plus.assertIsDisplayed()
    val right = plus.fetchSemanticsNode().boundsInRoot
    assertTrue(right.width >= 48f)
    assertTrue(right.left >= start.right)
    val eraser = rule.onNodeWithContentDescription("消去")
    eraser.performClick()
    assertEquals(start, menu.fetchSemanticsNode().boundsInRoot)
    eraser.performClick()
    rule.onNodeWithText("消す幅", substring = true).assertIsDisplayed()
  }

  @Test fun lassoRemainsReachableWithFixedPlus() {
    rule.setContent { MyNoteTheme {
      EditorToolBar(activeTool=EditorTool.PEN,hasPdf=false,activeLayerLocked=false,
        showLabels=true,compact=true,simple=true,availableWidth=358,pens=penRail(defaultPenBox(),emptyList()),
        favorites=listOf("LASSO","SHAPE"),onSelectTool={})
    } }
    val plus=rule.onNodeWithContentDescription("挿入")
    val before=plus.fetchSemanticsNode().boundsInRoot
    val lasso=rule.onNodeWithContentDescription("なげなわ")
    lasso.performScrollTo().assertIsDisplayed()
    assertTrue(lasso.fetchSemanticsNode().boundsInRoot.width>=48f)
    assertEquals(before,plus.fetchSemanticsNode().boundsInRoot)
  }

  @Test fun selectedPdfDoesNotOfferUnscopedOutputs() {
    var saved: PdfExportOptions? = null
    val selection = setOf("p2", "p4")
    rule.setContent { MyNoteTheme {
      ExportSheet(selection = selection, scopeLabel = "選択2枚", onDismiss = {},
        onExportPdf = { saved = it }, onExportPng = { _, _ -> }, onExportMarkdown = {},
        onExportBackup = {}, onSharePdfToDrive = {}, onShareBackupToDrive = {})
    } }
    rule.onNodeWithText("PNG").assertDoesNotExist()
    rule.onNodeWithText("編集用PDF").assertDoesNotExist()
    // Robolectric doesn't route the simulated tap into the separate sheet window reliably.
    // AnnotationTouchTest.saveSelectedPagesWithPhysicalTap exercises the touch path on Android.
    rule.onNodeWithText("PDFを保存（選択2枚）").assertIsDisplayed().assertIsEnabled()
      .performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
    rule.waitForIdle()
    assertEquals(selection, saved?.pageSelection)
    assertTrue(saved!!.includeTapes && saved!!.coverRevealedTapes)
  }

  @Test fun compactWritingToolsKeepExtrasReachable() {
    var options = false
    var marker = false
    var insert = false
    rule.setContent { MyNoteTheme {
      EditorToolBar(activeTool = EditorTool.PEN, hasPdf = false, activeLayerLocked = false,
        showLabels = false, compact = true, simple = true, favorites = listOf("LASSO", "SHAPE"),
        onBrushOptions = { options = true }, onMarker = { marker = it },
        onInsert = { insert = true }, onSelectTool = {})
    } }
    rule.onNodeWithText("指で移動").assertDoesNotExist()
    rule.onNodeWithContentDescription("ペン").performClick()
    rule.onNodeWithContentDescription("蛍光").performClick()
    rule.onNodeWithContentDescription("道具と挿入").assertIsDisplayed().performClick()
    rule.onNodeWithText("画面固定").assertDoesNotExist()
    rule.onNodeWithText("操作設定").performClick()
    rule.onNodeWithText("画面固定").assertExists()
    rule.onNodeWithText("道具").performClick()
    rule.onNodeWithText("挿入").performClick()
    assertTrue(options && marker && insert)
  }

  @Test fun writingFocusAndSpreadSurviveNotebookChanges() {
    val app = RuntimeEnvironment.getApplication()
    val repo = FileNotebookRepository(File(app.cacheDir, "spread-test"))
    val pages = List(5) { PageMeta(widthDp = 595f, heightDp = 842f) }
    val id = runBlocking {
      val meta = repo.createNotebook("見開き", NotebookMode.PAGED, PaperTemplate.GRID, 0xFF3949AB)
      repo.saveNotebookDocument(repo.loadNotebookDocument(meta.id)!!.copy(pages = pages))
      meta.id
    }
    val main = org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper())
    fun waitFor(test: () -> Boolean) = rule.waitUntil(12000) { main.idle(); test() }
    fun open(store: ViewModelStore, start: Int) =
      ViewModelProvider(store, EditorViewModel.Factory(app, repo, id, start, false)).get(EditorViewModel::class.java)
    val store = ViewModelStore()
    try {
      val vm = open(store, 1)
      waitFor { !vm.uiState.value.isLoading }
      assertTrue(vm.uiState.value.settings.simpleToolbar)
      vm.startWritingFocus()
      vm.startWritingFocus()
      assertTrue(vm.uiState.value.isFocusMode)
      vm.toggleFocusMode()
      vm.toggleReadingMode()
      vm.startWritingFocus()
      assertFalse(vm.uiState.value.isFocusMode)
      vm.toggleReadingMode()
      vm.updateSettingsInline { it.copy(hideToolsWhileWriting = false) }
      vm.startWritingFocus()
      assertFalse(vm.uiState.value.isFocusMode)
      vm.setPageLayoutMode(PageLayoutMode.TWO_PAGE_SPREAD)
      waitFor { vm.uiState.value.spreadNextPageId == pages[1].id }
      assertEquals(0, vm.uiState.value.currentPageIndex)
      vm.selectPage(4)
      waitFor { vm.uiState.value.currentPageIndex == 4 }
      assertNull(vm.uiState.value.spreadNextPageId)
      vm.selectPage(2)
      waitFor { vm.uiState.value.spreadNextPageId == pages[3].id }
      assertEquals(setOf(pages[2].id, pages[3].id), vm.uiState.value.stripLayerStrokes.keys)
      vm.flushPendingPersistence()
      waitFor { runBlocking { repo.loadNotebookDocument(id)?.meta?.let {
        it.lastViewedPageIndex == 2 && it.lastPageLayout == PageLayoutMode.TWO_PAGE_SPREAD
      } == true } }
    } finally { store.clear() }
    val reopened = ViewModelStore()
    try {
      val vm = open(reopened, 0)
      waitFor { vm.uiState.value.spreadNextPageId == pages[3].id }
      assertEquals(PageLayoutMode.TWO_PAGE_SPREAD, vm.uiState.value.pageLayoutMode)
      assertEquals(2, vm.uiState.value.currentPageIndex)
      vm.selectDisplayPage(1)
      waitFor { vm.uiState.value.currentPageIndex == 0 }
      vm.handleMouseWheelScroll(1f)
      waitFor { vm.uiState.value.currentPageIndex == 2 }
      vm.selectDisplayPage(4)
      waitFor { vm.uiState.value.currentPageIndex == 4 }
      vm.addPage()
      val filled = vm.uiState.value
      assertEquals(6, filled.pages.size)
      assertEquals(4, filled.currentPageIndex)
      assertEquals(pages[4].id, filled.currentPage?.id)
      assertEquals(filled.pages[5].id, filled.spreadNextPageId)
      assertEquals(pages[4].widthDp, filled.pages[5].widthDp)
      vm.addPage()
      assertEquals(6, vm.uiState.value.pages.size)
      org.robolectric.shadows.ShadowSystemClock.advanceBy(java.time.Duration.ofMillis(400))
      vm.addPage()
      assertEquals(6, vm.uiState.value.currentPageIndex)
      assertEquals(7, vm.uiState.value.pages.size)
      assertNull(vm.uiState.value.spreadNextPageId)
    } finally { reopened.clear() }
  }

  @Test @Config(sdk=[33],qualifiers="w840dp-h600dp-mdpi")
  fun accessibleModesAcrossWidths() {
    val width=androidx.compose.runtime.mutableIntStateOf(320)
    val scale=androidx.compose.runtime.mutableFloatStateOf(1f)
    val tool=androidx.compose.runtime.mutableStateOf(EditorTool.PEN)
    rule.setContent {
      androidx.compose.runtime.CompositionLocalProvider(
        androidx.compose.ui.platform.LocalDensity provides androidx.compose.ui.unit.Density(1f,scale.floatValue)) {
        MyNoteTheme {
          androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.width(width.intValue.dp)) {
            EditorModes("p",true,tool.value,{tool.value=it},{},{},false,{})
          }
        }
      }
    }
    for(w in listOf(320,360,600,840)) for(f in listOf(1f,2f)) {
      rule.runOnIdle {width.intValue=w;scale.floatValue=f}
      for(label in listOf("手書き","文章","PDF編集")) {
        val action=rule.onNodeWithText(label)
        action.performScrollTo().assertIsDisplayed().assertHasClickAction()
        val rect=action.fetchSemanticsNode().boundsInRoot
        assertTrue("$w / $f / $label / $rect",rect.height>=48 && rect.width>=48)
      }
    }
  }

  @Test fun draftSurvivesModeSwitchAndPdfOnlyOnPdf() {
    val tool=androidx.compose.runtime.mutableStateOf(EditorTool.PEN)
    val pdf=androidx.compose.runtime.mutableStateOf(false)
    var typed=""
    rule.setContent { MyNoteTheme {
      EditorModes("page",pdf.value,tool.value,{tool.value=it},{typed=it},{},false,{})
    } }
    rule.onNodeWithText("PDF編集").assertDoesNotExist()
    rule.onNodeWithText("文章").performClick()
    rule.onNode(hasSetTextAction()).performTextInput("下書き")
    rule.onNodeWithText("手書き").performClick()
    pdf.value=true
    rule.onNodeWithText("PDF編集").performClick()
    rule.onNodeWithText("記入・署名").assertExists()
    rule.onNodeWithText("文章 •").performClick()
    rule.onNodeWithText("配置").performClick()
    assertEquals("下書き",typed)
    assertEquals(EditorTool.PEN,tool.value)
  }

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
