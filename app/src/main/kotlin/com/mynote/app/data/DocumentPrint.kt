package com.mynote.app.data

import android.graphics.*
import android.text.*
import android.text.style.*
import android.graphics.pdf.PdfDocument

internal fun printBody(pdf:PdfDocument,title:String,blocks:List<DocumentBlock>,start:Int=0):Int{
  val margin=blocks.firstOrNull()?.paperMargin?.coerceIn(24,96)?:48
  val width=595-2*margin
  var n=0
  val footer=Paint(Paint.ANTI_ALIAS_FLAG).apply{textSize=10f;color=Color.DKGRAY}
  fun sheet()=pdf.startPage(PdfDocument.PageInfo.Builder(595,842,start+(++n)).create()).apply{
    canvas.drawColor(Color.WHITE)
    canvas.drawText((start+n).toString(),293f,824f,footer)
  }
  var current=sheet()
  var y=margin
  fun advance(){
    pdf.finishPage(current);current=sheet();y=margin
  }
  var heading=0
  val red=Paint(Paint.ANTI_ALIAS_FLAG).apply{color=Color.rgb(191,39,53);strokeWidth=1.6f;strokeCap=Paint.Cap.ROUND}
  fun stroke(m:DocMark,x:Float,top:Float){
    m.points.zipWithNext{p,q->current.canvas.drawLine(x+p.x*12,top+p.y*12,x+q.x*12,top+q.y*12,red)}
  }
  blocks.forEach{b->b.annotations.filter{it.anchor<0 && !it.pending}.forEach{stroke(it,margin.toFloat(),margin+34f)}}
  try{
    for((idx,b) in (listOf(DocumentBlock(text=title,type=DocumentBlockType.HEADING_1))+blocks).withIndex()){
      if(b.breakBefore && y>margin)advance()
      val prefix=if(idx>0 && b.type==DocumentBlockType.HEADING_1)"${++heading}. " else ""
      val text=SpannableString(prefix+b.printText())
      val extra=(text.length-b.text.length).coerceAtLeast(0)
      val valid=b.ranges.filter{it.from>=0 && it.end>it.from && it.end+extra<=text.length}
      for(r in valid){
        val style=when(r.style){
          "bold"->StyleSpan(Typeface.BOLD)
          "marker"->BackgroundColorSpan(Color.YELLOW)
          else->continue
        }
        text.setSpan(style,extra+r.from,extra+r.end,Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
      }
      val tp=TextPaint(Paint.ANTI_ALIAS_FLAG).apply{
        color=Color.BLACK
        textSize=when(b.type){DocumentBlockType.HEADING_1->18f;DocumentBlockType.HEADING_2->15f;else->12f}
        isFakeBoldText=textSize>12
        textLocale=java.util.Locale.JAPAN
      }
      val ruby=valid.filter{it.style=="ruby"}
      val gap=if(ruby.isEmpty())0 else 10
      val layout=StaticLayout.Builder.obtain(text,0,text.length,tp,width)
        .setLineSpacing(gap.toFloat(),b.lineSpace.coerceIn(1f,2f))
        .setBreakStrategy(Layout.BREAK_STRATEGY_HIGH_QUALITY).build()
      var first=0
      while(first<layout.lineCount){
        if(y+gap+layout.getLineBottom(first)-layout.getLineTop(first)>842-margin)advance()
        val top=layout.getLineTop(first)
        var end=first+1
        while(end<layout.lineCount && y+gap+layout.getLineBottom(end)-top<=842-margin)end++
        val h=layout.getLineBottom(end-1)-top
        val canvas=current.canvas
        canvas.save()
        canvas.translate(margin.toFloat(),(y+gap-top).toFloat())
        canvas.clipRect(0,top,width,top+h)
        if(b.type==DocumentBlockType.TABLE)canvas.drawColor(Color.rgb(241,245,249))
        layout.draw(canvas)
        canvas.restore()
        for(r in ruby){
          val line=layout.getLineForOffset(r.from+extra)
          if(line in first until end){
            val x=layout.getPrimaryHorizontal(r.from+extra)
            val paint=Paint(footer).apply{textSize=8f}
            paint.textScaleX=minOf(1f,(width-x).coerceAtLeast(1f)/paint.measureText(r.reading).coerceAtLeast(1f))
            canvas.drawText(r.reading,margin+x,(y+gap+layout.getLineTop(line)-top).toFloat(),paint)
          }
        }
        for(m in b.annotations.filterNot{it.pending||it.anchor<0}){
          val pos=(m.anchor+extra).coerceIn(0,text.length)
          val line=layout.getLineForOffset(pos)
          if(line in first until end)stroke(m,margin+layout.getPrimaryHorizontal(pos),(y+gap+layout.getLineTop(line)-top).toFloat())
        }
        y+=h+gap
        first=end
      }
      y+=8
    }
  }finally{pdf.finishPage(current)}
  return n
}
