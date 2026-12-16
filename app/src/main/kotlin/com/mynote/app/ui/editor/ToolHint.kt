package com.mynote.app.ui.editor

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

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
  LaunchedEffect(index, eink) {
    if (index == previous || eink) { progress.snapTo(0f); previous = index; return@LaunchedEffect }
    sign = if ((index > previous) != rtl) 1f else -1f
    previous = index
    progress.snapTo(0f)
    progress.animateTo(1f, tween(com.mynote.app.ui.WORKSPACE_MOTION_MS))
    delay(440)
    progress.animateTo(0f, tween(com.mynote.app.ui.WORKSPACE_MOTION_MS))
  }
  if (!eink && progress.value > 0f) {
    Surface(modifier.graphicsLayer {
      alpha = progress.value
      translationX = sign * (1 - progress.value) * 16.dp.toPx()
    }, shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.inverseSurface) {
      val label = if (next == index + 2 && next <= count) "${index + 1}–$next" else "${index+1}"
      Text("$label / $count", Modifier.padding(horizontal = 14.dp, vertical = 6.dp), style = MaterialTheme.typography.labelMedium)
    }
  }
}
