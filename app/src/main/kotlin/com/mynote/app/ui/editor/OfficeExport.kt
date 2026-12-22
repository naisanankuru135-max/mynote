package com.mynote.app.ui.editor

import com.mynote.app.data.*
import java.io.OutputStream
import kotlinx.coroutines.*

internal suspend fun writeOffice(repo: NotebookRepository, doc: NotebookDocument, out: OutputStream,
  slides: Boolean, progress: (Int) -> Unit) = withContext(Dispatchers.IO) {
  val id = doc.meta.id
  val texts = doc.pages.mapIndexed { index,p ->
    val objects = repo.loadPageObjects(id,p.id)
    buildString {
      if (slides && index == 0) doc.documentBlocks.forEach { appendLine(it.printText()) }
      objects.tables.forEach{tbl->tbl.cells.chunked(tbl.cols.coerceAtLeast(1)).forEach{appendLine(it.joinToString(" │ "))}}
      if (p.recognizedHandwritingText.isNotBlank()) appendLine(p.recognizedHandwritingText)
      objects.textBoxes.forEach { appendLine(it.text) }
      objects.stickyNotes.forEach { appendLine("${it.title}: ${it.body}") }
    }.trim()
  }
  val render: suspend (Int) -> android.graphics.Bitmap = { i ->
    currentCoroutineContext().ensureActive()
    progress(i+1)
    PdfHelper.renderPageToBitmap(repo,id,doc.meta,doc.pages[i],scalePxPerDp = 1.1f)
  }
  if (slides) OfficeAndEpubConverter.exportNotebookToPptx(doc.meta.title,texts,emptyList(),out,render)
  else OfficeAndEpubConverter.exportNotebookToDocx(doc.meta.title,texts,emptyList(),out,render,doc.documentBlocks)
}
