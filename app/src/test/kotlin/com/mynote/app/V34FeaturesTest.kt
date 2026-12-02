package com.mynote.app

import android.view.KeyEvent
import com.mynote.app.data.ActionEntityDetector
import com.mynote.app.data.ActionEntityType
import com.mynote.app.data.AirActionCommand
import com.mynote.app.data.AppSettings
import com.mynote.app.data.AudioSyncManager
import com.mynote.app.data.DigitalDiaryGenerator
import com.mynote.app.data.EraserFilter
import com.mynote.app.data.FsrsScheduler
import com.mynote.app.data.HermesMode
import com.mynote.app.data.ImageItem
import com.mynote.app.data.LassoFilter
import com.mynote.app.data.MyNotePackBundle
import com.mynote.app.data.MyNotePackManager
import com.mynote.app.data.NotebookFolder
import com.mynote.app.data.ObjectAlignMode
import com.mynote.app.data.ObjectLayoutHelper
import com.mynote.app.data.PageObjects
import com.mynote.app.data.PdfHighlightItem
import com.mynote.app.data.PdfHighlightStyle
import com.mynote.app.data.PdfReferenceLink
import com.mynote.app.data.PenCaseProfile
import com.mynote.app.data.PenFeedbackManager
import com.mynote.app.data.QuizAttemptRecord
import com.mynote.app.data.QuizQuestion
import com.mynote.app.data.SafFolderSyncManager
import com.mynote.app.data.ShapeItem
import com.mynote.app.data.ShapeType
import com.mynote.app.data.TapeItem
import com.mynote.app.data.TextBoxItem
import com.mynote.app.data.ToolbarSkin
import com.mynote.app.data.WebDavConfig
import com.mynote.app.data.WebDavProviderPreset
import com.mynote.app.data.WebDavSyncClient
import com.mynote.app.ui.editor.ColorHarmonyHelper
import com.mynote.app.ui.editor.FloatingCalculatorEvaluator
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
import kotlin.math.PI
import kotlin.math.sin

class V34FeaturesTest {

  private val json = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
  }

  @Test
  fun actionEntityDetectorExtractsUrlEmailPhoneAndDate() {
    val sample =
      "資料: https://example.com/notes/v34 連絡先 test.user@example.org TEL 03-1234-5678 予定 2026/05/12 14:30"
    val entities = ActionEntityDetector.detectAll(sample)
    val types = entities.map { it.type }.toSet()

    assertTrue(ActionEntityType.URL in types)
    assertTrue(ActionEntityType.EMAIL in types)
    assertTrue(ActionEntityType.PHONE in types)
    assertTrue(ActionEntityType.CALENDAR_EVENT in types)

    val urlEntity = entities.first { it.type == ActionEntityType.URL }
    assertEquals("https://example.com/notes/v34", urlEntity.normalizedValue)

    val calEntity = entities.first { it.type == ActionEntityType.CALENDAR_EVENT }
    assertNotNull(calEntity.eventStartMillis)
  }

  @Test
  fun actionEntityDetectorHandlesBlankInput() {
    assertTrue(ActionEntityDetector.detectAll("").isEmpty())
    assertTrue(ActionEntityDetector.detectAll("   \n  ").isEmpty())
  }

  @Test
  fun objectLayoutHelperCollectsBoundsAlignsDistributesAndFlips() {
    val s1 = ShapeItem(id = "s1", type = ShapeType.RECTANGLE, x1 = 10f, y1 = 20f, x2 = 50f, y2 = 60f, groupId = "grpA")
    val s2 = ShapeItem(id = "s2", type = ShapeType.CUBE_3D, x1 = 110f, y1 = 40f, x2 = 150f, y2 = 100f, groupId = "grpA")
    val img = ImageItem(id = "i1", fileName = "img.png", x = 230f, y = 30f, widthDp = 40f, heightDp = 50f, groupId = "grpA")
    val objects = PageObjects(shapes = listOf(s1, s2), images = listOf(img))

    val bounds = ObjectLayoutHelper.collectBounds(objects, groupId = "grpA")
    assertEquals(3, bounds.size)

    val leftDeltas = ObjectLayoutHelper.computeAlignDeltas(bounds, ObjectAlignMode.LEFT)
    val aligned = ObjectLayoutHelper.applyDeltas(objects, leftDeltas)
    assertTrue(aligned.shapes.all { it.x1 == 10f || it.x2 == 10f })
    assertEquals(10f, aligned.images.first().x, 0.01f)

    val distDeltas = ObjectLayoutHelper.computeAlignDeltas(bounds, ObjectAlignMode.DISTRIBUTE_H)
    val distributed = ObjectLayoutHelper.applyDeltas(objects, distDeltas)
    val sortedLefts = listOf(
      distributed.shapes[0].x1,
      distributed.shapes[1].x1,
      distributed.images[0].x,
    )
    assertEquals(10f, sortedLefts[0], 0.01f)
    assertEquals(120f, sortedLefts[1], 0.01f)
    assertEquals(230f, sortedLefts[2], 0.01f)

    val flippedH = ObjectLayoutHelper.flipShape(s1, horizontal = true)
    assertEquals(s1.x2, flippedH.x1, 0.01f)
    assertEquals(s1.x1, flippedH.x2, 0.01f)

    val flippedV = ObjectLayoutHelper.flipShape(s1, horizontal = false)
    assertEquals(s1.y2, flippedV.y1, 0.01f)
    assertEquals(s1.y1, flippedV.y2, 0.01f)
  }

  @Test
  fun colorHarmonyHelperHexParsingAndCopicSwatchesWorkInJvm() {
    assertTrue(ColorHarmonyHelper.copicInspiredSwatches.size >= 15)
    assertEquals("#ED1C24", ColorHarmonyHelper.toHexString(0xFFED1C24L))
    assertEquals(0xFF2563EBL, ColorHarmonyHelper.parseHexOrNull("#2563eb"))
    assertEquals(0x802563EBL, ColorHarmonyHelper.parseHexOrNull("802563EB"))
    assertNull(ColorHarmonyHelper.parseHexOrNull("#12345"))
    assertNull(ColorHarmonyHelper.parseHexOrNull("not-hex"))
  }

  @Test
  fun floatingCalculatorEvaluatesExpressionsTrigLogsAndRejectsInvalid() {
    assertEquals(14.0, FloatingCalculatorEvaluator.evaluate("2 + 3 × 4").getOrThrow(), 1e-9)
    assertEquals(8.0, FloatingCalculatorEvaluator.evaluate("2^3").getOrThrow(), 1e-9)
    assertEquals(0.5, FloatingCalculatorEvaluator.evaluate("sin(30)", useDegrees = true).getOrThrow(), 1e-6)
    assertEquals(1.0, FloatingCalculatorEvaluator.evaluate("cos(0)", useDegrees = false).getOrThrow(), 1e-9)
    assertEquals(2.0, FloatingCalculatorEvaluator.evaluate("log(100)").getOrThrow(), 1e-9)
    assertEquals(5.0, FloatingCalculatorEvaluator.evaluate("√(25)").getOrThrow(), 1e-9)
    assertEquals("42", FloatingCalculatorEvaluator.formatResult(42.0))
    assertEquals("3.125", FloatingCalculatorEvaluator.formatResult(3.125))
    assertTrue(FloatingCalculatorEvaluator.evaluate("1 / 0").isFailure)
    assertTrue(FloatingCalculatorEvaluator.evaluate("").isFailure)
  }

  @Test
  fun audioSyncFindSilentSpansDetectsLongSilenceBetweenToneBursts() {
    val sampleRate = 8_000
    // 1.0s tone (8000 samples) + 2.0s silence (16000 samples) + 1.0s tone (8000 samples) = 4.0s
    val pcm = ShortArray(sampleRate * 4) { i ->
      if (i in sampleRate until (sampleRate * 3)) {
        0
      } else {
        (12_000.0 * sin(2.0 * PI * 440.0 * i / sampleRate)).toInt().toShort()
      }
    }
    val spans = AudioSyncManager.findSilentSpans(
      pcmSamples = pcm,
      sampleRate = sampleRate,
      channels = 1,
      thresholdRms = 400.0,
      minDurationMs = 1_000L,
    )
    assertEquals(1, spans.size)
    assertTrue(spans.first().first in 950L..1050L)
    assertTrue(spans.first().last >= 2_500L)
    assertTrue(AudioSyncManager.findSilentSpans(ShortArray(0), sampleRate).isEmpty())
  }

  @Test
  fun penFeedbackManagerMapsAirActionKeysAccurately() {
    assertEquals(
      AirActionCommand.TOGGLE_PEN_ERASER,
      PenFeedbackManager.mapAirActionKey(KeyEvent.KEYCODE_STYLUS_BUTTON_PRIMARY),
    )
    assertEquals(
      AirActionCommand.NEXT_PAGE,
      PenFeedbackManager.mapAirActionKey(KeyEvent.KEYCODE_PAGE_DOWN),
    )
    assertEquals(
      AirActionCommand.PREV_PAGE,
      PenFeedbackManager.mapAirActionKey(KeyEvent.KEYCODE_PAGE_UP),
    )
    assertEquals(
      AirActionCommand.UNDO,
      PenFeedbackManager.mapAirActionKey(KeyEvent.KEYCODE_STYLUS_BUTTON_SECONDARY),
    )
    assertEquals(
      AirActionCommand.TOGGLE_LASER,
      PenFeedbackManager.mapAirActionKey(KeyEvent.KEYCODE_CAMERA),
    )
    assertNull(PenFeedbackManager.mapAirActionKey(KeyEvent.KEYCODE_SPACE))
  }

  @Test
  fun webDavSyncClientNormalizesBuildsAuthAndParsesPropfind() {
    assertEquals("https://cloud.example.com/dav", WebDavSyncClient.normalizeBaseUrl("  https://cloud.example.com/dav/// "))
    assertEquals("Basic dXNlcjpzZWNyZXQ=", WebDavSyncClient.buildBasicAuthHeader(" user ", "secret"))
    assertEquals(
      "https://cloud.example.com/dav/my%20study.zip",
      WebDavSyncClient.buildRemoteFileUrl("https://cloud.example.com/dav/", "my study.zip"),
    )

    val xml = """
      <d:multistatus xmlns:d="DAV:">
        <d:response><d:href>/remote.php/dav/files/alice/MyNote/</d:href></d:response>
        <d:response><d:href>/remote.php/dav/files/alice/MyNote/math.pdf</d:href></d:response>
        <d:response><D:href>/remote.php/dav/files/alice/MyNote/physics.zip</D:href></d:response>
      </d:multistatus>
    """.trimIndent()
    val entries = WebDavSyncClient.parsePropfindHrefs(xml)
    assertEquals(3, entries.size)
    assertTrue(entries[0].isCollection)
    assertEquals("MyNote", entries[0].name)
    assertFalse(entries[1].isCollection)
    assertEquals("math.pdf", entries[1].name)
    assertEquals("physics.zip", entries[2].name)
  }

  @Test
  fun safFolderSyncBuildsNestedRelativeFolderSegmentsSafely() {
    val root = NotebookFolder(id = "f-root", name = "大学:講義/2026")
    val child = NotebookFolder(id = "f-child", name = "線形代数", parentId = "f-root")
    val grandChild = NotebookFolder(id = "f-grand", name = "中間テスト*", parentId = "f-child")
    val folders = listOf(root, child, grandChild)

    assertTrue(SafFolderSyncManager.buildRelativeFolderSegments(null, folders).isEmpty())
    val segments = SafFolderSyncManager.buildRelativeFolderSegments("f-grand", folders)
    assertEquals(listOf("大学_講義_2026", "線形代数", "中間テスト_"), segments)

    // Cycle protection should not infinite-loop
    val cycA = NotebookFolder(id = "a", name = "A", parentId = "b")
    val cycB = NotebookFolder(id = "b", name = "B", parentId = "a")
    val cycSegments = SafFolderSyncManager.buildRelativeFolderSegments("a", listOf(cycA, cycB))
    assertEquals(2, cycSegments.size)
  }

  @Test
  fun digitalDiaryGeneratorBuildsCoverMonthlyAndWeeklyPagesAndBookmarks() {
    val planWithWeekly = DigitalDiaryGenerator.generateDiary(
      startYear = 2026,
      startMonth = 4,
      monthCount = 2,
      includeWeeklyPages = true,
      coverColorHex = 0xFF1E3A8AL,
    )
    // 1 overview + 2 * (1 monthly + 5 weekly 7-day slices) = 13 pages & 13 outline bookmarks
    assertEquals(13, planWithWeekly.pages.size)
    assertEquals(13, planWithWeekly.bookmarks.size)
    assertTrue(planWithWeekly.title.contains("2026"))
    assertEquals(planWithWeekly.pages.size, planWithWeekly.objectsByPageId.size)

    val planMonthlyOnly = DigitalDiaryGenerator.generateDiary(
      startYear = 2026,
      startMonth = 4,
      monthCount = 3,
      includeWeeklyPages = false,
    )
    assertEquals(4, planMonthlyOnly.pages.size)
    assertEquals(4, planMonthlyOnly.bookmarks.size)
  }

  @Test
  fun myNotePackManagerRoundTripsJsonAndZipBundle() {
    val bundle = MyNotePackBundle(
      packName = "Exam Prep Pack",
      createdAtMs = 1_700_000_000_000L,
      penCases = listOf(PenCaseProfile(id = "pc-1", name = "Dark Study")),
      colorPalette = listOf(0xFF1E40AFL, 0xFF10B981L),
    )

    val encoded = MyNotePackManager.encodePack(bundle)
    val decoded = MyNotePackManager.decodePack(encoded)
    assertEquals("Exam Prep Pack", decoded.packName)
    assertEquals("Dark Study", decoded.penCases.first().name)
    assertEquals(listOf(0xFF1E40AFL, 0xFF10B981L), decoded.colorPalette)

    val zipOut = ByteArrayOutputStream()
    MyNotePackManager.exportPackZip(bundle, zipOut)
    val zipBytes = zipOut.toByteArray()
    assertTrue(zipBytes.isNotEmpty())

    val restored = MyNotePackManager.importPackZip(ByteArrayInputStream(zipBytes))
    assertNotNull(restored)
    assertEquals("Exam Prep Pack", restored!!.packName)
    assertEquals(1, restored.penCases.size)
  }

  @Test
  fun fsrsSchedulerSchedulesForwardWhenRememberedAndResetsOnLapse() {
    val now = 1_700_000_000_000L
    val fresh = TapeItem(id = "t1", x = 10f, y = 10f, widthDp = 80f, heightDp = 24f)
    assertTrue(FsrsScheduler.isDue(fresh, now))

    val remembered = FsrsScheduler.scheduleReview(fresh, remembered = true, nowMs = now)
    assertEquals(1, remembered.correctCount)
    assertTrue(remembered.nextReviewAtMs > now)
    assertTrue(remembered.fsrsStabilityDays >= 1f)
    assertFalse(FsrsScheduler.isDue(remembered, now + 1_000L))

    val lapsed = FsrsScheduler.scheduleReview(remembered, remembered = false, nowMs = now + 5_000L)
    assertEquals(1, lapsed.wrongCount)
    assertTrue(lapsed.fsrsDifficulty > remembered.fsrsDifficulty)
    assertTrue(lapsed.fsrsStabilityDays <= 3f)
  }

  @Test
  fun v34ModelsSupportBackwardCompatibleSerialization() {
    // Legacy empty JSON object must deserialize cleanly with all v3.4 defaults
    val legacySettings = json.decodeFromString<AppSettings>("{}")
    assertEquals(ToolbarSkin.DEFAULT, legacySettings.toolbarSkin)
    assertEquals(HermesMode.DISCORD_WEB, legacySettings.hermesMode)
    assertFalse(legacySettings.compactHomeListMode)
    assertFalse(legacySettings.penSoundEnabled)

    val legacyTextBox = json.decodeFromString<TextBoxItem>(
      """{"id":"tb1","x":10.0,"y":20.0,"text":"hello"}""",
    )
    assertFalse(legacyTextBox.isVerticalText)
    assertFalse(legacyTextBox.isRtl)
    assertEquals(1.25f, legacyTextBox.lineSpacingMultiplier, 0.01f)

    // Round-trip new v3.4 models
    val quiz = QuizQuestion(
      question = "2 + 2 = ?",
      options = listOf("3", "4", "5"),
      correctAnswer = "4",
      explanation = "Basic arithmetic",
      isFillInBlank = false,
    )
    val attempt = QuizAttemptRecord(
      notebookId = "nb-1",
      pageIndex = 2,
      score = 4,
      total = 5,
    )
    val highlight = PdfHighlightItem(
      rectLeftDp = 10f,
      rectTopDp = 20f,
      rectRightDp = 120f,
      rectBottomDp = 40f,
      style = PdfHighlightStyle.UNDERLINE,
      extractedText = "Important theorem",
    )
    val refLink = PdfReferenceLink(
      label = "See Fig. 3",
      sourcePageIndex = 1,
      sourceWorldY = 80f,
      excerptText = "Fig 3 detail",
    )
    val webDav = WebDavConfig(
      enabled = true,
      preset = WebDavProviderPreset.NEXTCLOUD,
      baseUrl = "https://nextcloud.example.com/remote.php/dav/files/alice",
      username = "alice",
    )

    assertEquals(quiz, json.decodeFromString<QuizQuestion>(json.encodeToString(quiz)))
    assertEquals(attempt, json.decodeFromString<QuizAttemptRecord>(json.encodeToString(attempt)))
    assertEquals(highlight, json.decodeFromString<PdfHighlightItem>(json.encodeToString(highlight)))
    assertEquals(refLink, json.decodeFromString<PdfReferenceLink>(json.encodeToString(refLink)))
    assertEquals(webDav, json.decodeFromString<WebDavConfig>(json.encodeToString(webDav)))
    assertEquals(EraserFilter.TAPE_ONLY, EraserFilter.valueOf("TAPE_ONLY"))
    assertEquals(LassoFilter.INK_ONLY, LassoFilter.valueOf("INK_ONLY"))
  }
}
