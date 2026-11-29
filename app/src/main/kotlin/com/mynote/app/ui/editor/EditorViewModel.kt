package com.mynote.app.ui.editor

import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix as AndroidMatrix
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.ink.brush.StockBrushes
import androidx.ink.geometry.AffineTransform
import androidx.ink.geometry.Intersection.intersects
import androidx.ink.geometry.MutableParallelogram
import androidx.ink.geometry.MutableSegment
import androidx.ink.geometry.MutableVec
import androidx.ink.geometry.createAffineTransform
import androidx.ink.strokes.Stroke
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.mynote.app.data.AppSettings
import com.mynote.app.data.AudioClipMeta
import com.mynote.app.data.AudioPlaybackState
import com.mynote.app.data.AudioSyncManager
import com.mynote.app.data.ClipboardEntry
import com.mynote.app.data.CustomStamp
import com.mynote.app.data.CustomTemplateItem
import com.mynote.app.data.EraserMode
import com.mynote.app.data.ExcerptBookmark
import com.mynote.app.data.FingerTouchMode
import com.mynote.app.data.GeminiApiClient
import com.mynote.app.data.HandwritingRecognizer
import com.mynote.app.data.ImageItem
import com.mynote.app.data.LayerMeta
import com.mynote.app.data.NormalizedPoint
import com.mynote.app.data.NotebookDocument
import com.mynote.app.data.NotebookMeta
import com.mynote.app.data.NotebookRepository
import com.mynote.app.data.PageLayoutMode
import com.mynote.app.data.PageMargin
import com.mynote.app.data.PageMeta
import com.mynote.app.data.PageObjects
import com.mynote.app.data.PaperTemplate
import com.mynote.app.data.PaperTexture
import com.mynote.app.data.PdfHelper
import com.mynote.app.data.PenCaseProfile
import com.mynote.app.data.PenSlot
import com.mynote.app.data.PenToolType
import com.mynote.app.data.ShapeItem
import com.mynote.app.data.ShapeRecognizer
import com.mynote.app.data.ShapeType
import com.mynote.app.data.StickyNoteItem
import com.mynote.app.data.StrokeTransform
import com.mynote.app.data.SvgRenderer
import com.mynote.app.data.SvgSanitizer
import com.mynote.app.data.TableItem
import com.mynote.app.data.TapeItem
import com.mynote.app.data.TextBoxItem
import com.mynote.app.data.TimedStroke
import com.mynote.app.data.TimelapseExporter
import com.mynote.app.data.defaultPenBox
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.OutputStream
import java.util.Locale
import java.util.UUID
import kotlin.math.abs

data class JumpOrigin(
  val pageIndex: Int,
  val camera: CanvasCamera,
)

data class InNoteSearchHit(
  val pageIndex: Int,
  val sourceLabel: String,
  val snippet: String,
)

data class PomodoroState(
  val isVisible: Boolean = false,
  val isRunning: Boolean = false,
  val isStopwatchMode: Boolean = false,
  val presetMinutes: Int = 25,
  val remainingSeconds: Int = 25 * 60,
  val overtimeSeconds: Int = 0,
  val elapsedStopwatchSeconds: Int = 0,
)

data class EditorUiState(
  val isLoading: Boolean = true,
  val meta: NotebookMeta? = null,
  val pages: List<PageMeta> = emptyList(),
  val deletedPages: List<PageMeta> = emptyList(),
  val currentPageIndex: Int = 0,
  val activeLayerId: String = "",
  val layerStrokes: Map<String, List<TimedStroke>> = emptyMap(),
  val pageObjects: PageObjects = PageObjects(),
  val pdfBitmap: Bitmap? = null,
  val spreadNextPdfBitmap: Bitmap? = null,
  val bookmarks: List<ExcerptBookmark> = emptyList(),
  val otherNotebooks: List<NotebookMeta> = emptyList(),
  val jumpBackStack: List<JumpOrigin> = emptyList(),
  val audioClips: List<AudioClipMeta> = emptyList(),
  val audioState: AudioPlaybackState = AudioPlaybackState(),
  val settings: AppSettings = AppSettings(),
  val penBox: List<PenSlot> = defaultPenBox(),
  val penCases: List<PenCaseProfile> = emptyList(),
  val selectedSlotIndex: Int = 0,
  val activeTool: EditorTool = EditorTool.PEN,
  val selectedShapeType: ShapeType = ShapeType.RECTANGLE,
  val eraserMode: EraserMode = EraserMode.STROKE_ALL,
  val isConvertToTextPenActive: Boolean = false,
  val isZoomLocked: Boolean = false,
  val isRulerVisible: Boolean = false,
  val rulerYDp: Float = 320f,
  val isZoomBoxVisible: Boolean = false,
  val zoomBoxWorldRect: Rect = Rect(40f, 120f, 340f, 220f),
  val pageLayoutMode: PageLayoutMode = PageLayoutMode.SINGLE,
  val camera: CanvasCamera = CanvasCamera(),
  val smartInversion: Boolean = false,
  val isReadingMode: Boolean = false,
  val canUndo: Boolean = false,
  val canRedo: Boolean = false,
  val canRestoreLayer: Boolean = false,
  val previewShape: ShapeItem? = null,
  val previewTape: Rect? = null,
  val lassoWorldPoints: List<Offset> = emptyList(),
  val selectedStrokeIndices: Set<Int> = emptySet(),
  val selectedStrokeBoundsWorld: Rect? = null,
  val verticalSpaceGuideYDp: Float? = null,
  val verticalSpaceDeltaYDp: Float = 0f,
  val snapGuideXWorld: Float? = null,
  val snapGuideYWorld: Float? = null,
  val laserPoints: List<LaserPoint> = emptyList(),
  val laserNowMs: Long = 0L,
  val pomodoro: PomodoroState = PomodoroState(),
  val customStamps: List<CustomStamp> = emptyList(),
  val customTemplates: List<CustomTemplateItem> = emptyList(),
  val clipboardHistory: List<ClipboardEntry> = emptyList(),
  val availableFonts: List<String> = emptyList(),
  val searchResults: List<InNoteSearchHit> = emptyList(),
  val webSearchInitialQuery: String? = null,
  val aiBusy: Boolean = false,
  val aiResponseText: String? = null,
  val generatedQuizCsv: String? = null,
  val statusMessage: String? = null,
  val errorMessage: String? = null,
) {
  val currentPage: PageMeta? get() = pages.getOrNull(currentPageIndex)
  val currentSlot: PenSlot get() = penBox.getOrElse(selectedSlotIndex) { penBox.first() }
  val activeLayer: LayerMeta? get() = currentPage?.layers?.firstOrNull { it.id == activeLayerId }
}

/**
 * Coordinates all notebook editing operations: ink strokes, lasso, vertical space insertion,
 * PDF rendering & margins, structured objects, Pomodoro timer, Audio-to-Ink Sync, and Gemini AI.
 */
class EditorViewModel(
  application: Application,
  private val repository: NotebookRepository,
  private val notebookId: String,
  private val initialPageIndex: Int = 0,
  private val isSystemDark: Boolean,
) : AndroidViewModel(application) {

  private val _uiState = MutableStateFlow(EditorUiState())
  val uiState: StateFlow<EditorUiState> = _uiState.asStateFlow()

  private val audioSyncManager = AudioSyncManager(application.applicationContext, viewModelScope)
  private val historyManager = EditorHistoryManager(maxHistorySize = 50)

  private var previousErasePoint: MutableVec? = null
  private var eraseWorkingStrokes: List<TimedStroke>? = null
  private val eraserPaddingPx = 42f

  private var shapeStartWorld: Offset? = null
  private var tapeStartWorld: Offset? = null
  private var laserTickerJob: Job? = null
  private var timerJob: Job? = null
  private var pageLoadJob: Job? = null
  private var convertToTextJob: Job? = null
  private val persistenceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
  private val persistenceQueue = Channel<suspend () -> Unit>(Channel.UNLIMITED)

  init {
    startPersistenceWorker()
    loadNotebook()
    observeAudio()
  }

  private fun startPersistenceWorker() {
    persistenceScope.launch {
      try {
        for (task in persistenceQueue) {
          try {
            task()
          } catch (_: Exception) {
          }
        }
      } finally {
        persistenceScope.cancel()
      }
    }
  }

  private fun observeAudio() {
    viewModelScope.launch {
      audioSyncManager.state.collect { audioState ->
        _uiState.update { it.copy(audioState = audioState) }
      }
    }
  }

  private fun loadNotebook() {
    viewModelScope.launch {
      val doc = repository.loadNotebookDocument(notebookId)
      val penBox = repository.loadPenBox()
      val penCases = repository.loadPenCases()
      val settings = repository.loadSettings()
      val stamps = repository.loadCustomStamps()
      val customTemplates = repository.loadCustomTemplates()
      val clipboard = repository.loadClipboardHistory()
      val fonts = repository.getFontDir().listFiles()?.map { it.name }?.sorted().orEmpty()
      val allOthers = repository.notebooks.firstOrNull().orEmpty()
        .filter { it.id != notebookId }

      if (doc == null) {
        _uiState.update { it.copy(isLoading = false, errorMessage = "ノートが見つかりませんでした") }
        return@launch
      }
      val pages = doc.pages.ifEmpty { listOf(PageMeta()) }
      val targetIndex = initialPageIndex.coerceIn(0, pages.lastIndex)
      val startPage = pages[targetIndex]
      val loadedStrokes = loadPageStrokes(startPage)
      val loadedObjects = repository.loadPageObjects(notebookId, startPage.id)
      val pdfBmp = loadPdfBitmapIfNeeded(doc.meta, startPage)
      val firstLayerId = startPage.layers.firstOrNull()?.id.orEmpty()
      val initialInvert = doc.meta.smartInversion
        ?: if (settings.syncSmartInversionWithOs) isSystemDark else false

      _uiState.update {
        it.copy(
          isLoading = false,
          meta = doc.meta,
          pages = pages,
          deletedPages = doc.deletedPages,
          currentPageIndex = targetIndex,
          activeLayerId = firstLayerId,
          layerStrokes = loadedStrokes,
          pageObjects = loadedObjects,
          pdfBitmap = pdfBmp,
          bookmarks = doc.bookmarks,
          otherNotebooks = allOthers,
          audioClips = doc.audioClips,
          settings = settings,
          penBox = penBox,
          penCases = penCases,
          customStamps = stamps,
          customTemplates = customTemplates,
          clipboardHistory = clipboard,
          availableFonts = fonts,
          smartInversion = initialInvert,
        )
      }
      resetPageHistory(startPage, firstLayerId, loadedStrokes, loadedObjects)
      prefetchAdjacentPdfPages(doc.meta, pages, targetIndex)
    }
  }

  private suspend fun loadPageStrokes(page: PageMeta): Map<String, List<TimedStroke>> {
    val result = mutableMapOf<String, List<TimedStroke>>()
    for (layer in page.layers) {
      result[layer.id] = repository.loadLayerStrokes(notebookId, page.id, layer.id)
    }
    return result
  }

  private fun prefetchAdjacentPdfPages(meta: NotebookMeta, pages: List<PageMeta>, centerIdx: Int) {
    if (!meta.hasPdf) return
    val pdfFile = repository.getPdfFile(notebookId)
    val indices = listOf(centerIdx - 1, centerIdx + 1, centerIdx + 2)
      .mapNotNull { i -> pages.getOrNull(i)?.takeIf { it.pdfSourceFileName == null }?.pdfPageIndex }
    if (indices.isNotEmpty()) {
      viewModelScope.launch {
        PdfHelper.prefetchPdfPages(pdfFile, indices, 1440)
      }
    }
  }

  private suspend fun loadPdfBitmapIfNeeded(meta: NotebookMeta, page: PageMeta): Bitmap? {
    val pdfIdx = page.pdfPageIndex ?: return null
    if (!meta.hasPdf && page.pdfSourceFileName == null) return null
    val pdfFile = if (!page.pdfSourceFileName.isNullOrBlank()) {
      repository.getPdfSourceFile(notebookId, page.pdfSourceFileName)
    } else {
      repository.getPdfFile(notebookId)
    }
    return PdfHelper.renderPdfPageBitmap(pdfFile, pdfIdx, 1440, page.rotationDegrees)
  }

  private fun resetPageHistory(
    page: PageMeta,
    activeLayerId: String,
    layerStrokes: Map<String, List<TimedStroke>>,
    pageObjects: PageObjects,
  ) {
    historyManager.reset(
      PageUndoSnapshot(
        pageId = page.id,
        activeLayerId = activeLayerId,
        layers = page.layers,
        layerStrokes = layerStrokes,
        pageObjects = pageObjects,
        pageMargin = page.margin,
      ),
    )
    syncUndoRedoFlags()
  }

  private fun pushCurrentPageSnapshot() {
    val state = _uiState.value
    val page = state.currentPage ?: return
    val snapshot = PageUndoSnapshot(
      pageId = page.id,
      activeLayerId = state.activeLayerId,
      layers = page.layers,
      layerStrokes = state.layerStrokes,
      pageObjects = state.pageObjects,
      pageMargin = page.margin,
    )
    if (historyManager.current() != snapshot) {
      historyManager.push(snapshot)
      syncUndoRedoFlags()
    }
  }

  private fun syncUndoRedoFlags() {
    _uiState.update {
      it.copy(
        canUndo = historyManager.canUndo,
        canRedo = historyManager.canRedo,
        canRestoreLayer = historyManager.canRestoreLayer,
      )
    }
  }

  fun clearStatusMessage() {
    _uiState.update { it.copy(statusMessage = null) }
  }

  fun reportStatus(message: String) {
    _uiState.update { it.copy(statusMessage = message) }
  }

  fun selectTool(tool: EditorTool) {
    if (tool != EditorTool.LASSO) clearLassoSelection()
    _uiState.update { it.copy(activeTool = tool) }
  }

  fun selectShapeType(type: ShapeType) {
    _uiState.update { it.copy(selectedShapeType = type, activeTool = EditorTool.SHAPE) }
  }

  fun selectPenSlot(index: Int) {
    val validIndex = index.coerceIn(0, _uiState.value.penBox.lastIndex)
    _uiState.update {
      it.copy(selectedSlotIndex = validIndex, activeTool = EditorTool.PEN)
    }
  }

  fun updateSelectedPenSlot(
    toolType: PenToolType? = null,
    colorHex: Long? = null,
    sizeDp: Float? = null,
    alpha: Float? = null,
  ) {
    val state = _uiState.value
    val index = state.selectedSlotIndex
    val current = state.penBox.getOrNull(index) ?: return
    val nextTool = toolType ?: current.toolType
    val nextAlpha = alpha ?: if (toolType != null && toolType != current.toolType) {
      toolType.defaultAlpha
    } else {
      current.alpha
    }
    val updatedSlot = current.copy(
      toolType = nextTool,
      colorHex = colorHex ?: current.colorHex,
      sizeDp = (sizeDp ?: current.sizeDp).coerceIn(0.5f, 48f),
      alpha = nextAlpha.coerceIn(0.05f, 1f),
    )
    val updatedBox = state.penBox.toMutableList().apply { set(index, updatedSlot) }
    _uiState.update { it.copy(penBox = updatedBox) }
    persistenceQueue.trySend { repository.savePenBox(updatedBox) }
  }

  fun selectRecentColor(colorHex: Long) {
    val cleanHex = 0xFF000000L or (colorHex and 0xFFFFFFL)
    val state = _uiState.value
    val index = state.selectedSlotIndex
    val current = state.penBox.getOrNull(index) ?: return
    val updatedSlot = current.copy(colorHex = cleanHex)
    val updatedBox = state.penBox.toMutableList().apply { set(index, updatedSlot) }
    _uiState.update { it.copy(penBox = updatedBox, activeTool = EditorTool.PEN) }
    persistenceQueue.trySend { repository.savePenBox(updatedBox) }
  }

  fun addAndSelectColor(colorHex: Long) {
    val rgb = colorHex and 0xFFFFFFL
    val cleanHex = 0xFF000000L or rgb
    val state = _uiState.value
    val nextRecent = (listOf(cleanHex) + state.settings.recentPenColors.filterNot { (it and 0xFFFFFFL) == rgb }).take(5)
    val updatedSettings = state.settings.copy(recentPenColors = nextRecent)
    val index = state.selectedSlotIndex
    val current = state.penBox.getOrNull(index) ?: return
    val updatedSlot = current.copy(colorHex = cleanHex)
    val updatedBox = state.penBox.toMutableList().apply { set(index, updatedSlot) }
    _uiState.update {
      it.copy(
        settings = updatedSettings,
        penBox = updatedBox,
        activeTool = EditorTool.PEN,
      )
    }
    persistenceQueue.trySend {
      repository.savePenBox(updatedBox)
      repository.saveSettings(updatedSettings)
    }
  }

  fun transformCamera(centroid: Offset, panDelta: Offset, zoomChange: Float) {
    _uiState.update { it.copy(camera = it.camera.transformBy(centroid, panDelta, zoomChange)) }
  }

  fun setCamera(camera: CanvasCamera) {
    _uiState.update { it.copy(camera = camera) }
  }

  fun adjustZoom(factor: Float, viewportCenter: Offset) {
    transformCamera(centroid = viewportCenter, panDelta = Offset.Zero, zoomChange = factor)
  }

  fun toggleSmartInversion() {
    val next = !_uiState.value.smartInversion
    val nextMeta = _uiState.value.meta?.copy(smartInversion = next)
    _uiState.update { it.copy(smartInversion = next, meta = nextMeta) }
    persistDocument()
  }

  fun toggleReadingMode() {
    _uiState.update { it.copy(isReadingMode = !it.isReadingMode) }
  }

  fun updateSettingsInline(transform: (AppSettings) -> AppSettings) {
    val next = transform(_uiState.value.settings)
    _uiState.update { it.copy(settings = next) }
    persistenceQueue.trySend { repository.saveSettings(next) }
  }

  fun setFingerTouchMode(mode: FingerTouchMode) {
    updateSettingsInline { it.copy(fingerTouchMode = mode, stylusOnlyDrawing = mode != FingerTouchMode.DRAW) }
  }

  fun toggleStylusOnlyDrawing() {
    val next = !_uiState.value.settings.stylusOnlyDrawing
    updateSettingsInline {
      it.copy(
        stylusOnlyDrawing = next,
        fingerTouchMode = if (next) FingerTouchMode.PAN else FingerTouchMode.DRAW,
      )
    }
  }

  fun toggleZoomLock() {
    val next = !_uiState.value.isZoomLocked
    _uiState.update {
      it.copy(
        isZoomLocked = next,
        statusMessage = if (next) "ズーム倍率をロックしました" else "ズームロックを解除しました",
      )
    }
  }

  fun setEraserMode(mode: EraserMode) {
    _uiState.update { it.copy(eraserMode = mode, activeTool = EditorTool.ERASER) }
  }

  fun toggleConvertToTextPen() {
    val next = !_uiState.value.isConvertToTextPenActive
    _uiState.update {
      it.copy(
        isConvertToTextPenActive = next,
        activeTool = EditorTool.PEN,
        statusMessage = if (next) "文字変換ペンON（描き終えて1秒で活字化）" else "文字変換ペンOFF",
      )
    }
  }

  fun toggleRulerVisible() {
    _uiState.update { it.copy(isRulerVisible = !it.isRulerVisible) }
  }

  fun moveRuler(deltaYDp: Float) {
    _uiState.update { it.copy(rulerYDp = (it.rulerYDp + deltaYDp).coerceIn(40f, 1200f)) }
  }

  fun toggleZoomBox() {
    _uiState.update { it.copy(isZoomBoxVisible = !it.isZoomBoxVisible) }
  }

  fun moveZoomBox(dxDp: Float, dyDp: Float) {
    _uiState.update { st ->
      val page = st.currentPage ?: return@update st
      val r = st.zoomBoxWorldRect
      val nx = (r.left + dxDp).coerceIn(0f, (page.totalWidthDp - r.width).coerceAtLeast(0f))
      val ny = (r.top + dyDp).coerceIn(0f, (page.totalHeightDp - r.height).coerceAtLeast(0f))
      st.copy(zoomBoxWorldRect = Rect(nx, ny, nx + r.width, ny + r.height))
    }
  }

  fun advanceZoomBox(carriageReturn: Boolean) {
    val state = _uiState.value
    val page = state.currentPage ?: return
    val r = state.zoomBoxWorldRect
    val next = if (!carriageReturn && r.right + r.width * 0.6f <= page.totalWidthDp) {
      r.translate(r.width * 0.72f, 0f)
    } else {
      val ny = (r.top + r.height * 0.85f).coerceIn(0f, (page.totalHeightDp - r.height).coerceAtLeast(0f))
      Rect(40f, ny, 40f + r.width, ny + r.height)
    }
    _uiState.update { it.copy(zoomBoxWorldRect = next) }
  }

  fun setPageLayoutMode(mode: PageLayoutMode) {
    _uiState.update { it.copy(pageLayoutMode = mode) }
    if (mode == PageLayoutMode.TWO_PAGE_SPREAD) {
      val state = _uiState.value
      val meta = state.meta ?: return
      val nextPage = state.pages.getOrNull(state.currentPageIndex + 1) ?: return
      viewModelScope.launch {
        val nextBmp = loadPdfBitmapIfNeeded(meta, nextPage)
        _uiState.update { it.copy(spreadNextPdfBitmap = nextBmp) }
      }
    }
  }

  fun switchPenCase(profile: PenCaseProfile) {
    _uiState.update { it.copy(penBox = profile.slots.ifEmpty { defaultPenBox() }, selectedSlotIndex = 0) }
    updateSettingsInline { it.copy(activePenCaseId = profile.id) }
    persistenceQueue.trySend { repository.savePenBox(_uiState.value.penBox) }
  }

  fun saveCurrentAsNewPenCase(name: String) {
    val state = _uiState.value
    val profile = PenCaseProfile(name = name.trim().ifBlank { "ペンケース ${state.penCases.size + 1}" }, slots = state.penBox)
    val next = state.penCases + profile
    _uiState.update { it.copy(penCases = next, statusMessage = "ペンケース「${profile.name}」を保存しました") }
    updateSettingsInline { it.copy(activePenCaseId = profile.id) }
    persistenceQueue.trySend { repository.savePenCases(next) }
  }

  fun setPageTemplate(template: PaperTemplate, currentPageOnly: Boolean) {
    val state = _uiState.value
    if (currentPageOnly) {
      val idx = state.currentPageIndex
      val page = state.currentPage ?: return
      val updatedPages = state.pages.toMutableList().apply {
        set(idx, page.copy(templateOverride = template, customSvgTemplate = null))
      }
      _uiState.update { it.copy(pages = updatedPages, statusMessage = "このページのテンプレートを変更しました") }
    } else {
      val currentMeta = state.meta ?: return
      val idx = state.currentPageIndex
      val page = state.currentPage
      val updatedPages = if (page != null) {
        state.pages.toMutableList().apply { set(idx, page.copy(templateOverride = null, customSvgTemplate = null)) }
      } else state.pages
      _uiState.update { it.copy(meta = currentMeta.copy(template = template), pages = updatedPages, statusMessage = "ノートの標準テンプレートを変更しました") }
    }
    persistDocument()
  }

  fun setTemplate(template: PaperTemplate) = setPageTemplate(template, currentPageOnly = false)

  fun setPaperTextureAndBg(texture: PaperTexture, bgColorHex: Long) {
    val state = _uiState.value
    val idx = state.currentPageIndex
    val page = state.currentPage ?: return
    val updatedPages = state.pages.toMutableList().apply {
      set(idx, page.copy(paperTexture = texture, backgroundColorHex = bgColorHex))
    }
    _uiState.update { it.copy(pages = updatedPages) }
    persistDocument()
  }

  fun applyCustomSvgTemplateToPage(svgContent: String) {
    val state = _uiState.value
    val idx = state.currentPageIndex
    val page = state.currentPage ?: return
    val sanitized = SvgSanitizer.sanitize(svgContent)
    val updatedPages = state.pages.toMutableList().apply {
      set(idx, page.copy(customSvgTemplate = sanitized))
    }
    _uiState.update { it.copy(pages = updatedPages, statusMessage = "カスタムSVGテンプレートを適用しました") }
    persistDocument()
  }

  fun saveCustomTemplate(name: String, svgContent: String) {
    val item = CustomTemplateItem(name = name.ifBlank { "マイテンプレート" }, svgContent = SvgSanitizer.sanitize(svgContent))
    val next = _uiState.value.customTemplates + item
    _uiState.update { it.copy(customTemplates = next) }
    persistenceQueue.trySend { repository.saveCustomTemplates(next) }
  }

  fun updateNotebookTitle(newTitle: String) {
    val trimmed = newTitle.trim()
    if (trimmed.isEmpty()) return
    val currentMeta = _uiState.value.meta ?: return
    _uiState.update { it.copy(meta = currentMeta.copy(title = trimmed)) }
    persistDocument()
  }

  fun updateNotebookTags(rawCsv: String) {
    val tags = rawCsv.split(",", "、", " ").map { it.trim() }.filter { it.isNotEmpty() }.distinct()
    val currentMeta = _uiState.value.meta ?: return
    _uiState.update { it.copy(meta = currentMeta.copy(tags = tags)) }
    persistenceQueue.trySend { repository.updateNotebookTags(notebookId, tags) }
  }

  fun rotateCurrentPage() {
    val state = _uiState.value
    val idx = state.currentPageIndex
    val page = state.currentPage ?: return
    val meta = state.meta ?: return
    val nextRot = (page.rotationDegrees + 90) % 360
    val rotatedPage = page.copy(rotationDegrees = nextRot)
    val updatedPages = state.pages.toMutableList().apply { set(idx, rotatedPage) }
    _uiState.update { it.copy(pages = updatedPages, statusMessage = "ページを90°回転しました ($nextRot°)") }
    viewModelScope.launch {
      val freshPdf = loadPdfBitmapIfNeeded(meta, rotatedPage)
      _uiState.update { it.copy(pdfBitmap = freshPdf) }
    }
    persistDocument()
  }

  // --- Ink Strokes (with Hold-to-Shape, Scratch-out, Highlighter Straighten, & Auto-Text Pen) & Eraser ---

  fun onStrokesFinished(newStrokes: List<Stroke>) {
    if (newStrokes.isEmpty()) return
    val state = _uiState.value
    val pageId = state.currentPage?.id ?: return
    val layerId = state.activeLayerId
    if (layerId.isEmpty() || state.activeLayer?.isLocked == true) return

    val now = System.currentTimeMillis()
    val existing = state.layerStrokes[layerId].orEmpty()

    // 1. Scratch-out zigzag erase gesture (Spec Item 23)
    if (state.settings.scratchOutToErase && newStrokes.size == 1 &&
      ShapeRecognizer.isScratchOutGesture(newStrokes.first())
    ) {
      val scribbleBox = newStrokes.first().shape.computeBoundingBox()
      val survivors = if (scribbleBox != null) {
        existing.filterNot { prev ->
          prev.stroke.shape.intersects(scribbleBox, AffineTransform.IDENTITY)
        }
      } else {
        existing
      }
      if (survivors.size != existing.size) {
        _uiState.update {
          it.copy(
            layerStrokes = it.layerStrokes + (layerId to survivors),
            statusMessage = "スクラッチアウトで消去しました",
          )
        }
        pushCurrentPageSnapshot()
        persistLayer(pageId, layerId, survivors)
        return
      }
    }

    // 2. Hold-to-Shape automatic shape recognition (Spec Item 9)
    if (state.settings.holdToShapeEnabled && newStrokes.size == 1 && !state.isConvertToTextPenActive) {
      val s = newStrokes.first()
      if (ShapeRecognizer.detectDwellHold(s)) {
        val recognized = ShapeRecognizer.recognizeStroke(s)
        if (recognized != null) {
          val nextObjects = state.pageObjects.copy(shapes = state.pageObjects.shapes + recognized)
          updateAndPersistObjects(pageId, nextObjects)
          _uiState.update { it.copy(statusMessage = "${recognized.type.displayName}を認識しました") }
          return
        }
      }
    }

    // 3. Highlighter horizontal/vertical auto-straighten (Spec Item 23)
    val timed = newStrokes.map { stroke ->
      val raw = TimedStroke(stroke, now)
      if (state.settings.autoStraightenHighlighter && stroke.brush.family == StockBrushes.highlighter()) {
        ShapeRecognizer.straightenIfNearlyLinear(raw)
      } else {
        raw
      }
    }

    val nextStrokes = existing + timed
    _uiState.update {
      it.copy(layerStrokes = it.layerStrokes + (layerId to nextStrokes))
    }
    pushCurrentPageSnapshot()
    persistLayer(pageId, layerId, nextStrokes)
    persistenceQueue.trySend { repository.recordStudyActivity(strokesDelta = timed.size) }

    // 4. Dedicated Convert-to-Text Pen auto-flush after ~1.1s pause (Spec Item 21)
    if (state.isConvertToTextPenActive) {
      val targetTimestamps = timed.map { it.timestampMs }.toSet()
      convertToTextJob?.cancel()
      convertToTextJob = viewModelScope.launch {
        delay(1100L)
        val latestState = _uiState.value
        val curPage = latestState.currentPage ?: return@launch
        val layerList = latestState.layerStrokes[layerId].orEmpty()
        val recentGroup = layerList.filter { it.timestampMs in targetTimestamps }
        if (recentGroup.isEmpty()) return@launch
        val textRes = HandwritingRecognizer.recognizeStrokes(recentGroup)
        textRes.onSuccess { text ->
          var minX = Float.POSITIVE_INFINITY
          var minY = Float.POSITIVE_INFINITY
          recentGroup.forEach { t ->
            val b = t.stroke.shape.computeBoundingBox()
            if (b != null) {
              minX = minOf(minX, b.xMin)
              minY = minOf(minY, b.yMin)
            }
          }
          val remaining = layerList.filterNot { it.timestampMs in targetTimestamps }
          val newTb = TextBoxItem(
            x = if (minX.isFinite()) minX else 80f,
            y = if (minY.isFinite()) minY else 80f,
            text = text,
            textColorHex = latestState.currentSlot.colorHex,
          )
          val nextObjects = latestState.pageObjects.copy(textBoxes = latestState.pageObjects.textBoxes + newTb)
          val updatedPages = latestState.pages.toMutableList().apply {
            val mergedIdx = (curPage.recognizedHandwritingText + "\n" + text).trim()
            set(latestState.currentPageIndex, curPage.copy(recognizedHandwritingText = mergedIdx))
          }
          _uiState.update {
            it.copy(
              pages = updatedPages,
              layerStrokes = it.layerStrokes + (layerId to remaining),
              pageObjects = nextObjects,
            )
          }
          pushCurrentPageSnapshot()
          persistLayer(curPage.id, layerId, remaining)
          persistObjects(curPage.id, nextObjects)
        }
      }
    }
  }

  fun startErase() {
    previousErasePoint = null
    val state = _uiState.value
    eraseWorkingStrokes = state.layerStrokes[state.activeLayerId].orEmpty()
  }

  fun eraseDrag(screenX: Float, screenY: Float, density: Float) {
    val state = _uiState.value
    val layerId = state.activeLayerId
    if (layerId.isEmpty() || state.activeLayer?.isLocked == true) return

    val prev = previousErasePoint
    val currentVec = MutableVec(screenX, screenY)
    if (prev == null) {
      previousErasePoint = currentVec
      return
    }

    val working = eraseWorkingStrokes ?: state.layerStrokes[layerId].orEmpty()
    val worldToScreen: AndroidMatrix = state.camera.worldToScreenAndroidMatrix(density)
    val meshToEraser: AffineTransform = createAffineTransform(worldToScreen) ?: AffineTransform.IDENTITY
    val segment = MutableSegment(prev, currentVec)
    val eraserBox = MutableParallelogram().populateFromSegmentAndPadding(segment, eraserPaddingPx)

    val survivors: List<TimedStroke> = when (state.eraserMode) {
      EraserMode.STROKE_ALL -> working.filterNot { item ->
        item.stroke.shape.intersects(eraserBox, meshToEraser)
      }
      EraserMode.HIGHLIGHTER_ONLY -> working.filterNot { item ->
        item.stroke.brush.family == StockBrushes.highlighter() &&
          item.stroke.shape.intersects(eraserBox, meshToEraser)
      }
      EraserMode.PARTIAL_SEGMENT -> {
        val worldPt = state.camera.screenToWorldPoint(Offset(screenX, screenY), density)
        val radiusDp = (eraserPaddingPx / (state.camera.zoom * density)).coerceIn(8f, 48f)
        working.flatMap { item ->
          if (item.stroke.shape.intersects(eraserBox, meshToEraser)) {
            StrokeTransform.erasePartialSegment(item, worldPt.x, worldPt.y, radiusDp)
          } else {
            listOf(item)
          }
        }
      }
    }
    previousErasePoint = currentVec
    if (survivors != working) {
      eraseWorkingStrokes = survivors
      _uiState.update {
        it.copy(layerStrokes = it.layerStrokes + (layerId to survivors))
      }
    }
  }

  fun endErase() {
    previousErasePoint = null
    val finalStrokes = eraseWorkingStrokes ?: return
    eraseWorkingStrokes = null
    val state = _uiState.value
    val pageId = state.currentPage?.id ?: return
    val layerId = state.activeLayerId
    val lastStrokes = historyManager.current()?.takeIf { it.pageId == pageId }?.layerStrokes?.get(layerId)

    if (lastStrokes != finalStrokes) {
      pushCurrentPageSnapshot()
      persistLayer(pageId, layerId, finalStrokes)
    }
  }

  fun undo() {
    val snapshot = historyManager.undo() ?: return
    applyHistorySnapshot(snapshot)
  }

  fun redo() {
    val snapshot = historyManager.redo() ?: return
    applyHistorySnapshot(snapshot)
  }

  private fun applyHistorySnapshot(snapshot: PageUndoSnapshot) {
    val state = _uiState.value
    val pageIdx = state.currentPageIndex
    val currentPage = state.currentPage
    if (currentPage?.id == snapshot.pageId) {
      val prevStrokes = state.layerStrokes
      val prevObjects = state.pageObjects
      val prevMargin = currentPage.margin
      val prevLayers = currentPage.layers
      val docChanged = prevMargin != snapshot.pageMargin || prevLayers != snapshot.layers
      val updatedPages = if (docChanged) {
        state.pages.toMutableList().apply {
          set(pageIdx, currentPage.copy(margin = snapshot.pageMargin, layers = snapshot.layers))
        }
      } else {
        state.pages
      }
      val safeActiveLayerId = if (snapshot.layers.any { it.id == snapshot.activeLayerId }) {
        snapshot.activeLayerId
      } else {
        snapshot.layers.firstOrNull()?.id.orEmpty()
      }

      _uiState.update {
        it.copy(
          pages = updatedPages,
          activeLayerId = safeActiveLayerId,
          layerStrokes = snapshot.layerStrokes,
          pageObjects = snapshot.pageObjects,
        )
      }

      // Persist only what actually changed
      snapshot.layerStrokes.forEach { (layerId, strokes) ->
        if (prevStrokes[layerId] != strokes) {
          persistLayer(snapshot.pageId, layerId, strokes)
        }
      }
      if (prevObjects != snapshot.pageObjects) {
        persistObjects(snapshot.pageId, snapshot.pageObjects)
      }
      if (docChanged) {
        persistDocument()
      }
    }
    clearLassoSelection()
    syncUndoRedoFlags()
  }

  // --- Magic Lasso Selection ---

  fun startLasso(worldPos: Offset) {
    _uiState.update {
      it.copy(
        lassoWorldPoints = listOf(worldPos),
        selectedStrokeIndices = emptySet(),
        selectedStrokeBoundsWorld = null,
      )
    }
  }

  fun dragLasso(worldPos: Offset) {
    _uiState.update {
      it.copy(lassoWorldPoints = it.lassoWorldPoints + worldPos)
    }
  }

  fun endLasso() {
    val state = _uiState.value
    val points = state.lassoWorldPoints
    if (points.size < 3) {
      _uiState.update { it.copy(lassoWorldPoints = emptyList()) }
      return
    }
    val minX = points.minOf { it.x }
    val maxX = points.maxOf { it.x }
    val minY = points.minOf { it.y }
    val maxY = points.maxOf { it.y }
    val lassoRect = Rect(minX, minY, maxX, maxY)

    val activeStrokes = state.layerStrokes[state.activeLayerId].orEmpty()
    val hitIndices = mutableSetOf<Int>()
    var bLeft = Float.POSITIVE_INFINITY
    var bTop = Float.POSITIVE_INFINITY
    var bRight = Float.NEGATIVE_INFINITY
    var bBottom = Float.NEGATIVE_INFINITY

    activeStrokes.forEachIndexed { idx, timed ->
      val box = timed.stroke.shape.computeBoundingBox() ?: return@forEachIndexed
      val strokeRect = Rect(box.xMin, box.yMin, box.xMax, box.yMax)
      val cx = (box.xMin + box.xMax) / 2f
      val cy = (box.yMin + box.yMax) / 2f
      val centerInside = cx in minX..maxX && cy in minY..maxY
      if (centerInside && lassoRect.overlaps(strokeRect)) {
        hitIndices.add(idx)
        bLeft = minOf(bLeft, box.xMin)
        bTop = minOf(bTop, box.yMin)
        bRight = maxOf(bRight, box.xMax)
        bBottom = maxOf(bBottom, box.yMax)
      }
    }

    val finalBounds = if (hitIndices.isNotEmpty()) Rect(bLeft, bTop, bRight, bBottom) else null
    _uiState.update {
      it.copy(
        lassoWorldPoints = emptyList(),
        selectedStrokeIndices = hitIndices,
        selectedStrokeBoundsWorld = finalBounds,
      )
    }
  }

  /**
   * Updates lasso-selected strokes in memory during drag; call [commitLassoMove] on drag end.
   */
  fun moveLassoSelection(dxDp: Float, dyDp: Float) {
    val state = _uiState.value
    val indices = state.selectedStrokeIndices
    if (indices.isEmpty()) return
    val layerId = state.activeLayerId
    val currentStrokes = state.layerStrokes[layerId].orEmpty()
    if (currentStrokes.isEmpty()) return

    val updated = currentStrokes.mapIndexed { idx, item ->
      if (idx in indices) StrokeTransform.transform(item, dx = dxDp, dy = dyDp) else item
    }
    val nextBounds = state.selectedStrokeBoundsWorld?.translate(dxDp, dyDp)
    _uiState.update {
      it.copy(
        layerStrokes = it.layerStrokes + (layerId to updated),
        selectedStrokeBoundsWorld = nextBounds,
      )
    }
  }

  /**
   * Persists the active layer and pushes an Undo snapshot after a lasso drag completes.
   */
  fun commitLassoMove() {
    val state = _uiState.value
    val pageId = state.currentPage?.id ?: return
    val layerId = state.activeLayerId
    val strokes = state.layerStrokes[layerId] ?: return
    pushCurrentPageSnapshot()
    persistLayer(pageId, layerId, strokes)
  }

  fun duplicateLassoSelection() {
    val state = _uiState.value
    val indices = state.selectedStrokeIndices
    if (indices.isEmpty()) return
    val layerId = state.activeLayerId
    val pageId = state.currentPage?.id ?: return
    val currentStrokes = state.layerStrokes[layerId].orEmpty()
    val clones = indices.sorted().mapNotNull { currentStrokes.getOrNull(it) }
      .map { StrokeTransform.transform(it, dx = 28f, dy = 28f) }
    val nextStrokes = currentStrokes + clones
    val newIndices = (currentStrokes.size until nextStrokes.size).toSet()
    val nextBounds = state.selectedStrokeBoundsWorld?.translate(28f, 28f)

    _uiState.update {
      it.copy(
        layerStrokes = it.layerStrokes + (layerId to nextStrokes),
        selectedStrokeIndices = newIndices,
        selectedStrokeBoundsWorld = nextBounds,
      )
    }
    pushCurrentPageSnapshot()
    persistLayer(pageId, layerId, nextStrokes)
  }

  fun deleteLassoSelection() {
    val state = _uiState.value
    val indices = state.selectedStrokeIndices
    if (indices.isEmpty()) return
    val layerId = state.activeLayerId
    val pageId = state.currentPage?.id ?: return
    val nextStrokes = state.layerStrokes[layerId].orEmpty().filterIndexed { idx, _ -> idx !in indices }

    _uiState.update {
      it.copy(
        layerStrokes = it.layerStrokes + (layerId to nextStrokes),
        selectedStrokeIndices = emptySet(),
        selectedStrokeBoundsWorld = null,
      )
    }
    pushCurrentPageSnapshot()
    persistLayer(pageId, layerId, nextStrokes)
  }

  /**
   * ML Kit offline Handwriting-to-Text in-place replacement (Spec Item 21).
   */
  fun convertLassoToTextMlKit() {
    val state = _uiState.value
    val indices = state.selectedStrokeIndices
    val bounds = state.selectedStrokeBoundsWorld
    val page = state.currentPage ?: return
    val layerId = state.activeLayerId
    if (indices.isEmpty() || bounds == null) return

    val activeStrokes = state.layerStrokes[layerId].orEmpty()
    val selected = indices.sorted().mapNotNull { activeStrokes.getOrNull(it) }
    if (selected.isEmpty()) return

    viewModelScope.launch {
      _uiState.update { it.copy(aiBusy = true) }
      HandwritingRecognizer.recognizeStrokes(selected, languageTag = "ja")
        .onSuccess { text ->
          val remaining = activeStrokes.filterIndexed { idx, _ -> idx !in indices }
          val newTb = TextBoxItem(
            x = bounds.left,
            y = bounds.top,
            widthDp = bounds.width.coerceIn(140f, 520f),
            text = text,
            fontSizeSp = (bounds.height * 0.55f).coerceIn(14f, 34f),
            textColorHex = state.currentSlot.colorHex,
          )
          val nextObjects = state.pageObjects.copy(textBoxes = state.pageObjects.textBoxes + newTb)
          val updatedPages = state.pages.toMutableList().apply {
            val nextRecognized = (page.recognizedHandwritingText + "\n" + text).trim()
            set(state.currentPageIndex, page.copy(recognizedHandwritingText = nextRecognized))
          }
          _uiState.update {
            it.copy(
              aiBusy = false,
              pages = updatedPages,
              layerStrokes = it.layerStrokes + (layerId to remaining),
              pageObjects = nextObjects,
              selectedStrokeIndices = emptySet(),
              selectedStrokeBoundsWorld = null,
              statusMessage = "手書きを活字化しました: $text",
            )
          }
          pushCurrentPageSnapshot()
          persistLayer(page.id, layerId, remaining)
          persistObjects(page.id, nextObjects)
          persistenceQueue.trySend { repository.pushClipboardEntry(text) }
        }
        .onFailure { err ->
          _uiState.update { it.copy(aiBusy = false, statusMessage = err.message) }
        }
    }
  }

  /**
   * Cropped Lasso-region Gemini AI Vision analysis (Spec Item 5 & 21).
   */
  fun analyzeLassoWithAi(prompt: String, onOpenAiSheet: () -> Unit) {
    val state = _uiState.value
    val meta = state.meta ?: return
    val page = state.currentPage ?: return
    val bounds = state.selectedStrokeBoundsWorld ?: return

    viewModelScope.launch {
      _uiState.update { it.copy(aiBusy = true, aiResponseText = null) }
      onOpenAiSheet()
      val bmp = PdfHelper.renderRegionToBitmap(repository, notebookId, meta, page, bounds)
      val res = try {
        GeminiApiClient.analyzePageImage(
          apiKey = state.settings.geminiApiKey,
          model = state.settings.geminiModel,
          bitmap = bmp,
          instruction = prompt,
        )
      } finally {
        bmp.recycle()
      }
      res.onSuccess { answer ->
        _uiState.update { it.copy(aiBusy = false, aiResponseText = answer) }
      }.onFailure { err ->
        _uiState.update { it.copy(aiBusy = false, aiResponseText = "エラー: ${err.message}") }
      }
    }
  }

  /**
   * Recognizes lassoed handwriting via ML Kit and opens the in-app Google search panel (Spec Item 27).
   */
  fun searchLassoInGoogle() {
    val state = _uiState.value
    val indices = state.selectedStrokeIndices
    if (indices.isEmpty()) return
    val selected = indices.sorted().mapNotNull { state.layerStrokes[state.activeLayerId]?.getOrNull(it) }
    viewModelScope.launch {
      HandwritingRecognizer.recognizeStrokes(selected, "ja")
        .onSuccess { text ->
          _uiState.update { it.copy(webSearchInitialQuery = text) }
        }
        .onFailure {
          _uiState.update { it.copy(webSearchInitialQuery = state.meta?.title ?: "検索") }
        }
    }
  }

  /**
   * Saves lasso-selected strokes as a reusable SVG stamp in "My Stamps" (Spec Item 29).
   */
  fun saveLassoAsCustomStamp(name: String = "マイ図形") {
    val state = _uiState.value
    val indices = state.selectedStrokeIndices
    if (indices.isEmpty()) return
    val selected = indices.sorted().mapNotNull { state.layerStrokes[state.activeLayerId]?.getOrNull(it) }
    val (svg, w, h) = SvgRenderer.strokesToSvg(selected)
    val stamp = CustomStamp(
      name = "$name ${state.customStamps.size + 1}",
      svgContent = svg,
      widthDp = w.coerceIn(60f, 360f),
      heightDp = h.coerceIn(60f, 360f),
    )
    val next = state.customStamps + stamp
    _uiState.update {
      it.copy(
        customStamps = next,
        selectedStrokeIndices = emptySet(),
        selectedStrokeBoundsWorld = null,
        statusMessage = "「${stamp.name}」をマイ図形に登録しました",
      )
    }
    persistenceQueue.trySend { repository.saveCustomStamps(next) }
  }

  fun clearLassoSelection() {
    _uiState.update {
      it.copy(
        lassoWorldPoints = emptyList(),
        selectedStrokeIndices = emptySet(),
        selectedStrokeBoundsWorld = null,
      )
    }
  }

  // --- Insert Vertical Space ---

  fun startVerticalSpace(worldYDp: Float) {
    _uiState.update {
      it.copy(verticalSpaceGuideYDp = worldYDp, verticalSpaceDeltaYDp = 0f)
    }
  }

  fun dragVerticalSpace(deltaYDp: Float) {
    _uiState.update {
      it.copy(verticalSpaceDeltaYDp = it.verticalSpaceDeltaYDp + deltaYDp)
    }
  }

  fun endVerticalSpace() {
    val state = _uiState.value
    val splitY = state.verticalSpaceGuideYDp ?: return
    val deltaY = state.verticalSpaceDeltaYDp
    val page = state.currentPage ?: return

    _uiState.update {
      it.copy(verticalSpaceGuideYDp = null, verticalSpaceDeltaYDp = 0f)
    }
    if (abs(deltaY) < 4f) return

    val updatedMap = state.layerStrokes.toMutableMap()
    page.layers.forEach { layer ->
      if (!layer.isLocked) {
        val shifted = StrokeTransform.shiftStrokesBelowY(updatedMap[layer.id].orEmpty(), splitY, deltaY)
        updatedMap[layer.id] = shifted
        persistLayer(page.id, layer.id, shifted)
      }
    }
    val shiftedObjects = StrokeTransform.shiftObjectsBelowY(state.pageObjects, splitY, deltaY)
    _uiState.update {
      it.copy(
        layerStrokes = updatedMap,
        pageObjects = shiftedObjects,
        statusMessage = if (deltaY > 0) "縦スペースを ${deltaY.toInt()}dp 挿入しました" else "縦スペースを ${(-deltaY).toInt()}dp 詰めました",
      )
    }
    persistObjects(page.id, shiftedObjects)
    pushCurrentPageSnapshot()
  }

  // --- Shapes, Memorization Tapes & Laser Pointer ---

  fun startShape(worldPos: Offset) {
    shapeStartWorld = worldPos
    val slot = _uiState.value.currentSlot
    _uiState.update {
      it.copy(
        previewShape = ShapeItem(
          type = it.selectedShapeType,
          x1 = worldPos.x,
          y1 = worldPos.y,
          x2 = worldPos.x,
          y2 = worldPos.y,
          strokeColorHex = slot.colorHex,
          strokeWidthDp = slot.sizeDp.coerceIn(1.5f, 12f),
          fillColorHex = slot.colorHex,
          fillAlpha = 0.14f,
        ),
      )
    }
  }

  fun dragShape(worldPos: Offset) {
    val start = shapeStartWorld ?: return
    val preview = _uiState.value.previewShape ?: return
    var endX = worldPos.x
    var endY = worldPos.y
    if (preview.type == ShapeType.LINE || preview.type == ShapeType.ARROW) {
      if (abs(endY - start.y) < 10f && abs(endX - start.x) > 30f) endY = start.y
      if (abs(endX - start.x) < 10f && abs(endY - start.y) > 30f) endX = start.x
    }
    _uiState.update { it.copy(previewShape = preview.copy(x2 = endX, y2 = endY)) }
  }

  fun endShape() {
    shapeStartWorld = null
    val preview = _uiState.value.previewShape ?: return
    val pageId = _uiState.value.currentPage?.id ?: return
    _uiState.update { it.copy(previewShape = null) }
    if (abs(preview.x2 - preview.x1) < 8f && abs(preview.y2 - preview.y1) < 8f) return
    val nextObjects = _uiState.value.pageObjects.copy(
      shapes = _uiState.value.pageObjects.shapes + preview,
    )
    updateAndPersistObjects(pageId, nextObjects)
  }

  fun deleteShape(shapeId: String) {
    val pageId = _uiState.value.currentPage?.id ?: return
    val next = _uiState.value.pageObjects.copy(
      shapes = _uiState.value.pageObjects.shapes.filterNot { it.id == shapeId },
    )
    updateAndPersistObjects(pageId, next)
  }

  fun startTape(worldPos: Offset) {
    tapeStartWorld = worldPos
    _uiState.update {
      it.copy(previewTape = Rect(worldPos.x, worldPos.y, worldPos.x, worldPos.y))
    }
  }

  fun dragTape(worldPos: Offset) {
    val start = tapeStartWorld ?: return
    _uiState.update {
      it.copy(
        previewTape = Rect(
          left = minOf(start.x, worldPos.x),
          top = minOf(start.y, worldPos.y),
          right = maxOf(start.x, worldPos.x),
          bottom = maxOf(start.y, worldPos.y),
        ),
      )
    }
  }

  fun endTape() {
    tapeStartWorld = null
    val rect = _uiState.value.previewTape ?: return
    val pageId = _uiState.value.currentPage?.id ?: return
    _uiState.update { it.copy(previewTape = null) }
    if (rect.width < 12f && rect.height < 10f) return
    val tape = TapeItem(
      x = rect.left,
      y = rect.top,
      widthDp = rect.width.coerceAtLeast(36f),
      heightDp = rect.height.coerceAtLeast(24f),
    )
    val next = _uiState.value.pageObjects.copy(tapes = _uiState.value.pageObjects.tapes + tape)
    updateAndPersistObjects(pageId, next)
  }

  fun toggleTapeReveal(tapeId: String) {
    val pageId = _uiState.value.currentPage?.id ?: return
    val next = _uiState.value.pageObjects.copy(
      tapes = _uiState.value.pageObjects.tapes.map {
        if (it.id == tapeId) it.copy(isRevealed = !it.isRevealed) else it
      },
    )
    updateAndPersistObjects(pageId, next, recordHistory = false)
    persistenceQueue.trySend { repository.recordStudyActivity(tapeReviewsDelta = 1) }
  }

  /**
   * Batch reveal/hide all memorization tapes on the current page ("Red Sheet Mode", Spec Item 24).
   */
  fun toggleAllTapesReveal() {
    val state = _uiState.value
    val pageId = state.currentPage?.id ?: return
    val tapes = state.pageObjects.tapes
    if (tapes.isEmpty()) return
    val anyHidden = tapes.any { !it.isRevealed }
    val next = state.pageObjects.copy(
      tapes = tapes.map { it.copy(isRevealed = anyHidden) },
    )
    updateAndPersistObjects(pageId, next, recordHistory = false)
    persistenceQueue.trySend { repository.recordStudyActivity(tapeReviewsDelta = tapes.size) }
    _uiState.update {
      it.copy(statusMessage = if (anyHidden) "すべての暗記テープを開きました" else "すべての暗記テープを隠しました")
    }
  }

  fun deleteTape(tapeId: String) {
    val pageId = _uiState.value.currentPage?.id ?: return
    val next = _uiState.value.pageObjects.copy(
      tapes = _uiState.value.pageObjects.tapes.filterNot { it.id == tapeId },
    )
    updateAndPersistObjects(pageId, next)
  }

  fun pushLaserPoint(worldPos: Offset) {
    val now = System.currentTimeMillis()
    val duration = _uiState.value.settings.laserDurationMs
    val filtered = _uiState.value.laserPoints.filter { now - it.createdAtMs < duration }
    _uiState.update {
      it.copy(
        laserPoints = filtered + LaserPoint(worldPos, now),
        laserNowMs = now,
      )
    }
    if (laserTickerJob?.isActive != true) {
      laserTickerJob = viewModelScope.launch {
        while (isActive) {
          delay(40L)
          val t = System.currentTimeMillis()
          val dur = _uiState.value.settings.laserDurationMs
          val alive = _uiState.value.laserPoints.filter { t - it.createdAtMs < dur }
          _uiState.update { it.copy(laserPoints = alive, laserNowMs = t) }
          if (alive.isEmpty()) break
        }
      }
    }
  }

  // --- TextBoxes, Sticky Notes & Direct-Input Tables ---

  fun addTextBox(text: String, centerWorld: Offset) {
    val pageId = _uiState.value.currentPage?.id ?: return
    val item = TextBoxItem(
      x = (centerWorld.x - 100f).coerceAtLeast(20f),
      y = (centerWorld.y - 24f).coerceAtLeast(20f),
      text = text.ifBlank { "テキスト" },
    )
    updateAndPersistObjects(pageId, _uiState.value.pageObjects.copy(textBoxes = _uiState.value.pageObjects.textBoxes + item))
  }

  /**
   * Updates text box position in memory during drag; call [commitObjectMove] on drag end.
   */
  fun moveTextBox(id: String, dxDp: Float, dyDp: Float) {
    _uiState.update { st ->
      val pageW = st.currentPage?.totalWidthDp ?: 794f
      val pageH = st.currentPage?.totalHeightDp ?: 1123f
      var guideX: Float? = null
      var guideY: Float? = null
      val updated = st.pageObjects.textBoxes.map { tb ->
        if (tb.id != id) tb
        else {
          var nx = tb.x + dxDp
          var ny = tb.y + dyDp
          val centerX = pageW / 2f
          if (abs((nx + tb.widthDp / 2f) - centerX) < 10f) {
            nx = centerX - tb.widthDp / 2f
            guideX = centerX
          } else {
            st.pageObjects.textBoxes.firstOrNull { it.id != id && abs(it.x - nx) < 10f }?.let {
              nx = it.x; guideX = it.x
            }
          }
          st.pageObjects.textBoxes.firstOrNull { it.id != id && abs(it.y - ny) < 10f }?.let {
            ny = it.y; guideY = it.y
          }
          val centerY = pageH / 2f
          if (guideY == null && abs(ny - centerY) < 10f) guideY = centerY
          tb.copy(x = nx, y = ny)
        }
      }
      st.copy(
        pageObjects = st.pageObjects.copy(textBoxes = updated),
        snapGuideXWorld = guideX,
        snapGuideYWorld = guideY,
      )
    }
  }

  fun updateTextBox(updated: TextBoxItem) {
    val pageId = _uiState.value.currentPage?.id ?: return
    val next = _uiState.value.pageObjects.copy(
      textBoxes = _uiState.value.pageObjects.textBoxes.map { if (it.id == updated.id) updated else it },
    )
    updateAndPersistObjects(pageId, next)
    if (updated.text.isNotBlank()) {
      persistenceQueue.trySend { repository.pushClipboardEntry(updated.text) }
    }
  }

  // --- Images, SVG Stickers, Custom Polygons & Snap Guides ---

  fun insertImageFromUri(context: Context, uri: Uri, centerWorld: Offset) {
    val pageId = _uiState.value.currentPage?.id ?: return
    viewModelScope.launch {
      val name = resolveUriFileName(context, uri)
      val isSvg = name.endsWith(".svg", ignoreCase = true) ||
        context.contentResolver.getType(uri)?.contains("svg", ignoreCase = true) == true
      val ext = if (isSvg) "svg" else "png"
      val fileName = "img_${UUID.randomUUID()}.$ext"
      val dest = repository.getMediaFile(notebookId, fileName)
      var widthDp = 260f
      var heightDp = 190f
      val ok = withContext(Dispatchers.IO) {
        try {
          if (isSvg) {
            val raw = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }.orEmpty()
            val sanitized = SvgSanitizer.sanitize(raw)
            dest.writeText(sanitized)
          } else {
            context.contentResolver.openInputStream(uri)?.use { inp ->
              dest.outputStream().use { out -> inp.copyTo(out) }
            }
            val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(dest.absolutePath, opts)
            if (opts.outWidth > 0 && opts.outHeight > 0) {
              widthDp = 320f
              heightDp = (widthDp * opts.outHeight.toFloat() / opts.outWidth.toFloat()).coerceIn(80f, 640f)
            }
          }
          dest.exists() && dest.length() > 0L
        } catch (_: Exception) {
          false
        }
      }
      if (!ok) {
        _uiState.update { it.copy(statusMessage = "画像の読み込みに失敗しました") }
        return@launch
      }
      val item = ImageItem(
        fileName = fileName,
        isSvg = isSvg,
        x = (centerWorld.x - widthDp / 2f).coerceAtLeast(16f),
        y = (centerWorld.y - heightDp / 2f).coerceAtLeast(16f),
        widthDp = widthDp,
        heightDp = heightDp,
        caption = name,
      )
      val next = _uiState.value.pageObjects.copy(images = _uiState.value.pageObjects.images + item)
      updateAndPersistObjects(pageId, next)
      _uiState.update { it.copy(statusMessage = "画像を挿入しました") }
    }
  }

  fun insertImageBytes(bytes: ByteArray, caption: String, centerWorld: Offset) {
    val pageId = _uiState.value.currentPage?.id ?: return
    viewModelScope.launch {
      val fileName = "ai_${UUID.randomUUID()}.png"
      val dest = repository.getMediaFile(notebookId, fileName)
      var widthDp = 320f
      var heightDp = 240f
      withContext(Dispatchers.IO) {
        dest.writeBytes(bytes)
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
        if (opts.outWidth > 0 && opts.outHeight > 0) {
          heightDp = (widthDp * opts.outHeight.toFloat() / opts.outWidth.toFloat()).coerceIn(100f, 540f)
        }
      }
      val item = ImageItem(
        fileName = fileName,
        isSvg = false,
        x = (centerWorld.x - widthDp / 2f).coerceAtLeast(16f),
        y = (centerWorld.y - heightDp / 2f).coerceAtLeast(16f),
        widthDp = widthDp,
        heightDp = heightDp,
        caption = caption,
      )
      updateAndPersistObjects(pageId, _uiState.value.pageObjects.copy(images = _uiState.value.pageObjects.images + item))
    }
  }

  fun insertSvgGraphic(svgContent: String, caption: String, centerWorld: Offset, widthDp: Float = 260f, heightDp: Float = 200f) {
    val pageId = _uiState.value.currentPage?.id ?: return
    val sanitized = SvgSanitizer.sanitize(svgContent)
    val fileName = "svg_${UUID.randomUUID()}.svg"
    viewModelScope.launch {
      withContext(Dispatchers.IO) {
        repository.getMediaFile(notebookId, fileName).writeText(sanitized)
      }
      val item = ImageItem(
        fileName = fileName,
        isSvg = true,
        x = (centerWorld.x - widthDp / 2f).coerceAtLeast(16f),
        y = (centerWorld.y - heightDp / 2f).coerceAtLeast(16f),
        widthDp = widthDp,
        heightDp = heightDp,
        caption = caption,
      )
      updateAndPersistObjects(pageId, _uiState.value.pageObjects.copy(images = _uiState.value.pageObjects.images + item))
    }
  }

  fun insertCustomStamp(stamp: CustomStamp, centerWorld: Offset) {
    insertSvgGraphic(stamp.svgContent, stamp.name, centerWorld, stamp.widthDp, stamp.heightDp)
  }

  fun addCustomPolygon(vertices: List<NormalizedPoint>, centerWorld: Offset) {
    if (vertices.size < 3) return
    val pageId = _uiState.value.currentPage?.id ?: return
    val slot = _uiState.value.currentSlot
    val shape = ShapeItem(
      type = ShapeType.POLYGON,
      x1 = (centerWorld.x - 100f).coerceAtLeast(16f),
      y1 = (centerWorld.y - 100f).coerceAtLeast(16f),
      x2 = centerWorld.x + 100f,
      y2 = centerWorld.y + 100f,
      strokeColorHex = slot.colorHex,
      strokeWidthDp = slot.sizeDp.coerceIn(1.5f, 10f),
      fillColorHex = slot.colorHex,
      fillAlpha = 0.14f,
      points = vertices,
    )
    updateAndPersistObjects(pageId, _uiState.value.pageObjects.copy(shapes = _uiState.value.pageObjects.shapes + shape))
  }

  fun movePolygonVertex(shapeId: String, vertexIdx: Int, newNormX: Float, newNormY: Float) {
    _uiState.update { st ->
      val updatedShapes = st.pageObjects.shapes.map { s ->
        if (s.id != shapeId || vertexIdx !in s.points.indices) s
        else {
          val pts = s.points.toMutableList().apply { set(vertexIdx, NormalizedPoint(newNormX, newNormY)) }
          s.copy(points = pts)
        }
      }
      st.copy(pageObjects = st.pageObjects.copy(shapes = updatedShapes))
    }
  }

  fun moveImage(id: String, dxDp: Float, dyDp: Float) {
    _uiState.update { st ->
      val pageW = st.currentPage?.totalWidthDp ?: 794f
      val pageH = st.currentPage?.totalHeightDp ?: 1123f
      var guideX: Float? = null
      var guideY: Float? = null
      val updated = st.pageObjects.images.map { img ->
        if (img.id != id) img
        else {
          var nx = img.x + dxDp
          var ny = img.y + dyDp
          val cx = pageW / 2f
          if (abs((nx + img.widthDp / 2f) - cx) < 10f) {
            nx = cx - img.widthDp / 2f
            guideX = cx
          }
          val cy = pageH / 2f
          if (abs((ny + img.heightDp / 2f) - cy) < 10f) {
            ny = cy - img.heightDp / 2f
            guideY = cy
          }
          img.copy(x = nx, y = ny)
        }
      }
      st.copy(
        pageObjects = st.pageObjects.copy(images = updated),
        snapGuideXWorld = guideX,
        snapGuideYWorld = guideY,
      )
    }
  }

  fun resizeImage(id: String, dwDp: Float, dhDp: Float) {
    _uiState.update { st ->
      val updated = st.pageObjects.images.map { img ->
        if (img.id != id) img
        else img.copy(
          widthDp = (img.widthDp + dwDp).coerceIn(48f, 1200f),
          heightDp = (img.heightDp + dhDp).coerceIn(48f, 1400f),
        )
      }
      st.copy(pageObjects = st.pageObjects.copy(images = updated))
    }
  }

  fun deleteImage(id: String) {
    val pageId = _uiState.value.currentPage?.id ?: return
    val next = _uiState.value.pageObjects.copy(images = _uiState.value.pageObjects.images.filterNot { it.id == id })
    updateAndPersistObjects(pageId, next)
  }

  fun deleteTextBox(id: String) {
    val pageId = _uiState.value.currentPage?.id ?: return
    val next = _uiState.value.pageObjects.copy(
      textBoxes = _uiState.value.pageObjects.textBoxes.filterNot { it.id == id },
    )
    updateAndPersistObjects(pageId, next)
  }

  fun addStickyNote(title: String, body: String, centerWorld: Offset) {
    val pageId = _uiState.value.currentPage?.id ?: return
    val note = StickyNoteItem(
      x = (centerWorld.x - 60f).coerceAtLeast(20f),
      y = (centerWorld.y - 20f).coerceAtLeast(20f),
      title = title.ifBlank { "付箋メモ" },
      body = body,
      isExpanded = true,
    )
    updateAndPersistObjects(pageId, _uiState.value.pageObjects.copy(stickyNotes = _uiState.value.pageObjects.stickyNotes + note))
  }

  /**
   * Updates sticky note position in memory during drag; call [commitObjectMove] on drag end.
   */
  fun moveStickyNote(id: String, dxDp: Float, dyDp: Float) {
    _uiState.update { st ->
      st.copy(
        pageObjects = st.pageObjects.copy(
          stickyNotes = st.pageObjects.stickyNotes.map {
            if (it.id == id) it.copy(x = it.x + dxDp, y = it.y + dyDp) else it
          },
        ),
      )
    }
  }

  fun toggleStickyExpand(id: String) {
    val pageId = _uiState.value.currentPage?.id ?: return
    val next = _uiState.value.pageObjects.copy(
      stickyNotes = _uiState.value.pageObjects.stickyNotes.map {
        if (it.id == id) it.copy(isExpanded = !it.isExpanded) else it
      },
    )
    updateAndPersistObjects(pageId, next, recordHistory = false)
  }

  fun updateStickyNote(updated: StickyNoteItem) {
    val pageId = _uiState.value.currentPage?.id ?: return
    val next = _uiState.value.pageObjects.copy(
      stickyNotes = _uiState.value.pageObjects.stickyNotes.map { if (it.id == updated.id) updated else it },
    )
    updateAndPersistObjects(pageId, next)
  }

  fun deleteStickyNote(id: String) {
    val pageId = _uiState.value.currentPage?.id ?: return
    val next = _uiState.value.pageObjects.copy(
      stickyNotes = _uiState.value.pageObjects.stickyNotes.filterNot { it.id == id },
    )
    updateAndPersistObjects(pageId, next)
  }

  fun addTable(rows: Int, cols: Int, centerWorld: Offset) {
    val pageId = _uiState.value.currentPage?.id ?: return
    val r = rows.coerceIn(1, 10)
    val c = cols.coerceIn(1, 8)
    val table = TableItem(
      x = (centerWorld.x - (c * 55f)).coerceAtLeast(20f),
      y = (centerWorld.y - (r * 22f)).coerceAtLeast(20f),
      rows = r,
      cols = c,
      cells = List(r * c) { "" },
    )
    updateAndPersistObjects(pageId, _uiState.value.pageObjects.copy(tables = _uiState.value.pageObjects.tables + table))
  }

  /**
   * Updates table position in memory during drag; call [commitObjectMove] on drag end.
   */
  fun moveTable(id: String, dxDp: Float, dyDp: Float) {
    _uiState.update { st ->
      st.copy(
        pageObjects = st.pageObjects.copy(
          tables = st.pageObjects.tables.map {
            if (it.id == id) it.copy(x = it.x + dxDp, y = it.y + dyDp) else it
          },
        ),
      )
    }
  }

  /**
   * Persists [PageObjects] and records an Undo snapshot once an object drag finishes.
   */
  fun commitObjectMove() {
    val state = _uiState.value
    val pageId = state.currentPage?.id ?: return
    _uiState.update { it.copy(snapGuideXWorld = null, snapGuideYWorld = null) }
    pushCurrentPageSnapshot()
    persistObjects(pageId, state.pageObjects)
  }

  fun updateTableCell(tableId: String, row: Int, col: Int, value: String) {
    val pageId = _uiState.value.currentPage?.id ?: return
    val next = _uiState.value.pageObjects.copy(
      tables = _uiState.value.pageObjects.tables.map { tbl ->
        if (tbl.id != tableId) tbl
        else {
          val idx = row * tbl.cols + col
          val updatedCells = tbl.cells.toMutableList()
          while (updatedCells.size < tbl.rows * tbl.cols) updatedCells.add("")
          if (idx in updatedCells.indices) updatedCells[idx] = value
          tbl.copy(cells = updatedCells)
        }
      },
    )
    updateAndPersistObjects(pageId, next)
  }

  fun deleteTable(tableId: String) {
    val pageId = _uiState.value.currentPage?.id ?: return
    val next = _uiState.value.pageObjects.copy(
      tables = _uiState.value.pageObjects.tables.filterNot { it.id == tableId },
    )
    updateAndPersistObjects(pageId, next)
  }

  private fun updateAndPersistObjects(
    pageId: String,
    objects: PageObjects,
    recordHistory: Boolean = true,
  ) {
    _uiState.update { it.copy(pageObjects = objects) }
    if (recordHistory) pushCurrentPageSnapshot()
    persistObjects(pageId, objects)
  }

  // --- Excerpt Bookmarks & Browser-Style Back Button ---

  fun addBookmark(
    label: String,
    centerWorld: Offset,
    targetNotebookId: String? = null,
    webUrl: String? = null,
    isOutlineHeading: Boolean = false,
  ) {
    val state = _uiState.value
    val bookmark = ExcerptBookmark(
      label = label.ifBlank { if (isOutlineHeading) "見出し P.${state.currentPageIndex + 1}" else "抜粋 P.${state.currentPageIndex + 1}" },
      pageIndex = state.currentPageIndex,
      worldX = centerWorld.x,
      worldY = centerWorld.y,
      targetNotebookId = targetNotebookId,
      webUrl = webUrl,
      isOutlineHeading = isOutlineHeading,
    )
    _uiState.update {
      it.copy(
        bookmarks = it.bookmarks + bookmark,
        statusMessage = "登録しました: ${bookmark.label}",
      )
    }
    persistDocument()
  }

  fun jumpToBookmark(
    bookmark: ExcerptBookmark,
    viewportWidthPx: Float,
    viewportHeightPx: Float,
    density: Float,
  ) {
    val state = _uiState.value
    val origin = JumpOrigin(pageIndex = state.currentPageIndex, camera = state.camera)
    val nextStack = (state.jumpBackStack + origin).takeLast(10)
    val targetCamera = state.camera.centerOnWorldPoint(
      world = Offset(bookmark.worldX, bookmark.worldY),
      viewportWidthPx = viewportWidthPx,
      viewportHeightPx = viewportHeightPx,
      density = density,
    )
    if (bookmark.pageIndex != state.currentPageIndex) {
      _uiState.update { it.copy(jumpBackStack = nextStack) }
      selectPage(bookmark.pageIndex, targetCamera = targetCamera)
    } else {
      _uiState.update { it.copy(jumpBackStack = nextStack, camera = targetCamera) }
    }
  }

  fun navigateBackFromJump() {
    val state = _uiState.value
    val target = state.jumpBackStack.lastOrNull() ?: return
    val remainingStack = state.jumpBackStack.dropLast(1)
    if (target.pageIndex != state.currentPageIndex) {
      _uiState.update { it.copy(jumpBackStack = remainingStack) }
      selectPage(target.pageIndex, targetCamera = target.camera)
    } else {
      _uiState.update {
        it.copy(
          jumpBackStack = remainingStack,
          camera = target.camera,
        )
      }
    }
  }

  fun deleteBookmark(id: String) {
    _uiState.update { it.copy(bookmarks = it.bookmarks.filterNot { b -> b.id == id }) }
    persistDocument()
  }

  // --- Page Margins (Expansion & Trimming) ---

  fun updatePageMargin(margin: PageMargin) {
    val state = _uiState.value
    val idx = state.currentPageIndex
    val page = state.pages.getOrNull(idx) ?: return
    val clamped = PageMargin(
      leftDp = margin.leftDp.coerceIn(-120f, 400f),
      topDp = margin.topDp.coerceIn(-120f, 400f),
      rightDp = margin.rightDp.coerceIn(-120f, 400f),
      bottomDp = margin.bottomDp.coerceIn(-120f, 400f),
    )
    if (clamped == page.margin) return

    // Keep existing annotations aligned with the PDF/page origin when left/top margins change
    val deltaX = clamped.leftDp - page.margin.leftDp
    val deltaY = clamped.topDp - page.margin.topDp

    val updatedStrokes = if (deltaX != 0f || deltaY != 0f) {
      state.layerStrokes.mapValues { (layerId, strokes) ->
        val translated = StrokeTransform.translateStrokes(strokes, deltaX, deltaY)
        persistLayer(page.id, layerId, translated)
        translated
      }
    } else {
      state.layerStrokes
    }

    val updatedObjects = if (deltaX != 0f || deltaY != 0f) {
      StrokeTransform.translateObjects(state.pageObjects, deltaX, deltaY).also {
        persistObjects(page.id, it)
      }
    } else {
      state.pageObjects
    }

    val updatedBookmarks = if (deltaX != 0f || deltaY != 0f) {
      state.bookmarks.map { bm ->
        if (bm.pageIndex == idx) bm.copy(worldX = bm.worldX + deltaX, worldY = bm.worldY + deltaY) else bm
      }
    } else {
      state.bookmarks
    }

    val updatedPages = state.pages.toMutableList().apply {
      set(idx, page.copy(margin = clamped))
    }
    _uiState.update {
      it.copy(
        pages = updatedPages,
        layerStrokes = updatedStrokes,
        pageObjects = updatedObjects,
        bookmarks = updatedBookmarks,
      )
    }
    clearLassoSelection()
    pushCurrentPageSnapshot()
    persistDocument()
  }

  // --- Layers & Pages ---

  fun selectLayer(layerId: String) {
    val state = _uiState.value
    if (state.activeLayerId == layerId) return
    _uiState.update { it.copy(activeLayerId = layerId) }
    clearLassoSelection()
  }

  fun addLayer() {
    val state = _uiState.value
    val pageIndex = state.currentPageIndex
    val page = state.pages.getOrNull(pageIndex) ?: return
    if (page.layers.size >= PageMeta.MAX_LAYERS) return

    val newLayer = LayerMeta(name = "レイヤー ${page.layers.size + 1}")
    val updatedPage = page.copy(layers = page.layers + newLayer)
    val updatedPages = state.pages.toMutableList().apply { set(pageIndex, updatedPage) }
    val updatedStrokes = state.layerStrokes + (newLayer.id to emptyList())

    _uiState.update {
      it.copy(
        pages = updatedPages,
        activeLayerId = newLayer.id,
        layerStrokes = updatedStrokes,
      )
    }
    pushCurrentPageSnapshot()
    persistDocument()
  }

  fun toggleLayerVisibility(layerId: String) {
    updateLayerMeta(layerId) { it.copy(isVisible = !it.isVisible) }
  }

  fun toggleLayerLock(layerId: String) {
    updateLayerMeta(layerId) { it.copy(isLocked = !it.isLocked) }
  }

  fun setLayerOpacity(layerId: String, opacity: Float) {
    updateLayerMeta(layerId) { it.copy(opacity = opacity.coerceIn(0.05f, 1f)) }
  }

  fun deleteLayer(layerId: String) {
    val state = _uiState.value
    val pageIndex = state.currentPageIndex
    val page = state.pages.getOrNull(pageIndex) ?: return
    if (page.layers.size <= 1) return

    val targetLayer = page.layers.firstOrNull { it.id == layerId } ?: return
    val targetStrokes = state.layerStrokes[layerId].orEmpty()
    historyManager.lastDeletedLayer = DeletedLayerBackup(page.id, targetLayer, targetStrokes)

    val remaining = page.layers.filterNot { it.id == layerId }
    val updatedPage = page.copy(layers = remaining)
    val updatedPages = state.pages.toMutableList().apply { set(pageIndex, updatedPage) }
    val nextActiveId = if (state.activeLayerId == layerId) remaining.last().id else state.activeLayerId
    val nextStrokes = state.layerStrokes - layerId

    _uiState.update {
      it.copy(
        pages = updatedPages,
        activeLayerId = nextActiveId,
        layerStrokes = nextStrokes,
        canRestoreLayer = true,
      )
    }
    resetPageHistory(updatedPage, nextActiveId, nextStrokes, state.pageObjects)
    persistDocument()
  }

  fun restoreLastDeletedLayer() {
    val backup = historyManager.lastDeletedLayer ?: return
    val state = _uiState.value
    val pageIndex = state.pages.indexOfFirst { it.id == backup.pageId }
    if (pageIndex < 0) return
    val page = state.pages[pageIndex]
    if (page.layers.size >= PageMeta.MAX_LAYERS) return

    historyManager.lastDeletedLayer = null
    val updatedPage = page.copy(layers = page.layers + backup.layer)
    val updatedPages = state.pages.toMutableList().apply { set(pageIndex, updatedPage) }

    if (state.currentPageIndex == pageIndex) {
      val updatedStrokes = state.layerStrokes + (backup.layer.id to backup.strokes)
      _uiState.update {
        it.copy(
          pages = updatedPages,
          activeLayerId = backup.layer.id,
          layerStrokes = updatedStrokes,
          canRestoreLayer = false,
        )
      }
      resetPageHistory(updatedPage, backup.layer.id, updatedStrokes, state.pageObjects)
      persistLayer(backup.pageId, backup.layer.id, backup.strokes)
    } else {
      _uiState.update {
        it.copy(
          pages = updatedPages,
          canRestoreLayer = false,
        )
      }
      persistLayer(backup.pageId, backup.layer.id, backup.strokes)
      selectPage(pageIndex, preferredActiveLayerId = backup.layer.id)
    }
  }

  private fun updateLayerMeta(layerId: String, transform: (LayerMeta) -> LayerMeta) {
    val state = _uiState.value
    val pageIndex = state.currentPageIndex
    val page = state.pages.getOrNull(pageIndex) ?: return
    val updatedLayers = page.layers.map { if (it.id == layerId) transform(it) else it }
    val updatedPages = state.pages.toMutableList().apply {
      set(pageIndex, page.copy(layers = updatedLayers))
    }
    _uiState.update { it.copy(pages = updatedPages) }
    persistDocument()
  }

  fun addPage() {
    val state = _uiState.value
    val meta = state.meta
    val baseW = if (meta?.paperOrientation == com.mynote.app.data.PaperOrientation.LANDSCAPE) {
      meta.paperSize.heightDp
    } else {
      meta?.paperSize?.widthDp ?: PageMeta.DEFAULT_PAGE_WIDTH_DP
    }
    val baseH = if (meta?.paperOrientation == com.mynote.app.data.PaperOrientation.LANDSCAPE) {
      meta.paperSize.widthDp
    } else {
      meta?.paperSize?.heightDp ?: PageMeta.DEFAULT_PAGE_HEIGHT_DP
    }
    val newPage = PageMeta(
      id = UUID.randomUUID().toString(),
      widthDp = baseW,
      heightDp = baseH,
      layers = listOf(LayerMeta(name = "レイヤー 1")),
    )
    val insertIndex = (state.currentPageIndex + 1).coerceAtMost(state.pages.size)
    val updatedPages = state.pages.toMutableList().apply { add(insertIndex, newPage) }
    val shiftedBookmarks = state.bookmarks.map { bm ->
      if (bm.pageIndex >= insertIndex) bm.copy(pageIndex = bm.pageIndex + 1) else bm
    }
    val shiftedClips = state.audioClips.map { clip ->
      if (clip.pageIndex >= insertIndex) clip.copy(pageIndex = clip.pageIndex + 1) else clip
    }
    val shiftedJumpBack = state.jumpBackStack.map { origin ->
      if (origin.pageIndex >= insertIndex) origin.copy(pageIndex = origin.pageIndex + 1) else origin
    }
    val layerId = newPage.layers.first().id
    val emptyStrokes = mapOf(layerId to emptyList<TimedStroke>())
    val emptyObjects = PageObjects()

    _uiState.update {
      it.copy(
        pages = updatedPages,
        bookmarks = shiftedBookmarks,
        audioClips = shiftedClips,
        jumpBackStack = shiftedJumpBack,
        currentPageIndex = insertIndex,
        activeLayerId = layerId,
        layerStrokes = emptyStrokes,
        pageObjects = emptyObjects,
        pdfBitmap = null,
      )
    }
    clearLassoSelection()
    resetPageHistory(newPage, layerId, emptyStrokes, emptyObjects)
    persistDocument()
  }

  /**
   * Adds or jumps to Page 0 Cover Page so users can hand-decorate the notebook cover (Spec Item 30).
   */
  fun openOrAddCoverPage() {
    val state = _uiState.value
    val existingIdx = state.pages.indexOfFirst { it.isCoverPage }
    if (existingIdx >= 0) {
      selectPage(existingIdx)
      return
    }
    val coverPage = PageMeta(
      id = UUID.randomUUID().toString(),
      layers = listOf(LayerMeta(name = "表紙デコレイヤー")),
      templateOverride = PaperTemplate.BLANK,
      backgroundColorHex = state.meta?.coverColorHex ?: 0xFF3949AB,
      isCoverPage = true,
    )
    val updatedPages = listOf(coverPage) + state.pages
    val shiftedBookmarks = state.bookmarks.map { it.copy(pageIndex = it.pageIndex + 1) }
    val shiftedClips = state.audioClips.map { it.copy(pageIndex = it.pageIndex + 1) }
    val layerId = coverPage.layers.first().id
    val emptyStrokes = mapOf(layerId to emptyList<TimedStroke>())
    val emptyObjects = PageObjects(
      textBoxes = listOf(
        TextBoxItem(
          x = 80f,
          y = 140f,
          widthDp = 620f,
          text = state.meta?.title ?: "MyNote",
          fontSizeSp = 32f,
          textColorHex = 0xFFFFFFFFL,
        ),
      ),
    )
    _uiState.update {
      it.copy(
        pages = updatedPages,
        bookmarks = shiftedBookmarks,
        audioClips = shiftedClips,
        currentPageIndex = 0,
        activeLayerId = layerId,
        layerStrokes = emptyStrokes,
        pageObjects = emptyObjects,
        pdfBitmap = null,
        statusMessage = "0ページ目（表紙デコ）を作成しました",
      )
    }
    persistenceQueue.trySend { repository.savePageObjects(notebookId, coverPage.id, emptyObjects) }
    resetPageHistory(coverPage, layerId, emptyStrokes, emptyObjects)
    persistDocument()
  }

  /**
   * Page deletion with soft recovery trash ([EditorUiState.deletedPages], Spec Item 8).
   */
  fun deletePage(index: Int) {
    val state = _uiState.value
    if (state.pages.size <= 1 || index !in state.pages.indices) {
      _uiState.update { it.copy(statusMessage = "最後の1ページは削除できません") }
      return
    }
    val removed = state.pages[index]
    val nextPages = state.pages.toMutableList().apply { removeAt(index) }
    val nextDeleted = (state.deletedPages + removed).takeLast(20)
    val nextIdx = state.currentPageIndex.coerceAtMost(nextPages.lastIndex)
    _uiState.update {
      it.copy(
        pages = nextPages,
        deletedPages = nextDeleted,
        statusMessage = "ページを削除しました（一覧から復元できます）",
      )
    }
    persistDocument()
    selectPage(nextIdx, forceReload = true)
  }

  fun restoreDeletedPage(pageId: String) {
    val state = _uiState.value
    val target = state.deletedPages.firstOrNull { it.id == pageId } ?: return
    val nextDeleted = state.deletedPages.filterNot { it.id == pageId }
    val nextPages = state.pages + target
    _uiState.update {
      it.copy(
        pages = nextPages,
        deletedPages = nextDeleted,
        statusMessage = "ページを復元しました",
      )
    }
    persistDocument()
    selectPage(nextPages.lastIndex, forceReload = true)
  }

  fun duplicatePage(index: Int) {
    val state = _uiState.value
    val src = state.pages.getOrNull(index) ?: return
    val newLayers = src.layers.map { l ->
      LayerMeta(name = l.name, isVisible = l.isVisible, opacity = l.opacity, isLocked = l.isLocked)
    }
    val copyPage = src.copy(id = UUID.randomUUID().toString(), layers = newLayers)
    val nextPages = state.pages.toMutableList().apply { add(index + 1, copyPage) }
    viewModelScope.launch {
      repository.copyPageAssets(notebookId, src, copyPage)
      _uiState.update { it.copy(pages = nextPages, statusMessage = "ページを複製しました") }
      persistDocument()
      selectPage(index + 1, forceReload = true)
    }
  }

  fun reorderPage(fromIdx: Int, toIdx: Int) {
    val state = _uiState.value
    if (fromIdx !in state.pages.indices || toIdx !in state.pages.indices || fromIdx == toIdx) return
    val moved = state.pages.toMutableList()
    val item = moved.removeAt(fromIdx)
    moved.add(toIdx, item)
    val currentId = state.currentPage?.id
    val newCurIdx = moved.indexOfFirst { it.id == currentId }.coerceAtLeast(0)
    _uiState.update { it.copy(pages = moved, currentPageIndex = newCurIdx) }
    persistDocument()
  }

  fun selectPage(
    index: Int,
    targetCamera: CanvasCamera? = null,
    preferredActiveLayerId: String? = null,
    forceReload: Boolean = false,
  ) {
    val state = _uiState.value
    val meta = state.meta ?: return
    if (index !in state.pages.indices) return
    if (!forceReload && index == state.currentPageIndex) {
      pageLoadJob?.cancel()
      if (targetCamera != null) {
        _uiState.update { it.copy(camera = targetCamera) }
      }
      return
    }
    val targetPage = state.pages[index]
    pageLoadJob?.cancel()
    pageLoadJob = viewModelScope.launch {
      val drained = CompletableDeferred<Unit>()
      if (!persistenceQueue.trySend { drained.complete(Unit) }.isSuccess) {
        drained.complete(Unit)
      }
      drained.await()

      val loadedStrokes = loadPageStrokes(targetPage)
      val loadedObjects = repository.loadPageObjects(notebookId, targetPage.id)
      val pdfBmp = loadPdfBitmapIfNeeded(meta, targetPage)
      val spreadNextBmp = if (state.pageLayoutMode == PageLayoutMode.TWO_PAGE_SPREAD) {
        state.pages.getOrNull(index + 1)?.let { loadPdfBitmapIfNeeded(meta, it) }
      } else null
      val resolvedLayerId = preferredActiveLayerId
        ?.takeIf { id -> targetPage.layers.any { it.id == id } }
        ?: targetPage.layers.firstOrNull()?.id.orEmpty()
      _uiState.update {
        it.copy(
          currentPageIndex = index,
          activeLayerId = resolvedLayerId,
          layerStrokes = loadedStrokes,
          pageObjects = loadedObjects,
          pdfBitmap = pdfBmp,
          spreadNextPdfBitmap = spreadNextBmp,
          camera = targetCamera ?: it.camera,
        )
      }
      clearLassoSelection()
      resetPageHistory(targetPage, resolvedLayerId, loadedStrokes, loadedObjects)
      prefetchAdjacentPdfPages(meta, state.pages, index)
    }
  }

  // --- Pomodoro Focus Timer & Stopwatch (Spec Item 6 + Heatmap Tracking) ---

  fun toggleTimerVisible() {
    _uiState.update { it.copy(pomodoro = it.pomodoro.copy(isVisible = !it.pomodoro.isVisible)) }
  }

  fun toggleTimerStopwatchMode() {
    timerJob?.cancel()
    _uiState.update {
      it.copy(
        pomodoro = it.pomodoro.copy(
          isRunning = false,
          isStopwatchMode = !it.pomodoro.isStopwatchMode,
        ),
      )
    }
  }

  fun toggleTimerRunning() {
    val running = !_uiState.value.pomodoro.isRunning
    _uiState.update { it.copy(pomodoro = it.pomodoro.copy(isRunning = running)) }
    if (running) {
      timerJob?.cancel()
      var secondsTicked = 0
      timerJob = viewModelScope.launch {
        while (isActive && _uiState.value.pomodoro.isRunning) {
          delay(1000L)
          secondsTicked++
          if (secondsTicked % 60 == 0) {
            persistenceQueue.trySend { repository.recordStudyActivity(focusMinutesDelta = 1) }
          }
          _uiState.update { st ->
            val p = st.pomodoro
            val next = if (p.isStopwatchMode) {
              p.copy(elapsedStopwatchSeconds = p.elapsedStopwatchSeconds + 1)
            } else if (p.remainingSeconds > 0) {
              p.copy(remainingSeconds = p.remainingSeconds - 1)
            } else {
              p.copy(overtimeSeconds = p.overtimeSeconds + 1)
            }
            st.copy(pomodoro = next)
          }
        }
      }
    } else {
      timerJob?.cancel()
    }
  }

  fun resetTimer(minutes: Int = _uiState.value.pomodoro.presetMinutes) {
    timerJob?.cancel()
    val safeMin = minutes.coerceIn(1, 120)
    _uiState.update {
      it.copy(
        pomodoro = it.pomodoro.copy(
          isRunning = false,
          presetMinutes = safeMin,
          remainingSeconds = safeMin * 60,
          overtimeSeconds = 0,
          elapsedStopwatchSeconds = 0,
        ),
      )
    }
  }

  // --- Audio Recording & Audio-to-Ink Sync ---

  fun toggleAudioRecording() {
    val state = _uiState.value
    if (state.audioState.isRecording) {
      val finished = audioSyncManager.stopRecording()
      if (finished == null) {
        _uiState.update { it.copy(statusMessage = "録音が短すぎるか保存できませんでした") }
        return
      }
      val clip = AudioClipMeta(
        title = "録音 ${state.audioClips.size + 1} (P.${state.currentPageIndex + 1})",
        fileName = finished.file.name,
        pageIndex = state.currentPageIndex,
        startedAtMs = finished.startedAtMs,
        durationMs = finished.durationMs,
      )
      _uiState.update {
        it.copy(
          audioClips = it.audioClips + clip,
          statusMessage = "録音を保存しました（Audio-to-Ink 複数ページ同期対応）",
        )
      }
      val recMins = (finished.durationMs / 60_000L).toInt().coerceAtLeast(1)
      persistenceQueue.trySend { repository.recordStudyActivity(recordingMinutesDelta = recMins) }
      persistDocument()
    } else {
      val fileName = "rec_${System.currentTimeMillis()}.m4a"
      val file = repository.getAudioFile(notebookId, fileName)
      try {
        audioSyncManager.startRecording(file)
      } catch (e: Exception) {
        _uiState.update { it.copy(statusMessage = "録音開始エラー: ${e.message}") }
      }
    }
  }

  /**
   * Imports external MP3 / M4A / WAV audio files into this notebook for playback & Gemini AI
   * transcription (Spec Item 6).
   */
  fun importAudioFile(context: Context, uri: Uri) {
    val state = _uiState.value
    viewModelScope.launch {
      val origName = resolveUriFileName(context, uri)
      val ext = origName.substringAfterLast('.', "m4a").lowercase(Locale.ROOT)
      val targetName = "imp_${System.currentTimeMillis()}.$ext"
      val targetFile = repository.getAudioFile(notebookId, targetName)
      val durationMs = withContext(Dispatchers.IO) {
        try {
          context.contentResolver.openInputStream(uri)?.use { inp ->
            targetFile.outputStream().use { out -> inp.copyTo(out) }
          }
          val mmr = MediaMetadataRetriever()
          try {
            mmr.setDataSource(targetFile.absolutePath)
            mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 60_000L
          } finally {
            runCatching { mmr.release() }
          }
        } catch (_: Exception) {
          -1L
        }
      }
      if (durationMs < 0L || !targetFile.exists() || targetFile.length() <= 0L) {
        _uiState.update { it.copy(statusMessage = "音声ファイルの取り込みに失敗しました") }
        return@launch
      }
      val clip = AudioClipMeta(
        title = origName.substringBeforeLast('.').ifBlank { "外部音声" },
        fileName = targetFile.name,
        pageIndex = state.currentPageIndex,
        startedAtMs = System.currentTimeMillis() - durationMs,
        durationMs = durationMs,
      )
      _uiState.update {
        it.copy(
          audioClips = it.audioClips + clip,
          statusMessage = "外部音声「${clip.title}」を取り込みました",
        )
      }
      persistDocument()
    }
  }

  /**
   * Bidirectional Audio-to-Ink Sync: tapping any synchronized stroke jumps audio playback directly
   * to the exact moment it was written (Spec Item 22).
   */
  fun seekAudioByStrokeTimestamp(strokeTimestampMs: Long) {
    val state = _uiState.value
    val activeClip = state.audioClips.firstOrNull { it.id == state.audioState.activeClipId }
    val matchingClip = activeClip?.takeIf {
      strokeTimestampMs in it.startedAtMs..(it.startedAtMs + it.durationMs + 5_000L)
    } ?: state.audioClips.firstOrNull {
      strokeTimestampMs in it.startedAtMs..(it.startedAtMs + it.durationMs + 5_000L)
    } ?: return

    val offsetMs = (strokeTimestampMs - matchingClip.startedAtMs).coerceIn(0L, matchingClip.durationMs)
    if (matchingClip.id == state.audioState.activeClipId) {
      audioSyncManager.seekTo(offsetMs)
    } else {
      val file = repository.getAudioFile(notebookId, matchingClip.fileName)
      audioSyncManager.playClip(matchingClip.id, file, startAtMs = offsetMs)
    }
    val sec = offsetMs / 1000L
    _uiState.update {
      it.copy(statusMessage = "筆跡から「${matchingClip.title}」の ${sec}秒へシークしました")
    }
  }

  fun playAudioClip(clip: AudioClipMeta) {
    val file = repository.getAudioFile(notebookId, clip.fileName)
    audioSyncManager.playClip(clip.id, file)
  }

  fun toggleAudioPause() {
    audioSyncManager.togglePauseResume()
  }

  fun seekAudio(positionMs: Long) {
    audioSyncManager.seekTo(positionMs)
  }

  fun stopAudioPlayback() {
    audioSyncManager.stopPlayback()
  }

  fun deleteAudioClip(clipId: String) {
    val clip = _uiState.value.audioClips.firstOrNull { it.id == clipId } ?: return
    if (_uiState.value.audioState.activeClipId == clipId) {
      audioSyncManager.stopPlayback()
    }
    _uiState.update {
      it.copy(audioClips = it.audioClips.filterNot { c -> c.id == clipId })
    }
    viewModelScope.launch(Dispatchers.IO) {
      repository.getAudioFile(notebookId, clip.fileName).delete()
    }
    persistDocument()
  }

  // --- Gemini AI (Transcription, Summary, OCR, LaTeX Math, Q&A) ---

  fun transcribeAndSummarizeClip(clip: AudioClipMeta) {
    val settings = _uiState.value.settings
    val audioFile = repository.getAudioFile(notebookId, clip.fileName)
    viewModelScope.launch {
      _uiState.update { it.copy(aiBusy = true, aiResponseText = null) }
      val result = GeminiApiClient.transcribeAndSummarizeAudio(
        apiKey = settings.geminiApiKey,
        model = settings.geminiModel,
        audioFile = audioFile,
      )
      result.onSuccess { ai ->
        _uiState.update { st ->
          val updatedClips = st.audioClips.map {
            if (it.id == clip.id) it.copy(transcript = ai.transcript, aiSummary = ai.summary) else it
          }
          st.copy(
            aiBusy = false,
            audioClips = updatedClips,
            aiResponseText = "【要約】\n${ai.summary}\n\n【文字起こし】\n${ai.transcript}",
          )
        }
        persistDocument()
      }.onFailure { err ->
        _uiState.update {
          it.copy(aiBusy = false, aiResponseText = "エラー: ${err.message}")
        }
      }
    }
  }

  fun runAiPageAnalysis(prompt: String) {
    val state = _uiState.value
    val meta = state.meta ?: return
    val page = state.currentPage ?: return
    viewModelScope.launch {
      _uiState.update { it.copy(aiBusy = true, aiResponseText = null) }
      val bitmap = PdfHelper.renderPageToBitmap(
        repository = repository,
        notebookId = notebookId,
        meta = meta,
        page = page,
        scalePxPerDp = 1.4f,
        includeBackground = true,
        includeTapes = false,
      )
      val result = try {
        GeminiApiClient.analyzePageImage(
          apiKey = state.settings.geminiApiKey,
          model = state.settings.geminiModel,
          bitmap = bitmap,
          instruction = prompt,
        )
      } finally {
        bitmap.recycle()
      }
      result.onSuccess { answer ->
        _uiState.update { it.copy(aiBusy = false, aiResponseText = answer) }
      }.onFailure { err ->
        _uiState.update { it.copy(aiBusy = false, aiResponseText = "エラー: ${err.message}") }
      }
    }
  }

  // --- Gemini GenAI Studio (Nano Banana Images, Sketch-to-Illustration, SVG Diagrams/Templates, Quiz/Anki) ---

  fun generateAiImageAndInsert(prompt: String, centerWorld: Offset) {
    val settings = _uiState.value.settings
    viewModelScope.launch {
      _uiState.update { it.copy(aiBusy = true) }
      GeminiApiClient.generateImage(
        apiKey = settings.geminiApiKey,
        model = settings.imageGenModel,
        prompt = prompt,
      ).onSuccess { bytes ->
        _uiState.update { it.copy(aiBusy = false, statusMessage = "Gemini画像をノートに挿入しました") }
        insertImageBytes(bytes, caption = prompt.take(24), centerWorld = centerWorld)
      }.onFailure { err ->
        _uiState.update { it.copy(aiBusy = false, statusMessage = err.message) }
      }
    }
  }

  fun polishPageSketchWithAi(prompt: String, centerWorld: Offset) {
    val state = _uiState.value
    val meta = state.meta ?: return
    val page = state.currentPage ?: return
    viewModelScope.launch {
      _uiState.update { it.copy(aiBusy = true) }
      val sketch = PdfHelper.renderPageToBitmap(repository, notebookId, meta, page, scalePxPerDp = 1.1f)
      val res = try {
        GeminiApiClient.generateImage(
          apiKey = state.settings.geminiApiKey,
          model = state.settings.imageGenModel,
          prompt = "この手書きラフスケッチを元にした見やすく美しい清書イラストを生成してください: $prompt",
          referenceSketch = sketch,
        )
      } finally {
        sketch.recycle()
      }
      res.onSuccess { bytes ->
        _uiState.update { it.copy(aiBusy = false, statusMessage = "手書きラフを清書して挿入しました") }
        insertImageBytes(bytes, caption = "清書イラスト", centerWorld = centerWorld)
      }.onFailure { err ->
        _uiState.update { it.copy(aiBusy = false, statusMessage = err.message) }
      }
    }
  }

  fun generateAiSvgAndInsert(prompt: String, centerWorld: Offset) {
    val settings = _uiState.value.settings
    viewModelScope.launch {
      _uiState.update { it.copy(aiBusy = true) }
      GeminiApiClient.generateSvg(settings.geminiApiKey, settings.geminiModel, prompt, isPaperTemplate = false)
        .onSuccess { svg ->
          _uiState.update { it.copy(aiBusy = false, statusMessage = "SVGベクター図解を挿入しました") }
          insertSvgGraphic(svg, caption = prompt.take(24), centerWorld = centerWorld)
        }
        .onFailure { err ->
          _uiState.update { it.copy(aiBusy = false, statusMessage = err.message) }
        }
    }
  }

  fun generateAiPaperTemplate(prompt: String) {
    val settings = _uiState.value.settings
    viewModelScope.launch {
      _uiState.update { it.copy(aiBusy = true) }
      GeminiApiClient.generateSvg(settings.geminiApiKey, settings.geminiModel, prompt, isPaperTemplate = true)
        .onSuccess { svg ->
          applyCustomSvgTemplateToPage(svg)
          saveCustomTemplate(name = prompt.take(18).ifBlank { "AIテンプレート" }, svgContent = svg)
          _uiState.update { it.copy(aiBusy = false, statusMessage = "AIカスタム用紙テンプレートを適用・保存しました") }
        }
        .onFailure { err ->
          _uiState.update { it.copy(aiBusy = false, statusMessage = err.message) }
        }
    }
  }

  fun generateQuizFromPage() {
    val state = _uiState.value
    val meta = state.meta ?: return
    val page = state.currentPage ?: return
    val tapeLabels = state.pageObjects.tapes.mapNotNull { it.label.takeIf(String::isNotBlank) }
    viewModelScope.launch {
      _uiState.update { it.copy(aiBusy = true, aiResponseText = null, generatedQuizCsv = null) }
      val bmp = PdfHelper.renderPageToBitmap(repository, notebookId, meta, page, scalePxPerDp = 1.4f, includeTapes = false)
      val res = try {
        GeminiApiClient.generateQuizAndAnkiCsv(state.settings.geminiApiKey, state.settings.geminiModel, bmp, tapeLabels)
      } finally {
        bmp.recycle()
      }
      res.onSuccess { quiz ->
        _uiState.update {
          it.copy(
            aiBusy = false,
            aiResponseText = quiz.summaryQa,
            generatedQuizCsv = quiz.ankiCsv,
            statusMessage = "一問一答＆Anki CSVを生成しました",
          )
        }
      }.onFailure { err ->
        _uiState.update { it.copy(aiBusy = false, aiResponseText = "エラー: ${err.message}") }
      }
    }
  }

  // --- In-Note Search & Replace (Spec Item 13) ---

  fun searchInNotebook(query: String) {
    val clean = query.trim()
    if (clean.isEmpty()) {
      _uiState.update { it.copy(searchResults = emptyList()) }
      return
    }
    val state = _uiState.value
    viewModelScope.launch {
      val hits = withContext(Dispatchers.IO) {
        val out = mutableListOf<InNoteSearchHit>()
        state.pages.forEachIndexed { idx, p ->
          val objs = if (idx == state.currentPageIndex) state.pageObjects else repository.loadPageObjects(notebookId, p.id)
          objs.textBoxes.forEach { tb ->
            if (tb.text.contains(clean, ignoreCase = true)) {
              out.add(InNoteSearchHit(idx, "テキスト", tb.text.take(60)))
            }
          }
          objs.stickyNotes.forEach { sn ->
            if (sn.title.contains(clean, ignoreCase = true) || sn.body.contains(clean, ignoreCase = true)) {
              out.add(InNoteSearchHit(idx, "付箋: ${sn.title}", sn.body.ifBlank { sn.title }.take(60)))
            }
          }
          objs.tables.forEach { tbl ->
            tbl.cells.firstOrNull { it.contains(clean, ignoreCase = true) }?.let { match ->
              out.add(InNoteSearchHit(idx, "表セル", match.take(60)))
            }
          }
          if (p.recognizedHandwritingText.contains(clean, ignoreCase = true)) {
            out.add(InNoteSearchHit(idx, "手書き認識インデックス", p.recognizedHandwritingText.take(60)))
          }
        }
        state.audioClips.forEach { clip ->
          if (clip.transcript.contains(clean, ignoreCase = true)) {
            out.add(InNoteSearchHit(clip.pageIndex.coerceIn(0, state.pages.lastIndex), "音声文字起こし: ${clip.title}", clip.transcript.take(60)))
          }
        }
        out
      }
      _uiState.update { it.copy(searchResults = hits) }
    }
  }

  fun replaceInNotebook(findText: String, replaceText: String) {
    if (findText.isEmpty()) return
    val state = _uiState.value
    viewModelScope.launch {
      var replacedCount = 0
      state.pages.forEachIndexed { idx, p ->
        val objs = if (idx == state.currentPageIndex) state.pageObjects else repository.loadPageObjects(notebookId, p.id)
        var pageChanged = false
        val newTextBoxes = objs.textBoxes.map { tb ->
          if (tb.text.contains(findText)) {
            pageChanged = true
            replacedCount++
            tb.copy(text = tb.text.replace(findText, replaceText))
          } else tb
        }
        val newStickies = objs.stickyNotes.map { sn ->
          if (sn.title.contains(findText) || sn.body.contains(findText)) {
            pageChanged = true
            replacedCount++
            sn.copy(title = sn.title.replace(findText, replaceText), body = sn.body.replace(findText, replaceText))
          } else sn
        }
        val newTables = objs.tables.map { tbl ->
          val newCells = tbl.cells.map { c ->
            if (c.contains(findText)) {
              pageChanged = true
              replacedCount++
              c.replace(findText, replaceText)
            } else c
          }
          tbl.copy(cells = newCells)
        }
        if (pageChanged) {
          val updated = objs.copy(textBoxes = newTextBoxes, stickyNotes = newStickies, tables = newTables)
          if (idx == state.currentPageIndex) {
            _uiState.update { it.copy(pageObjects = updated) }
          }
          repository.savePageObjects(notebookId, p.id, updated)
        }
      }
      searchInNotebook(replaceText)
      _uiState.update { it.copy(statusMessage = "${replacedCount}箇所を置換しました") }
    }
  }

  fun clearWebSearchQuery() {
    _uiState.update { it.copy(webSearchInitialQuery = null) }
  }

  fun openWebSearch(query: String) {
    _uiState.update { it.copy(webSearchInitialQuery = query.ifBlank { _uiState.value.meta?.title ?: "" }) }
  }

  // --- Export: Markdown, Anki CSV, Timelapse GIF/MP4 (Spec Items 24, 34) ---

  fun exportMarkdown(outputStream: OutputStream, onDone: (Boolean) -> Unit) {
    val doc = snapshotCurrentDocument() ?: run {
      onDone(false)
      return
    }
    viewModelScope.launch {
      try {
        val md = PdfHelper.exportNotebookToMarkdown(repository, doc)
        withContext(Dispatchers.IO) {
          outputStream.use { it.write(md.toByteArray(Charsets.UTF_8)) }
        }
        _uiState.update { it.copy(statusMessage = "Markdown (.md) を書き出しました") }
        onDone(true)
      } catch (e: Exception) {
        _uiState.update { it.copy(statusMessage = "Markdown書き出し失敗: ${e.message}") }
        onDone(false)
      }
    }
  }

  fun exportAnkiCsv(outputStream: OutputStream, onDone: (Boolean) -> Unit) {
    val csv = _uiState.value.generatedQuizCsv
    if (csv.isNullOrBlank()) {
      _uiState.update { it.copy(statusMessage = "先にGeminiクイズ＆Anki生成を実行してください") }
      onDone(false)
      return
    }
    viewModelScope.launch {
      try {
        withContext(Dispatchers.IO) {
          outputStream.use { it.write(csv.toByteArray(Charsets.UTF_8)) }
        }
        _uiState.update { it.copy(statusMessage = "Anki CSV を書き出しました") }
        onDone(true)
      } catch (e: Exception) {
        _uiState.update { it.copy(statusMessage = "CSV書き出し失敗: ${e.message}") }
        onDone(false)
      }
    }
  }

  fun exportTimelapseGif(outputStream: OutputStream, onDone: (Boolean) -> Unit) {
    val page = _uiState.value.currentPage ?: run { onDone(false); return }
    val allStrokes = _uiState.value.layerStrokes.values.flatten()
    viewModelScope.launch {
      val res = outputStream.use { out ->
        TimelapseExporter.exportGif(page.totalWidthDp, page.totalHeightDp, allStrokes, out)
      }
      res.onSuccess {
        _uiState.update { it.copy(statusMessage = "手書きタイムラプスGIFを書き出しました") }
        onDone(true)
      }.onFailure { err ->
        _uiState.update { it.copy(statusMessage = err.message ?: "GIF書き出し失敗") }
        onDone(false)
      }
    }
  }

  fun exportTimelapseMp4(outputUri: Uri, onDone: (Boolean) -> Unit) {
    val page = _uiState.value.currentPage ?: run { onDone(false); return }
    val allStrokes = _uiState.value.layerStrokes.values.flatten()
    val appCtx = getApplication<Application>()
    viewModelScope.launch {
      val tmpFile = File(appCtx.cacheDir, "tl_${System.currentTimeMillis()}.mp4")
      val res = TimelapseExporter.exportMp4(page.totalWidthDp, page.totalHeightDp, allStrokes, tmpFile.absolutePath)
      res.onSuccess {
        withContext(Dispatchers.IO) {
          appCtx.contentResolver.openOutputStream(outputUri)?.use { out ->
            tmpFile.inputStream().use { inp -> inp.copyTo(out) }
          }
          tmpFile.delete()
        }
        _uiState.update { it.copy(statusMessage = "手書きタイムラプスMP4を書き出しました") }
        onDone(true)
      }.onFailure { err ->
        tmpFile.delete()
        _uiState.update { it.copy(statusMessage = err.message ?: "MP4書き出し失敗") }
        onDone(false)
      }
    }
  }

  private fun resolveUriFileName(context: Context, uri: Uri): String {
    context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
      if (cursor.moveToFirst()) {
        val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
        if (idx >= 0) return cursor.getString(idx).orEmpty()
      }
    }
    return uri.lastPathSegment ?: "media"
  }

  // --- Export ---

  fun exportCurrentPagePng(outputStream: OutputStream, includeBg: Boolean, includeTapes: Boolean, onDone: (Boolean) -> Unit) {
    val state = _uiState.value
    val meta = state.meta ?: run {
      _uiState.update { it.copy(statusMessage = "PNGの書き出しに失敗しました") }
      onDone(false)
      return
    }
    val page = state.currentPage ?: run {
      _uiState.update { it.copy(statusMessage = "PNGの書き出しに失敗しました") }
      onDone(false)
      return
    }
    viewModelScope.launch {
      try {
        outputStream.use {
          PdfHelper.exportPageToPng(repository, notebookId, meta, page, it, includeBg, includeTapes)
        }
        _uiState.update { it.copy(statusMessage = "PNG画像を書き出しました") }
        onDone(true)
      } catch (e: Exception) {
        _uiState.update { it.copy(statusMessage = "PNG書き出し失敗: ${e.message ?: "エラー"}") }
        onDone(false)
      }
    }
  }

  fun exportNotebookPdf(
    outputStream: OutputStream,
    includeBg: Boolean,
    includeTapes: Boolean,
    quality: Int,
    onDone: (Boolean) -> Unit,
  ) {
    val state = _uiState.value
    val meta = state.meta ?: run {
      _uiState.update { it.copy(statusMessage = "PDFの書き出しに失敗しました") }
      onDone(false)
      return
    }
    val doc = NotebookDocument(meta, state.pages, state.bookmarks, state.audioClips)
    viewModelScope.launch {
      try {
        outputStream.use {
          PdfHelper.exportNotebookToPdf(repository, doc, it, includeBg, includeTapes, quality)
        }
        _uiState.update { it.copy(statusMessage = "PDFを書き出しました") }
        onDone(true)
      } catch (e: Exception) {
        _uiState.update { it.copy(statusMessage = "PDF書き出し失敗: ${e.message ?: "エラー"}") }
        onDone(false)
      }
    }
  }

  fun exportBackupZip(outputStream: OutputStream, onDone: (Boolean) -> Unit) {
    viewModelScope.launch {
      try {
        outputStream.use { repository.exportBackupZip(notebookId, it) }
        _uiState.update { it.copy(statusMessage = "バックアップ(.mynote)を書き出しました") }
        onDone(true)
      } catch (e: Exception) {
        _uiState.update { it.copy(statusMessage = "バックアップ書き出し失敗: ${e.message ?: "エラー"}") }
        onDone(false)
      }
    }
  }

  fun exportNotebookPdfToFile(
    file: File,
    includeBg: Boolean,
    includeTapes: Boolean,
    quality: Int,
    onDone: (Boolean) -> Unit,
  ) {
    val state = _uiState.value
    val meta = state.meta ?: run {
      onDone(false)
      return
    }
    val doc = NotebookDocument(meta, state.pages, state.bookmarks, state.audioClips)
    viewModelScope.launch {
      try {
        file.outputStream().use {
          PdfHelper.exportNotebookToPdf(repository, doc, it, includeBg, includeTapes, quality)
        }
        onDone(true)
      } catch (e: Exception) {
        _uiState.update { it.copy(statusMessage = "Google Drive用PDF作成失敗: ${e.message ?: "エラー"}") }
        onDone(false)
      }
    }
  }

  fun exportBackupZipToFile(file: File, onDone: (Boolean) -> Unit) {
    viewModelScope.launch {
      try {
        file.outputStream().use { repository.exportBackupZip(notebookId, it) }
        onDone(true)
      } catch (e: Exception) {
        _uiState.update { it.copy(statusMessage = "Google Drive用バックアップ作成失敗: ${e.message ?: "エラー"}") }
        onDone(false)
      }
    }
  }

  private fun snapshotCurrentDocument(): NotebookDocument? {
    val state = _uiState.value
    val meta = state.meta ?: return null
    return NotebookDocument(
      meta = meta,
      pages = state.pages,
      bookmarks = state.bookmarks,
      audioClips = state.audioClips,
      deletedPages = state.deletedPages,
    )
  }

  private fun persistLayer(pageId: String, layerId: String, strokes: List<TimedStroke>) {
    val docSnapshot = snapshotCurrentDocument()
    persistenceQueue.trySend {
      repository.saveLayerStrokes(notebookId, pageId, layerId, strokes)
      if (docSnapshot != null) {
        repository.saveNotebookDocument(docSnapshot)
      }
      repository.runSafAutoBackupIfConfigured(getApplication())
    }
  }

  private fun persistObjects(pageId: String, objects: PageObjects) {
    val docSnapshot = snapshotCurrentDocument()
    persistenceQueue.trySend {
      repository.savePageObjects(notebookId, pageId, objects)
      if (docSnapshot != null) {
        repository.saveNotebookDocument(docSnapshot)
      }
      repository.runSafAutoBackupIfConfigured(getApplication())
    }
  }

  private fun persistDocument() {
    val docSnapshot = snapshotCurrentDocument() ?: return
    persistenceQueue.trySend {
      repository.saveNotebookDocument(docSnapshot)
      repository.runSafAutoBackupIfConfigured(getApplication())
    }
  }

  override fun onCleared() {
    super.onCleared()
    audioSyncManager.release()
    pageLoadJob?.cancel()
    timerJob?.cancel()
    laserTickerJob?.cancel()
    convertToTextJob?.cancel()
    persistenceQueue.close()
  }

  class Factory(
    private val application: Application,
    private val repository: NotebookRepository,
    private val notebookId: String,
    private val initialPageIndex: Int = 0,
    private val isSystemDark: Boolean,
  ) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T =
      EditorViewModel(application, repository, notebookId, initialPageIndex, isSystemDark) as T
  }
}
