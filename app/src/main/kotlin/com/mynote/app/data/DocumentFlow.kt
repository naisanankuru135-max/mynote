package com.mynote.app.data

internal fun markdownCell(value:String)=value.replace("&","&amp;").replace("<","&lt;")
  .replace("\\","\\\\").replace("|","\\|").replace("\n","<br>")
internal fun parseCells(row:String):List<String> = buildList {
  val cell=StringBuilder()
  fun flush(){
    add(cell.toString().trim().replace("<br>","\n").replace("&lt;","<").replace("&amp;","&"))
    cell.clear()
  }
  var i=0
  while(i<row.length){
    val c=row[i++]
    if(c=='|')flush()
    else if(c=='\\' && i<row.length && (row[i]=='|'||row[i]=='\\'))cell.append(row[i++])
    else cell.append(c)
  }
  flush()
}

internal fun DocumentBlock.editableText()=if(type!=DocumentBlockType.TABLE)text else
  tableRows.joinToString("\n"){ row->row.joinToString(" | "){markdownCell(it)} }
internal fun List<DocumentBlock>.flowText()=joinToString("\n"){it.editableText()}

internal fun DocumentBlock.printText()=when(type){
  DocumentBlockType.TABLE -> tableRows.joinToString("\n"){it.joinToString(" │ ")}
  DocumentBlockType.CHECKLIST -> (if(checked)"☑ " else "☐ ")+text
  DocumentBlockType.BULLET -> "• $text"
  DocumentBlockType.QUOTE -> "│ $text"
  else->text
}

internal fun blockAt(blocks:List<DocumentBlock>,index:Int):Pair<Int,Int>{
  var start=0
  blocks.forEachIndexed{i,b->
    val n=b.editableText().length
    if(index<=start+n || i==blocks.lastIndex)return i to start
    start+=n+1
  }
  return 0 to 0
}

// Reuse unchanged blocks, IDs and tables. Map original offsets through one IME transaction.
internal fun reviseFlow(input:List<DocumentBlock>,next:String):List<DocumentBlock>{
  val blocks=input.ifEmpty{listOf(DocumentBlock())}
  val old=blocks.flowText()
  if(next==old)return blocks
  val prefix=old.commonPrefixWith(next).length
  val suffix=old.drop(prefix).commonSuffixWith(next.drop(prefix)).length
  val cut=old.length-suffix
  val delta=next.length-old.length
  val (a,start)=blockAt(blocks,prefix)
  val (b,last)=blockAt(blocks,cut)
  val area=next.substring(start,last+blocks[b].editableText().length+delta)
  val original=blocks[a]
  val table=a==b && original.type==DocumentBlockType.TABLE
  val parts=if(table)listOf(area) else area.split('\n')
  val result=parts.mapIndexed{i,t->
    val base=when {
      i==0 -> original
      i==parts.lastIndex && b>a -> blocks[b]
      else -> DocumentBlock(type=if(original.type in listOf(DocumentBlockType.BULLET,DocumentBlockType.CHECKLIST))original.type else DocumentBlockType.PARAGRAPH,
        paperMargin=original.paperMargin,lineSpace=original.lineSpace)
    }
    if(table)base.copy(tableRows=t.lines().map(::parseCells))
    else base.copy(text=t,type=if(base.type==DocumentBlockType.TABLE)DocumentBlockType.PARAGRAPH else base.type,ranges=emptyList(),annotations=emptyList())
  }.toMutableList()
  if(!table){
    var offset=start
    fun map(pos:Int,first:Boolean)=when{
      pos<prefix || (pos==prefix&&!first)->pos
      pos>=cut->pos+delta
      else->prefix
    }-start
    for(j in a..b){
      val src=blocks[j]
      src.annotations.forEach { mark ->
        val fixed=mark.anchor<0
        val pos=(offset+mark.anchor).coerceIn(0,old.length)
        val point=if(fixed)0 else map(pos,true).coerceIn(0,area.length)
        val (k,base)=blockAt(result,point)
        result[k]=result[k].copy(annotations=result[k].annotations+mark.copy(
          anchor=if(fixed)-1 else point-base,pending=mark.pending||(!fixed&&pos in prefix until cut)))
      }
      src.ranges.forEach { span ->
        val lo=map(offset+span.from,true)
        val hi=map(offset+span.end,false)
        var x=0
        result.indices.forEach { k ->
          val item=result[k]
          val i=maxOf(0,lo-x)
          val end=minOf(item.text.length,hi-x)
          if(i<end)result[k]=item.copy(ranges=item.ranges+span.copy(from=i,end=end))
          x+=item.text.length+1
        }
      }
      offset+=src.editableText().length+1
    }
  }
  return blocks.take(a)+result+blocks.drop(b+1)
}

internal fun slideChunks(text:String):List<String>{
  if(text.isEmpty())return listOf("")
  val pages=mutableListOf<String>()
  var start=0
  var lines=1
  var width=0
  var i=0
  while(i<text.length){
    val cp=text.codePointAt(i)
    val size=if(cp<128)1 else 2
    if(cp==10||width+size>36){lines++;width=0}
    if(lines>13){
      pages.add(text.substring(start,i))
      start=i
      lines=1
    }
    if(cp!=10)width+=size
    i+=Character.charCount(cp)
  }
  if(start<text.length)pages.add(text.substring(start))
  return pages.ifEmpty{listOf(text)}
}
