package com.mynote.app.ui.editor

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.changedToDownIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.ink.authoring.compose.InProgressStrokes
import androidx.ink.brush.Brush
import androidx.ink.strokes.Stroke

// Ink 1.0.0 InProgressShapes.kt:286 requires an ID recorded on Press before
// changedToDown() can start a stroke. A newly attached canvas can see a
// pressed change on Move/Enter. Consume only that transition before Ink's
// Main pass. No per-gesture state, so the next real down works immediately.
internal fun guardInkStarts(type: PointerEventType, changes: List<PointerInputChange>) {
  if (type == PointerEventType.Press) return
  for (i in changes.indices) {
    val change = changes[i]
    if (change.changedToDownIgnoreConsumed()) change.consume()
  }
}

@Composable
internal fun GuardedInk(
  defaultBrush: Brush?,
  nextBrush: () -> Brush?,
  pointerEventToWorldTransform: Matrix,
  strokeToWorldTransform: Matrix,
  onStrokesFinished: (List<Stroke>) -> Unit,
) {
  Box(Modifier.fillMaxSize().pointerInput(Unit) {
    awaitPointerEventScope {
      while (true) {
        val event = awaitPointerEvent(PointerEventPass.Initial)
        guardInkStarts(event.type, event.changes)
      }
    }
  }) {
    InProgressStrokes(
      defaultBrush = defaultBrush,
      nextBrush = nextBrush,
      pointerEventToWorldTransform = pointerEventToWorldTransform,
      strokeToWorldTransform = strokeToWorldTransform,
      onStrokesFinished = onStrokesFinished,
    )
  }
}
