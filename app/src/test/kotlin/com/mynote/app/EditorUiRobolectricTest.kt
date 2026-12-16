package com.mynote.app

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeRight
import com.mynote.app.data.EraserSize
import com.mynote.app.data.EraserMode
import com.mynote.app.data.FingerTouchMode
import com.mynote.app.data.PageObjects
import com.mynote.app.data.TableItem
import com.mynote.app.data.TextBoxItem
import com.mynote.app.ui.editor.CanvasCamera
import com.mynote.app.ui.editor.CanvasObjectsOverlay
import com.mynote.app.ui.editor.DrawingSurface
import com.mynote.app.ui.editor.EditorTool
import com.mynote.app.ui.editor.eraserGestures
import com.mynote.app.ui.editor.EditorToolBar
import com.mynote.app.ui.editor.LayerRenderData
import com.mynote.app.ui.theme.MyNoteTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w800dp-h1280dp-xhdpi")
class EditorUiRobolectricTest {

  @get:Rule
  val composeTestRule = createComposeRule()

  @Composable
  private fun TestCanvasObjectsOverlay(
    objects: PageObjects = PageObjects(),
    pageWidthDp: Float = 794f,
    activeTool: EditorTool = EditorTool.PAN,
    selectedStrokeBoundsWorld: Rect? = null,
    selectedObjectId: String? = null,
    onMoveTable: (String, Float, Float) -> Unit = { _, _, _ -> },
    onMoveTableEnd: () -> Unit = {},
    onDeleteTable: (String) -> Unit = {},
    onDeleteTextBox: (String) -> Unit = {},
    onSelectObject: (String?) -> Unit = {},
    onMoveLassoSelection: (Float, Float) -> Unit = { _, _ -> },
    onMoveLassoSelectionEnd: () -> Unit = {},
  ) {
    CanvasObjectsOverlay(
      objects = objects,
      camera = CanvasCamera(zoom = 1f, panX = 0f, panY = 0f),
      pageWidthDp = pageWidthDp,
      activeTool = activeTool,
      isReadingMode = false,
      resolveMediaFile = { File(it) },
      resolveFontFile = { File(it) },
      previewShape = null,
      previewTape = null,
      lassoWorldPoints = emptyList(),
      selectedStrokeBoundsWorld = selectedStrokeBoundsWorld,
      verticalSpaceGuideYDp = null,
      verticalSpaceDeltaYDp = 0f,
      laserPoints = emptyList(),
      laserNowMs = 0L,
      laserDurationMs = 1500L,
      onToggleTapeReveal = {},
      onDeleteTape = {},
      onMoveTextBox = { _, _, _ -> },
      onMoveTextBoxEnd = {},
      onEditTextBox = {},
      onMoveStickyNote = { _, _, _ -> },
      onMoveStickyNoteEnd = {},
      onToggleStickyExpand = {},
      onEditStickyNote = {},
      onMoveTable = onMoveTable,
      onMoveTableEnd = onMoveTableEnd,
      onEditTableCell = { _, _, _ -> },
      onDeleteTable = onDeleteTable,
      onDeleteTextBox = onDeleteTextBox,
      onSelectObject = onSelectObject,
      onDeleteShape = {},
      onMoveLassoSelection = onMoveLassoSelection,
      onMoveLassoSelectionEnd = onMoveLassoSelectionEnd,
      onDuplicateLassoSelection = {},
      onDeleteLassoSelection = {},
      onClearLassoSelection = {},
      selectedObjectId = selectedObjectId,
    )
  }

  private fun assertNodeInsideContainer(nodeTag: String, rootTag: String = "test_root", minTopPx: Float = 0f) {
    val rootBounds = composeTestRule.onNodeWithTag(rootTag).fetchSemanticsNode().boundsInRoot
    val node = composeTestRule.onNodeWithTag(nodeTag)
    node.assertExists()
    node.assertIsDisplayed()
    val b = node.fetchSemanticsNode().boundsInRoot
    assertTrue(
      "$nodeTag clipped on left: left=${b.left}, rootLeft=${rootBounds.left}",
      b.left >= rootBounds.left - 1f,
    )
    assertTrue(
      "$nodeTag clipped on right: right=${b.right}, rootRight=${rootBounds.right}",
      b.right <= rootBounds.right + 1f,
    )
    assertTrue(
      "$nodeTag clipped on top: top=${b.top}, minTopPx=$minTopPx",
      b.top >= minTopPx - 1f,
    )
    assertTrue(
      "$nodeTag clipped on bottom: bottom=${b.bottom}, rootBottom=${rootBounds.bottom}",
      b.bottom <= rootBounds.bottom + 1f,
    )
  }

  @Test
  fun tableSelectionFrame_nearTopRight_deleteButtonVisibleClickable_andDragMoves() {
    var deletedTableId: String? = null
    var movedDx = 0f
    var movedDy = 0f
    var moveEndCount = 0
    var densityPx = 1f

    composeTestRule.setContent {
      densityPx = LocalDensity.current.density
      val table = remember {
        TableItem(
          id = "tbl-1",
          x = 520f,
          y = 24f,
          rows = 4,
          cols = 4,
          cellWidthDp = 70f,
          cellHeightDp = 42f,
        )
      }
      MyNoteTheme {
        Box(modifier = Modifier.fillMaxSize().testTag("test_root")) {
          TestCanvasObjectsOverlay(
            objects = PageObjects(tables = listOf(table)),
            selectedObjectId = "tbl-1",
            onMoveTable = { id, dx, dy ->
              if (id == "tbl-1") {
                movedDx += dx
                movedDy += dy
              }
            },
            onMoveTableEnd = { moveEndCount++ },
            onDeleteTable = { deletedTableId = it },
          )
        }
      }
    }

    composeTestRule.waitForIdle()
    assertNodeInsideContainer("object_selection_action_bar", minTopPx = 110f * densityPx)
    assertNodeInsideContainer("object_selection_delete_button", minTopPx = 110f * densityPx)

    composeTestRule.onNodeWithTag("object_selection_body").performTouchInput {
      swipeRight()
      swipeDown()
    }
    composeTestRule.waitForIdle()
    assertTrue("Expected non-zero table X drag, got $movedDx", movedDx > 1f)
    assertTrue("Expected non-zero table Y drag, got $movedDy", movedDy > 1f)
    assertTrue("Expected onMoveTableEnd called after drag", moveEndCount >= 1)

    composeTestRule.onNodeWithTag("object_selection_delete_button").performClick()
    composeTestRule.waitForIdle()
    assertEquals("tbl-1", deletedTableId)
  }

  @Test
  fun lassoActionBar_nearTopRight_clampedInsideScreen_andDragMoves() {
    var lassoDx = 0f
    var lassoDy = 0f
    var lassoEndCount = 0
    var densityPx = 1f

    composeTestRule.setContent {
      densityPx = LocalDensity.current.density
      MyNoteTheme {
        Box(modifier = Modifier.fillMaxSize().testTag("test_root")) {
          TestCanvasObjectsOverlay(
            activeTool = EditorTool.PEN,
            selectedStrokeBoundsWorld = Rect(left = 560f, top = 16f, right = 760f, bottom = 140f),
            onMoveLassoSelection = { dx, dy ->
              lassoDx += dx
              lassoDy += dy
            },
            onMoveLassoSelectionEnd = { lassoEndCount++ },
          )
        }
      }
    }

    composeTestRule.waitForIdle()
    assertNodeInsideContainer("lasso_action_bar", minTopPx = 110f * densityPx)

    composeTestRule.onNodeWithTag("lasso_selection_body").performTouchInput {
      swipeRight()
      swipeDown()
    }
    composeTestRule.waitForIdle()
    assertTrue("Expected non-zero lasso X drag, got $lassoDx", lassoDx > 1f)
    assertTrue("Expected non-zero lasso Y drag, got $lassoDy", lassoDy > 1f)
    assertTrue("Expected onMoveLassoSelectionEnd called", lassoEndCount >= 1)
  }

  @Test
  @Config(sdk = [34], qualifiers = "w360dp-h800dp-xhdpi")
  fun narrowPhoneScreen_tableDeleteAndLassoBar_neverClip() {
    var densityPx = 1f
    composeTestRule.setContent {
      densityPx = LocalDensity.current.density
      val table = remember {
        TableItem(
          id = "tbl-phone",
          x = 180f,
          y = 18f,
          rows = 4,
          cols = 4,
          cellWidthDp = 64f,
          cellHeightDp = 40f,
        )
      }
      MyNoteTheme {
        Box(modifier = Modifier.fillMaxSize().testTag("test_root")) {
          TestCanvasObjectsOverlay(
            objects = PageObjects(tables = listOf(table)),
            pageWidthDp = 360f,
            activeTool = EditorTool.LASSO,
            selectedStrokeBoundsWorld = Rect(left = 200f, top = 220f, right = 350f, bottom = 340f),
            selectedObjectId = "tbl-phone",
          )
        }
      }
    }

    composeTestRule.waitForIdle()
    assertNodeInsideContainer("object_selection_action_bar", minTopPx = 110f * densityPx)
    assertNodeInsideContainer("object_selection_delete_button", minTopPx = 110f * densityPx)
    assertNodeInsideContainer("lasso_action_bar", minTopPx = 110f * densityPx)
  }

  @Test
  @Config(sdk = [34], qualifiers = "w1280dp-h800dp-xhdpi")
  fun wideTabletLandscape_tableDeleteAndLassoBar_neverClip() {
    var densityPx = 1f
    composeTestRule.setContent {
      densityPx = LocalDensity.current.density
      val table = remember {
        TableItem(
          id = "tbl-tab",
          x = 1040f,
          y = 20f,
          rows = 4,
          cols = 5,
          cellWidthDp = 70f,
          cellHeightDp = 42f,
        )
      }
      MyNoteTheme {
        Box(modifier = Modifier.fillMaxSize().testTag("test_root")) {
          TestCanvasObjectsOverlay(
            objects = PageObjects(tables = listOf(table)),
            pageWidthDp = 1280f,
            activeTool = EditorTool.LASSO,
            selectedStrokeBoundsWorld = Rect(left = 1020f, top = 24f, right = 1250f, bottom = 150f),
            selectedObjectId = "tbl-tab",
          )
        }
      }
    }

    composeTestRule.waitForIdle()
    assertNodeInsideContainer("object_selection_action_bar", minTopPx = 110f * densityPx)
    assertNodeInsideContainer("object_selection_delete_button", minTopPx = 110f * densityPx)
    assertNodeInsideContainer("lasso_action_bar", minTopPx = 110f * densityPx)
  }

  @Test
  fun eraserTapAndDragEachMakeOneUndoGroupButPinchDoesNotErase() {
    var starts = 0
    var ends = 0
    val points = mutableListOf<Offset>()
    var stylusOnly by mutableStateOf(false)
    composeTestRule.setContent {
      Box(Modifier.fillMaxSize().testTag("erase_target").eraserGestures(
        stylusOnly, { starts++ }, { position, _ -> points.add(position) }, { ends++ },
      ))
    }
    val target = composeTestRule.onNodeWithTag("erase_target")
    target.performTouchInput { click(Offset(80f, 80f)) }
    assertEquals(listOf(Offset(80f, 80f)), points)
    target.performTouchInput {
      down(Offset(100f, 100f))
      moveTo(Offset(300f, 200f))
      up()
    }
    assertEquals(Offset(300f, 200f), points.last())
    target.performTouchInput {
      down(0, Offset(80f, 80f))
      down(1, Offset(310f, 310f))
      up(1)
      up(0)
    }
    composeTestRule.runOnIdle { stylusOnly = true }
    target.performTouchInput { click(Offset(80f, 80f)) }
    assertEquals(2, starts)
    assertEquals(starts, ends)
  }

  @Test
  fun eraserMenuChangesSizeAndKeepsWholeStrokeOption() {
    composeTestRule.setContent {
      var size by remember { mutableStateOf(EraserSize.SMALL) }
      var mode by remember { mutableStateOf(EraserMode.PARTIAL_SEGMENT) }
      MyNoteTheme {
        EditorToolBar(
          activeTool = EditorTool.ERASER, hasPdf = false, activeLayerLocked = false,
          showLabels = true, eraserSize = size, eraserMode = mode,
          onEraserSize = { size = it }, onEraserMode = { mode = it }, onSelectTool = {},
        )
      }
    }
    composeTestRule.onNodeWithText("部分消し・小 ▾").performClick()
    composeTestRule.onNodeWithText("極細").performClick()
    composeTestRule.onNodeWithText("部分消し・極細 ▾").performClick()
    composeTestRule.onNodeWithText("ストローク全体").performScrollTo().performClick()
    composeTestRule.onNodeWithText("線全体・極細 ▾").assertIsDisplayed()
  }

  @Test
  fun eraserSliderSupportsFineControlAndPresetReset() {
    composeTestRule.setContent {
      var diameter by remember { mutableStateOf(0f) }
      MyNoteTheme {
        EditorToolBar(
          activeTool = EditorTool.ERASER, hasPdf = false, activeLayerLocked = false,
          showLabels = true, customEraserDiameter = diameter, onDiameter = { diameter = it },
          onEraserSize = { diameter = 0f }, onSelectTool = {},
        )
      }
    }
    composeTestRule.onNodeWithText("部分消し・小 ▾").performClick()
    composeTestRule.onNode(SemanticsMatcher.keyIsDefined(SemanticsActions.SetProgress))
      .performSemanticsAction(SemanticsActions.SetProgress) { it(2f) }
    composeTestRule.onNodeWithText("消す幅　2 dp").assertIsDisplayed()
    composeTestRule.onNodeWithText("部分消し・2dp ▾").assertExists()
    composeTestRule.onNodeWithText("小").performScrollTo().performClick()
    composeTestRule.onNodeWithText("部分消し・小 ▾").assertIsDisplayed()
  }

  @Test
  fun compactToolbarCanPinAndSelectHiddenTool() {
    var selected: EditorTool? = null
    composeTestRule.setContent {
      var favorites by remember { mutableStateOf(emptyList<String>()) }
      MyNoteTheme {
        EditorToolBar(
          activeTool = EditorTool.PEN, hasPdf = false, activeLayerLocked = false,
          showLabels = true, compact = true, favorites = favorites,
          onLayoutChange = { _, names -> favorites = names },
          onSelectTool = { selected = it },
        )
      }
    }
    composeTestRule.onNodeWithText("レーザー").assertDoesNotExist()
    composeTestRule.onNodeWithText("道具 ▾").performScrollTo().performClick()
    composeTestRule.onNodeWithText("道具の表示・並べ替え").performClick()
    composeTestRule.onNodeWithText("レーザー").performScrollTo().performClick()
    composeTestRule.onNodeWithText("完了").performClick()
    composeTestRule.onNodeWithText("道具 ▾").performScrollTo().performClick()
    composeTestRule.onNodeWithText("図形").performScrollTo().performClick()
    assertEquals(EditorTool.SHAPE, selected)
    composeTestRule.onNodeWithText("レーザー").performScrollTo().performClick()
    assertEquals(EditorTool.LASER, selected)
  }

  @Test
  fun quizReviewContainsOnlyMissedQuestions() {
    val questions = listOf(
      com.mynote.app.data.QuizQuestion(question = "2+2", options = listOf("3", "4"), correctAnswer = "4"),
      com.mynote.app.data.QuizQuestion(question = "2+3", options = listOf("5", "6"), correctAnswer = "5"),
    )
    var review = emptyList<com.mynote.app.data.QuizQuestion>()
    composeTestRule.setContent {
      MyNoteTheme {
        com.mynote.app.ui.editor.InteractiveQuizDialog(
          questions = questions, history = emptyList(), onReview = { review = it },
          onSaveAttempt = { _, _ -> }, onDismiss = {},
        )
      }
    }
    for (label in listOf("A. 3", "次の問題", "A. 5", "結果を見る", "間違えた問題をノートにまとめる")) {
      composeTestRule.onNodeWithText(label).performClick()
    }
    assertEquals(listOf(questions.first()), review)
  }

  @Test
  fun editorToolBar_allToolsRenderAndSwitchWithoutCrash() {
    var latestTool: EditorTool = EditorTool.PEN
    composeTestRule.setContent {
      var activeTool by remember { mutableStateOf(EditorTool.PEN) }
      MyNoteTheme {
        EditorToolBar(
          activeTool = activeTool,
          hasPdf = true,
          activeLayerLocked = false,
          showLabels = true,
          onSelectTool = {
            activeTool = it
            latestTool = it
          },
        )
      }
    }

    val expectedTools = listOf(
      "消去" to EditorTool.ERASER,
      "なげなわ" to EditorTool.LASSO,
      "図形" to EditorTool.SHAPE,
      "テープ" to EditorTool.TAPE,
      "縦余白" to EditorTool.VERTICAL_SPACE,
      "レーザー" to EditorTool.LASER,
      "PDF文字" to EditorTool.PDF_TEXT_EDIT,
      "塗り潰し" to EditorTool.FILL_REGION,
      "押し曲げ" to EditorTool.NUDGE,
      "移動" to EditorTool.PAN,
      "ペン" to EditorTool.PEN,
    )

    for ((label, tool) in expectedTools) {
      val button = if (tool == EditorTool.PEN) {
        composeTestRule.onNodeWithText(label).assertDoesNotExist()
        composeTestRule.onNodeWithContentDescription(label)
      } else composeTestRule.onNodeWithText(label)
      button.performScrollTo().performClick()
      composeTestRule.waitForIdle()
      assertEquals(tool, latestTool)
    }
  }

  @Composable
  private fun TestStackedEditorSurface(
    objects: PageObjects,
    selectedObjectId: String?,
    onSelectObject: (String?) -> Unit,
    onDeleteTextBox: (String) -> Unit,
    onPointerDownOnCanvas: () -> Unit,
    activeTool: EditorTool = EditorTool.PEN,
  ) {
    val camera = remember { CanvasCamera(zoom = 1f, panX = 0f, panY = 0f) }
    val layers = remember {
      listOf(
        LayerRenderData(
          id = "layer-1",
          isVisible = true,
          opacity = 1f,
          isLocked = false,
          strokes = emptyList(),
        ),
      )
    }
    Box(modifier = Modifier.fillMaxSize().testTag("test_root")) {
      DrawingSurface(
        layers = layers,
        activeLayerId = "layer-1",
        activeLayerLocked = false,
        canvasStrokeRenderer = null,
        currentBrush = null,
        activeTool = activeTool,
        camera = camera,
        smartInversion = false,
        stylusOnlyDrawing = true,
        audioSyncClipRange = null,
        audioSyncCutoffMs = null,
        onCameraTransform = { _, _, _ -> },
        onStrokesFinished = {},
        onEraseStart = {},
        onEraseDrag = { _, _ -> },
        onEraseEnd = {},
        onLassoStart = {},
        onLassoDrag = {},
        onLassoEnd = {},
        onShapeStart = {},
        onShapeDrag = {},
        onShapeEnd = {},
        onTapeStart = {},
        onTapeDrag = {},
        onTapeEnd = {},
        onVerticalSpaceStart = {},
        onVerticalSpaceDrag = {},
        onVerticalSpaceEnd = {},
        onLaserPoint = {},
        onTwoFingerTap = {},
        onThreeFingerTap = {},
        fingerTouchMode = FingerTouchMode.PAN,
        onPointerDownOnCanvas = onPointerDownOnCanvas,
      )
      TestCanvasObjectsOverlay(
        objects = objects,
        activeTool = activeTool,
        selectedObjectId = selectedObjectId,
        onDeleteTextBox = onDeleteTextBox,
        onSelectObject = onSelectObject,
      )
    }
  }

  @Test
  fun newlyInsertedTextBox_stackedOverDrawingSurface_deleteClickDeletesWithoutPrematureDismiss() {
    var deletedTextBoxId: String? = null
    var canvasDownCount = 0
    var currentSelectedId: String? = "tb-1"

    composeTestRule.setContent {
      var textBoxes by remember {
        mutableStateOf(
          listOf(
            TextBoxItem(
              id = "tb-1",
              x = 180f,
              y = 260f,
              widthDp = 220f,
              text = "新規テキスト",
            ),
          ),
        )
      }
      var selectedObjectId by remember { mutableStateOf<String?>("tb-1") }
      MyNoteTheme {
        TestStackedEditorSurface(
          objects = PageObjects(textBoxes = textBoxes),
          selectedObjectId = selectedObjectId,
          onSelectObject = {
            selectedObjectId = it
            currentSelectedId = it
          },
          onDeleteTextBox = { id ->
            deletedTextBoxId = id
            textBoxes = textBoxes.filterNot { it.id == id }
            selectedObjectId = null
            currentSelectedId = null
          },
          onPointerDownOnCanvas = {
            canvasDownCount++
            selectedObjectId = null
            currentSelectedId = null
          },
        )
      }
    }

    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("object_selection_delete_button").assertIsDisplayed().performClick()
    composeTestRule.waitForIdle()

    assertEquals("tb-1", deletedTextBoxId)
    assertEquals(0, canvasDownCount)
    assertNull(currentSelectedId)
  }

  @Test
  fun selectedTextBox_stackedOverDrawingSurface_outsideTapDismissesSelection() {
    var canvasDownCount = 0
    var currentSelectedId: String? = "tb-1"
    var densityPx = 1f

    composeTestRule.setContent {
      densityPx = LocalDensity.current.density
      val textBoxes = remember {
        listOf(
          TextBoxItem(
            id = "tb-1",
            x = 180f,
            y = 260f,
            widthDp = 220f,
            text = "新規テキスト",
          ),
        )
      }
      var selectedObjectId by remember { mutableStateOf<String?>("tb-1") }
      MyNoteTheme {
        TestStackedEditorSurface(
          objects = PageObjects(textBoxes = textBoxes),
          selectedObjectId = selectedObjectId,
          onSelectObject = {
            selectedObjectId = it
            currentSelectedId = it
          },
          onDeleteTextBox = {},
          onPointerDownOnCanvas = {
            canvasDownCount++
            selectedObjectId = null
            currentSelectedId = null
          },
        )
      }
    }

    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("test_root").performTouchInput {
      click(Offset(40f * densityPx, 900f * densityPx))
    }
    composeTestRule.waitForIdle()

    assertTrue("Expected outside canvas tap to trigger dismiss, canvasDownCount=$canvasDownCount", canvasDownCount >= 1)
    assertNull(currentSelectedId)
  }

  @Test
  fun unselectedTextBox_stackedOverDrawingSurface_panTapSelectsObject() {
    var currentSelectedId: String? = null
    var densityPx = 1f

    composeTestRule.setContent {
      densityPx = LocalDensity.current.density
      val textBoxes = remember {
        listOf(
          TextBoxItem(
            id = "tb-1",
            x = 180f,
            y = 260f,
            widthDp = 220f,
            text = "新規テキスト",
          ),
        )
      }
      var selectedObjectId by remember { mutableStateOf<String?>(null) }
      MyNoteTheme {
        TestStackedEditorSurface(
          objects = PageObjects(textBoxes = textBoxes),
          selectedObjectId = selectedObjectId,
          activeTool = EditorTool.PAN,
          onSelectObject = {
            selectedObjectId = it
            currentSelectedId = it
          },
          onDeleteTextBox = {},
          onPointerDownOnCanvas = {
            selectedObjectId = null
            currentSelectedId = null
          },
        )
      }
    }

    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("test_root").performTouchInput {
      click(Offset(240f * densityPx, 280f * densityPx))
    }
    composeTestRule.waitForIdle()

    assertEquals("tb-1", currentSelectedId)
  }
}
