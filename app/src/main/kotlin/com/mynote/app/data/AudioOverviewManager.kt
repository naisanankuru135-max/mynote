package com.mynote.app.data

import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale
import java.util.UUID
import kotlin.coroutines.resume

/**
 * G-33: Audio Overview (Podcast-style Review Audio Generator & Offline Speech Synthesizer).
 * Generates a two-host conversational or structured lecture review script from selected notebooks,
 * then synthesizes playable speech via Android TextToSpeech (`synthesizeToFile`) with zero paid TTS APIs.
 */
object AudioOverviewManager {

  data class OverviewScriptResult(
    val title: String,
    val script: String,
  )

  suspend fun generatePodcastScript(
    apiKey: String,
    model: String,
    notebookTitlesAndTexts: List<Pair<String, String>>,
  ): OverviewScriptResult {
    val combinedSource = notebookTitlesAndTexts.joinToString("\n\n") { (t, body) ->
      "【ノート: $t】\n${body.take(2500)}"
    }.ifBlank { "学習ノートが選択されていません。" }

    if (apiKey.isNotBlank()) {
      val prompt = """
        以下の学習ノート内容をもとに、通学・移動中に耳だけで楽しく復習できる「2人掛け合いポッドキャスト音声概要台本（A先生・Bさん）」を自然な日本語で約800〜1200字で作成してください。
        記号やMarkdown装飾（** や #）は読み上げに適さないため使わず、会話文のみ出力してください。

        $combinedSource
      """.trimIndent()
      val aiReply = GeminiApiClient.generateText(apiKey, model, prompt).getOrNull()
      if (!aiReply.isNullOrBlank()) {
        val cleanScript = aiReply.replace("**", "").replace("#", "").trim()
        val title = notebookTitlesAndTexts.firstOrNull()?.first ?: "学習オーディオ概要"
        return OverviewScriptResult("$title 復習ポッドキャスト", cleanScript)
      }
    }

    // Deterministic offline fallback script when API key is not configured or offline
    val title = notebookTitlesAndTexts.joinToString(" & ") { it.first }.ifBlank { "MyNote 復習" }
    val fallbackScript = buildString {
      appendLine("こんにちは！ここからは「$title」の復習オーディオ概要をお届けします。")
      notebookTitlesAndTexts.forEachIndexed { idx, (nt, body) ->
        appendLine("${idx + 1}つ目のノートは「$nt」です。")
        val highlights = body.lines().map { it.trim() }.filter { it.length >= 4 }.take(8)
        if (highlights.isEmpty()) {
          appendLine("このノートには図版や手書きメモが記録されています。")
        } else {
          highlights.forEach { line -> appendLine("要点: $line。") }
        }
      }
      appendLine("以上で本日のオーディオ概要を終わります。お疲れさまでした。")
    }
    return OverviewScriptResult("$title オーディオ概要", fallbackScript)
  }

  /**
   * Synthesizes [script] to a local `.wav` file using Android's system [TextToSpeech] engine.
   */
  suspend fun synthesizeScriptToWav(
    context: Context,
    script: String,
    outWavFile: File,
    speechRate: Float = 1.05f,
  ): Result<File> = withContext(Dispatchers.Main) {
    suspendCancellableCoroutine { cont ->
      outWavFile.parentFile?.mkdirs()
      var tts: TextToSpeech? = null
      val utteranceId = "overview_${UUID.randomUUID()}"
      tts = TextToSpeech(context.applicationContext) { status ->
        if (status != TextToSpeech.SUCCESS) {
          tts?.shutdown()
          if (cont.isActive) cont.resume(Result.failure(IllegalStateException("TextToSpeech 初期化に失敗しました")))
          return@TextToSpeech
        }
        val engine = tts ?: return@TextToSpeech
        engine.language = Locale.JAPANESE
        engine.setSpeechRate(speechRate.coerceIn(0.6f, 1.8f))
        engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
          override fun onStart(id: String?) {}
          override fun onDone(id: String?) {
            engine.shutdown()
            if (cont.isActive) {
              if (outWavFile.exists() && outWavFile.length() > 44L) {
                cont.resume(Result.success(outWavFile))
              } else {
                cont.resume(Result.failure(IllegalStateException("音声ファイル生成が空でした")))
              }
            }
          }

          @Deprecated("Deprecated in Java")
          override fun onError(id: String?) {
            engine.shutdown()
            if (cont.isActive) cont.resume(Result.failure(IllegalStateException("音声合成エラー")))
          }
        })
        val cleanText = script.take(3900)
        val code = engine.synthesizeToFile(cleanText, null, outWavFile, utteranceId)
        if (code != TextToSpeech.SUCCESS) {
          engine.shutdown()
          if (cont.isActive) cont.resume(Result.failure(IllegalStateException("synthesizeToFile 失敗 ($code)")))
        }
      }
      cont.invokeOnCancellation { runCatching { tts?.shutdown() } }
    }
  }
}
