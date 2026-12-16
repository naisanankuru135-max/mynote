package com.mynote.app.data

import androidx.compose.runtime.mutableIntStateOf
import kotlinx.coroutines.delay

/** Budget for optional work only. Never adjusts pixels per pen unit or samples a stroke. */
internal data class InkBudget(val nodes: Int, val samples: Long, val neighbours: Int, val cacheBytes: Int)

internal fun inkBudget(heap: Long, free: Long, trimmed: Boolean): InkBudget = when {
  trimmed || free < 36L * MIB -> InkBudget(0, 0, 0, MIB)
  heap < 256L * MIB || free < 80L * MIB -> InkBudget(48, 24000, 0, 2 * MIB)
  heap < 512L * MIB || free < 144L * MIB -> InkBudget(128, 80000, 1, 6 * MIB)
  else -> InkBudget(320, 240000, 1, displayCacheBytes(heap))
}

internal object WritingLoad {
  private fun now() = System.nanoTime() / 1_000_000L
  @Volatile private var last = Long.MIN_VALUE / 2
  @Volatile private var trimUntil = Long.MIN_VALUE / 2
  private val trimGeneration = mutableIntStateOf(0)
  val generation: Int get() = trimGeneration.intValue

  private val pointers = java.util.concurrent.atomic.AtomicInteger()
  fun start() { pointers.incrementAndGet(); touch() }
  fun stop() { touch(); pointers.decrementAndGet() }
  fun touch() { last = now() }
  fun busy() = pointers.get() > 0 || now() - last < 420L
  suspend fun awaitIdle() {
    while (busy()) delay(if (pointers.get() > 0) 150L else (420L - (now() - last)).coerceIn(1L, 420L))
  }

  fun trim() {
    trimUntil = now() + 8000L
    trimGeneration.intValue++
  }

  fun budget(): InkBudget {
    val vm = Runtime.getRuntime()
    return inkBudget(vm.maxMemory(), vm.maxMemory() - vm.totalMemory() + vm.freeMemory(), now() < trimUntil)
  }
}
