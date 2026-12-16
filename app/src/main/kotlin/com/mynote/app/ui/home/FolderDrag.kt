package com.mynote.app.ui.home

import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.zIndex
import com.mynote.app.data.NotebookFolder
import com.mynote.app.ui.editor.reordered

// Only the folder badge starts a drag. The title still scrolls the grid,
// opens on tap and retains the existing long-press menu.
@Composable
internal fun FolderDrag(
  grid: LazyGridState, siblings: List<NotebookFolder>, folder: NotebookFolder,
  commit: ((List<String>) -> Unit)?, content: @Composable (Modifier) -> Unit,
) {
  val ids = remember(siblings) { siblings.map { it.id } }
  val save by rememberUpdatedState(commit)
  var delta by remember(ids) { mutableStateOf(Offset.Zero) }
  val handle = if (commit == null || ids.size < 2) Modifier else Modifier
    .testTag("drag_folder_${folder.id}")
    .pointerInput(ids, folder.id, grid) {
      detectDragGestures(onDragEnd = {
        val visible = grid.layoutInfo.visibleItemsInfo
        val source = visible.find { it.key == "folder_${folder.id}" }
        if (source != null) {
          val x = source.offset.x + source.size.width / 2f + delta.x
          val y = source.offset.y + source.size.height / 2f + delta.y
          val dest = visible.find {
            x >= it.offset.x && x < it.offset.x + it.size.width &&
              y >= it.offset.y && y < it.offset.y + it.size.height
          }
          val index = ids.indexOfFirst { dest?.key == "folder_$it" }
          if (index >= 0 && ids[index] != folder.id) save?.invoke(reordered(ids, ids.indexOf(folder.id), index))
        }
        delta = Offset.Zero
      }, onDragCancel = { delta = Offset.Zero }) { change, amount ->
        change.consume()
        delta += amount
      }
    }
  Box(Modifier.zIndex(if (delta == Offset.Zero) 0f else 1f).graphicsLayer {
    translationX = delta.x
    translationY = delta.y
    alpha = if (delta == Offset.Zero) 1f else .84f
  }) { content(handle) }
}
