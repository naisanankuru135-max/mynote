package com.mynote.app.data

import java.security.SecureRandom
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.serialization.json.Json

internal data class MirrorClient(val ip:String,val invitation:String?,val expires:Long,val approved:Boolean)
internal object MirrorAccess {
  private val rng=SecureRandom()
  fun randomToken()=ByteArray(32).also(rng::nextBytes).vaultHex()
  val clients=MutableStateFlow<Map<String,MirrorClient>>(emptyMap())
  @Volatile var selected:Set<String>?=null
  @Volatile var ownerCanEdit=false
  @Volatile var code=""
  @Volatile var ends=0L
  private val rates=linkedMapOf<String,Pair<Long,Int>>()
  fun reset(id:String?) {
    clients.value=emptyMap()
    selected=id?.let { setOf(it) }
    ownerCanEdit=false
    ends=System.currentTimeMillis()+1800000
    code=(10000000+rng.nextInt(90000000)).toString()
  }
  @Synchronized fun allow(ip:String,auth:Boolean,now:Long=System.currentTimeMillis()):Boolean {
    val key="$ip/$auth"
    val (start,count)=rates[key] ?: (now to 0)
    if(rates.size>1024) rates.entries.removeAll { now-it.value.first>=30000 }
    if(rates.size>1024 && key !in rates) return false
    val rate=if(now-start>=30000) now to 1 else start to count+1
    rates[key]=rate
    return rate.second<=if(auth)5 else 150
  }
  @Synchronized fun issue(ip:String,invite:String?,pin:String):String? {
    if(clients.value.size>=16 || System.currentTimeMillis()>=ends) return null
    if(invite==null) {
      if(code.isEmpty() || !java.security.MessageDigest.isEqual(code.toByteArray(),pin.toByteArray())) return null
      code=(10000000+rng.nextInt(90000000)).toString()
    } else if(!CollabRoomHub.verifyShareAccess(invite,pin)) return null
    val ticket=randomToken()
    clients.update { it+(ticket to MirrorClient(ip,invite,ends,invite!=null)) }
    return ticket
  }
  fun client(req:LocalHttpMirrorServer.HttpRequestParsed):MirrorClient? {
    val ticket=req.headers["cookie"]?.split(';')?.map {it.trim()}?.firstOrNull { it.startsWith("mn76=") }?.substringAfter('=') ?: return null
    return clients.value[ticket]?.takeIf { it.approved && it.ip==req.remote && it.expires>System.currentTimeMillis() }
  }
  fun approve(ticket:String) { clients.update { map ->map[ticket]?.let { map+(ticket to it.copy(approved=true)) } ?: map } }
  fun disconnect(ticket:String) {clients.update { it-ticket }}
}

internal fun CollabOp.checkedFor(page:PageMeta):CollabOp {
  require(id.length in 1..96 && author.length<=80 && payloadJson.length<=512*1024)
  fun valid(x:Float,y:Float)=x.isFinite() && y.isFinite() && x in 0f..page.totalWidthDp && y in 0f..page.totalHeightDp
  when(kind){
    CollabOpKind.ADD_STROKE_POINTS -> {
      val data=Json.decodeFromString<CollabStrokePayload>(payloadJson)
      require(data.points.size in 2..20000 && data.points.all {valid(it.x,it.y)})
      require(data.sizeDp in 0.5f..24f && data.colorHex in 0L..0xffffffffL)
    }
    CollabOpKind.ADD_TEXT -> {
      val data=Json.decodeFromString<CollabTextPayload>(payloadJson)
      require(valid(data.x,data.y) && data.text.length in 1..10000 && data.colorHex in 0L..0xffffffffL)
    }
    else -> {
      val data=Json.decodeFromString<CollabCommentPayload>(payloadJson)
      require(valid(data.x,data.y) && data.text.length<=4096 && data.threadId.length<=96)
      if(kind!=CollabOpKind.RESOLVE_COMMENT) require(data.text.isNotBlank())
      if(kind!=CollabOpKind.ADD_COMMENT) require(data.threadId.isNotBlank())
    }
  }
  require(pageId==null || pageId==page.id)
  return copy(timestampMs=System.currentTimeMillis(),pageId=page.id)
}
