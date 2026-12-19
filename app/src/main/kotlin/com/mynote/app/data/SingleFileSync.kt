package com.mynote.app.data

import android.app.job.*
import android.content.*
import android.net.*
import android.provider.OpenableColumns
import java.io.*
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.encodeToString

internal data class VaultStatus(
  val name: String = "", val automatic: Boolean = true, val wifi: Boolean = false,
  val busy: Boolean = false, val message: String = "端末内のみ", val last: Long = 0,
  val failed: Boolean = false, val history: List<VaultVersion> = emptyList(),
)
internal data class VaultVersion(val anchor: VaultAnchor, val time: Long, val count: Int)

internal suspend fun <T> withVaultUri(context: Context, uri: Uri, writable: Boolean,
  checkActive: () -> Unit = {}, body: suspend (VaultFile) -> T): T {
  val fd = context.contentResolver.openFileDescriptor(uri, if (writable) "rw" else "r")
    ?: throw IOException("開けません")
  fd.use {
    // FileDescriptor constructors do not truncate the document. The provider owns the original fd.
    val input = android.os.ParcelFileDescriptor.AutoCloseInputStream(android.os.ParcelFileDescriptor.dup(fd.fileDescriptor))
    input.use {
      val reader = input.channel
      try { reader.position(reader.size()) }
      catch (_: IOException) { throw VaultProblem("この保存先は差分更新に非対応です。端末内の同期用ファイルを選んでください") }
      if (!writable) return body(VaultFile(reader,reader,checkActive))
      val output = android.os.ParcelFileDescriptor.AutoCloseOutputStream(android.os.ParcelFileDescriptor.dup(fd.fileDescriptor))
      output.use {
        val writer = output.channel
        // Android's local MediaProvider can hold its own lock on a newly created file.
        // Serialize MyNote writers across local URI aliases without locking provider internals.
        if (uri.authority in setOf("media", "com.android.providers.media.documents",
            "com.android.externalstorage.documents", "com.android.providers.downloads.documents")) {
          RandomAccessFile(File(context.noBackupFilesDir,"local-vault.lock"),"rw").use { gate ->
            val exclusive = gate.channel.tryLock() ?: throw IOException("使用中")
            try { return body(VaultFile(reader,writer,checkActive)) }
            finally { exclusive.release() }
          }
        }
        val lock = try { writer.tryLock() } catch (_: IOException) {
          throw VaultProblem("この保存先は書き込みロックに対応していません。端末内のファイルを選んでください")
        } ?: throw IOException("使用中")
        try { return body(VaultFile(reader,writer,checkActive)) }
        finally { lock.release() }
      }
    }
  }
}

internal object SingleFileSync {
  private const val JOB = 6801
  private const val PERIOD = 6802
  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
  private val mutex = Mutex()
  private val editors = AtomicInteger()
  val status = MutableStateFlow(VaultStatus())
  @Volatile private var connected = false
  @Volatile private var pending: Job? = null
  private fun archive(c: Context) = File(c.noBackupFilesDir,"offline-vault.mynote")
  private fun prefs(c: Context) = c.getSharedPreferences("one_file_v1",0)
  private fun jobInfo(c: Context, periodic: Boolean): JobInfo {
    val info = JobInfo.Builder(if (periodic) PERIOD else JOB, ComponentName(c,VaultSyncService::class.java))
      .setPersisted(true).setBackoffCriteria(30_000,JobInfo.BACKOFF_POLICY_EXPONENTIAL)
    if (prefs(c).getBoolean("wifi",false)) info.setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
    if (periodic) info.setPeriodic(30*60_000L) else info.setMinimumLatency(15_000)
    return info.build()
  }
  private fun schedule(c: Context, periodic: Boolean) {
    runCatching {
      val scheduler = c.getSystemService(JobScheduler::class.java) ?: return
      if (scheduler.getPendingJob(if (periodic) PERIOD else JOB) == null)
        scheduler.schedule(jobInfo(c,periodic))
    }
  }
  private fun cancel(c: Context) {
    pending?.cancel()
    c.getSystemService(JobScheduler::class.java)?.let { it.cancel(JOB); it.cancel(PERIOD) }
  }

  fun start(context: Context) {
    val c = context.applicationContext
    scope.launch {
      val p = prefs(c)
      connected = p.contains("uri")
      val auto = p.getBoolean("auto",true)
      if (!connected) {
        status.update { it.copy(automatic = auto,wifi = p.getBoolean("wifi",false)) }
        return@launch
      }
      status.update { it.copy(name = p.getString("name",null) ?: "MyNote.mynote",
        last = p.getLong("last",0), wifi = p.getBoolean("wifi",false), automatic = auto,
        message = if (auto) "更新を確認待ち" else "手動同期") }
      if (auto) {
        schedule(c,true)
        delay(1700)
        if (!run(c)) schedule(c,false)
      }
    }
  }

  fun enterEditor() { editors.incrementAndGet() }
  fun exitEditor(c: Context) { editors.decrementAndGet(); changed(c) }
  @Synchronized fun changed(context: Context) {
    if (!connected || editors.get() > 0) return
    val c = context.applicationContext
    pending?.cancel()
    pending = scope.launch {
      delay(1100)
      val p = prefs(c)
      if (!p.contains("uri")) return@launch
      status.update { if (it.busy || it.failed) it else it.copy(message = "未同期の変更があります") }
      if (!p.getBoolean("auto",true)) return@launch
      schedule(c,false)
      if (editors.get() == 0) {
        delay(2400)
        scope.launch { if (!run(c)) schedule(c,false) }
      }
    }
  }

  fun configure(context: Context, auto: Boolean, wifi: Boolean) {
    val c = context.applicationContext
    prefs(c).edit().putBoolean("auto",auto).putBoolean("wifi",wifi).apply()
    status.update { it.copy(automatic = auto,wifi = wifi) }
    cancel(c)
    if (auto && connected) start(c)
  }

  fun disconnect(context: Context) {
    val c = context.applicationContext
    scope.launch { mutex.withLock {
      connected = false
      cancel(c)
      val p = prefs(c)
      p.getString("uri",null)?.let { runCatching { c.contentResolver.releasePersistableUriPermission(Uri.parse(it),3) } }
      archive(c).delete()
      p.edit().clear().commit()
      status.value = VaultStatus()
    } }
  }
  fun link(context: Context, uri: Uri, create: Boolean) {
    val c = context.applicationContext
    scope.launch {
      mutex.withLock {
        try {
          vaultCheck(uri.scheme == "content","ファイル選択画面から選んでください")
          c.contentResolver.takePersistableUriPermission(uri,Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
          val p = prefs(c)
          if (p.contains("uri") && p.getString("uri","") != uri.toString()) throw VaultProblem("現在の同期を解除してから選んでください")
          val name = c.contentResolver.query(uri,arrayOf(OpenableColumns.DISPLAY_NAME),null,null,null)?.use {
            if (it.moveToFirst()) it.getString(0) else null
          } ?: "MyNote.mynote"
          p.edit().putString("uri",uri.toString()).putString("name",name).putBoolean("create",create).commit()
          status.update { it.copy(name = name,message = "同期を準備中",failed = false) }
          connected = true
          if (p.getBoolean("auto",true)) schedule(c,true)
        } catch (error: Exception) { fail(error); return@launch }
      }
      if (!run(c,manual = true) && status.value.automatic) schedule(c,false)
    }
  }
  fun now(context: Context, history: Boolean = false, restore: VaultAnchor? = null) {
    val c = context.applicationContext
    scope.launch {
      if (!run(c,true,history,restore) && status.value.automatic && !history && restore == null) schedule(c,false)
    }
  }
  private fun fail(error: Throwable) {
    val message = when (error) {
      is VaultProblem -> error.message.orEmpty()
      is SecurityException -> "読み書きの許可がありません。解除してから同じファイルを選び直してください"
      is FileNotFoundException -> "ファイルを開けません。保存先と接続を確認してください"
      is kotlinx.serialization.SerializationException -> "対応していない形式です。ファイルを確認してください"
      is OutOfMemoryError -> "メモリが足りません。ほかのアプリを閉じてください"
      else -> "同期未完了。空き容量・接続・保存先の読み書き対応を確認し再試行してください"
    }
    status.update { it.copy(message = message,failed = true,busy = false) }
  }

  suspend fun run(c: Context, manual: Boolean = false, history: Boolean = false, restore: VaultAnchor? = null): Boolean =
    withContext(Dispatchers.IO) {
      mutex.withLock {
        val p = prefs(c)
        val uri = p.getString("uri",null)?.let { Uri.parse(it) } ?: return@withLock true
        val auto = p.getBoolean("auto",true)
        if (!manual && !auto) return@withLock true
        if (!manual && editors.get() > 0) {
          status.update { it.copy(message = "編集終了後に同期します") }
          return@withLock false
        }
        connected = true
        val wifi = p.getBoolean("wifi",false)
        val job = currentCoroutineContext()
        var nextNetworkCheck = 0L
        fun guard() {
          job.ensureActive()
          vaultCheck(editors.get() == 0 && !WritingLoad.busy(),"編集中です。ノートを閉じてから同期します")
          if (wifi && !(history || restore != null && archive(c).isFile) && android.os.SystemClock.elapsedRealtime() >= nextNetworkCheck) {
            nextNetworkCheck = android.os.SystemClock.elapsedRealtime() + 1000
            val net = c.getSystemService(ConnectivityManager::class.java)
            vaultCheck(net?.getNetworkCapabilities(net.activeNetwork)?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true,
              "Wi-Fi接続待ちです。端末内の変更は保存されています")
          }
        }
        try {
          guard()
          status.update { it.copy(busy = true,failed = false,message = "同期ファイルを確認中…",history = emptyList()) }
          val repo = FileNotebookRepository.getInstance(c)
          val anchor = p.getString("anchor",null)?.let { vaultJson.decodeFromString<VaultAnchor>(it) }
          var create = p.getBoolean("create",false)
          if (history || restore != null) {
            suspend fun recover(vault: VaultFile) {
              if (restore != null) {
                val rev = vault.revision(restore.end)
                vaultCheck(rev.anchor() == restore)
                val n = VaultEngine(repo,vault,::guard).restore(rev)
                status.update { it.copy(message = "$n 冊を「復元・」の名前で追加しました") }
              } else {
                val versions = mutableListOf<VaultVersion>()
                var rev = vault.recoverLatest()
                while (versions.size < 8) {
                  vaultCheck(anchor == null || anchor.library == rev.head.library)
                  versions += VaultVersion(rev.anchor(),rev.head.time,rev.head.books.size)
                  if (rev.head.previous == 0L) break
                  rev = vault.revision(rev.head.previous)
                }
                status.update { it.copy(message = "保存した世代を選択",history = versions) }
              }
            }
            if (archive(c).isFile && archive(c).length() > 0L) {
              RandomAccessFile(archive(c),"r").use { recover(VaultFile(it.channel,it.channel,::guard)) }
            } else {
              if (wifi) {
                val net = c.getSystemService(ConnectivityManager::class.java)
                vaultCheck(net?.getNetworkCapabilities(net.activeNetwork)?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true,"Wi-Fi接続待ちです")
              }
              withVaultUri(c,uri,false,::guard) { recover(it) }
            }
            return@withLock true
          }
          val ticket = p.getString("prepared",null)?.let { vaultJson.decodeFromString<VaultAnchor>(it) }
          if (ticket != null && archive(c).isFile) {
            val resumed = withVaultUri(c,uri,true,::guard) { remote ->
              RandomAccessFile(archive(c),"r").use {
                remote.resumePrepared(VaultFile(it.channel,it.channel,::guard),ticket)
              }
            }
            if (resumed) {
              withVaultUri(c,uri,false,::guard) { vaultCheck(it.revision().anchor() == ticket) }
              create = false
              p.edit().putBoolean("create",false).remove("prepared").commit()
            } else {
              vaultCheck(!create,"別のファイルが見つかりました。同期を解除して保存先を確認してください")
              withVaultUri(c,uri,false,::guard) { vaultCheck(it.revision().head.library == ticket.library) }
              p.edit().remove("prepared").commit()
            }
          }
          val initial = withVaultUri(c,uri,false,::guard) {
            if (create) { vaultCheck(it.size() == 0L,"既存ファイルは初期化できません。「既存を開く」を選んでください"); null }
            else it.revision().anchor()
          }
          guard()
          val receipt = withVaultUri(c,uri,true,::guard) { vault ->
            vaultCheck(if (initial == null) vault.size() == 0L else vault.revision().anchor() == initial,
              "保存先が更新されました。再試行してください")
            status.update { it.copy(message = "変更を照合中…") }
            VaultEngine(repo,vault,::guard).sync(anchor,create,archive(c)) { prepared ->
              vaultCheck(p.edit().putString("prepared",vaultJson.encodeToString(prepared)).commit(),
                "端末の空き容量を確認してください")
            }
          }
          // Reopen after close: some providers publish only when the last descriptor closes.
          withVaultUri(c,uri,false) { vault ->
            vaultCheck(vault.revision().anchor() == receipt.anchor,"保存先で更新を確認できません。再試行してください")
          }
          val now = System.currentTimeMillis()
          p.edit().remove("prepared").putBoolean("create",false).putLong("last",now)
            .putString("anchor",vaultJson.encodeToString(receipt.anchor)).commit()
          val notice = when {
            receipt.conflicts > 0 -> "競合 ${receipt.conflicts} 冊を別のノートとして保持しました"
            receipt.sent == 0L && receipt.received == 0 -> "ファイルに変更はありません"
            else -> "ファイル更新済み　取込 ${receipt.received} 冊・追記 " + android.text.format.Formatter.formatShortFileSize(c,receipt.sent)
          }
          status.update { it.copy(message = notice,last = now,failed = false) }
          true
        } catch (cancel: CancellationException) { throw cancel }
        catch (e: Exception) { fail(e); false }
        catch (e: OutOfMemoryError) { fail(e); false }
        finally { status.update { it.copy(busy = false) } }
      }
    }
}

class VaultSyncService : JobService() {
  private val tasks = mutableMapOf<Int,Job>()
  override fun onStartJob(params: JobParameters): Boolean {
    tasks[params.jobId] = CoroutineScope(Dispatchers.Main + SupervisorJob()).launch {
      val success = SingleFileSync.run(applicationContext)
      tasks.remove(params.jobId)
      jobFinished(params,!success)
    }
    return true
  }
  override fun onStopJob(params: JobParameters): Boolean {
    tasks.remove(params.jobId)?.cancel()
    return true
  }
}
