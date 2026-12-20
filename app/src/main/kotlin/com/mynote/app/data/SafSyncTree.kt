package com.mynote.app.data

import android.content.ContentResolver
import android.net.Uri
import android.provider.DocumentsContract as Docs
import android.provider.DocumentsContract.Document
import java.io.*

internal class SafSyncTree(private val resolver: ContentResolver, private val tree: Uri,
  private val guard: () -> Unit, private val refresh: Boolean = true) : SyncTree {
  private val id = Docs.getTreeDocumentId(tree)
  private val root = Docs.buildDocumentUriUsingTree(tree,id)
  private val children = Docs.buildChildDocumentsUriUsingTree(tree,id)
  private val urls = mutableMapOf<String,Uri>()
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
      resolver.query(children,arrayOf(Document.COLUMN_DISPLAY_NAME,Document.COLUMN_DOCUMENT_ID),null,null,null)?.use { cursor ->
        if (!cursor.extras.getBoolean(Docs.EXTRA_LOADING)) {
          vaultCheck(cursor.extras.getString(Docs.EXTRA_ERROR) == null,waiting)
          urls.clear()
          while (cursor.moveToNext()) {
            guard()
            val name = cursor.getString(0) ?: throw VaultProblem(waiting)
            val uri = Docs.buildDocumentUriUsingTree(tree,cursor.getString(1))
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
    (resolver.openOutputStream(uri,"w") ?: throw VaultProblem(waiting)).use(write)
    resolver.query(uri,arrayOf(Document.COLUMN_DISPLAY_NAME),null,null,null)?.use {
      vaultCheck(it.moveToFirst() && it.getString(0) == name,"保存先がファイル名を変更しました。同期を中断しました")
    } ?: throw VaultProblem(waiting)
  }
}
