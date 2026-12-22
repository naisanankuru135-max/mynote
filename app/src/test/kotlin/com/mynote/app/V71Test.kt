package com.mynote.app

import com.mynote.app.data.*
import com.mynote.app.ui.editor.*
import com.mynote.app.ui.home.mergeTags
import org.junit.*
import org.junit.Assert.*
import org.junit.rules.TemporaryFolder
import kotlinx.coroutines.runBlocking

class V71Test {
  @get:Rule val folder=TemporaryFolder()
  @Test fun reorderStudyPairsWithoutDroppingExtraSheets() {
    val papers=List(500){PageMeta(pdfPageIndex=it)}
    val extra=PageMeta()
    val first=studyPairs(papers+extra,false)
    assertEquals(1001,first.size)
    assertEquals(first,studyPairs(first,false))
    val reversed=studyPairs(first.reversed(),true)
    assertEquals(first.map{it.id}.toSet(),reversed.map{it.id}.toSet())
    assertEquals(extra,reversed.last())
    for(i in 0 until 500) {
      assertEquals(papers[499-i].id,reversed[2*i].memoFor)
      assertEquals(papers[499-i],reversed[2*i+1])
    }
  }
  @Test fun completeIndexIncludesLastPage()=runBlocking {
    val repo=FileNotebookRepository(folder.newFolder())
    val b=repo.createNotebook("資料",NotebookMode.PAGED,PaperTemplate.GRID,0xff443322L,pageCount=3)
    val t=TextBoxItem(x=0f,y=0f,text=(1..201).joinToString("\n"){"[ ] 課題 $it"})
    repo.savePageObjects(b.id,b.pageIds.last(),PageObjects(textBoxes=listOf(t)))
    val data=repo.collectSmartAccessBundle()
    assertEquals(201,data.todos.size)
    assertEquals(2,data.todos.single{it.text.endsWith(" 201")}.pageIndex)
    assertTrue(b.id in data.updated)
    assertEquals(2,repo.matchingPages("課題 201","本文")[b.id])
    assertFalse(b.id in repo.matchingPages("課題","タイトル"))
    assertFalse(b.id in repo.matchingPages("資料","本文"))
    assertTrue(b.id in repo.matchingPages("資料","タイトル"))
  }
  @Test fun boundedStreamsRejectOverrunAndCancel()=runBlocking {
    val bytes=ByteArray(32769)
    assertArrayEquals(bytes,bytes.inputStream().limitedBytes(bytes.size))
    assertTrue(runCatching{bytes.inputStream().limitedBytes(bytes.size-1)}.isFailure)
    val out=java.io.ByteArrayOutputStream()
    assertTrue(runCatching{bytes.inputStream().transferLimited(out,32768)}.isFailure)
    assertEquals(32768,out.size())
    assertTrue(runCatching{bytes.inputStream().limitedBytes(bytes.size){throw kotlinx.coroutines.CancellationException()}}.exceptionOrNull() is kotlinx.coroutines.CancellationException)
  }
  @Test fun normalizedTagMerge(){
    assertEquals(listOf("国語","数学"),mergeTags(listOf(" Ａ","a","国語"),"A","数学"))
    assertEquals(listOf("英語"),mergeTags(listOf("英語"),"A","数学"))
  }
  @Test fun tagIdsAreDistinct(){
    assertTrue(settingIds.size>30)
    assertEquals(settingIds.size,settingIds.values.toSet().size)
  }
  @Test fun nonDestructiveCrops(){
    assertTrue(PlacementPlan().crop().isEmpty())
    assertEquals(4,PlacementPlan(inset=.05f).crop().distinct().size)
    val crop=PlacementPlan(cuts=listOf(.05f,.1f,.2f,.3f)).crop()
    assertEquals(NormalizedPoint(.05f,.1f),crop[0])
    assertEquals(NormalizedPoint(.8f,.7f),crop[2])
  }
  @Test fun quotationFollowsRotation(){
    val page=PageMeta(widthDp=800f,heightDp=1200f)
    val box=listOf(.25f,.125f,.75f,.5f,0f)
    assertEquals(600f,quoteRect(page.copy(rotationDegrees=90),box)!!.left,.01f)
    assertEquals(200f,quoteRect(page.copy(rotationDegrees=90),box)!!.top,.01f)
    assertEquals(quoteRect(page,box),quoteRect(page.copy(rotationDegrees=360),box))
    assertNull(quoteRect(page,emptyList()))
  }
  @Test fun undoOnlyUnchangedEmptyFolder()=runBlocking {
    val repo=FileNotebookRepository(folder.newFolder())
    val a=repo.createFolder("資料",0xff123456L,null,"a")
    val b=repo.createFolder("資料",0xff123456L,null,"b")
    assertFalse(repo.reviseEmptyFolder(a,a.id,false))
    assertTrue(repo.reviseEmptyFolder(a,b.id,false))
    assertFalse(repo.reviseEmptyFolder(b,null,true))
    assertFalse(repo.reviseEmptyFolder(a,null,true))
    val moved=a.copy(parentId=b.id)
    repo.createNotebook("保存",NotebookMode.PAGED,PaperTemplate.GRID,0xff443322L,folderId=a.id)
    assertFalse(repo.reviseEmptyFolder(moved,null,true))
    val empty=repo.createFolder("取消",0xff123456L,null,"c")
    assertTrue(repo.reviseEmptyFolder(empty,null,true))
  }
  @Test fun historyIsolation(){
    val a=FileNotebookRepository(folder.newFolder())
    val b=FileNotebookRepository(folder.newFolder())
    repeat(30){ReferenceTrail.record(a,"book","p$it")}
    assertEquals(24,ReferenceTrail.recent(a).size)
    assertEquals("p29",ReferenceTrail.recent(a).first().second)
    assertTrue(ReferenceTrail.recent(b).isEmpty())
  }
}
