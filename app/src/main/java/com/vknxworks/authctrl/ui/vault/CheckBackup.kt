package com.vknxworks.authctrl.ui.vault

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.vknxworks.authctrl.R
import com.vknxworks.authctrl.container
import com.vknxworks.authctrl.core.Arrange
import com.vknxworks.authctrl.core.ImportResult
import com.vknxworks.authctrl.core.ImportStep
import com.vknxworks.authctrl.core.Importers
import com.vknxworks.authctrl.core.WrongPassword
import com.vknxworks.authctrl.ui.add.formatName
import com.vknxworks.authctrl.ui.components.CtrlAlertDialog
import com.vknxworks.authctrl.ui.lock.PasswordField
import com.vknxworks.authctrl.ui.theme.CtrlColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Checks that a backup or export file opens (with its password when it's encrypted) and tells what's in it and
 * how much of it matches the vault. Nothing is imported or changed.
 */
@Composable
fun CheckBackupDialog(bytes: ByteArray, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val c = context.container
    val scope = rememberCoroutineScope()
    val step = remember(bytes) { runCatching { Importers.read(bytes) }.getOrNull() }
    var result by remember(bytes) { mutableStateOf((step as? ImportStep.Done)?.result) }
    var password by remember { mutableStateOf("") }
    var wrong by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(step == null) }

    fun open() {
        val s = step as? ImportStep.NeedsPassword ?: return
        if (busy || password.isEmpty()) return
        busy = true
        val chars = password.toCharArray()
        scope.launch {
            val r = withContext(Dispatchers.Default) { runCatching { s.decrypt(chars) } }
            chars.fill(' ')
            busy = false
            r.onSuccess { result = it }.onFailure { e -> if (e is WrongPassword) wrong = true else failed = true }
        }
    }

    CtrlAlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text(stringResource(R.string.backup_check), style = MaterialTheme.typography.titleLarge) },
        scrolls = true,
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                val r = result
                when {
                    failed -> Text(stringResource(R.string.backup_check_failed), color = CtrlColors.Error, style = MaterialTheme.typography.bodyMedium)
                    r != null -> CheckSummary(r, c.vault.content.value.entries)
                    else -> {
                        Text(stringResource(R.string.backup_check_password), style = MaterialTheme.typography.bodyMedium)
                        PasswordField(password, { password = it; wrong = false }, stringResource(R.string.import_password), enabled = !busy, onDone = ::open)
                        if (wrong) Text(stringResource(R.string.import_wrong_password), color = CtrlColors.Error, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        },
        confirmButton = {
            if (result == null && !failed) {
                TextButton(onClick = ::open, enabled = !busy && password.isNotEmpty()) {
                    if (busy) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp) else Text(stringResource(R.string.import_open))
                }
            } else {
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.done)) }
            }
        },
        dismissButton = if (result == null && !failed) {
            { TextButton(onClick = onDismiss, enabled = !busy) { Text(stringResource(R.string.cancel), color = CtrlColors.Text) } }
        } else {
            null
        },
    )
}

@Composable
private fun CheckSummary(r: ImportResult, vault: List<com.vknxworks.authctrl.core.Entry>) {
    val context = LocalContext.current
    val inVault = r.entries.count { Arrange.isDuplicate(vault, it) }
    val notInBackup = vault.count { !Arrange.isDuplicate(r.entries, it) }
    Text(stringResource(R.string.backup_check_ok, formatName(context, r.format)), color = CtrlColors.AccentText, style = MaterialTheme.typography.bodyLarge)
    Text(
        context.resources.getQuantityString(R.plurals.backup_check_accounts, r.entries.size, r.entries.size) + "\n" +
            context.resources.getQuantityString(R.plurals.backup_check_groups, r.groups.size, r.groups.size) + "\n" +
            context.getString(R.string.backup_check_match, inVault, r.entries.size) +
            (if (notInBackup > 0) "\n" + context.resources.getQuantityString(R.plurals.backup_check_missing, notInBackup, notInBackup) else "") +
            (if (r.errors.isNotEmpty()) "\n" + context.resources.getQuantityString(R.plurals.import_errors, r.errors.size, r.errors.size) else ""),
        style = MaterialTheme.typography.bodyMedium,
    )
}
