package com.loveconnect.app.util

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.os.Build
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity

tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

tailrec fun Context.findFragmentActivity(): FragmentActivity? = when (this) {
    is FragmentActivity -> this
    is ContextWrapper -> baseContext.findFragmentActivity()
    else -> null
}

enum class BiometricOutcome {
    AUTHENTICATED,
    NO_CREDENTIAL_ENROLLED,
    FAILED_OR_CANCELLED,
}

object BiometricAuthHelper {

    fun authenticate(
        context: Context,
        title: String,
        subtitle: String,
        onResult: (BiometricOutcome, String?) -> Unit,
    ) {
        val activity = context.findFragmentActivity()
        if (activity == null) {
            // Fail closed whenever Activity host cannot be resolved
            onResult(BiometricOutcome.FAILED_OR_CANCELLED, "Biometric prompt unavailable in current window.")
            return
        }

        val bm = BiometricManager.from(activity)
        val canAuth = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            bm.canAuthenticate(
                BiometricManager.Authenticators.BIOMETRIC_STRONG or
                    BiometricManager.Authenticators.DEVICE_CREDENTIAL,
            )
        } else {
            @Suppress("DEPRECATION")
            bm.canAuthenticate()
        }

        when (canAuth) {
            BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED,
            BiometricManager.BIOMETRIC_ERROR_NO_HARDWARE,
            BiometricManager.BIOMETRIC_ERROR_HW_UNAVAILABLE -> {
                onResult(BiometricOutcome.NO_CREDENTIAL_ENROLLED, null)
                return
            }
            BiometricManager.BIOMETRIC_SUCCESS -> Unit
            else -> {
                onResult(BiometricOutcome.FAILED_OR_CANCELLED, "Biometric hardware not ready.")
                return
            }
        }

        val prompt = BiometricPrompt(
            activity,
            ContextCompat.getMainExecutor(activity),
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    onResult(BiometricOutcome.AUTHENTICATED, null)
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    onResult(BiometricOutcome.FAILED_OR_CANCELLED, errString.toString())
                }
            },
        )

        val infoBuilder = BiometricPrompt.PromptInfo.Builder()
            .setTitle(title)
            .setSubtitle(subtitle)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            infoBuilder.setAllowedAuthenticators(
                BiometricManager.Authenticators.BIOMETRIC_STRONG or
                    BiometricManager.Authenticators.DEVICE_CREDENTIAL,
            )
        } else {
            @Suppress("DEPRECATION")
            infoBuilder.setDeviceCredentialAllowed(true)
        }

        runCatching {
            prompt.authenticate(infoBuilder.build())
        }.onFailure { err ->
            // Strictly fail CLOSED on unexpected prompt errors
            onResult(BiometricOutcome.FAILED_OR_CANCELLED, err.message ?: "Authentication error")
        }
    }
}
