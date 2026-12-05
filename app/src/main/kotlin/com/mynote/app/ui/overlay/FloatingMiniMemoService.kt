package com.mynote.app.ui.overlay

import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import androidx.ink.brush.Brush
import androidx.ink.brush.InputToolType
import androidx.ink.brush.StockBrushes
import androidx.ink.brush.compose.createWithComposeColor
import androidx.ink.strokes.MutableStrokeInputBatch
import androidx.ink.strokes.Stroke
import com.mynote.app.data.FileNotebookRepository
import com.mynote.app.data.NotebookMode
import com.mynote.app.data.PaperTemplate
import com.mynote.app.data.PenToolType
import com.mynote.app.data.TimedStroke
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * G-13: Translucent Floating Mini Memo Overlay Service (`SYSTEM_ALERT_WINDOW`).
 * Stays pinned above YouTube / Web browsers so students can jot quick notes with live
 * opacity control and transfer inked strokes straight into a MyNote page.
 */
class FloatingMiniMemoService : Service() {

  private var windowManager: WindowManager? = null
  private var overlayRoot: LinearLayout? = null
  private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

  companion object {
    const val EXTRA_TARGET_NOTEBOOK_ID = "target_notebook_id"

    fun canDrawOverlays(context: Context): Boolean = Settings.canDrawOverlays(context)

    fun start(context: Context, targetNotebookId: String = "") {
      val intent = Intent(context, FloatingMiniMemoService::class.java).apply {
        putExtra(EXTRA_TARGET_NOTEBOOK_ID, targetNotebookId)
      }
      context.startService(intent)
    }

    fun stop(context: Context) {
      context.stopService(Intent(context, FloatingMiniMemoService::class.java))
    }
  }

  private var targetNotebookId: String = ""

  override fun onBind(intent: Intent?): IBinder? = null

  override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
    targetNotebookId = intent?.getStringExtra(EXTRA_TARGET_NOTEBOOK_ID).orEmpty()
    if (!canDrawOverlays(this)) {
      stopSelf()
      return START_NOT_STICKY
    }
    if (overlayRoot == null) {
      attachOverlayWindow()
    }
    return START_STICKY
  }

  private fun attachOverlayWindow() {
    val wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
    windowManager = wm
    val density = resources.displayMetrics.density.coerceAtLeast(1f)
    val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
    } else {
      @Suppress("DEPRECATION")
      WindowManager.LayoutParams.TYPE_PHONE
    }

    val params = WindowManager.LayoutParams(
      (340 * density).toInt(),
      (300 * density).toInt(),
      type,
      WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
      PixelFormat.TRANSLUCENT,
    ).apply {
      gravity = Gravity.TOP or Gravity.END
      x = (24 * density).toInt()
      y = (120 * density).toInt()
    }

    val padView = MiniInkPadView(this).apply {
      layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f)
    }

    val container = LinearLayout(this).apply {
      orientation = LinearLayout.VERTICAL
      setBackgroundColor(Color.argb(215, 255, 253, 240))
      elevation = 12f
    }

    val headerBar = LinearLayout(this).apply {
      orientation = LinearLayout.HORIZONTAL
      setBackgroundColor(Color.argb(235, 30, 58, 138))
      setPadding((10 * density).toInt(), (6 * density).toInt(), (10 * density).toInt(), (6 * density).toInt())
    }
    val dragTitle = TextView(this).apply {
      text = "☰ 透過ミニメモ"
      setTextColor(Color.WHITE)
      textSize = 13f
      layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
    }

    var startX = 0
    var startY = 0
    var touchStartX = 0f
    var touchStartY = 0f
    dragTitle.setOnTouchListener { _, ev ->
      when (ev.action) {
        MotionEvent.ACTION_DOWN -> {
          startX = params.x; startY = params.y
          touchStartX = ev.rawX; touchStartY = ev.rawY
          true
        }
        MotionEvent.ACTION_MOVE -> {
          params.x = startX - (ev.rawX - touchStartX).toInt()
          params.y = startY + (ev.rawY - touchStartY).toInt()
          wm.updateViewLayout(overlayRoot, params)
          true
        }
        else -> false
      }
    }

    val closeBtn = Button(this).apply {
      text = "✕"
      textSize = 12f
      setOnClickListener { stopSelf() }
    }
    headerBar.addView(dragTitle)
    headerBar.addView(closeBtn)

    val opacityBar = SeekBar(this).apply {
      max = 80
      progress = 65
      setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
        override fun onProgressChanged(sb: SeekBar?, prog: Int, fromUser: Boolean) {
          container.alpha = (0.25f + prog / 100f).coerceIn(0.25f, 1f)
        }
        override fun onStartTrackingTouch(sb: SeekBar?) {}
        override fun onStopTrackingTouch(sb: SeekBar?) {}
      })
    }

    val actionBar = LinearLayout(this).apply {
      orientation = LinearLayout.HORIZONTAL
      setPadding((6 * density).toInt(), (4 * density).toInt(), (6 * density).toInt(), (4 * density).toInt())
    }
    val clearBtn = Button(this).apply {
      text = "消去"
      textSize = 12f
      setOnClickListener { padView.clearStrokes() }
    }
    val saveBtn = Button(this).apply {
      text = "ノートへ保存"
      textSize = 12f
      layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
      setOnClickListener {
        val pts = padView.exportPaths()
        if (pts.isEmpty()) {
          Toast.makeText(this@FloatingMiniMemoService, "メモを書いてから保存してください", Toast.LENGTH_SHORT).show()
          return@setOnClickListener
        }
        saveOverlayStrokes(pts, density) {
          padView.clearStrokes()
          Toast.makeText(this@FloatingMiniMemoService, "MyNoteへ保存しました", Toast.LENGTH_SHORT).show()
        }
      }
    }
    actionBar.addView(clearBtn)
    actionBar.addView(saveBtn)

    container.addView(headerBar)
    container.addView(opacityBar)
    container.addView(padView)
    container.addView(actionBar)

    overlayRoot = container
    wm.addView(container, params)
  }

  private fun saveOverlayStrokes(
    paths: List<List<Pair<Float, Float>>>,
    density: Float,
    onDone: () -> Unit,
  ) {
    val repo = FileNotebookRepository.getInstance(applicationContext)
    serviceScope.launch {
      val all = repo.listNotebooks()
      val meta = (targetNotebookId.takeIf { it.isNotBlank() }?.let { id -> all.firstOrNull { it.id == id } })
        ?: all.firstOrNull { it.title == "フローティングメモ" }
        ?: repo.createNotebook("フローティングメモ", mode = NotebookMode.PAGED, template = PaperTemplate.RULED, coverColorHex = 0xFF3949ABL)
      val doc = repo.loadDocument(meta.id) ?: run { onDone(); return@launch }
      val page = doc.pages.lastOrNull() ?: run { onDone(); return@launch }
      val layerId = page.layers.firstOrNull()?.id ?: run { onDone(); return@launch }
      val existing = repo.loadLayerStrokes(meta.id, page.id, layerId)

      val brush = Brush.createWithComposeColor(
        family = StockBrushes.pressurePen(),
        color = androidx.compose.ui.graphics.Color(0xFF1A1C1E),
        size = 2.4f,
        epsilon = 0.04f,
      )
      val yOffsetDp = 90f
      val newStrokes = paths.mapNotNull { pts ->
        if (pts.size < 2) return@mapNotNull null
        val batch = MutableStrokeInputBatch()
        pts.forEachIndexed { idx, (px, py) ->
          batch.add(
            type = InputToolType.STYLUS,
            x = (48f + px / density).coerceIn(10f, page.effectiveWidthDp - 10f),
            y = (yOffsetDp + py / density).coerceIn(10f, page.effectiveHeightDp - 10f),
            elapsedTimeMillis = idx * 14L,
            pressure = 0.6f,
          )
        }
        TimedStroke(Stroke(brush, batch), System.currentTimeMillis(), toolTypeOverride = PenToolType.FOUNTAIN_PEN)
      }
      repo.saveLayerStrokes(meta.id, page.id, layerId, existing + newStrokes)
      repo.saveDocument(doc.copy(meta = doc.meta.copy(updatedAtMs = System.currentTimeMillis())))
      onDone()
    }
  }

  override fun onDestroy() {
    serviceScope.cancel()
    overlayRoot?.let { root -> runCatching { windowManager?.removeView(root) } }
    overlayRoot = null
    super.onDestroy()
  }

  private class MiniInkPadView(context: Context) : View(context) {
    private val finished = mutableListOf<List<Pair<Float, Float>>>()
    private val active = mutableListOf<Pair<Float, Float>>()
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = Color.rgb(26, 28, 30)
      strokeWidth = 5f
      style = Paint.Style.STROKE
      strokeCap = Paint.Cap.ROUND
      strokeJoin = Paint.Join.ROUND
    }

    fun clearStrokes() {
      finished.clear()
      active.clear()
      invalidate()
    }

    fun exportPaths(): List<List<Pair<Float, Float>>> = finished.toList()

    override fun onTouchEvent(event: MotionEvent): Boolean {
      when (event.actionMasked) {
        MotionEvent.ACTION_DOWN -> {
          active.clear()
          active += (event.x to event.y)
          invalidate()
          return true
        }
        MotionEvent.ACTION_MOVE -> {
          active += (event.x to event.y)
          invalidate()
          return true
        }
        MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
          if (active.size >= 2) finished += active.toList()
          active.clear()
          invalidate()
          return true
        }
      }
      return super.onTouchEvent(event)
    }

    override fun onDraw(canvas: Canvas) {
      super.onDraw(canvas)
      fun drawList(pts: List<Pair<Float, Float>>) {
        if (pts.size < 2) return
        val p = Path().apply {
          moveTo(pts[0].first, pts[0].second)
          for (i in 1 until pts.size) lineTo(pts[i].first, pts[i].second)
        }
        canvas.drawPath(p, paint)
      }
      finished.forEach(::drawList)
      drawList(active)
    }
  }
}
