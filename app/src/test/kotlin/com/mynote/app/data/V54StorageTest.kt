package com.mynote.app.data

import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class V54StorageTest {
  @get:Rule val temp = TemporaryFolder()

  private fun text(s: String) = PageObjects(textBoxes = listOf(TextBoxItem(x = 1f, y = 2f, text = s)))

  @Test fun readySnapshotIsRecoveredOnceAndPartialWritesCannotReplaceIt() = runBlocking {
    val root = temp.newFolder()
    val repo = FileNotebookRepository(root)
    val note = repo.createNotebook("ノート", NotebookMode.PAGED, PaperTemplate.GRID, 0xFF3949AB)
    val id = note.pageIds.single()
    repo.savePageObjects(note.id, id, text("前回"))
    val file = File(root, "notebooks/${note.id}/pages/$id/objects.json")
    val old = file.readBytes()
    repo.savePageObjects(note.id, id, text("再開"))
    val ready = File(file.parentFile, "objects.json.ready")
    file.copyTo(ready)
    file.writeBytes(old)
    File(file.parentFile, "objects.json.partial.tmp").writeText("{")
    val reopened = FileNotebookRepository(root)
    assertEquals("再開", reopened.loadPageObjects(note.id, id).textBoxes.single().text)
    assertFalse(ready.exists())
    ready.writeText("{")
    assertEquals("再開", reopened.loadPageObjects(note.id, id).textBoxes.single().text)
    reopened.savePageObjects(note.id, id, text("更新"))
    assertEquals("更新", reopened.loadPageObjects(note.id, id).textBoxes.single().text)
  }

  @Test fun resultsReflectSameLengthEditsAndExcludeLockedNotes() = runBlocking {
    val repo = FileNotebookRepository(temp.newFolder())
    val note = repo.createNotebook("第１回", NotebookMode.PAGED, PaperTemplate.GRID, 0xFF3949AB)
    val id = note.pageIds.single()
    repo.savePageObjects(note.id, id, text("数式 ＡＢＣ"))
    assertEquals(setOf(note.id), repo.findMatchingNotebookIds("第1回 abc"))
    assertEquals(setOf(note.id), repo.findMatchingNotebookIds("数式"))
    repo.savePageObjects(note.id, id, text("図形 ＸＹＺ"))
    assertTrue(repo.findMatchingNotebookIds("数式").isEmpty())
    assertEquals(setOf(note.id), repo.findMatchingNotebookIds("xyz 図形"))
    val doc = repo.loadNotebookDocument(note.id)!!
    repo.saveNotebookDocument(doc.copy(meta = doc.meta.copy(isLocked = true)))
    assertTrue(repo.findMatchingNotebookIds("図形").isEmpty())
  }

  @Test fun repeatedSearchReusesFieldsAndEvictsOldPages() {
    val index = PageTextIndex(200)
    val a = temp.newFile()
    val b = temp.newFile()
    var reads = 0
    fun load(file: File) = index.fields(file) { reads++; text("Ｗｏｒｄ") }
    repeat(1000) { assertEquals(listOf("word"), load(a)) }
    assertEquals(1, reads)
    load(b)
    load(a)
    assertEquals(3, reads)
    index.invalidate(a)
    load(a)
    assertEquals(4, reads)
  }
}
