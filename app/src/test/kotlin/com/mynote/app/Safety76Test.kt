package com.mynote.app

import com.mynote.app.data.*
import com.mynote.app.ui.editor.EditorUiState
import com.mynote.app.ui.editor.pageActionUnavailable
import com.mynote.app.ui.editor.storeFeature
import java.io.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class Safety76Test {
  @get:Rule val temp=TemporaryFolder()
  private fun fixture(name:String)=File("src/test/resources/compat75",name)
  private fun old():FileNotebookRepository {
    val root=temp.newFolder()
    java.util.zip.ZipFile(fixture("old75.zip")).use { zip ->
      for(entry in zip.entries()) {
        if(entry.isDirectory) continue
        val file=root.within(*entry.name.split('/').toTypedArray())
        file.parentFile.mkdirs()
        zip.getInputStream(entry).use { input -> file.outputStream().use { input.copyTo(it) } }
      }
    }
    return FileNotebookRepository(root)
  }
  private suspend fun checkOld(repo:FileNotebookRepository):NotebookDocument {
    val note=repo.listNotebooks().single()
    val doc=repo.loadNotebookDocument(note.id)!!
    assertEquals(2,doc.pages.size)
    assertEquals("旧版の本文",repo.loadPageObjects(note.id,doc.pages.first().id).textBoxes.single().text)
    return doc
  }
  @Test fun updateInPlace()=runBlocking {
    val repo=old()
    val doc=checkOld(repo)
    repo.saveEditorSnapshot(doc,doc.copy(meta=doc.meta.copy(title="新しいタイトル")))
    assertEquals("新しいタイトル",checkOld(repo).meta.title)
  }
  @Test fun restoreBackup()=runBlocking {
    val repo=FileNotebookRepository(temp.newFolder())
    fixture("backup.zip").inputStream().use { assertNotNull(repo.importBackupZip(it)) }
    checkOld(repo)
    Unit
  }
  @Test fun restoreFile()=runBlocking {
    val repo=FileNotebookRepository(temp.newFolder())
    RandomAccessFile(fixture("file.mynote"),"r").use {
      val vault=VaultFile(it.channel)
      assertEquals(1,VaultEngine(repo,vault).restore(vault.revision()))
    }
    checkOld(repo)
    Unit
  }
  @Test fun syncFolderTwice()=runBlocking {
    val repo=FileNotebookRepository(temp.newFolder())
    val folder=temp.newFolder()
    check(fixture("tree").copyRecursively(folder))
    val tree=object:SyncTree {
      override fun names()=folder.list()!!.toSet()
      override fun read(name:String):InputStream=File(folder,name).inputStream()
      override fun create(name:String,write:(OutputStream)->Unit){File(folder,name).outputStream().use(write)}
    }
    val cache=temp.newFile().also { it.delete() }
    fun sync()=FolderVault(tree,cache,"second")
    val first=sync().sync(repo,null,null,acknowledge=true)
    checkOld(repo)
    val before=tree.names()
    sync().sync(repo,first.receipt.anchor,first.tag,acknowledge=true)
    checkOld(repo)
    assertEquals(before,tree.names())
    val item=sync().review(repo).single()
    assertTrue(runCatching {sync().review(repo,item.copy(tip="missing"))}.isFailure)
    sync().review(repo,item)
    assertEquals(2,repo.listNotebooks().size)
    assertEquals(before,tree.names())
  }
  @Test fun keepConcurrentAppends()=runBlocking {
    val repo=old()
    val doc=checkOld(repo)
    val a=PageMeta()
    val b=PageMeta()
    for(page in listOf(a,b)) repo.saveEditorSnapshot(doc,doc.copy(pages=doc.pages+page))
    assertEquals((doc.pages+a+b).map{it.id}.toSet(),repo.loadNotebookDocument(doc.meta.id)!!.pages.map{it.id}.toSet())
  }
  @Test fun rescueConflict()=runBlocking {
    val repo=old()
    val doc=checkOld(repo)
    suspend fun rename(title:String)=repo.saveEditorSnapshot(doc,doc.copy(meta=doc.meta.copy(title=title)))
    rename("先")
    assertTrue(runCatching {rename("後")}.exceptionOrNull() is SaveConflict)
    assertEquals("先",repo.loadNotebookDocument(doc.meta.id)!!.meta.title)
    assertTrue(repo.salvage(doc.meta.id)!!.title.endsWith("後"))
  }
  @Test fun recoverDamagedMetadata()=runBlocking {
    val repo=old()
    val doc=checkOld(repo)
    repo.saveNotebookDocument(doc.copy(meta=doc.meta.copy(title="次")))
    File(repo.getNotebookDir(doc.meta.id),"meta.json").writeText("{")
    assertNull(repo.loadNotebookDocument(doc.meta.id))
    assertTrue(runCatching { repo.saveNotebookDocument(doc) }.isFailure)
    assertNotNull(repo.salvage(doc.meta.id))
  }
  @Test fun preserveRootAliasAndRejectEscapingChild() {
    val root=temp.newFolder()
    val alias=File(root,".")
    assertEquals(File(alias,"pages/page"),alias.within("pages","page"))
    assertTrue(runCatching {alias.within("..","page")}.isFailure)
  }
  @Test fun editClockSurvivesRoundedFileTimeAndLegacyFiles() {
    val root=temp.newFolder()
    val clock=File(root,"edit-clock.tmp")
    val now=1700000000123L
    clock.writeBytes(java.nio.ByteBuffer.allocate(8).putLong(now).array())
    assertTrue(clock.setLastModified(now-123))
    assertEquals(now,root.contentEditTime())
    clock.writeBytes(byteArrayOf())
    assertEquals(clock.lastModified(),root.contentEditTime())
  }
  @Test fun absentAndMissingAreDifferent()=runBlocking {
    val repo=old()
    val doc=checkOld(repo)
    assertNull(repo.loadNotebookDocument("not-created"))
    assertFalse(repo.damagedBooks.value.contains("not-created"))
    assertTrue(File(repo.getNotebookDir(doc.meta.id),"meta.json").delete())
    assertNull(repo.loadNotebookDocument(doc.meta.id))
    assertTrue(repo.damagedBooks.value.contains(doc.meta.id))
    assertTrue(runCatching {repo.vaultShelf()}.isFailure)
  }
  @Test fun compareOldBackupWithSnapshot()=runBlocking {
    val repo=old()
    val doc=checkOld(repo)
    val zip=temp.newFile()
    zip.outputStream().use {repo.exportAllNotebooksZip(it)}
    repo.savePageObjects(doc.meta.id,doc.pages.first().id,PageObjects())
    val result=com.mynote.app.ui.home.compareBackupPages(zip,repo,repo.listNotebooks())
    assertTrue(result,result.contains("現在版で1冊") && result.contains("1冊中0冊"))
  }
  @Test fun rejectInvalidReferences()=runBlocking {
    val repo=old()
    val doc=checkOld(repo)
    for(name in listOf("../bad","..","a/b","a\\b","")) {
      assertTrue(runCatching {repo.getNotebookDir(name)}.isFailure)
      assertTrue(runCatching {doc.copy(pages=listOf(PageMeta(id=name))).checkedDocument()}.isFailure)
      assertTrue(runCatching {doc.copy(meta=doc.meta.copy(coverImageFileName=name.ifEmpty{".."})).checkedDocument()}.isFailure)
    }
  }
  @Test fun sharedTextIsIdempotentAndBoundToPage()=runBlocking {
    val repo=old()
    val doc=checkOld(repo)
    val page=doc.pages.last()
    val op=CollabOp(pageIndex=1,kind=CollabOpKind.ADD_TEXT,payloadJson="""{"x":1,"y":2,"text":"文字"}""").checkedFor(page)
    repeat(2){assertTrue(repo.appendShared(doc.meta.id,op))}
    assertEquals("文字",repo.loadPageObjects(doc.meta.id,page.id).textBoxes.single().text)
    assertFalse(repo.appendShared(doc.meta.id,op.copy(pageIndex=0)))
    assertTrue(runCatching {op.copy(payloadJson="""{"x":-1,"y":2,"text":"文字"}""").checkedFor(page)}.isFailure)
  }
  @Test fun davNamesAndTransport() {
    assertFalse(WebDavSyncClient.validEndpoint("http://example.org/"))
    val xml="""<D:multistatus xmlns:D="DAV:"><D:href>/a/%E6%9C%AC+%20&amp;.zip</D:href></D:multistatus>"""
    assertEquals("本+ &.zip",WebDavSyncClient.parsePropfindHrefs(xml).single().name)
    assertTrue(runCatching { WebDavSyncClient.parsePropfindHrefs("<!DOCTYPE foo>"+xml) }.isFailure)
  }
  @Test fun pageCommandsFollowCurrentSelection() {
    val state=EditorUiState(pages=listOf(PageMeta()))
    fun disabled(key:String,screen:EditorUiState=state)=screen.pageActionUnavailable(storeFeature(key),false,false){false}
    for(key in listOf("外部発表ミラー","元に戻す","やり直し","整列・均等配置","PDFページ抽出","タイムラプス","テープ一括開閉","ジャンプ元へ戻る","ジャンプ先へ進む")) {
      assertTrue(key,disabled(key))
    }
    assertFalse(disabled("元に戻す",state.copy(canUndo=true)))
    assertFalse(disabled("PDFページ抽出",state.copy(pages=listOf(PageMeta(pdfPageIndex=0)))))
  }
  @Test fun commentReplyAndResolveAreRepeatable() {
    fun apply(before:PageObjects,kind:CollabOpKind,json:String):PageObjects {
      val op=CollabOp(id=kind.name,kind=kind,payloadJson=json).checkedFor(PageMeta())
      val once=before.withOp(op)
      assertEquals(once,once.withOp(op))
      return once
    }
    val root=apply(PageObjects(),CollabOpKind.ADD_COMMENT,"""{"text":"質問"}""")
    val reply=apply(root,CollabOpKind.REPLY_COMMENT,"""{"threadId":"shared-ADD_COMMENT","text":"返信"}""")
    assertEquals(1,reply.comments.single().replies.size)
    val done=apply(reply,CollabOpKind.RESOLVE_COMMENT,"""{"threadId":"shared-ADD_COMMENT","resolved":true}""")
    assertTrue(done.comments.single().isResolved)
  }
  @Test fun largeGenerationsUseSameIds() {
    val ids=(0..20000).map { it.toString(16).padStart(32,'0') }
    val index=RetiredIds.verified(ids.reversed(),temp.newFolder())
    assertEquals(ids,index)
    assertTrue(ids.last() in index)
    assertFalse("f".repeat(32) in index)
  }
  @Test fun linkRevocationDisconnectsGuests() {
    MirrorAccess.reset(null)
    val link=CollabRoomHub.createShareLink("one",commentOnly=true)
    val ticket=MirrorAccess.issue("guest",link.token,"")!!
    assertTrue(MirrorAccess.clients.value.containsKey(ticket))
    CollabRoomHub.revoke("one")
    assertFalse(MirrorAccess.clients.value.containsKey(ticket))
    assertNull(MirrorAccess.issue("guest",link.token,""))
  }
  @Test fun pairingNeedsApproval() {
    MirrorAccess.reset(null)
    try {
      val code=MirrorAccess.code
      val key=MirrorAccess.issue("pc",null,code)!!
      assertNull(MirrorAccess.issue("pc",null,code))
      assertFalse(MirrorAccess.clients.value.getValue(key).approved)
      MirrorAccess.approve(key)
      assertTrue(MirrorAccess.clients.value.getValue(key).approved)
      MirrorAccess.disconnect(key)
      assertTrue(MirrorAccess.clients.value.isEmpty())
      MirrorAccess.ends=0
      assertNull(MirrorAccess.issue("pc",null,MirrorAccess.code))
      repeat(5){assertTrue(MirrorAccess.allow("limit",true,10))}
      assertFalse(MirrorAccess.allow("limit",true,11))
      assertTrue(MirrorAccess.allow("limit",true,30011))
    } finally { MirrorAccess.reset(null) }
  }
}
