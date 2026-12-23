package com.mynote.app

import android.content.Context
import android.content.ContentValues
import android.provider.MediaStore
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.mynote.app.data.*
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class VaultProviderTest {
  @Test fun legacySearchKeysMoveOutOfSettings()=runBlocking {
    val context=ApplicationProvider.getApplicationContext<Context>()
    val root=File(context.cacheDir,UUID.randomUUID().toString()).apply {mkdirs()}
    val key=UUID.randomUUID().toString()
    try {
      File(root,"settings.json").writeText("""{"mediaSearchGiphyKey":"$key"}""")
      repeat(2) { assertEquals(key,FileNotebookRepository(root).loadSettings().mediaSearchGiphyKey) }
      assertTrue(File(root,"media-keys.bin").isFile)
      assertTrue(root.walkTopDown().filter {it.isFile}.none {it.readText().contains(key)})
    } finally { root.deleteRecursively() }
  }

  @Test fun mirrorHandshakeOnLoopback() {
    val loopback=java.net.InetAddress.getLoopbackAddress()
    MirrorTls.factory().createServerSocket(0,1,loopback).use { server ->
      server.soTimeout=10000
      val store=java.security.KeyStore.getInstance("AndroidKeyStore").apply {load(null)}
      val trust=java.security.KeyStore.getInstance("BKS").apply {
        load(null)
        setCertificateEntry("mirror",store.getCertificate("mynote_mirror_tls_v76"))
      }
      val tm=javax.net.ssl.TrustManagerFactory.getInstance(javax.net.ssl.TrustManagerFactory.getDefaultAlgorithm())
      tm.init(trust)
      val ctx=javax.net.ssl.SSLContext.getInstance("TLS").apply {init(null,tm.trustManagers,null)}
      val result=java.util.concurrent.FutureTask<Int> {
        server.accept().use { socket -> socket.soTimeout=10000; socket.getInputStream().read() }
      }
      Thread(result).start()
      ctx.socketFactory.createSocket(loopback,server.localPort).use {
        it.soTimeout=10000
        it.getOutputStream().write(42)
        assertEquals(42,result.get(12,java.util.concurrent.TimeUnit.SECONDS).toInt())
      }
      assertEquals(64,MirrorTls.fingerprint.replace(" ","").length)
    }
  }

  @Test fun memoDraftSurvivesReopeningAndExplicitDiscard() {
    val context=ApplicationProvider.getApplicationContext<Context>()
    val key="test-"+UUID.randomUUID()
    val lines=listOf(0xFF00FF00L to listOf(androidx.compose.ui.geometry.Offset(12.25f,18f),
      androidx.compose.ui.geometry.Offset(15f,41.75f)))
    fun open()=com.mynote.app.ui.overlay.MemoDraft(context,key)
    try {
      open().store(lines).getOrThrow()
      val second=open()
      assertEquals(lines,second.recover())
      second.clear()
      assertTrue(open().recover().isEmpty())
    } finally {File(context.noBackupFilesDir,"drafts/$key").deleteRecursively()}
  }

  @Test fun repeatedVoiceWithDifferentTransferTimesHasOneClipAndOneText()=runBlocking {
    val context=ApplicationProvider.getApplicationContext<Context>()
    val root=File(context.cacheDir,"watch-"+UUID.randomUUID())
    try {
      val repo=FileNotebookRepository(File(root,"repo"))
      root.mkdirs()
      val audio=File(root,"source.m4a").apply {writeBytes(ByteArray(1000){it.toByte()})}
      suspend fun receive(time:Long)=WearVoiceSyncManager.ingestWearMemoIntoNotebook(context,repo,
        WearVoiceSyncManager.WearMemoPayload(time,"test","文字",audio)).getOrThrow()
      val first=receive(1000L)
      assertEquals(first,receive(90000L))
      val doc=requireNotNull(repo.loadNotebookDocument(first))
      assertEquals(1,doc.audioClips.size)
      assertEquals(1,repo.loadPageObjects(first,doc.pages.first().id).textBoxes.size)
      assertArrayEquals(audio.readBytes(),repo.getAudioFile(first,doc.audioClips.single().fileName).readBytes())
    } finally {root.deleteRecursively()}
  }

  @Test fun repeatedApkgExportKeepsIdentityAndScheduling() = runBlocking {
    val context=ApplicationProvider.getApplicationContext<Context>()
    suspend fun read(front:String,copy:Boolean=false):Map<String,Pair<String,Int>> {
      val out=java.io.ByteArrayOutputStream()
      val specs=listOf(AnkiApkgExporter.AnkiCardSpec(front,"answer",sourceId="page/one",reps=4),
        AnkiApkgExporter.AnkiCardSpec("unchanged","back",sourceId="page/two",reps=11))
      assertEquals(2,AnkiApkgExporter.exportNotebookToAnkiApkg(context,"講義",specs,out,"book",copy))
      File(context.cacheDir,"sample_"+(if(copy)"copy" else front)+".apkg").writeBytes(out.toByteArray())
      val file=File.createTempFile("deck",".anki2",context.cacheDir)
      try {
        java.util.zip.ZipInputStream(out.toByteArray().inputStream()).use { zip ->
          assertEquals("collection.anki2",zip.nextEntry.name)
          file.outputStream().use {zip.copyTo(it)}
        }
        return android.database.sqlite.SQLiteDatabase.openDatabase(file.path,null,android.database.sqlite.SQLiteDatabase.OPEN_READONLY).use { db ->
          db.rawQuery("select n.guid,n.sfld,c.reps from notes n join cards c on c.nid=n.id",null).use { c ->
            buildMap {while(c.moveToNext()) put(c.getString(0),c.getString(1) to c.getInt(2))}
          }
        }
      } finally { file.delete() }
    }
    val before=read("before")
    kotlinx.coroutines.delay(1100) // Anki note modification timestamps use whole seconds.
    val after=read("after")
    assertEquals(2,before.size)
    assertEquals(before.keys,after.keys)
    assertEquals(1,before.count { after[it.key]!=it.value })
    assertTrue(after.containsValue("unchanged" to 11))
    assertTrue(after.keys.intersect(read("after",true).keys).isEmpty())
  }

  @Test fun officeStreaming() = runBlocking {
    for(slides in listOf(true,false)) {
      val out=java.io.ByteArrayOutputStream()
      var last:android.graphics.Bitmap?=null
      var count=0
      val render:suspend (Int)->android.graphics.Bitmap = { i ->
        assertEquals(count++,i)
        assertTrue(last?.isRecycled != false)
        android.graphics.Bitmap.createBitmap(40,60,android.graphics.Bitmap.Config.ARGB_8888).also{last=it}
      }
      val texts=List(200){"p$it"}
      if(slides) OfficeAndEpubConverter.exportNotebookToPptx("test",texts,emptyList(),out,render)
      else OfficeAndEpubConverter.exportNotebookToDocx("test",texts,emptyList(),out,render)
      assertEquals(200,count)
      assertTrue(last!!.isRecycled)
      java.util.zip.ZipInputStream(out.toByteArray().inputStream()).use { zip ->
        assertEquals(200,generateSequence { zip.nextEntry }.count { it.name.contains("/media/") })
      }
    }
  }

  @Test fun offlineAfterVerifiedCleanupOnAndroid() = runBlocking {
    if (android.os.Build.VERSION.SDK_INT < 29) return@runBlocking
    val context = ApplicationProvider.getApplicationContext<Context>()
    val root = File(context.cacheDir,UUID.randomUUID().toString()).apply { mkdirs() }
    val resolver = context.contentResolver
    // Retain only URIs created by this test. Never query or clear the user's Downloads.
    val entries = mutableMapOf<String,android.net.Uri>()
    val storage = object : StorageTree {
      override fun names() = entries.keys.toSet()
      override fun size(name: String) = resolver.openFileDescriptor(entries.getValue(name),"r")!!.use { it.statSize }
      override fun read(name: String) = requireNotNull(resolver.openInputStream(entries.getValue(name)))
      override fun create(name: String,write: (java.io.OutputStream)->Unit) {
        check(name !in entries)
        val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI,ContentValues().apply {
          put(MediaStore.MediaColumns.DISPLAY_NAME,"lab-"+root.name+"-"+name)
          put(MediaStore.MediaColumns.MIME_TYPE,"application/octet-stream")
        })!!
        entries[name]=uri
        resolver.openOutputStream(uri,"w")!!.use(write)
      }
      override fun removeOriginal(name: String) {
        check(resolver.delete(entries.getValue(name),null,null)==1)
        entries.remove(name)
      }
    }
    try { maintenanceLab(root,storage) { android.util.Log.i("Folder695",it) } }
    finally {
      entries.values.forEach { resolver.delete(it,null,null) }
      root.deleteRecursively()
    }
  }

  @Test fun mediaStoreAppendReopenAndConflict() = runBlocking {
    if (android.os.Build.VERSION.SDK_INT < 29) return@runBlocking
    val context = ApplicationProvider.getApplicationContext<Context>()
    val root = File(context.cacheDir,UUID.randomUUID().toString())
    val resolver = context.contentResolver
    val uri = requireNotNull(resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI,ContentValues().apply {
      put(MediaStore.MediaColumns.DISPLAY_NAME, "test-" + root.name + ".mynote")
      put(MediaStore.MediaColumns.MIME_TYPE,"application/octet-stream")
    }))
    try {
      val a = FileNotebookRepository(File(root,"A"))
      val b = FileNotebookRepository(File(root,"B"))
      val book = a.createNotebook("test",NotebookMode.PAGED,PaperTemplate.GRID,0xff000000L)
      val page = book.pageIds.first()
      val initial = withVaultUri(context,uri,true) { VaultEngine(a,it).sync(null,true,File(root,"localA")) }
      withVaultUri(context,uri,false) { assertEquals(initial.anchor,it.revision().anchor()) }
      val second = withVaultUri(context,uri,true) { VaultEngine(b,it).sync(null) }
      assertEquals(0L,second.sent)
      val before = resolver.openInputStream(uri)!!.use { it.readBytes() }
      a.savePageObjects(book.id,page,PageObjects(textBoxes = listOf(TextBoxItem(x=2f,y=3f,text="A"))))
      b.savePageObjects(book.id,page,PageObjects(textBoxes = listOf(TextBoxItem(x=2f,y=3f,text="B"))))
      withVaultUri(context,uri,true) { VaultEngine(a,it).sync(initial.anchor) }
      val result = withVaultUri(context,uri,true) { VaultEngine(b,it).sync(second.anchor,backup = File(root,"localB")) }
      assertEquals(1,result.conflicts)
      assertEquals(1,b.notebooks.first().size)
      assertArrayEquals(before,resolver.openInputStream(uri)!!.use { it.readBytes().copyOf(before.size) })
      withVaultUri(context,uri,false) { assertEquals(result.anchor,it.revision().anchor()) }
    } finally {
      resolver.delete(uri,null,null)
      root.deleteRecursively()
    }
  }
}
