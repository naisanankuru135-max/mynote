package com.mynote.app.data

import android.content.ContentResolver
import android.net.Uri
import android.provider.DocumentsContract as Docs
import android.provider.DocumentsContract.Document
import java.io.*

internal class SafSyncTree(private val resolver: ContentResolver, private val tree: Uri,
  private val guard: () -> Unit, private val refresh: Boolean = true) : StorageTree {
  private val id = Docs.getTreeDocumentId(tree)
  private val root = Docs.buildDocumentUriUsingTree(tree,id)
  private val children = Docs.buildChildDocumentsUriUsingTree(tree,id)
  private val urls = mutableMapOf<String,Uri>()
  private val sizes = mutableMapOf<String,Long>()
  private val initialIds = mutableMapOf<String,Uri>()
  override fun size(name: String) = sizes[name]

  override fun removeOriginal(name: String) {
    guard()
    vaultCheck(commitName.matches(name) || Regex("mn694-[a-f0-9]{32}\\.part").matches(name))
    val uri = urls.getValue(name)
    vaultCheck(initialIds[name] == uri,"保存先でファイルが変わりました。整理を停止しました")
    val info = arrayOf(Document.COLUMN_DISPLAY_NAME,Document.COLUMN_MIME_TYPE,Document.COLUMN_FLAGS)
    resolver.query(uri,info,null,null,null)?.use {
      vaultCheck(it.moveToFirst() && it.getString(0) == name && it.getString(1) != Document.MIME_TYPE_DIR &&
        it.getInt(2) and Document.FLAG_SUPPORTS_DELETE != 0,"整理は保留中です。保存先の削除権限を確認してください")
    } ?: throw VaultProblem(waiting)
    vaultCheck(Docs.deleteDocument(resolver,uri),waiting)
    urls.remove(name)
    sizes.remove(name)
  }
  private val waiting = "フォルダの読み込み待ちです。接続を確認し、少し待って再試行してください"

  fun title(): String = resolver.query(root,arrayOf(Document.COLUMN_DISPLAY_NAME,Document.COLUMN_FLAGS),null,null,null)?.use {
    vaultCheck(it.moveToFirst(),waiting)
    vaultCheck(it.getInt(1) and Document.FLAG_DIR_SUPPORTS_CREATE != 0,"書き込める専用フォルダを選んでください")
    it.getString(0)?.takeIf(String::isNotBlank) ?: "MyNote"
  } ?: throw VaultProblem(waiting)

  override fun names(): Set<String> {
    guard()
    if (refresh) for (uri in listOf(children,root)) {
      try { resolver.refresh(uri,null,null) } catch (_: IOException) {} catch (_: UnsupportedOperationException) {}
        catch (_: IllegalArgumentException) {}
    }
    repeat(12) {
      guard()
      resolver.query(children,arrayOf(Document.COLUMN_DISPLAY_NAME,Document.COLUMN_DOCUMENT_ID,Document.COLUMN_SIZE),null,null,null)?.use { cursor ->
        if (!cursor.extras.getBoolean(Docs.EXTRA_LOADING)) {
          vaultCheck(cursor.extras.getString(Docs.EXTRA_ERROR) == null,waiting)
          urls.clear()
          sizes.clear()
          while (cursor.moveToNext()) {
            guard()
            val name = cursor.getString(0) ?: throw VaultProblem(waiting)
            val uri = Docs.buildDocumentUriUsingTree(tree,cursor.getString(1))
            initialIds.putIfAbsent(name,uri)
            if (!cursor.isNull(2) && cursor.getLong(2) >= 0) sizes[name] = cursor.getLong(2)
            vaultCheck(urls.put(name,uri) == null,"同名のファイルがあります。同期先を確認してください")
          }
          return urls.keys.toSet()
        }
      }
      Thread.sleep(500)
    }
    throw VaultProblem(waiting)
  }

  override fun read(name: String): InputStream {
    repeat(4) {
      guard()
      try { resolver.openInputStream(urls.getValue(name))?.let { return it } }
      catch (_: FileNotFoundException) {}
      Thread.sleep(500)
    }
    throw VaultProblem(waiting)
  }

  override fun create(name: String, write: (OutputStream) -> Unit) {
    guard()
    vaultCheck(name !in urls)
    val uri = Docs.createDocument(resolver,root,"application/octet-stream",name) ?: throw VaultProblem(waiting)
    vaultCheck(uri !in urls.values)
    urls[name] = uri
    var count = 0L
    (resolver.openOutputStream(uri,"w") ?: throw VaultProblem(waiting)).use { out ->
      write(object : FilterOutputStream(out) {
        override fun write(b: Int) { out.write(b); count++ }
        override fun write(b: ByteArray, off: Int, len: Int) { out.write(b,off,len); count += len }
      })
    }
    sizes[name] = count
    resolver.query(uri,arrayOf(Document.COLUMN_DISPLAY_NAME),null,null,null)?.use {
      vaultCheck(it.moveToFirst() && it.getString(0) == name,"保存先がファイル名を変更しました。同期を中断しました")
    } ?: throw VaultProblem(waiting)
  }
}
