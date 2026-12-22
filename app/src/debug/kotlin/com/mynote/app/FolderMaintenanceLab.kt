package com.mynote.app

import com.mynote.app.data.*
import java.io.File
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeout

/** Disposable, empty tree only. Same production repository, archive, verification and cleanup code. */
internal suspend fun maintenanceLab(root: File, tree: StorageTree, log: (String)->Unit) {
  check(tree.names().isEmpty())
  var now = System.currentTimeMillis()
  class Device(val name: String) {
    val repo = FileNotebookRepository(File(root,name))
    val cache = File(root,"$name.mynote")
    val since = mutableMapOf<String,Long>()
    var last: Exchange? = null
    suspend fun run(manual: Boolean = false): StorageUsage {
      return FolderStorage(tree,File(root,"index-$name"),name,now={now}).use { packed ->
        val folder = FolderVault(packed,cache,name)
        val next = folder.sync(repo,last?.receipt?.anchor,last?.tag)
        last=next
        packed.maintain(folder.coldHistory(next.tag),manual) { key,t -> since.getOrPut(key) { t } }
      }
    }
  }
  suspend fun waitFor(n: Int) {
    withTimeout(90000) { while (tree.names().size != n) delay(1200) }
  }
  val a=Device("tablet")
  val b=Device("offline")
  val c=Device("peer")
  val note=a.repo.createNotebook("archive-test",NotebookMode.PAGED,PaperTemplate.GRID,0xff000000)
  val page=note.pageIds.first()
  suspend fun write(device: Device,text: String) {
    device.repo.savePageObjects(note.id,page,PageObjects(textBoxes=listOf(TextBoxItem(x=1f,y=2f,text=text))))
  }
  val attachment=ByteArray(32768) { (it%169).toByte() }
  a.repo.getPdfFile(note.id).writeBytes(attachment)
  repeat(12) {
    write(a,"edit-$it")
    a.run()
    waitFor((it+1)*2)
    if (it==0) { b.run(); write(b,"offline") }
  }
  log("12 commits and one offline edit")
  check(a.run(true).groups==1)
  waitFor(26)
  check(a.run(true).removed==0)
  log("pack verified and originals retained")
  c.run()
  waitFor(27)
  check(a.run(true).removed==0)
  now += HOLD_MS + 1
  val collected = a.run()
  check(collected.removed==8)
  waitFor(19)
  log("after simulated hold: 19 files, saved "+collected.reclaimed)
  now += 180*DAY696
  val snapshot = a.run()
  check(snapshot.versions == 8 && snapshot.waitingBytes > 0)
  waitFor(22)
  check(a.run().removed == 0)
  c.run()
  waitFor(23)
  check(a.run().removed == 0)
  now += HOLD_MS+1
  val cleaned = a.run()
  check(cleaned.removed == 19)
  waitFor(4)
  log("180 days offline, checkpoint retained 8 revisions, 4 files after peer verification")
  b.run()
  check(tree.names().size in 4..6)
  val fresh=Device("new-install")
  fresh.run()
  val values=fresh.repo.notebooks.first().map {
    check(fresh.repo.getPdfFile(it.id).readBytes().contentEquals(attachment))
    fresh.repo.loadPageObjects(it.id,page).textBoxes.single().text
  }
  check(values==listOf("edit-11")) { values.toString() }
  log("offline conflict and attachments verified on fresh import")
}
