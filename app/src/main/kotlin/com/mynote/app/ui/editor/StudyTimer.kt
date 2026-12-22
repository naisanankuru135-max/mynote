package com.mynote.app.ui.editor

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

internal fun Context.timerPrefs()=getSharedPreferences("studyTimer74",0)
internal fun Context.notifyStudyEnd(message:String) {
  if(!timerPrefs().getBoolean("notify",false)) return
  val manager=getSystemService(NotificationManager::class.java) ?: return
  if(!manager.areNotificationsEnabled()) return
  runCatching {
    manager.createNotificationChannel(NotificationChannel("studyEnd","集中・休憩の終了",NotificationManager.IMPORTANCE_DEFAULT))
    manager.notify(740,android.app.Notification.Builder(this,"studyEnd")
      .setSmallIcon(android.R.drawable.ic_lock_idle_alarm).setContentTitle("MyNote")
      .setContentText(message).setAutoCancel(true).build())
  }
}

@Composable internal fun StudyTimerSettings() {
  val ctx=LocalContext.current
  val prefs=ctx.timerPrefs()
  var notify by remember {mutableStateOf(prefs.getBoolean("notify",false))}
  var rest by remember {mutableStateOf(prefs.getBoolean("rest",false))}
  val ask=androidx.activity.compose.rememberLauncherForActivityResult(
    androidx.activity.result.contract.ActivityResultContracts.RequestPermission()) {
    notify=it
    prefs.edit().putBoolean("notify",it).apply()
  }
  Column(Modifier.width(245.dp).padding(horizontal=12.dp)) {
    SettingSwitch("終了を通知",notify){
      if(!notify && android.os.Build.VERSION.SDK_INT>=33) ask.launch(android.Manifest.permission.POST_NOTIFICATIONS)
      else {notify=!notify;prefs.edit().putBoolean("notify",notify).apply()}
    }
    SettingSwitch("終了後に5分休憩",rest){
      rest=!rest;prefs.edit().putBoolean("rest",rest).apply()
    }
    Text("環境音は終了時に止まります。通知はアプリ動作中のみ。",style=MaterialTheme.typography.bodySmall)
  }
}

@Composable internal fun ProcessingNotice(summary:Boolean) {
  val ctx=LocalContext.current
  val online by produceState(true) {
    val cm=ctx.getSystemService(ConnectivityManager::class.java)
    while(true) {
      value=cm?.getNetworkCapabilities(cm.activeNetwork)?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)==true
      kotlinx.coroutines.delay(1500)
    }
  }
  Text((if(!online)"通信待ち" else if(summary)"文字起こしを要約中" else "AI処理中")+"　原音と確定した文字は保持されます")
}
