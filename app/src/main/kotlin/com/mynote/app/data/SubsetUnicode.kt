package com.mynote.app.data

import java.io.File
import java.text.Normalizer
import com.tom_roush.pdfbox.cos.*
import com.tom_roush.pdfbox.pdmodel.PDDocument

// PDFBox sometimes reverses a shared CJK glyph to a Kangxi radical instead of
// the typed character. Only adjust singleton entries of the newly embedded fonts.
internal fun repairSubsetUnicode(file:File,original:Set<COSName>,typed:String){
  if(typed.none{it.code in 0x3400..0x9fff})return
  val entry=Regex("""<([0-9A-Fa-f]{4})>\s+<([0-9A-Fa-f]{4})>\s+<(2[Ff][0-9A-Fa-f]{2})>""")
  var patch:File?=null
  try{
    PDDocument.load(file).use{doc->
      val res=doc.getPage(0).resources?:return
      var changed=false
      for(key in res.fontNames){
        if(key in original)continue
        val cmap=res.getFont(key)?.cosObject?.getDictionaryObject(COSName.TO_UNICODE) as? COSStream?:continue
        val raw=cmap.createInputStream().use{it.limitedBytes(4*MIB).toString(Charsets.ISO_8859_1)}
        val next=entry.replace(raw){m->
          val (from,to,code)=m.destructured
          val ch=code.toInt(16).toChar()
          val han=Normalizer.normalize(ch.toString(),Normalizer.Form.NFKC).singleOrNull()
          if(from==to && ch !in typed && han!=null && han in typed)
            "<$from> <$to> <${han.code.toString(16).uppercase().padStart(4,'0')}>"
          else m.value
        }
        if(next!=raw){
          cmap.createOutputStream(COSName.FLATE_DECODE).use{it.write(next.toByteArray(Charsets.ISO_8859_1))}
          changed=true
        }
      }
      if(changed){
        val dest=File.createTempFile("text_",".part",file.parentFile)
        patch=dest
        doc.save(dest)
      }
    }
    patch?.let{dest->
      PDDocument.load(dest).use{check(it.numberOfPages==1)}
      java.nio.file.Files.move(dest.toPath(),file.toPath(),java.nio.file.StandardCopyOption.REPLACE_EXISTING)
    }
  }finally{patch?.delete()}
}
