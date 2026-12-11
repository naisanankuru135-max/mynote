package com.mynote.app.ui.editor

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Opacity
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.mynote.app.data.PageObjects
import kotlinx.coroutines.CancellationException
import kotlin.math.hypot
import kotlin.math.roundToInt

/**
 * Unified floating selection frame, corner resize handle, and contextual action bar
 * rendered in Layer 4 for any selected object ([ImageItem], [TableItem], [ShapeItem],
 * [TextBoxItem], [StickyNoteItem], [TapeItem]).
 *
 * Consumes single-pointer Touch & Stylus drags on [PointerEventPass.Initial] so selected objects
 * move/resize smoothly without falling through to pan or ink, while yielding 2-finger pinches and
 * outside taps to [DrawingSurface].
 */
@Composable
fun CanvasObjectSelectionFrame(
  hit: HitCanvasObject,
  objects: PageObjects,
  camera: CanvasCamera,
  density: Float,
  onMove: (CanvasObjectKind, String, Float, Float) -> Unit,
  onResize: (CanvasObjectKind, String, Float, Float) -> Unit,
  onMoveEnd: () -> Unit,
  onDelete: (CanvasObjectKind, String) -> Unit,
  onEditPrimary: (CanvasObjectKind, String) -> Unit,
  onEditTableCell: (tableId: String, row: Int, col: Int) -> Unit,
  onToggleTableTransparent: (String) -> Unit,
  onAddTableRow: (String) -> Unit = {},
  onRemoveTableRow: (String) -> Unit = {},
  onAddTableCol: (String) -> Unit = {},
  onRemoveTableCol: (String) -> Unit = {},
  onDismiss: () -> Unit,
  onCreateConnector: (String) -> Unit = {},
  onCropImage: (String) -> Unit = {},
  onOcrImage: (String) -> Unit = {},
  onToggleAnchorInkToImage: (String) -> Unit = {},
  onFlipHorizontal: (CanvasObjectKind, String) -> Unit = { _, _ -> },
  onFlipVertical: (CanvasObjectKind, String) -> Unit = { _, _ -> },
  onOpenAlignSheet: () -> Unit = {},
  onGroupObject: (CanvasObjectKind, String) -> Unit = { _, _ -> },
  containerWidthPx: Float = 0f,
  containerHeightPx: Float = 0f,
  maxBarWidthDp: Dp = 600.dp,
) {
  val scale = camera.zoom * density
  val currentScale by rememberUpdatedState(scale)
  val currentHit by rememberUpdatedState(hit)
  val currentObjects by rememberUpdatedState(objects)
  val currentOnMove by rememberUpdatedState(onMove)
  val currentOnResize by rememberUpdatedState(onResize)
  val currentOnMoveEnd by rememberUpdatedState(onMoveEnd)
  val currentOnEditPrimary by rememberUpdatedState(onEditPrimary)
  val currentOnEditTableCell by rememberUpdatedState(onEditTableCell)
  val currentOnDismiss by rememberUpdatedState(onDismiss)
  val touchSlop = LocalViewConfiguration.current.touchSlop

  val tl = camera.worldToScreenPoint(Offset(hit.bounds.left, hit.bounds.top), density)
  val widthPx = (hit.bounds.width * scale).coerceAtLeast(36f * density)
  val heightPx = (hit.bounds.height * scale).coerceAtLeast(36f * density)
  val widthDp = (widthPx / density).dp
  val heightDp = (heightPx / density).dp

  val tableItem = if (hit.kind == CanvasObjectKind.TABLE) {
    objects.tables.firstOrNull { it.id == hit.id }
  } else {
    null
  }
  val primaryColor = MaterialTheme.colorScheme.primary

  // Selection body + Touch & Stylus Initial-pass drag move / tap-to-edit
  Box(
    modifier = Modifier
      .offset { IntOffset(tl.x.roundToInt(), tl.y.roundToInt()) }
      .testTag("object_selection_body")
      .size(width = widthDp, height = heightDp)
      .border(BorderStroke(2.dp, primaryColor), RoundedCornerShape(6.dp))
      .pointerInputWithSiblingFallthrough(key1 = hit.id) {
        awaitEachGesture {
          val down = awaitFirstDown(requireUnconsumed = true, pass = PointerEventPass.Initial)
          if (down.type == PointerType.Eraser) {
            currentOnDismiss()
            return@awaitEachGesture
          }
          down.consume()
          val activeHit = currentHit
          var moved = false
          var totalDist = 0f
          try {
            while (true) {
              val event = awaitPointerEvent(PointerEventPass.Initial)
              val pressed = event.changes.filter { it.pressed }
              if (pressed.size >= 2) {
                if (moved) currentOnMoveEnd()
                return@awaitEachGesture
              }
              val main = event.changes.firstOrNull { it.id == down.id }
              if (main == null || !main.pressed) {
                main?.consume()
                if (moved) {
                  currentOnMoveEnd()
                } else {
                  // Quick tap inside selected frame
                  if (activeHit.kind == CanvasObjectKind.TABLE) {
                    val tbl = currentObjects.tables.firstOrNull { it.id == activeHit.id }
                    if (tbl != null) {
                      val s = currentScale.coerceAtLeast(0.02f)
                      val r = ((down.position.y / s) / tbl.cellHeightDp).toInt().coerceIn(0, tbl.rows - 1)
                      val c = ((down.position.x / s) / tbl.cellWidthDp).toInt().coerceIn(0, tbl.cols - 1)
                      currentOnEditTableCell(tbl.id, r, c)
                    }
                  } else if (
                    activeHit.kind == CanvasObjectKind.TEXT_BOX ||
                    activeHit.kind == CanvasObjectKind.STICKY_NOTE ||
                    activeHit.kind == CanvasObjectKind.SHAPE ||
                    activeHit.kind == CanvasObjectKind.TAPE
                  ) {
                    currentOnEditPrimary(activeHit.kind, activeHit.id)
                  }
                }
                return@awaitEachGesture
              }
              val delta = main.positionChange()
              totalDist += hypot(delta.x, delta.y)
              main.consume()
              if (moved || totalDist >= touchSlop) {
                moved = true
                val s = currentScale.coerceAtLeast(0.02f)
                currentOnMove(activeHit.kind, activeHit.id, delta.x / s, delta.y / s)
              }
            }
          } catch (e: CancellationException) {
            if (moved) currentOnMoveEnd()
            throw e
          }
        }
      },
  ) {
    // Table cell guide overlay while selected so tapping cells to type is obvious
    if (tableItem != null) {
      Canvas(modifier = Modifier.fillMaxSize()) {
        val cw = size.width / tableItem.cols.coerceAtLeast(1)
        val ch = size.height / tableItem.rows.coerceAtLeast(1)
        val dash = PathEffect.dashPathEffect(floatArrayOf(6f, 6f))
        for (c in 1 until tableItem.cols) {
          drawLine(
            color = primaryColor.copy(alpha = 0.55f),
            start = Offset(c * cw, 0f),
            end = Offset(c * cw, size.height),
            strokeWidth = 1.2f,
            pathEffect = dash,
          )
        }
        for (r in 1 until tableItem.rows) {
          drawLine(
            color = primaryColor.copy(alpha = 0.55f),
            start = Offset(0f, r * ch),
            end = Offset(size.width, r * ch),
            strokeWidth = 1.2f,
            pathEffect = dash,
          )
        }
      }
    }
  }

  // Bottom-right circular resize handle as a sibling ON TOP of body so Initial pass hits it first
  Surface(
    shape = CircleShape,
    color = MaterialTheme.colorScheme.primaryContainer,
    border = BorderStroke(1.5.dp, primaryColor),
    shadowElevation = 3.dp,
    modifier = Modifier
      .offset { IntOffset((tl.x + widthPx - 14f * density).roundToInt(), (tl.y + heightPx - 14f * density).roundToInt()) }
      .testTag("object_selection_resize_handle")
      .size(28.dp)
      .pointerInput(hit.id) {
        awaitEachGesture {
          val down = awaitFirstDown(requireUnconsumed = true, pass = PointerEventPass.Initial)
          down.consume()
          var resized = false
          try {
            while (true) {
              val event = awaitPointerEvent(PointerEventPass.Initial)
              val pressed = event.changes.filter { it.pressed }
              if (pressed.size >= 2) {
                if (resized) currentOnMoveEnd()
                return@awaitEachGesture
              }
              val main = event.changes.firstOrNull { it.id == down.id }
              if (main == null || !main.pressed) {
                main?.consume()
                if (resized) currentOnMoveEnd()
                break
              }
              val drag = main.positionChange()
              main.consume()
              if (drag != Offset.Zero) {
                resized = true
                val s = currentScale.coerceAtLeast(0.02f)
                currentOnResize(currentHit.kind, currentHit.id, drag.x / s, drag.y / s)
              }
            }
          } catch (e: CancellationException) {
            if (resized) currentOnMoveEnd()
            throw e
          }
        }
      },
  ) {
    Box(contentAlignment = Alignment.Center) {
      Icon(
        Icons.Default.OpenInFull,
        contentDescription = "サイズ変更",
        tint = MaterialTheme.colorScheme.onPrimaryContainer,
        modifier = Modifier.size(14.dp),
      )
    }
  }

  var actionBarSizePx by remember { mutableStateOf(IntSize.Zero) }

  // Contextual floating action bar clamped within screen bounds with pinned Delete + Done buttons
  Surface(
    shape = RoundedCornerShape(16.dp),
    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
    tonalElevation = 6.dp,
    shadowElevation = 6.dp,
    modifier = Modifier
      .offset {
        val padPx = 12f * density
        val topSafePx = 116f * density
        val containerW = if (containerWidthPx > 0f) containerWidthPx else (maxBarWidthDp.value * density)
        val containerH = if (containerHeightPx > 0f) containerHeightPx else (tl.y + heightPx + 200f * density)
        val barW = actionBarSizePx.width.toFloat().coerceAtLeast(220f * density)
        val barH = actionBarSizePx.height.toFloat().coerceAtLeast(46f * density)
        val clampedX = tl.x.coerceIn(padPx, (containerW - barW - padPx).coerceAtLeast(padPx))
        val aboveY = tl.y - barH - padPx
        val belowY = tl.y + heightPx + padPx
        val rawY = if (aboveY >= topSafePx) aboveY else belowY
        val clampedY = rawY.coerceIn(topSafePx, (containerH - barH - padPx).coerceAtLeast(topSafePx))
        IntOffset(clampedX.roundToInt(), clampedY.roundToInt())
      }
      .widthIn(max = (maxBarWidthDp - 24.dp).coerceAtLeast(180.dp))
      .onSizeChanged { actionBarSizePx = it }
      .testTag("object_selection_action_bar")
      .pointerInput(Unit) {},
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
    ) {
      // Pinned Delete button at the front (always visible without horizontal scroll)
      TextButton(
        onClick = { onDelete(hit.kind, hit.id) },
        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
        modifier = Modifier.testTag("object_selection_delete_button"),
      ) {
        Icon(
          Icons.Default.Delete,
          contentDescription = "削除",
          tint = MaterialTheme.colorScheme.error,
          modifier = Modifier.size(15.dp),
        )
        Text(" 削除", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
      }

      Box(
        modifier = Modifier
          .width(1.dp)
          .height(20.dp)
          .background(MaterialTheme.colorScheme.outlineVariant),
      )

      // Scrollable object-specific actions
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        modifier = Modifier
          .weight(1f, fill = false)
          .horizontalScroll(rememberScrollState())
          .padding(horizontal = 4.dp),
      ) {
        if (tableItem != null) {
          TextButton(
            onClick = { onToggleTableTransparent(tableItem.id) },
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
          ) {
            Icon(
              Icons.Default.Opacity,
              contentDescription = null,
              tint = if (tableItem.transparentCells) primaryColor else MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.size(15.dp),
            )
            Text(
              if (tableItem.transparentCells) " 透過中" else " 透過",
              style = MaterialTheme.typography.labelSmall,
              color = if (tableItem.transparentCells) primaryColor else MaterialTheme.colorScheme.onSurface,
            )
          }
          TextButton(
            onClick = { onEditTableCell(tableItem.id, 0, 0) },
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
          ) {
            Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(15.dp))
            Text(" セル", style = MaterialTheme.typography.labelSmall)
          }
          TextButton(
            onClick = { onAddTableRow(tableItem.id) },
            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
          ) {
            Text("+行", style = MaterialTheme.typography.labelSmall)
          }
          TextButton(
            onClick = { onRemoveTableRow(tableItem.id) },
            enabled = tableItem.rows > 1,
            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
          ) {
            Text("-行", style = MaterialTheme.typography.labelSmall)
          }
          TextButton(
            onClick = { onAddTableCol(tableItem.id) },
            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
          ) {
            Text("+列", style = MaterialTheme.typography.labelSmall)
          }
          TextButton(
            onClick = { onRemoveTableCol(tableItem.id) },
            enabled = tableItem.cols > 1,
            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
          ) {
            Text("-列", style = MaterialTheme.typography.labelSmall)
          }
        } else if (
          hit.kind == CanvasObjectKind.TEXT_BOX ||
          hit.kind == CanvasObjectKind.STICKY_NOTE ||
          hit.kind == CanvasObjectKind.SHAPE ||
          hit.kind == CanvasObjectKind.TAPE
        ) {
          TextButton(
            onClick = { onEditPrimary(hit.kind, hit.id) },
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
          ) {
            Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(15.dp))
            Text(
              if (hit.kind == CanvasObjectKind.TAPE) " ラベル" else " 編集",
              style = MaterialTheme.typography.labelSmall,
            )
          }
          if (hit.kind == CanvasObjectKind.SHAPE) {
            val isConn = objects.shapes.firstOrNull { it.id == hit.id }?.isConnector == true
            if (!isConn) {
              TextButton(
                onClick = { onCreateConnector(hit.id) },
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
              ) {
                Text("接続", style = MaterialTheme.typography.labelSmall)
              }
            }
            TextButton(
              onClick = { onFlipHorizontal(hit.kind, hit.id) },
              contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
            ) {
              Text("左右反転", style = MaterialTheme.typography.labelSmall)
            }
            TextButton(
              onClick = { onFlipVertical(hit.kind, hit.id) },
              contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
            ) {
              Text("上下反転", style = MaterialTheme.typography.labelSmall)
            }
          }
        } else if (hit.kind == CanvasObjectKind.IMAGE) {
          TextButton(
            onClick = { onCropImage(hit.id) },
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
          ) {
            Text("トリム", style = MaterialTheme.typography.labelSmall)
          }
          TextButton(
            onClick = { onOcrImage(hit.id) },
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
          ) {
            Text("OCR", style = MaterialTheme.typography.labelSmall)
          }
          TextButton(
            onClick = { onToggleAnchorInkToImage(hit.id) },
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
          ) {
            Text("手書き連動", style = MaterialTheme.typography.labelSmall)
          }
        }

        TextButton(
          onClick = { onGroupObject(hit.kind, hit.id) },
          contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
        ) {
          Text("グループ", style = MaterialTheme.typography.labelSmall)
        }
        TextButton(
          onClick = onOpenAlignSheet,
          contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
        ) {
          Text("整列", style = MaterialTheme.typography.labelSmall)
        }
      }

      Box(
        modifier = Modifier
          .width(1.dp)
          .height(20.dp)
          .background(MaterialTheme.colorScheme.outlineVariant),
      )

      // Pinned Done button at the right
      TextButton(
        onClick = onDismiss,
        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
      ) {
        Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(15.dp))
        Text(" 完了", style = MaterialTheme.typography.labelSmall)
      }
    }
  }
}
