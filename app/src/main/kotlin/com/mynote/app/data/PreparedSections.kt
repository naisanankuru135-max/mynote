package com.mynote.app.data

import java.io.*
import kotlinx.coroutines.*
import kotlinx.serialization.json.Json
import kotlinx.serialization.encodeToString

// One private snapshot per preview. Skip earlier sections without decoding them.
internal suspend fun stageSections(dir:File,sections:List<OfficeAndEpubConverter.ExtractedSection>):File {
  val file=File.createTempFile("sections_",".tmp",dir)
  try {
    DataOutputStream(file.outputStream().buffered()).use { out ->
      out.writeInt(sections.size)
      for(s in sections){
        currentCoroutineContext().ensureActive()
        val bytes=Json.encodeToString(listOf(s.heading)+s.bodyParagraphs).toByteArray()
        out.writeInt(bytes.size)
        out.write(bytes)
      }
    }
    return file
  } catch(t:Throwable){file.delete();throw t}
}

internal suspend fun readSections(file:File,first:Int):List<OfficeAndEpubConverter.ExtractedSection> =
  DataInputStream(file.inputStream().buffered()).use { input ->
    val count=input.readInt()
    require(first in 1..count)
    buildList {
      for(i in 1..count){
        currentCoroutineContext().ensureActive()
        val size=input.readInt()
        require(size in 1..(48*1024*1024))
        if(i<first)require(input.skipBytes(size)==size) else {
          val bytes=ByteArray(size)
          input.readFully(bytes)
          val strings=Json.decodeFromString<List<String>>(String(bytes,Charsets.UTF_8))
          add(OfficeAndEpubConverter.ExtractedSection(strings.first(),strings.drop(1)))
        }
      }
    }
  }
