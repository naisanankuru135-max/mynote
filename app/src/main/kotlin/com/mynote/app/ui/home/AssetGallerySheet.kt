package com.mynote.app.ui.home

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mynote.app.data.AssetGalleryCatalog
import com.mynote.app.ui.editor.UiBitmapCache
import com.mynote.app.data.CsvTableStamp
import com.mynote.app.data.FontStoreItem
import com.mynote.app.data.GalleryCoverPreset
import com.mynote.app.data.GalleryPaperPreset
import com.mynote.app.data.GalleryStickerPreset
import kotlinx.coroutines.launch
import java.io.File

private enum class GalleryTab(val title: String) {
  COVERS("表紙"),
  STICKERS("ステッカー・枠"),
  PAPERS("用紙・線画"),
  FONTS("フォントストア"),
  CSV_TABLES("CSV表スタンプ"),
}

/**
 * Built-in free design & study asset gallery accessible from the Home shelf
 * (Items 13, 19, 34, 35, 37).
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AssetGallerySheet(
  fontDir: File,
  customCsvStamps: List<CsvTableStamp>,
  defaultHandwritingFontFileName: String?,
  onCreateNotebookWithCover: (GalleryCoverPreset) -> Unit,
  onCreateNotebookWithPaper: (GalleryPaperPreset) -> Unit,
  onSaveStickerPreset: (GalleryStickerPreset) -> Unit,
  onSaveCsvStamp: (CsvTableStamp) -> Unit,
  onSelectDefaultHandwritingFont: (String) -> Unit,
  onDismiss: () -> Unit,
) {
  var selectedTabIdx by remember { mutableIntStateOf(0) }
  var installedFontRefresh by remember { mutableIntStateOf(0) }
  var downloadingFontId by remember { mutableStateOf<String?>(null) }
  var statusMessage by remember { mutableStateOf<String?>(null) }

  var csvNameInput by remember { mutableStateOf("マイ時間割・単語表") }
  var csvTextInput by remember {
    mutableStateOf("項目,内容,優先度\n単元1,復習ノート,高\n単元2,演習問題,中")
  }

  val scope = rememberCoroutineScope()
  val tabs = GalleryTab.entries

  ModalBottomSheet(onDismissRequest = onDismiss) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .heightIn(min = 380.dp, max = 640.dp)
        .padding(bottom = 16.dp),
    ) {
      Column(modifier = Modifier.padding(horizontal = 20.dp)) {
        Text(
          "無料素材・ストアギャラリー",
          style = MaterialTheme.typography.titleLarge,
          fontWeight = FontWeight.Bold,
        )
        Text(
          "表紙・学習枠ステッカー・特殊用紙・日本語フォント・CSV表をワンタップ導入",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }

      statusMessage?.let { msg ->
        Surface(
          color = MaterialTheme.colorScheme.secondaryContainer,
          shape = RoundedCornerShape(10.dp),
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 6.dp),
        ) {
          Text(
            msg,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSecondaryContainer,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
          )
        }
      }

      PrimaryScrollableTabRow(
        selectedTabIndex = selectedTabIdx,
        edgePadding = 16.dp,
        modifier = Modifier.fillMaxWidth(),
      ) {
        tabs.forEachIndexed { idx, tab ->
          Tab(
            selected = selectedTabIdx == idx,
            onClick = { selectedTabIdx = idx },
            text = { Text(tab.title, maxLines = 1) },
          )
        }
      }

      Spacer(modifier = Modifier.height(10.dp))

      when (tabs[selectedTabIdx]) {
        GalleryTab.COVERS -> {
          LazyColumn(
            modifier = Modifier
              .fillMaxWidth()
              .weight(1f)
              .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            items(AssetGalleryCatalog.GALLERY_COVER_PRESETS, key = { it.id }) { cover ->
              Surface(
                shape = RoundedCornerShape(14.dp),
                tonalElevation = 2.dp,
                modifier = Modifier.fillMaxWidth(),
              ) {
                Row(
                  modifier = Modifier.padding(12.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                  Box(
                    modifier = Modifier
                      .size(width = 48.dp, height = 64.dp)
                      .clip(RoundedCornerShape(8.dp))
                      .background(Color(cover.coverColorHex)),
                  )
                  Column(modifier = Modifier.weight(1f)) {
                    Text(cover.name, fontWeight = FontWeight.SemiBold)
                    Text(
                      "用紙: ${cover.paperTemplate.displayName}",
                      style = MaterialTheme.typography.bodySmall,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                  }
                  FilledTonalButton(
                    onClick = {
                      onCreateNotebookWithCover(cover)
                      statusMessage = "「${cover.name}」で新規ノートを作成しました"
                    },
                  ) {
                    Text("作成")
                  }
                }
              }
            }
          }
        }

        GalleryTab.STICKERS -> {
          LazyColumn(
            modifier = Modifier
              .fillMaxWidth()
              .weight(1f)
              .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            items(AssetGalleryCatalog.LEARNING_STICKER_PRESETS, key = { it.id }) { sticker ->
              val previewBmp by produceState<ImageBitmap?>(
                initialValue = UiBitmapCache.getCached("svgstr:sticker_${sticker.id}:160x80"),
                sticker.id,
              ) {
                value = UiBitmapCache.loadSvgContentBitmap("sticker_${sticker.id}", sticker.svgContent, 160, 80)
              }
              Surface(
                shape = RoundedCornerShape(14.dp),
                tonalElevation = 2.dp,
                modifier = Modifier.fillMaxWidth(),
              ) {
                Row(
                  modifier = Modifier.padding(12.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                  Box(
                    modifier = Modifier
                      .size(width = 88.dp, height = 46.dp)
                      .clip(RoundedCornerShape(8.dp))
                      .background(Color.White)
                      .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(8.dp)),
                    contentAlignment = Alignment.Center,
                  ) {
                    previewBmp?.let { bmp ->
                      Image(
                        bitmap = bmp,
                        contentDescription = sticker.name,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.padding(4.dp),
                      )
                    }
                  }
                  Column(modifier = Modifier.weight(1f)) {
                    Text(sticker.name, fontWeight = FontWeight.SemiBold)
                    Text(
                      "カテゴリ: ${sticker.category}",
                      style = MaterialTheme.typography.bodySmall,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                  }
                  FilledTonalButton(
                    onClick = {
                      onSaveStickerPreset(sticker)
                      statusMessage = "「${sticker.name}」をマイステッカーへ登録しました"
                    },
                  ) {
                    Text("追加")
                  }
                }
              }
            }
          }
        }

        GalleryTab.PAPERS -> {
          LazyColumn(
            modifier = Modifier
              .fillMaxWidth()
              .weight(1f)
              .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            items(AssetGalleryCatalog.GALLERY_PAPER_PRESETS, key = { it.id }) { paper ->
              val previewBmp by produceState<ImageBitmap?>(
                initialValue = UiBitmapCache.getCached("svgstr:paper_${paper.id}:106x150"),
                paper.id,
              ) {
                value = UiBitmapCache.loadSvgContentBitmap("paper_${paper.id}", paper.svgContent, 106, 150)
              }
              Surface(
                shape = RoundedCornerShape(14.dp),
                tonalElevation = 2.dp,
                modifier = Modifier.fillMaxWidth(),
              ) {
                Row(
                  modifier = Modifier.padding(12.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                  Box(
                    modifier = Modifier
                      .size(width = 52.dp, height = 74.dp)
                      .clip(RoundedCornerShape(6.dp))
                      .background(Color.White)
                      .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(6.dp)),
                    contentAlignment = Alignment.Center,
                  ) {
                    previewBmp?.let { bmp ->
                      Image(
                        bitmap = bmp,
                        contentDescription = paper.name,
                        contentScale = ContentScale.Fit,
                      )
                    }
                  }
                  Column(modifier = Modifier.weight(1f)) {
                    Text(paper.name, fontWeight = FontWeight.SemiBold)
                    Text(
                      "特殊罫線・プランナー用紙で即ノート作成",
                      style = MaterialTheme.typography.bodySmall,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                  }
                  FilledTonalButton(
                    onClick = {
                      onCreateNotebookWithPaper(paper)
                      statusMessage = "「${paper.name}」用紙のノートを作成しました"
                    },
                  ) {
                    Text("この用紙で作成")
                  }
                }
              }
            }
          }
        }

        GalleryTab.FONTS -> {
          var categoryFilter by remember { mutableStateOf<String?>(null) }
          val categories = remember { AssetGalleryCatalog.FONT_STORE_ITEMS.map { it.category }.distinct() }
          val filteredFonts = remember(categoryFilter, installedFontRefresh) {
            AssetGalleryCatalog.FONT_STORE_ITEMS.filter {
              categoryFilter == null || it.category == categoryFilter
            }
          }
          Column(
            modifier = Modifier
              .fillMaxWidth()
              .weight(1f)
              .padding(horizontal = 16.dp),
          ) {
            FlowRow(
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
              FilterChip(
                selected = categoryFilter == null,
                onClick = { categoryFilter = null },
                label = { Text("すべて") },
              )
              categories.forEach { cat ->
                FilterChip(
                  selected = categoryFilter == cat,
                  onClick = { categoryFilter = cat },
                  label = { Text(cat) },
                )
              }
            }
            Spacer(modifier = Modifier.height(6.dp))
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
              items(filteredFonts, key = { it.id }) { fontItem ->
                FontStoreRow(
                  item = fontItem,
                  isInstalled = File(fontDir, fontItem.fileName).let { it.exists() && it.length() > 10_000L },
                  isDownloading = downloadingFontId == fontItem.id,
                  isDefaultHandwriting = defaultHandwritingFontFileName == fontItem.fileName,
                  onDownload = {
                    downloadingFontId = fontItem.id
                    scope.launch {
                      val res = AssetGalleryCatalog.downloadFont(fontItem, fontDir)
                      downloadingFontId = null
                      installedFontRefresh++
                      statusMessage = res.fold(
                        onSuccess = { "「${fontItem.displayName}」をダウンロードしました" },
                        onFailure = { "ダウンロード失敗: ${it.localizedMessage ?: "通信エラー"}" },
                      )
                    }
                  },
                  onSetDefault = {
                    onSelectDefaultHandwritingFont(fontItem.fileName)
                    statusMessage = "手書きテキスト化の既定フォントを「${fontItem.displayName}」に設定しました"
                  },
                )
              }
            }
          }
        }

        GalleryTab.CSV_TABLES -> {
          val allStamps = remember(customCsvStamps) {
            AssetGalleryCatalog.BUILTIN_CSV_TABLE_STAMPS + customCsvStamps
          }
          Column(
            modifier = Modifier
              .fillMaxWidth()
              .weight(1f)
              .padding(horizontal = 16.dp)
              .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Text(
              "標準CSV表スタンプ（エディタの「表ツール」から選択して配置できます）",
              style = MaterialTheme.typography.labelLarge,
              fontWeight = FontWeight.SemiBold,
            )
            allStamps.forEach { stamp ->
              Surface(
                shape = RoundedCornerShape(12.dp),
                tonalElevation = 1.dp,
                modifier = Modifier.fillMaxWidth(),
              ) {
                Row(
                  modifier = Modifier.padding(12.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                  Icon(Icons.Default.TableChart, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                  Column(modifier = Modifier.weight(1f)) {
                    Text(stamp.name, fontWeight = FontWeight.SemiBold)
                    Text(
                      "${stamp.rows}行 × ${stamp.cols}列 | 先頭: ${stamp.cells.take(stamp.cols).joinToString(" / ")}",
                      style = MaterialTheme.typography.bodySmall,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                    )
                  }
                }
              }
            }
            HorizontalDivider()
            Text(
              "CSVテキストからカスタム表スタンプを作成",
              style = MaterialTheme.typography.labelLarge,
              fontWeight = FontWeight.SemiBold,
            )
            OutlinedTextField(
              value = csvNameInput,
              onValueChange = { csvNameInput = it },
              label = { Text("表スタンプ名") },
              singleLine = true,
              modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
              value = csvTextInput,
              onValueChange = { csvTextInput = it },
              label = { Text("CSVデータ（カンマ区切り・改行で行分け）") },
              minLines = 3,
              maxLines = 6,
              modifier = Modifier.fillMaxWidth(),
            )
            Button(
              onClick = {
                val parsed = AssetGalleryCatalog.parseCsvToTableStamp(csvNameInput, csvTextInput)
                if (parsed == null) {
                  statusMessage = "有効なCSVデータではありません"
                } else {
                  onSaveCsvStamp(parsed)
                  statusMessage = "表スタンプ「${parsed.name} (${parsed.rows}×${parsed.cols})」を登録しました"
                }
              },
              modifier = Modifier.align(Alignment.End),
            ) {
              Text("表スタンプとして保存")
            }
          }
        }
      }
    }
  }
}

@Composable
private fun FontStoreRow(
  item: FontStoreItem,
  isInstalled: Boolean,
  isDownloading: Boolean,
  isDefaultHandwriting: Boolean,
  onDownload: () -> Unit,
  onSetDefault: () -> Unit,
) {
  Surface(
    shape = RoundedCornerShape(12.dp),
    tonalElevation = 2.dp,
    modifier = Modifier.fillMaxWidth(),
  ) {
    Row(
      modifier = Modifier.padding(12.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Column(modifier = Modifier.weight(1f)) {
        Text(item.displayName, fontWeight = FontWeight.SemiBold)
        Text(
          item.sampleText,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
      if (isDownloading) {
        CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.5.dp)
      } else if (isInstalled) {
        if (isDefaultHandwriting) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
              Icons.Default.CheckCircle,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.primary,
              modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text("変換既定", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
          }
        } else {
          OutlinedButton(onClick = onSetDefault) {
            Text("既定にする")
          }
        }
      } else {
        FilledTonalButton(onClick = onDownload) {
          Icon(Icons.Default.CloudDownload, contentDescription = null, modifier = Modifier.size(16.dp))
          Spacer(modifier = Modifier.width(4.dp))
          Text("DL")
        }
      }
    }
  }
}
