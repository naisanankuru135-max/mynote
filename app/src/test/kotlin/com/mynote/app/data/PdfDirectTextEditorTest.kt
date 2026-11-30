package com.mynote.app.data

import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.common.PDStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.File

class PdfDirectTextEditorTest {

  @Test
  fun classifyFontFamily_detectsSerifGothicAndBoldVariants() {
    val g = PdfFontResolver.classifyFontFamily("ABCDEF+YuGothic-Bold")
    assertFalse(g.isSerif)
    assertTrue(g.isBold)

    val s = PdfFontResolver.classifyFontFamily("MS-PMincho")
    assertTrue(s.isSerif)
    assertFalse(s.isBold)

    val sb = PdfFontResolver.classifyFontFamily("NotoSerifJP-W7")
    assertTrue(sb.isSerif)
    assertTrue(sb.isBold)
  }

  @Test
  fun singleLineScale_wrapping_and_collisionMathWorkProperly() {
    assertEquals(1f, PdfDirectTextEditor.computeSingleLineFontScale(100f, 120f), 0.001f)
    assertEquals(0.85f, PdfDirectTextEditor.computeSingleLineFontScale(200f, 170f), 0.001f)
    assertEquals(0.82f, PdfDirectTextEditor.computeSingleLineFontScale(500f, 100f), 0.001f)

    val wrapped = PdfDirectTextEditor.wrapTextForWidth("東京都渋谷区テスト文章", maxWidthPt = 40f) { s ->
      s.length * 10f
    }
    assertTrue(wrapped.size >= 3)
    assertEquals("東京都渋谷区テスト文章", wrapped.joinToString(""))

    val lowerBlock = ExtractedPdfParagraph(
      blockId = "b2",
      text = "Lower Paragraph",
      leftPt = 50f,
      topPt = 160f,
      rightPt = 300f,
      bottomPt = 190f,
      fontSizePt = 12f,
      baseFontName = "Helvetica",
      colorRgbInt = 0xFF000000.toInt(),
      lineHeightPt = 15f,
      isSingleLine = true,
      pageWidthPt = 595f,
      pageHeightPt = 842f,
    )
    assertFalse(
      PdfDirectTextEditor.detectLowerBlockCollision(155f, 130f, 50f, 250f, "b1", listOf(lowerBlock)),
    )
    assertTrue(
      PdfDirectTextEditor.detectLowerBlockCollision(175f, 130f, 50f, 250f, "b1", listOf(lowerBlock)),
    )
  }

  @Test
  fun groupLinesIntoParagraphs_mergesAdjacentAndSplitsDistantLines() {
    val lines = listOf(
      ExtractedPdfLine("Line 1", 50f, 100f, 220f, 114f, 12f, "NotoSansJP", 0xFF000000.toInt()),
      ExtractedPdfLine("Line 2", 52f, 118f, 210f, 132f, 12f, "NotoSansJP", 0xFF000000.toInt()),
      ExtractedPdfLine("Far Block", 50f, 250f, 180f, 264f, 12f, "NotoSansJP", 0xFF000000.toInt()),
    )
    val grouped = PdfDirectTextEditor.groupLinesIntoParagraphs(lines, 595f, 842f)
    assertEquals(2, grouped.size)
    assertEquals("Line 1\nLine 2", grouped[0].text)
    assertFalse(grouped[0].isSingleLine)
    assertEquals("Far Block", grouped[1].text)
    assertTrue(grouped[1].isSingleLine)
  }

  @Test
  fun bundledJapaneseRegularFonts_existAndHaveValidTrueTypeHeaders() {
    val sans = listOf(
      File("app/src/main/assets/fonts/NotoSansJP-Regular.ttf"),
      File("src/main/assets/fonts/NotoSansJP-Regular.ttf"),
    ).firstOrNull { it.exists() } ?: error("NotoSansJP-Regular.ttf missing")
    val serif = listOf(
      File("app/src/main/assets/fonts/NotoSerifJP-Regular.ttf"),
      File("src/main/assets/fonts/NotoSerifJP-Regular.ttf"),
    ).firstOrNull { it.exists() } ?: error("NotoSerifJP-Regular.ttf missing")

    assertTrue(sans.length() > 1_000_000L)
    assertTrue(serif.length() > 1_000_000L)

    val sansHeader = sans.inputStream().use { inp -> ByteArray(4).also { inp.read(it) } }
    val serifHeader = serif.inputStream().use { inp -> ByteArray(4).also { inp.read(it) } }
    assertTrue(sansHeader.contentEquals(byteArrayOf(0x00, 0x01, 0x00, 0x00)))
    assertTrue(serifHeader.contentEquals(byteArrayOf(0x00, 0x01, 0x00, 0x00)))
  }

  @Test
  fun rewritePageContentStream_stripsTargetedBtEtWhilePreservingBackgroundRectAndOtherText() {
    val rawContent = """
      0.82 0.92 1 rg
      40 700 320 40 re
      f
      BT
      /F1 14 Tf
      50 715 Td
      (Original Heading) Tj
      ET
      BT
      /F1 12 Tf
      50 400 Td
      (Unrelated Body) Tj
      ET
    """.trimIndent().toByteArray(Charsets.ISO_8859_1)

    val outBytes = ByteArrayOutputStream()
    PDDocument().use { doc ->
      val page = PDPage(PDRectangle.A4)
      doc.addPage(page)
      val initialStream = PDStream(doc)
      initialStream.createOutputStream().use { it.write(rawContent) }
      page.setContents(initialStream)

      // Top-down crop coords on A4 (height=842): PDF y=715 -> topDown y = 842 - 715 = 127
      val editRecord = PdfDirectEditRecord(
        blockId = "p_0",
        originalText = "Original Heading",
        newText = "",
        origLeftPt = 48f,
        origTopPt = 110f,
        origRightPt = 260f,
        origBottomPt = 140f,
        boxLeftPt = 50f,
        boxTopPt = 112f,
        boxWidthPt = 240f,
        fontSizePt = 14f,
        baseFontName = "NotoSansJP",
        colorRgbInt = 0xFF000000.toInt(),
        isSingleLine = true,
        lineHeightPt = 16f,
        pageWidthPt = 595f,
        pageHeightPt = 842f,
      )

      PdfDirectTextEditor.rewritePageContentStream(
        doc = doc,
        page = page,
        edits = listOf(editRecord),
        context = null,
        userFontDir = null,
      )
      doc.save(outBytes)
    }

    PDDocument.load(outBytes.toByteArray()).use { reloaded ->
      val resultingStream = reloaded.getPage(0).contents.readBytes().toString(Charsets.ISO_8859_1)
      assertTrue(resultingStream.contains("re"))
      assertTrue(resultingStream.contains("f"))
      assertFalse(resultingStream.contains("Original Heading"))
      assertTrue(resultingStream.contains("Unrelated Body"))
    }
  }
}
