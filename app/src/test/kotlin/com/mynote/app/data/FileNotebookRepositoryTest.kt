package com.mynote.app.data

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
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
import java.security.MessageDigest
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class FileNotebookRepositoryTest {

  @Test fun oldDriveCredentialsAreRemovedWithoutLosingNotesOrAiSettings() = runTest {
    val dir = tempFolder.newFolder()
    val original = FileNotebookRepository(dir)
    val note = original.createNotebook("数学", NotebookMode.PAGED, PaperTemplate.GRID, 0xFF3949AB)
    original.saveSettings(AppSettings(geminiApiKey = "keep-ai", leftHandedMode = true))
    val primary = File(dir, "settings.json")
    val mirror = File(dir, "settings.recovery.json")
    val old = primary.readText().replaceFirst("{", """{"googleDriveAccessToken":"legacy","isGoogleDriveLinked":true,"drivePdfAutoMirror":true,""")
    primary.writeText(old)
    mirror.writeText(old)
    val token = File(dir, "drive_token.bin").apply { writeText("obsolete") }
    val tmp = File(dir, "drive_token.bin.example.tmp").apply { writeText("obsolete") }
    val repo = FileNotebookRepository(dir)
    assertEquals("keep-ai", repo.loadSettings().geminiApiKey)
    assertTrue(repo.loadSettings().leftHandedMode)
    assertNotNull(repo.loadNotebookDocument(note.id))
    assertFalse(token.exists() || tmp.exists())
    for (f in listOf(primary, mirror)) {
      val raw = f.readText()
      assertFalse(listOf("googleDriveAccessToken", "isGoogleDriveLinked", "drivePdfAutoMirror", "legacy", "keep-ai").any { it in raw })
    }
  }

  @Test fun upgradeRecoversOldMirrorWithoutRestoringAccessToken() = runTest {
    val dir = tempFolder.newFolder()
    val primary = File(dir, "settings.json").apply { writeText("{broken") }
    val mirror = File(dir, "settings.recovery.json").apply {
      writeText("""{"googleDriveAccessToken":"obsolete","leftHandedMode":true}""")
    }
    assertTrue(FileNotebookRepository(dir).loadSettings().leftHandedMode)
    assertFalse(primary.readText().contains("obsolete"))
    assertFalse(mirror.readText().contains("obsolete"))
  }

  @Test fun upgradeCleansOnlyLegacyFieldsInStaleMirror() = runTest {
    val dir = tempFolder.newFolder()
    File(dir,"settings.json").writeText("""{"leftHandedMode":true}""")
    val mirror = File(dir,"settings.recovery.json").apply { writeText("""{"googleDriveAccessToken":"obsolete"}""") }
    assertTrue(FileNotebookRepository(dir).loadSettings().leftHandedMode)
    assertFalse(mirror.readText().contains("obsolete"))
    assertTrue(mirror.readText().contains("leftHandedMode"))
  }

  @get:Rule
  val tempFolder = TemporaryFolder()

  @Test
  fun reviewScanKeepsTheEarliestFortyInStableOrder() = runTest {
    val repo = FileNotebookRepository(tempFolder.newFolder("review"))
    val meta = repo.createNotebook("復習", NotebookMode.PAGED, PaperTemplate.GRID, 0xFF3949AB)
    val tapes = List(200) {
      TapeItem(id = it.toString(), x = 1f, y = 2f, widthDp = 50f, heightDp = 20f, nextReviewAtMs = 100L - it % 90)
    }
    repo.savePageObjects(meta.id, meta.pageIds.first(), PageObjects(tapes = tapes,
      textBoxes = listOf(TextBoxItem(x = 1f, y = 1f, text = "長い本文".repeat(50000)))))
    assertEquals(tapes.sortedBy { it.nextReviewAtMs }.take(40), repo.loadDueFsrsTapes(500).map { it.tape })
  }

  @Test
  fun createLoadPinLockTrashRestoreAndPermanentDeleteNotebook() = runTest {
    val repo = FileNotebookRepository(tempFolder.newFolder("mynote"))

    val created = repo.createNotebook(
      title = "微分積分ノート",
      mode = NotebookMode.PAGED,
      template = PaperTemplate.CORNELL,
      coverColorHex = 0xFF3949AB,
    )

    val list = repo.notebooks.first()
    assertEquals(1, list.size)
    assertEquals("微分積分ノート", list.first().title)

    val loadedDoc = repo.loadNotebookDocument(created.id)
    assertNotNull(loadedDoc)
    assertEquals(1, loadedDoc!!.pages.size)

    repo.togglePin(created.id)
    assertTrue(repo.notebooks.first().first().isPinned)

    repo.toggleLock(created.id)
    assertTrue(repo.notebooks.first().first().isLocked)

    repo.renameNotebook(created.id, "解析学まとめ")
    assertEquals("解析学まとめ", repo.notebooks.first().first().title)

    // Move to Trash -> Restore -> Move to Trash -> Empty Trash
    repo.moveToTrash(created.id)
    assertTrue(repo.notebooks.first().isEmpty())
    assertEquals(1, repo.trashedNotebooks.first().size)

    repo.restoreFromTrash(created.id)
    assertEquals(1, repo.notebooks.first().size)
    assertTrue(repo.trashedNotebooks.first().isEmpty())

    repo.moveToTrash(created.id)
    repo.emptyTrash()
    assertTrue(repo.trashedNotebooks.first().isEmpty())
    assertNull(repo.loadNotebookDocument(created.id))
  }

  @Test
  fun pageObjectsSettingsAndBackupZipRoundTrip() = runTest {
    val rootDir = tempFolder.newFolder("mynote_full")
    val repo = FileNotebookRepository(rootDir)
    val meta = repo.createNotebook("量子力学", NotebookMode.PAGED, PaperTemplate.GRID, 0xFF00897B)
    val doc = repo.loadNotebookDocument(meta.id)!!
    val pageId = doc.pages.first().id

    val objs = PageObjects(
      tapes = listOf(TapeItem(x = 10f, y = 20f, widthDp = 120f, heightDp = 30f)),
      textBoxes = listOf(TextBoxItem(x = 30f, y = 80f, text = "シュレーディンガー方程式")),
      tables = listOf(TableItem(x = 40f, y = 140f, rows = 2, cols = 2, cells = listOf("H", "E", "psi", "1"))),
    )
    repo.savePageObjects(meta.id, pageId, objs)

    val reloadedObjs = repo.loadPageObjects(meta.id, pageId)
    assertEquals(1, reloadedObjs.tapes.size)
    assertEquals("シュレーディンガー方程式", reloadedObjs.textBoxes.first().text)
    assertEquals(listOf("H", "E", "psi", "1"), reloadedObjs.tables.first().cells)

    val pinHash = FileNotebookRepository.hashPin("2580")
    assertTrue(pinHash.startsWith("pbkdf2$"))
    assertTrue(FileNotebookRepository.verifyPin("2580", pinHash))
    assertFalse(FileNotebookRepository.verifyPin("0000", pinHash))

    // Legacy unsalted SHA-256 compatibility
    val legacySha = MessageDigest.getInstance("SHA-256")
      .digest("1234".toByteArray(Charsets.UTF_8))
      .joinToString("") { "%02x".format(it) }
    assertTrue(FileNotebookRepository.verifyPin("1234", legacySha))

    repo.saveSettings(
      AppSettings(
        geminiApiKey = "test-secret-key",
        pinHashSha256 = pinHash,
        syncSmartInversionWithOs = true,
        stylusOnlyDrawing = true,
      ),
    )
    // API key must NOT be written in plaintext inside settings.json
    val rawSettingsJson = File(rootDir, "settings.json").readText()
    assertFalse(rawSettingsJson.contains("test-secret-key"))

    val loadedSettings = repo.loadSettings()
    assertEquals("test-secret-key", loadedSettings.geminiApiKey)
    assertEquals(pinHash, loadedSettings.pinHashSha256)
    assertTrue(loadedSettings.syncSmartInversionWithOs)
    assertTrue(loadedSettings.stylusOnlyDrawing)

    // Export and import backup ZIP
    val zipBytes = ByteArrayOutputStream().use { out ->
      repo.exportBackupZip(meta.id, out)
      out.toByteArray()
    }
    val imported = ByteArrayInputStream(zipBytes).use { input ->
      repo.importBackupZip(input)
    }
    assertNotNull(imported)
    assertNotEquals(meta.id, imported!!.id)
    assertEquals("量子力学", imported.title)
    assertEquals(2, repo.notebooks.first().size)
  }

  @Test
  fun importBackupZip_blocksZipSlipEntries() = runTest {
    val rootDir = tempFolder.newFolder("mynote_zipslip")
    val repo = FileNotebookRepository(rootDir)
    val evilZip = ByteArrayOutputStream().use { bos ->
      ZipOutputStream(bos).use { zos ->
        zos.putNextEntry(ZipEntry("../escaped.txt"))
        zos.write("malicious".toByteArray())
        zos.closeEntry()
      }
      bos.toByteArray()
    }
    val result = repo.importBackupZip(ByteArrayInputStream(evilZip))
    assertNull(result)
    assertFalse(File(rootDir, "escaped.txt").exists())
  }

  @Test
  fun importBackupZip_rejectsTooManyEntriesZipBomb() = runTest {
    val rootDir = tempFolder.newFolder("mynote_zipbomb")
    val repo = FileNotebookRepository(rootDir)
    val bombZip = ByteArrayOutputStream().use { bos ->
      ZipOutputStream(bos).use { zos ->
        for (i in 0..FileNotebookRepository.MAX_ZIP_ENTRIES) {
          zos.putNextEntry(ZipEntry("pages/p_$i.json"))
          zos.write("{}".toByteArray())
          zos.closeEntry()
        }
      }
      bos.toByteArray()
    }
    val result = repo.importBackupZip(ByteArrayInputStream(bombZip))
    assertNull(result)
    assertTrue(repo.notebooks.first().isEmpty())
  }

  @Test
  fun getAudioFile_sanitizesPathTraversal() = runTest {
    val rootDir = tempFolder.newFolder("mynote_audio_san")
    val repo = FileNotebookRepository(rootDir)
    val meta = repo.createNotebook("Audio Test", NotebookMode.PAGED, PaperTemplate.BLANK, 0xFF3949AB)

    val audioFile = repo.getAudioFile(meta.id, "../../evil.m4a")
    assertEquals("evil.m4a", audioFile.name)
    assertEquals("audio", audioFile.parentFile?.name)
    assertFalse(File(rootDir, "evil.m4a").exists())

    val invalidRejected = try {
      repo.getAudioFile(meta.id, "..")
      false
    } catch (_: IllegalArgumentException) {
      true
    }
    assertTrue(invalidRejected)
  }

  @Test
  fun saveAndLoadPenBox_persistsCustomizations() = runTest {
    val repo = FileNotebookRepository(tempFolder.newFolder("mynote_penbox"))
    val defaults = repo.loadPenBox()
    assertEquals(16, defaults.size)

    val modified = defaults.toMutableList().apply {
      set(0, defaults[0].copy(colorHex = 0xFFFF5722, sizeDp = 4.5f))
    }
    repo.savePenBox(modified)

    val reloaded = repo.loadPenBox()
    assertEquals(0xFFFF5722, reloaded[0].colorHex)
    assertEquals(4.5f, reloaded[0].sizeDp, 0.01f)
  }

  @Test
  fun folders_createMoveRenameAndDeletePreservingNotebooks() = runTest {
    val repo = FileNotebookRepository(tempFolder.newFolder("mynote_folders"))
    val nb1 = repo.createNotebook("数学I", NotebookMode.PAGED, PaperTemplate.GRID, 0xFF3949AB)
    val nb2 = repo.createNotebook("線形代数", NotebookMode.PAGED, PaperTemplate.GRID, 0xFF00897B)

    val folder = repo.createFolder("大学講義", 0xFF3949AB)
    assertEquals(1, repo.folders.first().size)

    repo.moveNotebooksToFolder(setOf(nb1.id, nb2.id), folder.id)
    assertTrue(repo.notebooks.first().all { it.folderId == folder.id })

    repo.renameFolder(folder.id, "理工学部ノート")
    assertEquals("理工学部ノート", repo.folders.first().first().name)

    // Deleting a folder must keep the notebooks cleanly ungrouped (folderId == null)
    repo.deleteFolder(folder.id)
    assertTrue(repo.folders.first().isEmpty())
    val remaining = repo.notebooks.first()
    assertEquals(2, remaining.size)
    assertTrue(remaining.all { it.folderId == null })
  }

  @Test
  fun exportAllNotebooksZip_and_importBackupOrBundleZip_roundTripsFolders() = runTest {
    val srcRepo = FileNotebookRepository(tempFolder.newFolder("mynote_bundle_src"))
    val folder = srcRepo.createFolder("資格勉強", 0xFF00897B)
    val nb1 = srcRepo.createNotebook("統計検定", NotebookMode.PAGED, PaperTemplate.RULED, 0xFF3949AB, folder.id)
    val nb2 = srcRepo.createNotebook("フリーメモ", NotebookMode.INFINITE, PaperTemplate.DOT, 0xFFD81B60)

    val bundleBytes = ByteArrayOutputStream().use { out ->
      srcRepo.exportAllNotebooksZip(out)
      out.toByteArray()
    }

    val dstRepo = FileNotebookRepository(tempFolder.newFolder("mynote_bundle_dst"))
    val imported = ByteArrayInputStream(bundleBytes).use { input ->
      dstRepo.importBackupOrBundleZip(input)
    }

    assertEquals(2, imported.size)
    val dstFolders = dstRepo.folders.first()
    assertEquals(1, dstFolders.size)
    assertEquals("資格勉強", dstFolders.first().name)
    val restoredNb1 = dstRepo.notebooks.first().first { it.title == "統計検定" }
    val restoredNb2 = dstRepo.notebooks.first().first { it.title == "フリーメモ" }
    assertNotEquals(nb1.id, restoredNb1.id)
    assertNotEquals(nb2.id, restoredNb2.id)
    assertEquals(dstFolders.first().id, restoredNb1.folderId)
    assertNull(restoredNb2.folderId)
  }

  @Test
  fun settings_migratesLegacyModel_andPersistsRecentColors() = runTest {
    val rootDir = tempFolder.newFolder("mynote_settings_v11")
    val repo = FileNotebookRepository(rootDir)
    val customColors = listOf(0xFFABCDEF, 0xFF112233, 0xFF445566, 0xFF778899, 0xFFAABBCC)

    repo.saveSettings(
      AppSettings(
        geminiApiKey = "gem-key",
        geminiModel = "gemini-2.5-flash",
        recentPenColors = customColors,
      ),
    )

    val rawSettings = File(rootDir, "settings.json").readText()
    assertFalse(rawSettings.contains("gem-key"))

    val loaded = repo.loadSettings()
    assertEquals(DEFAULT_GEMINI_MODEL, loaded.geminiModel)
    assertEquals(customColors, loaded.recentPenColors)
  }

  @Test
  fun v2Features_nestedFolders_tags_stamps_stats_and_quickStart() = runTest {
    val repo = FileNotebookRepository(tempFolder.newFolder("mynote_v2_features"))

    val sample = repo.createQuickStartSampleNotebookIfNeeded()
    assertNotNull(sample)
    assertTrue(sample!!.tags.contains("ガイド"))

    val parent = repo.createFolder("大学", 0xFF0F766E)
    val child = repo.createFolder("微分積分", 0xFF3949AB, parentId = parent.id)
    assertEquals(parent.id, child.parentId)

    repo.updateNotebookTags(sample.id, listOf("数学/微積", "ガイド"))
    assertEquals(listOf("数学/微積", "ガイド"), repo.notebooks.first().first { it.id == sample.id }.tags)

    val stamp = CustomStamp(name = "星印", svgContent = "<svg viewBox='0 0 24 24'><circle cx='12' cy='12' r='8'/></svg>")
    repo.saveCustomStamps(listOf(stamp))
    assertEquals(1, repo.loadCustomStamps().size)

    repo.recordStudyActivity(strokesDelta = 15, focusMinutesDelta = 25, tapeReviewsDelta = 3)
    val stats = repo.loadStudyStats()
    assertEquals(1, stats.size)
    assertEquals(15, stats.first().strokeCount)
    assertEquals(25, stats.first().focusMinutes)
    assertEquals(3, stats.first().tapeReviewCount)

    // Markdown export preserves headers and content
    val doc = repo.loadNotebookDocument(sample.id)!!
    val md = PdfHelper.exportNotebookToMarkdown(repo, doc)
    assertTrue(md.contains("# Quick Start Guide"))
    assertTrue(md.contains("暗記テープ"))
  }

  @Test
  fun v3Features_folderEmoji_csvStamps_fsrsTapes_crossSnippets_and_documentMode() = runTest {
    val repo = FileNotebookRepository(tempFolder.newFolder("mynote_v3_features"))

    val folder = repo.createFolder("英語長文", 0xFF0284C7, iconEmoji = "🗣️")
    assertEquals("🗣️", folder.iconEmoji)
    repo.updateFolderStyle(folder.id, "英語演習", 0xFF7C3AED, "📚")
    val updatedFolder = repo.folders.first().first { it.id == folder.id }
    assertEquals("英語演習", updatedFolder.name)
    assertEquals("📚", updatedFolder.iconEmoji)

    val customCsv = CsvTableStamp(name = "自作表", rows = 2, cols = 2, cells = listOf("A", "B", "1", "2"))
    repo.saveCsvTableStamps(listOf(customCsv))
    assertEquals(1, repo.loadCsvTableStamps().size)

    val meta = repo.createNotebook("単語復習", NotebookMode.PAGED, PaperTemplate.GRID, 0xFF3949AB)
    val doc = repo.loadNotebookDocument(meta.id)!!
    val pageId = doc.pages.first().id
    val tape = TapeItem(x = 20f, y = 20f, widthDp = 100f, heightDp = 30f, label = "photosynthesis")
    repo.savePageObjects(
      meta.id,
      pageId,
      PageObjects(
        tapes = listOf(tape),
        textBoxes = listOf(TextBoxItem(x = 10f, y = 10f, text = "光合成の仕組みについて")),
      ),
    )

    val dueBefore = repo.loadDueFsrsTapes()
    assertEquals(1, dueBefore.size)
    repo.gradeTapeReview(meta.id, pageId, tape.id, remembered = true)
    assertTrue(repo.loadDueFsrsTapes().isEmpty())

    val snippets = repo.collectCrossNotebookSnippets("光合成")
    assertEquals(1, snippets.size)
    assertEquals("単語復習", snippets.first().notebookTitle)

    val docMode = repo.createNotebook("研究メモ", NotebookMode.DOCUMENT, PaperTemplate.BLANK, 0xFF0F766E)
    val docLoaded = repo.loadNotebookDocument(docMode.id)!!
    repo.saveNotebookDocument(
      docLoaded.copy(
        documentBlocks = listOf(
          DocumentBlock(type = DocumentBlockType.HEADING_1, text = "第1章"),
          DocumentBlock(type = DocumentBlockType.CHECKLIST, text = "実験確認", checked = true),
        ),
      ),
    )
    val exportedMd = PdfHelper.exportNotebookToMarkdown(repo, repo.loadNotebookDocument(docMode.id)!!)
    assertTrue(exportedMd.contains("# 第1章"))
    assertTrue(exportedMd.contains("- [x] 実験確認"))
  }

  @Test
  fun v3_1Features_paperStylePresets_perPageGradient_and_decorLockMetadata() = runTest {
    val repo = FileNotebookRepository(tempFolder.newFolder("mynote_v3_1_features"))

    val presetDecor = BackgroundDecorItem(
      x = 120f,
      y = 240f,
      widthDp = 180f,
      heightDp = 90f,
      opacity = 0.25f,
      clipToPageBounds = true,
      svgContent = "<svg viewBox='0 0 24 24'><circle cx='12' cy='12' r='10'/></svg>",
      textWatermark = "CONFIDENTIAL",
      rotationDegrees = -15f,
      useTint = true,
      tintColorHex = 0xFF1E88E5,
    )
    val preset = PaperStylePreset(
      id = "preset_morning_sky",
      name = "朝焼け方眼",
      template = PaperTemplate.GRID,
      backgroundColorHex = 0xFFFFF8E1,
      paperGradientEndHex = 0xFFE3F2FD,
      paperGradientAngleDeg = 135f,
      paperTexture = PaperTexture.PAPER_GRAIN,
      showTemplateLines = true,
      gridLineColorHex = 0xFF3949AB,
      gridLineAlpha = 0.45f,
      backgroundDecors = listOf(presetDecor),
    )
    repo.savePaperStylePresets(listOf(preset))
    val loadedPresets = repo.loadPaperStylePresets()
    assertEquals(1, loadedPresets.size)
    val restoredPreset = loadedPresets.first()
    assertEquals("朝焼け方眼", restoredPreset.name)
    assertEquals(0xFFE3F2FD, restoredPreset.paperGradientEndHex)
    assertEquals(135f, restoredPreset.paperGradientAngleDeg, 1e-3f)
    assertEquals(PaperTexture.PAPER_GRAIN, restoredPreset.paperTexture)
    assertTrue(restoredPreset.showTemplateLines)
    assertEquals(0xFF3949AB, restoredPreset.gridLineColorHex)
    assertEquals(0.45f, restoredPreset.gridLineAlpha, 1e-3f)
    assertEquals(1, restoredPreset.backgroundDecors.size)
    assertEquals("CONFIDENTIAL", restoredPreset.backgroundDecors.first().textWatermark)
    assertEquals(-15f, restoredPreset.backgroundDecors.first().rotationDegrees, 1e-3f)
    assertTrue(restoredPreset.backgroundDecors.first().useTint)
    assertEquals(0xFF1E88E5, restoredPreset.backgroundDecors.first().tintColorHex)

    val meta = repo.createNotebook("用紙デザイン検証", NotebookMode.PAGED, PaperTemplate.RULED, 0xFF3949AB)
    val doc = repo.loadNotebookDocument(meta.id)!!
    val page1 = doc.pages.first().copy(
      templateOverride = PaperTemplate.GRID,
      backgroundColorHex = 0xFFFFF8E1,
      paperGradientEndHex = 0xFFFCE4EC,
      paperGradientAngleDeg = 90f,
      showTemplateLines = true,
      gridLineColorHex = 0xFF00897B,
      gridLineAlpha = 0.6f,
    )
    val page2 = PageMeta(
      templateOverride = PaperTemplate.BLANK,
      backgroundColorHex = 0xFF263238,
      paperGradientEndHex = null,
      paperGradientAngleDeg = 0f,
      paperTexture = PaperTexture.CHALKBOARD,
      showTemplateLines = false,
      gridLineColorHex = null,
      gridLineAlpha = 1f,
    )
    repo.saveNotebookDocument(doc.copy(pages = listOf(page1, page2)))

    val reloadedDoc = repo.loadNotebookDocument(meta.id)!!
    assertEquals(2, reloadedDoc.pages.size)
    val p1 = reloadedDoc.pages[0]
    val p2 = reloadedDoc.pages[1]
    assertEquals(0xFFFCE4EC, p1.paperGradientEndHex)
    assertEquals(90f, p1.paperGradientAngleDeg, 1e-3f)
    assertTrue(p1.showTemplateLines)
    assertEquals(0xFF00897B, p1.gridLineColorHex)
    assertEquals(0.6f, p1.gridLineAlpha, 1e-3f)

    assertEquals(0xFF263238, p2.backgroundColorHex)
    assertNull(p2.paperGradientEndHex)
    assertFalse(p2.showTemplateLines)
    assertEquals(PaperTexture.CHALKBOARD, p2.paperTexture)

    repo.savePageObjects(meta.id, p1.id, PageObjects(backgroundDecors = listOf(presetDecor)))
    val p1Objects = repo.loadPageObjects(meta.id, p1.id)
    assertEquals(1, p1Objects.backgroundDecors.size)
    val d1 = p1Objects.backgroundDecors.first()
    assertEquals("CONFIDENTIAL", d1.textWatermark)
    assertEquals(-15f, d1.rotationDegrees, 1e-3f)
    assertTrue(d1.useTint)
    assertTrue(d1.clipToPageBounds)
  }

  @Test
  fun v3_2Features_tableTransparentCells_and_orphanMediaGarbageCollection() = runTest {
    val repo = FileNotebookRepository(tempFolder.newFolder("mynote_v3_2_features"))
    val meta = repo.createNotebook("メディア整理", NotebookMode.PAGED, PaperTemplate.GRID, 0xFF3949AB)
    val doc = repo.loadNotebookDocument(meta.id)!!
    val pageId = doc.pages.first().id

    val keepImage = repo.getMediaFile(meta.id, "keep_img.png").apply { writeBytes(byteArrayOf(1, 2, 3)) }
    val keepDecor = repo.getMediaFile(meta.id, "keep_decor.png").apply { writeBytes(byteArrayOf(4, 5, 6)) }
    val orphanMedia = repo.getMediaFile(meta.id, "orphan_img.png").apply { writeBytes(byteArrayOf(7, 8, 9)) }

    val keepAudio = repo.getAudioFile(meta.id, "keep_clip.m4a").apply { writeBytes(byteArrayOf(10, 11)) }
    val orphanAudio = repo.getAudioFile(meta.id, "orphan_clip.m4a").apply { writeBytes(byteArrayOf(12, 13)) }

    repo.savePageObjects(
      meta.id,
      pageId,
      PageObjects(
        images = listOf(ImageItem(fileName = keepImage.name, x = 20f, y = 20f)),
        backgroundDecors = listOf(BackgroundDecorItem(fileName = keepDecor.name)),
        tables = listOf(TableItem(x = 40f, y = 120f, transparentCells = true)),
      ),
    )
    repo.saveNotebookDocument(
      doc.copy(
        audioClips = listOf(
          AudioClipMeta(
            title = "講義1",
            fileName = keepAudio.name,
            pageIndex = 0,
            startedAtMs = 1000L,
            durationMs = 5000L,
          ),
        ),
      ),
    )

    val reloadedObjs = repo.loadPageObjects(meta.id, pageId)
    assertEquals(1, reloadedObjs.tables.size)
    assertTrue(reloadedObjs.tables.first().transparentCells)

    val deletedCount = repo.pruneOrphanMediaFiles(meta.id, minAgeMs = 0L)
    assertEquals(2, deletedCount)
    assertTrue(keepImage.exists())
    assertTrue(keepDecor.exists())
    assertTrue(keepAudio.exists())
    assertFalse(orphanMedia.exists())
    assertFalse(orphanAudio.exists())
  }
}
