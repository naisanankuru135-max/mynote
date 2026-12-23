package com.mynote.app

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import com.mynote.app.data.AnkiApkgExporter
import com.mynote.app.data.AppSettings
import com.mynote.app.data.AppThemePreset
import com.mynote.app.data.BrushCurvePoints
import com.mynote.app.data.BrushStampShape
import com.mynote.app.data.BrushTextureKind
import com.mynote.app.data.CadMeasurementEngine
import com.mynote.app.data.CollabCommentPayload
import com.mynote.app.data.CollabOp
import com.mynote.app.data.CollabOpKind
import com.mynote.app.data.CollabRoomHub
import com.mynote.app.data.CustomBrushEngine
import com.mynote.app.data.CustomBrushProfile
import com.mynote.app.data.DiagramBeautifierAndPptxExporter
import com.mynote.app.data.EmailToNoteConfig
import com.mynote.app.data.EmailToNoteManager
import com.mynote.app.data.EraserMode
import com.mynote.app.data.HandwritingBeautifier
import com.mynote.app.data.InfiniteCanvasTilingExporter
import com.mynote.app.data.InfiniteTileSize
import com.mynote.app.data.LocalHttpMirrorServer
import com.mynote.app.data.NormalizedPoint
import com.mynote.app.data.PageCommentReply
import com.mynote.app.data.PageCommentThread
import com.mynote.app.data.PageMeta
import com.mynote.app.data.PageObjects
import com.mynote.app.data.PageScaleConfig
import com.mynote.app.data.RealWorldUnit
import com.mynote.app.data.ShapeItem
import com.mynote.app.data.ShapeType
import com.mynote.app.data.SmartInkReflowEngine
import com.mynote.app.data.StemStructuredSolver
import com.mynote.app.data.StemStructuredSolver.StemAngleMode
import com.mynote.app.data.StemStructuredSolver.StemRoundingMode
import com.mynote.app.data.StickyNoteItem
import com.mynote.app.data.StrokePostEditEngine
import com.mynote.app.data.TapeItem
import com.mynote.app.data.TextBoxItem
import com.mynote.app.data.WikiLang
import com.mynote.app.data.WikipediaApiClient
import com.mynote.app.ui.theme.einkColorDisplayName
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.Base64
import java.util.zip.ZipInputStream
import kotlin.math.PI
import kotlin.math.abs

class V40FeaturesTest {

  private val json = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
  }

  @Test
  fun infinite_canvas_tiling_computes_non_empty_a4_tiles_and_skips_blank_regions() {
    val contentBoxes = listOf(
      Rect(40f, 40f, 300f, 300f),      // col 0, row 0
      Rect(1620f, 1200f, 1800f, 1500f), // col 2, row 1
    )
    val tiles = InfiniteCanvasTilingExporter.computeNonEmptyTiles(contentBoxes, InfiniteTileSize.A4_PORTRAIT)
    assertEquals(2, tiles.size)
    assertEquals(0 to 0, tiles[0].row to tiles[0].col)
    assertEquals(1 to 2, tiles[1].row to tiles[1].col)

    val emptyTiles = InfiniteCanvasTilingExporter.computeNonEmptyTiles(emptyList(), InfiniteTileSize.B5_PORTRAIT)
    assertEquals(1, emptyTiles.size)
    assertEquals(InfiniteTileSize.B5_PORTRAIT.widthDp, emptyTiles.first().worldRect.width, 0.1f)
  }

  @Test
  fun anki_apkg_exporter_checksum_card_extraction_and_zip_structure() {
    val csum = AnkiApkgExporter.computeAnkiFieldChecksum("Mitochondria")
    assertTrue(csum in 0L..0xFFFFFFFFL)

    val page = PageMeta(id = "p1")
    val objs = PageObjects(
      tapes = listOf(TapeItem(x = 50f, y = 100f, widthDp = 120f, heightDp = 30f, label = "ATP synthesis", fsrsStabilityDays = 6f, correctCount = 2)),
      textBoxes = listOf(TextBoxItem(x = 50f, y = 110f, widthDp = 200f, text = "Oxidative phosphorylation")),
      stickyNotes = listOf(StickyNoteItem(x = 50f, y = 300f, widthDp = 140f, title = "Krebs Cycle", body = "Mitochondrial matrix")),
    )
    val cards = AnkiApkgExporter.buildCardSpecsFromNotebook("Biology", listOf(page), mapOf("p1" to objs))
    assertEquals(2, cards.size)
    assertEquals(6, cards.first().intervalDays)

    val zipBytes = AnkiApkgExporter.buildApkgZipBytes("SQLite format 3\u0000dummy".toByteArray(), "{}")
    val names = mutableListOf<String>()
    ZipInputStream(ByteArrayInputStream(zipBytes)).use { zis ->
      while (true) {
        val e = zis.nextEntry ?: break
        names += e.name
        zis.closeEntry()
      }
    }
    assertTrue(names.contains("collection.anki2"))
    assertTrue(names.contains("media"))
  }

  @Test
  fun eink_theme_preset_and_color_labels_work() {
    assertTrue(AppThemePreset.entries.contains(AppThemePreset.EINK_HIGH_CONTRAST))
    assertTrue(EraserMode.entries.contains(EraserMode.ZERO_WIDTH_SLICE))
    assertEquals("黒", einkColorDisplayName(0xFF111111L))
    assertEquals("赤", einkColorDisplayName(0xFFD32F2FL))
    assertEquals("青", einkColorDisplayName(0xFF1565C0L))
    assertEquals("緑", einkColorDisplayName(0xFF2E7D32L))
    assertEquals("黄", einkColorDisplayName(0xFFFFEB3BL))
  }

  @Test
  fun local_http_mirror_server_parses_requests_queries_and_headers() {
    val parsed = LocalHttpMirrorServer.parseRequestLine("GET /api/page.png?notebookId=nb%201&page=3 HTTP/1.1")
    assertEquals("GET", parsed.method)
    assertEquals("/api/page.png", parsed.path)
    assertEquals("nb 1", parsed.queryParams["notebookId"])
    assertEquals("3", parsed.queryParams["page"])

    val header = LocalHttpMirrorServer.buildHttpHeader(200, "OK", "application/json", 12)
    assertTrue(header.contains("HTTP/1.1 200 OK") && header.contains("Content-Length: 12") && !header.contains("Access-Control-Allow-Origin") && header.contains("no-store"))

    val token = LocalHttpMirrorServer.sessionToken
    assertEquals(64, token.length)
    assertFalse(LocalHttpMirrorServer.isAuthorized(LocalHttpMirrorServer.parseRequestLine("GET / HTTP/1.1")))
    assertFalse(LocalHttpMirrorServer.isAuthorized(LocalHttpMirrorServer.parseRequestLine("GET /api/notebooks HTTP/1.1")))
    assertFalse(LocalHttpMirrorServer.isAuthorized(LocalHttpMirrorServer.parseRequestLine("GET /?token=$token HTTP/1.1")))
    assertFalse(LocalHttpMirrorServer.isAuthorized(LocalHttpMirrorServer.parseRequestLine("GET /share/demoToken HTTP/1.1")))
    assertTrue(
      LocalHttpMirrorServer.isAuthorized(
        LocalHttpMirrorServer.parseRequestLine("GET /api/notebooks HTTP/1.1").copy(headers = mapOf("x-mynote-token" to token)),
      ),
    )
  }

  @Test
  fun handwriting_beautifier_smooths_jitter_preserves_corners_and_estimates_slant() {
    val noisyLine = (0..10).map { i -> Offset(i * 20f, 100f + (if (i % 2 == 0) 4f else -4f)) }
    val smoothed = HandwritingBeautifier.beautifyPolyline(noisyLine, strength = 0.8f)
    val rawJitter = noisyLine.maxOf { it.y } - noisyLine.minOf { it.y }
    val cleanJitter = smoothed.maxOf { it.y } - smoothed.minOf { it.y }
    assertTrue(cleanJitter < rawJitter)

    val slantedWord1 = listOf(Offset(0f, 100f), Offset(40f, 104f))
    val slantedWord2 = listOf(Offset(200f, 120f), Offset(240f, 124f))
    val angle = HandwritingBeautifier.estimateLineSlantRad(listOf(slantedWord1, slantedWord2))
    assertTrue(angle > 0.05f && angle < 0.25f)
  }

  @Test
  fun smart_ink_reflow_clusters_words_and_wraps_by_width() {
    val wordBoxes = listOf(
      Rect(10f, 20f, 90f, 50f),
      Rect(110f, 20f, 200f, 50f),
      Rect(220f, 20f, 330f, 50f),
      Rect(350f, 20f, 460f, 50f),
    )
    val clusters = SmartInkReflowEngine.clusterBoxesIntoParagraphWords(wordBoxes)
    assertEquals(4, clusters.size)

    val placements = SmartInkReflowEngine.computeReflowPlacements(clusters, targetWidthDp = 220f)
    assertEquals(4, placements.size)
    val movedToNextLine = placements.count { it.dy > 20f }
    assertTrue("Expected later words to wrap onto second line", movedToNextLine >= 1)
  }

  @Test
  fun custom_brush_engine_curves_dabs_and_json_roundtrip() {
    val curve = BrushCurvePoints(p0 = 0.2f, p1 = 0.6f, p2 = 1.2f, p3 = 1.8f)
    assertEquals(0.2f, CustomBrushEngine.evaluateCurve(curve, 0f), 0.01f)
    assertEquals(1.8f, CustomBrushEngine.evaluateCurve(curve, 1f), 0.01f)

    val profile = CustomBrushProfile(
      id = "cb1",
      name = "Watercolor Flat",
      sizeDp = 10f,
      opacity = 0.5f,
      textureKind = BrushTextureKind.COLD_PRESS_PAPER,
      stampShape = BrushStampShape.ELLIPSE,
      scatterJitterDp = 2f,
      sizeJitterRatio = 0.2f,
    )
    val dabA = CustomBrushEngine.computeDabStyle(profile, pressure01 = 0.8f, tiltRad = 0.4f, speedDpPerSec = 300f, pointIndex = 7)
    val dabB = CustomBrushEngine.computeDabStyle(profile, pressure01 = 0.8f, tiltRad = 0.4f, speedDpPerSec = 300f, pointIndex = 7)
    assertEquals(dabA, dabB) // Deterministic per point index

    val raw = CustomBrushEngine.exportBrushProfileJson(profile)
    val decoded = CustomBrushEngine.importBrushProfileJson(raw).getOrThrow()
    assertEquals(profile.name, decoded.name)
    assertEquals(BrushTextureKind.COLD_PRESS_PAPER, decoded.textureKind)
  }

  @Test
  fun stroke_post_edit_nudge_and_zero_width_slice() {
    val pts = listOf(Offset(0f, 100f), Offset(50f, 100f), Offset(100f, 100f), Offset(300f, 100f))
    val nudged = StrokePostEditEngine.nudgePolyline(
      points = pts,
      center = Offset(50f, 100f),
      dragDelta = Offset(0f, -20f),
      radiusDp = 40f,
    )
    assertEquals(80f, nudged[1].y, 0.5f)
    assertEquals(100f, nudged[3].y, 0.01f) // Far point untouched

    // Orthogonal vertical blade across horizontal stroke at x = 100
    val line = listOf(Offset(0f, 50f), Offset(200f, 50f))
    val split = StrokePostEditEngine.slicePolylineBySegment(line, Offset(100f, 0f), Offset(100f, 100f))
    assertNotNull(split)
    assertEquals(2, split!!.size)
    // Zero-width guarantee: end of part 1 == start of part 2 == exact cut intersection (100, 50)
    assertEquals(split[0].last().x, split[1].first().x, 0.01f)
    assertEquals(100f, split[0].last().x, 0.01f)
    assertEquals(50f, split[1].first().y, 0.01f)
  }

  @Test
  fun cad_measurement_engine_scale_presets_calibration_and_area() {
    val cfg100 = CadMeasurementEngine.configFromScaleRatio("1:100", 100f, RealWorldUnit.M)
    assertTrue(cfg100.enabled)
    // Calibrate: 200 dp known as 5.0 m -> 40 dp/m
    val cal = CadMeasurementEngine.calibrateFromKnownSegment(Offset.Zero, Offset(200f, 0f), 5f, RealWorldUnit.M)
    assertEquals(40f, cal.dpPerUnit, 0.1f)
    assertEquals(2.5f, CadMeasurementEngine.measureDistanceReal(Offset(0f, 0f), Offset(100f, 0f), cal), 0.05f)

    val room = ShapeItem(type = ShapeType.RECTANGLE, x1 = 0f, y1 = 0f, x2 = 160f, y2 = 120f, strokeColorHex = 0xFF000000L) // 4m x 3m = 12 m²
    val label = CadMeasurementEngine.measureShapeLabel(room, cal)
    assertTrue(label.contains("4.00×3.00m") && label.contains("12.00 m²"))
  }

  @Test
  fun stem_solver_linear_systems_matrices_integrals_chemistry_si_units() {
    val sys = StemStructuredSolver.solveLinearSystem(listOf("2x + 3y = 13", "x - y = -1"))
    assertNotNull(sys)
    assertTrue(sys!!.summary.contains("x = 2") && sys.summary.contains("y = 3"))
    assertTrue(sys.latex.contains("\\begin{cases}"))

    val inv = StemStructuredSolver.evaluateMatrixExpression("inv([[2,1],[1,3]])")
    assertNotNull(inv)
    assertTrue(inv!!.latex.contains("^{-1}"))

    val integral = StemStructuredSolver.evaluateDefiniteIntegral("int(0, pi, sin(x))", StemAngleMode.RAD, 4, StemRoundingMode.ROUND)
    assertNotNull(integral)
    assertTrue(integral!!.summary.contains("2"))

    val chem = StemStructuredSolver.analyzeChemicalFormula("Ca(OH)2", 2, StemRoundingMode.ROUND)
    assertNotNull(chem)
    // Ca(40.078) + 2*O(15.999) + 2*H(1.008) = 74.092 -> ~74.09
    assertTrue(chem!!.summary.contains("74.09 g/mol"))

    val si = StemStructuredSolver.evaluateSiUnitExpression("5 km + 300 m")
    assertNotNull(si)
    assertTrue(si!!.summary.contains("5300 m"))

    // Rounding vs Truncate + DEG mode
    val trigDeg = StemStructuredSolver.solveStructuredInput("sin(30)", StemAngleMode.DEG, 3, StemRoundingMode.ROUND)
    assertTrue(trigDeg.summary.contains("0.5"))
  }

  @Test
  fun diagram_beautifier_and_native_pptx_shape_export() {
    val boxA = ShapeItem(id = "a", type = ShapeType.RECTANGLE, x1 = 42f, y1 = 45f, x2 = 165f, y2 = 105f, strokeColorHex = 0xFF000000L, labelText = "Start")
    val boxB = ShapeItem(id = "b", type = ShapeType.DIAMOND, x1 = 303f, y1 = 43f, x2 = 424f, y2 = 107f, strokeColorHex = 0xFF000000L, labelText = "Check")
    val line = ShapeItem(id = "e1", type = ShapeType.LINE, x1 = 160f, y1 = 75f, x2 = 305f, y2 = 75f, strokeColorHex = 0xFF000000L)

    val beautified = DiagramBeautifierAndPptxExporter.beautifyDiagramFromShapesAndStrokes(listOf(boxA, boxB, line), emptyList())
    assertEquals(2, beautified.nodes.size)
    assertEquals(1, beautified.connectors.size)
    assertEquals(ShapeType.ARROW, beautified.connectors.first().type)

    val out = ByteArrayOutputStream()
    runBlocking {
      DiagramBeautifierAndPptxExporter.exportEditableDiagramPptx("Flow", beautified.nodes + beautified.connectors, emptyList(), 794f, 1123f, out)
    }
    var slideXml = ""
    ZipInputStream(ByteArrayInputStream(out.toByteArray())).use { zis ->
      while (true) {
        val e = zis.nextEntry ?: break
        if (e.name == "ppt/slides/slide1.xml") slideXml = zis.bufferedReader().readText()
        zis.closeEntry()
      }
    }
    assertTrue(slideXml.contains("<p:sp>") && slideXml.contains("diamond") && slideXml.contains("<p:cxnSp>") && slideXml.contains("Start"))
  }

  @Test
  fun collab_room_hub_dedupes_ops_and_enforces_share_password() {
    val op = CollabOp(id = "op-unique-1", author = "Alice", pageIndex = 0, kind = CollabOpKind.ADD_COMMENT, payloadJson = """{"text":"hi"}""")
    val s1 = CollabRoomHub.appendOp("nb-collab-test", op)
    val s2 = CollabRoomHub.appendOp("nb-collab-test", op)
    assertNotNull(s1)
    assertNull(s2) // duplicate op ID ignored

    val cfg = CollabRoomHub.createShareLink("nb-collab-test", plainPassword = "secret", allowGuestEdit = true)
    assertFalse(CollabRoomHub.verifyShareAccess(cfg.token, "wrong"))
    assertTrue(CollabRoomHub.verifyShareAccess(cfg.token, "secret"))
  }

  @Test
  fun email_to_note_parses_multipart_mime_subject_and_pdf_attachment() {
    val pdfDummy = "%PDF-1.4 sample".toByteArray(Charsets.UTF_8)
    val pdfB64 = Base64.getEncoder().encodeToString(pdfDummy)
    val subjB64 = Base64.getEncoder().encodeToString("講義資料PDF送付".toByteArray(Charsets.UTF_8))
    val eml = """
      From: prof@example.edu
      Subject: =?UTF-8?B?$subjB64?=
      Content-Type: multipart/mixed; boundary="BOUND42"

      --BOUND42
      Content-Type: text/plain; charset=utf-8

      Hello class, please review the attached slides.
      --BOUND42
      Content-Type: application/pdf; name="lecture1.pdf"
      Content-Transfer-Encoding: base64
      Content-Disposition: attachment; filename="lecture1.pdf"

      $pdfB64
      --BOUND42--
    """.trimIndent()

    val parsed = EmailToNoteManager.parseRawEmail(eml)
    assertEquals("講義資料PDF送付", parsed.subject)
    assertTrue(parsed.bodyText.contains("Hello class"))
    assertEquals(1, parsed.pdfAttachments.size)
    assertEquals("lecture1.pdf", parsed.pdfAttachments.first().first)
    assertEquals("%PDF-1.4 sample", String(parsed.pdfAttachments.first().second))
  }

  @Test
  fun wikipedia_client_builds_mobile_url_and_citation_excerpt() {
    val url = WikipediaApiClient.buildMobileArticleUrl(WikiLang.JA, "量子 コンピュータ")
    assertTrue(url.startsWith("https://ja.m.wikipedia.org/wiki/"))
    val cited = WikipediaApiClient.formatCitationExcerpt("Quantum", "Superposition principle", "https://en.m.wikipedia.org/wiki/Quantum")
    assertTrue(cited.contains("【Wikipedia: Quantum】") && cited.contains("出典: https://en.m.wikipedia.org/wiki/Quantum"))
  }

  @Test
  fun v40_models_json_roundtrip_preserves_all_new_fields() {
    val page = PageMeta(
      id = "p-v4",
      infiniteTileGuide = InfiniteTileSize.A4_PORTRAIT,
      scaleConfig = PageScaleConfig(enabled = true, dpPerUnit = 25f, unit = RealWorldUnit.M, scaleRatioLabel = "1:50"),
    )
    val objs = PageObjects(
      comments = listOf(
        PageCommentThread(
          x = 120f,
          y = 220f,
          author = "Ken",
          body = "Recheck integral limit",
          replies = listOf(PageCommentReply(author = "Yuki", text = "Fixed!")),
        ),
      ),
    )
    val settings = AppSettings(
      einkModeEnabled = true,
      themePreset = AppThemePreset.EINK_HIGH_CONTRAST,
      activeCustomBrushId = "cb1",
      emailToNoteConfig = EmailToNoteConfig(enabled = true, imapHost = "imap.example.com", subjectTag = "[Note]"),
    )

    val pDec = json.decodeFromString<PageMeta>(json.encodeToString(page))
    val oDec = json.decodeFromString<PageObjects>(json.encodeToString(objs))
    val sDec = json.decodeFromString<AppSettings>(json.encodeToString(settings))

    assertEquals(InfiniteTileSize.A4_PORTRAIT, pDec.infiniteTileGuide)
    assertEquals(RealWorldUnit.M, pDec.scaleConfig.unit)
    assertEquals(1, oDec.comments.size)
    assertEquals("Fixed!", oDec.comments.first().replies.first().text)
    assertTrue(sDec.einkModeEnabled)
    assertEquals(AppThemePreset.EINK_HIGH_CONTRAST, sDec.themePreset)
    assertEquals("cb1", sDec.activeCustomBrushId)
    assertEquals("imap.example.com", sDec.emailToNoteConfig.imapHost)
  }

  @Test
  fun stem_solver_matrix_det_trace_transpose_and_truncation() {
    val detRes = StemStructuredSolver.evaluateMatrixExpression("det([[3,2],[1,4]])")
    assertNotNull(detRes)
    assertTrue(detRes!!.summary.contains("10"))

    val trRes = StemStructuredSolver.evaluateMatrixExpression("T([[1,2,3],[4,5,6]])")
    assertNotNull(trRes)
    assertTrue(trRes!!.latex.contains("^{T}"))

    val trunc = StemStructuredSolver.formatNumber(1.239, 2, StemRoundingMode.TRUNCATE)
    val round = StemStructuredSolver.formatNumber(1.239, 2, StemRoundingMode.ROUND)
    assertEquals("1.23", trunc)
    assertEquals("1.24", round)
  }

  @Test
  fun cad_measurement_circle_and_polygon_area() {
    val cfg = CadMeasurementEngine.configFromScaleRatio("1:10", 10f, RealWorldUnit.CM)
    val polyPts = listOf(
      NormalizedPoint(0f, 0f),
      NormalizedPoint(cfg.dpPerUnit * 10f, 0f),
      NormalizedPoint(cfg.dpPerUnit * 10f, cfg.dpPerUnit * 5f),
      NormalizedPoint(0f, cfg.dpPerUnit * 5f),
    )
    val area = CadMeasurementEngine.measurePolygonAreaReal(polyPts, cfg)
    assertEquals(50f, area, 0.2f)

    val circle = ShapeItem(
      type = ShapeType.CIRCLE,
      x1 = 0f,
      y1 = 0f,
      x2 = cfg.dpPerUnit * 10f,
      y2 = cfg.dpPerUnit * 10f,
      strokeColorHex = 0xFF000000L,
    )
    val label = CadMeasurementEngine.measureShapeLabel(circle, cfg)
    assertTrue(label.startsWith("Ø10.00cm"))
  }

  @Test
  fun smart_ink_reflow_separates_distant_paragraphs() {
    val boxes = listOf(
      Rect(10f, 10f, 80f, 40f),
      Rect(100f, 10f, 180f, 40f),
      Rect(10f, 140f, 90f, 170f),
    )
    val clusters = SmartInkReflowEngine.clusterBoxesIntoParagraphWords(boxes)
    assertEquals(3, clusters.size)
    assertEquals(0, clusters[0].paragraphIndex)
    assertEquals(1, clusters[2].paragraphIndex)
  }
}
