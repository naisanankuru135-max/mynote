package com.mynote.app

import com.mynote.app.data.*
import java.io.*
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.*
import org.junit.Assert.*
import org.junit.rules.TemporaryFolder

class FileMailboxTest {
  @get:Rule val temp = TemporaryFolder()

  private inner class Device(val name: String) {
    val repo = FileNotebookRepository(temp.newFolder(name))
    val local = temp.newFile()
    val cache = File(temp.root,name+".cache")
    var anchor: VaultAnchor? = null
    suspend fun sync(create: Boolean = false,replay: Boolean = false,guard: () -> Unit = {}): VaultReceipt {
      val result = RandomAccessFile(local,"rw").use { raf ->
        val lock = requireNotNull(raf.channel.tryLock())
        try { FileMailbox(repo,VaultFile(raf.channel),cache,name,guard).sync(anchor,create,replay) }
        finally { lock.release() }
      }
      assertEquals(local.revision69().anchor(),result.anchor)
      assertEquals(cache.revision69().anchor(),result.anchor)
      anchor = result.anchor
      return result
    }
    suspend fun write(doc: NotebookDocument, i: Int,text: String) {
      repo.savePageObjects(doc.meta.id,doc.pages[i].id,PageObjects(textBoxes = listOf(TextBoxItem(x=2f,y=8f,text=text))))
    }
    suspend fun read(doc: NotebookDocument, i: Int) =
      repo.loadPageObjects(doc.meta.id,doc.pages[i].id).textBoxes.single().text
    fun readers() = FileMail.readers(local.revision69().head,name)
    fun deliver(to: Device) { local.copyTo(to.local,true) }
  }
  private val a by lazy { Device("phone") }
  private val b by lazy { Device("tablet") }
  private suspend fun start(): NotebookDocument {
    val meta = a.repo.createNotebook("数学",NotebookMode.PAGED,PaperTemplate.GRID,0xff000000L)
    val first = requireNotNull(a.repo.loadNotebookDocument(meta.id))
    val doc = first.copy(pages = first.pages + PageMeta())
    a.repo.saveNotebookDocument(doc)
    a.write(doc,0,"initial"); a.write(doc,1,"initial")
    a.sync(true)
    return doc
  }
  private suspend fun ready(): NotebookDocument {
    val doc = start()
    a.deliver(b); b.sync(); b.deliver(a); a.sync()
    assertEquals(listOf(b.name),a.readers())
    return doc
  }

  @Test fun ackOnlyAfterDeliveryAndNoEcho() = runBlocking {
    val doc = ready()
    a.write(doc,0,"next"); a.sync()
    repeat(3) { a.sync(); b.sync() }
    assertEquals(emptyList<String>(),a.readers())
    assertEquals("initial",b.read(doc,0))
    a.deliver(b); b.sync()
    assertEquals("next",b.read(doc,0))
    assertEquals(emptyList<String>(),a.readers())
    b.deliver(a); a.sync()
    val size = a.local.length()
    repeat(5) { a.deliver(b); b.sync(); b.deliver(a); a.sync() }
    assertEquals(size,a.local.length())
    assertEquals(listOf(b.name),a.readers())
  }

  @Test fun independentRecipientsAndNoSelfConfirmation() = runBlocking {
    ready()
    val c = Device("third")
    a.deliver(c); c.sync(); c.deliver(a); a.sync()
    assertEquals(setOf("tablet","third"),a.readers()!!.toSet())
    assertNull(c.readers())
  }

  private suspend fun race(samePage: Boolean,phoneLast: Boolean) {
    val doc = ready()
    val page = if (samePage) 0 else 1
    a.write(doc,0,"A")
    kotlinx.coroutines.delay(32)
    b.write(doc,page,"B")
    a.sync(); b.sync()
    val winner = if (phoneLast) a else b
    val loser = if (phoneLast) b else a
    val pending = loser.cache.readBytes()
    winner.deliver(loser)
    val report = loser.sync()
    assertEquals(if (samePage) 1 else 0,report.conflicts)
    assertArrayEquals(pending,FileMailbox.protectedCopies(loser.cache).single().readBytes())
    repeat(3) { loser.deliver(winner); winner.sync(); winner.deliver(loser); loser.sync() }
    assertEquals(listOf("tablet"),a.readers())
    assertEquals(listOf("phone"),b.readers())
    for (d in listOf(a,b)) {
      val books = d.repo.notebooks.first().map { requireNotNull(d.repo.loadNotebookDocument(it.id)) }
      assertEquals(1,books.size)
      if (!samePage) assertTrue(books.any { d.read(it,0) == "A" })
      assertTrue(books.any { d.read(it,page) == "B" })
    }
  }
  @Test fun phoneLastSamePage() = runBlocking { race(true,true) }
  @Test fun tabletLastSamePage() = runBlocking { race(true,false) }
  @Test fun phoneLastDifferentPages() = runBlocking { race(false,true) }
  @Test fun tabletLastDifferentPages() = runBlocking { race(false,false) }

  @Test fun verifiedRollbackResendsUnacknowledgedEdits() = runBlocking {
    val doc = ready()
    val old = a.local.readBytes()
    a.write(doc,0,"pending"); a.sync()
    a.local.writeBytes(old)
    assertTrue(runCatching { a.sync() }.isFailure)
    assertArrayEquals(old,a.local.readBytes())
    a.sync(replay = true)
    assertArrayEquals(old,a.local.readBytes().copyOf(old.size))
    a.deliver(b); b.sync(); b.deliver(a); a.sync()
    assertEquals("pending",b.read(doc,0))
    assertEquals(listOf("tablet"),a.readers())
  }

  @Test fun rollbackOfAcknowledgedEditionNeverRewrites() = runBlocking {
    val doc = start()
    val old = a.local.readBytes()
    a.deliver(b); b.sync(); b.deliver(a); a.sync()
    a.local.writeBytes(old)
    assertTrue(runCatching { a.sync(replay=true) }.isFailure)
    assertEquals("initial",a.read(doc,0))
    assertArrayEquals(old,a.local.readBytes())
  }

  @Test fun interruptedReceiveDoesNotConfirm() = runBlocking {
    start()
    a.deliver(b)
    val before = b.local.readBytes()
    assertTrue(runCatching { b.sync { throw IOException("paused") } }.isFailure)
    assertArrayEquals(before,b.local.readBytes())
    assertTrue(a.readers()!!.isEmpty())
  }

  @Test fun independentDeleteAndEditKeepEditedCopy() = runBlocking {
    val doc = ready()
    a.repo.moveToTrash(doc.meta.id); a.sync()
    b.write(doc,0,"offline"); b.sync()
    a.deliver(b); b.sync(); b.deliver(a); a.sync()
    val copy = a.repo.notebooks.first().single()
    assertNotEquals(doc.meta.id,copy.id)
    assertEquals("offline",a.read(requireNotNull(a.repo.loadNotebookDocument(copy.id)),0))
  }

  @Test fun retainedVersionIsIndependentOfLaterAppends() = runBlocking {
    val doc = start()
    val before = a.cache.readBytes()
    FileMailbox.protect(a.cache,a.name)
    a.write(doc,0,"later")
    a.sync()
    assertArrayEquals(before,FileMailbox.protectedCopies(a.cache).single().readBytes())
    assertEquals("later",a.read(doc,0))
  }

  @Test fun receiptPreparationFailureIsSafeToRetry() = runBlocking {
    val doc = start()
    a.deliver(b)
    val before = b.local.readBytes()
    var reached = false
    RandomAccessFile(b.local,"rw").use {
      val mailbox = FileMailbox(b.repo,VaultFile(it.channel),b.cache,b.name)
      val failure = runCatching { mailbox.sync(null,false) {
        reached = true
        throw IOException("ticket storage full")
      } }
      assertTrue(failure.isFailure && reached)
    }
    assertArrayEquals(before,b.local.readBytes())
    assertArrayEquals(before,b.cache.readBytes())
    assertEquals("initial",b.read(doc,0))
    b.sync(); b.deliver(a); a.sync()
    assertEquals(listOf(b.name),a.readers())
    assertEquals(1,b.repo.notebooks.first().size)
  }

  @Test fun unrelatedDocumentDoesNotReplacePendingCopy() = runBlocking {
    val doc = start()
    val before = a.cache.readBytes()
    b.repo.createNotebook("別",NotebookMode.PAGED,PaperTemplate.GRID,0xff000000L)
    b.sync(true)
    b.deliver(a)
    assertTrue(runCatching { a.sync(replay = true) }.isFailure)
    assertArrayEquals(before,a.cache.readBytes())
    assertArrayEquals(b.local.readBytes(),a.local.readBytes())
    assertEquals("initial",a.read(doc,0))
  }

  @Test fun pendingCopySurvivesLocalUnlinkAndCanBeRestored() = runBlocking {
    val doc = start()
    FileMailbox.protect(a.cache,a.name)
    val saved = FileMailbox.protectedCopies(a.cache).single()
    assertTrue(a.cache.delete())
    RandomAccessFile(saved,"r").use {
      val file = VaultFile(it.channel)
      assertEquals(1,VaultEngine(b.repo,file).restore(file.revision()))
    }
    assertEquals("initial",b.read(requireNotNull(b.repo.loadNotebookDocument(b.repo.notebooks.first().single().id)),0))
    assertEquals("initial",a.read(doc,0))
  }
}
