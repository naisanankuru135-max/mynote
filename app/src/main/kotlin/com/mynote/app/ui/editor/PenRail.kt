package com.mynote.app.ui.editor
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress

import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import com.mynote.app.data.*
import com.mynote.app.ui.theme.einkColorDisplayName
import kotlin.math.roundToInt

internal fun penRail(box: List<PenSlot>, ids: List<String>): List<PenSlot> {
  val chosen = ids.distinct().mapNotNull { id -> box.find { it.id == id } }.take(8)
  if (chosen.isNotEmpty()) return chosen
  val marker = box.firstOrNull { it.toolType == PenToolType.HIGHLIGHTER }
  return (box.filterNot { it.toolType == PenToolType.HIGHLIGHTER }.take(3) + listOfNotNull(marker)).distinctBy { it.id }
}

internal fun <T> reordered(list: List<T>, from: Int, to: Int): List<T> {
  if (from !in list.indices || to !in list.indices || from == to) return list
  return list.toMutableList().apply { add(to, removeAt(from)) }
}

@Composable
internal fun ToolGlyph(label: String, ink: Color, width: Float = 3f, modifier: Modifier = Modifier) {
  Canvas(modifier.size(26.dp)) {
    scale(size.minDimension / 26f, pivot = Offset.Zero) {
      val outline = Stroke(1.8f, cap = StrokeCap.Round, join = StrokeJoin.Round)
      fun line(a:Float,b:Float,c:Float,d:Float,w:Float = 1.8f) =
        drawLine(ink, Offset(a,b), Offset(c,d), w, StrokeCap.Round)
      when (label) {
        "消去" -> {
          drawPath(Path().apply { moveTo(3f,15f);lineTo(15f,3f);lineTo(23f,11f);lineTo(12f,22f)
            lineTo(10f,22f);close() }, ink, style = outline)
          line(9f,9f,17f,17f);line(10f,22f,23f,22f)
        }
        "なげなわ" -> {
          drawOval(ink, Offset(3f,4f), androidx.compose.ui.geometry.Size(20f,15f),
            style = Stroke(1.8f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(4f,2f))))
          drawCircle(ink,2.4f,Offset(8f,18f),style=outline);line(10f,20f,15f,24f)
        }
        "図形" -> {
          drawCircle(ink,6f,Offset(9f,9f),style=outline)
          drawRect(ink,Offset(12f,12f),androidx.compose.ui.geometry.Size(10f,10f),style=outline)
        }
        "テープ" -> {
          drawCircle(ink,8f,Offset(11f,12f),style=outline)
          drawCircle(ink,3f,Offset(11f,12f),style=outline);line(11f,20f,23f,20f)
        }
        "万年筆" -> {
          drawPath(Path().apply {
            moveTo(3f,23f);lineTo(6f,10f);lineTo(15f,6f);lineTo(20f,11f)
            lineTo(16f,20f);close()
          }, ink, style = outline)
          line(15f,3f,23f,11f,3f)
          line(4f,22f,11f,15f)
          drawCircle(ink,2.4f,Offset(11f,15f))
          line(17f,23f,24f,23f,width.coerceIn(1f,4f))
        }
        "破線", "点線" -> {
          line(5f,17f,18f,4f,4f)
          if (label == "破線") { line(3f,23f,10f,23f);line(16f,23f,23f,23f) }
          else for (x in 4..22 step 6) drawCircle(ink,1.6f,Offset(x.toFloat(),23f))
        }
        "平筆", "水彩", "エア" -> {
          line(12f,14f,21f,4f,5f)
          drawPath(Path().apply {
            moveTo(3f,22f);lineTo(6f,14f);lineTo(10f,12f);lineTo(15f,17f)
            lineTo(12f,21f);close()
          }, ink)
          if (label == "エア") for (x in 2..8 step 3) drawCircle(ink,1f,Offset(x.toFloat(),12f-x))
        }
        "蛍光" -> {
          // Upright, broad barrel, asymmetric chisel and a flat swatch.
          drawRoundRect(ink, Offset(7f,1f), androidx.compose.ui.geometry.Size(12f,12f),
            androidx.compose.ui.geometry.CornerRadius(2f))
          drawPath(Path().apply { moveTo(7f,14f);lineTo(19f,14f);lineTo(17f,17f)
            lineTo(17f,20f);lineTo(9f,20f);lineTo(9f,18f);close() }, ink)
          drawRect(ink, Offset(2f,22f), androidx.compose.ui.geometry.Size(22f,4f))
        }
        else -> {
          drawPath(Path().apply { moveTo(4f,21f);lineTo(6f,13f);lineTo(17f,2f);lineTo(23f,8f)
            lineTo(12f,19f);close() },ink,style=outline)
          line(14f,5f,20f,11f);line(6f,13f,12f,19f);line(14f,22f,23f,22f,width.coerceIn(1f,5f))
        }
      }
    }
  }
}

internal fun PenSlot.liveName() = "${toolType.displayName} ${einkColorDisplayName(colorHex)}"

@Composable
internal fun StrokeSample(slot: PenSlot) {
  val color = Color(slot.colorHex).copy(alpha = slot.alpha.coerceIn(.05f, 1f))
  val marker = slot.toolType == PenToolType.HIGHLIGHTER
  Box(Modifier.fillMaxWidth().height(60.dp).clip(RoundedCornerShape(12.dp))
    .background(if (color.luminance() > .8f && !marker) Color(0xff30333b) else Color(0xfffaf9f4)),
    contentAlignment = Alignment.Center) {
    if (marker) Text("大切なところに線を引く", color = Color(0xff243040))
    Canvas(Modifier.fillMaxSize().padding(horizontal = 28.dp)) {
      val stroke = slot.sizeDp.dp.toPx().coerceAtLeast(1f)
      if (marker) drawLine(color, Offset(0f,center.y), Offset(size.width,center.y), stroke, StrokeCap.Square)
      else {
        val effect = when (slot.toolType) {
          PenToolType.DASHED_PEN -> PathEffect.dashPathEffect(floatArrayOf(12.dp.toPx(), 8.dp.toPx()))
          PenToolType.DOTTED_PEN -> PathEffect.dashPathEffect(floatArrayOf(1f, stroke + 4.dp.toPx()))
          else -> null
        }
        drawPath(Path().apply {
          moveTo(0f,center.y)
          cubicTo(size.width*.33f,0f,size.width*.66f,size.height,size.width,center.y)
        }, color, style = Stroke(stroke, cap = StrokeCap.Round, pathEffect = effect))
      }
    }
  }
}

internal fun penName(type: PenToolType): String = when (type) {
  PenToolType.HIGHLIGHTER -> "蛍光"
  PenToolType.FOUNTAIN_PEN -> "万年筆"
  PenToolType.BALLPOINT -> "ボール"
  PenToolType.DASHED_PEN -> "破線"
  PenToolType.DOTTED_PEN -> "点線"
  PenToolType.PENCIL_FINE -> "鉛筆"
  PenToolType.WATERCOLOR -> "水彩"
  PenToolType.AIRBRUSH -> "エア"
  PenToolType.CHISEL -> "平筆"
  PenToolType.OUTLINE_GEL -> "白抜き"
  PenToolType.SHADOW_GEL -> "影付き"
  PenToolType.WIRE_PEN -> "等幅"
}

// Keep the active pen and a marker reachable even on a narrow writing bar.
internal fun visiblePens(pens: List<PenSlot>, limit: Int, active: String?): List<PenSlot> {
  if (pens.size <= limit) return pens
  val picked = pens.find { it.id == active }
  val marker = pens.firstOrNull { it.toolType == PenToolType.HIGHLIGHTER }
  val normal = pens.firstOrNull { it.toolType != PenToolType.HIGHLIGHTER }
  val base = (listOfNotNull(marker, normal) + pens).distinctBy { it.id }.take(limit)
  val fixed = pens.filter { it in base }
  if (picked == null || picked in base || limit <= 0) return fixed
  val swap = fixed.indexOfLast { it != marker }.coerceAtLeast(0)
  return fixed.toMutableList().apply { set(swap, picked) }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun PenKey(slot: PenSlot, picked: Boolean, mono: Boolean, haptic: Boolean, use: () -> Unit, edit: () -> Unit) {
  val feedback = LocalHapticFeedback.current
  val color = Color(slot.colorHex).copy(alpha = 1f)
  val name = penName(slot.toolType)
  val label = "${slot.liveName()}　${slot.sizeDp} dp"
  val shape = RoundedCornerShape(12.dp)
  Column(Modifier.width(48.dp).heightIn(min = 48.dp).clip(shape)
    .background(if (picked) MaterialTheme.colorScheme.primaryContainer else Color.Transparent)
    .then(if (picked) Modifier.border(2.dp, MaterialTheme.colorScheme.primary, shape) else Modifier)
    .semantics { contentDescription = label; selected = picked }
    .combinedClickable(role = Role.Button, onClick = {
      if (haptic) feedback.performHapticFeedback(HapticFeedbackType.TextHandleMove)
      use()
    }, onLongClickLabel = "色と太さを変更", onLongClick = edit).padding(vertical = 3.dp),
    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
    Box(Modifier.size(if (mono) 27.dp else 34.dp).background(if (color.luminance() > .48f) Color(0xff293642) else Color.White,
      RoundedCornerShape(7.dp)), contentAlignment = Alignment.Center) {
      ToolGlyph(name, color, slot.sizeDp, Modifier.size(if (mono) 23.dp else 29.dp))
    }
    if (mono) Text(einkColorDisplayName(slot.colorHex),
      style = MaterialTheme.typography.labelSmall, maxLines = 1,
      color = if (picked) MaterialTheme.colorScheme.onPrimaryContainer else LocalContentColor.current)
  }
}

@Composable
internal fun PenOrganizer(box: List<PenSlot>, initial: List<String>, wasLocal: Boolean, commit: (List<String>, Boolean) -> Unit, dismiss: () -> Unit) {
  var local by remember { mutableStateOf(wasLocal || initial.isEmpty()) }
  var ids by remember { mutableStateOf(penRail(box, initial).map { it.id }) }
  var moving by remember { mutableStateOf<String?>(null) }
  var dragging by remember { mutableStateOf(-1) }
  var shift by remember { mutableFloatStateOf(0f) }
  val pitch = with(LocalDensity.current) { 48.dp.toPx() }
  AlertDialog(onDismissRequest = dismiss, title = { Text("このノートのペン") }, text = {
    Column(Modifier.verticalScroll(rememberScrollState())) {
      SettingSwitch("このノート専用の色・太さにする", local) { local = !local }
      Text(if (local) "ペンの種類・色・太さをこのノートだけに保存します。"
        else if (wasLocal) "完了すると専用のペン設定を解除し、共通のペンに戻ります。"
        else "色や太さの変更は共通のペンを使う他のノートにも反映されます。", style = MaterialTheme.typography.bodySmall)
      Text("${ids.size} / 8本　タップで左右に移動。長押しでも並べ替え可能。1本以上残してください。", style = MaterialTheme.typography.bodySmall)
      Row(Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 12.dp)) {
        ids.forEachIndexed { i, id ->
          val slot = box.firstOrNull { it.id == id } ?: return@forEachIndexed
          Box(Modifier.size(48.dp).graphicsLayer { translationX = if (dragging == i) shift else 0f }
            .clickable { moving = id }.background(if (i == dragging || id == moving) MaterialTheme.colorScheme.primaryContainer else Color.Transparent, RoundedCornerShape(12.dp))
            .semantics {
              contentDescription = slot.liveName()
              customActions = buildList {
                if (i > 0) add(CustomAccessibilityAction("左へ") { ids = reordered(ids,i,i-1); true })
                if (i < ids.lastIndex) add(CustomAccessibilityAction("右へ") { ids = reordered(ids,i,i+1); true })
              }
            }.pointerInput(ids, i) {
              detectDragGesturesAfterLongPress(onDragStart = { dragging = i }, onDragEnd = {
                ids = reordered(ids, i, (i + (shift / pitch).roundToInt()).coerceIn(ids.indices))
                dragging = -1; shift = 0f
              }, onDragCancel = { dragging = -1; shift = 0f }) { change, delta -> change.consume(); shift += delta.x }
            }, contentAlignment = Alignment.Center) {
            PenKeyPreview(slot)
          }
        }
      }
      val at = ids.indexOfFirst { it == moving }
      if (at >= 0) Row {
        TextButton({ ids = reordered(ids,at,at-1) }, enabled = at > 0) { Text("← 左へ") }
        TextButton({ ids = reordered(ids,at,at+1) }, enabled = at < ids.lastIndex) { Text("右へ →") }
      }
      Column {
        box.forEach { slot ->
          val selected = slot.id in ids
          val enabled = if (selected) ids.size > 1 else ids.size < 8
          Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).clickable(enabled = enabled) {
            ids = if (selected) ids - slot.id else ids + slot.id
          }, verticalAlignment = Alignment.CenterVertically) {
            PenKeyPreview(slot)
            Text("${slot.liveName()}・${slot.sizeDp} dp", Modifier.padding(horizontal = 8.dp).weight(1f))
            Checkbox(selected, null, enabled = enabled)
          }
        }
      }
      TextButton(onClick = { ids = penRail(box, emptyList()).map { it.id } }) { Text("初期配置に戻す") }
    }
  }, confirmButton = { TextButton(onClick = { commit(ids, local); dismiss() }) { Text("完了") } },
    dismissButton = { TextButton(onClick = dismiss) { Text("キャンセル") } })
}

@Composable
internal fun PenKeyPreview(slot: PenSlot) {
  val ink = Color(slot.colorHex).copy(alpha = 1f)
  Box(Modifier.size(36.dp).background(if (ink.luminance() > .48f) Color.DarkGray else Color.White, RoundedCornerShape(10.dp)),
    contentAlignment = Alignment.Center) {
    ToolGlyph(penName(slot.toolType), ink, slot.sizeDp)
  }
}

// 8dp outside, 4dp inside, 48dp per target and 1dp between targets.
internal fun toolbarSlots(widthDp: Int): Int = ((widthDp - 11) / 49).coerceAtLeast(1)
