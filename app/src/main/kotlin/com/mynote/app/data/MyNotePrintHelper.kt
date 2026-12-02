package com.mynote.app.data

import android.content.Context
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import java.io.ByteArrayOutputStream
import java.io.FileOutputStream

/**
 * Ticket C-29: Android PrintManager direct Wi-Fi/cloud printing integration.
 */
object MyNotePrintHelper {

  fun printNotebook(
    context: Context,
    repository: NotebookRepository,
    document: NotebookDocument,
    exportOptions: PdfExportOptions = PdfExportOptions(),
    selectedPageIndices: Set<Int>? = null,
    onResult: (Boolean, String?) -> Unit = { _, _ -> },
  ) {
    val printManager = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager
    if (printManager == null) {
      onResult(false, "この端末では印刷機能を利用できません")
      return
    }
    val safeName = document.meta.title.replace(Regex("""[\\/:*?"<>|]"""), "_").ifBlank { "MyNote" }
    val adapter = object : PrintDocumentAdapter() {
      private var cachedPdfBytes: ByteArray? = null

      override fun onLayout(
        oldAttributes: PrintAttributes?,
        newAttributes: PrintAttributes?,
        cancellationSignal: CancellationSignal?,
        callback: LayoutResultCallback?,
        extras: Bundle?,
      ) {
        if (cancellationSignal?.isCanceled == true) {
          callback?.onLayoutCancelled()
          return
        }
        try {
          if (cachedPdfBytes == null) {
            val filteredDoc = if (!selectedPageIndices.isNullOrEmpty()) {
              val selectedPages = document.pages.filterIndexed { idx, _ -> idx in selectedPageIndices }
              document.copy(pages = selectedPages.ifEmpty { document.pages })
            } else {
              document
            }
            cachedPdfBytes = ByteArrayOutputStream().use { bos ->
              runBlocking(Dispatchers.IO) {
                PdfHelper.exportNotebookToPdf(
                  repository = repository,
                  document = filteredDoc,
                  outputStream = bos,
                  options = exportOptions,
                  context = context,
                )
              }
              bos.toByteArray()
            }
          }
          val pageCount = selectedPageIndices?.size ?: document.pages.size.coerceAtLeast(1)
          val info = PrintDocumentInfo.Builder("${safeName}.pdf")
            .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
            .setPageCount(pageCount)
            .build()
          callback?.onLayoutFinished(info, oldAttributes != newAttributes)
        } catch (e: Exception) {
          callback?.onLayoutFailed(e.message ?: "印刷データの生成に失敗しました")
        }
      }

      override fun onWrite(
        pages: Array<out PageRange>?,
        destination: ParcelFileDescriptor?,
        cancellationSignal: CancellationSignal?,
        callback: WriteResultCallback?,
      ) {
        if (cancellationSignal?.isCanceled == true) {
          callback?.onWriteCancelled()
          return
        }
        val bytes = cachedPdfBytes
        if (bytes == null || destination == null) {
          callback?.onWriteFailed("印刷データの書き込み先が無効です")
          return
        }
        try {
          FileOutputStream(destination.fileDescriptor).use { out ->
            out.write(bytes)
            out.flush()
          }
          callback?.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
        } catch (e: Exception) {
          callback?.onWriteFailed(e.message ?: "印刷書き込みエラー")
        }
      }
    }

    runCatching {
      printManager.print("MyNote - ${document.meta.title}", adapter, PrintAttributes.Builder().build())
      onResult(true, null)
    }.onFailure { e ->
      onResult(false, e.message)
    }
  }
}
