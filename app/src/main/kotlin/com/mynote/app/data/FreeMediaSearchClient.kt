package com.mynote.app.data

import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

enum class FreeMediaProvider(val displayName: String, val requiresApiKey: Boolean) {
  WIKIMEDIA("フリー素材 (キー不要)", false),
  GIPHY("GIPHY (GIF)", true),
  UNSPLASH("Unsplash (写真)", true),
  PIXABAY("Pixabay (写真)", true),
  PEXELS("Pexels (写真)", true),
}

data class FreeMediaResult(
  val id: String,
  val title: String,
  val previewUrl: String,
  val downloadUrl: String,
  val provider: FreeMediaProvider,
  val attribution: String = "",
)

/**
 * Ticket G-27: Built-in free media/photo/GIF search across Wikimedia Commons (zero-key),
 * GIPHY, Unsplash, Pixabay, and Pexels.
 */
object FreeMediaSearchClient {

  suspend fun search(
    provider: FreeMediaProvider,
    query: String,
    apiKey: String = "",
  ): Result<List<FreeMediaResult>> = withContext(Dispatchers.IO) {
    val cleanQuery = query.trim()
    if (cleanQuery.isBlank()) return@withContext Result.success(emptyList())
    if (provider.requiresApiKey && apiKey.isBlank()) {
      return@withContext Result.failure(
        IllegalStateException("${provider.displayName} を使うには設定画面で API キーを登録してください（キー不要タブはそのまま使えます）"),
      )
    }
    try {
      val q = URLEncoder.encode(cleanQuery, "UTF-8")
      val results = when (provider) {
        FreeMediaProvider.WIKIMEDIA -> searchWikimedia(q)
        FreeMediaProvider.GIPHY -> searchGiphy(q, apiKey.trim())
        FreeMediaProvider.UNSPLASH -> searchUnsplash(q, apiKey.trim())
        FreeMediaProvider.PIXABAY -> searchPixabay(q, apiKey.trim())
        FreeMediaProvider.PEXELS -> searchPexels(q, apiKey.trim())
      }
      Result.success(results)
    } catch (e: Exception) {
      Result.failure(e)
    }
  }

  suspend fun downloadBytes(urlString: String): Result<ByteArray> = withContext(Dispatchers.IO) {
    var conn: HttpURLConnection? = null
    try {
      conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
        requestMethod = "GET"
        connectTimeout = 15_000
        readTimeout = 30_000
        setRequestProperty("User-Agent", "MyNoteAndroid/3.4")
      }
      if (conn.responseCode !in 200..299) {
        return@withContext Result.failure(IOException("画像ダウンロード失敗 HTTP ${conn.responseCode}"))
      }
      val ctx=kotlinx.coroutines.currentCoroutineContext()
      val bytes=conn.inputStream.use { it.limitedBytes(16*MIB){ctx.ensureActive()} }
      if(conn.contentLengthLong>=0L && conn.contentEncoding==null)
        require(bytes.size.toLong()==conn.contentLengthLong){"画像が途中で切れました。もう一度お試しください"}
      val opts=android.graphics.BitmapFactory.Options().apply{inJustDecodeBounds=true}
      android.graphics.BitmapFactory.decodeByteArray(bytes,0,bytes.size,opts)
      require(opts.outWidth>0 && opts.outHeight>0 && opts.outWidth.toLong()*opts.outHeight<=16_000_000L){"画像が大きすぎます。小さい画像を選んでください"}
      Result.success(bytes)
    } catch (e: Exception) {
      Result.failure(e)
    } finally {
      conn?.disconnect()
    }
  }

  private fun httpGetJson(url: String, headers: Map<String, String> = emptyMap()): String {
    var conn: HttpURLConnection? = null
    try {
      conn = (URL(url).openConnection() as HttpURLConnection).apply {
        requestMethod = "GET"
        connectTimeout = 15_000
        readTimeout = 20_000
        setRequestProperty("User-Agent", "MyNoteAndroid/3.4")
        headers.forEach { (k, v) -> setRequestProperty(k, v) }
      }
      val code = conn.responseCode
      val stream = if (code in 200..299) conn.inputStream else conn.errorStream
      val text = stream?.use { it.limitedBytes(4*MIB).toString(Charsets.UTF_8) }.orEmpty()
      if (code !in 200..299) throw IOException("検索エラー HTTP $code: ${text.take(160)}")
      return text
    } finally {
      conn?.disconnect()
    }
  }

  private fun searchWikimedia(encodedQ: String): List<FreeMediaResult> {
    val url =
      "https://commons.wikimedia.org/w/api.php?action=query&generator=search&gsrsearch=$encodedQ&gsrnamespace=6&gsrlimit=18&prop=imageinfo&iiprop=url&iiurlwidth=640&format=json"
    return parseWikimediaJson(httpGetJson(url))
  }

  internal fun parseWikimediaJson(raw: String): List<FreeMediaResult> {
    val pages = JSONObject(raw).optJSONObject("query")?.optJSONObject("pages") ?: return emptyList()
    val out = mutableListOf<FreeMediaResult>()
    val keys = pages.keys()
    while (keys.hasNext()) {
      val page = pages.optJSONObject(keys.next()) ?: continue
      val title = page.optString("title").removePrefix("File:")
      val info = page.optJSONArray("imageinfo")?.optJSONObject(0) ?: continue
      val thumb = info.optString("thumburl")
      val orig = info.optString("url")
      val target = thumb.ifBlank { orig }
      if (target.startsWith("http") && !target.endsWith(".svg", ignoreCase = true)) {
        out.add(
          FreeMediaResult(
            id = page.optString("pageid", title),
            title = title.take(40),
            previewUrl = target,
            downloadUrl = target,
            provider = FreeMediaProvider.WIKIMEDIA,
            attribution = "Wikimedia Commons",
          ),
        )
      }
    }
    return out
  }

  private fun searchGiphy(encodedQ: String, key: String): List<FreeMediaResult> {
    val url = "https://api.giphy.com/v1/gifs/search?api_key=${URLEncoder.encode(key, "UTF-8")}&q=$encodedQ&limit=18&rating=g"
    val data = JSONObject(httpGetJson(url)).optJSONArray("data") ?: JSONArray()
    return (0 until data.length()).mapNotNull { i ->
      val item = data.optJSONObject(i) ?: return@mapNotNull null
      val images = item.optJSONObject("images") ?: return@mapNotNull null
      val thumb = images.optJSONObject("fixed_width")?.optString("url").orEmpty()
      val full = images.optJSONObject("downsized_medium")?.optString("url").orEmpty().ifBlank { thumb }
      if (thumb.isBlank()) null
      else FreeMediaResult(
        id = item.optString("id"),
        title = item.optString("title", "GIF").take(40),
        previewUrl = thumb,
        downloadUrl = full,
        provider = FreeMediaProvider.GIPHY,
        attribution = "GIPHY",
      )
    }
  }

  private fun searchUnsplash(encodedQ: String, key: String): List<FreeMediaResult> {
    val url = "https://api.unsplash.com/search/photos?query=$encodedQ&per_page=18"
    val body = httpGetJson(url, mapOf("Authorization" to "Client-ID $key"))
    val arr = JSONObject(body).optJSONArray("results") ?: JSONArray()
    return (0 until arr.length()).mapNotNull { i ->
      val item = arr.optJSONObject(i) ?: return@mapNotNull null
      val urls = item.optJSONObject("urls") ?: return@mapNotNull null
      val small = urls.optString("small")
      val regular = urls.optString("regular").ifBlank { small }
      if (small.isBlank()) null
      else FreeMediaResult(
        id = item.optString("id"),
        title = item.optString("alt_description", "Unsplash").take(40),
        previewUrl = small,
        downloadUrl = regular,
        provider = FreeMediaProvider.UNSPLASH,
        attribution = item.optJSONObject("user")?.optString("name").orEmpty(),
      )
    }
  }

  private fun searchPixabay(encodedQ: String, key: String): List<FreeMediaResult> {
    val url = "https://pixabay.com/api/?key=${URLEncoder.encode(key, "UTF-8")}&q=$encodedQ&image_type=photo&per_page=18&safesearch=true"
    val hits = JSONObject(httpGetJson(url)).optJSONArray("hits") ?: JSONArray()
    return (0 until hits.length()).mapNotNull { i ->
      val item = hits.optJSONObject(i) ?: return@mapNotNull null
      val preview = item.optString("previewURL")
      val large = item.optString("largeImageURL").ifBlank { preview }
      if (large.isBlank()) null
      else FreeMediaResult(
        id = item.optString("id"),
        title = item.optString("tags", "Pixabay").take(40),
        previewUrl = preview.ifBlank { large },
        downloadUrl = large,
        provider = FreeMediaProvider.PIXABAY,
        attribution = item.optString("user"),
      )
    }
  }

  private fun searchPexels(encodedQ: String, key: String): List<FreeMediaResult> {
    val url = "https://api.pexels.com/v1/search?query=$encodedQ&per_page=18"
    val body = httpGetJson(url, mapOf("Authorization" to key))
    val photos = JSONObject(body).optJSONArray("photos") ?: JSONArray()
    return (0 until photos.length()).mapNotNull { i ->
      val item = photos.optJSONObject(i) ?: return@mapNotNull null
      val src = item.optJSONObject("src") ?: return@mapNotNull null
      val med = src.optString("medium")
      val large = src.optString("large").ifBlank { med }
      if (med.isBlank()) null
      else FreeMediaResult(
        id = item.optString("id"),
        title = item.optString("alt", "Pexels").take(40),
        previewUrl = med,
        downloadUrl = large,
        provider = FreeMediaProvider.PEXELS,
        attribution = item.optString("photographer"),
      )
    }
  }
}
