package com.mynote.app.data

import android.graphics.Bitmap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.delay
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.net.Inet4Address
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.net.URLDecoder
import java.security.SecureRandom
import java.util.Locale

/**
 * C-26 + G-38 + G-44: Embedded Lightweight HTTP Mirror, Collaborative Whiteboard & Cross-Platform Companion Server.
 * Zero external dependencies — built purely on `java.net.ServerSocket`.
 */
object LocalHttpMirrorServer {

  data class HttpRequestParsed(
    val method: String,
    val path: String,
    val queryParams: Map<String, String>,
    val headers: Map<String, String> = emptyMap(),
    val remote:String="",
  )

  private val secureRandom = SecureRandom()
  private var serverSocket: ServerSocket? = null
  private var acceptJob: Job? = null
  private val serverScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

  private val active = kotlinx.coroutines.flow.MutableStateFlow(false)
  val running: kotlinx.coroutines.flow.StateFlow<Boolean> get() = active
  val isRunning: Boolean get() = active.value

  @Volatile
  var boundPort: Int = 8765
    private set

  @Volatile
  var sessionToken: String = generateSessionToken()
    private set

  private fun generateSessionToken()=MirrorAccess.randomToken()
  private val sockets=java.util.concurrent.ConcurrentHashMap.newKeySet<Socket>()
  private val mutation=kotlinx.coroutines.sync.Mutex()
  private val permits=java.util.concurrent.Semaphore(6)

  @Volatile
  private var boundRepository: NotebookRepository? = null

  @Volatile
  private var onIncomingCollabOp: (suspend (notebookId: String, op: CollabOp) -> Boolean)? = null

  fun setIncomingCollabOpListener(listener: (suspend (notebookId: String, op: CollabOp) -> Boolean)?) {
    onIncomingCollabOp = listener
  }

  /**
   * Pure-Kotlin HTTP request-line + query parser (testable on plain JVM).
   */
  fun parseRequestLine(requestLine: String): HttpRequestParsed {
    val parts = requestLine.trim().split(' ')
    val method = parts.getOrNull(0)?.uppercase(Locale.US) ?: "GET"
    val fullTarget = parts.getOrNull(1) ?: "/"
    val qIdx = fullTarget.indexOf('?')
    val path = if (qIdx >= 0) fullTarget.substring(0, qIdx) else fullTarget
    val query = if (qIdx >= 0) parseQueryString(fullTarget.substring(qIdx + 1)) else emptyMap()
    return HttpRequestParsed(method, path, query)
  }

  fun parseQueryString(rawQuery: String): Map<String, String> {
    if (rawQuery.isBlank()) return emptyMap()
    val map = LinkedHashMap<String, String>()
    rawQuery.split('&').forEach { pair ->
      if (pair.isBlank()) return@forEach
      val eq = pair.indexOf('=')
      val k = if (eq >= 0) urlDecode(pair.substring(0, eq)) else urlDecode(pair)
      val v = if (eq >= 0) urlDecode(pair.substring(eq + 1)) else ""
      map[k] = v
    }
    return map
  }

  private fun urlDecode(s: String): String =
    runCatching { URLDecoder.decode(s, "UTF-8") }.getOrElse { s }

  fun buildHttpHeader(status: Int, statusText: String, contentType: String, contentLength: Int): String =
    "HTTP/1.1 $status $statusText\r\n" +
      "Content-Type: $contentType\r\n" +
      "Content-Length: $contentLength\r\n" +
      "Cache-Control: no-store\r\nReferrer-Policy: no-referrer\r\nX-Content-Type-Options: nosniff\r\n"+
      "X-Frame-Options: DENY\r\nContent-Security-Policy: default-src 'self'; script-src 'self' 'unsafe-inline'; style-src 'unsafe-inline'; base-uri 'none'; frame-ancestors 'none'\r\n"+
      "Connection: close\r\n\r\n"

  fun getAuthenticatedMirrorUrl() = getMirrorUrl()+"/"
  fun getAuthenticatedCompanionUrl() = getMirrorUrl()+"/companion"

  fun isAuthorized(req:HttpRequestParsed):Boolean {
    val header=req.headers["x-mynote-token"]
    if(header!=null && java.security.MessageDigest.isEqual(header.toByteArray(),sessionToken.toByteArray())) return true
    val client=MirrorAccess.client(req) ?: return false
    val token=client.invitation ?: return true
    val (book,cfg)=CollabRoomHub.resolveShareToken(token) ?: return false
    if(req.path=="/share" && req.method=="GET") return true
    if(req.queryParams["notebookId"]!=book) return false
    return when(req.path){
      "/api/page.png","/api/page.json" -> req.method=="GET"
      "/api/collab/ops" -> req.method=="GET" || (req.method=="POST" && (cfg.allowGuestEdit||cfg.commentOnly))
      else -> false
    }
  }

  fun detectLocalLanIpAddress(): String = runCatching {
    val ifaces = NetworkInterface.getNetworkInterfaces()
    while (ifaces.hasMoreElements()) {
      val iface = ifaces.nextElement()
      if (!iface.isUp || iface.isLoopback) continue
      val addrs = iface.inetAddresses
      while (addrs.hasMoreElements()) {
        val addr = addrs.nextElement()
        if (addr is Inet4Address && !addr.isLoopbackAddress && addr.isSiteLocalAddress) {
          return@runCatching addr.hostAddress ?: "127.0.0.1"
        }
      }
    }
    "127.0.0.1"
  }.getOrElse { "127.0.0.1" }

  private var host="127.0.0.1"
  fun getMirrorUrl() = "https://$host:$boundPort"
  @Synchronized fun start(repository:NotebookRepository,preferredPort:Int=8765,only:String?=null):String {
    if(isRunning) return getMirrorUrl()
    stop()
    host=detectLocalLanIpAddress()
    val factory=runCatching { MirrorTls.factory() }.getOrNull() ?: return ""
    val listener=(preferredPort..preferredPort+10).firstNotNullOfOrNull { port ->
      runCatching { factory.createServerSocket(port,6,java.net.InetAddress.getByName(host)) as javax.net.ssl.SSLServerSocket }.getOrNull()
    } ?: return ""
    listener.enabledProtocols=listener.supportedProtocols.filter { it=="TLSv1.2" || it=="TLSv1.3" }.toTypedArray()
    boundRepository=repository
    boundPort=listener.localPort
    serverSocket=listener
    sessionToken=generateSessionToken()
    MirrorAccess.reset(only)
    active.value=true
    acceptJob=serverScope.launch {
      launch { delay(1800000); synchronized(LocalHttpMirrorServer) { if(serverSocket===listener) stop() } }
      while(isActive && serverSocket===listener){
        val socket=runCatching { listener.accept() }.getOrNull() ?: break
        if(!socket.inetAddress.isSiteLocalAddress || !permits.tryAcquire()){socket.close();continue}
        sockets.add(socket)
        launch {
          try {
            socket.use {
              it.soTimeout=10000
              val (req,body)=readHttpRequest(it.getInputStream().buffered()) ?: return@use
              if(serverSocket===listener && isActive)
                dispatchRequest(req.copy(remote=it.inetAddress.hostAddress.orEmpty()),body,it.getOutputStream())
            }
          } catch(_:Exception) { runCatching { socket.close() } }
          finally {sockets.remove(socket); permits.release()}
        }
      }
    }
    return getMirrorUrl()
  }

  internal suspend fun shareableBooks():List<NotebookMeta> {
    val source=boundRepository ?: return emptyList()
    val parents=source.folders.first().associateBy { it.id }
    return source.listNotebooks().filter { it.canPreview(parents) }
  }

  @Synchronized fun stop() {
    active.value=false
    runCatching {serverSocket?.close()}
    serverSocket=null
    acceptJob?.cancel()
    acceptJob=null
    sockets.forEach { runCatching {it.close()} }
    boundRepository=null
    onIncomingCollabOp=null
    MirrorAccess.clients.value=emptyMap()
    MirrorAccess.selected=emptySet()
    MirrorAccess.ownerCanEdit=false
    MirrorAccess.ends=0
    sessionToken=generateSessionToken()
    CollabRoomHub.clear()
  }

  private fun readHttpRequest(inp: InputStream): Pair<HttpRequestParsed, ByteArray>? {
    val headerBuf = ByteArrayOutputStream()
    var matched = 0
    while (true) {
      val b = inp.read()
      if (b < 0) break
      headerBuf.write(b)
      val c = b.toChar()
      matched = when {
        (matched == 0 || matched == 2) && c == '\r' -> matched + 1
        (matched == 1 || matched == 3) && c == '\n' -> matched + 1
        else -> 0
      }
      if (matched == 4 || headerBuf.size() > 32768) break
    }
    if(matched!=4 || headerBuf.size()>32768) return null
    val rawHeader = headerBuf.toString("UTF-8")
    val lines = rawHeader.split("\r\n")
    val firstLine = lines.firstOrNull()?.takeIf { it.isNotBlank() } ?: return null
    val parsed = parseRequestLine(firstLine)
    var contentLen = 0
    val headersMap = LinkedHashMap<String, String>()
    lines.drop(1).forEach { ln ->
      val colon = ln.indexOf(':')
      if (colon > 0) {
        val hName = ln.substring(0, colon).trim().lowercase(Locale.US)
        val hVal = ln.substring(colon + 1).trim()
        if(hName=="transfer-encoding" || hName=="content-length" && hName in headersMap) return null
        headersMap[hName] = hVal
        if (hName == "content-length") {
          contentLen = hVal.toIntOrNull()?.takeIf { it in 0..512*1024 } ?: return null
        }
      }
    }
    val body = if (contentLen > 0) {
      val buf = ByteArray(contentLen)
      var readTotal = 0
      while (readTotal < contentLen) {
        val r = inp.read(buf, readTotal, contentLen - readTotal)
        if (r <= 0) break
        readTotal += r
      }
      if (readTotal == contentLen) buf else return null
    } else ByteArray(0)
    return parsed.copy(headers = headersMap) to body
  }

  private suspend fun dispatchRequest(req:HttpRequestParsed,body:ByteArray,out:OutputStream) {
    fun deny(code:Int=403)=writeResponse(out,code,"Denied","application/json","""{"ok":false}""".toByteArray())
    if(req.headers["host"]!="$host:$boundPort" || req.method !in setOf("GET","POST")) return deny()
    val login=req.path=="/api/login"
    if(!MirrorAccess.allow(req.remote,login)) return deny(429)
    if(req.method=="POST") {
      if(req.headers["origin"]!=getMirrorUrl() || req.headers["content-type"]?.substringBefore(';')!="application/json") return deny()
      if(login) {
        val input=runCatching { JSONObject(body.toString(Charsets.UTF_8)) }.getOrNull() ?: return deny(400)
        val invite=input.optString("invite").takeIf { it.isNotBlank() }
        val token=MirrorAccess.issue(req.remote,invite,input.optString("pin")) ?: return deny()
        val response=buildHttpHeader(200,"OK","application/json",2)
          .replaceFirst("\r\n","\r\nSet-Cookie: mn76=$token; Path=/; Max-Age=1800; Secure; HttpOnly; SameSite=Strict\r\n")
        out.write((response+"{}").toByteArray())
        return
      }
      if(req.path!="/api/collab/ops") return deny()
    }
    if(req.path=="/join" || !isAuthorized(req)) {
      if(req.path !in setOf("/","/mirror","/share","/companion","/join")) return deny(401)
      val gate="""<!doctype html><meta charset=utf-8><title>MyNote</title>
        <main style="font:18px system-ui;max-width:28em;margin:10vh auto"><h1>MyNote</h1>
        <p id=tip>タブレットの接続コードを入力してください</p>
        <form id=login><input type=password id=code autocomplete=off maxlength=256><button>接続</button></form>
        <script>


        const invite=location.hash.slice(1); history.replaceState(null,'',location.pathname);
        const login=document.getElementById('login'),code=document.getElementById('code'),tip=document.getElementById('tip');
        const guest=location.pathname==='/join'||location.pathname==='/share';
        if(guest)tip.textContent=invite?'共有パスワードがない場合は空欄で接続':'共有リンクをもう一度開いてください';
        login.onsubmit=async e=>{e.preventDefault();if(guest&&!invite)return;
          const res=await fetch('/api/login',{method:'POST',headers:{'Content-Type':'application/json'},body:JSON.stringify({invite,pin:code.value})});
          code.value='';
          if(!res.ok){tip.textContent='接続できません。コードと期限を確認し、30秒後に再試行してください';return}
          if(guest){location.replace('/share');return}
          login.hidden=true;tip.textContent='端末で接続を許可してください';
          for(let i=0;i<60;i++){await new Promise(r=>setTimeout(r,1500));if((await fetch('/api/status')).ok){location.reload();return}}
          location.reload()
        }
        </script></main>"""
      return writeResponse(out,200,"OK","text/html; charset=utf-8",gate.toByteArray())
    }
    val repo=boundRepository ?: return deny()
    val selected=MirrorAccess.selected
    val guest=MirrorAccess.client(req)?.invitation
    val shared=guest?.let {CollabRoomHub.resolveShareToken(it)}
    if(guest!=null && shared==null) return deny()
    val parents=repo.folders.first().associateBy {it.id}
    val nbs=repo.listNotebooks().filter { it.canPreview(parents) &&
      (if(shared!=null) it.id==shared.first else selected==null || it.id in selected) }
    if(req.path in setOf("/api/page.png","/api/page.json","/api/notebook.pdf","/api/collab/ops") &&
      nbs.none { it.id==req.queryParams["notebookId"] }) return deny()
    when {
      req.path == "/" || req.path == "/mirror" -> {
        val html = buildMirrorHtml(req.queryParams["notebookId"], req.queryParams["page"]?.toIntOrNull() ?: 0)
        writeResponse(out, 200, "OK", "text/html; charset=utf-8", html.toByteArray(Charsets.UTF_8))
      }
      req.path == "/companion" -> {
        val html = buildCompanionHtml()
        writeResponse(out, 200, "OK", "text/html; charset=utf-8", html.toByteArray(Charsets.UTF_8))
      }
      req.path=="/share" && shared!=null && nbs.isNotEmpty() -> {
        val html=buildShareRoomHtml(shared.first,shared.second)
        writeResponse(out,200,"OK","text/html; charset=utf-8",html.toByteArray())
      }
      req.path == "/api/status" -> {
        val json = """{"ok":true,"version":"${com.mynote.app.BuildConfig.VERSION_NAME}","url":"${getMirrorUrl()}"}"""
        writeResponse(out, 200, "OK", "application/json; charset=utf-8", json.toByteArray(Charsets.UTF_8))
      }
      req.path == "/api/notebooks" -> {
        val arr = JSONArray()
        run {

          nbs.forEach { nb ->
            arr.put(JSONObject().apply {
              put("id", nb.id); put("title", nb.title); put("pageCount", nb.pageIds.size); put("updatedAtMs", nb.updatedAtMs)
            })
          }
        }
        writeResponse(out, 200, "OK", "application/json; charset=utf-8", arr.toString().toByteArray(Charsets.UTF_8))
      }
      req.path == "/api/search" -> {
        val q = req.queryParams["q"].orEmpty().trim()
        val arr = JSONArray()
        run {

          nbs.filter {
            q.isEmpty() || it.title.contains(q, ignoreCase = true) || it.tags.any { t -> t.contains(q, ignoreCase = true) }
          }.forEach { nb ->
            arr.put(JSONObject().apply {
              put("id", nb.id); put("title", nb.title); put("pageCount", nb.pageIds.size)
            })
          }
        }
        writeResponse(out, 200, "OK", "application/json; charset=utf-8", arr.toString().toByteArray(Charsets.UTF_8))
      }
      req.path == "/api/page.json" -> {
        val id = req.queryParams.getValue("notebookId")
        val doc = repo.loadDocument(id) ?: return deny(404)
        val index = req.queryParams["page"]?.toIntOrNull() ?: return deny(400)
        val page = doc.pages.getOrNull(index) ?: return deny(404)
        val data = JSONObject().apply {
          put("id",page.id)
          put("width",page.totalWidthDp.toDouble())
          put("height",page.totalHeightDp.toDouble())
          put("count",doc.pages.size)
          put("edit",shared?.second?.allowGuestEdit ?: MirrorAccess.ownerCanEdit)
          put("comment",shared?.second?.commentOnly == true)
          put("threads",JSONArray().apply {
            repo.loadPageObjects(id,page.id).comments.forEach { thread ->
              put(JSONObject().apply {
                put("id",thread.id)
                put("text",thread.body)
                put("done",thread.isResolved)
                put("replies",JSONArray(thread.replies.map { it.text }))
              })
            }
          })
        }
        writeResponse(out,200,"OK","application/json; charset=utf-8",data.toString().toByteArray())
      }
      req.path == "/api/page.png" -> {

        val nbId = req.queryParams["notebookId"] ?: nbs.firstOrNull()?.id
        val pageIdx = req.queryParams["page"]?.toIntOrNull() ?: 0
        val pngBytes = run {
          val doc = nbId?.let { repo.loadDocument(it) }
          val page = doc?.pages?.getOrNull(pageIdx)
          if (doc == null || page == null || req.queryParams["id"]?.let { it != page.id } == true) return@run null
          val bmp = PdfHelper.renderPageToBitmap(repo, doc.meta.id, doc.meta, page, scalePxPerDp = 1.4f)
          try {
            ByteArrayOutputStream().apply { bmp.compress(Bitmap.CompressFormat.PNG, 90, this) }.toByteArray()
          } finally {
            bmp.recycle()
          }
        }
        if (pngBytes != null) {
          writeResponse(out, 200, "OK", "image/png", pngBytes)
        } else {
          writeResponse(out, 404, "Not Found", "text/plain; charset=utf-8", ByteArray(0))
        }
      }
      req.path == "/api/notebook.pdf" -> {

        val nbId = req.queryParams["notebookId"] ?: nbs.firstOrNull()?.id
        val pdfBytes = run {
          val doc = nbId?.let { repo.loadDocument(it) } ?: return@run null
          val baos = ByteArrayOutputStream()
          PdfHelper.exportNotebookToPdf(repo, doc, baos)
          baos.toByteArray()
        }
        if (pdfBytes != null) {
          writeResponse(out, 200, "OK", "application/pdf", pdfBytes)
        } else {
          writeResponse(out, 404, "Not Found", "text/plain; charset=utf-8", ByteArray(0))
        }
      }
      req.path == "/api/collab/ops" -> {
        val nbId = req.queryParams["notebookId"].orEmpty()
        if (req.method == "POST") {
          val doc=repo.loadDocument(nbId) ?: return deny()
          val op=runCatching {
            val raw=CollabRoomHub.decodeOpJson(body.toString(Charsets.UTF_8))
            raw.checkedFor(doc.pages[raw.pageIndex])
          }.getOrNull() ?: return deny(400)
          if(shared==null && !MirrorAccess.ownerCanEdit) return deny()
          if(shared!=null && !shared.second.allowGuestEdit && op.kind !in setOf(CollabOpKind.ADD_COMMENT,CollabOpKind.REPLY_COMMENT)) return deny()
          val ok=mutation.withLock {
            if(CollabRoomHub.getOpsSince(nbId,0).any { it.id==op.id }) return@withLock true
            if(!isAuthorized(req) || (onIncomingCollabOp?.invoke(nbId,op) ?: (repo as? FileNotebookRepository)?.appendShared(nbId,op))!=true) return@withLock false
            CollabRoomHub.appendOp(nbId,op)
            true
          }
          if(!ok) return deny(409)
          writeResponse(out,200,"OK","application/json","""{"ok":true}""".toByteArray())
        } else {
          val since = req.queryParams["since"]?.toLongOrNull() ?: 0L
          val opsJson = CollabRoomHub.encodeOpsJson(CollabRoomHub.getOpsSince(nbId, since))
          writeResponse(out, 200, "OK", "application/json; charset=utf-8", opsJson.toByteArray(Charsets.UTF_8))
        }
      }
      else -> writeResponse(out, 404, "Not Found", "text/plain; charset=utf-8", "Not Found".toByteArray(Charsets.UTF_8))
    }
  }

  private fun writeResponse(out: OutputStream, status: Int, statusText: String, contentType: String, body: ByteArray) {
    out.write(buildHttpHeader(status, statusText, contentType, body.size).toByteArray(Charsets.UTF_8))
    out.write(body)
    out.flush()
  }

  private fun buildMirrorHtml(nbIdParam: String?, initialPage: Int): String = """
    <!DOCTYPE html><html lang="ja"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
    <title>MyNote Live Browser Mirror</title>
    <style>body{margin:0;font-family:sans-serif;background:#fff;color:#000;text-align:center}header{padding:10px;border-bottom:2px solid #000;display:flex;gap:8px;justify-content:center;align-items:center;flex-wrap:wrap}img{max-width:98vw;max-height:84vh;border:1px solid #000;margin-top:8px}a,button,select{padding:6px 12px;border:1.5px solid #000;background:#fff;color:#000;text-decoration:none;font-weight:bold;border-radius:6px;cursor:pointer}</style>
    </head><body>
    <header><strong>MyNote ライブミラー</strong><select id="nb"></select><button onclick="p=Math.max(0,p-1);loadImg()">◀ 前</button><span id="lbl">P.1</span><button onclick="p++;loadImg()">次 ▶</button><a id="pdf" href="#">PDF取得</a><a id="compLink" href="/companion">PC/Webコンパニオンを開く</a></header>
    <img id="img" alt="Live Page" />
    <script>


      let listSize={},p=Math.max(0,$initialPage), nbId=new URLSearchParams(location.search).get("notebookId");
      async function init(){
        const list=await (await fetch('/api/notebooks')).json();
        const sel=document.getElementById('nb');
        list.forEach(x=>{listSize[x.id]=x.pageCount;const o=document.createElement('option');o.value=x.id;o.textContent=x.title;sel.appendChild(o);});
        if(!list.length){document.getElementById('lbl').textContent='表示できるノートがありません';return}
        if(!list.some(x=>x.id===nbId))nbId=list[0].id;
        if(nbId) sel.value=nbId;
        sel.onchange=()=>{nbId=sel.value;p=0;loadImg();};
        loadImg(); setInterval(loadImg, 2500);
      }
      function loadImg(){
        if(!nbId) return;
        p=Math.min(p,Math.max(0,listSize[nbId]-1));
        document.getElementById('lbl').textContent='P.'+(p+1);
        document.getElementById('img').src='/api/page.png?notebookId='+encodeURIComponent(nbId)+'&page='+p+'&t='+Date.now();
        document.getElementById('pdf').href='/api/notebook.pdf?notebookId='+encodeURIComponent(nbId);
      }
      init();
    </script></body></html>
  """.trimIndent()

  private fun buildCompanionHtml(): String = """
    <!DOCTYPE html><html lang="ja"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
    <title>MyNote Web / PC Companion</title>
    <style>body{margin:0;font-family:system-ui,sans-serif;display:flex;flex-direction:column;height:100vh}header{padding:10px 14px;background:#0f766e;color:#fff;display:flex;gap:10px;align-items:center}main{display:flex;flex:1;min-height:0}aside{width:260px;border-right:1px solid #cbd5e1;overflow:auto;padding:10px}.nb{padding:8px;border:1px solid #cbd5e1;border-radius:8px;margin-bottom:6px;cursor:pointer}.nb.sel{background:#ccfbf1;border-color:#0f766e}.stage{flex:1;padding:12px;overflow:auto;text-align:center}.wrap{position:relative;display:inline-block}img{max-height:76vh;border:1px solid #94a3b8}canvas{position:absolute;left:0;top:0;width:100%;height:100%;touch-action:none}</style>
    </head><body>
    <header><strong>MyNote Web Companion</strong><input id="q" placeholder="検索..." oninput="search()"><span id="msg">接続済み</span></header>
    <main><aside id="list"></aside><div class="stage"><div style="margin-bottom:8px"><button onclick="p=Math.max(0,p-1);draw()">◀</button> <span id="pi">P.1</span> <button id="next" onclick="p++;draw()">▶</button> <button id="guestComment" hidden onclick="comment()">💬 コメント</button> <button onclick="window.open('/api/notebook.pdf?notebookId='+encodeURIComponent(nb))">PDF保存</button></div><div class="wrap"><img id="im"><canvas id="cv"></canvas></div></div></main>
    <script>


      let nb=null,p=0,all=[];
      async function load(){all=await (await fetch('/api/notebooks')).json();render(all);if(all[0]){nb=all[0].id;draw();}else{msg.textContent="表示できるノートがありません";}}
      async function search(){const q=document.getElementById('q').value;const r=await (await fetch('/api/search?q='+encodeURIComponent(q))).json();render(r);}
      function render(l){const a=document.getElementById('list');a.innerHTML='';l.forEach(x=>{const d=document.createElement('div');d.className='nb'+(x.id===nb?' sel':'');d.textContent=x.title+' ('+x.pageCount+'P)';d.onclick=()=>{nb=x.id;p=0;draw();render(l);};a.appendChild(d);});}
      ${mirrorEditorScript}
      load();
    </script></body></html>
  """.trimIndent()

  private fun buildShareRoomHtml(notebookId: String, cfg: SharedWebLinkConfig): String {
    return """
      <!DOCTYPE html><html lang="ja"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
      <title>MyNote 共同ホワイトボード</title>
      <style>body{margin:0;font-family:sans-serif;text-align:center;background:#f8fafc}header{padding:10px;background:#1e293b;color:#fff}.wrap{position:relative;display:inline-block;margin-top:10px}img{max-height:80vh;border:1px solid #94a3b8}canvas{position:absolute;left:0;top:0;width:100%;height:100%;touch-action:none}</style>
      </head><body>
      <header><strong>MyNote 共同編集ルーム</strong> — ${if(cfg.allowGuestEdit) "編集可" else if(cfg.commentOnly) "コメントのみ" else "閲覧専用"}</header>
      <div><button onclick="p=Math.max(0,p-1);draw()">◀ 前</button> <span id="pi">P.1</span> <button id="next" onclick="p++;draw()">次 ▶</button>
      <button id="guestComment" hidden onclick="comment()">コメント</button></div>
      <div class="wrap"><img id="im"><canvas id="cv"></canvas></div>
      <script>
        let nb=${JSONObject.quote(notebookId).replace("<","\\u003c")},p=0;
        ${mirrorEditorScript}
        draw();
      </script></body></html>
    """.trimIndent()
  }
}
