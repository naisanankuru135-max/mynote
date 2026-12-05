package com.mynote.app.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * C-36: Dedicated Wikipedia Sidebar API Client (multi-language REST summary + prefix search + clean citation formatting).
 */
enum class WikiLang(val code: String, val label: String) {
  JA("ja", "日本語"),
  EN("en", "English"),
  SIMPLE("simple", "Simple EN"),
  DE("de", "Deutsch"),
  FR("fr", "Français"),
  ZH("zh", "中文"),
}

data class WikipediaArticleSummary(
  val title: String,
  val extract: String,
  val pageUrl: String,
  val thumbnailUrl: String?,
  val lang: WikiLang,
)

object WikipediaApiClient {

  fun buildMobileArticleUrl(lang: WikiLang, queryOrTitle: String): String {
    val clean = queryOrTitle.trim()
    if (clean.isEmpty()) return "https://${lang.code}.m.wikipedia.org/"
    val encoded = URLEncoder.encode(clean.replace(' ', '_'), "UTF-8").replace("+", "%20")
    return "https://${lang.code}.m.wikipedia.org/wiki/$encoded"
  }

  fun buildMobileSearchUrl(lang: WikiLang, query: String): String {
    val q = query.trim()
    if (q.isEmpty()) return "https://${lang.code}.m.wikipedia.org/"
    val encoded = URLEncoder.encode(q, "UTF-8")
    return "https://${lang.code}.m.wikipedia.org/w/index.php?search=$encoded"
  }

  fun formatCitationExcerpt(title: String, excerpt: String, pageUrl: String): String = buildString {
    if (title.isNotBlank()) appendLine("【Wikipedia: $title】")
    appendLine(excerpt.trim())
    if (pageUrl.isNotBlank()) append("出典: $pageUrl")
  }.trimEnd()

  suspend fun searchTitles(lang: WikiLang, query: String): Result<List<String>> = withContext(Dispatchers.IO) {
    runCatching {
      val q = query.trim()
      if (q.isEmpty()) return@runCatching emptyList()
      val enc = URLEncoder.encode(q, "UTF-8")
      val url = "https://${lang.code}.wikipedia.org/w/api.php?action=opensearch&search=$enc&limit=8&namespace=0&format=json"
      val conn = (URL(url).openConnection() as HttpURLConnection).apply {
        connectTimeout = 7000
        readTimeout = 7000
        setRequestProperty("User-Agent", "MyNoteAndroid/4.0 (educational note-taking client)")
      }
      try {
        val body = conn.inputStream.bufferedReader(Charsets.UTF_8).readText()
        val arr = JSONArray(body)
        val titles = arr.optJSONArray(1) ?: return@runCatching emptyList()
        (0 until titles.length()).mapNotNull { i -> titles.optString(i)?.takeIf { it.isNotBlank() } }
      } finally {
        conn.disconnect()
      }
    }
  }

  suspend fun fetchSummary(lang: WikiLang, title: String): Result<WikipediaArticleSummary> = withContext(Dispatchers.IO) {
    runCatching {
      val enc = URLEncoder.encode(title.trim().replace(' ', '_'), "UTF-8").replace("+", "%20")
      val url = "https://${lang.code}.wikipedia.org/api/rest_v1/page/summary/$enc"
      val conn = (URL(url).openConnection() as HttpURLConnection).apply {
        connectTimeout = 8000
        readTimeout = 8000
        setRequestProperty("User-Agent", "MyNoteAndroid/4.0 (educational note-taking client)")
        setRequestProperty("Accept", "application/json")
      }
      try {
        val body = conn.inputStream.bufferedReader(Charsets.UTF_8).readText()
        val obj = JSONObject(body)
        val resolvedTitle = obj.optString("title", title)
        val extract = obj.optString("extract", "")
        val desktopUrl = obj.optJSONObject("content_urls")?.optJSONObject("mobile")?.optString("page")
          ?.takeIf { it.isNotBlank() }
          ?: buildMobileArticleUrl(lang, resolvedTitle)
        val thumb = obj.optJSONObject("thumbnail")?.optString("source")?.takeIf { it.isNotBlank() }
        WikipediaArticleSummary(
          title = resolvedTitle,
          extract = extract,
          pageUrl = desktopUrl,
          thumbnailUrl = thumb,
          lang = lang,
        )
      } finally {
        conn.disconnect()
      }
    }
  }

  suspend fun downloadImageBytes(imageUrl: String): Result<ByteArray> = withContext(Dispatchers.IO) {
    runCatching {
      val conn = (URL(imageUrl).openConnection() as HttpURLConnection).apply {
        connectTimeout = 10000
        readTimeout = 10000
        setRequestProperty("User-Agent", "MyNoteAndroid/4.0 (educational note-taking client)")
      }
      try {
        conn.inputStream.use { it.readBytes() }
      } finally {
        conn.disconnect()
      }
    }
  }
}
