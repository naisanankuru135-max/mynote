package com.mynote.app.widget

import com.mynote.app.data.canPreview
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.mynote.app.MainActivity
import com.mynote.app.R
import com.mynote.app.data.AppSettings
import com.mynote.app.data.DailyStudyMetric
import com.mynote.app.data.FileNotebookRepository
import com.mynote.app.data.FsrsScheduler
import com.mynote.app.data.reviewPageIds
import com.mynote.app.data.NotebookMeta
import com.mynote.app.data.reviewTapes
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * Android Home Screen AppWidget showing the most recent notebook, today's FSRS due count,
 * study streak days, optional exam countdown, 1-tap Quick Note, and direct FSRS Review launch
 * (Spec Items 32, R4-11, G-47).
 */
class MyNoteHomeWidgetProvider : AppWidgetProvider() {

  override fun onUpdate(
    context: Context,
    appWidgetManager: AppWidgetManager,
    appWidgetIds: IntArray,
  ) {
    val pending = goAsync()
    val app = context.applicationContext
    kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch {
      try {
        updateViews(app, appWidgetManager, appWidgetIds)
      } catch (failure: Exception) {
        android.util.Log.w("MyNoteWidget", "Widget update failed", failure)
      } finally {
        pending?.finish()
      }
    }
  }

  private fun updateViews(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
    val summary = readWidgetSummary(context)
    val latestMeta = summary.latestMeta
    val subtitle = if (latestMeta != null) {
      "最近: ${latestMeta.title}"
    } else {
      "タップしてすぐメモを開始"
    }
    val metricsText = buildString {
      append("連続${summary.streakDays}日 · 復習${summary.dueFsrsCount}件")
      val countdown = summary.examCountdownText
      if (!countdown.isNullOrBlank()) {
        append(" · $countdown")
      }
    }

    for (appWidgetId in appWidgetIds) {
      val views = RemoteViews(context.packageName, R.layout.widget_mynote)
      views.setTextViewText(R.id.widget_subtitle, subtitle)
      views.setTextViewText(R.id.widget_study_metrics, metricsText)
      views.setTextViewText(
        R.id.widget_fsrs_btn,
        if (summary.dueFsrsCount > 0) "復習 (${summary.dueFsrsCount})" else "復習",
      )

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

      val fsrsIntent = Intent(context, MainActivity::class.java).apply {
        action = ACTION_START_FSRS_REVIEW
        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
      }
      val fsrsPending = PendingIntent.getActivity(
        context,
        appWidgetId * 10 + 3,
        fsrsIntent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
      )
      views.setOnClickPendingIntent(R.id.widget_fsrs_btn, fsrsPending)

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

  private data class WidgetSummary(
    val latestMeta: NotebookMeta? = null,
    val streakDays: Int = 0,
    val dueFsrsCount: Int = 0,
    val examCountdownText: String? = null,
  )

  private fun readWidgetSummary(context: Context): WidgetSummary {
    val rootDir = File(context.filesDir, "mynote")
    val json = Json { ignoreUnknownKeys = true }
    val now = System.currentTimeMillis()

    val folders=runCatching {
      json.decodeFromString<List<com.mynote.app.data.NotebookFolder>>(File(rootDir,"folders.json").readText())
    }.getOrNull().orEmpty().associateBy { it.id }
    val metas = File(rootDir, "index.json").takeIf { it.exists() }?.let { f ->
      runCatching { json.decodeFromString<List<NotebookMeta>>(f.readText()) }.getOrNull()
    }.orEmpty().filter { it.canPreview(folders) }
    val latestMeta = metas.maxByOrNull { it.updatedAtMs }

    val stats = File(rootDir, "study_stats.json").takeIf { it.exists() }?.let { f ->
      runCatching { json.decodeFromString<List<DailyStudyMetric>>(f.readText()) }.getOrNull()
    }.orEmpty()
    val streak = FileNotebookRepository.computeStudyStreakDays(stats)

    var dueCount = 0
    for (meta in metas.take(40)) {
      val docFile = File(File(File(rootDir, "notebooks"), meta.id), "meta.json")
      val pageIds = json.reviewPageIds(docFile) ?: meta.pageIds
      for (pid in pageIds) {
        val objFile = File(File(File(File(File(rootDir, "notebooks"), meta.id), "pages"), pid), "objects.json")
        if (!objFile.exists()) continue
        dueCount += json.reviewTapes(objFile).count { FsrsScheduler.isDue(it, now) }
      }
    }

    val settings = File(rootDir, "settings.json").takeIf { it.exists() }?.let { f ->
      runCatching { json.decodeFromString<AppSettings>(f.readText()) }.getOrNull()
    }
    val daysLeft = settings?.let { com.mynote.app.data.examDays(it.examCountdownDateMs, now) } ?: -1L
    val countdownText = if (settings != null && daysLeft >= 0) {
      val label = settings.examCountdownTitle.trim().ifBlank { "試験" }
      if (daysLeft == 0L) "$label　今日" else "${label}あと${daysLeft}日"
    } else null

    return WidgetSummary(
      latestMeta = latestMeta,
      streakDays = streak,
      dueFsrsCount = dueCount,
      examCountdownText = countdownText,
    )
  }

  companion object {
    const val ACTION_QUICK_NOTE = "com.mynote.app.ACTION_QUICK_NOTE"
    const val ACTION_OPEN_NOTEBOOK = "com.mynote.app.ACTION_OPEN_NOTEBOOK"
    const val ACTION_START_FSRS_REVIEW = "com.mynote.app.ACTION_START_FSRS_REVIEW"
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
