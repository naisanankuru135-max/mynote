package com.mynote.app.ui.editor

import android.content.Context
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import com.mynote.app.data.PageMeta
import java.io.File
import kotlinx.coroutines.*

/** Each import owns a fresh immutable source. Only completed, readable PDFs become visible. */
internal suspend fun importPdfPages(context:Context,uri:Uri,file:File):List<PageMeta> = withContext(Dispatchers.IO) {
  val tmp=File(file.parentFile,file.name+".tmp")
  try {
    requireNotNull(context.contentResolver.openInputStream(uri)).use { source ->
      tmp.outputStream().use { out -> source.copyTo(out); out.fd.sync() }
    }
    val pages=ParcelFileDescriptor.open(tmp,ParcelFileDescriptor.MODE_READ_ONLY).use { fd ->
      PdfRenderer(fd).use { renderer ->
        List(renderer.pageCount) { i ->
          ensureActive()
          renderer.openPage(i).use { page ->
            val ratio=(page.height.toFloat()/page.width.coerceAtLeast(1)).coerceIn(0.4f,3f)
            PageMeta(pdfPageIndex=i,pdfSourceFileName=file.name,widthDp=PageMeta.DEFAULT_PAGE_WIDTH_DP,
              heightDp=PageMeta.DEFAULT_PAGE_WIDTH_DP*ratio)
          }
        }
      }
    }
    check(pages.isNotEmpty() && !file.exists() && tmp.renameTo(file))
    pages
  } finally {tmp.delete()}
}
