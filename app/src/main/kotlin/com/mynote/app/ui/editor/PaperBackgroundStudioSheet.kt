package com.mynote.app.ui.editor

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material3.Button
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
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.mynote.app.data.AssetGalleryCatalog
import com.mynote.app.data.BackgroundDecorItem
import com.mynote.app.data.EditorEditLayerMode
import com.mynote.app.data.NotebookMeta
import com.mynote.app.data.PageMeta
import com.mynote.app.data.PaperStylePreset
import com.mynote.app.data.PaperTemplate
import com.mynote.app.data.PaperTexture
import kotlin.math.roundToInt

/**
 * 3-tab bottom sheet for configuring per-page paper base color / 2-color gradient / texture /
 * grid lines, manipulating the auto-locked Layer 3 Background Decor layer, and saving reusable
 * "マイ用紙" presets (v3.1.0 Paper Background & Deco Studio).
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun PaperBackgroundStudioSheet(
  meta: NotebookMeta,
  currentPage: PageMeta,
  editLayerMode: EditorEditLayerMode,
  backgroundDecors: List<BackgroundDecorItem>,
  selectedDecorId: String?,
  savedPresets: List<PaperStylePreset>,
  onUpdatePagePaperStyle: (
    bgHex: Long?,
    gradEndHex: Long?,
    clearGrad: Boolean,
    gradAngle: Float?,
    texture: PaperTexture?,
    template: PaperTemplate?,
    showLines: Boolean?,
    gridColorHex: Long?,
    clearGridColor: Boolean,
    gridAlpha: Float?,
    gridSpacingDp: Float?,
    sectionTitles: List<String>?,
    recordUndo: Boolean,
  ) -> Unit,
  onSetEditLayerMode: (EditorEditLayerMode) -> Unit,
  onAddDecoSvg: (svg: String, w: Float, h: Float) -> Unit,
  onPickDecoImage: () -> Unit,
  onAddWatermarkText: (text: String, colorHex: Long, opacity: Float) -> Unit,
  onSelectDecor: (String?) -> Unit,
  onUpdateDecorOpacity: (String, Float) -> Unit,
  onSetDecorRotation: (String, Float) -> Unit,
  onSetDecorTint: (String, Boolean, Long?) -> Unit,
  onResizeDecor: (String, Float) -> Unit,
  onToggleDecorClip: (String) -> Unit,
  onDeleteDecor: (String) -> Unit,
  onSavePreset: (String) -> Unit,
  onApplyPreset: (PaperStylePreset) -> Unit,
  onInsertPresetPage: (PaperStylePreset) -> Unit,
  onDeletePreset: (String) -> Unit,
  onNextTemplate:(PaperTemplate?)->Unit = {},
  onDefaultTemplate:(PaperTemplate)->Unit = {},
  onDismiss: () -> Unit,
) {
  var selectedTab by remember { mutableIntStateOf(0) }
  var watermarkInput by remember { mutableStateOf("") }
  var presetNameInput by remember { mutableStateOf("") }

  val effectiveBg = currentPage.backgroundColorHex ?: meta.paperBackgroundColorHex
  val effectiveGradEnd = currentPage.paperGradientEndHex
  val effectiveTexture = currentPage.paperTexture ?: meta.paperTexture
  val effectiveTemplate = currentPage.templateOverride ?: meta.template
  val selectedDecor = backgroundDecors.firstOrNull { it.id == selectedDecorId } ?: backgroundDecors.lastOrNull()
  var draftGradAngle by remember(currentPage.id, currentPage.paperGradientAngleDeg) {
    mutableFloatStateOf(currentPage.paperGradientAngleDeg)
  }
  var draftGridAlpha by remember(currentPage.id, currentPage.gridLineAlpha) {
    mutableFloatStateOf(currentPage.gridLineAlpha)
  }
  var draftGridSpacing by remember(currentPage.id, currentPage.gridLineSpacingDp) {
    mutableFloatStateOf(currentPage.gridLineSpacingDp)
  }
  val defaultSectionTitles = remember(effectiveTemplate) {
    when (effectiveTemplate) {
      PaperTemplate.CORNELL -> listOf("キーワード・疑問", "ノート本文", "まとめ")
      PaperTemplate.PLANNER -> listOf("ToDo / タスク", "スケジュール・メモ")
      else -> emptyList()
    }
  }
  var draftSection0 by remember(currentPage.id, effectiveTemplate, currentPage.customSectionTitles) {
    mutableStateOf(currentPage.customSectionTitles.getOrNull(0) ?: defaultSectionTitles.getOrNull(0).orEmpty())
  }
  var draftSection1 by remember(currentPage.id, effectiveTemplate, currentPage.customSectionTitles) {
    mutableStateOf(currentPage.customSectionTitles.getOrNull(1) ?: defaultSectionTitles.getOrNull(1).orEmpty())
  }
  var draftSection2 by remember(currentPage.id, effectiveTemplate, currentPage.customSectionTitles) {
    mutableStateOf(currentPage.customSectionTitles.getOrNull(2) ?: defaultSectionTitles.getOrNull(2).orEmpty())
  }

  val gridTintPresets = remember {
    listOf(
      "標準" to null,
      "スレート" to 0xFF94A3B8L,
      "エメラルド" to 0xFF6EE7B7L,
      "ブルー" to 0xFF93C5FDL,
      "ローズ" to 0xFFFDA4AFL,
      "ゴールド" to 0xFFFCD34DL,
    )
  }
  val decoTintSwatches = remember {
    listOf(0xFF047857L, 0xFF3730A3L, 0xFFBE123CL, 0xFF475569L, 0xFFD97706L, 0xFF0284C7L)
  }

  ModalBottomSheet(onDismissRequest = onDismiss) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .heightIn(min = 380.dp, max = 660.dp)
        .padding(bottom = 16.dp),
    ) {
      Column(modifier = Modifier.padding(horizontal = 20.dp)) {
        Text(
          "用紙下地＆背景スタジオ",
          style = MaterialTheme.typography.titleLarge,
          fontWeight = FontWeight.Bold,
        )
        Text(
          "適用先　このページのみ（${effectiveTemplate.displayName}） · 背景は筆記中に固定",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }

      Spacer(modifier = Modifier.height(6.dp))
      PrimaryTabRow(selectedTabIndex = selectedTab) {
        Tab(selected = selectedTab == 0, onClick = { selectedTab = 0 }, text = { Text("下地・グラデ・罫線") })
        Tab(selected = selectedTab == 1, onClick = { selectedTab = 1 }, text = { Text("背景をデコる") })
        Tab(selected = selectedTab == 2, onClick = { selectedTab = 2 }, text = { Text("マイ用紙 (${savedPresets.size})") })
      }

      Column(
        modifier = Modifier
          .fillMaxWidth()
          .weight(1f)
          .verticalScroll(rememberScrollState())
          .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        when (selectedTab) {
          0 -> {
            Text("このページの変更は自動保存されます。罫線の適用先を追加できます。",style=MaterialTheme.typography.bodySmall)
            Row(Modifier.horizontalScroll(rememberScrollState())) {
              androidx.compose.material3.TextButton({onNextTemplate(effectiveTemplate)}) { Text("次からも${effectiveTemplate.displayName}") }
              androidx.compose.material3.TextButton({onDefaultTemplate(effectiveTemplate)}) { Text("ノートの標準にする") }
              if(meta.nextPaper!=null) androidx.compose.material3.TextButton({onNextTemplate(null)}) { Text("次からの指定を解除") }
            }
            Text("このページの下地カラー", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
            Row(
              modifier = Modifier.horizontalScroll(rememberScrollState()),
              horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              AssetGalleryCatalog.PAPER_PASTEL_COLORS.forEach { (label, hex) ->
                val active = effectiveGradEnd == null && (effectiveBg and 0xFFFFFFL) == (hex and 0xFFFFFFL)
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                  Box(
                    modifier = Modifier
                      .size(34.dp)
                      .clip(CircleShape)
                      .background(Color(hex))
                      .border(
                        width = if (active) 2.5.dp else 1.dp,
                        color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                        shape = CircleShape,
                      )
                      .clickable {
                        val nextTex = if (hex == 0xFFF3E1C8L) PaperTexture.CRAFT else PaperTexture.PLAIN
                        onUpdatePagePaperStyle(hex, null, true, null, nextTex, effectiveTemplate, null, currentPage.gridLineColorHex, false, null, null, null, true)
                      },
                  )
                  Text(label, style = MaterialTheme.typography.labelSmall)
                }
              }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
              Text("2色グラデーション下地", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
              if (effectiveGradEnd != null) {
                TextButton(onClick = {
                  onUpdatePagePaperStyle(effectiveBg, null, true, null, effectiveTexture, effectiveTemplate, null, currentPage.gridLineColorHex, false, null, null, null, true)
                }) { Text("単色に戻す") }
              }
            }
            Row(
              modifier = Modifier.horizontalScroll(rememberScrollState()),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              AssetGalleryCatalog.PAPER_GRADIENT_PRESETS.forEach { grad ->
                val isSelected = effectiveGradEnd == grad.endColorHex && effectiveBg == grad.startColorHex
                Surface(
                  shape = RoundedCornerShape(12.dp),
                  border = BorderStroke(
                    width = if (isSelected) 2.dp else 1.dp,
                    color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                  ),
                  modifier = Modifier.clickable {
                    onUpdatePagePaperStyle(
                      grad.startColorHex,
                      grad.endColorHex,
                      false,
                      grad.angleDeg,
                      PaperTexture.PLAIN,
                      effectiveTemplate,
                      null,
                      currentPage.gridLineColorHex,
                      false,
                      null,
                      null,
                      null,
                      true,
                    )
                  },
                ) {
                  Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(8.dp)) {
                    Box(
                      modifier = Modifier
                        .size(width = 56.dp, height = 34.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(
                          Brush.linearGradient(
                            colors = listOf(Color(grad.startColorHex), Color(grad.endColorHex)),
                          ),
                        ),
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(grad.name, style = MaterialTheme.typography.labelSmall)
                  }
                }
              }
            }
            if (effectiveGradEnd != null) {
              Text("グラデーション角度: ${draftGradAngle.roundToInt()}°", style = MaterialTheme.typography.labelMedium)
              Slider(
                value = draftGradAngle,
                onValueChange = { deg ->
                  draftGradAngle = deg
                  onUpdatePagePaperStyle(effectiveBg, effectiveGradEnd, false, deg, effectiveTexture, effectiveTemplate, null, currentPage.gridLineColorHex, false, null, null, null, false)
                },
                onValueChangeFinished = {
                  onUpdatePagePaperStyle(effectiveBg, effectiveGradEnd, false, draftGradAngle, effectiveTexture, effectiveTemplate, null, currentPage.gridLineColorHex, false, null, null, null, true)
                },
                valueRange = 0f..360f,
              )
            }

            HorizontalDivider()
            Text("紙質テクスチャ", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
            Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              PaperTexture.entries.forEach { tex ->
                FilterChip(
                  selected = effectiveTexture == tex,
                  onClick = {
                    onUpdatePagePaperStyle(effectiveBg, effectiveGradEnd, effectiveGradEnd == null, null, tex, effectiveTemplate, null, currentPage.gridLineColorHex, false, null, null, null, true)
                  },
                  label = { Text(tex.displayName) },
                )
              }
            }

            Text("罫線・方眼テンプレート", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
            Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              PaperTemplate.entries.forEach { tmpl ->
                FilterChip(
                  selected = effectiveTemplate == tmpl,
                  onClick = {
                    onUpdatePagePaperStyle(effectiveBg, effectiveGradEnd, effectiveGradEnd == null, null, effectiveTexture, tmpl, null, currentPage.gridLineColorHex, false, null, null, null, true)
                  },
                  label = { Text(tmpl.displayName) },
                )
              }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
              Text("罫線・方眼を表示する", modifier = Modifier.weight(1f))
              Switch(
                checked = currentPage.showTemplateLines,
                onCheckedChange = { show ->
                  onUpdatePagePaperStyle(effectiveBg, effectiveGradEnd, effectiveGradEnd == null, null, effectiveTexture, effectiveTemplate, show, currentPage.gridLineColorHex, false, null, null, null, true)
                },
              )
            }

            if (currentPage.showTemplateLines && effectiveTemplate != PaperTemplate.BLANK) {
              Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                gridTintPresets.forEach { (label, hex) ->
                  FilterChip(
                    selected = currentPage.gridLineColorHex == hex,
                    onClick = {
                      onUpdatePagePaperStyle(effectiveBg, effectiveGradEnd, effectiveGradEnd == null, null, effectiveTexture, effectiveTemplate, null, hex, hex == null, null, null, null, true)
                    },
                    label = { Text(label) },
                  )
                }
              }
              Text("罫線の濃さ: ${(draftGridAlpha * 100).roundToInt()}%", style = MaterialTheme.typography.labelMedium)
              Slider(
                value = draftGridAlpha,
                onValueChange = { a ->
                  draftGridAlpha = a
                  onUpdatePagePaperStyle(effectiveBg, effectiveGradEnd, effectiveGradEnd == null, null, effectiveTexture, effectiveTemplate, null, currentPage.gridLineColorHex, false, a, null, null, false)
                },
                onValueChangeFinished = {
                  onUpdatePagePaperStyle(effectiveBg, effectiveGradEnd, effectiveGradEnd == null, null, effectiveTexture, effectiveTemplate, null, currentPage.gridLineColorHex, false, draftGridAlpha, null, null, true)
                },
                valueRange = 0.1f..1f,
              )
              Text("罫線・方眼の間隔: ${draftGridSpacing.roundToInt()} dp", style = MaterialTheme.typography.labelMedium)
              Slider(
                value = draftGridSpacing,
                onValueChange = { sp ->
                  draftGridSpacing = sp
                  onUpdatePagePaperStyle(effectiveBg, effectiveGradEnd, effectiveGradEnd == null, null, effectiveTexture, effectiveTemplate, null, currentPage.gridLineColorHex, false, null, sp, null, false)
                },
                onValueChangeFinished = {
                  onUpdatePagePaperStyle(effectiveBg, effectiveGradEnd, effectiveGradEnd == null, null, effectiveTexture, effectiveTemplate, null, currentPage.gridLineColorHex, false, null, draftGridSpacing, null, true)
                },
                valueRange = 14f..56f,
              )
              if (effectiveTemplate == PaperTemplate.CORNELL || effectiveTemplate == PaperTemplate.PLANNER) {
                HorizontalDivider()
                Text("見出し項目の事前編集（空白で非表示）", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                OutlinedTextField(value = draftSection0, onValueChange = { draftSection0 = it }, label = { Text("左/上セクション名") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = draftSection1, onValueChange = { draftSection1 = it }, label = { Text("右/メインセクション名") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                if (effectiveTemplate == PaperTemplate.CORNELL) {
                  OutlinedTextField(value = draftSection2, onValueChange = { draftSection2 = it }, label = { Text("まとめセクション名") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                }
                FilledTonalButton(onClick = {
                  val list = if (effectiveTemplate == PaperTemplate.CORNELL) {
                    listOf(draftSection0, draftSection1, draftSection2)
                  } else {
                    listOf(draftSection0, draftSection1)
                  }
                  onUpdatePagePaperStyle(effectiveBg, effectiveGradEnd, effectiveGradEnd == null, null, effectiveTexture, effectiveTemplate, null, currentPage.gridLineColorHex, false, null, null, list, true)
                }) {
                  Text("見出し構成をページへ適用")
                }
              }
            }
          }

          1 -> {
            Surface(
              shape = RoundedCornerShape(14.dp),
              color = if (editLayerMode == EditorEditLayerMode.BACKGROUND) {
                MaterialTheme.colorScheme.primaryContainer
              } else {
                MaterialTheme.colorScheme.surfaceContainerHigh
              },
              modifier = Modifier.fillMaxWidth(),
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
              ) {
                Icon(
                  if (editLayerMode == EditorEditLayerMode.BACKGROUND) Icons.Default.LockOpen else Icons.Default.Lock,
                  contentDescription = null,
                )
                Column(modifier = Modifier.weight(1f)) {
                  Text(
                    if (editLayerMode == EditorEditLayerMode.BACKGROUND) "背景をデコるモード ON" else "通常筆記モード（背景自動ロック）",
                    fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.labelLarge,
                  )
                  Text(
                    "ON時のみ背景デコの移動・拡大縮小が可能。OFFで消しゴム無効化。",
                    style = MaterialTheme.typography.bodySmall,
                  )
                }
                Switch(
                  checked = editLayerMode == EditorEditLayerMode.BACKGROUND,
                  onCheckedChange = { on ->
                    onSetEditLayerMode(if (on) EditorEditLayerMode.BACKGROUND else EditorEditLayerMode.CONTENT)
                  },
                )
              }
            }

            Text("背景線画・フレーム・マステを追加", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
            Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              (AssetGalleryCatalog.PAPER_DECO_STICKERS + AssetGalleryCatalog.LEARNING_STICKER_PRESETS).forEach { sticker ->
                val bmp by produceState<ImageBitmap?>(
                  initialValue = UiBitmapCache.getCached("svgstr:studio_${sticker.id}:96x72"),
                  sticker.id,
                ) {
                  value = UiBitmapCache.loadSvgContentBitmap("studio_${sticker.id}", sticker.svgContent, 96, 72)
                }
                Surface(
                  shape = RoundedCornerShape(12.dp),
                  tonalElevation = 2.dp,
                  modifier = Modifier.clickable { onAddDecoSvg(sticker.svgContent, sticker.widthDp, sticker.heightDp) },
                ) {
                  Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(8.dp)) {
                    bmp?.let { imgBmp ->
                      Image(bitmap = imgBmp, contentDescription = sticker.name, contentScale = ContentScale.Fit, modifier = Modifier.size(width = 68.dp, height = 46.dp))
                    }
                    Text(sticker.name, style = MaterialTheme.typography.labelSmall)
                  }
                }
              }
            }

            OutlinedButton(
              onClick = {
                onDismiss()
                onPickDecoImage()
              },
              modifier = Modifier.fillMaxWidth(),
            ) {
              Icon(Icons.Default.AddPhotoAlternate, contentDescription = null)
              Spacer(Modifier.width(6.dp))
              Text("端末の写真・イラストを背景へ追加")
            }

            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              OutlinedTextField(
                value = watermarkInput,
                onValueChange = { watermarkInput = it },
                label = { Text("透かし文字・見出しタイトルを背景配置") },
                singleLine = true,
                modifier = Modifier.weight(1f),
              )
              FilledTonalButton(
                enabled = watermarkInput.isNotBlank(),
                onClick = {
                  onAddWatermarkText(watermarkInput, 0xFF334155L, 0.25f)
                  watermarkInput = ""
                },
              ) { Text("配置") }
            }

            if (selectedDecor != null) {
              HorizontalDivider()
              Text("選択中の背景デコ調整 (${backgroundDecors.size}件配置中)", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
              if (backgroundDecors.size > 1) {
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                  backgroundDecors.forEachIndexed { idx, d ->
                    FilterChip(
                      selected = d.id == selectedDecor.id,
                      onClick = { onSelectDecor(d.id) },
                      label = { Text(d.textWatermark?.take(8) ?: "デコ ${idx + 1}") },
                    )
                  }
                }
              }
              Text("透かし濃さ（不透明度）: ${(selectedDecor.opacity * 100).roundToInt()}%", style = MaterialTheme.typography.labelMedium)
              Slider(
                value = selectedDecor.opacity,
                onValueChange = { onUpdateDecorOpacity(selectedDecor.id, it) },
                valueRange = 0.08f..1f,
              )
              Text("回転角: ${selectedDecor.rotationDegrees.roundToInt()}°", style = MaterialTheme.typography.labelMedium)
              Slider(
                value = selectedDecor.rotationDegrees,
                onValueChange = { onSetDecorRotation(selectedDecor.id, it) },
                valueRange = -180f..180f,
              )
              Row(verticalAlignment = Alignment.CenterVertically) {
                Text("単色ティント（線画やシルエットを統一色化）", modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                Switch(
                  checked = selectedDecor.useTint,
                  onCheckedChange = { onSetDecorTint(selectedDecor.id, it, null) },
                )
              }
              if (selectedDecor.useTint) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                  decoTintSwatches.forEach { swatch ->
                    Box(
                      modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(Color(swatch))
                        .border(
                          width = if (selectedDecor.tintColorHex == swatch) 2.5.dp else 1.dp,
                          color = if (selectedDecor.tintColorHex == swatch) MaterialTheme.colorScheme.onSurface else Color.Transparent,
                          shape = CircleShape,
                        )
                        .clickable { onSetDecorTint(selectedDecor.id, true, swatch) },
                    )
                  }
                }
              }
              FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                OutlinedButton(onClick = { onResizeDecor(selectedDecor.id, 1.18f) }) { Text("拡大 +") }
                OutlinedButton(onClick = { onResizeDecor(selectedDecor.id, 0.85f) }) { Text("縮小 -") }
                FilterChip(
                  selected = selectedDecor.clipToPageBounds,
                  onClick = { onToggleDecorClip(selectedDecor.id) },
                  label = { Text("用紙端で自動裁ち落とし") },
                )
                DeleteItem("背景素材", selectedDecor.id, "選択中の素材") { onDeleteDecor(selectedDecor.id) }
              }
            }
          }

          2 -> {
            Text("このページのデザイン構成を「マイ用紙」に保存", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              OutlinedTextField(
                value = presetNameInput,
                onValueChange = { presetNameInput = it },
                label = { Text("マイ用紙名（例: 青グラデ植物メモ）") },
                singleLine = true,
                modifier = Modifier.weight(1f),
              )
              Button(
                onClick = {
                  onSavePreset(presetNameInput)
                  presetNameInput = ""
                },
              ) { Text("保存") }
            }
            HorizontalDivider()
            if (savedPresets.isEmpty()) {
              Text(
                "まだ「マイ用紙」が登録されていません。上の入力欄から現在のページ構成を保存できます。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            } else {
              savedPresets.forEach { preset ->
                Surface(
                  shape = RoundedCornerShape(14.dp),
                  tonalElevation = 2.dp,
                  modifier = Modifier.fillMaxWidth(),
                ) {
                  Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                  ) {
                    val endHex = preset.paperGradientEndHex ?: preset.backgroundColorHex
                    Box(
                      modifier = Modifier
                        .size(width = 42.dp, height = 56.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(
                          Brush.linearGradient(
                            colors = listOf(Color(preset.backgroundColorHex), Color(endHex)),
                          ),
                        )
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(6.dp)),
                    )
                    Column(modifier = Modifier.weight(1f)) {
                      Text(preset.name, fontWeight = FontWeight.Bold)
                      Text(
                        "${preset.template.displayName} / デコ${preset.backgroundDecors.size}点",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                      )
                      Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilledTonalButton(onClick = { onApplyPreset(preset) }) { Text("適用") }
                        OutlinedButton(onClick = { onInsertPresetPage(preset) }) { Text("次へ挿入") }
                      }
                    }
                    DeleteItem("マイ用紙", preset.id, preset.name) { onDeletePreset(preset.id) }
                  }
                }
              }
            }
          }
        }
      }
    }
  }
}
