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
