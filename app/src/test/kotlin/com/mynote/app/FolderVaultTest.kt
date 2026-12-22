package com.mynote.app

import com.mynote.app.data.*
import java.io.*
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.*
import org.junit.Assert.*
import org.junit.rules.TemporaryFolder

internal class FolderVaultTest {
  @get:Rule val tmp = TemporaryFolder()
  class Tree : SyncTree {
    val disk = linkedMapOf<String,ByteArray>()
    var view: Set<String>? = null
    var fail = false
    var reads = 0
    override fun names() = view ?: disk.keys.toSet()
    override fun read(name: String): InputStream {
      reads++
      return disk.getValue(name).inputStream()
    }
    override fun create(name: String,write: (OutputStream)->Unit) {
      check(name !in disk)
      val out = ByteArrayOutputStream()
      write(out)
      disk[name] = if (fail) out.toByteArray().copyOf(10) else out.toByteArray()
    }
  }
  val tree = Tree()
  inner class Client(val name: String) {
    val repo = FileNotebookRepository(tmp.newFolder())
    val cache = tmp.newFile()
    var last: Exchange? = null
    suspend fun sync(skip: Boolean = false, seed: File? = null, ack:Boolean=false): Exchange =
      FolderVault(tree,cache,name).sync(repo,last?.receipt?.anchor,last?.tag,seed,skip,ack).also { last = it }
    suspend fun edit(i: Int,text: String) = repo.savePageObjects(doc.meta.id,doc.pages[i].id,
      PageObjects(textBoxes=listOf(TextBoxItem(x=1f,y=2f,text=text))))
    suspend fun texts(i: Int) = repo.notebooks.first().map {
      repo.loadPageObjects(it.id,doc.pages[i].id).textBoxes.single().text
    }.sorted()
  }
  val a by lazy { Client("A") }
  val b by lazy { Client("B") }
  lateinit var doc: NotebookDocument
  private suspend fun setup() {
    val note = a.repo.createNotebook("N",NotebookMode.PAGED,PaperTemplate.GRID,0xff000000)
    val first = a.repo.loadNotebookDocument(note.id)!!
    a.repo.saveNotebookDocument(first.copy(pages=first.pages+PageMeta()))
    doc = a.repo.loadNotebookDocument(note.id)!!
    a.edit(0,"start")
    a.edit(1,"other")
  }
  @Test fun folderReceiptFollowsApplyAndDoesNotPingPong() = runBlocking {
    setup()
    a.sync(ack=true)
    verifyTransfer(a.cache,a.cache.revision69())
    assertEquals(emptyList<String>(),FileMail.readers(a.cache.revision69().head,"A"))
    b.sync(ack=true)
    assertEquals(listOf("start"),b.texts(0))
    a.sync(ack=true)
    assertEquals(listOf("B"),FileMail.readers(a.cache.revision69().head,"A"))
    val count=tree.disk.size
    repeat(3){ b.sync(ack=true); a.sync(ack=true) }
    assertEquals(count,tree.disk.size)
    a.edit(0,"second")
    a.sync(ack=true)
    assertEquals(emptyList<String>(),FileMail.readers(a.cache.revision69().head,"A"))
  }
  @Test fun offlineAfterFiveHundredDeletions() = runBlocking {
    setup()
    a.sync()
    b.sync()
    val id=doc.meta.id
    a.repo.moveToTrash(id)
    val ledger=File(a.repo.getNotebookDir(id).parentFile!!.parentFile,"sync_tombstones.json")
    val old=a.repo.vaultShelf().deleted
    val list=List(501){DeletedNotebookTombstone(java.util.UUID.randomUUID().toString(),System.currentTimeMillis()+it)}
    ledger.writeText(vaultJson.encodeToString(SyncTombstones.serializer(),old.copy(notebooks=list+old.notebooks)))
    val extra=a.repo.createNotebook("trash",NotebookMode.PAGED,PaperTemplate.GRID,0xff000000)
    a.repo.moveToTrash(extra.id)
    assertEquals(503,a.repo.vaultShelf().deleted.notebooks.size)
    a.sync()
    val kept=b.repo.createNotebook("offline",NotebookMode.PAGED,PaperTemplate.GRID,0xff000000)
    b.sync()
    a.sync()
    for(client in listOf(a,b)){
      val active=client.repo.listNotebooks().filter { it.deletedAtMs==null }
      assertFalse(active.any { it.id==id })
      assertTrue(active.any { it.id==kept.id })
    }
  }
  @Test fun selectedVersionCopiesOnlyTheRequestedBook()=runBlocking {
    setup()
    a.repo.createNotebook("unselected",NotebookMode.PAGED,PaperTemplate.GRID,0xff000000)
    a.sync()
    RandomAccessFile(a.cache,"r").use {
      val vault=VaultFile(it.channel)
      val engine=VaultEngine(b.repo,vault)
      assertEquals(1,engine.restore(vault.revision(),doc.meta.id))
      assertEquals("復元・N",b.repo.listNotebooks().single().title)
      assertTrue(runCatching { engine.restore(vault.revision(),"missing") }.isFailure)
      assertEquals(1,b.repo.listNotebooks().size)
    }
  }
  @Test fun deltaAndNoOpAndHistory() = runBlocking {
    setup()
    val pdf = ByteArray(1000000) { it.toByte() }
    a.repo.getPdfFile(doc.meta.id).writeBytes(pdf)
    val start = a.sync()
    val saved = tree.disk.toMap()
    b.sync()
    b.edit(1,"new")
    assertTrue(b.sync().receipt.sent in 1..50000)
    a.sync()
    assertEquals(listOf("new"),a.texts(1))
    assertArrayEquals(pdf,b.repo.getPdfFile(doc.meta.id).readBytes())
    assertTrue(saved.all { tree.disk[it.key] === it.value })
    val reads = tree.reads
    assertEquals(0L,a.sync(true).receipt.sent)
    assertEquals(reads,tree.reads)
    assertEquals(4,tree.disk.size)
    RandomAccessFile(a.cache,"r").use {
      assertEquals(start.receipt.anchor,VaultFile(it.channel).revision(start.receipt.anchor.end).anchor())
    }
  }
  @Test fun simultaneousBranchesKeepBothPages() = runBlocking {
    setup()
    a.sync()
    b.sync()
    tree.view = tree.names()
    a.edit(0,"left")
    b.edit(1,"right")
    a.sync()
    b.sync()
    tree.view = null
    b.sync()
    a.sync()
    val c = Client("C")
    c.sync()
    for (client in listOf(a,b,c)) {
      assertEquals(listOf("left"),client.texts(0))
      assertEquals(listOf("right"),client.texts(1))
    }
    assertEquals(8,tree.disk.size)
  }
  @Test fun simultaneousSamePageConverges() = runBlocking {
    setup()
    a.sync()
    b.sync()
    tree.view = tree.names()
    a.edit(0,"left")
    kotlinx.coroutines.delay(32)
    b.edit(0,"right")
    a.sync()
    b.sync()
    tree.view = null
    a.sync()
    b.sync()
    a.sync()
    for (client in listOf(a,b)) assertEquals(listOf("right"),client.texts(0))
    assertEquals(8,tree.disk.size)
  }
  @Test fun partialWriteCorruptionAndStaleListing() = runBlocking {
    setup()
    a.sync()
    b.sync()
    val first = tree.names()
    a.edit(0,"changed")
    tree.fail = true
    assertTrue(runCatching { a.sync() }.isFailure)
    assertEquals(3,tree.disk.size)
    b.sync()
    assertEquals(listOf("start"),b.texts(0))
    tree.fail = false
    a.sync()
    tree.view = first
    assertTrue(runCatching { a.sync() }.isFailure)
    tree.view = null
    val part = tree.disk.keys.last { it.endsWith(".part") }
    tree.disk.getValue(part)[0] = (tree.disk.getValue(part)[0]+1).toByte()
    assertTrue(runCatching { b.sync() }.isFailure)
    assertEquals(listOf("start"),b.texts(0))
    assertEquals(listOf("changed"),a.texts(0))
  }
  @Test fun v1AndV2MigrationNeverWritesOldFile() = runBlocking {
    setup()
    for (version in listOf(1,2)) {
      tree.disk.clear()
      val old = tmp.newFile()
      val first = RandomAccessFile(old,"rw").use {
        VaultEngine(a.repo,VaultFile(it.channel)).apply { trackDelivery = version == 2 }.sync(null,true)
      }
      val bytes = old.readBytes()
      a.edit(0,"after-$version")
      val seed = tmp.newFile()
      old.inputStream().use { stageMigration(it,seed,a.repo,first.anchor,"a") }
      val copy = Client("copy")
      copy.sync(seed=seed)
      assertArrayEquals(bytes,old.readBytes())
      assertEquals(listOf("after-$version"),copy.texts(0))
      assertEquals(2,copy.cache.revision69().head.version)
      assertTrue(runCatching { stageMigration(bytes.copyOf(22).inputStream(),tmp.newFile(),a.repo,first.anchor,"a") }.isFailure)
    }
  }
  @Test fun foreignDirectoryRejected() = runBlocking {
    setup()
    tree.disk["personal"] = byteArrayOf(7)
    assertTrue(runCatching { a.sync() }.isFailure)
    assertEquals(1,tree.disk.size)
  }
  @Test fun deletionRacingEditsKeepsTheEditedData() = runBlocking {
    setup()
    a.sync()
    b.sync()
    tree.view = tree.names()
    a.repo.moveToTrash(doc.meta.id)
    b.edit(0,"recover-me")
    a.sync()
    b.sync()
    tree.view = null
    a.sync()
    b.sync()
    val read = Client("fresh")
    read.sync()
    for (client in listOf(a,b,read)) assertTrue("recover-me" in client.texts(0))
  }
  @Test fun missingParentDoesNotOverwriteOrPublish() = runBlocking {
    setup()
    a.sync()
    val root = tree.names()
    a.edit(1,"later")
    a.sync()
    tree.view = tree.names()-root
    assertTrue(runCatching { b.sync() }.isFailure)
    assertTrue(b.repo.notebooks.first().isEmpty())
    assertEquals(4,tree.disk.size)
  }
  @Test fun severalStaleReadersConvergeOnNewest() = runBlocking {
    setup()
    val c = Client("C")
    val clients = listOf(a,b,c)
    clients.forEach { it.sync() }
    tree.view = tree.names()
    clients.forEach { kotlinx.coroutines.delay(32); it.edit(0,it.name); it.sync() }
    tree.view = null
    clients.forEach { it.sync() }
    clients.forEach { assertEquals(listOf("C"),it.texts(0)) }
  }
}
