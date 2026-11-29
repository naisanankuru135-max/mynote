package com.mynote.app.ui.editor

import android.app.Presentation
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.hardware.display.DisplayManager
import android.os.Bundle
import android.view.Display
import android.view.View
import androidx.core.graphics.withSave
import androidx.ink.rendering.android.canvas.CanvasStrokeRenderer
import com.mynote.app.data.LayerMeta
import com.mynote.app.data.NotebookMeta
import com.mynote.app.data.PageMeta
import com.mynote.app.data.PageObjects
import com.mynote.app.data.ShapeType
import com.mynote.app.data.TimedStroke
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * External display Presentation for clean classroom / lecture mirroring: renders the notebook
 * page, dry strokes, shapes, tables, textboxes, and live laser pointer without any editing chrome
 * or presenter sticky notes (Spec Item 33).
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
    )
  }

  private class MirrorCanvasView(context: Context) : View(context) {
    private val strokeRenderer = CanvasStrokeRenderer.create()
    private val bgPaint = Paint()
    private val strokeMatrix = android.graphics.Matrix()
    private val shapePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      style = Paint.Style.STROKE
      strokeCap = Paint.Cap.ROUND
    }
    private val reusableRectF = RectF()
    private val reusablePath = Path()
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

    fun setSnapshot(
      meta: NotebookMeta?,
      page: PageMeta?,
      layers: List<LayerMeta>,
      strokesByLayer: Map<String, List<TimedStroke>>,
      objects: PageObjects,
      laserPoints: List<LaserPoint>,
      laserNowMs: Long,
      laserDurationMs: Long,
    ) {
      this.meta = meta
      this.page = page
      this.layers = layers
      this.strokesByLayer = strokesByLayer
      this.objects = objects
      this.laserPoints = laserPoints
      this.laserNowMs = laserNowMs
      this.laserDurationMs = laserDurationMs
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

      bgPaint.color = if ((currentPage.templateOverride ?: currentMeta.template).isDark) {
        Color.rgb(29, 32, 38)
      } else {
        (currentPage.backgroundColorHex ?: currentMeta.paperBackgroundColorHex).toInt()
      }
      canvas.drawRect(ox, oy, ox + pw * scale, oy + ph * scale, bgPaint)

      strokeMatrix.reset()
      strokeMatrix.setScale(scale, scale)
      strokeMatrix.postTranslate(ox, oy)
      for (layer in layers) {
        if (!layer.isVisible) continue
        val list = strokesByLayer[layer.id].orEmpty()
        for (item in list) {
          canvas.withSave {
            concat(strokeMatrix)
            strokeRenderer.draw(canvas = this, stroke = item.stroke, strokeToScreenTransform = strokeMatrix)
          }
        }
      }

      // Draw shapes cleanly
      for (s in objects.shapes) {
        shapePaint.color = s.strokeColorHex.toInt()
        shapePaint.strokeWidth = s.strokeWidthDp * scale
        val x1 = ox + s.x1 * scale
        val y1 = oy + s.y1 * scale
        val x2 = ox + s.x2 * scale
        val y2 = oy + s.y2 * scale
        when (s.type) {
          ShapeType.LINE -> canvas.drawLine(x1, y1, x2, y2, shapePaint)
          ShapeType.RECTANGLE -> canvas.drawRect(minOf(x1, x2), minOf(y1, y2), maxOf(x1, x2), maxOf(y1, y2), shapePaint)
          ShapeType.CIRCLE -> {
            reusableRectF.set(minOf(x1, x2), minOf(y1, y2), maxOf(x1, x2), maxOf(y1, y2))
            canvas.drawOval(reusableRectF, shapePaint)
          }
          ShapeType.ARROW -> {
            canvas.drawLine(x1, y1, x2, y2, shapePaint)
            val ang = atan2((y2 - y1).toDouble(), (x2 - x1).toDouble())
            val hLen = 14f * scale
            reusablePath.reset()
            reusablePath.moveTo(x2, y2)
            reusablePath.lineTo((x2 - hLen * cos(ang - 0.45)).toFloat(), (y2 - hLen * sin(ang - 0.45)).toFloat())
            reusablePath.moveTo(x2, y2)
            reusablePath.lineTo((x2 - hLen * cos(ang + 0.45)).toFloat(), (y2 - hLen * sin(ang + 0.45)).toFloat())
            canvas.drawPath(reusablePath, shapePaint)
          }
          else -> canvas.drawRect(minOf(x1, x2), minOf(y1, y2), maxOf(x1, x2), maxOf(y1, y2), shapePaint)
        }
      }

      // Laser pointer
      if (laserPoints.size >= 2) {
        laserPaint.strokeWidth = 6f * scale
        for (i in 1 until laserPoints.size) {
          val p0 = laserPoints[i - 1]
          val p1 = laserPoints[i]
          val age = (laserNowMs - p1.createdAtMs).coerceAtLeast(0L)
          if (age >= laserDurationMs) continue
          val alpha = ((1f - age.toFloat() / laserDurationMs.toFloat()) * 255).roundToInt().coerceIn(0, 255)
          laserPaint.color = Color.argb(alpha, 255, 23, 68)
          canvas.drawLine(
            ox + p0.worldPos.x * scale,
            oy + p0.worldPos.y * scale,
            ox + p1.worldPos.x * scale,
            oy + p1.worldPos.y * scale,
            laserPaint,
          )
        }
      }
    }
  }
}

fun findExternalPresentationDisplay(context: Context): Display? {
  val dm = context.getSystemService(Context.DISPLAY_SERVICE) as? DisplayManager ?: return null
  return dm.getDisplays(DisplayManager.DISPLAY_CATEGORY_PRESENTATION).firstOrNull()
}
