package com.mynote.app.data

import java.io.File
import android.graphics.Bitmap
import com.tom_roush.pdfbox.pdmodel.*
import com.tom_roush.pdfbox.cos.COSName
import com.tom_roush.pdfbox.pdmodel.graphics.image.*
import kotlinx.coroutines.*

internal suspend fun imageChoices(file:File,index:Int)=withContext(Dispatchers.IO){
  PDDocument.load(file).use{doc->
    require(doc.currentAccessPermission.canModify()&&doc.currentAccessPermission.canExtractContent())
    val res=doc.getPage(index).resources?:return@use emptyList<Pair<String,Bitmap>>()
    res.xObjectNames.mapNotNull{name->
      ensureActive()
      val obj=res.getXObject(name) as? PDImageXObject?:return@mapNotNull null
      if(obj.width.toLong()*obj.height !in 1L..12_000_000L || obj.isStencil)return@mapNotNull null
      val bmp=obj.image?:return@mapNotNull null
      val scale=180f/maxOf(bmp.width,bmp.height)
      val thumb=Bitmap.createScaledBitmap(bmp,(bmp.width*scale).toInt().coerceAtLeast(1),(bmp.height*scale).toInt().coerceAtLeast(1),true)
      if(thumb!==bmp)bmp.recycle()
      name.name to thumb
    }
  }
}

internal suspend fun replaceImageCopy(file:File,index:Int,name:String,bmp:Bitmap,out:File)=withContext(Dispatchers.IO){
  require(file.canonicalFile!=out.canonicalFile && out.length()==0L)
  PDDocument.load(file).use{src->
    require(src.currentAccessPermission.canModify()&&src.currentAccessPermission.canExtractContent())
    PDDocument().use{doc->
      val leaf=doc.copyLeaf(src.getPage(index))
      val key=COSName.getPDFName(name)
      require(leaf.resources.getXObject(key) is PDImageXObject)
      leaf.resources.put(key,LosslessFactory.createFromImage(doc,bmp))
      doc.save(out)
    }
  }
  PDDocument.load(out).use{doc->check(doc.numberOfPages==1 && doc.getPage(0).resources.getXObject(COSName.getPDFName(name)) is PDImageXObject)}
}
