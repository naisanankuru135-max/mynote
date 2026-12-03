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
  )

  fun snapshotsDir(notebookDir: File): File = File(notebookDir, SNAPSHOT_DIR_NAME)

  suspend fun createSnapshot(
    notebookDir: File,
    reason: String = "自動スナップショット",
    customLabel: String? = null,
  ): Result<NotebookSnapshotMeta> = withContext(Dispatchers.IO) {
    runCatching {
      val docFile = File(notebookDir, "document.json")
      require(docFile.exists()) { "ノートデータが見つかりません" }

      val doc = json.decodeFromString<NotebookDocument>(docFile.readText())
      val pagesDir = File(notebookDir, "pages")
      var strokeCount = 0
      val snapId = "snap_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(6)}"
      val snapDir = File(snapshotsDir(notebookDir), snapId).apply { mkdirs() }
      val snapPagesDir = File(snapDir, "pages").apply { mkdirs() }

      docFile.copyTo(File(snapDir, "document.json"), overwrite = true)

      val layerMap = mutableMapOf<String, List<String>>()
      doc.pages.forEach { page ->
        val srcPageDir = File(pagesDir, page.id)
        if (!srcPageDir.exists()) return@forEach
        val dstPageDir = File(snapPagesDir, page.id).apply { mkdirs() }
        val copiedFiles = mutableListOf<String>()
        srcPageDir.listFiles()?.forEach { file ->
          if (file.isFile && (file.extension == "json" || file.extension == "strokes")) {
            file.copyTo(File(dstPageDir, file.name), overwrite = true)
            copiedFiles += file.name
            if (file.name.startsWith("layer_") && file.extension == "json") {
              runCatching {
                val parsed = json.decodeFromString<SerializedLayerStrokes>(file.readText())
                strokeCount += parsed.strokes.size
              }
            }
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
      File(snapDir, META_FILE).writeText(json.encodeToString(SnapshotIndexPayload(meta, layerMap)))
      pruneOldSnapshots(notebookDir)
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

  suspend fun restoreSnapshotInPlace(
    notebookDir: File,
    snapshotId: String,
  ): Result<NotebookSnapshotMeta> = withContext(Dispatchers.IO) {
    runCatching {
      val snapDir = File(snapshotsDir(notebookDir), snapshotId)
      val snapDoc = File(snapDir, "document.json")
      val metaFile = File(snapDir, META_FILE)
      require(snapDoc.exists() && metaFile.exists()) { "スナップショットが破損または存在しません" }
      val meta = json.decodeFromString<SnapshotIndexPayload>(metaFile.readText()).meta

      // Safety snapshot of current state right before rolling back
      createSnapshot(notebookDir, reason = "復元前の退避").getOrNull()

      snapDoc.copyTo(File(notebookDir, "document.json"), overwrite = true)
      val livePagesDir = File(notebookDir, "pages").apply { mkdirs() }
      val snapPagesDir = File(snapDir, "pages")
      val restoredPageIds = snapPagesDir.listFiles()?.filter { it.isDirectory }?.map { it.name }?.toSet() ?: emptySet()

      // Clear old page stroke/object files for restored pages and copy back snapshot contents
      snapPagesDir.listFiles()?.filter { it.isDirectory }?.forEach { srcPageDir ->
        val dstPageDir = File(livePagesDir, srcPageDir.name).apply { mkdirs() }
        dstPageDir.listFiles()?.forEach { old ->
          if (old.isFile && (old.extension == "json" || old.extension == "strokes")) old.delete()
        }
        srcPageDir.listFiles()?.forEach { f ->
          if (f.isFile) f.copyTo(File(dstPageDir, f.name), overwrite = true)
        }
      }
      // Remove pages that didn't exist at snapshot time
      livePagesDir.listFiles()?.filter { it.isDirectory && it.name !in restoredPageIds }?.forEach { extraDir ->
        extraDir.deleteRecursively()
      }
      meta
    }
  }

  suspend fun deleteSnapshot(notebookDir: File, snapshotId: String): Boolean = withContext(Dispatchers.IO) {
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
