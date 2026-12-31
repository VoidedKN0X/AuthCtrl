package com.vknxworks.authctrl.ui.lock

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Fingerprint
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.compose.material3.OutlinedTextField
import androidx.lifecycle.ProcessLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vknxworks.authctrl.R
import com.vknxworks.authctrl.container
import com.vknxworks.authctrl.data.vault.VaultStore
import com.vknxworks.authctrl.ui.components.CtrlAlertDialog
import com.vknxworks.authctrl.ui.components.CtrlButton
import com.vknxworks.authctrl.ui.components.CtrlSecondaryButton
import com.vknxworks.authctrl.ui.components.CtrlSwitch
import com.vknxworks.authctrl.ui.components.SectionLabel
import com.vknxworks.authctrl.ui.components.ctrlFieldColors
import com.vknxworks.authctrl.ui.theme.CtrlColors
import com.vknxworks.authctrl.ui.theme.CtrlShapes
import com.vknxworks.authctrl.ui.theme.pulseBackground
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Shows [content] only while the vault is unlocked. Before the first vault exists, the set-up screen; while
 * locked, the lock screen. Nothing of the app is composed behind them.
 */
@Composable
fun AppLockGate(content: @Composable () -> Unit) {
    val context = LocalContext.current
    val c = context.container
    val activity = context.findActivity()
    when {
        !c.vault.exists -> SetupScreen()
        !AppLock.unlocked -> {
            // Locking as the app closes must not open anything on a window that is going away.
            if (activity == null || !(activity.isFinishing || activity.isDestroyed)) LockScreen() else Box(Modifier.fillMaxSize())
        }
        else -> content()
    }
}

/** Swallows every touch, so nothing underneath a lock screen can be used. */
@Composable
private fun Modifier.blockTouches(): Modifier =
    clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { }

/** 72dp accent square with the lock, at the top of the lock and set-up screens. */
@Composable
private fun LockBadge() {
    Box(
        Modifier.size(72.dp).clip(RoundedCornerShape(24.dp)).background(CtrlColors.Accent),
        contentAlignment = Alignment.Center,
    ) { Icon(Icons.Outlined.Lock, null, Modifier.size(30.dp), tint = CtrlColors.OnAccent) }
}

/** The frame of the lock and set-up screens: badge, "VKNXWORKS · CTRL", title and message, then [body]. */
@Composable
private fun LockFrame(title: String, message: String, isError: Boolean, body: @Composable () -> Unit) {
    Surface(Modifier.fillMaxSize().blockTouches().pulseBackground(), color = Color.Transparent, contentColor = MaterialTheme.colorScheme.onBackground) {
        BoxWithConstraints(Modifier.fillMaxSize().systemBarsPadding().imePadding()) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .heightIn(min = maxHeight)
                    .padding(horizontal = 28.dp, vertical = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Spacer(Modifier.height(40.dp))
                LockBadge()
                Spacer(Modifier.height(28.dp))
                SectionLabel(stringResource(R.string.label_lock_brand))
                Spacer(Modifier.height(8.dp))
                Text(
                    title,
                    style = MaterialTheme.typography.headlineMedium.copy(fontSize = 32.sp, lineHeight = 38.sp, letterSpacing = (-0.03).em),
                    textAlign = TextAlign.Center,
                    color = CtrlColors.Text,
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (isError) CtrlColors.Error else CtrlColors.Muted,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.widthIn(max = 360.dp),
                )
                Spacer(Modifier.height(28.dp))
                Column(Modifier.fillMaxWidth().widthIn(max = 420.dp), verticalArrangement = Arrangement.spacedBy(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    body()
                }
            }
        }
    }
}

/** A password field with a show/hide button. Never filled in or remembered by keyboards (no suggestions). */
@Composable
fun PasswordField(
    value: String,
    onChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    imeAction: ImeAction = ImeAction.Done,
    onDone: () -> Unit = {},
) {
    var visible by remember { mutableStateOf(false) }
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        modifier = modifier.fillMaxWidth(),
        enabled = enabled,
        label = { Text(label) },
        singleLine = true,
        visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false, imeAction = imeAction),
        keyboardActions = KeyboardActions(onDone = { onDone() }, onGo = { onDone() }),
        trailingIcon = {
            IconButton(onClick = { visible = !visible }) {
                Icon(
                    if (visible) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                    stringResource(if (visible) R.string.password_hide else R.string.password_show),
                )
            }
        },
        textStyle = MaterialTheme.typography.bodyLarge,
        shape = CtrlShapes.Field,
        colors = ctrlFieldColors(),
    )
}

/** First start: choose the vault password (twice), optionally turn on fingerprint unlock. */
@Composable
private fun SetupScreen() {
    val context = LocalContext.current
    val c = context.container
    val bioAvailable = remember { AppLock.biometricAvailable(context) }
    var password by remember { mutableStateOf("") }
    var repeat by remember { mutableStateOf("") }
    var useBio by remember { mutableStateOf(bioAvailable) }
    var message by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }

    BackHandler { context.findActivity()?.moveTaskToBack(true) }

    fun create() {
        if (busy) return
        when {
            password.length < VaultStore.PASSWORD_MIN -> { message = context.getString(R.string.setup_too_short, VaultStore.PASSWORD_MIN); return }
            password != repeat -> { message = context.getString(R.string.setup_mismatch); return }
        }
        busy = true
        val chars = password.toCharArray()
        // Not in this screen's own scope: that ends with the screen (also on rotation), and then nothing would unlock.
        c.appScope.launch(Dispatchers.Main) {
            runCatching { withContext(Dispatchers.Default) { c.vault.create(chars) } }
                .onFailure { busy = false; message = context.getString(R.string.setup_failed) }
                .onSuccess {
                    chars.fill(' ')
                    password = ""
                    repeat = ""
                    // Both in one go: no frame with a vault that is locked. Left the app meanwhile: then it stays locked.
                    val here = ProcessLifecycleOwner.get().lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
                    if (here) c.onUnlocked() else AppLock.lock()
                    c.vault.announceCreated()
                    if (here && useBio) enrolBiometric(context)
                }
        }
    }

    LockFrame(
        title = stringResource(R.string.setup_title),
        message = message ?: stringResource(R.string.setup_intro, VaultStore.PASSWORD_MIN),
        isError = message != null,
    ) {
        PasswordField(password, { password = it; message = null }, stringResource(R.string.setup_password), enabled = !busy, imeAction = ImeAction.Next)
        PasswordField(repeat, { repeat = it; message = null }, stringResource(R.string.setup_repeat), enabled = !busy, onDone = ::create)
        Text(stringResource(R.string.setup_warning), style = MaterialTheme.typography.bodySmall, color = CtrlColors.Warning, textAlign = TextAlign.Center)
        if (bioAvailable) {
            androidx.compose.foundation.layout.Row(
                Modifier.fillMaxWidth().clip(CtrlShapes.Field).toggleable(value = useBio, role = androidx.compose.ui.semantics.Role.Switch, onValueChange = { useBio = it }).padding(vertical = 8.dp, horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Outlined.Fingerprint, null, Modifier.size(22.dp), tint = CtrlColors.Text)
                Spacer(Modifier.size(12.dp))
                Text(stringResource(R.string.setup_fingerprint), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                CtrlSwitch(useBio, onCheckedChange = null)
            }
        }
        Spacer(Modifier.height(4.dp))
        if (busy) {
            CircularProgressIndicator(Modifier.size(28.dp), strokeWidth = 2.dp, color = CtrlColors.AccentText)
            Text(stringResource(R.string.setup_working), style = MaterialTheme.typography.bodySmall, color = CtrlColors.Muted)
        } else {
            CtrlButton(stringResource(R.string.setup_create), onClick = ::create, modifier = Modifier.fillMaxWidth(), enabled = password.isNotEmpty() && repeat.isNotEmpty())
        }
    }
}

/** Turns on fingerprint unlock: a prompt with a new Keystore key, then a fingerprint slot in the vault. */
fun enrolBiometric(context: android.content.Context) {
    val c = context.container
    val activity = context.findActivity()
    val cipher = c.vault.biometricEnrolCipher()
    if (activity == null || cipher == null) {
        Toast.makeText(context, context.getString(R.string.lock_fingerprint_setup_failed), Toast.LENGTH_SHORT).show()
        return
    }
    AppLock.biometricPrompt(
        activity,
        context.getString(R.string.lock_fingerprint_enable_title),
        context.getString(R.string.lock_fingerprint_enable_subtitle),
        cipher,
    ) { unlocked ->
        c.appScope.launch {
            val ok = c.vault.finishBiometricEnrol(unlocked)
            if (!ok) withContext(Dispatchers.Main) {
                Toast.makeText(context, context.getString(R.string.lock_fingerprint_setup_failed), Toast.LENGTH_SHORT).show()
            }
        }
    }
}

/** The lock screen: password, fingerprint and "Forgot password?". */
@Composable
private fun LockScreen() {
    val context = LocalContext.current
    val c = context.container
    val vault = c.vault
    val activity = context.findActivity()
    val scope = rememberCoroutineScope()
    val settings by c.settings.settings.collectAsStateWithLifecycle()
    var password by remember { mutableStateOf("") }
    var message by remember { mutableStateOf<String?>(null) }
    var checking by remember { mutableStateOf(false) }
    var lockout by remember { mutableLongStateOf(vault.lockoutRemaining()) }
    var forgetting by remember { mutableStateOf(false) }
    val reminderDue = remember(AppLock.lockCount, settings.passwordReminder) { vault.passwordDue(settings.passwordReminder.days) }
    val bioAvailable = remember(AppLock.lockCount, AppLock.returns, reminderDue) {
        vault.biometricEnabled && AppLock.biometricAvailable(context) && !reminderDue
    }
    // A finger added on the phone turns fingerprint unlock off while this page is open.
    var bioGone by remember(AppLock.lockCount) { mutableStateOf(false) }

    LaunchedEffect(lockout > 0) {
        while (lockout > 0) {
            delay(500)
            lockout = vault.lockoutRemaining()
        }
    }

    fun opened(result: VaultStore.Result) {
        when (result) {
            VaultStore.Result.Ok -> { password = ""; c.onUnlocked() }
            VaultStore.Result.Wrong -> message = context.getString(R.string.lock_wrong_password)
            VaultStore.Result.LockedOut -> lockout = vault.lockoutRemaining()
            VaultStore.Result.Damaged -> message = context.getString(R.string.lock_damaged)
        }
    }

    fun askFingerprint() {
        val a = activity ?: return
        if (a.isFinishing || a.isDestroyed) return
        val cipher = vault.biometricUnlockCipher() ?: run {
            bioGone = !vault.biometricEnabled
            message = if (bioGone) context.getString(R.string.lock_fingerprint_changed) else null
            return
        }
        AppLock.biometricPrompt(
            a,
            context.getString(R.string.lock_prompt_title),
            context.getString(R.string.lock_prompt_subtitle),
            cipher,
            onError = { message = it },
        ) { unlocked ->
            scope.launch {
                checking = true
                val result = withContext(Dispatchers.Default) { vault.unlockWithBiometric(unlocked) }
                checking = false
                if (result == VaultStore.Result.Wrong) message = context.getString(R.string.lock_fingerprint_failed) else opened(result)
            }
        }
    }

    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val windowInfo = LocalWindowInfo.current
    // Offered on every lock and every time you come back to the lock screen, once the app is really on screen.
    LaunchedEffect(AppLock.lockCount, AppLock.returns) {
        if (!bioAvailable) return@LaunchedEffect
        awaitOnScreen(lifecycle, windowInfo)
        askFingerprint()
    }

    fun submit() {
        if (checking || lockout > 0 || password.isEmpty()) return
        val chars = password.toCharArray()
        checking = true
        message = null
        scope.launch {
            // scrypt is slow on purpose (it makes guessing slow too), so off the main thread.
            val result = withContext(Dispatchers.Default) { vault.unlockWithPassword(chars) }
            chars.fill(' ')
            checking = false
            if (result != VaultStore.Result.Ok) lockout = vault.lockoutRemaining()
            opened(result)
        }
    }

    BackHandler { activity?.moveTaskToBack(true) }
    LockFrame(
        title = stringResource(R.string.lock_title),
        message = when {
            lockout > 0 -> stringResource(R.string.lock_too_many, ((lockout + 999) / 1000).toInt())
            message != null -> message!!
            reminderDue && vault.biometricEnabled -> stringResource(R.string.lock_reminder)
            else -> stringResource(R.string.lock_enter_password)
        },
        isError = lockout > 0 || message != null,
    ) {
        // Beside the message above, which may say "Wrong password" at the same time.
        c.passwordNote?.let { Text(stringResource(it), style = MaterialTheme.typography.bodyMedium, color = CtrlColors.Text, textAlign = TextAlign.Center) }
        PasswordField(password, { password = it; message = null }, stringResource(R.string.lock_password), enabled = !checking && lockout == 0L, onDone = ::submit)
        if (checking) {
            CircularProgressIndicator(Modifier.size(28.dp), strokeWidth = 2.dp, color = CtrlColors.AccentText)
        } else {
            CtrlButton(stringResource(R.string.lock_unlock), onClick = ::submit, modifier = Modifier.fillMaxWidth(), enabled = password.isNotEmpty() && lockout == 0L)
            if (bioAvailable && !bioGone) {
                CtrlSecondaryButton(onClick = ::askFingerprint, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Outlined.Fingerprint, null, Modifier.size(20.dp))
                    Spacer(Modifier.size(10.dp))
                    Text(stringResource(R.string.lock_use_fingerprint))
                }
            }
        }
        TextButton(onClick = { forgetting = true }) { Text(stringResource(R.string.lock_forgot), color = CtrlColors.Muted) }
    }
    if (forgetting) {
        CtrlAlertDialog(
            onDismissRequest = { forgetting = false },
            title = { Text(stringResource(R.string.lock_forgot_title)) },
            scrolls = true,
            text = {
                val screenLock = remember { AppLock.screenLockSet(context) }
                Text(stringResource(R.string.lock_forgot_body) + (if (screenLock) " " + stringResource(R.string.lock_forgot_screen_lock) else ""))
            },
            confirmButton = {
                TextButton(onClick = {
                    forgetting = false
                    val a = activity
                    if (!AppLock.screenLockSet(context)) {
                        scope.launch { if (!c.forgetEverything()) message = context.getString(R.string.lock_forgot_failed) }
                    } else if (a != null && !a.isFinishing && !a.isDestroyed) {
                        // Only the phone's owner may wipe it: confirm with the phone's own screen lock first.
                        AppLock.screenLockAuthenticate(a, onCancel = {}) { error ->
                            if (error == null) scope.launch { if (!c.forgetEverything()) message = context.getString(R.string.lock_forgot_failed) } else message = error
                        }
                    }
                }) { Text(stringResource(R.string.lock_forgot_confirm), color = CtrlColors.Error) }
            },
            dismissButton = { TextButton(onClick = { forgetting = false }) { Text(stringResource(R.string.cancel), color = CtrlColors.Text) } },
            guard = true,
        )
    }
}

/**
 * Asks for the vault password (or a fingerprint) again before secrets are shown or written out in plain text.
 * [onConfirmed] runs once it's confirmed.
 */
@Composable
fun ReauthDialog(title: String, onDismiss: () -> Unit, onConfirmed: () -> Unit) {
    val context = LocalContext.current
    val c = context.container
    val scope = rememberCoroutineScope()
    var password by remember { mutableStateOf("") }
    var checking by remember { mutableStateOf(false) }
    var wrong by remember { mutableStateOf(false) }
    var lockout by remember { mutableLongStateOf(c.vault.lockoutRemaining()) }
    val bio = remember { c.vault.biometricEnabled && AppLock.biometricAvailable(context) }

    fun check() {
        if (checking || password.isEmpty() || lockout > 0) return
        val chars = password.toCharArray()
        checking = true
        scope.launch {
            val ok = withContext(Dispatchers.Default) { c.vault.checkPassword(chars) }
            chars.fill(' ')
            checking = false
            if (ok) onConfirmed() else {
                wrong = true
                // Too many wrong tries start the same waiting time as on the lock screen.
                lockout = c.vault.lockoutRemaining()
            }
        }
    }
    LaunchedEffect(lockout > 0) {
        while (lockout > 0) {
            kotlinx.coroutines.delay(1000)
            lockout = c.vault.lockoutRemaining()
        }
    }

    fun fingerprint() {
        val a = context.findActivity() ?: return
        val cipher = c.vault.biometricUnlockCipher() ?: return
        AppLock.biometricPrompt(a, title, context.getString(R.string.reauth_prompt_subtitle), cipher) { unlocked ->
            if (c.vault.checkBiometric(unlocked)) onConfirmed() else wrong = true
        }
    }

    CtrlAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, style = MaterialTheme.typography.titleLarge) },
        scrolls = true,
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(stringResource(R.string.reauth_body), style = MaterialTheme.typography.bodyMedium)
                PasswordField(password, { password = it; wrong = false }, stringResource(R.string.lock_password), enabled = !checking && lockout == 0L, onDone = ::check)
                if (lockout > 0) Text(stringResource(R.string.lock_too_many, ((lockout + 999) / 1000).toInt()), color = CtrlColors.Error, style = MaterialTheme.typography.bodySmall)
                else if (wrong) Text(stringResource(R.string.lock_wrong_password), color = CtrlColors.Error, style = MaterialTheme.typography.bodySmall)
                if (bio) {
                    TextButton(onClick = ::fingerprint) {
                        Icon(Icons.Outlined.Fingerprint, null, Modifier.size(18.dp), tint = CtrlColors.AccentText)
                        Spacer(Modifier.size(8.dp))
                        Text(stringResource(R.string.lock_use_fingerprint), color = CtrlColors.AccentText)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = ::check, enabled = !checking && password.isNotEmpty() && lockout == 0L) {
                if (checking) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp) else Text(stringResource(R.string.reauth_confirm))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel), color = CtrlColors.Text) } },
        guard = true,
    )
}
