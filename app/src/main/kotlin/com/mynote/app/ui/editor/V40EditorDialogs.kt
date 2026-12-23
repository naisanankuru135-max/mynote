package com.mynote.app.ui.editor

import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.mynote.app.data.BrushCurvePoints
import com.mynote.app.data.BrushStampShape
import com.mynote.app.data.BrushTextureKind
import com.mynote.app.data.CadMeasurementEngine
import com.mynote.app.data.CustomBrushEngine
import com.mynote.app.data.CustomBrushProfile
import com.mynote.app.data.InfiniteTileSize
import com.mynote.app.data.PageCommentThread
import com.mynote.app.data.PageScaleConfig
import com.mynote.app.data.RealWorldUnit
import com.mynote.app.data.SharedWebLinkConfig
import com.mynote.app.data.StemStructuredSolver
import com.mynote.app.data.StemStructuredSolver.StemAngleMode
import com.mynote.app.data.StemStructuredSolver.StemRoundingMode
import kotlin.math.sin

/**
 * G-04: Custom Brush Studio Dialog — interactive Pressure/Tilt/Speed curves,
 * texture/stamp/jitter selectors, live preview, and JSON share.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CustomBrushStudioDialog(
  existingBrushes: List<CustomBrushProfile>,
  activeBrushId: String?,
  onSaveAndSelectBrush: (CustomBrushProfile) -> Unit,
  onClearCustomBrush: () -> Unit,
  onImportBrushJson: (String) -> Unit,
  onDismiss: () -> Unit,
) {
  @Suppress("DEPRECATION")
  val clipboard = LocalClipboardManager.current
  val presets = remember(existingBrushes) {
    if (existingBrushes.isNotEmpty()) existingBrushes else CustomBrushEngine.defaultCustomBrushPresets()
  }
  val initial = presets.firstOrNull { it.id == activeBrushId } ?: presets.first()

  var brushName by remember { mutableStateOf(initial.name) }
  var sizeDp by remember { mutableFloatStateOf(initial.sizeDp) }
  var opacity by remember { mutableFloatStateOf(initial.opacity) }
  var pCurve by remember { mutableStateOf(initial.pressureToSize) }
  var opCurve by remember { mutableStateOf(initial.pressureToOpacity) }
  var tiltCurve by remember { mutableStateOf(initial.tiltToSize) }
  var speedCurve by remember { mutableStateOf(initial.speedToSize) }
  var textureKind by remember { mutableStateOf(initial.textureKind) }
  var textureStrength by remember { mutableFloatStateOf(initial.textureStrength) }
  var scatterJitter by remember { mutableFloatStateOf(initial.scatterJitterDp) }
  var sizeJitter by remember { mutableFloatStateOf(initial.sizeJitterRatio) }
  var stampShape by remember { mutableStateOf(initial.stampShape) }
  var jsonPasteText by remember { mutableStateOf("") }

  val draft = CustomBrushProfile(
    id = initial.id,
    name = brushName.ifBlank { "カスタムブラシ" },
    sizeDp = sizeDp,
    opacity = opacity,
    pressureToSize = pCurve,
    pressureToOpacity = opCurve,
    tiltToSize = tiltCurve,
    speedToSize = speedCurve,
    textureKind = textureKind,
    textureStrength = textureStrength,
    scatterJitterDp = scatterJitter,
    sizeJitterRatio = sizeJitter,
    stampShape = stampShape,
  )

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("カスタムブラシ・スタジオ") },
    text = {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .heightIn(max = 460.dp)
          .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Text("プリセット切替:", style = MaterialTheme.typography.labelLarge)
        Row(
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          modifier = Modifier.horizontalScroll(rememberScrollState()),
        ) {
          presets.forEach { b ->
            FilterChip(
              selected = brushName == b.name,
              onClick = {
                brushName = b.name; sizeDp = b.sizeDp; opacity = b.opacity
                pCurve = b.pressureToSize; opCurve = b.pressureToOpacity
                tiltCurve = b.tiltToSize; speedCurve = b.speedToSize
                textureKind = b.textureKind; textureStrength = b.textureStrength
                scatterJitter = b.scatterJitterDp; sizeJitter = b.sizeJitterRatio
                stampShape = b.stampShape
              },
              label = { Text(b.name) },
            )
          }
        }

        var before by remember { mutableStateOf(false) }
        val path = remember { androidx.compose.runtime.mutableStateListOf<Offset>() }
        Row {
          FilterChip(before, { before = true }, { Text("変更前") })
          FilterChip(!before, { before = false }, { Text("変更後") })
          TextButton({ path.clear() }) { Text("見本に戻す") }
        }
        Text("選択したブラシを試す（変更前と変更後で同じ線を比較）", style = MaterialTheme.typography.labelSmall)
        Row {
          listOf(initial,draft).forEachIndexed { i, profile ->
            Column(Modifier.weight(1f)) {
              Text(if (i == 0) "変更前" else "変更後", style = MaterialTheme.typography.labelSmall)
              Canvas(Modifier.fillMaxWidth().height(54.dp)) {
                for (n in 0..60) {
                  val t = n / 60f
                  val dab = CustomBrushEngine.computeDabStyle(profile = profile, pressure01 = .2f + .8f*sin(t*Math.PI).toFloat(),
                    tiltRad=t*.6f,speedDpPerSec=400f+t*400f,pointIndex=n)
                  drawCircle(Color(0xff287896).copy(alpha=dab.alpha), (dab.radiusDp*1.4f).coerceIn(1f,22f),
                    Offset(20f+t*(size.width-40f)+dab.offsetX,size.height/2+sin(t*7f)*14f+dab.offsetY))
                }
              }
            }
          }
        }
        Surface(
          shape = RoundedCornerShape(10.dp),
          color = Color(0xFFFDFCFB),
          modifier = Modifier
            .fillMaxWidth()
            .height(64.dp)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(10.dp)),
        ) {
          Canvas(modifier = Modifier.fillMaxWidth().height(64.dp).pointerInput(Unit) {
            detectDragGestures(onDragStart = { path.clear(); path.add(it) }) { change, _ ->
              change.consume()
              if (path.size < 1500) path.add(change.position)
            }
          }) {
            val steps = if (path.size < 2) 38 else path.lastIndex
            for (i in 0..steps) {
              val t = i.toFloat() / steps
              val x = path.getOrNull(i)?.x ?: (20f + t * (size.width - 40f))
              val y = path.getOrNull(i)?.y ?: (size.height * 0.5f + sin(t * 7f) * 14f)
              val dab = CustomBrushEngine.computeDabStyle(
                profile = if (before) initial else draft,
                pressure01 = 0.2f + 0.8f * sin(t * Math.PI).toFloat(),
                tiltRad = t * 0.6f,
                speedDpPerSec = 400f + t * 400f,
                pointIndex = i,
              )
              drawCircle(
                color = Color(0xFF0F172A).copy(alpha = dab.alpha),
                radius = (dab.radiusDp * 1.4f).coerceIn(1f, 22f),
                center = Offset(x + dab.offsetX, y + dab.offsetY),
              )
            }
          }
        }

        OutlinedTextField(
          value = brushName,
          onValueChange = { brushName = it },
          label = { Text("ブラシ名") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )

        Text("基本太さ: ${String.format("%.1f", sizeDp)} pt / 不透明度: ${(opacity * 100).toInt()}%", style = MaterialTheme.typography.labelMedium)
        Slider(value = sizeDp, onValueChange = { sizeDp = it }, valueRange = 0.5f..28f)
        Slider(value = opacity, onValueChange = { opacity = it }, valueRange = 0.1f..1f)

        CurveMiniEditor(label = "筆圧 → 太さカーブ", curve = pCurve, color = Color(0xFF0F766E)) { pCurve = it }
        CurveMiniEditor(label = "傾き → 太さカーブ", curve = tiltCurve, color = Color(0xFF2563EB)) { tiltCurve = it }
        CurveMiniEditor(label = "速度 → 太さカーブ", curve = speedCurve, color = Color(0xFFD97706)) { speedCurve = it }
        CurveMiniEditor(label = "筆圧 → 不透明度カーブ", curve = opCurve, color = Color(0xFF7C3AED)) { opCurve = it }

        Text("紙目テクスチャ (${textureKind.displayName})", style = MaterialTheme.typography.labelLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
          BrushTextureKind.entries.forEach { tk ->
            FilterChip(selected = textureKind == tk, onClick = { textureKind = tk }, label = { Text(tk.displayName) })
          }
        }

        Text("先端スタンプ形状", style = MaterialTheme.typography.labelLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
          BrushStampShape.entries.forEach { st ->
            FilterChip(selected = stampShape == st, onClick = { stampShape = st }, label = { Text(st.displayName) })
          }
        }

        Text("散布ジッター: ${String.format("%.1f", scatterJitter)} dp / 太さランダム: ${(sizeJitter * 100).toInt()}%", style = MaterialTheme.typography.labelSmall)
        Slider(value = scatterJitter, onValueChange = { scatterJitter = it }, valueRange = 0f..10f)
        Slider(value = sizeJitter, onValueChange = { sizeJitter = it }, valueRange = 0f..0.75f)

        HorizontalDivider()
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          OutlinedButton(onClick = {
            clipboard.setText(AnnotatedString(CustomBrushEngine.exportBrushProfileJson(draft)))
          }) { Text("JSONコピー") }
          OutlinedButton(onClick = {
            if (jsonPasteText.isNotBlank()) onImportBrushJson(jsonPasteText)
          }) { Text("JSON読込") }
        }
        OutlinedTextField(
          value = jsonPasteText,
          onValueChange = { jsonPasteText = it },
          label = { Text("他端末のカスタムブラシJSONを貼付") },
          maxLines = 2,
          modifier = Modifier.fillMaxWidth(),
        )
      }
    },
    confirmButton = {
      TextButton({onSaveAndSelectBrush(draft.copy(id=java.util.UUID.randomUUID().toString(),name=draft.name+" コピー"))}) {Text("複製して使う")}
      Button(onClick = { onSaveAndSelectBrush(draft) }) { Text("保存して適用") }
    },
    dismissButton = {
      Row {
        TextButton(onClick = onClearCustomBrush) { Text("通常ペンに戻す") }
        TextButton(onClick = onDismiss) { Text("閉じる") }
      }
    },
  )
}

@Composable
private fun CurveMiniEditor(
  label: String,
  curve: BrushCurvePoints,
  color: Color,
  onChange: (BrushCurvePoints) -> Unit,
) {
  Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
    Text(label, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
    Canvas(
      modifier = Modifier
        .fillMaxWidth()
        .height(34.dp)
        .background(color.copy(alpha = 0.08f), RoundedCornerShape(6.dp)),
    ) {
      val path = Path()
      for (i in 0..24) {
        val t = i / 24f
        val yNorm = (CustomBrushEngine.evaluateCurve(curve, t) / 2.0f).coerceIn(0f, 1f)
        val x = t * size.width
        val y = size.height * (1f - yNorm)
        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
      }
      drawPath(path, color = color, style = Stroke(width = 3f))
    }
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
      Slider(value = curve.p0, onValueChange = { onChange(curve.copy(p0 = it)) }, valueRange = 0.05f..2.0f, modifier = Modifier.weight(1f))
      Slider(value = curve.p1, onValueChange = { onChange(curve.copy(p1 = it)) }, valueRange = 0.05f..2.0f, modifier = Modifier.weight(1f))
      Slider(value = curve.p2, onValueChange = { onChange(curve.copy(p2 = it)) }, valueRange = 0.05f..2.0f, modifier = Modifier.weight(1f))
      Slider(value = curve.p3, onValueChange = { onChange(curve.copy(p3 = it)) }, valueRange = 0.05f..2.0f, modifier = Modifier.weight(1f))
    }
  }
}

/**
 * G-16: CAD Real-World Scale, Blueprint Photo Calibration & Dynamic Dimensions Dialog.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CadScaleCalibrationDialog(
  currentScale: PageScaleConfig,
  initialSpan: Float?,
  sample:suspend ()->android.graphics.Bitmap,
  paper:com.mynote.app.data.PageMeta,
  onApplyScale: (PageScaleConfig) -> Unit,
  onDismiss: () -> Unit,
) {
  var selectedUnit by remember { mutableStateOf(currentScale.unit) }
  var enabled by remember { mutableStateOf(true) }
  var showDim by remember { mutableStateOf(currentScale.showDynamicDimensions) }
  var ratioLabel by remember { mutableStateOf(currentScale.scaleRatioLabel) }
  var lastDrawnSpanDp by remember{mutableStateOf(initialSpan)}
  var knownInput by remember { mutableStateOf("5.0") }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("CAD 実寸縮尺＆寸法較正") },
    text = {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .heightIn(max = 420.dp)
          .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
          Text("実寸計測・動的寸法ラベル有効", modifier = Modifier.weight(1f))
          Switch(checked = enabled, onCheckedChange = { enabled = it })
        }
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
          Text("図形の長さ・面積を図面上へ常時表示", modifier = Modifier.weight(1f))
          Switch(checked = showDim, onCheckedChange = { showDim = it })
        }

        Text("単位 (${selectedUnit.symbol} / ${selectedUnit.areaSymbol})", style = MaterialTheme.typography.labelLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          RealWorldUnit.entries.forEach { u ->
            FilterChip(selected = selectedUnit == u, onClick = { selectedUnit = u }, label = { Text(u.symbol) })
          }
        }

        Text("図面縮尺プリセット（現在: $ratioLabel）", style = MaterialTheme.typography.labelLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
          CadMeasurementEngine.SCALE_PRESETS.forEach { (label, denom) ->
            FilterChip(
              selected = ratioLabel == label,
              onClick = { ratioLabel = label },
              label = { Text(label) },
            )
          }
        }

        HorizontalDivider()
        CalibrationSample(paper,sample){lastDrawnSpanDp=it?:initialSpan}
        Text("写真図面からの2点逆算較正", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
        Text(
          text = if (lastDrawnSpanDp != null) {
            "選択した2点間または最後の線分長 (${String.format("%.1f", lastDrawnSpanDp)} dp) を以下の実寸として逆算します:"
          } else {
            "未校正　下の値は仮の200 dpです。図面に長さが分かる線を1本引くと実寸に合わせられます。"
          },
          style = MaterialTheme.typography.bodySmall,
        )
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedTextField(
            value = knownInput,
            isError = knownInput.toFloatOrNull()?.let { it.isFinite() && it > 0f } != true,
            supportingText = { Text("0より大きい数値") },
            onValueChange = { knownInput = it },
            label = { Text("既知の長さ (${selectedUnit.symbol})") },
            singleLine = true,
            modifier = Modifier.weight(1f),
          )
          knownInput.toFloatOrNull()?.takeIf { it.isFinite() && it > 0 }?.let {
            Text("1 dp ≈ %.5g %s".format(it / (lastDrawnSpanDp ?: 200f).coerceAtLeast(.01f), selectedUnit))
          }
          FilledTonalButton(
            enabled = knownInput.toFloatOrNull()?.let { it.isFinite() && it > 0f } == true,
            onClick = {
              val realVal = knownInput.toFloatOrNull()?.takeIf { it.isFinite() && it > 0f } ?: return@FilledTonalButton
              val span = lastDrawnSpanDp ?: 200f
              val cal = CadMeasurementEngine.calibrateFromKnownSegment(
                Offset.Zero,
                Offset(span, 0f),
                realVal,
                selectedUnit,
              ).copy(enabled = enabled, showDynamicDimensions = showDim)
              onApplyScale(if (lastDrawnSpanDp == null) cal.copy(scaleRatioLabel = "未校正（仮）") else cal)
            },
          ) { Text(if (lastDrawnSpanDp == null) "仮の200 dpで適用" else "線分で校正") }
        }
      }
    },
    confirmButton = {
      Button(
        onClick = {
          val denom = CadMeasurementEngine.SCALE_PRESETS.firstOrNull { it.first == ratioLabel }?.second ?: 1f
          val cfg = CadMeasurementEngine.configFromScaleRatio(ratioLabel, denom, selectedUnit)
            .copy(enabled = enabled, showDynamicDimensions = showDim)
          onApplyScale(cfg)
        },
      ) { Text("縮尺を適用") }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text("閉じる") }
    },
  )
}

/**
 * G-18: Structured STEM Solver Dialog (Systems, Matrices, Definite Integrals, Chemistry, SI Units).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StemSolverDialog(
  initialInput: String,
  onInsertResultToPage: (summary: String, latex: String) -> Unit,
  onDismiss: () -> Unit,
) {
  var exprInput by remember(initialInput) {
    mutableStateOf(
      initialInput.ifBlank {
        "2x + 3y = 13\nx - y = -1"
      },
    )
  }
  var angleMode by remember { mutableStateOf(StemAngleMode.RAD) }
  var roundingMode by remember { mutableStateOf(StemRoundingMode.ROUND) }
  var precision by remember { mutableIntStateOf(4) }

  val result = remember(exprInput, angleMode, roundingMode, precision) {
    StemStructuredSolver.solveStructuredInput(exprInput, angleMode, precision, roundingMode)
  }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("STEM 構造化数式・行列・化学ソルバー") },
    text = {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .heightIn(max = 440.dp)
          .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        var exampleQuery by remember { mutableStateOf("") }
        if (exampleQuery.isNotBlank()) TextButton({ exampleQuery = "" }) { Text("例をすべて表示") }
        OutlinedTextField(exampleQuery, { exampleQuery = it }, label = { Text("例を検索　数式・化学・単位") }, singleLine = true)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
          listOf(
            "連立" to "2x + 3y = 13\nx - y = -1",
            "逆行列" to "inv([[2,1],[1,3]])",
            "積分" to "int(0, pi, sin(x))",
            "化学式" to "Al2(SO4)3",
            "SI単位" to "5 km + 300 m",
          ).filter { (label, sample) -> exampleQuery.isBlank() || "$label $sample".contains(exampleQuery, true) || (exampleQuery == "数式" && label in listOf("連立", "積分", "逆行列")) }.forEach { (label, sample) ->
            FilterChip(
              selected = exprInput.trim() == sample,
              onClick = { exprInput = sample },
              label = { Text(label, style = MaterialTheme.typography.labelSmall) },
            )
          }
        }

        OutlinedTextField(
          value = exprInput,
          onValueChange = { exprInput = it },
          label = { Text("複数行連立式・[[行列]]・int(a,b,f(x))・化学式・SI単位") },
          minLines = 3,
          maxLines = 5,
          modifier = Modifier.fillMaxWidth(),
        )

        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          StemAngleMode.entries.forEach { am ->
            FilterChip(selected = angleMode == am, onClick = { angleMode = am }, label = { Text(am.label) })
          }
          StemRoundingMode.entries.forEach { rm ->
            FilterChip(selected = roundingMode == rm, onClick = { roundingMode = rm }, label = { Text(rm.label) })
          }
        }

        Surface(
          color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
          shape = RoundedCornerShape(10.dp),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(result.category, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
            Text(result.summary, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
            if (result.latex.isNotBlank()) {
              Text(result.latex, style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace)
            }
          }
        }
      }
    },
    confirmButton = {
      Button(onClick = { onInsertResultToPage(result.summary, result.latex) }) { Text("結果＋LaTeX貼付") }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text("閉じる") }
    },
  )
}

/**
 * C-10: Infinite Canvas Auto A4/B5 Tiling PDF & Anki (.apkg) Export Dialog.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun InfiniteTilingAndAnkiDialog(
  countItems: (suspend (Boolean, InfiniteTileSize) -> Int)? = null,
  currentTileGuide: InfiniteTileSize,
  onSelectTileGuide: (InfiniteTileSize) -> Unit,
  onExportTiledPdf: (InfiniteTileSize) -> Unit,
  startCards:Boolean,
  previewCards:suspend ()->List<com.mynote.app.data.AnkiApkgExporter.AnkiCardSpec>,
  onExportAnkiApkg: (Boolean) -> Unit,
  onDismiss: () -> Unit,
) {
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("分割印刷・暗記カード") },
    text = {
      Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        var cards by remember { mutableStateOf(startCards) }
        Row {
          FilterChip(!cards, { cards = false }, { Text("分割印刷") })
          FilterChip(cards, { cards = true }, { Text("暗記カード") })
        }
        if (countItems != null) androidx.compose.runtime.key(cards, currentTileGuide) {
          var requested by remember { mutableStateOf(false) }
          if (!requested) TextButton({ requested = true }) { Text(if (cards) "カード数を確認" else "印刷枚数を確認") }
          else {
            val count by androidx.compose.runtime.produceState<Int?>(null) {
              try { value = countItems(cards, currentTileGuide) }
              catch (e: kotlinx.coroutines.CancellationException) { throw e }
              catch (_: Exception) { value = -1 }
            }
            Text(when (count) {
              null -> "確認中…"
              -1 -> "件数を取得できませんでした"
              else -> if (cards) "暗記カード $count 件" else "保存済みの内容で約 $count 枚"
            })
          }
        }
        if (!cards) {
        Text("無限キャンバス上に印刷・PDF分割用の用紙境界ガイドを表示し、空白タイルを除いて複数ページPDFへ自動分割できます。", style = MaterialTheme.typography.bodySmall)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
          InfiniteTileSize.entries.forEach { ts ->
            FilterChip(selected = currentTileGuide == ts, onClick = { onSelectTileGuide(ts) }, label = { Text(ts.displayName) })
          }
        }
        Button(
          onClick = {
            onExportTiledPdf(if (currentTileGuide == InfiniteTileSize.NONE) InfiniteTileSize.A4_PORTRAIT else currentTileGuide)
          },
          modifier = Modifier.fillMaxWidth(),
        ) {
          Text("タイル自動分割 PDF を書き出す")
        }
        HorizontalDivider()
        } else {
        Text("このノートの暗記テープ・付箋（FSRS間隔反映）を Anki パッケージ（.apkg）として直接書き出します。", style = MaterialTheme.typography.bodySmall)
        val list by androidx.compose.runtime.produceState<List<com.mynote.app.data.AnkiApkgExporter.AnkiCardSpec>?>(null) {
          value=try {previewCards()} catch (_:java.io.IOException) { emptyList() }
        }
        var copy by remember { mutableStateOf(false) }
        list?.let { specs ->
          Text("同じ表面 ${specs.size-specs.distinctBy{it.front}.size}件・画像なし（文字のみ）")
          if(specs.isEmpty()) Text("暗記テープか表裏のある付箋を追加してください")
          else {
            var pos by remember { mutableStateOf(0) }
            Text("表　${specs[pos].front}\n裏　${specs[pos].back}")
            TextButton({pos=(pos+1)%specs.size}) {Text("次のカード　${pos+1}/${specs.size}")}
          }
        }
        FilterChip(copy,{copy=!copy},{Text(if(copy) "新規コピーとして追加" else "同じカードを更新")})
        FilledTonalButton(enabled=!list.isNullOrEmpty(),onClick = {onExportAnkiApkg(copy)}, modifier = Modifier.fillMaxWidth()) {
          Text("Anki デッキ (.apkg) を書き出す")
        }
        }
      }
    },
    confirmButton = {
      TextButton(onClick = onDismiss) { Text("閉じる") }
    },
  )
}

/**
 * C-26 + G-38 + G-44: Local HTTP Mirror, Cross-Platform PC/Web Companion & Real-Time Co-Authoring Dialog.
 */
@Composable
fun CollabAndMirrorDialog(
  isServerRunning: Boolean,
  serverUrl: String,
  einkEnabled: Boolean,
  shareConfig: SharedWebLinkConfig?,
  notebookTitle: String,
  comments: List<PageCommentThread>,
  onToggleEinkMode: (Boolean) -> Unit,
  onToggleServer: () -> Unit,
  onCreateShareLink: (String,Boolean,Boolean) -> Unit,
  onRevokeShareLink: () -> Unit,
  currentBookId:String,
  onAddComment: (text: String) -> Unit,
  onToggleResolveComment: (threadId: String) -> Unit,
  onDismiss: () -> Unit,
) {
  @Suppress("DEPRECATION")
  val clipboard = LocalClipboardManager.current
  var ownPc by remember { mutableStateOf(false) }
  var replaceLink by remember { mutableStateOf(false) }
  var sharePassword by remember { mutableStateOf("") }
  var commentOnly by remember { mutableStateOf(false) }
  var allowGuestEdit by remember { mutableStateOf(false) }
  var newCommentText by remember { mutableStateOf("") }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("共同編集・Webミラー・PC/Mac連携") },
    text = {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .heightIn(max = 460.dp)
          .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Row {
          FilterChip(!ownPc, { ownPc = false }, { Text("この1冊を共有") })
          FilterChip(ownPc, { ownPc = true }, { Text("自分のPC") })
        }
        Text("信頼できる同じWi-Fiでのみ使用してください")
        if (ownPc) {
        PaperContrastSamples()
        Text("自分のPCへの接続用です。自分以外にURLを渡さないでください")
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
          Text("E-Ink 高コントラスト＆アニメ停止", modifier = Modifier.weight(1f))
          Switch(checked = einkEnabled, onCheckedChange = onToggleEinkMode)
        }

        HorizontalDivider()
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
          Column(modifier = Modifier.weight(1f)) {
            Text("ローカル HTTPS ミラー / Web コンパニオン", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
            Text(
              if (isServerRunning) serverUrl
              else "停止中（同一Wi-FiのPC/Macブラウザから閲覧・共同筆記）",
              style = MaterialTheme.typography.bodySmall,
            )
          }
          FilledTonalButton(onClick = onToggleServer) {
            Text(if (isServerRunning) "停止" else "起動")
          }
        }
        if (isServerRunning) {
          Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedButton(onClick = { clipboard.setText(AnnotatedString("$serverUrl/")) }) { Text("ミラーURLコピー") }
            OutlinedButton(onClick = { clipboard.setText(AnnotatedString("$serverUrl/companion")) }) { Text("PC連携URLコピー") }
          }
        }

        HorizontalDivider()
        }
        if (!ownPc) {
        Text("「$notebookTitle」を共有", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
        OutlinedTextField(
          value = sharePassword,
          onValueChange = { sharePassword = it },
          label = { Text("合言葉パスワード（空欄でパスワードなし）") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
          Checkbox(checked = allowGuestEdit, onCheckedChange = { allowGuestEdit = it })
          Text("ゲストによるライブ書き込み・コメントを許可", style = MaterialTheme.typography.bodySmall)
        }
        if(!allowGuestEdit) Row(verticalAlignment=Alignment.CenterVertically){
          Checkbox(commentOnly,{commentOnly=it})
          Text("コメントのみ許可")
        }
        Text(if (allowGuestEdit) "このノートを共有　ゲストは編集できます" else if(commentOnly)"コメントのみ" else "このノートを共有　閲覧のみ")
        if (replaceLink) AlertDialog(onDismissRequest = { replaceLink = false },
          title = { Text("以前のリンクが使えなくなります") },
          text = { Text("再発行後は新しいリンクを渡してください。") },
          confirmButton = { TextButton({ replaceLink = false; onCreateShareLink(sharePassword,allowGuestEdit,commentOnly && !allowGuestEdit) }) { Text("再発行") } },
          dismissButton = { TextButton({ replaceLink = false }) { Text("キャンセル") } })
        OutlinedButton(onClick = { if (shareConfig != null) replaceLink = true else onCreateShareLink(sharePassword,allowGuestEdit,commentOnly && !allowGuestEdit) }, modifier = Modifier.fillMaxWidth()) {
          Text(if (shareConfig == null) "共有リンクを発行（サーバー起動込）" else "旧リンクを無効にして再発行")
        }
        if (shareConfig != null && isServerRunning) {
          Text(if (shareConfig.allowGuestEdit) "リンク共有中 · 編集可" else if(shareConfig.commentOnly)"リンク共有中 · コメントのみ" else "リンク共有中 · 閲覧のみ")
          TextButton(onClick=onRevokeShareLink) { Text("この共有リンクを無効にする") }
          val linkUrl = "$serverUrl/join#${shareConfig.token}"
          Button({ clipboard.setText(AnnotatedString(linkUrl)) }) { Text("現在の共有リンクをコピー") }
          Surface(
            color = MaterialTheme.colorScheme.secondaryContainer,
            shape = RoundedCornerShape(8.dp),
            modifier = Modifier
              .fillMaxWidth()
              .clickable { clipboard.setText(AnnotatedString(linkUrl)) },
          ) {
            Text("共有URL (タップでコピー): $linkUrl", style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(8.dp))
          }
        }

        HorizontalDivider()
        }
        if(isServerRunning) com.mynote.app.ui.MirrorControls(currentBookId,ownPc)
        Text("ページ内コメントスレッド (${comments.size})", style = MaterialTheme.typography.labelLarge)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          OutlinedTextField(
            value = newCommentText,
            onValueChange = { newCommentText = it },
            label = { Text("新規コメント") },
            singleLine = true,
            modifier = Modifier.weight(1f),
          )
          FilledTonalButton(onClick = {
            if (newCommentText.isNotBlank()) {
              onAddComment(newCommentText)
              newCommentText = ""
            }
          }) { Text("投稿") }
        }
        comments.forEach { c ->
          Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.weight(1f)) {
              Text("${c.author}: ${c.body}", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
              if (c.replies.isNotEmpty()) {
                Text("返信 ${c.replies.size}件", style = MaterialTheme.typography.labelSmall)
              }
            }
            TextButton(onClick = { onToggleResolveComment(c.id) }) {
              Text(if (c.isResolved) "再開" else "解決済")
            }
          }
        }
      }
    },
    confirmButton = {
      TextButton(onClick = onDismiss) { Text("閉じる") }
    },
  )
}

/**
 * G-38: Reply / Resolve Dialog for a tapped canvas comment pin.
 */
@Composable
fun PageCommentThreadDialog(
  thread: PageCommentThread,
  onAddReply: (threadId: String, text: String) -> Unit,
  onToggleResolve: (threadId: String) -> Unit,
  onDeleteThread: (threadId: String) -> Unit,
  onDismiss: () -> Unit,
) {
  var replyText by remember { mutableStateOf("") }
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("💬 コメント (${thread.author})") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(thread.body, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
        if (thread.replies.isNotEmpty()) {
          HorizontalDivider()
          thread.replies.forEach { rep ->
            Text("${rep.author}: ${rep.text}", style = MaterialTheme.typography.bodySmall)
          }
        }
        OutlinedTextField(
          value = replyText,
          onValueChange = { replyText = it },
          label = { Text("返信を追加") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
      }
    },
    confirmButton = {
      Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        TextButton(onClick = { onToggleResolve(thread.id); onDismiss() }) {
          Text(if (thread.isResolved) "未解決に戻す" else "解決済みにする")
        }
        Button(onClick = {
          if (replyText.isNotBlank()) {
            onAddReply(thread.id, replyText)
            replyText = ""
          }
        }) { Text("返信") }
      }
    },
    dismissButton = {
      Row {
        TextButton(onClick = { onDeleteThread(thread.id); onDismiss() }) {
          Text("削除", color = MaterialTheme.colorScheme.error)
        }
        TextButton(onClick = onDismiss) { Text("閉じる") }
      }
    },
  )
}
