package com.mynote.app

import androidx.compose.ui.geometry.Offset
import com.mynote.app.data.AppSettings
import com.mynote.app.data.AudioOverviewManager
import com.mynote.app.data.CalendarAgendaEvent
import com.mynote.app.data.CanvasSnapEngine
import com.mynote.app.data.ClosedFillRegion
import com.mynote.app.data.ClosedRegionFiller
import com.mynote.app.data.DeviceCalendarSyncManager
import com.mynote.app.data.DocumentBlock
import com.mynote.app.data.DocumentBlockType
import com.mynote.app.data.DocumentHistoryStack
import com.mynote.app.data.DocumentMarkdownHelper
import com.mynote.app.data.FsrsRating
import com.mynote.app.data.FsrsScheduler
import com.mynote.app.data.InternalLinkItem
import com.mynote.app.data.LayerMeta
import com.mynote.app.data.MathGraphHelper
import com.mynote.app.data.NotebookDocument
import com.mynote.app.data.NotebookMeta
import com.mynote.app.data.NormalizedPoint
import com.mynote.app.data.OfficeAndEpubConverter
import com.mynote.app.data.PageMeta
import com.mynote.app.data.PageObjects
import com.mynote.app.data.PaperTemplate
import com.mynote.app.data.PdfFormAndSignatureHelper
import com.mynote.app.data.PenGestureAnalyzer
import com.mynote.app.data.PenSlot
import com.mynote.app.data.PenToolType
import com.mynote.app.data.PerspectiveWarpHelper
import com.mynote.app.data.ProCadExporter
import com.mynote.app.data.ShapeItem
import com.mynote.app.data.ShapeRecognizer
import com.mynote.app.data.ShapeType
import com.mynote.app.data.SignatureStamp
import com.mynote.app.data.SnapTargetKind
import com.mynote.app.data.SnapshotHistoryManager
import com.mynote.app.data.TapeItem
import com.mynote.app.data.TimedStroke
import com.mynote.app.data.WearVoiceSyncManager
import com.mynote.app.data.WebClipperManager
import com.mynote.app.data.ZeroSwitchGestureKind
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.file.Files
import java.util.zip.ZipInputStream
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

class V35FeaturesTest {

  private val json = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
  }

  @Test
  fun fsrs_four_ratings_produce_ordered_intervals_and_retrievability_decays() {
    val now = 1_700_000_000_000L
    val base = TapeItem(
      x = 10f,
      y = 10f,
      widthDp = 80f,
      heightDp = 30f,
      fsrsStabilityDays = 4f,
      fsrsDifficulty = 5f,
      lastReviewedAtMs = now,
      nextReviewAtMs = now + 4L * 86_400_000L,
    )

    val again = FsrsScheduler.scheduleReview(base, FsrsRating.AGAIN, now)
    val hard = FsrsScheduler.scheduleReview(base, FsrsRating.HARD, now)
    val good = FsrsScheduler.scheduleReview(base, FsrsRating.GOOD, now)
    val easy = FsrsScheduler.scheduleReview(base, FsrsRating.EASY, now)

    assertTrue(again.nextReviewAtMs < hard.nextReviewAtMs)
    assertTrue(hard.nextReviewAtMs <= good.nextReviewAtMs)
    assertTrue(good.nextReviewAtMs < easy.nextReviewAtMs)
    assertEquals(1, again.wrongCount)
    assertEquals(1, good.correctCount)

    val retAtReview = FsrsScheduler.retrievability(good, now)
    val retLater = FsrsScheduler.retrievability(good, now + 10L * 86_400_000L)
    assertTrue(retAtReview in 0.9f..1.0f)
    assertTrue(retLater in 0.0f..retAtReview)
  }

  @Test
  fun markdown_roundtrip_and_wikilinks_work_cleanly() {
    val blocks = listOf(
      DocumentBlock(type = DocumentBlockType.HEADING_1, text = "Cell Biology"),
      DocumentBlock(type = DocumentBlockType.CHECKLIST, text = "Review [[Mitochondria]] and [[ATP#synthesis]]", checked = true),
      DocumentBlock(type = DocumentBlockType.QUOTE, text = "Energy currency of the cell."),
      DocumentBlock(type = DocumentBlockType.TABLE, tableRows = listOf(listOf("Stage", "Yield"), listOf("Glycolysis", "2 ATP"))),
    )
    val md = DocumentMarkdownHelper.toMarkdown(title = "Bio Note", blocks = blocks, notebookId = "nb-bio")
    assertTrue(md.contains("mynote_id: nb-bio"))
    assertTrue(md.contains("- [x] Review [[Mitochondria]]"))

    val (parsedTitle, parsedBlocks) = DocumentMarkdownHelper.fromMarkdown(md)
    assertEquals("Bio Note", parsedTitle)
    assertTrue(parsedBlocks.any { it.type == DocumentBlockType.CHECKLIST && it.checked })
    assertTrue(parsedBlocks.any { it.type == DocumentBlockType.TABLE && it.tableRows.size >= 2 })

    val links = DocumentMarkdownHelper.extractWikiLinks("See [[Mitochondria]] and [[ATP#synthesis]]")
    assertEquals(listOf("Mitochondria", "ATP#synthesis"), links)
  }

  @Test
  fun document_history_stack_undo_redo_truncates_future_branch() {
    val stack = DocumentHistoryStack()
    val s0 = listOf(DocumentBlock(text = "v0"))
    val s1 = listOf(DocumentBlock(text = "v1"))
    val s2 = listOf(DocumentBlock(text = "v2"))

    stack.recordBeforeEdit(s0)
    stack.recordBeforeEdit(s1)
    assertTrue(stack.canUndo)
    assertFalse(stack.canRedo)

    val u1 = stack.undo(s2)
    assertEquals("v1", u1?.first()?.text)
    assertTrue(stack.canRedo)

    val u0 = stack.undo(u1!!)
    assertEquals("v0", u0?.first()?.text)

    val r1 = stack.redo(u0!!)
    assertEquals("v1", r1?.first()?.text)

    stack.recordBeforeEdit(r1!!)
    assertFalse(stack.canRedo)
  }

  @Test
  fun shape_recognizer_covers_expanded_shapes() {
    val sqPts = listOf(
      Offset(0f, 0f), Offset(40f, 0f), Offset(80f, 0f),
      Offset(80f, 40f), Offset(80f, 80f),
      Offset(40f, 80f), Offset(0f, 80f),
      Offset(0f, 40f), Offset(1f, 1f),
    )
    val sqMatch = ShapeRecognizer.recognizePoints(sqPts, 0xFF000000L, 3f)
    assertNotNull(sqMatch)
    assertTrue(sqMatch!!.type in setOf(ShapeType.SQUARE, ShapeType.RECTANGLE))

    val circlePts = (0..36).map { deg ->
      val rad = deg * 10.0 * PI / 180.0
      Offset(100f + 60f * cos(rad).toFloat(), 100f + 60f * sin(rad).toFloat())
    }
    val circleMatch = ShapeRecognizer.recognizePoints(circlePts, 0xFF000000L, 3f)
    assertNotNull(circleMatch)
    assertEquals(ShapeType.CIRCLE, circleMatch!!.type)
  }

  @Test
  fun canvas_snap_engine_and_closed_region_filler_compute_accurate_metrics() {
    val lineA = ShapeItem(type = ShapeType.LINE, x1 = 0f, y1 = 100f, x2 = 200f, y2 = 100f, strokeColorHex = 0xFF000000L)
    val lineB = ShapeItem(type = ShapeType.LINE, x1 = 100f, y1 = 0f, x2 = 100f, y2 = 200f, strokeColorHex = 0xFF000000L)
    val snapEndpoint = CanvasSnapEngine.findBestSnap(Offset(2f, 101f), listOf(lineA))
    assertEquals(SnapTargetKind.ENDPOINT, snapEndpoint?.kind)

    val inter = CanvasSnapEngine.segmentIntersection(
      Offset(lineA.x1, lineA.y1),
      Offset(lineA.x2, lineA.y2),
      Offset(lineB.x1, lineB.y1),
      Offset(lineB.x2, lineB.y2),
    )
    assertEquals(Offset(100f, 100f), inter)

    val box = ShapeItem(type = ShapeType.RECTANGLE, x1 = 10f, y1 = 10f, x2 = 122f, y2 = 122f, strokeColorHex = 0xFF000000L)
    val region = ClosedRegionFiller.buildFillRegionAtPoint(
      tapWorldDp = Offset(60f, 60f),
      shapes = listOf(box),
      strokes = emptyList(),
      fillColorHex = 0xFF2563EBL,
      gridSpacingDp = 28f,
    )
    assertNotNull(region)
    assertEquals(4.0f, region!!.areaCm2, 0.1f)
  }

  @Test
  fun math_graph_helper_evaluates_functions_and_formats_latex() {
    assertEquals("x^2+2*x+1", MathGraphHelper.normalizeEquation("y = x^2 + 2x + 1"))
    val y0 = MathGraphHelper.evaluateAtX("x^2 + 2x + 1", 2.0)!!
    assertEquals(9.0, y0, 1e-4)

    val sinPiHalf = MathGraphHelper.evaluateAtX("sin(x)", PI / 2.0)!!
    assertEquals(1.0, sinPiHalf, 1e-4)

    val sampled = MathGraphHelper.sampleFunction("x^2", xMin = -2.0, xMax = 2.0, steps = 20)
    assertEquals(21, sampled.size)
    assertTrue(sampled.all { !it.second.isNaN() })

    val latex = MathGraphHelper.plainMathToLatex("1/2 + sqrt(x)")
    assertTrue(latex.contains("\\frac{1}{2}") && latex.contains("\\sqrt{x}"))
  }

  @Test
  fun snapshot_history_manager_creates_restores_and_prunes_max_15() = runBlocking {
    val tmpDir = Files.createTempDirectory("mynote_snap_test").toFile()
    try {
      val docV1 = NotebookDocument(
        meta = NotebookMeta(id = "nb1", title = "V1 Original"),
        pages = listOf(PageMeta(id = "p1")),
      )
      File(tmpDir, "document.json").writeText(json.encodeToString(docV1))

      val snap1 = SnapshotHistoryManager.createSnapshot(tmpDir, reason = "v1-backup").getOrThrow()
      assertEquals(1, SnapshotHistoryManager.listSnapshots(tmpDir).size)

      val docV2 = docV1.copy(meta = docV1.meta.copy(title = "V2 Modified"))
      File(tmpDir, "document.json").writeText(json.encodeToString(docV2))

      SnapshotHistoryManager.restoreSnapshotInPlace(tmpDir, snap1.id).getOrThrow()
      val restored = json.decodeFromString<NotebookDocument>(File(tmpDir, "document.json").readText())
      assertEquals("V1 Original", restored.meta.title)

      repeat(18) { i ->
        Thread.sleep(2)
        SnapshotHistoryManager.createSnapshot(tmpDir, reason = "batch-$i").getOrThrow()
      }
      val allSnaps = SnapshotHistoryManager.listSnapshots(tmpDir)
      assertTrue(allSnaps.size <= 15)
    } finally {
      tmpDir.deleteRecursively()
    }
  }

  @Test
  fun office_and_epub_converter_parses_and_exports_ooxml() = runBlocking {
    val docxXml = """
      <w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">
        <w:body>
          <w:p><w:r><w:t>Hello Word</w:t></w:r></w:p>
          <w:p><w:r><w:t>Second Paragraph</w:t></w:r></w:p>
        </w:body>
      </w:document>
    """.trimIndent()
    val sections = OfficeAndEpubConverter.parseDocxXml(docxXml)
    assertTrue(sections.first().bodyParagraphs.contains("Hello Word"))

    val pptxSlide = """<p:sld xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main" xmlns:p="http://schemas.openxmlformats.org/presentationml/2006/main"><a:p><a:r><a:t>Slide Title</a:t></a:r></a:p><a:p><a:r><a:t>Bullet 1</a:t></a:r></a:p></p:sld>"""
    val slideSec = OfficeAndEpubConverter.parsePptxSlideXml(1, pptxSlide, notesXml = """<p:notes xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main" xmlns:p="http://schemas.openxmlformats.org/presentationml/2006/main"><a:p><a:r><a:t>Speaker Note</a:t></a:r></a:p></p:notes>""")
    assertTrue(slideSec.heading.contains("Slide Title"))
    assertTrue(slideSec.bodyParagraphs.any { it.contains("Bullet 1") })
    assertTrue(slideSec.bodyParagraphs.any { it.contains("Speaker Note") })

    val htmlPars = OfficeAndEpubConverter.stripHtmlToParagraphs("<h1>Chapter 1</h1><p>EPUB &amp; Test</p>")
    assertEquals(listOf("Chapter 1", "EPUB & Test"), htmlPars)

    val out = ByteArrayOutputStream()
    OfficeAndEpubConverter.exportNotebookToDocx("Study", listOf("Page 1 body"), emptyList(), out)
    val entryNames = mutableListOf<String>()
    ZipInputStream(ByteArrayInputStream(out.toByteArray())).use { zis ->
      while (true) {
        val e = zis.nextEntry ?: break
        entryNames += e.name
        zis.closeEntry()
      }
    }
    assertTrue(entryNames.contains("[Content_Types].xml"))
    assertTrue(entryNames.contains("word/document.xml"))
  }

  @Test
  fun pro_cad_exporter_builds_valid_dxf_and_clean_layered_svg() {
    val layers = listOf(LayerMeta(id = "l1", name = "Main Layer") to emptyList<TimedStroke>())
    val objects = PageObjects(
      shapes = listOf(ShapeItem(type = ShapeType.CIRCLE, x1 = 100f, y1 = 100f, x2 = 200f, y2 = 200f, strokeColorHex = 0xFF000000L)),
    )
    val dxf = ProCadExporter.buildDxfString(794f, 1123f, layers, objects)
    assertTrue(dxf.contains("SECTION") && dxf.contains("ENTITIES") && dxf.contains("CIRCLE") && dxf.endsWith("EOF\n"))

    val svg = ProCadExporter.buildCleanVectorSvg(794f, 1123f, layers, objects)
    assertTrue(svg.contains("""<g id="layer_1_Main_Layer"""") && svg.contains("<ellipse") && svg.contains("</svg>"))
  }

  @Test
  fun signature_helper_builds_transparent_svg_paths() {
    val svg = PdfFormAndSignatureHelper.buildTransparentSignatureSvg(
      strokePaths = listOf(
        listOf(NormalizedPoint(0.1f, 0.2f), NormalizedPoint(0.5f, 0.8f), NormalizedPoint(0.9f, 0.3f)),
      ),
      colorHex = 0xFF000000L,
    )
    assertTrue(svg.startsWith("<svg") && svg.contains("<path d=\"M ") && svg.contains("fill=\"none\""))
  }

  @Test
  fun web_clipper_extracts_clean_article_and_drops_scripts_nav() {
    val html = """
      <html><head><title>Science News — Site</title><style>.ad{display:none}</style></head>
      <body>
        <nav>Home | Login | Subscribe</nav>
        <script>alert('ads')</script>
        <article><h1>Quantum Leap</h1><p>Scientists achieved a breakthrough in superconducting qubits today.</p></article>
        <footer>Copyright</footer>
      </body></html>
    """.trimIndent()
    val article = WebClipperManager.extractReadableArticle("https://example.org/quantum", html)
    assertEquals("Science News — Site", article.title)
    assertTrue(article.paragraphs.any { it.contains("superconducting qubits") })
    assertFalse(article.paragraphs.any { it.contains("alert") || it.contains("Login") })
  }

  @Test
  fun perspective_warp_homography_maps_corners_accurately() {
    val src = listOf(Offset(0f, 0f), Offset(100f, 0f), Offset(100f, 100f), Offset(0f, 100f))
    val dst = listOf(Offset(20f, 10f), Offset(80f, 10f), Offset(100f, 100f), Offset(0f, 100f))
    val h = PerspectiveWarpHelper.computeHomography(src, dst)
    assertEquals(9, h.size)
    src.forEachIndexed { idx, s ->
      val mapped = PerspectiveWarpHelper.transformPoint(h, s)
      assertTrue(abs(mapped.x - dst[idx].x) < 0.5f)
      assertTrue(abs(mapped.y - dst[idx].y) < 0.5f)
    }
  }

  @Test
  fun pen_gesture_analyzer_detects_all_zero_switch_gestures() {
    val downLine = (0..8).map { Offset(100f, 50f + it * 15f) }
    assertEquals(ZeroSwitchGestureKind.SPLIT_NEWLINE_DOWN, PenGestureAnalyzer.detectGesture(downLine)?.kind)

    val upLine = (0..8).map { Offset(100f, 200f - it * 15f) }
    assertEquals(ZeroSwitchGestureKind.JOIN_LINES_UP, PenGestureAnalyzer.detectGesture(upLine)?.kind)

    val lShape = listOf(
      Offset(50f, 50f), Offset(50f, 70f), Offset(50f, 90f), Offset(50f, 110f),
      Offset(70f, 110f), Offset(90f, 110f), Offset(110f, 110f), Offset(130f, 110f),
    )
    assertEquals(ZeroSwitchGestureKind.L_SHAPE_CAPTURE, PenGestureAnalyzer.detectGesture(lShape)?.kind)

    val loop = (0..18).map { i ->
      val rad = i * 20.0 * PI / 180.0
      Offset(120f + 45f * cos(rad).toFloat(), 120f + 16f * sin(rad).toFloat())
    }
    assertEquals(ZeroSwitchGestureKind.ENCLOSE_HIGHLIGHT, PenGestureAnalyzer.detectGesture(loop)?.kind)
  }

  @Test
  fun calendar_and_wear_helpers_format_outputs_and_overview_script() = runBlocking {
    val (s, e) = DeviceCalendarSyncManager.queryTodayRangeMillis()
    assertTrue(e > s)
    val agenda = DeviceCalendarSyncManager.formatAgendaTextForPlanner(
      listOf(CalendarAgendaEvent(1L, 1L, "Linear Algebra", s + 3_600_000L, s + 7_200_000L, "Room 201", "", "Googleカレンダー")),
    )
    assertTrue(agenda.contains("Linear Algebra") && agenda.contains("Googleカレンダー"))

    val heading = WearVoiceSyncManager.formatDatedMemoHeading(1_700_000_000_000L)
    assertTrue(heading.contains("Wear 音声メモ"))

    val script = AudioOverviewManager.generatePodcastScript("", "gemini-2.5-flash", listOf("History" to "1945 post-war treaty details and timeline overview"))
    assertTrue(script.script.contains("History") && script.script.isNotBlank())
  }

  @Test
  fun v35_models_json_roundtrip_and_brush_floor() {
    val page = PageMeta(
      id = "p_persp",
      templateOverride = PaperTemplate.PERSPECTIVE_2PT,
      vanishingPoints = listOf(NormalizedPoint(0.15f, 0.4f), NormalizedPoint(0.85f, 0.4f)),
    )
    val objects = PageObjects(
      internalLinks = listOf(
        InternalLinkItem(
          label = "See Biology",
          sourcePageIndex = 0,
          sourceWorldX = 48f,
          sourceWorldY = 96f,
          targetNotebookId = "nb2",
          targetPageIndex = 3,
        ),
      ),
      fillRegions = listOf(
        ClosedFillRegion(
          points = listOf(NormalizedPoint(0f, 0f), NormalizedPoint(10f, 0f), NormalizedPoint(10f, 10f)),
          areaCm2 = 0.5f,
        ),
      ),
    )
    val settings = AppSettings(
      savedSignatures = listOf(SignatureStamp(name = "MySig", svgContent = "<svg/>")),
      floatingMemoOpacity = 0.72f,
      wearSyncAutoCreateNotebook = false,
    )
    val slot = PenSlot(
      id = "slot_dot",
      label = "点線 0.1pt",
      toolType = PenToolType.DOTTED_PEN,
      colorHex = 0xFF111111L,
      sizeDp = 0.1f,
    )

    val pDecoded = json.decodeFromString<PageMeta>(json.encodeToString(page))
    val oDecoded = json.decodeFromString<PageObjects>(json.encodeToString(objects))
    val sDecoded = json.decodeFromString<AppSettings>(json.encodeToString(settings))
    val slotDecoded = json.decodeFromString<PenSlot>(json.encodeToString(slot))

    assertEquals(PaperTemplate.PERSPECTIVE_2PT, pDecoded.templateOverride)
    assertEquals(2, pDecoded.vanishingPoints.size)
    assertEquals("See Biology", oDecoded.internalLinks.first().label)
    assertEquals(1, oDecoded.fillRegions.size)
    assertEquals(0.72f, sDecoded.floatingMemoOpacity, 0.001f)
    assertFalse(sDecoded.wearSyncAutoCreateNotebook)
    assertEquals(PenToolType.DOTTED_PEN, slotDecoded.toolType)
    assertEquals(0.1f, slotDecoded.sizeDp, 0.001f)
  }

  @Test
  fun expanded_brush_template_and_shape_catalogs_meet_v35_requirements() {
    assertTrue("Expected >= 12 brushes", PenToolType.entries.size >= 12)
    assertTrue("Expected >= 22 shapes", ShapeType.entries.size >= 22)
    assertTrue(PaperTemplate.entries.contains(PaperTemplate.PERSPECTIVE_1PT))
    assertTrue(PaperTemplate.entries.contains(PaperTemplate.PERSPECTIVE_2PT))
    assertTrue(PaperTemplate.entries.contains(PaperTemplate.PERSPECTIVE_3PT))
    assertTrue(PaperTemplate.entries.contains(PaperTemplate.ISOMETRIC))
    assertTrue(PaperTemplate.entries.contains(PaperTemplate.TRIANGULAR))
  }

  @Test
  fun perspective_warp_shape_and_snapshot_deletion_work() = runBlocking {
    val src = listOf(Offset(0f, 0f), Offset(100f, 0f), Offset(100f, 100f), Offset(0f, 100f))
    val dst = listOf(Offset(10f, 10f), Offset(90f, 10f), Offset(100f, 100f), Offset(0f, 100f))
    val h = PerspectiveWarpHelper.computeHomography(src, dst)
    val warped = PerspectiveWarpHelper.warpShape(
      ShapeItem(type = ShapeType.RECTANGLE, x1 = 0f, y1 = 0f, x2 = 100f, y2 = 100f, strokeColorHex = 0xFF000000L),
      h,
    )
    assertEquals(10f, warped.x1, 0.5f)
    assertEquals(100f, warped.x2, 0.5f)

    val tmpDir = Files.createTempDirectory("mynote_snap_del").toFile()
    try {
      File(tmpDir, "document.json").writeText(
        json.encodeToString(NotebookDocument(meta = NotebookMeta(id = "n", title = "T"), pages = listOf(PageMeta(id = "p1")))),
      )
      val snap = SnapshotHistoryManager.createSnapshot(tmpDir, reason = "manual").getOrThrow()
      assertTrue(SnapshotHistoryManager.deleteSnapshot(tmpDir, snap.id))
      assertTrue(SnapshotHistoryManager.listSnapshots(tmpDir).isEmpty())
    } finally {
      tmpDir.deleteRecursively()
    }
  }
}
