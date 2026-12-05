package com.mynote.app.data

import android.graphics.Bitmap
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale

/**
 * Lightweight REST client calling Google's Gemini API using the user's own API key
 * (zero recurring app subscription fees). Supports audio transcription/summary (with automatic
 * Gemini Files API streaming upload for large recordings to avoid OOM) and page/handwriting
 * Vision OCR, LaTeX math conversion, and interactive Q&A.
 */
object GeminiApiClient {

  private const val BASE_URL = "https://generativelanguage.googleapis.com"
  private const val DEFAULT_MODEL = DEFAULT_GEMINI_MODEL
  private const val MAX_INLINE_AUDIO_BYTES = 12L * 1024L * 1024L // ~16MB after Base64 (< 20MB inline limit)
  private const val MAX_AUDIO_UPLOAD_BYTES = 500L * 1024L * 1024L
  private const val FILE_POLL_INTERVAL_MS = 1_500L
  private const val FILE_POLL_MAX_ATTEMPTS = 40
  private val MODEL_NAME_REGEX = Regex("^[a-zA-Z0-9._-]+$")

  internal fun isValidModelName(model: String): Boolean = MODEL_NAME_REGEX.matches(model)

  internal fun isValidUploadUrl(url: String): Boolean = url.startsWith("https://")

  internal fun isValidGeminiFileName(name: String): Boolean =
    name.startsWith("files/") &&
      name.length > "files/".length &&
      !name.contains("..") &&
      !name.contains('?') &&
      !name.contains('#') &&
      name.none(Char::isWhitespace)

  suspend fun fetchAvailableModels(apiKey: String): Result<List<String>> = withContext(Dispatchers.IO) {
    val cleanKey = apiKey.trim()
    if (cleanKey.isBlank()) {
      return@withContext Result.failure(IllegalStateException("Gemini APIキーが未設定です。"))
    }
    var conn: HttpURLConnection? = null
    try {
      conn = (URL("$BASE_URL/v1beta/models").openConnection() as HttpURLConnection).apply {
        requestMethod = "GET"
        connectTimeout = 15_000
        readTimeout = 20_000
        setRequestProperty("x-goog-api-key", cleanKey)
      }
      val code = conn.responseCode
      val stream = if (code in 200..299) conn.inputStream else conn.errorStream
      val responseText = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
      if (code !in 200..299) {
        return@withContext Result.failure(RuntimeException("モデル一覧取得エラー: ${extractErrorMessage(responseText, code)}"))
      }

      val modelsArray = JSONObject(responseText).optJSONArray("models") ?: JSONArray()
      val ids = mutableListOf<String>()
      for (i in 0 until modelsArray.length()) {
        val obj = modelsArray.optJSONObject(i) ?: continue
        val rawName = obj.optString("name").removePrefix("models/").trim()
        if (!rawName.contains("gemini", ignoreCase = true) || !isValidModelName(rawName)) continue
        val methods = obj.optJSONArray("supportedGenerationMethods")
        val supportsGenerate = if (methods == null) {
          true
        } else {
          (0 until methods.length()).any { methods.optString(it) == "generateContent" }
        }
        if (supportsGenerate) ids.add(rawName)
      }
      val sorted = ids.distinct().sortedDescending()
      Result.success(sorted)
    } catch (e: Exception) {
      Result.failure(e)
    } finally {
      conn?.disconnect()
    }
  }

  data class AudioAiResult(
    val transcript: String,
    val summary: String,
  )

  suspend fun transcribeAndSummarizeAudio(
    apiKey: String,
    model: String,
    audioFile: File,
  ): Result<AudioAiResult> = withContext(Dispatchers.IO) {
    val cleanKey = apiKey.trim()
    if (cleanKey.isBlank()) {
      return@withContext Result.failure(IllegalStateException("Gemini APIキーが未設定です。設定から入力してください。"))
    }
    if (!audioFile.exists()) {
      return@withContext Result.failure(IllegalStateException("音声ファイルが見つかりません。"))
    }
    val fileSize = audioFile.length()
    if (fileSize <= 0L) {
      return@withContext Result.failure(IllegalStateException("音声ファイルが空です。"))
    }
    if (fileSize > MAX_AUDIO_UPLOAD_BYTES) {
      return@withContext Result.failure(IllegalStateException("音声ファイルが大きすぎます（上限 500MB）。"))
    }

    val prompt = """
      この音声を正確に文字起こしし、続けて学習・復習に役立つ簡潔な要約を作成してください。
      必ず以下のJSON形式のみで返答してください:
      {"transcript": "文字起こし全文", "summary": "・要点1\n・要点2\n..."}
    """.trimIndent()

    var uploadedFileName: String? = null
    val audioMime = inferAudioMimeType(audioFile)
    try {
      val audioPart = if (fileSize <= MAX_INLINE_AUDIO_BYTES) {
        val audioB64 = Base64.encodeToString(audioFile.readBytes(), Base64.NO_WRAP)
        JSONObject().put(
          "inline_data",
          JSONObject()
            .put("mime_type", audioMime)
            .put("data", audioB64),
        )
      } else {
        val uploaded = uploadFileResumable(cleanKey, audioFile, audioMime)
          .getOrElse { return@withContext Result.failure(it) }
        uploadedFileName = uploaded.name
        val activeFile = waitUntilFileActive(cleanKey, uploaded)
          .getOrElse { return@withContext Result.failure(it) }
        JSONObject().put(
          "file_data",
          JSONObject()
            .put("mime_type", audioMime)
            .put("file_uri", activeFile.uri),
        )
      }

      val parts = JSONArray().apply {
        put(JSONObject().put("text", prompt))
        put(audioPart)
      }

      callGemini(cleanKey, model, parts, responseMimeType = "application/json").mapCatching { rawText ->
        val cleaned = rawText
          .removePrefix("```json")
          .removePrefix("```")
          .removeSuffix("```")
          .trim()
        try {
          val obj = JSONObject(cleaned)
          AudioAiResult(
            transcript = obj.optString("transcript", cleaned),
            summary = obj.optString("summary", ""),
          )
        } catch (e: Exception) {
          android.util.Log.w("GeminiApiClient", "Non-JSON audio summary response, using raw text", e)
          AudioAiResult(transcript = rawText, summary = "")
        }
      }
    } finally {
      uploadedFileName?.let { deleteUploadedFileQuietly(cleanKey, it) }
    }
  }

  suspend fun analyzePageImage(
    apiKey: String,
    model: String,
    bitmap: Bitmap,
    instruction: String,
  ): Result<String> = withContext(Dispatchers.IO) {
    val cleanKey = apiKey.trim()
    if (cleanKey.isBlank()) {
      return@withContext Result.failure(IllegalStateException("Gemini APIキーが未設定です。設定から入力してください。"))
    }

    val jpegBytes = ByteArrayOutputStream().use { out ->
      bitmap.compress(Bitmap.CompressFormat.JPEG, 85, out)
      out.toByteArray()
    }
    val imgB64 = Base64.encodeToString(jpegBytes, Base64.NO_WRAP)

    val parts = JSONArray().apply {
      put(JSONObject().put("text", instruction))
      put(
        JSONObject().put(
          "inline_data",
          JSONObject()
            .put("mime_type", "image/jpeg")
            .put("data", imgB64),
        ),
      )
    }

    callGemini(cleanKey, model, parts)
  }

  data class QuizResult(
    val summaryQa: String,
    val ankiCsv: String,
  )

  /**
   * Generates active-recall Q&A and Anki-compatible CSV cards from a page snapshot & tape labels.
   */
  suspend fun generateQuizAndAnkiCsv(
    apiKey: String,
    model: String,
    bitmap: Bitmap,
    tapeLabels: List<String>,
  ): Result<QuizResult> = withContext(Dispatchers.IO) {
    val cleanKey = apiKey.trim()
    if (cleanKey.isBlank()) {
      return@withContext Result.failure(IllegalStateException("Gemini APIキーが未設定です。設定から入力してください。"))
    }
    val tapeHint = if (tapeLabels.isNotEmpty()) {
      "特に暗記テープが貼られている/登録されている項目: ${tapeLabels.joinToString(", ")}"
    } else {
      "ページ内の重要語句・公式・定義"
    }
    val prompt = """
      この学習ノート画像をもとに、$tapeHint を中心とした一問一答テストとAnkiインポート用CSVを作成してください。
      必ず以下のJSON形式のみで返答してください:
      {"summaryQa": "Q1. ...\nA1. ...\n\nQ2. ...", "ankiCsv": "問題,解答\n\"問題1\",\"解答1\""}
    """.trimIndent()

    val jpegBytes = ByteArrayOutputStream().use { out ->
      bitmap.compress(Bitmap.CompressFormat.JPEG, 85, out)
      out.toByteArray()
    }
    val imgB64 = Base64.encodeToString(jpegBytes, Base64.NO_WRAP)
    val parts = JSONArray().apply {
      put(JSONObject().put("text", prompt))
      put(
        JSONObject().put(
          "inline_data",
          JSONObject().put("mime_type", "image/jpeg").put("data", imgB64),
        ),
      )
    }

    callGemini(cleanKey, model, parts, responseMimeType = "application/json").mapCatching { rawText ->
      val cleaned = rawText
        .removePrefix("```json")
        .removePrefix("```")
        .removeSuffix("```")
        .trim()
      val obj = runCatching { JSONObject(cleaned) }.getOrNull()
      if (obj != null) {
        QuizResult(
          summaryQa = obj.optString("summaryQa", rawText),
          ankiCsv = obj.optString("ankiCsv", ""),
        )
      } else {
        QuizResult(summaryQa = rawText, ankiCsv = "")
      }
    }
  }

  /**
   * Generates a plain Japanese text response using Gemini text models.
   */
  suspend fun generateText(
    apiKey: String,
    model: String,
    prompt: String,
  ): Result<String> = withContext(Dispatchers.IO) {
    val cleanKey = apiKey.trim()
    if (cleanKey.isBlank()) {
      return@withContext Result.failure(IllegalStateException("Gemini APIキーが未設定です。設定から入力してください。"))
    }
    val parts = JSONArray().put(JSONObject().put("text", prompt))
    callGemini(cleanKey, model, parts)
  }

  /**
   * Generates a clean, sanitized SVG diagram or custom A4 paper template using Gemini text models.
   */
  suspend fun generateSvg(
    apiKey: String,
    model: String,
    prompt: String,
    isPaperTemplate: Boolean = false,
  ): Result<String> = withContext(Dispatchers.IO) {
    val cleanKey = apiKey.trim()
    if (cleanKey.isBlank()) {
      return@withContext Result.failure(IllegalStateException("Gemini APIキーが未設定です。設定から入力してください。"))
    }
    val instruction = if (isPaperTemplate) {
      """
        次の指示に沿ったA4ノート用の美しいSVG背景テンプレートを1つ生成してください。
        viewBox="0 0 794 1123" を使用し、<rect>,<line>,<circle>,<text>,<path>のみで描画してください。
        <script>,<iframe>,on*属性,外部URLは絶対に禁止です。SVGコードのみを返してください。
        指示: $prompt
      """.trimIndent()
    } else {
      """
        次の指示に沿った拡大しても鮮明なSVG図解・イラストを1つ生成してください。
        viewBox="0 0 800 600" を使用し、<rect>,<circle>,<ellipse>,<line>,<polygon>,<polyline>,<path>,<text> で美しく構成してください。
        <script>,<iframe>,on*属性,外部URLは絶対に禁止です。SVGコードのみを返してください。
        指示: $prompt
      """.trimIndent()
    }

    val parts = JSONArray().put(JSONObject().put("text", instruction))
    callGemini(cleanKey, model, parts).mapCatching { rawText ->
      SvgSanitizer.extractAndSanitize(rawText)
        ?: throw IllegalStateException("応答から有効なSVGコードを抽出できませんでした。")
    }
  }

  /**
   * Generates raster illustrations, notebook covers, stickers, or sketch-to-image cleanups
   * via Gemini Nano Banana image generation models.
   */
  suspend fun generateImage(
    apiKey: String,
    model: String,
    prompt: String,
    referenceSketch: Bitmap? = null,
  ): Result<ByteArray> = withContext(Dispatchers.IO) {
    val cleanKey = apiKey.trim()
    if (cleanKey.isBlank()) {
      return@withContext Result.failure(IllegalStateException("Gemini APIキーが未設定です。設定から入力してください。"))
    }
    val parts = JSONArray().apply {
      put(JSONObject().put("text", prompt))
      if (referenceSketch != null) {
        val jpegBytes = ByteArrayOutputStream().use { out ->
          referenceSketch.compress(Bitmap.CompressFormat.JPEG, 85, out)
          out.toByteArray()
        }
        val b64 = Base64.encodeToString(jpegBytes, Base64.NO_WRAP)
        put(
          JSONObject().put(
            "inline_data",
            JSONObject().put("mime_type", "image/jpeg").put("data", b64),
          ),
        )
      }
    }

    var conn: HttpURLConnection? = null
    try {
      val candidateModel = model.trim().ifBlank { DEFAULT_IMAGE_GEN_MODEL }
      val safeModel = if (isValidModelName(candidateModel)) candidateModel else DEFAULT_IMAGE_GEN_MODEL
      val endpoint = "$BASE_URL/v1beta/models/$safeModel:generateContent"
      val body = JSONObject()
        .put("contents", JSONArray().put(JSONObject().put("parts", parts)))
        .put(
          "generationConfig",
          JSONObject().put("responseModalities", JSONArray().put("IMAGE").put("TEXT")),
        )

      conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
        requestMethod = "POST"
        connectTimeout = 25_000
        readTimeout = 120_000
        doOutput = true
        setRequestProperty("Content-Type", "application/json; charset=UTF-8")
        setRequestProperty("x-goog-api-key", cleanKey)
      }
      conn.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }

      val code = conn.responseCode
      val stream = if (code in 200..299) conn.inputStream else conn.errorStream
      val responseText = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
      if (code !in 200..299) {
        return@withContext Result.failure(RuntimeException("画像生成エラー: ${extractErrorMessage(responseText, code)}"))
      }

      val root = JSONObject(responseText)
      val candidates = root.optJSONArray("candidates")
      val respParts = candidates?.optJSONObject(0)?.optJSONObject("content")?.optJSONArray("parts")
      var encodedImage: String? = null
      if (respParts != null) {
        for (i in 0 until respParts.length()) {
          val p = respParts.optJSONObject(i) ?: continue
          val inline = p.optJSONObject("inlineData") ?: p.optJSONObject("inline_data")
          val data = inline?.optString("data").orEmpty()
          if (data.isNotBlank()) {
            encodedImage = data
            break
          }
        }
      }
      if (encodedImage.isNullOrBlank()) {
        Result.failure(RuntimeException("画像データを含む応答が返りませんでした。"))
      } else {
        Result.success(Base64.decode(encodedImage, Base64.DEFAULT))
      }
    } catch (e: Exception) {
      Result.failure(e)
    } finally {
      conn?.disconnect()
    }
  }

  private fun inferAudioMimeType(file: File): String = when (file.extension.lowercase(Locale.ROOT)) {
    "mp3" -> "audio/mpeg"
    "wav" -> "audio/wav"
    "ogg", "opus" -> "audio/ogg"
    "aac" -> "audio/aac"
    "flac" -> "audio/flac"
    else -> "audio/mp4"
  }

  private data class UploadedGeminiFile(
    val name: String,
    val uri: String,
    val state: String,
  )

  private fun uploadFileResumable(
    apiKey: String,
    file: File,
    mimeType: String,
  ): Result<UploadedGeminiFile> {
    var startConn: HttpURLConnection? = null
    var uploadConn: HttpURLConnection? = null
    return try {
      val fileSize = file.length()
      startConn = (URL("$BASE_URL/upload/v1beta/files").openConnection() as HttpURLConnection).apply {
        requestMethod = "POST"
        connectTimeout = 20_000
        readTimeout = 30_000
        doOutput = true
        setRequestProperty("x-goog-api-key", apiKey)
        setRequestProperty("X-Goog-Upload-Protocol", "resumable")
        setRequestProperty("X-Goog-Upload-Command", "start")
        setRequestProperty("X-Goog-Upload-Header-Content-Length", fileSize.toString())
        setRequestProperty("X-Goog-Upload-Header-Content-Type", mimeType)
        setRequestProperty("Content-Type", "application/json; charset=UTF-8")
      }
      val metaBody = JSONObject().put("file", JSONObject().put("display_name", file.name))
      startConn.outputStream.use { it.write(metaBody.toString().toByteArray(Charsets.UTF_8)) }

      val startCode = startConn.responseCode
      if (startCode !in 200..299) {
        val err = startConn.errorStream?.bufferedReader()?.use { it.readText() }.orEmpty()
        return Result.failure(RuntimeException("音声アップロード開始エラー (HTTP $startCode): ${extractErrorMessage(err, startCode)}"))
      }
      val uploadUrl = startConn.getHeaderField("X-Goog-Upload-URL")
        ?.takeIf { isValidUploadUrl(it) }
        ?: return Result.failure(RuntimeException("アップロードURLの取得または検証に失敗しました。"))

      uploadConn = (URL(uploadUrl).openConnection() as HttpURLConnection).apply {
        requestMethod = "POST"
        connectTimeout = 20_000
        readTimeout = 120_000
        doOutput = true
        setFixedLengthStreamingMode(fileSize)
        setRequestProperty("Content-Length", fileSize.toString())
        setRequestProperty("X-Goog-Upload-Offset", "0")
        setRequestProperty("X-Goog-Upload-Command", "upload, finalize")
      }
      file.inputStream().buffered().use { input ->
        uploadConn.outputStream.use { output -> input.copyTo(output, bufferSize = 32 * 1024) }
      }

      val uploadCode = uploadConn.responseCode
      val respStream = if (uploadCode in 200..299) uploadConn.inputStream else uploadConn.errorStream
      val respText = respStream?.bufferedReader()?.use { it.readText() }.orEmpty()
      if (uploadCode !in 200..299) {
        return Result.failure(RuntimeException("音声アップロードエラー: ${extractErrorMessage(respText, uploadCode)}"))
      }

      val fileObj = JSONObject(respText).optJSONObject("file")
        ?: return Result.failure(RuntimeException("アップロード応答の解析に失敗しました。"))
      val name = fileObj.optString("name")
      val uri = fileObj.optString("uri")
      val state = fileObj.optString("state", "ACTIVE")
      if (uri.isBlank()) {
        Result.failure(RuntimeException("アップロードファイルURIが空でした。"))
      } else {
        Result.success(UploadedGeminiFile(name = name, uri = uri, state = state))
      }
    } catch (e: Exception) {
      Result.failure(e)
    } finally {
      startConn?.disconnect()
      uploadConn?.disconnect()
    }
  }

  private suspend fun waitUntilFileActive(
    apiKey: String,
    uploaded: UploadedGeminiFile,
  ): Result<UploadedGeminiFile> {
    if (uploaded.state == "ACTIVE") return Result.success(uploaded)
    if (uploaded.state == "FAILED") {
      return Result.failure(IOException("音声ファイルのGemini側処理に失敗しました。"))
    }
    if (!isValidGeminiFileName(uploaded.name)) {
      return Result.failure(IOException("アップロードされたファイルIDが不正です。"))
    }

    for (attempt in 0 until FILE_POLL_MAX_ATTEMPTS) {
      delay(FILE_POLL_INTERVAL_MS)
      var conn: HttpURLConnection? = null
      try {
        conn = (URL("$BASE_URL/v1beta/${uploaded.name}").openConnection() as HttpURLConnection).apply {
          requestMethod = "GET"
          connectTimeout = 15_000
          readTimeout = 15_000
          setRequestProperty("x-goog-api-key", apiKey)
        }
        val code = conn.responseCode
        val stream = if (code in 200..299) conn.inputStream else conn.errorStream
        val text = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
        if (code !in 200..299) {
          return Result.failure(IOException("ファイル状態確認エラー: ${extractErrorMessage(text, code)}"))
        }
        val fileObj = JSONObject(text)
        val state = fileObj.optString("state")
        when (state) {
          "ACTIVE" -> {
            val freshUri = fileObj.optString("uri").ifBlank { uploaded.uri }
            return Result.success(uploaded.copy(uri = freshUri, state = state))
          }
          "FAILED" -> return Result.failure(IOException("音声ファイルのGemini側処理に失敗しました。"))
        }
      } catch (e: Exception) {
        if (attempt == FILE_POLL_MAX_ATTEMPTS - 1) return Result.failure(e)
      } finally {
        conn?.disconnect()
      }
    }
    return Result.failure(IOException("音声ファイルの処理がタイムアウトしました。"))
  }

  private fun deleteUploadedFileQuietly(apiKey: String, fileName: String) {
    if (!isValidGeminiFileName(fileName)) return
    var conn: HttpURLConnection? = null
    try {
      conn = (URL("$BASE_URL/v1beta/$fileName").openConnection() as HttpURLConnection).apply {
        requestMethod = "DELETE"
        connectTimeout = 10_000
        readTimeout = 10_000
        setRequestProperty("x-goog-api-key", apiKey)
      }
      conn.responseCode
    } catch (e: Exception) {
      android.util.Log.w("GeminiApiClient", "Failed to delete uploaded Gemini temp file $fileName", e)
    } finally {
      conn?.disconnect()
    }
  }

  suspend fun streamGenerateContent(
    apiKey: String,
    model: String,
    parts: JSONArray,
    onChunk: (String) -> Unit,
  ): Result<String> = withContext(Dispatchers.IO) {
    val cleanKey = apiKey.trim()
    if (cleanKey.isBlank()) {
      return@withContext Result.failure(IllegalStateException("Gemini APIキーが未設定です。"))
    }
    var conn: HttpURLConnection? = null
    try {
      val candidateModel = model.trim().ifBlank { DEFAULT_MODEL }
      val safeModel = if (isValidModelName(candidateModel)) candidateModel else DEFAULT_MODEL
      val endpoint = "$BASE_URL/v1beta/models/$safeModel:streamGenerateContent?alt=sse"
      val body = JSONObject().put(
        "contents",
        JSONArray().put(JSONObject().put("parts", parts)),
      )
      conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
        requestMethod = "POST"
        connectTimeout = 20_000
        readTimeout = 90_000
        doOutput = true
        setRequestProperty("Content-Type", "application/json; charset=UTF-8")
        setRequestProperty("x-goog-api-key", cleanKey)
      }
      conn.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
      val code = conn.responseCode
      if (code !in 200..299) {
        val errText = conn.errorStream?.bufferedReader()?.use { it.readText() }.orEmpty()
        if (code == 429 || code == 500 || code == 502 || code == 503) {
          return@withContext callGemini(cleanKey, model, parts).onSuccess { onChunk(it) }
        }
        return@withContext Result.failure(RuntimeException("Gemini APIエラー: ${extractErrorMessage(errText, code)}"))
      }

      val full = StringBuilder()
      conn.inputStream.bufferedReader().useLines { lines ->
        lines.forEach { rawLine ->
          if (rawLine.startsWith("data:")) {
            val payload = rawLine.removePrefix("data:").trim()
            if (payload.isNotEmpty() && payload != "[DONE]") {
              val chunkText = extractCandidateText(payload)
              if (chunkText.isNotEmpty()) {
                full.append(chunkText)
                onChunk(full.toString())
              }
            }
          }
        }
      }
      val finalStr = full.toString().trim()
      if (finalStr.isEmpty()) {
        callGemini(cleanKey, model, parts).onSuccess { onChunk(it) }
      } else {
        Result.success(finalStr)
      }
    } catch (e: Exception) {
      android.util.Log.w("GeminiApiClient", "SSE streaming failed, falling back to non-streaming Gemini call", e)
      callGemini(cleanKey, model, parts).onSuccess { onChunk(it) }
    } finally {
      conn?.disconnect()
    }
  }

  private suspend fun callGemini(
    apiKey: String,
    model: String,
    parts: JSONArray,
    responseMimeType: String? = null,
  ): Result<String> {
    val candidateModel = model.trim().ifBlank { DEFAULT_MODEL }
    val safeModel = if (isValidModelName(candidateModel)) candidateModel else DEFAULT_MODEL
    val endpoint = "$BASE_URL/v1beta/models/$safeModel:generateContent"
    val body = JSONObject().put(
      "contents",
      JSONArray().put(JSONObject().put("parts", parts)),
    )
    if (!responseMimeType.isNullOrBlank()) {
      body.put("generationConfig", JSONObject().put("responseMimeType", responseMimeType))
    }
    val payloadBytes = body.toString().toByteArray(Charsets.UTF_8)

    var lastError: Throwable? = null
    for (attempt in 0..2) {
      var conn: HttpURLConnection? = null
      try {
        conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
          requestMethod = "POST"
          connectTimeout = 20_000
          readTimeout = 90_000
          doOutput = true
          setRequestProperty("Content-Type", "application/json; charset=UTF-8")
          setRequestProperty("x-goog-api-key", apiKey)
        }
        conn.outputStream.use { it.write(payloadBytes) }

        val code = conn.responseCode
        val stream = if (code in 200..299) conn.inputStream else conn.errorStream
        val responseText = stream?.bufferedReader()?.use { it.readText() }.orEmpty()

        if (code in listOf(429, 500, 502, 503) && attempt < 2) {
          val retryAfterSec = conn.getHeaderField("Retry-After")?.toLongOrNull()
          val baseMs = retryAfterSec?.times(1000L) ?: (800L shl attempt)
          val jitter = kotlin.random.Random.nextLong(80L, 420L)
          delay((baseMs + jitter).coerceAtMost(8_000L))
          continue
        }
        if (code !in 200..299) {
          return Result.failure(RuntimeException("Gemini APIエラー: ${extractErrorMessage(responseText, code)}"))
        }

        val text = extractCandidateText(responseText).trim()
        return if (text.isEmpty()) {
          Result.failure(RuntimeException("Gemini APIからの応答が空でした。"))
        } else {
          Result.success(text)
        }
      } catch (e: Exception) {
        lastError = e
        if (attempt < 2) {
          val baseMs = 800L shl attempt
          delay(baseMs + kotlin.random.Random.nextLong(80L, 350L))
        }
      } finally {
        conn?.disconnect()
      }
    }
    return Result.failure(lastError ?: IOException("Gemini API通信に失敗しました。"))
  }

  private fun extractCandidateText(responseText: String): String {
    return runCatching {
      val root = JSONObject(responseText)
      val candidates = root.optJSONArray("candidates")
      val firstContent = candidates?.optJSONObject(0)?.optJSONObject("content")
      val respParts = firstContent?.optJSONArray("parts")
      buildString {
        if (respParts != null) {
          for (i in 0 until respParts.length()) {
            val partText = respParts.optJSONObject(i)?.optString("text").orEmpty()
            if (partText.isNotEmpty()) append(partText)
          }
        }
      }
    }.getOrDefault("")
  }

  private fun extractErrorMessage(responseText: String, httpCode: Int): String {
    return try {
      JSONObject(responseText).optJSONObject("error")?.optString("message")?.takeIf { it.isNotBlank() }
    } catch (e: Exception) {
      android.util.Log.w("GeminiApiClient", "Failed to parse Gemini error JSON (HTTP $httpCode)", e)
      null
    } ?: "HTTP $httpCode"
  }
}
