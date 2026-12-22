package com.mynote.app.data

internal fun AudioClipMeta.soundPosition(time:Long):Long? {
  if(time<startedAtMs || pauses.any {time>=it.start && time<it.end}) return null
  val pos=time-startedAtMs-pauses.filter {it.end<=time}.sumOf { it.end-it.start }
  return pos.takeIf {it in 0..durationMs+5000L}?.coerceAtMost(durationMs)
}

internal fun AudioClipMeta.inkTime(position:Long):Long {
  var clock=startedAtMs+position
  for(gap in pauses) if(clock>=gap.start) clock+=gap.end-gap.start
  return clock
}
