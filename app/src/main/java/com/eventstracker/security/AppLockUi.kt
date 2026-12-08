package com.eventstracker.security

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockClock
import androidx.compose.material.icons.filled.Password
import androidx.compose.material.icons.filled.PhonelinkLock
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import android.app.Activity
import com.eventstracker.ui.screens.settings.SettingsItem
import com.eventstracker.ui.screens.settings.SettingsSection
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Wraps the whole app. While locked, the app content is hidden (and removed from accessibility)
 * behind an opaque lock screen; the lock UI itself lives in a full-screen dialog window so it also
 * sits above any dialog a screen had open. PIN prompts for sensitive actions are rendered here.
 */
@Composable
fun AppLockHost(controller: AppLockController, content: @Composable () -> Unit) {
    val locked by controller.manager.locked.collectAsState()
    val context = LocalContext.current

    LaunchedEffect(locked) {
        if (locked) controller.cancelPinRequest() else controller.onUnlocked()
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(if (locked) Modifier.clearAndSetSemantics { } else Modifier)
        ) {
            content()
        }
        if (locked) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background)
            )
            BackHandler { (context as? Activity)?.moveTaskToBack(true) }
            Dialog(
                onDismissRequest = { (context as? Activity)?.moveTaskToBack(true) },
                properties = DialogProperties(
                    dismissOnBackPress = true,
                    dismissOnClickOutside = false,
                    usePlatformDefaultWidth = false,
                    decorFitsSystemWindows = false
                )
            ) {
                LockScreen(controller)
            }
        }
    }

    if (!locked) {
        controller.pinRequest?.let { request ->
            PinPromptDialog(
                manager = controller.manager,
                reason = request.reason,
                onVerified = { controller.completePinRequest() },
                onDismiss = { controller.cancelPinRequest() }
            )
        }
    }
}

@Composable
private fun LockScreen(controller: AppLockController) {
    val config by controller.manager.config.collectAsState()
    // Re-checked on every config change so the button matches what's turned on.
    val showBiometric = remember(config) { controller.systemUnlockAvailable() }

    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .systemBarsPadding()
                .padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(
                modifier = Modifier.widthIn(max = 360.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Surface(
                    modifier = Modifier.size(72.dp),
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.Lock,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(34.dp)
                        )
                    }
                }
                Spacer(Modifier.height(20.dp))
                Text("Remindly is locked", style = MaterialTheme.typography.headlineSmall)
                Spacer(Modifier.height(6.dp))
                Text(
                    "Enter your PIN to continue",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(24.dp))
                PinEntry(
                    manager = controller.manager,
                    autoFocus = !showBiometric,
                    submitLabel = "Unlock",
                    onVerified = { controller.manager.unlock() }
                )
                if (showBiometric) {
                    Spacer(Modifier.height(12.dp))
                    OutlinedButton(
                        onClick = { controller.promptUnlock() },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.Fingerprint, contentDescription = null)
                        Spacer(Modifier.size(8.dp))
                        Text(controller.systemUnlockLabel())
                    }
                }
            }
        }
    }
}

/** PIN field + submit button with wrong-attempt and lockout handling. */
@Composable
private fun PinEntry(
    manager: AppLockManager,
    autoFocus: Boolean,
    submitLabel: String,
    onVerified: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val pinLength = manager.config.collectAsState().value.pinLength
    var pin by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var checking by remember { mutableStateOf(false) }
    var lockoutLeft by remember { mutableLongStateOf(manager.lockoutSecondsLeft()) }
    val focusRequester = remember { FocusRequester() }

    LaunchedEffect(lockoutLeft > 0) {
        while (lockoutLeft > 0) {
            delay(1_000)
            lockoutLeft = manager.lockoutSecondsLeft()
        }
        if (error?.startsWith("Too many") == true) error = null
    }
    LaunchedEffect(Unit) {
        if (autoFocus) runCatching { focusRequester.requestFocus() }
    }

    fun submit() {
        if (checking || lockoutLeft > 0 || pin.length < AppLockManager.MIN_PIN) return
        checking = true
        val attempt = pin
        scope.launch {
            val result = withContext(Dispatchers.Default) { manager.verifyPin(attempt) }
            checking = false
            pin = ""
            when (result) {
                PinCheck.Ok -> { error = null; onVerified() }
                is PinCheck.Wrong -> error = "Wrong PIN. ${result.attemptsLeft} attempt(s) left."
                is PinCheck.LockedOut -> {
                    lockoutLeft = result.secondsLeft
                    error = "Too many wrong attempts."
                }
            }
        }
    }

    val enabled = lockoutLeft == 0L && !checking
    OutlinedTextField(
        value = pin,
        onValueChange = { value ->
            val digits = value.filter(Char::isDigit).take(AppLockManager.MAX_PIN)
            pin = digits
            if (pinLength > 0 && digits.length == pinLength) submit()
        },
        enabled = enabled,
        label = { Text("PIN") },
        singleLine = true,
        isError = error != null,
        visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(
            keyboardType = KeyboardType.NumberPassword,
            imeAction = ImeAction.Done
        ),
        keyboardActions = KeyboardActions(onDone = { submit() }),
        supportingText = {
            val text = when {
                lockoutLeft > 0 -> "Too many wrong attempts. Try again in ${lockoutLeft}s."
                else -> error
            }
            if (text != null) Text(text)
        },
        modifier = Modifier
            .fillMaxWidth()
            .focusRequester(focusRequester)
    )
    Spacer(Modifier.height(8.dp))
    Button(
        onClick = { submit() },
        enabled = enabled && pin.length >= AppLockManager.MIN_PIN,
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(submitLabel)
    }
}

@Composable
private fun PinPromptDialog(
    manager: AppLockManager,
    reason: String,
    onVerified: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Default.Shield, contentDescription = null) },
        title = { Text(reason, textAlign = TextAlign.Center) },
        text = {
            Column {
                Text(
                    "Enter your app PIN to confirm.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(12.dp))
                PinEntry(
                    manager = manager,
                    autoFocus = true,
                    submitLabel = "Confirm",
                    onVerified = onVerified
                )
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun SetPinDialog(title: String, onDone: (String) -> Unit, onDismiss: () -> Unit) {
    var pin by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }

    fun save() {
        error = when {
            pin.length < AppLockManager.MIN_PIN ->
                "Use ${AppLockManager.MIN_PIN}–${AppLockManager.MAX_PIN} digits."
            pin != confirm -> "PINs don't match."
            pin.all { it == pin[0] } -> "Too easy to guess. Avoid repeating one digit."
            else -> null
        }
        if (error == null) onDone(pin)
    }

    val pinOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword, imeAction = ImeAction.Next)
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Default.Password, contentDescription = null) },
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "Needed to open Remindly, delete events and clear data. " +
                        "If you forget it, the only way back in is clearing the app's data.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = pin,
                    onValueChange = { pin = it.filter(Char::isDigit).take(AppLockManager.MAX_PIN); error = null },
                    label = { Text("New PIN (${AppLockManager.MIN_PIN}–${AppLockManager.MAX_PIN} digits)") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = pinOptions,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = confirm,
                    onValueChange = { confirm = it.filter(Char::isDigit).take(AppLockManager.MAX_PIN); error = null },
                    label = { Text("Confirm PIN") },
                    singleLine = true,
                    isError = error != null,
                    supportingText = { error?.let { Text(it) } },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = pinOptions.copy(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { save() }),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = { TextButton(onClick = { save() }) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

/** "Security" block for the Settings screen. */
@Composable
fun AppLockSettingsSection(onMessage: (String) -> Unit) {
    val controller = LocalAppLock.current ?: return
    val manager = controller.manager
    val config by manager.config.collectAsState()

    // Coming back from phone settings (fingerprint / screen lock added) must refresh availability.
    var resumeTick by remember { mutableIntStateOf(0) }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) resumeTick++
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    val biometricStatus = remember(resumeTick, config) { controller.biometricStatus() }
    val biometricAvailable = biometricStatus == BiometricStatus.AVAILABLE
    val credentialSupported = controller.deviceCredentialSupported()
    val credentialAvailable = remember(resumeTick, config) { controller.deviceCredentialAvailable() }

    var showSetPin by remember { mutableStateOf(false) }
    var showBiometricOffer by remember { mutableStateOf(false) }
    var showChangePin by remember { mutableStateOf(false) }
    var showAutoLock by remember { mutableStateOf(false) }

    if (showSetPin) {
        SetPinDialog(
            title = "Set app PIN",
            onDone = { pin ->
                manager.enable(pin)
                showSetPin = false
                if (biometricAvailable) showBiometricOffer = true else onMessage("App lock is on")
            },
            onDismiss = { showSetPin = false }
        )
    }
    if (showBiometricOffer) {
        AlertDialog(
            onDismissRequest = { showBiometricOffer = false },
            icon = { Icon(Icons.Default.Fingerprint, contentDescription = null) },
            title = { Text("Unlock with fingerprint / face?") },
            text = { Text("Use your phone's fingerprint or face unlock instead of typing the PIN. The PIN keeps working as a backup.") },
            confirmButton = {
                TextButton(onClick = {
                    showBiometricOffer = false
                    controller.confirmBiometricSetup {
                        manager.setBiometricEnabled(true)
                        onMessage("Fingerprint / face unlock is on")
                    }
                }) { Text("Turn on") }
            },
            dismissButton = {
                TextButton(onClick = {
                    showBiometricOffer = false
                    onMessage("App lock is on")
                }) { Text("Not now") }
            }
        )
    }
    if (showChangePin) {
        SetPinDialog(
            title = "Change app PIN",
            onDone = { pin ->
                manager.changePin(pin)
                showChangePin = false
                onMessage("PIN changed")
            },
            onDismiss = { showChangePin = false }
        )
    }
    if (showAutoLock) {
        AlertDialog(
            onDismissRequest = { showAutoLock = false },
            title = { Text("Auto-lock") },
            text = {
                Column {
                    AppLockManager.AUTO_LOCK_OPTIONS.forEach { (ms, label) ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    showAutoLock = false
                                    if (ms != config.autoLockMs) {
                                        controller.authorize("Change auto-lock") { manager.setAutoLockMs(ms) }
                                    }
                                }
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(selected = ms == config.autoLockMs, onClick = null)
                            Spacer(Modifier.size(12.dp))
                            Text(label)
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showAutoLock = false }) { Text("Close") } }
        )
    }

    val toggleLock: () -> Unit = {
        if (config.enabled) {
            controller.authorize("Turn off app lock") {
                manager.disable()
                onMessage("App lock is off")
            }
        } else {
            showSetPin = true
        }
    }

    SettingsSection(title = "Security") {
        SettingsItem(
            icon = Icons.Default.Lock,
            title = "App lock",
            subtitle = if (config.enabled) {
                "PIN needed to open the app, delete events or clear data"
            } else {
                "Protect Remindly and your events with a PIN"
            },
            onClick = toggleLock,
            trailing = { Switch(checked = config.enabled, onCheckedChange = { toggleLock() }) }
        )
        if (config.enabled) {
            val toggleBiometric: () -> Unit = {
                when {
                    config.biometricEnabled ->
                        controller.authorize("Turn off fingerprint / face unlock") { manager.setBiometricEnabled(false) }
                    biometricAvailable -> controller.confirmBiometricSetup {
                        manager.setBiometricEnabled(true)
                        onMessage("Fingerprint / face unlock is on")
                    }
                    biometricStatus == BiometricStatus.NOT_ENROLLED -> controller.openBiometricEnrollment()
                    else -> onMessage("This phone doesn't let apps use fingerprint or face unlock")
                }
            }
            SettingsItem(
                icon = Icons.Default.Fingerprint,
                title = "Unlock with fingerprint / face",
                subtitle = when {
                    biometricAvailable -> "Any fingerprint or face unlock your phone allows apps to use. PIN stays as backup"
                    biometricStatus == BiometricStatus.NOT_ENROLLED -> "None set up on this phone — tap to add one"
                    else -> "Not supported on this phone — use the PIN or phone screen lock"
                },
                onClick = toggleBiometric,
                trailing = {
                    Switch(
                        checked = config.biometricEnabled && biometricAvailable,
                        enabled = biometricAvailable || config.biometricEnabled,
                        onCheckedChange = { toggleBiometric() }
                    )
                }
            )
            if (credentialSupported) {
                val toggleCredential: () -> Unit = {
                    when {
                        config.deviceCredentialEnabled ->
                            controller.authorize("Turn off phone screen lock") { manager.setDeviceCredentialEnabled(false) }
                        credentialAvailable -> controller.confirmDeviceCredentialSetup {
                            manager.setDeviceCredentialEnabled(true)
                            onMessage("Phone screen lock can now unlock Remindly")
                        }
                        else -> controller.openScreenLockSettings()
                    }
                }
                SettingsItem(
                    icon = Icons.Default.PhonelinkLock,
                    title = "Use phone screen lock",
                    subtitle = if (credentialAvailable || config.deviceCredentialEnabled) {
                        "Your phone's PIN, pattern or password also unlocks Remindly"
                    } else {
                        "No screen lock on this phone — tap to set one"
                    },
                    onClick = toggleCredential,
                    trailing = {
                        Switch(
                            checked = config.deviceCredentialEnabled && credentialAvailable,
                            enabled = credentialAvailable || config.deviceCredentialEnabled,
                            onCheckedChange = { toggleCredential() }
                        )
                    }
                )
            }
            SettingsItem(
                icon = Icons.Default.Password,
                title = "Change PIN",
                subtitle = "Confirm your current PIN first",
                onClick = { controller.authorize("Change PIN") { showChangePin = true } },
                showChevron = true
            )
            SettingsItem(
                icon = Icons.Default.LockClock,
                title = "Auto-lock",
                subtitle = AppLockManager.AUTO_LOCK_OPTIONS
                    .firstOrNull { it.first == config.autoLockMs }?.second ?: "Immediately",
                onClick = { showAutoLock = true },
                showChevron = true
            )
            SettingsItem(
                icon = Icons.Default.Shield,
                title = "Lock now",
                subtitle = "Lock Remindly until you unlock it again",
                onClick = { manager.lockNow() }
            )
        }
    }
}
