package com.mynote.app.data

import android.Manifest
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.provider.CalendarContract
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * G-40: Bidirectional Google Calendar & Outlook Planner Integration using Android CalendarContract.
 * - Reads upcoming / today's events from Google & Outlook synced device calendars
 * - Formats agendas directly into planner/minutes TextBoxes & Checklists
 * - Pushes notebook tasks/schedules back as Calendar events
 */
data class DeviceCalendarInfo(
  val id: Long,
  val displayName: String,
  val accountName: String,
  val accountType: String,
  val providerLabel: String,
)

data class CalendarAgendaEvent(
  val eventId: Long,
  val calendarId: Long,
  val title: String,
  val startMillis: Long,
  val endMillis: Long,
  val location: String,
  val description: String,
  val providerLabel: String,
)

object DeviceCalendarSyncManager {

  fun hasCalendarPermission(context: Context): Boolean {
    val r = ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED
    val w = ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_CALENDAR) == PackageManager.PERMISSION_GRANTED
    return r && w
  }

  internal fun classifyProvider(accountType: String, accountName: String): String {
    val lowType = accountType.lowercase()
    val lowName = accountName.lowercase()
    return when {
      lowType.contains("google") || lowName.endsWith("@gmail.com") -> "Google カレンダー"
      lowType.contains("exchange") || lowType.contains("microsoft") || lowType.contains("outlook") ||
        lowName.contains("outlook.") || lowName.contains("hotmail.") || lowName.contains("office365") -> "Outlook"
      else -> "端末カレンダー"
    }
  }

  suspend fun listAvailableCalendars(context: Context): List<DeviceCalendarInfo> = withContext(Dispatchers.IO) {
    if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CALENDAR) != PackageManager.PERMISSION_GRANTED) {
      return@withContext emptyList()
    }
    val out = mutableListOf<DeviceCalendarInfo>()
    val projection = arrayOf(
      CalendarContract.Calendars._ID,
      CalendarContract.Calendars.CALENDAR_DISPLAY_NAME,
      CalendarContract.Calendars.ACCOUNT_NAME,
      CalendarContract.Calendars.ACCOUNT_TYPE,
    )
    runCatching {
      context.contentResolver.query(CalendarContract.Calendars.CONTENT_URI, projection, null, null, null)?.use { c ->
        while (c.moveToNext()) {
          val id = c.getLong(0)
          val name = c.getString(1).orEmpty().ifBlank { "Calendar $id" }
          val acct = c.getString(2).orEmpty()
          val type = c.getString(3).orEmpty()
          out += DeviceCalendarInfo(
            id = id,
            displayName = name,
            accountName = acct,
            accountType = type,
            providerLabel = classifyProvider(type, acct),
          )
        }
      }
    }
    out
  }

  suspend fun queryEventsForRange(
    context: Context,
    startMillis: Long,
    endMillis: Long,
  ): List<CalendarAgendaEvent> = withContext(Dispatchers.IO) {
    if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CALENDAR) != PackageManager.PERMISSION_GRANTED) {
      return@withContext emptyList()
    }
    val calendarsById = listAvailableCalendars(context).associateBy { it.id }
    val out = mutableListOf<CalendarAgendaEvent>()
    val uri = CalendarContract.Instances.CONTENT_URI.buildUpon()
      .appendPath(startMillis.toString())
      .appendPath(endMillis.toString())
      .build()
    val projection = arrayOf(
      CalendarContract.Instances.EVENT_ID,
      CalendarContract.Instances.CALENDAR_ID,
      CalendarContract.Instances.TITLE,
      CalendarContract.Instances.BEGIN,
      CalendarContract.Instances.END,
      CalendarContract.Instances.EVENT_LOCATION,
      CalendarContract.Instances.DESCRIPTION,
    )
    runCatching {
      context.contentResolver.query(
        uri,
        projection,
        null,
        null,
        "${CalendarContract.Instances.BEGIN} ASC",
      )?.use { c ->
        while (c.moveToNext()) {
          val calId = c.getLong(1)
          val cal = calendarsById[calId]
          out += CalendarAgendaEvent(
            eventId = c.getLong(0),
            calendarId = calId,
            title = c.getString(2).orEmpty().ifBlank { "(無題の予定)" },
            startMillis = c.getLong(3),
            endMillis = c.getLong(4),
            location = c.getString(5).orEmpty(),
            description = c.getString(6).orEmpty(),
            providerLabel = cal?.providerLabel ?: "カレンダー",
          )
        }
      }
    }
    out
  }

  fun queryTodayRangeMillis(): Pair<Long, Long> {
    val cal = Calendar.getInstance()
    cal.set(Calendar.HOUR_OF_DAY, 0)
    cal.set(Calendar.MINUTE, 0)
    cal.set(Calendar.SECOND, 0)
    cal.set(Calendar.MILLISECOND, 0)
    val start = cal.timeInMillis
    cal.add(Calendar.DAY_OF_YEAR, 1)
    return start to cal.timeInMillis
  }

  fun formatAgendaTextForPlanner(events: List<CalendarAgendaEvent>): String {
    if (events.isEmpty()) return "本日の予定はありません。"
    val tf = SimpleDateFormat("HH:mm", Locale.getDefault())
    return buildString {
      appendLine("📅 本日の予定 (${SimpleDateFormat("MM/dd (E)", Locale.JAPANESE).format(Date())})")
      events.forEach { ev ->
        val s = tf.format(Date(ev.startMillis))
        val e = tf.format(Date(ev.endMillis))
        appendLine("• $s–$e  ${ev.title} [${ev.providerLabel}]")
        if (ev.location.isNotBlank()) appendLine("   場所: ${ev.location}")
      }
    }.trimEnd()
  }

  private val registration=kotlinx.coroutines.sync.Mutex()
  suspend fun insertEventToCalendar(
    context: Context,
    calendarId: Long,
    title: String,
    startMillis: Long,
    durationMinutes: Int = 60,
    description: String = "MyNote プランナーから登録",
  ): Result<Long> = withContext(Dispatchers.IO) {
    if (ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_CALENDAR) != PackageManager.PERMISSION_GRANTED) {
      return@withContext Result.failure(SecurityException("カレンダー書込み権限がありません"))
    }
    runCatching {
      registration.lock()
      try {
      check(hasCalendarPermission(context)) { "カレンダーの読み書きを許可してください" }
      val duplicate=context.contentResolver.query(CalendarContract.Events.CONTENT_URI,
        arrayOf(CalendarContract.Events._ID),
        "calendar_id=? AND dtstart=? AND title=? AND deleted=0",
        arrayOf(calendarId.toString(),startMillis.toString(),title.trim()),null)
        ?.use { it.moveToFirst() } ?: error("既存の予定を確認できません")
      check(!duplicate) { "同じ開始日時・タイトルの予定が登録済みです" }
      val values = ContentValues().apply {
        put(CalendarContract.Events.DTSTART, startMillis)
        put(CalendarContract.Events.DTEND, startMillis + durationMinutes * 60_000L)
        put(CalendarContract.Events.TITLE, title.trim().ifBlank { "MyNote タスク" })
        put(CalendarContract.Events.DESCRIPTION, description)
        put(CalendarContract.Events.CALENDAR_ID, calendarId)
        put(CalendarContract.Events.EVENT_TIMEZONE, TimeZone.getDefault().id)
      }
      val inserted = context.contentResolver.insert(CalendarContract.Events.CONTENT_URI, values)
        ?: error("予定の登録に失敗しました")
      inserted.lastPathSegment?.toLongOrNull() ?: 0L
      } finally { registration.unlock() }
    }
  }
}
