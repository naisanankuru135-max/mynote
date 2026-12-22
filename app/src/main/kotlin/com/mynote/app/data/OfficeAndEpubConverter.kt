package com.mynote.app.data

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.io.StringReader
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * G-24 / G-37: Pure-Kotlin OOXML (.docx / .pptx) & EPUB (.epub) Importer (auto-PDF conversion)
 * and OOXML Exporter (.docx Word report & .pptx PowerPoint presentation) with zero heavy third-party jars.
 */
object OfficeAndEpubConverter {

  data class ExtractedSection(
    val heading: String,
    val bodyParagraphs: List<String>,
  )

  fun parseDocxXml(documentXml: String): List<ExtractedSection> {
    val paragraphs = extractParagraphTextsFromXml(documentXml)
    return if (paragraphs.isEmpty()) emptyList() else listOf(ExtractedSection("Word ドキュメント", paragraphs))
  }

  fun parsePptxSlideXml(slideNumber: Int, slideXml: String, notesXml: String = ""): ExtractedSection {
    val texts = mutableListOf<String>()
    if (slideXml.isNotBlank()) texts += extractParagraphTextsFromXml(slideXml)
    if (notesXml.isNotBlank()) {
      texts += "── スピーカーノート ──"
      texts += extractParagraphTextsFromXml(notesXml)
    }
    val heading = texts.firstOrNull() ?: "スライド $slideNumber"
    val rest = if (texts.size > 1) texts.drop(1) else emptyList()
    return ExtractedSection("P.$slideNumber  $heading", rest)
  }

  private fun extractParagraphTextsFromXml(xml: String): List<String> {
    if (xml.isBlank()) return emptyList()
    val parser = runCatching {
      XmlPullParserFactory.newInstance()?.apply { isNamespaceAware = false }?.newPullParser()
    }.getOrNull()

    if (parser != null) {
      val paragraphs = mutableListOf<String>()
      parser.setInput(StringReader(xml))
      var inParagraph = false
      var inText = false
      val buf = StringBuilder()
      var ev = parser.eventType
      while (ev != XmlPullParser.END_DOCUMENT) {
        when (ev) {
          XmlPullParser.START_TAG -> {
            val tag = parser.name.orEmpty().substringAfterLast(':')
            if (tag == "p") {
              inParagraph = true
              buf.clear()
            } else if (tag == "t" && inParagraph) {
              inText = true
            } else if (tag == "tab" && inParagraph) {
              buf.append('\t')
            } else if (tag == "br" && inParagraph) {
              buf.append('\n')
            }
          }
          XmlPullParser.TEXT -> if (inText && inParagraph) buf.append(parser.text.orEmpty())
          XmlPullParser.END_TAG -> {
            val tag = parser.name.orEmpty().substringAfterLast(':')
            if (tag == "t") {
              inText = false
            } else if (tag == "p" && inParagraph) {
              val line = buf.toString().trim()
              if (line.isNotEmpty()) paragraphs += line
              inParagraph = false
            }
          }
        }
        ev = parser.next()
      }
      return paragraphs
    }

    // Fallback DOM parser for non-Android JVM environments (e.g., plain unit tests)
    val dbf = javax.xml.parsers.DocumentBuilderFactory.newInstance().apply { isNamespaceAware = false }
    val doc = dbf.newDocumentBuilder().parse(org.xml.sax.InputSource(StringReader(xml)))
    val result = mutableListOf<String>()
    fun walkCollectText(node: org.w3c.dom.Node, out: StringBuilder) {
      val name = node.nodeName.substringAfterLast(':')
      when (name) {
        "t" -> out.append(node.textContent.orEmpty())
        "tab" -> out.append('\t')
        "br" -> out.append('\n')
        else -> {
          val children = node.childNodes
          for (i in 0 until children.length) walkCollectText(children.item(i), out)
        }
      }
    }
    fun findParagraphs(node: org.w3c.dom.Node) {
      val name = node.nodeName.substringAfterLast(':')
      if (name == "p") {
        val sb = StringBuilder()
        walkCollectText(node, sb)
        val line = sb.toString().trim()
        if (line.isNotEmpty()) result += line
      } else {
        val children = node.childNodes
        for (i in 0 until children.length) findParagraphs(children.item(i))
      }
    }
    findParagraphs(doc.documentElement)
    return result
  }

  fun stripHtmlToParagraphs(html: String): List<String> {
    if (html.isBlank()) return emptyList()
    var clean = html
      .replace(Regex("(?is)<script[^>]*>.*?</script>"), " ")
      .replace(Regex("(?is)<style[^>]*>.*?</style>"), " ")
      .replace(Regex("(?is)<br\\s*/?>"), "\n")
      .replace(Regex("(?is)</(p|div|h1|h2|h3|h4|h5|h6|li|tr)>"), "\n")
      .replace(Regex("<[^>]+>"), "")
      .replace("&nbsp;", " ")
      .replace("&amp;", "&")
      .replace("&lt;", "<")
      .replace("&gt;", ">")
      .replace("&quot;", "\"")
    return clean.lines().map { it.trim() }.filter { it.isNotEmpty() }
  }

  suspend fun extractSectionsFromArchive(
    inputStream: InputStream,
    extensionLower: String,
    onSkippedMedia: (Int) -> Unit = {},
  ): List<ExtractedSection> = withContext(Dispatchers.IO) {
    val format = extensionLower.lowercase().removePrefix(".")
    var skipped = 0
    val slides=sortedMapOf<Int,Pair<String,String>>()
    val chapters=sortedMapOf<String,List<String>>()
    var document=emptyList<ExtractedSection>()
    var expanded=0L
    var retained=0
    var count=0
    val slide=Regex("ppt/(slides/slide|notesslides/notesslide)([0-9]+)[.]xml")
    val ctx=kotlinx.coroutines.currentCoroutineContext()
    ZipInputStream(inputStream).use { zip ->
      while(true){
        ctx.ensureActive()
        val entry=zip.nextEntry ?: break
        require(++count<=12000){"項目数が多すぎます"}
        val name=entry.name.lowercase()
        val part=slide.matchEntire(name)
        val use=when(format) {
          "docx" -> name=="word/document.xml"
          "pptx" -> part!=null
          "epub" -> name.substringAfterLast('.') in setOf("htm","html","xhtml")
          else -> false
        }
        if(use){
          val bytes=zip.limitedBytes(8*MIB){ctx.ensureActive()}
          retained+=bytes.size
          expanded+=bytes.size
          require(retained<=24*MIB){"本文の上限を超えました。ファイルを分けてください"}
          val text=bytes.toString(Charsets.UTF_8)
          when(format){
            "docx"-> document=parseDocxXml(text)
            "pptx"->{
              val id=part!!.groupValues[2].toInt()
              val old=slides[id] ?: ("" to "")
              slides[id]=if(name.startsWith("ppt/slides/")) text to old.second else old.first to text
            }
            "epub" -> chapters[entry.name]=stripHtmlToParagraphs(text)
          }
        }else{
          if("/media/" in name || "/charts/chart" in name || name.substringAfterLast('.') in setOf("jpg","jpeg","png","gif","svg","webp","mp4","mp3","bmp"))skipped++
          val buffer=ByteArray(16384)
          while(true){
            ctx.ensureActive()
            val n=zip.read(buffer)
            if(n<0)break
            expanded+=n
            require(expanded<=256L*MIB){"展開上限を超えました"}
          }
        }
        require(expanded<=256L*MIB)
      }
    }
    onSkippedMedia(skipped)
    when(format) {
      "docx"->document
      "pptx"->slides.keys.toList().mapNotNull{ num ->
        ctx.ensureActive()
        val (xml,notes)=slides.remove(num)!!
        if(xml.isBlank()) null else parsePptxSlideXml(num,xml,notes)
      }
      "epub"->chapters.entries.mapIndexedNotNull{ index,(name,paras)->
        if(paras.isEmpty())null else ExtractedSection("Chapter ${index+1}: ${name.substringAfterLast('/')}",paras)
      }
      else ->emptyList()
    }
  }

  /**
   * Converts extracted sections from `.docx` / `.pptx` / `.epub` into a clean paginated Android [PdfDocument].
   */
  suspend fun convertSectionsToPdf(
    sections: List<ExtractedSection>,
    outPdfFile: File,
    landscapeSlides: Boolean = false,
  ): Int = withContext(Dispatchers.IO) {
    val pageW = if (landscapeSlides) 842 else 595
    val pageH = if (landscapeSlides) 595 else 842
    val margin = 42f
    val contentW = (pageW - margin * 2).toInt()
    val headingPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
      color = Color.rgb(20, 45, 95)
      textSize = 18f
      typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }
    val bodyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
      color = Color.rgb(30, 35, 42)
      textSize = 11.5f
    }

    val pdf = PdfDocument()
    var pageCount = 0
    val safeSections = sections.ifEmpty { listOf(ExtractedSection("インポート文書", listOf("(テキスト抽出対象が空でした)"))) }

    var currentPage: PdfDocument.Page? = null
    var cursorY = margin

    fun startNewPage(): Canvas {
      currentPage?.let { pdf.finishPage(it) }
      currentPage=null
      require(pageCount<2000){"ページ数の上限を超えました"}
      pageCount++
      val info = PdfDocument.PageInfo.Builder(pageW, pageH, pageCount).create()
      val newPage = pdf.startPage(info)
      currentPage = newPage
      cursorY = margin
      return newPage.canvas.also { it.drawColor(Color.WHITE) }
    }

    try {
    var activeCanvas = startNewPage()
    for (section in safeSections) {
      kotlinx.coroutines.currentCoroutineContext().ensureActive()
      if (landscapeSlides && cursorY > margin + 20f) {
        activeCanvas = startNewPage()
      }
      val hLayout = StaticLayout.Builder.obtain(section.heading, 0, section.heading.length, headingPaint, contentW)
        .setAlignment(Layout.Alignment.ALIGN_NORMAL)
        .setLineSpacing(2f, 1.15f)
        .build()
      if (cursorY + hLayout.height > pageH - margin) {
        activeCanvas = startNewPage()
      }
      activeCanvas.save()
      activeCanvas.translate(margin, cursorY)
      hLayout.draw(activeCanvas)
      activeCanvas.restore()
      cursorY += hLayout.height + 10f

      for (para in section.bodyParagraphs) {
        kotlinx.coroutines.currentCoroutineContext().ensureActive()
        val pLayout = StaticLayout.Builder.obtain(para, 0, para.length, bodyPaint, contentW)
          .setAlignment(Layout.Alignment.ALIGN_NORMAL)
          .setLineSpacing(2f, 1.2f)
          .build()
        if (cursorY + pLayout.height > pageH - margin) {
          activeCanvas = startNewPage()
        }
        activeCanvas.save()
        activeCanvas.translate(margin, cursorY)
        pLayout.draw(activeCanvas)
        activeCanvas.restore()
        cursorY += pLayout.height + 7f
      }
      cursorY += 12f
    }
    currentPage?.let { pdf.finishPage(it) }
    currentPage=null
    outPdfFile.parentFile?.mkdirs()
    FileOutputStream(outPdfFile).use { fos -> pdf.writeTo(fos) }
    pageCount
    } finally {
      currentPage?.let{pdf.finishPage(it)}
      pdf.close()
    }
  }

  /**
   * G-37: Exports notebook pages (text + document blocks + rendered JPEG page thumbnails) to `.docx`.
   */
  suspend fun exportNotebookToDocx(
    title: String,
    pageTexts: List<String>,
    pageBitmaps: List<Bitmap>,
    outputStream: OutputStream,
    render: (suspend (Int) -> Bitmap)? = null,
    blocks:List<DocumentBlock> = emptyList(),
  ) = withContext(Dispatchers.IO) {
    ZipOutputStream(outputStream).use { zos ->
      fun writeEntry(name: String, bytes: ByteArray) {
        zos.putNextEntry(ZipEntry(name))
        zos.write(bytes)
        zos.closeEntry()
      }

      val mediaCount = if (render != null) pageTexts.size else pageBitmaps.size
      val sizes=mutableListOf<Pair<Long,Long>>()
      val numbered=blocks.any{it.type==DocumentBlockType.BULLET}
      if(numbered)writeEntry("word/numbering.xml", """
        <w:numbering xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">
          <w:abstractNum w:abstractNumId="0">
            <w:multiLevelType w:val="singleLevel"/>
            <w:lvl w:ilvl="0">
              <w:start w:val="1"/><w:numFmt w:val="bullet"/><w:lvlText w:val="•"/>
              <w:lvlJc w:val="left"/><w:pPr><w:ind w:left="420" w:hanging="300"/></w:pPr>
            </w:lvl>
          </w:abstractNum>
          <w:num w:numId="1"><w:abstractNumId w:val="0"/></w:num>
        </w:numbering>
      """.trimIndent().toByteArray())
      val contentTypes = buildString {
        append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        append("""<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">""")
        append("""<Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>""")
        append("""<Default Extension="xml" ContentType="application/xml"/>""")
        append("""<Default Extension="jpg" ContentType="image/jpeg"/>""")
        if(numbered)append("""<Override PartName="/word/numbering.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.numbering+xml"/>""")
        append("""<Override PartName="/word/document.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml"/>""")
        append("""</Types>""")
      }
      writeEntry("[Content_Types].xml", contentTypes.toByteArray(Charsets.UTF_8))

      val rootRels = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="word/document.xml"/>
</Relationships>""".trimIndent()
      writeEntry("_rels/.rels", rootRels.toByteArray(Charsets.UTF_8))

      val docRels = buildString {
        append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        append("""<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">""")
        if(numbered)append("""<Relationship Id="rNumber" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/numbering" Target="numbering.xml"/>""")
        for (i in 0 until mediaCount) {
          append("""<Relationship Id="rImg$i" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/image" Target="media/page_${i + 1}.jpg"/>""")
        }
        append("""</Relationships>""")
      }
      writeEntry("word/_rels/document.xml.rels", docRels.toByteArray(Charsets.UTF_8))

      repeat(mediaCount) { idx ->
        val bmp = render?.invoke(idx) ?: pageBitmaps[idx]
        try {
          val fit=minOf(5400000.0/bmp.width,7600000.0/bmp.height)
          sizes.add((fit*bmp.width).toLong() to (fit*bmp.height).toLong())
          zos.putNextEntry(ZipEntry("word/media/page_${idx + 1}.jpg"))
          check(bmp.compress(Bitmap.CompressFormat.JPEG,86,zos))
          zos.closeEntry()
        } finally { if (render != null) bmp.recycle() }
      }

      val docXml = buildDocxDocumentXml(title, pageTexts, mediaCount,blocks,sizes)
      writeEntry("word/document.xml", docXml.toByteArray(Charsets.UTF_8))
    }
  }

  internal fun buildDocxDocumentXml(title: String, pageTexts: List<String>, imageCount: Int, blocks:List<DocumentBlock> = emptyList(),sizes:List<Pair<Long,Long>> = emptyList()): String = buildString {
    append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
    append("""<w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships" xmlns:wp="http://schemas.openxmlformats.org/drawingml/2006/wordprocessingDrawing" xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main" xmlns:pic="http://schemas.openxmlformats.org/drawingml/2006/picture">""")
    append("<w:body>")
    append(wParagraph(title, bold = true, fontSizeHalfPt = 36))
    for(block in blocks){
      if(block.breakBefore)append("""<w:p><w:r><w:br w:type="page"/></w:r></w:p>""")
      if(block.type==DocumentBlockType.TABLE && block.tableRows.isNotEmpty()){
        val cols=block.tableRows.maxOf{it.size}.coerceAtLeast(1)
        append("<w:tbl><w:tblPr/><w:tblGrid>")
        repeat(cols){append("<w:gridCol/>")}
        append("</w:tblGrid>")
        block.tableRows.forEach{row->
          append("<w:tr>")
          repeat(cols){i->
            append("<w:tc>")
            row.getOrNull(i).orEmpty().lines().forEach{append(wParagraph(it))}
            append("</w:tc>")
          }
          append("</w:tr>")
        }
        append("</w:tbl>")
      }else{
        val level=when(block.type){DocumentBlockType.HEADING_1->1;DocumentBlockType.HEADING_2->2;else->0}
        val text=if(block.type==DocumentBlockType.BULLET)block.text else block.printText()
        val extra=text.length-block.text.length
        append("<w:p><w:pPr>")
        if(block.type==DocumentBlockType.BULLET)append("""<w:numPr><w:ilvl w:val="0"/><w:numId w:val="1"/></w:numPr>""")
        if(level>0)append("""<w:pStyle w:val="Heading$level"/><w:outlineLvl w:val="${level-1}"/>""")
        append("</w:pPr>")
        val edges=(listOf(0,text.length)+block.ranges.flatMap{listOf(it.from+extra,it.end+extra)}).filter{it in 0..text.length}.distinct().sorted()
        edges.zipWithNext{a,b->
          val styles=block.ranges.filter{a>=it.from+extra && b<=it.end+extra}
          append("<w:r><w:rPr>")
          if(level>0||styles.any{it.style=="bold"})append("<w:b/>")
          if(styles.any{it.style=="marker"})append("""<w:highlight w:val="yellow"/>""")
          append("</w:rPr>")
          text.substring(a,b).lines().forEachIndexed{i,line->
            if(i>0)append("<w:br/>")
            append("""<w:t xml:space="preserve">${escapeXml(line)}</w:t>""")
          }
          append("</w:r>")
        }
        append("</w:p>")
      }
    }
    val maxPages = maxOf(pageTexts.size, imageCount).coerceAtLeast(1)
    for (i in 0 until maxPages) {
      append(wParagraph("Page ${i + 1}", bold = true, fontSizeHalfPt = 26))
      val txt = pageTexts.getOrNull(i).orEmpty()
      if (txt.isNotBlank()) {
        txt.lines().forEach { line ->
          if (line.isNotBlank()) append(wParagraph(line))
        }
      }
      if (i < imageCount) {
        val (w,h)=sizes.getOrNull(i)?: (5400000L to 7600000L)
        append(wInlineImage("rImg$i", i + 1, w,h))
      }
    }
    append("<w:sectPr/></w:body></w:document>")
  }

  private fun wParagraph(text: String, bold: Boolean = false, fontSizeHalfPt: Int = 22): String {
    val esc = escapeXml(text)
    val rPr = buildString {
      append("<w:rPr>")
      if (bold) append("<w:b/>")
      append("""<w:sz w:val="$fontSizeHalfPt"/>""")
      append("</w:rPr>")
    }
    return """<w:p><w:r>$rPr<w:t xml:space="preserve">$esc</w:t></w:r></w:p>"""
  }

  private fun wInlineImage(relId: String, docPrId: Int, cx: Long, cy: Long): String =
    """<w:p><w:r><w:drawing><wp:inline><wp:extent cx="$cx" cy="$cy"/><wp:docPr id="$docPrId" name="Page$docPrId"/><a:graphic><a:graphicData uri="http://schemas.openxmlformats.org/drawingml/2006/picture"><pic:pic><pic:nvPicPr><pic:cNvPr id="$docPrId" name="Page$docPrId"/><pic:cNvPicPr/></pic:nvPicPr><pic:blipFill><a:blip r:embed="$relId"/><a:stretch><a:fillRect/></a:stretch></pic:blipFill><pic:spPr><a:xfrm><a:off x="0" y="0"/><a:ext cx="$cx" cy="$cy"/></a:xfrm><a:prstGeom prst="rect"><a:avLst/></a:prstGeom></pic:spPr></pic:pic></a:graphicData></a:graphic></wp:inline></w:drawing></w:r></w:p>"""

  /**
   * G-37: Exports notebook pages as a valid 16:9 PowerPoint `.pptx` deck with embedded page renders & speaker notes.
   */
  suspend fun exportNotebookToPptx(
    title: String,
    pageTexts: List<String>,
    pageBitmaps: List<Bitmap>,
    outputStream: OutputStream,
    render: (suspend (Int) -> Bitmap)? = null,
  ) = withContext(Dispatchers.IO) {
    val slides=(0 until maxOf(pageTexts.size,pageBitmaps.size,1)).flatMap{ page->
      slideChunks(pageTexts.getOrNull(page).orEmpty()).mapIndexed{part,text->Triple(page,part,text)}
    }
    val slideCount=slides.size
    ZipOutputStream(outputStream).use { zos ->
      fun writeEntry(name: String, bytes: ByteArray) {
        zos.putNextEntry(ZipEntry(name))
        zos.write(bytes)
        zos.closeEntry()
      }

      val contentTypes = buildString {
        append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        append("""<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">""")
        append("""<Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>""")
        append("""<Default Extension="xml" ContentType="application/xml"/>""")
        append("""<Default Extension="jpg" ContentType="image/jpeg"/>""")
        append("""$THEME_TYPE<Override PartName="/ppt/presentation.xml" ContentType="application/vnd.openxmlformats-officedocument.presentationml.presentation.main+xml"/>""")
        append("""<Override PartName="/ppt/slideLayouts/slideLayout1.xml" ContentType="application/vnd.openxmlformats-officedocument.presentationml.slideLayout+xml"/>""")
        append("""<Override PartName="/ppt/slideMasters/slideMaster1.xml" ContentType="application/vnd.openxmlformats-officedocument.presentationml.slideMaster+xml"/>""")
        for (i in 1..slideCount) {
          append("""<Override PartName="/ppt/slides/slide$i.xml" ContentType="application/vnd.openxmlformats-officedocument.presentationml.slide+xml"/>""")
        }
        append("""</Types>""")
      }
      writeEntry("[Content_Types].xml", contentTypes.toByteArray(Charsets.UTF_8))

      writeEntry(
        "_rels/.rels",
        """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="ppt/presentation.xml"/>
</Relationships>""".trimIndent().toByteArray(Charsets.UTF_8),
      )

      val presRels = buildString {
        append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        append("""<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">""")
        append("""<Relationship Id="rIdMaster1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/slideMaster" Target="slideMasters/slideMaster1.xml"/>""")
        for (i in 1..slideCount) {
          append("""<Relationship Id="rSlide$i" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/slide" Target="slides/slide$i.xml"/>""")
        }
        append("""</Relationships>""")
      }
      writeEntry("ppt/_rels/presentation.xml.rels", presRels.toByteArray(Charsets.UTF_8))

      val presXml = buildString {
        append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        append("""<p:presentation xmlns:p="http://schemas.openxmlformats.org/presentationml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">""")
        append("""<p:sldMasterIdLst><p:sldMasterId id="2147483648" r:id="rIdMaster1"/></p:sldMasterIdLst><p:sldIdLst>""")
        for (i in 1..slideCount) {
          append("""<p:sldId id="${255 + i}" r:id="rSlide$i"/>""")
        }
        append("""</p:sldIdLst><p:sldSz cx="12192000" cy="6858000" type="screen16x9"/><p:notesSz cx="6858000" cy="9144000"/></p:presentation>""")
      }
      writeEntry("ppt/presentation.xml", presXml.toByteArray(Charsets.UTF_8))

      // Minimal Slide Master + Slide Layout required by PowerPoint/LibreOffice
      writeEntry("ppt/theme/theme1.xml",SLIDE_THEME.toByteArray(Charsets.UTF_8))
      writeEntry(
        "ppt/slideMasters/slideMaster1.xml",
        """<?xml version="1.0" encoding="UTF-8" standalone="yes"?><p:sldMaster xmlns:p="http://schemas.openxmlformats.org/presentationml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships"><p:cSld><p:spTree><p:nvGrpSpPr><p:cNvPr id="1" name=""/><p:cNvGrpSpPr/><p:nvPr/></p:nvGrpSpPr><p:grpSpPr/></p:spTree></p:cSld>${SLIDE_COLORS}<p:sldLayoutIdLst><p:sldLayoutId id="2147483649" r:id="rIdLayout1"/></p:sldLayoutIdLst></p:sldMaster>""".toByteArray(Charsets.UTF_8),
      )
      writeEntry(
        "ppt/slideMasters/_rels/slideMaster1.xml.rels",
        """<?xml version="1.0" encoding="UTF-8" standalone="yes"?><Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships"><Relationship Id="rIdLayout1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/slideLayout" Target="../slideLayouts/slideLayout1.xml"/>$THEME_LINK</Relationships>""".toByteArray(Charsets.UTF_8),
      )
      writeEntry(
        "ppt/slideLayouts/slideLayout1.xml",
        """<?xml version="1.0" encoding="UTF-8" standalone="yes"?><p:sldLayout xmlns:p="http://schemas.openxmlformats.org/presentationml/2006/main" type="blank"><p:cSld><p:spTree><p:nvGrpSpPr><p:cNvPr id="1" name=""/><p:cNvGrpSpPr/><p:nvPr/></p:nvGrpSpPr><p:grpSpPr/></p:spTree></p:cSld></p:sldLayout>""".toByteArray(Charsets.UTF_8),
      )
      writeEntry(
        "ppt/slideLayouts/_rels/slideLayout1.xml.rels",
        """<?xml version="1.0" encoding="UTF-8" standalone="yes"?><Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships"><Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/slideMaster" Target="../slideMasters/slideMaster1.xml"/></Relationships>""".toByteArray(Charsets.UTF_8),
      )

      for (i in 0 until slideCount) {
        val slideNum = i + 1
        val (source,part,content)=slides[i]
        val hasImg = part==0 && ((render != null && source in pageTexts.indices) || source < pageBitmaps.size)
        if (hasImg) {
          val bmp = render?.invoke(source) ?: pageBitmaps[source]
          try {
            zos.putNextEntry(ZipEntry("ppt/media/slide_img_$slideNum.jpg"))
            check(bmp.compress(Bitmap.CompressFormat.JPEG,88,zos))
            zos.closeEntry()
          } finally { if (render != null) bmp.recycle() }
        }
        val slideRels = buildString {
          append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
          append("""<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">""")
          append("""<Relationship Id="rLayout" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/slideLayout" Target="../slideLayouts/slideLayout1.xml"/>""")
          if (hasImg) {
            append("""<Relationship Id="rImg" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/image" Target="../media/slide_img_$slideNum.jpg"/>""")
          }
          append("""</Relationships>""")
        }
        writeEntry("ppt/slides/_rels/slide$slideNum.xml.rels", slideRels.toByteArray(Charsets.UTF_8))
        val slideXml = buildPptxSlideXml("$title - P.${source+1}"+if(part>0)" 続き ${part+1}" else "",content,hasImg)
        writeEntry("ppt/slides/slide$slideNum.xml", slideXml.toByteArray(Charsets.UTF_8))
      }
    }
  }

  internal fun buildPptxSlideXml(slideTitle: String, bodyText: String, hasImage: Boolean): String = buildString {
    append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
    append("""<p:sld xmlns:p="http://schemas.openxmlformats.org/presentationml/2006/main" xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">""")
    append("""<p:cSld><p:spTree><p:nvGrpSpPr><p:cNvPr id="1" name=""/><p:cNvGrpSpPr/><p:nvPr/></p:nvGrpSpPr><p:grpSpPr/>""")
    val titleEsc = escapeXml(slideTitle)
    val bodyEsc = escapeXml(bodyText).replace("\n","</a:t></a:r><a:br/><a:r><a:rPr lang=\"ja-JP\" sz=\"1400\"/><a:t>")
    append("""<p:sp><p:nvSpPr><p:cNvPr id="2" name="Title"/><p:cNvSpPr/><p:nvPr/></p:nvSpPr><p:spPr><a:xfrm><a:off x="457200" y="274638"/><a:ext cx="11277600" cy="600000"/></a:xfrm></p:spPr><p:txBody><a:bodyPr/><a:lstStyle/><a:p><a:r><a:rPr lang="ja-JP" sz="2400" b="1"/><a:t>$titleEsc</a:t></a:r></a:p></p:txBody></p:sp>""")
    if (hasImage) {
      append("""<p:pic><p:nvPicPr><p:cNvPr id="3" name="PageImage"/><p:cNvPicPr/><p:nvPr/></p:nvPicPr><p:blipFill><a:blip r:embed="rImg"/><a:stretch><a:fillRect/></a:stretch></p:blipFill><p:spPr><a:xfrm><a:off x="457200" y="960000"/><a:ext cx="6200000" cy="5400000"/></a:xfrm><a:prstGeom prst="rect"><a:avLst/></a:prstGeom></p:spPr></p:pic>""")
    }
    if (bodyEsc.isNotEmpty()) {
      val txX = if (hasImage) 6900000L else 457200L
      val txW = if (hasImage) 4800000L else 11277600L
      append("""<p:sp><p:nvSpPr><p:cNvPr id="4" name="Content"/><p:cNvSpPr/><p:nvPr/></p:nvSpPr><p:spPr><a:xfrm><a:off x="$txX" y="960000"/><a:ext cx="$txW" cy="5400000"/></a:xfrm></p:spPr><p:txBody><a:bodyPr wrap="square"/><a:lstStyle/><a:p><a:r><a:rPr lang="ja-JP" sz="1400"/><a:t>$bodyEsc</a:t></a:r></a:p></p:txBody></p:sp>""")
    }
    append("""</p:spTree></p:cSld></p:sld>""")
  }

  private fun escapeXml(raw: String): String =
    raw.replace("&", "&amp;")
      .replace("<", "&lt;")
      .replace(">", "&gt;")
      .replace("\"", "&quot;")
      .replace("'", "&apos;")
}
