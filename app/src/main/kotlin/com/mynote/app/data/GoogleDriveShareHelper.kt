package com.mynote.app.data

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import java.io.File

/**
 * Shares exported PDFs and `.mynote.zip` backups directly to the installed Google Drive app
 * (falling back to the Android system share chooser if Google Drive is not installed).
 */
object GoogleDriveShareHelper {

  private const val GOOGLE_DRIVE_PACKAGE = "com.google.android.apps.docs"
  private const val EXPORTS_DIR_NAME = "exports"
  private const val STALE_AGE_MS = 60L * 60L * 1000L

  fun createTempExportFile(context: Context, fileName: String): File {
    val exportsDir = File(context.cacheDir, EXPORTS_DIR_NAME).apply { mkdirs() }
    val cutoff = System.currentTimeMillis() - STALE_AGE_MS
    exportsDir.listFiles()?.forEach { existing ->
      if (existing.isFile && existing.lastModified() < cutoff) {
        existing.delete()
      }
    }
    val safeName = File(fileName).name
      .replace(Regex("""[\\/:*?"<>|]"""), "_")
      .ifBlank { "MyNote_Export.zip" }
    return File(exportsDir, safeName)
  }

  fun shareFileToGoogleDrive(
    context: Context,
    file: File,
    mimeType: String,
    title: String,
  ) {
    val uri = FileProvider.getUriForFile(
      context,
      "${context.packageName}.fileprovider",
      file,
    )
    val baseIntent = Intent(Intent.ACTION_SEND).apply {
      type = mimeType
      putExtra(Intent.EXTRA_STREAM, uri)
      putExtra(Intent.EXTRA_SUBJECT, title)
      addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }

    val pm = context.packageManager
    val driveIntent = Intent(baseIntent).apply {
      `package` = GOOGLE_DRIVE_PACKAGE
    }
    val targetIntent = if (driveIntent.resolveActivity(pm) != null) {
      driveIntent
    } else {
      Intent.createChooser(baseIntent, "Google Drive / 共有先を選択")
    }
    if (context !is android.app.Activity) {
      targetIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    context.startActivity(targetIntent)
  }
}
