package com.mynote.app.data

import com.mynote.app.ui.editor.clockwise
import org.junit.Test
import org.junit.Assert.*
import java.io.*
import java.util.zip.ZipInputStream
import javax.xml.parsers.DocumentBuilderFactory
import kotlinx.coroutines.runBlocking

class Document73Test{
  @Test fun insertLinesAndRemoveAnchor(){
    val b=DocumentBlock(text="課題",annotations=listOf(DocMark(1,emptyList()),DocMark(-1,emptyList())),ranges=listOf(DocRange(0,2,"bold")))
    val next=reviseFlow(listOf(b),"一\n二\n三\n課題")
    assertEquals(4,next.size)
    assertEquals(-1,next.first().annotations.single().anchor)
    assertEquals(1,next.last().annotations.single().anchor)
    assertEquals(b.ranges,next.last().ranges)
    assertTrue(reviseFlow(next,"一\n二\n三\n課").last().annotations.single().pending)
  }

  @Test fun preservesUnaffectedBlocks(){
    val table=DocumentBlock(type=DocumentBlockType.TABLE,tableRows=listOf(listOf("a","b"),listOf("","\n")))
    val input=listOf(DocumentBlock(text="数学"),DocumentBlock(text="物理"),table)
    val next=reviseFlow(input,input.flowText().replace("学\n物","式の整"))
    assertEquals("数式の整理",next.first().text)
    assertEquals(table,next.last())
    val history=DocumentHistoryStack()
    history.recordBeforeEdit(input)
    assertEquals(input,history.undo(next))
    assertEquals(next,history.redo(input))
  }

  @Test fun markdownEscaping(){
    val rows=listOf(listOf("日本語","内容",""),listOf("A|B","⁂\n<br>","C:\\docs"),listOf("","\\|",""))
    val blocks=listOf(DocumentBlock(type=DocumentBlockType.TABLE,tableRows=rows),DocumentBlock(type=DocumentBlockType.CHECKLIST,text="[資料](https://example.org/)",checked=true))
    val md=DocumentMarkdownHelper.toMarkdown("課題",blocks)
    val parsed=DocumentMarkdownHelper.fromMarkdown(md).second
    assertEquals(rows,parsed.first{it.type==DocumentBlockType.TABLE}.tableRows)
    assertTrue(parsed.last().checked)
    assertEquals(blocks.last().text,parsed.last().text)
  }

  private fun xmlParts(data:ByteArray):Map<String,String> =buildMap {
    ZipInputStream(data.inputStream()).use{zip->
      while(true){
        val e=zip.nextEntry?:break
        if(e.name.endsWith(".xml")||e.name.endsWith(".rels")){
          val bytes=zip.readBytes()
          DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(bytes.inputStream())
          put(e.name,bytes.decodeToString())
        }
      }
    }
  }
  @Test fun longPptxHasEndAndValidXml()=runBlocking{
    val body="語😀教育\n".repeat(520)+"最後の固有語"
    assertEquals(body,slideChunks(body).joinToString(""))
    val out=ByteArrayOutputStream()
    OfficeAndEpubConverter.exportNotebookToPptx("資料",listOf(body),emptyList(),out)
    System.getenv("MYNOTE_OFFICE_PROBE")?.let{File(it,"sample73.pptx").writeBytes(out.toByteArray())}
    val parts=xmlParts(out.toByteArray()).filterKeys{it.startsWith("ppt/slides/slide")}
    assertTrue(parts.size>1)
    assertTrue(parts.values.last().contains("最後の固有語"))
    assertTrue(parts.values.first().contains("😀"))
    assertFalse(parts.values.any{it.contains('�')})
  }
  @Test fun wordHasDocumentOnlyContent()=runBlocking{
    val out=ByteArrayOutputStream()
    val blocks=listOf(DocumentBlock(type=DocumentBlockType.HEADING_1,text="章"),DocumentBlock(text="固有語"),DocumentBlock(type=DocumentBlockType.BULLET,text="箇条書き"),DocumentBlock(type=DocumentBlockType.TABLE,tableRows=listOf(listOf("日本",""),listOf("A&B","資料"))),DocumentBlock(type=DocumentBlockType.CHECKLIST,checked=true,text="完了"))
    OfficeAndEpubConverter.exportNotebookToDocx("資料",emptyList(),emptyList(),out,blocks=blocks)
    System.getenv("MYNOTE_OFFICE_PROBE")?.let{File(it,"sample73.docx").writeBytes(out.toByteArray())}
    val xml=xmlParts(out.toByteArray()).getValue("word/document.xml")
    for(s in listOf("<w:numPr>","<w:tbl>","A&amp;B","固有語","☑ 完了","Heading1"))assertTrue(s,xml.contains(s))
  }
  @Test fun geometry(){
    assertEquals(90f,clockwise(30f,120f),0f)
    assertEquals(270f,clockwise(120f,30f),0f)
    val img=ImageItem(fileName="a",x=10f,y=30f,widthDp=80f,heightDp=40f,rotationDegrees=90f)
    val b=ObjectLayoutHelper.collectBounds(PageObjects(images=listOf(img))).single()
    assertEquals(30f,b.left,.01f)
    assertEquals(80f,b.height,.01f)
    val page=ObjectBoundsDp("p","p","p",0f,0f,500f,500f)
    assertEquals(-30f,ObjectLayoutHelper.computeAlignDeltas(listOf(b),ObjectAlignMode.LEFT,page)[b.key]!!.first,.01f)
  }
}
