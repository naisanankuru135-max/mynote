package com.mynote.app.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.UUID

data class DriveBackupFile(
  val id: String,
  val name: String,
  val modifiedTime: String,
  val sizeBytes: Long,
  val mimeType: String = "application/zip",
)

/**
 * Thrown when Google Drive returns HTTP 401 so [DriveAuthManager] can clear the expired token,
 * silently re-authorize, and retry the request once.
 */
class DriveUnauthorizedException(message: String) : IOException(message)

class DriveConflictException(val remoteFile: DriveBackupFile) :
  IOException("Google Drive 上のファイル「${remoteFile.name}」が他端末で更新されています（競合）")

/**
 * Lightweight Google Drive API v3 REST client using an OAuth2 Bearer access token.
 * Stores backups inside a dedicated `MyNote_Backups` folder in the user's Google Drive.
 */
object GoogleDriveClient {

  private const val DRIVE_FILES_URL = "https://www.googleapis.com/drive/v3/files"
  private const val DRIVE_UPLOAD_URL = "https://www.googleapis.com/upload/drive/v3/files?uploadType=multipart"
  private const val FOLDER_MIME = "application/vnd.google-apps.folder"
  private val FILE_ID_REGEX = Regex("^[a-zA-Z0-9_-]{8,128}$")

  internal fun isValidDriveFileId(id: String): Boolean = FILE_ID_REGEX.matches(id)

  suspend fun ensureSyncFolder(
    accessToken: String,
    folderName: String = "MyNote_Backups",
    parentFolderId: String? = null,
  ): Result<String> = withContext(Dispatchers.IO) {
    val cleanToken = accessToken.trim()
    if (cleanToken.isBlank()) {
      return@withContext Result.failure(IllegalStateException("Google Drive アクセストークンが未設定です。"))
    }
    var searchConn: HttpURLConnection? = null
    var createConn: HttpURLConnection? = null
    try {
      val safeFolderName = folderName.replace("'", "")
      val parentClause = if (!parentFolderId.isNullOrBlank()) " and '$parentFolderId' in parents" else ""
      val query = "mimeType='$FOLDER_MIME' and name='$safeFolderName' and trashed=false$parentClause"
      val encodedQ = URLEncoder.encode(query, "UTF-8")
      val searchUrl = "$DRIVE_FILES_URL?q=$encodedQ&fields=files(id,name)&pageSize=5"

      searchConn = (URL(searchUrl).openConnection() as HttpURLConnection).apply {
        requestMethod = "GET"
        connectTimeout = 15_000
        readTimeout = 20_000
        setRequestProperty("Authorization", "Bearer $cleanToken")
      }
      val searchCode = searchConn.responseCode
      val searchStream = if (searchCode in 200..299) searchConn.inputStream else searchConn.errorStream
      val searchBody = searchStream?.bufferedReader()?.use { it.readText() }.orEmpty()
      if (searchCode !in 200..299) {
        return@withContext Result.failure(driveHttpException(searchBody, searchCode))
      }
      val files = JSONObject(searchBody).optJSONArray("files")
      val existingId = files?.optJSONObject(0)?.optString("id").orEmpty()
      if (isValidDriveFileId(existingId)) {
        return@withContext Result.success(existingId)
      }

      // Create dedicated backup folder in Drive
      createConn = (URL("$DRIVE_FILES_URL?fields=id").openConnection() as HttpURLConnection).apply {
        requestMethod = "POST"
        connectTimeout = 15_000
        readTimeout = 20_000
        doOutput = true
        setRequestProperty("Authorization", "Bearer $cleanToken")
        setRequestProperty("Content-Type", "application/json; charset=UTF-8")
      }
      val createBody = JSONObject()
        .put("name", safeFolderName)
        .put("mimeType", FOLDER_MIME)
      if (!parentFolderId.isNullOrBlank()) {
        createBody.put("parents", JSONArray().put(parentFolderId))
      }
      createConn.outputStream.use { it.write(createBody.toString().toByteArray(Charsets.UTF_8)) }

      val createCode = createConn.responseCode
      val createStream = if (createCode in 200..299) createConn.inputStream else createConn.errorStream
      val createResp = createStream?.bufferedReader()?.use { it.readText() }.orEmpty()
      if (createCode !in 200..299) {
        return@withContext Result.failure(driveHttpException(createResp, createCode))
      }
      val createdId = JSONObject(createResp).optString("id")
      if (!isValidDriveFileId(createdId)) {
        Result.failure(IOException("Google Drive フォルダIDの取得に失敗しました。"))
      } else {
        Result.success(createdId)
      }
    } catch (e: Exception) {
      Result.failure(e)
    } finally {
      searchConn?.disconnect()
      createConn?.disconnect()
    }
  }

  suspend fun ensureFolderPath(
    accessToken: String,
    folderSegments: List<String>,
    rootFolderName: String = "MyNote_PDF",
  ): Result<String> = withContext(Dispatchers.IO) {
    var parentId = ensureSyncFolder(accessToken, rootFolderName).getOrElse { return@withContext Result.failure(it) }
    for (seg in folderSegments) {
      val clean = seg.trim()
      if (clean.isEmpty()) continue
      parentId = ensureSyncFolder(accessToken, clean, parentFolderId = parentId).getOrElse {
        return@withContext Result.failure(it)
      }
    }
    Result.success(parentId)
  }

  suspend fun uploadBackupFile(
    accessToken: String,
    fileName: String,
    zipFile: File,
    mimeType: String = "application/zip",
    targetFolderId: String? = null,
  ): Result<DriveBackupFile> = withContext(Dispatchers.IO) {
    val cleanToken = accessToken.trim()
    if (cleanToken.isBlank()) {
      return@withContext Result.failure(IllegalStateException("Google Drive アクセストークンが未設定です。"))
    }
    if (!zipFile.exists() || zipFile.length() <= 0L) {
      return@withContext Result.failure(IllegalStateException("アップロードするバックアップファイルが見つかりません。"))
    }
    val folderId = targetFolderId ?: ensureSyncFolder(cleanToken).getOrElse { return@withContext Result.failure(it) }

    val boundary = "MyNoteBoundary_${UUID.randomUUID().toString().replace("-", "")}"
    val metadataJson = JSONObject()
      .put("name", fileName)
      .put("parents", JSONArray().put(folderId))
      .toString()

    val prefix = buildString {
      append("--").append(boundary).append("\r\n")
      append("Content-Type: application/json; charset=UTF-8\r\n\r\n")
      append(metadataJson).append("\r\n")
      append("--").append(boundary).append("\r\n")
      append("Content-Type: ").append(mimeType).append("\r\n\r\n")
    }.toByteArray(Charsets.UTF_8)
    val suffix = "\r\n--$boundary--\r\n".toByteArray(Charsets.UTF_8)
    val totalLength = prefix.size.toLong() + zipFile.length() + suffix.size.toLong()

    var conn: HttpURLConnection? = null
    try {
      conn = (URL("$DRIVE_UPLOAD_URL&fields=id,name,modifiedTime,size").openConnection() as HttpURLConnection).apply {
        requestMethod = "POST"
        connectTimeout = 20_000
        readTimeout = 120_000
        doOutput = true
        setFixedLengthStreamingMode(totalLength)
        setRequestProperty("Authorization", "Bearer $cleanToken")
        setRequestProperty("Content-Type", "multipart/related; boundary=$boundary")
      }
      conn.outputStream.use { out ->
        out.write(prefix)
        zipFile.inputStream().buffered().use { input ->
          input.copyTo(out, bufferSize = 32 * 1024)
        }
        out.write(suffix)
      }

      val code = conn.responseCode
      val stream = if (code in 200..299) conn.inputStream else conn.errorStream
      val resp = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
      if (code !in 200..299) {
        return@withContext Result.failure(driveHttpException(resp, code))
      }
      val obj = JSONObject(resp)
      Result.success(
        DriveBackupFile(
          id = obj.optString("id"),
          name = obj.optString("name", fileName),
          modifiedTime = obj.optString("modifiedTime"),
          sizeBytes = obj.optString("size").toLongOrNull() ?: zipFile.length(),
          mimeType = mimeType,
        ),
      )
    } catch (e: Exception) {
      Result.failure(e)
    } finally {
      conn?.disconnect()
    }
  }

  /**
   * Updates an existing file in `MyNote_Backups` with matching [fileName], or uploads a new one
   * if none exists yet (used for idempotent PDF mirroring in v3.0).
   */
  suspend fun uploadOrReplaceFile(
    accessToken: String,
    fileName: String,
    file: File,
    mimeType: String = "application/pdf",
    expectedRemoteModifiedTime: String? = null,
    forceOverwrite: Boolean = false,
    expectedRemoteId: String? = null,
    targetFolderId: String? = null,
  ): Result<DriveBackupFile> = withContext(Dispatchers.IO) {
    val cleanToken = accessToken.trim()
    if (cleanToken.isBlank()) {
      return@withContext Result.failure(IllegalStateException("Google Drive アクセストークンが未設定です。"))
    }
    if (!file.exists() || file.length() <= 0L) {
      return@withContext Result.failure(IllegalStateException("アップロードするファイルが見つかりません。"))
    }
    val existing = if (targetFolderId != null) {
      runCatching { findFileInFolder(cleanToken, targetFolderId, fileName) }
        .getOrElse { return@withContext Result.failure(it) }
    } else {
      listBackupFiles(cleanToken).getOrElse { return@withContext Result.failure(it) }.firstOrNull { it.name == fileName }
    }
    if (existing != null && !forceOverwrite && !matchesMirror(existing, expectedRemoteId, expectedRemoteModifiedTime)) {
      return@withContext Result.failure(DriveConflictException(existing))
    }
    if (existing == null || !isValidDriveFileId(existing.id)) {
      return@withContext uploadBackupFile(
        accessToken = cleanToken,
        fileName = fileName,
        zipFile = file,
        mimeType = mimeType,
        targetFolderId = targetFolderId,
      )
    }

    val boundary = "MyNotePatch_${UUID.randomUUID().toString().replace("-", "")}"
    val metadataJson = JSONObject().put("name", fileName).toString()
    val prefix = buildString {
      append("--").append(boundary).append("\r\n")
      append("Content-Type: application/json; charset=UTF-8\r\n\r\n")
      append(metadataJson).append("\r\n")
      append("--").append(boundary).append("\r\n")
      append("Content-Type: ").append(mimeType).append("\r\n\r\n")
    }.toByteArray(Charsets.UTF_8)
    val suffix = "\r\n--$boundary--\r\n".toByteArray(Charsets.UTF_8)
    val totalLength = prefix.size.toLong() + file.length() + suffix.size.toLong()

    var conn: HttpURLConnection? = null
    try {
      val patchUrl = "https://www.googleapis.com/upload/drive/v3/files/${existing.id}?uploadType=multipart&fields=id,name,modifiedTime,size"
      conn = (URL(patchUrl).openConnection() as HttpURLConnection).apply {
        requestMethod = "PATCH"
        connectTimeout = 20_000
        readTimeout = 120_000
        doOutput = true
        setFixedLengthStreamingMode(totalLength)
        setRequestProperty("Authorization", "Bearer $cleanToken")
        setRequestProperty("Content-Type", "multipart/related; boundary=$boundary")
      }
      conn.outputStream.use { out ->
        out.write(prefix)
        file.inputStream().buffered().use { input ->
          input.copyTo(out, bufferSize = 32 * 1024)
        }
        out.write(suffix)
      }
      val code = conn.responseCode
      val stream = if (code in 200..299) conn.inputStream else conn.errorStream
      val resp = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
      if (code !in 200..299) {
        return@withContext Result.failure(driveHttpException(resp, code))
      }
      val obj = JSONObject(resp)
      Result.success(
        DriveBackupFile(
          id = obj.optString("id", existing.id),
          name = obj.optString("name", fileName),
          modifiedTime = obj.optString("modifiedTime"),
          sizeBytes = obj.optString("size").toLongOrNull() ?: file.length(),
          mimeType = mimeType,
        ),
      )
    } catch (e: Exception) {
      Result.failure(e)
    } finally {
      conn?.disconnect()
    }
  }

  private fun findFileInFolder(
    cleanToken: String,
    folderId: String,
    fileName: String,
  ): DriveBackupFile? {
    val safeName = fileName.replace("'", "")
    val query = "'$folderId' in parents and name='$safeName' and trashed=false"
    val encodedQ = URLEncoder.encode(query, "UTF-8")
    val url = "$DRIVE_FILES_URL?q=$encodedQ&fields=files(id,name,modifiedTime,size,mimeType)&pageSize=5"
    var conn: HttpURLConnection? = null
    return try {
      conn = (URL(url).openConnection() as HttpURLConnection).apply {
        requestMethod = "GET"
        connectTimeout = 15_000
        readTimeout = 20_000
        setRequestProperty("Authorization", "Bearer $cleanToken")
      }
      if (conn.responseCode !in 200..299) throw driveHttpException("", conn.responseCode)
      val body = conn.inputStream?.bufferedReader()?.use { it.readText() }.orEmpty()
      val files = JSONObject(body).getJSONArray("files")
      if (files.length() > 1) throw IOException("Driveに同名のPDFが複数あります。名前を整理してください")
      val obj = files.optJSONObject(0) ?: return null
      DriveBackupFile(
        id = obj.optString("id"),
        name = obj.optString("name", fileName),
        modifiedTime = obj.optString("modifiedTime"),
        sizeBytes = obj.optString("size").toLongOrNull() ?: 0L,
        mimeType = obj.optString("mimeType", "application/pdf"),
      )
    } finally {
      conn?.disconnect()
    }
  }

  suspend fun listBackupFiles(accessToken: String): Result<List<DriveBackupFile>> = withContext(Dispatchers.IO) {
    val cleanToken = accessToken.trim()
    if (cleanToken.isBlank()) {
      return@withContext Result.failure(IllegalStateException("Google Drive アクセストークンが未設定です。"))
    }
    val folderId = ensureSyncFolder(cleanToken).getOrElse { return@withContext Result.failure(it) }
    try {
      val q = "'$folderId' in parents and trashed=false"
      val encodedQ = URLEncoder.encode(q, "UTF-8")
      val items = mutableListOf<DriveBackupFile>()
      var pageToken: String? = null
      var pages = 0
      do {
        var conn: HttpURLConnection? = null
        try {
          val tokenParam = if (!pageToken.isNullOrBlank()) "&pageToken=${URLEncoder.encode(pageToken, "UTF-8")}" else ""
          val url = "$DRIVE_FILES_URL?q=$encodedQ&orderBy=modifiedTime%20desc&fields=nextPageToken,files(id,name,modifiedTime,size)&pageSize=100$tokenParam"
          conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 15_000
            readTimeout = 20_000
            setRequestProperty("Authorization", "Bearer $cleanToken")
          }
          val code = conn.responseCode
          val stream = if (code in 200..299) conn.inputStream else conn.errorStream
          val resp = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
          if (code !in 200..299) {
            return@withContext Result.failure(driveHttpException(resp, code))
          }
          val root = JSONObject(resp)
          val arr = root.optJSONArray("files") ?: JSONArray()
          for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val id = obj.optString("id")
            if (!isValidDriveFileId(id)) continue
            items.add(
              DriveBackupFile(
                id = id,
                name = obj.optString("name", "backup.zip"),
                modifiedTime = obj.optString("modifiedTime"),
                sizeBytes = obj.optString("size").toLongOrNull() ?: 0L,
              ),
            )
          }
          pageToken = root.optString("nextPageToken").takeIf { it.isNotBlank() }
          pages++
        } finally {
          conn?.disconnect()
        }
      } while (!pageToken.isNullOrBlank() && pages < 20)
      Result.success(items)
    } catch (e: Exception) {
      Result.failure(e)
    }
  }

  suspend fun downloadBackupFile(
    accessToken: String,
    fileId: String,
    targetFile: File,
  ): Result<File> = withContext(Dispatchers.IO) {
    val cleanToken = accessToken.trim()
    if (cleanToken.isBlank()) {
      return@withContext Result.failure(IllegalStateException("Google Drive アクセストークンが未設定です。"))
    }
    if (!isValidDriveFileId(fileId)) {
      return@withContext Result.failure(IllegalArgumentException("無効なGoogle DriveファイルIDです。"))
    }
    var conn: HttpURLConnection? = null
    try {
      conn = (URL("$DRIVE_FILES_URL/$fileId?alt=media").openConnection() as HttpURLConnection).apply {
        requestMethod = "GET"
        connectTimeout = 20_000
        readTimeout = 120_000
        setRequestProperty("Authorization", "Bearer $cleanToken")
      }
      val code = conn.responseCode
      if (code !in 200..299) {
        val err = conn.errorStream?.bufferedReader()?.use { it.readText() }.orEmpty()
        return@withContext Result.failure(driveHttpException(err, code))
      }
      targetFile.parentFile?.mkdirs()
      conn.inputStream.buffered().use { input ->
        targetFile.outputStream().use { output ->
          input.copyTo(output, bufferSize = 32 * 1024)
        }
      }
      Result.success(targetFile)
    } catch (e: Exception) {
      if (targetFile.exists()) targetFile.delete()
      Result.failure(e)
    } finally {
      conn?.disconnect()
    }
  }

  suspend fun checkOverwriteConflict(
    accessToken: String,
    fileName: String,
    expectedRemoteModifiedTime: String?,
  ): DriveBackupFile? {
    val cleanToken = accessToken.trim()
    if (cleanToken.isBlank()) return null
    val remote = listBackupFiles(cleanToken).getOrNull()?.firstOrNull { it.name == fileName } ?: return null
    if (!expectedRemoteModifiedTime.isNullOrBlank() && remote.modifiedTime == expectedRemoteModifiedTime) {
      return null
    }
    return remote
  }

  /**
   * Lists Google Docs, Google Slides, and PDFs in the user's Drive so they can be imported as
   * MyNote PDF notebooks (paginated with nextPageToken; HTTP 401 mapped via [driveHttpException]).
   */
  suspend fun listImportableDocuments(accessToken: String): Result<List<DriveBackupFile>> =
    withContext(Dispatchers.IO) {
      val cleanToken = accessToken.trim()
      if (cleanToken.isBlank()) {
        return@withContext Result.failure(IllegalStateException("Google Drive アクセストークンが未設定です。"))
      }
      try {
        val q = "(mimeType='application/pdf' or mimeType='application/vnd.google-apps.document' or mimeType='application/vnd.google-apps.presentation') and trashed=false"
        val encodedQ = URLEncoder.encode(q, "UTF-8")
        val items = mutableListOf<DriveBackupFile>()
        var pageToken: String? = null
        var pages = 0
        do {
          var conn: HttpURLConnection? = null
          try {
            val tokenParam = if (!pageToken.isNullOrBlank()) "&pageToken=${URLEncoder.encode(pageToken, "UTF-8")}" else ""
            val url = "$DRIVE_FILES_URL?q=$encodedQ&orderBy=modifiedTime%20desc&fields=nextPageToken,files(id,name,modifiedTime,size,mimeType)&pageSize=100$tokenParam"
            conn = (URL(url).openConnection() as HttpURLConnection).apply {
              requestMethod = "GET"
              connectTimeout = 15_000
              readTimeout = 20_000
              setRequestProperty("Authorization", "Bearer $cleanToken")
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val resp = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (code !in 200..299) {
              return@withContext Result.failure(driveHttpException(resp, code))
            }
            val root = JSONObject(resp)
            val arr = root.optJSONArray("files") ?: JSONArray()
            for (i in 0 until arr.length()) {
              val obj = arr.optJSONObject(i) ?: continue
              val id = obj.optString("id")
              if (!isValidDriveFileId(id)) continue
              items.add(
                DriveBackupFile(
                  id = id,
                  name = obj.optString("name", "document.pdf"),
                  modifiedTime = obj.optString("modifiedTime"),
                  sizeBytes = obj.optString("size").toLongOrNull() ?: 0L,
                  mimeType = obj.optString("mimeType", "application/pdf"),
                ),
              )
            }
            pageToken = root.optString("nextPageToken").takeIf { it.isNotBlank() }
            pages++
          } finally {
            conn?.disconnect()
          }
        } while (!pageToken.isNullOrBlank() && pages < 20)
        Result.success(items)
      } catch (e: Exception) {
        Result.failure(e)
      }
    }

  /**
   * Downloads a PDF directly or exports Google Docs / Google Slides as PDF via Drive API v3.
   */
  suspend fun exportOrDownloadAsPdf(
    accessToken: String,
    file: DriveBackupFile,
    targetFile: File,
  ): Result<File> = withContext(Dispatchers.IO) {
    val cleanToken = accessToken.trim()
    if (cleanToken.isBlank()) {
      return@withContext Result.failure(IllegalStateException("Google Drive アクセストークンが未設定です。"))
    }
    if (!isValidDriveFileId(file.id)) {
      return@withContext Result.failure(IllegalArgumentException("無効なGoogle DriveファイルIDです。"))
    }
    val isGoogleWorkspaceDoc = file.mimeType.startsWith("application/vnd.google-apps.")
    val url = if (isGoogleWorkspaceDoc) {
      "$DRIVE_FILES_URL/${file.id}/export?mimeType=application%2Fpdf"
    } else {
      "$DRIVE_FILES_URL/${file.id}?alt=media"
    }
    var conn: HttpURLConnection? = null
    try {
      conn = (URL(url).openConnection() as HttpURLConnection).apply {
        requestMethod = "GET"
        connectTimeout = 20_000
        readTimeout = 120_000
        setRequestProperty("Authorization", "Bearer $cleanToken")
      }
      val code = conn.responseCode
      if (code !in 200..299) {
        val err = conn.errorStream?.bufferedReader()?.use { it.readText() }.orEmpty()
        return@withContext Result.failure(driveHttpException(err, code))
      }
      targetFile.parentFile?.mkdirs()
      conn.inputStream.buffered().use { input ->
        targetFile.outputStream().use { output ->
          input.copyTo(output, bufferSize = 32 * 1024)
        }
      }
      Result.success(targetFile)
    } catch (e: Exception) {
      if (targetFile.exists()) targetFile.delete()
      Result.failure(e)
    } finally {
      conn?.disconnect()
    }
  }

  private fun driveHttpException(responseText: String, code: Int): Throwable {
    val msg = formatDriveError(responseText, code)
    return if (code == 401) DriveUnauthorizedException(msg) else RuntimeException(msg)
  }

  private fun formatDriveError(responseText: String, code: Int): String {
    if (code == 401 || code == 403) {
      return "Google Drive 認証エラー (HTTP $code): アクセストークンの有効期限切れ、または drive.file スコープ権限が不足しています。"
    }
    val msg = try {
      JSONObject(responseText).optJSONObject("error")?.optString("message")?.takeIf { it.isNotBlank() }
    } catch (_: Exception) {
      null
    }
    return "Google Drive APIエラー: ${msg ?: "HTTP $code"}"
  }
}

internal fun matchesMirror(remote: DriveBackupFile, id: String?, modified: String?): Boolean =
  !id.isNullOrBlank() && !modified.isNullOrBlank() && remote.id == id && remote.modifiedTime == modified
