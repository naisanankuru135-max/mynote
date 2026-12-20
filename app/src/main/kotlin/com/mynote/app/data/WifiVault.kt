package com.mynote.app.data

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.io.*
import java.math.BigInteger
import java.net.*
import java.security.*
import java.security.cert.X509Certificate
import java.util.*
import javax.net.ssl.*
import javax.security.auth.x500.X500Principal
import kotlinx.coroutines.*

internal const val WIFI_PORT = 49689
private const val KEY = "mynote_sync_lan_ec_v1"
internal fun randomSecret() = ByteArray(24).also { SecureRandom().nextBytes(it) }.vaultHex()
private fun pin(cert: X509Certificate) = digest(cert.encoded).vaultHex()

internal data class WifiPair(val address: String, val fingerprint: String, val token: String) {
  init {
    vaultCheck(address.matches(Regex("[0-9]{1,3}(\\.[0-9]{1,3}){3}")) &&
      address.split('.').all { it.toInt() <= 255 } && InetAddress.getByName(address).isSiteLocalAddress &&
      fingerprint.matches(Regex("[0-9a-f]{64}")) && token.matches(Regex("[0-9a-f]{48}")),
      "接続コードを確認してください")
  }
  fun code() = "MN69/$address/$fingerprint/$token"
  companion object {
    fun parse(text: String): WifiPair {
      val parts = text.trim().split('/')
      vaultCheck(parts.size == 4 && parts[0] == "MN69","親端末の接続コードを貼り付けてください")
      return WifiPair(parts[1],parts[2],parts[3])
    }
  }
}

internal class WifiHost(private val store: HostVault, val pair: WifiPair, private val enabled: () -> Boolean) : Closeable {
  private val scope = CoroutineScope(SupervisorJob()+Dispatchers.IO)
  private var server: SSLServerSocket? = null
  private val clients = Collections.synchronizedSet(mutableSetOf<Socket>())
  private val permits = java.util.concurrent.Semaphore(3)
  companion object {
    @Synchronized private fun keystore(): KeyStore {
      val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
      if (!store.containsAlias(KEY)) {
        val gen = KeyPairGenerator.getInstance(KeyProperties.KEY_ALGORITHM_EC,"AndroidKeyStore")
        gen.initialize(KeyGenParameterSpec.Builder(KEY,KeyProperties.PURPOSE_SIGN or KeyProperties.PURPOSE_VERIFY)
          .setAlgorithmParameterSpec(java.security.spec.ECGenParameterSpec("secp256r1"))
          .setDigests(KeyProperties.DIGEST_SHA256,KeyProperties.DIGEST_NONE)
          .setCertificateSubject(X500Principal("CN=MyNote"))
          .setCertificateSerialNumber(BigInteger.ONE)
          .setCertificateNotAfter(Date(System.currentTimeMillis()+315360000000L)).build())
        gen.generateKeyPair()
      }
      return store
    }
    fun invite(ip: String, token: String) = WifiPair(ip,pin(keystore().getCertificate(KEY) as X509Certificate),token)
  }

  fun start() {
    val keys = keystore()
    val cert = keys.getCertificate(KEY) as X509Certificate
    vaultCheck(pin(cert) == pair.fingerprint)
    val manager = object : X509ExtendedKeyManager() {
      override fun chooseServerAlias(type: String?, issuers: Array<out Principal>?, s: Socket?) = KEY.takeIf { type == "EC" }
      override fun chooseEngineServerAlias(type: String?, issuers: Array<out Principal>?, engine: SSLEngine?) =
        chooseServerAlias(type,issuers,null)
      override fun getServerAliases(type: String?, issuers: Array<out Principal>?) = arrayOf(KEY)
      override fun chooseClientAlias(types: Array<out String>?, issuers: Array<out Principal>?, s: Socket?): String? = null
      override fun getClientAliases(type: String?, issuers: Array<out Principal>?): Array<String>? = null
      override fun getCertificateChain(alias: String?) = arrayOf(cert)
      override fun getPrivateKey(alias: String?) = keys.getKey(KEY,null) as PrivateKey
    }
    val context = SSLContext.getInstance("TLS").apply { init(arrayOf(manager),null,null) }
    val listener = context.serverSocketFactory.createServerSocket() as SSLServerSocket
    listener.enabledProtocols = arrayOf("TLSv1.2")
    listener.enabledCipherSuites = arrayOf("TLS_ECDHE_ECDSA_WITH_AES_128_GCM_SHA256")
    listener.reuseAddress = true
    listener.bind(InetSocketAddress(WIFI_PORT),4)
    server = listener
    scope.launch {
      while (isActive) {
        val s = try { listener.accept() } catch (_: IOException) { break }
        if (!enabled() || !(s.inetAddress.isSiteLocalAddress || s.inetAddress.isLoopbackAddress) || !permits.tryAcquire()) {
          s.close()
          continue
        }
        clients.add(s)
        launch {
          try { s.use { serve(it) } }
          catch (_: Exception) { /* A peer can disconnect at any byte. Never install its partial file. */ }
          finally { clients.remove(s); permits.release() }
        }
      }
    }
  }
  private fun serve(s: Socket) {
    s.soTimeout = 15000
    val input = DataInputStream(BufferedInputStream(s.getInputStream()))
    val out = DataOutputStream(BufferedOutputStream(s.getOutputStream()))
    var nextCheck = 0L
    fun guard() {
      if (System.nanoTime() >= nextCheck) {
        vaultCheck(enabled() && !s.isClosed)
        nextCheck = System.nanoTime() + 1000000000
      }
    }
    guard()
    if (!MessageDigest.isEqual(input.readUTF().toByteArray(),pair.token.toByteArray())) {
      out.writeUTF("denied"); out.flush(); return
    }
    val op = input.readUTF()
    val tag = input.readUTF()
    val current = store.head()
    when {
      current == null -> out.writeUTF("busy")
      op == "head" -> out.writeUTF(current)
      tag != current -> out.writeUTF("changed")
      op == "get" -> {
        store.file.inputStream().use {
          if (store.head() != tag) out.writeUTF("changed") else {
            out.writeUTF(tag)
            out.writeLong(it.channel.size())
            transferVault(it,out,it.channel.size(),::guard)
          }
        }
      }
      op == "put" -> {
        val part = File.createTempFile("peer-", ".incoming",store.file.parentFile)
        try {
          out.writeUTF("ready"); out.flush()
          part.checkedDownload(input,input.readLong(),::guard)
          vaultCheck(enabled() && !s.isClosed)
          try { out.writeUTF(store.commit(tag,part)) } catch (_: ChangedVault) { out.writeUTF("changed") }
        } finally { part.delete() }
      }
    }
    out.flush()
  }
  override fun close() {
    scope.cancel()
    server?.close()
    synchronized(clients) { clients.forEach { runCatching { it.close() } } }
  }
}

internal class WifiVault(private val pair: WifiPair, private val guard: () -> Unit = {}) : VaultStore {
  private val ssl = SSLContext.getInstance("TLS").apply {
    val pinned = object : X509TrustManager {
      override fun getAcceptedIssuers() = emptyArray<X509Certificate>()
      override fun checkClientTrusted(chain: Array<X509Certificate>, type: String) = throw java.security.cert.CertificateException()
      override fun checkServerTrusted(chain: Array<X509Certificate>, type: String) {
        if (chain.isEmpty() || pin(chain.first()) != pair.fingerprint) throw java.security.cert.CertificateException()
        chain.first().checkValidity()
      }
    }
    init(null,arrayOf(pinned),null)
  }
  private fun readReply(input: DataInputStream): String = when(val result = input.readUTF()) {
    "denied" -> throw VaultProblem("接続コードが無効です。親端末で再確認してください")
    "changed" -> throw ChangedVault()
    "busy" -> throw VaultProblem("親端末の準備を待っています")
    else -> result
  }
  private fun <T> call(op: String, tag: String, body: (DataInputStream,DataOutputStream,String) -> T): T {
    guard()
    return (ssl.socketFactory.createSocket() as SSLSocket).use { s ->
      s.soTimeout = 15000
      s.enabledProtocols = arrayOf("TLSv1.2")
      s.connect(InetSocketAddress(pair.address,WIFI_PORT),5000)
      s.startHandshake()
      val input = DataInputStream(BufferedInputStream(s.inputStream))
      val out = DataOutputStream(BufferedOutputStream(s.outputStream))
      out.writeUTF(pair.token); out.writeUTF(op); out.writeUTF(tag); out.flush()
      body(input,out,readReply(input))
    }
  }
  override fun head() = call("head","") { _,_,tag -> tag.also { vaultCheck(it.matches(Regex("[0-9a-f]{64}"))) } }
  override fun fetch(tag: String,destination: File) = call("get",tag) { input,_,reply ->
    vaultCheck(reply == tag)
    destination.checkedDownload(input,input.readLong(),guard)
    vaultCheck(destination.revision69().hash == tag)
  }
  override fun replace(expected: String?,source: File): String = call("put",checkNotNull(expected)) { input,out,reply ->
    vaultCheck(reply == "ready")
    out.writeLong(source.length())
    source.inputStream().use { transferVault(it,out,source.length(),guard) }
    out.flush()
    readReply(input).also { vaultCheck(it == source.revision69().hash) }
  }
}
