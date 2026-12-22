package com.mynote.app.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.pdf.PdfDocument
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import android.text.StaticLayout
import android.text.TextPaint
import android.util.LruCache
import androidx.compose.ui.geometry.Rect
import androidx.core.graphics.createBitmap
import androidx.core.graphics.withSave
import androidx.ink.brush.StockBrushes
import androidx.ink.brush.compose.composeColor
import androidx.ink.rendering.android.canvas.CanvasStrokeRenderer
import com.tom_roush.pdfbox.pdmodel.PDDocument as PdfBoxDocument
import com.tom_roush.pdfbox.pdmodel.PDPage as PdfBoxPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream as PdfBoxContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle as PdfBoxRectangle
import com.tom_roush.pdfbox.pdmodel.graphics.image.JPEGFactory
import com.tom_roush.pdfbox.pdmodel.graphics.image.LosslessFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.OutputStream
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Renders imported PDF pages with LRU caching & prefetching, supports page rotation, paper textures,
 * custom SVG backgrounds, all vector shapes & PNG/SVG images, exports lightweight vector PDFs,
 * PNGs, cropped region bitmaps (for Lasso Gemini calls), and Markdown documents.
 */
object PdfHelper {

  private data class PdfRendererSession(
    val pfd: ParcelFileDescriptor,
    val renderer: PdfRenderer,
  ) {
    fun closeQuietly() {
      runCatching { renderer.close() }
      runCatching { pfd.close() }
    }
  }

  private val pdfMutex = Mutex()
  private const val MAX_OPEN_PDF_SESSIONS = 2
  private val rendererSessions = LinkedHashMap<String, PdfRendererSession>(4, 0.75f, true)

  private val pageBitmapCache = object : LruCache<String, Bitmap>(displayCacheBytes()) {
    override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount
  }

  fun clearBitmapCache() = pageBitmapCache.evictAll()

  private fun cacheKey(pdfFile: File, pageIndex: Int, widthPx: Int, rotationDegrees: Int): String =
    "${pdfFile.absolutePath}:${pdfFile.lastModified()}:$pageIndex:$widthPx:$rotationDegrees"

  /** Render into a viewport-sized surface, never a bitmap as large as the zoomed page. */
  internal suspend fun renderRegion(
    file: File, index: Int, rotation: Int, x: Int, y: Int, region: PdfRegion,
  ): Bitmap? = withContext(Dispatchers.IO) {
    pdfMutex.withLock {
      try {
        val renderer = getOrOpenSessionLocked(file).renderer
        if (index !in 0 until renderer.pageCount) return@withLock null
        renderer.openPage(index).use { page ->
          val matrix = Matrix().apply { setRotate(rotation.toFloat()) }
          val bounds = android.graphics.RectF(0f, 0f, page.width.toFloat(), page.height.toFloat())
          matrix.mapRect(bounds)
          matrix.postTranslate(-bounds.left, -bounds.top)
          matrix.postScale(region.fullWidth / bounds.width(), region.fullHeight / bounds.height())
          matrix.postTranslate((x - region.left).toFloat(), (y - region.top).toFloat())
          matrix.postScale(region.pixelsWide.toFloat() / region.width, region.pixelsHigh.toFloat() / region.height)
          val image = createBitmap(region.pixelsWide, region.pixelsHigh)
          image.eraseColor(Color.WHITE)
          page.render(image, null, matrix, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
          image
        }
      } catch (cancelled: kotlinx.coroutines.CancellationException) {
        throw cancelled
      } catch (_: OutOfMemoryError) {
        clearBitmapCache()
        null
      } catch (_: Exception) {
        null // Keep the already visible preview.
      }
    }
  }

  private fun sessionKey(pdfFile: File): String =
    "${pdfFile.absolutePath}:${pdfFile.lastModified()}"

  private fun getOrOpenSessionLocked(pdfFile: File): PdfRendererSession {
    val key = sessionKey(pdfFile)
    rendererSessions[key]?.let { return it }
    val pfd = ParcelFileDescriptor.open(pdfFile, ParcelFileDescriptor.MODE_READ_ONLY)
    val renderer = try {
      PdfRenderer(pfd)
    } catch (e: Exception) {
      runCatching { pfd.close() }
      throw e
    }
    val session = PdfRendererSession(pfd, renderer)
    rendererSessions[key] = session
    while (rendererSessions.size > MAX_OPEN_PDF_SESSIONS) {
      val eldestKey = rendererSessions.keys.firstOrNull() ?: break
      if (eldestKey == key) break
      rendererSessions.remove(eldestKey)?.closeQuietly()
    }
    return session
  }

  suspend fun clearCacheForFile(pdfFile: File) = withContext(Dispatchers.IO) {
    pdfMutex.withLock {
      val prefix = "${pdfFile.absolutePath}:"
      pageBitmapCache.snapshot().keys.filter { it.startsWith(prefix) }.forEach {
        pageBitmapCache.remove(it)
      }
      val keysToClose = rendererSessions.keys.filter { it.startsWith(prefix) }.toList()
      keysToClose.forEach { k -> rendererSessions.remove(k)?.closeQuietly() }
    }
  }

  // A shelf visit must not pin an editor PDF session or populate the full-page bitmap cache.
  internal suspend fun renderShelfPdf(file: File, index: Int, rotation: Int, target: Bitmap): Boolean =
    pdfMutex.withLock {
      if (!file.isFile) return@withLock false
      ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { fd ->
        PdfRenderer(fd).use { renderer ->
          if (index !in 0 until renderer.pageCount) return@withLock false
          renderer.openPage(index).use { page ->
            val bounds = android.graphics.RectF(0f, 0f, page.width.toFloat(), page.height.toFloat())
            val transform = Matrix().apply { setRotate(rotation.toFloat()) }
            transform.mapRect(bounds)
            transform.postTranslate(-bounds.left, -bounds.top)
            transform.postScale(target.width / bounds.width(), target.height / bounds.height())
            target.eraseColor(Color.WHITE)
            page.render(target, null, transform, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
          }
        }
      }
      true
    }

  /** Renders a single page from [pdfFile] at [targetWidthPx] into a cached ARGB [Bitmap]. */
  suspend fun renderPdfPageBitmap(
    pdfFile: File,
    pdfPageIndex: Int,
    targetWidthPx: Int = 1440,
    rotationDegrees: Int = 0,
    pixelBudget: Int = 3 * MIB,
  ): Bitmap? = withContext(Dispatchers.IO) {
    if (!pdfFile.exists()) return@withContext null
    val budgetBytes = WritingLoad.budget().cacheBytes
    if (pageBitmapCache.maxSize() != budgetBytes) pageBitmapCache.resize(budgetBytes)
    val safeWidth = targetWidthPx.coerceIn(320, 2400)
    val normRot = ((rotationDegrees % 360) + 360) % 360
    val key = cacheKey(pdfFile, pdfPageIndex, safeWidth, normRot) + ":" + pixelBudget
    pageBitmapCache.get(key)?.takeIf { !it.isRecycled }?.let { return@withContext it }

    pdfMutex.withLock {
      pageBitmapCache.get(key)?.takeIf { !it.isRecycled }?.let { return@withLock it }
      try {
        val session = getOrOpenSessionLocked(pdfFile)
        val renderer = session.renderer
        if (pdfPageIndex !in 0 until renderer.pageCount) return@withLock null
        renderer.openPage(pdfPageIndex).use { page ->
          fun draw(budget: Int): Bitmap {
            val (width, height) = pdfPreviewDimensions(page.width, page.height, safeWidth, budget)
            val raw = createBitmap(width, height)
            var retained = false
            try {
              raw.eraseColor(Color.WHITE)
              page.render(raw, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
              val result = if (normRot == 0) raw else Bitmap.createBitmap(
                raw, 0, 0, width, height, Matrix().apply { postRotate(normRot.toFloat()) }, true,
              )
              retained = result === raw
              return result
            } finally {
              if (!retained) raw.recycle()
            }
          }
          val result = try {
            draw(pixelBudget)
          } catch (_: OutOfMemoryError) {
            clearBitmapCache()
            BackgroundDecorRenderer.clearBitmapCache()
            draw(minOf(pixelBudget / 4, 256 * 1024))
          }
          pageBitmapCache.put(key, result)
          result
        }
      } catch (_: OutOfMemoryError) {
        clearBitmapCache()
        null
      } catch (_: Exception) {
        rendererSessions.remove(sessionKey(pdfFile))?.closeQuietly()
        null
      }
    }
  }

  /**
   * Prefetches adjacent PDF pages into the LRU cache for instant page-turn responsiveness,
   * respecting per-page [rotationsByPdfIndex].
   */
  suspend fun prefetchPdfPages(
    pdfFile: File,
    indices: List<Int>,
    targetWidthPx: Int = 1440,
    rotationsByPdfIndex: Map<Int, Int> = emptyMap(),
  ) = withContext(Dispatchers.IO) {
    if (!pdfFile.exists()) return@withContext
    for (idx in indices.distinct()) {
      if (idx >= 0) {
        renderPdfPageBitmap(pdfFile, idx, targetWidthPx, rotationsByPdfIndex[idx] ?: 0)
      }
    }
  }

  /**
   * Renders a full page to an offscreen [Bitmap], used for PNG export, page thumbnails, & AI analysis.
   */
  internal suspend fun handoutSample(repository: NotebookRepository, meta: NotebookMeta, leaves: List<PageMeta>, options: PdfExportOptions, context:Context?=null): Bitmap? = withContext(Dispatchers.IO) {
    if (leaves.isEmpty()) return@withContext null
    val w = leaves.sumOf { (if(options.originalPaper)it.effectiveWidthDp else it.totalWidthDp).toDouble() }.toFloat().coerceAtLeast(1f)
    val h = leaves.maxOf { if(options.originalPaper)it.effectiveHeightDp else it.totalHeightDp }.coerceAtLeast(1f)
    val scale = 560f / maxOf(w,h)
    val bitmap = createBitmap((w*scale).roundToInt().coerceIn(1,560), (h*scale).roundToInt().coerceIn(1,560))
    val canvas = Canvas(bitmap)
    for (leaf in leaves) {
      val saved = canvas.save()
      try {
        canvas.clipRect(0f,0f,leaf.totalWidthDp*scale,leaf.totalHeightDp*scale)
        if(options.originalPaper)canvas.translate(-leaf.margin.leftDp*scale,-leaf.margin.topDp*scale)
        drawPageOntoCanvas(canvas, repository, meta.id, meta, leaf, scale, options, allowSaveLayer = true,context=context)
      } finally { canvas.restoreToCount(saved) }
      canvas.translate(leaf.totalWidthDp*scale, 0f)
    }
    bitmap
  }

  suspend fun renderPageToBitmap(
    repository: NotebookRepository,
    notebookId: String,
    meta: NotebookMeta,
    page: PageMeta,
    scalePxPerDp: Float = 1.5f,
    includeBackground: Boolean = true,
    includeTapes: Boolean = true,
    options: PdfExportOptions? = null,
    context:Context?=null,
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
    val effOpts = options ?: PdfExportOptions(
      includeBackground = includeBackground,
      includeTemplateLines = includeBackground,
      includeBackgroundDecors = includeBackground,
      includeTapes = includeTapes,
      jpegQuality = 95,
    )
    drawPageOntoCanvas(
      canvas = canvas,
      repository = repository,
      notebookId = notebookId,
      meta = meta,
      page = page,
      scalePxPerDp = effectiveScale,
      options = effOpts,
      context=context,
      allowSaveLayer = true,
    )
    bitmap
  }

  /**
   * Renders and crops a specific world-coordinate [regionWorld] for Lasso AI Vision / OCR calls.
   */
  suspend fun renderRegionToBitmap(
    repository: NotebookRepository,
    notebookId: String,
    meta: NotebookMeta,
    page: PageMeta,
    regionWorld: Rect,
    paddingDp: Float = 16f,
  ): Bitmap = withContext(Dispatchers.IO) {
    val fullBmp = renderPageToBitmap(
      repository = repository,
      notebookId = notebookId,
      meta = meta,
      page = page,
      scalePxPerDp = 2.0f,
      includeBackground = true,
      includeTapes = false,
    )
    try {
      val sx = fullBmp.width / page.totalWidthDp.coerceAtLeast(1f)
      val left = ((regionWorld.left - paddingDp) * sx).roundToInt().coerceIn(0, fullBmp.width - 1)
      val top = ((regionWorld.top - paddingDp) * sx).roundToInt().coerceIn(0, fullBmp.height - 1)
      val right = ((regionWorld.right + paddingDp) * sx).roundToInt().coerceIn(left + 1, fullBmp.width)
      val bottom = ((regionWorld.bottom + paddingDp) * sx).roundToInt().coerceIn(top + 1, fullBmp.height)
      val cropped = Bitmap.createBitmap(fullBmp, left, top, (right - left).coerceAtLeast(1), (bottom - top).coerceAtLeast(1))
      cropped.copy(Bitmap.Config.ARGB_8888, false)
    } finally {
      fullBmp.recycle()
    }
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
    context: Context? = null,
  ) = withContext(Dispatchers.IO) {
    val bitmap = renderPageToBitmap(
      context = context,
      repository = repository,
      notebookId = notebookId,
      meta = meta,
      page = page,
      scalePxPerDp = 2.0f,
      includeBackground = includeBackground,
      includeTapes = includeTapes,
      options = pngOptions(includeBackground, includeTapes),
    )
    try {
      bitmap.compress(Bitmap.CompressFormat.PNG, 95, outputStream)
    } finally {
      bitmap.recycle()
    }
  }

  /**
   * Resolves the effective PDF file + 0-based page index for [page], preferring the cached
   * single-page rewritten PDF when [objects] contains [PdfDirectEditRecord]s (rebuilding it on
   * demand if evicted from [PdfEditPreviewCache]).
   */
  suspend fun resolvePagePdfSource(
    context: Context?,
    repository: NotebookRepository,
    notebookId: String,
    page: PageMeta,
    objects: PageObjects,
  ): Pair<File, Int>? {
    val pdfIdx = page.pdfPageIndex ?: return null
    val srcPdf = if (!page.pdfSourceFileName.isNullOrBlank()) {
      repository.getPdfSourceFile(notebookId, page.pdfSourceFileName)
    } else {
      repository.getPdfFile(notebookId)
    }
    if (!srcPdf.exists()) return null
    if (objects.replacements.isNotEmpty() && context != null) {
      val preview=PdfRevision.build(context,repository,notebookId,page,srcPdf,objects.replacements)
      return preview?.let{it to 0}
    }
    return srcPdf to pdfIdx
  }

  /**
   * Vector PDF export: draws paper templates, ink strokes, shapes, SVG graphics, tables, and text
   * boxes directly onto Android's [PdfDocument] vector canvas, OR uses PdfBox-Android when any page
   * contains non-destructive [PdfDirectEditRecord]s so rewritten PDF text stays selectable vector text.
   */
  suspend fun exportNotebookToPdf(
    repository: NotebookRepository,
    document: NotebookDocument,
    outputStream: OutputStream,
    includeBackground: Boolean = true,
    includeTapes: Boolean = true,
    jpegQuality: Int = 82,
    context: Context? = null,
  ) {
    exportNotebookToPdf(
      repository = repository,
      document = document,
      outputStream = outputStream,
      options = PdfExportOptions(
        includeBackground = includeBackground,
        includeTemplateLines = includeBackground,
        includeBackgroundDecors = includeBackground,
        includeTapes = includeTapes,
        jpegQuality = jpegQuality,
      ),
      context = context,
    )
  }

  suspend fun exportNotebookToPdf(
    repository: NotebookRepository,
    document: NotebookDocument,
    outputStream: OutputStream,
    options: PdfExportOptions,
    context: Context? = null,
  ) = withContext(Dispatchers.IO) {
    if(options.pdfPurpose=="safe"){
      require(!options.asSpread && options.includeTapes && options.coverRevealedTapes && document.meta.mode==NotebookMode.PAGED){"配布用は暗記テープを閉じた単ページのみです"}
      exportFlattened(repository,document,outputStream,options,context)
      return@withContext
    }
    if(options.pdfPurpose=="text"){
      require(!options.asSpread && options.includeBackground && document.pages.filter{it.pdfPageIndex!=null}.all{
        it.margin==PageMargin() && it.rotationDegrees==0
      }){"回転・余白付きの資料は見た目優先を選んでください"}
    }
    if (options.asSpread && document.meta.mode == NotebookMode.PAGED) {
      val meta = document.meta
      val doc = PdfDocument()
      try {
        // Android page dimensions use 96 units/inch. PDF dimensions use 72 points/inch.
        val scale = 72f / 96f
        bookOrder(document.pages.size, meta.coverAlone, meta.rightBinding).forEachIndexed { i, indices ->
          val pair = indices.map { document.pages[it] }
          val width = pair.sumOf { it.totalWidthDp.toDouble() }.toFloat() * scale
          val height = pair.maxOf { it.totalHeightDp } * scale
          val sheet = doc.startPage(PdfDocument.PageInfo.Builder(width.roundToInt().coerceAtLeast(1),
            height.roundToInt().coerceAtLeast(1), i + 1).create())
          try {
            var x = 0f
            for (leaf in pair) {
              val canvas = sheet.canvas
              val checkpoint = canvas.save()
              try {
                canvas.translate(x, 0f)
                canvas.clipRect(0f, 0f, leaf.totalWidthDp * scale, leaf.totalHeightDp * scale)
                drawPageOntoCanvas(canvas, repository, meta.id, meta, leaf, scale, options, context = context)
              } finally { canvas.restoreToCount(checkpoint) }
              x += leaf.totalWidthDp * scale
            }
          } finally { doc.finishPage(sheet) }
        }
        doc.writeTo(outputStream)
      } finally { doc.close() }
      return@withContext
    }
    val pageObjectsMap = document.pages.associate { p ->
      p.id to repository.loadPageObjects(document.meta.id, p.id)
    }
    val hasDirectPdfEdits = options.includeBackground && (options.pdfPurpose=="text" ||
      (options.pdfPurpose=="auto" && !options.originalPaper && document.pages.all{it.rotationDegrees==0 && it.margin==PageMargin()} && pageObjectsMap.values.any { it.replacements.isNotEmpty() }))
    if (hasDirectPdfEdits) {
      exportWithPdfBoxDirectEdits(
        repository = repository,
        document = document,
        pageObjectsMap = pageObjectsMap,
        outputStream = outputStream,
        options = options,
        context = context,
      )
      return@withContext
    }

    val pdfDoc = PdfDocument()
    try {
      var pageCounter = 0
      if (document.meta.mode == NotebookMode.DOCUMENT && document.documentBlocks.isNotEmpty()) {
        pageCounter += exportDocumentBlocksToPdf(pdfDoc, document, pageCounter)
      }
      document.pages.forEach { page ->
        val pageWidthPt = (if(options.originalPaper)page.effectiveWidthDp else page.totalWidthDp).roundToInt().coerceAtLeast(1)
        val pageHeightPt = (if(options.originalPaper)page.effectiveHeightDp else page.totalHeightDp).roundToInt().coerceAtLeast(1)
        pageCounter += 1
        val pageInfo = PdfDocument.PageInfo.Builder(pageWidthPt, pageHeightPt, pageCounter).create()
        val pdfPage = pdfDoc.startPage(pageInfo)
        if(options.originalPaper)pdfPage.canvas.translate(-page.margin.leftDp,-page.margin.topDp)
        drawPageOntoCanvas(
          canvas = pdfPage.canvas,
          repository = repository,
          notebookId = document.meta.id,
          meta = document.meta,
          page = page,
          scalePxPerDp = 1f,
          options = options,
          allowSaveLayer = true,
          context = context,
          preloadedObjects = pageObjectsMap[page.id],
        )
        pdfDoc.finishPage(pdfPage)
      }
      pdfDoc.writeTo(outputStream)
    } finally {
      pdfDoc.close()
    }
  }

  private fun exportDocumentBlocksToPdf(
    pdfDoc: PdfDocument,
    document: NotebookDocument,
    startPageNumber: Int,
  ): Int {
    val pageW = 595
    val pageH = 842
    val marginX = 48f
    val maxWidth = (pageW - marginX * 2).roundToInt()
    var pageIndex = 0
    var currentPdfPage = pdfDoc.startPage(PdfDocument.PageInfo.Builder(pageW, pageH, startPageNumber + 1).create())
    currentPdfPage.canvas.drawColor(Color.WHITE)
    var curY = 56f

    fun nextPage() {
      pdfDoc.finishPage(currentPdfPage)
      pageIndex += 1
      currentPdfPage = pdfDoc.startPage(PdfDocument.PageInfo.Builder(pageW, pageH, startPageNumber + pageIndex + 1).create())
      currentPdfPage.canvas.drawColor(Color.WHITE)
      curY = 56f
    }

    val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
      color = Color.rgb(24, 28, 36)
      textSize = 22f
      isFakeBoldText = true
    }
    val titleLayout = StaticLayout.Builder.obtain(document.meta.title, 0, document.meta.title.length, titlePaint, maxWidth).build()
    currentPdfPage.canvas.withSave {
      translate(marginX, curY)
      titleLayout.draw(this)
    }
    curY += titleLayout.height + 16f

    for (block in document.documentBlocks) {
      val displayText = when (block.type) {
        DocumentBlockType.HEADING_1 -> block.text
        DocumentBlockType.HEADING_2 -> block.text
        DocumentBlockType.BULLET -> "• ${block.text}"
        DocumentBlockType.CHECKLIST -> "${if (block.checked) "☑" else "☐"} ${block.text}"
        DocumentBlockType.QUOTE -> "│ ${block.text}"
        DocumentBlockType.TABLE -> block.tableRows.takeIf { it.isNotEmpty() }
          ?.joinToString("\n") { row -> row.joinToString(" | ") }
          ?: block.text.ifBlank { "[表ブロック]" }
        DocumentBlockType.PARAGRAPH -> block.text
      }
      val tp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = when (block.type) {
          DocumentBlockType.QUOTE -> Color.rgb(88, 96, 108)
          else -> Color.rgb(32, 36, 44)
        }
        textSize = when (block.type) {
          DocumentBlockType.HEADING_1 -> 18f
          DocumentBlockType.HEADING_2 -> 15f
          else -> 12f
        }
        isFakeBoldText = block.type == DocumentBlockType.HEADING_1 || block.type == DocumentBlockType.HEADING_2
      }
      val padLeft = if (block.type == DocumentBlockType.QUOTE) 10f else 0f
      val layout = StaticLayout.Builder.obtain(
        displayText,
        0,
        displayText.length,
        tp,
        (maxWidth - padLeft * 2).roundToInt().coerceAtLeast(40),
      ).build()
      if (curY + layout.height + 16f > pageH - 48f) {
        nextPage()
      }
      if (block.type == DocumentBlockType.TABLE) {
        val boxPaint = Paint().apply { color = Color.rgb(243, 244, 246) }
        currentPdfPage.canvas.drawRect(
          marginX,
          curY - 4f,
          pageW - marginX,
          curY + layout.height + 6f,
          boxPaint,
        )
      }
      currentPdfPage.canvas.withSave {
        translate(marginX + padLeft, curY)
        layout.draw(this)
      }
      curY += layout.height + 10f
    }

    pdfDoc.finishPage(currentPdfPage)
    return pageIndex + 1
  }

  private suspend fun exportWithPdfBoxDirectEdits(
    repository: NotebookRepository,
    document: NotebookDocument,
    pageObjectsMap: Map<String, PageObjects>,
    outputStream: OutputStream,
    options: PdfExportOptions,
    context: Context?,
  ) {
    val outDoc = PdfBoxDocument()
    val openSrcDocs = mutableMapOf<String, PdfBoxDocument>()
    try {
      if (document.meta.mode == NotebookMode.DOCUMENT && document.documentBlocks.isNotEmpty()) {
        val blocksPdfBytes = ByteArrayOutputStream().use { bos ->
          val tmpAndroidPdf = PdfDocument()
          try {
            exportDocumentBlocksToPdf(tmpAndroidPdf, document, 0)
            tmpAndroidPdf.writeTo(bos)
          } finally {
            tmpAndroidPdf.close()
          }
          bos.toByteArray()
        }
        val docBlocksPdf = PdfBoxDocument.load(blocksPdfBytes)
        openSrcDocs["__doc_blocks__"] = docBlocksPdf
        for (i in 0 until docBlocksPdf.numberOfPages) {
          outDoc.importPage(docBlocksPdf.getPage(i))
        }
      }

      val jpegFraction = (options.jpegQuality.coerceIn(45, 98) / 100f)
      for (page in document.pages) {
        val objects = pageObjectsMap[page.id] ?: PageObjects()
        val pdfIdx = page.pdfPageIndex
        if (options.includeBackground && (document.meta.hasPdf || page.pdfSourceFileName != null) && pdfIdx != null) {
          val (srcFile,srcIndex) = checkNotNull(resolvePagePdfSource(context,repository,document.meta.id,page,objects)){
            "原稿または変更を開けません。ページを確認してください"
          }
          val srcDoc = openSrcDocs.getOrPut(srcFile.absolutePath) {
            PdfBoxDocument.load(srcFile)
          }
          require(srcIndex in 0 until srcDoc.numberOfPages){"元のページがありません"}
          if (srcIndex in 0 until srcDoc.numberOfPages) {
            val imported = outDoc.copyLeaf(srcDoc.getPage(srcIndex))
            if (context==null && objects.replacements.isNotEmpty()) {
              PdfDirectTextEditor.rewritePageContentStream(
                doc = outDoc,
                page = imported,
                edits = objects.replacements,
                context = context,
                userFontDir = repository.getFontDir(),
              )
            }
            val hasLayerStrokes = page.layers.any { l ->
              l.isVisible && l.id !in options.excludedLayerIds &&
                repository.loadLayerStrokes(document.meta.id, page.id, l.id).isNotEmpty()
            }
            val hasOverlayObjects = objects.pdfHighlights.isNotEmpty() || objects.images.isNotEmpty() ||
              objects.shapes.isNotEmpty() ||
              objects.tables.isNotEmpty() ||
              objects.textBoxes.isNotEmpty() ||
              objects.stickyNotes.isNotEmpty() ||
              (options.includeTapes && objects.tapes.any { options.coverRevealedTapes || !it.isRevealed }) ||
              (options.includeBackgroundDecors && objects.backgroundDecors.isNotEmpty())
            if (hasLayerStrokes || hasOverlayObjects) {
              val overlayScale=minOf(1.5f,2000f/page.totalWidthDp,2800f/page.totalHeightDp)
              val overlayBmp = createBitmap(
                (page.totalWidthDp * overlayScale).roundToInt().coerceAtLeast(1),
                (page.totalHeightDp * overlayScale).roundToInt().coerceAtLeast(1),
              )
              try {
                overlayBmp.eraseColor(Color.TRANSPARENT)
                val overlayCanvas = Canvas(overlayBmp)
                val sx = overlayBmp.width / page.totalWidthDp.coerceAtLeast(1f)
                drawPageAnnotationsOnly(
                  canvas = overlayCanvas,
                  repository = repository,
                  notebookId = document.meta.id,
                  page = page,
                  objects = objects,
                  scalePxPerDp = sx,
                  isDarkBg = false,
                  options = options,
                  allowSaveLayer = true,
                  drawBackgroundDecorsFallback = options.includeBackgroundDecors,
                )
                val pdImg = LosslessFactory.createFromImage(outDoc, overlayBmp)
                val box = imported.cropBox ?: imported.mediaBox
                PdfBoxContentStream(
                  outDoc,
                  imported,
                  PdfBoxContentStream.AppendMode.APPEND,
                  true,
                  true,
                ).use { cs ->
                  cs.drawImage(pdImg, box.lowerLeftX, box.lowerLeftY, box.width, box.height)
                }
              } finally {
                overlayBmp.recycle()
              }
            }
            continue
          }
        }
        // Regular non-PDF page inside the same notebook
        val pageW = page.totalWidthDp.coerceAtLeast(200f)
        val pageH = page.totalHeightDp.coerceAtLeast(200f)
        val blankPage = PdfBoxPage(PdfBoxRectangle(pageW, pageH))
        outDoc.addPage(blankPage)
        val bmp = renderPageToBitmap(
          repository = repository,
          notebookId = document.meta.id,
          meta = document.meta,
          page = page,
          scalePxPerDp = 1.5f,
          options = options,
        )
        try {
          val pdImg = if (options.jpegQuality < 95) {
            JPEGFactory.createFromImage(outDoc, bmp, jpegFraction)
          } else {
            LosslessFactory.createFromImage(outDoc, bmp)
          }
          PdfBoxContentStream(outDoc, blankPage).use { cs ->
            cs.drawImage(pdImg, 0f, 0f, pageW, pageH)
          }
        } finally {
          bmp.recycle()
        }
      }
      // C-25: Emit clickable internal page-jump PDF annotations (PDAnnotationLink -> PDPageFitDestination)
      for (pageIdx in document.pages.indices) {
        val page = document.pages[pageIdx]
        val objs = repository.loadPageObjects(document.meta.id, page.id)
        if (objs.internalLinks.isEmpty() || pageIdx >= outDoc.numberOfPages) continue
        val pdfPage = outDoc.getPage(pageIdx)
        val box = pdfPage.cropBox ?: pdfPage.mediaBox
        val sx = box.width / page.totalWidthDp.coerceAtLeast(1f)
        val sy = box.height / page.totalHeightDp.coerceAtLeast(1f)
        objs.internalLinks.forEach { link ->
          val sameNotebook = link.targetNotebookId.isNullOrBlank() || link.targetNotebookId == document.meta.id
          val target=link.targetPageId?.let{id->document.pages.indexOfFirst{it.id==id}}?:link.targetPageIndex
          if (sameNotebook && target in 0 until outDoc.numberOfPages) {
            val dest = com.tom_roush.pdfbox.pdmodel.interactive.documentnavigation.destination.PDPageFitDestination().apply {
              this.page = outDoc.getPage(target)
            }
            val action = com.tom_roush.pdfbox.pdmodel.interactive.action.PDActionGoTo().apply {
              destination = dest
            }
            val llx = box.lowerLeftX + link.sourceWorldX * sx
            val urx = llx + link.widthDp * sx
            val ury = box.upperRightY - link.sourceWorldY * sy
            val lly = ury - link.heightDp * sy
            val pdLink = com.tom_roush.pdfbox.pdmodel.interactive.annotation.PDAnnotationLink().apply {
              setAction(action)
              rectangle = PdfBoxRectangle(llx, lly, urx - llx, ury - lly)
            }
            pdfPage.annotations.add(pdLink)
          }
        }
      }
      outDoc.save(outputStream)
    } finally {
      openSrcDocs.values.forEach { runCatching { it.close() } }
      outDoc.close()
    }
  }

  /**
   * Exports structured notebook content (titles, tags, text boxes, sticky notes, tables, outlines,
   * handwriting index, and audio transcripts/summaries) into clean Markdown.
   */
  suspend fun exportNotebookToMarkdown(
    repository: NotebookRepository,
    document: NotebookDocument,
  ): String = withContext(Dispatchers.IO) {
    val sb = StringBuilder()
    sb.append("# ").append(document.meta.title).append("\n\n")
    if (document.meta.tags.isNotEmpty()) {
      sb.append("- **タグ**: ").append(document.meta.tags.joinToString(", ")).append("\n")
    }
    sb.append("- **形式**: ").append(document.meta.mode.displayName)
      .append(" / **ページ数**: ").append(document.pages.size).append("\n\n")

    val outlineBookmarks = document.bookmarks.filter { it.isOutlineHeading }
    if (outlineBookmarks.isNotEmpty()) {
      sb.append("## 目次\n")
      outlineBookmarks.forEach { bm ->
        sb.append("- ${bm.label} (P.${bm.pageIndex + 1})\n")
      }
      sb.append("\n")
    }

    if (document.meta.mode == NotebookMode.DOCUMENT && document.documentBlocks.isNotEmpty()) {
      document.documentBlocks.forEach { block ->
        when (block.type) {
          DocumentBlockType.HEADING_1 -> sb.append("# ${block.text}\n\n")
          DocumentBlockType.HEADING_2 -> sb.append("## ${block.text}\n\n")
          DocumentBlockType.BULLET -> sb.append("- ${block.text}\n")
          DocumentBlockType.CHECKLIST -> sb.append("- [${if (block.checked) "x" else " "}] ${block.text}\n")
          DocumentBlockType.QUOTE -> sb.append("> ${block.text.replace("\n", "\n> ")}\n\n")
          DocumentBlockType.TABLE -> {
            val rows = block.tableRows
            if (rows.isNotEmpty()) {
              val cols = rows.maxOf { it.size }.coerceAtLeast(1)
              rows.forEachIndexed { rIdx, r ->
                val line = (0 until cols).joinToString(" | ") { c -> r.getOrNull(c).orEmpty().replace("|", "\\|") }
                sb.append("| ").append(line).append(" |\n")
                if (rIdx == 0) {
                  sb.append("| ").append(List(cols) { "---" }.joinToString(" | ")).append(" |\n")
                }
              }
              sb.append("\n")
            } else {
              sb.append("${block.text}\n\n")
            }
          }
          DocumentBlockType.PARAGRAPH -> sb.append("${block.text}\n\n")
        }
      }
      sb.append("\n")
    }

    document.pages.forEachIndexed { idx, page ->
      sb.append("---\n\n## Page ${idx + 1}\n\n")
      val objs = repository.loadPageObjects(document.meta.id, page.id)

      if (page.recognizedHandwritingText.isNotBlank()) {
        sb.append("### 手書き認識テキスト\n\n")
        sb.append(page.recognizedHandwritingText.trim()).append("\n\n")
      }

      objs.textBoxes.forEach { tb ->
        if (tb.text.isNotBlank()) {
          sb.append(tb.text.trim()).append("\n\n")
        }
      }

      objs.stickyNotes.forEach { sn ->
        sb.append("> **${sn.title}**")
        if (sn.body.isNotBlank()) {
          sb.append("\n> ${sn.body.replace("\n", "\n> ")}")
        }
        sb.append("\n\n")
      }

      objs.tables.forEach { tbl ->
        for (r in 0 until tbl.rows) {
          val rowCells = (0 until tbl.cols).map { c ->
            tbl.cells.getOrNull(r * tbl.cols + c).orEmpty().replace("|", "\\|").replace("\n", " ")
          }
          sb.append("| ").append(rowCells.joinToString(" | ")).append(" |\n")
          if (r == 0) {
            sb.append("| ").append(List(tbl.cols) { "---" }.joinToString(" | ")).append(" |\n")
          }
        }
        sb.append("\n")
      }

      if (objs.tapes.isNotEmpty()) {
        sb.append("**暗記テープ (${objs.tapes.size}箇所)**: ")
        val labels = objs.tapes.mapNotNull { it.label.takeIf(String::isNotBlank) }
        sb.append(if (labels.isNotEmpty()) labels.joinToString(", ") else "登録済み")
        sb.append("\n\n")
      }

      val pageClips = document.audioClips.filter { it.pageIndex == idx }
      pageClips.forEach { clip ->
        if (clip.aiSummary.isNotBlank() || clip.transcript.isNotBlank()) {
          sb.append("### 音声メモ: ${clip.title}\n")
          if (clip.aiSummary.isNotBlank()) {
            sb.append("**AI要約**\n\n").append(clip.aiSummary.trim()).append("\n\n")
          }
          if (clip.transcript.isNotBlank()) {
            sb.append("**文字起こし**\n\n").append(clip.transcript.trim()).append("\n\n")
          }
        }
      }
    }
    sb.toString()
  }

  private fun withExportQualityBitmap(
    source: Bitmap,
    jpegQuality: Int,
    drawBlock: (Bitmap) -> Unit,
  ) {
    if (jpegQuality >= 95) {
      drawBlock(source)
      return
    }
    val compressed = runCatching {
      val bos = ByteArrayOutputStream()
      source.compress(Bitmap.CompressFormat.JPEG, jpegQuality.coerceIn(45, 95), bos)
      val bytes = bos.toByteArray()
      BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
    }.getOrNull()
    if (compressed != null) {
      try {
        drawBlock(compressed)
      } finally {
        compressed.recycle()
      }
    } else {
      drawBlock(source)
    }
  }

  suspend fun drawPageOntoCanvas(
    canvas: Canvas,
    repository: NotebookRepository,
    notebookId: String,
    meta: NotebookMeta,
    page: PageMeta,
    scalePxPerDp: Float,
    options: PdfExportOptions = PdfExportOptions(jpegQuality = 95),
    allowSaveLayer: Boolean = true,
    context: Context? = null,
    preloadedObjects: PageObjects? = null,
  ) {
    val objects = preloadedObjects ?: repository.loadPageObjects(notebookId, page.id)
    val wPx = page.totalWidthDp * scalePxPerDp
    val hPx = page.totalHeightDp * scalePxPerDp
    val effectiveTemplate = page.templateOverride ?: meta.template
    val texture = page.paperTexture ?: meta.paperTexture
    val bgHex = page.backgroundColorHex ?: meta.paperBackgroundColorHex
    val includeBg = options.includeBackground
    val isDarkBg = includeBg && (
      effectiveTemplate.isDark ||
        texture == PaperTexture.CHALKBOARD ||
        isColorDark(bgHex.toInt())
      )

    val paperBgColor = when {
      !includeBg -> Color.WHITE
      texture == PaperTexture.CHALKBOARD -> Color.rgb(30, 58, 47)
      texture == PaperTexture.CRAFT -> Color.rgb(243, 225, 200)
      texture == PaperTexture.CREAM -> Color.rgb(253, 246, 227)
      effectiveTemplate.isDark -> Color.rgb(29, 32, 38)
      else -> bgHex.toInt()
    }
    val gradEnd = page.paperGradientEndHex
    if (includeBg && gradEnd != null && texture != PaperTexture.CHALKBOARD && !effectiveTemplate.isDark) {
      val ep = PaperGradientMath.endpoints(page.paperGradientAngleDeg, 0f, 0f, wPx, hPx)
      val gradPaint = Paint().apply {
        shader = LinearGradient(
          ep.startX,
          ep.startY,
          ep.endX,
          ep.endY,
          bgHex.toInt(),
          gradEnd.toInt(),
          Shader.TileMode.CLAMP,
        )
      }
      canvas.drawRect(0f, 0f, wPx, hPx, gradPaint)
    } else {
      canvas.drawColor(paperBgColor)
    }

    if (includeBg) {
      if (texture == PaperTexture.PAPER_GRAIN || texture == PaperTexture.CRAFT) {
        val grainPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(9, 0, 0, 0) }
        val step = 28f * scalePxPerDp
        if (step >= 8f) {
          var gy = 0f
          var toggle = false
          while (gy < hPx) {
            var gx = if (toggle) step * 0.5f else 0f
            while (gx < wPx) {
              canvas.drawCircle(gx, gy, 1.2f * scalePxPerDp, grainPaint)
              gx += step
            }
            toggle = !toggle
            gy += step
          }
        }
      }

      if (options.includeBackgroundDecors) {
        BackgroundDecorRenderer.drawToCanvas(
          canvas = canvas,
          decors = objects.backgroundDecors,
          scalePxPerDp = scalePxPerDp,
          resolveMediaFile = { fn -> repository.resolveMediaFile(notebookId, fn) },
          pageBoundsPx = RectF(0f, 0f, wPx, hPx),
        )
      }

      val pdfIdx = page.pdfPageIndex
      if ((meta.hasPdf || page.pdfSourceFileName != null) && pdfIdx != null) {
        val resolved = resolvePagePdfSource(context, repository, notebookId, page, objects)
        val pdfBmp = if (resolved != null) {
          renderPdfPageBitmap(
            pdfFile = resolved.first,
            pdfPageIndex = resolved.second,
            targetWidthPx = (page.effectiveWidthDp * scalePxPerDp).roundToInt(),
            rotationDegrees = page.rotationDegrees,
          )
        } else {
          null
        }
        if(pdfBmp==null && context!=null)error("原稿または変更を読み込めません。ページを確認してください")
        if (pdfBmp != null) {
          val left = page.margin.leftDp * scalePxPerDp
          val top = page.margin.topDp * scalePxPerDp
          val dst = RectF(
            left,
            top,
            left + page.effectiveWidthDp * scalePxPerDp,
            top + page.effectiveHeightDp * scalePxPerDp,
          )
          withExportQualityBitmap(pdfBmp, options.jpegQuality) { drawBmp ->
            val pdfPaint = Paint(Paint.FILTER_BITMAP_FLAG).apply {
              alpha = (page.pdfOpacity.coerceIn(0.05f, 1f) * 255).roundToInt()
            }
            canvas.drawBitmap(drawBmp, null, dst, pdfPaint)
          }
        }
      } else if (options.includeTemplateLines && !page.customSvgTemplate.isNullOrBlank()) {
        SvgRenderer.renderToCanvas(canvas, page.customSvgTemplate, RectF(0f, 0f, wPx, hPx))
      } else if (options.includeTemplateLines && page.showTemplateLines) {
        drawTemplateLines(
          canvas = canvas,
          template = effectiveTemplate,
          isDark = isDarkBg,
          wPx = wPx,
          hPx = hPx,
          scale = scalePxPerDp,
          customLineColorHex = page.gridLineColorHex,
          lineAlpha = page.gridLineAlpha,
        )
      }
    } else if (options.includeTemplateLines) {
      if (!page.customSvgTemplate.isNullOrBlank()) {
        SvgRenderer.renderToCanvas(canvas, page.customSvgTemplate, RectF(0f, 0f, wPx, hPx))
      } else if (page.showTemplateLines) {
        drawTemplateLines(
          canvas = canvas,
          template = effectiveTemplate,
          isDark = false,
          wPx = wPx,
          hPx = hPx,
          scale = scalePxPerDp,
          customLineColorHex = page.gridLineColorHex,
          lineAlpha = page.gridLineAlpha,
        )
      }
    }

    drawPageAnnotationsOnly(
      canvas = canvas,
      repository = repository,
      notebookId = notebookId,
      page = page,
      objects = objects,
      scalePxPerDp = scalePxPerDp,
      isDarkBg = isDarkBg,
      options = options,
      allowSaveLayer = allowSaveLayer,
      drawBackgroundDecorsFallback = !includeBg && options.includeBackgroundDecors,
    )
  }

  private suspend fun drawPageAnnotationsOnly(
    canvas: Canvas,
    repository: NotebookRepository,
    notebookId: String,
    page: PageMeta,
    objects: PageObjects,
    scalePxPerDp: Float,
    isDarkBg: Boolean,
    options: PdfExportOptions,
    allowSaveLayer: Boolean,
    drawBackgroundDecorsFallback: Boolean = false,
  ) {
    val wPx = page.totalWidthDp * scalePxPerDp
    val hPx = page.totalHeightDp * scalePxPerDp
    if (drawBackgroundDecorsFallback && options.includeBackgroundDecors) {
      BackgroundDecorRenderer.drawToCanvas(
        canvas = canvas,
        decors = objects.backgroundDecors,
        scalePxPerDp = scalePxPerDp,
        resolveMediaFile = { fn -> repository.resolveMediaFile(notebookId, fn) },
        pageBoundsPx = RectF(0f, 0f, wPx, hPx),
      )
    }

    // Layer 2: Under-ink structured objects (images, shapes, tables, text boxes)
    drawUnderInkObjects(
      canvas = canvas,
      objects = objects,
      scale = scalePxPerDp,
      isDarkBg = isDarkBg,
      resolveMediaFile = { fn -> repository.resolveMediaFile(notebookId, fn) },
      fontDir = repository.getFontDir(),
      jpegQuality = options.jpegQuality,
    )

    val renderer = CanvasStrokeRenderer.create()
    val strokeMatrix = Matrix().apply { setScale(scalePxPerDp, scalePxPerDp) }
    val multiplyPaint = Paint().apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.MULTIPLY) }

    for (layer in page.layers) {
      if (!layer.isVisible || layer.id in options.excludedLayerIds) continue
      val strokes = repository.loadLayerStrokes(notebookId, page.id, layer.id)
      if (strokes.isEmpty()) continue
      val layerAlpha = (layer.opacity * 255).roundToInt().coerceIn(0, 255)
      val saveCount = if (allowSaveLayer && layerAlpha < 254) {
        canvas.saveLayerAlpha(0f, 0f, wPx, hPx, layerAlpha)
      } else {
        -1
      }
      try {
        for (rawItem in strokes) {
          val isHighlighter = rawItem.stroke.brush.family == StockBrushes.highlighter()
          if (isHighlighter && !options.includeHighlighters) continue
          val item = if (options.autoInvertWhiteInkOnLightPaper && !isDarkBg && !isHighlighter) {
            val c = rawItem.stroke.brush.composeColor
            val lum = 0.299f * c.red + 0.587f * c.green + 0.114f * c.blue
            if (lum >= 0.82f) StrokeTransform.recolor(rawItem, 0xFF1A1C1EL) else rawItem
          } else {
            rawItem
          }
          val useMultiply = allowSaveLayer && isHighlighter && !isDarkBg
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
        if (saveCount >= 0) canvas.restoreToCount(saveCount)
      }
    }

    // Layer 4: Over-ink annotations (sticky notes & active memorization tapes)
    drawOverInkObjects(canvas, objects, scalePxPerDp, options.includeTapes, options.coverRevealedTapes)
  }

  internal fun isColorDark(color: Int): Boolean {
    val r = Color.red(color)
    val g = Color.green(color)
    val b = Color.blue(color)
    val lum = 0.299 * r + 0.587 * g + 0.114 * b
    return lum < 120.0
  }

  internal fun drawTemplateLines(
    canvas: Canvas,
    template: PaperTemplate,
    isDark: Boolean,
    wPx: Float,
    hPx: Float,
    scale: Float,
    customLineColorHex: Long? = null,
    lineAlpha: Float = 1f,
  ) {
    if (template == PaperTemplate.BLANK) return
    val baseRgb = customLineColorHex?.toInt()
      ?: if (isDark) Color.argb(120, 180, 195, 210) else Color.rgb(210, 218, 228)
    val effectiveAlpha = ((Color.alpha(baseRgb) * lineAlpha.coerceIn(0.05f, 1f)).roundToInt()).coerceIn(12, 255)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = Color.argb(effectiveAlpha, Color.red(baseRgb), Color.green(baseRgb), Color.blue(baseRgb))
      strokeWidth = 1f * scale.coerceIn(0.8f, 1.8f)
    }
    val accent = Paint(paint).apply {
      color = if (isDark) Color.rgb(190, 110, 120) else Color.rgb(229, 138, 148)
      strokeWidth = paint.strokeWidth * 1.4f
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
          canvas.drawLine(210f * scale, 0f, 210f * scale, hPx, accent)
        }
      }
      PaperTemplate.TWO_COLUMN -> {
        canvas.drawLine(0f, 84f * scale, wPx, 84f * scale, accent)
        canvas.drawLine(wPx / 2f, 84f * scale, wPx / 2f, hPx - 32f * scale, accent)
        var y = 112f * scale
        while (y < hPx - 36f * scale) {
          canvas.drawLine(20f * scale, y, wPx - 20f * scale, y, paint)
          y += 28f * scale
        }
      }
      PaperTemplate.PLANNER -> {
        val headerY = 90f * scale
        val splitX = wPx * 0.42f
        canvas.drawLine(0f, headerY, wPx, headerY, accent)
        canvas.drawLine(splitX, headerY, splitX, hPx, accent)
        var y = headerY + 34f * scale
        while (y < hPx - 28f * scale) {
          canvas.drawLine(24f * scale, y, splitX - 16f * scale, y, paint)
          canvas.drawRect(24f * scale, y - 16f * scale, 36f * scale, y - 4f * scale, paint)
          canvas.drawLine(splitX + 16f * scale, y, wPx - 20f * scale, y, paint)
          y += 34f * scale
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
      PaperTemplate.PERSPECTIVE_1PT,
      PaperTemplate.PERSPECTIVE_2PT,
      PaperTemplate.PERSPECTIVE_3PT -> {
        val vps = when (template) {
          PaperTemplate.PERSPECTIVE_1PT -> listOf(wPx * 0.5f to hPx * 0.44f)
          PaperTemplate.PERSPECTIVE_2PT -> listOf(wPx * 0.14f to hPx * 0.45f, wPx * 0.86f to hPx * 0.45f)
          else -> listOf(wPx * 0.14f to hPx * 0.40f, wPx * 0.86f to hPx * 0.40f, wPx * 0.5f to hPx * 0.94f)
        }
        canvas.drawLine(0f, vps.first().second, wPx, vps.first().second, accent)
        val diag = kotlin.math.hypot(wPx, hPx) * 1.3f
        vps.forEach { (vx, vy) ->
          canvas.drawCircle(vx, vy, 4f * scale, accent)
          for (deg in 0 until 360 step 15) {
            val rad = Math.toRadians(deg.toDouble())
            canvas.drawLine(vx, vy, vx + diag * kotlin.math.cos(rad).toFloat(), vy + diag * kotlin.math.sin(rad).toFloat(), paint)
          }
        }
      }
      PaperTemplate.ISOMETRIC, PaperTemplate.TRIANGULAR -> {
        val dy = step * 0.57735f
        var y = -hPx
        while (y < hPx * 2f) {
          canvas.drawLine(0f, y, wPx, y + wPx * 0.57735f, paint)
          canvas.drawLine(0f, y, wPx, y - wPx * 0.57735f, paint)
          if (template == PaperTemplate.TRIANGULAR) canvas.drawLine(0f, y, wPx, y, paint)
          y += dy * 2f
        }
        if (template == PaperTemplate.ISOMETRIC) {
          var x = 0f
          while (x < wPx) {
            canvas.drawLine(x, 0f, x, hPx, paint)
            x += step * 0.866f
          }
        }
      }
      PaperTemplate.BLANK -> Unit
    }
  }

  internal fun drawUnderInkObjects(
    canvas: Canvas,
    objects: PageObjects,
    scale: Float,
    isDarkBg: Boolean,
    resolveMediaFile: ((String) -> File)?,
    fontDir: File?,
    jpegQuality: Int = 95,
    showTranslationOverlay: Boolean = true,
  ) {
    // PDF Text Highlights & Underlines (`R4-05`)
    for (hl in objects.pdfHighlights) {
      val rect = RectF(
        hl.rectLeftDp * scale,
        hl.rectTopDp * scale,
        hl.rectRightDp * scale,
        hl.rectBottomDp * scale,
      )
      if (hl.style == PdfHighlightStyle.UNDERLINE) {
        val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
          color = hl.colorHex.toInt()
          style = Paint.Style.STROKE
          strokeWidth = (2.5f * scale).coerceAtLeast(1.5f)
        }
        canvas.drawLine(rect.left, rect.bottom, rect.right, rect.bottom, linePaint)
      } else {
        val hlPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
          color = hl.colorHex.toInt()
          if (Color.alpha(hl.colorHex.toInt()) > 200) alpha = 115
          style = Paint.Style.FILL
        }
        canvas.drawRoundRect(rect, 3f * scale, 3f * scale, hlPaint)
      }
    }

    // Closed-Region Flood Fill polygons (`G-14`)
    for (region in objects.fillRegions) {
      if (region.points.size >= 3) {
        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
          color = region.fillColorHex.toInt()
          style = Paint.Style.FILL
        }
        val path = android.graphics.Path()
        region.points.forEachIndexed { idx, pt ->
          val sx = pt.x * scale
          val sy = pt.y * scale
          if (idx == 0) path.moveTo(sx, sy) else path.lineTo(sx, sy)
        }
        path.close()
        canvas.drawPath(path, fillPaint)
      }
    }

    // Whole-Page / Region AI Translation Overlays (`G-22`)
    if (showTranslationOverlay) {
      for (tr in objects.pageTranslations) {
        if (tr.translatedText.isBlank()) continue
        val cardRect = RectF(
          tr.leftDp * scale,
          tr.topDp * scale,
          (tr.leftDp + tr.widthDp) * scale,
          (tr.topDp + tr.heightDp) * scale,
        )
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
          color = Color.argb(232, 255, 251, 235)
          style = Paint.Style.FILL
        }
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
          color = Color.rgb(245, 158, 11)
          style = Paint.Style.STROKE
          strokeWidth = 1.2f * scale
        }
        canvas.drawRoundRect(cardRect, 6f * scale, 6f * scale, bgPaint)
        canvas.drawRoundRect(cardRect, 6f * scale, 6f * scale, borderPaint)
        val tp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
          color = Color.rgb(30, 41, 59)
          textSize = (11f * scale).coerceIn(8f, 44f)
        }
        val layout = StaticLayout.Builder.obtain(
          tr.translatedText,
          0,
          tr.translatedText.length,
          tp,
          (cardRect.width() - 8f * scale).roundToInt().coerceAtLeast(24),
        ).build()
        canvas.withSave {
          clipRect(cardRect)
          translate(cardRect.left + 4f * scale, cardRect.top + 3f * scale)
          layout.draw(this)
        }
      }
    }

    // Images & SVG Graphics (drawn underneath foreground ink)
    for (img in objects.images) {
      val file = resolveMediaFile?.invoke(img.fileName) ?: continue
      if (!file.exists()) continue
      val dst = RectF(
        img.x * scale,
        img.y * scale,
        (img.x + img.widthDp) * scale,
        (img.y + img.heightDp) * scale,
      )
      canvas.withSave {
        if (img.rotationDegrees != 0f) {
          rotate(img.rotationDegrees, dst.centerX(), dst.centerY())
        }
        if (img.cropPolygon.size >= 3) {
          val clipPath = Path()
          img.cropPolygon.forEachIndexed { idx, np ->
            val px = dst.left + np.x.coerceIn(0f, 1f) * dst.width()
            val py = dst.top + np.y.coerceIn(0f, 1f) * dst.height()
            if (idx == 0) clipPath.moveTo(px, py) else clipPath.lineTo(px, py)
          }
          clipPath.close()
          clipPath(clipPath)
        }
        if (img.isSvg) {
          val svg = runCatching { file.readText() }.getOrNull()
          if (!svg.isNullOrBlank()) {
            SvgRenderer.renderToCanvas(this, svg, dst)
          }
        } else {
          val bmp = BackgroundDecorRenderer.decodeSampledBitmap(file, 2048)
          if (bmp != null) {
            try {
              val paint = Paint(Paint.FILTER_BITMAP_FLAG).apply {
                alpha = (img.opacity * 255).roundToInt().coerceIn(10, 255)
              }
              withExportQualityBitmap(bmp, jpegQuality) { drawBmp ->
                drawBitmap(drawBmp, null, dst, paint)
              }
            } finally {
              bmp.recycle()
            }
          }
        }
      }
    }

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
        strokeJoin = Paint.Join.ROUND
      }
      val x1 = s.x1 * scale
      val y1 = s.y1 * scale
      val x2 = s.x2 * scale
      val y2 = s.y2 * scale
      val left = minOf(x1, x2)
      val top = minOf(y1, y2)
      val right = maxOf(x1, x2)
      val bottom = maxOf(y1, y2)
      val rect = RectF(left, top, right, bottom)
      when (s.type) {
        ShapeType.LINE -> canvas.drawLine(x1, y1, x2, y2, strokePaint)
        ShapeType.RECTANGLE -> {
          canvas.drawRect(rect, fillPaint)
          canvas.drawRect(rect, strokePaint)
        }
        ShapeType.CIRCLE -> {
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
        ShapeType.TRIANGLE -> {
          val p = Path().apply {
            moveTo((left + right) / 2f, top)
            lineTo(right, bottom)
            lineTo(left, bottom)
            close()
          }
          canvas.drawPath(p, fillPaint)
          canvas.drawPath(p, strokePaint)
        }
        ShapeType.DIAMOND -> {
          val p = Path().apply {
            moveTo((left + right) / 2f, top)
            lineTo(right, (top + bottom) / 2f)
            lineTo((left + right) / 2f, bottom)
            lineTo(left, (top + bottom) / 2f)
            close()
          }
          canvas.drawPath(p, fillPaint)
          canvas.drawPath(p, strokePaint)
        }
        ShapeType.CALLOUT -> {
          val bubbleBottom = bottom - rect.height() * 0.22f
          val bubble = RectF(left, top, right, bubbleBottom.coerceAtLeast(top + 8f))
          canvas.drawRoundRect(bubble, 12f * scale, 12f * scale, fillPaint)
          canvas.drawRoundRect(bubble, 12f * scale, 12f * scale, strokePaint)
          val tail = Path().apply {
            moveTo(left + rect.width() * 0.2f, bubble.bottom)
            lineTo(left + rect.width() * 0.14f, bottom)
            lineTo(left + rect.width() * 0.36f, bubble.bottom)
          }
          canvas.drawPath(tail, fillPaint)
          canvas.drawPath(tail, strokePaint)
        }
        ShapeType.BRACKET -> {
          val p = Path().apply {
            val arm = minOf(18f * scale, rect.width() * 0.35f)
            moveTo(right, top)
            lineTo(left, top)
            lineTo(left, bottom)
            lineTo(right, bottom)
            if (arm > 0f) {
              moveTo(left, (top + bottom) / 2f)
              lineTo((left - arm).coerceAtLeast(0f), (top + bottom) / 2f)
            }
          }
          canvas.drawPath(p, strokePaint)
        }
        ShapeType.COORDINATE_AXES -> {
          val cx = (left + right) / 2f
          val cy = (top + bottom) / 2f
          canvas.drawLine(left, cy, right, cy, strokePaint)
          canvas.drawLine(cx, bottom, cx, top, strokePaint)
          val ah = 8f * scale
          canvas.drawLine(right, cy, right - ah, cy - ah * 0.6f, strokePaint)
          canvas.drawLine(right, cy, right - ah, cy + ah * 0.6f, strokePaint)
          canvas.drawLine(cx, top, cx - ah * 0.6f, top + ah, strokePaint)
          canvas.drawLine(cx, top, cx + ah * 0.6f, top + ah, strokePaint)
        }
        ShapeType.POLYGON -> {
          if (s.points.size >= 3) {
            val p = Path()
            s.points.forEachIndexed { idx, np ->
              val px = left + np.x * rect.width()
              val py = top + np.y * rect.height()
              if (idx == 0) p.moveTo(px, py) else p.lineTo(px, py)
            }
            p.close()
            canvas.drawPath(p, fillPaint)
            canvas.drawPath(p, strokePaint)
          }
        }
        ShapeType.CUBE_3D -> {
          val dx = rect.width() * 0.24f
          val dy = rect.height() * 0.24f
          val front = RectF(left, top + dy, right - dx, bottom)
          val back = RectF(left + dx, top, right, bottom - dy)
          canvas.drawRect(back, fillPaint)
          canvas.drawRect(front, fillPaint)
          canvas.drawRect(back, strokePaint)
          canvas.drawRect(front, strokePaint)
          canvas.drawLine(front.left, front.top, back.left, back.top, strokePaint)
          canvas.drawLine(front.right, front.top, back.right, back.top, strokePaint)
          canvas.drawLine(front.left, front.bottom, back.left, back.bottom, strokePaint)
          canvas.drawLine(front.right, front.bottom, back.right, back.bottom, strokePaint)
        }
        ShapeType.CYLINDER_3D -> {
          val ovalH = (rect.height() * 0.24f).coerceAtLeast(8f * scale)
          val topOval = RectF(left, top, right, top + ovalH)
          val bottomOval = RectF(left, bottom - ovalH, right, bottom)
          val bodyRect = RectF(left, top + ovalH / 2f, right, bottom - ovalH / 2f)
          canvas.drawRect(bodyRect, fillPaint)
          canvas.drawOval(topOval, fillPaint)
          canvas.drawOval(bottomOval, fillPaint)
          canvas.drawOval(topOval, strokePaint)
          canvas.drawLine(left, top + ovalH / 2f, left, bottom - ovalH / 2f, strokePaint)
          canvas.drawLine(right, top + ovalH / 2f, right, bottom - ovalH / 2f, strokePaint)
          canvas.drawArc(bottomOval, 0f, 180f, false, strokePaint)
        }
        ShapeType.PYRAMID_3D -> {
          val apexX = (left + right) / 2f
          val apexY = top
          val baseY = bottom - rect.height() * 0.14f
          val p = Path().apply {
            moveTo(apexX, apexY)
            lineTo(left, baseY)
            lineTo(apexX + rect.width() * 0.08f, bottom)
            lineTo(right, baseY)
            close()
          }
          canvas.drawPath(p, fillPaint)
          canvas.drawPath(p, strokePaint)
          canvas.drawLine(apexX, apexY, apexX + rect.width() * 0.08f, bottom, strokePaint)
          canvas.drawLine(left, baseY, apexX + rect.width() * 0.08f, bottom, strokePaint)
          canvas.drawLine(right, baseY, apexX + rect.width() * 0.08f, bottom, strokePaint)
        }
        ShapeType.SPHERE_3D -> {
          val cx = rect.centerX()
          val cy = rect.centerY()
          val rx = rect.width() / 2f
          val ry = rect.height() / 2f
          canvas.drawOval(rect, fillPaint)
          canvas.drawOval(rect, strokePaint)
          canvas.drawOval(RectF(cx - rx, cy - ry * 0.34f, cx + rx, cy + ry * 0.34f), strokePaint)
          canvas.drawOval(RectF(cx - rx * 0.38f, cy - ry, cx + rx * 0.38f, cy + ry), strokePaint)
        }
        ShapeType.SQUARE -> {
          canvas.drawRect(rect, fillPaint); canvas.drawRect(rect, strokePaint)
        }
        ShapeType.ROUNDED_RECT -> {
          canvas.drawRoundRect(rect, 14f * scale, 14f * scale, fillPaint)
          canvas.drawRoundRect(rect, 14f * scale, 14f * scale, strokePaint)
        }
        ShapeType.ELLIPSE -> {
          canvas.drawOval(rect, fillPaint); canvas.drawOval(rect, strokePaint)
        }
        ShapeType.DOUBLE_ARROW -> {
          val x1 = s.x1 * scale; val y1 = s.y1 * scale; val x2 = s.x2 * scale; val y2 = s.y2 * scale
          canvas.drawLine(x1, y1, x2, y2, strokePaint)
          val angle = Math.atan2((y2 - y1).toDouble(), (x2 - x1).toDouble())
          val head = 12f * scale
          canvas.drawLine(x2, y2, (x2 - head * Math.cos(angle - 0.45)).toFloat(), (y2 - head * Math.sin(angle - 0.45)).toFloat(), strokePaint)
          canvas.drawLine(x2, y2, (x2 - head * Math.cos(angle + 0.45)).toFloat(), (y2 - head * Math.sin(angle + 0.45)).toFloat(), strokePaint)
          canvas.drawLine(x1, y1, (x1 + head * Math.cos(angle - 0.45)).toFloat(), (y1 + head * Math.sin(angle - 0.45)).toFloat(), strokePaint)
          canvas.drawLine(x1, y1, (x1 + head * Math.cos(angle + 0.45)).toFloat(), (y1 + head * Math.sin(angle + 0.45)).toFloat(), strokePaint)
        }
        ShapeType.RIGHT_TRIANGLE -> {
          val p = android.graphics.Path().apply {
            moveTo(rect.left, rect.top); lineTo(rect.right, rect.bottom); lineTo(rect.left, rect.bottom); close()
          }
          canvas.drawPath(p, fillPaint); canvas.drawPath(p, strokePaint)
        }
        ShapeType.PARALLELOGRAM -> {
          val sh = rect.width() * 0.22f
          val p = android.graphics.Path().apply {
            moveTo(rect.left + sh, rect.top); lineTo(rect.right, rect.top); lineTo(rect.right - sh, rect.bottom); lineTo(rect.left, rect.bottom); close()
          }
          canvas.drawPath(p, fillPaint); canvas.drawPath(p, strokePaint)
        }
        ShapeType.TRAPEZOID -> {
          val ins = rect.width() * 0.2f
          val p = android.graphics.Path().apply {
            moveTo(rect.left + ins, rect.top); lineTo(rect.right - ins, rect.top); lineTo(rect.right, rect.bottom); lineTo(rect.left, rect.bottom); close()
          }
          canvas.drawPath(p, fillPaint); canvas.drawPath(p, strokePaint)
        }
        ShapeType.PENTAGON, ShapeType.HEXAGON, ShapeType.STAR -> {
          val n = when (s.type) {
            ShapeType.PENTAGON -> 5
            ShapeType.HEXAGON -> 6
            else -> 10
          }
          val p = android.graphics.Path()
          val rx = rect.width() / 2f; val ry = rect.height() / 2f
          for (i in 0 until n) {
            val ang = -Math.PI / 2.0 + (2.0 * Math.PI * i) / n
            val rs = if (s.type == ShapeType.STAR && i % 2 == 1) 0.42f else 1f
            val px = rect.centerX() + (rx * rs * Math.cos(ang)).toFloat()
            val py = rect.centerY() + (ry * rs * Math.sin(ang)).toFloat()
            if (i == 0) p.moveTo(px, py) else p.lineTo(px, py)
          }
          p.close(); canvas.drawPath(p, fillPaint); canvas.drawPath(p, strokePaint)
        }
        ShapeType.HEART, ShapeType.CLOUD -> {
          canvas.drawOval(rect, fillPaint); canvas.drawOval(rect, strokePaint)
        }
        ShapeType.PARABOLA, ShapeType.ARC -> {
          canvas.drawArc(rect, 190f, 160f, false, strokePaint)
        }
        ShapeType.SPIRAL -> {
          val p = android.graphics.Path()
          val rx = rect.width() / 2f; val ry = rect.height() / 2f
          for (i in 0..48) {
            val t = i / 48f
            val ang = t * 4.5 * Math.PI
            val px = rect.centerX() + (rx * t * Math.cos(ang)).toFloat()
            val py = rect.centerY() + (ry * t * Math.sin(ang)).toFloat()
            if (i == 0) p.moveTo(px, py) else p.lineTo(px, py)
          }
          canvas.drawPath(p, strokePaint)
        }
      }
      if (s.labelText.isNotBlank()) {
        val labelPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
          color = s.strokeColorHex.toInt()
          textSize = 13f * scale
          isFakeBoldText = true
          textAlign = Paint.Align.CENTER
        }
        val fm = labelPaint.fontMetrics
        val baseline = rect.centerY() - (fm.ascent + fm.descent) / 2f
        canvas.drawText(s.labelText, rect.centerX(), baseline, labelPaint)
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
      val rawHeader = tbl.headerColorHex.toInt()
      val headerColorInt = when {
        tbl.transparentCells -> Color.argb(if (isDarkBg) 72 else 115, Color.red(rawHeader), Color.green(rawHeader), Color.blue(rawHeader))
        isDarkBg -> Color.argb(225, 51, 65, 85)
        else -> rawHeader
      }
      val headerPaint = Paint().apply {
        style = Paint.Style.FILL
        color = headerColorInt
      }
      val bodyFillPaint = if (!tbl.transparentCells && isDarkBg) {
        Paint().apply {
          style = Paint.Style.FILL
          color = Color.argb(196, 30, 41, 59)
        }
      } else {
        null
      }
      val cellTextPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = if (isDarkBg) Color.rgb(241, 245, 249) else Color.rgb(26, 28, 30)
        textSize = 13f * scale
      }
      for (r in 0 until tbl.rows) {
        for (c in 0 until tbl.cols) {
          val rect = RectF(x0 + c * cw, y0 + r * ch, x0 + (c + 1) * cw, y0 + (r + 1) * ch)
          if (r == 0) {
            canvas.drawRect(rect, headerPaint)
          } else if (bodyFillPaint != null) {
            canvas.drawRect(rect, bodyFillPaint)
          }
          canvas.drawRect(rect, borderPaint)
          val txt = tbl.cells.getOrNull(r * tbl.cols + c).orEmpty()
          if (txt.isNotEmpty()) {
            canvas.withSave {
              clipRect(rect)
              translate(rect.left + 6f * scale, rect.top + 6f * scale)
              val layout = StaticLayout.Builder.obtain(
                txt,
                0,
                txt.length,
                cellTextPaint,
                (cw - 12f * scale).roundToInt().coerceAtLeast(10),
              ).build()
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
        if (!tb.customFontFileName.isNullOrBlank() && fontDir != null) {
          val ff = File(fontDir, tb.customFontFileName)
          if (ff.exists()) {
            runCatching { typeface = android.graphics.Typeface.createFromFile(ff) }
          }
        }
      }
      val w = (tb.widthDp * scale).roundToInt().coerceAtLeast(40)
      if (tb.isVerticalText) {
        val colStep = (tb.fontSizeSp * 1.45f * tb.lineSpacingMultiplier.coerceIn(0.8f, 2.2f) * scale)
        val charStep = tb.fontSizeSp * 1.15f * scale
        val lines = tb.text.split('\n').ifEmpty { listOf("") }
        val maxRows = ((lines.maxOfOrNull { it.length } ?: 1).coerceIn(1, 24))
        val colCount = lines.size.coerceAtLeast(1)
        val totalW = maxOf(w.toFloat(), colCount * colStep + 12f * scale)
        val totalH = maxRows * charStep + 12f * scale
        if ((tb.backgroundColorHex ushr 24) > 0) {
          val bgPaint = Paint().apply { color = tb.backgroundColorHex.toInt() }
          canvas.drawRect(tb.x * scale, tb.y * scale, tb.x * scale + totalW, tb.y * scale + totalH, bgPaint)
        }
        lines.forEachIndexed { colIdx, colText ->
          val colX = tb.x * scale + totalW - (colIdx + 0.7f) * colStep
          colText.forEachIndexed { rowIdx, ch ->
            val cy = tb.y * scale + (rowIdx + 1f) * charStep
            val chStr = ch.toString()
            val needsRotate = ch in listOf('ー', '―', '(', ')', '（', '）', '「', '」', '[', ']', '〜', '~', '-')
            if (needsRotate) {
              canvas.withSave {
                rotate(90f, colX, cy - charStep * 0.3f)
                canvas.drawText(chStr, colX - tp.measureText(chStr) / 2f, cy, tp)
              }
            } else {
              canvas.drawText(chStr, colX - tp.measureText(chStr) / 2f, cy, tp)
            }
          }
        }
      } else {
        val align = when {
          tb.isRtl -> android.text.Layout.Alignment.ALIGN_OPPOSITE
          tb.textAlign == 1 -> android.text.Layout.Alignment.ALIGN_CENTER
          tb.textAlign == 2 -> android.text.Layout.Alignment.ALIGN_OPPOSITE
          else -> android.text.Layout.Alignment.ALIGN_NORMAL
        }
        val layout = StaticLayout.Builder.obtain(tb.text, 0, tb.text.length, tp, w)
          .setAlignment(align)
          .setLineSpacing(0f, tb.lineSpacingMultiplier.coerceIn(0.8f, 2.5f))
          .build()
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
        if (tb.decorationUnderline) {
          val ulPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = tb.underlineColorHex.toInt()
            style = Paint.Style.FILL
          }
          val baseX = tb.x * scale
          val baseY = tb.y * scale
          for (lineIdx in 0 until layout.lineCount) {
            val lineLeft = baseX + layout.getLineLeft(lineIdx)
            val lineRight = baseX + layout.getLineRight(lineIdx)
            val lineBottom = baseY + layout.getLineBottom(lineIdx).toFloat()
            canvas.drawRoundRect(
              lineLeft - 2f * scale,
              lineBottom - 5f * scale,
              lineRight + 2f * scale,
              lineBottom + 1f * scale,
              3f * scale,
              3f * scale,
              ulPaint,
            )
          }
        }
        canvas.withSave {
          translate(tb.x * scale, tb.y * scale)
          layout.draw(this)
        }
      }
    }
  }

  internal fun drawOverInkObjects(
    canvas: Canvas,
    objects: PageObjects,
    scale: Float,
    includeTapes: Boolean,
    coverRevealed: Boolean = false,
  ) {
    // Sticky Notes (drawn above ink)
    for (sn in objects.stickyNotes) {
      val cardWidthDp = if (sn.isExpanded) sn.widthDp.coerceIn(150f, 520f) else minOf(sn.widthDp.coerceAtLeast(150f), 180f)
      val cardWidthPx = cardWidthDp * scale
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
      val minHeightPx = if (sn.isExpanded && sn.heightDp > 44f) sn.heightDp * scale else 0f
      val cardHeightPx = if (bodyLayout != null) {
        maxOf(64f * scale, minHeightPx, 36f * scale + bodyLayout.height + 12f * scale)
      } else if (sn.isExpanded) {
        maxOf(64f * scale, minHeightPx)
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
        if (tape.isRevealed && !coverRevealed) continue
        val rect = RectF(
          tape.x * scale,
          tape.y * scale,
          (tape.x + tape.widthDp) * scale,
          (tape.y + tape.heightDp) * scale,
        )
        val tapePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
          color = tape.colorHex.toInt()
          if (coverRevealed) alpha = 255
        }
        if(coverRevealed)canvas.drawRect(rect,tapePaint) else canvas.drawRoundRect(rect, 6f * scale, 6f * scale, tapePaint)
      }
    }
  }
}

// Keep a page below 12 MiB of ARGB pixels, including very tall scanned receipts.
internal fun pdfPreviewDimensions(width: Int, height: Int, requested: Int, budget: Int = 3 * MIB): Pair<Int, Int> {
  val w = width.coerceAtLeast(1).toDouble()
  val h = height.coerceAtLeast(1).toDouble()
  val scale = minOf(requested.coerceIn(320, 2400) / w, 8192.0 / h,
    kotlin.math.sqrt(budget.coerceIn(1, 3 * MIB).toDouble() / (w * h)))
  return (w * scale).toInt().coerceAtLeast(1) to (h * scale).toInt().coerceAtLeast(1)
}
