package com.vknxworks.authctrl.ui.codes

import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.drawText
import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Sort
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.Backup
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.DragHandle
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.QrCode2
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SearchOff
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.State
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.vknxworks.authctrl.R
import com.vknxworks.authctrl.container
import com.vknxworks.authctrl.core.Arrange
import com.vknxworks.authctrl.core.Entry
import com.vknxworks.authctrl.core.Otp
import com.vknxworks.authctrl.core.OtpInfo
import com.vknxworks.authctrl.core.OtpType
import com.vknxworks.authctrl.core.VaultContent
import com.vknxworks.authctrl.data.settings.AppSettings
import com.vknxworks.authctrl.data.settings.CopyBehavior
import com.vknxworks.authctrl.data.settings.SortOrder
import com.vknxworks.authctrl.ui.add.AddSheet
import com.vknxworks.authctrl.ui.common.rememberOnScreen
import com.vknxworks.authctrl.ui.components.ChoiceSheet
import com.vknxworks.authctrl.ui.components.ConfirmDialog
import com.vknxworks.authctrl.ui.components.CtrlBottomSheet
import com.vknxworks.authctrl.ui.components.CtrlSquareButton
import com.vknxworks.authctrl.ui.components.CtrlTextField
import com.vknxworks.authctrl.ui.components.GroupRow
import com.vknxworks.authctrl.ui.components.LocalBottomClearance
import com.vknxworks.authctrl.ui.components.MessageView
import com.vknxworks.authctrl.ui.components.TabTitle
import com.vknxworks.authctrl.ui.components.keyboardOnItsSide
import com.vknxworks.authctrl.ui.icons.IconImages
import com.vknxworks.authctrl.ui.lock.findActivity
import com.vknxworks.authctrl.ui.nav.EditRoute
import com.vknxworks.authctrl.ui.nav.LocalNavigator
import com.vknxworks.authctrl.ui.nav.TransferRoute
import com.vknxworks.authctrl.ui.nav.VaultRoute
import com.vknxworks.authctrl.ui.theme.CtrlColors
import com.vknxworks.authctrl.ui.theme.CtrlShapes
import com.vknxworks.authctrl.ui.theme.CtrlType
import com.vknxworks.authctrl.ui.theme.EggKind
import com.vknxworks.authctrl.ui.theme.Gutter
import com.vknxworks.authctrl.ui.theme.IslandShapes
import com.vknxworks.authctrl.ui.theme.PulseColors
import com.vknxworks.authctrl.ui.theme.glass
import com.vknxworks.authctrl.ui.theme.rememberEgg
import com.vknxworks.authctrl.ui.theme.secretHold
import com.vknxworks.authctrl.ui.theme.secretTaps
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The Codes tab: every entry with its current code, search, groups, sorting and drag-to-reorder. */
@Composable
fun CodesScreen() {
    val context = LocalContext.current
    val c = context.container
    val nav = LocalNavigator.current
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val content by c.vault.content.collectAsStateWithLifecycle()
    val settings by c.settings.settings.collectAsStateWithLifecycle()
    val settingsLoaded by c.settings.loaded.collectAsStateWithLifecycle()
    val usage by c.usage.counts.collectAsStateWithLifecycle()
    val lastUsed by c.usage.lastUsed.collectAsStateWithLifecycle()
    var query by remember { mutableStateOf("") }
    var searching by remember { mutableStateOf(false) }
    var group by remember { mutableStateOf<String?>(null) }
    var adding by remember { mutableStateOf(false) }
    var sorting by remember { mutableStateOf(false) }
    var menuFor by remember { mutableStateOf<Entry?>(null) }
    var deleting by remember { mutableStateOf<Entry?>(null) }
    var revealed by remember { mutableStateOf<Map<String, Long>>(emptyMap()) }
    // The tapped account (for highlight and pause), and when it was tapped.
    var focused by remember { mutableStateOf<String?>(null) }
    var focusedAt by remember { mutableLongStateOf(0L) }
    var autoTimeOff by remember { mutableStateOf(false) }
    val egg = rememberEgg()
    val eggText = stringResource(R.string.egg_codes)
    val eggEmpty = stringResource(R.string.egg_empty)

    // One clock for the whole list. It ticks once a second, on the second: the numbers, the rings and the codes all
    // change together, and the screen is drawn once a second instead of five times (every redraw of the list also
    // makes the blurred tab bar blur again, which was most of the work of a frame: measured on a Galaxy S9, the open
    // list used a fifth of a processor core just to move the rings). Nothing reads it while
    // composing: each card follows it from the side (see [rememberFollowing]) for what it shows (the code once per
    // period, the seconds once a second) and the rings read it only while drawing, each in a layer of its own, so a
    // tick redraws the small rings and nothing else: no recomposition, no card drawn again. It stands still while
    // the app isn't on screen.
    val clock = remember { mutableLongStateOf(System.currentTimeMillis()) }
    var now by clock
    val lifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(lifecycleOwner) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                val t = System.currentTimeMillis()
                now = t
                delay(Otp.untilNextSecond(t))
            }
        }
    }
    // Codes depend on the clock: warn when the phone doesn't set its time automatically (checked every 30 s).
    val onScreen = rememberOnScreen()
    LaunchedEffect(Unit) {
        while (true) {
            autoTimeOff = runCatching {
                android.provider.Settings.Global.getInt(context.contentResolver, android.provider.Settings.Global.AUTO_TIME, 1) == 0
            }.getOrDefault(false)
            delay(30_000)
            onScreen()
        }
    }
    // "Open search on start": once, when the saved settings are known.
    LaunchedEffect(settingsLoaded) {
        if (settingsLoaded && c.settings.settings.value.searchOnOpen) searching = true
    }
    // A group that was deleted isn't a filter any more.
    if (group != null && group != Arrange.NO_GROUP && content.groups.none { it.uuid == group }) group = null
    if (focused != null && (content.entries.none { it.uuid == focused } || (!settings.highlightOnTap && !settings.pauseFocused))) focused = null

    val visible = remember(content, query, group, settings.sortOrder, usage, lastUsed) {
        Arrange.visible(content.entries, query, group, settings.sortOrder.order, usage, lastUsed, content.groups)
    }
    val canMove = settings.sortOrder == SortOrder.CUSTOM && query.isBlank() && group == null
    // The drag gesture outlives recompositions: it reads the latest list and settings through these.
    val visibleNow by rememberUpdatedState(visible)
    val hapticsOn by rememberUpdatedState(settings.haptics)

    // ---- drag to reorder (your own order only, without a search or group filter)
    var reorder by remember { mutableStateOf(false) }
    if (reorder && !canMove) reorder = false
    var working by remember { mutableStateOf<List<Entry>>(emptyList()) }
    var dragKey by remember { mutableStateOf<String?>(null) }
    var dragOffset by remember { mutableFloatStateOf(0f) }
    var dragStart by remember { mutableIntStateOf(-1) }
    val listState = rememberLazyListState()
    com.vknxworks.authctrl.ui.nav.ScrollToTopOnReselect(com.vknxworks.authctrl.ui.nav.CodesRoute, listState)
    LaunchedEffect(reorder, visible) { if (reorder && dragKey == null) working = visible }
    val shown = if (reorder && working.isNotEmpty()) working else visible

    fun buzz() {
        if (hapticsOn) haptics.performHapticFeedback(HapticFeedbackType.LongPress)
    }

    fun copy(e: Entry) {
        val at = if (settings.pauseFocused && focused == e.uuid) focusedAt else now
        val code = runCatching { Otp.code(e.info, at / 1000) }.getOrNull() ?: return
        c.clipboard.copy(code, settings.clipboardClear.millis)
        c.usage.used(e.uuid)
        // Android shows its own note when something is copied; a short buzz confirms it here.
        buzz()
        if (settings.minimizeOnCopy) context.findActivity()?.moveTaskToBack(true)
    }

    fun tap(e: Entry) {
        if (reorder) return
        val focusing = settings.highlightOnTap || settings.pauseFocused
        val until = revealed[e.uuid] ?: 0L
        if (settings.tapToReveal && until < now) {
            revealed = revealed + (e.uuid to now + settings.revealTime.millis)
            if (focusing) {
                focused = e.uuid
                focusedAt = now
            }
            return
        }
        if (focusing) {
            if (focused == e.uuid) {
                focused = null
            } else {
                focused = e.uuid
                focusedAt = now
            }
        }
        if (settings.copyBehavior == CopyBehavior.TAP) copy(e)
    }

    fun save(transform: (VaultContent) -> VaultContent) {
        scope.launch {
            if (runCatching { c.vault.update(transform) }.isFailure) {
                Toast.makeText(context, context.getString(R.string.save_failed), Toast.LENGTH_LONG).show()
            }
        }
    }

    fun dragBy(dy: Float) {
        val key = dragKey ?: return
        dragOffset += dy
        val items = listState.layoutInfo.visibleItemsInfo
        val cur = items.firstOrNull { it.key == key } ?: return
        val center = cur.offset + dragOffset + cur.size / 2f
        val from = working.indexOfFirst { it.uuid == key }
        if (from < 0) return
        val target = items.firstOrNull { it.key != key && center > it.offset && center < it.offset + it.size }
        if (target != null) {
            val to = working.indexOfFirst { it.uuid == target.key }
            // Favourites stay on top: an account only moves among accounts of its own kind.
            if (to >= 0 && working[to].favorite == working[from].favorite) {
                working = working.toMutableList().apply { add(to, removeAt(from)) }
                dragOffset += cur.offset - target.offset
            }
        }
        val info = listState.layoutInfo
        if (center < info.viewportStartOffset + 80) {
            scope.launch { listState.scrollBy(-24f) }
        } else if (center > info.viewportEndOffset - 80) {
            scope.launch { listState.scrollBy(24f) }
        }
    }

    fun endDrag() {
        val key = dragKey ?: return
        val start = dragStart
        val end = working.indexOfFirst { it.uuid == key }
        dragKey = null
        dragOffset = 0f
        dragStart = -1
        if (start >= 0 && end >= 0 && start != end) {
            val before = visibleNow
            save { v -> v.copy(entries = Arrange.moveIndex(v.entries, before, start, end)) }
        }
    }

    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        // What its buttons open stands outside the title.
        if (!(searching && !reorder && keyboardOnItsSide())) TabTitle(
            stringResource(R.string.codes_title),
            modifier = Modifier.secretTaps { egg.fire(eggText, EggKind.Matrix) },
            trailing = {
                if (reorder) {
                    CtrlSquareButton(Icons.Outlined.Check, stringResource(R.string.reorder_done), onClick = {
                        endDrag()
                        reorder = false
                    })
                } else {
                    CtrlSquareButton(Icons.Outlined.Search, stringResource(R.string.search), onClick = { searching = !searching; if (!searching) query = "" })
                    CtrlSquareButton(Icons.AutoMirrored.Outlined.Sort, stringResource(R.string.sort), onClick = { sorting = true })
                    CtrlSquareButton(Icons.Outlined.Add, stringResource(R.string.add_title), onClick = { adding = true })
                }
            },
        )
        if (reorder) {
            Text(
                stringResource(R.string.reorder_hint),
                style = MaterialTheme.typography.bodySmall,
                color = CtrlColors.Muted,
                modifier = Modifier.padding(horizontal = Gutter, vertical = 4.dp),
            )
        }
        if (searching && !reorder) {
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
        if (content.groups.isNotEmpty() && !reorder) {
            val anyUngrouped = remember(content) { content.entries.any { e -> e.groups.none { id -> content.groups.any { it.uuid == id } } } }
            LazyRow(contentPadding = PaddingValues(horizontal = Gutter, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item { Chip(stringResource(R.string.group_all), group == null) { group = null } }
                items(content.groups, key = { it.uuid }) { g -> Chip(g.name.ifBlank { "…" }, group == g.uuid) { group = if (group == g.uuid) null else g.uuid } }
                if (anyUngrouped) {
                    item { Chip(stringResource(R.string.group_none), group == Arrange.NO_GROUP) { group = if (group == Arrange.NO_GROUP) null else Arrange.NO_GROUP } }
                }
            }
        }
        val backupsOn = settings.autoBackup && settings.backupFolder.isNotBlank()
        val showBackupReminder = settings.backupReminder && settings.unbackedChanges && !backupsOn && content.entries.isNotEmpty() && !reorder
        val showTimeWarning = settings.warnTimeSync && autoTimeOff && !reorder
        if (content.entries.isEmpty()) {
            MessageView(
                Icons.Outlined.Key,
                stringResource(R.string.codes_empty_title),
                stringResource(R.string.codes_empty_body),
                modifier = Modifier.secretHold { egg.fire(eggEmpty, EggKind.Gold) },
                actionLabel = stringResource(R.string.add_title),
                onAction = { adding = true },
            )
        } else {
            LazyColumn(
                Modifier.fillMaxSize(),
                state = listState,
                contentPadding = PaddingValues(top = 4.dp, bottom = LocalBottomClearance.current + 16.dp),
            ) {
                if (showTimeWarning) {
                    item(key = "banner-time", contentType = "banner") {
                        Banner(
                            stringResource(R.string.time_sync_warning),
                            Icons.Outlined.Schedule,
                            action = stringResource(R.string.time_sync_open),
                            onAction = { runCatching { context.startActivity(Intent(android.provider.Settings.ACTION_DATE_SETTINGS)) } },
                            onDismiss = { scope.launch { c.settings.update { it.copy(warnTimeSync = false) } } },
                        )
                    }
                }
                if (showBackupReminder) {
                    item(key = "banner-backup", contentType = "banner") {
                        Banner(
                            stringResource(R.string.backup_reminder_banner),
                            Icons.Outlined.Backup,
                            action = stringResource(R.string.backup_reminder_open),
                            onAction = { nav.tab(VaultRoute) },
                            onDismiss = { scope.launch { c.settings.update { it.copy(unbackedChanges = false) } } },
                        )
                    }
                }
                if (visible.isEmpty()) {
                    item(key = "no-match", contentType = "message") {
                        MessageView(Icons.Outlined.SearchOff, stringResource(R.string.codes_no_match))
                    }
                }
                items(shown, key = { it.uuid }, contentType = { "entry" }) { e ->
                    val dragging = dragKey == e.uuid
                    val focusedHere = focused == e.uuid
                    val handleDescription = stringResource(R.string.reorder_handle, e.title)
                    val pausedHere = settings.pauseFocused && focusedHere
                    // Hidden again once its reveal time is over: follows the clock without recomposing on every tick.
                    val hidden by rememberFollowing(e.uuid, settings.tapToReveal, revealed) { settings.tapToReveal && (revealed[e.uuid] ?: 0L) < clock.longValue }
                    EntryCard(
                        entry = e,
                        now = if (pausedHere) ({ focusedAt }) else ({ clock.longValue }),
                        paused = pausedHere,
                        settings = settings,
                        hidden = hidden,
                        dimmed = settings.highlightOnTap && focused != null && !focusedHere,
                        highlighted = settings.highlightOnTap && focusedHere,
                        onTap = { tap(e) },
                        onDoubleTap = if (settings.copyBehavior == CopyBehavior.DOUBLE_TAP && !reorder) ({ copy(e) }) else null,
                        onLongPress = {
                            if (!reorder) {
                                buzz()
                                menuFor = e
                            }
                        },
                        onNextHotp = { save { v -> v.copy(entries = v.entries.map { if (it.uuid == e.uuid) it.copy(info = it.info.copy(counter = it.info.counter + 1)) else it }) } },
                        dragHandle = if (reorder) {
                            {
                                Box(
                                    Modifier
                                        .size(44.dp)
                                        .semantics { contentDescription = handleDescription }
                                        .pointerInput(e.uuid) {
                                            detectDragGesturesAfterLongPress(
                                                onDragStart = {
                                                    dragKey = e.uuid
                                                    dragOffset = 0f
                                                    dragStart = working.indexOfFirst { it.uuid == e.uuid }
                                                    buzz()
                                                },
                                                onDrag = { change, amount ->
                                                    change.consume()
                                                    dragBy(amount.y)
                                                },
                                                onDragEnd = { endDrag() },
                                                onDragCancel = { endDrag() },
                                            )
                                        },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(Icons.Outlined.DragHandle, null, tint = CtrlColors.Muted)
                                }
                            }
                        } else {
                            null
                        },
                        modifier = if (dragging) {
                            Modifier.zIndex(1f).graphicsLayer {
                                translationY = dragOffset
                                scaleX = 1.02f
                                scaleY = 1.02f
                            }
                        } else {
                            Modifier.animateItem()
                        },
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
        val uses = usage[e.uuid] ?: 0
        CtrlBottomSheet(onDismissRequest = { menuFor = null }) {
            Text(e.title, style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(horizontal = 24.dp, vertical = 4.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (e.issuer.isNotBlank() && e.name.isNotBlank()) Text(e.name, style = MaterialTheme.typography.bodyMedium, color = CtrlColors.Muted, modifier = Modifier.padding(horizontal = 24.dp))
            Spacer(Modifier.height(8.dp))
            Column(Modifier.verticalScroll(rememberScrollState()).navigationBarsPadding().padding(bottom = 12.dp)) {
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
                if (canMove && visible.size > 1) {
                    GroupRow(stringResource(R.string.menu_reorder), stringResource(R.string.menu_reorder_subtitle), icon = Icons.Outlined.DragHandle, onClick = {
                        menuFor = null
                        working = visible
                        reorder = true
                    })
                }
                if (uses > 0 || (lastUsed[e.uuid] ?: 0L) > 0L) {
                    GroupRow(
                        stringResource(R.string.menu_reset_usage),
                        pluralStringResource(R.plurals.menu_reset_usage_subtitle, uses, uses),
                        icon = Icons.Outlined.RestartAlt,
                        onClick = {
                            menuFor = null
                            c.usage.reset(e.uuid)
                        },
                    )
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
                c.usage.reset(e.uuid)
                save { v -> v.copy(entries = v.entries.filter { it.uuid != e.uuid }) }
            },
        )
    }
}

/** A dismissible note above the list (clock not automatic, changes not backed up). */
@Composable
private fun Banner(text: String, icon: ImageVector, action: String, onAction: () -> Unit, onDismiss: () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = Gutter, vertical = 5.dp)
            .glass()
            .padding(horizontal = 14.dp, vertical = 10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, Modifier.size(22.dp), tint = CtrlColors.Warning)
            Spacer(Modifier.width(12.dp))
            Text(text, style = MaterialTheme.typography.bodyMedium, color = CtrlColors.Text, modifier = Modifier.weight(1f))
        }
        // Below each other when large text leaves no room side by side.
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.banner_dismiss), color = CtrlColors.Muted) }
            TextButton(onClick = onAction) { Text(action, color = CtrlColors.AccentText) }
        }
    }
}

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
        Text(label, style = MaterialTheme.typography.labelLarge, color = if (selected) PulseColors.TabInk else CtrlColors.Text, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/**
 * What [calc] gives, kept up to date from outside the composition: it is worked out again whenever state it reads
 * changes (the list's clock, five times a second), but whoever reads the result is only recomposed when the result
 * itself is different. (A derivedStateOf would give the same value, but makes Compose walk down to every reader on
 * each tick to find that nothing changed: with a list of codes that was most of the work of a frame.)
 */
@Composable
private fun <T> rememberFollowing(vararg keys: Any?, calc: () -> T): State<T> {
    val latest by rememberUpdatedState(calc)
    val state = remember(*keys) { mutableStateOf(calc()) }
    LaunchedEffect(state) { snapshotFlow { latest() }.collect { state.value = it } }
    return state
}

/** A code and its ring turn to the warning colour for this many last seconds. */
private const val WARN_SECONDS = 5L

/** One entry: picture, service, account, the code and its countdown ring (or the next-code button for HOTP). */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun EntryCard(
    entry: Entry,
    /** The time the card shows, read where it's needed (see the clock in [CodesScreen]); not a value, so a tick doesn't recompose the card. */
    now: () -> Long,
    paused: Boolean,
    settings: AppSettings,
    hidden: Boolean,
    dimmed: Boolean,
    highlighted: Boolean,
    onTap: () -> Unit,
    onDoubleTap: (() -> Unit)?,
    onLongPress: () -> Unit,
    onNextHotp: () -> Unit,
    dragHandle: (@Composable () -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val info = entry.info
    val timeBased = info.type.timeBased
    val clock by rememberUpdatedState(now)
    // Changes once per period (time-based) or with the counter: the only moment the code text is laid out again.
    val step by rememberFollowing(info) { if (timeBased) Otp.step(clock() / 1000, info.period) else info.counter }
    val code = remember(entry, step) { runCatching { Otp.code(info, Otp.stepStart(info, step)) }.getOrNull() }
    val next = if (settings.showNextCode && timeBased && !paused) remember(entry, step) { runCatching { Otp.code(info, Otp.stepStart(info, step + 1)) }.getOrNull() } else null
    // The code turns to the warning colour for its last five seconds: changes twice per period.
    val ending by rememberFollowing(info, paused) { timeBased && !paused && Otp.remaining(info, clock()).first <= WARN_SECONDS }
    val shown = when {
        code == null -> stringResource(R.string.code_unavailable)
        hidden -> {
            val dots = "•".repeat(code.length)
            if (settings.groupDigits && code.length >= 6) dots.substring(0, code.length / 2) + " " + dots.substring(code.length / 2) else dots
        }
        settings.groupDigits -> Arrange.grouped(code)
        else -> code
    }
    val description = stringResource(R.string.entry_description, entry.title, entry.name)
    Row(
        modifier
            .fillMaxWidth()
            .padding(horizontal = Gutter, vertical = 5.dp)
            .alpha(if (dimmed) 0.45f else 1f)
            .then(if (highlighted) Modifier.border(2.dp, CtrlColors.Accent, IslandShapes.Island) else Modifier)
            .glass()
            .combinedClickable(
                onClick = onTap,
                onDoubleClick = onDoubleTap,
                onLongClick = onLongPress,
            )
            .semantics { contentDescription = description }
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        EntryAvatar(entry, showIcon = settings.showIcons)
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
                color = if (ending) CtrlColors.Warning else CtrlColors.AccentText,
                // A code has to stay whole: with large text or eight digits it gets smaller before it's ever cut.
                maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis,
                autoSize = androidx.compose.foundation.text.TextAutoSize.StepBased(minFontSize = 16.sp, maxFontSize = 30.sp, stepSize = 1.sp),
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
        when {
            dragHandle != null -> dragHandle()
            paused -> Box(Modifier.size(40.dp), contentAlignment = Alignment.Center) {
                Icon(Icons.Outlined.Pause, stringResource(R.string.code_paused), tint = CtrlColors.AccentText)
            }
            timeBased -> CountdownRing(info, clock)
            else -> CtrlSquareButton(Icons.Outlined.Refresh, stringResource(R.string.code_next_hotp), onClick = onNextHotp, size = 40.dp)
        }
    }
}

/**
 * The seconds left and the ring around them. Both read the clock only while drawing: a tick costs a redraw of this
 * small layer and nothing else (nothing is composed or laid out again, in any card).
 */
@Composable
private fun CountdownRing(info: OtpInfo, now: () -> Long) {
    val track = CtrlColors.ProgressTrack
    val clock by rememberUpdatedState(now)
    val warning = CtrlColors.Warning
    val normal = CtrlColors.AccentText
    val measurer = androidx.compose.ui.text.rememberTextMeasurer(cacheSize = 2)
    val numberStyle = CtrlType.Status.copy(color = CtrlColors.Text)
    Box(Modifier.size(40.dp), contentAlignment = Alignment.Center) {
        // A layer of its own: when the arc moves, only this small layer is drawn again, not the card around it.
        Canvas(
            Modifier
                .size(36.dp)
                // For TalkBack and tests: the number as text, read when asked for.
                .semantics { text = androidx.compose.ui.text.AnnotatedString(Otp.remaining(info, clock()).first.toString()) }
                .graphicsLayer(),
        ) {
            val (left, fraction) = Otp.remaining(info, clock())
            val color = if (left <= WARN_SECONDS) warning else normal
            val stroke = 3.5.dp.toPx()
            val inset = stroke / 2
            val arcSize = Size(size.width - stroke, size.height - stroke)
            drawArc(track, 0f, 360f, false, topLeft = Offset(inset, inset), size = arcSize, style = Stroke(stroke))
            drawArc(color, -90f, 360f * fraction.coerceIn(0f, 1f), false, topLeft = Offset(inset, inset), size = arcSize, style = Stroke(stroke, cap = StrokeCap.Round))
            // The number, centred; with large text it shrinks to stay inside the ring.
            val number = measurer.measure(left.toString(), numberStyle, maxLines = 1, softWrap = false)
            val room = size.width - stroke * 2 - 4.dp.toPx()
            val fit = minOf(room / number.size.width, room / number.size.height, 1f)
            withTransform({
                translate((size.width - number.size.width * fit) / 2f, (size.height - number.size.height * fit) / 2f)
                scale(fit, fit, Offset.Zero)
            }) { drawText(number) }
        }
    }
}

/** The entry's own picture (PNG, JPEG or SVG, stored the way Aegis does), or its first letter on a coloured tile. */
@Composable
fun EntryAvatar(entry: Entry, size: Dp = 44.dp, showIcon: Boolean = true) {
    val icon = if (showIcon) entry.icon else null
    val bitmap by produceState<ImageBitmap?>(null, icon) {
        value = if (icon == null) null else withContext(Dispatchers.Default) { IconImages.decode(icon) }
    }
    val b = bitmap
    if (b != null) {
        Image(b, null, Modifier.size(size).clip(RoundedCornerShape(14.dp)), contentScale = ContentScale.Fit)
    } else {
        LetterTile(entry.title, size)
    }
}

/** The first letter of [title] on a tile coloured by the name. */
@Composable
fun LetterTile(title: String, size: Dp = 44.dp) {
    val letter = title.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "?"
    val hue = AVATAR_COLORS[Math.floorMod(title.lowercase().hashCode(), AVATAR_COLORS.size)]
    Box(Modifier.size(size).clip(RoundedCornerShape(14.dp)).background(hue.copy(alpha = 0.22f)), contentAlignment = Alignment.Center) {
        Text(letter, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = CtrlColors.Text)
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
