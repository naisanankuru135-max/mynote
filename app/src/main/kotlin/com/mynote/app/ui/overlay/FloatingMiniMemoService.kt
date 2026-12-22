package com.mynote.app.ui.overlay

import com.mynote.app.data.canPreview
import kotlinx.coroutines.flow.first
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

    val draft=MemoDraft(this,"floating")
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
      var lastClose = -5000L
      setOnClickListener {
        val now = android.os.SystemClock.uptimeMillis()
        if (padView.exportPaths().isEmpty() || now - lastClose < 3000L) { draft.clear(); stopSelf() }
        else {
          lastClose = now
          Toast.makeText(this@FloatingMiniMemoService, "未保存です。破棄するにはもう一度 × を押します", Toast.LENGTH_SHORT).show()
        }
      }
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
    var failed = false
    var alternate = false
    val rescue=Button(this).apply {
      text="別の新規ノートに保存"
      visibility=View.GONE
    }
    val saveBtn = Button(this).apply {
      isEnabled = false
      setOnLongClickListener {
        if (failed) { alternate = true; performClick(); true } else false
      }
      text = "ノートへ保存"
      textSize = 12f
      layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
      setOnClickListener {
        val pts = padView.exportPaths()
        if (pts.isEmpty()) {
          Toast.makeText(this@FloatingMiniMemoService, "メモを書いてから保存してください", Toast.LENGTH_SHORT).show()
          return@setOnClickListener
        }
        isEnabled = false
        rescue.isEnabled=false
        clearBtn.isEnabled = false
        closeBtn.isEnabled = false
        text = "保存中…"
        serviceScope.launch {
          try {
            kotlinx.coroutines.withContext(Dispatchers.IO) {
              draft.store(pts.map { points -> 0L to points.map { androidx.compose.ui.geometry.Offset(it.first,it.second) } })
            }
            saveOverlayStrokes(pts, density, alternate)
            draft.clear()
            failed = false
            padView.removeSaved(pts.size)
            Toast.makeText(this@FloatingMiniMemoService, "新しいページに保存しました", Toast.LENGTH_SHORT).show()
          } catch (cancel: kotlinx.coroutines.CancellationException) {
            throw cancel
          } catch (_: Exception) {
            failed = true
            Toast.makeText(this@FloatingMiniMemoService, "未保存です。再試行するか別の新規ノートに保存してください", Toast.LENGTH_LONG).show()
          } finally {
            rescue.visibility=if(failed) View.VISIBLE else View.GONE
            rescue.isEnabled=true
            alternate = false
            text = if (failed) "再試行" else "ノートへ保存"
            isEnabled = padView.exportPaths().isNotEmpty()
            clearBtn.isEnabled = true
            closeBtn.isEnabled = true
          }
        }
      }
    }
    actionBar.addView(clearBtn)
    actionBar.addView(saveBtn)

    container.addView(headerBar)
    container.addView(opacityBar)
    padView.changed = { hasInk ->
      if (closeBtn.isEnabled) saveBtn.isEnabled = hasInk
      dragTitle.text = if (hasInk) "☰ ミニメモ・未保存" else "☰ 透過ミニメモ"
    }
    padView.restore(draft.recover())
    container.addView(padView)
    rescue.setOnClickListener { if(saveBtn.isEnabled){ alternate=true; saveBtn.performClick() } }
    container.addView(rescue)
    container.addView(actionBar)

    overlayRoot = container
    wm.addView(container, params)
  }

  private suspend fun saveOverlayStrokes(paths: List<List<Pair<Float, Float>>>, density: Float, alternate: Boolean) {
      val repo = FileNotebookRepository.getInstance(applicationContext)
      val folders=repo.folders.first().associateBy { it.id }
      val all = repo.listNotebooks().filter { it.canPreview(folders) }
      val found = if (alternate) null else targetNotebookId.takeIf { it.isNotBlank() }?.let { id -> all.firstOrNull { it.id == id } }
        ?: all.firstOrNull { it.title == "フローティングメモ" && it.folderId==null }
      val meta = found ?: repo.createNotebook(if (alternate) "救出メモ ${System.currentTimeMillis()}" else "フローティングメモ", mode = NotebookMode.PAGED, template = PaperTemplate.RULED, coverColorHex = 0xFF3949ABL)
      val page = checkNotNull(repo.loadDocument(meta.id)?.pages?.lastOrNull())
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
      val recent = getSharedPreferences("recent_actions", 0)
      try {
        repo.appendMemo(meta.id, found == null, newStrokes)
        recent.edit().putString("フローティングメモ", "保存済み " + java.text.DateFormat.getDateTimeInstance().format(java.util.Date())).apply()
      } catch (error: Exception) {
        recent.edit().putString("フローティングメモ", "前回の保存に失敗").apply()
        throw error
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

    var changed: (Boolean) -> Unit = {}
    fun removeSaved(count: Int) {
      finished.subList(0, count.coerceAtMost(finished.size)).clear()
      changed(finished.isNotEmpty())
      invalidate()
    }

    fun clearStrokes() {
      finished.clear()
      changed(false)
      active.clear()
      invalidate()
    }

    fun restore(lines:MemoLines) {
      finished.addAll(lines.map { (_,points) -> points.map { it.x to it.y } })
      changed(finished.isNotEmpty())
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
          changed(finished.isNotEmpty())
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
