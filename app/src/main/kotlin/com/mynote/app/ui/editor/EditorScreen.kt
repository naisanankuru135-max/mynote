package com.mynote.app.ui.editor

import com.mynote.app.data.inkTime
import kotlinx.coroutines.launch
import com.mynote.app.data.effectiveFingerMode

import android.Manifest
import android.app.Activity
import android.app.Application
import android.content.ClipDescription
import android.content.Intent
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.draganddrop.dragAndDropTarget
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import com.mynote.app.data.EraserMode
import com.mynote.app.data.EraserSize
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.NoteAdd
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Reply
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.automirrored.filled.ViewSidebar
import androidx.compose.material.icons.filled.AccountTree
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.AddBox
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.AutoFixNormal
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Colorize
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.Flare
import androidx.compose.material.icons.filled.FormatColorFill
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.Gesture
import androidx.compose.material.icons.filled.GridOn
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.OpenWith
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PanTool
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Straighten
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.filled.UnfoldMore
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.Waves
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material.icons.filled.ZoomOut
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.toRect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.withSaveLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.graphics.withSave
import androidx.core.net.toUri
import androidx.ink.brush.StockBrushes
import androidx.ink.rendering.android.canvas.CanvasStrokeRenderer
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.google.mlkit.vision.documentscanner.GmsDocumentScannerOptions
import com.google.mlkit.vision.documentscanner.GmsDocumentScanning
import com.google.mlkit.vision.documentscanner.GmsDocumentScanningResult
import com.mynote.app.data.AmbientSoundMode
import com.mynote.app.data.EditorEditLayerMode
import com.mynote.app.data.FingerTouchMode
import com.mynote.app.data.GoogleDriveShareHelper
import com.mynote.app.data.NormalizedPoint
import com.mynote.app.data.NotebookMode
import com.mynote.app.data.NotebookRepository
import com.mynote.app.data.PageLayoutMode
import com.mynote.app.ui.PanelAction
import com.mynote.app.data.PaperTemplate
import com.mynote.app.data.PenCaseProfile
import com.mynote.app.data.PenSlot
import com.mynote.app.data.PenToolType
import com.mynote.app.data.ShapeItem
import com.mynote.app.data.ShapeType
import com.mynote.app.data.StickyNoteItem
import com.mynote.app.data.StrokeTransform
import com.mynote.app.data.TextBoxItem
import com.mynote.app.data.TimedStroke
import androidx.compose.foundation.focusable
import androidx.compose.runtime.movableContentOf
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draganddrop.DragAndDropEvent
import androidx.compose.ui.draganddrop.DragAndDropTarget
import androidx.compose.ui.draganddrop.mimeTypes
import androidx.compose.ui.draganddrop.toAndroidDragEvent
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import android.graphics.Bitmap
import com.mynote.app.data.ObjectAlignMode
import com.mynote.app.data.PageMeta
import com.mynote.app.data.PageObjects
import com.mynote.app.data.PaperTexture
import com.mynote.app.data.ToolbarSkin
import com.mynote.app.data.rememberFoldHingeState
import com.mynote.app.data.StylusButtonAction
import com.mynote.app.data.TapeItem
import com.mynote.app.data.ToolbarPosition
import androidx.compose.ui.input.pointer.pointerInput
import kotlinx.coroutines.flow.first
import com.mynote.app.data.canPreview
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.layout.BoxWithConstraints
import android.net.Uri
import com.mynote.app.data.CanvasSnapEngine
import com.mynote.app.data.FsrsRating
import java.io.File
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
fun EditorScreen(
  notebookId: String,
  repository: NotebookRepository,
  onBack: () -> Unit,
  modifier: Modifier = Modifier,
  initialPageIndex: Int = 0,
  onOpenNotebook: (targetNotebookId: String, pageIndex: Int) -> Unit = { _, _ -> },
) {
  var secondaryActive by remember(notebookId) { mutableStateOf(false) }
  fun Modifier.trackPane(second: Boolean) = pointerInput(second) {
    awaitPointerEventScope {
      while (true) {
        val event = awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial)
        if (event.type == androidx.compose.ui.input.pointer.PointerEventType.Press) secondaryActive = second
      }
    }
  }
  val paneContext=androidx.compose.ui.platform.LocalContext.current
  val panes=remember(notebookId){PaneSession(paneContext,notebookId)}
  var splitSecondaryNotebookId by panes.secondary
  LaunchedEffect(panes){
    val requested=panes.requested ?:return@LaunchedEffect
    panes.prefs.edit().remove("launch").apply()
    repository.refreshNotebooks()
    val folders=repository.folders.first().associateBy{it.id}
    val second=requested.substringAfter('|')
    if(second!=notebookId && repository.notebooks.first().any{it.id==second&&it.canPreview(folders)}){
      panes.reversed=panes.prefs.getBoolean("reverse$requested",false)
      panes.linked=panes.prefs.getBoolean("linked$requested",false)
      splitSecondaryNotebookId=second
    }
  }
  var splitWarningMessage by remember { mutableStateOf<String?>(null) }
  val density = LocalDensity.current.density
  val isLandscape = (LocalWindowInfo.current.containerSize.width / density) >= 720f

  val requestSplit: (String) -> Unit = { targetId ->
    if (targetId == notebookId) {
      splitWarningMessage = "同じノートを左右分割で同時に開くことはできません（競合防止）"
    } else {
      splitSecondaryNotebookId = targetId
    }
  }

  val primaryPane = remember(notebookId, initialPageIndex) {
    movableContentOf<Modifier> { paneMod ->
      SingleEditorPane(
        notebookId = notebookId,
        initialPageIndex = initialPageIndex,
        repository = repository,
        onBack = onBack,
        onOpenNotebook = onOpenNotebook,
        onRequestSplitNote = requestSplit,
        panes=panes,
        paneKey = "primary",
        modifier = paneMod,
      )
    }
  }

  val secondaryId = splitSecondaryNotebookId
  val secondaryPane = remember(secondaryId) {
    if (secondaryId != null) {
      movableContentOf<Modifier> { paneMod ->
        SingleEditorPane(
          notebookId = secondaryId,
          initialPageIndex = 0,
          repository = repository,
          onBack = { splitSecondaryNotebookId = null },
          onOpenNotebook = onOpenNotebook,
          onRequestSplitNote = requestSplit,
          panes=panes,
          paneKey = "secondary",
          modifier = paneMod,
        )
      }
    } else null
  }

  Box(modifier = modifier.fillMaxSize()) {
    if (secondaryId != null && secondaryPane != null) {
      val firstPane=if(panes.reversed)secondaryPane else primaryPane
      val secondPane=if(panes.reversed)primaryPane else secondaryPane
      if (isLandscape) {
        Row(modifier = Modifier.fillMaxSize()) {
          Box(modifier = Modifier.weight(1f).fillMaxHeight().clipToBounds()) {
            firstPane(Modifier.fillMaxSize().trackPane(panes.reversed).border(2.dp,if (!secondaryActive) MaterialTheme.colorScheme.primary else Color.Transparent, RoundedCornerShape(6.dp)))
          }
          Box(modifier = Modifier.width(2.dp).fillMaxHeight().background(MaterialTheme.colorScheme.outlineVariant))
          Box(modifier = Modifier.weight(1f).fillMaxHeight().clipToBounds()) {
            secondPane(Modifier.fillMaxSize().trackPane(!panes.reversed).border(2.dp, if (secondaryActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(6.dp)))
          }
        }
      } else {
        Column(modifier = Modifier.fillMaxSize()) {
          Box(modifier = Modifier.weight(1f).fillMaxWidth().clipToBounds()) {
            firstPane(Modifier.fillMaxSize().trackPane(panes.reversed).border(2.dp,if (!secondaryActive) MaterialTheme.colorScheme.primary else Color.Transparent, RoundedCornerShape(6.dp)))
          }
          Box(modifier = Modifier.height(2.dp).fillMaxWidth().background(MaterialTheme.colorScheme.outlineVariant))
          Box(modifier = Modifier.weight(1f).fillMaxWidth().clipToBounds()) {
            secondPane(Modifier.fillMaxSize().trackPane(!panes.reversed).border(2.dp, if (secondaryActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(6.dp)))
          }
        }
      }
    } else {
      primaryPane(Modifier.fillMaxSize())
    }

    splitWarningMessage?.let { warn ->
      AlertDialog(
        onDismissRequest = { splitWarningMessage = null },
        title = { Text("画面分割の注意") },
        text = { Text(warn) },
        confirmButton = {
          TextButton(onClick = { splitWarningMessage = null }) { Text("OK") }
        },
      )
    }
  }
}

@Composable
private fun SingleEditorPane(
  panes:PaneSession,
  notebookId: String,
  initialPageIndex: Int,
  repository: NotebookRepository,
  onBack: () -> Unit,
  onOpenNotebook: (targetNotebookId: String, pageIndex: Int) -> Unit,
  onRequestSplitNote: (String) -> Unit,
  paneKey: String = "primary",
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  val app = context.applicationContext as Application
  val isSystemDark = isSystemInDarkTheme()
  // Verify the native renderer before starting loads or scheduling any editor saves.
  val strokeRenderer = remember {
    try {
      CanvasStrokeRenderer.create()
    } catch (error: LinkageError) {
      android.util.Log.e("MyNote", "Unable to load AndroidX Ink", error)
      null
    }
  }
  if (strokeRenderer == null) {
    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
      Column(Modifier.padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text("手書き機能を起動できませんでした")
        Text("ノートは変更していません。アプリを再起動して、もう一度お試しください。")
        TextButton(onClick = onBack) { Text("一覧へ戻る") }
      }
    }
    return
  }
  val viewModel: EditorViewModel = viewModel(
    key = "editor_${notebookId}_${initialPageIndex}_$paneKey",
    factory = EditorViewModel.Factory(app, repository, notebookId, initialPageIndex, isSystemDark),
  )

  var documentHeaderHeight by remember(notebookId){mutableStateOf(0)}
  var documentInk by androidx.compose.runtime.saveable.rememberSaveable(notebookId){mutableStateOf(false)}
  val savedState by viewModel.uiState.collectAsStateWithLifecycle()
  var tapeControls by remember(savedState.currentPage?.id){mutableStateOf(false)}
  var peeking by remember(tapeControls){mutableStateOf(false)}
  val uiState=if(peeking) savedState.copy(pageObjects=savedState.pageObjects.tapeState(null,true)) else savedState
  TrackPanes(panes,notebookId,viewModel)
  val density = LocalDensity.current.density
  val snackbarHostState = remember { SnackbarHostState() }

  var viewportSize by remember { mutableStateOf(IntSize.Zero) }
  val blockedLayer = uiState.activeLayer?.takeIf {
    (it.isLocked || !it.isVisible) && !uiState.isReadingMode && uiState.activeTool == EditorTool.PEN &&
      uiState.editLayerMode == EditorEditLayerMode.CONTENT && (uiState.meta?.mode != NotebookMode.DOCUMENT || documentInk)
  }
  var blockedPoint by remember(blockedLayer?.id, blockedLayer?.isLocked, uiState.currentPageIndex) {
    mutableStateOf<androidx.compose.ui.geometry.Offset?>(null)
  }
  var hasInitializedCamera by remember(notebookId) { mutableStateOf(false) }

  var showBrushQuickPanel by remember { mutableStateOf(false) }
  var showTabs by remember { mutableStateOf(false) }
  var organizePens by remember { mutableStateOf(false) }
  val writingRail = remember(notebookId, density, viewportSize) { WritingRail(12f * density) }
  val onRailProximity: (Offset?) -> Unit = writingRail::move
  var showZoomControls by remember { mutableStateOf(false) }
  var muteGuide by remember{mutableStateOf(false)}
  var verticalGuide by androidx.compose.runtime.saveable.rememberSaveable{mutableStateOf(false)}
  var millimeterRuler by androidx.compose.runtime.saveable.rememberSaveable{mutableStateOf(false)}
  var guideWidth by androidx.compose.runtime.saveable.rememberSaveable{mutableStateOf(76)}
  LaunchedEffect(muteGuide){if(muteGuide){kotlinx.coroutines.delay(1600);muteGuide=false}}
  val onWritingStart: () -> Unit = {
    if(uiState.settings.readingRulerEnabled)muteGuide=true
    showTabs = false
    showZoomControls = false
    showBrushQuickPanel = false
    viewModel.startWritingFocus()
  }
  var showColorPickerSheet by remember { mutableStateOf(false) }
  var showPenCustomizerSheet by remember { mutableStateOf(false) }
  var isEyedropperActive by remember { mutableStateOf(false) }
  var showLayerSheet by remember { mutableStateOf(false) }

  var officeTarget by androidx.compose.runtime.saveable.rememberSaveable{mutableStateOf("")}
  var choosePdfImage by androidx.compose.runtime.saveable.rememberSaveable{mutableStateOf(false)}
  var showInsertSheet by androidx.compose.runtime.saveable.rememberSaveable(notebookId) { mutableStateOf(false) }
  var showAudioAiSheet by remember { mutableStateOf(false) }
  var exportIds by remember(notebookId) { mutableStateOf(emptySet<String>()) }
  var showExportSheet by androidx.compose.runtime.saveable.rememberSaveable(notebookId) { mutableStateOf(false) }
  var showPageOverviewSheet by remember { mutableStateOf(false) }
  var showSearchSheet by remember { mutableStateOf(false) }
  var showGeminiStudioSheet by remember { mutableStateOf(false) }
  var showTimelapseSheet by remember { mutableStateOf(false) }
  var showMoreMenuSheet by androidx.compose.runtime.saveable.rememberSaveable(notebookId) { mutableStateOf(false) }
  var compareCovers by remember(notebookId){mutableStateOf(false)}
  var confirmCover by remember { mutableStateOf(false) }
  var returnToDirectory by androidx.compose.runtime.saveable.rememberSaveable(notebookId) { mutableStateOf<String?>(null) }
  var activeV35Dialog by androidx.compose.runtime.saveable.rememberSaveable(notebookId) { mutableStateOf<String?>(null) }
  var activeV40Dialog by androidx.compose.runtime.saveable.rememberSaveable(notebookId) { mutableStateOf<String?>(null) }
  LaunchedEffect(activeV35Dialog,activeV40Dialog) {
    if (activeV35Dialog == null && activeV40Dialog == null) returnToDirectory = null
  }
  var ankiCopy by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
  var pendingExportTileSize by remember { mutableStateOf(com.mynote.app.data.InfiniteTileSize.A4_PORTRAIT) }
  var activeVideoUri by remember { mutableStateOf("") }
  var activeVideoSeekMs by remember { mutableStateOf(0L) }
  var perspectiveWarpDialogOpen by remember { mutableStateOf(false) }
  var hasCalendarPermission by remember {
    mutableStateOf(
      ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED &&
        ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_CALENDAR) == PackageManager.PERMISSION_GRANTED,
    )
  }
  var viewingAngle by androidx.compose.runtime.saveable.rememberSaveable(notebookId){mutableStateOf(0)}
  var colorsDialog by remember{mutableStateOf(false)}
  var inversePhoto by androidx.compose.runtime.saveable.rememberSaveable(notebookId){mutableStateOf(false)}
  var inverseText by androidx.compose.runtime.saveable.rememberSaveable(notebookId){mutableStateOf(false)}
  var showReferences by remember(notebookId){mutableStateOf(false)}
  val webSession=androidx.compose.runtime.saveable.rememberSaveableStateHolder()
  val studyHolder=androidx.compose.runtime.saveable.rememberSaveableStateHolder()
  var showStudy by androidx.compose.runtime.saveable.rememberSaveable(notebookId){mutableStateOf(false)}
  var showSplitPicker by remember { mutableStateOf(false) }
  var showPaperStudioSheet by androidx.compose.runtime.saveable.rememberSaveable(notebookId) { mutableStateOf(false) }
  var showCopyPageNotebookDialog by remember { mutableStateOf(false) }
  var choosePolygon by remember { mutableStateOf(false) }
  var marginScope by androidx.compose.runtime.saveable.rememberSaveable{mutableStateOf(false)}
  var showExtractPdfDialog by remember { mutableStateOf(false) }
  var extractSource by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("") }
  var pendingExtractPages by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(listOf<Int>()) }
  var mirrorPresentation by remember { mutableStateOf<ExternalMirrorPresentation?>(null) }

  val lifecycleOwner = LocalLifecycleOwner.current
  DisposableEffect(lifecycleOwner, viewModel) {
    val observer = LifecycleEventObserver { _, event ->
      if (event == Lifecycle.Event.ON_PAUSE) {
        viewModel.flushPendingPersistence()
      }
    }
    lifecycleOwner.lifecycle.addObserver(observer)
    onDispose {
      lifecycleOwner.lifecycle.removeObserver(observer)
      mirrorPresentation?.dismiss()
      mirrorPresentation = null
    }
  }

  LaunchedEffect(
    mirrorPresentation,
    uiState.meta,
    uiState.currentPage,
    uiState.layerStrokes,
    uiState.pageObjects,
    uiState.laserPoints,
    uiState.laserNowMs,
    uiState.pdfBitmap,
  ) {
    mirrorPresentation?.updateContent(
      meta = uiState.meta,
      page = uiState.currentPage,
      layers = uiState.currentPage?.layers.orEmpty(),
      strokesByLayer = uiState.layerStrokes,
      objects = uiState.pageObjects.copy(tapes=uiState.pageObjects.tapes.map { it.copy(isRevealed=false) }),
      laserPoints = uiState.laserPoints,
      laserNowMs = uiState.laserNowMs,
      laserDurationMs = uiState.settings.laserDurationMs,
      pdfBitmap = uiState.pdfBitmap,
      resolveMediaFile = viewModel::resolveMediaFilePath,
      fontDir = viewModel.resolveFontDir(),
    )
  }

  LaunchedEffect(uiState.activeTool) {
    if (uiState.activeTool != EditorTool.PEN) {
      showBrushQuickPanel = false
    }
  }

  val pdfSaver = androidx.compose.runtime.saveable.Saver<com.mynote.app.data.PdfExportOptions, String>(
    save = { kotlinx.serialization.json.Json.encodeToString(com.mynote.app.data.PdfExportOptions.serializer(), it) },
    restore = { kotlinx.serialization.json.Json.decodeFromString(com.mynote.app.data.PdfExportOptions.serializer(), it) })
  var pendingPdfExportOpts by androidx.compose.runtime.saveable.rememberSaveable(notebookId, stateSaver = pdfSaver) {
    mutableStateOf(com.mynote.app.data.PdfExportOptions())
  }
  var pendingPngExportOpts by androidx.compose.runtime.saveable.rememberSaveable(notebookId) { mutableStateOf(true to false) }
  var pendingPngPage by androidx.compose.runtime.saveable.rememberSaveable(notebookId) { mutableStateOf<String?>(null) }
  var retryOutput by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("") }
  fun output(uri: android.net.Uri, kind: String): java.io.OutputStream? {
    val stream = try { context.contentResolver.openOutputStream(uri) } catch (_: Exception) { null }
    if (stream == null) retryOutput = kind
    return stream
  }

  var editingTextBox by remember { mutableStateOf<TextBoxItem?>(null) }
  var editingStickyNote by remember { mutableStateOf<StickyNoteItem?>(null) }
  var editingTableCell by remember { mutableStateOf<Triple<String, Int, Int>?>(null) }
  var editingObjectPageIndex by remember { mutableStateOf<Int?>(null) }
  var editingShapeLabel by remember { mutableStateOf<ShapeItem?>(null) }
  var editingTapeLabel by remember { mutableStateOf<TapeItem?>(null) }
  var isSpeechPermissionPending by remember { mutableStateOf(false) }

  BackHandler {
    when {
      showBrushQuickPanel -> showBrushQuickPanel = false
      showTabs -> showTabs = false
      showZoomControls -> showZoomControls = false
      uiState.isReadingMode -> viewModel.toggleReadingMode()
      uiState.isFocusMode -> viewModel.toggleFocusMode()
      else -> onBack()
    }
  }

  val joined = uiState.joined
  val stripMetrics = remember(uiState.pages, uiState.pageLayoutMode, joined, uiState.meta?.coverAlone, uiState.meta?.rightBinding, uiState.meta?.hideSpine) {
    if (joined) bookMetrics(uiState.pages, uiState.meta?.coverAlone == true, uiState.meta?.rightBinding == true, uiState.meta?.hideSpine == true)
    else VerticalStripLayout.computeMetrics(uiState.pages, horizontal = uiState.pageLayoutMode == PageLayoutMode.HORIZONTAL_CONTINUOUS)
  }
  val annotationHolder = androidx.compose.runtime.saveable.rememberSaveableStateHolder()
  val annotationList = androidx.compose.foundation.lazy.rememberLazyListState()
  var spotlight by remember { mutableStateOf<Pair<Int, Float>?>(null) }
  LaunchedEffect(spotlight) {
    if (spotlight != null) { kotlinx.coroutines.delay(2200); spotlight = null }
  }
  val viewportCenterWorld = remember(stripMetrics, viewportSize, uiState.camera, uiState.pages, uiState.currentPageIndex, uiState.pageLayoutMode, uiState.meta?.mode, uiState.foldComparePageIndex, density) {
    val raw = uiState.camera.screenToWorldPoint(Offset(viewportSize.width / 2f, viewportSize.height / 2f), density)
    if ((joined || uiState.pageLayoutMode.isContinuous) && (uiState.meta?.mode == NotebookMode.PAGED || documentInk) && uiState.foldComparePageIndex == null)
      raw - (stripMetrics.getOrNull(uiState.currentPageIndex)?.origin ?: Offset.Zero)
    else raw
  }

  val audioPermissionLauncher = rememberLauncherForActivityResult(
    ActivityResultContracts.RequestPermission(),
  ) { granted ->
    if (granted) {
      if (isSpeechPermissionPending) {
        isSpeechPermissionPending = false
        viewModel.toggleLiveSpeechListening()
      } else {
        viewModel.toggleAudioRecording()
      }
    } else {
      isSpeechPermissionPending = false
    }
  }

  var pendingImages by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(emptyList<Uri>()) }
  var fixedImage by remember { mutableStateOf(false) }

  val bgDecorImageLauncher = rememberLauncherForActivityResult(
    ActivityResultContracts.OpenDocument(),
  ) { uri ->
    if (uri != null) { fixedImage = true; pendingImages = listOf(uri) }
  }

  val editableInkPdfCreateLauncher = rememberLauncherForActivityResult(
    ActivityResultContracts.CreateDocument("application/pdf"),
  ) { uri ->
    if (uri != null) {
      context.contentResolver.openOutputStream(uri)?.let { out ->
        viewModel.exportEditableInkPdf(out) { ok ->
          viewModel.reportStatus(if (ok) "編集可能 /Ink PDFを保存しました" else "PDF書き出しに失敗しました")
        }
      }
    }
  }

  val imageInsertLauncher = rememberLauncherForActivityResult(
    ActivityResultContracts.OpenDocument(),
  ) { uri ->
    if (uri != null) { fixedImage = false; pendingImages = listOf(uri) }
  }

  val externalPdfInsertLauncher = rememberLauncherForActivityResult(
    ActivityResultContracts.OpenDocument(),
  ) { uri ->
    if (uri != null) viewModel.insertExternalPdfAtCurrent(context, uri) else showInsertSheet=true
  }

  val externalImageInsertLauncher = rememberLauncherForActivityResult(
    ActivityResultContracts.OpenDocument(),
  ) { uri ->
    if (uri != null) viewModel.insertExternalImageAtCurrent(context, uri) else showInsertSheet=true
  }

  val audioImportLauncher = rememberLauncherForActivityResult(
    ActivityResultContracts.OpenDocument(),
  ) { uri ->
    if (uri != null) viewModel.importAudioFile(context, uri) else showMoreMenuSheet=true
  }

  var replaceIndex by androidx.compose.runtime.saveable.rememberSaveable{mutableStateOf<Int?>(null)}
  val scanLauncher = rememberLauncherForActivityResult(
    ActivityResultContracts.StartIntentSenderForResult(),
  ) { res ->
    if (res.resultCode == Activity.RESULT_OK) {
      val scan = GmsDocumentScanningResult.fromActivityResultIntent(res.data)
      fixedImage = false
      val result=scan?.pages.orEmpty().map { it.imageUri }
      val at=replaceIndex
      if(at==null) pendingImages=result
      else if(result.size==1 && at in pendingImages.indices) pendingImages=pendingImages.toMutableList().apply{set(at,result.first())}
    }else if(replaceIndex==null)showInsertSheet=true
    replaceIndex=null
  }

  fun launchEditorScan() {
    val act = context as? Activity ?: return
    val opts = GmsDocumentScannerOptions.Builder()
      .setGalleryImportAllowed(true)
      .setPageLimit(if(replaceIndex==null)12 else 1)
      .setResultFormats(GmsDocumentScannerOptions.RESULT_FORMAT_JPEG)
      .setScannerMode(GmsDocumentScannerOptions.SCANNER_MODE_FULL)
      .build()
    GmsDocumentScanning.getClient(opts).getStartScanIntent(act)
      .addOnSuccessListener { sender -> scanLauncher.launch(IntentSenderRequest.Builder(sender).build()) }
      .addOnFailureListener { e -> replaceIndex=null;viewModel.reportStatus("スキャン起動エラー: ${e.message}") }
  }

  if (pendingImages.isNotEmpty()) {
    ImagePlacement(pendingImages, uiState.currentPageIndex + 1, fixedImage, (uiState.meta?.mode == NotebookMode.PAGED || documentInk), { pendingImages = emptyList() }, uiState.currentPage, viewportCenterWorld,{order,i->pendingImages=order;replaceIndex=i;launchEditorScan()}) { images, fixed, scale, shift, separate, plan ->
      pendingImages = emptyList()
      if (fixed) viewModel.addBackgroundDecorFromUri(context, images.first(), plan)
      else viewModel.insertImages(context, images, viewportCenterWorld + Offset(shift, 0f), scale, separate, plan)
    }
  }
  val pdfCreateLauncher = rememberLauncherForActivityResult(
    ActivityResultContracts.CreateDocument("application/pdf"),
  ) { uri ->
    if (uri == null) showExportSheet=true else {
      val stream = output(uri, "PDF")
      if (stream != null) {
        viewModel.exportNotebookPdf(stream, pendingPdfExportOpts) {}
      } else {
        viewModel.reportStatus("PDFの出力先を開けませんでした")
      }
    }
  }

  val pngCreateLauncher = rememberLauncherForActivityResult(
    ActivityResultContracts.CreateDocument("image/png"),
  ) { uri ->
    if(uri==null) showExportSheet=true
    if (uri != null) {
      val stream = output(uri, "PNG")
      if (stream != null) {
        val (bg, tapes) = pendingPngExportOpts
        viewModel.exportCurrentPagePng(stream, bg, tapes, pendingPngPage) {}
      } else {
        viewModel.reportStatus("PNG画像の出力先を開けませんでした")
      }
    }
  }

  val markdownCreateLauncher = rememberLauncherForActivityResult(
    ActivityResultContracts.CreateDocument("text/markdown"),
  ) { uri ->
    if(uri==null) showExportSheet=true
    if (uri != null) {
      output(uri, "Markdown")?.let { out ->
        viewModel.exportMarkdown(out) {}
      }
    }
  }

  if (retryOutput.isNotEmpty()) {
    androidx.compose.material3.AlertDialog(onDismissRequest = { retryOutput = "" },
      title = { Text("保存先を開けませんでした") },
      text = { Text("空き容量や接続を確認して、保存先を選び直してください。") },
      confirmButton = { androidx.compose.material3.TextButton({
        val name = uiState.meta?.title ?: "MyNote"
        when (retryOutput) {
          "PDF" -> pdfCreateLauncher.launch("$name.pdf")
          "PNG" -> pngCreateLauncher.launch("$name.png")
          else -> markdownCreateLauncher.launch("$name.md")
        }
        retryOutput = ""
      }) { Text("保存先を選び直す") } },
      dismissButton = { androidx.compose.material3.TextButton({ retryOutput = "" }) { Text("閉じる") } })
  }

  val ankiCsvCreateLauncher = rememberLauncherForActivityResult(
    ActivityResultContracts.CreateDocument("text/csv"),
  ) { uri ->
    if(uri==null) showExportSheet=true
    if (uri != null) {
      output(uri,"ファイル")?.let { out ->
        viewModel.exportAnkiCsv(out) {}
      }
    }
  }

  val gifCreateLauncher=rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("image/gif"),viewModel::publishMovie)
  val mp4CreateLauncher=rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("video/mp4"),viewModel::publishMovie)
  val movieOutput by viewModel.movieState.collectAsStateWithLifecycle()
  LaunchedEffect(movieOutput.phase) {
    if(movieOutput.phase==MoviePhase.READY) {
      viewModel.movieState.value=movieOutput.copy(phase=MoviePhase.PICKING)
      try {
        if(movieOutput.format=="gif") gifCreateLauncher.launch(movieOutput.name)
        else mp4CreateLauncher.launch(movieOutput.name)
      } catch(_:Exception) { viewModel.movieState.value=movieOutput.copy(phase=MoviePhase.RETRY) }
    }
  }
  if(movieOutput.phase in setOf(MoviePhase.ENCODING,MoviePhase.SAVING,MoviePhase.RETRY)) {
    val retry=movieOutput.phase==MoviePhase.RETRY
    AlertDialog(onDismissRequest={},title={Text(if(retry)"保存できませんでした" else if(movieOutput.phase==MoviePhase.SAVING)"保存中…" else "動画を準備中…")},
      text={ Text(if(retry)"保存先に空または途中のファイルが残る場合があります。作成済みの動画を別の場所に保存できます。" else movieOutput.name) },
      confirmButton={ if(retry) TextButton({viewModel.movieState.value=movieOutput.copy(phase=MoviePhase.READY)}){Text("保存先を選び直す")} },
      dismissButton={ if(retry) TextButton(viewModel::forgetMovie){Text("閉じる")}
        else TextButton(viewModel::stopMovie){Text("中止")} })
  }


  val backupCreateLauncher = rememberLauncherForActivityResult(
    ActivityResultContracts.CreateDocument("application/zip"),
  ) { uri ->
    if(uri==null) showExportSheet=true
    if (uri != null) {
      val stream = output(uri,"ファイル")
      if (stream != null) viewModel.exportBackupZip(stream) {}
    }
  }

  val mergePdfLauncher = rememberLauncherForActivityResult(
    ActivityResultContracts.OpenDocument(),
  ) { uri ->
    if(uri==null) showMoreMenuSheet=true
    if (uri != null) viewModel.mergeExternalPdfIntoNotebook(context, uri)
  }

  val extractPdfCreateLauncher = rememberLauncherForActivityResult(
    ActivityResultContracts.CreateDocument("application/pdf"),
  ) { uri ->
    if(uri==null) showExportSheet=true
    if (uri != null) {
      if(extractSource!=viewModel.uiState.value.currentPage?.id) showExtractPdfDialog=true else viewModel.extractPagesToPdf(context, pendingExtractPages, uri)
    }
  }

  val audioZipCreateLauncher = rememberLauncherForActivityResult(
    ActivityResultContracts.CreateDocument("application/zip"),
  ) { uri ->
    if(uri==null) showExportSheet=true
    if (uri != null) {
      output(uri,"ファイル")?.let { out ->
        viewModel.exportAllAudioZip(out)
      }
    }
  }

  val fontPickerLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.OpenDocument(),
  ) { uri ->
    if(uri==null) showMoreMenuSheet=true
    if (uri != null) viewModel.importCustomFontFile(context, uri)
  }
  val mdImportLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.OpenDocument(),
  ) { uri ->
    if(uri==null) showMoreMenuSheet=true
    if (uri != null) viewModel.importDocumentMarkdown(context, uri)
  }
  val mdExportLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.CreateDocument("text/markdown"),
  ) { uri ->
    if(uri==null) showExportSheet=true
    if (uri != null) output(uri,"ファイル")?.let { viewModel.exportDocumentMarkdown(it) }
  }
  val docxExportLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.CreateDocument("application/vnd.openxmlformats-officedocument.wordprocessingml.document"),
  ) { uri ->
    if(uri==null) showExportSheet=true
    if (uri != null) runCatching { output(uri,"ファイル") }.getOrNull()
      ?.let { viewModel.exportNotebookDocx(it) } ?: viewModel.reportStatus("保存先を開けません。別の場所を選択してください")
  }
  val pptxExportLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.CreateDocument("application/vnd.openxmlformats-officedocument.presentationml.presentation"),
  ) { uri ->
    if(uri==null) showExportSheet=true
    if (uri != null) runCatching { output(uri,"ファイル") }.getOrNull()
      ?.let { viewModel.exportNotebookPptx(it) } ?: viewModel.reportStatus("保存先を開けません。別の場所を選択してください")
  }
  val dxfExportLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.CreateDocument("application/dxf"),
  ) { uri ->
    if(uri==null) showExportSheet=true
    if (uri != null) output(uri,"ファイル")?.let { viewModel.exportCurrentPageDxf(it) }
  }
  val psdExportLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.CreateDocument("image/vnd.adobe.photoshop"),
  ) { uri ->
    if(uri==null) showExportSheet=true
    if (uri != null) output(uri,"ファイル")?.let { viewModel.exportCurrentPagePsd(it) }
  }
  val cleanSvgExportLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.CreateDocument("image/svg+xml"),
  ) { uri ->
    if(uri==null) showExportSheet=true
    if (uri != null) output(uri,"ファイル")?.let { viewModel.exportCurrentPageCleanSvg(it) }
  }
  val tiledPdfExportLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.CreateDocument("application/pdf"),
  ) { uri ->
    if(uri==null) showExportSheet=true
    if (uri != null) {
      output(uri,"ファイル")?.let {
        viewModel.exportInfiniteTiledPdf(context, pendingExportTileSize, it)
      }
    }
  }
  val ankiApkgExportLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.CreateDocument("application/octet-stream"),
  ) { uri ->
    if(uri==null) showExportSheet=true
    if (uri != null) {
      output(uri,"ファイル")?.let { viewModel.exportNotebookAnkiApkg(context, it,ankiCopy) }
    }
  }
  val editableDiagramPptxLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.CreateDocument("application/vnd.openxmlformats-officedocument.presentationml.presentation"),
  ) { uri ->
    if(uri==null) showExportSheet=true
    if (uri != null) {
      viewModel.exportEditableDiagramPptx(uri)
    }
  }
  val videoPickerLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.OpenDocument(),
  ) { uri ->
    if(uri==null) showMoreMenuSheet=true
    if (uri != null) {
      runCatching {
        context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
      }
      activeVideoUri = uri.toString()
      activeVideoSeekMs = 0L
      activeV35Dialog = "video"
    }
  }
  val calendarPermLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.RequestMultiplePermissions(),
  ) { granted ->
    val ok = (granted[Manifest.permission.READ_CALENDAR] == true) && (granted[Manifest.permission.WRITE_CALENDAR] == true)
    hasCalendarPermission = ok
    if (ok) viewModel.refreshCalendarEvents(context)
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
      val initialCamera = if ((meta.mode == NotebookMode.PAGED || documentInk)) {
        val fitted = CanvasCamera.fitPageToViewport(
          viewportWidthPx = viewportSize.width.toFloat(),
          viewportHeightPx = viewportSize.height.toFloat(),
          pageWidthDp = page.totalWidthDp,
          pageHeightDp = page.totalHeightDp,
          density = density,
          paddingPx = 48f * density,
        )
        if (uiState.pageLayoutMode == PageLayoutMode.VERTICAL_CONTINUOUS && initialPageIndex == 0 && meta.lastScrollYDp != 0f) {
          fitted.copy(panY = meta.lastScrollYDp)
        } else if (uiState.pageLayoutMode.isContinuous) {
          fitted.inStrip(stripMetrics.getOrNull(uiState.currentPageIndex), density)
        } else {
          fitted
        }
      } else {
        CanvasCamera(zoom = 1f, panX = 0f, panY = 0f)
      }
      val saved = meta.lastZoom
      val local = if (initialPageIndex == 0 && saved != null && saved.isFinite() &&
        meta.lastCenterX?.isFinite() == true && meta.lastCenterY?.isFinite() == true && !joined &&
        (uiState.pageLayoutMode.isContinuous || uiState.pageLayoutMode == PageLayoutMode.SINGLE)) {
        val z = saved.coerceIn(CanvasCamera.MIN_ZOOM, CanvasCamera.MAX_ZOOM)
        val offset = if (uiState.pageLayoutMode.isContinuous) stripMetrics.getOrNull(uiState.currentPageIndex)?.origin ?: Offset.Zero else Offset.Zero
        CanvasCamera(zoom = z, panX = viewportSize.width / 2f - (meta.lastCenterX + offset.x) * z * density,
          panY = viewportSize.height / 2f - (meta.lastCenterY + offset.y) * z * density)
      } else initialCamera
      viewModel.setCamera(local)
      hasInitializedCamera = true
    }
  }

  LaunchedEffect(viewportSize, uiState.camera, uiState.pages, uiState.pageLayoutMode, density, hasInitializedCamera) {
    val meta = uiState.meta ?: return@LaunchedEffect
    if ((meta.mode == NotebookMode.PAGED || documentInk) && hasInitializedCamera &&
      viewportSize.width > 0 &&
      viewportSize.height > 0
    ) {
      viewModel.updateVerticalViewport(viewportSize.width.toFloat(), viewportSize.height.toFloat(), density)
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
  LaunchedEffect(notebookId,page?.id) {
    if(page!=null) {
      val prefs=context.getSharedPreferences("pdf_start",0)
      val purpose=prefs.getString(notebookId,null) ?: return@LaunchedEffect
      prefs.edit().remove(notebookId).apply()
      when(purpose) {
        "教材＋メモ" -> showStudy=true
        "本文編集" -> viewModel.selectTool(EditorTool.PDF_TEXT_EDIT)
      }
    }
  }
  LaunchedEffect(page?.id,page?.rotationDegrees,page?.pdfPageIndex,page?.pdfSourceFileName,uiState.activeTool) {
    viewModel.inspectCurrentPdf()
  }
  if(officeTarget.isNotEmpty() && meta!=null)OfficeCheck(officeTarget,uiState.documentBlocks,{
    officeTarget=""
  },{backupCreateLauncher.launch("${meta.title}.mynote.zip")}) {
    if(officeTarget=="docx")docxExportLauncher.launch("${meta.title}.docx")
    else pptxExportLauncher.launch("${meta.title}.pptx")
    officeTarget=""
  }
  if(choosePdfImage && page?.pdfPageIndex!=null)PdfImageDialog(repository,notebookId,page,viewModel){choosePdfImage=false}
  if(marginScope)MarginScope(uiState,viewModel){marginScope=false}
  if(viewModel.adjustingMargins.value)AlertDialog({},title={Text("余白を反映中…")},confirmButton={androidx.compose.material3.LinearProgressIndicator()})
  var oldLink by remember(notebookId,page?.id){mutableStateOf<com.mynote.app.data.InternalLinkItem?>(null)}
  fun visit(link:com.mynote.app.data.InternalLinkItem){
    if(link.targetPageId==null) oldLink=link else viewModel.followLink(link,onOpenNotebook)
  }
  oldLink?.let { link ->
    AlertDialog({oldLink=null},title={Text("以前のリンクを接続し直しますか？")},
      text={Text("「${link.targetTitle}」の ${link.targetPageIndex+1} ページ目に接続します。ページを並べ替えた場合は内容が異なることがあります。")},
      confirmButton={TextButton({oldLink=null;viewModel.followLink(link,onOpenNotebook,true)}){Text("接続して開く")}},
      dismissButton={TextButton({oldLink=null}){Text("キャンセル")}})
  }
  val readingPrefs=remember {context.getSharedPreferences("reading",0)}
  var annotate by remember {mutableStateOf(readingPrefs.getBoolean("pen",false))}
  var temporaryInk by androidx.compose.runtime.saveable.rememberSaveable(notebookId){mutableStateOf(false)}
  val protectedBooks by viewModel.damagedBooks.collectAsStateWithLifecycle(initialValue=emptySet())
  if (notebookId in protectedBooks) {
    var working by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    AlertDialog(onDismissRequest={ if (!working) onBack() },
      title={Text(viewModel.damagedNumber()?.let{"${it}ページ目を完全に読み込めません"} ?: "読み込めない部分があります")},
      text={Text("原本の編集と同期を停止しました。読める線とページを「救出・」で始まる別冊に保存できます。救出後も原本は保管してください。原本をゴミ箱へ移すと同期を再開できます。" +
        if(failed) "コピーできませんでした。空き容量を確認してください。" else "")},
      confirmButton={ TextButton({ working=true; viewModel.recoverBook { ok ->
        working=false
        if(ok) onBack() else failed=true
      } },enabled=!working){Text(if(working) "救出中…" else "別冊に救出")} },
      dismissButton={TextButton(onBack,enabled=!working){Text("一覧へ")}})
    return
  }
  if (meta == null || page == null) {
    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
      Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(uiState.errorMessage ?: "ノートを開けませんでした")
        Spacer(Modifier.height(12.dp))
        TextButton(onClick = viewModel::retryOpen) { Text("もう一度開く") }
        TextButton(onClick = onBack) { Text("一覧へ戻る") }
      }
    }
    return
  }

  LaunchedEffect(notebookId, meta.mode) {
    com.mynote.app.ui.home.recordRead(context, notebookId)
    com.mynote.app.lastScreenPhase = if (meta.mode == NotebookMode.DOCUMENT) com.mynote.app.ScreenPhase.DOCUMENT
      else com.mynote.app.ScreenPhase.NOTE
  }
  val effectiveTemplate = page.templateOverride ?: meta.template
  val effectiveBgHex = page.backgroundColorHex ?: meta.paperBackgroundColorHex
  val effectiveTexture = page.paperTexture ?: meta.paperTexture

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

  val isContinuousStrip = joined || uiState.pageLayoutMode.isContinuous && (meta.mode == NotebookMode.PAGED || documentInk) && uiState.foldComparePageIndex == null
  val isSplitPageLayout = !joined && (meta.mode == NotebookMode.PAGED || documentInk) &&
    (uiState.foldComparePageIndex != null || uiState.pageLayoutMode == PageLayoutMode.TWO_PAGE_SPREAD)
  var primaryPaneSize by remember { mutableStateOf(IntSize.Zero) }
  var wasSplitPageLayout by remember { mutableStateOf(false) }

  val spread = isSplitPageLayout && uiState.foldComparePageIndex == null
  val partner = if (spread) uiState.pages.getOrNull(uiState.currentPageIndex + 1) else null
  var resetSpread by remember { mutableStateOf(0) }
  val bookFit = remember(joined, viewportSize, stripMetrics, uiState.startIndex, density) {
    if (joined && viewportSize.width > 0 && viewportSize.height > 0)
      uiState.fitBook(viewportSize.width.toFloat(), viewportSize.height.toFloat(), density) else null
  }
  var firstBookFit by remember(notebookId) { mutableStateOf(true) }
  LaunchedEffect(bookFit, uiState.startIndex, joined, resetSpread, stripMetrics) {
    if (bookFit != null) {
      val saved = meta.lastZoom
      val restored = if (firstBookFit && initialPageIndex == 0 && meta.lastPageLayout == PageLayoutMode.TWO_PAGE_SPREAD &&
        saved != null && saved.isFinite() && meta.lastCenterX?.isFinite() == true && meta.lastCenterY?.isFinite() == true) {
        val z = saved.coerceIn(CanvasCamera.MIN_ZOOM, CanvasCamera.MAX_ZOOM)
        CanvasCamera(zoom = z, panX = viewportSize.width / 2f - meta.lastCenterX * z * density,
          panY = viewportSize.height / 2f - meta.lastCenterY * z * density)
      } else bookFit
      viewModel.setCamera(restored)
      firstBookFit = false
    }
  }
  LaunchedEffect(joined, uiState.startIndex, uiState.pages, meta.coverAlone) {
    if (joined && uiState.leaves.last > uiState.leaves.first &&
      uiState.pages[uiState.leaves.last].id != uiState.spreadNextPageId) viewModel.loadSpreadPartner()
  }
  LaunchedEffect(spread, page.id, partner?.id) {
    if (spread && uiState.spreadNextPageId != partner?.id) viewModel.loadSpreadPartner()
  }
  LaunchedEffect(isSplitPageLayout, primaryPaneSize, page.id, spread, partner?.id, resetSpread, density) {
    if (joined) { wasSplitPageLayout = false; return@LaunchedEffect }
    if (isSplitPageLayout) {
      wasSplitPageLayout = true
      if (primaryPaneSize.width > 0 && primaryPaneSize.height > 0) {
        val fitted = if (spread) spreadCamera(primaryPaneSize.width.toFloat(), primaryPaneSize.height.toFloat(),
          density, page, partner, false) else CanvasCamera.fitPageToViewport(
          viewportWidthPx = primaryPaneSize.width.toFloat(),
          viewportHeightPx = primaryPaneSize.height.toFloat(),
          pageWidthDp = page.totalWidthDp,
          pageHeightDp = page.totalHeightDp,
          density = density,
          paddingPx = 32f * density,
        )
        viewModel.setCamera(fitted)
      }
    } else if (wasSplitPageLayout && viewportSize.width > 0 && viewportSize.height > 0) {
      wasSplitPageLayout = false
      val fitted = CanvasCamera.fitPageToViewport(
        viewportWidthPx = viewportSize.width.toFloat(),
        viewportHeightPx = viewportSize.height.toFloat(),
        pageWidthDp = page.totalWidthDp,
        pageHeightDp = page.totalHeightDp,
        density = density,
        paddingPx = 48f * density,
      )
      val nextCam = if (isContinuousStrip) {
        fitted.inStrip(stripMetrics.getOrNull(uiState.currentPageIndex), density)
      } else {
        fitted
      }
      viewModel.setCamera(nextCam)
    }
  }

  val visibleSheets = remember(
    isContinuousStrip,
    uiState.displayRange,
    uiState.pages,
    stripMetrics,
    uiState.stripPdfBitmaps,
    uiState.stripPageObjects,
    uiState.pageObjects,
    uiState.currentPageIndex,
    meta,
  ) {
    if (!isContinuousStrip) {
      emptyList()
    } else {
      uiState.displayRange.mapNotNull { idx ->
        val p = uiState.pages.getOrNull(idx) ?: return@mapNotNull null
        val m = stripMetrics.getOrNull(idx) ?: return@mapNotNull null
        val pObjs = if (idx == uiState.currentPageIndex) uiState.pageObjects else uiState.stripPageObjects[p.id]
        StripSheetRenderItem(
          pageId = p.id,
          topYDp = m.topYDp,
          leftXDp = m.leftXDp,
          template = p.templateOverride ?: meta.template,
          pageWidthDp = p.effectiveWidthDp,
          pageHeightDp = p.effectiveHeightDp,
          pageMargin = p.margin,
          pdfBitmap = uiState.stripPdfBitmaps[p.id] ?: if (idx == uiState.currentPageIndex) uiState.pdfBitmap else null,
          pdfOpacity = p.pdfOpacity,
          paperBackgroundColorHex = p.backgroundColorHex ?: meta.paperBackgroundColorHex,
          paperTexture = p.paperTexture ?: meta.paperTexture,
          customSvgTemplate = p.customSvgTemplate,
          paperGradientEndHex = p.paperGradientEndHex,
          paperGradientAngleDeg = p.paperGradientAngleDeg,
          showTemplateLines = p.showTemplateLines,
          gridLineColorHex = p.gridLineColorHex,
          gridLineAlpha = p.gridLineAlpha,
          gridLineSpacingDp = p.gridLineSpacingDp,
          customSectionTitles = p.customSectionTitles,
          backgroundDecors = pObjs?.backgroundDecors.orEmpty(),
        )
      }
    }
  }

  val visibleStripStrokePages = remember(
    isContinuousStrip,
    uiState.displayRange,
    uiState.pages,
    stripMetrics,
    uiState.stripLayerStrokes,
    uiState.layerStrokes,
    uiState.currentPageIndex,
  ) {
    if (!isContinuousStrip) {
      emptyList()
    } else {
      uiState.displayRange.mapNotNull { idx ->
        val p = uiState.pages.getOrNull(idx) ?: return@mapNotNull null
        val m = stripMetrics.getOrNull(idx) ?: return@mapNotNull null
        val strokeMap = if (idx == uiState.currentPageIndex) {
          uiState.layerStrokes
        } else {
          uiState.stripLayerStrokes[p.id] ?: emptyMap()
        }
        StripPageStrokeLayer(
          pageId = p.id,
          topYDp = m.topYDp,
          leftXDp = m.leftXDp,
          layers = p.layers.map { l ->
            LayerRenderData(
              id = l.id,
              isVisible = l.isVisible,
              opacity = l.opacity,
              isLocked = l.isLocked,
              strokes = strokeMap[l.id].orEmpty(),
            )
          },
          pageHeightDp = p.totalHeightDp,
          pageWidthDp = p.totalWidthDp,
        )
      }
    }
  }

  val pdfOutlineSlices = remember(
    isContinuousStrip,
    uiState.displayRange,
    uiState.pages,
    stripMetrics,
    uiState.extractedPdfParagraphsByPage,
    uiState.stripPageObjects,
    uiState.pageObjects,
    uiState.currentPageIndex,
  ) {
    val indices = if (isContinuousStrip) uiState.displayRange.toList() else listOf(uiState.currentPageIndex)
    indices.mapNotNull { idx ->
      val p = uiState.pages.getOrNull(idx) ?: return@mapNotNull null
      if (p.pdfPageIndex == null) return@mapNotNull null
      val topDp = if (isContinuousStrip) stripMetrics.getOrNull(idx)?.topYDp ?: 0f else 0f
      val objs = if (idx == uiState.currentPageIndex) uiState.pageObjects else uiState.stripPageObjects[p.id] ?: com.mynote.app.data.PageObjects()
      PdfOutlinePageSlice(
        page = p,
        topYDp = topDp,
        leftXDp = if (isContinuousStrip) stripMetrics.getOrNull(idx)?.leftXDp ?: 0f else 0f,
        paragraphs = uiState.extractedPdfParagraphsByPage[p.id].orEmpty(),
        edits = objs.pdfTextEdits,
      )
    }
  }

  var lastPenId by remember(notebookId) { mutableStateOf<String?>(null) }
  var lastMarkerId by remember(notebookId) { mutableStateOf<String?>(null) }
  LaunchedEffect(uiState.currentSlot) {
    if (uiState.currentSlot.toolType == PenToolType.HIGHLIGHTER) lastMarkerId = uiState.currentSlot.id
    else lastPenId = uiState.currentSlot.id
  }
  val currentBrush = remember(uiState.currentSlot) { uiState.currentSlot.toBrush() }

  // Cross-page Audio-to-Ink Sync (Spec Item 22: no single-page restriction!)
  val syncClip = uiState.audioClips.firstOrNull { it.id == uiState.audioState.activeClipId }
  val audioSyncClipRange = syncClip?.let {
    it.startedAtMs..it.inkTime(it.durationMs + 5_000L)
  }
  val audioSyncCutoffMs = syncClip?.let {
    it.inkTime(uiState.audioState.playbackPositionMs)
  }
  val hasAnySyncedAudio = uiState.audioClips.isNotEmpty()
  val isLandscapeWindow = viewportSize.width >= viewportSize.height
  val writingDocument=meta.mode==NotebookMode.DOCUMENT && !documentInk
  val simple = uiState.settings.simpleToolbar && !writingDocument
  val toolbarPos = if (simple) ToolbarPosition.BOTTOM else if (isLandscapeWindow) uiState.settings.landscapeToolbarPosition else uiState.settings.portraitToolbarPosition
  val isBottomToolbar = toolbarPos == ToolbarPosition.BOTTOM
  LaunchedEffect(uiState.isFocusMode) {
    if (uiState.isFocusMode && !uiState.writingFocus) {
      val flags = context.getSharedPreferences("editor_workspace", 0)
      if (!flags.getBoolean("focus_tip", false)) {
        android.widget.Toast.makeText(context, "戻る操作で道具を再表示できます", android.widget.Toast.LENGTH_SHORT).show()
        flags.edit().putBoolean("focus_tip", true).apply()
      }
    }
  }
  val quickWriting = simple && uiState.writingFocus && uiState.isFocusMode && uiState.settings.keepPenBar
  LaunchedEffect(quickWriting, uiState.activeTool, uiState.currentPageIndex) {
    if (!quickWriting) writingRail.clear()
    else if (uiState.activeTool != EditorTool.PEN) writingRail.move(null)
  }
  val pinnedPens = remember(uiState.penBox, meta.favoritePenIds) { penRail(uiState.penBox, meta.favoritePenIds) }
  if (organizePens) PenOrganizer(uiState.penBox, meta.favoritePenIds, meta.localPenBox != null, viewModel::setFavoritePens) { organizePens = false }
  fun pickPen(slot: PenSlot, edit: Boolean) {
    val index = uiState.penBox.indexOfFirst { it.id == slot.id }
    if (index < 0) return
    val open = edit || (uiState.activeTool == EditorTool.PEN && index == uiState.selectedSlotIndex && !showBrushQuickPanel)
    if (uiState.isFocusMode && open) viewModel.toggleFocusMode()
    showZoomControls = false
    showBrushQuickPanel = open
    viewModel.selectPenSlot(index)
  }
  val isLeftToolbar = toolbarPos == ToolbarPosition.LEFT
  val isRightToolbar = toolbarPos == ToolbarPosition.RIGHT

  Scaffold(
    contentWindowInsets = WindowInsets.safeDrawing,
    snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
  ) { innerPadding ->
    val isDialogEditing = editingTextBox != null || editingStickyNote != null ||
      editingTableCell != null || editingShapeLabel != null || showSearchSheet || uiState.showQuizDialog
    val splitDropTarget = remember(viewportCenterWorld, notebookId) {
      object : DragAndDropTarget {
        override fun onDrop(event: DragAndDropEvent): Boolean {
          val clip = event.toAndroidDragEvent().clipData ?: return false
          var handled = false
          for (i in 0 until clip.itemCount) {
            val item = clip.getItemAt(i)
            val uri = item.uri
            if (uri != null) {
              viewModel.insertImageFromUri(context, uri, viewportCenterWorld)
              handled = true
            } else {
              val txt = item.text?.toString()?.trim()
              if (!txt.isNullOrEmpty()) {
                viewModel.addTextBox(txt, viewportCenterWorld)
                handled = true
              }
            }
          }
          if (handled) viewModel.reportStatus("他アプリからのドロップを受け入れました")
          return handled
        }
      }
    }
    EditorWorkspace(
      left = uiState.settings.leftHandedMode,
      name = uiState.dockName(),
      close = viewModel::closeDock,
      modifier = modifier.fillMaxSize().padding(innerPadding),
      panel = {
        if (uiState.showMindMapPanel) {
          PdfMindMapSidePanel(
            nodes = uiState.mindMapNodes,
            currentPageIndex = uiState.currentPageIndex,
            onJumpToSource = { pIdx, worldY ->
              viewModel.closeDock()
              viewModel.jumpToMindMapSource(
                pageIndex = pIdx,
                worldY = worldY,
                viewportWidthPx = viewportSize.width.toFloat(),
                viewportHeightPx = viewportSize.height.toFloat(),
                density = density,
              )
            },
            onAddNode = { title, excerpt, pageIdx, parentId ->
              viewModel.addMindMapNode(title, excerpt, pageIdx, parentId)
            },
            reconnect=viewModel::relinkBranch,
            onDeleteNode = viewModel::deleteMindMapNode,
            onClose = viewModel::closeDock,
            modifier = Modifier.fillMaxSize(),
          )
        }

        uiState.webSearchInitialQuery?.let { query ->
          webSession.SaveableStateProvider(query) {
          InAppGoogleSearchPanel(
            initialQuery = query,
            onQuote={viewModel.addTextBox(it,viewportCenterWorld)},
            onInsertLinkBookmark = { title, url ->
              viewModel.addBookmark(title.take(40).ifBlank { url.take(40) }, viewportCenterWorld, webUrl = url)
            },
            onInsertScreenClip = { bmp,source -> viewModel.insertCapturedBitmap(bmp, viewportCenterWorld,source) },
            onClose = viewModel::clearWebSearchQuery,
            modifier = Modifier.fillMaxSize(),
          )
          }
        }

        // 8a-2. C-36: Dedicated Non-Modal Wikipedia Sidebar
        if (uiState.showWikipediaSidebar) {
          WikipediaSidebarPanel(
            pageNumber = uiState.currentPageIndex + 1,
            initialQuery = uiState.wikipediaInitialQuery,
            onInsertCitedText = viewModel::insertWikipediaCitedText,
            onInsertCitedImage = viewModel::insertWikipediaCitedImageBytes,
            onClose = viewModel::closeWikipediaSidebar,
            modifier = Modifier.fillMaxSize(),
          )
        }

        // 8b. C-35 + G-32: Non-modal 4-tab Docking AI Workspace Side Panel
        if (uiState.showAiWorkspacePanel) {
          AiWorkspaceSidePanel(
            editingPage=uiState.currentPageIndex+1,
            activeTab = uiState.aiWorkspaceTab,
            hermesMode = uiState.settings.hermesMode,
            hermesCustomUrl = uiState.settings.hermesCustomUrl,
            hermesHideSidebar = uiState.settings.hermesHideDiscordSidebar,
            agentLog = uiState.aiAgentLog,
            aiBusy = uiState.aiBusy || uiState.aiAgentRunning,
            aiResponseText = uiState.aiResponseText,
            isSpeechListening = uiState.isSpeechListening,
            liveSpeechTranscript = uiState.liveSpeechTranscript,
            onSelectTab = viewModel::setAiWorkspaceTab,
            onSetHermesMode = viewModel::setHermesMode,
            onToggleHermesHideSidebar = viewModel::toggleHermesHideSidebar,
            onSendApiPrompt = viewModel::sendAiAgentPrompt,
            onSendLassoToAi = { p -> viewModel.analyzeLassoWithAi(p) { } },
            onCopyLassoForBrowserAi = { viewModel.copyLassoAsPngToClipboard(context) },
            onInsertTextToCanvas = viewModel::insertAiTextToCanvas,
            onToggleSpeechInput = {
              val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED
              if (granted) viewModel.toggleLiveSpeechListening()
              else {
                isSpeechPermissionPending = true
                audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
              }
            },
            onOpenExternalAiProvider = { prov -> viewModel.sendSelectionToExternalAi(context, prov) },
            onClose = viewModel::closeDock,
            modifier = Modifier.fillMaxSize(),
          )
        }

        // 8c. C-08: PDF Highlight & Annotations Sidebar
        if (uiState.showAnnotationsSidebar) {
          annotationHolder.SaveableStateProvider(notebookId) {
          AnnotationsSidebarPanel(
            inkSummary = { leaf ->
              leaf.layers.filter { it.isVisible }.mapNotNull { layer ->
                val strokes = if (leaf.id == uiState.currentPage?.id) uiState.layerStrokes[layer.id].orEmpty()
                  else repository.loadLayerStrokes(notebookId,leaf.id,layer.id)
                val first = strokes.firstOrNull()?.stroke ?: return@mapNotNull null
                val point = androidx.ink.strokes.StrokeInput()
                first.inputs.populate(0,point)
                val markers = strokes.count { it.effectiveToolType == com.mynote.app.data.PenToolType.HIGHLIGHTER }
                "${layer.name} · ${strokes.size}画（蛍光 $markers）" to point.y
              }
            },
            listState = annotationList,
            locate = { index, y ->
              viewModel.jumpToMindMapSource(index, y, viewportSize.width.toFloat(), viewportSize.height.toFloat(), density)
              spotlight = index to y
            },
            loadObjects = { id -> repository.loadPageObjects(notebookId, id) },
            pages = uiState.pages,
            currentPageIndex = uiState.currentPageIndex,
            currentPageObjects = uiState.pageObjects,
            stripPageObjects = uiState.stripPageObjects,
            aiBusy = uiState.aiBusy,
            onJumpToPage = { pIdx -> viewModel.selectPage(pIdx) },
            onSummarizeHighlights = viewModel::summarizeAllHighlightsWithAi,
            onClose = viewModel::closeDock,
            modifier = Modifier.fillMaxSize(),
          )
          }
        }

        if (uiState.showQuickAccessDrawer) {
          val library by repository.notebooks.collectAsStateWithLifecycle(initialValue=emptyList())
          val directories by repository.folders.collectAsStateWithLifecycle(initialValue=emptyList())
          val allowed=remember(library,directories){
            val tree=directories.associateBy{it.id}
            library.filter{it.canPreview(tree)}.mapTo(hashSetOf()){it.id}
          }
          QuickAccessPanel(uiState.smartAccessBundle, uiState.quickAccessFailed, viewModel::refreshSmartAccessBundle, allowed=allowed,
            open = { id, index -> if (id == notebookId) viewModel.selectPage(index) else onOpenNotebook(id, index) },
            close = viewModel::closeDock)
        }
      },
    ) {
    Box(
      modifier = Modifier
        .fillMaxSize()
        .onSizeChanged { viewportSize = it }
        .then(if (!uiState.isReadingMode || !annotate) Modifier else Modifier.pointerInput(annotate) {
          awaitPointerEventScope {
            while(true) {
              val event=awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial)
              if(event.type==androidx.compose.ui.input.pointer.PointerEventType.Press &&
                event.changes.any { it.type==androidx.compose.ui.input.pointer.PointerType.Stylus &&
                  it.position.y in 90.dp.toPx()..size.height-90.dp.toPx() }) {
                temporaryInk=true
                viewModel.toggleReadingMode()
                viewModel.selectTool(EditorTool.PEN)
                break
              }
            }
          }
        })
        .then(if (blockedLayer == null) Modifier else Modifier.pointerInput(blockedLayer.id) {
          awaitPointerEventScope {
            while (true) {
              val event = awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial)
              if (event.type == androidx.compose.ui.input.pointer.PointerEventType.Press) {
                val contact = event.changes.firstOrNull { it.type == androidx.compose.ui.input.pointer.PointerType.Stylus }
                if (contact != null && contact.position.y in (88.dp.toPx()..size.height-88.dp.toPx())) {
                  val old = blockedPoint
                  if (old == null || (old-contact.position).getDistance() > 64.dp.toPx()) blockedPoint = contact.position
                }
              }
            }
          }
        })
        .dragAndDropTarget(
          shouldStartDragAndDrop = { startEvent ->
            startEvent.mimeTypes().any { it.startsWith("image/") || it == ClipDescription.MIMETYPE_TEXT_PLAIN }
          },
          target = splitDropTarget,
        )
        .focusable()
        .onPreviewKeyEvent { keyEvent ->
          if (keyEvent.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
          if (uiState.settings.sPenAirActionsEnabled && viewModel.handleAirActionKey(keyEvent.nativeKeyEvent.keyCode)) {
            return@onPreviewKeyEvent true
          }
          if (keyEvent.isCtrlPressed) {
            if (isDialogEditing || (writingDocument && keyEvent.key != Key.F && keyEvent.key != Key.S)) return@onPreviewKeyEvent false
            val slot = keyEvent.nativeKeyEvent.keyCode - android.view.KeyEvent.KEYCODE_1
            if (slot in 0..8 && slot in uiState.settings.favoriteTools.indices && !uiState.isReadingMode) {
              val favorite = EditorTool.entries.firstOrNull { it.name == uiState.settings.favoriteTools[slot] }
              if (favorite != null && (favorite != EditorTool.PDF_TEXT_EDIT || page.pdfPageIndex != null)) {
                viewModel.selectTool(favorite)
                return@onPreviewKeyEvent true
              }
            }
            when (keyEvent.key) {
              Key.G -> if ((meta.mode == NotebookMode.PAGED || documentInk)) { showPageOverviewSheet = true; true } else false
              Key.D -> if (uiState.selectedStrokeIndices.isNotEmpty() || uiState.selectedObjectIds.isNotEmpty()) {
                viewModel.duplicateLassoSelection()
                true
              } else false
              Key.Z -> if (!writingDocument) {
                if (keyEvent.isShiftPressed) viewModel.redo() else viewModel.undo()
                true
              } else false
              Key.Y -> if (!writingDocument) {
                viewModel.redo()
                true
              } else false
              Key.F -> {
                showSearchSheet = true
                true
              }
              Key.S -> {
                viewModel.flushPendingPersistence()
                true
              }
              Key.C -> if (!isDialogEditing && (uiState.selectedStrokeIndices.isNotEmpty() || uiState.selectedObjectIds.isNotEmpty())) {
                viewModel.copyLassoSelection(cutAfterCopy = false)
                true
              } else false
              Key.X -> if (!isDialogEditing && (uiState.selectedStrokeIndices.isNotEmpty() || uiState.selectedObjectIds.isNotEmpty())) {
                viewModel.copyLassoSelection(cutAfterCopy = true)
                true
              } else false
              Key.V -> if (!isDialogEditing && uiState.hasCopiedLassoSelection) {
                viewModel.pasteLassoSelection(viewportCenterWorld)
                true
              } else false
              else -> false
            }
          } else {
            when (keyEvent.key) {
              Key.Escape -> {
                when {
                  uiState.lassoWorldPoints.isNotEmpty() || uiState.selectedStrokeIndices.isNotEmpty() || uiState.selectedObjectIds.isNotEmpty() ->
                    viewModel.clearLassoSelection()
                  uiState.selectedObjectId != null -> viewModel.clearSelectedObject()
                  uiState.isReadingMode -> viewModel.toggleReadingMode()
                  uiState.isFocusMode -> viewModel.toggleFocusMode()
                  else -> return@onPreviewKeyEvent false
                }
                true
              }
              Key.PageUp, Key.DirectionLeft -> if (!isDialogEditing && (meta.mode == NotebookMode.PAGED || documentInk) && uiState.currentPageIndex > 0) {
                viewModel.selectPage(uiState.previousIndex)
                true
              } else false
              Key.PageDown, Key.DirectionRight -> if (!isDialogEditing && (meta.mode == NotebookMode.PAGED || documentInk) && uiState.nextIndex < uiState.pages.size) {
                viewModel.selectPage(uiState.nextIndex)
                true
              } else false
              else -> false
            }
          }
        },
    ) {
      if (writingDocument) {
        Box(Modifier.fillMaxSize().padding(top=if(uiState.isReadingMode||uiState.isFocusMode)0.dp else with(LocalDensity.current){documentHeaderHeight.toDp()})) {
        FlowEditor(uiState.documentBlocks,viewModel,meta.title,{documentInk=true;viewModel.modeTool(EditorTool.PEN)},
          {showExportSheet=true},{officeTarget=it},{mdExportLauncher.launch("${meta.title}.md")}) { legacyModifier ->
        DocumentEditorView(
          documentId = notebookId,
          title = meta.title,
          blocks = uiState.documentBlocks,
          onUpdateBlocks = viewModel::updateDocumentBlocks,
          onExportMarkdown = { mdExportLauncher.launch("${meta.title}.md") },
          onImportMarkdown = { mdImportLauncher.launch(arrayOf("text/markdown", "text/plain", "*/*")) },
          modifier = legacyModifier,
        )
        }
        }
      }
      // Keep canvas, reading aids and controls in separate Compose restart scopes.
      // Inlining them all into Scaffold's content exceeds the JVM method size limit.
      EditorOverlay(!writingDocument) {
      androidx.compose.runtime.CompositionLocalProvider(PhotoNegative provides inversePhoto,TextNegative provides inverseText){
      BoxWithConstraints(Modifier.fillMaxSize()){
      val angle=if(uiState.isReadingMode)viewingAngle else 0
      val fit=if(angle%180==0)1f else minOf(maxWidth.value/maxHeight.value.coerceAtLeast(1f),maxHeight.value/maxWidth.value.coerceAtLeast(1f))
      Box(Modifier.fillMaxSize().graphicsLayer{rotationZ=angle.toFloat();scaleX=fit;scaleY=fit}){
      // 1. Vector Paper / PDF / Infinite Canvas / Vertical Strip / 2-Page Spread / 4-Page Grid / Fold Compare
      val renderObjectsOverlay: @Composable (PageMeta, PageObjects, CanvasCamera, Boolean) -> Unit =
        { targetPage, targetObjects, targetCamera, isActivePage ->
          CanvasObjectsOverlay(
            objects = targetObjects,
            camera = targetCamera,
            pageWidthDp = targetPage.totalWidthDp,
            activeTool = uiState.activeTool,
            isReadingMode = uiState.isReadingMode,
            resolveMediaFile = { fn -> repository.resolveMediaFile(notebookId, fn) },
            resolveFontFile = { fn -> File(repository.getFontDir(), fn) },
            previewShape = if (isActivePage) uiState.previewShape else null,
            previewTape = if (isActivePage) uiState.previewTape else null,
            lassoWorldPoints = if (isActivePage) uiState.lassoWorldPoints else emptyList(),
            selectedStrokeBoundsWorld = if (isActivePage) uiState.selectedStrokeBoundsWorld else null,
            verticalSpaceGuideYDp = if (isActivePage) uiState.verticalSpaceGuideYDp else null,
            verticalSpaceDeltaYDp = if (isActivePage) uiState.verticalSpaceDeltaYDp else 0f,
            laserPoints = if (isActivePage) uiState.laserPoints else emptyList(),
            laserNowMs = uiState.laserNowMs,
            laserDurationMs = uiState.settings.laserDurationMs,
            snapGuideXWorld = if (isActivePage) uiState.snapGuideXWorld else null,
            snapGuideYWorld = if (isActivePage) uiState.snapGuideYWorld else null,
            isRulerVisible = isActivePage && uiState.isRulerVisible,
            rulerYDp = uiState.rulerYDp,
            onMoveRuler = viewModel::moveRuler,
            onToggleTapeReveal = viewModel::toggleTapeReveal,
            onDeleteTape = viewModel::deleteTape,
            onMoveImage = viewModel::moveImage,
            onResizeImage = viewModel::resizeImage,
            onMoveImageEnd = viewModel::commitObjectMove,
            onDeleteImage = viewModel::deleteImage,
            onMoveTextBox = viewModel::moveTextBox,
            onMoveTextBoxEnd = viewModel::commitObjectMove,
            onEditTextBox = { editingObjectPageIndex = null; editingTextBox = it },
            onMoveStickyNote = viewModel::moveStickyNote,
            onMoveStickyNoteEnd = viewModel::commitObjectMove,
            onToggleStickyExpand = viewModel::toggleStickyExpand,
            onEditStickyNote = { editingObjectPageIndex = null; editingStickyNote = it },
            onMoveTable = viewModel::moveTable,
            onMoveTableEnd = viewModel::commitObjectMove,
            onEditTableCell = { tblId, r, c -> editingObjectPageIndex = null; editingTableCell = Triple(tblId, r, c) },
            onDeleteTable = viewModel::deleteTable,
            onDeleteShape = viewModel::deleteShape,
            onMovePolygonVertex = viewModel::movePolygonVertex,
            onMovePolygonVertexEnd = viewModel::commitObjectMove,
            onMoveLassoSelection = viewModel::moveLassoSelection,
            onMoveLassoSelectionEnd = viewModel::commitLassoMove,
            onDuplicateLassoSelection = viewModel::duplicateLassoSelection,
            onDeleteLassoSelection = viewModel::deleteLassoSelection,
            onAnalyzeLassoWithAi = { prompt ->
              viewModel.analyzeLassoWithAi(prompt) { showAudioAiSheet = true }
            },
            onSearchLassoInGoogle = viewModel::searchLassoInGoogle,
            onSaveLassoAsStamp = { viewModel.saveLassoAsCustomStamp() },
            onClearLassoSelection = viewModel::clearLassoSelection,
            editLayerMode = if (isActivePage) uiState.editLayerMode else EditorEditLayerMode.CONTENT,
            selectedBackgroundDecorId = uiState.selectedBackgroundDecorId,
            pageHyperlinks = if (isActivePage) uiState.pageHyperlinks else emptyList(),
            onSelectBackgroundDecor = viewModel::selectBackgroundDecor,
            onMoveBackgroundDecor = viewModel::moveBackgroundDecor,
            onMoveBackgroundDecorEnd = viewModel::commitObjectMove,
            onResizeBackgroundDecor = viewModel::resizeBackgroundDecor,
            onUpdateBackgroundDecorOpacity = viewModel::updateBackgroundDecorOpacity,
            onToggleBackgroundDecorClip = viewModel::toggleBackgroundDecorClip,
            onRotateBackgroundDecor = viewModel::rotateBackgroundDecor,
            onToggleBackgroundDecorTint = viewModel::toggleBackgroundDecorTint,
            onDeleteBackgroundDecor = viewModel::deleteBackgroundDecor,
            onEditShapeLabel = { editingShapeLabel = it },
            onGradeTape = viewModel::gradeTapeOnCurrentPage,
            onTapHyperlink = { link ->
              val target = link.targetPageIndex
              if (target != null) viewModel.selectPage(target)
              else if (!link.externalUrl.isNullOrBlank()) viewModel.openWebSearch(link.externalUrl)
            },
            onAlignLasso = viewModel::alignSelectedStrokes,
            onReflowLasso = viewModel::reflowSelectedStrokes,
            onRestyleLasso = viewModel::restyleSelectedStrokesToActivePen,
            onSpellCheckLasso = viewModel::spellCheckSelectedStrokes,
            onTranslateLasso = viewModel::translateSelectedToJapaneseOverlay,
            onMakeReviewCard = viewModel::makeReviewCard,
            onExtractLassoToMindMap = viewModel::extractSelectionToMindMap,
            selectedObjectId = if (isActivePage) uiState.selectedObjectId else null,
            onSelectObject = viewModel::selectObject,
            onLongPressSelectObject = viewModel::onLongPressSelectObject,
            onMoveShape = viewModel::moveShape,
            onResizeShape = viewModel::resizeShape,
            onMoveTape = viewModel::moveTape,
            onResizeTape = viewModel::resizeTape,
            onResizeTable = viewModel::resizeTable,
            onToggleTableTransparent = viewModel::toggleTableTransparentCells,
            onResizeTextBox = viewModel::resizeTextBox,
            onDeleteTextBox = viewModel::deleteTextBox,
            onDeleteStickyNote = viewModel::deleteStickyNote,
            onResizeStickyNote = viewModel::resizeStickyNote,
            onEditTape = { editingTapeLabel = it },
            onAddTableRow = viewModel::addTableRow,
            onRemoveTableRow = viewModel::removeTableRow,
            onAddTableCol = viewModel::addTableCol,
            onRemoveTableCol = viewModel::removeTableCol,
            onCreateConnector = { shapeId -> viewModel.createConnectorFromShape(shapeId) },
            pageMargin = targetPage.margin,
            effectivePageWidthDp = targetPage.effectiveWidthDp,
            effectivePageHeightDp = targetPage.effectiveHeightDp,
            rulerOriginXDp = uiState.rulerOriginXDp,
            rulerAngleDeg = uiState.rulerAngleDeg,
            millimeterRuler=millimeterRuler,
            onMoveRulerDelta = viewModel::moveRuler,
            onRotateRuler = viewModel::rotateRuler,
            isProtractorVisible = isActivePage && uiState.isProtractorVisible,
            protractorCenterDp = uiState.protractorCenterDp,
            protractorAngleDeg = uiState.protractorAngleDeg,
            onMoveProtractor = viewModel::moveProtractor,
            onRotateProtractor = viewModel::rotateProtractor,
            isCompassVisible = isActivePage && uiState.isCompassVisible,
            compassCenterDp = uiState.compassCenterDp,
            compassRadiusDp = uiState.compassRadiusDp,
            onMoveCompass = viewModel::moveCompass,
            onResizeCompass = viewModel::resizeCompass,
            onStampCompassCircle = viewModel::stampCompassCircle,
            hasCopiedLassoSelection = isActivePage && uiState.hasCopiedLassoSelection,
            showLassoTransforms = true,
            allowQuarterTurn = uiState.selectedObjectIds.isEmpty(),
            onScaleRotateLassoSelection = viewModel::scaleAndRotateLassoSelection,
            onCopyLassoSelection = viewModel::copyLassoSelection,
            onPasteLassoSelection = { viewModel.pasteLassoSelection(viewportCenterWorld) },
            hideAllAnnotations = uiState.hideAllAnnotations,
            onTapPdfHighlight = viewModel::openPdfHighlightPopup,
            onTapReferenceLink = viewModel::openReferencePreview,
            onTapActionEntity = { ent -> viewModel.handleActionEntityTap(context, ent) },
            onCropImage = viewModel::openImageCrop,
            onOcrImage = { id -> viewModel.ocrImageToTextBoxOrClipboard(context, id) },
            onToggleAnchorInkToImage = viewModel::toggleAnchorInkToImage,
            onFlipObject = viewModel::flipObject,
            onOpenAlignSheet = viewModel::openAlignSheet,
            onGroupObject = viewModel::groupSingleObjectWithNearby,
            onGenerateLassoQuiz = { viewModel.generateInteractiveQuizFromCurrentPage(fromLasso = true) },
            onTapInternalLink = { link ->
              visit(link)
            },
            onOpenLinkedVideoFrame = { videoUri, seekMs ->
              activeVideoUri = videoUri
              activeVideoSeekMs = seekMs
              activeV35Dialog = "video"
            },
            onGradeTapeRating = viewModel::gradeTapeWithFsrsRating,
            onCopyLassoMathLatex = {
              viewModel.extractLassoMathToLatex()
              activeV35Dialog = "ask_latex"
            },
            onApplyLassoPerspectiveWarp = { _, _ -> perspectiveWarpDialogOpen = true },
            onBeautifyLasso = viewModel::beautifySelectedStrokes,
            onReflowLassoToWidth = viewModel::reflowSelectedStrokesToWidth,
            onSearchLassoInWikipedia = viewModel::searchLassoInWikipedia,
            onSolveLassoInStem = { viewModel.openStemSolverWithSelection { activeV40Dialog = "stem_solver" } },
            onBeautifyDiagram = viewModel::beautifyDiagramOnCurrentPage,
            onTapCommentThread = { viewModel.openCommentThread(it.id) },
            onDeleteFillRegion = viewModel::deleteFillRegion,
            onDeleteReferenceLink = viewModel::deleteReferenceLink,
          )
        }

      val renderSinglePageInteractiveLayer: @Composable () -> Unit = {
        val isDark = uiState.smartInversion || effectiveTemplate == PaperTemplate.DARK_GRID ||
          effectiveTexture == PaperTexture.CHALKBOARD ||
          Color(effectiveBgHex).let { (0.299f * it.red + 0.587f * it.green + 0.114f * it.blue) < 0.47f }
        Box(modifier = Modifier.fillMaxSize().clipToBounds()) {
          PaperBackgroundCanvas(
            mode = if(documentInk)NotebookMode.PAGED else meta.mode,
            template = effectiveTemplate,
            camera = uiState.camera,
            pageWidthDp = page.effectiveWidthDp,
            pageHeightDp = page.effectiveHeightDp,
            pageMargin = page.margin,
            pdfBitmap = uiState.pdfBitmap,
            pdfOpacity = page.pdfOpacity,
            smartInversion = uiState.smartInversion,
            paperBackgroundColorHex = effectiveBgHex,
            paperTexture = effectiveTexture,
            customSvgTemplate = page.customSvgTemplate,
            paperGradientEndHex = page.paperGradientEndHex,
            paperGradientAngleDeg = page.paperGradientAngleDeg,
            showTemplateLines = page.showTemplateLines,
            gridLineColorHex = page.gridLineColorHex,
            gridLineAlpha = page.gridLineAlpha,
            gridLineSpacingDp = page.gridLineSpacingDp,
            customSectionTitles = page.customSectionTitles,
            backgroundDecors = uiState.pageObjects.backgroundDecors,
            resolveMediaFile = { fn -> repository.resolveMediaFile(notebookId, fn) },
            infiniteTileGuide = page.infiniteTileGuide,
          )
          if ((meta.mode == NotebookMode.PAGED || documentInk)) {
            PdfDetailLayer(repository, notebookId, page, uiState.pdfBitmap, uiState.camera, density,
              if (isSplitPageLayout) primaryPaneSize else viewportSize, uiState.smartInversion,
              uiState.pageObjects.pdfTextEdits.isNotEmpty())
          }
          UnderInkObjectsLayer(
            objects = uiState.pageObjects,
            camera = uiState.camera,
            isDarkSurface = isDark,
            resolveMediaFile = { fn -> repository.resolveMediaFile(notebookId, fn) },
            resolveFontFile = { fn -> File(repository.getFontDir(), fn) },
            showTranslationOverlay = uiState.showTranslationOverlay,
            hideAllAnnotations = uiState.hideAllAnnotations,
            scaleConfig = page.scaleConfig,
          )
          DrawingSurface(
            onSwipePage = if ((meta.mode == NotebookMode.PAGED || documentInk) && uiState.pageLayoutMode == PageLayoutMode.SINGLE &&
              uiState.foldComparePageIndex == null && uiState.pages.size > 1 &&
              page.totalWidthDp * density * uiState.camera.zoom <= viewportSize.width &&
              page.totalHeightDp * density * uiState.camera.zoom <= viewportSize.height) {
              { step -> viewModel.selectPage(uiState.currentPageIndex + step) }
            } else null,
            layers = layerRenderList,
            activeLayerId = uiState.activeLayerId,
            activeLayerLocked = uiState.activeLayer?.isLocked == true,
            canvasStrokeRenderer = strokeRenderer,
            currentBrush = currentBrush,
            activeTool = if (uiState.isReadingMode) EditorTool.PAN else uiState.activeTool,
            camera = uiState.camera,
            smartInversion = uiState.smartInversion,
            stylusOnlyDrawing = uiState.settings.stylusOnlyDrawing,
            fingerTouchMode = uiState.settings.effectiveFingerMode,
            isZoomLocked = uiState.isZoomLocked,
            isCanvasLocked = uiState.isCanvasLocked,
            customEraserDiameter = uiState.settings.customEraserDiameter,
            eraserSize = uiState.settings.eraserSize,
            pressureEraseEnabled = uiState.settings.pressureEraseEnabled,
            stylusPrimaryButtonAction = uiState.settings.stylusPrimaryButtonAction,
            stylusSecondaryButtonAction = uiState.settings.stylusSecondaryButtonAction,
            onStylusButtonAction = viewModel::onStylusButtonAction,
            isAudioSyncTapSeekActive = hasAnySyncedAudio && (uiState.audioState.activeClipId != null || uiState.activeTool == EditorTool.PAN),
            audioSyncClipRange = audioSyncClipRange,
            audioSyncCutoffMs = audioSyncCutoffMs,
            onCameraTransform = { c, pan, zoom -> viewModel.transformCamera(c, pan, zoom) },
            onWritingStart = onWritingStart,
            onRailProximity = onRailProximity,
            onStrokesFinished = viewModel::onStrokesFinished,
            onTapStrokeForAudioSeek = viewModel::seekAudioByStrokeTimestamp,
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
            stripPages = emptyList(),
            strokeRenderGeneration = uiState.strokeRenderGeneration,
            onPdfTextTap = viewModel::onPdfCanvasTap,
            onPointerDownOnCanvas = {
              viewModel.clearSelectedObject()
              viewModel.clearLassoSelection()
            },
            hideAllAnnotations = uiState.hideAllAnnotations,
            onEraseDragWithPressure = { sx, sy, p -> viewModel.eraseDrag(sx, sy, density, p) },
            onFourFingerTap = viewModel::toggleFocusMode,
            penSoundEnabled = uiState.settings.penSoundEnabled,
            penHapticEnabled = uiState.settings.penHapticsEnabled,
            penFeedbackManager = viewModel.penFeedbackManager,
          inkReplayCutoffMs = uiState.inkReplayCutoffMs,
          onMouseWheelScroll = viewModel::handleMouseWheelScroll,
          onMouseWheelZoom = viewModel::handleMouseWheelZoom,
          activeShapeGuide = uiState.activeShapeGuide,
          onTapFloodFill = viewModel::floodFillAtWorldPoint,
          onLongPressFloodFill = { viewModel.deleteFillRegionAtWorldPoint(it) },
          customBrushes = uiState.settings.customBrushes,
          onNudgeDrag = viewModel::nudgeStrokesAt,
          onNudgeEnd = viewModel::commitNudge,
          )
          renderObjectsOverlay(page, uiState.pageObjects, uiState.camera, true)
        }
      }

      val cmpIdx = uiState.foldComparePageIndex
      if (cmpIdx != null && (meta.mode == NotebookMode.PAGED || documentInk)) {
        val cmpPage = uiState.pages.getOrNull(cmpIdx)
        val isLandscapeWindow = viewportSize.width >= viewportSize.height
        if (cmpPage != null) {
          val cmpLayers = cmpPage.layers.map { l ->
            LayerRenderData(
              id = l.id,
              isVisible = l.isVisible,
              opacity = l.opacity,
              isLocked = l.isLocked,
              strokes = uiState.stripLayerStrokes[cmpPage.id]?.get(l.id).orEmpty(),
            )
          }
          val cmpObjects = uiState.stripPageObjects[cmpPage.id] ?: PageObjects()
          val compareBar: @Composable () -> Unit = {
            Surface(
              shape = RoundedCornerShape(12.dp),
              color = MaterialTheme.colorScheme.surface.copy(alpha = 0.9f),
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
              ) {
                Text("比較: P.${cmpIdx + 1}", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                TextButton(onClick = { viewModel.toggleFoldCompare(cmpIdx - 1) }, enabled = cmpIdx > 0) { Text("<") }
                TextButton(onClick = { viewModel.toggleFoldCompare(cmpIdx + 1) }, enabled = cmpIdx < uiState.pages.lastIndex) { Text(">") }
                TextButton(onClick = { viewModel.toggleFoldCompare(cmpIdx) }) { Text("終了") }
              }
            }
          }
          if (isLandscapeWindow) {
            Row(modifier = Modifier.fillMaxSize()) {
              Box(modifier = Modifier.weight(1f).fillMaxHeight().onSizeChanged { primaryPaneSize = it }) {
                renderSinglePageInteractiveLayer()
              }
              Box(modifier = Modifier.width(3.dp).fillMaxHeight().background(MaterialTheme.colorScheme.outlineVariant))
              Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                SecondaryPageInteractivePane(
                  targetPageIndex = cmpIdx,
                  targetPage = cmpPage,
                  pdfBitmap = uiState.foldComparePdfBitmap,
                  defaultTemplate = meta.template,
                  defaultBgColorHex = meta.paperBackgroundColorHex,
                  defaultTexture = meta.paperTexture,
                  smartInversion = uiState.smartInversion,
                  layers = cmpLayers,
                  pageObjects = cmpObjects,
                  activeLayerId = uiState.activeLayerId,
                  strokeRenderer = strokeRenderer,
                  currentBrush = currentBrush,
                  activeTool = uiState.activeTool,
                  selectedShapeType = uiState.selectedShapeType,
                  currentSlot = uiState.currentSlot,
                  isReadingMode = uiState.isReadingMode,
                  stylusOnlyDrawing = uiState.settings.stylusOnlyDrawing,
                  fingerTouchMode = uiState.settings.effectiveFingerMode,
                  isZoomLocked = uiState.isZoomLocked,
                  isCanvasLocked = uiState.isCanvasLocked,
                  leftHandedMode = uiState.settings.leftHandedMode,
                  customEraserDiameter = uiState.settings.customEraserDiameter,
                  eraserSize = uiState.settings.eraserSize,
                  pressureEraseEnabled = uiState.settings.pressureEraseEnabled,
                  stylusPrimaryButtonAction = uiState.settings.stylusPrimaryButtonAction,
                  stylusSecondaryButtonAction = uiState.settings.stylusSecondaryButtonAction,
                  onStylusButtonAction = viewModel::onStylusButtonAction,
                  strokeRenderGeneration = uiState.strokeRenderGeneration,
                  laserNowMs = uiState.laserNowMs,
                  laserDurationMs = uiState.settings.laserDurationMs,
                  resolveMediaFile = { fn -> repository.resolveMediaFile(notebookId, fn) },
                  resolveFontFile = { fn -> File(repository.getFontDir(), fn) },
                  onWritingStart = onWritingStart,
                  onRailProximity = onRailProximity,
                  onStrokesFinished = { viewModel.onStrokesFinishedForPage(cmpIdx, it) },
                  onEraseStart = { viewModel.startEraseForPage(cmpIdx) },
                  onEraseDrag = { sx, sy, cam, pressure -> viewModel.eraseDragForPage(cmpIdx, sx, sy, density, cam, pressure) },
                  onEraseEnd = { viewModel.endEraseForPage(cmpIdx) },
                  onAddShape = { s -> viewModel.addShapeForPage(cmpIdx, s) },
                  onAddTape = { r -> viewModel.addTapeForPage(cmpIdx, r) },
                  onMutateObjects = { persist, tr -> viewModel.mutatePageObjectsForPage(cmpIdx, persist, tr) },
                  onCommitObjects = { viewModel.persistPageObjectsForPage(cmpIdx) },
                  onMoveLasso = { stIdx, objIds, dx, dy -> viewModel.moveLassoSelectionForPage(cmpIdx, stIdx, objIds, dx, dy) },
                  onCommitLassoMove = { viewModel.commitLassoMoveForPage(cmpIdx) },
                  onDeleteLasso = { stIdx, objIds -> viewModel.deleteLassoSelectionForPage(cmpIdx, stIdx, objIds) },
                  onShiftVerticalSpace = { sy, dy -> viewModel.shiftVerticalSpaceForPage(cmpIdx, sy, dy) },
                  onTwoFingerTap = viewModel::undo,
                  onThreeFingerTap = viewModel::redo,
                  onEditTextBox = { editingObjectPageIndex = cmpIdx; editingTextBox = it },
                  onEditStickyNote = { editingObjectPageIndex = cmpIdx; editingStickyNote = it },
                  onEditTableCell = { tblId, r, c -> editingObjectPageIndex = cmpIdx; editingTableCell = Triple(tblId, r, c) },
                  onDuplicateLasso = { stIdx, objIds -> viewModel.duplicateLassoSelectionForPage(cmpIdx, stIdx, objIds) },
                  onTapFloodFill = { wp -> viewModel.floodFillAtWorldPointForPage(cmpIdx, wp) },
                  onLongPressFloodFill = { wp -> viewModel.deleteFillRegionAtWorldPointForPage(cmpIdx, wp) },
                )
                Box(modifier = Modifier.align(Alignment.BottomEnd).padding(12.dp)) { compareBar() }
              }
            }
          } else {
            Column(modifier = Modifier.fillMaxSize()) {
              Box(modifier = Modifier.weight(1f).fillMaxWidth().onSizeChanged { primaryPaneSize = it }) {
                renderSinglePageInteractiveLayer()
              }
              Box(modifier = Modifier.height(3.dp).fillMaxWidth().background(MaterialTheme.colorScheme.outlineVariant))
              Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                SecondaryPageInteractivePane(
                  targetPageIndex = cmpIdx,
                  targetPage = cmpPage,
                  pdfBitmap = uiState.foldComparePdfBitmap,
                  defaultTemplate = meta.template,
                  defaultBgColorHex = meta.paperBackgroundColorHex,
                  defaultTexture = meta.paperTexture,
                  smartInversion = uiState.smartInversion,
                  layers = cmpLayers,
                  pageObjects = cmpObjects,
                  activeLayerId = uiState.activeLayerId,
                  strokeRenderer = strokeRenderer,
                  currentBrush = currentBrush,
                  activeTool = uiState.activeTool,
                  selectedShapeType = uiState.selectedShapeType,
                  currentSlot = uiState.currentSlot,
                  isReadingMode = uiState.isReadingMode,
                  stylusOnlyDrawing = uiState.settings.stylusOnlyDrawing,
                  fingerTouchMode = uiState.settings.effectiveFingerMode,
                  isZoomLocked = uiState.isZoomLocked,
                  isCanvasLocked = uiState.isCanvasLocked,
                  leftHandedMode = uiState.settings.leftHandedMode,
                  customEraserDiameter = uiState.settings.customEraserDiameter,
                  eraserSize = uiState.settings.eraserSize,
                  pressureEraseEnabled = uiState.settings.pressureEraseEnabled,
                  stylusPrimaryButtonAction = uiState.settings.stylusPrimaryButtonAction,
                  stylusSecondaryButtonAction = uiState.settings.stylusSecondaryButtonAction,
                  onStylusButtonAction = viewModel::onStylusButtonAction,
                  strokeRenderGeneration = uiState.strokeRenderGeneration,
                  laserNowMs = uiState.laserNowMs,
                  laserDurationMs = uiState.settings.laserDurationMs,
                  resolveMediaFile = { fn -> repository.resolveMediaFile(notebookId, fn) },
                  resolveFontFile = { fn -> File(repository.getFontDir(), fn) },
                  onWritingStart = onWritingStart,
                  onRailProximity = onRailProximity,
                  onStrokesFinished = { viewModel.onStrokesFinishedForPage(cmpIdx, it) },
                  onEraseStart = { viewModel.startEraseForPage(cmpIdx) },
                  onEraseDrag = { sx, sy, cam, pressure -> viewModel.eraseDragForPage(cmpIdx, sx, sy, density, cam, pressure) },
                  onEraseEnd = { viewModel.endEraseForPage(cmpIdx) },
                  onAddShape = { s -> viewModel.addShapeForPage(cmpIdx, s) },
                  onAddTape = { r -> viewModel.addTapeForPage(cmpIdx, r) },
                  onMutateObjects = { persist, tr -> viewModel.mutatePageObjectsForPage(cmpIdx, persist, tr) },
                  onCommitObjects = { viewModel.persistPageObjectsForPage(cmpIdx) },
                  onMoveLasso = { stIdx, objIds, dx, dy -> viewModel.moveLassoSelectionForPage(cmpIdx, stIdx, objIds, dx, dy) },
                  onCommitLassoMove = { viewModel.commitLassoMoveForPage(cmpIdx) },
                  onDeleteLasso = { stIdx, objIds -> viewModel.deleteLassoSelectionForPage(cmpIdx, stIdx, objIds) },
                  onShiftVerticalSpace = { sy, dy -> viewModel.shiftVerticalSpaceForPage(cmpIdx, sy, dy) },
                  onTwoFingerTap = viewModel::undo,
                  onThreeFingerTap = viewModel::redo,
                  onEditTextBox = { editingObjectPageIndex = cmpIdx; editingTextBox = it },
                  onEditStickyNote = { editingObjectPageIndex = cmpIdx; editingStickyNote = it },
                  onEditTableCell = { tblId, r, c -> editingObjectPageIndex = cmpIdx; editingTableCell = Triple(tblId, r, c) },
                  onDuplicateLasso = { stIdx, objIds -> viewModel.duplicateLassoSelectionForPage(cmpIdx, stIdx, objIds) },
                  onTapFloodFill = { wp -> viewModel.floodFillAtWorldPointForPage(cmpIdx, wp) },
                  onLongPressFloodFill = { wp -> viewModel.deleteFillRegionAtWorldPointForPage(cmpIdx, wp) },
                )
                Box(modifier = Modifier.align(Alignment.BottomEnd).padding(12.dp)) { compareBar() }
              }
            }
          }
        }
      } else if (uiState.pageLayoutMode == PageLayoutMode.FOUR_PAGE_GRID && (meta.mode == NotebookMode.PAGED || documentInk)) {
        val gridStart = (uiState.currentPageIndex / 4) * 4
        val gridLayerPaint = remember { Paint() }
        val gridMultiplyPaint = remember { Paint().apply { blendMode = BlendMode.Multiply } }
        Column(
          modifier = Modifier
            .fillMaxSize()
            .padding(top = 74.dp, bottom = 78.dp, start = 12.dp, end = 12.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          for (rowIdx in 0 until 2) {
            Row(
              modifier = Modifier.weight(1f).fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              for (colIdx in 0 until 2) {
                val pIdx = gridStart + rowIdx * 2 + colIdx
                val gp = uiState.pages.getOrNull(pIdx)
                if (gp != null) {
                  var cellSize by remember(gp.id) { mutableStateOf(IntSize.Zero) }
                  val cellCamera = remember(cellSize, gp.totalWidthDp, gp.totalHeightDp, density) {
                    if (cellSize.width > 0 && cellSize.height > 0) {
                      CanvasCamera.fitPageToViewport(
                        viewportWidthPx = cellSize.width.toFloat(),
                        viewportHeightPx = cellSize.height.toFloat(),
                        pageWidthDp = gp.totalWidthDp,
                        pageHeightDp = gp.totalHeightDp,
                        density = density,
                        paddingPx = 8f * density,
                      )
                    } else {
                      CanvasCamera(zoom = 0.42f, panX = 12f, panY = 12f)
                    }
                  }
                  val isCurGridPage = gp.id == page.id
                  val gpObjects = if (isCurGridPage) uiState.pageObjects else uiState.stripPageObjects[gp.id] ?: PageObjects()
                  val gpStrokesByLayer = if (isCurGridPage) uiState.layerStrokes else uiState.stripLayerStrokes[gp.id].orEmpty()
                  val gpPdfBmp = if (isCurGridPage) (uiState.pdfBitmap ?: uiState.stripPdfBitmaps[gp.id]) else uiState.stripPdfBitmaps[gp.id]
                  val gpTemplate = gp.templateOverride ?: meta.template
                  val gpBgHex = gp.backgroundColorHex ?: meta.paperBackgroundColorHex
                  val gpTexture = gp.paperTexture ?: meta.paperTexture
                  val gpIsDark = uiState.smartInversion || gpTemplate == PaperTemplate.DARK_GRID || gpTexture == PaperTexture.CHALKBOARD ||
                    Color(gpBgHex).let { (0.299f * it.red + 0.587f * it.green + 0.114f * it.blue) < 0.47f }
                  val cellMatrix = remember(cellCamera, density) {
                    cellCamera.worldToScreenAndroidMatrix(density)
                  }
                  Box(
                    modifier = Modifier
                      .weight(1f)
                      .fillMaxHeight()
                      .clip(RoundedCornerShape(10.dp))
                      .border(
                        width = if (pIdx == uiState.currentPageIndex) 2.5.dp else 1.dp,
                        color = if (pIdx == uiState.currentPageIndex) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                        shape = RoundedCornerShape(10.dp),
                      )
                      .onSizeChanged { cellSize = it }
                      .clickable {
                        viewModel.selectPage(pIdx)
                        viewModel.setPageLayoutMode(PageLayoutMode.VERTICAL_CONTINUOUS)
                      },
                  ) {
                    PaperBackgroundCanvas(
                      mode = NotebookMode.PAGED,
                      template = gpTemplate,
                      camera = cellCamera,
                      pageWidthDp = gp.effectiveWidthDp,
                      pageHeightDp = gp.effectiveHeightDp,
                      pageMargin = gp.margin,
                      pdfBitmap = gpPdfBmp,
                      smartInversion = uiState.smartInversion,
                      paperBackgroundColorHex = gpBgHex,
                      paperTexture = gpTexture,
                      customSvgTemplate = gp.customSvgTemplate,
                      paperGradientEndHex = gp.paperGradientEndHex,
                      paperGradientAngleDeg = gp.paperGradientAngleDeg,
                      showTemplateLines = gp.showTemplateLines,
                      gridLineColorHex = gp.gridLineColorHex,
                      gridLineAlpha = gp.gridLineAlpha,
                      gridLineSpacingDp = gp.gridLineSpacingDp,
                      customSectionTitles = gp.customSectionTitles,
                      backgroundDecors = gpObjects.backgroundDecors,
                      resolveMediaFile = { fn -> repository.resolveMediaFile(notebookId, fn) },
                    )
                    UnderInkObjectsLayer(
                      objects = gpObjects,
                      camera = cellCamera,
                      isDarkSurface = gpIsDark,
                      resolveMediaFile = { fn -> repository.resolveMediaFile(notebookId, fn) },
                      resolveFontFile = { fn -> File(repository.getFontDir(), fn) },
                    )
                    Canvas(modifier = Modifier.fillMaxSize()) {
                      val nativeCanvas = drawContext.canvas.nativeCanvas
                      val bounds = drawContext.size.toRect()
                      gp.layers.forEach { layer ->
                        if (!layer.isVisible) return@forEach
                        val layerStrokes = gpStrokesByLayer[layer.id].orEmpty()
                        if (layerStrokes.isEmpty()) return@forEach
                        val clampedOpacity = layer.opacity.coerceIn(0f, 1f)
                        fun drawGridLayer() {
                          layerStrokes.forEach { timed ->
                            val stroke = timed.stroke
                            val needsMultiply = stroke.brush.family == StockBrushes.highlighter() && !uiState.smartInversion
                            if (needsMultiply) {
                              drawContext.canvas.withSaveLayer(bounds, gridMultiplyPaint) {
                                nativeCanvas.withSave {
                                  concat(cellMatrix)
                                  strokeRenderer.draw(
                                    canvas = this,
                                    stroke = stroke,
                                    strokeToScreenTransform = cellMatrix,
                                  )
                                }
                              }
                            } else {
                              nativeCanvas.withSave {
                                concat(cellMatrix)
                                strokeRenderer.draw(
                                  canvas = this,
                                  stroke = stroke,
                                  strokeToScreenTransform = cellMatrix,
                                )
                              }
                            }
                          }
                        }
                        if (clampedOpacity < 0.999f) {
                          gridLayerPaint.alpha = clampedOpacity
                          drawContext.canvas.withSaveLayer(bounds, gridLayerPaint) {
                            drawGridLayer()
                          }
                        } else {
                          drawGridLayer()
                        }
                      }
                      gpObjects.stickyNotes.forEach { sn ->
                        val tl = cellCamera.worldToScreenPoint(Offset(sn.x, sn.y), density)
                        val hDp = if (sn.heightDp > 0f) sn.heightDp else if (sn.isExpanded) 132f else 56f
                        drawRoundRect(
                          color = Color(sn.colorHex),
                          topLeft = tl,
                          size = Size(sn.widthDp * cellCamera.zoom * density, hDp * cellCamera.zoom * density),
                          cornerRadius = CornerRadius(6f * cellCamera.zoom * density),
                        )
                      }
                      gpObjects.tapes.forEach { tp ->
                        val tl = cellCamera.worldToScreenPoint(Offset(tp.x, tp.y), density)
                        drawRoundRect(
                          color = Color(tp.colorHex).copy(alpha = if (tp.isRevealed) 0.25f else 0.92f),
                          topLeft = tl,
                          size = Size(tp.widthDp * cellCamera.zoom * density, tp.heightDp * cellCamera.zoom * density),
                          cornerRadius = CornerRadius(4f * cellCamera.zoom * density),
                        )
                      }
                    }
                    Surface(
                      color = MaterialTheme.colorScheme.surface.copy(alpha = 0.86f),
                      shape = RoundedCornerShape(6.dp),
                      modifier = Modifier.align(Alignment.TopStart).padding(6.dp),
                    ) {
                      Text(
                        "P.${pIdx + 1}",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                      )
                    }
                  }
                } else {
                  Spacer(modifier = Modifier.weight(1f))
                }
              }
            }
          }
        }
      } else if (spread) {
        val nextIdx = uiState.currentPageIndex + 1
        val nextPage = partner
        Row(modifier = Modifier.fillMaxSize()) {
          Box(modifier = Modifier.weight(1f).fillMaxHeight().clipToBounds().onSizeChanged { primaryPaneSize = it }) {
            renderSinglePageInteractiveLayer()
          }
          if (nextPage == null) {
            Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.Center) {
              if (!uiState.isReadingMode && !uiState.isFocusMode) {
                TextButton(onClick = viewModel::addPage) { Text("＋ ページを追加") }
              } else Text("最終ページ", style = MaterialTheme.typography.labelMedium)
            }
          } else if (uiState.spreadNextPageId != nextPage.id) {
            Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.Center) {
              var offerRetry by remember(nextPage.id) { mutableStateOf(false) }
              LaunchedEffect(nextPage.id) { kotlinx.coroutines.delay(1800); offerRetry = true }
              if (offerRetry) TextButton(onClick = viewModel::loadSpreadPartner) { Text("右ページを再読み込み") }
              else Text("読み込み中…", style = MaterialTheme.typography.labelMedium)
            }
          } else {
            val foldHinge = rememberFoldHingeState()
            val hingeGapDp = if (foldHinge.hasVerticalHinge && foldHinge.hingeBoundsPx.width > 0f) {
              (foldHinge.hingeBoundsPx.width / density).coerceIn(2f, 48f).dp
            } else {
              2.dp
            }
            Box(modifier = Modifier.width(hingeGapDp).fillMaxHeight().background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)))
            val nextLayers = nextPage.layers.map { l ->
              LayerRenderData(
                id = l.id,
                isVisible = l.isVisible,
                opacity = l.opacity,
                isLocked = l.isLocked,
                strokes = uiState.stripLayerStrokes[nextPage.id]?.get(l.id).orEmpty(),
              )
            }
            val nextObjects = uiState.stripPageObjects[nextPage.id] ?: PageObjects()
            Box(modifier = Modifier.weight(1f).fillMaxHeight().clipToBounds()) {
              SecondaryPageInteractivePane(
                spreadLeft = page,
                resetSpread = resetSpread,
                targetPageIndex = nextIdx,
                targetPage = nextPage,
                pdfBitmap = uiState.spreadNextPdfBitmap,
                defaultTemplate = meta.template,
                defaultBgColorHex = meta.paperBackgroundColorHex,
                defaultTexture = meta.paperTexture,
                smartInversion = uiState.smartInversion,
                layers = nextLayers,
                pageObjects = nextObjects,
                activeLayerId = uiState.activeLayerId,
                strokeRenderer = strokeRenderer,
                currentBrush = currentBrush,
                activeTool = uiState.activeTool,
                selectedShapeType = uiState.selectedShapeType,
                currentSlot = uiState.currentSlot,
                isReadingMode = uiState.isReadingMode,
                stylusOnlyDrawing = uiState.settings.stylusOnlyDrawing,
                fingerTouchMode = uiState.settings.effectiveFingerMode,
                isZoomLocked = uiState.isZoomLocked,
                isCanvasLocked = uiState.isCanvasLocked,
                leftHandedMode = uiState.settings.leftHandedMode,
                customEraserDiameter = uiState.settings.customEraserDiameter,
                eraserSize = uiState.settings.eraserSize,
                pressureEraseEnabled = uiState.settings.pressureEraseEnabled,
                stylusPrimaryButtonAction = uiState.settings.stylusPrimaryButtonAction,
                stylusSecondaryButtonAction = uiState.settings.stylusSecondaryButtonAction,
                onStylusButtonAction = viewModel::onStylusButtonAction,
                strokeRenderGeneration = uiState.strokeRenderGeneration,
                laserNowMs = uiState.laserNowMs,
                laserDurationMs = uiState.settings.laserDurationMs,
                resolveMediaFile = { fn -> repository.resolveMediaFile(notebookId, fn) },
                resolveFontFile = { fn -> File(repository.getFontDir(), fn) },
                onWritingStart = onWritingStart,
                onRailProximity = onRailProximity,
                onStrokesFinished = { viewModel.onStrokesFinishedForPage(nextIdx, it) },
                onEraseStart = { viewModel.startEraseForPage(nextIdx) },
                onEraseDrag = { sx, sy, cam, pressure -> viewModel.eraseDragForPage(nextIdx, sx, sy, density, cam, pressure) },
                onEraseEnd = { viewModel.endEraseForPage(nextIdx) },
                onAddShape = { s -> viewModel.addShapeForPage(nextIdx, s) },
                onAddTape = { r -> viewModel.addTapeForPage(nextIdx, r) },
                onMutateObjects = { persist, tr -> viewModel.mutatePageObjectsForPage(nextIdx, persist, tr) },
                onCommitObjects = { viewModel.persistPageObjectsForPage(nextIdx) },
                onMoveLasso = { stIdx, objIds, dx, dy -> viewModel.moveLassoSelectionForPage(nextIdx, stIdx, objIds, dx, dy) },
                onCommitLassoMove = { viewModel.commitLassoMoveForPage(nextIdx) },
                onDeleteLasso = { stIdx, objIds -> viewModel.deleteLassoSelectionForPage(nextIdx, stIdx, objIds) },
                onShiftVerticalSpace = { sy, dy -> viewModel.shiftVerticalSpaceForPage(nextIdx, sy, dy) },
                onTwoFingerTap = viewModel::undo,
                onThreeFingerTap = viewModel::redo,
                onEditTextBox = { editingObjectPageIndex = nextIdx; editingTextBox = it },
                onEditStickyNote = { editingObjectPageIndex = nextIdx; editingStickyNote = it },
                onEditTableCell = { tblId, r, c -> editingObjectPageIndex = nextIdx; editingTableCell = Triple(tblId, r, c) },
                onDuplicateLasso = { stIdx, objIds -> viewModel.duplicateLassoSelectionForPage(nextIdx, stIdx, objIds) },
                onTapFloodFill = { wp -> viewModel.floodFillAtWorldPointForPage(nextIdx, wp) },
                onLongPressFloodFill = { wp -> viewModel.deleteFillRegionAtWorldPointForPage(nextIdx, wp) },
              )
            }
          }
        }
      } else if (isContinuousStrip) {
        VerticalStripPaperCanvas(
          visibleSheets = visibleSheets,
          camera = uiState.camera,
          smartInversion = uiState.smartInversion,
          resolveMediaFile = { fn -> repository.resolveMediaFile(notebookId, fn) },
        )
        stripMetrics.getOrNull(uiState.currentPageIndex)?.let { metric ->
          PdfDetailLayer(repository, notebookId, page, uiState.stripPdfBitmaps[page.id] ?: uiState.pdfBitmap,
            VerticalStripLayout.pageCameraFor(uiState.camera, metric.topYDp, density, metric.leftXDp), density, viewportSize,
            uiState.smartInversion, uiState.pageObjects.pdfTextEdits.isNotEmpty())
        }
        uiState.displayRange.forEach { idx ->
          val stripPage = uiState.pages.getOrNull(idx) ?: return@forEach
          val stripMetric = stripMetrics.getOrNull(idx) ?: return@forEach
          val isCurrentStripPage = idx == uiState.currentPageIndex
          val objs = if (isCurrentStripPage) uiState.pageObjects else uiState.stripPageObjects[stripPage.id] ?: PageObjects()
          val tpl = stripPage.templateOverride ?: meta.template
          val bgHex = stripPage.backgroundColorHex ?: meta.paperBackgroundColorHex
          val tex = stripPage.paperTexture ?: meta.paperTexture
          val isDark = uiState.smartInversion || tpl == PaperTemplate.DARK_GRID || tex == PaperTexture.CHALKBOARD ||
            Color(bgHex).let { (0.299f * it.red + 0.587f * it.green + 0.114f * it.blue) < 0.47f }
          key("under_${stripPage.id}") {
            UnderInkObjectsLayer(
              objects = objs,
              camera = VerticalStripLayout.pageCameraFor(uiState.camera, stripMetric.topYDp, density, stripMetric.leftXDp),
              isDarkSurface = isDark,
              resolveMediaFile = { fn -> repository.resolveMediaFile(notebookId, fn) },
              resolveFontFile = { fn -> File(repository.getFontDir(), fn) },
              showTranslationOverlay = uiState.showTranslationOverlay,
              hideAllAnnotations = uiState.hideAllAnnotations,
              scaleConfig = stripPage.scaleConfig,
            )
          }
        }
        DrawingSurface(
          onSwipePage = if (bookFit != null && uiState.camera.zoom <= bookFit.zoom * 1.01f && uiState.pages.size > 1) {
            { step ->
              val forward = (step > 0) != meta.rightBinding
              viewModel.selectDisplayPage(if (forward) uiState.nextIndex else uiState.previousIndex)
            }
          } else null,
          layers = layerRenderList,
          activeLayerId = uiState.activeLayerId,
          activeLayerLocked = uiState.activeLayer?.isLocked == true,
          canvasStrokeRenderer = strokeRenderer,
          currentBrush = currentBrush,
          activeTool = if (uiState.isReadingMode) EditorTool.PAN else uiState.activeTool,
          camera = uiState.camera,
          smartInversion = uiState.smartInversion,
          stylusOnlyDrawing = uiState.settings.stylusOnlyDrawing,
          fingerTouchMode = uiState.settings.effectiveFingerMode,
          isZoomLocked = uiState.isZoomLocked,
          isCanvasLocked = uiState.isCanvasLocked,
          customEraserDiameter = uiState.settings.customEraserDiameter,
          eraserSize = uiState.settings.eraserSize,
          pressureEraseEnabled = uiState.settings.pressureEraseEnabled,
          stylusPrimaryButtonAction = uiState.settings.stylusPrimaryButtonAction,
          stylusSecondaryButtonAction = uiState.settings.stylusSecondaryButtonAction,
          onStylusButtonAction = viewModel::onStylusButtonAction,
          isAudioSyncTapSeekActive = hasAnySyncedAudio && (uiState.audioState.activeClipId != null || uiState.activeTool == EditorTool.PAN),
          audioSyncClipRange = audioSyncClipRange,
          audioSyncCutoffMs = audioSyncCutoffMs,
          onCameraTransform = { c, pan, zoom -> viewModel.transformCamera(c, pan, zoom) },
          onWritingStart = onWritingStart,
          onRailProximity = onRailProximity,
          onStrokesFinished = viewModel::onStrokesFinished,
          onTapStrokeForAudioSeek = viewModel::seekAudioByStrokeTimestamp,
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
          stripPages = visibleStripStrokePages,
          strokeRenderGeneration = uiState.strokeRenderGeneration,
          onPdfTextTap = viewModel::onPdfCanvasTap,
          onPointerDownOnCanvas = {
            viewModel.clearSelectedObject()
            viewModel.clearLassoSelection()
          },
          hideAllAnnotations = uiState.hideAllAnnotations,
          onEraseDragWithPressure = { sx, sy, p -> viewModel.eraseDrag(sx, sy, density, p) },
          onFourFingerTap = viewModel::toggleFocusMode,
          penSoundEnabled = uiState.settings.penSoundEnabled,
          penHapticEnabled = uiState.settings.penHapticsEnabled,
          penFeedbackManager = viewModel.penFeedbackManager,
          inkReplayCutoffMs = uiState.inkReplayCutoffMs,
          onMouseWheelScroll = viewModel::handleMouseWheelScroll,
          onMouseWheelZoom = viewModel::handleMouseWheelZoom,
          activeShapeGuide = uiState.activeShapeGuide,
          onTapFloodFill = viewModel::floodFillAtWorldPoint,
          onLongPressFloodFill = { viewModel.deleteFillRegionAtWorldPoint(it) },
          customBrushes = uiState.settings.customBrushes,
          onNudgeDrag = viewModel::nudgeStrokesAt,
          onNudgeEnd = viewModel::commitNudge,
        )
        uiState.displayRange.forEach { idx ->
          val stripPage = uiState.pages.getOrNull(idx) ?: return@forEach
          val stripMetric = stripMetrics.getOrNull(idx) ?: return@forEach
          val isCurrentStripPage = idx == uiState.currentPageIndex
          key(stripPage.id) {
            renderObjectsOverlay(
              stripPage,
              if (isCurrentStripPage) uiState.pageObjects else uiState.stripPageObjects[stripPage.id] ?: PageObjects(),
              VerticalStripLayout.pageCameraFor(uiState.camera, stripMetric.topYDp, density, stripMetric.leftXDp),
              isCurrentStripPage,
            )
          }
        }
      } else {
        renderSinglePageInteractiveLayer()
      }

      // 3b. Acrobat-Style Direct PDF Inline Text Editor Overlay (Spec B)
      if (meta.hasPdf || uiState.pages.any { it.pdfPageIndex != null }) {
        val activeSession = uiState.activePdfEditSession?.takeIf { uiState.activeTool == EditorTool.PDF_TEXT_EDIT }
        val activeSessionPage = activeSession?.let { s -> uiState.pages.getOrNull(s.pageIndex) }
        val activeSessionTopDp = activeSession?.let { s ->
          if (isContinuousStrip) stripMetrics.getOrNull(s.pageIndex)?.topYDp ?: 0f else 0f
        } ?: 0f
        PdfInlineEditOverlay(
          isPdfTextToolActive = uiState.activeTool == EditorTool.PDF_TEXT_EDIT,
          pageSlices = pdfOutlineSlices,
          session = activeSession,
          activeSessionPage = activeSessionPage,
          activeSessionPageTopYDp = activeSessionTopDp,
          activeSessionPageLeftXDp = if (isContinuousStrip && activeSession != null)
            stripMetrics.getOrNull(activeSession.pageIndex)?.leftXDp ?: 0f else 0f,
          camera = uiState.camera,
          isRebuildingPreview = uiState.isRebuildingPdfPreview,
          smartInversion = uiState.smartInversion,
          onDraftTextChange = viewModel::updatePdfEditDraftText,
          onMoveBox = viewModel::movePdfEditBox,
          onResizeWidth = viewModel::resizePdfEditWidth,
          onCommit = viewModel::commitPdfTextEdit,
          onRevert = viewModel::revertPdfTextEdit,
          onCancel = viewModel::cancelPdfTextEdit,
        )
      }
      }

      } } }
      // 3c. Eye-Care Warm Tint & Draggable 1-Line Reading Ruler Mask (Items 30, 31)
      PaperShade(uiState.settings)
      if((uiState.isRulerVisible || uiState.settings.readingRulerEnabled)&&!muteGuide&&!uiState.isFocusMode) {
        Surface(Modifier.align(Alignment.CenterEnd),shape=RoundedCornerShape(14.dp)){
          Column{
            if(uiState.isRulerVisible){
              TextButton(viewModel::setRulerLock){Text(if(uiState.angleLocked)"固定中" else "角度固定")}
              TextButton(viewModel::setSnap){Text(if(uiState.rulerSnap)"吸着中" else "自由")}
              TextButton({millimeterRuler=!millimeterRuler}){Text(if(millimeterRuler)"目盛 1mm" else "目盛 10dp")}
            }
            if(uiState.settings.readingRulerEnabled){
              TextButton({verticalGuide=!verticalGuide}){Text(if(verticalGuide)"縦書き" else "横書き")}
              TextButton({guideWidth=when(guideWidth){76->36;36->52;else->76}}){Text("幅 $guideWidth")}
              TextButton({viewModel.moveReadingRuler((if(verticalGuide)-1f else 1f)*guideWidth*density/
                (if(verticalGuide)viewportSize.width else viewportSize.height).coerceAtLeast(1))}){Text("次の行")}
            }
          }
        }
      }
      EditorOverlay(uiState.settings.readingRulerEnabled&&!muteGuide&&verticalGuide){
        val frac=uiState.readingRulerOverlayYFraction.coerceIn(0.12f,0.85f)
        Row(Modifier.fillMaxSize()){
          Box(Modifier.weight(frac).fillMaxHeight().background(Color.Black.copy(alpha=.36f)))
          Box(Modifier.width(guideWidth.dp).fillMaxHeight().border(2.dp,Color(0xff38bdf8)).pointerInput(Unit){
            detectHorizontalDragGestures{_,dx->viewModel.moveReadingRuler(dx/viewportSize.width.coerceAtLeast(1))}
          })
          Box(Modifier.weight(1-frac).fillMaxHeight().background(Color.Black.copy(alpha=.36f)))
        }
      }
      EditorOverlay(uiState.settings.readingRulerEnabled&&!muteGuide&&!verticalGuide) {
        val frac = uiState.readingRulerOverlayYFraction.coerceIn(0.12f, 0.85f)
        Column(modifier = Modifier.fillMaxSize()) {
          Box(
            modifier = Modifier
              .fillMaxWidth()
              .weight(frac)
              .background(Color.Black.copy(alpha = 0.42f)),
          )
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .height(guideWidth.dp)
              .border(2.dp, Color(0xFF38BDF8)),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Box(
              contentAlignment = Alignment.Center,
              modifier = Modifier
                .width(44.dp)
                .fillMaxHeight()
                .background(Color(0xFF38BDF8).copy(alpha = 0.25f))
                .pointerInput(Unit) {
                  detectVerticalDragGestures { change, dragY ->
                    change.consume()
                    val h = viewportSize.height.toFloat().coerceAtLeast(1f)
                    viewModel.moveReadingRuler(dragY / h)
                  }
                },
            ) {
              Icon(Icons.Default.UnfoldMore, contentDescription = "リーディング定規を上下移動", tint = Color(0xFF0284C7), modifier = Modifier.size(18.dp))
            }
            Spacer(modifier = Modifier.weight(1f))
            Box(
              contentAlignment = Alignment.Center,
              modifier = Modifier
                .width(44.dp)
                .fillMaxHeight()
                .background(Color(0xFF38BDF8).copy(alpha = 0.25f))
                .pointerInput(Unit) {
                  detectVerticalDragGestures { change, dragY ->
                    change.consume()
                    val h = viewportSize.height.toFloat().coerceAtLeast(1f)
                    viewModel.moveReadingRuler(dragY / h)
                  }
                },
            ) {
              Icon(Icons.Default.UnfoldMore, contentDescription = "リーディング定規を上下移動", tint = Color(0xFF0284C7), modifier = Modifier.size(18.dp))
            }
          }
          Box(
            modifier = Modifier
              .fillMaxWidth()
              .weight((1f - frac).coerceAtLeast(0.05f))
              .background(Color.Black.copy(alpha = 0.42f)),
          )
        }
      }

      if ((meta.mode == NotebookMode.PAGED || documentInk) && (joined || uiState.pageLayoutMode == PageLayoutMode.SINGLE)) {
        PageTurnFeedback(uiState.startIndex, uiState.nextIndex, uiState.pages.size, joined && meta.rightBinding,
          uiState.settings.einkModeEnabled, Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 68.dp))
      }
      if (joined && uiState.leaves.last != uiState.leaves.first &&
        uiState.pages[uiState.leaves.last].id != uiState.spreadNextPageId) {
        var retry by remember(uiState.startIndex) { mutableStateOf(false) }
        LaunchedEffect(uiState.startIndex, retry) { if (!retry) { kotlinx.coroutines.delay(2400); retry = true } }
        Surface(Modifier.align(if (meta.rightBinding) Alignment.CenterStart else Alignment.CenterEnd).padding(12.dp),
          shape = RoundedCornerShape(16.dp), tonalElevation = 4.dp) {
          if (retry) TextButton(onClick = { retry = false; viewModel.loadSpreadPartner() }) { Text("もう一度読み込む") }
          else Text("ページを読み込み中…", modifier = Modifier.padding(12.dp))
        }
      }
      // 4. Top Header Bar (+ Multi-Tab Switcher C-04 + ToolBar when TOP)
      AnimatedVisibility(
        visible = !uiState.isReadingMode && !uiState.isFocusMode,
        modifier = Modifier
          .align(Alignment.TopCenter)
          .onSizeChanged { if(writingDocument)documentHeaderHeight=it.height }
          .statusBarsPadding()
          .padding(horizontal = 12.dp, vertical = 8.dp),
      ) {
        Column(
          verticalArrangement = Arrangement.spacedBy(6.dp),
          horizontalAlignment = Alignment.CenterHorizontally,
        ) {
          EditorTopBar(
            simple = simple,
            onOpenTabs = if (simple) ({ showTabs = !showTabs }) else null,
            title = if (paneKey == "secondary") "② 編集　${meta.title}" else meta.title,
            mode = if(documentInk)NotebookMode.PAGED else meta.mode,
            hasPdf = page.pdfPageIndex!=null,
            pageIndex = uiState.startIndex,
            coverOnly = joined && meta.coverAlone && uiState.startIndex == 0,
            saving = uiState.savingEdits,
            pageCount = uiState.pages.size,
            canUndo = uiState.canUndo,
            canRedo = uiState.canRedo,
            isRecording = uiState.audioState.isRecording,
            showPageNumberHud = uiState.settings.showPageNumberHud,
            layout = uiState.pageLayoutMode,
            onLayout = viewModel::setPageLayoutMode,
            onFocus = viewModel::toggleFocusMode,
            onSearch = { showSearchSheet = true },
            onStopRecord = viewModel::toggleAudioRecording,
            onBack = onBack,
            elapsedMs = uiState.audioState.recordingElapsedMs,
            undoHint = viewModel.historyHint(-1),
            redoHint = viewModel.historyHint(1),
            onUndo = viewModel::undo,
            onRedo = viewModel::redo,
            onJump = viewModel::selectDisplayPage,
            onPrevPage = { viewModel.selectPage(uiState.previousIndex) },
            onNextPage = { viewModel.selectPage(uiState.nextIndex) },
            onOpenPageOverview = { showPageOverviewSheet = true },
            onAddPage = viewModel::addPage,
            onInsertPageBefore = { viewModel.insertPageAt(afterCurrent = false) },
            onInsertPageGrid = { viewModel.insertPageAt(afterCurrent = true, templateOverride = PaperTemplate.GRID) },
            onToggleFoldCompare = { viewModel.toggleFoldCompare() },
            onOpenInsert = { showInsertSheet = true },
            onOpenExport = { showExportSheet = true },
            onEnterReadingMode = viewModel::toggleReadingMode,
            paperStylePresets = uiState.paperStylePresets,
            onInsertPaperPreset = viewModel::insertPageWithPaperPreset,
            onOpenMoreMenu = { showMoreMenuSheet = true },
          )

          if (temporaryInk) TextButton({temporaryInk=false;viewModel.toggleReadingMode()}) {Text("閲覧に戻る")}
          if(documentInk) TextButton({documentInk=false}){Text("本文に戻る")}
          if (!writingDocument) EditorModes(page.id,page.pdfPageIndex != null,
            uiState.activeTool,viewModel::modeTool,{viewModel.addTextBox(it,viewportCenterWorld)},
            {viewModel.loadCurrentPageFormFields(); activeV35Dialog="form_sig"},
            (meta.mode == NotebookMode.PAGED || documentInk) && uiState.currentPageIndex==uiState.pages.lastIndex,viewModel::addPage,if(page.pdfPageIndex!=null || page.memoFor!=null) ({showStudy=true}) else null,uiState.pdfAccess.message)
          if(uiState.activeTool==EditorTool.PDF_TEXT_EDIT && page.pdfPageIndex!=null)
            PdfControls(uiState,viewModel,{showInsertSheet=true},{showPageOverviewSheet=true},viewModel::toggleAnnotationsSidebar,
              {showExportSheet=true},{marginScope=true},{choosePdfImage=true})
          if (if (simple) showTabs else uiState.openTabMetas.size > 1) {
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
              horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              if (simple) HintButton("タブ一覧を閉じる", { showTabs = false }) {
                Icon(Icons.Default.Close, contentDescription = "タブ一覧を閉じる")
              }
              uiState.openTabMetas.forEach { tabMeta ->
                val isCurrentTab = tabMeta.id == notebookId
                Surface(
                  shape = RoundedCornerShape(14.dp),
                  color = if (isCurrentTab) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface.copy(alpha = 0.9f),
                  tonalElevation = 2.dp,
                  modifier = Modifier.clickable {
                    showTabs = false
                    if (!isCurrentTab) onOpenNotebook(tabMeta.id, 0)
                  },
                ) {
                  Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(start = 10.dp, end = 4.dp, top = 3.dp, bottom = 3.dp),
                  ) {
                    Text(
                      tabMeta.title,
                      style = MaterialTheme.typography.labelMedium,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                      modifier = Modifier.widthIn(max = 120.dp),
                    )
                    IconButton(
                      onClick = { viewModel.closeOpenTab(tabMeta.id) },
                      modifier = Modifier.size(48.dp),
                    ) {
                      Icon(Icons.Default.Close, contentDescription = "タブを閉じる", modifier = Modifier.size(18.dp))
                    }
                  }
                }
              }
              OutlinedButton(
                onClick = { showSplitPicker = true },
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                modifier = Modifier.height(48.dp),
              ) {
                Text("＋ 比較", style = MaterialTheme.typography.labelSmall)
              }
            }
          }

          if (toolbarPos == ToolbarPosition.TOP && !writingDocument) {
            EditorToolBar(
              onOrganize = { organizePens = true },
              marker = uiState.currentSlot.toolType == PenToolType.HIGHLIGHTER,
              haptic = uiState.settings.penHapticsEnabled,
              activeTool = uiState.activeTool,
              customEraserDiameter = uiState.settings.customEraserDiameter,
              eraserSize = uiState.settings.eraserSize,
              eraserMode = uiState.eraserMode,
              compact = uiState.settings.compactTools,
              favorites = uiState.settings.favoriteTools,
              groupOrder = uiState.settings.toolGroupOrder,
              onArrangeTools = { pinned, order ->
                viewModel.updateSettingsInline { it.copy(compactTools = true, favoriteTools = pinned, toolGroupOrder = order) }
              },
              onLayoutChange = { compact, pinned ->
                viewModel.updateSettingsInline { it.copy(compactTools = compact, favoriteTools = pinned) }
              },
              doubleSlot = uiState.settings.simplePenDoubleTap,
              onDoublePen = { viewModel.onStylusButtonAction(uiState.settings.stylusDoubleTapAction) },
              onDiameter = { value -> viewModel.updateSettingsInline { it.copy(customEraserDiameter = value) } },
              onEraserSize = viewModel::setEraserSize,
              onEraserMode = viewModel::setEraserMode,
              hasPdf = page.pdfPageIndex != null,
              onInsert = { showInsertSheet = true },
              activeLayerLocked = uiState.activeLayer?.isLocked == true,
              showLabels = uiState.settings.showToolLabels,
              editLayerMode = uiState.editLayerMode,
              toolbarPosition = toolbarPos,
              stylusOnlyDrawing = uiState.settings.stylusOnlyDrawing,
              isCanvasLocked = uiState.isCanvasLocked,
              toolbarSkin = uiState.settings.toolbarSkin,
              onCycleToolbarEdge = {
                val all = ToolbarPosition.entries
                viewModel.setOrientationToolbarPosition(isLandscapeWindow, all[(all.indexOf(toolbarPos) + 1) % all.size])
              },
              onToggleEditLayerMode = viewModel::toggleEditLayerMode,
              onToggleStylusOnlyDrawing = viewModel::toggleStylusOnlyDrawing,
              fingerMode = uiState.settings.effectiveFingerMode, onFinger = viewModel::setFingerTouchMode,
              onToggleCanvasLock = viewModel::toggleCanvasLock,
              onSelectTool = { tool ->
                showBrushQuickPanel = false
                showZoomControls = false
                viewModel.selectTool(tool)
              },
            )
          }

          var hideRecordTip by androidx.compose.runtime.saveable.rememberSaveable(notebookId) { mutableStateOf(false) }
          if (!hideRecordTip && "録音" in meta.tags && uiState.audioClips.isEmpty() && !uiState.audioState.isRecording) {
            Row(verticalAlignment = Alignment.CenterVertically) {
              TextButton({
                if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED)
                  viewModel.toggleAudioRecording()
                else audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
              }) { Text("未録音　録音を開始") }
              IconButton({ hideRecordTip = true }) { Icon(Icons.Default.Close, "録音の案内を閉じる") }
            }
          }
          if (uiState.activeLayer?.isLocked == true || uiState.activeLayer?.isVisible == false || page.layers.size > 1) {
            androidx.compose.material3.TextButton({
              val active = uiState.activeLayer
              when {
                active == null -> showLayerSheet = true
                active.isLocked -> viewModel.toggleLayerLock(active.id)
                !active.isVisible -> viewModel.toggleLayerVisibility(active.id)
                else -> showLayerSheet = true
              }
            }) {
              Text((if (uiState.activeLayer?.isLocked == true) "ロックを解除　" else if (uiState.activeLayer?.isVisible == false) "表示する　" else "描画先　") + uiState.activeLayer?.name.orEmpty(),
                maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
            }
          }
          if (uiState.editLayerMode == EditorEditLayerMode.BACKGROUND && !writingDocument && !uiState.isReadingMode) {
            Surface(
              shape = RoundedCornerShape(16.dp),
              color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.96f),
              tonalElevation = 4.dp,
              shadowElevation = 4.dp,
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
              ) {
                Icon(
                  Icons.Default.Palette,
                  contentDescription = null,
                  tint = MaterialTheme.colorScheme.onTertiaryContainer,
                  modifier = Modifier.size(16.dp),
                )
                Text(
                  "背景をデコるモード中（通常筆記時は自動ロック）",
                  style = MaterialTheme.typography.labelMedium,
                  fontWeight = FontWeight.SemiBold,
                  color = MaterialTheme.colorScheme.onTertiaryContainer,
                )
                TextButton(
                  onClick = { showPaperStudioSheet = true },
                  contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                ) {
                  Text("スタジオ")
                }
                FilledTonalButton(
                  onClick = { viewModel.setEditLayerMode(EditorEditLayerMode.CONTENT) },
                  contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                ) {
                  Text("完了")
                }
              }
            }
          }
        }
      }

      if (uiState.isReadingMode) {
        if ((meta.mode == NotebookMode.PAGED || documentInk)) {
          ReadingPageBar(uiState.startIndex, uiState.pages.size, { viewModel.selectDisplayPage(it) },
            Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 12.dp),
            onContents = { showPageOverviewSheet = true }, onNotes = viewModel::toggleAnnotationsSidebar,
            coverOnly = joined && meta.coverAlone && uiState.startIndex == 0,
            rtl = joined && meta.rightBinding,
            layout = uiState.pageLayoutMode, onLayout = viewModel::setPageLayoutMode)
        }
        Surface(
          modifier = Modifier
            .align(if(uiState.settings.leftHandedMode) Alignment.TopStart else Alignment.TopEnd)
            .statusBarsPadding()
            .padding(16.dp),
          shape = CircleShape,
          tonalElevation = 6.dp,
          shadowElevation = 4.dp,
        ) {
          Row(Modifier.horizontalScroll(rememberScrollState())) {
            TextButton({viewingAngle=(viewingAngle+90)%360}){Text("表示だけ回転 ${viewingAngle}°")}
            TextButton({annotate=!annotate;readingPrefs.edit().putBoolean("pen",annotate).apply()}) {
              Text(if(annotate) "ペンタップで追記" else "ペン入力オフ")
            }
          androidx.compose.material3.TextButton(onClick = viewModel::toggleReadingMode) {
            Icon(Icons.Default.Edit, contentDescription = "閲覧モードを終了")
            Text("書き込みに戻る")
          }
          }
        }
      }

      val handRight = uiState.settings.oneHandedBarOnRight
      fun edgeInset(right: Boolean): androidx.compose.ui.unit.Dp {
        val rail = if (if (right) isRightToolbar else isLeftToolbar) 76 else 0
        val hand = if (uiState.settings.oneHandedFloatingBar && right == handRight) 60 else 0
        return (rail + hand + 6).dp
      }
      // 4b. One-Handed Floating Mini Bar (Spec Item 26)
      if (!uiState.isReadingMode && !uiState.isFocusMode && uiState.settings.oneHandedFloatingBar) {
        Surface(
          shape = RoundedCornerShape(22.dp),
          tonalElevation = 6.dp,
          shadowElevation = 6.dp,
          modifier = Modifier
            .align(if (handRight) Alignment.CenterEnd else Alignment.CenterStart)
            .padding(start = if (handRight) 0.dp else edgeInset(false) - 58.dp,
              end = if (handRight) edgeInset(true) - 58.dp else 0.dp, top = 76.dp, bottom = 76.dp),
        ) {
          Column(
            modifier = Modifier.verticalScroll(rememberScrollState()).padding(vertical = 6.dp, horizontal = 2.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
          ) {
            HintButton("元に戻す", viewModel::undo, enabled = uiState.canUndo) {
              Icon(Icons.AutoMirrored.Filled.Undo, "元に戻す")
            }
            HintButton("やり直す", viewModel::redo, enabled = uiState.canRedo) {
              Icon(Icons.AutoMirrored.Filled.Redo, "やり直す")
            }
            val highlighter = uiState.currentSlot.toolType == PenToolType.HIGHLIGHTER
            listOf(false, true).forEach { mark ->
              ToolChip(uiState.activeTool == EditorTool.PEN && mark == highlighter, Icons.Default.Edit,
                if (mark) "蛍光" else "ペン", false) {
                val target = if (mark) lastMarkerId else lastPenId
                val slot = uiState.penBox.find { it.id == target && (it.toolType == PenToolType.HIGHLIGHTER) == mark }
                  ?: uiState.penBox.find { (it.toolType == PenToolType.HIGHLIGHTER) == mark }
                if (slot != null) pickPen(slot, false) else showPenCustomizerSheet = true
              }
            }
            ToolChip(uiState.activeTool == EditorTool.ERASER, Icons.Default.AutoFixNormal, "消去", false) {
              viewModel.selectTool(EditorTool.ERASER)
            }
            HintButton("移動", { viewModel.selectTool(EditorTool.PAN) }) {
              Icon(Icons.Default.PanTool, contentDescription = "移動", modifier = Modifier.size(18.dp))
            }
          }
        }
      }

      // Keep the canvas mounted while the header and rail change independently.
      EditorOverlay(!uiState.isReadingMode && (!uiState.isFocusMode || (quickWriting && !writingRail.covered)) && !writingDocument) {
        if (isLeftToolbar || isRightToolbar) {
          Box(
            modifier = Modifier
              .align(if (isLeftToolbar) Alignment.CenterStart else Alignment.CenterEnd)
              .padding(horizontal = 8.dp, vertical = 84.dp),
          ) {
            EditorToolBar(
              onOrganize = { organizePens = true },
              marker = uiState.currentSlot.toolType == PenToolType.HIGHLIGHTER,
              haptic = uiState.settings.penHapticsEnabled,
              activeTool = uiState.activeTool,
              customEraserDiameter = uiState.settings.customEraserDiameter,
              eraserSize = uiState.settings.eraserSize,
              eraserMode = uiState.eraserMode,
              compact = uiState.settings.compactTools,
              favorites = uiState.settings.favoriteTools,
              groupOrder = uiState.settings.toolGroupOrder,
              onArrangeTools = { pinned, order ->
                viewModel.updateSettingsInline { it.copy(compactTools = true, favoriteTools = pinned, toolGroupOrder = order) }
              },
              onLayoutChange = { compact, pinned ->
                viewModel.updateSettingsInline { it.copy(compactTools = compact, favoriteTools = pinned) }
              },
              doubleSlot = uiState.settings.simplePenDoubleTap,
              onDoublePen = { viewModel.onStylusButtonAction(uiState.settings.stylusDoubleTapAction) },
              onDiameter = { value -> viewModel.updateSettingsInline { it.copy(customEraserDiameter = value) } },
              onEraserSize = viewModel::setEraserSize,
              onEraserMode = viewModel::setEraserMode,
              hasPdf = page.pdfPageIndex != null,
              onInsert = { showInsertSheet = true },
              activeLayerLocked = uiState.activeLayer?.isLocked == true,
              showLabels = false,
              vertical = true,
              editLayerMode = uiState.editLayerMode,
              toolbarPosition = toolbarPos,
              stylusOnlyDrawing = uiState.settings.stylusOnlyDrawing,
              isCanvasLocked = uiState.isCanvasLocked,
              toolbarSkin = uiState.settings.toolbarSkin,
              onCycleToolbarEdge = {
                val all = ToolbarPosition.entries
                viewModel.setOrientationToolbarPosition(isLandscapeWindow, all[(all.indexOf(toolbarPos) + 1) % all.size])
              },
              onToggleEditLayerMode = viewModel::toggleEditLayerMode,
              onToggleStylusOnlyDrawing = viewModel::toggleStylusOnlyDrawing,
              fingerMode = uiState.settings.effectiveFingerMode, onFinger = viewModel::setFingerTouchMode,
              onToggleCanvasLock = viewModel::toggleCanvasLock,
              onSelectTool = { tool ->
                showBrushQuickPanel = false
                showZoomControls = false
                viewModel.selectTool(tool)
              },
            )
          }
        } else if (isBottomToolbar) {
          Box(
            modifier = Modifier
              .align(if (!quickWriting) Alignment.BottomCenter else if (uiState.settings.leftHandedMode) Alignment.BottomEnd else Alignment.BottomStart)
              .navigationBarsPadding()
              .padding(bottom = if (simple) 8.dp else 68.dp).padding(horizontal = if (simple) 4.dp else 6.dp)
              .onGloballyPositioned { if (quickWriting) writingRail.place(it.boundsInRoot()) },
          ) {
            EditorToolBar(
              simple = simple,
              pens = if (simple) pinnedPens else emptyList(),
              pickedId = uiState.currentSlot.id,
              mono = uiState.settings.einkModeEnabled,
              haptic = uiState.settings.penHapticsEnabled,
              mini = quickWriting,
              availableWidth = (viewportSize.width / density).toInt(),
              onPick = ::pickPen,
              onOrganize = { organizePens = true },
              onExpand = viewModel::toggleFocusMode,
              quickUndo = if (uiState.canUndo) viewModel::undo else null,
              marker = uiState.currentSlot.toolType == PenToolType.HIGHLIGHTER,
              onToggleZoom = { showBrushQuickPanel = false; showZoomControls = !showZoomControls },
              onMarker = { marker ->
                val preferred = if (marker) lastMarkerId else lastPenId
                val index = uiState.penBox.indexOfFirst {
                  it.id == preferred && (it.toolType == PenToolType.HIGHLIGHTER) == marker
                }.takeIf { it >= 0 } ?: uiState.penBox.indexOfFirst { (it.toolType == PenToolType.HIGHLIGHTER) == marker }
                showZoomControls = false
                showBrushQuickPanel = false
                if (index >= 0) viewModel.selectPenSlot(index) else showPenCustomizerSheet = true
              },
              onBrushOptions = { showZoomControls = false; showBrushQuickPanel = !showBrushQuickPanel },
              activeTool = uiState.activeTool,
              customEraserDiameter = uiState.settings.customEraserDiameter,
              eraserSize = uiState.settings.eraserSize,
              eraserMode = uiState.eraserMode,
              compact = uiState.settings.compactTools,
              favorites = uiState.settings.favoriteTools,
              groupOrder = uiState.settings.toolGroupOrder,
              onArrangeTools = { pinned, order ->
                viewModel.updateSettingsInline { it.copy(compactTools = true, favoriteTools = pinned, toolGroupOrder = order) }
              },
              onLayoutChange = { compact, pinned ->
                viewModel.updateSettingsInline { it.copy(compactTools = compact, favoriteTools = pinned) }
              },
              doubleSlot = uiState.settings.simplePenDoubleTap,
              onDoublePen = { viewModel.onStylusButtonAction(uiState.settings.stylusDoubleTapAction) },
              onDiameter = { value -> viewModel.updateSettingsInline { it.copy(customEraserDiameter = value) } },
              onEraserSize = viewModel::setEraserSize,
              onEraserMode = viewModel::setEraserMode,
              hasPdf = page.pdfPageIndex != null,
              onInsert = { showInsertSheet = true },
              activeLayerLocked = uiState.activeLayer?.isLocked == true,
              showLabels = uiState.settings.showToolLabels,
              editLayerMode = uiState.editLayerMode,
              toolbarPosition = toolbarPos,
              stylusOnlyDrawing = uiState.settings.stylusOnlyDrawing,
              isCanvasLocked = uiState.isCanvasLocked,
              toolbarSkin = uiState.settings.toolbarSkin,
              onCycleToolbarEdge = {
                val all = ToolbarPosition.entries
                viewModel.setOrientationToolbarPosition(isLandscapeWindow, all[(all.indexOf(toolbarPos) + 1) % all.size])
              },
              onToggleEditLayerMode = viewModel::toggleEditLayerMode,
              onToggleStylusOnlyDrawing = viewModel::toggleStylusOnlyDrawing,
              fingerMode = uiState.settings.effectiveFingerMode, onFinger = viewModel::setFingerTouchMode,
              onToggleCanvasLock = viewModel::toggleCanvasLock,
              onSelectTool = { tool ->
                showBrushQuickPanel = false
                showZoomControls = false
                viewModel.selectTool(tool)
              },
            )
          }
        }
      }


      // 4e. Floating Live Math Solver Chip & Spellcheck Banner (Items 02, 04)
      uiState.liveMathResult?.let { mathRes ->
        Surface(
          shape = RoundedCornerShape(16.dp),
          color = MaterialTheme.colorScheme.primaryContainer,
          tonalElevation = 6.dp,
          shadowElevation = 6.dp,
          modifier = Modifier
            .align(Alignment.TopCenter)
            .statusBarsPadding()
            .padding(top = 124.dp),
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
          ) {
            Text(
              "計算結果: ${uiState.liveMathExpression.orEmpty()} = $mathRes",
              style = MaterialTheme.typography.labelLarge,
              fontWeight = FontWeight.Bold,
              color = MaterialTheme.colorScheme.onPrimaryContainer,
            )
            TextButton(onClick = viewModel::insertLiveMathResultAsTextBox) { Text("挿入") }
            TextButton(onClick = {
              viewModel.explainLiveMathWithGemini()
              showAudioAiSheet = true
            }) { Text("AI解説") }
            IconButton(onClick = viewModel::dismissLiveMath, modifier = Modifier.size(48.dp)) {
              Icon(Icons.Default.Close, contentDescription = "閉じる", modifier = Modifier.size(16.dp))
            }
          }
        }
      }

      uiState.spellCheckBanner?.let { banner ->
        Surface(
          shape = RoundedCornerShape(14.dp),
          color = MaterialTheme.colorScheme.tertiaryContainer,
          tonalElevation = 6.dp,
          modifier = Modifier
            .align(Alignment.BottomCenter)
            .navigationBarsPadding()
            .padding(horizontal = 24.dp, vertical = 92.dp),
        ) {
          Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Text(
                if (uiState.spellCheckIssues.isEmpty()) banner else "スペルチェック (${uiState.spellCheckIssues.size}件)",
                style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.weight(1f),
              )
              IconButton(onClick = viewModel::dismissSpellCheckBanner, modifier = Modifier.size(48.dp)) {
                Icon(Icons.Default.Close, contentDescription = "閉じる", modifier = Modifier.size(16.dp))
              }
            }
            uiState.spellCheckIssues.forEach { issue ->
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                Text(
                  "${issue.word} → 候補: ${issue.suggestions.joinToString(", ")}",
                  style = MaterialTheme.typography.bodySmall,
                  modifier = Modifier.weight(1f),
                )
                TextButton(onClick = { viewModel.addWordToPersonalDictionary(issue.word) }) {
                  Text("辞書登録")
                }
              }
            }
          }
        }
      }

      // 5. Bottom-Left Dock: Pomodoro Pill + Minimal 5-Color Dock (PRESERVED USER PREFERENCE!)
      EditorOverlay(!uiState.isReadingMode && !uiState.isFocusMode && !writingDocument) {
        Column(
          modifier = Modifier
            .align(if (uiState.settings.leftHandedMode) Alignment.BottomEnd else Alignment.BottomStart)
            .navigationBarsPadding()
            .padding(horizontal = 12.dp).padding(bottom = if (simple) 82.dp else 16.dp, top = 12.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
          horizontalAlignment = Alignment.Start,
        ) {
          if (uiState.pomodoro.isVisible) {
            PomodoroTimerPill(
              state = uiState.pomodoro,
              ambientMode = uiState.settings.ambientSoundMode,
              onCycleAmbientMode = {
                val modes = AmbientSoundMode.entries
                val nextMode = modes[(modes.indexOf(uiState.settings.ambientSoundMode) + 1) % modes.size]
                viewModel.setAmbientSoundMode(nextMode)
              },
              onSetDurationMinutes = viewModel::setPomodoroDurationMinutes,
              ambientVolume = uiState.settings.ambientSoundVolume, onVolume = viewModel::setAmbientSoundVolume,
              onToggleRun = viewModel::toggleTimerRunning,
              onToggleMode = viewModel::toggleTimerStopwatchMode,
              onReset = viewModel::resetTimer,
              onHide = viewModel::toggleTimerVisible,
            )
          }

          AnimatedVisibility(visible = showBrushQuickPanel && uiState.activeTool == EditorTool.PEN, modifier = Modifier.weight(1f, fill = false)) {
            BrushQuickSettingsCard(
              slot = uiState.currentSlot,
              penBox = uiState.penBox,
              selectedSlotIndex = uiState.selectedSlotIndex,
              penCases = uiState.penCases,
              snapToGridEnabled = uiState.settings.snapToGridEnabled,
              onSelectPenSlot = viewModel::selectPenSlot,
              onQuickColor = { showBrushQuickPanel = false; showColorPickerSheet = true },
              onOpenCustomizer = {
                showBrushQuickPanel = false
                showPenCustomizerSheet = true
              },
              onToggleSnapToGrid = viewModel::toggleSnapToGrid,
              onSelectPenCase = viewModel::switchPenCase,
              onSaveNewPenCase = viewModel::saveCurrentAsNewPenCase,
              onRenamePenCase = viewModel::renamePenCase,
              onDeletePenCase = viewModel::deletePenCase,
              onUpdate = { tool, sizeDp, alpha, stab, gamma ->
                viewModel.updateSelectedPenSlot(
                  toolType = tool,
                  sizeDp = sizeDp,
                  alpha = alpha,
                  stabilization = stab,
                  pressureGamma = gamma,
                )
              },
              onClose = { showBrushQuickPanel = false },
            )
          }

          if (!simple || (showBrushQuickPanel && uiState.activeTool == EditorTool.PEN)) ColorPalettePill(
            recentColors = uiState.settings.recentPenColors,
            selectedColorHex = uiState.currentSlot.colorHex,
            isPenToolActive = uiState.activeTool == EditorTool.PEN,
            einkColorLabels = uiState.settings.einkModeEnabled,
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

      // 6. Persistent Edge Prev/Next Page Navigation Buttons (C-21) & Bottom-Right Zoom HUD (C-17)
      if (!uiState.isReadingMode && !uiState.isFocusMode && (meta.mode == NotebookMode.PAGED || documentInk) && uiState.settings.showPersistentPageNavButtons) {
        val reverseEdges = (joined && meta.rightBinding) xor uiState.settings.leftHandedMode
        if (uiState.startIndex > 0) {
          FilledTonalIconButton(
            onClick = { viewModel.selectPage(uiState.previousIndex) },
            modifier = Modifier
              .align(if (reverseEdges) Alignment.CenterEnd else Alignment.CenterStart)
              .padding(start = if (reverseEdges) 0.dp else edgeInset(false), end = if (reverseEdges) edgeInset(true) else 0.dp)
              .size(48.dp),
          ) {
            Icon(if (reverseEdges) Icons.AutoMirrored.Filled.KeyboardArrowRight else Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "前のページへ")
          }
        }
        if (uiState.nextIndex < uiState.pages.size) {
          FilledTonalIconButton(
            onClick = { viewModel.selectPage(uiState.nextIndex) },
            modifier = Modifier
              .align(if (reverseEdges) Alignment.CenterStart else Alignment.CenterEnd)
              .padding(end = if (reverseEdges) 0.dp else edgeInset(true), start = if (reverseEdges) edgeInset(false) else 0.dp)
              .size(48.dp),
          ) {
            Icon(if (reverseEdges) Icons.AutoMirrored.Filled.KeyboardArrowLeft else Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "次のページへ")
          }
        }
      }

      if (isEyedropperActive) {
        Box(
          modifier = Modifier
            .fillMaxSize()
            .pointerInput(uiState.pdfBitmap, uiState.camera, effectiveBgHex) {
              detectTapGestures { tapScreen ->
                val bmp = uiState.pdfBitmap
                val world = uiState.camera.screenToWorldPoint(tapScreen, density)
                if (viewModel.eyedropperPickFromStrokeAt(world)) {
                  isEyedropperActive = false
                  return@detectTapGestures
                }
                val sampled: Long = if (bmp != null) {
                  val nx = ((world.x - page.margin.leftDp) / page.effectiveWidthDp.coerceAtLeast(1f)).coerceIn(0f, 0.999f)
                  val ny = ((world.y - page.margin.topDp) / page.effectiveHeightDp.coerceAtLeast(1f)).coerceIn(0f, 0.999f)
                  val px = (nx * bmp.width).toInt().coerceIn(0, bmp.width - 1)
                  val py = (ny * bmp.height).toInt().coerceIn(0, bmp.height - 1)
                  (bmp.getPixel(px, py).toLong() and 0xFFFFFFL) or 0xFF000000L
                } else {
                  effectiveBgHex
                }
                viewModel.addAndSelectColor(sampled)
                viewModel.reportStatus("スポイトで色を取得しました (#%06X)".format(sampled and 0xFFFFFFL))
                isEyedropperActive = false
              }
            },
        ) {
          Surface(
            color = MaterialTheme.colorScheme.primaryContainer,
            shape = RoundedCornerShape(16.dp),
            shadowElevation = 6.dp,
            modifier = Modifier
              .align(Alignment.TopCenter)
              .padding(top = 72.dp),
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
            ) {
              Icon(Icons.Default.Colorize, contentDescription = null, modifier = Modifier.size(16.dp))
              Text("画面上をタップして色を取得", style = MaterialTheme.typography.labelMedium)
              TextButton(onClick = { isEyedropperActive = false }) { Text("キャンセル") }
            }
          }
        }
      }

      EditorOverlay(!uiState.isReadingMode && !uiState.isFocusMode && (if (simple) showZoomControls else uiState.settings.showQuickHud)) {
        ZoomHudPill(
          zoom = uiState.camera.zoom,
          isZoomLocked = uiState.isZoomLocked,
          isCanvasLocked = uiState.isCanvasLocked,
          activeLayerName = uiState.activeLayer?.name.orEmpty(),
          activeLayerLocked = uiState.activeLayer?.isLocked == true,
          onToggleZoomLock = viewModel::toggleZoomLock,
          onToggleCanvasLock = viewModel::toggleCanvasLock,
          onZoomOut = {
            viewModel.adjustZoom(0.8f, Offset(viewportSize.width / 2f, viewportSize.height / 2f))
          },
          onZoomIn = {
            viewModel.adjustZoom(1.25f, Offset(viewportSize.width / 2f, viewportSize.height / 2f))
          },
          onResetFit = {
            val nextCamera = if ((meta.mode == NotebookMode.PAGED || documentInk)) {
              val useSplit = isSplitPageLayout && primaryPaneSize.width > 0 && primaryPaneSize.height > 0
              val fitW = if (useSplit) primaryPaneSize.width.toFloat() else viewportSize.width.toFloat()
              val fitH = if (useSplit) primaryPaneSize.height.toFloat() else viewportSize.height.toFloat()
              val fitted = CanvasCamera.fitPageToViewport(
                viewportWidthPx = fitW,
                viewportHeightPx = fitH,
                pageWidthDp = page.totalWidthDp,
                pageHeightDp = page.totalHeightDp,
                density = density,
                paddingPx = if (useSplit) 32f * density else 48f * density,
              )
              if (isContinuousStrip && !useSplit) {
                fitted.inStrip(stripMetrics.getOrNull(uiState.currentPageIndex), density)
              } else {
                fitted
              }
            } else {
              CanvasCamera(zoom = 1f, panX = 0f, panY = 0f)
            }
            if (joined || spread) resetSpread++ else viewModel.setCamera(nextCamera)
          },
          modifier = Modifier
            .align(if (uiState.settings.leftHandedMode) Alignment.BottomStart else Alignment.BottomEnd)
            .navigationBarsPadding()
            .padding(start = edgeInset(false), end = edgeInset(true),
              bottom = if (simple || isBottomToolbar) 84.dp else 16.dp),
        )
      }

      if (uiState.quotation!=null || spotlight != null || uiState.isZoomBoxVisible && !uiState.isReadingMode) {
        val anchor = if (isContinuousStrip) stripMetrics.getOrNull(uiState.currentPageIndex)?.origin ?: Offset.Zero else Offset.Zero
        val accent = MaterialTheme.colorScheme.primary
        androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
          fun screen(x: Float, y: Float) = uiState.camera.worldToScreenPoint(anchor + Offset(x, y), density)
          uiState.quotation?.takeIf{it.first==uiState.currentPage?.id}?.second?.let { area->
            val tl=screen(area.left,area.top)
            val br=screen(area.right,area.bottom)
            drawRect(accent,tl,androidx.compose.ui.geometry.Size(br.x-tl.x,br.y-tl.y),style=androidx.compose.ui.graphics.drawscope.Stroke(3.dp.toPx()))
          }
          spotlight?.takeIf { it.first == uiState.currentPageIndex }?.let { (_, y) ->
            val top = screen(0f, y).y
            drawRect(accent.copy(alpha = .2f), Offset(0f, top), androidx.compose.ui.geometry.Size(size.width, 32.dp.toPx()))
          }
          if (uiState.isZoomBoxVisible && !uiState.isReadingMode) {
            val r = uiState.zoomBoxWorldRect
            val start = screen(r.left, r.top)
            val end = screen(r.right, r.bottom)
            drawRect(accent, start, androidx.compose.ui.geometry.Size(end.x - start.x, end.y - start.y),
              style = androidx.compose.ui.graphics.drawscope.Stroke(2.dp.toPx()))
          }
        }
      }
      // 7. Floating Zoom Writing Box (Magnifier) (Spec Item 11)
      if (uiState.isZoomBoxVisible && !uiState.isReadingMode) {
        ZoomWritingBoxOverlay(
          worldRect = uiState.zoomBoxWorldRect,
          currentBrush = currentBrush,
          existingStrokes = uiState.layerStrokes[uiState.activeLayerId].orEmpty(),
          strokeRenderer = strokeRenderer,
          onStrokesFinished = { strokes -> viewModel.onStrokesFinished(strokes, isPageLocalCoordinates = true) },
          onAdvanceRight = { viewModel.advanceZoomBox(carriageReturn = false) },
          margin=uiState.marginForZoom,changeMargin=viewModel::nextZoomMargin,
          onCarriageReturn = { viewModel.advanceZoomBox(carriageReturn = true) },
          onMoveTarget = viewModel::moveZoomBox,
          onClose = viewModel::toggleZoomBox,
          modifier = Modifier
            .align(Alignment.BottomCenter)
            .navigationBarsPadding()
            .padding(bottom = 72.dp),
        )
      }

      // 8. Split Mini Browser / Mind Map Split Panel / Live Speech Caption / Popup Mini Note
      if (uiState.showLiveCaptionPanel) {
        Box(
          modifier = Modifier
            .align(Alignment.BottomCenter)
            .navigationBarsPadding()
            .padding(bottom = 84.dp),
        ) {
          LiveCaptionSummaryPanel(
            isListening = uiState.isSpeechListening,
            transcript = uiState.liveSpeechTranscript,
            isSummarizing = uiState.isSummarizingSpeech,
            statusHint = uiState.liveSpeechHint,
            saveState = uiState.transcriptSave,
            kanariaModelState = uiState.kanariaModelState,
            onDownloadModel = viewModel::downloadKanariaModel,
            onCancelDownload = viewModel::cancelKanariaDownload,
            onStartStop = {
              val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED
              if (granted) {
                viewModel.toggleLiveSpeechListening()
              } else {
                isSpeechPermissionPending = true
                audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
              }
            },
            onClear = viewModel::clearLiveSpeechTranscript,
            onInsertTranscriptToPage = viewModel::insertLiveSpeechToPage,
            onSummarizeWithAi = viewModel::summarizeLiveSpeechWithAi,
            onGenerateQuiz = {
              viewModel.generateQuizFromTranscript(uiState.liveSpeechTranscript, meta.title)
            },
            onClose = viewModel::toggleLiveCaptionPanel,
          )
        }
      }

      if (blockedLayer != null) blockedPoint?.let { point ->
        LaunchedEffect(point) { kotlinx.coroutines.delay(3500); blockedPoint = null }
        val x = (point.x / density - 100f).coerceIn(0f, (viewportSize.width / density - 200f).coerceAtLeast(0f))
        val y = point.y / density
        androidx.compose.material3.FilledTonalButton(onClick = {
          blockedPoint = null
          if (blockedLayer.isLocked) viewModel.toggleLayerLock(blockedLayer.id)
          else viewModel.toggleLayerVisibility(blockedLayer.id)
        }, modifier = Modifier.offset(x.dp, (if (y > 160f) y - 72f else y + 18f).dp).width(200.dp)) {
          Text((if (blockedLayer.isLocked) "ロックを解除　" else "表示する　") + blockedLayer.name,
            maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
        }
      }
      if (uiState.showPopupMiniNote) {
        PopupMiniNoteOverlay(
          reviewCount = uiState.pageObjects.tapes.size,
          onCard = { q, a -> viewModel.insertFlashcardsAsTapes(listOf(q to a)); viewModel.togglePopupMiniNote() },
          onReview = {
            viewModel.togglePopupMiniNote()
            if (uiState.pageObjects.tapes.isEmpty()) viewModel.selectTool(EditorTool.TAPE)
            else viewModel.toggleAllTapesReveal()
          },
          noteText = uiState.popupMiniNoteText,
          onTextChange = viewModel::updatePopupMiniNoteText,
          onInsertAsTextBox = viewModel::insertPopupMiniNoteToPage,
          onClose = viewModel::togglePopupMiniNote,
        )
      }

      // 8d. G-20: Draggable Floating Calculator
      if (uiState.showCalculatorOverlay) {
        FloatingCalculatorOverlay(
          onInsertResult = { expression, result, shift ->
            viewModel.addTextBox(if (expression.isEmpty()) result else "$expression = $result", (uiState.selectedStrokeBoundsWorld?.center ?: viewportCenterWorld) + Offset(0f, shift))
          },
          onDismiss = viewModel::toggleCalculatorOverlay,
        )
      }

      // 8e. G-36: Immersive Reader TTS Line-Focus Overlay
      if (uiState.immersiveReaderState.isActive) {
        Box(
          modifier = Modifier
            .align(Alignment.BottomCenter)
            .navigationBarsPadding()
            .padding(12.dp),
        ) {
          ImmersiveReaderOverlay(
            state = uiState.immersiveReaderState,
            onPlayPause = viewModel::immersivePlayPause,
            onPrev = viewModel::immersivePrev,
            onNext = viewModel::immersiveNext,
            onSelectLine = viewModel::immersiveSelectLine,
            onSetRate = viewModel::immersiveSetRate,
            onClose = viewModel::closeImmersiveReader,
          )
        }
      }


      // 8g. G-48: Focus Mode Corner Restore Pill
      if (uiState.isFocusMode && !uiState.isReadingMode && !quickWriting) {
        Surface(
          onClick = viewModel::toggleFocusMode,
          shape = RoundedCornerShape(16.dp),
          color = MaterialTheme.colorScheme.surface.copy(alpha = 0.72f),
          tonalElevation = 4.dp,
          modifier = Modifier
            .align(if (uiState.settings.leftHandedMode) Alignment.BottomStart else Alignment.BottomEnd)
            .navigationBarsPadding()
            .padding(10.dp),
        ) {
          Row(verticalAlignment=Alignment.CenterVertically) {
            HintButton("ペンの色・太さ",{ showPenCustomizerSheet=true }) { Icon(Icons.Default.Edit,"ペンの色・太さ") }
            Text("道具を表示", style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(horizontal = 14.dp, vertical = 14.dp))
          }
        }
      }

      if(uiState.audioState.isRecording) RecordingStrip(uiState.audioState,viewModel,
        Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom=54.dp))
      mirrorPresentation?.let { display ->
        Surface(shape = RoundedCornerShape(16.dp), modifier = Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 72.dp)) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            var sample by remember { mutableStateOf(true) }
            if (sample) MiniPage(repository,meta,page)
            Column(Modifier.weight(1f)) {
              Text("発表中　${display.display.name}　P.${uiState.currentPageIndex+1}",maxLines = 1,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
              PresenterMemo(page.id)
              TextButton({ sample = !sample }) { Text(if (sample) "見本を閉じる" else "保存済みの見本") }
            }
            TextButton({ display.dismiss(); mirrorPresentation = null }) { Text("停止") }
          }
        }
      }
      if(tapeControls) TapeControls(viewModel,uiState,Modifier.align(Alignment.BottomCenter).navigationBarsPadding(),
        {peeking=it},{tapeControls=false})
      if(uiState.inkReplayActive) ReplayControls(uiState,viewModel,Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top=64.dp))
    }
    }
  }

  // Sheets & Dialogs
  if (showColorPickerSheet) {
    ColorPickerSheet(
      currentColorHex = uiState.currentSlot.colorHex,
      onDismiss = { showColorPickerSheet = false },
      onColorSelected = { chosenHex -> viewModel.addAndSelectColor(chosenHex) },
      onApplyHarmonyPalette = { colors -> viewModel.applyHarmonyPalette(colors) },
      recentColors = uiState.settings.recentPenColors,
      onRemoveRecentColor = viewModel::removeRecentPenColor,
      onStartEyedropper = { isEyedropperActive = true },
    )
  }

  if (showPenCustomizerSheet) {
    PenCustomizerSheet(
      slot = uiState.currentSlot,
      onDismiss = { showPenCustomizerSheet = false },
      onUpdate = { tool, colorHex, sizeDp, alpha, stab ->
        viewModel.updateSelectedPenSlot(
          toolType = tool,
          colorHex = colorHex,
          sizeDp = sizeDp,
          alpha = alpha,
          stabilization = stab,
        )
      },
      recentColors = uiState.settings.recentPenColors,
      onRemoveRecentColor = viewModel::removeRecentPenColor,
      onStartEyedropper = { isEyedropperActive = true },
      eraserFilter = uiState.eraserFilter,
      onSetEraserFilter = viewModel::setEraserFilter,
      lassoFilter = uiState.lassoFilter,
      onSetLassoFilter = viewModel::setLassoFilter,
      eraserPressureSensitive = uiState.settings.pressureEraseEnabled,
      onToggleEraserPressureSensitive = viewModel::toggleEraserPressureSensitive,
      penSoundEnabled = uiState.settings.penSoundEnabled,
      onTogglePenSound = viewModel::togglePenSound,
      penHapticEnabled = uiState.settings.penHapticsEnabled,
      onTogglePenHaptic = viewModel::togglePenHaptic,
      autoLayerByBrushEnabled = uiState.settings.autoLayerByBrush,
      onToggleAutoLayerByBrush = viewModel::toggleAutoLayerByBrush,
      highlighterAutoHorizontalSnap = uiState.settings.highlighterAutoHorizontalSnap,
      snapMode = if (uiState.settings.highlighterAutoHorizontalSnap) 1 else if (uiState.settings.autoStraightenHighlighter) 2 else 0,
      onSnap = { mode -> viewModel.updateSettingsInline { it.copy(highlighterAutoHorizontalSnap = mode == 1, autoStraightenHighlighter = mode == 2) } },
      zeroSwitchPenGesturesEnabled = uiState.settings.zeroSwitchPenGesturesEnabled,
      onToggleZeroSwitchPenGestures = viewModel::toggleZeroSwitchPenGestures,
      magneticSnapEnabled = uiState.settings.magneticSnapEnabled,
      onToggleMagneticSnap = viewModel::toggleMagneticSnap,
      activeShapeGuide = uiState.activeShapeGuide,
      onSelectShapeGuide = viewModel::setActiveShapeGuide,
      onImportCustomFont = { fontPickerLauncher.launch(arrayOf("font/ttf", "font/otf", "application/x-font-ttf", "application/octet-stream", "*/*")) },
    )
  }

  if (showPaperStudioSheet) {
    PaperBackgroundStudioSheet(
      onNextTemplate=viewModel::setNextPaper,
      onDefaultTemplate=viewModel::setTemplate,
      meta = meta,
      currentPage = page,
      editLayerMode = uiState.editLayerMode,
      backgroundDecors = uiState.pageObjects.backgroundDecors,
      selectedDecorId = uiState.selectedBackgroundDecorId,
      savedPresets = uiState.paperStylePresets,
      onUpdatePagePaperStyle = { bg, gradEnd, clearGrad, gradAngle, tex, tmpl, showLines, gridCol, clearGridCol, gridAlpha, spacing, sections, recordUndo ->
        viewModel.updateCurrentPagePaperStyle(
          backgroundColorHex = bg,
          paperGradientEndHex = gradEnd,
          clearGradient = clearGrad,
          paperGradientAngleDeg = gradAngle,
          paperTexture = tex,
          templateOverride = tmpl,
          showTemplateLines = showLines,
          gridLineColorHex = gridCol,
          clearGridLineColor = clearGridCol,
          gridLineAlpha = gridAlpha,
          gridLineSpacingDp = spacing,
          customSectionTitles = sections,
          recordUndo = recordUndo,
        )
      },
      onSetEditLayerMode = viewModel::setEditLayerMode,
      onAddDecoSvg = { svg, w, h -> viewModel.addBackgroundDecorSvg(svg, w, h) },
      onPickDecoImage = { bgDecorImageLauncher.launch(arrayOf("image/*", "image/svg+xml")) },
      onAddWatermarkText = viewModel::addBackgroundWatermarkText,
      onSelectDecor = viewModel::selectBackgroundDecor,
      onUpdateDecorOpacity = viewModel::updateBackgroundDecorOpacity,
      onSetDecorRotation = viewModel::setBackgroundDecorRotation,
      onSetDecorTint = viewModel::setBackgroundDecorTint,
      onResizeDecor = viewModel::resizeBackgroundDecor,
      onToggleDecorClip = viewModel::toggleBackgroundDecorClip,
      onDeleteDecor = viewModel::deleteBackgroundDecor,
      onSavePreset = viewModel::saveCurrentPageAsPaperPreset,
      onApplyPreset = viewModel::applyPaperPresetToCurrentPage,
      onInsertPresetPage = viewModel::insertPageWithPaperPreset,
      onDeletePreset = viewModel::deletePaperPreset,
      onDismiss = { showPaperStudioSheet = false },
    )
  }

  if (showLayerSheet) {
    LayerManagerSheet(
      previews=uiState.layerStrokes,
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

  EditorOverlay(showInsertSheet) {
    InsertAndPageToolsSheet(
      suggestedTab = with(uiState) {
        fun picked(id: String) = id == selectedObjectId || id in selectedObjectIds
        when {
          pageObjects.tables.any { picked(it.id) } || pageObjects.shapes.any { picked(it.id) } -> 1
          pageObjects.tapes.any { picked(it.id) } || pageObjects.pdfHighlights.any { picked(it.id) } -> 3
          else -> 0
        }
      },
      selectedShapeType = uiState.selectedShapeType,
      currentMargin = page.margin,
      bookmarks = uiState.bookmarks,
      onDismiss = { showInsertSheet = false },
      onSelectShapeType = viewModel::selectShapeType,
      onAddTextBox = { viewModel.addTextBox("テキスト", viewportCenterWorld) },
      onAddStickyNote = { viewModel.addStickyNote("付箋メモ", "", viewportCenterWorld) },
      onAddTable = { r, c -> viewModel.addTable(r, c, viewportCenterWorld) },
      onAddBookmark = { label -> viewModel.addBookmark(label, viewportCenterWorld, isOutlineHeading = label.startsWith("#")) },
      onJumpToBookmark = { bm ->
        when {
          !bm.webUrl.isNullOrBlank() -> {
            runCatching {
              context.startActivity(Intent(Intent.ACTION_VIEW, bm.webUrl.toUri()))
            }
          }
          !bm.targetNotebookId.isNullOrBlank() && bm.targetNotebookId != notebookId -> {
            onOpenNotebook(bm.targetNotebookId, bm.pageIndex)
          }
          else -> {
            viewModel.jumpToBookmark(bm, viewportSize.width.toFloat(), viewportSize.height.toFloat(), density)
          }
        }
      },
      onDeleteBookmark = viewModel::deleteBookmark,
      onUpdateMargin = viewModel::updatePageMargin,
      customCsvStamps = uiState.customCsvStamps,
      onInsertCsvTable = { stamp -> viewModel.insertCsvTableStamp(stamp, viewportCenterWorld) },
      onInsertBackgroundSvg = { svg, w, h -> viewModel.addBackgroundDecorSvg(svg, w, h) },
      onInsertExternalPdf = { externalPdfInsertLauncher.launch(arrayOf("application/pdf")) },
      onInsertExternalImage = { externalImageInsertLauncher.launch(arrayOf("image/*")) },
      pdfOpacity = page.pdfOpacity,
      hideAllAnnotations = uiState.hideAllAnnotations,
      showTranslationOverlay = uiState.showTranslationOverlay,
      onSetPdfOpacity = viewModel::setCurrentPagePdfOpacity,
      onAutoTrimPdf = viewModel::autoTrimCurrentPdfPage,
      onExpandSideMargin = { viewModel.expandSelectedPageSideMargin() },
      onToggleHideAllAnnotations = viewModel::toggleHideAllAnnotations,
      onImportPdfAnnotations = viewModel::importExternalAnnotationsOnCurrentPage,
      onMergePdf = { mergePdfLauncher.launch(arrayOf("application/pdf")) },
      onTranslatePdfPage = { all -> if (all) viewModel.translateAllPdfPagesOverlay() else viewModel.translateCurrentPdfPageOverlay() },
      onToggleTranslationOverlay = viewModel::toggleTranslationOverlayVisible,
      onTogglePageOrientation = viewModel::toggleCurrentPageOrientation,
      pageActions = if ((meta.mode == NotebookMode.PAGED || documentInk)) linkedMapOf(
        "次にページを追加" to viewModel::addPage,
        "ノート標準" to { viewModel.insertPageAt(true, standard=true) },
        "白紙" to { viewModel.insertPageAt(true, PaperTemplate.BLANK) },
        "用紙を選ぶ" to { showPaperStudioSheet=true }
      ) else emptyMap(),
      onInsertMultipleBlankPages = { n -> viewModel.insertMultipleBlankPages(n) },
      onCopyPageToNotebook = { showCopyPageNotebookDialog = true },
      onOpenImmersiveReader = viewModel::openImmersiveReader,
      onLaunchInteractiveQuiz = { viewModel.generateInteractiveQuizFromCurrentPage(fromLasso = false) },
      onOpenFreeMediaSheet = viewModel::toggleFreeMediaSheet,
    )
  }

  if (showAudioAiSheet) {
    AudioAndAiSheet(
      summarizing=uiState.summarizing,
      importSound = { showAudioAiSheet = false; audioImportLauncher.launch(arrayOf("audio/*")) },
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
      onSetPlaybackSpeed = viewModel::setAudioPlaybackSpeed,
      onSkipSeconds = { sec -> viewModel.skipAudioByMs(sec * 1000L) },
      onToggleSilenceSkip = viewModel::toggleAudioSilenceSkip,
      onToggleNoiseSuppression = viewModel::toggleAudioNoiseSuppression,
      onAddAudioBookmark = { viewModel.addAudioRecordingBookmark() },
      onExportAllAudioZip = { audioZipCreateLauncher.launch("${meta.title}_audio.zip") },
      kanariaModelState = uiState.kanariaModelState,
      isTranscribingAudio = uiState.isTranscribingAudio,
      transcribingClipId = uiState.transcribingClipId,
      transcribeProgress = uiState.transcribeProgress,
      onDownloadKanaria = viewModel::downloadKanariaModel,
      onCancelKanaria = viewModel::cancelKanariaDownload,
      onSummarizeClipTranscript = viewModel::summarizeClipTranscriptWithGemini,
      onGenerateQuizFromClip = { clip ->
        viewModel.generateQuizFromTranscript(clip.transcript, clip.title)
      },
    )
  }

  EditorOverlay(showExportSheet) {
    val exportPages = remember(uiState.pages, exportIds) {
      if (exportIds.isEmpty()) uiState.pages else uiState.pages.filter { it.id in exportIds }
    }
    ExportSheet(
      paged=meta.mode==NotebookMode.PAGED,
      canKeepText=exportPages.any{it.pdfPageIndex!=null} && exportPages.all{it.pdfPageIndex==null || it.rotationDegrees==0 && it.margin==com.mynote.app.data.PageMargin()},
      selection = exportIds,
      scopeLabel = if (exportIds.isEmpty()) "全${uiState.pages.size}ページ" else
        "選択${exportIds.size}枚　ノート順 " + uiState.pages.mapIndexedNotNull { i, p ->
          if (p.id in exportIds) i + 1 else null
        }.let { com.mynote.app.data.pageRanges(it) },
      pageCount = exportPages.size, currentNumber = uiState.currentPageIndex + 1,
      separateCover = meta.coverAlone,
      preview = { opts, png, index ->
        val leaves = if (png) listOfNotNull(page) else if (opts.asSpread) {
          com.mynote.app.data.bookOrder(exportPages.size, meta.coverAlone, meta.rightBinding)
            .elementAtOrNull(index).orEmpty().map { exportPages[it] }
        } else listOfNotNull(exportPages.getOrNull(index))
        com.mynote.app.data.PdfHelper.handoutSample(repository, meta, leaves, opts,context)
      },
      canSpread = meta.mode == NotebookMode.PAGED && exportPages.size > 1,
      onDismiss = { showExportSheet = false; exportIds = emptySet() },
      onExportPdf = { opts ->
        pendingPdfExportOpts = opts
        pdfCreateLauncher.launch("${meta.title}.pdf")
      },
      onExportPng = { bg, tapes ->
        pendingPngPage = page.id
        pendingPngExportOpts = bg to tapes
        pngCreateLauncher.launch("${meta.title}_P${uiState.currentPageIndex + 1}.png")
      },
      onExportMarkdown = {
        markdownCreateLauncher.launch("${meta.title}.md")
      },
      onExportBackup = {
        backupCreateLauncher.launch("${meta.title}.mynote.zip")
      },
      onSharePdfToDrive = { opts ->
        val tmpFile = GoogleDriveShareHelper.createTempExportFile(context, "${meta.title}.pdf")
        viewModel.exportNotebookPdfToFile(tmpFile, opts) { ok ->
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
      onExportEditableInkPdf = {
        editableInkPdfCreateLauncher.launch("${meta.title}_editable_ink.pdf")
      },
      onPrintNotebook = { viewModel.printCurrentNotebook(context, hideAnswers = it) },
      layers = page.layers,
    )
  }

  EditorOverlay(showPageOverviewSheet) {
    PageOverviewSheet(
      readOnly = uiState.isReadingMode,
      pages = uiState.pages,
      deletedPages = uiState.deletedPages,
      currentPageIndex = uiState.currentPageIndex,
      onDismiss = { showPageOverviewSheet = false },
      onSelectPage = { idx -> viewModel.selectDisplayPage(idx) },
      onDuplicatePage = viewModel::duplicatePage,
      onRotatePage = viewModel::rotatePage,
      onBookmark = { viewModel.addBookmark("${uiState.currentPageIndex + 1}ページ", viewportCenterWorld) },
      onDeleteMany = viewModel::deletePages,
      onDuplicateMany = viewModel::duplicatePages,
      onExportMany = { ids ->
        exportIds = ids.toSet()
        showExportSheet = true
      },
      onMove = viewModel::movePages,
      thumbnail = { item ->
        com.mynote.app.data.PdfHelper.renderPageToBitmap(
          repository, notebookId, meta, item,
          scalePxPerDp = 228f / maxOf(1f, item.totalWidthDp, item.totalHeightDp),
        )
      },
      onDeletePage = viewModel::deletePage,
      onRestoreDeletedPage = viewModel::restoreDeletedPage,
      onRestoreBatch = viewModel::restoreDeletedPages,
      bookmarks = uiState.bookmarks,
    )
  }

  if (showSearchSheet) {
    InNoteSearchSheet(
      results = uiState.searchResults,
      pending = uiState.noteSearchPending,
      failed = uiState.noteSearchFailed,
      onSearch = viewModel::searchInNotebook,
      onReplaceAll = viewModel::replaceInNotebook,
      onReplaceTargets = viewModel::replaceTargets,
      onJumpToPage = { idx -> viewModel.selectDisplayPage(idx) },
      onDismiss = { viewModel.searchInNotebook(""); showSearchSheet = false },
    )
  }

  if (showGeminiStudioSheet) {
    GeminiStudioSheet(
      hasApiKey = uiState.settings.geminiApiKey.isNotBlank(),
      aiBusy = uiState.aiBusy,
      aiResponseText = uiState.aiResponseText,
      hasQuizCsv = !uiState.generatedQuizCsv.isNullOrBlank(),
      onDismiss = { showGeminiStudioSheet = false },
      onGenerateImage = { prompt -> viewModel.generateAiImageAndInsert(prompt, viewportCenterWorld) },
      onPolishSketch = { prompt -> viewModel.polishPageSketchWithAi(prompt, viewportCenterWorld) },
      onGenerateSvgDiagram = { prompt -> viewModel.generateAiSvgAndInsert(prompt, viewportCenterWorld) },
      onGenerateSvgTemplate = viewModel::generateAiPaperTemplate,
      onGenerateQuiz = viewModel::generateQuizFromPage,
      onExportQuizCsv = { ankiCsvCreateLauncher.launch("${meta.title}_quiz.csv") },
    )
  }

  if (showTimelapseSheet) {
    TimelapseSheet(
      pageWidthDp = page.totalWidthDp,
      pageHeightDp = page.totalHeightDp,
      strokes = uiState.movieInk(),number=uiState.currentPageIndex,total=uiState.pages.size,move={viewModel.selectPage(it)},
      onExportGif = { from,to,speed -> viewModel.prepareMovie(MovieRange(page.id,from,to,speed),"gif","${meta.title}_P${uiState.currentPageIndex + 1}.gif") },
      onExportMp4 = { from,to,speed -> viewModel.prepareMovie(MovieRange(page.id,from,to,speed),"mp4","${meta.title}_P${uiState.currentPageIndex + 1}.mp4") },
      onDismiss = { showTimelapseSheet = false },
    )
  }

  if(colorsDialog) AlertDialog({colorsDialog=false},title={Text("画面のみ反転")},text={
    Column {
      Text("書き出しは元の色です")
      TextButton(viewModel::toggleSmartInversion){Text("紙・PDF "+if(uiState.smartInversion)"反転中" else "原色")}
      TextButton({inverseText=!inverseText}){Text("配置した文字 "+if(inverseText)"反転中" else "標準")}
      TextButton({inversePhoto=!inversePhoto}){Text("写真 "+if(inversePhoto)"反転中" else "原色")}
    }
  },confirmButton={TextButton({colorsDialog=false}){Text("閉じる")}})
  if(showReferences) References(repository,uiState,viewModel,onOpenNotebook){showReferences=false}
  if(showStudy) studyHolder.SaveableStateProvider(notebookId){StudyPages(uiState,viewModel,{ selection ->
    pendingPdfExportOpts=com.mynote.app.data.PdfExportOptions(pageSelection=selection)
    pdfCreateLauncher.launch("${meta.title}_教材.pdf")
  }){showStudy=false}}

  if (showSplitPicker) {
    SplitNotebookPickerDialog(
      notebooks = uiState.otherNotebooks,
      onDismiss = { showSplitPicker = false },
      onSelectNotebook = { otherId ->
        showSplitPicker = false
        onRequestSplitNote(otherId)
      },
    )
  }

  if(compareCovers) AlertDialog({compareCovers=false},title={Text("表紙を選択")},text={
    Row(Modifier.horizontalScroll(rememberScrollState())){
      for(option in listOf("先頭","現在のページ","自作表紙")){
        val sample=when(option){
          "先頭"->uiState.pages.firstOrNull()
          "現在のページ"->uiState.currentPage
          else->uiState.pages.firstOrNull{it.isCoverPage}
        }
        Column(horizontalAlignment=Alignment.CenterHorizontally){
          if(sample!=null) MiniPage(repository,meta,sample)
          else Box(Modifier.size(88.dp),contentAlignment=Alignment.Center){Text("＋")}
          TextButton({
            compareCovers=false
            when(option){
              "先頭"->viewModel.useFirstPageCover()
              "現在のページ"->viewModel.coverFromPage()
              else->if(sample==null)confirmCover=true else viewModel.coverFromPage(sample.id)
            }
          }){Text(option)}
        }
      }
    }
  },confirmButton={TextButton({compareCovers=false}){Text("閉じる")}})
  if (confirmCover) ConfirmCover({ confirmCover = false }, viewModel::openOrAddCoverPage, viewModel::useFirstPageCover) {
    uiState.pages.firstOrNull()?.let { MiniPage(repository,meta,it) }
  }
  val directoryState = androidx.compose.runtime.saveable.rememberSaveableStateHolder()
  EditorOverlay(showMoreMenuSheet) {
    directoryState.SaveableStateProvider(notebookId) {
    EditorMoreMenuSheet(
      uiState = uiState,
      extraActions = buildList {
        fun action(group: String, label: String, featured: Boolean = false, run: () -> Unit) {
          add(PanelAction(group, label, featured = featured) { showMoreMenuSheet = false; run() })
        }
        val drawing = !writingDocument
        if (drawing) {
          add(PanelAction("設定", "ペンの色・太さ", keywords = "赤ペン 黒ペン 青ペン 蛍光ペン ペン設定 色を変更") {
            showMoreMenuSheet = false
            showPenCustomizerSheet = true
          })
          add(PanelAction("編集・挿入", "PDF編集", keywords="PDF修正 PDF文字 文字修正 Acrobat 記入 署名") {
            showMoreMenuSheet=false
            if (page.pdfPageIndex != null) viewModel.selectTool(EditorTool.PDF_TEXT_EDIT)
            else android.widget.Toast.makeText(context,"PDFのページを開いてください",android.widget.Toast.LENGTH_LONG).show()
          })
          if(uiState.pages.any{it.pdfPageIndex!=null}) action("表示・移動","教材＋メモ",true){showStudy=true}
          action("ノート・用紙","余白をまとめて変更"){marginScope=true}
          action("編集・挿入", "挿入・余白・表", !meta.hasPdf) { showInsertSheet = true }
          action("編集・挿入", "元に戻す", run = viewModel::undo)
          action("編集・挿入", "やり直し", run = viewModel::redo)
          action("編集・挿入", "レイヤー（${page.layers.size}）") { showLayerSheet = true }
        }
        if ((meta.mode == NotebookMode.PAGED || documentInk)) action("表示・移動","左へ90°回転",run = viewModel::rotateBack)
        if ((meta.mode == NotebookMode.PAGED || documentInk)) action("表示・移動", "ページ一覧・目次・しおり") { showPageOverviewSheet = true }
        action("表示・移動", "閲覧モード", meta.hasPdf, viewModel::toggleReadingMode)
        context.getSharedPreferences("import_sources",0).getString(notebookId,null)?.let { source ->
          action("表示・移動","取り込み元の資料を開く"){
            runCatching {
              context.startActivity(Intent(Intent.ACTION_VIEW,Uri.parse(source)).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
            }.onFailure{viewModel.reportStatus("原本を開けません。保存場所と対応アプリを確認してください")}
          }
        }
        action("表示・移動","移動履歴とリンク",true){showReferences=true}
        action("表示・移動", "ジャンプ元へ戻る", uiState.jumpBackStack.isNotEmpty(), viewModel::navigateBackFromJump)
        action("表示・移動", "ジャンプ先へ進む", uiState.jumpForwardStack.isNotEmpty(), viewModel::navigateForwardFromJump)
        if (drawing) {
          action("表示・移動","反転プレビュー・文字と写真"){colorsDialog=true}
          action("表示・移動","閲覧だけ90°回転"){viewingAngle=(viewingAngle+90)%360;viewModel.toggleReadingMode()}
          action("表示・移動", if (uiState.smartInversion) "スマート反転を解除" else "スマート反転", run = viewModel::toggleSmartInversion)
          if(panes.right!=null){
            action("表示・移動","作業セットをホームに固定",true){panes.save();viewModel.reportStatus("両方の位置をホームに保存しました")}
            action("表示・移動","分割を入れ替える"){panes.reversed=!panes.reversed}
            action("表示・移動",if(panes.linked)"連動送りを解除" else "ページ送りを連動"){panes.linked=!panes.linked}
          }
          action("ノート・用紙","このページを表紙にする"){viewModel.coverFromPage()}
          action("ノート・用紙","表紙を比較して選択"){compareCovers=true}
          action("ノート・用紙", "用紙と背景の編集") { showPaperStudioSheet = true }
          action("ノート・用紙", "背景画像を追加") { bgDecorImageLauncher.launch(arrayOf("image/*", "image/svg+xml")) }
        }
        action("共有・連携", "書き出し", true) { showExportSheet = true }
        action("学習・録音", if (uiState.audioState.isRecording) "録音を停止" else "録音を開始") {
          if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED)
            viewModel.toggleAudioRecording()
          else audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
        action("学習・録音", "音声同期・AIページ分析") { showAudioAiSheet = true }
        action("学習・録音", "集中タイマー・環境音", run = viewModel::toggleTimerVisible)
        action("学習・録音", "マインドマップ", run = viewModel::toggleMindMapPanel)
        action("学習・録音", "暗記メモ", run = viewModel::togglePopupMiniNote)
        action("学習・録音", "リアルタイム文字起こし・AI要約", run = viewModel::toggleLiveCaptionPanel)
        action("表示・移動", "目に優しい温色フィルタ", run = viewModel::toggleEyeCareFilter)
        action("表示・移動", "行を追う読書定規", run = viewModel::toggleReadingRuler)
        action("編集・挿入", "精密作図・角度・半径・頂点"){activeV40Dialog="precision"}
        action("編集・挿入", "分度器", run = viewModel::toggleProtractorVisible)
        action("編集・挿入", "コンパス", run = viewModel::toggleCompassVisible)
      },
      onDismiss = { showMoreMenuSheet = false },
      onAutomaticCover = viewModel::useFirstPageCover,
      onPaperStudio = { showPaperStudioSheet = true },
      onSetFilter = viewModel::setEraserFilter,
      onSetFingerMode = viewModel::setFingerTouchMode,
      onSetEraserMode = viewModel::setEraserMode,
      onRotatePage = viewModel::rotateCurrentPage,
      onSetPageLayout = viewModel::setPageLayoutMode,
      onToggleZoomBox = viewModel::toggleZoomBox,
      onToggleRuler = viewModel::toggleRulerVisible,
      onToggleAllTapes = {tapeControls=true},
      onEditTitle = viewModel::updateNotebookTitle,
      onEditTags = viewModel::updateNotebookTags,
      onNextPaper = viewModel::setNextPaper,
      onAllPaper = viewModel::setAllPaper,
      onSetTemplateCurrentOnly = { t -> viewModel.setPageTemplate(t, currentPageOnly = true) },
      onSetTemplateDefault = { t -> viewModel.setPageTemplate(t, currentPageOnly = false) },
      onSetPaperStyle = viewModel::setPaperTextureAndBg,
      onOpenCoverPage = {
        if (uiState.pages.any { it.isCoverPage }) viewModel.openOrAddCoverPage() else confirmCover = true
      },
      onOpenSplitNotePicker = { showSplitPicker = true },
      onTogglePresentationMirror = {
        val active = mirrorPresentation
        if (active != null) {
          active.dismiss()
          mirrorPresentation = null
          viewModel.reportStatus("外部ディスプレイ発表ミラーリングを終了しました")
        } else {
          val extDisplay = findExternalPresentationDisplay(context)
          if (extDisplay == null) {
            viewModel.reportStatus("外部モニター・HDMI出力が検出されませんでした")
          } else {
            try {
              val pres = ExternalMirrorPresentation(context, extDisplay)
              pres.setOnDismissListener { if (mirrorPresentation === pres) mirrorPresentation = null }
              pres.show()
              mirrorPresentation = pres
              viewModel.reportStatus("外部ディスプレイへクリーン発表画面をミラーリング中")
            } catch (_: android.view.WindowManager.InvalidDisplayException) {
              viewModel.reportStatus("外部画面との接続を確認して、もう一度お試しください")
            }
          }
        }
      },
      isPresentationActive = mirrorPresentation != null,

      onToggleToolLabels = {
        viewModel.updateSettingsInline { it.copy(showToolLabels = !it.showToolLabels) }
      },
      onToggleOneHandedBar = {
        viewModel.updateSettingsInline { it.copy(oneHandedFloatingBar = !it.oneHandedFloatingBar) }
      },
      onOpenGeminiStudio = { showGeminiStudioSheet = true },
      onOpenTimelapse = {
        if (uiState.layerStrokes.values.all { it.isEmpty() }) viewModel.reportStatus("手書きのあるページでタイムラプスを開いてください")
        else showTimelapseSheet = true
      },
      onOpenSearch = { showSearchSheet = true },
      onOpenWebSearch = { viewModel.openWebSearch(meta.title) },
      onInsertImage = { imageInsertLauncher.launch(arrayOf("image/*", "image/svg+xml")) },
      onInsertScan = { launchEditorScan() },
      onImportAudio = { audioImportLauncher.launch(arrayOf("audio/*")) },
      onPinMaterial=viewModel::pinMaterial,
      onReuseMaterial=viewModel::reuseMaterial,
      onRepeatPlacement=viewModel::repeatPlacement,
      onInsertStamp = { stamp -> viewModel.insertCustomStamp(stamp, viewportCenterWorld) },
      onRemoveClipboard = viewModel::removeClipboard,
      onPasteClipboard = { entry -> viewModel.addTextBox(entry.text, viewportCenterWorld) },
      onApplyCustomTemplate = { tmpl -> viewModel.applyCustomSvgTemplateToPage(tmpl.svgContent) },
      onAddPolygonTriangle = { choosePolygon = true },
      onSetEyeCareStrength = viewModel::setEyeCareStrength,
      onToggleOneHandedBarOnRight = viewModel::toggleOneHandedBarOnRight,
      onSetStylusPrimaryAction = viewModel::setStylusPrimaryButtonAction,
      onSetStylusSecondaryAction = viewModel::setStylusSecondaryButtonAction,
      onSimpleDoubleTap = { enabled -> viewModel.updateSettingsInline { it.copy(simplePenDoubleTap = enabled) } },
      onSetStylusDoubleTapAction = viewModel::setStylusDoubleTapAction,
      onSetScribbleSensitivity = viewModel::setScribbleEraseSensitivity,
      onToggleLeftHandedMode = viewModel::toggleLeftHandedMode,
      onSetAmbientVolume = viewModel::setAmbientSoundVolume,
      isLandscape = isLandscapeWindow,
      onSetOrientationToolbarPosition = viewModel::setOrientationToolbarPosition,
      onToggleShowPageNumberHud = viewModel::toggleShowPageNumberHud,
      onWritingOptions = viewModel::updateSettingsInline,
      onBookOptions = viewModel::configureBook,
      onToggleSimpleToolbar = { viewModel.updateSettingsInline { it.copy(simpleToolbar = !it.simpleToolbar) } },
      onToggleWritingFocus = { viewModel.updateSettingsInline { it.copy(hideToolsWhileWriting = !it.hideToolsWhileWriting) } },
      onToggleShowQuickHud = viewModel::toggleShowQuickHud,
      onToggleKeepPaperWhiteInDarkMode = viewModel::toggleKeepPaperWhiteInDarkMode,
      onTogglePersistentPageNavButtons = viewModel::togglePersistentPageNavButtons,
      onToggleFocusMode = viewModel::toggleFocusMode,
      onSetToolbarSkin = viewModel::setToolbarSkin,
      onOpenCalculator = viewModel::toggleCalculatorOverlay,
      onOpenAnnotationsSidebar = viewModel::toggleAnnotationsSidebar,
      onOpenAiWorkspace = { viewModel.toggleAiWorkspacePanel(null) },
      onOpenAlignSheet = viewModel::openAlignSheet,
      onOpenQuickAccessDrawer = viewModel::toggleQuickAccessDrawer,
      onExtractPdfPages = { showExtractPdfDialog = true },
      onOpenV35ProHub = { key ->
        returnToDirectory = key.takeUnless { it in setOf("ink_replay","wikipedia","eink_toggle") }
        when (key) {
          "ink_replay" -> viewModel.toggleInkReplay()
          "snapshots" -> {
            viewModel.refreshSnapshots()
            activeV35Dialog = "snapshots"
          }
          "form_sig" -> {
            viewModel.loadCurrentPageFormFields()
            activeV35Dialog = "form_sig"
          }
          "calendar" -> {
            if (hasCalendarPermission) viewModel.refreshCalendarEvents(context)
            activeV35Dialog = "calendar"
          }
          "video" -> activeV35Dialog = "video"
          "brush_studio" -> activeV40Dialog = "brush_studio"
          "cad_scale" -> activeV40Dialog = "cad_scale"
          "stem_solver" -> viewModel.openStemSolverWithSelection { activeV40Dialog = "stem_solver" }
          "diagram_pptx" -> activeV40Dialog = "diagram_pptx"
          "tile_anki","anki_cards" -> activeV40Dialog = key
          "collab_mirror" -> activeV40Dialog = "collab_mirror"
          "wikipedia" -> viewModel.openWikipediaSidebar()
          "eink_toggle" -> viewModel.toggleEinkMode(!uiState.settings.einkModeEnabled)
          else -> activeV35Dialog = key
        }
      },
    )
  }
  }

  uiState.officeProgress?.let { progress ->
    AlertDialog(onDismissRequest = {}, title = { Text("書き出し中　$progress") },
      text = { androidx.compose.material3.LinearProgressIndicator(Modifier.fillMaxWidth()) },
      confirmButton = { TextButton(onClick = viewModel::stopOfficeExport) { Text("中止") } })
  }

  editingTextBox?.let { tb ->
    val targetPageIdx = editingObjectPageIndex
    EditTextBoxDialog(
      item = tb,
      availableFonts = uiState.availableFonts,
      onDismiss = { editingTextBox = null; editingObjectPageIndex = null },
      onSave = { updated ->
        editingTextBox = null
        editingObjectPageIndex = null
        if (targetPageIdx != null) {
          viewModel.mutatePageObjectsForPage(targetPageIdx, persist = true) { objs ->
            objs.copy(textBoxes = objs.textBoxes.map { if (it.id == updated.id) updated else it })
          }
        } else {
          viewModel.updateTextBox(updated)
        }
      },
      onDelete = {
        editingTextBox = null
        editingObjectPageIndex = null
        if (targetPageIdx != null) {
          viewModel.mutatePageObjectsForPage(targetPageIdx, persist = true) { objs ->
            objs.copy(textBoxes = objs.textBoxes.filterNot { it.id == tb.id })
          }
        } else {
          viewModel.deleteTextBox(tb.id)
        }
      },
      onSaveAsDefaultStyle = viewModel::saveTextBoxAsDefaultStyle,
    )
  }

  editingStickyNote?.let { sn ->
    val targetPageIdx = editingObjectPageIndex
    EditStickyNoteDialog(
      item = sn,
      onDismiss = { editingStickyNote = null; editingObjectPageIndex = null },
      onSave = { updated ->
        editingStickyNote = null
        editingObjectPageIndex = null
        if (targetPageIdx != null) {
          viewModel.mutatePageObjectsForPage(targetPageIdx, persist = true) { objs ->
            objs.copy(stickyNotes = objs.stickyNotes.map { if (it.id == updated.id) updated else it })
          }
        } else {
          viewModel.updateStickyNote(updated)
        }
      },
      onDelete = {
        editingStickyNote = null
        editingObjectPageIndex = null
        if (targetPageIdx != null) {
          viewModel.mutatePageObjectsForPage(targetPageIdx, persist = true) { objs ->
            objs.copy(stickyNotes = objs.stickyNotes.filterNot { it.id == sn.id })
          }
        } else {
          viewModel.deleteStickyNote(sn.id)
        }
      },
    )
  }

  editingTableCell?.let { (tblId, r, c) ->
    val targetPageIdx = editingObjectPageIndex
    val tblObjects = if (targetPageIdx != null) {
      val tp = uiState.pages.getOrNull(targetPageIdx)
      if (tp != null && tp.id == uiState.currentPage?.id) uiState.pageObjects
      else if (tp != null) uiState.stripPageObjects[tp.id] ?: PageObjects()
      else uiState.pageObjects
    } else {
      uiState.pageObjects
    }
    val tblObj = tblObjects.tables.firstOrNull { it.id == tblId }
    val currentVal = tblObj?.let { it.cells.getOrNull(r * it.cols + c) }.orEmpty()
    EditTableCellDialog(
      initialValue = currentVal,
      row = r,
      col = c,
      onDismiss = { editingTableCell = null; editingObjectPageIndex = null },
      onSave = { newVal ->
        editingTableCell = null
        editingObjectPageIndex = null
        if (targetPageIdx != null) {
          viewModel.updateTableCellForPage(targetPageIdx, tblId, r, c, newVal)
        } else {
          viewModel.updateTableCell(tblId, r, c, newVal)
        }
      },
      onSaveAndNext = if (tblObj != null && (r < tblObj.rows - 1 || c < tblObj.cols - 1)) {
        { newVal ->
          if (targetPageIdx != null) {
            viewModel.updateTableCellForPage(targetPageIdx, tblId, r, c, newVal)
          } else {
            viewModel.updateTableCell(tblId, r, c, newVal)
          }
          val nextC = if (c + 1 < tblObj.cols) c + 1 else 0
          val nextR = if (c + 1 < tblObj.cols) r else r + 1
          if (nextR < tblObj.rows) {
            editingTableCell = Triple(tblId, nextR, nextC)
          } else {
            editingTableCell = null
            editingObjectPageIndex = null
          }
        }
      } else null,
    )
  }

  editingTapeLabel?.let { tape ->
    EditTapeLabelDialog(
      tape = tape,
      onDismiss = { editingTapeLabel = null },
      onSave = { newLabel ->
        editingTapeLabel = null
        viewModel.updateTapeLabel(tape.id, newLabel)
      },
    )
  }

  if (uiState.showAiAgentSheet) {
    LaunchedEffect(Unit) {
      viewModel.toggleAiAgentSheet()
      viewModel.toggleAiWorkspacePanel(com.mynote.app.data.AiWorkspaceTab.API_CHAT)
    }
  }

  // New v3.4 Sheets & Dialogs
  if (uiState.showFreeMediaSheet) {
    FreeMediaSearchSheet(
      settings = uiState.settings,
      onInsertMediaBytes = { bytes, caption -> viewModel.insertImageBytesToCurrentPage(bytes, caption) },
      onSaveProviderKey = { prov, key -> viewModel.saveMediaApiKey(prov.name, key) },
      onDismiss = viewModel::toggleFreeMediaSheet,
    )
  }

  uiState.croppingImageId?.let { imgId ->
    val targetImg = uiState.pageObjects.images.firstOrNull { it.id == imgId }
    if (targetImg != null) {
      ImageCropDialog(
        item = targetImg,
        imageFile = repository.resolveMediaFile(notebookId, targetImg.fileName),
        onApplyCrop = { poly -> viewModel.applyImageCrop(imgId, poly) },
        onResetCrop = { viewModel.resetImageCrop(imgId) },
        onDismiss = viewModel::dismissImageCrop,
      )
    }
  }

  if (uiState.showQuizDialog) {
    InteractiveQuizDialog(
      questions = uiState.activeQuizQuestions,
      history = uiState.quizHistory,
      onReview = if (uiState.meta?.isLocked == false) viewModel::saveQuizReview else null,
      reviewStatus = uiState.reviewStatus,
      onRetry = viewModel::resetQuizReview,
      onSaveAttempt = viewModel::recordQuizAttempt,
      onDismiss = viewModel::dismissQuizDialog,
    )
  }

  uiState.activePdfHighlightPopup?.let { hl ->
    AlertDialog(
      onDismissRequest = viewModel::dismissPdfHighlightPopup,
      title = { Text("ハイライトを調べる") },
      text = {
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
          if (hl.extractedText.isNotBlank()) {
            androidx.compose.foundation.text.selection.SelectionContainer {
              Text(hl.extractedText, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
            }
            Text("長押しで単語を選択・コピー", style = MaterialTheme.typography.bodySmall)
          }
          if (hl.translatedText.isNotBlank()) {
            Text("訳: ${hl.translatedText}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
          }
          if (hl.dictionaryNote.isNotBlank()) {
            Text("解説: ${hl.dictionaryNote}", style = MaterialTheme.typography.bodySmall)
          }
          Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
            if (hl.extractedText.isNotBlank()) TextButton(onClick = { openDeviceDictionary(context, hl.extractedText) }) { Text("端末の辞書") }
            FilledTonalButton(onClick = { viewModel.lookupOrTranslateHighlight(hl, "TRANSLATE") }) { Text("翻訳") }
            FilledTonalButton(onClick = { viewModel.lookupOrTranslateHighlight(hl, "DICT") }) { Text("辞書") }
            FilledTonalButton(onClick = { viewModel.lookupOrTranslateHighlight(hl, "ASK") }) { Text("AI解説") }
            FilledTonalButton(onClick = { viewModel.lookupOrTranslateHighlight(hl, "MINDMAP") }) { Text("マップへ") }
            FilledTonalButton(onClick = { viewModel.openWikipediaSidebar(hl.extractedText.take(60)) }) { Text("Wiki") }
          }
          OutlinedButton(
            onClick = { viewModel.createReferenceLinkFromHighlightOrSelection(hl.extractedText.take(20), hl.extractedText) },
            modifier = Modifier.fillMaxWidth(),
          ) { Text("参照リンク付きポップアップメモ作成") }
        }
      },
      confirmButton = {
        TextButton(onClick = viewModel::dismissPdfHighlightPopup) { Text("閉じる") }
      },
      dismissButton = {
        TextButton(onClick = { viewModel.deletePdfHighlight(hl.id) }) {
          Text("削除", color = MaterialTheme.colorScheme.error)
        }
      },
    )
  }

  uiState.activeReferencePreview?.let { link ->
    AlertDialog(
      onDismissRequest = viewModel::dismissReferencePreview,
      title = { Text("参照リンク (p.${link.sourcePageIndex + 1})") },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
          Text(link.label, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
          if (link.excerptText.isNotBlank()) Text(link.excerptText, style = MaterialTheme.typography.bodySmall)
        }
      },
      confirmButton = {
        Button(onClick = { viewModel.jumpToReferenceLink(link) }) { Text("元ページへジャンプ") }
      },
      dismissButton = {
        TextButton(onClick = viewModel::dismissReferencePreview) { Text("閉じる") }
      },
    )
  }

  if (uiState.showAlignSheet) AlignmentDialog(uiState, viewModel)

  if (showCopyPageNotebookDialog) {
    AlertDialog(
      onDismissRequest = { showCopyPageNotebookDialog = false },
      title = { Text("現在ページを別ノートへコピー") },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.verticalScroll(rememberScrollState())) {
          if (uiState.otherNotebooks.isEmpty()) {
            Text("コピー先の他ノートがありません。")
          } else {
            uiState.otherNotebooks.forEach { nb ->
              FilledTonalButton(
                onClick = {
                  showCopyPageNotebookDialog = false
                  viewModel.copyCurrentPageToNotebook(nb.id)
                },
                modifier = Modifier.fillMaxWidth(),
              ) { Text(nb.title) }
            }
          }
        }
      },
      confirmButton = {
        TextButton(onClick = { showCopyPageNotebookDialog = false }) { Text("閉じる") }
      },
    )
  }

  if (choosePolygon) PolygonPicker({ choosePolygon = false }) { vertices ->
    viewModel.addCustomPolygon(vertices, viewportCenterWorld)
    choosePolygon = false
  }
  if (showExtractPdfDialog) {
    ExtractDialog(viewModel, page.pdfPageIndex, { showExtractPdfDialog = false }, { numbers ->
      val matching = com.mynote.app.data.annotatedIds(uiState.pages, page.pdfSourceFileName, numbers)
      showExtractPdfDialog = false
      if (matching == null) {
        android.widget.Toast.makeText(context, "重複または削除されたページがあります。一覧で対象を選び直してください", android.widget.Toast.LENGTH_LONG).show()
        showPageOverviewSheet = true
      } else {
        exportIds = matching
        showExportSheet = true
      }
    }) {
      extractSource = uiState.currentPage?.id.orEmpty()
      pendingExtractPages = it
      showExtractPdfDialog = false
      extractPdfCreateLauncher.launch("${meta.title}_extracted.pdf")
    }
  }

  editingShapeLabel?.let { shape ->
    var labelEdit by remember(shape.id) { mutableStateOf(shape.labelText) }
    AlertDialog(
      onDismissRequest = { editingShapeLabel = null },
      title = { Text("図形内テキストラベル") },
      text = {
        OutlinedTextField(
          value = labelEdit,
          onValueChange = { labelEdit = it },
          label = { Text("図形の中央に表示する文字") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
      },
      confirmButton = {
        TextButton(
          onClick = {
            editingShapeLabel = null
            viewModel.updateShapeLabel(shape.id, labelEdit)
          },
        ) { Text("保存") }
      },
      dismissButton = {
        TextButton(onClick = { editingShapeLabel = null }) { Text("キャンセル") }
      },
    )
  }

  when (activeV35Dialog) {
    "graph" -> FunctionGraphPlotterDialog(
      graphs = uiState.pageObjects.images.filter { it.graphRecipe!=null },
      onInsertGraphBitmap = { bmp, expr, recipe, id ->
        activeV35Dialog = null
        viewModel.insertCapturedBitmap(bmp,viewportCenterWorld,"y = $expr",recipe,id)
      },
      onDismiss = {
        if (returnToDirectory != null && returnToDirectory == activeV35Dialog) showMoreMenuSheet = true
        returnToDirectory = null
        activeV35Dialog = null
      },
    )
    "form_sig" -> PdfFormAndSignatureDialog(
      formFields = uiState.pageFormFields,
      savedSignatures = uiState.settings.savedSignatures,
      onSaveFormValues = { vals ->
        viewModel.saveCurrentPageFormValues(vals) { if(activeV35Dialog=="form_sig")activeV35Dialog=null }
      },
      saving=uiState.isRebuildingPdfPreview,
      feedback=uiState.statusMessage,
      onSaveSignature = viewModel::saveSignatureStamp,
      onInsertSignatureSvg = { svg ->
        activeV35Dialog = null
        viewModel.insertSignatureStampSvg(svg)
      },
      onDeleteSignature = viewModel::deleteSignatureStamp,
      onDismiss = {
        if (returnToDirectory != null && returnToDirectory == activeV35Dialog) showMoreMenuSheet = true
        returnToDirectory = null
        activeV35Dialog = null
      },
    )
    "snapshots" -> VersionHistoryDialog(
      liveCount = uiState.pages.size,
      differences = { id -> com.mynote.app.data.SnapshotHistoryManager.comparePages(repository.getNotebookDir(notebookId), id, uiState.pages) },
      snapshots = uiState.snapshots,
      versionImage = { id ->
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
          if (!id.matches(Regex("snap_[a-zA-Z0-9_-]+"))) null else {
            val folder = com.mynote.app.data.SnapshotHistoryManager.snapshotsDir(repository.getNotebookDir(notebookId))
            val file = java.io.File(folder, "$id/preview.png")
            if (file.isFile) com.mynote.app.ui.home.previewPhoto(context, android.net.Uri.fromFile(file)) else null
          }
        }
      },
      onCreateManualSnapshot = viewModel::createManualSnapshot,
      copyVersion = { id -> activeV35Dialog=null;viewModel.copyVersion(id) },
      onRestoreSnapshot = { snapId ->
        activeV35Dialog = null
        viewModel.restoreSnapshot(snapId)
      },
      onDeleteSnapshot = viewModel::deleteSnapshot,
      onDismiss = {
        if (returnToDirectory != null && returnToDirectory == activeV35Dialog) showMoreMenuSheet = true
        returnToDirectory = null
        activeV35Dialog = null
      },
    )
    "ask_latex" -> AskNotesAndLatexDialog(
      localSearch = { words,source ->
        val ids = repository.matchingPages(words,source)
        (listOf(meta) + uiState.otherNotebooks).mapNotNull { b-> ids[b.id]?.takeUnless{b.isLocked||b.deletedAtMs!=null}?.let{b.copy(lastViewedPageIndex=it)} }
      },
      initialLatex = uiState.extractedLatexCode.orEmpty(),
      isBusy = uiState.aiBusy,
      citationResult = uiState.citationAnswer,
      onAskCrossNotebooks = viewModel::askCrossNotebooks,
      resolveSource = { book,id -> repository.loadDocument(book)?.pages?.indexOfFirst { it.id==id } ?: -1 },
      onJumpToCitation = { targetNbId, pageIdx ->
        activeV35Dialog = null
        if (targetNbId == notebookId) viewModel.selectPage(pageIdx)
        else onOpenNotebook(targetNbId, pageIdx)
      },
      onDismiss = {
        if (returnToDirectory != null && returnToDirectory == activeV35Dialog) showMoreMenuSheet = true
        returnToDirectory = null
        activeV35Dialog = null
      },
    )
    "links" -> InternalLinkPickerDialog(
      currentNotebookId = notebookId,
      currentPageCount = uiState.pages.size,
      allNotebooks = uiState.otherNotebooks,
      currentPageLinks = uiState.pageObjects.internalLinks,
      pageTitle = { number -> uiState.bookmarks.firstOrNull { it.pageIndex == number && it.targetNotebookId == null }?.label },
      targetImage = { id, index ->
        try {
          val book = repository.loadNotebookDocument(id)
          val target = book?.pages?.getOrNull(index)
          if (book != null && target != null && (id == notebookId ||
              (!book.meta.isLocked && uiState.otherNotebooks.any { it.id == id })) && maxOf(target.totalWidthDp, target.totalHeightDp) < 4000f) {
            com.mynote.app.data.PdfHelper.renderPageToBitmap(repository, id, book.meta, target,
              240f / maxOf(target.totalWidthDp, target.totalHeightDp)) to
              book.bookmarks.firstOrNull { it.pageIndex == index && it.targetNotebookId == null }?.label
          } else null
        } catch (cancel: kotlinx.coroutines.CancellationException) { throw cancel }
        catch (_: Exception) { null }
        catch (_: OutOfMemoryError) { null }
      },
      onCreateLink = { label, targetNbId, targetPageIdx, targetTitle ->
        viewModel.addInternalLink(label, targetNbId, targetPageIdx, targetTitle)
      },
      onJumpLink = { link ->
        activeV35Dialog = null
        visit(link)
      },
      onDeleteLink = viewModel::deleteInternalLink,
      onDismiss = {
        if (returnToDirectory != null && returnToDirectory == activeV35Dialog) showMoreMenuSheet = true
        returnToDirectory = null
        activeV35Dialog = null
      },
    )
    "video" -> VideoLectureStudyDialog(
      initialVideoUri = activeVideoUri,
      initialSeekMs = activeVideoSeekMs,
      isAiBusy = uiState.aiBusy,
      aiAnalysis = uiState.videoAiAnalysis,
      onCaptureFrameAndInsert = { bmp, ms, uri ->
        activeV35Dialog = null
        activeVideoSeekMs = ms
        activeVideoUri = uri
        viewModel.insertVideoFrameImage(bmp, ms, uri)
      },
      onRunAiAnalysis = { uriOrUrl -> viewModel.analyzeVideoWithAi(context, uriOrUrl) },
      onInsertFlashcardTapes = { cards ->
        activeV35Dialog = null
        viewModel.insertFlashcardsAsTapes(cards)
      },
      onPickLocalVideo = { videoPickerLauncher.launch(arrayOf("video/*")) },
      onDismiss = {
        if (returnToDirectory != null && returnToDirectory == activeV35Dialog) showMoreMenuSheet = true
        returnToDirectory = null
        activeV35Dialog = null
      },
    )
    "calendar" -> CalendarSyncDialog(
      hasPermission = hasCalendarPermission,
      calendars = uiState.deviceCalendars,
      todayEvents = uiState.todayCalendarEvents,
      onRequestPermission = {
        calendarPermLauncher.launch(arrayOf(Manifest.permission.READ_CALENDAR, Manifest.permission.WRITE_CALENDAR))
      },
      onRefreshEvents = { viewModel.refreshCalendarEvents(context) },
      onInsertAgendaIntoPage = { events ->
        activeV35Dialog = null
        viewModel.insertCalendarAgenda(events)
      },
      onPushTaskToCalendar = { calId, title, start, minutes -> viewModel.pushTaskToCalendar(context, calId, title, start, minutes) },
      onDismiss = {
        if (returnToDirectory != null && returnToDirectory == activeV35Dialog) showMoreMenuSheet = true
        returnToDirectory = null
        activeV35Dialog = null
      },
    )
    "pro_studio", "pro_formats" -> ProExportAndAiStudioDialog(
      formatsFirst = activeV35Dialog == "pro_formats",
      isAiBusy = uiState.aiBusy,
      onSketchToImage = { p ->
        activeV35Dialog = null
        viewModel.sketchToImageCurrentPage(p)
      },
      onGenerateEditableDiagram = { topic ->
        activeV35Dialog = null
        viewModel.generateEditableDiagramOnPage(topic)
      },
      onInsertAiHandwritingSummary = {
        activeV35Dialog = null
        viewModel.insertAiHandwritingSummary()
      },
      onGenerateAiCoverArt = {
        activeV35Dialog = null
        viewModel.generateContentAiCoverArt()
      },
      onExportDocx = {
        activeV35Dialog = null
        officeTarget="docx"
      },
      onExportPptx = {
        activeV35Dialog = null
        officeTarget="pptx"
      },
      onExportDxf = {
        activeV35Dialog = null
        dxfExportLauncher.launch("${meta.title}_P${uiState.currentPageIndex + 1}.dxf")
      },
      onExportPsd = {
        activeV35Dialog = null
        psdExportLauncher.launch("${meta.title}_P${uiState.currentPageIndex + 1}.psd")
      },
      onExportCleanSvg = {
        activeV35Dialog = null
        cleanSvgExportLauncher.launch("${meta.title}_P${uiState.currentPageIndex + 1}_clean.svg")
      },
      onDismiss = {
        if (returnToDirectory != null && returnToDirectory == activeV35Dialog) showMoreMenuSheet = true
        returnToDirectory = null
        activeV35Dialog = null
      },
    )
  }

  if (perspectiveWarpDialogOpen) {
    val b = uiState.selectedStrokeBoundsWorld
    var topPinch by remember { mutableStateOf(0.22f) }
    var skewX by remember { mutableStateOf(0.15f) }
    AlertDialog(
      onDismissRequest = { perspectiveWarpDialogOpen = false },
      title = { Text("4点遠近パース変形") },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text("選択中の手書きストロークを遠近台形・斜体へ射影変換します。", style = MaterialTheme.typography.bodySmall)
          Text("上辺すぼめ量: ${(topPinch * 100).toInt()}%", style = MaterialTheme.typography.labelMedium)
          Slider(value = topPinch, onValueChange = { topPinch = it }, valueRange = -0.35f..0.42f)
          Text("横シアー傾斜: ${(skewX * 100).toInt()}%", style = MaterialTheme.typography.labelMedium)
          Slider(value = skewX, onValueChange = { skewX = it }, valueRange = -0.35f..0.35f)
        }
      },
      confirmButton = {
        Button(
          enabled = b != null,
          onClick = {
            perspectiveWarpDialogOpen = false
            if (b != null) {
              val src = listOf(
                Offset(b.left, b.top),
                Offset(b.right, b.top),
                Offset(b.right, b.bottom),
                Offset(b.left, b.bottom),
              )
              val dxTop = b.width * topPinch
              val skew = b.width * skewX
              val dst = listOf(
                Offset(b.left + dxTop + skew, b.top),
                Offset(b.right - dxTop + skew, b.top),
                Offset(b.right - skew, b.bottom),
                Offset(b.left - skew, b.bottom),
              )
              viewModel.applyLassoPerspectiveWarp(src, dst)
            }
          },
        ) { Text("遠近変換を適用") }
      },
      dismissButton = {
        TextButton(onClick = { perspectiveWarpDialogOpen = false }) { Text("キャンセル") }
      },
    )
  }

  when (activeV40Dialog) {
    "precision" -> PrecisionSheet(uiState,viewModel){activeV40Dialog=null}
    "diagram_pptx" -> DiagramDialog(uiState,{ activeV40Dialog = null }, viewModel::beautifyDiagramOnCurrentPage) {
      editableDiagramPptxLauncher.launch("${meta.title}_diagram.pptx")
    }
    "brush_studio" -> CustomBrushStudioDialog(
      existingBrushes = uiState.settings.customBrushes,
      activeBrushId = uiState.settings.activeCustomBrushId,
      onSaveAndSelectBrush = { profile ->
        activeV40Dialog = null
        viewModel.saveAndSelectCustomBrush(profile)
      },
      onClearCustomBrush = {
        activeV40Dialog = null
        viewModel.clearActiveCustomBrush()
      },
      onImportBrushJson = { rawJson -> viewModel.importCustomBrushJson(rawJson) },
      onDismiss = {
        if (returnToDirectory != null && returnToDirectory == activeV40Dialog) showMoreMenuSheet = true
        returnToDirectory = null
        activeV40Dialog = null
      },
    )
    "cad_scale" -> CadScaleCalibrationDialog(
      currentScale = page.scaleConfig,
      sample={com.mynote.app.data.PdfHelper.renderPageToBitmap(repository,notebookId,meta,page,1.2f,context=context)},
      paper=page,
      initialSpan = viewModel.computeLastDrawnSpanDp(),
      onApplyScale = { cfg ->
        activeV40Dialog = null
        viewModel.updatePageScaleConfig(cfg)
      },
      onDismiss = {
        if (returnToDirectory != null && returnToDirectory == activeV40Dialog) showMoreMenuSheet = true
        returnToDirectory = null
        activeV40Dialog = null
      },
    )
    "stem_solver" -> StemSolverDialog(
      initialInput = uiState.stemSolverInitialInput,
      onInsertResultToPage = { summary, latex ->
        activeV40Dialog = null
        viewModel.insertStemResultToPage(summary, latex)
      },
      onDismiss = {
        if (returnToDirectory != null && returnToDirectory == activeV40Dialog) showMoreMenuSheet = true
        returnToDirectory = null
        activeV40Dialog = null
      },
    )
    "tile_anki","anki_cards" -> InfiniteTilingAndAnkiDialog(
      startCards=activeV40Dialog=="anki_cards",
      previewCards={
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
          uiState.pages.flatMap { p ->
            val objs=if(p.id==page.id) uiState.pageObjects else repository.loadPageObjects(notebookId,p.id)
            com.mynote.app.data.AnkiApkgExporter.buildCardSpecsFromNotebook(meta.title,listOf(p),mapOf(p.id to objs))
          }
        }
      },
      countItems = { cards, size ->
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
          var count = 0
          for (item in uiState.pages) {
            kotlinx.coroutines.yield()
            val objects = if (item.id == page.id) uiState.pageObjects else repository.loadPageObjects(notebookId, item.id)
            count += if (cards) objects.tapes.size + objects.stickyNotes.count { it.title.isNotBlank() && it.body.isNotBlank() }
            else com.mynote.app.data.InfiniteCanvasTilingExporter.pageTiles(repository, notebookId, item, objects, size).size
          }
          count
        }
      },
      currentTileGuide = page.infiniteTileGuide,
      onSelectTileGuide = viewModel::setInfiniteTileGuide,
      onExportTiledPdf = { tileSize ->
        pendingExportTileSize = tileSize
        activeV40Dialog = null
        tiledPdfExportLauncher.launch("${meta.title}_tiled.pdf")
      },
      onExportAnkiApkg = { copy ->
        ankiCopy=copy
        activeV40Dialog = null
        ankiApkgExportLauncher.launch("${meta.title}.apkg")
      },
      onDismiss = {
        if (returnToDirectory != null && returnToDirectory == activeV40Dialog) showMoreMenuSheet = true
        returnToDirectory = null
        activeV40Dialog = null
      },
    )
    "collab_mirror" -> CollabAndMirrorDialog(
      currentBookId=meta.id,
      isServerRunning = uiState.isMirrorServerRunning,
      serverUrl = uiState.mirrorServerUrl,
      einkEnabled = uiState.settings.einkModeEnabled,
      shareConfig = uiState.activeShareLink, notebookTitle = meta.title,
      comments = uiState.pageObjects.comments,
      onToggleEinkMode = viewModel::toggleEinkMode,
      onToggleServer = viewModel::toggleMirrorServer,
      onCreateShareLink = viewModel::createCollabShareLink,
      onRevokeShareLink = viewModel::revokeCollabShareLink,
      onAddComment = { text -> viewModel.addPageComment(text) },
      onToggleResolveComment = viewModel::toggleResolveComment,
      onDismiss = {
        if (returnToDirectory != null && returnToDirectory == activeV40Dialog) showMoreMenuSheet = true
        returnToDirectory = null
        activeV40Dialog = null
      },
    )
  }

  uiState.activeCommentThreadId?.let { tid ->
    val thread = uiState.pageObjects.comments.firstOrNull { it.id == tid }
    if (thread != null) {
      PageCommentThreadDialog(
        thread = thread,
        onAddReply = viewModel::replyPageComment,
        onToggleResolve = viewModel::toggleResolveComment,
        onDeleteThread = viewModel::deleteCommentThread,
        onDismiss = { viewModel.openCommentThread(null) },
      )
    }
  }
}


// Isolate large modal callback trees from the drawing pane and compose only the open panel.
@Composable
private fun EditorOverlay(visible: Boolean, content: @Composable () -> Unit) {
  if (visible) content()
}

@Composable
internal fun EditorToolBar(
  activeTool: EditorTool,
  hasPdf: Boolean,
  activeLayerLocked: Boolean,
  showLabels: Boolean,
  vertical: Boolean = false,
  editLayerMode: EditorEditLayerMode = EditorEditLayerMode.CONTENT,
  toolbarPosition: ToolbarPosition = ToolbarPosition.TOP,
  stylusOnlyDrawing: Boolean = true,
  isCanvasLocked: Boolean = false,
  toolbarSkin: ToolbarSkin = ToolbarSkin.DEFAULT,
  onCycleToolbarEdge: () -> Unit = {},
  onToggleEditLayerMode: () -> Unit = {},
  onToggleStylusOnlyDrawing: () -> Unit = {},
  fingerMode: FingerTouchMode? = null,
  onFinger: ((FingerTouchMode) -> Unit)? = null,
  onToggleCanvasLock: () -> Unit = {},
  compact: Boolean = false,
  favorites: List<String> = emptyList(),
  onLayoutChange: (Boolean, List<String>) -> Unit = { _, _ -> },
  groupOrder: List<String> = emptyList(),
  onArrangeTools: ((List<String>, List<String>) -> Unit)? = null,
  simple: Boolean = false,
  pens: List<PenSlot> = emptyList(),
  pickedId: String = "",
  mono: Boolean = false,
  haptic: Boolean = false,
  mini: Boolean = false,
  onPick: (PenSlot, Boolean) -> Unit = { _, _ -> },
  onOrganize: () -> Unit = {},
  onExpand: () -> Unit = {},
  quickUndo: (() -> Unit)? = null,
  marker: Boolean = false,
  onBrushOptions: () -> Unit = {},
  onMarker: (Boolean) -> Unit = {},
  onInsert: () -> Unit = {},
  onToggleZoom: () -> Unit = {},
  doubleSlot: Boolean = false,
  onDoublePen: () -> Unit = {},
  customEraserDiameter: Float = 0f,
  onDiameter: (Float) -> Unit = {},
  eraserSize: EraserSize = EraserSize.SMALL,
  eraserMode: EraserMode = EraserMode.PARTIAL_SEGMENT,
  onEraserSize: (EraserSize) -> Unit = {},
  onEraserMode: (EraserMode) -> Unit = {},
  availableWidth: Int = 0,
  onSelectTool: (EditorTool) -> Unit,
) {
  val feedback = androidx.compose.ui.platform.LocalHapticFeedback.current
  fun selectTool(tool: EditorTool) {
    if (haptic && activeTool != tool) feedback.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
    onSelectTool(tool)
  }
  val actualWidth = availableWidth.takeIf { it > 0 } ?: androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp
  val slots = toolbarSlots(actualWidth)
  val limited = simple && !vertical && actualWidth < 580
  val penLimit = if (mini || limited && compact) (slots - 3).coerceAtLeast(1) else pens.size
  val content: @Composable () -> Unit = content@{
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val clickJob = remember { arrayOfNulls<kotlinx.coroutines.Job>(1) }
    DisposableEffect(activeTool, pickedId) { onDispose { clickJob[0]?.cancel() } }
    val lastPen = remember { longArrayOf(-1000L) }
    val lastSlot = remember { arrayOfNulls<String>(1) }
    val timeout = androidx.compose.ui.platform.LocalViewConfiguration.current.doubleTapTimeoutMillis
    val tools = remember(hasPdf) {
      listOfNotNull(
        Triple(EditorTool.LASSO, Icons.Default.Gesture, "なげなわ"),
        Triple(EditorTool.SHAPE, Icons.Default.Category, "図形"),
        Triple(EditorTool.TAPE, Icons.Default.VisibilityOff, "テープ"),
        Triple(EditorTool.VERTICAL_SPACE, Icons.Default.UnfoldMore, "縦余白"),
        Triple(EditorTool.LASER, Icons.Default.Flare, "レーザー"),
        if (hasPdf) Triple(EditorTool.PDF_TEXT_EDIT, Icons.Default.TextFields, "PDF文字") else null,
        Triple(EditorTool.FILL_REGION, Icons.Default.FormatColorFill, "塗り潰し"),
        Triple(EditorTool.NUDGE, Icons.Default.Waves, "押し曲げ"),
        Triple(EditorTool.PAN, Icons.Default.PanTool, "移動"),
      )
    }
    var menu by remember { mutableStateOf(false) }
    var arranging by remember { mutableStateOf(false) }
    if (arranging) ArrangeTools(tools, favorites, groupOrder, onArrangeTools ?: { pinned, _ -> onLayoutChange(true, pinned) }) { arranging = false }
    for (block in orderedGroups(groupOrder)) androidx.compose.runtime.key(block) {
      when (block) {
        "pens" -> {
          if (simple && pens.isNotEmpty()) {
            if (mini) {
              HintButton("道具を表示", onExpand) {
                val more = pens.size - penLimit
                Box {
                  Icon(Icons.Default.KeyboardArrowUp, if (more > 0) "道具を表示　ほか${more}本" else "道具を表示")
                  if (more > 0) Text("+$more",Modifier.align(Alignment.TopEnd),style = MaterialTheme.typography.labelSmall)
                }
              }

            }
            val limit = penLimit
            visiblePens(pens, limit, pickedId).forEach { slot ->
              PenKey(slot, activeTool == EditorTool.PEN && slot.id == pickedId, mono, haptic,
                {
                  val now = android.os.SystemClock.uptimeMillis()
                  if (doubleSlot && lastSlot[0] == slot.id && slot.id == pickedId && activeTool == EditorTool.PEN && now - lastPen[0] in 1..timeout) {
                    lastPen[0] = -1000L
                    clickJob[0]?.cancel()
                    onDoublePen()
                  } else {
                    lastPen[0] = now
                    lastSlot[0] = slot.id
                    clickJob[0]?.cancel()
                    if (doubleSlot && slot.id == pickedId && activeTool == EditorTool.PEN) {
                      clickJob[0] = scope.launch { kotlinx.coroutines.delay(timeout); onPick(slot, false) }
                    } else onPick(slot, false)
                  }
                }, { onPick(slot, true) })
            }
          } else if (simple) {
            val pen = activeTool == EditorTool.PEN
            ToolChip(pen && !marker, Icons.Default.Edit, "ペン", showLabel = false) {
              if (pen && !marker) onBrushOptions() else if (marker) onMarker(false) else selectTool(EditorTool.PEN)
            }
            ToolChip(pen && marker, Icons.Default.Colorize, "蛍光", showLabel = false) {
              if (pen && marker) onBrushOptions() else onMarker(true)
            }
          } else ToolChip(activeTool == EditorTool.PEN, Icons.Default.Edit, if (marker) "蛍光" else "ペン", showLabel = false) {
            val now = android.os.SystemClock.uptimeMillis()
            if (now - lastPen[0] in 1..timeout && activeTool == EditorTool.PEN) {
              lastPen[0] = -1000L
              onDoublePen()
            } else {
              lastPen[0] = now
              selectTool(EditorTool.PEN)
            }
          }
        }
        "eraser" -> {
          var expanded by remember(activeTool) { mutableStateOf(false) }
          Box {
            Row(verticalAlignment = Alignment.CenterVertically) {
            if (!simple && !vertical) {
              val mode = if (eraserMode == EraserMode.STROKE_ALL) "線全体" else eraserMode.displayName
              val diameterLabel = if (customEraserDiameter > 0) "${customEraserDiameter.toInt()}dp" else eraserSize.label
              val active = activeTool == EditorTool.ERASER
              FilterChip(active, { if (active) expanded = true else selectTool(EditorTool.ERASER) },
                modifier = Modifier.width(152.dp),
                leadingIcon = { Icon(Icons.Default.AutoFixNormal, "消去",Modifier.size(18.dp)) },
                label = { Text(if (!active) "消去" else if (eraserMode == EraserMode.ZERO_WIDTH_SLICE) "$mode ▾" else "$mode・$diameterLabel ▾",maxLines = 1) })
            } else if (activeTool == EditorTool.ERASER) {
              val label = when (eraserMode) {
                EraserMode.STROKE_ALL -> "線全体"
                EraserMode.ZERO_WIDTH_SLICE -> "切断"
                else -> "${(customEraserDiameter.takeIf { it > 0 } ?: eraserSize.radiusDp * 2).toInt()}dp"
              }
              ToolHint("${eraserMode.displayName}　幅とモードを変更") {
                Column(Modifier.size(48.dp).clip(RoundedCornerShape(12.dp))
                  .background(if (eraserMode == EraserMode.STROKE_ALL) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.primaryContainer)
                  .clickable { expanded = true }.semantics { contentDescription = "消去" },
                  horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                  ToolGlyph("消去", MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(21.dp))
                  Text(label, style = MaterialTheme.typography.labelSmall, maxLines = 1)
                }
              }
            } else ToolChip(activeTool == EditorTool.ERASER, Icons.Default.AutoFixNormal, "消去", showLabels && !simple) {
              if (activeTool == EditorTool.ERASER) expanded = true else selectTool(EditorTool.ERASER)
            }
            }
              DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                if (eraserMode != EraserMode.ZERO_WIDTH_SLICE) {
                  var diameter by remember(customEraserDiameter, eraserSize) {
                    mutableStateOf(if (customEraserDiameter > 0) customEraserDiameter else eraserSize.radiusDp * 2)
                  }
                  Column(Modifier.width(236.dp).padding(horizontal = 16.dp)) {
                    Text("消す幅　${diameter.toInt()} dp")
                    Slider(
                      value = diameter,
                      onValueChange = { diameter = kotlin.math.round(it) },
                      valueRange = com.mynote.app.data.ERASER_WIDTH,
                      steps = 58,
                      onValueChangeFinished = { onDiameter(diameter) },
                    )
                  }
                  EraserSize.entries.forEach { option ->
                    DropdownMenuItem(
                      text = { Text(if (customEraserDiameter == 0f && option == eraserSize) "✓ ${option.label}" else option.label) },
                      leadingIcon = {
                        val color = MaterialTheme.colorScheme.primary
                        androidx.compose.foundation.Canvas(Modifier.size(32.dp)) {
                          drawCircle(color, radius = option.radiusDp.dp.toPx())
                        }
                      },
                      onClick = { onEraserSize(option); expanded = false },
                    )
                  }
                  androidx.compose.material3.HorizontalDivider()
                }
                EraserMode.entries.forEach { mode ->
                  DropdownMenuItem(
                    text = { Text(if (mode == eraserMode) "✓ ${mode.displayName}" else mode.displayName) },
                    onClick = { onEraserMode(mode); expanded = false },
                  )
                }
              }
            }
        }
        "menu" -> if (!mini) {
          Box {
            if (simple) HintButton("道具と挿入", onClick = { menu = true }) {
              Box {
                Icon(Icons.Default.MoreHoriz, "道具と挿入")
                if (penLimit < pens.size) Text("+${pens.size - penLimit}", Modifier.align(Alignment.TopEnd)
                  .background(MaterialTheme.colorScheme.primaryContainer, RoundedCornerShape(6.dp)), style = MaterialTheme.typography.labelSmall)
              }
            } else FilterChip(selected = menu, onClick = { menu = true }, label = { Text("道具 ▾") })
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
              var options by remember { mutableStateOf(false) }
              if (simple) Row(Modifier.padding(horizontal = 12.dp),horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilterChip(!options, { options = false }, label = { Text("道具") })
                FilterChip(options, { options = true }, label = { Text("操作設定") })
              }
              if (!simple || !options) {
              if(simple) DropdownMenuItem(text={Text("挿入")},leadingIcon={Icon(Icons.Default.Add,null)},onClick={menu=false;onInsert()})
              Text("道具を選ぶ", Modifier.padding(horizontal = 16.dp), style = MaterialTheme.typography.labelMedium)
              tools.forEach { (tool, icon, label) ->
                DropdownMenuItem(
                  text = { Text(label) },
                  leadingIcon = { ToolSymbol(icon, label) },
                  onClick = { menu = false; selectTool(tool) },
                )
              }
              HorizontalDivider()
              if (!simple) DropdownMenuItem(text = { Text("このノートのペンを並べ替え") }, onClick = { menu = false; onOrganize() })
              if (simple) {

                if (pens.size > penLimit) {
                  Text("ほかのペン　${pens.size - penLimit}本", Modifier.padding(horizontal = 16.dp))
                  Row(Modifier.horizontalScroll(rememberScrollState())) {
                    pens.filterNot { it in visiblePens(pens, penLimit, pickedId) }.forEach { slot ->
                      PenKey(slot, false, mono, haptic, { menu = false; onPick(slot, false) }, { menu = false; onPick(slot, true) })
                    }
                  }
                }
                if (pens.isNotEmpty()) {
                  DropdownMenuItem(text = { Text("ペンの色・太さ") }, onClick = { menu = false; selectTool(EditorTool.PEN); onBrushOptions() })
                  DropdownMenuItem(text = { Text("蛍光ペン") }, onClick = { menu = false; onMarker(true) })
                }
              }
              }
              if (!simple || options) {
              if (simple) {
                if (pens.isNotEmpty()) DropdownMenuItem(text = { Text("このノートのペンを並べ替え") }, onClick = { menu = false; onOrganize() })
                DropdownMenuItem(text = { Text("ズームとロック") }, onClick = { menu = false; onToggleZoom() })
                DropdownMenuItem(text = { Text(if (isCanvasLocked) "画面固定を解除" else "画面固定") },
                  onClick = { menu = false; onToggleCanvasLock() })
                DropdownMenuItem(text = { Text(if (editLayerMode == EditorEditLayerMode.BACKGROUND) "本文に戻る" else "背景編集") },
                  onClick = { menu = false; onToggleEditLayerMode() })
              }
              DropdownMenuItem(
                text = { Text("道具の表示・並べ替え") },
                onClick = { menu = false; arranging = true },
              )
              if (onFinger != null) {
                Text("指の動作", Modifier.padding(horizontal = 16.dp), style = MaterialTheme.typography.labelMedium)
                Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 8.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                  FingerTouchMode.entries.forEach { mode ->
                    FilterChip(mode == fingerMode, { onFinger(mode); menu = false }, label = { Text(mode.displayName) })
                  }
                }
              } else DropdownMenuItem(
                  text = { Text(if (stylusOnlyDrawing) "指で描く" else "指を移動専用にする") },
                  leadingIcon = { Icon(Icons.Default.TouchApp, null) },
                  onClick = { menu = false; onToggleStylusOnlyDrawing() },
                )
                DropdownMenuItem(
                  text = { Text(if (compact) "すべて横に並べる" else "よく使う道具だけ表示") },
                  onClick = { onLayoutChange(!compact, favorites); menu = false },
                )
              }
            }
          }
        }
        "tools" -> if (!mini) {
          tools.filter { !compact || it.first.name in favorites || activeTool == it.first }
            .sortedBy { favorites.indexOf(it.first.name).let { index -> if (index < 0) Int.MAX_VALUE else index } }
            .forEach { (tool, icon, label) ->
              ToolChip(activeTool == tool, icon, label, showLabels && !limited) { selectTool(tool) }
            }
        }
        else -> Unit
      }
      Unit
    }
    if (mini) {
      HintButton("元に戻す", enabled = quickUndo != null, onClick = { quickUndo?.invoke() }) {
        Icon(Icons.AutoMirrored.Filled.Undo, "元に戻す")
      }
      return@content
    }
    if (!simple) {
      FilterChip(
        selected = !stylusOnlyDrawing,
        onClick = { if (onFinger == null) onToggleStylusOnlyDrawing() else menu = true },
        leadingIcon = {
          Icon(Icons.Default.TouchApp, contentDescription = null, modifier = Modifier.size(14.dp))
        },
        label = {
          Text(
            fingerMode?.let { "指　${it.displayName}" } ?: if (stylusOnlyDrawing) "指で移動" else "指で描く",
            style = MaterialTheme.typography.labelSmall,
          )
        },
      )
      FilterChip(
        selected = isCanvasLocked,
        onClick = onToggleCanvasLock,
        leadingIcon = {
          Icon(if (isCanvasLocked) Icons.Default.Lock else Icons.Default.LockOpen, contentDescription = null, modifier = Modifier.size(14.dp))
        },
        label = {
          Text(
            if (isCanvasLocked) "固定中" else "画面固定",
            style = MaterialTheme.typography.labelSmall,
          )
        },
      )
      FilterChip(
        selected = editLayerMode == EditorEditLayerMode.BACKGROUND,
        onClick = onToggleEditLayerMode,
        label = {
          Text(
            if (editLayerMode == EditorEditLayerMode.BACKGROUND) "背景編集" else "本文",
            style = MaterialTheme.typography.labelSmall,
          )
        },
      )
      HintButton("ツールバーの位置を変更", onCycleToolbarEdge) {
        Icon(
          Icons.Default.OpenWith,
          contentDescription = "配置切替 (${toolbarPosition.displayName})",
          modifier = Modifier.size(20.dp),
        )
      }
    }
    if (activeLayerLocked) {
      Text(
        text = "レイヤーを解除して編集",
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.error,
        modifier = Modifier.padding(horizontal = 6.dp),
      )
    }
  }

  val widthDp = actualWidth
  val narrowRail = simple && widthDp < 580
  val fullSlots = slots
  val skinBgColor = toolbarColor(toolbarSkin)
  val skinContentColor = if (toolbarSkin == ToolbarSkin.HIGH_CONTRAST) Color.White else MaterialTheme.colorScheme.onSurface
  Surface(
    modifier = if (narrowRail) Modifier.widthIn(max = (fullSlots * 49 + 3).dp) else Modifier,
    shape = RoundedCornerShape(if (toolbarSkin == ToolbarSkin.MINIMAL) 14.dp else 20.dp),
    color = skinBgColor,
    contentColor = skinContentColor,
    tonalElevation = if (toolbarSkin == ToolbarSkin.MINIMAL) 1.dp else 4.dp,
    shadowElevation = if (toolbarSkin == ToolbarSkin.MINIMAL) 1.dp else 4.dp,
  ) {
    @Composable fun plus() {
      Box(Modifier.size(48.dp).clickable(role=androidx.compose.ui.semantics.Role.Button,onClick=onInsert)
        .semantics { contentDescription="挿入" },contentAlignment=Alignment.Center) {
        Icon(Icons.Default.Add,null)
      }
    }
    if (vertical) {
      Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Column(Modifier.weight(1f,false).verticalScroll(rememberScrollState()).padding(6.dp),
          horizontalAlignment = Alignment.CenterHorizontally,verticalArrangement = Arrangement.spacedBy(6.dp)) { content() }
        plus()
      }
    } else {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.weight(1f,false).horizontalScroll(rememberScrollState())
            .padding(horizontal = if (mini || narrowRail) 1.dp else 8.dp,vertical = 6.dp),
          verticalAlignment = Alignment.CenterVertically,horizontalArrangement = Arrangement.spacedBy(if(simple) 1.dp else 6.dp)) { content() }
        plus()
      }
    }
  }
}

@Composable
private fun ColorPalettePill(
  recentColors: List<Long>,
  selectedColorHex: Long,
  isPenToolActive: Boolean,
  einkColorLabels: Boolean = false,
  onColorClick: (Long) -> Unit,
  onOpenMoreColors: () -> Unit,
) {
  val palette = recentColors.take(48)
  Surface(
    shape = RoundedCornerShape(26.dp),
    tonalElevation = 5.dp,
    shadowElevation = 5.dp,
  ) {
    Row(
      modifier = Modifier
        .widthIn(max = 260.dp)
        .horizontalScroll(rememberScrollState())
        .padding(horizontal = 10.dp, vertical = 7.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      palette.forEach { hex ->
        val selected = isPenToolActive && (selectedColorHex and 0xFFFFFFL) == (hex and 0xFFFFFFL)
        Box(
          contentAlignment = Alignment.Center,
          modifier = Modifier
            .size(48.dp)
            .clip(CircleShape)
            .then(
              if (selected) {
                Modifier.border(2.5.dp, MaterialTheme.colorScheme.primary, CircleShape)
              } else {
                Modifier
              },
            )
            .semantics {
              contentDescription = "ペン色 ${com.mynote.app.ui.theme.einkColorDisplayName(hex)}"
              stateDescription = if (selected) "選択中" else "未選択"
            }
            .clickable { onColorClick(hex) }
            .padding(3.dp),
        ) {
          Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
              .fillMaxSize()
              .clip(CircleShape)
              .background(Color(hex))
              .border(1.dp, Color.Gray.copy(alpha = 0.45f), CircleShape),
          ) {
            if (einkColorLabels || selected) {
              val isDarkCircle = Color(hex).let { (0.299f * it.red + 0.587f * it.green + 0.114f * it.blue) < 0.5f }
              Text(
                text = if (selected) "✓" else com.mynote.app.ui.theme.einkColorDisplayName(hex),
                style = MaterialTheme.typography.labelSmall,
                color = if (isDarkCircle) Color.White else Color.Black,
                fontWeight = FontWeight.Bold,
              )
            }
          }
        }
      }

      Surface(
        onClick = onOpenMoreColors,
        shape = CircleShape,
        color = MaterialTheme.colorScheme.secondaryContainer,
        modifier = Modifier.size(48.dp),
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
  penBox: List<PenSlot>,
  selectedSlotIndex: Int,
  penCases: List<PenCaseProfile>,
  snapToGridEnabled: Boolean = false,
  onSelectPenSlot: (Int) -> Unit = {},
  onQuickColor: () -> Unit = {},
  onOpenCustomizer: () -> Unit = {},
  onToggleSnapToGrid: () -> Unit = {},
  onSelectPenCase: (PenCaseProfile) -> Unit,
  onSaveNewPenCase: (String) -> Unit,
  onRenamePenCase: (String, String) -> Unit = { _, _ -> },
  onDeletePenCase: (String) -> Unit = {},
  onUpdate: (tool: PenToolType?, sizeDp: Float?, alpha: Float?, stabilization: Float?, pressureGamma: Float?) -> Unit,
  onClose: () -> Unit,
) {
  var deleteTarget by remember { mutableStateOf<PenCaseProfile?>(null) }
  var renameTarget by remember { mutableStateOf<PenCaseProfile?>(null) }
  var renameText by remember { mutableStateOf("") }

  Surface(
    shape = RoundedCornerShape(18.dp),
    tonalElevation = 6.dp,
    shadowElevation = 6.dp,
    modifier = Modifier.widthIn(min = 260.dp, max = 350.dp),
  ) {
    Column(
      modifier = Modifier
        .verticalScroll(rememberScrollState())
        .padding(horizontal = 14.dp, vertical = 10.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Text(
          text = "太さ: ${"%.2f".format(slot.sizeDp)} dp",
          style = MaterialTheme.typography.labelLarge,
          fontWeight = FontWeight.Bold,
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
          TextButton(onClick = onOpenCustomizer) {
            Icon(Icons.Default.Tune, contentDescription = null, modifier = Modifier.size(14.dp))
            Text(" 詳細", style = MaterialTheme.typography.labelSmall)
          }
          TextButton(onClick = onClose) {
            Text("閉じる", style = MaterialTheme.typography.labelSmall)
          }
        }
      }
      StrokeSample(slot)
      Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(28.dp).background(Color(slot.colorHex), RoundedCornerShape(8.dp)))
        TextButton(onClick = onQuickColor) { Text("色を選ぶ") }
      }
      Slider(
        value = slot.sizeDp,
        onValueChange = { onUpdate(null, it, null, null, null) },
        valueRange = 0.1f..32f,
      )
      if (penBox.isNotEmpty()) {
        Text("ペンボックス (1〜${penBox.size})", style = MaterialTheme.typography.labelSmall)
        Row(
          modifier = Modifier.horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          penBox.forEachIndexed { idx, pSlot ->
            val selected = idx == selectedSlotIndex
            Surface(
              onClick = { onSelectPenSlot(idx) },
              shape = RoundedCornerShape(10.dp),
              color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
              modifier = Modifier.border(
                width = if (selected) 1.5.dp else 0.5.dp,
                color = if (selected) MaterialTheme.colorScheme.primary else Color.Gray.copy(alpha = 0.4f),
                shape = RoundedCornerShape(10.dp),
              ),
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
              ) {
                Box(Modifier.semantics { contentDescription = pSlot.liveName() }) { PenKeyPreview(pSlot) }
                Text("${idx + 1}", style = MaterialTheme.typography.labelSmall, fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal)
              }
            }
          }
        }
      }
      Row(
        modifier = Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        PenToolType.entries.forEach { type ->
          FilterChip(
            selected = slot.toolType == type,
            onClick = { onUpdate(type, null, null, null, null) },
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
        onValueChange = { onUpdate(null, null, it, null, null) },
        valueRange = 0.1f..1f,
      )
      Text(
        text = "手ブレ補正: ${(slot.stabilization * 100).roundToInt()}%",
        style = MaterialTheme.typography.labelSmall,
      )
      Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        listOf("補正なし" to 0f, "標準" to 0.25f, "なめらか" to 0.55f).forEach { (name, amount) ->
          FilterChip(selected = slot.stabilization == amount, label = { Text(name) },
            onClick = { onUpdate(null, null, null, amount, null) })
        }
      }
      Slider(
        value = slot.stabilization,
        onValueChange = { onUpdate(null, null, null, it, null) },
        valueRange = 0f..1f,
      )
      Text(
        text = "筆圧の強弱: ${(slot.pressureGamma * 10).roundToInt() / 10f}",
        style = MaterialTheme.typography.labelSmall,
      )
      Slider(
        value = slot.pressureGamma,
        onValueChange = { onUpdate(null, null, null, null, it) },
        valueRange = 0.5f..2.0f,
      )
      FilterChip(
        selected = snapToGridEnabled,
        onClick = onToggleSnapToGrid,
        label = { Text("方眼グリッドスナップ", style = MaterialTheme.typography.labelSmall) },
      )
      HorizontalDivider()
      Row(
        modifier = Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        penCases.forEach { pc ->
          Row(verticalAlignment = Alignment.CenterVertically) {
            FilterChip(
              selected = false,
              onClick = { onSelectPenCase(pc) },
              label = { Text(pc.name, style = MaterialTheme.typography.labelSmall) },
            )
            HintButton("ケース名を変更", {
              renameTarget = pc
              renameText = pc.name
            }) {
              Icon(Icons.Default.Edit, contentDescription = "名前変更", modifier = Modifier.size(13.dp))
            }
            HintButton("ケース削除", { deleteTarget = pc }) {
              Icon(Icons.Default.Delete, contentDescription = "ケース削除", modifier = Modifier.size(13.dp))
            }
          }
        }
        TextButton(onClick = { onSaveNewPenCase("セット${penCases.size + 1}") }) {
          Text("+ケース保存", style = MaterialTheme.typography.labelSmall)
        }
      }
      deleteTarget?.let { target ->
        AlertDialog(
          onDismissRequest = { deleteTarget = null },
          title = { Text("ペンケースを削除しますか？") },
          text = { Text("「${target.name}」を削除します。ノートに書いた線はそのまま残ります。") },
          confirmButton = { TextButton({ onDeletePenCase(target.id); deleteTarget = null }) {
            Text("削除", color = MaterialTheme.colorScheme.error)
          } },
          dismissButton = { TextButton({ deleteTarget = null }) { Text("キャンセル") } },
        )
      }
      renameTarget?.let { target ->
        AlertDialog(
          onDismissRequest = { renameTarget = null },
          title = { Text("ペンケース名変更") },
          text = {
            androidx.compose.material3.OutlinedTextField(
              value = renameText,
              onValueChange = { renameText = it },
              singleLine = true,
            )
          },
          confirmButton = {
            TextButton(onClick = {
              renameTarget = null
              onRenamePenCase(target.id, renameText)
            }) { Text("保存") }
          },
          dismissButton = {
            TextButton(onClick = { renameTarget = null }) { Text("キャンセル") }
          },
        )
      }
    }
  }
}

@Composable
private fun ToolChip(
  selected: Boolean,
  icon: ImageVector,
  label: String,
  showLabel: Boolean,
  onClick: () -> Unit,
) {
  if (!showLabel) {
    ToolHint(label) {
      androidx.compose.material3.IconToggleButton(checked = selected, onCheckedChange = { onClick() }, modifier = Modifier.size(48.dp)
        .clip(RoundedCornerShape(14.dp)).background(if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent)) {
        if (label in listOf("ペン","蛍光","消去","なげなわ","図形","テープ"))
          ToolGlyph(label, androidx.compose.material3.LocalContentColor.current, modifier = Modifier.semantics { contentDescription = label })
        else Icon(icon, label)
      }
    }
    return
  }
  FilterChip(
    selected = selected,
    onClick = onClick,
    leadingIcon = {
      if (label in listOf("ペン","蛍光","消去","なげなわ","図形","テープ"))
        ToolGlyph(label, androidx.compose.material3.LocalContentColor.current, modifier = Modifier.size(20.dp))
      else Icon(icon, contentDescription = null, modifier = Modifier.size(20.dp))
    },
    label = {
      if (showLabel) {
        Text(label, style = MaterialTheme.typography.labelMedium)
      }
    },
  )
}

@Composable
private fun ZoomHudPill(
  zoom: Float,
  isZoomLocked: Boolean,
  isCanvasLocked: Boolean = false,
  activeLayerName: String,
  activeLayerLocked: Boolean,
  onToggleZoomLock: () -> Unit,
  onToggleCanvasLock: () -> Unit = {},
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
      modifier = Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 8.dp, vertical = 4.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      if (activeLayerName.isNotEmpty()) {
        Text(
          text = if (activeLayerLocked) "$activeLayerName（ロック中）" else activeLayerName,
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.padding(end = 6.dp),
        )
      }
      HintButton(if (isCanvasLocked) "キャンバス固定解除" else "キャンバス完全固定", onToggleCanvasLock) {
        Icon(
          imageVector = Icons.Default.PanTool,
          contentDescription = if (isCanvasLocked) "キャンバス固定解除" else "キャンバス完全固定",
          tint = if (isCanvasLocked) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.size(16.dp),
        )
      }
      HintButton(if (isZoomLocked) "ズームロック解除" else "ズーム倍率ロック", onToggleZoomLock) {
        Icon(
          imageVector = if (isZoomLocked) Icons.Default.Lock else Icons.Default.LockOpen,
          contentDescription = if (isZoomLocked) "ズームロック解除" else "ズーム倍率ロック",
          tint = if (isZoomLocked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.size(16.dp),
        )
      }
      HintButton("縮小", onZoomOut) {
        Icon(Icons.Default.ZoomOut, contentDescription = "縮小", modifier = Modifier.size(18.dp))
      }
      Text(
        text = "${(zoom * 100).roundToInt()}%",
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.Medium,
        modifier = Modifier.padding(horizontal = 4.dp),
      )
      HintButton("拡大", onZoomIn) {
        Icon(Icons.Default.ZoomIn, contentDescription = "拡大", modifier = Modifier.size(18.dp))
      }
      HintButton("全体表示", onResetFit) {
        Icon(Icons.Default.CenterFocusStrong, contentDescription = "全体表示", modifier = Modifier.size(18.dp))
      }
    }
  }
}

@Composable
private fun SecondaryPageInteractivePane(
  targetPageIndex: Int,
  targetPage: PageMeta,
  pdfBitmap: Bitmap?,
  defaultTemplate: PaperTemplate,
  defaultBgColorHex: Long,
  defaultTexture: PaperTexture,
  smartInversion: Boolean,
  layers: List<LayerRenderData>,
  pageObjects: PageObjects,
  activeLayerId: String,
  strokeRenderer: CanvasStrokeRenderer,
  currentBrush: androidx.ink.brush.Brush,
  activeTool: EditorTool,
  selectedShapeType: ShapeType,
  currentSlot: PenSlot,
  isReadingMode: Boolean,
  stylusOnlyDrawing: Boolean,
  fingerTouchMode: FingerTouchMode,
  isZoomLocked: Boolean,
  isCanvasLocked: Boolean,
  leftHandedMode: Boolean,
  customEraserDiameter: Float,
  eraserSize: EraserSize,
  pressureEraseEnabled: Boolean,
  stylusPrimaryButtonAction: StylusButtonAction,
  stylusSecondaryButtonAction: StylusButtonAction,
  onStylusButtonAction: (StylusButtonAction) -> Unit,
  strokeRenderGeneration: Long,
  laserNowMs: Long,
  laserDurationMs: Long,
  resolveMediaFile: (String) -> File,
  resolveFontFile: (String) -> File,
  onStrokesFinished: (List<androidx.ink.strokes.Stroke>) -> Unit,
  onEraseStart: () -> Unit,
  onEraseDrag: (Float, Float, CanvasCamera, Float) -> Unit,
  onEraseEnd: () -> Unit,
  onAddShape: (ShapeItem) -> Unit,
  onAddTape: (Rect) -> Unit,
  onMutateObjects: (Boolean, (PageObjects) -> PageObjects) -> Unit,
  onCommitObjects: () -> Unit,
  onMoveLasso: (Set<Int>, Set<String>, Float, Float) -> Unit,
  onCommitLassoMove: () -> Unit,
  onDeleteLasso: (Set<Int>, Set<String>) -> Unit,
  onShiftVerticalSpace: (Float, Float) -> Unit,
  onTwoFingerTap: () -> Unit,
  onThreeFingerTap: () -> Unit,
  onEditTextBox: (TextBoxItem) -> Unit,
  onEditStickyNote: (StickyNoteItem) -> Unit,
  onEditTableCell: (String, Int, Int) -> Unit,
  onDuplicateLasso: (Set<Int>, Set<String>) -> Pair<Set<Int>, Set<String>>,
  onTapFloodFill: (Offset) -> Unit,
  onLongPressFloodFill: (Offset) -> Unit,
  onWritingStart: () -> Unit = {},
  onRailProximity: (Offset?) -> Unit = {},
  spreadLeft: PageMeta? = null,
  resetSpread: Int = 0,
) {
  val density = LocalDensity.current.density
  var paneSize by remember { mutableStateOf(IntSize.Zero) }
  var paneCamera by remember(targetPage.id) { mutableStateOf(CanvasCamera()) }


  var localPreviewShape by remember(targetPage.id) { mutableStateOf<ShapeItem?>(null) }
  var shapeStartWorld by remember(targetPage.id) { mutableStateOf<Offset?>(null) }
  var localPreviewTape by remember(targetPage.id) { mutableStateOf<Rect?>(null) }
  var tapeStartWorld by remember(targetPage.id) { mutableStateOf<Offset?>(null) }
  var localLassoPoints by remember(targetPage.id) { mutableStateOf<List<Offset>>(emptyList()) }
  var localSelectedStrokeIndices by remember(targetPage.id) { mutableStateOf<Set<Int>>(emptySet()) }
  var localSelectedObjIds by remember(targetPage.id) { mutableStateOf<Set<String>>(emptySet()) }
  var localSelectedBounds by remember(targetPage.id) { mutableStateOf<Rect?>(null) }
  var localVerticalSpaceY by remember(targetPage.id) { mutableStateOf<Float?>(null) }
  var localVerticalSpaceDelta by remember(targetPage.id) { mutableStateOf(0f) }
  var localLaserPoints by remember(targetPage.id) { mutableStateOf<List<LaserPoint>>(emptyList()) }
  var localLaserNowMs by remember(targetPage.id) { mutableStateOf(laserNowMs) }
  var localSelectedObjectId by remember(targetPage.id) { mutableStateOf<String?>(null) }

  LaunchedEffect(localLaserPoints.isNotEmpty()) {
    while (localLaserPoints.isNotEmpty()) {
      val now = System.currentTimeMillis()
      localLaserNowMs = now
      localLaserPoints = localLaserPoints.filter { now - it.createdAtMs < laserDurationMs }
      kotlinx.coroutines.delay(33L)
    }
  }

  LaunchedEffect(paneSize, targetPage.id, spreadLeft?.id, resetSpread, density) {
    if (paneSize.width > 0 && paneSize.height > 0) {
      paneCamera = if (spreadLeft != null) spreadCamera(paneSize.width.toFloat(), paneSize.height.toFloat(),
        density, spreadLeft, targetPage, true) else CanvasCamera.fitPageToViewport(
        viewportWidthPx = paneSize.width.toFloat(),
        viewportHeightPx = paneSize.height.toFloat(),
        pageWidthDp = targetPage.totalWidthDp,
        pageHeightDp = targetPage.totalHeightDp,
        density = density,
        paddingPx = 32f * density,
      )
    }
  }

  val template = targetPage.templateOverride ?: defaultTemplate
  val bgHex = targetPage.backgroundColorHex ?: defaultBgColorHex
  val texture = targetPage.paperTexture ?: defaultTexture
  val isDark = smartInversion || template == PaperTemplate.DARK_GRID || texture == PaperTexture.CHALKBOARD ||
    Color(bgHex).let { (0.299f * it.red + 0.587f * it.green + 0.114f * it.blue) < 0.47f }
  val effectiveLayerId = targetPage.layers.firstOrNull { it.id == activeLayerId }?.id
    ?: targetPage.layers.firstOrNull()?.id.orEmpty()
  val activeLayerLocked = targetPage.layers.firstOrNull { it.id == effectiveLayerId }?.isLocked ?: false

  Box(
    modifier = Modifier
      .fillMaxSize()
      .clipToBounds()
      .onSizeChanged { paneSize = it },
  ) {
    PaperBackgroundCanvas(
      mode = NotebookMode.PAGED,
      template = template,
      camera = paneCamera,
      pageWidthDp = targetPage.effectiveWidthDp,
      pageHeightDp = targetPage.effectiveHeightDp,
      pageMargin = targetPage.margin,
      pdfBitmap = pdfBitmap,
      smartInversion = smartInversion,
      paperBackgroundColorHex = bgHex,
      paperTexture = texture,
      customSvgTemplate = targetPage.customSvgTemplate,
      paperGradientEndHex = targetPage.paperGradientEndHex,
      paperGradientAngleDeg = targetPage.paperGradientAngleDeg,
      showTemplateLines = targetPage.showTemplateLines,
      gridLineColorHex = targetPage.gridLineColorHex,
      gridLineAlpha = targetPage.gridLineAlpha,
      gridLineSpacingDp = targetPage.gridLineSpacingDp,
      customSectionTitles = targetPage.customSectionTitles,
      backgroundDecors = pageObjects.backgroundDecors,
      resolveMediaFile = resolveMediaFile,
    )
    UnderInkObjectsLayer(
      objects = pageObjects,
      camera = paneCamera,
      isDarkSurface = isDark,
      resolveMediaFile = resolveMediaFile,
      resolveFontFile = resolveFontFile,
    )
    DrawingSurface(
      layers = layers,
      activeLayerId = effectiveLayerId,
      activeLayerLocked = activeLayerLocked,
      canvasStrokeRenderer = strokeRenderer,
      currentBrush = currentBrush,
      activeTool = if (isReadingMode) EditorTool.PAN else activeTool,
      onWritingStart = onWritingStart,
      onRailProximity = onRailProximity,
      camera = paneCamera,
      smartInversion = smartInversion,
      stylusOnlyDrawing = stylusOnlyDrawing,
      fingerTouchMode = fingerTouchMode,
      isZoomLocked = isZoomLocked,
      isCanvasLocked = isCanvasLocked,
      stylusPrimaryButtonAction = stylusPrimaryButtonAction,
      stylusSecondaryButtonAction = stylusSecondaryButtonAction,
      onStylusButtonAction = onStylusButtonAction,
      isAudioSyncTapSeekActive = false,
      audioSyncClipRange = null,
      audioSyncCutoffMs = null,
      onCameraTransform = { c, pan, zoom ->
        if (!isCanvasLocked) {
          paneCamera = paneCamera.transformBy(
            centroid = c,
            panDelta = pan,
            zoomChange = if (isZoomLocked) 1f else zoom,
            leftHandedMode = leftHandedMode,
          )
        }
      },
      onStrokesFinished = onStrokesFinished,
      onEraseStart = onEraseStart,
      customEraserDiameter = customEraserDiameter,
      eraserSize = eraserSize,
      pressureEraseEnabled = pressureEraseEnabled,
      onEraseDrag = { sx, sy -> onEraseDrag(sx, sy, paneCamera, 0.5f) },
      onEraseDragWithPressure = { sx, sy, pressure -> onEraseDrag(sx, sy, paneCamera, pressure) },
      onEraseEnd = onEraseEnd,
      onLassoStart = { wp ->
        localLassoPoints = listOf(wp)
        localSelectedStrokeIndices = emptySet()
        localSelectedObjIds = emptySet()
        localSelectedBounds = null
      },
      onLassoDrag = { wp ->
        localLassoPoints = localLassoPoints + wp
      },
      onLassoEnd = {
        val points = localLassoPoints
        if (points.size < 3) {
          localLassoPoints = emptyList()
        } else {
          val polyPairs = points.map { it.x to it.y }
          val activeStrokes = layers.firstOrNull { it.id == effectiveLayerId }?.strokes.orEmpty()
          val hitIndices = mutableSetOf<Int>()
          var bLeft = Float.POSITIVE_INFINITY
          var bTop = Float.POSITIVE_INFINITY
          var bRight = Float.NEGATIVE_INFINITY
          var bBottom = Float.NEGATIVE_INFINITY
          activeStrokes.forEachIndexed { idx, timed ->
            val box = timed.stroke.shape.computeBoundingBox() ?: return@forEachIndexed
            val cx = (box.xMin + box.xMax) * 0.5f
            val cy = (box.yMin + box.yMax) * 0.5f
            if (StrokeTransform.isPointInPolygon(cx, cy, polyPairs) ||
              StrokeTransform.isPointInPolygon(box.xMin, box.yMin, polyPairs) ||
              StrokeTransform.isPointInPolygon(box.xMax, box.yMax, polyPairs)
            ) {
              hitIndices.add(idx)
              bLeft = minOf(bLeft, box.xMin)
              bTop = minOf(bTop, box.yMin)
              bRight = maxOf(bRight, box.xMax)
              bBottom = maxOf(bBottom, box.yMax)
            }
          }
          val hitObjIds = mutableSetOf<String>()
          fun checkObj(id: String, b: WorldBounds) {
            val cx = (b.left + b.right) * 0.5f
            val cy = (b.top + b.bottom) * 0.5f
            if (StrokeTransform.isPointInPolygon(cx, cy, polyPairs)) {
              hitObjIds.add(id)
              bLeft = minOf(bLeft, b.left)
              bTop = minOf(bTop, b.top)
              bRight = maxOf(bRight, b.right)
              bBottom = maxOf(bBottom, b.bottom)
            }
          }
          pageObjects.shapes.forEach { checkObj(it.id, CanvasObjectHitTester.boundsOf(it)) }
          pageObjects.textBoxes.forEach { checkObj(it.id, CanvasObjectHitTester.boundsOf(it)) }
          pageObjects.images.forEach { checkObj(it.id, CanvasObjectHitTester.boundsOf(it)) }
          pageObjects.tables.forEach { checkObj(it.id, CanvasObjectHitTester.boundsOf(it)) }
          pageObjects.stickyNotes.forEach { checkObj(it.id, CanvasObjectHitTester.boundsOf(it)) }
          pageObjects.tapes.forEach { checkObj(it.id, CanvasObjectHitTester.boundsOf(it)) }
          localLassoPoints = emptyList()
          localSelectedStrokeIndices = hitIndices
          localSelectedObjIds = hitObjIds
          localSelectedBounds = if (hitIndices.isNotEmpty() || hitObjIds.isNotEmpty()) {
            Rect(bLeft, bTop, bRight, bBottom)
          } else {
            null
          }
        }
      },
      onShapeStart = { wp ->
        shapeStartWorld = wp
        localPreviewShape = ShapeItem(
          type = selectedShapeType,
          x1 = wp.x,
          y1 = wp.y,
          x2 = wp.x,
          y2 = wp.y,
          strokeColorHex = currentSlot.colorHex,
          strokeWidthDp = currentSlot.sizeDp.coerceIn(1.5f, 12f),
          fillColorHex = currentSlot.colorHex,
          fillAlpha = 0.14f,
        )
      },
      onShapeDrag = { wp ->
        val start = shapeStartWorld
        val preview = localPreviewShape
        if (start != null && preview != null) {
          var endX = wp.x
          var endY = wp.y
          if (preview.type == ShapeType.LINE || preview.type == ShapeType.ARROW) {
            if (abs(endY - start.y) < 10f && abs(endX - start.x) > 30f) endY = start.y
            if (abs(endX - start.x) < 10f && abs(endY - start.y) > 30f) endX = start.x
          }
          localPreviewShape = preview.copy(x2 = endX, y2 = endY)
        }
      },
      onShapeEnd = {
        val finished = localPreviewShape
        shapeStartWorld = null
        localPreviewShape = null
        if (finished != null) onAddShape(finished)
      },
      onTapeStart = { wp ->
        tapeStartWorld = wp
        localPreviewTape = Rect(wp.x, wp.y, wp.x, wp.y)
      },
      onTapeDrag = { wp ->
        val start = tapeStartWorld
        if (start != null) {
          localPreviewTape = Rect(
            left = minOf(start.x, wp.x),
            top = minOf(start.y, wp.y),
            right = maxOf(start.x, wp.x),
            bottom = maxOf(start.y, wp.y),
          )
        }
      },
      onTapeEnd = {
        val finished = localPreviewTape
        tapeStartWorld = null
        localPreviewTape = null
        if (finished != null) onAddTape(finished)
      },
      onVerticalSpaceStart = { world ->
        localVerticalSpaceY = world.y
        localVerticalSpaceDelta = 0f
      },
      onVerticalSpaceDrag = { deltaYDp ->
        localVerticalSpaceDelta += deltaYDp
      },
      onVerticalSpaceEnd = {
        val startY = localVerticalSpaceY
        val deltaY = localVerticalSpaceDelta
        localVerticalSpaceY = null
        localVerticalSpaceDelta = 0f
        if (startY != null) onShiftVerticalSpace(startY, deltaY)
      },
      onLaserPoint = { wp ->
        val now = System.currentTimeMillis()
        localLaserNowMs = now
        localLaserPoints = localLaserPoints.filter { now - it.createdAtMs < laserDurationMs } + LaserPoint(wp, now)
      },
      onTwoFingerTap = onTwoFingerTap,
      onThreeFingerTap = onThreeFingerTap,
      strokeRenderGeneration = strokeRenderGeneration,
      onTapFloodFill = onTapFloodFill,
      onLongPressFloodFill = onLongPressFloodFill,
      onPointerDownOnCanvas = {
        localSelectedObjectId = null
        localSelectedStrokeIndices = emptySet()
        localSelectedObjIds = emptySet()
        localSelectedBounds = null
      },
    )
    CanvasObjectsOverlay(
      objects = pageObjects,
      camera = paneCamera,
      pageWidthDp = targetPage.totalWidthDp,
      activeTool = activeTool,
      isReadingMode = isReadingMode,
      resolveMediaFile = resolveMediaFile,
      resolveFontFile = resolveFontFile,
      previewShape = localPreviewShape,
      previewTape = localPreviewTape,
      lassoWorldPoints = localLassoPoints,
      selectedStrokeBoundsWorld = localSelectedBounds,
      verticalSpaceGuideYDp = localVerticalSpaceY,
      verticalSpaceDeltaYDp = localVerticalSpaceDelta,
      laserPoints = localLaserPoints,
      laserNowMs = localLaserNowMs,
      laserDurationMs = laserDurationMs,
      onToggleTapeReveal = { tapeId ->
        onMutateObjects(true) { objs ->
          objs.copy(tapes = objs.tapes.map { if (it.id == tapeId) it.copy(isRevealed = !it.isRevealed) else it })
        }
      },
      onDeleteTape = { tapeId ->
        if (localSelectedObjectId == tapeId) localSelectedObjectId = null
        onMutateObjects(true) { objs -> objs.copy(tapes = objs.tapes.filterNot { it.id == tapeId }) }
      },
      onMoveTextBox = { id, dx, dy ->
        onMutateObjects(false) { objs ->
          objs.copy(textBoxes = objs.textBoxes.map { if (it.id == id) it.copy(x = it.x + dx, y = it.y + dy) else it })
        }
      },
      onMoveTextBoxEnd = onCommitObjects,
      onEditTextBox = onEditTextBox,
      onMoveStickyNote = { id, dx, dy ->
        onMutateObjects(false) { objs ->
          objs.copy(stickyNotes = objs.stickyNotes.map { if (it.id == id) it.copy(x = it.x + dx, y = it.y + dy) else it })
        }
      },
      onMoveStickyNoteEnd = onCommitObjects,
      onToggleStickyExpand = { id ->
        onMutateObjects(true) { objs ->
          objs.copy(stickyNotes = objs.stickyNotes.map { if (it.id == id) it.copy(isExpanded = !it.isExpanded) else it })
        }
      },
      onEditStickyNote = onEditStickyNote,
      onMoveTable = { id, dx, dy ->
        onMutateObjects(false) { objs ->
          objs.copy(tables = objs.tables.map { if (it.id == id) it.copy(x = it.x + dx, y = it.y + dy) else it })
        }
      },
      onMoveTableEnd = onCommitObjects,
      onEditTableCell = onEditTableCell,
      onDeleteTable = { id ->
        if (localSelectedObjectId == id) localSelectedObjectId = null
        onMutateObjects(true) { objs -> objs.copy(tables = objs.tables.filterNot { it.id == id }) }
      },
      onDeleteShape = { shapeId ->
        if (localSelectedObjectId == shapeId) localSelectedObjectId = null
        onMutateObjects(true) { objs ->
          objs.copy(
            shapes = objs.shapes.filterNot {
              it.id == shapeId || it.fromShapeId == shapeId || it.toShapeId == shapeId
            },
          )
        }
      },
      onMovePolygonVertex = { shapeId, vertexIdx, nx, ny ->
        onMutateObjects(false) { objs ->
          objs.copy(
            shapes = objs.shapes.map { s ->
              if (s.id != shapeId || vertexIdx !in s.points.indices) s
              else s.copy(points = s.points.toMutableList().apply { set(vertexIdx, NormalizedPoint(nx, ny)) })
            },
          )
        }
      },
      onMovePolygonVertexEnd = onCommitObjects,
      onMoveImage = { id, dx, dy ->
        onMutateObjects(false) { objs ->
          objs.copy(images = objs.images.map { if (it.id == id) it.copy(x = it.x + dx, y = it.y + dy) else it })
        }
      },
      onResizeImage = { id, dw, dh ->
        onMutateObjects(false) { objs ->
          objs.copy(
            images = objs.images.map { img ->
              if (img.id != id) img
              else img.copy(
                widthDp = (img.widthDp + dw).coerceIn(48f, 1200f),
                heightDp = (img.heightDp + dh).coerceIn(48f, 1400f),
              )
            },
          )
        }
      },
      onMoveImageEnd = onCommitObjects,
      onDeleteImage = { id ->
        if (localSelectedObjectId == id) localSelectedObjectId = null
        onMutateObjects(true) { objs -> objs.copy(images = objs.images.filterNot { it.id == id }) }
      },
      onMoveLassoSelection = { dx, dy ->
        onMoveLasso(localSelectedStrokeIndices, localSelectedObjIds, dx, dy)
        localSelectedBounds = localSelectedBounds?.translate(dx, dy)
      },
      onMoveLassoSelectionEnd = onCommitLassoMove,
      onDuplicateLassoSelection = {
        val (newSt, newObj) = onDuplicateLasso(localSelectedStrokeIndices, localSelectedObjIds)
        if (newSt.isNotEmpty() || newObj.isNotEmpty()) {
          localSelectedStrokeIndices = newSt
          localSelectedObjIds = newObj
          localSelectedBounds = localSelectedBounds?.translate(28f, 28f)
        }
      },
      onDeleteLassoSelection = {
        onDeleteLasso(localSelectedStrokeIndices, localSelectedObjIds)
        localSelectedStrokeIndices = emptySet()
        localSelectedObjIds = emptySet()
        localSelectedBounds = null
      },
      onClearLassoSelection = {
        localSelectedStrokeIndices = emptySet()
        localSelectedObjIds = emptySet()
        localSelectedBounds = null
      },
      selectedObjectId = localSelectedObjectId,
      onSelectObject = { localSelectedObjectId = it },
      onLongPressSelectObject = { localSelectedObjectId = it },
      onMoveShape = { id, dx, dy ->
        onMutateObjects(false) { objs ->
          val moved = objs.shapes.map { s ->
            if (s.id != id) s else s.copy(x1 = s.x1 + dx, y1 = s.y1 + dy, x2 = s.x2 + dx, y2 = s.y2 + dy)
          }
          objs.copy(shapes = StrokeTransform.syncConnectorEndpoints(moved))
        }
      },
      onResizeShape = { id, dw, dh ->
        onMutateObjects(false) { objs ->
          val resized = objs.shapes.map { s ->
            if (s.id != id) s
            else if (s.type == ShapeType.LINE || s.type == ShapeType.ARROW) {
              s.copy(x2 = s.x2 + dw, y2 = s.y2 + dh)
            } else {
              val l = minOf(s.x1, s.x2)
              val t = minOf(s.y1, s.y2)
              val w = (abs(s.x2 - s.x1) + dw).coerceIn(24f, 1200f)
              val h = (abs(s.y2 - s.y1) + dh).coerceIn(24f, 1200f)
              s.copy(x1 = l, y1 = t, x2 = l + w, y2 = t + h)
            }
          }
          objs.copy(shapes = StrokeTransform.syncConnectorEndpoints(resized))
        }
      },
      onMoveTape = { id, dx, dy ->
        onMutateObjects(false) { objs ->
          objs.copy(tapes = objs.tapes.map { if (it.id == id) it.copy(x = it.x + dx, y = it.y + dy) else it })
        }
      },
      onResizeTape = { id, dw, dh ->
        onMutateObjects(false) { objs ->
          objs.copy(
            tapes = objs.tapes.map { tp ->
              if (tp.id != id) tp
              else tp.copy(
                widthDp = (tp.widthDp + dw).coerceIn(36f, 1000f),
                heightDp = (tp.heightDp + dh).coerceIn(24f, 400f),
              )
            },
          )
        }
      },
      onResizeTable = { id, dw, dh ->
        onMutateObjects(false) { objs ->
          objs.copy(
            tables = objs.tables.map { tbl ->
              if (tbl.id != id) tbl
              else {
                val cols = tbl.cols.coerceAtLeast(1)
                val rows = tbl.rows.coerceAtLeast(1)
                tbl.copy(
                  cellWidthDp = (tbl.cellWidthDp + dw / cols).coerceIn(40f, 320f),
                  cellHeightDp = (tbl.cellHeightDp + dh / rows).coerceIn(28f, 160f),
                )
              }
            },
          )
        }
      },
      onToggleTableTransparent = { id ->
        onMutateObjects(true) { objs ->
          objs.copy(tables = objs.tables.map { if (it.id == id) it.copy(transparentCells = !it.transparentCells) else it })
        }
      },
      onResizeTextBox = { id, dw ->
        onMutateObjects(false) { objs ->
          objs.copy(
            textBoxes = objs.textBoxes.map { tb ->
              if (tb.id == id) tb.copy(widthDp = (tb.widthDp + dw).coerceIn(80f, 1000f)) else tb
            },
          )
        }
      },
      onDeleteTextBox = { id ->
        if (localSelectedObjectId == id) localSelectedObjectId = null
        onMutateObjects(true) { objs -> objs.copy(textBoxes = objs.textBoxes.filterNot { it.id == id }) }
      },
      onDeleteStickyNote = { id ->
        if (localSelectedObjectId == id) localSelectedObjectId = null
        onMutateObjects(true) { objs -> objs.copy(stickyNotes = objs.stickyNotes.filterNot { it.id == id }) }
      },
      onResizeStickyNote = { id, dw, dh ->
        onMutateObjects(false) { objs ->
          objs.copy(
            stickyNotes = objs.stickyNotes.map { sn ->
              if (sn.id != id) sn
              else {
                val curH = if (sn.heightDp > 0f) sn.heightDp else if (sn.isExpanded) 132f else 56f
                sn.copy(
                  widthDp = (sn.widthDp + dw).coerceIn(120f, 640f),
                  heightDp = (curH + dh).coerceIn(48f, 600f),
                )
              }
            },
          )
        }
      },
      onAddTableRow = { tblId ->
        onMutateObjects(true) { objs ->
          objs.copy(
            tables = objs.tables.map { tbl ->
              if (tbl.id != tblId || tbl.rows >= 20) tbl
              else {
                val cells = tbl.cells.toMutableList()
                while (cells.size < tbl.rows * tbl.cols) cells.add("")
                repeat(tbl.cols) { cells.add("") }
                tbl.copy(rows = tbl.rows + 1, cells = cells)
              }
            },
          )
        }
      },
      onRemoveTableRow = { tblId ->
        onMutateObjects(true) { objs ->
          objs.copy(
            tables = objs.tables.map { tbl ->
              if (tbl.id != tblId || tbl.rows <= 1) tbl
              else {
                val newRows = tbl.rows - 1
                tbl.copy(rows = newRows, cells = tbl.cells.take(newRows * tbl.cols))
              }
            },
          )
        }
      },
      onAddTableCol = { tblId ->
        onMutateObjects(true) { objs ->
          objs.copy(
            tables = objs.tables.map { tbl ->
              if (tbl.id != tblId || tbl.cols >= 15) tbl
              else {
                val padded = tbl.cells.toMutableList().apply { while (size < tbl.rows * tbl.cols) add("") }
                val newCells = mutableListOf<String>()
                for (r in 0 until tbl.rows) {
                  for (c in 0 until tbl.cols) newCells.add(padded[r * tbl.cols + c])
                  newCells.add("")
                }
                tbl.copy(cols = tbl.cols + 1, cells = newCells)
              }
            },
          )
        }
      },
      onRemoveTableCol = { tblId ->
        onMutateObjects(true) { objs ->
          objs.copy(
            tables = objs.tables.map { tbl ->
              if (tbl.id != tblId || tbl.cols <= 1) tbl
              else {
                val padded = tbl.cells.toMutableList().apply { while (size < tbl.rows * tbl.cols) add("") }
                val newCols = tbl.cols - 1
                val newCells = mutableListOf<String>()
                for (r in 0 until tbl.rows) {
                  for (c in 0 until newCols) newCells.add(padded[r * tbl.cols + c])
                }
                tbl.copy(cols = newCols, cells = newCells)
              }
            },
          )
        }
      },
      pageMargin = targetPage.margin,
      effectivePageWidthDp = targetPage.effectiveWidthDp,
      effectivePageHeightDp = targetPage.effectiveHeightDp,
      onDeleteFillRegion = { regionId ->
        onMutateObjects(true) { objs -> objs.copy(fillRegions = objs.fillRegions.filterNot { it.id == regionId }) }
      },
      onDeleteReferenceLink = { linkId ->
        onMutateObjects(true) { objs -> objs.copy(referenceLinks = objs.referenceLinks.filterNot { it.id == linkId }) }
      },
    )
    Text(
      text = "P.${targetPageIndex + 1}",
      style = MaterialTheme.typography.labelSmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
      modifier = Modifier
        .align(Alignment.TopStart)
        .padding(8.dp),
    )
  }
}

private fun openDeviceDictionary(context: android.content.Context, text: String) {
  val intent = android.content.Intent(android.content.Intent.ACTION_PROCESS_TEXT).apply {
    type = "text/plain"
    putExtra(android.content.Intent.EXTRA_PROCESS_TEXT, text.trim().take(200))
    putExtra(android.content.Intent.EXTRA_PROCESS_TEXT_READONLY, true)
  }
  try {
    if (intent.resolveActivity(context.packageManager) == null) throw android.content.ActivityNotFoundException()
    context.startActivity(android.content.Intent.createChooser(intent, "辞書アプリを選択"))
  } catch (_: android.content.ActivityNotFoundException) {
    android.widget.Toast.makeText(context, "対応アプリが見つかりません。文字を長押ししてコピーできます", android.widget.Toast.LENGTH_LONG).show()
  }
}