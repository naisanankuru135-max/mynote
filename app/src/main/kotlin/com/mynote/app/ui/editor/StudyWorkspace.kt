package com.mynote.app.ui.editor

import android.content.Context
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.mynote.app.data.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

internal class PaneSession(val ctx:Context,val primaryId:String) {
  val prefs=ctx.getSharedPreferences("work_sets",0)
  val secondary=mutableStateOf<String?>(null)
  val right get()=secondary.value
  var linked by mutableStateOf(false)
  var reversed by mutableStateOf(false)
  val open=mutableStateMapOf<String,EditorViewModel>()
  val key get()="$primaryId|${right.orEmpty()}"
  val requested=prefs.getString("launch",null)?.takeIf{it.startsWith("$primaryId|")}
  fun save() {
    if(right==null)return
    val edit=prefs.edit().putStringSet("pairs",prefs.getStringSet("pairs",null).orEmpty()+key)
      .putBoolean("linked$key",linked).putBoolean("reverse$key",reversed)
    open.forEach{(id,vm)->
      val st=vm.uiState.value
      val c=st.camera
      st.currentPage?.let{edit.putString("$key:$id","${it.id}|${c.zoom}|${c.panX}|${c.panY}")}
    }
    edit.apply()
  }
  fun restore(id:String,vm:EditorViewModel){
    val parts=prefs.getString("$key:$id",null)?.split('|') ?:return
    if(parts.size!=4)return
    val index=vm.uiState.value.pages.indexOfFirst{it.id==parts[0]}
    val values=parts.drop(1).mapNotNull{it.toFloatOrNull()?.takeIf{n->n.isFinite()}}
    if(index>=0&&values.size==3&&values[0]>0)vm.selectPage(index,CanvasCamera(values[0],values[1],values[2]))
  }
}

@Composable internal fun TrackPanes(session:PaneSession,id:String,vm:EditorViewModel) {
  DisposableEffect(vm){session.open[id]=vm;onDispose{session.open.remove(id)}}
  LaunchedEffect(session.right,vm) {
    if(session.right==null)return@LaunchedEffect
    vm.uiState.first{it.currentPage!=null&&!it.isLoading}
    if(session.requested==session.key) {
      delay(300)
      session.restore(id,vm)
    }
    vm.uiState.map{it.currentPageIndex}.distinctUntilChanged().drop(1).collect { index ->
      if(session.linked) session.open.filterKeys{it!=id}.values.forEach{other->
        val st=other.uiState.value
        if(index in st.pages.indices&&st.currentPageIndex!=index && !st.joined && !vm.uiState.value.joined)other.selectPage(index)
      }
    }
  }
}

@Composable internal fun SavedWorkSets(notes:List<NotebookMeta>,open:(NotebookMeta)->Unit){
  val prefs=LocalContext.current.getSharedPreferences("work_sets",0)
  var pairs by remember{mutableStateOf(prefs.getStringSet("pairs",null).orEmpty())}
  val allowed=remember(notes){notes.associateBy{it.id}}
  for(key in pairs){
    val a=allowed[key.substringBefore('|')] ?: continue
    val b=allowed[key.substringAfter('|')] ?:continue
    Row(verticalAlignment=androidx.compose.ui.Alignment.CenterVertically){
      TextButton({prefs.edit().putString("launch",key).apply();open(a)},Modifier.weight(1f)){
        Text("作業セット　${a.title} ＋ ${b.title}",maxLines=2)
      }
      TextButton({pairs=pairs-key;prefs.edit().putStringSet("pairs",pairs).apply()}){Text("固定解除")}
    }
  }
}
