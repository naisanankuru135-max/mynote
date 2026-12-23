package com.mynote.app.data

import androidx.ink.brush.StockBrushes
import androidx.ink.brush.InputToolType
import androidx.ink.brush.Brush
import androidx.ink.strokes.MutableStrokeInputBatch
import androidx.ink.strokes.Stroke
import kotlinx.serialization.json.Json

internal fun CollabOp.ink():TimedStroke {
  val p=Json.decodeFromString<CollabStrokePayload>(payloadJson)
  val brush=Brush.createWithColorLong(StockBrushes.pressurePen(),p.colorHex shl 32,p.sizeDp,0.1f)
  val batch=MutableStrokeInputBatch()
  p.points.forEachIndexed { idx,pt -> batch.add(InputToolType.STYLUS,pt.x,pt.y,idx*12L) }
  return TimedStroke(Stroke(brush=brush,inputs=batch),timestampMs=timestampMs,groupId="shared-$id")
}

internal fun PageObjects.withOp(op:CollabOp):PageObjects {
  val key="shared-"+op.id
  if(op.kind==CollabOpKind.ADD_TEXT) {
    val p=Json.decodeFromString<CollabTextPayload>(op.payloadJson)
    if(textBoxes.any {it.id==key}) return this
    return copy(textBoxes=textBoxes+TextBoxItem(id=key,x=p.x,y=p.y,text=p.text,textColorHex=p.colorHex))
  }
  val p=Json.decodeFromString<CollabCommentPayload>(op.payloadJson)
  if(op.kind==CollabOpKind.ADD_COMMENT) {
    if(comments.any {it.id==key}) return this
    return copy(comments=comments+PageCommentThread(id=key,x=p.x,y=p.y,author=op.author,body=p.text))
  }
  require(comments.any {it.id==p.threadId})
  return copy(comments=comments.map { thread ->
    when {
      thread.id!=p.threadId -> thread
      op.kind==CollabOpKind.RESOLVE_COMMENT -> thread.copy(isResolved=p.resolved)
      op.kind==CollabOpKind.REPLY_COMMENT && thread.replies.none {it.id==key} ->
        thread.copy(replies=thread.replies+PageCommentReply(id=key,author=op.author,text=p.text))
      op.kind==CollabOpKind.REPLY_COMMENT -> thread
      else -> error("未対応の共同操作")
    }
  })
}
