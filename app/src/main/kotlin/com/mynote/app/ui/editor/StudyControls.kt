package com.mynote.app.ui.editor

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import com.mynote.app.data.*

internal fun PageObjects.tapeState(ids:Set<String>?,show:Boolean)=copy(tapes=tapes.map {
  if(ids==null || it.id in ids) it.copy(isRevealed=show) else it
})

@Composable internal fun TapeControls(vm:EditorViewModel, state:EditorUiState, modifier:Modifier,
  peek:(Boolean)->Unit,close:()->Unit) {
  var scope by remember { mutableIntStateOf(0) }
  val selected=state.selectedObjectIds+listOfNotNull(state.selectedObjectId)
  val count=state.pageObjects.tapes.count {it.id in selected}
  var confirm by remember {mutableStateOf<Boolean?>(null)}
  Surface(modifier,shape=MaterialTheme.shapes.large,tonalElevation=10.dp) {
    Column(Modifier.padding(8.dp)) {
      Row(Modifier.horizontalScroll(rememberScrollState())) {
        listOf("このページ","選択中 $count","全ページ").forEachIndexed { i,name ->
          FilterChip(scope==i,{scope=i},{Text(name)},enabled=i!=1 || count>0)
        }
        TextButton(close){Text("閉じる")}
      }
      Row(Modifier.horizontalScroll(rememberScrollState())) {
        if(scope==0) Text("押している間だけ見る",Modifier.pointerInput(Unit) {
          detectTapGestures(onPress={peek(true);try{tryAwaitRelease()}finally{peek(false)}})
        }.padding(14.dp))
        listOf(false,true).forEach { show ->
          TextButton({
            if(scope==2) confirm=show else {
              vm.mutatePageObjectsForPage(state.currentPageIndex){it.tapeState(selected.takeIf{scope==1},show)}
              close()
            }
          }) {Text(if(show)"開く" else "隠す")}
        }
      }
    }
  }
  confirm?.let { show ->
    AlertDialog(onDismissRequest={confirm=null},title={Text(if(show)"全ページの答えを開きますか？" else "全ページの答えを隠しますか？")},
      text={Text("全${state.pages.size}ページが対象です。書き出し時の答えの表示も確認してください。")},
      confirmButton={TextButton({vm.setBookTapes(show);close()}){Text("適用")}},
      dismissButton={TextButton({confirm=null}){Text("戻る")}})
  }
}

@Composable internal fun ReplayControls(st:EditorUiState,vm:EditorViewModel,modifier:Modifier) {
  var speed by remember {mutableFloatStateOf(1f)}
  var until by remember {mutableIntStateOf(st.currentPageIndex)}
  Surface(modifier,shape=MaterialTheme.shapes.large,tonalElevation=6.dp) {
    Column(Modifier.widthIn(max=380.dp).padding(horizontal=10.dp)){
      Row(Modifier.horizontalScroll(rememberScrollState())) {
        TextButton(vm::toggleInkReplay){Text("停止")}
        TextButton({ speed=if(speed>=4f) .5f else speed*2;vm.replaySpeed=speed }){Text("$speed 倍")}
        TextButton({until=if(until>=st.pages.lastIndex)st.currentPageIndex else until+1;vm.replayLast=until}) {
          Text("P.${st.currentPageIndex+1}〜${until+1}")
        }
        TextButton({vm.replayPaused=!vm.replayPaused}){Text(if(vm.replayPaused)"再開" else "一時停止")}
      }
      Slider(st.replayProgress.toFloat(),{vm.replaySeek=it.toInt()},valueRange=0f..100f)
    }
  }
}

internal fun EditorUiState.movieInk():List<TimedStroke> =
  currentPage?.layers.orEmpty().filter {it.isVisible}.flatMap { layerStrokes[it.id].orEmpty() }

internal data class MovieRange(val id:String,val first:Int,val last:Int,val speed:Int) {
  fun select(st:EditorUiState):List<TimedStroke>? {
    if(st.currentPage?.id!=id) return null
    val ink=st.movieInk().sortedBy {it.timestampMs}
    if(first<0 || last>ink.size || first>=last) return null
    return ink.subList(first,last)
  }
}

internal enum class MoviePhase { IDLE, ENCODING, READY, PICKING, SAVING, RETRY }
internal data class MovieOutput(val phase:MoviePhase=MoviePhase.IDLE,val format:String="",val name:String="")
