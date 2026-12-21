package com.mynote.app.data

import java.io.*
import java.nio.file.Files
import java.nio.file.StandardCopyOption.*
import java.util.UUID

internal const val CHANGED = "別端末が先に更新しました。最新版を取得して再試行します"
internal class ChangedVault : IOException(CHANGED)

// Null means a positively confirmed missing resource, never a connection failure.
internal interface VaultStore {
  fun head(): String?
  fun fetch(tag: String, destination: File)
  fun replace(expected: String?, source: File): String
}

internal fun File.revision69(): VaultRevision = RandomAccessFile(this,"r").use { VaultFile(it.channel).revision() }
internal fun File.installAt(target: File) {
  Files.move(toPath(),target.toPath(),ATOMIC_MOVE,REPLACE_EXISTING)
}

internal fun transferVault(input: InputStream, out: OutputStream, size: Long, guard: () -> Unit = {}) {
  vaultCheck(size >= 0)
  val bytes = ByteArray(128*1024)
  var left = size
  while (left > 0) {
    guard()
    val n = input.read(bytes,0,minOf(left,bytes.size.toLong()).toInt())
    vaultCheck(n > 0)
    out.write(bytes,0,n)
    left -= n
  }
}

internal fun File.checkedDownload(input: InputStream, size: Long, guard: () -> Unit = {}) {
  vaultCheck(size >= 44 && size < parentFile!!.usableSpace - 1024*1024,"保存領域または同期ファイルのサイズを確認してください")
  outputStream().use { transferVault(input,it,size,guard); it.fd.sync() }
  RandomAccessFile(this,"r").use { raf ->
    val vault = VaultFile(raf.channel,raf.channel,guard)
    val rev = vault.revision()
    val discard = object : OutputStream() {
      override fun write(b: Int) {}
      override fun write(b: ByteArray, off: Int, len: Int) {}
    }
    rev.head.books.values.flatMap { it.values }.distinctBy { it.offset to it.hash }.forEach { vault.copy(it,discard) }
  }
}

// Always build a new file. No live URI is ever truncated. Keep all data reachable from the last eight revisions.
internal fun packVault(source: VaultFile, last: VaultRevision, target: File, guard: () -> Unit): VaultRevision? {
  val versions = mutableListOf(last)
  while (versions.size < 8 && versions.last().head.previous > 0)
    versions += source.revision(versions.last().head.previous)
  if (versions.last().head.previous == 0L) return null
  return rebuildVault(source,versions.asReversed().asSequence(),target,last.head.version,guard)
}

// Keep the full history in an explicit copy. Only retain offsets while walking back,
// since each decoded index can be large. The old document is opened read-only.
internal fun framedCopy(original: File, target: File, guard: () -> Unit = {}): VaultRevision =
  RandomAccessFile(original,"r").use { input ->
    val source = VaultFile(input.channel,input.channel,guard)
    val current = source.revision()
    vaultCheck(current.head.version == 1)
    val ends = mutableListOf<Long>()
    var end = current.end
    while (end > 0) {
      guard()
      ends.add(end)
      val rev = source.revision(end)
      vaultCheck(rev.head.library == current.head.library && rev.head.version == 1)
      end = rev.head.previous
    }
    val converted = rebuildVault(source,ends.asReversed().asSequence().map { source.revision(it) },target,2,guard)
    source.unchanged(current)
    converted
  }

internal fun rebuildVault(source: VaultFile, versions: Sequence<VaultRevision>, target: File,
  version: Int, guard: () -> Unit): VaultRevision {
  val blocks = mutableMapOf<String,VaultBlock>()
  return RandomAccessFile(target,"rw").use { out ->
    vaultCheck(out.length() == 0L)
    val dest = VaultFile(out.channel,out.channel,guard)
    var prev: VaultRevision? = null
    for (rev in versions) {
      guard()
      val sources = mutableMapOf<String,VaultSource>()
      var offset = if (prev == null && version == 2) SYNC_HEADER_SIZE.toLong() else dest.size()
      val books = rev.head.books.mapValues { (_,files) ->
        files.mapValues { (_,block) ->
          blocks.getOrPut(block.hash) {
            sources[block.hash] = VaultSource(block.hash,block.size) { source.stream(block) }
            block.copy(offset = offset,framed = version == 2).also { offset += block.size }
          }.also { vaultCheck(it.size == block.size) }
        }
      }
      prev = dest.append(prev,rev.head.copy(version = version,previous = dest.size(),books = books),sources)
    }
    checkNotNull(prev)
  }
}

internal data class Exchange(val receipt: VaultReceipt, val tag: String, val reclaimed: Long)

internal class RemoteVault(private val store: VaultStore, private val cache: File, private val guard: () -> Unit = {}) {
  suspend fun exchange(repo: FileNotebookRepository, known: VaultAnchor?, writer: String, allowCreate: Boolean,
    cachedTag: String? = null): Exchange {
    for (attempt in 1..3) {
      try { return once(repo,known,writer,allowCreate,cachedTag) }
      catch (_: ChangedVault) { if (attempt == 3) throw VaultProblem(CHANGED) }
    }
    error("retry")
  }

  private suspend fun once(repo: FileNotebookRepository, known: VaultAnchor?, writer: String,
    allowCreate: Boolean, cachedTag: String?): Exchange {
    guard()
    val expected = store.head()
    vaultCheck(expected != null || (known == null && allowCreate),"同期先が見つかりません。自動で作り直さず、端末のノートを保持しました")
    val work = File.createTempFile("remote-", ".tmp",cache.parentFile)
    val packed = File(work.path+".pack")
    var finalTag = expected
    var saved = 0L
    var finalRevision: VaultRevision? = null
    try {
      if (expected != null) {
        if (expected == cachedTag && cache.isFile && known != null && cache.revision69().anchor() == known) {
          cache.inputStream().use { input -> work.outputStream().use { transferVault(input,it,cache.length(),guard) } }
        } else store.fetch(expected,work)
        if (known != null && cache.isFile) {
          val incoming = work.revision69()
          if (incoming.anchor() != known) RandomAccessFile(cache,"r").use { raf ->
            val old = VaultFile(raf.channel)
            var cursor = old.revision()
            if (cursor.anchor() == known) vaultCheck(incoming.head.generation !in cursor.head.lineage,
              "同期先が旧版に戻っています。端末内の変更は保持しています")
            if (cursor.anchor() == known) repeat(16) {
              vaultCheck(cursor.head.generation != incoming.head.generation,
                "古い世代が返されました。新しい端末データを保持しました")
              if (cursor.head.previous == 0L) return@use
              cursor = old.revision(cursor.head.previous)
            }
          }
        }
      }
      guard()
      val receipt = RandomAccessFile(work,"rw").use { raf ->
        val local = VaultFile(raf.channel,raf.channel,guard)
        val engine = VaultEngine(repo,local,guard)
        engine.writer = writer
        engine.networkBase = cache
        engine.confirm = { revision, upload ->
          var candidate = work
          var result = revision
          if (upload) {
            val smaller = packVault(local,revision,packed,guard)
            if (smaller != null && smaller.end < revision.end) {
              candidate = packed
              result = smaller
              saved = revision.end - smaller.end
            }
            guard()
            finalTag = store.replace(expected,candidate)
          }
          guard()
          if (store.head() != finalTag) throw ChangedVault()
          finalRevision = result
        }
        engine.sync(known,expected == null)
      }
      val committed = checkNotNull(finalRevision)
      (if (saved > 0) packed else work).installAt(cache)
      return Exchange(receipt.copy(anchor = committed.anchor()),checkNotNull(finalTag),saved)
    } finally { work.delete(); packed.delete() }
  }
}

// The Wi-Fi host and incoming peer both use this same atomic compare-and-swap.
internal class HostVault(val file: File, private val onChange: () -> Unit = {}) : VaultStore {
  private val gate = file.absolutePath.intern()
  override fun head(): String? = synchronized(gate) { if (file.exists()) file.revision69().hash else null }
  override fun fetch(tag: String, destination: File) {
    val stream = synchronized(gate) {
      if (head() != tag) throw ChangedVault()
      file.inputStream()
    }
    stream.use { destination.checkedDownload(it,it.channel.size()) }
  }
  override fun replace(expected: String?, source: File): String {
    val part = File(file.parentFile,"peer-"+UUID.randomUUID().toString()+".incoming")
    try {
      source.inputStream().use { part.checkedDownload(it,source.length()) }
      return commit(expected,part)
    } finally { part.delete() }
  }
  fun commit(expected: String?, part: File): String = synchronized(gate) {
    if (head() != expected) throw ChangedVault()
    val next = part.revision69()
    if (expected != null) vaultCheck(next.head.library == file.revision69().head.library)
    part.installAt(file)
    onChange()
    next.hash
  }
}
