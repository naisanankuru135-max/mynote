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

internal object MirrorTls {
  private const val KEY="mynote_mirror_tls_v76"
  @Volatile var fingerprint=""
    private set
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

  fun factory():SSLServerSocketFactory {
    val keys=keystore()
    val cert=keys.getCertificate(KEY) as X509Certificate
    fingerprint=MessageDigest.getInstance("SHA-256").digest(cert.encoded).vaultHex().chunked(4).joinToString(" ")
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

    return context.serverSocketFactory
  }
}
