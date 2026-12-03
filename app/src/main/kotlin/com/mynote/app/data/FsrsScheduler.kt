package com.mynote.app.data

import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.roundToLong

/**
 * N-08: 4-rating FSRS-inspired Spaced Repetition scheduler for [TapeItem] active recall review.
 * Computes elapsed days, Retrievability R = (1 + elapsedDays / (9 * S))^-1,
 * next review interval, updated difficulty (1..10), and memory stability in days.
 */
object FsrsScheduler {

  private const val DAY_MS = 24L * 60L * 60L * 1000L
  private const val TARGET_RETENTION = 0.9

  /**
   * Computes current memory retrievability in [0.0, 1.0] given elapsed time since last review.
   */
  fun retrievability(tape: TapeItem, nowMs: Long = System.currentTimeMillis()): Float {
    if (tape.lastReviewedAtMs <= 0L) return if (tape.correctCount > 0) 0.9f else 0f
    val elapsedDays = ((nowMs - tape.lastReviewedAtMs).coerceAtLeast(0L).toDouble()) / DAY_MS.toDouble()
    val stability = tape.fsrsStabilityDays.coerceIn(0.25f, 365f).toDouble()
    return (1.0 + elapsedDays / (9.0 * stability)).pow(-1.0).toFloat().coerceIn(0f, 1f)
  }

  fun elapsedDays(tape: TapeItem, nowMs: Long = System.currentTimeMillis()): Float {
    if (tape.lastReviewedAtMs <= 0L) return 0f
    return ((nowMs - tape.lastReviewedAtMs).coerceAtLeast(0L).toFloat()) / DAY_MS.toFloat()
  }

  fun isDue(tape: TapeItem, nowMs: Long = System.currentTimeMillis()): Boolean {
    if (tape.nextReviewAtMs <= 0L) return tape.lastReviewedAtMs > 0L || tape.wrongCount > 0 || tape.correctCount == 0
    if (nowMs >= tape.nextReviewAtMs) return true
    return retrievability(tape, nowMs) < TARGET_RETENTION.toFloat()
  }

  fun scheduleReview(
    tape: TapeItem,
    remembered: Boolean,
    nowMs: Long = System.currentTimeMillis(),
  ): TapeItem = scheduleReview(
    tape = tape,
    rating = if (remembered) FsrsRating.GOOD else FsrsRating.AGAIN,
    nowMs = nowMs,
  )

  fun scheduleReview(
    tape: TapeItem,
    rating: FsrsRating,
    nowMs: Long = System.currentTimeMillis(),
  ): TapeItem {
    val prevStab = tape.fsrsStabilityDays.coerceIn(0.25f, 365f)
    val prevDiff = tape.fsrsDifficulty.coerceIn(1f, 10f)
    val r = retrievability(tape, nowMs).coerceIn(0.1f, 1f)

    return when (rating) {
      FsrsRating.AGAIN -> {
        val nextStab = (prevStab.pow(0.55f) * 0.5f).coerceIn(0.25f, 3f)
        val nextDiff = (prevDiff + 1.15f).coerceIn(1f, 10f)
        val intervalMs = (nextStab * DAY_MS).roundToLong().coerceAtLeast(10L * 60L * 1000L)
        tape.copy(
          wrongCount = tape.wrongCount + 1,
          fsrsStabilityDays = nextStab,
          fsrsDifficulty = nextDiff,
          lastReviewedAtMs = nowMs,
          nextReviewAtMs = nowMs + intervalMs,
        )
      }
      FsrsRating.HARD -> {
        val gain = (1.12f + 0.35f * exp(-0.08 * prevDiff).toFloat() * (1.25f - 0.25f * r))
        val nextStab = (prevStab * gain).coerceIn(0.5f, 365f)
        val nextDiff = (prevDiff + 0.35f).coerceIn(1f, 10f)
        val intervalMs = (nextStab * DAY_MS).roundToLong().coerceAtLeast(12L * 60L * 60L * 1000L)
        tape.copy(
          correctCount = tape.correctCount + 1,
          fsrsStabilityDays = nextStab,
          fsrsDifficulty = nextDiff,
          lastReviewedAtMs = nowMs,
          nextReviewAtMs = nowMs + intervalMs,
        )
      }
      FsrsRating.GOOD -> {
        val forgetBonus = 1f + (1f - r) * 0.6f
        val gain = (1.35f + 0.9f * exp(-0.08 * prevDiff).toFloat()) * forgetBonus
        val nextStab = (prevStab * gain).coerceIn(1f, 365f)
        val nextDiff = (prevDiff - 0.25f).coerceIn(1f, 10f)
        val intervalMs = (nextStab * DAY_MS).roundToLong().coerceAtLeast(DAY_MS)
        tape.copy(
          correctCount = tape.correctCount + 1,
          fsrsStabilityDays = nextStab,
          fsrsDifficulty = nextDiff,
          lastReviewedAtMs = nowMs,
          nextReviewAtMs = nowMs + intervalMs,
        )
      }
      FsrsRating.EASY -> {
        val forgetBonus = 1f + (1f - r) * 0.8f
        val gain = (1.85f + 1.45f * exp(-0.08 * prevDiff).toFloat()) * forgetBonus
        val nextStab = (prevStab * gain).coerceIn(2f, 365f)
        val nextDiff = (prevDiff - 0.75f).coerceIn(1f, 10f)
        val intervalMs = (nextStab * DAY_MS).roundToLong().coerceAtLeast(2L * DAY_MS)
        tape.copy(
          correctCount = tape.correctCount + 1,
          fsrsStabilityDays = nextStab,
          fsrsDifficulty = nextDiff,
          lastReviewedAtMs = nowMs,
          nextReviewAtMs = nowMs + intervalMs,
        )
      }
    }
  }
}
