package com.mynote.app.ui.editor

import android.Manifest
import android.app.Application
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.NoteAdd
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Reply
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddBox
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.AutoFixNormal
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.Flare
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.Gesture
import androidx.compose.material.icons.filled.GridOn
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PanTool
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.UnfoldMore
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material.icons.filled.ZoomOut
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.ink.rendering.android.canvas.CanvasStrokeRenderer
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.mynote.app.data.GoogleDriveShareHelper
import com.mynote.app.data.NotebookMode
import com.mynote.app.data.NotebookRepository
import com.mynote.app.data.PaperTemplate
import com.mynote.app.data.PenSlot
import com.mynote.app.data.PenToolType
import com.mynote.app.data.StickyNoteItem
import com.mynote.app.data.TextBoxItem
import kotlin.math.roundToInt

@Composable
fun EditorScreen(
  notebookId: String,
  repository: NotebookRepository,
  onBack: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  val app = context.applicationContext as Application
  val isSystemDark = isSystemInDarkTheme()
  val viewModel: EditorViewModel = viewModel(
    key = "editor_$notebookId",
    factory = EditorViewModel.Factory(app, repository, notebookId, isSystemDark),
  )

  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  val density = LocalDensity.current.density
  val strokeRenderer = remember { CanvasStrokeRenderer.create() }
  val snackbarHostState = remember { SnackbarHostState() }

  var viewportSize by remember { mutableStateOf(IntSize.Zero) }
  var hasInitializedCamera by remember(notebookId) { mutableStateOf(false) }

  var showBrushQuickPanel by remember { mutableStateOf(false) }
  var showColorPickerSheet by remember { mutableStateOf(false) }
  var showLayerSheet by remember { mutableStateOf(false) }
  var showTemplateMenu by remember { mutableStateOf(false) }
  var showInsertSheet by remember { mutableStateOf(false) }
  var showAudioAiSheet by remember { mutableStateOf(false) }
  var showExportSheet by remember { mutableStateOf(false) }

  LaunchedEffect(uiState.activeTool) {
    if (uiState.activeTool != EditorTool.PEN) {
      showBrushQuickPanel = false
    }
  }

  var pendingPdfExportOpts by remember { mutableStateOf(Triple(true, false, 82)) }
  var pendingPngExportOpts by remember { mutableStateOf(true to false) }

  var editingTextBox by remember { mutableStateOf<TextBoxItem?>(null) }
  var editingStickyNote by remember { mutableStateOf<StickyNoteItem?>(null) }
  var editingTableCell by remember { mutableStateOf<Triple<String, Int, Int>?>(null) }

  val audioPermissionLauncher = rememberLauncherForActivityResult(
    ActivityResultContracts.RequestPermission(),
  ) { granted ->
    if (granted) {
      viewModel.toggleAudioRecording()
    }
  }

  val pdfCreateLauncher = rememberLauncherForActivityResult(
    ActivityResultContracts.CreateDocument("application/pdf"),
  ) { uri ->
    if (uri != null) {
      val stream = context.contentResolver.openOutputStream(uri)
      if (stream != null) {
        val (bg, tapes, q) = pendingPdfExportOpts
        viewModel.exportNotebookPdf(stream, bg, tapes, q) {}
      } else {
        viewModel.reportStatus("PDFの出力先を開けませんでした")
      }
    }
  }

  val pngCreateLauncher = rememberLauncherForActivityResult(
    ActivityResultContracts.CreateDocument("image/png"),
  ) { uri ->
    if (uri != null) {
      val stream = context.contentResolver.openOutputStream(uri)
      if (stream != null) {
        val (bg, tapes) = pendingPngExportOpts
        viewModel.exportCurrentPagePng(stream, bg, tapes) {}
      } else {
        viewModel.reportStatus("PNG画像の出力先を開けませんでした")
      }
    }
  }

  val backupCreateLauncher = rememberLauncherForActivityResult(
    ActivityResultContracts.CreateDocument("application/zip"),
  ) { uri ->
    if (uri != null) {
      val stream = context.contentResolver.openOutputStream(uri)
      if (stream != null) {
        viewModel.exportBackupZip(stream) {}
      } else {
        viewModel.reportStatus("バックアップの出力先を開けませんでした")
      }
    }
  }

  LaunchedEffect(uiState.statusMessage) {
    val msg = uiState.statusMessage ?: return@LaunchedEffect
    snackbarHostState.showSnackbar(msg)
    viewModel.clearStatusMessage()
  }

  LaunchedEffect(viewportSize, uiState.isLoading, uiState.meta?.mode) {
    val meta = uiState.meta ?: return@LaunchedEffect
    val page = uiState.currentPage ?: return@LaunchedEffect
    if (!hasInitializedCamera && viewportSize.width > 0 && viewportSize.height > 0) {
      val initialCamera = if (meta.mode == NotebookMode.PAGED) {
        CanvasCamera.fitPageToViewport(
          viewportWidthPx = viewportSize.width.toFloat(),
          viewportHeightPx = viewportSize.height.toFloat(),
          pageWidthDp = page.totalWidthDp,
          pageHeightDp = page.totalHeightDp,
          density = density,
          paddingPx = 48f * density,
        )
      } else {
        CanvasCamera(zoom = 1f, panX = 0f, panY = 0f)
      }
      viewModel.setCamera(initialCamera)
      hasInitializedCamera = true
    }
  }

  if (uiState.isLoading) {
    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
      CircularProgressIndicator()
    }
    return
  }

  val meta = uiState.meta
  val page = uiState.currentPage
  if (meta == null || page == null) {
    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
      Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(uiState.errorMessage ?: "ノートを開けませんでした")
        Spacer(Modifier.height(12.dp))
        TextButton(onClick = onBack) { Text("一覧へ戻る") }
      }
    }
    return
  }

  val layerRenderList = remember(page.layers, uiState.layerStrokes) {
    page.layers.map { layer ->
      LayerRenderData(
        id = layer.id,
        isVisible = layer.isVisible,
        opacity = layer.opacity,
        isLocked = layer.isLocked,
        strokes = uiState.layerStrokes[layer.id].orEmpty(),
      )
    }
  }

  val currentBrush = remember(uiState.currentSlot) { uiState.currentSlot.toBrush() }

  // Calculate Audio-to-Ink Sync window & cutoff epoch if an audio clip on this page is active
  val syncClip = uiState.audioClips
    .firstOrNull { it.id == uiState.audioState.activeClipId }
    ?.takeIf { it.pageIndex == uiState.currentPageIndex }
  val audioSyncClipRange = syncClip?.let {
    it.startedAtMs..(it.startedAtMs + it.durationMs + 5_000L)
  }
  val audioSyncCutoffMs = syncClip?.let {
    it.startedAtMs + uiState.audioState.playbackPositionMs
  }

  val viewportCenterWorld = remember(viewportSize, uiState.camera, density) {
    uiState.camera.screenToWorldPoint(Offset(viewportSize.width / 2f, viewportSize.height / 2f), density)
  }

  Scaffold(
    contentWindowInsets = WindowInsets(0, 0, 0, 0),
    snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
  ) { innerPadding ->
    Box(
      modifier = modifier
        .fillMaxSize()
        .padding(innerPadding)
        .onSizeChanged { viewportSize = it },
    ) {
      // 1. Vector Paper / PDF / Infinite Canvas Background
      PaperBackgroundCanvas(
        mode = meta.mode,
        template = meta.template,
        camera = uiState.camera,
        pageWidthDp = page.widthDp,
        pageHeightDp = page.heightDp,
        pageMargin = page.margin,
        pdfBitmap = uiState.pdfBitmap,
        smartInversion = uiState.smartInversion,
      )

      // 2. Low-latency Multi-layer Ink Surface
      DrawingSurface(
        layers = layerRenderList,
        activeLayerId = uiState.activeLayerId,
        activeLayerLocked = uiState.activeLayer?.isLocked == true,
        canvasStrokeRenderer = strokeRenderer,
        currentBrush = currentBrush,
        activeTool = uiState.activeTool,
        camera = uiState.camera,
        smartInversion = uiState.smartInversion,
        stylusOnlyDrawing = uiState.settings.stylusOnlyDrawing,
        audioSyncClipRange = audioSyncClipRange,
        audioSyncCutoffMs = audioSyncCutoffMs,
        onCameraTransform = viewModel::transformCamera,
        onStrokesFinished = viewModel::onStrokesFinished,
        onEraseStart = viewModel::startErase,
        onEraseDrag = { sx, sy -> viewModel.eraseDrag(sx, sy, density) },
        onEraseEnd = viewModel::endErase,
        onLassoStart = viewModel::startLasso,
        onLassoDrag = viewModel::dragLasso,
        onLassoEnd = viewModel::endLasso,
        onShapeStart = viewModel::startShape,
        onShapeDrag = viewModel::dragShape,
        onShapeEnd = viewModel::endShape,
        onTapeStart = viewModel::startTape,
        onTapeDrag = viewModel::dragTape,
        onTapeEnd = viewModel::endTape,
        onVerticalSpaceStart = viewModel::startVerticalSpace,
        onVerticalSpaceDrag = viewModel::dragVerticalSpace,
        onVerticalSpaceEnd = viewModel::endVerticalSpace,
        onLaserPoint = viewModel::pushLaserPoint,
        onTwoFingerTap = viewModel::undo,
        onThreeFingerTap = viewModel::redo,
      )

      // 3. Structured Objects, Memorization Tapes, Tables, Lasso Box, Vertical Space Guide, Laser
      CanvasObjectsOverlay(
        objects = uiState.pageObjects,
        camera = uiState.camera,
        activeTool = uiState.activeTool,
        isReadingMode = uiState.isReadingMode,
        previewShape = uiState.previewShape,
        previewTape = uiState.previewTape,
        lassoWorldPoints = uiState.lassoWorldPoints,
        selectedStrokeBoundsWorld = uiState.selectedStrokeBoundsWorld,
        verticalSpaceGuideYDp = uiState.verticalSpaceGuideYDp,
        verticalSpaceDeltaYDp = uiState.verticalSpaceDeltaYDp,
        laserPoints = uiState.laserPoints,
        laserNowMs = uiState.laserNowMs,
        laserDurationMs = uiState.settings.laserDurationMs,
        onToggleTapeReveal = viewModel::toggleTapeReveal,
        onDeleteTape = viewModel::deleteTape,
        onMoveTextBox = viewModel::moveTextBox,
        onMoveTextBoxEnd = viewModel::commitObjectMove,
        onEditTextBox = { editingTextBox = it },
        onMoveStickyNote = viewModel::moveStickyNote,
        onMoveStickyNoteEnd = viewModel::commitObjectMove,
        onToggleStickyExpand = viewModel::toggleStickyExpand,
        onEditStickyNote = { editingStickyNote = it },
        onMoveTable = viewModel::moveTable,
        onMoveTableEnd = viewModel::commitObjectMove,
        onEditTableCell = { tblId, r, c -> editingTableCell = Triple(tblId, r, c) },
        onDeleteTable = viewModel::deleteTable,
        onDeleteShape = viewModel::deleteShape,
        onMoveLassoSelection = viewModel::moveLassoSelection,
        onMoveLassoSelectionEnd = viewModel::commitLassoMove,
        onDuplicateLassoSelection = viewModel::duplicateLassoSelection,
        onDeleteLassoSelection = viewModel::deleteLassoSelection,
        onClearLassoSelection = viewModel::clearLassoSelection,
      )

      // 4. Top Header & Tool/Pen Dock (hidden in Reading Mode)
      AnimatedVisibility(
        visible = !uiState.isReadingMode,
        modifier = Modifier
          .align(Alignment.TopCenter)
          .statusBarsPadding()
          .padding(horizontal = 12.dp, vertical = 8.dp),
      ) {
        Column(
          verticalArrangement = Arrangement.spacedBy(8.dp),
          horizontalAlignment = Alignment.CenterHorizontally,
        ) {
          EditorTopBar(
            title = meta.title,
            mode = meta.mode,
            hasPdf = meta.hasPdf,
            pageIndex = uiState.currentPageIndex,
            pageCount = uiState.pages.size,
            canUndo = uiState.canUndo,
            canRedo = uiState.canRedo,
            canJumpBack = uiState.jumpBackStack.isNotEmpty(),
            isRecording = uiState.audioState.isRecording,
            layerCount = page.layers.size,
            smartInversion = uiState.smartInversion,
            showTemplateMenu = showTemplateMenu,
            onToggleTemplateMenu = { showTemplateMenu = it },
            onSelectTemplate = {
              viewModel.setTemplate(it)
              showTemplateMenu = false
            },
            onBack = onBack,
            onJumpBack = viewModel::navigateBackFromJump,
            onUndo = viewModel::undo,
            onRedo = viewModel::redo,
            onPrevPage = { viewModel.selectPage(uiState.currentPageIndex - 1) },
            onNextPage = { viewModel.selectPage(uiState.currentPageIndex + 1) },
            onAddPage = viewModel::addPage,
            onOpenInsert = { showInsertSheet = true },
            onOpenAudioAi = { showAudioAiSheet = true },
            onToggleRecord = {
              val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED
              if (granted) viewModel.toggleAudioRecording()
              else audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
            },
            onToggleTimer = viewModel::toggleTimerVisible,
            onToggleSmartInversion = viewModel::toggleSmartInversion,
            onOpenLayers = { showLayerSheet = true },
            onOpenExport = { showExportSheet = true },
            onEnterReadingMode = viewModel::toggleReadingMode,
          )

          EditorToolBar(
            activeTool = uiState.activeTool,
            activeLayerLocked = uiState.activeLayer?.isLocked == true,
            onSelectTool = viewModel::selectTool,
          )
        }
      }

      if (uiState.isReadingMode) {
        Surface(
          modifier = Modifier
            .align(Alignment.TopEnd)
            .statusBarsPadding()
            .padding(16.dp),
          shape = CircleShape,
          tonalElevation = 6.dp,
          shadowElevation = 4.dp,
        ) {
          IconButton(onClick = viewModel::toggleReadingMode) {
            Icon(Icons.Default.FullscreenExit, contentDescription = "閲覧モードを終了")
          }
        }
      }

      // 5. Bottom-Left Dock: Pomodoro Pill (when visible) + Minimal 5-Color Dock (hidden in Reading Mode)
      if (!uiState.isReadingMode) {
        Column(
          modifier = Modifier
            .align(Alignment.BottomStart)
            .navigationBarsPadding()
            .padding(16.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
          horizontalAlignment = Alignment.Start,
        ) {
          if (uiState.pomodoro.isVisible) {
            PomodoroTimerPill(
              state = uiState.pomodoro,
              onToggleRun = viewModel::toggleTimerRunning,
              onReset = viewModel::resetTimer,
              onHide = viewModel::toggleTimerVisible,
            )
          }

          AnimatedVisibility(visible = showBrushQuickPanel && uiState.activeTool == EditorTool.PEN) {
            BrushQuickSettingsCard(
              slot = uiState.currentSlot,
              onUpdate = { tool, sizeDp, alpha ->
                viewModel.updateSelectedPenSlot(toolType = tool, sizeDp = sizeDp, alpha = alpha)
              },
              onClose = { showBrushQuickPanel = false },
            )
          }

          ColorPalettePill(
            recentColors = uiState.settings.recentPenColors,
            selectedColorHex = uiState.currentSlot.colorHex,
            isPenToolActive = uiState.activeTool == EditorTool.PEN,
            onColorClick = { clickedHex ->
              val isSameActiveColor = uiState.activeTool == EditorTool.PEN &&
                (uiState.currentSlot.colorHex and 0xFFFFFFL) == (clickedHex and 0xFFFFFFL)
              if (isSameActiveColor) {
                showBrushQuickPanel = !showBrushQuickPanel
              } else {
                viewModel.selectRecentColor(clickedHex)
                showBrushQuickPanel = false
              }
            },
            onOpenMoreColors = {
              showBrushQuickPanel = false
              showColorPickerSheet = true
            },
          )
        }
      }

      // 6. Bottom-Right Zoom & Fit HUD
      if (!uiState.isReadingMode) {
        ZoomHudPill(
          zoom = uiState.camera.zoom,
          activeLayerName = uiState.activeLayer?.name.orEmpty(),
          activeLayerLocked = uiState.activeLayer?.isLocked == true,
          onZoomOut = {
            viewModel.adjustZoom(0.8f, Offset(viewportSize.width / 2f, viewportSize.height / 2f))
          },
          onZoomIn = {
            viewModel.adjustZoom(1.25f, Offset(viewportSize.width / 2f, viewportSize.height / 2f))
          },
          onResetFit = {
            val nextCamera = if (meta.mode == NotebookMode.PAGED) {
              CanvasCamera.fitPageToViewport(
                viewportWidthPx = viewportSize.width.toFloat(),
                viewportHeightPx = viewportSize.height.toFloat(),
                pageWidthDp = page.totalWidthDp,
                pageHeightDp = page.totalHeightDp,
                density = density,
                paddingPx = 48f * density,
              )
            } else {
              CanvasCamera(zoom = 1f, panX = 0f, panY = 0f)
            }
            viewModel.setCamera(nextCamera)
          },
          modifier = Modifier
            .align(Alignment.BottomEnd)
            .navigationBarsPadding()
            .padding(16.dp),
        )
      }
    }
  }

  // Sheets & Dialogs
  if (showColorPickerSheet) {
    ColorPickerSheet(
      currentColorHex = uiState.currentSlot.colorHex,
      onDismiss = { showColorPickerSheet = false },
      onColorSelected = { chosenHex ->
        viewModel.addAndSelectColor(chosenHex)
      },
    )
  }

  if (showLayerSheet) {
    LayerManagerSheet(
      layers = page.layers,
      activeLayerId = uiState.activeLayerId,
      canRestoreLayer = uiState.canRestoreLayer,
      onDismiss = { showLayerSheet = false },
      onSelectLayer = viewModel::selectLayer,
      onAddLayer = viewModel::addLayer,
      onToggleVisibility = viewModel::toggleLayerVisibility,
      onToggleLock = viewModel::toggleLayerLock,
      onOpacityChange = viewModel::setLayerOpacity,
      onDeleteLayer = viewModel::deleteLayer,
      onRestoreLayer = viewModel::restoreLastDeletedLayer,
    )
  }

  if (showInsertSheet) {
    InsertAndPageToolsSheet(
      selectedShapeType = uiState.selectedShapeType,
      currentMargin = page.margin,
      bookmarks = uiState.bookmarks,
      onDismiss = { showInsertSheet = false },
      onSelectShapeType = viewModel::selectShapeType,
      onAddTextBox = { viewModel.addTextBox("テキスト", viewportCenterWorld) },
      onAddStickyNote = { viewModel.addStickyNote("付箋メモ", "", viewportCenterWorld) },
      onAddTable = { r, c -> viewModel.addTable(r, c, viewportCenterWorld) },
      onAddBookmark = { label -> viewModel.addBookmark(label, viewportCenterWorld) },
      onJumpToBookmark = { bm ->
        viewModel.jumpToBookmark(bm, viewportSize.width.toFloat(), viewportSize.height.toFloat(), density)
      },
      onDeleteBookmark = viewModel::deleteBookmark,
      onUpdateMargin = viewModel::updatePageMargin,
    )
  }

  if (showAudioAiSheet) {
    AudioAndAiSheet(
      audioState = uiState.audioState,
      clips = uiState.audioClips,
      hasApiKey = uiState.settings.geminiApiKey.isNotBlank(),
      aiBusy = uiState.aiBusy,
      aiResponseText = uiState.aiResponseText,
      onDismiss = { showAudioAiSheet = false },
      onToggleRecord = {
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
          PackageManager.PERMISSION_GRANTED
        if (granted) viewModel.toggleAudioRecording()
        else audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
      },
      onPlayClip = viewModel::playAudioClip,
      onTogglePause = viewModel::toggleAudioPause,
      onSeek = viewModel::seekAudio,
      onStopPlayback = viewModel::stopAudioPlayback,
      onDeleteClip = viewModel::deleteAudioClip,
      onTranscribeClip = viewModel::transcribeAndSummarizeClip,
      onRunAiPagePrompt = viewModel::runAiPageAnalysis,
      onInsertAiTextToPage = { txt -> viewModel.addTextBox(txt, viewportCenterWorld) },
    )
  }

  if (showExportSheet) {
    ExportSheet(
      onDismiss = { showExportSheet = false },
      onExportPdf = { bg, tapes, q ->
        pendingPdfExportOpts = Triple(bg, tapes, q)
        pdfCreateLauncher.launch("${meta.title}.pdf")
      },
      onExportPng = { bg, tapes ->
        pendingPngExportOpts = bg to tapes
        pngCreateLauncher.launch("${meta.title}_P${uiState.currentPageIndex + 1}.png")
      },
      onExportBackup = {
        backupCreateLauncher.launch("${meta.title}.mynote.zip")
      },
      onSharePdfToDrive = { bg, tapes, q ->
        val tmpFile = GoogleDriveShareHelper.createTempExportFile(context, "${meta.title}.pdf")
        viewModel.exportNotebookPdfToFile(tmpFile, bg, tapes, q) { ok ->
          if (ok) {
            GoogleDriveShareHelper.shareFileToGoogleDrive(
              context = context,
              file = tmpFile,
              mimeType = "application/pdf",
              title = "${meta.title}.pdf",
            )
          }
        }
      },
      onShareBackupToDrive = {
        val tmpFile = GoogleDriveShareHelper.createTempExportFile(context, "${meta.title}.mynote.zip")
        viewModel.exportBackupZipToFile(tmpFile) { ok ->
          if (ok) {
            GoogleDriveShareHelper.shareFileToGoogleDrive(
              context = context,
              file = tmpFile,
              mimeType = "application/zip",
              title = "${meta.title}.mynote.zip",
            )
          }
        }
      },
    )
  }

  editingTextBox?.let { tb ->
    EditTextBoxDialog(
      item = tb,
      onDismiss = { editingTextBox = null },
      onSave = {
        editingTextBox = null
        viewModel.updateTextBox(it)
      },
      onDelete = {
        editingTextBox = null
        viewModel.deleteTextBox(tb.id)
      },
    )
  }

  editingStickyNote?.let { sn ->
    EditStickyNoteDialog(
      item = sn,
      onDismiss = { editingStickyNote = null },
      onSave = {
        editingStickyNote = null
        viewModel.updateStickyNote(it)
      },
      onDelete = {
        editingStickyNote = null
        viewModel.deleteStickyNote(sn.id)
      },
    )
  }

  editingTableCell?.let { (tblId, r, c) ->
    val currentVal = uiState.pageObjects.tables.firstOrNull { it.id == tblId }
      ?.let { it.cells.getOrNull(r * it.cols + c) }.orEmpty()
    EditTableCellDialog(
      initialValue = currentVal,
      row = r,
      col = c,
      onDismiss = { editingTableCell = null },
      onSave = { newVal ->
        editingTableCell = null
        viewModel.updateTableCell(tblId, r, c, newVal)
      },
    )
  }
}

@Composable
private fun EditorTopBar(
  title: String,
  mode: NotebookMode,
  hasPdf: Boolean,
  pageIndex: Int,
  pageCount: Int,
  canUndo: Boolean,
  canRedo: Boolean,
  canJumpBack: Boolean,
  isRecording: Boolean,
  layerCount: Int,
  smartInversion: Boolean,
  showTemplateMenu: Boolean,
  onToggleTemplateMenu: (Boolean) -> Unit,
  onSelectTemplate: (PaperTemplate) -> Unit,
  onBack: () -> Unit,
  onJumpBack: () -> Unit,
  onUndo: () -> Unit,
  onRedo: () -> Unit,
  onPrevPage: () -> Unit,
  onNextPage: () -> Unit,
  onAddPage: () -> Unit,
  onOpenInsert: () -> Unit,
  onOpenAudioAi: () -> Unit,
  onToggleRecord: () -> Unit,
  onToggleTimer: () -> Unit,
  onToggleSmartInversion: () -> Unit,
  onOpenLayers: () -> Unit,
  onOpenExport: () -> Unit,
  onEnterReadingMode: () -> Unit,
) {
  Surface(
    shape = RoundedCornerShape(18.dp),
    tonalElevation = 4.dp,
    shadowElevation = 4.dp,
    modifier = Modifier.fillMaxWidth(),
  ) {
    Row(
      modifier = Modifier
        .horizontalScroll(rememberScrollState())
        .padding(horizontal = 6.dp, vertical = 2.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      IconButton(onClick = onBack) {
        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "戻る")
      }

      if (canJumpBack) {
        IconButton(onClick = onJumpBack) {
          Icon(
            Icons.AutoMirrored.Filled.Reply,
            contentDescription = "ジャンプ元へ戻る",
            tint = MaterialTheme.colorScheme.primary,
          )
        }
      }

      Text(
        text = title,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.SemiBold,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.padding(end = 6.dp),
      )

      IconButton(onClick = onUndo, enabled = canUndo) {
        Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = "元に戻す")
      }
      IconButton(onClick = onRedo, enabled = canRedo) {
        Icon(Icons.AutoMirrored.Filled.Redo, contentDescription = "やり直し")
      }

      if (mode == NotebookMode.PAGED) {
        IconButton(onClick = onPrevPage, enabled = pageIndex > 0) {
          Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "前のページ")
        }
        Text("${pageIndex + 1}/$pageCount", style = MaterialTheme.typography.labelLarge)
        IconButton(onClick = onNextPage, enabled = pageIndex < pageCount - 1) {
          Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "次のページ")
        }
        IconButton(onClick = onAddPage) {
          Icon(Icons.AutoMirrored.Filled.NoteAdd, contentDescription = "ページ追加")
        }
      }

      IconButton(onClick = onOpenInsert) {
        Icon(Icons.Default.AddBox, contentDescription = "挿入・余白・抜粋")
      }

      IconButton(onClick = onToggleRecord) {
        Icon(
          Icons.Default.Mic,
          contentDescription = "音声録音",
          tint = if (isRecording) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
        )
      }

      IconButton(onClick = onOpenAudioAi) {
        Icon(Icons.Default.AutoAwesome, contentDescription = "AI・音声同期")
      }

      IconButton(onClick = onToggleTimer) {
        Icon(Icons.Default.Timer, contentDescription = "集中タイマー")
      }

      if (!hasPdf) {
        Box {
          IconButton(onClick = { onToggleTemplateMenu(true) }) {
            Icon(Icons.Default.GridOn, contentDescription = "用紙テンプレート")
          }
          DropdownMenu(
            expanded = showTemplateMenu,
            onDismissRequest = { onToggleTemplateMenu(false) },
          ) {
            PaperTemplate.entries.forEach { template ->
              DropdownMenuItem(
                text = { Text(template.displayName) },
                onClick = { onSelectTemplate(template) },
              )
            }
          }
        }
      }

      IconButton(onClick = onToggleSmartInversion) {
        Icon(
          imageVector = if (smartInversion) Icons.Default.LightMode else Icons.Default.DarkMode,
          contentDescription = "スマート反転",
          tint = if (smartInversion) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
        )
      }

      IconButton(onClick = onOpenLayers) {
        BadgedBox(badge = { Badge { Text("$layerCount") } }) {
          Icon(Icons.Default.Layers, contentDescription = "レイヤー")
        }
      }

      IconButton(onClick = onOpenExport) {
        Icon(Icons.Default.FileDownload, contentDescription = "書き出し")
      }

      IconButton(onClick = onEnterReadingMode) {
        Icon(Icons.Default.Fullscreen, contentDescription = "閲覧モード")
      }
    }
  }
}

@Composable
private fun EditorToolBar(
  activeTool: EditorTool,
  activeLayerLocked: Boolean,
  onSelectTool: (EditorTool) -> Unit,
) {
  Surface(
    shape = RoundedCornerShape(22.dp),
    tonalElevation = 4.dp,
    shadowElevation = 4.dp,
  ) {
    Row(
      modifier = Modifier
        .horizontalScroll(rememberScrollState())
        .padding(horizontal = 10.dp, vertical = 6.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      ToolChip(activeTool == EditorTool.PEN, Icons.Default.Edit, "ペン") { onSelectTool(EditorTool.PEN) }
      ToolChip(activeTool == EditorTool.ERASER, Icons.Default.AutoFixNormal, "消去") { onSelectTool(EditorTool.ERASER) }
      ToolChip(activeTool == EditorTool.LASSO, Icons.Default.Gesture, "なげなわ") { onSelectTool(EditorTool.LASSO) }
      ToolChip(activeTool == EditorTool.SHAPE, Icons.Default.Category, "図形") { onSelectTool(EditorTool.SHAPE) }
      ToolChip(activeTool == EditorTool.TAPE, Icons.Default.VisibilityOff, "テープ") { onSelectTool(EditorTool.TAPE) }
      ToolChip(activeTool == EditorTool.VERTICAL_SPACE, Icons.Default.UnfoldMore, "縦余白") { onSelectTool(EditorTool.VERTICAL_SPACE) }
      ToolChip(activeTool == EditorTool.LASER, Icons.Default.Flare, "レーザー") { onSelectTool(EditorTool.LASER) }
      ToolChip(activeTool == EditorTool.PAN, Icons.Default.PanTool, "移動") { onSelectTool(EditorTool.PAN) }

      if (activeLayerLocked) {
        Text(
          text = "ロック中",
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.error,
          modifier = Modifier.padding(horizontal = 6.dp),
        )
      }
    }
  }
}

@Composable
private fun ColorPalettePill(
  recentColors: List<Long>,
  selectedColorHex: Long,
  isPenToolActive: Boolean,
  onColorClick: (Long) -> Unit,
  onOpenMoreColors: () -> Unit,
) {
  val palette = recentColors.take(5)
  Surface(
    shape = RoundedCornerShape(26.dp),
    tonalElevation = 5.dp,
    shadowElevation = 5.dp,
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      palette.forEach { hex ->
        val selected = isPenToolActive && (selectedColorHex and 0xFFFFFFL) == (hex and 0xFFFFFFL)
        Box(
          contentAlignment = Alignment.Center,
          modifier = Modifier
            .size(32.dp)
            .clip(CircleShape)
            .then(
              if (selected) {
                Modifier.border(2.5.dp, MaterialTheme.colorScheme.primary, CircleShape)
              } else {
                Modifier
              },
            )
            .clickable { onColorClick(hex) }
            .padding(3.dp),
        ) {
          Box(
            modifier = Modifier
              .fillMaxSize()
              .clip(CircleShape)
              .background(Color(hex))
              .border(1.dp, Color.Gray.copy(alpha = 0.45f), CircleShape),
          )
        }
      }

      Surface(
        onClick = onOpenMoreColors,
        shape = CircleShape,
        color = MaterialTheme.colorScheme.secondaryContainer,
        modifier = Modifier.size(30.dp),
      ) {
        Box(contentAlignment = Alignment.Center) {
          Icon(
            imageVector = Icons.Default.Add,
            contentDescription = "その他の色を追加",
            modifier = Modifier.size(18.dp),
          )
        }
      }
    }
  }
}

@Composable
private fun BrushQuickSettingsCard(
  slot: PenSlot,
  onUpdate: (tool: PenToolType?, sizeDp: Float?, alpha: Float?) -> Unit,
  onClose: () -> Unit,
) {
  Surface(
    shape = RoundedCornerShape(18.dp),
    tonalElevation = 6.dp,
    shadowElevation = 6.dp,
    modifier = Modifier.widthIn(min = 240.dp, max = 310.dp),
  ) {
    Column(
      modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Text(
          text = "太さ: ${((slot.sizeDp * 10).roundToInt() / 10f)} dp",
          style = MaterialTheme.typography.labelLarge,
          fontWeight = FontWeight.Bold,
        )
        TextButton(onClick = onClose) {
          Text("閉じる", style = MaterialTheme.typography.labelSmall)
        }
      }
      Slider(
        value = slot.sizeDp,
        onValueChange = { onUpdate(null, it, null) },
        valueRange = 0.8f..32f,
      )
      Row(
        modifier = Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        PenToolType.entries.forEach { type ->
          FilterChip(
            selected = slot.toolType == type,
            onClick = { onUpdate(type, null, null) },
            label = { Text(type.displayName, style = MaterialTheme.typography.labelSmall) },
          )
        }
      }
      Text(
        text = "不透明度: ${(slot.alpha * 100).roundToInt()}%",
        style = MaterialTheme.typography.labelSmall,
      )
      Slider(
        value = slot.alpha,
        onValueChange = { onUpdate(null, null, it) },
        valueRange = 0.1f..1f,
      )
    }
  }
}

@Composable
private fun ToolChip(
  selected: Boolean,
  icon: ImageVector,
  label: String,
  onClick: () -> Unit,
) {
  FilterChip(
    selected = selected,
    onClick = onClick,
    leadingIcon = { Icon(icon, contentDescription = label, modifier = Modifier.size(16.dp)) },
    label = { Text(label, style = MaterialTheme.typography.labelMedium) },
  )
}

@Composable
private fun ZoomHudPill(
  zoom: Float,
  activeLayerName: String,
  activeLayerLocked: Boolean,
  onZoomOut: () -> Unit,
  onZoomIn: () -> Unit,
  onResetFit: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Surface(
    modifier = modifier,
    shape = RoundedCornerShape(24.dp),
    tonalElevation = 4.dp,
    shadowElevation = 4.dp,
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      if (activeLayerName.isNotEmpty()) {
        Text(
          text = if (activeLayerLocked) "$activeLayerName (Lock)" else activeLayerName,
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.padding(end = 8.dp),
        )
      }
      IconButton(onClick = onZoomOut, modifier = Modifier.size(32.dp)) {
        Icon(Icons.Default.ZoomOut, contentDescription = "縮小", modifier = Modifier.size(18.dp))
      }
      Text(
        text = "${(zoom * 100).roundToInt()}%",
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.Medium,
        modifier = Modifier.padding(horizontal = 6.dp),
      )
      IconButton(onClick = onZoomIn, modifier = Modifier.size(32.dp)) {
        Icon(Icons.Default.ZoomIn, contentDescription = "拡大", modifier = Modifier.size(18.dp))
      }
      IconButton(onClick = onResetFit, modifier = Modifier.size(32.dp)) {
        Icon(Icons.Default.CenterFocusStrong, contentDescription = "全体表示", modifier = Modifier.size(18.dp))
      }
    }
  }
}
