package com.mynote.app

import com.mynote.app.data.*
import com.sun.net.httpserver.HttpServer
import java.io.*
import java.net.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import org.junit.*
import org.junit.Assert.*
import org.junit.rules.TemporaryFolder

class RemoteVaultTest {
  @get:Rule val temp = TemporaryFolder()
  private val shared by lazy { File(temp.root,"shared") }
  private val server by lazy { HostVault(shared) }
  private inner class Client(val id: String) {
    val repo = FileNotebookRepository(temp.newFolder(id))
    val cache = File(temp.root,"cache-$id")
    var anchor: VaultAnchor? = null
    var tag: String? = null
    suspend fun sync(store: VaultStore = server): Exchange {
      val result = RemoteVault(store,cache).exchange(repo,anchor,id,true,tag)
      tag = result.tag
      anchor = result.receipt.anchor
      return result
    }
    suspend fun put(doc: NotebookDocument, i: Int, text: String) {
      repo.savePageObjects(doc.meta.id,doc.pages[i].id,PageObjects(textBoxes = listOf(TextBoxItem(x=2f,y=8f,text=text))))
    }
    suspend fun read(doc: NotebookDocument, i: Int) =
      repo.loadPageObjects(doc.meta.id,doc.pages[i].id).textBoxes.single().text
  }
  private val a by lazy { Client("phone") }
  private val b by lazy { Client("tablet") }
  private suspend fun book(): NotebookDocument {
    val meta = a.repo.createNotebook("数学",NotebookMode.PAGED,PaperTemplate.GRID,0xff000000L)
    val d = requireNotNull(a.repo.loadNotebookDocument(meta.id))
    val doc = d.copy(pages = d.pages + PageMeta())
    a.repo.saveNotebookDocument(doc)
    return doc
  }

  @Test fun simultaneousWritersRetryAndConverge() = runBlocking {
    val doc = book()
    a.sync(); b.sync()
    val barrier = java.util.concurrent.CyclicBarrier(2)
    val race = object : VaultStore by server {
      val writes = java.util.concurrent.atomic.AtomicInteger()
      override fun replace(expected: String?, source: File): String {
        if (writes.incrementAndGet() <= 2) barrier.await(20,java.util.concurrent.TimeUnit.SECONDS)
        return server.replace(expected,source)
      }
    }
    a.put(doc,0,"phone"); b.put(doc,1,"tablet")
    awaitAll(async(Dispatchers.IO){ a.sync(race) },async(Dispatchers.IO){ b.sync(race) })
    assertEquals(3,race.writes.get())
    a.sync(); b.sync()
    assertEquals("phone",b.read(doc,0))
    assertEquals("tablet",a.read(doc,1))
    assertEquals(a.anchor,b.anchor)
  }

  @Test fun staleWriteIsNeverInstalledAfterThreeCollisions() = runBlocking {
    val doc = book()
    a.sync(); b.sync()
    a.put(doc,0,"remote"); a.sync()
    b.put(doc,1,"local")
    val original = shared.readBytes()
    val before = b.cache.readBytes()
    val reject = object : VaultStore by server {
      var n = 0
      override fun replace(expected: String?,source: File): String { n++; throw ChangedVault() }
    }
    assertTrue(runCatching { b.sync(reject) }.isFailure)
    assertEquals(3,reject.n)
    assertArrayEquals(original,shared.readBytes())
    assertArrayEquals(before,b.cache.readBytes())
    assertTrue(b.repo.loadPageObjects(doc.meta.id,doc.pages[0].id).textBoxes.isEmpty())
    assertEquals("local",b.read(doc,1))
    b.sync()
    assertEquals("remote",b.read(doc,0))
  }

  @Test fun simultaneousSamePageAndLostReplyKeepsLatestOnce() = runBlocking {
    val doc = book()
    a.sync(); b.sync()
    a.put(doc,0,"A")
    kotlinx.coroutines.delay(32)
    b.put(doc,0,"B"); a.sync()
    val lost = object : VaultStore by server {
      override fun replace(expected: String?,source: File): String {
        server.replace(expected,source)
        throw EOFException()
      }
    }
    assertTrue(runCatching { b.sync(lost) }.isFailure)
    assertEquals("B",b.read(doc,0))
    repeat(3) { b.sync(); a.sync() }
    for (client in listOf(a,b)) {
      val books = client.repo.notebooks.first()
      assertEquals(1,books.size)
      assertEquals(setOf("B"), books.map { client.read(client.repo.loadNotebookDocument(it.id)!!,0) }.toSet())
    }
  }

  @Test fun compactAfterEightRetainsHistoryAndCommonAncestor() = runBlocking {
    val doc = book()
    a.sync()
    repeat(7) { a.put(doc,0,"A$it"); a.sync() }
    b.sync()
    b.put(doc,1,"B")
    a.put(doc,0,"latest")
    assertTrue(a.sync().reclaimed > 0L)
    assertEquals(0,b.sync().receipt.conflicts)
    a.sync()
    assertEquals("latest",b.read(doc,0))
    assertEquals("B",a.read(doc,1))
    RandomAccessFile(shared,"r").use {
      val v = VaultFile(it.channel)
      var r = v.revision()
      assertTrue(r.head.generation.endsWith("~tablet"))
      repeat(7) { r = v.revision(r.head.previous); v.document(doc.meta.id,r.head.books.getValue(doc.meta.id)) }
      assertEquals(0L,r.head.previous)
    }
  }

  @Test fun longOfflineClientUsesVerifiedBaseAfterHistoryWasPruned() = runBlocking {
    val doc = book()
    a.sync(); b.sync()
    b.put(doc,1,"offline")
    repeat(15) { a.put(doc,0,"turn"+it); a.sync() }
    assertEquals(0,b.sync().receipt.conflicts)
    a.sync()
    assertEquals("turn14",b.read(doc,0))
    assertEquals("offline",a.read(doc,1))
    assertEquals(1,b.repo.notebooks.first().size)
  }

  @Test fun missingReplacedAndRolledBackRemoteFailClosed() = runBlocking {
    val doc = book()
    a.sync()
    val stale = shared.readBytes()
    a.put(doc,0,"safe"); a.sync()
    shared.writeBytes(stale)
    assertTrue(runCatching { a.sync() }.isFailure)
    assertArrayEquals(stale,shared.readBytes())
    shared.delete()
    assertTrue(runCatching { a.sync() }.isFailure)
    assertFalse(shared.exists())
    b.sync()
    assertTrue(runCatching { a.sync() }.isFailure)
    assertEquals("safe",a.read(doc,0))
  }

  @Test fun partialTransferDoesNotPublish() {
    val partial = temp.newFile()
    assertTrue(runCatching { partial.checkedDownload(ByteArrayInputStream(ByteArray(63)),64) }.isFailure)
    assertNull(server.head())
  }

  @Test fun rejectPlaintextAndInvalidInvitations() {
    assertTrue(runCatching { DavVault("http://example.org","a","b") }.isFailure)
    assertTrue(runCatching { DavVault("https://a:b@example.org","a","b") }.isFailure)
    assertTrue(runCatching { WifiPair.parse("MN69/8.8.8.8/"+"a".repeat(64)+"/"+randomSecret()) }.isFailure)
    val pair = WifiPair("192.168.1.2","a".repeat(64),randomSecret())
    assertEquals(pair,WifiPair.parse(pair.code()))
  }

  @Test fun webDavRoundTripWithRealHttpAndConditionalPut() = runBlocking {
    val http = HttpServer.create(InetSocketAddress("127.0.0.1",0),0)
    val files = mutableMapOf<String,ByteArray>()
    var unsafe = false
    http.createContext("/") { x ->
      x.use {
        val path = x.requestURI.path
        val data = files[path]
        val tag = data?.let { "\"" + digest(it).vaultHex() + "\"" }
        val match = x.requestHeaders.getFirst("If-Match")
        val fresh = x.requestHeaders.getFirst("If-None-Match")
        val payload = x.requestBody.readBytes()
        val code = when {
          x.requestHeaders.getFirst("Authorization") != "Basic dTpw" -> 401
          !unsafe && ((match != null && match != tag) || (fresh != null && tag != null)) -> 412
          x.requestMethod == "PUT" -> { files[path] = payload; 201 }
          x.requestMethod == "DELETE" -> { files.remove(path); 204 }
          data == null -> 404
          else -> { x.responseHeaders.add("ETag",tag); 200 }
        }
        if (code == 200 && x.requestMethod == "GET") {
          x.sendResponseHeaders(code,data!!.size.toLong())
          x.responseBody.write(data)
        } else x.sendResponseHeaders(code,-1)
      }
    }
    http.start()
    try {
      val dav = DavVault("https://example.org/notes","u","p",connect = {
        URL("http://127.0.0.1:"+http.address.port+it.path).openConnection() as HttpURLConnection
      })
      dav.diagnose()
      assertTrue(files.isEmpty())
      val doc = book()
      a.put(doc,0,"phone"); a.sync(dav); b.sync(dav)
      assertEquals("phone",b.read(doc,0))
      val old = dav.head()
      b.put(doc,1,"tablet"); b.sync(dav)
      assertTrue(runCatching { dav.replace(old,a.cache) }.exceptionOrNull() is ChangedVault)
      a.sync(dav)
      assertEquals("tablet",a.read(doc,1))
      unsafe = true
      val original = files.values.single()
      assertTrue(runCatching { dav.diagnose() }.isFailure)
      assertArrayEquals(original,files.values.single())
    } finally { http.stop(0) }
  }
}
