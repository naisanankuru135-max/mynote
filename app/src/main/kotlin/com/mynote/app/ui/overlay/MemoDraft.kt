package com.mynote.app.ui.overlay

import android.app.KeyguardManager
import android.content.Context
import android.util.AtomicFile
import androidx.compose.ui.geometry.Offset
import java.io.*

internal typealias MemoLines=List<Pair<Long,List<Offset>>>

// Separate attempts so a locked-screen session can never replace an older draft.
internal class MemoDraft(ctx:Context,kind:String) {
  private val folder=File(ctx.noBackupFilesDir,"drafts/$kind")
  private val lock=ctx.getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager
  private var path=File(folder,java.util.UUID.randomUUID().toString()+".ink")
  fun recover():MemoLines {
    if(lock.isDeviceLocked) return emptyList()
    for(file in folder.listFiles().orEmpty().filter { it.extension=="ink" }.sortedBy { it.lastModified() }) {
      val value=runCatching {
        AtomicFile(file).openRead().buffered().let { DataInputStream(it) }.use { input ->
          var remaining=2000000
          List(input.readInt().also { require(it in 1..100000) }) {
            input.readLong() to List(input.readInt().also { require(it in 1..remaining); remaining-=it }) {
              Offset(input.readFloat(),input.readFloat())
            }
          }
        }
      }.getOrNull() ?: continue
      if(lock.isDeviceLocked) return emptyList()
      path=file
      return value
    }
    return emptyList()
  }
  fun store(lines:MemoLines)=runCatching {
    folder.mkdirs()
    val atom=AtomicFile(path)
    val stream=atom.startWrite()
    try {
      val out=DataOutputStream(stream.buffered())
      out.writeInt(lines.size)
      lines.forEach { (color,points) ->
        out.writeLong(color)
        out.writeInt(points.size)
        points.forEach { out.writeFloat(it.x);out.writeFloat(it.y) }
      }
      out.flush()
      atom.finishWrite(stream)
    } catch(e:Exception) { atom.failWrite(stream);throw e }
  }
  fun clear()=AtomicFile(path).delete()
}
