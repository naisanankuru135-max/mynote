package com.mynote.app.ui.home

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import com.mynote.app.data.*
import com.mynote.app.data.EmailToNoteManager.ParsedEmailMessage
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.first

@Composable
internal fun MailReview(mail:List<ParsedEmailMessage>,close:()->Unit,save:(List<ParsedEmailMessage>)->Unit) {
  var filter by remember(mail){mutableStateOf("")}
  var days by remember(mail){mutableIntStateOf(0)}
  val cutoff=remember(days){ java.time.LocalDate.now().minusDays((days-1).toLong()) }
  val dates=remember(mail){ mail.map { mailDate(it.date) } }
  var include by remember(mail){mutableStateOf(true)}
  var skip by remember(mail){mutableStateOf(emptySet<Int>())}
  val chosen=mail.indices.filter { i ->
    mail[i].from.contains(filter.trim(),true) && (days==0 || dates[i]?.isBefore(cutoff)==false)
  }
  val selected=chosen.filterNot { it in skip }
  AlertDialog(onDismissRequest=close,title={Text("メールを選ぶ")},text={
    Column(Modifier.verticalScroll(rememberScrollState())) {
      OutlinedTextField(filter,{filter=it},label={Text("差出人で絞り込み")})
      Row { listOf(0,7,30).forEach { n ->
        TextButton({days=n}) {Text((if(days==n)"✓ " else "")+if(n==0)"全期間" else "${n}日")}
      } }
      if(days!=0 && dates.any {it==null}) Text("日付不明のメールは全期間で確認できます")
      Row { Checkbox(include,{include=it}); Text("添付を含める（PDF付きは先頭のPDFのみ）") }
      Text("日付を確認して選択してください。この端末で取り込み済みの同じ内容はスキップします。")
      if(chosen.isEmpty()) Text("差出人と期間に一致するメールはありません")
      chosen.forEach { i ->
        val msg=mail[i]
        Row {
          Checkbox(i !in skip,{ skip=if(it) skip-i else skip+i })
          Text("${msg.subject}\n${msg.from}  ${msg.date}\nPDF ${msg.pdfAttachments.size}・画像 ${msg.imageAttachments.size}")
        }
      }
    }
  },confirmButton={Button({save(selected.map { if(include) mail[it] else mail[it].copy(pdfAttachments=emptyList(),imageAttachments=emptyList()) })},enabled=selected.isNotEmpty()){Text("${selected.size}件を取り込む")}},
    dismissButton={TextButton(close){Text("キャンセル")}})
}

@Composable
internal fun RecoveryMenu(repo:NotebookRepository,backup:()->Unit,busy:Boolean) {
  var expanded by remember { mutableStateOf(false) }
  val scope=rememberCoroutineScope()
  var message by remember { mutableStateOf("") }
  var copying by remember { mutableStateOf(false) }
  TextButton({expanded=!expanded}) { Text("復元・公開範囲 "+if(expanded)"閉じる" else "を見る") }
  if(!expanded) return
  val sharing by LocalHttpMirrorServer.running.collectAsState()
  val clients by MirrorAccess.clients.collectAsState()
  if(sharing) {
    Text("Web共有中　接続中の端末 ${clients.values.count {it.approved}} 台")
    Text("施錠中のノートとフォルダはWeb共有の対象外です。")
    OutlinedButton({ LocalHttpMirrorServer.stop() }) { Text("すべてのWeb共有を停止") }
  } else Text("Web共有は停止中です")
  Text("アプリ内のロックは出力ファイルを暗号化しません。同期とバックアップには非公開の保存先を使ってください。通知・ウィジェットに見出しが出る場合があります。端末のロックも併用してください。")
  OutlinedButton(backup,enabled=!busy&&!copying){Text("バックアップを読み込む")}
  Text("同期の版は下の履歴から、端末内の版はここから別冊に復元できます。施錠中のノートは解除後に各ノートの履歴から開いてください。")
  if(message.isNotBlank()) Text(message)
  val books by produceState<List<NotebookMeta>?>(null,repo) {
    value=runCatching { val tree=repo.folders.first().associateBy { it.id }; repo.listNotebooks().filter { it.canPreview(tree) } }
      .getOrElse { message="一覧を読み込めません"; emptyList() }
  }
  var selected by remember { mutableStateOf<NotebookMeta?>(null) }
  val book=selected
  if(book==null) {
    if(books.isNullOrEmpty()) Text(if(books==null)"確認中…" else "対象のノートはありません")
    books?.forEach { b -> TextButton({selected=b}){Text(b.title)} }
  } else {
    TextButton({selected=null},enabled=!copying){ Text("← 一覧へ・"+book.title) }
    val versions by produceState<List<NotebookSnapshotMeta>?>(null,book) {
      value=SnapshotHistoryManager.listSnapshots(repo.getNotebookDir(book.id))
    }
    if(versions?.isEmpty()==true) Text("端末内の履歴はありません")
    versions?.forEach { version ->
      OutlinedButton({
        copying=true
        scope.launch {
          try {
            val current=repo.listNotebooks().single { it.id==book.id }
            require(current.canPreview(repo.folders.first().associateBy { it.id }))
            message="別冊に復元しました・"+requireNotNull(repo.versionCopy(book.id,version.id)).title
          } catch(e:Exception) { message=e.message ?: "復元できません。元のノートは残っています" }
          finally { copying=false }
        }
      },enabled=!busy&&!copying){ Text(java.text.DateFormat.getDateTimeInstance().format(java.util.Date(version.createdAtMs))+"・${version.pageCount}頁・${version.strokeCount}画を別冊へ") }
    }
  }
}

internal fun mailDate(header:String):java.time.LocalDate? = runCatching {
  java.time.ZonedDateTime.parse(header.substringBefore('(').trim(),
    java.time.format.DateTimeFormatter.RFC_1123_DATE_TIME)
    .withZoneSameInstant(java.time.ZoneId.systemDefault()).toLocalDate()
}.getOrNull()
