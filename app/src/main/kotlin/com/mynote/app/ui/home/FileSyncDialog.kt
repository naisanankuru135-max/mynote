package com.mynote.app.ui.home

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mynote.app.data.SingleFileSync
import com.mynote.app.data.VaultVersion
import java.text.DateFormat
import java.util.Date

@Composable
internal fun FileSyncDialog(close: () -> Unit) {
  val context = LocalContext.current
  val state by SingleFileSync.status.collectAsState()
  val create = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) {
    if (it != null) SingleFileSync.link(context,it,true)
  }
  val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) {
    if (it != null) SingleFileSync.link(context,it,false)
  }
  var disconnect by remember { mutableStateOf(false) }
  var restore by remember { mutableStateOf<VaultVersion?>(null) }
  fun date(ms: Long) = DateFormat.getDateTimeInstance(DateFormat.SHORT,DateFormat.SHORT).format(Date(ms))
  val linked = state.name.isNotBlank()
  AlertDialog(onDismissRequest = close, title = { Text("端末間の同期") }, text = {
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),verticalArrangement = Arrangement.spacedBy(8.dp)) {
      if (linked) Text(state.name, maxLines = 2, overflow = TextOverflow.Ellipsis,style = MaterialTheme.typography.titleMedium)
      if (state.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
      Text(state.message, color = if (state.failed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary)
      if (linked && state.kind == "file") Text("MyNoteが確認できるのは選択したファイルまでです。別端末で開く前に、Driveなどの転送完了を確認してください。",style = MaterialTheme.typography.bodySmall)
      if (state.last > 0) Text("ファイルの最終確認　" + date(state.last),style = MaterialTheme.typography.bodySmall)
      if (!linked) {
        Text("同じWi-Fi、WebDAV、1ファイル同期から選べます。")
        Text("ロックしたノートも含む全冊を、過去の版とともに暗号化せず保存します。端末内にも復元用に同じ容量を使います。自分だけが使える場所を選んでください。既存ファイルを開くと端末の全冊も合流します。")
      }
      Row(verticalAlignment = Alignment.CenterVertically) {
        Text("自動同期",Modifier.weight(1f))
        Switch(state.automatic,{ SingleFileSync.configure(context,it,state.wifi) }, enabled = !state.busy)
      }
      Text("起動時・編集終了後と定期的に確認。ノートを開いている間は待機します。",style = MaterialTheme.typography.bodySmall)
      if (state.kind != "host" && state.kind != "peer") Row(verticalAlignment = Alignment.CenterVertically) {
        Text("Wi-Fi接続時のみ",Modifier.weight(1f))
        Switch(state.wifi,{ SingleFileSync.configure(context,state.automatic,it) },enabled = !state.busy)
      }
      if (!linked) {
        RemoteSetup(state)
        HorizontalDivider()
        Text("1ファイル同期",style = MaterialTheme.typography.labelLarge)
        Text("1台目で新規作成し、2台目で同じファイルを開きます。端末間の転送は保存先や外部アプリに依存します。",style = MaterialTheme.typography.bodySmall)
        Button({ create.launch("MyNote.mynote") },Modifier.fillMaxWidth()) { Text("同期ファイルを新規作成") }
        OutlinedButton({ open.launch(arrayOf("*/*")) },Modifier.fillMaxWidth()) { Text("既存の同期ファイルを開く") }
      } else {
        Button({ SingleFileSync.now(context) },Modifier.fillMaxWidth(),enabled = !state.busy) {
          Text(if (state.failed) "再試行" else "今すぐ同期")
        }
        RemoteInfo(state,::date)
        OutlinedButton({ SingleFileSync.now(context,history = true) },Modifier.fillMaxWidth(),enabled = !state.busy) {
          Text("過去の版から復元")
        }
        state.history.forEachIndexed { i, version ->
          TextButton({ restore = version },enabled = version.count > 0 && !state.busy) {
            Text((if (i == 0) "最新　" else "") + date(version.time) + "　" + version.count + "冊")
          }
        }
        TextButton({ disconnect = true },enabled = !state.busy) { Text("この端末の同期を解除") }
      }
      HorizontalDivider()
      Text("同じページの競合は「競合・」の別冊に残します。",style = MaterialTheme.typography.bodySmall)
      if (state.kind == "file") Text("追記とロックができる保存先が必要です。Driveなどで使えない場合は、端末内のファイルと外部同期アプリを併用できます。",style = MaterialTheme.typography.bodySmall)
    }
  },confirmButton = { TextButton(close) { Text("閉じる") } })
  if (disconnect) AlertDialog(onDismissRequest = { disconnect = false },
    title = { Text("同期を解除しますか？") },
    text = { Text(if (state.kind == "host") "親端末の共有ファイルと履歴を削除し、接続コードを無効にします。端末のノートは残ります。先に子端末の同期を完了してください。" else "端末のノートと同期先のファイルは残ります。端末内の復元用コピーは削除され、未送信の変更は同期されません。") },
    confirmButton = { TextButton({ disconnect = false; SingleFileSync.disconnect(context) }) { Text("解除する") } },
    dismissButton = { TextButton({ disconnect = false }) { Text("戻る") } })
  restore?.let { version ->
    AlertDialog(onDismissRequest = { restore = null },title = { Text("コピーを追加しますか？") },
      text = { Text(date(version.time) + " の全" + version.count + "冊を「復元・」として追加します。現在のノートは残り、次回はコピーも同期されます。") },
      confirmButton = { TextButton({ restore = null; SingleFileSync.now(context,restore = version.anchor) }) { Text("コピーを復元") } },
      dismissButton = { TextButton({ restore = null }) { Text("戻る") } })
  }
}
