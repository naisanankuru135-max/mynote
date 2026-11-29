package com.mynote.app.ui.home

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.mynote.app.data.AppSettings
import com.mynote.app.data.COVER_COLOR_PRESETS
import com.mynote.app.data.FileNotebookRepository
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
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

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
  val searchQuery: String = "",
  val filter: NotebookFilter = NotebookFilter.ALL,
  val settings: AppSettings = AppSettings(),
  val isLoading: Boolean = true,
  val statusMessage: String? = null,
)

class NotebookListViewModel(
  private val repository: NotebookRepository,
) : ViewModel() {

  private val searchQuery = MutableStateFlow("")
  private val activeFilter = MutableStateFlow(NotebookFilter.ALL)
  private val isReady = MutableStateFlow(false)
  private val statusMessage = MutableStateFlow<String?>(null)

  val uiState: StateFlow<NotebookListUiState> = combine(
    repository.notebooks,
    repository.trashedNotebooks,
    repository.settings,
    searchQuery,
    activeFilter,
    isReady,
    statusMessage,
  ) { values ->
    @Suppress("UNCHECKED_CAST")
    val active = values[0] as List<NotebookMeta>
    @Suppress("UNCHECKED_CAST")
    val trashed = values[1] as List<NotebookMeta>
    val settings = values[2] as AppSettings
    val query = values[3] as String
    val filter = values[4] as NotebookFilter
    val ready = values[5] as Boolean
    val msg = values[6] as String?

    val source = if (filter == NotebookFilter.TRASH) trashed else active
    val filtered = source.filter { meta ->
      val matchesQuery = query.isBlank() ||
        meta.title.contains(query, ignoreCase = true) ||
        meta.tags.any { it.contains(query, ignoreCase = true) }
      val matchesFilter = when (filter) {
        NotebookFilter.ALL, NotebookFilter.TRASH -> true
        NotebookFilter.PINNED -> meta.isPinned
        NotebookFilter.PAGED -> meta.mode == NotebookMode.PAGED && !meta.hasPdf
        NotebookFilter.INFINITE -> meta.mode == NotebookMode.INFINITE
        NotebookFilter.PDF -> meta.hasPdf
      }
      matchesQuery && matchesFilter
    }
    NotebookListUiState(
      notebooks = filtered,
      searchQuery = query,
      filter = filter,
      settings = settings,
      isLoading = !ready,
      statusMessage = msg,
    )
  }.stateIn(
    scope = viewModelScope,
    started = SharingStarted.WhileSubscribed(5_000),
    initialValue = NotebookListUiState(),
  )

  init {
    viewModelScope.launch {
      repository.refreshNotebooks()
      isReady.value = true
    }
  }

  fun clearStatusMessage() {
    statusMessage.value = null
  }

  fun reportStatus(message: String) {
    statusMessage.value = message
  }

  fun onSearchQueryChange(query: String) {
    searchQuery.value = query
  }

  fun onFilterSelected(filter: NotebookFilter) {
    activeFilter.value = filter
  }

  fun createNotebook(
    title: String,
    mode: NotebookMode,
    template: PaperTemplate,
    coverColorHex: Long = COVER_COLOR_PRESETS.first(),
    onCreated: (String) -> Unit,
  ) {
    viewModelScope.launch {
      val created = repository.createNotebook(title, mode, template, coverColorHex)
      onCreated(created.id)
    }
  }

  fun importPdf(context: Context, uri: Uri, onImported: (String) -> Unit) {
    viewModelScope.launch {
      val title = resolveFileName(context, uri).removeSuffix(".pdf").ifBlank { "PDFノート" }
      val imported = repository.importPdfNotebook(context, uri, title)
      if (imported != null) {
        statusMessage.value = "PDF「${imported.title}」を読み込みました"
        onImported(imported.id)
      } else {
        statusMessage.value = "PDFの読み込みに失敗しました"
      }
    }
  }

  fun importBackupZip(context: Context, uri: Uri) {
    viewModelScope.launch {
      val imported = context.contentResolver.openInputStream(uri)?.use { input ->
        repository.importBackupZip(input)
      }
      statusMessage.value = if (imported != null) {
        "「${imported.title}」をバックアップから復元しました"
      } else {
        "バックアップファイルの読み込みに失敗しました"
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
      statusMessage.value = "ゴミ箱に移動しました"
    }
  }

  fun restoreFromTrash(notebookId: String) {
    viewModelScope.launch {
      repository.restoreFromTrash(notebookId)
      statusMessage.value = "ノートを復元しました"
    }
  }

  fun deletePermanently(notebookId: String) {
    viewModelScope.launch { repository.deletePermanently(notebookId) }
  }

  fun emptyTrash() {
    viewModelScope.launch {
      repository.emptyTrash()
      statusMessage.value = "ゴミ箱を空にしました"
    }
  }

  fun saveSettings(updated: AppSettings) {
    viewModelScope.launch {
      repository.saveSettings(updated)
      statusMessage.value = "設定を保存しました"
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
      statusMessage.value = "設定を保存しました"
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
