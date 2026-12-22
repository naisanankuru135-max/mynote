package com.mynote.app.data

import android.graphics.RectF
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDCheckBox
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDComboBox
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDRadioButton
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDTextField
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

/**
 * C-30: PDF AcroForm interactive form reader/writer (PDTextField, PDCheckBox, PDRadioButton, PDComboBox)
 * and transparent Vector Signature SVG builder for 1-tap handwritten e-signature stamping.
 */
enum class PdfFormFieldKind {
  TEXT,
  CHECKBOX,
  CHOICE,
}

data class PdfFormFieldEntry(
  val fullyQualifiedName: String,
  val label: String,
  val kind: PdfFormFieldKind,
  val currentValue: String,
  val isChecked: Boolean = false,
  val options: List<String> = emptyList(),
  val rectDp: RectF? = null,
)

object PdfFormAndSignatureHelper {

  suspend fun extractPageFormFields(
    pdfFile: File,
    pdfPageIndex: Int,
    pageWidthDp: Float,
    pageHeightDp: Float,
  ): List<PdfFormFieldEntry> = withContext(Dispatchers.IO) {
    if (!pdfFile.exists() || pdfPageIndex < 0) return@withContext emptyList()
    runCatching {
      PDDocument.load(pdfFile).use { doc ->
        val acro = doc.documentCatalog.acroForm ?: return@use emptyList()
        if (pdfPageIndex >= doc.numberOfPages) return@use emptyList()
        val targetPage = doc.getPage(pdfPageIndex)
        val media = targetPage.cropBox
        val ptW = media.width.coerceAtLeast(1f)
        val ptH = media.height.coerceAtLeast(1f)
        val sx = pageWidthDp / ptW
        val sy = pageHeightDp / ptH

        val out = mutableListOf<PdfFormFieldEntry>()
        acro.fieldTree.forEach { field ->
          val widgetOnPage = field.widgets.firstOrNull { w -> w.page?.cosObject === targetPage.cosObject || targetPage.annotations.any { it.cosObject === w.cosObject } }
            ?: if (doc.numberOfPages == 1 && field.widgets.firstOrNull()?.page == null) field.widgets.firstOrNull() else null
          if (widgetOnPage == null) return@forEach

          val rect = widgetOnPage.rectangle?.let { r ->
            val left = (r.lowerLeftX - media.lowerLeftX) * sx
            val right = (r.upperRightX - media.lowerLeftX) * sx
            val top = (ptH - (r.upperRightY - media.lowerLeftY)) * sy
            val bottom = (ptH - (r.lowerLeftY - media.lowerLeftY)) * sy
            RectF(left, top, right, bottom)
          }

          val fqName = field.fullyQualifiedName ?: return@forEach
          val label = field.alternateFieldName?.takeIf { it.isNotBlank() } ?: fqName
          when (field) {
            is PDCheckBox -> out += PdfFormFieldEntry(
              fullyQualifiedName = fqName,
              label = label,
              kind = PdfFormFieldKind.CHECKBOX,
              currentValue = if (field.isChecked) "true" else "false",
              isChecked = field.isChecked,
              rectDp = rect,
            )
            is PDRadioButton -> out += PdfFormFieldEntry(
              fullyQualifiedName = fqName,
              label = label,
              kind = PdfFormFieldKind.CHOICE,
              currentValue = field.valueAsString.orEmpty(),
              options = field.onValues?.toList().orEmpty(),
              rectDp = rect,
            )
            is PDComboBox -> out += PdfFormFieldEntry(
              fullyQualifiedName = fqName,
              label = label,
              kind = PdfFormFieldKind.CHOICE,
              currentValue = field.valueAsString.orEmpty(),
              options = field.options.orEmpty(),
              rectDp = rect,
            )
            is PDTextField -> out += PdfFormFieldEntry(
              fullyQualifiedName = fqName,
              label = label,
              kind = PdfFormFieldKind.TEXT,
              currentValue = field.valueAsString.orEmpty(),
              rectDp = rect,
            )
          }
        }
        out
      }
    }.getOrElse { emptyList() }
  }

  suspend fun writeFormValuesToPdf(
    pdfFile: File,
    valuesByFieldName: Map<String, String>,
  ): Result<Int> = withContext(Dispatchers.IO) {
    runCatching {
      require(pdfFile.exists()) { "PDFファイルが見つかりません" }
      var updated = 0
      val tmp = File(pdfFile.parentFile, "acro_tmp_${System.currentTimeMillis()}.pdf")
      PDDocument.load(pdfFile).use { doc ->
        val acro = doc.documentCatalog.acroForm ?: error("このPDFにはフォーム項目 (AcroForm) がありません")
        acro.needAppearances = true
        valuesByFieldName.forEach { (name, valStr) ->
          val field = acro.getField(name) ?: return@forEach
          when (field) {
            is PDCheckBox -> {
              if (valStr.equals("true", ignoreCase = true) || valStr == "1" || valStr.equals("yes", ignoreCase = true)) {
                field.check()
              } else {
                field.unCheck()
              }
              updated++
            }
            else -> {
              field.setValue(valStr)
              updated++
            }
          }
        }
        doc.save(tmp)
      }
      if (tmp.exists() && tmp.length() > 0L) {
        tmp.copyTo(pdfFile, overwrite = true)
        tmp.delete()
      }
      updated
    }
  }

  /**
   * Builds a crisp transparent-background vector SVG stamp from normalized strokes `(x in 0..1, y in 0..1)`.
   */
  fun buildTransparentSignatureSvg(
    strokePaths: List<List<NormalizedPoint>>,
    colorHex: Long = 0xFF1A1C1EL,
    strokeWidth: Float = 2.6f,
  ): String {
    val hex = String.format(Locale.US, "#%06X", colorHex.toInt() and 0xFFFFFF)
    val sb = StringBuilder()
    sb.append("""<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 320 120">""")
    strokePaths.forEach { pts ->
      if (pts.size < 2) return@forEach
      val d = buildString {
        append(String.format(Locale.US, "M %.1f %.1f", pts[0].x * 320f, pts[0].y * 120f))
        for (i in 1 until pts.size) {
          append(String.format(Locale.US, " L %.1f %.1f", pts[i].x * 320f, pts[i].y * 120f))
        }
      }
      sb.append("""<path d="$d" fill="none" stroke="$hex" stroke-width="$strokeWidth" stroke-linecap="round" stroke-linejoin="round"/>""")
    }
    sb.append("</svg>")
    return sb.toString()
  }
}
