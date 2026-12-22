package com.mynote.app

import com.mynote.app.data.*
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.*

class SingleFileSyncTest {
  @get:Rule val temp = TemporaryFolder()
  private val a by lazy { FileNotebookRepository(temp.newFolder("a")) }
  private val b by lazy { FileNotebookRepository(temp.newFolder("b")) }
  private val vault by lazy { temp.newFile("MyNote.mynote") }
  private val links = mutableMapOf<FileNotebookRepository,VaultAnchor>()
  private suspend fun sync(repo: FileNotebookRepository, create: Boolean = false) =
    RandomAccessFile(vault,"rw").use {
      VaultEngine(repo,VaultFile(it.channel)).sync(links[repo], create).also { result -> links[repo] = result.anchor }
    }
  private suspend fun book(): NotebookDocument {
    val meta = a.createNotebook("数学",NotebookMode.PAGED,PaperTemplate.GRID,0xff000000L)
    val first = requireNotNull(a.loadNotebookDocument(meta.id))
    a.saveNotebookDocument(first.copy(pages = first.pages + PageMeta()))
    return requireNotNull(a.loadNotebookDocument(meta.id))
  }
  private suspend fun FileNotebookRepository.put(doc: NotebookDocument, i: Int, txt: String) {
    savePageObjects(doc.meta.id,doc.pages[i].id,PageObjects(textBoxes = listOf(TextBoxItem(x=2f,y=8f,text=txt))))
  }
  private suspend fun FileNotebookRepository.read(doc: NotebookDocument, i: Int) =
    loadPageObjects(doc.meta.id,doc.pages[i].id).textBoxes.single().text

  @Test fun privateShadowSupportsOfflineRecoveryAndOnlyCopiesNewBytes() = runBlocking {
    val doc = book()
    val localA = temp.newFile()
    val localB = temp.newFile()
    suspend fun FileNotebookRepository.exchange(cache: File, create: Boolean = false): VaultReceipt =
      RandomAccessFile(vault,"rw").use {
        val result = VaultEngine(this,VaultFile(it.channel)).sync(links[this],create,cache)
        links[this] = result.anchor
        result
      }
    a.put(doc,0,"v1")
    val first = a.exchange(localA,true)
    assertArrayEquals(vault.readBytes(),localA.readBytes())
    b.exchange(localB)
    b.put(doc,0,"v2")
    b.exchange(localB)
    a.exchange(localA)
    assertArrayEquals(vault.readBytes(),localA.readBytes())
    assertEquals("v2",a.read(doc,0))
    vault.delete()
    RandomAccessFile(localA,"r").use {
      val offline = VaultFile(it.channel)
      assertEquals(1,VaultEngine(a,offline).restore(offline.revision(first.anchor.end)))
    }
    val copy = a.notebooks.first().single { it.title.startsWith("復元・") }
    assertEquals("v1",a.read(requireNotNull(a.loadNotebookDocument(copy.id)),0))
    assertEquals("v2",a.read(doc,0))
  }

  @Test fun failuresDuringStagingNeverOverwriteTheSharedFile() = runBlocking {
    val doc = book()
    sync(a,true)
    val original = vault.readBytes()
    val blocked = temp.newFolder()
    a.put(doc,0,"kept")
    RandomAccessFile(vault,"rw").use {
      val engine = VaultEngine(a,VaultFile(it.channel))
      assertTrue(runCatching { engine.sync(links[a],backup=blocked) }.isFailure)
    }
    assertArrayEquals(original,vault.readBytes())
    assertEquals("kept",a.read(doc,0))
  }

  @Test fun twoIndependentLibrariesDoNotDropEachOthersBooks() = runBlocking {
    val first = book()
    val second = b.createNotebook("英語",NotebookMode.PAGED,PaperTemplate.GRID,1L)
    sync(a,true)
    sync(b)
    sync(a)
    for (repo in listOf(a,b)) assertEquals(setOf(first.meta.id,second.id),repo.notebooks.first().map { it.id }.toSet())
  }

  @Test fun invalidNamesAndBadManifestsAreNotImported() = runBlocking {
    val doc = book()
    sync(a,true)
    RandomAccessFile(vault,"rw").use {
      val file = VaultFile(it.channel)
      val prior = file.revision()
      val files = prior.head.books.getValue(doc.meta.id)
      val bad = prior.head.copy(previous = prior.end,books=mapOf(doc.meta.id to
        (files + ("../../outside" to files.getValue("meta.json")))))
      assertTrue(runCatching { file.append(prior,bad,emptyMap()) }.isFailure)
      assertTrue(runCatching { sync(b) }.isFailure)
    }
    assertTrue(b.notebooks.first().isEmpty())
  }

  @Test fun simultaneousPageAndNotebookTitleChangesMerge() = runBlocking {
    val doc = book()
    sync(a,true)
    sync(b)
    a.renameNotebook(doc.meta.id,"新しいタイトル")
    b.put(doc,1,"new")
    sync(a)
    sync(b)
    sync(a)
    assertEquals("新しいタイトル",b.notebooks.first().single().title)
    assertEquals("new",a.read(doc,1))
  }

  @Test fun preserveByteExactInkAndMediaWhenPagesDiffer() = runBlocking {
    val doc = book()
    val image = a.getMediaFile(doc.meta.id,"photo.jpg")
    val sound = a.getAudioFile(doc.meta.id,"voice.m4a")
    val strokes = File(a.getNotebookDir(doc.meta.id),"pages/${doc.pages.first().id}/layers/ink.json")
    strokes.parentFile!!.mkdirs()
    image.writeBytes(ByteArray(70000) { it.toByte() })
    sound.writeBytes(ByteArray(130000) { (it+1).toByte() })
    strokes.writeText("{\"strokes\":[]}")
    sync(a,true)
    sync(b)
    b.put(doc,1,"test")
    sync(b)
    sync(a)
    assertArrayEquals(image.readBytes(),b.getMediaFile(doc.meta.id,image.name).readBytes())
    assertArrayEquals(sound.readBytes(),b.getAudioFile(doc.meta.id,sound.name).readBytes())
    assertArrayEquals(strokes.readBytes(),File(b.getNotebookDir(doc.meta.id),strokes.relativeTo(a.getNotebookDir(doc.meta.id)).path).readBytes())
  }

  @Test fun interruptedPublicationResumesOnlyIdenticalPrefixes() = runBlocking {
    val doc = book()
    val cache = temp.newFile()
    val first = sync(a,true)
    a.put(doc,0,"pending")
    val committed = RandomAccessFile(vault,"rw").use {
      VaultEngine(a,VaultFile(it.channel)).sync(first.anchor,backup = cache)
    }
    val full = cache.readBytes()
    for (n in listOf(first.anchor.end,first.anchor.end+4,committed.anchor.end-12,committed.anchor.end-1)) {
      RandomAccessFile(vault,"rw").use { raf ->
        raf.setLength(n)
        RandomAccessFile(cache,"r").use {
          assertTrue(VaultFile(raf.channel).resumePrepared(VaultFile(it.channel),committed.anchor))
        }
      }
      assertArrayEquals(full,vault.readBytes())
    }
    RandomAccessFile(vault,"rw").use { raf ->
      raf.setLength(first.anchor.end+4)
      raf.seek(first.anchor.end)
      raf.writeInt(321)
      val bytes = vault.readBytes()
      RandomAccessFile(cache,"r").use {
        assertFalse(VaultFile(raf.channel).resumePrepared(VaultFile(it.channel),committed.anchor))
      }
      assertArrayEquals(bytes,vault.readBytes())
    }
  }

  @Test fun firstUploadCanResumeAfterFailureWithoutTruncation() = runBlocking {
    book()
    val cache = temp.newFile()
    var ticket: VaultAnchor? = null
    RandomAccessFile(vault,"rw").use {
      VaultEngine(a,VaultFile(it.channel)).sync(null,true,cache) { anchor -> ticket = anchor }
      it.setLength(10)
      val remote = VaultFile(it.channel)
      RandomAccessFile(cache,"r").use { saved ->
        assertTrue(remote.resumePrepared(VaultFile(saved.channel),requireNotNull(ticket)))
      }
    }
    assertArrayEquals(cache.readBytes(),vault.readBytes())
  }

  @Test fun uncommittedLocalDirectorySwapIsRolledBackOnRestart() = runBlocking {
    val root = temp.newFolder()
    val repo = FileNotebookRepository(root)
    val note = repo.createNotebook("前の版",NotebookMode.PAGED,PaperTemplate.GRID,0xff000000L)
    val pending = File(root,"vault-rollback")
    File(pending,"books").mkdirs()
    for (name in listOf("index.json","index.recovery.json")) File(root,name).copyTo(File(pending,name))
    File(pending,"pending").writeText(note.id)
    assertTrue(repo.getNotebookDir(note.id).renameTo(File(pending,"books/" + note.id)))
    File(root,"index.json").writeText("[]")
    val reopened = FileNotebookRepository(root)
    reopened.refreshNotebooks()
    assertEquals("前の版",reopened.loadNotebookDocument(note.id)?.meta?.title)
    assertEquals(note.id,reopened.notebooks.first().single().id)
  }

  @Test fun staleProviderSnapshotCannotDiscardTheNewerLocalHistory() = runBlocking {
    val doc = book()
    val cache = temp.newFile()
    val old = sync(a,true)
    val stale = vault.readBytes()
    a.put(doc,0,"recent")
    val latest = RandomAccessFile(vault,"rw").use { VaultEngine(a,VaultFile(it.channel)).sync(old.anchor,backup=cache) }
    val saved = cache.readBytes()
    vault.writeBytes(stale)
    RandomAccessFile(vault,"rw").use {
      val result = runCatching { VaultEngine(a,VaultFile(it.channel)).sync(latest.anchor,backup=cache) }
      assertTrue(result.exceptionOrNull() is VaultProblem)
    }
    assertArrayEquals(stale,vault.readBytes())
    assertArrayEquals(saved,cache.readBytes())
    assertEquals("recent",a.read(doc,0))
  }

  @Test fun retryAfterPublishBeforeInstallDoesNotMultiplyConflictCopies() = runBlocking {
    val doc = book()
    sync(a,true)
    val old = sync(b)
    a.put(doc,0,"remote")
    kotlinx.coroutines.delay(32)
    b.put(doc,0,"local")
    sync(a)
    RandomAccessFile(vault,"rw").use {
      val file = VaultFile(it.channel)
      val current = file.revision()
      val plan = VaultPlanner(file,b.vaultShelf(),current,file.revision(old.anchor.end)).plan()
      file.append(current,plan.next,plan.sources)
    }
    sync(b)
    val notes = b.notebooks.first()
    assertEquals(1,notes.size)
      assertEquals(setOf("local"),notes.map { b.read(requireNotNull(b.loadNotebookDocument(it.id)),0) }.toSet())
  }

  @Test fun lateOfflineWritersWithSeparateProviderSnapshotsKeepNewerEdit() = runBlocking {
    val doc = book()
    sync(a,true)
    sync(b)
    val base = vault.readBytes()
    a.put(doc,0,"alpha")
    kotlinx.coroutines.delay(32)
    b.put(doc,0,"bravo")
    sync(a)
    vault.writeBytes(base)
    sync(b)
    assertEquals(1,sync(a).conflicts)
    sync(b)
    val all = b.notebooks.first()
    assertEquals(1,all.size)
      assertEquals(setOf("bravo"),all.map { b.read(requireNotNull(b.loadNotebookDocument(it.id)),0) }.toSet())
  }

  @Test fun changedPageOnlyAndNoOpDoNotReuploadPdf() = runBlocking {
    val doc = book()
    val bytes = ByteArray(1024*1024) { it.toByte() }
    a.getPdfFile(doc.meta.id).writeBytes(bytes)
    a.put(doc,0,"one")
    sync(a,true)
    sync(b)
    assertArrayEquals(bytes,b.getPdfFile(doc.meta.id).readBytes())
    val original = vault.readBytes()
    assertEquals(0L,sync(a).sent)
    assertEquals(0L,sync(b).sent)
    assertArrayEquals(original,vault.readBytes())
    a.put(doc,0,"two")
    val edit = sync(a)
    assertTrue(edit.sent in 1..65536L)
    assertArrayEquals(original,vault.readBytes().copyOf(original.size))
    sync(b)
    assertEquals("two",b.read(doc,0))
  }

  @Test fun independentPageEditsMergeInEitherDirection() = runBlocking {
    val doc = book()
    sync(a,true)
    sync(b)
    a.put(doc,0,"a0")
    b.put(doc,1,"b1")
    sync(b)
    assertEquals(0,sync(a).conflicts)
    sync(b)
    for (repo in listOf(a,b)) {
      assertEquals("a0",repo.read(doc,0))
      assertEquals("b1",repo.read(doc,1))
      assertEquals(0L,sync(repo).sent)
    }
  }

  @Test fun samePageEditsKeepNewestAndDoNotDuplicateOnRetry() = runBlocking {
    val doc = book()
    sync(a,true)
    sync(b)
    a.put(doc,0,"a")
    kotlinx.coroutines.delay(32)
    b.put(doc,0,"b")
    sync(a)
    assertEquals(1,sync(b).conflicts)
    sync(a)
    for (repo in listOf(a,b)) {
      val books = repo.notebooks.first()
      assertEquals(1,books.size)
      assertEquals(setOf("b"), books.map { repo.read(requireNotNull(repo.loadNotebookDocument(it.id)),0) }.toSet())
      assertEquals(0L,sync(repo).sent)
    }
  }

  @Test fun deleteAgainstConcurrentEditPreservesEditAsCopy() = runBlocking {
    val doc = book()
    sync(a,true)
    sync(b)
    a.moveToTrash(doc.meta.id)
    b.put(doc,0,"edited")
    sync(a)
    assertEquals(1,sync(b).conflicts)
    sync(a)
    val copy = a.notebooks.first().single()
    assertNotEquals(doc.meta.id,copy.id)
    assertEquals("edited",a.read(requireNotNull(a.loadNotebookDocument(copy.id)),0))
  }

  @Test fun oldOfflineEditAndLaterViewingCannotDefeatNewerEdit() = runBlocking {
    val doc = book()
    sync(a,true)
    sync(b)
    b.put(doc,0,"older")
    kotlinx.coroutines.delay(32)
    a.put(doc,0,"newer")
    sync(a)
    kotlinx.coroutines.delay(32)
    b.flushPageObjects(doc.meta.id,doc.pages.first().id,b.loadPageObjects(doc.meta.id,doc.pages.first().id))
    b.flushPageObjects(doc.meta.id,doc.pages.last().id,PageObjects())
    b.saveNotebookDocument(b.loadNotebookDocument(doc.meta.id)!!.let { it.copy(meta=it.meta.copy(lastZoom=3f)) })
    sync(b)
    sync(a)
    for (device in listOf(a,b)) {
      assertEquals(doc.meta.id, device.notebooks.first().single().id)
      assertEquals("newer",device.read(doc,0))
    }
  }

  @Test fun samePageResolutionKeepsIndependentPageFromOlderBook() = runBlocking {
    val doc=book()
    sync(a,true)
    sync(b)
    b.put(doc,0,"old")
    b.put(doc,1,"independent")
    kotlinx.coroutines.delay(32)
    a.put(doc,0,"new")
    sync(a)
    assertEquals(1,sync(b).conflicts)
    sync(a)
    for(repo in listOf(a,b)) {
      assertEquals(doc.meta.id,repo.notebooks.first().single().id)
      assertEquals("new",repo.read(doc,0))
      assertEquals("independent",repo.read(doc,1))
      assertEquals(0L,sync(repo).sent)
    }
  }

  @Test fun trashAndRestoreRoundTrip() = runBlocking {
    val doc = book()
    sync(a,true)
    sync(b)
    b.moveToTrash(doc.meta.id)
    sync(b)
    sync(a)
    assertTrue(a.notebooks.first().isEmpty())
    a.restoreFromTrash(doc.meta.id)
    sync(a)
    sync(b)
    assertEquals(doc.meta.id,b.notebooks.first().single().id)
  }

  @Test fun creationRefusesNonEmptyAndOpeningRefusesUnknownContent() = runBlocking {
    book()
    vault.writeText("existing personal data")
    for (create in listOf(true,false)) {
      assertTrue(runCatching { sync(a,create) }.isFailure)
      assertEquals("existing personal data",vault.readText())
    }
  }

  @Test fun truncatedCommitRecoversPreviousGenerationWithoutRewritingSource() = runBlocking {
    val doc = book()
    a.put(doc,0,"before")
    val previous = sync(a,true)
    a.put(doc,0,"after")
    sync(a)
    RandomAccessFile(vault,"rw").use { it.setLength(it.length()-12) }
    val damaged = vault.readBytes()
    assertTrue(runCatching { sync(b) }.isFailure)
    RandomAccessFile(vault,"r").use {
      val archive = VaultFile(it.channel)
      val rev = archive.recoverLatest()
      assertEquals(previous.anchor,rev.anchor())
      assertEquals(1,VaultEngine(b,archive).restore(rev))
    }
    assertArrayEquals(damaged,vault.readBytes())
    val restored = requireNotNull(b.loadNotebookDocument(b.notebooks.first().single().id))
    assertEquals("before",b.read(restored,0))
  }

  @Test fun corruptionDoesNotReplaceLocalPages() = runBlocking {
    val doc = book()
    a.put(doc,0,"safe")
    sync(a,true)
    sync(b)
    a.put(doc,0,"bad")
    sync(a)
    RandomAccessFile(vault,"rw").use {
      val part = VaultFile(it.channel).revision().head.books.getValue(doc.meta.id).entries.first { e -> e.key.endsWith("objects.json") }
      it.seek(part.value.offset)
      it.write(0)
    }
    assertTrue(runCatching { sync(b) }.isFailure)
    assertEquals("safe",b.read(doc,0))
  }

  @Test fun staleWriterCannotAppendAfterAnotherCommit() = runBlocking {
    val doc = book()
    sync(a,true)
    sync(b)
    RandomAccessFile(vault,"rw").use {
      val file = VaultFile(it.channel)
      val old = file.revision()
      b.put(doc,0,"late")
      val plan = VaultPlanner(file,b.vaultShelf(),old,old).plan()
      a.put(doc,0,"winner")
      sync(a)
      val bytes = vault.readBytes()
      assertTrue(runCatching { file.append(old,plan.next,plan.sources) }.isFailure)
      assertArrayEquals(bytes,vault.readBytes())
      assertEquals(1,sync(b).conflicts)
    }
  }

  @Test fun switchingToUnrelatedFileNeverMixesLibraries() = runBlocking {
    book()
    sync(a,true)
    val other = temp.newFile()
    RandomAccessFile(other,"rw").use { VaultEngine(b,VaultFile(it.channel)).sync(null,true) }
    other.copyTo(vault,overwrite = true)
    assertTrue(runCatching { sync(a) }.isFailure)
    assertArrayEquals(other.readBytes(),vault.readBytes())
  }

  @Test fun cancelledLocalApplyLeavesLatestEditsUntouched() = runBlocking {
    val doc = book()
    val shelf = a.vaultShelf()
    val plan = VaultPlan(VaultHead(),emptyMap(),emptySet(),setOf(doc.meta.id),0,true)
    a.put(doc,0,"unsent")
    assertTrue(runCatching { a.applyVault(shelf,plan,temp.newFolder(),emptyList()) {} }.isFailure)
    assertEquals("unsent",a.read(doc,0))
    assertEquals(1,a.notebooks.first().size)
  }
}
