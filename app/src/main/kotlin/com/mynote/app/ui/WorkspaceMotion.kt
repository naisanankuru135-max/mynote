package com.mynote.app.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer

internal const val WORKSPACE_MOTION_MS = 135

// Animate the incoming content only. A second editor or PDF tree must never
// be retained for a transition. Respect the system duration scale and E-Ink.
@Composable
internal fun Modifier.workspaceEntrance(page: Any, eink: Boolean): Modifier {
  if (eink) return this
  val progress = remember { Animatable(1f) }
  var previous by remember { mutableStateOf(page) }
  LaunchedEffect(page) {
    if (page != previous) {
      previous = page
      progress.snapTo(.65f)
      progress.animateTo(1f, tween(WORKSPACE_MOTION_MS))
    }
  }
  return if (progress.value == 1f) this else graphicsLayer {
    alpha = progress.value
    translationY = (1 - progress.value) * 12f * density
  }
}
