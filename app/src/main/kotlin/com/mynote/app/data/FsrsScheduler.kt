package com.mynote.app.data

import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.roundToLong

/**
 * Spaced repetition (FSRS-inspired) scheduler for [TapeItem] active recall review.
 * Computes the next review timestamp, updated difficulty (1..10), and memory stability in days.
 */
object FsrsScheduler {

  private const val DAY_MS = 24L * 60L * 60L * 1000L

  fun isDue(tape: TapeItem, nowMs: Long = System.currentTimeMillis()): Boolean {
    if (tape.nextReviewAtMs <= 0L) return tape.lastReviewedAtMs > 0L || tape.wrongCount > 0 || tape.correctCount == 0
    return nowMs >= tape.nextReviewAtMs
  }

  fun scheduleReview(
    tape: TapeItem,
    remembered: Boolean,
    nowMs: Long = System.currentTimeMillis(),
  ): TapeItem {
    val prevStab = tape.fsrsStabilityDays.coerceIn(0.25f, 365f)
    val prevDiff = tape.fsrsDifficulty.coerceIn(1f, 10f)

    return if (remembered) {
      val gain = (1.35f + 0.9f * exp(-0.08 * prevDiff).toFloat())
      val nextStab = (prevStab * gain).coerceIn(1f, 365f)
      val nextDiff = (prevDiff - 0.35f).coerceIn(1f, 10f)
      val intervalMs = (nextStab * DAY_MS).roundToLong().coerceAtLeast(DAY_MS)
      tape.copy(
        correctCount = tape.correctCount + 1,
        fsrsStabilityDays = nextStab,
        fsrsDifficulty = nextDiff,
        lastReviewedAtMs = nowMs,
        nextReviewAtMs = nowMs + intervalMs,
      )
    } else {
      val nextStab = (prevStab.pow(0.55f) * 0.5f).coerceIn(0.25f, 3f)
      val nextDiff = (prevDiff + 1.1f).coerceIn(1f, 10f)
      val intervalMs = (nextStab * DAY_MS).roundToLong().coerceAtLeast(10L * 60L * 1000L)
      tape.copy(
        wrongCount = tape.wrongCount + 1,
        fsrsStabilityDays = nextStab,
        fsrsDifficulty = nextDiff,
        lastReviewedAtMs = nowMs,
        nextReviewAtMs = nowMs + intervalMs,
      )
    }
  }
}
