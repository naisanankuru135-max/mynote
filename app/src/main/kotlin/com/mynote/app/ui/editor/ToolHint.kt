package com.mynote.app.ui.editor

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

@Composable
internal fun HintButton(label: String, onClick: () -> Unit, enabled: Boolean = true, content: @Composable () -> Unit) {
  ToolHint(label) { IconButton(onClick = onClick, enabled = enabled, content = content) }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ToolHint(text: String, content: @Composable () -> Unit) {
  TooltipBox(positionProvider = TooltipDefaults.rememberPlainTooltipPositionProvider(),
    tooltip = { PlainTooltip { Text(text) } }, state = rememberTooltipState(), content = content)
}

// Animate just the indicator. Paging never keeps an old PDF or a second ink surface alive.
@Composable
internal fun PageTurnFeedback(index: Int, next: Int, count: Int, rtl: Boolean, eink: Boolean, modifier: Modifier) {
  var previous by remember { mutableIntStateOf(index) }
  val progress = remember { Animatable(0f) }
  var sign by remember { mutableFloatStateOf(1f) }
  var entering by remember { mutableStateOf(false) }
  LaunchedEffect(index, eink) {
    entering = false
    if (index == previous || eink) { progress.snapTo(0f); previous = index; return@LaunchedEffect }
    sign = if ((index > previous) != rtl) 1f else -1f
    previous = index
    progress.snapTo(0f)
    entering = true
    progress.animateTo(1f, tween(com.mynote.app.ui.WORKSPACE_MOTION_MS))
    entering = false
    delay(440)
    progress.animateTo(0f, tween(com.mynote.app.ui.WORKSPACE_MOTION_MS))
  }
  if (!eink && progress.value > 0f) {
    // A moving paper edge without a second PDF bitmap or transforming the ink layer.
    if (entering) {
      val shade = MaterialTheme.colorScheme.onSurface
      Canvas(Modifier.fillMaxSize()) {
        val t = progress.value
        val width = minOf(54.dp.toPx(), size.width * .15f)
        val x = if (sign > 0) size.width - width * t else width * t
        if (width > 0f) {
          val shadow = shade.copy(alpha = .14f * (1f - t))
          val edge = Brush.horizontalGradient(listOf(shadow, shadow.copy(alpha = 0f)), x, x + sign * width)
          drawRect(edge, Offset(if (sign > 0) x else x - width, 0f), Size(width, size.height))
        }
      }
    }
    Surface(modifier.graphicsLayer {
      alpha = progress.value
      translationX = sign * (1 - progress.value) * 16.dp.toPx()
    }, shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.inverseSurface) {
      val label = if (next == index + 2 && next <= count) "${index + 1}–$next" else "${index+1}"
      Text("$label / $count", Modifier.padding(horizontal = 14.dp, vertical = 6.dp), style = MaterialTheme.typography.labelMedium)
    }
  }
}
