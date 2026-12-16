package com.mynote.app.ui.editor

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.mynote.app.data.*
import com.mynote.app.ui.home.SortHandle

@Composable
internal fun ToolSymbol(icon: ImageVector, label: String) {
  if (label in listOf("ペン","蛍光","消去","なげなわ","図形","テープ"))
    ToolGlyph(label, LocalContentColor.current)
  else Icon(icon, null)
}

@Composable
internal fun ArrangeTools(tools: List<Triple<EditorTool, ImageVector, String>>, favorites: List<String>,
  save: (List<String>) -> Unit, close: () -> Unit) {
  var pinned by remember { mutableStateOf(favorites.distinct()) }
  val ordered = tools.sortedBy { pinned.indexOf(it.first.name).let { i -> if (i < 0) Int.MAX_VALUE else i } }
  AlertDialog(onDismissRequest = close, title = { Text("道具の表示・並べ替え") }, text = {
    Column(Modifier.verticalScroll(rememberScrollState())) {
      Text("右のつまみで順序を変更。外した道具はメニューから使えます。上から Ctrl ＋ 1〜9 に対応します。",
        style = MaterialTheme.typography.bodySmall)
      ordered.forEach { (tool, icon, label) ->
        val i = pinned.indexOf(tool.name)
        val toggle = { pinned = if (i >= 0) pinned - tool.name else pinned + tool.name }
        key(tool) {
          if (i >= 0) SortHandle(i, pinned.size, label, { pinned = reordered(pinned, i, it) }) {
            Checkbox(true, { toggle() })
            ToolSymbol(icon, label)
          } else Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable { toggle() },
            verticalAlignment = Alignment.CenterVertically) {
            Checkbox(false, null, Modifier.size(48.dp))
            ToolSymbol(icon, label)
            Text(label, Modifier.padding(start = 8.dp))
          }
        }
      }
      TextButton({ pinned = AppSettings().favoriteTools }) { Text("初期配置に戻す") }
    }
  }, confirmButton = { TextButton({ save(pinned); close() }) { Text("完了") } },
    dismissButton = { TextButton(close) { Text("キャンセル") } })
}

@Composable
internal fun toolbarColor(skin: ToolbarSkin): Color = with(MaterialTheme.colorScheme) {
  when (skin) {
    ToolbarSkin.GLASS -> surface.copy(alpha = .88f)
    ToolbarSkin.MINIMAL -> surface.copy(alpha = .96f)
    ToolbarSkin.HIGH_CONTRAST -> Color(0xff111827)
    ToolbarSkin.PASTEL -> lerp(surface, Color(0xffed78a1), .14f)
    ToolbarSkin.DEFAULT -> surface
  }
}

@Composable
internal fun ToolbarPreview(settings: AppSettings) {
  Surface(color = toolbarColor(settings.toolbarSkin), shape = MaterialTheme.shapes.medium,
    contentColor = if (settings.toolbarSkin == ToolbarSkin.HIGH_CONTRAST) Color.White else MaterialTheme.colorScheme.onSurface,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
    Column(Modifier.fillMaxWidth().padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
      Text("筆記中の表示", style = MaterialTheme.typography.labelMedium)
      if (settings.hideToolsWhileWriting && (!settings.simpleToolbar || !settings.keepPenBar)) {
        Text("用紙だけを表示")
      } else Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        val labels = listOf("ペン","蛍光","消去") + if (settings.hideToolsWhileWriting) emptyList() else listOf("なげなわ","図形")
        labels.forEach { label ->
          Column(horizontalAlignment = Alignment.CenterHorizontally) {
            ToolGlyph(label, LocalContentColor.current)
            if (settings.showToolLabels) Text(label, style = MaterialTheme.typography.labelSmall)
          }
        }
      }
    }
  }
}
