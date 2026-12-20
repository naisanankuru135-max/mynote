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
  val exportCopy = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) {
    if (it != null) SingleFileSync.exportFramedCopy(context,it)
  }
  val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) {
    if (it != null) SingleFileSync.link(context,it,false)
  }
  var streamWarning by remember { mutableStateOf(false) }
  var disconnect by remember { mutableStateOf(false) }
  var restore by remember { mutableStateOf<VaultVersion?>(null) }
  fun date(ms: Long) = DateFormat.getDateTimeInstance(DateFormat.SHORT,DateFormat.SHORT).format(Date(ms))
  LaunchedEffect(Unit) { SingleFileSync.listRetained(context) }
  val linked = state.name.isNotBlank()
  AlertDialog(onDismissRequest = close, title = { Text("端末間の同期") }, text = {
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),verticalArrangement = Arrangement.spacedBy(8.dp)) {
      if (linked) Text(state.name, maxLines = 2, overflow = TextOverflow.Ellipsis,style = MaterialTheme.typography.titleMedium)
      if (state.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
      Text(state.message, color = if (state.failed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary)
      if (linked && state.kind == "file") {
        if (state.stream) {
          Text("互換モード・更新時はファイル全体を転送します。同時編集を避けてください。")
          TextButton({ SingleFileSync.setStreamMode(context,false) },enabled = !state.busy) { Text("通常モードに戻す") }
        } else if (state.offerStream) {
          OutlinedButton({ streamWarning = true },Modifier.fillMaxWidth(),enabled = !state.busy) {
            Text("互換モードで再試行")
          }
        }
        if (state.delivery.isNotBlank()) Text(state.delivery, style = MaterialTheme.typography.labelLarge,
          color = if (state.awaiting) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.primary)
        if (state.refresh.isNotBlank()) Text(state.refresh,style = MaterialTheme.typography.bodySmall)
        if (state.format == 1) {
          Text("旧形式もそのまま使用できます。DriveでPDFと表示される場合は、全端末で同期を済ませてから履歴付きのコピーを作れます。同期先は自動で切り替わりません。",style = MaterialTheme.typography.bodySmall)
          OutlinedButton({ exportCopy.launch("MyNote-Sync.mynote") },Modifier.fillMaxWidth(),enabled = !state.busy) {
            Text("新形式のコピーを作成")
          }
        }
        Text("新形式は全端末で6.9.3以降が必要です。受信記録は相手の取り込み後に届きます。",style = MaterialTheme.typography.bodySmall)
      }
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
        Text("Google Drive・1ファイル同期",style = MaterialTheme.typography.labelLarge)
        Text("全端末を6.9.3以降に更新してください。1台目で保存先にDriveを選び、2台目で同じファイルを開きます。MyNoteのGoogle認証は不要です。Driveの対応状況によって利用できない場合があります。",style = MaterialTheme.typography.bodySmall)
        Button({ create.launch("MyNote-Sync.mynote") },Modifier.fillMaxWidth()) { Text("同期ファイルを新規作成") }
        OutlinedButton({ open.launch(arrayOf("*/*")) },Modifier.fillMaxWidth()) { Text("既存の同期ファイルを開く") }
        HorizontalDivider()
        RemoteSetup(state)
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
      if (state.retained.isNotEmpty()) {
        Text("端末に保護した未確認の版",style = MaterialTheme.typography.labelLarge)
        Text("保存先の変更や同期解除の前に退避しました。復元すると別冊として追加されます。",style = MaterialTheme.typography.bodySmall)
        state.retained.forEach { version ->
          TextButton({ restore = version },enabled = version.count > 0 && !state.busy) {
            Text(date(version.time) + "　" + version.count + "冊を復元")
          }
        }
      }
      Text("同じページの競合は「競合・」の別冊に残します。",style = MaterialTheme.typography.bodySmall)
      if (state.kind == "file" && !state.stream) Text("通常モードの保存先には位置指定の読み書きとロックが必要です。失敗時は端末のノートを残して再試行します。",style = MaterialTheme.typography.bodySmall)
    }
  },confirmButton = { TextButton(close) { Text("閉じる") } })
  if (streamWarning) AlertDialog(onDismissRequest = { streamWarning = false },
    title = { Text("互換モードを使いますか？") },
    text = { Text("通常の追記ができない保存先向けです。読み込みと保存のたびにファイル全体を転送します。保存直前にも内容を確認しますが、同時更新や通信中断で同期先のデータが消える可能性があります。事前に別の場所にバックアップし、両端末で同時に編集しないでください。自動同期にも適用されます。") },
    confirmButton = { TextButton({ streamWarning = false; SingleFileSync.setStreamMode(context,true) }) { Text("互換モードで再試行") } },
    dismissButton = { TextButton({ streamWarning = false }) { Text("キャンセル") } })
  if (disconnect) AlertDialog(onDismissRequest = { disconnect = false },
    title = { Text("同期を解除しますか？") },
    text = { Text(if (state.kind == "host") "親端末の共有ファイルと履歴を削除し、接続コードを無効にします。端末のノートは残ります。先に子端末の同期を完了してください。" else "端末のノートと同期先のファイルは残ります。端末内の復元用コピーは削除されます。受信未確認の書き込みはこの端末で保護します。") },
    confirmButton = { TextButton({ disconnect = false; SingleFileSync.disconnect(context) }) { Text("解除する") } },
    dismissButton = { TextButton({ disconnect = false }) { Text("戻る") } })
  restore?.let { version ->
    AlertDialog(onDismissRequest = { restore = null },title = { Text("コピーを追加しますか？") },
      text = { Text(date(version.time) + " の全" + version.count + "冊を「復元・」として追加します。現在のノートは残り、次回はコピーも同期されます。") },
      confirmButton = { TextButton({ restore = null; if (version.retained) SingleFileSync.restoreRetained(context,version) else SingleFileSync.now(context,restore = version.anchor) }) { Text("コピーを復元") } },
      dismissButton = { TextButton({ restore = null }) { Text("戻る") } })
  }
}
