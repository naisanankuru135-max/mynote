package com.mynote.app.ui.home

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import com.mynote.app.data.*
import java.io.File
import java.util.zip.ZipFile
import kotlinx.coroutines.*
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.decodeFromStream

@OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
internal fun inspectBundle(file:File):Map<String,Long> {
  val json=Json { ignoreUnknownKeys=true }
  return ZipFile(file).use { zip ->
    require(zip.getEntry("bundle_manifest.json")!=null)
    val versions=mutableMapOf<String,Long>()
    val buffer=ByteArray(65536)
    val names=mutableSetOf<String>()
    for(item in zip.entries()) {
      require(names.add(item.name))
      val crc=java.util.zip.CRC32()
      zip.getInputStream(item).use { data ->
        while(true) {
          val n=data.read(buffer)
          if(n<0) break
          crc.update(buffer,0,n)
        }
      }
      require(crc.value==item.crc)
      if(item.name.matches(Regex("notebooks/[^/]+/meta[.]json"))) {
        val doc=zip.getInputStream(item).use { json.decodeFromStream<NotebookDocument>(it) }
        doc.checkedDocument(item.name.split('/')[1])
        require(doc.pages.isNotEmpty())
        versions[doc.meta.id]=doc.meta.updatedAtMs
      }
    }
    versions
  }
}

// Compare page content without extracting or modifying the archive. Count
// differences only, so a locked book's title or text cannot appear here.
internal suspend fun compareBackupPages(zip:File,repo:NotebookRepository,books:List<NotebookMeta>):String {
  var changed=0
  var history=0
  var compared=0
  val buffer=ByteArray(65536)
  suspend fun signatures(root:File):Map<String,Long> {
    val folder=root.within("pages").canonicalFile
    if(!folder.isDirectory) return emptyMap()
    return folder.walkTopDown().onEnter {it.absoluteFile==it.canonicalFile}.filter {
      it.isFile && it.name.endsWith(".json") && it.absoluteFile==it.canonicalFile
    }.associate { file ->
      currentCoroutineContext().ensureActive()
      val crc=java.util.zip.CRC32()
      file.inputStream().use { data ->
        while(true) {
          val n=data.read(buffer)
          if(n<0) break
          crc.update(buffer,0,n)
        }
      }
      file.relativeTo(folder).invariantSeparatorsPath to crc.value
    }
  }
  ZipFile(zip).use { source ->
    val byBook=source.entries().asSequence().filter {
      it.name.startsWith("notebooks/") && it.name.substringAfter("notebooks/").substringAfter('/').startsWith("pages/") &&
        it.name.endsWith(".json")
    }.groupBy {it.name.split('/')[1]}
    for(book in books) {
      if(source.getEntry("notebooks/"+book.id+"/meta.json")==null) continue
      val directory=repo.getNotebookDir(book.id)
      val pages=byBook[book.id].orEmpty().associate { it.name.substringAfter("/pages/") to it.crc }
      if(signatures(directory)!=pages) changed++
      val latest=SnapshotHistoryManager.listSnapshots(directory).firstOrNull() ?: continue
      val saved=SnapshotHistoryManager.snapshotsDir(directory).within(latest.id)
      if(signatures(saved)!=pages) history++
      compared++
    }
  }
  return "ZIPとページデータが異なるのは現在版で${changed}冊、最新の端末内履歴で${compared}冊中${history}冊です。用紙・添付・同期世代は別途ご確認ください。"
}

@Composable internal fun MigrationCheck(books:List<NotebookMeta>) {
  val context=LocalContext.current
  val prefs=remember { context.getSharedPreferences("migration",0) }
  var last by remember { mutableLongStateOf(prefs.getLong("time",0)) }
  var message by remember { mutableStateOf("") }
  var busy by remember { mutableStateOf(false) }
  val scope=rememberCoroutineScope()
  val checkZip=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
    if(uri!=null) scope.launch {
      busy=true
      try {
        val (versions,difference)=withContext(Dispatchers.IO) {
          val temp=File.createTempFile("check",".zip",context.cacheDir)
          try {
            requireNotNull(context.contentResolver.openInputStream(uri)).use { source ->
              temp.outputStream().use { dest -> source.copyTo(dest) }
            }
            inspectBundle(temp) to compareBackupPages(temp,FileNotebookRepository.getInstance(context),books)
          } finally {temp.delete()}
        }
        last=System.currentTimeMillis()
        prefs.edit().putLong("time",last).apply()
        val missing=books.count { (versions[it.id] ?: Long.MIN_VALUE)<it.updatedAtMs }
        message="ZIP内 ${versions.size}冊。未収録または更新が新しいノート $missing 冊。$difference"
      } catch(e:Exception) {
        message="検証できませんでした。全冊ZIPと空き容量を確認してください。原本は変更していません。"
      } finally {busy=false}
    }
  }
  Text("同期は変更や削除も反映します。機種変更では、① 全冊ZIPを別の場所に保存 → ② 下で検証 → ③ 新端末で復元し、筆跡・添付を確認してから同期を設定してください。",style=MaterialTheme.typography.bodySmall)
  OutlinedButton({checkZip.launch(arrayOf("*/*"))},enabled=!busy){Text(if(busy) "検証中…" else "全冊ZIPを検証（復元せず確認）")}
  Text(if(last==0L) "ZIP未検証" else "前回のZIP検証　"+java.text.DateFormat.getDateTimeInstance().format(java.util.Date(last)),style=MaterialTheme.typography.bodySmall)
  if(message.isNotEmpty()) Text(message)
}
