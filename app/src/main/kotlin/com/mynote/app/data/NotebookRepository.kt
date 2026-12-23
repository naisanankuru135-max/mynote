package com.mynote.app.data

import kotlinx.coroutines.ensureActive
import android.content.Context
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.DocumentsContract
import androidx.core.net.toUri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.decodeFromStream
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.time.LocalDate
import java.util.Base64
import java.util.Date
import java.util.Locale
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

class EmptyBackupException(message: String) : IOException(message)

data class BackupMergeReport(
  val addedNotebooks: Int = 0,
  val updatedNotebooks: Int = 0,
  val deletedNotebooks: Int = 0,
  val mergedFolders: Int = 0,
  val deletedFolders: Int = 0,
  val localHasNewerOrExtraData: Boolean = false,
  val remoteWasEmpty: Boolean = false,
  val savedLocalCopies: Int = 0,
) {
  val recoveryNotice: String
    get() = if (savedLocalCopies == 0) "" else "同期前の端末版${savedLocalCopies}冊はゴミ箱から復元できます。"
}

data class DueTapeItem(
  val notebookId: String,
  val notebookTitle: String,
  val pageIndex: Int,
  val pageId: String,
  val tape: TapeItem,
)

data class CrossNotebookSnippet(
  val notebookId: String,
  val notebookTitle: String,
  val pageIndex: Int,
  val text: String,
)

data class SmartTodoItem(
  val notebookId: String,
  val notebookTitle: String,
  val text: String,
  val pageIndex: Int = 0,
)

data class SmartMediaItem(
  val notebookId: String,
  val notebookTitle: String,
  val pageIndex: Int,
  val fileName: String,
)

data class SmartAudioItem(
  val notebookId: String,
  val notebookTitle: String,
  val clip: AudioClipMeta,
)

data class SmartBookmarkItem(
  val notebookId: String,
  val notebookTitle: String,
  val bookmark: ExcerptBookmark,
)

data class SmartAccessBundle(
  val recent:List<NotebookMeta> = emptyList(),
  val updated:Map<String,Long> = emptyMap(),
  val todos: List<SmartTodoItem> = emptyList(),
  val photos: List<SmartMediaItem> = emptyList(),
  val audios: List<SmartAudioItem> = emptyList(),
  val bookmarks: List<SmartBookmarkItem> = emptyList(),
)

/**
 * Local-first storage repository saving notebook manifests, per-layer stroke binaries,
 * page objects, PDFs, audio recordings, and user preferences under `filesDir/mynote/`.
 */
interface NotebookRepository {
  fun damagedPage(id:String):String? = null
  val damagedBooks: Flow<Set<String>> get() = kotlinx.coroutines.flow.flowOf(emptySet())
  suspend fun salvage(id: String): NotebookMeta? = null
  val notebooks: Flow<List<NotebookMeta>>
  val trashedNotebooks: Flow<List<NotebookMeta>>
  val folders: Flow<List<NotebookFolder>>
  val settings: Flow<AppSettings>

  suspend fun refreshNotebooks()
  suspend fun createNotebook(
    title: String,
    mode: NotebookMode,
    template: PaperTemplate,
    coverColorHex: Long,
    folderId: String? = null,
    paperSize: PaperSize = PaperSize.A4,
    paperOrientation: PaperOrientation = PaperOrientation.PORTRAIT,
    paperBackgroundColorHex: Long = 0xFFFFFEFBL,
    paperTexture: PaperTexture = PaperTexture.PLAIN,
    coverStyle: CoverStyle = CoverStyle.FIRST_PAGE_THUMBNAIL,
    tags: List<String> = emptyList(),
    pageCount: Int = 1,
    includeCover: Boolean = false,
  ): NotebookMeta

  suspend fun importPdfNotebook(
    context: Context,
    pdfUri: Uri,
    title: String,
    coverColorHex: Long = COVER_COLOR_PRESETS[0],
    folderId: String? = null,
  ): NotebookMeta?

  suspend fun importPdfFileNotebook(
    pdfFile: File,
    title: String,
    coverColorHex: Long = COVER_COLOR_PRESETS[0],
    folderId: String? = null,
  ): NotebookMeta?

  suspend fun createFolder(
    name: String,
    colorHex: Long = COVER_COLOR_PRESETS[0],
    parentId: String? = null,
    iconEmoji: String = "📁",
  ): NotebookFolder
  suspend fun reviseEmptyFolder(original:NotebookFolder,parent:String?,remove:Boolean):Boolean=false
  suspend fun renameFolder(folderId: String, newName: String)
  suspend fun updateFolderStyle(folderId: String, name: String, colorHex: Long, iconEmoji: String)
  suspend fun deleteFolder(folderId: String)
  suspend fun moveNotebookToFolder(notebookId: String, folderId: String?)
  suspend fun moveNotebooksToFolder(notebookIds: Set<String>, folderId: String?)

  suspend fun updateNotebookTags(notebookId: String, tags: List<String>)
  suspend fun updateNotebookCover(
    notebookId: String,
    coverColorHex: Long,
    coverStyle: CoverStyle,
    coverImageFileName: String?,
  )

  suspend fun moveToTrash(notebookId: String)
  suspend fun restoreFromTrash(notebookId: String)
  suspend fun deletePermanently(notebookId: String)
  suspend fun emptyTrash()
  suspend fun togglePin(notebookId: String)
  suspend fun toggleLock(notebookId: String)
  suspend fun renameNotebook(notebookId: String, newTitle: String)

  suspend fun loadNotebookDocument(notebookId: String): NotebookDocument?
  suspend fun saveNotebookDocument(document: NotebookDocument)
  suspend fun saveEditorSnapshot(base:NotebookDocument?,edit:NotebookDocument) = saveNotebookDocument(edit)
  suspend fun copyPageAssets(notebookId: String, sourcePage: PageMeta, targetPage: PageMeta)
  suspend fun buildCombinedStudyNotebook(
    title: String,
    selections: List<Pair<String, List<Int>>>,
    coverColorHex: Long = COVER_COLOR_PRESETS[1],
  ): NotebookMeta?

  suspend fun loadLayerStrokes(notebookId: String, pageId: String, layerId: String): List<TimedStroke>
  suspend fun saveLayerStrokes(
    notebookId: String,
    pageId: String,
    layerId: String,
    strokes: List<TimedStroke>,
  )

  suspend fun checkpointInk(notebookId: String, pageId: String, layerId: String, strokes: List<TimedStroke>) =
    saveLayerStrokes(notebookId, pageId, layerId, strokes)
  suspend fun flushInk() {}
  suspend fun captureVersion(id: String) = SnapshotHistoryManager.createSnapshot(getNotebookDir(id), reason = "手動保存")
  suspend fun versionCopy(id:String,version:String):NotebookMeta?=null
  suspend fun restoreVersion(id: String, version: String) = SnapshotHistoryManager.restoreSnapshotInPlace(getNotebookDir(id), version)

  suspend fun loadPageObjects(notebookId: String, pageId: String): PageObjects
  suspend fun savePageObjects(notebookId: String, pageId: String, objects: PageObjects)
  suspend fun flushPageObjects(notebookId:String,pageId:String,objects:PageObjects) = savePageObjects(notebookId,pageId,objects)
  suspend fun pruneOrphanMediaFiles(notebookId: String, minAgeMs: Long = 60_000L): Int

  fun getPdfFile(notebookId: String): File
  fun getPdfSourceFile(notebookId: String, fileName: String): File
  fun getAudioFile(notebookId: String, fileName: String): File
  fun getMediaFile(notebookId: String, fileName: String): File
  fun getSharedPresetMediaFile(fileName: String): File
  fun resolveMediaFile(notebookId: String, fileName: String): File
  fun getFontDir(): File

  suspend fun loadPenBox(): List<PenSlot>
  suspend fun savePenBox(slots: List<PenSlot>)
  suspend fun loadPenCases(): List<PenCaseProfile>
  suspend fun savePenCases(cases: List<PenCaseProfile>)

  suspend fun loadCustomStamps(): List<CustomStamp>
  suspend fun saveCustomStamps(stamps: List<CustomStamp>)
  suspend fun loadCustomTemplates(): List<CustomTemplateItem>
  suspend fun saveCustomTemplates(templates: List<CustomTemplateItem>)
  suspend fun loadCsvTableStamps(): List<CsvTableStamp>
  suspend fun saveCsvTableStamps(stamps: List<CsvTableStamp>)
  suspend fun loadPaperStylePresets(): List<PaperStylePreset>
  suspend fun savePaperStylePresets(presets: List<PaperStylePreset>)
  suspend fun reviewQueue():List<DueTapeItem> = loadDueFsrsTapes()
  suspend fun changeReview(item:DueTapeItem,next:TapeItem):Boolean = false
  suspend fun loadDueFsrsTapes(nowMs: Long = System.currentTimeMillis()): List<DueTapeItem>
  suspend fun gradeTapeReview(notebookId: String, pageId: String, tapeId: String, remembered: Boolean)
  suspend fun collectCrossNotebookSnippets(query: String, maxSnippets: Int = 24): List<CrossNotebookSnippet>
  suspend fun findMatchingNotebookIds(query: String): Set<String> = emptySet()
  suspend fun matchingPages(query:String,scope:String):Map<String,Int> = emptyMap()
  suspend fun savePdfTextIndex(notebookId: String, pageTexts: Map<Int, String>) {}
  suspend fun loadOrBuildPdfTextIndex(notebookId: String): Map<Int, String> = emptyMap()
  suspend fun loadClipboardHistory(): List<ClipboardEntry>
  suspend fun removeClipboardEntry(id: String) {}
  suspend fun pushClipboardEntry(text: String)
  suspend fun loadStudyStats(): List<DailyStudyMetric>
  suspend fun recordStudyActivity(
    strokesDelta: Int = 0,
    focusMinutesDelta: Int = 0,
    recordingMinutesDelta: Int = 0,
    tapeReviewsDelta: Int = 0,
  )
  suspend fun createQuickStartSampleNotebookIfNeeded(): NotebookMeta?
  suspend fun runSafAutoBackupIfConfigured(context: Context, force: Boolean = false): Boolean

  suspend fun loadSettings(): AppSettings
  suspend fun saveSettings(settings: AppSettings)

  suspend fun exportBackupZip(notebookId: String, outputStream: OutputStream)
  suspend fun exportAllNotebooksZip(outputStream: OutputStream)
  suspend fun importBackupZip(inputStream: InputStream): NotebookMeta?
  suspend fun importBackupOrBundleZip(inputStream: InputStream): List<NotebookMeta>
  suspend fun mergeBackupOrBundleZip(inputStream: InputStream): BackupMergeReport = BackupMergeReport()
  suspend fun hasSyncableContent(): Boolean = false
  suspend fun toggleFolderLock(folderId: String) {}
  suspend fun reorderFolders(ids: List<String>) {}
  suspend fun moveFolderOrder(folderId: String, moveUp: Boolean) {}
  suspend fun saveWebDavPassword(password: String) {}
  suspend fun loadWebDavPassword(): String = ""
  suspend fun loadQuizHistory(notebookId: String? = null): List<QuizAttemptRecord> = emptyList()
  suspend fun saveQuizAttempt(record: QuizAttemptRecord) {}
  suspend fun exportAllAudioToZip(notebookId: String, outputStream: OutputStream) {}
  suspend fun createDigitalDiaryNotebook(
    plan: DigitalDiaryGenerator.GeneratedDiaryPlan,
    coverColorHex: Long = COVER_COLOR_PRESETS.first(),
    folderId: String? = null,
  ): NotebookMeta? = null
  suspend fun copyPageToNotebook(sourceNotebookId: String, sourcePageId: String, targetNotebookId: String): Boolean = false
  suspend fun collectSmartAccessBundle(): SmartAccessBundle = SmartAccessBundle()
  fun getNotebookDir(notebookId: String): File = File(File(""), notebookId)
  suspend fun listNotebooks(): List<NotebookMeta> = emptyList()
  suspend fun loadDocument(notebookId: String): NotebookDocument? = loadNotebookDocument(notebookId)
  suspend fun saveDocument(document: NotebookDocument) = saveNotebookDocument(document)
  suspend fun gradeTapeReviewWithRating(notebookId: String, pageId: String, tapeId: String, rating: FsrsRating) {
    gradeTapeReview(notebookId, pageId, tapeId, rating != FsrsRating.AGAIN)
  }
  suspend fun duplicateNotebook(notebookId: String, stripInternalLinks: Boolean = false): NotebookMeta? = null
  suspend fun importCustomFont(context: Context, uri: Uri, displayNameHint: String = ""): String? = null
  suspend fun importOfficeOrEpubAsNotebook(
    context: Context,
    uri: Uri,
    title: String,
    extensionLower: String,
    folderId: String? = null,
    firstSection:Int=1,
    preparedSections:File?=null,
  ): NotebookMeta? = null
  suspend fun createNotebookFromWebClip(urlString: String, folderId: String? = null): Result<NotebookMeta> =
    Result.failure(UnsupportedOperationException())
  suspend fun createNotebookFromMarkdown(title: String, blocks: List<DocumentBlock>, folderId: String? = null): NotebookMeta? = null
}

class FileNotebookRepository(private val rootDir: File) : NotebookRepository {

  private var appContext: Context? = null

  constructor(context: Context) : this(File(context.filesDir, "mynote")) {
    appContext = context.applicationContext
  }

  private val json = Json {
    ignoreUnknownKeys = true
    prettyPrint = false
  }
  private val repairs = File(rootDir,"page-recovery-v7")
  private val blocked = MutableStateFlow(repairs.list()?.toSet().orEmpty())
  override val damagedBooks = blocked.asStateFlow()
  private val affected = java.util.concurrent.ConcurrentHashMap<String,String>()
  override fun damagedPage(id:String)=affected[id]
  private fun damaged(id: String,page:String) {
    affected[id]=page
    blocked.value = blocked.value + id
    runCatching { repairs.mkdirs(); File(repairs,id).writeText(page) }
  }
  private fun writable(id: String) {
    check(id !in blocked.value) { "読み込めない原本を保護しています" }
  }

  private inline fun <reified T> repairCopy(file:File) {
    try { recoverPageWrite<T>(file) } catch (_:kotlinx.serialization.SerializationException) {
      check(File(file.parentFile,file.name+".ready").delete())
    }
  }

  override suspend fun salvage(id: String): NotebookMeta? = withContext(Dispatchers.IO) {
    val (meta,index) = ioMutex.withLock {
      require(id in blocked.value && safeVaultName(id))
      val doc = runCatching {
        readJson<NotebookDocument>(File(rootDir,"unsaved").within("$id.json")).checkedDocument(id)
      }.getOrNull() ?: readDocumentLocked(id) ?: runCatching {
        readJson<NotebookDocument>(File(rootDir,"metadata-history").within("$id.json")).checkedDocument(id)
      }.getOrNull() ?: return@withContext null
      val newId = UUID.randomUUID().toString()
      val dest = File(notebooksDir,newId)
      val copy = doc.meta.copy(id = newId,title = "救出・" + doc.meta.title,
        updatedAtMs = System.currentTimeMillis(), driveSyncedAtMs = 0L)
      try {
        check(File(notebooksDir,id).copyRecursively(dest))
        for (page in doc.pages + doc.deletedPages) {
          val objects = objectsFile(newId,page.id)
          repairCopy<PageObjects>(objects)
          if (objects.isFile && runCatching { readJson<PageObjects>(objects) }.isFailure)
            check(objects.delete())
          for (layer in page.layers) {
            val file = layerFile(newId,page.id,layer.id)
            repairCopy<SerializedLayerStrokes>(file)
            if (!file.isFile) continue
            val original = runCatching { readJson<SerializedLayerStrokes>(file) }.getOrNull()
            val valid = original?.strokes.orEmpty().filter { StrokeSerialization.deserialize(it) != null }
            if (original == null || valid.size != original.strokes.size)
              atomicWrite(file,json.encodeToString(SerializedLayerStrokes(valid)))
          }
        }
        writeDocumentLocked(doc.copy(meta = copy))
        val next = readIndexStrictLocked() + copy
        writeIndexLocked(next)
        copy to next
      } catch (error: Exception) {
        if (readIndexLocked().none { it.id == newId }) dest.deleteRecursively()
        throw error
      }
    }
    publishIndex(index)
    meta
  }

  private val layerDelta = LayerDelta(json)
  private val inkTail = InkTail(rootDir, json) { target, write -> atomicStream(target, false, write) }
  private val ioMutex = Mutex()
  private val pageTextIndex = PageTextIndex()
  private val _notebooks = MutableStateFlow<List<NotebookMeta>>(emptyList())
  override val notebooks: Flow<List<NotebookMeta>> = _notebooks.asStateFlow()

  private val _trashedNotebooks = MutableStateFlow<List<NotebookMeta>>(emptyList())
  override val trashedNotebooks: Flow<List<NotebookMeta>> = _trashedNotebooks.asStateFlow()

  private val _folders = MutableStateFlow<List<NotebookFolder>>(emptyList())
  override val folders: Flow<List<NotebookFolder>> = _folders.asStateFlow()

  private val _settings = MutableStateFlow(AppSettings())
  override val settings: Flow<AppSettings> = _settings.asStateFlow()

  private val notebooksDir: File get() = File(rootDir, "notebooks")
  private val fontsDir: File get() = File(rootDir, "fonts")
  private val indexFile: File get() = File(rootDir, "index.json")
  private val foldersFile: File get() = File(rootDir, "folders.json")
  private val tombstonesFile: File get() = File(rootDir, "sync_tombstones.json")
  private val penBoxFile: File get() = File(rootDir, "pen_box.json")
  private val penCasesFile: File get() = File(rootDir, "pen_cases.json")
  private val stampsFile: File get() = File(rootDir, "custom_stamps.json")
  private val templatesFile: File get() = File(rootDir, "custom_templates.json")
  private val csvTableStampsFile: File get() = File(rootDir, "csv_table_stamps.json")
  private val paperStylePresetsFile: File get() = File(rootDir, "paper_style_presets.json")
  private val clipboardFile: File get() = File(rootDir, "clipboard_history.json")
  private val studyStatsFile: File get() = File(rootDir, "study_stats.json")
  private val quizHistoryFile: File get() = File(rootDir, "quiz_history.json")
  private val settingsFile: File get() = File(rootDir, "settings.json")
  private val secretStorage: SecretStorage by lazy {
    SecretStorage(File(rootDir, "secrets.bin"), "mynote_secrets_aes_gcm_v1")
  }
  private val webDavSecretStorage: SecretStorage by lazy {
    SecretStorage(File(rootDir, "webdav_cred.bin"), "mynote_webdav_cred_aes_gcm_v1")
  }
  @Volatile private var lastAutoBackupAttemptMs: Long = 0L

  // Network and hashing happen outside ioMutex. A late local save invalidates the entire plan.
  @Volatile internal var vaultEpoch = 0L
    private set
  private var applyingVault = false
  private fun vaultDirty() {
    vaultEpoch++
    if (!applyingVault) appContext?.let { SingleFileSync.changed(it) }
  }

  internal suspend fun vaultShelf(): LocalShelf = ioMutex.withLock {
    ensureRoot()
    inkTail.flush()
    val index = readIndexStrictLocked()
    vaultCheck(index.none { it.id in blocked.value && it.deletedAtMs == null },
      "原本を保護中です。読み込めないノートを開き、救出用コピーを確認してください")
    LocalShelf(vaultEpoch, notebooksDir, index, readFoldersStrictLocked(),
      if (tombstonesFile.exists()) readJson<SyncTombstones>(tombstonesFile) else SyncTombstones())
  }

  private val rollbackDir get() = File(rootDir, "vault-rollback")
  private val vaultCatalog get() = listOf(indexFile,indexMirror,foldersFile,folderMirror,tombstonesFile)
  private fun recoverVault() {
    val pending = rollbackDir
    val journal = File(pending,"pending")
    if (!journal.exists()) return
    for (id in journal.readLines().filter { it.isNotBlank() }) {
      vaultCheck(safeVaultName(id))
      val old = File(pending,"books/$id")
      val target = File(notebooksDir,id)
      if (old.exists()) {
        if (target.exists()) check(target.deleteRecursively())
        check(old.renameTo(target))
      } else if (File(pending,"new/$id").exists()) check(target.deleteRecursively())
    }
    for (f in vaultCatalog) {
      val old = File(pending,f.name)
      if (old.exists()) atomicWrite(f,old.readText()) else if (f.exists()) check(f.delete())
    }
    check(journal.delete())
    pending.deleteRecursively()
  }

  internal suspend fun applyVault(
    before: LocalShelf, plan: VaultPlan, staged: File, incoming: List<NotebookMeta>,
    checkActive: () -> Unit,
  ) = ioMutex.withLock {
    checkActive()
    vaultCheck(before.epoch == vaultEpoch, "編集が進んだため同期をやり直します")
    val folders = plan.next.folders
    if (plan.changed.isEmpty() && plan.removed.isEmpty() && folders.toSet() == before.folders.toSet() &&
      plan.next.deleted.notebooks.toSet() == before.deleted.notebooks.toSet() &&
      plan.next.deleted.folders.toSet() == before.deleted.folders.toSet()) return@withLock
    val now = System.currentTimeMillis()
    val old = before.books.associateBy { it.id }
    val updated = before.books.filterNot { it.id in plan.changed }.map {
      if (it.id in plan.removed) it.copy(deletedAtMs = now) else it
    } + incoming
    vaultCheck(updated.distinctBy { it.id }.size == updated.size)
    val pending = rollbackDir
    recoverVault()
    if (pending.exists()) check(pending.deleteRecursively())
    File(pending,"books").mkdirs()
    File(pending,"new").mkdirs()
    for (file in vaultCatalog) if (file.exists()) file.copyTo(File(pending,file.name))
    for (id in plan.changed) {
      vaultCheck(safeVaultName(id))
      val dest = File(notebooksDir,id)
      if (dest.exists()) vaultCheck(old.containsKey(id),"未登録のノートを保護しました")
      else File(pending,"new/$id").createNewFile()
    }
    val journal = File(pending,"pending")
    atomicWrite(journal,plan.changed.joinToString("\n"))
    applyingVault = true
    try {
      for (id in plan.changed) {
        val dest = File(notebooksDir,id)
        if (dest.exists()) check(dest.renameTo(File(pending,"books/$id")))
        check(File(staged,id).renameTo(dest))
        appContext?.let { PdfEditPreviewCache.deleteNotebookCache(it,id) }
      }
      layerDelta.invalidateRestoredFiles()
      pageTextIndex.clear()
      writeIndexLocked(updated)
      writeFoldersLocked(folders)
      writeTombstonesLocked(plan.next.deleted)
      check(journal.delete())
      pending.deleteRecursively()
      _folders.value = folders.sortedBy { it.sortOrder }
      publishIndex(updated)
    } finally {
      applyingVault = false
      recoverVault()
    }
  }

  override suspend fun refreshNotebooks() {
    val (loaded, loadedFolders, loadedSettings) = withContext(Dispatchers.IO) {
      ioMutex.withLock {
        ensureRoot()
        pageTextIndex.clear()
        recoverInterruptedSync()
        // A full disk must not prevent opening settings or listing notebooks.
        try { inkTail.flush() } catch (_: IOException) { /* retry at the layer/read barrier */ }
        if (!indexFile.exists() && !indexMirror.exists() &&
          notebooksDir.listFiles()?.any { File(it, "meta.json").isFile } == true) {
          throw IOException("ノート一覧が見つかりません。保存済みのファイルは保持しています")
        }
        Triple(readIndexLocked(), readFoldersLocked(), readSettingsLocked())
      }.also {
        runCatching { MediaGarbageCollector.pruneWorkspaceGarbage(rootDir, appContext?.cacheDir) }
      }
    }
    publishIndex(loaded)
    _folders.value = loadedFolders
    _settings.value = loadedSettings
  }

  override suspend fun createNotebook(
    title: String,
    mode: NotebookMode,
    template: PaperTemplate,
    coverColorHex: Long,
    folderId: String?,
    paperSize: PaperSize,
    paperOrientation: PaperOrientation,
    paperBackgroundColorHex: Long,
    paperTexture: PaperTexture,
    coverStyle: CoverStyle,
    tags: List<String>,
    pageCount: Int,
    includeCover: Boolean,
  ): NotebookMeta {
    val now = System.currentTimeMillis()
    val pageW = if (paperOrientation == PaperOrientation.PORTRAIT) paperSize.widthDp else paperSize.heightDp
    val pageH = if (paperOrientation == PaperOrientation.PORTRAIT) paperSize.heightDp else paperSize.widthDp
    require(pageCount in 1..500)
    val cover = if(includeCover && mode==NotebookMode.PAGED) listOf(PageMeta(
      widthDp=pageW,heightDp=pageH,isCoverPage=true,templateOverride=PaperTemplate.BLANK,
      layers=listOf(LayerMeta(name="表紙デコレイヤー")),backgroundColorHex=coverColorHex
    )) else emptyList()
    val initialPages = cover + List(if (mode == NotebookMode.PAGED) pageCount else 1) { PageMeta(
      id = UUID.randomUUID().toString(),
      widthDp = pageW,
      heightDp = pageH,
      layers = listOf(LayerMeta(name = "レイヤー 1")),
    ) }
    val meta = NotebookMeta(
      id = UUID.randomUUID().toString(),
      title = title.ifBlank { "無題のノート" },
      mode = mode,
      template = template,
      createdAtMs = now,
      updatedAtMs = now,
      pageIds = initialPages.map { it.id },
      coverColorHex = coverColorHex,
      tags = tags.map { it.trim() }.filter { it.isNotEmpty() }.distinct(),
      folderId = folderId,
      coverStyle = coverStyle,
      paperSize = paperSize,
      paperOrientation = paperOrientation,
      paperBackgroundColorHex = paperBackgroundColorHex,
      paperTexture = paperTexture,
    )
    val doc = NotebookDocument(meta = meta, pages = initialPages)

    val updatedList = withContext(Dispatchers.IO) {
      ioMutex.withLock {
        ensureRoot()
        val current = readIndexLocked().filterNot { it.id == meta.id } + meta
        writeDocumentLocked(doc)
        writeIndexLocked(current)
        current
      }
    }
    publishIndex(updatedList)
    return meta
  }

  override suspend fun importPdfNotebook(
    context: Context,
    pdfUri: Uri,
    title: String,
    coverColorHex: Long,
    folderId: String?,
  ): NotebookMeta? = withContext(Dispatchers.IO) {
    val notebookId = UUID.randomUUID().toString()
    val notebookDir = File(notebooksDir, notebookId)
    val targetPdf = File(notebookDir, "source.pdf")
    try {
      notebookDir.mkdirs()
      val inputStream = context.contentResolver.openInputStream(pdfUri)
      if (inputStream == null) {
        notebookDir.deleteRecursively()
        return@withContext null
      }
      inputStream.use { input ->
        targetPdf.outputStream().use { output -> input.copyTo(output) }
      }

      val pages = mutableListOf<PageMeta>()
      ParcelFileDescriptor.open(targetPdf, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
        PdfRenderer(pfd).use { renderer ->
          val count = renderer.pageCount
          for (i in 0 until count) {
            renderer.openPage(i).use { page ->
              // Scale PDF points (72 dpi) cleanly to dp-like world coordinates (~794dp width base)
              val scaleToWorld = PageMeta.DEFAULT_PAGE_WIDTH_DP / page.width.coerceAtLeast(1)
              val w = (page.width * scaleToWorld).coerceIn(320f, 2400f)
              val h = (page.height * scaleToWorld).coerceIn(320f, 3600f)
              pages.add(
                PageMeta(
                  id = UUID.randomUUID().toString(),
                  widthDp = w,
                  heightDp = h,
                  pdfPageIndex = i,
                  layers = listOf(LayerMeta(name = "注釈レイヤー 1")),
                ),
              )
            }
          }
        }
      }

      if (pages.isEmpty()) {
        notebookDir.deleteRecursively()
        return@withContext null
      }

      val now = System.currentTimeMillis()
      val meta = NotebookMeta(
        id = notebookId,
        title = title.ifBlank { "PDFノート" },
        mode = NotebookMode.PAGED,
        template = PaperTemplate.BLANK,
        hasPdf = true,
        createdAtMs = now,
        updatedAtMs = now,
        pageIds = pages.map { it.id },
        coverStyle = CoverStyle.FIRST_PAGE_THUMBNAIL,
        coverColorHex = coverColorHex,
        folderId = folderId,
      )
      val outlineBookmarks = PdfAdvancedHelper.extractOutlineBookmarks(targetPdf)
      val extractedTexts = PdfAdvancedHelper.extractPageTexts(targetPdf)
      val doc = NotebookDocument(meta = meta, pages = pages, bookmarks = outlineBookmarks)
      val updatedList = ioMutex.withLock {
        ensureRoot()
        writeDocumentLocked(doc)
        writePdfTextIndexLocked(notebookId, extractedTexts)
        val current = readIndexLocked().filterNot { it.id == meta.id } + meta
        writeIndexLocked(current)
        current
      }
      publishIndex(updatedList)
      meta
    } catch (_: Exception) {
      notebookDir.deleteRecursively()
      null
    }
  }

  override suspend fun importPdfFileNotebook(
    pdfFile: File,
    title: String,
    coverColorHex: Long,
    folderId: String?,
  ): NotebookMeta? = withContext(Dispatchers.IO) {
    if (!pdfFile.exists() || pdfFile.length() <= 0L) return@withContext null
    val notebookId = UUID.randomUUID().toString()
    val notebookDir = File(notebooksDir, notebookId)
    val targetPdf = File(notebookDir, "source.pdf")
    try {
      notebookDir.mkdirs()
      pdfFile.inputStream().use { input ->
        targetPdf.outputStream().use { output -> input.copyTo(output) }
      }
      buildPdfNotebookFromTargetLocked(notebookId, notebookDir, targetPdf, title, coverColorHex, folderId)
    } catch (_: Exception) {
      notebookDir.deleteRecursively()
      null
    }
  }

  private suspend fun buildPdfNotebookFromTargetLocked(
    notebookId: String,
    notebookDir: File,
    targetPdf: File,
    title: String,
    coverColorHex: Long,
    folderId: String?,
  ): NotebookMeta? {
    val pages = mutableListOf<PageMeta>()
    ParcelFileDescriptor.open(targetPdf, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
      PdfRenderer(pfd).use { renderer ->
        val count = renderer.pageCount
        for (i in 0 until count) {
          renderer.openPage(i).use { page ->
            val scaleToWorld = PageMeta.DEFAULT_PAGE_WIDTH_DP / page.width.coerceAtLeast(1)
            val w = (page.width * scaleToWorld).coerceIn(320f, 2400f)
            val h = (page.height * scaleToWorld).coerceIn(320f, 3600f)
            pages.add(
              PageMeta(
                id = UUID.randomUUID().toString(),
                widthDp = w,
                heightDp = h,
                pdfPageIndex = i,
                layers = listOf(LayerMeta(name = "注釈レイヤー 1")),
              ),
            )
          }
        }
      }
    }
    if (pages.isEmpty()) {
      notebookDir.deleteRecursively()
      return null
    }
    val now = System.currentTimeMillis()
    val meta = NotebookMeta(
      id = notebookId,
      title = title.ifBlank { "PDFノート" },
      mode = NotebookMode.PAGED,
      template = PaperTemplate.BLANK,
      hasPdf = true,
      createdAtMs = now,
      updatedAtMs = now,
      pageIds = pages.map { it.id },
      coverStyle = CoverStyle.FIRST_PAGE_THUMBNAIL,
      coverColorHex = coverColorHex,
      folderId = folderId,
    )
    val outlineBookmarks = PdfAdvancedHelper.extractOutlineBookmarks(targetPdf)
    val extractedTexts = PdfAdvancedHelper.extractPageTexts(targetPdf)
    val doc = NotebookDocument(meta = meta, pages = pages, bookmarks = outlineBookmarks)
    val updatedList = ioMutex.withLock {
      ensureRoot()
      writeDocumentLocked(doc)
      writePdfTextIndexLocked(notebookId, extractedTexts)
      val current = readIndexLocked().filterNot { it.id == meta.id } + meta
      writeIndexLocked(current)
      current
    }
    publishIndex(updatedList)
    return meta
  }

  override suspend fun createFolder(
    name: String,
    colorHex: Long,
    parentId: String?,
    iconEmoji: String,
  ): NotebookFolder {
    val folder = NotebookFolder(
      name = name.trim().ifBlank { "新しいフォルダ" },
      colorHex = colorHex,
      parentId = parentId,
      iconEmoji = iconEmoji.ifBlank { "📁" },
    )
    val updated = withContext(Dispatchers.IO) {
      ioMutex.withLock {
        ensureRoot()
        val next = readFoldersLocked() + folder
        writeFoldersLocked(next)
        next
      }
    }
    _folders.value = updated
    return folder
  }

  override suspend fun reviseEmptyFolder(original:NotebookFolder,parent:String?,remove:Boolean):Boolean=withContext(Dispatchers.IO) {
    ioMutex.withLock {
      ensureRoot()
      val folders=readFoldersStrictLocked()
      val lookup=folders.associateBy{it.id}
      if(original.isLocked || lookup[original.id]!=original || folders.any{it.parentId==original.id} ||
        readIndexLocked().any{it.folderId==original.id})return@withLock false
      for(path in listOf(original.parentId,parent)) {
        var id=path
        var left=folders.size
        while(id!=null){
          val current=lookup[id]?:return@withLock false
          if(current.isLocked||id==original.id||left--<=0)return@withLock false
          id=current.parentId
        }
      }
      val next=if(remove)folders-original else folders.map{if(it==original)it.copy(parentId=parent) else it}
      writeFoldersLocked(next)
      _folders.value=next
      true
    }
  }

  override suspend fun renameFolder(folderId: String, newName: String) {
    val trimmed = newName.trim()
    if (trimmed.isEmpty()) return
    val updated = withContext(Dispatchers.IO) {
      ioMutex.withLock {
        ensureRoot()
        val next = readFoldersLocked().map {
          if (it.id == folderId) it.copy(name = trimmed) else it
        }
        writeFoldersLocked(next)
        next
      }
    }
    _folders.value = updated
  }

  override suspend fun updateFolderStyle(
    folderId: String,
    name: String,
    colorHex: Long,
    iconEmoji: String,
  ) {
    val trimmed = name.trim()
    val updated = withContext(Dispatchers.IO) {
      ioMutex.withLock {
        ensureRoot()
        val next = readFoldersLocked().map {
          if (it.id == folderId) {
            it.copy(
              name = trimmed.ifBlank { it.name },
              colorHex = colorHex,
              iconEmoji = iconEmoji.ifBlank { it.iconEmoji },
            )
          } else it
        }
        writeFoldersLocked(next)
        next
      }
    }
    _folders.value = updated
  }

  override suspend fun deleteFolder(folderId: String) {
    val (updatedFolders, updatedIndex) = withContext(Dispatchers.IO) {
      ioMutex.withLock {
        ensureRoot()
        val currentFolders = readFoldersLocked()
        val deletedParent = currentFolders.firstOrNull { it.id == folderId }?.parentId
        val nextFolders = currentFolders
          .filterNot { it.id == folderId }
          .map { if (it.parentId == folderId) it.copy(parentId = deletedParent) else it }
        writeFoldersLocked(nextFolders)
        upsertFolderTombstoneLocked(folderId, System.currentTimeMillis())
        val currentIndex = readIndexLocked()
        val nextIndex = currentIndex.map { meta ->
          if (meta.folderId == folderId) {
            readDocumentLocked(meta.id)?.let { doc ->
              writeDocumentLocked(doc.copy(meta = doc.meta.copy(folderId = deletedParent)))
            }
            meta.copy(folderId = deletedParent)
          } else {
            meta
          }
        }
        writeIndexLocked(nextIndex)
        nextFolders to nextIndex
      }
    }
    _folders.value = updatedFolders
    publishIndex(updatedIndex)
  }

  override suspend fun updateNotebookTags(notebookId: String, tags: List<String>) {
    val cleanTags = tags.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
    updateMeta(notebookId) { it.copy(tags = cleanTags, updatedAtMs = System.currentTimeMillis()) }
  }

  override suspend fun updateNotebookCover(
    notebookId: String,
    coverColorHex: Long,
    coverStyle: CoverStyle,
    coverImageFileName: String?,
  ) {
    updateMeta(notebookId) {
      it.copy(
        coverColorHex = coverColorHex,
        coverStyle = coverStyle,
        coverImageFileName = coverImageFileName,
        updatedAtMs = System.currentTimeMillis(),
      )
    }
  }

  override suspend fun moveNotebookToFolder(notebookId: String, folderId: String?) {
    moveNotebooksToFolder(setOf(notebookId), folderId)
  }

  override suspend fun moveNotebooksToFolder(notebookIds: Set<String>, folderId: String?) {
    if (notebookIds.isEmpty()) return
    val updatedList = withContext(Dispatchers.IO) {
      ioMutex.withLock {
        ensureRoot()
        val currentIndex = readIndexLocked()
        val nextIndex = currentIndex.map { meta ->
          if (meta.id in notebookIds) {
            val updatedMeta = meta.copy(folderId = folderId, updatedAtMs = System.currentTimeMillis())
            readDocumentLocked(meta.id)?.let { doc ->
              writeDocumentLocked(doc.copy(meta = updatedMeta))
            }
            updatedMeta
          } else {
            meta
          }
        }
        writeIndexLocked(nextIndex)
        nextIndex
      }
    }
    publishIndex(updatedList)
  }

  override suspend fun moveToTrash(notebookId: String) {
    val now = System.currentTimeMillis()
    updateMeta(notebookId) { it.copy(deletedAtMs = now) }
    withContext(Dispatchers.IO) {
      ioMutex.withLock {
        ensureRoot()
        upsertNotebookTombstoneLocked(notebookId, now)
      }
    }
  }

  override suspend fun restoreFromTrash(notebookId: String) {
    updateMeta(notebookId) { it.copy(deletedAtMs = null, updatedAtMs = System.currentTimeMillis()) }
    withContext(Dispatchers.IO) {
      ioMutex.withLock {
        ensureRoot()
        removeNotebookTombstoneLocked(notebookId)
      }
    }
  }

  private fun discardLocalHistory(id:String) {
    listOf("metadata-history","unsaved").forEach { File(rootDir,it).within(component(id)+".json").delete() }
  }

  override suspend fun deletePermanently(notebookId: String) {
    val now = System.currentTimeMillis()
    val updatedList = withContext(Dispatchers.IO) {
      ioMutex.withLock {
        ensureRoot()
        inkTail.flush()
        val current = readIndexLocked().filterNot { it.id == notebookId }
        getNotebookDir(notebookId).deleteRecursively()
        discardLocalHistory(notebookId)
        appContext?.let { PdfEditPreviewCache.deleteNotebookCache(it, notebookId) }
        writeIndexLocked(current)
        upsertNotebookTombstoneLocked(notebookId, now)
        current
      }
    }
    publishIndex(updatedList)
  }

  override suspend fun emptyTrash() {
    val now = System.currentTimeMillis()
    val updatedList = withContext(Dispatchers.IO) {
      ioMutex.withLock {
        ensureRoot()
        val current = readIndexLocked()
        inkTail.flush()
        val trashedItems = current.filter { it.deletedAtMs != null }
        trashedItems.forEach { trashed ->
          getNotebookDir(trashed.id).deleteRecursively()
          discardLocalHistory(trashed.id)
          appContext?.let { PdfEditPreviewCache.deleteNotebookCache(it, trashed.id) }
        }
        val tomb = readTombstonesLocked()
        val tombMap = tomb.notebooks.associateBy { it.id }.toMutableMap()
        trashedItems.forEach { trashed ->
          tombMap[trashed.id] = DeletedNotebookTombstone(trashed.id, now)
        }
        writeTombstonesLocked(tomb.copy(notebooks = tombMap.values.toList()))
        val active = current.filter { it.deletedAtMs == null }
        writeIndexLocked(active)
        active
      }
    }
    publishIndex(updatedList)
  }

  override suspend fun togglePin(notebookId: String) {
    updateMeta(notebookId) { it.copy(isPinned = !it.isPinned) }
  }

  override suspend fun toggleLock(notebookId: String) {
    updateMeta(notebookId) { it.copy(isLocked = !it.isLocked) }
    appContext?.let { com.mynote.app.widget.MyNoteHomeWidgetProvider.requestUpdate(it) }
  }

  override suspend fun renameNotebook(notebookId: String, newTitle: String) {
    val trimmed = newTitle.trim()
    if (trimmed.isEmpty()) return
    updateMeta(notebookId) { it.copy(title = trimmed, updatedAtMs = System.currentTimeMillis()) }
  }

  private suspend fun updateMeta(
    notebookId: String,
    transform: (NotebookMeta) -> NotebookMeta,
  ) {
    val updatedList = withContext(Dispatchers.IO) {
      ioMutex.withLock {
        ensureRoot()
        val doc = readDocumentLocked(notebookId)
        val currentIndex = readIndexLocked()
        val existingMeta = doc?.meta ?: currentIndex.find { it.id == notebookId } ?: return@withLock currentIndex
        val newMeta = transform(existingMeta)
        if (doc != null) {
          writeDocumentLocked(doc.copy(meta = newMeta))
        }
        val nextIndex = currentIndex.map { if (it.id == notebookId) newMeta else it }
        writeIndexLocked(nextIndex)
        nextIndex
      }
    }
    publishIndex(updatedList)
  }

  override suspend fun loadNotebookDocument(notebookId: String): NotebookDocument? =
    withContext(Dispatchers.IO) {
      ioMutex.withLock {
        ensureRoot()
        readDocumentLocked(notebookId)
      }
    }

  // The overlay can outlive a screen. Read the current document and append under one lock.
  internal suspend fun appendMemo(id: String, fresh: Boolean, strokes: List<TimedStroke>) {
    require(strokes.isNotEmpty())
    val updated = withContext(Dispatchers.IO) {
      ioMutex.withLock {
        val doc = checkNotNull(readDocumentLocked(id))
        writable(id)
        check(doc.meta.canPreview(readFoldersStrictLocked().associateBy { it.id })) { "ロック中のノートは変更できません" }
        val index = readIndexLocked()
        check(index.any { it.id == id && it.deletedAtMs == null })
        val last = checkNotNull(doc.pages.lastOrNull())
        val page = if (fresh && doc.pages.size == 1) last else PageMeta(
          widthDp = last.widthDp, heightDp = last.heightDp, backgroundColorHex = last.backgroundColorHex,
          templateOverride = last.templateOverride)
        val file = layerFile(id, page.id, page.layers.first().id)
        check(!file.exists() || readJson<SerializedLayerStrokes>(file).strokes.isEmpty())
        file.parentFile?.mkdirs()
        layerDelta.save(file, strokes, StrokeSerialization::serialize) { write -> atomicStream(file, true, write) }
        val pages = if (page === last) doc.pages else doc.pages + page
        val meta = doc.meta.copy(updatedAtMs = System.currentTimeMillis(), pageIds = pages.map { it.id },
          lastViewedPageIndex = pages.lastIndex)
        writeDocumentLocked(doc.copy(meta = meta, pages = pages))
        index.map { if (it.id == id) meta else it }.also { writeIndexLocked(it) }
      }
    }
    publishIndex(updated)
  }

  private fun markContentEdit(id: String) {
    // File timestamp precision varies by filesystem. Store the clock as one
    // fixed-size write, retaining mtime as fallback for older installations.
    val clock=File(File(notebooksDir,component(id)),"edit-clock.tmp")
    val now=System.currentTimeMillis()
    clock.outputStream().use { it.write(java.nio.ByteBuffer.allocate(8).putLong(now).array()) }
  }

  override suspend fun saveNotebookDocument(document: NotebookDocument) = saveEditorSnapshot(null,document)

  override suspend fun saveEditorSnapshot(base:NotebookDocument?,edit:NotebookDocument) {
    val updatedList = withContext(Dispatchers.IO) {
      ioMutex.withLock {
        ensureRoot()
        val current = readIndexLocked()
        val id = component(edit.meta.id)
        val prior=readDocumentLocked(id)
        writable(id)
        val document=if(base==null) edit else try {
          mergeEditor(base,prior ?: throw SaveConflict(),edit)
        } catch(e:SaveConflict) {
          val rescue=File(rootDir,"unsaved").within(id+".json")
          atomicWrite(rescue,json.encodeToString(edit))
          damaged(id,"metadata")
          throw e
        }
        val next = document.copy(meta = document.meta.copy(pageIds = document.pages.map { it.id }))
        val edited = if (prior != null && prior.editContent() == next.editContent())
          maxOf(prior.meta.updatedAtMs, File(notebooksDir,id).contentEditTime())
          else System.currentTimeMillis()
        val updatedMeta = next.meta.copy(updatedAtMs = edited)
        val updatedDoc = next.copy(meta = updatedMeta)
        inkTail.flush()
        writable(updatedDoc.meta.id)
        writeDocumentLocked(updatedDoc)
        val replaced = if (current.any { it.id == updatedMeta.id }) {
          current.map { if (it.id == updatedMeta.id) updatedMeta else it }
        } else {
          current + updatedMeta
        }
        writeIndexLocked(replaced)
        replaced
      }
    }
    publishIndex(updatedList)
  }

  @OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
  private inline fun <reified T> readJson(file: File): T =
    file.inputStream().buffered().use { json.decodeFromStream<T>(it) }

  override suspend fun loadLayerStrokes(
    notebookId: String,
    pageId: String,
    layerId: String,
  ): List<TimedStroke> = withContext(Dispatchers.IO) {
    ioMutex.withLock {
      val file = layerFile(notebookId, pageId, layerId)
      inkTail.flush()
      try {
        recoverPageWrite<SerializedLayerStrokes>(file)
        if (!file.exists()) return@withLock emptyList()
        val container = readJson<SerializedLayerStrokes>(file)
        container.strokes.mapNotNull { StrokeSerialization.deserialize(it) }.also {
          if (it.size != container.strokes.size) damaged(notebookId,pageId)
        }
      } catch (_: Exception) {
        damaged(notebookId,pageId)
        emptyList()
      }
    }
  }

  override suspend fun captureVersion(id: String) = withContext(Dispatchers.IO) {
    ioMutex.withLock {
      inkTail.flush()
      SnapshotHistoryManager.createSnapshot(getNotebookDir(id), reason = "手動保存")
    }
  }

  override suspend fun versionCopy(id:String,version:String):NotebookMeta = withContext(Dispatchers.IO) {
    ioMutex.withLock {
      inkTail.flush()
      val original=checkNotNull(readDocumentLocked(id))
      val book=getNotebookDir(id)
      val snapshot=SnapshotHistoryManager.listSnapshots(book).single {it.id==version}
      require(safeVaultName(snapshot.id))
      val dir=File(SnapshotHistoryManager.snapshotsDir(book),version)
      SnapshotHistoryManager.verifySnapshotFiles(dir)
      val saved=readJson<NotebookDocument>(File(dir,"document.json"))
      require(saved.meta.id==id && saved.pages.isNotEmpty())
      val assets=RecoveryAssets.read(dir,saved)
      assets.verify(book)
      val now=System.currentTimeMillis()
      val meta=saved.meta.copy(id=UUID.randomUUID().toString(),title="復元・"+saved.meta.title,
        createdAtMs=now,updatedAtMs=now,driveSyncedAtMs=0,folderId=original.meta.folderId,
        isLocked=original.meta.isLocked,deletedAtMs=null,pageIds=saved.pages.map {it.id})
      val dst=getNotebookDir(meta.id)
      check(dst.mkdir())
      try {
        val pages=File(dir,"pages")
        if(pages.exists()) check(pages.copyRecursively(File(dst,"pages")))
        for(file in assets.files(book)) {
          val target=when(file.parentFile?.name) {
            "audio" -> File(dst,"audio/"+file.name)
            "media","shared_presets" -> File(dst,"media/"+file.name)
            else -> File(dst,file.name)
          }
          if(!target.exists()) file.copyTo(target)
          check(file.length()==target.length())
        }
        assets.verify(dst)
        writeDocumentLocked(saved.copy(meta=meta))
        val updated=readIndexLocked()+meta
        writeIndexLocked(updated)
        publishIndex(updated)
        meta
      } catch(error:Exception) {
        if(readIndexStrictLocked().none {it.id==meta.id}) dst.deleteRecursively()
        throw error
      }
    }
  }

  override suspend fun restoreVersion(id: String, version: String) = withContext(Dispatchers.IO) {
    ioMutex.withLock {
      inkTail.flush()
      layerDelta.invalidateRestoredFiles()
      SnapshotHistoryManager.restoreSnapshotInPlace(getNotebookDir(id), version).onSuccess {
        val doc = checkNotNull(readDocumentLocked(id))
        doc.pages.forEach { pageTextIndex.invalidate(objectsFile(id, it.id)) }
        val changed = readIndexLocked().map { if (it.id == id) doc.meta else it }
        writeIndexLocked(changed)
        publishIndex(changed)
      }
    }
  }

  override suspend fun flushInk() = withContext(Dispatchers.IO) { ioMutex.withLock { inkTail.flush() } }

  override suspend fun saveLayerStrokes(notebookId: String, pageId: String, layerId: String, strokes: List<TimedStroke>) =
    writeInk(layerFile(notebookId, pageId, layerId), strokes, false)

  override suspend fun checkpointInk(notebookId: String, pageId: String, layerId: String, strokes: List<TimedStroke>) =
    writeInk(layerFile(notebookId, pageId, layerId), strokes, true)

  private suspend fun writeInk(file: File, strokes: List<TimedStroke>, incremental: Boolean) = withContext(Dispatchers.IO) {
    ioMutex.withLock {
      val id = requireNotNull(file.parentFile?.parentFile?.parentFile?.parentFile).name
      writable(id)
      markContentEdit(id)
      file.parentFile?.mkdirs()
      vaultDirty()
      if (incremental) {
        val prefix = layerDelta.prefixOf(file, strokes)
        if (prefix != null && inkTail.stage(file, prefix, strokes, StrokeSerialization::serialize)) return@withLock
      }
      inkTail.flush()
      layerDelta.save(file, strokes, StrokeSerialization::serialize) { write ->
        atomicStream(file, true, write)
      }
      Unit
    }
  }

  override suspend fun loadPageObjects(notebookId: String, pageId: String): PageObjects =
    withContext(Dispatchers.IO) {
      ioMutex.withLock {
        val file = objectsFile(notebookId, pageId)
        try {
          recoverPageWrite<PageObjects>(file)
          if (!file.exists()) return@withLock PageObjects()
          readJson<PageObjects>(file)
        } catch (_: Exception) {
          damaged(notebookId,pageId)
          PageObjects()
        }
      }
    }

  override suspend fun flushPageObjects(notebookId:String,pageId:String,objects:PageObjects) {
    // Lifecycle barriers can run on a read-only visit, including an offline book.
    // Do not create an empty page file or advance the conflict clock on a no-op.
    withContext(Dispatchers.IO) {
      ioMutex.withLock {
        writable(notebookId)
        val file=objectsFile(notebookId,pageId)
        recoverPageWrite<PageObjects>(file)
        val previous=if(file.exists()) readJson<PageObjects>(file) else PageObjects()
        if(previous!=objects) writeObjectsLocked(notebookId,file,objects)
      }
    }
  }

  private fun writeObjectsLocked(notebookId:String,file:File,objects:PageObjects) {
    atomicWrite(file,json.encodeToString(objects),stagePage=true)
    markContentEdit(notebookId)
    vaultDirty()
    pageTextIndex.invalidate(file)
  }

  override suspend fun savePageObjects(
    notebookId: String,
    pageId: String,
    objects: PageObjects,
  ) = withContext(Dispatchers.IO) {
    ioMutex.withLock {
      writable(notebookId)
      val file = objectsFile(notebookId, pageId)
      writeObjectsLocked(notebookId,file,objects)
    }
  }

  internal suspend fun appendShared(id:String,op:CollabOp)=withContext(Dispatchers.IO) {
    ioMutex.withLock {
      val doc=readDocumentLocked(id) ?: return@withLock false
      writable(id)
      if(!doc.meta.canPreview(readFoldersStrictLocked().associateBy {it.id})) return@withLock false
      val page=doc.pages.getOrNull(op.pageIndex) ?: return@withLock false
      if(op.pageId!=null && op.pageId!=page.id) return@withLock false
      op.checkedFor(page)
      if(op.kind==CollabOpKind.ADD_STROKE_POINTS) {
        val layer=page.layers.firstOrNull { it.isVisible && !it.isLocked } ?: return@withLock false
        val file=layerFile(id,page.id,layer.id)
        recoverPageWrite<SerializedLayerStrokes>(file)
        val old=if(file.isFile) readJson<SerializedLayerStrokes>(file).strokes else emptyList()
        val strokes=old.map { requireNotNull(StrokeSerialization.deserialize(it)) }
        if(strokes.none {it.groupId=="shared-"+op.id}) {
          file.parentFile?.mkdirs()
          layerDelta.save(file, strokes+op.ink(), StrokeSerialization::serialize) { write -> atomicStream(file,true,write) }
          markContentEdit(id)
          vaultDirty()
        }
      } else {
        val file=objectsFile(id,page.id)
        recoverPageWrite<PageObjects>(file)
        val current=if(file.isFile) readJson<PageObjects>(file) else PageObjects()
        val next=current.withOp(op)
        if(current!=next) writeObjectsLocked(id,file,next)
      }
      true
    }
  }

  override suspend fun copyPageAssets(notebookId: String, sourcePage: PageMeta, targetPage: PageMeta) {
    withContext(Dispatchers.IO) {
      ioMutex.withLock {
        inkTail.flush()
        writable(notebookId)
        val srcObjsFile = objectsFile(notebookId, sourcePage.id)
        recoverPageWrite<PageObjects>(srcObjsFile)
        if (srcObjsFile.exists()) {
          val dstObjsFile = objectsFile(notebookId, targetPage.id)
          dstObjsFile.parentFile?.mkdirs()
          srcObjsFile.copyTo(dstObjsFile, overwrite = true)
        }
        sourcePage.layers.zip(targetPage.layers).forEach { (srcLayer, dstLayer) ->
          val srcFile = layerFile(notebookId, sourcePage.id, srcLayer.id)
          recoverPageWrite<SerializedLayerStrokes>(srcFile)
          if (srcFile.exists()) {
            val dstFile = layerFile(notebookId, targetPage.id, dstLayer.id)
            dstFile.parentFile?.mkdirs()
            srcFile.copyTo(dstFile, overwrite = true)
          }
        }
      }
    }
  }

  override suspend fun buildCombinedStudyNotebook(
    title: String,
    selections: List<Pair<String, List<Int>>>,
    coverColorHex: Long,
  ): NotebookMeta? = withContext(Dispatchers.IO) {
    if (selections.isEmpty()) return@withContext null
    val destId = UUID.randomUUID().toString()
    val destDir = File(notebooksDir, destId)
    destDir.mkdirs()

    val destPages = mutableListOf<PageMeta>()
    var anyPdf = false

    ioMutex.withLock {
      ensureRoot()
      for ((srcNotebookId, pageIndices) in selections) {
        val srcDoc = readDocumentLocked(srcNotebookId) ?: continue
        val copiedSourcePdfName = "pdf_${srcNotebookId.take(8)}.pdf"
        val srcDefaultPdf = getPdfFile(srcNotebookId)
        var copiedDefaultPdf = false

        for (pIdx in pageIndices) {
          val srcPage = srcDoc.pages.getOrNull(pIdx) ?: continue
          val newPageId = UUID.randomUUID().toString()
          val newLayers = srcPage.layers.map { l -> LayerMeta(id = UUID.randomUUID().toString(), name = l.name, isVisible = l.isVisible, opacity = l.opacity, isLocked = l.isLocked) }

          var pagePdfSourceName: String? = null
          if (srcPage.pdfPageIndex != null) {
            if (!srcPage.pdfSourceFileName.isNullOrBlank()) {
              val srcSpecificPdf = getPdfSourceFile(srcNotebookId, srcPage.pdfSourceFileName)
              if (srcSpecificPdf.exists()) {
                anyPdf = true
                val uniquePdfName = "${srcNotebookId.take(8)}_${File(srcPage.pdfSourceFileName).name}"
                pagePdfSourceName = uniquePdfName
                val dstSpecific = File(destDir, uniquePdfName)
                if (!dstSpecific.exists()) srcSpecificPdf.copyTo(dstSpecific, overwrite = true)
              }
            } else if (srcDefaultPdf.exists()) {
              anyPdf = true
              pagePdfSourceName = copiedSourcePdfName
              if (!copiedDefaultPdf) {
                srcDefaultPdf.copyTo(File(destDir, copiedSourcePdfName), overwrite = true)
                copiedDefaultPdf = true
              }
            }
          }

          srcPage.layers.zip(newLayers).forEach { (sl, dl) ->
            val srcLayerFile = layerFile(srcNotebookId, srcPage.id, sl.id)
            if (srcLayerFile.exists()) {
              val dstLayerFile = layerFile(destId, newPageId, dl.id)
              dstLayerFile.parentFile?.mkdirs()
              srcLayerFile.copyTo(dstLayerFile, overwrite = true)
            }
          }

          val srcObjsFile = objectsFile(srcNotebookId, srcPage.id)
          if (srcObjsFile.exists()) {
            val objs = runCatching { json.decodeFromString<PageObjects>(srcObjsFile.readText()) }.getOrNull()
            if (objs != null) {
              objs.images.forEach { img ->
                val srcMedia = resolveMediaFile(srcNotebookId, img.fileName)
                if (srcMedia.exists()) {
                  val dstMedia = getMediaFile(destId, img.fileName)
                  srcMedia.copyTo(dstMedia, overwrite = true)
                }
              }
              objs.backgroundDecors.forEach { decor ->
                val fn = decor.fileName ?: return@forEach
                val srcDecor = resolveMediaFile(srcNotebookId, fn)
                if (srcDecor.exists()) {
                  val dstDecor = getMediaFile(destId, fn)
                  srcDecor.copyTo(dstDecor, overwrite = true)
                }
              }
            }
            val dstObjsFile = objectsFile(destId, newPageId)
            dstObjsFile.parentFile?.mkdirs()
            srcObjsFile.copyTo(dstObjsFile, overwrite = true)
          }

          destPages.add(
            srcPage.copy(
              id = newPageId,
              layers = newLayers,
              pdfSourceFileName = pagePdfSourceName,
              templateOverride = srcPage.templateOverride ?: srcDoc.meta.template,
            ),
          )
        }
      }

      if (destPages.isEmpty()) {
        destDir.deleteRecursively()
        return@withContext null
      }

      val now = System.currentTimeMillis()
      val meta = NotebookMeta(
        id = destId,
        title = title.trim().ifBlank { "試験対策まとめノート" },
        mode = NotebookMode.PAGED,
        template = PaperTemplate.GRID,
        hasPdf = anyPdf,
        createdAtMs = now,
        updatedAtMs = now,
        pageIds = destPages.map { it.id },
        coverStyle = CoverStyle.FIRST_PAGE_THUMBNAIL,
        coverColorHex = coverColorHex,
        tags = listOf("まとめ"),
      )
      val doc = NotebookDocument(meta = meta, pages = destPages)
      writeDocumentLocked(doc)
      val nextIndex = readIndexLocked().filterNot { it.id == meta.id } + meta
      writeIndexLocked(nextIndex)
      publishIndex(nextIndex)
      meta
    }
  }

  override fun getPdfFile(notebookId: String): File =
    File(File(notebooksDir, notebookId), "source.pdf")

  override fun getPdfSourceFile(notebookId: String, fileName: String): File {
    val safeName = File(fileName).name
    require(safeName.isNotBlank() && safeName != "." && safeName != "..") {
      "Invalid pdf source name: $fileName"
    }
    val book = File(notebooksDir, notebookId)
    val direct = File(book,safeName)
    val legacy = File(File(book,"pdf_sources"),safeName)
    return if (!direct.exists() && legacy.isFile) legacy else direct
  }

  override fun getAudioFile(notebookId: String, fileName: String): File {
    val safeName = File(fileName).name
    require(safeName.isNotBlank() && safeName != "." && safeName != "..") {
      "Invalid audio file name: $fileName"
    }
    return File(File(File(notebooksDir, notebookId), "audio"), safeName).also {
      it.parentFile?.mkdirs()
    }
  }

  override fun getMediaFile(notebookId: String, fileName: String): File {
    val safeName = File(fileName).name
    require(safeName.isNotBlank() && safeName != "." && safeName != "..") {
      "Invalid media file name: $fileName"
    }
    return File(File(File(notebooksDir, notebookId), "media"), safeName).also {
      it.parentFile?.mkdirs()
    }
  }

  override fun getSharedPresetMediaFile(fileName: String): File {
    val safeName = File(fileName).name
    require(safeName.isNotBlank() && safeName != "." && safeName != "..") {
      "Invalid shared preset media file name: $fileName"
    }
    return File(File(rootDir, "shared_presets"), safeName).also {
      it.parentFile?.mkdirs()
    }
  }

  override fun resolveMediaFile(notebookId: String, fileName: String): File {
    val local = getMediaFile(notebookId, fileName)
    if (local.exists()) return local
    val shared = getSharedPresetMediaFile(fileName)
    return if (shared.exists()) shared else local
  }

  override fun getFontDir(): File = fontsDir.also { if (!it.exists()) it.mkdirs() }

  override suspend fun pruneOrphanMediaFiles(notebookId: String, minAgeMs: Long): Int = withContext(Dispatchers.IO) {
    ioMutex.withLock {
      ensureRoot()
      val nbDir = File(notebooksDir, notebookId)
      if (!nbDir.exists() || !nbDir.isDirectory) return@withLock 0
      val doc = readDocumentLocked(notebookId) ?: return@withLock 0

      val allPages = doc.pages.asSequence() + doc.deletedPages.asSequence()
      val objects = allPages.mapNotNull { page ->
        val file = objectsFile(notebookId, page.id)
        recoverPageWrite<PageObjects>(file)
        if (file.exists()) readJson<PageObjects>(file) else null
      }
      val nowMs = System.currentTimeMillis()
      val retained = try { RecoveryAssets.retained(nbDir) }
      catch (_:Exception) { return@withLock 0 }
      val referencedMedia = try {
        val presets = if (paperStylePresetsFile.exists()) readJson<List<PaperStylePreset>>(paperStylePresetsFile)
          else emptyList()
        MediaGarbageCollector.collectReferencedMediaNames(doc, objects, presets) + retained.media
      } catch (_: Exception) {
        // Incomplete references cannot establish that a file is unused.
        return@withLock 0
      }
      val referencedAudio = MediaGarbageCollector.collectReferencedAudioNames(doc) + retained.audio
      val mediaPruned = MediaGarbageCollector.pruneDirectory(File(nbDir, "media"), referencedMedia, nowMs, minAgeMs)
      val audioPruned = MediaGarbageCollector.pruneDirectory(File(nbDir, "audio"), referencedAudio, nowMs, minAgeMs)
      mediaPruned + audioPruned
    }
  }

  override suspend fun loadPenCases(): List<PenCaseProfile> = withContext(Dispatchers.IO) {
    ioMutex.withLock {
      ensureRoot()
      if (!penCasesFile.exists()) {
        return@withLock listOf(PenCaseProfile(id = "default", name = "標準ペンケース", slots = defaultPenBox()))
      }
      runCatching { json.decodeFromString<List<PenCaseProfile>>(penCasesFile.readText()) }
        .getOrNull()?.takeIf { it.isNotEmpty() }
        ?: listOf(PenCaseProfile(id = "default", name = "標準ペンケース", slots = defaultPenBox()))
    }
  }

  override suspend fun savePenCases(cases: List<PenCaseProfile>) {
    withContext(Dispatchers.IO) {
      ioMutex.withLock {
        ensureRoot()
        atomicWrite(penCasesFile, json.encodeToString(cases))
      }
    }
  }

  override suspend fun loadCustomStamps(): List<CustomStamp> = withContext(Dispatchers.IO) {
    ioMutex.withLock {
      ensureRoot()
      if (!stampsFile.exists()) return@withLock emptyList()
      runCatching { json.decodeFromString<List<CustomStamp>>(stampsFile.readText()) }.getOrDefault(emptyList())
    }
  }

  override suspend fun saveCustomStamps(stamps: List<CustomStamp>) {
    withContext(Dispatchers.IO) {
      ioMutex.withLock {
        ensureRoot()
        atomicWrite(stampsFile, json.encodeToString(stamps))
      }
    }
  }

  override suspend fun loadCustomTemplates(): List<CustomTemplateItem> = withContext(Dispatchers.IO) {
    ioMutex.withLock {
      ensureRoot()
      if (!templatesFile.exists()) return@withLock emptyList()
      runCatching { json.decodeFromString<List<CustomTemplateItem>>(templatesFile.readText()) }.getOrDefault(emptyList())
    }
  }

  override suspend fun saveCustomTemplates(templates: List<CustomTemplateItem>) {
    withContext(Dispatchers.IO) {
      ioMutex.withLock {
        ensureRoot()
        atomicWrite(templatesFile, json.encodeToString(templates))
      }
    }
  }

  override suspend fun loadCsvTableStamps(): List<CsvTableStamp> = withContext(Dispatchers.IO) {
    ioMutex.withLock {
      ensureRoot()
      if (!csvTableStampsFile.exists()) return@withLock emptyList()
      runCatching { json.decodeFromString<List<CsvTableStamp>>(csvTableStampsFile.readText()) }.getOrDefault(emptyList())
    }
  }

  override suspend fun saveCsvTableStamps(stamps: List<CsvTableStamp>) {
    withContext(Dispatchers.IO) {
      ioMutex.withLock {
        ensureRoot()
        atomicWrite(csvTableStampsFile, json.encodeToString(stamps))
      }
    }
  }

  override suspend fun loadPaperStylePresets(): List<PaperStylePreset> = withContext(Dispatchers.IO) {
    ioMutex.withLock {
      ensureRoot()
      if (!paperStylePresetsFile.exists()) return@withLock emptyList()
      runCatching { json.decodeFromString<List<PaperStylePreset>>(paperStylePresetsFile.readText()) }.getOrDefault(emptyList())
    }
  }

  override suspend fun savePaperStylePresets(presets: List<PaperStylePreset>) {
    withContext(Dispatchers.IO) {
      ioMutex.withLock {
        ensureRoot()
        atomicWrite(paperStylePresetsFile, json.encodeToString(presets))
      }
    }
  }

  private fun previewableNotebooksLocked(): List<NotebookMeta> {
    val parents = readFoldersLocked().associateBy { it.id }
    return readIndexLocked().filter { it.canPreview(parents) }
  }

  override suspend fun changeReview(item:DueTapeItem,next:TapeItem):Boolean = withContext(Dispatchers.IO) {
    ioMutex.withLock {
      writable(item.notebookId)
      val f = objectsFile(item.notebookId,item.pageId)
      if(!f.exists()) return@withLock false
      val objects=readJson<PageObjects>(f)
      if(item.tape !in objects.tapes || item.tape.id!=next.id) return@withLock false
      atomicWrite(f,json.encodeToString(objects.copy(tapes=objects.tapes.map { if(it==item.tape) next else it })),stagePage=true)
      markContentEdit(item.notebookId)
      vaultDirty()
      true
    }
  }

  override suspend fun loadDueFsrsTapes(nowMs: Long) = reviewItems(nowMs,40)
  override suspend fun reviewQueue() = reviewItems(System.currentTimeMillis(),null)
  private suspend fun reviewItems(nowMs:Long, limit:Int?): List<DueTapeItem> = withContext(Dispatchers.IO) {
    val activeNotebooks = ioMutex.withLock {
      ensureRoot()
      previewableNotebooksLocked()
    }
    val due = mutableListOf<DueTapeItem>()
    for (meta in activeNotebooks) {
      ensureActive()
      val ids = ioMutex.withLock {
        json.reviewPageIds(File(File(notebooksDir, meta.id), "meta.json"))
      } ?: continue
      ids.forEachIndexed { pageIdx, pageId ->
        ensureActive()
        // Let interactive reads and writes proceed between pages.
        val tapes = ioMutex.withLock {
          val file = objectsFile(meta.id, pageId)
          if (file.isFile) json.reviewTapes(file) else emptyList()
        }
        for (tape in tapes) {
          if (!FsrsScheduler.isDue(tape, nowMs)) continue
          if(limit==null) {
            due.add(DueTapeItem(meta.id,meta.title,pageIdx,pageId,tape))
            continue
          }
          // Insert after existing ties, preserving the earlier stable sort.
          val position = due.indexOfFirst { it.tape.nextReviewAtMs > tape.nextReviewAtMs }
            .let { if (it < 0) due.size else it }
          if (position < 40) {
            due.add(position, DueTapeItem(meta.id, meta.title, pageIdx, pageId, tape))
            if (due.size > 40) due.removeAt(40)
          }
        }
      }
    }
    if(limit==null) due.sortedBy { it.tape.nextReviewAtMs } else due.toList()
  }

  override suspend fun gradeTapeReview(
    notebookId: String,
    pageId: String,
    tapeId: String,
    remembered: Boolean,
  ) {
    gradeTapeReviewWithRating(
      notebookId = notebookId,
      pageId = pageId,
      tapeId = tapeId,
      rating = if (remembered) FsrsRating.GOOD else FsrsRating.AGAIN,
    )
  }

  override suspend fun gradeTapeReviewWithRating(
    notebookId: String,
    pageId: String,
    tapeId: String,
    rating: FsrsRating,
  ) {
    withContext(Dispatchers.IO) {
      ioMutex.withLock {
        ensureRoot()
        val f = objectsFile(notebookId, pageId)
        if (!f.exists()) return@withLock
        val objs = runCatching { json.decodeFromString<PageObjects>(f.readText()) }.getOrNull() ?: return@withLock
        val nextTapes = objs.tapes.map { t ->
          if (t.id == tapeId) FsrsScheduler.scheduleReview(t, rating) else t
        }
        atomicWrite(f, json.encodeToString(objs.copy(tapes = nextTapes)))
      }
    }
  }

  override suspend fun savePdfTextIndex(notebookId: String, pageTexts: Map<Int, String>) = withContext(Dispatchers.IO) {
    ioMutex.withLock {
      ensureRoot()
      writePdfTextIndexLocked(notebookId, pageTexts)
    }
  }

  override suspend fun loadOrBuildPdfTextIndex(notebookId: String): Map<Int, String> = withContext(Dispatchers.IO) {
    val existing = ioMutex.withLock { readPdfTextIndexLocked(notebookId) }
    if (existing != null) return@withContext existing
    val pdfFile = getPdfFile(notebookId)
    if (!pdfFile.exists()) return@withContext emptyMap()
    val extracted = PdfAdvancedHelper.extractPageTexts(pdfFile)
    ioMutex.withLock { writePdfTextIndexLocked(notebookId, extracted) }
    extracted
  }

  override suspend fun findMatchingNotebookIds(query: String): Set<String> = matchingPages(query,"すべて").keys
  override suspend fun matchingPages(query:String,scope:String): Map<String,Int> = withContext(Dispatchers.IO) {
    val terms = notebookSearchTerms(query)
    if (terms.isEmpty()) return@withContext emptyMap()
    val metas = ioMutex.withLock {
      ensureRoot()
      previewableNotebooksLocked()
    }
    val matches = mutableMapOf<String,Int>()
    val all=scope=="すべて"
    for (meta in metas) {
      coroutineContext.ensureActive()
      val remaining = terms.toMutableSet()
      fun checkText(text: String) {
        if (remaining.isEmpty() || text.isBlank()) return
        val key = notebookSearchKey(text)
        remaining.removeAll { term -> term in key }
      }
      var index=meta.lastViewedPageIndex.coerceAtLeast(0)
      if(all||scope=="タイトル")checkText(meta.title)
      if(all||scope=="タグ")meta.tags.forEach(::checkText)
      if (remaining.isNotEmpty() && (all||scope=="本文"||scope=="PDF")) {
        val doc = ioMutex.withLock { readDocumentLocked(meta.id) } ?: continue
        if(scope!="PDF") {
        doc.documentBlocks.forEach { block ->
          checkText(block.text)
          block.tableRows.forEach { it.forEach(::checkText) }
        }
        doc.audioClips.forEach { clip ->
          checkText(clip.title)
          checkText(clip.transcript)
          checkText(clip.aiSummary)
        }
        for ((n,page) in doc.pages.withIndex()) {
          if(remaining.isEmpty())break
          index=n
          checkText(page.recognizedHandwritingText)
          coroutineContext.ensureActive()
          if (remaining.isEmpty()) break
          val fields = ioMutex.withLock {
            val file = objectsFile(meta.id, page.id)
            recoverPageWrite<PageObjects>(file)
            if (!file.isFile) emptyList() else try {
              pageTextIndex.fields(file) { readJson<PageObjects>(file) }
            } catch (_: Exception) {
              emptyList()
            }
          }
          for (key in fields) {
            remaining.removeAll { term -> term in key }
            if (remaining.isEmpty()) break
          }
        }
        }
        if (scope!="本文" && remaining.isNotEmpty() && meta.hasPdf) {
          for((n,text) in loadOrBuildPdfTextIndex(meta.id)){
            checkText(text)
            if(remaining.isEmpty()){
              index=doc.pages.indexOfFirst{it.pdfPageIndex==n}.takeIf{it>=0}?:n.coerceIn(0,doc.pages.lastIndex.coerceAtLeast(0))
              break
            }
          }
        }
      }
      if (remaining.isEmpty()) matches[meta.id]=index
    }
    matches
  }

  override suspend fun collectCrossNotebookSnippets(
    query: String,
    maxSnippets: Int,
  ): List<CrossNotebookSnippet> = withContext(Dispatchers.IO) {
    val cleanQuery = query.trim()
    val tokens = tokenizeSearchQuery(cleanQuery)
    val active = ioMutex.withLock {
      ensureRoot()
      previewableNotebooksLocked()
    }
    // Preload or lazily index cached PDF texts for active PDF notebooks before scoring
    val pdfTextsByNotebook = HashMap<String, Map<Int, String>>()
    for (meta in active) {
      if (meta.hasPdf) {
        pdfTextsByNotebook[meta.id] = loadOrBuildPdfTextIndex(meta.id)
      }
    }

    ioMutex.withLock {
      val scored = mutableListOf<Pair<Int, CrossNotebookSnippet>>()
      for (meta in active) {
        val doc = readDocumentLocked(meta.id) ?: continue
        val pdfTexts = pdfTextsByNotebook[meta.id].orEmpty()
        if (doc.documentBlocks.isNotEmpty()) {
          val docText = doc.documentBlocks.joinToString("\n") { it.text }.trim()
          if (docText.isNotEmpty()) {
            val score = scoreSearchMatch(docText, meta.title, cleanQuery, tokens)
            scored.add(score to CrossNotebookSnippet(meta.id, meta.title, 0, extractCenteredSnippet(docText, tokens, 600)))
          }
        }
        doc.pages.forEachIndexed { idx, page ->
          val sb = StringBuilder()
          if (page.recognizedHandwritingText.isNotBlank()) {
            sb.append(page.recognizedHandwritingText).append('\n')
          }
          val pdfPageText = page.pdfPageIndex?.let { pdfTexts[it] }.orEmpty()
          if (pdfPageText.isNotBlank()) {
            sb.append(pdfPageText).append('\n')
          }
          val objsFile = objectsFile(meta.id, page.id)
          if (objsFile.exists()) {
            val objs = runCatching { json.decodeFromString<PageObjects>(objsFile.readText()) }.getOrNull()
            objs?.textBoxes?.forEach { if (it.text.isNotBlank()) sb.append(it.text).append('\n') }
            objs?.stickyNotes?.forEach { sb.append(it.title).append(' ').append(it.body).append('\n') }
            objs?.tables?.forEach { tbl ->
              val cells = tbl.cells.filter { it.isNotBlank() }.joinToString(" | ")
              if (cells.isNotBlank()) sb.append(cells).append('\n')
            }
          }
          doc.audioClips.filter { it.pageIndex == idx }.forEach { clip ->
            if (clip.aiSummary.isNotBlank()) sb.append(clip.aiSummary).append('\n')
            if (clip.transcript.isNotBlank()) sb.append(clip.transcript).append('\n')
          }
          val text = sb.toString().trim()
          if (text.isNotEmpty()) {
            val score = scoreSearchMatch(text, meta.title, cleanQuery, tokens)
            scored.add(score to CrossNotebookSnippet(meta.id, meta.title, idx, extractCenteredSnippet(text, tokens, 500)))
          }
        }
      }
      val sorted = scored.sortedByDescending { it.first }
      val positiveHits = sorted.filter { it.first > 0 }
      val selected = if (positiveHits.isNotEmpty() || tokens.isEmpty()) {
        (if (positiveHits.isNotEmpty()) positiveHits else sorted).take(maxSnippets)
      } else {
        sorted.take(minOf(4, maxSnippets))
      }
      selected.map { it.second }
    }
  }

  override suspend fun loadClipboardHistory(): List<ClipboardEntry> = withContext(Dispatchers.IO) {
    ioMutex.withLock {
      ensureRoot()
      if (!clipboardFile.exists()) return@withLock emptyList()
      runCatching { json.decodeFromString<List<ClipboardEntry>>(clipboardFile.readText()) }.getOrDefault(emptyList())
    }
  }

  override suspend fun removeClipboardEntry(id: String) {
    withContext(Dispatchers.IO) {
      ioMutex.withLock {
        if (clipboardFile.exists()) {
          val next = json.decodeFromString<List<ClipboardEntry>>(clipboardFile.readText()).filterNot { it.id == id }
          atomicWrite(clipboardFile, json.encodeToString(next))
        }
      }
    }
  }

  override suspend fun pushClipboardEntry(text: String) {
    val clean = text.trim()
    if (clean.isEmpty()) return
    withContext(Dispatchers.IO) {
      ioMutex.withLock {
        ensureRoot()
        val current = if (clipboardFile.exists()) {
          runCatching { json.decodeFromString<List<ClipboardEntry>>(clipboardFile.readText()) }.getOrDefault(emptyList())
        } else {
          emptyList()
        }
        val next = (listOf(ClipboardEntry(text = clean)) + current.filterNot { it.text == clean }).take(25)
        atomicWrite(clipboardFile, json.encodeToString(next))
      }
    }
  }

  override suspend fun loadStudyStats(): List<DailyStudyMetric> = withContext(Dispatchers.IO) {
    ioMutex.withLock {
      ensureRoot()
      if (!studyStatsFile.exists()) return@withLock emptyList()
      runCatching { json.decodeFromString<List<DailyStudyMetric>>(studyStatsFile.readText()) }.getOrDefault(emptyList())
    }
  }

  override suspend fun recordStudyActivity(
    strokesDelta: Int,
    focusMinutesDelta: Int,
    recordingMinutesDelta: Int,
    tapeReviewsDelta: Int,
  ) {
    if (strokesDelta == 0 && focusMinutesDelta == 0 && recordingMinutesDelta == 0 && tapeReviewsDelta == 0) return
    val todayKey = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
    withContext(Dispatchers.IO) {
      ioMutex.withLock {
        ensureRoot()
        val current = if (studyStatsFile.exists()) {
          runCatching { json.decodeFromString<List<DailyStudyMetric>>(studyStatsFile.readText()) }.getOrDefault(emptyList())
        } else {
          emptyList()
        }
        val existing = current.firstOrNull { it.dateKey == todayKey } ?: DailyStudyMetric(todayKey)
        val updated = existing.copy(
          strokeCount = (existing.strokeCount + strokesDelta).coerceAtLeast(0),
          focusMinutes = (existing.focusMinutes + focusMinutesDelta).coerceAtLeast(0),
          recordingMinutes = (existing.recordingMinutes + recordingMinutesDelta).coerceAtLeast(0),
          tapeReviewCount = (existing.tapeReviewCount + tapeReviewsDelta).coerceAtLeast(0),
        )
        val next = (current.filterNot { it.dateKey == todayKey } + updated)
          .sortedBy { it.dateKey }
          .takeLast(120)
        atomicWrite(studyStatsFile, json.encodeToString(next))
      }
    }
  }

  override suspend fun createQuickStartSampleNotebookIfNeeded(): NotebookMeta? = withContext(Dispatchers.IO) {
    val settings = loadSettings()
    val existing = readIndexLocked()
    if (settings.hasCreatedSampleNotebook || existing.isNotEmpty()) {
      if (!settings.hasCreatedSampleNotebook) {
        saveSettings(settings.copy(hasCreatedSampleNotebook = true))
      }
      return@withContext null
    }
    val now = System.currentTimeMillis()
    val p1 = PageMeta(id = UUID.randomUUID().toString(), layers = listOf(LayerMeta(name = "ガイド")))
    val p2 = PageMeta(
      id = UUID.randomUUID().toString(),
      layers = listOf(LayerMeta(name = "実践エリア")),
      templateOverride = PaperTemplate.CORNELL,
    )
    val meta = NotebookMeta(
      id = UUID.randomUUID().toString(),
      title = "Quick Start Guide（MyNoteの使い方）",
      mode = NotebookMode.PAGED,
      template = PaperTemplate.GRID,
      createdAtMs = now,
      updatedAtMs = now,
      pageIds = listOf(p1.id, p2.id),
      coverColorHex = COVER_COLOR_PRESETS[1],
      coverStyle = CoverStyle.SPINE_BAND,
      tags = listOf("ガイド", "サンプル"),
    )
    val p1Objects = PageObjects(
      textBoxes = listOf(
        TextBoxItem(
          x = 48f,
          y = 48f,
          widthDp = 680f,
          text = "まず、ここに一文字書いてみましょう\n① ペンで書く。指なら「指で移動」を押して「指で描く」に変更。\n② 同じペン色をもう一度押して、太さや手ブレ補正を調整。\n③ 右の暗記テープをタップして答えを確認。",
          fontSizeSp = 18f,
        ),
      ),
      stickyNotes = listOf(
        StickyNoteItem(
          x = 48f,
          y = 260f,
          title = "文字を動かすには",
          body = "「道具」から「なげなわ」を選び、書いた文字を囲みます。囲んだ中をドラッグして移動できます。",
          isExpanded = true,
        ),
      ),
      tapes = listOf(
        TapeItem(
          x = 340f,
          y = 260f,
          widthDp = 280f,
          heightDp = 48f,
          label = "タップで暗記テープを開閉",
        ),
      ),
      shapes = listOf(
        ShapeItem(
          type = ShapeType.ARROW,
          x1 = 340f,
          y1 = 360f,
          x2 = 620f,
          y2 = 360f,
        ),
      ),
      tables = listOf(
        TableItem(
          x = 48f,
          y = 440f,
          rows = 3,
          cols = 3,
          cells = listOf("機能", "ショートカット", "ポイント", "元に戻す・やり直す", "2本指・3本指", "タップで操作", "縦スペース", "ツールで下ドラッグ", "余白を後から挿入"),
        ),
      ),
    )
    val doc = NotebookDocument(meta = meta, pages = listOf(p1, p2))
    ioMutex.withLock {
      ensureRoot()
      writeDocumentLocked(doc)
      atomicWrite(objectsFile(meta.id, p1.id), json.encodeToString(p1Objects))
      val nextIndex = readIndexLocked() + meta
      writeIndexLocked(nextIndex)
      publishIndex(nextIndex)
    }
    saveSettings(settings.copy(hasCreatedSampleNotebook = true))
    meta
  }

  override suspend fun runSafAutoBackupIfConfigured(context: Context, force: Boolean): Boolean =
    withContext(Dispatchers.IO) {
      val currentSettings = loadSettings()
      val treeUriStr = currentSettings.autoBackupTreeUri
      if (treeUriStr.isBlank()) return@withContext false
      val now = System.currentTimeMillis()
      if (!force && (now - lastAutoBackupAttemptMs) < 5 * 60_000L) return@withContext false
      lastAutoBackupAttemptMs = now

      try {
        val treeUri = treeUriStr.toUri()
        val treeDocId = DocumentsContract.getTreeDocumentId(treeUri)
        val dirUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, treeDocId)
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, treeDocId)
        val targetName = "MyNote_AutoBackup.mynote-bundle.zip"
        var targetDocUri: Uri? = null
        context.contentResolver.query(
          childrenUri,
          arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
          ),
          null,
          null,
          null,
        )?.use { cursor ->
          val idIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
          val nameIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
          while (cursor.moveToNext()) {
            if (nameIdx >= 0 && cursor.getString(nameIdx) == targetName && idIdx >= 0) {
              targetDocUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, cursor.getString(idIdx))
              break
            }
          }
        }
        val finalUri = targetDocUri ?: DocumentsContract.createDocument(
          context.contentResolver,
          dirUri,
          "application/zip",
          targetName,
        ) ?: return@withContext false

        context.contentResolver.openOutputStream(finalUri, "wt")?.use { out ->
          exportAllNotebooksZip(out)
        } ?: return@withContext false

        saveSettings(currentSettings.copy(lastBackupAtMs = System.currentTimeMillis()))
        true
      } catch (_: Exception) {
        false
      }
    }

  override suspend fun loadPenBox(): List<PenSlot> = withContext(Dispatchers.IO) {
    ioMutex.withLock {
      ensureRoot()
      if (!penBoxFile.exists()) return@withLock defaultPenBox()
      try {
        val loaded = json.decodeFromString<List<PenSlot>>(penBoxFile.readText())
        if (loaded.isEmpty()) defaultPenBox() else loaded
      } catch (_: Exception) {
        defaultPenBox()
      }
    }
  }

  override suspend fun savePenBox(slots: List<PenSlot>) {
    withContext(Dispatchers.IO) {
      ioMutex.withLock {
        ensureRoot()
        atomicWrite(penBoxFile, json.encodeToString(slots))
      }
    }
  }

  override suspend fun loadSettings(): AppSettings = withContext(Dispatchers.IO) {
    ioMutex.withLock {
      ensureRoot()
      readSettingsLocked()
    }
  }

  override suspend fun saveSettings(settings: AppSettings) {
    val normalized = normalizeSettings(settings)
    withContext(Dispatchers.IO) {
      ioMutex.withLock {
        ensureRoot()
        secretStorage.saveApiKey(normalized.geminiApiKey)
        val sanitized = normalized.copy(geminiApiKey = "")
        writeSettingsLocked(sanitized)
      }
    }
    _settings.value = normalized
  }

  override suspend fun exportBackupZip(notebookId: String, outputStream: OutputStream) {
    withContext(Dispatchers.IO) {
      ioMutex.withLock {
        inkTail.flush()
        val notebookDir = File(notebooksDir, notebookId)
        if (!notebookDir.exists()) return@withLock
        ZipOutputStream(BufferedOutputStream(outputStream)).use { zip ->
          addDirectoryEntriesToZip(notebookDir, prefix = "", zip = zip)
        }
      }
    }
  }

  override suspend fun hasSyncableContent(): Boolean = withContext(Dispatchers.IO) {
    ioMutex.withLock {
      ensureRoot()
      val folders = readFoldersStrictLocked()
      val activeCount = readIndexStrictLocked().count { it.deletedAtMs == null }
      val tombstones = readTombstonesLocked()
      activeCount > 0 || folders.isNotEmpty() || tombstones.notebooks.isNotEmpty() || tombstones.folders.isNotEmpty()
    }
  }

  override suspend fun exportAllNotebooksZip(outputStream: OutputStream) {
    withContext(Dispatchers.IO) {
      ioMutex.withLock {
        ensureRoot()
        val folders = readFoldersStrictLocked()
        inkTail.flush()
        val activeIds = readIndexStrictLocked()
          .filter { it.deletedAtMs == null }
          .map { it.id }
        val tombstones = readTombstonesLocked()
        if (activeIds.isEmpty() &&
          folders.isEmpty() &&
          tombstones.notebooks.isEmpty() &&
          tombstones.folders.isEmpty()
        ) {
          throw EmptyBackupException("バックアップ対象のノート・フォルダが 0 件のため、空の ZIP 作成を中止しました。")
        }
        ZipOutputStream(BufferedOutputStream(outputStream)).use { zip ->
          val manifest = BundleManifest(
            version = 2,
            folders = folders,
            deletedNotebooks = tombstones.notebooks,
            deletedFolders = tombstones.folders,
            exportedAtMs = System.currentTimeMillis(),
          )
          val manifestBytes = json.encodeToString(manifest).toByteArray(Charsets.UTF_8)
          zip.putNextEntry(ZipEntry("bundle_manifest.json"))
          zip.write(manifestBytes)
          zip.closeEntry()

          activeIds.forEach { nbId ->
            val nbDir = File(notebooksDir, nbId)
            if (nbDir.exists()) {
              addDirectoryEntriesToZip(nbDir, prefix = "notebooks/$nbId/", zip = zip)
            }
          }
        }
      }
    }
  }

  private fun addDirectoryEntriesToZip(
    sourceDir: File,
    prefix: String,
    zip: ZipOutputStream,
  ) {
    sourceDir.walkTopDown().filter { it.isFile }.forEach { file ->
      val relPath = prefix + file.relativeTo(sourceDir).path.replace(File.separatorChar, '/')
      zip.putNextEntry(ZipEntry(relPath))
      file.inputStream().use { it.copyTo(zip) }
      zip.closeEntry()
    }
  }

  override suspend fun importBackupZip(inputStream: InputStream): NotebookMeta? =
    importBackupOrBundleZip(inputStream).firstOrNull()

  private data class ExtractedNotebookEntry(
    val doc: NotebookDocument,
    val sourceDir: File,
  )

  override suspend fun mergeBackupOrBundleZip(inputStream: InputStream): BackupMergeReport =
    withContext(Dispatchers.IO) {
      val tempDir = File(rootDir, "merge_${UUID.randomUUID()}")
      try {
        tempDir.mkdirs()
        extractZipSafely(inputStream, tempDir)

        val manifestFile = File(tempDir, "bundle_manifest.json")
        val manifest = if (manifestFile.exists()) {
          json.decodeFromString<BundleManifest>(manifestFile.readText())
        } else {
          null
        }

        val remoteEntries = LinkedHashMap<String, ExtractedNotebookEntry>()
        val notebooksRoot = File(tempDir, "notebooks")
        if (notebooksRoot.exists() && notebooksRoot.isDirectory) {
          notebooksRoot.listFiles()?.filter { it.isDirectory }?.forEach { nbDir ->
            val metaFile = File(nbDir, "meta.json")
            if (metaFile.exists()) {
              val doc = runCatching { json.decodeFromString<NotebookDocument>(metaFile.readText()) }.getOrNull()
              if (doc != null) {
                remoteEntries[doc.meta.id] = ExtractedNotebookEntry(doc, nbDir)
              }
            }
          }
        } else if (manifest == null) {
          val rootMeta = File(tempDir, "meta.json")
          if (rootMeta.exists()) {
            val doc = runCatching { json.decodeFromString<NotebookDocument>(rootMeta.readText()) }.getOrNull()
            if (doc != null) {
              remoteEntries[doc.meta.id] = ExtractedNotebookEntry(doc, tempDir)
            }
          }
        }

        for(entry in remoteEntries.values) validateIncoming(entry.sourceDir,entry.doc)
        manifest?.deletedNotebooks?.forEach { component(it.id) }
        manifest?.deletedFolders?.forEach { component(it.id) }
        manifest?.folders?.forEach { component(it.id) }
        val remoteFolders = manifest?.folders.orEmpty()
        val remoteDeletedNb = manifest?.deletedNotebooks.orEmpty()
        val remoteDeletedFolders = manifest?.deletedFolders.orEmpty()

        if (remoteFolders.isEmpty() &&
          remoteEntries.isEmpty() &&
          remoteDeletedNb.isEmpty() &&
          remoteDeletedFolders.isEmpty()
        ) {
          val hasLocal = hasSyncableContent()
          return@withContext BackupMergeReport(
            localHasNewerOrExtraData = hasLocal,
            remoteWasEmpty = true,
          )
        }

        val (mergedFolders, updatedIndex, report) = ioMutex.withLock {
          ensureRoot()
          inkTail.flush()
          val localFolders = readFoldersStrictLocked()
          val localIndex = readIndexStrictLocked()
          val localTombstones = readTombstonesLocked()

          val mergedNbTombMap = LinkedHashMap<String, DeletedNotebookTombstone>()
          localTombstones.notebooks.forEach { t ->
            val prev = mergedNbTombMap[t.id]
            if (prev == null || t.deletedAtMs > prev.deletedAtMs) mergedNbTombMap[t.id] = t
          }
          remoteDeletedNb.forEach { t ->
            val prev = mergedNbTombMap[t.id]
            if (prev == null || t.deletedAtMs > prev.deletedAtMs) mergedNbTombMap[t.id] = t
          }

          val mergedFolderTombMap = LinkedHashMap<String, DeletedFolderTombstone>()
          localTombstones.folders.forEach { t ->
            val prev = mergedFolderTombMap[t.id]
            if (prev == null || t.deletedAtMs > prev.deletedAtMs) mergedFolderTombMap[t.id] = t
          }
          remoteDeletedFolders.forEach { t ->
            val prev = mergedFolderTombMap[t.id]
            if (prev == null || t.deletedAtMs > prev.deletedAtMs) mergedFolderTombMap[t.id] = t
          }

          val localFolderMap = localFolders.associateBy { it.id }
          val remoteFolderMap = remoteFolders.associateBy { it.id }
          val allFolderIds = (localFolderMap.keys + remoteFolderMap.keys).toList()

          var addedOrMergedFoldersCount = 0
          var deletedFoldersCount = 0
          var localHasNewer = false

          val rawMergedFolders = mutableListOf<NotebookFolder>()
          for (fid in allFolderIds) {
            val lf = localFolderMap[fid]
            val rf = remoteFolderMap[fid]
            val candidate = lf ?: rf ?: continue
            val tomb = mergedFolderTombMap[fid]
            if (tomb != null && tomb.deletedAtMs >= candidate.createdAtMs) {
              if (lf != null) deletedFoldersCount++
              continue
            }
            if (lf == null && rf != null) addedOrMergedFoldersCount++
            if (lf != null && rf == null) localHasNewer = true
            rawMergedFolders.add(candidate)
          }

          val validMergedFolderIds = rawMergedFolders.map { it.id }.toSet()
          val normalizedFolders = rawMergedFolders.map { f ->
            if (f.parentId != null && f.parentId !in validMergedFolderIds) f.copy(parentId = null) else f
          }
          writeFoldersLocked(normalizedFolders)

          val localNbMap = localIndex.associateBy { it.id }
          val allNbIds = (localNbMap.keys + remoteEntries.keys).toList()
          val nextIndex = mutableListOf<NotebookMeta>()
          var addedNotebooks = 0
          var updatedNotebooks = 0
          var deletedNotebooks = 0
          val savedCopies = mutableListOf<NotebookMeta>()

          for (nbId in allNbIds) {
            if (nbId.isBlank() || File(notebooksDir, nbId).canonicalFile.parentFile != notebooksDir.canonicalFile) {
              throw IOException("ノートの保存場所が正しくありません")
            }
            val localMeta = localNbMap[nbId]
            val remoteEntry = remoteEntries[nbId]
            val localActiveUpdated = localMeta?.takeIf { it.deletedAtMs == null }?.updatedAtMs ?: -1L
            val remoteUpdated = remoteEntry?.doc?.meta?.updatedAtMs ?: -1L
            val tomb = mergedNbTombMap[nbId]
            val maxActiveUpdated = maxOf(localActiveUpdated, remoteUpdated)

            val remoteDeletes = tomb != null && tomb.deletedAtMs >= maxActiveUpdated
            if (localMeta != null && (remoteDeletes || remoteUpdated > localActiveUpdated)) {
              // Retain an unsynced local revision outside the live sync set.
              if (localMeta.deletedAtMs == null && localActiveUpdated > localMeta.driveSyncedAtMs &&
                localActiveUpdated > localMeta.createdAtMs) {
                val original = readDocumentLocked(nbId) ?: throw IOException("端末版の読み込みに失敗しました")
                val copy = localMeta.copy(
                  id = UUID.randomUUID().toString(),
                  title = "同期前・${localMeta.title}",
                  deletedAtMs = System.currentTimeMillis(),
                  driveSyncedAtMs = 0L,
                )
                val backup = File(notebooksDir, copy.id)
                File(notebooksDir, nbId).copyRecursively(backup, overwrite = false)
                writeDocumentLocked(original.copy(meta = copy))
                savedCopies.add(copy)
                writeIndexLocked(localIndex + savedCopies)
                nextIndex.add(copy)
              }
            }

            when {
              tomb != null && tomb.deletedAtMs >= maxActiveUpdated -> {
                if (localMeta != null) {
                  File(notebooksDir, nbId).deleteRecursively()
                  appContext?.let { PdfEditPreviewCache.deleteNotebookCache(it, nbId) }
                  if (localMeta.deletedAtMs == null) deletedNotebooks++
                }
              }
              localMeta == null && remoteEntry != null -> {
                val targetDir = File(notebooksDir, nbId)
                if (targetDir.exists()) throw IOException("未登録のノートを保護するため同期を停止しました")
                replaceSyncedDirectory(targetDir, remoteEntry.sourceDir)
                val cleanMeta = remoteEntry.doc.meta.copy(
                  deletedAtMs = null,
                  folderId = remoteEntry.doc.meta.folderId?.takeIf { it in validMergedFolderIds },
                )
                writeDocumentLocked(remoteEntry.doc.copy(meta = cleanMeta))
                nextIndex.add(cleanMeta)
                addedNotebooks++
              }
              localMeta != null && remoteEntry != null && remoteUpdated > localActiveUpdated -> {
                val targetDir = File(notebooksDir, nbId)
                replaceSyncedDirectory(targetDir, remoteEntry.sourceDir)
                val cleanMeta = remoteEntry.doc.meta.copy(
                  deletedAtMs = null,
                  folderId = remoteEntry.doc.meta.folderId?.takeIf { it in validMergedFolderIds },
                )
                writeDocumentLocked(remoteEntry.doc.copy(meta = cleanMeta))
                nextIndex.add(cleanMeta)
                updatedNotebooks++
              }
              localMeta != null -> {
                val fixedFolder = localMeta.folderId?.takeIf { it in validMergedFolderIds }
                val finalMeta = if (fixedFolder != localMeta.folderId) {
                  readDocumentLocked(nbId)?.let { d ->
                    writeDocumentLocked(d.copy(meta = d.meta.copy(folderId = fixedFolder)))
                  }
                  localMeta.copy(folderId = fixedFolder)
                } else {
                  localMeta
                }
                nextIndex.add(finalMeta)
                if (finalMeta.deletedAtMs == null && (localActiveUpdated > remoteUpdated || remoteEntry == null)) {
                  localHasNewer = true
                }
              }
            }
          }

          val remoteNbTombMap = remoteDeletedNb.associateBy { it.id }
          if (mergedNbTombMap.any { (id, t) ->
              val rt = remoteNbTombMap[id]
              rt == null || t.deletedAtMs > rt.deletedAtMs
            }
          ) {
            localHasNewer = true
          }
          val remoteFolderTombMap = remoteDeletedFolders.associateBy { it.id }
          if (mergedFolderTombMap.any { (id, t) ->
              val rt = remoteFolderTombMap[id]
              rt == null || t.deletedAtMs > rt.deletedAtMs
            }
          ) {
            localHasNewer = true
          }

          writeIndexLocked(nextIndex)
          writeTombstonesLocked(
            SyncTombstones(
              notebooks = mergedNbTombMap.values.toList(),
              folders = mergedFolderTombMap.values.toList(),
            ),
          )
          Triple(
            normalizedFolders,
            nextIndex,
            BackupMergeReport(
              savedLocalCopies = savedCopies.size,
              addedNotebooks = addedNotebooks,
              updatedNotebooks = updatedNotebooks,
              deletedNotebooks = deletedNotebooks,
              mergedFolders = addedOrMergedFoldersCount,
              deletedFolders = deletedFoldersCount,
              localHasNewerOrExtraData = localHasNewer,
              remoteWasEmpty = false,
            ),
          )
        }
        _folders.value = mergedFolders
        publishIndex(updatedIndex)
        report
      } finally {
        tempDir.deleteRecursively()
      }
    }

  override suspend fun importBackupOrBundleZip(inputStream: InputStream): List<NotebookMeta> =
    withContext(Dispatchers.IO) {
      val tempDir = File(rootDir, "import_${UUID.randomUUID()}")
      try {
        tempDir.mkdirs()
        extractZipSafely(inputStream, tempDir)

        val manifestFile = File(tempDir, "bundle_manifest.json")
        if (manifestFile.exists()) {
          val manifest = json.decodeFromString<BundleManifest>(manifestFile.readText())
          val incomingBooks=File(tempDir,"notebooks").listFiles().orEmpty().filter { it.isDirectory }
          for(dir in incomingBooks) {
            val file=File(dir,"meta.json")
            require(file.isFile) { "ノートの情報が不足しています" }
            validateIncoming(dir,readJson<NotebookDocument>(file))
          }
          val (updatedFolders, updatedIndex, importedList) = ioMutex.withLock {
            ensureRoot()
            val nextFolders = readFoldersLocked().toMutableList()
            val folderIdMap = mutableMapOf<String, String>()
            manifest.folders.forEach { incoming ->
              val existingByName = nextFolders.firstOrNull { it.name == incoming.name }
              if (existingByName != null) {
                folderIdMap[incoming.id] = existingByName.id
              } else {
                val created = incoming.copy(id = UUID.randomUUID().toString())
                nextFolders.add(created)
                folderIdMap[incoming.id] = created.id
              }
            }
            val oldFolders=readFoldersLocked()
            val oldIndex=readIndexLocked()
            val nextIndex = oldIndex.toMutableList()
            val imported = mutableListOf<NotebookMeta>()
            try {
            incomingBooks.forEach { nbDir ->
              importExtractedNotebookLocked(
                sourceDir = nbDir,
                resolveFolderId = { fid -> fid?.let { folderIdMap[it] } },
              )?.let { meta ->
                nextIndex.add(meta)
                imported.add(meta)
              }
            }
            writeFoldersLocked(nextFolders)
            writeIndexLocked(nextIndex)
            } catch(error:Exception) {
              writeFoldersLocked(oldFolders)
              writeIndexLocked(oldIndex)
              imported.forEach { getNotebookDir(it.id).deleteRecursively() }
              throw error
            }
            Triple(nextFolders, nextIndex, imported.toList())
          }
          tempDir.deleteRecursively()
          _folders.value = updatedFolders
          publishIndex(updatedIndex)
          return@withContext importedList
        }

        val metaFile = File(tempDir, "meta.json")
        if (!metaFile.exists()) {
          tempDir.deleteRecursively()
          return@withContext emptyList()
        }

        val (updatedIndex, importedMeta) = ioMutex.withLock {
          ensureRoot()
          val existingFolderIds = readFoldersLocked().map { it.id }.toSet()
          val meta = importExtractedNotebookLocked(
            sourceDir = tempDir,
            resolveFolderId = { fid -> fid?.takeIf { it in existingFolderIds } },
          ) ?: return@withLock readIndexLocked() to null
          val current = readIndexLocked() + meta
          writeIndexLocked(current)
          current to meta
        }
        tempDir.deleteRecursively()
        if (importedMeta != null) {
          publishIndex(updatedIndex)
          listOf(importedMeta)
        } else {
          emptyList()
        }
      } catch (_: Exception) {
        tempDir.deleteRecursively()
        emptyList()
      }
    }

  private fun extractZipSafely(inputStream: InputStream, targetDir: File) {
    val canonicalRoot = targetDir.canonicalPath + File.separator
    ZipInputStream(BufferedInputStream(inputStream)).use { zip ->
      var entryCount = 0
      var totalUncompressedBytes = 0L
      val buffer = ByteArray(16 * 1024)
      var entry = zip.nextEntry
      while (entry != null) {
        entryCount++
        if (entryCount > MAX_ZIP_ENTRIES) {
          throw IllegalStateException("Backup archive exceeds maximum entry count")
        }
        if (!entry.isDirectory) {
          val dest = File(targetDir, entry.name)
          if (dest.canonicalPath.startsWith(canonicalRoot)) {
            dest.parentFile?.mkdirs()
            dest.outputStream().use { out ->
              while (true) {
                val read = zip.read(buffer)
                if (read <= 0) break
                totalUncompressedBytes += read
                if (totalUncompressedBytes > MAX_ZIP_UNCOMPRESSED_BYTES) {
                  throw IllegalStateException("Backup archive exceeds uncompressed size limit")
                }
                out.write(buffer, 0, read)
              }
            }
          }
        }
        zip.closeEntry()
        entry = zip.nextEntry
      }
    }
  }

  private fun importExtractedNotebookLocked(
    sourceDir: File,
    resolveFolderId: (String?) -> String?,
  ): NotebookMeta? {
    val metaFile = File(sourceDir, "meta.json")
    if (!metaFile.exists()) return null
    val doc = json.decodeFromString<NotebookDocument>(metaFile.readText())
    validateIncoming(sourceDir,doc)
    val newId = UUID.randomUUID().toString()
    val importedMeta = doc.meta.copy(
      id = newId,
      deletedAtMs = null,
      updatedAtMs = System.currentTimeMillis(),
      folderId = resolveFolderId(doc.meta.folderId),
    )
    val importedDoc = doc.copy(meta = importedMeta)
    val finalDir = File(notebooksDir, newId)
    require(!finalDir.exists())
    try {
      if(!sourceDir.renameTo(finalDir)) check(sourceDir.copyRecursively(finalDir))
      atomicWrite(File(finalDir,"meta.json"),json.encodeToString(importedDoc))
    } catch(e:Exception) { finalDir.deleteRecursively();throw e }
    return importedMeta
  }

  private fun ensureRoot() {
    if (!rootDir.exists()) rootDir.mkdirs()
    if (!notebooksDir.exists()) notebooksDir.mkdirs()
    if (rollbackDir.exists()) recoverVault()
    // Initialize only a genuinely empty library, before the first document is created.
    if (!indexFile.exists() && !indexMirror.exists()) {
      val existing = notebooksDir.listFiles() ?: throw IOException("ノートの保存先を確認できません")
      if (existing.none { File(it, "meta.json").isFile } && File(rootDir, "sync-rollback").listFiles().isNullOrEmpty()) {
        writeIndexLocked(emptyList())
      }
    }
  }

  private fun recoverInterruptedSync() {
    val pending = File(rootDir, "sync-rollback")
    for (previous in pending.listFiles().orEmpty()) {
      if (!previous.isDirectory || !File(previous, "meta.json").isFile) continue
      val target = File(notebooksDir, previous.name)
      if (!target.exists()) {
        if (!previous.renameTo(target)) throw IOException("同期前のファイルを復元できません")
      } else if (File(target, "meta.json").isFile) {
        previous.deleteRecursively()
      }
    }
  }

  private fun replaceSyncedDirectory(target: File, source: File) {
    component(target.name)
    validateIncoming(source,readJson<NotebookDocument>(File(source,"meta.json")))
    val staged = File(rootDir, "incoming-${UUID.randomUUID()}")
    val pending = File(rootDir, "sync-rollback").apply { mkdirs() }
    val previous = File(pending, target.name)
    if (previous.exists()) throw IOException("同期前のファイルを保護しています。アプリを開き直してください")
    try {
      source.copyRecursively(staged, overwrite = false)
      if (target.exists() && !target.renameTo(previous)) throw IOException("同期前のノートを退避できません")
      if (!staged.renameTo(target)) {
        if (previous.exists()) previous.renameTo(target)
        throw IOException("同期を中断しました。空き容量を確認してください")
      }
      previous.deleteRecursively()
    } finally {
      staged.deleteRecursively()
    }
  }

  private val indexMirror get() = File(rootDir, "index.recovery.json")

  private fun readIndexLocked(): List<NotebookMeta> = readIndexStrictLocked()

  private fun readIndexStrictLocked(): List<NotebookMeta> {
    if (!indexFile.exists() && !indexMirror.exists()) {
      throw IOException("ノート一覧が見つかりません。元のデータは保持しています")
    }
    return try {
      json.decodeFromString<List<NotebookMeta>>(indexFile.readText())
    } catch (failure: Exception) {
      val raw = try {
        indexMirror.readText()
      } catch (_: IOException) {
        throw IOException("ノート一覧を読み込めません。元のファイルを保持しました", failure)
      }
      val recovered = try {
        json.decodeFromString<List<NotebookMeta>>(raw)
      } catch (error: Exception) {
        throw IOException("ノート一覧の復旧用コピーも読み込めません", error)
      }
      if (recovered.any { !File(File(notebooksDir, it.id), "meta.json").isFile }) {
        throw IOException("復旧用の一覧と保存内容が一致しません")
      }
      atomicWrite(indexFile, raw)
      recovered
    }
  }

  private fun writeIndexLocked(items: List<NotebookMeta>) {
    vaultDirty()
    val raw = json.encodeToString(items)
    atomicWrite(indexFile, raw)
    try {
      atomicWrite(indexMirror, raw)
    } catch (_: IOException) {
      // Never restore an outdated list after a deletion.
      indexMirror.delete()
    }
  }

  private val folderMirror get() = File(rootDir, "folders.recovery.json")

  private fun readFoldersLocked(): List<NotebookFolder> = readFoldersStrictLocked()

  private fun readFoldersStrictLocked(): List<NotebookFolder> {
    if (!foldersFile.exists() && !folderMirror.exists()) return emptyList()
    return try {
      json.decodeFromString<List<NotebookFolder>>(foldersFile.readText())
    } catch (failure: Exception) {
      val raw: String
      val recovered = try {
        raw = folderMirror.readText()
        json.decodeFromString<List<NotebookFolder>>(raw)
      } catch (_: Exception) {
        throw IOException("フォルダ一覧を読み込めません。元のファイルは保持しています", failure)
      }
      atomicWrite(foldersFile, raw)
      recovered
    }
  }

  private fun writeFoldersLocked(items: List<NotebookFolder>) {
    vaultDirty()
    val raw = json.encodeToString(items)
    atomicWrite(foldersFile, raw)
    try {
      atomicWrite(folderMirror, raw)
    } catch (_: IOException) {
      folderMirror.delete()
    }
  }

  private fun readTombstonesLocked(): SyncTombstones {
    if (!tombstonesFile.exists()) return SyncTombstones()
    // A damaged ledger must never be interpreted as an empty one.
    return readJson<SyncTombstones>(tombstonesFile)
  }

  private fun writeTombstonesLocked(tombstones: SyncTombstones) {
    vaultDirty()
    // An offline replica can still refer to any deletion. Only explicit restore removes it.
    atomicWrite(tombstonesFile, json.encodeToString(tombstones))
  }

  private fun upsertNotebookTombstoneLocked(notebookId: String, deletedAtMs: Long) {
    val cur = readTombstonesLocked()
    val updated = (cur.notebooks.filterNot { it.id == notebookId } + DeletedNotebookTombstone(notebookId, deletedAtMs))
    writeTombstonesLocked(cur.copy(notebooks = updated))
  }

  private fun removeNotebookTombstoneLocked(notebookId: String) {
    val cur = readTombstonesLocked()
    if (cur.notebooks.any { it.id == notebookId }) {
      writeTombstonesLocked(cur.copy(notebooks = cur.notebooks.filterNot { it.id == notebookId }))
    }
  }

  private fun upsertFolderTombstoneLocked(folderId: String, deletedAtMs: Long) {
    val cur = readTombstonesLocked()
    val updated = (cur.folders.filterNot { it.id == folderId } + DeletedFolderTombstone(folderId, deletedAtMs))
    writeTombstonesLocked(cur.copy(folders = updated))
  }

  private val settingsMirror get() = File(rootDir, "settings.recovery.json")

  private val mediaSecrets by lazy { SecretStorage(File(rootDir,"media-keys.bin"),"mynote_media_v76") }
  private fun AppSettings.keys76()=listOf(mediaSearchGiphyKey,mediaSearchUnsplashKey,mediaSearchPixabayKey,mediaSearchPexelsKey)
  private fun AppSettings.withKeys76(keys:List<String>)=copy(mediaSearchGiphyKey=keys[0],mediaSearchUnsplashKey=keys[1],
    mediaSearchPixabayKey=keys[2],mediaSearchPexelsKey=keys[3])

  private fun writeSettingsLocked(sanitized: AppSettings) {
    val keys=sanitized.keys76()
    val payload=if(keys.all { it.isEmpty() }) "" else json.encodeToString(keys)
    if(mediaSecrets.loadApiKey()!=payload) {
      mediaSecrets.saveApiKey(payload)
      check(mediaSecrets.loadApiKey()==payload) { "検索キーを保存できませんでした" }
    }
    val raw = json.encodeToString(sanitized.withKeys76(List(4){""}).copy(geminiApiKey = ""))
    runCatching { atomicWrite(File(rootDir,"appearance.json"),json.encodeToString(sanitized.themePreset)) }
    // Never fall back to obsolete lock settings after a successful change.
    if (settingsMirror.exists() && !settingsMirror.delete()) throw IOException("設定の更新に失敗しました")
    atomicWrite(settingsFile, raw)
    try {
      atomicWrite(settingsMirror, raw)
    } catch (_: IOException) {
      // The primary file is already committed.
    }
  }

  private var checkedLegacyDrive = false

  private fun readSettingsLocked(): AppSettings {
    // Old versions also wrote the Drive fields into the recovery settings.
    // Decode both formats through the normal recovery path before rewriting.
    var dropLegacyFields = false
    if (!checkedLegacyDrive) {
      val legacyToken = File(rootDir, "drive_token.bin")
      if (legacyToken.exists()) legacyToken.delete()
      rootDir.listFiles { _, name -> name.startsWith("drive_token.bin.") && name.endsWith(".tmp") }
        ?.forEach { it.delete() }
      dropLegacyFields = listOf(settingsFile, settingsMirror).any { source ->
        source.isFile && runCatching {
          val raw = source.readText()
          "googleDriveAccessToken" in raw || "isGoogleDriveLinked" in raw || "drivePdfAutoMirror" in raw
        }.getOrDefault(false)
      }
    }
    val parsed = if (!settingsFile.exists() && !settingsMirror.exists()) {
      runCatching { AppSettings(themePreset=json.decodeFromString<AppThemePreset>(File(rootDir,"appearance.json").readText())) }
        .getOrDefault(AppSettings())
    } else {
      try {
        json.decodeFromString<AppSettings>(settingsFile.readText())
      } catch (failure: Exception) {
        val recovered = try {
          json.decodeFromString<AppSettings>(settingsMirror.readText())
        } catch (_: Exception) {
          throw IOException("設定を復元できません。元の設定は保持しています", failure)
        }
        atomicWrite(settingsFile, json.encodeToString(recovered))
        recovered
      }
    }
    // Migrate legacy plaintext keys from settings.json into encrypted storage automatically
    val storedKey = secretStorage.loadApiKey()
    val legacy=parsed.keys76().any { it.isNotEmpty() }
    val media=if(legacy) parsed.keys76() else runCatching {
      json.decodeFromString<List<String>>(mediaSecrets.loadApiKey()).also { require(it.size==4) }
    }.getOrDefault(parsed.keys76())
    var rewriteSettings = dropLegacyFields || legacy
    val effectiveKey = if (storedKey.isNotEmpty()) {
      storedKey
    } else if (parsed.geminiApiKey.isNotBlank()) {
      secretStorage.saveApiKey(parsed.geminiApiKey)
      rewriteSettings = true
      parsed.geminiApiKey
    } else {
      ""
    }
    val normalized = normalizeSettings(
      parsed.withKeys76(media).copy(
        geminiApiKey = effectiveKey,
      ),
    )
    if (rewriteSettings || parsed.geminiModel == "gemini-2.5-flash") {
      val sanitized = normalized.copy(geminiApiKey = "")
      writeSettingsLocked(sanitized)
    }
    checkedLegacyDrive = true
    return normalized
  }

  private fun normalizeSettings(raw: AppSettings): AppSettings {
    val migratedModel = raw.geminiModel.trim().let { m ->
      if (m.isEmpty() || m == "gemini-2.5-flash") DEFAULT_GEMINI_MODEL else m
    }
    val distinctColors = mutableListOf<Long>()
    val seenRgb = mutableSetOf<Long>()
    (raw.recentPenColors + DEFAULT_RECENT_PEN_COLORS).forEach { colorHex ->
      val rgb = colorHex and 0xFFFFFFL
      if (distinctColors.size < 5 && seenRgb.add(rgb)) {
        distinctColors.add(0xFF000000L or rgb)
      }
    }
    return raw.copy(
      geminiModel = migratedModel,
      recentPenColors = distinctColors,
    )
  }

  private fun readDocumentLocked(notebookId: String): NotebookDocument? {
    inkTail.flush()
    val file=notebooksDir.within(notebookId,"meta.json")
    try {
      recoverPageWrite<NotebookDocument>(file)
      if(!file.exists()) {
        if(file.parentFile?.isDirectory==true || readIndexStrictLocked().any { it.id==notebookId && it.deletedAtMs==null })
          damaged(notebookId,"metadata")
        return null
      }
      return readJson<NotebookDocument>(file).checkedDocument(notebookId)
    } catch(e:Exception) {
      damaged(notebookId,"metadata")
      return null
    }
  }

  private fun writeDocumentLocked(doc: NotebookDocument) {
    doc.checkedDocument()
    val dir=getNotebookDir(doc.meta.id)
    val file=File(dir,"meta.json")
    if(file.isFile && doc.meta.id !in blocked.value) {
      val previous=File(rootDir,"metadata-history").within(doc.meta.id+".json")
      previous.parentFile?.mkdirs()
      // Keep a link to the previous inode. Atomic rename never edits it in place.
      val next=File(previous.parentFile,previous.name+".next")
      runCatching {
        next.delete()
        java.nio.file.Files.createLink(next.toPath(),file.toPath())
        replaceFile(next,previous)
      }.onFailure { runCatching { atomicWrite(previous,file.readText()) } }
    }
    atomicWrite(file,json.encodeToString(doc),true)
  }

  private fun layerFile(notebookId: String, pageId: String, layerId: String): File =
    notebooksDir.within(notebookId,"pages",pageId,"layers",component(layerId)+".json")

  private fun pdfTextIndexFile(notebookId: String): File =
    File(File(notebooksDir, notebookId), "pdf_text_index.json")

  private fun readPdfTextIndexLocked(notebookId: String): Map<Int, String>? {
    val file = pdfTextIndexFile(notebookId)
    if (!file.exists()) return null
    return runCatching {
      val rawMap = json.decodeFromString<Map<String, String>>(file.readText())
      rawMap.entries.mapNotNull { (k, v) -> k.toIntOrNull()?.let { it to v } }.toMap()
    }.getOrNull()
  }

  private fun writePdfTextIndexLocked(notebookId: String, pageTexts: Map<Int, String>) {
    val stringKeyed = pageTexts.entries.associate { (k, v) -> k.toString() to v }
    atomicWrite(pdfTextIndexFile(notebookId), json.encodeToString(stringKeyed))
  }

  private fun objectsFile(notebookId: String, pageId: String): File =
    notebooksDir.within(notebookId,"pages",pageId,"objects.json")

  // A .ready file is published only after the complete write and fsync.
  // Never promote an incomplete .tmp file over a previously saved page.
  private inline fun <reified T> recoverPageWrite(target: File) {
    val ready = File(target.parentFile, target.name + ".ready")
    if (!ready.isFile) return
    try {
      readJson<T>(ready)
    } catch (invalid: kotlinx.serialization.SerializationException) {
      if (!target.isFile) throw invalid
      return
    }
    replaceFile(ready, target)
    pageTextIndex.invalidate(target)
  }

  private fun replaceFile(from: File, to: File) {
    java.nio.file.Files.move(from.toPath(), to.toPath(),
      java.nio.file.StandardCopyOption.ATOMIC_MOVE, java.nio.file.StandardCopyOption.REPLACE_EXISTING)
  }

  private fun atomicWrite(target: File, content: String, stagePage: Boolean = false) =
    atomicStream(target, stagePage) { it.write(content.toByteArray(Charsets.UTF_8)) }

  private fun atomicStream(target: File, stagePage: Boolean, write: (OutputStream) -> Unit) {
    target.parentFile?.mkdirs()
    val tmp = File(target.parentFile, "${target.name}.${UUID.randomUUID()}.tmp")
    try {
      tmp.outputStream().use { stream ->
        write(stream)
        stream.fd.sync()
      }
      if (stagePage) {
        val ready = File(target.parentFile, target.name + ".ready")
        replaceFile(tmp, ready)
        replaceFile(ready, target)
      } else replaceFile(tmp, target)
    } finally {
      tmp.delete()
    }
  }

  private fun publishIndex(allItems: List<NotebookMeta>) {
    val active = allItems.filter { it.deletedAtMs == null }
      .sortedWith(compareByDescending<NotebookMeta> { it.isPinned }.thenByDescending { it.updatedAtMs })
    val trashed = allItems.filter { it.deletedAtMs != null }
      .sortedByDescending { it.deletedAtMs }
    _notebooks.value = active
    _trashedNotebooks.value = trashed
    appContext?.let { com.mynote.app.widget.MyNoteHomeWidgetProvider.requestUpdate(it) }
  }

  override suspend fun toggleFolderLock(folderId: String) {
    val updated = withContext(Dispatchers.IO) {
      ioMutex.withLock {
        ensureRoot()
        val next = readFoldersLocked().map {
          if (it.id == folderId) it.copy(isLocked = !it.isLocked) else it
        }
        writeFoldersLocked(next)
        next
      }
    }
    _folders.value = updated
    appContext?.let { com.mynote.app.widget.MyNoteHomeWidgetProvider.requestUpdate(it) }
  }

  override suspend fun reorderFolders(ids: List<String>) = withContext(Dispatchers.IO) {
    ioMutex.withLock {
      ensureRoot()
      val all = readFoldersLocked().sortedBy { it.sortOrder }
      val lookup = all.associateBy { it.id }
      val requested = ids.distinct().mapNotNull { lookup[it] }
      if (requested.map { it.parentId }.distinct().size > 1) return@withLock
      val changed = requested.mapTo(hashSetOf()) { it.id }
      val order = requested.iterator()
      val next = all.mapIndexed { i, f -> (if (f.id in changed) order.next() else f).copy(sortOrder = i) }
      writeFoldersLocked(next)
      _folders.value = next
    }
  }

  override suspend fun moveFolderOrder(folderId: String, moveUp: Boolean) {
    val updated = withContext(Dispatchers.IO) {
      ioMutex.withLock {
        ensureRoot()
        val list = readFoldersLocked().sortedBy { it.sortOrder }.toMutableList()
        val idx = list.indexOfFirst { it.id == folderId }
        if (idx < 0) return@withLock list
        val swapIdx = if (moveUp) idx - 1 else idx + 1
        if (swapIdx in list.indices) {
          val item = list.removeAt(idx)
          list.add(swapIdx, item)
        }
        val reindexed = list.mapIndexed { i, folder -> folder.copy(sortOrder = i) }
        writeFoldersLocked(reindexed)
        reindexed
      }
    }
    _folders.value = updated.sortedBy { it.sortOrder }
  }

  override suspend fun saveWebDavPassword(password: String) = withContext(Dispatchers.IO) {
    ioMutex.withLock {
      ensureRoot()
      webDavSecretStorage.saveApiKey(password)
    }
  }

  override suspend fun loadWebDavPassword(): String = withContext(Dispatchers.IO) {
    ioMutex.withLock {
      ensureRoot()
      webDavSecretStorage.loadApiKey()
    }
  }

  override suspend fun loadQuizHistory(notebookId: String?): List<QuizAttemptRecord> = withContext(Dispatchers.IO) {
    ioMutex.withLock {
      ensureRoot()
      if (!quizHistoryFile.exists()) return@withLock emptyList()
      val all = runCatching {
        json.decodeFromString<List<QuizAttemptRecord>>(quizHistoryFile.readText())
      }.getOrDefault(emptyList())
      if (notebookId.isNullOrBlank()) all else all.filter { it.notebookId == notebookId }
    }
  }

  override suspend fun saveQuizAttempt(record: QuizAttemptRecord) = withContext(Dispatchers.IO) {
    ioMutex.withLock {
      ensureRoot()
      val existing = if (quizHistoryFile.exists()) {
        runCatching { json.decodeFromString<List<QuizAttemptRecord>>(quizHistoryFile.readText()) }.getOrDefault(emptyList())
      } else emptyList()
      val updated = (listOf(record) + existing).take(100)
      atomicWrite(quizHistoryFile, json.encodeToString(updated))
    }
  }

  override suspend fun exportAllAudioToZip(notebookId: String, outputStream: OutputStream) = withContext(Dispatchers.IO) {
    val doc = loadNotebookDocument(notebookId) ?: return@withContext
    val nbDir = File(notebooksDir, notebookId)
    val audioDir = File(nbDir, "audio")
    ZipOutputStream(BufferedOutputStream(outputStream)).use { zos ->
      doc.audioClips.forEachIndexed { idx, clip ->
        val file = File(audioDir, clip.fileName)
        if (file.exists() && file.isFile) {
          val safeTitle = clip.title.replace(Regex("""[\\/:*?"<>|]"""), "_").ifBlank { "audio_${idx + 1}" }
          val ext = file.extension.ifBlank { "m4a" }
          zos.putNextEntry(ZipEntry("${idx + 1}_$safeTitle.$ext"))
          file.inputStream().buffered().use { it.copyTo(zos) }
          zos.closeEntry()
          if (clip.transcript.isNotBlank() || clip.aiSummary.isNotBlank()) {
            zos.putNextEntry(ZipEntry("${idx + 1}_${safeTitle}_notes.txt"))
            val text = buildString {
              appendLine("Title: ${clip.title}")
              if (clip.bookmarks.isNotEmpty()) {
                appendLine("Bookmarks:")
                clip.bookmarks.forEach { bm -> appendLine(" - ${bm.offsetMs / 1000}s: ${bm.label}") }
              }
              if (clip.aiSummary.isNotBlank()) appendLine("\n[AI Summary]\n${clip.aiSummary}")
              if (clip.transcript.isNotBlank()) appendLine("\n[Transcript]\n${clip.transcript}")
            }
            zos.write(text.toByteArray(Charsets.UTF_8))
            zos.closeEntry()
          }
        }
      }
    }
  }

  override suspend fun createDigitalDiaryNotebook(
    plan: DigitalDiaryGenerator.GeneratedDiaryPlan,
    coverColorHex: Long,
    folderId: String?,
  ): NotebookMeta = withContext(Dispatchers.IO) {
    val createdMeta = ioMutex.withLock {
      ensureRoot()
      val now = System.currentTimeMillis()
      val meta = NotebookMeta(
        id = UUID.randomUUID().toString(),
        title = plan.title,
        mode = NotebookMode.PAGED,
        template = PaperTemplate.PLANNER,
        createdAtMs = now,
        updatedAtMs = now,
        pageIds = plan.pages.map { it.id },
        coverStyle = CoverStyle.FIRST_PAGE_THUMBNAIL,
        coverColorHex = coverColorHex,
        folderId = folderId,
      )
      val doc = NotebookDocument(
        meta = meta,
        pages = plan.pages,
        bookmarks = plan.bookmarks,
      )
      writeDocumentLocked(doc)
      for ((pageId, objs) in plan.objectsByPageId) {
        val file = objectsFile(meta.id, pageId)
        file.parentFile?.mkdirs()
        atomicWrite(file, json.encodeToString(objs))
      }
      val nextIndex = readIndexLocked() + meta
      writeIndexLocked(nextIndex)
      meta to nextIndex
    }
    publishIndex(createdMeta.second)
    createdMeta.first
  }

  override fun getNotebookDir(notebookId: String): File = notebooksDir.within(notebookId)

  override suspend fun listNotebooks(): List<NotebookMeta> = withContext(Dispatchers.IO) {
    ioMutex.withLock {
      ensureRoot()
      readIndexLocked().filter { it.deletedAtMs == null }
    }
  }

  override suspend fun duplicateNotebook(notebookId: String, stripInternalLinks: Boolean): NotebookMeta? {
    val res = withContext(Dispatchers.IO) {
      ioMutex.withLock {
        ensureRoot()
        val srcDir = File(notebooksDir, notebookId)
        val srcDoc = readDocumentLocked(notebookId) ?: return@withLock null
        val newId = UUID.randomUUID().toString()
        val now = System.currentTimeMillis()
        val dstDir = File(notebooksDir, newId)
        srcDir.copyRecursively(dstDir, overwrite = true)

        val cleanedBookmarks = if (stripInternalLinks) {
          srcDoc.bookmarks.filter { it.targetNotebookId.isNullOrBlank() && it.webUrl.isNullOrBlank() }
        } else {
          srcDoc.bookmarks
        }
        val dstMeta = srcDoc.meta.copy(
          id = newId,
          title = if (stripInternalLinks) "${srcDoc.meta.title} (複製・リンク除去)" else "${srcDoc.meta.title} (複製)",
          createdAtMs = now,
          updatedAtMs = now,
          deletedAtMs = null,
          isLocked = false,
        )
        val dstDoc = srcDoc.copy(meta = dstMeta, bookmarks = cleanedBookmarks)
        writeDocumentLocked(dstDoc)

        if (stripInternalLinks) {
          dstDoc.pages.forEach { page ->
            val objFile = objectsFile(newId, page.id)
            if (objFile.exists()) {
              val objs = runCatching { json.decodeFromString<PageObjects>(objFile.readText()) }.getOrNull()
              if (objs != null) {
                val stripped = objs.copy(
                  internalLinks = emptyList(),
                  referenceLinks = emptyList(),
                  textBoxes = objs.textBoxes.map { it.copy(linkedNotebookId = null, linkedPageIndex = null) },
                  images = objs.images.map { it.copy(linkedNotebookId = null, linkedPageIndex = null) },
                )
                atomicWrite(objFile, json.encodeToString(stripped))
              }
            }
          }
        }
        val nextIndex = readIndexLocked() + dstMeta
        writeIndexLocked(nextIndex)
        dstMeta to nextIndex
      }
    } ?: return null
    publishIndex(res.second)
    return res.first
  }

  override suspend fun importCustomFont(context: Context, uri: Uri, displayNameHint: String): String? = withContext(Dispatchers.IO) {
    runCatching {
      val dir = getFontDir()
      val baseName = displayNameHint.ifBlank { "custom_font_${System.currentTimeMillis()}.ttf" }
        .replace(Regex("[^A-Za-z0-9._\\-]"), "_")
      val target = File(dir, baseName)
      context.contentResolver.openInputStream(uri)?.use { inp ->
        target.outputStream().use { out -> inp.copyTo(out) }
      }
      require(target.exists() && target.length() > 128L) { "フォントファイルが空です" }
      val curSettings = loadSettings()
      val updated = (curSettings.customFontPaths + target.name).distinct()
      saveSettings(curSettings.copy(customFontPaths = updated, defaultHandwritingFontFileName = target.name))
      target.name
    }.getOrNull()
  }

  override suspend fun importOfficeOrEpubAsNotebook(
    context: Context,
    uri: Uri,
    title: String,
    extensionLower: String,
    folderId: String?,
    firstSection:Int,
    preparedSections:File?,
  ): NotebookMeta? = withContext(Dispatchers.IO) {
    val sections = if(preparedSections?.isFile==true)readSections(preparedSections,firstSection) else context.contentResolver.openInputStream(uri)?.use { inp ->
      OfficeAndEpubConverter.extractSectionsFromArchive(inp, extensionLower).drop((firstSection-1).coerceAtLeast(0))
    }.orEmpty()
    if (sections.isEmpty()) return@withContext null
    val tmpPdf = File(context.cacheDir, "office_import_${System.currentTimeMillis()}.pdf")
    try {
      val pages = OfficeAndEpubConverter.convertSectionsToPdf(
        sections = sections,
        outPdfFile = tmpPdf,
        landscapeSlides = extensionLower.equals("pptx", ignoreCase = true),
      )
      if (pages <= 0 || !tmpPdf.exists()) return@withContext null
      importPdfFileNotebook(
        pdfFile = tmpPdf,
        title = title.ifBlank { "インポート (${extensionLower.uppercase()})" },
        coverColorHex = COVER_COLOR_PRESETS[4],
        folderId = folderId,
      )
    } finally {
      tmpPdf.delete()
    }
  }

  override suspend fun createNotebookFromWebClip(urlString: String, folderId: String?): Result<NotebookMeta> {
    val ctx = appContext ?: return Result.failure(IllegalStateException("Context 未初期化"))
    val tmpPdf = File(ctx.cacheDir, "webclip_${System.currentTimeMillis()}.pdf")
    return try {
      val (article, pages) = WebClipperManager.fetchAndClipToPdf(urlString, tmpPdf).getOrElse {
        return Result.failure(it)
      }
      if (pages <= 0 || !tmpPdf.exists()) return Result.failure(IllegalStateException("PDF生成に失敗しました"))
      val meta = importPdfFileNotebook(
        pdfFile = tmpPdf,
        title = article.title.take(64),
        coverColorHex = COVER_COLOR_PRESETS[5],
        folderId = folderId,
      ) ?: return Result.failure(IllegalStateException("ノート作成に失敗しました"))
      val doc = loadNotebookDocument(meta.id)
      if (doc != null) {
        saveEditorSnapshot(doc,
          doc.copy(
            bookmarks = doc.bookmarks + ExcerptBookmark(
              label = "🌐 ${article.title.take(30)}",
              pageIndex = 0,
              worldX = 60f,
              worldY = 60f,
              webUrl = article.url,
            ),
          ),
        )
      }
      Result.success(meta)
    } finally {
      tmpPdf.delete()
    }
  }

  override suspend fun createNotebookFromMarkdown(
    title: String,
    blocks: List<DocumentBlock>,
    folderId: String?,
  ): NotebookMeta {
    val meta = createNotebook(
      title = title.ifBlank { "Markdown インポート" },
      mode = NotebookMode.DOCUMENT,
      template = PaperTemplate.BLANK,
      coverColorHex = COVER_COLOR_PRESETS[1],
      folderId = folderId,
    )
    val doc = loadNotebookDocument(meta.id)
    if (doc != null) {
      saveEditorSnapshot(doc,doc.copy(documentBlocks = blocks))
    }
    return meta
  }

  override suspend fun copyPageToNotebook(
    sourceNotebookId: String,
    sourcePageId: String,
    targetNotebookId: String,
  ): Boolean {
    val result = withContext(Dispatchers.IO) {
      ioMutex.withLock {
        ensureRoot()
        if (sourceNotebookId == targetNotebookId) return@withLock null
        inkTail.flush()
        writable(sourceNotebookId)
        writable(targetNotebookId)
        val srcDoc = readDocumentLocked(sourceNotebookId) ?: return@withLock null
        val srcPage = srcDoc.pages.firstOrNull { it.id == sourcePageId } ?: return@withLock null
        val dstDoc = readDocumentLocked(targetNotebookId) ?: return@withLock null

        val newPageId = UUID.randomUUID().toString()
        val copiedPage = srcPage.copy(
          id = newPageId,
          layers = srcPage.layers.ifEmpty { listOf(LayerMeta(name = "レイヤー 1")) },
        )
        // Copy layer strokes
        for (layer in copiedPage.layers) {
          val srcLayer = layerFile(sourceNotebookId, sourcePageId, layer.id)
          recoverPageWrite<SerializedLayerStrokes>(srcLayer)
          if (srcLayer.exists()) {
            val dstLayer = layerFile(targetNotebookId, newPageId, layer.id)
            dstLayer.parentFile?.mkdirs()
            srcLayer.copyTo(dstLayer, overwrite = true)
          }
        }
        // Copy page objects & referenced media files
        val srcObjFile = objectsFile(sourceNotebookId, sourcePageId)
        recoverPageWrite<PageObjects>(srcObjFile)
        if (srcObjFile.exists()) {
          val dstObjFile = objectsFile(targetNotebookId, newPageId)
          dstObjFile.parentFile?.mkdirs()
          srcObjFile.copyTo(dstObjFile, overwrite = true)
          val objs = readJson<PageObjects>(srcObjFile)
          objs?.images?.forEach { img ->
            val srcMedia = File(File(File(notebooksDir, sourceNotebookId), "media"), img.fileName)
            if (srcMedia.exists()) {
              val dstMedia = File(File(File(notebooksDir, targetNotebookId), "media"), img.fileName)
              dstMedia.parentFile?.mkdirs()
              if (!dstMedia.exists()) srcMedia.copyTo(dstMedia, overwrite = false)
            }
          }
          objs?.backgroundDecors?.forEach { dec ->
            val fn = dec.fileName
            if (!fn.isNullOrBlank()) {
              val srcMedia = File(File(File(notebooksDir, sourceNotebookId), "media"), fn)
              if (srcMedia.exists()) {
                val dstMedia = File(File(File(notebooksDir, targetNotebookId), "media"), fn)
                dstMedia.parentFile?.mkdirs()
                if (!dstMedia.exists()) srcMedia.copyTo(dstMedia, overwrite = false)
              }
            }
          }
        }
        // Copy source PDF if needed
        val pdfFileNames = listOfNotNull(
          copiedPage.pdfSourceFileName,
          if (copiedPage.pdfPageIndex != null && copiedPage.pdfSourceFileName == null) "source.pdf" else null,
        )
        var finalPage = copiedPage
        for (pdfName in pdfFileNames) {
          val srcPdf = if (pdfName == "source.pdf") {
            File(File(notebooksDir, sourceNotebookId), "source.pdf")
          } else {
            getPdfSourceFile(sourceNotebookId,pdfName)
          }
          check(srcPdf.isFile && srcPdf.length() > 0L) { "元のPDFが見つかりません" }
          run {
            val dstRelName = "copied_${UUID.randomUUID()}.pdf"
            val dstPdf = getPdfSourceFile(targetNotebookId,dstRelName)
            dstPdf.parentFile?.mkdirs()
            if (!dstPdf.exists()) srcPdf.copyTo(dstPdf, overwrite = false)
            finalPage = finalPage.copy(pdfSourceFileName = dstRelName)
          }
        }

        val now = System.currentTimeMillis()
        val updatedPages = dstDoc.pages + finalPage
        val updatedMeta = dstDoc.meta.copy(
          pageIds = updatedPages.map { it.id },
          updatedAtMs = now,
        )
        writeDocumentLocked(dstDoc.copy(meta = updatedMeta, pages = updatedPages))
        val updatedIndex = readIndexLocked().map {
          if (it.id == targetNotebookId) updatedMeta else it
        }
        writeIndexLocked(updatedIndex)
        updatedIndex
      }
    }
    if (result != null) {
      publishIndex(result)
      return true
    }
    return false
  }

  override suspend fun collectSmartAccessBundle(): SmartAccessBundle = withContext(Dispatchers.IO) {
    ioMutex.withLock {
      ensureRoot()
      val activeMetas = previewableNotebooksLocked()
      val todos = mutableListOf<SmartTodoItem>()
      val photos = mutableListOf<SmartMediaItem>()
      val audios = mutableListOf<SmartAudioItem>()
      val bookmarks = mutableListOf<SmartBookmarkItem>()

      for (meta in activeMetas) {
        val doc = readDocumentLocked(meta.id) ?: continue
        doc.documentBlocks.forEach { block ->
          if (block.type == DocumentBlockType.CHECKLIST && !block.checked && block.text.isNotBlank()) {
            todos.add(SmartTodoItem(meta.id, meta.title, block.text))
          }
        }
        doc.pages.forEachIndexed { pageIdx, p ->
          kotlinx.coroutines.currentCoroutineContext().ensureActive()
          val objFile = objectsFile(meta.id, p.id)
          if (objFile.exists()) {
            val objs = runCatching { readJson<PageObjects>(objFile) }.getOrNull()
            objs?.images?.forEach { img ->
              photos.add(SmartMediaItem(meta.id, meta.title, pageIdx, img.fileName))
            }
            objs?.textBoxes?.forEach { tb ->
              tb.text.lines().forEach { line ->
                val t = line.trim()
                if (t.startsWith("[ ]") || t.startsWith("☐")) {
                  todos.add(SmartTodoItem(meta.id, meta.title, t, pageIdx))
                }
              }
            }
          }
        }
        doc.audioClips.forEach { clip ->
          audios.add(SmartAudioItem(meta.id, meta.title, clip))
        }
        doc.bookmarks.forEach { bm ->
          bookmarks.add(SmartBookmarkItem(meta.id, meta.title, bm))
        }
      }
      SmartAccessBundle(
        recent=activeMetas.sortedByDescending{it.updatedAtMs},
        updated=activeMetas.associate{it.id to it.updatedAtMs},
        todos=todos, photos=photos, audios=audios, bookmarks=bookmarks,
      )
    }
  }

  companion object {
    @Volatile private var sharedInstance: FileNotebookRepository? = null

    fun getInstance(context: Context): FileNotebookRepository =
      sharedInstance ?: synchronized(this) {
        sharedInstance ?: FileNotebookRepository(context.applicationContext).also {
          sharedInstance = it
        }
      }

    internal const val MAX_ZIP_ENTRIES = 2_000
    internal const val MAX_ZIP_UNCOMPRESSED_BYTES = 512L * 1024L * 1024L

    fun computeStudyStreakDays(
      stats: List<DailyStudyMetric>,
      today: LocalDate = LocalDate.now(),
    ): Int {
      val activeDates = stats
        .filter { it.strokeCount > 0 || it.focusMinutes > 0 || it.recordingMinutes > 0 || it.tapeReviewCount > 0 }
        .mapNotNull { runCatching { LocalDate.parse(it.dateKey) }.getOrNull() }
        .toSet()
      if (activeDates.isEmpty()) return 0
      var cursor = if (today in activeDates) today else if (today.minusDays(1) in activeDates) today.minusDays(1) else return 0
      var streak = 0
      while (cursor in activeDates) {
        streak++
        cursor = cursor.minusDays(1)
      }
      return streak
    }

    /**
     * Generates multilingual search tokens supporting English/word tokens, CJK character 2-grams,
     * and single CJK Kanji characters (`R1-05`).
     */
    fun tokenizeSearchQuery(query: String): List<String> {
      val clean = query.trim().lowercase()
      if (clean.isEmpty()) return emptyList()
      val out = LinkedHashSet<String>()
      val segments = clean.split(Regex("[\\s、。,．,.?!？!「」『』()（）/\\-:;]+"))
        .map { it.trim() }
        .filter { it.isNotEmpty() }
      for (seg in segments) {
        if (seg.length >= 2) {
          out.add(seg)
        }
        val hasCjk = seg.any { it.code in 0x3040..0x30FF || it.code in 0x4E00..0x9FFF }
        if (hasCjk) {
          for (ch in seg) {
            if (ch.code in 0x4E00..0x9FFF) {
              out.add(ch.toString())
            }
          }
          if (seg.length >= 2) {
            for (i in 0 until seg.length - 1) {
              val bigram = seg.substring(i, i + 2)
              if (bigram.none { it.isWhitespace() }) {
                out.add(bigram)
              }
            }
          }
        }
      }
      return out.take(40)
    }

    private fun scoreSearchMatch(
      body: String,
      title: String,
      fullQuery: String,
      tokens: List<String>,
    ): Int {
      if (tokens.isEmpty() && fullQuery.isEmpty()) return 0
      var score = 0
      if (fullQuery.length >= 2 && (body.contains(fullQuery, ignoreCase = true) || title.contains(fullQuery, ignoreCase = true))) {
        score += 5
      }
      for (tk in tokens) {
        val inBody = body.contains(tk, ignoreCase = true)
        val inTitle = title.contains(tk, ignoreCase = true)
        if (inBody) score += 2
        if (inTitle) score += 1
      }
      return score
    }

    private fun extractCenteredSnippet(
      text: String,
      tokens: List<String>,
      maxLen: Int,
    ): String {
      if (text.length <= maxLen) return text
      var firstHit = -1
      for (tk in tokens) {
        val idx = text.indexOf(tk, ignoreCase = true)
        if (idx >= 0 && (firstHit < 0 || idx < firstHit)) {
          firstHit = idx
        }
      }
      if (firstHit < 0) return text.take(maxLen)
      val start = (firstHit - maxLen / 4).coerceAtLeast(0)
      val end = (start + maxLen).coerceAtMost(text.length)
      val adjStart = (end - maxLen).coerceAtLeast(0)
      val slice = text.substring(adjStart, end)
      return if (adjStart > 0) "…$slice" else slice
    }
    private const val PBKDF2_PREFIX = "pbkdf2"
    private const val PBKDF2_ITERATIONS = 100_000
    private const val PBKDF2_KEY_BITS = 256
    private const val SALT_BYTES = 16

    /**
     * Hashes a PIN using salted PBKDF2WithHmacSHA256 (100,000 iterations).
     */
    fun hashPin(pin: String): String {
      val salt = SecretStorage.randomBytes(SALT_BYTES)
      val hash = pbkdf2(pin, salt, PBKDF2_ITERATIONS)
      val enc = Base64.getEncoder()
      return "$PBKDF2_PREFIX\$$PBKDF2_ITERATIONS\$${enc.encodeToString(salt)}\$${enc.encodeToString(hash)}"
    }

    /**
     * Verifies a PIN against either a salted PBKDF2 hash or a legacy unsalted SHA-256 hash
     * using constant-time byte comparison.
     */
    fun verifyPin(pin: String, storedHash: String): Boolean {
      if (storedHash.startsWith("$PBKDF2_PREFIX\$")) {
        val parts = storedHash.split("$")
        if (parts.size != 4) return false
        val iterations = parts[1].toIntOrNull() ?: return false
        return try {
          val dec = Base64.getDecoder()
          val salt = dec.decode(parts[2])
          val expected = dec.decode(parts[3])
          val actual = pbkdf2(pin, salt, iterations)
          MessageDigest.isEqual(actual, expected)
        } catch (_: Exception) {
          false
        }
      }
      // Backward compatibility for legacy unsalted SHA-256 hashes
      val legacyDigest = MessageDigest.getInstance("SHA-256").digest(pin.toByteArray(Charsets.UTF_8))
      val legacyHex = legacyDigest.joinToString("") { "%02x".format(it) }
      return MessageDigest.isEqual(
        legacyHex.toByteArray(Charsets.UTF_8),
        storedHash.toByteArray(Charsets.UTF_8),
      )
    }

    private fun pbkdf2(pin: String, salt: ByteArray, iterations: Int): ByteArray {
      val spec = PBEKeySpec(pin.toCharArray(), salt, iterations, PBKDF2_KEY_BITS)
      return try {
        SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
      } finally {
        spec.clearPassword()
      }
    }
  }
}

internal fun notebookSearchKey(text: String): String =
  java.text.Normalizer.normalize(text, java.text.Normalizer.Form.NFKC).lowercase()

internal fun notebookSearchTerms(query: String): List<String> =
  notebookSearchKey(query).split(Regex("""\s+""")).filter(String::isNotEmpty).distinct()
