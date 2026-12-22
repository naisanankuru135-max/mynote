package com.mynote.app.data

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * C-34 / G-31 / G-34 / G-35: Modular v3.5 AI Workflows backed by user-supplied Gemini API key.
 */
data class NoteCitationJump(
  val notebookId: String,
  val notebookTitle: String,
  val pageIndex: Int,
  val snippet: String,
  val sourceId:String?=null,
)

data class AskNotesCitationResult(
  val answer: String,
  val citations: List<NoteCitationJump>,
)

data class VideoChapterSummary(
  val timestampMs: Long,
  val timestampLabel: String,
  val title: String,
  val summary: String,
)

data class VideoAiAnalysisResult(
  val overview: String,
  val chapters: List<VideoChapterSummary>,
  val flashcards: List<Pair<String, String>>,
)

object V35AiWorkflows {

  /**
   * C-34: Cross-notebook QA returning an AI answer plus clickable `[notebookId, pageIndex]` citations.
   */
  suspend fun askCrossNotebooksWithCitations(
    apiKey: String,
    model: String,
    question: String,
    repository: NotebookRepository,
  ): Result<AskNotesCitationResult> = withContext(Dispatchers.IO) {
    val allNotebooks = repository.listNotebooks().take(25)
    val qTokens = question.lowercase()
      .split(Regex("[\\s、。・,?!？]+"))
      .filter { it.length >= 2 }
      .ifEmpty { listOf(question.trim()) }

    val scoredChunks = mutableListOf<Triple<Int, NoteCitationJump, String>>()
    for (meta in allNotebooks) {
      val doc = repository.loadDocument(meta.id) ?: continue
      doc.pages.forEachIndexed { pageIdx, page ->
        val objs = repository.loadPageObjects(meta.id, page.id)
        val combined = buildString {
          if (page.recognizedHandwritingText.isNotBlank()) appendLine(page.recognizedHandwritingText)
          objs.textBoxes.forEach { appendLine(it.text) }
          objs.stickyNotes.forEach { appendLine("${it.title}: ${it.body}") }
          objs.pdfHighlights.forEach { if (it.extractedText.isNotBlank()) appendLine(it.extractedText) }
        }.trim()
        if (combined.isBlank()) return@forEachIndexed
        val lower = combined.lowercase()
        val score = qTokens.sumOf { tok -> if (lower.contains(tok)) 2 else 0 } +
          if (meta.title.lowercase().contains(qTokens.first())) 1 else 0
        val snippet = combined.replace('\n', ' ').take(110)
        scoredChunks += Triple(
          score,
          NoteCitationJump(meta.id, meta.title, pageIdx, snippet, page.id),
          combined.take(700),
        )
      }
      if (doc.documentBlocks.isNotEmpty()) {
        val docText = doc.documentBlocks.joinToString("\n") { it.text }.take(900)
        if (docText.isNotBlank()) {
          val score = qTokens.sumOf { tok -> if (docText.lowercase().contains(tok)) 2 else 0 }
          scoredChunks += Triple(score, NoteCitationJump(meta.id, meta.title, 0, docText.take(110)), docText)
        }
      }
    }

    val topChunks = scoredChunks
      .sortedByDescending { it.first }
      .take(8)
    val selectedCitations = topChunks.mapIndexed { idx, (_, cite, _) -> cite to idx }
    val contextBlock = buildString {
      topChunks.forEachIndexed { idx, (_, cite, fullText) ->
        appendLine("[SRC_${idx + 1}] ノート: ${cite.notebookTitle} (P.${cite.pageIndex + 1})")
        appendLine(fullText)
        appendLine()
      }
    }.ifBlank { "(関連テキストが見つかりませんでした)" }

    val prompt = """
      以下はユーザーのノート群から検索された抜粋です。質問に対して正確に日本語で回答し、根拠となる参照番号 [SRC_1] などを本文中に明記してください。
      最後に必ず以下のJSON形式のみで返答してください:
      {"answer": "回答本文（[SRC_1]等を引用）", "used_sources": [1, 2]}

      質問: $question

      検索抜粋:
      $contextBlock
    """.trimIndent()

    val aiResult = GeminiApiClient.generateText(apiKey, model, prompt)
    aiResult.map { raw ->
      val cleaned = raw.removePrefix("```json").removePrefix("```").removeSuffix("```").trim()
      val parsed = runCatching { JSONObject(cleaned) }.getOrNull()
      val answerText = parsed?.optString("answer")?.takeIf { it.isNotBlank() } ?: raw
      val usedArr = parsed?.optJSONArray("used_sources")
      val usedCites = mutableListOf<NoteCitationJump>()
      if (usedArr != null) {
        for (i in 0 until usedArr.length()) {
          val srcIdx = usedArr.optInt(i, -1) - 1
          selectedCitations.firstOrNull { it.second == srcIdx }?.let { usedCites += it.first }
        }
      }
      AskNotesCitationResult(
        answer = answerText,
        citations = usedCites.ifEmpty { selectedCitations.take(3).map { it.first } },
      )
    }
  }

  /**
   * C-34: Extracts clean LaTeX from a handwritten math/matrix snippet via Gemini Vision (or offline fallback).
   */
  suspend fun recognizeMathToLatex(
    apiKey: String,
    model: String,
    cropBitmap: Bitmap?,
    recognizedPlainText: String,
  ): Result<String> {
    if (apiKey.isBlank() || cropBitmap == null) {
      val fallback = MathGraphHelper.plainMathToLatex(recognizedPlainText.ifBlank { "f(x) = x^2" })
      return Result.success(fallback)
    }
    return GeminiApiClient.analyzePageImage(
      apiKey = apiKey,
      model = model,
      bitmap = cropBitmap,
      instruction = """
        この手書き数式・行列画像を正確な LaTeX コード（$$...$$ や本文装飾は不要、純粋な LaTeX 数式コードのみ）に変換して出力してください。
        行列は \begin{pmatrix} ... \end{pmatrix} を使用してください。
      """.trimIndent(),
    ).map { it.trim().removePrefix("$$").removeSuffix("$$").removePrefix("$").removeSuffix("$").trim() }
  }

  /**
   * G-31: Editable AI Diagram Generator — produces editable ShapeItem + TextBoxItem nodes & connectors.
   */
  suspend fun generateEditableDiagram(
    apiKey: String,
    model: String,
    topicPrompt: String,
    originX: Float = 120f,
    originY: Float = 140f,
  ): Result<Pair<List<ShapeItem>, List<TextBoxItem>>> {
    val prompt = """
      次のテーマの概念図／フローチャートを最大6ノード・矢印コネクタ構造のJSONのみで出力してください（Markdown装飾なし）:
      テーマ: $topicPrompt
      JSON形式:
      {
        "nodes": [{"id":"n1","label":"タイトル","col":0,"row":0,"shape":"ROUNDED_RECT","color":"#E3F2FD"}],
        "edges": [{"from":"n1","to":"n2"}]
      }
    """.trimIndent()
    return GeminiApiClient.generateText(apiKey, model, prompt).mapCatching { raw ->
      val cleaned = raw.removePrefix("```json").removePrefix("```").removeSuffix("```").trim()
      val root = JSONObject(cleaned)
      val nodesArr = root.optJSONArray("nodes") ?: JSONArray()
      val edgesArr = root.optJSONArray("edges") ?: JSONArray()
      val shapes = mutableListOf<ShapeItem>()
      val textBoxes = mutableListOf<TextBoxItem>()
      val nodeCenters = mutableMapOf<String, Pair<Float, Float>>()

      val cellW = 210f
      val cellH = 120f
      val boxW = 160f
      val boxH = 64f
      val palette = listOf(0xFF2563EBL, 0xFF059669L, 0xFFD97706L, 0xFF7C3AEDL)

      for (i in 0 until nodesArr.length()) {
        val obj = nodesArr.optJSONObject(i) ?: continue
        val nid = obj.optString("id", "n$i")
        val label = obj.optString("label", "Node ${i + 1}")
        val col = obj.optInt("col", i % 2).coerceIn(0, 3)
        val row = obj.optInt("row", i / 2).coerceIn(0, 5)
        val x1 = originX + col * cellW
        val y1 = originY + row * cellH
        val x2 = x1 + boxW
        val y2 = y1 + boxH
        nodeCenters[nid] = ((x1 + x2) / 2f) to ((y1 + y2) / 2f)
        val strokeCol = palette[i % palette.size]
        val shapeType = when (obj.optString("shape").uppercase()) {
          "CIRCLE", "ELLIPSE" -> ShapeType.ELLIPSE
          "DIAMOND" -> ShapeType.DIAMOND
          else -> ShapeType.ROUNDED_RECT
        }
        shapes += ShapeItem(
          type = shapeType,
          x1 = x1,
          y1 = y1,
          x2 = x2,
          y2 = y2,
          strokeColorHex = strokeCol,
          strokeWidthDp = 2.5f,
          fillColorHex = strokeCol,
          fillAlpha = 0.14f,
        )
        textBoxes += TextBoxItem(
          x = x1 + 8f,
          y = y1 + 16f,
          widthDp = boxW - 16f,
          text = label,
          fontSizeSp = 13f,
          textColorHex = 0xFF0F172AL,
          isBold = true,
          textAlign = 1,
        )
      }

      for (j in 0 until edgesArr.length()) {
        val e = edgesArr.optJSONObject(j) ?: continue
        val from = nodeCenters[e.optString("from")] ?: continue
        val to = nodeCenters[e.optString("to")] ?: continue
        shapes += ShapeItem(
          type = ShapeType.ARROW,
          x1 = from.first,
          y1 = from.second + (if (to.second > from.second) boxH / 2f else 0f),
          x2 = to.first,
          y2 = to.second - (if (to.second > from.second) boxH / 2f else 0f),
          strokeColorHex = 0xFF334155L,
          strokeWidthDp = 2.4f,
          fillAlpha = 0f,
        )
      }
      shapes to textBoxes
    }
  }

  /**
   * G-35: Analyzes a local video file (via MediaMetadataRetriever sampled frames) OR YouTube URL
   * using Gemini multimodal Vision/Text to generate timestamped chapters + FSRS flashcards.
   */
  suspend fun analyzeVideoForSummaryAndFlashcards(
    context: Context,
    apiKey: String,
    model: String,
    videoUriOrUrl: String,
  ): Result<VideoAiAnalysisResult> = withContext(Dispatchers.IO) {
    val cleanUrl = videoUriOrUrl.trim()
    val isHttp = cleanUrl.startsWith("http://") || cleanUrl.startsWith("https://")
    var frameCollage: Bitmap? = null
    var durationMs = 0L

    if (!isHttp) {
      runCatching {
        val retriever = MediaMetadataRetriever()
        try {
          val uri = Uri.parse(cleanUrl)
          if (uri.scheme == "file" || uri.scheme == null) {
            retriever.setDataSource(uri.path ?: cleanUrl)
          } else {
            retriever.setDataSource(context, uri)
          }
          durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 60_000L
          val samplePts = listOf(0.15, 0.40, 0.65, 0.85).map { (durationMs * it).toLong() * 1000L }
          val frames = samplePts.mapNotNull { us ->
            retriever.getFrameAtTime(us, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
          }
          if (frames.isNotEmpty()) {
            val w = 640
            val h = 360 * frames.size
            val stitched = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val canvas = android.graphics.Canvas(stitched)
            frames.forEachIndexed { idx, f ->
              val scaled = Bitmap.createScaledBitmap(f, w, 360, true)
              canvas.drawBitmap(scaled, 0f, idx * 360f, null)
              scaled.recycle()
              f.recycle()
            }
            frameCollage = stitched
          }
        } finally {
          runCatching { retriever.release() }
        }
      }
    }

    val prompt = """
      次の講義・学習動画（${if (isHttp) "URL: $cleanUrl" else "長さ約 ${durationMs / 1000}秒 の動画キーフレーム"}）から、
      1) 全体要約 (overview)
      2) タイムスタンプ付き章立て (chapters: timestampSec, title, summary)
      3) 重要ポイントの暗記フラッシュカード (flashcards: front, back)
      を必ず以下のJSON形式のみで日本語生成してください:
      {
        "overview": "...",
        "chapters": [{"timestampSec": 0, "title": "導入", "summary": "..."}],
        "flashcards": [{"front": "用語/問い", "back": "解説/答え"}]
      }
    """.trimIndent()

    val aiRes = if (frameCollage != null) {
      GeminiApiClient.analyzePageImage(apiKey, model, frameCollage!!, prompt)
        .also { frameCollage?.recycle() }
    } else {
      GeminiApiClient.generateText(apiKey, model, prompt)
    }

    aiRes.map { raw ->
      val cleaned = raw.removePrefix("```json").removePrefix("```").removeSuffix("```").trim()
      val obj = runCatching { JSONObject(cleaned) }.getOrNull()
      val overview = obj?.optString("overview")?.takeIf { it.isNotBlank() } ?: raw
      val chaptersArr = obj?.optJSONArray("chapters") ?: JSONArray()
      val chapters = mutableListOf<VideoChapterSummary>()
      for (i in 0 until chaptersArr.length()) {
        val c = chaptersArr.optJSONObject(i) ?: continue
        val sec = c.optLong("timestampSec", i * 30L).coerceAtLeast(0L)
        chapters += VideoChapterSummary(
          timestampMs = sec * 1000L,
          timestampLabel = String.format("%02d:%02d", sec / 60L, sec % 60L),
          title = c.optString("title", "チャプター ${i + 1}"),
          summary = c.optString("summary", ""),
        )
      }
      val cardsArr = obj?.optJSONArray("flashcards") ?: JSONArray()
      val cards = mutableListOf<Pair<String, String>>()
      for (i in 0 until cardsArr.length()) {
        val f = cardsArr.optJSONObject(i) ?: continue
        val q = f.optString("front").trim()
        val a = f.optString("back").trim()
        if (q.isNotEmpty() && a.isNotEmpty()) cards += (q to a)
      }
      VideoAiAnalysisResult(overview = overview, chapters = chapters, flashcards = cards)
    }
  }
}
