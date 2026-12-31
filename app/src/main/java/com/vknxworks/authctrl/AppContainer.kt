package com.vknxworks.authctrl

import android.content.Context
import android.widget.Toast
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.vknxworks.authctrl.core.Entry
import com.vknxworks.authctrl.core.ImportResult
import com.vknxworks.authctrl.data.CodeClipboard
import com.vknxworks.authctrl.data.UsageStore
import com.vknxworks.authctrl.data.icons.IconPackStore
import com.vknxworks.authctrl.data.settings.SettingsRepository
import com.vknxworks.authctrl.data.vault.Backups
import com.vknxworks.authctrl.data.vault.VaultStore
import com.vknxworks.authctrl.ui.lock.AppLock
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Manual dependency container; one per process. */
class AppContainer(val context: Context) {
    /**
     * Background work that outlives a screen (saving, backups). A failure there (for example a full disk) must
     * never close the app, so it's dropped here instead of crashing.
     */
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default + CoroutineExceptionHandler { _, _ -> })

    val settings = SettingsRepository(context, appScope)

    /** The encrypted vault with every entry. */
    val vault = VaultStore(context)

    val backups = Backups(context, appScope, vault, settings)

    val clipboard = CodeClipboard(context)

    /** How often and when each account's code was copied (for the usage orders). */
    val usage = UsageStore(context)

    /** Installed icon packs (Aegis's icon pack format). */
    val iconPacks = IconPackStore(context)

    /** An otpauth:// link another app opened AuthCtrl with, waiting until the vault is unlocked. */
    val incomingLink = MutableStateFlow<String?>(null)

    /** Entries found by a scan, a link or an import file, waiting on the preview screen. Cleared when locking. */
    var pendingImport by mutableStateOf<ImportResult?>(null)

    /** One scanned entry being checked on the edit screen before it's saved. Cleared when locking. */
    var draft by mutableStateOf<Entry?>(null)

    /** What became of a new password when AuthCtrl locked meanwhile, for the lock page: until the vault is open again. */
    var passwordNote by mutableStateOf<Int?>(null)
        private set

    enum class PasswordChange { Saved, WrongPassword, NotSaved }

    /**
     * Checks [old] and saves [new], and wipes both. It goes on when the page that asked for it closes: then someone still
     * has to know which password counts. [onResult] is called on the main thread, unless AuthCtrl locked meanwhile.
     */
    fun changePassword(old: CharArray, new: CharArray, onResult: (PasswordChange) -> Unit) {
        val locks = AppLock.lockCount
        appScope.launch(Dispatchers.Main) {
            val result = try {
                withContext(Dispatchers.Default) {
                    when {
                        !vault.checkPassword(old) -> PasswordChange.WrongPassword
                        runCatching { vault.changePassword(new) }.getOrDefault(false) -> PasswordChange.Saved
                        else -> PasswordChange.NotSaved
                    }
                }
            } finally {
                old.fill(' ')
                new.fill(' ')
            }
            if (result == PasswordChange.Saved) backups.onVaultSaved()
            if (AppLock.lockCount == locks) return@launch onResult(result)
            val note = if (result == PasswordChange.Saved) R.string.set_password_saved_locked else R.string.set_password_kept_locked
            if (AppLock.unlocked) Toast.makeText(context, context.getString(note), Toast.LENGTH_LONG).show() else passwordNote = note
        }
    }

    init {
        vault.onSaved = { backups.onVaultSaved() }
        AppLock.onLocked = { onLocked() }
        appScope.launch { iconPacks.load() }
    }

    private fun onLocked() {
        vault.close()
        pendingImport = null
        draft = null
        com.vknxworks.authctrl.ui.icons.IconImages.clear()
    }

    fun onUnlocked() {
        AppLock.markUnlocked()
        passwordNote = null
        backups.onUnlocked()
    }

    /**
     * "Forgot password?": the password can't be recovered, so the only way on is a new, empty vault. Deletes the
     * vault, its keys and every setting. Backups in the backup folder are not touched. False when the settings
     * couldn't be reset: then the vault is still there.
     */
    suspend fun forgetEverything(): Boolean {
        return startOver(
            stopBackups = { backups.stop() },
            resetSettings = { settings.reset() },
            wipeVault = { vault.wipe() },
            theRest = {
                withContext(Dispatchers.IO) { backups.releaseAll() }
                usage.clear()
                pendingImport = null
                draft = null
            },
        )
    }
}

/**
 * The settings go before the vault. If AuthCtrl ends in between, the vault still opens and automatic backup is off.
 * The other way round, a new vault would back up into the old vault's folder and delete its oldest backups.
 * To the end, also when the lock page that started this closes: it does once the vault is gone.
 */
internal suspend fun startOver(
    stopBackups: suspend () -> Unit,
    resetSettings: suspend () -> Boolean,
    wipeVault: suspend () -> Unit,
    theRest: suspend () -> Unit,
): Boolean = withContext(NonCancellable) {
    stopBackups()
    if (!resetSettings()) return@withContext false
    wipeVault()
    theRest()
    true
}

val Context.container: AppContainer
    get() = (applicationContext as AuthCtrlApp).container
