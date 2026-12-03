package com.mynote.app.data

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import androidx.core.graphics.createBitmap
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.io.OutputStream
import java.util.Locale
import kotlin.math.max
import kotlin.math.min

/**
 * G-43: Pro Design & CAD Exporters:
 * - Standard ASCII AutoCAD `.dxf` (preserving layer names, LWPOLYLINE strokes, LINE/CIRCLE/RECT shapes, MTEXT textboxes)
 * - Adobe Photoshop `.psd` (version 1, 8-bit RGB, preserving per-layer R/G/B/A uncompressed channels + composite image)
 * - Illustrator-clean layered vector `.svg` (`<g id="Layer_...">`, smooth polylines/beziers, clean shapes & text)
 */
object ProCadExporter {

  /**
   * Builds standard AutoCAD ASCII `.dxf` content with layer separation & flipped-Y CAD coordinates.
   */
  fun buildDxfString(
    pageWidthDp: Float,
    pageHeightDp: Float,
    layers: List<Pair<LayerMeta, List<TimedStroke>>>,
    objects: PageObjects,
  ): String = buildString {
    fun appendCode(code: Int, value: Any) {
      append(code).append('\n').append(value).append('\n')
    }

    fun aciColor(argb: Long): Int {
      val r = ((argb shr 16) and 0xFF).toInt()
      val g = ((argb shr 8) and 0xFF).toInt()
      val b = (argb and 0xFF).toInt()
      return when {
        r > 180 && g < 90 && b < 90 -> 1 // Red
        r > 180 && g > 180 && b < 90 -> 2 // Yellow
        g > 170 && r < 90 && b < 90 -> 3 // Green
        g > 170 && b > 170 && r < 90 -> 4 // Cyan
        b > 170 && r < 90 && g < 90 -> 5 // Blue
        r > 180 && b > 180 && g < 90 -> 6 // Magenta
        else -> 7 // White / Black
      }
    }

    fun cadY(y: Float): String = String.format(Locale.US, "%.3f", pageHeightDp - y)
    fun cadX(x: Float): String = String.format(Locale.US, "%.3f", x)
    fun safeLayer(name: String): String = name.replace(Regex("[^A-Za-z0-9_\\-]"), "_").ifBlank { "Layer" }

    appendCode(0, "SECTION"); appendCode(2, "HEADER")
    appendCode(9, "\$ACADVER"); appendCode(1, "AC1015")
    appendCode(9, "\$INSUNITS"); appendCode(70, 4) // Millimeters
    appendCode(0, "ENDSEC")

    // LAYER table
    appendCode(0, "SECTION"); appendCode(2, "TABLES")
    appendCode(0, "TABLE"); appendCode(2, "LAYER"); appendCode(70, layers.size + 1)
    layers.forEach { (meta, _) ->
      appendCode(0, "LAYER")
      appendCode(2, safeLayer(meta.name))
      appendCode(70, if (meta.isVisible) 0 else 1)
      appendCode(62, 7)
      appendCode(6, "CONTINUOUS")
    }
    appendCode(0, "LAYER"); appendCode(2, "OBJECTS"); appendCode(70, 0); appendCode(62, 7); appendCode(6, "CONTINUOUS")
    appendCode(0, "ENDTAB")
    appendCode(0, "ENDSEC")

    appendCode(0, "SECTION"); appendCode(2, "ENTITIES")

    // Ink strokes as LWPOLYLINE per layer
    layers.forEach { (meta, strokes) ->
      val layerName = safeLayer(meta.name)
      strokes.forEach { ts ->
        val pts = ShapeRecognizer.extractPoints(ts.stroke)
        if (pts.size < 2) return@forEach
        appendCode(0, "LWPOLYLINE")
        appendCode(8, layerName)
        appendCode(62, aciColor(ts.stroke.brush.colorLong))
        appendCode(90, pts.size)
        appendCode(70, 0)
        appendCode(43, String.format(Locale.US, "%.2f", ts.stroke.brush.size))
        pts.forEach { p ->
          appendCode(10, cadX(p.x))
          appendCode(20, cadY(p.y))
        }
      }
    }

    // Vector Shapes
    objects.shapes.forEach { s ->
      val color = aciColor(s.strokeColorHex)
      when (s.type) {
        ShapeType.LINE, ShapeType.ARROW, ShapeType.DOUBLE_ARROW -> {
          appendCode(0, "LINE")
          appendCode(8, "OBJECTS")
          appendCode(62, color)
          appendCode(10, cadX(s.x1)); appendCode(20, cadY(s.y1)); appendCode(30, 0.0)
          appendCode(11, cadX(s.x2)); appendCode(21, cadY(s.y2)); appendCode(31, 0.0)
        }
        ShapeType.CIRCLE -> {
          val cx = (s.x1 + s.x2) / 2f
          val cy = (s.y1 + s.y2) / 2f
          val r = kotlin.math.abs(s.x2 - s.x1) / 2f
          appendCode(0, "CIRCLE")
          appendCode(8, "OBJECTS")
          appendCode(62, color)
          appendCode(10, cadX(cx)); appendCode(20, cadY(cy)); appendCode(30, 0.0)
          appendCode(40, String.format(Locale.US, "%.3f", max(1f, r)))
        }
        else -> {
          val l = min(s.x1, s.x2); val r = max(s.x1, s.x2)
          val t = min(s.y1, s.y2); val b = max(s.y1, s.y2)
          appendCode(0, "LWPOLYLINE"); appendCode(8, "OBJECTS"); appendCode(62, color)
          appendCode(90, 4); appendCode(70, 1)
          appendCode(10, cadX(l)); appendCode(20, cadY(t))
          appendCode(10, cadX(r)); appendCode(20, cadY(t))
          appendCode(10, cadX(r)); appendCode(20, cadY(b))
          appendCode(10, cadX(l)); appendCode(20, cadY(b))
        }
      }
    }

    // TextBoxes as MTEXT
    objects.textBoxes.forEach { tb ->
      appendCode(0, "MTEXT")
      appendCode(8, "OBJECTS")
      appendCode(62, aciColor(tb.textColorHex))
      appendCode(10, cadX(tb.x)); appendCode(20, cadY(tb.y)); appendCode(30, 0.0)
      appendCode(40, String.format(Locale.US, "%.2f", tb.fontSizeSp))
      appendCode(41, String.format(Locale.US, "%.2f", tb.widthDp))
      appendCode(1, tb.text.replace("\n", "\\P"))
    }

    appendCode(0, "ENDSEC")
    appendCode(0, "EOF")
  }

  /**
   * Builds a clean, Illustrator-ready grouped SVG preserving `<g id="...">` layers, smooth paths, and vector objects.
   */
  fun buildCleanVectorSvg(
    pageWidthDp: Float,
    pageHeightDp: Float,
    layers: List<Pair<LayerMeta, List<TimedStroke>>>,
    objects: PageObjects,
  ): String = buildString {
    val w = pageWidthDp.toInt().coerceAtLeast(1)
    val h = pageHeightDp.toInt().coerceAtLeast(1)
    appendLine("""<?xml version="1.0" encoding="UTF-8"?>""")
    appendLine("""<svg xmlns="http://www.w3.org/2000/svg" width="$w" height="$h" viewBox="0 0 $w $h">""")
    layers.forEachIndexed { idx, (meta, strokes) ->
      val safeId = "layer_${idx + 1}_${meta.name.replace(Regex("[^A-Za-z0-9_\\-]"), "_")}"
      val vis = if (meta.isVisible) "" else """ display="none""""
      val op = String.format(Locale.US, "%.2f", meta.opacity.coerceIn(0f, 1f))
      appendLine("""  <g id="$safeId" opacity="$op"$vis>""")
      strokes.forEach { ts ->
        val pts = ShapeRecognizer.extractPoints(ts.stroke)
        if (pts.isEmpty()) return@forEach
        val d = buildString {
          append(String.format(Locale.US, "M %.2f %.2f", pts[0].x, pts[0].y))
          for (i in 1 until pts.size) {
            append(String.format(Locale.US, " L %.2f %.2f", pts[i].x, pts[i].y))
          }
        }
        val hex = String.format(Locale.US, "#%06X", ts.stroke.brush.colorLong.toInt() and 0xFFFFFF)
        val sw = String.format(Locale.US, "%.2f", ts.stroke.brush.size.coerceAtLeast(0.1f))
        val dash = when (ts.effectiveToolType) {
          PenToolType.DASHED_PEN -> """ stroke-dasharray="${sw} ${ts.stroke.brush.size * 2f}""""
          PenToolType.DOTTED_PEN -> """ stroke-dasharray="0.5 ${ts.stroke.brush.size * 2.2f}""""
          else -> ""
        }
        appendLine("""    <path d="$d" fill="none" stroke="$hex" stroke-width="$sw" stroke-linecap="round" stroke-linejoin="round"$dash/>""")
      }
      appendLine("  </g>")
    }

    appendLine("""  <g id="vector_objects">""")
    objects.shapes.forEach { s ->
      val hex = String.format(Locale.US, "#%06X", s.strokeColorHex.toInt() and 0xFFFFFF)
      val sw = String.format(Locale.US, "%.2f", s.strokeWidthDp)
      val l = min(s.x1, s.x2); val t = min(s.y1, s.y2)
      val rw = kotlin.math.abs(s.x2 - s.x1); val rh = kotlin.math.abs(s.y2 - s.y1)
      when (s.type) {
        ShapeType.LINE, ShapeType.ARROW, ShapeType.DOUBLE_ARROW ->
          appendLine("""    <line x1="${fmt(s.x1)}" y1="${fmt(s.y1)}" x2="${fmt(s.x2)}" y2="${fmt(s.y2)}" stroke="$hex" stroke-width="$sw" stroke-linecap="round"/>""")
        ShapeType.CIRCLE, ShapeType.ELLIPSE ->
          appendLine("""    <ellipse cx="${fmt(l + rw / 2f)}" cy="${fmt(t + rh / 2f)}" rx="${fmt(rw / 2f)}" ry="${fmt(rh / 2f)}" fill="none" stroke="$hex" stroke-width="$sw"/>""")
        else ->
          appendLine("""    <rect x="${fmt(l)}" y="${fmt(t)}" width="${fmt(rw)}" height="${fmt(rh)}" fill="none" stroke="$hex" stroke-width="$sw"/>""")
      }
    }
    objects.textBoxes.forEach { tb ->
      val hex = String.format(Locale.US, "#%06X", tb.textColorHex.toInt() and 0xFFFFFF)
      val esc = tb.text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
      appendLine("""    <text x="${fmt(tb.x)}" y="${fmt(tb.y + tb.fontSizeSp)}" fill="$hex" font-size="${fmt(tb.fontSizeSp)}" font-family="sans-serif">$esc</text>""")
    }
    appendLine("  </g>")
    appendLine("</svg>")
  }

  /**
   * Builds a binary Adobe Photoshop `.psd` file (`8BPS` version 1, RGBA 8-bit, Uncompressed raw channels)
   * with separate layers for background/paper and each MyNote ink layer.
   */
  fun writeLayeredPsd(
    outputStream: OutputStream,
    widthPx: Int,
    heightPx: Int,
    namedLayerBitmaps: List<Pair<String, Bitmap>>,
    mergedComposite: Bitmap,
  ) {
    val w = widthPx.coerceIn(16, 4096)
    val h = heightPx.coerceIn(16, 4096)
    val dos = DataOutputStream(outputStream)

    // 1. File Header (26 bytes)
    dos.writeBytes("8BPS")
    dos.writeShort(1) // Version
    dos.write(ByteArray(6)) // Reserved 0
    dos.writeShort(4) // Channels: R, G, B, A
    dos.writeInt(h)
    dos.writeInt(w)
    dos.writeShort(8) // Depth 8-bit
    dos.writeShort(3) // Color Mode: RGB

    // 2. Color Mode Data Section (4 bytes len=0)
    dos.writeInt(0)

    // 3. Image Resources Section (4 bytes len=0)
    dos.writeInt(0)

    // 4. Layer and Mask Information Section
    val layerSectionBytes = ByteArrayOutputStream().use { lOut ->
      val lDos = DataOutputStream(lOut)
      val layersInfoBytes = ByteArrayOutputStream().use { infoOut ->
        val infoDos = DataOutputStream(infoOut)
        val safeLayers = namedLayerBitmaps.ifEmpty { listOf("Background" to mergedComposite) }
        infoDos.writeShort(safeLayers.size)

        val channelDatas = mutableListOf<ByteArray>()
        safeLayers.forEach { (rawName, srcBmp) ->
          val bmp = if (srcBmp.width == w && srcBmp.height == h) srcBmp else Bitmap.createScaledBitmap(srcBmp, w, h, true)
          val pxCount = w * h
          val pixels = IntArray(pxCount)
          bmp.getPixels(pixels, 0, w, 0, 0, w, h)

          val planeSize = 2 + pxCount // compression=0 (raw) + bytes
          infoDos.writeInt(0) // top
          infoDos.writeInt(0) // left
          infoDos.writeInt(h) // bottom
          infoDos.writeInt(w) // right
          infoDos.writeShort(4) // 4 channels: -1(A), 0(R), 1(G), 2(B)
          listOf(-1, 0, 1, 2).forEach { chId ->
            infoDos.writeShort(chId)
            infoDos.writeInt(planeSize)
          }
          infoDos.writeBytes("8BIMnorm")
          infoDos.writeByte(255) // opacity
          infoDos.writeByte(0) // clipping
          infoDos.writeByte(0) // flags (visible)
          infoDos.writeByte(0) // filler

          // Extra data: mask(4)=0, blendingRanges(4)=0, Pascal string name padded to multiple of 4
          val nameBytes = rawName.take(60).toByteArray(Charsets.US_ASCII)
          val pascalLen = 1 + nameBytes.size
          val paddedPascalLen = ((pascalLen + 3) / 4) * 4
          val extraLen = 4 + 4 + paddedPascalLen
          infoDos.writeInt(extraLen)
          infoDos.writeInt(0) // Layer mask data len
          infoDos.writeInt(0) // Blending ranges len
          infoDos.writeByte(nameBytes.size.coerceAtMost(255))
          infoDos.write(nameBytes)
          repeat(paddedPascalLen - pascalLen) { infoDos.writeByte(0) }

          // Channel image bytes for A, R, G, B
          val aBuf = ByteArray(pxCount)
          val rBuf = ByteArray(pxCount)
          val gBuf = ByteArray(pxCount)
          val bBuf = ByteArray(pxCount)
          for (i in 0 until pxCount) {
            val c = pixels[i]
            aBuf[i] = ((c ushr 24) and 0xFF).toByte()
            rBuf[i] = ((c ushr 16) and 0xFF).toByte()
            gBuf[i] = ((c ushr 8) and 0xFF).toByte()
            bBuf[i] = (c and 0xFF).toByte()
          }
          val chStream = ByteArrayOutputStream(planeSize * 4)
          listOf(aBuf, rBuf, gBuf, bBuf).forEach { plane ->
            chStream.write(0); chStream.write(0) // Raw compression
            chStream.write(plane)
          }
          channelDatas += chStream.toByteArray()
        }

        channelDatas.forEach { infoDos.write(it) }
        infoDos.flush()
        infoOut.toByteArray()
      }
      // Pad layer info length to even
      val paddedLen = if (layersInfoBytes.size % 2 == 0) layersInfoBytes.size else layersInfoBytes.size + 1
      lDos.writeInt(paddedLen)
      lDos.write(layersInfoBytes)
      if (paddedLen > layersInfoBytes.size) lDos.writeByte(0)
      lDos.writeInt(0) // Global layer mask info len = 0
      lDos.flush()
      lOut.toByteArray()
    }
    dos.writeInt(layerSectionBytes.size)
    dos.write(layerSectionBytes)

    // 5. Image Data Section (Composite RGBA merged preview)
    val compBmp = if (mergedComposite.width == w && mergedComposite.height == h) mergedComposite else Bitmap.createScaledBitmap(mergedComposite, w, h, true)
    val compPx = IntArray(w * h)
    compBmp.getPixels(compPx, 0, w, 0, 0, w, h)
    dos.writeShort(0) // Raw compression
    val rPlane = ByteArray(compPx.size)
    val gPlane = ByteArray(compPx.size)
    val bPlane = ByteArray(compPx.size)
    val aPlane = ByteArray(compPx.size)
    for (i in compPx.indices) {
      val c = compPx[i]
      rPlane[i] = ((c ushr 16) and 0xFF).toByte()
      gPlane[i] = ((c ushr 8) and 0xFF).toByte()
      bPlane[i] = (c and 0xFF).toByte()
      aPlane[i] = ((c ushr 24) and 0xFF).toByte()
    }
    dos.write(rPlane)
    dos.write(gPlane)
    dos.write(bPlane)
    dos.write(aPlane)
    dos.flush()
  }

  private fun fmt(v: Float): String = String.format(Locale.US, "%.2f", v)
}
