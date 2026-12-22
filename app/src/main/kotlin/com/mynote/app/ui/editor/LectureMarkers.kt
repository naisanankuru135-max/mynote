package com.mynote.app.ui.editor

import android.widget.VideoView
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.delay

@Composable internal fun LectureMarkers(source:String,video:VideoView?) {
  val prefs=LocalContext.current.getSharedPreferences("lecture74",0)
  val key=remember(source){java.util.UUID.nameUUIDFromBytes(source.toByteArray()).toString()}
  var marks by remember(key){mutableStateOf(prefs.getStringSet(key,emptySet()).orEmpty().toSet())}
  var draft by remember(key){mutableStateOf("")}
  var a by remember(key){mutableIntStateOf(prefs.getInt(key+"a",0))}
  var b by remember(key){mutableIntStateOf(prefs.getInt(key+"b",0))}
  var loop by remember(key){mutableStateOf(false)}
  LaunchedEffect(video,a,b,loop){
    if(video!=null && loop && b>a) while(true) {
      delay(160)
      if(video.isPlaying && video.currentPosition>=b) video.seekTo(a)
    }
  }
  fun save(items:Set<String>) {marks=items;prefs.edit().putStringSet(key,items).apply()}
  Row {
    TextButton({a=video?.currentPosition ?: 0;loop=false;prefs.edit().putInt(key+"a",a).apply()}){Text("始 ${a/1000}秒")}
    TextButton({b=video?.currentPosition ?: 0;loop=false;prefs.edit().putInt(key+"b",b).apply()}){Text("終 ${b/1000}秒")}
    TextButton({loop=!loop;if(loop){video?.seekTo(a);video?.start()}},enabled=b>a){Text(if(loop)"解除" else "反復")}
  }
  OutlinedTextField(draft,{draft=it.take(300)},label={Text("この端末に時刻付きメモ")})
  TextButton({save(marks+"${video?.currentPosition ?: 0}:$draft");draft=""},enabled=video!=null && draft.isNotBlank()){Text("現在位置に保存")}
  marks.sortedBy{it.substringBefore(':').toIntOrNull()}.forEach { entry ->
    val ms=entry.substringBefore(':').toIntOrNull() ?: return@forEach
    Row {
      TextButton({loop=false;video?.seekTo(ms);video?.start()},androidx.compose.ui.Modifier.weight(1f)){Text("${ms/1000}秒　${entry.substringAfter(':')}")}
      TextButton({save(marks-entry)}){Text("削除")}
    }
  }
}
