package com.mynote.app.data

import android.graphics.*
import android.util.JsonReader
import androidx.ink.storage.decode
import androidx.ink.strokes.StrokeInput
import androidx.ink.strokes.StrokeInputBatch
import java.io.File
import java.io.FilterInputStream
import java.io.InputStreamReader
import java.util.Base64
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json
import kotlin.math.roundToInt

/** Read-only shelf renderer. No editor, native stroke meshes, full document or export canvas. */
internal class ShelfPreview(private val repository: NotebookRepository) {
  private val gate = Mutex()
  private val cache = object : android.util.LruCache<String, Bitmap>(2 * 1024 * 1024) {
    override fun sizeOf(key: String, value: Bitmap) = value.allocationByteCount
  }
  private val json = Json { ignoreUnknownKeys = true }
  private val edge = 288

  suspend fun load(meta: NotebookMeta): Bitmap? {
    if (meta.isLocked || meta.deletedAtMs != null || meta.coverStyle != CoverStyle.FIRST_PAGE_THUMBNAIL) return null
    val key = "${meta.id}:${meta.updatedAtMs}:${meta.previewPageId ?: meta.pageIds.firstOrNull()}"
    cache.get(key)?.let { return it }
    delay(180) // avoid even opening files when a card scrolls past
    WritingLoad.awaitIdle()
    return withContext(Dispatchers.IO) {
      gate.withLock {
        WritingLoad.awaitIdle()
        cache.get(key)?.let { return@withLock it }
        val runtime = Runtime.getRuntime()
        if (runtime.maxMemory() - runtime.totalMemory() + runtime.freeMemory() < 24L * 1024 * 1024) {
          cache.evictAll()
          return@withLock null
        }
        try {
          render(meta)?.also { ensureActive(); cache.put(key, it) }
        } catch (cancel: CancellationException) {
          throw cancel
        } catch (_: OutOfMemoryError) {
          cache.evictAll()
          null
        } catch (_: LinkageError) {
          null // native Ink unavailable
        } catch (_: Exception) {
          null // missing, malformed or concurrently replaced files
        }
      }
    }
  }

  // Stop as soon as the first page is complete, including for books with thousands of pages.
  private fun firstPage(input: JsonReader, index:Int): PageMeta? = with(input) {
    beginObject()
    while (hasNext()) {
      if (nextName() != "pages") { skipValue(); continue }
      beginArray()
      repeat(index){if(hasNext()) skipValue() else return null}
      if (!hasNext()) return null
      var page = PageMeta(layers = emptyList())
      val layers = mutableListOf<LayerMeta>()
      beginObject()
      while (hasNext()) when (nextName()) {
        "id" -> page = page.copy(id = nextString())
        "widthDp" -> page = page.copy(widthDp = nextDouble().toFloat())
        "heightDp" -> page = page.copy(heightDp = nextDouble().toFloat())
        "showTemplateLines" -> page = page.copy(showTemplateLines = nextBoolean())
        "templateOverride" -> page = page.copy(templateOverride = PaperTemplate.valueOf(nextString()))
        "backgroundColorHex" -> page = page.copy(backgroundColorHex = nextLong())
        "rotationDegrees" -> page = page.copy(rotationDegrees = nextInt())
        "pdfPageIndex" -> page = page.copy(pdfPageIndex = nextInt())
        "pdfSourceFileName" -> page = page.copy(pdfSourceFileName = nextString())
        "layers" -> {
          beginArray()
          while (hasNext()) {
            if (layers.size >= 24) return null
            var layer = LayerMeta(name = "")
            beginObject()
            while (hasNext()) when (nextName()) {
              "id" -> layer = layer.copy(id = nextString())
              "isVisible" -> layer = layer.copy(isVisible = nextBoolean())
              "opacity" -> layer = layer.copy(opacity = nextDouble().toFloat())
              else -> skipValue()
            }
            endObject()
            layers += layer
          }
          endArray()
        }
        else -> skipValue()
      }
      endObject()
      return page.copy(layers = layers)
    }
    null
  }

  private fun document(input: JsonReader, meta: NotebookMeta): Bitmap? = with(input) {
    beginObject()
    val bitmap = Bitmap.createBitmap(220, edge, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    canvas.drawColor(meta.paperBackgroundColorHex.toInt())
    var hasMeta = false
    while (hasNext()) {
      when (nextName()) {
        "meta" -> { hasMeta = true; skipValue(); continue }
        "documentBlocks" -> beginArray()
        else -> { skipValue(); continue }
      }
      val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = 10f
        color = if (Color.luminance(meta.paperBackgroundColorHex.toInt()) < .4f) Color.WHITE else Color.DKGRAY
      }
      var y = 20f
      while (hasNext() && y < edge) {
        beginObject()
        while (hasNext()) {
          if (nextName() != "text") { skipValue(); continue }
          for (line in nextString().take(400).chunked(20)) {
            canvas.drawText(line, 10f, y, paint)
            y += 14f
            if (y >= edge) break
          }
        }
        endObject()
      }
      return bitmap
    }
    endObject()
    // Empty documents can omit the default empty block list.
    bitmap.takeIf { hasMeta }
  }

  private suspend fun render(meta: NotebookMeta): Bitmap? {
    val dir = repository.getNotebookDir(meta.id)
    val manifest = File(dir, "meta.json")
    if (manifest.length() !in 1L..(16L shl 20)) return null
    val page = previewReader(manifest).use {
      if (meta.mode == NotebookMode.DOCUMENT) return document(it, meta)
      firstPage(it,meta.pageIds.indexOf(meta.previewPageId).coerceAtLeast(0))
    } ?: return null
    if (page.id != (meta.previewPageId?.takeIf{it in meta.pageIds} ?: meta.pageIds.firstOrNull()) || !safeName(page.id)) return null
    val folder = File(dir, "pages/${page.id}")
    val objectsFile = File(folder, "objects.json")
    if (objectsFile.length() > 256 * 1024) return null
    val objects = if (objectsFile.isFile) json.decodeFromString<PageObjects>(objectsFile.readText()) else PageObjects()
    // Never expose original PDF text under a redaction.
    if (objects.pdfTextEdits.isNotEmpty()) return null
    val w = page.totalWidthDp
    val h = page.totalHeightDp
    if (w !in 1f..50000f || h !in 1f..50000f) return null
    val scale = edge / maxOf(w, h)
    val bitmap = Bitmap.createBitmap((w * scale).roundToInt().coerceIn(1, edge),
      (h * scale).roundToInt().coerceIn(1, edge), Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val bg = (page.backgroundColorHex ?: meta.paperBackgroundColorHex).toInt()
    canvas.drawColor(bg)
    val dark = PdfHelper.isColorDark(bg)
    // Paper and template lines are a complete preview even before the first stroke.
    var drawn = page.pdfPageIndex == null
    val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    page.pdfPageIndex?.let { index ->
      val file = page.pdfSourceFileName?.takeIf { it.isNotBlank() }?.let { repository.getPdfSourceFile(meta.id, it) }
        ?: repository.getPdfFile(meta.id)
      drawn = PdfHelper.renderShelfPdf(file, index, page.rotationDegrees, bitmap)
    }
    canvas.scale(scale, scale)
    if (page.pdfPageIndex == null && page.showTemplateLines && maxOf(w, h) <= 3000f) {
      PdfHelper.drawTemplateLines(canvas, page.templateOverride ?: meta.template, dark, w, h, 1f)
    }
    for (image in objects.images.take(3)) {
      if (image.isSvg || image.cropPolygon.isNotEmpty() || !safeName(image.fileName)) continue
      val file = repository.resolveMediaFile(meta.id, image.fileName)
      if (!file.isFile) continue
      val sample = BackgroundDecorRenderer.decodeSampledBitmap(file, edge) ?: continue
      canvas.save()
      canvas.rotate(image.rotationDegrees, image.x + image.widthDp / 2, image.y + image.heightDp / 2)
      paint.alpha = (image.opacity * 255).toInt().coerceIn(0, 255)
      canvas.drawBitmap(sample, null, RectF(image.x, image.y, image.x + image.widthDp, image.y + image.heightDp), paint)
      canvas.restore()
      drawn = true
    }
    val details = PageObjects(
      shapes = objects.shapes.take(80),
      tables = objects.tables.take(4).filter { it.rows in 1..40 && it.cols in 1..30 },
      textBoxes = objects.textBoxes.take(32).map { it.copy(text = it.text.take(320),
        widthDp = it.widthDp.coerceIn(1f, 3000f), fontSizeSp = it.fontSizeSp.coerceIn(1f, 120f)) },
      pdfHighlights = objects.pdfHighlights.take(80),
      stickyNotes = objects.stickyNotes.take(12).map { it.copy(title = it.title.take(48), body = it.body.take(200)) },
    )
    if (details != PageObjects()) {
      PdfHelper.drawUnderInkObjects(canvas, details, 1f, dark, null, null)
      drawn = true
    }
    var remaining = 1800
    for (layer in page.layers) {
      currentCoroutineContext().ensureActive()
      if (!layer.isVisible || layer.opacity <= 0f || !safeName(layer.id) || remaining <= 0) continue
      val file = File(folder, "layers/${layer.id}.json")
      if (!file.isFile) continue
      val count = drawInk(canvas, file, layer.opacity, remaining)
      drawn = drawn || count > 0
      remaining -= count
    }
    if (details.stickyNotes.isNotEmpty()) PdfHelper.drawOverInkObjects(canvas, details, 1f, false)
    for (tape in objects.tapes) {
      paint.color = tape.colorHex.toInt()
      paint.alpha = 255
      canvas.drawRect(tape.x, tape.y, tape.x + tape.widthDp, tape.y + tape.heightDp, paint)
      drawn = true
    }
    return bitmap.takeIf { drawn }
  }

  // Render input polylines directly, then release each batch. Do not build Ink shapes for thumbnails.
  private suspend fun drawInk(canvas: Canvas, file: File, opacity: Float, limit: Int): Int {
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND }
    val path = Path()
    var count = 0
    var samples = 0
    val job = currentCoroutineContext()
    previewReader(file).use { reader ->
      with(reader) {
        beginObject()
        while (hasNext()) {
          if (nextName() != "strokes") { skipValue(); continue }
          beginArray()
          while (hasNext() && count < limit && samples < 40000) {
            job.ensureActive()
            if (count % 32 == 0) WritingLoad.awaitIdle()
            var data = ""
            var color = 0L
            var width = 1f
            beginObject()
            while (hasNext()) when (nextName()) {
              "inputsBase64" -> data = nextString()
              "brushSize" -> width = nextDouble().toFloat()
              "colorLong" -> color = nextLong()
              else -> skipValue()
            }
            endObject()
            if (data.length !in 1..65536) break
            val batch = Base64.getDecoder().decode(data).inputStream().use { StrokeInputBatch.decode(it) }
            if (batch.size == 0) break
            val input = StrokeInput()
            paint.color = Color.toArgb(color)
            paint.alpha = (paint.alpha * opacity).toInt().coerceIn(0, 255)
            paint.strokeWidth = width.coerceIn(.8f, 100f)
            path.rewind()
            for (i in 0 until batch.size step (batch.size / 128).coerceAtLeast(1)) {
              batch.populate(i, input)
              if (i == 0) path.moveTo(input.x, input.y) else path.lineTo(input.x, input.y)
              samples++
            }
            if (batch.size == 1) canvas.drawPoint(input.x, input.y, paint) else canvas.drawPath(path, paint)
            count++
          }
          return count
        }
      }
    }
    return count
  }

  // Cap bytes consumed before decoding any untrusted strings, even a single enormous JSON token.
  private fun previewReader(file: File): JsonReader {
    val stream = object : FilterInputStream(file.inputStream()) {
      var remaining = 2 * 1024 * 1024
      override fun read(bytes: ByteArray, offset: Int, length: Int): Int {
        if (remaining <= 0) return -1
        return super.read(bytes, offset, minOf(length, remaining)).also { if (it > 0) remaining -= it }
      }
      override fun read(): Int = if (remaining-- > 0) super.read() else -1
    }
    return JsonReader(InputStreamReader(stream, Charsets.UTF_8))
  }

  private fun safeName(id: String) = id.isNotBlank() && id != ".." && id != "." && File(id).name == id
}
