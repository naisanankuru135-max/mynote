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
    forceOverwrite: Boolean = true,
  ): Result<DriveBackupFile> = withContext(Dispatchers.IO) {
    val safeName = document.meta.title.replace(Regex("[^a-zA-Z0-9._\\-ぁ-んァ-ヶ一-龥]"), "_").ifBlank { "MyNote" }
    val fileName = "${safeName}_mirror.pdf"
    val tmpFile = File(context.cacheDir, "mirror_${document.meta.id}.pdf")
    try {
      ByteArrayOutputStream().use { bos ->
        PdfHelper.exportNotebookToPdf(
          repository = repository,
          document = document,
          outputStream = bos,
          includeBackground = true,
          includeTapes = false,
          context = context,
        )
        tmpFile.writeBytes(bos.toByteArray())
      }
      DriveAuthManager.executeWithAutoRetry(
        context = context,
        cachedToken = cachedToken,
        onTokenUpdated = onTokenUpdated,
        onNeedsConsent = onNeedsConsent,
      ) { activeToken ->
        GoogleDriveClient.uploadOrReplaceFile(
          accessToken = activeToken,
          fileName = fileName,
          file = tmpFile,
          mimeType = "application/pdf",
          expectedRemoteModifiedTime = expectedRemoteModifiedTime,
          forceOverwrite = forceOverwrite,
        )
      }
    } finally {
      tmpFile.delete()
    }
  }
}
