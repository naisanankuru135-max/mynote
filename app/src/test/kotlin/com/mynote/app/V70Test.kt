package com.mynote.app

import com.mynote.app.data.*
import com.mynote.app.ui.editor.*
import java.io.File
import org.junit.*
import org.junit.Assert.*
import org.junit.rules.TemporaryFolder
import kotlinx.coroutines.runBlocking

class V70Test {
  @get:Rule val folder = TemporaryFolder()
  private val repo by lazy { FileNotebookRepository(folder.newFolder()) }
  private suspend fun create(n:Int=1) = repo.createNotebook("新規",NotebookMode.PAGED,PaperTemplate.RULED,
    0xff112233L,paperOrientation=PaperOrientation.LANDSCAPE,pageCount=n)

  @Test fun coverAndBundle() = runBlocking {
    val m=repo.createNotebook("表紙",NotebookMode.PAGED,PaperTemplate.RULED,0xff002244L,pageCount=37,includeCover=true)
    val doc=repo.loadNotebookDocument(m.id)!!
    assertEquals(38,doc.pages.size)
    assertTrue(doc.pages.first().isCoverPage)
    assertEquals(37,doc.pages.count{!it.isCoverPage})
    val zip=folder.newFile()
    repo.exportAllNotebooksZip(zip.outputStream())
    assertEquals(m.updatedAtMs,com.mynote.app.ui.home.inspectBundle(zip)[m.id])
    zip.writeText("broken")
    assertTrue(runCatching { com.mynote.app.ui.home.inspectBundle(zip) }.isFailure)
  }
  @Test fun countAndIdentity() = runBlocking {
    for(n in listOf(1,37,100,500)) {
      val doc = repo.loadNotebookDocument(create(n).id)!!
      assertEquals(n,doc.pages.map{it.id}.distinct().size)
      assertEquals(n,doc.pages.map{it.layers.first().id}.distinct().size)
      assertTrue(doc.pages.all{it.widthDp>it.heightDp})
    }
    for(n in listOf(0,-1,501)) assertTrue(runCatching {create(n)}.isFailure)
  }
  @Test fun inheritedStationery() {
    val original=PageMeta(templateOverride=PaperTemplate.GRID,gridLineSpacingDp=33f,margin=PageMargin(leftDp=12f))
    val page=newSheet(null,original)
    assertEquals(PaperTemplate.GRID,page.templateOverride)
    assertEquals(original.margin,page.margin)
    assertEquals(original.gridLineSpacingDp,page.gridLineSpacingDp)
    assertNotEquals(page.layers.first().id,original.layers.first().id)
    assertNull(newSheet(null,original.copy(pdfPageIndex=2,pdfSourceFileName="a.pdf")).pdfSourceFileName)
    assertNull(newSheet(null,original,standard=true).templateOverride)
    assertEquals(PaperTemplate.BLANK,newSheet(null,original,PaperTemplate.BLANK).templateOverride)
  }
  @Test fun shiftReferences() {
    val st=EditorUiState(bookmarks=listOf(ExcerptBookmark(label="test",pageIndex=1,worldX=1f,worldY=1f)),
      audioClips=listOf(AudioClipMeta(title="record",fileName="clip",pageIndex=1,startedAtMs=8L,durationMs=10L)),
      jumpBackStack=listOf(JumpOrigin(1,CanvasCamera())),mindMapNodes=listOf(MindMapNode(title="mind",sourcePageIndex=1)))
    val next=st.shiftAfterInsert(1,5)
    assertEquals(6,next.bookmarks.single().pageIndex)
    assertEquals(6,next.audioClips.single().pageIndex)
    assertEquals(6,next.jumpBackStack.single().pageIndex)
    assertEquals(6,next.mindMapNodes.single().sourcePageIndex)
    assertEquals(st,st.shiftAfterInsert(2,5))
  }
  @Test fun protectAndRescue() = runBlocking {
    val m=create()
    val p=repo.loadNotebookDocument(m.id)!!.pages.first()
    val layer=p.layers.first().id
    val file=File(repo.getNotebookDir(m.id),"pages/${p.id}/layers/$layer.json")
    file.parentFile!!.mkdirs()
    file.writeText("{")
    repo.loadLayerStrokes(m.id,p.id,layer)
    assertTrue(m.id in repo.damagedBooks.value)
    assertTrue(runCatching {repo.saveLayerStrokes(m.id,p.id,layer,emptyList())}.isFailure)
    val copy=repo.salvage(m.id)!!
    assertNotEquals(m.id,copy.id)
    assertEquals("{",file.readText())
    assertTrue(repo.loadLayerStrokes(copy.id,p.id,layer).isEmpty())
    assertFalse(copy.id in repo.damagedBooks.value)
  }
  @Test fun brokenObjectsCannotBeReplacedWithBlank() = runBlocking {
    val m=create()
    val p=m.pageIds.first()
    val file=File(repo.getNotebookDir(m.id),"pages/$p/objects.json")
    file.parentFile!!.mkdirs()
    file.writeText("{")
    repo.loadPageObjects(m.id,p)
    assertTrue(runCatching {repo.savePageObjects(m.id,p,PageObjects())}.isFailure)
    assertEquals("{",file.readText())
  }
  @Test fun sourceCopyIsIndependent() = runBlocking {
    val a=create();val b=create()
    val doc=repo.loadNotebookDocument(a.id)!!
    repo.saveNotebookDocument(doc.copy(pages=listOf(doc.pages.first().copy(pdfPageIndex=0,pdfSourceFileName="external.pdf"))))
    val src=repo.getPdfSourceFile(a.id,"external.pdf")
    src.writeText("first")
    assertTrue(repo.copyPageToNotebook(a.id,a.pageIds.first(),b.id))
    src.writeText("second")
    val page=repo.loadNotebookDocument(b.id)!!.pages.last()
    assertEquals("first",repo.getPdfSourceFile(b.id,page.pdfSourceFileName!!).readText())
  }
}
