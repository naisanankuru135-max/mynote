package com.mynote.app

import com.mynote.app.data.AudioClipMeta
import com.mynote.app.data.EmptyBackupException
import com.mynote.app.data.FileNotebookRepository
import com.mynote.app.data.NotebookMode
import com.mynote.app.data.PaperTemplate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class DriveTwoWaySyncTest {

  @get:Rule
  val tempFolder = TemporaryFolder()

  @Test
  fun exportAllNotebooksZip_throwsEmptyBackupException_whenNoNotebooksOrFolders() = runTest {
    val repo = FileNotebookRepository(tempFolder.newFolder("empty_repo"))
    assertFalse(repo.hasSyncableContent())

    var threwEmpty = false
    try {
      repo.exportAllNotebooksZip(ByteArrayOutputStream())
    } catch (_: EmptyBackupException) {
      threwEmpty = true
    }
    assertTrue("Expected EmptyBackupException for empty repo", threwEmpty)
  }

  @Test
  fun exportAllNotebooksZip_throwsIOException_whenIndexJsonCorrupt() = runTest {
    val dir = tempFolder.newFolder("corrupt_repo")
    File(dir, "index.json").writeText("{not valid json")
    val repo = FileNotebookRepository(dir)

    var threwIo = false
    try {
      repo.exportAllNotebooksZip(ByteArrayOutputStream())
    } catch (e: IOException) {
      threwIo = e !is EmptyBackupException
    }
    assertTrue("Expected IOException when index.json is corrupt", threwIo)
  }

  @Test
  fun mergeBackupOrBundleZip_skipsLegacyEmpty169ByteZipWithoutLosingLocalData() = runTest {
    val repo = FileNotebookRepository(tempFolder.newFolder("local_repo"))
    val nb = repo.createNotebook("大切なノート", NotebookMode.PAGED, PaperTemplate.GRID, 0xFF3949ABL)

    val emptyZipBytes = ByteArrayOutputStream().apply {
      ZipOutputStream(this).use { zip ->
        zip.putNextEntry(ZipEntry("bundle_manifest.json"))
        zip.write("""{"version":1}""".toByteArray(Charsets.UTF_8))
        zip.closeEntry()
      }
    }.toByteArray()

    val report = repo.mergeBackupOrBundleZip(ByteArrayInputStream(emptyZipBytes))
    assertTrue(report.remoteWasEmpty)
    assertTrue(report.localHasNewerOrExtraData)
    val remaining = repo.notebooks.first()
    assertEquals(listOf(nb.id), remaining.map { it.id })
  }

  @Test
  fun mergeBackupOrBundleZip_preservesIdsAndMergesFoldersAndNewerNotesTwoWay() = runTest {
    val repoA = FileNotebookRepository(tempFolder.newFolder("repoA"))
    val repoB = FileNotebookRepository(tempFolder.newFolder("repoB"))

    val parentFolder = repoA.createFolder("講義")
    val childFolder = repoA.createFolder("数学", parentId = parentFolder.id)
    val sharedNote = repoA.createNotebook("線形代数", NotebookMode.PAGED, PaperTemplate.GRID, 0xFF3949ABL, folderId = childFolder.id)

    val zipABytes = ByteArrayOutputStream().also { repoA.exportAllNotebooksZip(it) }.toByteArray()

    // Repo B (empty device) pulls & merges from A -> gets nested folder + note with exact IDs
    val reportB1 = repoB.mergeBackupOrBundleZip(ByteArrayInputStream(zipABytes))
    assertEquals(1, reportB1.addedNotebooks)
    assertEquals(2, reportB1.mergedFolders)
    assertFalse(reportB1.localHasNewerOrExtraData)
    assertEquals(1, repoB.notebooks.first().size)
    assertEquals(childFolder.id, repoB.notebooks.first().first().folderId)

    // Merging the same snapshot again must NOT duplicate notebooks!
    val reportB2 = repoB.mergeBackupOrBundleZip(ByteArrayInputStream(zipABytes))
    assertEquals(0, reportB2.addedNotebooks)
    assertEquals(0, reportB2.updatedNotebooks)
    assertEquals(1, repoB.notebooks.first().size)

    // Repo B edits sharedNote newer and adds a local-only note, while Repo A also keeps its copy
    val docB = requireNotNull(repoB.loadNotebookDocument(sharedNote.id))
    val futureUpdatedMs = docB.meta.updatedAtMs + 60_000L
    repoB.saveNotebookDocument(docB.copy(meta = docB.meta.copy(title = "線形代数（スマホ更新）", updatedAtMs = futureUpdatedMs)))
    val bOnlyNote = repoB.createNotebook("英語メモ", NotebookMode.PAGED, PaperTemplate.RULED, 0xFF1E88E5L)

    val zipBBytes = ByteArrayOutputStream().also { repoB.exportAllNotebooksZip(it) }.toByteArray()
    val reportA = repoA.mergeBackupOrBundleZip(ByteArrayInputStream(zipBBytes))
    assertEquals(1, reportA.addedNotebooks)
    assertEquals(1, reportA.updatedNotebooks)

    val notesInA = repoA.notebooks.first().associateBy { it.id }
    assertEquals("線形代数（スマホ更新）", notesInA[sharedNote.id]?.title)
    assertNotNull(notesInA[bOnlyNote.id])
  }

  @Test
  fun mergeBackupOrBundleZip_propagatesDeletionTombstonesAndFolderDeletionsOptionB() = runTest {
    val repoA = FileNotebookRepository(tempFolder.newFolder("tombA"))
    val repoB = FileNotebookRepository(tempFolder.newFolder("tombB"))

    val folder = repoA.createFolder("削除予定フォルダ")
    val note1 = repoA.createNotebook("消すノート", NotebookMode.PAGED, PaperTemplate.GRID, 0xFF3949ABL, folderId = folder.id)
    val note2 = repoA.createNotebook("残すノート", NotebookMode.PAGED, PaperTemplate.GRID, 0xFF1E88E5L)

    val initialZip = ByteArrayOutputStream().also { repoA.exportAllNotebooksZip(it) }.toByteArray()
    repoB.mergeBackupOrBundleZip(ByteArrayInputStream(initialZip))
    assertEquals(2, repoB.notebooks.first().size)
    assertEquals(1, repoB.folders.first().size)

    // Wait 5ms so tombstone timestamp is strictly >= created/updated timestamp
    Thread.sleep(5)
    repoA.deletePermanently(note1.id)
    repoA.deleteFolder(folder.id)

    val deleteZip = ByteArrayOutputStream().also { repoA.exportAllNotebooksZip(it) }.toByteArray()
    val reportB = repoB.mergeBackupOrBundleZip(ByteArrayInputStream(deleteZip))

    assertEquals(1, reportB.deletedNotebooks)
    assertEquals(1, reportB.deletedFolders)
    assertEquals(listOf(note2.id), repoB.notebooks.first().map { it.id })
    assertTrue(repoB.folders.first().isEmpty())
  }

  @Test
  fun findMatchingNotebookIds_matchesAudioTranscriptsAndSummaries() = runTest {
    val repo = FileNotebookRepository(tempFolder.newFolder("search_repo"))
    val nb = repo.createNotebook("生物講義", NotebookMode.PAGED, PaperTemplate.GRID, 0xFF3949ABL)
    val doc = requireNotNull(repo.loadNotebookDocument(nb.id))
    repo.saveNotebookDocument(
      doc.copy(
        audioClips = listOf(
          AudioClipMeta(
            fileName = "clip1.m4a",
            title = "細胞分裂",
            pageIndex = 0,
            startedAtMs = 1_000L,
            durationMs = 12_000L,
            transcript = "[00:02] ミトコンドリアのクリステ構造とATP合成について説明します。",
            aiSummary = "酸化的リン酸化の要点",
          ),
        ),
      ),
    )

    assertEquals(setOf(nb.id), repo.findMatchingNotebookIds("ミトコンドリア"))
    assertEquals(setOf(nb.id), repo.findMatchingNotebookIds("酸化的リン酸化"))
    assertTrue(repo.findMatchingNotebookIds("存在しない単語xyz").isEmpty())
  }
}
