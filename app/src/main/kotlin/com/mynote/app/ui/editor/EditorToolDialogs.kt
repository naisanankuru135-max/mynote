package com.mynote.app.ui.editor

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.mynote.app.data.ObjectAlignMode
import com.mynote.app.data.ObjectLayoutHelper

internal fun pageSelection(raw: String, count: Int): List<Int>? {
  if (count <= 0 || raw.length > 4096) return null
  val text = java.text.Normalizer.normalize(raw, java.text.Normalizer.Form.NFKC).trim()
    .replace(Regex("\\s*[-–−~〜]\\s*"), "-")
    .replace(Regex("\\s*[,、]\\s*"), ",").replace(Regex("\\s+"), ",")
  val pages = sortedSetOf<Int>()
  var work = 0L
  for (token in text.split(',')) {
    val first = token.substringBefore('-').toIntOrNull() ?: return null
    val last = token.substringAfter('-').toIntOrNull() ?: return null
    if (first !in 1..count || last !in first..count) return null
    work += last - first + 1
    if (work > 100000) return null
    pages.addAll(first..last)
  }
  return pages.toList()
}

@Composable
internal fun ExtractDialog(vm: EditorViewModel, index: Int?, dismiss: () -> Unit, annotated: ((List<Int>) -> Unit)? = null, save: (List<Int>) -> Unit) {
  var input by rememberSaveable { mutableStateOf(((index ?: 0) + 1).toString()) }
  val count by produceState(-1, vm, index) { value = vm.sourcePageCount() }
  val pages = remember(input, count) { pageSelection(input, count) }
  AlertDialog(onDismissRequest = dismiss, title = { Text("元のPDFから抽出") },
    text = {
      Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        when {
          count < 0 -> Text("ページ数を確認しています…")
          count == 0 -> Text("元のPDFを開けません。PDFのページで開き直すか、「書き出し」からノートを保存してください。")
          else -> {
            Text("元のPDFは全${count}ページです。「原稿だけ」にはノートの書き込みは入りません。")
            val state=vm.uiState.value
            val mapping=state.pages.withIndex().filter{it.value.pdfSourceFileName==state.currentPage?.pdfSourceFileName && it.value.pdfPageIndex!=null}.groupBy{it.value.pdfPageIndex}
            pages?.take(12)?.forEach { n ->
              Text("原稿 $n → ノート "+(mapping[n-1]?.joinToString { (it.index+1).toString() } ?: "該当なし"))
            }
            OutlinedTextField(input, { input = it }, label = { Text("ページ番号（例 1, 3-5）") },
              isError = pages == null, singleLine = true,
              supportingText = { Text(if (pages == null) "1〜${count}の番号か、小さい順の範囲を入力してください" else "重複を除き、元の順に${pages.size}ページを保存") })
          }
        }
      }
    },
    confirmButton = { if (count > 0) Button(enabled = pages != null, onClick = { pages?.let(save) }) { Text("原稿だけを保存") } },
    dismissButton = { Column {
      if (annotated != null) TextButton(enabled = pages != null, onClick = { pages?.let(annotated) }) { Text("書き込み付きで書き出す") }
      TextButton(onClick = dismiss) { Text("閉じる") }
    } })
}

internal fun polygonPoints(sides: Int): List<com.mynote.app.data.NormalizedPoint> {
  require(sides in 3..12)
  return List(sides) { i ->
    val a = 2 * Math.PI * i / sides - Math.PI / 2
    com.mynote.app.data.NormalizedPoint(.5f + .45f * kotlin.math.cos(a).toFloat(), .5f + .45f * kotlin.math.sin(a).toFloat())
  }
}

@Composable
internal fun PolygonPicker(close: () -> Unit, add: (List<com.mynote.app.data.NormalizedPoint>) -> Unit) {
  var sides by rememberSaveable { mutableIntStateOf(3) }
  val vertices = polygonPoints(sides)
  val ink = MaterialTheme.colorScheme.primary
  AlertDialog(onDismissRequest = close, title = { Text("多角形を挿入") },
    text = { Column(horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally) {
      androidx.compose.foundation.Canvas(Modifier.size(110.dp)) {
        (vertices + vertices.first()).zipWithNext { a,b ->
          drawLine(ink, androidx.compose.ui.geometry.Offset(a.x * size.width, a.y * size.height),
            androidx.compose.ui.geometry.Offset(b.x * size.width, b.y * size.height), 3.dp.toPx())
        }
      }
      Text("正${sides}角形")
      Row {
        TextButton(enabled = sides > 3, onClick = { sides-- }) { Text("−1辺") }
        TextButton(enabled = sides < 12, onClick = { sides++ }) { Text("＋1辺") }
      }
      Slider(sides.toFloat(), { sides = it.toInt() }, valueRange = 3f..12f, steps = 8)
    } },
    confirmButton = { Button({ add(vertices) }) { Text("画面中央に挿入") } },
    dismissButton = { TextButton(close) { Text("キャンセル") } })
}

@Composable
internal fun AlignmentDialog(state: EditorUiState, vm: EditorViewModel) {
  val chosen=ObjectLayoutHelper.collectBounds(state.pageObjects,targetIds=state.selectedObjectIds)
  val count=chosen.size
  var reference by remember{mutableStateOf(0)}
  var pending by remember { mutableStateOf<ObjectAlignMode?>(null) }
  pending?.let { operation ->
    AlertDialog(onDismissRequest = { pending = null },
      title = { Text("対象の${count}件を整列しますか？") },
      text = { Column {
        val bounds=chosen
        val offsets = ObjectLayoutHelper.computeAlignDeltas(bounds,operation,state.alignBox(reference,bounds,operation))
        Text("整列後の配置")
        val ink = MaterialTheme.colorScheme.primary
        androidx.compose.foundation.Canvas(Modifier.fillMaxWidth().height(140.dp)) {
          val after= bounds.map{b->val (x,y)=offsets[b.key]?: (0f to 0f); b.copy(left=b.left+x,right=b.right+x,top=b.top+y,bottom=b.bottom+y)}
          val left = after.minOfOrNull { it.left } ?: 0f
          val top = after.minOfOrNull { it.top } ?: 0f
          val scale = minOf(size.width / ((after.maxOfOrNull { it.right } ?: 1f) - left).coerceAtLeast(1f),
            size.height / ((after.maxOfOrNull { it.bottom } ?: 1f) - top).coerceAtLeast(1f))
          for (b in bounds) {
            val d = offsets[b.key] ?: (0f to 0f)
            drawRect(ink, androidx.compose.ui.geometry.Offset((b.left-left+d.first)*scale,(b.top-top+d.second)*scale),
              androidx.compose.ui.geometry.Size(b.width*scale,b.height*scale),style=androidx.compose.ui.graphics.drawscope.Stroke(2.dp.toPx()))
          }
        }
        Text("一部だけ動かす場合は、なげなわで対象を選んでください。")
      } },
      confirmButton = { TextButton({ pending = null; vm.alignPageObjects(operation,reference) }) { Text("${count}件に適用") } },
      dismissButton = { TextButton({ pending = null }) { Text("キャンセル") } })
    return
  }
  AlertDialog(onDismissRequest = vm::dismissAlignSheet, title = { Text("整列・均等配置") },
    text = {
      Column(Modifier.verticalScroll(rememberScrollState())) {
        Text((if (state.selectedObjectIds.isEmpty()) "ページ全体" else "選択中") + "の対象　${count}件")
        Text("基準を選ぶ · 均等配置は選択範囲内の3件から")
        listOf("対象の外枠","ページ","最後の選択").forEachIndexed{i,name->
          TextButton({reference=i},enabled=i!=2||state.selectedObjectIds.isNotEmpty()){Text((if(i==reference)"✓ " else "")+name)}
        }
        ObjectAlignMode.entries.chunked(2).forEach { pair ->
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            pair.forEach { mode ->
              val distribute = mode == ObjectAlignMode.DISTRIBUTE_H || mode == ObjectAlignMode.DISTRIBUTE_V
              FilledTonalButton(enabled = count >= (if (distribute) 3 else if(reference==1)1 else 2),
                onClick = { pending=mode }, modifier = Modifier.weight(1f)) { Text(when (mode) {
                  ObjectAlignMode.LEFT -> "⇤ "
                  ObjectAlignMode.RIGHT -> "⇥ "
                  ObjectAlignMode.TOP -> "↑ "
                  ObjectAlignMode.BOTTOM -> "↓ "
                  ObjectAlignMode.DISTRIBUTE_H -> "↔ "
                  ObjectAlignMode.DISTRIBUTE_V -> "↕ "
                  else -> "⊕ "
                } + mode.label) }
            }
          }
        }
      }
    }, confirmButton = { TextButton(onClick = vm::dismissAlignSheet) { Text("閉じる") } })
}

@Composable
internal fun DiagramDialog(state:EditorUiState,dismiss: () -> Unit, clean: () -> Unit, export: () -> Unit) {
  AlertDialog(onDismissRequest = dismiss, title = { Text("図解とPowerPoint") },
    text = {
      Column(Modifier.verticalScroll(rememberScrollState())) {
        DiagramCompare(state)
        Text("例　手描きの四角と矢印 → □ → □　図形と文字は個別に編集できます。")
        Text("清書するとページの図形が変わります。「元に戻す」で取り消せます。")
        FilledTonalButton(onClick = { dismiss(); clean() }) { Text("ページの図形を清書") }
        Text("今の図形とテキストをそのまま保存します。手書きの線は先に清書してください。")
        Button(onClick = { dismiss(); export() }) { Text("PPTXに書き出す") }
      }
    }, confirmButton = { TextButton(onClick = dismiss) { Text("閉じる") } })
}

@Composable
internal fun ConfirmCover(dismiss: () -> Unit, add: () -> Unit, auto: () -> Unit = {}, preview: @Composable () -> Unit = {}) {
  AlertDialog(onDismissRequest = dismiss,
    title = { Text("表紙を追加しますか？") },
    text = { Column { preview(); Text("先頭に表紙を1ページ追加します。今の1ページ目は2ページ目になります。")
      TextButton({ dismiss(); auto() }) { Text("追加せず1ページ目を自動表示") } } },
    confirmButton = { Button(onClick = { dismiss(); add() }) { Text("表紙を追加") } },
    dismissButton = { TextButton(onClick = dismiss) { Text("キャンセル") } })
}
