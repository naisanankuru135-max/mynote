package com.mynote.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class PdfEditPreviewCacheTest {

  @get:Rule
  val tempFolder = TemporaryFolder()

  @Test
  fun enforceLimits_evictsOldestFilesByCountAndPrunesEmptyDirs() {
    val root = tempFolder.newFolder("pdf_edit_preview")
    val nb1 = File(root, "nb1").apply { mkdirs() }
    val nb2 = File(root, "nb2").apply { mkdirs() }

    val f1 = File(nb1, "p1.pdf").apply { writeBytes(ByteArray(100)); setLastModified(1000L) }
    val f2 = File(nb2, "p2.pdf").apply { writeBytes(ByteArray(100)); setLastModified(2000L) }
    val f3 = File(nb2, "p3.pdf").apply { writeBytes(ByteArray(100)); setLastModified(3000L) }
    val f4 = File(nb2, "p4.pdf").apply { writeBytes(ByteArray(100)); setLastModified(4000L) }

    PdfEditPreviewCache.enforceLimits(root, maxFiles = 2, maxBytes = 10_000L)

    assertFalse(f1.exists())
    assertFalse(f2.exists())
    assertTrue(f3.exists())
    assertTrue(f4.exists())
    assertFalse(nb1.exists())
    assertTrue(nb2.exists())
  }

  @Test
  fun enforceLimits_evictsOldestFilesByByteCap() {
    val root = tempFolder.newFolder("pdf_edit_preview_bytes")
    val nb = File(root, "nb").apply { mkdirs() }

    val f1 = File(nb, "a.pdf").apply { writeBytes(ByteArray(600)); setLastModified(1000L) }
    val f2 = File(nb, "b.pdf").apply { writeBytes(ByteArray(600)); setLastModified(2000L) }
    val f3 = File(nb, "c.pdf").apply { writeBytes(ByteArray(600)); setLastModified(3000L) }

    PdfEditPreviewCache.enforceLimits(root, maxFiles = 30, maxBytes = 1200L)

    assertFalse(f1.exists())
    assertTrue(f2.exists())
    assertTrue(f3.exists())
    assertEquals(2, nb.listFiles()?.size)
  }
}
