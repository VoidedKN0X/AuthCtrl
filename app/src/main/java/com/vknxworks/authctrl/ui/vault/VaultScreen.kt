package com.vknxworks.authctrl.ui.vault

import android.net.Uri
import android.text.format.DateUtils
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Backup
import androidx.compose.material.icons.outlined.Collections
import androidx.compose.material.icons.outlined.Verified
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.automirrored.outlined.Label
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.QrCode2
import androidx.compose.material.icons.outlined.QrCodeScanner
import androidx.compose.material.icons.outlined.FileOpen
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vknxworks.authctrl.R
import com.vknxworks.authctrl.container
import com.vknxworks.authctrl.data.settings.BackupWhen
import com.vknxworks.authctrl.ui.add.QrScanDialog
import com.vknxworks.authctrl.ui.add.openFound
import com.vknxworks.authctrl.ui.add.rememberFileImport
import com.vknxworks.authctrl.ui.components.ConfirmDialog
import com.vknxworks.authctrl.ui.components.Group
import com.vknxworks.authctrl.ui.components.GroupChoice
import com.vknxworks.authctrl.ui.components.GroupRow
import com.vknxworks.authctrl.ui.components.GroupSwitch
import com.vknxworks.authctrl.ui.components.TabTitle
import com.vknxworks.authctrl.ui.components.bottomClearance
import com.vknxworks.authctrl.ui.lock.AppLock
import com.vknxworks.authctrl.ui.lock.ReauthDialog
import com.vknxworks.authctrl.ui.nav.GroupsRoute
import com.vknxworks.authctrl.ui.nav.IconPacksRoute
import com.vknxworks.authctrl.ui.nav.LocalNavigator
import com.vknxworks.authctrl.ui.nav.TransferRoute
import com.vknxworks.authctrl.ui.theme.CtrlColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** What can be written out: an encrypted Aegis file, a plain Aegis file, or a text file of otpauth links. */
private enum class ExportKind(val mime: String, val fileName: String) {
    ENCRYPTED("application/json", "authctrl-export.json"),
    PLAIN("application/json", "authctrl-export-plain.json"),
    LINKS("text/plain", "authctrl-export-links.txt"),
}

/** The Vault tab: backups, export, import and groups. */
@Composable
fun VaultScreen() {
    val context = LocalContext.current
    val c = context.container
    val nav = LocalNavigator.current
    val scope = rememberCoroutineScope()
    val settings by c.settings.settings.collectAsStateWithLifecycle()
    val content by c.vault.content.collectAsStateWithLifecycle()
    var exporting by remember { mutableStateOf<ExportKind?>(null) }
    var warnPlain by remember { mutableStateOf<ExportKind?>(null) }
    var reauthFor by remember { mutableStateOf<ExportKind?>(null) }
    var scanning by remember { mutableStateOf(false) }
    var backingUp by remember { mutableStateOf(false) }
    var checking by remember { mutableStateOf<ByteArray?>(null) }
    val importFile = rememberFileImport()

    fun toast(id: Int) = Toast.makeText(context, context.getString(id), Toast.LENGTH_LONG).show()

    val pickFolder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        val old = settings.backupFolder
        c.backups.takeFolder(uri)
        if (old.isNotBlank() && old != uri.toString()) c.backups.releaseFolder(old)
        scope.launch {
            c.settings.update { it.copy(backupFolder = uri.toString(), autoBackup = true, lastBackupFailed = false) }
            if (c.backups.backupNow()) toast(R.string.backup_done) else toast(R.string.backup_failed)
        }
    }

    val createFile = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("*/*")) { uri: Uri? ->
        val kind = exporting
        exporting = null
        if (uri == null || kind == null) return@rememberLauncherForActivityResult
        scope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    val text = when (kind) {
                        ExportKind.ENCRYPTED -> c.vault.exportEncrypted()
                        ExportKind.PLAIN -> c.vault.exportPlain()
                        ExportKind.LINKS -> c.vault.exportUris()
                    } ?: error("locked")
                    context.contentResolver.openOutputStream(uri, "wt")?.use { it.write(text.toByteArray(Charsets.UTF_8)) } ?: error("no stream")
                }.isSuccess
            }
            if (ok && kind != ExportKind.LINKS) c.settings.update { it.copy(unbackedChanges = false) }
            toast(if (ok) R.string.export_done else R.string.export_failed)
        }
    }

    // "Check a backup": read a backup or export file to see whether it opens (nothing is imported).
    val pickCheck = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val bytes = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openInputStream(uri)?.use { com.vknxworks.authctrl.core.IconPackFormat.readLimited(it, 16L * 1024 * 1024) }
                }.getOrNull()
            }
            if (bytes == null) toast(R.string.backup_check_unreadable) else checking = bytes
        }
    }

    fun startExport(kind: ExportKind) {
        exporting = kind
        AppLock.expectReturn()
        createFile.launch(kind.fileName)
    }

    Column(Modifier.fillMaxSize()) {
        TabTitle(stringResource(R.string.vault_title), modifier = Modifier.statusBarsPadding())
        val page = rememberScrollState()
        com.vknxworks.authctrl.ui.nav.ScrollToTopOnReselect(com.vknxworks.authctrl.ui.nav.VaultRoute, page)
        Column(Modifier.fillMaxSize().verticalScroll(page).bottomClearance()) {
            Text(
                pluralStringResource(R.plurals.vault_summary, content.entries.size, content.entries.size) + " · " + stringResource(R.string.vault_encrypted),
                style = MaterialTheme.typography.bodyMedium,
                color = CtrlColors.Muted,
                modifier = Modifier.padding(horizontal = 36.dp),
            )

            // ---- Backups
            val lastText = when {
                settings.lastBackupFailed -> stringResource(R.string.backup_last_failed)
                settings.lastBackupAt > 0 -> stringResource(R.string.backup_last, DateUtils.getRelativeTimeSpanString(settings.lastBackupAt, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS).toString())
                else -> stringResource(R.string.backup_never)
            }
            Group(stringResource(R.string.group_backups), footer = stringResource(R.string.backup_footer)) {
                GroupRow(
                    stringResource(R.string.backup_folder),
                    if (settings.backupFolder.isBlank()) stringResource(R.string.backup_folder_none) else c.backups.folderLabel(settings.backupFolder),
                    icon = Icons.Outlined.Folder,
                    showChevron = true,
                    onClick = {
                        AppLock.expectReturn()
                        pickFolder.launch(null)
                    },
                )
                if (settings.backupFolder.isNotBlank()) {
                    GroupSwitch(stringResource(R.string.backup_auto), stringResource(R.string.backup_auto_subtitle), settings.autoBackup, icon = Icons.Outlined.Backup) { on ->
                        scope.launch { c.settings.update { it.copy(autoBackup = on) } }
                    }
                    if (settings.autoBackup) {
                        GroupChoice(stringResource(R.string.backup_when), BackupWhen.entries.map { it to context.getString(it.label) }, settings.backupWhen, icon = Icons.Outlined.Schedule) { w ->
                            scope.launch { c.settings.update { it.copy(backupWhen = w) } }
                        }
                    }
                    GroupChoice(
                        stringResource(R.string.backup_keep),
                        listOf(3, 5, 10, 20, 50).map { it to context.resources.getQuantityString(R.plurals.backup_keep_n, it, it) },
                        settings.backupsKept,
                        icon = Icons.Outlined.History,
                    ) { n -> scope.launch { c.settings.update { it.copy(backupsKept = n) } } }
                    GroupRow(
                        stringResource(R.string.backup_now),
                        lastText,
                        icon = Icons.Outlined.Inventory2,
                        titleColor = if (settings.lastBackupFailed) CtrlColors.Error else CtrlColors.Text,
                        onClick = if (backingUp) null else ({
                            backingUp = true
                            scope.launch {
                                val ok = c.backups.backupNow()
                                backingUp = false
                                toast(if (ok) R.string.backup_done else R.string.backup_failed)
                            }
                        }),
                    )
                }
            }

            // ---- Export
            Group(stringResource(R.string.group_export), footer = stringResource(R.string.export_footer)) {
                GroupRow(stringResource(R.string.export_encrypted), stringResource(R.string.export_encrypted_subtitle), icon = Icons.Outlined.Lock, showChevron = true, onClick = {
                    startExport(ExportKind.ENCRYPTED)
                })
                GroupRow(stringResource(R.string.export_plain), stringResource(R.string.export_plain_subtitle), icon = Icons.Outlined.LockOpen, showChevron = true, onClick = {
                    warnPlain = ExportKind.PLAIN
                })
                GroupRow(stringResource(R.string.export_links), stringResource(R.string.export_links_subtitle), icon = Icons.Outlined.Link, showChevron = true, onClick = {
                    warnPlain = ExportKind.LINKS
                })
                GroupRow(stringResource(R.string.export_qr), stringResource(R.string.export_qr_subtitle), icon = Icons.Outlined.QrCode2, showChevron = true, onClick = {
                    nav.navigate(TransferRoute())
                })
                GroupRow(stringResource(R.string.google_export), stringResource(R.string.google_export_subtitle), icon = Icons.Outlined.QrCode2, showChevron = true, onClick = {
                    nav.navigate(TransferRoute(google = true))
                })
            }

            // ---- Import
            Group(stringResource(R.string.group_import), footer = stringResource(R.string.import_footer)) {
                GroupRow(stringResource(R.string.add_file), stringResource(R.string.import_file_subtitle), icon = Icons.Outlined.FileOpen, showChevron = true, onClick = { importFile() })
                GroupRow(stringResource(R.string.import_google), stringResource(R.string.import_google_subtitle), icon = Icons.Outlined.QrCodeScanner, showChevron = true, onClick = { scanning = true })
                GroupRow(stringResource(R.string.backup_check), stringResource(R.string.backup_check_subtitle), icon = Icons.Outlined.Verified, showChevron = true, onClick = {
                    AppLock.expectReturn()
                    pickCheck.launch(arrayOf("*/*"))
                })
            }

            // ---- Groups and icon packs
            Group(stringResource(R.string.edit_groups)) {
                GroupRow(
                    stringResource(R.string.groups_manage),
                    pluralStringResource(R.plurals.groups_count, content.groups.size, content.groups.size),
                    icon = Icons.AutoMirrored.Outlined.Label,
                    showChevron = true,
                    onClick = { nav.navigate(GroupsRoute) },
                )
                val packs by c.iconPacks.packs.collectAsStateWithLifecycle()
                GroupRow(
                    stringResource(R.string.iconpacks_title),
                    if (packs.isEmpty()) stringResource(R.string.iconpacks_none) else packs.joinToString(", ") { it.pack.name },
                    icon = Icons.Outlined.Collections,
                    showChevron = true,
                    onClick = { nav.navigate(IconPacksRoute) },
                )
            }
        }
    }

    warnPlain?.let { kind ->
        ConfirmDialog(
            title = stringResource(R.string.export_plain_warning_title),
            body = stringResource(R.string.export_plain_warning_body),
            confirm = stringResource(R.string.export_plain_warning_confirm),
            onDismiss = { warnPlain = null },
            onConfirm = {
                warnPlain = null
                reauthFor = kind
            },
        )
    }
    reauthFor?.let { kind ->
        ReauthDialog(stringResource(R.string.export_reauth_title), onDismiss = { reauthFor = null }) {
            reauthFor = null
            startExport(kind)
        }
    }
    checking?.let { bytes ->
        CheckBackupDialog(bytes, onDismiss = { checking = null })
    }
    if (scanning) {
        QrScanDialog(onResult = { text -> scanning = false; openFound(context, nav, text) }, onDismiss = { scanning = false })
    }
}
