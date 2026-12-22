package com.mynote.app.data

import android.content.Context
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.font.PDFont
import com.tom_roush.pdfbox.pdmodel.font.PDType0Font
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

data class FontMatchSpec(
  val isSerif: Boolean,
  val isBold: Boolean,
  val normalizedName: String,
)

/**
 * 3-Tier Font Resolution for PDF direct text rewriting:
 * - Tier 1: Keep the original embedded font if it already contains every glyph needed by `newText`.
 * - Tier 2: Match a user-imported `.ttf/.otf` font in `userFontDir` by normalized `/BaseFont` name.
 * - Tier 3: Approximate family (Mincho/Serif vs Gothic/Sans) and weight (Regular bundled in APK
 *           `assets/fonts/`, Bold downloaded on-demand once and cached offline-safe fallback).
 */
object PdfFontResolver {

  private const val BUNDLED_SANS_REGULAR = "fonts/NotoSansJP-Regular.ttf"
  private const val BUNDLED_SERIF_REGULAR = "fonts/NotoSerifJP-Regular.ttf"
  private const val ONDEMAND_SANS_BOLD_NAME = "NotoSansJP-Bold.ttf"
  private const val ONDEMAND_SERIF_BOLD_NAME = "NotoSerifJP-Bold.ttf"

  private const val ONDEMAND_SANS_BOLD_URL =
    "https://fonts.gstatic.com/s/notosansjp/v57/-F6jfjtqLzI2JPCgQBnw7HFyzSD-AsregP8VFPYk75s.ttf"
  private const val ONDEMAND_SERIF_BOLD_URL =
    "https://fonts.gstatic.com/s/notoserifjp/v34/xn71YHs72GKoTvER4Gn3b5eMRtWGkp6o7MjQ2bzWPebA.ttf"

  fun classifyFontFamily(baseFontName: String): FontMatchSpec {
    val stripped = baseFontName.substringAfter('+', baseFontName)
    val cleanLower = stripped.lowercase()
    val normalized = cleanLower.replace(Regex("[^a-z0-9]"), "")

    val isSerif = normalized.contains("serif") ||
      normalized.contains("mincho") ||
      normalized.contains("heiseimin") ||
      normalized.contains("ryumin") ||
      normalized.contains("yumin") ||
      normalized.contains("hiramin") ||
      normalized.contains("kozmin") ||
      normalized.contains("ipam") ||
      normalized.contains("times") ||
      normalized.contains("georgia")

    val isBold = normalized.contains("bold") ||
      normalized.contains("heavy") ||
      normalized.contains("black") ||
      normalized.contains("demi") ||
      normalized.contains("semibold") ||
      Regex("(?:^|[^a-z0-9])w[6-9](?:[^a-z0-9]|$)").containsMatchIn(cleanLower) ||
      cleanLower.endsWith("-b") ||
      cleanLower.endsWith("_b")

    return FontMatchSpec(
      isSerif = isSerif,
      isBold = isBold,
      normalizedName = normalized,
    )
  }

  fun canEncodeAll(font: PDFont?, text: String): Boolean {
    if (font == null) return false
    return try {
      for (ch in text) {
        if (ch == '\n' || ch == '\r' || ch == '\t') continue
        font.encode(ch.toString())
      }
      true
    } catch (_: Exception) {
      false
    }
  }

  fun resolveFont(
    doc: PDDocument,
    originalFont: PDFont?,
    baseFontName: String,
    text: String,
    context: Context?,
    userFontDir: File?,
    cacheMap: MutableMap<String, PDFont>,
  ): PDFont? {
    // Tier 1: Keep original font untouched when all required glyphs exist
    if (originalFont != null && canEncodeAll(originalFont, text)) {
      return originalFont
    }

    val spec = classifyFontFamily(baseFontName)

    // Tier 2: Check user-imported fonts in userFontDir by normalized name match
    if (userFontDir != null && userFontDir.exists() && spec.normalizedName.isNotBlank()) {
      val matchingFile = userFontDir.listFiles()
        ?.firstOrNull { file ->
          file.isFile &&
            (file.extension.equals("ttf", ignoreCase = true) || file.extension.equals("otf", ignoreCase = true)) &&
            file.nameWithoutExtension.lowercase().replace(Regex("[^a-z0-9]"), "").let { fn ->
              fn == spec.normalizedName || fn.contains(spec.normalizedName) || spec.normalizedName.contains(fn)
            }
        }
      if (matchingFile != null) {
        val cacheKey = "user:${matchingFile.absolutePath}"
        cacheMap[cacheKey]?.let { if (canEncodeAll(it, text)) return it }
        runCatching {
          matchingFile.inputStream().use { stream ->
            PDType0Font.load(doc, stream, true)
          }
        }.getOrNull()?.let { loaded ->
          if (canEncodeAll(loaded, text)) {
            cacheMap[cacheKey] = loaded
            return loaded
          }
        }
      }
    }

    // Tier 3: Approximate Gothic/Serif + Weight (Regular bundled, Bold on-demand with Regular fallback)
    if (context != null) {
      if (spec.isBold) {
        val boldFile = ensureOnDemandBoldFont(context, isSerif = spec.isSerif)
        if (boldFile != null && boldFile.exists() && boldFile.length() > 100_000L) {
          val boldKey = "ondemand:${boldFile.name}"
          cacheMap[boldKey]?.let { if (canEncodeAll(it, text)) return it }
          runCatching {
            boldFile.inputStream().use { stream -> PDType0Font.load(doc, stream, true) }
          }.getOrNull()?.let { loaded ->
            if (canEncodeAll(loaded, text)) {
              cacheMap[boldKey] = loaded
              return loaded
            }
          }
        }
      }

      val assetPath = if (spec.isSerif) BUNDLED_SERIF_REGULAR else BUNDLED_SANS_REGULAR
      val assetKey = "asset:$assetPath"
      cacheMap[assetKey]?.let { if (canEncodeAll(it, text)) return it }
      runCatching {
        context.assets.open(assetPath).use { stream ->
          PDType0Font.load(doc, stream, true)
        }
      }.getOrNull()?.let { loaded ->
        cacheMap[assetKey] = loaded
        return loaded
      }
    }

    return originalFont
  }

  private fun ensureOnDemandBoldFont(context: Context, isSerif: Boolean): File? {
    val fileName = if (isSerif) ONDEMAND_SERIF_BOLD_NAME else ONDEMAND_SANS_BOLD_NAME
    val urlStr = if (isSerif) ONDEMAND_SERIF_BOLD_URL else ONDEMAND_SANS_BOLD_URL
    val dir = File(context.filesDir, "mynote/fonts/ondemand")
    dir.mkdirs()
    val target = File(dir, fileName)
    if (target.exists() && target.length() > 100_000L) return target

    val tmp = File.createTempFile("font_", ".part",dir)
    var conn: HttpURLConnection? = null
    return try {
      conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
        requestMethod = "GET"
        connectTimeout = 8_000
        readTimeout = 15_000
      }
      if (conn.responseCode !in 200..299) {
        return null
      }
      conn.inputStream.buffered().use { input ->
        tmp.outputStream().use { out -> val buffer=ByteArray(32768)
          var total=0
          while(true){
            if(Thread.currentThread().isInterrupted)throw java.io.InterruptedIOException()
            val n=input.read(buffer)
            if(n<0)break
            total+=n
            require(total<=32*1024*1024)
            out.write(buffer,0,n)
          } }
      }
      if (tmp.length() > 100_000L) {
        java.nio.file.Files.move(tmp.toPath(),target.toPath(),java.nio.file.StandardCopyOption.ATOMIC_MOVE,java.nio.file.StandardCopyOption.REPLACE_EXISTING)
        target
      } else {
        tmp.delete()
        null
      }
    } catch (_: Exception) {
      if (tmp.exists()) tmp.delete()
      null
    } finally {
      tmp.delete()
      conn?.disconnect()
    }
  }
}
