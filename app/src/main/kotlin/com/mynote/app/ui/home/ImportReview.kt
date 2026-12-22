package com.mynote.app.ui.home
import com.tom_roush.pdfbox.pdmodel.PDDocument

import android.content.Context
import androidx.compose.ui.draw.rotate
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

private data class Sample(val image: Bitmap? = null, val detail: String = "", val failed: Boolean = false, val pages: Int = 1,val sections:Int=1,val staged:File?=null,val access:PdfAccess?=null)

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
      val original=String(buffer,0,count).take(320)
      return Sample(detail = "原文（冒頭）\n"+original+"\n\n変換後の見本\n"+listOfNotNull(title, blocks.take(5).joinToString("\n") {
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
        OfficeAndEpubConverter.convertSectionsToPdf(sections = sections.take(1), outPdfFile = file, landscapeSlides = ext == "pptx")
        val preview = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use(::firstPage)
        return preview.copy(staged=stageSections(context.cacheDir,sections),sections=sections.size,detail = if(skipped==0) "先頭の見本 · 全${sections.size}章・スライド" else
          "このファイルの図・メディア等 $skipped 件は変換されません。図が必要な場合は元のアプリでPDFにして取り込んでください。")
      } finally { file.delete() }
    }
    ImportKind.PDF -> {
      val file=File.createTempFile("review_",".pdf",context.cacheDir)
      try {
        checkNotNull(resolver.openInputStream(uri)).use { input ->
          file.outputStream().use { input.transferLimited(it,256L*1024*1024) }
        }
        val status=probePdf(file,PageMeta(pdfPageIndex=0)).status
        val preview=try { ParcelFileDescriptor.open(file,ParcelFileDescriptor.MODE_READ_ONLY).use(::firstPage) }
          catch(ex:Exception){if(status==PdfAccess.LOCKED)return Sample(failed=true,detail="パスワードを解除したコピーを選んでください",access=status) else throw ex}
        return preview.copy(detail=preview.detail+" · 先頭ページ　"+status.message,access=status)
      } finally { file.delete() }
    }
    else -> return checkNotNull(resolver.openFileDescriptor(uri, "r")).use { firstPage(it, index) }
  }
}

@Composable
internal fun ImportReview(uri: Uri, kind: ImportKind, folder: String, dismiss: () -> Unit, repeat: () -> Unit, rescan: (Int) -> Unit = {}, scanner: (() -> Unit)? = null, busy: Boolean = false, notice: String? = null, accept: (Boolean,Uri,Int,Float,Int,String,File?) -> Unit) {
  var purpose by androidx.compose.runtime.saveable.rememberSaveable(uri){mutableStateOf("注釈")}
  val ctx = LocalContext.current
  var index by androidx.compose.runtime.saveable.rememberSaveable { mutableIntStateOf(0) }
  var order by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(intArrayOf()) }
  var turns by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(intArrayOf(0)) }
  var first by androidx.compose.runtime.saveable.rememberSaveable(uri){mutableStateOf("1")}
  var margin by androidx.compose.runtime.saveable.rememberSaveable(uri) { mutableFloatStateOf(24f) }
  val source=order.getOrNull(index)?:index
  val natural by produceState(0,uri){
    if(kind==ImportKind.PHOTO)value=withContext(Dispatchers.IO){photoAngle(ctx,uri)}
  }
  val angle=((turns.getOrNull(source)?:0)+natural)%360
  var preparing by remember {mutableStateOf(false)}
  var failure by remember {mutableStateOf(false)}
  val scope=rememberCoroutineScope()
  var highContrast by androidx.compose.runtime.saveable.rememberSaveable(uri) { mutableStateOf(false) }
  var allAgain by remember { mutableStateOf(false) }
  if (allAgain) AlertDialog(onDismissRequest = { allAgain = false },title = { Text("すべてのページを撮り直しますか？") },
    confirmButton = { TextButton({ allAgain = false; repeat() }) { Text("全ページを撮り直す") } },
    dismissButton = { TextButton({ allAgain = false }) { Text("戻る") } })
  var attempt by remember { mutableIntStateOf(0) }
  val result by produceState<Sample?>(null, uri, kind, attempt, source) {
    value = null
    value = try { withContext(Dispatchers.IO) { sample(ctx, uri, kind, source) } }
      catch (c: CancellationException) { throw c }
      catch (_: Exception) { Sample(failed = true) }
      catch (_: OutOfMemoryError) { Sample(detail = "メモリ不足です。ほかのアプリを閉じてから再読み込みしてください。", failed = true) }
  }
  val staged=result?.staged
  val handedOff=remember(staged){java.util.concurrent.atomic.AtomicBoolean()}
  DisposableEffect(staged){onDispose{if(!handedOff.get())staged?.delete()}}
  LaunchedEffect(result) {
    val count=result?.pages?:0
    if(kind==ImportKind.SCAN && count>0 && order.size!=count){
      order=IntArray(count){it}; turns=IntArray(count); index=index.coerceAtMost(count-1)
    }
  }
  if(preparing) {
    AlertDialog(onDismissRequest={},title={Text("スキャンを準備中")},confirmButton={TextButton(dismiss){Text("中止")}})
    return
  }
  AlertDialog(onDismissRequest = { if (!busy) dismiss() }, title = { Text(kind.title) }, text = {
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
      Text("新しいノートの保存先　$folder")
      if (kind == ImportKind.OFFICE) Text("本文をPDFに変換します。元のレイアウトや図は変わる場合があります。展開上限は全体256 MiB、本文合計24 MiB、各ファイル8 MiBです。")
      if(kind==ImportKind.OFFICE && (result?.sections?:1)>1) {
        Text("本文の展開上限は24MB、図を含む全体で256MBです。指定位置から新しいノートに保存します。")
        OutlinedTextField(first,{first=it.filter(Char::isDigit).take(5)},label={Text("取り込み開始位置 · 全${result?.sections}章・スライド")},singleLine=true)
        Text("中断した場合は続きの番号を指定できます。見本は先頭のページです。")
      }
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
                  Modifier.fillMaxWidth().height(150.dp).rotate(angle.toFloat()),colorFilter=if (contrast) androidx.compose.ui.graphics.ColorFilter.colorMatrix(matrix) else null)
              }
            }
          }
          Text(if (highContrast) "この写真を白黒に補正して保存します（長辺最大2560px）。" else "元の写真をそのまま保存します。")
          if (scanner != null) TextButton(scanner) { Text("書類スキャンで撮り直す") }
        }
      } else result?.image?.let { Image(it.asImageBitmap(), "${uri.lastPathSegment?.substringAfterLast('/').orEmpty()}　${index+1}ページ目", Modifier.fillMaxWidth().height(205.dp).rotate(angle.toFloat())) }
      if (result?.failed == true) {
        Text(result?.detail?.takeIf { it.isNotBlank() } ?: "見本を読み込めません。別ファイルを選ぶか見本なしで取り込めます。")
        TextButton({ attempt++ }) { Text("再読み込み") }
      } else Text(result?.detail.orEmpty())
      if (busy) Text("ページを入れ替えています…")
      notice?.let { Text(it) }
      if(kind==ImportKind.PDF) {
        Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(6.dp)){
          listOf("注釈","教材＋メモ","本文編集").forEach { item ->
            FilterChip(purpose==item,{purpose=item},{Text(item)},enabled=item!="本文編集" || result?.access==PdfAccess.READY)
          }
        }
      }
      if (kind == ImportKind.SCAN && !busy && result != null) {
        Row {
          TextButton({ index-- }, enabled = index > 0) { Text("前へ") }
          TextButton({ rescan(source) }) { Text("${index+1}枚目だけ撮り直す") }
          TextButton({ index++ }, enabled = index + 1 < (result?.pages ?: 0)) { Text("次へ") }
        }
      }
      if (!busy && (kind == ImportKind.PHOTO || kind == ImportKind.SCAN)) {
        if(failure) Text("並べ替えを保存できません。元の原稿は残っています。空き容量を確認してください")
        Row(Modifier.horizontalScroll(rememberScrollState())) {
          TextButton({turns=turns.copyOf().apply{this[source]=(this[source]+90)%360}},enabled=source in turns.indices){Text("右回転 · $angle°")}
          if(kind==ImportKind.PHOTO) {
            listOf(0f,24f,48f).forEach { v->FilterChip(margin==v,{margin=v},{Text(if(v==0f)"用紙に合わせる" else "余白 ${v.toInt()}")}) }
          } else {
            for(step in listOf(-1,1)) TextButton({
              val to=index+step
              order=order.copyOf().apply{this[index]=this[to];this[to]=source}
              index=to
            },enabled=index in order.indices && index+step in order.indices){Text(if(step<0)"前に移動" else "後ろに移動")}
          }
        }
        TextButton({ if (kind == ImportKind.PHOTO) repeat() else allAgain = true }) { Text(if (kind == ImportKind.PHOTO) "撮り直す" else "全ページを撮り直す") }
      }
    }
  }, confirmButton = { Button({ if(kind!=ImportKind.SCAN || (turns.all{it==0} && order.indices.all{order[it]==it})) {handedOff.set(true);accept(highContrast,uri,angle,margin,first.toIntOrNull()?:1,purpose,staged)}
    else if(!preparing) {
      preparing=true
      scope.launch {
        try { accept(false,arrangeScan(ctx,uri,order,turns),0,margin,1,purpose,null) }
        catch(c:CancellationException){throw c}
        catch(_:Exception){failure=true}
        catch(_:OutOfMemoryError){failure=true}
        finally { preparing=false }
      }
    } }, enabled = !(result?.failed==true && result?.access==PdfAccess.LOCKED) && (first.toIntOrNull()?:0) in 1..(result?.sections?:1) && result != null && !busy && (!highContrast || result?.image != null)) { Text("この場所に新規作成") } },
    dismissButton = { TextButton(dismiss, enabled = !busy) { Text("キャンセル") } })
}

// Work on a cache copy, keeping the original scanner result intact on failure.
internal suspend fun replaceScan(context: Context, original: Uri, replacement: Uri, index: Int): Uri =
  withContext(Dispatchers.IO) {
    val folder = File(context.cacheDir, "scan-review").apply { mkdirs() }
    val result = File.createTempFile("scan_", ".pdf", folder)
    val inputs = mutableListOf<File>()
    suspend fun copy(uri: Uri): File = File.createTempFile("part_", ".pdf", folder).also { file ->
      inputs.add(file)
      checkNotNull(context.contentResolver.openInputStream(uri)).use { input ->
        file.outputStream().use { input.transferLimited(it,256L*1024*1024) }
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

internal suspend fun arrangeScan(context:Context,uri:Uri,order:IntArray,turns:IntArray):Uri=withContext(Dispatchers.IO){
  val folder=File(context.cacheDir,"scan-review").apply{mkdirs()}
  val input=File.createTempFile("part_",".pdf",folder)
  val result=File.createTempFile("scan_",".pdf",folder)
  try {
    checkNotNull(context.contentResolver.openInputStream(uri)).use { stream ->
      input.outputStream().use { stream.transferLimited(it,256L*1024*1024) }
    }
    PDDocument.load(input).use { src ->
      require(order.sorted()==(0 until src.numberOfPages).toList() && order.isNotEmpty())
      PDDocument().use { out ->
        for(i in order){
          ensureActive()
          val p=src.getPage(i)
          out.importPage(p).apply { resources=p.resources; rotation=(p.rotation+turns[i])%360 }
        }
        out.save(result)
      }
    }
    ensureActive()
    Uri.fromFile(result)
  }catch(t:Throwable){result.delete();throw t}finally{input.delete()}
}

internal fun discardCapture(context:Context,uri:Uri) {
  if(uri.authority==context.packageName+".fileprovider" && uri.lastPathSegment?.matches(Regex("cam_[0-9]+[.]jpg"))==true)
    runCatching{context.contentResolver.delete(uri,null,null)}
}
internal fun photoAngle(context:Context,uri:Uri):Int=runCatching {
  context.contentResolver.openInputStream(uri)?.use {
    val exif=android.media.ExifInterface(it)
    when(exif.getAttributeInt(android.media.ExifInterface.TAG_ORIENTATION,1)){
      6->90
      8->270
      3->180
      else->0
    }
  }
}.getOrNull()?:0
