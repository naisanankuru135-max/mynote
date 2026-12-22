package com.mynote.app.data

import java.io.File
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString

/** Attachment references only. Never decode ink, bitmaps or audio during collection. */
@Serializable
internal data class RecoveryAssets(
  val media:Set<String> = emptySet(), val audio:Set<String> = emptySet(), val pdf:Set<String> = emptySet()
) {
  fun files(book:File):List<File> {
    fun path(dir:File,name:String):File {
      require(name.isNotBlank() && name!="." && name!=".." && '/' !in name && '\\' !in name)
      return File(dir,name)
    }
    return media.map { name ->
      path(File(book,"media"),name).takeIf {it.isFile} ?: path(File(book.parentFile?.parentFile,"shared_presets"),name)
    } + audio.map {path(File(book,"audio"),it)} + pdf.map {name->
      path(book,name).takeIf {it.isFile} ?: path(File(book,"pdf_sources"),name)
    }
  }

  fun missing(book:File)=files(book).filterNot {it.isFile && it.length()>0}.map {it.name}
  fun verify(book:File) {
    val absent=missing(book)
    check(absent.isEmpty()) {"添付が不足しています。元のノートは変更していません　"+absent.joinToString(limit=4)}
  }
  companion object {
    fun read(folder:File, doc:NotebookDocument):RecoveryAssets {
      val images=linkedSetOf<String>()
      val pdf=linkedSetOf<String>()
      doc.meta.coverImageFileName?.takeIf {it.isNotBlank()}?.let {images+=it}
      for(page in doc.pages+doc.deletedPages) {
        require(page.id.isNotBlank() && page.id!=".." && '/' !in page.id && '\\' !in page.id)
        val file=File(folder,"pages/${page.id}/objects.json")
        if(file.isFile) {
          val obj=vaultJson.decodeFromString<PageObjects>(file.readText())
          images.addAll(obj.images.map {it.fileName}.filter {it.isNotBlank()})
          images.addAll(obj.backgroundDecors.mapNotNull {it.fileName}.filter {it.isNotBlank()})
        }
        if(page.pdfPageIndex!=null) pdf+=page.pdfSourceFileName ?: "source.pdf"
      }
      return RecoveryAssets(images,MediaGarbageCollector.collectReferencedAudioNames(doc),pdf)
    }
    fun retained(book:File):RecoveryAssets {
      val root=SnapshotHistoryManager.snapshotsDir(book)
      if(!root.exists()) return RecoveryAssets()
      val images=hashSetOf<String>()
      val sounds=hashSetOf<String>()
      for(dir in checkNotNull(root.listFiles()).filter { it.isDirectory }) {
        val refs=SnapshotHistoryManager.references(dir)
        images.addAll(refs.media)
        sounds.addAll(refs.audio)
      }
      return RecoveryAssets(images,sounds)
    }
  }
}
