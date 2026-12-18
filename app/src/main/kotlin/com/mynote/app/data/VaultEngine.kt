package com.mynote.app.data

import java.io.File
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString

@Serializable internal data class VaultAnchor(val library: String, val end: Long, val hash: String)
internal fun VaultRevision.anchor() = VaultAnchor(head.library,end,hash)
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
    if (head.end < known.end) return null
    val previous = if (head.end == known.end) head else try { file.revision(known.end) } catch (_: VaultProblem) { null }
    return previous?.takeIf { it.anchor() == known }
  }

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
          old.revision(known.end).anchor() == known && old.revision(current.end).anchor() == current.anchor()
        } catch (_: VaultProblem) { false }
        vaultCheck(!stale,"保存先が古い版を表示中です。端末の版を保持して転送完了を待ちます")
      }
    }
    val common = current?.let { ancestor(it,known) }
    val shelf = repository.vaultShelf()
    if (backup != null && current != null) file.cacheTo(backup,current)
    val plan = if (backup != null && current != null) {
      java.io.RandomAccessFile(backup,"r").use {
        VaultPlanner(VaultFile(it.channel,it.channel,checkActive),shelf,current,common,checkActive).plan()
      }
    } else VaultPlanner(file,shelf,current,common,checkActive).plan()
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
    if (backup != null) {
      java.io.RandomAccessFile(backup,"r").use { apply(shelf,plan,result,VaultFile(it.channel,it.channel,checkActive)) }
    } else apply(shelf,plan,result,file)
    VaultReceipt(result.anchor(),result.end-(current?.end ?: 0L),plan.changed.size,plan.conflicts)
  }

  // Restore as independent notebooks. Never rewind the shared file or replace current work.
  suspend fun restore(revision: VaultRevision): Int = withContext(Dispatchers.IO) {
    val shelf = repository.vaultShelf()
    val stage = File(shelf.directory.parentFile,"restore-" + UUID.randomUUID())
    val incoming = mutableListOf<NotebookMeta>()
    try {
      for ((id,files) in revision.head.books) {
        val original = file.document(id,files)
        val meta = original.meta.copy(id = UUID.randomUUID().toString(),title = "復元・" + original.meta.title,
          driveSyncedAtMs = 0, updatedAtMs = System.currentTimeMillis(),folderId = null,
          isLocked = original.meta.isLocked || original.meta.folderId != null &&
            revision.head.folders.any { it.isLocked })
        val dest = File(stage,meta.id)
        extract(dest,files)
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
        extract(File(stage,id),files,local)
        doc.meta
      }
      file.unchanged(result)
      repository.applyVault(shelf,plan,stage,incoming,checkActive)
    } finally { stage.deleteRecursively() }
  }

  private fun extract(dir: File, files: Map<String,VaultBlock>, source: VaultFile = file) {
    for ((path,block) in files) {
      checkActive()
      val output = File(dir,path)
      vaultCheck(output.canonicalFile.toPath().startsWith(dir.canonicalFile.toPath()) && !output.exists())
      output.parentFile?.mkdirs()
      output.outputStream().use { source.copy(block,it) }
    }
  }
}
