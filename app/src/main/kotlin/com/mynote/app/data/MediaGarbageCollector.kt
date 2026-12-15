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
  ): Set<String> = collectReferencedMediaNames(document, pageObjectsList.asSequence(), presets)

  internal fun collectReferencedMediaNames(
    document: NotebookDocument,
    pageObjectsList: Sequence<PageObjects>,
    presets: List<PaperStylePreset>,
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

  /**
   * Prunes stale `*.tmp` crash leftovers inside [rootDir] and expired export files
   * older than [exportMaxAgeMs] inside [cacheDir]/exports (Ticket N-11).
   */
  fun pruneWorkspaceGarbage(
    rootDir: File,
    cacheDir: File? = null,
    nowMs: Long = System.currentTimeMillis(),
    tmpMinAgeMs: Long = 3_600_000L,
    exportMaxAgeMs: Long = 86_400_000L,
  ): Int {
    var deleted = 0
    if (rootDir.exists()) {
      rootDir.walkTopDown().forEach { f ->
        if (f.isFile && f.name.endsWith(".tmp") && (nowMs - f.lastModified()) >= tmpMinAgeMs) {
          if (runCatching { f.delete() }.getOrDefault(false)) deleted++
        }
      }
    }
    val exportsDir = cacheDir?.let { File(it, "exports") }
    if (exportsDir != null && exportsDir.exists() && exportsDir.isDirectory) {
      exportsDir.listFiles()?.forEach { f ->
        if (f.isFile && (nowMs - f.lastModified()) >= exportMaxAgeMs) {
          if (runCatching { f.delete() }.getOrDefault(false)) deleted++
        }
      }
    }
    return deleted
  }
}
