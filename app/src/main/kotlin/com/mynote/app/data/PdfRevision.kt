package com.mynote.app.data

import android.content.Context
import com.tom_roush.pdfbox.pdmodel.*
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.cos.COSName
import java.io.File
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

internal val PageObjects.replacements get()=pdfTextEdits+formAppearances

internal fun PDDocument.copyLeaf(source:PDPage):PDPage {
  val imported=importPage(source)
  // PDF resources and page boxes can live on an ancestor of the source page.
  source.resources?.let{imported.resources=it}
  imported.mediaBox=source.mediaBox
  imported.cropBox=source.cropBox
  imported.rotation=source.rotation
  return imported
}

internal fun revisionKey(file:File,index:Int,records:List<PdfDirectEditRecord>):String {
  val digest=java.security.MessageDigest.getInstance("SHA-256")
  digest.update(("v73|"+file.absolutePath+"|"+file.length()+"|"+file.lastModified()+"|"+index).toByteArray())
  records.forEach{digest.update(kotlinx.serialization.json.Json.encodeToString(PdfDirectEditRecord.serializer(),it).toByteArray())}
  return digest.digest().take(16).joinToString(""){"%02x".format(it)}
}

internal object PdfRevision {
  private val gate=Mutex()
  suspend fun build(ctx:Context,repo:NotebookRepository,book:String,page:PageMeta,source:File,
    records:List<PdfDirectEditRecord>):File?=withContext(Dispatchers.IO){
    val index=page.pdfPageIndex?:return@withContext null
    gate.withLock {
      ensureActive()
      val key=revisionKey(source,index,records)
      val file=PdfEditPreviewCache.previewFile(ctx,book,page.id+"_"+key)
      if(file.length()>0){
        file.setLastModified(System.currentTimeMillis())
        return@withLock file
      }
      val ok=PdfDirectTextEditor.buildSinglePagePreviewPdf(source,index,records,file,ctx,repo.getFontDir())
      if(ok && file.length()>0)file else null
    }
  }
}

internal fun fieldAppearances(fields:List<PdfFormFieldEntry>,values:Map<String,String>,page:PageMeta):List<PdfDirectEditRecord> =
  fields.mapNotNull { f->
    val name=f.fullyQualifiedName
    val value=values[name]?:return@mapNotNull null
    val rect=f.rectDp?:error("位置のない入力欄です")
    val size=minOf(16f,rect.height()*.72f,rect.width()/value.length.coerceAtLeast(1))
    val label=if(f.kind==PdfFormFieldKind.CHECKBOX) {if(value=="true")"X" else ""} else value
    require(size>=6 || label.isBlank() || f.kind==PdfFormFieldKind.CHECKBOX){"「${f.label}」の文字数を減らしてください"}
    PdfDirectEditRecord(id="field:"+name,blockId="field:"+name,originalText=f.currentValue,newText=label,
      origLeftPt=rect.left,origTopPt=rect.top,origRightPt=rect.right,origBottomPt=rect.bottom,
      boxLeftPt=rect.left,boxTopPt=rect.top,boxWidthPt=rect.width(),fontSizePt=size.coerceAtLeast(6f),
      baseFontName="NotoSansJP",pageWidthPt=page.effectiveWidthDp,pageHeightPt=page.effectiveHeightDp)
  }

internal fun PdfDirectEditRecord.toPoints(box:PDRectangle):PdfDirectEditRecord {
  if(!blockId.startsWith("field:"))return this
  val sx=box.width/pageWidthPt;val sy=box.height/pageHeightPt
  return copy(origLeftPt=origLeftPt*sx,origRightPt=origRightPt*sx,origTopPt=origTopPt*sy,origBottomPt=origBottomPt*sy,
    boxLeftPt=boxLeftPt*sx,boxTopPt=boxTopPt*sy,boxWidthPt=boxWidthPt*sx,fontSizePt=fontSizePt*sy,
    pageWidthPt=box.width,pageHeightPt=box.height)
}
