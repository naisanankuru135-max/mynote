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
  val candidates:List<BranchBook> = emptyList(),
  val storage: StorageUsage? = null, val organizedAt: Long = 0,
  val name: String = "", val automatic: Boolean = true, val wifi: Boolean = false,
  val busy: Boolean = false, val message: String = "端末内のみ", val last: Long = 0,
  val kind: String = "file", val invite: String = "", val diagnosis: String = "",
  val devices: Map<String,Long> = emptyMap(), val device: String = "", val saved: Long = 0,
  val format: Int = 0,
  val stream: Boolean = false, val offerStream: Boolean = false,
  val delivery: String = "", val refresh: String = "", val awaiting: Boolean = false,
  val retained: List<VaultVersion> = emptyList(),
  val failed: Boolean = false, val history: List<VaultVersion> = emptyList(),
)
internal data class VaultVersion(val anchor: VaultAnchor, val time: Long, val count: Int, val retained: Boolean = false)

internal suspend fun <T> withVaultUri(context: Context, uri: Uri, writable: Boolean,
  checkActive: () -> Unit = {}, body: suspend (VaultFile) -> T): T {
  val fd = openSyncDocument(writable,checkActive) {
    try { context.contentResolver.openFileDescriptor(uri, if (writable) "rw" else "r") }
    catch (_: IllegalArgumentException) { throw DocumentModeProblem("保存先が通常の開き方に対応していません。互換モードをお試しください") }
  }
  fd.use {
    // FileDescriptor constructors do not truncate the document. The provider owns the original fd.
    val input = android.os.ParcelFileDescriptor.AutoCloseInputStream(android.os.ParcelFileDescriptor.dup(fd.fileDescriptor))
    input.use {
      val reader = input.channel
      try { reader.position(reader.size()) }
      catch (_: IOException) {
        // Some cloud providers return a pipe for "r" but a seekable descriptor for "rw".
        if (!writable) {
          input.close()
          fd.close()
          return withVaultUri(context,uri,true,checkActive,body)
        }
        throw DocumentModeProblem("位置指定の読み書きができない保存先です。端末の変更は保持しています")
      }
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
          throw DocumentModeProblem("この保存先は書き込みロックに対応していません。互換モードをお試しください")
        } ?: throw IOException("使用中")
        try { return body(VaultFile(reader,writer,checkActive)) }
        finally { lock.release() }
      }
    }
  }
}

internal object SingleFileSync {
  private const val WATCH = 6911
  private const val RECEIPT = 6912
  private const val JOB = 6801
  private const val PERIOD = 6802
  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
  private val mutex = Mutex()
  private val editors = AtomicInteger()
  val status = MutableStateFlow(VaultStatus())
  @Volatile private var connected = false
  @Volatile private var pending: Job? = null
  private fun archive(c: Context) = File(c.noBackupFilesDir,"offline-vault.mynote")
  private fun folderArchive(c: Context) = File(c.noBackupFilesDir,"folder-vault.mynote")
  private fun prefs(c: Context) = c.getSharedPreferences("one_file_v1",0)
  @Volatile private var foreground = false
  @Volatile private var host: WifiHost? = null
  private var watch: Job? = null
  private var observer: android.database.ContentObserver? = null
  private val pauseCounter=java.util.concurrent.atomic.AtomicLong()
  fun pauseFolder() { pauseCounter.incrementAndGet() }
  private var lastEpoch = -1L
  @Volatile private var quietUntil = 0L
  private var folderListing: Set<String>? = null
  private var listingExpires = 0L
  @Volatile private var nextRefresh = 0L
  private fun indexDir(c: Context) = File(c.cacheDir,"folder-index-695")
  private fun usage(p: SharedPreferences): StorageUsage? = if (!p.contains("files")) null else
    StorageUsage(p.getInt("files",0),p.getLong("bytes",0),p.getBoolean("estimate",false),
      p.getInt("groups",0),p.getInt("waiting",0),
      detail = if (p.contains("notes696")) UsageDetail(p.getLong("notes696",0),p.getLong("media696",0),p.getLong("history696",0)) else null,
      indexes = p.getLong("idx696",0), versions = p.getInt("versions696",0), waitingBytes = p.getLong("pending696",0),
      notice=p.getString("hold75","").orEmpty(),estimate=p.getLong("temp75",0),available=p.getLong("free75",0),ledgerBytes=p.getLong("ledger75",0))
  private fun saveUsage(p: SharedPreferences, u: StorageUsage) {
    p.edit().putString("hold75",u.notice).putLong("temp75",u.estimate).putLong("free75",u.available).putLong("ledger75",u.ledgerBytes)
      .putInt("files",u.count).putLong("bytes",u.bytes).putBoolean("estimate",u.unknown)
      .putLong("idx696",u.indexes).putInt("versions696",u.versions).putLong("pending696",u.waitingBytes)
      .apply { u.detail?.let { putLong("notes696",it.notes).putLong("media696",it.attachments).putLong("history696",it.history) } }
      .putInt("groups",u.groups).putInt("waiting",u.pending).apply {
        if (u.removed > 0) putLong("saved",u.reclaimed).putLong("organized",System.currentTimeMillis())
      }.apply()
    status.update { it.copy(storage = u,organizedAt = p.getLong("organized",0),saved = p.getLong("saved",0)) }
  }
  private val cleanup = java.util.concurrent.atomic.AtomicBoolean()
  private fun cleanupOnce(c: Context) {
    if (!cleanup.compareAndSet(false,true)) return
    indexDir(c).listFiles()?.filter { (it.isDirectory && it.name.startsWith("open-")) || (it.isFile && it.name.startsWith("snapshot-") && it.name.endsWith(".tmp")) }
      ?.forEach { it.deleteRecursively() }
    c.noBackupFilesDir.listFiles()?.filter {
      (it.name.startsWith("peer-") && it.name.endsWith(".incoming")) ||
        (it.name.startsWith("folder-vault-") && it.name.endsWith(".tmp")) ||
        (it.name.startsWith("remote-") && (it.name.endsWith(".tmp") || it.name.endsWith(".tmp.pack")))
    }?.forEach { it.delete() }
  }
  private fun secret(c: Context) = SecretStorage(File(c.noBackupFilesDir,"vault-login.bin"),"mynote_remote_v69")
  private fun shared(c: Context) = File(c.noBackupFilesDir,"host-vault.mynote")
  private fun mode(p: SharedPreferences) = if (p.getBoolean("tree",false)) "folder" else p.getString("uri","").orEmpty().removePrefix("mynote:")
    .takeIf { it in listOf("host","peer","dav") } ?: "file"
  private fun device(p: SharedPreferences): String = p.getString("device",null) ?: run {
    val id = android.os.Build.MODEL.take(22).replace(Regex("[^\\p{L}0-9 -]"),"") + " #" + randomSecret().take(6)
    p.edit().putString("device",id).commit()
    id
  }
  private fun wifiAddress(c: Context): String? {
    val cm = c.getSystemService(ConnectivityManager::class.java) ?: return null
    val n = cm.activeNetwork ?: return null
    if (cm.getNetworkCapabilities(n)?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) != true) return null
    return cm.getLinkProperties(n)?.linkAddresses?.map { it.address }
      ?.firstOrNull { it is java.net.Inet4Address && it.isSiteLocalAddress }?.hostAddress
  }
  private fun requestRefresh(c: Context) {
    if (!foreground || !status.value.automatic || editors.get() > 0 || status.value.busy) return
    scope.launch { delay(450); if (foreground && !mutex.isLocked && !run(c)) schedule(c,false) }
  }
  @Synchronized private fun stopHost() {
    host?.close()
    host = null
    status.update { it.copy(invite = "") }
  }
  @Synchronized private fun listen(c: Context, token: String) {
    if (!foreground) return
    cleanupOnce(c)
    val ip = wifiAddress(c) ?: throw VaultProblem("同じWi-Fiに接続してください。端末内の変更は保存されています")
    if (host?.pair?.address == ip) return
    stopHost()
    val pair = WifiHost.invite(ip,token)
    val server = WifiHost(HostVault(shared(c)) { requestRefresh(c) },pair) {
      foreground && host?.pair == pair && wifiAddress(c) == ip
    }
    host = server
    try { server.start() } catch (e: Exception) { stopHost(); throw e }
    status.update { it.copy(invite = pair.code()) }
  }
  @Synchronized fun visible(context: Context, active: Boolean) {
    val c = context.applicationContext
    foreground = active
    watch?.cancel()
    observer?.let { runCatching { c.contentResolver.unregisterContentObserver(it) } }
    observer = null
    if (!active) { stopHost(); return }
    watch = scope.launch {
      val p = prefs(c)
      val uri = p.getString("uri",null)?.let(Uri::parse) ?: return@launch
      if (uri.scheme == "content" && !p.getBoolean("stream",false)) {
        val listener = object : android.database.ContentObserver(null) {
          override fun onChange(selfChange: Boolean) { nextRefresh = 0L; requestRefresh(c) }
        }
        synchronized(this@SingleFileSync) {
          if (foreground && isActive) runCatching {
            c.contentResolver.registerContentObserver(uri,false,listener)
            observer = listener
          }
        }
      }
      delay(1000)
      while (isActive && foreground && p.contains("uri")) {
        val kind = mode(p)
        if (kind == "host" && !mutex.isLocked && editors.get() == 0) runCatching {
          if (wifiAddress(c) == null) stopHost() else listen(c,secret(c).loadApiKey())
        }
        if (p.getBoolean("stream",false)) return@launch
        if (p.getBoolean("auto",true) && !mutex.isLocked && editors.get() == 0) {
          scope.launch { if (!run(c)) schedule(c,false) }
        }
        delay(if (kind == "folder") 60000 else if (status.value.failed || kind == "dav") 30000 else 12000)
      }
    }
  }

  fun updateAddress(context: Context, code: String) {
    val c = context.applicationContext
    scope.launch {
      mutex.withLock {
        if (mode(prefs(c)) != "peer") return@launch
        try {
          val prev = WifiPair.parse(secret(c).loadApiKey())
          val next = WifiPair.parse(code)
          vaultCheck(prev.copy(address = next.address) == next,"別の親端末のコードです。現在の設定は維持しました")
          vaultCheck(wifiAddress(c) != null,"同じWi-Fiに接続してください")
          WifiVault(next).head()
          secret(c).saveApiKey(next.code())
        } catch (e: Exception) { fail(e); return@launch }
      }
      now(c)
    }
  }

  fun connect(context: Context, kind: String, address: String = "", user: String = "", password: String = "") {
    val c = context.applicationContext
    scope.launch {
      val ok = mutex.withLock {
        val p = prefs(c)
        if (p.contains("uri")) return@withLock false
        try {
          status.update { it.copy(busy = true,failed = false,message = "同期先の対応状況を確認中…") }
          val value = when(kind) {
            "host" -> {
              vaultCheck(!shared(c).exists(),"以前の共有ファイルが残っています。誤った結合を防ぐため開始できません")
              randomSecret()
            }
            "peer" -> WifiPair.parse(address).code()
            "dav" -> {
              val dav = DavVault(address,user,password)
              if (p.getBoolean("wifi",false)) vaultCheck(wifiAddress(c) != null,"Wi-Fiに接続してください")
              dav.diagnose()
              password
            }
            else -> throw VaultProblem("同期先を確認してください")
          }
          if (kind != "dav") vaultCheck(wifiAddress(c) != null,"同じWi-Fiに接続してください")
          val name = when(kind) {
            "dav" -> "WebDAV · " + java.net.URL(address.trim()).host
            "host" -> "Wi-Fi · 親端末"
            else -> "Wi-Fi · 子端末"
          }
          secret(c).saveApiKey(value)
          val config = p.edit().putString("uri","mynote:"+kind).putString("name",name)
          if (kind == "dav") config.putString("url",address.trim()).putString("user",user.trim())
          vaultCheck(config.commit())
          connected = true
          lastEpoch = -1
          status.update { it.copy(name = name,kind = kind,busy = false) }
          if (foreground) visible(c,true)
          if (p.getBoolean("auto",true)) schedule(c,true)
          true
        } catch (e: Exception) { fail(e); false }
      }
      if (ok && !run(c,true) && status.value.automatic) schedule(c,false)
    }
  }

  private suspend fun network(c: Context, p: SharedPreferences, repo: FileNotebookRepository, kind: String,
    anchor: VaultAnchor?, manual: Boolean, guard: () -> Unit): Pair<VaultReceipt,String?> {
    cleanupOnce(c)
    val login = secret(c).loadApiKey()
    vaultCheck(login.isNotBlank(),"接続情報を取得できません。解除して接続し直してください")
    val store = when(kind) {
      "dav" -> DavVault(p.getString("url","").orEmpty(),p.getString("user","").orEmpty(),login,guard)
      "host" -> {
        listen(c,login)
        HostVault(shared(c))
      }
      else -> WifiVault(WifiPair.parse(login),guard)
    }
    val tag = p.getString("tag",null)
    if (!manual && tag != null && anchor != null && lastEpoch == repo.vaultEpoch && store.head() == tag)
      return VaultReceipt(anchor,0,0,0) to tag
    val result = RemoteVault(store,archive(c),guard).exchange(repo,anchor,device(p),kind != "peer",tag)
    if (result.reclaimed > 0) p.edit().putLong("saved",result.reclaimed).apply()
    return result.receipt to result.tag
  }

  private fun record(c: Context,p: SharedPreferences, anchor: VaultAnchor) {
    val devices = linkedMapOf<String,Long>()
    runCatching {
      RandomAccessFile(if (mode(p) == "folder") folderArchive(c) else archive(c),"r").use { f ->
        val vault = VaultFile(f.channel)
        var r = vault.revision()
        vaultCheck(r.anchor() == anchor)
        var inspected = 0
        while (inspected++ < 32 && devices.size < 8) {
          val id = r.head.generation.substringAfter("~","旧バージョン").take(40)
          if (!FileMail.ackOnly(r.head) && !devices.containsKey(id)) devices[id] = r.head.time
          if (r.head.previous == 0L) return@use
          r = vault.revision(r.head.previous)
        }
      }
    }
    status.update { it.copy(devices = devices,device = device(p),saved = p.getLong("saved",0),
      diagnosis = when(mode(p)) {
        "folder" -> "フォルダの内容を照合しました。Driveへの転送・他端末への反映には時間がかかります。"
        "dav" -> "WebDAVの条件付き更新と版の照合に対応"
        "peer","host" -> "暗号化したWi-Fi接続・版の照合に対応"
        else -> "読み書き・再オープン確認済み。外部転送は未確認"
      }) }
  }
  private fun drive(uri: Uri) = uri.authority?.let {
    it == "com.google.android.apps.docs.storage" || it.startsWith("com.google.android.apps.docs.storage.")
  } == true

  // A refresh hint is not proof that the provider made a network round trip.
  private fun refresh(c: Context, uri: Uri, p: SharedPreferences, manual: Boolean) {
    val now = System.currentTimeMillis()
    val wait = p.getBoolean("awaiting",false)
    val interval = if (wait || p.getBoolean("dirty",false)) 120000L else 900000L
    if (!manual && !p.contains("rollback") && now - p.getLong("refreshAt",0) in 0 until interval) return
    val signal = android.os.CancellationSignal()
    val timer = scope.launch { delay(10000); signal.cancel() }
    if (drive(uri)) {
      val grant = c.contentResolver.persistedUriPermissions.any { it.uri == uri && it.isReadPermission && it.isWritePermission }
      val flags = runCatching {
        c.contentResolver.query(uri,arrayOf(android.provider.DocumentsContract.Document.COLUMN_FLAGS),null,null,null,signal)
          ?.use { if (it.moveToFirst() && !it.isNull(0)) it.getInt(0) else null }
      }.getOrNull()
      val detail = when {
        !grant -> "継続アクセスの権限なし。同じファイルを選び直してください"
        flags == null -> "権限あり・書き込み対応を照合中"
        flags and android.provider.DocumentsContract.Document.FLAG_SUPPORTS_WRITE == 0 -> "書き込み権限と共有設定を確認してください"
        else -> "継続読み書き権限あり"
      }
      status.update { it.copy(diagnosis = "Google Drive・" + detail) }
    }
    val accepted = try { c.contentResolver.refresh(uri,null,signal) }
      catch (_: Exception) { false } finally { timer.cancel() }
    p.edit().putLong("refreshAt",now).apply()
    status.update { it.copy(refresh = if (accepted) "更新要求を受理" else "更新要求は未対応または応答なし。開き直して確認") }
  }

  private fun observeInBackground(c: Context) {
    val p = prefs(c)
    if (mode(p) != "file" || !p.contains("uri") || !p.getBoolean("auto",true) || p.getBoolean("stream",false)) return
    runCatching {
      val scheduler = c.getSystemService(JobScheduler::class.java) ?: return
      val uri = Uri.parse(p.getString("uri",null) ?: return)
      val info = JobInfo.Builder(WATCH,ComponentName(c,VaultSyncService::class.java))
        .addTriggerContentUri(JobInfo.TriggerContentUri(uri,0))
        .setTriggerContentUpdateDelay(5000).setTriggerContentMaxDelay(30000).build()
      scheduler.schedule(info)
    }
  }

  fun rearm(c: Context,id: Int) {
    if (id == RECEIPT) scope.launch {
      delay(500)
      val p = prefs(c)
      if (p.contains("uri") && mode(p) == "file" && p.getBoolean("awaiting",false)) waitForPeer(c,p,true)
    }
    if (id == WATCH) scope.launch { delay(500); observeInBackground(c) }
  }

  private fun waitForPeer(c: Context, p: SharedPreferences, awaiting: Boolean) {
    if (!awaiting || !p.getBoolean("auto",true)) {
      p.edit().remove("checks").apply()
      c.getSystemService(JobScheduler::class.java)?.cancel(RECEIPT)
      return
    }
    val attempt = p.getInt("checks",0)
    if (attempt >= 3) return
    val scheduler = c.getSystemService(JobScheduler::class.java) ?: return
    if (scheduler.getPendingJob(RECEIPT) != null) return
    val job = JobInfo.Builder(RECEIPT,ComponentName(c,VaultSyncService::class.java))
      .setPersisted(true).setMinimumLatency(listOf(60000L,180000L,480000L)[attempt])
      .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY).build()
    if (scheduler.schedule(job) == JobScheduler.RESULT_SUCCESS) p.edit().putInt("checks",attempt+1).apply()
  }

  private fun retained(c: Context): List<VaultVersion> = FileMailbox.protectedCopies(archive(c)).mapNotNull { f ->
    runCatching {
      val r = f.revision69()
      VaultVersion(r.anchor(),r.head.time,r.head.books.size,true)
    }.getOrNull()
  }

  fun listRetained(context: Context) {
    val c = context.applicationContext
    scope.launch { mutex.withLock { status.update { it.copy(retained = retained(c)) } } }
  }

  suspend fun versionDetails(c:Context,version:VaultVersion):List<Pair<String,String>> = withContext(Dispatchers.IO) {
    mutex.withLock {
      val source=when {
        version.retained -> FileMailbox.protectedCopies(archive(c)).single { it.name == version.anchor.hash+".mynote" }
        mode(prefs(c))=="folder" -> folderArchive(c)
        else -> archive(c)
      }
      RandomAccessFile(source,"r").use { input ->
        val vault=VaultFile(input.channel)
        val rev=vault.revision(version.anchor.end)
        vaultCheck(rev.anchor()==version.anchor)
        val latest=vault.revision().head.books
        val visible=FileNotebookRepository.getInstance(c).listNotebooks().filter { it.folderId==null && !it.isLocked && it.deletedAtMs==null }.mapTo(hashSetOf()){ it.id }
        rev.head.books.entries.mapIndexed { i,(id,files) ->
          currentCoroutineContext().ensureActive()
          val before=latest[id].orEmpty()
          val different=(files.keys+before.keys).filter { files[it]?.hash!=before[it]?.hash }
          val assets=different.count { it.startsWith("media/") || it.startsWith("audio/") || it.endsWith(".pdf",true) }
          // Neither a prior title nor a path should leak after a later lock.
          val meta=vault.document(id,files).meta
          val live=latest[id]?.let { vault.document(id,it).meta }
          val title=if(!meta.isLocked && meta.folderId==null && live!=null && !live.isLocked && live.folderId==null &&
              id in visible)
            meta.title else "保護・別フォルダ・旧ノート #${i+1}"
          id to "$title　最新版との差 ${different.size}ファイル（添付 $assets）"
        }
      }
    }
  }

  fun restoreRetained(context: Context, version: VaultVersion,only:String?=null) {
    val c = context.applicationContext
    scope.launch {
      mutex.withLock {
        try {
          val f = FileMailbox.protectedCopies(archive(c)).single { it.name == version.anchor.hash+".mynote" }
          status.update { it.copy(busy = true) }
          RandomAccessFile(f,"r").use {
            val vault = VaultFile(it.channel)
            val rev = vault.revision()
            vaultCheck(version.retained && rev.anchor() == version.anchor)
            val n = VaultEngine(FileNotebookRepository.getInstance(c),vault,{
              vaultCheck(editors.get() == 0,"ノートを閉じてから復元してください")
            }).restore(rev,only)
            status.update { it.copy(message = "$n 冊を「復元・」として追加しました",failed = false) }
          }
          changed(c)
        } catch (e: Exception) { fail(e) }
        finally { status.update { it.copy(busy = false) } }
      }
    }
  }

  private fun jobInfo(c: Context, periodic: Boolean): JobInfo {
    val info = JobInfo.Builder(if (periodic) PERIOD else JOB, ComponentName(c,VaultSyncService::class.java))
      .setPersisted(true).setBackoffCriteria(30_000,JobInfo.BACKOFF_POLICY_EXPONENTIAL)
    if (mode(prefs(c)) != "file" || prefs(c).getBoolean("wifi",false)) info.setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
    if (periodic) info.setPeriodic(if (mode(prefs(c)) in listOf("file","folder")) 15*60_000L else 30*60_000L) else info.setMinimumLatency(15_000)
    return info.build()
  }
  internal fun schedule(c: Context, periodic: Boolean) {
    runCatching {
      val scheduler = c.getSystemService(JobScheduler::class.java) ?: return
      val info = jobInfo(c,periodic)
      val existing = scheduler.getPendingJob(info.id)
      if (existing == null || periodic && existing.intervalMillis != info.intervalMillis)
        scheduler.schedule(info)
      if (periodic) observeInBackground(c)
    }
  }
  private fun cancel(c: Context) {
    pending?.cancel()
    c.getSystemService(JobScheduler::class.java)?.let { it.cancel(JOB); it.cancel(PERIOD); it.cancel(WATCH); it.cancel(RECEIPT) }
  }

  fun start(context: Context) {
    val c = context.applicationContext
    scope.launch {
      val p = prefs(c)
      connected = p.contains("uri")
      val auto = p.getBoolean("auto",true)
      listRetained(c)
      if (!connected) {
        status.update { it.copy(automatic = auto,wifi = p.getBoolean("wifi",false)) }
        return@launch
      }
      status.update { it.copy(kind = mode(p),name = p.getString("name",null) ?: "MyNote.mynote",
        storage = usage(p),organizedAt = p.getLong("organized",0),saved = p.getLong("saved",0),
        format = p.getInt("format",0),stream = p.getBoolean("stream",false), delivery = p.getString("delivery","").orEmpty(), awaiting = p.getBoolean("awaiting",false),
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
    val batch = status.value.kind == "folder"
    if (batch) quietUntil = android.os.SystemClock.elapsedRealtime()+12000L
    pending?.cancel()
    pending = scope.launch {
      val p = prefs(c)
      if (!p.contains("uri")) return@launch
      if(mode(p)=="folder") {
        p.edit().remove("delivery").putBoolean("awaiting",false).apply()
        status.update { it.copy(delivery="端末に保存・送信待ち",awaiting=false) }
      }
      if (mode(p) == "file") {
        p.edit().putBoolean("dirty",true).remove("checks").remove("delivery").apply()
        status.update { it.copy(delivery = "") }
      }
      if (p.getBoolean("auto",true)) schedule(c,false)
      delay(1100)
      status.update { if (it.busy || it.failed) it else it.copy(message = "未同期の変更があります") }
      if (!p.getBoolean("auto",true)) return@launch
      if (editors.get() == 0) {
        delay(if (batch) 11000 else 2400)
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
      val p = prefs(c)
      if (mode(p) == "file") {
        try { FileMailbox.protect(archive(c),device(p)) }
        catch (e: Exception) { fail(e); return@withLock }
      }
      connected = false
      cancel(c)
      p.getString("uri",null)?.let { runCatching { c.contentResolver.releasePersistableUriPermission(Uri.parse(it),3) } }
      watch?.cancel()
      stopHost()
      observer?.let { runCatching { c.contentResolver.unregisterContentObserver(it) } }
      observer = null
      if (mode(p) == "host") synchronized(shared(c).absolutePath.intern()) { shared(c).delete() }
      secret(c).saveApiKey("")
      lastEpoch = -1
      folderArchive(c).delete()
      folderListing = null
      indexDir(c).deleteRecursively()
      archive(c).delete()
      p.edit().clear().commit()
      status.value = VaultStatus(retained = retained(c))
    } }
  }
  fun linkFolder(context: Context, uri: Uri, migrate: Boolean) {
    val c = context.applicationContext
    scope.launch { attachFolder(c,uri,migrate) }
  }

  internal suspend fun attachFolder(c: Context, uri: Uri, migrate: Boolean): Boolean =
    withContext(Dispatchers.IO) {
      mutex.withLock {
        val p = prefs(c)
        val previous = p.getString("uri",null)?.let(Uri::parse)
        val resolver = c.contentResolver
        val job = currentCoroutineContext()
        val seed = File(c.noBackupFilesDir,"folder-migration.tmp")
        var storage: FolderStorage? = null
        var acquired = false
        fun guard() {
          job.ensureActive()
          vaultCheck(editors.get() == 0 && !WritingLoad.busy(),"ノートを閉じてから再試行してください")
          if (p.getBoolean("wifi",false)) {
            val net = c.getSystemService(ConnectivityManager::class.java)
            vaultCheck(net?.getNetworkCapabilities(net.activeNetwork)?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true,"Wi-Fiに接続してから再試行してください")
          }
        }
        try {
          guard()
          vaultCheck(mode(p) == "file" && migrate == (previous != null),"同期先が変わりました。もう一度選択してください")
          vaultCheck(android.provider.DocumentsContract.isTreeUri(uri))
          status.update { it.copy(busy = true,failed = false,message = "専用フォルダを確認中…") }
          acquired = resolver.persistedUriPermissions.none { it.uri == uri }
          resolver.takePersistableUriPermission(uri,3)
          val tree = SafSyncTree(resolver,uri,::guard)
          val name = tree.title()
          val repo = FileNotebookRepository.getInstance(c)
          val writer = device(p)
          cleanupOnce(c)
          val packed = FolderStorage(tree,indexDir(c),writer,::guard)
          storage = packed
          val folder = FolderVault(packed,folderArchive(c),writer,::guard)
          var migratedConflicts = 0
          if (previous != null) {
            folder.checkDestination()
            vaultCheck(!p.contains("prepared"),"未完了の書き込みがあります。先に元のファイルで同期を完了してください")
            val known = p.getString("anchor",null)?.let { vaultJson.decodeFromString<VaultAnchor>(it) }
            vaultCheck(known != null,"元の同期ファイルで一度同期を完了してください")
            status.update { it.copy(message = "元の同期ファイルと端末の変更を照合中…") }
            FileMailbox.protect(archive(c),writer,::guard)
            refresh(c,previous,p,true)
            migratedConflicts = (resolver.openInputStream(previous) ?: throw FileNotFoundException()).use {
              stageMigration(it,seed,repo,checkNotNull(known),writer,::guard).conflicts
            }
          }
          status.update { it.copy(message = "フォルダに初回同期中…") }
          val exchange = folder.sync(repo,null,null,seed.takeIf { migrate })
          val now = System.currentTimeMillis()
          val auto = p.getBoolean("auto",true)
          val wifi = p.getBoolean("wifi",false)
          vaultCheck(p.edit().clear().putString("uri",uri.toString()).putString("name",name)
            .putBoolean("tree",true).putString("device",writer).putBoolean("auto",auto).putBoolean("wifi",wifi)
            .putString("tag",exchange.tag).putString("anchor",vaultJson.encodeToString(exchange.receipt.anchor))
            .putLong("last",now).commit(),"端末の空き容量を確認してください")
          acquired = false
          if (previous != null) {
            runCatching { resolver.releasePersistableUriPermission(previous,3) }
            archive(c).delete()
          }
          cancel(c)
          connected = true
          lastEpoch = -1
          status.value = VaultStatus(name = name,kind = "folder",automatic = auto,wifi = wifi,last = now,
            retained = retained(c),message = when {
              exchange.receipt.conflicts + migratedConflicts > 0 -> "競合を解決しました。編集同士は新版を採用し、削除と重なった編集は別冊に保護しました"
              migrate -> "フォルダに移行しました。元のファイルは残っています"
              else -> "初回同期完了。ほかの端末でも同じフォルダを選んでください"
            })
          saveUsage(p,packed.usage())
          record(c,p,exchange.receipt.anchor)
          if (auto) schedule(c,true)
          if (foreground) visible(c,true)
          true
        } catch (e: CancellationException) { throw e }
        catch (e: Exception) { fail(e); false }
        catch (e: OutOfMemoryError) { fail(e); false }
        finally {
          seed.delete()
          storage?.close()
          if (acquired) runCatching { resolver.releasePersistableUriPermission(uri,3) }
          status.update { it.copy(busy = false) }
        }
      }
    }

  fun link(context: Context, uri: Uri, create: Boolean) {
    val c = context.applicationContext
    scope.launch {
      mutex.withLock {
        try {
          vaultCheck(uri.scheme == "content","ファイル選択画面から選んでください")
          vaultCheck(!prefs(c).contains("uri"),"現在の同期を解除してから選んでください")
          c.contentResolver.takePersistableUriPermission(uri,Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
          val p = prefs(c)
          if (p.contains("uri") && p.getString("uri","") != uri.toString()) throw VaultProblem("現在の同期を解除してから選んでください")
          val name = runCatching { c.contentResolver.query(uri,arrayOf(OpenableColumns.DISPLAY_NAME),null,null,null)?.use {
            if (it.moveToFirst()) it.getString(0) else null
          } }.getOrNull()?.takeIf { it.isNotBlank() } ?: "MyNote.mynote"
          p.edit().putString("uri",uri.toString()).putString("name",name).putBoolean("create",create).commit()
          status.update { it.copy(name = name,message = "同期を準備中",failed = false) }
          connected = true
          if (foreground) visible(c,true)
          if (p.getBoolean("auto",true)) schedule(c,true)
        } catch (error: Exception) { fail(error); return@launch }
      }
      if (!run(c,manual = true) && status.value.automatic) schedule(c,false)
    }
  }
  fun clearIndexes(context: Context) {
    val c = context.applicationContext
    scope.launch {
      mutex.withLock {
        if (mode(prefs(c)) != "folder") return@withLock
        folderListing = null
        val remaining = trimIndexes(indexDir(c),0)
        prefs(c).edit().putLong("idx696",remaining).apply()
        status.update { it.copy(storage = it.storage?.copy(indexes = remaining),
          message = if (remaining == 0L) "再作成できる索引を消去しました" else "一部の索引は使用中です") }
      }
    }
  }
  fun organize(context: Context) {
    scope.launch { run(context.applicationContext,manual = true,organize = true) }
  }
  fun reviewBranches(context:Context,choice:BranchBook?=null) {
    scope.launch { run(context.applicationContext,manual=true,review=true,choice=choice) }
  }
  fun now(context: Context, history: Boolean = false, restore: VaultAnchor? = null,only:String?=null) {
    val c = context.applicationContext
    scope.launch {
      if (!run(c,true,history,restore,only=only) && status.value.automatic && !history && restore == null) schedule(c,false)
    }
  }
  fun exportFramedCopy(context: Context, uri: Uri) {
    val c = context.applicationContext
    scope.launch {
      mutex.withLock {
        val p = prefs(c)
        val job = currentCoroutineContext()
        fun guard() {
          job.ensureActive()
          vaultCheck(editors.get() == 0 && !WritingLoad.busy(),"ノートを閉じてからコピーしてください")
        }
        try {
          status.update { it.copy(busy = true,message = "履歴を含む新形式のコピーを作成中…") }
          val inputArchive=if(mode(p)=="folder") folderArchive(c) else archive(c)
          vaultCheck(uri.scheme == "content" && mode(p) in setOf("file","folder") && p.contains("uri") &&
            uri.toString() != p.getString("uri",null),"元のファイルとは別の新規ファイルを選んでください")
          val anchor = p.getString("anchor",null)?.let { vaultJson.decodeFromString<VaultAnchor>(it) }
          vaultCheck(!p.contains("prepared") && !p.getBoolean("dirty",false) && anchor != null &&
            inputArchive.revision69().anchor() == anchor,"先に「今すぐ同期」を完了してください")
          val folderCopy=mode(p)=="folder"
          if(folderCopy) vaultCheck(c.noBackupFilesDir.usableSpace > inputArchive.length()*2+16L*1024*1024,
            "履歴のコピーと復元テスト用に、端末で約"+android.text.format.Formatter.formatFileSize(c,inputArchive.length()*2+16L*1024*1024)+"の空きが必要です")
          val work = File.createTempFile("remote-", ".tmp",c.noBackupFilesDir)
          try {
            val revision = if(inputArchive.revision69().head.version==1) framedCopy(inputArchive,work,::guard)
            else {
              inputArchive.inputStream().use { input ->
                work.outputStream().use { output ->
                  val buffer=ByteArray(65536)
                  while(true) {
                    guard()
                    val n=input.read(buffer)
                    if(n<0) break
                    output.write(buffer,0,n)
                  }
                }
              }
              work.revision69().also { vaultCheck(it.anchor()==anchor) }
            }
            if(folderCopy) {
              status.update { it.copy(message="別の一時領域で最新版を復元して添付を点検中…") }
              verifyTransfer(work,revision,::guard)
            }
            val resolver = c.contentResolver
            fun open() = resolver.openInputStream(uri) ?: throw FileNotFoundException()
            guard()
            val empty = try { open().use { it.read() == -1 } } catch (_: FileNotFoundException) { null }
            val occupied = "保存先が空ではありません。上書きせず中止しました"
            if (empty == null) {
              // MediaStore can materialize a newly allocated file only on its first rw open.
              withVaultUri(c,uri,true,::guard) { destination ->
                vaultCheck(destination.size() == 0L,occupied)
                RandomAccessFile(work,"r").use { local ->
                  destination.publish(null,VaultFile(local.channel,local.channel,::guard),revision)
                }
              }
            } else {
              vaultCheck(empty,occupied)
              work.inputStream().use { input ->
                (resolver.openOutputStream(uri,"w") ?: throw FileNotFoundException()).use {
                  transferVault(input,it,revision.end)
                }
              }
            }
            work.inputStream().buffered().use { expected ->
              openSyncDocument(false,::guard) { open() }.buffered().use { actual ->
                val a = ByteArray(128*1024)
                val b = ByteArray(a.size)
                val reader = DataInputStream(actual)
                while (true) {
                  guard()
                  val n = expected.read(a)
                  if (n < 0) break
                  reader.readFully(b,0,n)
                  vaultCheck(a.contentEquals(b),"コピーを確認できません。元の同期先は変更していません")
                }
                vaultCheck(actual.read() == -1)
              }
            }
          } finally { work.delete() }
          status.update { it.copy(failed = false,message = if(folderCopy) "復元テスト・コピー照合済み。新端末の「既存ファイル」でコピーを選び内容を確認してください。元の同期先はそのままです。" else "コピーを確認しました。同期先は元のままです。切り替える場合は全端末で同じコピーを選び直してください") }
        } catch (cancel: CancellationException) { throw cancel }
        catch (e: Exception) { fail(if (e is VaultProblem) e else VaultProblem("コピーを確認できません。元の同期先は変更していません。空き容量と接続をご確認ください")) }
        finally { status.update { it.copy(busy = false) } }
      }
    }
  }

  fun setStreamMode(context: Context, enabled: Boolean) {
    val c = context.applicationContext
    scope.launch {
      val changed = mutex.withLock {
        val p = prefs(c)
        if (mode(p) != "file" || !p.contains("uri")) return@withLock false
        if (!p.edit().putBoolean("stream",enabled).commit()) return@withLock false
        status.update { it.copy(stream = enabled,offerStream = false) }
        true
      }
      if (changed) {
        if (enabled) c.getSystemService(JobScheduler::class.java)?.cancel(WATCH) else observeInBackground(c)
        if (foreground) visible(c,true)
        now(c)
      }
    }
  }
  private fun fail(error: Throwable) {
    val message = when (error) {
      is VaultProblem, is DocumentModeProblem -> error.message.orEmpty()
      is javax.net.ssl.SSLException -> "接続先の証明書を確認できません。安全のため送信を停止しました"
      is java.net.SocketException, is java.net.UnknownHostException, is java.net.SocketTimeoutException ->
        if (status.value.kind == "peer") "親端末でMyNoteを開き、同じWi-Fiと接続コードを確認してください" else "ネットワーク接続待ちです。端末の変更は保持しています"
      is SecurityException -> "読み書きの許可がありません。解除してから同じファイルを選び直してください"
      is FileNotFoundException -> "ファイルを開けません。保存先と接続を確認してください"
      is kotlinx.serialization.SerializationException -> "対応していない形式です。ファイルを確認してください"
      is OutOfMemoryError -> "メモリが足りません。ほかのアプリを閉じてください"
      else -> "同期未完了。空き容量・接続・保存先の読み書き対応を確認し再試行してください"
    }
    status.update { it.copy(message = message,failed = true,busy = false,offerStream = error is DocumentModeProblem) }
  }

  suspend fun run(c: Context, manual: Boolean = false, history: Boolean = false, restore: VaultAnchor? = null,
    organize: Boolean = false,only:String?=null,review:Boolean=false,choice:BranchBook?=null): Boolean =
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
        val kind = mode(p)
        val wifi = p.getBoolean("wifi",false) || kind == "host" || kind == "peer"
        if (!manual && kind == "folder" && android.os.SystemClock.elapsedRealtime() < quietUntil) return@withLock false
        val job = currentCoroutineContext()
        var nextNetworkCheck = 0L
        val ticketAtStart=pauseCounter.get()
        fun guard() {
          job.ensureActive()
          if(kind=="folder" && !history && restore==null)
            vaultCheck(ticketAtStart==pauseCounter.get(),"同期を中断しました。「今すぐ同期」または次の自動同期で再確認します")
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
          if(review) vaultCheck(kind=="folder" && !auto,"自動同期をオフにしてから候補を確認してください")
          status.update { it.copy(busy = true,failed = false,diagnosis = "",message = "同期ファイルを確認中…",history = emptyList(),candidates=emptyList()) }
          val repo = FileNotebookRepository.getInstance(c)
          val anchor = p.getString("anchor",null)?.let { vaultJson.decodeFromString<VaultAnchor>(it) }
          var create = p.getBoolean("create",false)
          if (history || restore != null) {
            suspend fun recover(vault: VaultFile) {
              if (restore != null) {
                val rev = vault.revision(restore.end)
                vaultCheck(rev.anchor() == restore)
                val n = VaultEngine(repo,vault,::guard).restore(rev,only)
                status.update { it.copy(message = "$n 冊を「復元・」の名前で追加しました") }
              } else {
                val versions = mutableListOf<VaultVersion>()
                var inspected = 0
                var rev = vault.recoverLatest()
                while (versions.size < (if (kind == "folder") 128 else 8) && inspected++ < 128) {
                  vaultCheck(anchor == null || anchor.library == rev.head.library)
                  if (!FileMail.ackOnly(rev.head)) versions += VaultVersion(rev.anchor(),rev.head.time,rev.head.books.size)
                  if (rev.head.previous == 0L) break
                  rev = vault.revision(rev.head.previous)
                }
                status.update { it.copy(message = "保存した世代を選択",history = versions) }
              }
            }
            val local = if (kind == "folder") folderArchive(c) else archive(c)
            if (local.isFile && local.length() > 0L) {
              RandomAccessFile(local,"r").use { recover(VaultFile(it.channel,it.channel,::guard)) }
            } else {
              if (wifi) {
                val net = c.getSystemService(ConnectivityManager::class.java)
                vaultCheck(net?.getNetworkCapabilities(net.activeNetwork)?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true,"Wi-Fi接続待ちです")
              }
              vaultCheck(kind == "file","まだ復元用の版がありません。同期後にもう一度お試しください")
              withVaultUri(c,uri,false,::guard) { recover(it) }
            }
            return@withLock true
          }
          val before = repo.vaultEpoch
          val streaming = kind == "file" && p.getBoolean("stream",false)
          val (receipt,tag) = if (kind == "folder") {
            cleanupOnce(c)
            status.update { it.copy(message = "フォルダの変更を照合中…") }
            val elapsed = android.os.SystemClock.elapsedRealtime()
            // Even between explicit refreshes enumerate provider names: a writer
            // can publish a side branch without changing our own latest marker.
            val force = manual || before != lastEpoch || folderListing == null || elapsed >= nextRefresh
            val tree = SafSyncTree(c.contentResolver,uri,::guard,refresh = force)
            if (force) nextRefresh = elapsed+5*60*1000L
            val writer = device(p)
            FolderStorage(tree,indexDir(c),writer,::guard).use { packed ->
              val tag = p.getString("tag",null)
              if (!manual && anchor != null && tag != null && before == lastEpoch &&
                elapsed < listingExpires && folderListing == packed.physicalListing() &&
                folderArchive(c).isFile && folderArchive(c).revision69().anchor() == anchor) {
                return@use VaultReceipt(anchor,0,0,0) to tag
              }
              folderListing = null
              val folder = FolderVault(packed,folderArchive(c),writer,::guard)
              if(review) {
                val items=folder.review(repo,choice)
                val message=when {
                  choice!=null -> "別冊を追加しました。元の同期先に変更はありません"
                  items.isEmpty() -> "復元できるノートはありません"
                  else -> "統合前の候補です。必要な版を別冊にしてから同期できます"
                }
                status.update {it.copy(message=message,candidates=items)}
                return@withLock true
              }
              val exchange = folder.sync(repo,anchor,tag,unchanged = !manual && before == lastEpoch,acknowledge=true)
              // Record a successful transfer even if optional housekeeping cannot finish.
              val stats = try {
                packed.maintain(folder.coldHistory(exchange.tag),organize) { key, time ->
                  val name = "pack-"+key
                  if (!p.contains(name)) p.edit().putLong(name,time).apply()
                  p.getLong(name,time)
                }
              } catch (e: CancellationException) { throw e }
              catch (_: Exception) { packed.usage().copy(message = "同期済み・整理は保留しました。次回再試行します") }
              saveUsage(p,if(folder.merges.isEmpty()) stats else stats.copy(notice=
                (listOf(stats.notice,"統合した履歴の比較")+folder.merges.take(5)).filter(String::isNotBlank).joinToString("\n")))
              if (stats.message.isBlank() && stats.count < 4096) {
                folderListing = packed.physicalListing().toSet()
                listingExpires = elapsed+15*60*1000L
              }
              exchange.receipt to exchange.tag
            }
          } else if (kind != "file") {
            network(c,p,repo,kind,anchor,manual,::guard)
          } else {
            refresh(c,uri,p,manual)
            val stream = if (!streaming) null else StreamVault(c.noBackupFilesDir,
              { c.contentResolver.openInputStream(uri) ?: throw FileNotFoundException() },
              { c.contentResolver.openOutputStream(uri,"w") ?: throw FileNotFoundException() },::guard,archive(c))
            suspend fun <T> update(block: suspend (VaultFile) -> T): T =
              if (stream == null) withVaultUri(c,uri,true,::guard,block) else stream.exchange(block)
            val ticket = p.getString("prepared",null)?.let { raw ->
              val old = vaultJson.decodeFromString<VaultAnchor>(raw)
              if (old.generation.isNotEmpty() || !archive(c).isFile) old else archive(c).revision69().anchor().also {
                vaultCheck(it.hash == old.hash && it.library == old.library && it.end == old.end)
              }
            }
            if (ticket != null && archive(c).isFile) {
              val resumed = update { remote ->
                RandomAccessFile(archive(c),"r").use {
                  remote.resumePrepared(VaultFile(it.channel,it.channel,::guard),ticket)
                }
              }
              if (resumed) {
                if (!streaming) withVaultUri(c,uri,false,::guard) { vaultCheck(it.revision().anchor() == ticket) }
                create = false
                p.edit().putBoolean("create",false).remove("prepared").commit()
              } else {
                vaultCheck(!create,"別のファイルが見つかりました。同期を解除して保存先を確認してください")
                if (stream == null) withVaultUri(c,uri,false,::guard) { vaultCheck(it.revision().head.library == ticket.library) }
                else stream.exchange { vaultCheck(it.revision().head.library == ticket.library) }
                p.edit().remove("prepared").commit()
              }
            }
            // Initialize a new document in a single non-truncating open. Closing a
            // blank cloud document first can start an upload that blocks the next open.
            val observed = if (create || streaming) null else withVaultUri(c,uri,false,::guard) { it.revision().anchor() }
            guard()
            val receipt = if (!manual && ticket == null && observed != null && observed == anchor && before == lastEpoch) {
              VaultReceipt(observed,0,0,0)
            } else update { vault ->
              val initial = if (create) {
                vaultCheck(vault.size() == 0L,"既存ファイルは初期化できません。「既存を開く」を選んでください")
                null
              } else vault.revision().anchor()
              vaultCheck(observed == null || observed == initial,"保存先が更新されました。再試行してください")
              status.update { it.copy(message = "変更を照合中…") }
              // A stale prefix has to survive a fresh, separate read before we may append our pending work.
              val stale = initial != null && anchor != null && initial.end < anchor.end
              val replay = stale && p.getString("rollback",null) == initial.hash
              if (stale && !replay) p.edit().putString("rollback",initial.hash).commit()
              FileMailbox(repo,vault,archive(c),device(p),::guard).sync(anchor,create,replay) { prepared ->
                vaultCheck(p.edit().putString("prepared",vaultJson.encodeToString(prepared)).commit(),
                  "端末の空き容量を確認してください")
              }
            }
            // Reopen after close: some providers publish only when the last descriptor closes.
            if (!streaming) withVaultUri(c,uri,false) { vault ->
              vaultCheck(vault.revision().anchor() == receipt.anchor,"保存先で更新を確認できません。再試行してください")
            }
            val head = archive(c).revision69().head
            val readers = FileMail.readers(head,device(p))
            val awaiting = readers?.isEmpty() == true
            val delivery = when {
              readers == null -> "この端末からの送信記録はまだありません"
              awaiting -> "端末内に保持中・別端末の受信確認待ち"
              else -> "この端末の最終書き込みを受信済み　" + readers.joinToString()
            }
            p.edit().putInt("format",head.version).putBoolean("awaiting",awaiting).putString("delivery",delivery)
              .remove("rollback").remove("dirty").apply()
            runCatching { waitForPeer(c,p,awaiting) }
            status.update { it.copy(format = head.version,stream = streaming,offerStream = false,delivery = delivery,awaiting = awaiting,
              retained = if (anchor == receipt.anchor) it.retained else retained(c)) }
            receipt to null
          }
          if(kind=="folder") {
            val readers=FileMail.readers(folderArchive(c).revision69().head,device(p))
            val delivery=when {
              readers==null -> "端末に保存済み・送信の受信記録はありません"
              readers.isEmpty() -> "同期先に書込済み・別端末の受信確認待ち"
              else -> "別端末で受信確認済み　"+readers.joinToString { it.take(8) }
            }
            p.edit().putString("delivery",delivery).putBoolean("awaiting",readers?.isEmpty()==true).apply()
            status.update {it.copy(delivery=delivery,awaiting=readers?.isEmpty()==true)}
          }
          lastEpoch = before
          val now = System.currentTimeMillis()
          p.edit().remove("prepared").putBoolean("create",false).putString("tag",tag).putLong("last",now)
            .putString("anchor",vaultJson.encodeToString(receipt.anchor)).commit()
          if (anchor != receipt.anchor || status.value.diagnosis.isBlank()) record(c,p,receipt.anchor)
          if (kind == "file" && drive(uri)) status.update { it.copy(diagnosis =
            "Google Drive・再読み込み成功。サーバーへの転送完了は未確認") }
          val notice = when {
            receipt.conflicts > 0 -> "競合 ${receipt.conflicts} 件を解決しました。編集同士は新版を採用しました"
            kind == "folder" && !status.value.storage?.message.isNullOrEmpty() -> status.value.storage!!.message
            kind == "folder" -> if (receipt.sent == 0L && receipt.received == 0) "フォルダに変更はありません"
              else "フォルダを照合しました　取込 ${receipt.received} 冊・追加 " + android.text.format.Formatter.formatShortFileSize(c,receipt.sent)
            kind == "host" -> "親端末の共有ファイルを確認しました"
            kind == "peer" -> "親端末の共有ファイルと照合しました"
            kind == "dav" -> "WebDAV上の版と照合しました"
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
      SingleFileSync.rearm(applicationContext,params.jobId)
    }
    return true
  }
  override fun onStopJob(params: JobParameters): Boolean {
    tasks.remove(params.jobId)?.cancel()
    return true
  }
}
