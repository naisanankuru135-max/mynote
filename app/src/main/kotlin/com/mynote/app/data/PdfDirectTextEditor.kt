package com.mynote.app.data

import com.tom_roush.pdfbox.cos.COSName

import android.content.Context
import kotlinx.coroutines.ensureActive
import kotlin.coroutines.coroutineContext
import com.tom_roush.pdfbox.contentstream.operator.Operator
import com.tom_roush.pdfbox.cos.COSBase
import com.tom_roush.pdfbox.cos.COSNumber
import com.tom_roush.pdfbox.cos.COSString
import com.tom_roush.pdfbox.pdfparser.PDFStreamParser
import com.tom_roush.pdfbox.pdfwriter.ContentStreamWriter
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDStream
import com.tom_roush.pdfbox.pdmodel.font.PDFont
import com.tom_roush.pdfbox.text.PDFTextStripper
import com.tom_roush.pdfbox.text.TextPosition
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.IdentityHashMap
import kotlin.math.abs

data class ExtractedPdfLine(
  val text: String,
  val leftPt: Float,
  val topPt: Float,
  val rightPt: Float,
  val bottomPt: Float,
  val fontSizePt: Float,
  val baseFontName: String,
  val colorRgbInt: Int,
)

data class ExtractedPdfParagraph(
  val blockId: String,
  val text: String,
  val leftPt: Float,
  val topPt: Float,
  val rightPt: Float,
  val bottomPt: Float,
  val fontSizePt: Float,
  val baseFontName: String,
  val colorRgbInt: Int,
  val lineHeightPt: Float,
  val isSingleLine: Boolean,
  val pageWidthPt: Float,
  val pageHeightPt: Float,
)

/**
 * Direct PDF Content Stream text editor built on PdfBox-Android.
 * Strips targeted `BT..ET` text commands while preserving all vector/raster backgrounds beneath,
 * and writes vector replacement text using 3-tier font resolution.
 */
object PdfDirectTextEditor {

  private data class Affine2D(
    val a: Float = 1f,
    val b: Float = 0f,
    val c: Float = 0f,
    val d: Float = 1f,
    val e: Float = 0f,
    val f: Float = 0f,
  ) {
    fun concatenate(m: Affine2D): Affine2D = Affine2D(
      a = m.a * a + m.b * c,
      b = m.a * b + m.b * d,
      c = m.c * a + m.d * c,
      d = m.c * b + m.d * d,
      e = m.e * a + m.f * c + e,
      f = m.e * b + m.f * d + f,
    )

    fun mapPoint(x: Float, y: Float): Pair<Float, Float> =
      (x * a + y * c + e) to (x * b + y * d + f)
  }

  /**
   * Computes uniform horizontal scale factor (>= [minScale]) for fitting a single-line block
   * without spilling past [boxWidthPt].
   */
  fun computeSingleLineFontScale(
    textWidthPt: Float,
    boxWidthPt: Float,
    minScale: Float = 0.82f,
  ): Float {
    if (textWidthPt <= 0f || boxWidthPt <= 0f || textWidthPt <= boxWidthPt) return 1f
    return (boxWidthPt / textWidthPt).coerceIn(minScale, 1f)
  }

  /**
   * CJK- and space-aware line wrapper keeping lines within [maxWidthPt].
   */
  fun wrapTextForWidth(
    text: String,
    maxWidthPt: Float,
    measureWidth: (String) -> Float,
  ): List<String> {
    if (text.isEmpty()) return emptyList()
    val safeWidth = maxWidthPt.coerceAtLeast(24f)
    val result = mutableListOf<String>()
    val hardLines = text.replace("\r\n", "\n").replace('\r', '\n').split('\n')

    for (rawLine in hardLines) {
      if (rawLine.isEmpty()) {
        result.add("")
        continue
      }
      var current = StringBuilder()
      for (ch in rawLine) {
        val candidate = current.toString() + ch
        if (current.isNotEmpty() && measureWidth(candidate) > safeWidth) {
          val curStr = current.toString()
          val lastSpace = curStr.lastIndexOf(' ')
          if (lastSpace > 0 && lastSpace >= curStr.length - 18) {
            result.add(curStr.substring(0, lastSpace).trimEnd())
            current = StringBuilder(curStr.substring(lastSpace + 1).trimStart() + ch)
          } else {
            result.add(curStr)
            current = StringBuilder().append(ch)
          }
        } else {
          current.append(ch)
        }
      }
      if (current.isNotEmpty()) {
        result.add(current.toString())
      }
    }
    return result
  }

  /**
   * Checks whether [editedBottomPt] overlaps any block below it within `[boxLeftPt, boxRightPt]`.
   * Lower blocks are never shifted automatically; UI marks collisions red instead.
   */
  fun detectLowerBlockCollision(
    editedBottomPt: Float,
    origBottomPt: Float,
    boxLeftPt: Float,
    boxRightPt: Float,
    editedBlockId: String,
    allBlocks: List<ExtractedPdfParagraph>,
  ): Boolean {
    return allBlocks.any { other ->
      if (other.blockId == editedBlockId) return@any false
      val horizontalOverlap = other.leftPt < boxRightPt - 2f && other.rightPt > boxLeftPt + 2f
      val isBelowOriginal = other.topPt >= origBottomPt - 4f
      val collides = editedBottomPt > other.topPt + 1.5f
      horizontalOverlap && isBelowOriginal && collides
    }
  }

  fun groupLinesIntoParagraphs(
    lines: List<ExtractedPdfLine>,
    pageWidthPt: Float,
    pageHeightPt: Float,
  ): List<ExtractedPdfParagraph> {
    if (lines.isEmpty()) return emptyList()
    val sorted = lines
      .filter { it.text.isNotBlank() }
      .sortedWith(compareBy<ExtractedPdfLine> { it.topPt }.thenBy { it.leftPt })
    if (sorted.isEmpty()) return emptyList()

    val groups = mutableListOf<MutableList<ExtractedPdfLine>>()
    for (line in sorted) {
      val prevGroup = groups.lastOrNull()
      val prev = prevGroup?.lastOrNull()
      if (prev != null && shouldMergeIntoParagraph(prev, line)) {
        prevGroup.add(line)
      } else {
        groups.add(mutableListOf(line))
      }
    }

    return groups.mapIndexed { idx, group ->
      val first = group.first()
      val leftPt = group.minOf { it.leftPt }
      val topPt = group.minOf { it.topPt }
      val rightPt = group.maxOf { it.rightPt }
      val bottomPt = group.maxOf { it.bottomPt }
      val avgFontSize = (group.sumOf { it.fontSizePt.toDouble() } / group.size).toFloat().coerceAtLeast(6f)
      val avgLineHeight = if (group.size >= 2) {
        val diffs = group.zipWithNext { a, b -> (b.topPt - a.topPt).coerceAtLeast(avgFontSize * 1.05f) }
        (diffs.average()).toFloat()
      } else {
        (bottomPt - topPt).coerceAtLeast(avgFontSize * 1.25f)
      }
      val joined = group.joinToString("\n") { it.text.trimEnd() }
      val idSeed = "${leftPt.toInt()}_${topPt.toInt()}_${joined.take(16).hashCode()}"
      ExtractedPdfParagraph(
        blockId = "p_${idx}_$idSeed",
        text = joined,
        leftPt = leftPt,
        topPt = topPt,
        rightPt = rightPt,
        bottomPt = bottomPt,
        fontSizePt = avgFontSize,
        baseFontName = first.baseFontName,
        colorRgbInt = first.colorRgbInt,
        lineHeightPt = avgLineHeight,
        isSingleLine = group.size == 1,
        pageWidthPt = pageWidthPt,
        pageHeightPt = pageHeightPt,
      )
    }
  }

  private fun shouldMergeIntoParagraph(prev: ExtractedPdfLine, next: ExtractedPdfLine): Boolean {
    val verticalGap = next.topPt - prev.bottomPt
    val maxGap = maxOf(prev.fontSizePt, next.fontSizePt) * 0.9f
    if (verticalGap < -prev.fontSizePt * 0.45f || verticalGap > maxGap) return false
    if (abs(prev.fontSizePt - next.fontSizePt) > 2.5f) return false
    val horizontalAlignDiff = abs(prev.leftPt - next.leftPt)
    val horizontalOverlap = next.leftPt <= prev.rightPt + prev.fontSizePt && next.rightPt >= prev.leftPt - prev.fontSizePt
    return horizontalOverlap && horizontalAlignDiff <= maxOf(prev.fontSizePt, next.fontSizePt) * 3.5f
  }

  /**
   * Extracts editable paragraphs from a single 0-based page of [pdfFile].
   * Returns empty list when the page contains no vector text operators (e.g. scanned image PDFs).
   */
  suspend fun extractParagraphs(
    pdfFile: File,
    pdfPageIndex: Int,
  ): List<ExtractedPdfParagraph> = withContext(Dispatchers.IO) {
    if (!pdfFile.exists() || pdfPageIndex < 0) return@withContext emptyList()
    PDDocument.load(pdfFile).use { doc ->
      if (pdfPageIndex >= doc.numberOfPages || !doc.currentAccessPermission.canExtractContent()) return@withContext emptyList()
      extractParagraphsFromDoc(doc, pdfPageIndex)
    }
  }

  internal fun extractParagraphsFromDoc(
    doc: PDDocument,
    pdfPageIndex: Int,
    checkpoint: () -> Unit = {},
  ): List<ExtractedPdfParagraph> {
    if (pdfPageIndex !in 0 until doc.numberOfPages) return emptyList()
    val page = doc.getPage(pdfPageIndex)
    val box = page.cropBox ?: page.mediaBox
    val pageW = box.width.coerceAtLeast(100f)
    val pageH = box.height.coerceAtLeast(100f)

    val colorMap = IdentityHashMap<TextPosition, Int>()
    val lines = mutableListOf<ExtractedPdfLine>()

    val stripper = object : PDFTextStripper() {
      init {
        startPage = pdfPageIndex + 1
        endPage = pdfPageIndex + 1
        sortByPosition = true
      }

      private var processed=0
      override fun processTextPosition(text: TextPosition) {
        if(processed++ % 256 == 0)checkpoint()
        val rgb = runCatching {
          val packed = graphicsState.nonStrokingColor.toRGB()
          0xFF000000.toInt() or (packed and 0x00FFFFFF)
        }.getOrDefault(0xFF000000.toInt())
        colorMap[text] = rgb
        super.processTextPosition(text)
      }

      override fun writeString(text: String?, textPositions: MutableList<TextPosition>?) {
        val str = text?.trimEnd('\r', '\n').orEmpty()
        val list = textPositions.orEmpty()
        if (str.isNotBlank() && list.isNotEmpty()) {
          val left = list.minOf { it.xDirAdj }
          val right = list.maxOf { it.xDirAdj + it.widthDirAdj }.coerceAtLeast(left + 8f)
          val fontSizePt = list.map { tp ->
            val pt = tp.fontSizeInPt
            if (pt.isFinite() && pt > 1f) pt else tp.fontSize.coerceAtLeast(8f)
          }.average().toFloat()
          val baseY = list.maxOf { it.yDirAdj }
          val maxHeight = list.maxOf { it.heightDir }.coerceAtLeast(fontSizePt * 0.8f)
          val top = (baseY - maxHeight * 1.05f).coerceAtLeast(0f)
          val bottom = (baseY + fontSizePt * 0.25f).coerceAtMost(pageH)
          val fontName = list.firstOrNull { !it.font?.name.isNullOrBlank() }?.font?.name.orEmpty()
          val color = colorMap[list.first()] ?: 0xFF000000.toInt()
          lines.add(
            ExtractedPdfLine(
              text = str,
              leftPt = left.coerceIn(0f, pageW),
              topPt = top,
              rightPt = right.coerceIn(left + 6f, pageW),
              bottomPt = bottom.coerceAtLeast(top + 6f),
              fontSizePt = fontSizePt,
              baseFontName = fontName,
              colorRgbInt = color,
            ),
          )
        }
        super.writeString(text, textPositions)
      }
    }

    stripper.getText(doc)
    return groupLinesIntoParagraphs(lines, pageW, pageH)
  }

  /**
   * Removes original `BT..ET` blocks matching any of [edits] from [page]'s content stream
   * while keeping all vector graphics and images untouched, then appends new vector text.
   */
  fun rewritePageContentStream(
    doc: PDDocument,
    page: PDPage,
    edits: List<PdfDirectEditRecord>,
    context: Context?,
    userFontDir: File?,
    overlayOnly:Boolean=false,
  ) {
    if (edits.isEmpty()) return
    val cropBox = page.cropBox ?: page.mediaBox
    val resources = page.resources
    val originalFontsByName = mutableMapOf<String, PDFont>()
    if (resources != null) {
      for (name in resources.fontNames) {
        val f = runCatching { resources.getFont(name) }.getOrNull() ?: continue
        val key = f.name.substringAfter('+', f.name).lowercase()
        originalFontsByName[key] = f
      }
    }

    val strippedEditIds = HashSet<String>()
    val fallbackMaskEditIds = HashSet<String>()
    if(edits.any{it.blockId.startsWith("field:")}) {
      page.annotations=page.annotations.filterNot{it.subtype=="Widget" && edits.any{edit->
        edit.blockId=="field:"+it.cosObject.getString(com.tom_roush.pdfbox.cos.COSName.T)
      }}
    }
    if(!overlayOnly && edits.any{!it.blockId.startsWith("field:")}){
    // Step 1: Parse tokens and strip BT..ET blocks whose draw coordinates intersect any edit bbox
    val parser = PDFStreamParser(page)
    parser.parse()
    val tokens = parser.tokens
    val keptTokens = ArrayList<Any>(tokens.size)

    val ctmStack = ArrayDeque<Affine2D>()
    var ctm = Affine2D()
    var insideBt = false
    val btBuffer = ArrayList<Any>()
    var textMatrix = Affine2D()
    var textLineMatrix = Affine2D()
    var leading = 0f
    var totalTextOpsInBt = 0
    var matchedTextOpsInBt = 0
    var hasQuoteOpsInBt = false
    val matchedOpOperandStartIndices = HashSet<Int>()
    val opMatchedEditIds = HashSet<String>()
    var opOperandStartInBt = 0

    fun topDownPoint(tm: Affine2D): Pair<Float, Float> {
      val (rawX, rawY) = tm.mapPoint(0f, 0f)
      val (pageX, pageY) = ctm.mapPoint(rawX, rawY)
      return (pageX - cropBox.lowerLeftX) to (cropBox.upperRightY - pageY)
    }

    fun findMatchingEdits(tx: Float, ty: Float): List<PdfDirectEditRecord> {
      return edits.filter { edit ->
        if(edit.blockId.startsWith("field:"))return@filter false
        val tolX = maxOf(6f, edit.fontSizePt * 0.6f)
        val tolY = maxOf(6f, edit.fontSizePt * 0.8f)
        tx >= edit.origLeftPt - tolX &&
          tx <= edit.origRightPt + tolX &&
          ty >= edit.origTopPt - tolY &&
          ty <= edit.origBottomPt + tolY
      }
    }

    val operands = ArrayList<COSBase>(8)
    for (token in tokens) {
      if (token !is Operator) {
        if (insideBt) {
          btBuffer.add(token)
        } else {
          keptTokens.add(token)
        }
        if (token is COSBase) {
          operands.add(token)
        }
        continue
      }

      val opName = token.name
      when (opName) {
        "q" -> {
          ctmStack.addLast(ctm)
          if (insideBt) {
            btBuffer.add(token)
            opOperandStartInBt = btBuffer.size
          } else {
            keptTokens.add(token)
          }
        }
        "Q" -> {
          if (ctmStack.isNotEmpty()) ctm = ctmStack.removeLast()
          if (insideBt) {
            btBuffer.add(token)
            opOperandStartInBt = btBuffer.size
          } else {
            keptTokens.add(token)
          }
        }
        "cm" -> {
          if (operands.size >= 6) {
            val m = extractMatrix(operands, operands.size - 6)
            if (m != null) ctm = ctm.concatenate(m)
          }
          if (insideBt) {
            btBuffer.add(token)
            opOperandStartInBt = btBuffer.size
          } else {
            keptTokens.add(token)
          }
        }
        "BT" -> {
          insideBt = true
          btBuffer.clear()
          btBuffer.add(token)
          textMatrix = Affine2D()
          textLineMatrix = Affine2D()
          leading = 0f
          totalTextOpsInBt = 0
          matchedTextOpsInBt = 0
          hasQuoteOpsInBt = false
          matchedOpOperandStartIndices.clear()
          opMatchedEditIds.clear()
          opOperandStartInBt = btBuffer.size
        }
        "ET" -> {
          if (insideBt) {
            btBuffer.add(token)
            when {
              matchedTextOpsInBt == 0 -> keptTokens.addAll(btBuffer)
              matchedTextOpsInBt == totalTextOpsInBt -> {
                strippedEditIds.addAll(opMatchedEditIds)
              }
              !hasQuoteOpsInBt && matchedOpOperandStartIndices.isNotEmpty() -> {
                // Selectively blank only matching Tj/TJ operators inside BT..ET while keeping
                // positioning commands intact so sibling lines in the same block remain untouched.
                var k = 0
                while (k < btBuffer.size) {
                  if (k in matchedOpOperandStartIndices) {
                    var opIdx = k
                    while (opIdx < btBuffer.size && btBuffer[opIdx] !is Operator) {
                      opIdx++
                    }
                    keptTokens.add(COSString(""))
                    keptTokens.add(Operator.getOperator("Tj"))
                    k = opIdx + 1
                  } else {
                    keptTokens.add(btBuffer[k])
                    k++
                  }
                }
                strippedEditIds.addAll(opMatchedEditIds)
              }
              else -> {
                keptTokens.addAll(btBuffer)
                fallbackMaskEditIds.addAll(opMatchedEditIds)
              }
            }
            btBuffer.clear()
            insideBt = false
          } else {
            keptTokens.add(token)
          }
        }
        else -> {
          if (insideBt) {
            val curOpStart = opOperandStartInBt
            btBuffer.add(token)
            when (opName) {
              "Tm" -> if (operands.size >= 6) {
                extractMatrix(operands, operands.size - 6)?.let { m ->
                  textMatrix = m
                  textLineMatrix = m
                }
              }
              "Td" -> if (operands.size >= 2) {
                val tx = numAt(operands, operands.size - 2)
                val ty = numAt(operands, operands.size - 1)
                textLineMatrix = textLineMatrix.concatenate(Affine2D(e = tx, f = ty))
                textMatrix = textLineMatrix
              }
              "TD" -> if (operands.size >= 2) {
                val tx = numAt(operands, operands.size - 2)
                val ty = numAt(operands, operands.size - 1)
                leading = -ty
                textLineMatrix = textLineMatrix.concatenate(Affine2D(e = tx, f = ty))
                textMatrix = textLineMatrix
              }
              "TL" -> if (operands.isNotEmpty()) {
                leading = numAt(operands, operands.size - 1)
              }
              "T*" -> {
                textLineMatrix = textLineMatrix.concatenate(Affine2D(e = 0f, f = -leading))
                textMatrix = textLineMatrix
              }
              "'", "\"" -> {
                hasQuoteOpsInBt = true
                totalTextOpsInBt++
                textLineMatrix = textLineMatrix.concatenate(Affine2D(e = 0f, f = -leading))
                textMatrix = textLineMatrix
                val (px, py) = topDownPoint(textMatrix)
                val hits = findMatchingEdits(px, py)
                if (hits.isNotEmpty()) {
                  matchedTextOpsInBt++
                  hits.forEach { opMatchedEditIds.add(it.id) }
                }
              }
              "Tj", "TJ" -> {
                totalTextOpsInBt++
                val (px, py) = topDownPoint(textMatrix)
                val hits = findMatchingEdits(px, py)
                if (hits.isNotEmpty()) {
                  matchedTextOpsInBt++
                  matchedOpOperandStartIndices.add(curOpStart)
                  hits.forEach { opMatchedEditIds.add(it.id) }
                }
              }
            }
            opOperandStartInBt = btBuffer.size
          } else {
            keptTokens.add(token)
          }
        }
      }
      operands.clear()
    }
    if (insideBt && matchedTextOpsInBt == 0) {
      keptTokens.addAll(btBuffer)
    }

    val newStream = PDStream(doc)
    newStream.createOutputStream().use { out ->
      val writer = ContentStreamWriter(out)
      writer.writeTokens(keptTokens)
    }
    page.setContents(newStream)
    }

    // Step 2: Append replacement vector text blocks cleanly using 3-tier font resolution,
    // drawing a white background mask when falling back for complex BT..ET / XObject blocks.
    val fontCache = mutableMapOf<String, PDFont>()
    PDPageContentStream(doc, page, PDPageContentStream.AppendMode.APPEND, true, true).use { cs ->
      for (raw in edits) {
        val edit=raw.toPoints(cropBox)
        val text = edit.newText.replace("\r\n","\n").replace('\r','\n').replace("\t","    ").trimEnd()
        val needsMask = (edit.id in fallbackMaskEditIds) || (edit.id !in strippedEditIds)
        if (needsMask) {
          val maskW = (edit.origRightPt - edit.origLeftPt).coerceAtLeast(8f)
          val maskH = (edit.origBottomPt - edit.origTopPt).coerceAtLeast(8f)
          val maskY = cropBox.upperRightY - edit.origBottomPt
          cs.setNonStrokingColor(1f, 1f, 1f)
          cs.addRect(cropBox.lowerLeftX + edit.origLeftPt - 1f, maskY - 1f, maskW + 2f, maskH + 2f)
          cs.fill()
        }
        if (text.isEmpty()) continue
        val origKey = edit.baseFontName.substringAfter('+', edit.baseFontName).lowercase()
        val resolvedFont = PdfFontResolver.resolveFont(
          doc = doc,
          originalFont = if(overlayOnly)null else originalFontsByName[origKey],
          baseFontName = edit.baseFontName,
          text = text,
          context = context,
          userFontDir = userFontDir,
          cacheMap = fontCache,
        ) ?: if(context==null) com.tom_roush.pdfbox.pdmodel.font.PDType1Font.HELVETICA else error("文字を表示できるフォントがありません")
        require(PdfFontResolver.canEncodeAll(resolvedFont,text)){"未対応の文字が含まれます"}

        val r = ((edit.colorRgbInt shr 16) and 0xFF) / 255f
        val g = ((edit.colorRgbInt shr 8) and 0xFF) / 255f
        val b = (edit.colorRgbInt and 0xFF) / 255f
        cs.setNonStrokingColor(r, g, b)

        val rawSize = edit.fontSizePt.coerceAtLeast(6f)
        val maxW = edit.boxWidthPt.coerceAtLeast(24f)

        val linesToDraw: List<String>
        val effectiveFontSize: Float
        if (edit.isSingleLine && '\n' !in text) {
          val unscaledW = measureTextPt(resolvedFont, text, rawSize)
          val scale = computeSingleLineFontScale(unscaledW, maxW, minScale = 0.82f)
          effectiveFontSize = rawSize * scale
          linesToDraw = if (measureTextPt(resolvedFont, text, effectiveFontSize) > maxW * 1.02f) {
            wrapTextForWidth(text, maxW) { s -> measureTextPt(resolvedFont, s, effectiveFontSize) }
          } else {
            listOf(text)
          }
        } else {
          effectiveFontSize = rawSize
          linesToDraw = wrapTextForWidth(text, maxW) { s -> measureTextPt(resolvedFont, s, effectiveFontSize) }
        }

        val lineHeight = edit.lineHeightPt.coerceAtLeast(effectiveFontSize * 1.22f)
        val startX = cropBox.lowerLeftX + edit.boxLeftPt
        var cursorY = cropBox.upperRightY - edit.boxTopPt - effectiveFontSize * 0.85f

        for (line in linesToDraw) {
          require(cursorY >= cropBox.lowerLeftY){"文字がページを超えています"}
          if (line.isNotEmpty()) {
            cs.beginText()
            cs.setFont(resolvedFont, effectiveFontSize)
            cs.newLineAtOffset(startX, cursorY)
            cs.showText(line)
            cs.endText()
          }
          cursorY -= lineHeight
        }
      }
    }
  }

  private fun measureTextPt(font: PDFont, text: String, fontSizePt: Float): Float {
    if (text.isEmpty()) return 0f
    return runCatching { (font.getStringWidth(text) / 1000f) * fontSizePt }
      .getOrElse { text.length * fontSizePt * 0.6f }
  }

  private fun extractMatrix(operands: List<COSBase>, offset: Int): Affine2D? {
    if (offset < 0 || offset + 5 >= operands.size) return null
    return Affine2D(
      a = numAt(operands, offset),
      b = numAt(operands, offset + 1),
      c = numAt(operands, offset + 2),
      d = numAt(operands, offset + 3),
      e = numAt(operands, offset + 4),
      f = numAt(operands, offset + 5),
    )
  }

  private fun numAt(operands: List<COSBase>, index: Int): Float =
    (operands.getOrNull(index) as? COSNumber)?.floatValue() ?: 0f

  /**
   * Rebuilds a standalone 1-page preview PDF containing only [pdfPageIndex] rewritten with [edits],
   * storing it atomically at [targetPreviewFile] and enforcing [PdfEditPreviewCache] bounds.
   */
  suspend fun buildSinglePagePreviewPdf(
    sourcePdf: File,
    pdfPageIndex: Int,
    edits: List<PdfDirectEditRecord>,
    targetPreviewFile: File,
    context: Context,
    userFontDir: File,
  ): Boolean = withContext(Dispatchers.IO) {
    if (!sourcePdf.exists() || pdfPageIndex < 0 || sourcePdf.canonicalFile==targetPreviewFile.canonicalFile) return@withContext false
    if (edits.isEmpty()) {
      if (targetPreviewFile.exists()) targetPreviewFile.delete()
      return@withContext true
    }
    val dir=targetPreviewFile.parentFile?:return@withContext false
    dir.mkdirs()

    for(fallback in listOf(false,true)){
      coroutineContext.ensureActive()
      var temp:File?=null
      try {
        val candidate=File.createTempFile("revision_",".part",dir)
        temp=candidate
        val originalNames=mutableSetOf<COSName>()
        PDDocument.load(sourcePdf).use { src ->
          if(pdfPageIndex>=src.numberOfPages || !src.currentAccessPermission.canModify())return@withContext false
          PDDocument().use { doc ->
            val leaf=doc.copyLeaf(src.getPage(pdfPageIndex))
            leaf.resources?.fontNames?.forEach{originalNames.add(it)}
            rewritePageContentStream(doc,leaf,edits,context,userFontDir,overlayOnly=fallback)
            doc.save(candidate)
          }
        }
        coroutineContext.ensureActive()
        PDDocument.load(candidate).use { check(it.numberOfPages==1 && it.getPage(0).hasContents()) }
        repairSubsetUnicode(candidate,originalNames,edits.joinToString(""){it.newText})
        java.nio.file.Files.move(candidate.toPath(),targetPreviewFile.toPath(),
          java.nio.file.StandardCopyOption.ATOMIC_MOVE,java.nio.file.StandardCopyOption.REPLACE_EXISTING)
        PdfEditPreviewCache.enforceLimits(PdfEditPreviewCache.cacheRoot(context),protectedFile=targetPreviewFile)
        return@withContext targetPreviewFile.length()>0
      }catch(c:kotlinx.coroutines.CancellationException){throw c}
      catch(e:Exception){android.util.Log.w("PdfPreview","Cannot prepare page $pdfPageIndex, overlay=$fallback",e)}
      catch(_:OutOfMemoryError){return@withContext false}
      finally{temp?.delete()}
    }
    false
  }

  /**
   * Produces modified single-page PDF bytes so [PdfHelper.exportNotebookToPdf] can write
   * full-fidelity searchable PDFs containing rewritten vector text and handwritten annotations.
   */
  fun renderEditedSinglePagePdfBytes(
    sourcePdf: File,
    pdfPageIndex: Int,
    edits: List<PdfDirectEditRecord>,
    context: Context?,
    userFontDir: File?,
  ): ByteArray? {
    if (!sourcePdf.exists() || pdfPageIndex < 0) return null
    return runCatching {
      PDDocument.load(sourcePdf).use { srcDoc ->
        if (pdfPageIndex >= srcDoc.numberOfPages) return@runCatching null
        PDDocument().use { singleDoc ->
          val imported = singleDoc.copyLeaf(srcDoc.getPage(pdfPageIndex))
          rewritePageContentStream(
            doc = singleDoc,
            page = imported,
            edits = edits,
            context = context,
            userFontDir = userFontDir,
          )
          ByteArrayOutputStream().use { out ->
            singleDoc.save(out)
            out.toByteArray()
          }
        }
      }
    }.getOrNull()
  }
}
