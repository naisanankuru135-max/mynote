package com.mynote.app

import android.app.Activity
import android.app.AlertDialog
import android.content.ClipData
import android.content.ClipboardManager
import android.widget.Toast
import java.io.File

// Never include exception messages, file paths, note titles, URLs or thread names.
internal fun crashSummary(error: Throwable): String = buildString {
  var cause: Throwable? = error
  repeat(5) {
    val current = cause ?: return@buildString
    appendLine(current.javaClass.name)
    current.stackTrace.asSequence().filter { it.className.startsWith("com.mynote.app.") }
      .take(3).forEach { appendLine("  ${it.className}.${it.methodName}:${it.lineNumber}") }
    cause = current.cause
  }
}.trim().take(1600)

internal fun Activity.showPreviousFailureOrStart(start: () -> Unit) {
  val file = File(filesDir, "failure_summary.txt")
  val summary = runCatching {
    if (!file.isFile || file.length() !in 1L..8192L) null else file.readText().takeIf { it.isNotBlank() }
  }.getOrNull()
  if (summary == null) {
    start()
    return
  }
  // Use a platform dialog so the report remains accessible even if Compose fails on launch.
  val message = if (summary.contains("java.lang.OutOfMemoryError"))
    "メモリが不足しました。ほかのアプリを閉じてからお試しください。"
  else "エラーが発生しました。繰り返す場合は診断情報をコピーできます。"
  val dialog = AlertDialog.Builder(this)
    .setTitle("前回、MyNoteが終了しました")
    .setMessage("$message\n\n診断情報にノートの内容は含まれません。自動送信はしません。\n\n${summary.lineSequence().first()}")
    .setPositiveButton("続ける") { _, _ ->
      file.delete()
      start()
    }
    .setNeutralButton("診断情報をコピー", null)
    .setCancelable(false)
    .show()
  dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener {
    val copied = runCatching {
      getSystemService(ClipboardManager::class.java)!!.setPrimaryClip(ClipData.newPlainText("MyNote", summary))
    }.isSuccess
    Toast.makeText(this, if (copied) "コピーしました" else "コピーできませんでした", Toast.LENGTH_SHORT).show()
  }
}
