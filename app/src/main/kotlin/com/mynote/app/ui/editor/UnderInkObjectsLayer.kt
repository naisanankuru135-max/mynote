package com.mynote.app.ui.editor

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mynote.app.data.ImageItem
import com.mynote.app.data.PageObjects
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
) {
  val density = LocalDensity.current.density

  Box(modifier = modifier.fillMaxSize().clipToBounds()) {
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

    // 4. Text Boxes
    objects.textBoxes.forEach { tb ->
      TextBoxVisualItem(
        item = tb,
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
  Box(
    modifier = Modifier
      .offset { IntOffset(tl.x.roundToInt(), tl.y.roundToInt()) }
      .size(width = wDp, height = hDp)
      .rotate(item.rotationDegrees),
  ) {
    Image(
      bitmap = bmp,
      contentDescription = item.caption,
      contentScale = ContentScale.Fit,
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
      textAlign = when (item.textAlign) {
        1 -> TextAlign.Center
        2 -> TextAlign.End
        else -> TextAlign.Start
      },
      fontSize = (item.fontSizeSp * camera.zoom).coerceIn(8f, 48f).sp,
      lineHeight = (item.fontSizeSp * 1.35f * camera.zoom).coerceIn(11f, 64f).sp,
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
    ShapeType.RECTANGLE -> {
      drawRect(fillColor, topLeft = tl, size = sz)
      drawRect(strokeColor, topLeft = tl, size = sz, style = ComposeStroke(width = strokeWidthPx))
    }
    ShapeType.CIRCLE -> {
      drawOval(fillColor, topLeft = tl, size = sz)
      drawOval(strokeColor, topLeft = tl, size = sz, style = ComposeStroke(width = strokeWidthPx))
    }
    ShapeType.ARROW -> {
      drawLine(strokeColor, p1, p2, strokeWidth = strokeWidthPx, cap = StrokeCap.Round)
      val angle = atan2((p2.y - p1.y).toDouble(), (p2.x - p1.x).toDouble())
      val head = (14f * camera.zoom * density).coerceAtLeast(10f)
      val a1 = Offset((p2.x - head * cos(angle - 0.45)).toFloat(), (p2.y - head * sin(angle - 0.45)).toFloat())
      val a2 = Offset((p2.x - head * cos(angle + 0.45)).toFloat(), (p2.y - head * sin(angle + 0.45)).toFloat())
      drawLine(strokeColor, p2, a1, strokeWidth = strokeWidthPx, cap = StrokeCap.Round)
      drawLine(strokeColor, p2, a2, strokeWidth = strokeWidthPx, cap = StrokeCap.Round)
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
  }
}
