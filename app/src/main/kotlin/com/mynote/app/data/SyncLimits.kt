package com.mynote.app.data

import java.io.OutputStream

internal fun indexNotice(bytes:Long):String = when {
  bytes>INDEX_LIMIT -> "履歴索引が16 MiBを超えるため整理を保留しました。古い端末の照合情報は残しています。"
  bytes>=INDEX_LIMIT*4/5 -> "履歴索引が上限の80%以上です。全端末を同期し、履歴付きコピーを作成してください"
  else -> ""
}

// Keep the wire format unchanged. Each generation keeps a compact table with
// fixed-width records. Only materialize an ID when its record is requested.
internal class RetiredIds private constructor(private val data:java.nio.ByteBuffer):AbstractList<String>() {
  override val size get()=data.capacity()/16
  override fun get(index:Int):String {
    if(index !in indices) throw IndexOutOfBoundsException()
    return buildString(32) {
      for(i in index*16 until index*16+16) {
        val b=data[i].toInt() and 255
        append(HEX[b ushr 4])
        append(HEX[b and 15])
      }
    }
  }
  override fun contains(element:String)=binarySearch(element)>=0
  companion object {
    private const val HEX="0123456789abcdef"
    fun verified(ids:List<String>,cache:java.io.File?=null):RetiredIds {
      val list=ids.sorted()
      val packed=ByteArray(list.size*16)
      for(i in list.indices) {
        val id=list[i]
        vaultCheck(id.length==32 && id.all {it in '0'..'9'||it in 'a'..'f'} && (i==0 || list[i-1]!=id),
          "旧世代の照合情報に不整合があります。元ファイルを保護しました")
        for(j in 0 until 16) packed[i*16+j]=(HEX.indexOf(id[j*2])*16+HEX.indexOf(id[j*2+1])).toByte()
      }
      // After validation, keep large generations in demand-paged, read-only
      // storage. Never rely on a cache file from a previous process.
      if(cache!=null && java.io.File.separatorChar=='/' && packed.size>=256*1024) {
        try {
          cache.mkdirs()
          val file=java.io.File.createTempFile("retired-",".idx",cache)
          try {
            file.writeBytes(packed)
            file.inputStream().use { input ->
              val map=input.channel.map(java.nio.channels.FileChannel.MapMode.READ_ONLY,0,packed.size.toLong())
              if(file.delete()) return RetiredIds(map)
            }
          } finally { file.delete() }
        } catch(_:java.io.IOException) { /* Low space: retain the verified table in memory. */ }
      }
      return RetiredIds(java.nio.ByteBuffer.wrap(packed))
    }
  }
}

internal class IndexOverflow:java.io.IOException()
internal class BoundedIndex:OutputStream() {
  private val out=java.io.ByteArrayOutputStream()
  override fun write(b:Int) {
    if(out.size()>=INDEX_LIMIT) throw IndexOverflow()
    out.write(b)
  }
  override fun write(b:ByteArray,off:Int,len:Int) {
    if(len>INDEX_LIMIT-out.size()) throw IndexOverflow()
    out.write(b,off,len)
  }
  fun bytes()=out.toByteArray()
}
