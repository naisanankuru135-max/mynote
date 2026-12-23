package com.mynote.app.data

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * G-38: Real-Time Co-Authoring Engine, Page Comment Threads & Password-Gated Web Share Links.
 */
@Serializable
enum class CollabOpKind {
  ADD_STROKE_POINTS,
  ADD_TEXT,
  ADD_COMMENT,
  REPLY_COMMENT,
  RESOLVE_COMMENT,
}

@Serializable
data class CollabStrokePayload(
  val points: List<NormalizedPoint>,
  val colorHex: Long = 0xFF1A1C1EL,
  val sizeDp: Float = 2.8f,
)

@Serializable
data class CollabTextPayload(
  val x: Float,
  val y: Float,
  val text: String,
  val colorHex: Long = 0xFF1A1C1EL,
)

@Serializable
data class CollabCommentPayload(
  val threadId: String = "",
  val x: Float = 120f,
  val y: Float = 120f,
  val text: String = "",
  val resolved: Boolean = false,
)

@Serializable
data class CollabOp(
  val seq: Long = 0L,
  val id: String = UUID.randomUUID().toString(),
  val author: String = "ゲスト",
  val pageIndex: Int = 0,
  val kind: CollabOpKind,
  val payloadJson: String,
  val timestampMs: Long = System.currentTimeMillis(),
  val pageId: String? = null,
)

object CollabRoomHub {
  private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
  private val seqGen = AtomicLong(1L)
  private val opsByNotebook = ConcurrentHashMap<String, MutableList<CollabOp>>()
  private val seenIdsByNotebook = ConcurrentHashMap<String, MutableSet<String>>()
  private val shareLinksByToken = ConcurrentHashMap<String, Pair<String, SharedWebLinkConfig>>()
  private val shareTokensByNotebook = ConcurrentHashMap<String, String>()

  fun hashPasswordSha256(plain: String): String {
    val digest = MessageDigest.getInstance("SHA-256").digest(plain.toByteArray(Charsets.UTF_8))
    return digest.joinToString("") { "%02x".format(it) }
  }

  fun appendOp(notebookId: String, op: CollabOp): CollabOp? {
    val seen = seenIdsByNotebook.getOrPut(notebookId) { HashSet() }
    val list = opsByNotebook.getOrPut(notebookId) { ArrayList() }
    synchronized(list) {
      if (!seen.add(op.id)) return null
      val stamped = op.copy(seq = seqGen.getAndIncrement())
      list += stamped
      if (list.size > 600) {
        val dropped = list.removeAt(0)
        seen.remove(dropped.id)
      }
      return stamped
    }
  }

  fun getOpsSince(notebookId: String, sinceSeq: Long): List<CollabOp> {
    val list = opsByNotebook[notebookId] ?: return emptyList()
    synchronized(list) {
      return list.filter { it.seq > sinceSeq }
    }
  }

  fun latestSeq(notebookId: String): Long {
    val list = opsByNotebook[notebookId] ?: return 0L
    synchronized(list) {
      return list.lastOrNull()?.seq ?: 0L
    }
  }

  fun createShareLink(
    notebookId: String,
    plainPassword: String? = null,
    allowGuestEdit: Boolean = false,
    commentOnly:Boolean=false,
  ): SharedWebLinkConfig {
    val cleanPass = plainPassword?.trim()?.takeIf { it.isNotEmpty() }
    val cfg = SharedWebLinkConfig(
      token = java.security.SecureRandom().let { rng->ByteArray(32).also(rng::nextBytes).vaultHex() },
      passwordHashSha256 = cleanPass?.let { FileNotebookRepository.hashPin(it) },
      allowGuestEdit = allowGuestEdit,
      commentOnly=commentOnly,
    )
    shareLinksByToken[cfg.token] = notebookId to cfg
    shareTokensByNotebook.put(notebookId, cfg.token)?.let(::invalidate)
    return cfg
  }

  fun getShareLinkForNotebook(notebookId: String): SharedWebLinkConfig? =
    shareTokensByNotebook[notebookId]?.let { shareLinksByToken[it]?.second }

  fun resolveShareToken(token: String): Pair<String, SharedWebLinkConfig>? =
    shareLinksByToken[token]?.takeIf { System.currentTimeMillis()-it.second.createdAtMs in 0 until 1800000L }

  fun verifyShareAccess(token: String, plainPassword: String?): Boolean {
    val cfg = resolveShareToken(token)?.second ?: return false
    val expectedHash = cfg.passwordHashSha256 ?: return true
    return FileNotebookRepository.verifyPin(plainPassword?.trim() ?: return false,expectedHash)
  }

  fun clear() {
    shareLinksByToken.clear()
    shareTokensByNotebook.clear()
    opsByNotebook.clear()
    seenIdsByNotebook.clear()
  }
  private fun invalidate(token:String) {
    shareLinksByToken.remove(token)
    MirrorAccess.clients.value.forEach { (ticket,client) ->
      if(client.invitation==token) MirrorAccess.disconnect(ticket)
    }
  }
  fun revoke(id:String) { shareTokensByNotebook.remove(id)?.let(::invalidate) }
  fun encodeOpsJson(ops: List<CollabOp>): String = json.encodeToString(ops)
  fun decodeOpJson(raw: String): CollabOp = json.decodeFromString(CollabOp.serializer(), raw)
  fun decodeOpsListJson(raw: String): List<CollabOp> = json.decodeFromString(raw)

  /**
   * Optional remote HTTP relay client for off-LAN Web collaboration (`collabRelayUrl`).
   */
  suspend fun pushOpToRelay(relayBaseUrl: String, notebookId: String, op: CollabOp): Result<Unit> =
    withContext(Dispatchers.IO) {
      runCatching {
        val base = relayBaseUrl.trim().trimEnd('/')
        require(base.startsWith("http://") || base.startsWith("https://")) { "無効なリレーURLです" }
        val conn = (URL("$base/api/collab/ops?notebookId=$notebookId").openConnection() as HttpURLConnection).apply {
          requestMethod = "POST"
          doOutput = true
          connectTimeout = 5000
          readTimeout = 5000
          setRequestProperty("Content-Type", "application/json; charset=utf-8")
        }
        try {
          OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { it.write(json.encodeToString(op)) }
          val code = conn.responseCode
          require(code in 200..299) { "HTTP $code" }
        } finally {
          conn.disconnect()
        }
      }
    }

  suspend fun pollOpsFromRelay(relayBaseUrl: String, notebookId: String, sinceSeq: Long): Result<List<CollabOp>> =
    withContext(Dispatchers.IO) {
      runCatching {
        val base = relayBaseUrl.trim().trimEnd('/')
        val conn = (URL("$base/api/collab/ops?notebookId=$notebookId&since=$sinceSeq").openConnection() as HttpURLConnection).apply {
          requestMethod = "GET"
          connectTimeout = 5000
          readTimeout = 5000
        }
        try {
          val text = conn.inputStream.bufferedReader(Charsets.UTF_8).readText()
          decodeOpsListJson(text)
        } finally {
          conn.disconnect()
        }
      }
    }
}
