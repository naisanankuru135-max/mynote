package com.mynote.app.data

import java.io.*
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID

internal class DavVault(
  folder: String, user: String, password: String, private val guard: () -> Unit = {},
  private val connect: (URL) -> HttpURLConnection = { it.openConnection() as HttpURLConnection },
) : VaultStore {
  private val root = URL(folder.trim().trimEnd('/')+"/")
  private val credentials = WebDavSyncClient.buildBasicAuthHeader(user,password)
  private val name = "MyNote.mynote"
  init {
    vaultCheck(root.protocol == "https" && root.host.isNotBlank() && root.userInfo == null &&
      root.query == null && root.ref == null && user.isNotBlank() && ':' !in user && password.isNotEmpty(),
      "HTTPSのフォルダURL、ユーザー名、アプリ用パスワードを入力してください")
  }
  private fun <T> request(path: String, method: String, action: (HttpURLConnection) -> T): T {
    guard()
    val http = connect(URL(root,path))
    return try {
      http.instanceFollowRedirects = false
      http.useCaches = false
      http.connectTimeout = 7000
      http.readTimeout = 30000
      http.requestMethod = method
      http.setRequestProperty("Authorization",credentials)
      http.setRequestProperty("Accept-Encoding","identity")
      http.setRequestProperty("Cache-Control","no-cache")
      action(http)
    } finally { http.disconnect() }
  }
  private fun response(code: Int): Nothing = when(code) {
    409,412,423 -> throw ChangedVault()
    401,403 -> throw VaultProblem("WebDAVのユーザー名・パスワードと書き込み権限を確認してください")
    507 -> throw VaultProblem("WebDAVの空き容量が不足しています")
    else -> throw VaultProblem("WebDAVに接続できません（HTTP $code）。フォルダのURLを確認してください")
  }
  private fun tag(c: HttpURLConnection): String {
    val value = c.getHeaderField("ETag").orEmpty()
    vaultCheck(value.length in 3..512 && value.startsWith('"') && value.endsWith('"') &&
      value.drop(1).dropLast(1).all { it.code in 33..126 && it != '"' },
      "強いETagに対応したWebDAVが必要です。ファイルを上書きしません")
    return value
  }
  private fun stat(path: String) = request(path,"HEAD") {
    when (val code = it.responseCode) { 404 -> null; 200 -> tag(it); else -> response(code) }
  }
  override fun head() = stat(name)
  override fun fetch(tag: String, destination: File) = request(name,"GET") { c ->
    c.setRequestProperty("If-Match",tag)
    if (c.responseCode != 200) response(c.responseCode)
    if (tag(c) != tag) throw ChangedVault()
    c.inputStream.use { destination.checkedDownload(it,c.contentLengthLong,guard) }
  }
  private fun put(path: String, expected: String?, length: Long, body: (OutputStream) -> Unit) =
    request(path,"PUT") {
      it.doOutput = true
      it.setFixedLengthStreamingMode(length)
      it.setRequestProperty("Content-Type","application/octet-stream")
      if (expected == null) it.setRequestProperty("If-None-Match","*") else it.setRequestProperty("If-Match",expected)
      it.outputStream.use(body)
      it.responseCode
    }

  // Never probe conditional PUT support on the user's real file.
  fun diagnose() {
    val test = "MyNote-check-"+UUID.randomUUID()+".tmp"
    val bytes = UUID.randomUUID().toString().toByteArray()
    val code = put(test,null,bytes.size.toLong()) { it.write(bytes) }
    if (code !in 200..204) response(code)
    try {
      val first = checkNotNull(stat(test))
      for (condition in listOf(null,"\"missing-"+UUID.randomUUID()+"\"")) {
        val refused = put(test,condition,1) { it.write(0) }
        vaultCheck(refused == 412 && stat(test) == first,
          "条件付き書き込みに非対応です。上書き防止のため同期を停止しました")
      }
    } finally {
      runCatching { request(test,"DELETE") { it.responseCode } }
    }
  }

  override fun replace(expected: String?, source: File): String {
    if (head() != expected) throw ChangedVault()
    val code = put(name,expected,source.length()) { out ->
      source.inputStream().use { transferVault(it,out,source.length(),guard) }
    }
    if (code !in listOf(200,201,204)) response(code)
    val current = head() ?: throw ChangedVault()
    if (current == expected) throw ChangedVault()
    // Do not acknowledge a proxy or provider that returned the wrong content.
    request(name,"GET") { c ->
      c.setRequestProperty("If-Match",current)
      if (c.responseCode != 200) response(c.responseCode)
      if (tag(c) != current || c.contentLengthLong != source.length()) throw ChangedVault()
      c.inputStream.use { remote ->
        DataInputStream(source.inputStream()).use { local ->
          val a = ByteArray(128*1024)
          val b = ByteArray(a.size)
          var left = source.length()
          while (left > 0) {
            guard()
            val n = remote.read(a,0,minOf(left,a.size.toLong()).toInt())
            vaultCheck(n > 0)
            local.readFully(b,0,n)
            for (i in 0 until n) if (a[i] != b[i]) throw ChangedVault()
            left -= n
          }
        }
      }
    }
    return current
  }
}
