package com.mynote.app.ui.home

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.mynote.app.data.EmailToNoteConfig

/**
 * G-41: Email-to-Note Automatic Ingestion Dialog (.eml file import + IMAPS forwarding inbox).
 */
@Composable
fun EmailToNoteDialog(
  config: EmailToNoteConfig,
  isBusy: Boolean,
  onSaveConfig: (EmailToNoteConfig) -> Unit,
  onFetchImapNow: (EmailToNoteConfig, password: String) -> Unit,
  onImportEmlFile: () -> Unit,
  onDismiss: () -> Unit,
) {
  var host by remember { mutableStateOf(config.imapHost) }
  var portText by remember { mutableStateOf(config.imapPort.toString()) }
  var username by remember { mutableStateOf(config.username) }
  var subjectTag by remember { mutableStateOf(config.subjectTag) }
  var password by remember { mutableStateOf("") }

  var inbox by remember { mutableStateOf(false) }
  fun currentCfg(): EmailToNoteConfig = config.copy(
    enabled = true,
    imapHost = host.trim(),
    imapPort = portText.toIntOrNull() ?: 993,
    username = username.trim(),
    subjectTag = subjectTag.trim(),
  )

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("メール自動取込 (Email-to-Note)") },
    text = {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .heightIn(max = 420.dp)
          .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Text("端末のファイル")
        FilledTonalButton(onClick = onImportEmlFile, modifier = Modifier.fillMaxWidth()) {
          Text(".eml メールファイルを取込")
        }
        HorizontalDivider()
        TextButton({ inbox = !inbox }) { Text(if (inbox) "受信箱の設定を閉じる" else "受信箱に接続 ▾") }
        if (inbox) {
        Text("IMAPS 転送受信設定", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedTextField(
            value = host,
            onValueChange = { host = it },
            label = { Text("IMAPホスト") },
            singleLine = true,
            modifier = Modifier.weight(2f),
          )
          OutlinedTextField(
            value = portText,
            onValueChange = { portText = it },
            label = { Text("ポート") },
            singleLine = true,
            modifier = Modifier.weight(1f),
          )
        }
        OutlinedTextField(
          value = username,
          onValueChange = { username = it },
          label = { Text("受信メールアドレス") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
          value = password,
          onValueChange = { password = it },
          label = { Text("アプリパスワード（実行時のみ使用・端末未保存）") },
          visualTransformation = PasswordVisualTransformation(),
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
          value = subjectTag,
          onValueChange = { subjectTag = it },
          label = { Text("件名フィルタ (空欄で全未読取込)") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
        }
        if (isBusy) CircularProgressIndicator()
      }
    },
    confirmButton = {
      if (inbox) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(onClick = { onSaveConfig(currentCfg()) }) { Text("設定保存") }
        TextButton({ onSaveConfig(EmailToNoteConfig()); onDismiss() }) { Text("接続解除") }
        Button(
          enabled = !isBusy,
          onClick = { onFetchImapNow(currentCfg(), password) },
        ) { Text("今すぐ受信取込") }
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text("閉じる") }
    },
  )
}

/**
 * C-26 + G-44: Home-level E-Ink Optimization & Windows / Mac / Web LAN Companion Control Dialog.
 */
@Composable
fun EinkAndCompanionDialog(
  einkEnabled: Boolean,
  isServerRunning: Boolean,
  serverUrl: String,
  onToggleEinkMode: (Boolean) -> Unit,
  onToggleCompanionServer: () -> Unit,
  onDismiss: () -> Unit,
) {
  @Suppress("DEPRECATION")
  var pc by remember { mutableStateOf(isServerRunning) }
  val clipboard = LocalClipboardManager.current
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("E-Ink 最適化 ＆ PC / Web 連携") },
    text = {
      Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row {
          androidx.compose.material3.FilterChip(!pc, { pc = false }, { Text("電子ペーパー") })
          androidx.compose.material3.FilterChip(pc, { pc = true }, { Text(if (isServerRunning) "PC 受付中" else "PC 接続") })
        }
        if (!pc) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
          Column(modifier = Modifier.weight(1f)) {
            com.mynote.app.ui.editor.PaperContrastSamples()
            Text("E-Ink 高コントラスト＆低遅延", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
            Text("白黒純色 UI ＋ アニメ停止 ＋ 色名バッジ表示", style = MaterialTheme.typography.bodySmall)
          }
          Switch(checked = einkEnabled, onCheckedChange = onToggleEinkMode)
        }
        } else {
        Text("Windows / Mac / Web コンパニオンサーバー", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
        Text("同一 Wi-Fi 上の PC・Mac ブラウザから全ノート閲覧・全文検索・ライブ追記・PDF取得ができます。", style = MaterialTheme.typography.bodySmall)
        Button(onClick = onToggleCompanionServer, modifier = Modifier.fillMaxWidth()) {
          Text(if (isServerRunning) "コンパニオンサーバーを停止" else "コンパニオンサーバーを起動")
        }
        if (isServerRunning) {
          val pin = com.mynote.app.data.LocalHttpMirrorServer.sessionToken
          val companionUrl = "$serverUrl/companion?token=$pin"
          Surface(
            color = MaterialTheme.colorScheme.secondaryContainer,
            shape = RoundedCornerShape(8.dp),
            modifier = Modifier
              .fillMaxWidth()
              .clickable { clipboard.setText(AnnotatedString(companionUrl)) },
          ) {
            Text("PC/Web URL (認証PIN: $pin / タップでコピー):\n$companionUrl", style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(10.dp))
          }
        }
      }
      }
    },
    confirmButton = {
      TextButton(onClick = onDismiss) { Text("閉じる") }
    },
  )
}
