package com.mynote.app.data

import com.mynote.app.ui.editor.movedPages
import java.io.File
import java.io.IOException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class LibraryEnduranceTest {
  @get:Rule val temp = TemporaryFolder()

  @Test fun tenThousandPagesRetainEveryIdAfterRepeatedBlockMoves() {
    val pages = List(10000) { PageMeta(id = "id$it") }
    val ids = pages.map { it.id }.toSet()
    var order = pages
    repeat(50) { turn ->
      val block = order.filterIndexed { i, _ -> i % 125 == turn }
      val dest = turn * 139
      order = movedPages(order, block.map { it.id }.reversed().toSet(), dest)
      assertEquals(block, order.subList(dest, dest + block.size))
    }
    assertEquals(ids, order.map { it.id }.toSet())
    assertEquals(pages.size, order.size)
    assertSame(order, movedPages(order, setOf("missing"), 0))
    assertSame(order, movedPages(order, setOf("id1", "id5"), order.lastIndex))
  }

  @Test fun corruptedFolderListRecoversBothLevelsAndPreservesNames() = runTest {
    val dir = temp.newFolder()
    val repo = FileNotebookRepository(dir)
    val parent = repo.createFolder("数学")
    val child = repo.createFolder("図形", parentId = parent.id)
    val saved = File(dir, "folders.json").readText()
    assertTrue(saved.contains("\"createdAtMs\":${child.createdAtMs}"))
    File(dir, "folders.json").writeText("{")
    val fresh = FileNotebookRepository(dir)
    fresh.refreshNotebooks()
    assertEquals(child, fresh.folders.first().single { it.id == child.id })
    assertEquals(parent.id, fresh.folders.first().single { it.id == child.id }.parentId)
    assertEquals(File(dir, "folders.recovery.json").readText(), File(dir, "folders.json").readText())
  }

  @Test fun settingsRecoverWithoutWritingPlaintextCredentials() = runTest {
    val dir = temp.newFolder()
    FileNotebookRepository(dir).saveSettings(AppSettings(
      leftHandedMode = true, geminiApiKey = "never-in-json", customEraserDiameter = 7f))
    assertFalse(File(dir, "settings.recovery.json").readText().contains("never-in-json"))
    File(dir, "settings.json").writeText("{broken")
    val settings = FileNotebookRepository(dir).loadSettings()
    assertTrue(settings.leftHandedMode)
    assertEquals(7f, settings.customEraserDiameter, 0f)
  }

  @Test fun missingBothListsCannotSilentlyReplaceOldLibrary() = runTest {
    val dir = temp.newFolder()
    val repo = FileNotebookRepository(dir)
    val first = repo.createNotebook("大事", NotebookMode.PAGED, PaperTemplate.GRID, 0xFF123456L)
    assertTrue(File(dir, "index.json").delete())
    assertTrue(File(dir, "index.recovery.json").delete())
    try {
      repo.createNotebook("別のノート", NotebookMode.PAGED, PaperTemplate.GRID, 0xFF123456L)
      fail("unexpected replacement")
    } catch (_: IOException) {
      assertFalse(File(dir, "index.json").exists())
      assertEquals("大事", repo.loadNotebookDocument(first.id)?.meta?.title)
      assertEquals(1, File(dir, "notebooks").listFiles()!!.size)
    }
  }

  @Test fun noNewFolderCanOverwriteTwoUnreadableLists() = runTest {
    val dir = temp.newFolder()
    File(dir, "folders.json").writeText("broken")
    File(dir, "folders.recovery.json").writeText("[")
    try {
      FileNotebookRepository(dir).createFolder("新規")
      fail("corrupt folder list must not be overwritten")
    } catch (_: IOException) {
      assertEquals("broken", File(dir, "folders.json").readText())
    }
  }
}
