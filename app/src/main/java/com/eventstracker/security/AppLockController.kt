package com.eventstracker.security

import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_WEAK
import androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL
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
 * Activity-scoped glue between [AppLockManager] and the UI. Shows the system prompt, which
 * accepts whatever the phone offers and the user turned on: fingerprint, face unlock and/or the
 * phone's own screen lock (PIN / pattern / password). It also queues app-PIN prompts for
 * sensitive actions (deleting events, clearing data, changing lock settings).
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
    fun biometricStatus(): BiometricStatus = BiometricAuth.biometricStatus(activity)
    fun deviceCredentialAvailable(): Boolean = BiometricAuth.deviceCredentialAvailable(activity)
    fun deviceCredentialSupported(): Boolean = BiometricAuth.deviceCredentialSupported()

    /** Authenticators the user turned on that this phone can use right now (0 = none). */
    private fun enabledAuthenticators(): Int {
        val config = manager.config.value
        var authenticators = 0
        if (config.biometricEnabled && biometricAvailable()) authenticators = authenticators or BIOMETRIC_WEAK
        if (config.deviceCredentialEnabled && deviceCredentialAvailable()) {
            authenticators = authenticators or DEVICE_CREDENTIAL
        }
        return authenticators
    }

    fun systemUnlockAvailable(): Boolean = enabledAuthenticators() != 0

    /** Label for the lock-screen button, e.g. "Use fingerprint / face". */
    fun systemUnlockLabel(): String {
        val authenticators = enabledAuthenticators()
        val bio = authenticators and BIOMETRIC_WEAK != 0
        val cred = authenticators and DEVICE_CREDENTIAL != 0
        return when {
            bio && cred -> "Use fingerprint, face or phone lock"
            cred -> "Use phone screen lock"
            else -> "Use fingerprint / face"
        }
    }

    /**
     * Runs [onAuthorized] right away when the app lock is off. Otherwise the user must pass the
     * system prompt (if fingerprint/face/phone lock is turned on) or type the app PIN first.
     * Cancelling does nothing.
     */
    fun authorize(reason: String, onAuthorized: () -> Unit) {
        if (!manager.isEnabled) {
            onAuthorized()
            return
        }
        val authenticators = enabledAuthenticators()
        if (authenticators != 0) {
            showPrompt(
                authenticators = authenticators,
                title = reason,
                subtitle = "Confirm it's you",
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

    /** Called from onResume: offers the system prompt once per lock. */
    fun autoPromptUnlock() {
        if (!manager.locked.value || autoPromptDone) return
        autoPromptDone = true
        promptUnlock()
    }

    fun onUnlocked() {
        autoPromptDone = false
    }

    fun promptUnlock() {
        val authenticators = enabledAuthenticators()
        if (!manager.locked.value || authenticators == 0) return
        showPrompt(
            authenticators = authenticators,
            title = "Unlock Remindly",
            subtitle = "Confirm it's you",
            onSuccess = { manager.unlock() },
            onFallback = {}
        )
    }

    /** Before turning fingerprint/face unlock on, make sure it actually works for this user. */
    fun confirmBiometricSetup(onSuccess: () -> Unit) {
        showPrompt(
            authenticators = BIOMETRIC_WEAK,
            title = "Turn on fingerprint / face unlock",
            subtitle = "Confirm with your fingerprint or face",
            onSuccess = onSuccess,
            onFallback = {},
            negativeText = "Cancel"
        )
    }

    /** Before accepting the phone's screen lock, have the user enter it once. */
    fun confirmDeviceCredentialSetup(onSuccess: () -> Unit) {
        showPrompt(
            authenticators = DEVICE_CREDENTIAL,
            title = "Use phone screen lock",
            subtitle = "Enter your phone's PIN, pattern or password",
            onSuccess = onSuccess,
            onFallback = {}
        )
    }

    /** Opens the phone's settings to add a fingerprint / face (or a screen lock first). */
    @Suppress("DEPRECATION") // ACTION_FINGERPRINT_ENROLL is the only enroll screen on Android 9–10.
    fun openBiometricEnrollment() {
        val intents = buildList {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                add(
                    Intent(Settings.ACTION_BIOMETRIC_ENROLL)
                        .putExtra(Settings.EXTRA_BIOMETRIC_AUTHENTICATORS_ALLOWED, BIOMETRIC_WEAK)
                )
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) add(Intent(Settings.ACTION_FINGERPRINT_ENROLL))
            add(Intent(Settings.ACTION_SECURITY_SETTINGS))
        }
        openFirst(intents)
    }

    fun openScreenLockSettings() {
        openFirst(listOf(Intent(Settings.ACTION_SECURITY_SETTINGS), Intent(Settings.ACTION_SETTINGS)))
    }

    private fun openFirst(intents: List<Intent>) {
        for (intent in intents) {
            if (runCatching { activity.startActivity(intent) }.isSuccess) return
        }
    }

    private fun showPrompt(
        authenticators: Int,
        title: String,
        subtitle: String,
        onSuccess: () -> Unit,
        onFallback: () -> Unit,
        negativeText: String = "Use app PIN"
    ) {
        if (promptShowing) return
        promptShowing = true
        val allowsDeviceCredential = authenticators and DEVICE_CREDENTIAL != 0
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
                        // "Use app PIN", sensor lockout, nothing enrolled, hardware errors…
                        else -> onFallback()
                    }
                }
                // onAuthenticationFailed = a single unrecognised finger/face; the prompt keeps going.
            }
        )
        val builder = BiometricPrompt.PromptInfo.Builder()
            .setTitle(title)
            .setSubtitle(subtitle)
            .setAllowedAuthenticators(authenticators)
            .setConfirmationRequired(false)
        // With the phone's screen lock allowed, the system prompt brings its own "Use PIN" button
        // and Android forbids a custom one.
        if (!allowsDeviceCredential) {
            builder.setNegativeButtonText(negativeText)
        }
        runCatching { prompt.authenticate(builder.build()) }.onFailure {
            promptShowing = false
            onFallback()
        }
    }
}

enum class BiometricStatus { AVAILABLE, NOT_ENROLLED, UNSUPPORTED }

object BiometricAuth {
    /**
     * Android 9+ only: below that androidx.biometric falls back to its own fingerprint dialog,
     * which needs an AppCompat theme this app doesn't use. Older phones use the PIN.
     * BIOMETRIC_WEAK covers fingerprint and any face/iris unlock the phone exposes to apps
     * (some phones keep their face unlock for the lock screen only).
     */
    fun isAvailable(context: Context): Boolean = biometricStatus(context) == BiometricStatus.AVAILABLE

    fun biometricStatus(context: Context): BiometricStatus {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return BiometricStatus.UNSUPPORTED
        return when (BiometricManager.from(context).canAuthenticate(BIOMETRIC_WEAK)) {
            BiometricManager.BIOMETRIC_SUCCESS -> BiometricStatus.AVAILABLE
            BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED -> BiometricStatus.NOT_ENROLLED
            else -> BiometricStatus.UNSUPPORTED
        }
    }

    /**
     * The phone's screen lock inside the system prompt needs Android 11+: on Android 9–10 the
     * library opens a separate screen, which would background (and re-lock) the app.
     */
    fun deviceCredentialSupported(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R

    fun deviceCredentialAvailable(context: Context): Boolean =
        deviceCredentialSupported() &&
            BiometricManager.from(context).canAuthenticate(DEVICE_CREDENTIAL) ==
            BiometricManager.BIOMETRIC_SUCCESS
}

val LocalAppLock = staticCompositionLocalOf<AppLockController?> { null }

/**
 * Returns `authorize(reason) { action }`. The action runs only after the user unlocks with
 * fingerprint/face/phone lock or the app PIN (or immediately when the app lock is off).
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
