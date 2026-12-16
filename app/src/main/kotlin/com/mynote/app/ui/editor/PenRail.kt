package com.mynote.app.ui.editor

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
        "蛍光" -> {
          drawPath(Path().apply { moveTo(5f,15f);lineTo(17f,3f);lineTo(23f,9f);lineTo(11f,21f)
            lineTo(5f,21f);close() }, ink, style=outline)
          line(8f,12f,14f,18f);line(4f,23f,13f,23f,3f)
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

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun PenKey(slot: PenSlot, picked: Boolean, mono: Boolean, haptic: Boolean, use: () -> Unit, edit: () -> Unit) {
  val feedback = LocalHapticFeedback.current
  val color = Color(slot.colorHex).copy(alpha = 1f)
  val name = if (slot.toolType == PenToolType.HIGHLIGHTER) "蛍光" else "ペン"
  val label = "${slot.label}　${slot.sizeDp} dp"
  Column(Modifier.size(48.dp).clip(RoundedCornerShape(14.dp))
    .background(if (picked) MaterialTheme.colorScheme.primaryContainer else Color.Transparent)
    .semantics { contentDescription = label; selected = picked }
    .combinedClickable(role = Role.Button, onClick = {
      if (haptic) feedback.performHapticFeedback(HapticFeedbackType.TextHandleMove)
      use()
    }, onLongClickLabel = "色と太さを変更", onLongClick = edit),
    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
    Box(Modifier.size(30.dp).background(if (color.luminance() > .48f) Color(0xff293642) else Color.White,
      RoundedCornerShape(9.dp)), contentAlignment = Alignment.Center) {
      ToolGlyph(name, color, slot.sizeDp)
    }
    if (mono) Text(einkColorDisplayName(slot.colorHex), style = MaterialTheme.typography.labelSmall, maxLines = 1)
    else Box(Modifier.padding(top = 3.dp).width(if (picked) 28.dp else 16.dp).height(if (picked) 4.dp else 2.dp)
      .background(if (picked) MaterialTheme.colorScheme.primary else color, RoundedCornerShape(4.dp)))
  }
}

@Composable
internal fun PenOrganizer(box: List<PenSlot>, initial: List<String>, commit: (List<String>) -> Unit, dismiss: () -> Unit) {
  var ids by remember { mutableStateOf(penRail(box, initial).map { it.id }) }
  var dragging by remember { mutableStateOf(-1) }
  var shift by remember { mutableFloatStateOf(0f) }
  val pitch = with(LocalDensity.current) { 48.dp.toPx() }
  AlertDialog(onDismissRequest = dismiss, title = { Text("このノートのペン") }, text = {
    Column {
      Text("上のペンを左右にドラッグして並べ替えます。最大8本まで選べます。", style = MaterialTheme.typography.bodySmall)
      Row(Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 12.dp)) {
        ids.forEachIndexed { i, id ->
          val slot = box.firstOrNull { it.id == id } ?: return@forEachIndexed
          Box(Modifier.size(48.dp).graphicsLayer { translationX = if (dragging == i) shift else 0f }
            .background(if (i == dragging) MaterialTheme.colorScheme.primaryContainer else Color.Transparent, RoundedCornerShape(12.dp))
            .semantics {
              contentDescription = slot.label
              customActions = listOf(CustomAccessibilityAction("左へ") { ids = reordered(ids,i,i-1); true },
                CustomAccessibilityAction("右へ") { ids = reordered(ids,i,i+1); true })
            }.pointerInput(ids, i) {
              detectDragGestures(onDragStart = { dragging = i }, onDragEnd = {
                ids = reordered(ids, i, (i + (shift / pitch).roundToInt()).coerceIn(ids.indices))
                dragging = -1; shift = 0f
              }, onDragCancel = { dragging = -1; shift = 0f }) { change, delta -> change.consume(); shift += delta.x }
            }, contentAlignment = Alignment.Center) {
            PenKeyPreview(slot)
          }
        }
      }
      Column(Modifier.weight(1f, false).verticalScroll(rememberScrollState())) {
        box.forEach { slot ->
          val selected = slot.id in ids
          val enabled = if (selected) ids.size > 1 else ids.size < 8
          Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).clickable(enabled = enabled) {
            ids = if (selected) ids - slot.id else ids + slot.id
          }, verticalAlignment = Alignment.CenterVertically) {
            PenKeyPreview(slot)
            Text(slot.label, Modifier.padding(horizontal = 8.dp).weight(1f))
            Checkbox(selected, null, enabled = enabled)
          }
        }
      }
      TextButton(onClick = { ids = penRail(box, emptyList()).map { it.id } }) { Text("初期配置に戻す") }
    }
  }, confirmButton = { TextButton(onClick = { commit(ids); dismiss() }) { Text("完了") } },
    dismissButton = { TextButton(onClick = dismiss) { Text("キャンセル") } })
}

@Composable
private fun PenKeyPreview(slot: PenSlot) {
  val ink = Color(slot.colorHex).copy(alpha = 1f)
  Box(Modifier.size(36.dp).background(if (ink.luminance() > .48f) Color.DarkGray else Color.White, RoundedCornerShape(10.dp)),
    contentAlignment = Alignment.Center) {
    ToolGlyph(if (slot.toolType == PenToolType.HIGHLIGHTER) "蛍光" else "ペン", ink, slot.sizeDp)
  }
}
