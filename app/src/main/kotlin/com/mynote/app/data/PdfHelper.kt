package com.mynote.app.data

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import android.graphics.pdf.PdfDocument
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.graphics.createBitmap
import androidx.core.graphics.withSave
import androidx.ink.brush.StockBrushes
import androidx.ink.rendering.android.canvas.CanvasStrokeRenderer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.OutputStream
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Renders imported PDF pages via [PdfRenderer] and exports annotated pages to flattened,
 * size-controlled PDF or PNG files via [PdfDocument] and [CanvasStrokeRenderer].
 */
object PdfHelper {

  private val pdfMutex = Mutex()

  /**
   * Renders a single page from [pdfFile] at [targetWidthPx] into an ARGB [Bitmap].
   */
  suspend fun renderPdfPageBitmap(
    pdfFile: File,
    pdfPageIndex: Int,
    targetWidthPx: Int = 1440,
  ): Bitmap? = withContext(Dispatchers.IO) {
    if (!pdfFile.exists()) return@withContext null
    pdfMutex.withLock {
      try {
        ParcelFileDescriptor.open(pdfFile, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
          PdfRenderer(pfd).use { renderer ->
            if (pdfPageIndex !in 0 until renderer.pageCount) return@withLock null
            renderer.openPage(pdfPageIndex).use { page ->
              val safeWidth = targetWidthPx.coerceIn(480, 2400)
              val aspect = page.height.toFloat() / page.width.coerceAtLeast(1).toFloat()
              val targetHeight = (safeWidth * aspect).roundToInt().coerceAtLeast(1)
              val bitmap = createBitmap(safeWidth, targetHeight)
              bitmap.eraseColor(Color.WHITE)
              page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
              bitmap
            }
          }
        }
      } catch (_: Exception) {
        null
      }
    }
  }

  /**
   * Renders a page (background/PDF + strokes + objects) to an offscreen [Bitmap],
   * useful both for PNG export and Gemini Vision page analysis.
   */
  suspend fun renderPageToBitmap(
    repository: NotebookRepository,
    notebookId: String,
    meta: NotebookMeta,
    page: PageMeta,
    scalePxPerDp: Float = 1.5f,
    includeBackground: Boolean = true,
    includeTapes: Boolean = true,
  ): Bitmap = withContext(Dispatchers.IO) {
    val effectiveScale = minOf(
      scalePxPerDp,
      2400f / page.totalWidthDp.coerceAtLeast(1f),
      3400f / page.totalHeightDp.coerceAtLeast(1f),
    ).coerceAtLeast(0.1f)
    val widthPx = (page.totalWidthDp * effectiveScale).roundToInt().coerceIn(1, 2400)
    val heightPx = (page.totalHeightDp * effectiveScale).roundToInt().coerceIn(1, 3400)
    val bitmap = createBitmap(widthPx, heightPx)
    val canvas = Canvas(bitmap)
    drawPageOntoCanvas(
      canvas = canvas,
      repository = repository,
      notebookId = notebookId,
      meta = meta,
      page = page,
      scalePxPerDp = effectiveScale,
      includeBackground = includeBackground,
      includeTapes = includeTapes,
    )
    bitmap
  }

  /**
   * Exports a single page as PNG.
   */
  suspend fun exportPageToPng(
    repository: NotebookRepository,
    notebookId: String,
    meta: NotebookMeta,
    page: PageMeta,
    outputStream: OutputStream,
    includeBackground: Boolean = true,
    includeTapes: Boolean = true,
  ) = withContext(Dispatchers.IO) {
    val bitmap = renderPageToBitmap(
      repository = repository,
      notebookId = notebookId,
      meta = meta,
      page = page,
      scalePxPerDp = 2.0f,
      includeBackground = includeBackground,
      includeTapes = includeTapes,
    )
    try {
      bitmap.compress(Bitmap.CompressFormat.PNG, 95, outputStream)
    } finally {
      bitmap.recycle()
    }
  }

  /**
   * Exports all pages of a notebook to a flattened PDF with configurable JPEG compression
   * (preventing the multi-megabyte bloat reported in StarNote).
   */
  suspend fun exportNotebookToPdf(
    repository: NotebookRepository,
    document: NotebookDocument,
    outputStream: OutputStream,
    includeBackground: Boolean = true,
    includeTapes: Boolean = true,
    jpegQuality: Int = 82,
  ) = withContext(Dispatchers.IO) {
    val pdfDoc = PdfDocument()
    try {
      val exportScale = (2.0f * (jpegQuality.coerceIn(40, 100) / 100f)).coerceIn(1.0f, 2.2f)
      val bitmapPaint = Paint(Paint.FILTER_BITMAP_FLAG)
      document.pages.forEachIndexed { index, page ->
        val pageWidthPt = page.totalWidthDp.roundToInt().coerceAtLeast(200)
        val pageHeightPt = page.totalHeightDp.roundToInt().coerceAtLeast(200)
        val pageInfo = PdfDocument.PageInfo.Builder(pageWidthPt, pageHeightPt, index + 1).create()
        val pdfPage = pdfDoc.startPage(pageInfo)

        val pageBitmap = renderPageToBitmap(
          repository = repository,
          notebookId = document.meta.id,
          meta = document.meta,
          page = page,
          scalePxPerDp = exportScale,
          includeBackground = includeBackground,
          includeTapes = includeTapes,
        )
        try {
          pdfPage.canvas.drawBitmap(
            pageBitmap,
            null,
            RectF(0f, 0f, pageWidthPt.toFloat(), pageHeightPt.toFloat()),
            bitmapPaint,
          )
        } finally {
          pageBitmap.recycle()
        }
        pdfDoc.finishPage(pdfPage)
      }
      pdfDoc.writeTo(outputStream)
    } finally {
      pdfDoc.close()
    }
  }

  private suspend fun drawPageOntoCanvas(
    canvas: Canvas,
    repository: NotebookRepository,
    notebookId: String,
    meta: NotebookMeta,
    page: PageMeta,
    scalePxPerDp: Float,
    includeBackground: Boolean,
    includeTapes: Boolean,
  ) {
    val wPx = page.totalWidthDp * scalePxPerDp
    val hPx = page.totalHeightDp * scalePxPerDp
    val isDarkBg = includeBackground && meta.template.isDark

    canvas.drawColor(if (isDarkBg) Color.rgb(29, 32, 38) else Color.WHITE)

    if (includeBackground) {
      val pdfIdx = page.pdfPageIndex
      if (meta.hasPdf && pdfIdx != null) {
        val pdfFile = repository.getPdfFile(notebookId)
        val pdfBmp = renderPdfPageBitmap(pdfFile, pdfIdx, (page.widthDp * scalePxPerDp).roundToInt())
        if (pdfBmp != null) {
          val left = page.margin.leftDp * scalePxPerDp
          val top = page.margin.topDp * scalePxPerDp
          val dst = RectF(left, top, left + page.widthDp * scalePxPerDp, top + page.heightDp * scalePxPerDp)
          canvas.drawBitmap(pdfBmp, null, dst, Paint(Paint.FILTER_BITMAP_FLAG))
          pdfBmp.recycle()
        }
      } else {
        drawTemplateLines(canvas, meta.template, wPx, hPx, scalePxPerDp)
      }
    }

    val renderer = CanvasStrokeRenderer.create()
    val strokeMatrix = Matrix().apply { setScale(scalePxPerDp, scalePxPerDp) }
    val multiplyPaint = Paint().apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.MULTIPLY) }

    for (layer in page.layers) {
      if (!layer.isVisible) continue
      val strokes = repository.loadLayerStrokes(notebookId, page.id, layer.id)
      if (strokes.isEmpty()) continue
      val layerAlpha = (layer.opacity * 255).roundToInt().coerceIn(0, 255)
      val saveCount = canvas.saveLayerAlpha(0f, 0f, wPx, hPx, layerAlpha)
      try {
        for (item in strokes) {
          val useMultiply = item.stroke.brush.family == StockBrushes.highlighter() && !isDarkBg
          if (useMultiply) {
            val hiSave = canvas.saveLayer(0f, 0f, wPx, hPx, multiplyPaint)
            try {
              canvas.withSave {
                concat(strokeMatrix)
                renderer.draw(canvas = this, stroke = item.stroke, strokeToScreenTransform = strokeMatrix)
              }
            } finally {
              canvas.restoreToCount(hiSave)
            }
          } else {
            canvas.withSave {
              concat(strokeMatrix)
              renderer.draw(canvas = this, stroke = item.stroke, strokeToScreenTransform = strokeMatrix)
            }
          }
        }
      } finally {
        canvas.restoreToCount(saveCount)
      }
    }

    val objects = repository.loadPageObjects(notebookId, page.id)
    drawPageObjects(canvas, objects, scalePxPerDp, includeTapes)
  }

  private fun drawTemplateLines(
    canvas: Canvas,
    template: PaperTemplate,
    wPx: Float,
    hPx: Float,
    scale: Float,
  ) {
    if (template == PaperTemplate.BLANK) return
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = if (template.isDark) Color.rgb(51, 57, 68) else Color.rgb(213, 220, 228)
      strokeWidth = 1f * scale.coerceIn(0.8f, 1.8f)
    }
    val step = 24f * scale
    when (template) {
      PaperTemplate.GRID, PaperTemplate.DARK_GRID -> {
        var x = step
        while (x < wPx) {
          canvas.drawLine(x, 0f, x, hPx, paint)
          x += step
        }
        var y = step
        while (y < hPx) {
          canvas.drawLine(0f, y, wPx, y, paint)
          y += step
        }
      }
      PaperTemplate.RULED, PaperTemplate.CORNELL -> {
        var y = 84f * scale
        while (y < hPx - 40f * scale) {
          canvas.drawLine(0f, y, wPx, y, paint)
          y += 28f * scale
        }
        if (template == PaperTemplate.CORNELL) {
          val accent = Paint(paint).apply { color = Color.rgb(229, 138, 148) }
          canvas.drawLine(210f * scale, 0f, 210f * scale, hPx, accent)
        }
      }
      PaperTemplate.DOT -> {
        var x = step
        while (x < wPx) {
          var y = step
          while (y < hPx) {
            canvas.drawCircle(x, y, 1.4f * scale, paint)
            y += step
          }
          x += step
        }
      }
      PaperTemplate.BLANK -> Unit
    }
  }

  private fun drawPageObjects(
    canvas: Canvas,
    objects: PageObjects,
    scale: Float,
    includeTapes: Boolean,
  ) {
    // Shapes
    for (s in objects.shapes) {
      val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = s.fillColorHex.toInt()
        alpha = (s.fillAlpha * 255).roundToInt().coerceIn(0, 255)
      }
      val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = s.strokeColorHex.toInt()
        strokeWidth = s.strokeWidthDp * scale
        strokeCap = Paint.Cap.ROUND
      }
      val x1 = s.x1 * scale
      val y1 = s.y1 * scale
      val x2 = s.x2 * scale
      val y2 = s.y2 * scale
      when (s.type) {
        ShapeType.LINE -> canvas.drawLine(x1, y1, x2, y2, strokePaint)
        ShapeType.RECTANGLE -> {
          val rect = RectF(minOf(x1, x2), minOf(y1, y2), maxOf(x1, x2), maxOf(y1, y2))
          canvas.drawRect(rect, fillPaint)
          canvas.drawRect(rect, strokePaint)
        }
        ShapeType.CIRCLE -> {
          val rect = RectF(minOf(x1, x2), minOf(y1, y2), maxOf(x1, x2), maxOf(y1, y2))
          canvas.drawOval(rect, fillPaint)
          canvas.drawOval(rect, strokePaint)
        }
        ShapeType.ARROW -> {
          canvas.drawLine(x1, y1, x2, y2, strokePaint)
          val angle = atan2((y2 - y1).toDouble(), (x2 - x1).toDouble())
          val headLen = 14f * scale
          val p = Path().apply {
            moveTo(x2, y2)
            lineTo((x2 - headLen * cos(angle - 0.45)).toFloat(), (y2 - headLen * sin(angle - 0.45)).toFloat())
            moveTo(x2, y2)
            lineTo((x2 - headLen * cos(angle + 0.45)).toFloat(), (y2 - headLen * sin(angle + 0.45)).toFloat())
          }
          canvas.drawPath(p, strokePaint)
        }
      }
    }

    // Tables
    for (tbl in objects.tables) {
      val cw = tbl.cellWidthDp * scale
      val ch = tbl.cellHeightDp * scale
      val x0 = tbl.x * scale
      val y0 = tbl.y * scale
      val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = tbl.borderColorHex.toInt()
        strokeWidth = 1.5f * scale
      }
      val headerPaint = Paint().apply {
        style = Paint.Style.FILL
        color = tbl.headerColorHex.toInt()
      }
      val cellTextPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(26, 28, 30)
        textSize = 13f * scale
      }
      for (r in 0 until tbl.rows) {
        for (c in 0 until tbl.cols) {
          val rect = RectF(x0 + c * cw, y0 + r * ch, x0 + (c + 1) * cw, y0 + (r + 1) * ch)
          if (r == 0) canvas.drawRect(rect, headerPaint)
          canvas.drawRect(rect, borderPaint)
          val txt = tbl.cells.getOrNull(r * tbl.cols + c).orEmpty()
          if (txt.isNotEmpty()) {
            canvas.withSave {
              clipRect(rect)
              translate(rect.left + 6f * scale, rect.top + 6f * scale)
              val layout = StaticLayout.Builder.obtain(txt, 0, txt.length, cellTextPaint, (cw - 12f * scale).roundToInt().coerceAtLeast(10)).build()
              layout.draw(this)
            }
          }
        }
      }
    }

    // Text Boxes
    for (tb in objects.textBoxes) {
      val tp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = tb.textColorHex.toInt()
        textSize = tb.fontSizeSp * scale
      }
      val w = (tb.widthDp * scale).roundToInt().coerceAtLeast(40)
      val layout = StaticLayout.Builder.obtain(tb.text, 0, tb.text.length, tp, w).build()
      if ((tb.backgroundColorHex ushr 24) > 0) {
        val bgPaint = Paint().apply { color = tb.backgroundColorHex.toInt() }
        canvas.drawRect(
          tb.x * scale - 4f * scale,
          tb.y * scale - 4f * scale,
          tb.x * scale + w + 4f * scale,
          tb.y * scale + layout.height + 4f * scale,
          bgPaint,
        )
      }
      canvas.withSave {
        translate(tb.x * scale, tb.y * scale)
        layout.draw(this)
      }
    }

    // Sticky Notes
    for (sn in objects.stickyNotes) {
      val cardWidthPx = (if (sn.isExpanded) 220f else 150f) * scale
      val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(30, 30, 30)
        textSize = 12f * scale
        isFakeBoldText = true
      }
      val bodyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(33, 33, 33)
        textSize = 11f * scale
      }
      val bodyTextWidth = (cardWidthPx - 20f * scale).roundToInt().coerceAtLeast(40)
      val bodyLayout = if (sn.isExpanded && sn.body.isNotBlank()) {
        StaticLayout.Builder.obtain(sn.body, 0, sn.body.length, bodyPaint, bodyTextWidth).build()
      } else {
        null
      }
      val cardHeightPx = if (bodyLayout != null) {
        maxOf(64f * scale, 36f * scale + bodyLayout.height + 12f * scale)
      } else {
        42f * scale
      }
      val rect = RectF(sn.x * scale, sn.y * scale, sn.x * scale + cardWidthPx, sn.y * scale + cardHeightPx)
      val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = sn.colorHex.toInt() }
      val border = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = Color.argb(90, 0, 0, 0)
        strokeWidth = 1f * scale
      }
      canvas.drawRoundRect(rect, 8f * scale, 8f * scale, bg)
      canvas.drawRoundRect(rect, 8f * scale, 8f * scale, border)
      canvas.withSave {
        clipRect(rect)
        drawText(sn.title.take(24), rect.left + 10f * scale, rect.top + 22f * scale, titlePaint)
        if (bodyLayout != null) {
          translate(rect.left + 10f * scale, rect.top + 32f * scale)
          bodyLayout.draw(this)
        }
      }
    }

    // Memorization Tapes
    if (includeTapes) {
      for (tape in objects.tapes) {
        if (tape.isRevealed) continue
        val rect = RectF(
          tape.x * scale,
          tape.y * scale,
          (tape.x + tape.widthDp) * scale,
          (tape.y + tape.heightDp) * scale,
        )
        val tapePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = tape.colorHex.toInt() }
        canvas.drawRoundRect(rect, 6f * scale, 6f * scale, tapePaint)
      }
    }
  }
}
