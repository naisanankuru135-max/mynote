package com.mynote.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.mynote.app.data.notebookSearchTerms
import com.mynote.app.data.notebookSearchKey

internal data class PanelAction(
  val group: String,
  val label: String,
  val icon: ImageVector? = null,
  val keywords: String = "",
  val featured: Boolean = false,
  val detail: String? = null,
  val run: () -> Unit,
)

internal fun filterActions(actions: List<PanelAction>, query: String): List<PanelAction> {
  val terms = notebookSearchTerms(query)
  return actions.filter { action ->
    val key = notebookSearchKey(listOf(action.label, action.group, action.keywords, creationCues[action.label].orEmpty()).joinToString(" "))
    terms.all { it in key }
  }
}

@Composable
internal fun ActionPanel(title: String, hint: String, actions: List<PanelAction>, onDismiss: () -> Unit) {
  var query by rememberSaveable { mutableStateOf("") }
  var category by rememberSaveable { mutableStateOf<String?>(null) }
  val groups = actions.groupBy { it.group }
  val active = category?.takeIf { it in groups }
  val searching = query.isNotBlank()
  val matches = if (searching) filterActions(actions, query) else emptyList()
  Column(Modifier.fillMaxWidth().imePadding().padding(horizontal = 16.dp)) {
    Row(verticalAlignment = Alignment.CenterVertically) {
      if (active != null || searching) {
        IconButton(onClick = { query = ""; category = null }) {
          Icon(Icons.AutoMirrored.Filled.ArrowBack, "分類に戻る")
        }
      }
      Text(if (searching) "検索結果  ${matches.size}件" else active ?: title,
        modifier = Modifier.weight(1f), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
      IconButton(onClick = onDismiss) { Icon(Icons.Default.Close, "閉じる") }
    }
    OutlinedTextField(
      value = query, onValueChange = { query = it },
      leadingIcon = { Icon(Icons.Default.Search, null) },
      trailingIcon = if (query.isNotEmpty()) {
        { IconButton(onClick = { query = "" }) { Icon(Icons.Default.Close, "検索をクリア") } }
      } else null,
      placeholder = { Text(hint, maxLines = 1) },
      shape = RoundedCornerShape(18.dp), singleLine = true, modifier = Modifier.fillMaxWidth(),
    )
    key(active, query) {
      BoxWithConstraints(Modifier.weight(1f, fill = false).fillMaxWidth()) {
        val columns = when {
          maxWidth >= 520.dp && androidx.compose.ui.platform.LocalDensity.current.fontScale < 1.4f -> 3
          maxWidth >= 275.dp && androidx.compose.ui.platform.LocalDensity.current.fontScale < 1.5f -> 2
          else -> 1
        }
        Column(Modifier.verticalScroll(rememberScrollState()).padding(vertical = 12.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp)) {
          if (searching && matches.isEmpty()) {
            Text("該当する機能がありません。短い言葉で検索できます。")
            TextButton(onClick = { query = ""; category = null }) { Text("すべての分類を見る") }
          }
          val root = !searching && active == null
          val visible = when {
            searching -> matches
            active != null -> groups.getValue(active)
            else -> actions.filter { it.featured }
          }
          visible.chunked(columns).forEach { row ->
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              row.forEach { action ->
                Surface(onClick = action.run, modifier = Modifier.weight(1f).fillMaxHeight(),
                  color = if (root) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                  shape = RoundedCornerShape(14.dp)) {
                  Row(Modifier.heightIn(min = 56.dp).padding(12.dp), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    action.icon?.let { Icon(it, null, Modifier.size(20.dp)) }
                    Column {
                      Text(action.label, style = MaterialTheme.typography.labelLarge)
                      (action.detail ?: creationCues[action.label])?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                    }
                  }
                }
              }
              repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
            }
          }
          if (root) {
            HorizontalDivider(Modifier.padding(vertical = 4.dp))
            groups.forEach { (name, items) ->
              Surface(onClick = { category = name }, shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                  verticalAlignment = Alignment.CenterVertically) {
                  Column(Modifier.weight(1f)) {
                    Text(name, style = MaterialTheme.typography.titleSmall)
                    Text(items.take(3).joinToString("  ·  ") { it.label }, maxLines = 1,
                      overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                      style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                  }
                  Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null)
                }
              }
            }
          }
        }
      }
    }
  }
}

/** Keep the controls anchored while the keyboard opens and the number of results changes. */
@Composable
internal fun ActionDialog(onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
  androidx.compose.ui.window.Dialog(
    onDismissRequest = onDismiss,
    properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false),
  ) {
    Surface(
      modifier = Modifier.padding(horizontal = 8.dp, vertical = 12.dp)
        .widthIn(max = 640.dp).fillMaxWidth().fillMaxHeight(0.92f),
      shape = RoundedCornerShape(24.dp), tonalElevation = 3.dp,
    ) {
      Column(Modifier.padding(vertical = 8.dp), content = content)
    }
  }
}