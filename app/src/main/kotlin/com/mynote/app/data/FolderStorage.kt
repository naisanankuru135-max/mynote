@file:OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
package com.mynote.app.data

import kotlinx.serialization.json.decodeFromStream
import kotlinx.serialization.json.encodeToStream

import java.io.*
import kotlinx.serialization.encodeToString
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
  val message: String = "", val detail: UsageDetail? = null, val indexes: Long = 0,
  val versions: Int = 0, val waitingBytes: Long = 0,
  val notice:String="", val estimate:Long=0, val available:Long=0, val ledgerBytes:Long=0)

internal const val HOLD_MS = 7L*24*60*60*1000
private const val MAX_PACK = 192L*1024*1024
private const val WAIT = "整理用データの反映待ちです。元の版を残して再試行します"
private val sealPattern = Regex("mn695-([0-9a-f]{32})-([0-9a-f]{64})-([0-9a-f]{64})-([0-9a-f]{24})\\.seal")
private val dataPattern = Regex("mn695-[0-9a-f]{32}\\.pack")
private val ackPattern = Regex("mn695-([0-9a-f]{64})-([0-9a-f]{24})\\.seen")
internal fun maintenanceName(name: String) = commitName.matches(name) ||
  Regex("mn694-[a-f0-9]{32}\\.part").matches(name) || sealPattern.matches(name) ||
  dataPattern.matches(name) || ackPattern.matches(name) || cutName.matches(name) ||
  cutData.matches(name) || cutAck.matches(name)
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

// Pack files preserve an entire subgraph. A checkpoint replaces that graph
// with a self-contained root and retains the old IDs for returning clients.
internal class FolderStorage(
  private val raw: StorageTree, private val directory: File, device: String,
  private val guard: () -> Unit = {},
  private val now: () -> Long = System::currentTimeMillis,
) : SyncTree, Closeable {
  private var source: SnapshotSource? = null
  private val cuts = linkedMapOf<String,Checkpoint>()
  private val hidden = mutableSetOf<String>()
  private var branched = false
  private var largest=0L
  private var pauseReason=""

  fun completed(file: File, graph: List<Commit>, tip: String, anchor: VaultAnchor) {
    source = SnapshotSource(file,graph,tip,anchor)
  }
  fun retired(tag: String) = cuts.values.any { tag in it.retired }

  private fun loadCut(marker: String, fresh: Boolean = false): Checkpoint {
    val (id,key) = cutName.matchEntire(marker)!!.destructured
    val name = "mn696-$id.map"
    vaultCheck(name in files,WAIT)
    val local = File(directory,"$key.map")
    val cached = if (!fresh && local.isFile && local.length() in 1..INDEX_LIMIT)
      runCatching { local.readBytes() }.getOrNull()?.takeIf { digest(it).vaultHex() == key }
    else null
    val bytes = cached ?: raw.read(name).use { input ->
      val out = ByteArrayOutputStream()
      val buffer = ByteArray(32768)
      while (true) {
        guard()
        val n = input.read(buffer)
        if (n < 0) break
        vaultCheck(n>0,WAIT)
        vaultCheck(out.size()+n <= INDEX_LIMIT,indexNotice(INDEX_LIMIT+1))
        out.write(buffer,0,n)
      }
      out.toByteArray().also {
        vaultCheck(digest(it).vaultHex() == key,WAIT)
        runCatching { directory.mkdirs(); local.writeBytes(it) }
      }
    }
    largest=maxOf(largest,bytes.size.toLong())
    val cut = vaultJson.decodeFromStream<Checkpoint>(bytes.inputStream())
    vaultCheck(cut.time > 0 && cut.id == id && cut.data in files && commitName.matches(cut.root.marker) &&
      cut.originals.none { it == name || it == marker || it == cut.data } &&
      cut.originals.all(::maintenanceName) && id !in cut.retired,WAIT)
    return cut.copy(retired=RetiredIds.verified(cut.retired,directory))
  }

  private fun expandCuts(all: MutableSet<String>) {
    val markers = files.filter(cutName::matches)
    // A retired marker is removed first, before its map or payload. A lagging
    // provider that shows only half a generation must retry, never infer deletion.
    val found = markers.associateWith { loadCut(it) }
    for (item in found.values) hidden.addAll(item.originals)
    for ((marker,cut) in found) if (marker !in hidden) {
      cuts[marker] = cut
      all.add(cut.root.marker)
      all.add(cut.root.part)
    }
    vaultCheck(found.isEmpty() || cuts.isNotEmpty(),WAIT)
    // A delayed upload may still be based on the previous graph. If available,
    // include both roots in the conservative merge; otherwise heads() fails closed.
    fun retiredParent(id:String)=id!="0" && retired(id)
    if (cuts.isNotEmpty() && files.any { name ->
        val m = commitName.matchEntire(name)
        name !in hidden && m != null && (retiredParent(m.groupValues[2]) || retiredParent(m.groupValues[3]))
      }) {
      branched = true
      hidden.clear()
      for ((marker,cut) in found) {
        cuts[marker] = cut
        all.add(cut.root.marker)
        all.add(cut.root.part)
      }
    }
  }

  private fun verifyBase(cut: Checkpoint) {
    vaultCheck(checkpointHash(raw.read(cut.data),cut.root,guard) == cut.hash,WAIT)
  }

  private fun checkpoint(s: SnapshotSource, time: Long, firstSeen: (String,Long) -> Long): StorageUsage? {
    if (branched || cuts.size > 1) return usage().copy(message = "分岐した履歴を保護中です。自動削除を停止しました")
    for ((marker,cut) in cuts) {
      val remaining = cut.originals.filter { it in files }
      if (remaining.isEmpty()) continue
      val key = cutName.matchEntire(marker)!!.groupValues[2]
      val ack = files.firstOrNull {
        val m = cutAck.matchEntire(it)
        m != null && m.groupValues[1] == key && m.groupValues[2] != cut.author
      }
      if (owner != cut.author && ack == null) {
        checkSmall(marker,key)
        verifyBase(cut)
        small("mn696-$key-$owner.read",key)
        return usage().copy(message = "新しい基準データを確認しました")
      }
      if (owner != cut.author) return null
      // Only a locally recorded publication can authorize pruning, even if
      // another writer supplies a plausible manifest with this device ID.
      val start = firstSeen(key,-1L)
      if (ack == null || start != cut.time || time-start < HOLD_MS) {
        pauseReason=when {
          ack==null -> "他端末の読み取り確認待ち。1台だけなら削除しません"
          start!=cut.time -> "作成端末の記録が一致しないため整理を停止しました"
          else -> "確認端末 "+ack.substringAfterLast('-').take(8)+"　最短整理日 "+java.text.DateFormat.getDateInstance().format(java.util.Date(start+HOLD_MS))
        }
        return null
      }
      checkSmall(ack,key)
      checkSmall(marker,key)
      vaultCheck(loadCut(marker,true) == cut,WAIT)
      verifyBase(cut)
      vaultCheck(raw.names() == files,WAIT)
      var bytes = 0L
      var count = 0
      for (name in remaining.sortedBy { if (cutName.matches(it) || sealPattern.matches(it) || commitName.matches(it)) 0 else 1 }) {
        guard()
        bytes += raw.size(name) ?: 0L
        raw.removeOriginal(name)
        files.remove(name)
        count++
      }
      return usage().copy(removed = count,reclaimed = (bytes-(raw.size(cut.data) ?: bytes)-
        (raw.size(cut.map) ?: 0L)-128).coerceAtLeast(0),message = "古い履歴を整理しました")
    }
    if ((s.commits.size < 10 && cuts.values.none { time-it.time > 30*DAY696 }) || cuts.values.any { time-it.time < HOLD_MS } ||
      members.values.any(::remains)) return null
    val stamp = File(directory,"checked696")
    if (stamp.isFile && time-stamp.lastModified() in 0 until DAY696) return null
    directory.mkdirs()
    if(directory.usableSpace<s.file.length()+8L*1024*1024) {
      pauseReason="端末の空き容量が不足しています。容量を確保して再試行してください"
      return usage().copy(message=pauseReason)
    }
    val target = File.createTempFile("snapshot-",".tmp",directory)
    try {
      val n = s.rebuild(target,time,guard)
      if (n == 0) {
        stamp.writeText("checked")
        stamp.setLastModified(time)
        return null
      }
      val originals = linkedSetOf<String>()
      for (entry in s.commits) {
        if (entry.marker in files) originals.add(entry.marker)
        if (entry.part in files) originals.add(entry.part)
      }
      val live = s.commits.toHashSet()
      for ((pack,entries) in members) {
        vaultCheck(entries.all { it in live },WAIT)
        originals.add(pack.file)
        originals.add(pack.seal)
        originals.addAll(files.filter { it.startsWith("mn695-"+pack.key+"-") && ackPattern.matches(it) })
      }
      for ((marker,old) in cuts) {
        originals.addAll(listOf(marker,old.map,old.data))
        val key = cutName.matchEntire(marker)!!.groupValues[2]
        originals.addAll(files.filter { it.startsWith("mn696-$key-") && cutAck.matches(it) })
      }
      vaultCheck(originals.all(::maintenanceName),WAIT)
      if (files.any { it !in originals && !cutData.matches(it) && !it.endsWith(".part") && !dataPattern.matches(it) } || raw.names() != files) return null
      val id = UUID.randomUUID().toString().replace("-","")
      val hash = checkpointHash(target.inputStream(),Commit(id,"0","0",""),guard)
      // A new cut is built only with zero or one visible base. Keep the same
      // canonical order for both the emitted JSON and the read-back check.
      val previous=cuts.values.singleOrNull()?.retired.orEmpty()
      val extra=s.commits.map { it.id }.distinct().filterNot { it in previous }
      val cut = Checkpoint(id,owner,hash,RetiredIds.verified(previous+extra),
        originals.toList(),time,n)
      val bytes=try {
        BoundedIndex().also {vaultJson.encodeToStream(cut,it)}.bytes()
      } catch (_:IndexOverflow) {
        pauseReason=indexNotice(INDEX_LIMIT+1)
        return usage().copy(message=pauseReason)
      }
      val key = digest(bytes).vaultHex()
      val marker = "mn696-$id-$key.cut"
      create(cut.data) { out -> target.inputStream().use { transferVault(it,out,target.length(),guard) } }
      verifyBase(cut)
      create(cut.map) { it.write(bytes) }
      vaultCheck(loadCut(marker,true) == cut && raw.names() == files,WAIT)
      firstSeen(key,time)
      small(marker,key)
      cuts[marker] = cut
      return usage().copy(message = "復元用に "+n+" 世代を残して再構成しました。別端末の確認待ちです")
    } finally { target.delete() }
  }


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
    expandCuts(all)
    for (name in files) {
      if (name in hidden || cutName.matches(name) || cutData.matches(name) || cutAck.matches(name)) continue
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
    cuts.values.firstOrNull { it.root.part == name }?.let { return raw.read(it.data) }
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
    source?.let { checkpoint(it,time,firstSeen)?.let { stats -> return stats } }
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
      if (ack == null || time-since < HOLD_MS || pack.author != owner) {
        if(pauseReason.isBlank()) pauseReason=when {
          ack==null -> "未確認の履歴があります。他の端末で同期してください"
          pack.author!=owner -> "作成端末で次回の整理を待っています"
          else -> "確認端末 "+ack.substringAfterLast('-').take(8)+"　最短整理日 "+java.text.DateFormat.getDateInstance().format(java.util.Date(since+HOLD_MS))
        }
        continue
      }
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
    val waiting = members.values.count(::remains)+cuts.values.count { c -> c.originals.any { it in files } }
    if (message.isEmpty() && manual) message = if (waiting > 0) "別端末の確認または保留期間の終了を待っています"
      else "整理できる古い世代はありません"
    return usage().copy(reclaimed = reclaimed,removed = removed,message = message)
  }

  fun usage(): StorageUsage {
    val pending = cuts.values.filter { c -> c.originals.any { it in files } }
    val waiting = pending.flatMap { it.originals }.filter { it in files }.distinct().sumOf { raw.size(it) ?: 0L }
    return StorageUsage(files.size,files.sumOf { raw.size(it) ?: 0L },files.any { raw.size(it) == null },
      members.size,members.values.count(::remains)+pending.size,
      detail = source?.file?.usageDetail(), indexes = trimIndexes(directory),
      versions = cuts.values.maxOfOrNull { it.versions } ?: 0, waitingBytes = waiting,
      ledgerBytes=largest, available=directory.usableSpace, estimate=(source?.file?.length() ?: 0L)+8L*1024*1024,
      notice=listOf(if(branched || cuts.size>1) "複数の基準を保護中。各端末で履歴付きコピーを作成してから再接続してください" else pauseReason,
        indexNotice(largest)).filter {it.isNotEmpty()}.joinToString("\n"))
  }

  private companion object {
    val discard = object : OutputStream() {
      override fun write(b: Int) {}
      override fun write(b: ByteArray,off: Int,len: Int) {}
    }
  }
}
