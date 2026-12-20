package com.mynote.app.data

import java.io.File
import java.io.RandomAccessFile
import java.util.UUID

// Reuse the 6.9 index's extension list. A receipt must refer to an exact, unique write,
// not a clock, file length, or a matching device name. Older clients may drop these records.
internal object FileMail {
  private const val WRITE = "mail1/write/"
  private const val READ = "mail1/read/"
  private const val ACK = "mail1/ack/"
  private fun writes(head: VaultHead) = head.lineage.filter { it.startsWith(WRITE) }
  private fun token(row: String) = row.removePrefix(WRITE).substringBefore('/')
  private fun writer(row: String) = row.substringAfterLast('/')
  fun ackOnly(head: VaultHead) = head.generation.startsWith(ACK)

  fun stamp(current: VaultHead?, next: VaultHead, device: String): VaultHead {
    val old = current?.lineage.orEmpty()
    val rows = old.filter { it.startsWith(WRITE) && writer(it) != device }
    vaultCheck(rows.size < 64,"同期端末数の上限です。新しい同期ファイルを使用してください")
    val live = rows.map { token(it) }.toSet()
    val confirmations = old.filter { it.startsWith(READ) && it.removePrefix(READ).substringBefore('/') in live }
    return next.copy(lineage = rows + confirmations + (WRITE + UUID.randomUUID() + "/" + device))
  }

  fun acknowledge(head: VaultHead, device: String): VaultHead? {
    val missing = writes(head).filter { writer(it) != device }.map { READ + token(it) + "/" + device }
      .filterNot { it in head.lineage }
    if (missing.isEmpty()) return null
    vaultCheck(head.lineage.size + missing.size <= 4160)
    return head.copy(generation = ACK + UUID.randomUUID(),lineage = head.lineage + missing)
  }

  // null = no tracked write from this device. Empty = written but not acknowledged.
  fun readers(head: VaultHead, device: String): List<String>? {
    val mine = writes(head).singleOrNull { writer(it) == device } ?: return null
    val prefix = READ + token(mine) + "/"
    return head.lineage.filter { it.startsWith(prefix) }.map { writer(it).take(40) }.filter { it != device }.distinct()
  }
}

internal class FileMailbox(private val repo: FileNotebookRepository, private val remote: VaultFile,
  private val cache: File, private val device: String, private val guard: () -> Unit = {}) {
  companion object {
    fun retained(cache: File) = File(cache.parentFile,cache.name+".retained")
    fun protectedCopies(cache: File) = retained(cache).listFiles().orEmpty().filter {
      it.name.matches(Regex("[a-f0-9]{64}\\.mynote"))
    }.sortedByDescending { it.lastModified() }

    // A later retry can append to the live cache. Keep an independent snapshot.
    fun protect(cache: File, device: String, guard: () -> Unit = {}) {
      if (!cache.isFile || cache.length() == 0L) return
      val old = cache.revision69()
      if (FileMail.readers(old.head,device)?.isEmpty() != true) return
      val dir = retained(cache).apply { mkdirs() }
      val target = File(dir,old.hash+".mynote")
      if (target.exists()) { vaultCheck(target.revision69().anchor() == old.anchor()); return }
      val temp = File(dir,"saving.tmp")
      try {
        cache.inputStream().use { temp.checkedDownload(it,cache.length(),guard) }
        vaultCheck(temp.revision69().anchor() == old.anchor())
        temp.installAt(target)
      } finally { temp.delete() }
    }
  }

  private fun previous(remoteHead: VaultRevision, known: VaultAnchor?, allowReplay: Boolean): VaultAnchor? {
    if (!cache.isFile || cache.length() == 0L) return known
    return RandomAccessFile(cache,"r").use { saved ->
      val old = VaultFile(saved.channel,saved.channel,guard)
      val latest = old.revision()
      vaultCheck(remoteHead.head.library == latest.head.library,"別のファイルです。端末内の変更を保護しました")
      if (remoteHead.end >= latest.end && matches(remote,latest)) return@use known
      val pending = FileMail.readers(latest.head,device)?.isEmpty() == true
      val rollback = remoteHead.end < latest.end && matches(old,remoteHead)
      if (rollback) {
        vaultCheck(allowReplay && pending && known == latest.anchor(),
          "保存先が古い版を表示中です。更新を要求して再確認します")
      }
      protect(cache,device,guard)
      if (known == null) return@use null
      // Only use a common revision which was actually installed by this client.
      // A prepared but uninstalled suffix cannot be a merge base.
      if (known.end > latest.end) return@use null
      var cursor = try { old.revision(known.end) } catch (_: VaultProblem) { return@use null }
      if (cursor.hash != known.hash) return@use null
      repeat(512) {
        guard()
        if (cursor.end <= remoteHead.end && matches(remote,cursor)) return@use cursor.anchor()
        if (cursor.head.previous == 0L) return@use null
        cursor = old.revision(cursor.head.previous)
      }
      null
    }
  }

  private fun matches(file: VaultFile, rev: VaultRevision): Boolean = try {
    file.revision(rev.end).anchor() == rev.anchor()
  } catch (_: VaultProblem) { false }

  suspend fun sync(known: VaultAnchor?, create: Boolean, allowReplay: Boolean = false,
    prepared: (VaultAnchor) -> Unit = {}): VaultReceipt {
    val current = if (create) null else remote.revision()
    if (known != null) vaultCheck(current?.head?.library == known.library,"別の同期ファイルに置き換わっています")
    val common = current?.let { previous(it,known,allowReplay) }
    guard()
    remote.unchanged(current)
    val result = VaultEngine(repo,remote,guard).also {
      it.writer = device
      it.trackDelivery = true
    }.sync(common,create,cache,prepared)
    // Never acknowledge before the repository transaction has committed.
    guard()
    val installed = remote.revision()
    vaultCheck(installed.anchor() == result.anchor)
    val next = FileMail.acknowledge(installed.head,device) ?: return result
    return RandomAccessFile(cache,"rw").use { local ->
      val shadow = VaultFile(local.channel,local.channel,guard)
      shadow.unchanged(installed)
      val ack = try {
        shadow.append(installed,next.copy(previous = installed.end),emptyMap()).also { prepared(it.anchor()) }
      } catch (failure: Throwable) {
        local.setLength(installed.end)
        throw failure
      }
      remote.publish(installed,shadow,ack)
      result.copy(anchor = ack.anchor())
    }
  }
}
