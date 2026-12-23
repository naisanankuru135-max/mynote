package com.mynote.app

import android.content.ComponentCallbacks2
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.fragment.app.FragmentActivity
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mynote.app.data.FileNotebookRepository
import com.mynote.app.data.HandwritingAiEngine
import com.mynote.app.data.KanariaOfflineTranscriber
import com.mynote.app.ui.editor.UiBitmapCache
import com.mynote.app.ui.theme.MyNoteTheme
import com.mynote.app.widget.MyNoteHomeWidgetProvider
import kotlinx.coroutines.flow.MutableStateFlow
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

sealed interface IncomingAppAction {
  data class Multiple(val files:List<Uri>):IncomingAppAction
  data class ImportPdf(val uri: Uri) : IncomingAppAction
  data class ImportImage(val uri: Uri) : IncomingAppAction
  data class CreateTextNote(val text: String) : IncomingAppAction
  data class ImportEmail(val uri: Uri) : IncomingAppAction
  data object QuickNote : IncomingAppAction
  data object StartFsrsReview : IncomingAppAction
  data class OpenNotebook(val notebookId: String) : IncomingAppAction
}

class MainActivity : FragmentActivity() {

  companion object {
    @Volatile
    private var crashHandlerInstalled = false

    private fun installCrashLogger(appContext: android.content.Context) {
      synchronized(this) {
        if (crashHandlerInstalled) return
        crashHandlerInstalled = true
        runCatching {
          for (name in listOf("failure_summary.txt","last_crash.txt")) {
            val file=File(appContext.filesDir,name)
            if (file.exists() && (name=="last_crash.txt" || System.currentTimeMillis()-file.lastModified()>7*86400000L)) file.delete()
          }
        }
        val previousHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
          runCatching {
            File(appContext.filesDir, "failure_summary.txt").writeText(
              crashSummary(throwable) + "\nAndroid " + Build.VERSION.SDK_INT +
                " / heap " + Runtime.getRuntime().maxMemory() / 1048576 + " MiB",
            )
          }
          runCatching {
            val timestamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS Z", Locale.US).format(Date())
            val report = buildString {
              appendLine("Timestamp: $timestamp")
              appendLine("Android "+Build.VERSION.SDK_INT)
              appendLine()
              append(crashSummary(throwable))
            }
            File(appContext.filesDir, "last_crash.txt").writeText(report)
          }
          previousHandler?.uncaughtException(thread, throwable)
        }
      }
    }
  }

  private val incomingActionFlow = MutableStateFlow<IncomingAppAction?>(null)

  override fun onStart() {
    super.onStart()
    com.mynote.app.data.SingleFileSync.visible(applicationContext,true)
  }

  override fun onStop() {
    com.mynote.app.data.SingleFileSync.visible(applicationContext,false)
    super.onStop()
  }

  override fun onCreate(savedInstanceState: Bundle?) {
    // FragmentActivity restores fragments and saved navigation state inside super.onCreate.
    installCrashLogger(applicationContext)
    lastScreenPhase = ScreenPhase.START
    val previousFailure = readPreviousFailure()
    super.onCreate(if (previousFailure == null) savedInstanceState else null)
    if (previousFailure != null) {
      // Do not replay a failing document, widget or import intent when returning to the shelf.
      showPreviousFailure(previousFailure) {
        setIntent(Intent(this, MainActivity::class.java).setAction(Intent.ACTION_MAIN))
        incomingActionFlow.value = null
        startContent()
      }
      return
    }
    if (savedInstanceState == null) handleIncomingIntent(intent)
    startContent()
  }

  private fun startContent() {
    com.mynote.app.data.SingleFileSync.start(applicationContext)
    com.tom_roush.pdfbox.android.PDFBoxResourceLoader.init(applicationContext)

    enableEdgeToEdge()
    setContent {
      val context = LocalContext.current.applicationContext
      val repository = remember(context) { FileNotebookRepository.getInstance(context) }
      val settings by repository.settings.collectAsStateWithLifecycle(initialValue = com.mynote.app.data.AppSettings())
      val incomingAction by incomingActionFlow.collectAsStateWithLifecycle()
      val effectiveTheme = if (settings.einkModeEnabled) com.mynote.app.data.AppThemePreset.EINK_HIGH_CONTRAST else settings.themePreset

      MyNoteTheme(themePreset = effectiveTheme, accentRgb = settings.accentRgb) {
        Surface(
          modifier = Modifier.fillMaxSize(),
          color = MaterialTheme.colorScheme.background,
        ) {
          MainNavigation(
            incomingAction = incomingAction,
            onConsumeIncomingAction = { incomingActionFlow.value = null },
          )
        }
      }
    }
  }

  @Suppress("DEPRECATION")
  override fun onTrimMemory(level: Int) {
    super.onTrimMemory(level)
    if (level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW ||
      level == ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN
    ) {
      com.mynote.app.data.WritingLoad.trim()
      UiBitmapCache.clearAll()
      com.mynote.app.data.PdfHelper.clearBitmapCache()
      com.mynote.app.data.BackgroundDecorRenderer.clearBitmapCache()
      HandwritingAiEngine.clearDictionaryCache()
      KanariaOfflineTranscriber.releaseCache()
    }
  }

  override fun onNewIntent(intent: Intent) {
    super.onNewIntent(intent)
    setIntent(intent)
    handleIncomingIntent(intent)
  }

  private fun handleIncomingIntent(intent: Intent?) {
    if (intent == null) return
    when (intent.action) {
      MyNoteHomeWidgetProvider.ACTION_QUICK_NOTE -> {
        incomingActionFlow.value = IncomingAppAction.QuickNote
      }
      MyNoteHomeWidgetProvider.ACTION_START_FSRS_REVIEW -> {
        incomingActionFlow.value = IncomingAppAction.StartFsrsReview
      }
      MyNoteHomeWidgetProvider.ACTION_OPEN_NOTEBOOK -> {
        val id = intent.getStringExtra(MyNoteHomeWidgetProvider.EXTRA_NOTEBOOK_ID)
        if (!id.isNullOrBlank()) {
          incomingActionFlow.value = IncomingAppAction.OpenNotebook(id)
        }
      }
      Intent.ACTION_VIEW -> {
        val uri = intent.data ?: return
        val mime = intent.type ?: contentResolver.getType(uri).orEmpty()
        when {
          mime.contains("rfc822", ignoreCase = true) || uri.toString().endsWith(".eml", ignoreCase = true) -> {
            incomingActionFlow.value = IncomingAppAction.ImportEmail(uri)
          }
          mime.contains("pdf", ignoreCase = true) || uri.toString().endsWith(".pdf", ignoreCase = true) -> {
            incomingActionFlow.value = IncomingAppAction.ImportPdf(uri)
          }
          mime.startsWith("image/", ignoreCase = true) -> {
            incomingActionFlow.value = IncomingAppAction.ImportImage(uri)
          }
        }
      }
      Intent.ACTION_SEND_MULTIPLE -> {
        @Suppress("DEPRECATION")
        val files=intent.getParcelableArrayListExtra<Uri>(Intent.EXTRA_STREAM).orEmpty()
        val clips=intent.clipData
        val all=(files + List(clips?.itemCount ?: 0){clips?.getItemAt(it)?.uri}.filterNotNull()).distinct()
        if(all.isNotEmpty())incomingActionFlow.value=IncomingAppAction.Multiple(all)
      }
      Intent.ACTION_SEND -> {
        val streamUri: Uri? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
          intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
        } else {
          @Suppress("DEPRECATION")
          intent.getParcelableExtra(Intent.EXTRA_STREAM)
        }
        val mime = intent.type.orEmpty()
        if (streamUri != null) {
          when {
            mime.contains("rfc822", ignoreCase = true) -> incomingActionFlow.value = IncomingAppAction.ImportEmail(streamUri)
            mime.contains("pdf", ignoreCase = true) -> incomingActionFlow.value = IncomingAppAction.ImportPdf(streamUri)
            mime.startsWith("image/", ignoreCase = true) -> incomingActionFlow.value = IncomingAppAction.ImportImage(streamUri)
          }
        } else {
          val sharedText = intent.getStringExtra(Intent.EXTRA_TEXT)
          if (!sharedText.isNullOrBlank()) {
            incomingActionFlow.value = IncomingAppAction.CreateTextNote(sharedText)
          }
        }
      }
    }
  }
}
