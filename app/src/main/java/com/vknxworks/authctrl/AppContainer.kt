package com.vknxworks.authctrl

import android.content.Context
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
        backups.onUnlocked()
    }

    /**
     * "Forgot password?": the password can't be recovered, so the only way on is a new, empty vault. Deletes the
     * vault, its keys and every setting. Backups in the backup folder are not touched.
     */
    suspend fun forgetEverything() {
        // To the end, also when the lock page that started this closes: it does once the vault is gone.
        withContext(NonCancellable) {
            val folder = settings.settings.value.backupFolder
            vault.wipe()
            withContext(Dispatchers.IO) { backups.releaseFolder(folder) }
            settings.reset()
            usage.clear()
            pendingImport = null
            draft = null
        }
    }
}

val Context.container: AppContainer
    get() = (applicationContext as AuthCtrlApp).container
