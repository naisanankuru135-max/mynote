package com.mynote.app.ui.editor

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect

// Only a visibility change should trigger composition, not every pen sample.
// Both bounds and pointer are in root pixels, including split and secondary pages.
internal class WritingRail(private val margin: Float) {
  private var area: Rect? = null
  private var point: Offset? = null
  var covered by mutableStateOf(false)
    private set

  fun place(bounds: Rect) {
    area = bounds.inflate(margin)
    move(point)
  }

  fun move(position: Offset?) {
    point = position
    covered = position != null && area?.contains(position) == true
  }

  fun clear() {
    area = null
    move(null)
  }
}
