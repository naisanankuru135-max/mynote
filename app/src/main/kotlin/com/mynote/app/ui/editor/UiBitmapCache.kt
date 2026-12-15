package com.mynote.app.ui.editor

import android.content.ComponentCallbacks2
import android.graphics.Typeface
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.font.FontFamily
import com.mynote.app.data.BackgroundDecorRenderer
import com.mynote.app.data.SvgRenderer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Process-wide LRU cache + off-main-thread IO loaders for raster images, SVGs,
 * and custom text-box [FontFamily] instances so Composables never block the UI thread.
 */
object UiBitmapCache {

  private val bitmapCache = object : LruCache<String, ImageBitmap>(com.mynote.app.data.displayCacheBytes()) {
    override fun sizeOf(key: String, value: ImageBitmap): Int =
      (value.width * value.height * 4).coerceAtLeast(1024)
  }

  private val fontCache = object : LruCache<String, FontFamily>(32) {}

  fun getCached(key: String): ImageBitmap? = bitmapCache.get(key)

  fun clearAll() {
    bitmapCache.evictAll()
  }

  @Suppress("DEPRECATION")
  fun trimMemory(level: Int) {
    if (level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW ||
      level == ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN
    ) {
      clearAll()
    }
  }

  suspend fun loadFileBitmap(file: File): ImageBitmap? = loadFileBitmap(file, 2048)

  suspend fun loadFileBitmap(file: File, maxEdge: Int): ImageBitmap? {
    if (!file.exists()) return null
    val key = "file:${file.absolutePath}:${file.lastModified()}" + if (maxEdge == 2048) "" else ":$maxEdge"
    bitmapCache.get(key)?.let { return it }
    return withContext(Dispatchers.IO) {
      bitmapCache.get(key)?.let { return@withContext it }
      val decoded = BackgroundDecorRenderer.decodeSampledBitmap(file, maxEdge)?.asImageBitmap()
        ?: return@withContext null
      bitmapCache.put(key, decoded)
      decoded
    }
  }

  suspend fun loadByteArrayBitmap(key: String, bytes: ByteArray): ImageBitmap? {
    if (bytes.isEmpty()) return null
    bitmapCache.get(key)?.let { return it }
    return withContext(Dispatchers.IO) {
      bitmapCache.get(key)?.let { return@withContext it }
      val decoded = BackgroundDecorRenderer.decodeSampledBitmap(bytes, 2048)?.asImageBitmap()
        ?: return@withContext null
      bitmapCache.put(key, decoded)
      decoded
    }
  }

  suspend fun loadSvgFileBitmap(file: File, widthPx: Int, heightPx: Int): ImageBitmap? {
    if (!file.exists()) return null
    val safeW = widthPx.coerceIn(32, 1200)
    val safeH = heightPx.coerceIn(32, 1200)
    val key = "svgfile:${file.absolutePath}:${file.lastModified()}:${safeW}x$safeH"
    bitmapCache.get(key)?.let { return it }
    return withContext(Dispatchers.IO) {
      bitmapCache.get(key)?.let { return@withContext it }
      val svg = runCatching { file.readText() }.getOrNull()?.takeIf { it.isNotBlank() }
        ?: return@withContext null
      val rendered = runCatching {
        SvgRenderer.renderToBitmap(svgContent = svg, widthPx = safeW, heightPx = safeH).asImageBitmap()
      }.getOrNull() ?: return@withContext null
      bitmapCache.put(key, rendered)
      rendered
    }
  }

  suspend fun loadSvgContentBitmap(
    cacheKey: String,
    svgContent: String,
    widthPx: Int,
    heightPx: Int,
  ): ImageBitmap? {
    if (svgContent.isBlank()) return null
    val safeW = widthPx.coerceIn(32, 1200)
    val safeH = heightPx.coerceIn(32, 1200)
    val key = "svgstr:$cacheKey:${safeW}x$safeH"
    bitmapCache.get(key)?.let { return it }
    return withContext(Dispatchers.IO) {
      bitmapCache.get(key)?.let { return@withContext it }
      val rendered = runCatching {
        SvgRenderer.renderToBitmap(svgContent = svgContent, widthPx = safeW, heightPx = safeH).asImageBitmap()
      }.getOrNull() ?: return@withContext null
      bitmapCache.put(key, rendered)
      rendered
    }
  }

  suspend fun loadFontFamily(fontFile: File?): FontFamily? {
    if (fontFile == null || !fontFile.exists()) return null
    val key = "font:${fontFile.absolutePath}:${fontFile.lastModified()}"
    fontCache.get(key)?.let { return it }
    return withContext(Dispatchers.IO) {
      fontCache.get(key)?.let { return@withContext it }
      val ff = runCatching { FontFamily(Typeface.createFromFile(fontFile)) }.getOrNull()
        ?: return@withContext null
      fontCache.put(key, ff)
      ff
    }
  }
}
