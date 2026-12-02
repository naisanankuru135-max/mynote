package com.mynote.app.ui.editor

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.mynote.app.data.ImageItem
import com.mynote.app.data.NormalizedPoint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Ticket C-19: Freehand & rectangular image crop dialog returning normalized polygon coordinates
 * stored in [ImageItem.cropPolygon].
 */
@Composable
fun ImageCropDialog(
  item: ImageItem,
  imageFile: File,
  onApplyCrop: (List<NormalizedPoint>) -> Unit,
  onResetCrop: () -> Unit,
  onDismiss: () -> Unit,
) {
  val bmp by produceState<Bitmap?>(initialValue = null, imageFile.absolutePath) {
    value = withContext(Dispatchers.IO) {
      if (!imageFile.exists()) null
      else {
        val opts = BitmapFactory.Options().apply { inSampleSize = 2 }
        BitmapFactory.decodeFile(imageFile.absolutePath, opts)
      }
    }
  }
  var freehandMode by remember { mutableStateOf(true) }
  var points by remember(item.id) { mutableStateOf(item.cropPolygon) }
  var boxSize by remember { mutableStateOf(IntSize(1, 1)) }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("画像を切り抜き（フリーハンド / 矩形）") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          FilterChip(selected = freehandMode, onClick = { freehandMode = true }, label = { Text("フリーハンド") })
          FilterChip(selected = !freehandMode, onClick = { freehandMode = false }, label = { Text("矩形トリミング") })
        }
        Text("画像の上をなぞって切り抜く範囲を指定してください", style = MaterialTheme.typography.bodySmall)
        val aspect = (item.widthDp / item.heightDp.coerceAtLeast(1f)).coerceIn(0.4f, 2.5f)
        Box(
          modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(aspect)
            .onSizeChanged { boxSize = it }
            .pointerInput(freehandMode, boxSize) {
              var startNorm = Offset.Zero
              detectDragGestures(
                onDragStart = { start ->
                  val nx = (start.x / boxSize.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                  val ny = (start.y / boxSize.height.coerceAtLeast(1)).coerceIn(0f, 1f)
                  startNorm = Offset(nx, ny)
                  points = listOf(NormalizedPoint(nx, ny))
                },
                onDrag = { change, _ ->
                  change.consume()
                  val nx = (change.position.x / boxSize.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                  val ny = (change.position.y / boxSize.height.coerceAtLeast(1)).coerceIn(0f, 1f)
                  points = if (freehandMode) {
                    points + NormalizedPoint(nx, ny)
                  } else {
                    val l = minOf(startNorm.x, nx)
                    val t = minOf(startNorm.y, ny)
                    val r = maxOf(startNorm.x, nx)
                    val b = maxOf(startNorm.y, ny)
                    listOf(
                      NormalizedPoint(l, t),
                      NormalizedPoint(r, t),
                      NormalizedPoint(r, b),
                      NormalizedPoint(l, b),
                    )
                  }
                },
              )
            },
        ) {
          bmp?.let {
            Image(
              bitmap = it.asImageBitmap(),
              contentDescription = null,
              contentScale = ContentScale.FillBounds,
              modifier = Modifier.fillMaxSize(),
            )
          }
          Canvas(modifier = Modifier.fillMaxSize()) {
            if (points.size >= 3) {
              val path = Path().apply {
                moveTo(points.first().x * size.width, points.first().y * size.height)
                for (i in 1 until points.size) {
                  lineTo(points[i].x * size.width, points[i].y * size.height)
                }
                close()
              }
              drawPath(path, color = Color(0xFF0EA5E9).copy(alpha = 0.22f))
              drawPath(path, color = Color(0xFF0EA5E9), style = Stroke(width = 3.dp.toPx()))
            }
          }
        }
      }
    },
    confirmButton = {
      Button(
        onClick = { onApplyCrop(points) },
        enabled = points.size >= 3,
      ) { Text("切り抜き適用") }
    },
    dismissButton = {
      Row {
        if (item.cropPolygon.isNotEmpty() || points.isNotEmpty()) {
          TextButton(onClick = {
            points = emptyList()
            onResetCrop()
          }) { Text("元に戻す") }
        }
        TextButton(onClick = onDismiss) { Text("閉じる") }
      }
    },
  )
}
