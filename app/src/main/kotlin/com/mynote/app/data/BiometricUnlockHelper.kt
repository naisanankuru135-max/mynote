package com.mynote.app.data

import android.content.Context
import android.content.ContextWrapper
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity

/**
 * Helper for checking biometric availability and launching [BiometricPrompt]
 * to unlock PIN-protected notebooks alongside PIN verification (Tickets R1-25 & R4-10).
 */
object BiometricUnlockHelper {

  private const val ALLOWED_AUTHENTICATORS =
    BiometricManager.Authenticators.BIOMETRIC_STRONG or BiometricManager.Authenticators.BIOMETRIC_WEAK

  fun canAuthenticate(context: Context): Boolean {
    val manager = BiometricManager.from(context)
    return manager.canAuthenticate(ALLOWED_AUTHENTICATORS) == BiometricManager.BIOMETRIC_SUCCESS
  }

  tailrec fun findFragmentActivity(context: Context): FragmentActivity? = when (context) {
    is FragmentActivity -> context
    is ContextWrapper -> findFragmentActivity(context.baseContext)
    else -> null
  }

  fun promptUnlock(
    context: Context,
    title: String = "ロックされたノートを解除",
    subtitle: String = "指紋・顔認証で本人確認を行ってください",
    negativeButtonText: String = "PINで入力",
    onSuccess: () -> Unit,
    onFallbackOrError: (String?) -> Unit = {},
  ) {
    val activity = findFragmentActivity(context)
    if (activity == null || !canAuthenticate(context)) {
      onFallbackOrError(null)
      return
    }
    val executor = ContextCompat.getMainExecutor(activity)
    val prompt = BiometricPrompt(
      activity,
      executor,
      object : BiometricPrompt.AuthenticationCallback() {
        override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
          onSuccess()
        }

        override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
          val msg = if (errorCode == BiometricPrompt.ERROR_NEGATIVE_BUTTON ||
            errorCode == BiometricPrompt.ERROR_USER_CANCELED
          ) {
            null
          } else {
            errString.toString()
          }
          onFallbackOrError(msg)
        }
      },
    )
    val info = BiometricPrompt.PromptInfo.Builder()
      .setTitle(title)
      .setSubtitle(subtitle)
      .setNegativeButtonText(negativeButtonText)
      .setAllowedAuthenticators(ALLOWED_AUTHENTICATORS)
      .build()
    prompt.authenticate(info)
  }
}
