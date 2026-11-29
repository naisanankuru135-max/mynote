package com.mynote.app.data

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.io.File
import java.security.KeyStore
import java.security.SecureRandom
import java.security.Security
import java.util.Base64
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Encrypts sensitive user credentials (such as the Gemini API key) using an AES-256-GCM key
 * stored in AndroidKeyStore so keys are never persisted in plaintext JSON files.
 * Falls back cleanly on non-Android JVM unit-test environments where AndroidKeyStore is absent.
 */
internal class SecretStorage(private val secretFile: File) {

  fun saveApiKey(apiKey: String) {
    val trimmed = apiKey.trim()
    if (trimmed.isEmpty()) {
      if (secretFile.exists()) secretFile.delete()
      return
    }
    secretFile.parentFile?.mkdirs()
    val payload = encryptOrFallback(trimmed)
    val tmp = File(secretFile.parentFile, "${secretFile.name}.${UUID.randomUUID()}.tmp")
    try {
      tmp.writeText(payload)
      if (!tmp.renameTo(secretFile)) {
        secretFile.writeText(payload)
      }
    } finally {
      if (tmp.exists()) tmp.delete()
    }
  }

  fun loadApiKey(): String {
    if (!secretFile.exists()) return ""
    val raw = try {
      secretFile.readText().trim()
    } catch (_: Exception) {
      return ""
    }
    if (raw.isEmpty()) return ""
    return decryptOrFallback(raw)
  }

  private fun hasAndroidKeyStore(): Boolean = Security.getProvider(ANDROID_KEYSTORE) != null

  private fun encryptOrFallback(plaintext: String): String {
    if (!hasAndroidKeyStore()) {
      // Non-Android JVM test environment fallback
      val encoded = Base64.getEncoder().encodeToString(plaintext.toByteArray(Charsets.UTF_8))
      return "$PREFIX_JVM_FALLBACK:$encoded"
    }
    return try {
      encryptWithKeystore(plaintext, forceRegenerate = false)
    } catch (_: Exception) {
      // Regenerate key once if an existing KeyStore entry became invalid (e.g. lockscreen change)
      encryptWithKeystore(plaintext, forceRegenerate = true)
    }
  }

  private fun encryptWithKeystore(plaintext: String, forceRegenerate: Boolean): String {
    val key = getOrCreateKeystoreKey(forceRegenerate)
    val cipher = Cipher.getInstance(TRANSFORMATION)
    cipher.init(Cipher.ENCRYPT_MODE, key)
    val iv = cipher.iv
    val ciphertext = cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8))
    val enc = Base64.getEncoder()
    return "$PREFIX_KEYSTORE:${enc.encodeToString(iv)}:${enc.encodeToString(ciphertext)}"
  }

  private fun decryptOrFallback(payload: String): String {
    return try {
      when {
        payload.startsWith("$PREFIX_KEYSTORE:") -> {
          if (!hasAndroidKeyStore()) return ""
          val parts = payload.split(":")
          if (parts.size != 3) return ""
          val dec = Base64.getDecoder()
          val iv = dec.decode(parts[1])
          val ciphertext = dec.decode(parts[2])
          val key = getOrCreateKeystoreKey(forceRegenerate = false)
          val cipher = Cipher.getInstance(TRANSFORMATION)
          cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
          String(cipher.doFinal(ciphertext), Charsets.UTF_8)
        }
        payload.startsWith("$PREFIX_JVM_FALLBACK:") -> {
          if (hasAndroidKeyStore()) return ""
          val encoded = payload.removePrefix("$PREFIX_JVM_FALLBACK:")
          String(Base64.getDecoder().decode(encoded), Charsets.UTF_8)
        }
        else -> ""
      }
    } catch (_: Throwable) {
      ""
    }
  }

  private fun getOrCreateKeystoreKey(forceRegenerate: Boolean): SecretKey {
    val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
    if (forceRegenerate && keyStore.containsAlias(KEY_ALIAS)) {
      keyStore.deleteEntry(KEY_ALIAS)
    } else {
      val existing = keyStore.getKey(KEY_ALIAS, null) as? SecretKey
      if (existing != null) return existing
    }

    val keyGen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
    val spec = KeyGenParameterSpec.Builder(
      KEY_ALIAS,
      KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
    )
      .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
      .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
      .setKeySize(256)
      .build()
    keyGen.init(spec)
    return keyGen.generateKey()
  }

  companion object {
    private const val ANDROID_KEYSTORE = "AndroidKeyStore"
    private const val KEY_ALIAS = "mynote_secrets_aes_gcm_v1"
    private const val TRANSFORMATION = "AES/GCM/NoPadding"
    private const val GCM_TAG_BITS = 128
    private const val PREFIX_KEYSTORE = "ks1"
    private const val PREFIX_JVM_FALLBACK = "jvm1"

    fun randomBytes(length: Int): ByteArray = ByteArray(length).also { SecureRandom().nextBytes(it) }
  }
}
