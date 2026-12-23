package com.mynote.app.ui.editor

import com.mynote.app.data.soundPosition
import com.mynote.app.data.withFingerMode
import com.mynote.app.data.forExport

import com.mynote.app.data.limitedBytes
import com.mynote.app.data.transferLimited
import com.mynote.app.data.PdfAccess
import com.mynote.app.data.leafKey
import com.mynote.app.data.originalPdf
import com.mynote.app.data.replacements
import com.mynote.app.data.PdfRevision
import android.app.Application
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix as AndroidMatrix
import android.graphics.pdf.PdfRenderer
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.CalendarContract
import android.provider.OpenableColumns
import androidx.core.content.FileProvider
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.toArgb
import androidx.ink.brush.StockBrushes
import androidx.ink.brush.compose.composeColor
import androidx.ink.geometry.AffineTransform
import androidx.ink.geometry.Intersection.intersects
import androidx.ink.geometry.MutableParallelogram
import androidx.ink.geometry.MutableSegment
import androidx.ink.geometry.MutableVec
import androidx.ink.geometry.createAffineTransform
import androidx.ink.strokes.Stroke
import com.mynote.app.data.canPreview
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.mynote.app.data.ActionEntityType
import com.mynote.app.data.AgentAction
import com.mynote.app.data.AiWorkspaceTab
import com.mynote.app.data.AirActionCommand
import com.mynote.app.data.AmbientSoundEngine
import com.mynote.app.data.AmbientSoundMode
import com.mynote.app.data.AppSettings
import com.mynote.app.data.AskNotesCitationResult
import com.mynote.app.data.AudioClipMeta
import com.mynote.app.data.AudioPlaybackState
import com.mynote.app.data.AudioSyncManager
import com.mynote.app.data.BackgroundDecorItem
import com.mynote.app.data.CalendarAgendaEvent
import com.mynote.app.data.ClipboardEntry
import com.mynote.app.data.ClosedRegionFiller
import com.mynote.app.data.CsvTableStamp
import com.mynote.app.data.CustomStamp
import com.mynote.app.data.CustomTemplateItem
import com.mynote.app.data.DetectedActionEntity
import com.mynote.app.data.DeviceCalendarInfo
import com.mynote.app.data.DeviceCalendarSyncManager
import com.mynote.app.data.DocumentBlock
import com.mynote.app.data.DocumentMarkdownHelper
import com.mynote.app.data.EditorEditLayerMode
import com.mynote.app.data.EraserFilter
import com.mynote.app.data.EraserMode
import com.mynote.app.data.ExcerptBookmark
import com.mynote.app.data.ExtractedPdfParagraph
import com.mynote.app.data.FingerTouchMode
import com.mynote.app.data.FsrsRating
import com.mynote.app.data.FsrsScheduler
import com.mynote.app.data.GeminiApiClient
import com.mynote.app.data.GlobalAudioSessionHolder
import com.mynote.app.data.HandwrittenTextSynthesizer
import com.mynote.app.data.HandwritingAiEngine
import com.mynote.app.data.HandwritingRecognizer
import com.mynote.app.data.HermesMode
import com.mynote.app.data.ImageItem
import com.mynote.app.data.ImmersiveReaderManager
import com.mynote.app.data.ImmersiveReaderState
import com.mynote.app.data.InternalLinkItem
import com.mynote.app.data.KanariaModelManager
import com.mynote.app.data.KanariaModelState
import com.mynote.app.data.KanariaOfflineTranscriber
import com.mynote.app.data.LassoFilter
import com.mynote.app.data.LayerMeta
import com.mynote.app.data.LiveSpeechTranscriber
import com.mynote.app.data.MindMapNode
import com.mynote.app.data.MyNoteAiAgent
import com.mynote.app.data.MyNotePrintHelper
import com.mynote.app.data.NormalizedPoint
import com.mynote.app.data.NotebookSnapshotMeta
import com.mynote.app.data.OfficeAndEpubConverter
import com.mynote.app.data.PdfExportOptions
import com.mynote.app.data.ink
import com.mynote.app.data.withOp
import com.mynote.app.data.NotebookDocument
import com.mynote.app.data.NotebookMeta
import com.mynote.app.data.NotebookMode
import com.mynote.app.data.NotebookRepository
import com.mynote.app.data.ObjectAlignMode
import com.mynote.app.data.ObjectLayoutHelper
import com.mynote.app.data.PageLayoutMode
import com.mynote.app.data.PageMargin
import com.mynote.app.data.PageMeta
import com.mynote.app.data.displayPageIds
import com.mynote.app.data.WritingLoad
import com.mynote.app.data.previewPixelBudget
import com.mynote.app.data.PageObjects
import com.mynote.app.data.PaperGradientMath
import com.mynote.app.data.PaperStylePreset
import com.mynote.app.data.PaperTemplate
import com.mynote.app.data.PaperTexture
import com.mynote.app.data.PdfAdvancedHelper
import com.mynote.app.data.PdfDirectEditRecord
import com.mynote.app.data.PdfDirectTextEditor
import com.mynote.app.data.PdfEditPreviewCache
import com.mynote.app.data.PdfFormAndSignatureHelper
import com.mynote.app.data.PdfFormFieldEntry
import com.mynote.app.data.PdfHelper
import com.mynote.app.data.PdfHighlightItem
import com.mynote.app.data.PdfHighlightStyle
import com.mynote.app.data.PdfHyperlinkRect
import com.mynote.app.data.PdfReferenceLink
import com.mynote.app.data.PdfTranslationOverlayItem
import com.mynote.app.data.PenCaseProfile
import com.mynote.app.data.PenFeedbackManager
import com.mynote.app.data.PenGestureAnalyzer
import com.mynote.app.data.PenSlot
import com.mynote.app.data.PenToolType
import com.mynote.app.data.PerspectiveWarpHelper
import com.mynote.app.data.ProCadExporter
import com.mynote.app.data.QuizAttemptRecord
import com.mynote.app.data.QuizQuestion
import com.mynote.app.data.ShapeGuideMode
import com.mynote.app.data.ShapeItem
import com.mynote.app.data.ShapeRecognizer
import com.mynote.app.data.ShapeType
import com.mynote.app.data.SignatureStamp
import com.mynote.app.data.SmartAccessBundle
import com.mynote.app.data.SnapTargetResult
import com.mynote.app.data.SnapshotHistoryManager
import com.mynote.app.data.SpellIssue
import com.mynote.app.data.StickyNoteItem
import com.mynote.app.data.StrokeSerialization
import com.mynote.app.data.StrokeTransform
import com.mynote.app.data.StylusButtonAction
import com.mynote.app.data.SvgRenderer
import com.mynote.app.data.SvgSanitizer
import com.mynote.app.data.TableItem
import com.mynote.app.data.TapeItem
import com.mynote.app.data.TextBoxDefaultStyle
import com.mynote.app.data.TextBoxItem
import com.mynote.app.data.TimedStroke
import com.mynote.app.data.TimelapseExporter
import com.mynote.app.data.ToolbarPosition
import com.mynote.app.data.ToolbarSkin
import com.mynote.app.data.V35AiWorkflows
import com.mynote.app.data.VideoAiAnalysisResult
import com.mynote.app.data.ZeroSwitchGestureKind
import com.mynote.app.data.defaultPenBox
import org.json.JSONArray
import org.json.JSONObject
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.OutputStream
import java.util.Locale
import java.util.UUID
import com.mynote.app.data.bookStart
import com.mynote.app.data.bookRange
import kotlin.math.abs

data class JumpOrigin(
  val pageIndex: Int,
  val camera: CanvasCamera,
)

data class InNoteSearchHit(
  val pageIndex: Int,
  val sourceLabel: String,
  val snippet: String,
  val editable: Boolean = sourceLabel in listOf("テキスト", "付箋", "表"),
  val exactCase: Boolean = true,
  val target: String? = null,
)

data class PomodoroState(
  val onBreak:Boolean=false,
  val isVisible: Boolean = false,
  val isRunning: Boolean = false,
  val isStopwatchMode: Boolean = false,
  val presetMinutes: Int = 25,
  val remainingSeconds: Int = 25 * 60,
  val overtimeSeconds: Int = 0,
  val elapsedStopwatchSeconds: Int = 0,
)

data class EditorUiState(
  val officeProgress: String? = null,
  val isLoading: Boolean = true,
  val meta: NotebookMeta? = null,
  val pages: List<PageMeta> = emptyList(),
  val deletedPages: List<PageMeta> = emptyList(),
  val currentPageIndex: Int = 0,
  val activeLayerId: String = "",
  val layerStrokes: Map<String, List<TimedStroke>> = emptyMap(),
  val pageObjects: PageObjects = PageObjects(),
  val pdfBitmap: Bitmap? = null,
  val spreadNextPageId: String? = null,
  val spreadNextPdfBitmap: Bitmap? = null,
  val bookmarks: List<ExcerptBookmark> = emptyList(),
  val otherNotebooks: List<NotebookMeta> = emptyList(),
  val jumpBackStack: List<JumpOrigin> = emptyList(),
  val jumpForwardStack: List<JumpOrigin> = emptyList(),
  val audioClips: List<AudioClipMeta> = emptyList(),
  val audioState: AudioPlaybackState = AudioPlaybackState(),
  val settings: AppSettings = AppSettings(),
  val penBox: List<PenSlot> = defaultPenBox(),
  val penCases: List<PenCaseProfile> = emptyList(),
  val selectedSlotIndex: Int = 0,
  val activeTool: EditorTool = EditorTool.PEN,
  val selectedShapeType: ShapeType = ShapeType.RECTANGLE,
  val eraserMode: EraserMode = EraserMode.PARTIAL_SEGMENT,
  val isZoomLocked: Boolean = false,
  val isCanvasLocked: Boolean = false,
  val quotation:Pair<String,Rect>?=null,
  val angleLocked:Boolean=false,
  val rulerSnap:Boolean=true,
  val marginForZoom:Float=40f,
  val isRulerVisible: Boolean = false,
  val rulerOriginXDp: Float = 0f,
  val rulerYDp: Float = 320f,
  val rulerAngleDeg: Float = 0f,
  val isProtractorVisible: Boolean = false,
  val protractorCenterDp: Offset = Offset(397f, 450f),
  val protractorAngleDeg: Float = 45f,
  val isCompassVisible: Boolean = false,
  val compassCenterDp: Offset = Offset(397f, 450f),
  val radiusLocked:Boolean=false,
  val compassRadiusDp: Float = 96f,
  val isZoomBoxVisible: Boolean = false,
  val zoomBoxWorldRect: Rect = Rect(40f, 120f, 340f, 220f),
  val pageLayoutMode: PageLayoutMode = PageLayoutMode.VERTICAL_CONTINUOUS,
  val camera: CanvasCamera = CanvasCamera(),
  val visibleStripRange: IntRange = 0..0,
  val stripPdfBitmaps: Map<String, Bitmap> = emptyMap(),
  val stripLayerStrokes: Map<String, Map<String, List<TimedStroke>>> = emptyMap(),
  val stripPageObjects: Map<String, PageObjects> = emptyMap(),
  val strokeRenderGeneration: Long = 0L,
  val extractedPdfParagraphsByPage: Map<String, List<ExtractedPdfParagraph>> = emptyMap(),
  val activePdfEditSession: ActivePdfTextEditSession? = null,
  val isRebuildingPdfPreview: Boolean = false,
  val pdfAccess:PdfAccess=PdfAccess.NONE,
  val smartInversion: Boolean = false,
  val isReadingMode: Boolean = false,
  val canUndo: Boolean = false,
  val canRedo: Boolean = false,
  val canRestoreLayer: Boolean = false,
  val previewShape: ShapeItem? = null,
  val previewTape: Rect? = null,
  val lassoWorldPoints: List<Offset> = emptyList(),
  val selectedStrokeIndices: Set<Int> = emptySet(),
  val selectedObjectIds: Set<String> = emptySet(),
  val selectedStrokeBoundsWorld: Rect? = null,
  val hasCopiedLassoSelection: Boolean = false,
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
  val noteSearchPending: Boolean = false,
  val noteSearchFailed: Boolean = false,
  val webSearchInitialQuery: String? = null,
  val aiBusy: Boolean = false,
  val aiResponseText: String? = null,
  val generatedQuizCsv: String? = null,
  val documentBlocks: List<DocumentBlock> = emptyList(),
  val mindMapNodes: List<MindMapNode> = emptyList(),
  val openTabMetas: List<NotebookMeta> = emptyList(),
  val editLayerMode: EditorEditLayerMode = EditorEditLayerMode.CONTENT,
  val selectedObjectId: String? = null,
  val selectedBackgroundDecorId: String? = null,
  val paperStylePresets: List<PaperStylePreset> = emptyList(),
  val customCsvStamps: List<CsvTableStamp> = emptyList(),
  val pageHyperlinks: List<PdfHyperlinkRect> = emptyList(),
  val foldComparePageIndex: Int? = null,
  val foldComparePdfBitmap: Bitmap? = null,
  val readingRulerOverlayYFraction: Float = 0.45f,
  val liveMathResult: String? = null,
  val liveMathExpression: String? = null,
  val liveMathAnchorRightX: Float? = null,
  val liveMathAnchorCenterY: Float? = null,
  val showPopupMiniNote: Boolean = false,
  val popupMiniNoteText: String = "",
  val showMindMapPanel: Boolean = false,
  val showLiveCaptionPanel: Boolean = false,
  val isSpeechListening: Boolean = false,
  val liveSpeechTranscript: String = "",
  val liveSpeechHint: String = "",
  val isSummarizingSpeech: Boolean = false,
  val kanariaModelState: KanariaModelState = KanariaModelState(),
  val isTranscribingAudio: Boolean = false,
  val summarizing:Boolean=false,
  val transcribingClipId: String? = null,
  val transcribeProgress: Float = 0f,
  val showAiAgentSheet: Boolean = false,
  val aiAgentRunning: Boolean = false,
  val aiAgentLog: List<String> = emptyList(),
  val pendingAgentDeletePageConfirm: Boolean = false,
  val reviewStatus: String? = null,
  val spellCheckBanner: String? = null,
  val spellCheckIssues: List<SpellIssue> = emptyList(),
  val eraserFilter: EraserFilter = EraserFilter.ALL,
  val lassoFilter: LassoFilter = LassoFilter.ALL,
  val hideAllAnnotations: Boolean = false,
  val showTranslationOverlay: Boolean = true,
  val isTranslatingPage: Boolean = false,
  val isFocusMode: Boolean = false,
  val writingFocus: Boolean = false,
  val savingEdits: Boolean = false,
  val transcriptSave: String = "",
  val showAiWorkspacePanel: Boolean = false,
  val aiWorkspaceTab: AiWorkspaceTab = AiWorkspaceTab.API_CHAT,
  val showAnnotationsSidebar: Boolean = false,
  val showCalculatorOverlay: Boolean = false,
  val showFreeMediaSheet: Boolean = false,
  val showAlignSheet: Boolean = false,
  val showQuickAccessDrawer: Boolean = false,
  val quickAccessFailed: Boolean = false,
  val croppingImageId: String? = null,
  val activePdfHighlightPopup: PdfHighlightItem? = null,
  val activeReferencePreview: PdfReferenceLink? = null,
  val activeQuizQuestions: List<QuizQuestion> = emptyList(),
  val showQuizDialog: Boolean = false,
  val quizHistory: List<QuizAttemptRecord> = emptyList(),
  val immersiveReaderState: ImmersiveReaderState = ImmersiveReaderState(),
  val smartAccessBundle: SmartAccessBundle? = null,
  val activeShapeGuide: ShapeGuideMode? = null,
  val magneticSnapTarget: SnapTargetResult? = null,
  val replayProgress: Int = 0,
  val inkReplayActive: Boolean = false,
  val inkReplayCutoffMs: Long? = null,
  val liveRecordingSummary: String = "",
  val snapshots: List<NotebookSnapshotMeta> = emptyList(),
  val pageFormFields: List<PdfFormFieldEntry> = emptyList(),
  val citationAnswer: AskNotesCitationResult? = null,
  val extractedLatexCode: String = "",
  val videoAiAnalysis: VideoAiAnalysisResult? = null,
  val deviceCalendars: List<DeviceCalendarInfo> = emptyList(),
  val todayCalendarEvents: List<CalendarAgendaEvent> = emptyList(),
  val showWikipediaSidebar: Boolean = false,
  val wikipediaInitialQuery: String = "",
  val isMirrorServerRunning: Boolean = false,
  val mirrorServerUrl: String = "",
  val activeShareLink: com.mynote.app.data.SharedWebLinkConfig? = null,
  val stemSolverInitialInput: String = "",
  val activeCommentThreadId: String? = null,
  val lastDrawnStrokeSpanDp: Float? = null,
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
private object MyNotePersistenceScope {
  val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
}

// Keep optional work out of the persistence FIFO and never retain a closed editor's ink or PDF.
private fun maintenanceQueue(repository: NotebookRepository, app: Application): kotlinx.coroutines.channels.Channel<Int> {
  val queue = kotlinx.coroutines.channels.Channel<Int>(kotlinx.coroutines.channels.Channel.UNLIMITED)
  MyNotePersistenceScope.scope.launch {
    for (first in queue) {
      WritingLoad.awaitIdle()
      var count = first
      while (true) count += queue.tryReceive().getOrNull() ?: break
      try {
        if (count > 0) repository.recordStudyActivity(strokesDelta = count)
        WritingLoad.awaitIdle()
        repository.runSafAutoBackupIfConfigured(app)
      } catch (error: Exception) {
        android.util.Log.w("EditorViewModel", "Deferred maintenance failed", error)
      }
    }
  }
  return queue
}

class EditorViewModel(
  application: Application,
  private val repository: NotebookRepository,
  private val notebookId: String,
  private val initialPageIndex: Int = 0,
  private val isSystemDark: Boolean,
) : AndroidViewModel(application) {

  private val _uiState = MutableStateFlow(EditorUiState())
  val uiState: StateFlow<EditorUiState> = _uiState.asStateFlow()

  private val audioSyncManager = GlobalAudioSessionHolder.get(application.applicationContext)
  private val ambientSoundEngine = AmbientSoundEngine(viewModelScope, application.applicationContext)
  private val liveSpeechTranscriber = LiveSpeechTranscriber(application.applicationContext)
  val penFeedbackManager = PenFeedbackManager()
  private val immersiveReaderManager = ImmersiveReaderManager(application.applicationContext)
  fun historyHint(delta: Int) = historyManager.describe(delta)
  private val historyManager = EditorHistoryManager(maxHistorySize = 25)
  private var liveMathJob: Job? = null

  private var previousErasePoint: MutableVec? = null
  private var eraseWorkingStrokes: List<TimedStroke>? = null
  private var secondaryErasePageId: String? = null
  private var secondaryEraseLayerId: String? = null
  private var secondaryErasePrevPoint: MutableVec? = null
  private var secondaryEraseWorkingStrokes: List<TimedStroke>? = null


  private var shapeStartWorld: Offset? = null
  private var tapeStartWorld: Offset? = null
  private var laserTickerJob: Job? = null
  private var timerJob: Job? = null
  private var pageLoadJob: Job? = null
  private var stripLoadJob: Job? = null
  private var transcribeAudioJob: Job? = null
  private val stripLoadMutex = Mutex()
  private var lastViewportMetrics: Triple<Float, Float, Float>? = null
  private var deferredMetaFlushJob: Job? = null
  @Volatile private var pendingStudyStrokes: Int = 0
  private var suppressMicroStrokeUntilMs: Long = 0L
  private val persistenceQueue = EditorWriteQueue()
  @Volatile private var submitted:NotebookDocument?=null
  private suspend fun commitEditor(doc:NotebookDocument) {
    val base=submitted
    try {
      repository.saveEditorSnapshot(base,doc)
    } catch(e:java.io.IOException) {
      if(e is com.mynote.app.data.SaveConflict) throw e
      kotlinx.coroutines.delay(250)
      repository.saveEditorSnapshot(base,doc)
    }
    submitted=doc
  }
  private val idleWork = maintenanceQueue(repository, application)
  private var copiedLassoBounds: Rect? = null
  private var copiedLassoStrokes: List<TimedStroke> = emptyList()
  private var copiedLassoObjects: PageObjects = PageObjects()

  init {
    viewModelScope.launch {
      com.mynote.app.data.LocalHttpMirrorServer.running.collect { active ->
        if(!active) _uiState.update { it.copy(isMirrorServerRunning=false,mirrorServerUrl="",activeShareLink=null) }
      }
    }
    if (repository is com.mynote.app.data.FileNotebookRepository) com.mynote.app.data.SingleFileSync.enterEditor()
    startPersistenceWorker()
    loadNotebook()
    observeAudio()
    observeSpeech()
    viewModelScope.launch {
      immersiveReaderManager.state.collect { readerState ->
        _uiState.update { it.copy(immersiveReaderState = readerState) }
      }
    }
  }

  private fun observeSpeech() {
    viewModelScope.launch(Dispatchers.IO) {
      KanariaModelManager.refreshState(getApplication())
    }
    viewModelScope.launch {
      KanariaModelManager.state.collect { modelState ->
        _uiState.update { it.copy(kanariaModelState = modelState) }
      }
    }
    viewModelScope.launch {
      liveSpeechTranscriber.isListening.collect { active ->
        _uiState.update { it.copy(isSpeechListening = active) }
      }
    }
    viewModelScope.launch {
      liveSpeechTranscriber.transcript.collect { text ->
        _uiState.update { it.copy(liveSpeechTranscript = text) }
      }
    }
    viewModelScope.launch {
      liveSpeechTranscriber.statusHint.collect { hint ->
        _uiState.update { it.copy(liveSpeechHint = hint) }
      }
    }
  }

  fun damagedNumber():Int? = _uiState.value.pages.indexOfFirst { it.id==repository.damagedPage(notebookId) }
    .takeIf { it>=0 }?.plus(1)
  val damagedBooks get() = repository.damagedBooks
  fun recoverBook(done: (Boolean) -> Unit) {
    viewModelScope.launch { done(runCatching { repository.salvage(notebookId) != null }.getOrDefault(false)) }
  }
  private fun startPersistenceWorker() {
    MyNotePersistenceScope.scope.launch {
      for (task in persistenceQueue) {
        try {
          withContext(NonCancellable) {
            task()
          }
        } catch (e: Exception) {
          android.util.Log.w("EditorViewModel", "Persistence task failed", e)
          _uiState.update { it.copy(savingEdits=false,statusMessage = if(e is com.mynote.app.data.SaveConflict) e.message else "保存できませんでした。空き容量を確認し、ノートを閉じずに再度編集してください") }
        }
      }
    }
  }

  private fun observeAudio() {
    viewModelScope.launch {
      audioSyncManager.state.collect { audioState ->
        _uiState.update { it.copy(audioState = audioState) }
        if(audioState.isRecording && audioState.stopReason!=null && audioState.recordingNotebookId==notebookId && _uiState.value.meta!=null) toggleAudioRecording()
      }
    }
  }

  private fun launchPageRead(block: suspend () -> Unit): Job = viewModelScope.launch {
    try {
      block()
    } catch (cancelled: kotlinx.coroutines.CancellationException) {
      throw cancelled
    } catch (failure: Exception) {
      android.util.Log.w("EditorViewModel", "Page read failed", failure)
      _uiState.update { state ->
        if (state.meta == null) state.copy(
          isLoading = false,
          errorMessage = "読み込めませんでした。空き容量を確認して再試行してください",
        ) else state.copy(statusMessage = "ページを読み込めませんでした。もう一度開いてください")
      }
    }
  }

  fun retryOpen() {
    val state = _uiState.value
    if (state.isLoading || state.meta != null) return
    _uiState.update { it.copy(isLoading = true, errorMessage = null) }
    loadNotebook()
  }

  private var sharedPens: List<PenSlot> = emptyList()

  // Capture the scope at edit time. A queued save must never write a private
  // pen case into the shared case after the user changes scope.
  private fun persistPens(slots: List<PenSlot>) {
    if (_uiState.value.meta?.localPenBox != null) {
      _uiState.update { it.copy(meta = it.meta?.copy(localPenBox = slots)) }
      scheduleDeferredMetaFlush()
    } else {
      sharedPens = slots
      persistenceQueue.trySend { repository.savePenBox(slots) }
    }
  }

  private fun loadNotebook() {
    launchPageRead {
      val doc = repository.loadNotebookDocument(notebookId)
      submitted=doc
      if(com.mynote.app.data.LocalHttpMirrorServer.isRunning) enableMirror()
      sharedPens = repository.loadPenBox().ifEmpty { defaultPenBox() }
      val penBox = doc?.meta?.localPenBox?.takeIf { it.isNotEmpty() } ?: sharedPens
      val penCases = repository.loadPenCases()
      val settings = repository.loadSettings()
      val stamps = repository.loadCustomStamps()
      val customTemplates = repository.loadCustomTemplates()
      val clipboard = repository.loadClipboardHistory()
      val customCsvStamps = repository.loadCsvTableStamps()
      val paperStylePresets = repository.loadPaperStylePresets()
      val fonts = repository.getFontDir().listFiles()?.map { it.name }?.sorted().orEmpty()
      val allNotebooks = repository.notebooks.firstOrNull().orEmpty()
      val parentFolders = repository.folders.firstOrNull().orEmpty().associateBy { it.id }
      val allOthers = allNotebooks.filter { it.id != notebookId && it.canPreview(parentFolders) }

      if (doc == null) {
        _uiState.update { it.copy(isLoading = false, errorMessage = "ノートが見つかりませんでした") }
        return@launchPageRead
      }
      val activeIds = (settings.openNotebookTabIds + notebookId).distinct().filter { id ->
        id == notebookId || allNotebooks.any { it.id == id }
      }.takeLast(6)
      val quizHist = repository.loadQuizHistory()
      val nextSettings = if (activeIds != settings.openNotebookTabIds) {
        settings.copy(openNotebookTabIds = activeIds).also { updated ->
          persistenceQueue.trySend { repository.saveSettings(updated) }
        }
      } else settings
      val tabMetas = activeIds.mapNotNull { id ->
        if (id == doc.meta.id) doc.meta else allNotebooks.firstOrNull { it.id == id }
      }
      val pages = doc.pages.ifEmpty { listOf(PageMeta()) }
      val requestedIndex = if (initialPageIndex > 0) {
        initialPageIndex.coerceIn(0, pages.lastIndex)
      } else {
        doc.meta.lastViewedPageIndex.coerceIn(0, pages.lastIndex)
      }
      val targetIndex = if (doc.meta.mode == NotebookMode.PAGED && doc.meta.lastPageLayout == PageLayoutMode.TWO_PAGE_SPREAD)
        bookStart(requestedIndex, doc.meta.linkedSpread && doc.meta.coverAlone) else requestedIndex
      val startPage = pages[targetIndex]
      val loadedStrokes = loadPageStrokes(startPage)
      val loadedObjects = repository.loadPageObjects(notebookId, startPage.id)
      val pdfBmp = loadPdfBitmapIfNeeded(doc.meta, startPage, loadedObjects)
      val firstLayerId = startPage.layers.firstOrNull()?.id.orEmpty()
      val initialInvert = if (nextSettings.keepPaperWhiteInDarkMode) {
        false
      } else {
        doc.meta.smartInversion ?: if (nextSettings.syncSmartInversionWithOs) isSystemDark else false
      }
      val initRange = (targetIndex - 1).coerceAtLeast(0)..(targetIndex + 1).coerceAtMost(pages.lastIndex)

      _uiState.update {
        it.copy(
          isLoading = false,
          meta = doc.meta,
          pageLayoutMode = doc.meta.lastPageLayout.takeIf {
            doc.meta.mode == NotebookMode.PAGED && it.rememberLayout
          } ?: PageLayoutMode.VERTICAL_CONTINUOUS,
          pages = pages,
          deletedPages = doc.deletedPages,
          documentBlocks = doc.documentBlocks,
          mindMapNodes = doc.mindMapNodes,
          openTabMetas = tabMetas,
          customCsvStamps = customCsvStamps,
          paperStylePresets = paperStylePresets,
          currentPageIndex = targetIndex,
          activeLayerId = firstLayerId,
          layerStrokes = loadedStrokes,
          pageObjects = loadedObjects,
          pdfBitmap = pdfBmp,
          visibleStripRange = initRange,
          stripLayerStrokes = mapOf(startPage.id to loadedStrokes),
          stripPageObjects = mapOf(startPage.id to loadedObjects),
          stripPdfBitmaps = pdfBmp?.let { b -> mapOf(startPage.id to b) }.orEmpty(),
          bookmarks = doc.bookmarks,
          otherNotebooks = allOthers,
          audioClips = doc.audioClips,
          settings = nextSettings,
          eraserMode = nextSettings.eraserMode,
          penBox = penBox,
          penCases = penCases,
          customStamps = stamps,
          customTemplates = customTemplates,
          clipboardHistory = clipboard,
          availableFonts = fonts,
          smartInversion = initialInvert,
          quizHistory = quizHist,
        )
      }
      ambientSoundEngine.setVolume(nextSettings.ambientSoundVolume)
      resetPageHistory(startPage, firstLayerId, loadedStrokes, loadedObjects)
      refreshHyperlinksForPage(doc.meta, startPage)
      prefetchAdjacentPdfPages(doc.meta, pages, targetIndex)
      if (doc.meta.mode == NotebookMode.PAGED && _uiState.value.pageLayoutMode.isContinuous) {
        loadStripRangeAsync(doc.meta, pages, initRange)
      } else if (_uiState.value.pageLayoutMode == PageLayoutMode.TWO_PAGE_SPREAD) {
        loadSpreadPartner()
      }
    }
  }

  private suspend fun loadPageStrokes(page: PageMeta): Map<String, List<TimedStroke>> {
    val result = mutableMapOf<String, List<TimedStroke>>()
    for (layer in page.layers) {
      val strokes = repository.loadLayerStrokes(notebookId, page.id, layer.id)
      result[layer.id] = if (strokes.size < InkChunks.BLOCK) strokes
        else withContext(Dispatchers.Default) { prepareInk(strokes) }
    }
    return result
  }

  private var pdfPrefetch: kotlinx.coroutines.Job? = null
  private fun prefetchAdjacentPdfPages(meta: NotebookMeta, pages: List<PageMeta>, centerIdx: Int) {
    pdfPrefetch?.cancel()
    if (!meta.hasPdf || _uiState.value.pageLayoutMode != PageLayoutMode.SINGLE ||
      previewPixelBudget(1) < 3 * 1024 * 1024) return
    val pdfFile = repository.getPdfFile(notebookId)
    val adjacentPages = listOf(centerIdx + 1, centerIdx - 1)
      .mapNotNull { i -> pages.getOrNull(i)?.takeIf { it.pdfSourceFileName == null && it.pdfPageIndex != null } }
    val indices = adjacentPages.mapNotNull { it.pdfPageIndex }
    val rotations = adjacentPages.mapNotNull { p -> p.pdfPageIndex?.let { it to p.rotationDegrees } }.toMap()
    if (indices.isNotEmpty()) {
      pdfPrefetch = viewModelScope.launch {
        kotlinx.coroutines.delay(120)
        WritingLoad.awaitIdle()
        if (WritingLoad.budget().neighbours == 0) return@launch
        PdfHelper.prefetchPdfPages(pdfFile, indices.take(1), 1440, rotations)
      }
    }
  }

  private suspend fun loadPdfBitmapIfNeeded(
    meta: NotebookMeta,
    page: PageMeta,
    objects: PageObjects? = null,
    pageCount: Int = when (_uiState.value.pageLayoutMode) {
      PageLayoutMode.SINGLE -> 1
      PageLayoutMode.TWO_PAGE_SPREAD -> 2
      PageLayoutMode.FOUR_PAGE_GRID -> 4
      PageLayoutMode.VERTICAL_CONTINUOUS, PageLayoutMode.HORIZONTAL_CONTINUOUS -> 3
    },
  ): Bitmap? {
    if (page.pdfPageIndex == null) return null
    if (!meta.hasPdf && page.pdfSourceFileName == null) return null
    val resolvedObjs = objects ?: repository.loadPageObjects(notebookId, page.id)
    val resolvedSource = PdfHelper.resolvePagePdfSource(
      context = getApplication<Application>().applicationContext,
      repository = repository,
      notebookId = notebookId,
      page = page,
      objects = resolvedObjs,
    ) ?: return null
    return PdfHelper.renderPdfPageBitmap(resolvedSource.first, resolvedSource.second, 1440, page.rotationDegrees, previewPixelBudget(pageCount))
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
        pageMeta = page,
        documentBlocks = _uiState.value.documentBlocks,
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
      pageMeta = page,
      documentBlocks = state.documentBlocks,
      companionInk = historyManager.current()?.companionInk?.first?.let { id ->
        state.stripLayerStrokes[id]?.let { id to it }
      },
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

  private var previousTool = EditorTool.ERASER

  private class SelectionSnapshot(state:EditorUiState) {
    val currentPage=state.currentPage
    val activeLayerId=state.activeLayerId
    val layerStrokes=java.lang.ref.WeakReference(state.layerStrokes)
    val pageObjects=java.lang.ref.WeakReference(state.pageObjects)
    val lassoWorldPoints=state.lassoWorldPoints
    val selectedStrokeIndices=state.selectedStrokeIndices
    val selectedObjectIds=state.selectedObjectIds
    val selectedStrokeBoundsWorld=state.selectedStrokeBoundsWorld
  }
  private var pausedSelection: SelectionSnapshot? = null
  fun modeTool(tool: EditorTool) {
    val state=_uiState.value
    if(state.activeTool==EditorTool.LASSO) pausedSelection=SelectionSnapshot(state)
    val snapshot=pausedSelection
    selectTool(tool)
    pausedSelection=snapshot
  }

  fun selectTool(tool: EditorTool) {
    val selection=pausedSelection
    pausedSelection=null
    if(tool==EditorTool.LASSO && selection!=null) _uiState.update { now ->
      if(selection.currentPage==now.currentPage && selection.activeLayerId==now.activeLayerId &&
        selection.layerStrokes.get()===now.layerStrokes && selection.pageObjects.get()===now.pageObjects)
        now.copy(lassoWorldPoints=selection.lassoWorldPoints,selectedStrokeIndices=selection.selectedStrokeIndices,
          selectedObjectIds=selection.selectedObjectIds,selectedStrokeBoundsWorld=selection.selectedStrokeBoundsWorld)
      else now
    }
    val prev = _uiState.value.activeTool
    if (tool != prev) previousTool = prev
    if (tool != EditorTool.LASSO) clearLassoSelection()

    _uiState.update { it.copy(activeTool = tool) }
    if (tool == EditorTool.PDF_TEXT_EDIT) {
      ensureExtractedPdfParagraphsForVisiblePages()
    }
  }

  private var measuredPages: List<PageMeta>? = null
  private var measuredStrip = emptyList<PageStripMetric>()
  private var measuredBook: Triple<Boolean,Boolean,Boolean>? = null

  @Synchronized private fun metricsFor(pages: List<PageMeta>, mode: PageLayoutMode): List<PageStripMetric> {
    val meta = _uiState.value.meta
    val book = if (mode == PageLayoutMode.TWO_PAGE_SPREAD && meta?.linkedSpread == true)
      Triple(meta.coverAlone, meta.rightBinding, meta.hideSpine) else null
    if (book != null) {
      if (measuredPages !== pages || measuredBook != book) {
        measuredBook = book
        measuredPages = pages
        measuredStrip = bookMetrics(pages, book.first, book.second, book.third)
      }
      return measuredStrip
    }
    if (measuredBook != null) { measuredBook = null; measuredPages = null }
    val horizontal = mode == PageLayoutMode.HORIZONTAL_CONTINUOUS
    if (measuredPages !== pages || measuredStrip.firstOrNull()?.horizontal != horizontal) {
      measuredStrip = VerticalStripLayout.computeMetrics(pages, horizontal = horizontal)
      measuredPages = pages
    }
    return measuredStrip
  }

  private fun isContinuousStrip(state: EditorUiState): Boolean =
    state.joined || (state.pageLayoutMode.isContinuous && (state.meta?.mode==NotebookMode.PAGED || state.meta?.mode==NotebookMode.DOCUMENT) && state.foldComparePageIndex == null)

  private fun stripOrigin(state: EditorUiState, index: Int = state.currentPageIndex): Offset {
    if (!isContinuousStrip(state)) return Offset.Zero
    return metricsFor(state.pages, state.pageLayoutMode).getOrNull(index)?.origin ?: Offset.Zero
  }

  private fun activateLoadedStripPage(targetIndex: Int): PageMeta? {
    val state = _uiState.value
    val targetPage = state.pages.getOrNull(targetIndex) ?: return state.currentPage
    if (targetIndex == state.currentPageIndex) return targetPage
    // Never overwrite a page still being loaded with an empty layer or object list.
    val cachedStrokes = state.stripLayerStrokes[targetPage.id] ?: return null
    val cachedObjects = state.stripPageObjects[targetPage.id] ?: return null
    val cachedBmp = state.stripPdfBitmaps[targetPage.id]
    val nextLayerId = targetPage.layers.firstOrNull { it.id == state.activeLayerId }?.id
      ?: targetPage.layers.firstOrNull()?.id.orEmpty()
    _uiState.update {
      it.copy(
        currentPageIndex = targetIndex,
        activeLayerId = nextLayerId,
        layerStrokes = cachedStrokes,
        pageObjects = cachedObjects,
        pdfBitmap = cachedBmp,
      )
    }
    state.meta?.let { refreshHyperlinksForPage(it, targetPage) }
    resetPageHistory(targetPage, nextLayerId, cachedStrokes, cachedObjects)
    return targetPage
  }

  private fun stripPageAt(state: EditorUiState, point: Offset): Int {
    if (!isContinuousStrip(state)) return state.currentPageIndex
    if (state.joined) {
      val m = metricsFor(state.pages, state.pageLayoutMode)
      return state.leaves.minByOrNull { i -> kotlin.math.abs(point.x - point.x.coerceIn(m[i].start, m[i].end)) }
        ?: state.currentPageIndex
    }
    val axis = if (state.pageLayoutMode == PageLayoutMode.HORIZONTAL_CONTINUOUS) point.x else point.y
    return VerticalStripLayout.findPageIndexAtY(metricsFor(state.pages, state.pageLayoutMode), axis)
  }

  private fun loadStripRangeAsync(
    meta: NotebookMeta,
    pages: List<PageMeta>,
    range: IntRange,
    priority: Int = _uiState.value.currentPageIndex,
  ) {
    if (range.isEmpty()) return
    stripLoadJob?.cancel()
    stripLoadJob = launchPageRead {
      stripLoadMutex.withLock {
        val addedStrokes = mutableMapOf<String, Map<String, List<TimedStroke>>>()
        val addedObjects = mutableMapOf<String, PageObjects>()
        val addedBitmaps = mutableMapOf<String, Bitmap>()
        val snapshot = _uiState.value

        // Paint the requested sheet before spending time on neighbouring PDF previews.
        for (idx in range.sortedBy { abs(it - priority) }) {
          kotlinx.coroutines.currentCoroutineContext().ensureActive()
          val p = pages.getOrNull(idx) ?: continue
          if (p.id !in snapshot.stripLayerStrokes) {
            addedStrokes[p.id] = loadPageStrokes(p)
          }
          kotlinx.coroutines.currentCoroutineContext().ensureActive()
          val objs = snapshot.stripPageObjects[p.id] ?: repository.loadPageObjects(notebookId, p.id).also {
            addedObjects[p.id] = it
          }
          if (idx == priority && p.id in addedStrokes && range.first != range.last) {
            _uiState.update { live ->
              if (live.pages !== pages || live.pageLayoutMode != snapshot.pageLayoutMode || p.id in live.stripLayerStrokes) live
              else live.copy(stripLayerStrokes = live.stripLayerStrokes + (p.id to addedStrokes.getValue(p.id)),
                stripPageObjects = live.stripPageObjects + (p.id to objs))
            }
          }
          if ((meta.hasPdf || p.pdfSourceFileName != null) && p.pdfPageIndex != null && p.id !in snapshot.stripPdfBitmaps) {
            kotlinx.coroutines.currentCoroutineContext().ensureActive()
            loadPdfBitmapIfNeeded(meta, p, objs, range.last - range.first + 1)?.let { bmp ->
              kotlinx.coroutines.currentCoroutineContext().ensureActive()
              addedBitmaps[p.id] = bmp
              if (idx == priority && range.first != range.last) {
                _uiState.update { live ->
                  if (live.pages !== pages || live.pageLayoutMode != snapshot.pageLayoutMode || p.id in live.stripPdfBitmaps) live
                  else live.copy(stripPdfBitmaps = live.stripPdfBitmaps + (p.id to bmp))
                }
              }
            }
          }
        }

        val keepIds = range.mapNotNullTo(mutableSetOf()) { pages.getOrNull(it)?.id }
        _uiState.update { cur ->
          if (cur.pages !== pages || cur.pageLayoutMode != snapshot.pageLayoutMode) return@update cur
          val current = cur.currentPage?.id
          // An edit made while I/O was pending wins over the older disk snapshot.
          val bitmaps = (addedBitmaps + cur.stripPdfBitmaps).filterKeys { it in keepIds || it == current }
          cur.copy(
            stripLayerStrokes = (addedStrokes + cur.stripLayerStrokes).filterKeys { it in keepIds || it == current },
            stripPageObjects = (addedObjects + cur.stripPageObjects).filterKeys { it in keepIds || it == current },
            stripPdfBitmaps = bitmaps,
            pdfBitmap = current?.let { bitmaps[it] } ?: cur.pdfBitmap,
          )
        }
      }
      // A fast pan can finish before the new center page has been read.
      if (isContinuousStrip(_uiState.value)) updateVerticalViewportIfKnown()
      if (_uiState.value.activeTool == EditorTool.PDF_TEXT_EDIT) {
        ensureExtractedPdfParagraphsForVisiblePages()
      }
    }
  }

  fun updateVerticalViewport(viewportWidthPx: Float, viewportHeightPx: Float, density: Float) {
    if (viewportWidthPx <= 0f || viewportHeightPx <= 0f || density <= 0f) return
    lastViewportMetrics = Triple(viewportWidthPx, viewportHeightPx, density)
    val state = _uiState.value
    val meta = state.meta ?: return
    if (state.joined || !isContinuousStrip(state) || state.pages.isEmpty()) return

    val metrics = metricsFor(state.pages, state.pageLayoutMode)
    val scale = (state.camera.zoom * density).coerceAtLeast(1e-4f)
    val horizontal = state.pageLayoutMode == PageLayoutMode.HORIZONTAL_CONTINUOUS
    val start = -(if (horizontal) state.camera.panX else state.camera.panY) / scale
    val end = start + (if (horizontal) viewportWidthPx else viewportHeightPx) / scale
    val newRange = VerticalStripLayout.visiblePageIndices(metrics, start, end, bufferPages = WritingLoad.budget().neighbours)
    val centerIdx = VerticalStripLayout.centerPageIndex(metrics, (start + end) / 2f)

    val rangeChanged = newRange != state.visibleStripRange
    val noInFlightGesture = eraseWorkingStrokes == null &&
      shapeStartWorld == null &&
      tapeStartWorld == null &&
      state.verticalSpaceGuideYDp == null &&
      state.selectedStrokeIndices.isEmpty()

    if (rangeChanged) {
      // Drop offscreen PDF references before allocating the next previews.
      // Retain the editing page until the new center is ready. Ink and objects
      // stay under the existing save/history handoff.
      val keep = newRange.mapNotNullTo(mutableSetOf()) { state.pages.getOrNull(it)?.id }
      _uiState.update { live ->
        if (live.pages !== state.pages || live.pageLayoutMode != state.pageLayoutMode) live
        else live.copy(visibleStripRange = newRange,
          stripPdfBitmaps = live.stripPdfBitmaps.filterKeys { it in keep || it == live.currentPage?.id })
      }
      loadStripRangeAsync(meta, state.pages, newRange, centerIdx)
    }
    if (noInFlightGesture && centerIdx != state.currentPageIndex && state.pages.getOrNull(centerIdx)?.id in _uiState.value.stripLayerStrokes) {
      activateLoadedStripPage(centerIdx)
    }
  }

  private fun updateVerticalViewportIfKnown() {
    val vm = lastViewportMetrics ?: return
    updateVerticalViewport(vm.first, vm.second, vm.third)
  }

  fun selectShapeType(type: ShapeType) {
    _uiState.update { it.copy(selectedShapeType = type, activeTool = EditorTool.SHAPE) }
  }

  fun selectPenSlot(index: Int) {
    if (_uiState.value.activeTool != EditorTool.PEN) previousTool = _uiState.value.activeTool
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
    stabilization: Float? = null,
    pressureGamma: Float? = null,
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
      sizeDp = (sizeDp ?: current.sizeDp).coerceIn(0.1f, 48f),
      alpha = nextAlpha.coerceIn(0.05f, 1f),
      stabilization = (stabilization ?: current.stabilization).coerceIn(0f, 1f),
      pressureGamma = (pressureGamma ?: current.pressureGamma).coerceIn(0.5f, 2f),
    )
    val updatedBox = state.penBox.toMutableList().apply { set(index, updatedSlot) }
    _uiState.update { it.copy(penBox = updatedBox) }
    persistPens(updatedBox)
  }

  fun removeRecentPenColor(colorHex: Long) {
    val rgb = colorHex and 0xFFFFFFL
    val state = _uiState.value
    val remaining = state.settings.recentPenColors.filterNot { (it and 0xFFFFFFL) == rgb }
    if (remaining.isEmpty()) return
    updateSettingsInline { it.copy(recentPenColors = remaining) }
  }

  fun selectRecentColor(colorHex: Long) {
    val cleanHex = 0xFF000000L or (colorHex and 0xFFFFFFL)
    val state = _uiState.value
    val index = state.selectedSlotIndex
    val current = state.penBox.getOrNull(index) ?: return
    val updatedSlot = current.copy(colorHex = cleanHex)
    val updatedBox = state.penBox.toMutableList().apply { set(index, updatedSlot) }
    _uiState.update { it.copy(penBox = updatedBox, activeTool = EditorTool.PEN) }
    persistPens(updatedBox)
  }

  fun addAndSelectColor(colorHex: Long) {
    val rgb = colorHex and 0xFFFFFFL
    val cleanHex = 0xFF000000L or rgb
    val state = _uiState.value
    val nextRecent = (listOf(cleanHex) + state.settings.recentPenColors.filterNot { (it and 0xFFFFFFL) == rgb }).take(48)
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
    persistPens(updatedBox)
    persistenceQueue.trySend {
      repository.saveSettings(updatedSettings)
    }
  }

  fun transformCamera(centroid: Offset, panDelta: Offset, zoomChange: Float) {
    _uiState.update { st ->
      val metrics = lastViewportMetrics
      val nextCam = st.camera.transformBy(
        centroid = centroid,
        panDelta = panDelta,
        zoomChange = if (st.isZoomLocked) 1f else zoomChange,
        leftHandedMode = st.settings.leftHandedMode && !st.joined && st.pageLayoutMode != PageLayoutMode.HORIZONTAL_CONTINUOUS,
        viewportWidthPx = metrics?.first ?: 0f,
        pageWidthDp = st.currentPage?.totalWidthDp ?: PageMeta.DEFAULT_PAGE_WIDTH_DP,
        density = metrics?.third ?: 0f,
      )
      val limited = if (metrics != null && isContinuousStrip(st)) {
        val layout = metricsFor(st.pages, st.pageLayoutMode)
        val width = if (st.joined) st.leaves.maxOf { layout[it].end }
          else if (st.pageLayoutMode == PageLayoutMode.HORIZONTAL_CONTINUOUS) layout.last().end else st.currentPage?.totalWidthDp ?: 1f
        val height = if (st.joined) st.leaves.maxOf { layout[it].heightDp }
          else if (st.pageLayoutMode == PageLayoutMode.VERTICAL_CONTINUOUS) layout.last().end else st.currentPage?.totalHeightDp ?: 1f
        nextCam.bounded(metrics.first, metrics.second, width, height, metrics.third)
      } else nextCam
      st.copy(camera = limited)
    }
    updateVerticalViewportIfKnown()
  }

  fun setCamera(camera: CanvasCamera) {
    _uiState.update { it.copy(camera = camera) }
    updateVerticalViewportIfKnown()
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
    _uiState.update { it.copy(isReadingMode = !it.isReadingMode, selectedObjectId = null) }
  }

  fun updateSettingsInline(transform: (AppSettings) -> AppSettings) {
    val next = transform(_uiState.value.settings)
    _uiState.update { it.copy(settings = next) }
    persistenceQueue.trySend { repository.saveSettings(next) }
  }

  fun setFingerTouchMode(mode: FingerTouchMode) {
    updateSettingsInline { it.withFingerMode(mode) }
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

  fun setEraserSize(size: com.mynote.app.data.EraserSize) {
    updateSettingsInline { it.copy(eraserSize = size, customEraserDiameter = 0f) }
  }

  fun setEraserMode(mode: EraserMode) {
    updateSettingsInline { it.copy(eraserMode = mode) }
    _uiState.update { it.copy(eraserMode = mode, activeTool = EditorTool.ERASER) }
  }

  fun toggleCanvasLock() {
    val next = !_uiState.value.isCanvasLocked
    _uiState.update {
      it.copy(
        isCanvasLocked = next,
        statusMessage = if (next) "画面スクロールを完全固定しました" else "画面固定を解除しました",
      )
    }
  }

  private var lastPenButton: Pair<StylusButtonAction,Long>?=null
  fun onStylusButtonAction(action: StylusButtonAction) {
    val time=android.os.SystemClock.elapsedRealtime()
    if(lastPenButton?.let { it.first==action && time-it.second in 0..85 }==true) return
    lastPenButton=action to time
    when (action) {
      StylusButtonAction.PREVIOUS_TOOL -> selectTool(previousTool)
      StylusButtonAction.LASSO -> selectTool(EditorTool.LASSO)
      StylusButtonAction.PAN -> selectTool(EditorTool.PAN)
      StylusButtonAction.ERASER -> selectTool(EditorTool.ERASER)
      StylusButtonAction.UNDO -> undo()
      StylusButtonAction.SWITCH_PEN -> {
        val nextSlot = (_uiState.value.selectedSlotIndex + 1) % _uiState.value.penBox.size.coerceAtLeast(1)
        selectPenSlot(nextSlot)
      }
      else -> Unit
    }
  }

  fun toggleRulerVisible() {
    _uiState.update { it.copy(isRulerVisible = !it.isRulerVisible) }
  }

  fun moveRuler(dxDp: Float, dyDp: Float) {
    _uiState.update { st ->
      val pageH = st.currentPage?.totalHeightDp ?: PageMeta.DEFAULT_PAGE_HEIGHT_DP
      st.copy(
        rulerOriginXDp = (st.rulerOriginXDp + dxDp).coerceIn(-300f, 700f),
        rulerYDp = (st.rulerYDp + dyDp).coerceIn(24f, (pageH - 24f).coerceAtLeast(240f)),
      )
    }
  }

  fun moveRuler(deltaYDp: Float) = moveRuler(0f, deltaYDp)

  fun setRulerLock() { _uiState.update{it.copy(angleLocked=!it.angleLocked)} }
  fun setSnap() { _uiState.update{it.copy(rulerSnap=!it.rulerSnap)} }
  fun nextZoomMargin() { _uiState.update{it.copy(marginForZoom=(it.marginForZoom+20f)%100f)} }
  fun rotateRuler(deltaDeg: Float) {
    if(_uiState.value.angleLocked)return
    _uiState.update { st ->
      var next = (st.rulerAngleDeg + deltaDeg) % 180f
      if (next < 0f) next += 180f
      st.copy(rulerAngleDeg = next)
    }
  }

  fun toggleProtractorVisible() {
    _uiState.update { it.copy(isProtractorVisible = !it.isProtractorVisible) }
  }

  fun moveProtractor(dxDp: Float, dyDp: Float) {
    _uiState.update { st ->
      val pageW = st.currentPage?.totalWidthDp ?: PageMeta.DEFAULT_PAGE_WIDTH_DP
      val pageH = st.currentPage?.totalHeightDp ?: PageMeta.DEFAULT_PAGE_HEIGHT_DP
      st.copy(
        protractorCenterDp = Offset(
          (st.protractorCenterDp.x + dxDp).coerceIn(40f, (pageW - 40f).coerceAtLeast(80f)),
          (st.protractorCenterDp.y + dyDp).coerceIn(40f, (pageH - 40f).coerceAtLeast(80f)),
        ),
      )
    }
  }

  fun rotateProtractor(deltaDeg: Float) {
    _uiState.update { st ->
      var next = (st.protractorAngleDeg + deltaDeg) % 360f
      if (next < 0f) next += 360f
      st.copy(protractorAngleDeg = next)
    }
  }

  fun toggleCompassVisible() {
    _uiState.update { it.copy(isCompassVisible = !it.isCompassVisible) }
  }

  fun moveCompass(dxDp: Float, dyDp: Float) {
    _uiState.update { st ->
      val pageW = st.currentPage?.totalWidthDp ?: PageMeta.DEFAULT_PAGE_WIDTH_DP
      val pageH = st.currentPage?.totalHeightDp ?: PageMeta.DEFAULT_PAGE_HEIGHT_DP
      st.copy(
        compassCenterDp = Offset(
          (st.compassCenterDp.x + dxDp).coerceIn(20f, (pageW - 20f).coerceAtLeast(80f)),
          (st.compassCenterDp.y + dyDp).coerceIn(20f, (pageH - 20f).coerceAtLeast(80f)),
        ),
      )
    }
  }

  fun resizeCompass(deltaRadiusDp: Float) {
    if(_uiState.value.radiusLocked)return
    _uiState.update { st ->
      st.copy(compassRadiusDp = (st.compassRadiusDp + deltaRadiusDp).coerceIn(24f, 420f))
    }
  }

  fun precisionTool(center:Offset,radius:Float,start:Float,end:Float,fixed:Boolean,operation:Int){
    val st=_uiState.value
    val p=st.currentPage?:return
    if(operation==0){
      _uiState.update{it.copy(isProtractorVisible=true,protractorCenterDp=center,protractorAngleDeg=start)}
    }else{
      _uiState.update{it.copy(isCompassVisible=true,compassCenterDp=center,compassRadiusDp=radius,radiusLocked=fixed)}
      if(operation==2)stampCompassCircle()
      if(operation==3){
        val shape=ShapeItem(type=ShapeType.ARC,x1=center.x-radius,y1=center.y-radius,x2=center.x+radius,y2=center.y+radius,
          strokeColorHex=st.currentSlot.colorHex,strokeWidthDp=st.currentSlot.sizeDp,
          arcStart=start,arcSweep=clockwise(start,end))
        updateAndPersistObjects(p.id,st.pageObjects.copy(shapes=st.pageObjects.shapes+shape),selectObjectId=shape.id)
      }
    }
  }
  fun revisePolygon(original:ShapeItem,vertices:List<NormalizedPoint>){
    val state=_uiState.value
    val page=state.currentPage?:return
    if(original !in state.pageObjects.shapes)return
    updateAndPersistObjects(page.id,state.pageObjects.copy(shapes=state.pageObjects.shapes.map{
      if(it.id==original.id)it.copy(type=ShapeType.POLYGON,points=vertices) else it
    }),selectObjectId=original.id)
  }
  fun stampCompassCircle() {
    val st = _uiState.value
    val pageId = st.currentPage?.id ?: return
    val c = st.compassCenterDp
    val r = st.compassRadiusDp
    val slot = st.currentSlot
    val circle = ShapeItem(
      type = ShapeType.CIRCLE,
      x1 = c.x - r,
      y1 = c.y - r,
      x2 = c.x + r,
      y2 = c.y + r,
      strokeColorHex = slot.colorHex,
      strokeWidthDp = slot.sizeDp.coerceIn(1.5f, 10f),
      fillColorHex = slot.colorHex,
      fillAlpha = 0.04f,
    )
    updateAndPersistObjects(pageId, st.pageObjects.copy(shapes = st.pageObjects.shapes + circle), selectObjectId = circle.id)
    _uiState.update { it.copy(statusMessage = "コンパスで真円 (半径 ${r.toInt()}dp) を作図しました") }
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
      val margin=state.marginForZoom.coerceAtMost((page.totalWidthDp-r.width).coerceAtLeast(0f))
      Rect(margin,ny,margin+r.width,ny+r.height)
    }
    _uiState.update { it.copy(zoomBoxWorldRect = next) }
  }

  private fun fitDisplayPage(page: PageMeta): CanvasCamera? = lastViewportMetrics?.let { (w, h, density) ->
    CanvasCamera.fitPageToViewport(w, h, page.totalWidthDp, page.totalHeightDp, density, 48f * density)
  }

  private var requestedPartner: String? = null

  fun loadSpreadPartner() {
    val state = _uiState.value
    if (state.pageLayoutMode != PageLayoutMode.TWO_PAGE_SPREAD || state.foldComparePageIndex != null) return
    val meta = state.meta ?: return
    val next = if (state.joined && state.leaves.first == state.leaves.last) null
      else state.pages.getOrNull(state.startIndex + 1)
    if (next?.id == state.spreadNextPageId || (next?.id == requestedPartner && stripLoadJob?.isActive == true)) return
    requestedPartner = next?.id
    stripLoadJob?.cancel()
    _uiState.update { it.copy(spreadNextPdfBitmap = null, spreadNextPageId = null) }
    if (next == null) return
    stripLoadJob = launchPageRead {
      val (strokes, objects) = loadPageContentPair(next)
      val bitmap = loadPdfBitmapIfNeeded(meta, next, objects)
      _uiState.update { cur ->
        if (cur.pageLayoutMode != PageLayoutMode.TWO_PAGE_SPREAD ||
          cur.pages.getOrNull(cur.startIndex + 1)?.id != next.id) return@update cur
        cur.copy(spreadNextPageId = next.id, spreadNextPdfBitmap = bitmap,
          stripPdfBitmaps = cur.stripPdfBitmaps + listOfNotNull(bitmap?.let { next.id to it }),
          stripLayerStrokes = cur.stripLayerStrokes + (next.id to strokes),
          stripPageObjects = cur.stripPageObjects + (next.id to objects))
      }
    }
  }

  private val layoutCameras = mutableMapOf<PageLayoutMode, Pair<String?,CanvasCamera>>()
  fun setPageLayoutMode(mode: PageLayoutMode) {
    val state = _uiState.value
    val prevMode = state.pageLayoutMode
    if (prevMode == mode && state.foldComparePageIndex == null) return
    val density = lastViewportMetrics?.third ?: 2.5f
    val origin = stripOrigin(state)
    val fitted = if ((state.meta?.mode==NotebookMode.PAGED || state.meta?.mode==NotebookMode.DOCUMENT)) state.currentPage?.let(::fitDisplayPage) else null
    layoutCameras[prevMode] = state.currentPage?.id to VerticalStripLayout.pageCameraFor(state.camera,origin.y,density,origin.x)
    val localCamera = layoutCameras[mode]?.takeIf { it.first==state.currentPage?.id }?.second
      ?: fitted ?: VerticalStripLayout.pageCameraFor(state.camera, origin.y, density, origin.x)
    val nextCamera = if (mode.isContinuous && (state.meta?.mode==NotebookMode.PAGED || state.meta?.mode==NotebookMode.DOCUMENT)) {
      localCamera.inStrip(metricsFor(state.pages, mode).getOrNull(state.currentPageIndex), density)
    } else localCamera

    stripLoadJob?.cancel()
    pageLoadJob?.cancel()
    _uiState.update { current ->
      val remembered = if (mode.rememberLayout) current.meta?.copy(lastPageLayout = mode) else current.meta
      current.copy(meta = remembered, pageLayoutMode = mode, camera = nextCamera, spreadNextPageId = null, spreadNextPdfBitmap = null,
        foldComparePageIndex = null, foldComparePdfBitmap = null)
    }
    if (mode == PageLayoutMode.SINGLE || mode == PageLayoutMode.TWO_PAGE_SPREAD) {
      _uiState.update { cur ->
        val id = cur.currentPage?.id
        cur.copy(stripLayerStrokes = cur.stripLayerStrokes.filterKeys { it == id },
          stripPageObjects = cur.stripPageObjects.filterKeys { it == id },
          stripPdfBitmaps = cur.stripPdfBitmaps.filterKeys { it == id })
      }
    }
    if ((state.meta?.mode==NotebookMode.PAGED || state.meta?.mode==NotebookMode.DOCUMENT) && mode.rememberLayout) scheduleDeferredMetaFlush()
    if (mode.isContinuous) {
      updateVerticalViewportIfKnown()
      state.meta?.let { m ->
        val visRange = _uiState.value.visibleStripRange
        if (visRange == state.visibleStripRange || stripLoadJob?.isActive != true) loadStripRangeAsync(m, state.pages, visRange)
      }
    } else if (mode == PageLayoutMode.TWO_PAGE_SPREAD) {
      val start = bookStart(state.currentPageIndex, state.meta?.let { it.linkedSpread && it.coverAlone } == true)
      if (start != state.currentPageIndex) selectPage(start) else loadSpreadPartner()
    } else if (mode == PageLayoutMode.FOUR_PAGE_GRID) {
      val meta = state.meta ?: return
      val gridStart = (state.currentPageIndex / 4) * 4
      val gridEnd = (gridStart + 3).coerceAtMost(state.pages.lastIndex)
      if (gridStart <= gridEnd) {
        loadStripRangeAsync(meta, state.pages, gridStart..gridEnd)
      }
    }
  }

  fun switchPenCase(profile: PenCaseProfile) {
    _uiState.update { it.copy(penBox = profile.slots.ifEmpty { defaultPenBox() }, selectedSlotIndex = 0) }
    if (_uiState.value.meta?.localPenBox == null) updateSettingsInline { it.copy(activePenCaseId = profile.id) }
    persistPens(_uiState.value.penBox)
  }

  fun saveCurrentAsNewPenCase(name: String) {
    val state = _uiState.value
    val profile = PenCaseProfile(name = name.trim().ifBlank { "ペンケース ${state.penCases.size + 1}" }, slots = state.penBox)
    val next = state.penCases + profile
    _uiState.update { it.copy(penCases = next, statusMessage = "ペンケース「${profile.name}」を保存しました") }
    if (_uiState.value.meta?.localPenBox == null) updateSettingsInline { it.copy(activePenCaseId = profile.id) }
    persistenceQueue.trySend { repository.savePenCases(next) }
  }

  fun renamePenCase(caseId: String, newName: String) {
    val trimmed = newName.trim()
    if (trimmed.isEmpty()) return
    val next = _uiState.value.penCases.map { if (it.id == caseId) it.copy(name = trimmed) else it }
    _uiState.update { it.copy(penCases = next, statusMessage = "ペンケース名を変更しました") }
    persistenceQueue.trySend { repository.savePenCases(next) }
  }

  fun deletePenCase(caseId: String) {
    val next = _uiState.value.penCases.filterNot { it.id == caseId }
    _uiState.update { it.copy(penCases = next, statusMessage = "ペンケースを削除しました") }
    persistenceQueue.trySend { repository.savePenCases(next) }
  }

  fun removeClipboard(entry: ClipboardEntry) {
    viewModelScope.launch {
      try {
        repository.removeClipboardEntry(entry.id)
        _uiState.update { state -> state.copy(clipboardHistory = state.clipboardHistory.filterNot { it.id == entry.id }) }
      } catch (cancel: kotlinx.coroutines.CancellationException) { throw cancel }
      catch (_: Exception) { reportStatus("履歴から削除できませんでした") }
    }
  }

  fun setAllPaper(template:PaperTemplate) {
    _uiState.update { state ->
      state.copy(meta=state.meta?.copy(template=template,nextPaper=null),
        pages=state.pages.map { p ->
          if(p.pdfPageIndex!=null || p.isCoverPage) p else p.copy(templateOverride=null,customSvgTemplate=null,showTemplateLines=true)
        },statusMessage="表紙・PDF以外の全ページの罫線を変更しました")
    }
    persistDocument()
  }

  fun setPageTemplate(template: PaperTemplate, currentPageOnly: Boolean) {
    val state = _uiState.value
    if (currentPageOnly) {
      val idx = state.currentPageIndex
      val page = state.currentPage ?: return
      val updatedPages = state.pages.toMutableList().apply {
        set(idx, page.copy(templateOverride = template, customSvgTemplate = null, showTemplateLines = true))
      }
      _uiState.update { it.copy(pages = updatedPages, statusMessage = "このページのテンプレートを変更しました") }
      pushCurrentPageSnapshot()
    } else {
      val currentMeta = state.meta ?: return
      val idx = state.currentPageIndex
      val page = state.currentPage
      val updatedPages = if (page != null) {
        state.pages.toMutableList().apply { set(idx, page.copy(templateOverride = null, customSvgTemplate = null)) }
      } else state.pages
      _uiState.update { it.copy(meta = currentMeta.copy(template = template, nextPaper = null), pages = updatedPages, statusMessage = "ノートの標準テンプレートを変更しました") }
      pushCurrentPageSnapshot()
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
    pushCurrentPageSnapshot()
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
    pushCurrentPageSnapshot()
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

  fun rotateCurrentPage() = rotatePage(_uiState.value.currentPageIndex)

  fun rotatePage(idx: Int) = turnPage(idx, 90)

  fun rotateBack() = turnPage(_uiState.value.currentPageIndex, 270)

  private fun turnPage(idx: Int, delta: Int) {
    val state = _uiState.value
    val page = state.pages.getOrNull(idx) ?: return
    val meta = state.meta ?: return
    val nextRot = (page.rotationDegrees + delta) % 360
    val rotatedPage = page.copy(rotationDegrees = nextRot)
    val updatedPages = state.pages.toMutableList().apply { set(idx, rotatedPage) }
    _uiState.update { it.copy(pages = updatedPages, statusMessage = "${idx + 1}ページ目を $nextRot° に回転しました") }
    if (idx != state.currentPageIndex) {
      persistDocument()
      return
    }
    pushCurrentPageSnapshot()
    viewModelScope.launch {
      val freshPdf = loadPdfBitmapIfNeeded(meta, rotatedPage)
      _uiState.update { current ->
        if (current.currentPage?.let { it.id == rotatedPage.id && it.rotationDegrees == rotatedPage.rotationDegrees } == true) current.copy(pdfBitmap = freshPdf) else current
      }
    }
    persistDocument()
  }

  // --- Ink Strokes (with Hold-to-Shape, Scratch-out, Highlighter Straighten, & Auto-Text Pen) & Eraser ---

  fun onStrokesFinished(
    newStrokes: List<Stroke>,
    isPageLocalCoordinates: Boolean = false,
  ) {
    if (newStrokes.isEmpty()) return
    if (System.currentTimeMillis() <= suppressMicroStrokeUntilMs &&
      newStrokes.all { s ->
        val box = s.shape.computeBoundingBox()
        box == null || ((box.xMax - box.xMin) < 8f && (box.yMax - box.yMin) < 8f)
      }
    ) {
      return
    }
    var state = _uiState.value
    if (!isPageLocalCoordinates && state.joined && state.leaves.first != state.leaves.last && state.meta?.hideSpine == true) {
      val metrics = metricsFor(state.pages, state.pageLayoutMode)
      val left = state.leaves.minBy { metrics[it].leftXDp }
      val right = state.leaves.maxBy { metrics[it].leftXDp }
      val spine = metrics[right].leftXDp
      val crosses = newStrokes.any { s -> s.shape.computeBoundingBox()?.let { it.xMin < spine && it.xMax >= spine } == true }
      if (crosses) {
        val parts = newStrokes.flatMap { splitAtSpine(it, spine) }.groupBy({ if (it.first) right else left }, { it.second })
        if (parts.keys.any { state.pages[it].id !in state.stripLayerStrokes }) return reportStatus("見開きを読み込んでいます。少し待ってから書いてください")
        if (parts.keys.any { index ->
            val layers = state.pages[index].layers
            (layers.find { it.id == state.activeLayerId } ?: layers.firstOrNull())?.isLocked != false
          }) return reportStatus("ロックされたページがあります。両方のレイヤーを解除してください")
        if (parts.size == 1) {
          val index = parts.keys.first()
          if (activateLoadedStripPage(index) == null) return
          val local = if (index == left) newStrokes else newStrokes.map { StrokeTransform.transform(TimedStroke(it), -spine, 0f).stroke }
          commitLocalizedStrokesOnActivePage(local)
          return
        }
        // A line across the binding is one undo action, even though storage is per page.
        val other = state.pages[if (state.currentPageIndex == left) right else left]
        val previous = state.stripLayerStrokes[other.id] ?: return
        historyManager.attachCompanion(other.id, previous)
        val now = System.currentTimeMillis()
        val edits = parts.map { (index, strokes) ->
          val p = state.pages[index]
          val layer = p.layers.firstOrNull { it.id == state.activeLayerId } ?: p.layers.first()
          val existing = if (index == state.currentPageIndex) state.layerStrokes else previous
          val next = InkChunks.append(existing[layer.id].orEmpty(), strokes.map {
            val timed = TimedStroke(it, now)
            if (index == left) timed else StrokeTransform.transform(timed, -spine, 0f)
          })
          Triple(p.id, layer.id, existing + (layer.id to next))
        }
        val maps = edits.associate { it.first to it.third }
        _uiState.update { cur ->
          cur.copy(layerStrokes = maps.getValue(state.pages[state.currentPageIndex].id),
            stripLayerStrokes = cur.stripLayerStrokes + maps, strokeRenderGeneration = cur.strokeRenderGeneration + 1)
        }
        pushCurrentPageSnapshot()
        pendingStudyStrokes += newStrokes.size
        for ((id, layer, map) in edits) persistLayer(id, layer, map.getValue(layer))
        return
      }
    }
    if (!isPageLocalCoordinates && isContinuousStrip(state)) {
      val firstBox = newStrokes.first().shape.computeBoundingBox()
      val center = firstBox?.let { Offset((it.xMin + it.xMax) / 2f, (it.yMin + it.yMax) / 2f) } ?: Offset.Zero
      val targetIdx = stripPageAt(state, center)
      if (targetIdx != state.currentPageIndex) {
        activateLoadedStripPage(targetIdx) ?: return reportStatus("ページの読み込み中です。もう一度お試しください")
        state = _uiState.value
      }
    }
    val origin = if (isPageLocalCoordinates) Offset.Zero else stripOrigin(state)
    val localizedStrokes = if (origin != Offset.Zero) {
      newStrokes.map { StrokeTransform.transform(TimedStroke(it), dx = -origin.x, dy = -origin.y).stroke }
    } else {
      newStrokes
    }
    commitLocalizedStrokesOnActivePage(localizedStrokes)
  }

  fun onStrokesFinishedForPage(
    targetPageIndex: Int,
    newStrokes: List<Stroke>,
  ) {
    if (newStrokes.isEmpty()) return
    val curIdx = _uiState.value.currentPageIndex
    if (targetPageIndex == curIdx) {
      onStrokesFinished(newStrokes, isPageLocalCoordinates = true)
      return
    }
    val targetPage = _uiState.value.pages.getOrNull(targetPageIndex) ?: return
    val preferredLayerId = _uiState.value.activeLayerId
    val layer = targetPage.layers.firstOrNull { it.id == preferredLayerId }
      ?: targetPage.layers.firstOrNull()
      ?: return
    if (layer.isLocked) return
    val layerId = layer.id
    viewModelScope.launch {
      val existing = _uiState.value.stripLayerStrokes[targetPage.id]?.get(layerId)
        ?: repository.loadLayerStrokes(notebookId, targetPage.id, layerId)
      val now = System.currentTimeMillis()
      val added = newStrokes.map { TimedStroke(it, now) }
      val nextList = InkChunks.append(existing, added)
      _uiState.update { cur ->
        val pageMap = (cur.stripLayerStrokes[targetPage.id] ?: emptyMap()) + (layerId to nextList)
        cur.copy(stripLayerStrokes = cur.stripLayerStrokes + (targetPage.id to pageMap))
      }
      persistLayer(targetPage.id, layerId, nextList)
    }
  }

  fun startEraseForPage(targetPageIndex: Int) {
    val state = _uiState.value
    val targetPage = state.pages.getOrNull(targetPageIndex) ?: return
    val layer = targetPage.layers.firstOrNull { it.id == state.activeLayerId }
      ?: targetPage.layers.firstOrNull()
      ?: return
    if (layer.isLocked) return
    secondaryErasePageId = targetPage.id
    secondaryEraseLayerId = layer.id
    secondaryErasePrevPoint = null
    secondaryEraseWorkingStrokes = if (state.currentPage?.id == targetPage.id) {
      state.layerStrokes[layer.id]
    } else {
      state.stripLayerStrokes[targetPage.id]?.get(layer.id)
    } ?: emptyList()
  }

  fun eraseDragForPage(
    targetPageIndex: Int,
    screenX: Float,
    screenY: Float,
    density: Float,
    paneCamera: CanvasCamera,
    pressure: Float = 0.5f,
  ) {
    val state = _uiState.value
    val targetPage = state.pages.getOrNull(targetPageIndex) ?: return
    val pageId = targetPage.id
    val layer = targetPage.layers.firstOrNull { it.id == (secondaryEraseLayerId ?: state.activeLayerId) }
      ?: targetPage.layers.firstOrNull()
      ?: return
    if (layer.isLocked) return
    val layerId = layer.id
    val currentVec = MutableVec(screenX, screenY)
    val prev = secondaryErasePrevPoint
    val effFilter = state.eraserFilter
    if ((effFilter == EraserFilter.ALL && state.eraserMode == EraserMode.STROKE_ALL) || effFilter == EraserFilter.SHAPES_ONLY) {
      val curObjs = if (state.currentPage?.id == pageId) state.pageObjects else state.stripPageObjects[pageId] ?: PageObjects()
      if (curObjs.fillRegions.isNotEmpty()) {
        val wp = paneCamera.screenToWorldPoint(Offset(screenX, screenY), density)
        val hitIds = curObjs.fillRegions.filter { region ->
          region.points.size >= 3 && StrokeTransform.isPointInPolygon(wp.x, wp.y, region.points.map { it.x to it.y })
        }.map { it.id }.toSet()
        if (hitIds.isNotEmpty()) {
          mutatePageObjectsForPage(targetPageIndex, persist = true) { objs ->
            objs.copy(fillRegions = objs.fillRegions.filterNot { it.id in hitIds })
          }
        }
      }
    }
    if (prev == null) {
      secondaryErasePageId = pageId
      secondaryEraseLayerId = layerId
      secondaryErasePrevPoint = currentVec
      secondaryEraseWorkingStrokes = InkChunks.indexed(if (state.currentPage?.id == pageId) {
        state.layerStrokes[layerId]
      } else {
        state.stripLayerStrokes[pageId]?.get(layerId)
      } ?: emptyList())
      if (state.eraserMode != EraserMode.PARTIAL_SEGMENT) return
    }

    val working = secondaryEraseWorkingStrokes
      ?: (if (state.currentPage?.id == pageId) state.layerStrokes[layerId] else state.stripLayerStrokes[pageId]?.get(layerId))
      ?: emptyList()
    val worldToScreen: AndroidMatrix = paneCamera.worldToScreenAndroidMatrix(density)
    val meshToEraser: AffineTransform = createAffineTransform(worldToScreen) ?: AffineTransform.IDENTITY
    val from = prev ?: currentVec
    val segment = MutableSegment(from, currentVec)
    val effectivePad = state.settings.eraserSize.radiusPx(density, pressure, state.settings.pressureEraseEnabled, state.settings.customEraserDiameter)
    val eraserBox = MutableParallelogram().populateFromSegmentAndPadding(segment, effectivePad)

    val survivors: List<TimedStroke> = if (effFilter == EraserFilter.TAPE_ONLY || effFilter == EraserFilter.SHAPES_ONLY) {
      val worldPt = paneCamera.screenToWorldPoint(Offset(screenX, screenY), density)
      mutatePageObjectsForPage(targetPageIndex, persist = false) { objs ->
        when (effFilter) {
          EraserFilter.TAPE_ONLY -> objs.copy(tapes = objs.tapes.filterNot { t -> worldPt.x in t.x..(t.x + t.widthDp) && worldPt.y in t.y..(t.y + t.heightDp) })
          EraserFilter.SHAPES_ONLY -> objs.copy(shapes = objs.shapes.filterNot { s -> worldPt.x in minOf(s.x1, s.x2)..maxOf(s.x1, s.x2) && worldPt.y in minOf(s.y1, s.y2)..maxOf(s.y1, s.y2) })
          else -> objs
        }
      }
      working
    } else {
      val onlyHighlighter = state.eraserMode == EraserMode.HIGHLIGHTER_ONLY || effFilter == EraserFilter.HIGHLIGHTER_ONLY
      val skipHighlighter = effFilter == EraserFilter.INK_ONLY
      val start = paneCamera.screenToWorldPoint(Offset(from.x, from.y), density)
      val end = paneCamera.screenToWorldPoint(Offset(screenX, screenY), density)
      val radius = effectivePad / (paneCamera.zoom * density)
      val marker = StockBrushes.highlighter()
      working.editNear(start, end, radius) { item ->
        val isMarker = item.stroke.brush.family == marker
        when {
          (if (onlyHighlighter) !isMarker else skipHighlighter && isMarker) -> null
          !item.stroke.shape.intersects(eraserBox, meshToEraser) -> null
          onlyHighlighter -> emptyList()
          state.eraserMode == EraserMode.PARTIAL_SEGMENT ->
            StrokeTransform.erasePartialSegment(item, end.x, end.y, radius, start.x, start.y)
          state.eraserMode == EraserMode.ZERO_WIDTH_SLICE ->
            com.mynote.app.data.StrokePostEditEngine.sliceTimedStrokeBySegment(item, start, end)
          else -> emptyList()
        }
      }
    }
    secondaryErasePrevPoint = currentVec
    if (survivors != working) {
      secondaryEraseWorkingStrokes = survivors
      _uiState.update { cur ->
        val basePageMap = if (cur.currentPage?.id == pageId) cur.layerStrokes else cur.stripLayerStrokes[pageId].orEmpty()
        val nextLayerMap = basePageMap + (layerId to survivors)
        cur.copy(
          layerStrokes = if (cur.currentPage?.id == pageId) nextLayerMap else cur.layerStrokes,
          stripLayerStrokes = cur.stripLayerStrokes + (pageId to nextLayerMap),
        )
      }
    }
  }

  fun endEraseForPage(targetPageIndex: Int) {
    secondaryErasePrevPoint = null
    val finalStrokes = secondaryEraseWorkingStrokes ?: return
    val pageId = secondaryErasePageId ?: _uiState.value.pages.getOrNull(targetPageIndex)?.id ?: return
    val layerId = secondaryEraseLayerId ?: return
    secondaryEraseWorkingStrokes = null
    secondaryErasePageId = null
    secondaryEraseLayerId = null
    persistLayer(pageId, layerId, finalStrokes)
    finishEraserTool()
  }

  fun mutatePageObjectsForPage(
    targetPageIndex: Int,
    persist: Boolean = true,
    transform: (PageObjects) -> PageObjects,
  ) {
    val targetPage = _uiState.value.pages.getOrNull(targetPageIndex) ?: return
    val pageId = targetPage.id
    var updatedResult: PageObjects? = null
    _uiState.update { cur ->
      val currentObjs = if (cur.currentPage?.id == pageId) {
        cur.pageObjects
      } else {
        cur.stripPageObjects[pageId] ?: PageObjects()
      }
      val next = transform(currentObjs)
      updatedResult = next
      cur.copy(
        pageObjects = if (cur.currentPage?.id == pageId) next else cur.pageObjects,
        stripPageObjects = cur.stripPageObjects + (pageId to next),
      )
    }
    if (persist) {
      updatedResult?.let { persistObjects(pageId, it) }
    }
  }

  fun persistPageObjectsForPage(targetPageIndex: Int) {
    val st = _uiState.value
    val pageId = st.pages.getOrNull(targetPageIndex)?.id ?: return
    val objs = if (st.currentPage?.id == pageId) st.pageObjects else st.stripPageObjects[pageId] ?: return
    persistObjects(pageId, objs)
  }

  fun addShapeForPage(targetPageIndex: Int, shape: ShapeItem) {
    if (abs(shape.x2 - shape.x1) < 8f && abs(shape.y2 - shape.y1) < 8f) return
    mutatePageObjectsForPage(targetPageIndex, persist = true) { objs ->
      objs.copy(shapes = objs.shapes + shape)
    }
  }

  fun addTapeForPage(targetPageIndex: Int, rect: Rect) {
    if (rect.width < 12f && rect.height < 10f) return
    val targetPage = _uiState.value.pages.getOrNull(targetPageIndex) ?: return
    val tape = TapeItem(
      x = rect.left,
      y = rect.top,
      widthDp = rect.width.coerceAtLeast(36f),
      heightDp = rect.height.coerceAtLeast(24f),
    )
    mutatePageObjectsForPage(targetPageIndex, persist = true) { objs ->
      objs.copy(tapes = objs.tapes + tape)
    }
    viewModelScope.launch {
      val st = _uiState.value
      val strokes = if (st.currentPage?.id == targetPage.id) {
        st.layerStrokes.values.flatten()
      } else {
        st.stripLayerStrokes[targetPage.id]?.values?.flatten().orEmpty()
      }
      val autoLabel = extractAutoLabelUnderTape(targetPage, tape, strokes)
      if (autoLabel.isNotBlank()) {
        val latest = _uiState.value
        val curObjs = if (latest.currentPage?.id == targetPage.id) {
          latest.pageObjects
        } else {
          latest.stripPageObjects[targetPage.id]
        }
        val existingTape = curObjs?.tapes?.firstOrNull { it.id == tape.id }
        if (existingTape != null && existingTape.label.isBlank()) {
          mutatePageObjectsForPage(targetPageIndex, persist = true) { objs ->
            objs.copy(tapes = objs.tapes.map { if (it.id == tape.id) it.copy(label = autoLabel) else it })
          }
        }
      }
    }
  }

  fun moveLassoSelectionForPage(
    targetPageIndex: Int,
    strokeIndices: Set<Int>,
    objectIds: Set<String>,
    dxDp: Float,
    dyDp: Float,
  ) {
    if (strokeIndices.isEmpty() && objectIds.isEmpty()) return
    val state = _uiState.value
    val targetPage = state.pages.getOrNull(targetPageIndex) ?: return
    val pageId = targetPage.id
    val layerId = targetPage.layers.firstOrNull { it.id == state.activeLayerId }?.id
      ?: targetPage.layers.firstOrNull()?.id.orEmpty()
    val currentStrokes = if (state.currentPage?.id == pageId) {
      state.layerStrokes[layerId].orEmpty()
    } else {
      state.stripLayerStrokes[pageId]?.get(layerId).orEmpty()
    }
    val updatedStrokes = if (strokeIndices.isNotEmpty() && currentStrokes.isNotEmpty()) {
      currentStrokes.editSelected(strokeIndices) { StrokeTransform.transform(it, dx = dxDp, dy = dyDp) }
    } else {
      currentStrokes
    }
    val currentObjects = if (state.currentPage?.id == pageId) {
      state.pageObjects
    } else {
      state.stripPageObjects[pageId] ?: PageObjects()
    }
    val updatedObjects = transformSelectedObjectsInPage(currentObjects, objectIds, dxDp, dyDp)
    _uiState.update { cur ->
      val baseMap = if (cur.currentPage?.id == pageId) cur.layerStrokes else cur.stripLayerStrokes[pageId].orEmpty()
      val nextMap = if (layerId.isNotEmpty()) baseMap + (layerId to updatedStrokes) else baseMap
      cur.copy(
        layerStrokes = if (cur.currentPage?.id == pageId) nextMap else cur.layerStrokes,
        stripLayerStrokes = cur.stripLayerStrokes + (pageId to nextMap),
        pageObjects = if (cur.currentPage?.id == pageId) updatedObjects else cur.pageObjects,
        stripPageObjects = cur.stripPageObjects + (pageId to updatedObjects),
      )
    }
  }

  fun commitLassoMoveForPage(targetPageIndex: Int) {
    val state = _uiState.value
    val targetPage = state.pages.getOrNull(targetPageIndex) ?: return
    val pageId = targetPage.id
    val layerId = targetPage.layers.firstOrNull { it.id == state.activeLayerId }?.id
      ?: targetPage.layers.firstOrNull()?.id.orEmpty()
    if (layerId.isNotEmpty()) {
      val strokes = if (state.currentPage?.id == pageId) {
        state.layerStrokes[layerId].orEmpty()
      } else {
        state.stripLayerStrokes[pageId]?.get(layerId).orEmpty()
      }
      persistLayer(pageId, layerId, strokes)
    }
    val objs = if (state.currentPage?.id == pageId) {
      state.pageObjects
    } else {
      state.stripPageObjects[pageId] ?: PageObjects()
    }
    persistObjects(pageId, objs)
  }

  fun deleteLassoSelectionForPage(
    targetPageIndex: Int,
    strokeIndices: Set<Int>,
    objectIds: Set<String>,
  ) {
    if (strokeIndices.isEmpty() && objectIds.isEmpty()) return
    val state = _uiState.value
    val targetPage = state.pages.getOrNull(targetPageIndex) ?: return
    val pageId = targetPage.id
    val layerId = targetPage.layers.firstOrNull { it.id == state.activeLayerId }?.id
      ?: targetPage.layers.firstOrNull()?.id.orEmpty()
    val currentStrokes = if (state.currentPage?.id == pageId) {
      state.layerStrokes[layerId].orEmpty()
    } else {
      state.stripLayerStrokes[pageId]?.get(layerId).orEmpty()
    }
    val remainingStrokes = currentStrokes.editSelected(strokeIndices) { null }
    val currentObjects = if (state.currentPage?.id == pageId) {
      state.pageObjects
    } else {
      state.stripPageObjects[pageId] ?: PageObjects()
    }
    val remainingObjects = currentObjects.copy(
      shapes = currentObjects.shapes.filterNot {
        it.id in objectIds || it.fromShapeId in objectIds || it.toShapeId in objectIds
      },
      textBoxes = currentObjects.textBoxes.filterNot { it.id in objectIds },
      images = currentObjects.images.filterNot { it.id in objectIds },
      tables = currentObjects.tables.filterNot { it.id in objectIds },
      stickyNotes = currentObjects.stickyNotes.filterNot { it.id in objectIds },
      tapes = currentObjects.tapes.filterNot { it.id in objectIds },
    )
    _uiState.update { cur ->
      val baseMap = if (cur.currentPage?.id == pageId) cur.layerStrokes else cur.stripLayerStrokes[pageId].orEmpty()
      val nextMap = if (layerId.isNotEmpty()) baseMap + (layerId to remainingStrokes) else baseMap
      cur.copy(
        layerStrokes = if (cur.currentPage?.id == pageId) nextMap else cur.layerStrokes,
        stripLayerStrokes = cur.stripLayerStrokes + (pageId to nextMap),
        pageObjects = if (cur.currentPage?.id == pageId) remainingObjects else cur.pageObjects,
        stripPageObjects = cur.stripPageObjects + (pageId to remainingObjects),
      )
    }
    if (layerId.isNotEmpty() && strokeIndices.isNotEmpty()) {
      persistLayer(pageId, layerId, remainingStrokes)
    }
    if (objectIds.isNotEmpty()) {
      persistObjects(pageId, remainingObjects)
    }
  }

  fun updateTableCellForPage(
    targetPageIndex: Int,
    tableId: String,
    row: Int,
    col: Int,
    value: String,
  ) {
    mutatePageObjectsForPage(targetPageIndex, persist = true) { objs ->
      objs.copy(
        tables = objs.tables.map { tbl ->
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
    }
  }

  fun duplicateLassoSelectionForPage(
    targetPageIndex: Int,
    strokeIndices: Set<Int>,
    objectIds: Set<String>,
  ): Pair<Set<Int>, Set<String>> {
    if (strokeIndices.isEmpty() && objectIds.isEmpty()) return emptySet<Int>() to emptySet()
    val state = _uiState.value
    val targetPage = state.pages.getOrNull(targetPageIndex) ?: return emptySet<Int>() to emptySet()
    val pageId = targetPage.id
    val layerId = targetPage.layers.firstOrNull { it.id == state.activeLayerId }?.id
      ?: targetPage.layers.firstOrNull()?.id.orEmpty()
    val currentStrokes = if (state.currentPage?.id == pageId) {
      state.layerStrokes[layerId].orEmpty()
    } else {
      state.stripLayerStrokes[pageId]?.get(layerId).orEmpty()
    }
    val clones = strokeIndices.sorted().mapNotNull { currentStrokes.getOrNull(it) }
      .map { StrokeTransform.transform(it, dx = 28f, dy = 28f) }
    val nextStrokes = InkChunks.append(currentStrokes, clones)
    val newIndices = (currentStrokes.size until nextStrokes.size).toSet()

    val currentObjects = if (state.currentPage?.id == pageId) {
      state.pageObjects
    } else {
      state.stripPageObjects[pageId] ?: PageObjects()
    }
    val clonedIds = mutableSetOf<String>()
    val nextObjects = if (objectIds.isEmpty()) {
      currentObjects
    } else {
      val newShapes = currentObjects.shapes.filter { it.id in objectIds }.map {
        val nid = UUID.randomUUID().toString(); clonedIds.add(nid)
        it.copy(id = nid, x1 = it.x1 + 28f, y1 = it.y1 + 28f, x2 = it.x2 + 28f, y2 = it.y2 + 28f)
      }
      val newTbs = currentObjects.textBoxes.filter { it.id in objectIds }.map {
        val nid = UUID.randomUUID().toString(); clonedIds.add(nid)
        it.copy(id = nid, x = it.x + 28f, y = it.y + 28f)
      }
      val newImgs = currentObjects.images.filter { it.id in objectIds }.map {
        val nid = UUID.randomUUID().toString(); clonedIds.add(nid)
        it.copy(id = nid, x = it.x + 28f, y = it.y + 28f)
      }
      val newTbls = currentObjects.tables.filter { it.id in objectIds }.map {
        val nid = UUID.randomUUID().toString(); clonedIds.add(nid)
        it.copy(id = nid, x = it.x + 28f, y = it.y + 28f)
      }
      val newStickies = currentObjects.stickyNotes.filter { it.id in objectIds }.map {
        val nid = UUID.randomUUID().toString(); clonedIds.add(nid)
        it.copy(id = nid, x = it.x + 28f, y = it.y + 28f)
      }
      val newTapes = currentObjects.tapes.filter { it.id in objectIds }.map {
        val nid = UUID.randomUUID().toString(); clonedIds.add(nid)
        it.copy(id = nid, x = it.x + 28f, y = it.y + 28f)
      }
      currentObjects.copy(
        shapes = currentObjects.shapes + newShapes,
        textBoxes = currentObjects.textBoxes + newTbs,
        images = currentObjects.images + newImgs,
        tables = currentObjects.tables + newTbls,
        stickyNotes = currentObjects.stickyNotes + newStickies,
        tapes = currentObjects.tapes + newTapes,
      )
    }

    _uiState.update { cur ->
      val baseMap = if (cur.currentPage?.id == pageId) cur.layerStrokes else cur.stripLayerStrokes[pageId].orEmpty()
      val nextMap = if (layerId.isNotEmpty()) baseMap + (layerId to nextStrokes) else baseMap
      cur.copy(
        layerStrokes = if (cur.currentPage?.id == pageId) nextMap else cur.layerStrokes,
        stripLayerStrokes = cur.stripLayerStrokes + (pageId to nextMap),
        pageObjects = if (cur.currentPage?.id == pageId) nextObjects else cur.pageObjects,
        stripPageObjects = cur.stripPageObjects + (pageId to nextObjects),
      )
    }
    if (layerId.isNotEmpty() && clones.isNotEmpty()) {
      persistLayer(pageId, layerId, nextStrokes)
    }
    if (clonedIds.isNotEmpty()) {
      persistObjects(pageId, nextObjects)
    }
    return newIndices to clonedIds
  }

  fun floodFillAtWorldPointForPage(targetPageIndex: Int, worldPos: Offset) {
    val st = _uiState.value
    val targetPage = st.pages.getOrNull(targetPageIndex) ?: return
    val objs = if (st.currentPage?.id == targetPage.id) st.pageObjects else st.stripPageObjects[targetPage.id] ?: PageObjects()
    val allStrokes = if (st.currentPage?.id == targetPage.id) {
      st.layerStrokes.values.flatten()
    } else {
      st.stripLayerStrokes[targetPage.id]?.values?.flatten().orEmpty()
    }
    val region = ClosedRegionFiller.buildFillRegionAtPoint(
      tapWorldDp = worldPos,
      shapes = objs.shapes,
      strokes = allStrokes,
      fillColorHex = st.currentSlot.colorHex,
      gridSpacingDp = targetPage.gridLineSpacingDp,
    )
    if (region == null) {
      reportStatus("閉じた図形または手書き領域の内側をタップしてください")
      return
    }
    mutatePageObjectsForPage(targetPageIndex, persist = true) { cur ->
      cur.copy(fillRegions = cur.fillRegions + region)
    }
    reportStatus(String.format(Locale.US, "閉領域を塗り潰しました（面積: %.2f cm²）", region.areaCm2))
  }

  fun deleteFillRegionAtWorldPointForPage(targetPageIndex: Int, worldPos: Offset): Boolean {
    val st = _uiState.value
    val targetPage = st.pages.getOrNull(targetPageIndex) ?: return false
    val objs = if (st.currentPage?.id == targetPage.id) st.pageObjects else st.stripPageObjects[targetPage.id] ?: PageObjects()
    val hit = objs.fillRegions.asReversed().firstOrNull { region ->
      region.points.size >= 3 && StrokeTransform.isPointInPolygon(worldPos.x, worldPos.y, region.points.map { it.x to it.y })
    } ?: return false
    mutatePageObjectsForPage(targetPageIndex, persist = true) { cur ->
      cur.copy(fillRegions = cur.fillRegions.filterNot { it.id == hit.id })
    }
    reportStatus("塗り潰しを削除しました")
    return true
  }

  fun shiftVerticalSpaceForPage(
    targetPageIndex: Int,
    startYDp: Float,
    deltaYDp: Float,
  ) {
    if (abs(deltaYDp) < 4f) return
    val state = _uiState.value
    val targetPage = state.pages.getOrNull(targetPageIndex) ?: return
    val pageId = targetPage.id
    val currentMap = if (state.currentPage?.id == pageId) {
      state.layerStrokes
    } else {
      state.stripLayerStrokes[pageId].orEmpty()
    }
    val updatedMap = currentMap.toMutableMap()
    targetPage.layers.forEach { layer ->
      if (!layer.isLocked) {
        val shifted = StrokeTransform.shiftStrokesBelowY(updatedMap[layer.id].orEmpty(), startYDp, deltaYDp)
        updatedMap[layer.id] = shifted
        persistLayer(pageId, layer.id, shifted)
      }
    }
    val currentObjs = if (state.currentPage?.id == pageId) {
      state.pageObjects
    } else {
      state.stripPageObjects[pageId] ?: PageObjects()
    }
    val shiftedObjects = StrokeTransform.shiftObjectsBelowY(currentObjs, startYDp, deltaYDp)
    val nextObjs = shiftedObjects.copy(shapes = StrokeTransform.syncConnectorEndpoints(shiftedObjects.shapes))
    _uiState.update { cur ->
      cur.copy(
        layerStrokes = if (cur.currentPage?.id == pageId) updatedMap else cur.layerStrokes,
        stripLayerStrokes = cur.stripLayerStrokes + (pageId to updatedMap),
        pageObjects = if (cur.currentPage?.id == pageId) nextObjs else cur.pageObjects,
        stripPageObjects = cur.stripPageObjects + (pageId to nextObjs),
        statusMessage = if (deltaYDp > 0) "縦スペースを ${deltaYDp.toInt()}dp 挿入しました" else "縦スペースを ${(-deltaYDp).toInt()}dp 詰めました",
      )
    }
    persistObjects(pageId, nextObjs)
  }

  private fun commitLocalizedStrokesOnActivePage(localizedStrokes: List<Stroke>) {
    val state = _uiState.value
    val pageId = state.currentPage?.id ?: return
    val layerId = state.activeLayerId
    if (layerId.isEmpty() || state.activeLayer?.isLocked == true) return

    val now = System.currentTimeMillis()
    val existing = state.layerStrokes[layerId].orEmpty()

    // 1. Scratch-out zigzag erase gesture across all Android devices with sensitivity control (C-12)
    if (state.settings.scratchOutToErase && localizedStrokes.size == 1 &&
      ShapeRecognizer.isScratchOutGesture(localizedStrokes.first(), state.settings.scribbleEraseSensitivity)
    ) {
      val scribbleBox = localizedStrokes.first().shape.computeBoundingBox()
      val survivors = if (scribbleBox != null) {
        existing.editNear(Offset(scribbleBox.xMin, scribbleBox.yMin), Offset(scribbleBox.xMax, scribbleBox.yMax), 0f) { prev ->
          if (prev.stroke.shape.intersects(scribbleBox, AffineTransform.IDENTITY)) emptyList() else null
        }
      } else {
        existing
      }
      if (survivors.size != existing.size) {
        _uiState.update { cur ->
          val nextLayerMap = cur.layerStrokes + (layerId to survivors)
          cur.copy(
            layerStrokes = nextLayerMap,
            stripLayerStrokes = cur.stripLayerStrokes + (pageId to nextLayerMap),
            strokeRenderGeneration = cur.strokeRenderGeneration + 1L,
            statusMessage = "スクラッチアウトで消去しました",
          )
        }
        pushCurrentPageSnapshot()
        persistLayer(pageId, layerId, survivors)
        return
      }
    }

    // 2. Hold-to-Shape automatic shape recognition (Spec Item 9)
    if (state.settings.holdToShapeEnabled && localizedStrokes.size == 1) {
      val s = localizedStrokes.first()
      if (ShapeRecognizer.detectDwellHold(s)) {
        val recognized = ShapeRecognizer.recognizeStroke(s)
        if (recognized != null) {
          val nextObjects = state.pageObjects.copy(shapes = state.pageObjects.shapes + recognized)
          _uiState.update { it.copy(strokeRenderGeneration = it.strokeRenderGeneration + 1L) }
          updateAndPersistObjects(pageId, nextObjects)
          _uiState.update { it.copy(statusMessage = "${recognized.type.displayName}を認識しました") }
          return
        }
      }
    }

    // 3. Straightedge Ruler Snap (R1-12) + Highlighter Straighten + Stabilization + Pressure Gamma + Grid Snap
    val activeSlot = state.currentSlot
    val pageW = state.currentPage?.totalWidthDp ?: PageMeta.DEFAULT_PAGE_WIDTH_DP
    val timed = localizedStrokes.map { rawStroke ->
      val rulerSnapped = if (state.isRulerVisible && state.rulerSnap) {
        ShapeRecognizer.snapStrokeToRuler(
          stroke = rawStroke,
          originX = state.rulerOriginXDp + pageW * 0.5f,
          originY = state.rulerYDp,
          angleDeg = state.rulerAngleDeg,
          thresholdDp = 24f,
        )
      } else {
        rawStroke
      }
      val raw = TimedStroke(
        rulerSnapped,
        now,
        toolTypeOverride = activeSlot.toolType,
        customBrushId = state.settings.activeCustomBrushId,
      )
      val straightened = when {
        state.settings.highlighterAutoHorizontalSnap && rulerSnapped.brush.family == StockBrushes.highlighter() ->
          ShapeRecognizer.snapHighlighterHorizontal(raw)
        state.settings.autoStraightenHighlighter && rulerSnapped.brush.family == StockBrushes.highlighter() ->
          ShapeRecognizer.straightenIfNearlyLinear(raw)
        else -> raw
      }
      val stabilized = HandwritingAiEngine.stabilizeStroke(
        timedStroke = straightened,
        stabilization01 = activeSlot.stabilization,
        pressureGamma = activeSlot.pressureGamma,
      )
      if (state.settings.snapToGridEnabled) {
        HandwritingAiEngine.snapStrokeToGrid(stabilized, gridStepDp = 24f)
      } else {
        stabilized
      }
    }

    // 3b. Zero-Switch Pen Gestures (`G-09`)
    if (state.settings.zeroSwitchPenGesturesEnabled && timed.size == 1) {
      val pts = ShapeRecognizer.extractPoints(timed.first().stroke)
      val gesture = PenGestureAnalyzer.detectGesture(pts)
      if (gesture != null) {
        val objs = state.pageObjects
        when (gesture.kind) {
          ZeroSwitchGestureKind.SPLIT_NEWLINE_DOWN -> {
            val hitTb = objs.textBoxes.lastOrNull { tb ->
              gesture.anchorPointDp.x in (tb.x - 16f)..(tb.x + tb.widthDp + 16f) &&
                gesture.anchorPointDp.y in (tb.y - 20f)..(tb.y + 220f)
            }
            if (hitTb != null) {
              val mid = (hitTb.text.length / 2).coerceIn(0, hitTb.text.length)
              val splitText = hitTb.text.substring(0, mid) + "\n" + hitTb.text.substring(mid)
              updateAndPersistObjects(pageId, objs.copy(textBoxes = objs.textBoxes.map { if (it.id == hitTb.id) it.copy(text = splitText) else it }))
              reportStatus(gesture.kind.label)
              return
            }
          }
          ZeroSwitchGestureKind.JOIN_LINES_UP -> {
            val hitTb = objs.textBoxes.lastOrNull { tb ->
              tb.text.contains('\n') &&
                gesture.anchorPointDp.x in (tb.x - 16f)..(tb.x + tb.widthDp + 16f) &&
                gesture.anchorPointDp.y in (tb.y - 20f)..(tb.y + 220f)
            }
            if (hitTb != null) {
              val joined = hitTb.text.replaceFirst("\n", " ")
              updateAndPersistObjects(pageId, objs.copy(textBoxes = objs.textBoxes.map { if (it.id == hitTb.id) it.copy(text = joined) else it }))
              reportStatus(gesture.kind.label)
              return
            }
          }
          ZeroSwitchGestureKind.ENCLOSE_HIGHLIGHT -> {
            val hl = PdfHighlightItem(
              rectLeftDp = gesture.boundsWorldDp.left,
              rectTopDp = gesture.boundsWorldDp.top,
              rectRightDp = gesture.boundsWorldDp.right,
              rectBottomDp = gesture.boundsWorldDp.bottom,
              colorHex = 0x70FFF176L,
              style = PdfHighlightStyle.HIGHLIGHT,
            )
            updateAndPersistObjects(pageId, objs.copy(pdfHighlights = objs.pdfHighlights + hl))
            reportStatus(gesture.kind.label)
            return
          }
          ZeroSwitchGestureKind.L_SHAPE_CAPTURE -> {
            val ref = PdfReferenceLink(
              label = "L字キャプチャ P.${state.currentPageIndex + 1}",
              sourcePageIndex = state.currentPageIndex,
              sourceWorldY = gesture.boundsWorldDp.top,
              excerptText = "座標 (${gesture.boundsWorldDp.left.toInt()}, ${gesture.boundsWorldDp.top.toInt()})",
            )
            val hl = PdfHighlightItem(
              rectLeftDp = gesture.boundsWorldDp.left,
              rectTopDp = gesture.boundsWorldDp.top,
              rectRightDp = gesture.boundsWorldDp.right,
              rectBottomDp = gesture.boundsWorldDp.bottom,
              colorHex = 0x440EA5E9L,
              style = PdfHighlightStyle.UNDERLINE,
            )
            updateAndPersistObjects(pageId, objs.copy(pdfHighlights = objs.pdfHighlights + hl, referenceLinks = objs.referenceLinks + ref))
            reportStatus(gesture.kind.label)
            return
          }
        }
      }
    }

    val targetPageIndex = state.currentPageIndex
    val currentPage = state.pages.getOrNull(targetPageIndex) ?: return
    val useAutoLayer = state.settings.autoLayerByBrush &&
      timed.any { it.stroke.brush.family == StockBrushes.highlighter() } &&
      timed.all { it.stroke.brush.family == StockBrushes.highlighter() }
    val targetLayerId = if (useAutoLayer) {
      val existingHl = currentPage.layers.firstOrNull { it.name == "蛍光ペン" }
      if (existingHl != null) {
        existingHl.id
      } else if (currentPage.layers.size < PageMeta.MAX_LAYERS) {
        val createdHl = LayerMeta(name = "蛍光ペン")
        val updatedPage = currentPage.copy(layers = currentPage.layers + createdHl)
        val updatedPages = state.pages.toMutableList().apply { set(targetPageIndex, updatedPage) }
        _uiState.update { it.copy(pages = updatedPages) }
        persistDocument()
        createdHl.id
      } else {
        layerId
      }
    } else {
      layerId
    }

    val targetExisting = _uiState.value.layerStrokes[targetLayerId].orEmpty()
    val nextStrokes = InkChunks.append(targetExisting, timed)
    _uiState.update { cur ->
      val nextLayerMap = cur.layerStrokes + (targetLayerId to nextStrokes)
      cur.copy(
        layerStrokes = nextLayerMap,
        stripLayerStrokes = cur.stripLayerStrokes + (pageId to nextLayerMap),
        strokeRenderGeneration = cur.strokeRenderGeneration + 1L,
      )
    }
    pushCurrentPageSnapshot()
    persistLayer(pageId, targetLayerId, nextStrokes)
    pendingStudyStrokes += timed.size

    // 4. Debounced Live Math Solver when user writes an equation ending in `=` (Item 02)
    run {
      liveMathJob?.cancel()
      liveMathJob = viewModelScope.launch {
        delay(680L)
        WritingLoad.awaitIdle()
        val latest = _uiState.value
        val curList = latest.layerStrokes[layerId].orEmpty()
        if (curList.isEmpty()) return@launch
        val anchorStroke = curList.last()
        val anchorBox = anchorStroke.stroke.shape.computeBoundingBox()
        val recentSlice = if (anchorBox != null) {
          val targetCenterY = (anchorBox.yMin + anchorBox.yMax) * 0.5f
          val anchorH = (anchorBox.yMax - anchorBox.yMin).coerceAtLeast(24f)
          val yTolerance = (anchorH * 1.9f).coerceIn(48f, 110f)
          val sameRow = withContext(Dispatchers.Default) { curList.filter { ts ->
            if (kotlin.math.abs(now - ts.timestampMs) > 45_000L) return@filter false
            val b = ts.stroke.shape.computeBoundingBox() ?: return@filter false
            val cy = (b.yMin + b.yMax) * 0.5f
            kotlin.math.abs(cy - targetCenterY) <= yTolerance
          }.sortedBy { it.stroke.shape.computeBoundingBox()?.xMin ?: 0f } }
          // Keep contiguous expression cluster ending at anchorStroke's cluster
          if (sameRow.size <= 1) sameRow else {
            val anchorX = anchorBox.xMax
            val maxGap = (anchorH * 3.5f).coerceIn(110f, 240f)
            val cluster = mutableListOf<TimedStroke>()
            var curLeft = anchorBox.xMin
            for (s in sameRow.asReversed()) {
              val b = s.stroke.shape.computeBoundingBox() ?: continue
              if (b.xMin > anchorX + maxGap) continue
              if (cluster.isEmpty() || (curLeft - b.xMax) <= maxGap) {
                cluster.add(s)
                curLeft = minOf(curLeft, b.xMin)
              }
            }
            cluster.asReversed().takeLast(24)
          }
        } else {
          curList.filter { now - it.timestampMs <= 12_000L }.takeLast(14)
        }
        if (recentSlice.isEmpty()) return@launch
        var eqMaxRight = Float.NEGATIVE_INFINITY
        var eqMinY = Float.POSITIVE_INFINITY
        var eqMaxY = Float.NEGATIVE_INFINITY
        recentSlice.forEach { ts ->
          ts.stroke.shape.computeBoundingBox()?.let { b ->
            eqMaxRight = maxOf(eqMaxRight, b.xMax)
            eqMinY = minOf(eqMinY, b.yMin)
            eqMaxY = maxOf(eqMaxY, b.yMax)
          }
        }
        HandwritingRecognizer.recognizeStrokes(recentSlice, languageTag = "en")
          .onSuccess { recognized ->
            val mathRes = HandwritingAiEngine.evaluateIfTrailingEquals(recognized)
            if (mathRes?.answer != null) {
              _uiState.update {
                it.copy(
                  liveMathExpression = mathRes.expression,
                  liveMathResult = mathRes.answer,
                  liveMathAnchorRightX = if (eqMaxRight.isFinite()) eqMaxRight else null,
                  liveMathAnchorCenterY = if (eqMinY.isFinite() && eqMaxY.isFinite()) (eqMinY + eqMaxY) * 0.5f else null,
                )
              }
            }
          }
      }
    }

  }

  fun startErase() {
    previousErasePoint = null
    eraseWorkingStrokes = null
  }

  fun eraseDrag(screenX: Float, screenY: Float, density: Float, pressure: Float = 0.5f) {
    var state = _uiState.value
    val prev = previousErasePoint
    val currentVec = MutableVec(screenX, screenY)
    if (prev == null && isContinuousStrip(state)) {
      val hit = stripPageAt(state, state.camera.screenToWorldPoint(Offset(screenX, screenY), density))
      if (hit != state.currentPageIndex) {
        activateLoadedStripPage(hit) ?: return
        state = _uiState.value
      }
    }
    val effFilter = state.eraserFilter
    val curPageId = state.currentPage?.id
    if (curPageId != null && ((effFilter == EraserFilter.ALL && state.eraserMode == EraserMode.STROKE_ALL) || effFilter == EraserFilter.SHAPES_ONLY) && state.pageObjects.fillRegions.isNotEmpty()) {
      val pageCamForFill = stripOrigin(state).let { VerticalStripLayout.pageCameraFor(state.camera, it.y, density, it.x) }
      val wp = pageCamForFill.screenToWorldPoint(Offset(screenX, screenY), density)
      val hitIds = state.pageObjects.fillRegions.filter { region ->
        region.points.size >= 3 && StrokeTransform.isPointInPolygon(wp.x, wp.y, region.points.map { it.x to it.y })
      }.map { it.id }.toSet()
      if (hitIds.isNotEmpty()) {
        pushCurrentPageSnapshot()
        updateAndPersistObjects(curPageId, state.pageObjects.copy(fillRegions = state.pageObjects.fillRegions.filterNot { it.id in hitIds }))
        state = _uiState.value
      }
    }

    if (prev == null) {
      previousErasePoint = currentVec
      eraseWorkingStrokes = InkChunks.indexed(state.layerStrokes[state.activeLayerId].orEmpty())
      if (state.eraserMode != EraserMode.PARTIAL_SEGMENT) return
    }

    val layerId = state.activeLayerId
    val pageId = state.currentPage?.id ?: return
    if (layerId.isEmpty() || state.activeLayer?.isLocked == true) return

    val working = eraseWorkingStrokes ?: state.layerStrokes[layerId].orEmpty()
    val pageCam = stripOrigin(state).let { VerticalStripLayout.pageCameraFor(state.camera, it.y, density, it.x) }
    val worldToScreen: AndroidMatrix = pageCam.worldToScreenAndroidMatrix(density)
    val meshToEraser: AffineTransform = createAffineTransform(worldToScreen) ?: AffineTransform.IDENTITY
    val from = prev ?: currentVec
    val segment = MutableSegment(from, currentVec)
    val effectivePad = state.settings.eraserSize.radiusPx(density, pressure, state.settings.pressureEraseEnabled, state.settings.customEraserDiameter)
    val eraserBox = MutableParallelogram().populateFromSegmentAndPadding(segment, effectivePad)

    if (effFilter == EraserFilter.TAPE_ONLY || effFilter == EraserFilter.SHAPES_ONLY) {
      val worldPt = pageCam.screenToWorldPoint(Offset(screenX, screenY), density)
      val nextObjs = when (effFilter) {
        EraserFilter.TAPE_ONLY -> state.pageObjects.copy(tapes = state.pageObjects.tapes.filterNot { t -> worldPt.x in t.x..(t.x + t.widthDp) && worldPt.y in t.y..(t.y + t.heightDp) })
        EraserFilter.SHAPES_ONLY -> state.pageObjects.copy(shapes = state.pageObjects.shapes.filterNot { s -> worldPt.x in minOf(s.x1, s.x2)..maxOf(s.x1, s.x2) && worldPt.y in minOf(s.y1, s.y2)..maxOf(s.y1, s.y2) })
        else -> state.pageObjects
      }
      if (nextObjs != state.pageObjects) {
        updateAndPersistObjects(pageId, nextObjs)
      }
      previousErasePoint = currentVec
      return
    }

    val onlyHighlighter = state.eraserMode == EraserMode.HIGHLIGHTER_ONLY || effFilter == EraserFilter.HIGHLIGHTER_ONLY
    val skipHighlighter = effFilter == EraserFilter.INK_ONLY
    val start = pageCam.screenToWorldPoint(Offset(from.x, from.y), density)
    val end = pageCam.screenToWorldPoint(Offset(screenX, screenY), density)
    val radius = effectivePad / (pageCam.zoom * density)
    val marker = StockBrushes.highlighter()
    val survivors = working.editNear(start, end, radius) { item ->
      val isMarker = item.stroke.brush.family == marker
      when {
        (if (onlyHighlighter) !isMarker else skipHighlighter && isMarker) -> null
        !item.stroke.shape.intersects(eraserBox, meshToEraser) -> null
        onlyHighlighter -> emptyList()
        state.eraserMode == EraserMode.PARTIAL_SEGMENT ->
          StrokeTransform.erasePartialSegment(item, end.x, end.y, radius, start.x, start.y)
        state.eraserMode == EraserMode.ZERO_WIDTH_SLICE ->
          com.mynote.app.data.StrokePostEditEngine.sliceTimedStrokeBySegment(item, start, end)
        else -> emptyList()
      }
    }
    previousErasePoint = currentVec
    if (survivors != working) {
      eraseWorkingStrokes = survivors
      _uiState.update { cur ->
        val nextLayerMap = cur.layerStrokes + (layerId to survivors)
        cur.copy(
          layerStrokes = nextLayerMap,
          stripLayerStrokes = cur.stripLayerStrokes + (pageId to nextLayerMap),
        )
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
    finishEraserTool()
  }

  private fun finishEraserTool() {
    val st = _uiState.value
    if (st.settings.returnAfterErase && st.activeTool == EditorTool.ERASER) selectTool(EditorTool.PEN)
  }

  fun undo() {
    if (historyManager.current()?.pageId != _uiState.value.currentPage?.id) return
    val snapshot = historyManager.undo() ?: return
    applyHistorySnapshot(snapshot)
  }

  fun redo() {
    if (historyManager.current()?.pageId != _uiState.value.currentPage?.id) return
    val snapshot = historyManager.redo() ?: return
    applyHistorySnapshot(snapshot)
  }

  private fun applyHistorySnapshot(snapshot: PageUndoSnapshot) {
    val state = _uiState.value
    // Document text has its own IME history. Ink undo must never restore an older draft.
    val snapshotBlocks = snapshot.documentBlocks.takeUnless { state.meta?.mode == NotebookMode.DOCUMENT }
    val blocksChanged = snapshotBlocks != null && snapshotBlocks != state.documentBlocks
    val pageIdx = state.currentPageIndex
    val currentPage = state.currentPage
    if (currentPage?.id == snapshot.pageId) {
      val prevStrokes = state.layerStrokes
      val companion = snapshot.companionInk?.takeIf { (id, _) -> state.pages.any { it.id == id } }
      if (companion != null) {
        val (id, ink) = companion
        ink.forEach { (layer, strokes) ->
          if (state.stripLayerStrokes[id]?.get(layer) != strokes) persistLayer(id, layer, strokes)
        }
      }
      val prevObjects = state.pageObjects
      val targetPage = snapshot.pageMeta ?: currentPage.copy(margin = snapshot.pageMargin, layers = snapshot.layers)
      val docChanged = targetPage != currentPage || blocksChanged
      val rotationChanged = targetPage.rotationDegrees != currentPage.rotationDegrees
      val updatedPages = if (targetPage != currentPage) {
        state.pages.toMutableList().apply { set(pageIdx, targetPage) }
      } else {
        state.pages
      }
      val safeActiveLayerId = if (targetPage.layers.any { it.id == snapshot.activeLayerId }) {
        snapshot.activeLayerId
      } else {
        targetPage.layers.firstOrNull()?.id.orEmpty()
      }

      _uiState.update {
        it.copy(
          pages = updatedPages,
          activeLayerId = safeActiveLayerId,
          layerStrokes = snapshot.layerStrokes,
          stripLayerStrokes = it.stripLayerStrokes + (snapshot.pageId to snapshot.layerStrokes) + listOfNotNull(companion),
          pageObjects = snapshot.pageObjects,
          stripPageObjects = it.stripPageObjects + (snapshot.pageId to snapshot.pageObjects),
          documentBlocks = snapshotBlocks ?: it.documentBlocks,
          strokeRenderGeneration = it.strokeRenderGeneration + 1L,
        )
      }

      snapshot.layerStrokes.forEach { (layerId, strokes) ->
        if (prevStrokes[layerId] != strokes) {
          persistLayer(snapshot.pageId, layerId, strokes)
        }
      }
      if (prevObjects != snapshot.pageObjects) {
        persistObjects(snapshot.pageId, snapshot.pageObjects)
        if (prevObjects.replacements != snapshot.pageObjects.replacements) {
          syncPdfPreviewForPage(targetPage, snapshot.pageObjects)
        }
      }
      if (rotationChanged) {
        state.meta?.let { m ->
          viewModelScope.launch {
            val freshPdf = loadPdfBitmapIfNeeded(m, targetPage)
            _uiState.update { current ->
              if (current.currentPage?.let { it.id == targetPage.id && it.rotationDegrees == targetPage.rotationDegrees } == true) current.copy(pdfBitmap = freshPdf) else current
            }
          }
        }
      }
      if (docChanged) {
        persistDocument()
      }
    } else if (blocksChanged && snapshotBlocks != null) {
      _uiState.update { it.copy(documentBlocks = snapshotBlocks) }
      persistDocument()
    }
    clearLassoSelection()
    syncUndoRedoFlags()
  }

  // --- Magic Lasso Selection ---

  fun startLasso(worldPos: Offset) {
    var state = _uiState.value
    if (isContinuousStrip(state)) {
      val hitIdx = stripPageAt(state, worldPos)
      if (hitIdx != state.currentPageIndex) {
        activateLoadedStripPage(hitIdx) ?: return
        state = _uiState.value
      }
    }
    val local = worldPos - stripOrigin(state)
    _uiState.update {
      it.copy(
        lassoWorldPoints = listOf(local),
        selectedStrokeIndices = emptySet(),
        selectedStrokeBoundsWorld = null,
      )
    }
  }

  fun dragLasso(worldPos: Offset) {
    val state = _uiState.value
    val local = worldPos - stripOrigin(state)
    _uiState.update {
      it.copy(lassoWorldPoints = it.lassoWorldPoints + local)
    }
  }

  fun endLasso() {
    val state = _uiState.value
    val points = state.lassoWorldPoints
    if (points.size < 3) {
      _uiState.update { it.copy(lassoWorldPoints = emptyList()) }
      return
    }
    val polyPairs = points.map { it.x to it.y }

    val activeStrokes = state.layerStrokes[state.activeLayerId].orEmpty()
    val hitIndices = mutableSetOf<Int>()
    var bLeft = Float.POSITIVE_INFINITY
    var bTop = Float.POSITIVE_INFINITY
    var bRight = Float.NEGATIVE_INFINITY
    var bBottom = Float.NEGATIVE_INFINITY

    if (state.lassoFilter == LassoFilter.ALL || state.lassoFilter == LassoFilter.INK_ONLY) {
      val area = android.graphics.RectF(points.minOf { it.x } - 1f, points.minOf { it.y } - 1f,
        points.maxOf { it.x } + 1f, points.maxOf { it.y } + 1f)
      activeStrokes.visitCandidates(area) { idx, timed ->
        val box = timed.stroke.shape.computeBoundingBox() ?: return@visitCandidates
        val cx = (box.xMin + box.xMax) * 0.5f
        val cy = (box.yMin + box.yMax) * 0.5f
        val centerHit = StrokeTransform.isPointInPolygon(cx, cy, polyPairs)
        val anyCornerHit = centerHit ||
          StrokeTransform.isPointInPolygon(box.xMin, box.yMin, polyPairs) ||
          StrokeTransform.isPointInPolygon(box.xMax, box.yMax, polyPairs)
        if (anyCornerHit) {
          hitIndices.add(idx)
          bLeft = minOf(bLeft, box.xMin)
          bTop = minOf(bTop, box.yMin)
          bRight = maxOf(bRight, box.xMax)
          bBottom = maxOf(bBottom, box.yMax)
        }
      }
    }

    // Ray-casting selection across all 6 structured object types (R2-10, R4-02, G-06)
    val hitObjIds = mutableSetOf<String>()
    fun checkObjBounds(id: String, b: WorldBounds) {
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
    if (state.lassoFilter == LassoFilter.ALL || state.lassoFilter == LassoFilter.OBJECTS_ONLY || state.lassoFilter == LassoFilter.SHAPES_ONLY) {
      state.pageObjects.shapes.forEach { checkObjBounds(it.id, CanvasObjectHitTester.boundsOf(it)) }
    }
    if (state.lassoFilter == LassoFilter.ALL || state.lassoFilter == LassoFilter.OBJECTS_ONLY) {
      state.pageObjects.textBoxes.forEach { checkObjBounds(it.id, CanvasObjectHitTester.boundsOf(it)) }
      state.pageObjects.tables.forEach { checkObjBounds(it.id, CanvasObjectHitTester.boundsOf(it)) }
      state.pageObjects.stickyNotes.forEach { checkObjBounds(it.id, CanvasObjectHitTester.boundsOf(it)) }
      state.pageObjects.tapes.forEach { checkObjBounds(it.id, CanvasObjectHitTester.boundsOf(it)) }
    }
    if (state.lassoFilter == LassoFilter.ALL || state.lassoFilter == LassoFilter.OBJECTS_ONLY || state.lassoFilter == LassoFilter.IMAGES_ONLY) {
      state.pageObjects.images.forEach { checkObjBounds(it.id, CanvasObjectHitTester.boundsOf(it)) }
    }

    val finalBounds = if (hitIndices.isNotEmpty() || hitObjIds.isNotEmpty()) {
      Rect(bLeft, bTop, bRight, bBottom)
    } else {
      null
    }
    _uiState.update {
      it.copy(
        lassoWorldPoints = emptyList(),
        selectedStrokeIndices = hitIndices,
        selectedObjectIds = hitObjIds,
        selectedStrokeBoundsWorld = finalBounds,
      )
    }
  }

  private fun transformSelectedObjectsInPage(
    objects: PageObjects,
    selectedIds: Set<String>,
    dx: Float,
    dy: Float,
    scaleFactor: Float = 1f,
    pivotX: Float = 0f,
    pivotY: Float = 0f,
  ): PageObjects {
    if (selectedIds.isEmpty()) return objects
    fun tx(v: Float) = pivotX + (v - pivotX) * scaleFactor + dx
    fun ty(v: Float) = pivotY + (v - pivotY) * scaleFactor + dy
    val movedShapes = StrokeTransform.syncConnectorEndpoints(
      objects.shapes.map { s ->
        if (s.id !in selectedIds) s
        else s.copy(x1 = tx(s.x1), y1 = ty(s.y1), x2 = tx(s.x2), y2 = ty(s.y2))
      },
    )
    return objects.copy(
      shapes = movedShapes,
      textBoxes = objects.textBoxes.map { tb ->
        if (tb.id !in selectedIds) tb
        else tb.copy(x = tx(tb.x), y = ty(tb.y), widthDp = (tb.widthDp * scaleFactor).coerceIn(60f, 900f))
      },
      images = objects.images.map { img ->
        if (img.id !in selectedIds) img
        else img.copy(
          x = tx(img.x),
          y = ty(img.y),
          widthDp = (img.widthDp * scaleFactor).coerceIn(36f, 1200f),
          heightDp = (img.heightDp * scaleFactor).coerceIn(36f, 1200f),
        )
      },
      tables = objects.tables.map { tbl ->
        if (tbl.id !in selectedIds) tbl
        else tbl.copy(
          x = tx(tbl.x),
          y = ty(tbl.y),
          cellWidthDp = (tbl.cellWidthDp * scaleFactor).coerceIn(40f, 320f),
          cellHeightDp = (tbl.cellHeightDp * scaleFactor).coerceIn(28f, 160f),
        )
      },
      stickyNotes = objects.stickyNotes.map { sn ->
        if (sn.id !in selectedIds) sn else sn.copy(x = tx(sn.x), y = ty(sn.y))
      },
      tapes = objects.tapes.map { tp ->
        if (tp.id !in selectedIds) tp
        else tp.copy(
          x = tx(tp.x),
          y = ty(tp.y),
          widthDp = (tp.widthDp * scaleFactor).coerceIn(36f, 900f),
          heightDp = (tp.heightDp * scaleFactor).coerceIn(20f, 400f),
        )
      },
    )
  }

  /**
   * Updates lasso-selected strokes & objects in memory during drag; call [commitLassoMove] on drag end.
   */
  fun moveLassoSelection(dxDp: Float, dyDp: Float) {
    val state = _uiState.value
    val indices = state.selectedStrokeIndices
    val objIds = state.selectedObjectIds
    if (indices.isEmpty() && objIds.isEmpty()) return
    val layerId = state.activeLayerId
    val pageId = state.currentPage?.id
    val currentStrokes = state.layerStrokes[layerId].orEmpty()

    val updatedStrokes = if (indices.isNotEmpty() && currentStrokes.isNotEmpty()) {
      currentStrokes.editSelected(indices) { StrokeTransform.transform(it, dx = dxDp, dy = dyDp) }
    } else {
      currentStrokes
    }
    val updatedObjects = transformSelectedObjectsInPage(state.pageObjects, objIds, dxDp, dyDp)
    val nextBounds = state.selectedStrokeBoundsWorld?.translate(dxDp, dyDp)
    _uiState.update { cur ->
      val nextMap = cur.layerStrokes + (layerId to updatedStrokes)
      cur.copy(
        layerStrokes = nextMap,
        stripLayerStrokes = if (pageId != null) cur.stripLayerStrokes + (pageId to nextMap) else cur.stripLayerStrokes,
        pageObjects = updatedObjects,
        stripPageObjects = if (pageId != null) cur.stripPageObjects + (pageId to updatedObjects) else cur.stripPageObjects,
        selectedStrokeBoundsWorld = nextBounds,
      )
    }
  }

  fun scaleAndRotateLassoSelection(scaleFactor: Float, rotationRad: Float) {
    val state = _uiState.value
    val indices = state.selectedStrokeIndices
    val objIds = state.selectedObjectIds
    val bounds = state.selectedStrokeBoundsWorld ?: return
    if (indices.isEmpty() && objIds.isEmpty()) return
    val layerId = state.activeLayerId
    val pageId = state.currentPage?.id
    val cx = (bounds.left + bounds.right) * 0.5f
    val cy = (bounds.top + bounds.bottom) * 0.5f

    val currentStrokes = state.layerStrokes[layerId].orEmpty()
    val updatedStrokes = if (indices.isNotEmpty()) {
      currentStrokes.editSelected(indices) { item ->
        StrokeTransform.transform(item, dx = 0f, dy = 0f, scaleFactor = scaleFactor.coerceIn(0.6f, 1.8f),
          pivotX = cx, pivotY = cy, rotationRad = rotationRad)
      }
    } else {
      currentStrokes
    }
    val effScale = scaleFactor.coerceIn(0.6f, 1.8f)
    val updatedObjects = transformSelectedObjectsInPage(state.pageObjects, objIds, 0f, 0f, effScale, cx, cy)
    val turn = objIds.isEmpty() && kotlin.math.abs(kotlin.math.cos(rotationRad)) < 0.0001f
    val halfW = ((if (turn) bounds.height else bounds.width) * 0.5f * effScale).coerceAtLeast(18f)
    val halfH = ((if (turn) bounds.width else bounds.height) * 0.5f * effScale).coerceAtLeast(18f)
    _uiState.update { cur ->
      val nextMap = cur.layerStrokes + (layerId to updatedStrokes)
      cur.copy(
        layerStrokes = nextMap,
        stripLayerStrokes = if (pageId != null) cur.stripLayerStrokes + (pageId to nextMap) else cur.stripLayerStrokes,
        pageObjects = updatedObjects,
        stripPageObjects = if (pageId != null) cur.stripPageObjects + (pageId to updatedObjects) else cur.stripPageObjects,
        selectedStrokeBoundsWorld = Rect(cx - halfW, cy - halfH, cx + halfW, cy + halfH),
      )
    }
  }

  /**
   * Persists the active layer/objects and pushes an Undo snapshot after a lasso transform completes.
   */
  fun commitLassoMove() {
    val state = _uiState.value
    val pageId = state.currentPage?.id ?: return
    val layerId = state.activeLayerId
    val strokes = state.layerStrokes[layerId].orEmpty()
    pushCurrentPageSnapshot()
    if (state.selectedStrokeIndices.isNotEmpty()) {
      persistLayer(pageId, layerId, strokes)
    }
    if (state.selectedObjectIds.isNotEmpty()) {
      persistObjects(pageId, state.pageObjects)
    }
  }

  fun duplicateLassoSelection() {
    val state = _uiState.value
    val indices = state.selectedStrokeIndices
    val objIds = state.selectedObjectIds
    if (indices.isEmpty() && objIds.isEmpty()) return
    val layerId = state.activeLayerId
    val pageId = state.currentPage?.id ?: return
    val currentStrokes = state.layerStrokes[layerId].orEmpty()
    val clones = indices.sorted().mapNotNull { currentStrokes.getOrNull(it) }
      .map { StrokeTransform.transform(it, dx = 28f, dy = 28f) }
    val nextStrokes = InkChunks.append(currentStrokes, clones)
    val newIndices = (currentStrokes.size until nextStrokes.size).toSet()

    val clonedIds = mutableSetOf<String>()
    fun cloneSelectedObjs(): PageObjects {
      if (objIds.isEmpty()) return state.pageObjects
      val o = state.pageObjects
      val newShapes = o.shapes.filter { it.id in objIds }.map {
        val nid = UUID.randomUUID().toString(); clonedIds.add(nid)
        it.copy(id = nid, x1 = it.x1 + 28f, y1 = it.y1 + 28f, x2 = it.x2 + 28f, y2 = it.y2 + 28f)
      }
      val newTbs = o.textBoxes.filter { it.id in objIds }.map {
        val nid = UUID.randomUUID().toString(); clonedIds.add(nid)
        it.copy(id = nid, x = it.x + 28f, y = it.y + 28f)
      }
      val newImgs = o.images.filter { it.id in objIds }.map {
        val nid = UUID.randomUUID().toString(); clonedIds.add(nid)
        it.copy(id = nid, x = it.x + 28f, y = it.y + 28f)
      }
      val newTbls = o.tables.filter { it.id in objIds }.map {
        val nid = UUID.randomUUID().toString(); clonedIds.add(nid)
        it.copy(id = nid, x = it.x + 28f, y = it.y + 28f)
      }
      val newStickies = o.stickyNotes.filter { it.id in objIds }.map {
        val nid = UUID.randomUUID().toString(); clonedIds.add(nid)
        it.copy(id = nid, x = it.x + 28f, y = it.y + 28f)
      }
      val newTapes = o.tapes.filter { it.id in objIds }.map {
        val nid = UUID.randomUUID().toString(); clonedIds.add(nid)
        it.copy(id = nid, x = it.x + 28f, y = it.y + 28f)
      }
      return o.copy(
        shapes = o.shapes + newShapes,
        textBoxes = o.textBoxes + newTbs,
        images = o.images + newImgs,
        tables = o.tables + newTbls,
        stickyNotes = o.stickyNotes + newStickies,
        tapes = o.tapes + newTapes,
      )
    }

    val nextObjects = cloneSelectedObjs()
    val nextBounds = state.selectedStrokeBoundsWorld?.translate(28f, 28f)

    _uiState.update { cur ->
      val nextMap = cur.layerStrokes + (layerId to nextStrokes)
      cur.copy(
        layerStrokes = nextMap,
        stripLayerStrokes = cur.stripLayerStrokes + (pageId to nextMap),
        pageObjects = nextObjects,
        stripPageObjects = cur.stripPageObjects + (pageId to nextObjects),
        selectedStrokeIndices = newIndices,
        selectedObjectIds = clonedIds,
        selectedStrokeBoundsWorld = nextBounds,
      )
    }
    pushCurrentPageSnapshot()
    if (clones.isNotEmpty()) persistLayer(pageId, layerId, nextStrokes)
    if (clonedIds.isNotEmpty()) persistObjects(pageId, nextObjects)
  }

  fun copyLassoSelection(cutAfterCopy: Boolean = false) {
    val state = _uiState.value
    val indices = state.selectedStrokeIndices
    val objIds = state.selectedObjectIds
    if (indices.isEmpty() && objIds.isEmpty()) return
    val currentStrokes = state.layerStrokes[state.activeLayerId].orEmpty()
    copiedLassoBounds = state.selectedStrokeBoundsWorld
    copiedLassoStrokes = indices.sorted().mapNotNull { currentStrokes.getOrNull(it) }
    val o = state.pageObjects
    copiedLassoObjects = PageObjects(
      shapes = o.shapes.filter { it.id in objIds },
      textBoxes = o.textBoxes.filter { it.id in objIds },
      images = o.images.filter { it.id in objIds },
      tables = o.tables.filter { it.id in objIds },
      stickyNotes = o.stickyNotes.filter { it.id in objIds },
      tapes = o.tapes.filter { it.id in objIds },
    )
    if (cutAfterCopy) {
      deleteLassoSelection()
    }
    _uiState.update {
      it.copy(
        hasCopiedLassoSelection = copiedLassoStrokes.isNotEmpty() || objIds.isNotEmpty(),
        statusMessage = if (cutAfterCopy) "選択範囲を切り取りました" else "選択範囲をコピーしました（別ページへ貼付可）",
      )
    }
  }

  fun pasteLassoSelection(targetCenterWorld: Offset? = null) {
    val state = _uiState.value
    val pageId = state.currentPage?.id ?: return
    val layerId = state.activeLayerId
    if (copiedLassoStrokes.isEmpty() &&
      copiedLassoObjects.shapes.isEmpty() &&
      copiedLassoObjects.textBoxes.isEmpty() &&
      copiedLassoObjects.images.isEmpty() &&
      copiedLassoObjects.tables.isEmpty() &&
      copiedLassoObjects.stickyNotes.isEmpty() &&
      copiedLassoObjects.tapes.isEmpty()
    ) {
      return
    }
    val source = copiedLassoBounds
    val delta = pasteOffset(source, targetCenterWorld)
    val pasteDx = delta.x
    val pasteDy = delta.y
    val currentStrokes = state.layerStrokes[layerId].orEmpty()
    val pastedStrokes = copiedLassoStrokes.map { StrokeTransform.transform(it, dx = pasteDx, dy = pasteDy) }
    val nextStrokes = InkChunks.append(currentStrokes, pastedStrokes)
    val newIndices = (currentStrokes.size until nextStrokes.size).toSet()

    val newObjIds = mutableSetOf<String>()
    val co = copiedLassoObjects
    val newShapes = co.shapes.map {
      val nid = UUID.randomUUID().toString(); newObjIds.add(nid)
      it.copy(id = nid, x1 = it.x1 + pasteDx, y1 = it.y1 + pasteDy, x2 = it.x2 + pasteDx, y2 = it.y2 + pasteDy)
    }
    val newTbs = co.textBoxes.map {
      val nid = UUID.randomUUID().toString(); newObjIds.add(nid)
      it.copy(id = nid, x = it.x + pasteDx, y = it.y + pasteDy)
    }
    val newImgs = co.images.map {
      val nid = UUID.randomUUID().toString(); newObjIds.add(nid)
      it.copy(id = nid, x = it.x + pasteDx, y = it.y + pasteDy)
    }
    val newTbls = co.tables.map {
      val nid = UUID.randomUUID().toString(); newObjIds.add(nid)
      it.copy(id = nid, x = it.x + pasteDx, y = it.y + pasteDy)
    }
    val newStickies = co.stickyNotes.map {
      val nid = UUID.randomUUID().toString(); newObjIds.add(nid)
      it.copy(id = nid, x = it.x + pasteDx, y = it.y + pasteDy)
    }
    val newTapes = co.tapes.map {
      val nid = UUID.randomUUID().toString(); newObjIds.add(nid)
      it.copy(id = nid, x = it.x + pasteDx, y = it.y + pasteDy)
    }
    val nextObjects = state.pageObjects.copy(
      shapes = state.pageObjects.shapes + newShapes,
      textBoxes = state.pageObjects.textBoxes + newTbs,
      images = state.pageObjects.images + newImgs,
      tables = state.pageObjects.tables + newTbls,
      stickyNotes = state.pageObjects.stickyNotes + newStickies,
      tapes = state.pageObjects.tapes + newTapes,
    )
    _uiState.update { cur ->
      val nextMap = cur.layerStrokes + (layerId to nextStrokes)
      cur.copy(
        layerStrokes = nextMap,
        stripLayerStrokes = cur.stripLayerStrokes + (pageId to nextMap),
        pageObjects = nextObjects,
        stripPageObjects = cur.stripPageObjects + (pageId to nextObjects),
        selectedStrokeIndices = newIndices,
        selectedObjectIds = newObjIds,
        selectedStrokeBoundsWorld = source?.translate(delta),
        statusMessage = "選択範囲を貼り付けました",
      )
    }
    pushCurrentPageSnapshot()
    if (pastedStrokes.isNotEmpty()) persistLayer(pageId, layerId, nextStrokes)
    if (newObjIds.isNotEmpty()) persistObjects(pageId, nextObjects)
  }

  fun deleteLassoSelection() {
    val state = _uiState.value
    val indices = state.selectedStrokeIndices
    val objIds = state.selectedObjectIds
    if (indices.isEmpty() && objIds.isEmpty()) return
    val layerId = state.activeLayerId
    val pageId = state.currentPage?.id ?: return
    val nextStrokes = state.layerStrokes[layerId].orEmpty().editSelected(indices) { null }
    val o = state.pageObjects
    val nextObjects = if (objIds.isEmpty()) o else o.copy(
      shapes = o.shapes.filterNot { it.id in objIds || it.fromShapeId in objIds || it.toShapeId in objIds },
      textBoxes = o.textBoxes.filterNot { it.id in objIds },
      images = o.images.filterNot { it.id in objIds },
      tables = o.tables.filterNot { it.id in objIds },
      stickyNotes = o.stickyNotes.filterNot { it.id in objIds },
      tapes = o.tapes.filterNot { it.id in objIds },
    )

    _uiState.update { cur ->
      val nextMap = cur.layerStrokes + (layerId to nextStrokes)
      cur.copy(
        layerStrokes = nextMap,
        stripLayerStrokes = cur.stripLayerStrokes + (pageId to nextMap),
        pageObjects = nextObjects,
        stripPageObjects = cur.stripPageObjects + (pageId to nextObjects),
        selectedStrokeIndices = emptySet(),
        selectedObjectIds = emptySet(),
        selectedStrokeBoundsWorld = null,
      )
    }
    pushCurrentPageSnapshot()
    if (indices.isNotEmpty()) persistLayer(pageId, layerId, nextStrokes)
    if (objIds.isNotEmpty()) persistObjects(pageId, nextObjects)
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
          _uiState.update { it.closeAllSidePanels().copy(webSearchInitialQuery = text) }
        }
        .onFailure {
          _uiState.update { it.closeAllSidePanels().copy(webSearchInitialQuery = state.meta?.title ?: "検索") }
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
    if (selected.isEmpty()) return
    val (svg, w, h) = SvgRenderer.strokesToSvg(selected)
    val serializedVec = selected.map { StrokeSerialization.serialize(it) }
    val stamp = CustomStamp(
      name = "$name ${state.customStamps.size + 1}",
      svgContent = svg,
      widthDp = w.coerceIn(60f, 360f),
      heightDp = h.coerceIn(60f, 360f),
      vectorStrokes = serializedVec,
      lastUsedAtMs = System.currentTimeMillis(),
    )
    val next = state.customStamps + stamp
    _uiState.update {
      it.copy(
        customStamps = next,
        selectedStrokeIndices = emptySet(),
        selectedStrokeBoundsWorld = null,
        statusMessage = "「${stamp.name}」を編集可能スタンプとして登録しました",
      )
    }
    persistenceQueue.trySend { repository.saveCustomStamps(next) }
  }

  fun clearLassoSelection() {
    _uiState.update {
      it.copy(
        lassoWorldPoints = emptyList(),
        selectedStrokeIndices = emptySet(),
        selectedObjectIds = emptySet(),
        selectedStrokeBoundsWorld = null,
      )
    }
  }

  // --- Insert Vertical Space ---

  fun startVerticalSpace(world: Offset) {
    var state = _uiState.value
    if (isContinuousStrip(state)) {
      val hitIdx = stripPageAt(state, world)
      if (hitIdx != state.currentPageIndex) {
        activateLoadedStripPage(hitIdx) ?: return
        state = _uiState.value
      }
    }
    val localY = world.y - stripOrigin(state).y
    _uiState.update {
      it.copy(verticalSpaceGuideYDp = localY, verticalSpaceDeltaYDp = 0f)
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
      val nextObjs = shiftedObjects.copy(shapes = StrokeTransform.syncConnectorEndpoints(shiftedObjects.shapes))
      it.copy(
        layerStrokes = updatedMap,
        stripLayerStrokes = it.stripLayerStrokes + (page.id to updatedMap),
        pageObjects = nextObjs,
        stripPageObjects = it.stripPageObjects + (page.id to nextObjs),
        statusMessage = if (deltaY > 0) "縦スペースを ${deltaY.toInt()}dp 挿入しました" else "縦スペースを ${(-deltaY).toInt()}dp 詰めました",
      )
    }
    persistObjects(page.id, _uiState.value.pageObjects)
    pushCurrentPageSnapshot()
  }

  // --- Shapes, Memorization Tapes & Laser Pointer ---

  fun startShape(worldPos: Offset) {
    var state = _uiState.value
    if (isContinuousStrip(state)) {
      val hitIdx = stripPageAt(state, worldPos)
      if (hitIdx != state.currentPageIndex) {
        activateLoadedStripPage(hitIdx) ?: return
        state = _uiState.value
      }
    }
    val local = worldPos - stripOrigin(state)
    shapeStartWorld = local
    val slot = state.currentSlot
    _uiState.update {
      it.copy(
        previewShape = ShapeItem(
          type = it.selectedShapeType,
          x1 = local.x,
          y1 = local.y,
          x2 = local.x,
          y2 = local.y,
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
    val state = _uiState.value
    val preview = state.previewShape ?: return
    val local = worldPos - stripOrigin(state)
    var endX = local.x
    var endY = local.y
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
    updateAndPersistObjects(pageId, nextObjects, selectObjectId = preview.id)
  }

  fun deleteShape(shapeId: String) {
    val pageId = _uiState.value.currentPage?.id ?: return
    val next = _uiState.value.pageObjects.copy(
      shapes = _uiState.value.pageObjects.shapes.filterNot {
        it.id == shapeId || it.fromShapeId == shapeId || it.toShapeId == shapeId
      },
    )
    clearSelectionIfDeleted(shapeId)
    updateAndPersistObjects(pageId, next)
  }

  fun moveShape(id: String, dxDp: Float, dyDp: Float) {
    _uiState.update { st ->
      val pageId = st.currentPage?.id
      val movedShapes = st.pageObjects.shapes.map { s ->
        if (s.id != id) s
        else s.copy(x1 = s.x1 + dxDp, y1 = s.y1 + dyDp, x2 = s.x2 + dxDp, y2 = s.y2 + dyDp)
      }
      val synced = StrokeTransform.syncConnectorEndpoints(movedShapes)
      val nextObjs = st.pageObjects.copy(shapes = synced)
      st.copy(
        pageObjects = nextObjs,
        stripPageObjects = if (pageId != null) st.stripPageObjects + (pageId to nextObjs) else st.stripPageObjects,
      )
    }
  }

  fun resizeShape(id: String, dwDp: Float, dhDp: Float) {
    _uiState.update { st ->
      val pageId = st.currentPage?.id
      val resized = st.pageObjects.shapes.map { s ->
        if (s.id != id) s
        else {
          if (s.type == ShapeType.LINE || s.type == ShapeType.ARROW) {
            s.copy(x2 = s.x2 + dwDp, y2 = s.y2 + dhDp)
          } else {
            val l = minOf(s.x1, s.x2)
            val t = minOf(s.y1, s.y2)
            val w = (abs(s.x2 - s.x1) + dwDp).coerceIn(24f, 1200f)
            val h = (abs(s.y2 - s.y1) + dhDp).coerceIn(24f, 1200f)
            s.copy(x1 = l, y1 = t, x2 = l + w, y2 = t + h)
          }
        }
      }
      val synced = StrokeTransform.syncConnectorEndpoints(resized)
      val nextObjs = st.pageObjects.copy(shapes = synced)
      st.copy(
        pageObjects = nextObjs,
        stripPageObjects = if (pageId != null) st.stripPageObjects + (pageId to nextObjs) else st.stripPageObjects,
      )
    }
  }

  fun createConnectorFromShape(fromShapeId: String, toShapeId: String? = null) {
    val st = _uiState.value
    val pageId = st.currentPage?.id ?: return
    val fromS = st.pageObjects.shapes.firstOrNull { it.id == fromShapeId } ?: return
    val partner = if (toShapeId != null) {
      st.pageObjects.shapes.firstOrNull { it.id == toShapeId }
    } else {
      st.pageObjects.shapes
        .filter { it.id != fromShapeId && !it.isConnector }
        .minByOrNull { other ->
          val dx = ((other.x1 + other.x2) - (fromS.x1 + fromS.x2)) * 0.5f
          val dy = ((other.y1 + other.y2) - (fromS.y1 + fromS.y2)) * 0.5f
          dx * dx + dy * dy
        }
    } ?: return
    val slot = st.currentSlot
    val connector = ShapeItem(
      type = ShapeType.ARROW,
      x1 = (fromS.x1 + fromS.x2) * 0.5f,
      y1 = (fromS.y1 + fromS.y2) * 0.5f,
      x2 = (partner.x1 + partner.x2) * 0.5f,
      y2 = (partner.y1 + partner.y2) * 0.5f,
      strokeColorHex = slot.colorHex,
      strokeWidthDp = slot.sizeDp.coerceIn(2f, 8f),
      fillColorHex = slot.colorHex,
      fillAlpha = 0f,
      isConnector = true,
      fromShapeId = fromShapeId,
      toShapeId = partner.id,
    )
    val synced = StrokeTransform.syncConnectorEndpoints(st.pageObjects.shapes + connector)
    updateAndPersistObjects(pageId, st.pageObjects.copy(shapes = synced), selectObjectId = connector.id)
    _uiState.update { it.copy(statusMessage = "図形コネクタを接続しました（図形移動に自動追従）") }
  }

  fun startTape(worldPos: Offset) {
    var state = _uiState.value
    if (isContinuousStrip(state)) {
      val hitIdx = stripPageAt(state, worldPos)
      if (hitIdx != state.currentPageIndex) {
        activateLoadedStripPage(hitIdx) ?: return
        state = _uiState.value
      }
    }
    val local = worldPos - stripOrigin(state)
    tapeStartWorld = local
    _uiState.update {
      it.copy(previewTape = Rect(local.x, local.y, local.x, local.y))
    }
  }

  fun dragTape(worldPos: Offset) {
    val start = tapeStartWorld ?: return
    val state = _uiState.value
    val local = worldPos - stripOrigin(state)
    _uiState.update {
      it.copy(
        previewTape = Rect(
          left = minOf(start.x, local.x),
          top = minOf(start.y, local.y),
          right = maxOf(start.x, local.x),
          bottom = maxOf(start.y, local.y),
        ),
      )
    }
  }

  fun endTape() {
    tapeStartWorld = null
    val state = _uiState.value
    val rect = state.previewTape ?: return
    val curPage = state.currentPage ?: return
    val pageId = curPage.id
    _uiState.update { it.copy(previewTape = null) }
    if (rect.width < 12f && rect.height < 10f) return
    val tape = TapeItem(
      x = rect.left,
      y = rect.top,
      widthDp = rect.width.coerceAtLeast(36f),
      heightDp = rect.height.coerceAtLeast(24f),
    )
    val next = state.pageObjects.copy(tapes = state.pageObjects.tapes + tape)
    updateAndPersistObjects(pageId, next, selectObjectId = tape.id)

    // R4-08: Auto-extract PDF text or ML Kit handwriting under the newly placed memory tape
    viewModelScope.launch {
      val autoLabel = extractAutoLabelUnderTape(curPage, tape, state.layerStrokes.values.flatten())
      if (autoLabel.isNotBlank()) {
        val latest = _uiState.value
        val curObjs = if (latest.currentPage?.id == pageId) latest.pageObjects else latest.stripPageObjects[pageId]
        val existingTape = curObjs?.tapes?.firstOrNull { it.id == tape.id }
        if (existingTape != null && existingTape.label.isBlank()) {
          val updated = curObjs.copy(
            tapes = curObjs.tapes.map { if (it.id == tape.id) it.copy(label = autoLabel) else it },
          )
          if (latest.currentPage?.id == pageId) {
            updateAndPersistObjects(pageId, updated, recordHistory = false)
          } else {
            _uiState.update { it.copy(stripPageObjects = it.stripPageObjects + (pageId to updated)) }
            persistObjects(pageId, updated)
          }
        }
      }
    }
  }

  private suspend fun extractAutoLabelUnderTape(
    page: PageMeta,
    tape: TapeItem,
    allStrokes: List<TimedStroke>,
  ): String {
    val tapeRight = tape.x + tape.widthDp
    val tapeBottom = tape.y + tape.heightDp
    val cachedBlocks = _uiState.value.extractedPdfParagraphsByPage[page.id]
      ?: if (page.pdfPageIndex != null) {
        val pdfFile = if (!page.pdfSourceFileName.isNullOrBlank()) {
          repository.getPdfSourceFile(notebookId, page.pdfSourceFileName)
        } else {
          repository.getPdfFile(notebookId)
        }
        PdfDirectTextEditor.extractParagraphs(pdfFile, page.pdfPageIndex)
      } else emptyList()

    if (cachedBlocks.isNotEmpty()) {
      val hits = cachedBlocks.filter { b ->
        val sx = page.effectiveWidthDp / b.pageWidthPt.coerceAtLeast(1f)
        val sy = page.effectiveHeightDp / b.pageHeightPt.coerceAtLeast(1f)
        val bx0 = page.margin.leftDp + b.leftPt * sx
        val by0 = page.margin.topDp + b.topPt * sy
        val bx1 = page.margin.leftDp + b.rightPt * sx
        val by1 = page.margin.topDp + b.bottomPt * sy
        bx0 <= tapeRight && bx1 >= tape.x && by0 <= tapeBottom && by1 >= tape.y
      }.map { it.text.trim() }.filter { it.isNotEmpty() }
      if (hits.isNotEmpty()) return hits.joinToString(" ").take(120)
    }

    val overlapping = allStrokes.filter { ts ->
      val box = ts.stroke.shape.computeBoundingBox() ?: return@filter false
      box.xMin <= tapeRight && box.xMax >= tape.x && box.yMin <= tapeBottom && box.yMax >= tape.y
    }
    if (overlapping.isNotEmpty()) {
      val res = HandwritingRecognizer.recognizeStrokes(overlapping)
      val recognized = res.getOrNull()?.trim().orEmpty()
      if (recognized.isNotEmpty()) return recognized.take(120)
    }
    return ""
  }

  fun updateTapeLabel(tapeId: String, label: String) {
    val pageId = _uiState.value.currentPage?.id ?: return
    val next = _uiState.value.pageObjects.copy(
      tapes = _uiState.value.pageObjects.tapes.map {
        if (it.id == tapeId) it.copy(label = label.trim()) else it
      },
    )
    updateAndPersistObjects(pageId, next)
  }

  fun moveTape(id: String, dxDp: Float, dyDp: Float) {
    _uiState.update { st ->
      val updated = st.pageObjects.tapes.map { t ->
        if (t.id == id) t.copy(x = t.x + dxDp, y = t.y + dyDp) else t
      }
      st.copy(pageObjects = st.pageObjects.copy(tapes = updated))
    }
  }

  fun resizeTape(id: String, dwDp: Float, dhDp: Float) {
    _uiState.update { st ->
      val updated = st.pageObjects.tapes.map { t ->
        if (t.id != id) t
        else t.copy(
          widthDp = (t.widthDp + dwDp).coerceIn(36f, 1000f),
          heightDp = (t.heightDp + dhDp).coerceIn(24f, 400f),
        )
      }
      st.copy(pageObjects = st.pageObjects.copy(tapes = updated))
    }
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
  fun setBookTapes(open:Boolean) {
    val ids=_uiState.value.pages.map {it.id}
    persistenceQueue.trySend {
      var count=0
      for(id in ids) {
        val disk=repository.loadPageObjects(notebookId,id)
        var next:PageObjects?=null
        _uiState.update { st ->
          val source=if(st.currentPage?.id==id) st.pageObjects else st.stripPageObjects[id] ?: disk
          if(source.tapes.isEmpty() || st.pages.none {it.id==id}) {next=null;st}
          else {
            val changed=source.tapeState(null,open)
            next=changed
            st.copy(pageObjects=if(st.currentPage?.id==id) changed else st.pageObjects,
              stripPageObjects=if(id in st.stripPageObjects) st.stripPageObjects+(id to changed) else st.stripPageObjects)
          }
        }
        next?.let { repository.savePageObjects(notebookId,id,it);count+=it.tapes.size }
      }
      reportStatus("暗記テープ $count 件を変更しました")
    }
  }

  fun toggleAllTapesReveal() {
    val state = _uiState.value
    val pageId = state.currentPage?.id ?: return
    val tapes = state.pageObjects.tapes
    if (tapes.isEmpty()) return reportStatus("このページに暗記テープがありません。隠したい場所にテープを貼ってください")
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
    clearSelectionIfDeleted(tapeId)
    updateAndPersistObjects(pageId, next)
  }

  fun pushLaserPoint(worldPos: Offset) {
    val now = System.currentTimeMillis()
    val state = _uiState.value
    val local = worldPos - stripOrigin(state)
    val duration = state.settings.laserDurationMs
    val filtered = state.laserPoints.filter { now - it.createdAtMs < duration }
    _uiState.update {
      it.copy(
        laserPoints = filtered + LaserPoint(local, now),
        laserNowMs = now,
      )
    }
    if (laserTickerJob?.isActive != true) {
      laserTickerJob = viewModelScope.launch {
        while (isActive) {
          delay(if(_uiState.value.settings.einkModeEnabled) 160L else 40L)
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
    val state = _uiState.value
    val pageId = state.currentPage?.id ?: return
    val ds = state.settings.textBoxDefaultStyle
    val item = TextBoxItem(
      x = (centerWorld.x - 100f).coerceAtLeast(20f),
      y = (centerWorld.y - 24f).coerceAtLeast(20f),
      text = text.ifBlank { "テキスト" },
      fontSizeSp = ds.fontSizeSp,
      textColorHex = ds.textColorHex,
      backgroundColorHex = ds.backgroundColorHex,
      isBold = ds.isBold,
      textAlign = ds.textAlign,
      isVerticalText = ds.isVerticalText,
      isRtl = ds.isRtl,
      lineSpacingMultiplier = ds.lineSpacingMultiplier,
      decorationUnderline = ds.decorationUnderline,
      underlineColorHex = ds.underlineColorHex,
    )
    updateAndPersistObjects(pageId, state.pageObjects.copy(textBoxes = state.pageObjects.textBoxes + item), selectObjectId = item.id)
  }

  fun resizeTextBox(id: String, dwDp: Float) {
    _uiState.update { st ->
      val updated = st.pageObjects.textBoxes.map { tb ->
        if (tb.id != id) tb
        else tb.copy(widthDp = (tb.widthDp + dwDp).coerceIn(80f, 1000f))
      }
      st.copy(pageObjects = st.pageObjects.copy(textBoxes = updated))
    }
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

  fun insertImageFromUri(context: Context, uri: Uri, centerWorld: Offset) =
    insertImages(context, listOf(uri), centerWorld, 1f)

  private val materialPrefs by lazy {getApplication<Application>().getSharedPreferences("pinned_material",0)}
  fun pinMaterial(shape:Boolean){
    val state=_uiState.value
    val id=(if(shape)state.pageObjects.shapes.lastOrNull()?.id else state.pageObjects.images.lastOrNull()?.id)?:return
    val page=state.currentPage?:return
    materialPrefs.edit().putString("$notebookId:$shape",page.id+"|"+id).apply()
    reportStatus("このノートに素材を固定しました。元の素材を削除すると固定も解除されます")
  }
  fun reuseMaterial(shape:Boolean){
    val state=_uiState.value
    val key=materialPrefs.getString("$notebookId:$shape",null)
    val source=state.pages.firstOrNull{it.id==key?.substringBefore('|')}
    if(key==null || source==null){reportStatus("最初にこのノートで素材を固定してください");return}
    viewModelScope.launch {
      try{
        val obj=if(source==state.currentPage)state.pageObjects else state.stripPageObjects[source.id]?:repository.loadPageObjects(notebookId,source.id)
        if(_uiState.value.currentPage?.id!=state.currentPage?.id)return@launch
        placeCopy(shape,obj,key.substringAfter('|'))
      }catch(c:kotlinx.coroutines.CancellationException){throw c}
      catch(_:Exception){reportStatus("固定した素材を読み込めません")}
    }
  }
  fun repeatPlacement(shape:Boolean) = placeCopy(shape,_uiState.value.pageObjects,null)
  private fun placeCopy(shape:Boolean,source:PageObjects,ref:String?) {
    val state=_uiState.value
    val page=state.currentPage?:return
    val o=state.pageObjects
    val next=if(shape){
      val a=source.shapes.lastOrNull{ref==null||ref==it.id}?:return reportStatus("元の図形が見つかりません")
      o.copy(shapes=o.shapes+a.copy(id=UUID.randomUUID().toString(),groupId=null,fromShapeId=null,toShapeId=null,x1=a.x1+18,y1=a.y1+18,x2=a.x2+18,y2=a.y2+18))
    } else {
      val a=source.images.lastOrNull{ref==null||ref==it.id}?:return reportStatus("元の画像が見つかりません")
      o.copy(images=o.images+a.copy(id=UUID.randomUUID().toString(),groupId=null,x=a.x+18,y=a.y+18))
    }
    updateAndPersistObjects(page.id,next)
  }

  internal fun insertImages(context: Context, images: List<Uri>, centerWorld: Offset, scale: Float, separate: Boolean = false, plan:PlacementPlan=PlacementPlan()) {
    val pageId = _uiState.value.currentPage?.id ?: return
    viewModelScope.launch {
      val imported = mutableListOf<ImageItem>()
      for (uri in images) {
      val name = withContext(Dispatchers.IO) { runCatching { resolveUriFileName(context, uri) }.getOrDefault("画像") }
      val isSvg = name.endsWith(".svg", ignoreCase = true) ||
        runCatching { context.contentResolver.getType(uri) }.getOrNull()?.contains("svg", ignoreCase = true) == true
      val ext = if (isSvg) "svg" else "png"
      val fileName = "img_${UUID.randomUUID()}.$ext"
      val dest = repository.getMediaFile(notebookId, fileName)
      var widthDp = 260f
      var heightDp = 190f
      val ok = withContext(Dispatchers.IO) {
        try {
          if (isSvg) {
            val raw = context.contentResolver.openInputStream(uri)?.use { it.limitedBytes(8*1024*1024).decodeToString() }.orEmpty()
            val sanitized = SvgSanitizer.sanitize(raw)
            dest.writeText(sanitized)
          } else {
            context.contentResolver.openInputStream(uri)?.use { inp ->
              dest.outputStream().use { out -> inp.transferLimited(out,128L*1024*1024) }
            }
            val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(dest.absolutePath, opts)
            if (opts.outWidth > 0 && opts.outHeight > 0) {
              widthDp = 320f
              heightDp = (widthDp * opts.outHeight.toFloat() / opts.outWidth.toFloat()).coerceIn(80f, 640f)
            }
          }
          dest.exists() && dest.length() > 0L
        } catch (e: Exception) {
          android.util.Log.w("EditorViewModel", "Failed to load dropped/picked image", e)
          false
        }
      }
      if (!ok) {dest.delete();continue}
      imported += ImageItem(fileName = fileName, isSvg = isSvg, x = 0f, y = 0f,
        widthDp = widthDp * scale, heightDp = (if(plan.square)widthDp else heightDp) * scale, caption = name,
        rotationDegrees=(plan.rotations[uri]?:0).toFloat(),cropPolygon=plan.crop())
      }
      if (imported.isEmpty() || pageId != _uiState.value.currentPage?.id) {
        _uiState.update { it.copy(statusMessage = "画像を挿入できません。ページとファイルを確認してください") }
        return@launch
      }
      if (separate) {
        val source = _uiState.value.currentPage ?: return@launch
        val additions = imported.map { item ->
          val blank = PageMeta(widthDp = source.widthDp, heightDp = source.heightDp)
          val ratio = minOf((blank.widthDp - 24f) / item.widthDp, (blank.heightDp - 24f) / item.heightDp).coerceAtLeast(.01f)
          val w = item.widthDp * ratio
          val h = item.heightDp * ratio
          blank to PageObjects(images = listOf(item.copy(widthDp = w, heightDp = h,
            x = (blank.widthDp - w) / 2, y = (blank.heightDp - h) / 2)))
        }
        try {
          withContext(Dispatchers.IO) { additions.forEach { (page, objects) -> repository.savePageObjects(notebookId, page.id, objects) } }
        } catch (e: kotlinx.coroutines.CancellationException) { throw e }
        catch (_: Exception) { reportStatus("ページを追加できません。空き容量を確認してください"); return@launch }
        val state = _uiState.value
        val at = state.pages.indexOfFirst { it.id == pageId } + 1
        if (at == 0) { reportStatus("追加先が削除されました"); return@launch }
        val mapping = state.pages.indices.associateWith { if (it >= at) it + additions.size else it }
        _uiState.update { live -> remapPageIndicesInState(live, mapping).copy(
          pages = live.pages.toMutableList().apply { addAll(at, additions.map { it.first }) },
          statusMessage = "${additions.size} / ${images.size}枚を新しいページに追加しました") }
        persistDocument()
        if (state.currentPage?.id == pageId) selectPage(at, forceReload = true)
        return@launch
      }
      val pageHeight = if (_uiState.value.meta?.mode == NotebookMode.INFINITE) Float.MAX_VALUE else _uiState.value.currentPage?.effectiveHeightDp ?: 1120f
      val pageWidth = if (_uiState.value.meta?.mode == NotebookMode.INFINITE) Float.MAX_VALUE else _uiState.value.currentPage?.effectiveWidthDp ?: 800f
      val placed = com.mynote.app.data.arrangePictures(imported,pageWidth,pageHeight,centerWorld.x,centerWorld.y)
      val current = _uiState.value.pageObjects
      updateAndPersistObjects(pageId, current.copy(images = if(plan.behind) placed+current.images else current.images + placed), selectObjectId = placed.first().id)
      _uiState.update { it.copy(statusMessage = "画像を ${placed.size} / ${images.size} 枚挿入しました") }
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
      updateAndPersistObjects(pageId, _uiState.value.pageObjects.copy(images = _uiState.value.pageObjects.images + item), selectObjectId = item.id)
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
      updateAndPersistObjects(pageId, _uiState.value.pageObjects.copy(images = _uiState.value.pageObjects.images + item), selectObjectId = item.id)
    }
  }

  fun insertCustomStamp(stamp: CustomStamp, centerWorld: Offset) {
    val updatedStamps = _uiState.value.customStamps.map { st ->
      if (st.id == stamp.id) st.copy(lastUsedAtMs = System.currentTimeMillis()) else st
    }
    _uiState.update { it.copy(customStamps = updatedStamps) }
    persistenceQueue.trySend { repository.saveCustomStamps(updatedStamps) }

    if (stamp.vectorStrokes.isNotEmpty()) {
      val decoded = stamp.vectorStrokes.mapNotNull { StrokeSerialization.deserialize(it) }
      if (decoded.isNotEmpty()) {
        var minX = Float.POSITIVE_INFINITY
        var minY = Float.POSITIVE_INFINITY
        var maxX = Float.NEGATIVE_INFINITY
        var maxY = Float.NEGATIVE_INFINITY
        decoded.forEach { ts ->
          ts.stroke.shape.computeBoundingBox()?.let { b ->
            minX = minOf(minX, b.xMin)
            minY = minOf(minY, b.yMin)
            maxX = maxOf(maxX, b.xMax)
            maxY = maxOf(maxY, b.yMax)
          }
        }
        val dx = if (minX.isFinite()) centerWorld.x - (minX + maxX) / 2f else 0f
        val dy = if (minY.isFinite()) centerWorld.y - (minY + maxY) / 2f else 0f
        val movedStrokes = decoded.map { StrokeTransform.transform(it, dx = dx, dy = dy).stroke }
        commitLocalizedStrokesOnActivePage(movedStrokes)
        reportStatus("編集可能ベクタースタンプ「${stamp.name}」を貼付しました")
        return
      }
    }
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
    updateAndPersistObjects(pageId, _uiState.value.pageObjects.copy(shapes = _uiState.value.pageObjects.shapes + shape), selectObjectId = shape.id)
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
      val target = st.pageObjects.images.firstOrNull { it.id == id } ?: return@update st
      val grpId = target.groupId
      val pageW = st.currentPage?.totalWidthDp ?: 794f
      val pageH = st.currentPage?.totalHeightDp ?: 1123f
      var guideX: Float? = null
      var guideY: Float? = null
      var actualDx = dxDp
      var actualDy = dyDp
      var nx = target.x + dxDp
      var ny = target.y + dyDp
      val cx = pageW / 2f
      if (abs((nx + target.widthDp / 2f) - cx) < 10f) {
        nx = cx - target.widthDp / 2f
        actualDx = nx - target.x
        guideX = cx
      }
      val cy = pageH / 2f
      if (abs((ny + target.heightDp / 2f) - cy) < 10f) {
        ny = cy - target.heightDp / 2f
        actualDy = ny - target.y
        guideY = cy
      }
      val updatedImages = st.pageObjects.images.map { img ->
        if (img.id == id || (grpId != null && img.groupId == grpId)) {
          img.copy(x = img.x + actualDx, y = img.y + actualDy)
        } else img
      }
      val updatedObjs = if (grpId != null) {
        st.pageObjects.copy(
          images = updatedImages,
          shapes = st.pageObjects.shapes.map { s ->
            if (s.groupId == grpId) s.copy(x1 = s.x1 + actualDx, y1 = s.y1 + actualDy, x2 = s.x2 + actualDx, y2 = s.y2 + actualDy) else s
          },
          textBoxes = st.pageObjects.textBoxes.map { tb ->
            if (tb.groupId == grpId) tb.copy(x = tb.x + actualDx, y = tb.y + actualDy) else tb
          },
          stickyNotes = st.pageObjects.stickyNotes.map { sn ->
            if (sn.groupId == grpId) sn.copy(x = sn.x + actualDx, y = sn.y + actualDy) else sn
          },
          tables = st.pageObjects.tables.map { tbl ->
            if (tbl.groupId == grpId) tbl.copy(x = tbl.x + actualDx, y = tbl.y + actualDy) else tbl
          },
          tapes = st.pageObjects.tapes.map { tp ->
            if (tp.groupId == grpId) tp.copy(x = tp.x + actualDx, y = tp.y + actualDy) else tp
          },
        )
      } else {
        st.pageObjects.copy(images = updatedImages)
      }
      // Also translate ink strokes anchored to this image (`C-07`) or sharing its groupId
      val curLayerId = st.activeLayerId
      val curStrokes = st.layerStrokes[curLayerId].orEmpty()
      val hasAnchored = curStrokes.any { it.anchorImageId == id || (grpId != null && it.groupId == grpId) }
      val nextLayerStrokes = if (hasAnchored && (actualDx != 0f || actualDy != 0f)) {
        val shifted = curStrokes.map { ts ->
          if (ts.anchorImageId == id || (grpId != null && ts.groupId == grpId)) {
            StrokeTransform.transform(ts, dx = actualDx, dy = actualDy)
          } else ts
        }
        st.layerStrokes + (curLayerId to shifted)
      } else st.layerStrokes
      val pageId = st.currentPage?.id
      st.copy(
        pageObjects = updatedObjs,
        layerStrokes = nextLayerStrokes,
        stripLayerStrokes = if (pageId != null && hasAnchored) st.stripLayerStrokes + (pageId to nextLayerStrokes) else st.stripLayerStrokes,
        strokeRenderGeneration = if (hasAnchored) st.strokeRenderGeneration + 1L else st.strokeRenderGeneration,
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
    clearSelectionIfDeleted(id)
    updateAndPersistObjects(pageId, next)
  }

  fun deleteTextBox(id: String) {
    val pageId = _uiState.value.currentPage?.id ?: return
    val next = _uiState.value.pageObjects.copy(
      textBoxes = _uiState.value.pageObjects.textBoxes.filterNot { it.id == id },
    )
    clearSelectionIfDeleted(id)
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
    updateAndPersistObjects(pageId, _uiState.value.pageObjects.copy(stickyNotes = _uiState.value.pageObjects.stickyNotes + note), selectObjectId = note.id)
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

  fun resizeStickyNote(id: String, dwDp: Float, dhDp: Float) {
    _uiState.update { st ->
      val updated = st.pageObjects.stickyNotes.map { sn ->
        if (sn.id != id) sn
        else {
          val curH = if (sn.heightDp > 0f) sn.heightDp else if (sn.isExpanded) 132f else 56f
          sn.copy(
            widthDp = (sn.widthDp + dwDp).coerceIn(120f, 640f),
            heightDp = (curH + dhDp).coerceIn(48f, 600f),
          )
        }
      }
      st.copy(pageObjects = st.pageObjects.copy(stickyNotes = updated))
    }
  }

  fun deleteStickyNote(id: String) {
    val pageId = _uiState.value.currentPage?.id ?: return
    val next = _uiState.value.pageObjects.copy(
      stickyNotes = _uiState.value.pageObjects.stickyNotes.filterNot { it.id == id },
    )
    clearSelectionIfDeleted(id)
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
    updateAndPersistObjects(pageId, _uiState.value.pageObjects.copy(tables = _uiState.value.pageObjects.tables + table), selectObjectId = table.id)
  }

  fun resizeTable(id: String, dwDp: Float, dhDp: Float) {
    _uiState.update { st ->
      val updated = st.pageObjects.tables.map { tbl ->
        if (tbl.id != id) tbl
        else {
          val cols = tbl.cols.coerceAtLeast(1)
          val rows = tbl.rows.coerceAtLeast(1)
          tbl.copy(
            cellWidthDp = (tbl.cellWidthDp + dwDp / cols).coerceIn(40f, 320f),
            cellHeightDp = (tbl.cellHeightDp + dhDp / rows).coerceIn(28f, 160f),
          )
        }
      }
      st.copy(pageObjects = st.pageObjects.copy(tables = updated))
    }
  }

  fun toggleTableTransparentCells(id: String) {
    val pageId = _uiState.value.currentPage?.id ?: return
    val updated = _uiState.value.pageObjects.tables.map { tbl ->
      if (tbl.id == id) tbl.copy(transparentCells = !tbl.transparentCells) else tbl
    }
    updateAndPersistObjects(pageId, _uiState.value.pageObjects.copy(tables = updated))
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
    _uiState.update { cur ->
      cur.copy(
        snapGuideXWorld = null,
        snapGuideYWorld = null,
        stripPageObjects = cur.stripPageObjects + (pageId to state.pageObjects),
      )
    }
    pushCurrentPageSnapshot()
    persistObjects(pageId, state.pageObjects)
    state.layerStrokes[state.activeLayerId]?.let { strokes ->
      if (strokes.any { it.anchorImageId != null || it.groupId != null }) {
        persistLayer(pageId, state.activeLayerId, strokes)
      }
    }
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
    clearSelectionIfDeleted(tableId)
    updateAndPersistObjects(pageId, next)
  }

  fun addTableRow(tableId: String) {
    val pageId = _uiState.value.currentPage?.id ?: return
    val next = _uiState.value.pageObjects.copy(
      tables = _uiState.value.pageObjects.tables.map { tbl ->
        if (tbl.id != tableId || tbl.rows >= 20) tbl
        else {
          val cells = tbl.cells.toMutableList()
          while (cells.size < tbl.rows * tbl.cols) cells.add("")
          repeat(tbl.cols) { cells.add("") }
          tbl.copy(rows = tbl.rows + 1, cells = cells)
        }
      },
    )
    updateAndPersistObjects(pageId, next)
  }

  fun removeTableRow(tableId: String) {
    val pageId = _uiState.value.currentPage?.id ?: return
    val next = _uiState.value.pageObjects.copy(
      tables = _uiState.value.pageObjects.tables.map { tbl ->
        if (tbl.id != tableId || tbl.rows <= 1) tbl
        else {
          val newRows = tbl.rows - 1
          val cells = tbl.cells.take(newRows * tbl.cols)
          tbl.copy(rows = newRows, cells = cells)
        }
      },
    )
    updateAndPersistObjects(pageId, next)
  }

  fun addTableCol(tableId: String) {
    val pageId = _uiState.value.currentPage?.id ?: return
    val next = _uiState.value.pageObjects.copy(
      tables = _uiState.value.pageObjects.tables.map { tbl ->
        if (tbl.id != tableId || tbl.cols >= 15) tbl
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
    updateAndPersistObjects(pageId, next)
  }

  fun removeTableCol(tableId: String) {
    val pageId = _uiState.value.currentPage?.id ?: return
    val next = _uiState.value.pageObjects.copy(
      tables = _uiState.value.pageObjects.tables.map { tbl ->
        if (tbl.id != tableId || tbl.cols <= 1) tbl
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
    updateAndPersistObjects(pageId, next)
  }

  fun selectObject(id: String?) {
    _uiState.update { it.copy(selectedObjectId = id) }
  }

  fun clearSelectedObject() {
    if (_uiState.value.selectedObjectId != null) {
      _uiState.update { it.copy(selectedObjectId = null) }
    }
  }

  fun onLongPressSelectObject(id: String) {
    suppressMicroStrokeUntilMs = System.currentTimeMillis() + 500L
    _uiState.update { it.copy(selectedObjectId = id) }
  }

  private fun clearSelectionIfDeleted(deletedId: String) {
    if (_uiState.value.selectedObjectId == deletedId) {
      _uiState.update { it.copy(selectedObjectId = null) }
    }
  }

  private fun updateAndPersistObjects(
    pageId: String,
    objects: PageObjects,
    recordHistory: Boolean = true,
    selectObjectId: String? = null,
  ) {
    _uiState.update {
      it.copy(
        pageObjects = objects,
        stripPageObjects = it.stripPageObjects + (pageId to objects),
        selectedObjectId = selectObjectId ?: it.selectedObjectId,
      )
    }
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

  private fun jumpOrigin(state: EditorUiState): JumpOrigin {
    val offset = stripOrigin(state)
    val local = VerticalStripLayout.pageCameraFor(state.camera, offset.y, lastViewportMetrics?.third ?: 1f, offset.x)
    return JumpOrigin(state.currentPageIndex, local)
  }

  private fun jumpCamera(state: EditorUiState, target: JumpOrigin): CanvasCamera {
    if (!isContinuousStrip(state)) return target.camera
    return target.camera.inStrip(metricsFor(state.pages, state.pageLayoutMode).getOrNull(target.pageIndex),
      lastViewportMetrics?.third ?: 1f)
  }

  fun jumpToBookmark(
    bookmark: ExcerptBookmark,
    viewportWidthPx: Float,
    viewportHeightPx: Float,
    density: Float,
  ) {
    val state = _uiState.value
    val origin = jumpOrigin(state)
    val nextStack = (state.jumpBackStack + origin).takeLast(12)
    val targetCamera = state.camera.centerOnWorldPoint(
      world = Offset(bookmark.worldX, bookmark.worldY) + stripOrigin(state, bookmark.pageIndex),
      viewportWidthPx = viewportWidthPx,
      viewportHeightPx = viewportHeightPx,
      density = density,
    )
    if (bookmark.pageIndex != state.currentPageIndex) {
      _uiState.update { it.copy(jumpBackStack = nextStack, jumpForwardStack = emptyList()) }
      selectPage(bookmark.pageIndex, targetCamera = targetCamera)
    } else {
      _uiState.update { it.copy(jumpBackStack = nextStack, jumpForwardStack = emptyList(), camera = targetCamera) }
    }
  }

  internal fun chooseJump(back:Boolean,steps:Int) {
    val state=_uiState.value
    val from=if(back)state.jumpBackStack else state.jumpForwardStack
    val other=if(back)state.jumpForwardStack else state.jumpBackStack
    if(steps !in 1..from.size)return
    val target=from[from.size-steps]
    val next=(other+jumpOrigin(state)+from.takeLast(steps-1).asReversed()).takeLast(12)
    val rest=from.dropLast(steps)
    _uiState.update { it.copy(jumpBackStack=if(back)rest else next,jumpForwardStack=if(back)next else rest) }
    selectPage(target.pageIndex,targetCamera=jumpCamera(state,target))
  }

  fun navigateBackFromJump() {
    val state = _uiState.value
    val target = state.jumpBackStack.lastOrNull() ?: return
    val remainingStack = state.jumpBackStack.dropLast(1)
    val currentOrigin = jumpOrigin(state)
    val nextFwd = (state.jumpForwardStack + currentOrigin).takeLast(12)
    if (target.pageIndex != state.currentPageIndex) {
      _uiState.update { it.copy(jumpBackStack = remainingStack, jumpForwardStack = nextFwd) }
      selectPage(target.pageIndex, targetCamera = jumpCamera(state, target))
    } else {
      _uiState.update {
        it.copy(
          jumpBackStack = remainingStack,
          jumpForwardStack = nextFwd,
          camera = jumpCamera(state, target),
        )
      }
    }
  }

  fun navigateForwardFromJump() {
    val state = _uiState.value
    val target = state.jumpForwardStack.lastOrNull() ?: return
    val remainingFwd = state.jumpForwardStack.dropLast(1)
    val currentOrigin = jumpOrigin(state)
    val nextBack = (state.jumpBackStack + currentOrigin).takeLast(12)
    if (target.pageIndex != state.currentPageIndex) {
      _uiState.update { it.copy(jumpBackStack = nextBack, jumpForwardStack = remainingFwd) }
      selectPage(target.pageIndex, targetCamera = jumpCamera(state, target))
    } else {
      _uiState.update {
        it.copy(
          jumpBackStack = nextBack,
          jumpForwardStack = remainingFwd,
          camera = jumpCamera(state, target),
        )
      }
    }
  }

  fun deleteBookmark(id: String) {
    _uiState.update { it.copy(bookmarks = it.bookmarks.filterNot { b -> b.id == id }) }
    persistDocument()
  }

  // --- Page Margins (Expansion & Trimming) ---

  val adjustingMargins=androidx.compose.runtime.mutableStateOf(false)
  internal fun applyMargins(indices:Set<Int>,margin:PageMargin){
    if(adjustingMargins.value)return
    val original=_uiState.value
    if(indices==setOf(original.currentPageIndex)){updatePageMargin(margin);return}
    adjustingMargins.value=true
    viewModelScope.launch {
      var count=0
      try {
        waitForPageWrites()
        for(index in indices){
          val page=original.pages.getOrNull(index)?:continue
          if(page.margin==margin){count++;continue}
          check(_uiState.value.pages.getOrNull(index)?.id==page.id)
          if(index==original.currentPageIndex){updatePageMargin(margin);count++;continue}
          val dx=margin.leftDp-page.margin.leftDp
          val dy=margin.topDp-page.margin.topDp
          val move=dx!=0f||dy!=0f
          val shifted=if(move)withContext(Dispatchers.IO){
            val layers=page.layers.associate { layer->
              layer.id to StrokeTransform.translateStrokes(repository.loadLayerStrokes(notebookId,page.id,layer.id),dx,dy)
            }
            val objects=StrokeTransform.translateObjects(repository.loadPageObjects(notebookId,page.id),dx,dy)
            layers to objects
          }else null
          val st=_uiState.value
          check(st.pages[index]==page && st.currentPage?.id==original.currentPage?.id)
          if(shifted!=null){
            shifted.first.forEach{(id,lines)->persistLayer(page.id,id,lines)}
            persistObjects(page.id,shifted.second)
          }
          _uiState.update{now->
            now.copy(pages=now.pages.toMutableList().apply{set(index,page.copy(margin=margin))},
              stripPageObjects=if(shifted!=null && page.id in now.stripPageObjects)now.stripPageObjects+(page.id to shifted.second) else now.stripPageObjects,
              stripLayerStrokes=if(shifted!=null && page.id in now.stripLayerStrokes)now.stripLayerStrokes+(page.id to shifted.first) else now.stripLayerStrokes,
              bookmarks=now.bookmarks.map{if(it.pageIndex==index)it.copy(worldX=it.worldX+dx,worldY=it.worldY+dy)else it})
          }
          persistDocument()
          if(move)waitForPageWrites()
          count++
        }
        reportStatus("余白を ${count} 枚に適用しました")
      }catch(c:kotlinx.coroutines.CancellationException){throw c}
      catch(_:Exception){reportStatus("余白を ${count} 枚に適用して停止しました。保存先を確認してください")}
      finally{adjustingMargins.value=false}
    }
  }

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
    _uiState.update { cur ->
      cur.copy(
        pages = updatedPages,
        layerStrokes = updatedStrokes,
        stripLayerStrokes = cur.stripLayerStrokes + (page.id to updatedStrokes),
        pageObjects = updatedObjects,
        stripPageObjects = cur.stripPageObjects + (page.id to updatedObjects),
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

    _uiState.update { cur ->
      cur.copy(
        pages = updatedPages,
        activeLayerId = newLayer.id,
        layerStrokes = updatedStrokes,
        stripLayerStrokes = cur.stripLayerStrokes + (page.id to updatedStrokes),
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
        stripLayerStrokes = it.stripLayerStrokes + (page.id to nextStrokes),
        canRestoreLayer = true,
      )
    }
    pushCurrentPageSnapshot()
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

  private var lastAddedAt = 0L
  fun addPage() {
    val now = android.os.SystemClock.elapsedRealtime()
    if (lastAddedAt > 0 && now-lastAddedAt in 0..350) return
    lastAddedAt = now
    insertPageAt(true)
  }

  fun setNextPaper(template: PaperTemplate?) {
    _uiState.update { it.copy(meta = it.meta?.copy(nextPaper = template),
      statusMessage = template?.let { t -> "次から「${t.displayName}」を使用" } ?: "現在の用紙を引き継ぎます") }
    persistDocument()
  }

  /**
   * Remaps `bookmarks`, `audioClips`, `mindMapNodes`, `jumpBackStack`, and `jumpForwardStack`
   * consistently whenever pages are inserted, deleted, or reordered (`R1-10`).
   */
  private fun remapPageIndicesInState(
    state: EditorUiState,
    oldToNew: Map<Int, Int?>,
  ): EditorUiState {
    val remappedBookmarks = state.bookmarks.mapNotNull { bm ->
      if (!bm.targetNotebookId.isNullOrBlank() && bm.targetNotebookId!=notebookId) return@mapNotNull bm
      val nextIdx = oldToNew[bm.pageIndex] ?: return@mapNotNull null
      bm.copy(pageIndex = nextIdx)
    }
    val remappedClips = state.audioClips.mapNotNull { clip ->
      val nextIdx = oldToNew[clip.pageIndex] ?: return@mapNotNull null
      clip.copy(pageIndex = nextIdx)
    }
    val remappedNodes = state.mindMapNodes.map { node ->
      val mapped = oldToNew[node.sourcePageIndex]
      if (mapped != null) node.copy(sourcePageIndex = mapped) else node.copy(sourcePageIndex = -1)
    }
    val remappedBack = state.jumpBackStack.mapNotNull { j ->
      oldToNew[j.pageIndex]?.let { j.copy(pageIndex = it) }
    }
    val remappedFwd = state.jumpForwardStack.mapNotNull { j ->
      oldToNew[j.pageIndex]?.let { j.copy(pageIndex = it) }
    }
    return state.copy(
      bookmarks = remappedBookmarks,
      audioClips = remappedClips,
      mindMapNodes = remappedNodes,
      jumpBackStack = remappedBack,
      jumpForwardStack = remappedFwd,
    )
  }

  /**
   * Adds or jumps to Page 0 Cover Page so users can hand-decorate the notebook cover (Spec Item 30).
   */
  fun coverFromPage(id:String?=null) {
    _uiState.update{it.copy(meta=it.meta?.copy(previewPageId=id?:it.currentPage?.id,coverStyle=com.mynote.app.data.CoverStyle.FIRST_PAGE_THUMBNAIL),
      statusMessage="このページを表紙にしました")}
    persistDocument()
  }
  fun useFirstPageCover() {
    _uiState.update { state -> state.copy(
      meta = state.meta?.copy(previewPageId=null,coverStyle = com.mynote.app.data.CoverStyle.FIRST_PAGE_THUMBNAIL),
      statusMessage = "表紙を1ページ目の自動プレビューに戻しました") }
    persistDocument()
  }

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
    val oldToNew = state.pages.indices.associateWith { it + 1 }
    val updatedPages = listOf(coverPage) + state.pages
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
    _uiState.update { cur ->
      val remapped = remapPageIndicesInState(cur, oldToNew)
      remapped.copy(
        pages = updatedPages,
        currentPageIndex = 0,
        camera = fitDisplayPage(coverPage) ?: CanvasCamera(),
        activeLayerId = layerId,
        layerStrokes = emptyStrokes,
        stripLayerStrokes = cur.stripLayerStrokes + (coverPage.id to emptyStrokes),
        pageObjects = emptyObjects,
        stripPageObjects = cur.stripPageObjects + (coverPage.id to emptyObjects),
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
    deletePages(setOf(state.pages[index].id))
  }

  fun deletePages(ids: Set<String>) {
    val state = _uiState.value
    val next = state.pages.filterNot { it.id in ids }
    if (next.isEmpty() || ids.isEmpty() || ids.size > 20 || next.size + ids.size != state.pages.size) return
    val removed = state.pages.mapIndexedNotNull { i, page ->
      if (page.id in ids) page.copy(removedFrom = i, removedAt = System.currentTimeMillis(),
        removedLinks = com.mynote.app.data.RemovedLinks(state.bookmarks.filter { it.pageIndex == i && (it.targetNotebookId.isNullOrBlank() || it.targetNotebookId==notebookId) },
          state.audioClips.filter { it.pageIndex == i }, state.mindMapNodes.filter { it.sourcePageIndex == i }.map { it.id })) else null
    }
    val positions = next.mapIndexed { i, page -> page.id to i }.toMap()
    val mapping = state.pages.indices.associateWith { positions[state.pages[it].id] }
    val nextIdx = mapping[state.currentPageIndex] ?: state.currentPageIndex.coerceAtMost(next.lastIndex)
    _uiState.update { cur ->
      remapPageIndicesInState(cur, mapping).copy(
        pages = next, deletedPages = (cur.deletedPages + removed).takeLast(20),
        statusMessage = "${removed.size}ページをゴミ箱に移しました",
      )
    }
    persistDocument()
    selectPage(nextIdx, forceReload = true)
  }

  fun restoreDeletedPage(pageId: String) = restoreDeletedPages(setOf(pageId))

  fun restoreDeletedPages(ids: Set<String>) {
    val state = _uiState.value
    val batch = state.deletedPages.filter { it.id in ids }
    if (batch.isEmpty() || batch.size != ids.size || state.pages.any { it.id in ids }) return
    val pages = com.mynote.app.data.restoreBatch(state.pages, batch).map { it.copy(removedLinks = null) }
    val positions = pages.mapIndexed { index, page -> page.id to index }.toMap()
    val mapping = state.pages.indices.associateWith { positions[state.pages[it].id] }
    _uiState.update { cur ->
      val remapped = remapPageIndicesInState(cur, mapping)
      val targets = batch.flatMap { p -> p.removedLinks?.nodes.orEmpty().map { it to positions.getValue(p.id) } }.toMap()
      remapped.copy(
        bookmarks = (remapped.bookmarks + batch.flatMap { p -> p.removedLinks?.bookmarks.orEmpty().map { it.copy(pageIndex = positions.getValue(p.id)) } }).distinctBy { it.id },
        audioClips = (remapped.audioClips + batch.flatMap { p -> p.removedLinks?.clips.orEmpty().map { it.copy(pageIndex = positions.getValue(p.id)) } }).distinctBy { it.id },
        mindMapNodes = remapped.mindMapNodes.map { node -> targets[node.id]?.let { node.copy(sourcePageIndex = it) } ?: node },
        pages = pages, deletedPages = cur.deletedPages.filterNot { it.id in ids },
        statusMessage = "${batch.size}ページを復元しました",
      )
    }
    persistDocument()
    selectPage(pages.indexOfFirst { it.id in ids }, forceReload = true)
  }

  private suspend fun waitForPageWrites() {
    val done=CompletableDeferred<Unit>()
    check(persistenceQueue.trySend { done.complete(Unit) }.isSuccess)
    done.await()
    repository.flushInk()
  }

  fun duplicatePages(ids: Set<String>) {
    val sources = _uiState.value.pages.filter { it.id in ids }
    if (sources.isEmpty()) return
    viewModelScope.launch {
      try {
        waitForPageWrites()
        val copies = sources.map { src ->
          val copy = src.copy(id = UUID.randomUUID().toString(), isCoverPage = false,
            layers = src.layers.map { it.copy(id = UUID.randomUUID().toString()) })
          repository.copyPageAssets(notebookId, src, copy)
          copy
        }
        val live = _uiState.value.pages
        val at = live.indexOfLast { it.id == sources.last().id } + 1
        if (at <= 0) return@launch
        val mapping = live.indices.associateWith { if (it >= at) it + copies.size else it }
        _uiState.update { cur -> remapPageIndicesInState(cur, mapping).copy(
          pages = live.toMutableList().apply { addAll(at, copies) }, statusMessage = "${copies.size}ページを複製しました") }
        persistDocument()
        selectPage(at, forceReload = true)
      } catch (cancel: kotlinx.coroutines.CancellationException) { throw cancel }
      catch (_: Exception) { reportStatus("複製できません。空き容量をご確認ください") }
    }
  }

  fun duplicatePage(index: Int) {
    val state = _uiState.value
    val src = state.pages.getOrNull(index) ?: return
    val newLayers = src.layers.map { l ->
      LayerMeta(name = l.name, isVisible = l.isVisible, opacity = l.opacity, isLocked = l.isLocked)
    }
    val copyPage = src.copy(id = UUID.randomUUID().toString(), layers = newLayers)
    viewModelScope.launch {
      try {
        waitForPageWrites()
        repository.copyPageAssets(notebookId, src, copyPage)
      } catch(cancel:kotlinx.coroutines.CancellationException) {throw cancel}
        catch(_:Exception){reportStatus("ページを複製できません。原本は変更していません");return@launch}
      val live = _uiState.value.pages
      val anchor = live.indexOfFirst { it.id == src.id }
      if (anchor < 0) return@launch
      val inserted = live.toMutableList().apply { add(anchor + 1, copyPage) }
      val mapping = live.indices.associateWith { if (it > anchor) it + 1 else it }
      _uiState.update { remapPageIndicesInState(it, mapping).copy(pages = inserted, statusMessage = "ページを複製しました") }
      persistDocument()
      selectPage(anchor + 1, forceReload = true)
    }
  }

  fun movePages(ids: Set<String>, destination: Int) {
    val state = _uiState.value
    val moved = movedPages(state.pages, ids, destination)
    if (moved == state.pages) return
    val newIndex = moved.mapIndexed { i, page -> page.id to i }.toMap()
    val oldToNew = state.pages.indices.associateWith { newIndex.getValue(state.pages[it].id) }
    val newCurIdx = oldToNew[state.currentPageIndex] ?: return
    val shift = if (isContinuousStrip(state)) {
      val before = stripOrigin(state)
      val after = metricsFor(moved, state.pageLayoutMode)[newCurIdx].origin
      (before - after) * (state.camera.zoom * (lastViewportMetrics?.third ?: 1f))
    } else Offset.Zero
    _uiState.update { cur ->
      remapPageIndicesInState(cur, oldToNew).copy(
        pages = moved, currentPageIndex = newCurIdx,
        camera = cur.camera.copy(panX = cur.camera.panX + shift.x, panY = cur.camera.panY + shift.y),
        foldComparePageIndex = cur.foldComparePageIndex?.let { oldToNew[it] },
        statusMessage = "${ids.size}ページを移動しました",
      )
    }
    persistDocument()
  }

  private fun cameraForPage(camera: CanvasCamera, metric: PageStripMetric, density: Float): CanvasCamera {
    val scale = camera.zoom * density
    val viewport = lastViewportMetrics
    return if (metric.horizontal) {
      val inset = viewport?.let { (it.first - metric.widthDp * scale) / 2f } ?: 48f * density
      camera.copy(panX = inset.coerceAtLeast(0f) - metric.leftXDp * scale)
    } else camera.copy(panY = 48f * density - metric.topYDp * scale)
  }

  fun selectDisplayPage(index: Int) {
    val state = _uiState.value
    if (index !in state.pages.indices) return
    if (state.joined) return selectPage(bookStart(index, state.meta?.coverAlone == true))
    val step = if (state.foldComparePageIndex == null) state.pageLayoutMode.pageStep else 1
    selectPage(index - index % step)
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
    if (state.joined && index != bookStart(index, meta.coverAlone) && !forceReload && preferredActiveLayerId == null) {
      selectPage(bookStart(index, meta.coverAlone), targetCamera)
      return
    }
    val isStrip = isContinuousStrip(state) && !state.joined
    val metrics = if (isStrip) metricsFor(state.pages, state.pageLayoutMode) else emptyList()
    val density = lastViewportMetrics?.third ?: 2.5f
    val computedTargetCamera = when {
      targetCamera != null -> targetCamera
      isStrip -> cameraForPage(state.camera, metrics[index], density)
      state.pageLayoutMode == PageLayoutMode.SINGLE && meta.mode in listOf(NotebookMode.PAGED,NotebookMode.DOCUMENT) && index != state.currentPageIndex -> fitDisplayPage(state.pages[index])
      else -> null
    }
    if (!forceReload && index == state.currentPageIndex) {
      pageLoadJob?.cancel()
      if (computedTargetCamera != null) {
        _uiState.update { it.copy(camera = computedTargetCamera) }
        updateVerticalViewportIfKnown()
      }
      return
    }
    val targetPage = state.pages[index]
    if (state.pageLayoutMode == PageLayoutMode.TWO_PAGE_SPREAD) stripLoadJob?.cancel()
    pageLoadJob?.cancel()
    pageLoadJob = launchPageRead {
      val drained = CompletableDeferred<Unit>()
      if (!persistenceQueue.trySend { drained.complete(Unit) }.isSuccess) {
        drained.complete(Unit)
      }
      drained.await()

      val loadedStrokes = loadPageStrokes(targetPage)
      val loadedObjects = repository.loadPageObjects(notebookId, targetPage.id)
      val pdfBmp = loadPdfBitmapIfNeeded(meta, targetPage, loadedObjects)
      val spreadNextPage = if (state.pageLayoutMode == PageLayoutMode.TWO_PAGE_SPREAD &&
        !(state.joined && index == 0 && meta.coverAlone)) {
        state.pages.getOrNull(index + 1)
      } else null
      val spreadNextBmp = spreadNextPage?.let { loadPdfBitmapIfNeeded(meta, it) }
      val spreadNextContent = spreadNextPage?.let { loadPageContentPair(it) }
      val resolvedLayerId = preferredActiveLayerId
        ?.takeIf { id -> targetPage.layers.any { it.id == id } }
        ?: targetPage.layers.firstOrNull()?.id.orEmpty()
      val visRange = if (isStrip) {
        (index - 1).coerceAtLeast(0)..(index + 1).coerceAtMost(state.pages.lastIndex)
      } else {
        state.visibleStripRange
      }
      stripLoadJob?.cancel()
      val keep = displayPageIds(state.pages, index, state.pageLayoutMode, visRange)
      _uiState.update { cur ->
        val extraStrokes = if (spreadNextPage != null && spreadNextContent != null) {
          mapOf(spreadNextPage.id to spreadNextContent.first)
        } else emptyMap()
        val extraObjs = if (spreadNextPage != null && spreadNextContent != null) {
          mapOf(spreadNextPage.id to spreadNextContent.second)
        } else emptyMap()
        cur.copy(
          currentPageIndex = index,
          selectedObjectId = null,
          activeLayerId = resolvedLayerId,
          layerStrokes = loadedStrokes,
          stripLayerStrokes = cur.stripLayerStrokes.filterKeys { it in keep } + (targetPage.id to loadedStrokes) + extraStrokes,
          pageObjects = loadedObjects,
          stripPageObjects = cur.stripPageObjects.filterKeys { it in keep } + (targetPage.id to loadedObjects) + extraObjs,
          pdfBitmap = pdfBmp,
          stripPdfBitmaps = cur.stripPdfBitmaps.filterKeys { it in keep && it != targetPage.id } +
            listOfNotNull(pdfBmp?.let { targetPage.id to it }, spreadNextBmp?.let { requireNotNull(spreadNextPage).id to it }),
          visibleStripRange = visRange,
          spreadNextPageId = spreadNextPage?.id,
          spreadNextPdfBitmap = spreadNextBmp,
          camera = computedTargetCamera ?: cur.camera,
        )
      }
      clearLassoSelection()
      resetPageHistory(targetPage, resolvedLayerId, loadedStrokes, loadedObjects)
      refreshHyperlinksForPage(meta, targetPage)
      prefetchAdjacentPdfPages(meta, state.pages, index)
      if (isStrip) {
        loadStripRangeAsync(meta, state.pages, visRange)
        updateVerticalViewportIfKnown()
      } else if (_uiState.value.pageLayoutMode == PageLayoutMode.FOUR_PAGE_GRID) {
        val gridStart = (index / 4) * 4
        val gridEnd = (gridStart + 3).coerceAtMost(state.pages.lastIndex)
        if (gridStart <= gridEnd) {
          loadStripRangeAsync(meta, state.pages, gridStart..gridEnd)
        }
      }
    }
  }

  // --- Pomodoro Focus Timer & Stopwatch (Spec Item 6 + Heatmap Tracking) ---

  fun toggleTimerVisible() {
    _uiState.update { it.copy(pomodoro = it.pomodoro.copy(isVisible = !it.pomodoro.isVisible)) }
  }

  fun toggleTimerStopwatchMode() {
    timerJob?.cancel()
    ambientSoundEngine.stop()
    _uiState.update {
      it.copy(
        pomodoro = it.pomodoro.copy(
          isRunning = false,
          onBreak=false,
          isStopwatchMode = !it.pomodoro.isStopwatchMode,
        ),
      )
    }
  }

  fun toggleTimerRunning() {
    val running = !_uiState.value.pomodoro.isRunning
    _uiState.update { it.copy(pomodoro = it.pomodoro.copy(isRunning = running)) }
    ambientSoundEngine.setMode(_uiState.value.settings.ambientSoundMode, active = running && !_uiState.value.pomodoro.onBreak)
    if (running) {
      timerJob?.cancel()
      var secondsTicked = 0
      timerJob = viewModelScope.launch {
        while (isActive && _uiState.value.pomodoro.isRunning) {
          delay(1000L)
          if(!_uiState.value.pomodoro.isStopwatchMode && _uiState.value.pomodoro.remainingSeconds==1) {
            ambientSoundEngine.stop()
            val app=getApplication<Application>()
            val timer=_uiState.value.pomodoro
            if(timer.onBreak) {
              app.notifyStudyEnd("休憩が終わりました")
              reportStatus("休憩が終わりました")
              resetTimer(timer.presetMinutes)
              return@launch
            }
            val rest=app.timerPrefs().getBoolean("rest",false) && timer.presetMinutes>5
            val message=if(rest) "集中終了。5分休憩します" else "タイマーが終了しました"
            app.notifyStudyEnd(message)
            reportStatus(message)
            if(rest) {
              _uiState.update {it.copy(pomodoro=it.pomodoro.copy(remainingSeconds=300,onBreak=true))}
              continue
            }
          }
          if(_uiState.value.pomodoro.onBreak) {
            _uiState.update {it.copy(pomodoro=it.pomodoro.copy(remainingSeconds=it.pomodoro.remainingSeconds-1))}
            continue
          }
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
    ambientSoundEngine.stop()
    val safeMin = minutes.coerceIn(1, 120)
    _uiState.update {
      it.copy(
        pomodoro = it.pomodoro.copy(
          isRunning = false,
          presetMinutes = safeMin,onBreak=false,
          remainingSeconds = safeMin * 60,
          overtimeSeconds = 0,
          elapsedStopwatchSeconds = 0,
        ),
      )
    }
  }

  // --- Audio Recording & Audio-to-Ink Sync ---

  fun pauseRecording() {
    if(!audioSyncManager.pauseRecording()) reportStatus("録音を一時停止・再開できません。録音状態を確認してください")
  }
  fun toggleAudioRecording() {
    val state = _uiState.value
    if (state.audioState.isRecording) {
      val finished = audioSyncManager.stopRecording()
      if (finished == null) {
        _uiState.update { it.copy(statusMessage = state.audioState.stopReason.orEmpty()+"　録音が短すぎるか保存を確認できませんでした") }
        return
      }
      val ownerNbId = finished.notebookId ?: notebookId
      if (ownerNbId != notebookId) {
        viewModelScope.launch(Dispatchers.IO) {
          val targetDoc = repository.loadNotebookDocument(ownerNbId)
          if (targetDoc != null) {
            val clip = AudioClipMeta(
              title = "録音 ${targetDoc.audioClips.size + 1} (P.${finished.pageIndex + 1})",
              fileName = finished.file.name,
              pageIndex = finished.pageIndex,
              startedAtMs = finished.startedAtMs,
              durationMs = finished.durationMs,
              bookmarks = finished.bookmarks, pauses=finished.pauses, peaks=finished.peaks,
            )
            repository.saveEditorSnapshot(targetDoc,
              targetDoc.copy(audioClips = targetDoc.audioClips + clip),
            )
          }
          val recMins = (finished.durationMs / 60_000L).toInt().coerceAtLeast(1)
          repository.recordStudyActivity(recordingMinutesDelta = recMins)
        }
        _uiState.update {
          it.copy(statusMessage = "別タブで開始した録音を元のノートへ保存しました")
        }
        return
      }
      val clip = AudioClipMeta(
        title = "録音 ${state.audioClips.size + 1} (P.${finished.pageIndex + 1})",
        fileName = finished.file.name,
        pageIndex = finished.pageIndex,
        startedAtMs = finished.startedAtMs,
        durationMs = finished.durationMs,
        bookmarks = finished.bookmarks, pauses=finished.pauses, peaks=finished.peaks,
      )
      _uiState.update {
        it.copy(
          audioClips = it.audioClips + clip,
          statusMessage = (state.audioState.stopReason?.plus("。") ?: "")+"録音を「${state.meta?.title.orEmpty()}」の${clip.pageIndex + 1}ページに保存しました",
        )
      }
      val recMins = (finished.durationMs / 60_000L).toInt().coerceAtLeast(1)
      persistenceQueue.trySend { repository.recordStudyActivity(recordingMinutesDelta = recMins) }
      persistDocument()
    } else {
      val fileName = "rec_${System.currentTimeMillis()}.m4a"
      val file = repository.getAudioFile(notebookId, fileName)
      try {
        audioSyncManager.startRecording(file, notebookId = notebookId, pageIndex = state.currentPageIndex)
      } catch (e: Exception) {
        _uiState.update { it.copy(statusMessage = "録音開始エラー: ${e.message}") }
      }
    }
  }

  fun setAudioPlaybackSpeed(speed: Float) {
    audioSyncManager.setPlaybackSpeed(speed)
  }

  fun skipAudioByMs(deltaMs: Long) {
    audioSyncManager.skipByMs(deltaMs)
  }

  fun toggleAudioSilenceSkip() {
    audioSyncManager.setSilenceSkipEnabled(!_uiState.value.audioState.silenceSkipEnabled)
  }

  fun toggleAudioNoiseSuppression() {
    audioSyncManager.setNoiseSuppressionEnabled(!_uiState.value.audioState.noiseSuppressionEnabled)
  }

  fun addAudioRecordingBookmark(label: String = "") {
    val bm = audioSyncManager.addRecordingBookmark(label) ?: return
    _uiState.update { it.copy(statusMessage = "録音栞を追加: ${bm.label}") }
  }

  fun exportAllAudioZip(outputStream: OutputStream) {
    viewModelScope.launch {
      withContext(Dispatchers.IO) {
        repository.exportAllAudioToZip(notebookId, outputStream)
      }
      _uiState.update { it.copy(statusMessage = "録音データを ZIP で書き出しました") }
    }
  }

  /**
   * Imports external MP3 / M4A / WAV audio files into this notebook for playback & Gemini AI
   * transcription (Spec Item 6).
   */
  fun importAudioFile(context: Context, uri: Uri) {
    val state = _uiState.value
    viewModelScope.launch {
      val origName = withContext(Dispatchers.IO) { runCatching { resolveUriFileName(context, uri) }.getOrDefault("音声") }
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
        } catch (e: Exception) {
          android.util.Log.w("EditorViewModel", "Failed to import audio file", e)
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
          statusMessage = "${clip.pageIndex + 1}ページに「${clip.title}」を追加（${durationMs / 1000}秒）",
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
      it.soundPosition(strokeTimestampMs)!=null
    } ?: state.audioClips.firstOrNull {
      it.soundPosition(strokeTimestampMs)!=null
    } ?: return

    val offsetMs = ((matchingClip.soundPosition(strokeTimestampMs) ?: return)-2000L).coerceAtLeast(0L)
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

  // --- Kanaria v1.0 Offline ASR & Gemini Study Integration ---

  fun downloadKanariaModel() {
    KanariaModelManager.startDownload(getApplication())
    _uiState.update { it.copy(statusMessage = "Kanaria v1.0 音声認識モデルをダウンロードしています…") }
  }

  fun cancelKanariaDownload() {
    KanariaModelManager.cancelDownload(getApplication())
    _uiState.update { it.copy(statusMessage = "モデルダウンロードをキャンセルしました") }
  }

  fun transcribeAndSummarizeClip(clip: AudioClipMeta) {
    val audioFile = repository.getAudioFile(notebookId, clip.fileName)
    if (!KanariaModelManager.isInstalled(getApplication())) {
      _uiState.update {
        it.copy(
          aiResponseText = "オフライン文字起こしモデル（Kanaria v1.0・約274MB）が未ダウンロードです。上のボタンまたは設定画面からダウンロードしてください。",
          statusMessage = "Kanaria v1.0 モデルをダウンロードしてください",
        )
      }
      return
    }
    transcribeAudioJob?.cancel()
    transcribeAudioJob = viewModelScope.launch {
      _uiState.update {
        it.copy(
          isTranscribingAudio = true,
          transcribingClipId = clip.id,
          transcribeProgress = 0f,
          aiResponseText = null,
        )
      }
      val result = KanariaOfflineTranscriber.transcribeAudioFile(
        context = getApplication(),
        audioFile = audioFile,
        useBeamSearch = true,
        onProgress = { progress, partial ->
          _uiState.update { st ->
            st.copy(
              transcribeProgress = progress,
              aiResponseText = if (partial.isNotBlank()) partial else st.aiResponseText,
            )
          }
        },
      )
      result.onSuccess { res ->
        val finalTranscript = res.timestampedText.ifBlank { res.plainText }
        _uiState.update { st ->
          val updatedClips = st.audioClips.map {
            if (it.id == clip.id) it.copy(transcript = finalTranscript) else it
          }
          st.copy(
            isTranscribingAudio = false,
            transcribingClipId = null,
            transcribeProgress = 1f,
            audioClips = updatedClips,
            aiResponseText = if (finalTranscript.isNotBlank()) {
              "【オフライン文字起こし (Kanaria v1.0)】\n$finalTranscript"
            } else {
              "音声から発話が検出されませんでした。"
            },
            statusMessage = "オフライン文字起こしが完了しました（${res.segments.size}区間・${res.elapsedMs / 1000.0}秒）",
          )
        }
        persistDocument()
      }.onFailure { err ->
        _uiState.update {
          it.copy(
            isTranscribingAudio = false,
            transcribingClipId = null,
            transcribeProgress = 0f,
            aiResponseText = "オフライン文字起こしエラー: ${err.message}",
          )
        }
      }
    }
  }

  fun summarizeClipTranscriptWithGemini(clip: AudioClipMeta) {
    val transcript = clip.transcript.trim()
    if (transcript.isEmpty()) {
      _uiState.update { it.copy(statusMessage = "先に「オフライン文字起こし」を実行してください") }
      return
    }
    val settings = _uiState.value.settings
    viewModelScope.launch {
      _uiState.update { it.copy(summarizing=true, aiBusy = true, aiResponseText = null) }
      GeminiApiClient.generateText(
        apiKey = settings.geminiApiKey,
        model = settings.geminiModel,
        prompt = "次の講義・音声の文字起こしを重要ポイント3〜6項目で簡潔に要約し、キーワードを解説してください:\n$transcript",
      ).onSuccess { summary ->
        _uiState.update { st ->
          val updatedClips = st.audioClips.map {
            if (it.id == clip.id) it.copy(aiSummary = summary) else it
          }
          st.copy(
            summarizing=false, aiBusy = false,
            audioClips = updatedClips,
            aiResponseText = "【AI要約】\n$summary\n\n【文字起こし】\n$transcript",
            statusMessage = "文字起こしから AI 要約を生成しました",
          )
        }
        persistDocument()
      }.onFailure { err ->
        _uiState.update { it.copy(summarizing=false, aiBusy = false, aiResponseText = "エラー: ${err.message}") }
      }
    }
  }

  fun generateQuizFromTranscript(transcript: String, title: String = "講義音声") {
    val clean = transcript.trim()
    if (clean.isEmpty()) {
      _uiState.update { it.copy(statusMessage = "文字起こしテキストが空です") }
      return
    }
    val settings = _uiState.value.settings
    viewModelScope.launch {
      _uiState.update { it.copy(aiBusy = true, isSummarizingSpeech = true) }
      GeminiApiClient.generateText(
        apiKey = settings.geminiApiKey,
        model = settings.geminiModel,
        prompt = "次の文字起こし内容の理解度を確認するための復習問題（一問一答または4択）を5問作成し、最後に簡潔な解答・解説を付けてください:\n$clean",
      ).onSuccess { quizText ->
        addStickyNote("AI復習問題: $title", quizText, Offset(340f, 280f))
        _uiState.update {
          it.copy(
            aiBusy = false,
            isSummarizingSpeech = false,
            aiResponseText = "【AI復習問題 ($title)】\n$quizText",
            statusMessage = "文字起こしからAI復習問題を付箋に作成しました",
          )
        }
      }.onFailure { err ->
        _uiState.update {
          it.copy(
            aiBusy = false,
            isSummarizingSpeech = false,
            statusMessage = err.message ?: "問題生成に失敗しました",
            aiResponseText = "エラー: ${err.message}",
          )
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

  private var noteSearchJob: Job? = null

  fun searchInNotebook(query: String) {
    noteSearchJob?.cancel()
    val clean = query.trim()
    _uiState.update { it.copy(searchResults = emptyList(), noteSearchPending = clean.isNotEmpty(), noteSearchFailed = false) }
    if (clean.isEmpty()) return
    noteSearchJob = viewModelScope.launch {
      kotlinx.coroutines.delay(180)
      val state = _uiState.value
      try {
        val hits = withContext(Dispatchers.IO) {
          val out = mutableListOf<InNoteSearchHit>()
          fun match(index: Int, source: String, text: String, fields: List<String> = listOf(text), target: String? = null) {
            val snippet = matchingExcerpt(text, clean) ?: return
            out.add(InNoteSearchHit(index, source, snippet, source in listOf("テキスト","付箋","表") && fields.any { it.contains(clean, true) },
              fields.any { it.contains(clean) }, target))
          }
          state.pages.forEachIndexed { idx, p ->
            ensureActive()
            val objs = if (idx == state.currentPageIndex) state.pageObjects
              else state.stripPageObjects[p.id] ?: repository.loadPageObjects(notebookId, p.id)
            objs.textBoxes.forEach { match(idx, "テキスト", it.text, target = "${p.id}:text:${it.id}") }
            objs.stickyNotes.forEach { match(idx, "付箋", it.title + " " + it.body, listOf(it.title, it.body), "${p.id}:sticky:${it.id}") }
            objs.tables.forEach { table ->
              table.cells.forEachIndexed { i, value -> match(idx, "表", value, target = "${p.id}:table:${table.id}:$i") }
            }
            objs.pdfHighlights.forEach { match(idx, "PDFのハイライト", it.extractedText) }
            objs.comments.forEach { thread ->
              match(idx, "コメント", thread.body)
              thread.replies.forEach { match(idx,"返信",it.text) }
            }
            objs.replacements.forEach { match(idx,"PDFの変更",it.newText) }
            match(idx, "手書き", p.recognizedHandwritingText)
          }
          if (state.pages.isNotEmpty()) state.audioClips.forEach { clip ->
            match(clip.pageIndex.coerceIn(0, state.pages.lastIndex), "録音・${clip.title}", clip.transcript)
          }
          out
        }
        _uiState.update { it.copy(searchResults = hits, noteSearchPending = false) }
      } catch (cancelled: kotlinx.coroutines.CancellationException) {
        throw cancelled
      } catch (_: Exception) {
        ensureActive()
        _uiState.update { it.copy(noteSearchPending = false, noteSearchFailed = true) }
      }
    }
  }

  fun replaceInNotebook(findText: String, replaceText: String, ignoreCase: Boolean = true) {
    replaceTargets(findText, replaceText, ignoreCase, null)
  }

  fun replaceTargets(findText: String, replaceText: String, ignoreCase: Boolean, targets: Set<String>?) {
    if (targets?.isEmpty() == true) return
    if (findText.isEmpty()) return
    val state = _uiState.value
    viewModelScope.launch {
      var replacedCount = 0
      var currentPageUpdated = false
      state.pages.forEachIndexed { idx, p ->
        val objs = if (idx == state.currentPageIndex) state.pageObjects else repository.loadPageObjects(notebookId, p.id)
        var pageChanged = false
        val newTextBoxes = objs.textBoxes.map { tb ->
          if ((targets == null || "${p.id}:text:${tb.id}" in targets) && tb.text.contains(findText, ignoreCase = ignoreCase)) {
            pageChanged = true
            replacedCount++
            tb.copy(text = tb.text.replace(findText, replaceText, ignoreCase = ignoreCase))
          } else tb
        }
        val newStickies = objs.stickyNotes.map { sn ->
          if ((targets == null || "${p.id}:sticky:${sn.id}" in targets) &&
              (sn.title.contains(findText, ignoreCase = ignoreCase) || sn.body.contains(findText, ignoreCase = ignoreCase))) {
            pageChanged = true
            replacedCount++
            sn.copy(
              title = sn.title.replace(findText, replaceText, ignoreCase = ignoreCase),
              body = sn.body.replace(findText, replaceText, ignoreCase = ignoreCase),
            )
          } else sn
        }
        val newTables = objs.tables.map { tbl ->
          val newCells = tbl.cells.mapIndexed { i, c ->
            if ((targets == null || "${p.id}:table:${tbl.id}:$i" in targets) && c.contains(findText, ignoreCase = ignoreCase)) {
              pageChanged = true
              replacedCount++
              c.replace(findText, replaceText, ignoreCase = ignoreCase)
            } else c
          }
          tbl.copy(cells = newCells)
        }
        if (pageChanged) {
          val updated = objs.copy(textBoxes = newTextBoxes, stickyNotes = newStickies, tables = newTables)
          if (idx == state.currentPageIndex) {
            currentPageUpdated = true
            _uiState.update { cur ->
              cur.copy(
                pageObjects = updated,
                stripPageObjects = cur.stripPageObjects + (p.id to updated),
              )
            }
          } else {
            _uiState.update { cur -> cur.copy(stripPageObjects = cur.stripPageObjects + (p.id to updated)) }
          }
          persistenceQueue.trySend { repository.savePageObjects(notebookId, p.id, updated) }
        }
      }
      if (currentPageUpdated) {
        pushCurrentPageSnapshot()
      }
      _uiState.update { it.copy(statusMessage = if (replacedCount == 0) "置換できるテキストはありませんでした" else "${replacedCount}件のテキストを変更しました") }
    }
  }

  fun replacePdfImage(context:Context,page:PageMeta,name:String,uri:Uri){
    viewModelScope.launch {
      val tmp=File.createTempFile("imageCopy_",".pdf",context.cacheDir)
      try{
        val bmp=withContext(Dispatchers.IO){checkNotNull(com.mynote.app.ui.home.previewPhoto(context,uri,3200))}
        try{com.mynote.app.data.replaceImageCopy(repository.originalPdf(notebookId,page),checkNotNull(page.pdfPageIndex),name,bmp,tmp)}
        finally{bmp.recycle()}
        if(_uiState.value.currentPage?.leafKey!=page.leafKey){reportStatus("ページが変わったため中止しました");return@launch}
        insertExternalPdfAtCurrent(context,Uri.fromFile(tmp),tmp)
      }catch(c:kotlinx.coroutines.CancellationException){tmp.delete();throw c}
      catch(_:Exception){tmp.delete();reportStatus("差し替えできません。原稿を保持しました")}
      catch(_:OutOfMemoryError){tmp.delete();reportStatus("画像を小さくして再試行してください")}
    }
  }
  fun insertExternalPdfAtCurrent(context: Context, uri: Uri,cleanup:File?=null) {
    val anchor=_uiState.value.currentPage?.id ?: return
    viewModelScope.launch {
      val dest=repository.getPdfSourceFile(notebookId,"ext_${UUID.randomUUID()}.pdf")
      val newPages=try { importPdfPages(context,uri,dest) }
        catch(e:kotlinx.coroutines.CancellationException){throw e}
        catch(_:Exception){reportStatus("PDFを開けません。原稿は変更していません");return@launch}
        finally{cleanup?.delete()}
      val latest = _uiState.value
      val insertPos=latest.pages.indexOfFirst { it.id==anchor } + 1
      if(insertPos==0) { reportStatus("挿入先が削除されました");return@launch }
      val oldToNew = latest.pages.indices.associateWith { oldIdx ->
        if (oldIdx < insertPos) oldIdx else oldIdx + newPages.size
      }
      val combined = latest.pages.toMutableList().apply { addAll(insertPos, newPages) }
      _uiState.update { cur ->
        val remapped = remapPageIndicesInState(cur, oldToNew)
        remapped.copy(
          pages = combined,
          statusMessage = "別PDF (${newPages.size}ページ) をP.${insertPos + 1}へ差し込みました",
        )
      }
      persistDocument()
      selectPage(insertPos, forceReload = true)
    }
  }

  fun insertExternalImageAtCurrent(context: Context, uri: Uri) {
    val state = _uiState.value
    val anchor=state.currentPage?.id ?: return
    viewModelScope.launch {
      val origName = resolveUriFileName(context, uri)
      val ext = File(origName).extension.ifBlank { "jpg" }
      val savedName = "img_${UUID.randomUUID()}.$ext"
      val destFile = repository.resolveMediaFile(notebookId, savedName)
      val imgDims = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        context.contentResolver.openInputStream(uri)?.use { inp ->
          destFile.outputStream().use { out -> inp.copyTo(out) }
        }
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(destFile.absolutePath, opts)
        opts.outWidth to opts.outHeight
      }
      if (!destFile.exists() || destFile.length() == 0L) {
        _uiState.update { it.copy(statusMessage = "画像を読み込めませんでした") }
        return@launch
      }
      val pageW = PageMeta.DEFAULT_PAGE_WIDTH_DP
      val pageH = PageMeta.DEFAULT_PAGE_HEIGHT_DP
      val maxW = pageW - 48f
      val maxH = pageH - 48f
      val natW = imgDims.first.coerceAtLeast(1).toFloat()
      val natH = imgDims.second.coerceAtLeast(1).toFloat()
      val scaleFactor = minOf(maxW / natW, maxH / natH)
      val fitW = (natW * scaleFactor).coerceIn(120f, maxW)
      val fitH = (natH * scaleFactor).coerceIn(120f, maxH)
      val newPage = PageMeta(widthDp = pageW, heightDp = pageH, templateOverride = PaperTemplate.BLANK)
      val newObjs = PageObjects(
        images = listOf(
          ImageItem(
            fileName = savedName,
            x = ((pageW - fitW) * 0.5f).coerceAtLeast(16f),
            y = 32f,
            widthDp = fitW,
            heightDp = fitH,
            caption = origName,
          ),
        ),
      )
      val latest = _uiState.value
      val insertPos=latest.pages.indexOfFirst { it.id==anchor }+1
      if(insertPos==0) return@launch
      val oldToNew = latest.pages.indices.associateWith { oldIdx ->
        if (oldIdx < insertPos) oldIdx else oldIdx + 1
      }
      val combined = latest.pages.toMutableList().apply { add(insertPos, newPage) }
      _uiState.update { cur ->
        val remapped = remapPageIndicesInState(cur, oldToNew)
        remapped.copy(
          pages = combined,
          stripPageObjects = remapped.stripPageObjects + (newPage.id to newObjs),
          statusMessage = "画像をP.${insertPos + 1}として差し込みました",
        )
      }
      persistenceQueue.trySend { repository.savePageObjects(notebookId, newPage.id, newObjs) }
      persistDocument()
      selectPage(insertPos, forceReload = true)
    }
  }

  fun insertCapturedBitmap(bitmap: Bitmap, centerWorld: Offset,source:String="Webクリップ",recipe:String?=null,replaceId:String?=null) {
    val pageId = _uiState.value.currentPage?.id ?: return
    val aspect = (bitmap.height.toFloat() / bitmap.width.coerceAtLeast(1)).coerceIn(0.3f, 2.5f)
    val copyBmp = bitmap.copy(Bitmap.Config.ARGB_8888, false) ?: return reportStatus("画像をコピーできませんでした")
    viewModelScope.launch {
      val fileName = "clip_${UUID.randomUUID()}.png"
      try {
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
          val file = repository.resolveMediaFile(notebookId, fileName)
          file.outputStream().use { out ->
            if (!copyBmp.compress(Bitmap.CompressFormat.PNG, 92, out)) throw java.io.IOException()
          }
        }
      } catch (_: java.io.IOException) {
        reportStatus("画像を保存できません。空き容量を確認してください")
        return@launch
      } finally {
        copyBmp.recycle()
      }
      val w = 320f
      val h = (w * aspect).coerceIn(100f, 640f)
      val img = ImageItem(
        fileName = fileName,
        x = (centerWorld.x - w * 0.5f).coerceAtLeast(24f),
        y = (centerWorld.y - h * 0.5f).coerceAtLeast(24f),
        widthDp = w,
        heightDp = h,
        caption = source, graphRecipe=recipe,
      )
      val latest = _uiState.value
      if (latest.currentPage?.id != pageId) {
        reportStatus("ページが変わったため貼り付けを中止しました")
        return@launch
      }
      val next = latest.pageObjects.copy(images = if(replaceId==null) latest.pageObjects.images + img else
        latest.pageObjects.images.map { if(it.id==replaceId) it.copy(fileName=fileName,caption=source,graphRecipe=recipe) else it })
      updateAndPersistObjects(pageId, next, selectObjectId = replaceId ?: img.id)
      _uiState.update { it.copy(statusMessage = "画面キャプチャをページへ貼り付けました") }
    }
  }

  fun clearWebSearchQuery() {
    _uiState.update { it.copy(webSearchInitialQuery = null) }
  }

  fun openWebSearch(query: String) {
    _uiState.update { it.closeAllSidePanels().copy(webSearchInitialQuery = query.ifBlank { _uiState.value.meta?.title ?: "" }) }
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

  internal val movieState=kotlinx.coroutines.flow.MutableStateFlow(MovieOutput())
  private var encoding:kotlinx.coroutines.Job?=null
  private var stagedMovie:File?=null

  internal fun prepareMovie(range:MovieRange,format:String,name:String) {
    if(movieState.value.phase!=MoviePhase.IDLE) return
    val state=_uiState.value
    val page=state.currentPage ?: return
    val strokes=range.select(state) ?: return reportStatus("範囲を選び直してください")
    val background=(page.backgroundColorHex ?: state.meta?.paperBackgroundColorHex ?: 0xFFFFFEFBL).toInt()
    encoding=viewModelScope.launch {
      movieState.value=MovieOutput(MoviePhase.ENCODING,format,name)
      try {
        val tmp=File.createTempFile("timelapse-","."+format,getApplication<Application>().cacheDir)
        stagedMovie=tmp
        if(format=="gif") tmp.outputStream().use { output ->
          TimelapseExporter.exportGif(page.totalWidthDp,page.totalHeightDp,strokes,output,backgroundColorInt=background,speed=range.speed).getOrThrow()
        } else TimelapseExporter.exportMp4(page.totalWidthDp,page.totalHeightDp,strokes,tmp.absolutePath,backgroundColorInt=background,speed=range.speed).getOrThrow()
        kotlinx.coroutines.yield()
        check(tmp.length()>0)
        movieState.value=movieState.value.copy(phase=MoviePhase.READY)
      } catch(e:Exception) {
        forgetMovie()
        reportStatus(if(e is kotlinx.coroutines.CancellationException) "書き出しを中止しました" else "動画を作成できません。範囲と空き容量をご確認ください")
      }
    }
  }

  internal fun forgetMovie() {
    stagedMovie?.delete()
    stagedMovie=null
    movieState.value=MovieOutput()
  }

  internal fun stopMovie() { encoding?.cancel() }

  internal fun publishMovie(uri:Uri?) {
    val file=stagedMovie
    if(uri==null || file==null) {
      forgetMovie()
      if(uri!=null) reportStatus("原稿を再選択してください。保存先のファイルは空です")
      return
    }
    movieState.value=movieState.value.copy(phase=MoviePhase.SAVING)
    encoding=viewModelScope.launch {
      try {
        withContext(Dispatchers.IO) {
          file.inputStream().use { input ->
            val resolver=getApplication<Application>().contentResolver
            checkNotNull(resolver.openOutputStream(uri)).use { output ->
              val buffer=ByteArray(64*1024)
              var total=0L
              while(true) {
                ensureActive()
                val count=input.read(buffer)
                if(count<0) break
                output.write(buffer,0,count)
                total+=count
              }
              check(total==file.length())
            }
          }
        }
        forgetMovie()
        reportStatus("タイムラプスを保存しました")
      } catch(e:Exception) {
        movieState.value=movieState.value.copy(phase=MoviePhase.RETRY)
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

  fun exportCurrentPagePng(outputStream: OutputStream, includeBg: Boolean, includeTapes: Boolean, pageId: String? = null, onDone: (Boolean) -> Unit) {
    val state = _uiState.value
    val meta = state.meta ?: run {
      _uiState.update { it.copy(statusMessage = "PNGの書き出しに失敗しました") }
      onDone(false)
      return
    }
    val page = (if (pageId == null) state.currentPage else state.pages.find { it.id == pageId }) ?: run {
      outputStream.close()
      _uiState.update { it.copy(statusMessage = "PNGの書き出しに失敗しました") }
      onDone(false)
      return
    }
    viewModelScope.launch {
      try {
        outputStream.use {
          PdfHelper.exportPageToPng(repository, notebookId, meta, page, it, includeBg, includeTapes,getApplication<Application>())
        }
        _uiState.update { it.copy(statusMessage = "PNG画像を書き出しました") }
        onDone(true)
      } catch (e: Exception) {
        _uiState.update { it.copy(statusMessage = "PNG書き出し失敗: ${e.message ?: "エラー"}") }
        onDone(false)
      }
    }
  }

  fun resolveMediaFilePath(fileName: String): File = repository.resolveMediaFile(notebookId, fileName)
  fun resolveFontDir(): File = repository.getFontDir()

  fun exportNotebookPdf(
    outputStream: OutputStream,
    options: PdfExportOptions,
    onDone: (Boolean) -> Unit,
  ) {
    val doc = snapshotCurrentDocument()?.forExport(options.pageSelection) ?: run {
      outputStream.close()
      _uiState.update { it.copy(statusMessage = "PDFの書き出しに失敗しました") }
      onDone(false)
      return
    }
    viewModelScope.launch {
      try {
        outputStream.use {
          waitForPageWrites()
          PdfHelper.exportNotebookToPdf(
            repository = repository,
            document = doc,
            outputStream = it,
            options = options,
            context = getApplication<Application>().applicationContext,
          )
        }
        _uiState.update { it.copy(statusMessage = "PDFを書き出しました") }
        onDone(true)
      } catch (_:OutOfMemoryError){
        reportStatus("PDFが大きすぎます。ページを分けて保存してください");onDone(false)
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
    options: PdfExportOptions,
    onDone: (Boolean) -> Unit,
  ) {
    val doc = snapshotCurrentDocument()?.forExport(options.pageSelection) ?: run {
      onDone(false)
      return
    }
    viewModelScope.launch {
      try {
        file.outputStream().use {
          PdfHelper.exportNotebookToPdf(
            repository = repository,
            document = doc,
            outputStream = it,
            options = options,
            context = getApplication<Application>().applicationContext,
          )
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
    val center = lastViewportMetrics?.takeIf { state.foldComparePageIndex == null && meta.mode == NotebookMode.PAGED &&
      (state.pageLayoutMode.isContinuous || state.pageLayoutMode == PageLayoutMode.SINGLE || state.joined) }?.let { (w,h,d) ->
      state.camera.screenToWorldPoint(Offset(w / 2f, h / 2f), d) - if (state.joined) Offset.Zero else stripOrigin(state)
    }
    val persistedMeta = meta.copy(
      lastCenterX = center?.x, lastCenterY = center?.y, lastZoom = center?.let { state.camera.zoom },
      lastViewedPageIndex = state.startIndex.coerceIn(0, (state.pages.size - 1).coerceAtLeast(0)),
      lastScrollYDp = if (state.pageLayoutMode == PageLayoutMode.VERTICAL_CONTINUOUS) state.camera.panY else 0f,
      lastPageLayout = if (state.pageLayoutMode.rememberLayout)
        state.pageLayoutMode else meta.lastPageLayout,
    )
    return NotebookDocument(
      meta = persistedMeta,
      pages = state.pages,
      bookmarks = state.bookmarks,
      audioClips = state.audioClips,
      deletedPages = state.deletedPages,
      documentBlocks = state.documentBlocks,
      mindMapNodes = state.mindMapNodes,
    )
  }

  @Volatile private var editVersion = 0L
  private fun scheduleDeferredMetaFlush() {
    val version = ++editVersion
    _uiState.update { it.copy(savingEdits = true) }
    deferredMetaFlushJob?.cancel()
    deferredMetaFlushJob = viewModelScope.launch {
      delay(2_500L)
      val docSnapshot = snapshotCurrentDocument() ?: return@launch
      val strokesDelta = pendingStudyStrokes
      pendingStudyStrokes = 0
      persistenceQueue.trySend {
        commitEditor(docSnapshot)
        _uiState.update { if (editVersion == version) it.copy(savingEdits = false) else it }
        idleWork.trySend(strokesDelta)
      }
    }
  }

  fun flushPendingPersistence() {
    deferredMetaFlushJob?.cancel()
    deferredMetaFlushJob = null
    val curPage = _uiState.value.currentPage
    val curObjects = _uiState.value.pageObjects
    val docSnap = snapshotCurrentDocument()
    val version = editVersion
    val strokesDelta = pendingStudyStrokes
    pendingStudyStrokes = 0
    persistenceQueue.trySend {
      if (curPage != null) {
        repository.flushPageObjects(notebookId, curPage.id, curObjects)
      }
      if (docSnap != null) {
        commitEditor(docSnap)
      }
      _uiState.update { if (editVersion == version) it.copy(savingEdits = false) else it }
      idleWork.trySend(strokesDelta)
    }
  }

  private fun persistLayer(pageId: String, layerId: String, strokes: List<TimedStroke>) {
    persistenceQueue.latest(pageId, layerId) {
      repository.checkpointInk(notebookId, pageId, layerId, strokes)
    }
    scheduleDeferredMetaFlush()
  }

  private fun persistObjects(pageId: String, objects: PageObjects) {
    persistenceQueue.latest(pageId, null) {
      repository.savePageObjects(notebookId, pageId, objects)
    }
    scheduleDeferredMetaFlush()
  }

  private fun persistDocument() {
    deferredMetaFlushJob?.cancel()
    deferredMetaFlushJob = null
    val docSnapshot = snapshotCurrentDocument() ?: return
    val version = editVersion
    persistenceQueue.trySend {
      commitEditor(docSnapshot)
      _uiState.update { if (editVersion == version) it.copy(savingEdits = false) else it }
      idleWork.trySend(0)
    }
  }

  // --- Direct PDF Content Stream Text Editing (Spec B) ---

  private var pdfProbeJob:kotlinx.coroutines.Job?=null
  private var pdfRequest=0L
  private var inspected:com.mynote.app.data.PdfLeafKey?=null
  fun inspectCurrentPdf(force:Boolean=false) {
    val st=_uiState.value
    val page=st.currentPage?:return
    val key=page.leafKey
    if(st.activeTool!=EditorTool.PDF_TEXT_EDIT || page.pdfPageIndex==null){
      pdfRequest++;pdfProbeJob?.cancel();inspected=null
      _uiState.update{it.copy(activePdfEditSession=null,pdfAccess=PdfAccess.NONE)}
      return
    }
    if(!force && inspected==key)return
    inspected=key
    val token=++pdfRequest
    pdfProbeJob?.cancel()
    _uiState.update{it.copy(pdfAccess=PdfAccess.LOADING,activePdfEditSession=null,
      extractedPdfParagraphsByPage=it.extractedPdfParagraphsByPage-page.id)}
    pdfProbeJob=viewModelScope.launch {
      val result=com.mynote.app.data.probePdf(repository.originalPdf(notebookId,page),page)
      _uiState.update{now->
        if(token!=pdfRequest || now.currentPage?.leafKey!=key || now.activeTool!=EditorTool.PDF_TEXT_EDIT)now
        else now.copy(pdfAccess=result.status,extractedPdfParagraphsByPage=
          com.mynote.app.data.keepNearbyBlocks(now.pages,now.currentPageIndex,now.extractedPdfParagraphsByPage,result.blocks))
      }
    }
  }
  private fun ensureExtractedPdfParagraphsForVisiblePages()=inspectCurrentPdf()

  fun onPdfCanvasTap(stripWorldPos: Offset) {
    val state = _uiState.value
    if(state.activeTool!=EditorTool.PDF_TEXT_EDIT || state.isRebuildingPdfPreview)return
    val targetIdx = if (isContinuousStrip(state)) stripPageAt(state, stripWorldPos) else state.currentPageIndex
    val page = state.pages.getOrNull(targetIdx) ?: return
    if(targetIdx!=state.currentPageIndex){
      activateLoadedStripPage(targetIdx)?:return
      inspectCurrentPdf()
      return
    }
    if(page.leafKey!=inspected || state.pdfAccess!=PdfAccess.READY){inspectCurrentPdf();return}
    val local = stripWorldPos - stripOrigin(state, targetIdx)
    val localX = local.x
    val localY = local.y
    viewModelScope.launch {
      val paragraphs = state.extractedPdfParagraphsByPage[page.id]?:return@launch
      val pageObjs = state.pageObjects
      val hitPara = paragraphs.firstOrNull { para ->
        val sx = page.effectiveWidthDp / para.pageWidthPt.coerceAtLeast(1f)
        val sy = page.effectiveHeightDp / para.pageHeightPt.coerceAtLeast(1f)
        val existingEdit = pageObjs.pdfTextEdits.firstOrNull { it.blockId == para.blockId }
        val leftDp = page.margin.leftDp + (existingEdit?.boxLeftPt ?: para.leftPt) * sx
        val topDp = page.margin.topDp + (existingEdit?.boxTopPt ?: para.topPt) * sy
        val widthDp = ((existingEdit?.boxWidthPt ?: (para.rightPt - para.leftPt)).coerceAtLeast(24f)) * sx
        val heightDp = (para.bottomPt - para.topPt).coerceAtLeast(16f) * sy
        localX in (leftDp - 8f)..(leftDp + widthDp + 8f) &&
          localY in (topDp - 8f)..(topDp + heightDp + 8f)
      }

      if (hitPara == null) {
        _uiState.update { it.copy(activePdfEditSession = null) }
        return@launch
      }

      val existing = pageObjs.pdfTextEdits.firstOrNull { it.blockId == hitPara.blockId }
      val initialSession = ActivePdfTextEditSession(
        pageIndex = targetIdx,
        pageId = page.id,
        paragraph = hitPara,
        draftText = existing?.newText ?: hitPara.text,
        boxLeftPt = existing?.boxLeftPt ?: hitPara.leftPt,
        boxTopPt = existing?.boxTopPt ?: hitPara.topPt,
        boxWidthPt = existing?.boxWidthPt ?: (hitPara.rightPt - hitPara.leftPt).coerceAtLeast(60f),
        existingRecordId = existing?.id,
      )
      val evaluated = evaluateCollisionForSession(initialSession, paragraphs)
      _uiState.update { it.copy(activePdfEditSession = evaluated) }
    }
  }

  private fun evaluateCollisionForSession(
    session: ActivePdfTextEditSession,
    allParagraphs: List<ExtractedPdfParagraph>,
  ): ActivePdfTextEditSession {
    val approxCharW = (session.paragraph.fontSizePt * 0.72f).coerceAtLeast(5f)
    val charsPerLine = (session.boxWidthPt / approxCharW).toInt().coerceAtLeast(4)
    val totalLines = session.draftText.replace("\r\n", "\n").split('\n').sumOf { line ->
      ((line.length + charsPerLine - 1) / charsPerLine).coerceAtLeast(1)
    }
    val estimatedBottomPt = session.boxTopPt + totalLines * session.paragraph.lineHeightPt
    val collides = PdfDirectTextEditor.detectLowerBlockCollision(
      editedBottomPt = estimatedBottomPt,
      origBottomPt = session.paragraph.bottomPt,
      boxLeftPt = session.boxLeftPt,
      boxRightPt = session.boxLeftPt + session.boxWidthPt,
      editedBlockId = session.paragraph.blockId,
      allBlocks = allParagraphs,
    )
    return session.copy(hasCollisionWarning = collides)
  }

  fun updatePdfEditDraftText(newText: String) {
    val session = _uiState.value.activePdfEditSession ?: return
    val blocks = _uiState.value.extractedPdfParagraphsByPage[session.pageId].orEmpty()
    val updated = evaluateCollisionForSession(session.copy(draftText = newText), blocks)
    _uiState.update { it.copy(activePdfEditSession = updated) }
  }

  fun movePdfEditBox(dxPt: Float, dyPt: Float) {
    val session = _uiState.value.activePdfEditSession ?: return
    val blocks = _uiState.value.extractedPdfParagraphsByPage[session.pageId].orEmpty()
    val nextLeft = (session.boxLeftPt + dxPt).coerceIn(0f, session.paragraph.pageWidthPt - 32f)
    val nextTop = (session.boxTopPt + dyPt).coerceIn(0f, session.paragraph.pageHeightPt - 16f)
    val updated = evaluateCollisionForSession(session.copy(boxLeftPt = nextLeft, boxTopPt = nextTop), blocks)
    _uiState.update { it.copy(activePdfEditSession = updated) }
  }

  fun resizePdfEditWidth(deltaWidthPt: Float) {
    val session = _uiState.value.activePdfEditSession ?: return
    val blocks = _uiState.value.extractedPdfParagraphsByPage[session.pageId].orEmpty()
    val maxW = (session.paragraph.pageWidthPt - session.boxLeftPt).coerceAtLeast(60f)
    val nextWidth = (session.boxWidthPt + deltaWidthPt).coerceIn(48f, maxW)
    val updated = evaluateCollisionForSession(session.copy(boxWidthPt = nextWidth), blocks)
    _uiState.update { it.copy(activePdfEditSession = updated) }
  }

  fun cancelPdfTextEdit() {
    _uiState.update { it.copy(activePdfEditSession = null) }
  }

  fun commitPdfTextEdit() {
    val state = _uiState.value
    val session = state.activePdfEditSession ?: return
    val page = state.pages.getOrNull(session.pageIndex) ?: return
    if(page.id!=session.pageId || state.currentPage?.id!=page.id || inspected!=page.leafKey ||
      state.pdfAccess!=PdfAccess.READY || state.isRebuildingPdfPreview)return
    val para = session.paragraph

    val record = PdfDirectEditRecord(
      id = session.existingRecordId ?: UUID.randomUUID().toString(),
      blockId = para.blockId,
      originalText = para.text,
      newText = session.draftText,
      origLeftPt = para.leftPt,
      origTopPt = para.topPt,
      origRightPt = para.rightPt,
      origBottomPt = para.bottomPt,
      boxLeftPt = session.boxLeftPt,
      boxTopPt = session.boxTopPt,
      boxWidthPt = session.boxWidthPt,
      fontSizePt = para.fontSizePt,
      baseFontName = para.baseFontName,
      colorRgbInt = para.colorRgbInt,
      isSingleLine = para.isSingleLine,
      lineHeightPt = para.lineHeightPt,
      pageWidthPt = para.pageWidthPt,
      pageHeightPt = para.pageHeightPt,
    )

    val next=state.pageObjects.pdfTextEdits.filterNot{it.blockId==para.blockId}+record
    syncPdfPreviewForPage(page,state.pageObjects.copy(pdfTextEdits=next),true)
  }

  fun revertPdfTextEdit(){
    val session=_uiState.value.activePdfEditSession?:return
    if(session.pageId==_uiState.value.currentPage?.id)undoPdfBlock(session.paragraph.blockId)
  }
  fun undoPdfBlock(block:String){
    val st=_uiState.value
    val page=st.currentPage?:return
    val o=st.pageObjects
    syncPdfPreviewForPage(page,o.copy(pdfTextEdits=o.pdfTextEdits.filterNot{it.blockId==block}),true)
  }
  private var renderRequest=0L
  private fun syncPdfPreviewForPage(page:PageMeta,objects:PageObjects,commit:Boolean=false,onSaved:()->Unit={}) {
    if(page.pdfPageIndex==null)return
    val before=_uiState.value
    if(commit && before.isRebuildingPdfPreview)return
    val token=++renderRequest
    val src=repository.originalPdf(notebookId,page)
    val ctx=getApplication<Application>()
    viewModelScope.launch {
      _uiState.update{it.copy(isRebuildingPdfPreview=true)}
      try {
        val records=objects.replacements
        val file=if(records.isEmpty())src else PdfRevision.build(ctx,repository,notebookId,page,src,records)
        val bmp=file?.let{PdfHelper.renderPdfPageBitmap(it,if(records.isEmpty())page.pdfPageIndex else 0,1440,page.rotationDegrees)}
        val cur=_uiState.value
        if(token!=renderRequest || cur.currentPage?.leafKey!=page.leafKey)return@launch
        if(bmp==null){
          reportStatus(if(!src.exists())"元のPDFが見つかりません" else "変更を反映できません。元の内容を保持しました。文字数・特殊文字・空き容量を確認して再試行してください")
          return@launch
        }
        if(commit){
          if(cur.pageObjects.replacements!=before.pageObjects.replacements || before.activePdfEditSession!=cur.activePdfEditSession){
            reportStatus("編集中の内容が変わったため確定を中止しました");return@launch
          }
          updateAndPersistObjects(page.id,cur.pageObjects.copy(pdfTextEdits=objects.pdfTextEdits,
            formFieldValues=objects.formFieldValues,formAppearances=objects.formAppearances))
          onSaved()
        }
        _uiState.update{it.copy(pdfBitmap=bmp,stripPdfBitmaps=it.stripPdfBitmaps+(page.id to bmp),
          activePdfEditSession=null,statusMessage=if(records.isEmpty())"元のPDF表示に戻しました" else "変更を保存しました。原本はそのままです")}
      }catch(c:kotlinx.coroutines.CancellationException){throw c}
      catch(_:OutOfMemoryError){reportStatus("空きメモリが不足しています。原本は変更していません")}
      catch(_:Exception){reportStatus("PDFを開けません。原本の場所と空き容量を確認してください")}
      finally{if(token==renderRequest)_uiState.update{it.copy(isRebuildingPdfPreview=false)}}
    }
  }

  // --- v3.0 Next-Gen Actions & Engines ---

  private var hyperlinkJob: Job? = null
  private val hyperlinkMutex = Mutex()

  private fun refreshHyperlinksForPage(meta: NotebookMeta, page: PageMeta) {
    hyperlinkJob?.cancel()
    _uiState.update { it.copy(pageHyperlinks = emptyList()) }
    val pdfIdx = page.pdfPageIndex
    if ((!meta.hasPdf && page.pdfSourceFileName == null) || pdfIdx == null) {
      _uiState.update { it.copy(pageHyperlinks = emptyList()) }
      return
    }
    val pdfFile = if (!page.pdfSourceFileName.isNullOrBlank()) {
      repository.getPdfSourceFile(notebookId, page.pdfSourceFileName)
    } else {
      repository.getPdfFile(notebookId)
    }
    hyperlinkJob = launchPageRead {
      kotlinx.coroutines.delay(180)
      WritingLoad.awaitIdle()
      val links = hyperlinkMutex.withLock { PdfAdvancedHelper.extractHyperlinks(pdfFile, pdfIdx) }
      _uiState.update { cur ->
        if (cur.currentPage?.id == page.id) cur.copy(pageHyperlinks = links) else cur
      }
    }
  }

  fun closeOpenTab(tabId: String) {
    val nextIds = _uiState.value.settings.openNotebookTabIds.filterNot { it == tabId }
    updateSettingsInline { it.copy(openNotebookTabIds = nextIds) }
    _uiState.update { cur ->
      cur.copy(openTabMetas = cur.openTabMetas.filterNot { it.id == tabId })
    }
  }

  val flowHistory = com.mynote.app.data.DocumentHistoryStack()
  fun reviseDocument(blocks:List<DocumentBlock>){
    _uiState.update { it.copy(documentBlocks=blocks) }
    scheduleDeferredMetaFlush()
  }

  fun updateDocumentBlocks(blocks: List<DocumentBlock>) {
    flowHistory.clear()
    _uiState.update { it.copy(documentBlocks = blocks) }
    if(_uiState.value.meta?.mode!=NotebookMode.DOCUMENT)pushCurrentPageSnapshot()
    persistDocument()
  }

  fun setToolbarPosition(pos: ToolbarPosition) {
    updateSettingsInline { it.copy(toolbarPosition = pos) }
  }

  fun setOrientationToolbarPosition(isLandscape: Boolean, pos: ToolbarPosition) {
    updateSettingsInline {
      if (isLandscape) {
        it.copy(landscapeToolbarPosition = pos, toolbarPosition = pos)
      } else {
        it.copy(portraitToolbarPosition = pos, toolbarPosition = pos)
      }
    }
  }

  fun toggleOneHandedBarOnRight() {
    updateSettingsInline { it.copy(oneHandedBarOnRight = !it.oneHandedBarOnRight) }
  }

  fun setStylusPrimaryButtonAction(action: StylusButtonAction) {
    updateSettingsInline { it.copy(stylusPrimaryButtonAction = action) }
  }

  fun setStylusSecondaryButtonAction(action: StylusButtonAction) {
    updateSettingsInline { it.copy(stylusSecondaryButtonAction = action) }
  }

  fun setStylusDoubleTapAction(action: StylusButtonAction) {
    updateSettingsInline { it.copy(stylusDoubleTapAction = action) }
  }

  fun setScribbleEraseSensitivity(sensitivity: Float) {
    updateSettingsInline { it.copy(scribbleEraseSensitivity = sensitivity.coerceIn(0.1f, 1f)) }
  }

  fun toggleLeftHandedMode() {
    updateSettingsInline { it.copy(leftHandedMode = !it.leftHandedMode,oneHandedBarOnRight = !it.oneHandedBarOnRight) }
  }

  fun toggleShowPageNumberHud() {
    updateSettingsInline { it.copy(showPageNumberHud = !it.showPageNumberHud) }
  }

  fun toggleShowQuickHud() {
    updateSettingsInline { it.copy(showQuickHud = !it.showQuickHud) }
  }

  fun toggleKeepPaperWhiteInDarkMode() {
    val nextKeepWhite = !_uiState.value.settings.keepPaperWhiteInDarkMode
    updateSettingsInline { it.copy(keepPaperWhiteInDarkMode = nextKeepWhite) }
    if (nextKeepWhite && _uiState.value.smartInversion) {
      _uiState.update { it.copy(smartInversion = false, meta = it.meta?.copy(smartInversion = false)) }
      persistDocument()
    }
  }

  fun togglePersistentPageNavButtons() {
    updateSettingsInline { it.copy(showPersistentPageNavButtons = !it.showPersistentPageNavButtons) }
  }

  fun setAmbientSoundVolume(volume01: Float) {
    val v = volume01.coerceIn(0.05f, 1f)
    ambientSoundEngine.setVolume(v)
    updateSettingsInline { it.copy(ambientSoundVolume = v) }
  }

  fun setPomodoroDurationMinutes(minutes: Int) {
    val safeMin = minutes.coerceIn(1, 180)
    timerJob?.cancel()
    ambientSoundEngine.stop()
    _uiState.update {
      it.copy(
        pomodoro = it.pomodoro.copy(
          isVisible = true,
          isRunning = false,
          isStopwatchMode = false,
          presetMinutes = safeMin,onBreak=false,
          remainingSeconds = safeMin * 60,
          overtimeSeconds = 0,
        ),
        statusMessage = "ポモドーロタイマーを${safeMin}分に設定しました",
      )
    }
  }

  fun jumpToMindMapSource(
    pageIndex: Int,
    worldY: Float,
    viewportWidthPx: Float,
    viewportHeightPx: Float,
    density: Float,
  ) {
    val state = _uiState.value
    val targetPage = state.pages.getOrNull(pageIndex) ?: return
    val fitted = CanvasCamera.fitPageToViewport(
      viewportWidthPx = viewportWidthPx.coerceAtLeast(320f),
      viewportHeightPx = viewportHeightPx.coerceAtLeast(480f),
      pageWidthDp = targetPage.totalWidthDp,
      pageHeightDp = targetPage.totalHeightDp,
      density = density.coerceAtLeast(1f),
      paddingPx = 36f * density.coerceAtLeast(1f),
    )
    val zoomScale = fitted.zoom * density.coerceAtLeast(1f)
    val desiredScreenY = viewportHeightPx * 0.35f
    val origin = stripOrigin(state, pageIndex)
    val nextCamera = fitted.copy(
      panX = fitted.panX - origin.x * zoomScale,
      panY = desiredScreenY - (origin.y + worldY) * zoomScale,
    )
    selectPage(pageIndex, targetCamera = nextCamera)
    viewModelScope.launch {
      _uiState.update { it.copy(snapGuideYWorld = worldY) }
      delay(1_400L)
      _uiState.update { if (it.snapGuideYWorld == worldY) it.copy(snapGuideYWorld = null) else it }
    }
  }

  fun toggleEditLayerMode() {
    _uiState.update {
      val next = if (it.editLayerMode == EditorEditLayerMode.CONTENT) {
        EditorEditLayerMode.BACKGROUND
      } else {
        EditorEditLayerMode.CONTENT
      }
      it.copy(
        editLayerMode = next,
        selectedObjectId = if (next == EditorEditLayerMode.BACKGROUND) null else it.selectedObjectId,
        selectedBackgroundDecorId = if (next == EditorEditLayerMode.CONTENT) null else it.selectedBackgroundDecorId,
        statusMessage = if (next == EditorEditLayerMode.BACKGROUND) "背景編集モード（背景デコ・枠を移動可能）" else "本文編集モード（背景を自動ロック）",
      )
    }
  }

  fun applyHarmonyPalette(colors: List<Long>) {
    val normalized = colors.take(5).map { 0xFF000000L or (it and 0xFFFFFFL) }
    if (normalized.isEmpty()) return
    val idx = _uiState.value.selectedSlotIndex
    val curSlot = _uiState.value.penBox.getOrNull(idx)
    val nextBox = if (curSlot != null) {
      _uiState.value.penBox.toMutableList().apply { set(idx, curSlot.copy(colorHex = normalized.first())) }
    } else {
      _uiState.value.penBox
    }
    val nextSettings = _uiState.value.settings.copy(recentPenColors = normalized)
    _uiState.update { it.copy(settings = nextSettings, penBox = nextBox, statusMessage = "調和5色パレットを適用しました") }
    persistPens(nextBox)
    persistenceQueue.trySend {
      repository.saveSettings(nextSettings)
    }
  }

  fun toggleSnapToGrid() {
    val next = !_uiState.value.settings.snapToGridEnabled
    updateSettingsInline { it.copy(snapToGridEnabled = next) }
    _uiState.update { it.copy(statusMessage = if (next) "方眼グリッドスナップ ON" else "方眼グリッドスナップ OFF") }
  }

  fun addBackgroundDecorSvg(svgContent: String, widthDp: Float = 240f, heightDp: Float = 120f) {
    val pageId = _uiState.value.currentPage?.id ?: return
    val decor = BackgroundDecorItem(
      x = 120f,
      y = 140f,
      widthDp = widthDp,
      heightDp = heightDp,
      svgContent = svgContent,
      opacity = 0.9f,
      clipToPageBounds = true,
    )
    val nextObjs = _uiState.value.pageObjects.copy(backgroundDecors = _uiState.value.pageObjects.backgroundDecors + decor)
    _uiState.update { it.copy(editLayerMode = EditorEditLayerMode.BACKGROUND, selectedBackgroundDecorId = decor.id) }
    updateAndPersistObjects(pageId, nextObjs)
  }

  internal fun addBackgroundDecorFromUri(context: Context, uri: Uri,plan:PlacementPlan=PlacementPlan()) {
    val page=_uiState.value.currentPage?:return
    viewModelScope.launch {
      val fileName="bgdecor_${UUID.randomUUID()}.png"
      val dest=repository.getMediaFile(notebookId,fileName)
      try {
        val (ratio,svg)=withContext(Dispatchers.IO) {
          val svg=resolveUriFileName(context,uri).endsWith(".svg",true) || context.contentResolver.getType(uri)?.contains("svg")==true
          checkNotNull(context.contentResolver.openInputStream(uri)).use { input ->
            if(svg) 1f to SvgSanitizer.sanitize(input.limitedBytes(8*1024*1024).decodeToString())
            else {
              dest.outputStream().use { input.transferLimited(it,128L*1024*1024) }
              val opts=BitmapFactory.Options().apply { inJustDecodeBounds=true }
              BitmapFactory.decodeFile(dest.absolutePath,opts)
              require(opts.outWidth>0 && opts.outHeight>0)
              opts.outHeight.toFloat()/opts.outWidth to ""
            }
          }
        }
        if(_uiState.value.currentPage?.id!=page.id){dest.delete();return@launch}
        val n=plan.tiles.coerceIn(1,4)
        val cw=page.effectiveWidthDp/n
        val ch=page.effectiveHeightDp/n
        val angle=plan.rotations[uri]?:0
        val w=if(angle%180==0)minOf(cw,ch/ratio) else minOf(ch,cw/ratio)
        val h=w*ratio
        val items=List(n*n){i->BackgroundDecorItem(fileName=if(svg.isEmpty())fileName else null,svgContent=svg,
          x=(i%n+.5f)*cw-w/2,y=(i/n+.5f)*ch-h/2,widthDp=w,heightDp=h,rotationDegrees=angle.toFloat())}
        val o=_uiState.value.pageObjects
        updateAndPersistObjects(page.id,o.copy(backgroundDecors=o.backgroundDecors+items))
        _uiState.update { it.copy(editLayerMode=EditorEditLayerMode.CONTENT,statusMessage="背景に配置しました。背景編集で移動できます") }
      } catch(c:kotlinx.coroutines.CancellationException){throw c}
      catch(_:Exception){reportStatus("背景を追加できません。画像の形式や空き容量を確認してください")}
    }
  }

  fun selectBackgroundDecor(id: String?) {
    _uiState.update { it.copy(selectedBackgroundDecorId = id) }
  }

  fun moveBackgroundDecor(id: String, dxDp: Float, dyDp: Float) {
    _uiState.update { st ->
      val updated = st.pageObjects.backgroundDecors.map {
        if (it.id == id) it.copy(x = it.x + dxDp, y = it.y + dyDp) else it
      }
      st.copy(pageObjects = st.pageObjects.copy(backgroundDecors = updated))
    }
  }

  fun resizeBackgroundDecor(id: String, scaleFactor: Float) {
    val pageId = _uiState.value.currentPage?.id ?: return
    val nextObjs = _uiState.value.pageObjects.copy(
      backgroundDecors = _uiState.value.pageObjects.backgroundDecors.map {
        if (it.id == id) {
          it.copy(
            widthDp = (it.widthDp * scaleFactor).coerceIn(60f, 1200f),
            heightDp = (it.heightDp * scaleFactor).coerceIn(40f, 1400f),
          )
        } else it
      },
    )
    updateAndPersistObjects(pageId, nextObjs)
  }

  fun updateBackgroundDecorOpacity(id: String, opacity: Float) {
    val pageId = _uiState.value.currentPage?.id ?: return
    val nextObjs = _uiState.value.pageObjects.copy(
      backgroundDecors = _uiState.value.pageObjects.backgroundDecors.map {
        if (it.id == id) it.copy(opacity = opacity.coerceIn(0.1f, 1f)) else it
      },
    )
    updateAndPersistObjects(pageId, nextObjs)
  }

  fun toggleBackgroundDecorClip(id: String) {
    val pageId = _uiState.value.currentPage?.id ?: return
    val nextObjs = _uiState.value.pageObjects.copy(
      backgroundDecors = _uiState.value.pageObjects.backgroundDecors.map {
        if (it.id == id) it.copy(clipToPageBounds = !it.clipToPageBounds) else it
      },
    )
    updateAndPersistObjects(pageId, nextObjs)
  }

  fun setEditLayerMode(mode: EditorEditLayerMode) {
    _uiState.update {
      it.copy(
        editLayerMode = mode,
        selectedObjectId = if (mode == EditorEditLayerMode.BACKGROUND) null else it.selectedObjectId,
        selectedBackgroundDecorId = if (mode == EditorEditLayerMode.CONTENT) null else it.selectedBackgroundDecorId,
        statusMessage = if (mode == EditorEditLayerMode.BACKGROUND) "背景をデコるモード（下地デコのみ編集可）" else "通常筆記モード（背景を自動ロック）",
      )
    }
  }

  fun rotateBackgroundDecor(id: String, deltaDeg: Float) {
    val pageId = _uiState.value.currentPage?.id ?: return
    val nextObjs = _uiState.value.pageObjects.copy(
      backgroundDecors = _uiState.value.pageObjects.backgroundDecors.map {
        if (it.id == id) {
          var nextDeg = (it.rotationDegrees + deltaDeg) % 360f
          if (nextDeg > 180f) nextDeg -= 360f
          if (nextDeg < -180f) nextDeg += 360f
          it.copy(rotationDegrees = nextDeg)
        } else it
      },
    )
    updateAndPersistObjects(pageId, nextObjs)
  }

  fun setBackgroundDecorRotation(id: String, deg: Float) {
    val pageId = _uiState.value.currentPage?.id ?: return
    val nextObjs = _uiState.value.pageObjects.copy(
      backgroundDecors = _uiState.value.pageObjects.backgroundDecors.map {
        if (it.id == id) it.copy(rotationDegrees = deg.coerceIn(-180f, 180f)) else it
      },
    )
    updateAndPersistObjects(pageId, nextObjs)
  }

  fun setBackgroundDecorTint(id: String, useTint: Boolean, colorHex: Long? = null) {
    val pageId = _uiState.value.currentPage?.id ?: return
    val nextObjs = _uiState.value.pageObjects.copy(
      backgroundDecors = _uiState.value.pageObjects.backgroundDecors.map {
        if (it.id == id) it.copy(useTint = useTint, tintColorHex = colorHex ?: it.tintColorHex) else it
      },
    )
    updateAndPersistObjects(pageId, nextObjs)
  }

  fun toggleBackgroundDecorTint(id: String) {
    val target = _uiState.value.pageObjects.backgroundDecors.firstOrNull { it.id == id } ?: return
    setBackgroundDecorTint(id, !target.useTint)
  }

  fun addBackgroundWatermarkText(text: String, colorHex: Long = 0xFF334155L, opacity: Float = 0.25f) {
    val clean = text.trim()
    val page = _uiState.value.currentPage ?: return
    if (clean.isEmpty()) return
    val decor = BackgroundDecorItem(
      textWatermark = clean,
      x = (page.effectiveWidthDp * 0.15f).coerceAtLeast(40f),
      y = (page.effectiveHeightDp * 0.42f).coerceAtLeast(100f),
      widthDp = (page.effectiveWidthDp * 0.7f).coerceIn(220f, 560f),
      heightDp = 160f,
      opacity = opacity.coerceIn(0.08f, 0.9f),
      useTint = true,
      tintColorHex = colorHex,
      clipToPageBounds = true,
    )
    val nextObjs = _uiState.value.pageObjects.copy(backgroundDecors = _uiState.value.pageObjects.backgroundDecors + decor)
    _uiState.update { it.copy(editLayerMode = EditorEditLayerMode.BACKGROUND, selectedBackgroundDecorId = decor.id) }
    updateAndPersistObjects(page.id, nextObjs)
  }

  fun updateCurrentPagePaperStyle(
    backgroundColorHex: Long? = _uiState.value.currentPage?.backgroundColorHex,
    paperGradientEndHex: Long? = _uiState.value.currentPage?.paperGradientEndHex,
    clearGradient: Boolean = false,
    paperGradientAngleDeg: Float? = null,
    paperTexture: PaperTexture? = _uiState.value.currentPage?.paperTexture,
    templateOverride: PaperTemplate? = _uiState.value.currentPage?.templateOverride,
    showTemplateLines: Boolean? = null,
    gridLineColorHex: Long? = _uiState.value.currentPage?.gridLineColorHex,
    clearGridLineColor: Boolean = false,
    gridLineAlpha: Float? = null,
    gridLineSpacingDp: Float? = null,
    customSectionTitles: List<String>? = null,
    recordUndo: Boolean = true,
  ) {
    val st = _uiState.value
    val curPage = st.currentPage ?: return
    val updatedPage = curPage.copy(
      backgroundColorHex = backgroundColorHex,
      paperGradientEndHex = if (clearGradient) null else paperGradientEndHex,
      paperGradientAngleDeg = paperGradientAngleDeg ?: curPage.paperGradientAngleDeg,
      paperTexture = paperTexture,
      templateOverride = templateOverride,
      showTemplateLines = showTemplateLines ?: curPage.showTemplateLines,
      gridLineColorHex = if (clearGridLineColor) null else gridLineColorHex,
      gridLineAlpha = (gridLineAlpha ?: curPage.gridLineAlpha).coerceIn(0.08f, 1f),
      gridLineSpacingDp = (gridLineSpacingDp ?: curPage.gridLineSpacingDp).coerceIn(14f, 64f),
      customSectionTitles = customSectionTitles ?: curPage.customSectionTitles,
    )
    val nextPages = st.pages.toMutableList().apply { set(st.currentPageIndex, updatedPage) }
    _uiState.update { it.copy(pages = nextPages) }
    if (recordUndo) {
      pushCurrentPageSnapshot()
    }
    persistDocument()
  }

  fun saveCurrentPageAsPaperPreset(name: String) {
    val st = _uiState.value
    val page = st.currentPage ?: return
    val meta = st.meta ?: return
    val presetId = UUID.randomUUID().toString()
    val clonedDecors = st.pageObjects.backgroundDecors.map { decor ->
      val origFn = decor.fileName
      if (!origFn.isNullOrBlank()) {
        val ext = File(origFn).extension.ifBlank { "png" }
        val sharedName = "preset_${presetId.take(8)}_${UUID.randomUUID().toString().take(8)}.$ext"
        decor.copy(id = UUID.randomUUID().toString(), fileName = sharedName) to origFn
      } else {
        decor.copy(id = UUID.randomUUID().toString()) to null
      }
    }
    val preset = PaperStylePreset(
      id = presetId,
      name = name.trim().ifBlank { "マイ用紙 ${st.paperStylePresets.size + 1}" },
      template = page.templateOverride ?: meta.template,
      backgroundColorHex = page.backgroundColorHex ?: meta.paperBackgroundColorHex,
      paperGradientEndHex = page.paperGradientEndHex,
      paperGradientAngleDeg = page.paperGradientAngleDeg,
      paperTexture = page.paperTexture ?: meta.paperTexture,
      showTemplateLines = page.showTemplateLines,
      gridLineColorHex = page.gridLineColorHex,
      gridLineAlpha = page.gridLineAlpha,
      customSvgTemplate = page.customSvgTemplate,
      backgroundDecors = clonedDecors.map { it.first },
    )
    val nextList = st.paperStylePresets + preset
    _uiState.update { it.copy(paperStylePresets = nextList, statusMessage = "マイ用紙「${preset.name}」を保存しました") }
    persistenceQueue.trySend {
      clonedDecors.forEach { (newDecor, origFn) ->
        if (origFn != null && newDecor.fileName != null) {
          val src = repository.resolveMediaFile(notebookId, origFn)
          if (src.exists()) {
            src.copyTo(repository.getSharedPresetMediaFile(newDecor.fileName), overwrite = true)
          }
        }
      }
      repository.savePaperStylePresets(nextList)
    }
  }

  fun applyPaperPresetToCurrentPage(preset: PaperStylePreset) {
    val st = _uiState.value
    val curPage = st.currentPage ?: return
    val updatedPage = curPage.copy(
      templateOverride = preset.template,
      backgroundColorHex = preset.backgroundColorHex,
      paperGradientEndHex = preset.paperGradientEndHex,
      paperGradientAngleDeg = preset.paperGradientAngleDeg,
      paperTexture = preset.paperTexture,
      showTemplateLines = preset.showTemplateLines,
      gridLineColorHex = preset.gridLineColorHex,
      gridLineAlpha = preset.gridLineAlpha,
      customSvgTemplate = preset.customSvgTemplate,
    )
    val nextPages = st.pages.toMutableList().apply { set(st.currentPageIndex, updatedPage) }
    val copiedDecors = preset.backgroundDecors.map { it.copy(id = UUID.randomUUID().toString()) }
    val nextObjs = st.pageObjects.copy(backgroundDecors = copiedDecors)
    _uiState.update { it.copy(pages = nextPages, statusMessage = "マイ用紙「${preset.name}」をこのページへ適用しました") }
    updateAndPersistObjects(curPage.id, nextObjs)
  }

  fun insertPageWithPaperPreset(preset: PaperStylePreset, afterCurrent: Boolean = true) {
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
      templateOverride = preset.template,
      backgroundColorHex = preset.backgroundColorHex,
      paperGradientEndHex = preset.paperGradientEndHex,
      paperGradientAngleDeg = preset.paperGradientAngleDeg,
      paperTexture = preset.paperTexture,
      showTemplateLines = preset.showTemplateLines,
      gridLineColorHex = preset.gridLineColorHex,
      gridLineAlpha = preset.gridLineAlpha,
      customSvgTemplate = preset.customSvgTemplate,
      layers = listOf(LayerMeta(name = "レイヤー 1")),
    )
    val insertIndex = if (afterCurrent) (state.currentPageIndex + 1).coerceAtMost(state.pages.size) else state.currentPageIndex
    val updatedPages = state.pages.toMutableList().apply { add(insertIndex, newPage) }
    val layerId = newPage.layers.first().id
    val emptyStrokes = mapOf(layerId to emptyList<TimedStroke>())
    val presetObjects = PageObjects(
      backgroundDecors = preset.backgroundDecors.map { it.copy(id = UUID.randomUUID().toString()) },
    )
    _uiState.update {
      it.shiftAfterInsert(insertIndex,1).copy(
        pages = updatedPages,
        currentPageIndex = insertIndex,
        activeLayerId = layerId,
        layerStrokes = emptyStrokes,
        stripLayerStrokes = it.stripLayerStrokes + (newPage.id to emptyStrokes),
        pageObjects = presetObjects,
        stripPageObjects = it.stripPageObjects + (newPage.id to presetObjects),
        pdfBitmap = null,
        statusMessage = "P.${insertIndex + 1} にマイ用紙「${preset.name}」を追加しました",
      )
    }
    clearLassoSelection()
    resetPageHistory(newPage, layerId, emptyStrokes, presetObjects)
    persistenceQueue.trySend {
      repository.savePageObjects(notebookId, newPage.id, presetObjects)
      snapshotCurrentDocument()?.let { commitEditor(it) }
    }
  }

  fun deletePaperPreset(presetId: String) {
    val next = _uiState.value.paperStylePresets.filterNot { it.id == presetId }
    _uiState.update { it.copy(paperStylePresets = next, statusMessage = "マイ用紙を削除しました") }
    persistenceQueue.trySend { repository.savePaperStylePresets(next) }
  }

  fun deleteBackgroundDecor(id: String) {
    val pageId = _uiState.value.currentPage?.id ?: return
    val nextObjs = _uiState.value.pageObjects.copy(
      backgroundDecors = _uiState.value.pageObjects.backgroundDecors.filterNot { it.id == id },
    )
    _uiState.update { it.copy(selectedBackgroundDecorId = null) }
    updateAndPersistObjects(pageId, nextObjs)
  }

  fun alignSelectedStrokes() {
    val st = _uiState.value
    val indices = st.selectedStrokeIndices
    val pageId = st.currentPage?.id ?: return
    val layerId = st.activeLayerId
    val strokes = st.layerStrokes[layerId].orEmpty()
    if (indices.isEmpty()) return
    val selected = indices.sorted().mapNotNull { strokes.getOrNull(it) }
    val aligned = HandwritingAiEngine.straightenAndAlignStrokes(selected)
    var pos = 0
    val nextStrokes = strokes.mapIndexed { i, orig ->
      if (i in indices) aligned.getOrNull(pos++) ?: orig else orig
    }
    _uiState.update { cur ->
      val nextMap = cur.layerStrokes + (layerId to nextStrokes)
      cur.copy(layerStrokes = nextMap, stripLayerStrokes = cur.stripLayerStrokes + (pageId to nextMap), strokeRenderGeneration = cur.strokeRenderGeneration + 1L, statusMessage = "手書きを水平に整列しました")
    }
    pushCurrentPageSnapshot()
    persistLayer(pageId, layerId, nextStrokes)
  }

  fun reflowSelectedStrokes() {
    val st = _uiState.value
    val indices = st.selectedStrokeIndices
    val page = st.currentPage ?: return
    val layerId = st.activeLayerId
    val strokes = st.layerStrokes[layerId].orEmpty()
    if (indices.isEmpty()) return
    val selected = indices.sorted().mapNotNull { strokes.getOrNull(it) }
    val reflowed = HandwritingAiEngine.reflowStrokesToWidth(selected, (page.effectiveWidthDp - 80f).coerceAtLeast(320f))
    var pos = 0
    val nextStrokes = strokes.mapIndexed { i, orig ->
      if (i in indices) reflowed.getOrNull(pos++) ?: orig else orig
    }
    _uiState.update { cur ->
      val nextMap = cur.layerStrokes + (layerId to nextStrokes)
      cur.copy(layerStrokes = nextMap, stripLayerStrokes = cur.stripLayerStrokes + (page.id to nextMap), strokeRenderGeneration = cur.strokeRenderGeneration + 1L, statusMessage = "手書きを用紙幅に合わせてリフローしました")
    }
    pushCurrentPageSnapshot()
    persistLayer(page.id, layerId, nextStrokes)
  }

  fun restyleSelectedStrokesToActivePen() {
    val st = _uiState.value
    val indices = st.selectedStrokeIndices
    val pageId = st.currentPage?.id ?: return
    val layerId = st.activeLayerId
    val strokes = st.layerStrokes[layerId].orEmpty()
    if (indices.isEmpty()) return
    val slot = st.currentSlot
    val selected = indices.sorted().mapNotNull { strokes.getOrNull(it) }
    val restyled = HandwritingAiEngine.restyleStrokes(selected, slot.colorHex, slot.sizeDp, slot.alpha)
    var pos = 0
    val nextStrokes = strokes.mapIndexed { i, orig ->
      if (i in indices) restyled.getOrNull(pos++) ?: orig else orig
    }
    _uiState.update { cur ->
      val nextMap = cur.layerStrokes + (layerId to nextStrokes)
      cur.copy(layerStrokes = nextMap, stripLayerStrokes = cur.stripLayerStrokes + (pageId to nextMap), strokeRenderGeneration = cur.strokeRenderGeneration + 1L, statusMessage = "選択した手書きの色・太さを更新しました")
    }
    pushCurrentPageSnapshot()
    persistLayer(pageId, layerId, nextStrokes)
  }

  fun spellCheckSelectedStrokes() {
    val st = _uiState.value
    val selected = st.selectedStrokeIndices.sorted().mapNotNull { st.layerStrokes[st.activeLayerId]?.getOrNull(it) }
    if (selected.isEmpty()) return
    viewModelScope.launch {
      _uiState.update { it.copy(aiBusy = true) }
      HandwritingAiEngine.ensureDictionaryLoaded(getApplication())
      HandwritingRecognizer.recognizeStrokes(selected, languageTag = "en")
        .onSuccess { recognized ->
          val issues = HandwritingAiEngine.checkSpelling(recognized, _uiState.value.settings.personalDictionary)
          val msg = if (issues.isEmpty()) {
            "スペルチェック完了: 問題は見つかりませんでした ($recognized)"
          } else {
            issues.joinToString("\n") { "${it.word} → 候補: ${it.suggestions.joinToString(", ")}" }
          }
          _uiState.update { it.copy(aiBusy = false, spellCheckBanner = msg, spellCheckIssues = issues) }
        }
        .onFailure { err ->
          _uiState.update { it.copy(aiBusy = false, statusMessage = err.message) }
        }
    }
  }

  fun addWordToPersonalDictionary(word: String) {
    val clean = word.trim()
    if (clean.isEmpty()) return
    updateSettingsInline {
      it.copy(personalDictionary = (it.personalDictionary + clean).distinct())
    }
    _uiState.update { cur ->
      val remaining = cur.spellCheckIssues.filterNot { it.word.equals(clean, ignoreCase = true) }
      val nextBanner = if (remaining.isEmpty()) null else remaining.joinToString("\n") {
        "${it.word} → 候補: ${it.suggestions.joinToString(", ")}"
      }
      cur.copy(
        statusMessage = "「$clean」を個人辞書に登録しました",
        spellCheckBanner = nextBanner,
        spellCheckIssues = remaining,
      )
    }
  }

  fun dismissSpellCheckBanner() {
    _uiState.update { it.copy(spellCheckBanner = null, spellCheckIssues = emptyList()) }
  }

  fun translateSelectedToJapaneseOverlay() {
    val st = _uiState.value
    val bounds = st.selectedStrokeBoundsWorld ?: return
    val page = st.currentPage ?: return
    val selected = st.selectedStrokeIndices.sorted().mapNotNull { st.layerStrokes[st.activeLayerId]?.getOrNull(it) }
    if (selected.isEmpty()) return
    viewModelScope.launch {
      _uiState.update { it.copy(aiBusy = true) }
      val rec = HandwritingRecognizer.recognizeStrokes(selected, languageTag = "en")
      val sourceText = rec.getOrNull().orEmpty().trim()
      if (sourceText.isBlank()) {
        _uiState.update { it.copy(aiBusy = false, statusMessage = "文字を認識できませんでした") }
        return@launch
      }
      MyNoteAiAgent.translateToJapaneseOverlay(
        apiKey = st.settings.geminiApiKey,
        model = st.settings.geminiModel,
        sourceText = sourceText,
      ).onSuccess { translated ->
        val overlayBox = TextBoxItem(
          x = bounds.left,
          y = (bounds.bottom + 8f).coerceAtMost(page.totalHeightDp - 80f),
          widthDp = bounds.width.coerceIn(200f, 440f),
          text = translated,
          fontSizeSp = 14f,
          textColorHex = 0xFF0F172A,
          backgroundColorHex = 0xEEFEF3C7L,
          isTranslationOverlay = true,
        )
        val nextObjs = _uiState.value.pageObjects.copy(textBoxes = _uiState.value.pageObjects.textBoxes + overlayBox)
        _uiState.update { it.copy(aiBusy = false, statusMessage = "対訳オーバーレイを配置しました") }
        updateAndPersistObjects(page.id, nextObjs)
      }.onFailure { err ->
        _uiState.update { it.copy(aiBusy = false, statusMessage = err.message) }
      }
    }
  }

  fun makeReviewCard() {
    val st=_uiState.value
    val rect=st.selectedStrokeBoundsWorld ?: return
    val page=st.currentPage ?: return
    val tape=TapeItem(x=rect.left-3f,y=rect.top-3f,widthDp=rect.width+6f,heightDp=rect.height+6f,
      createdAtMs=System.currentTimeMillis(),label="P.${st.currentPageIndex+1} の選択箇所")
    updateAndPersistObjects(page.id,st.pageObjects.copy(tapes=st.pageObjects.tapes+tape))
    reportStatus("学習の「今日の復習」に追加しました。元の線はそのままです")
  }

  fun extractSelectionToMindMap() {
    val st = _uiState.value
    val bounds = st.selectedStrokeBoundsWorld ?: return
    val selected = st.selectedStrokeIndices.sorted().mapNotNull { st.layerStrokes[st.activeLayerId]?.getOrNull(it) }
    viewModelScope.launch {
      val recognized = HandwritingRecognizer.recognizeStrokes(selected, languageTag = "ja").getOrNull().orEmpty().trim()
      val title = recognized.lineSequence().firstOrNull()?.take(32)?.ifBlank { null }
        ?: "P.${st.currentPageIndex + 1} 抜粋カード"
      addMindMapNode(
        title = title,
        excerpt = recognized,
        pageIndex = st.currentPageIndex,
        parentId = null,
        sourceWorldY = bounds.top,
      )
      _uiState.update { it.closeAllSidePanels().copy(showMindMapPanel = true, statusMessage = "マインドマップへ抜粋カードを追加しました") }
    }
  }

  fun dismissLiveMath() {
    _uiState.update {
      it.copy(
        liveMathResult = null,
        liveMathExpression = null,
        liveMathAnchorRightX = null,
        liveMathAnchorCenterY = null,
      )
    }
  }

  fun insertLiveMathResultAsTextBox() {
    val st = _uiState.value
    val expr = st.liveMathExpression ?: return
    val res = st.liveMathResult ?: return
    val pageId = st.currentPage?.id ?: return
    val pageW = (st.currentPage?.widthDp ?: 794f).coerceAtLeast(320f)
    val anchorX = ((st.liveMathAnchorRightX ?: 80f) + 12f).coerceIn(24f, (pageW - 140f).coerceAtLeast(24f))
    val anchorY = ((st.liveMathAnchorCenterY ?: 154f) - 16f).coerceAtLeast(24f)
    val tb = TextBoxItem(
      x = anchorX,
      y = anchorY,
      widthDp = 180f,
      text = res,
      fontSizeSp = 18f,
      textColorHex = st.currentSlot.colorHex,
      customFontFileName = st.meta?.defaultHandwritingFontFileName ?: st.settings.defaultHandwritingFontFileName,
    )
    updateAndPersistObjects(pageId, st.pageObjects.copy(textBoxes = st.pageObjects.textBoxes + tb))
    dismissLiveMath()
  }

  fun explainLiveMathWithGemini() {
    val st = _uiState.value
    val expr = st.liveMathExpression ?: return
    val res = st.liveMathResult ?: return
    viewModelScope.launch {
      _uiState.update { it.copy(aiBusy = true) }
      val prompt = "次の数式/方程式の途中式と解き方を日本語で簡潔に解説してください:\n$expr (= $res)"
      GeminiApiClient.generateText(
        apiKey = st.settings.geminiApiKey,
        model = st.settings.geminiModel,
        prompt = prompt,
      ).onSuccess { explanation ->
        _uiState.update { it.copy(aiBusy = false, aiResponseText = explanation) }
      }.onFailure { err ->
        _uiState.update { it.copy(aiBusy = false, aiResponseText = "エラー: ${err.message}") }
      }
    }
  }

  fun updateShapeLabel(shapeId: String, label: String) {
    val pageId = _uiState.value.currentPage?.id ?: return
    val next = _uiState.value.pageObjects.copy(
      shapes = _uiState.value.pageObjects.shapes.map {
        if (it.id == shapeId) it.copy(labelText = label) else it
      },
    )
    updateAndPersistObjects(pageId, next)
  }

  fun gradeTapeOnCurrentPage(tapeId: String, remembered: Boolean) {
    val st = _uiState.value
    val pageId = st.currentPage?.id ?: return
    val nextTapes = st.pageObjects.tapes.map { t ->
      if (t.id == tapeId) FsrsScheduler.scheduleReview(t, remembered) else t
    }
    updateAndPersistObjects(pageId, st.pageObjects.copy(tapes = nextTapes), recordHistory = false)
    persistenceQueue.trySend { repository.recordStudyActivity(tapeReviewsDelta = 1) }
    _uiState.update {
      it.copy(statusMessage = if (remembered) "暗記完了（次回間隔を延長）" else "要復習に設定しました")
    }
  }

  fun insertCsvTableStamp(stamp: CsvTableStamp, centerWorld: Offset) {
    val pageId = _uiState.value.currentPage?.id ?: return
    val table = TableItem(
      x = (centerWorld.x - (stamp.cols * 90f) / 2f).coerceAtLeast(24f),
      y = (centerWorld.y - (stamp.rows * 38f) / 2f).coerceAtLeast(24f),
      rows = stamp.rows,
      cols = stamp.cols,
      cells = stamp.cells,
    )
    updateAndPersistObjects(pageId, _uiState.value.pageObjects.copy(tables = _uiState.value.pageObjects.tables + table), selectObjectId = table.id)
  }

  fun insertPageAt(afterCurrent: Boolean, templateOverride: PaperTemplate? = null, standard: Boolean = false, count: Int = 1) {
    require(count in 1..500)
    val state = _uiState.value
    val meta = state.meta
    val additions = List(count) { newSheet(meta,state.currentPage,templateOverride,standard) }
    val newPage = additions.first()
    val spread = state.pageLayoutMode == PageLayoutMode.TWO_PAGE_SPREAD && state.foldComparePageIndex == null
    if (spread && afterCurrent && state.startIndex == state.pages.lastIndex && !(state.joined && state.startIndex == 0 && meta?.coverAlone == true)) {
      // Filling the empty half must not move the new page to the left.
      val left = state.currentPage ?: return
      val right = newPage
      val empty = mapOf(right.layers.first().id to emptyList<TimedStroke>())
      _uiState.update { cur ->
        cur.copy(pages = cur.pages + additions, spreadNextPageId = right.id, spreadNextPdfBitmap = null,
          stripLayerStrokes = cur.stripLayerStrokes + (right.id to empty),
          stripPageObjects = cur.stripPageObjects + (right.id to PageObjects()))
      }
      persistDocument()
      return
    }
    val insertIndex = if (afterCurrent) {
      (if (spread) state.nextIndex else state.currentPageIndex + 1).coerceAtMost(state.pages.size)
    } else {
      state.startIndex.coerceIn(0, state.pages.size)
    }
    val updatedPages = state.pages.toMutableList().apply { addAll(insertIndex, additions) }
    val layerId = newPage.layers.first().id
    val emptyStrokes = mapOf(layerId to emptyList<TimedStroke>())
    val emptyObjects = PageObjects()
    _uiState.update {
      it.shiftAfterInsert(insertIndex,count).copy(
        pages = updatedPages,
        currentPageIndex = insertIndex,
        activeLayerId = layerId,
        layerStrokes = emptyStrokes,
        stripLayerStrokes = if (spread) mapOf(newPage.id to emptyStrokes) else it.stripLayerStrokes + (newPage.id to emptyStrokes),
        pageObjects = emptyObjects,
        stripPageObjects = if (spread) mapOf(newPage.id to emptyObjects) else it.stripPageObjects + (newPage.id to emptyObjects),
        stripPdfBitmaps = if (spread) emptyMap() else it.stripPdfBitmaps,
        spreadNextPageId = if (spread) null else it.spreadNextPageId,
        spreadNextPdfBitmap = if (spread) null else it.spreadNextPdfBitmap,
        pdfBitmap = null,
        camera = if (isContinuousStrip(state) && !spread) {
          cameraForPage(state.camera, metricsFor(updatedPages, state.pageLayoutMode)[insertIndex], lastViewportMetrics?.third ?: 1f)
        } else fitDisplayPage(newPage) ?: state.camera,
        statusMessage = "P.${insertIndex + 1} に${count}枚を追加しました",
      )
    }
    clearLassoSelection()
    resetPageHistory(newPage, layerId, emptyStrokes, emptyObjects)
    persistDocument()
    if (spread) loadSpreadPartner() else updateVerticalViewportIfKnown()
  }

  private suspend fun loadPageContentPair(page: PageMeta): Pair<Map<String, List<TimedStroke>>, PageObjects> {
    val existing = _uiState.value.stripLayerStrokes[page.id]
    val existingObj = _uiState.value.stripPageObjects[page.id]
    if (existing != null && existingObj != null) return existing to existingObj
    val strokes = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
      loadPageStrokes(page)
    }
    val objs = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
      repository.loadPageObjects(notebookId, page.id)
    }
    return strokes to objs
  }

  fun toggleFoldCompare(compareIndex: Int? = null) {
    val st = _uiState.value
    if (st.pages.size < 2) {
      _uiState.update { it.copy(statusMessage = "2ページ以上あると比較表示できます") }
      return
    }
    val targetIdx = if (compareIndex != null) {
      compareIndex.coerceIn(0, st.pages.lastIndex)
    } else if (st.foldComparePageIndex != null) {
      null
    } else {
      if (st.currentPageIndex < st.pages.lastIndex) st.currentPageIndex + 1 else st.currentPageIndex - 1
    }
    if (targetIdx == null) {
      _uiState.update { it.copy(foldComparePageIndex = null, foldComparePdfBitmap = null) }
      return
    }
    val meta = st.meta ?: return
    val cmpPage = st.pages.getOrNull(targetIdx) ?: return
    viewModelScope.launch {
      val bmp = loadPdfBitmapIfNeeded(meta, cmpPage)
      val (cmpStrokes, cmpObjs) = loadPageContentPair(cmpPage)
      _uiState.update { cur ->
        cur.copy(
          foldComparePageIndex = targetIdx,
          foldComparePdfBitmap = bmp,
          stripLayerStrokes = cur.stripLayerStrokes + (cmpPage.id to cmpStrokes),
          stripPageObjects = cur.stripPageObjects + (cmpPage.id to cmpObjs),
        )
      }
    }
  }

  fun toggleEyeCareFilter() {
    val next = !_uiState.value.settings.eyeCareFilterEnabled
    updateSettingsInline { it.copy(eyeCareFilterEnabled = next) }
  }

  fun setEyeCareStrength(strength: Float) {
    updateSettingsInline { it.copy(eyeCareStrength = strength.coerceIn(0.05f, 0.55f)) }
  }

  fun toggleReadingRuler() {
    val next = !_uiState.value.settings.readingRulerEnabled
    updateSettingsInline { it.copy(readingRulerEnabled = next) }
  }

  fun moveReadingRuler(deltaYFraction: Float) {
    _uiState.update {
      it.copy(readingRulerOverlayYFraction = (it.readingRulerOverlayYFraction + deltaYFraction).coerceIn(0.12f, 0.85f))
    }
  }

  fun toggleMindMapPanel() {
    _uiState.update { cur ->
      val opening = !cur.showMindMapPanel
      if (opening) cur.closeAllSidePanels().copy(showMindMapPanel = true)
      else cur.copy(showMindMapPanel = false)
    }
  }

  fun addMindMapNode(
    title: String,
    excerpt: String,
    pageIndex: Int,
    parentId: String?,
    sourceWorldY: Float = 80f,
  ) {
    val node = MindMapNode(
      title = title,
      excerptText = excerpt,
      sourcePageIndex = pageIndex,
      sourceWorldY = sourceWorldY,
      parentId = parentId,
    )
    _uiState.update { it.copy(mindMapNodes = it.mindMapNodes + node) }
    persistDocument()
  }

  fun relinkBranch(id:String) {
    _uiState.update { st -> st.copy(mindMapNodes=st.mindMapNodes.map {
      if(it.id==id) it.copy(sourcePageIndex=st.currentPageIndex,sourceWorldY=0f) else it
    }) }
    persistDocument()
  }

  fun deleteMindMapNode(nodeId: String) {
    _uiState.update { it.copy(mindMapNodes = it.mindMapNodes.filterNot { n -> n.id == nodeId }) }
    persistDocument()
  }

  fun togglePopupMiniNote() {
    _uiState.update { it.copy(showPopupMiniNote = !it.showPopupMiniNote) }
  }

  fun updatePopupMiniNoteText(text: String) {
    _uiState.update { it.copy(popupMiniNoteText = text) }
  }

  fun insertPopupMiniNoteToPage() {
    val txt = _uiState.value.popupMiniNoteText.trim()
    if (txt.isEmpty()) return
    addTextBox(txt, Offset(240f, 200f))
    _uiState.update { it.copy(popupMiniNoteText = "", statusMessage = "ミニメモをページへ貼り付けました") }
  }

  fun toggleLiveCaptionPanel() {
    _uiState.update { it.copy(showLiveCaptionPanel = !it.showLiveCaptionPanel) }
  }

  fun toggleLiveSpeechListening() {
    if (_uiState.value.isSpeechListening) {
      liveSpeechTranscriber.stop()
    } else {
      liveSpeechTranscriber.start()
    }
  }

  fun clearLiveSpeechTranscript() {
    liveSpeechTranscriber.clear()
  }

  fun insertLiveSpeechToPage() {
    val txt = _uiState.value.liveSpeechTranscript.trim()
    if (txt.isEmpty()) return
    val pageId = _uiState.value.currentPage?.id ?: return
    addTextBox(txt, Offset(300f, 240f))
    val id = _uiState.value.selectedObjectId ?: return
    _uiState.update { it.copy(transcriptSave = "本文を保存中…") }
    val queued = persistenceQueue.trySend {
      val saved = try {
        repository.loadPageObjects(notebookId, pageId).textBoxes.any { it.id == id && it.text == txt }
      } catch (cancel: kotlinx.coroutines.CancellationException) { throw cancel }
      catch (_: Exception) { false }
      _uiState.update { it.copy(transcriptSave = if (saved) "本文に保存済み" else "保存を確認できません。文字起こしを残して再試行してください") }
    }
    if (queued.isFailure) _uiState.update { it.copy(transcriptSave = "保存できません。文字起こしをコピーしてください") }
  }

  fun summarizeLiveSpeechWithAi() {
    val txt = _uiState.value.liveSpeechTranscript.trim()
    val settings = _uiState.value.settings
    if (txt.isEmpty()) return
    viewModelScope.launch {
      _uiState.update { it.copy(isSummarizingSpeech = true) }
      GeminiApiClient.generateText(
        apiKey = settings.geminiApiKey,
        model = settings.geminiModel,
        prompt = "次の講義・会話文字起こしを重要ポイント3〜5項目で簡潔に要約してください:\n$txt",
      ).onSuccess { summary ->
        addStickyNote("AI文字起こし要約", summary, Offset(320f, 260f))
        _uiState.update { it.copy(isSummarizingSpeech = false, statusMessage = "AI要約を付箋として貼り付けました") }
      }.onFailure { err ->
        _uiState.update { it.copy(isSummarizingSpeech = false, statusMessage = err.message) }
      }
    }
  }

  fun setAmbientSoundMode(mode: AmbientSoundMode) {
    updateSettingsInline { it.copy(ambientSoundMode = mode) }
    ambientSoundEngine.setMode(mode, active = _uiState.value.pomodoro.isRunning)
  }

  fun exportEditableInkPdf(outputStream: OutputStream, onDone: (Boolean) -> Unit) {
    val doc = snapshotCurrentDocument() ?: return onDone(false)
    viewModelScope.launch {
      try {
        PdfAdvancedHelper.exportEditableInkAnnotationPdf(
          repository = repository,
          document = doc,
          outputStream = outputStream,
          context = getApplication<Application>().applicationContext,
        )
        onDone(true)
      } catch (e: Exception) {
        _uiState.update { it.copy(statusMessage = "編集可能/Ink PDF書き出し失敗: ${e.message}") }
        onDone(false)
      }
    }
  }

  fun toggleAiAgentSheet() {
    _uiState.update { it.copy(showAiAgentSheet = !it.showAiAgentSheet) }
  }

  fun sendAiAgentPrompt(userPrompt: String) {
    val st = _uiState.value
    val summary = "ノート=${st.meta?.title ?: ""}, ページ=${st.currentPageIndex + 1}/${st.pages.size}, ツール=${st.activeTool.name}"
    viewModelScope.launch {
      _uiState.update { it.copy(aiAgentRunning = true, aiAgentLog = it.aiAgentLog + "あなた: $userPrompt") }
      MyNoteAiAgent.runAgentTurn(
        apiKey = st.settings.geminiApiKey,
        model = st.settings.geminiModel,
        userPrompt = userPrompt,
        stateSummary = summary,
      ).onSuccess { res ->
        val logs = mutableListOf<String>()
        if (res.replyText.isNotBlank()) logs.add("AI: ${res.replyText}")
        res.actions.forEach { act ->
          when (act) {
            is AgentAction.InsertPage -> {
              val tmpl = act.templateName?.let { name -> PaperTemplate.entries.firstOrNull { it.name.equals(name, true) } }
              insertPageAt(act.afterCurrent, tmpl)
              logs.add("実行: ページを挿入しました")
            }
            is AgentAction.SelectTool -> {
              val tool = EditorTool.entries.firstOrNull { it.name.equals(act.toolName, true) } ?: EditorTool.PEN
              selectTool(tool)
              logs.add("実行: ツールを「${tool.label}」に切替")
            }
            is AgentAction.SetPenColor -> {
              addAndSelectColor(act.colorHex)
              logs.add("実行: ペン色を変更しました")
            }
            is AgentAction.CreateTable -> {
              addTable(act.rows, act.cols, Offset(260f, 220f))
              logs.add("実行: ${act.rows}×${act.cols}の表を作成しました")
            }
            is AgentAction.ToggleAllTapes -> {
              toggleAllTapesReveal()
              logs.add("実行: 暗記テープを一括切替しました")
            }
            is AgentAction.StartPomodoro -> {
              resetTimer(act.minutes)
              if (!_uiState.value.pomodoro.isVisible) toggleTimerVisible()
              if (!_uiState.value.pomodoro.isRunning) toggleTimerRunning()
              logs.add("実行: ${act.minutes}分タイマーを開始しました")
            }
            is AgentAction.OpenMiniBrowser -> {
              openWebSearch(act.queryOrUrl)
              logs.add("実行: 分割ミニブラウザを開きました")
            }
            is AgentAction.GenerateSvgStamp -> {
              generateAiSvgAndInsert(act.prompt, Offset(280f, 240f))
              logs.add("実行: 図解SVGスタンプ生成を開始しました")
            }
            is AgentAction.SwitchLayoutMode -> {
              val m = PageLayoutMode.entries.firstOrNull { it.name.equals(act.modeName, true) }
                ?: PageLayoutMode.VERTICAL_CONTINUOUS
              setPageLayoutMode(m)
              logs.add("実行: レイアウトを「${m.displayName}」に切替")
            }
            is AgentAction.DeleteCurrentPage -> {
              _uiState.update { it.copy(pendingAgentDeletePageConfirm = true) }
              logs.add("確認待ち: 現在ページの削除確認を表示中")
            }
          }
        }
        _uiState.update { it.copy(aiAgentRunning = false, aiAgentLog = it.aiAgentLog + logs) }
      }.onFailure { err ->
        _uiState.update {
          it.copy(aiAgentRunning = false, aiAgentLog = it.aiAgentLog + "エラー: ${err.message}")
        }
      }
    }
  }

  fun confirmPendingAgentDeletePage() {
    _uiState.update { it.copy(pendingAgentDeletePageConfirm = false) }
    deletePage(_uiState.value.currentPageIndex)
  }

  fun cancelPendingAgentDeletePage() {
    _uiState.update { it.copy(pendingAgentDeletePageConfirm = false) }
  }

  // ============================================================================================
  // MyNote v3.4 Feature Controllers (Waves 2–4)
  // ============================================================================================

  fun printCurrentNotebook(context: Context, pageIndices: Set<Int>? = null, hideAnswers: Boolean = true) {
    val doc = snapshotCurrentDocument() ?: return
    MyNotePrintHelper.printNotebook(
      context = context,
      repository = repository,
      document = doc,
      exportOptions = com.mynote.app.data.protectedHandout(hideAnswers),
      selectedPageIndices = pageIndices,
    ) { ok, err ->
      if (!ok && !err.isNullOrBlank()) {
        reportStatus("印刷エラー: $err")
      }
    }
  }

  fun setCurrentPagePdfOpacity(opacity: Float) {
    val st = _uiState.value
    val idx = st.currentPageIndex
    val page = st.pages.getOrNull(idx) ?: return
    val clamped = opacity.coerceIn(0.1f, 1f)
    val nextPages = st.pages.toMutableList().apply { set(idx, page.copy(pdfOpacity = clamped)) }
    _uiState.update { it.copy(pages = nextPages, statusMessage = "PDF透明度 ${(clamped * 100).toInt()}%") }
    persistDocument()
  }

  fun autoTrimCurrentPdfPage(allPages: Boolean = false) {
    val st = _uiState.value
    val meta = st.meta ?: return
    viewModelScope.launch {
      val indices = if (allPages) st.pages.indices.toList() else listOf(st.currentPageIndex)
      var trimmedCount = 0
      val nextPages = st.pages.toMutableList()
      for (idx in indices) {
        val page = nextPages.getOrNull(idx) ?: continue
        val objs = if (idx == st.currentPageIndex) st.pageObjects else repository.loadPageObjects(notebookId, page.id)
        val resolved = PdfHelper.resolvePagePdfSource(null, repository, notebookId, page, objs) ?: continue
        val trimmedMargin = PdfAdvancedHelper.detectAutoTrimMarginDp(
          pdfFile = resolved.first,
          pdfPageIndex = resolved.second,
          pageWidthDp = page.effectiveWidthDp,
          pageHeightDp = page.effectiveHeightDp,
        )
        if (idx == st.currentPageIndex) {
          updatePageMargin(trimmedMargin)
          nextPages[idx] = _uiState.value.pages[idx]
        } else {
          nextPages[idx] = page.copy(margin = trimmedMargin)
        }
        trimmedCount++
      }
      if (allPages && trimmedCount > 0) {
        _uiState.update { it.copy(pages = nextPages) }
        persistDocument()
      }
      reportStatus(if (trimmedCount > 0) "${trimmedCount}ページの余白を自動トリミングしました" else "トリミング対象のPDFがありません")
    }
  }

  fun expandSelectedPageSideMargin(extraRightDp: Float = 220f) {
    val page = _uiState.value.currentPage ?: return
    val curM = page.margin
    val nextRight = (curM.rightDp + extraRightDp).coerceIn(0f, 400f)
    updatePageMargin(curM.copy(rightDp = nextRight))
    reportStatus("このページの右余白を拡張しました")
  }

  fun toggleHideAllAnnotations() {
    _uiState.update {
      val next = !it.hideAllAnnotations
      it.copy(
        hideAllAnnotations = next,
        statusMessage = if (next) "PDF注釈を一時非表示にしました（元PDF確認中）" else "注釈表示を戻しました",
      )
    }
  }

  fun importExternalAnnotationsOnCurrentPage() {
    val st = _uiState.value
    val meta = st.meta ?: return
    val page = st.currentPage ?: return
    viewModelScope.launch {
      val resolved = PdfHelper.resolvePagePdfSource(null, repository, notebookId, page, st.pageObjects)
      if (resolved == null) {
        reportStatus("PDFページが見つかりません")
        return@launch
      }
      val imported = PdfAdvancedHelper.importExternalPdfAnnotations(
        pdfFile = resolved.first,
        pdfPageIndex = resolved.second,
        pageWidthDp = page.effectiveWidthDp,
        pageHeightDp = page.effectiveHeightDp,
      )
      val total = imported.highlights.size + imported.stickyNotes.size + imported.textBoxes.size
      if (total == 0) {
        reportStatus("取り込み可能な既存PDF注釈が見つかりませんでした")
        return@launch
      }
      val curObjs = _uiState.value.pageObjects
      val ox = page.margin.leftDp
      val oy = page.margin.topDp
      val nextObjs = curObjs.copy(
        pdfHighlights = curObjs.pdfHighlights + imported.highlights.map { h ->
          h.copy(rectLeftDp = h.rectLeftDp + ox, rectTopDp = h.rectTopDp + oy, rectRightDp = h.rectRightDp + ox, rectBottomDp = h.rectBottomDp + oy)
        },
        stickyNotes = curObjs.stickyNotes + imported.stickyNotes.map { sn -> sn.copy(x = sn.x + ox, y = sn.y + oy) },
        textBoxes = curObjs.textBoxes + imported.textBoxes.map { tb -> tb.copy(x = tb.x + ox, y = tb.y + oy) },
      )
      updateAndPersistObjects(page.id, nextObjs)
      reportStatus("PDF注釈 ${total}件（ハイライト/付箋/テキスト）を取り込みました")
    }
  }

  fun mergeExternalPdfIntoNotebook(context: Context, uri: Uri) {
    val st = _uiState.value
    if (st.meta == null) return
    viewModelScope.launch {
      val extPdfName = "merge_src_${UUID.randomUUID()}.pdf"
      val extFile = repository.getPdfSourceFile(notebookId, extPdfName)
      val addedPages = try { importPdfPages(context,uri,extFile) } catch (cancel: kotlinx.coroutines.CancellationException) { throw cancel }
        catch (_: Exception) {
          extFile.delete()
          reportStatus("PDFを追加できません。原稿は変更していません。空き容量とファイルを確認してください")
          return@launch
        }
      if (addedPages.isEmpty()) {
        reportStatus("結合PDFにページがありませんでした")
        return@launch
      }
      _uiState.update { it.copy(pages = it.pages + addedPages, statusMessage = "PDF ${addedPages.size}ページを結合追加しました") }
      persistDocument()
    }
  }

  private suspend fun originalPdf(state: EditorUiState): File? {
    val page = state.currentPage ?: return null
    // A text-edit preview contains only one page, even for a multi-page source.
    return PdfHelper.resolvePagePdfSource(null, repository, notebookId, page, state.pageObjects)?.first
  }

  suspend fun sourcePageCount(): Int = withContext(Dispatchers.IO) {
    try {
      val file = originalPdf(_uiState.value) ?: return@withContext 0
      android.os.ParcelFileDescriptor.open(file, android.os.ParcelFileDescriptor.MODE_READ_ONLY).use { fd ->
        android.graphics.pdf.PdfRenderer(fd).use { it.pageCount }
      }
    } catch (e: kotlinx.coroutines.CancellationException) {
      throw e
    } catch (_: Exception) { 0 }
  }

  fun extractPagesToPdf(context: Context, oneBasedPages: List<Int>, uri: android.net.Uri) {
    val state = _uiState.value
    viewModelScope.launch {
      try {
        val count = withContext(Dispatchers.IO) {
          val source = originalPdf(state) ?: throw java.io.IOException()
          val temp = File.createTempFile("extract_", ".pdf", context.cacheDir)
          try {
            val n = PdfAdvancedHelper.extractPdfPages(source, oneBasedPages, temp)
            if (n <= 0 || n != oneBasedPages.size) throw java.io.IOException()
            val output = context.contentResolver.openOutputStream(uri) ?: throw java.io.IOException()
            output.use { out -> temp.inputStream().use { it.copyTo(out) } }
            n
          } finally {
            temp.delete()
          }
        }
        reportStatus("${count}ページを抽出PDFとして保存しました")
      } catch (e: kotlinx.coroutines.CancellationException) {
        throw e
      } catch (_: Exception) {
        reportStatus("抽出できませんでした。元のPDFと保存先の空き容量をご確認ください")
      }
    }
  }

  fun addPdfHighlight(
    leftDp: Float,
    topDp: Float,
    rightDp: Float,
    bottomDp: Float,
    style: PdfHighlightStyle = PdfHighlightStyle.HIGHLIGHT,
    colorHex: Long = 0x80FFF176L,
    extractedText: String = "",
  ) {
    val st = _uiState.value
    val page = st.currentPage ?: return
    val hl = PdfHighlightItem(
      rectLeftDp = leftDp,
      rectTopDp = topDp,
      rectRightDp = rightDp,
      rectBottomDp = bottomDp,
      colorHex = colorHex,
      style = style,
      extractedText = extractedText,
    )
    updateAndPersistObjects(page.id, st.pageObjects.copy(pdfHighlights = st.pageObjects.pdfHighlights + hl))
  }

  fun openPdfHighlightPopup(item: PdfHighlightItem) {
    _uiState.update { it.copy(activePdfHighlightPopup = item) }
  }

  fun dismissPdfHighlightPopup() {
    _uiState.update { it.copy(activePdfHighlightPopup = null) }
  }

  fun deletePdfHighlight(id: String) {
    val st = _uiState.value
    val page = st.currentPage ?: return
    val next = st.pageObjects.copy(pdfHighlights = st.pageObjects.pdfHighlights.filterNot { it.id == id })
    _uiState.update { it.copy(activePdfHighlightPopup = null) }
    updateAndPersistObjects(page.id, next)
  }

  fun lookupOrTranslateHighlight(item: PdfHighlightItem, mode: String) {
    val st = _uiState.value
    val page = st.currentPage ?: return
    val src = item.extractedText.ifBlank { "選択箇所 (${item.rectLeftDp.toInt()}, ${item.rectTopDp.toInt()})" }
    if (mode == "MINDMAP") {
      addMindMapNode(
        title = src.take(28),
        excerpt = src,
        pageIndex = st.currentPageIndex,
        parentId = null,
        sourceWorldY = item.rectTopDp,
      )
      _uiState.update { it.closeAllSidePanels().copy(activePdfHighlightPopup = null, showMindMapPanel = true, statusMessage = "マインドマップへ抜粋しました") }
      return
    }
    viewModelScope.launch {
      _uiState.update { it.copy(aiBusy = true) }
      val prompt = when (mode) {
        "DICT" -> "次の英単語・表現を学習辞書形式で解説（品詞・発音ヒント・意味・例文1つ）してください:\n$src"
        "ASK" -> "次の学術記述を初学者にもわかるように要点解説してください:\n$src"
        else -> "次の文を自然な日本語に翻訳してください:\n$src"
      }
      GeminiApiClient.generateText(st.settings.geminiApiKey, st.settings.geminiModel, prompt)
        .onSuccess { reply ->
          val updatedHl = item.copy(
            translatedText = if (mode == "TRANSLATE") reply else item.translatedText,
            dictionaryNote = if (mode != "TRANSLATE") reply else item.dictionaryNote,
          )
          val curObjs = _uiState.value.pageObjects
          val nextObjs = curObjs.copy(pdfHighlights = curObjs.pdfHighlights.map { if (it.id == item.id) updatedHl else it })
          _uiState.update { it.copy(aiBusy = false, activePdfHighlightPopup = updatedHl) }
          updateAndPersistObjects(page.id, nextObjs)
        }.onFailure { err ->
          _uiState.update { it.copy(aiBusy = false, statusMessage = err.message) }
        }
    }
  }

  fun createReferenceLinkFromHighlightOrSelection(label: String, excerpt: String) {
    val st = _uiState.value
    val page = st.currentPage ?: return
    val worldY = st.activePdfHighlightPopup?.rectTopDp
      ?: st.selectedStrokeBoundsWorld?.top
      ?: 120f
    val link = PdfReferenceLink(
      label = label.ifBlank { excerpt.take(20).ifBlank { "PDF参照" } },
      sourcePageIndex = st.currentPageIndex,
      sourceWorldY = worldY,
      excerptText = excerpt,
    )
    updateAndPersistObjects(page.id, st.pageObjects.copy(referenceLinks = st.pageObjects.referenceLinks + link))
    _uiState.update {
      it.copy(
        activePdfHighlightPopup = null,
        showPopupMiniNote = true,
        popupMiniNoteText = buildString {
          appendLine("[参照: p.${st.currentPageIndex + 1} ${link.label}]")
          if (excerpt.isNotBlank()) appendLine(excerpt)
        },
        statusMessage = "参照リンク付きポップアップメモを作成しました",
      )
    }
  }

  fun openReferencePreview(link: PdfReferenceLink) {
    _uiState.update { it.copy(activeReferencePreview = link) }
  }

  fun dismissReferencePreview() {
    _uiState.update { it.copy(activeReferencePreview = null) }
  }

  fun jumpToReferenceLink(link: PdfReferenceLink) {
    _uiState.update { it.copy(activeReferencePreview = null) }
    selectPage(link.sourcePageIndex, forceReload = false)
    reportStatus("参照元 p.${link.sourcePageIndex + 1} へジャンプしました")
  }

  fun handleActionEntityTap(context: Context, entity: DetectedActionEntity) {
    val intent = when (entity.type) {
      ActionEntityType.URL -> Intent(Intent.ACTION_VIEW, Uri.parse(entity.normalizedValue))
      ActionEntityType.EMAIL -> Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:${entity.normalizedValue}"))
      ActionEntityType.PHONE -> Intent(Intent.ACTION_DIAL, Uri.parse("tel:${entity.normalizedValue}"))
      ActionEntityType.CALENDAR_EVENT -> Intent(Intent.ACTION_INSERT).apply {
        data = CalendarContract.Events.CONTENT_URI
        putExtra(CalendarContract.Events.TITLE, entity.matchedText)
        entity.eventStartMillis?.let { start ->
          putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, start)
          putExtra(CalendarContract.EXTRA_EVENT_END_TIME, start + 3_600_000L)
        }
      }
      ActionEntityType.MAP_ADDRESS -> Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=${Uri.encode(entity.normalizedValue)}"))
    }.apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
    runCatching { context.startActivity(intent) }
      .onFailure { reportStatus("対応アプリを起動できませんでした: ${entity.matchedText}") }
  }

  fun toggleTranslationOverlayVisible() {
    _uiState.update {
      val next = !it.showTranslationOverlay
      it.copy(
        showTranslationOverlay = next,
        statusMessage = if (next) "日本語翻訳オーバーレイを表示中" else "原文表示へ切り替えました",
      )
    }
  }

  fun translateCurrentPdfPageOverlay() = translatePdfPagesInternal(allPages = false)
  fun translateAllPdfPagesOverlay() = translatePdfPagesInternal(allPages = true)

  private fun translatePdfPagesInternal(allPages: Boolean) {
    val st = _uiState.value
    val meta = st.meta ?: return
    val indices = if (allPages) st.pages.indices.toList() else listOf(st.currentPageIndex)
    viewModelScope.launch {
      _uiState.update { it.copy(isTranslatingPage = true, statusMessage = "PDFテキストを抽出・翻訳中...") }
      var translatedPages = 0
      for (idx in indices) {
        val page = st.pages.getOrNull(idx) ?: continue
        val pageObjs = if (idx == st.currentPageIndex) st.pageObjects else repository.loadPageObjects(notebookId, page.id)
        val resolved = PdfHelper.resolvePagePdfSource(null, repository, notebookId, page, pageObjs) ?: continue
        val paragraphs = PdfDirectTextEditor.extractParagraphs(resolved.first, resolved.second)
        if (paragraphs.isEmpty()) continue
        val combined = paragraphs.take(12).mapIndexed { i, p -> "[#${i + 1}] ${p.text.trim()}" }.joinToString("\n")
        val aiRes = GeminiApiClient.generateText(
          apiKey = st.settings.geminiApiKey,
          model = st.settings.geminiModel,
          prompt = "以下のPDF段落 [#1], [#2]... をそれぞれ簡潔な日本語に翻訳し、必ず同じ `[#番号] 訳文` 形式で返してください:\n$combined",
        )
        val rawReply = aiRes.getOrNull() ?: continue
        val map = mutableMapOf<Int, String>()
        Regex("""\[#(\d+)]\s*(.+)""").findAll(rawReply).forEach { m ->
          val num = m.groupValues[1].toIntOrNull() ?: return@forEach
          map[num] = m.groupValues[2].trim()
        }
        val overlays = paragraphs.take(12).mapIndexedNotNull { i, p ->
          val ja = map[i + 1] ?: return@mapIndexedNotNull null
          val sx = page.effectiveWidthDp / p.pageWidthPt.coerceAtLeast(1f)
          val sy = page.effectiveHeightDp / p.pageHeightPt.coerceAtLeast(1f)
          PdfTranslationOverlayItem(
            leftDp = page.margin.leftDp + p.leftPt * sx,
            topDp = page.margin.topDp + p.topPt * sy,
            widthDp = ((p.rightPt - p.leftPt) * sx).coerceIn(100f, page.effectiveWidthDp * 0.9f),
            heightDp = ((p.bottomPt - p.topPt) * sy).coerceAtLeast(28f),
            originalText = p.text,
            translatedText = ja,
          )
        }
        if (overlays.isNotEmpty()) {
          mutatePageObjectsForPage(idx, persist = true) { objs -> objs.copy(pageTranslations = overlays) }
          translatedPages++
        }
      }
      _uiState.update {
        it.copy(
          isTranslatingPage = false,
          showTranslationOverlay = true,
          statusMessage = if (translatedPages > 0) "${translatedPages}ページのPDF訳文オーバーレイを生成しました" else "翻訳対象のテキストPDF段落が見つかりませんでした",
        )
      }
    }
  }

  fun openImageCrop(imageId: String) {
    _uiState.update { it.copy(croppingImageId = imageId) }
  }

  fun dismissImageCrop() {
    _uiState.update { it.copy(croppingImageId = null) }
  }

  fun applyImageCrop(imageId: String, polygon: List<NormalizedPoint>) {
    val pageId = _uiState.value.currentPage?.id ?: return
    val next = _uiState.value.pageObjects.copy(
      images = _uiState.value.pageObjects.images.map { img ->
        if (img.id == imageId) img.copy(cropPolygon = polygon) else img
      },
    )
    _uiState.update { it.copy(croppingImageId = null) }
    updateAndPersistObjects(pageId, next)
    reportStatus("画像を切り抜きました")
  }

  fun resetImageCrop(imageId: String) = applyImageCrop(imageId, emptyList())

  fun ocrImageToTextBoxOrClipboard(context: Context, imageId: String) {
    val st = _uiState.value
    val img = st.pageObjects.images.firstOrNull { it.id == imageId } ?: return
    val file = repository.resolveMediaFile(notebookId, img.fileName)
    if (!file.exists()) return
    viewModelScope.launch {
      _uiState.update { it.copy(aiBusy = true) }
      val bmp = withContext(Dispatchers.IO) { BitmapFactory.decodeFile(file.absolutePath) }
      if (bmp == null) {
        _uiState.update { it.copy(aiBusy = false, statusMessage = "画像のデコードに失敗しました") }
        return@launch
      }
      val res = try {
        GeminiApiClient.analyzePageImage(
          apiKey = st.settings.geminiApiKey,
          model = st.settings.geminiModel,
          bitmap = bmp,
          instruction = "画像内の文字を正確に文字起こししてテキストのみ出力してください。",
        )
      } finally {
        bmp.recycle()
      }
      res.onSuccess { extracted ->
        val clean = extracted.trim()
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        cm?.setPrimaryClip(ClipData.newPlainText("MyNote Image OCR", clean))
        addTextBox(clean, Offset(img.x + 20f, img.y + img.heightDp + 24f))
        _uiState.update { it.copy(aiBusy = false, statusMessage = "画像内テキストをOCRコピー＆テキスト貼付しました") }
      }.onFailure { err ->
        _uiState.update { it.copy(aiBusy = false, statusMessage = err.message) }
      }
    }
  }

  fun snipPdfRegionToClipboard(context: Context) = copyLassoAsPngToClipboard(context)

  fun copyLassoAsPngToClipboard(context: Context) {
    val st = _uiState.value
    val meta = st.meta ?: return
    val page = st.currentPage ?: return
    val bounds = st.selectedStrokeBoundsWorld ?: return
    viewModelScope.launch {
      val bmp = PdfHelper.renderRegionToBitmap(repository, notebookId, meta, page, bounds)
      val uri = withContext(Dispatchers.IO) {
        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        val outFile = File(dir, "snip_${System.currentTimeMillis()}.png")
        outFile.outputStream().use { out -> bmp.compress(Bitmap.CompressFormat.PNG, 96, out) }
        bmp.recycle()
        FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", outFile)
      }
      val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
      cm?.setPrimaryClip(ClipData.newUri(context.contentResolver, "MyNote Clip", uri))
      reportStatus("選択範囲のPNG画像をクリップボードへコピーしました")
    }
  }

  fun toggleFreeMediaSheet() {
    _uiState.update { it.copy(showFreeMediaSheet = !it.showFreeMediaSheet) }
  }

  fun insertImageBytesToCurrentPage(bytes: ByteArray, caption: String = "") {
    val st = _uiState.value
    val pageId = st.currentPage?.id ?: return
    viewModelScope.launch {
      val fileName = "media_${System.currentTimeMillis()}.png"
      val file = repository.getMediaFile(notebookId, fileName)
      val dims = withContext(Dispatchers.IO) {
        file.outputStream().use { it.write(bytes) }
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, opts)
        if (opts.outWidth > 0 && opts.outHeight > 0) {
          val w = 280f
          val h = (w * opts.outHeight / opts.outWidth).coerceIn(100f, 520f)
          w to h
        } else 260f to 180f
      }
      val img = ImageItem(
        fileName = fileName,
        x = 120f,
        y = 140f,
        widthDp = dims.first,
        heightDp = dims.second,
        caption = caption,
      )
      _uiState.update { it.copy(showFreeMediaSheet = false) }
      updateAndPersistObjects(_uiState.value.currentPage?.id ?: pageId, _uiState.value.pageObjects.copy(images = _uiState.value.pageObjects.images + img), selectObjectId = img.id)
      reportStatus("フリー素材をページへ挿入しました")
    }
  }

  fun saveMediaApiKey(provider: String, key: String) {
    val clean = key.trim()
    updateSettingsInline {
      when (provider.uppercase(Locale.ROOT)) {
        "GIPHY" -> it.copy(mediaSearchGiphyKey = clean)
        "UNSPLASH" -> it.copy(mediaSearchUnsplashKey = clean)
        "PIXABAY" -> it.copy(mediaSearchPixabayKey = clean)
        "PEXELS" -> it.copy(mediaSearchPexelsKey = clean)
        else -> it
      }
    }
    reportStatus("$provider APIキーを保存しました")
  }

  fun openImmersiveReader() {
    val st = _uiState.value
    val meta = st.meta ?: return
    val page = st.currentPage ?: return
    viewModelScope.launch {
      val lines = mutableListOf<String>()
      st.pageObjects.pageTranslations.forEach { if (it.translatedText.isNotBlank()) lines += it.translatedText }
      st.pageObjects.textBoxes.forEach { if (it.text.isNotBlank()) lines += it.text }
      st.pageObjects.stickyNotes.forEach { if (it.body.isNotBlank()) lines += "${it.title}: ${it.body}" }
      val resolved = PdfHelper.resolvePagePdfSource(null, repository, notebookId, page, st.pageObjects)
      if (resolved != null) {
        PdfDirectTextEditor.extractParagraphs(resolved.first, resolved.second).forEach { p ->
          if (p.text.isNotBlank()) lines += p.text.trim()
        }
      }
      if (lines.isEmpty()) {
        val strokes = st.layerStrokes.values.flatten()
        if (strokes.isNotEmpty()) {
          val ocr = HandwritingRecognizer.recognizeStrokes(strokes, "ja").getOrNull().orEmpty().trim()
          if (ocr.isNotBlank()) lines += ocr
        }
      }
      if (lines.isEmpty()) {
        lines += "このページには読み上げ可能なテキストがありません。"
      }
      immersiveReaderManager.openWithLines(lines)
    }
  }

  fun immersivePlayPause() = immersiveReaderManager.playPause()
  fun immersivePrev() = immersiveReaderManager.prevLine()
  fun immersiveNext() = immersiveReaderManager.nextLine()
  fun immersiveSelectLine(index: Int) = immersiveReaderManager.speakLine(index)
  fun immersiveSetRate(rate: Float) = immersiveReaderManager.setSpeechRate(rate)
  fun closeImmersiveReader() = immersiveReaderManager.close()

  fun setEraserFilter(filter: EraserFilter) {
    _uiState.update { it.copy(eraserFilter = filter, activeTool = EditorTool.ERASER) }
  }

  fun setLassoFilter(filter: LassoFilter) {
    _uiState.update { it.copy(lassoFilter = filter, activeTool = EditorTool.LASSO) }
  }

  fun toggleEraserPressureSensitive() {
    val next = !_uiState.value.settings.pressureEraseEnabled
    updateSettingsInline { it.copy(pressureEraseEnabled = next) }
    reportStatus(if (next) "筆圧連動消しゴムを有効にしました" else "固定サイズ消しゴムにしました")
  }

  fun recolorLassoSelectionWithActivePen() {
    val st = _uiState.value
    val activeColor = st.currentSlot.colorHex
    restyleSelectedStrokesToActivePen()
    if (st.selectedObjectIds.isNotEmpty()) {
      val pageId = st.currentPage?.id ?: return
      val nextShapes = st.pageObjects.shapes.map { s ->
        if (s.id in st.selectedObjectIds) s.copy(strokeColorHex = activeColor) else s
      }
      val nextText = st.pageObjects.textBoxes.map { tb ->
        if (tb.id in st.selectedObjectIds) tb.copy(textColorHex = activeColor) else tb
      }
      updateAndPersistObjects(pageId, st.pageObjects.copy(shapes = nextShapes, textBoxes = nextText))
    }
  }

  fun eyedropperPickFromStrokeAt(worldPos: Offset): Boolean {
    val st = _uiState.value
    val pt = MutableVec(worldPos.x, worldPos.y)
    val hit = st.layerStrokes[st.activeLayerId].orEmpty().asReversed().firstOrNull { ts ->
      ts.stroke.shape.intersects(pt, AffineTransform.IDENTITY)
    } ?: return false
    val b = hit.stroke.brush
    val familyTool = when (b.family) {
      StockBrushes.pressurePen() -> PenToolType.FOUNTAIN_PEN
      StockBrushes.highlighter() -> PenToolType.HIGHLIGHTER
      StockBrushes.dashedLine() -> PenToolType.DASHED_PEN
      else -> PenToolType.BALLPOINT
    }
    val argbLong = b.composeColor.toArgb().toLong() and 0xFFFFFFFFL
    updateSelectedPenSlot(
      toolType = familyTool,
      colorHex = (0xFFL shl 24) or (argbLong and 0xFFFFFFL),
      sizeDp = b.size,
      alpha = b.composeColor.alpha.coerceIn(0.05f, 1f),
    )
    reportStatus("ブラシ設定（${familyTool.displayName} / 太さ${b.size.toInt()}dp）をスポイト抽出しました")
    return true
  }

  fun groupLassoSelection() {
    val st = _uiState.value
    val pageId = st.currentPage?.id ?: return
    if (st.selectedStrokeIndices.isEmpty() && st.selectedObjectIds.isEmpty()) return
    val newGroupId = "grp_${UUID.randomUUID()}"
    val strokes = st.layerStrokes[st.activeLayerId].orEmpty()
    val updatedStrokes = strokes.editSelected(st.selectedStrokeIndices) { it.copy(groupId = newGroupId) }
    val objs = st.pageObjects
    val updatedObjs = objs.copy(
      shapes = objs.shapes.map { if (it.id in st.selectedObjectIds) it.copy(groupId = newGroupId) else it },
      images = objs.images.map { if (it.id in st.selectedObjectIds) it.copy(groupId = newGroupId) else it },
      textBoxes = objs.textBoxes.map { if (it.id in st.selectedObjectIds) it.copy(groupId = newGroupId) else it },
      stickyNotes = objs.stickyNotes.map { if (it.id in st.selectedObjectIds) it.copy(groupId = newGroupId) else it },
      tables = objs.tables.map { if (it.id in st.selectedObjectIds) it.copy(groupId = newGroupId) else it },
      tapes = objs.tapes.map { if (it.id in st.selectedObjectIds) it.copy(groupId = newGroupId) else it },
    )
    _uiState.update { cur ->
      val nextMap = cur.layerStrokes + (st.activeLayerId to updatedStrokes)
      cur.copy(layerStrokes = nextMap, stripLayerStrokes = cur.stripLayerStrokes + (pageId to nextMap))
    }
    persistLayer(pageId, st.activeLayerId, updatedStrokes)
    updateAndPersistObjects(pageId, updatedObjs)
    reportStatus("選択要素をグループ化しました")
  }

  fun groupSingleObjectWithNearby(kind: CanvasObjectKind, id: String) {
    val st = _uiState.value
    val pageId = st.currentPage?.id ?: return
    val objs = st.pageObjects
    val grpId = "grp_${UUID.randomUUID()}"
    val next = when (kind) {
      CanvasObjectKind.IMAGE -> objs.copy(images = objs.images.map { if (it.id == id) it.copy(groupId = grpId) else it })
      CanvasObjectKind.SHAPE -> objs.copy(shapes = objs.shapes.map { if (it.id == id) it.copy(groupId = grpId) else it })
      CanvasObjectKind.TEXT_BOX -> objs.copy(textBoxes = objs.textBoxes.map { if (it.id == id) it.copy(groupId = grpId) else it })
      CanvasObjectKind.STICKY_NOTE -> objs.copy(stickyNotes = objs.stickyNotes.map { if (it.id == id) it.copy(groupId = grpId) else it })
      CanvasObjectKind.TABLE -> objs.copy(tables = objs.tables.map { if (it.id == id) it.copy(groupId = grpId) else it })
      CanvasObjectKind.TAPE -> objs.copy(tapes = objs.tapes.map { if (it.id == id) it.copy(groupId = grpId) else it })
    }
    updateAndPersistObjects(pageId, next)
    reportStatus("グループ属性を付与しました")
  }

  fun toggleAnchorInkToImage(imageId: String) {
    val st = _uiState.value
    val pageId = st.currentPage?.id ?: return
    val img = st.pageObjects.images.firstOrNull { it.id == imageId } ?: return
    val strokes = st.layerStrokes[st.activeLayerId].orEmpty()
    val hasExisting = strokes.any { it.anchorImageId == imageId }
    var count = 0
    val nextStrokes = strokes.map { ts ->
      if (hasExisting) {
        if (ts.anchorImageId == imageId) {
          count++
          ts.copy(anchorImageId = null)
        } else ts
      } else {
        val box = ts.stroke.shape.computeBoundingBox()
        val overlaps = box != null &&
          box.xMax >= img.x && box.xMin <= img.x + img.widthDp &&
          box.yMax >= img.y && box.yMin <= img.y + img.heightDp
        if (overlaps) {
          count++
          ts.copy(anchorImageId = imageId)
        } else ts
      }
    }
    if (count == 0) {
      reportStatus("画像上に重なる手書きが見つかりませんでした")
      return
    }
    _uiState.update { cur ->
      val nextMap = cur.layerStrokes + (st.activeLayerId to nextStrokes)
      cur.copy(layerStrokes = nextMap, stripLayerStrokes = cur.stripLayerStrokes + (pageId to nextMap))
    }
    persistLayer(pageId, st.activeLayerId, nextStrokes)
    pushCurrentPageSnapshot()
    reportStatus(if (hasExisting) "画像との手書き連動を解除しました" else "画像上の手書き${count}画を紐付けました")
  }

  fun openAlignSheet() {
    _uiState.update { it.copy(showAlignSheet = true) }
  }

  fun dismissAlignSheet() {
    _uiState.update { it.copy(showAlignSheet = false) }
  }

  fun alignPageObjects(mode: ObjectAlignMode,reference:Int=0) {
    val st = _uiState.value
    val pageId = st.currentPage?.id ?: return
    val bounds = ObjectLayoutHelper.collectBounds(st.pageObjects, targetIds = st.selectedObjectIds)
    val deltas = ObjectLayoutHelper.computeAlignDeltas(bounds, mode,st.alignBox(reference,bounds,mode))
    if (deltas.isEmpty()) {
      reportStatus("整列には2つ以上（均等配置は3つ以上）のオブジェクトが必要です")
      return
    }
    val next = ObjectLayoutHelper.applyDeltas(st.pageObjects, deltas)
    _uiState.update { it.copy(showAlignSheet = false) }
    updateAndPersistObjects(pageId, next)
    reportStatus("オブジェクトを${mode.label}しました")
  }

  fun flipObject(kind: CanvasObjectKind, id: String, horizontal: Boolean) {
    val st = _uiState.value
    val pageId = st.currentPage?.id ?: return
    if (kind == CanvasObjectKind.SHAPE) {
      val next = st.pageObjects.copy(
        shapes = st.pageObjects.shapes.map { s ->
          if (s.id == id) ObjectLayoutHelper.flipShape(s, horizontal) else s
        },
      )
      updateAndPersistObjects(pageId, next)
      reportStatus(if (horizontal) "図形を左右反転しました" else "図形を上下反転しました")
    }
  }

  fun saveTextBoxAsDefaultStyle(tb: TextBoxItem) {
    val style = TextBoxDefaultStyle(
      fontSizeSp = tb.fontSizeSp,
      textColorHex = tb.textColorHex,
      backgroundColorHex = tb.backgroundColorHex,
      isBold = tb.isBold,
      textAlign = tb.textAlign,
      isVerticalText = tb.isVerticalText,
      isRtl = tb.isRtl,
      lineSpacingMultiplier = tb.lineSpacingMultiplier,
      decorationUnderline = tb.decorationUnderline,
      underlineColorHex = tb.underlineColorHex,
    )
    updateSettingsInline { it.copy(textBoxDefaultStyle = style) }
    reportStatus("現在のテキスト書式を既定スタイルとして保存しました")
  }

  fun toggleCurrentPageOrientation() {
    val st = _uiState.value
    val idx = st.currentPageIndex
    val page = st.pages.getOrNull(idx) ?: return
    val swapped = page.copy(widthDp = page.heightDp, heightDp = page.widthDp)
    val nextPages = st.pages.toMutableList().apply { set(idx, swapped) }
    _uiState.update { it.copy(pages = nextPages, statusMessage = "ページの縦横向きを切り替えました") }
    persistDocument()
  }

  fun insertMultipleBlankPages(count: Int, template: PaperTemplate? = null) =
    insertPageAt(true,template,count = count.coerceIn(1,500))

  fun copyCurrentPageToNotebook(targetNotebookId: String) {
    val st = _uiState.value
    val page = st.currentPage ?: return
    viewModelScope.launch {
      val ok = try {
        waitForPageWrites()
        repository.copyPageToNotebook(notebookId, page.id, targetNotebookId)
      } catch (cancel: kotlinx.coroutines.CancellationException) { throw cancel }
        catch (_: Exception) { false }
      reportStatus(if (ok) "別ノートへ現在ページをコピーしました" else "ページコピーに失敗しました")
    }
  }

  fun transferObjectAcrossStripPages(
    kind: CanvasObjectKind,
    id: String,
    targetPageIndex: Int,
    newLocalYDp: Float,
  ) {
    val st = _uiState.value
    val srcIdx = st.currentPageIndex
    if (targetPageIndex !in st.pages.indices || targetPageIndex == srcIdx) return
    val srcObjs = st.pageObjects
    when (kind) {
      CanvasObjectKind.IMAGE -> {
        val item = srcObjs.images.firstOrNull { it.id == id } ?: return
        mutatePageObjectsForPage(srcIdx, persist = true) { it.copy(images = it.images.filterNot { x -> x.id == id }) }
        mutatePageObjectsForPage(targetPageIndex, persist = true) { it.copy(images = it.images + item.copy(y = newLocalYDp.coerceAtLeast(10f))) }
      }
      CanvasObjectKind.TEXT_BOX -> {
        val item = srcObjs.textBoxes.firstOrNull { it.id == id } ?: return
        mutatePageObjectsForPage(srcIdx, persist = true) { it.copy(textBoxes = it.textBoxes.filterNot { x -> x.id == id }) }
        mutatePageObjectsForPage(targetPageIndex, persist = true) { it.copy(textBoxes = it.textBoxes + item.copy(y = newLocalYDp.coerceAtLeast(10f))) }
      }
      CanvasObjectKind.STICKY_NOTE -> {
        val item = srcObjs.stickyNotes.firstOrNull { it.id == id } ?: return
        mutatePageObjectsForPage(srcIdx, persist = true) { it.copy(stickyNotes = it.stickyNotes.filterNot { x -> x.id == id }) }
        mutatePageObjectsForPage(targetPageIndex, persist = true) { it.copy(stickyNotes = it.stickyNotes + item.copy(y = newLocalYDp.coerceAtLeast(10f))) }
      }
      else -> Unit
    }
    reportStatus("p.${targetPageIndex + 1}へオブジェクトを移動しました")
  }

  fun generateInteractiveQuizFromCurrentPage(fromLasso: Boolean = false) {
    val st = _uiState.value
    val meta = st.meta ?: return
    val page = st.currentPage ?: return
    viewModelScope.launch {
      _uiState.update { it.copy(aiBusy = true) }
      val bmp = if (fromLasso && st.selectedStrokeBoundsWorld != null) {
        PdfHelper.renderRegionToBitmap(repository, notebookId, meta, page, st.selectedStrokeBoundsWorld)
      } else {
        PdfHelper.renderPageToBitmap(repository, notebookId, meta, page, scalePxPerDp = 1.2f, includeTapes = false)
      }
      val prompt = """
        この学習ページの内容から4択または穴埋めクイズを5問作成してください。必ずJSON配列のみで出力してください:
        [{"question":"質問","options":["A","B","C","D"],"correctAnswer":"A","explanation":"短い解説","isFillInBlank":false}]
      """.trimIndent()
      val aiText = try {
        GeminiApiClient.analyzePageImage(st.settings.geminiApiKey, st.settings.geminiModel, bmp, prompt).getOrNull()
      } finally {
        bmp.recycle()
      }
      val parsed = mutableListOf<QuizQuestion>()
      if (!aiText.isNullOrBlank()) {
        runCatching {
          val clean = aiText.substringAfter("[").substringBeforeLast("]")
          val arr = JSONArray("[$clean]")
          for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            val opts = mutableListOf<String>()
            val optArr = o.optJSONArray("options")
            if (optArr != null) {
              for (j in 0 until optArr.length()) opts += optArr.optString(j)
            }
            parsed += QuizQuestion(
              question = o.optString("question"),
              options = opts,
              correctAnswer = o.optString("correctAnswer"),
              explanation = o.optString("explanation"),
              isFillInBlank = o.optBoolean("isFillInBlank", opts.isEmpty()),
            )
          }
        }
      }
      if (parsed.isEmpty()) {
        // Offline / fallback quiz from page tapes and text boxes so interactive quiz ALWAYS works!
        st.pageObjects.tapes.filter { it.label.isNotBlank() }.take(5).forEach { tp ->
          parsed += QuizQuestion(
            question = "暗記テープの位置 (${tp.x.toInt()}, ${tp.y.toInt()}) に隠されたキーワードは？",
            options = emptyList(),
            correctAnswer = tp.label.trim(),
            explanation = "ページ内の暗記テープ登録項目から出題しました。",
            isFillInBlank = true,
          )
        }
        if (parsed.isEmpty()) {
          val texts = st.pageObjects.textBoxes.mapNotNull { it.text.trim().takeIf(String::isNotEmpty) }.take(3)
          texts.forEachIndexed { idx, txt ->
            val words = txt.split(Regex("""\s+|、|。""")).filter { it.length >= 2 }
            val key = words.firstOrNull() ?: "重要語句"
            parsed += QuizQuestion(
              question = "メモ ${idx + 1} の内容確認：「${txt.take(40)}…」のキーワードは？",
              options = listOf(key, "該当なし", "別項目", "要復習"),
              correctAnswer = key,
              explanation = txt.take(80),
              isFillInBlank = false,
            )
          }
        }
      }
      _uiState.update {
        it.copy(
          aiBusy = false,
          activeQuizQuestions = parsed,
          showQuizDialog = true,
        )
      }
    }
  }

  fun resetQuizReview() {
    _uiState.update { if (it.reviewStatus == "保存中…") it else it.copy(reviewStatus = null) }
  }

  fun saveQuizReview(missed: List<QuizQuestion>) {
    val state = _uiState.value
    val source = state.meta ?: return
    if (source.isLocked || missed.isEmpty() || state.reviewStatus == "保存中…") return
    _uiState.update { it.copy(reviewStatus = "保存中…") }
    viewModelScope.launch {
      try {
        val created = repository.createNotebookFromMarkdown(
          "復習・${source.title}", reviewBlocks(missed, state.currentPageIndex), source.folderId,
        )
        checkNotNull(created)
        _uiState.update { it.copy(reviewStatus = "復習ノートを保存しました") }
      } catch (cancelled: kotlinx.coroutines.CancellationException) {
        throw cancelled
      } catch (_: Exception) {
        _uiState.update { it.copy(reviewStatus = "保存できません。空き容量を確認して再度お試しください") }
      }
    }
  }

  fun recordQuizAttempt(correctCount: Int, totalCount: Int) {
    _uiState.update { it.copy(reviewStatus = null) }
    val st = _uiState.value
    val rec = QuizAttemptRecord(
      notebookId = notebookId,
      pageIndex = st.currentPageIndex,
      score = correctCount,
      total = totalCount,
    )
    val nextHist = st.quizHistory + rec
    _uiState.update { it.copy(quizHistory = nextHist) }
    persistenceQueue.trySend { repository.saveQuizAttempt(rec) }
  }

  fun dismissQuizDialog() {
    _uiState.update { it.copy(showQuizDialog = false) }
  }

  fun handleAirActionKey(keyCode: Int): Boolean {
    val cmd = PenFeedbackManager.mapAirActionKey(keyCode) ?: return false
    when (cmd) {
      AirActionCommand.TOGGLE_PEN_ERASER -> {
        val next = if (_uiState.value.activeTool == EditorTool.ERASER) EditorTool.PEN else EditorTool.ERASER
        selectTool(next)
      }
      AirActionCommand.NEXT_PAGE -> {
        val cur = _uiState.value.currentPageIndex
        selectDisplayPage(_uiState.value.nextIndex)
      }
      AirActionCommand.PREV_PAGE -> {
        val cur = _uiState.value.currentPageIndex
        if (cur > 0) selectDisplayPage(_uiState.value.previousIndex)
      }
      AirActionCommand.UNDO -> undo()
      AirActionCommand.TOGGLE_LASER -> {
        val next = if (_uiState.value.activeTool == EditorTool.LASER) EditorTool.PEN else EditorTool.LASER
        selectTool(next)
      }
    }
    return true
  }

  private var focusTimer: Job? = null

  fun startWritingFocus() {
    val state = _uiState.value
    if (state.isFocusMode || !state.settings.hideToolsWhileWriting || state.isReadingMode || state.audioState.isRecording ||
      focusTimer?.isActive == true) return
    fun enter() {
      _uiState.update {
        if (it.settings.hideToolsWhileWriting && !it.isFocusMode && !it.isReadingMode && !it.audioState.isRecording &&
          it.activeTool == EditorTool.PEN && it.currentPageIndex == state.currentPageIndex)
          it.copy(isFocusMode = true, writingFocus = true) else it
      }
    }
    if (state.settings.focusDelayMs <= 0) enter()
    else focusTimer = viewModelScope.launch { delay(state.settings.focusDelayMs.toLong()); enter() }
  }

  fun prepareStudy(left:Boolean) {
    val st=_uiState.value
    if(st.pages.none{it.pdfPageIndex!=null}) return
    val pages=studyPairs(st.pages,left)
    val positions=pages.mapIndexed{i,p->p.id to i}.toMap()
    val mapping=st.pages.indices.associateWith{positions[st.pages[it].id]}
    val anchor=st.currentPage?.let{it.memoFor ?: it.id}
    val index=positions[anchor] ?: 0
    _uiState.update{cur->remapPageIndicesInState(cur,mapping).copy(pages=pages,
      currentPageIndex=mapping[st.currentPageIndex] ?: 0,
      meta=cur.meta?.copy(linkedSpread=false,coverAlone=false),spreadNextPageId=null,spreadNextPdfBitmap=null)}
    setPageLayoutMode(PageLayoutMode.TWO_PAGE_SPREAD)
    selectPage(index-index%2,forceReload=true)
    persistDocument()
  }

  suspend fun studyText(page:PageMeta):List<ExtractedPdfParagraph> {
    val state=_uiState.value
    if(page.id!=state.currentPage?.id)return emptyList()
    return try{
      val list=state.extractedPdfParagraphsByPage[page.id] ?: withContext(Dispatchers.IO){
        val source=PdfHelper.resolvePagePdfSource(null,repository,notebookId,page,state.pageObjects)
        if(source==null)emptyList() else PdfDirectTextEditor.extractParagraphs(source.first,source.second)
      }
      list.map { para ->
        val edit=state.pageObjects.pdfTextEdits.firstOrNull{it.blockId==para.blockId}
        if(edit==null)para else para.copy(text=edit.newText,leftPt=edit.boxLeftPt,topPt=edit.boxTopPt,
          rightPt=edit.boxLeftPt+edit.boxWidthPt,bottomPt=edit.boxTopPt+edit.lineHeightPt*edit.newText.lines().size)
      }.filter{it.text.isNotBlank()}
    }catch(c:kotlinx.coroutines.CancellationException){throw c}
    catch(_:Exception){emptyList()}catch(_:OutOfMemoryError){emptyList()}
  }

  fun quoteStudy(note:PageMeta,text:String,paragraph:ExtractedPdfParagraph?=null) {
    val st=_uiState.value
    val page=st.currentPage ?: return
    val book=st.meta ?: return
    val target=st.pages.indexOfFirst{it.id==note.id}
    if(target<0 || note.memoFor!=page.id) return
    viewModelScope.launch {
      try {
        waitForPageWrites()
        var obj=st.stripPageObjects[note.id] ?: repository.loadPageObjects(notebookId,note.id)
        val y=44f+(obj.internalLinks.size*160f)
        val link=InternalLinkItem(label="原稿 P.${(page.pdfPageIndex ?: 0)+1}",sourcePageIndex=target,
          sourceWorldX=28f,sourceWorldY=y,targetPageId=page.id,targetPageIndex=st.currentPageIndex,targetTitle=book.title,
          quotationBounds=paragraph?.let{p->listOf(p.leftPt/p.pageWidthPt,p.topPt/p.pageHeightPt,p.rightPt/p.pageWidthPt,p.bottomPt/p.pageHeightPt,0f)} ?: st.selectedStrokeBoundsWorld?.takeIf{text.isBlank()}?.let{b->listOf(b.left/page.effectiveWidthDp,b.top/page.effectiveHeightDp,
            b.right/page.effectiveWidthDp,b.bottom/page.effectiveHeightDp,page.rotationDegrees.toFloat())}.orEmpty())
        if(text.isNotBlank()) obj=obj.copy(textBoxes=obj.textBoxes+TextBoxItem(x=28f,y=y+42f,text=text))
        else {
          val bounds=st.selectedStrokeBoundsWorld ?: return@launch
          val bmp=PdfHelper.renderRegionToBitmap(repository,notebookId,book,page,bounds)
          val name="quote_${UUID.randomUUID()}.png"
          try {withContext(Dispatchers.IO) {repository.getMediaFile(notebookId,name).outputStream().use{check(bmp.compress(Bitmap.CompressFormat.PNG,100,it))}}}
          finally {bmp.recycle()}
          val scale=minOf(320f/bounds.width.coerceAtLeast(1f),110f/bounds.height.coerceAtLeast(1f))
          obj=obj.copy(images=obj.images+ImageItem(fileName=name,x=28f,y=y+42f,widthDp=bounds.width*scale,heightDp=bounds.height*scale))
        }
        if(_uiState.value.pages.getOrNull(target)?.id!=note.id || _uiState.value.currentPage?.id!=page.id) return@launch
        val next=obj.copy(internalLinks=obj.internalLinks+link)
        _uiState.update{it.copy(stripPageObjects=it.stripPageObjects+(note.id to next))}
        persistenceQueue.trySend {repository.savePageObjects(notebookId,note.id,next)}
        reportStatus("メモに引用しました")
      } catch(ex:kotlinx.coroutines.CancellationException){throw ex}
        catch(_:Exception){reportStatus("引用できませんでした。空き容量を確認してください")}
    }
  }

  fun configureBook(linked: Boolean, rtl: Boolean, cover: Boolean, hidden: Boolean) {
    val st = _uiState.value
    val meta = st.meta ?: return
    val next = meta.copy(linkedSpread = linked, rightBinding = rtl, coverAlone = cover, hideSpine = hidden)
    _uiState.update { it.copy(meta = next) }
    if (st.pageLayoutMode == PageLayoutMode.TWO_PAGE_SPREAD && st.foldComparePageIndex == null) {
      selectPage(bookStart(st.currentPageIndex, linked && cover), forceReload = true)
    }
    scheduleDeferredMetaFlush()
  }

  fun setFavoritePens(ids: List<String>, local: Boolean) {
    _uiState.update { state ->
      val box = if (local) state.penBox else sharedPens.ifEmpty { state.penBox }
      val selected = box.indexOfFirst { it.id == state.currentSlot.id }.coerceAtLeast(0)
      state.copy(meta = state.meta?.copy(favoritePenIds = ids.distinct().take(8),
        localPenBox = if (local) box else null), penBox = box, selectedSlotIndex = selected)
    }
    scheduleDeferredMetaFlush()
  }

  fun toggleFocusMode() {
    focusTimer?.cancel()
    _uiState.update {
      val next = !it.isFocusMode
      it.copy(
        isFocusMode = next, writingFocus = false,
        statusMessage = if (next) "集中モードです。戻るボタンでも終了できます" else null,
      )
    }
  }

  fun setToolbarSkin(skin: ToolbarSkin) {
    updateSettingsInline { it.copy(toolbarSkin = skin) }
    reportStatus("ツールバースキンを「${skin.displayName}」に変更しました")
  }

  fun toggleAutoLayerByBrush() {
    val next = !_uiState.value.settings.autoLayerByBrush
    updateSettingsInline { it.copy(autoLayerByBrush = next) }
    reportStatus(if (next) "ブラシ別自動レイヤー振り分けを有効にしました" else "自動レイヤー振り分けをOFFにしました")
  }

  fun togglePenSound() {
    val next = !_uiState.value.settings.penSoundEnabled
    updateSettingsInline { it.copy(penSoundEnabled = next) }
  }

  fun togglePenHaptic() {
    val next = !_uiState.value.settings.penHapticsEnabled
    updateSettingsInline { it.copy(penHapticsEnabled = next) }
  }

  fun closeDock() {
    _uiState.update { it.closeAllSidePanels() }
  }

  private fun EditorUiState.closeAllSidePanels(): EditorUiState = copy(
    showQuickAccessDrawer = false,
    showAiWorkspacePanel = false,
    showWikipediaSidebar = false,
    webSearchInitialQuery = null,
    showMindMapPanel = false,
    showAnnotationsSidebar = false,
  )

  fun toggleAiWorkspacePanel(tab: AiWorkspaceTab? = null) {
    _uiState.update { cur ->
      val opening = if (tab != null) true else !cur.showAiWorkspacePanel
      val base = if (opening) cur.closeAllSidePanels() else cur
      base.copy(
        showAiWorkspacePanel = opening,
        aiWorkspaceTab = tab ?: cur.aiWorkspaceTab,
      )
    }
  }

  fun setAiWorkspaceTab(tab: AiWorkspaceTab) {
    _uiState.update { it.closeAllSidePanels().copy(aiWorkspaceTab = tab, showAiWorkspacePanel = true) }
  }

  fun setHermesMode(mode: HermesMode) {
    updateSettingsInline { it.copy(hermesMode = mode) }
  }

  fun toggleHermesHideSidebar() {
    val next = !_uiState.value.settings.hermesHideDiscordSidebar
    updateSettingsInline { it.copy(hermesHideDiscordSidebar = next) }
  }

  fun insertAiTextToCanvas(text: String, asSticky: Boolean) {
    if (asSticky) {
      addStickyNote("AIメモ", text, Offset(240f, 220f))
    } else {
      addTextBox(text, Offset(240f, 220f))
    }
    reportStatus(if (asSticky) "付箋として貼付しました" else "テキストボックスとして貼付しました")
  }

  fun sendSelectionToExternalAi(context: Context, providerName: String) {
    val st = _uiState.value
    val url = when (providerName) {
      "ChatGPT" -> "https://chatgpt.com/"
      "Claude" -> "https://claude.ai/"
      "Perplexity" -> "https://www.perplexity.ai/"
      "NotebookLM" -> "https://notebooklm.google.com/"
      else -> "https://gemini.google.com/"
    }
    if (st.selectedStrokeBoundsWorld != null) {
      copyLassoAsPngToClipboard(context)
    }
    runCatching {
      context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) })
    }.onFailure { reportStatus("$providerName を開けませんでした") }
  }

  fun toggleAnnotationsSidebar() {
    _uiState.update { cur ->
      val opening = !cur.showAnnotationsSidebar
      if (opening) cur.closeAllSidePanels().copy(showAnnotationsSidebar = true)
      else cur.copy(showAnnotationsSidebar = false)
    }
  }

  fun summarizeAllHighlightsWithAi() {
    val st = _uiState.value
    val lines = buildList {
      st.pages.forEachIndexed { idx, p ->
        val objs = if (idx == st.currentPageIndex) st.pageObjects else st.stripPageObjects[p.id] ?: PageObjects()
        objs.pdfHighlights.forEach { hl ->
          val t = hl.extractedText.ifBlank { hl.translatedText }
          if (t.isNotBlank()) add("p.${idx + 1} [ハイライト]: $t")
        }
        objs.stickyNotes.forEach { sn -> add("p.${idx + 1} [付箋]: ${sn.title} ${sn.body}") }
        objs.tapes.filter { it.label.isNotBlank() }.forEach { tp -> add("p.${idx + 1} [テープ]: ${tp.label}") }
      }
    }
    if (lines.isEmpty()) {
      reportStatus("要約対象のハイライト・付箋がありません")
      return
    }
    viewModelScope.launch {
      _uiState.update { it.closeAllSidePanels().copy(aiBusy = true, showAiWorkspacePanel = true, aiWorkspaceTab = AiWorkspaceTab.API_CHAT) }
      GeminiApiClient.generateText(
        apiKey = st.settings.geminiApiKey,
        model = st.settings.geminiModel,
        prompt = "以下はこのノートの全ハイライト・付箋・暗記項目の抜粋です。全体構成と重要結論を分かりやすくまとめてください:\n${lines.take(40).joinToString("\n")}",
      ).onSuccess { summary ->
        _uiState.update { it.copy(aiBusy = false, aiResponseText = summary, statusMessage = "全注釈のAI要約を生成しました") }
      }.onFailure { err ->
        _uiState.update { it.copy(aiBusy = false, statusMessage = err.message) }
      }
    }
  }

  fun toggleCalculatorOverlay() {
    _uiState.update { it.copy(showCalculatorOverlay = !it.showCalculatorOverlay) }
  }

  fun insertCalculatorResultAsTextBox(expression: String, formattedResult: String) {
    addTextBox("$expression = $formattedResult", Offset(280f, 260f))
    reportStatus("計算結果 ($formattedResult) を貼付しました")
  }

  fun toggleQuickAccessDrawer() {
    val opening = !_uiState.value.showQuickAccessDrawer
    _uiState.update { it.closeAllSidePanels().copy(showQuickAccessDrawer = opening) }
    if (opening) refreshSmartAccessBundle()
  }

  private var quickAccessLoad: Job? = null
  fun refreshSmartAccessBundle() {
    quickAccessLoad?.cancel()
    _uiState.update { it.copy(quickAccessFailed = false, smartAccessBundle = null) }
    quickAccessLoad = viewModelScope.launch {
      try {
        val bundle = repository.collectSmartAccessBundle()
        _uiState.update { it.copy(smartAccessBundle = bundle) }
      } catch (cancelled: kotlinx.coroutines.CancellationException) {
        throw cancelled
      } catch (_: Exception) {
        _uiState.update { it.copy(quickAccessFailed = true) }
      }
    }
  }

  private var inkReplayJob: Job? = null

  fun toggleHighlighterAutoHorizontalSnap() {
    val next = !_uiState.value.settings.highlighterAutoHorizontalSnap
    updateSettingsInline { it.copy(highlighterAutoHorizontalSnap = next) }
  }

  fun toggleZeroSwitchPenGestures() {
    val next = !_uiState.value.settings.zeroSwitchPenGesturesEnabled
    updateSettingsInline { it.copy(zeroSwitchPenGesturesEnabled = next) }
  }

  fun toggleMagneticSnap() {
    val next = !_uiState.value.settings.magneticSnapEnabled
    updateSettingsInline { it.copy(magneticSnapEnabled = next) }
  }

  fun setActiveShapeGuide(guide: ShapeGuideMode?) {
    _uiState.update { it.copy(activeShapeGuide = guide) }
  }

  fun floodFillAtWorldPoint(worldPos: Offset) {
    val st = _uiState.value
    if (isContinuousStrip(st)) {
      val index = stripPageAt(st, worldPos)
      floodFillAtWorldPointForPage(index, worldPos - stripOrigin(st, index))
      return
    }
    val page = st.currentPage ?: return
    val allStrokes = st.layerStrokes.values.flatten()
    val fillColor = st.currentSlot.colorHex
    val region = ClosedRegionFiller.buildFillRegionAtPoint(
      tapWorldDp = worldPos,
      shapes = st.pageObjects.shapes,
      strokes = allStrokes,
      fillColorHex = fillColor,
      gridSpacingDp = page.gridLineSpacingDp,
    )
    if (region == null) {
      reportStatus("閉じた図形または手書き領域の内側をタップしてください")
      return
    }
    pushCurrentPageSnapshot()
    updateAndPersistObjects(page.id, st.pageObjects.copy(fillRegions = st.pageObjects.fillRegions + region))
    reportStatus(String.format(Locale.US, "閉領域を塗り潰しました（面積: %.2f cm²）", region.areaCm2))
  }

  fun deleteFillRegion(regionId: String) {
    val st = _uiState.value
    val pageId = st.currentPage?.id ?: return
    val next = st.pageObjects.fillRegions.filterNot { it.id == regionId }
    if (next.size == st.pageObjects.fillRegions.size) return
    pushCurrentPageSnapshot()
    updateAndPersistObjects(pageId, st.pageObjects.copy(fillRegions = next))
    reportStatus("塗り潰しを削除しました")
  }

  fun deleteFillRegionAtWorldPoint(worldPos: Offset): Boolean {
    val st = _uiState.value
    if (isContinuousStrip(st)) {
      val index = stripPageAt(st, worldPos)
      return deleteFillRegionAtWorldPointForPage(index, worldPos - stripOrigin(st, index))
    }
    val hit = st.pageObjects.fillRegions.asReversed().firstOrNull { region ->
      region.points.size >= 3 && StrokeTransform.isPointInPolygon(worldPos.x, worldPos.y, region.points.map { it.x to it.y })
    } ?: return false
    deleteFillRegion(hit.id)
    return true
  }

  fun deleteReferenceLink(linkId: String) {
    val st = _uiState.value
    val pageId = st.currentPage?.id ?: return
    val next = st.pageObjects.referenceLinks.filterNot { it.id == linkId }
    if (next.size == st.pageObjects.referenceLinks.size) return
    pushCurrentPageSnapshot()
    updateAndPersistObjects(pageId, st.pageObjects.copy(referenceLinks = next))
    reportStatus("PDF 参照リンクを削除しました")
  }

  fun handleMouseWheelScroll(deltaY: Float) {
    if (abs(deltaY) < 0.01f) return
    val st = _uiState.value
    if (st.pageLayoutMode == PageLayoutMode.TWO_PAGE_SPREAD && st.foldComparePageIndex == null) {
      selectDisplayPage(if (deltaY > 0f) st.nextIndex else st.previousIndex)
    } else if (st.pages.size > 1 && st.pageLayoutMode == PageLayoutMode.SINGLE) {
      val nextIdx = if (deltaY > 0f) (st.currentPageIndex + 1).coerceAtMost(st.pages.lastIndex) else (st.currentPageIndex - 1).coerceAtLeast(0)
      if (nextIdx != st.currentPageIndex) selectPage(nextIdx)
    } else {
      val cam = st.camera
      setCamera(if (st.pageLayoutMode == PageLayoutMode.HORIZONTAL_CONTINUOUS)
        cam.copy(panX = cam.panX - deltaY * 68f) else cam.copy(panY = cam.panY - deltaY * 68f))
    }
  }

  fun handleMouseWheelZoom(deltaY: Float, pointerScreenPos: Offset) {
    if (abs(deltaY) < 0.01f) return
    val zoomFactor = if (deltaY < 0f) 1.12f else 0.89f
    transformCamera(pointerScreenPos, Offset.Zero, zoomFactor)
  }

  fun addInternalLink(
    label: String,
    targetNotebookId: String?,
    targetPageIndex: Int,
    targetTitle: String,
  ) {
    val st = _uiState.value
    val page = st.currentPage ?: return
    viewModelScope.launch {
    val target = if (targetNotebookId.isNullOrBlank() || targetNotebookId == notebookId) st.pages
      else repository.loadNotebookDocument(targetNotebookId)?.pages
    val dest = target?.getOrNull(targetPageIndex) ?: run { reportStatus("リンク先のページを確認してください"); return@launch }
    val current = _uiState.value
    if (current.currentPage?.id != page.id) return@launch
    val link = InternalLinkItem(
      targetPageId = dest.id,
      label = label,
      sourcePageIndex = st.currentPageIndex,
      sourceWorldX = 64f,
      sourceWorldY = (90f + st.pageObjects.internalLinks.size * 44f).coerceAtMost(900f),
      targetNotebookId = targetNotebookId,
      targetPageIndex = targetPageIndex,
      targetTitle = targetTitle,
    )
    updateAndPersistObjects(page.id, current.pageObjects.copy(internalLinks = current.pageObjects.internalLinks + link))
    reportStatus("内部リンクを追加しました")
    }
  }

  internal fun retarget(link:InternalLinkItem, page:PageMeta,paragraph:String?) {
    val st=_uiState.value
    val index=st.pages.indexOfFirst{it.id==page.id}
    if(index<0)return
    val objects=st.pageObjects
    updateAndPersistObjects(st.currentPage?.id?:return,objects.copy(internalLinks=objects.internalLinks.map {
      if(it.id==link.id)it.copy(targetNotebookId=notebookId,targetPageId=page.id,targetPageIndex=index,
        targetParagraphId=paragraph,quotationBounds=emptyList(),targetTitle=st.meta?.title.orEmpty()) else it
    }))
    reportStatus("リンク先を更新しました")
  }

  fun followLink(link: InternalLinkItem, open: (String,Int) -> Unit, reconnect:Boolean=false) {
    val source=_uiState.value.currentPage?.id ?: return
    if(link.targetPageId==null && !reconnect) return
    viewModelScope.launch {
      val target = link.targetNotebookId?.takeIf { it.isNotBlank() && it != notebookId }
      val pages = if (target == null) _uiState.value.pages else repository.loadNotebookDocument(target)?.pages.orEmpty()
      val index = link.targetPageId?.let { id -> pages.indexOfFirst { it.id == id } } ?: link.targetPageIndex
      val state=_uiState.value
      if(state.currentPage?.id!=source) return@launch
      if(reconnect && link.targetPageId==null && index in pages.indices) {
        updateAndPersistObjects(source,state.pageObjects.copy(internalLinks=state.pageObjects.internalLinks.map {
          if(it.id==link.id) it.copy(targetPageId=pages[index].id) else it
        }))
      }
      if (index !in pages.indices) reportStatus("リンク先が見つかりません。ページのゴミ箱を確認してください")
      else if (target != null) {
        ReferenceTrail.record(repository,notebookId,source)
        open(target,index)
      } else {
        val area=quoteRect(pages[index],link.quotationBounds)
        val y=area?.top ?: link.targetParagraphId?.let { id ->
          (if(source==pages[index].id) state.pageObjects else repository.loadPageObjects(notebookId,pages[index].id))
            .textBoxes.firstOrNull{it.id==id}?.y
        }
        if(_uiState.value.currentPage?.id!=source)return@launch
        _uiState.update {it.copy(jumpBackStack=(state.jumpBackStack+jumpOrigin(state)).takeLast(12),jumpForwardStack=emptyList())}
        val m=lastViewportMetrics
        if(y!=null && m!=null) jumpToMindMapSource(index,y,m.first,m.second,m.third) else selectPage(index)
        if(area!=null){
          val mark=pages[index].id to area
          _uiState.update{it.copy(quotation=mark)}
          delay(3000)
          _uiState.update{if(it.quotation===mark)it.copy(quotation=null) else it}
        }
      }
    }
  }

  fun deleteInternalLink(linkId: String) {
    val st = _uiState.value
    val page = st.currentPage ?: return
    updateAndPersistObjects(page.id, st.pageObjects.copy(internalLinks = st.pageObjects.internalLinks.filterNot { it.id == linkId }))
  }

  fun loadCurrentPageFormFields() {
    _uiState.update { it.copy(pageFormFields=emptyList()) }
    val st = _uiState.value
    val meta = st.meta ?: return
    val page = st.currentPage ?: return
    viewModelScope.launch {
      val resolved = PdfHelper.resolvePagePdfSource(null, repository, notebookId, page, st.pageObjects) ?: run {
        _uiState.update { it.copy(pageFormFields = emptyList()) }
        return@launch
      }
      val fields = PdfFormAndSignatureHelper.extractPageFormFields(
        pdfFile = resolved.first,
        pdfPageIndex = resolved.second,
        pageWidthDp = page.effectiveWidthDp,
        pageHeightDp = page.effectiveHeightDp,
      )
      _uiState.update { now->if(now.currentPage?.leafKey!=page.leafKey)now else now.copy(pageFormFields=fields.map{f->
        f.copy(currentValue=now.pageObjects.formFieldValues[f.fullyQualifiedName]?:f.currentValue)
      }) }
    }
  }

  fun saveCurrentPageFormValues(values:Map<String,String>,onSaved:()->Unit){
    val st=_uiState.value
    val page=st.currentPage?:return
    try{
      val appearances=com.mynote.app.data.fieldAppearances(st.pageFormFields,values,page)
      if(appearances.isEmpty())return
      syncPdfPreviewForPage(page,st.pageObjects.copy(formFieldValues=values,formAppearances=appearances),true,onSaved)
    }catch(e:Exception){reportStatus(e.message?:"フォームの入力欄を確認してください")}
  }

  fun saveSignatureStamp(name: String, svgContent: String) {
    val sig = SignatureStamp(name = name, svgContent = svgContent)
    updateSettingsInline { it.copy(savedSignatures = listOf(sig) + it.savedSignatures) }
    reportStatus("手書きサイン「${sig.name}」を登録しました")
  }

  fun deleteSignatureStamp(id: String) {
    updateSettingsInline { it.copy(savedSignatures = it.savedSignatures.filterNot { s -> s.id == id }) }
  }

  fun insertSignatureStampSvg(svgContent: String) {
    val pageId = _uiState.value.currentPage?.id ?: return
    viewModelScope.launch {
      val fileName = "sig_${UUID.randomUUID()}.svg"
      val dest = repository.resolveMediaFile(notebookId, fileName)
      withContext(Dispatchers.IO) {
        dest.parentFile?.mkdirs()
        dest.writeText(svgContent)
      }
      val img = ImageItem(
        fileName = fileName,
        isSvg = true,
        x = 220f,
        y = 540f,
        widthDp = 220f,
        heightDp = 84f,
        caption = "手書きサイン",
      )
      val curObjs = _uiState.value.pageObjects
      updateAndPersistObjects(pageId, curObjs.copy(images = curObjs.images + img), selectObjectId = img.id)
      reportStatus("透過サインをページに貼付しました")
    }
  }

  fun insertFunctionGraphBitmap(bitmap: Bitmap, exprLabel: String) {
    insertCapturedBitmap(bitmap, Offset(380f, 360f))
    reportStatus("関数グラフ (y = $exprLabel) を挿入しました")
  }

  fun refreshSnapshots() {
    viewModelScope.launch {
      val list = SnapshotHistoryManager.listSnapshots(repository.getNotebookDir(notebookId))
      _uiState.update { it.copy(snapshots = list) }
    }
  }

  private suspend fun drainInkForSnapshot(): Boolean {
    val drained = CompletableDeferred<Boolean>()
    if (!persistenceQueue.trySend {
      try {
        repository.flushInk()
        drained.complete(true)
      } catch (failure: Exception) {
        drained.complete(false)
        throw failure
      }
    }.isSuccess) return false
    return drained.await()
  }

  fun createManualSnapshot() {
    viewModelScope.launch {
      persistDocument()
      if (!drainInkForSnapshot()) return@launch
      repository.captureVersion(notebookId)
        .onSuccess { version ->
          val state = _uiState.value
          val page = state.pages.firstOrNull()
          val meta = state.meta
          if (page != null && meta != null && maxOf(page.totalWidthDp, page.totalHeightDp) <= 3000f) {
            withContext(Dispatchers.IO) {
              try {
                val bmp = PdfHelper.renderPageToBitmap(repository, notebookId, meta, page,
                  256f / maxOf(page.totalWidthDp, page.totalHeightDp))
                val root = SnapshotHistoryManager.snapshotsDir(repository.getNotebookDir(notebookId))
                java.io.File(root, "${version.id}/preview.png").outputStream().use { bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
              } catch (cancel: kotlinx.coroutines.CancellationException) { throw cancel }
              catch (_: Exception) { /* The version is valid without a preview. */ }
              catch (_: OutOfMemoryError) { /* Skip optional preview. */ }
            }
          }
          refreshSnapshots()
          reportStatus("スナップショットを保存しました")
        }
        .onFailure { reportStatus(it.message ?: "スナップショット保存に失敗しました") }
    }
  }

  fun copyVersion(id:String) {
    viewModelScope.launch {
      if(!drainInkForSnapshot()) return@launch
      try {
        val copy=checkNotNull(repository.versionCopy(notebookId,id))
        reportStatus("ライブラリに「${copy.title}」を追加しました")
      } catch(cancel:kotlinx.coroutines.CancellationException){throw cancel}
      catch(e:Exception){reportStatus(e.message ?: "添付と端末の空き容量を確認してください")}
    }
  }

  fun restoreSnapshot(snapshotId: String) {
    viewModelScope.launch {
      if (!drainInkForSnapshot()) return@launch
      repository.restoreVersion(notebookId, snapshotId)
        .onSuccess {
          val doc = repository.loadNotebookDocument(notebookId)
          if (doc != null) {
            submitted=doc
            val safeIdx = _uiState.value.currentPageIndex.coerceIn(0, (doc.pages.size - 1).coerceAtLeast(0))
            _uiState.update { it.copy(meta = doc.meta, pages = doc.pages, deletedPages = doc.deletedPages,
              bookmarks = doc.bookmarks, currentPageIndex = safeIdx, documentBlocks = doc.documentBlocks,
              stripPageObjects = emptyMap()) }
            selectPage(safeIdx, forceReload = true)
          }
          refreshSnapshots()
          reportStatus("復元しました。元の内容は履歴の「復元前の退避」にあります")
        }
        .onFailure { reportStatus(it.message ?: "復元に失敗しました") }
    }
  }

  fun deleteSnapshot(snapshotId: String) {
    viewModelScope.launch {
      SnapshotHistoryManager.deleteSnapshot(repository.getNotebookDir(notebookId), snapshotId)
      refreshSnapshots()
    }
  }

  fun askCrossNotebooks(question: String) {
    val st = _uiState.value
    viewModelScope.launch {
      _uiState.update { it.copy(aiBusy = true) }
      V35AiWorkflows.askCrossNotebooksWithCitations(
        apiKey = st.settings.geminiApiKey,
        model = st.settings.geminiModel,
        question = question,
        repository = repository,
      ).onSuccess { res ->
        _uiState.update { it.copy(aiBusy = false, citationAnswer = res) }
      }.onFailure { err ->
        _uiState.update { it.copy(aiBusy = false, statusMessage = err.message) }
      }
    }
  }

  fun extractLassoMathToLatex() {
    val st = _uiState.value
    val bounds = st.selectedStrokeBoundsWorld
    val activeId = st.activeLayerId
    val selectedTimedStrokes = if (st.selectedStrokeIndices.isNotEmpty()) {
      val layerList = st.layerStrokes[activeId].orEmpty()
      st.selectedStrokeIndices.mapNotNull { idx -> layerList.getOrNull(idx) }
    } else {
      st.layerStrokes.values.flatten()
    }
    if (selectedTimedStrokes.isEmpty()) {
      reportStatus("手書き数式を囲んでから実行してください")
      return
    }
    viewModelScope.launch {
      _uiState.update { it.copy(aiBusy = true) }
      val recognized = HandwritingRecognizer.recognizeStrokes(selectedTimedStrokes, "en").getOrNull().orEmpty()
      val bmp = bounds?.let {
        withContext(Dispatchers.IO) {
          val w = it.width.coerceIn(120f, 900f).toInt()
          val h = it.height.coerceIn(80f, 600f).toInt()
          val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
          val c = android.graphics.Canvas(b)
          c.drawColor(android.graphics.Color.WHITE)
          val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.BLACK
            strokeWidth = 3f
            style = android.graphics.Paint.Style.STROKE
          }
          selectedTimedStrokes.forEach { ts ->
            val pts = ShapeRecognizer.extractPoints(ts.stroke)
            if (pts.size >= 2) {
              val p = android.graphics.Path().apply {
                moveTo(pts[0].x - it.left, pts[0].y - it.top)
                for (i in 1 until pts.size) lineTo(pts[i].x - it.left, pts[i].y - it.top)
              }
              c.drawPath(p, paint)
            }
          }
          b
        }
      }
      val latex = V35AiWorkflows.recognizeMathToLatex(
        apiKey = st.settings.geminiApiKey,
        model = st.settings.geminiModel,
        cropBitmap = bmp,
        recognizedPlainText = recognized,
      ).getOrElse { recognized }
      bmp?.recycle()
      _uiState.update { it.copy(aiBusy = false, extractedLatexCode = latex, statusMessage = "LaTeX数式を抽出しました") }
    }
  }

  fun applyLassoPerspectiveWarp(srcCorners: List<Offset>, dstCorners: List<Offset>) {
    val st = _uiState.value
    val pageId = st.currentPage?.id ?: return
    val layerId = st.activeLayerId
    if (st.selectedStrokeIndices.isEmpty() || srcCorners.size != 4 || dstCorners.size != 4) return
    val h = PerspectiveWarpHelper.computeHomography(srcCorners, dstCorners)
    val layerList = st.layerStrokes[layerId].orEmpty().toMutableList()
    st.selectedStrokeIndices.forEach { idx ->
      layerList.getOrNull(idx)?.let { ts ->
        layerList[idx] = PerspectiveWarpHelper.warpTimedStroke(ts, h)
      }
    }
    _uiState.update { cur ->
      val nextMap = cur.layerStrokes + (layerId to layerList)
      cur.copy(layerStrokes = nextMap, stripLayerStrokes = cur.stripLayerStrokes + (pageId to nextMap), strokeRenderGeneration = cur.strokeRenderGeneration + 1L)
    }
    pushCurrentPageSnapshot()
    persistLayer(pageId, layerId, layerList)
    reportStatus("遠近パース変形を適用しました")
  }

  fun insertVideoFrameImage(bitmap: Bitmap, timestampMs: Long, videoUri: String) {
    val pageId = _uiState.value.currentPage?.id ?: return
    val aspect = (bitmap.height.toFloat() / bitmap.width.coerceAtLeast(1)).coerceIn(0.35f, 1.8f)
    val copyBmp = bitmap.copy(Bitmap.Config.ARGB_8888, false) ?: return reportStatus("画像をコピーできませんでした")
    viewModelScope.launch {
      val fileName = "vframe_${UUID.randomUUID()}.jpg"
      try {
        withContext(Dispatchers.IO) {
          val file = repository.resolveMediaFile(notebookId, fileName)
          file.outputStream().use { out ->
            if (!copyBmp.compress(Bitmap.CompressFormat.JPEG, 90, out)) throw java.io.IOException()
          }
        }
      } catch (_: java.io.IOException) {
        reportStatus("動画の画像を保存できません。空き容量を確認してください")
        return@launch
      } finally {
        copyBmp.recycle()
      }
      if (_uiState.value.currentPage?.id != pageId) {
        reportStatus("ページが変わったため貼り付けを中止しました")
        return@launch
      }
      val w = 320f
      val h = (w * aspect).coerceIn(120f, 540f)
      val img = ImageItem(
        fileName = fileName,
        x = 90f,
        y = 140f,
        widthDp = w,
        heightDp = h,
        caption = "動画キャプチャ",
        linkedVideoUri = videoUri,
        linkedVideoTimestampMs = timestampMs,
      )
      val objs = _uiState.value.pageObjects
      updateAndPersistObjects(pageId, objs.copy(images = objs.images + img), selectObjectId = img.id)
      reportStatus("動画フレーム (${timestampMs / 1000L}s) をリンク貼付しました")
    }
  }

  fun analyzeVideoWithAi(context: Context, videoUriOrUrl: String) {
    val st = _uiState.value
    viewModelScope.launch {
      _uiState.update { it.copy(aiBusy = true) }
      V35AiWorkflows.analyzeVideoForSummaryAndFlashcards(
        context = context,
        apiKey = st.settings.geminiApiKey,
        model = st.settings.geminiModel,
        videoUriOrUrl = videoUriOrUrl,
      ).onSuccess { res ->
        _uiState.update { it.copy(aiBusy = false, videoAiAnalysis = res, statusMessage = "動画AI要約＆カードを生成しました") }
      }.onFailure { err ->
        _uiState.update { it.copy(aiBusy = false, statusMessage = err.message) }
      }
    }
  }

  fun insertFlashcardsAsTapes(cards: List<Pair<String, String>>) {
    val st = _uiState.value
    val page = st.currentPage ?: return
    val newTapes = mutableListOf<TapeItem>()
    val newTexts = mutableListOf<TextBoxItem>()
    cards.take(10).forEachIndexed { i, (front, back) ->
      val y = 90f + i * 74f
      newTexts += TextBoxItem(x = 52f, y = y, widthDp = 280f, text = "Q. $front\nA. $back", fontSizeSp = 13f)
      newTapes += TapeItem(x = 52f, y = y + 22f, widthDp = 260f, heightDp = 28f, label = front.take(18))
    }
    val cur = st.pageObjects
    updateAndPersistObjects(page.id, cur.copy(textBoxes = cur.textBoxes + newTexts, tapes = cur.tapes + newTapes))
    reportStatus("暗記カード ${newTapes.size}枚をページへ貼付しました")
  }

  fun toggleInkReplay() {
    val st = _uiState.value
    if (st.inkReplayActive) {
      inkReplayJob?.cancel()
      _uiState.update { it.copy(inkReplayActive = false, inkReplayCutoffMs = null, statusMessage = "インク再生を終了しました") }
      return
    }
    replayLast=st.currentPageIndex
    replaySpeed=1f
    replaySeek=null
    replayPaused=false
    inkReplayJob?.cancel()
    inkReplayJob=viewModelScope.launch {
      var index=st.currentPageIndex
      try {
        while(index<=replayLast && index in st.pages.indices) {
          val page=st.pages[index]
          val items=if(index==st.currentPageIndex) st.layerStrokes else loadPageStrokes(page)
          val ordered=items.values.flatten().sortedBy {it.timestampMs}
          if(ordered.isNotEmpty()) {
            if(index!=st.currentPageIndex) selectPage(index)
            var step=0
            while(step<=100) {
              replaySeek?.let {step=it;replaySeek=null}
              val cut=ordered[(ordered.lastIndex*step.toLong()/100).toInt()].timestampMs
              _uiState.update {it.copy(inkReplayActive=true,replayProgress=step,inkReplayCutoffMs=cut)}
              delay((55/replaySpeed).toLong())
              if(!replayPaused) step++
            }
          } else if(index==st.currentPageIndex) reportStatus("このページには手書きがありません")
          index++
        }
      } finally { _uiState.update { it.copy(inkReplayActive=false,inkReplayCutoffMs=null) } }
    }
  }
  internal var replaySpeed=1f
  internal var replayLast=0
  internal var replaySeek:Int?=null
  internal val pauseState=androidx.compose.runtime.mutableStateOf(false)
  internal var replayPaused:Boolean
    get()=pauseState.value
    set(value){pauseState.value=value}

  fun insertAiHandwritingSummary() {
    val st = _uiState.value
    val page = st.currentPage ?: return
    val layerId = st.activeLayerId
    val text = st.aiResponseText?.takeIf { it.isNotBlank() } ?: st.citationAnswer?.answer?.takeIf { it.isNotBlank() }
    viewModelScope.launch {
      val content = if (!text.isNullOrBlank()) text else {
        val raw = st.pageObjects.textBoxes.joinToString("\n") { it.text }.ifBlank { "本日の重要ポイント" }
        GeminiApiClient.generateText(st.settings.geminiApiKey, st.settings.geminiModel, "3行で簡潔に要点をまとめてください:\n$raw").getOrElse { raw }
      }
      val synth = HandwrittenTextSynthesizer.synthesizeTextAsStrokes(
        text = content.take(180),
        originX = 64f,
        originY = 120f,
        colorHex = st.currentSlot.colorHex,
      )
      if (synth.isNotEmpty()) {
        val existing = _uiState.value.layerStrokes[layerId].orEmpty()
        val updated = existing + synth
        _uiState.update { cur ->
          val nextMap = cur.layerStrokes + (layerId to updated)
          cur.copy(layerStrokes = nextMap, stripLayerStrokes = cur.stripLayerStrokes + (page.id to nextMap), strokeRenderGeneration = cur.strokeRenderGeneration + 1L)
        }
        pushCurrentPageSnapshot()
        persistLayer(page.id, layerId, updated)
        reportStatus("手書きストローク風AI要約を配置しました")
      }
    }
  }

  fun sketchToImageCurrentPage(promptInput: String) {
    val st = _uiState.value
    val page = st.currentPage ?: return
    viewModelScope.launch {
      _uiState.update { it.copy(aiBusy = true, statusMessage = "スケッチ清書画像を生成中...") }
      val pageText = page.recognizedHandwritingText.ifBlank { promptInput.ifBlank { "clean textbook illustration diagram" } }
      val prompt = "Based on this study sketch context ($pageText), draw a clean, high-resolution educational illustration: ${promptInput.ifBlank { "polished textbook diagram on white background" }}"
      GeminiApiClient.generateImage(st.settings.geminiApiKey, st.settings.imageGenModel, prompt)
        .onSuccess { bytes ->
          val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
          if (bmp != null) {
            insertCapturedBitmap(bmp, Offset(397f, 420f))
          }
          _uiState.update { it.copy(aiBusy = false, statusMessage = "AI清書イラストをキャンバスに貼付しました") }
        }
        .onFailure { err ->
          _uiState.update { it.copy(aiBusy = false, statusMessage = err.message) }
        }
    }
  }

  fun generateEditableDiagramOnPage(topic: String) {
    val st = _uiState.value
    val page = st.currentPage ?: return
    viewModelScope.launch {
      _uiState.update { it.copy(aiBusy = true, statusMessage = "編集可能AI図解を生成中...") }
      V35AiWorkflows.generateEditableDiagram(st.settings.geminiApiKey, st.settings.geminiModel, topic)
        .onSuccess { (newShapes, newTexts) ->
          val cur = _uiState.value.pageObjects
          updateAndPersistObjects(page.id, cur.copy(shapes = cur.shapes + newShapes, textBoxes = cur.textBoxes + newTexts))
          _uiState.update { it.copy(aiBusy = false, statusMessage = "編集可能図解 (${newShapes.size}図形) を追加しました") }
        }
        .onFailure { err ->
          _uiState.update { it.copy(aiBusy = false, statusMessage = err.message) }
        }
    }
  }

  fun generateContentAiCoverArt() {
    val st = _uiState.value
    val meta = st.meta ?: return
    viewModelScope.launch {
      _uiState.update { it.copy(aiBusy = true, statusMessage = "ノート内容からAI表紙を生成中...") }
      val summaryHint = st.pages.firstOrNull()?.recognizedHandwritingText?.take(120)
        ?: st.pageObjects.textBoxes.firstOrNull()?.text?.take(120)
        ?: meta.title
      GeminiApiClient.generateImage(
        apiKey = st.settings.geminiApiKey,
        model = st.settings.imageGenModel,
        prompt = "Minimalist stylish vertical book cover illustration representing topic: ${meta.title}, context: $summaryHint. No text, clean editorial flat vector style.",
      ).onSuccess { bytes ->
        val fileName = "ai_cover_${System.currentTimeMillis()}.png"
        val dest = repository.resolveMediaFile(notebookId, fileName)
        withContext(Dispatchers.IO) { dest.outputStream().use { it.write(bytes) } }
        repository.updateNotebookCover(notebookId, meta.coverColorHex, com.mynote.app.data.CoverStyle.PHOTO, fileName)
        _uiState.update { it.copy(aiBusy = false, meta = meta.copy(coverStyle = com.mynote.app.data.CoverStyle.PHOTO, coverImageFileName = fileName), statusMessage = "内容連動AI表紙を設定しました") }
      }.onFailure { err ->
        _uiState.update { it.copy(aiBusy = false, statusMessage = err.message) }
      }
    }
  }

  fun gradeTapeWithFsrsRating(tapeId: String, rating: FsrsRating) {
    val st = _uiState.value
    val pageId = st.currentPage?.id ?: return
    val nextTapes = st.pageObjects.tapes.map { t ->
      if (t.id == tapeId) FsrsScheduler.scheduleReview(t, rating) else t
    }
    updateAndPersistObjects(pageId, st.pageObjects.copy(tapes = nextTapes))
    viewModelScope.launch {
      repository.recordStudyActivity(tapeReviewsDelta = 1)
    }
    reportStatus("FSRS 復習評価: ${rating.label} (${rating.stabilityFactorHint})")
  }

  fun exportDocumentMarkdown(outputStream: OutputStream) {
    val st = _uiState.value
    val meta = st.meta ?: return
    viewModelScope.launch {
      withContext(Dispatchers.IO) {
        val md = DocumentMarkdownHelper.toMarkdown(meta.title, st.documentBlocks, meta.id)
        outputStream.use { it.write(md.toByteArray(Charsets.UTF_8)) }
      }
      reportStatus("Markdown (.md) を書き出しました")
    }
  }

  fun importDocumentMarkdown(context: Context, uri: Uri) {
    viewModelScope.launch {
      val text = withContext(Dispatchers.IO) {
        context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }.orEmpty()
      }
      val (_, parsedBlocks) = DocumentMarkdownHelper.fromMarkdown(text)
      if (parsedBlocks.isNotEmpty()) {
        updateDocumentBlocks(_uiState.value.documentBlocks + parsedBlocks)
        reportStatus("Markdown から ${parsedBlocks.size} ブロックを取込ました")
      }
    }
  }

  fun importCustomFontFile(context: Context, uri: Uri) {
    viewModelScope.launch {
      val fileName = repository.importCustomFont(context, uri)
      if (fileName != null) {
        val fonts = repository.getFontDir().listFiles()?.map { it.name }.orEmpty()
        _uiState.update { it.copy(availableFonts = fonts, statusMessage = "カスタムフォント「$fileName」を導入しました") }
      } else {
        reportStatus("フォントファイルの読み込みに失敗しました")
      }
    }
  }

  fun refreshCalendarEvents(context: Context) {
    viewModelScope.launch {
      val cals = DeviceCalendarSyncManager.listAvailableCalendars(context)
      val (s, e) = DeviceCalendarSyncManager.queryTodayRangeMillis()
      val events = DeviceCalendarSyncManager.queryEventsForRange(context, s, e)
      _uiState.update { it.copy(deviceCalendars = cals, todayCalendarEvents = events) }
    }
  }

  fun insertCalendarAgenda(events: List<CalendarAgendaEvent>) {
    val text = DeviceCalendarSyncManager.formatAgendaTextForPlanner(events)
    addTextBox(text, Offset(60f, 110f))
    reportStatus("本日の予定 (${events.size}件) をページへ挿入しました")
  }

  fun pushTaskToCalendar(context: Context, calendarId: Long, title: String, start: Long, minutes: Int) {
    viewModelScope.launch {
      DeviceCalendarSyncManager.insertEventToCalendar(
        context = context,
        calendarId = calendarId,
        title = title,
        startMillis = start, durationMinutes = minutes,
      ).onSuccess {
        refreshCalendarEvents(context)
        reportStatus("カレンダーに予定を登録しました")
      }.onFailure { err ->
        reportStatus(err.message ?: "カレンダー登録に失敗しました")
      }
    }
  }

  fun exportNotebookDocx(outputStream: OutputStream) = exportOffice(outputStream,false)
  fun exportNotebookPptx(outputStream: OutputStream) = exportOffice(outputStream,true)
  private var officeJob: Job? = null
  fun stopOfficeExport() { officeJob?.cancel() }

  private fun exportOffice(output: OutputStream, slides: Boolean) {
    val doc = snapshotCurrentDocument()
    if (doc == null || officeJob?.isActive == true) {
      runCatching { output.close() }
      reportStatus("他の書き出しや読み込みが終わってから再試行してください")
      return
    }
    officeJob = viewModelScope.launch {
      try {
        output.use {
          waitForPageWrites()
          writeOffice(repository,doc,it,slides) { page ->
            _uiState.update { state -> state.copy(officeProgress = "$page / ${doc.pages.size}") }
          }
        }
        reportStatus(if (slides) "PowerPointを保存しました" else "Wordを保存しました")
      } catch (cancel: kotlinx.coroutines.CancellationException) {
        reportStatus("書き出しを中止しました。未完成のファイルは使わないでください")
        throw cancel
      } catch (_: Exception) {
        reportStatus("書き出しに失敗しました。空き容量を確認し、別名で再試行してください")
      } catch (_: OutOfMemoryError) {
        reportStatus("メモリが不足しました。アプリを開き直して再試行してください")
      } finally { _uiState.update { it.copy(officeProgress = null) } }
    }
  }

  fun exportCurrentPageDxf(outputStream: OutputStream) {
    val st = _uiState.value
    val page = st.currentPage ?: return
    viewModelScope.launch {
      withContext(Dispatchers.IO) {
        val paired = page.layers.map { lm -> lm to st.layerStrokes[lm.id].orEmpty() }
        val dxf = ProCadExporter.buildDxfString(page.totalWidthDp, page.totalHeightDp, paired, st.pageObjects)
        outputStream.use { it.write(dxf.toByteArray(Charsets.UTF_8)) }
      }
      reportStatus("AutoCAD DXF (.dxf) を書き出しました")
    }
  }

  fun exportCurrentPagePsd(outputStream: OutputStream) {
    val st = _uiState.value
    val meta = st.meta ?: return
    val page = st.currentPage ?: return
    viewModelScope.launch {
      withContext(Dispatchers.IO) {
        val w = page.totalWidthDp.toInt().coerceIn(200, 1600)
        val h = page.totalHeightDp.toInt().coerceIn(200, 2200)
        val merged = PdfHelper.renderPageToBitmap(repository, notebookId, meta, page, scalePxPerDp = 1f)
        val layerBmps = page.layers.filter { it.isVisible }.map { lm ->
          val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
          val c = android.graphics.Canvas(bmp)
          val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { style = android.graphics.Paint.Style.STROKE }
          st.layerStrokes[lm.id].orEmpty().forEach { ts ->
            paint.color = ts.stroke.brush.colorLong.toInt()
            paint.strokeWidth = ts.stroke.brush.size.coerceAtLeast(1f)
            val pts = ShapeRecognizer.extractPoints(ts.stroke)
            if (pts.size >= 2) {
              val p = android.graphics.Path().apply {
                moveTo(pts[0].x, pts[0].y)
                for (i in 1 until pts.size) lineTo(pts[i].x, pts[i].y)
              }
              c.drawPath(p, paint)
            }
          }
          lm.name to bmp
        }
        try {
          outputStream.use { ProCadExporter.writeLayeredPsd(it, w, h, layerBmps, merged) }
        } finally {
          merged.recycle()
          layerBmps.forEach { it.second.recycle() }
        }
      }
      reportStatus("レイヤー保持 PSD (.psd) を書き出しました")
    }
  }

  fun exportCurrentPageCleanSvg(outputStream: OutputStream) {
    val st = _uiState.value
    val page = st.currentPage ?: return
    viewModelScope.launch {
      withContext(Dispatchers.IO) {
        val paired = page.layers.map { lm -> lm to st.layerStrokes[lm.id].orEmpty() }
        val svg = ProCadExporter.buildCleanVectorSvg(page.totalWidthDp, page.totalHeightDp, paired, st.pageObjects)
        outputStream.use { it.write(svg.toByteArray(Charsets.UTF_8)) }
      }
      reportStatus("クリーンベクター SVG (.svg) を書き出しました")
    }
  }

  // --- v4.0 Next-Gen Tools & Workflows ---

  fun beautifySelectedStrokes() {
    val st = _uiState.value
    val indices = st.selectedStrokeIndices
    val pageId = st.currentPage?.id ?: return
    val layerId = st.activeLayerId
    val strokes = st.layerStrokes[layerId].orEmpty()
    if (indices.isEmpty()) {
      reportStatus("美文字化する手書き文字をなげなわで囲んでください")
      return
    }
    val selected = indices.sorted().mapNotNull { strokes.getOrNull(it) }
    val beautified = com.mynote.app.data.HandwritingBeautifier.beautifyStrokes(selected, strength = 0.7f)
    var pos = 0
    val nextStrokes = strokes.mapIndexed { idx, orig ->
      if (idx in indices) beautified.getOrNull(pos++) ?: orig else orig
    }
    _uiState.update { cur ->
      val nextMap = cur.layerStrokes + (layerId to nextStrokes)
      cur.copy(
        layerStrokes = nextMap,
        stripLayerStrokes = cur.stripLayerStrokes + (pageId to nextMap),
        strokeRenderGeneration = cur.strokeRenderGeneration + 1L,
        statusMessage = "選択文字を美文字整列しました",
      )
    }
    pushCurrentPageSnapshot()
    persistLayer(pageId, layerId, nextStrokes)
  }

  fun reflowSelectedStrokesToWidth(targetWidthDp: Float) {
    val st = _uiState.value
    val indices = st.selectedStrokeIndices
    val pageId = st.currentPage?.id ?: return
    val layerId = st.activeLayerId
    val strokes = st.layerStrokes[layerId].orEmpty()
    if (indices.isEmpty()) return
    val selected = indices.sorted().mapNotNull { strokes.getOrNull(it) }
    val reflowed = com.mynote.app.data.SmartInkReflowEngine.reflowTimedStrokes(selected, targetWidthDp)
    var pos = 0
    val nextStrokes = strokes.mapIndexed { idx, orig ->
      if (idx in indices) reflowed.getOrNull(pos++) ?: orig else orig
    }
    _uiState.update { cur ->
      val nextMap = cur.layerStrokes + (layerId to nextStrokes)
      cur.copy(
        layerStrokes = nextMap,
        stripLayerStrokes = cur.stripLayerStrokes + (pageId to nextMap),
        strokeRenderGeneration = cur.strokeRenderGeneration + 1L,
        statusMessage = "幅 ${targetWidthDp.toInt()} dp に手書きリフローしました",
      )
    }
    pushCurrentPageSnapshot()
    persistLayer(pageId, layerId, nextStrokes)
  }

  fun saveAndSelectCustomBrush(profile: com.mynote.app.data.CustomBrushProfile) {
    updateSettingsInline { cur ->
      val existing = cur.customBrushes.filterNot { it.id == profile.id }
      cur.copy(
        customBrushes = listOf(profile) + existing,
        activeCustomBrushId = profile.id,
      )
    }
    reportStatus("カスタムブラシ「${profile.name}」を適用しました")
  }

  fun clearActiveCustomBrush() {
    updateSettingsInline { it.copy(activeCustomBrushId = null) }
    reportStatus("標準ブラシに戻しました")
  }

  fun importCustomBrushJson(rawJson: String) {
    com.mynote.app.data.CustomBrushEngine.importBrushProfileJson(rawJson)
      .onSuccess { saveAndSelectCustomBrush(it) }
      .onFailure { reportStatus("カスタムブラシ JSON の形式が正しくありません") }
  }

  private var nudgeWorkingStrokes: List<TimedStroke>? = null

  fun nudgeStrokesAt(worldPos: Offset, deltaWorld: Offset, radiusDp: Float) {
    val st = _uiState.value
    val pageId = st.currentPage?.id ?: return
    val layerId = st.activeLayerId
    if (layerId.isEmpty() || st.activeLayer?.isLocked == true) return
    val working = nudgeWorkingStrokes ?: st.layerStrokes[layerId].orEmpty()
    var changed = false
    val nextList = working.map { item ->
      val nudged = com.mynote.app.data.StrokePostEditEngine.nudgeTimedStroke(item, worldPos - stripOrigin(st), deltaWorld, radiusDp)
      if (nudged != null) {
        changed = true
        nudged
      } else {
        item
      }
    }
    if (changed) {
      nudgeWorkingStrokes = nextList
      _uiState.update { cur ->
        val nextMap = cur.layerStrokes + (layerId to nextList)
        cur.copy(
          layerStrokes = nextMap,
          stripLayerStrokes = cur.stripLayerStrokes + (pageId to nextMap),
          strokeRenderGeneration = cur.strokeRenderGeneration + 1L,
        )
      }
    }
  }

  fun commitNudge() {
    val finalList = nudgeWorkingStrokes ?: return
    nudgeWorkingStrokes = null
    val pageId = _uiState.value.currentPage?.id ?: return
    val layerId = _uiState.value.activeLayerId
    pushCurrentPageSnapshot()
    persistLayer(pageId, layerId, finalList)
  }

  fun computeLastDrawnSpanDp(): Float? {
    val st = _uiState.value
    val lastShape = st.pageObjects.shapes.lastOrNull()
    if (lastShape != null) {
      return kotlin.math.hypot(lastShape.x2 - lastShape.x1, lastShape.y2 - lastShape.y1)
    }
    val lastStroke = st.layerStrokes[st.activeLayerId]?.lastOrNull()?.stroke ?: return null
    val pts = ShapeRecognizer.extractPoints(lastStroke)
    if (pts.size < 2) return null
    return kotlin.math.hypot(pts.last().x - pts.first().x, pts.last().y - pts.first().y)
  }

  fun updatePageScaleConfig(cfg: com.mynote.app.data.PageScaleConfig) {
    val st = _uiState.value
    val page = st.currentPage ?: return
    val nextPages = st.pages.map { p -> if (p.id == page.id) p.copy(scaleConfig = cfg) else p }
    _uiState.update { it.copy(pages = nextPages, statusMessage = if (cfg.enabled) "CAD縮尺 (${cfg.scaleRatioLabel} / ${cfg.unit.symbol}) を適用" else "CAD縮尺表示をオフにしました") }
    viewModelScope.launch { persistDocument() }
  }

  fun setInfiniteTileGuide(tileSize: com.mynote.app.data.InfiniteTileSize) {
    val st = _uiState.value
    val page = st.currentPage ?: return
    val nextPages = st.pages.map { p -> if (p.id == page.id) p.copy(infiniteTileGuide = tileSize) else p }
    _uiState.update { it.copy(pages = nextPages, statusMessage = "タイルガイド: ${tileSize.displayName}") }
    viewModelScope.launch { persistDocument() }
  }

  fun exportInfiniteTiledPdf(
    context: Context,
    tileSize: com.mynote.app.data.InfiniteTileSize,
    outputStream: OutputStream,
  ) {
    val doc = snapshotCurrentDocument() ?: return
    viewModelScope.launch {
      reportStatus("タイルPDF分割書き出し中...")
      val count = com.mynote.app.data.InfiniteCanvasTilingExporter.exportInfiniteCanvasTiledPdf(
        repository = repository,
        notebookId = notebookId,
        document = doc,
        tileSize = tileSize,
        outputStream = outputStream,
        context = context,
      )
      reportStatus("${tileSize.displayName} タイル PDF (${count}ページ) を書き出しました")
    }
  }

  fun exportNotebookAnkiApkg(context: Context, outputStream: OutputStream, newCopy:Boolean=false) {
    val st = _uiState.value
    val doc = snapshotCurrentDocument() ?: return
    viewModelScope.launch {
      val objectsMap = withContext(Dispatchers.IO) {
        doc.pages.associate { p ->
          p.id to (if (p.id == st.currentPage?.id) st.pageObjects else repository.loadPageObjects(notebookId, p.id))
        }
      }
      val specs = com.mynote.app.data.AnkiApkgExporter.buildCardSpecsFromNotebook(doc.meta.title, doc.pages, objectsMap)
      val written = com.mynote.app.data.AnkiApkgExporter.exportNotebookToAnkiApkg(context, doc.meta.title, specs, outputStream, notebookId, newCopy)
      reportStatus("Anki デッキ (${written}カード .apkg) を書き出しました")
    }
  }

  fun prepareStemSolverFromSelection(): String {
    val st = _uiState.value
    val activeId = st.activeLayerId
    val selected = if (st.selectedStrokeIndices.isNotEmpty()) {
      val list = st.layerStrokes[activeId].orEmpty()
      st.selectedStrokeIndices.mapNotNull { list.getOrNull(it) }
    } else {
      st.layerStrokes[activeId].orEmpty().takeLast(6)
    }
    return selected.let { list ->
      if (list.isEmpty()) "" else st.extractedLatexCode.ifBlank { "" }
    }
  }

  fun openStemSolverWithSelection(onReady: () -> Unit) {
    val st = _uiState.value
    val activeId = st.activeLayerId
    val selected = if (st.selectedStrokeIndices.isNotEmpty()) {
      val list = st.layerStrokes[activeId].orEmpty()
      st.selectedStrokeIndices.mapNotNull { list.getOrNull(it) }
    } else emptyList()
    if (selected.isEmpty()) {
      _uiState.update { it.copy(stemSolverInitialInput = st.extractedLatexCode) }
      onReady()
      return
    }
    viewModelScope.launch {
      val ocr = HandwritingRecognizer.recognizeStrokes(selected, "en").getOrNull().orEmpty()
      _uiState.update { it.copy(stemSolverInitialInput = ocr) }
      onReady()
    }
  }

  fun insertStemResultToPage(summary: String, latex: String) {
    val text = if (latex.isNotBlank()) "$summary\nLaTeX: $latex" else summary
    addTextBox(text, Offset(72f, 180f))
    reportStatus("STEM 計算結果＋LaTeX を貼付しました")
  }

  fun beautifyDiagramOnCurrentPage() {
    val st = _uiState.value
    val page = st.currentPage ?: return
    val layerId = st.activeLayerId
    val strokes = st.layerStrokes[layerId].orEmpty()
    val res = com.mynote.app.data.DiagramBeautifierAndPptxExporter.beautifyDiagramFromShapesAndStrokes(
      existingShapes = st.pageObjects.shapes,
      strokes = strokes,
      defaultColorHex = st.currentSlot.colorHex,
    )
    if (res.nodes.isEmpty() && res.connectors.isEmpty()) {
      reportStatus("清書対象の図形・フロー矢印が見つかりませんでした")
      return
    }
    val cleaned=res.nodes+res.connectors
    val combinedShapes = cleaned+st.pageObjects.shapes.filter{old->cleaned.none{it.id==old.id}}
    val nextObjs = st.pageObjects.copy(shapes = combinedShapes, textBoxes = st.pageObjects.textBoxes + res.labels)
    updateAndPersistObjects(page.id, nextObjs)
    reportStatus("図解を清書しました（ノード ${res.nodes.size} / 接続矢印 ${res.connectors.size}）")
  }

  fun exportEditableDiagramPptx(uri: android.net.Uri) {
    val st = _uiState.value
    val meta = st.meta ?: return
    val page = st.currentPage ?: return
    viewModelScope.launch {
      try {
        withContext(Dispatchers.IO) {
          val stream = getApplication<Application>().contentResolver.openOutputStream(uri) ?: throw java.io.IOException()
          stream.use { out ->
            com.mynote.app.data.DiagramBeautifierAndPptxExporter.exportEditableDiagramPptx(
              title = "${meta.title} 図解",
              shapes = st.pageObjects.shapes,
              textBoxes = st.pageObjects.textBoxes,
              pageWidthDp = page.totalWidthDp,
              pageHeightDp = page.totalHeightDp,
              outputStream = out,
            )
          }
        }
        reportStatus("編集可能なPowerPoint図形を書き出しました")
      } catch (e: kotlinx.coroutines.CancellationException) {
        throw e
      } catch (_: Exception) {
        reportStatus("PPTXを保存できませんでした。保存先と空き容量を確認してください")
      }
    }
  }

  fun openWikipediaSidebar(query: String = "") {
    _uiState.update { it.closeAllSidePanels().copy(showWikipediaSidebar = true, wikipediaInitialQuery = query.ifBlank { it.wikipediaInitialQuery }) }
  }

  fun closeWikipediaSidebar() {
    _uiState.update { it.copy(showWikipediaSidebar = false) }
  }

  fun searchLassoInWikipedia() {
    val st = _uiState.value
    val list = st.layerStrokes[st.activeLayerId].orEmpty()
    val selected = st.selectedStrokeIndices.sorted().mapNotNull { list.getOrNull(it) }
    if (selected.isEmpty()) {
      openWikipediaSidebar("")
      return
    }
    viewModelScope.launch {
      val txt = HandwritingRecognizer.recognizeStrokes(selected, "ja").getOrNull().orEmpty().trim()
      openWikipediaSidebar(txt)
    }
  }

  fun insertWikipediaCitedText(title: String, excerpt: String, pageUrl: String) {
    val formatted = com.mynote.app.data.WikipediaApiClient.formatCitationExcerpt(title, excerpt, pageUrl)
    addTextBox(formatted+"\n参照日 "+java.time.LocalDate.now(), Offset(64f, 160f))
    reportStatus("Wikipedia 出典付き抜粋をノートへ貼付しました")
  }

  fun insertWikipediaCitedImageBytes(bytes: ByteArray, caption: String) {
    insertImageBytesToCurrentPage(bytes, caption)
  }

  fun openCommentThread(threadId: String?) {
    _uiState.update { it.copy(activeCommentThreadId = threadId) }
  }

  fun addPageComment(text: String, worldPos: Offset = Offset(110f, 120f)) {
    val st = _uiState.value
    val page = st.currentPage ?: return
    val thread = com.mynote.app.data.PageCommentThread(
      x = worldPos.x,
      y = worldPos.y,
      author = st.settings.collabDisplayName.ifBlank { "自分" },
      body = text.trim(),
    )
    updateAndPersistObjects(page.id, st.pageObjects.copy(comments = st.pageObjects.comments + thread))
    reportStatus("コメントスレッドを追加しました")
  }

  fun replyPageComment(threadId: String, replyText: String) {
    val st = _uiState.value
    val page = st.currentPage ?: return
    val author = st.settings.collabDisplayName.ifBlank { "自分" }
    val next = st.pageObjects.comments.map { th ->
      if (th.id == threadId) th.copy(replies = th.replies + com.mynote.app.data.PageCommentReply(author = author, text = replyText.trim()))
      else th
    }
    updateAndPersistObjects(page.id, st.pageObjects.copy(comments = next))
  }

  fun toggleResolveComment(threadId: String) {
    val st = _uiState.value
    val page = st.currentPage ?: return
    val next = st.pageObjects.comments.map { th ->
      if (th.id == threadId) th.copy(isResolved = !th.isResolved) else th
    }
    updateAndPersistObjects(page.id, st.pageObjects.copy(comments = next))
  }

  fun deleteCommentThread(threadId: String) {
    val st = _uiState.value
    val page = st.currentPage ?: return
    val next = st.pageObjects.comments.filterNot { it.id == threadId }
    updateAndPersistObjects(page.id, st.pageObjects.copy(comments = next))
  }

  private suspend fun enableMirror():Boolean {
    val server=com.mynote.app.data.LocalHttpMirrorServer
    val url=withContext(Dispatchers.IO) { server.start(repository,only=notebookId) }
    if(url.isBlank()) { reportStatus("共有を開始できません。Wi-Fiと端末の鍵を確認してください"); return false }
    server.setIncomingCollabOpListener { target,op ->
      if(target==notebookId) applyIncomingCollabOp(op)
      else (repository as? com.mynote.app.data.FileNotebookRepository)?.appendShared(target,op)==true
    }
    _uiState.update {it.copy(isMirrorServerRunning=true,mirrorServerUrl=url,statusMessage="HTTPS共有を開始しました")}
    return true
  }
  fun toggleMirrorServer() {
    if(com.mynote.app.data.LocalHttpMirrorServer.isRunning) {
      com.mynote.app.data.LocalHttpMirrorServer.stop()
      _uiState.update {it.copy(isMirrorServerRunning=false,mirrorServerUrl="",activeShareLink=null,statusMessage="共有を停止しました")}
    } else viewModelScope.launch { enableMirror() }
  }
  fun revokeCollabShareLink() {
    com.mynote.app.data.CollabRoomHub.revoke(notebookId)
    _uiState.update { it.copy(activeShareLink=null,statusMessage="このノートの共有リンクを無効にしました") }
  }
  fun createCollabShareLink(password:String,allowGuestEdit:Boolean,commentOnly:Boolean) {
    viewModelScope.launch {
      if(!enableMirror()) return@launch
      val cfg=withContext(Dispatchers.Default) {
        com.mynote.app.data.CollabRoomHub.createShareLink(notebookId,password,allowGuestEdit,commentOnly)
      }
      _uiState.update { it.copy(activeShareLink=cfg,statusMessage="共有リンクを発行しました") }
    }
  }

  private suspend fun applyIncomingCollabOp(op:com.mynote.app.data.CollabOp):Boolean=withContext(Dispatchers.Main.immediate) {
    val state=_uiState.value
    val page=state.pages.getOrNull(op.pageIndex) ?: return@withContext false
    if(op.pageId!=null && op.pageId!=page.id) return@withContext false
    if(!viewModelScope.isActive) return@withContext false
    val saved=kotlinx.coroutines.CompletableDeferred<Boolean>()
    val write:suspend ()->Boolean=if(page.id!=state.currentPage?.id) {
      suspend { (repository as? com.mynote.app.data.FileNotebookRepository)?.appendShared(notebookId,op)==true }
    } else if(op.kind==com.mynote.app.data.CollabOpKind.ADD_STROKE_POINTS) {
      val layer=page.layers.firstOrNull {it.isVisible && !it.isLocked} ?: return@withContext false
      val old=state.layerStrokes[layer.id].orEmpty()
      val next=if(old.any {it.groupId=="shared-"+op.id}) old else old+op.ink()
      val layers=state.layerStrokes+(layer.id to next)
      _uiState.update { it.copy(layerStrokes=layers,stripLayerStrokes=it.stripLayerStrokes+(page.id to layers),
        strokeRenderGeneration=it.strokeRenderGeneration+1) }
      suspend { repository.saveLayerStrokes(notebookId,page.id,layer.id,next); true }
    } else {
      val objects=state.pageObjects.withOp(op)
      _uiState.update { it.copy(pageObjects=objects,stripPageObjects=it.stripPageObjects+(page.id to objects)) }
      suspend { repository.savePageObjects(notebookId,page.id,objects); true }
    }
    if(persistenceQueue.trySend {
        try { saved.complete(write()) } catch(e:Exception){ saved.complete(false); throw e }
      }.isFailure) return@withContext false
    val ok=saved.await()
    if(ok) {
      if(page.id!=state.currentPage?.id) _uiState.update {it.copy(stripPageObjects=it.stripPageObjects-page.id,stripLayerStrokes=it.stripLayerStrokes-page.id)}
      scheduleDeferredMetaFlush()
    }
    ok
  }

  fun toggleEinkMode(enabled: Boolean) {
    updateSettingsInline {
      it.copy(
        einkModeEnabled = enabled,
        priorPaperTheme = if(enabled && !it.einkModeEnabled) it.themePreset else if(enabled) it.priorPaperTheme else null,
        themePreset = if (enabled) com.mynote.app.data.AppThemePreset.EINK_HIGH_CONTRAST else it.priorPaperTheme ?: com.mynote.app.data.AppThemePreset.TEAL,
      )
    }
    reportStatus(if (enabled) "E-Ink 高コントラスト＆アニメ停止を有効化しました" else "通常カラー表示に戻しました")
  }

  override fun onCleared() {
    if(_uiState.value.isMirrorServerRunning) com.mynote.app.data.LocalHttpMirrorServer.stop()
    stagedMovie?.delete()
    deferredMetaFlushJob?.cancel()
    val docSnap = snapshotCurrentDocument()
    val curPage = _uiState.value.currentPage
    val curObjects = _uiState.value.pageObjects
    val version = editVersion
    val strokesDelta = pendingStudyStrokes
    pendingStudyStrokes = 0
    persistenceQueue.trySend {
      if (curPage != null) {
        repository.flushPageObjects(notebookId, curPage.id, curObjects)
      }
      if (docSnap != null) {
        commitEditor(docSnap)
      }
      _uiState.update { if (editVersion == version) it.copy(savingEdits = false) else it }
      if (strokesDelta > 0) {
        repository.recordStudyActivity(strokesDelta = strokesDelta)
      }
      if (docSnap != null) repository.pruneOrphanMediaFiles(notebookId)
    }
    persistenceQueue.trySend {
      idleWork.close()
      if (repository is com.mynote.app.data.FileNotebookRepository) com.mynote.app.data.SingleFileSync.exitEditor(getApplication<Application>())
    }
    persistenceQueue.close()
    ambientSoundEngine.stop()
    liveSpeechTranscriber.stop()
    penFeedbackManager.release()
    immersiveReaderManager.shutdown()
    // audioSyncManager is shared via GlobalAudioSessionHolder so recordings continue across tab switches (C-06).
    liveMathJob?.cancel()
    pageLoadJob?.cancel()
    stripLoadJob?.cancel()
    transcribeAudioJob?.cancel()
    timerJob?.cancel()
    laserTickerJob?.cancel()
    _uiState.update {
      it.copy(
        pdfBitmap = null,
        spreadNextPdfBitmap = null,
        stripPdfBitmaps = emptyMap(),
        foldComparePdfBitmap = null,
      )
    }
    super.onCleared()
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

internal fun matchingExcerpt(text: String, query: String): String? {
  if (query.isBlank()) return null
  val offset = text.indexOf(query, ignoreCase = true)
  if (offset < 0) return null
  val from = (offset - 16).coerceAtLeast(0)
  val to = (offset + query.length + 38).coerceAtMost(text.length)
  return (if (from > 0) "…" else "") + text.substring(from, to).replace('\n', ' ') +
    (if (to < text.length) "…" else "")
}
internal fun pasteOffset(source: Rect?, center: Offset?): Offset =
  if (source != null && center != null) center - source.center else Offset(28f, 28f)