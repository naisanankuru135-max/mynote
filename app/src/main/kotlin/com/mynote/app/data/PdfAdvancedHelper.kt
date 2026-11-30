package com.mynote.app.data

import android.app.PendingIntent
import android.content.Context
import androidx.ink.brush.compose.composeColor
import androidx.ink.strokes.StrokeInput
import com.tom_roush.pdfbox.cos.COSArray
import com.tom_roush.pdfbox.cos.COSFloat
import com.tom_roush.pdfbox.cos.COSName
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.graphics.color.PDColor
import com.tom_roush.pdfbox.pdmodel.graphics.color.PDDeviceRGB
import com.tom_roush.pdfbox.pdmodel.interactive.action.PDActionGoTo
import com.tom_roush.pdfbox.pdmodel.interactive.action.PDActionURI
import com.tom_roush.pdfbox.pdmodel.interactive.annotation.PDAnnotationLink
import com.tom_roush.pdfbox.pdmodel.interactive.annotation.PDAnnotationMarkup
import com.tom_roush.pdfbox.pdmodel.interactive.documentnavigation.destination.PDPageDestination
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.OutputStream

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
   * Exports the notebook with standard PDF `/Ink` annotations (`PDAnnotationMarkup` + `InkList`)
   * so external desktop PDF readers can still select, move, or delete handwritten strokes (Item 27).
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
        val reusable = StrokeInput()

        for (layer in page.layers) {
          if (!layer.isVisible) continue
          val strokes = repository.loadLayerStrokes(document.meta.id, page.id, layer.id)
          for (timed in strokes) {
            val inp = timed.stroke.inputs
            if (inp.size <= 1) continue
            val pathCoords = COSArray()
            var minX = Float.POSITIVE_INFINITY
            var minY = Float.POSITIVE_INFINITY
            var maxX = Float.NEGATIVE_INFINITY
            var maxY = Float.NEGATIVE_INFINITY

            for (i in 0 until inp.size) {
              inp.populate(i, reusable)
              val px = box.lowerLeftX + reusable.x * sx
              val py = box.upperRightY - reusable.y * sy
              pathCoords.add(COSFloat(px))
              pathCoords.add(COSFloat(py))
              minX = minOf(minX, px)
              minY = minOf(minY, py)
              maxX = maxOf(maxX, px)
              maxY = maxOf(maxY, py)
            }
            val inkList = COSArray().apply { add(pathCoords) }
            val inkAnnot = PDAnnotationMarkup(
              com.tom_roush.pdfbox.cos.COSDictionary().apply {
                setItem(COSName.SUBTYPE, COSName.getPDFName("Ink"))
                setItem(COSName.getPDFName("InkList"), inkList)
              },
            )
            val brushColor = timed.stroke.brush.composeColor
            inkAnnot.color = PDColor(
              floatArrayOf(brushColor.red, brushColor.green, brushColor.blue),
              PDDeviceRGB.INSTANCE,
            )
            val pad = (timed.stroke.brush.size * sx).coerceAtLeast(4f)
            inkAnnot.rectangle = PDRectangle(minX - pad, minY - pad, (maxX - minX) + pad * 2f, (maxY - minY) + pad * 2f)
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
        )
      }
    } finally {
      tmpFile.delete()
    }
  }
}
