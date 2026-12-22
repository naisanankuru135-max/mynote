package com.mynote.app.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * G-26: Full Web Clipper — fetches a web page, strips scripts/styles/nav/footer/ads,
 * extracts readable article title + structured paragraphs, and renders a clean paginated PDF ready for handwriting.
 */
object WebClipperManager {

  data class ClippedArticle(
    val url: String,
    val title: String,
    val paragraphs: List<String>,
  )

  fun extractReadableArticle(url: String, rawHtml: String): ClippedArticle {
    val titleMatch = Regex("(?is)<title[^>]*>(.*?)</title>").find(rawHtml)
    val rawTitle = decodeEntities(titleMatch?.groupValues?.getOrNull(1).orEmpty().trim())
      .ifBlank { url.removePrefix("https://").removePrefix("http://").substringBefore('/') }

    // Prefer <article> or <main> body if available to eliminate sidebars/ads cleanly
    val primaryHtml = Regex("(?is)<article\\b[^>]*>(.*?)</article>").find(rawHtml)?.groupValues?.get(1)
      ?: Regex("(?is)<main\\b[^>]*>(.*?)</main>").find(rawHtml)?.groupValues?.get(1)
      ?: Regex("(?is)<body\\b[^>]*>(.*?)</body>").find(rawHtml)?.groupValues?.get(1)
      ?: rawHtml

    var clean = primaryHtml
      .replace(Regex("(?is)<script\\b[^>]*>.*?</script>"), " ")
      .replace(Regex("(?is)<style\\b[^>]*>.*?</style>"), " ")
      .replace(Regex("(?is)<nav\\b[^>]*>.*?</nav>"), " ")
      .replace(Regex("(?is)<header\\b[^>]*>.*?</header>"), " ")
      .replace(Regex("(?is)<footer\\b[^>]*>.*?</footer>"), " ")
      .replace(Regex("(?is)<aside\\b[^>]*>.*?</aside>"), " ")
      .replace(Regex("(?is)<form\\b[^>]*>.*?</form>"), " ")
      .replace(Regex("(?is)<!--.*?-->"), " ")
      .replace(Regex("(?is)<br\\s*/?>"), "\n")
      .replace(Regex("(?is)</(p|h1|h2|h3|h4|h5|h6|li|blockquote|pre|tr|div)>"), "\n")
      .replace(Regex("<[^>]+>"), "")

    clean = decodeEntities(clean)
    val paragraphs = clean.lines()
      .map { it.trim().replace(Regex("\\s{2,}"), " ") }
      .filter { it.length >= 2 }
      .distinct()

    return ClippedArticle(
      url = url,
      title = rawTitle,
      paragraphs = paragraphs,
    )
  }

  suspend fun fetchAndClipToPdf(
    urlString: String,
    outPdfFile: File,
  ): Result<Pair<ClippedArticle, Int>> = withContext(Dispatchers.IO) {
    runCatching {
      val normalized = urlString.trim().let {
        if (it.startsWith("http://") || it.startsWith("https://")) it else "https://$it"
      }
      val conn = (URL(normalized).openConnection() as HttpURLConnection).apply {
        requestMethod = "GET"
        connectTimeout = 15_000
        readTimeout = 20_000
        instanceFollowRedirects = true
        setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 15; Tablet) MyNoteWebClipper/3.5")
      }
      val html = try {
        val code = conn.responseCode
        require(code in 200..299) { "HTTP $code エラー" }
        conn.inputStream.use { it.limitedBytes(8*1024*1024).decodeToString() }
      } finally {
        conn.disconnect()
      }
      val article = extractReadableArticle(normalized, html)
      val sections = listOf(
        OfficeAndEpubConverter.ExtractedSection(
          heading = article.title,
          bodyParagraphs = listOf("Source: ${article.url}", "参照日 ${java.time.LocalDate.now()} ・ 本文のみ（画像とリンク先は未取得）", "") + article.paragraphs,
        ),
      )
      val pageCount = OfficeAndEpubConverter.convertSectionsToPdf(sections, outPdfFile, landscapeSlides = false)
      article to pageCount
    }
  }

  private fun decodeEntities(s: String): String =
    s.replace("&nbsp;", " ")
      .replace("&amp;", "&")
      .replace("&lt;", "<")
      .replace("&gt;", ">")
      .replace("&quot;", "\"")
      .replace("&#39;", "'")
}
