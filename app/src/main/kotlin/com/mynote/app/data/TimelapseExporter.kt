package com.mynote.app.data

import kotlinx.coroutines.ensureActive

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import androidx.core.graphics.createBitmap
import androidx.core.graphics.withSave
import androidx.ink.rendering.android.canvas.CanvasStrokeRenderer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.OutputStream
import kotlin.math.roundToInt

/**
 * Exports chronological handwriting strokes ([TimedStroke]) into an animated GIF or H.264 MP4 video
 * for study timelapse playback and sharing (Spec Item 34).
 */
object TimelapseExporter {

  suspend fun exportGif(
    pageWidthDp: Float,
    pageHeightDp: Float,
    strokes: List<TimedStroke>,
    outputStream: OutputStream,
    maxFrames: Int = 28,
    speed:Int=1,
    backgroundColorInt: Int = Color.rgb(255, 254, 251),
  ): Result<Unit> = withContext(Dispatchers.IO) {
    val ordered = strokes.sortedBy { it.timestampMs }
    if (ordered.isEmpty()) {
      return@withContext Result.failure(IllegalStateException("タイムラプス出力する筆跡がありません。"))
    }
    try {
      val width = 480
      val height = ((480f * pageHeightDp / pageWidthDp.coerceAtLeast(1f)).roundToInt())
        .coerceIn(320, 800)
      val scale = width.toFloat() / pageWidthDp.coerceAtLeast(1f)
      val renderer = CanvasStrokeRenderer.create()
      val strokeMatrix = Matrix().apply { setScale(scale, scale) }

      val encoder = SimpleGifEncoder(width, height, delayMs = 90/speed.coerceIn(1,4))
      val frameIndices = buildFrameCutoffs(ordered.size, maxFrames)
      val bmp = createBitmap(width, height)
      val canvas = Canvas(bmp)
      canvas.drawColor(backgroundColorInt)

      try {
        var prevCutoff = 0
        for (cutoff in frameIndices) {
          kotlinx.coroutines.currentCoroutineContext().ensureActive()
          for (i in prevCutoff until cutoff) {
            canvas.withSave {
              concat(strokeMatrix)
              renderer.draw(canvas = this, stroke = ordered[i].stroke, strokeToScreenTransform = strokeMatrix)
            }
          }
          prevCutoff = cutoff
          encoder.addFrame(bmp)
        }
        // Hold final frame longer
        encoder.addFrame(bmp, delayMs = 900)
        encoder.writeTo(outputStream)
      } finally {
        bmp.recycle()
      }
      Result.success(Unit)
    } catch (e: Exception) {
      Result.failure(e)
    }
  }

  suspend fun exportMp4(
    pageWidthDp: Float,
    pageHeightDp: Float,
    strokes: List<TimedStroke>,
    outputFilePath: String,
    maxFrames: Int = 45,
    speed:Int=1,
    backgroundColorInt: Int = Color.rgb(255, 254, 251),
  ): Result<Unit> = withContext(Dispatchers.IO) {
    val ordered = strokes.sortedBy { it.timestampMs }
    if (ordered.isEmpty()) {
      return@withContext Result.failure(IllegalStateException("タイムラプス出力する筆跡がありません。"))
    }
    var codec: MediaCodec? = null
    var muxer: MediaMuxer? = null
    var inputSurface: android.view.Surface? = null
    var muxerStarted = false
    try {
      // H.264 requires even dimensions
      val width = 640
      val rawH = (640f * pageHeightDp / pageWidthDp.coerceAtLeast(1f)).roundToInt().coerceIn(480, 960)
      val height = rawH and 1.inv()
      val scale = width.toFloat() / pageWidthDp.coerceAtLeast(1f)
      val renderer = CanvasStrokeRenderer.create()
      val strokeMatrix = Matrix().apply { setScale(scale, scale) }

      val format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, width, height).apply {
        setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
        setInteger(MediaFormat.KEY_BIT_RATE, 1_500_000)
        setInteger(MediaFormat.KEY_FRAME_RATE, 12)
        setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
      }
      codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
      codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
      inputSurface = codec.createInputSurface()
      codec.start()

      muxer = MediaMuxer(outputFilePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
      var frame=0L
      val time={ frame++ * 1_000_000L / (12 * speed.coerceIn(1,4)) }
      var trackIndex = -1
      val bufferInfo = MediaCodec.BufferInfo()
      val frameCutoffs = buildFrameCutoffs(ordered.size, maxFrames) + List(10) { ordered.size }

      val bmp = createBitmap(width, height)
      val canvas = Canvas(bmp)
      canvas.drawColor(backgroundColorInt)

      try {
        var prevCutoff = 0
        for (cutoff in frameCutoffs) {
          kotlinx.coroutines.currentCoroutineContext().ensureActive()
          for (i in prevCutoff until cutoff) {
            canvas.withSave {
              concat(strokeMatrix)
              renderer.draw(canvas = this, stroke = ordered[i].stroke, strokeToScreenTransform = strokeMatrix)
            }
          }
          prevCutoff = cutoff

          val surfaceCanvas = inputSurface.lockCanvas(null)
          try {
            surfaceCanvas.drawBitmap(bmp, 0f, 0f, null)
          } finally {
            inputSurface.unlockCanvasAndPost(surfaceCanvas)
          }

          val nextTrack = drainEncoder(codec, muxer, bufferInfo, trackIndex, muxerStarted,time, endOfStream = false)
          if (nextTrack >= 0) {
            trackIndex = nextTrack
            muxerStarted = true
          }
        }

        codec.signalEndOfInputStream()
        val finalTrack = drainEncoder(codec, muxer, bufferInfo, trackIndex, muxerStarted,time, endOfStream = true)
        if (finalTrack >= 0) muxerStarted = true
      } finally {
        bmp.recycle()
      }
      Result.success(Unit)
    } catch (e: Exception) {
      Result.failure(e)
    } finally {
      runCatching { inputSurface?.release() }
      runCatching { codec?.stop() }
      runCatching { codec?.release() }
      if (muxerStarted) {
        runCatching { muxer?.stop() }
      }
      runCatching { muxer?.release() }
    }
  }

  private fun buildFrameCutoffs(totalStrokes: Int, maxFrames: Int): List<Int> {
    if (totalStrokes <= maxFrames) return (1..totalStrokes).toList()
    return (1..maxFrames).map { f ->
      ((f.toFloat() / maxFrames.toFloat()) * totalStrokes).roundToInt().coerceIn(1, totalStrokes)
    }.distinct()
  }

  private fun drainEncoder(
    codec: MediaCodec,
    muxer: MediaMuxer,
    info: MediaCodec.BufferInfo,
    trackIdx: Int,
    muxerStarted: Boolean,
    time:()->Long,
    endOfStream: Boolean,
  ): Int {
    var currentTrack = trackIdx
    var started = muxerStarted
    var iterations = 0
    while (iterations < 250) {
      iterations++
      val outIdx = codec.dequeueOutputBuffer(info, if (endOfStream) 10_000L else 0L)
      when {
        outIdx == MediaCodec.INFO_TRY_AGAIN_LATER -> {
          if (!endOfStream) break
        }
        outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
          if (!started) {
            currentTrack = muxer.addTrack(codec.outputFormat)
            muxer.start()
            started = true
          }
        }
        outIdx >= 0 -> {
          val encoded = codec.getOutputBuffer(outIdx)
          if (encoded != null && info.size > 0 && started && (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0) {
            encoded.position(info.offset)
            encoded.limit(info.offset + info.size)
            info.presentationTimeUs=time()
            muxer.writeSampleData(currentTrack, encoded, info)
          }
          codec.releaseOutputBuffer(outIdx, false)
          if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) break
        }
      }
    }
    return currentTrack
  }
}

/**
 * Compact pure-Kotlin animated GIF89a encoder using a quantized 256-color palette (6x6x6 + greys)
 * and LZW variable-bit-width compression.
 */
internal class SimpleGifEncoder(
  private val width: Int,
  private val height: Int,
  private val delayMs: Int = 100,
) {
  private val out = ByteArrayOutputStream()
  private var headerWritten = false
  private val palette = buildPalette()

  private fun buildPalette(): IntArray {
    val p = IntArray(256)
    var idx = 0
    // 6x6x6 RGB cube = 216 colors
    for (r in 0..5) {
      for (g in 0..5) {
        for (b in 0..5) {
          p[idx++] = Color.rgb(r * 51, g * 51, b * 51)
        }
      }
    }
    // 40 grayscale shades
    while (idx < 256) {
      val v = ((idx - 216) * 255 / 39).coerceIn(0, 255)
      p[idx++] = Color.rgb(v, v, v)
    }
    return p
  }

  fun addFrame(bitmap: Bitmap, delayMs: Int = this.delayMs) {
    if (!headerWritten) {
      writeHeader()
      headerWritten = true
    }
    val pixels = IntArray(width * height)
    bitmap.getPixels(pixels, 0, width, 0, 0, width, height)
    val indices = ByteArray(pixels.size)
    for (i in pixels.indices) {
      val px = pixels[i]
      val r = (px shr 16) and 0xFF
      val g = (px shr 8) and 0xFF
      val b = px and 0xFF
      val ri = (r * 5 + 127) / 255
      val gi = (g * 5 + 127) / 255
      val bi = (b * 5 + 127) / 255
      indices[i] = (ri * 36 + gi * 6 + bi).coerceIn(0, 215).toByte()
    }
    writeGraphicControlExt(delayMs)
    writeImageDesc()
    writeLzwPixels(indices)
  }

  fun writeTo(target: OutputStream) {
    if (!headerWritten) writeHeader()
    out.write(0x3B) // GIF Trailer
    target.write(out.toByteArray())
  }

  private fun writeHeader() {
    out.write("GIF89a".toByteArray(Charsets.US_ASCII))
    writeShort(width)
    writeShort(height)
    out.write(0xF7) // Global Color Table flag + 8-bit color + 256 entries (2^(7+1))
    out.write(0)
    out.write(0)
    for (color in palette) {
      out.write((color shr 16) and 0xFF)
      out.write((color shr 8) and 0xFF)
      out.write(color and 0xFF)
    }
    // Netscape 2.0 loop forever extension
    out.write(0x21)
    out.write(0xFF)
    out.write(11)
    out.write("NETSCAPE2.0".toByteArray(Charsets.US_ASCII))
    out.write(3)
    out.write(1)
    writeShort(0)
    out.write(0)
  }

  private fun writeGraphicControlExt(delayMs: Int) {
    out.write(0x21)
    out.write(0xF9)
    out.write(4)
    out.write(0x04)
    writeShort((delayMs / 10).coerceAtLeast(2))
    out.write(0)
    out.write(0)
  }

  private fun writeImageDesc() {
    out.write(0x2C)
    writeShort(0)
    writeShort(0)
    writeShort(width)
    writeShort(height)
    out.write(0)
  }

  private fun writeLzwPixels(indices: ByteArray) {
    val minCodeSize = 8
    out.write(minCodeSize)
    val lzwOut = LzwSubBlockWriter(out)
    val clearCode = 1 shl minCodeSize
    val eofCode = clearCode + 1
    var nextCode = eofCode + 1
    var codeSize = minCodeSize + 1
    var maxCode = 1 shl codeSize

    val table = HashMap<Long, Int>(4096)
    lzwOut.writeBits(clearCode, codeSize)

    var prefix = indices[0].toInt() and 0xFF
    for (i in 1 until indices.size) {
      val k = indices[i].toInt() and 0xFF
      val key = (prefix.toLong() shl 12) or k.toLong()
      val existing = table[key]
      if (existing != null) {
        prefix = existing
      } else {
        lzwOut.writeBits(prefix, codeSize)
        if (nextCode < 4096) {
          table[key] = nextCode++
          if (nextCode > maxCode && codeSize < 12) {
            codeSize++
            maxCode = 1 shl codeSize
          }
        } else {
          lzwOut.writeBits(clearCode, codeSize)
          table.clear()
          nextCode = eofCode + 1
          codeSize = minCodeSize + 1
          maxCode = 1 shl codeSize
        }
        prefix = k
      }
    }
    lzwOut.writeBits(prefix, codeSize)
    lzwOut.writeBits(eofCode, codeSize)
    lzwOut.flush()
    out.write(0)
  }

  private fun writeShort(v: Int) {
    out.write(v and 0xFF)
    out.write((v shr 8) and 0xFF)
  }

  private class LzwSubBlockWriter(private val target: ByteArrayOutputStream) {
    private var bitBuf = 0
    private var bitCount = 0
    private val block = ByteArray(255)
    private var blockLen = 0

    fun writeBits(code: Int, bits: Int) {
      bitBuf = bitBuf or (code shl bitCount)
      bitCount += bits
      while (bitCount >= 8) {
        appendByte(bitBuf and 0xFF)
        bitBuf = bitBuf ushr 8
        bitCount -= 8
      }
    }

    fun flush() {
      if (bitCount > 0) {
        appendByte(bitBuf and 0xFF)
        bitBuf = 0
        bitCount = 0
      }
      if (blockLen > 0) {
        target.write(blockLen)
        target.write(block, 0, blockLen)
        blockLen = 0
      }
    }

    private fun appendByte(b: Int) {
      block[blockLen++] = b.toByte()
      if (blockLen == 255) {
        target.write(255)
        target.write(block, 0, 255)
        blockLen = 0
      }
    }
  }
}
