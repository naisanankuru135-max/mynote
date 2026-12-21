package com.mynote.app

import android.content.Intent
import android.net.Uri
import android.provider.MediaStore
import android.content.ContentValues
import androidx.ink.brush.InputToolType
import androidx.ink.strokes.MutableStrokeInputBatch
import androidx.ink.strokes.Stroke
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.mynote.app.data.*
import com.mynote.app.ui.editor.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import org.junit.*
import org.junit.runner.RunWith
import java.io.File
import java.io.RandomAccessFile
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class FolderDriveTest {
  @Test fun realTree() = runBlocking {
    val args = InstrumentationRegistry.getArguments()
    val target = args.getString("emptyDriveLab")
    Assume.assumeTrue(target?.startsWith("000-MyNote-694-") == true || target?.startsWith("000-MyNote-696-") == true)
    val c = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext
    check(c.packageName.endsWith(".preview"))
    val uriFile = File(c.cacheDir,"folder-test-uri")
    if (!uriFile.exists()) {
      c.startActivity(Intent(c,FolderGrantActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
      withTimeout(240000) { while (!uriFile.exists() || uriFile.length()==0L) delay(500) }
    }
    val uri = Uri.parse(uriFile.readText())
    val tree = SafSyncTree(c.contentResolver,uri,{})
    check(tree.title() == target)
    if (target!!.startsWith("000-MyNote-696-")) {
      maintenanceLab(File(c.cacheDir,"lab-"+UUID.randomUUID()).apply { mkdirs() },tree) {
        android.util.Log.i("Folder696",it)
      }
      return@runBlocking
    }
    val repo = FileNotebookRepository.getInstance(c)
    repo.refreshNotebooks()
    val p = c.getSharedPreferences("one_file_v1",0)
    fun log(s: String) = android.util.Log.i("Folder694",s)
    suspend fun sync() {
      check(SingleFileSync.run(c,manual=true)) { SingleFileSync.status.value.message }
    }
    suspend fun waitForCount(n: Int) {
      withTimeout(60000) { while (tree.names().size != n) delay(2000) }
    }
    if (args.getString("verify") == "job") {
      check(p.getBoolean("tree",false))
      val count = tree.names().size
      check(repo.notebooks.first().size == 2)
      repo.createNotebook("Background",NotebookMode.PAGED,PaperTemplate.GRID,0xff000000)
      val before = p.getLong("last",0)
      check(p.edit().putBoolean("auto",true).commit())
      SingleFileSync.schedule(c,false)
      withTimeout(150000) {
        while (p.getLong("last",0) <= before || SingleFileSync.status.value.busy) delay(1000)
      }
      waitForCount(count+2)
      val peer = FileNotebookRepository(File(c.cacheDir,"from-job"))
      FolderVault(tree,File(c.cacheDir,"job.mynote"),"job").sync(peer,null,null)
      check(peer.notebooks.first().any { it.title == "Background" })
      log("background job delivered")
      return@runBlocking
    }
    if (args.getString("verify") == "yes") {
      val names = tree.names()
      sync()
      check(tree.names()==names)
      check(repo.notebooks.first().size == 2)
      log("persisted tree, no duplicate writes")
      return@runBlocking
    }
    check(repo.notebooks.first().isEmpty() && tree.names().isEmpty())
    val note = repo.createNotebook("Drive 694",NotebookMode.PAGED,PaperTemplate.GRID,0xff000000)
    val page = repo.loadNotebookDocument(note.id)!!.pages.first()
    val layer = page.layers.first().id
    val batch = MutableStrokeInputBatch()
    batch.add(InputToolType.STYLUS, 12.25f, 53.75f, 0L)
    batch.add(InputToolType.STYLUS, 80.5f, 115.375f, 35L)
    val line = Stroke(brush = defaultPenBox().first().toBrush(), inputs = batch)
    val strokes = List(256) { TimedStroke(line, 1000L + it) }
    repo.checkpointInk(note.id,page.id,layer,strokes)
    val pdf = android.graphics.pdf.PdfDocument()
    try {
      val sheet = pdf.startPage(android.graphics.pdf.PdfDocument.PageInfo.Builder(210,297,1).create())
      sheet.canvas.drawText("MyNote",8f,30f,android.graphics.Paint())
      pdf.finishPage(sheet)
      repo.getPdfFile(note.id).outputStream().use { pdf.writeTo(it) }
    } finally { pdf.close() }
    val old = File(c.cacheDir,"old.mynote")
    val first = RandomAccessFile(old,"rw").use {
      VaultEngine(repo,VaultFile(it.channel)).also { engine -> engine.trackDelivery=true }.sync(null,true)
    }
    val resolver = c.contentResolver
    val doc = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI,ContentValues().apply {
      put(MediaStore.MediaColumns.DISPLAY_NAME,"test-"+UUID.randomUUID()+".mynote")
      put(MediaStore.MediaColumns.MIME_TYPE,"application/octet-stream")
    })!!
    try {
      resolver.openOutputStream(doc)!!.use { output -> old.inputStream().use { it.copyTo(output) } }
      check(p.edit().putString("uri",doc.toString()).putBoolean("auto",false).putBoolean("stream",true)
        .putString("anchor",vaultJson.encodeToString(VaultAnchor.serializer(),first.anchor)).commit())
      check(SingleFileSync.attachFolder(c,uri,true)) { SingleFileSync.status.value.message }
      check(resolver.openInputStream(doc)!!.use { it.readBytes() }.contentEquals(old.readBytes()))
      log("migration verified")
    } finally { resolver.delete(doc,null,null) }
    waitForCount(2)
    val peer = FileNotebookRepository(File(c.cacheDir,"second"))
    val second = FolderVault(tree,File(c.cacheDir,"peer.mynote"),"peer")
    val initial = second.sync(peer,null,null)
    val received = peer.loadLayerStrokes(note.id,page.id,layer)
    check(received.map(StrokeSerialization::serialize)==strokes.map(StrokeSerialization::serialize))
    check(peer.getPdfFile(note.id).readBytes().contentEquals(repo.getPdfFile(note.id).readBytes()))
    log("ink 256 and PDF exact")
    suspend fun edit(r: FileNotebookRepository,text: String) {
      r.savePageObjects(note.id,page.id,PageObjects(textBoxes=listOf(TextBoxItem(x=5f,y=6f,text=text))))
    }
    edit(peer,"peer")
    edit(repo,"tablet")
    val update = second.sync(peer,initial.receipt.anchor,initial.tag)
    check(update.receipt.sent in 1 until old.length())
    log("delta "+update.receipt.sent+" vs "+old.length())
    waitForCount(4)
    sync()
    waitForCount(6)
    check(repo.notebooks.first().map { repo.loadPageObjects(it.id,page.id).textBoxes.single().text }.toSet()==setOf("tablet","peer"))
    second.sync(peer,update.receipt.anchor,update.tag)
    check(peer.notebooks.first().size==2)
    log("same-page conflict kept both")
    Unit
  }
}
