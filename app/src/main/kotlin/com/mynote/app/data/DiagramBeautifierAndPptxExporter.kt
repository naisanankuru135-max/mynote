package com.mynote.app.data

import androidx.compose.ui.geometry.Offset
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.round

/**
 * G-19: Hand-Drawn Flowchart/Diagram Beautifier & PowerPoint Editable Vector Shape (.pptx) Exporter.
 */
object DiagramBeautifierAndPptxExporter {

  data class BeautifiedDiagramResult(
    val nodes: List<ShapeItem>,
    val connectors: List<ShapeItem>,
    val labels: List<TextBoxItem>,
  )

  /**
   * Converts loose strokes and shapes on the page into grid-snapped, aligned nodes + routed connectors.
   */
  fun beautifyDiagramFromShapesAndStrokes(
    existingShapes: List<ShapeItem>,
    strokes: List<TimedStroke>,
    defaultColorHex: Long = 0xFF1E293BL,
  ): BeautifiedDiagramResult {
    val rawShapes = existingShapes.toMutableList()
    val orphanLabels = mutableListOf<TextBoxItem>()

    strokes.forEach { ts ->
      val pts = ShapeRecognizer.extractPoints(ts.stroke)
      if (pts.size < 2) return@forEach
      val recognized = ShapeRecognizer.recognizePoints(pts, ts.stroke.brush.colorLong, ts.stroke.brush.size.coerceIn(2f, 8f))
      if (recognized != null) {
        rawShapes += recognized
      }
    }

    // Separate nodes vs line/arrow connectors
    val rawNodes = rawShapes.filter {
      it.type != ShapeType.LINE && it.type != ShapeType.ARROW && it.type != ShapeType.DOUBLE_ARROW
    }
    val rawEdges = rawShapes.filter {
      it.type == ShapeType.LINE || it.type == ShapeType.ARROW || it.type == ShapeType.DOUBLE_ARROW
    }

    // Snap nodes to 20dp grid and normalize near-similar sizes
    fun snap20(v: Float): Float = (round(v / 20f) * 20f)
    val cleanNodes = rawNodes.map { node ->
      val l = snap20(min(node.x1, node.x2))
      val t = snap20(min(node.y1, node.y2))
      val w = snap20(max(80f, abs(node.x2 - node.x1)))
      val h = snap20(max(48f, abs(node.y2 - node.y1)))
      node.copy(
        x1 = l,
        y1 = t,
        x2 = l + w,
        y2 = t + h,
        strokeColorHex = if (node.strokeColorHex == 0L) defaultColorHex else node.strokeColorHex,
        fillAlpha = if (node.fillAlpha <= 0f) 0.14f else node.fillAlpha,
      )
    }

    fun nearestNodeId(pt: Offset): String? =
      cleanNodes.map { node ->
        val cx = (node.x1 + node.x2) * 0.5f
        val cy = (node.y1 + node.y2) * 0.5f
        val padHit = pt.x in (node.x1 - 48f)..(node.x2 + 48f) && pt.y in (node.y1 - 48f)..(node.y2 + 48f)
        Triple(node.id, padHit, hypot(pt.x - cx, pt.y - cy))
      }.filter { it.second }.minByOrNull { it.third }?.first

    val cleanEdges = rawEdges.map { edge ->
      val fromId = edge.fromShapeId ?: nearestNodeId(Offset(edge.x1, edge.y1))
      val toId = edge.toShapeId ?: nearestNodeId(Offset(edge.x2, edge.y2))
      edge.copy(
        type = if (edge.type == ShapeType.LINE) ShapeType.ARROW else edge.type,
        fromShapeId = fromId,
        toShapeId = if (toId == fromId) null else toId,
        isConnector = fromId != null || toId != null,
      )
    }

    val syncedAll = StrokeTransform.syncConnectorEndpoints(cleanNodes + cleanEdges)
    return BeautifiedDiagramResult(
      nodes = syncedAll.filter { !it.isConnector && it.type != ShapeType.ARROW && it.type != ShapeType.LINE && it.type != ShapeType.DOUBLE_ARROW },
      connectors = syncedAll.filter { it.isConnector || it.type == ShapeType.ARROW || it.type == ShapeType.LINE || it.type == ShapeType.DOUBLE_ARROW },
      labels = orphanLabels,
    )
  }

  private fun escXml(s: String): String = s
    .replace("&", "&amp;")
    .replace("<", "&lt;")
    .replace(">", "&gt;")
    .replace("\"", "&quot;")
    .replace("'", "&apos;")

  private fun hexRgb(argb: Long): String = String.format("%06X", argb.toInt() and 0xFFFFFF)

  /**
   * Builds a PowerPoint `ppt/slides/slide1.xml` with native editable `<p:sp>` AutoShapes & `<p:cxnSp>` connectors!
   */
  fun buildEditableSlideXml(
    shapes: List<ShapeItem>,
    textBoxes: List<TextBoxItem>,
    pageWidthDp: Float,
    pageHeightDp: Float,
  ): String {
    val slideW = 12192000L // 16:9 standard EMU width
    val slideH = 6858000L
    val scaleX = slideW.toDouble() / pageWidthDp.coerceAtLeast(100f)
    val scaleY = slideH.toDouble() / pageHeightDp.coerceAtLeast(100f)
    fun ex(x: Float): Long = (x.coerceAtLeast(0f) * scaleX).toLong()
    fun ey(y: Float): Long = (y.coerceAtLeast(0f) * scaleY).toLong()

    var spId = 2
    return buildString {
      append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
      append("""<p:sld xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships" xmlns:p="http://schemas.openxmlformats.org/presentationml/2006/main">""")
      append("""<p:cSld><p:spTree><p:nvGrpSpPr><p:cNvPr id="1" name=""/><p:cNvGrpSpPr/><p:nvPr/></p:nvGrpSpPr><p:grpSpPr/>""")

      shapes.forEach { sh ->
        val id = spId++
        val l = min(sh.x1, sh.x2)
        val t = min(sh.y1, sh.y2)
        val w = abs(sh.x2 - sh.x1).coerceAtLeast(12f)
        val h = abs(sh.y2 - sh.y1).coerceAtLeast(12f)
        val strokeRgb = hexRgb(sh.strokeColorHex)
        val fillRgb = hexRgb(sh.fillColorHex)
        val lineW = (sh.strokeWidthDp * 12700f).toLong().coerceIn(12700L, 95250L)

        if (sh.type == ShapeType.LINE || sh.type == ShapeType.ARROW || sh.type == ShapeType.DOUBLE_ARROW) {
          val xOff = ex(min(sh.x1, sh.x2))
          val yOff = ey(min(sh.y1, sh.y2))
          val cx = ex(abs(sh.x2 - sh.x1).coerceAtLeast(4f))
          val cy = ey(abs(sh.y2 - sh.y1).coerceAtLeast(4f))
          val flipH = if (sh.x2 < sh.x1) """ flipH="1"""" else ""
          val flipV = if (sh.y2 < sh.y1) """ flipV="1"""" else ""
          append("""<p:cxnSp><p:nvCxnSpPr><p:cNvPr id="$id" name="Connector$id"/><p:cNvCxnSpPr/><p:nvPr/></p:nvCxnSpPr>""")
          append("""<p:spPr><a:xfrm$flipH$flipV><a:off x="$xOff" y="$yOff"/><a:ext cx="$cx" cy="$cy"/></a:xfrm><a:prstGeom prst="line"><a:avLst/></a:prstGeom>""")
          append("""<a:ln w="$lineW"><a:solidFill><a:srgbClr val="$strokeRgb"/></a:solidFill>""")
          if (sh.type == ShapeType.DOUBLE_ARROW) append("""<a:headEnd type="triangle"/>""")
          if (sh.type == ShapeType.ARROW || sh.type == ShapeType.DOUBLE_ARROW) append("""<a:tailEnd type="triangle"/>""")
          append("""</a:ln></p:spPr></p:cxnSp>""")
        } else {
          val prst = when (sh.type) {
            ShapeType.ROUNDED_RECT -> "roundRect"
            ShapeType.CIRCLE, ShapeType.ELLIPSE, ShapeType.SPHERE_3D -> "ellipse"
            ShapeType.DIAMOND -> "diamond"
            ShapeType.TRIANGLE -> "triangle"
            ShapeType.RIGHT_TRIANGLE -> "rtTriangle"
            ShapeType.PARALLELOGRAM -> "parallelogram"
            ShapeType.TRAPEZOID -> "trapezoid"
            ShapeType.PENTAGON -> "pentagon"
            ShapeType.HEXAGON -> "hexagon"
            ShapeType.STAR -> "star5"
            ShapeType.HEART -> "heart"
            ShapeType.CLOUD -> "cloud"
            ShapeType.CALLOUT -> "wedgeRoundRectCallout"
            else -> "rect"
          }
          append("""<p:sp><p:nvSpPr><p:cNvPr id="$id" name="Node$id"/><p:cNvSpPr/><p:nvPr/></p:nvSpPr>""")
          append("""<p:spPr><a:xfrm><a:off x="${ex(l)}" y="${ey(t)}"/><a:ext cx="${ex(w)}" cy="${ey(h)}"/></a:xfrm><a:prstGeom prst="$prst"><a:avLst/></a:prstGeom>""")
          if (sh.fillAlpha > 0.01f) {
            append("""<a:solidFill><a:srgbClr val="$fillRgb"><a:alpha val="${(sh.fillAlpha * 100000).toInt().coerceIn(5000, 100000)}"/></a:srgbClr></a:solidFill>""")
          } else {
            append("<a:noFill/>")
          }
          append("""<a:ln w="$lineW"><a:solidFill><a:srgbClr val="$strokeRgb"/></a:solidFill></a:ln></p:spPr>""")
          append("""<p:txBody><a:bodyPr anchor="ctr"/><a:lstStyle/><a:p><a:pPr algn="ctr"/><a:r><a:rPr lang="ja-JP" sz="1400"/><a:t>${escXml(sh.labelText)}</a:t></a:r></a:p></p:txBody></p:sp>""")
        }
      }

      textBoxes.forEach { tb ->
        val id = spId++
        append("""<p:sp><p:nvSpPr><p:cNvPr id="$id" name="Label$id"/><p:cNvSpPr txBox="1"/><p:nvPr/></p:nvSpPr>""")
        append("""<p:spPr><a:xfrm><a:off x="${ex(tb.x)}" y="${ey(tb.y)}"/><a:ext cx="${ex(tb.widthDp)}" cy="${ey(64f)}"/></a:xfrm><a:prstGeom prst="rect"><a:avLst/></a:prstGeom><a:noFill/></p:spPr>""")
        append("""<p:txBody><a:bodyPr/><a:lstStyle/><a:p><a:r><a:rPr lang="ja-JP" sz="${(tb.fontSizeSp * 100).toInt()}"/><a:t>${escXml(tb.text)}</a:t></a:r></a:p></p:txBody></p:sp>""")
      }

      append("""</p:spTree></p:cSld></p:sld>""")
    }
  }

  /**
   * Writes a complete valid `.pptx` containing native editable PowerPoint shapes (no raster flattening).
   */
  suspend fun exportEditableDiagramPptx(
    title: String,
    shapes: List<ShapeItem>,
    textBoxes: List<TextBoxItem>,
    pageWidthDp: Float,
    pageHeightDp: Float,
    outputStream: OutputStream,
  ) = withContext(Dispatchers.IO) {
    ZipOutputStream(outputStream).use { zos ->
      fun writeEntry(name: String, text: String) {
        zos.putNextEntry(ZipEntry(name))
        zos.write(text.toByteArray(Charsets.UTF_8))
        zos.closeEntry()
      }

      writeEntry(
        "[Content_Types].xml",
        """<?xml version="1.0" encoding="UTF-8" standalone="yes"?><Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types"><Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/><Default Extension="xml" ContentType="application/xml"/>$THEME_TYPE<Override PartName="/ppt/presentation.xml" ContentType="application/vnd.openxmlformats-officedocument.presentationml.presentation.main+xml"/><Override PartName="/ppt/slideLayouts/slideLayout1.xml" ContentType="application/vnd.openxmlformats-officedocument.presentationml.slideLayout+xml"/><Override PartName="/ppt/slideMasters/slideMaster1.xml" ContentType="application/vnd.openxmlformats-officedocument.presentationml.slideMaster+xml"/><Override PartName="/ppt/slides/slide1.xml" ContentType="application/vnd.openxmlformats-officedocument.presentationml.slide+xml"/></Types>""",
      )
      writeEntry(
        "_rels/.rels",
        """<?xml version="1.0" encoding="UTF-8" standalone="yes"?><Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships"><Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="ppt/presentation.xml"/></Relationships>""",
      )
      writeEntry(
        "ppt/_rels/presentation.xml.rels",
        """<?xml version="1.0" encoding="UTF-8" standalone="yes"?><Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships"><Relationship Id="rIdMaster1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/slideMaster" Target="slideMasters/slideMaster1.xml"/><Relationship Id="rSlide1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/slide" Target="slides/slide1.xml"/></Relationships>""",
      )
      writeEntry(
        "ppt/presentation.xml",
        """<?xml version="1.0" encoding="UTF-8" standalone="yes"?><p:presentation xmlns:p="http://schemas.openxmlformats.org/presentationml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships"><p:sldMasterIdLst><p:sldMasterId id="2147483648" r:id="rIdMaster1"/></p:sldMasterIdLst><p:sldIdLst><p:sldId id="256" r:id="rSlide1"/></p:sldIdLst><p:sldSz cx="12192000" cy="6858000" type="screen16x9"/><p:notesSz cx="6858000" cy="9144000"/></p:presentation>""",
      )
      writeEntry("ppt/theme/theme1.xml",SLIDE_THEME)
      writeEntry(
        "ppt/slideMasters/slideMaster1.xml",
        """<?xml version="1.0" encoding="UTF-8" standalone="yes"?><p:sldMaster xmlns:p="http://schemas.openxmlformats.org/presentationml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships"><p:cSld><p:spTree><p:nvGrpSpPr><p:cNvPr id="1" name="${escXml(title)}"/><p:cNvGrpSpPr/><p:nvPr/></p:nvGrpSpPr><p:grpSpPr/></p:spTree></p:cSld>${SLIDE_COLORS}<p:sldLayoutIdLst><p:sldLayoutId id="2147483649" r:id="rIdLayout1"/></p:sldLayoutIdLst></p:sldMaster>""",
      )
      writeEntry(
        "ppt/slideMasters/_rels/slideMaster1.xml.rels",
        """<?xml version="1.0" encoding="UTF-8" standalone="yes"?><Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships"><Relationship Id="rIdLayout1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/slideLayout" Target="../slideLayouts/slideLayout1.xml"/>$THEME_LINK</Relationships>""",
      )
      writeEntry(
        "ppt/slideLayouts/slideLayout1.xml",
        """<?xml version="1.0" encoding="UTF-8" standalone="yes"?><p:sldLayout xmlns:p="http://schemas.openxmlformats.org/presentationml/2006/main" type="blank"><p:cSld><p:spTree><p:nvGrpSpPr><p:cNvPr id="1" name=""/><p:cNvGrpSpPr/><p:nvPr/></p:nvGrpSpPr><p:grpSpPr/></p:spTree></p:cSld></p:sldLayout>""",
      )
      writeEntry(
        "ppt/slideLayouts/_rels/slideLayout1.xml.rels",
        """<?xml version="1.0" encoding="UTF-8" standalone="yes"?><Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships"><Relationship Id="rIdMaster1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/slideMaster" Target="../slideMasters/slideMaster1.xml"/></Relationships>""",
      )
      writeEntry(
        "ppt/slides/_rels/slide1.xml.rels",
        """<?xml version="1.0" encoding="UTF-8" standalone="yes"?><Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships"><Relationship Id="rIdLayout1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/slideLayout" Target="../slideLayouts/slideLayout1.xml"/></Relationships>""",
      )
      writeEntry("ppt/slides/slide1.xml", buildEditableSlideXml(shapes, textBoxes, pageWidthDp, pageHeightDp))
    }
  }
}
