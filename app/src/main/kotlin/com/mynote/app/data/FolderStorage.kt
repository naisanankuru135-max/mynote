package com.mynote.app.data

import java.io.*
import java.security.DigestInputStream
import java.security.MessageDigest
import java.util.UUID
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream

internal interface StorageTree : SyncTree {
  fun size(name: String): Long?
  fun removeOriginal(name: String)
}

internal data class StorageUsage(val count: Int = 0, val bytes: Long = 0, val unknown: Boolean = false,
  val groups: Int = 0, val pending: Int = 0, val reclaimed: Long = 0, val removed: Int = 0,
  val message: String = "")

internal const val HOLD_MS = 7L*24*60*60*1000
private const val MAX_PACK = 192L*1024*1024
private const val WAIT = "整理用データの反映待ちです。元の版を残して再試行します"
private val sealPattern = Regex("mn695-([0-9a-f]{32})-([0-9a-f]{64})-([0-9a-f]{64})-([0-9a-f]{24})\\.seal")
private val dataPattern = Regex("mn695-[0-9a-f]{32}\\.pack")
private val ackPattern = Regex("mn695-([0-9a-f]{64})-([0-9a-f]{24})\\.seen")
private fun fingerprint(text: String) = digest(text.toByteArray()).vaultHex()
private fun parseEntry(name: String): Commit {
  val (id,parent,other,hash) = (commitName.matchEntire(name) ?: throw VaultProblem(WAIT)).destructured
  return Commit(id,parent,other,hash)
}

private data class Pack(val id: String, val hash: String, val index: String, val author: String) {
  val file get() = "mn695-$id.pack"
  val seal get() = "mn695-$id-$hash-$index-$author.seal"
  val key get() = fingerprint(seal)
  fun ack(peer: String) = "mn695-$key-$peer.seen"
}

// Physical storage is a lossless overlay on the 6.9.4 commit graph. No generation
// or ancestor is renumbered, even when an offline writer branches years later.
internal class FolderStorage(
  private val raw: StorageTree, private val directory: File, device: String,
  private val guard: () -> Unit = {},
  private val now: () -> Long = System::currentTimeMillis,
) : SyncTree, Closeable {
  private val owner = fingerprint(device).take(24)
  private val session by lazy { File(directory,"open-"+UUID.randomUUID()).apply { mkdirs() } }
  private val files = mutableSetOf<String>()
  private val members = linkedMapOf<Pack,List<Commit>>()
  private val packed = mutableMapOf<String,Pack>()
  private val opened = mutableMapOf<Pack,File>()
  private var logical: Set<String>? = null
  private var listed = false

  // Provider notifications are hints. Always ask for current physical names, but
  // reuse the successful expanded listing while the immutable names are unchanged.
  fun physicalListing(): Set<String> {
    if (!listed) {
      files.addAll(raw.names())
      listed = true
    }
    return files
  }

  override fun close() { if (opened.isNotEmpty()) session.deleteRecursively() }

  private fun indexFile(pack: Pack) = File(directory,pack.index+".list")
  private fun index(entries: List<Commit>) = entries.joinToString("\n") { it.marker }

  private fun cached(pack: Pack): List<Commit> {
    val f = indexFile(pack)
    if (f.isFile && f.length() in 1..30000) {
      val text = f.readText()
      if (fingerprint(text) == pack.index) return text.lines().map(::parseEntry)
    }
    return verify(pack)
  }

  private fun transfer(input: InputStream, dest: OutputStream?, entry: Commit, length: Long) {
    val hash = entry.verifier()
    DigestInputStream(input,hash).let { src ->
      transferVault(src,dest ?: discard,length,guard)
    }
    vaultCheck(hash.digest().vaultHex() == entry.hash,WAIT)
  }

  // Validate the compressed bytes, every original payload, and the complete list
  // independently. Only use a private index cache to avoid reopening old packs.
  private fun verify(pack: Pack): List<Commit> {
    guard()
    val target = File(session,pack.key).apply { mkdirs() }
    val result = mutableListOf<Commit>()
    val md = MessageDigest.getInstance("SHA-256")
    try {
      DigestInputStream(raw.read(pack.file),md).use { source ->
        val stream = DataInputStream(GZIPInputStream(source,65536))
        try {
          val count = stream.readInt()
          vaultCheck(count in 2..128,WAIT)
          var total = 0L
          repeat(count) {
            guard()
            val entry = parseEntry(stream.readUTF())
            val len = stream.readLong()
            vaultCheck(len in 44..(MAX_PACK-total) && len < target.usableSpace-4*1024*1024,WAIT)
            total += len
            File(target,entry.part).outputStream().use { transfer(stream,it,entry,len) }
            result.add(entry)
          }
          vaultCheck(stream.read() == -1 && source.read() == -1,WAIT)
        } finally { stream.close() }
      }
      vaultCheck(md.digest().vaultHex() == pack.hash && fingerprint(index(result)) == pack.index &&
        result.distinctBy { it.id }.size == result.size,WAIT)
      opened[pack] = target
      runCatching { indexFile(pack).writeText(index(result)) }
      return result
    } catch (error: Throwable) {
      target.deleteRecursively()
      if (opened.isEmpty()) session.delete()
      throw error
    }
  }

  override fun names(): Set<String> {
    logical?.let { return it }
    physicalListing()
    val all = linkedSetOf<String>()
    for (name in files) {
      guard()
      if (dataPattern.matches(name) || ackPattern.matches(name)) continue
      val seal = sealPattern.matchEntire(name)
      if (seal == null) {
        all.add(name)
        continue
      }
      val (id,hash,index,author) = seal.destructured
      val pack = Pack(id,hash,index,author)
      vaultCheck(pack.file in files,WAIT)
      val entries = cached(pack)
      members[pack] = entries
      for (e in entries) {
        packed[e.part] = pack
        all.add(e.marker)
        all.add(e.part)
      }
    }
    logical = all
    return all
  }

  override fun read(name: String): InputStream {
    val pack = packed[name] ?: return raw.read(name)
    if (pack !in opened) verify(pack)
    return File(opened.getValue(pack),name).inputStream()
  }

  override fun create(name: String,write: (OutputStream) -> Unit) {
    vaultCheck(name !in files && name !in packed)
    raw.create(name,write)
    files += name
  }

  private fun checkSmall(name: String, expected: String) {
    raw.read(name).use {
      val b = ByteArray(expected.length)
      DataInputStream(it).readFully(b)
      vaultCheck(it.read() == -1 && b.contentEquals(expected.toByteArray()),WAIT)
    }
  }

  private fun small(name: String, value: String) {
    create(name) { it.write(value.toByteArray()) }
    checkSmall(name,value)
  }

  private fun makePack(entries: List<Commit>): Pack {
    val id = UUID.randomUUID().toString().replace("-","")
    val sha = MessageDigest.getInstance("SHA-256")
    create("mn695-$id.pack") { out ->
      val nonClosing = object : FilterOutputStream(out) {
        override fun close() = flush()
        override fun write(data: ByteArray, off: Int, len: Int) = out.write(data,off,len)
      }
      DataOutputStream(GZIPOutputStream(java.security.DigestOutputStream(nonClosing,sha),65536)).use { zip ->
        zip.writeInt(entries.size)
        for (e in entries) {
          guard()
          checkSmall(e.marker,e.id)
          val len = checkNotNull(raw.size(e.part))
          zip.writeUTF(e.marker)
          zip.writeLong(len)
          raw.read(e.part).use { transfer(it,zip,e,len); vaultCheck(it.read() == -1,WAIT) }
        }
      }
    }
    val pack = Pack(id,sha.digest().vaultHex(),fingerprint(index(entries)),owner)
    vaultCheck(verify(pack) == entries,WAIT)
    small(pack.seal,pack.key)
    members[pack] = entries
    entries.forEach { packed[it.part] = pack }
    return pack
  }

  private fun remains(entries: List<Commit>) = entries.any { it.part in files || it.marker in files }

  // Called after the repository transaction. Cleanup requires a second installation
  // to decode and acknowledge the exact pack, plus a local seven-day hold.
  fun maintain(cold: List<Commit>, manual: Boolean, firstSeen: (String,Long) -> Long): StorageUsage {
    val time = now()
    var removed = 0
    var reclaimed = 0L
    var message = ""
    var worked = false
    for ((pack,entries) in members) {
      if (!remains(entries)) continue
      val since = firstSeen(pack.key,time)
      val ack = files.firstOrNull { name ->
        val m = ackPattern.matchEntire(name)
        m != null && m.groupValues[1] == pack.key && m.groupValues[2] != pack.author
      }
      if (pack.author != owner && ack == null) {
        checkSmall(pack.seal,pack.key)
        if (pack !in opened) verify(pack)
        small(pack.ack(owner),pack.key)
        worked = true
        message = "別端末がまとめた履歴を確認しました"
        break
      }
      if (ack == null || time-since < HOLD_MS || pack.author != owner) continue
      guard()
      checkSmall(ack,pack.key)
      checkSmall(pack.seal,pack.key)
      verify(pack)
      // Read all originals before deleting any. Interrupted removal is idempotent.
      for (e in entries) {
        if (e.marker in files) checkSmall(e.marker,e.id)
        if (e.part in files) raw.read(e.part).use {
          transfer(it,null,e,File(opened.getValue(pack),e.part).length())
          vaultCheck(it.read() == -1,WAIT)
        }
      }
      vaultCheck(raw.names() == files,WAIT)
      var deleted = 0L
      for (e in entries) for (name in listOf(e.marker,e.part)) if (name in files) {
        guard()
        deleted += raw.size(name) ?: 0L
        raw.removeOriginal(name)
        files.remove(name)
        removed++
      }
      reclaimed = (deleted - (raw.size(pack.file) ?: deleted) - 128L).coerceAtLeast(0L)
      worked = true
      message = "確認済みの元ファイルを ${removed} 件整理しました"
      break
    }
    if (!worked) {
      var bytes = 0L
      val candidates = cold.asSequence().filter { e ->
        // Archived entries exist in the logical graph even after the provider
        // has removed the original. Never query metadata for a virtual file.
        if (e.part in packed || e.part !in files || e.marker !in files) return@filter false
        val n = raw.size(e.part)
        if (n == null || n !in 44..(MAX_PACK-bytes)) false
        else { bytes += n; true }
      }.take(128).toList()
      if (candidates.size >= (if (manual) 2 else 32)) {
        val pack = makePack(candidates)
        firstSeen(pack.key,time)
        message = "${candidates.size} 世代を統合しました。元のファイルは確認待ちです"
      }
    }
    val waiting = members.values.count(::remains)
    if (message.isEmpty() && manual) message = if (waiting > 0) "別端末の確認または保留期間の終了を待っています"
      else "整理できる古い世代はありません"
    return usage().copy(pending = waiting,reclaimed = reclaimed,removed = removed,message = message)
  }

  fun usage() = StorageUsage(files.size,files.sumOf { raw.size(it) ?: 0L },files.any { raw.size(it) == null },
    members.size,members.values.count(::remains))

  private companion object {
    val discard = object : OutputStream() {
      override fun write(b: Int) {}
      override fun write(b: ByteArray,off: Int,len: Int) {}
    }
  }
}
