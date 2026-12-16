package com.mynote.app.ui.editor

import com.mynote.app.data.DocumentBlock
import com.mynote.app.data.LayerMeta
import com.mynote.app.data.PageMargin
import com.mynote.app.data.PageMeta
import com.mynote.app.data.PageObjects
import com.mynote.app.data.TimedStroke

/**
 * Full-page Undo/Redo snapshot capturing all layer strokes, structured objects,
 * page metadata (template, background, rotation, margins), and optional document blocks
 * so multi-layer, page style, and document actions can be cleanly undone and redone.
 */
data class PageUndoSnapshot(
  val pageId: String,
  val activeLayerId: String,
  val layers: List<LayerMeta>,
  val layerStrokes: Map<String, List<TimedStroke>>,
  val pageObjects: PageObjects,
  val pageMargin: PageMargin,
  val pageMeta: PageMeta? = null,
  val documentBlocks: List<DocumentBlock>? = null,
  val companionInk: Pair<String, Map<String, List<TimedStroke>>>? = null,
)

data class DeletedLayerBackup(
  val pageId: String,
  val layer: LayerMeta,
  val strokes: List<TimedStroke>,
)

/**
 * Encapsulates bounded Undo/Redo history and deleted-layer recovery for [EditorViewModel].
 */
class EditorHistoryManager(private val maxHistorySize: Int = 50) {
  private val history = mutableListOf<PageUndoSnapshot>()
  private var historyIndex = -1

  var lastDeletedLayer: DeletedLayerBackup? = null

  val canUndo: Boolean get() = historyIndex > 0
  val canRedo: Boolean get() = historyIndex < history.size - 1
  val canRestoreLayer: Boolean get() = lastDeletedLayer != null

  fun describe(delta: Int): String {
    val a = current() ?: return ""
    val b = history.getOrNull(historyIndex + delta) ?: return ""
    return when {
      a.pageMeta?.rotationDegrees != b.pageMeta?.rotationDegrees -> "ページの回転"
      a.documentBlocks !== b.documentBlocks && a.documentBlocks != null -> "文書の編集"
      a.layers != b.layers -> "レイヤーの編集"
      a.pageMargin != b.pageMargin -> "ページ余白"
      a.pageObjects !== b.pageObjects -> "ページ上の要素"
      a.pageMeta !== b.pageMeta -> "用紙の変更"
      else -> "手書きの編集"
    }
  }

  fun current(): PageUndoSnapshot? = history.getOrNull(historyIndex)

  fun attachCompanion(pageId: String, strokes: Map<String, List<TimedStroke>>) {
    val current = current() ?: return
    history[historyIndex] = current.copy(companionInk = pageId to strokes)
  }

  fun reset(snapshot: PageUndoSnapshot) {
    history.clear()
    history.add(snapshot)
    historyIndex = 0
  }

  fun push(snapshot: PageUndoSnapshot) {
    if (historyIndex < history.size - 1) {
      history.subList(historyIndex + 1, history.size).clear()
    }
    history.add(snapshot)
    historyIndex++
    while (history.size > maxHistorySize) {
      history.removeAt(0)
      historyIndex--
    }
  }

  fun undo(): PageUndoSnapshot? {
    if (!canUndo) return null
    historyIndex--
    return history[historyIndex]
  }

  fun redo(): PageUndoSnapshot? {
    if (!canRedo) return null
    historyIndex++
    return history[historyIndex]
  }
}
