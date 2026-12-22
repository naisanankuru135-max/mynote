package com.mynote.app.ui.editor

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.*
import androidx.compose.ui.unit.dp
import androidx.compose.ui.semantics.*

@Composable
internal fun EditorModes(page: String, pdf: Boolean, tool: EditorTool, select: (EditorTool)->Unit,
  write: (String)->Unit, sign: ()->Unit, last: Boolean, append: ()->Unit, study:(()->Unit)?=null,pdfHint:String="修正する文字をタップ") {
  val drafts = rememberSaveableStateHolder()
  drafts.SaveableStateProvider(page) {
    var text by rememberSaveable { mutableStateOf("") }
    var typing by rememberSaveable { mutableStateOf(false) }
    val focus = remember { FocusRequester() }
    Surface(shape=MaterialTheme.shapes.large,tonalElevation=2.dp) {
      Column {
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal=6.dp)) {
          @Composable fun mode(label:String,active:Boolean,click:()->Unit) {
            val target=Modifier.heightIn(min=48.dp).semantics {selected=active}
            if(active) FilledTonalButton(click,modifier=target) { Text(label) }
            else TextButton(click,modifier=target) { Text(label) }
          }
          mode("手書き",!typing && tool==EditorTool.PEN) { typing=false; select(EditorTool.PEN) }
          mode(if(text.isEmpty()) "文章" else "文章 •",typing) {
            typing=true
            select(EditorTool.PAN)
          }
          if(pdf) mode("PDF編集",tool==EditorTool.PDF_TEXT_EDIT) {
            typing=false
            select(EditorTool.PDF_TEXT_EDIT)
          }
          if(study!=null) TextButton(study){Text("教材＋メモ")}
          if(last && !typing && tool!=EditorTool.PDF_TEXT_EDIT) TextButton(append){Text("次の用紙")}
        }
        if(typing && tool==EditorTool.PAN) {
          Row(Modifier.widthIn(max=520.dp).padding(horizontal=8.dp)) {
            OutlinedTextField(text,{text=it},Modifier.weight(1f).focusRequester(focus),
              placeholder={Text("ここに入力")},maxLines=4)
            TextButton({write(text); text=""; typing=false; select(EditorTool.PEN)},enabled=text.isNotBlank()) {Text("配置")}
          }
          LaunchedEffect(page){ focus.requestFocus() }
        }
        if(pdf && tool==EditorTool.PDF_TEXT_EDIT) {
          Row(Modifier.horizontalScroll(rememberScrollState()),verticalAlignment=androidx.compose.ui.Alignment.CenterVertically) {
            Text("　"+pdfHint,style=MaterialTheme.typography.labelSmall)
            TextButton({typing=true; select(EditorTool.PAN)}) {Text("書き足す")}
            TextButton(sign){Text("記入・署名")}
          }
        }
      }
    }
    LaunchedEffect(tool) { if(tool!=EditorTool.PAN) typing=false }
  }
}
