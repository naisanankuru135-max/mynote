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
        require(doc.meta.id==item.name.split('/')[1] && doc.pages.isNotEmpty())
        versions[doc.meta.id]=doc.meta.updatedAtMs
      }
    }
    versions
  }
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
        val versions=withContext(Dispatchers.IO) {
          val temp=File.createTempFile("check",".zip",context.cacheDir)
          try {
            requireNotNull(context.contentResolver.openInputStream(uri)).use { source ->
              temp.outputStream().use { dest -> source.copyTo(dest) }
            }
            inspectBundle(temp)
          } finally {temp.delete()}
        }
        last=System.currentTimeMillis()
        prefs.edit().putLong("time",last).apply()
        val missing=books.count { (versions[it.id] ?: Long.MIN_VALUE)<it.updatedAtMs }
        message="ZIP内 ${versions.size}冊。未収録または更新が新しいノート $missing 冊。"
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
