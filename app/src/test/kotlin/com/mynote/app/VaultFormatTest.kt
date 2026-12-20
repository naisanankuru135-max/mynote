package com.mynote.app

import com.mynote.app.data.*
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.*

class VaultFormatTest {
  @get:Rule val temp = TemporaryFolder()
  private val a by lazy { FileNotebookRepository(temp.newFolder("phone")) }
  private val b by lazy { FileNotebookRepository(temp.newFolder("tablet")) }
  private val storage by lazy { temp.newFile() }
  private val cache by lazy { temp.newFile() }
  private val pdf = "%PDF-1.4\n".toByteArray() + ByteArray(1024*1024) { it.toByte() } + "xref\ntrailer\nstartxref\n450\n%%EOF".toByteArray()

  private suspend fun note(): NotebookMeta {
    val meta = a.createNotebook("PDF",NotebookMode.PAGED,PaperTemplate.GRID,0xff000000L)
    a.getPdfFile(meta.id).writeBytes(pdf)
    return meta
  }

  private suspend fun send(known: VaultAnchor? = null) = RandomAccessFile(storage,"rw").use {
    FileMailbox(a,VaultFile(it.channel),cache,"phone").sync(known,known == null).anchor
  }

  private suspend fun receive(source: File) = RandomAccessFile(source,"rw").use {
    FileMailbox(b,VaultFile(it.channel),temp.newFile(),"tablet").sync(null,false)
  }

  private suspend fun legacy() = RandomAccessFile(storage,"rw").use {
    VaultEngine(a,VaultFile(it.channel)).sync(null,true).anchor
  }

  @Test fun newFileHasDistinctHeaderAndPdfRoundTrips() = runBlocking {
    val doc = note()
    val first = send()
    val raw = storage.readBytes()
    assertTrue(raw.decodeToString(0,16).startsWith("MYNOTE-SYNC\n"))
    assertFalse(raw.toString(Charsets.ISO_8859_1).contains("%PDF-"))
    assertFalse(raw.toString(Charsets.ISO_8859_1).contains("startxref"))
    assertFalse(raw.toString(Charsets.ISO_8859_1).contains("%%EOF"))
    assertEquals(2,storage.revision69().head.version)
    assertEquals(first,send(first))
    assertArrayEquals(raw,storage.readBytes())
    receive(storage)
    assertArrayEquals(pdf,b.getPdfFile(doc.id).readBytes())
  }

  @Test fun oldFileContinuesToAppendWithoutConversion() = runBlocking {
    val doc = note()
    val first = legacy()
    val before = storage.readBytes()
    assertTrue(before.toString(Charsets.ISO_8859_1).contains("%PDF-"))
    a.createNotebook("追加",NotebookMode.PAGED,PaperTemplate.GRID,0xff000000L)
    send(first)
    assertEquals(1,storage.revision69().head.version)
    assertArrayEquals(before,storage.readBytes().copyOf(before.size))
    receive(storage)
    assertEquals(2,b.notebooks.first().size)
    assertArrayEquals(pdf,b.getPdfFile(doc.id).readBytes())
  }

  @Test fun conversionPreservesAllRevisionsAndLeavesOriginalUntouched() = runBlocking {
    val doc = note()
    var head = legacy()
    repeat(10) {
      a.savePageObjects(doc.id,doc.pageIds.first(),PageObjects(textBoxes = listOf(TextBoxItem(x=2f,y=3f,text="v$it"))))
      head = send(head)
    }
    val before = storage.readBytes()
    val copy = temp.newFile()
    framedCopy(storage,copy)
    assertArrayEquals(before,storage.readBytes())
    RandomAccessFile(copy,"r").use {
      val vault = VaultFile(it.channel)
      var rev = vault.revision()
      for (i in 10 downTo 0) {
        assertEquals(2,rev.head.version)
        val block = rev.head.books.getValue(doc.id).getValue("source.pdf")
        assertArrayEquals(pdf,vault.stream(block).use { input -> input.readBytes() })
        if (i > 0) rev = vault.revision(rev.head.previous) else assertEquals(0L,rev.head.previous)
      }
    }
    receive(copy)
    assertEquals("v9",b.loadPageObjects(doc.id,doc.pageIds.first()).textBoxes.single().text)
  }

  @Test fun headerCorruptionFailsBeforeImportOrWrite() = runBlocking {
    note(); send()
    RandomAccessFile(storage,"rw").use { it.seek(4095); it.write(1) }
    val broken = storage.readBytes()
    assertTrue(runCatching { receive(storage) }.isFailure)
    assertTrue(b.notebooks.first().isEmpty())
    assertArrayEquals(broken,storage.readBytes())
  }

  @Test fun damagedPdfFailsChecksum() = runBlocking {
    val doc = note(); send()
    val off = storage.revision69().head.books.getValue(doc.id).getValue("source.pdf").offset
    RandomAccessFile(storage,"rw").use { it.seek(off); it.write(0) }
    assertTrue(runCatching { receive(storage) }.isFailure)
    assertTrue(b.notebooks.first().isEmpty())
  }

  @Test fun conversionRefusesNonemptyOutputAndCorruptSource() = runBlocking {
    note(); legacy()
    val before = storage.readBytes()
    val other = temp.newFile().apply { writeText("existing") }
    assertTrue(runCatching { framedCopy(storage,other) }.isFailure)
    assertEquals("existing",other.readText())
    assertArrayEquals(before,storage.readBytes())
    RandomAccessFile(storage,"rw").use { it.write(0) }
    assertTrue(runCatching { framedCopy(storage,temp.newFile()) }.isFailure)
  }

  @Test fun interruptedFirstHeaderResumesOnlyMatchingBytes() = runBlocking {
    note()
    val ticket = send()
    val good = storage.readBytes()
    for (length in listOf(1,25,4095,4096,4100,good.size-10)) {
      storage.writeBytes(good.copyOf(length))
      RandomAccessFile(cache,"r").use { shadow ->
        RandomAccessFile(storage,"rw").use { dest ->
          assertTrue(VaultFile(dest.channel).resumePrepared(VaultFile(shadow.channel),ticket))
        }
      }
      assertArrayEquals(good,storage.readBytes())
    }
    storage.writeText("different")
    RandomAccessFile(cache,"r").use { shadow ->
      RandomAccessFile(storage,"rw").use { dest ->
        assertFalse(VaultFile(dest.channel).resumePrepared(VaultFile(shadow.channel),ticket))
      }
    }
    assertEquals("different",storage.readText())
  }

  @Test fun incrementalEditDoesNotReencodePdf() = runBlocking {
    val doc = note()
    val first = send()
    val before = storage.readBytes()
    a.savePageObjects(doc.id,doc.pageIds.first(),PageObjects(textBoxes = listOf(TextBoxItem(x=2f,y=3f,text="new"))))
    val next = send(first)
    assertTrue(next.end - first.end in 1..65536L)
    assertArrayEquals(before,storage.readBytes().copyOf(before.size))
    receive(storage)
    assertArrayEquals(pdf,b.getPdfFile(doc.id).readBytes())
  }

  @Test fun fragmentedChunksAndNonZeroBufferOffset() {
    val block = VaultBlock("test",4096,5000,true)
    val bytes = ByteArray(5009) { it.toByte() }
    val saved = bytes.clone()
    for (i in 0 until 5000 step 13) block.transform(bytes,9+i,minOf(13,5000-i))
    assertArrayEquals(saved.copyOf(9),bytes.copyOf(9))
    assertTrue((9 until 5009).all { bytes[it] != saved[it] })
    block.transform(bytes,9,5000)
    assertArrayEquals(saved,bytes)
  }
}
