package com.mynote.app.ui.editor

import kotlinx.coroutines.channels.Channel
import java.util.RandomAccess

/** Only the unstarted tail may be replaced. A read barrier, close or a different key ends a batch. */
internal class EditorWriteQueue {
  private class Pending(val key: Pair<String, String?>, var action: suspend () -> Unit)
  private val tasks = Channel<suspend () -> Unit>(Channel.UNLIMITED)
  private var tail: Pending? = null

  operator fun iterator() = tasks.iterator()

  @Synchronized fun trySend(action: suspend () -> Unit): kotlinx.coroutines.channels.ChannelResult<Unit> {
    tail = null
    return tasks.trySend(action)
  }

  @Synchronized fun latest(page: String, layer: String?, action: suspend () -> Unit) {
    val key = page to layer
    val last = tail
    if (last != null && last.key == key) {
      last.action = action
      return
    }
    val pending = Pending(key, action)
    tail = pending
    if (!tasks.trySend {
      val write = synchronized(this) {
        if (tail === pending) tail = null
        pending.action
      }
      write()
    }.isSuccess) tail = null
  }

  @Synchronized fun close() {
    tail = null
    tasks.close()
  }
}

/** Full chunks are immutable and shared by undo snapshots. Only the partial tail is copied. */
internal class InkChunks<T> private constructor(
  private val chunks: List<List<T>>,
  override val size: Int,
) : AbstractList<T>(), RandomAccess {
  override fun get(index: Int): T {
    if (index !in indices) throw IndexOutOfBoundsException()
    return chunks[index / BLOCK][index % BLOCK]
  }

  companion object {
    private const val BLOCK = 128
    fun <T> append(base: List<T>, additions: List<T>): List<T> {
      if (additions.isEmpty()) return base
      if (base.size + additions.size < BLOCK) return base + additions
      val blocks = if (base is InkChunks<T>) base.chunks.toMutableList() else base.chunked(BLOCK).toMutableList()
      val used = base.size % BLOCK
      var cursor = 0
      if (used != 0) {
        cursor = minOf(BLOCK - used, additions.size)
        blocks[blocks.lastIndex] = blocks.last() + additions.subList(0, cursor)
      }
      while (cursor < additions.size) {
        val end = minOf(cursor + BLOCK, additions.size)
        blocks.add(additions.subList(cursor, end).toList())
        cursor = end
      }
      return InkChunks(blocks, base.size + additions.size)
    }
  }
}
