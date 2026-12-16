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

/** Preserve unrelated blocks (and their recorded tiles) during every lasso drag frame. */
internal fun <T : Any> List<T>.editSelected(selection: Set<Int>, change: (T) -> T?): List<T> {
  if (selection.isEmpty()) return this
  val chunks = InkChunks.indexed(this)
  if (chunks !is InkChunks) return mapIndexedNotNull { i, item -> if (i in selection) change(item) else item }
  val selected = selection.filter { it in indices }.sorted()
  var cursor = 0
  var offset = 0
  return chunks.transformBlocks { block ->
    val start = offset
    offset += block.items.size
    if (cursor >= selected.size || selected[cursor] >= offset) null
    else block.items.mapIndexedNotNull { i, item ->
      if (cursor < selected.size && start + i == selected[cursor]) {
        cursor++
        change(item)
      } else item
    }
  }
}

/** Full chunks are immutable and shared by undo snapshots. Only the partial tail is copied. */
internal class InkChunks<T> private constructor(
  internal val blocks: List<Block<T>>,
  override val size: Int,
) : AbstractList<T>(), RandomAccess, com.mynote.app.data.InkBlocks<T> {
  // Block identity is shared across appends, undo/redo and local eraser edits.
  class Block<T>(val items: List<T>) {
    val token = Any()
    @Volatile var geometry: InkGeometry? = null
  }

  override fun visitBlocks(visit: (Any, List<T>) -> Unit) {
    for (block in blocks) visit(block.token, block.items)
  }

  private val starts = if (blocks.indices.all { it == blocks.lastIndex || blocks[it].items.size == BLOCK }) null
    else IntArray(blocks.size).apply { for (i in 1 until size) this[i] = this[i-1] + blocks[i-1].items.size }

  override fun get(index: Int): T {
    if (index !in indices) throw IndexOutOfBoundsException()
    if (starts == null) return blocks[index / BLOCK].items[index % BLOCK]
    val found = starts.binarySearch(index)
    val i = if (found < 0) -found - 2 else found
    return blocks[i].items[index - starts[i]]
  }

  fun transformBlocks(transform: (Block<T>) -> List<T>?): List<T> {
    var result: MutableList<Block<T>>? = null
    var count = size
    for ((i, block) in blocks.withIndex()) {
      val changed = transform(block)
      if (changed == null) result?.add(block) else {
        val out = result ?: blocks.subList(0, i).toMutableList().also { result = it }
        count += changed.size - block.items.size
        changed.chunked(BLOCK).forEach { out.add(Block(it)) }
      }
    }
    return result?.let { if (count == 0) emptyList() else InkChunks(it, count) } ?: this
  }

  companion object {
    const val BLOCK = 128
    fun <T> indexed(items: List<T>): List<T> =
      if (items is InkChunks || items.size < BLOCK) items else append(emptyList(), items)

    fun <T> append(base: List<T>, additions: List<T>): List<T> {
      if (additions.isEmpty()) return base
      if (base.size + additions.size < BLOCK) return base + additions
      val blocks = if (base is InkChunks<T>) base.blocks.toMutableList()
        else base.chunked(BLOCK).map { Block(it) }.toMutableList()
      val used = blocks.lastOrNull()?.items?.size ?: 0
      var cursor = 0
      if (used in 1 until BLOCK) {
        cursor = minOf(BLOCK - used, additions.size)
        blocks[blocks.lastIndex] = Block(blocks.last().items + additions.subList(0, cursor))
      }
      while (cursor < additions.size) {
        val end = minOf(cursor + BLOCK, additions.size)
        blocks.add(Block(additions.subList(cursor, end).toList()))
        cursor = end
      }
      return InkChunks(blocks, base.size + additions.size)
    }
  }
}
