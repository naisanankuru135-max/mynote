package com.mynote.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.mynote.app.data.*

@Composable
internal fun MirrorControls(book:String?,pc:Boolean) {
  val clients by MirrorAccess.clients.collectAsState()
  var minute by remember {mutableLongStateOf(0)}
  var choice by remember { mutableStateOf(MirrorAccess.selected) }
  var choosing by remember { mutableStateOf(false) }
  var limit by remember { mutableIntStateOf(10) }
  fun select(ids:Set<String>?) { choice=ids; MirrorAccess.selected=ids }
  var edit by remember {mutableStateOf(MirrorAccess.ownerCanEdit)}
  LaunchedEffect(Unit) {
    while(true) {
      minute=(MirrorAccess.ends-System.currentTimeMillis()+59999L)/60000
      kotlinx.coroutines.delay(2000)
    }
  }
  if(!LocalHttpMirrorServer.isRunning){Text("共有を終了しました。もう一度開始してください");return}
  Text("あと約$minute 分で終了します")
  Text("この端末専用の証明書です。PC側の証明書のSHA-256と一致しない場合は接続しないでください。")
  Text(MirrorTls.fingerprint,style=MaterialTheme.typography.bodySmall)
  if(pc) {
    Text("自分のPCに表示　"+(choice?.let { "${it.size}冊を選択中" } ?: "ロックされていない全冊"))
    TextButton({ choosing=!choosing }) { Text(if(choosing)"選択を閉じる" else "公開するノートを選ぶ") }
    if(choosing) {
      val books by produceState<List<NotebookMeta>?>(null) {
        value=runCatching { LocalHttpMirrorServer.shareableBooks() }.getOrDefault(emptyList())
      }
      if(book!=null) TextButton({select(setOf(book))}) { Text("この1冊のみ") }
      TextButton({select(null)}) { Text("ロックされていない全冊") }
      TextButton({select(emptySet())}) { Text("すべて外す") }
      if(books.isNullOrEmpty()) Text(if(books==null)"確認中…" else "共有できるノートがありません")
      books?.take(limit)?.forEach { note ->
        Row(verticalAlignment=Alignment.CenterVertically) {
          Checkbox(choice?.contains(note.id) ?: true,{ show ->
            val current=choice ?: books.orEmpty().map { it.id }.toSet()
            select(if(show)current+note.id else current-note.id)
          })
          Text(note.title)
        }
      }
      if(books.orEmpty().size>limit) TextButton({limit+=10}) { Text("次の10冊") }
    }
    Row(verticalAlignment=Alignment.CenterVertically) {
      Text("自分のPCからの編集を許可",Modifier.weight(1f))
      Switch(edit,{ edit=it;MirrorAccess.ownerCanEdit=it })
    }
    Text("接続コード　"+MirrorAccess.code,style=MaterialTheme.typography.titleMedium)
    Text("PCで入力後、ここで接続を許可してください。コードは1回限りです。")
  }
  clients.forEach { (ticket,client) ->
    Row(verticalAlignment=Alignment.CenterVertically) {
      Text(client.ip+if(client.invitation!=null)" ゲスト" else " PC",Modifier.weight(1f))
      if(!client.approved) TextButton({MirrorAccess.approve(ticket)}){Text("許可")}
      TextButton({MirrorAccess.disconnect(ticket)}){Text(if(client.approved)"切断" else "拒否")}
    }
  }
}
