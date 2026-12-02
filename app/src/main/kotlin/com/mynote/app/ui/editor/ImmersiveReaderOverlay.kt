package com.mynote.app.ui.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.mynote.app.data.ImmersiveReaderState

/**
 * Ticket G-36: Line-focus TTS Immersive Reader bar for reading PDF text, TextBoxes,
 * and recognized handwriting aloud with live active-line highlighting.
 */
@Composable
fun ImmersiveReaderOverlay(
  state: ImmersiveReaderState,
  onPlayPause: () -> Unit,
  onPrev: () -> Unit,
  onNext: () -> Unit,
  onSelectLine: (Int) -> Unit,
  onSetRate: (Float) -> Unit,
  onClose: () -> Unit,
  modifier: Modifier = Modifier,
) {
  if (!state.isActive) return

  Surface(
    shape = RoundedCornerShape(16.dp),
    tonalElevation = 8.dp,
    shadowElevation = 10.dp,
    modifier = modifier
      .fillMaxWidth()
      .padding(horizontal = 16.dp, vertical = 10.dp),
  ) {
    Column(
      modifier = Modifier.padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Default.RecordVoiceOver, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.width(8.dp))
        Text(
          "イマーシブ読み上げ (${state.currentLineIndex + 1}/${state.lines.size.coerceAtLeast(1)})",
          style = MaterialTheme.typography.titleSmall,
          fontWeight = FontWeight.Bold,
          modifier = Modifier.weight(1f),
        )
        IconButton(onClick = onPrev, modifier = Modifier.size(32.dp)) {
          Icon(Icons.Default.SkipPrevious, contentDescription = "前の文")
        }
        IconButton(onClick = onPlayPause, modifier = Modifier.size(36.dp)) {
          Icon(if (state.isSpeaking) Icons.Default.Pause else Icons.Default.PlayArrow, contentDescription = "再生/一時停止")
        }
        IconButton(onClick = onNext, modifier = Modifier.size(32.dp)) {
          Icon(Icons.Default.SkipNext, contentDescription = "次の文")
        }
        IconButton(onClick = onClose, modifier = Modifier.size(32.dp)) {
          Icon(Icons.Default.Close, contentDescription = "閉じる")
        }
      }

      Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        listOf(0.8f, 1.0f, 1.25f, 1.5f).forEach { r ->
          FilterChip(
            selected = kotlin.math.abs(state.speechRate - r) < 0.05f,
            onClick = { onSetRate(r) },
            label = { Text("${r}x") },
          )
        }
      }

      LazyColumn(
        modifier = Modifier
          .fillMaxWidth()
          .heightIn(max = 170.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        if (state.lines.isEmpty()) {
          item {
            Text("このページに読み上げ可能なテキストが見つかりませんでした。", style = MaterialTheme.typography.bodySmall)
          }
        }
        itemsIndexed(state.lines) { idx, line ->
          val active = idx == state.currentLineIndex
          Text(
            text = line,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
            color = if (active) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f),
            modifier = Modifier
              .fillMaxWidth()
              .background(
                if (active) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
                RoundedCornerShape(8.dp),
              )
              .clickable { onSelectLine(idx) }
              .padding(horizontal = 10.dp, vertical = 6.dp),
          )
        }
      }
    }
  }
}
