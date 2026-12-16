package com.vknxworks.authctrl.ui.edit

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vknxworks.authctrl.R
import com.vknxworks.authctrl.container
import com.vknxworks.authctrl.core.Algo
import com.vknxworks.authctrl.core.Base32
import com.vknxworks.authctrl.core.Entry
import com.vknxworks.authctrl.core.Group
import com.vknxworks.authctrl.core.Hex
import com.vknxworks.authctrl.core.OtpInfo
import com.vknxworks.authctrl.core.OtpType
import com.vknxworks.authctrl.core.Yandex
import com.vknxworks.authctrl.core.newUuid
import com.vknxworks.authctrl.ui.codes.EntryAvatar
import com.vknxworks.authctrl.ui.codes.typeLabel
import com.vknxworks.authctrl.ui.components.CtrlSecondaryButton
import com.vknxworks.authctrl.ui.icons.IconPickerSheet
import com.vknxworks.authctrl.ui.components.ChoiceInput
import com.vknxworks.authctrl.ui.components.ConfirmDialog
import com.vknxworks.authctrl.ui.components.CtrlButton
import com.vknxworks.authctrl.ui.components.CtrlSquareButton
import com.vknxworks.authctrl.ui.components.FieldHeading
import com.vknxworks.authctrl.ui.components.FieldNote
import com.vknxworks.authctrl.ui.components.NameDialog
import com.vknxworks.authctrl.ui.components.NumberInput
import com.vknxworks.authctrl.ui.components.ScreenTopBar
import com.vknxworks.authctrl.ui.components.SwitchInput
import com.vknxworks.authctrl.ui.components.TextInput
import com.vknxworks.authctrl.ui.lock.PasswordField
import com.vknxworks.authctrl.ui.nav.LocalNavigator
import com.vknxworks.authctrl.ui.theme.CtrlColors
import com.vknxworks.authctrl.ui.theme.CtrlShapes
import com.vknxworks.authctrl.ui.theme.Gutter
import com.vknxworks.authctrl.ui.theme.PulseColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Adding an entry by hand, checking a scanned one before it's saved, or editing one. Blank [uuid]: new (from
 * the scan draft if there is one).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EditScreen(uuid: String) {
    val context = LocalContext.current
    val c = context.container
    val nav = LocalNavigator.current
    val scope = rememberCoroutineScope()
    val content by c.vault.content.collectAsStateWithLifecycle()
    val existing = remember(uuid) { content.entries.firstOrNull { it.uuid == uuid } }
    val start = remember(uuid) { existing ?: c.draft }
    val isNew = existing == null

    var issuer by remember { mutableStateOf(start?.issuer ?: "") }
    var name by remember { mutableStateOf(start?.name ?: "") }
    var type by remember { mutableStateOf(start?.info?.type ?: OtpType.TOTP) }
    var secret by remember {
        mutableStateOf(start?.info?.let { if (it.type == OtpType.MOTP) Hex.encode(it.secret) else Base32.encode(it.secret) } ?: "")
    }
    var algo by remember { mutableStateOf(start?.info?.algo ?: Algo.SHA1) }
    var digits by remember { mutableStateOf(start?.info?.digits ?: 6) }
    var period by remember { mutableStateOf((start?.info?.period ?: 30).toString()) }
    var counter by remember { mutableStateOf((start?.info?.counter ?: 0L).toString()) }
    var pin by remember { mutableStateOf(start?.info?.pin ?: "") }
    var note by remember { mutableStateOf(start?.note ?: "") }
    var favorite by remember { mutableStateOf(start?.favorite ?: false) }
    var groups by remember { mutableStateOf(start?.groups?.toSet() ?: emptySet()) }
    var newGroups by remember { mutableStateOf<List<Group>>(emptyList()) }
    var error by remember { mutableStateOf<String?>(null) }
    var addingGroup by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    var icon by remember { mutableStateOf(start?.icon) }
    var pickingIcon by remember { mutableStateOf(false) }

    // A new account without a picture: the best match from the installed icon packs, if that's the setting.
    LaunchedEffect(Unit) {
        if (isNew && icon == null && c.settings.settings.value.suggestIcons && issuer.isNotBlank()) {
            icon = withContext(Dispatchers.IO) { c.iconPacks.firstSuggestion(issuer) }
        }
    }

    fun pickType(t: OtpType) {
        if (t == type) return
        // mOTP secrets are written in hex, the others in Base32: convert what's typed when switching between them.
        val wasMotp = type == OtpType.MOTP
        val wasYandex = type == OtpType.YANDEX
        if (wasMotp != (t == OtpType.MOTP) && secret.isNotBlank()) {
            secret = runCatching {
                if (wasMotp) Base32.encode(Hex.decode(secret.replace(" ", ""))) else Hex.encode(Base32.decode(secret))
            }.getOrDefault(secret)
        }
        // Each type comes with its own fixed or usual settings.
        type = t
        algo = when (t) {
            OtpType.YANDEX -> Algo.SHA256
            OtpType.MOTP -> Algo.MD5
            else -> if (algo == Algo.MD5 || wasYandex) Algo.SHA1 else algo
        }
        digits = OtpInfo.defaultDigits(t)
        period = OtpInfo.defaultPeriod(t).toString()
        error = null
    }

    fun build(): Entry? {
        val bytes = runCatching {
            if (type == OtpType.MOTP) Hex.decode(secret.replace(" ", "")) else Base32.decode(secret)
        }.getOrNull()
        if (bytes == null || bytes.isEmpty()) {
            error = context.getString(R.string.edit_bad_secret)
            return null
        }
        val secretBytes = if (type == OtpType.YANDEX) {
            runCatching { Yandex.parseSecret(bytes) }.getOrNull() ?: run { error = context.getString(R.string.edit_bad_yandex); return null }
        } else bytes
        val p = period.toIntOrNull()
        if (type.timeBased && (p == null || p <= 0 || p > 86_400)) {
            error = context.getString(R.string.edit_bad_period)
            return null
        }
        val n = counter.toLongOrNull()
        if (type == OtpType.HOTP && (n == null || n < 0)) {
            error = context.getString(R.string.edit_bad_counter)
            return null
        }
        if ((type == OtpType.YANDEX || type == OtpType.MOTP) && pin.isBlank()) {
            error = context.getString(R.string.edit_need_pin)
            return null
        }
        val info = OtpInfo(
            type = type,
            secret = secretBytes,
            algo = algo,
            digits = digits,
            period = p ?: 30,
            counter = if (type == OtpType.HOTP) n ?: 0L else 0L,
            pin = if (type == OtpType.YANDEX || type == OtpType.MOTP) pin.trim() else null,
        )
        info.problem()?.let { error = it; return null }
        if (issuer.isBlank() && name.isBlank()) {
            error = context.getString(R.string.edit_need_name)
            return null
        }
        return (start ?: Entry(name = "", issuer = "", info = info)).copy(
            uuid = existing?.uuid ?: start?.uuid ?: newUuid(),
            issuer = issuer.trim(),
            name = name.trim(),
            note = note,
            favorite = favorite,
            icon = icon,
            groups = groups.toList(),
            info = info,
        )
    }

    fun save() {
        if (saving) return
        val entry = build() ?: return
        saving = true
        val added = newGroups.filter { it.uuid in groups }
        scope.launch {
            val ok = runCatching {
                c.vault.update { v ->
                    val entries = if (isNew) v.entries + entry.copy(uuid = if (v.entries.any { it.uuid == entry.uuid }) newUuid() else entry.uuid)
                    else v.entries.map { if (it.uuid == entry.uuid) entry else it }
                    v.copy(entries = entries, groups = v.groups + added)
                }
            }.isSuccess
            saving = false
            if (ok) {
                c.draft = null
                nav.back()
            } else {
                Toast.makeText(context, context.getString(R.string.save_failed), Toast.LENGTH_LONG).show()
            }
        }
    }

    Column(Modifier.fillMaxSize().imePadding()) {
        ScreenTopBar(
            stringResource(if (isNew) R.string.edit_new_title else R.string.edit_title),
            actions = {
                if (!isNew) CtrlSquareButton(Icons.Outlined.Delete, stringResource(R.string.delete), onClick = { confirmDelete = true }, tint = CtrlColors.Error)
            },
        )
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(horizontal = Gutter, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                EntryAvatar(Entry(name = name, issuer = issuer, icon = icon, info = OtpInfo(OtpType.TOTP, byteArrayOf(1))), size = 56.dp)
                Spacer(Modifier.width(14.dp))
                CtrlSecondaryButton(onClick = { pickingIcon = true }) { Text(stringResource(R.string.icon_change)) }
            }
            TextInput(stringResource(R.string.edit_issuer), issuer, { issuer = it.take(100) }, words = true)
            TextInput(stringResource(R.string.edit_account), name, { name = it.take(200) })
            ChoiceInput(stringResource(R.string.edit_type), OtpType.entries.map { it to typeLabel(it) }, type) { pickType(it) }
            PasswordField(
                secret,
                { secret = it.take(512); error = null },
                stringResource(if (type == OtpType.MOTP) R.string.edit_secret_hex else R.string.edit_secret),
                imeAction = androidx.compose.ui.text.input.ImeAction.Next,
            )
            if (type == OtpType.YANDEX || type == OtpType.MOTP) {
                PasswordField(pin, { v -> pin = v.filter { it.isDigit() }.take(16); error = null }, stringResource(R.string.edit_pin))
            }
            if (type == OtpType.TOTP || type == OtpType.HOTP || type == OtpType.STEAM) {
                FieldHeading(stringResource(R.string.edit_advanced))
                if (type != OtpType.STEAM) {
                    ChoiceInput(stringResource(R.string.edit_algorithm), listOf(Algo.SHA1, Algo.SHA256, Algo.SHA512).map { it to it.id.replace("SHA", "SHA-") }, algo) { algo = it }
                    val digitOptions = (listOf(6, 7, 8) + digits).distinct().sorted()
                    ChoiceInput(stringResource(R.string.edit_digits), digitOptions.map { it to it.toString() }, digits) { digits = it }
                }
                if (type == OtpType.HOTP) {
                    NumberInput(stringResource(R.string.edit_counter), counter, { counter = it }, decimals = false)
                } else {
                    NumberInput(stringResource(R.string.edit_period), period, { period = it }, decimals = false, suffix = stringResource(R.string.edit_seconds))
                }
            }
            FieldHeading(stringResource(R.string.edit_groups))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                (content.groups + newGroups).forEach { g ->
                    val on = g.uuid in groups
                    GroupChip(g.name.ifBlank { "…" }, on) { groups = if (on) groups - g.uuid else groups + g.uuid }
                }
                GroupChip("+ " + stringResource(R.string.group_new), false) { addingGroup = true }
            }
            SwitchInput(stringResource(R.string.edit_favourite), favorite, stringResource(R.string.edit_favourite_subtitle)) { favorite = it }
            TextInput(stringResource(R.string.edit_note), note, { note = it.take(2000) }, singleLine = false, minLines = 2, sentences = true)
            if (error != null) Text(error!!, color = CtrlColors.Error, style = MaterialTheme.typography.bodyMedium)
            if (isNew) FieldNote(stringResource(R.string.edit_new_note))
            CtrlButton(
                stringResource(if (isNew) R.string.edit_add else R.string.save),
                onClick = ::save,
                enabled = !saving && secret.isNotBlank(),
                icon = if (isNew) Icons.Outlined.Add else null,
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 16.dp),
            )
        }
    }

    if (pickingIcon) {
        IconPickerSheet(issuer.ifBlank { name }, hasIcon = icon != null, onDismiss = { pickingIcon = false }) { picked ->
            icon = picked
            pickingIcon = false
        }
    }
    if (addingGroup) {
        NameDialog(stringResource(R.string.group_new), "", confirm = stringResource(R.string.group_create), max = 40, onDismiss = { addingGroup = false }) { n ->
            val g = Group(newUuid(), n)
            newGroups = newGroups + g
            groups = groups + g.uuid
            addingGroup = false
        }
    }
    if (confirmDelete && existing != null) {
        ConfirmDialog(
            title = stringResource(R.string.delete_entry_title, existing.title),
            body = stringResource(R.string.delete_entry_body),
            confirm = stringResource(R.string.delete),
            onDismiss = { confirmDelete = false },
            onConfirm = {
                confirmDelete = false
                scope.launch {
                    if (runCatching { c.vault.update { v -> v.copy(entries = v.entries.filter { it.uuid != existing.uuid }) } }.isSuccess) nav.back()
                    else Toast.makeText(context, context.getString(R.string.save_failed), Toast.LENGTH_LONG).show()
                }
            },
        )
    }
}

@Composable
private fun GroupChip(label: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .clip(CtrlShapes.Chip)
            .background(if (selected) PulseColors.TabFill else CtrlColors.Surface)
            .border(1.dp, if (selected) PulseColors.TabFill else CtrlColors.ControlOutline, CtrlShapes.Chip)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        Text(label, style = MaterialTheme.typography.labelLarge, color = if (selected) PulseColors.TabInk else CtrlColors.Text, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
