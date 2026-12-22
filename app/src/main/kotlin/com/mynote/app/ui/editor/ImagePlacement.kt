package com.mynote.app.ui.editor
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.background
import androidx.compose.ui.draw.clipToBounds

import android.net.Uri
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawscope.clipRect
import com.mynote.app.data.*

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

internal data class PlacementPlan(val rotations: Map<Uri,Int> = emptyMap(),val inset:Float=0f,
  val square:Boolean=false,val tiles:Int=1,val behind:Boolean=false,val cuts:List<Float> = emptyList()) {
  fun crop():List<NormalizedPoint> {
    if(inset==0f && cuts.all{it==0f})return emptyList()
    val (l,t,r,b)=cuts.ifEmpty{List(4){inset}}
    return listOf(NormalizedPoint(l,t),NormalizedPoint(1-r,t),NormalizedPoint(1-r,1-b),NormalizedPoint(l,1-b))
  }
}

@Composable
internal fun ImagePlacement(input: List<Uri>, page: Int, fixed: Boolean, paged: Boolean, dismiss: () -> Unit,
  paper: com.mynote.app.data.PageMeta?, center: androidx.compose.ui.geometry.Offset,
  scanAgain:(List<Uri>,Int)->Unit,
  confirm: (List<Uri>, Boolean, Float, Float, Boolean, PlacementPlan) -> Unit) {
  val context = LocalContext.current
  var order by remember(input) { mutableStateOf(input) }
  var undo by remember(input) { mutableStateOf<Pair<List<Uri>,Int>?>(null) }
  var separate by remember(input) { mutableStateOf(false) }
  var index by remember(input) { mutableIntStateOf(0) }
  var background by remember(input) { mutableStateOf(fixed) }
  var scale by remember { mutableFloatStateOf(1f) }
  var offset by remember { mutableFloatStateOf(0f) }
  val uri = order[index]
  var plan by remember(input){mutableStateOf(PlacementPlan())}
  val degrees=plan.rotations[uri]?:0
  var cropTool by remember{mutableStateOf(false)}
  var edge by remember{mutableIntStateOf(0)}
  val cuts=plan.cuts.ifEmpty{List(4){plan.inset}}
  val retake=androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.GetContent()){ fresh ->
    if(fresh!=null) order=order.toMutableList().apply{set(index,fresh)}
  }
  val dimensions by produceState<List<Pair<Float,Float>>>(emptyList(), input) {
    value = withContext(Dispatchers.IO) {
      input.map { source ->
        ensureActive()
        val opts = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
        runCatching { context.contentResolver.openInputStream(source)?.use { android.graphics.BitmapFactory.decodeStream(it,null,opts) } }
        if (opts.outWidth > 0 && opts.outHeight > 0) 320f to (320f*opts.outHeight/opts.outWidth).coerceIn(80f,640f)
        else 260f to 190f
      }
    }
  }
  val sample by produceState<android.graphics.Bitmap?>(null, uri) {
    value = null
    value = withContext(Dispatchers.IO) {
      runCatching {
        previewPhoto(context, uri) ?: context.contentResolver.openInputStream(uri)?.use { stream ->
          val bytes = ByteArray(512*1024)
          var count = 0
          while (count < bytes.size) {
            val n = stream.read(bytes,count,bytes.size-count)
            if (n <= 0) break
            count += n
          }
          if (count == bytes.size) return@use null
          val raw = String(bytes,0,count,Charsets.UTF_8)
          if (!raw.contains("<svg", true)) return@use null
          com.mynote.app.data.SvgRenderer.renderToBitmap(com.mynote.app.data.SvgSanitizer.sanitize(raw),520,380)
        }
      }.getOrNull()
    }
  }
  AlertDialog(onDismissRequest = dismiss, title = { Text("画像を挿入 · ${page}ページ") }, text = {
    Column(Modifier.verticalScroll(rememberScrollState())) {
      sample?.let {
        if (paged && paper != null && dimensions.size == input.size && !separate) {
          val w = paper.effectiveWidthDp.coerceAtLeast(1f)
          val h = paper.effectiveHeightDp.coerceAtLeast(1f)
          val sources = order.map { image ->
            val (sw, sh) = dimensions.getOrNull(input.indexOf(image)) ?: (260f to 190f)
            com.mynote.app.data.ImageItem(fileName="",x=0f,y=0f,widthDp=sw*scale,heightDp=(if(plan.square) sw else sh)*scale)
          }
          val boxes = com.mynote.app.data.arrangePictures(sources,w,h,center.x+offset,center.y)
          Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            for (fixedOption in (if (order.size == 1) listOf(false,true) else listOf(false))) {
              BoxWithConstraints(Modifier.weight(1f).height(164.dp)) {
                val ratio = minOf(maxWidth.value/w, maxHeight.value/h)
                Box(Modifier.align(androidx.compose.ui.Alignment.Center).size((w*ratio).dp,(h*ratio).dp)
                  .background(MaterialTheme.colorScheme.surfaceVariant).clipToBounds()) {
                  if (fixedOption) Image(it.asImageBitmap(),"背景に固定",Modifier.fillMaxSize().rotate(degrees.toFloat()))
                  else boxes.forEachIndexed { i, box ->
                    val bounds = Modifier.offset((box.x*ratio).dp,(box.y*ratio).dp).size((box.widthDp*ratio).dp,(box.heightDp*ratio).dp)
                    if (i == index) Image(it.asImageBitmap(),"用紙上の画像",bounds.rotate(degrees.toFloat()))
                    else Box(bounds.background(MaterialTheme.colorScheme.outline.copy(alpha=.3f)))
                  }
                }
              }
            }
          }
          if (order.size == 1) Row {
            Text("移動できる画像",Modifier.weight(1f),style = MaterialTheme.typography.labelSmall)
            Text("背景に固定",Modifier.weight(1f),style = MaterialTheme.typography.labelSmall)
          }
        } else Box(Modifier.fillMaxWidth().height(158.dp).clipToBounds().background(MaterialTheme.colorScheme.surfaceVariant),
          contentAlignment = androidx.compose.ui.Alignment.Center) {
          Image(it.asImageBitmap(), "選択中の画像",Modifier.fillMaxSize().padding(6.dp))
        }
        Text(if (separate) "この直後に新規ページを1枚ずつ挿入" else if (background) "下敷きとして固定" else "大きさと位置の目安", style = MaterialTheme.typography.bodySmall)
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
          TextButton({ undo = order to index; order = order.filterIndexed { i,_ -> i != index }; index = index.coerceAtMost(order.lastIndex); if (order.size == 1) separate = false }) { Text("除外") }
        }
      } else {
        Row {
          FilterChip(!background, { background = false }, { Text("移動できる画像") })
          FilterChip(background, { background = true }, { Text("背景に固定") })
        }
      }
      undo?.let { prev -> TextButton({ order = prev.first; index = prev.second; undo = null; background = false }) { Text("除外前の並びに戻す") } }
      Row(Modifier.horizontalScroll(rememberScrollState())) {
        TextButton({plan=plan.copy(rotations=plan.rotations+(uri to (degrees+90)%360))}) {Text("右回転 · $degrees°")}
        TextButton({scanAgain(order,index)}){Text("この1枚を撮り直す")}
        TextButton({retake.launch("image/*")}){Text("この画像を差し替え")}
      }
      Row(Modifier.horizontalScroll(rememberScrollState())) {
        if(background) {
          listOf(1,2,4).forEach { n -> FilterChip(plan.tiles==n,{plan=plan.copy(tiles=n)},
            {Text(if(n==1)"全体表示" else "敷き詰め $n×$n")}) }
        } else {
          FilterChip(plan.square,{plan=plan.copy(square=!plan.square)},{Text(if(plan.square)"1:1" else "元の比率")})
          FilterChip(cropTool||plan.crop().isNotEmpty(),{cropTool=!cropTool},{Text("切り抜き")})
          if(!separate) FilterChip(plan.behind,{plan=plan.copy(behind=!plan.behind)},{Text("画像の背面へ")})
        }
      }
      if(!background && cropTool) {
        Text("配置前の切り抜き · 選んだ画像すべてに適用")
        sample?.let{bmp->
          val ratio=bmp.width.toFloat()/bmp.height
          Box(Modifier.fillMaxWidth(),contentAlignment=androidx.compose.ui.Alignment.Center){
            Image(bmp.asImageBitmap(),"残す範囲",Modifier.size((150*minOf(ratio,1f)).dp,(150*minOf(1/ratio,1f)).dp).drawWithContent {
              clipRect(size.width*cuts[0],size.height*cuts[1],size.width*(1-cuts[2]),size.height*(1-cuts[3])){
                this@drawWithContent.drawContent()
              }
            })
          }
        }
        Row(Modifier.horizontalScroll(rememberScrollState())){
          listOf("左","上","右","下").forEachIndexed{i,n->FilterChip(edge==i,{edge=i},{Text(n+" "+(100*cuts[i]).toInt()+"%")})}
          TextButton({plan=plan.copy(cuts=emptyList(),inset=0f)}){Text("元に戻す")}
        }
        Slider(cuts[edge],{v->plan=plan.copy(cuts=cuts.toMutableList().apply{set(edge,v)})},valueRange=0f..0.49f)
      }
      if (!background && !separate) {
        Text("表示中央から左右に ${offset.toInt()} dp")
        Slider(offset, { offset = it }, valueRange = -120f..120f, steps = 6)
        Text("サイズ ${(scale * 100).toInt()}%")
        Slider(scale, { scale = it }, valueRange = .25f..1.5f, steps = 4)
      }
    }
  }, confirmButton = { Button({ confirm(order, background, scale, offset, separate, plan) }) { Text(if (background) "背景に追加" else "${order.size}枚を挿入") } },
    dismissButton = { TextButton(dismiss) { Text("キャンセル") } })
}
