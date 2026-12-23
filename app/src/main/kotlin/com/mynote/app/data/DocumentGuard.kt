package com.mynote.app.data

import java.io.File
import java.io.IOException
import kotlinx.serialization.json.*
import kotlinx.serialization.encodeToString

internal fun component(name:String):String {
  require(safeVaultName(name)) { "無効な保存名があります。元のデータは変更しません" }
  return name
}

internal fun File.within(vararg names:String):File {
  var base=canonicalFile
  names.forEach { name ->
    val child=File(base,component(name))
    require(child.canonicalFile==child.absoluteFile) { "保存先を確認できません" }
    base=child
  }
  // Keep the caller's spelling after checking each component. Android can
  // expose /data/user/0 and /data/data aliases for the same private directory.
  // InkTail and LayerDelta require the same lexical root for relative keys.
  return names.fold(this) { parent,name -> File(parent,name) }
}

internal fun NotebookDocument.checkedDocument(expected:String?=null):NotebookDocument {
  component(meta.id)
  require(expected==null || meta.id==expected)
  meta.coverImageFileName?.takeIf(String::isNotBlank)?.let(::component)
  audioClips.forEach { component(it.fileName) }
  for(page in pages+deletedPages) {
    component(page.id)
    page.layers.forEach { component(it.id) }
    page.pdfSourceFileName?.takeIf(String::isNotBlank)?.let { component(it) }
  }
  return this
}

internal fun validateIncoming(dir:File,doc:NotebookDocument) {
  doc.checkedDocument()
  for(page in doc.pages+doc.deletedPages) {
    val file=dir.within("pages",page.id,"objects.json")
    if(file.isFile) {
      val obj=vaultJson.decodeFromString<PageObjects>(file.readText())
      (obj.images.map { it.fileName } + obj.backgroundDecors.mapNotNull { it.fileName })
        .filter(String::isNotBlank).forEach(::component)
    }
  }
}

internal class SaveConflict:IOException("ほかの画面の変更を保護しました。保存できなかった版は端末に退避しました")

// Use the editor's last submitted snapshot as its base. Never replace a field
// that changed elsewhere unless both writes agree. Preserve concurrent appends.
internal fun mergeEditor(base:NotebookDocument,live:NotebookDocument,edit:NotebookDocument):NotebookDocument {
  require(base.meta.id==live.meta.id && live.meta.id==edit.meta.id)
  if(base==live) return edit
  fun <T> choose(before:T,current:T,requested:T):T=when {
    requested==before -> current
    current==before || current==requested -> requested
    else -> throw SaveConflict()
  }
  fun <T> mergeList(before:List<T>,current:List<T>,requested:List<T>,id:(T)->String):List<T> {
    if(before==current || before==requested || current==requested) return choose(before,current,requested)
    val ids=before.map(id).toSet()
    val commonOrder=choose(before.map(id),current.map(id).filter { it in ids },requested.map(id).filter { it in ids })
    val old=before.associateBy(id)
    val now=current.associateBy(id)
    val next=requested.associateBy(id)
    val result=(old.keys+now.keys+next.keys).associateWith { choose(old[it],now[it],next[it]) }
    val order=when {
      requested.map(id)==before.map(id) -> current.map(id)
      current.map(id)==before.map(id) -> requested.map(id)
      else -> commonOrder+(requested.map(id)+current.map(id)).filterNot { it in ids }.distinct()
    }
    return order.mapNotNull { result[it] }
  }
  fun meta(doc:NotebookDocument)=vaultJson.encodeToJsonElement(doc.meta).jsonObject
  val a=meta(base); val b=meta(live); val c=meta(edit)
  val merged=buildJsonObject {
    for(key in a.keys+b.keys+c.keys) {
      val value=when(key) {
        "updatedAtMs","driveSyncedAtMs","pageIds","isLocked","deletedAtMs" -> b[key]
        "lastViewedPageIndex","lastZoom","lastCenterX","lastCenterY","lastScrollYDp" -> c[key]
        else -> choose(a[key],b[key],c[key])
      }
      if(value!=null) put(key,value)
    }
  }
  return edit.copy(meta=vaultJson.decodeFromJsonElement<NotebookMeta>(merged),
    pages=mergeList(base.pages,live.pages,edit.pages){it.id},
    deletedPages=mergeList(base.deletedPages,live.deletedPages,edit.deletedPages){it.id},
    audioClips=mergeList(base.audioClips,live.audioClips,edit.audioClips){it.id},
    bookmarks=choose(base.bookmarks,live.bookmarks,edit.bookmarks),
    documentBlocks=choose(base.documentBlocks,live.documentBlocks,edit.documentBlocks),
    mindMapNodes=choose(base.mindMapNodes,live.mindMapNodes,edit.mindMapNodes))
}
