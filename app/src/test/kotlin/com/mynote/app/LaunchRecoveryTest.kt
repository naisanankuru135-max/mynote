package com.mynote.app

import android.app.AlertDialog
import android.content.Intent
import android.os.Bundle
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowAlertDialog
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class LaunchRecoveryTest {
  @Test fun interruptedImportReturnsToShelfWithoutReplayingIntent() {
    val app = RuntimeEnvironment.getApplication()
    val failure = File(app.filesDir, "failure_summary.txt")
    failure.writeText("java.lang.IllegalStateException\n  screen=START")
    val intent = Intent(app, MainActivity::class.java).setAction(Intent.ACTION_SEND)
      .setType("text/plain").putExtra(Intent.EXTRA_TEXT, "do not import again")
    val controller = Robolectric.buildActivity(MainActivity::class.java, intent)
    controller.create(Bundle()).start().resume().visible()
    try {
      val activity = controller.get()
      val dialog = ShadowAlertDialog.getLatestAlertDialog()
      assertTrue(dialog.isShowing)
      assertTrue(failure.exists())
      dialog.getButton(AlertDialog.BUTTON_POSITIVE).performClick()
      org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
      assertFalse(failure.exists())
      assertEquals(Intent.ACTION_MAIN, activity.intent.action)
      assertFalse(activity.intent.hasExtra(Intent.EXTRA_TEXT))
    } finally {
      controller.pause().stop().destroy()
    }
  }

  @Test fun cleanLauncherStartsWithoutRecoveryDialog() {
    val app = RuntimeEnvironment.getApplication()
    File(app.filesDir, "failure_summary.txt").delete()
    val controller = Robolectric.buildActivity(MainActivity::class.java,
      Intent(app, MainActivity::class.java).setAction(Intent.ACTION_MAIN)).setup()
    try {
      assertFalse(controller.get().isFinishing)
      assertNull(controller.get().readPreviousFailure())
      assertTrue(controller.get().findViewById<android.view.ViewGroup>(android.R.id.content).childCount > 0)
    } finally {
      controller.pause().stop().destroy()
    }
  }
}
