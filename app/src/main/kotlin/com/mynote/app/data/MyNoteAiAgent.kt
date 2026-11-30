package com.mynote.app.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

sealed interface AgentAction {
  data class InsertPage(val afterCurrent: Boolean = true, val templateName: String? = null) : AgentAction
  data class SelectTool(val toolName: String) : AgentAction
  data class SetPenColor(val colorHex: Long) : AgentAction
  data class CreateTable(val rows: Int = 3, val cols: Int = 3) : AgentAction
  data object ToggleAllTapes : AgentAction
  data class StartPomodoro(val minutes: Int = 25) : AgentAction
  data class OpenMiniBrowser(val queryOrUrl: String) : AgentAction
  data class GenerateSvgStamp(val prompt: String) : AgentAction
  data class SwitchLayoutMode(val modeName: String) : AgentAction
  data object DeleteCurrentPage : AgentAction {
    const val REQUIRES_CONFIRMATION = true
  }
}

data class AgentTurnResult(
  val replyText: String,
  val actions: List<AgentAction>,
)

/**
 * Gemini-powered AI assistant providing:
 * - Item 33: In-app Function Calling Agent (maps natural language commands to Undoable UI actions)
 * - Item 21: Cross-notebook QA across all notes & PDFs with page-linked citations
 * - Item 28: Contextual English-to-Japanese translation overlay
 */
object MyNoteAiAgent {

  private const val BASE_URL = "https://generativelanguage.googleapis.com"

  private fun buildToolDeclarations(): JSONArray = JSONArray().apply {
    put(funcDecl("insert_page", "ページを現在位置の前後へ挿入", mapOf("after_current" to "boolean", "template_name" to "string")))
    put(funcDecl("select_tool", "編集ツールを切り替え(PEN/ERASER/LASSO/SHAPE/TAPE/LASER/PDF_TEXT_EDIT/PAN)", mapOf("tool_name" to "string")))
    put(funcDecl("set_pen_color", "ペン色を16進カラーコード(#RRGGBB)で変更", mapOf("hex_color" to "string")))
    put(funcDecl("create_table", "現在ページ中央へ表を追加", mapOf("rows" to "integer", "cols" to "integer")))
    put(funcDecl("toggle_all_tapes", "現在ページの暗記テープを一括で隠す/開く", emptyMap()))
    put(funcDecl("start_pomodoro", "集中タイマーを指定分数で開始", mapOf("minutes" to "integer")))
    put(funcDecl("open_mini_browser", "分割ミニブラウザでURLまたは検索語を開く", mapOf("query_or_url" to "string")))
    put(funcDecl("generate_svg_stamp", "図解SVGスタンプを生成して配置", mapOf("prompt" to "string")))
    put(funcDecl("switch_layout", "表示形式切替(VERTICAL_CONTINUOUS/SINGLE/TWO_PAGE_SPREAD/FOUR_PAGE_GRID)", mapOf("layout_mode" to "string")))
    put(funcDecl("delete_current_page", "現在ページを削除(確認ダイアログ必須)", emptyMap()))
  }

  private fun funcDecl(
    name: String,
    description: String,
    params: Map<String, String>,
  ): JSONObject {
    val props = JSONObject()
    params.forEach { (k, t) ->
      props.put(k, JSONObject().put("type", t.uppercase()))
    }
    return JSONObject()
      .put("name", name)
      .put("description", description)
      .put(
        "parameters",
        JSONObject()
          .put("type", "OBJECT")
          .put("properties", props),
      )
  }

  fun parseAgentResponse(responseJson: String): AgentTurnResult {
    val root = runCatching { Json.parseToJsonElement(responseJson).jsonObject }.getOrNull()
      ?: return AgentTurnResult("", emptyList())
    val parts = root["candidates"]
      ?.jsonArray?.firstOrNull()
      ?.jsonObject?.get("content")
      ?.jsonObject?.get("parts")
      ?.jsonArray
      ?: return AgentTurnResult("", emptyList())

    val texts = mutableListOf<String>()
    val actions = mutableListOf<AgentAction>()

    for (elem in parts) {
      val part = elem.jsonObject
      part["text"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }?.let { texts.add(it.trim()) }
      val fc = part["functionCall"]?.jsonObject ?: continue
      val args = fc["args"]?.jsonObject
      when (fc["name"]?.jsonPrimitive?.contentOrNull) {
        "insert_page" -> actions.add(
          AgentAction.InsertPage(
            afterCurrent = args?.get("after_current")?.jsonPrimitive?.booleanOrNull ?: true,
            templateName = args?.get("template_name")?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() },
          ),
        )
        "select_tool" -> actions.add(
          AgentAction.SelectTool(args?.get("tool_name")?.jsonPrimitive?.contentOrNull ?: "PEN"),
        )
        "set_pen_color" -> args?.get("hex_color")?.jsonPrimitive?.contentOrNull?.let { raw ->
          parseColorHex(raw)?.let { actions.add(AgentAction.SetPenColor(it)) }
        }
        "create_table" -> actions.add(
          AgentAction.CreateTable(
            rows = (args?.get("rows")?.jsonPrimitive?.intOrNull ?: 3).coerceIn(1, 8),
            cols = (args?.get("cols")?.jsonPrimitive?.intOrNull ?: 3).coerceIn(1, 8),
          ),
        )
        "toggle_all_tapes" -> actions.add(AgentAction.ToggleAllTapes)
        "start_pomodoro" -> actions.add(
          AgentAction.StartPomodoro((args?.get("minutes")?.jsonPrimitive?.intOrNull ?: 25).coerceIn(1, 90)),
        )
        "open_mini_browser" -> actions.add(
          AgentAction.OpenMiniBrowser(args?.get("query_or_url")?.jsonPrimitive?.contentOrNull.orEmpty()),
        )
        "generate_svg_stamp" -> actions.add(
          AgentAction.GenerateSvgStamp(args?.get("prompt")?.jsonPrimitive?.contentOrNull.orEmpty()),
        )
        "switch_layout" -> actions.add(
          AgentAction.SwitchLayoutMode(args?.get("layout_mode")?.jsonPrimitive?.contentOrNull ?: "VERTICAL_CONTINUOUS"),
        )
        "delete_current_page" -> actions.add(AgentAction.DeleteCurrentPage)
      }
    }
    return AgentTurnResult(replyText = texts.joinToString("\n"), actions = actions)
  }

  private fun parseColorHex(raw: String): Long? {
    val clean = raw.trim().removePrefix("#").removePrefix("0x")
    val rgb = clean.toLongOrNull(16) ?: return null
    return if (clean.length <= 6) (0xFF000000L or rgb) else rgb
  }

  suspend fun runAgentTurn(
    apiKey: String,
    model: String,
    userPrompt: String,
    stateSummary: String,
  ): Result<AgentTurnResult> = withContext(Dispatchers.IO) {
    val body = JSONObject().apply {
      put(
        "systemInstruction",
        JSONObject().put(
          "parts",
          JSONArray().put(
            JSONObject().put(
              "text",
              "あなたはノートアプリ MyNote の操作AIアシスタントです。ユーザーの要望に応じて登録済みのツール呼び出しで操作を実行し、日本語で簡潔に応答してください。現在の状態: $stateSummary",
            ),
          ),
        ),
      )
      put(
        "contents",
        JSONArray().put(
          JSONObject().put("parts", JSONArray().put(JSONObject().put("text", userPrompt))),
        ),
      )
      put(
        "tools",
        JSONArray().put(JSONObject().put("functionDeclarations", buildToolDeclarations())),
      )
    }
    postGeminiRaw(apiKey, model, body).mapCatching { parseAgentResponse(it) }
  }

  suspend fun askAcrossAllNotebooks(
    apiKey: String,
    model: String,
    question: String,
    snippets: List<CrossNotebookSnippet>,
  ): Result<String> = withContext(Dispatchers.IO) {
    if (snippets.isEmpty()) {
      return@withContext Result.failure(IllegalStateException("検索対象のノートテキストがありません。"))
    }
    val contextBlock = snippets.mapIndexed { idx, s ->
      "[${idx + 1}] ノート「${s.notebookTitle}」P.${s.pageIndex + 1}\n${s.text}"
    }.joinToString("\n---\n")

    val prompt = """
      以下はユーザーの複数ノートおよびPDFから抽出した関連抜粋です。
      これらを横断して質問に日本語でわかりやすく答え、参照した箇所ごとに必ず [ノート名 P.X] の形式で出典を付記してください。

      質問: $question

      参照抜粋:
      $contextBlock
    """.trimIndent()

    val body = JSONObject().put(
      "contents",
      JSONArray().put(JSONObject().put("parts", JSONArray().put(JSONObject().put("text", prompt)))),
    )
    postGeminiRaw(apiKey, model, body).mapCatching { extractFirstText(it) }
  }

  suspend fun translateToJapaneseOverlay(
    apiKey: String,
    model: String,
    sourceText: String,
  ): Result<String> = withContext(Dispatchers.IO) {
    val clean = sourceText.trim()
    if (clean.isEmpty()) return@withContext Result.failure(IllegalStateException("翻訳するテキストがありません。"))
    val prompt = """
      次の英文・資料テキストを自然な日本語に翻訳してください。専門用語がある場合は簡潔に補足を添え、ノート付箋として読みやすい長さで返してください。

      $clean
    """.trimIndent()
    val body = JSONObject().put(
      "contents",
      JSONArray().put(JSONObject().put("parts", JSONArray().put(JSONObject().put("text", prompt)))),
    )
    postGeminiRaw(apiKey, model, body).mapCatching { extractFirstText(it) }
  }

  private fun extractFirstText(rawJson: String): String {
    val root = JSONObject(rawJson)
    val parts = root.optJSONArray("candidates")
      ?.optJSONObject(0)
      ?.optJSONObject("content")
      ?.optJSONArray("parts")
      ?: return ""
    return buildString {
      for (i in 0 until parts.length()) {
        val t = parts.optJSONObject(i)?.optString("text").orEmpty()
        if (t.isNotBlank()) append(t)
      }
    }.trim()
  }

  private fun postGeminiRaw(
    apiKey: String,
    model: String,
    body: JSONObject,
  ): Result<String> {
    val cleanKey = apiKey.trim()
    if (cleanKey.isBlank()) {
      return Result.failure(IllegalStateException("Gemini APIキーが未設定です。設定から入力してください。"))
    }
    val safeModel = model.trim().ifBlank { DEFAULT_GEMINI_MODEL }
    if (!GeminiApiClient.isValidModelName(safeModel)) {
      return Result.failure(IllegalArgumentException("モデル名が不正です。"))
    }
    var conn: HttpURLConnection? = null
    return try {
      val encodedModel = URLEncoder.encode(safeModel, "UTF-8")
      val url = "$BASE_URL/v1beta/models/$encodedModel:generateContent"
      conn = (URL(url).openConnection() as HttpURLConnection).apply {
        requestMethod = "POST"
        connectTimeout = 20_000
        readTimeout = 45_000
        doOutput = true
        setRequestProperty("Content-Type", "application/json; charset=UTF-8")
        setRequestProperty("x-goog-api-key", cleanKey)
      }
      conn.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
      val code = conn.responseCode
      val stream = if (code in 200..299) conn.inputStream else conn.errorStream
      val resp = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
      if (code !in 200..299) {
        val errMsg = runCatching { JSONObject(resp).optJSONObject("error")?.optString("message") }.getOrNull()
        Result.failure(RuntimeException(errMsg ?: "Gemini HTTP $code"))
      } else {
        Result.success(resp)
      }
    } catch (e: Exception) {
      Result.failure(e)
    } finally {
      conn?.disconnect()
    }
  }
}
