package com.mynote.app.data

import androidx.ink.strokes.StrokeInput
import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.common.model.RemoteModelManager
import com.google.mlkit.vision.digitalink.recognition.DigitalInkRecognition
import com.google.mlkit.vision.digitalink.recognition.DigitalInkRecognitionModel
import com.google.mlkit.vision.digitalink.recognition.DigitalInkRecognitionModelIdentifier
import com.google.mlkit.vision.digitalink.recognition.DigitalInkRecognizerOptions
import com.google.mlkit.vision.digitalink.recognition.Ink
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Offline handwriting-to-text recognizer backed by Google ML Kit Digital Ink Recognition (ja/en).
 */
object HandwritingRecognizer {

  suspend fun recognizeStrokes(
    strokes: List<TimedStroke>,
    languageTag: String = "ja",
  ): Result<String> = withContext(Dispatchers.IO) {
    if (strokes.isEmpty()) {
      return@withContext Result.failure(IllegalStateException("変換対象のストロークがありません。"))
    }
    try {
      val identifier = DigitalInkRecognitionModelIdentifier.fromLanguageTag(languageTag)
        ?: DigitalInkRecognitionModelIdentifier.fromLanguageTag("en-US")
        ?: return@withContext Result.failure(IllegalStateException("認識言語モデルを初期化できませんでした。"))

      val model = DigitalInkRecognitionModel.builder(identifier).build()
      val remoteManager = RemoteModelManager.getInstance()
      val isDownloaded = awaitTask(remoteManager.isModelDownloaded(model))
      if (!isDownloaded) {
        val conditions = DownloadConditions.Builder().build()
        awaitTask(remoteManager.download(model, conditions))
      }

      val inkBuilder = Ink.builder()
      val reusable = StrokeInput()
      for (timed in strokes) {
        val stroke = timed.stroke
        val inp = stroke.inputs
        if (inp.size <= 0) continue
        val strokeBuilder = Ink.Stroke.builder()
        for (i in 0 until inp.size) {
          inp.populate(i, reusable)
          strokeBuilder.addPoint(
            Ink.Point.create(
              reusable.x,
              reusable.y,
              timed.timestampMs + reusable.elapsedTimeMillis,
            ),
          )
        }
        inkBuilder.addStroke(strokeBuilder.build())
      }

      val ink = inkBuilder.build()
      if (ink.strokes.isEmpty()) {
        return@withContext Result.failure(IllegalStateException("有効な手書き点データがありません。"))
      }

      val recognizer = DigitalInkRecognition.getClient(
        DigitalInkRecognizerOptions.builder(model).build(),
      )
      try {
        val result = awaitTask(recognizer.recognize(ink))
        val text = result.candidates.firstOrNull()?.text?.trim().orEmpty()
        if (text.isBlank()) {
          Result.failure(IllegalStateException("手書き文字を認識できませんでした。"))
        } else {
          Result.success(text)
        }
      } finally {
        recognizer.close()
      }
    } catch (e: Exception) {
      Result.failure(e)
    }
  }

  private suspend fun <T> awaitTask(task: com.google.android.gms.tasks.Task<T>): T =
    suspendCancellableCoroutine { cont ->
      task.addOnSuccessListener { res ->
        if (cont.isActive) cont.resume(res)
      }.addOnFailureListener { err ->
        if (cont.isActive) cont.resumeWithException(err)
      }
    }
}
