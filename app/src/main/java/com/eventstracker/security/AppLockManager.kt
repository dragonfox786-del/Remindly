package com.eventstracker.security

import android.content.Context
import android.os.SystemClock
import android.util.Base64
import com.eventstracker.widgets.WidgetRefresh
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec
import javax.inject.Inject
import javax.inject.Singleton

data class AppLockConfig(
    val enabled: Boolean = false,
    val biometricEnabled: Boolean = false,
    /** Accept the phone's own screen lock (PIN / pattern / password) in the system prompt. */
    val deviceCredentialEnabled: Boolean = false,
    val autoLockMs: Long = 0L,
    val pinLength: Int = 0
)

sealed interface PinCheck {
    data object Ok : PinCheck
    data class Wrong(val attemptsLeft: Int) : PinCheck
    data class LockedOut(val secondsLeft: Long) : PinCheck
}

/**
 * Owns the app-lock secret and the locked/unlocked state.
 *
 * The PIN is never stored: only a salted PBKDF2-SHA256 hash lives in a private SharedPreferences
 * file that is excluded from cloud backup and device transfer (see res/xml backup rules), so a
 * forgotten PIN can't travel to another device. Wrong guesses are throttled with a growing,
 * persisted lockout so the small PIN space can't be brute-forced through the UI.
 */
@Singleton
class AppLockManager @Inject constructor(
    @ApplicationContext context: Context
) {
    private val appContext = context.applicationContext
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _config = MutableStateFlow(readConfig())
    val config: StateFlow<AppLockConfig> = _config.asStateFlow()

    /** Cold start with the lock on = locked. */
    private val _locked = MutableStateFlow(_config.value.enabled)
    val locked: StateFlow<Boolean> = _locked.asStateFlow()

    private var backgroundedAt = 0L

    val isEnabled: Boolean get() = _config.value.enabled

    fun onAppBackgrounded() {
        if (isEnabled && !_locked.value) backgroundedAt = SystemClock.elapsedRealtime()
    }

    fun onAppForegrounded() {
        if (!isEnabled || backgroundedAt == 0L) return
        val away = SystemClock.elapsedRealtime() - backgroundedAt
        backgroundedAt = 0L
        if (away >= _config.value.autoLockMs) _locked.value = true
    }

    fun lockNow() {
        if (isEnabled) _locked.value = true
    }

    fun unlock() {
        resetFailures()
        _locked.value = false
    }

    /** Turns the lock on with a new PIN. The current session stays unlocked. */
    fun enable(pin: String) {
        storePin(pin)
        prefs.edit()
            .putBoolean(KEY_ENABLED, true)
            .putBoolean(KEY_BIOMETRIC, false)
            .putBoolean(KEY_DEVICE_CREDENTIAL, false)
            .apply()
        resetFailures()
        refresh()
        _locked.value = false
        refreshWidgets()
    }

    fun changePin(pin: String) {
        storePin(pin)
        refresh()
    }

    /** Removes the PIN and every lock setting. */
    fun disable() {
        prefs.edit().clear().apply()
        refresh()
        backgroundedAt = 0L
        _locked.value = false
        refreshWidgets()
    }

    /** Widgets hide their details while the lock is on, so redraw them when it is toggled. */
    private fun refreshWidgets() {
        CoroutineScope(SupervisorJob() + Dispatchers.Default).launch {
            runCatching { WidgetRefresh.refreshAllWidgets(appContext) }
        }
    }

    fun setBiometricEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_BIOMETRIC, enabled).apply()
        refresh()
    }

    fun setDeviceCredentialEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_DEVICE_CREDENTIAL, enabled).apply()
        refresh()
    }

    fun setAutoLockMs(ms: Long) {
        prefs.edit().putLong(KEY_AUTO_LOCK_MS, ms).apply()
        refresh()
    }

    fun lockoutSecondsLeft(): Long {
        val until = prefs.getLong(KEY_LOCKOUT_UNTIL, 0L)
        val left = until - System.currentTimeMillis()
        return if (left > 0) (left + 999) / 1000 else 0L
    }

    fun verifyPin(pin: String): PinCheck {
        lockoutSecondsLeft().takeIf { it > 0 }?.let { return PinCheck.LockedOut(it) }
        val salt = prefs.getString(KEY_SALT, null)?.let { Base64.decode(it, Base64.NO_WRAP) }
        val hash = prefs.getString(KEY_HASH, null)?.let { Base64.decode(it, Base64.NO_WRAP) }
        if (salt == null || hash == null) return PinCheck.Wrong(0)

        if (MessageDigest.isEqual(hash, derive(pin, salt))) {
            resetFailures()
            return PinCheck.Ok
        }
        val failures = prefs.getInt(KEY_FAILURES, 0) + 1
        val editor = prefs.edit().putInt(KEY_FAILURES, failures)
        return if (failures % MAX_ATTEMPTS == 0) {
            // 30s, 60s, 120s … capped at 15 minutes.
            val step = (failures / MAX_ATTEMPTS - 1).coerceAtMost(5)
            val seconds = (BASE_LOCKOUT_SECONDS shl step).coerceAtMost(MAX_LOCKOUT_SECONDS)
            editor.putLong(KEY_LOCKOUT_UNTIL, System.currentTimeMillis() + seconds * 1000).apply()
            PinCheck.LockedOut(seconds)
        } else {
            editor.apply()
            PinCheck.Wrong(MAX_ATTEMPTS - failures % MAX_ATTEMPTS)
        }
    }

    private fun resetFailures() {
        prefs.edit().remove(KEY_FAILURES).remove(KEY_LOCKOUT_UNTIL).apply()
    }

    private fun storePin(pin: String) {
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        prefs.edit()
            .putString(KEY_SALT, Base64.encodeToString(salt, Base64.NO_WRAP))
            .putString(KEY_HASH, Base64.encodeToString(derive(pin, salt), Base64.NO_WRAP))
            .putInt(KEY_PIN_LENGTH, pin.length)
            .apply()
    }

    private fun derive(pin: String, salt: ByteArray): ByteArray {
        val spec = PBEKeySpec(pin.toCharArray(), salt, ITERATIONS, 256)
        return try {
            SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }

    private fun refresh() {
        _config.value = readConfig()
    }

    private fun readConfig() = AppLockConfig(
        enabled = prefs.getBoolean(KEY_ENABLED, false) && prefs.contains(KEY_HASH),
        biometricEnabled = prefs.getBoolean(KEY_BIOMETRIC, false),
        deviceCredentialEnabled = prefs.getBoolean(KEY_DEVICE_CREDENTIAL, false),
        autoLockMs = prefs.getLong(KEY_AUTO_LOCK_MS, 0L),
        pinLength = prefs.getInt(KEY_PIN_LENGTH, 0)
    )

    companion object {
        const val PREFS_NAME = "remindly_app_lock"
        const val MIN_PIN = 4
        const val MAX_PIN = 8
        val AUTO_LOCK_OPTIONS = listOf(0L to "Immediately", 60_000L to "After 1 minute", 300_000L to "After 5 minutes")

        private const val KEY_ENABLED = "enabled"
        private const val KEY_BIOMETRIC = "biometric"
        private const val KEY_DEVICE_CREDENTIAL = "device_credential"
        private const val KEY_AUTO_LOCK_MS = "auto_lock_ms"
        private const val KEY_SALT = "salt"
        private const val KEY_HASH = "hash"
        private const val KEY_PIN_LENGTH = "pin_length"
        private const val KEY_FAILURES = "failures"
        private const val KEY_LOCKOUT_UNTIL = "lockout_until"
        private const val ITERATIONS = 20_000
        private const val MAX_ATTEMPTS = 5
        private const val BASE_LOCKOUT_SECONDS = 30L
        private const val MAX_LOCKOUT_SECONDS = 15 * 60L
    }
}
