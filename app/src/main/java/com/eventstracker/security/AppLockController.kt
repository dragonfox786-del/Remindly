package com.eventstracker.security

import android.content.Context
import android.os.Build
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_WEAK
import androidx.biometric.BiometricPrompt
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity

/** A sensitive action waiting for the user to prove it's them with the app PIN. */
class AuthRequest(val reason: String, val onAuthorized: () -> Unit)

/**
 * Activity-scoped glue between [AppLockManager] and the UI: shows the system biometric prompt and
 * queues PIN prompts for sensitive actions (deleting events, clearing data, changing lock settings).
 */
class AppLockController(
    private val activity: FragmentActivity,
    val manager: AppLockManager
) {
    var pinRequest by mutableStateOf<AuthRequest?>(null)
        private set

    private var promptShowing = false
    private var autoPromptDone = false

    fun biometricAvailable(): Boolean = BiometricAuth.isAvailable(activity)

    private fun biometricUsable(): Boolean =
        manager.config.value.biometricEnabled && biometricAvailable()

    /**
     * Runs [onAuthorized] right away when the app lock is off. Otherwise the user must pass the
     * biometric prompt (if turned on) or type the PIN first. Cancelling does nothing.
     */
    fun authorize(reason: String, onAuthorized: () -> Unit) {
        if (!manager.isEnabled) {
            onAuthorized()
            return
        }
        if (biometricUsable()) {
            showPrompt(
                title = reason,
                subtitle = "Confirm it's you",
                negative = "Use PIN",
                onSuccess = onAuthorized,
                onFallback = { pinRequest = AuthRequest(reason, onAuthorized) }
            )
        } else {
            pinRequest = AuthRequest(reason, onAuthorized)
        }
    }

    fun completePinRequest() {
        val request = pinRequest ?: return
        pinRequest = null
        request.onAuthorized()
    }

    fun cancelPinRequest() {
        pinRequest = null
    }

    /** Called from onResume: offers the biometric prompt once per lock. */
    fun autoPromptUnlock() {
        if (!manager.locked.value || autoPromptDone) return
        autoPromptDone = true
        promptUnlock()
    }

    fun onUnlocked() {
        autoPromptDone = false
    }

    fun promptUnlock() {
        if (!manager.locked.value || !biometricUsable()) return
        showPrompt(
            title = "Unlock Remindly",
            subtitle = "Use your fingerprint or face",
            negative = "Use PIN",
            onSuccess = { manager.unlock() },
            onFallback = {}
        )
    }

    /** Before turning biometric unlock on, make sure it actually works for this user. */
    fun confirmBiometricSetup(onSuccess: () -> Unit) {
        showPrompt(
            title = "Turn on biometric unlock",
            subtitle = "Confirm with your fingerprint or face",
            negative = "Cancel",
            onSuccess = onSuccess,
            onFallback = {}
        )
    }

    private fun showPrompt(
        title: String,
        subtitle: String,
        negative: String,
        onSuccess: () -> Unit,
        onFallback: () -> Unit
    ) {
        if (promptShowing) return
        promptShowing = true
        val prompt = BiometricPrompt(
            activity,
            ContextCompat.getMainExecutor(activity),
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    promptShowing = false
                    onSuccess()
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    promptShowing = false
                    when (errorCode) {
                        BiometricPrompt.ERROR_USER_CANCELED,
                        BiometricPrompt.ERROR_CANCELED -> Unit
                        // "Use PIN", sensor lockout, no enrolled biometrics, hardware errors…
                        else -> onFallback()
                    }
                }
                // onAuthenticationFailed = a single unrecognised finger; the prompt keeps going.
            }
        )
        val info = BiometricPrompt.PromptInfo.Builder()
            .setTitle(title)
            .setSubtitle(subtitle)
            .setNegativeButtonText(negative)
            .setAllowedAuthenticators(BIOMETRIC_WEAK)
            .setConfirmationRequired(false)
            .build()
        runCatching { prompt.authenticate(info) }.onFailure {
            promptShowing = false
            onFallback()
        }
    }
}

object BiometricAuth {
    /**
     * Android 9+ only: below that androidx.biometric falls back to its own fingerprint dialog,
     * which needs an AppCompat theme this app doesn't use. Older phones use the PIN.
     */
    fun isAvailable(context: Context): Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.P &&
            BiometricManager.from(context).canAuthenticate(BIOMETRIC_WEAK) ==
            BiometricManager.BIOMETRIC_SUCCESS
}

val LocalAppLock = staticCompositionLocalOf<AppLockController?> { null }

/**
 * Returns `authorize(reason) { action }`. The action runs only after the user unlocks with
 * biometrics or the PIN (or immediately when the app lock is off).
 */
@Composable
fun rememberSensitiveAction(): (String, () -> Unit) -> Unit {
    val controller = LocalAppLock.current
    return remember(controller) {
        { reason: String, action: () -> Unit ->
            if (controller == null) action() else controller.authorize(reason, action)
        }
    }
}
