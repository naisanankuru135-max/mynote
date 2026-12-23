package com.mynote.app

import com.mynote.app.data.*
import com.mynote.app.ui.editor.toolbarSlots
import org.junit.Assert.*
import org.junit.Test

class Editing66Test {
  @Test fun widthIsMonotonicEvenAtPresetBoundaries() {
    for (preset in EraserSize.entries) {
      for (width in 1..60) {
        assertEquals(width.toFloat(), preset.radiusPx(2f, .5f, true, width.toFloat()), 0f)
        assertEquals(width / 2f, preset.radiusPx(1f, 1f, false, width.toFloat()), 0f)
      }
      assertEquals(preset.radiusDp, preset.radiusPx(1f, 1f, false, 0f), 0f)
    }
  }

  @Test fun legacyAndAllFingerModesHaveUnambiguousActions() {
    val settings = AppSettings()
    assertEquals(FingerTouchMode.PAN, settings.effectiveFingerMode)
    for (mode in FingerTouchMode.entries) {
      val next = settings.withFingerMode(mode)
      assertEquals(mode, next.effectiveFingerMode)
      assertEquals(mode != FingerTouchMode.DRAW, next.stylusOnlyDrawing)
    }
  }

  private val pages = List(6) { PageMeta(id = "p$it", pdfPageIndex = it) }
  @Test fun extractionConfinesSourcesAndNeverWidensMissingSelection() {
    val live = pages.reversed() + PageMeta(id = "foreign", pdfPageIndex = 3, pdfSourceFileName = "other")
    val ids = annotatedIds(live, null, listOf(3,4,5))!!
    assertEquals(setOf("p2","p3","p4"), ids)
    val doc = NotebookDocument(NotebookMeta(title = "test"), live)
    assertEquals(listOf("p4","p3","p2"), doc.forExport(ids)!!.meta.pageIds)
    assertNull(doc.forExport(ids + "missing"))
    assertNull(annotatedIds(pages, null, listOf(1,7)))
    assertNull(annotatedIds(pages + pages[0].copy(id = "dup"), null, listOf(1)))
    assertNull(annotatedIds(pages, null, emptyList()))
    assertEquals(setOf("foreign"), annotatedIds(live, "other", listOf(4)))
  }

  @Test fun restoreAllNonemptyProperPageSubsetsInOriginalOrder() {
    for (mask in 1..62) {
      val removed = pages.mapIndexedNotNull { i, page ->
        if ((mask and (1 shl i)) == 0) null else page.copy(removedFrom = i, removedAt = 1L)
      }
      val live = pages.filter { p -> removed.none { it.id == p.id } }
      assertEquals(pages, restoreBatch(live, removed.reversed()))
    }
  }

  @Test fun guestPermissionsAreScopedAndRevocable() {
    val book = "test66"
    com.mynote.app.data.MirrorAccess.reset(book)
    fun permits(token: String, method: String, id: String = book):Boolean {
      val ticket=com.mynote.app.data.MirrorAccess.issue("peer",token,"") ?: return false
      return LocalHttpMirrorServer.isAuthorized(LocalHttpMirrorServer.HttpRequestParsed(method,
        if (method == "GET") "/api/page.png" else "/api/collab/ops",
        mapOf("notebookId" to id),mapOf("cookie" to "mn76=$ticket"),"peer"))
    }
    val read = CollabRoomHub.createShareLink(book)
    assertTrue(permits(read.token, "GET"))
    assertFalse(permits(read.token, "POST"))
    assertFalse(permits(read.token, "GET", "other"))
    val edit = CollabRoomHub.createShareLink(book, allowGuestEdit = true)
    assertFalse(permits(read.token, "GET"))
    assertTrue(permits(edit.token, "POST"))
    val locked = CollabRoomHub.createShareLink(book, "secret")
    assertFalse(permits(locked.token, "GET"))
    assertFalse(permits(edit.token, "POST"))
  }

  @Test fun normalAndCompactBarsFitFourPensAndThreeControls() {
    for (width in listOf(358,360,400)) assertTrue(toolbarSlots(width) >= 7)
    for (width in 280..800) assertTrue(toolbarSlots(width) * 49 + 11 <= width)
  }

  @Test fun pngCoversEvenOpenedAnswersWhenRequested() {
    assertTrue(pngOptions(false, true).coverRevealedTapes)
    assertFalse(pngOptions(false, true).includeBackground)
    assertFalse(pngOptions(true, false).includeTapes)
    assertFalse(PdfExportOptions().coverRevealedTapes)
  }
}
