package com.mynote.app

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.mynote.app.data.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import org.junit.*
import org.junit.runner.RunWith
import java.io.File

// For two disposable emulator installs. Only the address is translated by the test bridge.
// The pairing secret, certificate, TLS sockets, repository and automatic triggers are production code.
@RunWith(AndroidJUnit4::class)
class TwoDeviceSyncTest {
  @Test fun syncWithoutManualRefresh() {
    val role = InstrumentationRegistry.getArguments().getString("pairRole")
    Assume.assumeTrue(role == "phone" || role == "tablet")
    val c = ApplicationProvider.getApplicationContext<Context>()
    val repo = FileNotebookRepository.getInstance(c)
    val sync = SingleFileSync
    suspend fun waitFor(label: String, ready: suspend () -> Boolean) {
      repeat(300) {
        if (ready()) return
        delay(400)
      }
      error(label+" / "+sync.status.value.message)
    }
    runBlocking {
      repo.refreshNotebooks()
      check(repo.notebooks.first().isEmpty())
      sync.visible(c,true)
      try {
        suspend fun write(id: String, page: String, text: String) {
          sync.enterEditor()
          try {
            repo.savePageObjects(id,page,PageObjects(textBoxes = listOf(TextBoxItem(x=1f,y=2f,text=text))))
          } finally { sync.exitEditor(c) }
        }
        if (role == "phone") {
          val note = repo.createNotebook("round-trip",NotebookMode.PAGED,PaperTemplate.GRID,0xff000000L)
          val page = note.pageIds.first()
          write(note.id,page,"from phone")
          sync.connect(c,"host")
          waitFor("host not ready") { sync.status.value.invite.isNotEmpty() && sync.status.value.last > 0 }
          File(c.cacheDir,"invite").writeText(sync.status.value.invite)
          waitFor("missing reply") { repo.loadPageObjects(note.id,page).textBoxes.firstOrNull()?.text == "from tablet" }
          write(note.id,page,"acknowledged")
          waitFor("ack not sent") {
            val archive = File(c.noBackupFilesDir,"host-vault.mynote")
            archive.revision69().head.generation.endsWith("~"+sync.status.value.device)
          }
          waitFor("peer did not finish") { File(c.cacheDir,"done").exists() }
        } else {
          val pair = WifiPair.parse(File(c.cacheDir,"invite").readText()).copy(address = "10.0.2.2")
          withContext(Dispatchers.IO) { WifiVault(pair).head() }
          sync.connect(c,"peer",pair.code())
          waitFor("missing first sync") { repo.notebooks.first().size == 1 }
          val note = repo.notebooks.first().single()
          val page = note.pageIds.first()
          Assert.assertEquals("from phone",repo.loadPageObjects(note.id,page).textBoxes.single().text)
          // A different pairing token must not grant read access.
          check(runCatching { WifiVault(pair.copy(token = randomSecret())).head() }.isFailure)
          check(runCatching { WifiVault(pair.copy(fingerprint = "0".repeat(64))).head() }.isFailure)
          write(note.id,page,"from tablet")
          waitFor("missing ack") { repo.loadPageObjects(note.id,page).textBoxes.firstOrNull()?.text == "acknowledged" }
        }
      } finally { sync.visible(c,false) }
    }
  }
}
