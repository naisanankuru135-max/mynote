package com.mynote.app.data

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.RectF
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.util.LruCache
import androidx.core.graphics.withSave
import java.io.File
import kotlin.math.roundToInt

/**
 * Shared Canvas renderer for Layer 3 Background Decorations (SVG line-art, stickers, photos,
 * and text watermarks) used identically by both [PaperBackgroundCanvas] and [PdfHelper].
 */
object BackgroundDecorRenderer {

  private val bitmapCache = object : LruCache<String, Bitmap>(12 * 1024 * 1024) {
    override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount
  }

  fun clearBitmapCache() = bitmapCache.evictAll()

  fun decodeSampledBitmap(file: File, maxEdgePx: Int = 2048): Bitmap? {
    if (!file.exists()) return null
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(file.absolutePath, bounds)
    val sample = computeInSampleSize(bounds.outWidth, bounds.outHeight, maxEdgePx)
    val opts = BitmapFactory.Options().apply { inSampleSize = sample }
    return runCatching { BitmapFactory.decodeFile(file.absolutePath, opts) }.getOrNull()
  }

  fun decodeSampledBitmap(bytes: ByteArray, maxEdgePx: Int = 2048): Bitmap? {
    if (bytes.isEmpty()) return null
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    val sample = computeInSampleSize(bounds.outWidth, bounds.outHeight, maxEdgePx)
    val opts = BitmapFactory.Options().apply { inSampleSize = sample }
    return runCatching { BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts) }.getOrNull()
  }

  private fun computeInSampleSize(rawWidth: Int, rawHeight: Int, maxEdgePx: Int): Int {
    if (rawWidth <= 0 || rawHeight <= 0 || maxEdgePx <= 0) return 1
    var inSampleSize = 1
    while ((rawWidth / inSampleSize) > maxEdgePx || (rawHeight / inSampleSize) > maxEdgePx) {
      inSampleSize *= 2
    }
    return inSampleSize.coerceAtLeast(1)
  }

  private fun loadCachedBitmap(file: File): Bitmap? {
    if (!file.exists()) return null
    val key = "${file.absolutePath}:${file.lastModified()}"
    bitmapCache.get(key)?.takeIf { !it.isRecycled }?.let { return it }
    val decoded = decodeSampledBitmap(file, 2048) ?: return null
    bitmapCache.put(key, decoded)
    return decoded
  }

  fun drawToCanvas(
    canvas: Canvas,
    decors: List<BackgroundDecorItem>,
    scalePxPerDp: Float,
    resolveMediaFile: ((String) -> File)?,
    offsetX: Float = 0f,
    offsetY: Float = 0f,
    pageBoundsPx: RectF? = null,
  ) {
    if (decors.isEmpty()) return
    for (decor in decors) {
      val dst = RectF(
        offsetX + decor.x * scalePxPerDp,
        offsetY + decor.y * scalePxPerDp,
        offsetX + (decor.x + decor.widthDp) * scalePxPerDp,
        offsetY + (decor.y + decor.heightDp) * scalePxPerDp,
      )
      canvas.withSave {
        if (decor.clipToPageBounds && pageBoundsPx != null) {
          clipRect(pageBoundsPx)
        }
        if (decor.rotationDegrees != 0f) {
          rotate(decor.rotationDegrees, dst.centerX(), dst.centerY())
        }
        val alphaInt = (decor.opacity.coerceIn(0.05f, 1f) * 255f).roundToInt().coerceIn(10, 255)
        val tintColorInt = decor.tintColorHex.toInt()
        val wmText = decor.textWatermark

        when {
          !wmText.isNullOrBlank() -> {
            val baseR = Color.red(tintColorInt)
            val baseG = Color.green(tintColorInt)
            val baseB = Color.blue(tintColorInt)
            val tp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
              color = Color.argb(alphaInt, baseR, baseG, baseB)
              textSize = (decor.heightDp * 0.28f * scalePxPerDp).coerceIn(12f, 220f)
              isFakeBoldText = true
            }
            val layout = StaticLayout.Builder.obtain(
              wmText,
              0,
              wmText.length,
              tp,
              dst.width().roundToInt().coerceAtLeast(40),
            )
              .setAlignment(Layout.Alignment.ALIGN_CENTER)
              .build()
            translate(dst.left, dst.centerY() - layout.height / 2f)
            layout.draw(this)
          }

          decor.svgContent.isNotBlank() -> {
            val layerPaint = Paint().apply {
              alpha = alphaInt
              if (decor.useTint) {
                colorFilter = PorterDuffColorFilter(tintColorInt, PorterDuff.Mode.SRC_IN)
              }
            }
            val saveCount = saveLayer(dst, layerPaint)
            try {
              SvgRenderer.renderToCanvas(this, decor.svgContent, dst)
            } finally {
              restoreToCount(saveCount)
            }
          }

          !decor.fileName.isNullOrBlank() && resolveMediaFile != null -> {
            val file = resolveMediaFile(decor.fileName)
            val bmp = loadCachedBitmap(file)
            if (bmp != null) {
              val paint = Paint(Paint.FILTER_BITMAP_FLAG).apply {
                alpha = alphaInt
                if (decor.useTint) {
                  colorFilter = PorterDuffColorFilter(tintColorInt, PorterDuff.Mode.SRC_IN)
                }
              }
              drawBitmap(bmp, null, dst, paint)
            }
          }
        }
      }
    }
  }
}
