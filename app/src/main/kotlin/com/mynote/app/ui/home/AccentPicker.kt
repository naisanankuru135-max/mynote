package com.mynote.app.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp

internal fun String.accentValue(): Int? = removePrefix("#").takeIf { it.length == 6 &&
  it.all { ch -> ch in "0123456789abcdefABCDEF" } }?.toIntOrNull(16)

@Composable
internal fun AccentPicker(text: String, change: (String) -> Unit) {
  Text("アクセントカラー", style = MaterialTheme.typography.labelLarge)
  FlowRow {
    listOf("007D72" to "青緑", "2865BC" to "青", "7442A4" to "紫", "BD4167" to "桃",
      "BC5725" to "橙", "487A38" to "緑").forEach { (hex, label) ->
      val color = Color(hex.toInt(16) or 0xff000000.toInt())
      val active = text.accentValue() == hex.toInt(16)
      Box(Modifier.size(48.dp).semantics { contentDescription = label }
        .selectable(active, role = Role.RadioButton) { change(hex) }.padding(6.dp)
        .background(color, CircleShape).border(1.dp, MaterialTheme.colorScheme.outline, CircleShape),
        contentAlignment = Alignment.Center) {
        if (active) Icon(Icons.Default.Check, null, tint = if (color.luminance() > .179f) Color.Black else Color.White)
      }
    }
  }
  val bad = text.isNotEmpty() && text.accentValue() == null
  OutlinedTextField(text, { change(it.trim()) }, singleLine = true, isError = bad,
    label = { Text("好きな色を指定（#RRGGBB）") },
    supportingText = { Text(if (bad) "例　#007D72 のように6桁で入力してください" else "文字が読める明るさに自動調整します") })
  if (text.isNotEmpty()) TextButton({ change("") }) { Text("テーマ本来の色に戻す") }
}
