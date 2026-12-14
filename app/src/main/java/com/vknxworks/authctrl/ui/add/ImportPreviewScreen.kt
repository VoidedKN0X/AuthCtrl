package com.vknxworks.authctrl.ui.add

import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Inbox
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vknxworks.authctrl.R
import com.vknxworks.authctrl.container
import com.vknxworks.authctrl.core.Arrange
import com.vknxworks.authctrl.ui.codes.EntryAvatar
import com.vknxworks.authctrl.ui.codes.typeLabel
import com.vknxworks.authctrl.ui.components.CtrlButton
import com.vknxworks.authctrl.ui.components.MessageView
import com.vknxworks.authctrl.ui.components.ScreenTopBar
import com.vknxworks.authctrl.ui.components.SectionLabel
import com.vknxworks.authctrl.ui.components.SwitchInput
import com.vknxworks.authctrl.ui.components.WarningCard
import com.vknxworks.authctrl.ui.nav.LocalNavigator
import com.vknxworks.authctrl.ui.theme.CtrlColors
import com.vknxworks.authctrl.ui.theme.Gutter
import com.vknxworks.authctrl.ui.theme.glass
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** What a scan, link or file brought in: pick the entries to add. Ones already in AuthCtrl start unticked. */
@Composable
fun ImportPreviewScreen() {
    val context = LocalContext.current
    val c = context.container
    val nav = LocalNavigator.current
    val scope = rememberCoroutineScope()
    val result = c.pendingImport

    Column(Modifier.fillMaxSize()) {
        ScreenTopBar(stringResource(R.string.import_title))
        if (result == null) {
            MessageView(Icons.Outlined.Inbox, stringResource(R.string.import_nothing))
        } else {
            ImportList(result)
        }
    }
}

@Composable
private fun androidx.compose.foundation.layout.ColumnScope.ImportList(result: com.vknxworks.authctrl.core.ImportResult) {
    val context = LocalContext.current
    val c = context.container
    val nav = LocalNavigator.current
    val scope = rememberCoroutineScope()
    val vault by c.vault.content.collectAsStateWithLifecycle()
    var saving by remember { mutableStateOf(false) }
    val packs by c.iconPacks.packs.collectAsStateWithLifecycle()
    var withIcons by remember { mutableStateOf(c.settings.settings.value.suggestIcons) }
    run {
        val duplicates = remember(result) { result.entries.map { Arrange.isDuplicate(vault.entries, it) } }
        var picked by remember(result) { mutableStateOf(result.entries.indices.filter { !duplicates[it] }.toSet()) }

        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(bottom = 16.dp)) {
            item {
                Text(
                    stringResource(R.string.import_from, formatName(context, result.format)),
                    style = MaterialTheme.typography.bodyMedium,
                    color = CtrlColors.Muted,
                    modifier = Modifier.padding(horizontal = Gutter, vertical = 4.dp),
                )
            }
            if (result.errors.isNotEmpty()) {
                item {
                    Column(Modifier.padding(horizontal = Gutter, vertical = 8.dp)) {
                        WarningCard(
                            pluralStringResource(R.plurals.import_errors, result.errors.size, result.errors.size) + "\n" + result.errors.take(5).joinToString("\n"),
                            Icons.Outlined.ErrorOutline,
                        )
                    }
                }
            }
            items(result.entries.indices.toList(), key = { it }) { i ->
                val e = result.entries[i]
                val on = i in picked
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = Gutter, vertical = 4.dp)
                        .glass()
                        .clickable { picked = if (on) picked - i else picked + i }
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    EntryAvatar(e)
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(e.title.ifBlank { "?" }, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (e.issuer.isNotBlank() && e.name.isNotBlank()) Text(e.name, style = MaterialTheme.typography.bodySmall, color = CtrlColors.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            SectionLabel(typeLabel(e.info.type))
                            if (duplicates[i]) SectionLabel(stringResource(R.string.import_duplicate), color = CtrlColors.Warning)
                            val groupNames = e.groups.mapNotNull { id -> result.groups.firstOrNull { it.uuid == id }?.name }
                            if (groupNames.isNotEmpty()) SectionLabel(groupNames.joinToString(", "), color = CtrlColors.AccentText)
                        }
                    }
                    Checkbox(
                        checked = on,
                        onCheckedChange = null,
                        colors = CheckboxDefaults.colors(checkedColor = CtrlColors.Accent, checkmarkColor = CtrlColors.OnAccent, uncheckedColor = CtrlColors.Muted),
                    )
                }
            }
        }
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = Gutter, vertical = 12.dp)) {
            if (packs.isNotEmpty() && result.entries.any { it.icon == null }) {
                SwitchInput(stringResource(R.string.import_icons), withIcons, stringResource(R.string.import_icons_subtitle)) { withIcons = it }
            }
            CtrlButton(
                pluralStringResource(R.plurals.import_add, picked.size, picked.size),
                enabled = picked.isNotEmpty() && !saving,
                modifier = Modifier.fillMaxWidth(),
                onClick = {
                    saving = true
                    val picks = result.entries.filterIndexed { i, _ -> i in picked }
                    val assign = withIcons && packs.isNotEmpty()
                    scope.launch {
                        // Accounts without a picture get the best match from the icon packs (Aegis's matching rule).
                        val chosen = if (!assign) picks else withContext(Dispatchers.IO) {
                            picks.map { e -> if (e.icon != null) e else e.copy(icon = c.iconPacks.firstSuggestion(e.issuer.ifBlank { e.name })) }
                        }
                        val ok = runCatching { c.vault.update { Arrange.merge(it, chosen, result.groups) } }.isSuccess
                        saving = false
                        if (ok) {
                            c.pendingImport = null
                            Toast.makeText(context, context.resources.getQuantityString(R.plurals.import_added, chosen.size, chosen.size), Toast.LENGTH_SHORT).show()
                            nav.home()
                        } else {
                            Toast.makeText(context, context.getString(R.string.save_failed), Toast.LENGTH_LONG).show()
                        }
                    }
                },
            )
        }
    }
}
