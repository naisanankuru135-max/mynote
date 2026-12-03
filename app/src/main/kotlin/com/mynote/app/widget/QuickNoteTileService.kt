package com.mynote.app.widget

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.mynote.app.MainActivity
import com.mynote.app.ui.overlay.ScreenOffMemoActivity

/**
 * Android Quick Settings Tile launching a fresh MyNote Quick Note from anywhere (Spec Item 32).
 */
class QuickNoteTileService : TileService() {

  override fun onStartListening() {
    super.onStartListening()
    qsTile?.apply {
      state = Tile.STATE_INACTIVE
      label = "MyNote クイックメモ"
      updateTile()
    }
  }

  override fun onClick() {
    super.onClick()
    val launchScreenOff = isLocked
    val intent = if (launchScreenOff) {
      Intent(this, ScreenOffMemoActivity::class.java).apply {
        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
      }
    } else {
      Intent(this, MainActivity::class.java).apply {
        action = MyNoteHomeWidgetProvider.ACTION_QUICK_NOTE
        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
      }
    }
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
      val pending = PendingIntent.getActivity(
        this,
        if (launchScreenOff) 902 else 901,
        intent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
      )
      startActivityAndCollapse(pending)
    } else {
      launchLegacy(intent)
    }
  }

  @SuppressLint("StartActivityAndCollapseDeprecated")
  @Suppress("DEPRECATION")
  private fun launchLegacy(intent: Intent) {
    startActivityAndCollapse(intent)
  }
}
