package com.mynote.app.data

import java.io.*
import java.security.MessageDigest
import kotlinx.serialization.Serializable

internal const val DAY696 = 86_400_000L
internal const val INDEX_LIMIT = 16L*1024*1024
internal val cutName = Regex("mn696-([a-f0-9]{32})-([a-f0-9]{64})\\.cut")
internal val cutData = Regex("mn696-[a-f0-9]{32}\\.(base|map)")
internal val cutAck = Regex("mn696-([a-f0-9]{64})-([a-f0-9]{24})\\.read")
internal val indexName = Regex("[a-f0-9]{64}\\.(list|map)")

@Serializable
internal data class Checkpoint(
  val id: String, val author: String, val hash: String, val retired: List<String>,
  val originals: List<String>, val time: Long, val versions: Int,
) {
  val root get() = Commit(id,"0","0",hash)
  val data get() = "mn696-$id.base"
  val map get() = "mn696-$id.map"
}

internal fun checkpointHash(input: InputStream, entry: Commit, guard: () -> Unit): String {
  val md = entry.verifier()
  val buffer = ByteArray(128*1024)
  input.use {
    while (true) {
      guard()
      val n = it.read(buffer)
      if (n < 0) break
      vaultCheck(n > 0)
      md.update(buffer,0,n)
    }
  }
  return md.digest().vaultHex()
}

internal class Retention(private val now: Long) {
  private val weeks = mutableSetOf<Long>()
  private var edits = 0
  // Visit newest first. Unknown/future dates cannot authorize expiration.
  fun keep(time: Long, acknowledgement: Boolean = false): Boolean {
    if (!acknowledgement) edits++
    if (edits <= 8 || time <= 0 || time >= now - 30*DAY696) return true
    if (time < now - 90*DAY696 || acknowledgement) return false
    return weeks.add(time/HOLD_MS)
  }
}

internal data class SnapshotSource(val file: File, val commits: List<Commit>, val tip: String, val anchor: VaultAnchor) {
  fun rebuild(target: File, now: Long, guard: () -> Unit): Int =
    RandomAccessFile(file,"r").use {
      val source = VaultFile(it.channel,it.channel,guard)
      val latest = source.revision()
      vaultCheck(latest.anchor() == anchor)
      val keep = Retention(now)
      val offsets = mutableListOf<Long>()
      var cursor = latest
      var skipped = false
      while (true) {
        guard()
        vaultCheck(cursor.head.library == anchor.library)
        if (keep.keep(cursor.head.time,FileMail.ackOnly(cursor.head))) offsets.add(cursor.end)
        else skipped = true
        if (cursor.head.previous == 0L) break
        vaultCheck(cursor.head.previous in 1 until cursor.end)
        cursor = source.revision(cursor.head.previous)
      }
      if (!skipped) return 0
      val result = rebuildVault(source,offsets.asReversed().asSequence().map { end -> source.revision(end) },
        target,latest.head.version,guard)
      source.unchanged(latest)
      vaultCheck(result.head.generation == latest.head.generation && result.head.library == anchor.library &&
        result.head.books.mapValues { e -> e.value.mapValues { v -> v.value.hash } } ==
        latest.head.books.mapValues { e -> e.value.mapValues { v -> v.value.hash } })
      offsets.size
    }
}

// Only reproducible indexes are evicted. Never include the base for offline merges.
internal fun trimIndexes(dir: File, limit: Long = INDEX_LIMIT): Long {
  val files = dir.listFiles()?.filter { it.isFile && indexName.matches(it.name) }.orEmpty()
  var total = files.sumOf { it.length() }
  for (file in files.sortedBy { it.lastModified() }) {
    if (total <= limit) break
    val size = file.length()
    if (file.delete()) total -= size
  }
  return total
}

internal data class UsageDetail(val notes: Long, val attachments: Long, val history: Long)
internal fun File.usageDetail(): UsageDetail {
  val head = revision69().head
  val seen = hashSetOf<String>()
  var notes = 0L
  var attachments = 0L
  for (files in head.books.values) for ((path,block) in files) {
    if (!seen.add(block.hash)) continue
    if (path.substringAfterLast('.').lowercase() in setOf("pdf","jpg","jpeg","png","webp","gif","mp4","m4a","wav","mp3") ||
      path.startsWith("images/") || path.startsWith("attachments/")) attachments += block.size
    else notes += block.size
  }
  return UsageDetail(notes,attachments,(length()-attachments-notes).coerceAtLeast(0))
}
