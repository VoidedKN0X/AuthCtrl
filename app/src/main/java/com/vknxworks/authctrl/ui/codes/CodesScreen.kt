package com.vknxworks.authctrl.ui.codes

import android.graphics.BitmapFactory
import android.widget.Toast
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.QrCode2
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SearchOff
import androidx.compose.material.icons.automirrored.outlined.Sort
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vknxworks.authctrl.R
import com.vknxworks.authctrl.container
import com.vknxworks.authctrl.core.Arrange
import com.vknxworks.authctrl.core.B64
import com.vknxworks.authctrl.core.Entry
import com.vknxworks.authctrl.core.Otp
import com.vknxworks.authctrl.core.OtpType
import com.vknxworks.authctrl.data.settings.AppSettings
import com.vknxworks.authctrl.data.settings.SortOrder
import com.vknxworks.authctrl.ui.add.AddSheet
import com.vknxworks.authctrl.ui.components.ChoiceSheet
import com.vknxworks.authctrl.ui.components.ConfirmDialog
import com.vknxworks.authctrl.ui.components.CtrlBottomSheet
import com.vknxworks.authctrl.ui.components.CtrlSquareButton
import com.vknxworks.authctrl.ui.components.CtrlTextField
import com.vknxworks.authctrl.ui.components.GroupRow
import com.vknxworks.authctrl.ui.components.LocalBottomClearance
import com.vknxworks.authctrl.ui.components.MessageView
import com.vknxworks.authctrl.ui.components.TabTitle
import com.vknxworks.authctrl.ui.nav.EditRoute
import com.vknxworks.authctrl.ui.nav.LocalNavigator
import com.vknxworks.authctrl.ui.nav.TransferRoute
import com.vknxworks.authctrl.ui.theme.CtrlColors
import com.vknxworks.authctrl.ui.theme.CtrlShapes
import com.vknxworks.authctrl.ui.theme.CtrlType
import com.vknxworks.authctrl.ui.theme.EggKind
import com.vknxworks.authctrl.ui.theme.Gutter
import com.vknxworks.authctrl.ui.theme.PulseColors
import com.vknxworks.authctrl.ui.theme.glass
import com.vknxworks.authctrl.ui.theme.rememberEgg
import com.vknxworks.authctrl.ui.theme.secretHold
import com.vknxworks.authctrl.ui.theme.secretTaps
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** The Codes tab: every entry with its current code, search, groups and sorting. */
@Composable
fun CodesScreen() {
    val context = LocalContext.current
    val c = context.container
    val nav = LocalNavigator.current
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val content by c.vault.content.collectAsStateWithLifecycle()
    val settings by c.settings.settings.collectAsStateWithLifecycle()
    var query by remember { mutableStateOf("") }
    var searching by remember { mutableStateOf(false) }
    var group by remember { mutableStateOf<String?>(null) }
    var adding by remember { mutableStateOf(false) }
    var sorting by remember { mutableStateOf(false) }
    var menuFor by remember { mutableStateOf<Entry?>(null) }
    var deleting by remember { mutableStateOf<Entry?>(null) }
    var revealed by remember { mutableStateOf<Map<String, Long>>(emptyMap()) }
    val egg = rememberEgg()
    val eggText = stringResource(R.string.egg_codes)
    val eggEmpty = stringResource(R.string.egg_empty)

    // One clock for the whole list: codes change on the step, the rings move smoothly.
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = System.currentTimeMillis()
            delay(200)
        }
    }
    // A group that was deleted isn't a filter any more.
    if (group != null && content.groups.none { it.uuid == group }) group = null

    val visible = remember(content, query, group, settings.sortOrder) { Arrange.visible(content.entries, query, group, settings.sortOrder.order) }
    val canMove = settings.sortOrder == SortOrder.CUSTOM && query.isBlank() && group == null

    fun copy(e: Entry) {
        val code = runCatching { Otp.code(e.info, now / 1000) }.getOrNull() ?: return
        c.clipboard.copy(code, settings.clipboardClear.millis)
        // Android shows its own note when something is copied; a short buzz confirms it here.
        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
    }

    fun tap(e: Entry) {
        val until = revealed[e.uuid] ?: 0L
        if (settings.tapToReveal && until < now) {
            revealed = revealed + (e.uuid to now + REVEAL_MS)
        } else {
            copy(e)
        }
    }

    fun save(transform: (com.vknxworks.authctrl.core.VaultContent) -> com.vknxworks.authctrl.core.VaultContent) {
        scope.launch {
            if (runCatching { c.vault.update(transform) }.isFailure) {
                Toast.makeText(context, context.getString(R.string.save_failed), Toast.LENGTH_LONG).show()
            }
        }
    }

    Column(Modifier.fillMaxSize()) {
        TabTitle(
            stringResource(R.string.codes_title),
            modifier = Modifier.statusBarsPadding().secretTaps { egg.fire(eggText, EggKind.Matrix) },
            trailing = {
                CtrlSquareButton(Icons.Outlined.Search, stringResource(R.string.search), onClick = { searching = !searching; if (!searching) query = "" })
                CtrlSquareButton(Icons.AutoMirrored.Outlined.Sort, stringResource(R.string.sort), onClick = { sorting = true })
                CtrlSquareButton(Icons.Outlined.Add, stringResource(R.string.add_title), onClick = { adding = true })
            },
        )
        if (searching) {
            CtrlTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text(stringResource(R.string.search_hint)) },
                leadingIcon = { Icon(Icons.Outlined.Search, null) },
                trailingIcon = if (query.isNotEmpty()) {
                    { CtrlSquareButton(Icons.Outlined.Close, stringResource(R.string.clear), onClick = { query = "" }, size = 36.dp) }
                } else {
                    null
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                modifier = Modifier.fillMaxWidth().padding(horizontal = Gutter, vertical = 4.dp),
            )
        }
        if (content.groups.isNotEmpty()) {
            LazyRow(contentPadding = PaddingValues(horizontal = Gutter, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item { Chip(stringResource(R.string.group_all), group == null) { group = null } }
                items(content.groups, key = { it.uuid }) { g -> Chip(g.name.ifBlank { "…" }, group == g.uuid) { group = if (group == g.uuid) null else g.uuid } }
            }
        }
        when {
            content.entries.isEmpty() -> MessageView(
                Icons.Outlined.Key,
                stringResource(R.string.codes_empty_title),
                stringResource(R.string.codes_empty_body),
                modifier = Modifier.secretHold { egg.fire(eggEmpty, EggKind.Gold) },
                actionLabel = stringResource(R.string.add_title),
                onAction = { adding = true },
            )
            visible.isEmpty() -> MessageView(Icons.Outlined.SearchOff, stringResource(R.string.codes_no_match))
            else -> LazyColumn(
                Modifier.fillMaxSize(),
                contentPadding = PaddingValues(top = 4.dp, bottom = LocalBottomClearance.current + 16.dp),
            ) {
                items(visible, key = { it.uuid }, contentType = { "entry" }) { e ->
                    EntryCard(
                        entry = e,
                        now = now,
                        settings = settings,
                        hidden = settings.tapToReveal && (revealed[e.uuid] ?: 0L) < now,
                        onTap = { tap(e) },
                        onLongPress = { menuFor = e },
                        onNextHotp = { save { v -> v.copy(entries = v.entries.map { if (it.uuid == e.uuid) it.copy(info = it.info.copy(counter = it.info.counter + 1)) else it }) } },
                    )
                }
            }
        }
    }

    if (adding) AddSheet(onDismiss = { adding = false })
    if (sorting) {
        ChoiceSheet(
            stringResource(R.string.sort),
            SortOrder.entries.map { it to stringResource(it.label) },
            settings.sortOrder,
            onDismiss = { sorting = false },
        ) { o ->
            sorting = false
            scope.launch { c.settings.update { it.copy(sortOrder = o) } }
        }
    }
    menuFor?.let { e ->
        val index = visible.indexOfFirst { it.uuid == e.uuid }
        CtrlBottomSheet(onDismissRequest = { menuFor = null }) {
            Text(e.title, style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(horizontal = 24.dp, vertical = 4.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (e.issuer.isNotBlank() && e.name.isNotBlank()) Text(e.name, style = MaterialTheme.typography.bodyMedium, color = CtrlColors.Muted, modifier = Modifier.padding(horizontal = 24.dp))
            Spacer(Modifier.height(8.dp))
            Column(Modifier.navigationBarsPadding().padding(bottom = 12.dp)) {
                GroupRow(stringResource(R.string.menu_copy), icon = Icons.Outlined.ContentCopy, onClick = { menuFor = null; copy(e) })
                GroupRow(stringResource(R.string.menu_edit), icon = Icons.Outlined.Edit, onClick = { menuFor = null; nav.navigate(EditRoute(e.uuid)) })
                GroupRow(
                    stringResource(if (e.favorite) R.string.menu_unfavourite else R.string.menu_favourite),
                    icon = if (e.favorite) Icons.Outlined.StarBorder else Icons.Outlined.Star,
                    onClick = {
                        menuFor = null
                        save { v -> v.copy(entries = v.entries.map { if (it.uuid == e.uuid) it.copy(favorite = !e.favorite) else it }) }
                    },
                )
                if (canMove && index > 0 && visible[index - 1].favorite == e.favorite) {
                    GroupRow(stringResource(R.string.menu_move_up), icon = Icons.Outlined.ArrowUpward, onClick = {
                        val target = visible[index - 1].uuid
                        menuFor = null
                        save { v -> v.copy(entries = Arrange.moveTo(v.entries, e.uuid, target)) }
                    })
                }
                if (canMove && index >= 0 && index < visible.size - 1 && visible[index + 1].favorite == e.favorite) {
                    GroupRow(stringResource(R.string.menu_move_down), icon = Icons.Outlined.ArrowDownward, onClick = {
                        val target = visible[index + 1].uuid
                        menuFor = null
                        save { v -> v.copy(entries = Arrange.moveTo(v.entries, e.uuid, target)) }
                    })
                }
                GroupRow(stringResource(R.string.menu_transfer), stringResource(R.string.menu_transfer_subtitle), icon = Icons.Outlined.QrCode2, onClick = {
                    menuFor = null
                    nav.navigate(TransferRoute(e.uuid))
                })
                GroupRow(stringResource(R.string.delete), icon = Icons.Outlined.Delete, iconTint = CtrlColors.Error, titleColor = CtrlColors.Error, onClick = {
                    menuFor = null
                    deleting = e
                })
            }
        }
    }
    deleting?.let { e ->
        ConfirmDialog(
            title = stringResource(R.string.delete_entry_title, e.title),
            body = stringResource(R.string.delete_entry_body),
            confirm = stringResource(R.string.delete),
            onDismiss = { deleting = null },
            onConfirm = {
                deleting = null
                save { v -> v.copy(entries = v.entries.filter { it.uuid != e.uuid }) }
            },
        )
    }
}

private const val REVEAL_MS = 30_000L

@Composable
private fun Chip(label: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .clip(CtrlShapes.Chip)
            .background(if (selected) PulseColors.TabFill else CtrlColors.Surface)
            .border(1.dp, if (selected) PulseColors.TabFill else CtrlColors.ControlOutline, CtrlShapes.Chip)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        Text(label, style = MaterialTheme.typography.labelLarge, color = if (selected) PulseColors.TabInk else CtrlColors.Text, maxLines = 1)
    }
}

/** One entry: picture, service, account, the code and its countdown ring (or the next-code button for HOTP). */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun EntryCard(
    entry: Entry,
    now: Long,
    settings: AppSettings,
    hidden: Boolean,
    onTap: () -> Unit,
    onLongPress: () -> Unit,
    onNextHotp: () -> Unit,
) {
    val info = entry.info
    val timeBased = info.type.timeBased
    val step = if (timeBased) Otp.step(now / 1000, info.period) else info.counter
    val code = remember(entry, step) { runCatching { Otp.code(info, now / 1000) }.getOrNull() }
    val next = if (settings.showNextCode && timeBased) remember(entry, step) { runCatching { Otp.code(info, now / 1000 + info.period) }.getOrNull() } else null
    val (seconds, fraction) = if (timeBased) Otp.remaining(info, now) else (0L to 0f)
    val shown = when {
        code == null -> stringResource(R.string.code_unavailable)
        hidden -> {
            val dots = "•".repeat(code.length)
            if (settings.groupDigits && code.length >= 6) dots.substring(0, code.length / 2) + " " + dots.substring(code.length / 2) else dots
        }
        settings.groupDigits -> Arrange.grouped(code)
        else -> code
    }
    val haptics = LocalHapticFeedback.current
    val description = stringResource(R.string.entry_description, entry.title, entry.name)
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = Gutter, vertical = 5.dp)
            .glass()
            .combinedClickable(
                onClick = onTap,
                onLongClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    onLongPress()
                },
            )
            .semantics { contentDescription = description }
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        EntryAvatar(entry)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(entry.title.ifBlank { "?" }, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                if (entry.favorite) {
                    Spacer(Modifier.width(6.dp))
                    Icon(Icons.Outlined.Star, null, Modifier.size(14.dp), tint = CtrlColors.AccentText)
                }
            }
            if (entry.issuer.isNotBlank() && entry.name.isNotBlank()) {
                Text(entry.name, style = MaterialTheme.typography.bodySmall, color = CtrlColors.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Text(
                shown,
                style = CtrlType.Readout.copy(fontSize = 30.sp, lineHeight = 36.sp, fontWeight = FontWeight.SemiBold),
                color = if (timeBased && seconds <= 5) CtrlColors.Warning else CtrlColors.AccentText,
                maxLines = 1,
            )
            if (next != null && !hidden) {
                Text(
                    stringResource(R.string.code_next, if (settings.groupDigits) Arrange.grouped(next) else next),
                    style = CtrlType.Data,
                    color = CtrlColors.Muted,
                )
            }
        }
        Spacer(Modifier.width(10.dp))
        if (timeBased) {
            CountdownRing(fraction, seconds)
        } else {
            CtrlSquareButton(Icons.Outlined.Refresh, stringResource(R.string.code_next_hotp), onClick = onNextHotp, size = 40.dp)
        }
    }
}

@Composable
private fun CountdownRing(fraction: Float, seconds: Long) {
    val track = CtrlColors.ProgressTrack
    val color = if (seconds <= 5) CtrlColors.Warning else CtrlColors.AccentText
    Box(Modifier.size(40.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(36.dp)) {
            val stroke = 3.5.dp.toPx()
            val inset = stroke / 2
            val arcSize = Size(size.width - stroke, size.height - stroke)
            drawArc(track, 0f, 360f, false, topLeft = Offset(inset, inset), size = arcSize, style = Stroke(stroke))
            drawArc(color, -90f, 360f * fraction.coerceIn(0f, 1f), false, topLeft = Offset(inset, inset), size = arcSize, style = Stroke(stroke, cap = StrokeCap.Round))
        }
        Text(seconds.toString(), style = CtrlType.Status, color = CtrlColors.Text)
    }
}

/** The entry's own picture (PNG or JPEG from an Aegis import), or its first letter on a coloured tile. */
@Composable
fun EntryAvatar(entry: Entry, size: androidx.compose.ui.unit.Dp = 44.dp) {
    val bitmap: ImageBitmap? = remember(entry.icon) {
        val icon = entry.icon ?: return@remember null
        val mime = icon.mime?.lowercase()
        if (mime != null && mime != "image/png" && mime != "image/jpeg") return@remember null
        runCatching {
            val bytes = B64.decode(icon.data)
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
        }.getOrNull()
    }
    val shape = RoundedCornerShape(14.dp)
    if (bitmap != null) {
        Image(bitmap, null, Modifier.size(size).clip(shape), contentScale = ContentScale.Crop)
    } else {
        val letter = entry.title.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "?"
        val hue = AVATAR_COLORS[Math.floorMod(entry.title.lowercase().hashCode(), AVATAR_COLORS.size)]
        Box(Modifier.size(size).clip(shape).background(hue.copy(alpha = 0.22f)), contentAlignment = Alignment.Center) {
            Text(letter, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = CtrlColors.Text)
        }
    }
}

/** Tailwind 400 hues, the Ctrl series accent family. */
private val AVATAR_COLORS = listOf(
    Color(0xFFFBBF24), Color(0xFF34D399), Color(0xFF38BDF8), Color(0xFF818CF8),
    Color(0xFFF472B6), Color(0xFFFB923C), Color(0xFF2DD4BF), Color(0xFFA78BFA), Color(0xFFFACC15),
)

@Composable
fun typeLabel(type: OtpType): String = stringResource(
    when (type) {
        OtpType.TOTP -> R.string.type_totp
        OtpType.HOTP -> R.string.type_hotp
        OtpType.STEAM -> R.string.type_steam
        OtpType.YANDEX -> R.string.type_yandex
        OtpType.MOTP -> R.string.type_motp
    },
)
