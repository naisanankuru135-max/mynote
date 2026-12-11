package com.mynote.app.data

import android.content.Context
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

data class KanariaModelSpec(
  val fileName: String,
  val url: String,
  val expectedSizeBytes: Long,
  val sha256: String?,
)

data class KanariaModelPaths(
  val encoder: File,
  val decoder: File,
  val joiner: File,
  val tokens: File,
  val vad: File,
) {
  val totalBytes: Long
    get() = encoder.length() + decoder.length() + joiner.length() + tokens.length() + vad.length()
}

data class KanariaModelState(
  val isInstalled: Boolean = false,
  val isDownloading: Boolean = false,
  val downloadedBytes: Long = 0L,
  val totalBytes: Long = KanariaModelManager.TOTAL_MODEL_BYTES,
  val installedBytes: Long = 0L,
  val currentFileName: String = "",
  val errorMessage: String? = null,
) {
  val progressFraction: Float
    get() = if (totalBytes <= 0L) 0f else (downloadedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
}

/**
 * Manages on-demand download, SHA-256 verification, storage, and deletion for
 * Parakeet Kanaria v1.0 (INT8 encoder + FP32 decoder/joiner, Apache 2.0) + Silero VAD.
 * Models are stored privately under [Context.getFilesDir]/asr_models/kanaria_v1_0.
 */
object KanariaModelManager {

  private const val MODEL_SUBDIR = "asr_models/kanaria_v1_0"
  private const val MAX_REDIRECTS = 8

  val SPECS: List<KanariaModelSpec> = listOf(
    KanariaModelSpec(
      fileName = "encoder.q8.onnx",
      url = "https://huggingface.co/Parakeet-Inc/kanaria/resolve/v1.0/onnx/v1_0/encoder.q8.onnx",
      expectedSizeBytes = 264_416_316L,
      sha256 = "462b7554baad4a64ec9272cfe5126904c296c5be7e6ca6ada9aa4709d33af115",
    ),
    KanariaModelSpec(
      fileName = "decoder.onnx",
      url = "https://huggingface.co/Parakeet-Inc/kanaria/resolve/v1.0/onnx/v1_0/decoder.onnx",
      expectedSizeBytes = 11_796_276L,
      sha256 = "c707b1ec5a984187731492ffe7fdcf71d07c3100d00994df95407dd0814b456b",
    ),
    KanariaModelSpec(
      fileName = "joiner.onnx",
      url = "https://huggingface.co/Parakeet-Inc/kanaria/resolve/v1.0/onnx/v1_0/joiner.onnx",
      expectedSizeBytes = 10_748_942L,
      sha256 = "d5adbd7cc44de800307c89b55dfc3f6aa7888b071c553e367618c563d5f9071e",
    ),
    KanariaModelSpec(
      fileName = "tokens.txt",
      url = "https://huggingface.co/Parakeet-Inc/kanaria/resolve/v1.0/onnx/v1_0/tokens.txt",
      expectedSizeBytes = 45_861L,
      sha256 = "591d1ef10411dda0bda1d01c3d7f17d3e6b9bdf4127b617186fae724fd1ba254",
    ),
    KanariaModelSpec(
      fileName = "silero_vad.onnx",
      url = "https://github.com/k2-fsa/sherpa-onnx/releases/download/asr-models/silero_vad.onnx",
      expectedSizeBytes = 643_854L,
      sha256 = null,
    ),
  )

  val TOTAL_MODEL_BYTES: Long = SPECS.sumOf { it.expectedSizeBytes }

  private val managerScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
  private val _state = MutableStateFlow(KanariaModelState())
  val state: StateFlow<KanariaModelState> = _state.asStateFlow()

  @Volatile private var activeDownloadJob: Job? = null

  fun modelDir(context: Context): File = File(context.applicationContext.filesDir, MODEL_SUBDIR)

  fun getInstalledPaths(context: Context): KanariaModelPaths? =
    getInstalledPathsInDir(modelDir(context))

  internal fun getInstalledPathsInDir(dir: File): KanariaModelPaths? {
    if (!dir.exists() || !dir.isDirectory) return null
    val enc = File(dir, "encoder.q8.onnx")
    val dec = File(dir, "decoder.onnx")
    val joi = File(dir, "joiner.onnx")
    val tok = File(dir, "tokens.txt")
    val vad = File(dir, "silero_vad.onnx")
    val allPresent = SPECS.all { spec ->
      val f = File(dir, spec.fileName)
      f.exists() && f.isFile && f.length() == spec.expectedSizeBytes
    }
    return if (allPresent) KanariaModelPaths(enc, dec, joi, tok, vad) else null
  }

  fun isInstalled(context: Context): Boolean = getInstalledPaths(context) != null

  fun refreshState(context: Context): KanariaModelState =
    refreshStateInDir(modelDir(context))

  internal fun refreshStateInDir(dir: File): KanariaModelState {
    val paths = getInstalledPathsInDir(dir)
    val installedBytes = if (dir.exists()) {
      SPECS.sumOf { spec -> File(dir, spec.fileName).takeIf { it.isFile }?.length() ?: 0L }
    } else 0L
    val current = _state.value
    val next = current.copy(
      isInstalled = paths != null,
      installedBytes = installedBytes,
      downloadedBytes = if (paths != null) TOTAL_MODEL_BYTES else current.downloadedBytes,
    )
    _state.value = next
    return next
  }

  fun startDownload(context: Context) {
    val dir = modelDir(context)
    if (activeDownloadJob?.isActive == true) return
    if (getInstalledPathsInDir(dir) != null) {
      refreshStateInDir(dir)
      return
    }
    activeDownloadJob = managerScope.launch {
      downloadToDir(dir)
    }
  }

  fun cancelDownload(context: Context? = null) {
    activeDownloadJob?.cancel()
    activeDownloadJob = null
    _state.update {
      it.copy(
        isDownloading = false,
        currentFileName = "",
        errorMessage = null,
      )
    }
    context?.let { refreshState(it) }
  }

  fun deleteModels(context: Context) {
    cancelDownload(null)
    KanariaOfflineTranscriber.releaseCache()
    val dir = modelDir(context)
    deleteModelsInDir(dir)
  }

  internal fun deleteModelsInDir(dir: File) {
    if (dir.exists()) {
      dir.deleteRecursively()
    }
    _state.value = KanariaModelState(
      isInstalled = false,
      isDownloading = false,
      downloadedBytes = 0L,
      totalBytes = TOTAL_MODEL_BYTES,
      installedBytes = 0L,
      currentFileName = "",
      errorMessage = null,
    )
  }

  internal suspend fun downloadToDir(dir: File): Result<KanariaModelPaths> = withContext(Dispatchers.IO) {
    try {
      dir.mkdirs()
      _state.update {
        it.copy(
          isDownloading = true,
          errorMessage = null,
          totalBytes = TOTAL_MODEL_BYTES,
        )
      }

      var completedBytes = 0L
      for (spec in SPECS) {
        coroutineContext.ensureActive()
        val finalFile = File(dir, spec.fileName)
        if (finalFile.exists() && isValidDownloadedFile(finalFile, spec.expectedSizeBytes, spec.sha256)) {
          completedBytes += spec.expectedSizeBytes
          _state.update { it.copy(downloadedBytes = completedBytes, currentFileName = spec.fileName) }
          continue
        }

        _state.update { it.copy(currentFileName = spec.fileName, downloadedBytes = completedBytes) }
        val partFile = File(dir, "${spec.fileName}.part")
        if (partFile.exists()) partFile.delete()

        downloadSingleFile(
          spec = spec,
          destPart = partFile,
          onBytesRead = { fileDownloaded ->
            _state.update {
              it.copy(
                downloadedBytes = (completedBytes + fileDownloaded).coerceAtMost(TOTAL_MODEL_BYTES),
                currentFileName = spec.fileName,
              )
            }
          },
        )

        if (!partFile.renameTo(finalFile)) {
          partFile.copyTo(finalFile, overwrite = true)
          partFile.delete()
        }
        completedBytes += spec.expectedSizeBytes
      }

      val installed = getInstalledPathsInDir(dir)
        ?: throw IOException("モデルファイルの検証に失敗しました。")
      _state.value = KanariaModelState(
        isInstalled = true,
        isDownloading = false,
        downloadedBytes = TOTAL_MODEL_BYTES,
        totalBytes = TOTAL_MODEL_BYTES,
        installedBytes = installed.totalBytes,
        currentFileName = "",
        errorMessage = null,
      )
      Result.success(installed)
    } catch (ce: CancellationException) {
      _state.update { it.copy(isDownloading = false, currentFileName = "") }
      throw ce
    } catch (e: Exception) {
      _state.update {
        it.copy(
          isDownloading = false,
          currentFileName = "",
          errorMessage = e.message ?: "モデルダウンロードに失敗しました",
        )
      }
      Result.failure(e)
    }
  }

  private suspend fun downloadSingleFile(
    spec: KanariaModelSpec,
    destPart: File,
    onBytesRead: (Long) -> Unit,
  ) = withContext(Dispatchers.IO) {
    var conn: HttpURLConnection? = null
    try {
      conn = openWithRedirects(spec.url)
      val code = conn.responseCode
      if (code !in 200..299) {
        throw IOException("${spec.fileName} のダウンロードに失敗しました (HTTP $code)")
      }
      val digest = MessageDigest.getInstance("SHA-256")
      var total = 0L
      val buf = ByteArray(64 * 1024)
      conn.inputStream.use { input ->
        destPart.outputStream().use { out ->
          while (true) {
            coroutineContext.ensureActive()
            val n = input.read(buf)
            if (n <= 0) break
            out.write(buf, 0, n)
            digest.update(buf, 0, n)
            total += n
            onBytesRead(total)
          }
        }
      }
      if (total != spec.expectedSizeBytes) {
        destPart.delete()
        throw IOException("${spec.fileName} のサイズが一致しません ($total / ${spec.expectedSizeBytes} B)")
      }
      val expectedHash = spec.sha256
      if (expectedHash != null) {
        val actualHash = digest.digest().joinToString("") { "%02x".format(it) }
        if (!actualHash.equals(expectedHash, ignoreCase = true)) {
          destPart.delete()
          throw IOException("${spec.fileName} の SHA-256 ハッシュ検証に失敗しました")
        }
      }
    } catch (e: Exception) {
      destPart.delete()
      throw e
    } finally {
      conn?.disconnect()
    }
  }

  private fun openWithRedirects(initialUrl: String): HttpURLConnection {
    var currentUrl = initialUrl
    var hops = 0
    while (hops < MAX_REDIRECTS) {
      val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
        instanceFollowRedirects = false
        connectTimeout = 20_000
        readTimeout = 60_000
        requestMethod = "GET"
        setRequestProperty("User-Agent", "MyNote-Android/4.0")
      }
      val code = conn.responseCode
      if (code == HttpURLConnection.HTTP_MOVED_TEMP ||
        code == HttpURLConnection.HTTP_MOVED_PERM ||
        code == HttpURLConnection.HTTP_SEE_OTHER ||
        code == 307 ||
        code == 308
      ) {
        val location = conn.getHeaderField("Location").orEmpty()
        conn.disconnect()
        if (location.isBlank()) {
          throw IOException("リダイレクト先URLが空です (HTTP $code)")
        }
        currentUrl = URL(URL(currentUrl), location).toString()
        hops++
      } else {
        return conn
      }
    }
    throw IOException("リダイレクト回数が上限を超えました")
  }

  internal fun isValidDownloadedFile(
    file: File,
    expectedSize: Long?,
    expectedSha256: String?,
  ): Boolean {
    if (!file.exists() || !file.isFile) return false
    if (expectedSize != null && file.length() != expectedSize) return false
    if (expectedSha256 == null) return file.length() > 0L
    val digest = MessageDigest.getInstance("SHA-256")
    val buf = ByteArray(64 * 1024)
    file.inputStream().use { input ->
      while (true) {
        val n = input.read(buf)
        if (n <= 0) break
        digest.update(buf, 0, n)
      }
    }
    val actual = digest.digest().joinToString("") { "%02x".format(it) }
    return actual.equals(expectedSha256, ignoreCase = true)
  }
}
