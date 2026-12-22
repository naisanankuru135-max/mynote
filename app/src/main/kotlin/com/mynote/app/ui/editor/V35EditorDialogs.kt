package com.mynote.app.ui.editor

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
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
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke as ComposeStroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.mynote.app.data.AskNotesCitationResult
import com.mynote.app.data.CalendarAgendaEvent
import com.mynote.app.data.DeviceCalendarInfo
import com.mynote.app.data.InternalLinkItem
import com.mynote.app.data.MathGraphHelper
import com.mynote.app.data.NormalizedPoint
import com.mynote.app.data.NotebookMeta
import com.mynote.app.data.NotebookSnapshotMeta
import com.mynote.app.data.PdfFormFieldEntry
import com.mynote.app.data.PdfFormFieldKind
import com.mynote.app.data.PdfFormAndSignatureHelper
import com.mynote.app.data.SignatureStamp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * C-31: 2D Mathematical Function Graph Plotter (`y = f(x)`) inserting crisp graph onto canvas.
 */
@Composable
fun FunctionGraphPlotterDialog(
  initialEquation: String = "sin(x)",
  graphs:List<com.mynote.app.data.ImageItem>,
  onInsertGraphBitmap: (Bitmap, String,String,String?) -> Unit,
  onDismiss: () -> Unit,
) {
  var exprInput by remember(initialEquation) { mutableStateOf(initialEquation) }
  var graphId by remember { mutableStateOf<String?>(null) }
  var yRangeText by remember { mutableStateOf("-6..6") }
  val yr=yRangeText.split("..").mapNotNull { it.trim().toDoubleOrNull() }
  val yOk=yr.size==2 && yr[0]<yr[1] && (yr[1]-yr[0]).isFinite()
  var xRangeText by remember { mutableStateOf("-6..6") }
  var previewError by remember { mutableStateOf<String?>(null) }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("📈 2D 関数グラフ作図 (y = f(x))", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold) },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.verticalScroll(rememberScrollState())) {
        if(graphs.isNotEmpty()) Row(Modifier.horizontalScroll(rememberScrollState())) {
          FilterChip(graphId==null,{graphId=null},{Text("新規")})
          graphs.forEachIndexed { i,image ->
            FilterChip(graphId==image.id,{
              val parts=image.graphRecipe.orEmpty().split('|',limit=3)
              if(parts.size==3) {graphId=image.id;xRangeText=parts[0];yRangeText=parts[1];exprInput=parts[2]}
            },{Text("${i+1}　${image.caption.take(20)}")})
          }
        }
        Text("1行に1つ、最大5つの式を描けます。セミコロン区切りにも対応します。")
        TextButton(enabled = exprInput.isNotBlank() && exprInput.count { it == ';' || it == '\n' } < 4,
          onClick = { exprInput += "\n" }) { Text("＋ 式の行を追加") }
        OutlinedTextField(
          value = exprInput,
          onValueChange = { exprInput = it; previewError = null },
          label = { Text("数式 y =") },
          modifier = Modifier.fillMaxWidth(),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
          listOf("x^2", "sin(x)", "cos(x)", "2*x + 1", "sqrt(x)", "exp(-x^2)").forEach { preset ->
            FilterChip(selected = false, onClick = { exprInput = if (exprInput.endsWith("\n")) exprInput + preset else preset }, label = { Text(preset) })
          }
        }
        OutlinedTextField(
          value = xRangeText,
          onValueChange = { xRangeText = it },
          label = { Text("X範囲 (最小..最大)") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(yRangeText,{yRangeText=it},label={Text("Y範囲 (最小..最大)")},isError=!yOk)
        val preview by androidx.compose.runtime.produceState<android.graphics.Bitmap?>(null, exprInput, xRangeText,yRangeText) {
          value = null
          kotlinx.coroutines.delay(320)
          val range = xRangeText.split("..").mapNotNull { it.trim().toDoubleOrNull() }
          val expressions = exprInput.split(';', '\n').map { it.trim() }.filter { it.isNotBlank() }
          if (yOk && exprInput.length <= 200 && expressions.size in 1..5 && range.size == 2 &&
            range[0] < range[1] && (range[1] - range[0]).isFinite()) {
            value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
              runCatching { MathGraphHelper.renderGraphBitmap(expressions, range[0], range[1], yr[0], yr[1], 420, 260) }.getOrNull()
            }
          }
        }
        Text("実数にならない部分や急な不連続区間は線が途切れます。複数の式では交点の近似位置を点で表示します。",style=MaterialTheme.typography.bodySmall)
        preview?.let { androidx.compose.foundation.Image(it.asImageBitmap(), "グラフの見本", Modifier.fillMaxWidth().height(142.dp)) }
        Text("x　$xRangeText　　y　−6 〜 6", style = MaterialTheme.typography.labelSmall)
        previewError?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
      }
    },
    confirmButton = {
      Button(onClick = {
        val eqs = exprInput.split(';', '\n').map { it.trim() }.filter { it.isNotEmpty() }
        if (eqs.isEmpty()) {
          previewError = "数式を入力してください"
          return@Button
        }
        val parts = xRangeText.split("..")
        val xMin = parts.getOrNull(0)?.trim()?.toDoubleOrNull()
        val xMax = parts.getOrNull(1)?.trim()?.toDoubleOrNull()
        if (parts.size != 2 || xMin == null || xMax == null || !(xMax - xMin).isFinite() || xMin >= xMax) {
          previewError = "小さい値から順に入力してください（例 -6..6）"
          return@Button
        }
        if(!yOk || eqs.size>5 || exprInput.length>200 || eqs.any { eq ->
            MathGraphHelper.sampleFunction(eq,xMin,xMax,64).none { it.second.isFinite() } }) {
          previewError="軸と定義域を確認してください。実数値を取れない式や5行を超える式は描画できません"
          return@Button
        }
        val bmp = MathGraphHelper.renderGraphBitmap(eqs, xMin = xMin, xMax = xMax, yMin = yr[0], yMax = yr[1])
        onInsertGraphBitmap(bmp, eqs.joinToString("; "), "$xRangeText|$yRangeText|$exprInput",graphId)
        onDismiss()
      }) { Text(if(graphId==null) "キャンバスへ挿入" else "同じ位置で更新") }
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text("閉じる") } },
  )
}

/**
 * C-30: PDF AcroForm Interactive Editor + Reusable Transparent Vector Handwritten Signature Stamp.
 */
@Composable
fun PdfFormAndSignatureDialog(
  formFields: List<PdfFormFieldEntry>,
  savedSignatures: List<SignatureStamp>,
  saving:Boolean,
  feedback:String?,
  onSaveFormValues: (Map<String, String>) -> Unit,
  onSaveSignature: (name: String, svgContent: String) -> Unit,
  onInsertSignatureSvg: (svgContent: String) -> Unit,
  onDeleteSignature: (String) -> Unit,
  onDismiss: () -> Unit,
) {
  val fieldDrafts = remember(formFields) {
    mutableStateMapOf<String, String>().apply {
      formFields.forEach { put(it.fullyQualifiedName, it.currentValue) }
    }
  }
  val sigPaths = remember { mutableStateListOf<List<NormalizedPoint>>() }
  val activeSigPts = remember { mutableStateListOf<NormalizedPoint>() }
  var sigName by remember { mutableStateOf("マイ署名") }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("フォームと手書きサイン", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold) },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.verticalScroll(rememberScrollState())) {
        var signing by remember(formFields) { mutableStateOf(formFields.isEmpty()) }
        Row {
          TextButton({ signing = false }) { Text("フォーム ${formFields.size}件") }
          TextButton({ signing = true }) { Text("署名") }
        }
        if (signing) {
        Text("サインは見た目のみです。証明書による電子署名ではありません。")
        Text("サインは現在のページに貼り付けます。書き込みを含む別ファイルは「書き出し」から保存します。", style = MaterialTheme.typography.bodySmall)
        Text("① 保存済み透過サインスタンプ（1タップ貼付）", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
        if (savedSignatures.isEmpty()) {
          Text("まだ署名スタンプがありません。下のパッドに手書きして保存できます。", style = MaterialTheme.typography.bodySmall)
        } else {
          savedSignatures.forEach { sig ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
              FilledTonalButton(onClick = { onInsertSignatureSvg(sig.svgContent); onDismiss() }, modifier = Modifier.weight(1f)) {
                Text("✍ ${sig.name} を貼付")
              }
              DeleteItem("署名", sig.id, sig.name) { onDeleteSignature(sig.id) }
            }
          }
        }

        Surface(shape = RoundedCornerShape(10.dp), color = Color.White, modifier = Modifier.fillMaxWidth().height(120.dp).border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(10.dp))) {
          Canvas(
            modifier = Modifier.fillMaxSize().pointerInput(Unit) {
              detectDragGestures(
                onDragStart = { p ->
                  activeSigPts.clear()
                  activeSigPts += NormalizedPoint((p.x / size.width).coerceIn(0f, 1f), (p.y / size.height).coerceIn(0f, 1f))
                },
                onDrag = { ch, _ ->
                  ch.consume()
                  activeSigPts += NormalizedPoint((ch.position.x / size.width).coerceIn(0f, 1f), (ch.position.y / size.height).coerceIn(0f, 1f))
                },
                onDragEnd = {
                  if (activeSigPts.size >= 2) sigPaths += activeSigPts.toList()
                  activeSigPts.clear()
                },
              )
            },
          ) {
            fun drawNorm(pts: List<NormalizedPoint>) {
              if (pts.size < 2) return
              val path = Path().apply {
                moveTo(pts[0].x * size.width, pts[0].y * size.height)
                for (i in 1 until pts.size) lineTo(pts[i].x * size.width, pts[i].y * size.height)
              }
              drawPath(path, Color(0xFF0F172A), style = ComposeStroke(width = 4f, cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
            sigPaths.forEach(::drawNorm)
            drawNorm(activeSigPts)
          }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
          OutlinedTextField(value = sigName, onValueChange = { sigName = it }, label = { Text("署名名") }, singleLine = true, modifier = Modifier.weight(1f))
          OutlinedButton(onClick = { sigPaths.clear() }) { Text("消去") }
          Button(
            enabled = sigPaths.isNotEmpty(),
            onClick = {
              val svg = PdfFormAndSignatureHelper.buildTransparentSignatureSvg(sigPaths.toList())
              onSaveSignature(sigName.ifBlank { "署名" }, svg)
              sigPaths.clear()
            },
          ) { Text("登録") }
        }

        } else {
        Text("PDF フォーム欄 (${formFields.size}項目)", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
        if (formFields.isEmpty()) {
          Text("このページには編集可能な AcroForm 項目がありません（通常ページまたは平坦化済みPDF）。", style = MaterialTheme.typography.bodySmall)
        } else {
          var cursor by remember(formFields){mutableStateOf(-1)}
          val blanks=formFields.indices.filter{fieldDrafts[formFields[it].fullyQualifiedName].isNullOrBlank()}
          Text("未記入 ${blanks.size}件"+if(cursor>=0)" · ${cursor+1} / ${formFields.size}" else "")
          Row {
            TextButton({ cursor=if(cursor<=0)formFields.lastIndex else cursor-1 }){Text("前へ")}
            TextButton({ cursor=(cursor+1)%formFields.size }){Text("次へ")}
            TextButton({cursor=-1}){Text("一覧")}
          }
          blanks.forEach { i -> TextButton({cursor=i}){Text("未記入 · "+formFields[i].fullyQualifiedName)} }
          (if(cursor<0)formFields else listOf(formFields[cursor])).forEach { field ->
            val cur = fieldDrafts[field.fullyQualifiedName].orEmpty()
            if (field.kind == PdfFormFieldKind.CHECKBOX) {
              val checked = cur.equals("true", ignoreCase = true) || cur == "1"
              Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clickable {
                fieldDrafts[field.fullyQualifiedName] = if (checked) "false" else "true"
              }) {
                Checkbox(checked = checked, onCheckedChange = { c -> fieldDrafts[field.fullyQualifiedName] = if (c) "true" else "false" })
                Text(field.label, style = MaterialTheme.typography.bodySmall)
              }
            } else {
              OutlinedTextField(
                value = cur,
                onValueChange = { fieldDrafts[field.fullyQualifiedName] = it },
                label = { Text(field.label) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
              )
            }
          }
          var attempted by remember { mutableStateOf(false) }
          if(saving) Text("記入内容を確認しています…")
          else if(attempted && !feedback.isNullOrBlank()) Text(feedback)
          Button(enabled=!saving,onClick = { attempted=true;onSaveFormValues(fieldDrafts.toMap()) }, modifier = Modifier.fillMaxWidth()) {
            Text("PDFフォーム内容を書き込み保存")
          }
          }
        }
      }
    },
    confirmButton = { TextButton(onClick = onDismiss) { Text("閉じる") } },
  )
}

/**
 * C-32: Notebook Version History & Time-Machine Snapshot Restore dialog.
 */
@Composable
fun VersionHistoryDialog(
  liveCount: Int = 0,
  differences: (suspend (String) -> String)? = null,
  snapshots: List<NotebookSnapshotMeta>,
  onCreateManualSnapshot: () -> Unit,
  versionImage: (suspend (String) -> android.graphics.Bitmap?)? = null,
  copyVersion:(String)->Unit,
  onRestoreSnapshot: (String) -> Unit,
  onDeleteSnapshot: (String) -> Unit,
  onDismiss: () -> Unit,
) {
  val dateFmt = remember { SimpleDateFormat("yyyy/MM/dd HH:mm", Locale.getDefault()) }
  var pending by remember { mutableStateOf<String?>(null) }
  var restore by remember { mutableStateOf(false) }
  snapshots.firstOrNull { it.id == pending }?.let { snap ->
    AlertDialog(onDismissRequest = { pending = null },
      title = { Text(if (restore) "この時点に戻しますか？" else "この保存履歴を削除しますか？") },
      text = { Column {
        if (liveCount > 0) Text("現在 $liveCount ページ → 保存時 ${snap.pageCount}ページ")
        if (restore && differences != null) {
          val changes by androidx.compose.runtime.produceState("ページを比較中…", snap.id) {
            value = differences(snap.id)
          }
          Text(changes, style = MaterialTheme.typography.bodySmall)
        }
        if (versionImage != null) {
          val image by androidx.compose.runtime.produceState<android.graphics.Bitmap?>(null, snap.id) { value = versionImage(snap.id) }
          image?.let { androidx.compose.foundation.Image(it.asImageBitmap(), "保存時の先頭ページ", Modifier.fillMaxWidth().height(110.dp)) }
        }
        Text("${snap.pageCount}ページ　" + snap.label + "　" + dateFmt.format(Date(snap.createdAtMs)) +
        if (restore) "\n現在版を「復元前の退避」として履歴に保存してから復元します。退避できない場合は中止します。" else "\n削除した履歴は元に戻せません。") } },
      confirmButton = { TextButton(onClick = {
        pending = null
        if (restore) { onRestoreSnapshot(snap.id); onDismiss() } else onDeleteSnapshot(snap.id)
      }) { Text(if (restore) "復元する" else "削除する") } },
      dismissButton = { TextButton(onClick = { pending = null }) { Text("キャンセル") } })
    return
  }
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("🕰 バージョン履歴（タイムマシン復元）", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold) },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.verticalScroll(rememberScrollState())) {
        Button(onClick = onCreateManualSnapshot, modifier = Modifier.fillMaxWidth()) {
          Text("現在の状態を今すぐスナップショット保存")
        }
        HorizontalDivider()
        if (snapshots.isEmpty()) {
          Text("まだスナップショットがありません。編集前や重大変更前に保存しておけます。", style = MaterialTheme.typography.bodySmall)
        } else {
          snapshots.forEach { snap ->
            Surface(shape = RoundedCornerShape(8.dp), tonalElevation = 1.dp, modifier = Modifier.fillMaxWidth()) {
              Column(verticalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.padding(10.dp)) {
                Text(snap.label, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                Text("${dateFmt.format(Date(snap.createdAtMs))}  •  ${snap.pageCount}P / ストローク ${snap.strokeCount}本", style = MaterialTheme.typography.bodySmall)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                  TextButton({copyVersion(snap.id)}) { Text("別冊に復元") }
                }
                Row {
                  FilledTonalButton(onClick = { restore = true; pending = snap.id }) { Text("この時点へ復元") }
                  TextButton(onClick = { restore = false; pending = snap.id }) { Text("削除") }
                }
              }
            }
          }
        }
      }
    },
    confirmButton = { TextButton(onClick = onDismiss) { Text("閉じる") } },
  )
}

/**
 * C-34: Citation-Jump "Ask Your Notes" Cross-Notebook AI QA & 1-Tap LaTeX Copy Studio.
 */
@Composable
fun AskNotesAndLatexDialog(
  localSearch: suspend (String,String) -> List<NotebookMeta>,
  initialLatex: String,
  isBusy: Boolean,
  citationResult: AskNotesCitationResult?,
  onAskCrossNotebooks: (question: String) -> Unit,
  resolveSource:suspend (String,String)->Int,
  onJumpToCitation: (notebookId: String, pageIndex: Int) -> Unit,
  onDismiss: () -> Unit,
) {
  var question by remember { mutableStateOf("") }
  var latexDraft by remember(initialLatex) { mutableStateOf(initialLatex) }
  val clipboard = LocalClipboardManager.current
  var copiedToast by remember { mutableStateOf(false) }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("ノートに質問・数式のコピー", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold) },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.verticalScroll(rememberScrollState())) {
        var tab by remember { mutableStateOf(1) }
        Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          listOf("文字検索","全ノートに質問","数式をコピー").forEachIndexed { index,name ->
            FilterChip(tab == index, { tab = index }, { Text(name) })
          }
        }
        if (tab == 0) {
          OutlinedTextField(question,{ question = it },label = { Text("ノート名・タグ・本文で検索") })
          var filter by remember{mutableStateOf("")}
          var period by remember{mutableStateOf(0)}
          var source by remember{mutableStateOf("すべて")}
          OutlinedTextField(filter,{filter=it},singleLine=true,label={Text("科目・タグで絞り込む")})
          Row(Modifier.horizontalScroll(rememberScrollState())){
            listOf(0,7,30,90).forEach{d->FilterChip(period==d,{period=d},{Text(if(d==0)"全期間" else "$d 日")})}
          }
          Row(Modifier.horizontalScroll(rememberScrollState())){
            listOf("すべて","タイトル","タグ","PDF","本文").forEach{f->FilterChip(source==f,{source=f},{Text(f)})}
          }
          var retry by remember { mutableStateOf(0) }
          if (question.isNotBlank()) androidx.compose.runtime.key(question,retry,source) {
            var failed by remember { mutableStateOf(false) }
            val found by androidx.compose.runtime.produceState<List<NotebookMeta>?>(null) {
              kotlinx.coroutines.delay(350)
              try { value = localSearch(question,source) }
              catch (cancel: kotlinx.coroutines.CancellationException) { throw cancel }
              catch (_: Exception) { failed = true }
            }
            when {
              failed -> TextButton({ retry++ }) { Text("検索できません。再試行") }
              found == null -> Text("検索中…")
              found.isNullOrEmpty() -> Text("一致するノートはありません")
              else -> androidx.compose.foundation.lazy.LazyColumn(Modifier.heightIn(max = 240.dp)) {
                val hits=found.orEmpty().filter{b->
                  (b.title+" "+b.tags.joinToString()).contains(filter,true) &&
                    (period==0 || b.updatedAtMs>=System.currentTimeMillis()-period*86400000L)
                }
                if(hits.isEmpty())item{Text("条件に合うノートはありません")}
                items(hits.size) { i ->
                  TextButton({ onJumpToCitation(hits[i].id,hits[i].lastViewedPageIndex.coerceAtLeast(0)) }) { Text(hits[i].title+" · "+(hits[i].lastViewedPageIndex+1)+"ページ") }
                }
              }
            }
          }
        } else if (tab == 1) {
        Text("AIに質問して出典へ移動", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
        OutlinedTextField(
          value = question,
          onValueChange = { question = it },
          label = { Text("全ノートから質問（例: 線形代数の固有値の定義は？）") },
          modifier = Modifier.fillMaxWidth(),
        )
        Button(enabled = question.isNotBlank() && !isBusy, onClick = { onAskCrossNotebooks(question) }, modifier = Modifier.fillMaxWidth()) {
          Text(if (isBusy) "全ノート検索＆回答生成中..." else "全ノート横断で AI に質問")
        }
        citationResult?.let { res ->
          Surface(shape = RoundedCornerShape(8.dp), tonalElevation = 1.dp, modifier = Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(10.dp)) {
              Text("生成された説明",fontWeight=FontWeight.Bold)
              Text(res.answer, style = MaterialTheme.typography.bodySmall)
              if (res.citations.isNotEmpty()) {
                Text("出典と抜粋", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                res.citations.forEach { cite ->
                  val index by androidx.compose.runtime.produceState(-2,cite) {
                    value = runCatching { cite.sourceId?.let { resolveSource(cite.notebookId,it) } ?: -1 }.getOrDefault(-1)
                  }
                  Text("「${cite.snippet}」", style=MaterialTheme.typography.bodySmall)
                  if(index == -1) Text("元ページが見つかりません。再検索してください")
                  OutlinedButton(enabled=index>=0,
                    onClick = { onJumpToCitation(cite.notebookId, index); onDismiss() },
                    modifier = Modifier.fillMaxWidth(),
                  ) {
                    Text("↗ ${cite.notebookTitle} ${if(index>=0) "P.${index+1}" else ""}", style = MaterialTheme.typography.labelSmall)
                  }
                }
              }
            }
          }
        }
        } else {
        Row(Modifier.horizontalScroll(rememberScrollState())){
          listOf("x^2+y^2=r^2","\\frac{a}{b}","\\sqrt{x}","\\int_0^1 x\\,dx").forEach{example->
            TextButton({latexDraft+=example}){Text(example)}
          }
        }
        Text("抽出された LaTeX 数式コード", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
        OutlinedTextField(
          value = latexDraft,
          onValueChange = { latexDraft = it },
          label = { Text("LaTeX コード") },
          minLines = 2,
          modifier = Modifier.fillMaxWidth(),
        )
        FilledTonalButton(
          enabled = latexDraft.isNotBlank(),
          onClick = {
            clipboard.setText(AnnotatedString(latexDraft))
            copiedToast = true
          },
          modifier = Modifier.fillMaxWidth(),
        ) { Text(if (copiedToast) "コピーしました！" else "LaTeX をワンタップコピー") }
        }
      }
    },
    confirmButton = { TextButton(onClick = onDismiss) { Text("閉じる") } },
  )
}

/**
 * C-25: Bidirectional Internal Link creator & backlinks navigator.
 */
@Composable
fun InternalLinkPickerDialog(
  currentNotebookId: String,
  currentPageCount: Int,
  allNotebooks: List<NotebookMeta>,
  currentPageLinks: List<InternalLinkItem>,
  onCreateLink: (label: String, targetNotebookId: String?, targetPageIndex: Int, targetTitle: String) -> Unit,
  onJumpLink: (InternalLinkItem) -> Unit,
  onDeleteLink: (String) -> Unit,
  onDismiss: () -> Unit,
  pageTitle: (Int) -> String? = { null },
  targetImage: (suspend (String, Int) -> Pair<android.graphics.Bitmap?, String?>?)? = null,

) {
  var targetNbId by remember { mutableStateOf<String?>(null) }
  var pageNumText by remember { mutableStateOf("1") }
  var labelText by remember { mutableStateOf("") }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("🔗 双方向内部リンク", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold) },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.verticalScroll(rememberScrollState())) {
        var query by remember { mutableStateOf("") }
        val available = allNotebooks.filter { it.id != currentNotebookId && !it.isLocked }
        val matches = available.filter { it.title.contains(query.trim(), true) }
        val selected = available.firstOrNull { it.id == targetNbId }
        val total = if (targetNbId == null) currentPageCount else selected?.pageIds?.size ?: 0
        val number = pageNumText.trim().toIntOrNull()
        Text("リンク先　" + (selected?.title ?: "このノート"))
        Row {
          TextButton(enabled = (number ?: 0) > 1, onClick = { pageNumText = ((number ?: 1) - 1).toString() }) { Text("前へ") }
          TextButton(enabled = (number ?: 0) < total, onClick = { pageNumText = ((number ?: 0) + 1).toString() }) { Text("次へ") }
        }
        if (available.isNotEmpty()) {
          OutlinedTextField(query, { query = it }, label = { Text("別のノートを検索") }, singleLine = true)
          if (matches.isEmpty()) Text("一致するノートがありません")
          androidx.compose.foundation.lazy.LazyColumn(Modifier.heightIn(max = 160.dp)) {
            item { FilterChip(selected = targetNbId == null, onClick = { targetNbId = null }, label = { Text("このノート内") }) }
            items(matches.size) { i ->
              val nb = matches[i]
              FilterChip(selected = targetNbId == nb.id, onClick = { targetNbId = nb.id }, label = { Text(nb.title) })
            }
          }
        }
        OutlinedTextField(value = pageNumText, onValueChange = { pageNumText = it },
          label = { Text("ページ番号（全${total}ページ）") }, singleLine = true,
          isError = number == null || number !in 1..total, modifier = Modifier.fillMaxWidth())
        if (targetImage != null && number != null && number in 1..total) {
          if (targetNbId == null) pageTitle(number-1)?.let { Text("しおり　$it") }
          val targetId = targetNbId ?: currentNotebookId
          androidx.compose.runtime.key(targetId, number) {
            val sample by androidx.compose.runtime.produceState<Pair<android.graphics.Bitmap?, String?>?>(null) {
              kotlinx.coroutines.delay(250)
              value = targetImage(targetId, number - 1)
            }
            if (targetNbId != null) sample?.second?.let { Text("しおり　$it") }
            sample?.first?.let { androidx.compose.foundation.Image(it.asImageBitmap(), "リンク先のページ", Modifier.fillMaxWidth().height(115.dp)) }
          }
        }
        OutlinedTextField(value = labelText, onValueChange = { labelText = it }, label = { Text("リンク表示名（任意）") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        Button(enabled = number != null && number in 1..total,
          onClick = {
            val finalIdx = (number ?: return@Button) - 1
            val nbTitle = allNotebooks.firstOrNull { it.id == targetNbId }?.title ?: "このノート"
            val lbl = labelText.ifBlank { if (targetNbId == null) "P.${finalIdx + 1}へ" else "$nbTitle P.${finalIdx + 1}" }
            onCreateLink(lbl, targetNbId, finalIdx, nbTitle)
            labelText = ""
          },
          modifier = Modifier.fillMaxWidth(),
        ) { Text("このページに双方向リンクを貼付") }

        if (currentPageLinks.isNotEmpty()) {
          HorizontalDivider()
          Text("このページのリンク (${currentPageLinks.size}件)", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
          currentPageLinks.forEach { link ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
              FilledTonalButton(onClick = { onJumpLink(link); onDismiss() }, modifier = Modifier.weight(1f)) {
                Text("↗ ${link.label}")
              }
              DeleteItem("リンク", link.id, link.label) { onDeleteLink(link.id) }
            }
          }
        }
      }
    },
    confirmButton = { TextButton(onClick = onDismiss) { Text("閉じる") } },
  )
}

/**
 * G-40: Google Calendar & Outlook Bidirectional Planner Integration dialog.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CalendarSyncDialog(
  hasPermission: Boolean,
  calendars: List<DeviceCalendarInfo>,
  todayEvents: List<CalendarAgendaEvent>,
  onRequestPermission: () -> Unit,
  onRefreshEvents: () -> Unit,
  onInsertAgendaIntoPage: (List<CalendarAgendaEvent>) -> Unit,
  onPushTaskToCalendar: (Long, String, Long, Int) -> Unit,
  onDismiss: () -> Unit,
) {
  var selectedCalId by remember(calendars) { mutableStateOf(calendars.firstOrNull()?.id ?: 0L) }
  val format = remember { java.time.format.DateTimeFormatter.ofPattern("uuuu/MM/dd HH:mm").withResolverStyle(java.time.format.ResolverStyle.STRICT) }
  var date by remember { mutableStateOf(java.time.LocalDateTime.now().plusHours(1).format(format)) }
  var duration by remember { mutableStateOf("60") }
  val start = runCatching { java.time.LocalDateTime.parse(date, format).atZone(java.time.ZoneId.systemDefault()) }.getOrNull()
  var exactEnd by remember { mutableStateOf(false) }
  var ending by remember { mutableStateOf("") }
  val end = runCatching { java.time.LocalDateTime.parse(ending, format).atZone(java.time.ZoneId.systemDefault()) }.getOrNull()
  val minutes = if (exactEnd) {
    if (start == null || end == null) null else java.time.Duration.between(start,end).toMinutes().takeIf { it in 1L..1440L }?.toInt()
  } else duration.toIntOrNull()?.takeIf { it in 1..1440 }
  var taskTitle by remember { mutableStateOf("") }

  LaunchedEffect(hasPermission) {
    if (hasPermission) onRefreshEvents()
  }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("📆 Google カレンダー / Outlook 双方向連携", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold) },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.verticalScroll(rememberScrollState())) {
        if (!hasPermission) {
          Text("Google カレンダー・Outlook 予定表を読み書きするためにカレンダー権限を許可してください。", style = MaterialTheme.typography.bodySmall)
          Button(onClick = onRequestPermission, modifier = Modifier.fillMaxWidth()) { Text("カレンダー権限を許可する") }
        } else {
          if (calendars.isEmpty()) {
            Text("端末に同期済みカレンダーが見つかりません。", style = MaterialTheme.typography.bodySmall)
          } else {
            Text("予定の登録先", style = MaterialTheme.typography.labelSmall)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
              calendars.forEach { cal ->
                FilterChip(
                  selected = selectedCalId == cal.id,
                  onClick = { selectedCalId = cal.id },
                  label = { Text("${cal.displayName} (${cal.providerLabel})") },
                )
              }
            }
          }
          if (todayEvents.isEmpty()) Text("今日の予定はありません。下から新しい予定を登録できます。")
          Text("本日の予定 (${todayEvents.size}件)", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
          Button(
            enabled = todayEvents.isNotEmpty(),
            onClick = { onInsertAgendaIntoPage(todayEvents); onDismiss() },
            modifier = Modifier.fillMaxWidth(),
          ) { Text("今日の予定・議事録枠をページへ挿入") }
          HorizontalDivider()
          Text("ノートのタスクをカレンダー予定へ登録", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
          OutlinedTextField(value = taskTitle, onValueChange = { taskTitle = it }, label = { Text("予定/締切タイトル") }, singleLine = true, modifier = Modifier.fillMaxWidth())
          val ctx=androidx.compose.ui.platform.LocalContext.current
          val stamp=start?.toInstant()?.toEpochMilli()
          val matches by androidx.compose.runtime.produceState<List<CalendarAgendaEvent>?>(null,stamp,selectedCalId,taskTitle,todayEvents) {
            value=null
            if(stamp!=null && taskTitle.isNotBlank()) {
              kotlinx.coroutines.delay(300)
              value=com.mynote.app.data.DeviceCalendarSyncManager.queryEventsForRange(ctx,stamp,stamp+60000L)
                .filter {it.calendarId==selectedCalId && it.startMillis==stamp && it.title.trim()==taskTitle.trim()}
            }
          }
          calendars.firstOrNull { it.id == selectedCalId }?.let { calendar ->
            OutlinedTextField(date, { date = it }, label = { Text("開始　年/月/日 時:分") }, singleLine = true, isError = start == null)
            SettingSwitch("終了日時を直接入力",exactEnd) {
              if (!exactEnd) ending = start?.plusMinutes(minutes?.toLong() ?: 60L)?.format(format).orEmpty()
              else if (minutes != null) duration = minutes.toString()
              exactEnd = !exactEnd
            }
            if (exactEnd) OutlinedTextField(ending,{ ending = it }, label = { Text("終了　年/月/日 時:分") }, singleLine = true,
              isError = minutes == null, supportingText = { if (minutes == null) Text("開始後24時間以内を指定してください") })
            else OutlinedTextField(duration, { duration = it }, label = { Text("長さ（1〜1440分）") }, singleLine = true, isError = minutes == null)
            matches?.firstOrNull()?.let { Text("登録済み　${(it.endMillis-it.startMillis)/60000}分 → 入力 ${minutes ?: "未定"}分。同じ開始日時とタイトルでは追加できません。") }
            if (start != null && minutes != null) Text("${calendar.displayName}　終了 ${start.plusMinutes(minutes.toLong()).format(format)}")
          }
          FilledTonalButton(
            enabled = matches?.isEmpty()==true && selectedCalId > 0L && taskTitle.isNotBlank() && minutes != null && start != null,
            onClick = { onPushTaskToCalendar(selectedCalId, taskTitle, start!!.toInstant().toEpochMilli(), minutes!!); taskTitle = "" },
            modifier = Modifier.fillMaxWidth(),
          ) { Text("この時間で登録") }
        }
      }
    },
    confirmButton = { TextButton(onClick = onDismiss) { Text("閉じる") } },
  )
}

/**
 * G-30 / G-31 / G-34 / G-37 / G-43: Pro Creative AI Studio & Document/CAD Exporter Hub.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProExportAndAiStudioDialog(
  formatsFirst: Boolean = false,
  isAiBusy: Boolean,
  onSketchToImage: (prompt: String) -> Unit,
  onGenerateEditableDiagram: (topic: String) -> Unit,
  onInsertAiHandwritingSummary: () -> Unit,
  onGenerateAiCoverArt: () -> Unit,
  onExportDocx: () -> Unit,
  onExportPptx: () -> Unit,
  onExportDxf: () -> Unit,
  onExportPsd: () -> Unit,
  onExportCleanSvg: () -> Unit,
  onDismiss: () -> Unit,
) {
  var prompt by remember { mutableStateOf("") }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("✨ AI 作図スタジオ ＆ 専門形式書出し", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold) },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.verticalScroll(rememberScrollState())) {
        var formats by remember { mutableStateOf(formatsFirst) }
        if(!formats) Text("生成時に通信します。画像化は表示ページと指示、作図は入力したテーマが対象です。")
        else Text("文書はWord、スライドはPowerPoint、作図はDXF・SVG、レイヤー付き画像はPSDを選んでください。")
        Row {
          TextButton({ formats = false }) { Text("AI作図") }
          TextButton({ formats = true }) { Text("ファイル形式") }
        }
        if (!formats) {
        Text("手書き・イラスト清書・編集可能図解", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
        OutlinedTextField(
          value = prompt,
          onValueChange = { prompt = it },
          label = { Text("図解テーマ / 清書プロンプト") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
          Button(enabled = !isAiBusy, onClick = { onSketchToImage(prompt); onDismiss() }) { Text("🎨 スケッチ清書") }
          FilledTonalButton(enabled = prompt.isNotBlank() && !isAiBusy, onClick = { onGenerateEditableDiagram(prompt); onDismiss() }) { Text("🧩 編集可能AI図解") }
          FilledTonalButton(enabled = !isAiBusy, onClick = { onInsertAiHandwritingSummary(); onDismiss() }) { Text("✍ 手書き風AI要約挿入") }
          OutlinedButton(enabled = !isAiBusy, onClick = { onGenerateAiCoverArt(); onDismiss() }) { Text("📕 内容連動AI表紙生成") }
        }
        } else {
        Text("Office・CAD・デザイン形式の書き出し", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
          FilledTonalButton(onClick = { onExportDocx(); onDismiss() }) { Text("Word (.docx)") }
          FilledTonalButton(onClick = { onExportPptx(); onDismiss() }) { Text("PowerPoint (.pptx)") }
          OutlinedButton(onClick = { onExportDxf(); onDismiss() }) { Text("CAD (.dxf)") }
          OutlinedButton(onClick = { onExportPsd(); onDismiss() }) { Text("レイヤーPSD (.psd)") }
          OutlinedButton(onClick = { onExportCleanSvg(); onDismiss() }) { Text("クリーンSVG (.svg)") }
        }
        }
      }
    },
    confirmButton = { TextButton(onClick = onDismiss) { Text("閉じる") } },
  )
}
