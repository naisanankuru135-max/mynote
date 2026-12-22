package com.mynote.app.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp

@Composable internal fun PageCountInput(value: String, change: (String) -> Unit, title: String) {
  val valid = value.toIntOrNull()?.let { it in 1..500 } == true
  OutlinedTextField(value, { change(it.map { ch -> ch.digitToIntOrNull()?.digitToChar() ?: ch }.joinToString("")) },
    label = { Text(title) }, singleLine = true, modifier = Modifier.fillMaxWidth(),
    isError = !valid, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
    supportingText = { Text(if (value.isEmpty()) "枚数を入力してください" else if (!valid) "1〜500の整数を入力してください" else "1〜500枚") })
  Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement = Arrangement.spacedBy(6.dp)) {
    for (n in listOf(1,5,10,30,50,100)) FilterChip(value == n.toString(),{ change(n.toString()) },{ Text("$n") })
  }
}
