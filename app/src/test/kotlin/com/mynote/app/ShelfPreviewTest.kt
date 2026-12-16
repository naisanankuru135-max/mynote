package com.mynote.app

import com.mynote.app.data.*
import com.mynote.app.ui.home.canShowCover
import java.io.File
import java.util.UUID
import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ShelfPreviewTest {
  private val repo = FileNotebookRepository(File(RuntimeEnvironment.getApplication().cacheDir, UUID.randomUUID().toString()))
  private val shelf = ShelfPreview(repo)
  private suspend fun create() = repo.createNotebook("数学", NotebookMode.PAGED, PaperTemplate.GRID, 0xff348899)

  @Test fun newAndLegacyCoversStayDistinct() = runBlocking {
    val meta = create()
    assertEquals(CoverStyle.FIRST_PAGE_THUMBNAIL, meta.coverStyle)
    assertEquals(meta.coverStyle, repo.loadNotebookDocument(meta.id)?.meta?.coverStyle)
    val old = kotlinx.serialization.json.Json.decodeFromString<NotebookMeta>("""{"id":"1","title":"旧"}""")
    assertEquals(CoverStyle.SPINE_BAND, old.coverStyle)
    repo.updateNotebookCover(meta.id, meta.coverColorHex, CoverStyle.CRAFT, null)
    assertEquals(CoverStyle.CRAFT, repo.loadNotebookDocument(meta.id)?.meta?.coverStyle)
  }

  @Test fun blankPaperHasAPreviewAndCorruptFilesStayUntouched() = runBlocking {
    val meta = create()
    val paper = requireNotNull(shelf.load(meta))
    assertTrue(paper.width in 1..288 && paper.height in 1..288)
    assertSame(paper, shelf.load(meta))
    val file = File(repo.getNotebookDir(meta.id), "meta.json")
    file.writeText("{bad")
    assertNull(ShelfPreview(repo).load(meta))
    assertEquals("{bad", file.readText())
  }

  @Test fun documentPreviewIsSmallAndPrivateEvenOnCacheHits() = runBlocking {
    val book = repo.createNotebookFromMarkdown("国語", listOf(DocumentBlock(text = "授業のメモ")))
    val image = requireNotNull(shelf.load(book))
    assertTrue(image.height <= 288 && image.width <= 288)
    assertNull(shelf.load(book.copy(isLocked = true)))
    assertNull(shelf.load(book.copy(deletedAtMs = 1L)))
    assertNull(shelf.load(book.copy(coverStyle = CoverStyle.CRAFT)))
    val folder = NotebookFolder(id = "a", name = "非公開", isLocked = true)
    assertFalse(book.copy(folderId = "a").canShowCover(mapOf("a" to folder)))
    assertFalse(book.copy(folderId = "a").canShowCover(emptyMap()))
  }

  @Test fun firstPageOnlyAndCacheInvalidation() = runBlocking {
    val meta = create()
    val doc = requireNotNull(repo.loadNotebookDocument(meta.id))
    val page = doc.pages.first()
    repo.savePageObjects(meta.id, page.id, PageObjects(textBoxes = listOf(TextBoxItem(x = 20f, y = 20f))))
    val file = File(repo.getNotebookDir(meta.id), "meta.json")
    val manifest = file.readText()
    file.writeText(manifest.replaceAfter("\"pages\":[", kotlinx.serialization.json.Json.encodeToString(PageMeta.serializer(), page) + ", BROKEN SECOND PAGE"))
    val first = requireNotNull(shelf.load(meta))
    assertSame(first, shelf.load(meta))
    repo.savePageObjects(meta.id, page.id, PageObjects())
    val blank = requireNotNull(shelf.load(meta.copy(updatedAtMs = meta.updatedAtMs + 1)))
    assertNotSame(first, blank)
  }

  @Test fun emptyDocumentShowsPaper() = runBlocking {
    val book = repo.createNotebook("空", NotebookMode.DOCUMENT, PaperTemplate.GRID, 0xff348899)
    assertNotNull(shelf.load(book))
  }
}
