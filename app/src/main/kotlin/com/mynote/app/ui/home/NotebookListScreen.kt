package com.mynote.app.ui.home
import com.mynote.app.data.effectiveFingerMode

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Edit
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.automirrored.filled.DriveFileMove
import androidx.compose.material.icons.automirrored.filled.Label
import androidx.compose.material.icons.automirrored.filled.LibraryBooks
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.automirrored.filled.ViewList
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.ui.focus.focusRequester
import androidx.compose.material.icons.filled.AllInclusive
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.DriveFileRenameOutline
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.FolderZip
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.RestoreFromTrash
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.RadioButton
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import com.mynote.app.ui.editor.UiBitmapCache
import com.mynote.app.ui.workspaceEntrance
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.google.mlkit.vision.documentscanner.GmsDocumentScannerOptions
import com.google.mlkit.vision.documentscanner.GmsDocumentScanning
import com.google.mlkit.vision.documentscanner.GmsDocumentScanningResult
import com.mynote.app.data.AppSettings
import com.mynote.app.data.AppThemePreset
import com.mynote.app.data.COVER_COLOR_PRESETS
import com.mynote.app.data.CoverStyle
import com.mynote.app.data.DriveBackupFile
import com.mynote.app.data.NotebookFolder
import com.mynote.app.data.NotebookMeta
import com.mynote.app.data.NotebookMode
import com.mynote.app.data.NotebookRepository
import com.mynote.app.data.NotebookSortOrder
import com.mynote.app.data.PAPER_BG_COLOR_PRESETS
import com.mynote.app.data.PaperOrientation
import com.mynote.app.data.PaperSize
import com.mynote.app.data.PaperTemplate
import com.mynote.app.data.PaperTexture
import com.mynote.app.data.RECOMMENDED_GEMINI_MODELS
import com.mynote.app.data.RECOMMENDED_IMAGE_GEN_MODELS
import com.mynote.app.ui.editor.AskNotesAndLatexDialog
import com.mynote.app.ui.editor.CrossNotebookAiSheet
import com.mynote.app.ui.overlay.FloatingMiniMemoService
import com.mynote.app.ui.overlay.ScreenOffMemoActivity
import java.io.File
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

private sealed interface PendingPinAction {
  val notebook: NotebookMeta
  val titlePrefix: String
  val confirmLabel: String

  data class Open(override val notebook: NotebookMeta) : PendingPinAction {
    override val titlePrefix = "PINロック解除"
    override val confirmLabel = "開く"
  }

  data class Unlock(override val notebook: NotebookMeta) : PendingPinAction {
    override val titlePrefix = "ロック解除の確認"
    override val confirmLabel = "ロック解除"
  }

  data class MoveToTrash(override val notebook: NotebookMeta) : PendingPinAction {
    override val titlePrefix = "削除前のPIN確認"
    override val confirmLabel = "ゴミ箱へ移動"
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotebookListScreen(
  repository: NotebookRepository,
  onOpenNotebook: (String) -> Unit,
  modifier: Modifier = Modifier,
  onOpenNotebookAtPage: (String, Int) -> Unit = { id, _ -> onOpenNotebook(id) },
  startFsrsOnLaunch: Boolean = false,
  onConsumeFsrsLaunch: () -> Unit = {},
  viewModel: NotebookListViewModel = viewModel(
    factory = NotebookListViewModel.Factory(repository),
  ),
) {
  val context = LocalContext.current
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  androidx.lifecycle.compose.LifecycleResumeEffect(viewModel) {
    viewModel.resumeShelfReads()
    onPauseOrDispose { viewModel.pauseShelfReads() }
  }
  val snackbarHostState = remember { SnackbarHostState() }
  val favoriteScope = rememberCoroutineScope()
  var favoriteUndo by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
  var showHomeMenu by remember { mutableStateOf(false) }
  val shelfPrefs = remember(context) { context.getSharedPreferences("library_layout", 0) }
  var shelfOrder by remember { mutableStateOf(shelfOrder(shelfPrefs.getString("order", "").orEmpty())) }
  var hiddenShelves by remember {
    mutableStateOf(shelfPrefs.getStringSet("off", setOf("お知らせ"))?.toSet().orEmpty())
  }
  var arrange by remember { mutableStateOf(false) }
  var showFilters by remember { mutableStateOf(false) }
  var showTags by remember { mutableStateOf(false) }

  var showCreateDialog by remember { mutableStateOf(false) }
  var showQuickCreateSheet by remember { mutableStateOf(false) }
  var showSmartAccessSheet by remember { mutableStateOf(false) }
  var showCreateDiaryDialog by remember { mutableStateOf(false) }
  var showCloudSyncDialog by remember { mutableStateOf(false) }
  var showAssetGallery by remember { mutableStateOf(false) }
  var showCrossAiDialog by remember { mutableStateOf(false) }
  var showCitationAskDialog by remember { mutableStateOf(false) }
  var showWebClipperDialog by remember { mutableStateOf(false) }
  var showAudioOverviewDialog by remember { mutableStateOf(false) }
  var showWearVoiceDialog by remember { mutableStateOf(false) }
  var showScreenOffOverlayDialog by remember { mutableStateOf(false) }
  var showEmailToNoteDialog by remember { mutableStateOf(false) }
  var showEinkCompanionDialog by remember { mutableStateOf(false) }
  var showFsrsDialog by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
  var showCreateFolderDialog by remember { mutableStateOf(false) }
  var showSettingsDialog by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
  var showFileSync by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
  val syncStatus by com.mynote.app.data.SingleFileSync.status.collectAsStateWithLifecycle()
  if (showFileSync) FileSyncDialog { showFileSync = false }
  var showGoogleDriveSheet by remember { mutableStateOf(false) }
  var showStudyDashboard by remember { mutableStateOf(false) }
  var showBundleBuilder by remember { mutableStateOf(false) }
  var showSortMenu by remember { mutableStateOf(false) }
  var dismissBackupBanner by remember { mutableStateOf(false) }
  var editTagsTarget by remember { mutableStateOf<NotebookMeta?>(null) }
  var coverTarget by remember { mutableStateOf<NotebookMeta?>(null) }
  var renameTarget by remember { mutableStateOf<NotebookMeta?>(null) }
  var renameFolderTarget by remember { mutableStateOf<NotebookFolder?>(null) }
  var deleteFolderTarget by remember { mutableStateOf<NotebookFolder?>(null) }
  var pendingFolderUnlock by remember { mutableStateOf<NotebookFolder?>(null) }
  var singleMoveNotebookTarget by remember { mutableStateOf<NotebookMeta?>(null) }
  var showBatchMoveDialog by remember { mutableStateOf(false) }
  var showBatchTagDialog by remember { mutableStateOf(false) }
  var pendingPinAction by remember { mutableStateOf<PendingPinAction?>(null) }
  var pendingPermanentDeleteTarget by remember { mutableStateOf<NotebookMeta?>(null) }
  var showEmptyTrashConfirm by remember { mutableStateOf(false) }
  var pendingCameraUri by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf<Uri?>(null) }
  var reviewUri by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf<Uri?>(null) }
  var importKind by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(ImportKind.PDF) }
  fun previewImport(uri: Uri, kind: ImportKind) { reviewUri = uri; importKind = kind }

  LaunchedEffect(startFsrsOnLaunch) {
    if (startFsrsOnLaunch) {
      viewModel.refreshStatsAndFonts()
      showFsrsDialog = true
      onConsumeFsrsLaunch()
    }
  }

  val pdfPickerLauncher = rememberLauncherForActivityResult(
    ActivityResultContracts.OpenDocument(),
  ) { uri ->
    if (uri != null) {
      previewImport(uri, ImportKind.PDF)
    }
  }

  val multiPdfPickerLauncher = rememberLauncherForActivityResult(
    ActivityResultContracts.OpenMultipleDocuments(),
  ) { uris ->
    if (uris.isNotEmpty()) {
      viewModel.importMultiplePdfNotebooks(context, uris)
    }
  }

  val safSyncFolderLauncher = rememberLauncherForActivityResult(
    ActivityResultContracts.OpenDocumentTree(),
  ) { uri ->
    if (uri != null) viewModel.setSafSyncTreeUri(context, uri)
  }

  val packExportLauncher = rememberLauncherForActivityResult(
    ActivityResultContracts.CreateDocument("application/zip"),
  ) { uri ->
    if (uri != null) {
      context.contentResolver.openOutputStream(uri)?.let { out -> viewModel.exportMyNotePack(out) }
    }
  }

  val packImportLauncher = rememberLauncherForActivityResult(
    ActivityResultContracts.OpenDocument(),
  ) { uri ->
    if (uri != null) viewModel.importMyNotePack(context, uri)
  }

  val cameraCaptureLauncher = rememberLauncherForActivityResult(
    ActivityResultContracts.TakePicture(),
  ) { ok ->
    val uri = pendingCameraUri
    pendingCameraUri = null
    if (ok && uri != null) {
      previewImport(uri, ImportKind.PHOTO)
    }
  }

  var replaceIndex by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf<Int?>(null) }
  val scanScope = rememberCoroutineScope()
  var replacing by remember { mutableStateOf(false) }
  var scanNotice by remember { mutableStateOf<String?>(null) }
  val scannerLauncher = rememberLauncherForActivityResult(
    ActivityResultContracts.StartIntentSenderForResult(),
  ) { result ->
    if (result.resultCode == Activity.RESULT_OK) {
      val scanResult = GmsDocumentScanningResult.fromActivityResultIntent(result.data)
      val pdfUri = scanResult?.pdf?.uri
      val old = reviewUri
      val at = replaceIndex
      replaceIndex = null
      if (at != null && old != null && importKind == ImportKind.SCAN) {
        if (pdfUri == null) scanNotice = "読み取れませんでした。元のページを残しました。"
        else scanScope.launch {
          replacing = true
          try {
            reviewUri = replaceScan(context, old, pdfUri, at)
            scanNotice = "${at + 1}ページ目を入れ替えました"
          } catch (e: kotlinx.coroutines.CancellationException) { throw e }
          catch (_: Exception) { scanNotice = "入れ替えられませんでした。元のページを残しました。" }
          catch (_: OutOfMemoryError) { scanNotice = "メモリが不足しています。元のページを残しました。" }
          finally { replacing = false }
        }
      } else if (pdfUri != null) {
        scanNotice = null
        previewImport(pdfUri, ImportKind.SCAN)
      } else {
        val imgUri = scanResult?.pages?.firstOrNull()?.imageUri
        if (imgUri != null) {
          viewModel.importImageAsNotebook(context, imgUri, onOpenNotebook)
        }
      }
    }
  }

  lateinit var launchDriveConsent: (android.app.PendingIntent) -> Unit
  val driveConsentLauncher = rememberLauncherForActivityResult(
    ActivityResultContracts.StartIntentSenderForResult(),
  ) { result ->
    viewModel.onDriveConsentResult(context, result.data) { pending -> launchDriveConsent(pending) }
  }
  launchDriveConsent = { pending ->
    driveConsentLauncher.launch(IntentSenderRequest.Builder(pending).build())
  }

  val safTreeBackupLauncher = rememberLauncherForActivityResult(
    ActivityResultContracts.OpenDocumentTree(),
  ) { uri ->
    if (uri != null) {
      viewModel.configureAutoBackupFolder(context, uri)
    }
  }

  val customFontPickerLauncher = rememberLauncherForActivityResult(
    ActivityResultContracts.OpenDocument(),
  ) { uri ->
    if (uri != null) {
      viewModel.importCustomFont(context, uri)
    }
  }

  val backupImportLauncher = rememberLauncherForActivityResult(
    ActivityResultContracts.OpenDocument(),
  ) { uri ->
    if (uri != null) {
      viewModel.importBackupZip(context, uri)
    }
  }

  val officeEpubPickerLauncher = rememberLauncherForActivityResult(
    ActivityResultContracts.OpenDocument(),
  ) { uri ->
    if (uri != null) previewImport(uri, ImportKind.OFFICE)
  }

  val markdownPickerLauncher = rememberLauncherForActivityResult(
    ActivityResultContracts.OpenDocument(),
  ) { uri ->
    if (uri != null) previewImport(uri, ImportKind.MARKDOWN)
  }

  val wearAudioPickerLauncher = rememberLauncherForActivityResult(
    ActivityResultContracts.OpenDocument(),
  ) { uri ->
    if (uri != null) viewModel.importWearVoiceAudioFile(context, uri)
  }

  val emlPickerLauncher = rememberLauncherForActivityResult(
    ActivityResultContracts.OpenDocument(),
  ) { uri ->
    if (uri != null) viewModel.importEmlUri(context, uri, onOpenNotebook)
  }

  val allBundleSaveLauncher = rememberLauncherForActivityResult(
    ActivityResultContracts.CreateDocument("application/zip"),
  ) { uri ->
    if (uri != null) {
      val out = context.contentResolver.openOutputStream(uri)
      if (out != null) {
        viewModel.exportAllBackups(out)
      } else {
        viewModel.reportStatus("出力先を開けませんでした")
      }
    }
  }

  val bulkPdfExportLauncher = rememberLauncherForActivityResult(
    ActivityResultContracts.CreateDocument("application/zip"),
  ) { uri ->
    if (uri != null) {
      val out = context.contentResolver.openOutputStream(uri)
      if (out != null) {
        viewModel.bulkExportSelectedPdfsToZip(context, out)
      } else {
        viewModel.reportStatus("出力先を開けませんでした")
      }
    }
  }

  fun launchDocumentScanner(index: Int? = null) {
    replaceIndex = index
    scanNotice = null
    val activity = context as? Activity
    if (activity == null) {
      viewModel.reportStatus("スキャナを起動できませんでした")
      return
    }
    val options = GmsDocumentScannerOptions.Builder()
      .setGalleryImportAllowed(true)
      .setPageLimit(if (index == null) 12 else 1)
      .setResultFormats(
        GmsDocumentScannerOptions.RESULT_FORMAT_PDF,
        GmsDocumentScannerOptions.RESULT_FORMAT_JPEG,
      )
      .setScannerMode(GmsDocumentScannerOptions.SCANNER_MODE_FULL)
      .build()
    GmsDocumentScanning.getClient(options)
      .getStartScanIntent(activity)
      .addOnSuccessListener { sender ->
        scannerLauncher.launch(IntentSenderRequest.Builder(sender).build())
      }
      .addOnFailureListener { e ->
        viewModel.reportStatus("スキャナ起動エラー: ${e.message ?: "Google Play Services を確認してください"}")
      }
  }

  fun launchCameraCapture() {
    val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
    val photoFile = File(exportDir, "cam_${System.currentTimeMillis()}.jpg")
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", photoFile)
    pendingCameraUri = uri
    cameraCaptureLauncher.launch(uri)
  }

  LaunchedEffect(uiState.undoTrashIds) {
    val ids = uiState.undoTrashIds
    if (ids.isEmpty()) return@LaunchedEffect
    val result = snackbarHostState.showSnackbar(
      message = "${ids.size}冊をゴミ箱に移動しました",
      actionLabel = "元に戻す",
      duration = androidx.compose.material3.SnackbarDuration.Long,
    )
    viewModel.finishTrashNotice(ids, result == androidx.compose.material3.SnackbarResult.ActionPerformed)
  }

  LaunchedEffect(uiState.statusMessage) {
    val msg = uiState.statusMessage ?: return@LaunchedEffect
    snackbarHostState.showSnackbar(msg)
    viewModel.clearStatusMessage()
  }

  val folderMap = remember(uiState.folders) {
    uiState.folders.associateBy { it.id }
  }
  val activeFolder = uiState.selectedFolderId?.let { folderMap[it] }
  val firstVisit = uiState.selectedFolderId == null && uiState.allActiveNotebooks.singleOrNull()?.let {
    !it.isLocked && it.title.startsWith("Quick Start Guide") && "サンプル" in it.tags
  } == true

  var tab by viewModel.shelfTab
  var focusSearch by remember { mutableStateOf(false) }
  val searchFocus = remember { androidx.compose.ui.focus.FocusRequester() }
  val library = tab == ShelfTab.LIBRARY
  var trashInfo by remember { mutableStateOf<NotebookMeta?>(null) }
  var reviewSelection by remember { mutableStateOf<(() -> Unit)?>(null) }
  val libraryGrid = androidx.compose.foundation.lazy.grid.rememberLazyGridState()
  val filteredGrid = androidx.compose.foundation.lazy.grid.rememberLazyGridState()
  val hiddenCount = remember(uiState.selectedNotebookIds, uiState.notebooks) {
    if (uiState.selectedNotebookIds.isEmpty()) 0 else
      uiState.selectedNotebookIds.size - uiState.notebooks.count { it.id in uiState.selectedNotebookIds }
  }
  fun reviewOrRun(action: () -> Unit) {
    if (hiddenCount > 0) reviewSelection = action else action()
  }
  fun recent() = viewModel.recentOrder(history(context).all.mapValues { it.value as? Long ?: 0L })
  fun navigate(next: ShelfTab, resume: Boolean = true) {
    focusSearch = false
    if (tab != next && tab == ShelfTab.LIBRARY) viewModel.leaveLibrary()
    if (tab != next && next == ShelfTab.LIBRARY) viewModel.enterLibrary(resume)
    if (next == ShelfTab.STUDY) viewModel.refreshStatsAndFonts()
    tab = next
  }
  BackHandler(enabled = tab != ShelfTab.HOME) { navigate(ShelfTab.HOME) }
  BackHandler(enabled = library && uiState.isHierarchyMode && activeFolder != null) {
    viewModel.selectFolder(activeFolder?.parentId)
  }

  BackHandler(enabled = library && !uiState.isHierarchyMode) { viewModel.resetShelfFilters() }
  BackHandler(enabled = uiState.isSelectionMode) { viewModel.clearSelection() }

  Scaffold(
    modifier = modifier.fillMaxSize(),
    snackbarHost = { SnackbarHost(snackbarHostState) },
    floatingActionButtonPosition = androidx.compose.material3.FabPosition.End,
    floatingActionButton = {
      if (!uiState.isSelectionMode && (!library || uiState.filter != NotebookFilter.TRASH) &&
        !uiState.isLoading && !uiState.shelfLoadFailed) {
        CreateNoteButton { showQuickCreateSheet = true }
      }
    },
    topBar = {
      TopAppBar(
        title = {
          if (!library) {
            Text(if (tab == ShelfTab.HOME) "MyNote" else "今日の学習", fontWeight = FontWeight.Bold)
          } else if (uiState.isSelectionMode) {
            Text("${uiState.selectedNotebookIds.size}件を選択中", style = MaterialTheme.typography.titleMedium)
          } else {
            OutlinedTextField(
              value = uiState.searchQuery,
              onValueChange = viewModel::onSearchQueryChange,
              leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
              trailingIcon = {
                if (uiState.searchQuery.isNotEmpty()) {
                  IconButton(onClick = { viewModel.onSearchQueryChange("") }) {
                    Icon(Icons.Default.Close, contentDescription = "クリア")
                  }
                }
              },
              placeholder = { Text("ノートを検索") },
              singleLine = true,
              shape = RoundedCornerShape(16.dp),
              modifier = Modifier.fillMaxWidth().focusRequester(searchFocus),
            )
            LaunchedEffect(focusSearch) {
              if (focusSearch) { searchFocus.requestFocus(); focusSearch = false }
            }
          }
        },
        actions = {
          if (!library && syncStatus.name.isNotBlank()) {
            IconButton({ showFileSync = true }) {
              if (syncStatus.busy) CircularProgressIndicator(Modifier.size(20.dp))
              else Icon(if (!syncStatus.failed && syncStatus.last != 0L &&
                  (syncStatus.message.startsWith("同期完了") || syncStatus.message == "変更はありません")) Icons.Default.CloudDone
                else Icons.Default.CloudSync, "1ファイル同期　" + syncStatus.message,
                tint = if (syncStatus.failed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary)
            }
          }
          if (!library) {
            IconButton(onClick = { navigate(ShelfTab.LIBRARY, false); focusSearch = true }) { Icon(Icons.Default.Search, "検索") }
            IconButton(onClick = { showSettingsDialog = true }) { Icon(Icons.Default.Settings, "設定") }
          }
          if (uiState.isSelectionMode) {
            TextButton(onClick = viewModel::clearSelection) { Text("終了") }
          }
          if (library && !uiState.isSelectionMode) IconButton({ showSettingsDialog = true }) { Icon(Icons.Default.Settings,"設定") }
          if (library) Box {
            IconButton(onClick = { showHomeMenu = true }) {
              Icon(Icons.Default.MoreVert, contentDescription = "表示・学習・設定")
            }
            DropdownMenu(expanded = showHomeMenu, onDismissRequest = { showHomeMenu = false }) {
              @Composable
              fun action(label: String, icon: androidx.compose.ui.graphics.vector.ImageVector, run: () -> Unit) {
                DropdownMenuItem(
                  text = { Text(label) },
                  leadingIcon = { Icon(icon, contentDescription = null) },
                  onClick = { showHomeMenu = false; run() },
                )
              }
              if (uiState.filter != NotebookFilter.TRASH) {
                action("並び替え　" + if (uiState.recent != null) "最近開いた順" else uiState.sortOrder.displayName, Icons.AutoMirrored.Filled.Sort) { showSortMenu = true }
                action("ホームの表示・フォルダの順序", Icons.Default.GridView) { arrange = true }
                action(
                  if (uiState.isListView || uiState.settings.compactHomeListMode) "グリッド表示" else "リスト表示",
                  if (uiState.isListView || uiState.settings.compactHomeListMode) Icons.Default.GridView else Icons.AutoMirrored.Filled.ViewList,
                ) {
                  if (uiState.settings.compactHomeListMode) viewModel.toggleCompactHomeListMode()
                  if (uiState.isListView || !uiState.settings.compactHomeListMode) viewModel.toggleListView()
                }
                action(if (uiState.isSelectionMode) "選択を終了" else "複数選択・整理", Icons.Default.Checklist) {
                  viewModel.toggleSelectionMode()
                }
              }
              androidx.compose.material3.HorizontalDivider()
              action("設定", Icons.Default.Settings) { showSettingsDialog = true }
              action("1ファイル同期", Icons.Default.CloudSync) { showFileSync = true }
              action("Google Drive 連携", Icons.Default.CloudSync) { showGoogleDriveSheet = true }
              androidx.compose.material3.HorizontalDivider()
              action("まとめノートを作る", Icons.AutoMirrored.Filled.LibraryBooks) { showBundleBuilder = true }
              action("学習統計", Icons.Default.Analytics) {
                viewModel.refreshStatsAndFonts()
                showStudyDashboard = true
              }
              action("全ノート横断AI", Icons.Default.AutoAwesome) { showCrossAiDialog = true }
              action("無料素材ギャラリー", Icons.Default.Palette) { showAssetGallery = true }
            }
            DropdownMenu(expanded = showSortMenu, onDismissRequest = { showSortMenu = false }) {
              DropdownMenuItem(enabled = uiState.recent == null, text = { Text(if (uiState.recent != null) "最近順では固定なし" else (if (uiState.pinFirst) "✓ " else "") + "お気に入りを先頭に固定") },
                onClick = { viewModel.togglePinFirst(); showSortMenu = false })
              DropdownMenuItem(text = { Text(if (uiState.recent != null) "✓ 最近開いた順" else "最近開いた順") },
                onClick = { recent(); showSortMenu = false })
              NotebookSortOrder.entries.forEach { order ->
                DropdownMenuItem(
                  text = { Text(if (uiState.sortOrder == order && uiState.recent == null) "✓ " + order.displayName else order.displayName) },
                  onClick = { showSortMenu = false; viewModel.setSortOrder(order) },
                )
              }
            }
          }
        },
      )
    },
    bottomBar = {
      if (!uiState.isSelectionMode) ShelfNavigation(tab, uiState.dueFsrsTapes.size) { navigate(it) }
    },
  ) { innerPadding ->
    Box(
      modifier = Modifier
        .fillMaxSize()
        .padding(innerPadding)
        .workspaceEntrance(tab, uiState.settings.einkModeEnabled),
    ) {
      if (tab == ShelfTab.STUDY) {
        StudyDashboardSheet(stats = uiState.studyStats, notebookCount = uiState.allActiveNotebooks.size,
          dueCount = uiState.dueFsrsTapes.size, embedded = true, onDismiss = {},
          onCreate = { showQuickCreateSheet = true }, onReview = { showFsrsDialog = true }, onBundle = { showBundleBuilder = true })
      } else Column(
        modifier = Modifier
          .fillMaxSize()
          .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        if (library) Row(
          modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          FilterChip(
            selected = uiState.isHierarchyMode, onClick = viewModel::resetShelfFilters,
            label = { Text("すべて") },
          )
          Box {
            val specific = uiState.filter != NotebookFilter.ALL && uiState.filter != NotebookFilter.PINNED
            FilterChip(selected = specific, onClick = { showFilters = true },
              label = { Text(if (specific) "${uiState.filter.label} ▾" else "絞り込み ▾") })
            DropdownMenu(expanded = showFilters, onDismissRequest = { showFilters = false }) {
              NotebookFilter.entries.forEach { filter ->
                DropdownMenuItem(text = { Text(if (filter == uiState.filter && (filter != NotebookFilter.ALL || uiState.isHierarchyMode)) "✓ ${filter.label}" else filter.label) },
                  onClick = { showFilters = false; viewModel.onFilterSelected(filter) })
              }
            }
          }
          if (uiState.filter != NotebookFilter.TRASH) {
            FilterChip(selected = uiState.filter == NotebookFilter.PINNED,
              onClick = { viewModel.onFilterSelected(if (uiState.filter == NotebookFilter.PINNED) NotebookFilter.ALL else NotebookFilter.PINNED) },
              label = { Text("お気に入り") })
            if (uiState.filter != NotebookFilter.TRASH) TextButton({ showSortMenu = true }) { Text((if (uiState.recent != null) "最近開いた順" else uiState.sortOrder.displayName) + " ▾") }
          }
          if (uiState.allTags.isNotEmpty() && uiState.filter != NotebookFilter.TRASH) {
            Box {
              FilterChip(
                selected = uiState.selectedTag != null,
                onClick = { showTags = true },
                label = { Text(uiState.selectedTag?.let { "#$it" } ?: "タグ ▾", maxLines = 1,
                  overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 128.dp)) },
              )
              DropdownMenu(expanded = showTags, onDismissRequest = { showTags = false }) {
                uiState.selectedTag?.let { tag ->
                  DropdownMenuItem(text = { Text("タグを解除") }, onClick = { showTags = false; viewModel.selectTag(tag) })
                }
                uiState.allTags.forEach { tag ->
                  DropdownMenuItem(text = { Text("#$tag") }, onClick = { showTags = false; viewModel.selectTag(tag) })
                }
              }
            }
          }

          if (uiState.filter == NotebookFilter.TRASH && uiState.notebooks.isNotEmpty() && uiState.searchQuery.isBlank() && uiState.selectedTag == null) {
            TextButton(onClick = { showEmptyTrashConfirm = true }) {
              Text("ゴミ箱を空にする", color = MaterialTheme.colorScheme.error)
            }
          }
        }

        if (library && !uiState.isHierarchyMode) {
          Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), verticalAlignment = Alignment.CenterVertically) {
            if (activeFolder != null && uiState.filter != NotebookFilter.TRASH) {
              TextButton(onClick = viewModel::toggleScope) {
                Text(if (uiState.folderOnly) "このフォルダ ▾" else "全ノート ▾")
              }
            }
            Text((if (uiState.recent != null) "最近開いた順　" else uiState.sortOrder.displayName + (if (uiState.pinFirst) "・お気に入り優先　" else "　")) + "${uiState.notebooks.size}件" +
              if (uiState.searching) "　本文を検索中…" else "", style = MaterialTheme.typography.labelMedium)
            TextButton(onClick = viewModel::resetShelfFilters) { Text("条件を解除") }
          }
        }
        uiState.pdfProgress?.let { progress ->
          Text(progress, style = MaterialTheme.typography.bodyMedium)
          androidx.compose.material3.LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }
        DriveHomeShelfContent(
          modifier = Modifier.weight(1f),
          retainedGrid = if (uiState.isHierarchyMode) libraryGrid else filteredGrid,
          visibleFolders = uiState.visibleFolders,
          allFolders = uiState.folders,
          notebooks = uiState.notebooks,
          folderNotebookCounts = uiState.folderNotebookCounts,
          folderSubfolderCounts = uiState.folderSubfolderCounts,
          selectedFolderId = uiState.selectedFolderId,
          isHierarchyMode = uiState.isHierarchyMode,
          isListView = uiState.isListView,
          compactHomeListMode = uiState.settings.compactHomeListMode,
          isTrash = uiState.filter == NotebookFilter.TRASH,
          isLoading = uiState.isLoading,
          loadFailed = uiState.shelfLoadFailed,
          onRetry = viewModel::reloadShelf,
          searching = uiState.searching,
          filtered = uiState.recent != null || uiState.searchQuery.isNotBlank() || uiState.selectedTag != null ||
            uiState.filter !in listOf(NotebookFilter.ALL, NotebookFilter.TRASH),
          onResetFilters = viewModel::resetShelfFilters,
          homeNotes = if (library) null else uiState.allActiveNotebooks,
          onLibrary = { navigate(ShelfTab.LIBRARY, false); recent() },
          onFavorites = { navigate(ShelfTab.LIBRARY, false); viewModel.onFilterSelected(NotebookFilter.PINNED) },
          sections = shelfOrder.filterNot { it in hiddenShelves },
          notices = if (uiState.isHierarchyMode && !uiState.isSelectionMode &&
            (firstVisit || uiState.dueFsrsTapes.isNotEmpty() || (uiState.showBackupWarningBanner && !dismissBackupBanner))) {
            {
              if (firstVisit && !library) {
                Surface(shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.primaryContainer) {
                  Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("最初の1ページ", style = MaterialTheme.typography.titleMedium)
                    Text("右下の＋で方眼ノートやPDFを開けます。",
                      style = MaterialTheme.typography.bodyMedium)
                    if (uiState.settings.stylusOnlyDrawing) Text("指で書くときは、編集画面の「機能と設定」→「ペンと指」で指の動作を描画にします。",
                      style = MaterialTheme.typography.bodySmall)
                  }
                }
              }
              if (!library && uiState.dueFsrsTapes.isNotEmpty() && uiState.filter != NotebookFilter.TRASH) {
                Surface(
                  shape = RoundedCornerShape(12.dp),
                  color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f),
                  modifier = Modifier
                    .fillMaxWidth()
                    .clickable { showFsrsDialog = true },
                ) {
                  Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                  ) {
                    Icon(
                      Icons.Default.School,
                      contentDescription = null,
                      tint = MaterialTheme.colorScheme.onPrimaryContainer,
                      modifier = Modifier.size(18.dp),
                    )
                    Text(
                      text = "今日の復習　${uiState.dueFsrsTapes.size}件",
                      style = MaterialTheme.typography.labelLarge,
                      color = MaterialTheme.colorScheme.onPrimaryContainer,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                      modifier = Modifier.weight(1f),
                    )
                    Text(
                      text = "復習する",
                      style = MaterialTheme.typography.labelMedium,
                      fontWeight = FontWeight.Bold,
                      color = MaterialTheme.colorScheme.primary,
                    )
                  }
                }
              }

              if (uiState.showBackupWarningBanner && !dismissBackupBanner && uiState.filter != NotebookFilter.TRASH) {
                Surface(
                  shape = RoundedCornerShape(12.dp),
                  color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.7f),
                  modifier = Modifier.fillMaxWidth(),
                ) {
                  Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                  ) {
                    Icon(Icons.Default.Warning, contentDescription = null, modifier = Modifier.size(18.dp))
                    Text(
                      text = if (uiState.settings.lastBackupAtMs == 0L) "まだバックアップがありません" else "前回のバックアップから14日以上",
                      style = MaterialTheme.typography.labelMedium,
                      modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = { showGoogleDriveSheet = true }) { Text("今すぐ保護") }
                    IconButton(onClick = { dismissBackupBanner = true }, modifier = Modifier.size(48.dp)) {
                      Icon(Icons.Default.Close, contentDescription = "閉じる", modifier = Modifier.size(16.dp))
                    }
                  }
                }
              }
            }
          } else null,
          isSelectionMode = uiState.isSelectionMode,
          selectedNotebookIds = uiState.selectedNotebookIds,
          resolveCoverFile = { meta -> meta.coverImageFileName?.let { repository.getMediaFile(meta.id, it) } },
          onLoadFirstPagePreview = { m -> viewModel.loadFirstPagePreviewBitmap(m) },
          onSelectFolder = viewModel::selectFolder,
          onOpenFolder = { folder ->
            if (folder.isLocked &&
              (uiState.settings.pinHashSha256 != null || com.mynote.app.data.BiometricUnlockHelper.canAuthenticate(context))
            ) {
              pendingFolderUnlock = folder
            } else {
              viewModel.selectFolder(folder.id)
            }
          },
          onCreateFolder = { showCreateFolderDialog = true },
          onRenameFolder = { renameFolderTarget = it },
          onDeleteFolder = { deleteFolderTarget = it },
          onToggleFolderLock = viewModel::toggleFolderLock,
          onMoveFolderOrder = viewModel::moveFolderOrder,
          onArrangeFolders = { arrange = true },
          onReorderFolders = viewModel::reorderFolders,
          onOpenNotebookClick = { meta ->
            if (uiState.filter == NotebookFilter.TRASH) trashInfo = meta
            else {
              if (uiState.isSelectionMode) {
                viewModel.toggleNotebookSelection(meta.id)
              } else if (meta.isLocked &&
                (uiState.settings.pinHashSha256 != null || com.mynote.app.data.BiometricUnlockHelper.canAuthenticate(context))
              ) {
                pendingPinAction = PendingPinAction.Open(meta)
              } else {
                onOpenNotebook(meta.id)
              }
            }
          },
          onNotebookLongClick = { meta ->
            if (uiState.filter != NotebookFilter.TRASH) {
              viewModel.startSelectionWith(meta.id)
            }
          },
          onTogglePin = { meta ->
            favoriteUndo?.cancel()
            viewModel.togglePin(meta.id)
            if (meta.isPinned) favoriteUndo = favoriteScope.launch {
              val result = snackbarHostState.showSnackbar("お気に入りから外しました", actionLabel = "元に戻す",
                duration = androidx.compose.material3.SnackbarDuration.Short)
              if (result == androidx.compose.material3.SnackbarResult.ActionPerformed &&
                viewModel.uiState.value.allActiveNotebooks.any { it.id == meta.id && !it.isPinned }) {
                viewModel.togglePin(meta.id)
              }
            }
          },
          onToggleLock = { meta ->
            when {
              meta.isLocked && uiState.settings.pinHashSha256 != null -> {
                pendingPinAction = PendingPinAction.Unlock(meta)
              }
              !meta.isLocked && uiState.settings.pinHashSha256 == null -> {
                viewModel.reportStatus("右上のメニュー → 設定で4桁以上のPINを設定してください")
              }
              else -> {
                viewModel.toggleLock(meta.id)
              }
            }
          },
          onMoveToFolder = { singleMoveNotebookTarget = it },
          onChangeCover = { coverTarget = it },
          onEditTags = { editTagsTarget = it },
          onShareToDrive = { meta -> viewModel.shareSingleNotebookToDrive(context, meta) },
          onRenameNotebook = { renameTarget = it },
          onMoveToTrash = { meta ->
            if (meta.isLocked && uiState.settings.pinHashSha256 != null) {
              pendingPinAction = PendingPinAction.MoveToTrash(meta)
            } else {
              viewModel.moveToTrash(meta.id)
            }
          },
          onRestoreNotebook = { meta -> viewModel.restoreFromTrash(meta.id) },
          onDeleteNotebookPermanently = { pendingPermanentDeleteTarget = it },
          onDuplicateNotebook = { meta, strip -> viewModel.duplicateNotebook(meta, stripInternalLinks = strip) },
          onQuickCreatePaged = { viewModel.quickWrite(onOpenNotebook) },
          onQuickCreateInfinite = {
            viewModel.createNotebook(
              title = "無限マインドマップ",
              mode = NotebookMode.INFINITE,
              template = PaperTemplate.DOT,
              coverColorHex = COVER_COLOR_PRESETS[1],
              onCreated = onOpenNotebook,
            )
          },
          onImportPdf = { pdfPickerLauncher.launch(arrayOf("application/pdf")) },
        )
      }

      // Multi-select Folder Grouping Action Dock
      if (uiState.isSelectionMode) {
        Surface(
          modifier = Modifier
            .align(Alignment.BottomCenter)
            .padding(16.dp)
            .fillMaxWidth(),
          shape = RoundedCornerShape(20.dp),
          color = MaterialTheme.colorScheme.primaryContainer,
          tonalElevation = 8.dp,
          shadowElevation = 8.dp,
        ) {
          Row(
            modifier = Modifier
              .horizontalScroll(rememberScrollState())
              .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            Text(
              text = "${uiState.selectedNotebookIds.size}件" + if (hiddenCount > 0) "（表示外 $hiddenCount 件）" else "",
              modifier = Modifier.clickable { reviewSelection = {} },
              style = MaterialTheme.typography.titleSmall,
              fontWeight = FontWeight.Bold,
            )
            Button(
              enabled = uiState.selectedNotebookIds.isNotEmpty(),
              onClick = { reviewOrRun { showBatchMoveDialog = true } },
            ) {
              Icon(Icons.AutoMirrored.Filled.DriveFileMove, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(Modifier.width(4.dp))
              Text("フォルダ")
            }
            OutlinedButton(
              enabled = uiState.selectedNotebookIds.isNotEmpty(),
              onClick = { reviewOrRun { showBatchTagDialog = true } },
            ) {
              Icon(Icons.AutoMirrored.Filled.Label, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(Modifier.width(4.dp))
              Text("タグ")
            }
            OutlinedButton(
              enabled = uiState.selectedNotebookIds.isNotEmpty(),
              onClick = { reviewOrRun { bulkPdfExportLauncher.launch("mynote_selected_pdfs.zip") } },
            ) {
              Text("PDF書出")
            }
            OutlinedButton(
              enabled = uiState.selectedNotebookIds.isNotEmpty(),
              onClick = { reviewOrRun(viewModel::bulkMoveSelectedToTrash) },
            ) {
              Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(Modifier.width(4.dp))
              Text("ゴミ箱")
            }
            TextButton(onClick = viewModel::clearSelection) {
              Text("完了")
            }
          }
        }
      }
    }
  }

  reviewSelection?.let { proceed ->
    val shown = uiState.notebooks.mapTo(hashSetOf()) { it.id }
    val selected = uiState.allActiveNotebooks.filter { it.id in uiState.selectedNotebookIds }
    AlertDialog(onDismissRequest = { reviewSelection = null },
      title = { Text("選択中 ${selected.size}件　表示外 $hiddenCount 件") },
      text = { Column(Modifier.verticalScroll(rememberScrollState())) {
        selected.forEach { Text((if (it.id in shown) "" else "表示外 • ") + it.title, Modifier.padding(vertical = 4.dp)) }
      } },
      confirmButton = { TextButton({ reviewSelection = null; proceed() }) { Text("全件で続ける") } },
      dismissButton = { Row {
        if (hiddenCount > 0) TextButton({
          viewModel.keepSelected(shown)
          reviewSelection = null
        }) { Text("表示中だけ残す") }
        TextButton({ reviewSelection = null }) { Text("戻る") }
      } })
  }
  trashInfo?.let { meta ->
    val folder = meta.folderId?.let { folderMap[it]?.name } ?: "マイノート"
    AlertDialog(onDismissRequest = { trashInfo = null }, title = { Text(meta.title) },
      text = { Text("復元先　$folder") },
      confirmButton = { TextButton({ viewModel.restoreFromTrash(meta.id); trashInfo = null }) { Text("復元") } },
      dismissButton = { TextButton({ trashInfo = null }) { Text("閉じる") } })
  }

  if (showBatchTagDialog) {
    var batchTagInput by remember { mutableStateOf("") }
    AlertDialog(
      onDismissRequest = { showBatchTagDialog = false },
      title = { Text("${uiState.selectedNotebookIds.size}件に一括タグ付け") },
      text = {
        OutlinedTextField(
          value = batchTagInput,
          onValueChange = { batchTagInput = it },
          label = { Text("タグ（カンマ区切り）") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
      },
      confirmButton = {
        TextButton(onClick = {
          showBatchTagDialog = false
          viewModel.bulkAddTagToSelected(batchTagInput)
        }) { Text("追加") }
      },
      dismissButton = {
        TextButton(onClick = { showBatchTagDialog = false }) { Text("キャンセル") }
      },
    )
  }

  if (showCreateDialog) {
    CreateNotebookDialog(
      hasApiKey = uiState.settings.geminiApiKey.isNotBlank(),
      isGeneratingCover = uiState.isGeneratingCover,
      onGenerateAiCover = viewModel::generateAiCoverPreview,
      onDismiss = { showCreateDialog = false },
      onCreate = { req ->
        showCreateDialog = false
        viewModel.createNotebook(
          title = req.title,
          mode = req.mode,
          template = req.template,
          coverColorHex = req.coverColorHex,
          paperSize = req.paperSize,
          paperOrientation = req.paperOrientation,
          paperBackgroundColorHex = req.paperBackgroundColorHex,
          paperTexture = req.paperTexture,
          coverStyle = req.coverStyle,
          tags = req.tags,
          coverPhotoUri = req.coverPhotoUri,
          aiGeneratedCoverBytes = req.aiGeneratedCoverBytes,
          context = context,
          onCreated = onOpenNotebook,
        )
      },
    )
  }

  val destination = remember(uiState.selectedFolderId, uiState.folders) {
    (listOf("マイノート") + buildFolderBreadcrumb(uiState.selectedFolderId, uiState.folders).map { it.name }).joinToString(" › ")
  }
  reviewUri?.let { uri ->
    ImportReview(uri, importKind, destination, { reviewUri = null }, {
      reviewUri = null
      if (importKind == ImportKind.PHOTO) launchCameraCapture() else launchDocumentScanner()
    }, rescan = { launchDocumentScanner(it) }, scanner = { reviewUri = null; launchDocumentScanner() }, busy = replacing, notice = if (importKind == ImportKind.SCAN) scanNotice else null) { highContrast ->
      reviewUri = null
      when (importKind) {
        ImportKind.PDF, ImportKind.SCAN -> viewModel.importPdf(context, uri, onOpenNotebook)
        ImportKind.PHOTO -> viewModel.importImageAsNotebook(context, uri, onOpenNotebook, highContrast)
        ImportKind.OFFICE -> viewModel.importOfficeOrEpub(context, uri, onOpenNotebook)
        ImportKind.MARKDOWN -> viewModel.importMarkdownAsNotebook(context, uri, onOpenNotebook)
      }
    }
  }
  val reports = viewModel.importReport.value
  if (reports.isNotEmpty()) {
    val failures = reports.filterNot { it.third }
    AlertDialog(onDismissRequest = viewModel::dismissReport, title = { Text("PDFの取り込み結果") },
      text = { Column(Modifier.verticalScroll(rememberScrollState())) {
        Text("完了 ${reports.size - failures.size}件　未完了 ${failures.size}件")
        reports.sortedBy { it.third }.forEach { Text((if (it.third) "完了　" else "未完了　") + it.second, Modifier.padding(vertical = 4.dp)) }
      } },
      confirmButton = { TextButton(viewModel::dismissReport) { Text("閉じる") } },
      dismissButton = { if (failures.isNotEmpty()) TextButton({ viewModel.retryPdf(context) }) { Text("失敗した${failures.size}件を再試行") } })
  }

  if (showQuickCreateSheet) {
    QuickCreateTileSheet(
      destination = destination,
      onDismiss = { showQuickCreateSheet = false },
      onQuickCanvas = { viewModel.quickWrite(onOpenNotebook) },
      onQuickDocument = {
        viewModel.createNotebook(
          title = "新規ドキュメント",
          mode = NotebookMode.DOCUMENT,
          template = PaperTemplate.BLANK,
          coverColorHex = COVER_COLOR_PRESETS[3],
          onCreated = onOpenNotebook,
        )
      },
      onQuickText = { showCreateDialog = true },
      onQuickAudio = { viewModel.createAudioNoteAndOpen(onOpenNotebook) },
      onImportPdf = { pdfPickerLauncher.launch(arrayOf("application/pdf")) },
      onDocumentScan = { launchDocumentScanner() },
      onTakePhoto = { launchCameraCapture() },
      onCreateFolder = { navigate(ShelfTab.LIBRARY, false); showCreateFolderDialog = true },
      onImportMultiPdf = { multiPdfPickerLauncher.launch(arrayOf("application/pdf")) },
      onCreateDiary = { showCreateDiaryDialog = true },
      lastSummary = uiState.smartAccessBundle,
      onOpenSmartViews = {
        viewModel.loadSmartAccessBundle()
        showSmartAccessSheet = true
      },
      onImportOfficeEpub = {
        officeEpubPickerLauncher.launch(
          arrayOf(
            "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
            "application/vnd.openxmlformats-officedocument.presentationml.presentation",
            "application/epub+zip",
            "*/*",
          ),
        )
      },
      onImportMarkdown = { markdownPickerLauncher.launch(arrayOf("text/markdown", "text/plain", "*/*")) },
      onOpenWebClipper = { showWebClipperDialog = true },
      onOpenAudioOverview = { showAudioOverviewDialog = true },
      onOpenWearVoiceSync = { showWearVoiceDialog = true },
      onOpenScreenOffOverlay = { showScreenOffOverlayDialog = true },
      onOpenCitationAsk = { showCitationAskDialog = true },
      onOpenEmailToNote = { showEmailToNoteDialog = true },
      onOpenEinkCompanion = { showEinkCompanionDialog = true },
    )
  }

  if (showSmartAccessSheet) {
    SmartAccessSheet(
      bundle = uiState.smartAccessBundle,
      onJumpToPage = { nbId, pageIdx -> onOpenNotebookAtPage(nbId, pageIdx) },
      onDismiss = { showSmartAccessSheet = false },
    )
  }

  if (showCreateDiaryDialog) {
    CreateDigitalDiaryDialog(
      onCreate = { y, m, cnt, weekly, coverHex ->
        showCreateDiaryDialog = false
        viewModel.createDigitalDiary(y, m, cnt, weekly, coverHex, onOpenNotebook)
      },
      onDismiss = { showCreateDiaryDialog = false },
    )
  }

  if (showCloudSyncDialog) {
    CloudAndLocalSyncDialog(
      settings = uiState.settings,
      isWebDavBusy = uiState.isWebDavBusy,
      onLoadSavedPassword = { viewModel.loadSavedWebDavPassword() },
      onPickSafFolder = { safSyncFolderLauncher.launch(null) },
      onRunSafSyncNow = { viewModel.runSafFolderSyncNow(context) },
      onSaveWebDav = viewModel::saveWebDavSettings,
      onTestWebDav = viewModel::testWebDavConnection,
      onRunWebDavBackupNow = viewModel::runWebDavBackupNow,
      onDismiss = { showCloudSyncDialog = false },
    )
  }

  pendingFolderUnlock?.let { lockedFolder ->
    PinUnlockDialog(
      title = "ロックフォルダを開く: ${lockedFolder.name}",
      confirmLabel = "開く",
      onDismiss = { pendingFolderUnlock = null },
      onBiometricSuccess = {
        pendingFolderUnlock = null
        viewModel.selectFolder(lockedFolder.id)
      },
      onVerify = { pin ->
        if (viewModel.verifyPinAsync(pin)) {
          pendingFolderUnlock = null
          viewModel.selectFolder(lockedFolder.id)
          true
        } else {
          false
        }
      },
    )
  }

  if (showAssetGallery) {
    LaunchedEffect(viewModel) { viewModel.loadShelfAssets(fonts = false) }
    AssetGallerySheet(
      fontDir = viewModel.getFontDir(),
      customCsvStamps = uiState.customCsvStamps,
      defaultHandwritingFontFileName = uiState.settings.defaultHandwritingFontFileName,
      onCreateNotebookWithCover = { preset ->
        viewModel.createNotebookFromGalleryCover(preset, onOpenNotebook)
      },
      onCreateNotebookWithPaper = { preset ->
        viewModel.createNotebookFromGalleryPaper(preset, onOpenNotebook)
      },
      onSaveStickerPreset = { preset ->
        viewModel.saveStickerFromGallery(preset)
      },
      onSaveCsvStamp = { stamp ->
        viewModel.saveCsvTableStamp(stamp)
      },
      onSelectDefaultHandwritingFont = { fileName ->
        viewModel.setDefaultHandwritingFont(fileName)
      },
      onDismiss = { showAssetGallery = false },
    )
  }

  if (showCrossAiDialog) {
    CrossNotebookAiSheet(
      isQuerying = uiState.isAskingCrossAi,
      answerText = uiState.crossAiAnswer,
      errorMessage = uiState.crossAiError,
      onAskQuestion = { q -> viewModel.askCrossNotebookAi(q) },
      onDismiss = {
        showCrossAiDialog = false
        viewModel.clearCrossNotebookAi()
      },
    )
  }

  if (showFsrsDialog) {
    FsrsReviewDialog(
      dueTapes = uiState.dueFsrsTapes,
      onGrade = { item, remembered -> viewModel.gradeFsrsTape(item, remembered) },
      onJumpToPage = { notebookId, pageIndex -> onOpenNotebookAtPage(notebookId, pageIndex) },
      onDismiss = { showFsrsDialog = false },
      preview = viewModel::reviewImage,
      onGradeRating = { item, rating -> viewModel.gradeFsrsTapeWithRating(item, rating) },
    )
  }

  if (showWebClipperDialog) {
    WebClipperDialog(
      destination = destination,
      isBusy = uiState.isV35Busy,
      onClipUrl = { url ->
        showWebClipperDialog = false
        viewModel.clipWebUrlAsNotebook(url, onOpenNotebook)
      },
      onDismiss = { showWebClipperDialog = false },
    )
  }

  if (showAudioOverviewDialog) {
    AudioOverviewDialog(
      notebooks = uiState.allActiveNotebooks.filter { it.canShowCover(folderMap) },
      isBusy = uiState.isV35Busy,
      generatedScript = uiState.audioOverviewScript,
      generatedWavFile = uiState.audioOverviewWavFile,
      onGenerateOverview = { ids -> viewModel.generateAudioOverview(context, ids) },
      onDismiss = { showAudioOverviewDialog = false },
    )
  }

  if (showWearVoiceDialog) {
    WearVoiceSyncDialog(
      transferring = viewModel.watchTransfer.value,
      retry = viewModel.watchRetry.value?.let { uri -> { viewModel.importWearVoiceAudioFile(context, uri) } },
      autoSyncEnabled = uiState.settings.wearSyncAutoCreateNotebook,
      onToggleAutoSync = viewModel::toggleWearVoiceAutoSync,
      onImportWatchAudioFile = { wearAudioPickerLauncher.launch(arrayOf("audio/*")) },
      onSimulateQuickVoiceMemo = { title, text ->
        showWearVoiceDialog = false
        viewModel.simulateQuickWearVoiceMemo(context, title, text)
      },
      onDismiss = { showWearVoiceDialog = false },
    )
  }

  if (showScreenOffOverlayDialog) {
    ScreenOffAndOverlayControlDialog(
      hasOverlayPermission = Settings.canDrawOverlays(context),
      initialOpacity = uiState.settings.floatingMemoOpacity,
      onSaveOpacity = viewModel::saveFloatingMiniMemoOpacity,
      onLaunchScreenOffMemo = {
        showScreenOffOverlayDialog = false
        context.startActivity(
          Intent(context, ScreenOffMemoActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
          },
        )
      },
      onRequestOverlayPermission = {
        context.startActivity(
          Intent(
            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
            Uri.parse("package:${context.packageName}"),
          ).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) },
        )
      },
      onStartFloatingMiniMemo = {
        showScreenOffOverlayDialog = false
        context.startService(
          Intent(context, FloatingMiniMemoService::class.java).apply {
            putExtra("opacity", uiState.settings.floatingMemoOpacity)
          },
        )
      },
      onStopFloatingMiniMemo = {
        context.stopService(Intent(context, FloatingMiniMemoService::class.java))
      },
      onDismiss = { showScreenOffOverlayDialog = false },
    )
  }

  if (showCitationAskDialog) {
    AskNotesAndLatexDialog(
      localSearch = viewModel::findForTextTab,
      initialLatex = "",
      isBusy = uiState.isAskingCrossAi,
      citationResult = uiState.citationAnswer,
      onAskCrossNotebooks = viewModel::askCrossNotebooksWithCitations,
      onJumpToCitation = { targetNbId, pageIdx ->
        showCitationAskDialog = false
        onOpenNotebookAtPage(targetNbId, pageIdx)
      },
      onDismiss = { showCitationAskDialog = false },
    )
  }

  if (showEmailToNoteDialog) {
    EmailToNoteDialog(
      config = uiState.settings.emailToNoteConfig,
      isBusy = uiState.isV35Busy,
      onSaveConfig = viewModel::saveEmailToNoteConfig,
      onFetchImapNow = { cfg, pwd ->
        viewModel.fetchEmailsOverImap(context, cfg, pwd) { nbId ->
          showEmailToNoteDialog = false
          onOpenNotebook(nbId)
        }
      },
      onImportEmlFile = {
        emlPickerLauncher.launch(arrayOf("message/rfc822", "text/plain", "*/*"))
      },
      onDismiss = { showEmailToNoteDialog = false },
    )
  }

  if (showEinkCompanionDialog) {
    EinkAndCompanionDialog(
      einkEnabled = uiState.settings.einkModeEnabled,
      isServerRunning = uiState.isCompanionRunning,
      serverUrl = uiState.companionUrl,
      onToggleEinkMode = viewModel::toggleEinkMode,
      onToggleCompanionServer = viewModel::toggleCompanionServer,
      onDismiss = { showEinkCompanionDialog = false },
    )
  }

  if (showStudyDashboard) {
    StudyDashboardSheet(
      stats = uiState.studyStats,
      dueCount = uiState.dueFsrsTapes.size,
      onReview = { showFsrsDialog = true },
      onBundle = { showBundleBuilder = true },
      notebookCount = uiState.allActiveNotebooks.size,
      onDismiss = { showStudyDashboard = false },
    )
  }

  if (showBundleBuilder) {
    StudyBundleBuilderDialog(
      notebooks = uiState.allActiveNotebooks.filter { it.canShowCover(folderMap) },
      loadDocument = viewModel::loadNotebookDocForBundle,
      onDismiss = { showBundleBuilder = false },
      onCreateBundle = { title, selections ->
        showBundleBuilder = false
        viewModel.createCombinedStudyNotebook(title, selections, onOpenNotebook)
      },
    )
  }

  editTagsTarget?.let { target ->
    EditTagsDialog(
      notebookTitle = target.title,
      initialTags = target.tags,
      onDismiss = { editTagsTarget = null },
      onSave = { csv ->
        editTagsTarget = null
        viewModel.updateNotebookTags(target.id, csv)
      },
    )
  }

  if (showCreateFolderDialog) {
    var parent by remember { mutableStateOf(uiState.selectedFolderId) }
    FolderFormDialog(
      parentChoices = listOf(null to "マイノート") + uiState.folders.map { f ->
        f.id to buildFolderBreadcrumb(f.id,uiState.folders).joinToString(" › ") { it.name }
      }, chooseParent = { parent = it },
      title = "新規フォルダ作成",
      parentPath = (listOf("マイノート") + buildFolderBreadcrumb(parent,uiState.folders).map { it.name }).joinToString(" › "),
      initialName = "",
      initialColorHex = COVER_COLOR_PRESETS.first(),
      initialEmoji = "📁",
      showColorPicker = true,
      onDismiss = { showCreateFolderDialog = false },
      onConfirm = { name, color, emoji ->
        showCreateFolderDialog = false
        viewModel.createFolder(name, color, parentId = parent, iconEmoji = emoji)
      },
    )
  }

  renameFolderTarget?.let { folder ->
    FolderFormDialog(
      title = "フォルダを編集",
      initialName = folder.name,
      initialColorHex = folder.colorHex,
      initialEmoji = folder.iconEmoji,
      showColorPicker = true,
      onDismiss = { renameFolderTarget = null },
      onConfirm = { newName, colorHex, emoji ->
        renameFolderTarget = null
        viewModel.updateFolderStyle(folder.id, newName, colorHex, emoji)
      },
    )
  }

  deleteFolderTarget?.let { folder ->
    AlertDialog(
      onDismissRequest = { deleteFolderTarget = null },
      title = { Text("フォルダを削除しますか？") },
      text = { Text("「${folder.name}」フォルダのみ削除されます。中のノートは削除されず「すべて」に残ります。") },
      confirmButton = {
        TextButton(
          onClick = {
            deleteFolderTarget = null
            viewModel.deleteFolder(folder.id)
          },
        ) {
          Text("フォルダを削除", color = MaterialTheme.colorScheme.error)
        }
      },
      dismissButton = {
        TextButton(onClick = { deleteFolderTarget = null }) { Text("キャンセル") }
      },
    )
  }

  singleMoveNotebookTarget?.let { target ->
    MoveToFolderDialog(
      title = "「${target.title}」の移動先",
      folders = uiState.folders,
      currentFolderId = target.folderId,
      onDismiss = { singleMoveNotebookTarget = null },
      onSelectFolder = { folderId ->
        singleMoveNotebookTarget = null
        viewModel.moveNotebookToFolder(target.id, folderId)
      },
      onCreateAndMove = { name, color ->
        singleMoveNotebookTarget = null
        viewModel.startSelectionWith(target.id)
        viewModel.createFolderAndMoveSelected(name, color)
      },
    )
  }

  if (showBatchMoveDialog) {
    MoveToFolderDialog(
      title = "${uiState.selectedNotebookIds.size}件のノートをフォルダへまとめる",
      folders = uiState.folders,
      currentFolderId = null,
      onDismiss = { showBatchMoveDialog = false },
      onSelectFolder = { folderId ->
        showBatchMoveDialog = false
        viewModel.moveSelectedToFolder(folderId)
      },
      onCreateAndMove = { name, color ->
        showBatchMoveDialog = false
        viewModel.createFolderAndMoveSelected(name, color)
      },
    )
  }

  if (showGoogleDriveSheet) {
    GoogleDriveSheet(
      uiState = uiState,
      onDismiss = { showGoogleDriveSheet = false },
      onShareAllToDrive = { viewModel.shareAllBackupsToDrive(context) },
      onSaveBundleSaf = {
        val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.getDefault()).format(Date())
        allBundleSaveLauncher.launch("MyNote_All_$stamp.mynote-bundle.zip")
      },
      onImportFromPicker = {
        backupImportLauncher.launch(arrayOf("application/zip", "application/octet-stream"))
      },
      onImportPdfFromPicker = {
        pdfPickerLauncher.launch(arrayOf("application/pdf"))
      },
      onSetupSafAutoBackup = {
        safTreeBackupLauncher.launch(null)
      },
      onSyncApiNow = { viewModel.syncAllToGoogleDriveApi(context, launchDriveConsent) },
      onRefreshApiFiles = { viewModel.refreshGoogleDriveFiles(context, launchDriveConsent) },
      onRestoreApiFile = { file -> viewModel.restoreFromGoogleDriveApi(context, file, launchDriveConsent) },
      onImportDriveDoc = { file ->
        viewModel.importGoogleDocOrPdfFromDrive(context, file, launchDriveConsent) { importedId ->
          showGoogleDriveSheet = false
          onOpenNotebook(importedId)
        }
      },
      onConnectDrive = { viewModel.connectGoogleDrive(context, launchDriveConsent) },
      onDisconnectDrive = { viewModel.disconnectGoogleDrive(context) },
    )
  }

  if (showSettingsDialog) {
    LaunchedEffect(Unit) {
      viewModel.loadShelfAssets(fonts = true)
      viewModel.refreshKanariaModelState(context)
    }
    AppSettingsDialog(
      settings = uiState.settings,
      onArrange = { arrange = true },
      onFileSync = { showFileSync = true },
      availableModels = uiState.availableModels,
      customFonts = uiState.customFonts,
      isFetchingModels = uiState.isFetchingModels,
      kanariaModelState = uiState.kanariaModelState,
      onDownloadKanaria = { viewModel.downloadKanariaModel(context) },
      onCancelKanaria = { viewModel.cancelKanariaDownload(context) },
      onDeleteKanaria = { viewModel.deleteKanariaModel(context) },
      onFetchModels = viewModel::fetchGeminiModels,
      onImportFont = { customFontPickerLauncher.launch(arrayOf("font/*", "application/octet-stream", "*/*")) },
      onConnectDrive = { viewModel.connectGoogleDrive(context, launchDriveConsent) },
      onDisconnectDrive = { viewModel.disconnectGoogleDrive(context) },
      onDismiss = { showSettingsDialog = false },
      onVerifyPin = viewModel::verifyPinAsync,
      onOpenCloudSync = {
        showSettingsDialog = false
        showCloudSyncDialog = true
      },
      onExportPack = { packExportLauncher.launch("MyNote_CustomPack.mynotepack") },
      onImportPack = { packImportLauncher.launch(arrayOf("*/*")) },
      onSaveExamCountdown = { title, dateMs -> viewModel.saveExamCountdown(context, title, dateMs) },
      onSave = { updated, newPlainPin, clearPin ->
        showSettingsDialog = false
        viewModel.saveSettingsWithPin(updated, newPlainPin, clearPin, context.applicationContext)
      },
    )
  }

  if (arrange) ShelfLayoutDialog(shelfOrder, hiddenShelves, uiState.visibleFolders, { order, hidden, ids ->
    shelfOrder = order
    hiddenShelves = hidden
    shelfPrefs.edit().putString("order", order.joinToString("|")).putStringSet("off", hidden).apply()
    if (ids != uiState.visibleFolders.map { it.id }) viewModel.reorderFolders(ids)
  }, { arrange = false })
  coverTarget?.let { target ->
    AlertDialog(
      onDismissRequest = { coverTarget = null },
      title = { Text("表紙を変更") },
      text = {
        Column(Modifier.verticalScroll(rememberScrollState())) {
          Text(target.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
          CoverStyle.entries.sortedBy { it != CoverStyle.FIRST_PAGE_THUMBNAIL }.forEach { style ->
            if (style != CoverStyle.PHOTO || target.coverImageFileName != null) {
              Row(Modifier.fillMaxWidth().selectable(style == target.coverStyle) {
                viewModel.changeCover(target, style)
                coverTarget = null
              }.heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                RadioButton(style == target.coverStyle, null)
                Spacer(Modifier.width(12.dp))
                Text(style.displayName)
              }
            }
          }
          Text("プレビューは1ページ目を簡略表示します。ロック中や読み込めないときは表示しません。",
            style = MaterialTheme.typography.bodySmall)
        }
      },
      confirmButton = { TextButton({ coverTarget = null }) { Text("閉じる") } },
    )
  }
  renameTarget?.let { target ->
    RenameNotebookDialog(
      currentTitle = target.title,
      onDismiss = { renameTarget = null },
      onConfirm = { newTitle ->
        renameTarget = null
        viewModel.renameNotebook(target.id, newTitle)
      },
    )
  }

  pendingPinAction?.let { action ->
    PinUnlockDialog(
      title = "${action.titlePrefix}: ${action.notebook.title}",
      confirmLabel = action.confirmLabel,
      onDismiss = { pendingPinAction = null },
      onBiometricSuccess = {
        pendingPinAction = null
        when (action) {
          is PendingPinAction.Open -> onOpenNotebook(action.notebook.id)
          is PendingPinAction.Unlock -> viewModel.toggleLock(action.notebook.id)
          is PendingPinAction.MoveToTrash -> viewModel.moveToTrash(action.notebook.id)
        }
      },
      onVerify = { pin ->
        if (viewModel.verifyPinAsync(pin)) {
          pendingPinAction = null
          when (action) {
            is PendingPinAction.Open -> onOpenNotebook(action.notebook.id)
            is PendingPinAction.Unlock -> viewModel.toggleLock(action.notebook.id)
            is PendingPinAction.MoveToTrash -> viewModel.moveToTrash(action.notebook.id)
          }
          true
        } else {
          false
        }
      },
    )
  }

  pendingPermanentDeleteTarget?.let { target ->
    AlertDialog(
      onDismissRequest = { pendingPermanentDeleteTarget = null },
      title = { Text("ノートを完全削除しますか？") },
      text = { Text("「${target.title}」と関連ファイルは完全に削除され、元に戻せません。") },
      confirmButton = {
        TextButton(
          onClick = {
            pendingPermanentDeleteTarget = null
            viewModel.deletePermanently(target.id)
          },
        ) {
          Text("完全削除", color = MaterialTheme.colorScheme.error)
        }
      },
      dismissButton = {
        TextButton(onClick = { pendingPermanentDeleteTarget = null }) { Text("キャンセル") }
      },
    )
  }

  if (showEmptyTrashConfirm) {
    AlertDialog(
      onDismissRequest = { showEmptyTrashConfirm = false },
      title = { Text("ゴミ箱を空にしますか？") },
      text = { Text("ゴミ箱内のすべてのノートが完全に削除され、元に戻せません。") },
      confirmButton = {
        TextButton(
          onClick = {
            showEmptyTrashConfirm = false
            viewModel.emptyTrash()
          },
        ) {
          Text("空にする", color = MaterialTheme.colorScheme.error)
        }
      },
      dismissButton = {
        TextButton(onClick = { showEmptyTrashConfirm = false }) { Text("キャンセル") }
      },
    )
  }
}

@Composable
internal fun DriveHomeShelfContent(
  visibleFolders: List<NotebookFolder>,
  allFolders: List<NotebookFolder>,
  notebooks: List<NotebookMeta>,
  folderNotebookCounts: Map<String, Int>,
  folderSubfolderCounts: Map<String, Int>,
  selectedFolderId: String?,
  isHierarchyMode: Boolean,
  isListView: Boolean,
  modifier: Modifier = Modifier,
  compactHomeListMode: Boolean = false,
  retainedGrid: androidx.compose.foundation.lazy.grid.LazyGridState? = null,
  isTrash: Boolean = false,
  isLoading: Boolean = false,
  loadFailed: Boolean = false,
  onRetry: () -> Unit = {},
  searching: Boolean = false,
  filtered: Boolean = false,
  homeNotes: List<NotebookMeta>? = null,
  onLibrary: () -> Unit = {},
  onFavorites: () -> Unit = {},
  sections: List<String> = shelfSections,
  notices: (@Composable () -> Unit)? = null,
  onResetFilters: () -> Unit = {},
  isSelectionMode: Boolean = false,
  selectedNotebookIds: Set<String> = emptySet(),
  resolveCoverFile: (NotebookMeta) -> File? = { null },
  onLoadFirstPagePreview: suspend (NotebookMeta) -> android.graphics.Bitmap? = { null },
  onSelectFolder: (String?) -> Unit = {},
  onOpenFolder: (NotebookFolder) -> Unit = { onSelectFolder(it.id) },
  onCreateFolder: () -> Unit = {},
  onRenameFolder: (NotebookFolder) -> Unit = {},
  onDeleteFolder: (NotebookFolder) -> Unit = {},
  onToggleFolderLock: (String) -> Unit = {},
  onMoveFolderOrder: (String, Boolean) -> Unit = { _, _ -> },
  onArrangeFolders: (() -> Unit)? = null,
  onReorderFolders: ((List<String>) -> Unit)? = null,
  onOpenNotebookClick: (NotebookMeta) -> Unit = {},
  onNotebookLongClick: (NotebookMeta) -> Unit = {},
  onTogglePin: (NotebookMeta) -> Unit = {},
  onToggleLock: (NotebookMeta) -> Unit = {},
  onMoveToFolder: (NotebookMeta) -> Unit = {},
  onChangeCover: (NotebookMeta) -> Unit = {},
  onEditTags: (NotebookMeta) -> Unit = {},
  onShareToDrive: (NotebookMeta) -> Unit = {},
  onRenameNotebook: (NotebookMeta) -> Unit = {},
  onMoveToTrash: (NotebookMeta) -> Unit = {},
  onRestoreNotebook: (NotebookMeta) -> Unit = {},
  onDeleteNotebookPermanently: (NotebookMeta) -> Unit = {},
  onDuplicateNotebook: (NotebookMeta, Boolean) -> Unit = { _, _ -> },
  onQuickCreatePaged: () -> Unit = {},
  onQuickCreateInfinite: () -> Unit = {},
  onImportPdf: () -> Unit = {},
) {
  val folderMap = remember(allFolders) { allFolders.associateBy { it.id } }
  val activeFolder = if (isHierarchyMode) selectedFolderId?.let { folderMap[it] } else null
  val breadcrumb = remember(selectedFolderId, allFolders, isHierarchyMode) {
    if (isHierarchyMode) buildFolderBreadcrumb(selectedFolderId, allFolders) else emptyList()
  }
  val isShelfEmpty = visibleFolders.isEmpty() && notebooks.isEmpty()
  val useListLayout = isListView || compactHomeListMode
  Column(
    modifier = modifier.fillMaxSize(),
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    if (homeNotes == null && isHierarchyMode && activeFolder != null) {
      DriveBreadcrumbBar(
        activeFolder = activeFolder,
        breadcrumb = breadcrumb,
        onSelectFolder = onSelectFolder,
        onCreateFolder = onCreateFolder,
      )
    }

    when {
      loadFailed -> {
        Column(
          modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
        ) {
          Text("ノート一覧を読み込めませんでした", style = MaterialTheme.typography.titleMedium)
          Text("端末の空き容量を確認してから、もう一度お試しください。")
          Button(onClick = onRetry) { Text("再読み込み") }
        }
      }
      isLoading -> {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
          CircularProgressIndicator()
        }
      }
      homeNotes != null -> {
        NotebookHome(homeNotes, allFolders, sections, onOpenNotebookClick, onTogglePin,
          onLibrary, onFavorites, resolveCoverFile, onLoadFirstPagePreview, notices)
      }
      isShelfEmpty -> {
        EmptyNotebookShelf(
          isTrash = isTrash,
          searching = searching,
          filtered = filtered,
          onResetFilters = onResetFilters,
          inFolderName = activeFolder?.name,
          onQuickCreatePaged = onQuickCreatePaged,
          onQuickCreateInfinite = onQuickCreateInfinite,
          onImportPdf = onImportPdf,
          onCreateFolder = if (!isTrash && isHierarchyMode) onCreateFolder else null,
        )
      }
      else -> {
        val gridState = retainedGrid ?: androidx.compose.foundation.lazy.grid.rememberLazyGridState()
        LazyVerticalGrid(
          state = gridState,
          columns = if (useListLayout) GridCells.Fixed(1) else GridCells.Adaptive(minSize = if (androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp in 360..413) 158.dp else 185.dp),
          contentPadding = PaddingValues(bottom = if (isSelectionMode) 104.dp else 96.dp),
          horizontalArrangement = Arrangement.spacedBy(12.dp),
          verticalArrangement = Arrangement.spacedBy(if (useListLayout) 6.dp else 12.dp),
          modifier = Modifier
            .fillMaxSize()
            .testTag("drive_shelf_grid"),
        ) {
          if ("お知らせ" !in sections && notices != null && activeFolder == null) {
            item(key = "library_notices", span = { GridItemSpan(maxLineSpan) }) {
              Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { notices() }
            }
          }
          if (visibleFolders.isNotEmpty()) {
            item(key = "section_folders", span = { GridItemSpan(maxLineSpan) }) {
              DriveShelfSectionHeader(
                title = "フォルダ (${visibleFolders.size})",
                arrange = onArrangeFolders.takeIf { visibleFolders.size > 1 },
                showCreateFolderButton = activeFolder == null,
                onCreateFolder = onCreateFolder,
              )
            }
            items(visibleFolders, key = { "folder_${it.id}" }) { folder ->
              val notebookCount = folderNotebookCounts[folder.id] ?: 0
              val subfolderCount = folderSubfolderCounts[folder.id] ?: 0
              FolderDrag(gridState, visibleFolders, folder, onReorderFolders.takeIf { !isSelectionMode }) { handle ->
                if (useListLayout) {
                  DriveStyleFolderListRow(
                    handle = handle,
                    folder = folder,
                    notebookCount = notebookCount,
                    subfolderCount = subfolderCount,
                    onClick = { onOpenFolder(folder) },
                    onRename = { onRenameFolder(folder) },
                    onDelete = { onDeleteFolder(folder) },
                    onToggleLock = { onToggleFolderLock(folder.id) },
                    onMoveLeft = { onMoveFolderOrder(folder.id, true) },
                    onMoveRight = { onMoveFolderOrder(folder.id, false) },
                  )
                } else {
                  DriveStyleFolderCard(
                    handle = handle,
                    folder = folder,
                    notebookCount = notebookCount,
                    subfolderCount = subfolderCount,
                    onClick = { onOpenFolder(folder) },
                    onRename = { onRenameFolder(folder) },
                    onDelete = { onDeleteFolder(folder) },
                    onToggleLock = { onToggleFolderLock(folder.id) },
                    onMoveLeft = { onMoveFolderOrder(folder.id, true) },
                    onMoveRight = { onMoveFolderOrder(folder.id, false) },
                  )
                }
              }
            }
          }

          if (notebooks.isNotEmpty()) {
            if (isHierarchyMode) {
              item(key = "section_files", span = { GridItemSpan(maxLineSpan) }) {
                DriveShelfSectionHeader(
                  title = "ファイル (${notebooks.size})",
                  showCreateFolderButton = visibleFolders.isEmpty() && activeFolder == null,
                  onCreateFolder = onCreateFolder,
                )
              }
            }
            items(notebooks, key = { "note_${it.id}" }) { meta ->
              val folderName = if (!isHierarchyMode) meta.folderId?.let { folderMap[it]?.name } else null
              val isSelected = meta.id in selectedNotebookIds
              val permitted = !isTrash && meta.canShowCover(folderMap)
              val coverFile = if (permitted && meta.coverStyle == CoverStyle.PHOTO) resolveCoverFile(meta) else null
              if (useListLayout) {
                DriveStyleNotebookListRow(
                  meta = meta,
                  folderName = folderName,
                  showCover = permitted,
                  coverImageFile = coverFile,
                  onLoadFirstPagePreview = onLoadFirstPagePreview,
                  inTrash = isTrash,
                  isSelectionMode = isSelectionMode,
                  isSelected = isSelected,
                  onClick = { onOpenNotebookClick(meta) },
                  onLongClick = { onNotebookLongClick(meta) },
                  onTogglePin = { onTogglePin(meta) },
                  onToggleLock = { onToggleLock(meta) },
                  onMoveToFolder = { onMoveToFolder(meta) },
                  onChangeCover = if (permitted) ({ onChangeCover(meta) }) else null,
                  onEditTags = { onEditTags(meta) },
                  onShareToDrive = { onShareToDrive(meta) },
                  onRename = { onRenameNotebook(meta) },
                  onMoveToTrash = { onMoveToTrash(meta) },
                  onRestore = { onRestoreNotebook(meta) },
                  onDeletePermanently = { onDeleteNotebookPermanently(meta) },
                  onDuplicateKeepLinks = { onDuplicateNotebook(meta, false) },
                  onDuplicateStripLinks = { onDuplicateNotebook(meta, true) },
                )
              } else {
                NotebookCard(
                  meta = meta,
                  folderName = folderName,
                  showCover = permitted,
                  coverImageFile = coverFile,
                  onLoadFirstPagePreview = onLoadFirstPagePreview,
                  inTrash = isTrash,
                  isSelectionMode = isSelectionMode,
                  isSelected = isSelected,
                  compactRow = false,
                  onClick = { onOpenNotebookClick(meta) },
                  onLongClick = { onNotebookLongClick(meta) },
                  onTogglePin = { onTogglePin(meta) },
                  onToggleLock = { onToggleLock(meta) },
                  onMoveToFolder = { onMoveToFolder(meta) },
                  onChangeCover = if (permitted) ({ onChangeCover(meta) }) else null,
                  onEditTags = { onEditTags(meta) },
                  onShareToDrive = { onShareToDrive(meta) },
                  onRename = { onRenameNotebook(meta) },
                  onMoveToTrash = { onMoveToTrash(meta) },
                  onRestore = { onRestoreNotebook(meta) },
                  onDeletePermanently = { onDeleteNotebookPermanently(meta) },
                  onDuplicateKeepLinks = { onDuplicateNotebook(meta, false) },
                  onDuplicateStripLinks = { onDuplicateNotebook(meta, true) },
                )
              }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun DriveBreadcrumbBar(
  activeFolder: NotebookFolder,
  breadcrumb: List<NotebookFolder>,
  onSelectFolder: (String?) -> Unit,
  onCreateFolder: () -> Unit,
) {
  val scrollState = rememberScrollState()
  LaunchedEffect(activeFolder.id, breadcrumb.size) {
    scrollState.animateScrollTo(scrollState.maxValue)
  }
  Surface(
    shape = RoundedCornerShape(14.dp),
    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
    modifier = Modifier
      .fillMaxWidth()
      .testTag("drive_breadcrumb_bar"),
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      IconButton(
        onClick = { onSelectFolder(activeFolder.parentId) },
        modifier = Modifier.size(48.dp),
      ) {
        Icon(
          imageVector = Icons.AutoMirrored.Filled.ArrowBack,
          contentDescription = "上の階層へ",
          modifier = Modifier.size(18.dp),
        )
      }
      Row(
        modifier = Modifier
          .weight(1f)
          .horizontalScroll(scrollState)
          .padding(horizontal = 4.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = "マイノート",
          style = MaterialTheme.typography.labelLarge,
          color = MaterialTheme.colorScheme.primary,
          fontWeight = FontWeight.Medium,
          modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .clickable { onSelectFolder(null) }
            .padding(horizontal = 4.dp, vertical = 2.dp)
            .testTag("breadcrumb_root"),
        )
        breadcrumb.forEachIndexed { idx, crumb ->
          Text(
            text = " > ",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          val isLast = idx == breadcrumb.lastIndex
          Text(
            text = crumb.name,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = if (isLast) FontWeight.Bold else FontWeight.Medium,
            color = if (isLast) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.primary,
            maxLines = 1,
            modifier = Modifier
              .clip(RoundedCornerShape(6.dp))
              .clickable(enabled = !isLast) { onSelectFolder(crumb.id) }
              .padding(horizontal = 4.dp, vertical = 2.dp)
              .testTag("breadcrumb_folder_${crumb.id}"),
          )
        }
      }
      TextButton(
        onClick = onCreateFolder,
        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
        modifier = Modifier.testTag("breadcrumb_create_folder"),
      ) {
        Icon(Icons.Default.CreateNewFolder, contentDescription = null, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(4.dp))
        Text("フォルダ", style = MaterialTheme.typography.labelSmall)
      }
    }
  }
}

@Composable
private fun DriveShelfSectionHeader(
  title: String,
  arrange: (() -> Unit)? = null,
  showCreateFolderButton: Boolean,
  onCreateFolder: () -> Unit,
) {
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .padding(top = 2.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.SpaceBetween,
  ) {
    Text(
      text = title,
      style = MaterialTheme.typography.labelMedium,
      fontWeight = FontWeight.SemiBold,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    if (arrange != null) TextButton(arrange) { Text("並べ替え", style = MaterialTheme.typography.labelSmall) }
    if (showCreateFolderButton) {
      TextButton(
        onClick = onCreateFolder,
        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
        modifier = Modifier
          .height(48.dp)
          .testTag("root_create_folder_button"),
      ) {
        Icon(Icons.Default.CreateNewFolder, contentDescription = null, modifier = Modifier.size(15.dp))
        Spacer(Modifier.width(4.dp))
        Text("フォルダ作成", style = MaterialTheme.typography.labelSmall)
      }
    }
  }
}

@Composable
private fun FolderActionDropdownMenu(
  folder: NotebookFolder,
  expanded: Boolean,
  onDismiss: () -> Unit,
  onRename: () -> Unit,
  onToggleLock: () -> Unit,
  onMoveLeft: () -> Unit,
  onMoveRight: () -> Unit,
  onDelete: () -> Unit,
) {
  DropdownMenu(expanded = expanded, onDismissRequest = onDismiss) {
    DropdownMenuItem(
      text = { Text("名前を変更") },
      leadingIcon = { Icon(Icons.Default.DriveFileRenameOutline, contentDescription = null) },
      onClick = {
        onDismiss()
        onRename()
      },
    )
    DropdownMenuItem(
      text = { Text(if (folder.isLocked) "ロック解除" else "フォルダをロック") },
      leadingIcon = {
        Icon(if (folder.isLocked) Icons.Default.LockOpen else Icons.Default.Lock, contentDescription = null)
      },
      onClick = {
        onDismiss()
        onToggleLock()
      },
    )
    DropdownMenuItem(
      text = { Text("前へ移動") },
      onClick = {
        onDismiss()
        onMoveLeft()
      },
    )
    DropdownMenuItem(
      text = { Text("後ろへ移動") },
      onClick = {
        onDismiss()
        onMoveRight()
      },
    )
    DropdownMenuItem(
      text = { Text("フォルダを削除", color = MaterialTheme.colorScheme.error) },
      leadingIcon = {
        Icon(Icons.Default.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error)
      },
      onClick = {
        onDismiss()
        onDelete()
      },
    )
  }
}

@Composable
private fun FolderLeadingBadge(
  folder: NotebookFolder,
  sizeDp: Int,
  handle: Modifier,
) {
  val accentColor = Color(folder.colorHex)
  Box(
    modifier = handle
      .size(sizeDp.dp)
      .clip(RoundedCornerShape(10.dp))
      .background(accentColor.copy(alpha = 0.16f)),
    contentAlignment = Alignment.Center,
  ) {
    val customEmoji = folder.iconEmoji.trim()
    if (customEmoji.isNotEmpty() && customEmoji != "📁") {
      Text(text = customEmoji, style = MaterialTheme.typography.titleMedium)
    } else {
      Icon(
        imageVector = Icons.Default.Folder,
        contentDescription = null,
        tint = accentColor,
        modifier = Modifier.size((sizeDp * 0.6f).roundToInt().dp),
      )
    }
  }
}

@Composable
private fun DriveStyleFolderCard(
  handle: Modifier,
  folder: NotebookFolder,
  notebookCount: Int,
  subfolderCount: Int,
  onClick: () -> Unit,
  onRename: () -> Unit,
  onDelete: () -> Unit,
  onToggleLock: () -> Unit = {},
  onMoveLeft: () -> Unit = {},
  onMoveRight: () -> Unit = {},
) {
  var menuOpen by remember { mutableStateOf(false) }
  val countLabel = buildFolderItemCountLabel(notebookCount, subfolderCount)
  ElevatedCard(
    shape = RoundedCornerShape(16.dp),
    elevation = CardDefaults.elevatedCardElevation(defaultElevation = 2.dp),
    modifier = Modifier
      .fillMaxWidth()
      .testTag("folder_card_${folder.id}")
      .clip(RoundedCornerShape(16.dp))
      .combinedClickable(
        onClick = onClick,
        onLongClick = { menuOpen = true },
      ),
  ) {
    Column {
      Box(
        modifier = Modifier
          .fillMaxWidth()
          .height(3.dp)
          .background(Color(folder.colorHex)),
      )
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .padding(start = 10.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        FolderLeadingBadge(folder = folder, sizeDp = 48, handle = handle)
        Column(
          modifier = Modifier.weight(1f),
          verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            Text(
              text = folder.name,
              style = MaterialTheme.typography.titleSmall,
              fontWeight = FontWeight.SemiBold,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
              modifier = Modifier.weight(1f, fill = false),
            )
            if (folder.isLocked) {
              Icon(
                imageVector = Icons.Default.Lock,
                contentDescription = "ロック中",
                modifier = Modifier.size(14.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
          Text(
            text = countLabel,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
        Box {
          IconButton(
            onClick = { menuOpen = true },
            modifier = Modifier
              .size(48.dp)
              .testTag("folder_menu_${folder.id}"),
          ) {
            Icon(
              imageVector = Icons.Default.MoreVert,
              contentDescription = "フォルダメニュー",
              modifier = Modifier.size(18.dp),
            )
          }
          FolderActionDropdownMenu(
            folder = folder,
            expanded = menuOpen,
            onDismiss = { menuOpen = false },
            onRename = onRename,
            onToggleLock = onToggleLock,
            onMoveLeft = onMoveLeft,
            onMoveRight = onMoveRight,
            onDelete = onDelete,
          )
        }
      }
    }
  }
}

@Composable
private fun DriveStyleFolderListRow(
  handle: Modifier,
  folder: NotebookFolder,
  notebookCount: Int,
  subfolderCount: Int,
  onClick: () -> Unit,
  onRename: () -> Unit,
  onDelete: () -> Unit,
  onToggleLock: () -> Unit = {},
  onMoveLeft: () -> Unit = {},
  onMoveRight: () -> Unit = {},
) {
  var menuOpen by remember { mutableStateOf(false) }
  val countLabel = buildFolderItemCountLabel(notebookCount, subfolderCount)
  Surface(
    shape = RoundedCornerShape(12.dp),
    color = MaterialTheme.colorScheme.surfaceContainerLow,
    modifier = Modifier
      .fillMaxWidth()
      .testTag("folder_row_${folder.id}")
      .clip(RoundedCornerShape(12.dp))
      .combinedClickable(
        onClick = onClick,
        onLongClick = { menuOpen = true },
      ),
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(start = 10.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      FolderLeadingBadge(folder = folder, sizeDp = 48, handle = handle)
      Column(
        modifier = Modifier.weight(1f),
        verticalArrangement = Arrangement.spacedBy(2.dp),
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          Text(
            text = folder.name,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
          )
          if (folder.isLocked) {
            Icon(
              imageVector = Icons.Default.Lock,
              contentDescription = "ロック中",
              modifier = Modifier.size(14.dp),
              tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
        Text(
          text = "フォルダ・$countLabel",
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
      Box {
        IconButton(
          onClick = { menuOpen = true },
          modifier = Modifier
            .size(48.dp)
            .testTag("folder_menu_${folder.id}"),
        ) {
          Icon(
            imageVector = Icons.Default.MoreVert,
            contentDescription = "フォルダメニュー",
            modifier = Modifier.size(18.dp),
          )
        }
        FolderActionDropdownMenu(
          folder = folder,
          expanded = menuOpen,
          onDismiss = { menuOpen = false },
          onRename = onRename,
          onToggleLock = onToggleLock,
          onMoveLeft = onMoveLeft,
          onMoveRight = onMoveRight,
          onDelete = onDelete,
        )
      }
    }
  }
}

@Composable
private fun EmptyNotebookShelf(
  isTrash: Boolean,
  filtered: Boolean,
  searching: Boolean,
  onResetFilters: () -> Unit,
  inFolderName: String?,
  onQuickCreatePaged: () -> Unit,
  onQuickCreateInfinite: () -> Unit,
  onImportPdf: () -> Unit,
  onCreateFolder: (() -> Unit)? = null,
) {
  Column(
    modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterVertically),
  ) {
    if (searching) {
      CircularProgressIndicator()
      Text("本文を検索中…")
      return@Column
    }
    Text(
      when {
        filtered -> "条件に合うノートがありません"
        isTrash -> "ゴミ箱は空です"
        inFolderName != null -> "「$inFolderName」フォルダは空です"
        else -> "最初のノートを作りましょう"
      },
      style = MaterialTheme.typography.titleLarge,
    )
    when {
      filtered -> {
        Text("キーワードを短くするか、絞り込みを解除してください。")
        Button(onClick = onResetFilters) { Text("すべてのノートに戻る") }
      }
      isTrash -> {
        Text("削除したノートはここから復元できます。")
        OutlinedButton(onClick = onResetFilters) { Text("ノート一覧に戻る") }
      }
      else -> {
        Text("方眼のページが開きます。指で書くときは「指で移動」をタップして切り替えます。",
          color = MaterialTheme.colorScheme.onSurfaceVariant)
        Button(onClick = onQuickCreatePaged, modifier = Modifier.fillMaxWidth()) {
          Icon(Icons.Default.Edit, contentDescription = null)
          Spacer(Modifier.width(8.dp))
          Text("すぐ書く")
        }
        OutlinedButton(onClick = onImportPdf, modifier = Modifier.fillMaxWidth()) { Text("PDFに書き込む") }
        OutlinedButton(onClick = onQuickCreateInfinite, modifier = Modifier.fillMaxWidth()) { Text("無限キャンバスを開く") }
        if (onCreateFolder != null) TextButton(onClick = onCreateFolder) { Text("フォルダを作成") }
      }
    }
  }
}

@Composable
private fun NotebookActionDropdownMenu(
  meta: NotebookMeta,
  expanded: Boolean,
  inTrash: Boolean,
  onDismiss: () -> Unit,
  onTogglePin: (() -> Unit)? = null,
  onMoveToFolder: () -> Unit,
  onChangeCover: (() -> Unit)? = null,
  onEditTags: () -> Unit,
  onShareToDrive: () -> Unit,
  onRename: () -> Unit,
  onDuplicateKeepLinks: () -> Unit,
  onDuplicateStripLinks: () -> Unit,
  onToggleLock: () -> Unit,
  onMoveToTrash: () -> Unit,
  onRestore: () -> Unit,
  onDeletePermanently: () -> Unit,
) {
  DropdownMenu(
    expanded = expanded,
    onDismissRequest = onDismiss,
  ) {
    if (!inTrash) {
      if (onTogglePin != null) {
        DropdownMenuItem(
          text = { Text(if (meta.isPinned) "お気に入りから外す" else "お気に入り") },
          leadingIcon = {
            Icon(
              imageVector = if (meta.isPinned) Icons.Filled.Star else Icons.Filled.StarBorder,
              contentDescription = null,
            )
          },
          onClick = {
            onDismiss()
            onTogglePin()
          },
        )
      }
      DropdownMenuItem(
        text = { Text("フォルダへ移動") },
        leadingIcon = { Icon(Icons.AutoMirrored.Filled.DriveFileMove, contentDescription = null) },
        onClick = {
          onDismiss()
          onMoveToFolder()
        },
      )
      if (onChangeCover != null) DropdownMenuItem(
        text = { Text("表紙を変更") },
        leadingIcon = { Icon(Icons.Default.Image, contentDescription = null) },
        onClick = { onDismiss(); onChangeCover() },
      )
      DropdownMenuItem(
        text = { Text("タグを編集") },
        leadingIcon = { Icon(Icons.AutoMirrored.Filled.Label, contentDescription = null) },
        onClick = {
          onDismiss()
          onEditTags()
        },
      )
      DropdownMenuItem(
        text = { Text("PDF を Google Drive へ送信") },
        leadingIcon = { Icon(Icons.Default.CloudUpload, contentDescription = null) },
        onClick = {
          onDismiss()
          onShareToDrive()
        },
      )
      DropdownMenuItem(
        text = { Text("名前を変更") },
        leadingIcon = { Icon(Icons.Default.DriveFileRenameOutline, contentDescription = null) },
        onClick = {
          onDismiss()
          onRename()
        },
      )
      DropdownMenuItem(
        text = { Text("複製（リンク保持）") },
        leadingIcon = { Icon(Icons.Default.ContentCopy, contentDescription = null) },
        onClick = {
          onDismiss()
          onDuplicateKeepLinks()
        },
      )
      DropdownMenuItem(
        text = { Text("複製（リンク除去）") },
        leadingIcon = { Icon(Icons.Default.ContentCopy, contentDescription = null) },
        onClick = {
          onDismiss()
          onDuplicateStripLinks()
        },
      )
      DropdownMenuItem(
        text = { Text(if (meta.isLocked) "ロック解除" else "PINロック") },
        leadingIcon = {
          Icon(if (meta.isLocked) Icons.Default.LockOpen else Icons.Default.Lock, contentDescription = null)
        },
        onClick = {
          onDismiss()
          onToggleLock()
        },
      )
      DropdownMenuItem(
        text = { Text("ゴミ箱へ移動") },
        leadingIcon = { Icon(Icons.Default.Delete, contentDescription = null) },
        onClick = {
          onDismiss()
          onMoveToTrash()
        },
      )
    } else {
      DropdownMenuItem(
        text = { Text("復元") },
        leadingIcon = { Icon(Icons.Default.RestoreFromTrash, contentDescription = null) },
        onClick = {
          onDismiss()
          onRestore()
        },
      )
      DropdownMenuItem(
        text = { Text("完全削除") },
        leadingIcon = { Icon(Icons.Default.DeleteForever, contentDescription = null) },
        onClick = {
          onDismiss()
          onDeletePermanently()
        },
      )
    }
  }
}

@Composable
private fun DriveStyleNotebookListRow(
  meta: NotebookMeta,
  folderName: String?,
  showCover: Boolean,
  coverImageFile: File?,
  onLoadFirstPagePreview: suspend (NotebookMeta) -> android.graphics.Bitmap? = { null },
  inTrash: Boolean,
  isSelectionMode: Boolean,
  isSelected: Boolean,
  onClick: () -> Unit,
  onLongClick: () -> Unit,
  onTogglePin: () -> Unit,
  onToggleLock: () -> Unit,
  onMoveToFolder: () -> Unit,
  onChangeCover: (() -> Unit)? = null,
  onEditTags: () -> Unit,
  onShareToDrive: () -> Unit,
  onRename: () -> Unit,
  onMoveToTrash: () -> Unit,
  onRestore: () -> Unit,
  onDeletePermanently: () -> Unit,
  onDuplicateKeepLinks: () -> Unit = {},
  onDuplicateStripLinks: () -> Unit = {},
) {
  var menuExpanded by remember { mutableStateOf(false) }
  val dateLabel = remember(meta.updatedAtMs) {
    SimpleDateFormat("MM/dd HH:mm", Locale.getDefault()).format(Date(meta.updatedAtMs))
  }
  var loadingCover by remember(meta.id, meta.updatedAtMs, showCover, meta.isLocked) { mutableStateOf(true) }
  val coverBmp by produceState<ImageBitmap?>(
    initialValue = coverImageFile?.let { f -> UiBitmapCache.getCached("file:${f.absolutePath}:${f.lastModified()}:320") },
    coverImageFile?.absolutePath,
    coverImageFile?.lastModified(),
    showCover,
    meta.isLocked,
    meta.id,
    meta.coverStyle,
    meta.updatedAtMs,
  ) {
    value = null
    if (!showCover || meta.isLocked) return@produceState
    value = coverImageFile?.let { UiBitmapCache.loadFileBitmap(it, 320) }
      ?: if (showCover && !meta.isLocked && meta.coverStyle == CoverStyle.FIRST_PAGE_THUMBNAIL) onLoadFirstPagePreview(meta)?.asImageBitmap() else null
    loadingCover = false
  }
  val pageSummary = "${if (meta.hasPdf) "PDF" else meta.template.displayName}・${meta.pageIds.size.coerceAtLeast(1)}P・$dateLabel"
  val subtitleText = buildString {
    append(pageSummary)
    if (folderName != null) append("・📁$folderName")
    if (meta.tags.isNotEmpty()) append("・${meta.tags.take(2).joinToString(" ") { "#$it" }}")
  }

  Surface(
    shape = RoundedCornerShape(12.dp),
    color = MaterialTheme.colorScheme.surfaceContainerLow,
    modifier = Modifier
      .fillMaxWidth()
      .testTag("notebook_row_${meta.id}")
      .then(
        if (isSelected) {
          Modifier.border(2.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(12.dp))
        } else {
          Modifier
        },
      )
      .clip(RoundedCornerShape(12.dp))
      .combinedClickable(
        onClick = onClick,
        onLongClick = onLongClick,
      ),
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(start = 10.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Box(
        modifier = Modifier
          .size(44.dp)
          .clip(RoundedCornerShape(8.dp))
          .background(
            when (meta.coverStyle) {
              CoverStyle.CRAFT -> Color(0xFFC8A97E)
              CoverStyle.FIRST_PAGE_THUMBNAIL -> Color(meta.paperBackgroundColorHex)
              else -> Color(meta.coverColorHex)
            },
          ),
        contentAlignment = Alignment.Center,
      ) {
        val currentCoverBmp = if (meta.isLocked || !showCover) null else coverBmp
        if (meta.coverStyle == CoverStyle.FIRST_PAGE_THUMBNAIL) {
          PageCover(currentCoverBmp, Modifier.fillMaxSize(), !showCover || meta.isLocked, loadingCover)
        } else if (currentCoverBmp != null) {
          Image(
            bitmap = currentCoverBmp,
            contentDescription = null,
            contentScale = if (meta.coverStyle == CoverStyle.PHOTO) ContentScale.Crop else ContentScale.Fit,
            modifier = Modifier.fillMaxSize(),
          )
        } else {
          Box(
            modifier = Modifier
              .align(Alignment.CenterStart)
              .size(width = 6.dp, height = 44.dp)
              .background(Color.Black.copy(alpha = 0.22f)),
          )
          Icon(
            imageVector = if (meta.hasPdf) Icons.Default.PictureAsPdf else Icons.Default.Description,
            contentDescription = null,
            tint = Color.White,
            modifier = Modifier.size(18.dp),
          )
        }
      }

      Column(
        modifier = Modifier.weight(1f),
        verticalArrangement = Arrangement.spacedBy(2.dp),
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          Text(
            text = meta.title,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
          )
          if (meta.isPinned) {
            Icon(
              imageVector = Icons.Filled.Star,
              contentDescription = "お気に入り",
              modifier = Modifier.size(13.dp),
              tint = MaterialTheme.colorScheme.primary,
            )
          }
          if (meta.isLocked) {
            Icon(
              imageVector = Icons.Default.Lock,
              contentDescription = "ロック中",
              modifier = Modifier.size(13.dp),
              tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
          if (meta.driveSyncedAtMs > 0L && meta.driveSyncedAtMs >= meta.updatedAtMs) {
            Icon(
              imageVector = Icons.Default.CloudDone,
              contentDescription = "同期済み",
              modifier = Modifier.size(13.dp),
              tint = Color(0xFF16A34A),
            )
          }
        }
        Text(
          text = subtitleText,
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }

      if (isSelectionMode && !inTrash) {
        Icon(
          imageVector = if (isSelected) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked,
          contentDescription = if (isSelected) "選択済み" else "未選択",
          tint = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier
            .padding(end = 4.dp)
            .size(22.dp),
        )
      } else {
        Box {
          IconButton(onClick = { menuExpanded = true }, modifier = Modifier.size(48.dp)) {
            Icon(
              imageVector = Icons.Default.MoreVert,
              contentDescription = "メニュー",
              modifier = Modifier.size(18.dp),
            )
          }
          NotebookActionDropdownMenu(
            meta = meta,
            expanded = menuExpanded,
            inTrash = inTrash,
            onDismiss = { menuExpanded = false },
            onTogglePin = onTogglePin,
            onMoveToFolder = onMoveToFolder,
            onChangeCover = onChangeCover,
            onEditTags = onEditTags,
            onShareToDrive = onShareToDrive,
            onRename = onRename,
            onDuplicateKeepLinks = onDuplicateKeepLinks,
            onDuplicateStripLinks = onDuplicateStripLinks,
            onToggleLock = onToggleLock,
            onMoveToTrash = onMoveToTrash,
            onRestore = onRestore,
            onDeletePermanently = onDeletePermanently,
          )
        }
      }
    }
  }
}

@Composable
private fun NotebookCard(
  meta: NotebookMeta,
  folderName: String?,
  showCover: Boolean,
  coverImageFile: File?,
  onLoadFirstPagePreview: suspend (NotebookMeta) -> android.graphics.Bitmap? = { null },
  inTrash: Boolean,
  isSelectionMode: Boolean,
  isSelected: Boolean,
  compactRow: Boolean,
  onClick: () -> Unit,
  onLongClick: () -> Unit,
  onTogglePin: () -> Unit,
  onToggleLock: () -> Unit,
  onMoveToFolder: () -> Unit,
  onChangeCover: (() -> Unit)? = null,
  onEditTags: () -> Unit,
  onShareToDrive: () -> Unit,
  onRename: () -> Unit,
  onMoveToTrash: () -> Unit,
  onRestore: () -> Unit,
  onDeletePermanently: () -> Unit,
  onDuplicateKeepLinks: () -> Unit = {},
  onDuplicateStripLinks: () -> Unit = {},
) {
  var menuExpanded by remember { mutableStateOf(false) }
  val dateLabel = remember(meta.updatedAtMs) {
    SimpleDateFormat("MM/dd HH:mm", Locale.getDefault()).format(Date(meta.updatedAtMs))
  }
  var loadingCover by remember(meta.id, meta.updatedAtMs, showCover, meta.isLocked) { mutableStateOf(true) }
  val coverBmp by produceState<ImageBitmap?>(
    initialValue = coverImageFile?.let { f -> UiBitmapCache.getCached("file:${f.absolutePath}:${f.lastModified()}:320") },
    coverImageFile?.absolutePath,
    coverImageFile?.lastModified(),
    showCover,
    meta.isLocked,
    meta.id,
    meta.coverStyle,
    meta.updatedAtMs,
  ) {
    value = null
    if (!showCover || meta.isLocked) return@produceState
    value = coverImageFile?.let { UiBitmapCache.loadFileBitmap(it, 320) }
      ?: if (showCover && !meta.isLocked && meta.coverStyle == CoverStyle.FIRST_PAGE_THUMBNAIL) onLoadFirstPagePreview(meta)?.asImageBitmap() else null
    loadingCover = false
  }

  ElevatedCard(
    shape = RoundedCornerShape(16.dp),
    elevation = CardDefaults.elevatedCardElevation(defaultElevation = 3.dp),
    modifier = Modifier
      .testTag("notebook_card_${meta.id}")
      .then(
        if (isSelected) {
          Modifier.border(2.5.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(16.dp))
        } else {
          Modifier
        },
      )
      .clip(RoundedCornerShape(16.dp))
      .combinedClickable(
        onClick = onClick,
        onLongClick = onLongClick,
      ),
  ) {
    Column {
      Box(
        modifier = Modifier
          .fillMaxWidth()
          .height(if (compactRow) 62.dp else 96.dp)
          .background(
            when (meta.coverStyle) {
              CoverStyle.CRAFT -> Color(0xFFC8A97E)
              CoverStyle.FIRST_PAGE_THUMBNAIL -> Color(meta.paperBackgroundColorHex)
              else -> Color(meta.coverColorHex)
            },
          ),
      ) {
        val currentCoverBmp = if (meta.isLocked || !showCover) null else coverBmp
        if (meta.coverStyle == CoverStyle.FIRST_PAGE_THUMBNAIL) {
          PageCover(currentCoverBmp, Modifier.fillMaxSize(), !showCover || meta.isLocked, loadingCover)
        } else if (currentCoverBmp != null) {
          Image(
            bitmap = currentCoverBmp,
            contentDescription = null,
            contentScale = if (meta.coverStyle == CoverStyle.PHOTO) ContentScale.Crop else ContentScale.Fit,
            modifier = Modifier.fillMaxSize(),
          )
        } else {
          // Subtle tactile book spine & right-edge page stack accent (Item 17)
          Box(
            modifier = Modifier
              .align(Alignment.CenterStart)
              .size(
                width = if (meta.coverStyle == CoverStyle.SPINE_BAND) 16.dp else 7.dp,
                height = if (compactRow) 62.dp else 96.dp,
              )
              .background(Color.Black.copy(alpha = if (meta.coverStyle == CoverStyle.SPINE_BAND) 0.24f else 0.16f)),
          )
          if (meta.coverStyle == CoverStyle.MINIMAL_GRID) {
            Canvas(modifier = Modifier.fillMaxSize()) {
              val step = 16.dp.toPx()
              var x = step
              while (x < size.width) {
                drawLine(Color.White.copy(alpha = 0.14f), Offset(x, 0f), Offset(x, size.height))
                x += step
              }
              var y = step
              while (y < size.height) {
                drawLine(Color.White.copy(alpha = 0.14f), Offset(0f, y), Offset(size.width, y))
                y += step
              }
            }
          }
          Box(
            modifier = Modifier
              .align(Alignment.CenterEnd)
              .size(width = 4.dp, height = if (compactRow) 62.dp else 96.dp)
              .background(Color.White.copy(alpha = 0.28f)),
          )
        }

      }

      val colors = MaterialTheme.colorScheme
      Row(Modifier.fillMaxWidth().padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(meta.title, Modifier.weight(1f).padding(vertical = 4.dp),
          style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold,
          maxLines = 2, overflow = TextOverflow.Ellipsis)
        if (isSelectionMode && !inTrash) {
          Icon(if (isSelected) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked,
            if (isSelected) "選択済み" else "未選択", Modifier.padding(12.dp).size(24.dp),
            tint = if (isSelected) colors.primary else colors.onSurfaceVariant)
        } else {
          if (!inTrash) {
            IconButton(onClick = onTogglePin, modifier = Modifier.size(48.dp)) {
              Icon(if (meta.isPinned) Icons.Filled.Star else Icons.Filled.StarBorder,
                "お気に入り", Modifier.size(22.dp), tint = colors.primary)
            }
          }
          Box {
            IconButton(onClick = { menuExpanded = true }, modifier = Modifier.size(48.dp)) {
              Icon(Icons.Default.MoreVert, "メニュー", Modifier.size(22.dp), tint = colors.onSurfaceVariant)
            }
            NotebookActionDropdownMenu(
              meta = meta,
              expanded = menuExpanded,
              inTrash = inTrash,
              onDismiss = { menuExpanded = false },
              onMoveToFolder = onMoveToFolder,
              onChangeCover = onChangeCover,
              onEditTags = onEditTags,
              onShareToDrive = onShareToDrive,
              onRename = onRename,
              onDuplicateKeepLinks = onDuplicateKeepLinks,
              onDuplicateStripLinks = onDuplicateStripLinks,
              onToggleLock = onToggleLock,
              onMoveToTrash = onMoveToTrash,
              onRestore = onRestore,
              onDeletePermanently = onDeletePermanently,
            )
          }
        }
      }

      Column(
        modifier = Modifier.padding(start = 12.dp, end = 12.dp, bottom = 10.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp),
          verticalAlignment = Alignment.CenterVertically) {
          val type = if (meta.hasPdf) "PDF注釈" else "${meta.mode.displayName}・${meta.paperSize.displayName}・${meta.template.displayName}"
          Text("$type・${meta.pageIds.size.coerceAtLeast(1)}P", Modifier.weight(1f),
            style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
          if (!inTrash && meta.driveSyncedAtMs > 0L && meta.driveSyncedAtMs >= meta.updatedAtMs) {
            Icon(Icons.Default.CloudDone, "同期済み", Modifier.size(16.dp), tint = colors.primary)
          }
          if (meta.isLocked) Icon(Icons.Default.Lock, "ロック中", Modifier.size(16.dp), tint = colors.onSurfaceVariant)
        }
        Text(dateLabel, style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
        if (folderName != null || meta.tags.isNotEmpty()) {
          Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            if (folderName != null) {
              Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                Icon(
                  Icons.Default.Folder,
                  contentDescription = null,
                  modifier = Modifier.size(13.dp),
                  tint = MaterialTheme.colorScheme.primary,
                )
                Text(
                  text = folderName,
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.primary,
                )
              }
            }
            meta.tags.take(3).forEach { tag ->
              Text(
                text = "#$tag",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.secondary,
              )
            }
          }
        }
      }
    }
  }
}

@Composable
private fun FolderFormDialog(
  title: String,
  parentPath: String? = null,
  parentChoices: List<Pair<String?,String>> = emptyList(),
  chooseParent: (String?) -> Unit = {},
  initialName: String,
  initialColorHex: Long = COVER_COLOR_PRESETS.first(),
  initialEmoji: String = "📁",
  showColorPicker: Boolean,
  onDismiss: () -> Unit,
  onConfirm: (name: String, colorHex: Long, iconEmoji: String) -> Unit,
) {
  var name by remember(initialName) { mutableStateOf(initialName) }
  var color by remember(initialColorHex) { mutableLongStateOf(initialColorHex) }
  var emoji by remember(initialEmoji) { mutableStateOf(initialEmoji.ifBlank { "📁" }) }
  val emojiPresets = remember { listOf("📁", "📚", "🧪", "📐", "🗣️", "💻", "🎨", "📝") }
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(title) },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (parentChoices.size > 1) Box {
          var choosing by remember { mutableStateOf(false) }
          TextButton({ choosing = true }) { Text("作成先を変更") }
          DropdownMenu(choosing,{ choosing = false }) {
            parentChoices.forEach { (id,path) ->
              DropdownMenuItem(text = { Text(path) },onClick = { choosing = false; chooseParent(id) })
            }
          }
        }
        if (parentPath != null) Text("作成先　" + if (parentPath.length > 36) "…" + parentPath.takeLast(36) else parentPath, style = MaterialTheme.typography.bodySmall)
        OutlinedTextField(
          value = name,
          onValueChange = { name = it },
          label = { Text("フォルダ名") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
        Text("フォルダアイコン", style = MaterialTheme.typography.labelLarge)
        Row(
          modifier = Modifier.horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          emojiPresets.forEach { preset ->
            val selected = emoji == preset
            Surface(
              shape = RoundedCornerShape(10.dp),
              color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerLow,
              border = if (selected) BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary) else null,
              modifier = Modifier
                .clip(RoundedCornerShape(10.dp))
                .clickable { emoji = preset },
            ) {
              Text(
                preset,
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
              )
            }
          }
        }
        if (showColorPicker) {
          Text("フォルダカラー", style = MaterialTheme.typography.labelLarge)
          Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            COVER_COLOR_PRESETS.forEach { hex ->
              com.mynote.app.ui.ColorChoice(hex, color == hex) { color = hex }
            }
          }
        }
      }
    },
    confirmButton = {
      TextButton(onClick = { onConfirm(name, color, emoji) }) { Text("保存") }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text("キャンセル") }
    },
  )
}

@Composable
private fun MoveToFolderDialog(
  title: String,
  folders: List<NotebookFolder>,
  currentFolderId: String?,
  onDismiss: () -> Unit,
  onSelectFolder: (String?) -> Unit,
  onCreateAndMove: (name: String, colorHex: Long) -> Unit,
) {
  var newFolderName by remember { mutableStateOf("") }
  var newFolderColor by remember { mutableLongStateOf(COVER_COLOR_PRESETS.first()) }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(title) },
    text = {
      Column(
        modifier = Modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        if (folders.isNotEmpty()) {
          Text("既存フォルダを選択", style = MaterialTheme.typography.labelLarge)
          folders.forEach { folder ->
            val isCurrent = folder.id == currentFolderId
            Surface(
              onClick = { onSelectFolder(folder.id) },
              shape = RoundedCornerShape(12.dp),
              color = if (isCurrent) {
                MaterialTheme.colorScheme.primaryContainer
              } else {
                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
              },
              modifier = Modifier.fillMaxWidth(),
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                Icon(Icons.Default.Folder, contentDescription = null, tint = Color(folder.colorHex))
                Text(folder.name, modifier = Modifier.weight(1f))
                if (isCurrent) {
                  Text("現在", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                }
              }
            }
          }
        }

        OutlinedButton(
          onClick = { onSelectFolder(null) },
          modifier = Modifier.fillMaxWidth(),
        ) {
          Text("フォルダから外す（未分類にする）")
        }

        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
        Text("新しいフォルダを作ってまとめる", style = MaterialTheme.typography.labelLarge)
        OutlinedTextField(
          value = newFolderName,
          onValueChange = { newFolderName = it },
          label = { Text("新フォルダ名") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
        Row(
          modifier = Modifier.horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          COVER_COLOR_PRESETS.forEach { hex ->
            com.mynote.app.ui.ColorChoice(hex, newFolderColor == hex) { newFolderColor = hex }
          }
        }
        Button(
          enabled = newFolderName.isNotBlank(),
          onClick = { onCreateAndMove(newFolderName, newFolderColor) },
          modifier = Modifier.fillMaxWidth(),
        ) {
          Icon(Icons.Default.CreateNewFolder, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(Modifier.width(6.dp))
          Text("作成してまとめる")
        }
      }
    },
    confirmButton = {},
    dismissButton = {
      TextButton(onClick = onDismiss) { Text("閉じる") }
    },
  )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun GoogleDriveSheet(
  uiState: NotebookListUiState,
  onDismiss: () -> Unit,
  onShareAllToDrive: () -> Unit,
  onSaveBundleSaf: () -> Unit,
  onImportFromPicker: () -> Unit,
  onImportPdfFromPicker: () -> Unit,
  onSetupSafAutoBackup: () -> Unit,
  onSyncApiNow: () -> Unit,
  onRefreshApiFiles: () -> Unit,
  onRestoreApiFile: (DriveBackupFile) -> Unit,
  onImportDriveDoc: (DriveBackupFile) -> Unit,
  onConnectDrive: () -> Unit,
  onDisconnectDrive: () -> Unit,
) {
  ModalBottomSheet(onDismissRequest = onDismiss) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .verticalScroll(rememberScrollState())
        .padding(horizontal = 20.dp, vertical = 12.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Text("Google Drive ＆ 自動バックアップ連携", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
      Text("端末を移すときは全冊を一括保存し、新しい端末でDriveまたは端末内のZIPを選んで復元できます。", style = MaterialTheme.typography.bodySmall)

      Text("かんたん連携（設定不要・すぐ使えます）", style = MaterialTheme.typography.labelLarge)
      Button(
        enabled = !uiState.isDriveBusy,
        onClick = onShareAllToDrive,
        modifier = Modifier.fillMaxWidth(),
      ) {
        Icon(Icons.Default.CloudUpload, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(6.dp))
        Text("全ノート＋フォルダを Google Drive へ送信")
      }
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        FilledTonalButton(
          onClick = onSaveBundleSaf,
          modifier = Modifier.weight(1f),
        ) {
          Icon(Icons.Default.FolderZip, contentDescription = null, modifier = Modifier.size(16.dp))
          Spacer(Modifier.width(4.dp))
          Text("一括保存先を選択")
        }
        FilledTonalButton(
          onClick = {
            onDismiss()
            onImportFromPicker()
          },
          modifier = Modifier.weight(1f),
        ) {
          Icon(Icons.Default.CloudDownload, contentDescription = null, modifier = Modifier.size(16.dp))
          Spacer(Modifier.width(4.dp))
          Text("ZIPから復元")
        }
      }
      OutlinedButton(
        onClick = {
          onDismiss()
          onImportPdfFromPicker()
        },
        modifier = Modifier.fillMaxWidth(),
      ) {
        Icon(Icons.Default.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(6.dp))
        Text("Google Drive / 端末から PDF を読み込む")
      }

      OutlinedButton(
        onClick = onSetupSafAutoBackup,
        modifier = Modifier.fillMaxWidth(),
      ) {
        Icon(Icons.Default.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(6.dp))
        Text(
          if (uiState.settings.autoBackupTreeUri.isNotBlank()) {
            "SAF自動バックアップ先を変更（設定済み）"
          } else {
            "SAF 自動保存フォルダを設定"
          },
        )
      }

      HorizontalDivider()

      val isDriveConnected = uiState.settings.isGoogleDriveLinked || uiState.settings.googleDriveAccessToken.isNotBlank()
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Text("従来のDrive同期・資料取込（Google連携）", style = MaterialTheme.typography.labelLarge)
        if (isDriveConnected) {
          Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Icon(Icons.Default.CloudDone, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
            Text("連携済み", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
          }
        }
      }

      if (!isDriveConnected) {
        Text(
          text = "1タップで Google アカウントと連携すると、「MyNote_Backups」への手動同期と Google ドキュメント・スライドの PDF 変換取込が使えます。",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Button(
          enabled = !uiState.isDriveBusy,
          onClick = onConnectDrive,
          modifier = Modifier.fillMaxWidth(),
        ) {
          Icon(Icons.Default.CloudSync, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(Modifier.width(6.dp))
          Text("Googleドライブと連携")
        }
      } else {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
          Button(
            enabled = !uiState.isDriveBusy,
            onClick = onSyncApiNow,
            modifier = Modifier.weight(1f),
          ) {
            Text("クラウドへ今すぐ同期")
          }
          OutlinedButton(
            enabled = !uiState.isDriveBusy,
            onClick = onRefreshApiFiles,
          ) {
            Icon(Icons.Default.Refresh, contentDescription = "更新", modifier = Modifier.size(18.dp))
          }
          TextButton(
            enabled = !uiState.isDriveBusy,
            onClick = onDisconnectDrive,
          ) {
            Text("連携解除")
          }
        }
        if (uiState.isDriveBusy) {
          Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
            Text("Google Drive と通信中...", style = MaterialTheme.typography.bodySmall)
          }
        }
        if (uiState.driveFiles.isNotEmpty()) {
          Text("クラウド上のバックアップ", style = MaterialTheme.typography.labelMedium)
          LazyColumn(
            modifier = Modifier
              .fillMaxWidth()
              .heightIn(max = 160.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            items(uiState.driveFiles, key = { it.id }) { file ->
              Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
              ) {
                Row(
                  modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Column(modifier = Modifier.weight(1f)) {
                    Text(file.name, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
                    val kb = (file.sizeBytes / 1024L).coerceAtLeast(1L)
                    Text("${file.modifiedTime.take(16).replace('T', ' ')} ・ ${kb}KB", style = MaterialTheme.typography.labelSmall)
                  }
                  TextButton(
                    enabled = !uiState.isDriveBusy,
                    onClick = { onRestoreApiFile(file) },
                  ) { Text("復元") }
                }
              }
            }
          }
        }
        if (uiState.driveDocsToImport.isNotEmpty()) {
          Text("Googleドキュメント / スライド / PDF 取込", style = MaterialTheme.typography.labelMedium)
          LazyColumn(
            modifier = Modifier
              .fillMaxWidth()
              .heightIn(max = 160.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            items(uiState.driveDocsToImport, key = { "doc_${it.id}" }) { docFile ->
              Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f),
              ) {
                Row(
                  modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Text(
                    text = docFile.name,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                  )
                  TextButton(
                    enabled = !uiState.isDriveBusy,
                    onClick = { onImportDriveDoc(docFile) },
                  ) { Text("PDF取込") }
                }
              }
            }
          }
        }
      }

      Spacer(Modifier.height(12.dp))
    }
  }
}

private data class CreateNotebookRequest(
  val title: String,
  val mode: NotebookMode,
  val template: PaperTemplate,
  val coverColorHex: Long,
  val paperSize: PaperSize,
  val paperOrientation: PaperOrientation,
  val paperBackgroundColorHex: Long,
  val paperTexture: PaperTexture,
  val coverStyle: CoverStyle,
  val tags: List<String>,
  val coverPhotoUri: Uri?,
  val aiGeneratedCoverBytes: ByteArray?,
)

@Composable
private fun CreateNotebookDialog(
  hasApiKey: Boolean,
  isGeneratingCover: Boolean,
  onGenerateAiCover: (String, (ByteArray) -> Unit) -> Unit,
  onDismiss: () -> Unit,
  onCreate: (CreateNotebookRequest) -> Unit,
) {
  var title by remember { mutableStateOf("") }
  var tagsCsv by remember { mutableStateOf("") }
  var mode by remember { mutableStateOf(NotebookMode.PAGED) }
  val paperPrefs = androidx.compose.ui.platform.LocalContext.current.getSharedPreferences("new_paper", 0)
  val recentPaper = remember { PaperTemplate.entries.find { it.name == paperPrefs.getString("template", "") } }
  var template by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(recentPaper ?: PaperTemplate.GRID) }
  var paperSize by remember { mutableStateOf(PaperSize.A4) }
  var orientation by remember { mutableStateOf(PaperOrientation.PORTRAIT) }
  var paperBgColor by remember { mutableLongStateOf(PAPER_BG_COLOR_PRESETS.first()) }
  var paperTexture by remember { mutableStateOf(PaperTexture.PLAIN) }
  var coverStyle by remember { mutableStateOf(CoverStyle.FIRST_PAGE_THUMBNAIL) }
  var coverColor by remember { mutableLongStateOf(COVER_COLOR_PRESETS.first()) }
  var coverPhotoUri by remember { mutableStateOf<Uri?>(null) }
  var aiCoverBytes by remember { mutableStateOf<ByteArray?>(null) }
  var aiCoverPrompt by remember { mutableStateOf("") }

  val photoLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
    if (uri != null) {
      coverPhotoUri = uri
      aiCoverBytes = null
      coverStyle = CoverStyle.PHOTO
    }
  }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("新規ノート作成") },
    text = {
      Column(
        modifier = Modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        OutlinedTextField(
          value = title,
          onValueChange = { title = it },
          label = { Text("ノートタイトル") },
          placeholder = { Text("新しいノート") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
          value = tagsCsv,
          onValueChange = { tagsCsv = it },
          label = { Text("タグ（任意・カンマ区切り）") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )

        Text("ノート形式", style = MaterialTheme.typography.labelLarge)
        Row(
          modifier = Modifier.horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          NotebookMode.entries.forEach { m ->
            FilterChip(
              selected = mode == m,
              onClick = { mode = m },
              label = { Text(m.displayName) },
            )
          }
        }

        OptionSection("用紙", "${paperSize.displayName}・${orientation.displayName}・${template.displayName}") {
          Text("用紙サイズ・向き", style = MaterialTheme.typography.labelLarge)
          Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            PaperSize.entries.forEach { sz ->
              FilterChip(
                selected = paperSize == sz,
                onClick = { paperSize = sz },
                label = { Text(sz.displayName) },
              )
            }
            PaperOrientation.entries.forEach { ori ->
              FilterChip(
                selected = orientation == ori,
                onClick = { orientation = ori },
                label = { Text(ori.displayName) },
              )
            }
          }

          Text("用紙テンプレート", style = MaterialTheme.typography.labelLarge)
          Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            PaperTemplate.entries.forEach { t ->
              FilterChip(
                selected = template == t,
                onClick = { template = t },
                label = { Text(t.displayName) },
              )
            }
          }

          Text("用紙の質感・背景色", style = MaterialTheme.typography.labelLarge)
          Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            PaperTexture.entries.forEach { tex ->
              FilterChip(
                selected = paperTexture == tex,
                onClick = { paperTexture = tex },
                label = { Text(tex.displayName) },
              )
            }
          }
          Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            PAPER_BG_COLOR_PRESETS.forEach { bg ->
              com.mynote.app.ui.ColorChoice(bg, paperBgColor == bg) { paperBgColor = bg }
            }
          }
        }
        OptionSection("表紙", coverStyle.displayName) {
          Text(when (coverStyle) {
            CoverStyle.FIRST_PAGE_THUMBNAIL -> "1ページ目を表紙にします。白紙でも用紙の色や罫線を表示します。ロック中は非表示です。"
            CoverStyle.PHOTO -> if (coverPhotoUri == null && aiCoverBytes == null) "「写真を表紙に」から写真を選んでください" else "写真を表紙にします"
            else -> "表紙デザインと色"
          }, style = MaterialTheme.typography.labelLarge)
          Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            CoverStyle.entries.sortedBy { it != CoverStyle.FIRST_PAGE_THUMBNAIL }.forEach { st ->
              FilterChip(
                selected = coverStyle == st,
                onClick = { coverStyle = st },
                label = { Text(st.displayName) },
              )
            }
          }
          Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            COVER_COLOR_PRESETS.forEach { hex ->
              com.mynote.app.ui.ColorChoice(hex, coverColor == hex) { coverColor = hex }
            }
          }

          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { photoLauncher.launch(arrayOf("image/*")) }) {
              Text(if (coverPhotoUri != null) "写真変更済み" else "写真を表紙に")
            }
            if (hasApiKey) {
              OutlinedButton(
                enabled = !isGeneratingCover,
                onClick = {
                  val p = aiCoverPrompt.ifBlank { title.ifBlank { "新しいノート" } }
                  onGenerateAiCover(p) { bytes ->
                    aiCoverBytes = bytes
                    coverPhotoUri = null
                    coverStyle = CoverStyle.PHOTO
                  }
                },
              ) {
                Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text(if (isGeneratingCover) "生成中..." else "AI表紙生成")
              }
            }
          }
          if (hasApiKey) {
            OutlinedTextField(
              value = aiCoverPrompt,
              onValueChange = { aiCoverPrompt = it },
              label = { Text("AI表紙プロンプト（任意）") },
              singleLine = true,
              modifier = Modifier.fillMaxWidth(),
            )
          }
          aiCoverBytes?.let { bytes ->
            val previewKey = "aicover:${bytes.size}:${bytes.contentHashCode()}"
            val preview by produceState<ImageBitmap?>(
              initialValue = UiBitmapCache.getCached(previewKey),
              previewKey,
            ) {
              value = UiBitmapCache.loadByteArrayBitmap(previewKey, bytes)
            }
            preview?.let { bmp ->
              Image(
                bitmap = bmp,
                contentDescription = "AI生成表紙",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                  .fillMaxWidth()
                  .height(80.dp)
                  .clip(RoundedCornerShape(10.dp)),
              )
            }
          }
        }
      }
    },
    confirmButton = {
      val parsedTags = tagsCsv.split(",", "、", " ").map { it.trim() }.filter { it.isNotEmpty() }.distinct()
      TextButton(
        enabled = coverStyle != CoverStyle.PHOTO || coverPhotoUri != null || aiCoverBytes != null,
        onClick = {
          paperPrefs.edit().putString("template", template.name).apply()
          onCreate(
            CreateNotebookRequest(
              title = title.trim().ifEmpty { "新しいノート" },
              mode = mode,
              template = template,
              coverColorHex = coverColor,
              paperSize = paperSize,
              paperOrientation = orientation,
              paperBackgroundColorHex = paperBgColor,
              paperTexture = paperTexture,
              coverStyle = coverStyle,
              tags = parsedTags,
              coverPhotoUri = coverPhotoUri.takeIf { coverStyle == CoverStyle.PHOTO },
              aiGeneratedCoverBytes = aiCoverBytes.takeIf { coverStyle == CoverStyle.PHOTO },
            ),
          )
        },
      ) {
        Text("作成して開く")
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text("キャンセル") }
    },
  )
}

@Composable
private fun AppSettingsDialog(
  onFileSync: () -> Unit,
  settings: AppSettings,
  onArrange: () -> Unit,
  availableModels: List<String>,
  customFonts: List<String>,
  isFetchingModels: Boolean,
  kanariaModelState: com.mynote.app.data.KanariaModelState = com.mynote.app.data.KanariaModelState(),
  onDownloadKanaria: () -> Unit = {},
  onCancelKanaria: () -> Unit = {},
  onDeleteKanaria: () -> Unit = {},
  onFetchModels: (String) -> Unit,
  onImportFont: () -> Unit,
  onConnectDrive: () -> Unit,
  onDisconnectDrive: () -> Unit,
  onDismiss: () -> Unit,
  onVerifyPin: suspend (String) -> Boolean,
  onOpenCloudSync: () -> Unit = {},
  onExportPack: () -> Unit = {},
  onImportPack: () -> Unit = {},
  onSaveExamCountdown: (String, Long) -> Unit = { _, _ -> },
  onSave: (updated: AppSettings, newPlainPin: String?, clearPin: Boolean) -> Unit,
) {
  val scope = rememberCoroutineScope()
  var apiKey by remember(settings) { mutableStateOf(settings.geminiApiKey) }
  var model by remember(settings) { mutableStateOf(settings.geminiModel) }
  var imageGenModel by remember(settings) { mutableStateOf(settings.imageGenModel) }
  val defaults = remember { AppSettings() }
  var themePreset by androidx.compose.runtime.saveable.rememberSaveable(settings.themePreset) { mutableStateOf(settings.themePreset) }
  var compact by androidx.compose.runtime.saveable.rememberSaveable(settings.compactHomeListMode) { mutableStateOf(settings.compactHomeListMode) }
  var accentError by remember { mutableStateOf<String?>(null) }
  var accent by androidx.compose.runtime.saveable.rememberSaveable(settings.accentRgb) { mutableStateOf(settings.accentRgb?.let { "%06X".format(it) }.orEmpty()) }
  var currentPin by remember { mutableStateOf("") }
  var newPin by remember { mutableStateOf("") }
  var clearPin by remember { mutableStateOf(false) }
  var pinError by remember { mutableStateOf<String?>(null) }
  var isSaving by remember { mutableStateOf(false) }
  var syncDark by androidx.compose.runtime.saveable.rememberSaveable(settings.syncSmartInversionWithOs) { mutableStateOf(settings.syncSmartInversionWithOs) }
  var finger by androidx.compose.runtime.saveable.rememberSaveable(settings.effectiveFingerMode) { mutableStateOf(settings.effectiveFingerMode) }
  var holdToShape by androidx.compose.runtime.saveable.rememberSaveable(settings.holdToShapeEnabled) { mutableStateOf(settings.holdToShapeEnabled) }
  val oldSnap = if (settings.highlighterAutoHorizontalSnap) 1 else if (settings.autoStraightenHighlighter) 2 else 0
  var snap by androidx.compose.runtime.saveable.rememberSaveable(oldSnap) { mutableStateOf(oldSnap) }
  var scratchOut by androidx.compose.runtime.saveable.rememberSaveable(settings.scratchOutToErase) { mutableStateOf(settings.scratchOutToErase) }
  var drivePdfAutoMirror by androidx.compose.runtime.saveable.rememberSaveable(settings.drivePdfAutoMirror) { mutableStateOf(settings.drivePdfAutoMirror) }
  var laserMs by androidx.compose.runtime.saveable.rememberSaveable(settings.laserDurationMs) { mutableFloatStateOf(settings.laserDurationMs.toFloat()) }

  val hasExistingPin = settings.pinHashSha256 != null
  val modelSuggestions = remember(availableModels) {
    (RECOMMENDED_GEMINI_MODELS + availableModels).distinct()
  }

  var examTitle by androidx.compose.runtime.saveable.rememberSaveable(settings.examCountdownTitle) { mutableStateOf(settings.examCountdownTitle) }
  var examDaysInput by androidx.compose.runtime.saveable.rememberSaveable(settings.examCountdownDateMs) {
    mutableStateOf(
      com.mynote.app.data.examDays(settings.examCountdownDateMs, System.currentTimeMillis()).takeIf { it >= 0 }?.toString().orEmpty(),
    )
  }
  var discard by remember { mutableStateOf(false) }
  val dirty = themePreset != settings.themePreset || compact != settings.compactHomeListMode ||
    accent != settings.accentRgb?.let { "%06X".format(it) }.orEmpty() || newPin.isNotEmpty() || clearPin ||
    syncDark != settings.syncSmartInversionWithOs || finger != settings.effectiveFingerMode ||
    holdToShape != settings.holdToShapeEnabled || snap != oldSnap ||
    scratchOut != settings.scratchOutToErase || drivePdfAutoMirror != settings.drivePdfAutoMirror ||
    laserMs.toLong() != settings.laserDurationMs || apiKey != settings.geminiApiKey ||
    model != settings.geminiModel || imageGenModel != settings.imageGenModel ||
    examTitle != settings.examCountdownTitle || examDaysInput != com.mynote.app.data.examDays(
      settings.examCountdownDateMs, System.currentTimeMillis()).takeIf { it >= 0 }?.toString().orEmpty()
  fun leaveSettings() { if (!isSaving) { if (dirty) discard = true else onDismiss() } }
  if (discard) AlertDialog(onDismissRequest = { discard = false }, title = { Text("未保存の変更を破棄しますか？") },
    confirmButton = { TextButton(onDismiss) { Text("破棄") } },
    dismissButton = { TextButton({ discard = false }) { Text("編集を続ける") } })
  AlertDialog(
    onDismissRequest = ::leaveSettings,
    title = { Column { Text("MyNote 設定")
      Text(accentError ?: pinError ?: if (dirty) "変更あり　保存で反映" else "この画面の変更は保存で反映", style = MaterialTheme.typography.bodySmall, color = if (accentError != null || pinError != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant) } },
    text = {
      Column(
        modifier = Modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        OutlinedButton(onFileSync,Modifier.fillMaxWidth()) { Text("1ファイル同期") }
        TextButton(onClick = onArrange) { Text("ホームの表示・フォルダの順序") }
        OptionSection("ペンと指の操作", "描画・図形補正・レーザー") {
          Text("ペン使用時の指の動作")
          androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            com.mynote.app.data.FingerTouchMode.entries.forEach { mode ->
              androidx.compose.material3.FilterChip(finger == mode, { finger = mode }, label = { Text(mode.displayName) })
            }
          }
          com.mynote.app.ui.editor.DefaultSwitch("長押し自動図形認識 (Hold-to-Shape)", holdToShape, defaults.holdToShapeEnabled) { holdToShape = !holdToShape }
          com.mynote.app.ui.editor.MarkerSnap(snap) { snap = it }
          com.mynote.app.ui.editor.DefaultSwitch("スクラッチアウト（塗りつぶし消去）", scratchOut, defaults.scratchOutToErase) { scratchOut = !scratchOut }

          Column {
            Text("レーザーポインター残光時間: ${(laserMs / 1000f * 10).roundToInt() / 10f}秒")
            Slider(value = laserMs, onValueChange = { laserMs = it }, valueRange = 500f..4000f)
            com.mynote.app.ui.editor.ResetSetting("残光時間", laserMs != defaults.laserDurationMs.toFloat()) {
              laserMs = defaults.laserDurationMs.toFloat()
            }
          }

        }
        OptionSection("画面とフォント", themePreset.displayName, error = accentError) {
          com.mynote.app.ui.theme.MyNoteTheme(themePreset = themePreset, accentRgb = accent.accentValue()) {
            Surface(color = MaterialTheme.colorScheme.primaryContainer, shape = MaterialTheme.shapes.medium) {
              Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("MyNote", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                Surface(color = MaterialTheme.colorScheme.primary, shape = MaterialTheme.shapes.small) {
                  Text(themePreset.displayName, Modifier.padding(8.dp), style = MaterialTheme.typography.labelMedium)
                }
              }
            }
          }
          Text("アプリ着せ替えテーマ", style = MaterialTheme.typography.labelLarge)
          if (themePreset != AppThemePreset.TEAL || accent.isNotEmpty()) TextButton({ themePreset = AppThemePreset.TEAL; accent = ""; accentError = null }) { Text("テーマを初期値に戻す") }
          Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            AppThemePreset.entries.forEach { preset ->
              FilterChip(
                selected = themePreset == preset,
                onClick = { themePreset = preset; accent = ""; accentError = null },
                label = { Text(preset.displayName, style = MaterialTheme.typography.labelSmall) },
              )
            }
          }
          if (themePreset != AppThemePreset.EINK_HIGH_CONTRAST) AccentPicker(accent) { accent = it; accentError = null }
          com.mynote.app.ui.editor.PaperContrastSamples()
          com.mynote.app.ui.editor.DefaultSwitch("原稿の明暗を端末に合わせて反転（アプリのテーマは維持）", syncDark, defaults.syncSmartInversionWithOs) { syncDark = !syncDark }
          com.mynote.app.ui.editor.DefaultSwitch("コンパクト一覧表示", compact, defaults.compactHomeListMode) { compact = !compact }
          OutlinedButton(onClick = onImportFont, modifier = Modifier.fillMaxWidth()) {
            Text("カスタムフォント読込 (.ttf/.otf) — ${customFonts.size}件")
          }
        }
        OptionSection("ノートのロック", if (hasExistingPin) "PIN設定済み" else "PIN未設定", error = pinError) {
          if (hasExistingPin) {
            OutlinedTextField(
              value = currentPin,
              onValueChange = {
                if (it.length <= 12 && it.all(Char::isDigit)) {
                  currentPin = it
                  pinError = null
                }
              },
              label = { Text("現在のPIN（PIN変更・削除時に必須）") },
              visualTransformation = PasswordVisualTransformation(),
              singleLine = true,
              isError = pinError != null,
              modifier = Modifier.fillMaxWidth(),
            )
          }

          OutlinedTextField(
            value = newPin,
            onValueChange = {
              if (it.length <= 12 && it.all(Char::isDigit)) {
                newPin = it
                pinError = null
              }
            },
            label = {
              Text(if (hasExistingPin) "PIN変更（4〜12桁・空欄で維持）" else "新規PIN設定（4〜12桁）")
            },
            visualTransformation = PasswordVisualTransformation(),
            singleLine = true,
            isError = pinError != null,
            modifier = Modifier.fillMaxWidth(),
          )
          if (hasExistingPin) {
            Row(verticalAlignment = Alignment.CenterVertically) {
              Text("設定済みPINを削除", modifier = Modifier.weight(1f))
              Switch(
                checked = clearPin,
                onCheckedChange = {
                  clearPin = it
                  pinError = null
                },
              )
            }
          }
        }
        OptionSection("ファイルと同期", "連携・ファイル操作はすぐ反映") {
          val isDriveLinked = settings.isGoogleDriveLinked || settings.googleDriveAccessToken.isNotBlank()
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text("Google Drive 連携（従来方式）", style = MaterialTheme.typography.labelLarge)
              Text(
                text = if (isDriveLinked) "連携済み（自動更新・同期/資料取込有効）" else "未連携（1タップで連携可能）",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            if (isDriveLinked) {
              TextButton(onClick = onDisconnectDrive) { Text("解除") }
            } else {
              FilledTonalButton(onClick = onConnectDrive) { Text("連携する") }
            }
          }
          com.mynote.app.ui.editor.DefaultSwitch("終了時にDriveのPDFを自動更新（答えを隠す）", drivePdfAutoMirror, defaults.drivePdfAutoMirror) { drivePdfAutoMirror = !drivePdfAutoMirror }
          FilledTonalButton(onClick = onOpenCloudSync, modifier = Modifier.fillMaxWidth()) {
            Text("ほかの端末と同期（フォルダ・WebDAV・NAS）")
          }
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            OutlinedButton(onClick = onExportPack, modifier = Modifier.weight(1f)) {
              Text("素材を渡す (.mynotepack)", style = MaterialTheme.typography.labelSmall)
            }
            OutlinedButton(onClick = onImportPack, modifier = Modifier.weight(1f)) {
              Text("素材を取り込む", style = MaterialTheme.typography.labelSmall)
            }
          }
        }
        OptionSection("試験日までのカウントダウン", "ホーム画面のウィジェット") {
          OutlinedTextField(
            value = examTitle,
            onValueChange = { examTitle = it },
            label = { Text("試験・資格カウントダウン名（例: 共通テスト）") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
          )
          val today = java.time.LocalDate.now()
          val day = today.plusDays(examDaysInput.toLongOrNull() ?: 0L)
          val dateContext = androidx.compose.ui.platform.LocalContext.current
          Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(examDaysInput, { if (it.length <= 4 && it.all(Char::isDigit)) examDaysInput = it },
              label = { Text("残り日数") }, singleLine = true, modifier = Modifier.weight(1f))
            TextButton({
              android.app.DatePickerDialog(dateContext, { _, y, m, d ->
                examDaysInput = java.time.temporal.ChronoUnit.DAYS.between(today,
                  java.time.LocalDate.of(y, m + 1, d)).coerceAtLeast(0).toString()
              }, day.year, day.monthValue - 1, day.dayOfMonth).apply {
                datePicker.minDate = com.mynote.app.data.examTarget(0, System.currentTimeMillis())
              }.show()
            }) { Text(if (examDaysInput.isEmpty()) "試験日を選ぶ" else if (day == today) "今日" else day.toString()) }
          }
          TextButton({ examTitle = ""; examDaysInput = "" }) { Text("カウントダウンを解除") }
        }
        OptionSection("文字起こし", "モデルの取得・削除はすぐ反映") {
          Text("オフライン日本語文字起こし（Kanaria v1.0）", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
          val totalMb = (kanariaModelState.totalBytes / (1024f * 1024f)).roundToInt()
          val downloadedMb = (kanariaModelState.downloadedBytes / (1024f * 1024f)).roundToInt()
          val installedMb = (kanariaModelState.installedBytes / (1024f * 1024f)).roundToInt()
          Text(
            text = "Parakeet Kanaria v1.0 (INT8) + Silero VAD ・ Apache 2.0 ・ 約${totalMb}MB ・ 音声をクラウド送信せず端末内のみで文字起こし",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          when {
            kanariaModelState.isDownloading -> {
              Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                LinearProgressIndicator(
                  progress = { kanariaModelState.progressFraction },
                  modifier = Modifier.fillMaxWidth(),
                )
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                  Text(
                    text = "ダウンロード中: ${kanariaModelState.currentFileName} (${downloadedMb}/${totalMb} MB)",
                    style = MaterialTheme.typography.labelSmall,
                  )
                  TextButton(onClick = onCancelKanaria) {
                    Text("キャンセル")
                  }
                }
              }
            }
            kanariaModelState.isInstalled -> {
              Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
              ) {
                Text(
                  text = "インストール済み（${installedMb} MB）・オフライン利用可能",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.primary,
                  modifier = Modifier.weight(1f),
                )
                OutlinedButton(onClick = onDeleteKanaria) {
                  Text("削除", color = MaterialTheme.colorScheme.error)
                }
              }
            }
            else -> {
              kanariaModelState.errorMessage?.let { err ->
                Text(err, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
              }
              FilledTonalButton(onClick = onDownloadKanaria, modifier = Modifier.fillMaxWidth()) {
                Text("Kanaria v1.0 モデルをダウンロード（約${totalMb} MB）")
              }
            }
          }

        }
        OptionSection("AI設定", "Gemini・画像生成") {
          OutlinedTextField(
            value = apiKey,
            onValueChange = { apiKey = it.trim() },
            label = { Text("Gemini API キー（AI機能用）") },
            visualTransformation = PasswordVisualTransformation(),
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
          )
          Text("Gemini モデル選択（テキスト・Vision・音声）", style = MaterialTheme.typography.labelLarge)
          Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            modelSuggestions.forEach { candidate ->
              FilterChip(
                selected = model == candidate,
                onClick = { model = candidate },
                label = { Text(candidate, style = MaterialTheme.typography.labelSmall) },
              )
            }
          }
          OutlinedTextField(
            value = model,
            onValueChange = { model = it.trim() },
            label = { Text("Gemini モデル名") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
          )
          OutlinedButton(
            enabled = !isFetchingModels && apiKey.isNotBlank(),
            onClick = { onFetchModels(apiKey) },
            modifier = Modifier.fillMaxWidth(),
          ) {
            if (isFetchingModels) {
              CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
              Spacer(Modifier.width(6.dp))
            }
            Text("APIから利用可能な最新モデルを取得")
          }

          Text("Nano Banana 画像生成モデル", style = MaterialTheme.typography.labelLarge)
          Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            RECOMMENDED_IMAGE_GEN_MODELS.forEach { candidate ->
              FilterChip(
                selected = imageGenModel == candidate,
                onClick = { imageGenModel = candidate },
                label = { Text(candidate, style = MaterialTheme.typography.labelSmall) },
              )
            }
          }

        }
      }
    },
    confirmButton = {
      TextButton(
        enabled = !isSaving,
        onClick = {
          if (accent.isNotEmpty() && accent.accentValue() == null) {
            accentError = "色を6桁で指定してください"
            return@TextButton
          }
          val wantsPinChange = clearPin || newPin.isNotEmpty()
          if (!clearPin && newPin.isNotEmpty() && newPin.length < 4) {
            pinError = "PINは4〜12桁で入力してください"
            return@TextButton
          }
          val baseUpdated = settings.copy(
            examCountdownTitle = examTitle.trim(),
            examCountdownDateMs = examDaysInput.toLongOrNull()?.let { com.mynote.app.data.examTarget(it, System.currentTimeMillis()) } ?: 0L,
            geminiApiKey = apiKey,
            geminiModel = model.ifBlank { RECOMMENDED_GEMINI_MODELS.first() },
            imageGenModel = imageGenModel.ifBlank { RECOMMENDED_IMAGE_GEN_MODELS.first() },
            themePreset = themePreset,
            accentRgb = accent.accentValue(),
            compactHomeListMode = compact,
            syncSmartInversionWithOs = syncDark,
            stylusOnlyDrawing = finger != com.mynote.app.data.FingerTouchMode.DRAW,
            fingerTouchMode = finger,
            holdToShapeEnabled = holdToShape,
            autoStraightenHighlighter = snap == 2, highlighterAutoHorizontalSnap = snap == 1,
            scratchOutToErase = scratchOut,
            drivePdfAutoMirror = drivePdfAutoMirror,
            laserDurationMs = laserMs.toLong(),
          )
          if (hasExistingPin && wantsPinChange) {
            if (currentPin.isEmpty()) {
              pinError = "現在のPINを入力してください"
              return@TextButton
            }
            isSaving = true
            scope.launch {
              val ok = onVerifyPin(currentPin)
              isSaving = false
              if (ok) {
                onSave(baseUpdated, newPin.takeIf { !clearPin && it.length >= 4 }, clearPin)
              } else {
                pinError = "現在のPINが一致しません"
              }
            }
          } else {
            onSave(baseUpdated, newPin.takeIf { !clearPin && it.length >= 4 }, false)
          }
        },
      ) { Text("保存") }
    },
    dismissButton = {
      TextButton(enabled = !isSaving, onClick = ::leaveSettings) { Text("キャンセル") }
    },
  )
}

@Composable
private fun PinUnlockDialog(
  title: String,
  confirmLabel: String,
  onDismiss: () -> Unit,
  onBiometricSuccess: () -> Unit = {},
  onVerify: suspend (String) -> Boolean,
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  var pin by remember { mutableStateOf("") }
  var error by remember { mutableStateOf(false) }
  var bioError by remember { mutableStateOf<String?>(null) }
  var isVerifying by remember { mutableStateOf(false) }
  val canBio = remember(context) { com.mynote.app.data.BiometricUnlockHelper.canAuthenticate(context) }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(title) },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
          value = pin,
          onValueChange = {
            if (it.length <= 12 && it.all(Char::isDigit)) {
              pin = it
              error = false
            }
          },
          label = { Text("4〜12桁のPIN") },
          visualTransformation = PasswordVisualTransformation(),
          isError = error,
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
        if (canBio) {
          FilledTonalButton(
            onClick = {
              com.mynote.app.data.BiometricUnlockHelper.promptUnlock(
                context = context,
                title = title,
                onSuccess = onBiometricSuccess,
                onFallbackOrError = { msg -> bioError = msg },
              )
            },
            modifier = Modifier.fillMaxWidth(),
          ) {
            Text("指紋・顔認証で解除")
          }
        }
        bioError?.let {
          Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.labelSmall)
        }
        if (error) {
          Text("PINが一致しません", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.labelSmall)
        }
      }
    },
    confirmButton = {
      TextButton(
        enabled = !isVerifying && pin.isNotEmpty(),
        onClick = {
          isVerifying = true
          scope.launch {
            val ok = onVerify(pin)
            isVerifying = false
            if (!ok) error = true
          }
        },
      ) { Text(confirmLabel) }
    },
    dismissButton = {
      TextButton(enabled = !isVerifying, onClick = onDismiss) { Text("キャンセル") }
    },
  )
}

@Composable
private fun RenameNotebookDialog(
  currentTitle: String,
  onDismiss: () -> Unit,
  onConfirm: (String) -> Unit,
) {
  var text by remember(currentTitle) { mutableStateOf(currentTitle) }
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("ノート名を変更") },
    text = {
      OutlinedTextField(
        value = text,
        onValueChange = { text = it },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
      )
    },
    confirmButton = {
      TextButton(onClick = { onConfirm(text) }) { Text("保存") }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text("キャンセル") }
    },
  )
}

@Composable
internal fun CreateNoteButton(create: () -> Unit) {
  androidx.compose.material3.FloatingActionButton(
    onClick = create, modifier = Modifier.testTag("create_fab").size(60.dp),
    shape = RoundedCornerShape(18.dp), containerColor = MaterialTheme.colorScheme.primary,
  ) { Icon(Icons.Default.Add, "作成", Modifier.size(30.dp)) }
}
@Composable
internal fun OptionSection(
  title: String, summary: String, error: String? = null, content: @Composable () -> Unit,
) {
  var expanded by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
  val requester = remember { androidx.compose.foundation.relocation.BringIntoViewRequester() }
  LaunchedEffect(error) {
    if (error != null) {
      expanded = true
      androidx.compose.runtime.withFrameNanos { }
      requester.bringIntoView()
    }
  }
  val open = expanded
  Surface(onClick = { expanded = !open }, shape = RoundedCornerShape(14.dp),
    color = if (open) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
    modifier = Modifier.fillMaxWidth().bringIntoViewRequester(requester)) {
    Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
      Column(Modifier.weight(1f)) {
        Text(title, style = MaterialTheme.typography.titleSmall)
        Text(error ?: summary, style = MaterialTheme.typography.bodySmall,
          color = if (error != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)
      }
      Icon(if (open) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
        contentDescription = if (open) "閉じる" else "開く")
    }
  }
  if (open) content()
}
