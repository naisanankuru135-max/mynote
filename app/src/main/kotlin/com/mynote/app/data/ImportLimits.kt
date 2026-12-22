package com.mynote.app.data

import java.io.*
import kotlinx.coroutines.*


internal fun InputStream.limitedBytes(max:Int,check:()->Unit={}):ByteArray {
  val out=ByteArrayOutputStream()
  val buf=ByteArray(16384)
  while(true){
    check()
    val n=read(buf)
    if(n<0) break
    require(out.size()+n<=max){"ファイルの展開上限を超えました。資料を分けてください"}
    out.write(buf,0,n)
  }
  return out.toByteArray()
}
internal suspend fun InputStream.transferLimited(out:OutputStream,max:Long) {
  var total=0L
  val buffer=ByteArray(32768)
  while(true) {
    currentCoroutineContext().ensureActive()
    val n=read(buffer)
    if(n<0)break
    total+=n
    require(total<=max){"受信上限を超えました"}
    out.write(buffer,0,n)
  }
}
