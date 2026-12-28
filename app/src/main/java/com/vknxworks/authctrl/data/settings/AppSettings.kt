package com.vknxworks.authctrl.data.settings

import kotlinx.coroutines.flow.first
import androidx.datastore.preferences.preferencesDataStoreFile
import androidx.datastore.core.CorruptionException
import android.content.Context
import androidx.annotation.StringRes
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.vknxworks.authctrl.R
import com.vknxworks.authctrl.core.ListOrder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import java.io.IOException

val Context.appDataStore: DataStore<Preferences> by preferencesDataStore(name = "authctrl")

/** How long AuthCtrl can be in the background before it locks (-1: only after a restart). */
enum class LockTimeout(@StringRes val label: Int, val millis: Long) {
    IMMEDIATELY(R.string.lock_again_immediately, 0L),
    MINUTE_1(R.string.lock_again_1m, 60_000L),
    MINUTES_5(R.string.lock_again_5m, 5 * 60_000L),
    MINUTES_15(R.string.lock_again_15m, 15 * 60_000L),
    HOUR_1(R.string.lock_again_1h, 60 * 60_000L),
    RESTART(R.string.lock_again_restart, -1L),
}

/** How often the lock screen asks for the password instead of the fingerprint, so you don't forget it. */
enum class PasswordReminder(@StringRes val label: Int, val days: Int) {
    OFF(R.string.reminder_off, 0),
    WEEKLY(R.string.reminder_weekly, 7),
    TWO_WEEKS(R.string.reminder_two_weeks, 14),
    MONTHLY(R.string.reminder_monthly, 30),
}

/** How long a copied code stays on the clipboard. */
enum class ClipboardClear(@StringRes val label: Int, val millis: Long) {
    NEVER(R.string.clipboard_never, 0L),
    SECONDS_15(R.string.clipboard_15s, 15_000L),
    SECONDS_30(R.string.clipboard_30s, 30_000L),
    MINUTE_1(R.string.clipboard_1m, 60_000L),
    MINUTES_2(R.string.clipboard_2m, 120_000L),
}

/** The order of the code list. Favourites are always on top. */
enum class SortOrder(@StringRes val label: Int, val order: ListOrder) {
    CUSTOM(R.string.sort_custom, ListOrder.CUSTOM),
    ISSUER_AZ(R.string.sort_issuer_az, ListOrder.ISSUER_AZ),
    ISSUER_ZA(R.string.sort_issuer_za, ListOrder.ISSUER_ZA),
    ACCOUNT_AZ(R.string.sort_account_az, ListOrder.ACCOUNT_AZ),
    ACCOUNT_ZA(R.string.sort_account_za, ListOrder.ACCOUNT_ZA),
    USAGE(R.string.sort_usage, ListOrder.USAGE),
    LAST_USED(R.string.sort_last_used, ListOrder.LAST_USED),
}

/** What tapping an account does (Aegis's "Copy" setting). */
enum class CopyBehavior(@StringRes val label: Int) {
    TAP(R.string.copy_tap),
    DOUBLE_TAP(R.string.copy_double_tap),
    NEVER(R.string.copy_never),
}

/** How long a tapped code stays visible with Tap to reveal. */
enum class RevealTime(@StringRes val label: Int, val millis: Long) {
    SECONDS_10(R.string.reveal_10s, 10_000L),
    SECONDS_30(R.string.reveal_30s, 30_000L),
    MINUTE_1(R.string.reveal_1m, 60_000L),
    MINUTES_2(R.string.reveal_2m, 120_000L),
}

/** When automatic backups are made. */
enum class BackupWhen(@StringRes val label: Int) {
    EVERY_CHANGE(R.string.backup_when_change),
    DAILY(R.string.backup_when_daily),
}

data class AppSettings(
    val lockTimeout: LockTimeout = LockTimeout.IMMEDIATELY,
    /** Lock as soon as the screen turns off. */
    val lockOnScreenOff: Boolean = true,
    val passwordReminder: PasswordReminder = PasswordReminder.TWO_WEEKS,
    /** "Hide in screenshots": FLAG_SECURE. On by default in AuthCtrl (owner's choice for an authenticator; the other Ctrl apps default to off). */
    val hideScreenshots: Boolean = true,
    /** "Hide in recent apps": a blank Recents card. Off by default, as in every Ctrl app. */
    val hideRecents: Boolean = false,
    /** Codes show as dots until tapped. */
    val tapToReveal: Boolean = false,
    /** The next code under the current one, for when the current one is about to run out. */
    val showNextCode: Boolean = false,
    /** "123 456" instead of "123456". */
    val groupDigits: Boolean = true,
    val clipboardClear: ClipboardClear = ClipboardClear.SECONDS_30,
    val sortOrder: SortOrder = SortOrder.CUSTOM,
    /** Backups: a folder picked with the system file picker (a tree URI), or blank for none. */
    val backupFolder: String = "",
    val autoBackup: Boolean = false,
    val backupWhen: BackupWhen = BackupWhen.EVERY_CHANGE,
    /** How many backups are kept in the folder; older ones are deleted. */
    val backupsKept: Int = 10,
    /** Wall-clock time of the last good backup (0 = never). */
    val lastBackupAt: Long = 0L,
    /** True when the last automatic backup failed (shown until the next one works). */
    val lastBackupFailed: Boolean = false,
    /** Copy on a single tap (default), on a double tap, or never by tapping (only from the menu). */
    val copyBehavior: CopyBehavior = CopyBehavior.TAP,
    /** Leave AuthCtrl (go to the previous app) right after copying a code. */
    val minimizeOnCopy: Boolean = false,
    val revealTime: RevealTime = RevealTime.SECONDS_30,
    /** A tapped account stays highlighted and the others are dimmed, until it's tapped again. */
    val highlightOnTap: Boolean = false,
    /** A tapped account's code stays as it was when tapped (paused) until it's tapped again. */
    val pauseFocused: Boolean = false,
    /** A short buzz when a code is copied or an account is touched and held. */
    val haptics: Boolean = true,
    /** Account pictures (icons); off shows only letter tiles. */
    val showIcons: Boolean = true,
    /** Warn on the Codes tab when the phone's automatic date and time is off (codes depend on the clock). */
    val warnTimeSync: Boolean = true,
    /** Remind on the Codes tab when changes aren't in any backup or export yet (only while automatic backups are off). */
    val backupReminder: Boolean = true,
    /** Changes were made since the last backup or export. */
    val unbackedChanges: Boolean = false,
    /** Open the search field when AuthCtrl opens. */
    val searchOnOpen: Boolean = false,
    /** Suggest a picture from the installed icon packs when adding or importing accounts. */
    val suggestIcons: Boolean = true,
)

class SettingsRepository(private val context: Context, scope: CoroutineScope) {
    private object K {
        val lockTimeout = stringPreferencesKey("lock_timeout")
        val lockOnScreenOff = booleanPreferencesKey("lock_screen_off")
        val reminder = stringPreferencesKey("password_reminder")
        val hideScreenshots = booleanPreferencesKey("hide_screenshots")
        val hideRecents = booleanPreferencesKey("hide_recents")
        val tapToReveal = booleanPreferencesKey("tap_to_reveal")
        val showNext = booleanPreferencesKey("show_next")
        val groupDigits = booleanPreferencesKey("group_digits")
        val clipboard = stringPreferencesKey("clipboard_clear")
        val sort = stringPreferencesKey("sort_order")
        val backupFolder = stringPreferencesKey("backup_folder")
        val autoBackup = booleanPreferencesKey("auto_backup")
        val backupWhen = stringPreferencesKey("backup_when")
        val backupsKept = intPreferencesKey("backups_kept")
        val lastBackupAt = longPreferencesKey("last_backup_at")
        val lastBackupFailed = booleanPreferencesKey("last_backup_failed")
        val copyBehavior = stringPreferencesKey("copy_behavior")
        val minimizeOnCopy = booleanPreferencesKey("minimize_on_copy")
        val revealTime = stringPreferencesKey("reveal_time")
        val highlight = booleanPreferencesKey("highlight_on_tap")
        val pause = booleanPreferencesKey("pause_focused")
        val haptics = booleanPreferencesKey("haptics")
        val showIcons = booleanPreferencesKey("show_icons")
        val warnTimeSync = booleanPreferencesKey("warn_time_sync")
        val backupReminder = booleanPreferencesKey("backup_reminder")
        val unbacked = booleanPreferencesKey("unbacked_changes")
        val searchOnOpen = booleanPreferencesKey("search_on_open")
        val suggestIcons = booleanPreferencesKey("suggest_icons")
    }

    /** The saved settings; if the settings file can't be read, the defaults instead of a crash. */
    private val prefs: Flow<Preferences> = context.appDataStore.data.catch { e ->
        if (e is IOException) emit(emptyPreferences()) else throw e
    }

    private val current = MutableStateFlow(AppSettings())
    private val read = MutableStateFlow(false)

    /** The settings; the defaults until the saved ones have been read (see [loaded]). */
    val settings: StateFlow<AppSettings> = current

    /** True once the saved settings have been read. Always set after [settings] got its first saved value. */
    val loaded: StateFlow<Boolean> = read

    init {
        scope.launch {
            prefs.map { it.toSettings() }.collect { s ->
                current.value = s
                read.value = true
            }
        }
    }

    private fun Preferences.toSettings(): AppSettings {
        val d = AppSettings()
        return AppSettings(
            lockTimeout = enumOr(this[K.lockTimeout], d.lockTimeout),
            lockOnScreenOff = this[K.lockOnScreenOff] ?: d.lockOnScreenOff,
            passwordReminder = enumOr(this[K.reminder], d.passwordReminder),
            hideScreenshots = this[K.hideScreenshots] ?: d.hideScreenshots,
            hideRecents = this[K.hideRecents] ?: d.hideRecents,
            tapToReveal = this[K.tapToReveal] ?: d.tapToReveal,
            showNextCode = this[K.showNext] ?: d.showNextCode,
            groupDigits = this[K.groupDigits] ?: d.groupDigits,
            clipboardClear = enumOr(this[K.clipboard], d.clipboardClear),
            sortOrder = enumOr(this[K.sort], d.sortOrder),
            backupFolder = this[K.backupFolder] ?: d.backupFolder,
            autoBackup = this[K.autoBackup] ?: d.autoBackup,
            backupWhen = enumOr(this[K.backupWhen], d.backupWhen),
            backupsKept = (this[K.backupsKept] ?: d.backupsKept).coerceIn(1, 100),
            lastBackupAt = this[K.lastBackupAt] ?: d.lastBackupAt,
            lastBackupFailed = this[K.lastBackupFailed] ?: d.lastBackupFailed,
            copyBehavior = enumOr(this[K.copyBehavior], d.copyBehavior),
            minimizeOnCopy = this[K.minimizeOnCopy] ?: d.minimizeOnCopy,
            revealTime = enumOr(this[K.revealTime], d.revealTime),
            highlightOnTap = this[K.highlight] ?: d.highlightOnTap,
            pauseFocused = this[K.pause] ?: d.pauseFocused,
            haptics = this[K.haptics] ?: d.haptics,
            showIcons = this[K.showIcons] ?: d.showIcons,
            warnTimeSync = this[K.warnTimeSync] ?: d.warnTimeSync,
            backupReminder = this[K.backupReminder] ?: d.backupReminder,
            unbackedChanges = this[K.unbacked] ?: d.unbackedChanges,
            searchOnOpen = this[K.searchOnOpen] ?: d.searchOnOpen,
            suggestIcons = this[K.suggestIcons] ?: d.suggestIcons,
        )
    }

    /** Saves a change. If the phone's storage fails, the change is dropped instead of closing the app. */
    suspend fun update(transform: (AppSettings) -> AppSettings) {
        try {
            context.appDataStore.edit { p ->
                val s = transform(p.toSettings())
                p[K.lockTimeout] = s.lockTimeout.name
                p[K.lockOnScreenOff] = s.lockOnScreenOff
                p[K.reminder] = s.passwordReminder.name
                p[K.hideScreenshots] = s.hideScreenshots
                p[K.hideRecents] = s.hideRecents
                p[K.tapToReveal] = s.tapToReveal
                p[K.showNext] = s.showNextCode
                p[K.groupDigits] = s.groupDigits
                p[K.clipboard] = s.clipboardClear.name
                p[K.sort] = s.sortOrder.name
                p[K.backupFolder] = s.backupFolder
                p[K.autoBackup] = s.autoBackup
                p[K.backupWhen] = s.backupWhen.name
                p[K.backupsKept] = s.backupsKept
                p[K.lastBackupAt] = s.lastBackupAt
                p[K.lastBackupFailed] = s.lastBackupFailed
                p[K.copyBehavior] = s.copyBehavior.name
                p[K.minimizeOnCopy] = s.minimizeOnCopy
                p[K.revealTime] = s.revealTime.name
                p[K.highlight] = s.highlightOnTap
                p[K.pause] = s.pauseFocused
                p[K.haptics] = s.haptics
                p[K.showIcons] = s.showIcons
                p[K.warnTimeSync] = s.warnTimeSync
                p[K.backupReminder] = s.backupReminder
                p[K.unbacked] = s.unbackedChanges
                p[K.searchOnOpen] = s.searchOnOpen
                p[K.suggestIcons] = s.suggestIcons
            }
        } catch (e: IOException) {
            // Nothing to do: the settings stay as they were.
        }
    }

    /** Back to the defaults ("Forgot password?"). False when that couldn't be saved. */
    suspend fun reset(): Boolean = try {
        try {
            context.appDataStore.edit { it.clear() }
        } catch (e: CorruptionException) {
            // A damaged settings file can't be changed, and everything in it goes anyway.
            context.preferencesDataStoreFile("authctrl").delete()
            context.appDataStore.edit { it.clear() }
        }
        val now = context.appDataStore.data.first().toSettings()
        !now.autoBackup && now.backupFolder.isBlank()
    } catch (e: IOException) {
        false
    }
}

private inline fun <reified E : Enum<E>> enumOr(name: String?, default: E): E =
    name?.let { n -> enumValues<E>().firstOrNull { it.name == n } } ?: default
