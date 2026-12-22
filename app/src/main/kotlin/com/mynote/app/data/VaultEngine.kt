package com.mynote.app.data

import java.io.File
import java.io.IOException
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString

@Serializable internal data class VaultAnchor(val library: String, val end: Long, val hash: String, val generation: String = "")
internal fun VaultRevision.anchor() = VaultAnchor(head.library,end,hash,head.generation)
internal data class VaultReceipt(val anchor: VaultAnchor, val sent: Long, val received: Int, val conflicts: Int)

internal class VaultEngine(
  private val repository: FileNotebookRepository,
  private val file: VaultFile,
  private val checkActive: () -> Unit = {},
) {
  // An older provider cache, or a competing writer that lost the version race, cannot be
  // treated as a common ancestor. Fall back to keeping both revisions rather than last-write-wins.
  private fun ancestor(head: VaultRevision, known: VaultAnchor?): VaultRevision? {
    if (known == null) return null
    vaultCheck(head.head.library == known.library,"別の同期ファイルに置き換わっています。選び直してください")
    if (head.end >= known.end) {
      val old = if (head.end == known.end) head else try { file.revision(known.end) } catch (_: VaultProblem) { null }
      if (old?.hash == known.hash) return old
    }
    // Compaction changes offsets and hashes but keeps generation IDs.
    if (known.generation.isEmpty()) return null
    var cursor = head
    repeat(16) {
      if (cursor.head.generation == known.generation) return cursor
      if (cursor.head.previous == 0L) return null
      cursor = file.revision(cursor.head.previous)
    }
    return null
  }

  // Network transports must confirm their conditional write before installing any local changes.
  var networkBase: File? = null
  // Folder sync can prove ancestry via a second parent outside the primary byte stream.
  var mergedBase: Boolean = false
  var reuseHistory: Boolean = false
  var trackDelivery = false
  var writer: String = ""
  var confirm: (VaultRevision, Boolean) -> Unit = { _, _ -> }

  suspend fun sync(known: VaultAnchor?, create: Boolean = false, backup: File? = null, onPrepared: (VaultAnchor) -> Unit = {}): VaultReceipt = withContext(Dispatchers.IO) {
    checkActive()
    val current = if (create && known == null) {
      vaultCheck(file.size() == 0L,"空のファイルだけを初期化できます。既存のファイルを選んでください")
      null
    } else file.revision()
    if (current != null && known != null && current.end < known.end && backup?.isFile == true) {
      java.io.RandomAccessFile(backup,"r").use { saved ->
        val old = VaultFile(saved.channel)
        val stale = try {
          old.revision(known.end).hash == known.hash && old.revision(current.end).anchor() == current.anchor()
        } catch (_: VaultProblem) { false }
        vaultCheck(!stale,"保存先が古い版を表示中です。端末の版を保持して転送完了を待ちます")
      }
    }
    val common = current?.let { ancestor(it,known) }
    val shelf = repository.vaultShelf()
    if (backup != null && current != null) file.cacheTo(backup,current)
    val cachedBase = networkBase
    val draft = if (common == null && cachedBase?.isFile == true && known != null &&
      current != null && (mergedBase || known.generation in current.head.lineage)) {
      java.io.RandomAccessFile(cachedBase,"r").use {
        val old = VaultFile(it.channel,it.channel,checkActive)
        val verified = old.revision()
        vaultCheck(verified.anchor() == known)
        VaultPlanner(file,shelf,current,verified,checkActive,old,reuseHistory = reuseHistory).plan()
      }
    } else if (backup != null && current != null) {
      java.io.RandomAccessFile(backup,"r").use {
        VaultPlanner(VaultFile(it.channel,it.channel,checkActive),shelf,current,common,checkActive).plan()
      }
    } else VaultPlanner(file,shelf,current,common,checkActive,
      newFileVersion = if (trackDelivery) 2 else 1,reuseHistory = reuseHistory).plan()
    val tagged = if (writer.isEmpty() || !draft.upload) draft else draft.copy(
      next = draft.next.copy(generation = draft.next.generation + "~" + writer,
        lineage = if (networkBase == null || current == null) emptyList()
          else (listOf(current.head.generation) + current.head.lineage).take(256)))
    val plan = if (trackDelivery && tagged.upload) tagged.copy(
      next = FileMail.stamp(current?.head,tagged.next,writer)) else tagged
    checkActive()
    vaultCheck(repository.vaultEpoch == shelf.epoch,"編集中のため次回に同期します")
    file.unchanged(current)
    val result = when {
      !plan.upload -> checkNotNull(current)
      backup == null -> file.append(current,plan.next,plan.sources)
      else -> {
        if (current == null) vaultCheck(!backup.exists() || backup.length() == 0L,
          "端末内の復元用データを保護しました。過去の版を確認してください")
        java.io.RandomAccessFile(backup,"rw").use { raf ->
          val shadow = VaultFile(raf.channel,raf.channel,checkActive)
          val prepared = try {
            val revision = shadow.append(current,plan.next,plan.sources)
            checkActive()
            vaultCheck(repository.vaultEpoch == shelf.epoch,"端末の変更を検出しました。再試行します")
            onPrepared(revision.anchor())
            revision
          } catch (error: Throwable) {
            raf.setLength(current?.end ?: 0L)
            throw error
          }
          file.publish(current,shadow,prepared)
          prepared
        }
      }
    }
    checkActive()
    vaultCheck(repository.vaultEpoch == shelf.epoch,"編集中のため次回に同期します")
    confirm(result,plan.upload)
    if (backup != null) {
      java.io.RandomAccessFile(backup,"r").use { apply(shelf,plan,result,VaultFile(it.channel,it.channel,checkActive)) }
    } else apply(shelf,plan,result,file)
    VaultReceipt(result.anchor(),result.end-(current?.end ?: 0L),plan.changed.size,plan.conflicts)
  }

  // Restore as independent notebooks. Never rewind the shared file or replace current work.
  suspend fun restore(revision: VaultRevision,only:String?=null): Int = withContext(Dispatchers.IO) {
    val shelf = repository.vaultShelf()
    val stage = File(shelf.directory.parentFile,"restore-" + UUID.randomUUID())
    val incoming = mutableListOf<NotebookMeta>()
    try {
      require(only==null || only in revision.head.books)
      for ((id,files) in revision.head.books) {
        if(only!=null && id!=only) continue
        val original = file.document(id,files)
        val meta = original.meta.copy(id = UUID.randomUUID().toString(),title = "復元・" + original.meta.title,
          driveSyncedAtMs = 0, updatedAtMs = System.currentTimeMillis(),folderId = null,
          isLocked = original.meta.isLocked || original.meta.folderId != null &&
            revision.head.folders.any { it.isLocked })
        val dest = File(stage,meta.id)
        extract(dest,files)
        RecoveryAssets.read(dest,original).verify(dest)
        File(dest,"meta.json").writeText(vaultJson.encodeToString(original.copy(meta = meta)))
        incoming += meta
      }
      val plan = VaultPlan(VaultHead(folders = shelf.folders,deleted = shelf.deleted),emptyMap(),
        incoming.map { it.id }.toSet(), emptySet(),0,false)
      repository.applyVault(shelf,plan,stage,incoming,checkActive)
      incoming.size
    } finally { stage.deleteRecursively() }
  }

  private suspend fun apply(shelf: LocalShelf, plan: VaultPlan, result: VaultRevision, local: VaultFile) {
    val stage = File(shelf.directory.parentFile,"vault-" + UUID.randomUUID())
    try {
      val incoming = plan.changed.map { id ->
        val files = plan.next.books.getValue(id)
        val doc = local.document(id,files)
        extract(File(stage,id),files,local,if (reuseHistory) File(shelf.directory,id) else null)
        doc.meta
      }
      file.unchanged(result)
      repository.applyVault(shelf,plan,stage,incoming,checkActive)
    } finally { stage.deleteRecursively() }
  }

  // The transaction swaps the entire directory. Stage unchanged files of the same
  // notebook by link, never sharing writable files between independent books.
  private fun reuse(existing: File, output: File, block: VaultBlock): Boolean {
    if (!existing.isFile || existing.length() != block.size || existing.canonicalFile != existing.absoluteFile) return false
    try {
      java.nio.file.Files.createLink(output.toPath(),existing.toPath())
    } catch (_: IOException) { return false }
      catch (_: UnsupportedOperationException) { return false }
      catch (_: SecurityException) { return false }
    val md = java.security.MessageDigest.getInstance("SHA-256")
    output.inputStream().use { input ->
      val buf = ByteArray(65536)
      while (true) {
        checkActive()
        val n = input.read(buf)
        if (n < 0) break
        md.update(buf,0,n)
      }
    }
    if (md.digest().vaultHex() == block.hash) return true
    // Never open a mismatching hard link for writing.
    vaultCheck(output.delete())
    return false
  }

  private fun extract(dir: File, files: Map<String,VaultBlock>, source: VaultFile = file, existing: File? = null) {
    for ((path,block) in files) {
      checkActive()
      val output = File(dir,path)
      vaultCheck(output.canonicalFile.toPath().startsWith(dir.canonicalFile.toPath()) && !output.exists())
      output.parentFile?.mkdirs()
      if (existing != null && path != "meta.json" && reuse(File(existing,path),output,block)) continue
      vaultCheck(output.createNewFile())
      output.outputStream().use { source.copy(block,it) }
    }
  }
}

internal suspend fun verifyTransfer(work:File,version:VaultRevision,guard:()->Unit={}) {
  val staging=File(work.parentFile,"handover-"+UUID.randomUUID())
  check(staging.mkdir())
  try {
    val temp=FileNotebookRepository(staging)
    java.io.RandomAccessFile(work,"r").use { input ->
      val vault=VaultFile(input.channel,input.channel,guard)
      val current=vault.revision()
      vaultCheck(current.anchor()==version.anchor())
      val restored=VaultEngine(temp,vault,guard).restore(current)
      vaultCheck(restored==current.head.books.size)
    }
  } finally { staging.deleteRecursively() }
}
