package com.mynote.app.ui.editor

import androidx.compose.runtime.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import android.view.MotionEvent
import android.graphics.*
import com.mynote.app.data.AppSettings

@Composable internal fun InputPractice(settings: AppSettings, sampleWidth: Float? = null) {
  val current by rememberUpdatedState(settings)
  val diameter by rememberUpdatedState(sampleWidth)
  Text(if(sampleWidth==null) "練習用　指で移動・ペンで描画（保存しません）" else "消去幅の見本　指やペンでなぞって確認",style=MaterialTheme.typography.bodySmall)
  var reset by remember { mutableIntStateOf(0) }
  key(reset) {
    androidx.compose.ui.viewinterop.AndroidView(modifier=Modifier.fillMaxWidth().height(108.dp),factory={ctx->
      object: android.view.View(ctx) {
        val paint=Paint(Paint.ANTI_ALIAS_FLAG)
        val path=Path()
        var dx=0f; var dy=0f; var px=0f; var py=0f; var force=0.5f
        val unit=resources.displayMetrics.density
        override fun onDraw(c:Canvas) {
          c.drawColor(0xfff2f6fa.toInt())
          paint.color=0xff39608a.toInt()
          paint.style=Paint.Style.STROKE
          paint.strokeWidth=2*unit
          c.save()
          c.translate(dx,dy)
          for(i in 1..4) c.drawLine(12*unit,i*20*unit,this.width-12*unit,i*20*unit,paint)
          c.drawPath(path,paint)
          c.restore()
          diameter?.let {
            val radius=current.eraserSize.radiusPx(unit,force,current.pressureEraseEnabled,it)
            val x=if(px==0f) this.width/2f else px
            val y=if(py==0f) this.height/2f else py
            paint.style=Paint.Style.FILL
            paint.color=0xfff2f6fa.toInt()
            c.drawCircle(x,y,radius,paint)
            paint.style=Paint.Style.STROKE
            paint.strokeWidth=1f
            paint.color=0xff125844.toInt()
            c.drawCircle(x,y,radius,paint)
          }
        }
        override fun onTouchEvent(event:MotionEvent):Boolean {
          val pen=event.getToolType(0)==MotionEvent.TOOL_TYPE_STYLUS
          force=if(pen) event.pressure else 0.5f
          when(event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
              parent.requestDisallowInterceptTouchEvent(true)
              if(pen) path.moveTo(event.x-dx,event.y-dy)
            }
            MotionEvent.ACTION_MOVE -> if(diameter==null) {
              if(pen) path.lineTo(event.x-dx,event.y-dy) else {dx+=event.x-px;dy+=event.y-py}
            }
            else -> parent.requestDisallowInterceptTouchEvent(false)
          }
          px=event.x; py=event.y
          invalidate()
          return true
        }
      }
    },update={diameter;it.invalidate()})
  }
  TextButton({reset++}){Text("見本をリセット")}
}
