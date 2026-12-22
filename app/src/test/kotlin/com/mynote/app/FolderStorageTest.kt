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
      check(maintenanceName(name) && disk.remove(name)!=null)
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

  @Test fun simultaneousCheckpointsThenOfflineDevice()=runBlocking {
    seed()
    val third=Device("C")
    third.sync()
    third.edit("late",1)
    b.sync()
    val original=disk.toMap()
    clock=System.currentTimeMillis()+180*DAY696
    a.sync()
    val first=disk.filterKeys { it !in original }
    disk.clear()
    disk.putAll(original)
    b.sync()
    disk.putAll(first)
    assertEquals(2,disk.keys.count { it.endsWith(".cut") })
    val before=disk.keys.toSet()
    val usage=third.sync()
    assertTrue(usage.notice.contains("複数"))
    clock+=HOLD_MS+1
    a.sync()
    b.sync()
    assertTrue(disk.keys.containsAll(before))
    for(device in listOf(a,b,third)) {
      assertEquals(listOf("v11"),device.read())
      assertEquals(listOf("late"),device.read(1))
    }
  }

  private suspend fun rotate(): Device {
    seed()
    b.edit("offline")
    clock = System.currentTimeMillis()+180*DAY696
    val pending = a.sync()
    assertEquals(8,pending.versions)
    assertTrue(pending.waitingBytes > 0)
    assertEquals(1,disk.keys.count { it.endsWith(".cut") })
    assertEquals(24,disk.keys.count { it.startsWith("mn694-") })
    val c = Device("C")
    c.sync()
    assertEquals(listOf("v11"),c.read())
    assertEquals(0,a.sync().removed)
    clock += HOLD_MS+1
    return c
  }

  @Test fun expiredHistoryAndOfflineEditsSurviveTwoRotations() = runBlocking {
    val c = rotate()
    assertEquals(24,a.sync().removed)
    assertEquals(4,disk.size)
    repeat(11) { a.edit("next$it"); a.sync() }
    clock += 100*DAY696
    a.sync()
    c.sync()
    clock += HOLD_MS+1
    assertTrue(a.sync().removed > 0)
    // The second checkpoint was sealed at next8. Later edits are live deltas.
    assertEquals(4,disk.keys.count { it.startsWith("mn696-") })
    assertEquals(2,disk.keys.count { it.endsWith(".ok") })
    assertEquals(2,disk.keys.count { it.endsWith(".part") })
    b.sync()
    val fresh = Device("fresh")
    fresh.sync()
    assertEquals(listOf("next10"),fresh.read())
  }

  @Test fun interruptedCheckpointCleanupKeepsLatestVersion() = runBlocking {
    rotate()
    stopAfter=5
    assertTrue(runCatching { a.sync() }.isFailure)
    stopAfter=Int.MAX_VALUE
    assertEquals(19,a.sync().removed)
    b.sync()
    assertEquals(listOf("offline"),b.read())
  }

  @Test fun badCheckpointOrReceiptBlocksCollection() = runBlocking {
    rotate()
    for (suffix in listOf(".base",".map",".read",".cut")) {
      val name = disk.keys.single { it.endsWith(suffix) }
      val saved = disk.getValue(name)
      disk[name]=byteArrayOf(1)
      assertTrue(suffix,runCatching { a.sync() }.isFailure)
      assertEquals(24,disk.keys.count { it.startsWith("mn694-") })
      disk[name]=saved
    }
    assertEquals(24,a.sync().removed)
  }

  @Test fun noPeerNoExpirationAndLostOfflineCacheKeepsEdit() = runBlocking {
    seed()
    b.edit("old")
    clock = System.currentTimeMillis()+200*DAY696
    a.sync()
    clock += 200*DAY696
    assertEquals(0,a.sync().removed)
    assertEquals(24,disk.keys.count { it.startsWith("mn694-") })
    Device("peer").sync()
    a.sync()
    b.archive.delete()
    b.sync()
    assertEquals(listOf("old"),b.read())
  }

  @Test fun retentionBoundariesAndIndexEviction() {
    val now = HOLD_MS*1000
    val policy = Retention(now)
    repeat(8) { assertTrue(policy.keep(now-200*DAY696)) }
    assertTrue(policy.keep(now-30*DAY696))
    assertTrue(policy.keep(now-31*DAY696))
    assertFalse(policy.keep(now-32*DAY696))
    assertTrue(policy.keep(now-90*DAY696))
    assertFalse(policy.keep(now-91*DAY696))
    assertTrue(policy.keep(now+1))
    val dir = tmp.newFolder()
    val archive = File(dir,"offline.mynote").apply { writeText("keep") }
    for (i in 1..5) File(dir,i.toString().repeat(64)+".list").writeBytes(ByteArray(1000))
    assertEquals(2000L,trimIndexes(dir,2000))
    assertEquals(0L,trimIndexes(dir,0))
    assertEquals("keep",archive.readText())
  }

  @Test fun backgroundPassCollectsOnlyAfterPeerAndPreservesDeletionConflict() = runBlocking {
    seed()
    b.edit("edited-offline")
    a.repo.moveToTrash(doc.meta.id)
    a.sync()
    clock = System.currentTimeMillis()+180*DAY696
    assertEquals(8,a.sync(skip=true).versions)
    Device("new").sync()
    clock += HOLD_MS+1
    assertTrue(a.sync(skip=true).removed > 0)
    b.sync()
    val fresh = Device("fresh")
    fresh.sync()
    assertTrue("edited-offline" in fresh.read())
  }

  @Test fun delayedBranchBlocksPruningAndKeepsLatestEdit() = runBlocking {
    seed()
    val older = disk.toMap()
    clock = System.currentTimeMillis()+180*DAY696
    a.sync()
    Device("peer").sync()
    val snapshot = disk.toMap()
    disk.clear()
    disk.putAll(older)
    b.edit("late")
    b.sync()
    disk.putAll(snapshot)
    clock += HOLD_MS+1
    assertEquals(0,a.sync().removed)
    assertTrue("late" in a.read())
    assertEquals(listOf("late"),a.read())
    assertTrue(older.keys.all { it in disk })
  }

  @Test fun independentPageMergeUsesPrivateBaseAndSkipsUnchangedPdf() = runBlocking {
    seed(1)
    val bytes = ByteArray(512000) { it.toByte() }
    a.repo.getPdfFile(doc.meta.id).writeBytes(bytes)
    a.sync()
    b.sync()
    b.edit("new page two",1)
    repeat(10) { a.edit("revised$it"); a.sync() }
    clock = System.currentTimeMillis()+180*DAY696
    a.sync()
    Device("peer").sync()
    clock += HOLD_MS+1
    a.sync()
    val stats = b.sync()
    assertEquals(bytes.size.toLong(),stats.detail!!.attachments)
    assertTrue(b.last!!.receipt.sent in 1..50000)
    assertEquals(listOf("revised9"),b.read())
    assertEquals(listOf("new page two"),b.read(1))
    assertArrayEquals(bytes,b.repo.getPdfFile(doc.meta.id).readBytes())
  }

  @Test fun staleListingCannotEraseNewerWork() = runBlocking {
    rotate()
    a.sync()
    val stale = disk.toMap()
    a.edit("newer")
    a.sync()
    disk.clear()
    disk.putAll(stale)
    assertTrue(runCatching { a.sync() }.isFailure)
    assertEquals(listOf("newer"),a.read())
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
    for (d in listOf(a,b,fresh)) assertEquals(listOf("offline"),d.read())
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
