package com.vknxworks.authctrl.data.vault

import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.cancelAndJoin
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import com.vknxworks.authctrl.data.settings.BackupWhen
import com.vknxworks.authctrl.data.settings.SettingsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Encrypted backups into a folder you pick (Android's own folder picker; AuthCtrl only gets that folder).
 *
 * Each backup is a complete encrypted Aegis vault file, protected by your vault password (the fingerprint slot
 * is left out: it only works on this phone). Names are `authctrl-backup-YYYYMMDD-HHMMSS.json`; after each
 * backup only the newest [com.vknxworks.authctrl.data.settings.AppSettings.backupsKept] of them are kept.
 * Files in the folder with other names are never touched.
 */
class Backups(
    private val context: Context,
    private val scope: CoroutineScope,
    private val vault: VaultStore,
    private val settings: SettingsRepository,
) {
    private val lock = Mutex()
    private var pending: Job? = null

    /** After a change: a backup a few seconds later (changes in a row make one backup), if that's the setting. */
    fun onVaultSaved() {
        val s = settings.settings.value
        if (!s.unbackedChanges) scope.launch { settings.update { it.copy(unbackedChanges = true) } }
        if (!s.autoBackup || s.backupFolder.isBlank()) return
        if (s.backupWhen == BackupWhen.DAILY && !dailyDue()) return
        pending?.cancel()
        pending = scope.launch {
            delay(3_000)
            runAuto()
        }
    }

    /** After unlocking: the daily backup, if one is due. */
    fun onUnlocked() {
        val s = settings.settings.value
        if (!s.autoBackup || s.backupFolder.isBlank() || !dailyDue()) return
        scope.launch { runAuto() }
    }

    private fun dailyDue(): Boolean {
        val last = settings.settings.value.lastBackupAt
        val now = System.currentTimeMillis()
        return last <= 0L || now < last || now - last > DAY_MS
    }

    private suspend fun runAuto() {
        val ok = backupNow()
        settings.update { it.copy(lastBackupFailed = !ok) }
    }

    /** "Forgot password?": a waiting backup is dropped, and a running one gets a moment to finish. */
    suspend fun stop() {
        withTimeoutOrNull(10_000) {
            pending?.cancelAndJoin()
            lock.withLock { }
        }
    }

    /** Writes one backup now. False when there's no folder, it can't be written, or the vault is locked. */
    suspend fun backupNow(): Boolean = lock.withLock {
        val s = settings.settings.value
        if (s.backupFolder.isBlank()) return@withLock false
        val text = vault.exportEncrypted() ?: return@withLock false
        val ok = withContext(Dispatchers.IO) {
            runCatching {
                val tree = Uri.parse(s.backupFolder)
                val dir = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
                val name = PREFIX + SimpleDateFormat("yyyyMMdd-HHmmss", Locale.ROOT).format(Date()) + SUFFIX
                val doc = DocumentsContract.createDocument(context.contentResolver, dir, MIME, name) ?: error("No file")
                context.contentResolver.openOutputStream(doc, "wt")?.use { it.write(text.toByteArray(Charsets.UTF_8)) } ?: error("No stream")
                // Read the backup back: it must be exactly what was written and open with the vault's key. A backup
                // that doesn't is deleted again and counts as failed (the older ones are then kept).
                val written = context.contentResolver.openInputStream(doc)?.use { String(it.readBytes(), Charsets.UTF_8) }
                if (written != text || !vault.verifyBackup(written)) {
                    runCatching { DocumentsContract.deleteDocument(context.contentResolver, doc) }
                    error("Backup didn't verify")
                }
                // Not when the folder was given up meanwhile ("Forgot password?").
                if (settings.settings.value.backupFolder == s.backupFolder) prune(tree, s.backupsKept)
                true
            }.getOrDefault(false)
        }
        if (ok) settings.update { it.copy(lastBackupAt = System.currentTimeMillis(), lastBackupFailed = false, unbackedChanges = false) }
        ok
    }

    /** Deletes the oldest backups so only [keep] are left. Only files named like AuthCtrl's backups. */
    private fun prune(tree: Uri, keep: Int) {
        val children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
        val found = ArrayList<Pair<String, String>>()
        context.contentResolver.query(
            children,
            arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME),
            null, null, null,
        )?.use { c ->
            while (c.moveToNext()) {
                val id = c.getString(0) ?: continue
                val name = c.getString(1) ?: continue
                if (BACKUP_NAME.matches(name)) found += id to name
            }
        }
        found.sortedByDescending { it.second }.drop(keep.coerceAtLeast(1)).forEach { (id, _) ->
            runCatching { DocumentsContract.deleteDocument(context.contentResolver, DocumentsContract.buildDocumentUriUsingTree(tree, id)) }
        }
    }

    /** Keeps access to the picked folder across restarts. */
    fun takeFolder(uri: Uri) {
        runCatching {
            context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
        }
    }

    /** Gives the folder back (when another one is picked, or backups are turned off for good). */
    fun releaseFolder(uriText: String) {
        if (uriText.isBlank()) return
        runCatching {
            context.contentResolver.releasePersistableUriPermission(Uri.parse(uriText), Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
        }
    }

    /** "Forgot password?": gives back every folder Android still keeps for AuthCtrl, also one the settings no longer know. */
    fun releaseAll() {
        val held = runCatching { context.contentResolver.persistedUriPermissions }.getOrDefault(emptyList())
        held.forEach { releaseFolder(it.uri.toString()) }
    }

    /** A short name for the folder, for the settings row. */
    fun folderLabel(uriText: String): String = runCatching {
        val id = DocumentsContract.getTreeDocumentId(Uri.parse(uriText))
        id.substringAfter(':').ifBlank { id }.ifBlank { "/" }
    }.getOrDefault("")

    companion object {
        private const val PREFIX = "authctrl-backup-"
        private const val SUFFIX = ".json"
        private const val MIME = "application/json"
        private const val DAY_MS = 24L * 60 * 60 * 1000
        private val BACKUP_NAME = Regex("^authctrl-backup-\\d{8}-\\d{6}( \\(\\d+\\))?\\.json$")
    }
}
