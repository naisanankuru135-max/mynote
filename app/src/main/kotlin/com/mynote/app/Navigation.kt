package com.mynote.app

import android.graphics.BitmapFactory
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.ui.NavDisplay
import com.mynote.app.data.BiometricUnlockHelper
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

private data class PendingLockedOpen(
  val notebookId: String,
  val title: String,
  val pinHash: String?,
)

@Composable
fun MainNavigation(
  incomingAction: IncomingAppAction? = null,
  onConsumeIncomingAction: () -> Unit = {},
) {
  val context = LocalContext.current.applicationContext
  val uiContext = LocalContext.current
  val repository = remember(context) { FileNotebookRepository.getInstance(context) }
  val backStack = rememberNavBackStack(Main)
  fun openEditor(id: String, page: Int = 0, fromShelf: Boolean = false) {
    val current = backStack.lastOrNull()
    val target = Editor(id, page)
    if (current == target || (fromShelf && current != Main)) return
    // A second intent may arrive while the same editor still owns its saved state.
    lastScreenPhase = ScreenPhase.OPEN_EDITOR
    when {
      target in backStack -> while (backStack.size > 1 && backStack.lastOrNull() != target) backStack.removeLastOrNull()
      current is Editor && current.notebookId == id -> backStack[backStack.lastIndex] = target
      else -> backStack.add(target)
    }
  }
  var pendingLockedOpen by remember { mutableStateOf<PendingLockedOpen?>(null) }
  var openFsrsFromWidget by remember { mutableStateOf(false) }

  var multiple by remember { mutableStateOf<List<android.net.Uri>>(emptyList()) }
  if(multiple.isNotEmpty()) com.mynote.app.ui.home.ShareReview(multiple,repository){multiple=emptyList()}
  LaunchedEffect(incomingAction) {
    val action = incomingAction ?: return@LaunchedEffect
    try {
      when (action) {
        is IncomingAppAction.Multiple -> multiple=action.files
        is IncomingAppAction.StartFsrsReview -> {
          openFsrsFromWidget = true
        }
        is IncomingAppAction.QuickNote -> {
          val created = repository.createNotebook(
            title = "クイックメモ",
            mode = NotebookMode.PAGED,
            template = PaperTemplate.GRID,
            coverColorHex = COVER_COLOR_PRESETS[1],
          )
          openEditor(created.id)
        }
        is IncomingAppAction.OpenNotebook -> {
          val doc = repository.loadNotebookDocument(action.notebookId)
          val settings = repository.loadSettings()
          if (doc?.meta?.isLocked == true && (settings.pinHashSha256 != null || BiometricUnlockHelper.canAuthenticate(uiContext))) {
            pendingLockedOpen = PendingLockedOpen(
              notebookId = action.notebookId,
              title = doc.meta.title,
              pinHash = settings.pinHashSha256,
            )
          } else if (doc != null) {
            openEditor(action.notebookId)
          }
        }
        is IncomingAppAction.ImportPdf -> {
          val meta = repository.importPdfNotebook(context, action.uri, title = "共有PDFノート")
          if (meta != null) {
            openEditor(meta.id)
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
          openEditor(created.id)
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
          openEditor(created.id)
        }
        is IncomingAppAction.ImportEmail -> {
          val raw = withContext(Dispatchers.IO) {
            context.contentResolver.openInputStream(action.uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
          }
          val parsed = com.mynote.app.data.EmailToNoteManager.parseRawEmail(raw)
          com.mynote.app.data.EmailToNoteManager.ingestParsedEmailIntoRepository(context, repository, parsed).getOrNull()?.let { nbId ->
            openEditor(nbId)
          }
        }
      }
    } catch (cancelled: kotlinx.coroutines.CancellationException) {
      throw cancelled
    } catch (_: Exception) {
      android.widget.Toast.makeText(uiContext, "開けませんでした。ファイルと空き容量を確認して、もう一度お試しください", android.widget.Toast.LENGTH_LONG).show()
    }
    onConsumeIncomingAction()
  }

  pendingLockedOpen?.let { locked ->
    var pinInput by remember(locked.notebookId) { mutableStateOf("") }
    var pinError by remember(locked.notebookId) { mutableStateOf<String?>(null) }
    val canBio = remember(uiContext) { BiometricUnlockHelper.canAuthenticate(uiContext) }

    LaunchedEffect(locked.notebookId) {
      if (canBio) {
        BiometricUnlockHelper.promptUnlock(
          context = uiContext,
          title = "「${locked.title}」を開く",
          onSuccess = {
            pendingLockedOpen = null
            openEditor(locked.notebookId)
          },
          onFallbackOrError = { err -> if (!err.isNullOrBlank()) pinError = err },
        )
      }
    }

    AlertDialog(
      onDismissRequest = { pendingLockedOpen = null },
      title = { Text("ロックされたノートを開く") },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text("「${locked.title}」はロックされています。本人確認を行ってください。")
          if (locked.pinHash != null) {
            OutlinedTextField(
              value = pinInput,
              onValueChange = { pinInput = it; pinError = null },
              label = { Text("PINコード") },
              visualTransformation = PasswordVisualTransformation(),
              singleLine = true,
              modifier = Modifier.fillMaxWidth(),
            )
          }
          if (canBio) {
            FilledTonalButton(
              onClick = {
                BiometricUnlockHelper.promptUnlock(
                  context = uiContext,
                  title = "「${locked.title}」を開く",
                  onSuccess = {
                    pendingLockedOpen = null
                    openEditor(locked.notebookId)
                  },
                  onFallbackOrError = { err -> if (!err.isNullOrBlank()) pinError = err },
                )
              },
              modifier = Modifier.fillMaxWidth(),
            ) {
              Icon(Icons.Default.Fingerprint, contentDescription = null)
              Spacer(Modifier.width(6.dp))
              Text("生体認証（指紋・顔）で開く")
            }
          }
          pinError?.let {
            Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
          }
        }
      },
      confirmButton = {
        if (locked.pinHash != null) {
          TextButton(
            onClick = {
              if (FileNotebookRepository.verifyPin(pinInput, locked.pinHash)) {
                pendingLockedOpen = null
                openEditor(locked.notebookId)
              } else {
                pinError = "PINが正しくありません"
              }
            },
          ) { Text("開く") }
        }
      },
      dismissButton = {
        TextButton(onClick = { pendingLockedOpen = null }) { Text("キャンセル") }
      },
    )
  }

  NavDisplay(
    backStack = backStack,
    // Do not keep a departing editor and its new canvas active for a crossfade.
    transitionSpec = { androidx.compose.animation.EnterTransition.None togetherWith androidx.compose.animation.ExitTransition.None },
    popTransitionSpec = { androidx.compose.animation.EnterTransition.None togetherWith androidx.compose.animation.ExitTransition.None },
    entryDecorators = listOf(
      androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator(),
      androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator(),
    ),
    onBack = { if (backStack.size > 1) backStack.removeLastOrNull() },
    entryProvider = entryProvider {
      entry<Main> {
        LaunchedEffect(Unit) { lastScreenPhase = ScreenPhase.HOME }
        NotebookListScreen(
          repository = repository,
          onOpenNotebook = { notebookId -> openEditor(notebookId, fromShelf = true) },
          onOpenNotebookAtPage = { notebookId, pageIndex -> openEditor(notebookId, pageIndex, fromShelf = true) },
          startFsrsOnLaunch = openFsrsFromWidget,
          onConsumeFsrsLaunch = { openFsrsFromWidget = false },
        )
      }
      entry<Editor> { key ->
        LaunchedEffect(key) { lastScreenPhase = ScreenPhase.OPEN_EDITOR }
        EditorScreen(
          notebookId = key.notebookId,
          initialPageIndex = key.initialPageIndex,
          repository = repository,
          onOpenNotebook = { targetId, targetPage ->
            if (backStack.lastOrNull() == key) {
              val target = Editor(targetId, targetPage)
              if (target in backStack) openEditor(targetId, targetPage)
              else backStack[backStack.lastIndex] = target
            }
          },
          onBack = { if (backStack.lastOrNull() == key) backStack.removeLastOrNull() },
        )
      }
    },
  )
}
