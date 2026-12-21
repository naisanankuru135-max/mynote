package com.mynote.app

import com.mynote.app.data.StorageTree
import com.mynote.app.data.maintenanceName
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.*
import java.util.UUID

class FolderLabTest {
  @get:Rule val tmp = TemporaryFolder()
  @Test fun offlineReturnAfterColdStorage() = runBlocking {
    val directory = System.getenv("MYNOTE_DRIVE_LAB_ROOT")?.let {
      File(it,"000-MyNote-696-"+UUID.randomUUID()).apply { check(mkdir()); println(name) }
    } ?: tmp.newFolder()
    val created = mutableSetOf<String>()
    val drive = object : StorageTree {
      override fun names() = checkNotNull(directory.list()).toSet()
      override fun read(name: String) = File(directory,name).inputStream()
      override fun size(name: String) = File(directory,name).length()
      override fun create(name: String, write: (OutputStream) -> Unit) {
        val target = File(directory,name)
        check(target.parentFile == directory && target.createNewFile())
        created.add(name)
        target.outputStream().use(write)
      }
      override fun removeOriginal(name: String) {
        check(name in created && maintenanceName(name))
        check(File(directory,name).delete())
      }
    }
    maintenanceLab(tmp.newFolder(),drive,::println)
  }
}
