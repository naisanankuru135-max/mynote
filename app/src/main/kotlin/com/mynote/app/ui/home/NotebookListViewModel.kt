package com.mynote.app.ui.home

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.mynote.app.data.AppSettings
import com.mynote.app.data.COVER_COLOR_PRESETS
import com.mynote.app.data.DriveBackupFile
import com.mynote.app.data.FileNotebookRepository
import com.mynote.app.data.GeminiApiClient
import com.mynote.app.data.GoogleDriveClient
import com.mynote.app.data.GoogleDriveShareHelper
import com.mynote.app.data.NotebookFolder
import com.mynote.app.data.NotebookMeta
import com.mynote.app.data.NotebookMode
import com.mynote.app.data.NotebookRepository
import com.mynote.app.data.PaperTemplate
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

enum class NotebookFilter(val label: String) {
  ALL("すべて"),
  PINNED("ピン留め"),
  PAGED("ページ形式"),
  INFINITE("無限キャンバス"),
  PDF("PDF"),
  TRASH("ゴミ箱"),
}

data class NotebookListUiState(
  val notebooks: List<NotebookMeta> = emptyList(),
  val folders: List<NotebookFolder> = emptyList(),
  val folderNotebookCounts: Map<String, Int> = emptyMap(),
  val selectedFolderId: String? = null,
  val isSelectionMode: Boolean = false,
  val selectedNotebookIds: Set<String> = emptySet(),
  val searchQuery: String = "",
  val filter: NotebookFilter = NotebookFilter.ALL,
  val settings: AppSettings = AppSettings(),
  val driveFiles: List<DriveBackupFile> = emptyList(),
  val isDriveBusy: Boolean = false,
  val availableModels: List<String> = emptyList(),
  val isFetchingModels: Boolean = false,
  val isLoading: Boolean = true,
  val statusMessage: String? = null,
)

private data class HomeFilterState(
  val query: String = "",
  val filter: NotebookFilter = NotebookFilter.ALL,
  val selectedFolderId: String? = null,
  val isSelectionMode: Boolean = false,
  val selectedNotebookIds: Set<String> = emptySet(),
)

private data class HomeRemoteState(
  val driveFiles: List<DriveBackupFile> = emptyList(),
  val isDriveBusy: Boolean = false,
  val availableModels: List<String> = emptyList(),
  val isFetchingModels: Boolean = false,
  val isReady: Boolean = false,
  val statusMessage: String? = null,
)

class NotebookListViewModel(
  private val repository: NotebookRepository,
) : ViewModel() {

  private val filterState = MutableStateFlow(HomeFilterState())
  private val remoteState = MutableStateFlow(HomeRemoteState())

  val uiState: StateFlow<NotebookListUiState> = combine(
    repository.notebooks,
    repository.trashedNotebooks,
    repository.folders,
    repository.settings,
    filterState,
    remoteState,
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

    val validFolderIds = folders.map { it.id }.toSet()
    val effectiveFolderId = fs.selectedFolderId?.takeIf { it in validFolderIds }
    val folderCounts = active.mapNotNull { it.folderId }.groupingBy { it }.eachCount()

    val source = if (fs.filter == NotebookFilter.TRASH) trashed else active
    val filtered = source.filter { meta ->
      val matchesFolder = fs.filter == NotebookFilter.TRASH ||
        effectiveFolderId == null ||
        meta.folderId == effectiveFolderId
      val matchesQuery = fs.query.isBlank() ||
        meta.title.contains(fs.query, ignoreCase = true) ||
        meta.tags.any { it.contains(fs.query, ignoreCase = true) }
      val matchesFilter = when (fs.filter) {
        NotebookFilter.ALL, NotebookFilter.TRASH -> true
        NotebookFilter.PINNED -> meta.isPinned
        NotebookFilter.PAGED -> meta.mode == NotebookMode.PAGED && !meta.hasPdf
        NotebookFilter.INFINITE -> meta.mode == NotebookMode.INFINITE
        NotebookFilter.PDF -> meta.hasPdf
      }
      matchesFolder && matchesQuery && matchesFilter
    }

    NotebookListUiState(
      notebooks = filtered,
      folders = folders,
      folderNotebookCounts = folderCounts,
      selectedFolderId = effectiveFolderId,
      isSelectionMode = fs.isSelectionMode,
      selectedNotebookIds = fs.selectedNotebookIds,
      searchQuery = fs.query,
      filter = fs.filter,
      settings = settings,
      driveFiles = rs.driveFiles,
      isDriveBusy = rs.isDriveBusy,
      availableModels = rs.availableModels,
      isFetchingModels = rs.isFetchingModels,
      isLoading = !rs.isReady,
      statusMessage = rs.statusMessage,
    )
  }.stateIn(
    scope = viewModelScope,
    started = SharingStarted.WhileSubscribed(5_000),
    initialValue = NotebookListUiState(),
  )

  init {
    viewModelScope.launch {
      repository.refreshNotebooks()
      remoteState.update { it.copy(isReady = true) }
    }
  }

  fun clearStatusMessage() {
    remoteState.update { it.copy(statusMessage = null) }
  }

  fun reportStatus(message: String) {
    remoteState.update { it.copy(statusMessage = message) }
  }

  fun onSearchQueryChange(query: String) {
    filterState.update { it.copy(query = query) }
  }

  fun onFilterSelected(filter: NotebookFilter) {
    filterState.update {
      it.copy(
        filter = filter,
        selectedFolderId = if (filter == NotebookFilter.TRASH) null else it.selectedFolderId,
        isSelectionMode = if (filter == NotebookFilter.TRASH) false else it.isSelectionMode,
        selectedNotebookIds = if (filter == NotebookFilter.TRASH) emptySet() else it.selectedNotebookIds,
      )
    }
  }

  // --- Folders & Multi-select Grouping ---

  fun selectFolder(folderId: String?) {
    filterState.update { it.copy(selectedFolderId = folderId) }
  }

  fun createFolder(name: String, colorHex: Long = COVER_COLOR_PRESETS.first()) {
    viewModelScope.launch {
      val created = repository.createFolder(name, colorHex)
      reportStatus("フォルダ「${created.name}」を作成しました")
    }
  }

  fun renameFolder(folderId: String, newName: String) {
    viewModelScope.launch {
      repository.renameFolder(folderId, newName)
      reportStatus("フォルダ名を変更しました")
    }
  }

  fun deleteFolder(folderId: String) {
    viewModelScope.launch {
      repository.deleteFolder(folderId)
      filterState.update {
        if (it.selectedFolderId == folderId) it.copy(selectedFolderId = null) else it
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

  fun createFolderAndMoveSelected(folderName: String, colorHex: Long = COVER_COLOR_PRESETS.first()) {
    val ids = uiState.value.selectedNotebookIds
    viewModelScope.launch {
      val folder = repository.createFolder(folderName, colorHex)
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

  // --- Notebooks ---

  fun createNotebook(
    title: String,
    mode: NotebookMode,
    template: PaperTemplate,
    coverColorHex: Long = COVER_COLOR_PRESETS.first(),
    onCreated: (String) -> Unit,
  ) {
    val targetFolderId = uiState.value.selectedFolderId
    viewModelScope.launch {
      val created = repository.createNotebook(title, mode, template, coverColorHex, targetFolderId)
      onCreated(created.id)
    }
  }

  fun importPdf(context: Context, uri: Uri, onImported: (String) -> Unit) {
    val targetFolderId = uiState.value.selectedFolderId
    viewModelScope.launch {
      val title = resolveFileName(context, uri).removeSuffix(".pdf").ifBlank { "PDFノート" }
      val imported = repository.importPdfNotebook(context, uri, title, folderId = targetFolderId)
      if (imported != null) {
        reportStatus("PDF「${imported.title}」を読み込みました")
        onImported(imported.id)
      } else {
        reportStatus("PDFの読み込みに失敗しました")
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
        reportStatus("全ノート＋フォルダのバックアップを保存しました")
      } catch (e: Exception) {
        reportStatus("バックアップ保存失敗: ${e.message ?: "エラー"}")
      }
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
        val name = "${meta.title}.mynote.zip"
        val file = withContext(Dispatchers.IO) {
          GoogleDriveShareHelper.createTempExportFile(context, name).also { tmp ->
            tmp.outputStream().use { repository.exportBackupZip(meta.id, it) }
          }
        }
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

  // --- Google Drive API v3 Direct Cloud Sync ---

  fun refreshGoogleDriveFiles() {
    val token = uiState.value.settings.googleDriveAccessToken
    if (token.isBlank()) {
      reportStatus("Google Drive API トークンを設定すると直接クラウド同期できます")
      return
    }
    viewModelScope.launch {
      remoteState.update { it.copy(isDriveBusy = true) }
      GoogleDriveClient.listBackupFiles(token)
        .onSuccess { files ->
          remoteState.update { it.copy(driveFiles = files, isDriveBusy = false) }
        }
        .onFailure { err ->
          remoteState.update { it.copy(isDriveBusy = false, statusMessage = err.message) }
        }
    }
  }

  fun syncAllToGoogleDriveApi(context: Context) {
    val token = uiState.value.settings.googleDriveAccessToken
    if (token.isBlank()) {
      reportStatus("先に Google Drive アクセストークンを設定してください")
      return
    }
    viewModelScope.launch {
      remoteState.update { it.copy(isDriveBusy = true) }
      var tempZip: File? = null
      try {
        val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.getDefault()).format(Date())
        val fileName = "MyNote_Backup_$stamp.zip"
        tempZip = withContext(Dispatchers.IO) {
          GoogleDriveShareHelper.createTempExportFile(context, fileName).also { f ->
            f.outputStream().use { repository.exportAllNotebooksZip(it) }
          }
        }
        GoogleDriveClient.uploadBackupFile(token, fileName, tempZip)
          .onSuccess { uploaded ->
            reportStatus("Google Drive「MyNote_Backups」へ同期完了: ${uploaded.name}")
            refreshGoogleDriveFiles()
          }
          .onFailure { err ->
            reportStatus(err.message ?: "Google Drive アップロード失敗")
          }
      } catch (e: Exception) {
        reportStatus("Google Drive 同期エラー: ${e.message ?: "エラー"}")
      } finally {
        tempZip?.delete()
        remoteState.update { it.copy(isDriveBusy = false) }
      }
    }
  }

  fun restoreFromGoogleDriveApi(context: Context, driveFile: DriveBackupFile) {
    val token = uiState.value.settings.googleDriveAccessToken
    if (token.isBlank()) {
      reportStatus("Google Drive アクセストークンが未設定です")
      return
    }
    viewModelScope.launch {
      remoteState.update { it.copy(isDriveBusy = true) }
      var downloaded: File? = null
      try {
        val tmp = GoogleDriveShareHelper.createTempExportFile(context, "dl_${driveFile.id}.zip")
        downloaded = tmp
        GoogleDriveClient.downloadBackupFile(token, driveFile.id, tmp)
          .onSuccess { file ->
            val imported = withContext(Dispatchers.IO) {
              file.inputStream().use { repository.importBackupOrBundleZip(it) }
            }
            reportStatus(
              if (imported.isNotEmpty()) "Google Drive から ${imported.size}件のノートを復元しました"
              else "ダウンロードしたファイルからノートを復元できませんでした",
            )
          }
          .onFailure { err ->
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

  fun moveToTrash(notebookId: String) {
    viewModelScope.launch {
      repository.moveToTrash(notebookId)
      reportStatus("ゴミ箱に移動しました")
    }
  }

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

  fun saveSettings(updated: AppSettings) {
    viewModelScope.launch {
      repository.saveSettings(updated)
      reportStatus("設定を保存しました")
    }
  }

  fun saveSettingsWithPin(
    updated: AppSettings,
    newPlainPin: String? = null,
    clearPin: Boolean = false,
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
      reportStatus("設定を保存しました")
    }
  }

  suspend fun verifyPinAsync(pin: String): Boolean = withContext(Dispatchers.Default) {
    val savedHash = uiState.value.settings.pinHashSha256 ?: return@withContext true
    FileNotebookRepository.verifyPin(pin, savedHash)
  }

  fun verifyPin(pin: String): Boolean {
    val savedHash = uiState.value.settings.pinHashSha256 ?: return true
    return FileNotebookRepository.verifyPin(pin, savedHash)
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

  class Factory(private val repository: NotebookRepository) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T =
      NotebookListViewModel(repository) as T
  }
}
