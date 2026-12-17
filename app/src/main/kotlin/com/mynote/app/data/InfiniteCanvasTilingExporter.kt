package com.mynote.app.data

import android.content.Context
import android.graphics.Color
import android.graphics.pdf.PdfDocument
import androidx.compose.ui.geometry.Rect
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.OutputStream
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

/**
 * C-10 (Part 1): Infinite Canvas -> Automatic A4/B5 Multi-Page Tiling PDF Exporter.
 * Divides unbounded infinite canvas content into standard paper tiles, skipping completely blank tiles.
 */
object InfiniteCanvasTilingExporter {

  data class TilePageSpec(
    val row: Int,
    val col: Int,
    val pageNumber: Int,
    val worldRect: Rect,
  )

  /**
   * Computes non-empty A4/B5 tiles intersecting any stroke/object in [contentBounds] in reading order (row then col).
   */
  fun computeNonEmptyTiles(
    contentBounds: List<Rect>,
    tileSize: InfiniteTileSize,
  ): List<TilePageSpec> {
    val effective = if (tileSize == InfiniteTileSize.NONE) InfiniteTileSize.A4_PORTRAIT else tileSize
    val w = effective.widthDp.coerceAtLeast(320f)
    val h = effective.heightDp.coerceAtLeast(320f)

    if (contentBounds.isEmpty()) {
      return listOf(TilePageSpec(row = 0, col = 0, pageNumber = 1, worldRect = Rect(0f, 0f, w, h)))
    }

    val minX = contentBounds.minOf { it.left }
    val minY = contentBounds.minOf { it.top }
    val maxX = contentBounds.maxOf { it.right }
    val maxY = contentBounds.maxOf { it.bottom }

    val startCol = floor(minX / w).toInt()
    val endCol = floor((maxX - 0.1f) / w).toInt().coerceAtLeast(startCol)
    val startRow = floor(minY / h).toInt()
    val endRow = floor((maxY - 0.1f) / h).toInt().coerceAtLeast(startRow)

    val out = mutableListOf<TilePageSpec>()
    var pageNo = 1
    for (r in startRow..endRow) {
      for (c in startCol..endCol) {
        val tileRect = Rect(c * w, r * h, (c + 1) * w, (r + 1) * h)
        val hasContent = contentBounds.any { box ->
          box.right > tileRect.left && box.left < tileRect.right &&
            box.bottom > tileRect.top && box.top < tileRect.bottom
        }
        if (hasContent) {
          out += TilePageSpec(row = r, col = c, pageNumber = pageNo++, worldRect = tileRect)
        }
      }
    }
    return if (out.isNotEmpty()) out else listOf(TilePageSpec(0, 0, 1, Rect(0f, 0f, w, h)))
  }

  internal suspend fun pageTiles(
    repository: NotebookRepository, notebookId: String, page: PageMeta,
    objects: PageObjects, effectiveTile: InfiniteTileSize,
  ): List<TilePageSpec> {
    val bounds = mutableListOf<Rect>()

    page.layers.filter { it.isVisible }.forEach { layer ->
      repository.loadLayerStrokes(notebookId, page.id, layer.id).forEach { ts ->
        ts.stroke.shape.computeBoundingBox()?.let { b ->
          bounds += Rect(min(b.xMin, b.xMax), min(b.yMin, b.yMax), max(b.xMin, b.xMax), max(b.yMin, b.yMax))
        }
      }
    }
    objects.shapes.forEach { s ->
      bounds += Rect(min(s.x1, s.x2), min(s.y1, s.y2), max(s.x1, s.x2), max(s.y1, s.y2))
    }
    objects.textBoxes.forEach { t -> bounds += Rect(t.x, t.y, t.x + t.widthDp, t.y + 80f) }
    objects.images.forEach { img -> bounds += Rect(img.x, img.y, img.x + img.widthDp, img.y + img.heightDp) }
    objects.stickyNotes.forEach { sn -> bounds += Rect(sn.x, sn.y, sn.x + sn.widthDp, sn.y + 120f) }
    objects.tapes.forEach { tp -> bounds += Rect(tp.x, tp.y, tp.x + tp.widthDp, tp.y + tp.heightDp) }

    return computeNonEmptyTiles(bounds, effectiveTile)
  }

  /**
   * Exports all tiles across [document] pages into a multi-page PDF ready for print or external viewers.
   */
  suspend fun exportInfiniteCanvasTiledPdf(
    repository: NotebookRepository,
    notebookId: String,
    document: NotebookDocument,
    tileSize: InfiniteTileSize,
    outputStream: OutputStream,
    context: Context? = null,
  ): Int = withContext(Dispatchers.IO) {
    val effectiveTile = if (tileSize == InfiniteTileSize.NONE) InfiniteTileSize.A4_PORTRAIT else tileSize
    val tileW = effectiveTile.widthDp.toInt().coerceAtLeast(320)
    val tileH = effectiveTile.heightDp.toInt().coerceAtLeast(320)

    val pdfDoc = PdfDocument()
    var totalPagesWritten = 0

    try {
      document.pages.forEach { page ->
        val objects = repository.loadPageObjects(notebookId, page.id)
        val tiles = pageTiles(repository, notebookId, page, objects, effectiveTile)
        tiles.forEach { tile ->
          val pageInfo = PdfDocument.PageInfo.Builder(tileW, tileH, totalPagesWritten + 1).create()
          val pdfPage = pdfDoc.startPage(pageInfo)
          val canvas = pdfPage.canvas
          canvas.drawColor(Color.WHITE)
          canvas.save()
          canvas.translate(-tile.worldRect.left, -tile.worldRect.top)
          PdfHelper.drawPageOntoCanvas(
            canvas = canvas,
            repository = repository,
            notebookId = notebookId,
            meta = document.meta,
            page = page,
            scalePxPerDp = 1f,
            options = PdfExportOptions(includeBackground = false, includeTemplateLines = false, includeTapes = true, coverRevealedTapes = true),
            allowSaveLayer = true,
            context = context,
            preloadedObjects = objects,
          )
          canvas.restore()
          pdfDoc.finishPage(pdfPage)
          totalPagesWritten++
        }
      }
      pdfDoc.writeTo(outputStream)
    } finally {
      pdfDoc.close()
      runCatching { outputStream.close() }
    }
    totalPagesWritten
  }
}
