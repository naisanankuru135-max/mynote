package com.mynote.app

import android.content.Context
import android.net.Uri
import com.mynote.app.ui.home.*
import com.mynote.app.data.*
import com.tom_roush.pdfbox.pdmodel.*
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.text.PDFTextStripper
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
  @Test fun longJapaneseDocumentAndImageReplacement()=runBlocking{
    val ctx=ApplicationProvider.getApplicationContext<Context>()
    com.tom_roush.pdfbox.android.PDFBoxResourceLoader.init(ctx)
    val pdf=PdfDocument()
    try {
      val long="文章とEnglish、句読点。https://example.org/".repeat(1700)
      val total=printBody(pdf,"校正",listOf(DocumentBlock(text=long),DocumentBlock(text="末尾",breakBefore=true)))
      org.junit.Assert.assertTrue(total>=10)
      val bytes=java.io.ByteArrayOutputStream()
      pdf.writeTo(bytes)
      PDDocument.load(bytes.toByteArray()).use{assertEquals(total,it.numberOfPages)}
    }finally{pdf.close()}
    val f=File.createTempFile("src",".pdf",ctx.cacheDir)
    val dest=File.createTempFile("copy",".pdf",ctx.cacheDir)
    val bmp=android.graphics.Bitmap.createBitmap(40,40,android.graphics.Bitmap.Config.ARGB_8888)
    try{
      bmp.eraseColor(Color.BLUE)
      PDDocument().use{doc->
        val page=PDPage()
        doc.addPage(page)
        PDPageContentStream(doc,page).use{it.drawImage(com.tom_roush.pdfbox.pdmodel.graphics.image.LosslessFactory.createFromImage(doc,bmp),10f,10f)}
        doc.save(f)
      }
      val original=f.readBytes()
      val key=imageChoices(f,0).first().first
      bmp.eraseColor(Color.RED)
      replaceImageCopy(f,0,key,bmp,dest)
      org.junit.Assert.assertArrayEquals(original,f.readBytes())
      assertEquals(Color.RED,imageChoices(dest,0).first().second.getPixel(20,20))
    }finally{f.delete();dest.delete();bmp.recycle()}
  }

  @Test fun cancelledPhotoRemovesOnlyCaptureAndReadsRotation() {
    val ctx=ApplicationProvider.getApplicationContext<Context>()
    val folder=File(ctx.cacheDir,"exports").apply{mkdirs()}
    val file=File(folder,"cam_${System.currentTimeMillis()}.jpg")
    try{
      val bmp=android.graphics.Bitmap.createBitmap(80,40,android.graphics.Bitmap.Config.ARGB_8888)
      file.outputStream().use{bmp.compress(android.graphics.Bitmap.CompressFormat.JPEG,90,it)}
      bmp.recycle()
      android.media.ExifInterface(file.path).apply{
        setAttribute(android.media.ExifInterface.TAG_ORIENTATION,"6")
        saveAttributes()
      }
      val uri=androidx.core.content.FileProvider.getUriForFile(ctx,ctx.packageName+".fileprovider",file)
      assertEquals(90,photoAngle(ctx,uri))
      discardCapture(ctx,Uri.fromFile(file))
      assertEquals(true,file.exists())
      discardCapture(ctx,uri)
      assertEquals(false,file.exists())
    }finally{file.delete()}
  }
  @Test fun tenScansAndRetake()=runBlocking {
    val ctx=ApplicationProvider.getApplicationContext<Context>()
    val files=mutableListOf<File>()
    fun sample(n:Int,width:Int):Uri {
      val f=File.createTempFile("scanTest",".pdf",ctx.cacheDir)
      files.add(f)
      PDDocument().use { pdf ->
        repeat(n){pdf.addPage(PDPage(PDRectangle((width+it).toFloat(),300f)))}
        pdf.save(f)
      }
      return Uri.fromFile(f)
    }
    try{
      val original=sample(10,100)
      val arranged=arrangeScan(ctx,original,IntArray(10){9-it},IntArray(10){if(it==9)90 else 0})
      files.add(File(arranged.path!!))
      val replaced=replaceScan(ctx,arranged,sample(1,200),4)
      files.add(File(replaced.path!!))
      PDDocument.load(files.last()).use{ pdf->
        assertEquals(10,pdf.numberOfPages)
        assertEquals(90,pdf.getPage(0).rotation)
        repeat(10){assertEquals(if(it==4)200 else 109-it,pdf.getPage(it).mediaBox.width.toInt())}
      }
      assertEquals(10,PDDocument.load(files.first()).use{it.numberOfPages})
    }finally{files.forEach{it.delete()}}
  }

  @Test fun handoutHasNoSourceTextOrAnnotations()=runBlocking {
    val ctx=ApplicationProvider.getApplicationContext<Context>()
    com.tom_roush.pdfbox.android.PDFBoxResourceLoader.init(ctx)
    val dir=File(ctx.cacheDir,"testHandout"+System.nanoTime()).apply{mkdirs()}
    val repo=FileNotebookRepository(dir)
    val meta=NotebookMeta(title="test",hasPdf=true)
    val file=repo.getPdfFile(meta.id)
    file.parentFile!!.mkdirs()
    try{
      PDDocument().use{doc->
        val page=PDPage(PDRectangle(300f,400f))
        doc.addPage(page)
        PDPageContentStream(doc,page).use { cs->
          cs.beginText()
          cs.setFont(com.tom_roush.pdfbox.pdmodel.font.PDType1Font.HELVETICA,14f)
          cs.newLineAtOffset(40f,320f)
          cs.showText("TestAnswer")
          cs.endText()
        }
        doc.save(file)
      }
      val page=PageMeta(pdfPageIndex=0,widthDp=400f,heightDp=533f)
      val edit=PdfDirectEditRecord(blockId="sample",originalText="TestAnswer",newText="数学の授業",
        origLeftPt=38f,origTopPt=62f,origRightPt=160f,origBottomPt=88f,boxLeftPt=40f,boxTopPt=63f,
        boxWidthPt=200f,fontSizePt=14f,baseFontName="Helvetica",pageWidthPt=300f,pageHeightPt=400f)
      val field=PdfFormFieldEntry("subject","科目",PdfFormFieldKind.TEXT,"",rectDp=android.graphics.RectF(40f,230f,300f,260f))
      val appearances=fieldAppearances(listOf(field),mapOf("subject" to "記入例"),page)
      repo.savePageObjects(meta.id,page.id,PageObjects(pdfTextEdits=listOf(edit),formAppearances=appearances,
        tapes=listOf(TapeItem(x=40f,y=70f,widthDp=220f,heightDp=65f,isRevealed=true))))
      val revision=checkNotNull(PdfRevision.build(ctx,repo,meta.id,page,file,listOf(edit)))
      checkNotNull(PdfHelper.renderPdfPageBitmap(revision,0,720,0))
      for(mode in listOf("safe","text","visual")){
        val out=java.io.ByteArrayOutputStream()
        PdfHelper.exportNotebookToPdf(repo,NotebookDocument(meta,listOf(page)),out,
          PdfExportOptions(pdfPurpose=mode,coverRevealedTapes=true),ctx)
        File(ctx.cacheDir,"probe_$mode.pdf").writeBytes(out.toByteArray())
        PDDocument.load(out.toByteArray()).use{
          assertEquals(1,it.numberOfPages)
          assertEquals(mode=="text",PDFTextStripper().getText(it).contains("数学の授業"))
          if(mode=="text")assertEquals(true,PDFTextStripper().getText(it).contains("記入例"))
          if(mode=="safe")assertEquals(0,it.getPage(0).annotations.size)
        }
      }
      assertEquals(true,PDDocument.load(file).use{PDFTextStripper().getText(it).contains("TestAnswer")})
    }finally{PdfHelper.clearCacheForFile(file);dir.deleteRecursively()}
  }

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
