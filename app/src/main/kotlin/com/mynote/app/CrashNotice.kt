package com.mynote.app

import android.app.Activity
import android.app.AlertDialog
import android.content.ClipData
import android.content.ClipboardManager
import android.widget.Toast
import java.io.File

internal enum class ScreenPhase { START, HOME, CREATE_NOTE, CREATE_DOCUMENT, OPEN_EDITOR, DOCUMENT, NOTE }
@Volatile internal var lastScreenPhase = ScreenPhase.START

// Only constant categories and stack locations. Messages may contain note text or file paths.
private fun failureCategory(message: String): String? = when {
  "FocusRequester" in message -> "focus"
  "already used" in message && "key" in message.lowercase() -> "duplicate-key"
  "SaveableState" in message || "multiple times" in message -> "saved-state"
  "Lookahead" in message || "lookahead" in message -> "lookahead"
  "not attached" in message || "detached" in message -> "detached"
  "Lifecycle" in message || "DESTROYED" in message -> "lifecycle"
  "snapshot" in message.lowercase() -> "snapshot"
  else -> null
}
internal fun crashSummary(error: Throwable): String = buildString {
  var cause: Throwable? = error
  repeat(5) {
    val current = cause ?: return@buildString
    appendLine(current.javaClass.name)
    appendLine("  screen=$lastScreenPhase")
    failureCategory(current.message.orEmpty())?.let { appendLine("  category=$it") }
    val trace = current.stackTrace
    val app = trace.filter { it.className.startsWith("com.mynote.app.") }.take(3)
    (trace.take(6) + app).distinct().forEach {
      appendLine("  ${it.className}.${it.methodName}:${it.lineNumber}")
    }
    cause = current.cause
  }
}.trim().take(1600)

internal fun Activity.readPreviousFailure(): String? = runCatching {
  val file = File(filesDir, "failure_summary.txt")
  if (!file.isFile || file.length() !in 1L..8192L) null else file.readText().takeIf { it.isNotBlank() }
}.getOrNull()

internal fun Activity.showPreviousFailure(summary: String, start: () -> Unit) {
  // Use a platform dialog so the report remains accessible even if Compose fails on launch.
  val message = if (summary.contains("java.lang.OutOfMemoryError"))
    "メモリが不足しました。ほかのアプリを閉じてからお試しください。"
  else "エラーが発生しました。繰り返す場合は診断情報をコピーできます。"
  val dialog = AlertDialog.Builder(this)
    .setTitle("前回、MyNoteが終了しました")
    .setMessage("$message\n\n前の画面や読み込みを再開せず、ホームを開けます。保存したノートは削除しません。\n\n診断情報にノートの内容は含まれません。自動送信はしません。\n\n${summary.lineSequence().first()}")
    .setPositiveButton("ホームを開く") { _, _ ->
      runCatching { File(filesDir, "failure_summary.txt").delete() }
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
