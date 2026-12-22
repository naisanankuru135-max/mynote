package com.mynote.app.ui.editor

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.dp
import com.mynote.app.data.AudioClipMeta
import com.mynote.app.data.AudioPlaybackState

@Composable internal fun RecordingStrip(state:AudioPlaybackState,vm:EditorViewModel,modifier:Modifier) {
  Surface(modifier,shape=MaterialTheme.shapes.large,tonalElevation=6.dp) {
    Row(verticalAlignment=androidx.compose.ui.Alignment.CenterVertically) {
      Text("  ● ${state.recordingElapsedMs/1000}秒",color=MaterialTheme.colorScheme.error)
      TextButton(vm::pauseRecording){Text(if(state.pausedRecording)"再開" else "一時停止")}
      TextButton({vm.addAudioRecordingBookmark()}){Text("しおり")}
      TextButton(vm::toggleAudioRecording){Text("保存")}
    }
  }
}

@Composable internal fun PresenterMemo(page:String) {
  var memo by remember(page){ mutableStateOf("") }
  Text("発表者のみ・観客側の答えは非表示",style=MaterialTheme.typography.labelSmall)
  OutlinedTextField(memo,{memo=it},placeholder={Text("手元の一時メモ")},maxLines=2)
}

@Composable internal fun SoundRange(clip:AudioClipMeta,state:AudioPlaybackState,seek:(Long)->Unit) {
  val end=state.playbackDurationMs.takeIf{it>0} ?: return
  var span by remember(clip.id,end){mutableStateOf(0f..end.toFloat())}
  var loop by remember(clip.id){mutableStateOf(false)}
  LaunchedEffect(state.playbackPositionMs,loop) {
    if(loop && state.isPlaying && state.playbackPositionMs>=span.endInclusive) seek(span.start.toLong())
  }
  Text("P.${clip.pageIndex+1}　${(span.start/1000).toInt()}〜${(span.endInclusive/1000).toInt()}秒　筆跡をタップすると2秒前から再生")
  val color=MaterialTheme.colorScheme.primary
  if(clip.peaks.isNotEmpty()) Canvas(Modifier.fillMaxWidth().height(44.dp)) {
    val width=size.width/clip.peaks.size
    clip.peaks.forEachIndexed { i,amp ->
      val x=width*(i+.5f)
      val h=(amp/32768f).coerceIn(.03f,1f)*center.y
      drawLine(color.copy(alpha=if(x<=size.width*state.playbackPositionMs/end)1f else .35f),
        Offset(x,center.y-h),Offset(x,center.y+h),width*.75f)
    }
  }
  RangeSlider(span,{span=it;loop=false},valueRange=0f..end.toFloat())
  Row {
    TextButton({seek(span.start.toLong())}){Text("始点へ")}
    FilterChip(loop,{loop=!loop;if(loop)seek(span.start.toLong())},{Text("区間リピート")},enabled=span.endInclusive-span.start>=500)
  }
}
