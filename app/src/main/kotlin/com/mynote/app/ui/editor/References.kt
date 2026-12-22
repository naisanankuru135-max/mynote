package com.mynote.app.ui.editor

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.mynote.app.data.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first

internal object ReferenceTrail {
  private val trails=java.util.WeakHashMap<NotebookRepository,List<Pair<String,String>>>()
  fun record(repo:NotebookRepository,book:String,page:String) {
    trails[repo]=(listOf(book to page)+trails[repo].orEmpty()).distinct().take(24)
  }
  fun recent(repo:NotebookRepository)=trails[repo].orEmpty()
}
private data class Ref(val book:String,val page:String,val title:String,val excerpt:String)

@Composable internal fun References(repo:NotebookRepository,state:EditorUiState,vm:EditorViewModel,
  open:(String,Int)->Unit,close:()->Unit) {
  val meta=state.meta?:return
  val page=state.currentPage?:return
  val books by repo.notebooks.collectAsState(emptyList())
  val folders by repo.folders.collectAsState(emptyList())
  val eligible=remember(books,folders){
    val tree=folders.associateBy{it.id}
    books.filter{it.canPreview(tree)}.associateBy{it.id}
  }
  var repair by remember(page.id){mutableStateOf<InternalLinkItem?>(null)}
  var number by remember{mutableStateOf((state.currentPageIndex+1).toString())}
  val index=number.toIntOrNull()?.minus(1)?:-1
  val destination=state.pages.getOrNull(index)
  val scope=rememberCoroutineScope()
  fun go(ref:Ref){
    scope.launch {
      val i=if(ref.book==meta.id) state.pages.indexOfFirst{it.id==ref.page}
      else repo.loadNotebookDocument(ref.book)?.pages?.indexOfFirst{it.id==ref.page}?:-1
      close()
      if(i<0) vm.reportStatus("移動先が見つかりません")
      else {
        ReferenceTrail.record(repo,meta.id,page.id)
        if(ref.book==meta.id)vm.selectPage(i) else open(ref.book,i)
      }
    }
  }
  var scan by remember{mutableStateOf(false)}
  val refs=remember(eligible,page.id){mutableStateListOf<Ref>()}
  var done by remember(eligible,page.id){mutableStateOf(false)}
  var failed by remember{mutableIntStateOf(0)}
  LaunchedEffect(scan,eligible,page.id){
    if(!scan)return@LaunchedEffect
    failed=0
    withContext(Dispatchers.IO) {
      for(book in eligible.values){
        try {
          val pages=if(book.id==meta.id)state.pages else repo.loadNotebookDocument(book.id)?.pages.orEmpty()
          for((i,p) in pages.withIndex()){
            ensureActive()
            val o=if(book.id==meta.id && p.id==page.id)state.pageObjects else repo.loadPageObjects(book.id,p.id)
            val match=o.internalLinks.firstOrNull{(it.targetNotebookId?.ifBlank{null}?:book.id)==meta.id && it.targetPageId==page.id}
            if(match!=null)withContext(Dispatchers.Main){refs.add(Ref(book.id,p.id,book.title+" · "+(i+1)+"ページ",match.label.take(60)))}
          }
        }catch(c:CancellationException){throw c}catch(_:Exception){withContext(Dispatchers.Main){failed++}}
      }
    }
    done=true
  }
  val paragraphs by produceState<List<TextBoxItem>>(emptyList(),destination?.id,repair){
    value=emptyList()
    if(destination!=null && repair!=null)value=if(destination.id==page.id)state.pageObjects.textBoxes
      else try{repo.loadPageObjects(meta.id,destination.id).textBoxes}catch(c:CancellationException){throw c}catch(_:Exception){emptyList()}
  }
  AlertDialog(close,title={Text("移動履歴とリンク")},text={
    LazyColumn(Modifier.heightIn(max=480.dp)){
      if(repair!=null){
        item {
          Text("「${repair?.label}」の新しいリンク先 · ${meta.title}")
          OutlinedTextField(number,{number=it.filter(Char::isDigit).take(5)},label={Text("ページ番号")})
          TextButton({if(destination!=null)vm.retarget(repair!!,destination,null);close()},enabled=destination!=null){Text("ページに接続")}
        }
        items(paragraphs){p->TextButton({if(destination!=null)vm.retarget(repair!!,destination,p.id);close()}){Text("段落 · "+p.text.take(50))}}
      }else{
        for(back in listOf(true,false)){
          val jumps=if(back)state.jumpBackStack else state.jumpForwardStack
          item { Text(if(back)"戻る" else "進む",style=MaterialTheme.typography.titleMedium)
            if(jumps.isEmpty())Text("履歴はありません") }
          itemsIndexed(jumps.asReversed()){n,j->
            val id=state.pages.getOrNull(j.pageIndex)?.id
            val snippet by produceState("",id){
              if(id!=null)value=try{repo.loadPageObjects(meta.id,id).textBoxes.firstOrNull()?.text.orEmpty().take(45)}
              catch(c:CancellationException){throw c}catch(_:Exception){""}
            }
            TextButton({vm.chooseJump(back,n+1);close()}){Text("${meta.title} · ${j.pageIndex+1}ページ $snippet")}
          }
        }
        item {Text("別冊の移動元")}
        for((b,p) in ReferenceTrail.recent(repo)){
          val book=eligible[b]?:continue
          val i=book.pageIds.indexOf(p)
          if(i>=0)item {TextButton({go(Ref(b,p,book.title,""))}){Text("${book.title} · ${i+1}ページ")}}
        }
        items(state.pageObjects.internalLinks){link->TextButton({repair=link}){Text("接続先を変更 · "+link.label)}}
        item {
          if(!scan)TextButton({scan=true}){Text("このページへの参照元を検索")}
          else Text(if(!done)"参照元を検索中…" else "参照元 ${refs.size}件 · 未読込 $failed 冊")
        }
        items(refs){ref->TextButton({go(ref)}){Text(ref.title+" "+ref.excerpt)}}
      }
    }
  },confirmButton={TextButton({if(repair==null)close() else repair=null}){Text(if(repair==null)"閉じる" else "戻る")}})
}
