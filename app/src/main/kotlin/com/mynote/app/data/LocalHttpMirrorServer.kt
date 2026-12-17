package com.mynote.app.data

import android.graphics.Bitmap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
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
  )

  private val secureRandom = SecureRandom()
  private var serverSocket: ServerSocket? = null
  private var acceptJob: Job? = null
  private val serverScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

  @Volatile
  var isRunning: Boolean = false
    private set

  @Volatile
  var boundPort: Int = 8765
    private set

  @Volatile
  var sessionToken: String = generateSessionToken()
    private set

  private fun generateSessionToken(): String =
    String.format(Locale.US, "%06d", secureRandom.nextInt(1_000_000))

  @Volatile
  private var boundRepository: NotebookRepository? = null

  @Volatile
  private var onIncomingCollabOp: ((notebookId: String, op: CollabOp) -> Unit)? = null

  fun setIncomingCollabOpListener(listener: ((notebookId: String, op: CollabOp) -> Unit)?) {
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
      "Access-Control-Allow-Origin: *\r\n" +
      "Access-Control-Allow-Methods: GET, POST, OPTIONS\r\n" +
      "Access-Control-Allow-Headers: Content-Type, X-MyNote-Token\r\n" +
      "Connection: close\r\n\r\n"

  fun getAuthenticatedMirrorUrl(): String = "${getMirrorUrl()}/?token=$sessionToken"

  fun getAuthenticatedCompanionUrl(): String = "${getMirrorUrl()}/companion?token=$sessionToken"

  private val guestSessions = java.util.concurrent.ConcurrentHashMap<String, String>()

  fun isAuthorized(req: HttpRequestParsed): Boolean {
    if (req.path.startsWith("/share/") || req.path == "/api/collab/auth") return true
    val tokenMatch = req.queryParams["token"] == sessionToken ||
      req.headers["x-mynote-token"] == sessionToken
    if (tokenMatch) return true
    if (req.path == "/api/page.png" || req.path == "/api/collab/ops") {
      val shareTok = req.queryParams["shareToken"]
      if (shareTok.isNullOrBlank()) return false
      val (notebook, cfg) = CollabRoomHub.resolveShareToken(shareTok) ?: return false
      if (notebook != req.queryParams["notebookId"]) return false
      if (req.method != "GET" && !(req.path == "/api/collab/ops" && req.method == "POST" && cfg.allowGuestEdit)) return false
      if (cfg.passwordHashSha256 == null) return true
      val ticket = guestSessions[shareTok] ?: return false
      return req.headers["cookie"].orEmpty().split(';').any { it.trim() == "mn_$shareTok=$ticket" }
    }
    return false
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

  fun getMirrorUrl(): String = "http://${detectLocalLanIpAddress()}:$boundPort"

  fun start(
    repository: NotebookRepository,
    preferredPort: Int = 8765,
  ): String {
    boundRepository = repository
    if (isRunning && serverSocket != null) return getMirrorUrl()

    stop()
    sessionToken = generateSessionToken()
    var sock: ServerSocket? = null
    for (p in preferredPort..(preferredPort + 10)) {
      sock = runCatching { ServerSocket(p) }.getOrNull()
      if (sock != null) {
        boundPort = p
        break
      }
    }
    val activeSock = sock ?: return "http://127.0.0.1:$preferredPort"
    serverSocket = activeSock
    isRunning = true

    acceptJob = serverScope.launch {
      while (isActive && isRunning) {
        val client = runCatching { activeSock.accept() }.getOrNull() ?: break
        launch { handleClient(client) }
      }
    }
    return getMirrorUrl()
  }

  fun stop() {
    guestSessions.clear()
    isRunning = false
    runCatching { serverSocket?.close() }
    serverSocket = null
    acceptJob?.cancel()
    acceptJob = null
  }

  private fun handleClient(socket: Socket) {
    socket.use { sock ->
      runCatching {
        sock.soTimeout = 10_000
        val inp = sock.getInputStream()
        val out = sock.getOutputStream()
        val (parsed, bodyBytes) = readHttpRequest(inp) ?: return
        if (parsed.method == "OPTIONS") {
          writeResponse(out, 204, "No Content", "text/plain; charset=utf-8", ByteArray(0))
          return
        }
        dispatchRequest(parsed, bodyBytes, out)
      }
    }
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
        headersMap[hName] = hVal
        if (hName == "content-length") {
          contentLen = hVal.toIntOrNull()?.coerceIn(0, 512 * 1024) ?: 0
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
      if (readTotal == contentLen) buf else buf.copyOf(readTotal)
    } else ByteArray(0)
    return parsed.copy(headers = headersMap) to body
  }

  private fun dispatchRequest(req: HttpRequestParsed, body: ByteArray, out: OutputStream) {
    if (!isAuthorized(req)) {
      if (req.path.startsWith("/api/")) {
        val json = """{"error":"unauthorized","message":"URLに ?token=<6桁PIN> を指定してください"}"""
        writeResponse(out, 401, "Unauthorized", "application/json; charset=utf-8", json.toByteArray(Charsets.UTF_8))
      } else {
        val safePath = req.path.replace("\"", "").ifBlank { "/" }
        val html = """
          <!DOCTYPE html><html lang="ja"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
          <title>MyNote PIN 認証</title>
          <style>body{font-family:sans-serif;text-align:center;padding:36px;background:#f8fafc}input{font-size:18px;padding:8px 12px;width:180px;text-align:center}button{font-size:16px;padding:9px 18px;margin-left:8px}</style>
          </head><body>
          <h2>MyNote セッション認証</h2>
          <p>アプリ画面に表示されている 6 桁 PIN を入力してください</p>
          <form onsubmit="location.href='$safePath?token='+encodeURIComponent(document.getElementById('pin').value);return false;">
          <input id="pin" inputmode="numeric" maxlength="6" placeholder="6桁PIN" autofocus />
          <button type="submit">接続</button></form>
          </body></html>
        """.trimIndent()
        writeResponse(out, 401, "Unauthorized", "text/html; charset=utf-8", html.toByteArray(Charsets.UTF_8))
      }
      return
    }
    val repo = boundRepository
    when {
      req.path == "/" || req.path == "/mirror" -> {
        val html = buildMirrorHtml(req.queryParams["notebookId"], req.queryParams["page"]?.toIntOrNull() ?: 0)
        writeResponse(out, 200, "OK", "text/html; charset=utf-8", html.toByteArray(Charsets.UTF_8))
      }
      req.path == "/companion" -> {
        val html = buildCompanionHtml()
        writeResponse(out, 200, "OK", "text/html; charset=utf-8", html.toByteArray(Charsets.UTF_8))
      }
      req.path.startsWith("/share/") -> {
        val token = req.path.removePrefix("/share/").substringBefore('/')
        val resolved = CollabRoomHub.resolveShareToken(token)
        if (resolved == null) {
          writeResponse(out, 404, "Not Found", "text/plain; charset=utf-8", "共有リンクが見つかりません".toByteArray(Charsets.UTF_8))
        } else {
          val html = buildShareRoomHtml(token, resolved.first, resolved.second)
          writeResponse(out, 200, "OK", "text/html; charset=utf-8", html.toByteArray(Charsets.UTF_8))
        }
      }
      req.path == "/api/status" -> {
        val json = """{"ok":true,"version":"4.0.0","url":"${getMirrorUrl()}"}"""
        writeResponse(out, 200, "OK", "application/json; charset=utf-8", json.toByteArray(Charsets.UTF_8))
      }
      req.path == "/api/notebooks" -> {
        val arr = JSONArray()
        if (repo != null) {
          val nbs = runBlocking { repo.listNotebooks() }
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
        if (repo != null) {
          val nbs = runBlocking { repo.listNotebooks() }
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
      req.path == "/api/page.png" && repo != null -> {
        val nbs = runBlocking { repo.listNotebooks() }
        val nbId = req.queryParams["notebookId"] ?: nbs.firstOrNull()?.id
        val pageIdx = req.queryParams["page"]?.toIntOrNull() ?: 0
        val pngBytes = runBlocking {
          val doc = nbId?.let { repo.loadDocument(it) }
          val page = doc?.pages?.getOrNull(pageIdx.coerceIn(0, (doc.pages.size - 1).coerceAtLeast(0)))
          if (doc == null || page == null) return@runBlocking null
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
      req.path == "/api/notebook.pdf" && repo != null -> {
        val nbs = runBlocking { repo.listNotebooks() }
        val nbId = req.queryParams["notebookId"] ?: nbs.firstOrNull()?.id
        val pdfBytes = runBlocking {
          val doc = nbId?.let { repo.loadDocument(it) } ?: return@runBlocking null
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
      req.path == "/api/collab/auth" && req.method == "POST" -> {
        val obj = runCatching { JSONObject(String(body, Charsets.UTF_8)) }.getOrNull()
        val token = obj?.optString("token").orEmpty()
        val pwd = obj?.optString("password")
        val ok = CollabRoomHub.verifyShareAccess(token, pwd)
        if (ok) {
          val ticket = guestSessions.getOrPut(token) { java.util.UUID.randomUUID().toString() }
          val response = """{"authorized":true}""".toByteArray()
          val header = buildHttpHeader(200, "OK", "application/json", response.size)
            .replaceFirst("\r\n", "\r\nSet-Cookie: mn_$token=$ticket; Path=/api/; HttpOnly; SameSite=Strict\r\n")
          out.write(header.toByteArray())
          out.write(response)
          out.flush()
        } else writeResponse(out, 403, "Forbidden", "application/json", """{"authorized":false}""".toByteArray())
      }
      req.path == "/api/collab/ops" -> {
        val nbId = req.queryParams["notebookId"].orEmpty()
        if (req.method == "POST") {
          val op = runCatching { CollabRoomHub.decodeOpJson(String(body, Charsets.UTF_8)) }.getOrNull()
          if (op != null && nbId.isNotBlank()) {
            val stamped = CollabRoomHub.appendOp(nbId, op)
            if (stamped != null) onIncomingCollabOp?.invoke(nbId, stamped)
            writeResponse(out, 200, "OK", "application/json; charset=utf-8", """{"ok":true}""".toByteArray(Charsets.UTF_8))
          } else {
            writeResponse(out, 400, "Bad Request", "text/plain; charset=utf-8", ByteArray(0))
          }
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
      const TOKEN=new URLSearchParams(location.search).get('token')||'';
      document.getElementById('compLink').href='/companion?token='+encodeURIComponent(TOKEN);
      let p=$initialPage, nbId=${if (nbIdParam != null) "\"$nbIdParam\"" else "null"};
      async function init(){
        const list=await (await fetch('/api/notebooks?token='+encodeURIComponent(TOKEN))).json();
        const sel=document.getElementById('nb');
        list.forEach(x=>{const o=document.createElement('option');o.value=x.id;o.textContent=x.title;sel.appendChild(o);});
        if(!nbId && list.length>0) nbId=list[0].id;
        if(nbId) sel.value=nbId;
        sel.onchange=()=>{nbId=sel.value;p=0;loadImg();};
        loadImg(); setInterval(loadImg, 2500);
      }
      function loadImg(){
        if(!nbId) return;
        document.getElementById('lbl').textContent='P.'+(p+1);
        document.getElementById('img').src='/api/page.png?notebookId='+encodeURIComponent(nbId)+'&page='+p+'&token='+encodeURIComponent(TOKEN)+'&t='+Date.now();
        document.getElementById('pdf').href='/api/notebook.pdf?notebookId='+encodeURIComponent(nbId)+'&token='+encodeURIComponent(TOKEN);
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
    <main><aside id="list"></aside><div class="stage"><div style="margin-bottom:8px"><button onclick="p=Math.max(0,p-1);draw()">◀</button> <span id="pi">P.1</span> <button onclick="p++;draw()">▶</button> <button onclick="comment()">💬 コメント</button> <button onclick="window.open('/api/notebook.pdf?notebookId='+encodeURIComponent(nb)+'&token='+encodeURIComponent(TOKEN))">PDF保存</button></div><div class="wrap"><img id="im"><canvas id="cv"></canvas></div></div></main>
    <script>
      const TOKEN=new URLSearchParams(location.search).get('token')||'';
      let nb=null,p=0,all=[],dr=false,pts=[];
      async function load(){all=await (await fetch('/api/notebooks?token='+encodeURIComponent(TOKEN))).json();render(all);if(all[0]){nb=all[0].id;draw();}}
      async function search(){const q=document.getElementById('q').value;const r=await (await fetch('/api/search?q='+encodeURIComponent(q)+'&token='+encodeURIComponent(TOKEN))).json();render(r);}
      function render(l){const a=document.getElementById('list');a.innerHTML='';l.forEach(x=>{const d=document.createElement('div');d.className='nb'+(x.id===nb?' sel':'');d.textContent=x.title+' ('+x.pageCount+'P)';d.onclick=()=>{nb=x.id;p=0;draw();render(l);};a.appendChild(d);});}
      function draw(){if(!nb)return;document.getElementById('pi').textContent='P.'+(p+1);const im=document.getElementById('im');im.onload=()=>{cv.width=im.clientWidth;cv.height=im.clientHeight;};im.src='/api/page.png?notebookId='+encodeURIComponent(nb)+'&page='+p+'&token='+encodeURIComponent(TOKEN)+'&t='+Date.now();}
      const cv=document.getElementById('cv'),ctx=cv.getContext('2d');
      cv.onpointerdown=e=>{dr=true;pts=[{x:e.offsetX/cv.width*794,y:e.offsetY/cv.height*1123}];ctx.beginPath();ctx.moveTo(e.offsetX,e.offsetY);};
      cv.onpointermove=e=>{if(!dr)return;ctx.lineWidth=2.5;ctx.strokeStyle='#0f766e';ctx.lineTo(e.offsetX,e.offsetY);ctx.stroke();pts.push({x:e.offsetX/cv.width*794,y:e.offsetY/cv.height*1123});};
      cv.onpointerup=async()=>{if(!dr||!nb)return;dr=false;await fetch('/api/collab/ops?notebookId='+encodeURIComponent(nb)+'&token='+encodeURIComponent(TOKEN),{method:'POST',headers:{'Content-Type':'application/json'},body:JSON.stringify({author:'Web',pageIndex:p,kind:'ADD_STROKE_POINTS',payloadJson:JSON.stringify({points:pts,colorHex:0xFF0F766E,sizeDp:2.8})})});setTimeout(draw,300);};
      async function comment(){const t=prompt('コメント入力:');if(!t||!nb)return;await fetch('/api/collab/ops?notebookId='+encodeURIComponent(nb)+'&token='+encodeURIComponent(TOKEN),{method:'POST',headers:{'Content-Type':'application/json'},body:JSON.stringify({author:'Web',pageIndex:p,kind:'ADD_COMMENT',payloadJson:JSON.stringify({x:120,y:120,text:t})})});setTimeout(draw,300);}
      load(); setInterval(draw, 3500);
    </script></body></html>
  """.trimIndent()

  private fun buildShareRoomHtml(token: String, notebookId: String, cfg: SharedWebLinkConfig): String {
    val needsPw = !cfg.passwordHashSha256.isNullOrBlank()
    return """
      <!DOCTYPE html><html lang="ja"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
      <title>MyNote 共同ホワイトボード</title>
      <style>body{margin:0;font-family:sans-serif;text-align:center;background:#f8fafc}header{padding:10px;background:#1e293b;color:#fff}.wrap{position:relative;display:inline-block;margin-top:10px}img{max-height:80vh;border:1px solid #94a3b8}canvas{position:absolute;left:0;top:0;width:100%;height:100%;touch-action:none}</style>
      </head><body>
      <header><strong>MyNote 共同編集ルーム (${token})</strong> — ${if (cfg.allowGuestEdit) "手書き＆コメント参加可能" else "閲覧専用"}</header>
      <div id="gate" style="display:${if (needsPw) "block" else "none"};padding:24px">
        <p>パスワードで保護されています</p><input id="pw" type="password" placeholder="パスワード" /> <button onclick="unlock()">入室</button>
      </div>
      <div id="room" style="display:${if (needsPw) "none" else "block"}">
        <div style="margin:8px"><button onclick="p=Math.max(0,p-1);loadImg()">◀ 前</button> <span id="pl">P.1</span> <button onclick="p++;loadImg()">次 ▶</button> <button id="guestComment" onclick="sendComment()">💬 コメント投稿</button></div>
        <div class="wrap"><img id="im"><canvas id="cv"></canvas></div>
      </div>
      <script>
        let nb="$notebookId", shareTok="$token", p=0, editable=${cfg.allowGuestEdit}, dr=false, pts=[];
        async function unlock(){
          const r=await fetch('/api/collab/auth',{method:'POST',headers:{'Content-Type':'application/json'},body:JSON.stringify({token:shareTok,password:document.getElementById('pw').value})});
          if(r.ok){document.getElementById('gate').style.display='none';document.getElementById('room').style.display='block';loadImg();}else alert('パスワードが一致しません');
        }
        function loadImg(){document.getElementById('pl').textContent='P.'+(p+1);const im=document.getElementById('im');im.onload=()=>{cv.width=im.clientWidth;cv.height=im.clientHeight;};im.src='/api/page.png?notebookId='+encodeURIComponent(nb)+'&page='+p+'&shareToken='+encodeURIComponent(shareTok)+'&t='+Date.now();}
        const cv=document.getElementById('cv'),ctx=cv.getContext('2d');
        document.getElementById("guestComment").hidden=!editable;
        if(editable){
          cv.onpointerdown=e=>{dr=true;pts=[{x:e.offsetX/cv.width*794,y:e.offsetY/cv.height*1123}];ctx.beginPath();ctx.moveTo(e.offsetX,e.offsetY);};
          cv.onpointermove=e=>{if(!dr)return;ctx.strokeStyle='#dc2626';ctx.lineWidth=2.5;ctx.lineTo(e.offsetX,e.offsetY);ctx.stroke();pts.push({x:e.offsetX/cv.width*794,y:e.offsetY/cv.height*1123});};
          cv.onpointerup=async()=>{if(!dr)return;dr=false;await fetch('/api/collab/ops?notebookId='+encodeURIComponent(nb)+'&shareToken='+encodeURIComponent(shareTok),{method:'POST',headers:{'Content-Type':'application/json'},body:JSON.stringify({author:'Guest',pageIndex:p,kind:'ADD_STROKE_POINTS',payloadJson:JSON.stringify({points:pts,colorHex:0xFFDC2626,sizeDp:2.8})})});setTimeout(loadImg,300);};
        }
        async function sendComment(){const t=prompt('コメント:');if(!t)return;await fetch('/api/collab/ops?notebookId='+encodeURIComponent(nb)+'&shareToken='+encodeURIComponent(shareTok),{method:'POST',headers:{'Content-Type':'application/json'},body:JSON.stringify({author:'Guest',pageIndex:p,kind:'ADD_COMMENT',payloadJson:JSON.stringify({x:160,y:160,text:t})})});setTimeout(loadImg,300);}
        if(!${needsPw}){loadImg();setInterval(loadImg,2500);}
      </script></body></html>
    """.trimIndent()
  }
}
