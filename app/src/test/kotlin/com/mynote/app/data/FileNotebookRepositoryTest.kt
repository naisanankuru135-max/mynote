package com.mynote.app.data

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.security.MessageDigest
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class FileNotebookRepositoryTest {

  @get:Rule
  val tempFolder = TemporaryFolder()

  @Test
  fun createLoadPinLockTrashRestoreAndPermanentDeleteNotebook() = runTest {
    val repo = FileNotebookRepository(tempFolder.newFolder("mynote"))

    val created = repo.createNotebook(
      title = "微分積分ノート",
      mode = NotebookMode.PAGED,
      template = PaperTemplate.CORNELL,
      coverColorHex = 0xFF3949AB,
    )

    val list = repo.notebooks.first()
    assertEquals(1, list.size)
    assertEquals("微分積分ノート", list.first().title)

    val loadedDoc = repo.loadNotebookDocument(created.id)
    assertNotNull(loadedDoc)
    assertEquals(1, loadedDoc!!.pages.size)

    repo.togglePin(created.id)
    assertTrue(repo.notebooks.first().first().isPinned)

    repo.toggleLock(created.id)
    assertTrue(repo.notebooks.first().first().isLocked)

    repo.renameNotebook(created.id, "解析学まとめ")
    assertEquals("解析学まとめ", repo.notebooks.first().first().title)

    // Move to Trash -> Restore -> Move to Trash -> Empty Trash
    repo.moveToTrash(created.id)
    assertTrue(repo.notebooks.first().isEmpty())
    assertEquals(1, repo.trashedNotebooks.first().size)

    repo.restoreFromTrash(created.id)
    assertEquals(1, repo.notebooks.first().size)
    assertTrue(repo.trashedNotebooks.first().isEmpty())

    repo.moveToTrash(created.id)
    repo.emptyTrash()
    assertTrue(repo.trashedNotebooks.first().isEmpty())
    assertNull(repo.loadNotebookDocument(created.id))
  }

  @Test
  fun pageObjectsSettingsAndBackupZipRoundTrip() = runTest {
    val rootDir = tempFolder.newFolder("mynote_full")
    val repo = FileNotebookRepository(rootDir)
    val meta = repo.createNotebook("量子力学", NotebookMode.PAGED, PaperTemplate.GRID, 0xFF00897B)
    val doc = repo.loadNotebookDocument(meta.id)!!
    val pageId = doc.pages.first().id

    val objs = PageObjects(
      tapes = listOf(TapeItem(x = 10f, y = 20f, widthDp = 120f, heightDp = 30f)),
      textBoxes = listOf(TextBoxItem(x = 30f, y = 80f, text = "シュレーディンガー方程式")),
      tables = listOf(TableItem(x = 40f, y = 140f, rows = 2, cols = 2, cells = listOf("H", "E", "psi", "1"))),
    )
    repo.savePageObjects(meta.id, pageId, objs)

    val reloadedObjs = repo.loadPageObjects(meta.id, pageId)
    assertEquals(1, reloadedObjs.tapes.size)
    assertEquals("シュレーディンガー方程式", reloadedObjs.textBoxes.first().text)
    assertEquals(listOf("H", "E", "psi", "1"), reloadedObjs.tables.first().cells)

    val pinHash = FileNotebookRepository.hashPin("2580")
    assertTrue(pinHash.startsWith("pbkdf2$"))
    assertTrue(FileNotebookRepository.verifyPin("2580", pinHash))
    assertFalse(FileNotebookRepository.verifyPin("0000", pinHash))

    // Legacy unsalted SHA-256 compatibility
    val legacySha = MessageDigest.getInstance("SHA-256")
      .digest("1234".toByteArray(Charsets.UTF_8))
      .joinToString("") { "%02x".format(it) }
    assertTrue(FileNotebookRepository.verifyPin("1234", legacySha))

    repo.saveSettings(
      AppSettings(
        geminiApiKey = "test-secret-key",
        pinHashSha256 = pinHash,
        syncSmartInversionWithOs = true,
        stylusOnlyDrawing = true,
      ),
    )
    // API key must NOT be written in plaintext inside settings.json
    val rawSettingsJson = File(rootDir, "settings.json").readText()
    assertFalse(rawSettingsJson.contains("test-secret-key"))

    val loadedSettings = repo.loadSettings()
    assertEquals("test-secret-key", loadedSettings.geminiApiKey)
    assertEquals(pinHash, loadedSettings.pinHashSha256)
    assertTrue(loadedSettings.syncSmartInversionWithOs)
    assertTrue(loadedSettings.stylusOnlyDrawing)

    // Export and import backup ZIP
    val zipBytes = ByteArrayOutputStream().use { out ->
      repo.exportBackupZip(meta.id, out)
      out.toByteArray()
    }
    val imported = ByteArrayInputStream(zipBytes).use { input ->
      repo.importBackupZip(input)
    }
    assertNotNull(imported)
    assertNotEquals(meta.id, imported!!.id)
    assertEquals("量子力学", imported.title)
    assertEquals(2, repo.notebooks.first().size)
  }

  @Test
  fun importBackupZip_blocksZipSlipEntries() = runTest {
    val rootDir = tempFolder.newFolder("mynote_zipslip")
    val repo = FileNotebookRepository(rootDir)
    val evilZip = ByteArrayOutputStream().use { bos ->
      ZipOutputStream(bos).use { zos ->
        zos.putNextEntry(ZipEntry("../escaped.txt"))
        zos.write("malicious".toByteArray())
        zos.closeEntry()
      }
      bos.toByteArray()
    }
    val result = repo.importBackupZip(ByteArrayInputStream(evilZip))
    assertNull(result)
    assertFalse(File(rootDir, "escaped.txt").exists())
  }

  @Test
  fun importBackupZip_rejectsTooManyEntriesZipBomb() = runTest {
    val rootDir = tempFolder.newFolder("mynote_zipbomb")
    val repo = FileNotebookRepository(rootDir)
    val bombZip = ByteArrayOutputStream().use { bos ->
      ZipOutputStream(bos).use { zos ->
        for (i in 0..FileNotebookRepository.MAX_ZIP_ENTRIES) {
          zos.putNextEntry(ZipEntry("pages/p_$i.json"))
          zos.write("{}".toByteArray())
          zos.closeEntry()
        }
      }
      bos.toByteArray()
    }
    val result = repo.importBackupZip(ByteArrayInputStream(bombZip))
    assertNull(result)
    assertTrue(repo.notebooks.first().isEmpty())
  }

  @Test
  fun getAudioFile_sanitizesPathTraversal() = runTest {
    val rootDir = tempFolder.newFolder("mynote_audio_san")
    val repo = FileNotebookRepository(rootDir)
    val meta = repo.createNotebook("Audio Test", NotebookMode.PAGED, PaperTemplate.BLANK, 0xFF3949AB)

    val audioFile = repo.getAudioFile(meta.id, "../../evil.m4a")
    assertEquals("evil.m4a", audioFile.name)
    assertEquals("audio", audioFile.parentFile?.name)
    assertFalse(File(rootDir, "evil.m4a").exists())

    val invalidRejected = try {
      repo.getAudioFile(meta.id, "..")
      false
    } catch (_: IllegalArgumentException) {
      true
    }
    assertTrue(invalidRejected)
  }

  @Test
  fun saveAndLoadPenBox_persistsCustomizations() = runTest {
    val repo = FileNotebookRepository(tempFolder.newFolder("mynote_penbox"))
    val defaults = repo.loadPenBox()
    assertEquals(16, defaults.size)

    val modified = defaults.toMutableList().apply {
      set(0, defaults[0].copy(colorHex = 0xFFFF5722, sizeDp = 4.5f))
    }
    repo.savePenBox(modified)

    val reloaded = repo.loadPenBox()
    assertEquals(0xFFFF5722, reloaded[0].colorHex)
    assertEquals(4.5f, reloaded[0].sizeDp, 0.01f)
  }
}
