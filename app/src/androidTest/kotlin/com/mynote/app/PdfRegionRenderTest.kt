package com.mynote.app

import android.content.Context
import android.graphics.Color
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.mynote.app.data.PdfHelper
import com.mynote.app.data.visiblePdfRegion
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class PdfRegionRenderTest {
  @Test fun fiveHundredPageImport() = runBlocking {
    val context=ApplicationProvider.getApplicationContext<Context>()
    val file=File.createTempFile("sample",".pdf",context.cacheDir)
    val target=File(file.parentFile,file.name+".import")
    try {
      val pdf=PdfDocument()
      try {
        repeat(500){pdf.finishPage(pdf.startPage(PdfDocument.PageInfo.Builder(400,600,it+1).create()))}
        file.outputStream().use { pdf.writeTo(it) }
      } finally {pdf.close()}
      val pages=com.mynote.app.ui.editor.importPdfPages(context,android.net.Uri.fromFile(file),target)
      assertEquals(500,pages.size)
      assertEquals(499,pages.last().pdfPageIndex)
      assertEquals(file.length(),target.length())
    } finally {file.delete();target.delete()}
  }
  @Test fun partialRenderingPreservesRotatedQuadrants() = runBlocking {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val file = File.createTempFile("region", ".pdf", context.cacheDir)
    try {
      val pdf = PdfDocument()
      try {
        val sheet = pdf.startPage(PdfDocument.PageInfo.Builder(400, 600, 1).create())
        val paint = Paint()
        listOf(Color.RED, Color.GREEN, Color.BLUE, Color.BLACK).forEachIndexed { i, color ->
          val left = (i % 2) * 200f
          val top = (i / 2) * 300f
          paint.color = color
          sheet.canvas.drawRect(left, top, left + 200f, top + 300f, paint)
        }
        pdf.finishPage(sheet)
        file.outputStream().use { pdf.writeTo(it) }
      } finally {
        pdf.close()
      }
      listOf(Color.BLACK, Color.GREEN, Color.RED, Color.BLUE).forEachIndexed { i, expected ->
        val w = if (i % 2 == 0) 800 else 1200
        val h = if (i % 2 == 0) 1200 else 800
        val x = 200 - w
        val y = 200 - h
        val region = visiblePdfRegion(x, y, w, h, 200, 200, 300, 100000)!!
        val crop = checkNotNull(PdfHelper.renderRegion(file, 0, i * 90, x, y, region))
        assertEquals(expected, crop.getPixel(100, 100))
        crop.recycle()
      }
    } finally {
      PdfHelper.clearCacheForFile(file)
      file.delete()
    }
  }
}
