package com.mynote.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import com.mynote.app.ui.theme.einkColorDisplayName

@Composable
internal fun ColorChoice(hex: Long, selected: Boolean, select: () -> Unit) {
  val ink = Color(hex)
  val label = if (ink.alpha == 0f) "透明" else einkColorDisplayName(hex) + " " + "#%06X".format(hex and 0xffffff)
  Box(Modifier.size(48.dp).semantics { contentDescription = label }
    .selectable(selected, role = Role.RadioButton, onClick = select)
    .padding(7.dp).background(ink, CircleShape)
    .border(if (selected) 2.dp else 1.dp, if (selected) MaterialTheme.colorScheme.onSurface
      else MaterialTheme.colorScheme.outlineVariant, CircleShape), contentAlignment = Alignment.Center) {
    if (selected) Icon(Icons.Default.Check, null, tint = if (ink.alpha == 0f) MaterialTheme.colorScheme.onSurface else if (ink.luminance() > .179f) Color.Black else Color.White)
  }
}
