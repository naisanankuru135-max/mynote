package com.mynote.app.data

/** Logical order stays unchanged even when the first page is on the right. */
internal fun bookStart(index: Int, cover: Boolean): Int {
  val first = if (cover) 1 else 0
  return if (index <= first) index.coerceAtLeast(0) else index - (index - first) % 2
}

internal fun bookRange(index: Int, count: Int, cover: Boolean): IntRange {
  if (count <= 0) return IntRange.EMPTY
  val start = bookStart(index.coerceIn(0, count - 1), cover)
  return start..(if (cover && start == 0) 0 else minOf(start + 1, count - 1))
}

internal fun bookOrder(count: Int, cover: Boolean, right: Boolean): Sequence<List<Int>> = sequence {
  var i = 0
  while (i < count) {
    val range = bookRange(i, count, cover)
    yield(if (right) range.reversed().toList() else range.toList())
    i = range.last + 1
  }
}
