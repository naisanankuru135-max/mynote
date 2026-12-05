package com.mynote.app.ui.overlay

import android.app.KeyguardManager
import android.content.Context
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke as ComposeStroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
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
 * G-13: Screen Off Memo Activity (AMOLED Pure Black, Lockscreen-capable via showWhenLocked + turnScreenOn).
 * Lets the user sketch/jot immediately and save strokes straight into the "オフ画面メモ" notebook.
 */
class ScreenOffMemoActivity : ComponentActivity() {

  private val activityScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
      setShowWhenLocked(true)
      setTurnScreenOn(true)
      (getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager)
        ?.requestDismissKeyguard(this, null)
    } else {
      @Suppress("DEPRECATION")
      window.addFlags(
        WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
          WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON,
      )
    }

    val repository = FileNotebookRepository.getInstance(applicationContext)
    setContent {
      MaterialTheme(colorScheme = darkColorScheme()) {
        ScreenOffMemoScreen(
          onSaveAndClose = { paths, colorLong ->
            saveQuickInkMemo(repository, paths, colorLong) {
              Toast.makeText(this, "オフ画面メモを保存しました", Toast.LENGTH_SHORT).show()
              finish()
            }
          },
          onCancel = { finish() },
        )
      }
    }
  }

  private fun saveQuickInkMemo(
    repository: FileNotebookRepository,
    strokePaths: List<Pair<Long, List<Offset>>>,
    @Suppress("UNUSED_PARAMETER") lastColor: Long,
    onDone: () -> Unit,
  ) {
    if (strokePaths.isEmpty()) {
      onDone()
      return
    }
    val density = resources.displayMetrics.density.coerceAtLeast(1f)
    activityScope.launch {
      val settings = repository.loadSettings()
      val preferredId = settings.screenOffMemoDefaultNotebookId
      val all = repository.listNotebooks()
      val targetMeta = (preferredId.takeIf { it.isNotBlank() }?.let { pid -> all.firstOrNull { it.id == pid } })
        ?: all.firstOrNull { it.title == "オフ画面メモ" }
        ?: repository.createNotebook(
          title = "オフ画面メモ",
          mode = NotebookMode.PAGED,
          template = PaperTemplate.DARK_GRID,
          coverColorHex = 0xFF1E293BL,
        )
      val doc = repository.loadDocument(targetMeta.id) ?: run { onDone(); return@launch }
      val page = doc.pages.lastOrNull() ?: run { onDone(); return@launch }
      val layerId = page.layers.firstOrNull()?.id ?: run { onDone(); return@launch }
      val existing = repository.loadLayerStrokes(targetMeta.id, page.id, layerId)

      val newTimed = strokePaths.mapNotNull { (argb, pts) ->
        if (pts.size < 2) return@mapNotNull null
        val brush = Brush.createWithComposeColor(
          family = StockBrushes.pressurePen(),
          color = androidx.compose.ui.graphics.Color(argb.toInt()),
          size = 2.6f,
          epsilon = 0.04f,
        )
        val batch = MutableStrokeInputBatch()
        pts.forEachIndexed { idx, pt ->
          batch.add(
            type = InputToolType.STYLUS,
            x = (pt.x / density).coerceIn(8f, page.effectiveWidthDp - 8f),
            y = (pt.y / density).coerceIn(8f, page.effectiveHeightDp - 8f),
            elapsedTimeMillis = idx * 14L,
            pressure = 0.65f,
          )
        }
        TimedStroke(
          stroke = Stroke(brush = brush, inputs = batch),
          timestampMs = System.currentTimeMillis(),
          toolTypeOverride = PenToolType.FOUNTAIN_PEN,
        )
      }
      repository.saveLayerStrokes(targetMeta.id, page.id, layerId, existing + newTimed)
      repository.saveDocument(doc.copy(meta = doc.meta.copy(updatedAtMs = System.currentTimeMillis())))
      onDone()
    }
  }

  override fun onDestroy() {
    activityScope.cancel()
    super.onDestroy()
  }
}

@Composable
private fun ScreenOffMemoScreen(
  onSaveAndClose: (List<Pair<Long, List<Offset>>>, Long) -> Unit,
  onCancel: () -> Unit,
) {
  val strokes = remember { mutableStateListOf<Pair<Long, List<Offset>>>() }
  val activePts = remember { mutableStateListOf<Offset>() }
  var activeColor by remember { mutableLongStateOf(0xFFF8FAFC) }
  val scope = rememberCoroutineScope()

  Column(
    modifier = Modifier
      .fillMaxSize()
      .background(androidx.compose.ui.graphics.Color.Black)
      .statusBarsPadding(),
  ) {
    Surface(
      color = androidx.compose.ui.graphics.Color(0xFF0F172A),
      tonalElevation = 2.dp,
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 12.dp, vertical = 8.dp),
      ) {
        Icon(Icons.Default.Edit, contentDescription = null, tint = androidx.compose.ui.graphics.Color(0xFF38BDF8))
        Text("オフ画面メモ", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
        listOf(0xFFF8FAFC, 0xFF38BDF8, 0xFFFDE047, 0xFFF87171).forEach { col ->
          FilledTonalIconButton(
            onClick = { activeColor = col },
            colors = IconButtonDefaults.filledTonalIconButtonColors(
              containerColor = androidx.compose.ui.graphics.Color(col).copy(alpha = if (activeColor == col) 1f else 0.45f),
            ),
          ) {}
        }
        Spacer(Modifier.width(4.dp))
        OutlinedButton(onClick = { strokes.clear() }) {
          Icon(Icons.Default.Delete, contentDescription = null)
        }
        OutlinedButton(onClick = onCancel) {
          Icon(Icons.Default.Close, contentDescription = null)
        }
        Button(
          onClick = { scope.launch { onSaveAndClose(strokes.toList(), activeColor) } },
          colors = ButtonDefaults.buttonColors(containerColor = androidx.compose.ui.graphics.Color(0xFF0284C7)),
        ) {
          Icon(Icons.Default.Check, contentDescription = null)
          Spacer(Modifier.width(4.dp))
          Text("保存")
        }
      }
    }

    Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
      Canvas(
        modifier = Modifier
          .fillMaxSize()
          .pointerInput(activeColor) {
            detectDragGestures(
              onDragStart = { start ->
                activePts.clear()
                activePts.add(start)
              },
              onDrag = { change, _ ->
                change.consume()
                activePts.add(change.position)
              },
              onDragEnd = {
                if (activePts.size >= 2) {
                  strokes.add(activeColor to activePts.toList())
                }
                activePts.clear()
              },
              onDragCancel = { activePts.clear() },
            )
          },
      ) {
        fun drawPts(colorLong: Long, pts: List<Offset>) {
          if (pts.size < 2) return
          val path = Path().apply {
            moveTo(pts[0].x, pts[0].y)
            for (i in 1 until pts.size) lineTo(pts[i].x, pts[i].y)
          }
          drawPath(
            path = path,
            color = androidx.compose.ui.graphics.Color(colorLong.toInt()),
            style = ComposeStroke(width = 4.5f, cap = StrokeCap.Round, join = StrokeJoin.Round),
          )
        }
        strokes.forEach { (c, pts) -> drawPts(c, pts) }
        drawPts(activeColor, activePts)
      }
    }
  }
}
