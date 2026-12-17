package com.mynote.app.ui.home
import com.tom_roush.pdfbox.pdmodel.PDDocument

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.mynote.app.data.*
import kotlinx.coroutines.*
import java.io.File
import kotlin.math.roundToInt

internal enum class ImportKind(val title: String) {
  PDF("PDFを取り込む"), PHOTO("写真を確認"), SCAN("スキャンを確認"),
  OFFICE("変換後のレイアウト"), MARKDOWN("文書を確認")
}

private data class Sample(val image: Bitmap? = null, val detail: String = "", val failed: Boolean = false, val pages: Int = 1)

private fun firstPage(descriptor: ParcelFileDescriptor, index: Int = 0): Sample = PdfRenderer(descriptor).use { pdf ->
  pdf.openPage(index).use { page ->
    val ratio = 520f / maxOf(1, page.width, page.height)
    val bmp = Bitmap.createBitmap((page.width * ratio).roundToInt().coerceAtLeast(1),
      (page.height * ratio).roundToInt().coerceAtLeast(1), Bitmap.Config.ARGB_8888)
    bmp.eraseColor(android.graphics.Color.WHITE)
    page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
    Sample(bmp, "${index + 1} / ${pdf.pageCount} ページ", pages = pdf.pageCount)
  }
}

internal fun previewPhoto(context: Context, uri: Uri): Bitmap? {
  val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
  context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
  if (options.outWidth <= 0 || options.outHeight <= 0) return null
  options.inJustDecodeBounds = false
  options.inSampleSize = 1
  while (maxOf(options.outWidth, options.outHeight) / options.inSampleSize > 720) options.inSampleSize *= 2
  return context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
}

private suspend fun sample(context: Context, uri: Uri, kind: ImportKind, index: Int): Sample {
  val resolver = context.contentResolver
  when (kind) {
    ImportKind.PHOTO -> return Sample(checkNotNull(previewPhoto(context, uri)))
    ImportKind.MARKDOWN -> {
      val buffer = CharArray(8192)
      val count = resolver.openInputStream(uri)?.bufferedReader()?.use { it.read(buffer) } ?: 0
      require(count > 0)
      val (title, blocks) = DocumentMarkdownHelper.fromMarkdown(String(buffer, 0, count))
      return Sample(detail = listOfNotNull(title, blocks.take(5).joinToString("\n") {
        it.type.displayName + "　" + (it.tableRows.firstOrNull()?.joinToString(" ｜ ") ?: it.text).take(70)
      }).joinToString("\n"))
    }
    ImportKind.OFFICE -> {
      val name = resolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
        if (it.moveToFirst()) it.getString(0) else null
      }.orEmpty()
      val ext = name.substringAfterLast(".").lowercase()
      val file = File.createTempFile("converted_", ".pdf", context.cacheDir)
      try {
        val sections = resolver.openInputStream(uri)?.use { OfficeAndEpubConverter.extractSectionsFromArchive(it, ext) }.orEmpty()
        require(sections.isNotEmpty())
        OfficeAndEpubConverter.convertSectionsToPdf(sections = sections, outPdfFile = file, landscapeSlides = ext == "pptx")
        return ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use(::firstPage)
      } finally { file.delete() }
    }
    else -> return checkNotNull(resolver.openFileDescriptor(uri, "r")).use { firstPage(it, index) }
  }
}

@Composable
internal fun ImportReview(uri: Uri, kind: ImportKind, folder: String, dismiss: () -> Unit, repeat: () -> Unit, rescan: (Int) -> Unit = {}, busy: Boolean = false, notice: String? = null, accept: () -> Unit) {
  val ctx = LocalContext.current
  var index by androidx.compose.runtime.saveable.rememberSaveable { mutableIntStateOf(0) }
  var attempt by remember { mutableIntStateOf(0) }
  val result by produceState<Sample?>(null, uri, kind, attempt, index) {
    value = null
    value = try { withContext(Dispatchers.IO) { sample(ctx, uri, kind, index) } }
      catch (c: CancellationException) { throw c }
      catch (_: Exception) { Sample(failed = true) }
      catch (_: OutOfMemoryError) { Sample(failed = true) }
  }
  AlertDialog(onDismissRequest = { if (!busy) dismiss() }, title = { Text(kind.title) }, text = {
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
      Text("新しいノートの保存先　$folder")
      if (kind == ImportKind.OFFICE) Text("本文をPDFに変換します。元のレイアウトや図は変わる場合があります。")
      if (kind == ImportKind.MARKDOWN) Text("変換後の先頭5ブロックまでを表示します")
      if (result == null) LinearProgressIndicator(Modifier.fillMaxWidth())
      result?.image?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxWidth().height(205.dp)) }
      if (result?.failed == true) {
        Text("プレビューを表示できません。元のファイルから取り込みを試すこともできます。")
        TextButton({ attempt++ }) { Text("再読み込み") }
      } else Text(result?.detail.orEmpty())
      if (busy) Text("ページを入れ替えています…")
      notice?.let { Text(it) }
      if (kind == ImportKind.SCAN && !busy && result != null) {
        Row {
          TextButton({ index-- }, enabled = index > 0) { Text("前へ") }
          TextButton({ rescan(index) }) { Text("この1枚を撮り直す") }
          TextButton({ index++ }, enabled = index + 1 < (result?.pages ?: 0)) { Text("次へ") }
        }
      }
      if (!busy && (kind == ImportKind.PHOTO || kind == ImportKind.SCAN)) {
        TextButton(repeat) { Text(if (kind == ImportKind.PHOTO) "撮り直す" else "全ページを撮り直す") }
      }
    }
  }, confirmButton = { Button(accept, enabled = result != null && !busy) { Text("この場所に新規作成") } },
    dismissButton = { TextButton(dismiss, enabled = !busy) { Text("キャンセル") } })
}

// Work on a cache copy, keeping the original scanner result intact on failure.
internal suspend fun replaceScan(context: Context, original: Uri, replacement: Uri, index: Int): Uri =
  withContext(Dispatchers.IO) {
    val folder = File(context.cacheDir, "scan-review").apply { mkdirs() }
    val result = File.createTempFile("scan_", ".pdf", folder)
    val inputs = mutableListOf<File>()
    fun copy(uri: Uri): File = File.createTempFile("part_", ".pdf", folder).also { file ->
      inputs.add(file)
      checkNotNull(context.contentResolver.openInputStream(uri)).use { input ->
        file.outputStream().use { input.copyTo(it) }
      }
    }
    try {
      PDDocument.load(copy(original)).use { source ->
        require(index in 0 until source.numberOfPages)
        PDDocument.load(copy(replacement)).use { fresh ->
          require(fresh.numberOfPages == 1)
          PDDocument().use { output ->
            repeat(source.numberOfPages) { n ->
              val p = if (index == n) fresh.getPage(0) else source.getPage(n)
              output.importPage(p).resources = p.resources
            }
            output.save(result)
          }
        }
      }
      Uri.fromFile(result)
    } catch (failure: Throwable) {
      result.delete()
      throw failure
    } finally { inputs.forEach { it.delete() } }
  }
