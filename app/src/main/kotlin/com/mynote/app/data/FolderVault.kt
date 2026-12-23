package com.mynote.app.data

import java.io.*
import java.security.MessageDigest
import java.util.UUID

/** The adapter deliberately exposes no replace, rename or delete operation. */
internal interface SyncTree {
  fun names(): Set<String>
  fun read(name: String): InputStream
  fun create(name: String, write: (OutputStream) -> Unit)
}

// Import a read-only legacy stream. All edits and conflict copies are staged locally.
internal suspend fun stageMigration(input: InputStream, seed: File, repo: FileNotebookRepository,
  known: VaultAnchor, writer: String, guard: () -> Unit = {}): VaultReceipt {
  seed.outputStream().use { out ->
    val buffer = ByteArray(128*1024)
    while (true) {
      guard()
      val n = input.read(buffer)
      if (n < 0) break
      vaultCheck(n > 0 && (out.channel.position() % (1024*1024) >= buffer.size ||
        seed.parentFile!!.usableSpace > 4L*1024*1024),"移行用の空き容量を確認してください")
      out.write(buffer,0,n)
    }
    out.fd.sync()
  }
  return RandomAccessFile(seed,"rw").use {
    val vault = VaultFile(it.channel,it.channel,guard)
    val rev = vault.revision()
    vaultCheck(rev.head.library == known.library && rev.end >= known.end &&
      vault.revision(known.end).anchor() == known,"元ファイルの反映待ちです。同期後に再度お試しください")
    val discard = object : OutputStream() {
      override fun write(b: Int) {}
      override fun write(b: ByteArray, off: Int, len: Int) {}
    }
    rev.head.books.values.flatMap { book -> book.values }.distinctBy { block -> block.offset to block.hash }
      .forEach { block -> vault.copy(block,discard) }
    VaultEngine(repo,vault,guard).also { engine -> engine.writer = writer }.sync(known)
  }
}

private const val WAIT_TREE = "フォルダの反映待ちです。端末の変更は保持しています。少し待って再試行してください"
private val partName = Regex("mn694-[a-f0-9]{32}\\.part")
internal val commitName = Regex("mn694-([a-f0-9]{32})-([a-f0-9]{32}|0)-([a-f0-9]{32}|0)-([a-f0-9]{64})\\.ok")
internal data class Commit(val id: String, val parent: String, val other: String, val hash: String) {
  val part get() = "mn694-$id.part"
  val marker get() = "mn694-$id-$parent-$other-$hash.ok"
  fun verifier() = MessageDigest.getInstance("SHA-256").apply { update("$id/$parent/$other/".toByteArray()) }
}

internal data class BranchBook(val tip:String,val anchor:VaultAnchor,val book:String,val branch:Int,
  val label:String,val time:Long,val pages:Int)

// Each part contains only the bytes appended by VaultPlanner (new page files and the
// new index). The second parent records a merged branch, never another byte range.
internal class FolderVault(private val tree: SyncTree, private val cache: File,
  private val writer: String, private val guard: () -> Unit = {}) {
  val merges=mutableListOf<String>()
  private val commits = mutableMapOf<String,Commit>()
  private fun chain(tip: String): List<Commit> {
    val result = mutableListOf<Commit>()
    var id = tip
    while (id != "0") {
      vaultCheck(result.size < commits.size)
      val entry = commits[id] ?: throw VaultProblem(WAIT_TREE)
      result += entry
      id = entry.parent
    }
    return result.asReversed()
  }

  private fun heads(): List<String> {
    val names = tree.names()
    val parents = mutableSetOf<String>()
    commits.clear()
    for (name in names) {
      guard()
      if (partName.matches(name)) continue
      val m = commitName.matchEntire(name)
        ?: throw VaultProblem("MyNote専用の空フォルダか、同期済みの専用フォルダを選んでください")
      val (id,parent,other,hash) = m.destructured
      val item = Commit(id,parent,other,hash)
      vaultCheck(commits.put(id,item) == null && item.part in names,WAIT_TREE)
      parents += parent
      parents += other
    }
    parents.remove("0")
    vaultCheck(commits.keys.containsAll(parents),WAIT_TREE)
    val tips = (commits.keys - parents).sorted()
    // Check both parents, including cycles that would hide a whole branch.
    val children = commits.keys.associateWith { 0 }.toMutableMap()
    for (c in commits.values) for (id in listOf(c.parent,c.other)) if (id != "0")
      children[id] = children.getValue(id) + 1
    val pending = java.util.ArrayDeque(tips)
    var count = 0
    while (pending.isNotEmpty()) {
      val c = commits.getValue(pending.removeFirst())
      count++
      for (id in listOf(c.parent,c.other)) if (id != "0") {
        val n = children.getValue(id)-1
        children[id] = n
        if (n == 0) pending.add(id)
      }
    }
    vaultCheck(count == commits.size,WAIT_TREE)
    return tips
  }

  fun checkDestination() { heads() }

  // Inspect only verified heads. Do not publish a merge or acknowledge receipt.
  suspend fun review(repo:FileNotebookRepository,choice:BranchBook?=null):List<BranchBook> {
    val tips=heads()
    if(choice!=null) vaultCheck(choice.tip in tips,"同期先が更新されました。候補を確認し直してください")
    val result=mutableListOf<BranchBook>()
    val visible=repo.listNotebooks().filter { it.folderId==null && !it.isLocked }.associateBy {it.id}
    for((number,tip) in tips.withIndex()) {
      if(choice!=null && tip!=choice.tip) continue
      val side=temp()
      try {
        materialize(chain(tip),side,null)
        RandomAccessFile(side,"r").use { handle ->
          val vault=VaultFile(handle.channel,handle.channel,guard)
          val rev=vault.revision()
          if(choice!=null) {
            vaultCheck(choice.anchor==rev.anchor(),"候補が変わりました。もう一度確認してください")
            VaultEngine(repo,vault,guard).restore(rev,choice.book)
          } else {
            rev.head.books.entries.forEachIndexed { index,(id,files) ->
              guard()
              val doc=vault.document(id,files)
              val title=visible[id]?.title?.takeIf { doc.meta.folderId==null && !doc.meta.isLocked }
              result+=BranchBook(tip,rev.anchor(),id,number+1,title ?: "ノート ${index+1}",doc.meta.updatedAtMs,doc.pages.size)
            }
          }
        }
      } finally {side.delete()}
    }
    return result
  }

  // Only closed history is eligible. Keep eight generations loose on every
  // recently merged branch. Never collect an unreferenced or unfinished upload.
  fun coldHistory(tag: String): List<Commit> {
    val recent = mutableSetOf<String>()
    var frontier = setOf(tag)
    repeat(8) {
      val next = mutableSetOf<String>()
      for (id in frontier) {
        if (id == "0" || !recent.add(id)) continue
        val entry = commits[id] ?: return emptyList()
        next.add(entry.parent)
        next.add(entry.other)
      }
      frontier = next
    }
    return commits.values.filterNot { it.id in recent }.sortedBy { it.id }
  }

  private fun copy(input: InputStream, output: OutputStream?, md: MessageDigest? = null) {
    val buffer = ByteArray(128*1024)
    while (true) {
      guard()
      val n = input.read(buffer)
      if (n < 0) break
      vaultCheck(n > 0)
      md?.update(buffer,0,n)
      output?.write(buffer,0,n)
    }
  }

  private fun publish(file: File, offset: Long, parent: String, other: String = "0"): String {
    val part = Commit(UUID.randomUUID().toString().replace("-",""),parent,other,"")
    val hash = part.verifier()
    vaultCheck(file.length() > offset)
    tree.create(part.part) { out ->
      file.inputStream().use { input ->
        input.channel.position(offset)
        copy(input,out,hash)
      }
    }
    val commit = part.copy(hash = hash.digest().vaultHex())
    val check = part.verifier()
    tree.read(part.part).use { copy(it,null,check) }
    vaultCheck(check.digest().vaultHex() == commit.hash,WAIT_TREE)
    guard()
    // Even an interrupted marker creation can only point at a verified payload.
    tree.create(commit.marker) { it.write(commit.id.toByteArray()) }
    tree.read(commit.marker).use { input ->
      val bytes = ByteArray(32)
      DataInputStream(input).readFully(bytes)
      vaultCheck(bytes.contentEquals(commit.id.toByteArray()) && input.read() == -1,WAIT_TREE)
    }
    commits[commit.id] = commit
    return commit.id
  }

  private fun materialize(path: List<Commit>, file: File, cached: String?): Map<String,Long> {
    val ends = mutableMapOf<String,Long>()
    val index = path.indexOfFirst { it.id == cached }
    file.outputStream().use { out ->
      if (index >= 0) {
        cache.inputStream().use { copy(it,out) }
        ends[path[index].id] = out.channel.position()
      }
      for (i in index+1 until path.size) {
        val item = path[i]
        val md = item.verifier()
        tree.read(item.part).use { copy(it,out,md) }
        vaultCheck(md.digest().vaultHex() == item.hash,WAIT_TREE)
        ends[item.id] = out.channel.position()
      }
      out.fd.sync()
    }
    if (path.isNotEmpty()) file.revision69()
    return ends
  }

  private fun temp() = File.createTempFile("folder-vault-",".tmp",cache.parentFile)
  private fun merge(primary: VaultFile, secondary: File, commonEnd: Long?): Int =
    RandomAccessFile(secondary,"r").use { raf ->
      val branch = VaultFile(raf.channel,raf.channel,guard)
      val head = branch.revision().head
      val current = primary.revision()
      val base = commonEnd?.let { primary.revision(it) }
      val left=current.head.books
      val right=head.books
      val changed=left.keys.intersect(right.keys).count { id ->
        val a=left.getValue(id)
        val b=right.getValue(id)
        a.size!=b.size || a.any { (path,block)-> b[path]?.hash!=block.hash }
      }
      merges+="左右の片方だけにあるノート ${left.size+right.size-2*left.keys.intersect(right.keys).size}冊・内容差 $changed 冊"
      val books = head.books.map { (id,files) -> branch.document(id,files).meta }
      val shelf = LocalShelf(0,secondary,books,head.folders,head.deleted)
      val plan = VaultPlanner(primary,shelf,current,base,guard,branch = branch to head).plan()
      val joined = plan.next.copy(previous = current.end, time = System.currentTimeMillis(),
        generation = UUID.randomUUID().toString()+"~"+writer)
      primary.append(current,joined,plan.sources)
      plan.conflicts
    }

  suspend fun sync(repo: FileNotebookRepository, known: VaultAnchor?, tag: String?,
    seed: File? = null, unchanged: Boolean = false, acknowledge:Boolean=false): Exchange {
    guard()
    val tips = heads()
    if (tag != null && tag !in commits) {
      vaultCheck(tree is FolderStorage && tree.retired(tag) && known != null,WAIT_TREE)
    }
    val cached = tag?.takeIf { cache.isFile && runCatching { cache.revision69().anchor() == known }.getOrDefault(false) }
    if (unchanged && known != null && cached != null && tips.singleOrNull() == cached) {
      (tree as? FolderStorage)?.completed(cache,commits.values.toList(),cached,known)
      return Exchange(VaultReceipt(known,0,0,0),cached,0)
    }
    // Local-only edits can append to the private archive. On failure remove only
    // our uncommitted suffix. A crash leaves a mismatching cache, rebuilt above.
    val appendLocal = cached != null && tips.singleOrNull() == cached
    val work = if (appendLocal) cache else temp()
    val oldSize = work.length()
    var installed = false
    try {
      var tip = tips.firstOrNull() ?: "0"
      val path = chain(tip)
      // A branch merge needs the exact byte offset of the common ancestor.
      val ends = if (appendLocal) emptyMap() else materialize(path,work,if (tips.size == 1) cached else null)
      if (tips.isEmpty() && seed != null) {
        if (seed.revision69().head.version == 1) framedCopy(seed,work,guard)
        else {
          seed.inputStream().use { input -> work.outputStream().use { copy(input,it) } }
          vaultCheck(work.revision69().anchor() == seed.revision69().anchor())
        }
      }
      var sent = 0L
      var conflicts = 0
      val receipt = RandomAccessFile(work,"rw").use { raf ->
        val vault = VaultFile(raf.channel,raf.channel,guard)
        for (other in tips.drop(1)) {
          val side = temp()
          try {
            val branch = chain(other)
            materialize(branch,side,null)
            val base = branch.lastOrNull { it.id in ends }?.let { ends[it.id] }
            val offset = vault.size()
            conflicts += merge(vault,side,base)
            tip = publish(work,offset,tip,other)
            sent += vault.size()-offset
          } finally { side.delete() }
        }
        val start = if (tip == "0") 0L else vault.size()
        val engine = VaultEngine(repo,vault,guard)
        engine.reuseHistory = true
        engine.writer = writer
        engine.trackDelivery = true
        if (cached != null) {
          engine.networkBase = cache
          engine.mergedBase = true
        }
        engine.confirm = { _, upload ->
          if (upload || tip == "0") {
            tip = publish(work,start,tip)
            sent += vault.size()-start
          }
        }
        if (tag != null && tag !in commits) vaultCheck(vault.revision().head.library == known?.library,WAIT_TREE)
        val base = known?.takeIf { vault.size() > 0 && vault.revision().head.library == it.library }
        val saved=engine.sync(base,create=vault.size()==0L)
        if(!acknowledge) saved else {
          // Only acknowledge after applyVault has committed the received notebook files.
          val revision=vault.revision()
          val ack=FileMail.acknowledge(revision.head,writer)
          if(ack==null) saved else {
            val result=vault.append(revision,ack.copy(previous=revision.end,time=System.currentTimeMillis()),emptyMap())
            tip=publish(work,revision.end,tip)
            sent+=result.end-revision.end
            saved.copy(anchor=result.anchor())
          }
        }
      }
      if (!appendLocal) work.installAt(cache)
      installed = true
      (tree as? FolderStorage)?.completed(cache,commits.values.toList(),tip,receipt.anchor)
      return Exchange(receipt.copy(sent = sent,conflicts = conflicts+receipt.conflicts),tip,0)
    } finally {
      if (!appendLocal) work.delete()
      else if (!installed && work.length() > oldSize) RandomAccessFile(work,"rw").use { it.setLength(oldSize) }
    }
  }
}
