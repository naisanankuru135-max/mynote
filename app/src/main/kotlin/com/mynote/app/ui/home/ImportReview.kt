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

internal fun paperContrast() = floatArrayOf(
  .39f,.76f,.15f,0f,-32f, .39f,.76f,.15f,0f,-32f, .39f,.76f,.15f,0f,-32f, 0f,0f,0f,1f,0f)

internal fun writeDocumentPhoto(context: Context, uri: Uri, dest: File) {
  val photo = checkNotNull(previewPhoto(context,uri,2560))
  try {
    val page = Bitmap.createBitmap(photo.width, photo.height, Bitmap.Config.ARGB_8888)
    try {
      val paint = android.graphics.Paint().apply {
        colorFilter = android.graphics.ColorMatrixColorFilter(paperContrast())
      }
      android.graphics.Canvas(page).drawBitmap(photo,0f,0f,paint)
      dest.outputStream().use { check(page.compress(Bitmap.CompressFormat.PNG,100,it)) }
    } finally { page.recycle() }
  } finally { photo.recycle() }
}

internal fun previewPhoto(context: Context, uri: Uri, limit: Int = 720): Bitmap? {
  val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
  context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
  if (options.outWidth <= 0 || options.outHeight <= 0) return null
  options.inJustDecodeBounds = false
  options.inSampleSize = 1
  while (maxOf(options.outWidth, options.outHeight) / options.inSampleSize > limit.coerceAtLeast(1)) options.inSampleSize *= 2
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
        var skipped = 0
        val sections = resolver.openInputStream(uri)?.use { stream ->
          OfficeAndEpubConverter.extractSectionsFromArchive(stream, ext) { skipped = it }
        }.orEmpty()
        require(sections.isNotEmpty())
        OfficeAndEpubConverter.convertSectionsToPdf(sections = sections, outPdfFile = file, landscapeSlides = ext == "pptx")
        val preview = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use(::firstPage)
        return if (skipped == 0) preview else preview.copy(detail =
          "このファイルの図・メディア等 $skipped 件は変換されません。図が必要な場合は元のアプリでPDFにして取り込んでください。")
      } finally { file.delete() }
    }
    else -> return checkNotNull(resolver.openFileDescriptor(uri, "r")).use { firstPage(it, index) }
  }
}

@Composable
internal fun ImportReview(uri: Uri, kind: ImportKind, folder: String, dismiss: () -> Unit, repeat: () -> Unit, rescan: (Int) -> Unit = {}, scanner: (() -> Unit)? = null, busy: Boolean = false, notice: String? = null, accept: (Boolean) -> Unit) {
  val ctx = LocalContext.current
  var index by androidx.compose.runtime.saveable.rememberSaveable { mutableIntStateOf(0) }
  var highContrast by remember(uri) { mutableStateOf(false) }
  var allAgain by remember { mutableStateOf(false) }
  if (allAgain) AlertDialog(onDismissRequest = { allAgain = false },title = { Text("すべてのページを撮り直しますか？") },
    confirmButton = { TextButton({ allAgain = false; repeat() }) { Text("全ページを撮り直す") } },
    dismissButton = { TextButton({ allAgain = false }) { Text("戻る") } })
  var attempt by remember { mutableIntStateOf(0) }
  val result by produceState<Sample?>(null, uri, kind, attempt, index) {
    value = null
    value = try { withContext(Dispatchers.IO) { sample(ctx, uri, kind, index) } }
      catch (c: CancellationException) { throw c }
      catch (_: Exception) { Sample(failed = true) }
      catch (_: OutOfMemoryError) { Sample(detail = "メモリ不足です。ほかのアプリを閉じてから再読み込みしてください。", failed = true) }
  }
  AlertDialog(onDismissRequest = { if (!busy) dismiss() }, title = { Text(kind.title) }, text = {
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
      Text("新しいノートの保存先　$folder")
      if (kind == ImportKind.OFFICE) Text("本文をPDFに変換します。元のレイアウトや図は変わる場合があります。")
      if (kind == ImportKind.MARKDOWN) Text("変換後の先頭5ブロックまでを表示します")
      if (result == null) LinearProgressIndicator(Modifier.fillMaxWidth())
      if (kind == ImportKind.PHOTO && result?.image != null) {
        val photo = result?.image
        if (photo != null) {
          Row {
            listOf(false,true).forEach { contrast ->
              Column(Modifier.weight(1f)) {
                FilterChip(highContrast == contrast, { highContrast = contrast },
                  label = { Text(if (contrast) "書類・白黒" else "元の写真") })
                val matrix = androidx.compose.ui.graphics.ColorMatrix(paperContrast())
                Image(photo.asImageBitmap(), if (contrast) "書類・白黒の仕上がり" else "元の写真",
                  Modifier.fillMaxWidth().height(150.dp),colorFilter=if (contrast) androidx.compose.ui.graphics.ColorFilter.colorMatrix(matrix) else null)
              }
            }
          }
          Text(if (highContrast) "この写真を白黒に補正して保存します（長辺最大2560px）。" else "元の写真をそのまま保存します。")
          if (scanner != null) TextButton(scanner) { Text("書類スキャンで撮り直す") }
        }
      } else result?.image?.let { Image(it.asImageBitmap(), "${uri.lastPathSegment?.substringAfterLast('/').orEmpty()}　${index+1}ページ目", Modifier.fillMaxWidth().height(205.dp)) }
      if (result?.failed == true) {
        Text(result?.detail?.takeIf { it.isNotBlank() } ?: "見本を読み込めません。別ファイルを選ぶか見本なしで取り込めます。")
        TextButton({ attempt++ }) { Text("再読み込み") }
      } else Text(result?.detail.orEmpty())
      if (busy) Text("ページを入れ替えています…")
      notice?.let { Text(it) }
      if (kind == ImportKind.SCAN && !busy && result != null) {
        Row {
          TextButton({ index-- }, enabled = index > 0) { Text("前へ") }
          TextButton({ rescan(index) }) { Text("${index+1}枚目だけ撮り直す") }
          TextButton({ index++ }, enabled = index + 1 < (result?.pages ?: 0)) { Text("次へ") }
        }
      }
      if (!busy && (kind == ImportKind.PHOTO || kind == ImportKind.SCAN)) {
        TextButton({ if (kind == ImportKind.PHOTO) repeat() else allAgain = true }) { Text(if (kind == ImportKind.PHOTO) "撮り直す" else "全ページを撮り直す") }
      }
    }
  }, confirmButton = { Button({ accept(highContrast) }, enabled = result != null && !busy && (!highContrast || result?.image != null)) { Text("この場所に新規作成") } },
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
