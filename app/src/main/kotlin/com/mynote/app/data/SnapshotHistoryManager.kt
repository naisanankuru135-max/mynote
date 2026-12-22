package com.mynote.app.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

/**
 * C-32: Per-notebook Time-Machine Snapshot Manager.
 * Stores compact JSON snapshots (document.json + page object/stroke payloads) inside
 * `<notebookDir>/snapshots/<snapshotId>/` with automatic FIFO pruning so accidental edits or
 * deletions can be rolled back safely at any time.
 */
object SnapshotHistoryManager {

  private const val MAX_SNAPSHOTS_PER_NOTEBOOK = 15
  private const val SNAPSHOT_DIR_NAME = "snapshots"
  private const val META_FILE = "snapshot_meta.json"

  private val json = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
  }

  @Serializable
  private data class SnapshotIndexPayload(
    val meta: NotebookSnapshotMeta,
    val pageLayerFiles: Map<String, List<String>> = emptyMap(),
    val assets:RecoveryAssets?=null,
  )

  fun snapshotsDir(notebookDir: File): File = File(notebookDir, SNAPSHOT_DIR_NAME)

  suspend fun createSnapshot(
    notebookDir: File,
    reason: String = "自動スナップショット",
    customLabel: String? = null,
    prune: Boolean = true,
  ): Result<NotebookSnapshotMeta> = withContext(Dispatchers.IO) {
    runCatching {
      val docFile = File(notebookDir, "meta.json").takeIf { it.exists() } ?: File(notebookDir, "document.json")
      require(docFile.exists()) { "ノートデータが見つかりません" }

      val doc = json.decodeFromString<NotebookDocument>(docFile.readText())
      val pagesDir = File(notebookDir, "pages")
      var strokeCount = 0
      val snapId = "snap_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(6)}"
      val snapDir = File(snapshotsDir(notebookDir), snapId).apply { mkdirs() }
      val snapPagesDir = File(snapDir, "pages").apply { mkdirs() }

      docFile.copyTo(File(snapDir, "document.json"), overwrite = true)

      val layerMap = mutableMapOf<String, List<String>>()
      (doc.pages + doc.deletedPages).distinctBy { it.id }.forEach { page ->
        require(safePart(page.id))
        val srcPageDir = File(pagesDir, page.id)
        if (!srcPageDir.exists()) { layerMap[page.id] = emptyList(); return@forEach }
        val dstPageDir = File(snapPagesDir, page.id).apply { mkdirs() }
        val copiedFiles = mutableListOf<String>()
        val layerDir = File(srcPageDir, "layers")
        val files = checkNotNull(srcPageDir.listFiles()).toList() +
          if (layerDir.isDirectory) checkNotNull(layerDir.listFiles()).toList() else emptyList()
        for (file in files) {
          if (!file.isFile || file.extension !in setOf("json","strokes")) continue
          val name = file.relativeTo(srcPageDir).invariantSeparatorsPath
          file.copyTo(File(dstPageDir, name), overwrite = true)
          copiedFiles += name
          if ((file.parentFile == layerDir || file.name.startsWith("layer_")) && file.extension == "json" && file.length() <= 1024 * 1024) {
            val parsed = json.decodeFromString<SerializedLayerStrokes>(file.readText())
            strokeCount += parsed.strokes.size
          }
        }
        layerMap[page.id] = copiedFiles
      }

      val now = System.currentTimeMillis()
      val timeLabel = SimpleDateFormat("MM/dd HH:mm:ss", Locale.getDefault()).format(Date(now))
      val label = customLabel?.takeIf { it.isNotBlank() } ?: "$timeLabel ($reason)"
      val meta = NotebookSnapshotMeta(
        id = snapId,
        createdAtMs = now,
        label = label,
        pageCount = doc.pages.size,
        strokeCount = strokeCount,
        reason = reason,
      )
      File(snapDir, META_FILE).writeText(json.encodeToString(SnapshotIndexPayload(meta, layerMap, RecoveryAssets.read(snapDir,doc))))
      if (prune) pruneOldSnapshots(notebookDir)
      meta
    }
  }

  suspend fun listSnapshots(notebookDir: File): List<NotebookSnapshotMeta> = withContext(Dispatchers.IO) {
    val root = snapshotsDir(notebookDir)
    if (!root.exists()) return@withContext emptyList()
    root.listFiles()
      ?.filter { it.isDirectory }
      ?.mapNotNull { dir ->
        val metaFile = File(dir, META_FILE)
        if (!metaFile.exists()) return@mapNotNull null
        runCatching { json.decodeFromString<SnapshotIndexPayload>(metaFile.readText()).meta }.getOrNull()
      }
      ?.sortedByDescending { it.createdAtMs }
      ?: emptyList()
  }

  internal fun verifySnapshotFiles(dir:File) {
    val index=json.decodeFromString<SnapshotIndexPayload>(File(dir,META_FILE).readText())
    require(index.meta.id==dir.name)
    index.pageLayerFiles.forEach { (id,names) ->
      require(safePart(id))
      names.forEach { name ->
        require(name.split('/').all(::safePart))
        check(File(dir,"pages/$id/$name").isFile) { "ページの保存データが不足しています。復元を中止しました" }
      }
    }
  }

  internal fun references(dir:File):RecoveryAssets {
    val index=json.decodeFromString<SnapshotIndexPayload>(File(dir,META_FILE).readText())
    require(index.meta.id==dir.name)
    return index.assets ?: RecoveryAssets.read(dir,json.decodeFromString(File(dir,"document.json").readText()))
  }

  private fun safePart(id: String) = id.isNotBlank() && id != "." && id != ".." && '/' !in id && '\\' !in id

  /** Compare persisted bytes in small chunks, never deserialize ink just to show a diff. */
  internal suspend fun comparePages(notebook: File, id: String, current: List<PageMeta>): String = withContext(Dispatchers.IO) {
    try {
      require(safePart(id))
      val dir = File(snapshotsDir(notebook), id)
      val saved = json.decodeFromString<NotebookDocument>(File(dir, "document.json").readText())
      val old = saved.pages.associateBy { it.id }
      val live = current.mapTo(hashSetOf()) { it.id }
      fun parts(folder: File) = listOf(folder, File(folder, "layers")).flatMap { base ->
        base.listFiles().orEmpty().filter { it.isFile && it.extension in listOf("json", "strokes") }
      }.associateBy { it.relativeTo(folder).invariantSeparatorsPath }
      fun identical(a: File, b: File): Boolean {
        if (a.length() != b.length()) return false
        a.inputStream().buffered().use { left -> b.inputStream().buffered().use { right ->
          val x = ByteArray(8192)
          val y = ByteArray(8192)
          while (true) {
            val n = left.read(x)
            if (n != right.read(y)) return false
            if (n == -1) return true
            if (!x.contentEquals(y)) return false
          }
        } }
      }
      val changed = mutableListOf<Int>()
      for ((index, page) in current.withIndex()) {
        kotlinx.coroutines.yield()
        require(safePart(page.id))
        val before = parts(File(dir, "pages/${page.id}"))
        val after = parts(File(notebook, "pages/${page.id}"))
        if (page != old[page.id] || saved.pages.getOrNull(index)?.id != page.id ||
          before.keys != after.keys || before.any { (name, file) -> !identical(file, after.getValue(name)) }) changed.add(index + 1)
      }
      val refs=references(dir)
      val absent=refs.missing(notebook)
      "画像 ${refs.media.size}・音声 ${refs.audio.size}・PDF ${refs.pdf.size}　"+(if(absent.isEmpty()) "添付確認済み" else "不足 "+absent.joinToString(limit=4))+"\n"+
      "保存済みのページ・筆跡・配置の差分　" + (if (changed.isEmpty()) "なし" else changed.joinToString(limit = 10)) +
        "　復元で戻るページ ${old.keys.count { it !in live }}枚"
    } catch (e: kotlinx.coroutines.CancellationException) { throw e }
    catch (_: Exception) { "差分を確認できませんでした。現在の状態を保存してから復元してください。" }
  }

  suspend fun restoreSnapshotInPlace(
    notebookDir: File,
    snapshotId: String,
  ): Result<NotebookSnapshotMeta> = withContext(Dispatchers.IO) {
    runCatching {
      require(safePart(snapshotId))
      val snapDir = File(snapshotsDir(notebookDir), snapshotId)
      verifySnapshotFiles(snapDir)
      val snapDoc = File(snapDir, "document.json")
      val metaFile = File(snapDir, META_FILE)
      require(snapDoc.exists() && metaFile.exists()) { "スナップショットが破損または存在しません" }
      val payload = json.decodeFromString<SnapshotIndexPayload>(metaFile.readText())
      val meta = payload.meta
      val live = File(notebookDir, "meta.json").takeIf { it.exists() } ?: File(notebookDir, "document.json")
      val now = json.decodeFromString<NotebookDocument>(live.readText())
      val doc = json.decodeFromString<NotebookDocument>(snapDoc.readText())
      RecoveryAssets.read(snapDir,doc).verify(notebookDir)
      require(doc.meta.id == now.meta.id && doc.pages.isNotEmpty() && meta.id == snapshotId)
      val restored = doc.copy(meta = doc.meta.copy(isLocked = now.meta.isLocked, folderId = now.meta.folderId,
        deletedAtMs = now.meta.deletedAtMs, updatedAtMs = System.currentTimeMillis(), pageIds = doc.pages.map { it.id }))
      val writes = mutableListOf<Pair<File, File?>>()
      for (page in (doc.pages + doc.deletedPages).distinctBy { it.id }) {
        require(safePart(page.id))
        val source = File(snapDir, "pages/${page.id}")
        val target = File(notebookDir, "pages/${page.id}")
        val files = payload.pageLayerFiles[page.id].orEmpty()
        val desired = files.toMutableSet()
        if (live.name == "meta.json") {
          desired += "objects.json"
          for (layer in page.layers) {
            require(safePart(layer.id))
            desired += "layers/${layer.id}.json"
          }
        }
        for (name in desired) {
          require(safePart(name.removePrefix("layers/")) && (name.endsWith(".json") || name.endsWith(".strokes")))
          val selected = if (name in files) File(source, name).also { require(it.isFile) } else null
          writes += File(target, name) to selected
        }
      }
      // Avoid pruning the requested version while making the safety copy.
      createSnapshot(notebookDir, reason = "復元前の退避", prune = false).getOrThrow()
      val staged = mutableListOf<Pair<File, File>>()
      try {
        for ((target, source) in writes) {
          target.parentFile?.mkdirs()
          val tmp = File.createTempFile("restore", ".tmp", target.parentFile)
          staged += target to tmp
          if (source != null) source.copyTo(tmp, overwrite = true)
          else tmp.writeText(if (target.name == "objects.json") "{}" else "{\"strokes\":[]}")
        }
        val manifest = File.createTempFile("restore", ".tmp", notebookDir)
        staged += live to manifest
        manifest.writeText(json.encodeToString(restored))
        for ((target, tmp) in staged) java.nio.file.Files.move(tmp.toPath(), target.toPath(),
          java.nio.file.StandardCopyOption.REPLACE_EXISTING, java.nio.file.StandardCopyOption.ATOMIC_MOVE)
      } finally { staged.forEach { it.second.delete() } }
      pruneOldSnapshots(notebookDir)
      meta
    }
  }

  suspend fun deleteSnapshot(notebookDir: File, snapshotId: String): Boolean = withContext(Dispatchers.IO) {
    if (!safePart(snapshotId)) return@withContext false
    val dir = File(snapshotsDir(notebookDir), snapshotId)
    if (dir.exists()) dir.deleteRecursively() else false
  }

  private fun pruneOldSnapshots(notebookDir: File) {
    val root = snapshotsDir(notebookDir)
    if (!root.exists()) return
    val dirs = root.listFiles()
      ?.filter { it.isDirectory }
      ?.mapNotNull { dir ->
        val mf = File(dir, META_FILE)
        val ts = if (mf.exists()) {
          runCatching { json.decodeFromString<SnapshotIndexPayload>(mf.readText()).meta.createdAtMs }.getOrNull()
        } else null
        dir to (ts ?: dir.lastModified())
      }
      ?.sortedByDescending { it.second }
      ?: return

    if (dirs.size > MAX_SNAPSHOTS_PER_NOTEBOOK) {
      dirs.drop(MAX_SNAPSHOTS_PER_NOTEBOOK).forEach { (dir, _) ->
        dir.deleteRecursively()
      }
    }
  }
}
