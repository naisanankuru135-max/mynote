package com.mynote.app.ui.editor

import com.mynote.app.data.*
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class V54PerformanceTest {
  @Test fun barriersAndChangesInFlightAreNeverSkipped() = runBlocking {
    val writes = EditorWriteQueue()
    val events = mutableListOf<Int>()
    val started = CompletableDeferred<Unit>()
    val resume = CompletableDeferred<Unit>()
    val worker = launch { for (write in writes) write() }
    writes.latest("page", "ink") { started.complete(Unit); resume.await(); events.add(-1) }
    started.await()
    repeat(10000) { i -> writes.latest("page", "ink") { events.add(i) } }
    writes.trySend { events.add(10000) }
    writes.latest("page", "ink") { events.add(10001) }
    writes.latest("page", null) { events.add(10002) }
    writes.latest("other", null) { events.add(10003) }
    writes.close()
    resume.complete(Unit)
    worker.join()
    assertEquals(listOf(-1, 9999, 10000, 10001, 10002, 10003), events)
    assertTrue(writes.trySend { fail() }.isFailure)
  }

  @Test fun chunksPreserveUndoAndAllowBranching() {
    var items: List<Int> = emptyList()
    val history = ArrayDeque<List<Int>>()
    repeat(4000) { i ->
      history.addLast(items)
      if (history.size > 25) history.removeFirst()
      items = InkChunks.append(items, List(7) { i * 7 + it })
    }
    assertEquals((0 until 28000).toList(), items)
    for (prior in history) {
      assertEquals(items.take(prior.size), prior)
      assertEquals(prior + -1, InkChunks.append(prior, listOf(-1)))
    }
    assertEquals(27999, items.last())
  }

  @Test fun binaryVisibilityMatchesReferenceIncludingGaps() {
    val metrics = VerticalStripLayout.computeMetrics(List(300) { PageMeta(heightDp = 200f + it % 67) })
    val random = kotlin.random.Random(54)
    repeat(3000) {
      val y = random.nextInt(-1000, 90000).toFloat()
      val end = y + random.nextInt(0, 2200)
      val center = (y + end) / 2f
      val nearest = metrics.indexOfFirst { center <= it.bottomYDp + 12f }.let { if (it < 0) metrics.lastIndex else it }
      val visible = metrics.filter { it.bottomYDp >= y && it.topYDp <= end }
      val first = visible.firstOrNull()?.pageIndex ?: nearest
      val last = visible.lastOrNull()?.pageIndex ?: nearest
      assertEquals((first - 1).coerceAtLeast(0)..(last + 1).coerceAtMost(metrics.lastIndex),
        VerticalStripLayout.visiblePageIndices(metrics, y, end))
    }
  }

  @Test fun zoomedPdfNeverAllocatesForTheWholePage() {
    assertNull(visiblePdfRegion(0, 0, 950, 1024, 1080, 1920, 1000, 1500000))
    assertNull(visiblePdfRegion(-10000, 0, 9000, 12000, 1080, 1920, 900, 1500000))
    val crop = visiblePdfRegion(-3400, -1000, 12700, 18000, 1600, 2400, 1200, 1000000)!!
    assertEquals(1600, crop.width)
    assertEquals(2400, crop.height)
    assertTrue(crop.pixelsWide * crop.pixelsHigh <= 1000000)
    val edge = visiblePdfRegion(400, 20, 3000, 4200, 1200, 1600, 1000, 1500000)!!
    assertEquals(400, edge.left)
    assertEquals(800, edge.width)
    assertEquals(1580, edge.height)
  }

  @Test fun sustainedEditingAndScrolling() = runBlocking {
    val metrics = List(10000) { PageStripMetric(it, it.toString(), it * 1024f, 760f, 1000f) }
    val seconds = System.getenv("MYNOTE_SOAK_SECONDS")?.toLongOrNull()?.coerceIn(0, 3600) ?: 0L
    val start = System.nanoTime()
    var batches = 0
    do {
      var current: List<Int> = emptyList()
      val history = ArrayDeque<List<Int>>()
      val queue = EditorWriteQueue()
      var saved = 0
      repeat(2000) { i ->
        current = InkChunks.append(current, listOf(i))
        history.addLast(current)
        if (history.size > 25) history.removeFirst()
        val snapshot = current
        queue.latest("page", "layer") { saved = snapshot.size }
        val page = (i * 31 + batches) % metrics.size
        val y = page * 1024f
        check(page in VerticalStripLayout.visiblePageIndices(metrics, y, y + 1500))
        check(history.first().last() == maxOf(0, i - 24))
      }
      queue.close()
      for (write in queue) write()
      check(saved == 2000)
      batches++
      if (seconds > 0) Thread.sleep(15)
    } while (System.nanoTime() - start < seconds * 1000000000L)
    println("V54_SOAK batches=$batches edits=${batches * 2000L} elapsedMs=${(System.nanoTime()-start)/1000000}")
  }
}
