package com.mynote.app.ui.editor
import androidx.compose.ui.graphics.asImageBitmap

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.automirrored.filled.StickyNote2
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Colorize
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.RestoreFromTrash
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.mynote.app.data.AmbientSoundMode
import com.mynote.app.data.AssetGalleryCatalog
import com.mynote.app.data.AudioClipMeta
import com.mynote.app.data.AudioPlaybackState
import com.mynote.app.data.CsvTableStamp
import com.mynote.app.data.EraserFilter
import com.mynote.app.data.ExcerptBookmark
import com.mynote.app.data.LassoFilter
import com.mynote.app.data.LayerMeta
import com.mynote.app.data.PageMargin
import com.mynote.app.data.PageMeta
import com.mynote.app.data.TapeItem
import com.mynote.app.data.PdfExportOptions
import com.mynote.app.data.PenSlot
import com.mynote.app.data.PenToolType
import com.mynote.app.data.ShapeGuideMode
import com.mynote.app.data.ShapeType
import com.mynote.app.data.StickyNoteItem
import com.mynote.app.data.TextBoxItem
import kotlin.math.roundToInt

private val PEN_COLOR_PALETTE = listOf(
  0xFF1A1C1E, 0xFF546E7A, 0xFF1565C0, 0xFF0288D1,
  0xFF2E7D32, 0xFFC62828, 0xFFEF6C00, 0xFF6A1B9A,
  0xFFFFEB3B, 0xFFFF80AB, 0xFF40C4FF, 0xFF69F0AE,
  0xFFFFAB40, 0xFFFFFFFF,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PenCustomizerSheet(
  slot: PenSlot,
  onDismiss: () -> Unit,
  onUpdate: (PenToolType?, Long?, Float?, Float?, Float?) -> Unit,
  recentColors: List<Long> = emptyList(),
  onRemoveRecentColor: (Long) -> Unit = {},
  onStartEyedropper: () -> Unit = {},
  eraserFilter: EraserFilter = EraserFilter.ALL,
  onSetEraserFilter: (EraserFilter) -> Unit = {},
  lassoFilter: LassoFilter = LassoFilter.ALL,
  onSetLassoFilter: (LassoFilter) -> Unit = {},
  eraserPressureSensitive: Boolean = false,
  onToggleEraserPressureSensitive: () -> Unit = {},
  penSoundEnabled: Boolean = false,
  onTogglePenSound: () -> Unit = {},
  penHapticEnabled: Boolean = false,
  onTogglePenHaptic: () -> Unit = {},
  autoLayerByBrushEnabled: Boolean = false,
  onToggleAutoLayerByBrush: () -> Unit = {},
  highlighterAutoHorizontalSnap: Boolean = false,
  onToggleHighlighterAutoHorizontalSnap: () -> Unit = {},
  snapMode: Int = 0, onSnap: ((Int) -> Unit)? = null,
  zeroSwitchPenGesturesEnabled: Boolean = false,
  onToggleZeroSwitchPenGestures: () -> Unit = {},
  magneticSnapEnabled: Boolean = false,
  onToggleMagneticSnap: () -> Unit = {},
  activeShapeGuide: ShapeGuideMode? = null,
  onSelectShapeGuide: (ShapeGuideMode?) -> Unit = {},
  onImportCustomFont: (() -> Unit)? = null,
) {
  var hexText by remember(slot.id, slot.colorHex) {
    mutableStateOf(String.format("#%06X", (slot.colorHex and 0xFFFFFF)))
  }
  var widthText by remember(slot.id, slot.sizeDp) {
    mutableStateOf("%.2f".format(slot.sizeDp))
  }

  ModalBottomSheet(onDismissRequest = onDismiss) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .verticalScroll(rememberScrollState())
        .padding(horizontal = 20.dp, vertical = 12.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Text("${slot.liveName()}の設定", style = MaterialTheme.typography.titleMedium)
      StrokeSample(slot)
      val initial = remember(slot.id) { com.mynote.app.data.defaultPenBox().find { it.id == slot.id } }
      if (initial != null && initial.copy(pressureGamma = slot.pressureGamma, label = slot.label) != slot) {
        TextButton(onClick = { onUpdate(initial.toolType, initial.colorHex, initial.sizeDp, initial.alpha, initial.stabilization) }) {
          Text("このペンを初期値に戻す")
        }
      }

      Row(
        modifier = Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        PenToolType.entries.forEach { type ->
          FilterChip(
            selected = slot.toolType == type,
            onClick = { onUpdate(type, null, null, null, null) },
            label = { Text(type.displayName) },
          )
        }
      }

      Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          Text(
            text = "太さ (dp)　${"%.2f".format(slot.sizeDp)}",
            style = MaterialTheme.typography.labelLarge,
            modifier = Modifier.weight(1f),
          )
          OutlinedButton(onClick = {
            val next = (slot.sizeDp - 0.05f).coerceIn(0.1f, 32f)
            widthText = "%.2f".format(next)
            onUpdate(null, null, next, null, null)
          }) { Text("-0.05") }
          OutlinedButton(onClick = {
            val next = (slot.sizeDp + 0.05f).coerceIn(0.1f, 32f)
            widthText = "%.2f".format(next)
            onUpdate(null, null, next, null, null)
          }) { Text("+0.05") }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          Slider(
            value = slot.sizeDp,
            onValueChange = {
              widthText = "%.2f".format(it)
              onUpdate(null, null, it, null, null)
            },
            valueRange = 0.1f..32f,
            modifier = Modifier.weight(1f),
          )
          OutlinedTextField(
            value = widthText,
            onValueChange = { raw ->
              widthText = raw.take(6)
              raw.toFloatOrNull()?.let { parsed ->
                onUpdate(null, null, parsed.coerceIn(0.1f, 48f), null, null)
              }
            },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true,
            label = { Text("数値") },
            modifier = Modifier.width(86.dp),
          )
        }
      }

      Column {
        Text(
          text = "不透明度: ${(slot.alpha * 100).roundToInt()}%",
          style = MaterialTheme.typography.labelLarge,
        )
        Slider(
          value = slot.alpha,
          onValueChange = { onUpdate(null, null, null, it, null) },
          valueRange = 0.1f..1f,
        )
      }

      Column {
        Text(
          text = "手ブレ補正　${(slot.stabilization * 100).roundToInt()}%",
          style = MaterialTheme.typography.labelLarge,
        )
        Slider(
          value = slot.stabilization,
          onValueChange = { onUpdate(null, null, null, null, it) },
          valueRange = 0f..1f,
        )
      }

      if (recentColors.isNotEmpty()) {
        Text("最近使った色（×で削除）", style = MaterialTheme.typography.labelLarge)
        Row(
          modifier = Modifier.horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          recentColors.forEach { hex ->
            val selected = (slot.colorHex and 0xFFFFFF) == (hex and 0xFFFFFF)
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
              com.mynote.app.ui.ColorChoice(hex, selected) {
                onUpdate(null, hex, null, null, null)
                hexText = String.format("#%06X", hex and 0xFFFFFF)
              }
              if (recentColors.size > 1) HintButton("最近使った色から削除", { onRemoveRecentColor(hex) }) {
                Icon(Icons.Default.Close, "スウォッチ削除", modifier = Modifier.size(18.dp))
              }
            }
          }
        }
      }

      Text("基本カラー / HEXコード / スポイト", style = MaterialTheme.typography.labelLarge)
      Row(
        modifier = Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        PEN_COLOR_PALETTE.forEach { hex ->
          val selected = (slot.colorHex and 0xFFFFFF) == (hex and 0xFFFFFF)
          com.mynote.app.ui.ColorChoice(hex, selected) {
            onUpdate(null, hex, null, null, null)
            hexText = String.format("#%06X", hex and 0xFFFFFF)
          }
        }
      }

      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        OutlinedTextField(
          value = hexText,
          onValueChange = { input ->
            hexText = input.uppercase().take(7)
            val cleaned = hexText.removePrefix("#")
            if (cleaned.length == 6) {
              cleaned.toLongOrNull(16)?.let { rgb ->
                onUpdate(null, 0xFF000000L or rgb, null, null, null)
              }
            }
          },
          label = { Text("HEX (#RRGGBB)") },
          singleLine = true,
          modifier = Modifier.weight(1f),
        )
        FilledTonalButton(onClick = {
          onDismiss()
          onStartEyedropper()
        }) {
          Icon(Icons.Default.Colorize, contentDescription = null, modifier = Modifier.size(16.dp))
          Spacer(Modifier.width(4.dp))
          Text("スポイト")
        }
        Box(
          modifier = Modifier
            .size(40.dp)
            .clip(CircleShape)
            .background(Color(slot.colorHex))
            .border(1.dp, Color.Gray, CircleShape),
        )
      }

      HorizontalDivider()
      Text("消しゴム・なげなわフィルタ ＆ フィードバック設定", style = MaterialTheme.typography.labelLarge)
      Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
        EraserFilter.entries.forEach { f ->
          FilterChip(selected = eraserFilter == f, onClick = { onSetEraserFilter(f) }, label = { Text("消: ${f.displayName}", style = MaterialTheme.typography.labelSmall) })
        }
      }
      Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
        LassoFilter.entries.forEach { f ->
          FilterChip(selected = lassoFilter == f, onClick = { onSetLassoFilter(f) }, label = { Text("選択: ${f.displayName}", style = MaterialTheme.typography.labelSmall) })
        }
      }
      Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Text("筆圧連動消しゴム半径", modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
        Switch(checked = eraserPressureSensitive, onCheckedChange = { onToggleEraserPressureSensitive() })
      }
      Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Text("筆記音フィードバック（紙摩擦音）", modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
        Switch(checked = penSoundEnabled, onCheckedChange = { onTogglePenSound() })
      }
      Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Text("ペンや道具を選ぶと振動", modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
        Switch(checked = penHapticEnabled, onCheckedChange = { onTogglePenHaptic() })
      }
      Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Text("蛍光ペン自動レイヤー振り分け", modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
        Switch(checked = autoLayerByBrushEnabled, onCheckedChange = { onToggleAutoLayerByBrush() })
      }
      if (onSnap != null) MarkerSnap(snapMode, onSnap) else Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Text("蛍光ペン自動水平スナップ補正", modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
        Switch(checked = highlighterAutoHorizontalSnap, onCheckedChange = { onToggleHighlighterAutoHorizontalSnap() })
      }
      Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Text("ゼロ切替ペンジェスチャー（分割/結合/囲み/L字）", modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
        Switch(checked = zeroSwitchPenGesturesEnabled, onCheckedChange = { onToggleZeroSwitchPenGestures() })
      }
      Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Text("端点・中点・交点 磁気スナップ作図", modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
        Switch(checked = magneticSnapEnabled, onCheckedChange = { onToggleMagneticSnap() })
      }
      Text("精密作図シェイプガイド (5種)", style = MaterialTheme.typography.labelLarge)
      Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
        FilterChip(selected = activeShapeGuide == null, onClick = { onSelectShapeGuide(null) }, label = { Text("なし", style = MaterialTheme.typography.labelSmall) })
        ShapeGuideMode.entries.forEach { g ->
          FilterChip(selected = activeShapeGuide == g, onClick = { onSelectShapeGuide(g) }, label = { Text(g.displayName, style = MaterialTheme.typography.labelSmall) })
        }
      }
      if (onImportCustomFont != null) {
        OutlinedButton(onClick = { onDismiss(); onImportCustomFont() }, modifier = Modifier.fillMaxWidth()) {
          Text("カスタムフォント (.ttf / .otf) を追加導入")
        }
      }

      Spacer(Modifier.height(16.dp))
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LayerManagerSheet(
  previews:Map<String,List<com.mynote.app.data.TimedStroke>> = emptyMap(),
  layers: List<LayerMeta>,
  activeLayerId: String,
  canRestoreLayer: Boolean,
  onDismiss: () -> Unit,
  onSelectLayer: (String) -> Unit,
  onAddLayer: () -> Unit,
  onToggleVisibility: (String) -> Unit,
  onToggleLock: (String) -> Unit,
  onOpacityChange: (String, Float) -> Unit,
  onDeleteLayer: (String) -> Unit,
  onRestoreLayer: () -> Unit,
) {
  ModalBottomSheet(onDismissRequest = onDismiss) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 20.dp, vertical = 8.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      var batch by remember{mutableStateOf(setOf<String>())}
      if(batch.isNotEmpty()) Row(Modifier.horizontalScroll(rememberScrollState())){
        for(label in listOf("保護","解除","非表示","表示"))TextButton({
          for(l in layers.filter{it.id in batch}) when(label){
            "保護","解除"->if(l.isLocked!=(label=="保護"))onToggleLock(l.id)
            else->if(l.isVisible!=(label=="表示"))onToggleVisibility(l.id)
          }
          batch=emptySet()
        }){Text(label)}
      }
      Column(Modifier.fillMaxWidth()) {
        Text(
          text = "レイヤー (${layers.size} / ${PageMeta.MAX_LAYERS})",
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.Bold,
        )
        Row {
          if (canRestoreLayer) {
            TextButton(onClick = onRestoreLayer) {
              Icon(Icons.Default.RestoreFromTrash, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(Modifier.width(4.dp))
              Text("復元")
            }
          }
          TextButton(
            onClick = onAddLayer,
            enabled = layers.size < PageMeta.MAX_LAYERS,
          ) {
            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(4.dp))
            Text("レイヤー追加")
          }
        }
      }

      LazyColumn(
        modifier = Modifier
          .fillMaxWidth()
          .height(320.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        val reversed = layers.reversed()
        itemsIndexed(reversed, key = { _, item -> item.id }) { _, layer ->
          val isSelected = layer.id == activeLayerId
          Surface(
            onClick = { onSelectLayer(layer.id) },
            shape = RoundedCornerShape(14.dp),
            color = if (isSelected) {
              MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
            } else {
              MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
            },
            border = if (isSelected) BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary) else null,
          ) {
            Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                androidx.compose.material3.Checkbox(layer.id in batch,{batch=if(it)batch+layer.id else batch-layer.id})
                val lines=previews[layer.id].orEmpty()
                val tint=MaterialTheme.colorScheme.primary
                androidx.compose.foundation.Canvas(Modifier.size(38.dp)){
                  for(line in lines.takeLast(64)){
                    val inputs=line.stroke.inputs
                    if(inputs.size>1) {
                      val a=androidx.ink.strokes.StrokeInput();val b=androidx.ink.strokes.StrokeInput()
                      inputs.populate(0,a);inputs.populate(inputs.size-1,b)
                      drawLine(tint,androidx.compose.ui.geometry.Offset(a.x*size.width/800f,a.y*size.height/1100f),
                        androidx.compose.ui.geometry.Offset(b.x*size.width/800f,b.y*size.height/1100f),1.5f)
                    }
                  }
                }
                Text(
                  text = layer.name,
                  style = MaterialTheme.typography.bodyMedium,
                  fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                  modifier = Modifier.weight(1f),
                )
                IconButton(onClick = { onToggleVisibility(layer.id) }) {
                  Icon(
                    imageVector = if (layer.isVisible) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                    contentDescription = layer.name + if (layer.isVisible) "を隠す" else "を表示",
                  )
                }
                IconButton(onClick = { onToggleLock(layer.id) }) {
                  Icon(
                    imageVector = if (layer.isLocked) Icons.Default.Lock else Icons.Default.LockOpen,
                    contentDescription = layer.name + if (layer.isLocked) "のロックを解除" else "をロック",
                  )
                }
                DeleteItem("レイヤー", layer.id, layer.name, layers.size > 1) { onDeleteLayer(layer.id) }
              }
              Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                  text = "不透明度 ${(layer.opacity * 100).roundToInt()}%",
                  style = MaterialTheme.typography.labelSmall,
                  modifier = Modifier.width(88.dp),
                )
                Slider(
                  value = layer.opacity,
                  onValueChange = { onOpacityChange(layer.id, it) },
                  valueRange = 0.05f..1f,
                  modifier = Modifier.weight(1f),
                )
              }
            }
          }
        }
      }

      Spacer(Modifier.height(12.dp))
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun InsertAndPageToolsSheet(
  selectedShapeType: ShapeType,
  currentMargin: PageMargin,
  bookmarks: List<ExcerptBookmark>,
  onDismiss: () -> Unit,
  onSelectShapeType: (ShapeType) -> Unit,
  onAddTextBox: () -> Unit,
  onAddStickyNote: () -> Unit,
  onAddTable: (rows: Int, cols: Int) -> Unit,
  onAddBookmark: (label: String) -> Unit,
  onJumpToBookmark: (ExcerptBookmark) -> Unit,
  onDeleteBookmark: (String) -> Unit,
  onUpdateMargin: (PageMargin) -> Unit,
  customCsvStamps: List<CsvTableStamp> = emptyList(),
  onInsertCsvTable: (CsvTableStamp) -> Unit = {},
  onInsertBackgroundSvg: (String, Float, Float) -> Unit = { _, _, _ -> },
  onInsertExternalPdf: () -> Unit = {},
  onInsertExternalImage: () -> Unit = {},
  pdfOpacity: Float = 1f,
  hideAllAnnotations: Boolean = false,
  showTranslationOverlay: Boolean = true,
  onSetPdfOpacity: (Float) -> Unit = {},
  onAutoTrimPdf: (Boolean) -> Unit = {},
  onExpandSideMargin: () -> Unit = {},
  onToggleHideAllAnnotations: () -> Unit = {},
  onImportPdfAnnotations: () -> Unit = {},
  onMergePdf: () -> Unit = {},
  onTranslatePdfPage: (Boolean) -> Unit = {},
  onToggleTranslationOverlay: () -> Unit = {},
  onTogglePageOrientation: () -> Unit = {},
  pageActions: Map<String, () -> Unit> = emptyMap(),
  onInsertMultipleBlankPages: (Int) -> Unit = {},
  onCopyPageToNotebook: () -> Unit = {},
  onOpenImmersiveReader: () -> Unit = {},
  onLaunchInteractiveQuiz: () -> Unit = {},
  onOpenFreeMediaSheet: () -> Unit = {},
  suggestedTab: Int = 0,
) {
  var tableRows by remember { mutableIntStateOf(3) }
  var tableCols by remember { mutableIntStateOf(3) }
  var bookmarkLabel by remember { mutableStateOf("") }
  var left by remember(currentMargin) { mutableFloatStateOf(currentMargin.leftDp) }
  var top by remember(currentMargin) { mutableFloatStateOf(currentMargin.topDp) }
  var right by remember(currentMargin) { mutableFloatStateOf(currentMargin.rightDp) }
  var bottom by remember(currentMargin) { mutableFloatStateOf(currentMargin.bottomDp) }

  ModalBottomSheet(onDismissRequest = onDismiss) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .verticalScroll(rememberScrollState())
        .padding(horizontal = 20.dp, vertical = 8.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      val recent = androidx.compose.ui.platform.LocalContext.current.getSharedPreferences("insert_actions", 0)
      val actions = linkedMapOf("テキスト" to onAddTextBox, "付箋" to onAddStickyNote,
        "PDF" to onInsertExternalPdf, "画像ページ" to onInsertExternalImage)
      val last = recent.getString("last", "").orEmpty()
      fun insert(label: String) {
        recent.edit().putString("last", label).apply()
        actions[label]?.invoke()
      }
      Text("挿入・ページの編集", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
      if (pageActions.isNotEmpty()) {
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          pageActions.entries.first().let { (name, action) -> Button({onDismiss(); action()}) { Text(name) } }
        var morePages by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
        OutlinedButton(onClick = { morePages = true }) { Text("枚数を指定して追加",style = MaterialTheme.typography.labelSmall) }
        if (morePages) {
          var count by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("5") }
          AlertDialog({ morePages = false }, title = { Text("次にページを追加") },
            text = { Column { com.mynote.app.ui.PageCountInput(count,{count=it},"追加する枚数") } },
            confirmButton = { TextButton({ count.toIntOrNull()?.let { morePages = false; onDismiss(); onInsertMultipleBlankPages(it) } },
              enabled = (count.toIntOrNull() ?: 0) in 1..500) { Text("追加") } },
            dismissButton = { TextButton({ morePages = false }) { Text("キャンセル") } })
        }
          pageActions.entries.drop(1).forEach { (name, action) -> OutlinedButton({onDismiss(); action()}) {Text(name)} }
        }
      }
      if (last in actions) TextButton({ onDismiss(); insert(last) }) { Text("前回の挿入　$last") }
      var tab by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(suggestedTab) }
      Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        listOf("文字・資料", "表・スタンプ", "余白", "PDF・学習", "しおり").forEachIndexed { i, name ->
          FilterChip(tab == i, { tab = i }, label = { Text(name) })
        }
      }
      if (tab == 0) {
      Text("文字と資料を追加", style = MaterialTheme.typography.labelLarge)

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        FilledTonalButton(
          onClick = {
            onDismiss()
            insert("テキスト")
          },
          modifier = Modifier.weight(1f),
        ) {
          Icon(Icons.Default.TextFields, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(Modifier.width(4.dp))
          Text("テキスト")
        }
        FilledTonalButton(
          onClick = {
            onDismiss()
            insert("付箋")
          },
          modifier = Modifier.weight(1f),
        ) {
          Icon(Icons.AutoMirrored.Filled.StickyNote2, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(Modifier.width(4.dp))
          Text("付箋")
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        OutlinedButton(
          onClick = {
            onDismiss()
            insert("PDF")
          },
          modifier = Modifier.weight(1f),
        ) {
          Icon(Icons.Default.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp))
          Spacer(Modifier.width(4.dp))
          Text("別PDF差し込み", style = MaterialTheme.typography.labelSmall)
        }
        OutlinedButton(
          onClick = {
            onDismiss()
            insert("画像ページ")
          },
          modifier = Modifier.weight(1f),
        ) {
          Icon(Icons.Default.Image, contentDescription = null, modifier = Modifier.size(16.dp))
          Spacer(Modifier.width(4.dp))
          Text("画像ページ挿入", style = MaterialTheme.typography.labelSmall)
        }
      }

      } else if (tab == 1) {
      // Direct-input Table builder (1..15 rows x 1..12 cols)
      Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          Icon(Icons.Default.TableChart, contentDescription = null)
          Text("表 (${tableRows}行 × ${tableCols}列)", style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
          Button(onClick = {
            onDismiss()
            onAddTable(tableRows, tableCols)
          }) { Text("挿入") }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          Text("行:", style = MaterialTheme.typography.labelMedium)
          OutlinedButton(onClick = { if (tableRows > 1) tableRows-- }) { Text("-") }
          OutlinedButton(onClick = { if (tableRows < 15) tableRows++ }) { Text("+") }
          Spacer(Modifier.width(8.dp))
          Text("列:", style = MaterialTheme.typography.labelMedium)
          OutlinedButton(onClick = { if (tableCols > 1) tableCols-- }) { Text("-") }
          OutlinedButton(onClick = { if (tableCols < 12) tableCols++ }) { Text("+") }
        }
      }

      Text("CSV表スタンプ（時間割・単語表・比較表）", style = MaterialTheme.typography.labelLarge)
      FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        (AssetGalleryCatalog.BUILTIN_CSV_TABLE_STAMPS + customCsvStamps).forEach { stamp ->
          FilledTonalButton(
            onClick = {
              onDismiss()
              onInsertCsvTable(stamp)
            },
          ) {
            Text("${stamp.name} (${stamp.rows}×${stamp.cols})")
          }
        }
      }

      Text("背景デコ・学習枠スタンプを背景レイヤーへ配置", style = MaterialTheme.typography.labelLarge)
      FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        AssetGalleryCatalog.LEARNING_STICKER_PRESETS.forEach { preset ->
          OutlinedButton(
            onClick = {
              onDismiss()
              onInsertBackgroundSvg(preset.svgContent, preset.widthDp, preset.heightDp)
            },
          ) {
            Text(preset.name)
          }
        }
      }

      // Shape picker
      Text("図形ツール種別", style = MaterialTheme.typography.labelLarge)
      FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        ShapeType.entries.filter { it != ShapeType.POLYGON }.forEach { type ->
          FilterChip(
            selected = selectedShapeType == type,
            onClick = {
              onSelectShapeType(type)
              onDismiss()
            },
            label = { Text(type.displayName) },
          )
        }
      }

      HorizontalDivider()

      } else if (tab == 2) {
      // Margin Expansion & Trimming
      Text("このページの余白調整（プラスで拡張／マイナスでトリミング）", style = MaterialTheme.typography.labelLarge)
      MarginSliderRow("左", left) { left = it }
      MarginSliderRow("上", top) { top = it }
      MarginSliderRow("右", right) { right = it }
      MarginSliderRow("下", bottom) { bottom = it }
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(onClick = {
          left = 0f; top = 0f; right = 0f; bottom = 0f
          onUpdateMargin(PageMargin())
        }) { Text("リセット") }
        Button(onClick = {
          onUpdateMargin(PageMargin(left, top, right, bottom))
        }) { Text("余白を適用") }
      }

      FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilledTonalButton(onClick = { onAutoTrimPdf(false) }) { Text("1ページ自動トリム", style = MaterialTheme.typography.labelSmall) }
        FilledTonalButton(onClick = { onAutoTrimPdf(true) }) { Text("全ページ一括トリム", style = MaterialTheme.typography.labelSmall) }
        FilledTonalButton(onClick = onExpandSideMargin) { Text("右メモ余白+220dp", style = MaterialTheme.typography.labelSmall) }
      }
      Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Text("PDF透明度: ${(pdfOpacity * 100).roundToInt()}%", modifier = Modifier.width(120.dp), style = MaterialTheme.typography.labelMedium)
        Slider(value = pdfOpacity, onValueChange = onSetPdfOpacity, valueRange = 0.1f..1f, modifier = Modifier.weight(1f))
      }

      HorizontalDivider()
      } else if (tab == 3) {
      Text("PDF・ページ管理", style = MaterialTheme.typography.labelLarge)
      FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        FilledTonalButton(onClick = { onDismiss(); onOpenFreeMediaSheet() }) { Text("フリー画像/GIF検索", style = MaterialTheme.typography.labelSmall) }
        FilledTonalButton(onClick = { onDismiss(); onOpenImmersiveReader() }) { Text("TTS読み上げ", style = MaterialTheme.typography.labelSmall) }
        FilledTonalButton(onClick = { onDismiss(); onLaunchInteractiveQuiz() }) { Text("4択クイズ作成", style = MaterialTheme.typography.labelSmall) }
        FilledTonalButton(onClick = onToggleHideAllAnnotations) { Text(if (hideAllAnnotations) "注釈を表示" else "注釈を一時非表示", style = MaterialTheme.typography.labelSmall) }
      }
      FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        OutlinedButton(onClick = { onTranslatePdfPage(false) }) { Text("現在ページ対訳", style = MaterialTheme.typography.labelSmall) }
        OutlinedButton(onClick = { onTranslatePdfPage(true) }) { Text("全PDF一括翻訳", style = MaterialTheme.typography.labelSmall) }
        OutlinedButton(onClick = onToggleTranslationOverlay) { Text(if (showTranslationOverlay) "原文表示へ" else "訳文表示へ", style = MaterialTheme.typography.labelSmall) }
      }
      FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        OutlinedButton(onClick = onImportPdfAnnotations) { Text("他PDF注釈取込", style = MaterialTheme.typography.labelSmall) }
        OutlinedButton(onClick = onMergePdf) { Text("PDF結合", style = MaterialTheme.typography.labelSmall) }
        OutlinedButton(onClick = onTogglePageOrientation) { Text("縦横切替", style = MaterialTheme.typography.labelSmall) }
        OutlinedButton(onClick = onCopyPageToNotebook) { Text("他ノートへコピー", style = MaterialTheme.typography.labelSmall) }
      }

      HorizontalDivider()

      // Linked Excerpt Bookmarks
      } else {
      Text("抜粋・ページジャンプ（戻るボタン対応）", style = MaterialTheme.typography.labelLarge)
      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
          value = bookmarkLabel,
          onValueChange = { bookmarkLabel = it },
          placeholder = { Text("抜粋ラベル（例：定理3）") },
          singleLine = true,
          modifier = Modifier.weight(1f),
        )
        FilledTonalButton(onClick = {
          onAddBookmark(bookmarkLabel)
          bookmarkLabel = ""
        }) {
          Icon(Icons.Default.BookmarkAdd, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(Modifier.width(4.dp))
          Text("登録")
        }
      }
      bookmarks.forEach { bm ->
        Surface(
          onClick = {
            onJumpToBookmark(bm)
            onDismiss()
          },
          shape = RoundedCornerShape(10.dp),
          color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
        ) {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            val tag = when {
              bm.webUrl != null -> "[Web]"
              bm.targetNotebookId != null -> "[他ノート]"
              bm.isOutlineHeading -> "[目次]"
              else -> "[P.${bm.pageIndex + 1}]"
            }
            Text("${bm.label} $tag", modifier = Modifier.weight(1f))
            DeleteItem("しおり", bm.id, bm.label) { onDeleteBookmark(bm.id) }
          }
        }
      }
      }

      Spacer(Modifier.height(16.dp))
    }
  }
}

@Composable
private fun MarginSliderRow(label: String, value: Float, onValueChange: (Float) -> Unit) {
  Row(verticalAlignment = Alignment.CenterVertically) {
    Text("$label: ${value.roundToInt()}dp", style = MaterialTheme.typography.labelMedium, modifier = Modifier.width(74.dp))
    Slider(value = value, onValueChange = onValueChange, valueRange = -100f..300f, modifier = Modifier.weight(1f))
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AudioAndAiSheet(
  summarizing:Boolean=false,
  importSound: (() -> Unit)? = null,
  audioState: AudioPlaybackState,
  clips: List<AudioClipMeta>,
  hasApiKey: Boolean,
  aiBusy: Boolean,
  aiResponseText: String?,
  onDismiss: () -> Unit,
  onToggleRecord: () -> Unit,
  onPlayClip: (AudioClipMeta) -> Unit,
  onTogglePause: () -> Unit,
  onSeek: (Long) -> Unit,
  onStopPlayback: () -> Unit,
  onDeleteClip: (String) -> Unit,
  onTranscribeClip: (AudioClipMeta) -> Unit,
  onRunAiPagePrompt: (String) -> Unit,
  onInsertAiTextToPage: (String) -> Unit,
  onSetPlaybackSpeed: (Float) -> Unit = {},
  onSkipSeconds: (Int) -> Unit = {},
  onToggleSilenceSkip: () -> Unit = {},
  onToggleNoiseSuppression: () -> Unit = {},
  onAddAudioBookmark: () -> Unit = {},
  onExportAllAudioZip: () -> Unit = {},
  kanariaModelState: com.mynote.app.data.KanariaModelState = com.mynote.app.data.KanariaModelState(isInstalled = true),
  isTranscribingAudio: Boolean = false,
  transcribingClipId: String? = null,
  transcribeProgress: Float = 0f,
  onDownloadKanaria: () -> Unit = {},
  onCancelKanaria: () -> Unit = {},
  onSummarizeClipTranscript: (AudioClipMeta) -> Unit = {},
  onGenerateQuizFromClip: (AudioClipMeta) -> Unit = {},
) {
  var customPrompt by remember { mutableStateOf("") }

  ModalBottomSheet(onDismissRequest = onDismiss) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .verticalScroll(rememberScrollState())
        .padding(horizontal = 20.dp, vertical = 8.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      if (clips.isEmpty() && !audioState.isRecording) {
        Text("まだ録音はありません")
        Row {
          Button(onClick = onToggleRecord) { Text("録音を開始") }
          if (importSound != null) TextButton(onClick = importSound) { Text("音声を取り込む") }
        }
      }
      Text("音声同期録音 ＆ Kanaria オフライン文字起こし", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)

      // Kanaria v1.0 offline ASR status / on-demand downloader
      val totalMb = (kanariaModelState.totalBytes / (1024L * 1024L)).coerceAtLeast(1L)
      val dlMb = (kanariaModelState.downloadedBytes / (1024L * 1024L))
      Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (kanariaModelState.isInstalled) {
          MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.42f)
        } else {
          MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.55f)
        },
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
          if (kanariaModelState.isDownloading) {
            LinearProgressIndicator(
              progress = { kanariaModelState.progressFraction },
              modifier = Modifier.fillMaxWidth(),
            )
            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Text(
                "Kanaria v1.0 取得中: ${kanariaModelState.currentFileName} (${dlMb}/${totalMb} MB)",
                style = MaterialTheme.typography.labelSmall,
              )
              TextButton(onClick = onCancelKanaria) { Text("キャンセル") }
            }
          } else if (kanariaModelState.isInstalled) {
            Text(
              "Kanaria v1.0 オフライン文字起こし準備完了（端末内完結・クラウド音声送信なし）",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onPrimaryContainer,
            )
          } else {
            Text(
              "オフライン日本語文字起こしには Kanaria v1.0 モデル（約${totalMb}MB）のダウンロードが必要です",
              style = MaterialTheme.typography.labelSmall,
            )
            kanariaModelState.errorMessage?.let { err ->
              Text(err, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
            }
            FilledTonalButton(onClick = onDownloadKanaria) {
              Text("Kanaria v1.0 をダウンロード")
            }
          }
        }
      }

      // Audio Recording Bar
      Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (audioState.isRecording) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.secondaryContainer,
      ) {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .padding(12.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(Icons.Default.GraphicEq, contentDescription = null)
            Text(
              text = if (audioState.isRecording) {
                "録音中 ${formatDuration(audioState.recordingElapsedMs)}"
              } else {
                "講義・会議を録音（筆跡と自動同期）"
              },
              style = MaterialTheme.typography.labelLarge,
            )
          }
          Button(onClick = onToggleRecord) {
            Icon(if (audioState.isRecording) Icons.Default.Stop else Icons.Default.Mic, contentDescription = null)
            Spacer(Modifier.width(4.dp))
            Text(if (audioState.isRecording) "停止" else "録音")
          }
        }
      }
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically, modifier = Modifier.horizontalScroll(rememberScrollState())) {
        if (audioState.isRecording) {
          FilledTonalButton(onClick = onAddAudioBookmark) { Text("+ 録音栞", style = MaterialTheme.typography.labelSmall) }
        }
        FilterChip(
          selected = audioState.noiseSuppressionEnabled,
          onClick = onToggleNoiseSuppression,
          label = { Text("ノイズ低減", style = MaterialTheme.typography.labelSmall) },
        )
        FilterChip(
          selected = audioState.silenceSkipEnabled,
          onClick = onToggleSilenceSkip,
          label = { Text("無音スキップ", style = MaterialTheme.typography.labelSmall) },
        )
      if (clips.isNotEmpty()) {
          OutlinedButton(onClick = onExportAllAudioZip) { Text("全録音ZIP出力", style = MaterialTheme.typography.labelSmall) }
        }
      }

      // Active playback sync bar
      if(isTranscribingAudio) Text("端末で音声認識中　${(transcribeProgress*100).toInt()}%")
      else if(aiBusy) ProcessingNotice(summarizing)
      if (audioState.activeClipId != null) {
        clips.firstOrNull { it.id==audioState.activeClipId }?.let { clip ->
          SoundRange(clip,audioState,onSeek)
        }
        Surface(
          shape = RoundedCornerShape(14.dp),
          color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
        ) {
          Column(modifier = Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
              IconButton(onClick = onTogglePause) {
                Icon(if (audioState.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow, contentDescription = null)
              }
              IconButton(onClick = onStopPlayback) {
                Icon(Icons.Default.Stop, contentDescription = null)
              }
              TextButton(onClick = { onSkipSeconds(-10) }) { Text("-10s", style = MaterialTheme.typography.labelSmall) }
              TextButton(onClick = { onSkipSeconds(10) }) { Text("+10s", style = MaterialTheme.typography.labelSmall) }
              Text(
                text = "${formatDuration(audioState.playbackPositionMs)} / ${formatDuration(audioState.playbackDurationMs)}",
                style = MaterialTheme.typography.labelSmall,
              )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
              listOf(0.75f, 1.0f, 1.25f, 1.5f, 2.0f).forEach { spd ->
                FilterChip(
                  selected = kotlin.math.abs(audioState.playbackSpeed - spd) < 0.05f,
                  onClick = { onSetPlaybackSpeed(spd) },
                  label = { Text("${spd}x", style = MaterialTheme.typography.labelSmall) },
                )
              }
            }
            if (audioState.playbackDurationMs > 0) {
              Slider(
                value = audioState.playbackPositionMs.toFloat(),
                onValueChange = { onSeek(it.toLong()) },
                valueRange = 0f..audioState.playbackDurationMs.toFloat(),
              )
            }
          }
        }
      }

      if (clips.isEmpty() && !audioState.isRecording) Text("録音を開始するか、「音声を取り込む」でファイルを追加できます。")
      if (clips.isNotEmpty()) {
        Text("録音一覧 (${clips.size})", style = MaterialTheme.typography.labelLarge)
        clips.forEach { clip ->
          Surface(
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
          ) {
            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
              Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { onPlayClip(clip) }) {
                  Icon(Icons.Default.PlayArrow, contentDescription = "再生")
                }
                Column(modifier = Modifier.weight(1f)) {
                  Text(clip.title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                  Text("P.${clip.pageIndex + 1} · ${java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.SHORT, java.text.DateFormat.SHORT).format(java.util.Date(clip.startedAtMs))} · ${formatDuration(clip.durationMs)}", style = MaterialTheme.typography.labelSmall)
                }
                TextButton(
                  onClick = { onTranscribeClip(clip) },
                  enabled = !isTranscribingAudio && !aiBusy && kanariaModelState.isInstalled,
                ) {
                  Icon(Icons.Default.GraphicEq, contentDescription = null, modifier = Modifier.size(16.dp))
                  Spacer(Modifier.width(4.dp))
                  Text("オフライン文字起こし")
                }
                DeleteItem("録音", clip.id, clip.title) { onDeleteClip(clip.id) }
              }
              if (isTranscribingAudio && transcribingClipId == clip.id) {
                LinearProgressIndicator(
                  progress = { transcribeProgress },
                  modifier = Modifier.fillMaxWidth(),
                )
                Text(
                  text = "VAD分割・Kanaria v1.0 で文字起こし中… ${(transcribeProgress * 100).toInt()}%",
                  style = MaterialTheme.typography.labelSmall,
                )
              }
              if (clip.transcript.isNotBlank()) {
                Surface(
                  shape = RoundedCornerShape(8.dp),
                  color = MaterialTheme.colorScheme.surfaceContainerLowest,
                  modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 120.dp),
                ) {
                  Text(
                    text = clip.transcript,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier
                      .verticalScroll(rememberScrollState())
                      .padding(8.dp),
                  )
                }
                Row(
                  modifier = Modifier.horizontalScroll(rememberScrollState()),
                  horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                  TextButton(onClick = { onInsertAiTextToPage(clip.transcript) }) {
                    Text("ノートへ貼付", style = MaterialTheme.typography.labelSmall)
                  }
                  TextButton(
                    onClick = { onSummarizeClipTranscript(clip) },
                    enabled = !aiBusy && hasApiKey,
                  ) {
                    Text("AI要約", style = MaterialTheme.typography.labelSmall)
                  }
                  TextButton(
                    onClick = { onGenerateQuizFromClip(clip) },
                    enabled = !aiBusy && hasApiKey,
                  ) {
                    Text("AI問題作成", style = MaterialTheme.typography.labelSmall)
                  }
                }
              }
              if (clip.aiSummary.isNotBlank()) {
                Text("AI要約: ${clip.aiSummary}", style = MaterialTheme.typography.bodySmall)
              }
            }
          }
        }
      }

      HorizontalDivider()

      // Gemini Page Analysis
      Text(
        text = if (hasApiKey) "Gemini AI ページ解析（手書きOCR・LaTeX・質問）" else "Gemini AI（ホームの⚙設定からAPIキーを登録してください）",
        style = MaterialTheme.typography.labelLarge,
      )
      Row(
        modifier = Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        FilledTonalButton(
          enabled = !aiBusy,
          onClick = {
            onRunAiPagePrompt("このノート画像内の手書き文字・テキストを正確に読み取って日本語で書き起こしてください。")
          },
        ) { Text("手書きOCR") }
        FilledTonalButton(
          enabled = !aiBusy,
          onClick = {
            onRunAiPagePrompt("このノート内の手書き数式を読み取り、LaTeX形式と簡単な意味の説明を出力してください。")
          },
        ) { Text("数式→LaTeX") }
        FilledTonalButton(
          enabled = !aiBusy,
          onClick = {
            onRunAiPagePrompt("このページ（スライド・ノート）の内容を3〜5点の箇条書きで分かりやすく要約し、重要用語を解説してください。")
          },
        ) { Text("ページ要約") }
      }

      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
          value = customPrompt,
          onValueChange = { customPrompt = it },
          placeholder = { Text("このページについて自由に質問...") },
          singleLine = true,
          modifier = Modifier.weight(1f),
        )
        IconButton(
          enabled = !aiBusy && customPrompt.isNotBlank(),
          onClick = {
            onRunAiPagePrompt(customPrompt)
            customPrompt = ""
          },
        ) {
          Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "送信")
        }
      }

      if (aiBusy) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
          Text("Gemini で解析中...", style = MaterialTheme.typography.bodySmall)
        }
      }

      if (!aiResponseText.isNullOrBlank()) {
        Surface(
          shape = RoundedCornerShape(12.dp),
          color = MaterialTheme.colorScheme.surfaceVariant,
        ) {
          Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(aiResponseText, style = MaterialTheme.typography.bodySmall)
            TextButton(onClick = {
              onInsertAiTextToPage(aiResponseText)
              onDismiss()
            }) {
              Text("この結果をノートにテキスト貼り付け")
            }
          }
        }
      }

      Spacer(Modifier.height(16.dp))
    }
  }
}

private val EXTENDED_COLOR_PALETTE = listOf(
  0xFF1A1C1E, 0xFF546E7A, 0xFF78909C, 0xFFFFFFFF,
  0xFF1565C0, 0xFF0288D1, 0xFF00ACC1, 0xFF40C4FF,
  0xFF2E7D32, 0xFF00897B, 0xFF43A047, 0xFF69F0AE,
  0xFFC62828, 0xFFD81B60, 0xFF8E24AA, 0xFF6A1B9A,
  0xFFEF6C00, 0xFFF4511E, 0xFFFFAB40, 0xFFFFEB3B,
  0xFFFF80AB, 0xFFB388FF, 0xFF795548, 0xFF000000,
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ColorPickerSheet(
  currentColorHex: Long,
  onDismiss: () -> Unit,
  onColorSelected: (Long) -> Unit,
  onApplyHarmonyPalette: ((List<Long>) -> Unit)? = null,
  recentColors: List<Long> = emptyList(),
  onRemoveRecentColor: (Long) -> Unit = {},
  onStartEyedropper: (() -> Unit)? = null,
) {
  var selectedHex by remember(currentColorHex) {
    mutableLongStateOf(0xFF000000L or (currentColorHex and 0xFFFFFFL))
  }
  var hexText by remember(currentColorHex) {
    mutableStateOf(String.format("#%06X", (currentColorHex and 0xFFFFFFL)))
  }

  ModalBottomSheet(onDismissRequest = onDismiss) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .verticalScroll(rememberScrollState())
        .padding(horizontal = 20.dp, vertical = 12.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      Text("その他の色を選択", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)

      ColorStudioPanel(
        selectedColorHex = selectedHex,
        onSelectColor = { picked ->
          selectedHex = picked
          hexText = ColorHarmonyHelper.toHexString(picked)
          onColorSelected(picked)
          onDismiss()
        },
        onRequestScreenEyedropper = onStartEyedropper?.let { cb ->
          {
            onDismiss()
            cb()
          }
        },
      )
      HorizontalDivider()

      if (onApplyHarmonyPalette != null) {
        Text("調和5色パレット（左下5色ドックを一括切替）", style = MaterialTheme.typography.labelLarge)
        Row(
          modifier = Modifier.horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          AssetGalleryCatalog.HARMONY_COLOR_PALETTES.forEach { preset ->
            Surface(
              shape = RoundedCornerShape(14.dp),
              tonalElevation = 2.dp,
              modifier = Modifier.clickable {
                onApplyHarmonyPalette(preset.colors)
                onDismiss()
              },
            ) {
              Column(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
              ) {
                Text(preset.name, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold)
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                  preset.colors.forEach { c ->
                    Box(
                      modifier = Modifier
                        .size(16.dp)
                        .clip(CircleShape)
                        .background(Color(c)),
                    )
                  }
                }
              }
            }
          }
        }
        HorizontalDivider()
      }

      FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        EXTENDED_COLOR_PALETTE.forEach { hex ->
          val isSelected = (selectedHex and 0xFFFFFFL) == (hex and 0xFFFFFFL)
          com.mynote.app.ui.ColorChoice(hex, isSelected) {
            selectedHex = 0xFF000000L or (hex and 0xFFFFFFL)
            hexText = String.format("#%06X", hex and 0xFFFFFFL)
          }
        }
      }

      if (recentColors.isNotEmpty()) {
        Text("最近使ったスウォッチ", style = MaterialTheme.typography.labelLarge)
        Row(
          modifier = Modifier.horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          recentColors.forEach { hex ->
            val isSelected = (selectedHex and 0xFFFFFFL) == (hex and 0xFFFFFFL)
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
              com.mynote.app.ui.ColorChoice(hex, isSelected) {
                selectedHex = 0xFF000000L or (hex and 0xFFFFFFL)
                hexText = String.format("#%06X", hex and 0xFFFFFFL)
              }
              if (recentColors.size > 1) HintButton("最近使った色から削除", { onRemoveRecentColor(hex) }) {
                Icon(Icons.Default.Close, "スウォッチ削除", modifier = Modifier.size(18.dp))
              }
            }
          }
        }
      }

      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        OutlinedTextField(
          value = hexText,
          onValueChange = { input ->
            hexText = input.uppercase().take(7)
            val cleaned = hexText.removePrefix("#")
            if (cleaned.length == 6) {
              cleaned.toLongOrNull(16)?.let { rgb ->
                selectedHex = 0xFF000000L or rgb
              }
            }
          },
          label = { Text("HEX (#RRGGBB)") },
          singleLine = true,
          modifier = Modifier.weight(1f),
        )
        if (onStartEyedropper != null) {
          FilledTonalButton(onClick = {
            onDismiss()
            onStartEyedropper()
          }) {
            Icon(Icons.Default.Colorize, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(4.dp))
            Text("スポイト")
          }
        }
        Box(
          modifier = Modifier
            .size(42.dp)
            .clip(CircleShape)
            .background(Color(selectedHex))
            .border(1.5.dp, Color.Gray, CircleShape),
        )
      }

      Button(
        onClick = {
          onColorSelected(selectedHex)
          onDismiss()
        },
        modifier = Modifier.fillMaxWidth(),
      ) {
        Text("この色を追加して使う")
      }
      Spacer(Modifier.height(12.dp))
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExportSheet(
  paged:Boolean=true,
  canKeepText:Boolean=true,
  selection: Set<String> = emptySet(),
  scopeLabel: String = "全ページ",
  pageCount: Int = 1,
  currentNumber: Int = 1,
  separateCover: Boolean = false,
  preview: (suspend (PdfExportOptions, Boolean, Int) -> android.graphics.Bitmap?)? = null,
  onDismiss: () -> Unit,
  onExportPdf: (PdfExportOptions) -> Unit,
  onExportPng: (includeBg: Boolean, includeTapes: Boolean) -> Unit,
  onExportMarkdown: () -> Unit,
  onExportBackup: () -> Unit,
  onSharePdfToDrive: (PdfExportOptions) -> Unit,
  onShareBackupToDrive: () -> Unit,
  onExportEditableInkPdf: () -> Unit = {},
  onPrintNotebook: (Boolean) -> Unit = {},
  layers: List<LayerMeta> = emptyList(),
  canSpread: Boolean = false,
) {
  var request by remember { mutableIntStateOf(0) }
  var sampleIndex by remember { mutableIntStateOf(0) }
  var output by remember(selection) { mutableStateOf(0) }
  var asSpread by remember { mutableStateOf(false) }
  var includeBg by remember { mutableStateOf(true) }
  var includeTemplateLines by remember { mutableStateOf(true) }
  var includeDecors by remember { mutableStateOf(true) }
  var includeTapes by remember { mutableStateOf(true) }
  var pngBg by remember { mutableStateOf(true) }
  var pngTapes by remember { mutableStateOf(true) }
  var includeHighlighters by remember { mutableStateOf(true) }
  var autoInvertWhiteInk by remember { mutableStateOf(true) }
  var excludedLayerIds by remember { mutableStateOf(emptySet<String>()) }
  var quality by remember { mutableFloatStateOf(82f) }

  var purpose by remember{mutableStateOf("auto")}
  var trim by remember{mutableStateOf(false)}
  fun buildOptions() = PdfExportOptions(
    pdfPurpose=purpose,originalPaper=trim && !asSpread && purpose!="text",
    asSpread = canSpread && asSpread,
    pageSelection = selection, coverRevealedTapes = includeTapes,
    includeBackground = includeBg,
    includeTemplateLines = includeTemplateLines,
    includeBackgroundDecors = includeDecors,
    includeTapes = includeTapes,
    includeHighlighters = includeHighlighters,
    excludedLayerIds = excludedLayerIds,
    autoInvertWhiteInkOnLightPaper = autoInvertWhiteInk,
    jpegQuality = quality.roundToInt(),
  )

  ModalBottomSheet(onDismissRequest = onDismiss,
    sheetState = androidx.compose.material3.rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
    Column {
    Column(
      modifier = Modifier
        .weight(1f, fill = false)
        .fillMaxWidth()
        .verticalScroll(rememberScrollState())
        .padding(horizontal = 20.dp, vertical = 12.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Text("書き出し ＆ バックアップ", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)

      Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        listOf("PDF","PNG","編集用PDF","バックアップ","その他").forEachIndexed { index, label ->
          if (selection.isEmpty() || index == 0) FilterChip(output == index, { output = index }, label = { Text(label) })
        }
      }
      Text(listOf("$scopeLabel • PDF送信にも反映","表示中の1ページを画像にします",
        "他アプリで線を編集できます。テープは開いた状態を保ち、線は別に取り出せます。教材の配布には通常のPDFを使用してください。","このノートのページと手書きをまとめて保存","文書・印刷・共有")[output],
        style = MaterialTheme.typography.bodySmall)
      if ((output == 0 || output == 1) && preview != null) {
        val png = output == 1
        val opts = if (png) com.mynote.app.data.pngOptions(pngBg, pngTapes) else buildOptions()
        val last = if (png) 0 else com.mynote.app.data.outputLastIndex(pageCount, opts.asSpread, separateCover)
        val index = sampleIndex.coerceIn(0, last)
        val caption = if (png) "表示中の${currentNumber}ページを確認" else if (opts.asSpread) "見開きの仕上がりを確認" else "保存するページを確認"
        if (request == 0) TextButton({ request++ }) { Text(caption) }
        else {
          Row(verticalAlignment = Alignment.CenterVertically) {
            if (last > 0) TextButton({ sampleIndex = index - 1 }, enabled = index > 0) { Text("前へ") }
            Text(if (png) "表示中の${currentNumber}ページ" else "出力 ${index+1} / ${last+1}")
            if (last > 0) TextButton({ sampleIndex = index + 1 }, enabled = index < last) { Text("次へ") }
            TextButton({ request = 0 }) { Text("見本を閉じる") }
          }
          androidx.compose.runtime.key(opts, png, index, request) {
            var failed by remember { mutableStateOf(false) }
            val sample by androidx.compose.runtime.produceState<android.graphics.Bitmap?>(null) {
              kotlinx.coroutines.delay(220)
              try { value = preview(opts, png, index) }
              catch (e: kotlinx.coroutines.CancellationException) { throw e }
              catch (_: Exception) { value = null }
              catch (_: OutOfMemoryError) { value = null }
              failed = value == null
            }
            sample?.let { androidx.compose.foundation.Image(it.asImageBitmap(), "出力ページの見本", Modifier.fillMaxWidth().height(164.dp)) }
              ?: if (failed) TextButton({ request++ }) { Text("見本を表示できません。もう一度試す") } else Text("見本を更新中…")
          }
        }
      }
      if (output == 0) {
      Row(Modifier.horizontalScroll(rememberScrollState())){
        for((id,name) in listOf("auto" to "標準","safe" to "授業配布","text" to "文字保持","visual" to "印刷・見た目優先")){
          if(id=="safe"&&!paged)continue
          FilterChip(purpose==id,{
            purpose=id;asSpread=false;includeBg=true;includeTapes=true
            if(id=="visual"||id=="safe")quality=100f
          },{Text(name)},enabled=id!="text"||canKeepText)
        }
      }
      Text(when(purpose){
        "safe"->"各ページを画像に固定し、テープを閉じます。検索・リンク・注釈の取り外しはできません。見本で隠す範囲を確認してください。"
        "text"->"原稿の文字とリンクを可能な範囲で保持。置換前の文字が残る場合があります。機密資料には使わないでください。"
        "visual"->"PDF原稿を画像にして書き込みを重ねます。原文の検索・リンクは使えません。"
        else->"検索とリンクは原稿・編集内容によります。隠した答えを配る場合は授業配布を選びます。"
      },style=MaterialTheme.typography.bodySmall)
      if(!canKeepText)Text("文字保持には回転と余白のないPDFが必要です",style=MaterialTheme.typography.bodySmall)
      Text("容量の目安　"+if(purpose=="text")"元のPDF＋注釈分" else "${pageCount*100} KB〜${pageCount*3} MB程度（画像量で変動）",style=MaterialTheme.typography.bodySmall)
      if(!asSpread && purpose!="text" && paged)SettingSwitch("追加余白を除く（外側の筆跡は出力しない）",trim){trim=!trim}
      if (canSpread && purpose!="safe" && purpose!="text") {
        SettingSwitch("通常PDFを見開きで書き出す", asSpread) { asSpread = !asSpread }
        if (asSpread) Text("見開きの綴じ方向と表紙設定を使います。PDFの元の文字は画像になります。", style = MaterialTheme.typography.bodySmall)
      }
      if(purpose!="text" && purpose!="safe")SettingSwitch("ページ背景・PDF元データを含める", includeBg) { includeBg = !includeBg }
      SettingSwitch("罫線・方眼テンプレを含める", includeTemplateLines) { includeTemplateLines = !includeTemplateLines }
      SettingSwitch("背景デコ・透かしを含める", includeDecors) { includeDecors = !includeDecors }
      if(purpose!="safe") SettingSwitch("答えを隠す（開いたテープも閉じる）", includeTapes) { includeTapes = !includeTapes }
      SettingSwitch("蛍光ペンを含める", includeHighlighters) { includeHighlighters = !includeHighlighters }
      SettingSwitch("白・明色ペンを白紙印刷時に自動黒反転", autoInvertWhiteInk) { autoInvertWhiteInk = !autoInvertWhiteInk }

      if (layers.size > 1) {
        Text("現在のページで出力するレイヤー", style = MaterialTheme.typography.labelLarge)
        layers.forEach { layer ->
          val included = layer.id !in excludedLayerIds
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .clickable {
                excludedLayerIds = if (included) excludedLayerIds + layer.id else excludedLayerIds - layer.id
              },
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Checkbox(
              checked = included,
              onCheckedChange = { chk ->
                excludedLayerIds = if (chk) excludedLayerIds - layer.id else excludedLayerIds + layer.id
              },
            )
            Text(layer.name, style = MaterialTheme.typography.bodyMedium)
          }
        }
      }

      Column {
        Text("画像の画質（低いほど容量を節約） ${quality.roundToInt()}%", style = MaterialTheme.typography.labelLarge)
        Slider(value = quality, onValueChange = { quality = it }, valueRange = 55f..95f)
      }


      }
      if (output == 2) {
        FilledTonalButton({
          output = 0
          includeTapes = true
          sampleIndex = 0
          request++
        }, Modifier.fillMaxWidth()) { Text("答えを隠す通常PDFに切り替えて確認") }
        Text("編集用は全ページが対象です。テープを開いた箇所の答えが見えるほか、閉じた箇所も線を取り出せます。")
      }
      if (output == 2) OutlinedButton(
        onClick = {
          onDismiss()
          onExportEditableInkPdf()
        },
        modifier = Modifier.fillMaxWidth(),
      ) {
        Text("他アプリで線を編集できるPDFを保存")
      }
      if (output == 1) {
        SettingSwitch("背景を含める", pngBg) { pngBg = !pngBg }
        SettingSwitch("答えを隠す（開いたテープも閉じる）", pngTapes) { pngTapes = !pngTapes }
        Button({ onDismiss(); onExportPng(pngBg, pngTapes) }, Modifier.fillMaxWidth()) { Text("このページをPNGで保存") }
      }
      if (output == 4) FilledTonalButton({ onDismiss(); onExportMarkdown() }, Modifier.fillMaxWidth()) { Text("Markdown (.md)") }
      if (output == 3) {
        Text("1冊を渡す", style = MaterialTheme.typography.titleMedium)
        Text("MyNoteで編集を続けるにはZIPのまま渡します。隠した答えも含むため、閲覧用には通常PDFを選んでください。")
        Text("端末を移す", style = MaterialTheme.typography.titleMedium)
        Text("全冊は「バックアップと復元」の「一括保存先を選択」で保存。新しい端末の「ZIPから復元」で開きます。")
        Text("同期する", style = MaterialTheme.typography.titleMedium)
        Text("継続的な更新には同期設定を使います。共有したPDFは閲覧用で、ノートの復元には使えません。")
      }
      if (output == 3) OutlinedButton(
        onClick = {
          onDismiss()
          onExportBackup()
        },
        modifier = Modifier.fillMaxWidth(),
      ) {
        Text("この1冊を移す（.mynote.zip）")
      }
      if (output == 4) SettingSwitch("印刷で答えを隠す（開いたテープも閉じる）", includeTapes) { includeTapes = !includeTapes }
      if (output == 4) OutlinedButton(
        onClick = {
          onDismiss()
          onPrintNotebook(includeTapes)
        },
        modifier = Modifier.fillMaxWidth(),
      ) {
        Text("印刷する")
      }
      if (output == 0 || output == 3) {
      HorizontalDivider()
      Text("Driveアプリに共有", style = MaterialTheme.typography.labelLarge)
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        if (output == 0) FilledTonalButton(
          onClick = {
            val opts = buildOptions()
            onDismiss()
            onSharePdfToDrive(opts)
          },
          modifier = Modifier.weight(1f),
        ) {
          Icon(Icons.Default.CloudUpload, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(Modifier.width(4.dp))
          Text("PDF送信")
        }
        if (output == 3) FilledTonalButton(
          onClick = {
            onDismiss()
            onShareBackupToDrive()
          },
          modifier = Modifier.weight(1f),
        ) {
          Icon(Icons.Default.CloudUpload, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(Modifier.width(4.dp))
          Text("バックアップ送信")
        }
      }
      }
      Spacer(Modifier.height(16.dp))
    }
    if (output == 0) {
      HorizontalDivider()
      Text((if (asSpread) "見開き" else "単ページ") + (if (includeBg) "・背景あり" else "・背景なし") +
        (if (includeTapes) "・答えを隠す（墨消し不可）" else "・答えが見えます"),
        Modifier.padding(horizontal = 20.dp), style = MaterialTheme.typography.bodySmall)
      Button(
        onClick = {
          val opts = buildOptions()
          onDismiss()
          onExportPdf(opts)
        },
        modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp),
      ) {
        Icon(Icons.Default.FileDownload, contentDescription = null)
        Spacer(Modifier.width(6.dp))
        Text("PDFを保存（" + (if (selection.isEmpty()) scopeLabel else "選択${selection.size}枚") + "）")
      }
    }
    }
  }
}

@Composable
fun PomodoroTimerPill(
  state: PomodoroState,
  onToggleRun: () -> Unit,
  onToggleMode: () -> Unit,
  onReset: (Int) -> Unit,
  onHide: () -> Unit,
  modifier: Modifier = Modifier,
  ambientMode: AmbientSoundMode = AmbientSoundMode.OFF,
  ambientVolume: Float = .4f, onVolume: (Float) -> Unit = {},
  onCycleAmbientMode: () -> Unit = {},
  onSetDurationMinutes: (Int) -> Unit = { onReset(it) },
) {
  var showPresetPicker by remember { mutableStateOf(false) }
  var customMinutesInput by remember(state.presetMinutes) { mutableStateOf(state.presetMinutes.toString()) }
  val label = when {
    state.onBreak -> "休憩 "+formatSeconds(state.remainingSeconds)
    state.isStopwatchMode -> formatSeconds(state.elapsedStopwatchSeconds)
    state.overtimeSeconds > 0 -> "+${formatSeconds(state.overtimeSeconds)}"
    else -> formatSeconds(state.remainingSeconds)
  }
  val isOvertime = !state.isStopwatchMode && state.overtimeSeconds > 0

  Surface(
    modifier = modifier,
    shape = RoundedCornerShape(22.dp),
    color = if (isOvertime) MaterialTheme.colorScheme.tertiaryContainer else MaterialTheme.colorScheme.surface,
    tonalElevation = 6.dp,
    shadowElevation = 6.dp,
  ) {
    Row(
      modifier = Modifier
        .horizontalScroll(rememberScrollState())
        .padding(horizontal = 10.dp, vertical = 4.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      Icon(Icons.Default.Timer, contentDescription = null, modifier = Modifier.size(16.dp))
      Box {
        Text(
          text = label,
          style = MaterialTheme.typography.labelLarge,
          fontWeight = FontWeight.Bold,
          modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable { showPresetPicker = true }
            .padding(horizontal = 4.dp, vertical = 2.dp),
        )
        DropdownMenu(
          expanded = showPresetPicker,
          onDismissRequest = { showPresetPicker = false },
        ) {
          StudyTimerSettings()
          listOf(5, 15, 25, 50).forEach { mins ->
            DropdownMenuItem(
              text = { Text(if(mins==5)"5分休憩" else "${mins}分プリセット") },
              onClick = {
                showPresetPicker = false
                onSetDurationMinutes(mins)
              },
            )
          }
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
          ) {
            OutlinedTextField(
              value = customMinutesInput,
              onValueChange = { if (it.length <= 3 && it.all(Char::isDigit)) customMinutesInput = it },
              label = { Text("任意(分)") },
              singleLine = true,
              keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
              modifier = Modifier.width(86.dp),
            )
            TextButton(onClick = {
              customMinutesInput.toIntOrNull()?.let { m ->
                showPresetPicker = false
                onSetDurationMinutes(m)
              }
            }) { Text("設定") }
          }
        }
      }
      IconButton(onClick = onToggleRun, modifier = Modifier.size(48.dp)) {
        Icon(if (state.isRunning) Icons.Default.Pause else Icons.Default.PlayArrow, contentDescription = if (state.isRunning) "一時停止" else "開始", modifier = Modifier.size(16.dp))
      }
      TextButton(onClick = onToggleMode, modifier = Modifier.heightIn(min = 24.dp)) {
        Text(if (state.isStopwatchMode) "ストップウォッチ" else "タイマー", style = MaterialTheme.typography.labelSmall)
      }
      IconButton(onClick = { onReset(state.presetMinutes) }, modifier = Modifier.size(48.dp)) {
        Icon(Icons.Default.Refresh, contentDescription = "リセット", modifier = Modifier.size(16.dp))
      }
      var audio by remember { mutableStateOf(false) }
      Box {
        TextButton({ audio = !audio }) { Text("♪ 音") }
        DropdownMenu(expanded = audio,onDismissRequest = { audio = false }) {
          TextButton(onClick = onCycleAmbientMode) { Text("環境音　" + if (ambientMode == AmbientSoundMode.OFF) "無音" else ambientMode.displayName) }
          Column(Modifier.width(200.dp).padding(12.dp)) {
            SettingLevel("音量",ambientVolume,.05f..1f,com.mynote.app.data.AppSettings().ambientSoundVolume,onVolume)
          }
        }
      }
      TextButton(onClick = onHide, modifier = Modifier.heightIn(min = 24.dp)) {
        Text("隠す", style = MaterialTheme.typography.labelSmall)
      }
    }
  }
}

@Composable
fun EditTextBoxDialog(
  item: TextBoxItem,
  availableFonts: List<String> = emptyList(),
  onDismiss: () -> Unit,
  onSave: (TextBoxItem) -> Unit,
  onDelete: () -> Unit,
  onSaveAsDefaultStyle: (TextBoxItem) -> Unit = {},
) {
  var text by remember(item.id) { mutableStateOf(item.text) }
  var fontSize by remember(item.id) { mutableFloatStateOf(item.fontSizeSp) }
  var fontName by remember(item.id) { mutableStateOf(item.customFontFileName) }
  var decorationUnderline by remember(item.id) { mutableStateOf(item.decorationUnderline) }
  var textColorHex by remember(item.id) { mutableLongStateOf(item.textColorHex) }
  var bgColorHex by remember(item.id) { mutableLongStateOf(item.backgroundColorHex) }
  var underlineColorHex by remember(item.id) { mutableLongStateOf(item.underlineColorHex) }
  var isBold by remember(item.id) { mutableStateOf(item.isBold) }
  var textAlign by remember(item.id) { mutableIntStateOf(item.textAlign) }
  var isVerticalText by remember(item.id) { mutableStateOf(item.isVerticalText) }
  var isRtl by remember(item.id) { mutableStateOf(item.isRtl) }
  var lineSpacing by remember(item.id) { mutableFloatStateOf(item.lineSpacingMultiplier) }
  var isEraserProtected by remember(item.id) { mutableStateOf(item.isEraserProtected) }

  val textColors = remember { listOf(0xFF1A1C1EL, 0xFF1565C0L, 0xFFC62828L, 0xFF2E7D32L, 0xFF7C3AEDL, 0xFFF8FAFC) }
  val bgColors = remember { listOf(0x00000000L, 0xFFFEF3C7L, 0xFFE0F2FEL, 0xFFDCFCE7L, 0xFFFCE7F3L, 0xFF1E293BL) }
  val underlineColors = remember { listOf(0x80FDE047L, 0x8093C5FDL, 0x80FDA4AFL, 0x8086EFACL) }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("テキストボックス編集") },
    text = {
      Column(
        modifier = Modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        OutlinedTextField(
          value = text,
          onValueChange = { text = it },
          minLines = 3,
          modifier = Modifier.fillMaxWidth(),
        )
        Text("文字サイズ: ${fontSize.roundToInt()}sp")
        Slider(value = fontSize, onValueChange = { fontSize = it }, valueRange = 10f..36f)
        Row(verticalAlignment = Alignment.CenterVertically) {
          Text("太字 (Bold)", modifier = Modifier.weight(1f))
          Switch(checked = isBold, onCheckedChange = { isBold = it })
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          listOf(0 to "左揃え", 1 to "中央", 2 to "右揃え").forEach { (idx, lbl) ->
            FilterChip(selected = textAlign == idx, onClick = { textAlign = idx }, label = { Text(lbl) })
          }
        }
        Text("文字色", style = MaterialTheme.typography.labelLarge)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
          textColors.forEach { c ->
            com.mynote.app.ui.ColorChoice(c, textColorHex == c) { textColorHex = c }
          }
        }
        Text("背景色 (左端=透明)", style = MaterialTheme.typography.labelLarge)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
          bgColors.forEach { c ->
            com.mynote.app.ui.ColorChoice(c, bgColorHex == c) { bgColorHex = c }
          }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
          Text("蛍光マーカー風下線デコ", modifier = Modifier.weight(1f))
          Switch(checked = decorationUnderline, onCheckedChange = { decorationUnderline = it })
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
          Text("日本語 縦書きモード", modifier = Modifier.weight(1f))
          Switch(checked = isVerticalText, onCheckedChange = { isVerticalText = it })
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
          Text("RTL（右→左）段落揃え", modifier = Modifier.weight(1f))
          Switch(checked = isRtl, onCheckedChange = { isRtl = it })
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
          Text("消しゴム対象外ロック", modifier = Modifier.weight(1f))
          Switch(checked = isEraserProtected, onCheckedChange = { isEraserProtected = it })
        }
        Text("行間倍率: ${"%.2f".format(lineSpacing)}x")
        Slider(value = lineSpacing, onValueChange = { lineSpacing = it }, valueRange = 0.9f..2.2f)
        OutlinedButton(
          onClick = {
            onSaveAsDefaultStyle(
              item.copy(
                fontSizeSp = fontSize,
                textColorHex = textColorHex,
                backgroundColorHex = bgColorHex,
                underlineColorHex = underlineColorHex,
                decorationUnderline = decorationUnderline,
                isBold = isBold,
                textAlign = textAlign,
                isVerticalText = isVerticalText,
                isRtl = isRtl,
                lineSpacingMultiplier = lineSpacing,
              ),
            )
          },
          modifier = Modifier.fillMaxWidth(),
        ) { Text("この書式を既定スタイルとして保存") }
        if (decorationUnderline) {
          Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            underlineColors.forEach { c ->
              com.mynote.app.ui.ColorChoice(c, underlineColorHex == c) { underlineColorHex = c }
            }
          }
        }
        if (availableFonts.isNotEmpty()) {
          Text("フォント", style = MaterialTheme.typography.labelLarge)
          Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            FilterChip(
              selected = fontName == null,
              onClick = { fontName = null },
              label = { Text("標準") },
            )
            availableFonts.forEach { fn ->
              FilterChip(
                selected = fontName == fn,
                onClick = { fontName = fn },
                label = { Text(fn.substringBeforeLast('.')) },
              )
            }
          }
        }
      }
    },
    confirmButton = {
      TextButton(
        onClick = {
          onSave(
            item.copy(
              text = text,
              fontSizeSp = fontSize,
              customFontFileName = fontName,
              decorationUnderline = decorationUnderline,
              textColorHex = textColorHex,
              backgroundColorHex = bgColorHex,
              underlineColorHex = underlineColorHex,
              isBold = isBold,
              textAlign = textAlign,
              isVerticalText = isVerticalText,
              isRtl = isRtl,
              lineSpacingMultiplier = lineSpacing,
              isEraserProtected = isEraserProtected,
            ),
          )
        },
      ) { Text("保存") }
    },
    dismissButton = {
      Row {
        TextButton(onClick = onDelete) { Text("削除", color = MaterialTheme.colorScheme.error) }
        TextButton(onClick = onDismiss) { Text("キャンセル") }
      }
    },
  )
}

@Composable
fun EditStickyNoteDialog(
  item: StickyNoteItem,
  onDismiss: () -> Unit,
  onSave: (StickyNoteItem) -> Unit,
  onDelete: () -> Unit,
) {
  var title by remember(item.id) { mutableStateOf(item.title) }
  var body by remember(item.id) { mutableStateOf(item.body) }
  var colorHex by remember(item.id) { mutableLongStateOf(item.colorHex) }
  val stickyColors = remember {
    listOf(0xFFFFF59DL, 0xFFFCE7F3L, 0xFFE0F2FEL, 0xFFDCFCE7L, 0xFFF3E8FFL, 0xFFFFEDD5L)
  }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("折りたたみ付箋を編集") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("タイトル") }, singleLine = true)
        OutlinedTextField(value = body, onValueChange = { body = it }, label = { Text("メモ本文") }, minLines = 3)
        Text("付箋カラー", style = MaterialTheme.typography.labelLarge)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
          stickyColors.forEach { c ->
            com.mynote.app.ui.ColorChoice(c, colorHex == c) { colorHex = c }
          }
        }
      }
    },
    confirmButton = {
      TextButton(onClick = { onSave(item.copy(title = title, body = body, colorHex = colorHex)) }) { Text("保存") }
    },
    dismissButton = {
      Row {
        TextButton(onClick = onDelete) { Text("削除", color = MaterialTheme.colorScheme.error) }
        TextButton(onClick = onDismiss) { Text("キャンセル") }
      }
    },
  )
}

@Composable
fun EditTableCellDialog(
  initialValue: String,
  row: Int,
  col: Int,
  onDismiss: () -> Unit,
  onSave: (String) -> Unit,
  onSaveAndNext: ((String) -> Unit)? = null,
) {
  var value by remember(row, col, initialValue) { mutableStateOf(initialValue) }
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("セル (${row + 1}行, ${col + 1}列) を編集") },
    text = {
      OutlinedTextField(value = value, onValueChange = { value = it }, minLines = 2, modifier = Modifier.fillMaxWidth())
    },
    confirmButton = {
      Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        if (onSaveAndNext != null) {
          FilledTonalButton(onClick = { onSaveAndNext(value) }) { Text("次のセルへ") }
        }
        TextButton(onClick = { onSave(value) }) { Text("反映") }
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text("キャンセル") }
    },
  )
}

@Composable
fun EditTapeLabelDialog(
  tape: TapeItem,
  onDismiss: () -> Unit,
  onSave: (String) -> Unit,
) {
  var label by remember(tape.id, tape.label) { mutableStateOf(tape.label) }
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("暗記テープの正解ラベル編集") },
    text = {
      OutlinedTextField(
        value = label,
        onValueChange = { label = it },
        label = { Text("正解・ヒントテキスト（復習モードで表示）") },
        minLines = 2,
        modifier = Modifier.fillMaxWidth(),
      )
    },
    confirmButton = {
      TextButton(onClick = { onSave(label) }) { Text("保存") }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text("キャンセル") }
    },
  )
}

private fun formatDuration(ms: Long): String {
  val totalSec = (ms / 1000L).coerceAtLeast(0L)
  val m = totalSec / 60L
  val s = totalSec % 60L
  return "%02d:%02d".format(m, s)
}

private fun formatSeconds(sec: Int): String {
  val m = sec / 60
  val s = sec % 60
  return "%02d:%02d".format(m, s)
}

@Composable
internal fun DeleteItem(kind: String, id: String, name: String, enabled: Boolean = true, delete: () -> Unit) {
  var confirming by remember(id) { mutableStateOf(false) }
  IconButton(enabled = enabled, onClick = { confirming = true }) {
    Icon(Icons.Default.Delete, contentDescription = "$kind「$name」を削除")
  }
  if (confirming && enabled) AlertDialog(
    onDismissRequest = { confirming = false },
    title = { Text("${kind}を削除しますか？") },
    text = { Text(name) },
    dismissButton = { TextButton(onClick = { confirming = false }) { Text("キャンセル") } },
    confirmButton = { TextButton(onClick = { confirming = false; delete() }) {
      Text("削除する", color = MaterialTheme.colorScheme.error)
    } },
  )
}

@Composable
internal fun MarkerSnap(value: Int, choose: (Int) -> Unit) {
  Text("蛍光ペンの直線補正", style = MaterialTheme.typography.labelLarge)
  Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
    listOf("なし", "横だけ", "縦と横").forEachIndexed { index, name ->
      FilterChip(value == index, { choose(index) }, label = { Text(name) })
    }
  }
}
