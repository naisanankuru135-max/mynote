package com.mynote.app

import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerInputEventHandler
import com.mynote.app.data.FileNotebookRepository
import com.mynote.app.data.HandwritingAiEngine
import com.mynote.app.data.ImageItem
import com.mynote.app.data.MediaGarbageCollector
import com.mynote.app.data.PageObjects
import com.mynote.app.data.PaperGradientMath
import com.mynote.app.data.PdfDirectEditRecord
import com.mynote.app.data.PdfDirectTextEditor
import com.mynote.app.data.SecretStorage
import com.mynote.app.data.ShapeItem
import com.mynote.app.data.ShapeRecognizer
import com.mynote.app.data.ShapeType
import com.mynote.app.data.StickyNoteItem
import com.mynote.app.data.StrokeTransform
import com.mynote.app.data.SvgRenderer
import com.mynote.app.data.TextBoxItem
import com.mynote.app.ui.editor.CanvasObjectHitTester
import com.mynote.app.ui.editor.CanvasObjectKind
import com.mynote.app.ui.editor.pointerInputWithSiblingFallthrough
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.common.PDStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

@org.junit.runner.RunWith(org.robolectric.RobolectricTestRunner::class)
@org.robolectric.annotation.Config(sdk=[33])
class V33FeaturesTest {

  @get:Rule
  val tmpDir = TemporaryFolder()

  @Test
  fun symSpellLoadsDictionaryAndExcludesNumbersAcronymsPersonal() {
    val freqData = """
      hello 5000000
      world 4000000
      theorem 120000
      calculus 80000
    """.trimIndent()
    HandwritingAiEngine.loadDictionaryFromStream(ByteArrayInputStream(freqData.toByteArray()))

    val issues = HandwritingAiEngine.checkSpelling(
      text = "Helo NASA 2026 mycustomterm theorim",
      personalDictionary = listOf("mycustomterm"),
    )
    val words = issues.map { it.word.lowercase() }
    assertTrue("Expected 'helo' flagged: $issues", "helo" in words)
    assertTrue("Expected 'theorim' flagged: $issues", "theorim" in words)
    assertFalse("Expected acronym 'NASA' skipped", "nasa" in words)
    assertFalse("Expected personal dictionary term skipped", "mycustomterm" in words)

    val heloIssue = issues.first { it.word.equals("Helo", ignoreCase = true) }
    assertTrue("Expected 'hello' in suggestions: ${heloIssue.suggestions}", "hello" in heloIssue.suggestions)
  }

  @Test
  fun mathSolverHandlesUnaryPowerPrecedenceImplicitMulAndZeroProbe() {
    val powerRes = HandwritingAiEngine.evaluateIfTrailingEquals("-2^2 =")
    assertNotNull(powerRes)
    assertEquals("-4", powerRes!!.answer)

    val implicitEq = HandwritingAiEngine.evaluateIfTrailingEquals("2(x+3) = 14")
    assertNotNull(implicitEq)
    assertEquals("x = 4", implicitEq!!.answer)

    val piRes = HandwritingAiEngine.evaluateIfTrailingEquals("2pi =")
    assertNotNull(piRes)
    assertTrue("Expected ~6.283 for 2pi, got ${piRes!!.answer}", piRes.answer?.startsWith("6.28") == true)

    val invX = HandwritingAiEngine.evaluateIfTrailingEquals("1/x = 2")
    assertNotNull(invX)
    assertTrue(invX!!.needsAiFallback)
  }

  @Test
  fun searchTokenizerSupportsSingleKanjiAndCjkBigrams() {
    val kanjiTokens = FileNotebookRepository.tokenizeSearchQuery("木")
    assertTrue(kanjiTokens.contains("木"))

    val phraseTokens = FileNotebookRepository.tokenizeSearchQuery("量子力学")
    assertTrue(phraseTokens.contains("量子"))
    assertTrue(phraseTokens.contains("子力"))
    assertTrue(phraseTokens.contains("力学"))
    assertTrue(phraseTokens.contains("量"))
  }

  @Test
  fun partialSegmentSplitCutsFastStraightLineMiddle() {
    val fastLine = listOf(0f to 50f, 100f to 50f)
    val split = StrokeTransform.splitPolylineByCircle(fastLine, centerX = 50f, centerY = 50f, radiusDp = 10f)
    assertNotNull(split)
    assertEquals(2, split!!.size)
    assertTrue(split[0].last().first < 45f)
    assertTrue(split[1].first().first > 55f)
  }

  @Test
  fun recognizerDetectsArrowAndScratchSensitivity() {
    val arrowPoints = listOf(
      Offset(20f, 100f),
      Offset(70f, 100f),
      Offset(120f, 100f),
      Offset(170f, 100f),
      Offset(220f, 100f),
      Offset(195f, 82f),
      Offset(220f, 100f),
      Offset(195f, 118f),
    )
    val shape = ShapeRecognizer.recognizePoints(arrowPoints, 0xFF000000L, 4f)
    assertNotNull(shape)
    assertEquals(ShapeType.ARROW, shape!!.type)

    val lightZigzag = listOf(
      Offset(0f, 0f),
      Offset(30f, 12f),
      Offset(0f, 24f),
      Offset(30f, 36f),
      Offset(0f, 48f),
      Offset(30f, 60f),
      Offset(0f, 72f),
      Offset(30f, 84f),
      Offset(0f, 96f),
      Offset(30f, 108f),
      Offset(0f, 120f),
    )
    assertTrue(ShapeRecognizer.isScratchOutPoints(lightZigzag, sensitivity = 0.9f))
  }

  @Test
  fun rayCastingPolygonAndConnectorSyncWorkAccurately() {
    val lShape = listOf(
      0f to 0f,
      100f to 0f,
      100f to 40f,
      40f to 40f,
      40f to 100f,
      0f to 100f,
    )
    assertTrue(StrokeTransform.isPointInPolygon(20f, 80f, lShape))
    assertFalse(StrokeTransform.isPointInPolygon(80f, 80f, lShape))

    val boxA = ShapeItem(id = "a", type = ShapeType.RECTANGLE, x1 = 0f, y1 = 0f, x2 = 100f, y2 = 100f, strokeColorHex = 0xFF000000L)
    val boxB = ShapeItem(id = "b", type = ShapeType.RECTANGLE, x1 = 300f, y1 = 0f, x2 = 400f, y2 = 100f, strokeColorHex = 0xFF000000L)
    val conn = ShapeItem(
      id = "c",
      type = ShapeType.ARROW,
      x1 = 0f,
      y1 = 0f,
      x2 = 10f,
      y2 = 10f,
      strokeColorHex = 0xFF000000L,
      isConnector = true,
      fromShapeId = "a",
      toShapeId = "b",
    )
    val synced = StrokeTransform.syncConnectorEndpoints(listOf(boxA, boxB, conn))
    val updatedConn = synced.first { it.id == "c" }
    assertTrue(abs(updatedConn.x1 - 100f) < 1f)
    assertTrue(abs(updatedConn.y1 - 50f) < 1f)
    assertTrue(abs(updatedConn.x2 - 300f) < 1f)
    assertTrue(abs(updatedConn.y2 - 50f) < 1f)
  }

  @Test
  fun svgParserSupportsSTAndArcCommands() {
    val path = SvgRenderer.parseSvgPath("M 0 0 S 10 20 30 0 T 60 0 A 15 15 0 0 1 90 0 Z")
    assertNotNull(path)
  }

  @Test
  fun gradientMathReachesCornersAt135Deg() {
    val ep = PaperGradientMath.endpoints(135f, 0f, 0f, 400f, 800f)
    val rad = Math.toRadians(135.0)
    val dx = cos(rad).toFloat()
    val dy = sin(rad).toFloat()
    val startProj = ep.startX * dx + ep.startY * dy
    val endProj = ep.endX * dx + ep.endY * dy
    val corners = listOf(0f to 0f, 400f to 0f, 0f to 800f, 400f to 800f)
    corners.forEach { (cx, cy) ->
      val proj = cx * dx + cy * dy
      assertTrue("Corner ($cx,$cy) proj=$proj outside [$startProj, $endProj]", proj >= startProj - 0.5f && proj <= endProj + 0.5f)
    }
  }

  @Test
  fun hitTesterHandlesRotatedImageAndExplicitStickySize() {
    val img = ImageItem(id = "img1", fileName = "a.png", x = 100f, y = 100f, widthDp = 200f, heightDp = 60f, rotationDegrees = 90f)
    val sticky = StickyNoteItem(id = "st1", x = 400f, y = 400f, widthDp = 280f, heightDp = 150f, isExpanded = true)
    val tb = TextBoxItem(id = "tb1", x = 100f, y = 400f, widthDp = 120f, text = "long line wrapping across multiple visual lines inside the box", fontSizeSp = 18f)
    val objs = PageObjects(images = listOf(img), stickyNotes = listOf(sticky), textBoxes = listOf(tb))

    val hitRotated = CanvasObjectHitTester.hitTest(objs, 200f, 210f)
    assertEquals(CanvasObjectKind.IMAGE, hitRotated?.kind)
    assertNull(CanvasObjectHitTester.hitTest(objs, 290f, 130f))

    val hitSticky = CanvasObjectHitTester.hitTest(objs, 660f, 520f)
    assertEquals(CanvasObjectKind.STICKY_NOTE, hitSticky?.kind)

    val hitWrappedTb = CanvasObjectHitTester.hitTest(objs, 140f, 470f)
    assertEquals(CanvasObjectKind.TEXT_BOX, hitWrappedTb?.kind)
  }

  @Test
  fun pdfDirectEditorSelectiveTjReplacementPreservesNeighbors() {
    com.tom_roush.pdfbox.android.PDFBoxResourceLoader.init(org.robolectric.RuntimeEnvironment.getApplication())
    val rawContent = """
      BT
      /F1 12 Tf
      50 700 Td
      (KeepMe) Tj
      0 -40 Td
      (ReplaceTarget) Tj
      ET
    """.trimIndent()
    val outBytes = ByteArrayOutputStream()
    PDDocument().use { doc ->
      val page = PDPage(PDRectangle(600f, 800f))
      doc.addPage(page)
      val stream = PDStream(doc, ByteArrayInputStream(rawContent.toByteArray(Charsets.ISO_8859_1)))
      page.setContents(stream)

      val record = PdfDirectEditRecord(
        blockId = "b1",
        originalText = "ReplaceTarget",
        newText = "UpdatedValue",
        origLeftPt = 40f,
        origTopPt = 125f,
        origRightPt = 200f,
        origBottomPt = 155f,
        boxLeftPt = 50f,
        boxTopPt = 130f,
        boxWidthPt = 180f,
        fontSizePt = 12f,
        baseFontName = "NotoSansJP",
        pageWidthPt = 600f,
        pageHeightPt = 800f,
      )

      PdfDirectTextEditor.rewritePageContentStream(
        doc = doc,
        page = page,
        edits = listOf(record),
        context = null,
        userFontDir = null,
      )
      doc.save(outBytes)
    }

    PDDocument.load(outBytes.toByteArray()).use { reloaded ->
      val resultingStream = reloaded.getPage(0).contents.readBytes().toString(Charsets.ISO_8859_1)
      assertTrue(com.tom_roush.pdfbox.text.PDFTextStripper().getText(reloaded).contains("UpdatedValue"))
      assertTrue("Expected KeepMe preserved inside same BT..ET: $resultingStream", resultingStream.contains("KeepMe"))
      assertFalse("Expected ReplaceTarget removed: $resultingStream", resultingStream.contains("ReplaceTarget"))
    }
  }

  @Test
  fun mediaGcAndSecretStorageAliasIsolationWork() {
    val root = tmpDir.newFolder("notebooks")
    val cache = tmpDir.newFolder("cache")
    val exports = File(cache, "exports").apply { mkdirs() }

    val now = 1_000_000_000L
    val oldTmp = File(root, "crash.tmp").apply {
      writeText("x")
      setLastModified(now - 5_000_000L)
    }
    val freshTmp = File(root, "active.tmp").apply {
      writeText("x")
      setLastModified(now - 10_000L)
    }
    val oldExp = File(exports, "old.pdf").apply {
      writeText("pdf")
      setLastModified(now - 90_000_000L)
    }

    val deleted = MediaGarbageCollector.pruneWorkspaceGarbage(root, cache, nowMs = now)
    assertEquals(2, deleted)
    assertFalse(oldTmp.exists())
    assertTrue(freshTmp.exists())
    assertFalse(oldExp.exists())

    val secA = SecretStorage(tmpDir.newFile("a.bin"), keyAlias = "alias_gemini")
    val secB = SecretStorage(tmpDir.newFile("b.bin"), keyAlias = "alias_drive")
    secA.saveApiKey("gem-key-123")
    secB.saveApiKey("drv-token-456")
    assertEquals("gem-key-123", secA.loadApiKey())
    assertEquals("drv-token-456", secB.loadApiKey())
  }

  @Test
  fun pointerInputWithSiblingFallthroughUsesKeyOnlyForEquality() {
    val c1 = 1
    val c2 = 2
    val h1 = PointerInputEventHandler { if (c1 > 0) Unit }
    val h2 = PointerInputEventHandler { if (c2 > 0) Unit }
    val modA = Modifier.pointerInputWithSiblingFallthrough(key1 = Unit, pointerInputEventHandler = h1)
    val modB = Modifier.pointerInputWithSiblingFallthrough(key1 = Unit, pointerInputEventHandler = h2)
    val modDifferentKey = Modifier.pointerInputWithSiblingFallthrough(key1 = "other", pointerInputEventHandler = h1)

    assertEquals(modA, modB)
    assertEquals(modA.hashCode(), modB.hashCode())
    assertNotEquals(modA, modDifferentKey)
  }
}
