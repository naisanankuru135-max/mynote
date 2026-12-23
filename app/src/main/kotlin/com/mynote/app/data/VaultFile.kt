package com.mynote.app.data

import java.io.*
import java.nio.ByteBuffer
import java.nio.channels.FileChannel
import java.security.MessageDigest
import java.util.UUID
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

internal val vaultJson = Json { encodeDefaults = true }
internal fun digest(bytes: ByteArray) = MessageDigest.getInstance("SHA-256").digest(bytes)
internal fun ByteArray.vaultHex(): String = joinToString("") { (it.toInt() and 255).toString(16).padStart(2, '0') }
internal fun safeVaultName(name: String) = name.isNotBlank() && name != "." && name != ".." &&
  name.length <= 255 && name.none { it == '/' || it == '\\' || it.code < 32 }

// Version 1 starts directly with the first attachment. Keep its bytes and index schema
// unchanged. Version 2 reserves a whole sniffing window before any payload.
internal const val SYNC_HEADER_SIZE = 4096
private val syncHeader = "MYNOTE-SYNC\nVERSION=2\n".toByteArray().copyOf(SYNC_HEADER_SIZE)

@Serializable internal data class VaultBlock(val hash: String, val offset: Long, val size: Long,
  @OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
  @kotlinx.serialization.EncodeDefault(kotlinx.serialization.EncodeDefault.Mode.NEVER)
  val framed: Boolean = false) {
  // Reversible bit inversion keeps PDF signatures, object tables and trailers
  // out of format sniffers. Same length, independent of I/O chunking. Not encryption.
  fun transform(bytes: ByteArray, off: Int, count: Int) {
    if (!framed) return
    val end = off + count
    for (i in off until end) bytes[i] = bytes[i].toInt().inv().toByte()
  }
}
@Serializable internal data class VaultHead(
  val version: Int = 1,
  val library: String = UUID.randomUUID().toString(),
  val generation: String = UUID.randomUUID().toString(),
  val time: Long = System.currentTimeMillis(),
  val previous: Long = 0,
  // Network stores retain compact ancestry proofs even when old block offsets are reclaimed.
  @OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
  @kotlinx.serialization.EncodeDefault(kotlinx.serialization.EncodeDefault.Mode.NEVER)
  val lineage: List<String> = emptyList(),
  val books: Map<String, Map<String, VaultBlock>> = emptyMap(),
  val folders: List<NotebookFolder> = emptyList(),
  val deleted: SyncTombstones = SyncTombstones(),
)
internal class VaultProblem(message: String) : IOException(message)
internal fun vaultCheck(ok: Boolean, message: String = "同期ファイルが不完全です。端末のデータを保持しました") {
  if (!ok) throw VaultProblem(message)
}
internal data class VaultRevision(val end: Long, val head: VaultHead, val hash: String)
internal data class VaultSource(val hash: String, val length: Long, val open: () -> InputStream)

// A commit is visible only after its checksummed footer. We never truncate an existing document.
// A provider must support random access. Replacing an opaque stream would destroy the previous commit.
internal class VaultFile(
  private val read: FileChannel, private val write: FileChannel = read,
  private val checkActive: () -> Unit = {},
) {
  private val magic = "MYNOTE68".toByteArray()
  private val footer = 44
  private val maxIndex = 32 * 1024 * 1024
  fun size() = read.size()
  private fun bytes(at: Long, count: Int): ByteArray {
    vaultCheck(at >= 0 && count >= 0 && at <= size() - count)
    val buf = ByteBuffer.allocate(count)
    while (buf.hasRemaining()) {
      checkActive()
      vaultCheck(read.read(buf, at + buf.position()) > 0)
    }
    return buf.array()
  }
  fun revision(end: Long = size()): VaultRevision {
    val tail = ByteBuffer.wrap(bytes(end-footer, footer))
    val hash = ByteArray(32).also { tail.get(it) }
    val length = tail.int
    vaultCheck(length in 1..maxIndex && ByteArray(8).also { tail.get(it) }.contentEquals(magic))
    val start = end - footer - length
    val data = bytes(start, length)
    vaultCheck(digest(data).contentEquals(hash))
    val state = vaultJson.decodeFromString<VaultHead>(data.decodeToString(throwOnInvalidSequence = true))
    vaultCheck(state.version in 1..2 && state.previous in 0..start && state.library.isNotBlank())
    val floor = if (state.version == 2) SYNC_HEADER_SIZE.toLong() else 0L
    if (state.version == 2) {
      vaultCheck(start >= floor && (state.previous == 0L || state.previous >= floor + footer))
      vaultCheck(bytes(0,SYNC_HEADER_SIZE).contentEquals(syncHeader),"同期ファイルの先頭が壊れています。書き込みを中止しました")
    }
    state.books.forEach { (id, files) ->
      vaultCheck(safeVaultName(id) && "meta.json" in files)
      files.forEach { (name, block) ->
        vaultCheck(name.split('/').all(::safeVaultName) && block.hash.length == 64 &&
          block.framed == (state.version == 2) && block.offset in floor..start && block.size in 0..(start-block.offset))
      }
    }
    vaultCheck(state.folders.all { safeVaultName(it.id) } && state.folders.distinctBy { it.id }.size == state.folders.size)
    val parents = state.folders.associate { it.id to it.parentId }
    for (folder in parents.keys) {
      var parent: String? = folder
      val visited = hashSetOf<String>()
      while (parent != null) {
        vaultCheck(visited.add(parent))
        parent = parents[parent]
      }
    }
    return VaultRevision(end, state, hash.vaultHex())
  }

  // Used only by explicit recovery, never to silently rewind a live file.
  fun recoverLatest(): VaultRevision {
    var end = size()
    while (end >= footer) {
      val start = (end - 65536).coerceAtLeast(0)
      val part = bytes(start, (end-start).toInt())
      for (i in part.size-magic.size downTo 0) if (part[i] == magic[0] && magic.indices.all { part[i+it] == magic[it] }) {
        try { return revision(start+i+magic.size) } catch (_: VaultProblem) { }
      }
      end = start + magic.size - 1
    }
    throw VaultProblem("復元できる世代がありません")
  }

  fun stream(block: VaultBlock) = object : InputStream() {
    private var pos = 0L
    override fun read(): Int {
      val b = ByteArray(1)
      return if (read(b,0,1) < 0) -1 else b[0].toInt() and 255
    }
    override fun read(b: ByteArray, off: Int, len: Int): Int {
      checkActive()
      if (len == 0) return 0
      if (pos >= block.size) return -1
      val n = this@VaultFile.read.read(ByteBuffer.wrap(b,off,minOf(len.toLong(),block.size-pos).toInt()), block.offset+pos)
      vaultCheck(n > 0)
      block.transform(b,off,n)
      pos += n
      return n
    }
  }

  fun copy(block: VaultBlock, out: OutputStream) {
    val md = MessageDigest.getInstance("SHA-256")
    var pos = 0L
    val buf = ByteBuffer.allocate(128*1024)
    while (pos < block.size) {
      checkActive()
      buf.clear()
      buf.limit(minOf(buf.capacity().toLong(), block.size-pos).toInt())
      val n = read.read(buf, block.offset+pos)
      vaultCheck(n > 0)
      block.transform(buf.array(),0,n)
      out.write(buf.array(),0,n)
      md.update(buf.array(),0,n)
      pos += n
    }
    vaultCheck(md.digest().vaultHex() == block.hash, "データの破損を検出しました。端末の版を保持しました")
  }

  fun document(id: String, files: Map<String,VaultBlock>): NotebookDocument {
    val meta = files.getValue("meta.json")
    vaultCheck(meta.size in 1..maxIndex.toLong())
    val raw = ByteArrayOutputStream().also { copy(meta,it) }.toByteArray()
    val doc = vaultJson.decodeFromString<NotebookDocument>(raw.decodeToString(throwOnInvalidSequence = true))
    vaultCheck(doc.meta.id == id && doc.meta.deletedAtMs == null && doc.pages.isNotEmpty())
    vaultCheck(doc.pages.distinctBy { it.id }.size == doc.pages.size)
    (doc.pages + doc.deletedPages).forEach { page ->
      vaultCheck(safeVaultName(page.id) && page.layers.all { safeVaultName(it.id) })
    }
    return doc.checkedDocument(id)
  }

  // The private copy is also a read-only recovery source when the document provider is offline.
  // An existing backup is replaced only after a complete generation can be opened.
  fun cacheTo(target: File, current: VaultRevision) {
    target.parentFile?.mkdirs()
    var start = 0L
    if (target.isFile) {
      RandomAccessFile(target,"r").use { raf ->
        val saved = try { VaultFile(raf.channel).revision() } catch (_: IOException) { null }
        if (saved != null && saved.end <= current.end) {
          val matches = try { revision(saved.end).anchor() == saved.anchor() } catch (_: VaultProblem) { false }
          if (matches) start = saved.end
        }
      }
    }
    if (start == current.end) return
    val work = if (start == 0L) File(target.parentFile,target.name+".partial") else target
    try {
      RandomAccessFile(work,"rw").use { raf ->
        raf.setLength(start)
        raf.seek(start)
        val buffer = ByteBuffer.allocate(128*1024)
        var pos = start
        while (pos < current.end) {
          checkActive()
          buffer.clear()
          buffer.limit(minOf(buffer.capacity().toLong(),current.end-pos).toInt())
          val n = read.read(buffer,pos)
          vaultCheck(n > 0)
          raf.write(buffer.array(),0,n)
          pos += n
        }
        raf.fd.sync()
        val cached = VaultFile(raf.channel,raf.channel,checkActive)
        vaultCheck(cached.revision().anchor() == current.anchor())
        current.head.books.values.flatMap { it.values }.distinctBy { it.offset to it.hash }
          .filter { it.offset >= start }.forEach { cached.copy(it,discard) }
      }
      if (work != target) java.nio.file.Files.move(work.toPath(),target.toPath(),
        java.nio.file.StandardCopyOption.ATOMIC_MOVE,java.nio.file.StandardCopyOption.REPLACE_EXISTING)
    } catch (error: Throwable) {
      if (work != target) work.delete()
      else RandomAccessFile(work,"rw").use { it.setLength(start) }
      throw error
    }
  }

  // Resume only a suffix prepared by this device. Compare the entire interrupted range first.
  // A valid competing commit must be merged normally, never completed from our stale shadow.
  fun resumePrepared(shadow: VaultFile, ticket: VaultAnchor): Boolean {
    val prepared = shadow.revision()
    vaultCheck(prepared.anchor() == ticket)
    val end = size()
    val base = prepared.head.previous
    if (end == prepared.end && revision().anchor() == ticket) return true
    if (end >= prepared.end || end < base) return false
    if (base > 0 && revision(base).anchor() != shadow.revision(base).anchor()) return false
    var cursor = base
    while (cursor < end) {
      val n = minOf(128L*1024,end-cursor).toInt()
      if (!bytes(cursor,n).contentEquals(shadow.bytes(cursor,n))) return false
      cursor += n
    }
    vaultCheck(end == size())
    transfer(shadow,prepared,end,base)
    return true
  }

  // Only transfer the already verified suffix. The index and footer are always written last.
  fun publish(old: VaultRevision?, shadow: VaultFile, result: VaultRevision) {
    unchanged(old)
    checkActive()
    transfer(shadow,result,old?.end ?: 0L,old?.end ?: 0L)
  }

  private fun transfer(shadow: VaultFile, result: VaultRevision, start: Long, base: Long) {
    var offset = start
    val buffer = ByteBuffer.allocate(128*1024)
    val stop = result.end-footer
    while (offset < result.end) {
      if (offset == stop) write.force(true)
      buffer.clear()
      buffer.limit(minOf(buffer.capacity().toLong(),(if (offset < stop) stop else result.end)-offset).toInt())
      vaultCheck(shadow.read.read(buffer,offset) > 0)
      buffer.flip()
      while (buffer.hasRemaining()) {
        vaultCheck(write.size() == offset,"保存先が変更されました。端末の世代を保持しました")
        val n = write.write(buffer,offset)
        vaultCheck(n > 0)
        offset += n
      }
    }
    write.force(true)
    vaultCheck(revision().anchor() == result.anchor())
    result.head.books.values.flatMap { it.values }.distinctBy { it.offset to it.hash }
      .filter { it.offset >= base }.forEach { copy(it,discard) }
  }

  fun unchanged(old: VaultRevision?) {
    vaultCheck(size() == (old?.end ?: 0L) && (old == null || revision().hash == old.hash),
      "他の端末で更新されました。読み直して再試行します")
  }

  fun append(old: VaultRevision?, next: VaultHead, sources: Map<String,VaultSource>): VaultRevision {
    vaultCheck(next.version in 1..2 && (old == null || next.version == old.head.version))
    val originalSize = old?.end ?: 0L
    val pending = next.books.values.flatMap { it.values }.filter { it.offset >= originalSize && it.size > 0 }
      .distinctBy { it.offset }.sortedBy { it.offset }
    val json = vaultJson.encodeToString(next).toByteArray()
    vaultCheck(json.size <= maxIndex,"同期する項目数が上限を超えました")
    val hash = digest(json)
    val tail = ByteBuffer.allocate(footer).put(hash).putInt(json.size).put(magic).array()
    unchanged(old)
    checkActive()
    var offset = originalSize
    fun add(data: ByteArray, n: Int = data.size) {
      val buf = ByteBuffer.wrap(data,0,n)
      while (buf.hasRemaining()) {
        vaultCheck(write.size() == offset,"別の書き込みを検出したため同期を停止しました")
        val count = write.write(buf,offset)
        vaultCheck(count > 0)
        offset += count
      }
    }
    val buf = ByteArray(128*1024)
    if (old == null && next.version == 2) add(syncHeader,syncHeader.size)
    for (block in pending) {
      vaultCheck(block.offset == offset)
      val md = MessageDigest.getInstance("SHA-256")
      sources.getValue(block.hash).open().use { input ->
        while (true) {
          val count = input.read(buf)
          if (count < 0) break
          md.update(buf,0,count)
          block.transform(buf,0,count)
          add(buf,count)
        }
      }
      vaultCheck(md.digest().vaultHex() == block.hash && offset == block.offset + block.size)
    }
    add(json)
    write.force(true)
    add(tail)
    write.force(true)
    val result = revision()
    vaultCheck(result.hash == hash.vaultHex() && result.end == offset)
    pending.forEach { copy(it, discard) }
    return result
  }

  companion object {
    private val discard = object : OutputStream() {
      override fun write(b: Int) {}
      override fun write(b: ByteArray, off: Int, len: Int) {}
    }
  }
}
