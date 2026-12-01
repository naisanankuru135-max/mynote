package com.mynote.app.data

import java.io.File

/**
 * Deletes unreferenced image/audio files inside a notebook's `media/` and `audio/`
 * subdirectories while preserving files still referenced by pages, deleted pages,
 * notebook cover images, or My Paper style presets.
 */
object MediaGarbageCollector {

  fun collectReferencedMediaNames(
    document: NotebookDocument,
    pageObjectsList: List<PageObjects>,
    presets: List<PaperStylePreset> = emptyList(),
  ): Set<String> {
    val refs = LinkedHashSet<String>()
    document.meta.coverImageFileName?.takeIf { it.isNotBlank() }?.let { refs.add(File(it).name) }
    for (p in document.pages) {
      p.pdfSourceFileName?.takeIf { it.isNotBlank() }?.let { refs.add(File(it).name) }
    }
    for (dp in document.deletedPages) {
      dp.pdfSourceFileName?.takeIf { it.isNotBlank() }?.let { refs.add(File(it).name) }
    }
    for (objs in pageObjectsList) {
      for (img in objs.images) {
        if (img.fileName.isNotBlank()) refs.add(File(img.fileName).name)
      }
      for (decor in objs.backgroundDecors) {
        decor.fileName?.takeIf { it.isNotBlank() }?.let { refs.add(File(it).name) }
      }
    }
    for (preset in presets) {
      for (decor in preset.backgroundDecors) {
        decor.fileName?.takeIf { it.isNotBlank() }?.let { refs.add(File(it).name) }
      }
    }
    return refs
  }

  fun collectReferencedAudioNames(document: NotebookDocument): Set<String> =
    document.audioClips.mapNotNull { clip -> clip.fileName.takeIf { it.isNotBlank() }?.let { File(it).name } }.toSet()

  fun pruneDirectory(
    dir: File,
    referencedFileNames: Set<String>,
    nowMs: Long = System.currentTimeMillis(),
    minAgeMs: Long = 60_000L,
  ): Int {
    if (!dir.exists() || !dir.isDirectory) return 0
    var deleted = 0
    val children = dir.listFiles() ?: return 0
    for (file in children) {
      if (!file.isFile) continue
      if (file.name in referencedFileNames) continue
      if (minAgeMs > 0L && (nowMs - file.lastModified()) < minAgeMs) continue
      if (runCatching { file.delete() }.getOrDefault(false)) {
        deleted++
      }
    }
    return deleted
  }
}
