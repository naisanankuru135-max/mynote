package com.mynote.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FsrsSchedulerTest {

  private val now = 1_700_000_000_000L

  @Test
  fun rememberedReviewIncreasesStabilityAndSchedulesFuture() {
    val initial = TapeItem(x = 10f, y = 10f, widthDp = 80f, heightDp = 24f, label = "光合成")
    assertTrue(FsrsScheduler.isDue(initial, now))

    val afterOne = FsrsScheduler.scheduleReview(initial, remembered = true, nowMs = now)
    assertEquals(1, afterOne.correctCount)
    assertTrue(afterOne.nextReviewAtMs > now)
    assertFalse(FsrsScheduler.isDue(afterOne, now + 60_000L))
    assertTrue(FsrsScheduler.isDue(afterOne, afterOne.nextReviewAtMs))

    val afterTwo = FsrsScheduler.scheduleReview(afterOne, remembered = true, nowMs = afterOne.nextReviewAtMs)
    assertEquals(2, afterTwo.correctCount)
    assertTrue(afterTwo.fsrsStabilityDays > afterOne.fsrsStabilityDays)
  }

  @Test
  fun missedReviewIncrementsWrongCountAndSchedulesShortRequeue() {
    val learned = TapeItem(
      x = 10f,
      y = 10f,
      widthDp = 80f,
      heightDp = 24f,
      fsrsStabilityDays = 10f,
      fsrsDifficulty = 4f,
      correctCount = 3,
      lastReviewedAtMs = now - 5_000_000L,
      nextReviewAtMs = now,
    )
    val lapsed = FsrsScheduler.scheduleReview(learned, remembered = false, nowMs = now)
    assertEquals(1, lapsed.wrongCount)
    assertTrue(lapsed.fsrsDifficulty > learned.fsrsDifficulty)
    assertTrue(lapsed.fsrsStabilityDays < learned.fsrsStabilityDays)
    assertTrue(lapsed.nextReviewAtMs > now)
  }
}
