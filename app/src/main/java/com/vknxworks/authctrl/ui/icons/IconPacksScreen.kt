package com.vknxworks.authctrl.ui.icons

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AddPhotoAlternate
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Collections
import androidx.compose.material.icons.outlined.Delete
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
import com.vknxworks.authctrl.data.icons.IconPackStore
import com.vknxworks.authctrl.ui.components.ConfirmDialog
import com.vknxworks.authctrl.ui.components.CtrlSquareButton
import com.vknxworks.authctrl.ui.components.Group
import com.vknxworks.authctrl.ui.components.GroupRow
import com.vknxworks.authctrl.ui.components.GroupSwitch
import com.vknxworks.authctrl.ui.components.ScreenTopBar
import com.vknxworks.authctrl.ui.lock.AppLock
import com.vknxworks.authctrl.ui.theme.CtrlColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Icon packs: add one from a ZIP file (Aegis's icon pack format, for example the aegis-icons pack), see and
 * remove the installed ones, and give every account without a picture the best match.
 */
@Composable
fun IconPacksScreen() {
    val context = LocalContext.current
    val c = context.container
    val scope = rememberCoroutineScope()
    val packs by c.iconPacks.packs.collectAsStateWithLifecycle()
    val settings by c.settings.settings.collectAsStateWithLifecycle()
    var busy by remember { mutableStateOf(false) }
    var removing by remember { mutableStateOf<IconPackStore.Installed?>(null) }
    var assigning by remember { mutableStateOf(false) }

    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        busy = true
        scope.launch {
            val r = runCatching { c.iconPacks.install(uri) }
            busy = false
            r.onSuccess { p ->
                Toast.makeText(context, context.resources.getQuantityString(R.plurals.iconpack_added, p.icons.size, p.name, p.icons.size), Toast.LENGTH_LONG).show()
            }.onFailure { e ->
                Toast.makeText(context, context.getString(R.string.iconpack_failed, e.message ?: ""), Toast.LENGTH_LONG).show()
            }
        }
    }

    Column(Modifier.fillMaxSize()) {
        ScreenTopBar(stringResource(R.string.iconpacks_title))
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(top = 4.dp, bottom = 24.dp)) {
            Group(stringResource(R.string.iconpacks_installed), footer = stringResource(R.string.iconpacks_footer)) {
                if (packs.isEmpty()) {
                    GroupRow(stringResource(R.string.iconpacks_none), stringResource(R.string.iconpacks_none_subtitle), icon = Icons.Outlined.Collections)
                }
                packs.forEach { p ->
                    GroupRow(
                        p.pack.name.ifBlank { "?" },
                        pluralStringResource(R.plurals.iconpack_summary, p.pack.icons.size, p.pack.icons.size, p.pack.version),
                        icon = Icons.Outlined.Collections,
                        trailing = { CtrlSquareButton(Icons.Outlined.Delete, stringResource(R.string.iconpack_remove), onClick = { removing = p }, size = 40.dp, tint = CtrlColors.Error) },
                    )
                }
                GroupRow(
                    stringResource(R.string.iconpack_add),
                    stringResource(if (busy) R.string.iconpack_adding else R.string.iconpack_add_subtitle),
                    icon = Icons.Outlined.AddPhotoAlternate,
                    showChevron = true,
                    onClick = if (busy) null else ({
                        AppLock.expectReturn()
                        pick.launch(arrayOf("application/zip", "application/x-zip-compressed", "application/octet-stream"))
                    }),
                )
            }
            Group(stringResource(R.string.iconpacks_use)) {
                GroupSwitch(stringResource(R.string.set_suggest_icons), stringResource(R.string.set_suggest_icons_subtitle), settings.suggestIcons, icon = Icons.Outlined.AutoAwesome) { on ->
                    scope.launch { c.settings.update { it.copy(suggestIcons = on) } }
                }
                if (packs.isNotEmpty()) {
                    GroupRow(stringResource(R.string.iconpack_assign), stringResource(R.string.iconpack_assign_subtitle), icon = Icons.Outlined.AutoAwesome, onClick = if (assigning) null else ({
                        assigning = true
                        scope.launch {
                            var count = 0
                            val ok = runCatching {
                                // Pictures are looked up first (file reads), then saved in one change.
                                val snapshot = c.vault.content.value.entries.filter { it.icon == null }
                                val found = withContext(Dispatchers.IO) {
                                    snapshot.mapNotNull { e -> c.iconPacks.firstSuggestion(e.issuer.ifBlank { e.name })?.let { e.uuid to it } }.toMap()
                                }
                                count = found.size
                                if (found.isNotEmpty()) {
                                    c.vault.update { v -> v.copy(entries = v.entries.map { e -> if (e.icon == null) found[e.uuid]?.let { e.copy(icon = it) } ?: e else e }) }
                                }
                            }.isSuccess
                            assigning = false
                            Toast.makeText(
                                context,
                                if (ok) context.resources.getQuantityString(R.plurals.iconpack_assigned, count, count) else context.getString(R.string.save_failed),
                                Toast.LENGTH_LONG,
                            ).show()
                        }
                    }))
                }
            }
        }
    }

    removing?.let { p ->
        ConfirmDialog(
            title = stringResource(R.string.iconpack_remove_title, p.pack.name),
            body = stringResource(R.string.iconpack_remove_body),
            confirm = stringResource(R.string.iconpack_remove),
            onDismiss = { removing = null },
            onConfirm = {
                removing = null
                scope.launch { c.iconPacks.remove(p.pack.uuid) }
            },
        )
    }
}
