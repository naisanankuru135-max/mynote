package com.mynote.app.ui.editor

import android.app.Presentation
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.hardware.display.DisplayManager
import android.os.Bundle
import android.view.Display
import android.view.View
import androidx.core.graphics.withSave
import androidx.ink.rendering.android.canvas.CanvasStrokeRenderer
import com.mynote.app.data.BackgroundDecorRenderer
import com.mynote.app.data.LayerMeta
import com.mynote.app.data.NotebookMeta
import com.mynote.app.data.PageMeta
import com.mynote.app.data.PageObjects
import com.mynote.app.data.PaperGradientMath
import com.mynote.app.data.PaperTexture
import com.mynote.app.data.PdfHelper
import com.mynote.app.data.SvgRenderer
import com.mynote.app.data.TimedStroke
import java.io.File
import kotlin.math.roundToInt

/**
 * External display Presentation for clean classroom / lecture mirroring: renders the notebook
 * page, PDF backdrop, background decors, images/SVGs, all shapes, tables, textboxes, sticky notes,
 * dry strokes, and live laser pointer without any editing chrome or HUD (`R1-22`).
 */
class ExternalMirrorPresentation(
  context: Context,
  display: Display,
) : Presentation(context, display) {

  private var renderView: MirrorCanvasView? = null

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    val view = MirrorCanvasView(context)
    renderView = view
    setContentView(view)
  }

  fun updateContent(
    meta: NotebookMeta?,
    page: PageMeta?,
    layers: List<LayerMeta>,
    strokesByLayer: Map<String, List<TimedStroke>>,
    objects: PageObjects,
    laserPoints: List<LaserPoint>,
    laserNowMs: Long,
    laserDurationMs: Long,
    pdfBitmap: Bitmap? = null,
    resolveMediaFile: ((String) -> File)? = null,
    fontDir: File? = null,
  ) {
    renderView?.setSnapshot(
      meta = meta,
      page = page,
      layers = layers,
      strokesByLayer = strokesByLayer,
      objects = objects,
      laserPoints = laserPoints,
      laserNowMs = laserNowMs,
      laserDurationMs = laserDurationMs,
      pdfBitmap = pdfBitmap,
      resolveMediaFile = resolveMediaFile,
      fontDir = fontDir,
    )
  }

  private class MirrorCanvasView(context: Context) : View(context) {
    private val strokeRenderer = CanvasStrokeRenderer.create()
    private val bgPaint = Paint()
    private val bmpPaint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val strokeMatrix = android.graphics.Matrix()
    private val laserPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      strokeCap = Paint.Cap.ROUND
    }
    private var meta: NotebookMeta? = null
    private var page: PageMeta? = null
    private var layers: List<LayerMeta> = emptyList()
    private var strokesByLayer: Map<String, List<TimedStroke>> = emptyMap()
    private var objects: PageObjects = PageObjects()
    private var laserPoints: List<LaserPoint> = emptyList()
    private var laserNowMs: Long = 0L
    private var laserDurationMs: Long = 1800L
    private var pdfBitmap: Bitmap? = null
    private var resolveMediaFile: ((String) -> File)? = null
    private var fontDir: File? = null

    fun setSnapshot(
      meta: NotebookMeta?,
      page: PageMeta?,
      layers: List<LayerMeta>,
      strokesByLayer: Map<String, List<TimedStroke>>,
      objects: PageObjects,
      laserPoints: List<LaserPoint>,
      laserNowMs: Long,
      laserDurationMs: Long,
      pdfBitmap: Bitmap?,
      resolveMediaFile: ((String) -> File)?,
      fontDir: File?,
    ) {
      this.meta = meta
      this.page = page
      this.layers = layers
      this.strokesByLayer = strokesByLayer
      this.objects = objects
      this.laserPoints = laserPoints
      this.laserNowMs = laserNowMs
      this.laserDurationMs = laserDurationMs
      this.pdfBitmap = pdfBitmap
      this.resolveMediaFile = resolveMediaFile
      this.fontDir = fontDir
      invalidate()
    }

    override fun onDraw(canvas: Canvas) {
      super.onDraw(canvas)
      val currentPage = page ?: return
      val currentMeta = meta ?: return
      canvas.drawColor(Color.rgb(18, 22, 28))

      val vw = width.toFloat().coerceAtLeast(1f)
      val vh = height.toFloat().coerceAtLeast(1f)
      val pw = currentPage.totalWidthDp.coerceAtLeast(1f)
      val ph = currentPage.totalHeightDp.coerceAtLeast(1f)
      val scale = minOf(vw / pw, vh / ph) * 0.96f
      val ox = (vw - pw * scale) / 2f
      val oy = (vh - ph * scale) / 2f
      val pageW = pw * scale
      val pageH = ph * scale

      val effTemplate = currentPage.templateOverride ?: currentMeta.template
      val texture = currentPage.paperTexture ?: currentMeta.paperTexture
      val bgHex = currentPage.backgroundColorHex ?: currentMeta.paperBackgroundColorHex
      val isDarkBg = effTemplate.isDark || texture == PaperTexture.CHALKBOARD || PdfHelper.isColorDark(bgHex.toInt())

      canvas.withSave {
        translate(ox, oy)
        clipRect(0f, 0f, pageW, pageH)

        // 1. Paper backdrop / gradient
        val gradEnd = currentPage.paperGradientEndHex
        if (gradEnd != null && texture != PaperTexture.CHALKBOARD && !effTemplate.isDark) {
          val ep = PaperGradientMath.endpoints(currentPage.paperGradientAngleDeg, 0f, 0f, pageW, pageH)
          bgPaint.shader = LinearGradient(
            ep.startX,
            ep.startY,
            ep.endX,
            ep.endY,
            bgHex.toInt(),
            gradEnd.toInt(),
            Shader.TileMode.CLAMP,
          )
        } else {
          bgPaint.shader = null
          bgPaint.color = when {
            texture == PaperTexture.CHALKBOARD -> Color.rgb(30, 58, 47)
            texture == PaperTexture.CRAFT -> Color.rgb(243, 225, 200)
            texture == PaperTexture.CREAM -> Color.rgb(253, 246, 227)
            effTemplate.isDark -> Color.rgb(29, 32, 38)
            else -> bgHex.toInt()
          }
        }
        drawRect(0f, 0f, pageW, pageH, bgPaint)
        bgPaint.shader = null

        // 2. Background decors
        BackgroundDecorRenderer.drawToCanvas(
          canvas = this,
          decors = objects.backgroundDecors,
          scalePxPerDp = scale,
          resolveMediaFile = resolveMediaFile,
          pageBoundsPx = RectF(0f, 0f, pageW, pageH),
        )

        // 3. PDF page bitmap OR SVG/paper template lines
        val pdfBmp = pdfBitmap?.takeIf { !it.isRecycled }
        if (pdfBmp != null) {
          val ml = currentPage.margin.leftDp * scale
          val mt = currentPage.margin.topDp * scale
          val dst = RectF(ml, mt, ml + currentPage.effectiveWidthDp * scale, mt + currentPage.effectiveHeightDp * scale)
          bmpPaint.alpha = (currentPage.pdfOpacity.coerceIn(0.05f, 1f) * 255).roundToInt()
          drawBitmap(pdfBmp, null, dst, bmpPaint)
          bmpPaint.alpha = 255
        } else if (!currentPage.customSvgTemplate.isNullOrBlank()) {
          SvgRenderer.renderToCanvas(this, currentPage.customSvgTemplate, RectF(0f, 0f, pageW, pageH))
        } else if (currentPage.showTemplateLines) {
          PdfHelper.drawTemplateLines(
            canvas = this,
            template = effTemplate,
            isDark = isDarkBg,
            wPx = pageW,
            hPx = pageH,
            scale = scale,
            customLineColorHex = currentPage.gridLineColorHex,
            lineAlpha = currentPage.gridLineAlpha,
          )
        }

        // 4. Images/SVGs, Shapes (all types), Tables, TextBoxes
        PdfHelper.drawUnderInkObjects(
          canvas = this,
          objects = objects,
          scale = scale,
          isDarkBg = isDarkBg,
          resolveMediaFile = resolveMediaFile,
          fontDir = fontDir,
          jpegQuality = 95,
        )

        // 5. Dry handwritten ink strokes
        strokeMatrix.reset()
        strokeMatrix.setScale(scale, scale)
        for (layer in layers) {
          if (!layer.isVisible) continue
          val list = strokesByLayer[layer.id].orEmpty()
          for (item in list) {
            withSave {
              concat(strokeMatrix)
              strokeRenderer.draw(canvas = this, stroke = item.stroke, strokeToScreenTransform = strokeMatrix)
            }
          }
        }

        // 6. Sticky Notes & Memorization Tapes
        PdfHelper.drawOverInkObjects(
          canvas = this,
          objects = objects,
          scale = scale,
          includeTapes = true,
        )

        // 7. Live Laser Pointer
        if (laserPoints.size >= 2) {
          laserPaint.strokeWidth = 6f * scale
          for (i in 1 until laserPoints.size) {
            val p0 = laserPoints[i - 1]
            val p1 = laserPoints[i]
            val age = (laserNowMs - p1.createdAtMs).coerceAtLeast(0L)
            if (age >= laserDurationMs) continue
            val alpha = ((1f - age.toFloat() / laserDurationMs.toFloat()) * 255).roundToInt().coerceIn(0, 255)
            laserPaint.color = Color.argb(alpha, 255, 23, 68)
            drawLine(
              p0.worldPos.x * scale,
              p0.worldPos.y * scale,
              p1.worldPos.x * scale,
              p1.worldPos.y * scale,
              laserPaint,
            )
          }
        }
      }
    }
  }
}

fun findExternalPresentationDisplay(context: Context): Display? {
  val dm = context.getSystemService(Context.DISPLAY_SERVICE) as? DisplayManager ?: return null
  return dm.getDisplays(DisplayManager.DISPLAY_CATEGORY_PRESENTATION).firstOrNull()
}
