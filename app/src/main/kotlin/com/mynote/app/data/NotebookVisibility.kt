package com.mynote.app.data

/** Only the normal folder view can offer to unlock a private notebook or folder. */
internal fun NotebookMeta.canPreview(parents: Map<String, NotebookFolder>): Boolean {
  if (isLocked || deletedAtMs != null) return false
  var next = folderId
  var remaining = parents.size
  while (next != null) {
    val folder = parents[next] ?: return false
    if (folder.isLocked || remaining-- <= 0) return false
    next = folder.parentId
  }
  return true
}
