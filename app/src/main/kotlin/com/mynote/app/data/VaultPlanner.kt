package com.mynote.app.data

import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.attribute.BasicFileAttributes
import java.security.MessageDigest
import java.util.UUID
import kotlinx.serialization.encodeToString

internal data class LocalShelf(
  val epoch: Long, val directory: File, val books: List<NotebookMeta>,
  val folders: List<NotebookFolder>, val deleted: SyncTombstones,
)

internal data class VaultPlan(
  val next: VaultHead, val sources: Map<String,VaultSource>, val changed: Set<String>,
  val removed: Set<String>, val conflicts: Int, val upload: Boolean,
)

internal fun File.contentEditTime():Long {
  val clock=File(this,"edit-clock.tmp")
  if(clock.length()==8L) {
    val value=runCatching { java.io.DataInputStream(clock.inputStream()).use { it.readLong() } }.getOrNull()
    if(value!=null && value>0L && kotlin.math.abs(value-clock.lastModified())<60000L) return value
  }
  return clock.lastModified()
}

internal fun NotebookDocument.editContent() = copy(meta = meta.copy(updatedAtMs = 0, driveSyncedAtMs = 0,
  lastViewedPageIndex = 0, lastCenterX = null, lastCenterY = null, lastZoom = null, lastScrollYDp = 0f,
  lastPageLayout = PageLayoutMode.VERTICAL_CONTINUOUS))

private data class Book(val doc: NotebookDocument, val files: Map<String,String>) {
  // Viewing a book or syncing the legacy PDF does not constitute a second edit.
  fun core() = doc.editContent().copy(pages = emptyList())
  fun tieKey() = digest((vaultJson.encodeToString(doc.editContent()) +
    vaultJson.encodeToString(files.toSortedMap().toMap())).toByteArray()).vaultHex()
  fun same(other: Book?) = other != null && files == other.files && doc.pages == other.doc.pages && core() == other.core()
}

private fun Book.combine(base: Book?, remote: Book, onConflict:()->Unit): Book? {
  if (base == null) return null
  fun Book.ids() = doc.pages.map { it.id }
  if (ids() != base.ids() || ids() != remote.ids()) return null
  val chosen = when {
    core() == base.core() -> remote
    remote.core() == base.core() || core() == remote.core() -> this
    else -> return null
  }
  val winner by lazy { maxOf(this,remote,compareBy<Book> { it.doc.meta.updatedAtMs }.thenBy { it.tieKey() }) }
  val merged = mutableMapOf<String,String>()
  val pages = doc.pages.toMutableList()
  fun Book.parts() = files.entries.groupBy({ if (it.key.startsWith("pages/")) it.key.split('/')[1] else "" },
    { it.key to it.value }).mapValues { it.value.toMap() }
  val l = parts()
  val r = remote.parts()
  val b = base.parts()
  for ((i,page) in pages.withIndex()) {
    val id = page.id
    val a = page to l[id]
    val other = remote.doc.pages[i] to r[id]
    val original = base.doc.pages[i] to b[id]
    val pick = when {
      a == original -> other
      other == original || a == other -> a
      else -> {onConflict(); if(winner===this) a else other}
    }
    pages[i] = pick.first
    merged.putAll(pick.second.orEmpty())
  }
  for (key in (files.keys + remote.files.keys) - merged.keys) {
    if (key.startsWith("pages/") && key.split('/')[1] in ids()) continue
    val pick = when {
      files[key] == base.files[key] -> remote.files[key]
      remote.files[key] == base.files[key] || remote.files[key] == files[key] -> files[key]
      else -> return null
    }
    if (pick != null) merged[key] = pick
  }
  return Book(chosen.doc.copy(pages = pages, meta = chosen.doc.meta.copy(
    updatedAtMs = maxOf(doc.meta.updatedAtMs,remote.doc.meta.updatedAtMs))), merged)
}

internal class VaultPlanner(
  private val vault: VaultFile, private val local: LocalShelf,
  private val current: VaultRevision?, private val common: VaultRevision?,
  private val checkActive: () -> Unit = {},
  private val baseFile: VaultFile = vault,
  newFileVersion: Int = 1,
  private val branch: Pair<VaultFile,VaultHead>? = null,
  private val reuseHistory: Boolean = false,
) {
  private val remote = current?.head ?: VaultHead(version = newFileVersion)
  private val base = common?.head
  private val sources = mutableMapOf<String,VaultSource>()
  private val buffer = ByteArray(128*1024)
  private val index = remote.books.values.flatMap { it.values }.associateBy { it.hash }.toMutableMap()
  private var tail = current?.end ?: if (remote.version == 2) SYNC_HEADER_SIZE.toLong() else 0L

  private fun add(source: VaultSource): String {
    sources[source.hash] = source
    return source.hash
  }
  private var historyChecked = false
  private fun block(hash: String): VaultBlock {
    if (reuseHistory && !historyChecked && hash !in index) {
      historyChecked = true
      // Reuse recently removed pages and attachments on undo/reimport. Only keep
      // blocks needed by the current local draft, never entire previous indexes.
      var end = remote.previous
      var left = 8
      while (end > 0L && left-- > 0) {
        checkActive()
        val old = vault.revision(end).head
        vaultCheck(old.library == remote.library)
        for (files in old.books.values) for (b in files.values) {
          if (b.hash !in index && b.hash in sources) {
            vault.copy(b,object : java.io.OutputStream() {
              override fun write(b: Int) {}
              override fun write(b: ByteArray,off: Int,len: Int) {}
            })
            index[b.hash] = b
          }
        }
        end = old.previous
      }
    }
    return index.getOrPut(hash) {
      val file = sources.getValue(hash)
      VaultBlock(hash,tail,file.length,framed = remote.version == 2).also { tail += file.length }
    }
  }

  private fun disk(file: File): String {
    val attr = Files.readAttributes(file.toPath(), BasicFileAttributes::class.java)
    val key = listOf(file.absolutePath,attr.fileKey(),attr.size(),attr.lastModifiedTime()).joinToString(":")
    val hash = hashes[key] ?: run {
      val md = MessageDigest.getInstance("SHA-256")
      file.inputStream().use { stream ->
        while (true) {
          checkActive()
          val n = stream.read(buffer)
          if (n < 0) break
          md.update(buffer,0,n)
        }
      }
      md.digest().vaultHex().also { if (attr.fileKey() != null) hashes[key] = it }
    }
    return add(VaultSource(hash,attr.size()) { file.inputStream() })
  }

  private fun readBook(meta: NotebookMeta): Book {
    branch?.let { (source,head) ->
      val files = head.books.getValue(meta.id)
      val paths = (files - "meta.json").mapValues { (_, block) ->
        add(VaultSource(block.hash,block.size) { source.stream(block) })
      }
      return Book(source.document(meta.id,files),paths)
    }
    val dir = File(local.directory,meta.id)
    vaultCheck(safeVaultName(meta.id) && File(dir,"meta.json").isFile,"端末のノートを読み込めません")
    val doc = vaultJson.decodeFromString<NotebookDocument>(File(dir,"meta.json").readText())
    vaultCheck(doc.meta.id == meta.id && doc.pages.isNotEmpty())
    val paths = linkedMapOf<String,String>()
    dir.walkTopDown().onFail { _, error -> throw error }.filter { it.isFile }.forEach { file ->
      val name = file.relativeTo(dir).invariantSeparatorsPath
      if (name == "meta.json" || name == "pdf_text_index.json" || name.endsWith(".tmp")) return@forEach
      vaultCheck(!name.endsWith(".ready"),"ページの保存完了後に再試行してください")
      vaultCheck(name.split('/').all(::safeVaultName) && file.canonicalFile.toPath().startsWith(dir.canonicalFile.toPath()))
      paths[name] = disk(file)
    }
    val edited = maxOf(meta.updatedAtMs, dir.contentEditTime())
    return Book(doc.copy(meta = meta.copy(updatedAtMs = edited)),paths)
  }

  private fun encoded(book: Book): Map<String,VaultBlock> {
    val meta = vaultJson.encodeToString(book.doc).toByteArray()
    val hash = add(VaultSource(digest(meta).vaultHex(),meta.size.toLong()) { meta.inputStream() })
    return (book.files + ("meta.json" to hash)).mapValues { block(it.value) }
  }

  fun plan(): VaultPlan {
    val active = local.books.filter { it.deletedAtMs == null }.associateBy { it.id }
    val tombs = (remote.deleted.notebooks + local.deleted.notebooks).groupBy { it.id }
      .mapValues { it.value.maxBy { item -> item.deletedAtMs } }.toMutableMap()
    val removed = mutableSetOf<String>()
    val changed = mutableSetOf<String>()
    val books = linkedMapOf<String,Map<String,VaultBlock>>()
    var conflicts = 0
    for (id in active.keys + remote.books.keys) {
      checkActive()
      val mine = active[id]?.let(::readBook)
      fun load(head: VaultHead?, source: VaultFile = vault) = head?.books?.get(id)?.let { files ->
        Book(source.document(id,files), (files - "meta.json").mapValues { it.value.hash })
      }
      val theirs = load(remote)
      val original = if (common?.hash == current?.hash) theirs else load(base,baseFile)
      fun store(book: Book) {
        val dest = book.doc.meta.id
        books[dest] = if (dest == id && book.same(theirs)) remote.books.getValue(id) else encoded(book)
        if (dest != id || !book.same(mine)) changed += dest
        tombs.remove(dest)
      }
      fun preserve(book: Book) {
        // If a process stopped after publishing but before installing a conflict copy, reuse it.
        val fingerprint = vaultJson.encodeToString(book.core()) + vaultJson.encodeToString(book.doc.pages) +
          vaultJson.encodeToString(book.files.toSortedMap().toMap())
        val stable = UUID.nameUUIDFromBytes(digest(fingerprint.toByteArray())).toString()
        val existing = remote.books[stable]
        if (existing != null && stable != id) {
          val saved = vault.document(stable,existing)
          val originalMeta = saved.meta.copy(id = id,title = book.doc.meta.title)
          val candidate = Book(saved.copy(meta = originalMeta),(existing - "meta.json").mapValues { it.value.hash })
          if (candidate.same(book)) return
        }
        val newId = if (stable in active || existing != null) UUID.randomUUID().toString() else stable
        val copy = book.doc.meta.copy(id = newId, title = "競合・" + book.doc.meta.title,
          driveSyncedAtMs = 0L, updatedAtMs = System.currentTimeMillis())
        store(book.copy(doc = book.doc.copy(meta = copy)))
        conflicts++
      }
      when {
        mine == null || theirs == null -> {
          val survivor = mine ?: checkNotNull(theirs)
          val deleted = id in tombs && (original != null || base == null || base.deleted.notebooks.none { it.id == id })
          if (deleted) {
            if (!survivor.same(original)) preserve(survivor)
            if (mine != null) removed += id
          } else store(survivor)
        }
        mine.same(theirs) || theirs.same(original) -> store(mine)
        mine.same(original) -> store(theirs)
        else -> {
          var collided=false
          val combined = mine.combine(original,theirs){collided=true}
          if (combined != null) {
            store(combined)
            if(collided) conflicts++
          } else {
            // Never use delivery order. Equal clocks must converge even with reversed roles.
            store(maxOf(mine, theirs, compareBy<Book> { it.doc.meta.updatedAtMs }.thenBy { it.tieKey() }))
            conflicts++
          }
        }
      }
    }
    val lf = local.folders.associateBy { it.id }
    val rf = remote.folders.associateBy { it.id }
    val bf = base?.folders.orEmpty().associateBy { it.id }
    val gone = (local.deleted.folders + remote.deleted.folders).groupBy { it.id }
      .mapValues { it.value.maxBy { t -> t.deletedAtMs } }.toMutableMap()
    val folders = (lf.keys + rf.keys).sorted().mapNotNull { id ->
      val a = lf[id]
      val b = rf[id]
      if ((a == null || b == null) && id in gone && (bf[id] != null || base == null)) null
      else {
        gone.remove(id)
        when {
          a == null || a == bf[id] -> b ?: a
          b == null || b == bf[id] || a == b -> a
          else -> if (vaultJson.encodeToString(a) > vaultJson.encodeToString(b)) a else b
        }
      }
    }
    val normalized = folders.map { f ->
      if (f.parentId != null && folders.none { it.id == f.parentId }) f.copy(parentId = null) else f
    }
    val deletes = SyncTombstones(tombs.values.sortedBy { it.id }, gone.values.sortedBy { it.id })
    val upload = current == null || books != remote.books || normalized != remote.folders || deletes != remote.deleted
    val next = if (!upload) remote else VaultHead(version = remote.version, library = remote.library, previous = current?.end ?: 0,
      books = books, folders = normalized, deleted = deletes)
    return VaultPlan(next,sources,changed,removed,conflicts,upload)
  }

  companion object {
    private val hashes = java.util.Collections.synchronizedMap(object : LinkedHashMap<String,String>(256,.75f,true) {
      override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String,String>?) = size > 32000
    })
  }
}
