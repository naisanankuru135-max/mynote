package com.mynote.app.data

import android.graphics.Bitmap
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * Lightweight REST client calling Google's Gemini API using the user's own API key
 * (zero recurring app subscription fees). Supports audio transcription/summary and
 * page/handwriting Vision OCR, LaTeX math conversion, and interactive Q&A.
 */
object GeminiApiClient {

  data class AudioAiResult(
    val transcript: String,
    val summary: String,
  )

  suspend fun transcribeAndSummarizeAudio(
    apiKey: String,
    model: String,
    audioFile: File,
  ): Result<AudioAiResult> = withContext(Dispatchers.IO) {
    if (apiKey.isBlank()) {
      return@withContext Result.failure(IllegalStateException("Gemini APIキーが未設定です。設定から入力してください。"))
    }
    if (!audioFile.exists()) {
      return@withContext Result.failure(IllegalStateException("音声ファイルが見つかりません。"))
    }

    val audioB64 = Base64.encodeToString(audioFile.readBytes(), Base64.NO_WRAP)
    val prompt = """
      この音声を正確に文字起こしし、続けて学習・復習に役立つ簡潔な要約を作成してください。
      必ず以下のJSON形式のみで返答してください:
      {"transcript": "文字起こし全文", "summary": "・要点1\n・要点2\n..."}
    """.trimIndent()

    val parts = JSONArray().apply {
      put(JSONObject().put("text", prompt))
      put(
        JSONObject().put(
          "inline_data",
          JSONObject()
            .put("mime_type", "audio/mp4")
            .put("data", audioB64),
        ),
      )
    }

    callGemini(apiKey, model, parts).mapCatching { rawText ->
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
      } catch (_: Exception) {
        AudioAiResult(transcript = rawText, summary = "")
      }
    }
  }

  suspend fun analyzePageImage(
    apiKey: String,
    model: String,
    bitmap: Bitmap,
    instruction: String,
  ): Result<String> = withContext(Dispatchers.IO) {
    if (apiKey.isBlank()) {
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

    callGemini(apiKey, model, parts)
  }

  private fun callGemini(
    apiKey: String,
    model: String,
    parts: JSONArray,
  ): Result<String> {
    return try {
      val safeModel = model.ifBlank { "gemini-2.5-flash" }.trim()
      val endpoint = "https://generativelanguage.googleapis.com/v1beta/models/$safeModel:generateContent?key=$apiKey"
      val body = JSONObject().put(
        "contents",
        JSONArray().put(JSONObject().put("parts", parts)),
      )

      val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
        requestMethod = "POST"
        connectTimeout = 20_000
        readTimeout = 90_000
        doOutput = true
        setRequestProperty("Content-Type", "application/json; charset=UTF-8")
      }

      conn.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }

      val code = conn.responseCode
      val stream = if (code in 200..299) conn.inputStream else conn.errorStream
      val responseText = stream?.bufferedReader()?.use { it.readText() }.orEmpty()

      if (code !in 200..299) {
        val errMsg = try {
          JSONObject(responseText).optJSONObject("error")?.optString("message")
        } catch (_: Exception) {
          null
        } ?: "HTTP $code"
        return Result.failure(RuntimeException("Gemini APIエラー: $errMsg"))
      }

      val root = JSONObject(responseText)
      val candidates = root.optJSONArray("candidates")
      val firstContent = candidates?.optJSONObject(0)?.optJSONObject("content")
      val respParts = firstContent?.optJSONArray("parts")
      val text = buildString {
        if (respParts != null) {
          for (i in 0 until respParts.length()) {
            val partText = respParts.optJSONObject(i)?.optString("text").orEmpty()
            if (partText.isNotEmpty()) append(partText)
          }
        }
      }.trim()

      if (text.isEmpty()) {
        Result.failure(RuntimeException("Gemini APIからの応答が空でした。"))
      } else {
        Result.success(text)
      }
    } catch (e: Exception) {
      Result.failure(e)
    }
  }
}
