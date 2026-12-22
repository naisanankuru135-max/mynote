package com.mynote.app

import com.mynote.app.data.*
import com.mynote.app.ui.editor.inEvening
import com.mynote.app.ui.editor.showsOption
import kotlinx.coroutines.runBlocking
import org.junit.*
import org.junit.Assert.*
import org.junit.rules.TemporaryFolder
import java.io.File

internal class Recovery75Test {
  @get:Rule val tmp=TemporaryFolder()

  @Test fun retainsMediaAndRefusesBrokenCopy()= runBlocking {
    val repo=FileNotebookRepository(tmp.newFolder())
    val id=repo.createNotebook("講義",NotebookMode.PAGED,PaperTemplate.GRID,0xff000000).id
    val doc=repo.loadNotebookDocument(id)!!
    val p=doc.pages.first().copy(pdfPageIndex=0)
    repo.saveNotebookDocument(doc.copy(pages=listOf(p),audioClips=listOf(
      AudioClipMeta(title="a",fileName="a.m4a",pageIndex=0,startedAtMs=1,durationMs=2))))
    fun attachments(book:String)=listOf(repo.getMediaFile(book,"i.jpg"),repo.getAudioFile(book,"a.m4a"),repo.getPdfFile(book))
    attachments(id).forEach { it.parentFile!!.mkdirs();it.writeText(it.name);it.setLastModified(1) }
    repo.savePageObjects(id,p.id,PageObjects(images=listOf(ImageItem(fileName="i.jpg",x=0f,y=1f))))
    val snap=repo.captureVersion(id).getOrThrow()
    repo.savePageObjects(id,p.id,PageObjects())
    repo.saveNotebookDocument(doc)
    repo.pruneOrphanMediaFiles(id,0)
    val copy=repo.versionCopy(id,snap.id)
    assertNotEquals(id,copy.id)
    attachments(copy.id).forEach { assertEquals(it.name,it.readText()) }
    assertTrue(repo.getMediaFile(id,"i.jpg").delete())
    assertTrue(runCatching {repo.versionCopy(id,snap.id)}.isFailure)
    assertEquals(2,repo.listNotebooks().size)
  }

  @Test fun oldIndexLookupsAndLimits() {
    val ids=RetiredIds.verified(List(100000){(99999-it).toString(16).padStart(32,'0')})
    assertTrue("1".padStart(32,'0') in ids)
    assertTrue("1869f".padStart(32,'0') in ids)
    assertFalse("186a0".padStart(32,'0') in ids)
    assertTrue(runCatching {RetiredIds.verified(listOf(ids.first(),ids.first()))}.isFailure)
    assertTrue(runCatching {RetiredIds.verified(listOf("invalid"))}.isFailure)
    assertTrue(indexNotice(INDEX_LIMIT-1).isNotEmpty())
    assertTrue(indexNotice(INDEX_LIMIT+1).contains("保留"))
    val buffer=BoundedIndex()
    val block=ByteArray(65536)
    repeat(256){buffer.write(block)}
    assertTrue(runCatching {buffer.write(1)}.exceptionOrNull() is IndexOverflow)
  }

  @Test fun contentKeysSurviveRenamesAndDetectChanges(){
    val a=tmp.newFile()
    val b=tmp.newFile()
    a.writeText("voice")
    b.writeText("voice")
    assertEquals(audioKey(a),audioKey(b))
    b.appendText("more")
    assertNotEquals(audioKey(a),audioKey(b))
    assertNotNull(com.mynote.app.ui.home.mailDate("Tue, 3 Jun 2008 11:05:30 +0000 (UTC)"))
    assertNull(com.mynote.app.ui.home.mailDate("不明"))
    val msg=EmailToNoteManager.ParsedEmailMessage("a","bc","d","body",emptyList(),emptyList())
    assertEquals(msg.receiptKey(),msg.copy().receiptKey())
    assertNotEquals(msg.receiptKey(),msg.copy(subject="ab",from="c").receiptKey())
    assertNotEquals(msg.receiptKey(),msg.copy(imageAttachments=listOf("a" to byteArrayOf(0))).receiptKey())
  }

  @Test fun toolbarOptionVisibility() {
    for(simple in listOf(true,false)) for(hiding in listOf(true,false)){
      val s=AppSettings(simpleToolbar=simple,hideToolsWhileWriting=hiding)
      assertEquals(simple&&hiding,s.showsOption("setting.19"))
      assertEquals(hiding,s.showsOption("setting.20"))
      assertEquals(!simple,s.showsOption("setting.35"))
      assertEquals(!simple,s.showsOption("setting.44"))
      assertEquals(!simple,s.showsOption("setting.45"))
    }
  }

  @Test fun scheduleBoundaries(){
    val hours=0..23
    assertEquals((0..6).toList()+(20..23).toList(),hours.filter {inEvening(it,20,7)})
    assertEquals((6..8).toList(),hours.filter {inEvening(it,6,9)})
    assertTrue(hours.all {inEvening(it,0,0)})
  }
}
