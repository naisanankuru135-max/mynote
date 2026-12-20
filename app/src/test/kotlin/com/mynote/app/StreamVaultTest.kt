package com.mynote.app

import com.mynote.app.data.*
import java.io.*
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.flow.first
import org.junit.*
import org.junit.Assert.*
import org.junit.rules.TemporaryFolder

class StreamVaultTest {
  @get:Rule val temp = TemporaryFolder()
  private val a by lazy { FileNotebookRepository(temp.newFolder("A")) }
  private val b by lazy { FileNotebookRepository(temp.newFolder("B")) }
  private var file = byteArrayOf()
  private var opens = 0
  private var reads = 0
  private var onRead: (Int) -> Unit = {}
  private var limit = Int.MAX_VALUE
  private var stagedName = "A.cache"
  private val stream get() = StreamVault(temp.root,
    { onRead(++reads); file.inputStream() },
    {
      opens++
      object : ByteArrayOutputStream() {
        override fun close() {
          file = toByteArray().copyOf(minOf(size(),limit))
          if (file.size < size()) throw IOException("network lost")
        }
      }
    },staged = File(temp.root,stagedName))
  private suspend fun start(): VaultReceipt {
    a.createNotebook("数学",NotebookMode.PAGED,PaperTemplate.GRID,0xff000000L)
    return stream.exchange { FileMailbox(a,it,File(temp.root,"A.cache"),"phone").sync(null,true) }
  }

  @Test fun temporarilyMissingRetriesOnlyOpen() = runBlocking {
    var calls = 0
    val pauses = mutableListOf<Long>()
    val found = openSyncDocument(true,{}, { pauses.add(it) }) {
      when (++calls) { 1 -> throw FileNotFoundException(); 2 -> null; else -> "ok" }
    }
    assertEquals("ok",found)
    assertEquals(listOf(350L,1200L),pauses)
    assertEquals(3,calls)
  }

  @Test fun unsupportedModeDoesNotStartWriting() = runBlocking {
    var calls = 0
    val failure = runCatching {
      openSyncDocument<String>(true,{}, {}) { calls++; throw FileNotFoundException("unsupported rw") }
    }.exceptionOrNull()
    assertTrue(failure is DocumentModeProblem)
    assertEquals(3,calls)
    assertEquals(0,opens)
  }

  @Test fun revokedPermissionDoesNotRetry() = runBlocking {
    var calls = 0
    val failure = runCatching {
      openSyncDocument<String>(true,{}, {}) { calls++; throw SecurityException() }
    }.exceptionOrNull()
    assertTrue(failure is SecurityException)
    assertEquals(1,calls)
  }

  @Test fun createReceiveAcknowledgeAndNoRedundantWrites() = runBlocking {
    val initial = start()
    val before = file
    stagedName = "B.cache"
    stream.exchange { FileMailbox(b,it,File(temp.root,"B.cache"),"tablet").sync(null,false) }
    assertArrayEquals(before,file.copyOf(before.size))
    stagedName = "A.cache"
    assertEquals("数学",b.notebooks.first().single().title)
    stream.exchange {
      FileMailbox(a,it,File(temp.root,"A.cache"),"phone").sync(initial.anchor,false)
      assertEquals(listOf("tablet"),FileMail.readers(it.revision().head,"phone"))
    }
    assertEquals(2,opens)
  }

  @Test fun cannotReplaceWithoutMatchingLocalCopy() = runBlocking {
    stagedName = "wrong"
    File(temp.root,stagedName).writeText("wrong")
    assertTrue(runCatching { start() }.isFailure)
    assertEquals(0,opens)
  }

  @Test fun existingDocumentIsNeverInitialized() = runBlocking {
    file = "unrelated".toByteArray()
    assertTrue(runCatching { start() }.isFailure)
    assertEquals("unrelated",file.decodeToString())
    assertEquals(0,opens)
  }

  @Test fun changeBeforeWriteStopsUpload() = runBlocking {
    onRead = { if (it == 2) file = "new data".toByteArray() }
    assertTrue(runCatching { start() }.isFailure)
    assertEquals(0,opens)
    assertEquals("new data",file.decodeToString())
    assertEquals(1,File(temp.root,"A.cache").revision69().head.books.size)
  }

  @Test fun interruptedUploadRetainsStagedBytesAndCanResume() = runBlocking {
    limit = 17
    assertTrue(runCatching { start() }.isFailure)
    val cache = File(temp.root,"A.cache")
    val ticket = cache.revision69().anchor()
    assertArrayEquals(file,cache.readBytes().copyOf(17))
    limit = Int.MAX_VALUE
    stream.exchange { remote ->
      RandomAccessFile(cache,"r").use {
        assertTrue(remote.resumePrepared(VaultFile(it.channel),ticket))
      }
    }
    assertArrayEquals(cache.readBytes(),file)
  }

  @Test fun staleReadAfterUploadDoesNotReportSuccess() = runBlocking {
    onRead = { if (it == 3) file = byteArrayOf() }
    assertTrue(runCatching { start() }.isFailure)
    assertEquals(1,opens)
    assertEquals(1,File(temp.root,"A.cache").revision69().head.books.size)
  }
}
