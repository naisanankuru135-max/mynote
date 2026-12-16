package com.mynote.app.data

import java.io.File
import java.io.OutputStream
import java.io.RandomAccessFile
import java.util.IdentityHashMap
import java.util.zip.CRC32
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/** Immutable tokens never hold a Stroke, so keeping offsets cannot keep an editor alive. */
internal interface InkBlocks<T> {
  fun visitBlocks(visit: (Any, List<T>) -> Unit)
}

/**
 * Incrementally encode changed blocks. The previous complete file is the source of unchanged
 * ranges. Compact into a staged canonical JSON file in the same transaction so snapshots,
 * older clients, sync and crash recovery never have to interpret a second file format.
 * Called under the repository IO lock. Do not publish offsets until atomic replacement succeeds.
 */
internal class LayerDelta(private val json: Json) {
  private data class Range(val start: Long, val length: Int, val checksum: Long, val cumulative: Long)
  private val files = object : LinkedHashMap<File, IdentityHashMap<Any, Range>>(8, .75f, true) {
    override fun removeEldestEntry(eldest: MutableMap.MutableEntry<File, IdentityHashMap<Any, Range>>?) = size > 8
  }
  private val prefix = "{\"strokes\":[".toByteArray()
  private val suffix = "]}".toByteArray()

  data class Prefix(val count: Int, val length: Long, val checksum: Long)

  // A journal may only depend on an unchanged contiguous prefix in the durable file.
  fun invalidateRestoredFiles() { files.clear() }

  fun <T> prefixOf(file: File, items: List<T>): Prefix? {
    val old = files[file] ?: return null
    @Suppress("UNCHECKED_CAST")
    val blocks = items as? InkBlocks<T> ?: return null
    var prefixEnd = prefix.size.toLong()
    var matched = 0
    var crc = 0L
    var done = false
    blocks.visitBlocks { token, values ->
      val range = old[token]
      if (!done && range != null && range.start == prefixEnd + (if (matched == 0) 0 else 1)) {
        prefixEnd = range.start + range.length
        matched += values.size
        crc = range.cumulative
      } else done = true
    }
    return if (matched < 128 || items.size - matched > 128) null else Prefix(matched, prefixEnd, crc)
  }

  internal fun <T> save(file: File, items: List<T>, encode: (T) -> SerializedStroke,
    publish: ((OutputStream) -> Unit) -> Unit): Int {
    val old = files[file]
    val next = IdentityHashMap<Any, Range>()
    var encoded = 0
    val previous = if (old != null && file.isFile) try { RandomAccessFile(file, "r") }
      catch (_: java.io.IOException) { null } else null
    publish { stream ->
      previous.use { input ->
        val aggregate = CRC32()
        val out = java.util.zip.CheckedOutputStream(stream.buffered(65536), aggregate)
        out.write(prefix)
        var position = prefix.size.toLong()
        val crc = CRC32()
        var scratch = ByteArray(8192)
        fun block(token: Any?, values: List<T>) {
          if (values.isEmpty()) return
          if (position > prefix.size) { out.write(44); position++ }
          val start = position
          val range = token?.let { old?.get(it) }
          var reused = false
          crc.reset()
          if (input != null && range != null) {
            if (scratch.size < range.length) scratch = ByteArray(range.length)
            // A restore or an external replacement may have invalidated the offsets.
            reused = try {
              if (input.filePointer != range.start) input.seek(range.start)
              input.readFully(scratch, 0, range.length)
              crc.update(scratch, 0, range.length)
              crc.value == range.checksum
            } catch (_: java.io.IOException) { false }
            if (reused) {
              out.write(scratch, 0, range.length)
              position += range.length
            }
          }
          if (!reused) {
            crc.reset()
            for (i in values.indices) {
              if (i != 0) { out.write(44); crc.update(44); position++ }
              val bytes = json.encodeToString(encode(values[i])).toByteArray()
              out.write(bytes)
              crc.update(bytes)
              position += bytes.size
              encoded++
            }
          }
          val length = position - start
          if (token != null && length in 1L..524288L && next.size < 4096)
            next[token] = Range(start, length.toInt(), crc.value, aggregate.value)
        }
        @Suppress("UNCHECKED_CAST")
        val blocks = items as? InkBlocks<T>
        if (blocks != null) blocks.visitBlocks { token, values -> block(token, values) }
        else block(null, items)
        out.write(suffix)
        out.flush()
      }
    }
    if (next.isEmpty()) files.remove(file) else files[file] = next
    return encoded
  }
}
