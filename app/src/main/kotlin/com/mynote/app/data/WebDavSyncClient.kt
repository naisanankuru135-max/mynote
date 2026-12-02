package com.mynote.app.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Base64

data class WebDavEntry(
  val href: String,
  val name: String,
  val isCollection: Boolean,
)

/**
 * Ticket G-39: WebDAV / Nextcloud / NAS multi-cloud auto-backup client.
 * Credentials are stored separately via [SecretStorage] using a dedicated KeyStore alias.
 */
object WebDavSyncClient {

  internal fun normalizeBaseUrl(rawUrl: String): String =
    rawUrl.trim().trimEnd('/')

  internal fun buildBasicAuthHeader(username: String, password: String): String {
    val raw = "${username.trim()}:$password"
    val encoded = Base64.getEncoder().encodeToString(raw.toByteArray(Charsets.UTF_8))
    return "Basic $encoded"
  }

  internal fun buildRemoteFileUrl(baseUrl: String, fileName: String): String {
    val cleanBase = normalizeBaseUrl(baseUrl)
    val encodedName = URLEncoder.encode(File(fileName).name, "UTF-8").replace("+", "%20")
    return "$cleanBase/$encodedName"
  }

  internal fun parsePropfindHrefs(xml: String): List<WebDavEntry> {
    if (xml.isBlank()) return emptyList()
    val hrefRegex = Regex("<(?:[a-zA-Z0-9]+:)?href>([^<]+)</(?:[a-zA-Z0-9]+:)?href>", RegexOption.IGNORE_CASE)
    return hrefRegex.findAll(xml)
      .map { m ->
        val raw = m.groupValues[1].trim()
        val isDir = raw.endsWith("/")
        val trimmed = raw.trimEnd('/')
        val name = trimmed.substringAfterLast('/', trimmed)
        WebDavEntry(href = raw, name = name, isCollection = isDir)
      }
      .filter { it.name.isNotBlank() }
      .distinctBy { it.href }
      .toList()
  }

  suspend fun testConnection(
    config: WebDavConfig,
    password: String,
  ): Result<List<WebDavEntry>> = withContext(Dispatchers.IO) {
    val base = normalizeBaseUrl(config.baseUrl)
    if (!base.startsWith("http://") && !base.startsWith("https://")) {
      return@withContext Result.failure(IllegalArgumentException("WebDAV URL は http(s):// から開始してください"))
    }
    var conn: HttpURLConnection? = null
    try {
      conn = (URL("$base/").openConnection() as HttpURLConnection).apply {
        requestMethod = "PROPFIND"
        connectTimeout = 15_000
        readTimeout = 20_000
        setRequestProperty("Depth", "1")
        if (config.username.isNotBlank() || password.isNotBlank()) {
          setRequestProperty("Authorization", buildBasicAuthHeader(config.username, password))
        }
      }
      val code = conn.responseCode
      if (code in 200..299 || code == 207) {
        val body = conn.inputStream?.bufferedReader()?.use { it.readText() }.orEmpty()
        Result.success(parsePropfindHrefs(body))
      } else {
        val err = conn.errorStream?.bufferedReader()?.use { it.readText() }.orEmpty()
        Result.failure(IOException("WebDAV 接続エラー HTTP $code: ${err.take(200)}"))
      }
    } catch (e: Exception) {
      Result.failure(e)
    } finally {
      conn?.disconnect()
    }
  }

  suspend fun ensureDirectoryExists(
    baseUrl: String,
    username: String,
    password: String,
  ): Result<Unit> = withContext(Dispatchers.IO) {
    val cleanBase = normalizeBaseUrl(baseUrl)
    if (cleanBase.isBlank()) return@withContext Result.failure(IllegalStateException("URL未設定"))
    var conn: HttpURLConnection? = null
    try {
      conn = (URL("$cleanBase/").openConnection() as HttpURLConnection).apply {
        requestMethod = "MKCOL"
        connectTimeout = 15_000
        readTimeout = 15_000
        if (username.isNotBlank() || password.isNotBlank()) {
          setRequestProperty("Authorization", buildBasicAuthHeader(username, password))
        }
      }
      val code = conn.responseCode
      // 201 Created, 405 Method Not Allowed (already exists), 301/200 OK
      if (code in 200..299 || code == 301 || code == 405) {
        Result.success(Unit)
      } else {
        Result.failure(IOException("MKCOL failed HTTP $code"))
      }
    } catch (e: Exception) {
      Result.failure(e)
    } finally {
      conn?.disconnect()
    }
  }

  suspend fun uploadBytes(
    config: WebDavConfig,
    password: String,
    remoteFileName: String,
    bytes: ByteArray,
    mimeType: String = "application/zip",
  ): Result<String> = withContext(Dispatchers.IO) {
    val base = normalizeBaseUrl(config.baseUrl)
    if (!base.startsWith("http://") && !base.startsWith("https://")) {
      return@withContext Result.failure(IllegalArgumentException("WebDAV URL が無効です"))
    }
    ensureDirectoryExists(base, config.username, password)
    val remoteUrl = buildRemoteFileUrl(base, remoteFileName)
    var conn: HttpURLConnection? = null
    try {
      conn = (URL(remoteUrl).openConnection() as HttpURLConnection).apply {
        requestMethod = "PUT"
        connectTimeout = 20_000
        readTimeout = 120_000
        doOutput = true
        setFixedLengthStreamingMode(bytes.size)
        setRequestProperty("Content-Type", mimeType)
        if (config.username.isNotBlank() || password.isNotBlank()) {
          setRequestProperty("Authorization", buildBasicAuthHeader(config.username, password))
        }
      }
      conn.outputStream.use { it.write(bytes) }
      val code = conn.responseCode
      if (code in 200..299) {
        Result.success(remoteUrl)
      } else {
        val err = conn.errorStream?.bufferedReader()?.use { it.readText() }.orEmpty()
        Result.failure(IOException("WebDAV PUT failed HTTP $code: ${err.take(200)}"))
      }
    } catch (e: Exception) {
      Result.failure(e)
    } finally {
      conn?.disconnect()
    }
  }

  suspend fun uploadFullBackupBundle(
    repository: NotebookRepository,
    config: WebDavConfig,
    password: String,
  ): Result<String> = withContext(Dispatchers.IO) {
    val bytes = ByteArrayOutputStream().use { bos ->
      repository.exportAllNotebooksZip(bos)
      bos.toByteArray()
    }
    uploadBytes(
      config = config,
      password = password,
      remoteFileName = "MyNote_Latest_Bundle.mynote-bundle.zip",
      bytes = bytes,
      mimeType = "application/zip",
    )
  }
}
