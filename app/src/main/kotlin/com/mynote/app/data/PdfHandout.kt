package com.mynote.app.data

import android.content.Context
import android.graphics.*
import android.graphics.pdf.PdfDocument
import java.io.OutputStream
import kotlinx.coroutines.*
import kotlin.math.roundToInt

// Each sheet contains only the final opaque pixels. Never import a source PDF stream here.
internal suspend fun exportFlattened(repo:NotebookRepository,doc:NotebookDocument,out:OutputStream,
  options:PdfExportOptions,context:Context?) {
  requireNotNull(context)
  val pdf=PdfDocument()
  try {
    for((i,page) in doc.pages.withIndex()){
      currentCoroutineContext().ensureActive()
      val w=if(options.originalPaper)page.effectiveWidthDp else page.totalWidthDp
      val h=if(options.originalPaper)page.effectiveHeightDp else page.totalHeightDp
      val bmp=PdfHelper.renderPageToBitmap(repo,doc.meta.id,doc.meta,page,scalePxPerDp=2f,
        options=options.copy(jpegQuality=100),context=context)
      try {
        val sheet=pdf.startPage(PdfDocument.PageInfo.Builder((w*.75f).roundToInt().coerceAtLeast(1),
          (h*.75f).roundToInt().coerceAtLeast(1),i+1).create())
        try{
          val c=sheet.canvas
          c.drawColor(Color.WHITE)
          val sx=bmp.width/page.totalWidthDp
          val sy=bmp.height/page.totalHeightDp
          val x=if(options.originalPaper)(page.margin.leftDp*sx).roundToInt() else 0
          val y=if(options.originalPaper)(page.margin.topDp*sy).roundToInt() else 0
          val src=Rect(x,y,x+(w*sx).roundToInt(),y+(h*sy).roundToInt())
          require(src.left>=0 && src.top>=0 && src.right<=bmp.width && src.bottom<=bmp.height){"トリミング済みの原稿は余白込みで保存してください"}
          val clipped=Bitmap.createBitmap(bmp,x,y,src.width(),src.height())
          try{c.drawBitmap(clipped,null,Rect(0,0,c.width,c.height),null)}
          finally{if(clipped!==bmp)clipped.recycle()}
        }finally{pdf.finishPage(sheet)}
      }finally{bmp.recycle()}
    }
    pdf.writeTo(out)
  }finally{pdf.close()}
}
