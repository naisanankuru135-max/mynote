package com.mynote.app.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.mynote.app.MainActivity
import com.mynote.app.R
import kotlinx.serialization.json.Json
import com.mynote.app.data.NotebookMeta
import java.io.File

/**
 * Android Home Screen AppWidget showing the most recent notebook and a 1-tap Quick Note button
 * (Spec Item 32).
 */
class MyNoteHomeWidgetProvider : AppWidgetProvider() {

  override fun onUpdate(
    context: Context,
    appWidgetManager: AppWidgetManager,
    appWidgetIds: IntArray,
  ) {
    val latestMeta = readLatestNotebookMeta(context)
    val subtitle = if (latestMeta != null) {
      "最近: ${latestMeta.title}"
    } else {
      "タップしてすぐメモを開始"
    }

    for (appWidgetId in appWidgetIds) {
      val views = RemoteViews(context.packageName, R.layout.widget_mynote)
      views.setTextViewText(R.id.widget_subtitle, subtitle)

      val quickIntent = Intent(context, MainActivity::class.java).apply {
        action = ACTION_QUICK_NOTE
        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
      }
      val quickPending = PendingIntent.getActivity(
        context,
        appWidgetId * 10 + 1,
        quickIntent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
      )
      views.setOnClickPendingIntent(R.id.widget_quick_note_btn, quickPending)

      val openIntent = if (latestMeta != null) {
        Intent(context, MainActivity::class.java).apply {
          action = ACTION_OPEN_NOTEBOOK
          putExtra(EXTRA_NOTEBOOK_ID, latestMeta.id)
          flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
      } else {
        quickIntent
      }
      val openPending = PendingIntent.getActivity(
        context,
        appWidgetId * 10 + 2,
        openIntent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
      )
      views.setOnClickPendingIntent(R.id.widget_container, openPending)
      appWidgetManager.updateAppWidget(appWidgetId, views)
    }
  }

  private fun readLatestNotebookMeta(context: Context): NotebookMeta? {
    val indexFile = File(File(context.filesDir, "mynote"), "index.json")
    if (!indexFile.exists()) return null
    val json = Json { ignoreUnknownKeys = true }
    return runCatching {
      json.decodeFromString<List<NotebookMeta>>(indexFile.readText())
        .filter { it.deletedAtMs == null && !it.isLocked }
        .maxByOrNull { it.updatedAtMs }
    }.getOrNull()
  }

  companion object {
    const val ACTION_QUICK_NOTE = "com.mynote.app.ACTION_QUICK_NOTE"
    const val ACTION_OPEN_NOTEBOOK = "com.mynote.app.ACTION_OPEN_NOTEBOOK"
    const val EXTRA_NOTEBOOK_ID = "extra_notebook_id"

    fun requestUpdate(context: Context) {
      runCatching {
        val mgr = AppWidgetManager.getInstance(context) ?: return
        val ids = mgr.getAppWidgetIds(ComponentName(context, MyNoteHomeWidgetProvider::class.java))
        if (ids.isNotEmpty()) {
          val intent = Intent(context, MyNoteHomeWidgetProvider::class.java).apply {
            action = AppWidgetManager.ACTION_APPWIDGET_UPDATE
            putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids)
          }
          context.sendBroadcast(intent)
        }
      }
    }
  }
}
