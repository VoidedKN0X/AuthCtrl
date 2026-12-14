package com.vknxworks.authctrl.ui.vault

import android.widget.Toast
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Label
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.Icon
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
import com.vknxworks.authctrl.core.Group
import com.vknxworks.authctrl.core.VaultContent
import com.vknxworks.authctrl.core.newUuid
import com.vknxworks.authctrl.ui.components.ConfirmDialog
import com.vknxworks.authctrl.ui.components.CtrlSquareButton
import com.vknxworks.authctrl.ui.components.Group as GroupCard
import com.vknxworks.authctrl.ui.components.GroupRow
import com.vknxworks.authctrl.ui.components.MessageView
import com.vknxworks.authctrl.ui.components.NameDialog
import com.vknxworks.authctrl.ui.components.ScreenTopBar
import com.vknxworks.authctrl.ui.theme.CtrlColors
import kotlinx.coroutines.launch

/** Making, renaming and deleting groups. Deleting a group keeps its entries. */
@Composable
fun GroupsScreen() {
    val context = LocalContext.current
    val c = context.container
    val scope = rememberCoroutineScope()
    val content by c.vault.content.collectAsStateWithLifecycle()
    var adding by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf<Group?>(null) }
    var deleting by remember { mutableStateOf<Group?>(null) }

    fun save(transform: (VaultContent) -> VaultContent) {
        scope.launch {
            if (runCatching { c.vault.update(transform) }.isFailure) {
                Toast.makeText(context, context.getString(R.string.save_failed), Toast.LENGTH_LONG).show()
            }
        }
    }

    Column(Modifier.fillMaxSize()) {
        ScreenTopBar(stringResource(R.string.groups_manage), actions = {
            CtrlSquareButton(Icons.Outlined.Add, stringResource(R.string.group_new), onClick = { adding = true })
        })
        if (content.groups.isEmpty()) {
            MessageView(Icons.AutoMirrored.Outlined.Label, stringResource(R.string.groups_empty_title), stringResource(R.string.groups_empty_body), actionLabel = stringResource(R.string.group_new), onAction = { adding = true })
        } else {
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(bottom = 24.dp)) {
                GroupCard(footer = stringResource(R.string.groups_footer)) {
                    content.groups.forEach { g ->
                        val count = content.entries.count { g.uuid in it.groups }
                        GroupRow(
                            g.name.ifBlank { "…" },
                            pluralStringResource(R.plurals.group_entries, count, count),
                            icon = Icons.AutoMirrored.Outlined.Label,
                            onClick = { renaming = g },
                            trailing = {
                                CtrlSquareButton(Icons.Outlined.Delete, stringResource(R.string.delete), onClick = { deleting = g }, size = 36.dp, tint = CtrlColors.Error)
                            },
                        )
                    }
                }
            }
        }
    }

    if (adding) {
        NameDialog(stringResource(R.string.group_new), "", confirm = stringResource(R.string.group_create), onDismiss = { adding = false }) { n ->
            adding = false
            save { v -> v.copy(groups = v.groups + Group(newUuid(), n)) }
        }
    }
    renaming?.let { g ->
        NameDialog(stringResource(R.string.group_rename), g.name, onDismiss = { renaming = null }) { n ->
            renaming = null
            save { v -> v.copy(groups = v.groups.map { if (it.uuid == g.uuid) it.copy(name = n) else it }) }
        }
    }
    deleting?.let { g ->
        ConfirmDialog(
            title = stringResource(R.string.group_delete_title, g.name),
            body = stringResource(R.string.group_delete_body),
            confirm = stringResource(R.string.delete),
            onDismiss = { deleting = null },
            onConfirm = {
                deleting = null
                save { v ->
                    v.copy(
                        groups = v.groups.filter { it.uuid != g.uuid },
                        entries = v.entries.map { e -> if (g.uuid in e.groups) e.copy(groups = e.groups - g.uuid) else e },
                    )
                }
            },
        )
    }
}
