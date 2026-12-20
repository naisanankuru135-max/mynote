package com.mynote.app

import android.app.job.JobScheduler
import android.content.ContentValues
import android.content.Context
import android.os.ParcelFileDescriptor
import android.provider.MediaStore
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.mynote.app.data.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.UUID

// Only run on disposable CI devices. The workflow transports bytes between provider
// instances. No Activity is created and no sync method is invoked directly.
@RunWith(AndroidJUnit4::class)
class BackgroundFileTest {
  @Test fun exchange() = runBlocking {
    val phase = InstrumentationRegistry.getArguments().getString("fileRole")
    assumeTrue(phase in setOf("phoneWrite","tabletRead","phoneRead","tabletAck"))
    val inst = InstrumentationRegistry.getInstrumentation()
    val c = inst.targetContext.applicationContext
    val repo = FileNotebookRepository.getInstance(c)
    repo.refreshNotebooks()
    val create = phase == "phoneWrite"
    if (create || phase == "tabletRead") {
      check(repo.notebooks.first().isEmpty())
      val meta = repo.createNotebook(if (create) "phone" else "tablet",NotebookMode.PAGED,PaperTemplate.GRID,0xff000000L)
      if (create) {
        val pdf = android.graphics.pdf.PdfDocument()
        try {
          val page = pdf.startPage(android.graphics.pdf.PdfDocument.PageInfo.Builder(210,297,1).create())
          page.canvas.drawText("MyNote",8f,30f,android.graphics.Paint())
          pdf.finishPage(page)
          repo.getPdfFile(meta.id).outputStream().use { pdf.writeTo(it) }
        } finally { pdf.close() }
      }
    }
    val resolver = c.contentResolver
    val scheduler = requireNotNull(c.getSystemService(JobScheduler::class.java))
    val uri = requireNotNull(resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI,ContentValues().apply {
      put(MediaStore.MediaColumns.DISPLAY_NAME,"exchange-" + UUID.randomUUID() + ".mynote")
      put(MediaStore.MediaColumns.MIME_TYPE,"application/octet-stream")
    }))
    try {
      if (!create) resolver.openOutputStream(uri)!!.use { out ->
        File(c.cacheDir,"incoming").inputStream().use { it.copyTo(out) }
      }
      val p = c.getSharedPreferences("one_file_v1",0)
      val before = p.getLong("last",0)
      check(p.edit().putString("uri",uri.toString()).putBoolean("auto",true).putBoolean("create",create).commit())
      SingleFileSync.schedule(c,true)
      check(scheduler.getPendingJob(6802)?.intervalMillis == 900000L)
      val command = inst.uiAutomation.executeShellCommand("cmd jobscheduler run -f com.mynote.app 6802")
      val log = ParcelFileDescriptor.AutoCloseInputStream(command).bufferedReader().use { it.readText() }
      val ok = withTimeoutOrNull(40000) {
        while (p.getLong("last",0) <= before || SingleFileSync.status.value.busy) delay(200)
        true
      }
      check(ok == true) { log + SingleFileSync.status.value.toString() }
      val names = repo.notebooks.first().map { it.title }.sorted()
      check(names == if (create) listOf("phone") else listOf("phone","tablet")) { names.toString() }
      val attachment = repo.getPdfFile(repo.notebooks.first().single { it.title == "phone" }.id)
      check(attachment.readBytes().decodeToString(0,5) == "%PDF-")
      check(p.getInt("format",0) == 2)
      check(p.getBoolean("awaiting",false) == (create || phase == "tabletRead"))
      if (phase == "phoneRead" || phase == "tabletAck") check(p.getString("delivery","")!!.contains("受信済み"))
      resolver.openInputStream(uri)!!.use { input ->
        File(c.cacheDir,"outgoing").outputStream().use { input.copyTo(it) }
      }
      val exported = File(c.cacheDir,"outgoing").readBytes().toString(Charsets.ISO_8859_1)
      check(exported.startsWith("MYNOTE-SYNC\n") && !exported.contains("%PDF-"))
      Unit
    } finally {
      scheduler.cancelAll()
      resolver.delete(uri,null,null)
    }
  }
}
