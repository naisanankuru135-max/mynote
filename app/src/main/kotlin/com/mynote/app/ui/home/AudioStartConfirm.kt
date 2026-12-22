package com.mynote.app.ui.home

import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts

@Composable internal fun AudioStartConfirm(folder:String, close:()->Unit, create:()->Unit) {
  var refused by remember { mutableStateOf(false) }
  val request = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
    if(it) create() else refused=true
  }
  AlertDialog(onDismissRequest=close,title={Text("音声・講義ノート")},
    text={Text("保存先　$folder\n横罫の1ページ目を開きます。録音開始はマイクから。" +
      if(refused) "\nマイクの許可が必要です。まだノートは作成していません。" else "")},
    confirmButton={TextButton({request.launch(android.Manifest.permission.RECORD_AUDIO)}){Text("マイクを確認して作成")}},
    dismissButton={TextButton(close){Text("キャンセル")}})
}
