package com.mynote.app.ui.editor

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke as ComposeStroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.runtime.CompositionLocalProvider
import com.mynote.app.data.ImageItem
import com.mynote.app.data.CadMeasurementEngine
import com.mynote.app.data.PageObjects
import com.mynote.app.data.PageScaleConfig
import com.mynote.app.data.PdfHighlightStyle
import com.mynote.app.data.ShapeItem
import com.mynote.app.data.ShapeType
import com.mynote.app.data.TableItem
import com.mynote.app.data.TextBoxItem
import java.io.File
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Layer 2 visual-only overlay rendered BENEATH [DrawingSurface] so users can write
 * directly on top of tables, images/SVGs, vector shapes, and text boxes with crisp
 * handwritten ink on top (matching exported PDF z-order).
 */
@Composable
fun UnderInkObjectsLayer(
  objects: PageObjects,
  camera: CanvasCamera,
  isDarkSurface: Boolean,
  resolveMediaFile: (String) -> File,
  resolveFontFile: (String) -> File,
  modifier: Modifier = Modifier,
  showTranslationOverlay: Boolean = true,
  hideAllAnnotations: Boolean = false,
  scaleConfig: PageScaleConfig = PageScaleConfig(),
) {
  if (hideAllAnnotations) return
  val density = LocalDensity.current.density

  Box(modifier = modifier.fillMaxSize().clipToBounds()) {
    // 0. PDF Text Highlights & Underlines (`R4-05`)
    if (objects.pdfHighlights.isNotEmpty()) {
      Canvas(modifier = Modifier.fillMaxSize()) {
        objects.pdfHighlights.forEach { hl ->
          val tl = camera.worldToScreenPoint(Offset(hl.rectLeftDp, hl.rectTopDp), density)
          val br = camera.worldToScreenPoint(Offset(hl.rectRightDp, hl.rectBottomDp), density)
          val col = Color(hl.colorHex)
          if (hl.style == PdfHighlightStyle.UNDERLINE) {
            drawLine(
              color = col,
              start = Offset(tl.x, br.y),
              end = Offset(br.x, br.y),
              strokeWidth = (2.5f * camera.zoom * density).coerceAtLeast(2f),
              cap = StrokeCap.Round,
            )
          } else {
            drawRoundRect(
              color = col.copy(alpha = if (col.alpha > 0.7f) 0.42f else col.alpha),
              topLeft = tl,
              size = Size((br.x - tl.x).coerceAtLeast(4f), (br.y - tl.y).coerceAtLeast(4f)),
              cornerRadius = CornerRadius(3f * camera.zoom * density),
            )
          }
        }
      }
    }

    // 0b. AI Page Translation Overlays (`G-22`)
    if (showTranslationOverlay && objects.pageTranslations.isNotEmpty()) {
      objects.pageTranslations.forEach { tr ->
        val tl = camera.worldToScreenPoint(Offset(tr.leftDp, tr.topDp), density)
        val wDp = (tr.widthDp * camera.zoom).coerceAtLeast(72f).dp
        Surface(
          shape = RoundedCornerShape(6.dp),
          color = Color(0xFFFFFBEB).copy(alpha = 0.92f),
          border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFF59E0B)),
          modifier = Modifier
            .offset { IntOffset(tl.x.roundToInt(), tl.y.roundToInt()) }
            .widthIn(min = 60.dp, max = wDp),
        ) {
          Text(
            text = tr.translatedText,
            color = Color(0xFF1E293B),
            fontSize = (11f * camera.zoom).coerceIn(8f, 32f).sp,
            lineHeight = (15f * camera.zoom).coerceIn(11f, 42f).sp,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
          )
        }
      }
    }

    // 1. Images & SVG graphics
    objects.images.forEach { img ->
      ImageVisualItem(
        item = img,
        mediaFile = resolveMediaFile(img.fileName),
        camera = camera,
        density = density,
      )
    }

    // 2. Vector Shapes + center labels
    if (objects.shapes.isNotEmpty()) {
      Canvas(modifier = Modifier.fillMaxSize()) {
        objects.shapes.forEach { shape ->
          drawShapeItem(shape, camera, density)
        }
      }
      objects.shapes.forEach { shape ->
        if (shape.labelText.isNotBlank()) {
          val midWorld = Offset((shape.x1 + shape.x2) / 2f, (shape.y1 + shape.y2) / 2f)
          val sp = camera.worldToScreenPoint(midWorld, density)
          Surface(
            shape = RoundedCornerShape(6.dp),
            color = if (isDarkSurface) Color(0xFF1E293B).copy(alpha = 0.85f) else MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
            modifier = Modifier.offset { IntOffset((sp.x - 42f * density).roundToInt(), (sp.y - 12f * density).roundToInt()) },
          ) {
            Text(
              shape.labelText,
              style = MaterialTheme.typography.labelSmall,
              fontWeight = FontWeight.SemiBold,
              color = Color(shape.strokeColorHex),
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
              modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            )
          }
        }
        if (scaleConfig.enabled && scaleConfig.showDynamicDimensions) {
          val dimLabel = CadMeasurementEngine.measureShapeLabel(shape, scaleConfig)
          val topWorld = Offset(minOf(shape.x1, shape.x2), minOf(shape.y1, shape.y2) - 18f)
          val sp = camera.worldToScreenPoint(topWorld, density)
          Surface(
            shape = RoundedCornerShape(5.dp),
            color = Color(0xFF0F766E).copy(alpha = 0.88f),
            modifier = Modifier.offset { IntOffset(sp.x.roundToInt(), sp.y.roundToInt()) },
          ) {
            Text(
              text = "${scaleConfig.scaleRatioLabel}  $dimLabel",
              style = MaterialTheme.typography.labelSmall,
              color = Color.White,
              fontWeight = FontWeight.Bold,
              maxLines = 1,
              modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
            )
          }
        }
      }
    }

    // 3. Tables (theme-aware + transparent cell option)
    objects.tables.forEach { table ->
      TableVisualItem(
        table = table,
        camera = camera,
        density = density,
        isDarkSurface = isDarkSurface,
      )
    }

    // 0b. Closed-Region Flood Fill swatches & area badges (`G-14`)
    if (objects.fillRegions.isNotEmpty()) {
      Canvas(modifier = Modifier.fillMaxSize()) {
        objects.fillRegions.forEach { region ->
          if (region.points.size >= 3) {
            val path = Path()
            region.points.forEachIndexed { idx, pt ->
              val sp = camera.worldToScreenPoint(Offset(pt.x, pt.y), density)
              if (idx == 0) path.moveTo(sp.x, sp.y) else path.lineTo(sp.x, sp.y)
            }
            path.close()
            drawPath(path, Color(region.fillColorHex))
          }
        }
      }
      objects.fillRegions.forEach { region ->
        if (region.areaCm2 > 0.05f && region.points.isNotEmpty()) {
          val cx = region.points.map { it.x }.average().toFloat()
          val cy = region.points.map { it.y }.average().toFloat()
          val sp = camera.worldToScreenPoint(Offset(cx, cy), density)
          Surface(
            shape = RoundedCornerShape(4.dp),
            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.85f),
            modifier = Modifier.offset { IntOffset((sp.x - 24f * density).roundToInt(), (sp.y - 10f * density).roundToInt()) },
          ) {
            Text(
              String.format("%.1f cm²", region.areaCm2),
              style = MaterialTheme.typography.labelSmall,
              modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp),
            )
          }
        }
      }
    }

    // 4. Text Boxes
    objects.textBoxes.forEach { tb ->
      TextBoxVisualItem(
        item = if(TextNegative.current) tb.copy(textColorHex=tb.textColorHex xor 0x00ffffffL) else tb,
        fontFile = tb.customFontFileName?.let(resolveFontFile),
        camera = camera,
        density = density,
        isDarkSurface = isDarkSurface,
      )
    }
  }
}

@Composable
private fun ImageVisualItem(
  item: ImageItem,
  mediaFile: File,
  camera: CanvasCamera,
  density: Float,
) {
  val tl = camera.worldToScreenPoint(Offset(item.x, item.y), density)
  val wDp = (item.widthDp * camera.zoom).coerceAtLeast(36f).dp
  val hDp = (item.heightDp * camera.zoom).coerceAtLeast(36f).dp

  val targetW = (item.widthDp * 2f).roundToInt().coerceIn(64, 1200)
  val targetH = (item.heightDp * 2f).roundToInt().coerceIn(64, 1200)
  val initialKey = if (item.isSvg) {
    "svgfile:${mediaFile.absolutePath}:${mediaFile.lastModified()}:${targetW}x$targetH"
  } else {
    "file:${mediaFile.absolutePath}:${mediaFile.lastModified()}"
  }
  val bitmap by produceState<ImageBitmap?>(
    initialValue = UiBitmapCache.getCached(initialKey),
    item.id,
    item.isSvg,
    mediaFile.absolutePath,
    mediaFile.lastModified(),
    targetW,
    targetH,
  ) {
    value = if (item.isSvg) {
      UiBitmapCache.loadSvgFileBitmap(mediaFile, targetW, targetH)
    } else {
      UiBitmapCache.loadFileBitmap(mediaFile)
    }
  }

  val bmp = bitmap ?: return
  val cropShape = if (item.cropPolygon.size >= 3) {
    GenericShape { sz, _ ->
      item.cropPolygon.forEachIndexed { idx, np ->
        val px = np.x.coerceIn(0f, 1f) * sz.width
        val py = np.y.coerceIn(0f, 1f) * sz.height
        if (idx == 0) moveTo(px, py) else lineTo(px, py)
      }
      close()
    }
  } else null

  Box(
    modifier = Modifier
      .offset { IntOffset(tl.x.roundToInt(), tl.y.roundToInt()) }
      .size(width = wDp, height = hDp)
      .rotate(item.rotationDegrees)
      .let { m -> if (cropShape != null) m.clip(cropShape) else m },
  ) {
    Image(
      bitmap = bmp,
      colorFilter=if(PhotoNegative.current)androidx.compose.ui.graphics.ColorFilter.colorMatrix(androidx.compose.ui.graphics.ColorMatrix(floatArrayOf(
        -1f,0f,0f,0f,255f,0f,-1f,0f,0f,255f,0f,0f,-1f,0f,255f,0f,0f,0f,1f,0f))) else null,
      contentDescription = item.caption,
      contentScale = if (cropShape != null) ContentScale.Crop else ContentScale.Fit,
      alpha = item.opacity.coerceIn(0.1f, 1f),
      modifier = Modifier.fillMaxSize(),
    )
  }
}

@Composable
private fun TableVisualItem(
  table: TableItem,
  camera: CanvasCamera,
  density: Float,
  isDarkSurface: Boolean,
) {
  val tl = camera.worldToScreenPoint(Offset(table.x, table.y), density)
  val cellW = (table.cellWidthDp * camera.zoom).dp
  val cellH = (table.cellHeightDp * camera.zoom).dp

  val headerBg = when {
    table.transparentCells -> Color(table.headerColorHex).copy(alpha = if (isDarkSurface) 0.28f else 0.45f)
    isDarkSurface -> Color(0xFF334155).copy(alpha = 0.88f)
    else -> Color(table.headerColorHex)
  }
  val bodyBg = when {
    table.transparentCells -> Color.Transparent
    isDarkSurface -> Color(0xFF1E293B).copy(alpha = 0.78f)
    else -> Color.White.copy(alpha = 0.85f)
  }
  val textColor = if (isDarkSurface) Color(0xFFF1F5F9) else Color(0xFF1A1C1E)

  Column(
    modifier = Modifier
      .offset { IntOffset(tl.x.roundToInt(), tl.y.roundToInt()) }
      .border(1.5.dp, Color(table.borderColorHex)),
  ) {
    for (r in 0 until table.rows) {
      Row {
        for (c in 0 until table.cols) {
          val text = table.cells.getOrNull(r * table.cols + c).orEmpty()
          Box(
            contentAlignment = Alignment.CenterStart,
            modifier = Modifier
              .size(width = cellW, height = cellH)
              .background(if (r == 0) headerBg else bodyBg)
              .border(0.75.dp, Color(table.borderColorHex))
              .padding(horizontal = 6.dp, vertical = 2.dp),
          ) {
            Text(
              text = text,
              fontSize = (12f * camera.zoom).coerceIn(8f, 28f).sp,
              color = textColor,
              maxLines = 2,
            )
          }
        }
      }
    }
  }
}

@Composable
private fun TextBoxVisualItem(
  item: TextBoxItem,
  fontFile: File?,
  camera: CanvasCamera,
  density: Float,
  isDarkSurface: Boolean,
) {
  val tl = camera.worldToScreenPoint(Offset(item.x, item.y), density)
  val bg = if ((item.backgroundColorHex ushr 24) > 0) Color(item.backgroundColorHex) else Color.Transparent
  val customFontFamily by produceState<FontFamily?>(
    initialValue = null,
    fontFile?.absolutePath,
    fontFile?.lastModified(),
  ) {
    value = UiBitmapCache.loadFontFamily(fontFile)
  }
  val rawColor = Color(item.textColorHex)
  val effectiveTextColor = if (isDarkSurface && (rawColor.red + rawColor.green + rawColor.blue) < 0.9f) {
    Color(0xFFF1F5F9)
  } else {
    rawColor
  }

  if (item.isVerticalText) {
    val lines = item.text.split('\n').ifEmpty { listOf("") }
    Row(
      horizontalArrangement = Arrangement.spacedBy((item.fontSizeSp * 0.35f * item.lineSpacingMultiplier * camera.zoom).dp),
      modifier = Modifier
        .offset { IntOffset(tl.x.roundToInt(), tl.y.roundToInt()) }
        .background(bg, RoundedCornerShape(6.dp))
        .padding(6.dp),
    ) {
      lines.reversed().forEach { col ->
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
          col.forEach { ch ->
            val rot = if (ch in listOf('ー', '―', '(', ')', '（', '）', '「', '」', '[', ']', '〜', '~', '-')) 90f else 0f
            Text(
              text = ch.toString(),
              color = effectiveTextColor,
              fontFamily = customFontFamily,
              fontWeight = if (item.isBold) FontWeight.Bold else FontWeight.Normal,
              fontSize = (item.fontSizeSp * camera.zoom).coerceIn(8f, 48f).sp,
              lineHeight = (item.fontSizeSp * 1.12f * camera.zoom).coerceIn(10f, 54f).sp,
              modifier = Modifier.rotate(rot),
            )
          }
        }
      }
    }
  } else {
    val layoutDir = if (item.isRtl) LayoutDirection.Rtl else LayoutDirection.Ltr
    CompositionLocalProvider(LocalLayoutDirection provides layoutDir) {
      Column(
        modifier = Modifier
          .offset { IntOffset(tl.x.roundToInt(), tl.y.roundToInt()) }
          .widthIn(min = 60.dp, max = (item.widthDp * camera.zoom).dp)
          .background(bg, RoundedCornerShape(6.dp))
          .padding(6.dp),
      ) {
        if (item.isTranslationOverlay) {
          Text(
            "翻訳ノート",
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = Color(0xFFB45309),
          )
        }
        Text(
          text = item.text,
          color = effectiveTextColor,
          fontFamily = customFontFamily,
          fontWeight = if (item.isBold) FontWeight.Bold else FontWeight.Normal,
          textAlign = when {
            item.isRtl -> TextAlign.Start
            item.textAlign == 1 -> TextAlign.Center
            item.textAlign == 2 -> TextAlign.End
            else -> TextAlign.Start
          },
          fontSize = (item.fontSizeSp * camera.zoom).coerceIn(8f, 48f).sp,
          lineHeight = (item.fontSizeSp * item.lineSpacingMultiplier.coerceIn(0.8f, 2.5f) * camera.zoom).coerceIn(11f, 76f).sp,
          modifier = Modifier.fillMaxWidth(),
        )
        if (item.decorationUnderline) {
          Box(
            modifier = Modifier
              .padding(top = 2.dp)
              .widthIn(min = 48.dp, max = ((item.widthDp - 12f) * camera.zoom).coerceAtLeast(48f).dp)
              .size(
                height = (4f * camera.zoom).coerceIn(2f, 8f).dp,
                width = ((item.widthDp - 16f) * camera.zoom).coerceAtLeast(48f).dp,
              )
              .background(Color(item.underlineColorHex), RoundedCornerShape(3.dp)),
          )
        }
      }
    }
  }
}

internal fun DrawScope.drawShapeItem(
  s: ShapeItem,
  camera: CanvasCamera,
  density: Float,
) {
  val p1 = camera.worldToScreenPoint(Offset(s.x1, s.y1), density)
  val p2 = camera.worldToScreenPoint(Offset(s.x2, s.y2), density)
  val strokeWidthPx = (s.strokeWidthDp * camera.zoom * density).coerceAtLeast(1.5f)
  val strokeColor = Color(s.strokeColorHex)
  val fillColor = Color(s.fillColorHex).copy(alpha = s.fillAlpha.coerceIn(0f, 1f))
  val left = minOf(p1.x, p2.x)
  val top = minOf(p1.y, p2.y)
  val right = maxOf(p1.x, p2.x)
  val bottom = maxOf(p1.y, p2.y)
  val tl = Offset(left, top)
  val sz = Size(right - left, bottom - top)

  when (s.type) {
    ShapeType.LINE -> drawLine(strokeColor, p1, p2, strokeWidth = strokeWidthPx, cap = StrokeCap.Round)
    ShapeType.RECTANGLE, ShapeType.SQUARE -> {
      drawRect(fillColor, topLeft = tl, size = sz)
      drawRect(strokeColor, topLeft = tl, size = sz, style = ComposeStroke(width = strokeWidthPx))
    }
    ShapeType.ROUNDED_RECT -> {
      val cr = CornerRadius(14f * camera.zoom * density)
      drawRoundRect(fillColor, topLeft = tl, size = sz, cornerRadius = cr)
      drawRoundRect(strokeColor, topLeft = tl, size = sz, cornerRadius = cr, style = ComposeStroke(width = strokeWidthPx))
    }
    ShapeType.CIRCLE, ShapeType.ELLIPSE -> {
      drawOval(fillColor, topLeft = tl, size = sz)
      drawOval(strokeColor, topLeft = tl, size = sz, style = ComposeStroke(width = strokeWidthPx))
    }
    ShapeType.ARROW, ShapeType.DOUBLE_ARROW -> {
      drawLine(strokeColor, p1, p2, strokeWidth = strokeWidthPx, cap = StrokeCap.Round)
      val angle = atan2((p2.y - p1.y).toDouble(), (p2.x - p1.x).toDouble())
      val head = (14f * camera.zoom * density).coerceAtLeast(10f)
      val a1 = Offset((p2.x - head * cos(angle - 0.45)).toFloat(), (p2.y - head * sin(angle - 0.45)).toFloat())
      val a2 = Offset((p2.x - head * cos(angle + 0.45)).toFloat(), (p2.y - head * sin(angle + 0.45)).toFloat())
      drawLine(strokeColor, p2, a1, strokeWidth = strokeWidthPx, cap = StrokeCap.Round)
      drawLine(strokeColor, p2, a2, strokeWidth = strokeWidthPx, cap = StrokeCap.Round)
      if (s.type == ShapeType.DOUBLE_ARROW) {
        val b1 = Offset((p1.x + head * cos(angle - 0.45)).toFloat(), (p1.y + head * sin(angle - 0.45)).toFloat())
        val b2 = Offset((p1.x + head * cos(angle + 0.45)).toFloat(), (p1.y + head * sin(angle + 0.45)).toFloat())
        drawLine(strokeColor, p1, b1, strokeWidth = strokeWidthPx, cap = StrokeCap.Round)
        drawLine(strokeColor, p1, b2, strokeWidth = strokeWidthPx, cap = StrokeCap.Round)
      }
    }
    ShapeType.TRIANGLE -> {
      val path = Path().apply {
        moveTo((left + right) / 2f, top)
        lineTo(right, bottom)
        lineTo(left, bottom)
        close()
      }
      drawPath(path, fillColor)
      drawPath(path, strokeColor, style = ComposeStroke(width = strokeWidthPx))
    }
    ShapeType.RIGHT_TRIANGLE -> {
      val path = Path().apply {
        moveTo(left, top)
        lineTo(right, bottom)
        lineTo(left, bottom)
        close()
      }
      drawPath(path, fillColor)
      drawPath(path, strokeColor, style = ComposeStroke(width = strokeWidthPx))
    }
    ShapeType.PARALLELOGRAM -> {
      val shift = sz.width * 0.22f
      val path = Path().apply {
        moveTo(left + shift, top); lineTo(right, top); lineTo(right - shift, bottom); lineTo(left, bottom); close()
      }
      drawPath(path, fillColor)
      drawPath(path, strokeColor, style = ComposeStroke(width = strokeWidthPx))
    }
    ShapeType.TRAPEZOID -> {
      val inset = sz.width * 0.2f
      val path = Path().apply {
        moveTo(left + inset, top); lineTo(right - inset, top); lineTo(right, bottom); lineTo(left, bottom); close()
      }
      drawPath(path, fillColor)
      drawPath(path, strokeColor, style = ComposeStroke(width = strokeWidthPx))
    }
    ShapeType.PENTAGON, ShapeType.HEXAGON, ShapeType.STAR -> {
      val nPts = when (s.type) {
        ShapeType.PENTAGON -> 5
        ShapeType.HEXAGON -> 6
        else -> 10
      }
      val cx = (left + right) / 2f; val cy = (top + bottom) / 2f
      val rx = sz.width / 2f; val ry = sz.height / 2f
      val path = Path()
      for (i in 0 until nPts) {
        val ang = -Math.PI / 2.0 + (2.0 * Math.PI * i) / nPts
        val rScale = if (s.type == ShapeType.STAR && i % 2 == 1) 0.42f else 1f
        val px = cx + (rx * rScale * cos(ang)).toFloat()
        val py = cy + (ry * rScale * sin(ang)).toFloat()
        if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
      }
      path.close()
      drawPath(path, fillColor)
      drawPath(path, strokeColor, style = ComposeStroke(width = strokeWidthPx))
    }
    ShapeType.HEART -> {
      val cx = (left + right) / 2f
      val path = Path().apply {
        moveTo(cx, bottom)
        cubicTo(left - sz.width * 0.1f, top + sz.height * 0.55f, left, top, cx, top + sz.height * 0.28f)
        cubicTo(right, top, right + sz.width * 0.1f, top + sz.height * 0.55f, cx, bottom)
        close()
      }
      drawPath(path, fillColor)
      drawPath(path, strokeColor, style = ComposeStroke(width = strokeWidthPx))
    }
    ShapeType.PARABOLA -> {
      val path = Path().apply {
        moveTo(p1.x, p1.y)
        val midX = (p1.x + p2.x) / 2f
        val ctrlY = if (s.y2 >= s.y1) bottom + sz.height * 0.5f else top - sz.height * 0.5f
        quadraticTo(midX, ctrlY, p2.x, p1.y)
      }
      drawPath(path, strokeColor, style = ComposeStroke(width = strokeWidthPx))
    }
    ShapeType.ARC -> {
      drawArc(strokeColor, startAngle = s.arcStart, sweepAngle = s.arcSweep, useCenter = false, topLeft = tl, size = sz, style = ComposeStroke(width = strokeWidthPx))
    }
    ShapeType.SPIRAL -> {
      val cx = (left + right) / 2f; val cy = (top + bottom) / 2f
      val maxRx = sz.width / 2f; val maxRy = sz.height / 2f
      val path = Path()
      val steps = 48
      for (i in 0..steps) {
        val t = i.toFloat() / steps
        val ang = t * 4.5 * Math.PI
        val px = cx + (maxRx * t * cos(ang)).toFloat()
        val py = cy + (maxRy * t * sin(ang)).toFloat()
        if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
      }
      drawPath(path, strokeColor, style = ComposeStroke(width = strokeWidthPx))
    }
    ShapeType.CLOUD -> {
      val cy = (top + bottom) / 2f
      val path = Path().apply {
        addOval(androidx.compose.ui.geometry.Rect(left, cy - sz.height * 0.2f, left + sz.width * 0.45f, bottom))
        addOval(androidx.compose.ui.geometry.Rect(left + sz.width * 0.22f, top, left + sz.width * 0.72f, top + sz.height * 0.75f))
        addOval(androidx.compose.ui.geometry.Rect(left + sz.width * 0.50f, cy - sz.height * 0.25f, right, bottom))
      }
      drawPath(path, fillColor)
      drawPath(path, strokeColor, style = ComposeStroke(width = strokeWidthPx))
    }
    ShapeType.DIAMOND -> {
      val path = Path().apply {
        moveTo((left + right) / 2f, top)
        lineTo(right, (top + bottom) / 2f)
        lineTo((left + right) / 2f, bottom)
        lineTo(left, (top + bottom) / 2f)
        close()
      }
      drawPath(path, fillColor)
      drawPath(path, strokeColor, style = ComposeStroke(width = strokeWidthPx))
    }
    ShapeType.CALLOUT -> {
      val bubbleH = (sz.height * 0.78f).coerceAtLeast(10f)
      drawRoundRect(
        color = fillColor,
        topLeft = tl,
        size = Size(sz.width, bubbleH),
        cornerRadius = CornerRadius(12f * camera.zoom * density),
      )
      drawRoundRect(
        color = strokeColor,
        topLeft = tl,
        size = Size(sz.width, bubbleH),
        cornerRadius = CornerRadius(12f * camera.zoom * density),
        style = ComposeStroke(width = strokeWidthPx),
      )
      val tail = Path().apply {
        moveTo(left + sz.width * 0.2f, top + bubbleH)
        lineTo(left + sz.width * 0.14f, bottom)
        lineTo(left + sz.width * 0.36f, top + bubbleH)
      }
      drawPath(tail, fillColor)
      drawPath(tail, strokeColor, style = ComposeStroke(width = strokeWidthPx))
    }
    ShapeType.BRACKET -> {
      val path = Path().apply {
        val arm = minOf(16f * camera.zoom * density, sz.width * 0.35f)
        moveTo(right, top)
        lineTo(left, top)
        lineTo(left, bottom)
        lineTo(right, bottom)
        moveTo(left, (top + bottom) / 2f)
        lineTo((left - arm).coerceAtLeast(0f), (top + bottom) / 2f)
      }
      drawPath(path, strokeColor, style = ComposeStroke(width = strokeWidthPx))
    }
    ShapeType.COORDINATE_AXES -> {
      val cx = (left + right) / 2f
      val cy = (top + bottom) / 2f
      drawLine(strokeColor, Offset(left, cy), Offset(right, cy), strokeWidth = strokeWidthPx)
      drawLine(strokeColor, Offset(cx, bottom), Offset(cx, top), strokeWidth = strokeWidthPx)
      val ah = 8f * camera.zoom * density
      drawLine(strokeColor, Offset(right, cy), Offset(right - ah, cy - ah * 0.6f), strokeWidth = strokeWidthPx)
      drawLine(strokeColor, Offset(right, cy), Offset(right - ah, cy + ah * 0.6f), strokeWidth = strokeWidthPx)
      drawLine(strokeColor, Offset(cx, top), Offset(cx - ah * 0.6f, top + ah), strokeWidth = strokeWidthPx)
      drawLine(strokeColor, Offset(cx, top), Offset(cx + ah * 0.6f, top + ah), strokeWidth = strokeWidthPx)
    }
    ShapeType.POLYGON -> {
      if (s.points.size >= 3) {
        val path = Path()
        s.points.forEachIndexed { idx, np ->
          val px = left + np.x * sz.width
          val py = top + np.y * sz.height
          if (idx == 0) path.moveTo(px, py) else path.lineTo(px, py)
        }
        path.close()
        drawPath(path, fillColor)
        drawPath(path, strokeColor, style = ComposeStroke(width = strokeWidthPx))
      }
    }
    ShapeType.CUBE_3D -> {
      val dx = sz.width * 0.24f
      val dy = sz.height * 0.24f
      val frontSize = Size((sz.width - dx).coerceAtLeast(8f), (sz.height - dy).coerceAtLeast(8f))
      val frontTl = Offset(left, top + dy)
      val backTl = Offset(left + dx, top)
      drawRect(fillColor, topLeft = backTl, size = frontSize)
      drawRect(fillColor, topLeft = frontTl, size = frontSize)
      drawRect(strokeColor, topLeft = backTl, size = frontSize, style = ComposeStroke(width = strokeWidthPx))
      drawRect(strokeColor, topLeft = frontTl, size = frontSize, style = ComposeStroke(width = strokeWidthPx))
      drawLine(strokeColor, frontTl, backTl, strokeWidthPx)
      drawLine(strokeColor, Offset(frontTl.x + frontSize.width, frontTl.y), Offset(backTl.x + frontSize.width, backTl.y), strokeWidthPx)
      drawLine(strokeColor, Offset(frontTl.x, frontTl.y + frontSize.height), Offset(backTl.x, backTl.y + frontSize.height), strokeWidthPx)
      drawLine(strokeColor, Offset(frontTl.x + frontSize.width, frontTl.y + frontSize.height), Offset(backTl.x + frontSize.width, backTl.y + frontSize.height), strokeWidthPx)
    }
    ShapeType.CYLINDER_3D -> {
      val ovalH = (sz.height * 0.24f).coerceAtLeast(8f)
      val ovalSz = Size(sz.width, ovalH)
      val bodyTop = top + ovalH / 2f
      val bodyBottom = bottom - ovalH / 2f
      drawRect(fillColor, topLeft = Offset(left, bodyTop), size = Size(sz.width, (bodyBottom - bodyTop).coerceAtLeast(4f)))
      drawOval(fillColor, topLeft = Offset(left, top), size = ovalSz)
      drawOval(fillColor, topLeft = Offset(left, bottom - ovalH), size = ovalSz)
      drawOval(strokeColor, topLeft = Offset(left, top), size = ovalSz, style = ComposeStroke(width = strokeWidthPx))
      drawLine(strokeColor, Offset(left, bodyTop), Offset(left, bodyBottom), strokeWidthPx)
      drawLine(strokeColor, Offset(right, bodyTop), Offset(right, bodyBottom), strokeWidthPx)
      drawArc(strokeColor, startAngle = 0f, sweepAngle = 180f, useCenter = false, topLeft = Offset(left, bottom - ovalH), size = ovalSz, style = ComposeStroke(width = strokeWidthPx))
    }
    ShapeType.PYRAMID_3D -> {
      val apex = Offset((left + right) / 2f, top)
      val baseMid = Offset((left + right) / 2f + sz.width * 0.08f, bottom)
      val baseY = bottom - sz.height * 0.14f
      val p = Path().apply {
        moveTo(apex.x, apex.y)
        lineTo(left, baseY)
        lineTo(baseMid.x, baseMid.y)
        lineTo(right, baseY)
        close()
      }
      drawPath(p, fillColor)
      drawPath(p, strokeColor, style = ComposeStroke(width = strokeWidthPx))
      drawLine(strokeColor, apex, baseMid, strokeWidthPx)
    }
    ShapeType.SPHERE_3D -> {
      drawOval(fillColor, topLeft = tl, size = sz)
      drawOval(strokeColor, topLeft = tl, size = sz, style = ComposeStroke(width = strokeWidthPx))
      drawOval(strokeColor.copy(alpha = 0.7f), topLeft = Offset(left, top + sz.height * 0.33f), size = Size(sz.width, sz.height * 0.34f), style = ComposeStroke(width = strokeWidthPx * 0.8f))
      drawOval(strokeColor.copy(alpha = 0.7f), topLeft = Offset(left + sz.width * 0.31f, top), size = Size(sz.width * 0.38f, sz.height), style = ComposeStroke(width = strokeWidthPx * 0.8f))
    }
  }
}

internal val PhotoNegative=androidx.compose.runtime.compositionLocalOf{false}
internal val TextNegative=androidx.compose.runtime.compositionLocalOf{false}
