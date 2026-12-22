package com.mynote.app.ui.editor

import androidx.compose.runtime.*
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.text.*
import androidx.compose.ui.text.input.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.graphics.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.*
import androidx.compose.foundation.*
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.material3.*
import com.mynote.app.data.*

@Composable
internal fun FlowEditor(source:List<DocumentBlock>,vm:EditorViewModel,title:String,ink:()->Unit,
    export:()->Unit,office:(String)->Unit,markdown:()->Unit,legacy:@Composable (Modifier)->Unit){
  var old by rememberSaveable {mutableStateOf(false)}
  var draft by remember(vm){mutableStateOf(source)}
  // A lifecycle collector can still be emitting a previous value after the next IME event.
  LaunchedEffect(source,old){
    if(source==vm.uiState.value.documentBlocks && draft!=source)draft=source
  }
  val blocks=remember(draft){draft.ifEmpty{listOf(DocumentBlock())}}
  val body=remember(blocks){blocks.flowText()}
  var cursor by rememberSaveable { mutableIntStateOf(0) }
  var field by remember(vm){mutableStateOf(TextFieldValue(body,TextRange(cursor.coerceIn(0,body.length))))}
  LaunchedEffect(body,old){
    if(field.text!=body && body==vm.uiState.value.documentBlocks.flowText())field=TextFieldValue(body,TextRange(cursor.coerceIn(0,body.length)))
  }
  var last by remember{mutableLongStateOf(0L)}
  var composing by remember{mutableStateOf(false)}
  val history=vm.flowHistory
  var undoReady by remember(vm){mutableStateOf(history.canUndo)}
  var redoReady by remember(vm){mutableStateOf(history.canRedo)}
  var revision by remember{mutableIntStateOf(0)}
  fun commit(next:List<DocumentBlock>){
    draft=next
    vm.reviseDocument(next)
    undoReady=history.canUndo
    redoReady=history.canRedo
  }
  var preview by remember{mutableStateOf(false)}
  var outline by remember{mutableStateOf(false)}
  var ruby by remember{mutableStateOf<String?>(null)}
  var pen by rememberSaveable{mutableIntStateOf(0)}
  val selection=field.selection
  val (index,start)=blockAt(blocks,selection.min)
  val active=blocks[index]
  val scroll=rememberScrollState()
  val scope=rememberCoroutineScope()
  var layout by remember{mutableStateOf<TextLayoutResult?>(null)}
  fun applyEdit(next:List<DocumentBlock>,record:Boolean=true,pos:Int=selection.end){
    if(record)history.recordBeforeEdit(blocks)
    last=0
    val text=next.flowText()
    cursor=pos.coerceIn(0,text.length)
    field=TextFieldValue(text,TextRange(cursor))
    commit(next)
  }
  fun replace(b:DocumentBlock)=applyEdit(blocks.toMutableList().apply{set(index,b)})
  fun undo(redo:Boolean){
    val current=vm.uiState.value.documentBlocks
    val next=if(redo)history.redo(current) else history.undo(current)
    if(next!=null){
      composing=false
      revision++
      applyEdit(next,false)
    }
  }
  fun style(name:String,reading:String=""){
    var offset=0
    applyEdit(blocks.map{ b->
      val left=maxOf(0,selection.min-offset)
      val right=minOf(b.text.length,selection.max-offset)
      offset+=b.editableText().length+1
      if(left>=right || b.type==DocumentBlockType.TABLE)b else {
        val range=DocRange(left,right,name,reading)
        b.copy(ranges=if(range in b.ranges)b.ranges-range else b.ranges+range)
      }
    })
  }
  val pending=blocks.sumOf{b->b.annotations.count{it.pending}}
  Column(Modifier.fillMaxSize().imePadding()){
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())){
      TextButton({old=!old;pen=0;vm.flushPendingPersistence()}){Text(if(old)"本文に戻る" else "ブロック・表")}
      TextButton({vm.flushPendingPersistence();ink()},Modifier.testTag("flowInk")){Text("手書きページ")}
      if(!old){
        TextButton({undo(false)},Modifier.testTag("flowUndo"),enabled=undoReady){Text("元に戻す")}
        TextButton({undo(true)},Modifier.testTag("flowRedo"),enabled=redoReady){Text("やり直す")}
        TextButton({preview=true}){Text("印刷見本")}
        TextButton({outline=true}){Text("目次")}
      }
      TextButton(export){Text("書き出す")}
      TextButton({office("docx")}){Text("Word")}
      TextButton({office("pptx")}){Text("PowerPoint")}
      TextButton(markdown){Text("Markdown")}
    }
    if(old){legacy(Modifier.weight(1f).fillMaxWidth());return@Column}
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())){
      TextButton({pen=(pen+1)%3}){Text(listOf("添削ペン","文字に追従中","紙に固定中")[pen])}
      if(pending>0)TextButton({
        val marks=blocks.flatMap{b->b.annotations.filter{it.pending}}
        applyEdit(blocks.mapIndexed{i,b->b.copy(annotations=b.annotations.filterNot{it.pending}+
          if(index==i)marks.map{it.copy(anchor=selection.min-start,pending=false)} else emptyList())})
      }){Text("保留 $pending 本をカーソルへ")}
      TextButton({style("bold")},enabled=!selection.collapsed){Text("太字")}
      TextButton({style("marker")},enabled=!selection.collapsed){Text("マーカー")}
      TextButton({ruby=""},enabled=!selection.collapsed){Text("読み")}
      DocumentBlockType.entries.filter{it!=DocumentBlockType.TABLE}.forEach { t->
        FilterChip(active.type==t,{replace(active.copy(type=t))},{Text(t.displayName)},enabled=active.type!=DocumentBlockType.TABLE)
      }
      if(active.type==DocumentBlockType.CHECKLIST)TextButton({replace(active.copy(checked=!active.checked))}){Text(if(active.checked)"☑ 完了" else "☐ 未完了")}
      TextButton({applyEdit(blocks.toMutableList().apply{add(index+1,DocumentBlock(type=DocumentBlockType.TABLE,tableRows=listOf(listOf("項目","内容"),listOf("",""))))});old=true}){Text("表を追加")}
      TextButton({replace(active.copy(breakBefore=!active.breakBefore))}){Text(if(active.breakBefore)"改ページ解除" else "改ページ")}
      TextButton({replace(active.copy(lineSpace=if(active.lineSpace>=2f)1f else active.lineSpace+.25f))}){Text("行間 ${active.lineSpace}")}
      TextButton({val m=when(blocks.first().paperMargin){48->72;72->24;else->48};applyEdit(blocks.map{it.copy(paperMargin=m)})}){Text("印刷余白 ${blocks.first().paperMargin}pt")}
    }
    if(pen!=0)Text("線を引いて添削 · 左上のモードを切り替えて入力に戻ります",style=MaterialTheme.typography.labelSmall)
    if(active.type==DocumentBlockType.TABLE)Text("表のセル編集は「ブロック・表」で行えます")
    val lineColor=MaterialTheme.colorScheme.onSurface
    val transform=remember(blocks){VisualTransformation{ value->
      val styled=buildAnnotatedString{
        append(value)
        var at=0
        blocks.forEach { b->
          val end=(at+b.editableText().length).coerceAtMost(length)
          if(end>at){
            if(b.type in listOf(DocumentBlockType.HEADING_1,DocumentBlockType.HEADING_2))
              addStyle(SpanStyle(fontWeight=FontWeight.Bold,fontSize=if(b.type==DocumentBlockType.HEADING_1)24.sp else 20.sp),at,end)
            addStyle(ParagraphStyle(lineHeight=(20*b.lineSpace).sp),at,end)
            b.ranges.forEach { r->
              if(r.from>=0 && r.end>r.from && r.end<=end-at)addStyle(when(r.style){
                "bold"->SpanStyle(fontWeight=FontWeight.Bold)
                "marker"->SpanStyle(background=Color(0x66e9c334))
                else->SpanStyle(textDecoration=androidx.compose.ui.text.style.TextDecoration.Underline)
              },at+r.from,at+r.end)
            }
          }
          at=end+1
        }
      }
      TransformedText(styled,OffsetMapping.Identity)
    }}
    var trail by remember {mutableStateOf(emptyList<Offset>())}
    Box(Modifier.weight(1f).fillMaxWidth().verticalScroll(scroll,enabled=pen==0).padding(horizontal=26.dp,vertical=12.dp)){
      if(body.isEmpty())Text("ここから本文を入力",color=lineColor.copy(alpha=.45f))
      val focus=remember{FocusRequester()}
      key(revision){
        LaunchedEffect(Unit){if(revision>0 && pen==0)focus.requestFocus()}
        BasicTextField(field,{next->
        if(field.text!=next.text){
          val latest=vm.uiState.value.documentBlocks
          if(latest.flowText()!=field.text)return@BasicTextField
          val time=android.os.SystemClock.elapsedRealtime()
          val single=kotlin.math.abs(next.text.length-field.text.length)==1
          if(!composing && (last==0L || time-last>750 || !single || next.composition!=null))history.recordBeforeEdit(latest)
          last=if(single && next.composition==null)time else 0L
          commit(reviseFlow(latest,next.text))
        } else if(field.selection!=next.selection || composing)last=0
        composing=next.composition!=null
        cursor=next.selection.end
        field=next
      },Modifier.testTag("flowBody").focusRequester(focus).fillMaxWidth().heightIn(min=240.dp).onPreviewKeyEvent{ event->
        if(event.type==KeyEventType.KeyDown && event.isCtrlPressed && event.key in listOf(Key.Z,Key.Y) && !composing){
          undo(event.key==Key.Y||event.isShiftPressed);true
        }else false
      },readOnly=pen!=0,textStyle=MaterialTheme.typography.bodyLarge.copy(color=lineColor),cursorBrush=SolidColor(MaterialTheme.colorScheme.primary),
        visualTransformation=transform,onTextLayout={layout=it}) }
      val unit=with(androidx.compose.ui.platform.LocalDensity.current){16.sp.toPx()}
      val input=if(pen==0)Modifier else Modifier.pointerInput(pen,blocks){
        detectDragGestures(onDragStart={trail=listOf(it)},onDragCancel={trail=emptyList()},onDragEnd={
          val result=layout
          if(result!=null && trail.size>1){
            val pos=if(pen==2)0 else result.getOffsetForPosition(trail.first())
            val (k,base)=blockAt(blocks,pos)
            val origin=if(pen==2)Offset.Zero else result.getCursorRect(pos).topLeft
            val mark=DocMark(if(pen==2)-1 else pos-base,trail.map{NormalizedPoint((it.x-origin.x)/unit,(it.y-origin.y)/unit)})
            applyEdit(blocks.mapIndexed{i,b->if(i==k)b.copy(annotations=b.annotations+mark) else b})
          }
          trail=emptyList()
        }){change,_->change.consume();trail=trail+change.position}
      }
      Canvas(Modifier.matchParentSize().then(input)){
        val l=layout?:return@Canvas
        var at=0
        val red=Color(0xffce4444)
        blocks.forEach{b->
          if(at<=l.layoutInput.text.length){
            val point=l.getCursorRect(at).topLeft
            if(b.breakBefore)drawLine(Color.Gray,point,Offset(size.width,point.y))
            if(b.type==DocumentBlockType.BULLET||b.type==DocumentBlockType.CHECKLIST)
              drawCircle(if(b.checked)red else lineColor,4.dp.toPx(),point+Offset(-12.dp.toPx(),unit*.7f))
            b.annotations.filterNot{it.pending}.forEach{mark->
              val p=if(mark.anchor<0)Offset.Zero else l.getCursorRect((at+mark.anchor).coerceAtMost(l.layoutInput.text.length)).topLeft
              mark.points.zipWithNext{a,c->drawLine(red,p+Offset(a.x*unit,a.y*unit),p+Offset(c.x*unit,c.y*unit),2.dp.toPx())}
            }
          }
          at+=b.editableText().length+1
        }
        trail.zipWithNext{a,b->drawLine(red,a,b,2.dp.toPx())}
      }
    }
  }
  ruby?.let{value->AlertDialog({ruby=null},title={Text("読みを印刷時に添える")},text={OutlinedTextField(value,{ruby=it})},
    confirmButton={TextButton({style("ruby",value);ruby=null},enabled=value.isNotBlank()){Text("適用")}})}
  if(outline)AlertDialog({outline=false},title={Text("目次")},text={Column(Modifier.verticalScroll(rememberScrollState())){
    val headings=blocks.filter{it.type in listOf(DocumentBlockType.HEADING_1,DocumentBlockType.HEADING_2)}
    if(headings.isEmpty())Text("段落に見出しを設定すると、ここに並びます。")
    headings.forEachIndexed{i,b-> TextButton({
      val at=blocks.takeWhile{it.id!=b.id}.sumOf{it.editableText().length+1}
      cursor=at;field=TextFieldValue(body,TextRange(at));outline=false
      layout?.let{result->scope.launch{scroll.animateScrollTo(result.getCursorRect(at.coerceAtMost(result.layoutInput.text.length)).top.toInt())}}
    }){Text("${i+1}　"+b.text)} }
  }},confirmButton={TextButton({outline=false}){Text("閉じる")}})
  if(preview)PrintPreview(title,blocks){preview=false}
}

@Composable private fun PrintPreview(title:String,blocks:List<DocumentBlock>,dismiss:()->Unit){
  val ctx=androidx.compose.ui.platform.LocalContext.current
  var number by remember{mutableIntStateOf(0)}
  var count by remember{mutableIntStateOf(0)}
  var error by remember{mutableStateOf(false)}
  val file=remember{java.io.File(ctx.cacheDir,"print_${java.util.UUID.randomUUID()}.pdf")}
  DisposableEffect(file){onDispose{file.delete()}}
  LaunchedEffect(file){
    try{count=withContext(Dispatchers.IO){
      val pdf=android.graphics.pdf.PdfDocument()
      try{
        val total=printBody(pdf,title,blocks)
        file.outputStream().use{pdf.writeTo(it)}
        total
      }finally{pdf.close()}
    }}catch(c:kotlinx.coroutines.CancellationException){file.delete();throw c}
    catch(_:Exception){error=true}
    catch(_:OutOfMemoryError){error=true}
  }
  val image by produceState<android.graphics.Bitmap?>(null,number,count){
    value=null
    if(count>0)try{value=PdfHelper.renderPdfPageBitmap(file,number,900,0)}catch(_:Exception){error=true}
  }
  AlertDialog(dismiss,title={Text("本文の印刷見本")},text={
    Column{
      Text("手書きページは本文の後に出力します。")
      if(error)Text("見本を開けません。空き容量を確認してください。")
      else image?.let{Image(it.asImageBitmap(),"本文",Modifier.fillMaxWidth().weight(1f,false))}?:LinearProgressIndicator()
      Row{
        TextButton({number--},enabled=number>0){Text("前へ")}
        Text(if(count>0)"${number+1} / $count" else "準備中")
        TextButton({number++},enabled=number+1<count){Text("次へ")}
      }
    }
  },confirmButton={TextButton(dismiss){Text("閉じる")}})
}

@Composable internal fun OfficeCheck(target:String,blocks:List<DocumentBlock>,close:()->Unit,backup:()->Unit,save:()->Unit){
  AlertDialog(close,title={Text(if(target=="docx")"Wordに保存" else "PowerPointに保存")},text={
    Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(10.dp)){
      Text("本文 ${blocks.size}段落 · 表 ${blocks.count{it.type==DocumentBlockType.TABLE}}件")
      Text(if(target=="docx")"見出し・本文・箇条書き・表は編集できます。チェックは記号になります。" else
        "本文は編集可能なテキストにし、長文は続きのスライドに分けます。表は文字列になります。")
      Text("手書きページや写真はページ画像になります。ルビ、添削線、内部リンクや一部の書式は引き継がれません。元のノートは残ります。")
      OutlinedButton(backup){Text("先に元のノートをバックアップ")}
    }
  },confirmButton={Button(save){Text("保存先を選ぶ")}},dismissButton={TextButton(close){Text("戻る")}})
}
