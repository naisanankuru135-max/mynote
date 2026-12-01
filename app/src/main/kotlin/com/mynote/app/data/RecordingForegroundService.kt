package com.mynote.app.data

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder

/**
 * Keeps microphone recording alive cleanly even when the screen turns off or the user
 * briefly switches apps during lectures (Ticket N-05).
 */
class RecordingForegroundService : Service() {

  override fun onBind(intent: Intent?): IBinder? = null

  override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
    if (intent?.action == ACTION_STOP) {
      stopForeground(STOP_FOREGROUND_REMOVE)
      stopSelf()
      return START_NOT_STICKY
    }
    ensureChannel()
    val notification = Notification.Builder(this, CHANNEL_ID)
      .setContentTitle("MyNote 録音中")
      .setContentText("バックグラウンドで講義音声を録音しています")
      .setSmallIcon(android.R.drawable.ic_btn_speak_now)
      .setOngoing(true)
      .build()
    try {
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)
      } else {
        startForeground(NOTIFICATION_ID, notification)
      }
    } catch (_: SecurityException) {
      stopSelf()
    }
    return START_STICKY
  }

  private fun ensureChannel() {
    val mgr = getSystemService(NotificationManager::class.java) ?: return
    if (mgr.getNotificationChannel(CHANNEL_ID) == null) {
      mgr.createNotificationChannel(
        NotificationChannel(
          CHANNEL_ID,
          "講義録音",
          NotificationManager.IMPORTANCE_LOW,
        ),
      )
    }
  }

  companion object {
    private const val CHANNEL_ID = "mynote_recording"
    private const val NOTIFICATION_ID = 4102
    private const val ACTION_STOP = "com.mynote.app.ACTION_STOP_RECORDING_SVC"

    fun start(context: Context) {
      runCatching {
        val intent = Intent(context, RecordingForegroundService::class.java)
        context.startForegroundService(intent)
      }
    }

    fun stop(context: Context) {
      runCatching {
        val intent = Intent(context, RecordingForegroundService::class.java).setAction(ACTION_STOP)
        context.stopService(intent)
      }
    }
  }
}
