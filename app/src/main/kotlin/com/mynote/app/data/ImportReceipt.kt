package com.mynote.app.data

import java.security.MessageDigest
import java.io.File

internal fun EmailToNoteManager.ParsedEmailMessage.receiptKey(): String {
  val hash = MessageDigest.getInstance("SHA-256")
  fun part(bytes: ByteArray) {
    hash.update(java.nio.ByteBuffer.allocate(4).putInt(bytes.size).array())
    hash.update(bytes)
  }
  listOf(subject,from,date,bodyText).forEach { part(it.toByteArray()) }
  listOf(pdfAttachments,imageAttachments).forEach { group ->
    part(group.size.toString().toByteArray())
    group.forEach { (name,data) -> part(name.toByteArray()); part(data) }
  }
  return hash.digest().vaultHex()
}

internal fun audioKey(file: File): String {
  require(file.length()>0) { "録音が空です" }
  val hash = MessageDigest.getInstance("SHA-256")
  file.inputStream().use { java.security.DigestInputStream(it, hash).copyTo(object:java.io.OutputStream(){
    override fun write(b:Int) {}
    override fun write(b:ByteArray,off:Int,len:Int) {}
  }) }
  return hash.digest().vaultHex()
}
