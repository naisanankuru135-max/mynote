package com.mynote.app

import android.app.Application
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.ink.brush.InputToolType
import androidx.ink.strokes.MutableStrokeInputBatch
import androidx.ink.strokes.Stroke
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.mynote.app.data.*
import com.mynote.app.ui.editor.*
import java.io.File
import java.util.UUID
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class BookInkTest {
  @Test fun checkpointSurvivesRepositoryRestartAndBackupAndKeepsInputBytes() = runBlocking {
    val app = ApplicationProvider.getApplicationContext<Application>()
    val dir = File(app.cacheDir, UUID.randomUUID().toString())
    val repo = FileNotebookRepository(dir)
    val meta = repo.createNotebook("高速保存", NotebookMode.PAGED, PaperTemplate.GRID, 0xff006655)
    val page = requireNotNull(repo.loadNotebookDocument(meta.id)).pages.first()
    val layer = page.layers.first().id
    val batch = MutableStrokeInputBatch()
    batch.add(InputToolType.STYLUS, 12.25f, 53.75f, 0L)
    batch.add(InputToolType.STYLUS, 80.5f, 115.375f, 35L)
    val line = Stroke(brush = defaultPenBox().first().toBrush(), inputs = batch)
    val original = prepareInk(List(256) { TimedStroke(line, 1000L + it) })
    repo.checkpointInk(meta.id, page.id, layer, original)
    val extra = TimedStroke(line, 3000L, groupId = "g")
    val next = InkChunks.append(original, listOf(extra))
    repo.checkpointInk(meta.id, page.id, layer, next)
    val journal = File(dir, "ink-tail-v1.pending")
    assertTrue(journal.isFile)
    val reopened = FileNotebookRepository(dir).loadLayerStrokes(meta.id, page.id, layer)
    assertEquals(257, reopened.size)
    assertEquals(StrokeSerialization.serialize(extra), StrokeSerialization.serialize(reopened.last()))
    assertFalse(journal.exists())
    repo.checkpointInk(meta.id, page.id, layer, InkChunks.append(next, listOf(extra.copy(timestampMs = 4000L))))
    assertTrue(journal.isFile)
    val archive = java.io.ByteArrayOutputStream()
    repo.exportBackupZip(meta.id, archive)
    assertFalse(journal.exists())
    val restored = FileNotebookRepository(File(app.cacheDir, UUID.randomUUID().toString()))
    val imported = requireNotNull(restored.importBackupZip(archive.toByteArray().inputStream()))
    val recovered = restored.loadLayerStrokes(imported.id, page.id, layer)
    assertEquals(258, recovered.size)
    assertEquals(4000L, recovered.last().timestampMs)
  }

  @Test fun shelfPreviewRendersInkWithoutOpeningTheEditor() = runBlocking {
    val app = ApplicationProvider.getApplicationContext<Application>()
    val repo = FileNotebookRepository(File(app.cacheDir, UUID.randomUUID().toString()))
    val meta = repo.createNotebook("筆記", NotebookMode.PAGED, PaperTemplate.GRID, 0xff006655)
    val page = requireNotNull(repo.loadNotebookDocument(meta.id)).pages.first()
    val inputs = MutableStrokeInputBatch()
    inputs.add(InputToolType.STYLUS, 20f, 20f, 0L)
    inputs.add(InputToolType.STYLUS, 540f, 540f, 80L)
    val ink = TimedStroke(Stroke(brush = defaultPenBox().first().copy(sizeDp = 8f).toBrush(), inputs = inputs))
    repo.saveLayerStrokes(meta.id, page.id, page.layers.first().id, List(2000) { ink })
    val previews = ShelfPreview(repo)
    val sample = requireNotNull(previews.load(meta))
    assertTrue(sample.width <= 288 && sample.height <= 288)
    assertNotEquals(sample.getPixel(0, 0), sample.getPixel(50, 50))
    assertNull(previews.load(meta.copy(isLocked = true)))
    assertSame(sample, previews.load(meta))
  }

  @Test fun nativeCrossingUndoRedoAndPairedPdf() = runBlocking {
    val app = ApplicationProvider.getApplicationContext<Application>()
    val dir = File(app.cacheDir, UUID.randomUUID().toString()).apply { mkdirs() }
    val repo = FileNotebookRepository(dir)
    val pages = List(3) { PageMeta(widthDp = 794f, heightDp = 1123f) }
    val id = repo.createNotebook("見開き", NotebookMode.PAGED, PaperTemplate.GRID, 0xff006655).id
    val original = requireNotNull(repo.loadNotebookDocument(id))
    repo.saveNotebookDocument(original.copy(pages = pages, meta = original.meta.copy(lastPageLayout = PageLayoutMode.TWO_PAGE_SPREAD)))
    val store = ViewModelStore()
    try {
      val vm = withContext(Dispatchers.Main) {
        ViewModelProvider(store, EditorViewModel.Factory(app,repo,id,0,false)).get(EditorViewModel::class.java)
      }
      withTimeout(20000) { vm.uiState.first { it.spreadNextPageId == pages[1].id } }
      val inputs = MutableStrokeInputBatch()
      listOf(710f,830f,870f,780f).forEachIndexed { i,x ->
        inputs.add(InputToolType.STYLUS,x,150f + i * 12f, i * 20L)
      }
      val stroke = Stroke(brush=defaultPenBox().first().toBrush(), inputs=inputs)
      val halves = splitAtSpine(stroke,794f)
      assertEquals(listOf(false,true,false), halves.map { it.first })
      fun counts() = pages.take(2).map { vm.uiState.value.stripLayerStrokes[it.id]?.values?.sumOf { list -> list.size } ?: 0 }
      withContext(Dispatchers.Main) {
        vm.onStrokesFinished(listOf(stroke))
        assertEquals(listOf(2,1),counts())
        vm.undo()
        assertEquals(listOf(0,0),counts())
        vm.redo()
        assertEquals(listOf(2,1),counts())
        vm.selectPage(2)
      }
      withTimeout(20000) { vm.uiState.first { it.currentPageIndex == 2 } }
      assertEquals(listOf(2,1),pages.take(2).map { repo.loadLayerStrokes(id,it.id,it.layers.first().id).size })
      val file = File(dir, "pair.pdf")
      file.outputStream().use { PdfHelper.exportNotebookToPdf(repo,requireNotNull(repo.loadNotebookDocument(id)),it,
        PdfExportOptions(asSpread=true),app) }
      val thumb = android.graphics.Bitmap.createBitmap(288, 204, android.graphics.Bitmap.Config.ARGB_8888)
      assertTrue(PdfHelper.renderShelfPdf(file, 0, 0, thumb))
      assertTrue(PdfHelper.renderShelfPdf(file, 0, 90, thumb))
      assertFalse(PdfHelper.renderShelfPdf(file, 2, 0, thumb))
      val pdf = PdfRenderer(ParcelFileDescriptor.open(file,ParcelFileDescriptor.MODE_READ_ONLY))
      try {
        assertEquals(2,pdf.pageCount)
        val first = pdf.openPage(0)
        try {
          assertEquals(1191,first.width)
          assertEquals(842,first.height)
        } finally { first.close() }
      } finally { pdf.close() }
    } finally { withContext(Dispatchers.Main) { store.clear() } }
  }
}
