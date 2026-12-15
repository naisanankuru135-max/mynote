package com.mynote.app.data

import com.mynote.app.ui.editor.reviewBlocks
import java.io.File
import java.io.IOException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class V51RegressionTest {
  @get:Rule val temp = TemporaryFolder()

  private suspend fun FileNotebookRepository.add(title: String) =
    createNotebook(title, NotebookMode.PAGED, PaperTemplate.GRID, 0xFF123456L)

  @Test fun interruptedWriteAndBrokenIndexRecoverWithoutRevivingTrash() = runTest {
    val dir = temp.newFolder()
    val repo = FileNotebookRepository(dir)
    val first = repo.add("一")
    val second = repo.add("二")
    repo.moveToTrash(first.id)
    File(dir, "index.json.unfinished.tmp").writeText("[")
    File(dir, "index.json").writeText("{broken")
    val restarted = FileNotebookRepository(dir)
    restarted.refreshNotebooks()
    assertEquals(listOf(second.id), restarted.notebooks.first().map { it.id })
    assertEquals(listOf(first.id), restarted.trashedNotebooks.first().map { it.id })
    assertEquals(File(dir, "index.recovery.json").readText(), File(dir, "index.json").readText())
  }

  @Test fun bothIndexesUnreadableDoNotOverwriteExistingData() = runTest {
    val dir = temp.newFolder()
    val repo = FileNotebookRepository(dir)
    val id = repo.add("保持").id
    File(dir, "index.json").writeText("{")
    File(dir, "index.recovery.json").writeText("[")
    try {
      repo.refreshNotebooks()
      fail("Expected read failure")
    } catch (_: IOException) {
      assertEquals("{", File(dir, "index.json").readText())
      assertNotNull(repo.loadNotebookDocument(id))
    }
  }

  @Test fun handwritingAndTitleMatchAcrossMixedScriptsAndSpaces() = runTest {
    val repo = FileNotebookRepository(temp.newFolder())
    val meta = repo.add("数学Ａ")
    val doc = requireNotNull(repo.loadNotebookDocument(meta.id))
    repo.saveNotebookDocument(doc.copy(pages = listOf(doc.pages.first().copy(
      recognizedHandwritingText = "第２章　ﾍﾞｸﾄﾙの内積"))))
    assertEquals(setOf(meta.id), repo.findMatchingNotebookIds("ベクトル　数学a ２章"))
    assertTrue(repo.findMatchingNotebookIds("ベクトル 化学").isEmpty())
    repo.toggleLock(meta.id)
    assertTrue(repo.findMatchingNotebookIds("内積").isEmpty())
  }

  @Test fun interruptedSyncRestoresMovedDirectory() = runTest {
    val dir = temp.newFolder()
    val id = FileNotebookRepository(dir).add("途中").id
    val hold = File(dir, "sync-rollback").apply { mkdirs() }
    assertTrue(File(dir, "notebooks/$id").renameTo(File(hold, id)))
    val restarted = FileNotebookRepository(dir)
    restarted.refreshNotebooks()
    assertEquals("途中", restarted.loadNotebookDocument(id)?.meta?.title)
  }

  @Test fun remoteReplacementAndDeletionKeepEditedLocalVersionRestorable() = runTest {
    for (delete in listOf(false, true)) {
      val local = FileNotebookRepository(temp.newFolder())
      val other = FileNotebookRepository(temp.newFolder())
      val id = local.add("原本").id
      local.add("他のノート")
      suspend fun FileNotebookRepository.snapshot() =
        java.io.ByteArrayOutputStream().also { exportAllNotebooksZip(it) }.toByteArray().inputStream()
      other.mergeBackupOrBundleZip(local.snapshot())
      suspend fun FileNotebookRepository.rename(title: String) {
        val doc = requireNotNull(loadNotebookDocument(id))
        Thread.sleep(25)
        saveNotebookDocument(doc.copy(meta = doc.meta.copy(title = title)))
      }
      local.rename("端末")
      if (delete) other.deletePermanently(id) else other.rename("別端末")
      val report = local.mergeBackupOrBundleZip(other.snapshot())
      assertEquals(1, report.savedLocalCopies)
      val copy = local.trashedNotebooks.first().single()
      assertNotEquals(id, copy.id)
      assertEquals(if (delete) null else "別端末", local.loadNotebookDocument(id)?.meta?.title)
      local.restoreFromTrash(copy.id)
      assertEquals("同期前・端末", local.loadNotebookDocument(copy.id)?.meta?.title)
    }
  }

  @Test fun largePdfPagesRemainWithinBudget() {
    for ((w, h) in listOf(595 to 842, 1 to 200000, 100 to Int.MAX_VALUE, 2048 to 2048)) {
      val (width, height) = pdfPreviewDimensions(w, h, 2400)
      assertTrue(width in 1..2400 && height in 1..8192)
      assertTrue(width.toLong() * height <= 3145728L)
    }
    assertEquals(1440, pdfPreviewDimensions(595, 842, 1440).first)
  }

  @Test fun driveOnlyAllowsUnchangedKnownFile() {
    val remote = DriveBackupFile("123456789", "数学.pdf", "2026-01-01", 1200)
    assertTrue(matchesMirror(remote, remote.id, remote.modifiedTime))
    assertFalse(matchesMirror(remote, null, null))
    assertFalse(matchesMirror(remote, "other", remote.modifiedTime))
    assertFalse(matchesMirror(remote, remote.id, "2025-12-31"))
    assertFalse(matchesMirror(remote.copy(modifiedTime = ""), remote.id, ""))
  }

  @Test fun reviewBlocksBecomeSavedChecklist() = runTest {
    val repo = FileNotebookRepository(temp.newFolder())
    val quiz = QuizQuestion(question = "3 + 2", correctAnswer = "5", explanation = "3から2つ進む")
    val blocks = reviewBlocks(listOf(quiz), 2)
    val note = repo.createNotebookFromMarkdown("復習", blocks, null)
    val saved = requireNotNull(repo.loadNotebookDocument(note.id)).documentBlocks
    assertEquals(DocumentBlockType.CHECKLIST, saved.first().type)
    assertTrue(saved.first().text.contains("p.3"))
    assertEquals("正解　5", saved[1].text)
    assertEquals(quiz.explanation, saved.last().text)
  }

  @Test fun trimmedCapsPreserveOriginalEndsAndNeighbor() {
    val line = listOf(0f to 0f, 100f to 0f)
    val parts = StrokeTransform.splitBySweep(line, 50f, 0f, 50f, 0f, 4f)!!
    val left = StrokeTransform.trimRoundCaps(parts.first(), 2, 5f)
    val right = StrokeTransform.trimRoundCaps(parts.last(), 2, 5f)
    assertEquals(0f, left.first().x, 0.001f)
    assertEquals(41f, left.last().x, 0.001f)
    assertEquals(59f, right.first().x, 0.001f)
    assertEquals(100f, right.last().x, 0.001f)
    assertNull(StrokeTransform.splitBySweep(line, 50f, 5f, 50f, 5f, 4f))
  }

  @Test fun settingsRoundTripAndCustomEraserDiameter() = runTest {
    val root = temp.newFolder()
    val repo = FileNotebookRepository(root)
    repo.saveSettings(AppSettings(customEraserDiameter = 11f, favoriteTools = listOf("TAPE", "LASER")))
    val after = FileNotebookRepository(root).loadSettings()
    assertEquals(listOf("TAPE", "LASER"), after.favoriteTools)
    assertEquals(11f, after.eraserSize.radiusPx(2f, 0.5f, false, after.customEraserDiameter), 0f)
    assertEquals(4f, EraserSize.SMALL.radiusPx(1f, 1f, false, 999f), 0f)
  }
}
