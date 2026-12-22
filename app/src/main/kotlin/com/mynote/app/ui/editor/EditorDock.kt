package com.mynote.app.ui.editor

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import com.mynote.app.data.SmartAccessBundle

internal fun EditorUiState.dockName(): String? = when {
  showMindMapPanel -> "マインドマップ"
  webSearchInitialQuery != null -> "Web検索"
  showWikipediaSidebar -> "Wikipedia"
  showAiWorkspacePanel -> "AI"
  showAnnotationsSidebar -> "注釈"
  showQuickAccessDrawer -> "クイックアクセス"
  else -> null
}

internal fun dockWidth(width: Float, ratio: Float, expanded: Boolean): Float =
  if (expanded || width < 720f) width else (width * ratio).coerceIn(360f, width - 340f)

private val LocalDockTools = staticCompositionLocalOf<(@Composable () -> Unit)?> { null }

@Composable
internal fun DockTools(close: () -> Unit) {
  val tools = LocalDockTools.current
  if (tools == null) IconButton(onClick = close) { Icon(Icons.Default.Close, "閉じる") }
  else tools()
}

/** Keep the same canvas and WebView instances when moving between split, maximized and minimized. */
@Composable
internal fun EditorWorkspace(
  name: String?, close: () -> Unit, modifier: Modifier = Modifier, left: Boolean = false,
  panel: @Composable () -> Unit,
  content: @Composable () -> Unit,
) {
  val context = LocalContext.current
  val prefs = remember(context) { context.getSharedPreferences("editor_workspace", 0) }
  var ratio by rememberSaveable { mutableFloatStateOf(prefs.getFloat("panel_ratio", 0.44f)) }
  var expanded by rememberSaveable(name) { mutableStateOf(false) }
  var minimized by rememberSaveable(name) { mutableStateOf(false) }
  val focus = LocalFocusManager.current
  val density = LocalDensity.current.density
  BoxWithConstraints(modifier.clipToBounds()) {
    val width = maxWidth.value
    val wide = width >= 720f
    val side = dockWidth(width, ratio, expanded)
    val split = name != null && wide && !expanded && !minimized
    val gutter = if (split) 20.dp else 0.dp
    val reserved = if (split) side.dp + gutter else 0.dp
    val covered = name != null && !split && !minimized
    Box(Modifier.fillMaxSize().padding(start=if(left) reserved else 0.dp,end=if(left) 0.dp else reserved).clipToBounds().testTag("workspace_note")
      .then(if (covered) Modifier.clearAndSetSemantics { } else Modifier)) {
      content()
    }
    if (name != null) {
      fun minimize() {
        focus.clearFocus(force = true)
        minimized = true
      }
      fun resize(next: Float) {
        ratio = dockWidth(width, next / width, false) / width
      }
      fun persist() { prefs.edit().putFloat("panel_ratio", ratio).apply() }
      BackHandler(enabled = !minimized) {
        if (wide && expanded) expanded = false else minimize()
      }
      if (split) {
        Box(Modifier.align(if(left) Alignment.CenterStart else Alignment.CenterEnd).padding(start=if(left) side.dp else 0.dp,end=if(left) 0.dp else side.dp).fillMaxHeight().width(gutter)
          .background(MaterialTheme.colorScheme.surfaceContainer)
          .pointerInput(width) {
            detectTapGestures(onDoubleTap = { resize(width * 0.44f); persist() })
          }
          .draggable(rememberDraggableState { delta -> resize(dockWidth(width, ratio, false) + (if(left) delta else -delta) / density) },
            Orientation.Horizontal, onDragStopped = { persist() })
          .semantics {
            contentDescription = "パネルの幅を調整"
            stateDescription = "${side.toInt()} dp"
            customActions = listOf(
              CustomAccessibilityAction("広げる") { resize(side + 48f); persist(); true },
              CustomAccessibilityAction("狭める") { resize(side - 48f); persist(); true },
              CustomAccessibilityAction("標準の幅") { resize(width * 0.44f); persist(); true },
            )
          }, contentAlignment = Alignment.Center) {
          Box(Modifier.size(4.dp, 64.dp).background(MaterialTheme.colorScheme.outline, RoundedCornerShape(4.dp)))
        }
      }
      var sizing by remember { mutableStateOf(false) }
      if (sizing) AlertDialog(onDismissRequest = { sizing = false }, title = { Text("パネルの幅") },
        text = { Column {
          Text("境界をドラッグして微調整できます")
          listOf("狭く" to .32f, "標準" to .44f, "広く" to .6f).forEach { (label, part) ->
            TextButton({ resize(width * part); persist(); sizing = false }) { Text(label) }
          }
        } }, confirmButton = { TextButton({ sizing = false }) { Text("閉じる") } })
      val controls: @Composable () -> Unit = {
        if (split) TextButton({ sizing = true }) { Text("幅") }
        if (!wide) TextButton({ minimize() }) { Text("ノートへ") } else IconButton(onClick = { minimize() }) { Icon(Icons.Default.Remove, "パネルを最小化") }
        if (wide) IconButton(onClick = { expanded = !expanded }) {
          if (expanded) Icon(Icons.Default.FullscreenExit, "ノートと並べる")
          else Icon(Icons.Default.Fullscreen, "パネルを全画面にする")
        }
        IconButton(onClick = close) { Icon(Icons.Default.Close, "閉じる") }
      }
      // Do not place the minimized subtree. Local drafts, page state and scroll positions survive.
      androidx.compose.ui.layout.Layout(
        modifier = Modifier.align(if(left) Alignment.CenterStart else Alignment.CenterEnd).width(side.dp).fillMaxHeight(),
        content = {
          Surface(Modifier.fillMaxSize().clipToBounds().testTag("workspace_panel")
            .semantics { paneTitle = name }) {
            CompositionLocalProvider(LocalDockTools provides controls) { panel() }
          }
        },
      ) { children, constraints ->
        val child = children.single().measure(constraints)
        layout(child.width, child.height) { if (!minimized) child.place(0, 0) }
      }
      if (minimized) {
        Surface(shape = RoundedCornerShape(20.dp), shadowElevation = 4.dp,
          modifier = Modifier.align(Alignment.TopCenter).padding(top = 74.dp)) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = { minimized = false }) { Text("$name を再開") }
            IconButton(onClick = close) { Icon(Icons.Default.Close, "パネルを閉じる") }
          }
        }
      }
    }
  }
}

private data class AccessRow(val type: String, val label: String, val title: String, val id: String, val page: Int,val stable:String="")

@Composable
internal fun QuickAccessPanel(bundle: SmartAccessBundle?, failed: Boolean, retry: () -> Unit,
  open: (String, Int) -> Unit, close: () -> Unit, allowed:Set<String>?=null) {
  val context=LocalContext.current
  val prefs=remember{context.getSharedPreferences("access_pins",0)}
  var pins by remember{mutableStateOf(prefs.getString("order","").orEmpty().split("|").filter{it.isNotBlank()})}
  fun pinId(item:AccessRow)=java.util.UUID.nameUUIDFromBytes((item.id+"|"+item.type+"|"+item.stable.ifEmpty{item.label+"|"+item.page}).toByteArray()).toString()
  val rows = remember(bundle,allowed) {
    buildList<AccessRow> {
      bundle?.recent?.forEach{add(AccessRow("最近のページ","続きから",it.title,it.id,it.lastViewedPageIndex))}
      bundle?.bookmarks?.forEach { add(AccessRow("しおり", it.bookmark.label, it.notebookTitle, it.notebookId, it.bookmark.pageIndex,it.bookmark.id)) }
      bundle?.todos?.forEach { add(AccessRow("未完了", it.text, it.notebookTitle, it.notebookId, it.pageIndex)) }
      bundle?.photos?.forEach { add(AccessRow("画像", it.fileName, it.notebookTitle, it.notebookId, it.pageIndex,it.fileName)) }
      bundle?.audios?.forEach { add(AccessRow("録音", it.clip.title, it.notebookTitle, it.notebookId, it.clip.pageIndex,it.clip.id)) }
    }.filter{allowed==null || it.id in allowed}
  }
  var search by rememberSaveable { mutableStateOf("") }
  Column(Modifier.fillMaxSize().padding(horizontal = 12.dp)) {
    Row(verticalAlignment = Alignment.CenterVertically) {
      Text("クイックアクセス", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
      DockTools(close)
    }
    if (failed) {
      Text("一覧を読み込めませんでした。")
      TextButton(onClick = retry) { Text("再読み込み") }
    } else if (bundle == null) LinearProgressIndicator(Modifier.fillMaxWidth())
    else if (rows.isEmpty()) Text("しおり、未完了のタスク、画像、録音を追加すると、ここから開けます。")
    else {
      OutlinedTextField(search, { search = it }, label = { Text("ノート名・内容・種類で検索") },
        singleLine = true, modifier = Modifier.fillMaxWidth())
      var type by rememberSaveable { mutableStateOf("") }
      Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        val counts=remember(rows){rows.groupingBy{it.type}.eachCount()}
        (listOf("") + counts.keys).forEach { value ->
          androidx.compose.material3.FilterChip(type == value, { type = value }, label = { Text(value.ifEmpty { "すべて" }+" "+(counts[value]?:rows.size)) })
        }
      }
      val filtered = remember(rows, search, type,pins,allowed) { rows.filter { (allowed==null||it.id in allowed) && (type.isEmpty() || type == it.type) &&
        "${it.type} ${it.title} ${it.label}".contains(search.trim(), true) }.let{list->if(pins.isEmpty())list else {val rank=pins.withIndex().associate{it.value to it.index}; list.map{(rank[pinId(it)]?:Int.MAX_VALUE) to it}.sortedBy{it.first}.map{it.second}}} }
      if (type.isNotBlank() || search.isNotBlank()) {
        TextButton({ type = ""; search = "" }) { Text("${type.ifEmpty { "すべて" }}　${filtered.size}件　条件を解除") }
      }
      if (filtered.isEmpty()) TextButton(onClick = { search = ""; type = "" }) { Text("一致する項目がありません。すべて表示") }
      key(search,type) {
        var limit by rememberSaveable{mutableIntStateOf(50)}
        Text("${minOf(limit,filtered.size)} / ${filtered.size} 件　施錠中のノートは除外",style=MaterialTheme.typography.labelSmall)
        LazyColumn(Modifier.weight(1f)) {
          items(filtered.take(limit)) { row ->
            Surface(onClick = { close(); open(row.id, row.page) }) {
              ListItem(headlineContent = { Text(row.label.ifBlank { row.type }) },
                supportingContent = {
                  Text("${row.type} · ${row.title} · ${row.page + 1}ページ "+
                    bundle?.updated?.get(row.id)?.let{java.text.DateFormat.getDateTimeInstance().format(java.util.Date(it))}.orEmpty()) },
                trailingContent={
                  val id=pinId(row)
                  TextButton({
                    pins=if(id in pins)pins-id else pins+id
                    prefs.edit().putString("order",pins.joinToString("|")).apply()
                  }){Text(if(id in pins)"固定解除" else "固定")}
                })
            }
          }
          if(limit<filtered.size)item{TextButton({limit+=50}){Text("続きを表示（残り${filtered.size-limit}件）")}}
        }
      }
    }
  }
}
