package com.vknxworks.authctrl.ui.settings

import android.widget.Toast
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Backup
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.Highlight
import androidx.compose.material.icons.outlined.HourglassBottom
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Minimize
import androidx.compose.material.icons.outlined.PauseCircle
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Vibration
import androidx.compose.material.icons.outlined.Fingerprint
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.LockClock
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.Opacity
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Password
import androidx.compose.material.icons.outlined.ScreenLockPortrait
import androidx.compose.material.icons.outlined.SpaceBar
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material.icons.outlined.TouchApp
import androidx.compose.material.icons.outlined.Update
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vknxworks.authctrl.AppContainer
import com.vknxworks.authctrl.R
import com.vknxworks.authctrl.container
import com.vknxworks.authctrl.data.settings.AppSettings
import com.vknxworks.authctrl.data.settings.ClipboardClear
import com.vknxworks.authctrl.data.settings.CopyBehavior
import com.vknxworks.authctrl.data.settings.RevealTime
import com.vknxworks.authctrl.data.settings.LockTimeout
import com.vknxworks.authctrl.data.settings.PasswordReminder
import com.vknxworks.authctrl.data.vault.VaultStore
import com.vknxworks.authctrl.ui.components.CtrlAlertDialog
import com.vknxworks.authctrl.ui.components.Group
import com.vknxworks.authctrl.ui.components.GroupChoice
import com.vknxworks.authctrl.ui.components.GroupRow
import com.vknxworks.authctrl.ui.components.GroupSwitch
import com.vknxworks.authctrl.ui.components.ScreenTopBar
import com.vknxworks.authctrl.ui.lock.AppLock
import com.vknxworks.authctrl.ui.lock.PasswordField
import com.vknxworks.authctrl.ui.lock.enrolBiometric
import com.vknxworks.authctrl.ui.theme.CtrlColors
import com.vknxworks.authctrl.ui.theme.PulseAccent
import kotlinx.coroutines.launch

/**
 * Settings, opened from the You page (tap the profile picture), in the Ctrl series order: appearance, the
 * codes, then privacy and security. AuthCtrl follows the phone's dark theme setting.
 */
@Composable
fun SettingsScreen() {
    val c = LocalContext.current.container
    val settings by c.settings.settings.collectAsStateWithLifecycle()
    fun set(transform: (AppSettings) -> AppSettings) {
        c.appScope.launch { c.settings.update(transform) }
    }
    Column(Modifier.fillMaxSize()) {
        ScreenTopBar(stringResource(R.string.settings))
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(top = 4.dp, bottom = 24.dp),
        ) {
            Group(stringResource(R.string.pulse_appearance)) {
                GroupSwitch(stringResource(R.string.pulse_wallpaper), stringResource(R.string.pulse_wallpaper_subtitle), PulseAccent.enabled, icon = Icons.Outlined.Palette) { PulseAccent.set(it) }
                GroupSwitch(stringResource(R.string.island_reduce_transparency), stringResource(R.string.island_reduce_transparency_subtitle), PulseAccent.reduceTransparency, icon = Icons.Outlined.Opacity) {
                    PulseAccent.changeReduceTransparency(it)
                }
            }
            Group(stringResource(R.string.group_codes)) {
                GroupChoice(stringResource(R.string.set_copy), CopyBehavior.entries.map { it to stringResource(it.label) }, settings.copyBehavior, icon = Icons.Outlined.ContentCopy) { v ->
                    set { it.copy(copyBehavior = v) }
                }
                GroupSwitch(stringResource(R.string.set_minimize), stringResource(R.string.set_minimize_subtitle), settings.minimizeOnCopy, icon = Icons.Outlined.Minimize) { on -> set { it.copy(minimizeOnCopy = on) } }
                GroupSwitch(stringResource(R.string.set_tap_reveal), stringResource(R.string.set_tap_reveal_subtitle), settings.tapToReveal, icon = Icons.Outlined.TouchApp) { on -> set { it.copy(tapToReveal = on) } }
                if (settings.tapToReveal) {
                    GroupChoice(stringResource(R.string.set_reveal_time), RevealTime.entries.map { it to stringResource(it.label) }, settings.revealTime, icon = Icons.Outlined.HourglassBottom) { v ->
                        set { it.copy(revealTime = v) }
                    }
                }
                GroupSwitch(stringResource(R.string.set_highlight), stringResource(R.string.set_highlight_subtitle), settings.highlightOnTap, icon = Icons.Outlined.Highlight) { on -> set { it.copy(highlightOnTap = on) } }
                GroupSwitch(stringResource(R.string.set_pause), stringResource(R.string.set_pause_subtitle), settings.pauseFocused, icon = Icons.Outlined.PauseCircle) { on -> set { it.copy(pauseFocused = on) } }
                GroupSwitch(stringResource(R.string.set_show_next), stringResource(R.string.set_show_next_subtitle), settings.showNextCode, icon = Icons.Outlined.Update) { on -> set { it.copy(showNextCode = on) } }
                GroupSwitch(stringResource(R.string.set_group_digits), stringResource(R.string.set_group_digits_subtitle), settings.groupDigits, icon = Icons.Outlined.SpaceBar) { on -> set { it.copy(groupDigits = on) } }
                GroupChoice(
                    stringResource(R.string.set_clipboard),
                    ClipboardClear.entries.map { it to stringResource(it.label) },
                    settings.clipboardClear,
                    icon = Icons.Outlined.ContentPaste,
                ) { v -> set { it.copy(clipboardClear = v) } }
                GroupSwitch(stringResource(R.string.set_show_icons), stringResource(R.string.set_show_icons_subtitle), settings.showIcons, icon = Icons.Outlined.Image) { on -> set { it.copy(showIcons = on) } }
                GroupSwitch(stringResource(R.string.set_haptics), stringResource(R.string.set_haptics_subtitle), settings.haptics, icon = Icons.Outlined.Vibration) { on -> set { it.copy(haptics = on) } }
                GroupSwitch(stringResource(R.string.set_search_on_open), stringResource(R.string.set_search_on_open_subtitle), settings.searchOnOpen, icon = Icons.Outlined.Search) { on -> set { it.copy(searchOnOpen = on) } }
            }
            Group(stringResource(R.string.group_reminders)) {
                GroupSwitch(stringResource(R.string.set_warn_time), stringResource(R.string.set_warn_time_subtitle), settings.warnTimeSync, icon = Icons.Outlined.Schedule) { on -> set { it.copy(warnTimeSync = on) } }
                GroupSwitch(stringResource(R.string.set_backup_reminder), stringResource(R.string.set_backup_reminder_subtitle), settings.backupReminder, icon = Icons.Outlined.Backup) { on -> set { it.copy(backupReminder = on) } }
            }
            SecurityGroup(settings, ::set)
        }
    }
}

/** Privacy and security: password, fingerprint, when to lock, reminders, and hiding AuthCtrl's screens. */
@Composable
private fun SecurityGroup(settings: AppSettings, set: ((AppSettings) -> AppSettings) -> Unit) {
    val context = LocalContext.current
    val c = context.container
    val bioAvailable = remember { AppLock.biometricAvailable(context) }
    var changing by remember { mutableStateOf(false) }
    Group(stringResource(R.string.group_privacy), footer = stringResource(R.string.security_footer)) {
        GroupRow(
            stringResource(R.string.set_change_password),
            stringResource(R.string.set_change_password_subtitle),
            icon = Icons.Outlined.Password,
            showChevron = true,
            onClick = { changing = true },
        )
        GroupSwitch(
            stringResource(R.string.lock_fingerprint),
            stringResource(if (bioAvailable || c.vault.biometricEnabled) R.string.lock_fingerprint_subtitle else R.string.lock_fingerprint_unavailable),
            checked = c.vault.biometricEnabled,
            icon = Icons.Outlined.Fingerprint,
        ) { on ->
            if (!on) c.appScope.launch { c.vault.disableBiometric() }
            else if (bioAvailable) enrolBiometric(context)
        }
        GroupChoice(stringResource(R.string.lock_again), LockTimeout.entries.map { it to stringResource(it.label) }, settings.lockTimeout, icon = Icons.Outlined.Timer) { t ->
            set { it.copy(lockTimeout = t) }
        }
        GroupSwitch(stringResource(R.string.set_lock_screen_off), stringResource(R.string.set_lock_screen_off_subtitle), settings.lockOnScreenOff, icon = Icons.Outlined.ScreenLockPortrait) { on ->
            set { it.copy(lockOnScreenOff = on) }
        }
        GroupChoice(stringResource(R.string.set_reminder), PasswordReminder.entries.map { it to stringResource(it.label) }, settings.passwordReminder, icon = Icons.Outlined.NotificationsActive) { r ->
            set { it.copy(passwordReminder = r) }
        }
        GroupSwitch(stringResource(R.string.hide_screenshots), stringResource(R.string.hide_screenshots_subtitle), settings.hideScreenshots, icon = Icons.Outlined.VisibilityOff) { on ->
            set { it.copy(hideScreenshots = on) }
        }
        GroupSwitch(stringResource(R.string.hide_recents), stringResource(R.string.hide_recents_subtitle), settings.hideRecents, icon = Icons.Outlined.Layers) { on ->
            set { it.copy(hideRecents = on) }
        }
    }
    if (changing) ChangePasswordDialog(onDismiss = { changing = false })
}

/** Current password, then the new one twice. The vault key stays the same; old backups keep their old password. */
@Composable
private fun ChangePasswordDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val c = context.container
    var showing by remember { mutableStateOf(true) }
    DisposableEffect(Unit) { onDispose { showing = false } }
    var current by remember { mutableStateOf("") }
    var next by remember { mutableStateOf("") }
    var repeat by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }

    fun go() {
        if (busy) return
        when {
            next.length < VaultStore.PASSWORD_MIN -> { error = context.getString(R.string.setup_too_short, VaultStore.PASSWORD_MIN); return }
            next != repeat -> { error = context.getString(R.string.setup_mismatch); return }
        }
        busy = true
        val old = current.toCharArray()
        val new = next.toCharArray()
        c.changePassword(old, new) { result ->
            busy = false
            val problem = when (result) {
                AppContainer.PasswordChange.Saved -> null
                AppContainer.PasswordChange.WrongPassword -> {
                    val wait = c.vault.lockoutRemaining()
                    if (wait > 0) context.getString(R.string.lock_too_many, ((wait + 999) / 1000).toInt()) else context.getString(R.string.lock_wrong_password)
                }
                AppContainer.PasswordChange.NotSaved -> context.getString(R.string.save_failed)
            }
            error = problem
            // The dialog may be gone by now, after turning the phone for example.
            if (problem == null || !showing) Toast.makeText(context.applicationContext, problem ?: context.getString(R.string.set_password_changed), Toast.LENGTH_LONG).show()
            if (problem == null && showing) onDismiss()
        }
    }

    CtrlAlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text(stringResource(R.string.set_change_password), style = MaterialTheme.typography.titleLarge) },
        scrolls = true,
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                PasswordField(current, { current = it; error = null }, stringResource(R.string.set_current_password), enabled = !busy, imeAction = ImeAction.Next)
                PasswordField(next, { next = it; error = null }, stringResource(R.string.setup_password), enabled = !busy, imeAction = ImeAction.Next)
                PasswordField(repeat, { repeat = it; error = null }, stringResource(R.string.setup_repeat), enabled = !busy, onDone = ::go)
                Text(stringResource(R.string.set_change_password_note), style = MaterialTheme.typography.bodySmall, color = CtrlColors.Muted)
                error?.let {
                    // With the phone on its side it stands below what is in sight: the question scrolls to it.
                    val spot = remember { BringIntoViewRequester() }
                    LaunchedEffect(it, LocalConfiguration.current.orientation) { spot.bringIntoView() }
                    Text(it, Modifier.bringIntoViewRequester(spot), color = CtrlColors.Error, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = ::go, enabled = !busy && current.isNotEmpty() && next.isNotEmpty()) {
                if (busy) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp) else Text(stringResource(R.string.save))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss, enabled = !busy) { Text(stringResource(R.string.cancel), color = CtrlColors.Text) } },
        guard = true,
    )
}
