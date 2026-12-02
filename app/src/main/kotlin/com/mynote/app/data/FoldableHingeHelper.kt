package com.mynote.app.data

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalContext
import androidx.window.layout.FoldingFeature
import androidx.window.layout.WindowInfoTracker
import kotlinx.coroutines.flow.collectLatest

/**
 * C-28: Observes physical hinge / fold posture using Jetpack WindowManager (`androidx.window`).
 * Enables `TWO_PAGE_SPREAD` in EditorScreen to reserve exact hinge clearance on foldables.
 */
data class FoldHingeState(
  val hasVerticalHinge: Boolean = false,
  val hasHorizontalHinge: Boolean = false,
  val isSeparating: Boolean = false,
  val hingeBoundsPx: Rect = Rect.Zero,
)

private tailrec fun Context.findActivityOrNull(): Activity? = when (this) {
  is Activity -> this
  is ContextWrapper -> baseContext.findActivityOrNull()
  else -> null
}

@Composable
fun rememberFoldHingeState(): FoldHingeState {
  val context = LocalContext.current
  val activity = remember(context) { context.findActivityOrNull() }
  var hingeState by remember { mutableStateOf(FoldHingeState()) }

  LaunchedEffect(activity) {
    val act = activity ?: return@LaunchedEffect
    runCatching {
      WindowInfoTracker.getOrCreate(act).windowLayoutInfo(act).collectLatest { info ->
        val folding = info.displayFeatures.filterIsInstance<FoldingFeature>().firstOrNull()
        hingeState = if (folding != null) {
          val b = folding.bounds
          FoldHingeState(
            hasVerticalHinge = folding.orientation == FoldingFeature.Orientation.VERTICAL,
            hasHorizontalHinge = folding.orientation == FoldingFeature.Orientation.HORIZONTAL,
            isSeparating = folding.isSeparating,
            hingeBoundsPx = Rect(
              left = b.left.toFloat(),
              top = b.top.toFloat(),
              right = b.right.toFloat(),
              bottom = b.bottom.toFloat(),
            ),
          )
        } else {
          FoldHingeState()
        }
      }
    }
  }

  return hingeState
}
