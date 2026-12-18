package com.mynote.app.ui.home

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.mynote.app.data.AppSettings
import com.mynote.app.data.AskNotesCitationResult
import com.mynote.app.data.AudioOverviewManager
import com.mynote.app.data.COVER_COLOR_PRESETS
import com.mynote.app.data.CoverStyle
import com.mynote.app.data.CsvTableStamp
import com.mynote.app.data.CustomStamp
import com.mynote.app.data.DailyStudyMetric
import com.mynote.app.data.DigitalDiaryGenerator
import com.mynote.app.data.DocumentMarkdownHelper
import com.mynote.app.data.DriveAuthManager
import com.mynote.app.data.DriveAuthOutcome
import com.mynote.app.data.DriveBackupFile
import com.mynote.app.data.DueTapeItem
import com.mynote.app.data.FileNotebookRepository
import com.mynote.app.data.FsrsRating
import com.mynote.app.data.GalleryCoverPreset
import com.mynote.app.data.GalleryPaperPreset
import com.mynote.app.data.GalleryStickerPreset
import com.mynote.app.data.GeminiApiClient
import com.mynote.app.data.GoogleDriveClient
import com.mynote.app.data.GoogleDriveShareHelper
import com.mynote.app.data.ImageItem
import com.mynote.app.data.KanariaModelManager
import com.mynote.app.data.KanariaModelState
import com.mynote.app.data.MyNoteAiAgent
import com.mynote.app.data.MyNotePackBundle
import com.mynote.app.data.MyNotePackManager
import com.mynote.app.data.NotebookDocument
import com.mynote.app.data.NotebookFolder
import com.mynote.app.data.NotebookMeta
import com.mynote.app.data.NotebookMode
import com.mynote.app.data.NotebookRepository
import com.mynote.app.data.NotebookSortOrder
import com.mynote.app.data.PageMeta
import com.mynote.app.data.PageObjects
import com.mynote.app.data.PaperOrientation
import com.mynote.app.data.PaperSize
import com.mynote.app.data.PaperTemplate
import com.mynote.app.data.PaperTexture
import com.mynote.app.data.PdfExportOptions
import com.mynote.app.data.PdfHelper
import com.mynote.app.data.SafFolderSyncManager
import com.mynote.app.data.SmartAccessBundle
import com.mynote.app.data.TextBoxItem
import com.mynote.app.data.V35AiWorkflows
import com.mynote.app.data.WearVoiceSyncManager
import com.mynote.app.data.WebDavConfig
import com.mynote.app.data.WebDavSyncClient
import com.mynote.app.widget.MyNoteHomeWidgetProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.OutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

enum class NotebookFilter(val label: String) {
  ALL("すべて"),
  PINNED("お気に入り"),
  UNFILED("未分類"),
  UNTAGGED("タグなし"),
  PAGED("ページ形式"),
  INFINITE("無限キャンバス"),
  DOCUMENT("ドキュメント"),
  PDF("PDF"),
  TRASH("ゴミ箱"),
}

data class NotebookListUiState(
  val notebooks: List<NotebookMeta> = emptyList(),
  val allActiveNotebooks: List<NotebookMeta> = emptyList(),
  val folders: List<NotebookFolder> = emptyList(),
  val visibleFolders: List<NotebookFolder> = emptyList(),
  val folderNotebookCounts: Map<String, Int> = emptyMap(),
  val folderSubfolderCounts: Map<String, Int> = emptyMap(),
  val isHierarchyMode: Boolean = true,
  val selectedFolderId: String? = null,
  val allTags: List<String> = emptyList(),
  val selectedTag: String? = null,
  val sortOrder: NotebookSortOrder = NotebookSortOrder.UPDATED_DESC,
  val pinFirst: Boolean = true,
  val folderOnly: Boolean = false,
  val recent: Map<String, Long>? = null,
  val isListView: Boolean = false,
  val isSelectionMode: Boolean = false,
  val selectedNotebookIds: Set<String> = emptySet(),
  val searching: Boolean = false,
  val searchQuery: String = "",
  val filter: NotebookFilter = NotebookFilter.ALL,
  val settings: AppSettings = AppSettings(),
  val driveFiles: List<DriveBackupFile> = emptyList(),
  val driveDocsToImport: List<DriveBackupFile> = emptyList(),
  val isDriveBusy: Boolean = false,
  val availableModels: List<String> = emptyList(),
  val isFetchingModels: Boolean = false,
  val isGeneratingCover: Boolean = false,
  val studyStats: List<DailyStudyMetric> = emptyList(),
  val customFonts: List<String> = emptyList(),
  val dueFsrsTapes: List<DueTapeItem> = emptyList(),
  val customCsvStamps: List<CsvTableStamp> = emptyList(),
  val isAskingCrossAi: Boolean = false,
  val crossAiAnswer: String? = null,
  val crossAiError: String? = null,
  val smartAccessBundle: SmartAccessBundle? = null,
  val isWebDavBusy: Boolean = false,
  val isV35Busy: Boolean = false,
  val audioOverviewScript: String = "",
  val audioOverviewWavFile: File? = null,
  val citationAnswer: AskNotesCitationResult? = null,
  val isCompanionRunning: Boolean = com.mynote.app.data.LocalHttpMirrorServer.isRunning,
  val companionUrl: String = if (isCompanionRunning) com.mynote.app.data.LocalHttpMirrorServer.getMirrorUrl() else "",
  val kanariaModelState: KanariaModelState = KanariaModelState(),
  val isLoading: Boolean = true,
  val shelfLoadFailed: Boolean = false,
  val pdfProgress: String? = null,
  val undoTrashIds: List<String> = emptyList(),
  val statusMessage: String? = null,
) {
  val showBackupWarningBanner: Boolean
    get() = allActiveNotebooks.size >= 3 &&
      settings.lastBackupAtMs > 0L &&
      (System.currentTimeMillis() - settings.lastBackupAtMs) > 14L * 24L * 60L * 60L * 1000L ||
      (allActiveNotebooks.size >= 3 && settings.lastBackupAtMs == 0L)

  val isCurrentShelfEmpty: Boolean
    get() = visibleFolders.isEmpty() && notebooks.isEmpty()
}

internal fun pdfImportSummary(imported: Int, total: Int): String = when {
  imported == total -> "PDFを${imported}冊読み込みました"
  imported == 0 -> "PDFを開けません。パスワード保護やファイルの状態を確認してください"
  else -> "${imported}冊を保存しました。残り${total - imported}冊はPDFの保護や破損を確認してください"
}

private fun searchTerms(query: String) = com.mynote.app.data.notebookSearchTerms(query)

private fun matchesNoteFields(meta: NotebookMeta, terms: List<String>): Boolean {
  val fields = (listOf(meta.title) + meta.tags).map { com.mynote.app.data.notebookSearchKey(it) }
  return terms.all { term -> fields.any { term in it } }
}

internal data class HomeShelfSnapshot(
  val sortedFolders: List<NotebookFolder>,
  val visibleFolders: List<NotebookFolder>,
  val notebooks: List<NotebookMeta>,
  val effectiveFolderId: String?,
  val effectiveTag: String?,
  val allTags: List<String>,
  val folderNotebookCounts: Map<String, Int>,
  val folderSubfolderCounts: Map<String, Int>,
  val isHierarchyMode: Boolean,
)

internal fun computeHomeShelfSnapshot(
  active: List<NotebookMeta>,
  trashed: List<NotebookMeta>,
  folders: List<NotebookFolder>,
  filter: NotebookFilter,
  query: String,
  selectedFolderId: String?,
  selectedTag: String?,
  sortOrder: NotebookSortOrder,
  contentMatchedNotebookIds: Set<String> = emptySet(),
  pinFirst: Boolean = true,
  folderOnly: Boolean = false,
  recent: Map<String, Long>? = null,
): HomeShelfSnapshot {
  val sortedFolders = folders.distinctBy { it.id }.sortedBy { it.sortOrder }
  val validFolderIds = sortedFolders.map { it.id }.toSet()
  val effectiveFolderId = selectedFolderId?.takeIf { it in validFolderIds }
  val folderNotebookCounts = active.mapNotNull { it.folderId }.groupingBy { it }.eachCount()
  val folderSubfolderCounts = sortedFolders
    .mapNotNull { it.parentId?.takeIf { pid -> pid in validFolderIds } }
    .groupingBy { it }
    .eachCount()
  val parents = sortedFolders.associateBy { it.id }
  val allTags = active.filter { it.canShowCover(parents) }.flatMap { it.tags }.distinct().sorted()
  val effectiveTag = selectedTag?.takeIf { it in allTags }
  val isHierarchyMode = recent == null && filter == NotebookFilter.ALL && query.isBlank() && effectiveTag == null

  val visibleFolders = if (!isHierarchyMode) {
    emptyList()
  } else if (effectiveFolderId == null) {
    sortedFolders.filter { it.parentId == null || it.parentId !in validFolderIds }
  } else {
    sortedFolders.filter { it.parentId == effectiveFolderId }
  }

  val source = if (filter == NotebookFilter.TRASH) trashed else active
  val terms = searchTerms(query)
  val filtered = source.distinctBy { it.id }.filter { meta ->
    if (!isHierarchyMode && filter != NotebookFilter.TRASH && !meta.canShowCover(parents)) return@filter false
    val matchesFolder = if (isHierarchyMode || (folderOnly && effectiveFolderId != null && filter != NotebookFilter.TRASH)) {
      if (effectiveFolderId == null) {
        meta.folderId == null || meta.folderId !in validFolderIds
      } else {
        meta.folderId == effectiveFolderId
      }
    } else {
      true
    }
    val matchesTag = effectiveTag == null || meta.tags.any {
      it == effectiveTag || it.startsWith("$effectiveTag/")
    }
    val matchesQuery = terms.isEmpty() || meta.id in contentMatchedNotebookIds ||
      matchesNoteFields(meta, terms)
    val matchesFilter = when (filter) {
      NotebookFilter.ALL, NotebookFilter.TRASH -> true
      NotebookFilter.PINNED -> meta.isPinned
      NotebookFilter.UNFILED -> meta.folderId == null
      NotebookFilter.UNTAGGED -> meta.tags.isEmpty()
      NotebookFilter.PAGED -> meta.mode == NotebookMode.PAGED && !meta.hasPdf
      NotebookFilter.INFINITE -> meta.mode == NotebookMode.INFINITE
      NotebookFilter.DOCUMENT -> meta.mode == NotebookMode.DOCUMENT
      NotebookFilter.PDF -> meta.hasPdf
    }
    matchesFolder && matchesTag && matchesQuery && matchesFilter
  }.let { list ->
    if (recent != null) homeOrder(list, sortedFolders, recent) else when (sortOrder) {
      NotebookSortOrder.UPDATED_DESC -> list.sortedWith(
        compareByDescending<NotebookMeta> { pinFirst && it.isPinned }.thenByDescending { it.updatedAtMs },
      )
      NotebookSortOrder.CREATED_DESC -> list.sortedWith(
        compareByDescending<NotebookMeta> { pinFirst && it.isPinned }.thenByDescending { it.createdAtMs },
      )
      NotebookSortOrder.TITLE_ASC -> list.sortedWith(
        compareByDescending<NotebookMeta> { pinFirst && it.isPinned }.thenBy { it.title.lowercase(Locale.getDefault()) },
      )
    }
  }

  return HomeShelfSnapshot(
    sortedFolders = sortedFolders,
    visibleFolders = visibleFolders,
    notebooks = filtered,
    effectiveFolderId = effectiveFolderId,
    effectiveTag = effectiveTag,
    allTags = allTags,
    folderNotebookCounts = folderNotebookCounts,
    folderSubfolderCounts = folderSubfolderCounts,
    isHierarchyMode = isHierarchyMode,
  )
}

internal fun buildFolderBreadcrumb(
  selectedFolderId: String?,
  folders: List<NotebookFolder>,
): List<NotebookFolder> {
  if (selectedFolderId == null) return emptyList()
  val folderMap = folders.associateBy { it.id }
  val chain = mutableListOf<NotebookFolder>()
  val visited = mutableSetOf<String>()
  var cursorId: String? = selectedFolderId
  while (cursorId != null && cursorId !in visited) {
    val folder = folderMap[cursorId] ?: break
    visited.add(cursorId)
    chain.add(folder)
    cursorId = folder.parentId
  }
  return chain.asReversed()
}

internal fun buildFolderItemCountLabel(
  notebookCount: Int,
  subfolderCount: Int,
): String = when {
  subfolderCount > 0 && notebookCount > 0 -> "フォルダ ${subfolderCount}・ノート ${notebookCount}"
  subfolderCount > 0 -> "フォルダ ${subfolderCount}件"
  else -> "ノート ${notebookCount}件"
}

private data class HomeFilterState(
  val searching: Boolean = false,
  val query: String = "",
  val filter: NotebookFilter = NotebookFilter.ALL,
  val selectedFolderId: String? = null,
  val selectedTag: String? = null,
  val sortOrder: NotebookSortOrder = NotebookSortOrder.UPDATED_DESC,
  val pinFirst: Boolean = true,
  val folderOnly: Boolean = false,
  val recent: Map<String, Long>? = null,
  val isListView: Boolean = false,
  val isSelectionMode: Boolean = false,
  val selectedNotebookIds: Set<String> = emptySet(),
  val contentMatchedNotebookIds: Set<String> = emptySet(),
)

private data class HomeRemoteState(
  val driveFiles: List<DriveBackupFile> = emptyList(),
  val driveDocsToImport: List<DriveBackupFile> = emptyList(),
  val isDriveBusy: Boolean = false,
  val availableModels: List<String> = emptyList(),
  val isFetchingModels: Boolean = false,
  val isGeneratingCover: Boolean = false,
  val studyStats: List<DailyStudyMetric> = emptyList(),
  val customFonts: List<String> = emptyList(),
  val dueFsrsTapes: List<DueTapeItem> = emptyList(),
  val customCsvStamps: List<CsvTableStamp> = emptyList(),
  val isAskingCrossAi: Boolean = false,
  val crossAiAnswer: String? = null,
  val crossAiError: String? = null,
  val smartAccessBundle: SmartAccessBundle? = null,
  val isWebDavBusy: Boolean = false,
  val isV35Busy: Boolean = false,
  val audioOverviewScript: String = "",
  val audioOverviewWavFile: File? = null,
  val citationAnswer: AskNotesCitationResult? = null,
  val isCompanionRunning: Boolean = com.mynote.app.data.LocalHttpMirrorServer.isRunning,
  val companionUrl: String = if (isCompanionRunning) com.mynote.app.data.LocalHttpMirrorServer.getMirrorUrl() else "",
  val isReady: Boolean = false,
  val shelfLoadFailed: Boolean = false,
  val pdfProgress: String? = null,
  val undoTrashIds: List<String> = emptyList(),
  val statusMessage: String? = null,
)

class NotebookListViewModel(
  private val repository: NotebookRepository,
) : ViewModel() {

  internal val shelfTab = androidx.compose.runtime.mutableStateOf(ShelfTab.HOME)
  private val filterState = MutableStateFlow(HomeFilterState())
  private val remoteState = MutableStateFlow(HomeRemoteState())

  val uiState: StateFlow<NotebookListUiState> = combine(
    repository.notebooks,
    repository.trashedNotebooks,
    repository.folders,
    repository.settings,
    filterState,
    remoteState,
    KanariaModelManager.state,
  ) { values ->
    @Suppress("UNCHECKED_CAST")
    val active = values[0] as List<NotebookMeta>
    @Suppress("UNCHECKED_CAST")
    val trashed = values[1] as List<NotebookMeta>
    @Suppress("UNCHECKED_CAST")
    val folders = values[2] as List<NotebookFolder>
    val settings = values[3] as AppSettings
    val fs = values[4] as HomeFilterState
    val rs = values[5] as HomeRemoteState
    val kanaria = values[6] as KanariaModelState

    val snap = computeHomeShelfSnapshot(
      active = active,
      trashed = trashed,
      folders = folders,
      filter = fs.filter,
      query = fs.query,
      selectedFolderId = fs.selectedFolderId,
      selectedTag = fs.selectedTag,
      sortOrder = fs.sortOrder, pinFirst = fs.pinFirst, folderOnly = fs.folderOnly, recent = fs.recent,
      contentMatchedNotebookIds = fs.contentMatchedNotebookIds,
    )

    val parents = snap.sortedFolders.associateBy { it.id }
    val allowed = if (rs.dueFsrsTapes.isEmpty()) emptySet() else active.filter { it.canShowCover(parents) }.mapTo(hashSetOf()) { it.id }
    NotebookListUiState(
      notebooks = snap.notebooks,
      allActiveNotebooks = active,
      folders = snap.sortedFolders,
      visibleFolders = snap.visibleFolders,
      folderNotebookCounts = snap.folderNotebookCounts,
      folderSubfolderCounts = snap.folderSubfolderCounts,
      isHierarchyMode = snap.isHierarchyMode,
      selectedFolderId = snap.effectiveFolderId,
      allTags = snap.allTags,
      selectedTag = snap.effectiveTag,
      sortOrder = fs.sortOrder, pinFirst = fs.pinFirst, folderOnly = fs.folderOnly, recent = fs.recent,
      isListView = fs.isListView,
      isSelectionMode = fs.isSelectionMode,
      selectedNotebookIds = fs.selectedNotebookIds,
      searching = fs.searching,
      searchQuery = fs.query,
      filter = fs.filter,
      settings = settings,
      driveFiles = rs.driveFiles,
      driveDocsToImport = rs.driveDocsToImport,
      isDriveBusy = rs.isDriveBusy,
      availableModels = rs.availableModels,
      isFetchingModels = rs.isFetchingModels,
      isGeneratingCover = rs.isGeneratingCover,
      studyStats = rs.studyStats,
      customFonts = rs.customFonts,
      dueFsrsTapes = rs.dueFsrsTapes.filter { it.notebookId in allowed },
      customCsvStamps = rs.customCsvStamps,
      isAskingCrossAi = rs.isAskingCrossAi,
      crossAiAnswer = rs.crossAiAnswer,
      crossAiError = rs.crossAiError,
      smartAccessBundle = rs.smartAccessBundle,
      isWebDavBusy = rs.isWebDavBusy,
      isV35Busy = rs.isV35Busy,
      audioOverviewScript = rs.audioOverviewScript,
      audioOverviewWavFile = rs.audioOverviewWavFile,
      citationAnswer = rs.citationAnswer,
      isCompanionRunning = rs.isCompanionRunning,
      companionUrl = rs.companionUrl,
      kanariaModelState = kanaria,
      isLoading = !rs.isReady,
      shelfLoadFailed = rs.shelfLoadFailed,
      pdfProgress = rs.pdfProgress,
      undoTrashIds = rs.undoTrashIds,
      statusMessage = rs.statusMessage,
    )
  }.stateIn(
    scope = viewModelScope,
    started = SharingStarted.WhileSubscribed(5_000),
    initialValue = NotebookListUiState(),
  )

  init {
    reloadShelf()
  }

  fun reloadShelf() {
    remoteState.update { it.copy(isReady = false, shelfLoadFailed = false) }
    viewModelScope.launch {
      try {
        repository.refreshNotebooks()
        repository.createQuickStartSampleNotebookIfNeeded()
      } catch (cancelled: kotlinx.coroutines.CancellationException) {
        throw cancelled
      } catch (_: Exception) {
        remoteState.update { it.copy(shelfLoadFailed = true) }
        return@launch
      }
      remoteState.update { it.copy(isReady = true) }
      refreshStatsAndFonts(defer = true)
    }
  }

  private var statsJob: kotlinx.coroutines.Job? = null
  private var resumeStats = false

  fun pauseShelfReads() {
    if (statsJob?.isActive == true) {
      resumeStats = true
      statsJob?.cancel()
    }
  }

  fun resumeShelfReads() {
    if (resumeStats) refreshStatsAndFonts()
  }

  fun refreshStatsAndFonts() = refreshStatsAndFonts(defer = false)

  private fun refreshStatsAndFonts(defer: Boolean) {
    resumeStats = false
    statsJob?.cancel()
    statsJob = viewModelScope.launch {
      try {
        if (defer) kotlinx.coroutines.delay(450)
        val stats = repository.loadStudyStats()
        remoteState.update { it.copy(studyStats = stats) }
        val dueTapes = repository.loadDueFsrsTapes()
        remoteState.update { it.copy(dueFsrsTapes = dueTapes) }
      } catch (cancelled: kotlinx.coroutines.CancellationException) {
        throw cancelled
      } catch (_: Exception) {
        reportStatus("学習情報を更新できませんでした。学習統計から再度お試しください")
      }
    }
  }

  fun loadShelfAssets(fonts: Boolean) {
    viewModelScope.launch {
      try {
        if (fonts) {
          val names = withContext(Dispatchers.IO) {
            repository.getFontDir().listFiles()?.map { it.name }?.sorted().orEmpty()
          }
          remoteState.update { it.copy(customFonts = names) }
        } else {
          val stamps = repository.loadCsvTableStamps()
          remoteState.update { it.copy(customCsvStamps = stamps) }
        }
      } catch (cancelled: kotlinx.coroutines.CancellationException) {
        throw cancelled
      } catch (_: Exception) {
        reportStatus("素材を読み込めませんでした。もう一度開いてください")
      }
    }
  }

  fun clearStatusMessage() {
    remoteState.update { it.copy(statusMessage = null) }
  }

  fun reportStatus(message: String) {
    remoteState.update { it.copy(statusMessage = message) }
  }

  private var contentSearchJob: kotlinx.coroutines.Job? = null

  private var previousLibrary: HomeFilterState? = null
  fun leaveLibrary() {
    val current = filterState.value
    val folder = current.selectedFolderId
    val parents = uiState.value.folders.associateBy { it.id }
    previousLibrary = if (folder == null || NotebookMeta(title = "", folderId = folder).canShowCover(parents))
      current.copy(isSelectionMode = false, selectedNotebookIds = emptySet()) else null
    resetShelfFilters()
    selectFolder(null)
  }

  fun enterLibrary(resume: Boolean) {
    val saved = previousLibrary
    previousLibrary = null
    if (resume && saved != null) {
      filterState.value = saved
      if (saved.query.isNotEmpty()) onSearchQueryChange(saved.query)
    } else { resetShelfFilters(); selectFolder(null) }
  }

  fun recentOrder(reads: Map<String, Long>) {
    filterState.update { it.copy(recent = reads) }
  }

  fun togglePinFirst() { filterState.update { it.copy(pinFirst = !it.pinFirst, recent = null) } }
  fun toggleScope() { filterState.update { it.copy(folderOnly = !it.folderOnly) } }

  fun resetShelfFilters() {
    contentSearchJob?.cancel()
    filterState.update {
      it.copy(query = "", filter = NotebookFilter.ALL, selectedTag = null, recent = null, folderOnly = false,
        searching = false, contentMatchedNotebookIds = emptySet(),
        isSelectionMode = false, selectedNotebookIds = emptySet())
    }
  }

  suspend fun findForTextTab(query: String): List<NotebookMeta> {
    val ids = repository.findMatchingNotebookIds(query)
    return uiState.value.allActiveNotebooks.filter { !it.isLocked && it.id in ids }
  }

  fun onSearchQueryChange(query: String) {
    contentSearchJob?.cancel()
    filterState.update {
      it.copy(query = query, contentMatchedNotebookIds = emptySet(), searching = query.isNotBlank())
    }
    if (query.isBlank()) return
    contentSearchJob = viewModelScope.launch {
      kotlinx.coroutines.delay(180L)
      val matchedIds = try {
        repository.findMatchingNotebookIds(query)
      } catch (cancelled: kotlinx.coroutines.CancellationException) {
        throw cancelled
      } catch (_: Exception) {
        reportStatus("本文を検索できませんでした。ノート名とタグの結果を表示しています")
        emptySet()
      }
      filterState.update { cur ->
        if (cur.query == query) cur.copy(contentMatchedNotebookIds = matchedIds, searching = false) else cur
      }
    }
  }

  fun onFilterSelected(filter: NotebookFilter) {
    filterState.update {
      it.copy(
        filter = filter, recent = null,
        selectedTag = if (filter == NotebookFilter.TRASH) null else it.selectedTag,
        selectedFolderId = if (filter == NotebookFilter.TRASH || filter == NotebookFilter.UNFILED) null else it.selectedFolderId,
        isSelectionMode = if (filter == NotebookFilter.TRASH) false else it.isSelectionMode,
        selectedNotebookIds = if (filter == NotebookFilter.TRASH) emptySet() else it.selectedNotebookIds,
      )
    }
  }

  fun selectTag(tag: String?) {
    filterState.update { st ->
      st.copy(selectedTag = if (st.selectedTag == tag) null else tag)
    }
  }

  fun setSortOrder(order: NotebookSortOrder) {
    filterState.update { it.copy(sortOrder = order, recent = null) }
  }

  fun toggleListView() {
    filterState.update { it.copy(isListView = !it.isListView) }
  }

  // --- Folders (including Subfolders) & Multi-select Grouping ---

  fun selectFolder(folderId: String?) {
    filterState.update { it.copy(selectedFolderId = folderId) }
  }

  fun createFolder(
    name: String,
    colorHex: Long = COVER_COLOR_PRESETS.first(),
    parentId: String? = uiState.value.selectedFolderId,
    iconEmoji: String = "📁",
  ) {
    viewModelScope.launch {
      val created = repository.createFolder(name, colorHex, parentId, iconEmoji)
      reportStatus("フォルダ「${created.iconEmoji} ${created.name}」を作成しました")
    }
  }

  fun updateFolderStyle(
    folderId: String,
    name: String,
    colorHex: Long,
    iconEmoji: String,
  ) {
    viewModelScope.launch {
      repository.updateFolderStyle(folderId, name, colorHex, iconEmoji)
      reportStatus("フォルダスタイルを更新しました")
    }
  }

  fun renameFolder(folderId: String, newName: String) {
    viewModelScope.launch {
      repository.renameFolder(folderId, newName)
      reportStatus("フォルダ名を変更しました")
    }
  }

  fun deleteFolder(folderId: String) {
    val parentOfDeleted = uiState.value.folders.firstOrNull { it.id == folderId }?.parentId
    viewModelScope.launch {
      repository.deleteFolder(folderId)
      filterState.update {
        if (it.selectedFolderId == folderId) it.copy(selectedFolderId = parentOfDeleted) else it
      }
      reportStatus("フォルダを削除しました（ノートは保持されます）")
    }
  }

  fun moveNotebookToFolder(notebookId: String, folderId: String?) {
    viewModelScope.launch {
      repository.moveNotebookToFolder(notebookId, folderId)
      val folderName = uiState.value.folders.firstOrNull { it.id == folderId }?.name
      reportStatus(if (folderName != null) "「$folderName」へ移動しました" else "フォルダから外しました")
    }
  }

  fun toggleSelectionMode() {
    filterState.update { st ->
      val next = !st.isSelectionMode
      st.copy(
        isSelectionMode = next,
        selectedNotebookIds = if (next) st.selectedNotebookIds else emptySet(),
      )
    }
  }

  fun startSelectionWith(notebookId: String) {
    filterState.update { st ->
      st.copy(isSelectionMode = true, selectedNotebookIds = st.selectedNotebookIds + notebookId)
    }
  }

  fun toggleNotebookSelection(notebookId: String) {
    filterState.update { st ->
      val next = if (notebookId in st.selectedNotebookIds) {
        st.selectedNotebookIds - notebookId
      } else {
        st.selectedNotebookIds + notebookId
      }
      st.copy(selectedNotebookIds = next)
    }
  }

  fun keepSelected(shown: Set<String>) {
    filterState.update { it.copy(selectedNotebookIds = it.selectedNotebookIds.intersect(shown)) }
  }

  fun clearSelection() {
    filterState.update { it.copy(isSelectionMode = false, selectedNotebookIds = emptySet()) }
  }

  fun moveSelectedToFolder(folderId: String?) {
    val ids = uiState.value.selectedNotebookIds
    if (ids.isEmpty()) return
    viewModelScope.launch {
      repository.moveNotebooksToFolder(ids, folderId)
      val folderName = uiState.value.folders.firstOrNull { it.id == folderId }?.name
      clearSelection()
      reportStatus(
        if (folderName != null) "${ids.size}件のノートを「$folderName」にまとめました"
        else "${ids.size}件のノートをフォルダから外しました",
      )
    }
  }

  fun bulkMoveSelectedToTrash() {
    trashWithUndo(uiState.value.selectedNotebookIds.toList())
  }

  private fun trashWithUndo(ids: List<String>) {
    if (ids.isEmpty()) return
    viewModelScope.launch {
      val moved = mutableListOf<String>()
      try {
        for (id in ids) {
          repository.moveToTrash(id)
          moved.add(id)
        }
      } catch (cancelled: kotlinx.coroutines.CancellationException) {
        throw cancelled
      } catch (_: Exception) {
        reportStatus("移動できなかったノートがあります。一覧を確認してください")
      }
      clearSelection()
      if (moved.isNotEmpty()) remoteState.update { it.copy(undoTrashIds = moved) }
    }
  }

  fun finishTrashNotice(ids: List<String>, undo: Boolean) {
    remoteState.update { if (it.undoTrashIds == ids) it.copy(undoTrashIds = emptyList()) else it }
    if (!undo) return
    viewModelScope.launch {
      try {
        ids.forEach { repository.restoreFromTrash(it) }
        reportStatus("ゴミ箱への移動を取り消しました")
      } catch (cancelled: kotlinx.coroutines.CancellationException) {
        throw cancelled
      } catch (_: Exception) {
        reportStatus("復元できなかったノートがあります。ゴミ箱から再度お試しください")
      }
    }
  }

  fun bulkAddTagToSelected(tagsRaw: String) {
    val ids = uiState.value.selectedNotebookIds
    val newTags = tagsRaw.split(',', '、', ' ').map { it.trim() }.filter { it.isNotEmpty() }.distinct()
    if (ids.isEmpty() || newTags.isEmpty()) return
    viewModelScope.launch {
      val byId = uiState.value.notebooks.associateBy { it.id }
      ids.forEach { id ->
        val meta = byId[id] ?: return@forEach
        val merged = (meta.tags + newTags).distinct()
        repository.updateNotebookTags(id, merged)
      }
      clearSelection()
      reportStatus("${ids.size}件のノートにタグを追加しました")
    }
  }

  fun bulkExportSelectedPdfsToZip(context: Context, outputStream: java.io.OutputStream) {
    val ids = uiState.value.selectedNotebookIds.toList()
    if (ids.isEmpty()) return
    viewModelScope.launch {
      var exportedCount = 0
      val zipResult = withContext(Dispatchers.IO) {
        runCatching {
          java.util.zip.ZipOutputStream(outputStream).use { zip ->
            val usedNames = mutableSetOf<String>()
            ids.forEach { id ->
              val doc = repository.loadNotebookDocument(id) ?: return@forEach
              val safeBase = doc.meta.title.replace(Regex("""[\\/:*?"<>|]"""), "_").ifBlank { id }
              var entryName = "$safeBase.pdf"
              var suffix = 2
              while (entryName in usedNames) {
                entryName = "${safeBase}_$suffix.pdf"
                suffix++
              }
              usedNames.add(entryName)
              val pdfBytes = java.io.ByteArrayOutputStream().also { baos ->
                PdfHelper.exportNotebookToPdf(
                  repository = repository,
                  document = doc,
                  outputStream = baos,
                  options = PdfExportOptions(),
                  context = context,
                )
              }.toByteArray()
              zip.putNextEntry(java.util.zip.ZipEntry(entryName))
              zip.write(pdfBytes)
              zip.closeEntry()
              exportedCount++
            }
          }
        }
      }
      clearSelection()
      if (zipResult.isSuccess) {
        reportStatus("${exportedCount}件のノートをPDF一括ZIP書き出ししました")
      } else {
        reportStatus("一括PDF書き出しエラー: ${zipResult.exceptionOrNull()?.message ?: "失敗"}")
      }
    }
  }

  private val previews = com.mynote.app.data.ShelfPreview(repository)

  suspend fun loadFirstPagePreviewBitmap(meta: NotebookMeta): Bitmap? = previews.load(meta)

  fun changeCover(meta: NotebookMeta, style: CoverStyle) {
    if (meta.isLocked || meta.coverStyle == style) return
    viewModelScope.launch {
      try {
        repository.updateNotebookCover(meta.id, meta.coverColorHex, style, meta.coverImageFileName)
        reportStatus("表紙を「${style.displayName}」に変更しました")
      } catch (cancel: kotlinx.coroutines.CancellationException) {
        throw cancel
      } catch (_: Exception) {
        reportStatus("表紙を変更できませんでした。ノートを確認してもう一度お試しください")
      }
    }
  }

  fun createFolderAndMoveSelected(folderName: String, colorHex: Long = COVER_COLOR_PRESETS.first()) {
    val ids = uiState.value.selectedNotebookIds
    val parent = uiState.value.selectedFolderId
    viewModelScope.launch {
      val folder = repository.createFolder(folderName, colorHex, parent)
      if (ids.isNotEmpty()) {
        repository.moveNotebooksToFolder(ids, folder.id)
      }
      clearSelection()
      reportStatus(
        if (ids.isNotEmpty()) "${ids.size}件のノートを新規フォルダ「${folder.name}」にまとめました"
        else "フォルダ「${folder.name}」を作成しました",
      )
    }
  }

  // --- Notebooks, Quick Create, Tags, Cover Design, Study Bundle ---

  fun quickWrite(onCreated: (String) -> Unit) {
    val stamp = java.time.LocalDateTime.now().format(java.time.format.DateTimeFormatter.ofPattern("M/d HH:mm"))
    createNotebook("メモ $stamp", NotebookMode.PAGED, PaperTemplate.GRID, onCreated = onCreated)
  }

  private var creatingNote = false

  fun createNotebook(
    title: String,
    mode: NotebookMode,
    template: PaperTemplate,
    coverColorHex: Long = COVER_COLOR_PRESETS.first(),
    paperSize: PaperSize = PaperSize.A4,
    paperOrientation: PaperOrientation = PaperOrientation.PORTRAIT,
    paperBackgroundColorHex: Long = 0xFFFFFEFBL,
    paperTexture: PaperTexture = PaperTexture.PLAIN,
    coverStyle: CoverStyle = CoverStyle.FIRST_PAGE_THUMBNAIL,
    tags: List<String> = emptyList(),
    coverPhotoUri: Uri? = null,
    aiGeneratedCoverBytes: ByteArray? = null,
    context: Context? = null,
    onCreated: (String) -> Unit,
  ) {
    val targetFolderId = uiState.value.selectedFolderId
    if (creatingNote) return
    creatingNote = true
    com.mynote.app.lastScreenPhase = if (mode == NotebookMode.DOCUMENT) com.mynote.app.ScreenPhase.CREATE_DOCUMENT
      else com.mynote.app.ScreenPhase.CREATE_NOTE
    viewModelScope.launch {
      var createdId: String? = null
      try {
        val created = repository.createNotebook(
          title = title,
          mode = mode,
          template = template,
          coverColorHex = coverColorHex,
          folderId = targetFolderId,
          paperSize = paperSize,
          paperOrientation = paperOrientation,
          paperBackgroundColorHex = paperBackgroundColorHex,
          paperTexture = paperTexture,
          coverStyle = if (coverPhotoUri != null || aiGeneratedCoverBytes != null) CoverStyle.PHOTO else coverStyle,
          tags = tags,
        )
        createdId = created.id
        if (aiGeneratedCoverBytes != null && aiGeneratedCoverBytes.isNotEmpty()) {
          val coverName = "cover_${UUID.randomUUID()}.jpg"
          withContext(Dispatchers.IO) {
            repository.getMediaFile(created.id, coverName).writeBytes(aiGeneratedCoverBytes)
          }
          repository.updateNotebookCover(created.id, coverColorHex, CoverStyle.PHOTO, coverName)
        } else if (coverPhotoUri != null && context != null) {
          val coverName = "cover_${UUID.randomUUID()}.jpg"
          val copied = withContext(Dispatchers.IO) {
            val dest = repository.getMediaFile(created.id, coverName)
            context.contentResolver.openInputStream(coverPhotoUri)?.use { inp ->
              dest.outputStream().use { out -> inp.copyTo(out) }
            }
            dest.exists() && dest.length() > 0L
          }
          if (copied) {
            repository.updateNotebookCover(created.id, coverColorHex, CoverStyle.PHOTO, coverName)
          }
        }
      } catch (cancelled: kotlinx.coroutines.CancellationException) {
        throw cancelled
      } catch (_: Exception) {
        reportStatus(if (createdId == null) "作成できませんでした。端末の空き容量を確認してください"
          else "ノートは作成しましたが、表紙を保存できませんでした")
      } finally {
        creatingNote = false
      }
      createdId?.let(onCreated)
    }
  }

  fun generateAiCoverPreview(prompt: String, onGenerated: (ByteArray) -> Unit) {
    val settings = uiState.value.settings
    viewModelScope.launch {
      remoteState.update { it.copy(isGeneratingCover = true) }
      GeminiApiClient.generateImage(
        apiKey = settings.geminiApiKey,
        model = settings.imageGenModel,
        prompt = "ノートアプリの表紙イラスト・デザインを文字なし・美しい構成で生成してください: $prompt",
      ).onSuccess { bytes ->
        remoteState.update { it.copy(isGeneratingCover = false) }
        onGenerated(bytes)
      }.onFailure { err ->
        remoteState.update { it.copy(isGeneratingCover = false, statusMessage = err.message) }
      }
    }
  }

  fun updateNotebookTags(notebookId: String, rawTagsCsv: String) {
    val tags = rawTagsCsv.split(",", "、", " ")
      .map { it.trim() }
      .filter { it.isNotEmpty() }
      .distinct()
    viewModelScope.launch {
      repository.updateNotebookTags(notebookId, tags)
      reportStatus("タグを更新しました")
    }
  }

  fun importPdf(context: Context, uri: Uri, onImported: (String) -> Unit) {
    importPdfs(context, listOf(uri), onImported)
  }

  internal val importReport = androidx.compose.runtime.mutableStateOf<List<Triple<Uri, String, Boolean>>>(emptyList())
  private var reportFolder: String? = null
  fun dismissReport() { importReport.value = emptyList() }
  fun retryPdf(context: Context) {
    val pending = importReport.value.filterNot { it.third }.map { it.first }
    dismissReport()
    importPdfs(context, pending, null, reportFolder)
  }
  private fun importPdfs(context: Context, uris: List<Uri>, onImported: ((String) -> Unit)?,
    folder: String? = uiState.value.selectedFolderId) {
    if (uris.isEmpty()) return
    if (remoteState.value.pdfProgress != null) {
      reportStatus("PDFを読み込み中です。完了後にもう一度選択してください")
      return
    }
    val report = mutableListOf<Triple<Uri, String, Boolean>>()
    viewModelScope.launch {
      var count = 0
      var lastId: String? = null
      try {
        uris.forEachIndexed { index, uri ->
          remoteState.update { it.copy(pdfProgress = "PDFを読み込み中　${index + 1} / ${uris.size}") }
          var file = "PDF ${index + 1}"
          val result = try {
            val title = withContext(Dispatchers.IO) {
              resolveFileName(context, uri).substringBeforeLast('.').ifBlank { "PDFノート" }
            }
            file = title
            repository.importPdfNotebook(context, uri, title, folderId = folder)
          } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
          } catch (_: Exception) {
            null
          }
          report.add(Triple(uri, file, result != null))
          if (result != null) {
            count++
            lastId = result.id
          }
        }
      } finally {
        remoteState.update { it.copy(pdfProgress = null) }
      }
      if (onImported != null && lastId != null) onImported(lastId!!)
      else if (onImported == null) {
        reportFolder = folder
        importReport.value = report
      } else reportStatus(pdfImportSummary(count, uris.size))
    }
  }

  fun importImageAsNotebook(context: Context, uri: Uri, onCreated: (String) -> Unit, highContrast: Boolean = false) {
    val targetFolderId = uiState.value.selectedFolderId
    viewModelScope.launch {
      var temp: java.io.File? = null
      try {
      if (highContrast) withContext(Dispatchers.IO) {
        val file = java.io.File.createTempFile("paper_", ".png", context.cacheDir)
        temp = file
        writeDocumentPhoto(context, uri, file)
      }
      val title = resolveFileName(context, uri).substringBeforeLast('.').ifBlank { "スキャン/画像ノート" }
      val created = repository.createNotebook(
        title = title,
        mode = NotebookMode.PAGED,
        template = PaperTemplate.BLANK,
        coverColorHex = COVER_COLOR_PRESETS[2],
        folderId = targetFolderId,
      )
      val firstPageId = created.pageIds.firstOrNull()
      if (firstPageId != null) {
        val fileName = "img_${UUID.randomUUID()}." + if (highContrast) "png" else "jpg"
        val dest = withContext(Dispatchers.IO) {
          val target = repository.getMediaFile(created.id, fileName)
          checkNotNull(temp?.inputStream() ?: context.contentResolver.openInputStream(uri)).use { inp ->
            target.outputStream().use { out -> inp.copyTo(out) }
          }
          target
        }
        if (dest.exists() && dest.length() > 0L) {
          val imgDims = withContext(Dispatchers.IO) {
            val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(dest.absolutePath, opts)
            opts.outWidth to opts.outHeight
          }
          val maxW = PageMeta.DEFAULT_PAGE_WIDTH_DP - 48f
          val maxH = PageMeta.DEFAULT_PAGE_HEIGHT_DP - 48f
          val natW = imgDims.first.coerceAtLeast(1).toFloat()
          val natH = imgDims.second.coerceAtLeast(1).toFloat()
          val scale = minOf(maxW / natW, maxH / natH)
          val fitW = (natW * scale).coerceIn(120f, maxW)
          val fitH = (natH * scale).coerceIn(120f, maxH)
          val startX = ((PageMeta.DEFAULT_PAGE_WIDTH_DP - fitW) * 0.5f).coerceAtLeast(16f)
          repository.savePageObjects(
            created.id,
            firstPageId,
            PageObjects(images = listOf(ImageItem(fileName = fileName, x = startX, y = 32f, widthDp = fitW, heightDp = fitH))),
          )
        }
      }
      onCreated(created.id)
      } catch (cancel: kotlinx.coroutines.CancellationException) { throw cancel }
      catch (_: OutOfMemoryError) { reportStatus("写真を処理するメモリが足りません。元の写真で試してください") }
      catch (_: Exception) { reportStatus("写真を保存できません。空き容量とファイルを確認してください") }
      finally { temp?.delete() }
    }
  }

  fun createAudioNoteAndOpen(onCreated: (String) -> Unit) {
    val targetFolderId = uiState.value.selectedFolderId
    viewModelScope.launch {
      val created = repository.createNotebook(
        title = "音声・講義ノート",
        mode = NotebookMode.PAGED,
        template = PaperTemplate.RULED,
        coverColorHex = COVER_COLOR_PRESETS[3],
        folderId = targetFolderId,
        tags = listOf("録音"),
      )
      onCreated(created.id)
    }
  }

  suspend fun loadNotebookDocForBundle(notebookId: String): NotebookDocument? =
    repository.loadNotebookDocument(notebookId)

  fun createCombinedStudyNotebook(
    title: String,
    selections: List<Pair<String, List<Int>>>,
    onCreated: (String) -> Unit,
  ) {
    viewModelScope.launch {
      val created = repository.buildCombinedStudyNotebook(title, selections)
      if (created != null) {
        reportStatus("まとめノート「${created.title}」を作成しました")
        onCreated(created.id)
      } else {
        reportStatus("まとめノートの作成に失敗しました")
      }
    }
  }

  fun importBackupZip(context: Context, uri: Uri) {
    viewModelScope.launch {
      val imported = context.contentResolver.openInputStream(uri)?.use { input ->
        repository.importBackupOrBundleZip(input)
      }.orEmpty()
      reportStatus(
        when (imported.size) {
          0 -> "バックアップファイルの読み込みに失敗しました"
          1 -> "「${imported.first().title}」をバックアップから復元しました"
          else -> "${imported.size}件のノートとフォルダを復元しました"
        },
      )
    }
  }

  fun exportAllBackups(outputStream: OutputStream) {
    viewModelScope.launch {
      try {
        outputStream.use { repository.exportAllNotebooksZip(it) }
        val current = repository.loadSettings()
        repository.saveSettings(current.copy(lastBackupAtMs = System.currentTimeMillis()))
        reportStatus("全ノート＋フォルダのバックアップを保存しました")
      } catch (e: Exception) {
        reportStatus("バックアップ保存失敗: ${e.message ?: "エラー"}")
      }
    }
  }

  fun configureAutoBackupFolder(context: Context, treeUri: Uri) {
    viewModelScope.launch {
      runCatching {
        context.contentResolver.takePersistableUriPermission(
          treeUri,
          Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
        )
      }
      val current = repository.loadSettings()
      repository.saveSettings(current.copy(autoBackupTreeUri = treeUri.toString()))
      val ok = repository.runSafAutoBackupIfConfigured(context, force = true)
      reportStatus(if (ok) "自動SAFバックアップを設定し、初回保存しました" else "自動SAFバックアップ先を保存しました")
    }
  }

  fun importCustomFont(context: Context, uri: Uri) {
    viewModelScope.launch {
      val rawName = resolveFileName(context, uri)
      val ext = rawName.substringAfterLast('.', "").lowercase(Locale.ROOT)
      if (ext != "ttf" && ext != "otf") {
        reportStatus(".ttf または .otf フォントファイルを選択してください")
        return@launch
      }
      val safeName = File(rawName).name.ifBlank { "custom_font.$ext" }
      val dest = File(repository.getFontDir(), safeName)
      withContext(Dispatchers.IO) {
        context.contentResolver.openInputStream(uri)?.use { inp ->
          dest.outputStream().use { out -> inp.copyTo(out) }
        }
      }
      loadShelfAssets(fonts = true)
      reportStatus("カスタムフォント「$safeName」を追加しました")
    }
  }

  fun shareAllBackupsToDrive(context: Context) {
    viewModelScope.launch {
      remoteState.update { it.copy(isDriveBusy = true) }
      try {
        val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.getDefault()).format(Date())
        val name = "MyNote_All_$stamp.mynote-bundle.zip"
        val file = withContext(Dispatchers.IO) {
          GoogleDriveShareHelper.createTempExportFile(context, name).also { tmp ->
            tmp.outputStream().use { repository.exportAllNotebooksZip(it) }
          }
        }
        val current = repository.loadSettings()
        repository.saveSettings(current.copy(lastBackupAtMs = System.currentTimeMillis()))
        GoogleDriveShareHelper.shareFileToGoogleDrive(
          context = context,
          file = file,
          mimeType = "application/zip",
          title = name,
        )
      } catch (e: Exception) {
        reportStatus("Google Drive 送信準備エラー: ${e.message ?: "エラー"}")
      } finally {
        remoteState.update { it.copy(isDriveBusy = false) }
      }
    }
  }

  fun shareSingleNotebookToDrive(context: Context, meta: NotebookMeta) {
    viewModelScope.launch {
      remoteState.update { it.copy(isDriveBusy = true) }
      try {
        val doc = withContext(Dispatchers.IO) { repository.loadNotebookDocument(meta.id) }
          ?: throw IllegalStateException("ノートデータの読み込みに失敗しました")
        val safeTitle = meta.title.replace(Regex("""[\\/:*?"<>|]"""), "_").ifBlank { "MyNote" }
        val name = "$safeTitle.pdf"
        val file = withContext(Dispatchers.IO) {
          com.mynote.app.data.GoogleDriveShareHelper.createTempExportFile(context, name).also { tmp ->
            tmp.outputStream().use { out ->
              com.mynote.app.data.PdfHelper.exportNotebookToPdf(
                repository = repository,
                document = doc,
                outputStream = out,
                includeBackground = true,
                includeTapes = false,
                context = context,
              )
            }
          }
        }
        GoogleDriveShareHelper.shareFileToGoogleDrive(
          context = context,
          file = file,
          mimeType = "application/pdf",
          title = name,
        )
      } catch (e: Exception) {
        reportStatus("PDF の Google Drive 送信準備エラー: ${e.message ?: "エラー"}")
      } finally {
        remoteState.update { it.copy(isDriveBusy = false) }
      }
    }
  }

  // --- Google Drive API v3 Auto-OAuth Direct Cloud Sync & Docs/Slides Import ---

  private suspend fun persistDriveToken(token: String, linked: Boolean = true) {
    val current = repository.loadSettings()
    repository.saveSettings(
      current.copy(
        googleDriveAccessToken = token,
        isGoogleDriveLinked = linked && token.isNotBlank(),
      ),
    )
  }

  fun connectGoogleDrive(
    context: Context,
    onNeedsConsent: (PendingIntent) -> Unit,
  ) {
    viewModelScope.launch {
      remoteState.update { it.copy(isDriveBusy = true) }
      when (val outcome = DriveAuthManager.authorize(context)) {
        is DriveAuthOutcome.Authorized -> {
          persistDriveToken(outcome.accessToken, linked = true)
          remoteState.update { it.copy(isDriveBusy = false) }
          reportStatus("Googleドライブと連携しました")
          refreshGoogleDriveFiles(context, onNeedsConsent)
        }
        is DriveAuthOutcome.NeedsConsent -> {
          remoteState.update { it.copy(isDriveBusy = false) }
          onNeedsConsent(outcome.pendingIntent)
        }
        is DriveAuthOutcome.Error -> {
          remoteState.update { it.copy(isDriveBusy = false, statusMessage = outcome.message) }
        }
      }
    }
  }

  fun onDriveConsentResult(
    context: Context,
    data: Intent?,
    onNeedsConsent: (PendingIntent) -> Unit,
  ) {
    val tokenResult = DriveAuthManager.extractTokenFromIntent(context, data)
    tokenResult.onSuccess { token ->
      viewModelScope.launch {
        persistDriveToken(token, linked = true)
        reportStatus("Googleドライブと連携しました")
        refreshGoogleDriveFiles(context, onNeedsConsent)
      }
    }.onFailure { err ->
      reportStatus(err.message ?: "Googleドライブ連携がキャンセルされました")
    }
  }

  fun disconnectGoogleDrive(context: Context) {
    val cached = uiState.value.settings.googleDriveAccessToken
    viewModelScope.launch {
      if (cached.isNotBlank()) {
        DriveAuthManager.invalidateToken(context, cached)
      }
      persistDriveToken("", linked = false)
      remoteState.update {
        it.copy(
          driveFiles = emptyList(),
          driveDocsToImport = emptyList(),
          isDriveBusy = false,
          statusMessage = "Googleドライブ連携を解除しました",
        )
      }
    }
  }

  fun refreshGoogleDriveFiles(
    context: Context,
    onNeedsConsent: (PendingIntent) -> Unit = {},
  ) {
    val cached = uiState.value.settings.googleDriveAccessToken
    viewModelScope.launch {
      remoteState.update { it.copy(isDriveBusy = true) }
      DriveAuthManager.executeWithAutoRetry(
        context = context,
        cachedToken = cached,
        onTokenUpdated = { newToken -> persistDriveToken(newToken, linked = true) },
        onNeedsConsent = onNeedsConsent,
      ) { activeToken ->
        GoogleDriveClient.listBackupFiles(activeToken).map { files ->
          val docs = GoogleDriveClient.listImportableDocuments(activeToken).getOrDefault(emptyList())
          files to docs
        }
      }.onSuccess { (files, docs) ->
        remoteState.update {
          it.copy(
            driveFiles = files,
            driveDocsToImport = docs,
            isDriveBusy = false,
          )
        }
      }.onFailure { err ->
        remoteState.update { it.copy(isDriveBusy = false, statusMessage = err.message) }
      }
    }
  }

  fun importGoogleDocOrPdfFromDrive(
    context: Context,
    driveFile: DriveBackupFile,
    onNeedsConsent: (PendingIntent) -> Unit = {},
    onImported: (String) -> Unit,
  ) {
    val cached = uiState.value.settings.googleDriveAccessToken
    viewModelScope.launch {
      remoteState.update { it.copy(isDriveBusy = true) }
      var tmpPdf: File? = null
      try {
        val target = GoogleDriveShareHelper.createTempExportFile(context, "doc_${driveFile.id}.pdf")
        tmpPdf = target
        DriveAuthManager.executeWithAutoRetry(
          context = context,
          cachedToken = cached,
          onTokenUpdated = { newToken -> persistDriveToken(newToken, linked = true) },
          onNeedsConsent = onNeedsConsent,
        ) { activeToken ->
          GoogleDriveClient.exportOrDownloadAsPdf(activeToken, driveFile, target)
        }.onSuccess { file ->
          val cleanTitle = driveFile.name.removeSuffix(".pdf").ifBlank { "Googleドライブ資料" }
          val imported = repository.importPdfFileNotebook(
            pdfFile = file,
            title = cleanTitle,
            folderId = uiState.value.selectedFolderId,
          )
          if (imported != null) {
            reportStatus("「${imported.title}」をPDFとして取り込みました")
            onImported(imported.id)
          } else {
            reportStatus("PDF変換に失敗しました")
          }
        }.onFailure { err ->
          reportStatus(err.message ?: "Google Drive 資料取得エラー")
        }
      } catch (e: Exception) {
        reportStatus("取込エラー: ${e.message ?: "エラー"}")
      } finally {
        tmpPdf?.delete()
        remoteState.update { it.copy(isDriveBusy = false) }
      }
    }
  }

  fun syncAllToGoogleDriveApi(
    context: Context,
    onNeedsConsent: (PendingIntent) -> Unit = {},
  ) {
    val initialCached = uiState.value.settings.googleDriveAccessToken
    viewModelScope.launch {
      remoteState.update { it.copy(isDriveBusy = true) }
      var latestToken = initialCached
      var tempDownloadZip: File? = null
      var tempUploadZip: File? = null
      try {
        val listResult = DriveAuthManager.executeWithAutoRetry(
          context = context,
          cachedToken = latestToken,
          onTokenUpdated = { newToken ->
            latestToken = newToken
            persistDriveToken(newToken, linked = true)
          },
          onNeedsConsent = onNeedsConsent,
        ) { activeToken ->
          GoogleDriveClient.listBackupFiles(activeToken)
        }
        val remoteFiles = listResult.getOrElse { err ->
          reportStatus(err.message ?: "Google Drive 一覧取得に失敗しました")
          return@launch
        }

        val latestValidRemote = remoteFiles.firstOrNull {
          it.name.endsWith(".zip", ignoreCase = true) && it.sizeBytes >= 300L
        }

        var mergeReport = com.mynote.app.data.BackupMergeReport(
          localHasNewerOrExtraData = repository.hasSyncableContent(),
          remoteWasEmpty = latestValidRemote == null,
        )

        if (latestValidRemote != null) {
          val dlTmp = GoogleDriveShareHelper.createTempExportFile(context, "sync_dl_${latestValidRemote.id}.zip")
          tempDownloadZip = dlTmp
          val dlResult = DriveAuthManager.executeWithAutoRetry(
            context = context,
            cachedToken = latestToken,
            onTokenUpdated = { newToken ->
              latestToken = newToken
              persistDriveToken(newToken, linked = true)
            },
            onNeedsConsent = onNeedsConsent,
          ) { activeToken ->
            GoogleDriveClient.downloadBackupFile(activeToken, latestValidRemote.id, dlTmp)
          }
          val downloaded = dlResult.getOrElse { err ->
            reportStatus(err.message ?: "Google Drive ダウンロードに失敗しました")
            return@launch
          }
          if (downloaded.length() >= 300L) {
            mergeReport = withContext(Dispatchers.IO) {
              downloaded.inputStream().use { repository.mergeBackupOrBundleZip(it) }
            }
          }
        }

        val hasLocal = repository.hasSyncableContent()
        if (!hasLocal) {
          val nowMs = System.currentTimeMillis()
          val current = repository.loadSettings()
          repository.saveSettings(current.copy(lastBackupAtMs = nowMs))
          reportStatus(
            if (mergeReport.deletedNotebooks > 0 || mergeReport.deletedFolders > 0) {
              "双方向同期完了（削除反映: ノート${mergeReport.deletedNotebooks}件・フォルダ${mergeReport.deletedFolders}件／空のため送信スキップ）"
            } else {
              "同期完了（対象データがないためアップロードはスキップしました）"
            },
          )
          refreshGoogleDriveFiles(context, onNeedsConsent)
          return@launch
        }

        val needsUpload = latestValidRemote == null || mergeReport.remoteWasEmpty || mergeReport.localHasNewerOrExtraData
        if (!needsUpload) {
          val nowMs = System.currentTimeMillis()
          val current = repository.loadSettings()
          repository.saveSettings(current.copy(lastBackupAtMs = nowMs))
          uiState.value.allActiveNotebooks.forEach { nb -> repository.markNotebookDriveSynced(nb.id, nowMs) }
          reportStatus(
            "${mergeReport.recoveryNotice}双方向同期完了（追加${mergeReport.addedNotebooks}・更新${mergeReport.updatedNotebooks}・削除${mergeReport.deletedNotebooks}／クラウド最新のため送信スキップ）",
          )
          refreshGoogleDriveFiles(context, onNeedsConsent)
          return@launch
        }

        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(Date())
        val fileName = "MyNote_Backup_$stamp.zip"
        val upTmp = withContext(Dispatchers.IO) {
          GoogleDriveShareHelper.createTempExportFile(context, fileName).also { f ->
            f.outputStream().use { repository.exportAllNotebooksZip(it) }
          }
        }
        tempUploadZip = upTmp

        DriveAuthManager.executeWithAutoRetry(
          context = context,
          cachedToken = latestToken,
          onTokenUpdated = { newToken ->
            latestToken = newToken
            persistDriveToken(newToken, linked = true)
          },
          onNeedsConsent = onNeedsConsent,
        ) { activeToken ->
          GoogleDriveClient.uploadBackupFile(activeToken, fileName, upTmp)
        }.onSuccess { uploaded ->
          val nowMs = System.currentTimeMillis()
          val current = repository.loadSettings()
          repository.saveSettings(current.copy(lastBackupAtMs = nowMs))
          uiState.value.allActiveNotebooks.forEach { nb -> repository.markNotebookDriveSynced(nb.id, nowMs) }
          reportStatus(
            "${mergeReport.recoveryNotice}双方向同期完了（取込: 追加${mergeReport.addedNotebooks}・更新${mergeReport.updatedNotebooks}・削除${mergeReport.deletedNotebooks} ／ 送信: ${uploaded.name}）",
          )
          refreshGoogleDriveFiles(context, onNeedsConsent)
        }.onFailure { err ->
          reportStatus(err.message ?: "Google Drive アップロード失敗")
        }
      } catch (e: com.mynote.app.data.EmptyBackupException) {
        reportStatus(e.message ?: "対象データが空のためアップロードをスキップしました")
      } catch (e: Exception) {
        reportStatus("Google Drive 同期エラー: ${e.message ?: "エラー"}")
      } finally {
        tempDownloadZip?.delete()
        tempUploadZip?.delete()
        remoteState.update { it.copy(isDriveBusy = false) }
      }
    }
  }

  fun restoreFromGoogleDriveApi(
    context: Context,
    driveFile: DriveBackupFile,
    onNeedsConsent: (PendingIntent) -> Unit = {},
  ) {
    if (driveFile.sizeBytes in 1L until 300L) {
      reportStatus("このバックアップファイルは空（1KB未満）のため復元できません。実データ入りのバックアップを選択してください。")
      return
    }
    val cached = uiState.value.settings.googleDriveAccessToken
    viewModelScope.launch {
      remoteState.update { it.copy(isDriveBusy = true) }
      var downloaded: File? = null
      try {
        val tmp = GoogleDriveShareHelper.createTempExportFile(context, "dl_${driveFile.id}.zip")
        downloaded = tmp
        DriveAuthManager.executeWithAutoRetry(
          context = context,
          cachedToken = cached,
          onTokenUpdated = { newToken -> persistDriveToken(newToken, linked = true) },
          onNeedsConsent = onNeedsConsent,
        ) { activeToken ->
          GoogleDriveClient.downloadBackupFile(activeToken, driveFile.id, tmp)
        }.onSuccess { file ->
          if (file.length() < 300L) {
            reportStatus("ダウンロードしたバックアップは空（1KB未満）のため復元を中止しました")
          } else {
            val report = withContext(Dispatchers.IO) {
              file.inputStream().use { repository.mergeBackupOrBundleZip(it) }
            }
            reportStatus(
              if (report.remoteWasEmpty) {
                "バックアップ内に復元できるノートがありませんでした"
              } else {
                "${report.recoveryNotice}Google Drive から復元完了（追加${report.addedNotebooks}件・更新${report.updatedNotebooks}件・削除${report.deletedNotebooks}件）"
              },
            )
          }
        }.onFailure { err ->
          reportStatus(err.message ?: "Google Drive ダウンロード失敗")
        }
      } catch (e: Exception) {
        reportStatus("復元エラー: ${e.message ?: "エラー"}")
      } finally {
        downloaded?.delete()
        remoteState.update { it.copy(isDriveBusy = false) }
      }
    }
  }

  // --- Gemini Models Discovery ---

  fun fetchGeminiModels(apiKey: String) {
    viewModelScope.launch {
      remoteState.update { it.copy(isFetchingModels = true) }
      GeminiApiClient.fetchAvailableModels(apiKey)
        .onSuccess { list ->
          remoteState.update {
            it.copy(
              availableModels = list,
              isFetchingModels = false,
              statusMessage = if (list.isEmpty()) "利用可能なGeminiモデルが見つかりませんでした" else "${list.size}件のモデルを取得しました",
            )
          }
        }
        .onFailure { err ->
          remoteState.update { it.copy(isFetchingModels = false, statusMessage = err.message) }
        }
    }
  }

  fun togglePin(notebookId: String) {
    viewModelScope.launch { repository.togglePin(notebookId) }
  }

  fun toggleLock(notebookId: String) {
    viewModelScope.launch { repository.toggleLock(notebookId) }
  }

  fun renameNotebook(notebookId: String, newTitle: String) {
    viewModelScope.launch { repository.renameNotebook(notebookId, newTitle) }
  }

  fun moveToTrash(notebookId: String) = trashWithUndo(listOf(notebookId))

  fun restoreFromTrash(notebookId: String) {
    viewModelScope.launch {
      repository.restoreFromTrash(notebookId)
      reportStatus("ノートを復元しました")
    }
  }

  fun deletePermanently(notebookId: String) {
    viewModelScope.launch { repository.deletePermanently(notebookId) }
  }

  fun emptyTrash() {
    viewModelScope.launch {
      repository.emptyTrash()
      reportStatus("ゴミ箱を空にしました")
    }
  }

  fun saveSettingsWithPin(
    updated: AppSettings,
    newPlainPin: String? = null,
    clearPin: Boolean = false,
    widgetContext: Context? = null,
  ) {
    viewModelScope.launch {
      val nextPinHash = withContext(Dispatchers.Default) {
        when {
          clearPin -> null
          !newPlainPin.isNullOrEmpty() && newPlainPin.length >= 4 -> FileNotebookRepository.hashPin(newPlainPin)
          else -> updated.pinHashSha256
        }
      }
      repository.saveSettings(updated.copy(pinHashSha256 = nextPinHash))
      widgetContext?.let { MyNoteHomeWidgetProvider.requestUpdate(it) }
      reportStatus("設定を保存しました")
    }
  }

  suspend fun verifyPinAsync(pin: String): Boolean = withContext(Dispatchers.Default) {
    val savedHash = uiState.value.settings.pinHashSha256 ?: return@withContext true
    FileNotebookRepository.verifyPin(pin, savedHash)
  }

  // --- v3.0 Gallery, FSRS Review, Cross-Notebook AI ---

  fun getFontDir(): File = repository.getFontDir()

  suspend fun reviewImage(item: DueTapeItem, reveal: Boolean): Bitmap? = withContext(Dispatchers.IO) {
    val meta = uiState.value.allActiveNotebooks.find { it.id == item.notebookId } ?: return@withContext null
    if (!meta.canShowCover(uiState.value.folders.associateBy { it.id })) return@withContext null
    val page = repository.loadNotebookDocument(meta.id)?.pages?.find { it.id == item.pageId } ?: return@withContext null
    val edge = maxOf(page.totalWidthDp, page.totalHeightDp)
    if (edge !in 1f..9000f) return@withContext null
    val scale = 900f / edge
    val bitmap = com.mynote.app.data.PdfHelper.renderPageToBitmap(repository, meta.id, meta, page, scale, includeTapes = false)
    val canvas = android.graphics.Canvas(bitmap)
    val paint = android.graphics.Paint().apply { color = android.graphics.Color.rgb(35, 122, 114) }
    val tape = item.tape
    for (t in repository.loadPageObjects(meta.id, page.id).tapes + tape) {
      if (reveal && t.id == tape.id) continue
      canvas.drawRect(t.x * scale - 1, t.y * scale - 1, (t.x + t.widthDp) * scale + 1,
        (t.y + t.heightDp) * scale + 1, paint)
    }
    val x = ((tape.x - 130) * scale).toInt().coerceIn(0, bitmap.width - 1)
    val y = ((tape.y - 80) * scale).toInt().coerceIn(0, bitmap.height - 1)
    Bitmap.createBitmap(bitmap, x, y, ((tape.widthDp + 260) * scale).toInt().coerceIn(1, bitmap.width - x),
      ((tape.heightDp + 160) * scale).toInt().coerceIn(1, bitmap.height - y))
  }

  fun gradeFsrsTape(item: DueTapeItem, remembered: Boolean) {
    viewModelScope.launch {
      repository.gradeTapeReview(item.notebookId, item.pageId, item.tape.id, remembered)
      val remaining = repository.loadDueFsrsTapes()
      remoteState.update { it.copy(dueFsrsTapes = remaining) }
      reportStatus(if (remembered) "「覚えた」を記録しました（次の復習間隔を延長）" else "要復習として短い間隔にリセットしました")
    }
  }

  fun createNotebookFromGalleryCover(
    preset: GalleryCoverPreset,
    onCreated: (String) -> Unit,
  ) {
    createNotebook(
      title = preset.name,
      mode = NotebookMode.PAGED,
      template = preset.paperTemplate,
      coverColorHex = preset.coverColorHex,
      coverStyle = preset.style,
      onCreated = onCreated,
    )
  }

  fun createNotebookFromGalleryPaper(
    preset: GalleryPaperPreset,
    onCreated: (String) -> Unit,
  ) {
    val targetFolderId = uiState.value.selectedFolderId
    viewModelScope.launch {
      val created = repository.createNotebook(
        title = preset.name,
        mode = NotebookMode.PAGED,
        template = PaperTemplate.BLANK,
        coverColorHex = COVER_COLOR_PRESETS[2],
        folderId = targetFolderId,
      )
      val doc = repository.loadNotebookDocument(created.id)
      if (doc != null && doc.pages.isNotEmpty()) {
        val updatedPages = doc.pages.mapIndexed { idx, p ->
          if (idx == 0) p.copy(customSvgTemplate = preset.svgContent) else p
        }
        repository.saveNotebookDocument(doc.copy(pages = updatedPages))
      }
      onCreated(created.id)
    }
  }

  fun saveStickerFromGallery(preset: GalleryStickerPreset) {
    viewModelScope.launch {
      val existing = repository.loadCustomStamps()
      if (existing.none { it.name == preset.name }) {
        val next = existing + CustomStamp(
          name = preset.name,
          svgContent = preset.svgContent,
          widthDp = preset.widthDp,
          heightDp = preset.heightDp,
        )
        repository.saveCustomStamps(next)
      }
    }
  }

  fun saveCsvTableStamp(stamp: CsvTableStamp) {
    viewModelScope.launch {
      val existing = repository.loadCsvTableStamps()
      val next = (existing + stamp).distinctBy { it.id }
      repository.saveCsvTableStamps(next)
      remoteState.update { it.copy(customCsvStamps = next) }
    }
  }

  fun setDefaultHandwritingFont(fileName: String) {
    viewModelScope.launch {
      val cur = repository.loadSettings()
      repository.saveSettings(cur.copy(defaultHandwritingFontFileName = fileName))
      refreshStatsAndFonts()
    }
  }

  fun askCrossNotebookAi(question: String) {
    val settings = uiState.value.settings
    viewModelScope.launch {
      remoteState.update { it.copy(isAskingCrossAi = true, crossAiError = null) }
      val snippets = repository.collectCrossNotebookSnippets(question, maxSnippets = 24)
      MyNoteAiAgent.askAcrossAllNotebooks(
        apiKey = settings.geminiApiKey,
        model = settings.geminiModel,
        question = question,
        snippets = snippets,
      ).onSuccess { answer ->
        remoteState.update { it.copy(isAskingCrossAi = false, crossAiAnswer = answer) }
      }.onFailure { err ->
        remoteState.update {
          it.copy(
            isAskingCrossAi = false,
            crossAiError = err.localizedMessage ?: "横断検索に失敗しました",
          )
        }
      }
    }
  }

  fun clearCrossNotebookAi() {
    remoteState.update { it.copy(isAskingCrossAi = false, crossAiAnswer = null, crossAiError = null) }
  }

  // ============================================================================================
  // MyNote v3.4 Home Actions (C-05, C-24, G-39, G-45, G-46, G-47)
  // ============================================================================================

  fun toggleFolderLock(folderId: String) {
    viewModelScope.launch {
      repository.toggleFolderLock(folderId)
      reportStatus("フォルダのロック状態を変更しました")
    }
  }

  fun reorderFolders(ids: List<String>) {
    viewModelScope.launch {
      try { repository.reorderFolders(ids) }
      catch (e: java.io.IOException) { reportStatus("順序を保存できませんでした。空き容量を確認してください") }
    }
  }

  fun moveFolderOrder(folderId: String, moveUp: Boolean) {
    viewModelScope.launch { repository.moveFolderOrder(folderId, moveUp) }
  }

  fun toggleCompactHomeListMode() {
    viewModelScope.launch {
      val cur = repository.loadSettings()
      repository.saveSettings(cur.copy(compactHomeListMode = !cur.compactHomeListMode))
    }
  }

  fun importMultiplePdfNotebooks(context: Context, uris: List<Uri>) {
    importPdfs(context, uris.distinct(), null)
  }

  fun loadSmartAccessBundle() {
    viewModelScope.launch {
      val bundle = repository.collectSmartAccessBundle()
      remoteState.update { it.copy(smartAccessBundle = bundle) }
    }
  }

  fun setSafSyncTreeUri(context: Context, uri: Uri) {
    viewModelScope.launch {
      runCatching {
        context.contentResolver.takePersistableUriPermission(
          uri,
          Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
        )
      }
      val cur = repository.loadSettings()
      repository.saveSettings(cur.copy(safSyncTreeUri = uri.toString()))
      reportStatus("SAF / Syncthing 同期先フォルダを設定しました")
    }
  }

  fun runSafFolderSyncNow(context: Context) {
    val treeUri = uiState.value.settings.safSyncTreeUri
    viewModelScope.launch {
      SafFolderSyncManager.syncAllToSafFolder(context, repository, treeUri, includePdfMirrors = true)
        .onSuccess { rep ->
          reportStatus("SAF同期完了: ZIP ${rep.syncedBackups}冊 / PDF ${rep.syncedPdfs}冊")
        }
        .onFailure { err ->
          reportStatus("SAF同期エラー: ${err.message}")
        }
    }
  }

  suspend fun loadSavedWebDavPassword(): String = repository.loadWebDavPassword()

  fun saveWebDavSettings(config: WebDavConfig, password: String) {
    viewModelScope.launch {
      val cur = repository.loadSettings()
      repository.saveSettings(cur.copy(webDavConfig = config))
      if (password.isNotBlank()) repository.saveWebDavPassword(password)
      reportStatus("WebDAV / クラウドバックアップ設定を保存しました")
    }
  }

  fun testWebDavConnection(config: WebDavConfig, password: String) {
    viewModelScope.launch {
      remoteState.update { it.copy(isWebDavBusy = true) }
      WebDavSyncClient.testConnection(config, password)
        .onSuccess { list ->
          remoteState.update { it.copy(isWebDavBusy = false, statusMessage = "WebDAV接続成功 (${list.size}エントリ)") }
        }
        .onFailure { err ->
          remoteState.update { it.copy(isWebDavBusy = false, statusMessage = "WebDAV接続失敗: ${err.message}") }
        }
    }
  }

  fun runWebDavBackupNow(config: WebDavConfig, password: String) {
    viewModelScope.launch {
      remoteState.update { it.copy(isWebDavBusy = true) }
      WebDavSyncClient.uploadFullBackupBundle(repository, config, password)
        .onSuccess { url ->
          val cur = repository.loadSettings()
          repository.saveSettings(cur.copy(lastBackupAtMs = System.currentTimeMillis(), webDavConfig = config))
          remoteState.update { it.copy(isWebDavBusy = false, statusMessage = "WebDAVバックアップ完了: $url") }
        }
        .onFailure { err ->
          remoteState.update { it.copy(isWebDavBusy = false, statusMessage = "WebDAV送信失敗: ${err.message}") }
        }
    }
  }

  fun exportMyNotePack(outputStream: OutputStream) {
    viewModelScope.launch {
      val settings = uiState.value.settings
      val bundle = MyNotePackBundle(
        packName = "MyNote_CustomPack",
        paperPresets = repository.loadPaperStylePresets(),
        customStamps = repository.loadCustomStamps(),
        penCases = repository.loadPenCases(),
        colorPalette = settings.recentPenColors,
      )
      withContext(Dispatchers.IO) { MyNotePackManager.exportPackZip(bundle, outputStream) }
      reportStatus(".mynotepack カスタムパックを書き出しました")
    }
  }

  fun importMyNotePack(context: Context, uri: Uri) {
    viewModelScope.launch {
      val bundle = withContext(Dispatchers.IO) {
        context.contentResolver.openInputStream(uri)?.use { MyNotePackManager.importPackZip(it) }
      }
      if (bundle == null) {
        reportStatus(".mynotepack の読み込みに失敗しました")
        return@launch
      }
      if (bundle.paperPresets.isNotEmpty()) {
        val merged = (repository.loadPaperStylePresets() + bundle.paperPresets).distinctBy { it.id }
        repository.savePaperStylePresets(merged)
      }
      if (bundle.customStamps.isNotEmpty()) {
        val merged = (repository.loadCustomStamps() + bundle.customStamps).distinctBy { it.id }
        repository.saveCustomStamps(merged)
      }
      if (bundle.penCases.isNotEmpty()) {
        val merged = (repository.loadPenCases() + bundle.penCases).distinctBy { it.id }
        repository.savePenCases(merged)
      }
      if (bundle.colorPalette.isNotEmpty()) {
        val cur = repository.loadSettings()
        repository.saveSettings(cur.copy(recentPenColors = (bundle.colorPalette + cur.recentPenColors).distinct().take(12)))
      }
      reportStatus("パック「${bundle.packName}」を取り込みました")
    }
  }

  fun createDigitalDiary(
    startYear: Int,
    startMonth: Int,
    monthCount: Int,
    includeWeekly: Boolean,
    coverColorHex: Long,
    onCreated: (String) -> Unit,
  ) {
    viewModelScope.launch {
      val plan = DigitalDiaryGenerator.generateDiary(
        startYear = startYear,
        startMonth = startMonth,
        monthCount = monthCount,
        includeWeeklyPages = includeWeekly,
        coverColorHex = coverColorHex,
      )
      val meta = repository.createDigitalDiaryNotebook(plan, coverColorHex, uiState.value.selectedFolderId)
      if (meta == null) {
        reportStatus("ダイアリーの作成に失敗しました")
        return@launch
      }
      reportStatus("ダイアリー（${plan.pages.size}ページ）を作成しました")
      onCreated(meta.id)
    }
  }

  fun saveExamCountdown(context: Context, title: String, targetDateMs: Long) {
    viewModelScope.launch {
      val cur = repository.loadSettings()
      repository.saveSettings(cur.copy(examCountdownTitle = title.trim(), examCountdownDateMs = targetDateMs))
      MyNoteHomeWidgetProvider.requestUpdate(context)
      reportStatus(if (targetDateMs > 0L) "試験カウントダウンをウィジェットに設定しました" else "カウントダウンをクリアしました")
    }
  }

  private fun resolveFileName(context: Context, uri: Uri): String {
    context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
      if (cursor.moveToFirst()) {
        val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
        if (idx >= 0) return cursor.getString(idx).orEmpty()
      }
    }
    return uri.lastPathSegment ?: "Document"
  }

  // --- v3.5 Home Actions ---

  fun gradeFsrsTapeWithRating(item: DueTapeItem, rating: FsrsRating) {
    viewModelScope.launch {
      repository.gradeTapeReviewWithRating(item.notebookId, item.pageId, item.tape.id, rating)
      val remaining = repository.loadDueFsrsTapes()
      remoteState.update { it.copy(dueFsrsTapes = remaining) }
      reportStatus("FSRS 復習評価: ${rating.label} (${rating.stabilityFactorHint})")
    }
  }

  fun duplicateNotebook(meta: NotebookMeta, stripInternalLinks: Boolean = false) {
    viewModelScope.launch {
      val created = repository.duplicateNotebook(meta.id, stripInternalLinks = stripInternalLinks)
      if (created != null) {
        reportStatus(
          if (stripInternalLinks) "内部リンクを除去して「${created.title}」へ複製しました"
          else "「${created.title}」へ複製しました",
        )
      } else {
        reportStatus("ノートの複製に失敗しました")
      }
    }
  }

  fun importOfficeOrEpub(context: Context, uri: Uri, onOpenNotebook: (String) -> Unit) {
    val fileName = resolveFileName(context, uri)
    val ext = fileName.substringAfterLast('.', "").lowercase(Locale.US)
    val baseTitle = fileName.substringBeforeLast('.').ifBlank { "変換インポート" }
    val folderId = uiState.value.selectedFolderId
    viewModelScope.launch {
      remoteState.update { it.copy(isV35Busy = true) }
      val meta = try {
        repository.importOfficeOrEpubAsNotebook(
        context = context,
        uri = uri,
        title = baseTitle,
          extensionLower = ext,
          folderId = folderId,
        )
      } catch (cancel: kotlinx.coroutines.CancellationException) { throw cancel }
      catch (_: Exception) {
        reportStatus("ファイルを読み込めません。接続と保存先を確認してください")
        return@launch
      } finally { remoteState.update { it.copy(isV35Busy = false) } }
      if (meta != null) {
        reportStatus("「${meta.title}」を取り込みました")
        onOpenNotebook(meta.id)
      } else {
        reportStatus("未対応または空のファイルです (.docx / .pptx / .epub 対応)")
      }
    }
  }

  fun importMarkdownAsNotebook(context: Context, uri: Uri, onOpenNotebook: (String) -> Unit) {
    val fileName = resolveFileName(context, uri)
    val fallbackTitle = fileName.substringBeforeLast('.').ifBlank { "Markdownノート" }
    val folderId = uiState.value.selectedFolderId
    viewModelScope.launch {
      val meta = try {
        withContext(Dispatchers.IO) {
          val raw = checkNotNull(context.contentResolver.openInputStream(uri)).bufferedReader().use { reader ->
            buildString {
              val buffer = CharArray(8192)
              while (true) {
                val n = reader.read(buffer)
                if (n < 0) break
                require(length.toLong() + n <= Runtime.getRuntime().maxMemory() / 32)
                append(buffer, 0, n)
              }
            }
          }
          require(raw.isNotBlank())
          val (parsedTitle, blocks) = DocumentMarkdownHelper.fromMarkdown(raw)
          repository.createNotebookFromMarkdown(
            title = parsedTitle?.takeIf { it.isNotBlank() } ?: fallbackTitle, blocks = blocks, folderId = folderId)
        }
      } catch (cancel: kotlinx.coroutines.CancellationException) { throw cancel }
      catch (_: IllegalArgumentException) {
        reportStatus("空の文書または大きすぎる文書です。内容を確認し、長い文書は分けてください")
        return@launch
      } catch (_: Exception) { null }
      if (meta != null) {
        reportStatus("Markdown「${meta.title}」を取り込みました")
        onOpenNotebook(meta.id)
      } else {
        reportStatus("Markdown の読み込みに失敗しました")
      }
    }
  }

  fun clipWebUrlAsNotebook(urlString: String, onOpenNotebook: (String) -> Unit) {
    val folderId = uiState.value.selectedFolderId
    viewModelScope.launch {
      remoteState.update { it.copy(isV35Busy = true) }
      repository.createNotebookFromWebClip(urlString.trim(), folderId = folderId)
        .onSuccess { meta ->
          remoteState.update { it.copy(isV35Busy = false) }
          reportStatus("Web記事「${meta.title}」をクリーンPDF化しました")
          onOpenNotebook(meta.id)
        }
        .onFailure { err ->
          remoteState.update { it.copy(isV35Busy = false) }
          reportStatus(err.message ?: "Web記事の取得に失敗しました")
        }
    }
  }

  fun generateAudioOverview(context: Context, selectedNotebookIds: Set<String>) {
    if (selectedNotebookIds.isEmpty()) {
      reportStatus("音声化するノートを1冊以上選択してください")
      return
    }
    val settings = uiState.value.settings
    viewModelScope.launch {
      remoteState.update { it.copy(isV35Busy = true) }
      val pairs = withContext(Dispatchers.IO) {
        selectedNotebookIds.mapNotNull { nbId ->
          val doc = repository.loadNotebookDocument(nbId) ?: return@mapNotNull null
          val body = buildString {
            doc.pages.take(8).forEachIndexed { idx, p ->
              val objs = repository.loadPageObjects(nbId, p.id)
              if (p.recognizedHandwritingText.isNotBlank()) appendLine("P${idx + 1}: ${p.recognizedHandwritingText}")
              objs.textBoxes.forEach { appendLine(it.text) }
              objs.stickyNotes.forEach { appendLine("${it.title} ${it.body}") }
            }
            doc.documentBlocks.forEach { if (it.text.isNotBlank()) appendLine(it.text) }
          }.trim()
          doc.meta.title to body
        }
      }
      val scriptRes = AudioOverviewManager.generatePodcastScript(
        apiKey = settings.geminiApiKey,
        model = settings.geminiModel,
        notebookTitlesAndTexts = pairs,
      )
      val outWav = File(context.cacheDir, "audio_overview_${System.currentTimeMillis()}.wav")
      val wavRes = AudioOverviewManager.synthesizeScriptToWav(
        context = context,
        script = scriptRes.script,
        outWavFile = outWav,
      )
      remoteState.update {
        it.copy(
          isV35Busy = false,
          audioOverviewScript = scriptRes.script,
          audioOverviewWavFile = wavRes.getOrNull(),
        )
      }
      reportStatus(
        if (wavRes.isSuccess) "オーディオ概要 (${scriptRes.title}) を生成しました"
        else "台本を生成しました（端末TTS音声生成はスキップされました）",
      )
    }
  }

  fun askCrossNotebooksWithCitations(question: String) {
    val settings = uiState.value.settings
    viewModelScope.launch {
      remoteState.update { it.copy(isAskingCrossAi = true) }
      V35AiWorkflows.askCrossNotebooksWithCitations(
        apiKey = settings.geminiApiKey,
        model = settings.geminiModel,
        question = question,
        repository = repository,
      ).onSuccess { res ->
        remoteState.update { it.copy(isAskingCrossAi = false, citationAnswer = res, crossAiAnswer = res.answer) }
      }.onFailure { err ->
        remoteState.update { it.copy(isAskingCrossAi = false, crossAiError = err.message) }
      }
    }
  }

  fun toggleWearVoiceAutoSync(enabled: Boolean) {
    viewModelScope.launch {
      repository.saveSettings(uiState.value.settings.copy(wearSyncAutoCreateNotebook = enabled))
    }
  }

  fun saveFloatingMiniMemoOpacity(opacity: Float) {
    val clamped = opacity.coerceIn(0.3f, 0.98f)
    viewModelScope.launch {
      repository.saveSettings(uiState.value.settings.copy(floatingMemoOpacity = clamped))
      reportStatus("フローティングメモの透明度を ${(clamped * 100).toInt()}% に保存しました")
    }
  }

  internal val watchTransfer = androidx.compose.runtime.mutableStateOf(false)
  internal val watchRetry = androidx.compose.runtime.mutableStateOf<Uri?>(null)
  fun importWearVoiceAudioFile(context: Context, uri: Uri) {
    val settings = uiState.value.settings
    val title = resolveFileName(context, uri).substringBeforeLast('.')
    if (watchTransfer.value) return
    watchTransfer.value = true
    viewModelScope.launch {
      try {
      remoteState.update { it.copy(isV35Busy = true) }
      WearVoiceSyncManager.ingestAudioUriFromWatch(
        context = context,
        repository = repository,
        audioUri = uri,
        title = title,
        apiKey = settings.geminiApiKey,
        geminiModel = settings.geminiModel,
      ).onSuccess {
        remoteState.update { it.copy(isV35Busy = false) }
        watchRetry.value = null
        context.getSharedPreferences("recent_actions", 0).edit().putLong("watch", System.currentTimeMillis()).apply()
        reportStatus("ウォッチ音声メモを「Wear 音声メモ」ノートへ取り込みました")
      }.onFailure { err ->
        remoteState.update { it.copy(isV35Busy = false) }
        watchRetry.value = uri
        reportStatus(err.message ?: "音声取込に失敗しました")
      }
      } finally { watchTransfer.value = false; remoteState.update { it.copy(isV35Busy = false) } }
    }
  }

  fun simulateQuickWearVoiceMemo(context: Context, title: String, transcript: String) {
    val settings = uiState.value.settings
    viewModelScope.launch {
      remoteState.update { it.copy(isV35Busy = true) }
      WearVoiceSyncManager.ingestWearMemoIntoNotebook(
        context = context,
        repository = repository,
        payload = WearVoiceSyncManager.WearMemoPayload(
          recordedAtMs = System.currentTimeMillis(),
          title = title,
          transcript = transcript,
        ),
        apiKey = settings.geminiApiKey,
        geminiModel = settings.geminiModel,
      ).onSuccess {
        remoteState.update { it.copy(isV35Busy = false) }
        reportStatus("「Wear 音声メモ」へ日時見出し付きで追記しました")
      }.onFailure { err ->
        remoteState.update { it.copy(isV35Busy = false) }
        reportStatus(err.message ?: "メモ追記に失敗しました")
      }
    }
  }

  // --- v4.0 Home Actions (E-Ink, PC/Web Companion, Email-to-Note) ---

  fun toggleEinkMode(enabled: Boolean) {
    viewModelScope.launch {
      repository.saveSettings(
        uiState.value.settings.copy(
          einkModeEnabled = enabled,
          themePreset = if (enabled) com.mynote.app.data.AppThemePreset.EINK_HIGH_CONTRAST else com.mynote.app.data.AppThemePreset.TEAL,
        ),
      )
      reportStatus(if (enabled) "E-Ink 高コントラストモードを有効化しました" else "通常カラーテーマに戻しました")
    }
  }

  fun toggleCompanionServer() {
    if (com.mynote.app.data.LocalHttpMirrorServer.isRunning) {
      com.mynote.app.data.LocalHttpMirrorServer.stop()
      remoteState.update { it.copy(isCompanionRunning = false, companionUrl = "") }
      reportStatus("PC / Web コンパニオンサーバーを停止しました")
    } else {
      val url = com.mynote.app.data.LocalHttpMirrorServer.start(repository)
      remoteState.update { it.copy(isCompanionRunning = true, companionUrl = url) }
      reportStatus("PC / Web コンパニオン起動: $url/companion")
    }
  }

  fun saveEmailToNoteConfig(cfg: com.mynote.app.data.EmailToNoteConfig) {
    viewModelScope.launch {
      repository.saveSettings(uiState.value.settings.copy(emailToNoteConfig = cfg))
      reportStatus("メール取込設定を保存しました")
    }
  }

  fun importEmlUri(context: Context, uri: Uri, onOpenNotebook: (String) -> Unit) {
    val folderId = uiState.value.selectedFolderId
    viewModelScope.launch {
      remoteState.update { it.copy(isV35Busy = true) }
      val rawText = withContext(Dispatchers.IO) {
        context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
      }
      val parsed = com.mynote.app.data.EmailToNoteManager.parseRawEmail(rawText)
      com.mynote.app.data.EmailToNoteManager.ingestParsedEmailIntoRepository(context, repository, parsed, folderId)
        .onSuccess { nbId ->
          remoteState.update { it.copy(isV35Busy = false) }
          reportStatus("メール「${parsed.subject}」を取り込みました")
          onOpenNotebook(nbId)
        }
        .onFailure { err ->
          remoteState.update { it.copy(isV35Busy = false) }
          reportStatus(err.message ?: ".eml メールの読込に失敗しました")
        }
    }
  }

  fun fetchEmailsOverImap(
    context: Context,
    config: com.mynote.app.data.EmailToNoteConfig,
    password: String,
    onOpenNotebook: (String) -> Unit,
  ) {
    val folderId = uiState.value.selectedFolderId
    viewModelScope.launch {
      repository.saveSettings(uiState.value.settings.copy(emailToNoteConfig = config))
      remoteState.update { it.copy(isV35Busy = true) }
      com.mynote.app.data.EmailToNoteManager.fetchUnseenEmailsOverImap(config, password)
        .onSuccess { messages ->
          if (messages.isEmpty()) {
            remoteState.update { it.copy(isV35Busy = false) }
            reportStatus("一致する新規未読メールはありませんでした")
          } else {
            var lastId: String? = null
            messages.forEach { msg ->
              lastId = com.mynote.app.data.EmailToNoteManager.ingestParsedEmailIntoRepository(context, repository, msg, folderId).getOrNull()
            }
            remoteState.update { it.copy(isV35Busy = false) }
            reportStatus("メール ${messages.size}件を取り込みました")
            lastId?.let(onOpenNotebook)
          }
        }
        .onFailure { err ->
          remoteState.update { it.copy(isV35Busy = false) }
          reportStatus(err.message ?: "IMAP 受信に失敗しました")
        }
    }
  }

  fun refreshKanariaModelState(context: Context) {
    viewModelScope.launch(Dispatchers.IO) {
      KanariaModelManager.refreshState(context)
    }
  }

  fun downloadKanariaModel(context: Context) {
    KanariaModelManager.startDownload(context)
    reportStatus("Kanaria v1.0 音声認識モデルをダウンロード開始しました")
  }

  fun cancelKanariaDownload(context: Context) {
    KanariaModelManager.cancelDownload(context)
    reportStatus("モデルダウンロードをキャンセルしました")
  }

  fun deleteKanariaModel(context: Context) {
    KanariaModelManager.deleteModels(context)
    reportStatus("Kanaria v1.0 音声認識モデルを削除しました")
  }

  class Factory(private val repository: NotebookRepository) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T =
      NotebookListViewModel(repository) as T
  }
}
