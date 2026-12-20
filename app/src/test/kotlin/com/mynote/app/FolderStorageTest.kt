package com.mynote.app

import com.mynote.app.data.*
import java.io.*
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.*
import org.junit.Assert.*
import org.junit.rules.TemporaryFolder

internal class FolderStorageTest {
  @get:Rule val tmp = TemporaryFolder()
  private val disk = linkedMapOf<String,ByteArray>()
  private var stopAfter = Int.MAX_VALUE
  private var writes = 0
  private var packReads = 0
  private var damage = false
  private var clock = 1_000_000L
  private val drive = object : StorageTree {
    override fun names() = disk.keys.toSet()
    override fun size(name: String) = disk.getValue(name).size.toLong()
    override fun read(name: String): InputStream {
      if (name.endsWith(".pack")) packReads++
      return disk.getValue(name).inputStream()
    }
    override fun create(name: String,write: (OutputStream)->Unit) {
      check(name !in disk)
      val bytes = ByteArrayOutputStream().also(write).toByteArray()
      disk[name] = if (damage && name.endsWith(".pack")) bytes.copyOf(16) else bytes
      writes++
    }
    override fun removeOriginal(name: String) {
      if (stopAfter-- == 0) throw IOException("offline")
      check(name.startsWith("mn694-") && disk.remove(name)!=null)
    }
  }
  private inner class Device(val id: String) {
    val index = tmp.newFolder()
    val archive = tmp.newFile()
    val repo = FileNotebookRepository(tmp.newFolder())
    val since = mutableMapOf<String,Long>()
    var last: Exchange? = null
    suspend fun sync(manual: Boolean = false,skip: Boolean = false): StorageUsage =
      FolderStorage(drive,index,id,now = { clock }).use { tree ->
        val folder = FolderVault(tree,archive,id)
        val result = folder.sync(repo,last?.receipt?.anchor,last?.tag,unchanged = skip)
        last = result
        tree.maintain(folder.coldHistory(result.tag),manual) { key,t -> since.getOrPut(key) { t } }
      }
    suspend fun edit(text: String, page: Int=0) {
      repo.savePageObjects(doc.meta.id,doc.pages[page].id,PageObjects(textBoxes=listOf(
        TextBoxItem(id="box",x=1f,y=2f,text=text))))
    }
    suspend fun read(page: Int=0) = repo.notebooks.first().map {
      repo.loadPageObjects(it.id,doc.pages[page].id).textBoxes.single().text
    }.sorted()
  }
  private val a by lazy { Device("A") }
  private val b by lazy { Device("B") }
  private lateinit var doc: NotebookDocument
  private suspend fun seed(n: Int=12) {
    val item=a.repo.createNotebook("book",NotebookMode.PAGED,PaperTemplate.GRID,0xff000000)
    doc=a.repo.loadNotebookDocument(item.id)!!.let { it.copy(pages=it.pages+PageMeta()) }
    a.repo.saveNotebookDocument(doc)
    a.edit("p2",1)
    repeat(n) {
      a.edit("v$it")
      a.sync()
      if (it == 0) b.sync()
    }
  }

  @Test fun automaticBatchAndOfflineConflict() = runBlocking {
    seed(40)
    assertEquals(82,disk.size)
    val afterPack = writes
    clock += HOLD_MS+1
    a.sync(skip=true)
    assertEquals(afterPack,writes)
    val online = Device("C")
    online.sync()
    assertEquals(83,disk.size)
    val stats = a.sync(skip=true)
    assertEquals(64,stats.removed)
    assertEquals(19,disk.size)
    assertTrue(stats.reclaimed > 0)
    val reads = packReads
    a.sync(skip=true)
    assertEquals(reads,packReads)
    b.edit("offline")
    b.sync()
    a.sync()
    val fresh = Device("D")
    fresh.sync()
    for (d in listOf(a,b,fresh)) assertEquals(listOf("offline","v39"),d.read())
  }
  @Test fun interruptedRemovalCanResumeAndIndependentPagesMerge() = runBlocking {
    seed()
    assertEquals(1,a.sync(manual=true).pending)
    Device("C").sync()
    assertEquals(0,a.sync(manual=true).removed)
    clock += HOLD_MS
    stopAfter=3
    assertTrue(runCatching { a.sync() }.isFailure)
    stopAfter=Int.MAX_VALUE
    b.edit("offline-page",1)
    b.sync()
    assertEquals(5,a.sync().removed)
    assertEquals(listOf("v11"),a.read())
    assertEquals(listOf("offline-page"),a.read(1))
    assertEquals(0,a.sync().removed)
  }
  @Test fun corruptedArchiveIsNeverAcknowledgedOrCollected() = runBlocking {
    seed()
    a.sync(manual=true)
    val n = disk.keys.single { it.endsWith(".pack") }
    val original=disk.getValue(n)
    disk[n]=original.copyOf(12)
    assertTrue(runCatching { b.sync() }.isFailure)
    assertFalse(disk.keys.any { it.endsWith(".seen") })
    disk[n]=original
    b.sync()
    val count=disk.size
    clock += HOLD_MS+1
    disk[n]=original.copyOf(12)
    assertTrue(runCatching { a.sync() }.isFailure)
    assertEquals(count,disk.size)
    assertEquals(listOf("v11"),a.read())
  }
  @Test fun interruptedPackAndUnrelatedDataNeverRemoved() = runBlocking {
    seed()
    val previous = disk.toMap()
    damage=true
    assertTrue(runCatching { a.sync(manual=true) }.isFailure)
    assertFalse(disk.keys.any { it.endsWith(".seal") })
    damage=false
    b.sync()
    assertEquals(listOf("v11"),b.read())
    assertTrue(previous.all { disk[it.key] === it.value })
    disk["unknown.pdf"]=byteArrayOf(1)
    assertTrue(runCatching { a.sync(manual=true) }.isFailure)
    assertTrue("unknown.pdf" in disk)
  }
  @Test fun reusingEarlierPageAndAttachmentSkipsDuplicateBytes() = runBlocking {
    seed(1)
    val pdf=a.repo.getPdfFile(doc.meta.id)
    val payload=ByteArray(400000) { (it%151).toByte() }
    pdf.writeBytes(payload)
    a.sync()
    pdf.writeBytes(byteArrayOf(2,3,4))
    a.edit("v1")
    a.sync()
    pdf.writeBytes(payload)
    a.edit("v0")
    a.sync()
    assertTrue(a.last!!.receipt.sent in 1..20000)
    b.sync()
    assertArrayEquals(payload,b.repo.getPdfFile(doc.meta.id).readBytes())
    assertEquals(listOf("v0"),b.read())
  }
}
