package com.mynote.app.data

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File

/**
 * Ticket C-05: Direct SAF folder synchronization (Syncthing-compatible).
 * Exports `.mynote.zip` backups and folder-hierarchy PDF mirrors into a user-selected SAF tree URI.
 */
object SafFolderSyncManager {

  data class SafSyncReport(
    val syncedBackups: Int,
    val syncedPdfs: Int,
    val errors: List<String> = emptyList(),
  )

  fun buildRelativeFolderSegments(
    folderId: String?,
    folders: List<NotebookFolder>,
  ): List<String> {
    if (folderId.isNullOrBlank()) return emptyList()
    val byId = folders.associateBy { it.id }
    val segments = mutableListOf<String>()
    val visited = mutableSetOf<String>()
    var cursor = folderId
    while (!cursor.isNullOrBlank() && visited.add(cursor)) {
      val f = byId[cursor] ?: break
      segments.add(sanitizeSegment(f.name))
      cursor = f.parentId
    }
    return segments.reversed()
  }

  internal fun sanitizeSegment(raw: String): String =
    raw.trim().replace(Regex("""[\\/:*?"<>|]"""), "_").ifBlank { "Untitled" }

  suspend fun syncAllToSafFolder(
    context: Context,
    repository: NotebookRepository,
    treeUriString: String,
    includePdfMirrors: Boolean = true,
  ): Result<SafSyncReport> = withContext(Dispatchers.IO) {
    if (treeUriString.isBlank()) {
      return@withContext Result.failure(IllegalStateException("SAF 同期フォルダが未設定です。"))
    }
    runCatching {
      val treeUri = Uri.parse(treeUriString)
      val rootDocId = DocumentsContract.getTreeDocumentId(treeUri)
      val rootDocUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, rootDocId)
      val resolver = context.contentResolver

      val myNoteRoot = findOrCreateDir(resolver, treeUri, rootDocUri, "MyNote_Sync")
      val backupsDir = findOrCreateDir(resolver, treeUri, myNoteRoot, "Backups")
      val pdfsDir = findOrCreateDir(resolver, treeUri, myNoteRoot, "PDF_Mirrors")

      val metas = repository.notebooks.first().filter { it.deletedAtMs == null }
      val folders = repository.folders.first()
      var syncedBackups = 0
      var syncedPdfs = 0
      val errors = mutableListOf<String>()

      for (meta in metas) {
        val safeTitle = sanitizeSegment(meta.title)
        try {
          val zipUri = findOrCreateFile(
            resolver,
            treeUri,
            backupsDir,
            "${safeTitle}_${meta.id.take(6)}.mynote.zip",
            "application/zip",
          )
          resolver.openOutputStream(zipUri, "wt")?.use { out ->
            repository.exportBackupZip(meta.id, out)
          }
          syncedBackups++
        } catch (e: Exception) {
          errors.add("${meta.title} (ZIP): ${e.message ?: "error"}")
        }

        if (includePdfMirrors) {
          try {
            val doc = repository.loadNotebookDocument(meta.id) ?: continue
            val segments = buildRelativeFolderSegments(meta.folderId, folders)
            var targetDir = pdfsDir
            for (seg in segments) {
              targetDir = findOrCreateDir(resolver, treeUri, targetDir, seg)
            }
            val pdfUri = findOrCreateFile(
              resolver,
              treeUri,
              targetDir,
              "${safeTitle}.pdf",
              "application/pdf",
            )
            val bytes = ByteArrayOutputStream().use { bos ->
              PdfHelper.exportNotebookToPdf(
                repository = repository,
                document = doc,
                outputStream = bos,
                includeBackground = true,
                includeTapes = false,
                context = context,
              )
              bos.toByteArray()
            }
            resolver.openOutputStream(pdfUri, "wt")?.use { out ->
              out.write(bytes)
            }
            syncedPdfs++
          } catch (e: Exception) {
            errors.add("${meta.title} (PDF): ${e.message ?: "error"}")
          }
        }
      }

      SafSyncReport(syncedBackups = syncedBackups, syncedPdfs = syncedPdfs, errors = errors)
    }
  }

  private fun findChildDocumentUri(
    resolver: android.content.ContentResolver,
    treeUri: Uri,
    parentDocUri: Uri,
    displayName: String,
    wantDir: Boolean,
  ): Uri? {
    val parentDocId = DocumentsContract.getDocumentId(parentDocUri)
    val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentDocId)
    val projection = arrayOf(
      DocumentsContract.Document.COLUMN_DOCUMENT_ID,
      DocumentsContract.Document.COLUMN_DISPLAY_NAME,
      DocumentsContract.Document.COLUMN_MIME_TYPE,
    )
    resolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
      val idIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
      val nameIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
      val mimeIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
      while (cursor.moveToNext()) {
        val name = if (nameIdx >= 0) cursor.getString(nameIdx) else continue
        val mime = if (mimeIdx >= 0) cursor.getString(mimeIdx) else ""
        val isDir = mime == DocumentsContract.Document.MIME_TYPE_DIR
        if (name == displayName && isDir == wantDir && idIdx >= 0) {
          val docId = cursor.getString(idIdx)
          return DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
        }
      }
    }
    return null
  }

  private fun findOrCreateDir(
    resolver: android.content.ContentResolver,
    treeUri: Uri,
    parentDocUri: Uri,
    name: String,
  ): Uri {
    findChildDocumentUri(resolver, treeUri, parentDocUri, name, wantDir = true)?.let { return it }
    return DocumentsContract.createDocument(
      resolver,
      parentDocUri,
      DocumentsContract.Document.MIME_TYPE_DIR,
      name,
    ) ?: throw IllegalStateException("SAF フォルダ作成に失敗: $name")
  }

  private fun findOrCreateFile(
    resolver: android.content.ContentResolver,
    treeUri: Uri,
    parentDocUri: Uri,
    name: String,
    mimeType: String,
  ): Uri {
    findChildDocumentUri(resolver, treeUri, parentDocUri, name, wantDir = false)?.let { return it }
    return DocumentsContract.createDocument(resolver, parentDocUri, mimeType, name)
      ?: throw IllegalStateException("SAF ファイル作成に失敗: $name")
  }
}
