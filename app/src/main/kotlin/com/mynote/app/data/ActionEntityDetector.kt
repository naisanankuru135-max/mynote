package com.mynote.app.data

import java.util.Calendar

/**
 * G-11: Smart Action Entity Detector for handwritten OCR results, TextBoxes, and Sticky Notes.
 * Pure-Kotlin regex detection so it runs offline in zero-latency and is unit-testable.
 */
enum class ActionEntityType(val displayLabel: String) {
  URL("URLを開く"),
  EMAIL("メール作成"),
  PHONE("電話/連絡"),
  CALENDAR_EVENT("カレンダー登録"),
  MAP_ADDRESS("マップ/場所"),
}

data class DetectedActionEntity(
  val type: ActionEntityType,
  val matchedText: String,
  val normalizedValue: String,
  val startIndex: Int,
  val endIndex: Int,
  val eventStartMillis: Long? = null,
)

object ActionEntityDetector {

  private val urlRegex = Regex("""https?://[^\s<>"{}|\\^`\[\]]+""", RegexOption.IGNORE_CASE)
  private val emailRegex = Regex("""[A-Za-z0-9._%+\-]+@[A-Za-z0-9.\-]+\.[A-Za-z]{2,}""")
  private val phoneRegex = Regex("""(?<![\dA-Za-z])(?:0\d{1,4}[-\s]?\d{1,4}[-\s]?\d{3,4}|\+\d{1,3}[-\s]?\d{1,4}[-\s]?\d{2,4}[-\s]?\d{3,4})(?![\d])""")
  private val isoDateRegex = Regex("""\b(20\d{2})[/\-年](\d{1,2})[/\-月](\d{1,2})日?(?:\s+(\d{1,2}):(\d{2}))?\b""")
  private val jpMonthDayRegex = Regex("""(?<!\d)(\d{1,2})月(\d{1,2})日(?:\s*(\d{1,2})[時:](\d{1,2})?分?)?""")

  fun detectAll(text: String): List<DetectedActionEntity> {
    if (text.isBlank()) return emptyList()
    val results = mutableListOf<DetectedActionEntity>()
    val seenSpans = mutableListOf<IntRange>()

    fun overlaps(range: IntRange): Boolean =
      seenSpans.any { existing -> range.first <= existing.last && existing.first <= range.last }

    urlRegex.findAll(text).forEach { m ->
      val clean = m.value.trimEnd('.', ',', ')', '）', '」', '、', '。')
      val range = m.range.first until (m.range.first + clean.length)
      if (!overlaps(range)) {
        seenSpans += range
        results += DetectedActionEntity(
          type = ActionEntityType.URL,
          matchedText = clean,
          normalizedValue = clean,
          startIndex = range.first,
          endIndex = range.last + 1,
        )
      }
    }

    emailRegex.findAll(text).forEach { m ->
      if (!overlaps(m.range)) {
        seenSpans += m.range
        results += DetectedActionEntity(
          type = ActionEntityType.EMAIL,
          matchedText = m.value,
          normalizedValue = m.value,
          startIndex = m.range.first,
          endIndex = m.range.last + 1,
        )
      }
    }

    phoneRegex.findAll(text).forEach { m ->
      val digits = m.value.filter { it.isDigit() || it == '+' }
      if (digits.length >= 9 && !overlaps(m.range)) {
        seenSpans += m.range
        results += DetectedActionEntity(
          type = ActionEntityType.PHONE,
          matchedText = m.value.trim(),
          normalizedValue = digits,
          startIndex = m.range.first,
          endIndex = m.range.last + 1,
        )
      }
    }

    isoDateRegex.findAll(text).forEach { m ->
      if (!overlaps(m.range)) {
        val year = m.groupValues[1].toIntOrNull() ?: 2026
        val month = (m.groupValues[2].toIntOrNull() ?: 1).coerceIn(1, 12)
        val day = (m.groupValues[3].toIntOrNull() ?: 1).coerceIn(1, 31)
        val hour = m.groupValues[4].toIntOrNull()?.coerceIn(0, 23) ?: 9
        val min = m.groupValues[5].toIntOrNull()?.coerceIn(0, 59) ?: 0
        val cal = Calendar.getInstance().apply {
          set(year, month - 1, day, hour, min, 0)
          set(Calendar.MILLISECOND, 0)
        }
        seenSpans += m.range
        results += DetectedActionEntity(
          type = ActionEntityType.CALENDAR_EVENT,
          matchedText = m.value,
          normalizedValue = "%04d-%02d-%02d %02d:%02d".format(year, month, day, hour, min),
          startIndex = m.range.first,
          endIndex = m.range.last + 1,
          eventStartMillis = cal.timeInMillis,
        )
      }
    }

    jpMonthDayRegex.findAll(text).forEach { m ->
      if (!overlaps(m.range)) {
        val now = Calendar.getInstance()
        val year = now.get(Calendar.YEAR)
        val month = (m.groupValues[1].toIntOrNull() ?: 1).coerceIn(1, 12)
        val day = (m.groupValues[2].toIntOrNull() ?: 1).coerceIn(1, 31)
        val hour = m.groupValues[3].toIntOrNull()?.coerceIn(0, 23) ?: 9
        val min = m.groupValues[4].toIntOrNull()?.coerceIn(0, 59) ?: 0
        val cal = Calendar.getInstance().apply {
          set(year, month - 1, day, hour, min, 0)
          set(Calendar.MILLISECOND, 0)
        }
        seenSpans += m.range
        results += DetectedActionEntity(
          type = ActionEntityType.CALENDAR_EVENT,
          matchedText = m.value,
          normalizedValue = "%04d-%02d-%02d %02d:%02d".format(year, month, day, hour, min),
          startIndex = m.range.first,
          endIndex = m.range.last + 1,
          eventStartMillis = cal.timeInMillis,
        )
      }
    }

    return results.sortedBy { it.startIndex }
  }
}
