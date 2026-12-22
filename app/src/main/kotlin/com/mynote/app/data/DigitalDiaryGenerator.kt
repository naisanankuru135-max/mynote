package com.mynote.app.data

import java.time.LocalDate
import java.time.YearMonth
import java.time.format.TextStyle
import java.util.Locale
import java.util.UUID

/**
 * Ticket G-47: Auto-generates interlinked digital diaries (Annual overview + Monthly calendars
 * + Weekly spreads) with cross-page hyperlinks as [ExcerptBookmark] entries.
 */
object DigitalDiaryGenerator {

  data class GeneratedDiaryPlan(
    val title: String,
    val pages: List<PageMeta>,
    val objectsByPageId: Map<String, PageObjects>,
    val bookmarks: List<ExcerptBookmark>,
  )

  fun generateDiary(
    startYear: Int,
    startMonth: Int,
    monthCount: Int,
    includeWeeklyPages: Boolean = true,
    coverColorHex: Long = COVER_COLOR_PRESETS.first(),
    monday: Boolean? = null,
    holidays: Set<LocalDate> = emptySet(),
  ): GeneratedDiaryPlan {
    val safeYear = startYear.coerceIn(2020, 2050)
    val safeMonth = startMonth.coerceIn(1, 12)
    val safeCount = monthCount.coerceIn(1, 12)
    val startYm = YearMonth.of(safeYear, safeMonth)
    val title = "${safeYear}年${safeMonth}月始まり デジタルダイアリー (${safeCount}ヶ月)"

    val pages = mutableListOf<PageMeta>()
    val objectsByPageId = mutableMapOf<String, PageObjects>()
    val bookmarks = mutableListOf<ExcerptBookmark>()

    // 1. Annual Overview Page (Index 0)
    val overviewPage = PageMeta(
      id = UUID.randomUUID().toString(),
      templateOverride = PaperTemplate.PLANNER,
      customSectionTitles = listOf("年間概要 ($safeYear)", "目標・試験予定", "月別ジャンプ", "メモ"),
    )
    pages.add(overviewPage)
    bookmarks.add(
      ExcerptBookmark(
        label = "📅 年間概要",
        pageIndex = 0,
        worldX = 60f,
        worldY = 60f,
        isOutlineHeading = true,
        outlineLevel = 1,
      ),
    )

    val monthList = (0 until safeCount).map { startYm.plusMonths(it.toLong()) }
    val monthSummaryLines = StringBuilder("📆 ${title}\n")
    val monthPageIndexMap = mutableMapOf<YearMonth, Int>()

    for (ym in monthList) {
      val monthlyPageIdx = pages.size
      monthPageIndexMap[ym] = monthlyPageIdx
      val monthLabel = "${ym.year}年${ym.monthValue}月"
      monthSummaryLines.append("• $monthLabel → P.${monthlyPageIdx + 1}\n")

      val monthPage = PageMeta(
        id = UUID.randomUUID().toString(),
        templateOverride = PaperTemplate.PLANNER,
        customSectionTitles = listOf("$monthLabel カレンダー", "今月の重点目標", "振り返り", "フリーメモ"),
      )
      pages.add(monthPage)
      bookmarks.add(
        ExcerptBookmark(
          label = "🗓 $monthLabel",
          pageIndex = monthlyPageIdx,
          worldX = 60f,
          worldY = 60f,
          isOutlineHeading = true,
          outlineLevel = 2,
        ),
      )

      // Build 6-week calendar table
      val firstDay = ym.atDay(1)
      val daysInMonth = ym.lengthOfMonth()
      val startDow = (firstDay.dayOfWeek.value + if (monday==true) 6 else 0) % 7 // Sun=0..Sat=6
      val cells = if (monday==true) mutableListOf("月","火","水","木","金","土","日") else mutableListOf("日", "月", "火", "水", "木", "金", "土")
      for (slot in 0 until 42) {
        val dayNum = slot - startDow + 1
        if (dayNum in 1..daysInMonth) {
          cells.add(if (ym.atDay(dayNum) in holidays) "${dayNum}休" else "$dayNum")
        } else {
          cells.add("")
        }
      }
      val calTable = TableItem(
        x = 42f,
        y = 140f,
        rows = 7,
        cols = 7,
        cellWidthDp = 100f,
        cellHeightDp = 72f,
        cells = cells,
      )
      val monthHeader = TextBoxItem(
        x = 42f,
        y = 48f,
        widthDp = 680f,
        text = "$monthLabel   |   [年間概要 P.1]",
        fontSizeSp = 22f,
        isBold = true,
      )
      objectsByPageId[monthPage.id] = PageObjects(
        textBoxes = listOf(monthHeader),
        tables = listOf(calTable),
      )

      if (includeWeeklyPages) {
        var cursorDate = firstDay
        var weekNum = 1
        while (cursorDate.month == ym.month && weekNum <= 6) {
          val weekPageIdx = pages.size
          val weekEnd = cursorDate.plusDays(if (weekNum == 1 && monday!=null) 6L - startDow else 6L).let { if (it.isAfter(ym.atEndOfMonth())) ym.atEndOfMonth() else it }
          val weekLabel = "${ym.monthValue}/${cursorDate.dayOfMonth}〜${weekEnd.monthValue}/${weekEnd.dayOfMonth} (W$weekNum)"
          val weekPage = PageMeta(
            id = UUID.randomUUID().toString(),
            templateOverride = PaperTemplate.TWO_COLUMN,
            customSectionTitles = listOf(weekLabel, "週間タスク"),
          )
          pages.add(weekPage)
          bookmarks.add(
            ExcerptBookmark(
              label = "  └ $weekLabel",
              pageIndex = weekPageIdx,
              worldX = 60f,
              worldY = 60f,
              isOutlineHeading = true,
              outlineLevel = 3,
            ),
          )
          val dayRows = mutableListOf("曜日・日付", "予定 / タスク / メモ")
          var d: LocalDate = cursorDate
          while (!d.isAfter(weekEnd)) {
            val dow = d.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.JAPANESE)
            dayRows.add("${d.monthValue}/${d.dayOfMonth} ($dow)")
            dayRows.add(if (d in holidays) "休講" else "")
            d = d.plusDays(1)
          }
          val rowCount = dayRows.size / 2
          objectsByPageId[weekPage.id] = PageObjects(
            textBoxes = listOf(
              TextBoxItem(
                x = 42f,
                y = 46f,
                widthDp = 680f,
                text = "$monthLabel  $weekLabel   |   ← 月間 P.${monthlyPageIdx + 1}",
                fontSizeSp = 18f,
                isBold = true,
              ),
            ),
            tables = listOf(
              TableItem(
                x = 42f,
                y = 120f,
                rows = rowCount,
                cols = 2,
                cellWidthDp = 340f,
                cellHeightDp = 96f,
                cells = dayRows,
              ),
            ),
          )
          cursorDate = weekEnd.plusDays(1)
          weekNum++
        }
      }
    }

    objectsByPageId[overviewPage.id] = PageObjects(
      textBoxes = listOf(
        TextBoxItem(
          x = 48f,
          y = 56f,
          widthDp = 680f,
          text = monthSummaryLines.toString().trim(),
          fontSizeSp = 17f,
        ),
      ),
    )

    return GeneratedDiaryPlan(
      title = title,
      pages = pages,
      objectsByPageId = objectsByPageId,
      bookmarks = bookmarks,
    )
  }
}
