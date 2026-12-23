package com.mynote.app.data

import kotlinx.coroutines.sync.withLock
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.Uri
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * G-42: Wear OS Companion Voice Memo Receiver & Auto-Sync Bridge.
 * Accepts incoming voice memos via Android Wear Data Layer bridge / Broadcast Action
 * (`com.mynote.app.ACTION_WEAR_VOICE_MEMO`) or manual SAF/audio import into a dated note
 * with header, audio clip entry, and automatic Gemini / fallback transcript.
 */
object WearVoiceSyncManager {
  private val receiving = kotlinx.coroutines.sync.Mutex()

  private const val WEAR_INBOX_DIR = "wear_voice_inbox"

  data class WearMemoPayload(
    val recordedAtMs: Long,
    val title: String,
    val transcript: String,
    val audioFile: File? = null,
    val durationMs: Long = 0L,
  )

  fun formatDatedMemoHeading(recordedAtMs: Long): String {
    val fmt = SimpleDateFormat("yyyy/MM/dd HH:mm", Locale.JAPANESE)
    return "⌚ Wear 音声メモ (${fmt.format(Date(recordedAtMs))})"
  }

  suspend fun ingestWearMemoIntoNotebook(
    context: Context,
    repository: NotebookRepository,
    payload: WearMemoPayload,
    apiKey: String = "",
    geminiModel: String = DEFAULT_GEMINI_MODEL,
  ): Result<String> = withContext(Dispatchers.IO) {
    receiving.withLock { runCatching {
      val key = payload.audioFile?.let(::audioKey) ?: java.util.UUID.nameUUIDFromBytes((payload.recordedAtMs.toString()+"|"+payload.transcript+payload.title).toByteArray()).toString()
      val targetMeta = repository.listNotebooks()
        .firstOrNull { it.title == "Wear 音声メモ" && !it.isLocked && it.folderId == null }
        ?: repository.createNotebook(
          title = "Wear 音声メモ",
          mode = NotebookMode.PAGED,
          template = PaperTemplate.RULED,
          coverColorHex = COVER_COLOR_PRESETS[2],
        )

      val doc = repository.loadDocument(targetMeta.id) ?: error("ノートを開けません")
      val pageIdx = 0
      val page = doc.pages.getOrNull(pageIdx) ?: error("ページがありません")
      val objs = repository.loadPageObjects(targetMeta.id, page.id)

      if (doc.audioClips.any { it.fileName.startsWith("wear_audio_$key.") } ||
          (payload.audioFile==null && objs.textBoxes.any { it.id=="wear_$key" })) return@runCatching targetMeta.id
      var finalTranscript = payload.transcript.trim()
      if (finalTranscript.isBlank() && payload.audioFile != null && payload.audioFile.exists() && apiKey.isNotBlank()) {
        val aiRes = GeminiApiClient.transcribeAndSummarizeAudio(apiKey, geminiModel, payload.audioFile).getOrNull()
        if (aiRes != null) {
          finalTranscript = buildString {
            appendLine(aiRes.transcript)
            if (aiRes.summary.isNotBlank()) {
              appendLine("\n【要約】\n${aiRes.summary}")
            }
          }.trim()
        }
      }

      val nextY = (objs.textBoxes.maxOfOrNull { it.y + 120f } ?: 64f).coerceAtMost(960f)
      val heading = formatDatedMemoHeading(payload.recordedAtMs)
      val bodyText = buildString {
        appendLine(heading)
        if (payload.title.isNotBlank()) appendLine("件名: ${payload.title}")
        appendLine(finalTranscript.ifBlank { "(音声ファイルを保存しました。AI文字起こしまたは再生で確認できます)" })
      }.trimEnd()

      val newTextBox = TextBoxItem(id="wear_$key",
        x = 56f,
        y = nextY,
        widthDp = 660f,
        text = bodyText,
        fontSizeSp = 15f,
        textColorHex = 0xFF0F172AL,
        backgroundColorHex = 0xFFF1F5F9L,
      )
      val nextObjs = objs.copy(textBoxes = objs.textBoxes.filterNot { it.id == newTextBox.id } + newTextBox)
      repository.savePageObjects(targetMeta.id, page.id, nextObjs)

      if (payload.audioFile != null && payload.audioFile.exists()) {
        val destFileName = "wear_audio_$key.${payload.audioFile.extension.ifBlank { "m4a" }}"
        val dstAudio = repository.getAudioFile(targetMeta.id, destFileName)
        dstAudio.parentFile?.mkdirs()
        payload.audioFile.copyTo(dstAudio, overwrite = true)
        val clip = AudioClipMeta(
          title = heading,
          fileName = destFileName,
          pageIndex = pageIdx,
          startedAtMs = payload.recordedAtMs,
          durationMs = payload.durationMs,
          transcript = finalTranscript,
        )
        repository.saveEditorSnapshot(doc,doc.copy(audioClips = doc.audioClips + clip))
      } else {
        repository.saveEditorSnapshot(doc,doc.copy(meta = doc.meta.copy(updatedAtMs = System.currentTimeMillis())))
      }
      targetMeta.id
    } }
  }

  fun pending(context:Context):Uri? = File(context.noBackupFilesDir,WEAR_INBOX_DIR)
    .listFiles().orEmpty().filter { it.isFile && it.extension=="m4a" }
    .minByOrNull { it.lastModified() }?.let { Uri.fromFile(it) }

  suspend fun ingestAudioUriFromWatch(
    context: Context,
    repository: NotebookRepository,
    audioUri: Uri,
    title: String = "Wear 音声インポート",
    apiKey: String = "",
    geminiModel: String = DEFAULT_GEMINI_MODEL,
  ): Result<String> = withContext(Dispatchers.IO) {
    runCatching {
      val inbox = File(context.noBackupFilesDir, WEAR_INBOX_DIR).apply { mkdirs() }
      val tmpAudio = if(audioUri.scheme=="file") {
        val previous=File(requireNotNull(audioUri.path)).canonicalFile
        require(previous.parentFile==inbox.canonicalFile && previous.extension=="m4a")
        previous
      } else {
        val partial=File.createTempFile("watch-",".part",inbox)
        try {
          requireNotNull(context.contentResolver.openInputStream(audioUri)).use { inp ->
            partial.outputStream().use { out -> inp.copyTo(out) }
          }
          val ready=File(inbox,audioKey(partial)+".m4a")
          if(!ready.isFile) check(partial.renameTo(ready))
          ready
        } finally { partial.delete() }
      }
      require(tmpAudio.exists() && tmpAudio.length() > 0L) { "音声ファイルを読み込めません" }
      val result = ingestWearMemoIntoNotebook(
        context = context,
        repository = repository,
        payload = WearMemoPayload(
          recordedAtMs = System.currentTimeMillis(),
          title = title,
          transcript = "",
          audioFile = tmpAudio,
        ),
        apiKey = apiKey,
        geminiModel = geminiModel,
      ).getOrThrow()
      tmpAudio.delete()
      result
    }
  }
}

class WearVoiceSyncReceiver : BroadcastReceiver() {
  override fun onReceive(context: Context, intent: Intent) {
    if (intent.action != "com.mynote.app.ACTION_WEAR_VOICE_MEMO") return
    val pendingResult = goAsync()
    val transcript = intent.getStringExtra("extra_transcript").orEmpty()
    val title = intent.getStringExtra("extra_title").orEmpty()
    val audioPath = intent.getStringExtra("extra_audio_path")
    val recordedAt = intent.getLongExtra("extra_recorded_at_ms", System.currentTimeMillis())

    CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
      try {
        val repo = FileNotebookRepository.getInstance(context.applicationContext)
        val settings = repo.loadSettings()
        if (settings.wearSyncAutoCreateNotebook) {
          WearVoiceSyncManager.ingestWearMemoIntoNotebook(
            context = context.applicationContext,
            repository = repo,
            payload = WearVoiceSyncManager.WearMemoPayload(
              recordedAtMs = recordedAt,
              title = title,
              transcript = transcript,
              audioFile = audioPath?.let { File(it) },
            ),
            apiKey = settings.geminiApiKey,
            geminiModel = settings.geminiModel,
          ).onSuccess {
            context.getSharedPreferences("recent_actions", 0).edit()
              .putLong("watch_received", System.currentTimeMillis()).apply()
          }
        }
      } finally {
        pendingResult.finish()
      }
    }
  }
}
