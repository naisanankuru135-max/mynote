package com.mynote.app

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
import com.mynote.app.ui.theme.MyNoteTheme
import com.mynote.app.widget.MyNoteHomeWidgetProvider
import kotlinx.coroutines.flow.MutableStateFlow

sealed interface IncomingAppAction {
  data class ImportPdf(val uri: Uri) : IncomingAppAction
  data class ImportImage(val uri: Uri) : IncomingAppAction
  data class CreateTextNote(val text: String) : IncomingAppAction
  data class ImportEmail(val uri: Uri) : IncomingAppAction
  data object QuickNote : IncomingAppAction
  data object StartFsrsReview : IncomingAppAction
  data class OpenNotebook(val notebookId: String) : IncomingAppAction
}

class MainActivity : FragmentActivity() {

  private val incomingActionFlow = MutableStateFlow<IncomingAppAction?>(null)

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    com.tom_roush.pdfbox.android.PDFBoxResourceLoader.init(applicationContext)
    handleIncomingIntent(intent)

    enableEdgeToEdge()
    setContent {
      val context = LocalContext.current.applicationContext
      val repository = remember(context) { FileNotebookRepository.getInstance(context) }
      val settings by repository.settings.collectAsStateWithLifecycle(initialValue = com.mynote.app.data.AppSettings())
      val incomingAction by incomingActionFlow.collectAsStateWithLifecycle()
      val effectiveTheme = if (settings.einkModeEnabled) com.mynote.app.data.AppThemePreset.EINK_HIGH_CONTRAST else settings.themePreset

      MyNoteTheme(themePreset = effectiveTheme) {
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
