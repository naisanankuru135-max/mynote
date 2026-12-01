package com.mynote.app.data

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.util.Xml
import androidx.core.graphics.createBitmap
import androidx.core.graphics.toColorInt
import androidx.ink.brush.compose.composeColor
import androidx.ink.strokes.StrokeInput
import org.xmlpull.v1.XmlPullParser
import java.io.StringReader
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

/**
 * Strips potentially unsafe constructs from untrusted or AI-generated SVG markup before
 * rendering on Android Canvas or exporting.
 */
object SvgSanitizer {

  private val DANGEROUS_BLOCKS = listOf(
    Regex("(?is)<!DOCTYPE[^>]*>"),
    Regex("(?is)<!ENTITY[^>]*>"),
    Regex("(?is)<script\\b[^>]*>.*?</script>"),
    Regex("(?is)<script\\b[^>]*/?>"),
    Regex("(?is)<iframe\\b[^>]*>.*?</iframe>"),
    Regex("(?is)<iframe\\b[^>]*/?>"),
    Regex("(?is)<object\\b[^>]*>.*?</object>"),
    Regex("(?is)<object\\b[^>]*/?>"),
    Regex("(?is)<embed\\b[^>]*>.*?</embed>"),
    Regex("(?is)<embed\\b[^>]*/?>"),
    Regex("(?is)<foreignObject\\b[^>]*>.*?</foreignObject>"),
    Regex("(?is)<foreignObject\\b[^>]*/?>"),
  )

  private val EVENT_HANDLER_ATTR = Regex("(?is)\\s+on[a-z]+\\s*=\\s*(?:\"[^\"]*\"|'[^']*'|[^\\s>]+)")
  private val JAVASCRIPT_URI = Regex("(?is)(href|xlink:href|src)\\s*=\\s*([\"'])\\s*javascript:[^\"']*\\2")
  private val EXTERNAL_HREF = Regex("(?is)(href|xlink:href)\\s*=\\s*([\"'])\\s*https?://[^\"']*\\2")

  fun extractAndSanitize(rawText: String): String? {
    val start = rawText.indexOf("<svg", ignoreCase = true)
    val end = rawText.lastIndexOf("</svg>", ignoreCase = true)
    val slice = if (start >= 0 && end > start) {
      rawText.substring(start, end + "</svg>".length)
    } else if (rawText.trimStart().startsWith("<svg", ignoreCase = true)) {
      rawText.trim()
    } else {
      return null
    }
    return sanitize(slice)
  }

  fun sanitize(raw: String): String {
    var out = raw.trim()
    DANGEROUS_BLOCKS.forEach { regex ->
      out = regex.replace(out, "")
    }
    out = EVENT_HANDLER_ATTR.replace(out, "")
    out = JAVASCRIPT_URI.replace(out, "")
    out = EXTERNAL_HREF.replace(out, "")
    if (!out.contains("<svg", ignoreCase = true)) {
      return """<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 100 100"></svg>"""
    }
    return out
  }
}

/**
 * Pure-Kotlin vector SVG renderer backed by [XmlPullParser] and [android.graphics.Canvas].
 * Supports viewBox, nested `<g transform="translate(...) scale(...) rotate(...)">`,
 * `<rect>`, `<circle>`, `<ellipse>`, `<line>`, `<polyline>`, `<polygon>`, `<path>` (M/m/L/l/H/h/V/v/C/c/Q/q/Z/z),
 * and `<text>`, plus crisp stroke-to-SVG export for "My Stamps".
 */
object SvgRenderer {

  private data class RenderStyle(
    val fillColor: Int? = Color.BLACK,
    val strokeColor: Int? = null,
    val strokeWidth: Float = 1f,
    val fillOpacity: Float = 1f,
    val strokeOpacity: Float = 1f,
    val opacity: Float = 1f,
    val fontSize: Float = 16f,
    val dashArray: List<Float>? = null,
    val dashOffset: Float = 0f,
  )

  fun renderToBitmap(
    svgContent: String,
    widthPx: Int,
    heightPx: Int,
  ): Bitmap {
    val w = widthPx.coerceIn(16, 2400)
    val h = heightPx.coerceIn(16, 2400)
    val bmp = createBitmap(w, h)
    val canvas = Canvas(bmp)
    renderToCanvas(canvas, svgContent, RectF(0f, 0f, w.toFloat(), h.toFloat()))
    return bmp
  }

  fun renderToCanvas(
    canvas: Canvas,
    svgContent: String,
    dstRect: RectF,
  ) {
    val cleanSvg = SvgSanitizer.sanitize(svgContent)
    try {
      val parser = Xml.newPullParser()
      parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
      parser.setInput(StringReader(cleanSvg))

      var viewBox = RectF(0f, 0f, 100f, 100f)
      var hasConfiguredRoot = false
      val styleStack = ArrayDeque<RenderStyle>()
      styleStack.addLast(RenderStyle())
      val matrixDepths = mutableListOf<Int>()

      var textPending: Triple<Float, Float, String?>? = null
      val textBuffer = StringBuilder()

      var event = parser.eventType
      var rootSaveCount = -1
      while (event != XmlPullParser.END_DOCUMENT) {
        when (event) {
          XmlPullParser.START_TAG -> {
            val tag = parser.name?.lowercase(Locale.ROOT).orEmpty()
            val parentStyle = styleStack.last()
            val nextStyle = parseStyle(parser, parentStyle)
            styleStack.addLast(nextStyle)

            if (tag == "svg" && !hasConfiguredRoot) {
              hasConfiguredRoot = true
              viewBox = parseViewBox(parser)
              rootSaveCount = canvas.save()
              canvas.clipRect(dstRect)
              val sx = dstRect.width() / viewBox.width().coerceAtLeast(1f)
              val sy = dstRect.height() / viewBox.height().coerceAtLeast(1f)
              val uniformScale = minOf(sx, sy)
              val dx = dstRect.left + (dstRect.width() - viewBox.width() * uniformScale) / 2f
              val dy = dstRect.top + (dstRect.height() - viewBox.height() * uniformScale) / 2f
              canvas.translate(dx, dy)
              canvas.scale(uniformScale, uniformScale)
              canvas.translate(-viewBox.left, -viewBox.top)
              matrixDepths.add(rootSaveCount)
            } else {
              val transformAttr = parser.getAttributeValue(null, "transform")
              if (!transformAttr.isNullOrBlank()) {
                val save = canvas.save()
                applyTransform(canvas, transformAttr)
                matrixDepths.add(save)
              } else {
                matrixDepths.add(-1)
              }
            }

            when (tag) {
              "rect" -> drawRectElement(canvas, parser, nextStyle)
              "circle" -> drawCircleElement(canvas, parser, nextStyle)
              "ellipse" -> drawEllipseElement(canvas, parser, nextStyle)
              "line" -> drawLineElement(canvas, parser, nextStyle)
              "polyline" -> drawPolyElement(canvas, parser, nextStyle, close = false)
              "polygon" -> drawPolyElement(canvas, parser, nextStyle, close = true)
              "path" -> drawPathElement(canvas, parser, nextStyle)
              "text" -> {
                val tx = attrFloat(parser, "x", 0f)
                val ty = attrFloat(parser, "y", 16f)
                val anchor = parser.getAttributeValue(null, "text-anchor")
                textPending = Triple(tx, ty, anchor)
                textBuffer.setLength(0)
              }
            }
          }

          XmlPullParser.TEXT -> {
            if (textPending != null) {
              textBuffer.append(parser.text.orEmpty())
            }
          }

          XmlPullParser.END_TAG -> {
            val tag = parser.name?.lowercase(Locale.ROOT).orEmpty()
            val curStyle = styleStack.lastOrNull() ?: RenderStyle()
            if (tag == "text" && textPending != null) {
              val (tx, ty, anchor) = textPending
              val txt = textBuffer.toString().trim()
              if (txt.isNotEmpty() && curStyle.fillColor != null) {
                val tp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                  color = applyAlpha(curStyle.fillColor, curStyle.opacity * curStyle.fillOpacity)
                  textSize = curStyle.fontSize.coerceIn(4f, 200f)
                  textAlign = when (anchor?.lowercase(Locale.ROOT)) {
                    "middle" -> Paint.Align.CENTER
                    "end" -> Paint.Align.RIGHT
                    else -> Paint.Align.LEFT
                  }
                }
                canvas.drawText(txt, tx, ty, tp)
              }
              textPending = null
            }
            if (styleStack.size > 1) styleStack.removeLast()
            val saveToRestore = matrixDepths.removeLastOrNull() ?: -1
            if (saveToRestore >= 0) {
              canvas.restoreToCount(saveToRestore)
            }
          }
        }
        event = parser.next()
      }
      if (rootSaveCount >= 0 && canvas.saveCount > rootSaveCount) {
        canvas.restoreToCount(rootSaveCount)
      }
    } catch (_: Exception) {
      // Malformed SVG fails softly without crashing UI/PDF rendering
    }
  }

  /**
   * Converts lasso-selected strokes into a clean standalone SVG document for reusable "My Stamps".
   */
  fun strokesToSvg(strokes: List<TimedStroke>): Triple<String, Float, Float> {
    if (strokes.isEmpty()) {
      return Triple("""<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 120 120"></svg>""", 120f, 120f)
    }
    var minX = Float.POSITIVE_INFINITY
    var minY = Float.POSITIVE_INFINITY
    var maxX = Float.NEGATIVE_INFINITY
    var maxY = Float.NEGATIVE_INFINITY
    val pt = StrokeInput()
    strokes.forEach { timed ->
      val inp = timed.stroke.inputs
      for (i in 0 until inp.size) {
        inp.populate(i, pt)
        if (pt.x < minX) minX = pt.x
        if (pt.y < minY) minY = pt.y
        if (pt.x > maxX) maxX = pt.x
        if (pt.y > maxY) maxY = pt.y
      }
    }
    val pad = 12f
    val left = minX - pad
    val top = minY - pad
    val width = (maxX - minX + pad * 2f).coerceAtLeast(32f)
    val height = (maxY - minY + pad * 2f).coerceAtLeast(32f)

    val sb = StringBuilder()
    sb.append(
      String.format(
        Locale.US,
        """<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 %.1f %.1f">""",
        width,
        height,
      ),
    )
    strokes.forEach { timed ->
      val s = timed.stroke
      val inp = s.inputs
      if (inp.size < 1) return@forEach
      val c = s.brush.composeColor
      val r = (c.red * 255).roundToInt().coerceIn(0, 255)
      val g = (c.green * 255).roundToInt().coerceIn(0, 255)
      val b = (c.blue * 255).roundToInt().coerceIn(0, 255)
      val hex = String.format(Locale.US, "#%02X%02X%02X", r, g, b)
      val opacity = c.alpha.coerceIn(0.05f, 1f)
      val sw = s.brush.size.coerceIn(0.8f, 32f)
      sb.append("""<path fill="none" stroke="$hex" stroke-width="${String.format(Locale.US, "%.2f", sw)}" stroke-opacity="${String.format(Locale.US, "%.2f", opacity)}" stroke-linecap="round" stroke-linejoin="round" d="""")
      for (i in 0 until inp.size) {
        inp.populate(i, pt)
        val cmd = if (i == 0) "M" else " L"
        sb.append(String.format(Locale.US, "%s%.1f %.1f", cmd, pt.x - left, pt.y - top))
      }
      sb.append(""""/>""")
    }
    sb.append("</svg>")
    return Triple(sb.toString(), width, height)
  }

  private fun parseViewBox(parser: XmlPullParser): RectF {
    val vb = parser.getAttributeValue(null, "viewBox")
    if (!vb.isNullOrBlank()) {
      val nums = Regex("[-+]?(?:\\d+\\.?\\d*|\\.\\d+)").findAll(vb).mapNotNull { it.value.toFloatOrNull() }.toList()
      if (nums.size == 4 && nums[2] > 0f && nums[3] > 0f) {
        return RectF(nums[0], nums[1], nums[0] + nums[2], nums[1] + nums[3])
      }
    }
    val w = parseDimension(parser.getAttributeValue(null, "width")) ?: 100f
    val h = parseDimension(parser.getAttributeValue(null, "height")) ?: 100f
    return RectF(0f, 0f, w.coerceAtLeast(1f), h.coerceAtLeast(1f))
  }

  private fun parseDimension(raw: String?): Float? {
    if (raw.isNullOrBlank()) return null
    val num = raw.trim().removeSuffix("px").removeSuffix("dp").removeSuffix("pt").trim()
    return num.toFloatOrNull()
  }

  private fun parseStyle(parser: XmlPullParser, parent: RenderStyle): RenderStyle {
    var s = parent
    val styleAttr = parser.getAttributeValue(null, "style")
    val styleMap = mutableMapOf<String, String>()
    if (!styleAttr.isNullOrBlank()) {
      styleAttr.split(';').forEach { part ->
        val idx = part.indexOf(':')
        if (idx > 0) {
          styleMap[part.substring(0, idx).trim().lowercase(Locale.ROOT)] =
            part.substring(idx + 1).trim()
        }
      }
    }
    fun getAttr(name: String): String? =
      styleMap[name] ?: parser.getAttributeValue(null, name)

    getAttr("fill")?.let { raw ->
      s = s.copy(fillColor = if (raw.equals("none", ignoreCase = true)) null else parseColorSafe(raw, s.fillColor ?: Color.BLACK))
    }
    getAttr("stroke")?.let { raw ->
      s = s.copy(strokeColor = if (raw.equals("none", ignoreCase = true)) null else parseColorSafe(raw, Color.BLACK))
    }
    getAttr("stroke-width")?.let { raw ->
      parseDimension(raw)?.let { w -> s = s.copy(strokeWidth = w.coerceAtLeast(0.2f)) }
    }
    getAttr("fill-opacity")?.toFloatOrNull()?.let { s = s.copy(fillOpacity = it.coerceIn(0f, 1f)) }
    getAttr("stroke-opacity")?.toFloatOrNull()?.let { s = s.copy(strokeOpacity = it.coerceIn(0f, 1f)) }
    getAttr("opacity")?.toFloatOrNull()?.let { s = s.copy(opacity = s.opacity * it.coerceIn(0f, 1f)) }
    getAttr("font-size")?.let { raw ->
      parseDimension(raw)?.let { fs -> s = s.copy(fontSize = fs) }
    }
    getAttr("stroke-dasharray")?.let { raw ->
      if (raw.equals("none", ignoreCase = true)) {
        s = s.copy(dashArray = null)
      } else {
        val parsed = Regex("[-+]?(?:\\d+\\.?\\d*|\\.\\d+)")
          .findAll(raw)
          .mapNotNull { it.value.toFloatOrNull() }
          .filter { it >= 0f }
          .toList()
        if (parsed.isNotEmpty()) {
          val normalized = if (parsed.size % 2 == 1) parsed + parsed else parsed
          s = s.copy(dashArray = normalized)
        }
      }
    }
    getAttr("stroke-dashoffset")?.let { raw ->
      parseDimension(raw)?.let { off -> s = s.copy(dashOffset = off) }
    }
    return s
  }

  private fun parseColorSafe(raw: String, fallback: Int): Int {
    val clean = raw.trim().lowercase(Locale.ROOT)
    return when {
      clean == "black" -> Color.BLACK
      clean == "white" -> Color.WHITE
      clean == "red" -> Color.RED
      clean == "blue" -> Color.BLUE
      clean == "green" -> Color.rgb(0, 128, 0)
      clean == "gray" || clean == "grey" -> Color.GRAY
      clean == "yellow" -> Color.YELLOW
      clean == "orange" -> Color.rgb(255, 165, 0)
      clean == "purple" -> Color.rgb(128, 0, 128)
      clean == "teal" -> Color.rgb(0, 128, 128)
      clean == "transparent" -> Color.TRANSPARENT
      clean.startsWith("#") && clean.length == 4 -> {
        val r = clean[1]; val g = clean[2]; val b = clean[3]
        runCatching { "#$r$r$g$g$b$b".toColorInt() }.getOrDefault(fallback)
      }
      clean.startsWith("#") -> runCatching { clean.toColorInt() }.getOrDefault(fallback)
      clean.startsWith("rgb(") -> {
        val nums = Regex("\\d+").findAll(clean).mapNotNull { it.value.toIntOrNull() }.toList()
        if (nums.size >= 3) Color.rgb(nums[0].coerceIn(0, 255), nums[1].coerceIn(0, 255), nums[2].coerceIn(0, 255))
        else fallback
      }
      else -> runCatching { clean.toColorInt() }.getOrDefault(fallback)
    }
  }

  private fun applyAlpha(color: Int, alphaFraction: Float): Int {
    val baseAlpha = Color.alpha(color)
    val finalAlpha = (baseAlpha * alphaFraction.coerceIn(0f, 1f)).roundToInt().coerceIn(0, 255)
    return Color.argb(finalAlpha, Color.red(color), Color.green(color), Color.blue(color))
  }

  private fun fillPaint(style: RenderStyle): Paint? {
    val color = style.fillColor ?: return null
    val a = style.opacity * style.fillOpacity
    if (a <= 0f) return null
    return Paint(Paint.ANTI_ALIAS_FLAG).apply {
      this.style = Paint.Style.FILL
      this.color = applyAlpha(color, a)
    }
  }

  private fun strokePaint(style: RenderStyle): Paint? {
    val color = style.strokeColor ?: return null
    val a = style.opacity * style.strokeOpacity
    if (a <= 0f) return null
    return Paint(Paint.ANTI_ALIAS_FLAG).apply {
      this.style = Paint.Style.STROKE
      this.color = applyAlpha(color, a)
      this.strokeWidth = style.strokeWidth
      this.strokeCap = Paint.Cap.ROUND
      this.strokeJoin = Paint.Join.ROUND
      style.dashArray?.takeIf { list -> list.size >= 2 && list.any { it > 0f } }?.let { list ->
        this.pathEffect = DashPathEffect(list.toFloatArray(), style.dashOffset)
      }
    }
  }

  private fun drawRectElement(canvas: Canvas, parser: XmlPullParser, style: RenderStyle) {
    val x = attrFloat(parser, "x", 0f)
    val y = attrFloat(parser, "y", 0f)
    val w = attrFloat(parser, "width", 0f)
    val h = attrFloat(parser, "height", 0f)
    if (w <= 0f || h <= 0f) return
    val rx = attrFloat(parser, "rx", 0f)
    val ry = attrFloat(parser, "ry", rx)
    val rect = RectF(x, y, x + w, y + h)
    fillPaint(style)?.let { canvas.drawRoundRect(rect, rx, ry, it) }
    strokePaint(style)?.let { canvas.drawRoundRect(rect, rx, ry, it) }
  }

  private fun drawCircleElement(canvas: Canvas, parser: XmlPullParser, style: RenderStyle) {
    val cx = attrFloat(parser, "cx", 0f)
    val cy = attrFloat(parser, "cy", 0f)
    val r = attrFloat(parser, "r", 0f)
    if (r <= 0f) return
    fillPaint(style)?.let { canvas.drawCircle(cx, cy, r, it) }
    strokePaint(style)?.let { canvas.drawCircle(cx, cy, r, it) }
  }

  private fun drawEllipseElement(canvas: Canvas, parser: XmlPullParser, style: RenderStyle) {
    val cx = attrFloat(parser, "cx", 0f)
    val cy = attrFloat(parser, "cy", 0f)
    val rx = attrFloat(parser, "rx", 0f)
    val ry = attrFloat(parser, "ry", 0f)
    if (rx <= 0f || ry <= 0f) return
    val rect = RectF(cx - rx, cy - ry, cx + rx, cy + ry)
    fillPaint(style)?.let { canvas.drawOval(rect, it) }
    strokePaint(style)?.let { canvas.drawOval(rect, it) }
  }

  private fun drawLineElement(canvas: Canvas, parser: XmlPullParser, style: RenderStyle) {
    val x1 = attrFloat(parser, "x1", 0f)
    val y1 = attrFloat(parser, "y1", 0f)
    val x2 = attrFloat(parser, "x2", 0f)
    val y2 = attrFloat(parser, "y2", 0f)
    strokePaint(style)?.let { canvas.drawLine(x1, y1, x2, y2, it) }
  }

  private fun drawPolyElement(canvas: Canvas, parser: XmlPullParser, style: RenderStyle, close: Boolean) {
    val ptsStr = parser.getAttributeValue(null, "points") ?: return
    val nums = Regex("[-+]?(?:\\d+\\.?\\d*|\\.\\d+)").findAll(ptsStr).mapNotNull { it.value.toFloatOrNull() }.toList()
    if (nums.size < 4) return
    val path = Path()
    path.moveTo(nums[0], nums[1])
    var i = 2
    while (i + 1 < nums.size) {
      path.lineTo(nums[i], nums[i + 1])
      i += 2
    }
    if (close) path.close()
    if (close) fillPaint(style)?.let { canvas.drawPath(path, it) }
    strokePaint(style)?.let { canvas.drawPath(path, it) }
  }

  private fun drawPathElement(canvas: Canvas, parser: XmlPullParser, style: RenderStyle) {
    val d = parser.getAttributeValue(null, "d") ?: return
    val path = parseSvgPath(d)
    fillPaint(style)?.let { canvas.drawPath(path, it) }
    strokePaint(style)?.let { canvas.drawPath(path, it) }
  }

  internal fun parseSvgPath(d: String): Path {
    val path = Path()
    val tokens = Regex("[a-zA-Z]|[-+]?(?:\\d+\\.?\\d*|\\.\\d+)(?:[eE][-+]?\\d+)?")
      .findAll(d)
      .map { it.value }
      .toList()
    var i = 0
    var curX = 0f
    var curY = 0f
    var startX = 0f
    var startY = 0f
    var lastCmd = 'M'
    var lastCubicCtrlX = 0f
    var lastCubicCtrlY = 0f
    var lastQuadCtrlX = 0f
    var lastQuadCtrlY = 0f

    fun nextFloat(): Float? = tokens.getOrNull(i++)?.toFloatOrNull()
    fun hasNumber(): Boolean = i < tokens.size && tokens[i].firstOrNull()?.let { !it.isLetter() } == true

    while (i < tokens.size) {
      val token = tokens[i]
      val cmd = if (token.length == 1 && token[0].isLetter()) {
        i++
        token[0]
      } else {
        if (lastCmd == 'M') 'L' else if (lastCmd == 'm') 'l' else lastCmd
      }

      when (cmd) {
        'M', 'm' -> {
          val x = nextFloat() ?: break
          val y = nextFloat() ?: break
          curX = if (cmd == 'm') curX + x else x
          curY = if (cmd == 'm') curY + y else y
          startX = curX
          startY = curY
          path.moveTo(curX, curY)
          while (hasNumber()) {
            val lx = nextFloat() ?: break
            val ly = nextFloat() ?: break
            curX = if (cmd == 'm') curX + lx else lx
            curY = if (cmd == 'm') curY + ly else ly
            path.lineTo(curX, curY)
          }
          lastCubicCtrlX = curX; lastCubicCtrlY = curY
          lastQuadCtrlX = curX; lastQuadCtrlY = curY
        }
        'L', 'l' -> {
          while (hasNumber()) {
            val x = nextFloat() ?: break
            val y = nextFloat() ?: break
            curX = if (cmd == 'l') curX + x else x
            curY = if (cmd == 'l') curY + y else y
            path.lineTo(curX, curY)
          }
          lastCubicCtrlX = curX; lastCubicCtrlY = curY
          lastQuadCtrlX = curX; lastQuadCtrlY = curY
        }
        'H', 'h' -> {
          while (hasNumber()) {
            val x = nextFloat() ?: break
            curX = if (cmd == 'h') curX + x else x
            path.lineTo(curX, curY)
          }
          lastCubicCtrlX = curX; lastCubicCtrlY = curY
          lastQuadCtrlX = curX; lastQuadCtrlY = curY
        }
        'V', 'v' -> {
          while (hasNumber()) {
            val y = nextFloat() ?: break
            curY = if (cmd == 'v') curY + y else y
            path.lineTo(curX, curY)
          }
          lastCubicCtrlX = curX; lastCubicCtrlY = curY
          lastQuadCtrlX = curX; lastQuadCtrlY = curY
        }
        'C', 'c' -> {
          while (hasNumber()) {
            val x1 = nextFloat() ?: break
            val y1 = nextFloat() ?: break
            val x2 = nextFloat() ?: break
            val y2 = nextFloat() ?: break
            val x = nextFloat() ?: break
            val y = nextFloat() ?: break
            val ax1 = if (cmd == 'c') curX + x1 else x1
            val ay1 = if (cmd == 'c') curY + y1 else y1
            val ax2 = if (cmd == 'c') curX + x2 else x2
            val ay2 = if (cmd == 'c') curY + y2 else y2
            curX = if (cmd == 'c') curX + x else x
            curY = if (cmd == 'c') curY + y else y
            path.cubicTo(ax1, ay1, ax2, ay2, curX, curY)
            lastCubicCtrlX = ax2
            lastCubicCtrlY = ay2
          }
          lastQuadCtrlX = curX; lastQuadCtrlY = curY
        }
        'S', 's' -> {
          while (hasNumber()) {
            val x2 = nextFloat() ?: break
            val y2 = nextFloat() ?: break
            val x = nextFloat() ?: break
            val y = nextFloat() ?: break
            val ax1 = if (lastCmd in charArrayOf('C', 'c', 'S', 's')) 2f * curX - lastCubicCtrlX else curX
            val ay1 = if (lastCmd in charArrayOf('C', 'c', 'S', 's')) 2f * curY - lastCubicCtrlY else curY
            val ax2 = if (cmd == 's') curX + x2 else x2
            val ay2 = if (cmd == 's') curY + y2 else y2
            curX = if (cmd == 's') curX + x else x
            curY = if (cmd == 's') curY + y else y
            path.cubicTo(ax1, ay1, ax2, ay2, curX, curY)
            lastCubicCtrlX = ax2
            lastCubicCtrlY = ay2
            lastCmd = cmd
          }
          lastQuadCtrlX = curX; lastQuadCtrlY = curY
        }
        'Q', 'q' -> {
          while (hasNumber()) {
            val x1 = nextFloat() ?: break
            val y1 = nextFloat() ?: break
            val x = nextFloat() ?: break
            val y = nextFloat() ?: break
            val ax1 = if (cmd == 'q') curX + x1 else x1
            val ay1 = if (cmd == 'q') curY + y1 else y1
            curX = if (cmd == 'q') curX + x else x
            curY = if (cmd == 'q') curY + y else y
            path.quadTo(ax1, ay1, curX, curY)
            lastQuadCtrlX = ax1
            lastQuadCtrlY = ay1
          }
          lastCubicCtrlX = curX; lastCubicCtrlY = curY
        }
        'T', 't' -> {
          while (hasNumber()) {
            val x = nextFloat() ?: break
            val y = nextFloat() ?: break
            val ax1 = if (lastCmd in charArrayOf('Q', 'q', 'T', 't')) 2f * curX - lastQuadCtrlX else curX
            val ay1 = if (lastCmd in charArrayOf('Q', 'q', 'T', 't')) 2f * curY - lastQuadCtrlY else curY
            curX = if (cmd == 't') curX + x else x
            curY = if (cmd == 't') curY + y else y
            path.quadTo(ax1, ay1, curX, curY)
            lastQuadCtrlX = ax1
            lastQuadCtrlY = ay1
            lastCmd = cmd
          }
          lastCubicCtrlX = curX; lastCubicCtrlY = curY
        }
        'A', 'a' -> {
          while (hasNumber()) {
            val rxIn = nextFloat() ?: break
            val ryIn = nextFloat() ?: break
            val xAxisRot = nextFloat() ?: break
            val largeArc = (nextFloat() ?: break) != 0f
            val sweep = (nextFloat() ?: break) != 0f
            val x = nextFloat() ?: break
            val y = nextFloat() ?: break
            val nx = if (cmd == 'a') curX + x else x
            val ny = if (cmd == 'a') curY + y else y
            appendSvgArc(path, curX, curY, rxIn, ryIn, xAxisRot, largeArc, sweep, nx, ny)
            curX = nx
            curY = ny
          }
          lastCubicCtrlX = curX; lastCubicCtrlY = curY
          lastQuadCtrlX = curX; lastQuadCtrlY = curY
        }
        'Z', 'z' -> {
          path.close()
          curX = startX
          curY = startY
          lastCubicCtrlX = curX; lastCubicCtrlY = curY
          lastQuadCtrlX = curX; lastQuadCtrlY = curY
        }
        else -> {
          while (hasNumber()) i++
        }
      }
      lastCmd = cmd
    }
    return path
  }

  private fun appendSvgArc(
    path: Path,
    x0: Float,
    y0: Float,
    rxIn: Float,
    ryIn: Float,
    angleDeg: Float,
    largeArcFlag: Boolean,
    sweepFlag: Boolean,
    x: Float,
    y: Float,
  ) {
    if (abs(x0 - x) < 1e-4f && abs(y0 - y) < 1e-4f) return
    var rx = abs(rxIn)
    var ry = abs(ryIn)
    if (rx < 1e-4f || ry < 1e-4f) {
      path.lineTo(x, y)
      return
    }
    val rad = Math.toRadians(angleDeg.toDouble())
    val cosPhi = cos(rad)
    val sinPhi = sin(rad)
    val dx2 = (x0 - x) / 2.0
    val dy2 = (y0 - y) / 2.0
    val x1p = cosPhi * dx2 + sinPhi * dy2
    val y1p = -sinPhi * dx2 + cosPhi * dy2

    val rxSq = rx.toDouble() * rx.toDouble()
    val rySq = ry.toDouble() * ry.toDouble()
    val x1pSq = x1p * x1p
    val y1pSq = y1p * y1p
    val lambda = x1pSq / rxSq + y1pSq / rySq
    var rxD = rx.toDouble()
    var ryD = ry.toDouble()
    if (lambda > 1.0) {
      val scale = sqrt(lambda)
      rxD *= scale
      ryD *= scale
    }

    val rxD2 = rxD * rxD
    val ryD2 = ryD * ryD
    val num = max(0.0, rxD2 * ryD2 - rxD2 * y1pSq - ryD2 * x1pSq)
    val den = rxD2 * y1pSq + ryD2 * x1pSq
    val factor = if (den < 1e-12) 0.0 else sqrt(num / den) * if (largeArcFlag == sweepFlag) -1.0 else 1.0
    val cxp = factor * (rxD * y1p / ryD)
    val cyp = factor * (-ryD * x1p / rxD)

    val cx = cosPhi * cxp - sinPhi * cyp + (x0 + x) / 2.0
    val cy = sinPhi * cxp + cosPhi * cyp + (y0 + y) / 2.0

    fun vectorAngle(ux: Double, uy: Double, vx: Double, vy: Double): Double {
      val dot = ux * vx + uy * vy
      val len = hypot(ux, uy) * hypot(vx, vy)
      val c = if (len < 1e-12) 1.0 else (dot / len).coerceIn(-1.0, 1.0)
      val ang = acos(c)
      return if (ux * vy - uy * vx < 0.0) -ang else ang
    }

    val theta1 = vectorAngle(1.0, 0.0, (x1p - cxp) / rxD, (y1p - cyp) / ryD)
    var dTheta = vectorAngle((x1p - cxp) / rxD, (y1p - cyp) / ryD, (-x1p - cxp) / rxD, (-y1p - cyp) / ryD)
    if (!sweepFlag && dTheta > 0.0) dTheta -= 2.0 * PI
    if (sweepFlag && dTheta < 0.0) dTheta += 2.0 * PI

    val segments = ceil(abs(dTheta) / (PI / 2.0)).toInt().coerceIn(1, 8)
    val delta = dTheta / segments
    val alpha = (4.0 / 3.0) * tan(delta / 4.0)

    var t1 = theta1
    var cosT1 = cos(t1)
    var sinT1 = sin(t1)
    for (sIdx in 0 until segments) {
      val t2 = t1 + delta
      val cosT2 = cos(t2)
      val sinT2 = sin(t2)
      val e1x = cosT1 - alpha * sinT1
      val e1y = sinT1 + alpha * cosT1
      val e2x = cosT2 + alpha * sinT2
      val e2y = sinT2 - alpha * cosT2

      val p1x = cx + cosPhi * rxD * e1x - sinPhi * ryD * e1y
      val p1y = cy + sinPhi * rxD * e1x + cosPhi * ryD * e1y
      val p2x = cx + cosPhi * rxD * e2x - sinPhi * ryD * e2y
      val p2y = cy + sinPhi * rxD * e2x + cosPhi * ryD * e2y
      val ex = cx + cosPhi * rxD * cosT2 - sinPhi * ryD * sinT2
      val ey = cy + sinPhi * rxD * cosT2 + cosPhi * ryD * sinT2
      path.cubicTo(p1x.toFloat(), p1y.toFloat(), p2x.toFloat(), p2y.toFloat(), ex.toFloat(), ey.toFloat())
      t1 = t2
      cosT1 = cosT2
      sinT1 = sinT2
    }
  }

  private fun applyTransform(canvas: Canvas, transform: String) {
    val calls = Regex("([a-zA-Z]+)\\s*\\(([^)]*)\\)").findAll(transform)
    val matrix = Matrix()
    for (match in calls) {
      val name = match.groupValues[1].lowercase(Locale.ROOT)
      val args = Regex("[-+]?(?:\\d+\\.?\\d*|\\.\\d+)")
        .findAll(match.groupValues[2])
        .mapNotNull { it.value.toFloatOrNull() }
        .toList()
      when (name) {
        "translate" -> if (args.isNotEmpty()) {
          matrix.preTranslate(args[0], args.getOrElse(1) { 0f })
        }
        "scale" -> if (args.isNotEmpty()) {
          matrix.preScale(args[0], args.getOrElse(1) { args[0] })
        }
        "rotate" -> when {
          args.size >= 3 -> matrix.preRotate(args[0], args[1], args[2])
          args.isNotEmpty() -> matrix.preRotate(args[0])
        }
      }
    }
    canvas.concat(matrix)
  }

  private fun attrFloat(parser: XmlPullParser, name: String, default: Float): Float =
    parseDimension(parser.getAttributeValue(null, name)) ?: default
}
