package com.mynote.app

import android.graphics.BitmapFactory
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.ui.NavDisplay
import com.mynote.app.data.COVER_COLOR_PRESETS
import com.mynote.app.data.FileNotebookRepository
import com.mynote.app.data.ImageItem
import com.mynote.app.data.NotebookMode
import com.mynote.app.data.PageObjects
import com.mynote.app.data.PaperTemplate
import com.mynote.app.data.TextBoxItem
import com.mynote.app.ui.editor.EditorScreen
import com.mynote.app.ui.home.NotebookListScreen
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.UUID

@Composable
fun MainNavigation(
  incomingAction: IncomingAppAction? = null,
  onConsumeIncomingAction: () -> Unit = {},
) {
  val context = LocalContext.current.applicationContext
  val repository = remember(context) { FileNotebookRepository.getInstance(context) }
  val backStack = rememberNavBackStack(Main)

  LaunchedEffect(incomingAction) {
    val action = incomingAction ?: return@LaunchedEffect
    when (action) {
      is IncomingAppAction.QuickNote -> {
        val created = repository.createNotebook(
          title = "クイックメモ",
          mode = NotebookMode.PAGED,
          template = PaperTemplate.GRID,
          coverColorHex = COVER_COLOR_PRESETS[1],
        )
        backStack.add(Editor(created.id))
      }
      is IncomingAppAction.OpenNotebook -> {
        backStack.add(Editor(action.notebookId))
      }
      is IncomingAppAction.ImportPdf -> {
        val meta = repository.importPdfNotebook(context, action.uri, title = "共有PDFノート")
        if (meta != null) {
          backStack.add(Editor(meta.id))
        }
      }
      is IncomingAppAction.CreateTextNote -> {
        val created = repository.createNotebook(
          title = "共有テキストメモ",
          mode = NotebookMode.PAGED,
          template = PaperTemplate.RULED,
          coverColorHex = COVER_COLOR_PRESETS[0],
        )
        val firstPageId = created.pageIds.firstOrNull()
        if (firstPageId != null) {
          repository.savePageObjects(
            created.id,
            firstPageId,
            PageObjects(textBoxes = listOf(TextBoxItem(x = 48f, y = 48f, widthDp = 640f, text = action.text))),
          )
        }
        backStack.add(Editor(created.id))
      }
      is IncomingAppAction.ImportImage -> {
        val created = repository.createNotebook(
          title = "画像取り込みノート",
          mode = NotebookMode.PAGED,
          template = PaperTemplate.BLANK,
          coverColorHex = COVER_COLOR_PRESETS[2],
        )
        val firstPageId = created.pageIds.firstOrNull()
        if (firstPageId != null) {
          withContext(Dispatchers.IO) {
            val fileName = "img_${UUID.randomUUID()}.png"
            val dest = repository.getMediaFile(created.id, fileName)
            context.contentResolver.openInputStream(action.uri)?.use { input ->
              dest.outputStream().use { out -> input.copyTo(out) }
            }
            if (dest.exists() && dest.length() > 0L) {
              val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
              BitmapFactory.decodeFile(dest.absolutePath, opts)
              val aspect = if (opts.outWidth > 0 && opts.outHeight > 0) {
                opts.outHeight.toFloat() / opts.outWidth.toFloat()
              } else 0.75f
              val w = 480f
              val h = (w * aspect).coerceIn(120f, 900f)
              repository.savePageObjects(
                created.id,
                firstPageId,
                PageObjects(images = listOf(ImageItem(fileName = fileName, x = 80f, y = 80f, widthDp = w, heightDp = h))),
              )
            }
          }
        }
        backStack.add(Editor(created.id))
      }
    }
    onConsumeIncomingAction()
  }

  NavDisplay(
    backStack = backStack,
    onBack = { backStack.removeLastOrNull() },
    entryProvider = entryProvider {
      entry<Main> {
        NotebookListScreen(
          repository = repository,
          onOpenNotebook = { notebookId -> backStack.add(Editor(notebookId)) },
          onOpenNotebookAtPage = { notebookId, pageIndex -> backStack.add(Editor(notebookId, pageIndex)) },
        )
      }
      entry<Editor> { key ->
        EditorScreen(
          notebookId = key.notebookId,
          initialPageIndex = key.initialPageIndex,
          repository = repository,
          onOpenNotebook = { targetId, targetPage ->
            if (backStack.lastOrNull() is Editor) {
              backStack[backStack.lastIndex] = Editor(targetId, targetPage)
            } else {
              backStack.add(Editor(targetId, targetPage))
            }
          },
          onBack = { backStack.removeLastOrNull() },
        )
      }
    },
  )
}
