package com.mynote.app.ui.editor

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Colorize
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import android.graphics.Color as AndroidColor
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * G-08: COPIC-inspired marker swatches & algorithmic Color Harmony studio helpers.
 */
data class MarkerSwatch(
  val code: String,
  val name: String,
  val argbHex: Long,
)

enum class ColorHarmonyMode(val label: String) {
  COMPLEMENTARY("補色"),
  ANALOGOUS("類似色"),
  TRIADIC("トライアド"),
  SPLIT_COMPLEMENTARY("スプリット補色"),
}

object ColorHarmonyHelper {
  val copicInspiredSwatches: List<MarkerSwatch> = listOf(
    MarkerSwatch("R29", "Lipstick Red", 0xFFED1C24),
    MarkerSwatch("RV04", "Shock Pink", 0xFFF48FB1),
    MarkerSwatch("YR04", "Chrome Orange", 0xFFF57C00),
    MarkerSwatch("Y06", "Yellow", 0xFFFDE047),
    MarkerSwatch("Y11", "Pale Yellow", 0xFFFFF59D),
    MarkerSwatch("YG03", "Yellow Green", 0xFF8BC34A),
    MarkerSwatch("G17", "Forest Green", 0xFF10B981),
    MarkerSwatch("BG15", "Aqua", 0xFF06B6D4),
    MarkerSwatch("B24", "Sky", 0xFF38BDF8),
    MarkerSwatch("B29", "Ultramarine", 0xFF2563EB),
    MarkerSwatch("B39", "Prussian Blue", 0xFF1E3A8A),
    MarkerSwatch("V09", "Violet", 0xFF7C3AED),
    MarkerSwatch("E33", "Sand", 0xFFD6B48F),
    MarkerSwatch("E29", "Burnt Umber", 0xFF78350F),
    MarkerSwatch("C1", "Cool Gray 1", 0xFFE2E8F0),
    MarkerSwatch("C4", "Cool Gray 4", 0xFF94A3B8),
    MarkerSwatch("C7", "Cool Gray 7", 0xFF475569),
    MarkerSwatch("100", "Black", 0xFF111827),
  )

  fun computeHarmony(baseArgb: Long, mode: ColorHarmonyMode): List<Long> {
    val hsv = FloatArray(3)
    AndroidColor.colorToHSV(baseArgb.toInt(), hsv)
    val h = hsv[0]
    val s = hsv[1].coerceAtLeast(0.25f)
    val v = hsv[2].coerceAtLeast(0.35f)

    fun make(hueShift: Float): Long {
      val newH = ((h + hueShift) % 360f + 360f) % 360f
      val rgb = AndroidColor.HSVToColor(0xFF, floatArrayOf(newH, s, v))
      return rgb.toLong() and 0xFFFFFFFFL
    }

    return when (mode) {
      ColorHarmonyMode.COMPLEMENTARY -> listOf(baseArgb, make(180f))
      ColorHarmonyMode.ANALOGOUS -> listOf(make(-30f), baseArgb, make(30f))
      ColorHarmonyMode.TRIADIC -> listOf(baseArgb, make(120f), make(240f))
      ColorHarmonyMode.SPLIT_COMPLEMENTARY -> listOf(baseArgb, make(150f), make(210f))
    }
  }

  fun toHexString(argb: Long): String = String.format("#%06X", argb.toInt() and 0xFFFFFF)

  fun parseHexOrNull(raw: String): Long? {
    val clean = raw.trim().removePrefix("#")
    if (clean.length != 6 && clean.length != 8) return null
    return runCatching {
      val parsed = clean.toLong(16)
      if (clean.length == 6) 0xFF000000L or parsed else parsed
    }.getOrNull()
  }
}

@Composable
fun ColorStudioPanel(
  selectedColorHex: Long,
  onSelectColor: (Long) -> Unit,
  onRequestScreenEyedropper: (() -> Unit)? = null,
) {
  val initialHsv = remember(selectedColorHex) {
    FloatArray(3).also { AndroidColor.colorToHSV(selectedColorHex.toInt(), it) }
  }
  var hue by remember(selectedColorHex) { mutableFloatStateOf(initialHsv[0]) }
  var sat by remember(selectedColorHex) { mutableFloatStateOf(initialHsv[1]) }
  var value by remember(selectedColorHex) { mutableFloatStateOf(initialHsv[2]) }
  var hexInput by remember(selectedColorHex) { mutableStateOf(ColorHarmonyHelper.toHexString(selectedColorHex)) }
  var harmonyMode by remember { mutableStateOf(ColorHarmonyMode.ANALOGOUS) }

  fun emitHsv() {
    val argb = AndroidColor.HSVToColor(0xFF, floatArrayOf(hue, sat, value)).toLong() and 0xFFFFFFFFL
    hexInput = ColorHarmonyHelper.toHexString(argb)
    onSelectColor(argb)
  }

  Column(
    verticalArrangement = Arrangement.spacedBy(10.dp),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(10.dp),
      modifier = Modifier.fillMaxWidth(),
    ) {
      Box(
        modifier = Modifier
          .size(38.dp)
          .clip(CircleShape)
          .background(Color(selectedColorHex))
          .border(2.dp, MaterialTheme.colorScheme.outline, CircleShape),
      )
      OutlinedTextField(
        value = hexInput,
        onValueChange = { next ->
          hexInput = next
          ColorHarmonyHelper.parseHexOrNull(next)?.let(onSelectColor)
        },
        label = { Text("HEXコード") },
        singleLine = true,
        modifier = Modifier.weight(1f),
      )
      if (onRequestScreenEyedropper != null) {
        OutlinedButton(onClick = onRequestScreenEyedropper) {
          Icon(Icons.Filled.Colorize, contentDescription = null, modifier = Modifier.size(16.dp))
          Spacer(Modifier.width(4.dp))
          Text("スポイト")
        }
      }
    }

    // Hue Ring + SV Wheel preview
    val wheelColors = remember {
      List(13) { i ->
        val hDeg = (i * 30f) % 360f
        Color(AndroidColor.HSVToColor(floatArrayOf(hDeg, 1f, 1f)))
      }
    }
    Box(
      contentAlignment = Alignment.Center,
      modifier = Modifier.fillMaxWidth(),
    ) {
      Canvas(
        modifier = Modifier
          .size(136.dp)
          .pointerInput(Unit) {
            detectTapGestures { offset ->
              val cx = size.width / 2f
              val cy = size.height / 2f
              val angle = Math.toDegrees(atan2((offset.y - cy).toDouble(), (offset.x - cx).toDouble())).toFloat()
              hue = ((angle % 360f) + 360f) % 360f
              val r = (hypot(offset.x - cx, offset.y - cy) / (size.width * 0.42f)).coerceIn(0.05f, 1f)
              sat = r
              emitHsv()
            }
          }
          .pointerInput(Unit) {
            detectDragGestures { change, _ ->
              change.consume()
              val cx = size.width / 2f
              val cy = size.height / 2f
              val angle = Math.toDegrees(atan2((change.position.y - cy).toDouble(), (change.position.x - cx).toDouble())).toFloat()
              hue = ((angle % 360f) + 360f) % 360f
              val r = (hypot(change.position.x - cx, change.position.y - cy) / (size.width * 0.42f)).coerceIn(0.05f, 1f)
              sat = r
              emitHsv()
            }
          },
      ) {
        drawCircle(
          brush = Brush.sweepGradient(wheelColors),
          radius = size.minDimension * 0.42f,
          style = Stroke(width = 22.dp.toPx()),
        )
        drawCircle(
          color = Color(AndroidColor.HSVToColor(floatArrayOf(hue, sat, value))),
          radius = size.minDimension * 0.24f,
        )
        val rad = Math.toRadians(hue.toDouble())
        val dist = size.minDimension * 0.42f
        val mx = center.x + (cos(rad) * dist).toFloat()
        val my = center.y + (sin(rad) * dist).toFloat()
        drawCircle(color = Color.White, radius = 6.dp.toPx(), center = Offset(mx, my), style = Stroke(width = 2.5f))
      }
    }

    Text("彩度 ${(sat * 100).roundToInt()}% / 明度 ${(value * 100).roundToInt()}%", style = MaterialTheme.typography.labelSmall)
    Slider(value = sat, onValueChange = { sat = it; emitHsv() }, valueRange = 0.0f..1f, modifier = Modifier.height(26.dp))
    Slider(value = value, onValueChange = { value = it; emitHsv() }, valueRange = 0.1f..1f, modifier = Modifier.height(26.dp))

    // Color Harmony row
    Row(
      horizontalArrangement = Arrangement.spacedBy(6.dp),
      modifier = Modifier.horizontalScroll(rememberScrollState()),
    ) {
      ColorHarmonyMode.entries.forEach { mode ->
        FilterChip(
          selected = harmonyMode == mode,
          onClick = { harmonyMode = mode },
          label = { Text(mode.label, style = MaterialTheme.typography.labelSmall) },
        )
      }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
      Text("調和カラー:", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold)
      ColorHarmonyHelper.computeHarmony(selectedColorHex, harmonyMode).forEach { col ->
        Box(
          modifier = Modifier
            .size(28.dp)
            .clip(CircleShape)
            .background(Color(col))
            .border(1.5.dp, MaterialTheme.colorScheme.outline, CircleShape)
            .clickable { onSelectColor(col) },
        )
      }
    }

    // COPIC Marker Swatches
    Text("COPIC マーカーパレット", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
    Row(
      horizontalArrangement = Arrangement.spacedBy(6.dp),
      modifier = Modifier.horizontalScroll(rememberScrollState()),
    ) {
      ColorHarmonyHelper.copicInspiredSwatches.forEach { sw ->
        Column(
          horizontalAlignment = Alignment.CenterHorizontally,
          modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable { onSelectColor(sw.argbHex) }
            .padding(horizontal = 4.dp, vertical = 2.dp),
        ) {
          Box(
            modifier = Modifier
              .size(26.dp)
              .clip(RoundedCornerShape(6.dp))
              .background(Color(sw.argbHex))
              .border(
                width = if ((selectedColorHex and 0xFFFFFFL) == (sw.argbHex and 0xFFFFFFL)) 2.dp else 1.dp,
                color = if ((selectedColorHex and 0xFFFFFFL) == (sw.argbHex and 0xFFFFFFL)) MaterialTheme.colorScheme.primary else Color.Gray.copy(alpha = 0.4f),
                shape = RoundedCornerShape(6.dp),
              ),
          )
          Text(sw.code, style = MaterialTheme.typography.labelSmall)
        }
      }
    }
  }
}
