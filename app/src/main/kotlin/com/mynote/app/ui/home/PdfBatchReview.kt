package com.mynote.app.ui.home

import android.net.Uri
import android.provider.OpenableColumns
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.mynote.app.data.*
import com.tom_roush.pdfbox.pdmodel.PDDocument
import kotlinx.coroutines.*
import java.io.File

@Composable
internal fun PdfBatchReview(sources:List<Uri>,folder:String,folderId:String?,repo:NotebookRepository,
    close:()->Unit,split:(List<Uri>)->Unit,open:(String)->Unit){
  val ctx=LocalContext.current
  val scope=rememberCoroutineScope()
  var order by androidx.compose.runtime.saveable.rememberSaveable(sources){ mutableStateOf(sources.distinct()) }
  var merge by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
  var busy by remember { mutableStateOf(false) }
  var error by remember { mutableStateOf("") }
  val names by produceState(emptyMap<Uri,String>(),sources){
    value=withContext(Dispatchers.IO){ sources.distinct().associateWith { u ->
      runCatching { ctx.contentResolver.query(u,arrayOf(OpenableColumns.DISPLAY_NAME),null,null,null)?.use {
        if(it.moveToFirst()) it.getString(0) else null
      } }.getOrNull() ?: u.lastPathSegment.orEmpty()
    } }
  }
  fun move(i:Int,j:Int){order=order.toMutableList().apply { add(j,removeAt(i)) }}
  AlertDialog({if(!busy)close()},title={Text("PDF ${order.size}件 · $folder")},text={
    Column {
      Row { listOf("別々に保存","1冊に結合").forEachIndexed { i,name ->
        FilterChip(merge==(i==1),{merge=i==1},{Text(name)},enabled=!busy)
      } }
      val duplicates=sources.size-sources.distinct().size
      if(duplicates>0)Text("同じファイルの重複 $duplicates 件を除外しました")
      if(merge) Text("上から順にページを結合します。フォームやしおりを残す場合は別々に保存してください。")
      if(error.isNotBlank())Text(error,color=MaterialTheme.colorScheme.error)
      if(busy) LinearProgressIndicator()
      LazyColumn(Modifier.heightIn(max=320.dp)){
        itemsIndexed(order){ i,u ->
          Column {
            Text("${i+1}. "+(names[u]?:"確認中…"))
            Row {
              TextButton({move(i,i-1)},enabled=!busy && i>0){Text("上へ")}
              TextButton({move(i,i+1)},enabled=!busy && i<order.lastIndex){Text("下へ")}
              TextButton({order=order-u},enabled=!busy && order.size>1){Text("除外")}
            }
          }
        }
      }
    }
  },confirmButton={Button({
    if(!merge){split(order);close()} else {
      busy=true
      scope.launch {
        val files=mutableListOf<File>()
        var at=0
        try {
          val id=withContext(Dispatchers.IO){
            fun temp()=File.createTempFile("merge_",".pdf",ctx.cacheDir).also{files.add(it)}
            var budget=256L*1024*1024
            val input=order.mapIndexed { i,u ->
              at=i+1
              val f=temp()
              checkNotNull(ctx.contentResolver.openInputStream(u)).use{src-> f.outputStream().use{src.transferLimited(it,budget)} }
              require(f.length()>0)
              budget-=f.length()
              PDDocument.load(f).use{ require(it.numberOfPages>0 && it.currentAccessPermission.canAssembleDocument()) }
              f
            }
            at=0
            val result=temp()
            check(PdfAdvancedHelper.mergePdfFiles(input,result)>0)
            result
          }
          val book=checkNotNull(repo.importPdfFileNotebook(id,"結合 · "+names[order.first()].orEmpty().substringBeforeLast('.'),folderId=folderId))
          close()
          open(book.id)
        } catch(c:CancellationException){throw c}
          catch(_:Exception){error=if(at>0)"$at 件目を確認してください。合計256MBまで結合できます" else "結合できません。別々に保存してください"}
          catch(_:OutOfMemoryError){error="容量が大きいため別々に保存してください"}
          finally{files.forEach{it.delete()};busy=false}
      }
    }
  },enabled=!busy){Text("取り込む")}},dismissButton={TextButton(close,enabled=!busy){Text("キャンセル")}})
}
