package com.mynote.app.data

import android.content.Context
import java.io.File

/**
 * Bounded 1-page preview cache for non-destructive PDF direct text editing:
 * - Always overwrites the same file per (notebookId, pageId)
 * - Deleted immediately when edits on a page become empty or when a notebook is deleted
 * - Excluded from backups/Drive sync by living strictly in `cacheDir/pdf_edit_preview/`
 * - Evicts oldest entries beyond [MAX_FILES] or [MAX_BYTES] via LRU (`lastModified`)
 */
object PdfEditPreviewCache {

  const val MAX_FILES = 30
  const val MAX_BYTES = 30L * 1024L * 1024L
  private const val CACHE_DIR_NAME = "pdf_edit_preview"

  fun cacheRoot(context: Context): File = File(context.cacheDir, CACHE_DIR_NAME)

  fun previewFile(context: Context, notebookId: String, pageId: String): File {
    val nbDir = File(cacheRoot(context), sanitize(notebookId))
    nbDir.mkdirs()
    return File(nbDir, "${sanitize(pageId)}.pdf")
  }

  fun getExistingPreview(context: Context, notebookId: String, pageId: String): File? {
    val f = File(File(cacheRoot(context), sanitize(notebookId)), "${sanitize(pageId)}.pdf")
    if (!f.exists() || f.length() <= 0L) return null
    f.setLastModified(System.currentTimeMillis())
    return f
  }

  fun deletePagePreview(context: Context, notebookId: String, pageId: String) {
    val nbDir = File(cacheRoot(context), sanitize(notebookId))
    val f = File(nbDir, "${sanitize(pageId)}.pdf")
    if (f.exists()) f.delete()
    if (nbDir.exists() && nbDir.listFiles()?.isEmpty() == true) {
      nbDir.delete()
    }
  }

  fun deleteNotebookCache(context: Context, notebookId: String) {
    val nbDir = File(cacheRoot(context), sanitize(notebookId))
    if (nbDir.exists()) {
      nbDir.deleteRecursively()
    }
  }

  fun enforceLimits(
    root: File,
    maxFiles: Int = MAX_FILES,
    maxBytes: Long = MAX_BYTES,
    protectedFile: File? = null,
  ) {
    if (!root.exists()) return
    val pdfFiles = root.walkTopDown()
      .filter { it.isFile && it.extension.equals("pdf", ignoreCase = true) }
      .sortedBy { it.lastModified() }
      .toMutableList()

    var totalBytes = pdfFiles.sumOf { it.length() }
    var count = pdfFiles.size
    for (file in pdfFiles) {
      if (count <= maxFiles && totalBytes <= maxBytes) break
      if (file == protectedFile) continue
      val len = file.length()
      if (file.delete()) {
        totalBytes -= len
        count -= 1
      }
    }
    root.listFiles()?.forEach { sub ->
      if (sub.isDirectory && sub.listFiles()?.isEmpty() == true) {
        sub.delete()
      }
    }
  }

  private fun sanitize(value: String): String =
    value.replace(Regex("[^a-zA-Z0-9._-]"), "_")
}
