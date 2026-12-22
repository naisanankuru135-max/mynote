package com.mynote.app.ui.home

import android.net.Uri
import android.graphics.BitmapFactory
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.mynote.app.data.*
import java.io.File
import kotlinx.coroutines.*

@Composable internal fun ShareReview(input:List<Uri>,repo:NotebookRepository,close:()->Unit) {
  val ctx=LocalContext.current
  val scope=rememberCoroutineScope()
  val folders by repo.folders.collectAsState(emptyList())
  var dest by remember {mutableStateOf<String?>(null)}
  var order by remember(input){mutableStateOf(input)}
  val statuses=remember(input){mutableStateMapOf<Uri,String>()}
  var running by remember {mutableStateOf(false)}
  val formats by produceState<Map<Uri,String>>(emptyMap(),input) {
    value=withContext(Dispatchers.IO){input.associateWith { u ->
      if(u.scheme!="content") "" else runCatching {ctx.contentResolver.getType(u)}.getOrNull().orEmpty()
    }}
  }
  fun supported(u:Uri)=formats[u]=="application/pdf"||formats[u]?.startsWith("image/")==true
  val waiting=order.filter{supported(it)&&statuses[it]!="完了"}
  AlertDialog({if(!running)close()},title={Text("共有された資料を1件ずつ別冊に保存")},text={
    Column(Modifier.verticalScroll(rememberScrollState())){
      Text("完了 ${statuses.values.count{it=="完了"}} / ${input.size}件")
      Row(Modifier.horizontalScroll(rememberScrollState())){
        FilterChip(dest==null,{dest=null},{Text("マイノート")},enabled=!running)
        folders.filter{f->buildFolderBreadcrumb(f.id,folders).none{it.isLocked}}.forEach{f->
          FilterChip(dest==f.id,{dest=f.id},{Text(buildFolderBreadcrumb(f.id,folders).joinToString(" › "){it.name})},enabled=!running)
        }
      }
      order.forEachIndexed{i,u->
        Row(verticalAlignment=androidx.compose.ui.Alignment.CenterVertically){
          Text("${i+1}　${u.lastPathSegment?.substringAfterLast('/')?.takeLast(36)}\n"+
            (statuses[u] ?: if(formats.isEmpty())"確認中" else if(supported(u))"未処理" else "PDF・画像以外は対象外"),Modifier.weight(1f))
          if(i>0)TextButton({order=order.toMutableList().apply{add(i-1,removeAt(i))}},enabled=!running){Text("上へ")}
        }
      }
    }
  },confirmButton={TextButton({
    running=true
    scope.launch{
      try {
        for(uri in waiting){
          statuses[uri]="保存中"
          try{
            val title="共有資料 ${order.indexOf(uri)+1}"
            if(formats[uri]=="application/pdf")checkNotNull(repo.importPdfNotebook(ctx,uri,title,folderId=dest))
            else withContext(Dispatchers.IO){
              val tmp=File.createTempFile("photo",".tmp",ctx.cacheDir)
              try{
                requireNotNull(ctx.contentResolver.openInputStream(uri)).use{src->tmp.outputStream().use{src.transferLimited(it,64L*MIB)}}
                val size=BitmapFactory.Options().apply{inJustDecodeBounds=true}
                BitmapFactory.decodeFile(tmp.path,size)
                require(size.outWidth>0&&size.outHeight>0 && size.outWidth.toLong()*size.outHeight<=48000000)
                val book=repo.createNotebook(title,NotebookMode.PAGED,PaperTemplate.BLANK,0xff385c86L,folderId=dest)
                try {
                  val name="photo_"+java.util.UUID.randomUUID()+".img"
                  tmp.copyTo(repo.getMediaFile(book.id,name))
                  val scale=minOf(500f/size.outWidth,730f/size.outHeight)
                  repo.savePageObjects(book.id,book.pageIds.first(),PageObjects(images=listOf(ImageItem(fileName=name,
                    x=36f,y=36f,widthDp=size.outWidth*scale,heightDp=size.outHeight*scale))))
                } catch(e:Exception){withContext(NonCancellable){repo.moveToTrash(book.id)};throw e}
              }finally{tmp.delete()}
            }
            statuses[uri]="完了"
          } catch(c:CancellationException){throw c}
          catch(_:Exception){statuses[uri]="失敗　形式・容量・アクセスを確認"}
        }
      }finally{running=false}
    }
  },enabled=!running&&waiting.isNotEmpty()){Text(if(running)"保存中" else "未保存の${waiting.size}件を保存")}},
    dismissButton={TextButton(close,enabled=!running){Text("閉じる")}})
}
