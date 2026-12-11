package com.mynote.app

import com.mynote.app.data.KanariaModelManager
import com.mynote.app.data.KanariaOfflineTranscriber
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.security.MessageDigest
import kotlin.math.abs

class KanariaOfflineAsrTest {

  @get:Rule
  val tempFolder = TemporaryFolder()

  @Test
  fun resampleTo16kMono_downmixesStereoAndResamplesFrom48kHz() {
    // 4800 stereo frames = 9600 shorts = 0.1s at 48kHz -> expect 1600 samples at 16kHz
    val frames = 4800
    val stereo = ShortArray(frames * 2)
    for (i in 0 until frames) {
      stereo[i * 2] = 16_384
      stereo[i * 2 + 1] = 0
    }
    val out = KanariaOfflineTranscriber.resampleTo16kMono(stereo, sourceSampleRate = 48_000, channels = 2)
    assertEquals(1600, out.size)
    // Average of 0.5 and 0.0 is 0.25
    assertTrue(abs(out[100] - 0.25f) < 0.01f)
  }

  @Test
  fun enforceKanariaSegmentBounds_dropsTooShortAndSplitsTooLong() {
    val tooShort = FloatArray(1599) { 0.1f }
    assertTrue(KanariaOfflineTranscriber.enforceKanariaSegmentBounds(tooShort).isEmpty())

    val normal = FloatArray(32_000) { 0.1f } // 2s
    val normalChunks = KanariaOfflineTranscriber.enforceKanariaSegmentBounds(normal)
    assertEquals(1, normalChunks.size)
    assertEquals(32_000, normalChunks.first().size)

    val tooLong = FloatArray(520_000) { 0.1f } // 32.5s -> split into 30s (480k) + 2.5s (40k)
    val split = KanariaOfflineTranscriber.enforceKanariaSegmentBounds(tooLong)
    assertEquals(2, split.size)
    assertEquals(480_000, split[0].size)
    assertEquals(40_000, split[1].size)
  }

  @Test
  fun normalizeTokenTextAndTimestampFormatting() {
    assertEquals("00:05", KanariaOfflineTranscriber.formatTimestampMmSs(5_400L))
    assertEquals("02:15", KanariaOfflineTranscriber.formatTimestampMmSs(135_000L))
    assertEquals("こんにちは 世界", KanariaOfflineTranscriber.normalizeTokenText("▁こんにちは▁世界 "))
  }

  @Test
  fun kanariaModelSpecs_matchExpectedFilesAndTotalSize() {
    assertEquals(5, KanariaModelManager.SPECS.size)
    val expectedTotal = 264_416_316L + 11_796_276L + 10_748_942L + 45_861L + 643_854L
    assertEquals(expectedTotal, KanariaModelManager.TOTAL_MODEL_BYTES)
    assertTrue(KanariaModelManager.SPECS.any { it.fileName == "encoder.q8.onnx" && it.sha256 != null })
    assertTrue(KanariaModelManager.SPECS.any { it.fileName == "silero_vad.onnx" })
  }

  @Test
  fun isValidDownloadedFile_verifiesSizeAndSha256AndRejectsCorruptFiles() {
    val file = tempFolder.newFile("sample.onnx")
    val bytes = "kanaria-test-payload".toByteArray(Charsets.UTF_8)
    file.writeBytes(bytes)
    val sha = MessageDigest.getInstance("SHA-256")
      .digest(bytes)
      .joinToString("") { "%02x".format(it) }

    assertTrue(KanariaModelManager.isValidDownloadedFile(file, bytes.size.toLong(), sha))
    assertFalse(KanariaModelManager.isValidDownloadedFile(file, bytes.size.toLong() + 1, sha))
    assertFalse(KanariaModelManager.isValidDownloadedFile(file, bytes.size.toLong(), "0".repeat(64)))
  }

  @Test
  fun modelStateAndDeleteModelsInDir_updatesStateProperly() {
    val modelDir = tempFolder.newFolder("kanaria_test_dir")
    assertNull(KanariaModelManager.getInstalledPathsInDir(modelDir))

    // Empty/incomplete dir reports not installed
    File(modelDir, "tokens.txt").writeText("test")
    val partialState = KanariaModelManager.refreshStateInDir(modelDir)
    assertFalse(partialState.isInstalled)
    assertEquals(4L, partialState.installedBytes)

    // Delete cleans directory and resets state
    KanariaModelManager.deleteModelsInDir(modelDir)
    assertFalse(modelDir.exists())
    assertFalse(KanariaModelManager.state.value.isInstalled)
    assertEquals(0L, KanariaModelManager.state.value.installedBytes)
    assertNotNull(KanariaModelManager.state.value)
  }
}
