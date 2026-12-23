package com.mynote.app.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.Base64
import java.util.Locale
import javax.net.ssl.SSLSocketFactory

/**
 * G-41: Email-to-Note Automatic Ingestion Engine (.eml MIME Parser + IMAPS Forwarding Inbox).
 * Supports multi-part MIME emails, RFC 2047 UTF-8 headers, base64/quoted-printable bodies,
 * HTML cleanup, inline image/PDF attachments, and direct IMAPS polling.
 */
object EmailToNoteManager {

  data class ParsedEmailMessage(
    val subject: String,
    val from: String,
    val date: String,
    val bodyText: String,
    val pdfAttachments: List<Pair<String, ByteArray>>,
    val imageAttachments: List<Pair<String, ByteArray>>,
  )

  fun decodeRfc2047(rawHeader: String): String {
    val pattern = Regex("""=\?([^?]+)\?([BQ])\?([^?]+)\?=""", RegexOption.IGNORE_CASE)
    val collapsed = rawHeader.replace(Regex("""\?=\s+=\?"""), "?==?")
    return pattern.replace(collapsed) { m ->
      val charset = runCatching { charset(m.groupValues[1]) }.getOrElse { Charsets.UTF_8 }
      val enc = m.groupValues[2].uppercase(Locale.US)
      val payload = m.groupValues[3]
      runCatching {
        if (enc == "B") {
          String(Base64.getDecoder().decode(payload), charset)
        } else {
          decodeQuotedPrintable(payload.replace('_', ' '), charset)
        }
      }.getOrElse { m.value }
    }
  }

  private fun decodeQuotedPrintable(input: String, cs: java.nio.charset.Charset = Charsets.UTF_8): String {
    val unfolded = input.replace("=\r\n", "").replace("=\n", "")
    val baos = ByteArrayOutputStream()
    var i = 0
    while (i < unfolded.length) {
      if (unfolded[i] == '=' && i + 2 < unfolded.length) {
        val hex = unfolded.substring(i + 1, i + 3)
        val b = hex.toIntOrNull(16)
        if (b != null) {
          baos.write(b)
          i += 3
          continue
        }
      }
      val chBytes = unfolded[i].toString().toByteArray(cs)
      baos.write(chBytes)
      i++
    }
    return String(baos.toByteArray(), cs)
  }

  /**
   * Parses a raw RFC 2822 `.eml` payload into subject/sender/body and extracted PDF/image attachments.
   */
  fun parseRawEmail(rawEmail: String): ParsedEmailMessage {
    val normalized = rawEmail.replace("\r\n", "\n")
    val splitIdx = normalized.indexOf("\n\n")
    val headerSection = if (splitIdx >= 0) normalized.substring(0, splitIdx) else normalized
    val bodySection = if (splitIdx >= 0) normalized.substring(splitIdx + 2) else ""

    val headers = parseHeaders(headerSection)
    val subject = decodeRfc2047(headers["subject"].orEmpty()).ifBlank { "無題の受信メール" }
    val from = decodeRfc2047(headers["from"].orEmpty())
    val date = headers["date"].orEmpty()

    val plainTexts = mutableListOf<String>()
    val htmlTexts = mutableListOf<String>()
    val pdfs = mutableListOf<Pair<String, ByteArray>>()
    val images = mutableListOf<Pair<String, ByteArray>>()

    fun handleLeafPart(partHeaders: Map<String, String>, partBody: String) {
      val ct = partHeaders["content-type"].orEmpty().lowercase(Locale.US)
      val cte = partHeaders["content-transfer-encoding"].orEmpty().lowercase(Locale.US)
      val cd = partHeaders["content-disposition"].orEmpty()

      val fileName = Regex("""(?:filename|name)\s*=\s*"?([^";\n]+)"?""", RegexOption.IGNORE_CASE)
        .find("$cd;$ct")?.groupValues?.getOrNull(1)?.let { decodeRfc2047(it.trim()) }

      when {
        ct.contains("application/pdf") || (fileName?.endsWith(".pdf", true) == true) -> {
          val bytes = decodeBinaryBody(partBody, cte)
          if (bytes.isNotEmpty()) pdfs += (fileName ?: "attachment_${pdfs.size + 1}.pdf") to bytes
        }
        ct.startsWith("image/") -> {
          val bytes = decodeBinaryBody(partBody, cte)
          if (bytes.isNotEmpty()) {
            val ext = ct.substringAfter("image/").substringBefore(';').ifBlank { "png" }
            images += (fileName ?: "image_${images.size + 1}.$ext") to bytes
          }
        }
        ct.contains("text/html") -> {
          val decoded = decodeTextBody(partBody, cte)
          val stripped = decoded
            .replace(Regex("(?is)<style.*?</style>"), " ")
            .replace(Regex("(?is)<script.*?</script>"), " ")
            .replace(Regex("(?i)<br\\s*/?>"), "\n")
            .replace(Regex("(?i)</p>|</div>"), "\n")
            .replace(Regex("<[^>]+>"), "")
            .trim()
          if (stripped.isNotEmpty()) htmlTexts += stripped
        }
        else -> {
          val decoded = decodeTextBody(partBody, cte).trim()
          if (decoded.isNotEmpty()) plainTexts += decoded
        }
      }
    }

    fun walkEntity(entityHeaders: Map<String, String>, entityBody: String) {
      val ct = entityHeaders["content-type"].orEmpty()
      val boundary = Regex("""boundary\s*=\s*"?([^";\s]+)"?""", RegexOption.IGNORE_CASE)
        .find(ct)?.groupValues?.getOrNull(1)
      if (!boundary.isNullOrBlank()) {
        val parts = entityBody.split("--$boundary")
        parts.drop(1).forEach { rawPart ->
          val trimmed = rawPart.trimStart('\n')
          if (trimmed.startsWith("--")) return@forEach
          val pSplit = trimmed.indexOf("\n\n")
          val pHdr = if (pSplit >= 0) parseHeaders(trimmed.substring(0, pSplit)) else emptyMap()
          val pBody = if (pSplit >= 0) trimmed.substring(pSplit + 2).trimEnd('\n') else trimmed
          walkEntity(pHdr, pBody)
        }
      } else {
        handleLeafPart(entityHeaders, entityBody)
      }
    }

    walkEntity(headers, bodySection)
    val finalBody = (plainTexts.ifEmpty { htmlTexts }).joinToString("\n\n").trim()

    return ParsedEmailMessage(
      subject = subject,
      from = from,
      date = date,
      bodyText = finalBody,
      pdfAttachments = pdfs,
      imageAttachments = images,
    )
  }

  private fun parseHeaders(raw: String): Map<String, String> {
    val map = LinkedHashMap<String, String>()
    var lastKey: String? = null
    raw.lines().forEach { line ->
      val prevKey = lastKey
      if ((line.startsWith(" ") || line.startsWith("\t")) && prevKey != null) {
        map[prevKey] = (map[prevKey].orEmpty() + " " + line.trim()).trim()
      } else {
        val idx = line.indexOf(':')
        if (idx > 0) {
          val k = line.substring(0, idx).trim().lowercase(Locale.US)
          val v = line.substring(idx + 1).trim()
          map[k] = v
          lastKey = k
        }
      }
    }
    return map
  }

  private fun decodeBinaryBody(body: String, cte: String): ByteArray = runCatching {
    if (cte.contains("base64")) {
      Base64.getDecoder().decode(body.replace(Regex("\\s+"), ""))
    } else {
      body.toByteArray(Charsets.UTF_8)
    }
  }.getOrElse { ByteArray(0) }

  private fun decodeTextBody(body: String, cte: String): String = when {
    cte.contains("base64") -> runCatching {
      String(Base64.getDecoder().decode(body.replace(Regex("\\s+"), "")), Charsets.UTF_8)
    }.getOrElse { body }
    cte.contains("quoted-printable") -> decodeQuotedPrintable(body, Charsets.UTF_8)
    else -> body
  }

  /**
   * Saves a parsed email into MyNote:
   * - If PDF attachments exist, imports the first PDF directly as a new notebook.
   * - Appends/creates an Inbox note containing the email header, body text, and attached images.
   */
  suspend fun ingestParsedEmailIntoRepository(
    context: Context,
    repository: NotebookRepository,
    email: ParsedEmailMessage,
    folderId: String? = null,
  ): Result<String> = withContext(Dispatchers.IO) {
    runCatching {
      if (email.pdfAttachments.isNotEmpty()) {
        val (pdfName, pdfBytes) = email.pdfAttachments.first()
        val tmpPdf = File.createTempFile("mail_",".pdf",context.cacheDir).apply {
          writeBytes(pdfBytes)
        }
        try {
          val imported = repository.importPdfFileNotebook(
            pdfFile = tmpPdf,
            title = email.subject.ifBlank { pdfName.substringBeforeLast('.') },
            folderId = folderId,
          )
          return@runCatching imported?.id ?: error("PDFを取り込めません。本文のみで再試行できます")
        } finally {
          tmpPdf.delete()
        }
      }

      val inboxTitle = "受信トレイ（メール転送）"
      val meta = repository.listNotebooks().firstOrNull { it.title == inboxTitle && !it.isLocked && it.folderId == folderId }
        ?: repository.createNotebook(
          title = inboxTitle,
          mode = NotebookMode.PAGED,
          template = PaperTemplate.RULED,
          coverColorHex = COVER_COLOR_PRESETS[4],
          folderId = folderId,
        )
      val doc = repository.loadDocument(meta.id) ?: error("受信トレイノートを開けません")
      val page = doc.pages.firstOrNull() ?: error("ページがありません")
      val objs = repository.loadPageObjects(meta.id, page.id)

      val textBlock = buildString {
        appendLine("📧 件名: ${email.subject}")
        if (email.from.isNotBlank()) appendLine("差出人: ${email.from}")
        if (email.date.isNotBlank()) appendLine("日時: ${email.date}")
        appendLine("────────────────")
        append(email.bodyText.ifBlank { "(本文なし)" })
      }
      val nextY = (objs.textBoxes.maxOfOrNull { it.y + 160f } ?: 56f).coerceAtMost(920f)
      val box = TextBoxItem(
        x = 56f,
        y = nextY,
        widthDp = 660f,
        text = textBlock,
        fontSizeSp = 14f,
        backgroundColorHex = 0xFFF8FAFC,
      )
      val newImages = email.imageAttachments.mapIndexed { idx, (name, bytes) ->
        val safeName = "mail_img_${System.currentTimeMillis()}_${idx}_${name.replace(Regex("[^A-Za-z0-9._-]"), "_")}"
        val dest = repository.resolveMediaFile(meta.id, safeName)
        dest.parentFile?.mkdirs()
        dest.writeBytes(bytes)
        ImageItem(
          fileName = safeName,
          x = 64f + idx * 140f,
          y = (nextY + 130f).coerceAtMost(960f),
          widthDp = 220f,
          heightDp = 160f,
          caption = email.subject,
        )
      }
      repository.savePageObjects(
        meta.id,
        page.id,
        objs.copy(textBoxes = objs.textBoxes + box, images = objs.images + newImages),
      )
      repository.saveEditorSnapshot(doc,doc.copy(meta = doc.meta.copy(updatedAtMs = System.currentTimeMillis())))
      meta.id
    }
  }

  /**
   * Connects via IMAPS (TLS port 993) using standard IMAP LOGIN/SEARCH UNSEEN/FETCH RFC822
   * to pull forwarded notes directly without OAuth servers.
   */
  suspend fun fetchUnseenEmailsOverImap(
    config: EmailToNoteConfig,
    password: String,
    maxMessages: Int = 5,
  ): Result<List<ParsedEmailMessage>> = withContext(Dispatchers.IO) {
    runCatching {
      require(config.imapHost.isNotBlank() && config.username.isNotBlank() && password.isNotBlank()) {
        "IMAP 接続情報（ホスト・メールアドレス・アプリパスワード）を入力してください"
      }
      val factory = SSLSocketFactory.getDefault()
      val socket = factory.createSocket(config.imapHost.trim(), config.imapPort)
      socket.soTimeout = 10_000
      val out = mutableListOf<ParsedEmailMessage>()
      socket.use { sock ->
        val reader = sock.getInputStream().bufferedReader(Charsets.UTF_8)
        val writer = sock.getOutputStream().bufferedWriter(Charsets.UTF_8)
        reader.readLine() // greeting

        fun sendCmd(tag: String, cmd: String): List<String> {
          writer.write("$tag $cmd\r\n")
          writer.flush()
          val resp = mutableListOf<String>()
          while (true) {
            val line = reader.readLine() ?: break
            resp += line
            if (line.startsWith("$tag ")) break
          }
          return resp
        }

        val loginResp = sendCmd("A1", """LOGIN "${config.username}" "${password.replace("\"", "\\\"")}"""")
        require(loginResp.lastOrNull()?.startsWith("A1 OK") == true) { "IMAP ログインに失敗しました" }

        sendCmd("A2", "SELECT INBOX")
        val searchResp = sendCmd("A3", "SEARCH UNSEEN")
        var budget=16*1024*1024
        val ids = searchResp
          .firstOrNull { it.startsWith("* SEARCH") }
          ?.removePrefix("* SEARCH")
          ?.trim()
          ?.split(Regex("\\s+"))
          ?.mapNotNull { it.toIntOrNull() }
          ?.takeLast(maxMessages)
          .orEmpty()

        ids.forEachIndexed { idx, msgSeq ->
          val tag = "F${idx + 1}"
          writer.write("$tag FETCH $msgSeq (BODY.PEEK[])\r\n")
          writer.flush()
          val rawBuf = StringBuilder()
          while (true) {
            val line = reader.readLine() ?: break
            if (line.startsWith("$tag ")) break
            if (!line.startsWith("* $msgSeq FETCH")) {
              budget-=line.length+1
              require(budget>=0) { "受信データが大きすぎます。メールを個別に読み込んでください" }
              rawBuf.appendLine(line)
            }
          }
          val parsed = parseRawEmail(rawBuf.toString())
          if (config.subjectTag.isBlank() || parsed.subject.contains(config.subjectTag, ignoreCase = true)) {
            out += parsed
          }
        }
        sendCmd("A9", "LOGOUT")
      }
      out
    }
  }
}
