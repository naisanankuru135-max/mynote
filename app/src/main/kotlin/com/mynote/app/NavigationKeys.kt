package com.mynote.app

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable

@Serializable data object Main : NavKey

@Serializable data class Editor(
  val notebookId: String,
  val initialPageIndex: Int = 0,
) : NavKey
