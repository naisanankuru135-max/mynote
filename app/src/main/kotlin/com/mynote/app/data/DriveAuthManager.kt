package com.mynote.app.data

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.google.android.gms.auth.GoogleAuthUtil
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.Scope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

sealed interface DriveAuthOutcome {
  data class Authorized(val accessToken: String) : DriveAuthOutcome
  data class NeedsConsent(val pendingIntent: PendingIntent) : DriveAuthOutcome
  data class Error(val message: String) : DriveAuthOutcome
}

/**
 * Automatic Google Drive OAuth2 manager backed by Google Play Services [AuthorizationClient].
 * Acquires short-lived access tokens silently after first user consent and handles HTTP 401 refresh.
 */
object DriveAuthManager {

  private val DRIVE_SCOPES = listOf(
    Scope("https://www.googleapis.com/auth/drive.file"),
    Scope("https://www.googleapis.com/auth/drive.readonly"),
  )

  suspend fun authorize(context: Context): DriveAuthOutcome = withContext(Dispatchers.Main) {
    try {
      val request = AuthorizationRequest.builder()
        .setRequestedScopes(DRIVE_SCOPES)
        .build()
      val client = Identity.getAuthorizationClient(context)
      val result = suspendCancellableCoroutine { cont ->
        client.authorize(request)
          .addOnSuccessListener { res -> if (cont.isActive) cont.resume(res) }
          .addOnFailureListener { err -> if (cont.isActive) cont.resumeWithException(err) }
      }
      if (result.hasResolution()) {
        val pending = result.pendingIntent
        if (pending != null) {
          DriveAuthOutcome.NeedsConsent(pending)
        } else {
          DriveAuthOutcome.Error("Google Drive 同意画面を開けませんでした。")
        }
      } else {
        val token = result.accessToken.orEmpty().trim()
        if (token.isNotBlank()) {
          DriveAuthOutcome.Authorized(token)
        } else {
          DriveAuthOutcome.Error("有効な Google Drive アクセストークンを取得できませんでした。")
        }
      }
    } catch (e: Exception) {
      DriveAuthOutcome.Error(e.message ?: "Google Drive 認証エラーが発生しました。")
    }
  }

  fun extractTokenFromIntent(context: Context, data: Intent?): Result<String> {
    if (data == null) {
      return Result.failure(IllegalStateException("Google Drive 連携がキャンセルされました。"))
    }
    return try {
      val authResult = Identity.getAuthorizationClient(context).getAuthorizationResultFromIntent(data)
      val token = authResult.accessToken.orEmpty().trim()
      if (token.isNotBlank()) {
        Result.success(token)
      } else {
        Result.failure(IllegalStateException("アクセストークンを取得できませんでした。"))
      }
    } catch (e: Exception) {
      Result.failure(e)
    }
  }

  suspend fun invalidateToken(context: Context, token: String) = withContext(Dispatchers.IO) {
    val clean = token.trim()
    if (clean.isBlank()) return@withContext
    runCatching {
      GoogleAuthUtil.clearToken(context.applicationContext, clean)
    }
  }

  /**
   * Executes a Drive API operation with automatic token acquisition and single HTTP 401 refresh-retry.
   */
  suspend fun <T> executeWithAutoRetry(
    context: Context,
    cachedToken: String,
    onTokenUpdated: suspend (String) -> Unit,
    onNeedsConsent: (PendingIntent) -> Unit,
    block: suspend (accessToken: String) -> Result<T>,
  ): Result<T> {
    var token = cachedToken.trim()
    if (token.isBlank()) {
      when (val auth = authorize(context)) {
        is DriveAuthOutcome.Authorized -> {
          token = auth.accessToken
          onTokenUpdated(token)
        }
        is DriveAuthOutcome.NeedsConsent -> {
          onNeedsConsent(auth.pendingIntent)
          return Result.failure(IllegalStateException("Googleアカウントの権限承認が必要です。"))
        }
        is DriveAuthOutcome.Error -> {
          return Result.failure(IllegalStateException(auth.message))
        }
      }
    }

    val firstAttempt = block(token)
    val err = firstAttempt.exceptionOrNull()
    if (firstAttempt.isSuccess || err !is DriveUnauthorizedException) {
      return firstAttempt
    }

    // HTTP 401 received -> clear expired token, silently re-authorize, and retry once
    invalidateToken(context, token)
    return when (val refreshed = authorize(context)) {
      is DriveAuthOutcome.Authorized -> {
        onTokenUpdated(refreshed.accessToken)
        block(refreshed.accessToken)
      }
      is DriveAuthOutcome.NeedsConsent -> {
        onNeedsConsent(refreshed.pendingIntent)
        Result.failure(IllegalStateException("再認証が必要です。画面の案内に従って承認してください。"))
      }
      is DriveAuthOutcome.Error -> {
        Result.failure(IllegalStateException(refreshed.message))
      }
    }
  }
}
