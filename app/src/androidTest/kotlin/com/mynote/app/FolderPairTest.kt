package com.mynote.app

import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.mynote.app.data.*
import java.io.*
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.encodeToString
import org.junit.Assume
import org.junit.Test
import org.junit.runner.RunWith

// Transport a disposable provider listing between two isolated emulator processes.
// The repositories, receipts and private merge bases never cross the device boundary.
@RunWith(AndroidJUnit4::class)
class FolderPairTest {
  @Test fun offlineAcrossDevices() = runBlocking {
    val phase = InstrumentationRegistry.getArguments().getString("folderPhase")
    Assume.assumeNotNull(phase)
    val c = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext
    val root = File(c.filesDir,"folder-pair-696").apply { mkdirs() }
    val prefs = c.getSharedPreferences("folder-pair-696",0)
    val device = when (phase) {
      "edit","return" -> "tablet"
      "verify" -> "witness"
      else -> "phone"
    }
    val repo = FileNotebookRepository(File(root,device))
    repo.refreshNotebooks()
    val files = linkedMapOf<String,ByteArray>()
    if (phase != "seed") DataInputStream(File(c.cacheDir,"folder-in").inputStream().buffered()).use { input ->
      repeat(input.readInt()) {
        val key = input.readUTF()
        check(maintenanceName(key))
        files[key] = ByteArray(input.readInt()).also { input.readFully(it) }
      }
    }
    val tree = object : StorageTree {
      override fun names() = files.keys.toSet()
      override fun size(name: String) = files.getValue(name).size.toLong()
      override fun read(name: String) = files.getValue(name).inputStream()
      override fun create(name: String,write: (OutputStream)->Unit) {
        check(name !in files)
        files[name] = ByteArrayOutputStream().also(write).toByteArray()
      }
      override fun removeOriginal(name: String) { check(files.remove(name) != null) }
    }
    var clock = System.currentTimeMillis()
    suspend fun sync(): StorageUsage {
      FolderStorage(tree,File(root,"index-"+device),device,now={clock}).use { storage ->
        val vault = FolderVault(storage,File(root,device+".vault"),device)
        val anchor = prefs.getString(device,null)?.let { vaultJson.decodeFromString<VaultAnchor>(it) }
        val result = vault.sync(repo,anchor,prefs.getString(device+"-id",null))
        check(prefs.edit().putString(device,vaultJson.encodeToString(result.receipt.anchor))
          .putString(device+"-id",result.tag).commit())
        return storage.maintain(vault.coldHistory(result.tag),false) { key,time ->
          if (!prefs.contains(key)) check(prefs.edit().putLong(key,time).commit())
          prefs.getLong(key,-1)
        }
      }
    }
    suspend fun edit(text: String) {
      val book = repo.notebooks.first().single()
      repo.savePageObjects(book.id,book.pageIds.first(),PageObjects(textBoxes=listOf(TextBoxItem(x=1f,y=2f,text=text))))
    }
    val pdf = ByteArray(65536) { it.toByte() }
    when (phase) {
      "seed" -> {
        val item = repo.createNotebook("test",NotebookMode.PAGED,PaperTemplate.GRID,0xff000000)
        repo.getPdfFile(item.id).writeBytes(pdf)
        edit("first")
        sync()
      }
      "edit" -> { sync(); edit("offline") }
      "advance" -> {
        repeat(11) { edit("phone-"+it); sync() }
        clock += 180*DAY696
        check(sync().versions == 8)
      }
      "verify" -> { sync(); check(files.keys.any { it.endsWith(".read") }) }
      "prune" -> { clock += 189*DAY696; check(sync().removed == 24 && files.size == 4) }
      "return","check" -> {
        sync()
        val values = repo.notebooks.first().map {
          check(repo.getPdfFile(it.id).readBytes().contentEquals(pdf))
          repo.loadPageObjects(it.id,it.pageIds.first()).textBoxes.single().text
        }
        check(values.sorted() == listOf("offline","phone-10"))
      }
      else -> error("Unrecognized phase")
    }
    DataOutputStream(File(c.cacheDir,"folder-out").outputStream().buffered()).use { out ->
      out.writeInt(files.size)
      for ((key,bytes) in files) { out.writeUTF(key); out.writeInt(bytes.size); out.write(bytes) }
    }
  }
}
