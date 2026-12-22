package com.mynote.app.ui.editor

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.*
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.mynote.app.data.*
import com.mynote.app.ui.home.SortHandle

@Composable
internal fun PaperSample(template: PaperTemplate, texture: PaperTexture, background: Long) {
  BoxWithConstraints(Modifier.fillMaxWidth().height(128.dp).border(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
    val scale = minOf(maxWidth.value / 420f, maxHeight.value / 260f)
    val density = androidx.compose.ui.platform.LocalDensity.current.density
    PaperBackgroundCanvas(mode = NotebookMode.PAGED, template = template,
      camera = CanvasCamera(scale, (maxWidth.value - scale * 420f) * density / 2f, 0f),
      pageWidthDp = 420f, pageHeightDp = 260f, pageMargin = PageMargin(), pdfBitmap = null,
      smartInversion = false, paperTexture = texture, paperBackgroundColorHex = background)
  }
}

@Composable
internal fun ToolSymbol(icon: ImageVector, label: String) {
  if (label in listOf("ペン","蛍光","消去","なげなわ","図形","テープ"))
    ToolGlyph(label, LocalContentColor.current)
  else Icon(icon, null)
}

internal val toolGroups = linkedMapOf("pens" to "ペン", "eraser" to "消しゴム", "menu" to "道具メニュー", "tools" to "よく使う道具")
internal fun orderedGroups(order: List<String>) = (order.filter { it in toolGroups } + toolGroups.keys).distinct()

@Composable
internal fun ArrangeTools(tools: List<Triple<EditorTool, ImageVector, String>>, favorites: List<String>,
  initialOrder: List<String>, save: (List<String>, List<String>) -> Unit, close: () -> Unit) {
  var groups by remember { mutableStateOf(orderedGroups(initialOrder)) }
  var pinned by remember { mutableStateOf(favorites.distinct()) }
  val ordered = tools.sortedBy { pinned.indexOf(it.first.name).let { i -> if (i < 0) Int.MAX_VALUE else i } }
  AlertDialog(onDismissRequest = close, title = { Text("道具の表示・並べ替え") }, text = {
    Column(Modifier.verticalScroll(rememberScrollState())) {
      Text("バーの配置 · 実寸見本", style = MaterialTheme.typography.titleMedium)
      BoxWithConstraints(Modifier.fillMaxWidth()) {
        EditorToolBar(EditorTool.PEN,true,false,false, simple=true, groupOrder=groups, favorites=pinned,
          pens=penRail(com.mynote.app.data.defaultPenBox(),emptyList()), availableWidth=maxWidth.value.toInt(), onSelectTool={})
      }
      Row(Modifier.horizontalScroll(rememberScrollState())) {
        groups.forEach { id -> Box(Modifier.sizeIn(minWidth=48.dp,minHeight=48.dp),contentAlignment=Alignment.Center) {
          Text(toolGroups.getValue(id),style=MaterialTheme.typography.labelSmall)
        } }
        Box(Modifier.size(48.dp),contentAlignment=Alignment.Center){Text("＋")}
      }
      TextButton({groups=orderedGroups(emptyList()); pinned=AppSettings().favoriteTools}) { Text("初期配置に戻す") }
      Text("右のつまみを上下に動かしてください。", style = MaterialTheme.typography.bodySmall)
      groups.forEachIndexed { index, id ->
        key(id) {
          SortHandle(index, groups.size, toolGroups.getValue(id), { groups = reordered(groups, index, it) }) {
            Text("${index+1}", color = MaterialTheme.colorScheme.primary)
          }
        }
      }
      HorizontalDivider()
      Text("よく使う道具", style = MaterialTheme.typography.titleMedium)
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
      TextButton({ pinned = AppSettings().favoriteTools; groups = orderedGroups(emptyList()) }) { Text("初期配置に戻す") }
    }
  }, confirmButton = { TextButton({ save(pinned, groups); close() }) { Text("完了") } },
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
internal fun ToolbarPreview(state: EditorUiState) {
  val settings = state.settings
  val config = androidx.compose.ui.platform.LocalConfiguration.current
  val simple = settings.simpleToolbar
  val pos = when {
    simple -> ToolbarPosition.BOTTOM
    config.screenWidthDp >= config.screenHeightDp -> settings.landscapeToolbarPosition
    else -> settings.portraitToolbarPosition
  }
  val side = pos == ToolbarPosition.LEFT || pos == ToolbarPosition.RIGHT
  val mini = simple && settings.hideToolsWhileWriting && settings.keepPenBar
  val pens = penRail(state.penBox, state.meta?.favoritePenIds.orEmpty())
  Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
    Text("筆記中の表示 · ${pos.displayName}", style = MaterialTheme.typography.labelMedium)
    if (settings.hideToolsWhileWriting && !mini) {
      Text("用紙だけを表示")
    } else {
      val viewport = if (side) Modifier.heightIn(max = 210.dp).verticalScroll(rememberScrollState())
        else Modifier.horizontalScroll(rememberScrollState())
      Box(viewport.clearAndSetSemantics {}) {
        Box(if (side) Modifier.heightIn(max = config.screenHeightDp.dp) else Modifier.widthIn(max = config.screenWidthDp.dp)) {
          EditorToolBar(activeTool = state.activeTool, hasPdf = state.meta?.hasPdf == true,
            activeLayerLocked = state.activeLayer?.isLocked == true, showLabels = settings.showToolLabels,
            vertical = side, toolbarPosition = pos, toolbarSkin = settings.toolbarSkin, simple = simple,
            editLayerMode = state.editLayerMode, stylusOnlyDrawing = settings.stylusOnlyDrawing,
            fingerMode = settings.effectiveFingerMode, isCanvasLocked = state.isCanvasLocked,
            compact = settings.compactTools, favorites = settings.favoriteTools, groupOrder = settings.toolGroupOrder,
            pens = pens, pickedId = state.currentSlot.id, mono = settings.einkModeEnabled, mini = mini,
            marker = state.currentSlot.toolType == PenToolType.HIGHLIGHTER,
            customEraserDiameter = settings.customEraserDiameter, eraserSize = settings.eraserSize,
            eraserMode = state.eraserMode, availableWidth = config.screenWidthDp, onSelectTool = {})
          Box(Modifier.matchParentSize().pointerInput(Unit) { detectTapGestures {} })
        }
      }
    }
  }
}

internal fun matchesSetting(query: String, section: String, keywords: String): Boolean {
  val words = query.trim().split(Regex("\\s+")).filter { it.isNotBlank() && !section.contains(it, true) }
  val synonyms = when(settingId(keywords)){
    settingId("左利き HUD 白紙 ページ番号 ダーク ズーム") -> " 左手 右手 右利き"
    settingId("横罫 方眼 無地") -> " 罫線 用紙"
    settingId("見開き 綴じ 右開き 中央 表紙 A3") -> " 2ページ 二ページ"
    else -> ""
  }
  return words.isNotEmpty() && words.all { (keywords+synonyms).contains(it, true) }
}

@Composable
internal fun PaperContrastSamples() {
  Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
    listOf("原稿", "E-Ink", "反転").forEachIndexed { i, name ->
      Column(Modifier.weight(1f)) {
        Text(name,style = MaterialTheme.typography.labelMedium)
        Surface(color = if (i == 2) Color(0xff16202a) else Color.White,shape = MaterialTheme.shapes.small,
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)) {
          Column(Modifier.fillMaxWidth().padding(8.dp)) {
            Text("ABC", color = if (i == 2) Color.White else Color.Black)
            Text("x² = 4", color = listOf(Color(0xff2263ab),Color.Black,Color(0xffffcf8c))[i])
          }
        }
      }
    }
  }
}

@Composable
internal fun HandPreview(left: Boolean, bar: Boolean, right: Boolean) {
  Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceVariant) {
    Row(Modifier.fillMaxWidth().padding(12.dp),horizontalArrangement = Arrangement.SpaceBetween) {
      listOf(false,true).forEach { side ->
        Column {
          Text(if (left == side) "ズーム" else "ペン色")
          if (bar && right == side) Text("▣ 片手バー")
          if (left != side) Text("✍ 書く手")
        }
      }
    }
  }
}

@Composable
internal fun MiniPage(repository: NotebookRepository, meta: NotebookMeta, page: PageMeta) {
  val sample by produceState<android.graphics.Bitmap?>(null,page.id,meta.id) {
    value = null
    kotlinx.coroutines.delay(180)
    value = try { PdfHelper.handoutSample(repository,meta,listOf(page),PdfExportOptions()) }
    catch (cancel: kotlinx.coroutines.CancellationException) { throw cancel }
    catch (_: Exception) { null }
    catch (_: OutOfMemoryError) { null }
  }
  sample?.let { Image(it.asImageBitmap(), "保存済みページの見本",Modifier.size(88.dp)) } ?: Text("見本なし")
}
