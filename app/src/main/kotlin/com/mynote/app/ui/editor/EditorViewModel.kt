package com.mynote.app.ui.editor

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Matrix as AndroidMatrix
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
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
import com.mynote.app.data.ExcerptBookmark
import com.mynote.app.data.GeminiApiClient
import com.mynote.app.data.LayerMeta
import com.mynote.app.data.NotebookDocument
import com.mynote.app.data.NotebookMeta
import com.mynote.app.data.NotebookRepository
import com.mynote.app.data.PageMargin
import com.mynote.app.data.PageMeta
import com.mynote.app.data.PageObjects
import com.mynote.app.data.PaperTemplate
import com.mynote.app.data.PdfHelper
import com.mynote.app.data.PenSlot
import com.mynote.app.data.PenToolType
import com.mynote.app.data.ShapeItem
import com.mynote.app.data.ShapeType
import com.mynote.app.data.StickyNoteItem
import com.mynote.app.data.StrokeTransform
import com.mynote.app.data.TableItem
import com.mynote.app.data.TapeItem
import com.mynote.app.data.TextBoxItem
import com.mynote.app.data.TimedStroke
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
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File
import java.io.OutputStream
import java.util.UUID
import kotlin.math.abs

data class JumpOrigin(
  val pageIndex: Int,
  val camera: CanvasCamera,
)

data class PomodoroState(
  val isVisible: Boolean = false,
  val isRunning: Boolean = false,
  val presetMinutes: Int = 25,
  val remainingSeconds: Int = 25 * 60,
  val overtimeSeconds: Int = 0,
)

data class EditorUiState(
  val isLoading: Boolean = true,
  val meta: NotebookMeta? = null,
  val pages: List<PageMeta> = emptyList(),
  val currentPageIndex: Int = 0,
  val activeLayerId: String = "",
  val layerStrokes: Map<String, List<TimedStroke>> = emptyMap(),
  val pageObjects: PageObjects = PageObjects(),
  val pdfBitmap: Bitmap? = null,
  val bookmarks: List<ExcerptBookmark> = emptyList(),
  val jumpBackStack: List<JumpOrigin> = emptyList(),
  val audioClips: List<AudioClipMeta> = emptyList(),
  val audioState: AudioPlaybackState = AudioPlaybackState(),
  val settings: AppSettings = AppSettings(),
  val penBox: List<PenSlot> = defaultPenBox(),
  val selectedSlotIndex: Int = 0,
  val activeTool: EditorTool = EditorTool.PEN,
  val selectedShapeType: ShapeType = ShapeType.RECTANGLE,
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
  val laserPoints: List<LaserPoint> = emptyList(),
  val laserNowMs: Long = 0L,
  val pomodoro: PomodoroState = PomodoroState(),
  val aiBusy: Boolean = false,
  val aiResponseText: String? = null,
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
      val settings = repository.loadSettings()
      if (doc == null) {
        _uiState.update { it.copy(isLoading = false, errorMessage = "ノートが見つかりませんでした") }
        return@launch
      }
      val pages = doc.pages.ifEmpty { listOf(PageMeta()) }
      val firstPage = pages.first()
      val loadedStrokes = loadPageStrokes(firstPage)
      val loadedObjects = repository.loadPageObjects(notebookId, firstPage.id)
      val pdfBmp = loadPdfBitmapIfNeeded(doc.meta, firstPage)
      val firstLayerId = firstPage.layers.firstOrNull()?.id.orEmpty()
      val initialInvert = doc.meta.smartInversion
        ?: if (settings.syncSmartInversionWithOs) isSystemDark else false

      _uiState.update {
        it.copy(
          isLoading = false,
          meta = doc.meta,
          pages = pages,
          currentPageIndex = 0,
          activeLayerId = firstLayerId,
          layerStrokes = loadedStrokes,
          pageObjects = loadedObjects,
          pdfBitmap = pdfBmp,
          bookmarks = doc.bookmarks,
          audioClips = doc.audioClips,
          settings = settings,
          penBox = penBox,
          smartInversion = initialInvert,
        )
      }
      resetPageHistory(firstPage, firstLayerId, loadedStrokes, loadedObjects)
    }
  }

  private suspend fun loadPageStrokes(page: PageMeta): Map<String, List<TimedStroke>> {
    val result = mutableMapOf<String, List<TimedStroke>>()
    for (layer in page.layers) {
      result[layer.id] = repository.loadLayerStrokes(notebookId, page.id, layer.id)
    }
    return result
  }

  private suspend fun loadPdfBitmapIfNeeded(meta: NotebookMeta, page: PageMeta): Bitmap? {
    val pdfIdx = page.pdfPageIndex ?: return null
    if (!meta.hasPdf) return null
    return PdfHelper.renderPdfPageBitmap(repository.getPdfFile(notebookId), pdfIdx, 1440)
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

  fun setTemplate(template: PaperTemplate) {
    val currentMeta = _uiState.value.meta ?: return
    _uiState.update { it.copy(meta = currentMeta.copy(template = template)) }
    persistDocument()
  }

  // --- Ink Strokes & Geometry Eraser ---

  fun onStrokesFinished(newStrokes: List<Stroke>) {
    if (newStrokes.isEmpty()) return
    val state = _uiState.value
    val pageId = state.currentPage?.id ?: return
    val layerId = state.activeLayerId
    if (layerId.isEmpty() || state.activeLayer?.isLocked == true) return

    val now = System.currentTimeMillis()
    val timed = newStrokes.map { TimedStroke(it, now) }
    val nextStrokes = state.layerStrokes[layerId].orEmpty() + timed

    _uiState.update {
      it.copy(layerStrokes = it.layerStrokes + (layerId to nextStrokes))
    }
    pushCurrentPageSnapshot()
    persistLayer(pageId, layerId, nextStrokes)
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

    val survivors = working.filterNot { item ->
      item.stroke.shape.intersects(eraserBox, meshToEraser)
    }
    previousErasePoint = currentVec
    if (survivors.size != working.size) {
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
      st.copy(
        pageObjects = st.pageObjects.copy(
          textBoxes = st.pageObjects.textBoxes.map {
            if (it.id == id) it.copy(x = it.x + dxDp, y = it.y + dyDp) else it
          },
        ),
      )
    }
  }

  fun updateTextBox(updated: TextBoxItem) {
    val pageId = _uiState.value.currentPage?.id ?: return
    val next = _uiState.value.pageObjects.copy(
      textBoxes = _uiState.value.pageObjects.textBoxes.map { if (it.id == updated.id) updated else it },
    )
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

  fun addBookmark(label: String, centerWorld: Offset) {
    val state = _uiState.value
    val bookmark = ExcerptBookmark(
      label = label.ifBlank { "抜粋 P.${state.currentPageIndex + 1}" },
      pageIndex = state.currentPageIndex,
      worldX = centerWorld.x,
      worldY = centerWorld.y,
    )
    _uiState.update {
      it.copy(
        bookmarks = it.bookmarks + bookmark,
        statusMessage = "抜粋ブックマーク「${bookmark.label}」を保存しました",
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
    val newPage = PageMeta(
      id = UUID.randomUUID().toString(),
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

  fun selectPage(
    index: Int,
    targetCamera: CanvasCamera? = null,
    preferredActiveLayerId: String? = null,
  ) {
    val state = _uiState.value
    val meta = state.meta ?: return
    if (index !in state.pages.indices) return
    if (index == state.currentPageIndex) {
      pageLoadJob?.cancel()
      if (targetCamera != null) {
        _uiState.update { it.copy(camera = targetCamera) }
      }
      return
    }
    val targetPage = state.pages[index]
    pageLoadJob?.cancel()
    pageLoadJob = viewModelScope.launch {
      // Wait for any queued writes (e.g., layer restoration or recent edits) before reading from disk
      val drained = CompletableDeferred<Unit>()
      if (!persistenceQueue.trySend { drained.complete(Unit) }.isSuccess) {
        drained.complete(Unit)
      }
      drained.await()

      val loadedStrokes = loadPageStrokes(targetPage)
      val loadedObjects = repository.loadPageObjects(notebookId, targetPage.id)
      val pdfBmp = loadPdfBitmapIfNeeded(meta, targetPage)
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
          camera = targetCamera ?: it.camera,
        )
      }
      clearLassoSelection()
      resetPageHistory(targetPage, resolvedLayerId, loadedStrokes, loadedObjects)
    }
  }

  // --- Pomodoro Focus Timer (with Overtime Count-up) ---

  fun toggleTimerVisible() {
    _uiState.update { it.copy(pomodoro = it.pomodoro.copy(isVisible = !it.pomodoro.isVisible)) }
  }

  fun toggleTimerRunning() {
    val running = !_uiState.value.pomodoro.isRunning
    _uiState.update { it.copy(pomodoro = it.pomodoro.copy(isRunning = running)) }
    if (running) {
      timerJob?.cancel()
      timerJob = viewModelScope.launch {
        while (isActive && _uiState.value.pomodoro.isRunning) {
          delay(1000L)
          _uiState.update { st ->
            val p = st.pomodoro
            val next = if (p.remainingSeconds > 0) {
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
          statusMessage = "録音を保存しました（Audio-to-Ink同期対応）",
        )
      }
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
    )
  }

  private fun persistLayer(pageId: String, layerId: String, strokes: List<TimedStroke>) {
    val docSnapshot = snapshotCurrentDocument()
    persistenceQueue.trySend {
      repository.saveLayerStrokes(notebookId, pageId, layerId, strokes)
      if (docSnapshot != null) {
        repository.saveNotebookDocument(docSnapshot)
      }
    }
  }

  private fun persistObjects(pageId: String, objects: PageObjects) {
    val docSnapshot = snapshotCurrentDocument()
    persistenceQueue.trySend {
      repository.savePageObjects(notebookId, pageId, objects)
      if (docSnapshot != null) {
        repository.saveNotebookDocument(docSnapshot)
      }
    }
  }

  private fun persistDocument() {
    val docSnapshot = snapshotCurrentDocument() ?: return
    persistenceQueue.trySend {
      repository.saveNotebookDocument(docSnapshot)
    }
  }

  override fun onCleared() {
    super.onCleared()
    audioSyncManager.release()
    pageLoadJob?.cancel()
    timerJob?.cancel()
    laserTickerJob?.cancel()
    persistenceQueue.close()
  }

  class Factory(
    private val application: Application,
    private val repository: NotebookRepository,
    private val notebookId: String,
    private val isSystemDark: Boolean,
  ) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T =
      EditorViewModel(application, repository, notebookId, isSystemDark) as T
  }
}
