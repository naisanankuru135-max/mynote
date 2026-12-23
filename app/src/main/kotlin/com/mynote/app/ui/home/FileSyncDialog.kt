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
internal fun FileSyncDialog(repository:com.mynote.app.data.NotebookRepository,backup:()->Unit,close: () -> Unit) {
  val context = LocalContext.current
  val state by SingleFileSync.status.collectAsState()
  val folder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) {
    if (it != null) SingleFileSync.linkFolder(context,it,false)
  }
  val migration = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) {
    if (it != null) SingleFileSync.linkFolder(context,it,true)
  }
  var migrating by remember { mutableStateOf(false) }
  var shownVersions by remember(state.history) { mutableIntStateOf(8) }
  var showStorage by remember { mutableStateOf(false) }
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
      RecoveryMenu(repository,backup,state.busy)
      if (linked) Text(state.name, maxLines = 2, overflow = TextOverflow.Ellipsis,style = MaterialTheme.typography.titleMedium)
      if (state.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
      if(state.busy && state.kind=="folder" && state.message.startsWith("フォルダの変更"))
        TextButton({SingleFileSync.pauseFolder()}){Text("今回の同期を中断")}
      Text(state.message, color = if (state.failed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary)
      if (!linked) {
        Text("フォルダ同期（おすすめ）",style = MaterialTheme.typography.titleMedium)
        Text("Google ドライブの「マイドライブ」内に専用の空フォルダを作成。2台目からは同じフォルダを選びます。普段は変更分を追加し、古い版を定期的に整理します。")
        Text("ロックしたノートも含め、全冊と履歴が暗号化されずに保存されます。非公開の専用フォルダを選んでください。",style = MaterialTheme.typography.bodySmall)
        Button({ folder.launch(null) },Modifier.fillMaxWidth(),enabled = !state.busy) { Text("同期フォルダを選ぶ") }
      }
      if (linked && state.kind == "folder") {
        if(state.delivery.isNotBlank()) Text(state.delivery)
        if(state.awaiting) Text("別端末で同期してから、この端末でもう一度確認してください。")
        Text("フォルダ同期・差分転送",style = MaterialTheme.typography.labelLarge)
        Text("全端末を6.9.6以降に更新してください。履歴は自動でまとめます。同期用ファイルは直接変更・削除しないでください。",style = MaterialTheme.typography.bodySmall)
        OutlinedButton({ showStorage = !showStorage }, Modifier.fillMaxWidth()) {
          Text(if (showStorage) "同期ストレージを閉じる" else "同期ストレージを管理")
        }
        if (showStorage) {
          val info = state.storage
          fun size(n: Long) = android.text.format.Formatter.formatFileSize(context,n)
          if (info == null) Text("同期すると使用量を表示します")
          else {
            if(info.notice.isNotBlank()) Text(info.notice,color=MaterialTheme.colorScheme.primary)
            Text("履歴索引　"+size(info.ledgerBytes)+" / 16 MiB")
            Text("再構成の一時領域目安　"+size(info.estimate)+"　端末の空き　"+size(info.available))
            Text("同期先　ファイル ${info.count} 件　使用量 " + size(info.bytes) + if (info.unknown) " 以上" else "")
            Text("保存先の空き容量と実際の通信量は保存先アプリで確認してください。圧縮や再送で表示量と異なる場合があります。",style=MaterialTheme.typography.bodySmall)
            info.detail?.let { detail ->
              Text("現在のノート　" + size(detail.notes))
              Text("PDF・画像・音声など　" + size(detail.attachments))
              Text("端末の復元履歴・管理情報　" + size(detail.history))
              Text("内訳は重複を除いた端末上の値です。保存先の使用量とは異なります。",style = MaterialTheme.typography.bodySmall)
            }
            if (info.versions > 0) Text("前回の再構成で残した版　${info.versions} 世代")
            if (info.waitingBytes > 0) Text("確認・保留中の元データ　" + size(info.waitingBytes))
            Text("統合済み ${info.groups} 組　整理待ち ${info.pending} 組")
          }
          if(!state.automatic) {
            OutlinedButton({SingleFileSync.reviewBranches(context)},enabled=!state.busy) {Text("統合前の候補を確認")}
            var limit by remember(state.candidates) { mutableIntStateOf(10) }
            state.candidates.take(limit).forEach { item ->
              TextButton({SingleFileSync.reviewBranches(context,item)},enabled=!state.busy) {
                Text("候補${item.branch}　${item.label}　${item.pages}ページ　"+date(item.time)+" を別冊に復元")
              }
            }
            if(state.candidates.size>limit) TextButton({limit+=10}) {Text("次の10冊")}
          } else Text("統合前の候補を手動で確認する場合は自動同期をオフにしてください。",style=MaterialTheme.typography.bodySmall)
          Text("機種変更・紛失時は別の場所にコピーを作り、新しい端末で復元を確認してください。元の同期先は自動で解除しません。")
          OutlinedButton({exportCopy.launch("MyNote-Recovery.mynote")},enabled=!state.busy){Text("履歴付きコピーを作成して照合")}
          Text("最終整理　" + if (state.organizedAt > 0) date(state.organizedAt) else "未実施")
          Text("前回の削減量　" + size(state.saved))
          Text("直近8世代と30日分を保持し、31～90日前は週ごとに残します。別端末の確認と7日以上の保留後に元ファイルを整理します。手動でもこの条件を守ります。",style = MaterialTheme.typography.bodySmall)
          Button({ SingleFileSync.organize(context) },Modifier.fillMaxWidth(),enabled = !state.busy) {
            Text("今すぐ同期して整理")
          }
          if (info != null) {
            Text("端末の索引　" + size(info.indexes) + "（上限の目安 16 MiB）")
            Text("消去後の初回同期には時間がかかります。未送信の変更は残ります。",style = MaterialTheme.typography.bodySmall)
            TextButton({ SingleFileSync.clearIndexes(context) },enabled = !state.busy && info.indexes > 0L) {
              Text("再作成できる索引を消去")
            }
          }
        }
      }
      if (linked && state.kind == "file") {
        OutlinedButton({ migrating = true },Modifier.fillMaxWidth(),enabled = !state.busy) {
          Text("フォルダ同期に移行")
        }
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
      if (state.last > 0) Text("同期先の最終確認　" + date(state.last),style = MaterialTheme.typography.bodySmall)
      if (!linked) {
        Text("端末にも復元用の容量が必要です。既存の同期先を選ぶと端末の全冊が合流します。",style = MaterialTheme.typography.bodySmall)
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
        HorizontalDivider()
        Text("従来の1ファイル同期",style = MaterialTheme.typography.labelLarge)
        Text("全端末を6.9.3以降に更新してください。1台目で保存先にDriveを選び、2台目で同じファイルを開きます。MyNoteのGoogle認証は不要です。Driveの対応状況によって利用できない場合があります。",style = MaterialTheme.typography.bodySmall)
        OutlinedButton({ create.launch("MyNote-Sync.mynote") },Modifier.fillMaxWidth(),enabled = !state.busy) { Text("同期ファイルを新規作成") }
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
        state.history.take(shownVersions).forEachIndexed { i, version ->
          TextButton({ restore = version },enabled = version.count > 0 && !state.busy) {
            Text((if (i == 0) "最新　" else "") + date(version.time) + "　" + version.count + "冊")
          }
        }
        if (state.history.size > shownVersions) TextButton({ shownVersions += 8 }) { Text("さらに古い版を表示") }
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
      Text("同じページが競合すると、最終編集時刻が新しいノートで古い方を置き換えます。端末の日時は自動設定にしてください。削除と編集が重なった場合は別冊に保護します。",style = MaterialTheme.typography.bodySmall)
      if (state.kind == "file" && !state.stream) Text("通常モードの保存先には位置指定の読み書きとロックが必要です。失敗時は端末のノートを残して再試行します。",style = MaterialTheme.typography.bodySmall)
    }
  },confirmButton = { TextButton(close) { Text("閉じる") } })
  if (migrating) AlertDialog(onDismissRequest = { migrating = false },
    title = { Text("フォルダ同期に移行") },
    text = { Text("全端末で旧ファイルの同期を済ませ、移行中は編集を止めてください。1台目は非公開の空フォルダを作り、2台目以降も同じフォルダを選びます。ロックしたノートを含む全冊と履歴を暗号化せず保存します。元のファイルは残り、移行後の変更はフォルダだけに保存されます。") },
    confirmButton = { TextButton({ migrating = false; migration.launch(null) }) { Text("移行先を選ぶ") } },
    dismissButton = { TextButton({ migrating = false }) { Text("キャンセル") } })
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
    var only by remember(version){mutableStateOf<String?>(null)}
    var inspect by remember(version){mutableStateOf(false)}
    var details by remember(version){mutableStateOf<List<Pair<String,String>>?>(null)}
    if(inspect) LaunchedEffect(version) {
      details=runCatching { SingleFileSync.versionDetails(context,version) }.getOrDefault(emptyList())
    }
    AlertDialog(onDismissRequest = { restore = null },title = { Text("コピーを追加しますか？") },
      text = {
        Column(Modifier.verticalScroll(rememberScrollState())) {
          Text(date(version.time)+(if(only==null)" の全${version.count}冊" else " の1冊")+"を「復元・」として追加します。現在のノートは残り、次回はコピーも同期されます。")
          if(!inspect) TextButton({inspect=true}){Text("差分を見る・1冊だけ選ぶ")}
          else {
            if(details==null) Text("確認中…")
            if(details?.isEmpty()==true) Text("一覧を確認できません。同期してから再試行してください。")
            TextButton({only=null}){Text(if(only==null)"✓ 全冊" else "全冊")}
            details?.forEach { (id,label) -> TextButton({only=id}) {Text((if(only==id)"✓ " else "")+label)} }
          }
        }
      },
      confirmButton = { TextButton({ restore = null; if (version.retained) SingleFileSync.restoreRetained(context,version,only) else SingleFileSync.now(context,restore = version.anchor,only=only) }) { Text("コピーを復元") } },
      dismissButton = { TextButton({ restore = null }) { Text("戻る") } })
  }
}
