package com.mynote.app.data

import java.io.*
import java.security.MessageDigest
import kotlinx.coroutines.delay

internal class DocumentModeProblem(message: String) : IOException(message)

// Retry opening only. Never repeat an operation once a descriptor has been handed out.
internal suspend fun <T : Any> openSyncDocument(writable: Boolean, guard: () -> Unit,
  pause: suspend (Long) -> Unit = { delay(it) }, open: () -> T?): T {
  for (wait in listOf(350L,1200L,0L)) {
    guard()
    try { open()?.let { return it } } catch (_: FileNotFoundException) { }
    if (wait > 0) pause(wait)
  }
  if (writable) throw DocumentModeProblem("保存先で読み書きを開始できません。接続と編集権限を確認し、再試行しても失敗する場合は互換モードをお試しください")
  throw DocumentModeProblem("保存先から読み込めません。ファイルを移動していないか、保存先で開けるか確認し、再試行してください")
}

// Opt-in for providers exposing sequential streams only. No cloud compare-and-swap
// exists here. Recheck every byte immediately before and after writing.
internal class StreamVault(private val directory: File, private val read: () -> InputStream,
  private val write: () -> OutputStream, private val guard: () -> Unit = {},
  private val staged: File) {
  private fun scan(input: InputStream, copy: OutputStream? = null): Pair<Long,String> = input.use {
    val hash = MessageDigest.getInstance("SHA-256")
    val buffer = ByteArray(128*1024)
    var total = 0L
    while (true) {
      guard()
      val n = it.read(buffer)
      if (n < 0) break
      vaultCheck(n > 0)
      if (copy != null && total % (1024*1024) < buffer.size)
        vaultCheck(directory.usableSpace > 4L*1024*1024,"互換モードの作業用空き容量が不足しています")
      copy?.write(buffer,0,n)
      hash.update(buffer,0,n)
      total += n
    }
    total to hash.digest().vaultHex()
  }

  private fun snapshot() = try { read() } catch (_: FileNotFoundException) {
    throw VaultProblem("同期ファイルを読み込めません。保存先で表示できることを確認して再試行してください")
  }

  suspend fun <T> exchange(block: suspend (VaultFile) -> T): T {
    val work = File.createTempFile("stream-vault-", ".tmp",directory)
    try {
      val before = work.outputStream().use { scan(snapshot(),it) }
      val result = RandomAccessFile(work,"rw").use {
        block(VaultFile(it.channel,it.channel,guard))
      }
      guard()
      val after = scan(work.inputStream())
      if (after != before) {
        vaultCheck(after.first > before.first)
        work.revision69()
        vaultCheck(scan(staged.inputStream()) == after,
          "端末の保護コピーと一致しません。保存先には書き込んでいません")
        val original = MessageDigest.getInstance("SHA-256")
        work.inputStream().use { transferVault(it,object : OutputStream() {
          override fun write(b: Int) { original.update(b.toByte()) }
          override fun write(b: ByteArray,off: Int,len: Int) { original.update(b,off,len) }
        },before.first,guard) }
        vaultCheck(original.digest().vaultHex() == before.second)
        vaultCheck(scan(snapshot()) == before,CHANGED)
        guard()
        // Opening the destination may truncate it. Finish copying even if editing resumes.
        try {
          work.inputStream().use { input -> write().use { transferVault(input,it,after.first) } }
        } catch (_: IOException) {
          throw VaultProblem("書き込みが完了しませんでした。端末内のコピーは残っています。同期を解除せず再試行してください")
        }
      }
      vaultCheck(scan(snapshot()) == after,"保存先への反映を確認できません。同期を解除せず、少し待って再試行してください")
      return result
    } finally { work.delete() }
  }
}
