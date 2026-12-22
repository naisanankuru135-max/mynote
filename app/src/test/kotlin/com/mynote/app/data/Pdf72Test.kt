package com.mynote.app.data

import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.RuntimeEnvironment
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.*
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import com.tom_roush.pdfbox.text.PDFTextStripper
import java.io.File
import kotlinx.coroutines.runBlocking

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[33])
class Pdf72Test {
  @get:Rule val root=org.junit.rules.TemporaryFolder()
  private val ctx get()=RuntimeEnvironment.getApplication()
  private val edit=PdfDirectEditRecord(blockId="b",originalText="Before",newText="数学の授業 記入例",
    origLeftPt=45f,origTopPt=70f,origRightPt=180f,origBottomPt=100f,boxLeftPt=50f,boxTopPt=72f,
    boxWidthPt=260f,fontSizePt=14f,baseFontName="Helvetica",pageWidthPt=612f,pageHeightPt=792f)
  private fun source():File {
    PDFBoxResourceLoader.init(ctx)
    val f=root.newFile()
    PDDocument().use { doc->
      val page=PDPage()
      doc.addPage(page)
      PDPageContentStream(doc,page).use { cs->
        for((y,label) in listOf(700f to "Before",350f to "Other")){
          cs.beginText();cs.setFont(PDType1Font.HELVETICA,14f);cs.newLineAtOffset(50f,y);cs.showText(label);cs.endText()
        }
      }
      doc.save(f)
    }
    return f
  }
  @Test fun regenerateAndReopenJapanese()=runBlocking {
    val f=source()
    val old=f.readBytes()
    val target=root.newFile()
    assertTrue(PdfDirectTextEditor.buildSinglePagePreviewPdf(f,0,listOf(edit),target,ctx,root.root))
    PDDocument.load(target).use{
      val text=PDFTextStripper().getText(it)
      assertTrue(text,text.contains(edit.newText))
      assertTrue(text,text.contains("Other"))
    }
    assertArrayEquals(old,f.readBytes())
  }

  @Test fun failedRevisionDoesNotReplaceWorkingPreview()=runBlocking {
    val f=source()
    val target=root.newFile()
    assertTrue(PdfDirectTextEditor.buildSinglePagePreviewPdf(f,0,listOf(edit),target,ctx,root.root))
    val valid=target.readBytes()
    PdfEditPreviewCache.enforceLimits(root.root,maxBytes=1,protectedFile=target)
    assertArrayEquals(valid,target.readBytes())
    assertFalse(PdfDirectTextEditor.buildSinglePagePreviewPdf(f,7,listOf(edit),target,ctx,root.root))
    f.writeText("broken")
    assertFalse(PdfDirectTextEditor.buildSinglePagePreviewPdf(f,0,listOf(edit),target,ctx,root.root))
    assertArrayEquals(valid,target.readBytes())
    assertEquals(PdfAccess.FAILED,probePdf(f,PageMeta(pdfPageIndex=0)).status)
  }

  @Test fun pageSwitchAndRotationInvalidateSelection()=runBlocking {
    val f=source()
    val pages=List(500){PageMeta(pdfPageIndex=it)}
    val leaf=pages.first()
    val probe=probePdf(f,leaf)
    assertEquals(PdfAccess.READY,probe.status)
    assertEquals(PdfAccess.MISSING,probePdf(f,pages.last()).status)
    assertEquals(PdfAccess.NONE,probePdf(f,PageMeta()).status)
    assertEquals(PdfAccess.ROTATED,probePdf(f,leaf.copy(rotationDegrees=90)).status)
    assertNotEquals(leaf.leafKey,leaf.copy(rotationDegrees=90).leafKey)
    assertNotEquals(revisionKey(f,0,listOf(edit)),revisionKey(f,0,listOf(edit.copy(newText="訂正"))))
    var cache=emptyMap<String,List<ExtractedPdfParagraph>>()
    for(i in pages.indices+pages.indices.reversed()){
      cache=keepNearbyBlocks(pages,i,cache,probe.blocks)
      assertTrue(cache.size<=5)
      assertEquals(probe.blocks,cache[pages[i].id])
    }
  }

  @Test fun startAtSelectedSectionAndRespectByteLimit()=runBlocking {
    val chapters=List(100){OfficeAndEpubConverter.ExtractedSection("章$it",listOf("日本語","資料"))}
    val file=stageSections(root.root,chapters)
    assertEquals(chapters.drop(96),readSections(file,97))
    assertTrue(runCatching{readSections(file,101)}.isFailure)
    val out=java.io.ByteArrayOutputStream()
    assertTrue(runCatching{ByteArray(65537).inputStream().transferLimited(out,65536)}.isFailure)
    assertTrue(out.size()<=65536)
  }

  @Test fun marginScopeUsesNoteNumbers(){
    assertEquals(setOf(0,2,4),com.mynote.app.ui.editor.pagesForMargins(1,1,"",5))
    assertEquals(setOf(1,3),com.mynote.app.ui.editor.pagesForMargins(2,1,"",5))
    assertEquals(setOf(1,3,4),com.mynote.app.ui.editor.pagesForMargins(4,1,"2,4-5",5))
  }

  @Test fun menuPinsAndSettingSuffixes(){
    for(label in listOf("余白をまとめて変更","ページ表示","消しゴム","PDF編集","利き手・画面表示","プロ書出し")){
      val id=com.mynote.app.ui.editor.storeFeature(label)
      assertNotEquals(label,id)
      assertEquals(label,com.mynote.app.ui.editor.readFeature(id))
      assertEquals(label,com.mynote.app.ui.editor.readFeature(label))
    }
    assertTrue(com.mynote.app.ui.editor.matchesSetting("左手","利き手・画面表示","左利き HUD 白紙 ページ番号 ダーク ズーム"))
    assertTrue(com.mynote.app.ui.editor.matchesSetting("見開き","ページ表示","見開き 綴じ 右開き 中央 表紙 A3"))
    assertEquals("switch72.15",com.mynote.app.ui.editor.settingId("追加余白を除く（説明）"))
  }

  @Test fun disconnectedDownloadCanRetry()=runBlocking {
    val server=java.net.ServerSocket(0,2,java.net.InetAddress.getByName("127.0.0.1"))
    server.soTimeout=5000
    val worker=kotlin.concurrent.thread(isDaemon=true){
      server.use { srv->
        repeat(2){ i ->
          srv.accept().use{ socket ->
            val body=if(i==0)byteArrayOf(1,2,3) else android.util.Base64.decode(
              "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mNk+A8AAQUBAScY42YAAAAASUVORK5CYII=",0)
            val reader=socket.getInputStream().bufferedReader()
            while(!reader.readLine().isNullOrBlank())Unit
            socket.getOutputStream().apply{
              write("HTTP/1.1 200 OK\r\nContent-Length: ${if(i==0)500 else body.size}\r\nConnection: close\r\n\r\n".toByteArray())
              write(body)
              flush()
            }
          }
        }
      }
    }
    val url="http://127.0.0.1:${server.localPort}/sample"
    assertTrue(FreeMediaSearchClient.downloadBytes(url).isFailure)
    assertTrue(FreeMediaSearchClient.downloadBytes(url).isSuccess)
    worker.join(5000)
  }
}
