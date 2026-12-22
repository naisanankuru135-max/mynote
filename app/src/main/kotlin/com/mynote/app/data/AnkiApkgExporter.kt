package com.mynote.app.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.OutputStream
import java.security.MessageDigest
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.math.roundToInt

/**
 * C-10 (Part 2): Native Anki `.apkg` Deck Exporter.
 * Builds a valid SQLite3 `collection.anki2` database containing FSRS-mapped card intervals,
 * Basic Front/Back card models, and `media` manifest JSON packed into a valid `.apkg` ZIP archive.
 */
object AnkiApkgExporter {

  data class AnkiCardSpec(
    val front: String,
    val back: String,
    val tags: String = "mynote",
    val intervalDays: Int = 1,
    val reps: Int = 0,
    val lapses: Int = 0,
    val sourceId:String="",
  )

  /**
   * Computes Anki's unsigned 32-bit field checksum from the first 8 hex chars of UTF-8 SHA-1.
   */
  fun computeAnkiFieldChecksum(firstField: String): Long {
    val digest = MessageDigest.getInstance("SHA-1").digest(firstField.toByteArray(Charsets.UTF_8))
    val hex8 = digest.take(4).joinToString("") { "%02x".format(it) }
    return hex8.toLong(16)
  }

  /**
   * Extracts Anki flashcards from a notebook's memorization tapes, paired text Q/A lines, and document items.
   */
  fun buildCardSpecsFromNotebook(
    notebookTitle: String,
    pages: List<PageMeta>,
    objectsByPage: Map<String, PageObjects>,
  ): List<AnkiCardSpec> {
    val out = mutableListOf<AnkiCardSpec>()
    val cleanTag = notebookTitle.replace(Regex("\\s+"), "_").ifBlank { "mynote" }

    pages.forEachIndexed { idx, page ->
      val objs = objectsByPage[page.id] ?: return@forEachIndexed
      objs.tapes.forEachIndexed { tIdx, tape ->
        val front = tape.label.ifBlank { "$notebookTitle — P.${idx + 1} 暗記テープ #${tIdx + 1}" }
        val contextAnswer = objs.textBoxes
          .firstOrNull { kotlin.math.abs(it.y - tape.y) < 90f }
          ?.text
          ?.ifBlank { null }
          ?: tape.label.ifBlank { "ページ P.${idx + 1} の該当箇所を確認" }
        val ivl = tape.fsrsStabilityDays.roundToInt().coerceAtLeast(1)
        out += AnkiCardSpec(
          sourceId = "${page.id}/tape/${tape.id}",
          front = front,
          back = "$contextAnswer (正解 ${tape.correctCount}回 / 復習 ${tape.wrongCount}回)",
          tags = "$cleanTag P${idx + 1}",
          intervalDays = ivl,
          reps = tape.correctCount + tape.wrongCount,
          lapses = tape.wrongCount,
        )
      }
      objs.stickyNotes.filter { it.title.isNotBlank() && it.body.isNotBlank() }.forEach { sn ->
        out += AnkiCardSpec(
          sourceId = "${page.id}/sticky/${sn.id}",
          front = sn.title,
          back = sn.body,
          tags = "$cleanTag sticky",
        )
      }
    }
    return out
  }

  fun buildApkgZipBytes(sqliteDbBytes: ByteArray, mediaJson: String = "{}"): ByteArray {
    val baos = ByteArrayOutputStream()
    ZipOutputStream(baos).use { zos ->
      zos.putNextEntry(ZipEntry("collection.anki2"))
      zos.write(sqliteDbBytes)
      zos.closeEntry()

      zos.putNextEntry(ZipEntry("media"))
      zos.write(mediaJson.toByteArray(Charsets.UTF_8))
      zos.closeEntry()
    }
    return baos.toByteArray()
  }

  internal fun stableGuid(deck:String,source:String):String =
    MessageDigest.getInstance("SHA-256").digest("MyNote/$deck/$source".toByteArray())
      .take(10).joinToString("") { "%02x".format(it) }

  suspend fun exportNotebookToAnkiApkg(
    context: Context,
    deckTitle: String,
    cards: List<AnkiCardSpec>,
    outputStream: OutputStream,
    notebookId:String=deckTitle, newCopy:Boolean=false,
  ): Int = withContext(Dispatchers.IO) {
    val tempDb = File(context.cacheDir, "anki_export_${UUID.randomUUID()}.sqlite")
    val safeCards = if (cards.isNotEmpty()) cards else listOf(
      AnkiCardSpec(front = "$deckTitle サンプル問題", back = "暗記テープや付箋を追加すると自動でカード化されます"),
    )
    val nowSec = System.currentTimeMillis() / 1000L
    val nowMs = System.currentTimeMillis()
    val namespace=if(newCopy) UUID.randomUUID().toString() else notebookId
    val deckId = stableGuid(namespace,"deck").take(12).toLong(16)
    val modelId = 1740200000001L

    try {
      val db = SQLiteDatabase.openOrCreateDatabase(tempDb, null)
      try {
        db.execSQL(
          """CREATE TABLE col (
            id integer primary key, crt integer not null, mod integer not null, scm integer not null,
            ver integer not null, dty integer not null, usn integer not null, ls integer not null,
            conf text not null, models text not null, decks text not null, dconf text not null, tags text not null
          )""",
        )
        db.execSQL(
          """CREATE TABLE notes (
            id integer primary key, guid text not null, mid integer not null, mod integer not null,
            usn integer not null, tags text not null, flds text not null, sfld text not null,
            csum integer not null, flags integer not null, data text not null
          )""",
        )
        db.execSQL(
          """CREATE TABLE cards (
            id integer primary key, nid integer not null, did integer not null, ord integer not null,
            mod integer not null, usn integer not null, type integer not null, queue integer not null,
            due integer not null, ivl integer not null, factor integer not null, reps integer not null,
            lapses integer not null, left integer not null, odue integer not null, odid integer not null,
            flags integer not null, data text not null
          )""",
        )
        db.execSQL("CREATE TABLE revlog (id integer primary key, cid integer not null, usn integer not null, ease integer not null, ivl integer not null, lastIvl integer not null, factor integer not null, time integer not null, type integer not null)")
        db.execSQL("CREATE TABLE graves (usn integer not null, oid integer not null, type integer not null)")

        val escDeck = deckTitle.replace("\"", "\\\"").ifBlank { "MyNote" }
        val modelsJson = """{"$modelId":{"id":$modelId,"name":"MyNote Basic","type":0,"mod":$nowSec,"usn":-1,"sortf":0,"did":$deckId,"tmpls":[{"name":"Card 1","ord":0,"qfmt":"{{Front}}","afmt":"{{FrontSide}}<hr id=answer>{{Back}}","bqfmt":"","bafmt":""}],"flds":[{"name":"Front","ord":0,"sticky":false,"rtl":false,"font":"Arial","size":20},{"name":"Back","ord":1,"sticky":false,"rtl":false,"font":"Arial","size":20}],"css":".card{font-family:sans-serif;font-size:20px;text-align:center;color:black;background-color:white;}","latexPre":"","latexPost":"","req":[[0,"all",[0]]]}}"""
        val decksJson = """{"$deckId":{"id":$deckId,"name":"$escDeck","mod":$nowSec,"usn":-1,"lrnToday":[0,0],"revToday":[0,0],"newToday":[0,0],"timeToday":[0,0],"collapsed":false,"desc":"","dyn":0,"conf":1},"1":{"id":1,"name":"Default","mod":$nowSec,"usn":0,"lrnToday":[0,0],"revToday":[0,0],"newToday":[0,0],"timeToday":[0,0],"collapsed":false,"desc":"","dyn":0,"conf":1}}"""
        val confJson = """{"activeDecks":[$deckId],"curDeck":$deckId,"newSpread":0,"collapseTime":1200,"timeLim":0,"estTimes":true,"dueCounts":true,"curModel":"$modelId","nextPos":1,"sortType":"noteFld","sortBackwards":false,"addToCur":true}"""
        val dconfJson = """{"1":{"id":1,"name":"Default","replayq":true,"lapse":{"delays":[10],"mult":0,"minInt":1,"leechFails":8,"leechAction":0},"rev":{"perDay":200,"ease4":1.3,"fuzz":0.05,"minSpace":1,"ivlFct":1,"maxIvl":36500},"timer":0,"maxTaken":60,"usn":0,"new":{"delays":[1,10],"ints":[1,4,7],"initialFactor":2500,"separate":true,"order":1,"perDay":20},"mod":0,"autoplay":true}}"""

        db.execSQL(
          "INSERT INTO col VALUES (1,?,?,?,?,?,?,0,?,?,?,?,'{}')",
          arrayOf<Any>(nowSec, nowMs, nowMs, 11, 0, 0, confJson, modelsJson, decksJson, dconfJson),
        )

        safeCards.forEachIndexed { idx, spec ->
          val noteId = nowMs + idx * 2L + 1L
          val cardId = noteId + 1L
          val guid = stableGuid(namespace,spec.sourceId.ifBlank { "manual/$idx" })
          val flds = "${spec.front}\u001f${spec.back}"
          val csum = computeAnkiFieldChecksum(spec.front)
          db.execSQL(
            "INSERT INTO notes VALUES (?,?,?,?,?,?,?,?,?,0,'')",
            arrayOf<Any>(noteId, guid, modelId, nowSec, -1, " ${spec.tags} ", flds, spec.front, csum),
          )
          val queue = if (spec.reps > 0) 2 else 0
          val type = if (spec.reps > 0) 2 else 0
          db.execSQL(
            "INSERT INTO cards VALUES (?,?,?,0,?,-1,?,?,?, ?,2500,?,?,0,0,0,0,'')",
            arrayOf<Any>(cardId, noteId, deckId, nowSec, type, queue, idx + 1, spec.intervalDays, spec.reps, spec.lapses),
          )
        }
      } finally {
        db.close()
      }

      val apkgBytes = buildApkgZipBytes(tempDb.readBytes())
      outputStream.use { it.write(apkgBytes) }
      safeCards.size
    } finally {
      tempDb.delete()
    }
  }
}
