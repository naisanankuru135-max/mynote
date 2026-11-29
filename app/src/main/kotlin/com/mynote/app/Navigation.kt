package com.mynote.app

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.ui.NavDisplay
import com.mynote.app.data.FileNotebookRepository
import com.mynote.app.ui.editor.EditorScreen
import com.mynote.app.ui.home.NotebookListScreen

@Composable
fun MainNavigation() {
  val context = LocalContext.current.applicationContext
  val repository = remember(context) { FileNotebookRepository.getInstance(context) }
  val backStack = rememberNavBackStack(Main)

  NavDisplay(
    backStack = backStack,
    onBack = { backStack.removeLastOrNull() },
    entryProvider = entryProvider {
      entry<Main> {
        NotebookListScreen(
          repository = repository,
          onOpenNotebook = { notebookId -> backStack.add(Editor(notebookId)) },
        )
      }
      entry<Editor> { key ->
        EditorScreen(
          notebookId = key.notebookId,
          repository = repository,
          onBack = { backStack.removeLastOrNull() },
        )
      }
    },
  )
}
