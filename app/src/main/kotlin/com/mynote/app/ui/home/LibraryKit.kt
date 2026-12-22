package com.mynote.app.ui.home

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.mynote.app.data.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first

internal fun canonicalTag(value:String)=java.text.Normalizer.normalize(value.trim(),java.text.Normalizer.Form.NFKC).lowercase()
internal fun mergeTags(tags:List<String>,old:String,new:String):List<String> =
  (tags.filterNot{old.isNotBlank()&&canonicalTag(it)==canonicalTag(old)}+
    if(old.isBlank()||tags.any{canonicalTag(it)==canonicalTag(old)}) listOf(new.trim()) else emptyList())
    .filter{it.isNotEmpty()}.distinctBy(::canonicalTag)

@Composable internal fun BatchPlan(repo:NotebookRepository,state:NotebookListUiState,close:()->Unit) {
  fun available(id:String)=state.folders.any{it.id==id} && buildFolderBreadcrumb(id,state.folders).none{it.isLocked}
  val books=remember{state.allActiveNotebooks.filter{it.id in state.selectedNotebookIds && it.canPreview(state.folders.associateBy{f->f.id})}}
  val prefs=LocalContext.current.getSharedPreferences("shelf71",0)
  var kind by remember{mutableIntStateOf(0)}
  var from by remember{mutableStateOf("")}
  var input by remember{mutableStateOf("")}
  var dest by remember{mutableStateOf(prefs.getString("destination",null)?.takeIf{id->available(id)})}
  var busy by remember{mutableStateOf(false)}
  var started by remember{mutableStateOf(false)}
  var done by remember{mutableStateOf(setOf<String>())}
  var message by remember{mutableStateOf("")}
  val scope=rememberCoroutineScope()
  val targets=remember(kind,from,input,dest){
    books.mapIndexedNotNull{i,book->
      val result=when(kind){
        0->book.copy(tags=mergeTags(book.tags,from,input))
        1->book.copy(title=input.trim()+" "+(i+1).toString().padStart(2,'0'))
        else->book.copy(folderId=dest)
      }
      if(result==book)null else book to result
    }
  }
  fun path(id:String?)=(listOf("マイノート")+buildFolderBreadcrumb(id,state.folders).map{it.name}).joinToString(" › ")
  fun describe(b:NotebookMeta)=when(kind){0->b.tags.joinToString();1->b.title;else->path(b.folderId)}
  fun applyBatch(undo:Boolean){
    busy=true;started=true
    scope.launch{
      var errors=0
      try {
        for((old,next) in targets){
          if((old.id in done)!=undo) continue
          val source=if(undo)next else old
          val desired=if(undo)old else next
          try{
            val current=repo.notebooks.first().first{it.id==old.id}
            val folders=repo.folders.first().associateBy{it.id}
            check(current.canPreview(folders)&&desired.canPreview(folders)&&when(kind){
              0->current.tags==source.tags
              1->current.title==source.title
              else->current.folderId==source.folderId
            })
            when(kind){
              0->repo.updateNotebookTags(old.id,desired.tags)
              1->repo.renameNotebook(old.id,desired.title)
              else->repo.moveNotebookToFolder(old.id,desired.folderId)
            }
            done=if(undo)done-old.id else done+old.id
          }catch(c:CancellationException){throw c}catch(_:Exception){errors++}
        }
        if(kind==2&&!undo)prefs.edit().putString("destination",dest).apply()
        message="反映済み ${done.size} / ${targets.size}冊"+if(errors>0)"　失敗・他の変更あり $errors 冊" else ""
        if(undo&&done.isEmpty())started=false
      }finally{busy=false}
    }
  }
  AlertDialog({if(!busy)close()},title={Text("整理する内容を確認")},text={
    Column {
      Row(Modifier.horizontalScroll(rememberScrollState())){listOf("タグ","連番で改名","移動").forEachIndexed{i,label->
        FilterChip(kind==i,{kind=i;input=""},{Text(label)},enabled=!started)
      }}
      if(kind==0)OutlinedTextField(from,{from=it},label={Text("統合元タグ（空欄で追加）")},enabled=!started)
      if(kind!=2)OutlinedTextField(input,{input=it},label={Text(if(kind==0)"新しいタグ" else "名前の先頭")},enabled=!started)
      else Row(Modifier.horizontalScroll(rememberScrollState())){
        for(id in listOf(null)+state.folders.filter{available(it.id)}.map{it.id})FilterChip(dest==id,{dest=id},{Text(path(id))},enabled=!started)
      }
      Text("変更 ${targets.size}冊　施錠中のノートは対象外")
      androidx.compose.foundation.lazy.LazyColumn(Modifier.heightIn(max=250.dp)){
        items(targets.size){i->
          val (old,next)=targets[i]
          Text((if(old.id in done)"✓ " else "")+old.title+"　"+describe(old)+" → "+describe(next),Modifier.padding(vertical=6.dp))
        }
      }
      if(busy)LinearProgressIndicator(Modifier.fillMaxWidth())
      Text(message)
      if(done.isNotEmpty())TextButton({applyBatch(true)},enabled=!busy){Text("反映した分を取り消す")}
    }
  },confirmButton={TextButton({applyBatch(false)},enabled=!busy&&done.size<targets.size&&(kind==2||input.isNotBlank())){Text(if(started)"未反映分を再試行" else "反映")}},
    dismissButton={TextButton(close,enabled=!busy){Text("閉じる")}})
}

@Composable internal fun SmartShelves(books:List<NotebookMeta>,open:(NotebookMeta)->Unit) {
  val ctx=LocalContext.current
  val prefs=remember{ctx.getSharedPreferences("shelf71",0)}
  var saved by remember{mutableStateOf(prefs.getStringSet("queries",null).orEmpty().sorted())}
  var visible by remember{mutableStateOf(false)}
  var query by remember{mutableStateOf("")}
  var days by remember{mutableIntStateOf(0)}
  var type by remember{mutableStateOf("すべて")}
  val repo=remember{FileNotebookRepository.getInstance(ctx)}
  fun load(key:String){
    val parts=key.split("\n",limit=3)
    if(parts.size==3){type=parts[0];days=parts[1].toIntOrNull() ?: 0;query=parts[2]}
    visible=true
  }
  Row(Modifier.horizontalScroll(rememberScrollState())){
    TextButton({visible=true}){Text("スマートフォルダ")}
    saved.forEach{key->TextButton({load(key)}){Text(key.replace("\n","・"))}}
  }
  if(!visible)return
  val key="$type\n$days\n$query"
  val ids by produceState<Set<String>?>(null,type,books){
    value=null
    value=runCatching{when(type){
      "画像"->repo.collectSmartAccessBundle().photos.map{it.notebookId}
      "未完了"->repo.collectSmartAccessBundle().todos.map{it.notebookId}
      "復習日"->repo.loadDueFsrsTapes(System.currentTimeMillis()).map{it.notebookId}
      "PDF"->books.filter{it.hasPdf}.map{it.id}
      else->books.map{it.id}
    }.toSet()}.getOrNull()
  }
  val matched=books.filter{b->ids?.contains(b.id)==true&&(days==0||b.updatedAtMs>=System.currentTimeMillis()-days*86400000L)&&
    canonicalTag(b.title+" "+b.tags.joinToString(" ")).contains(canonicalTag(query))}
  AlertDialog({visible=false},title={Text("スマートフォルダ")},text={
    Column(Modifier.verticalScroll(rememberScrollState())){
      OutlinedTextField(query,{query=it},label={Text("科目・タイトル・タグ")},singleLine=true)
      Row(Modifier.horizontalScroll(rememberScrollState())){listOf(0,7,30,90).forEach{d->FilterChip(days==d,{days=d},{Text(if(d==0)"全期間" else "$d 日")})}}
      Row(Modifier.horizontalScroll(rememberScrollState())){listOf("すべて","PDF","画像","未完了","復習日").forEach{t->FilterChip(type==t,{type=t},{Text(t)})}}
      Text(if(ids==null)"照合中…" else "${matched.size}冊 ・ 施錠中は除外")
      matched.forEach{b->TextButton({visible=false;open(b)}){Text(b.title)}}
    }
  },confirmButton={TextButton({
    saved=if(key in saved)saved-key else saved+key
    prefs.edit().putStringSet("queries",saved.toSet()).apply()
  }){Text(if(key in saved)"条件を削除" else "条件を保存")}},dismissButton={TextButton({visible=false}){Text("閉じる")}})
}
