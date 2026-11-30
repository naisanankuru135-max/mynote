package com.mynote.app.ui.editor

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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.automirrored.filled.StickyNote2
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Pause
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
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.unit.dp
import com.mynote.app.data.AmbientSoundMode
import com.mynote.app.data.AssetGalleryCatalog
import com.mynote.app.data.AudioClipMeta
import com.mynote.app.data.AudioPlaybackState
import com.mynote.app.data.CsvTableStamp
import com.mynote.app.data.ExcerptBookmark
import com.mynote.app.data.LayerMeta
import com.mynote.app.data.PageMargin
import com.mynote.app.data.PageMeta
import com.mynote.app.data.PenSlot
import com.mynote.app.data.PenToolType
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
  onUpdate: (PenToolType?, Long?, Float?, Float?) -> Unit,
) {
  var hexText by remember(slot.id, slot.colorHex) {
    mutableStateOf(String.format("#%06X", (slot.colorHex and 0xFFFFFF)))
  }

  ModalBottomSheet(onDismissRequest = onDismiss) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 20.dp, vertical = 12.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      Text("ペンスロット設定（${slot.label}）", style = MaterialTheme.typography.titleMedium)

      Row(
        modifier = Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        PenToolType.entries.forEach { type ->
          FilterChip(
            selected = slot.toolType == type,
            onClick = { onUpdate(type, null, null, null) },
            label = { Text(type.displayName) },
          )
        }
      }

      Column {
        Text(
          text = "太さ: ${((slot.sizeDp * 10).roundToInt() / 10f)} dp",
          style = MaterialTheme.typography.labelLarge,
        )
        Slider(
          value = slot.sizeDp,
          onValueChange = { onUpdate(null, null, it, null) },
          valueRange = 0.8f..32f,
        )
      }

      Column {
        Text(
          text = "不透明度: ${(slot.alpha * 100).roundToInt()}%",
          style = MaterialTheme.typography.labelLarge,
        )
        Slider(
          value = slot.alpha,
          onValueChange = { onUpdate(null, null, null, it) },
          valueRange = 0.1f..1f,
        )
      }

      Text("カラーパレット / HEXコード", style = MaterialTheme.typography.labelLarge)
      Row(
        modifier = Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        PEN_COLOR_PALETTE.forEach { hex ->
          val selected = (slot.colorHex and 0xFFFFFF) == (hex and 0xFFFFFF)
          Box(
            modifier = Modifier
              .size(34.dp)
              .clip(CircleShape)
              .background(Color(hex))
              .border(
                width = if (selected) 3.dp else 1.dp,
                color = if (selected) MaterialTheme.colorScheme.primary else Color.Gray.copy(alpha = 0.4f),
                shape = CircleShape,
              )
              .clickable {
                onUpdate(null, hex, null, null)
                hexText = String.format("#%06X", (hex and 0xFFFFFF))
              },
          )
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
                onUpdate(null, 0xFF000000L or rgb, null, null)
              }
            }
          },
          label = { Text("HEX (#RRGGBB)") },
          singleLine = true,
          modifier = Modifier.weight(1f),
        )
        Box(
          modifier = Modifier
            .size(40.dp)
            .clip(CircleShape)
            .background(Color(slot.colorHex))
            .border(1.dp, Color.Gray, CircleShape),
        )
      }

      Spacer(Modifier.height(16.dp))
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LayerManagerSheet(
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
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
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
                Text(
                  text = layer.name,
                  style = MaterialTheme.typography.bodyMedium,
                  fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                  modifier = Modifier.weight(1f),
                )
                IconButton(onClick = { onToggleVisibility(layer.id) }) {
                  Icon(
                    imageVector = if (layer.isVisible) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                    contentDescription = "表示切替",
                  )
                }
                IconButton(onClick = { onToggleLock(layer.id) }) {
                  Icon(
                    imageVector = if (layer.isLocked) Icons.Default.Lock else Icons.Default.LockOpen,
                    contentDescription = "ロック切替",
                  )
                }
                IconButton(
                  onClick = { onDeleteLayer(layer.id) },
                  enabled = layers.size > 1,
                ) {
                  Icon(Icons.Default.Delete, contentDescription = "レイヤー削除")
                }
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

@OptIn(ExperimentalMaterial3Api::class)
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
      Text("挿入・学習・ページ余白ツール", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        FilledTonalButton(
          onClick = {
            onDismiss()
            onAddTextBox()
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
            onAddStickyNote()
          },
          modifier = Modifier.weight(1f),
        ) {
          Icon(Icons.AutoMirrored.Filled.StickyNote2, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(Modifier.width(4.dp))
          Text("付箋")
        }
      }

      // Direct-input Table builder
      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Icon(Icons.Default.TableChart, contentDescription = null)
        Text("表 (${tableRows}行 × ${tableCols}列)", style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
        OutlinedButton(onClick = { tableRows = (tableRows % 6) + 1 }) { Text("行+") }
        OutlinedButton(onClick = { tableCols = (tableCols % 5) + 1 }) { Text("列+") }
        Button(onClick = {
          onDismiss()
          onAddTable(tableRows, tableCols)
        }) { Text("挿入") }
      }

      Text("CSV表スタンプ（時間割・単語表・比較表）", style = MaterialTheme.typography.labelLarge)
      Row(
        modifier = Modifier.horizontalScroll(rememberScrollState()),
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
      Row(
        modifier = Modifier.horizontalScroll(rememberScrollState()),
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
      Row(
        modifier = Modifier.horizontalScroll(rememberScrollState()),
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

      // Margin Expansion & Trimming
      Text("ページ余白調整（プラスで拡張／マイナスでトリミング）", style = MaterialTheme.typography.labelLarge)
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

      HorizontalDivider()

      // Linked Excerpt Bookmarks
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
            IconButton(onClick = { onDeleteBookmark(bm.id) }, modifier = Modifier.size(28.dp)) {
              Icon(Icons.Default.Delete, contentDescription = "削除", modifier = Modifier.size(16.dp))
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
      Text("音声同期録音 ＆ Gemini AI アシスタント", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)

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

      // Active playback sync bar
      if (audioState.activeClipId != null) {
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
              Text(
                text = "${formatDuration(audioState.playbackPositionMs)} / ${formatDuration(audioState.playbackDurationMs)} (筆跡同期中)",
                style = MaterialTheme.typography.labelMedium,
              )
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

      if (clips.isNotEmpty()) {
        Text("録音一覧 (${clips.size})", style = MaterialTheme.typography.labelLarge)
        clips.forEach { clip ->
          Surface(
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
          ) {
            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
              Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { onPlayClip(clip) }, modifier = Modifier.size(32.dp)) {
                  Icon(Icons.Default.PlayArrow, contentDescription = "再生")
                }
                Column(modifier = Modifier.weight(1f)) {
                  Text(clip.title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                  Text("長さ: ${formatDuration(clip.durationMs)}", style = MaterialTheme.typography.labelSmall)
                }
                TextButton(onClick = { onTranscribeClip(clip) }, enabled = !aiBusy) {
                  Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                  Spacer(Modifier.width(4.dp))
                  Text("文字起こし")
                }
                IconButton(onClick = { onDeleteClip(clip.id) }, modifier = Modifier.size(30.dp)) {
                  Icon(Icons.Default.Delete, contentDescription = "削除", modifier = Modifier.size(16.dp))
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
          Box(
            modifier = Modifier
              .size(38.dp)
              .clip(CircleShape)
              .background(Color(hex))
              .border(
                width = if (isSelected) 3.dp else 1.dp,
                color = if (isSelected) MaterialTheme.colorScheme.primary else Color.Gray.copy(alpha = 0.45f),
                shape = CircleShape,
              )
              .clickable {
                selectedHex = 0xFF000000L or (hex and 0xFFFFFFL)
                hexText = String.format("#%06X", (hex and 0xFFFFFFL))
              },
          )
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
  onDismiss: () -> Unit,
  onExportPdf: (includeBg: Boolean, includeTapes: Boolean, quality: Int) -> Unit,
  onExportPng: (includeBg: Boolean, includeTapes: Boolean) -> Unit,
  onExportMarkdown: () -> Unit,
  onExportBackup: () -> Unit,
  onSharePdfToDrive: (includeBg: Boolean, includeTapes: Boolean, quality: Int) -> Unit,
  onShareBackupToDrive: () -> Unit,
  onExportEditableInkPdf: () -> Unit = {},
  onMirrorPdfToDriveNow: () -> Unit = {},
) {
  var includeBg by remember { mutableStateOf(true) }
  var includeTapes by remember { mutableStateOf(false) }
  var quality by remember { mutableFloatStateOf(82f) }

  ModalBottomSheet(onDismissRequest = onDismiss) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 20.dp, vertical = 12.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Text("書き出し ＆ バックアップ", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)

      Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text("ページ背景・PDF元データを含める", modifier = Modifier.weight(1f))
        Switch(checked = includeBg, onCheckedChange = { includeBg = it })
      }
      Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text("暗記テープ（隠した状態）を含める", modifier = Modifier.weight(1f))
        Switch(checked = includeTapes, onCheckedChange = { includeTapes = it })
      }

      Column {
        Text("ベクターPDF圧縮設定: ${quality.roundToInt()}%", style = MaterialTheme.typography.labelLarge)
        Slider(value = quality, onValueChange = { quality = it }, valueRange = 55f..95f)
      }

      Button(
        onClick = {
          onDismiss()
          onExportPdf(includeBg, includeTapes, quality.roundToInt())
        },
        modifier = Modifier.fillMaxWidth(),
      ) {
        Icon(Icons.Default.FileDownload, contentDescription = null)
        Spacer(Modifier.width(6.dp))
        Text("ベクターPDFとして保存（全ページ）")
      }
      OutlinedButton(
        onClick = {
          onDismiss()
          onExportEditableInkPdf()
        },
        modifier = Modifier.fillMaxWidth(),
      ) {
        Text("外部編集可能な/Ink注釈付きPDFで保存")
      }
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        FilledTonalButton(
          onClick = {
            onDismiss()
            onExportPng(includeBg, includeTapes)
          },
          modifier = Modifier.weight(1f),
        ) { Text("PNG画像保存") }
        FilledTonalButton(
          onClick = {
            onDismiss()
            onExportMarkdown()
          },
          modifier = Modifier.weight(1f),
        ) { Text("Markdown (.md)") }
      }
      OutlinedButton(
        onClick = {
          onDismiss()
          onExportBackup()
        },
        modifier = Modifier.fillMaxWidth(),
      ) {
        Text("ノート丸ごとバックアップ (.mynote.zip)")
      }
      HorizontalDivider()
      Text("Google Drive へ直接送信", style = MaterialTheme.typography.labelLarge)
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        FilledTonalButton(
          onClick = {
            onDismiss()
            onSharePdfToDrive(includeBg, includeTapes, quality.roundToInt())
          },
          modifier = Modifier.weight(1f),
        ) {
          Icon(Icons.Default.CloudUpload, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(Modifier.width(4.dp))
          Text("PDF送信")
        }
        FilledTonalButton(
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
      OutlinedButton(
        onClick = {
          onDismiss()
          onMirrorPdfToDriveNow()
        },
        modifier = Modifier.fillMaxWidth(),
      ) {
        Icon(Icons.Default.CloudUpload, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(6.dp))
        Text("Google DriveへPDFミラー同期（上書き更新）")
      }
      Spacer(Modifier.height(16.dp))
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
  onCycleAmbientMode: () -> Unit = {},
) {
  val label = when {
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
      Text(label, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
      TextButton(onClick = onToggleMode, modifier = Modifier.heightIn(min = 24.dp)) {
        Text(if (state.isStopwatchMode) "SW" else "TM", style = MaterialTheme.typography.labelSmall)
      }
      IconButton(onClick = onToggleRun, modifier = Modifier.size(28.dp)) {
        Icon(if (state.isRunning) Icons.Default.Pause else Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
      }
      IconButton(onClick = { onReset(state.presetMinutes) }, modifier = Modifier.size(28.dp)) {
        Icon(Icons.Default.Refresh, contentDescription = "リセット", modifier = Modifier.size(16.dp))
      }
      TextButton(onClick = onCycleAmbientMode, modifier = Modifier.heightIn(min = 24.dp)) {
        Text(
          "♪${if (ambientMode == AmbientSoundMode.OFF) "無音" else ambientMode.displayName}",
          style = MaterialTheme.typography.labelSmall,
        )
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
) {
  var text by remember(item.id) { mutableStateOf(item.text) }
  var fontSize by remember(item.id) { mutableFloatStateOf(item.fontSizeSp) }
  var fontName by remember(item.id) { mutableStateOf(item.customFontFileName) }
  var decorationUnderline by remember(item.id) { mutableStateOf(item.decorationUnderline) }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("テキストボックス編集") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedTextField(
          value = text,
          onValueChange = { text = it },
          minLines = 3,
          modifier = Modifier.fillMaxWidth(),
        )
        Text("文字サイズ: ${fontSize.roundToInt()}sp")
        Slider(value = fontSize, onValueChange = { fontSize = it }, valueRange = 10f..36f)
        Row(verticalAlignment = Alignment.CenterVertically) {
          Text("蛍光マーカー風下線デコ", modifier = Modifier.weight(1f))
          Switch(checked = decorationUnderline, onCheckedChange = { decorationUnderline = it })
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

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("折りたたみ付箋を編集") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("タイトル") }, singleLine = true)
        OutlinedTextField(value = body, onValueChange = { body = it }, label = { Text("メモ本文") }, minLines = 3)
      }
    },
    confirmButton = {
      TextButton(onClick = { onSave(item.copy(title = title, body = body)) }) { Text("保存") }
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
) {
  var value by remember(row, col, initialValue) { mutableStateOf(initialValue) }
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("セル (${row + 1}行, ${col + 1}列) を編集") },
    text = {
      OutlinedTextField(value = value, onValueChange = { value = it }, minLines = 2, modifier = Modifier.fillMaxWidth())
    },
    confirmButton = {
      TextButton(onClick = { onSave(value) }) { Text("反映") }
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
