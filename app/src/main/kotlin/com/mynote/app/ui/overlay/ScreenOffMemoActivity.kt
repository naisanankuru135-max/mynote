package com.mynote.app.ui.overlay

import com.mynote.app.data.canPreview
import kotlinx.coroutines.flow.first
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
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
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
    window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
    val draft=MemoDraft(this,"screen")
    val restored=draft.recover()
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
      setShowWhenLocked(true)
      setTurnScreenOn(true)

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
        var failed by remember { androidx.compose.runtime.mutableStateOf(false) }
        var saving by remember { androidx.compose.runtime.mutableStateOf(false) }
        androidx.activity.compose.BackHandler(saving) {}
        ScreenOffMemoScreen(
          initial=restored,
          saving = saving,
          failed = failed,
          onSaveAndClose = { paths, alternate ->
            if (!saving) {
              saving = true
              activityScope.launch {
                try {
                  kotlinx.coroutines.withContext(Dispatchers.IO) { draft.store(paths) }
                  saveQuickInkMemo(repository, paths, alternate)
                  draft.clear()
                  Toast.makeText(this@ScreenOffMemoActivity, "新しいページに保存しました", Toast.LENGTH_SHORT).show()
                  finish()
                } catch (cancel: kotlinx.coroutines.CancellationException) {
                  throw cancel
                } catch (_: Exception) {
                  failed = true
                  Toast.makeText(this@ScreenOffMemoActivity, "保存できません。メモを残しました。再試行してください", Toast.LENGTH_LONG).show()
                } finally { saving = false }
              }
            }
          },
          onCancel = { draft.clear(); finish() },
        )
      }
    }
  }

  private suspend fun saveQuickInkMemo(
    repository: FileNotebookRepository,
    strokePaths: List<Pair<Long, List<Offset>>>,
    alternate: Boolean,
  ) {
    val density = resources.displayMetrics.density.coerceAtLeast(1f)
      val settings = repository.loadSettings()
      val preferredId = settings.screenOffMemoDefaultNotebookId
      val folders=repository.folders.first().associateBy { it.id }
      val all = repository.listNotebooks().filter { it.canPreview(folders) }
      val found = if (alternate) null else (preferredId.takeIf { it.isNotBlank() }?.let { pid -> all.firstOrNull { it.id == pid } })
        ?: all.firstOrNull { it.title == "オフ画面メモ" && it.folderId==null }
      val targetMeta = found ?: repository.createNotebook(
          title = if (alternate) "救出メモ ${System.currentTimeMillis()}" else "オフ画面メモ",
          mode = NotebookMode.PAGED,
          template = PaperTemplate.DARK_GRID,
          coverColorHex = 0xFF1E293BL,
        )
      val page = checkNotNull(repository.loadDocument(targetMeta.id)?.pages?.lastOrNull())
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
      val recent = getSharedPreferences("recent_actions", 0)
      try {
        repository.appendMemo(targetMeta.id, found == null, newTimed)
        recent.edit().putString("オフ画面メモ", "保存済み " + java.text.DateFormat.getDateTimeInstance().format(java.util.Date())).apply()
      } catch (error: Exception) {
        recent.edit().putString("オフ画面メモ", "前回の保存に失敗").apply()
        throw error
      }
  }

  override fun onDestroy() {
    activityScope.cancel()
    super.onDestroy()
  }
}

@Composable
private fun ScreenOffMemoScreen(
  initial:MemoLines,
  saving: Boolean,
  failed: Boolean,
  onSaveAndClose: (List<Pair<Long, List<Offset>>>, Boolean) -> Unit,
  onCancel: () -> Unit,
) {
  val strokes = remember { mutableStateListOf<Pair<Long, List<Offset>>>().apply { addAll(initial) } }
  var discard by remember { androidx.compose.runtime.mutableStateOf(false) }
  fun exitMemo() { if (strokes.isEmpty()) onCancel() else discard = true }
  androidx.activity.compose.BackHandler(!saving) { exitMemo() }
  if (discard) androidx.compose.material3.AlertDialog(onDismissRequest = { discard = false },
    title = { Text("未保存のメモを破棄しますか？") },
    confirmButton = { OutlinedButton(onClick = onCancel) { Text("破棄して閉じる") } },
    dismissButton = { Button(onClick = { discard = false }) { Text("編集を続ける") } })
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
      Column {
        if (failed) Button(enabled = !saving && strokes.isNotEmpty(), onClick = { onSaveAndClose(strokes.toList(), true) }) { Text("別の新規ノートに保存") }
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), verticalAlignment = Alignment.CenterVertically) {
        listOf(0xFFF8FAFC, 0xFF38BDF8, 0xFFFDE047, 0xFFF87171).forEach { col ->
          FilledTonalIconButton(
            onClick = { activeColor = col },
            colors = IconButtonDefaults.filledTonalIconButtonColors(
              containerColor = androidx.compose.ui.graphics.Color(col).copy(alpha = if (activeColor == col) 1f else 0.45f),
            ),
          ) {}
        }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
        OutlinedButton(enabled = !saving, onClick = { strokes.clear() }) {
          Icon(Icons.Default.Delete, contentDescription = "すべて消す")
        }
        OutlinedButton(enabled = !saving, onClick = ::exitMemo) {
          Icon(Icons.Default.Close, contentDescription = "保存せず閉じる")
        }
        Button(
          enabled = !saving && strokes.isNotEmpty(),
          onClick = { scope.launch { onSaveAndClose(strokes.toList(), false) } },
          colors = ButtonDefaults.buttonColors(containerColor = androidx.compose.ui.graphics.Color(0xFF0284C7)),
        ) {
          Icon(Icons.Default.Check, contentDescription = null)
          Spacer(Modifier.width(4.dp))
          Text(if (saving) "保存中…" else if (failed) "再試行" else "保存")
        }
        }
      }
    }

    Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
      Canvas(
        modifier = Modifier
          .fillMaxSize()
          .pointerInput(activeColor, saving) {
            if (saving) return@pointerInput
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
