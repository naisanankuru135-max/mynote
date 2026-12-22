package com.mynote.app.ui.editor

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.dp
import com.mynote.app.data.*

internal fun pagesForMargins(choice:Int,current:Int,input:String,count:Int):Set<Int> = when(choice){
  0->setOf(current)
  1,2->(0 until count).filter{it%2==choice-1}.toSet()
  3->(0 until count).toSet()
  else->pageSelection(input,count).orEmpty().map{it-1}.toSet()
}

@Composable internal fun MarginScope(st:EditorUiState,vm:EditorViewModel,close:()->Unit){
  val page=st.currentPage?:return
  var scope by rememberSaveable{mutableIntStateOf(0)}
  var input by rememberSaveable{mutableStateOf((st.currentPageIndex+1).toString())}
  val targets=remember(scope,input,st.pages){pagesForMargins(scope,st.currentPageIndex,input,st.pages.size)}
  var left by rememberSaveable{mutableFloatStateOf(page.margin.leftDp)}
  var top by rememberSaveable{mutableFloatStateOf(page.margin.topDp)}
  var right by rememberSaveable{mutableFloatStateOf(page.margin.rightDp)}
  var bottom by rememberSaveable{mutableFloatStateOf(page.margin.bottomDp)}
  AlertDialog(close,title={Text("書き込み用の余白")},text={
    Column(Modifier.verticalScroll(rememberScrollState())){
      Row(Modifier.horizontalScroll(rememberScrollState())){
        listOf("現在","奇数","偶数","全ページ","番号指定").forEachIndexed{i,n->FilterChip(scope==i,{scope=i},{Text(n)})}
      }
      if(scope==4)OutlinedTextField(input,{input=it},label={Text("例　1,3-5")},isError=targets.isEmpty())
      Text("ノートの番号で ${targets.size} 枚 · 左・上を変えると筆跡も移動します")
      @Composable fun side(name:String,value:Float,set:(Float)->Unit){
        Text(name+" "+value.toInt()+" dp")
        Slider(value.coerceAtLeast(0f),set,valueRange=0f..400f,steps=39)
      }
      side("左",left){left=it};side("右",right){right=it}
      side("上",top){top=it};side("下",bottom){bottom=it}
      TextButton({left=220f;right=0f}){Text("左にメモ欄を作る")}
    }
  },confirmButton={TextButton({close();vm.applyMargins(targets,PageMargin(left,top,right,bottom))},enabled=targets.isNotEmpty()){Text("${targets.size}枚に適用")}},
    dismissButton={TextButton(close){Text("キャンセル")}})
}

@Composable internal fun PdfControls(st:EditorUiState,vm:EditorViewModel,insert:()->Unit,pages:()->Unit,
  notes:()->Unit,save:()->Unit,margin:()->Unit,images:()->Unit) {
  var review by rememberSaveable(st.currentPage?.id){mutableStateOf(false)}
  val edits=st.pageObjects.pdfTextEdits
  val image=st.pageObjects.images.firstOrNull{it.id==st.selectedObjectId}
  val session=st.activePdfEditSession
  Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),verticalAlignment=androidx.compose.ui.Alignment.CenterVertically) {
    if(st.pdfAccess !in listOf(PdfAccess.READY,PdfAccess.LOADING))TextButton({vm.inspectCurrentPdf(true)}){Text("再試行")}
    if(image!=null)TextButton({vm.openImageCrop(image.id)}){Text("選択画像を切り抜く")}
    TextButton({review=true}){Text(if(session==null)"変更一覧（${edits.size}）" else "変更前と比較")}
    TextButton(insert){Text("画像を追加")}
    TextButton(images){Text("原稿の画像を差し替え")}
    TextButton(pages){Text("ページ整理")}
    TextButton(notes){Text("注釈")}
    TextButton(margin){Text("余白")}
    TextButton(save){Text("コピーを保存")}
  }
  if(review) AlertDialog({review=false},title={Text("このページの本文変更")},text={
    Column(Modifier.verticalScroll(rememberScrollState())){
      Text("元の書体にない文字は別のフォントに置き換わります。原本の画像や縦書きは直接修正できません。")
      if(session!=null){
        Text("修正前 · "+session.paragraph.baseFontName)
        Text(session.paragraph.text)
        Text("入力中")
        Text(session.draftText,color=MaterialTheme.colorScheme.primary)
        if(session.hasCollisionWarning || session.draftText.length>session.paragraph.text.length)
          Text("行の折り返しや重なりを確認してください",color=MaterialTheme.colorScheme.error)
      }
      if(edits.isEmpty() && session==null)Text("まだ変更はありません。本文の枠をタップして修正します。")
      edits.forEach{record->
        HorizontalDivider()
        Text("変更前　"+record.originalText)
        Text("変更後　"+record.newText)
        TextButton({review=false;vm.undoPdfBlock(record.blockId)},enabled=session==null&&!st.isRebuildingPdfPreview){Text("この変更を取り消す")}
      }
    }
  },confirmButton={TextButton({review=false}){Text("閉じる")}})
}

@Composable internal fun PdfImageDialog(repo:NotebookRepository,id:String,page:PageMeta,vm:EditorViewModel,close:()->Unit){
  val ctx=androidx.compose.ui.platform.LocalContext.current
  var selected by rememberSaveable(page.id){mutableStateOf("")}
  var message by remember(page.id){mutableStateOf("画像を確認しています…")}
  val choices by produceState<List<Pair<String,android.graphics.Bitmap>>>(emptyList(),page.leafKey){
    try{
      value=imageChoices(repo.originalPdf(id,page),checkNotNull(page.pdfPageIndex))
      message=if(value.isEmpty())"差し替え可能な画像がありません。画像を追加して重ねることもできます。"
        else "原稿の画像を選択してください。同じ画像の使用箇所をこのページ内でまとめて変更し、直後にコピーを挿入します。手書きと本文の修正は元ページに残ります。"
    }catch(c:kotlinx.coroutines.CancellationException){throw c}
    catch(_:Exception){message="保護設定または原稿を確認してください"}
    catch(_:OutOfMemoryError){message="画像が大きすぎます。画像追加をお試しください"}
  }
  val picker=androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.GetContent()){uri->
    if(uri!=null && selected.isNotBlank()){vm.replacePdfImage(ctx,page,selected,uri);close()}
  }
  AlertDialog(close,title={Text("差し替えたコピーを作成")},text={Column(Modifier.verticalScroll(rememberScrollState())){
    Text(message)
    choices.forEach{(name,bmp)->TextButton({selected=name;picker.launch("image/*")}){
      Image(bmp.asImageBitmap(),name,Modifier.size(72.dp));Text(name)
    }}
  }},confirmButton={TextButton(close){Text("閉じる")}})
}
