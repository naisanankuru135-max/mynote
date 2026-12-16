package com.mynote.app.ui.editor

import android.graphics.Bitmap
import android.graphics.RectF
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke as ComposeStroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.util.fastForEach
import com.mynote.app.data.BackgroundDecorItem
import com.mynote.app.data.BackgroundDecorRenderer
import com.mynote.app.data.InfiniteTileSize
import com.mynote.app.data.NormalizedPoint
import com.mynote.app.data.NotebookMode
import com.mynote.app.data.PageMargin
import com.mynote.app.data.PaperGradientMath
import com.mynote.app.data.PaperTemplate
import com.mynote.app.data.PaperTexture
import com.mynote.app.data.SvgRenderer
import java.io.File
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt

data class StripSheetRenderItem(
  val pageId: String,
  val topYDp: Float,
  val leftXDp: Float = 0f,
  val template: PaperTemplate,
  val pageWidthDp: Float,
  val pageHeightDp: Float,
  val pageMargin: PageMargin,
  val pdfBitmap: Bitmap?,
  val paperBackgroundColorHex: Long,
  val paperTexture: PaperTexture,
  val customSvgTemplate: String?,
  val paperGradientEndHex: Long? = null,
  val paperGradientAngleDeg: Float = 135f,
  val showTemplateLines: Boolean = true,
  val gridLineColorHex: Long? = null,
  val gridLineAlpha: Float = 1f,
  val gridLineSpacingDp: Float = 28f,
  val customSectionTitles: List<String> = emptyList(),
  val backgroundDecors: List<BackgroundDecorItem> = emptyList(),
  val pdfOpacity: Float = 1f,
  val vanishingPoints: List<NormalizedPoint> = emptyList(),
)

private val SHARED_SMART_INVERT_FILTER = ColorFilter.colorMatrix(
  ColorMatrix(
    floatArrayOf(
      -0.9f, 0f, 0f, 0f, 235f,
      0f, -0.9f, 0f, 0f, 235f,
      0f, 0f, -0.9f, 0f, 235f,
      0f, 0f, 0f, 1f, 0f,
    ),
  ),
)

/**
 * Renders visible pages of a [com.mynote.app.data.PageLayoutMode.VERTICAL_CONTINUOUS] strip
 * inside one continuous scrollable viewport.
 */
@Composable
fun VerticalStripPaperCanvas(
  visibleSheets: List<StripSheetRenderItem>,
  camera: CanvasCamera,
  smartInversion: Boolean,
  modifier: Modifier = Modifier,
  resolveMediaFile: ((String) -> File)? = null,
) {
  val pdfImageMap = remember(visibleSheets) {
    visibleSheets.associate { sheet -> sheet.pageId to sheet.pdfBitmap?.asImageBitmap() }
  }
  Canvas(modifier = modifier.fillMaxSize()) {
    val density = this.density
    val scale = camera.zoom * density
    val first = visibleSheets.firstOrNull()
    val firstDark = if (first != null) {
      val baseDark = first.template.isDark || first.paperTexture == PaperTexture.CHALKBOARD
      if (smartInversion) !baseDark else baseDark
    } else {
      smartInversion
    }
    drawRect(color = if (firstDark) Color(0xFF121417) else Color(0xFFE7EAEE))

    visibleSheets.fastForEach { sheet ->
      val pageCamera = VerticalStripLayout.pageCameraFor(camera, sheet.topYDp, density, sheet.leftXDp)
      drawSingleSheet(
        template = sheet.template,
        pageCamera = pageCamera,
        density = density,
        scale = scale,
        pageWidthDp = sheet.pageWidthDp,
        pageHeightDp = sheet.pageHeightDp,
        pageMargin = sheet.pageMargin,
        pdfImageBitmap = pdfImageMap[sheet.pageId],
        smartInversion = smartInversion,
        paperBackgroundColorHex = sheet.paperBackgroundColorHex,
        paperTexture = sheet.paperTexture,
        customSvgTemplate = sheet.customSvgTemplate,
        paperGradientEndHex = sheet.paperGradientEndHex,
        paperGradientAngleDeg = sheet.paperGradientAngleDeg,
        showTemplateLines = sheet.showTemplateLines,
        gridLineColorHex = sheet.gridLineColorHex,
        gridLineAlpha = sheet.gridLineAlpha,
        gridLineSpacingDp = sheet.gridLineSpacingDp,
        customSectionTitles = sheet.customSectionTitles,
        backgroundDecors = sheet.backgroundDecors,
        resolveMediaFile = resolveMediaFile,
        pdfOpacity = sheet.pdfOpacity,
        vanishingPoints = sheet.vanishingPoints,
      )
    }
  }
}

/**
 * Vector background renderer for finite [NotebookMode.PAGED] sheets (including imported PDFs
 * with expandable/trimmable [PageMargin], paper textures, custom SVG templates, gradients,
 * clipped Layer 3 background decorations, and grid lines) and unbounded [NotebookMode.INFINITE] canvases.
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
  paperBackgroundColorHex: Long = 0xFFFFFEFBL,
  paperTexture: PaperTexture = PaperTexture.PLAIN,
  customSvgTemplate: String? = null,
  paperGradientEndHex: Long? = null,
  paperGradientAngleDeg: Float = 135f,
  showTemplateLines: Boolean = true,
  gridLineColorHex: Long? = null,
  gridLineAlpha: Float = 1f,
  gridLineSpacingDp: Float = 28f,
  customSectionTitles: List<String> = emptyList(),
  backgroundDecors: List<BackgroundDecorItem> = emptyList(),
  resolveMediaFile: ((String) -> File)? = null,
  pdfOpacity: Float = 1f,
  vanishingPoints: List<NormalizedPoint> = emptyList(),
  infiniteTileGuide: InfiniteTileSize = InfiniteTileSize.NONE,
) {
  val pdfImageBitmap = remember(pdfBitmap) { pdfBitmap?.asImageBitmap() }

  Canvas(modifier = modifier.fillMaxSize()) {
    val density = this.density
    val scale = camera.zoom * density
    val effectiveDark = if (smartInversion) {
      !(template.isDark || paperTexture == PaperTexture.CHALKBOARD)
    } else {
      template.isDark || paperTexture == PaperTexture.CHALKBOARD
    }

    val deskColor = if (effectiveDark) Color(0xFF121417) else Color(0xFFE7EAEE)
    val paperColor = when {
      effectiveDark && paperTexture == PaperTexture.CHALKBOARD -> Color(0xFF1E3A2F)
      effectiveDark -> Color(0xFF1D2026)
      paperTexture == PaperTexture.CREAM -> Color(0xFFFDF6E3)
      paperTexture == PaperTexture.CRAFT -> Color(0xFFF3E1C8)
      else -> Color(paperBackgroundColorHex)
    }
    val lineColor = when {
      gridLineColorHex != null -> Color(gridLineColorHex).let { it.copy(alpha = it.alpha * gridLineAlpha.coerceIn(0.05f, 1f)) }
      effectiveDark -> Color(0xFF475569).copy(alpha = 0.7f * gridLineAlpha.coerceIn(0.05f, 1f))
      paperTexture == PaperTexture.CRAFT -> Color(0xFFC5A888).copy(alpha = gridLineAlpha.coerceIn(0.05f, 1f))
      else -> Color(0xFFD5DCE4).copy(alpha = gridLineAlpha.coerceIn(0.05f, 1f))
    }
    val accentLineColor = if (effectiveDark) Color(0xFF8E4D58) else Color(0xFFE58A94)

    if (mode == NotebookMode.INFINITE) {
      if (paperGradientEndHex != null && !effectiveDark && paperTexture != PaperTexture.CHALKBOARD) {
        val ep = PaperGradientMath.endpoints(paperGradientAngleDeg, 0f, 0f, size.width, size.height)
        drawRect(
          brush = Brush.linearGradient(
            colors = listOf(Color(paperBackgroundColorHex), Color(paperGradientEndHex)),
            start = Offset(ep.startX, ep.startY),
            end = Offset(ep.endX, ep.endY),
          ),
        )
      } else {
        drawRect(color = paperColor)
      }
      if (showTemplateLines) {
        drawInfinitePattern(
          template = template,
          camera = camera,
          scale = scale,
          lineColor = lineColor,
          accentLineColor = accentLineColor,
          spacingOverrideDp = gridLineSpacingDp,
        )
      }
      if (infiniteTileGuide != InfiniteTileSize.NONE) {
        val twPx = infiniteTileGuide.widthDp * scale
        val thPx = infiniteTileGuide.heightDp * scale
        if (twPx >= 12f && thPx >= 12f) {
          val originX = camera.panX * density
          val originY = camera.panY * density
          val guideCol = Color(0xFF0284C7).copy(alpha = 0.55f)
          val dash = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(14f, 10f), 0f)
          val minCol = floor((-originX) / twPx).toInt()
          val maxCol = ceil((size.width - originX) / twPx).toInt()
          val minRow = floor((-originY) / thPx).toInt()
          val maxRow = ceil((size.height - originY) / thPx).toInt()
          for (c in minCol..maxCol) {
            val sx = originX + c * twPx
            drawLine(guideCol, Offset(sx, 0f), Offset(sx, size.height), strokeWidth = 2f, pathEffect = dash)
          }
          for (r in minRow..maxRow) {
            val sy = originY + r * thPx
            drawLine(guideCol, Offset(0f, sy), Offset(size.width, sy), strokeWidth = 2f, pathEffect = dash)
          }
        }
      }
    } else {
      drawRect(color = deskColor)
      drawSingleSheet(
        template = template,
        pageCamera = camera,
        density = density,
        scale = scale,
        pageWidthDp = pageWidthDp,
        pageHeightDp = pageHeightDp,
        pageMargin = pageMargin,
        pdfImageBitmap = pdfImageBitmap,
        smartInversion = smartInversion,
        paperBackgroundColorHex = paperBackgroundColorHex,
        paperTexture = paperTexture,
        customSvgTemplate = customSvgTemplate,
        paperGradientEndHex = paperGradientEndHex,
        paperGradientAngleDeg = paperGradientAngleDeg,
        showTemplateLines = showTemplateLines,
        gridLineColorHex = gridLineColorHex,
        gridLineAlpha = gridLineAlpha,
        gridLineSpacingDp = gridLineSpacingDp,
        customSectionTitles = customSectionTitles,
        backgroundDecors = backgroundDecors,
        resolveMediaFile = resolveMediaFile,
        pdfOpacity = pdfOpacity,
        vanishingPoints = vanishingPoints,
      )
    }
  }
}

private fun DrawScope.drawSingleSheet(
  template: PaperTemplate,
  pageCamera: CanvasCamera,
  density: Float,
  scale: Float,
  pageWidthDp: Float,
  pageHeightDp: Float,
  pageMargin: PageMargin,
  pdfImageBitmap: ImageBitmap?,
  smartInversion: Boolean,
  paperBackgroundColorHex: Long,
  paperTexture: PaperTexture,
  customSvgTemplate: String?,
  paperGradientEndHex: Long? = null,
  paperGradientAngleDeg: Float = 135f,
  showTemplateLines: Boolean = true,
  gridLineColorHex: Long? = null,
  gridLineAlpha: Float = 1f,
  gridLineSpacingDp: Float = 28f,
  customSectionTitles: List<String> = emptyList(),
  backgroundDecors: List<BackgroundDecorItem> = emptyList(),
  resolveMediaFile: ((String) -> File)? = null,
  pdfOpacity: Float = 1f,
  vanishingPoints: List<NormalizedPoint> = emptyList(),
  infiniteTileGuide: InfiniteTileSize = InfiniteTileSize.NONE,
) {
  val effectiveDark = if (smartInversion) {
    !(template.isDark || paperTexture == PaperTexture.CHALKBOARD)
  } else {
    template.isDark || paperTexture == PaperTexture.CHALKBOARD
  }
  val paperColor = when {
    effectiveDark && paperTexture == PaperTexture.CHALKBOARD -> Color(0xFF1E3A2F)
    effectiveDark -> Color(0xFF1D2026)
    paperTexture == PaperTexture.CREAM -> Color(0xFFFDF6E3)
    paperTexture == PaperTexture.CRAFT -> Color(0xFFF3E1C8)
    else -> Color(paperBackgroundColorHex)
  }
  val lineColor = when {
    gridLineColorHex != null -> Color(gridLineColorHex).let { it.copy(alpha = it.alpha * gridLineAlpha.coerceIn(0.05f, 1f)) }
    effectiveDark -> Color(0xFF475569).copy(alpha = 0.7f * gridLineAlpha.coerceIn(0.05f, 1f))
    paperTexture == PaperTexture.CRAFT -> Color(0xFFC5A888).copy(alpha = gridLineAlpha.coerceIn(0.05f, 1f))
    else -> Color(0xFFD5DCE4).copy(alpha = gridLineAlpha.coerceIn(0.05f, 1f))
  }
  val accentLineColor = if (effectiveDark) Color(0xFF8E4D58) else Color(0xFFE58A94)

  val totalWidthDp = (pageWidthDp + pageMargin.leftDp + pageMargin.rightDp).coerceAtLeast(160f)
  val totalHeightDp = (pageHeightDp + pageMargin.topDp + pageMargin.bottomDp).coerceAtLeast(160f)
  val topLeft = pageCamera.worldToScreenPoint(Offset.Zero, density)
  val sheetSize = Size(totalWidthDp * scale, totalHeightDp * scale)

  drawRect(
    color = Color.Black.copy(alpha = if (effectiveDark) 0.45f else 0.14f),
    topLeft = Offset(topLeft.x + 4f * density, topLeft.y + 6f * density),
    size = sheetSize,
  )
  // Layer 2: Solid or 2-Color Linear Gradient Base
  if (paperGradientEndHex != null && !effectiveDark && paperTexture != PaperTexture.CHALKBOARD) {
    val ep = PaperGradientMath.endpoints(paperGradientAngleDeg, topLeft.x, topLeft.y, sheetSize.width, sheetSize.height)
    drawRect(
      brush = Brush.linearGradient(
        colors = listOf(Color(paperBackgroundColorHex), Color(paperGradientEndHex)),
        start = Offset(ep.startX, ep.startY),
        end = Offset(ep.endX, ep.endY),
      ),
      topLeft = topLeft,
      size = sheetSize,
    )
  } else {
    drawRect(
      color = paperColor,
      topLeft = topLeft,
      size = sheetSize,
    )
  }

  clipRect(
    left = topLeft.x,
    top = topLeft.y,
    right = topLeft.x + sheetSize.width,
    bottom = topLeft.y + sheetSize.height,
  ) {
    if (paperTexture == PaperTexture.PAPER_GRAIN || paperTexture == PaperTexture.CRAFT) {
      val grainStep = 28f * scale
      if (grainStep >= 8f) {
        var gy = topLeft.y
        var toggle = false
        while (gy < topLeft.y + sheetSize.height) {
          var gx = topLeft.x + if (toggle) grainStep * 0.5f else 0f
          while (gx < topLeft.x + sheetSize.width) {
            drawCircle(Color.Black.copy(alpha = 0.03f), radius = 1f * density, center = Offset(gx, gy))
            gx += grainStep
          }
          toggle = !toggle
          gy += grainStep
        }
      }
    }

    // Layer 3: Clipped Background Decor Layer (beneath template lines & ink)
    if (backgroundDecors.isNotEmpty()) {
      BackgroundDecorRenderer.drawToCanvas(
        canvas = drawContext.canvas.nativeCanvas,
        decors = backgroundDecors,
        scalePxPerDp = scale,
        resolveMediaFile = resolveMediaFile,
        offsetX = topLeft.x,
        offsetY = topLeft.y,
        pageBoundsPx = RectF(topLeft.x, topLeft.y, topLeft.x + sheetSize.width, topLeft.y + sheetSize.height),
      )
    }

    // Layer 4: PDF / Custom SVG / Template Lines
    if (pdfImageBitmap != null) {
      val dstLeft = (topLeft.x + pageMargin.leftDp * scale).roundToInt()
      val dstTop = (topLeft.y + pageMargin.topDp * scale).roundToInt()
      val dstW = (pageWidthDp * scale).roundToInt().coerceAtLeast(1)
      val dstH = (pageHeightDp * scale).roundToInt().coerceAtLeast(1)
      drawImage(
        image = pdfImageBitmap,
        dstOffset = IntOffset(dstLeft, dstTop),
        dstSize = IntSize(dstW, dstH),
        alpha = pdfOpacity.coerceIn(0.05f, 1f),
        colorFilter = if (smartInversion) SHARED_SMART_INVERT_FILTER else null,
      )
    } else if (!customSvgTemplate.isNullOrBlank()) {
      val dstRect = RectF(
        topLeft.x,
        topLeft.y,
        topLeft.x + sheetSize.width,
        topLeft.y + sheetSize.height,
      )
      SvgRenderer.renderToCanvas(drawContext.canvas.nativeCanvas, customSvgTemplate, dstRect)
    } else if (showTemplateLines) {
      drawPagedPattern(
        template = template,
        origin = topLeft,
        pageWidthDp = totalWidthDp,
        pageHeightDp = totalHeightDp,
        scale = scale,
        lineColor = lineColor,
        accentLineColor = accentLineColor,
        spacingOverrideDp = gridLineSpacingDp,
        customSectionTitles = customSectionTitles,
        vanishingPoints = vanishingPoints,
      )
    }
  }
}

private fun DrawScope.drawInfinitePattern(
  template: PaperTemplate,
  camera: CanvasCamera,
  scale: Float,
  lineColor: Color,
  accentLineColor: Color,
  spacingOverrideDp: Float = 28f,
) {
  if (template == PaperTemplate.BLANK) return
  val spacingDp = spacingOverrideDp.coerceIn(14f, 64f)

  val topLeftWorld = camera.screenToWorldPoint(Offset.Zero, density)
  val bottomRightWorld = camera.screenToWorldPoint(Offset(size.width, size.height), density)

  val startX = floor(topLeftWorld.x / spacingDp).toInt()
  val endX = ceil(bottomRightWorld.x / spacingDp).toInt()
  val startY = floor(topLeftWorld.y / spacingDp).toInt()
  val endY = ceil(bottomRightWorld.y / spacingDp).toInt()
  val strokeWidth = (1f).coerceAtLeast(0.75f * scale.coerceAtMost(1.5f))

  when (template) {
    PaperTemplate.RULED, PaperTemplate.CORNELL, PaperTemplate.TWO_COLUMN, PaperTemplate.PLANNER -> {
      var lineStep = 1
      while ((endY - startY) / lineStep > 160) lineStep *= 2
      for (yIdx in startY..endY step lineStep) {
        val sy = (yIdx * spacingDp) * scale + camera.panY
        drawLine(lineColor, Offset(0f, sy), Offset(size.width, sy), strokeWidth = strokeWidth)
      }
      if (template == PaperTemplate.CORNELL) {
        val cueX = 180f * scale + camera.panX
        drawLine(accentLineColor, Offset(cueX, 0f), Offset(cueX, size.height), strokeWidth = strokeWidth * 1.4f)
      } else if (template == PaperTemplate.TWO_COLUMN) {
        val midX = 397f * scale + camera.panX
        drawLine(accentLineColor, Offset(midX, 0f), Offset(midX, size.height), strokeWidth = strokeWidth * 1.4f)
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
    PaperTemplate.PERSPECTIVE_1PT,
    PaperTemplate.PERSPECTIVE_2PT,
    PaperTemplate.PERSPECTIVE_3PT -> {
      val vps = when (template) {
        PaperTemplate.PERSPECTIVE_1PT -> listOf(Offset(size.width * 0.5f, size.height * 0.45f))
        PaperTemplate.PERSPECTIVE_2PT -> listOf(
          Offset(size.width * 0.14f, size.height * 0.46f),
          Offset(size.width * 0.86f, size.height * 0.46f),
        )
        else -> listOf(
          Offset(size.width * 0.14f, size.height * 0.42f),
          Offset(size.width * 0.86f, size.height * 0.42f),
          Offset(size.width * 0.5f, size.height * 0.96f),
        )
      }
      drawLine(accentLineColor, Offset(0f, vps.first().y), Offset(size.width, vps.first().y), strokeWidth = strokeWidth * 1.4f)
      val diag = kotlin.math.hypot(size.width, size.height)
      vps.forEach { vp ->
        drawCircle(accentLineColor, radius = 5f, center = vp)
        for (deg in 0 until 360 step 15) {
          val rad = Math.toRadians(deg.toDouble())
          drawLine(
            color = lineColor,
            start = vp,
            end = Offset(vp.x + diag * kotlin.math.cos(rad).toFloat(), vp.y + diag * kotlin.math.sin(rad).toFloat()),
            strokeWidth = strokeWidth,
          )
        }
      }
    }
    PaperTemplate.ISOMETRIC, PaperTemplate.TRIANGULAR -> {
      val stepPx = (spacingDp * scale).coerceAtLeast(16f)
      val dx = stepPx
      val dy = stepPx * 0.57735f
      var y = -size.height
      while (y < size.height * 2f) {
        drawLine(lineColor, Offset(0f, y), Offset(size.width, y + size.width * 0.57735f), strokeWidth = strokeWidth)
        drawLine(lineColor, Offset(0f, y), Offset(size.width, y - size.width * 0.57735f), strokeWidth = strokeWidth)
        if (template == PaperTemplate.TRIANGULAR) {
          drawLine(lineColor, Offset(0f, y), Offset(size.width, y), strokeWidth = strokeWidth)
        }
        y += dy * 2f
      }
      if (template == PaperTemplate.ISOMETRIC) {
        var x = 0f
        while (x < size.width) {
          drawLine(lineColor, Offset(x, 0f), Offset(x, size.height), strokeWidth = strokeWidth)
          x += dx * 0.866f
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
  spacingOverrideDp: Float = 28f,
  customSectionTitles: List<String> = emptyList(),
  vanishingPoints: List<NormalizedPoint> = emptyList(),
) {
  if (template == PaperTemplate.BLANK) return
  val strokeWidth = (1f * (scale / density).coerceIn(0.6f, 1.5f))
  val right = origin.x + pageWidthDp * scale
  val bottom = origin.y + pageHeightDp * scale
  val step = spacingOverrideDp.coerceIn(14f, 64f)

  when (template) {
    PaperTemplate.RULED -> {
      val topMargin = 84f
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
        y += step
      }
      drawLine(accentLineColor, Offset(origin.x, headerY), Offset(right, headerY), strokeWidth = strokeWidth * 1.5f)
      drawLine(accentLineColor, Offset(origin.x, summaryY), Offset(right, summaryY), strokeWidth = strokeWidth * 1.5f)
      drawLine(accentLineColor, Offset(cueX, headerY), Offset(cueX, summaryY), strokeWidth = strokeWidth * 1.5f)
      drawSectionLabels(customSectionTitles.ifEmpty { listOf("キーワード・疑問", "ノート本文", "まとめ") }, listOf(Offset(origin.x + 16f * scale, headerY + 20f * scale), Offset(cueX + 16f * scale, headerY + 20f * scale), Offset(origin.x + 16f * scale, summaryY + 22f * scale)), accentLineColor, scale)
    }
    PaperTemplate.TWO_COLUMN -> {
      val headerY = origin.y + 84f * scale
      val centerX = origin.x + (pageWidthDp * 0.5f) * scale
      drawLine(accentLineColor, Offset(origin.x, headerY), Offset(right, headerY), strokeWidth = strokeWidth * 1.5f)
      drawLine(accentLineColor, Offset(centerX, headerY), Offset(centerX, bottom - 32f * scale), strokeWidth = strokeWidth * 1.5f)
      var y = 112f
      while (y < pageHeightDp - 36f) {
        val sy = origin.y + y * scale
        drawLine(lineColor, Offset(origin.x + 20f * scale, sy), Offset(right - 20f * scale, sy), strokeWidth = strokeWidth)
        y += step
      }
    }
    PaperTemplate.PLANNER -> {
      val headerY = origin.y + 90f * scale
      val splitX = origin.x + (pageWidthDp * 0.42f) * scale
      drawLine(accentLineColor, Offset(origin.x, headerY), Offset(right, headerY), strokeWidth = strokeWidth * 1.5f)
      drawLine(accentLineColor, Offset(splitX, headerY), Offset(splitX, bottom), strokeWidth = strokeWidth * 1.5f)
      var y = 124f
      while (y < pageHeightDp - 28f) {
        val sy = origin.y + y * scale
        drawLine(lineColor, Offset(origin.x + 24f * scale, sy), Offset(splitX - 16f * scale, sy), strokeWidth = strokeWidth)
        drawRect(
          color = lineColor,
          topLeft = Offset(origin.x + 24f * scale, sy - 16f * scale),
          size = Size(12f * scale, 12f * scale),
          style = ComposeStroke(width = strokeWidth),
        )
        drawLine(lineColor, Offset(splitX + 16f * scale, sy), Offset(right - 20f * scale, sy), strokeWidth = strokeWidth)
        y += step.coerceAtLeast(24f)
      }
      drawSectionLabels(customSectionTitles.ifEmpty { listOf("ToDo / タスク", "スケジュール・メモ") }, listOf(Offset(origin.x + 24f * scale, headerY + 20f * scale), Offset(splitX + 16f * scale, headerY + 20f * scale)), accentLineColor, scale)
    }
    PaperTemplate.PERSPECTIVE_1PT,
    PaperTemplate.PERSPECTIVE_2PT,
    PaperTemplate.PERSPECTIVE_3PT -> {
      val pw = pageWidthDp * scale
      val ph = pageHeightDp * scale
      val defaultNormVps = when (template) {
        PaperTemplate.PERSPECTIVE_1PT -> listOf(NormalizedPoint(0.5f, 0.44f))
        PaperTemplate.PERSPECTIVE_2PT -> listOf(NormalizedPoint(0.14f, 0.45f), NormalizedPoint(0.86f, 0.45f))
        else -> listOf(NormalizedPoint(0.14f, 0.40f), NormalizedPoint(0.86f, 0.40f), NormalizedPoint(0.5f, 0.94f))
      }
      val vps = defaultNormVps.mapIndexed { idx, defPt ->
        val n = vanishingPoints.getOrNull(idx) ?: defPt
        Offset(origin.x + n.x * pw, origin.y + n.y * ph)
      }
      clipRect(origin.x, origin.y, right, bottom) {
        drawLine(accentLineColor, Offset(origin.x, vps.first().y), Offset(right, vps.first().y), strokeWidth = strokeWidth * 1.4f)
        val diag = kotlin.math.hypot(pw, ph) * 1.3f
        vps.forEach { vp ->
          drawCircle(accentLineColor, radius = (5f * (scale / density).coerceIn(0.6f, 1.8f)), center = vp)
          for (deg in 0 until 360 step 15) {
            val rad = Math.toRadians(deg.toDouble())
            drawLine(
              color = lineColor,
              start = vp,
              end = Offset(vp.x + diag * kotlin.math.cos(rad).toFloat(), vp.y + diag * kotlin.math.sin(rad).toFloat()),
              strokeWidth = strokeWidth,
            )
          }
        }
      }
    }
    PaperTemplate.ISOMETRIC, PaperTemplate.TRIANGULAR -> {
      val stepPx = (step * scale).coerceAtLeast(16f)
      val pw = pageWidthDp * scale
      val ph = pageHeightDp * scale
      val dy = stepPx * 0.57735f
      clipRect(origin.x, origin.y, right, bottom) {
        var y = origin.y - ph
        while (y < origin.y + ph * 2f) {
          drawLine(lineColor, Offset(origin.x, y), Offset(right, y + pw * 0.57735f), strokeWidth = strokeWidth)
          drawLine(lineColor, Offset(origin.x, y), Offset(right, y - pw * 0.57735f), strokeWidth = strokeWidth)
          if (template == PaperTemplate.TRIANGULAR) {
            drawLine(lineColor, Offset(origin.x, y), Offset(right, y), strokeWidth = strokeWidth)
          }
          y += dy * 2f
        }
        if (template == PaperTemplate.ISOMETRIC) {
          var x = origin.x
          while (x < right) {
            drawLine(lineColor, Offset(x, origin.y), Offset(x, bottom), strokeWidth = strokeWidth)
            x += stepPx * 0.866f
          }
        }
      }
    }
    PaperTemplate.BLANK -> Unit
  }
}

private fun DrawScope.drawSectionLabels(
  titles: List<String>,
  positions: List<Offset>,
  accentColor: Color,
  scale: Float,
) {
  val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
    color = android.graphics.Color.argb(
      (accentColor.alpha * 220).toInt().coerceIn(0, 255),
      (accentColor.red * 255).toInt(),
      (accentColor.green * 255).toInt(),
      (accentColor.blue * 255).toInt(),
    )
    textSize = (12f * scale).coerceIn(10f, 36f)
  }
  positions.forEachIndexed { idx, pos ->
    val title = titles.getOrNull(idx)?.trim().orEmpty()
    if (title.isNotEmpty()) {
      drawContext.canvas.nativeCanvas.drawText(title, pos.x, pos.y, paint)
    }
  }
}
