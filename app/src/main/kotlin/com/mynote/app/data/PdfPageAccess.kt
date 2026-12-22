package com.mynote.app.data

import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.graphics.image.PDImageXObject
import java.io.File
import kotlinx.coroutines.*

internal data class PdfLeafKey(val id:String,val source:String?,val number:Int?,val angle:Int)
internal val PageMeta.leafKey get()=PdfLeafKey(id,pdfSourceFileName,pdfPageIndex,rotationDegrees)
internal fun NotebookRepository.originalPdf(book:String,page:PageMeta):File =
  page.pdfSourceFileName?.takeIf{it.isNotBlank()}?.let{getPdfSourceFile(book,it)} ?: getPdfFile(book)

enum class PdfAccess(val message:String){
  NONE("用紙のみ · 文章で書き足せます"), LOADING("文字を確認中…"), READY("枠をタップして修正"),
  SCAN("画像の原稿 · 文章で書き足せます"), EMPTY("文字なし · 文章で書き足せます"),
  MISSING("元のPDFがありません。保存先を確認してください"), LOCKED("保護されたPDF · 本文の変更不可"),
  ROTATED("回転ページ · 文章で追記できます"), VERTICAL("縦書きの可能性 · 文章で追記できます"),
  FAILED("文字を取得できません。再試行か文章で追記してください")
}
internal data class PageProbe(val status:PdfAccess,val blocks:List<ExtractedPdfParagraph> = emptyList())
internal suspend fun probePdf(file:File,page:PageMeta):PageProbe=withContext(Dispatchers.IO){
  val index=page.pdfPageIndex?:return@withContext PageProbe(PdfAccess.NONE)
  if(!file.isFile)return@withContext PageProbe(PdfAccess.MISSING)
  try {
    PDDocument.load(file).use {doc->
      if(index !in 0 until doc.numberOfPages)return@use PageProbe(PdfAccess.MISSING)
      if(!doc.currentAccessPermission.canModify() || !doc.currentAccessPermission.canExtractContent())return@use PageProbe(PdfAccess.LOCKED)
      val leaf=doc.getPage(index)
      if(page.rotationDegrees%360!=0 || leaf.rotation%360!=0)return@use PageProbe(PdfAccess.ROTATED)
      ensureActive()
      val job=currentCoroutineContext()
      val blocks=PdfDirectTextEditor.extractParagraphsFromDoc(doc,index){job.ensureActive()}
      ensureActive()
      if(blocks.isEmpty()){
        val res=leaf.resources
        val image=res!=null && res.xObjectNames.any{res.getXObject(it) is PDImageXObject}
        return@use PageProbe(if(image)PdfAccess.SCAN else PdfAccess.EMPTY)
      }
      val vertical=blocks.count{it.text.length>=3 && it.bottomPt-it.topPt>3*(it.rightPt-it.leftPt)}*2>blocks.size
      if(vertical)PageProbe(PdfAccess.VERTICAL) else PageProbe(PdfAccess.READY,blocks)
    }
  }catch(c:CancellationException){throw c}
  catch(_:com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException){PageProbe(PdfAccess.LOCKED)}
  catch(_:SecurityException){PageProbe(PdfAccess.LOCKED)}
  catch(_:Exception){PageProbe(PdfAccess.FAILED)}
  catch(_:OutOfMemoryError){PageProbe(PdfAccess.FAILED)}
}

internal fun keepNearbyBlocks(pages:List<PageMeta>,center:Int,old:Map<String,List<ExtractedPdfParagraph>>,
  current:List<ExtractedPdfParagraph>):Map<String,List<ExtractedPdfParagraph>> = buildMap {
  var budget=300000
  for(distance in listOf(0,-1,1,-2,2)){
    val p=pages.getOrNull(center+distance)?:continue
    val list=if(distance==0)current else old[p.id]?:continue
    val cost=list.sumOf{it.text.length+80}
    if(list.isNotEmpty() && (cost<=budget || distance==0)){put(p.id,list);budget-=cost}
  }
}
