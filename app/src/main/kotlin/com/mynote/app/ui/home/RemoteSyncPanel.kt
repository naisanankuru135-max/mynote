package com.mynote.app.ui.home

import android.content.ClipData
import android.content.ClipboardManager
import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.mynote.app.data.SingleFileSync
import com.mynote.app.data.VaultStatus
import kotlinx.coroutines.delay

@Composable
internal fun RemoteSetup(state: VaultStatus) {
  val context = LocalContext.current
  var method by remember { mutableStateOf("") }
  var address by remember(method) { mutableStateOf("") }
  var user by remember(method) { mutableStateOf("") }
  var password by remember(method) { mutableStateOf("") }
  val width = Modifier.fillMaxWidth()
  fun choose(value: String) { method = if (method == value) "" else value }
  OutlinedButton({ choose("wifi") },width,enabled = !state.busy) { Text("同じWi-Fiで2台をつなぐ") }
  if (method == "wifi") {
    Text("親端末で共有を開始し、表示される接続コードをもう一方の端末に渡します。同期中は親端末でMyNoteを開いてください。",style = MaterialTheme.typography.bodySmall)
    Button({ SingleFileSync.connect(context,"host") },width,enabled = !state.busy) { Text("この端末を親にする") }
    OutlinedTextField(address,{ address = it.take(256) },width,label = { Text("親の接続コード") },
      singleLine = true,visualTransformation = PasswordVisualTransformation())
    FilledTonalButton({ SingleFileSync.connect(context,"peer",address) },width,
      enabled = !state.busy && address.isNotBlank()) { Text("子として接続し、全冊を統合") }
  }
  OutlinedButton({ choose("dav") },width,enabled = !state.busy) { Text("WebDAVで自動同期") }
  if (method == "dav") {
    Text("自分専用のHTTPSフォルダを両端末で指定します。接続時に一時ファイルで上書き防止を確認し、MyNote.mynote に全冊を統合します。",style = MaterialTheme.typography.bodySmall)
    OutlinedTextField(address,{ address = it },width,label = { Text("フォルダURL（https://）") },singleLine = true)
    OutlinedTextField(user,{ user = it },width,label = { Text("ユーザー名") },singleLine = true)
    OutlinedTextField(password,{ password = it },width,label = { Text("アプリ用パスワード") },
      singleLine = true,visualTransformation = PasswordVisualTransformation())
    Button({ SingleFileSync.connect(context,"dav",address,user,password) },width,
      enabled = !state.busy && address.isNotBlank() && user.isNotBlank() && password.isNotEmpty()) {
      Text("診断して同期を開始")
    }
  }
  if (method.isNotEmpty() && state.failed) Text(state.message,color = MaterialTheme.colorScheme.error)
}

@Composable
internal fun RemoteInfo(state: VaultStatus, date: (Long) -> String) {
  val context = LocalContext.current
  val now by produceState(System.currentTimeMillis()) { while (true) { delay(30000); value = System.currentTimeMillis() } }
  if (state.kind == "peer" && state.failed) {
    var code by remember { mutableStateOf("") }
    OutlinedTextField(code,{ code = it.take(256) },Modifier.fillMaxWidth(),label = { Text("親の新しい接続コード") },
      singleLine = true,visualTransformation = PasswordVisualTransformation())
    OutlinedButton({ SingleFileSync.updateAddress(context,code) },enabled = !state.busy && code.isNotBlank()) {
      Text("同じ親端末の接続先を更新")
    }
  }
  if (state.kind == "host") {
    Text("親端末でMyNoteを開いている間に接続できます。接続コードを知る人は全冊を読み書きできます。自分の端末だけに渡してください。",style = MaterialTheme.typography.bodySmall)
    if (state.invite.isNotEmpty()) {
      OutlinedButton({
        val clip = ClipData.newPlainText("MyNote",state.invite)
        if (android.os.Build.VERSION.SDK_INT >= 33) clip.description.extras = android.os.PersistableBundle().apply {
          putBoolean("android.content.extra.IS_SENSITIVE",true)
        }
        context.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(clip)
        Toast.makeText(context,"接続コードをコピーしました",Toast.LENGTH_SHORT).show()
      },Modifier.fillMaxWidth()) { Text("接続コードをコピー") }
      OutlinedButton({
        val send = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
          type = "text/plain"
          putExtra(android.content.Intent.EXTRA_TEXT,state.invite)
        }
        runCatching { context.startActivity(android.content.Intent.createChooser(send,"自分の端末にだけ送信")) }
          .onFailure { Toast.makeText(context,"コードをコピーして転送してください",Toast.LENGTH_SHORT).show() }
      },Modifier.fillMaxWidth()) { Text("自分の端末にコードを送る") }
    }
  }
  if (state.diagnosis.isNotBlank()) Text(state.diagnosis,style = MaterialTheme.typography.bodySmall)
  if (state.automatic && state.last > 0 && now - state.last > 45*60000L)
    Text("45分以上、同期先を確認できていません。編集前に「今すぐ同期」で確認してください。",color = MaterialTheme.colorScheme.error)
  if (state.devices.isNotEmpty()) {
    Text("端末別の最終書き込み",style = MaterialTheme.typography.labelLarge)
    for ((device,time) in state.devices)
      Text((if (device == state.device) "この端末" else device) + "　" + date(time),style = MaterialTheme.typography.bodySmall)
    Text("端末の時計に基づく最終書き込みの記録です。",style = MaterialTheme.typography.bodySmall)
  }
  if (state.kind != "folder" && state.saved > 0) Text("前回の自動整理で " + android.text.format.Formatter.formatFileSize(context,state.saved) + " 削減")
}
