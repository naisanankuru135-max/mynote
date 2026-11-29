package com.mynote.app.data

import android.content.Context
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.security.MessageDigest
import java.util.Base64
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/**
 * Local-first storage repository saving notebook manifests, per-layer stroke binaries,
 * page objects, PDFs, audio recordings, and user preferences under `filesDir/mynote/`.
 */
interface NotebookRepository {
  val notebooks: Flow<List<NotebookMeta>>
  val trashedNotebooks: Flow<List<NotebookMeta>>
  val settings: Flow<AppSettings>

  suspend fun refreshNotebooks()
  suspend fun createNotebook(
    title: String,
    mode: NotebookMode,
    template: PaperTemplate,
    coverColorHex: Long,
  ): NotebookMeta

  suspend fun importPdfNotebook(
    context: Context,
    pdfUri: Uri,
    title: String,
    coverColorHex: Long = COVER_COLOR_PRESETS[0],
  ): NotebookMeta?

  suspend fun moveToTrash(notebookId: String)
  suspend fun restoreFromTrash(notebookId: String)
  suspend fun deletePermanently(notebookId: String)
  suspend fun emptyTrash()
  suspend fun togglePin(notebookId: String)
  suspend fun toggleLock(notebookId: String)
  suspend fun renameNotebook(notebookId: String, newTitle: String)

  suspend fun loadNotebookDocument(notebookId: String): NotebookDocument?
  suspend fun saveNotebookDocument(document: NotebookDocument)

  suspend fun loadLayerStrokes(notebookId: String, pageId: String, layerId: String): List<TimedStroke>
  suspend fun saveLayerStrokes(
    notebookId: String,
    pageId: String,
    layerId: String,
    strokes: List<TimedStroke>,
  )

  suspend fun loadPageObjects(notebookId: String, pageId: String): PageObjects
  suspend fun savePageObjects(notebookId: String, pageId: String, objects: PageObjects)

  fun getPdfFile(notebookId: String): File
  fun getAudioFile(notebookId: String, fileName: String): File

  suspend fun loadPenBox(): List<PenSlot>
  suspend fun savePenBox(slots: List<PenSlot>)

  suspend fun loadSettings(): AppSettings
  suspend fun saveSettings(settings: AppSettings)

  suspend fun exportBackupZip(notebookId: String, outputStream: OutputStream)
  suspend fun importBackupZip(inputStream: InputStream): NotebookMeta?
}

class FileNotebookRepository(private val rootDir: File) : NotebookRepository {

  constructor(context: Context) : this(File(context.filesDir, "mynote"))

  private val json = Json {
    ignoreUnknownKeys = true
    prettyPrint = false
  }
  private val ioMutex = Mutex()
  private val _notebooks = MutableStateFlow<List<NotebookMeta>>(emptyList())
  override val notebooks: Flow<List<NotebookMeta>> = _notebooks.asStateFlow()

  private val _trashedNotebooks = MutableStateFlow<List<NotebookMeta>>(emptyList())
  override val trashedNotebooks: Flow<List<NotebookMeta>> = _trashedNotebooks.asStateFlow()

  private val _settings = MutableStateFlow(AppSettings())
  override val settings: Flow<AppSettings> = _settings.asStateFlow()

  private val notebooksDir: File get() = File(rootDir, "notebooks")
  private val indexFile: File get() = File(rootDir, "index.json")
  private val penBoxFile: File get() = File(rootDir, "pen_box.json")
  private val settingsFile: File get() = File(rootDir, "settings.json")
  private val secretStorage: SecretStorage by lazy { SecretStorage(File(rootDir, "secrets.bin")) }

  override suspend fun refreshNotebooks() {
    val (loaded, loadedSettings) = withContext(Dispatchers.IO) {
      ioMutex.withLock {
        ensureRoot()
        readIndexLocked() to readSettingsLocked()
      }
    }
    publishIndex(loaded)
    _settings.value = loadedSettings
  }

  override suspend fun createNotebook(
    title: String,
    mode: NotebookMode,
    template: PaperTemplate,
    coverColorHex: Long,
  ): NotebookMeta {
    val now = System.currentTimeMillis()
    val firstPage = PageMeta(
      id = UUID.randomUUID().toString(),
      layers = listOf(LayerMeta(name = "レイヤー 1")),
    )
    val meta = NotebookMeta(
      id = UUID.randomUUID().toString(),
      title = title.ifBlank { "無題のノート" },
      mode = mode,
      template = template,
      createdAtMs = now,
      updatedAtMs = now,
      pageIds = listOf(firstPage.id),
      coverColorHex = coverColorHex,
    )
    val doc = NotebookDocument(meta = meta, pages = listOf(firstPage))

    val updatedList = withContext(Dispatchers.IO) {
      ioMutex.withLock {
        ensureRoot()
        writeDocumentLocked(doc)
        val current = readIndexLocked().filterNot { it.id == meta.id } + meta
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
        coverColorHex = coverColorHex,
      )
      val doc = NotebookDocument(meta = meta, pages = pages)
      val updatedList = ioMutex.withLock {
        ensureRoot()
        writeDocumentLocked(doc)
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

  override suspend fun moveToTrash(notebookId: String) {
    updateMeta(notebookId) { it.copy(deletedAtMs = System.currentTimeMillis()) }
  }

  override suspend fun restoreFromTrash(notebookId: String) {
    updateMeta(notebookId) { it.copy(deletedAtMs = null) }
  }

  override suspend fun deletePermanently(notebookId: String) {
    val updatedList = withContext(Dispatchers.IO) {
      ioMutex.withLock {
        ensureRoot()
        File(notebooksDir, notebookId).deleteRecursively()
        val current = readIndexLocked().filterNot { it.id == notebookId }
        writeIndexLocked(current)
        current
      }
    }
    publishIndex(updatedList)
  }

  override suspend fun emptyTrash() {
    val updatedList = withContext(Dispatchers.IO) {
      ioMutex.withLock {
        ensureRoot()
        val current = readIndexLocked()
        current.filter { it.deletedAtMs != null }.forEach { trashed ->
          File(notebooksDir, trashed.id).deleteRecursively()
        }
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

  override suspend fun saveNotebookDocument(document: NotebookDocument) {
    val updatedMeta = document.meta.copy(
      updatedAtMs = System.currentTimeMillis(),
      pageIds = document.pages.map { it.id },
    )
    val updatedDoc = document.copy(meta = updatedMeta)
    val updatedList = withContext(Dispatchers.IO) {
      ioMutex.withLock {
        ensureRoot()
        writeDocumentLocked(updatedDoc)
        val current = readIndexLocked()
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

  override suspend fun loadLayerStrokes(
    notebookId: String,
    pageId: String,
    layerId: String,
  ): List<TimedStroke> = withContext(Dispatchers.IO) {
    ioMutex.withLock {
      val file = layerFile(notebookId, pageId, layerId)
      if (!file.exists()) return@withLock emptyList()
      try {
        val container = json.decodeFromString<SerializedLayerStrokes>(file.readText())
        container.strokes.mapNotNull { StrokeSerialization.deserialize(it) }
      } catch (_: Exception) {
        emptyList()
      }
    }
  }

  override suspend fun saveLayerStrokes(
    notebookId: String,
    pageId: String,
    layerId: String,
    strokes: List<TimedStroke>,
  ) = withContext(Dispatchers.IO) {
    ioMutex.withLock {
      val file = layerFile(notebookId, pageId, layerId)
      file.parentFile?.mkdirs()
      val serialized = strokes.map { StrokeSerialization.serialize(it) }
      val payload = json.encodeToString(SerializedLayerStrokes(strokes = serialized))
      atomicWrite(file, payload)
    }
  }

  override suspend fun loadPageObjects(notebookId: String, pageId: String): PageObjects =
    withContext(Dispatchers.IO) {
      ioMutex.withLock {
        val file = objectsFile(notebookId, pageId)
        if (!file.exists()) return@withLock PageObjects()
        try {
          json.decodeFromString<PageObjects>(file.readText())
        } catch (_: Exception) {
          PageObjects()
        }
      }
    }

  override suspend fun savePageObjects(
    notebookId: String,
    pageId: String,
    objects: PageObjects,
  ) = withContext(Dispatchers.IO) {
    ioMutex.withLock {
      val file = objectsFile(notebookId, pageId)
      atomicWrite(file, json.encodeToString(objects))
    }
  }

  override fun getPdfFile(notebookId: String): File =
    File(File(notebooksDir, notebookId), "source.pdf")

  override fun getAudioFile(notebookId: String, fileName: String): File {
    val safeName = File(fileName).name
    require(safeName.isNotBlank() && safeName != "." && safeName != "..") {
      "Invalid audio file name: $fileName"
    }
    return File(File(File(notebooksDir, notebookId), "audio"), safeName).also {
      it.parentFile?.mkdirs()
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
    withContext(Dispatchers.IO) {
      ioMutex.withLock {
        ensureRoot()
        secretStorage.saveApiKey(settings.geminiApiKey)
        val sanitized = settings.copy(geminiApiKey = "")
        atomicWrite(settingsFile, json.encodeToString(sanitized))
      }
    }
    _settings.value = settings
  }

  override suspend fun exportBackupZip(notebookId: String, outputStream: OutputStream) {
    withContext(Dispatchers.IO) {
      ioMutex.withLock {
        val notebookDir = File(notebooksDir, notebookId)
        if (!notebookDir.exists()) return@withLock
        ZipOutputStream(BufferedOutputStream(outputStream)).use { zip ->
          notebookDir.walkTopDown().filter { it.isFile }.forEach { file ->
            val relPath = file.relativeTo(notebookDir).path.replace(File.separatorChar, '/')
            zip.putNextEntry(ZipEntry(relPath))
            file.inputStream().use { it.copyTo(zip) }
            zip.closeEntry()
          }
        }
      }
    }
  }

  override suspend fun importBackupZip(inputStream: InputStream): NotebookMeta? =
    withContext(Dispatchers.IO) {
      val tempDir = File(rootDir, "import_${UUID.randomUUID()}")
      try {
        tempDir.mkdirs()
        val canonicalRoot = tempDir.canonicalPath + File.separator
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
              val dest = File(tempDir, entry.name)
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
        val metaFile = File(tempDir, "meta.json")
        if (!metaFile.exists()) {
          tempDir.deleteRecursively()
          return@withContext null
        }
        val doc = json.decodeFromString<NotebookDocument>(metaFile.readText())
        val newId = UUID.randomUUID().toString()
        val importedMeta = doc.meta.copy(
          id = newId,
          deletedAtMs = null,
          updatedAtMs = System.currentTimeMillis(),
        )
        val importedDoc = doc.copy(meta = importedMeta)
        val finalDir = File(notebooksDir, newId)
        if (!tempDir.renameTo(finalDir)) {
          tempDir.copyRecursively(finalDir, overwrite = true)
          tempDir.deleteRecursively()
        }
        val updatedList = ioMutex.withLock {
          ensureRoot()
          writeDocumentLocked(importedDoc)
          val current = readIndexLocked() + importedMeta
          writeIndexLocked(current)
          current
        }
        publishIndex(updatedList)
        importedMeta
      } catch (_: Exception) {
        tempDir.deleteRecursively()
        null
      }
    }

  private fun ensureRoot() {
    if (!rootDir.exists()) rootDir.mkdirs()
    if (!notebooksDir.exists()) notebooksDir.mkdirs()
  }

  private fun readIndexLocked(): List<NotebookMeta> {
    if (!indexFile.exists()) return emptyList()
    return try {
      json.decodeFromString<List<NotebookMeta>>(indexFile.readText())
    } catch (_: Exception) {
      emptyList()
    }
  }

  private fun writeIndexLocked(items: List<NotebookMeta>) {
    atomicWrite(indexFile, json.encodeToString(items))
  }

  private fun readSettingsLocked(): AppSettings {
    val parsed = if (!settingsFile.exists()) {
      AppSettings()
    } else {
      try {
        json.decodeFromString<AppSettings>(settingsFile.readText())
      } catch (_: Exception) {
        AppSettings()
      }
    }
    // Migrate legacy plaintext API key from settings.json into SecretStorage automatically
    val storedKey = secretStorage.loadApiKey()
    val effectiveKey = if (storedKey.isNotEmpty()) {
      storedKey
    } else if (parsed.geminiApiKey.isNotBlank()) {
      secretStorage.saveApiKey(parsed.geminiApiKey)
      atomicWrite(settingsFile, json.encodeToString(parsed.copy(geminiApiKey = "")))
      parsed.geminiApiKey
    } else {
      ""
    }
    return parsed.copy(geminiApiKey = effectiveKey)
  }

  private fun readDocumentLocked(notebookId: String): NotebookDocument? {
    val file = File(File(notebooksDir, notebookId), "meta.json")
    if (!file.exists()) return null
    return try {
      json.decodeFromString<NotebookDocument>(file.readText())
    } catch (_: Exception) {
      null
    }
  }

  private fun writeDocumentLocked(doc: NotebookDocument) {
    val dir = File(notebooksDir, doc.meta.id)
    if (!dir.exists()) dir.mkdirs()
    atomicWrite(File(dir, "meta.json"), json.encodeToString(doc))
  }

  private fun layerFile(notebookId: String, pageId: String, layerId: String): File =
    File(File(File(File(notebooksDir, notebookId), "pages"), pageId), "layers/$layerId.json")

  private fun objectsFile(notebookId: String, pageId: String): File =
    File(File(File(File(notebooksDir, notebookId), "pages"), pageId), "objects.json")

  private fun atomicWrite(target: File, content: String) {
    target.parentFile?.mkdirs()
    val tmp = File(target.parentFile, "${target.name}.${UUID.randomUUID()}.tmp")
    tmp.writeText(content)
    if (!tmp.renameTo(target)) {
      target.writeText(content)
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
