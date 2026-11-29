package com.mynote.app.ui.editor

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.mynote.app.data.NotebookMode
import com.mynote.app.data.PageMargin
import com.mynote.app.data.PaperTemplate
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt

/**
 * Vector background renderer for finite [NotebookMode.PAGED] sheets (including imported PDFs
 * with expandable/trimmable [PageMargin]) and unbounded [NotebookMode.INFINITE] canvases.
 */
@Composable
fun PaperBackgroundCanvas(
  mode: NotebookMode,
  template: PaperTemplate,
  camera: CanvasCamera,
  pageWidthDp: Float,
  pageHeightDp: Float,
  pageMargin: PageMargin,
  pdfBitmap: Bitmap?,
  smartInversion: Boolean,
  modifier: Modifier = Modifier,
) {
  val pdfImageBitmap = remember(pdfBitmap) { pdfBitmap?.asImageBitmap() }
  val smartInvertFilter = remember {
    // Invert lightness while preserving gentle contrast for eye protection
    ColorFilter.colorMatrix(
      ColorMatrix(
        floatArrayOf(
          -0.9f, 0f, 0f, 0f, 235f,
          0f, -0.9f, 0f, 0f, 235f,
          0f, 0f, -0.9f, 0f, 235f,
          0f, 0f, 0f, 1f, 0f,
        ),
      ),
    )
  }

  Canvas(modifier = modifier.fillMaxSize()) {
    val density = this.density
    val scale = camera.zoom * density
    val effectiveDark = if (smartInversion) !template.isDark else template.isDark

    val deskColor = if (effectiveDark) Color(0xFF121417) else Color(0xFFE7EAEE)
    val paperColor = if (effectiveDark) Color(0xFF1D2026) else Color(0xFFFFFEFB)
    val lineColor = if (effectiveDark) Color(0xFF333944) else Color(0xFFD5DCE4)
    val accentLineColor = if (effectiveDark) Color(0xFF8E4D58) else Color(0xFFE58A94)

    if (mode == NotebookMode.INFINITE) {
      drawRect(color = paperColor)
      drawInfinitePattern(
        template = template,
        camera = camera,
        scale = scale,
        lineColor = lineColor,
        accentLineColor = accentLineColor,
      )
    } else {
      drawRect(color = deskColor)
      val totalWidthDp = (pageWidthDp + pageMargin.leftDp + pageMargin.rightDp).coerceAtLeast(160f)
      val totalHeightDp = (pageHeightDp + pageMargin.topDp + pageMargin.bottomDp).coerceAtLeast(160f)
      val topLeft = camera.worldToScreenPoint(Offset.Zero, density)
      val sheetSize = Size(totalWidthDp * scale, totalHeightDp * scale)

      drawRect(
        color = Color.Black.copy(alpha = if (effectiveDark) 0.45f else 0.14f),
        topLeft = Offset(topLeft.x + 4f * density, topLeft.y + 6f * density),
        size = sheetSize,
      )
      drawRect(
        color = paperColor,
        topLeft = topLeft,
        size = sheetSize,
      )

      clipRect(
        left = topLeft.x,
        top = topLeft.y,
        right = topLeft.x + sheetSize.width,
        bottom = topLeft.y + sheetSize.height,
      ) {
        if (pdfImageBitmap != null) {
          val dstLeft = (topLeft.x + pageMargin.leftDp * scale).roundToInt()
          val dstTop = (topLeft.y + pageMargin.topDp * scale).roundToInt()
          val dstW = (pageWidthDp * scale).roundToInt().coerceAtLeast(1)
          val dstH = (pageHeightDp * scale).roundToInt().coerceAtLeast(1)
          drawImage(
            image = pdfImageBitmap,
            dstOffset = IntOffset(dstLeft, dstTop),
            dstSize = IntSize(dstW, dstH),
            colorFilter = if (smartInversion) smartInvertFilter else null,
          )
        } else {
          drawPagedPattern(
            template = template,
            origin = topLeft,
            pageWidthDp = totalWidthDp,
            pageHeightDp = totalHeightDp,
            scale = scale,
            lineColor = lineColor,
            accentLineColor = accentLineColor,
          )
        }
      }
    }
  }
}

private fun DrawScope.drawInfinitePattern(
  template: PaperTemplate,
  camera: CanvasCamera,
  scale: Float,
  lineColor: Color,
  accentLineColor: Color,
) {
  if (template == PaperTemplate.BLANK) return
  val spacingDp = when (template) {
    PaperTemplate.RULED -> 32f
    PaperTemplate.GRID, PaperTemplate.DARK_GRID -> 24f
    PaperTemplate.DOT -> 24f
    PaperTemplate.CORNELL -> 28f
    PaperTemplate.BLANK -> return
  }

  val topLeftWorld = camera.screenToWorldPoint(Offset.Zero, density)
  val bottomRightWorld = camera.screenToWorldPoint(Offset(size.width, size.height), density)

  val startX = floor(topLeftWorld.x / spacingDp).toInt()
  val endX = ceil(bottomRightWorld.x / spacingDp).toInt()
  val startY = floor(topLeftWorld.y / spacingDp).toInt()
  val endY = ceil(bottomRightWorld.y / spacingDp).toInt()
  val strokeWidth = (1f).coerceAtLeast(0.75f * scale.coerceAtMost(1.5f))

  when (template) {
    PaperTemplate.RULED, PaperTemplate.CORNELL -> {
      var lineStep = 1
      while ((endY - startY) / lineStep > 160) lineStep *= 2
      for (yIdx in startY..endY step lineStep) {
        val sy = (yIdx * spacingDp) * scale + camera.panY
        drawLine(lineColor, Offset(0f, sy), Offset(size.width, sy), strokeWidth = strokeWidth)
      }
      if (template == PaperTemplate.CORNELL) {
        val cueX = 180f * scale + camera.panX
        drawLine(accentLineColor, Offset(cueX, 0f), Offset(cueX, size.height), strokeWidth = strokeWidth * 1.4f)
      }
    }
    PaperTemplate.GRID, PaperTemplate.DARK_GRID -> {
      var lineStep = 1
      while (maxOf(endX - startX, endY - startY) / lineStep > 160) lineStep *= 2
      for (xIdx in startX..endX step lineStep) {
        val sx = (xIdx * spacingDp) * scale + camera.panX
        drawLine(lineColor, Offset(sx, 0f), Offset(sx, size.height), strokeWidth = strokeWidth)
      }
      for (yIdx in startY..endY step lineStep) {
        val sy = (yIdx * spacingDp) * scale + camera.panY
        drawLine(lineColor, Offset(0f, sy), Offset(size.width, sy), strokeWidth = strokeWidth)
      }
    }
    PaperTemplate.DOT -> {
      val radius = (1.3f * scale).coerceIn(1.2f, 3.2f)
      var step = 1
      while (((endX - startX).toLong() / step + 1L) * ((endY - startY).toLong() / step + 1L) > 2500L) {
        step *= 2
      }
      for (xIdx in startX..endX step step) {
        val sx = (xIdx * spacingDp) * scale + camera.panX
        for (yIdx in startY..endY step step) {
          val sy = (yIdx * spacingDp) * scale + camera.panY
          drawCircle(lineColor, radius = radius, center = Offset(sx, sy))
        }
      }
    }
    PaperTemplate.BLANK -> Unit
  }
}

private fun DrawScope.drawPagedPattern(
  template: PaperTemplate,
  origin: Offset,
  pageWidthDp: Float,
  pageHeightDp: Float,
  scale: Float,
  lineColor: Color,
  accentLineColor: Color,
) {
  if (template == PaperTemplate.BLANK) return
  val strokeWidth = (1f * (scale / density).coerceIn(0.6f, 1.5f))
  val right = origin.x + pageWidthDp * scale
  val bottom = origin.y + pageHeightDp * scale

  when (template) {
    PaperTemplate.RULED -> {
      val topMargin = 84f
      val step = 30f
      var y = topMargin
      drawLine(
        accentLineColor,
        Offset(origin.x, origin.y + topMargin * scale),
        Offset(right, origin.y + topMargin * scale),
        strokeWidth = strokeWidth * 1.4f,
      )
      while (y <= pageHeightDp - 40f) {
        val sy = origin.y + y * scale
        drawLine(lineColor, Offset(origin.x, sy), Offset(right, sy), strokeWidth = strokeWidth)
        y += step
      }
    }
    PaperTemplate.GRID, PaperTemplate.DARK_GRID -> {
      val step = 24f
      var x = step
      while (x < pageWidthDp) {
        val sx = origin.x + x * scale
        drawLine(lineColor, Offset(sx, origin.y), Offset(sx, bottom), strokeWidth = strokeWidth)
        x += step
      }
      var y = step
      while (y < pageHeightDp) {
        val sy = origin.y + y * scale
        drawLine(lineColor, Offset(origin.x, sy), Offset(right, sy), strokeWidth = strokeWidth)
        y += step
      }
    }
    PaperTemplate.DOT -> {
      val step = 24f
      val radius = (1.3f * scale).coerceIn(1.1f, 3.0f)
      var x = step
      while (x < pageWidthDp) {
        val sx = origin.x + x * scale
        var y = step
        while (y < pageHeightDp) {
          val sy = origin.y + y * scale
          drawCircle(lineColor, radius = radius, center = Offset(sx, sy))
          y += step
        }
        x += step
      }
    }
    PaperTemplate.CORNELL -> {
      val headerY = origin.y + 92f * scale
      val summaryY = origin.y + (pageHeightDp - 160f) * scale
      val cueX = origin.x + 210f * scale
      var y = 122f
      while (y < pageHeightDp - 160f) {
        val sy = origin.y + y * scale
        drawLine(lineColor, Offset(origin.x, sy), Offset(right, sy), strokeWidth = strokeWidth)
        y += 28f
      }
      drawLine(accentLineColor, Offset(origin.x, headerY), Offset(right, headerY), strokeWidth = strokeWidth * 1.5f)
      drawLine(accentLineColor, Offset(origin.x, summaryY), Offset(right, summaryY), strokeWidth = strokeWidth * 1.5f)
      drawLine(accentLineColor, Offset(cueX, headerY), Offset(cueX, summaryY), strokeWidth = strokeWidth * 1.5f)
    }
    PaperTemplate.BLANK -> Unit
  }
}
