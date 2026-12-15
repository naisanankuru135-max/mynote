package com.mynote.app.data

import android.app.PendingIntent
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.RectF
import androidx.core.graphics.createBitmap
import androidx.ink.brush.compose.composeColor
import androidx.ink.strokes.StrokeInput
import com.tom_roush.pdfbox.cos.COSArray
import com.tom_roush.pdfbox.cos.COSDictionary
import com.tom_roush.pdfbox.cos.COSFloat
import com.tom_roush.pdfbox.cos.COSName
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.graphics.color.PDColor
import com.tom_roush.pdfbox.pdmodel.graphics.color.PDDeviceRGB
import com.tom_roush.pdfbox.pdmodel.graphics.image.LosslessFactory
import com.tom_roush.pdfbox.pdmodel.interactive.action.PDActionGoTo
import com.tom_roush.pdfbox.pdmodel.interactive.action.PDActionURI
import com.tom_roush.pdfbox.pdmodel.interactive.annotation.PDAnnotationLink
import com.tom_roush.pdfbox.pdmodel.interactive.annotation.PDAnnotationMarkup
import com.tom_roush.pdfbox.pdmodel.interactive.annotation.PDAppearanceDictionary
import com.tom_roush.pdfbox.pdmodel.interactive.annotation.PDAppearanceStream
import com.tom_roush.pdfbox.pdmodel.interactive.annotation.PDBorderStyleDictionary
import com.tom_roush.pdfbox.pdmodel.interactive.documentnavigation.destination.PDPageDestination
import com.tom_roush.pdfbox.pdmodel.interactive.documentnavigation.outline.PDOutlineItem
import com.tom_roush.pdfbox.text.PDFTextStripper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.OutputStream
import kotlin.math.roundToInt

data class PdfHyperlinkRect(
  val leftPt: Float,
  val topPt: Float,
  val rightPt: Float,
  val bottomPt: Float,
  val targetPageIndex: Int?,
  val externalUrl: String?,
  val pageWidthPt: Float,
  val pageHeightPt: Float,
)

/**
 * Advanced PDF capabilities for v3.0:
 * - Item 18: Extract internal/external PDF hyperlinks (digital planner tabs & clickable citations)
 * - Item 26: Automatic PDF mirror sync into `MyNote_Backups` / Drive
 * - Item 27: Export handwritten strokes as standard editable PDF `/Ink` annotations
 */
object PdfAdvancedHelper {

  suspend fun extractHyperlinks(
    pdfFile: File,
    pdfPageIndex: Int,
  ): List<PdfHyperlinkRect> = withContext(Dispatchers.IO) {
    if (!pdfFile.exists() || pdfPageIndex < 0) return@withContext emptyList()
    runCatching {
      PDDocument.load(pdfFile).use { doc ->
        if (pdfPageIndex >= doc.numberOfPages) return@use emptyList()
        val page = doc.getPage(pdfPageIndex)
        val box = page.cropBox ?: page.mediaBox
        val pageW = box.width.coerceAtLeast(1f)
        val pageH = box.height.coerceAtLeast(1f)

        val out = mutableListOf<PdfHyperlinkRect>()
        for (annot in page.annotations) {
          if (annot !is PDAnnotationLink) continue
          val rect = annot.rectangle ?: continue
          var targetIdx: Int? = null
          var uri: String? = null

          when (val act = annot.action) {
            is PDActionURI -> uri = act.uri?.takeIf { it.isNotBlank() }
            is PDActionGoTo -> {
              val dest = act.destination
              if (dest is PDPageDestination) {
                val p = dest.page
                if (p != null) {
                  val idx = doc.pages.indexOf(p)
                  if (idx >= 0) targetIdx = idx
                } else if (dest.pageNumber >= 0) {
                  targetIdx = dest.pageNumber
                }
              }
            }
          }
          if (targetIdx == null && uri == null) {
            val dest = annot.destination
            if (dest is PDPageDestination) {
              val p = dest.page
              val idx = if (p != null) doc.pages.indexOf(p) else dest.pageNumber
              if (idx >= 0) targetIdx = idx
            }
          }
          if (targetIdx != null || uri != null) {
            out.add(
              PdfHyperlinkRect(
                leftPt = (rect.lowerLeftX - box.lowerLeftX).coerceIn(0f, pageW),
                topPt = (box.upperRightY - rect.upperRightY).coerceIn(0f, pageH),
                rightPt = (rect.upperRightX - box.lowerLeftX).coerceIn(0f, pageW),
                bottomPt = (box.upperRightY - rect.lowerLeftY).coerceIn(0f, pageH),
                targetPageIndex = targetIdx,
                externalUrl = uri,
                pageWidthPt = pageW,
                pageHeightPt = pageH,
              ),
            )
          }
        }
        out
      }
    }.getOrDefault(emptyList())
  }

  /**
   * Extracts embedded PDF outline hierarchy (`PDDocumentCatalog.documentOutline`) into
   * navigable [ExcerptBookmark] entries (`R4-06`).
   */
  suspend fun extractOutlineBookmarks(
    pdfFile: File,
  ): List<ExcerptBookmark> = withContext(Dispatchers.IO) {
    if (!pdfFile.exists()) return@withContext emptyList()
    runCatching {
      PDDocument.load(pdfFile).use { doc ->
        val rootOutline = doc.documentCatalog?.documentOutline ?: return@use emptyList()
        val out = mutableListOf<ExcerptBookmark>()
        fun walk(item: PDOutlineItem?, depth: Int) {
          var cur = item
          while (cur != null && out.size < 300) {
            val destPage = runCatching { cur.findDestinationPage(doc) }.getOrNull()
            val pageIdx = if (destPage != null) doc.pages.indexOf(destPage) else -1
            val rawTitle = cur.title?.trim().orEmpty()
            if (rawTitle.isNotEmpty() && pageIdx in 0 until doc.numberOfPages) {
              val prefix = if (depth > 0) "  ".repeat(depth.coerceAtMost(4)) else ""
              out.add(
                ExcerptBookmark(
                  label = "$prefix$rawTitle".take(120),
                  pageIndex = pageIdx,
                  worldX = 0f,
                  worldY = 0f,
                  isOutlineHeading = true,
                ),
              )
            }
            if (depth < 4) {
              walk(cur.firstChild, depth + 1)
            }
            cur = cur.nextSibling
          }
        }
        walk(rootOutline.firstChild, 0)
        out
      }
    }.getOrDefault(emptyList())
  }

  /**
   * Extracts per-page body text from [pdfFile] for instant cached cross-notebook search (`R4-07`).
   */
  suspend fun extractPageTexts(
    pdfFile: File,
    maxCharsPerPage: Int = 8_000,
  ): Map<Int, String> = withContext(Dispatchers.IO) {
    if (!pdfFile.exists()) return@withContext emptyMap()
    runCatching {
      PDDocument.load(pdfFile).use { doc ->
        val count = doc.numberOfPages
        val stripper = PDFTextStripper()
        val map = LinkedHashMap<Int, String>(count)
        for (p in 0 until count) {
          stripper.startPage = p + 1
          stripper.endPage = p + 1
          val txt = runCatching { stripper.getText(doc) }
            .getOrNull()
            ?.replace(Regex("\\s+"), " ")
            ?.trim()
            .orEmpty()
          if (txt.isNotEmpty()) {
            map[p] = txt.take(maxCharsPerPage)
          }
        }
        map
      }
    }.getOrDefault(emptyMap())
  }

  /**
   * Exports the notebook with standard PDF `/Ink` annotations (`PDAnnotationMarkup` + `InkList`),
   * `/BS` stroke width, `/AP` appearance streams, and background templates + structured objects (`R1-19`).
   */
  suspend fun exportEditableInkAnnotationPdf(
    repository: NotebookRepository,
    document: NotebookDocument,
    outputStream: OutputStream,
    context: Context?,
  ) = withContext(Dispatchers.IO) {
    val outDoc = PDDocument()
    val openSrc = mutableMapOf<String, PDDocument>()
    try {
      for (page in document.pages) {
        val objects = repository.loadPageObjects(document.meta.id, page.id)
        val pdfIdx = page.pdfPageIndex
        val hasPdfBacking = (document.meta.hasPdf || page.pdfSourceFileName != null) && pdfIdx != null
        val pdPage: PDPage = if ((document.meta.hasPdf || page.pdfSourceFileName != null) && pdfIdx != null) {
          val srcFile = if (!page.pdfSourceFileName.isNullOrBlank()) {
            repository.getPdfSourceFile(document.meta.id, page.pdfSourceFileName)
          } else {
            repository.getPdfFile(document.meta.id)
          }
          val srcDoc = openSrc.getOrPut(srcFile.absolutePath) { PDDocument.load(srcFile) }
          if (pdfIdx in 0 until srcDoc.numberOfPages) {
            outDoc.importPage(srcDoc.getPage(pdfIdx)).also { imported ->
              if (objects.pdfTextEdits.isNotEmpty()) {
                PdfDirectTextEditor.rewritePageContentStream(
                  doc = outDoc,
                  page = imported,
                  edits = objects.pdfTextEdits,
                  context = context,
                  userFontDir = repository.getFontDir(),
                )
              }
            }
          } else {
            PDPage(PDRectangle(page.totalWidthDp, page.totalHeightDp)).also { outDoc.addPage(it) }
          }
        } else {
          PDPage(PDRectangle(page.totalWidthDp, page.totalHeightDp)).also { outDoc.addPage(it) }
        }

        val box = pdPage.cropBox ?: pdPage.mediaBox
        val sx = box.width / page.totalWidthDp.coerceAtLeast(1f)
        val sy = box.height / page.totalHeightDp.coerceAtLeast(1f)

        // Render paper template (for non-PDF pages) + under/over-ink objects (shapes, images, tables, textboxes, sticky notes, tapes)
        val hasStructuredObjects = objects.backgroundDecors.isNotEmpty() ||
          objects.images.isNotEmpty() ||
          objects.shapes.isNotEmpty() ||
          objects.tables.isNotEmpty() ||
          objects.textBoxes.isNotEmpty() ||
          objects.stickyNotes.isNotEmpty() ||
          objects.tapes.any { !it.isRevealed }
        val effTemplate = page.templateOverride ?: document.meta.template
        val needsBackdropBitmap = (!hasPdfBacking && (page.showTemplateLines || !page.customSvgTemplate.isNullOrBlank() || (page.backgroundColorHex ?: document.meta.paperBackgroundColorHex) != 0xFFFFFEFBL)) || hasStructuredObjects
        if (needsBackdropBitmap) {
          val scalePx = 1.5f
          val wPx = (page.totalWidthDp * scalePx).roundToInt().coerceIn(200, 2000)
          val hPx = (page.totalHeightDp * scalePx).roundToInt().coerceIn(200, 2800)
          val bmp = createBitmap(wPx, hPx)
          try {
            bmp.eraseColor(Color.TRANSPARENT)
            val canvas = Canvas(bmp)
            val isDark = effTemplate.isDark || (page.paperTexture ?: document.meta.paperTexture) == PaperTexture.CHALKBOARD || PdfHelper.isColorDark((page.backgroundColorHex ?: document.meta.paperBackgroundColorHex).toInt())
            if (!hasPdfBacking) {
              val bgCol = when {
                (page.paperTexture ?: document.meta.paperTexture) == PaperTexture.CHALKBOARD -> Color.rgb(30, 58, 47)
                (page.paperTexture ?: document.meta.paperTexture) == PaperTexture.CRAFT -> Color.rgb(243, 225, 200)
                (page.paperTexture ?: document.meta.paperTexture) == PaperTexture.CREAM -> Color.rgb(253, 246, 227)
                effTemplate.isDark -> Color.rgb(29, 32, 38)
                else -> (page.backgroundColorHex ?: document.meta.paperBackgroundColorHex).toInt()
              }
              canvas.drawColor(bgCol)
              if (!page.customSvgTemplate.isNullOrBlank()) {
                SvgRenderer.renderToCanvas(canvas, page.customSvgTemplate, RectF(0f, 0f, wPx.toFloat(), hPx.toFloat()))
              } else if (page.showTemplateLines) {
                PdfHelper.drawTemplateLines(
                  canvas = canvas,
                  template = effTemplate,
                  isDark = isDark,
                  wPx = wPx.toFloat(),
                  hPx = hPx.toFloat(),
                  scale = scalePx,
                  customLineColorHex = page.gridLineColorHex,
                  lineAlpha = page.gridLineAlpha,
                )
              }
            }
            BackgroundDecorRenderer.drawToCanvas(
              canvas = canvas,
              decors = objects.backgroundDecors,
              scalePxPerDp = scalePx,
              resolveMediaFile = { fn -> repository.resolveMediaFile(document.meta.id, fn) },
              pageBoundsPx = RectF(0f, 0f, wPx.toFloat(), hPx.toFloat()),
            )
            PdfHelper.drawUnderInkObjects(
              canvas = canvas,
              objects = objects,
              scale = scalePx,
              isDarkBg = !hasPdfBacking && isDark,
              resolveMediaFile = { fn -> repository.resolveMediaFile(document.meta.id, fn) },
              fontDir = repository.getFontDir(),
              jpegQuality = 95,
            )
            PdfHelper.drawOverInkObjects(canvas, objects, scalePx, includeTapes = true)
            val pdImg = LosslessFactory.createFromImage(outDoc, bmp)
            PDPageContentStream(outDoc, pdPage, PDPageContentStream.AppendMode.PREPEND, true, true).takeIf { !hasPdfBacking }?.close()
            PDPageContentStream(outDoc, pdPage, PDPageContentStream.AppendMode.APPEND, true, true).use { cs ->
              cs.drawImage(pdImg, box.lowerLeftX, box.lowerLeftY, box.width, box.height)
            }
          } finally {
            bmp.recycle()
          }
        }

        val reusable = StrokeInput()
        for (layer in page.layers) {
          if (!layer.isVisible) continue
          val strokes = repository.loadLayerStrokes(document.meta.id, page.id, layer.id)
          for (timed in strokes) {
            val inp = timed.stroke.inputs
            if (inp.size <= 1) continue
            val pathCoords = COSArray()
            val pts = ArrayList<Pair<Float, Float>>(inp.size)
            var minX = Float.POSITIVE_INFINITY
            var minY = Float.POSITIVE_INFINITY
            var maxX = Float.NEGATIVE_INFINITY
            var maxY = Float.NEGATIVE_INFINITY

            for (i in 0 until inp.size) {
              inp.populate(i, reusable)
              val px = box.lowerLeftX + reusable.x * sx
              val py = box.upperRightY - reusable.y * sy
              pts.add(px to py)
              pathCoords.add(COSFloat(px))
              pathCoords.add(COSFloat(py))
              minX = minOf(minX, px)
              minY = minOf(minY, py)
              maxX = maxOf(maxX, px)
              maxY = maxOf(maxY, py)
            }
            val inkList = COSArray().apply { add(pathCoords) }
            val inkAnnot = PDAnnotationMarkup(
              COSDictionary().apply {
                setItem(COSName.SUBTYPE, COSName.getPDFName("Ink"))
                setItem(COSName.getPDFName("InkList"), inkList)
              },
            )
            val brushColor = timed.stroke.brush.composeColor
            val lineW = (timed.stroke.brush.size * sx).coerceAtLeast(0.8f)
            inkAnnot.color = PDColor(
              floatArrayOf(brushColor.red, brushColor.green, brushColor.blue),
              PDDeviceRGB.INSTANCE,
            )
            inkAnnot.constantOpacity = (brushColor.alpha * layer.opacity).coerceIn(0.05f, 1f)
            inkAnnot.borderStyle = PDBorderStyleDictionary().apply { width = lineW }

            val pad = maxOf(4f, lineW * 1.2f)
            val annotRect = PDRectangle(minX - pad, minY - pad, (maxX - minX) + pad * 2f, (maxY - minY) + pad * 2f)
            inkAnnot.rectangle = annotRect

            // Build explicit /AP normal appearance stream for consistent cross-viewer rendering
            val apStream = PDAppearanceStream(outDoc).apply {
              bBox = annotRect
              setResources(com.tom_roush.pdfbox.pdmodel.PDResources())
            }
            PDPageContentStream(outDoc, apStream).use { apCs ->
              apCs.setStrokingColor(brushColor.red, brushColor.green, brushColor.blue)
              apCs.setLineWidth(lineW)
              apCs.setLineCapStyle(1)
              apCs.setLineJoinStyle(1)
              apCs.moveTo(pts[0].first, pts[0].second)
              for (k in 1 until pts.size) {
                apCs.lineTo(pts[k].first, pts[k].second)
              }
              apCs.stroke()
            }
            inkAnnot.appearance = PDAppearanceDictionary().apply {
              setNormalAppearance(apStream)
            }
            pdPage.annotations.add(inkAnnot)
          }
        }
      }
      outDoc.save(outputStream)
    } finally {
      openSrc.values.forEach { runCatching { it.close() } }
      outDoc.close()
    }
  }

  /**
   * Mirrors a readable PDF snapshot of [document] to the user's Google Drive `MyNote_Backups`
   * folder using auto-OAuth token management (Item 26).
   */
  suspend fun mirrorNotebookPdfToDrive(
    context: Context,
    repository: NotebookRepository,
    document: NotebookDocument,
    cachedToken: String,
    onTokenUpdated: suspend (String) -> Unit,
    onNeedsConsent: (PendingIntent) -> Unit,
    expectedRemoteModifiedTime: String? = null,
    forceOverwrite: Boolean = false,
    expectedRemoteId: String? = null,
    saveCopy: Boolean = false,
  ): Result<DriveBackupFile> = withContext(Dispatchers.IO) {
    val safeName = document.meta.title.replace(Regex("[^a-zA-Z0-9._\\-ぁ-んァ-ヶ一-龥]"), "_").ifBlank { "MyNote" }
    val fileName = if (saveCopy) "${safeName}_端末版_${System.currentTimeMillis()}.pdf" else "${safeName}_mirror.pdf"
    val tmpFile = try {
      File.createTempFile("mirror_", ".pdf", context.cacheDir)
    } catch (io: java.io.IOException) {
      return@withContext Result.failure(io)
    }
    try {
      tmpFile.outputStream().buffered().use { bos ->
        PdfHelper.exportNotebookToPdf(
          repository = repository,
          document = document,
          outputStream = bos,
          includeBackground = true,
          includeTapes = false,
          context = context,
        )

      }
      val allFolders = runCatching { repository.folders.first() }.getOrDefault(emptyList())
      val segments = SafFolderSyncManager.buildRelativeFolderSegments(document.meta.folderId, allFolders)
      DriveAuthManager.executeWithAutoRetry(
        context = context,
        cachedToken = cachedToken,
        onTokenUpdated = onTokenUpdated,
        onNeedsConsent = onNeedsConsent,
      ) { activeToken ->
        val folderId = if (segments.isNotEmpty()) {
          GoogleDriveClient.ensureFolderPath(activeToken, segments, rootFolderName = "MyNote_PDF")
        } else {
          GoogleDriveClient.ensureSyncFolder(activeToken, folderName = "MyNote_PDF")
        }
        val destination = folderId.getOrElse { return@executeWithAutoRetry Result.failure<DriveBackupFile>(it) }
        GoogleDriveClient.uploadOrReplaceFile(
          accessToken = activeToken,
          fileName = fileName,
          file = tmpFile,
          mimeType = "application/pdf",
          expectedRemoteId = expectedRemoteId,
          expectedRemoteModifiedTime = expectedRemoteModifiedTime,
          forceOverwrite = forceOverwrite,
          targetFolderId = destination,
        )
      }
    } catch (cancelled: kotlinx.coroutines.CancellationException) {
      throw cancelled
    } catch (error: Exception) {
      Result.failure(error)
    } finally {
      tmpFile.delete()
    }
  }

  /**
   * Result of importing existing annotations (highlights, sticky/text comments, ink/free text)
   * from an external PDF page (`G-25`).
   */
  data class ImportedPdfAnnotations(
    val highlights: List<PdfHighlightItem> = emptyList(),
    val stickyNotes: List<StickyNoteItem> = emptyList(),
    val textBoxes: List<TextBoxItem> = emptyList(),
  )

  /**
   * C-18: Automatically detects unnecessary white margins around PDF content on [pdfPageIndex]
   * and returns negative [PageMargin] offsets (clamped within [-120f, 0f]) preserving comfortable padding.
   */
  suspend fun detectAutoTrimMarginDp(
    pdfFile: File,
    pdfPageIndex: Int,
    pageWidthDp: Float,
    pageHeightDp: Float,
    keepPaddingDp: Float = 8f,
  ): PageMargin = withContext(Dispatchers.IO) {
    if (!pdfFile.exists() || pageWidthDp <= 0f || pageHeightDp <= 0f) return@withContext PageMargin()
    runCatching {
      android.os.ParcelFileDescriptor.open(pdfFile, android.os.ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
        android.graphics.pdf.PdfRenderer(pfd).use { renderer ->
          if (pdfPageIndex !in 0 until renderer.pageCount) return@withContext PageMargin()
          renderer.openPage(pdfPageIndex).use { page ->
            val sampleW = 240
            val sampleH = ((page.height.toFloat() / page.width.coerceAtLeast(1)) * sampleW)
              .toInt().coerceIn(80, 420)
            val bmp = android.graphics.Bitmap.createBitmap(
              sampleW,
              sampleH,
              android.graphics.Bitmap.Config.ARGB_8888,
            )
            try {
              bmp.eraseColor(android.graphics.Color.WHITE)
              page.render(bmp, null, null, android.graphics.pdf.PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
              val pixels = IntArray(sampleW * sampleH)
              bmp.getPixels(pixels, 0, sampleW, 0, 0, sampleW, sampleH)
              var minX = sampleW
              var maxX = -1
              var minY = sampleH
              var maxY = -1
              for (y in 0 until sampleH) {
                val rowOff = y * sampleW
                for (x in 0 until sampleW) {
                  val c = pixels[rowOff + x]
                  val r = (c shr 16) and 0xFF
                  val g = (c shr 8) and 0xFF
                  val b = c and 0xFF
                  if (r < 242 || g < 242 || b < 242) {
                    if (x < minX) minX = x
                    if (x > maxX) maxX = x
                    if (y < minY) minY = y
                    if (y > maxY) maxY = y
                  }
                }
              }
              if (maxX <= minX || maxY <= minY) return@withContext PageMargin()
              val leftWhiteDp = (minX.toFloat() / sampleW) * pageWidthDp
              val rightWhiteDp = ((sampleW - 1 - maxX).toFloat() / sampleW) * pageWidthDp
              val topWhiteDp = (minY.toFloat() / sampleH) * pageHeightDp
              val bottomWhiteDp = ((sampleH - 1 - maxY).toFloat() / sampleH) * pageHeightDp
              PageMargin(
                leftDp = -(leftWhiteDp - keepPaddingDp).coerceIn(0f, 120f),
                topDp = -(topWhiteDp - keepPaddingDp).coerceIn(0f, 120f),
                rightDp = -(rightWhiteDp - keepPaddingDp).coerceIn(0f, 120f),
                bottomDp = -(bottomWhiteDp - keepPaddingDp).coerceIn(0f, 120f),
              )
            } finally {
              bmp.recycle()
            }
          }
        }
      }
    }.getOrDefault(PageMargin())
  }

  /**
   * G-25: Merges multiple PDF files in order into [destFile]. Returns total page count.
   */
  suspend fun mergePdfFiles(
    sourceFiles: List<File>,
    destFile: File,
  ): Int = withContext(Dispatchers.IO) {
    val validFiles = sourceFiles.filter { it.exists() && it.length() > 0L }
    if (validFiles.isEmpty()) return@withContext 0
    destFile.parentFile?.mkdirs()
    val outDoc = PDDocument()
    val openedDocs = mutableListOf<PDDocument>()
    var totalPages = 0
    try {
      for (file in validFiles) {
        val src = PDDocument.load(file)
        openedDocs += src
        for (i in 0 until src.numberOfPages) {
          outDoc.importPage(src.getPage(i))
          totalPages++
        }
      }
      outDoc.save(destFile)
      totalPages
    } finally {
      runCatching { outDoc.close() }
      openedDocs.forEach { runCatching { it.close() } }
    }
  }

  /**
   * G-25: Extracts the specified 1-based page numbers from [sourcePdf] into [destFile].
   * Returns number of extracted pages.
   */
  suspend fun extractPdfPages(
    sourcePdf: File,
    oneBasedPages: List<Int>,
    destFile: File,
  ): Int = withContext(Dispatchers.IO) {
    if (!sourcePdf.exists() || oneBasedPages.isEmpty()) return@withContext 0
    destFile.parentFile?.mkdirs()
    val outDoc = PDDocument()
    var count = 0
    PDDocument.load(sourcePdf).use { src ->
      try {
        val uniqueIndices = oneBasedPages
          .map { it - 1 }
          .filter { it in 0 until src.numberOfPages }
          .distinct()
          .sorted()
        for (idx in uniqueIndices) {
          outDoc.importPage(src.getPage(idx))
          count++
        }
        if (count > 0) outDoc.save(destFile)
      } finally {
        runCatching { outDoc.close() }
      }
    }
    count
  }

  /**
   * G-25: Imports Highlight, Underline, StrikeOut, Squiggly, Text (sticky note), and FreeText
   * annotations embedded inside [pdfFile] at [pdfPageIndex].
   */
  suspend fun importExternalPdfAnnotations(
    pdfFile: File,
    pdfPageIndex: Int,
    pageWidthDp: Float,
    pageHeightDp: Float,
  ): ImportedPdfAnnotations = withContext(Dispatchers.IO) {
    if (!pdfFile.exists()) return@withContext ImportedPdfAnnotations()
    runCatching {
      PDDocument.load(pdfFile).use { doc ->
        if (pdfPageIndex !in 0 until doc.numberOfPages) return@withContext ImportedPdfAnnotations()
        val page = doc.getPage(pdfPageIndex)
        val mediaBox = page.cropBox ?: page.mediaBox ?: PDRectangle(pageWidthDp, pageHeightDp)
        val pdfW = mediaBox.width.coerceAtLeast(1f)
        val pdfH = mediaBox.height.coerceAtLeast(1f)
        val scaleX = pageWidthDp / pdfW
        val scaleY = pageHeightDp / pdfH

        val highlights = mutableListOf<PdfHighlightItem>()
        val stickies = mutableListOf<StickyNoteItem>()
        val textBoxes = mutableListOf<TextBoxItem>()

        for (ann in page.annotations) {
          val subtype = ann.subtype ?: continue
          val rect = ann.rectangle ?: continue
          val leftDp = ((rect.lowerLeftX - mediaBox.lowerLeftX) * scaleX).coerceIn(0f, pageWidthDp)
          val rightDp = ((rect.upperRightX - mediaBox.lowerLeftX) * scaleX).coerceIn(leftDp + 4f, pageWidthDp)
          val topDp = ((mediaBox.upperRightY - rect.upperRightY) * scaleY).coerceIn(0f, pageHeightDp)
          val bottomDp = ((mediaBox.upperRightY - rect.lowerLeftY) * scaleY).coerceIn(topDp + 4f, pageHeightDp)
          val colorArr = ann.color?.components
          val colorHex = if (colorArr != null && colorArr.size >= 3) {
            val r = (colorArr[0] * 255f).toInt().coerceIn(0, 255)
            val g = (colorArr[1] * 255f).toInt().coerceIn(0, 255)
            val b = (colorArr[2] * 255f).toInt().coerceIn(0, 255)
            (0xFFL shl 24) or (r.toLong() shl 16) or (g.toLong() shl 8) or b.toLong()
          } else {
            0xFFFDF266L
          }
          val contents = ann.contents?.trim().orEmpty()
          when (subtype) {
            "Highlight", "Underline", "StrikeOut", "Squiggly" -> {
              val style = if (subtype == "Underline" || subtype == "StrikeOut") {
                PdfHighlightStyle.UNDERLINE
              } else {
                PdfHighlightStyle.HIGHLIGHT
              }
              val quadArray = ann.cosObject.getDictionaryObject(COSName.QUADPOINTS) as? COSArray
              var hlAdded = false
              if (quadArray != null && quadArray.size() >= 8) {
                for (q in 0 until quadArray.size() / 8) {
                  val xs = listOf(0, 2, 4, 6).mapNotNull { idx ->
                    (quadArray.getObject(q * 8 + idx) as? com.tom_roush.pdfbox.cos.COSNumber)?.floatValue()
                  }
                  val ys = listOf(1, 3, 5, 7).mapNotNull { idx ->
                    (quadArray.getObject(q * 8 + idx) as? com.tom_roush.pdfbox.cos.COSNumber)?.floatValue()
                  }
                  if (xs.size == 4 && ys.size == 4) {
                    val ql = ((xs.min() - mediaBox.lowerLeftX) * scaleX).coerceIn(0f, pageWidthDp)
                    val qr = ((xs.max() - mediaBox.lowerLeftX) * scaleX).coerceIn(ql + 4f, pageWidthDp)
                    val qt = ((mediaBox.upperRightY - ys.max()) * scaleY).coerceIn(0f, pageHeightDp)
                    val qb = ((mediaBox.upperRightY - ys.min()) * scaleY).coerceIn(qt + 4f, pageHeightDp)
                    highlights += PdfHighlightItem(
                      rectLeftDp = ql,
                      rectTopDp = qt,
                      rectRightDp = qr,
                      rectBottomDp = qb,
                      colorHex = colorHex,
                      style = style,
                      extractedText = contents,
                      dictionaryNote = contents,
                    )
                    hlAdded = true
                  }
                }
              }
              if (!hlAdded) {
                highlights += PdfHighlightItem(
                  rectLeftDp = leftDp,
                  rectTopDp = topDp,
                  rectRightDp = rightDp,
                  rectBottomDp = bottomDp,
                  colorHex = colorHex,
                  style = style,
                  extractedText = contents,
                  dictionaryNote = contents,
                )
              }
            }
            "Text" -> {
              if (contents.isNotBlank()) {
                stickies += StickyNoteItem(
                  x = leftDp,
                  y = topDp,
                  title = "PDF注釈",
                  body = contents,
                  colorHex = 0xFFFFF59DL,
                  widthDp = 180f,
                  heightDp = 120f,
                )
              }
            }
            "FreeText" -> {
              if (contents.isNotBlank()) {
                textBoxes += TextBoxItem(
                  x = leftDp,
                  y = topDp,
                  widthDp = (rightDp - leftDp).coerceAtLeast(100f),
                  text = contents,
                  textColorHex = 0xFF1F242DL,
                )
              }
            }
          }
        }
        ImportedPdfAnnotations(highlights = highlights, stickyNotes = stickies, textBoxes = textBoxes)
      }
    }.getOrDefault(ImportedPdfAnnotations())
  }
}
