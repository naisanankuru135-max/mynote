package com.mynote.app.ui.editor
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.background
import androidx.compose.ui.draw.clipToBounds

import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.mynote.app.ui.home.previewPhoto
import kotlinx.coroutines.*

@Composable
internal fun ImagePlacement(input: List<Uri>, page: Int, fixed: Boolean, paged: Boolean, dismiss: () -> Unit,
  confirm: (List<Uri>, Boolean, Float, Float, Boolean) -> Unit) {
  val context = LocalContext.current
  var order by remember(input) { mutableStateOf(input) }
  var separate by remember(input) { mutableStateOf(false) }
  var index by remember(input) { mutableIntStateOf(0) }
  var background by remember(input) { mutableStateOf(fixed) }
  var scale by remember { mutableFloatStateOf(1f) }
  var offset by remember { mutableFloatStateOf(0f) }
  val uri = order[index]
  val sample by produceState<android.graphics.Bitmap?>(null, uri) {
    value = null
    value = withContext(Dispatchers.IO) { runCatching { previewPhoto(context, uri) }.getOrNull() }
  }
  AlertDialog(onDismissRequest = dismiss, title = { Text("画像を挿入 · ${page}ページ") }, text = {
    Column(Modifier.verticalScroll(rememberScrollState())) {
      sample?.let {
        Box(Modifier.fillMaxWidth().height(158.dp).clipToBounds().background(MaterialTheme.colorScheme.surfaceVariant),
          contentAlignment = androidx.compose.ui.Alignment.Center) {
          Image(it.asImageBitmap(), "選択中の画像", if (background || separate) Modifier.fillMaxSize().padding(6.dp)
            else Modifier.offset(x = (offset / 3).dp).height((100 * scale).dp))
        }
        Text(if (separate) "次のページから1枚ずつ配置" else if (background) "下敷きとして固定" else "大きさと位置の目安", style = MaterialTheme.typography.bodySmall)
      }
        ?: Text(uri.lastPathSegment?.takeLast(40) ?: "画像", maxLines = 2)
      if (order.size > 1) {
        Text("上から順に配置 · ${index+1} / ${order.size}枚")
        if (paged) SettingSwitch("1枚ずつ新しいページに追加", separate) { separate = !separate }
        Row(Modifier.horizontalScroll(rememberScrollState())) {
          order.indices.forEach { i ->
            FilterChip(i == index, { index = i }, { Text("${i+1}枚目") })
          }
        }
        Row {
          TextButton({ order = reordered(order, index, index-1); index-- }, enabled = index > 0) { Text("前へ") }
          TextButton({ order = reordered(order, index, index+1); index++ }, enabled = index < order.lastIndex) { Text("後へ") }
          TextButton({ order = order.filterIndexed { i,_ -> i != index }; index = 0; if (order.size == 1) separate = false }) { Text("除外") }
        }
      } else {
        Row {
          FilterChip(!background, { background = false }, { Text("移動できる画像") })
          FilterChip(background, { background = true }, { Text("背景に固定") })
        }
      }
      if (!background && !separate) {
        Text("表示中央から左右に ${offset.toInt()} dp")
        Slider(offset, { offset = it }, valueRange = -120f..120f, steps = 6)
        Text("サイズ ${(scale * 100).toInt()}%")
        Slider(scale, { scale = it }, valueRange = .25f..1.5f, steps = 4)
      }
    }
  }, confirmButton = { Button({ confirm(order, background, scale, offset, separate) }) { Text(if (background) "背景に追加" else "${order.size}枚を挿入") } },
    dismissButton = { TextButton(dismiss) { Text("キャンセル") } })
}
