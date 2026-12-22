package com.mynote.app.ui.editor

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.mynote.app.data.*

internal fun studyPairs(pages:List<PageMeta>,left:Boolean):List<PageMeta> {
  val sources=pages.filter{it.pdfPageIndex!=null}
  val notes=pages.filter{it.memoFor!=null && it.pdfPageIndex==null}.associateBy{it.memoFor}
  val paired=sources.flatMap { p ->
    val memo=notes[p.id] ?: PageMeta(widthDp=p.effectiveWidthDp,heightDp=p.effectiveHeightDp,
      templateOverride=PaperTemplate.RULED,memoFor=p.id)
    if(left) listOf(memo,p) else listOf(p,memo)
  }
  val used=paired.mapTo(hashSetOf()){it.id}
  return paired+pages.filterNot{it.id in used}
}

@Composable internal fun StudyPages(state:EditorUiState,vm:EditorViewModel,export:(Set<String>)->Unit,close:()->Unit) {
  val pages=state.pages
  val originals=remember(pages){pages.filter{it.pdfPageIndex!=null}}
  var parity by rememberSaveable {mutableIntStateOf(0)}
  val active=state.currentPage
  val id=active?.memoFor ?: active?.id
  val src=originals.firstOrNull{it.id==id}
  val note=pages.firstOrNull{it.memoFor==id}
  val ids=originals.mapTo(hashSetOf()){it.id}
  val memos=pages.filter{it.memoFor in ids}
  val pos=originals.indexOf(src)
  val eligible=originals.indices.filter{parity==0 || it%2==parity-1}
  fun turn(i:Int) {
    val p=originals[i]
    vm.selectPage(pages.indexOfFirst{it.id==p.id})
    close()
  }
  AlertDialog(close,title={Text("教材＋メモ")},text={
    Column(Modifier.verticalScroll(rememberScrollState())) {
      Text("原稿 ${ids.size}枚 ・ メモ ${memos.size}枚")
      Text("原稿と専用の横罫メモを先頭から対に並べ、残りのページを後ろに移します。作成済みメモは再利用し、元のPDFは変更しません。")
      Row(Modifier.horizontalScroll(rememberScrollState())) {
        for(left in listOf(false,true)) TextButton({vm.prepareStudy(left);close()}){ Text(if(left)"左にメモ" else "右にメモ") }
      }
      if(src!=null && note!=null){
        TextButton({vm.setPageLayoutMode(PageLayoutMode.SINGLE);vm.selectPage(pages.indexOf(if(active==src)note else src));close()}){
          Text(if(active==src)"メモだけ開く" else "原稿だけ開く")
        }
        if(active==src) {
          var quote by rememberSaveable(src.id){ mutableStateOf("") }
          var selected by remember(src.id){mutableStateOf<ExtractedPdfParagraph?>(null)}
          var pick by remember(src.id){mutableStateOf(false)}
          TextButton({pick=!pick}){Text(if(pick)"段落選択を閉じる" else "原稿の段落から選択")}
          if(pick) {
            val entries by produceState<List<ExtractedPdfParagraph>?>(null,src.id){value=vm.studyText(src)}
            if(entries==null) LinearProgressIndicator(Modifier.fillMaxWidth())
            else if(entries.isNullOrEmpty())Text("選択できる文字がありません。投げ縄で囲むか文章を貼り付けてください。")
            else androidx.compose.foundation.lazy.LazyColumn(Modifier.height(156.dp)){
              items(entries.orEmpty().size){i->
                val p=entries.orEmpty()[i]
                TextButton({selected=p;quote=p.text;pick=false}){Text(p.text.take(128),maxLines=3)}
              }
            }
          }
          OutlinedTextField(quote,{quote=it;if(it.isBlank())selected=null},label={Text("引用する文章を貼り付け")},maxLines=4)
          TextButton({vm.quoteStudy(note,quote,selected);close()},enabled=quote.isNotBlank()||state.selectedStrokeBoundsWorld!=null){
            Text(if(quote.isBlank())"投げ縄の範囲を引用" else "出典付きでメモへ引用")
          }
        }
      }
      HorizontalDivider()
      Text("原稿の送り方")
      Row(Modifier.horizontalScroll(rememberScrollState())){
        listOf("すべて","奇数","偶数").forEachIndexed{i,name->FilterChip(parity==i,{parity=i},{Text(name)})}
      }
      Row {
        val prev=eligible.lastOrNull{it<pos}
        val next=eligible.firstOrNull{it>pos}
        TextButton({prev?.let(::turn)},enabled=prev!=null){Text("前の原稿")}
        TextButton({next?.let(::turn)},enabled=next!=null){Text("次の原稿")}
      }
      Text("PDFに書き出す")
      Row(Modifier.horizontalScroll(rememberScrollState())) {
        val notes=memos.mapTo(hashSetOf()){it.id}
        for((label,set) in listOf("原稿" to ids,"メモ" to notes,"対で出力" to (ids+notes)))
          TextButton({close();export(set)},enabled=set.isNotEmpty()&&(label!="対で出力"||notes.isNotEmpty())){Text(label)}
      }
    }
  },confirmButton={TextButton(close){Text("閉じる")}})
}

internal fun quoteRect(page:PageMeta,values:List<Float>):androidx.compose.ui.geometry.Rect? {
  if(values.size!=5 || values.any{!it.isFinite()})return null
  var x1=values[0];var y1=values[1];var x2=values[2];var y2=values[3]
  repeat(Math.floorMod(page.rotationDegrees-values[4].toInt(),360)/90) {
    val left=1-y2;val top=x1
    y2=x2;x2=1-y1
    x1=left;y1=top
  }
  return androidx.compose.ui.geometry.Rect(x1*page.effectiveWidthDp,y1*page.effectiveHeightDp,
    x2*page.effectiveWidthDp,y2*page.effectiveHeightDp)
}
