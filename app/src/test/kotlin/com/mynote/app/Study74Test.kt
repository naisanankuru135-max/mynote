package com.mynote.app

import com.mynote.app.data.*
import com.mynote.app.ui.editor.*
import java.time.LocalDate
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class Study74Test {
  @get:Rule val root=TemporaryFolder()
  private fun card(label:String)=TapeItem(x=0f,y=0f,widthDp=40f,heightDp=20f,label=label)

  @Test fun allDueAndConditionalUndo()=runBlocking {
    val repo=FileNotebookRepository(root.newFolder())
    val book=repo.createNotebook("講義",NotebookMode.PAGED,PaperTemplate.GRID,0xff000000)
    val objects=PageObjects(tapes=List(52){card("Q$it")})
    val id=book.pageIds.first()
    repo.savePageObjects(book.id,id,objects)
    assertEquals(40,repo.loadDueFsrsTapes().size)
    val before=repo.reviewQueue()
    assertEquals(52,before.size)
    val old=before.first()
    val good=FsrsScheduler.scheduleReview(old.tape,FsrsRating.GOOD)
    assertTrue(repo.changeReview(old,good))
    assertEquals(51,repo.reviewQueue().size)
    assertFalse(repo.changeReview(old,old.tape))
    assertTrue(repo.changeReview(old.copy(tape=good),old.tape))
    assertEquals(before,repo.reviewQueue())
    assertFalse(repo.changeReview(old.copy(tape=good),old.tape))
  }

  @Test fun ankiIdentitySurvivesTextAndPageOrderChanges() {
    val page=PageMeta()
    val tape=card("数学")
    fun uid(t:TapeItem,deck:String,reverse:Boolean):String {
      val pages=listOf(page,PageMeta())
      val spec=AnkiApkgExporter.buildCardSpecsFromNotebook("授業",if(reverse) pages.reversed() else pages,
        mapOf(page.id to PageObjects(tapes=listOf(t)))).single()
      return AnkiApkgExporter.stableGuid(deck,spec.sourceId)
    }
    val first=uid(tape,"book",false)
    assertEquals(first,uid(tape.copy(label="数II"),"book",true))
    assertNotEquals(first,uid(tape,"copy",false))
    assertNotEquals(first,uid(card("数学"),"book",false))
  }

  @Test fun recordingTimeSkipsPauses() {
    val clip=AudioClipMeta(title="講義",fileName="a.m4a",pageIndex=0,startedAtMs=1000,durationMs=10000,
      pauses=listOf(AudioGap(2000,5000),AudioGap(6000,9000)))
    assertNull(clip.soundPosition(999))
    assertNull(clip.soundPosition(4000))
    assertEquals(1000L,clip.soundPosition(5000))
    assertEquals(3000L,clip.soundPosition(10000))
    assertEquals(10000L,clip.inkTime(3000))
    assertNull(clip.soundPosition(24000))
  }

  @Test fun selectedOnlyAndOriginalUnchanged() {
    val cards=listOf(card("first"),card("second"))
    val objects=PageObjects(tapes=cards)
    val peek=objects.tapeState(setOf(cards.first().id),true)
    assertTrue(peek.tapes.first().isRevealed)
    assertFalse(peek.tapes.last().isRevealed)
    assertEquals(objects,peek.tapeState(null,false))
    assertTrue(objects.tapes.none {it.isRevealed})
  }

  @Test fun fiscalYearLeapDayAndSixRows() {
    val plan=DigitalDiaryGenerator.generateDiary(2027,4,12,monday=true,holidays=setOf(LocalDate.of(2028,2,29)))
    val cells=plan.objectsByPageId.values.flatMap {it.tables}.map{it.cells}
    assertEquals(12,cells.count {it.first()=="月"})
    assertEquals(1,cells.flatten().count {it=="29休"})
    assertEquals(1,cells.flatten().count {it=="休講"})
    assertTrue(plan.bookmarks.all {it.pageIndex in plan.pages.indices})
    assertEquals(366,cells.filter {it.first()!="月"}.sumOf {it.size/2-1})
  }

  @Test fun axesAndDimensions() {
    assertEquals("1.25",measuredSum("1m + 25cm").total)
    assertEquals("30",measuredSum("90分-1時間").total)
    assertTrue(runCatching { measuredSum("1m+2kg") }.isFailure)
    val crosses=MathGraphHelper.intersections(listOf("x^2","1"),-3.0,3.0)
    assertEquals(2,crosses.size)
    assertEquals(-1.0,crosses.first().first,1e-4)
    assertTrue(MathGraphHelper.intersections(listOf("1/x","0"),-3.0,3.0).isEmpty())
  }

  @Test fun settingsIdsRoundTrip() {
    assertEquals(10,editorSettings.map {it.id}.distinct().size)
    for(entry in editorSettings) assertEquals(entry.title,readFeature(entry.id))
    for(title in listOf("A4分割印刷","Anki 暗記カード")) assertEquals(title,readFeature(storeFeature(title)))
  }
}
