package com.mynote.app.ui.editor

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.mynote.app.data.*
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

/** Transparent sheets and edited PDFs keep their composited preview, avoiding double blending or stale text. */
@Composable
internal fun PdfDetailLayer(
  repository: NotebookRepository, notebookId: String, page: PageMeta, preview: Bitmap?,
  camera: CanvasCamera, density: Float, viewport: IntSize, inverted: Boolean, edited: Boolean,
) {
  val index = page.pdfPageIndex ?: return
  if (preview == null || edited || inverted || page.pdfOpacity < 1f || page.rotationDegrees % 90 != 0) return
  val scale = camera.zoom * density
  val x = (camera.panX + page.margin.leftDp * scale).roundToInt()
  val y = (camera.panY + page.margin.topDp * scale).roundToInt()
  val region = visiblePdfRegion(x, y, (page.effectiveWidthDp * scale).roundToInt(),
    (page.effectiveHeightDp * scale).roundToInt(), viewport.width, viewport.height,
    preview.width, minOf(1536 * 1024, previewPixelBudget(5))) ?: return
  key(page.id, preview, page.rotationDegrees, index, page.pdfSourceFileName, x, y, region) {
    val detail by produceState<Bitmap?>(null) {
      delay(180)
      WritingLoad.awaitIdle()
      val file = try {
        page.pdfSourceFileName?.takeIf { it.isNotBlank() }?.let {
          repository.getPdfSourceFile(notebookId, it)
        } ?: repository.getPdfFile(notebookId)
      } catch (_: IllegalArgumentException) { return@produceState }
      value = PdfHelper.renderRegion(file, index, page.rotationDegrees, x, y, region)
    }
    val image = detail?.asImageBitmap()
    if (image != null) Canvas(Modifier.fillMaxSize()) {
      drawImage(image, dstOffset = IntOffset(region.left, region.top), dstSize = IntSize(region.width, region.height))
    }
  }
}
