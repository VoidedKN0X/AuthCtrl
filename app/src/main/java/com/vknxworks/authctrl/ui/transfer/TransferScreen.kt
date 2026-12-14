package com.vknxworks.authctrl.ui.transfer

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.QrCode2
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vknxworks.authctrl.R
import com.vknxworks.authctrl.container
import com.vknxworks.authctrl.core.Migration
import com.vknxworks.authctrl.core.OtpUri
import com.vknxworks.authctrl.ui.components.CtrlSquareButton
import com.vknxworks.authctrl.ui.components.MessageView
import com.vknxworks.authctrl.ui.components.ScreenTopBar
import com.vknxworks.authctrl.ui.components.SectionLabel
import com.vknxworks.authctrl.ui.components.WarningCard
import com.vknxworks.authctrl.ui.lock.AppLock
import com.vknxworks.authctrl.ui.lock.ReauthDialog
import com.vknxworks.authctrl.ui.nav.LocalNavigator
import com.vknxworks.authctrl.ui.theme.CtrlColors
import com.vknxworks.authctrl.ui.theme.Gutter
import io.nayuki.qrcodegen.QrCode
import kotlinx.coroutines.launch
import kotlin.math.floor

/**
 * Entries as otpauth:// QR codes, one per page, to move them to another phone or app. Asks for the password
 * (or fingerprint) first, and keeps the screen out of screenshots and the recent apps view whatever the setting.
 */
@Composable
fun TransferScreen(uuids: String, google: Boolean = false) {
    val c = LocalContext.current.container
    val nav = LocalNavigator.current
    val content by c.vault.content.collectAsStateWithLifecycle()
    var confirmed by remember { mutableStateOf(false) }
    val wanted = remember(uuids) { uuids.split(',').filter { it.isNotBlank() }.toSet() }
    val entries = remember(content, wanted) { if (wanted.isEmpty()) content.entries else content.entries.filter { it.uuid in wanted } }

    Column(Modifier.fillMaxSize()) {
        val title = stringResource(if (google) R.string.google_export_title else R.string.transfer_title)
        ScreenTopBar(title)
        when {
            !confirmed -> ReauthDialog(title, onDismiss = { nav.back() }, onConfirmed = { confirmed = true })
            google -> {
                val links = remember(entries) { Migration.build(entries) }
                val skipped = entries.count { !Migration.exportable(it) }
                if (links.isEmpty()) MessageView(Icons.Outlined.QrCode2, stringResource(R.string.google_export_nothing))
                else GooglePager(links, skipped)
            }
            entries.isEmpty() -> MessageView(Icons.Outlined.QrCode2, stringResource(R.string.transfer_nothing))
            else -> TransferPager(entries)
        }
    }
}

@Composable
private fun TransferPager(entries: List<com.vknxworks.authctrl.core.Entry>) {
    // Secrets on screen: never in a screenshot or the recent apps view.
    DisposableEffect(Unit) {
        AppLock.secureScreens++
        onDispose { AppLock.secureScreens-- }
    }
    val pager = rememberPagerState { entries.size }
    val scope = rememberCoroutineScope()
    Column(Modifier.fillMaxSize().navigationBarsPadding(), horizontalAlignment = Alignment.CenterHorizontally) {
        WarningCard(stringResource(R.string.transfer_warning), Icons.Outlined.WarningAmber, Modifier.padding(horizontal = Gutter, vertical = 8.dp))
        HorizontalPager(pager, Modifier.weight(1f)) { page ->
            val e = entries[page]
            Column(
                Modifier.fillMaxSize().padding(horizontal = Gutter),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                QrImage(OtpUri.build(e), stringResource(R.string.transfer_qr_description, e.title), Modifier.widthIn(max = 360.dp).fillMaxWidth())
                Text(e.title, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 16.dp))
                if (e.issuer.isNotBlank() && e.name.isNotBlank()) Text(e.name, style = MaterialTheme.typography.bodyMedium, color = CtrlColors.Muted, textAlign = TextAlign.Center)
            }
        }
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            CtrlSquareButton(Icons.AutoMirrored.Outlined.ArrowBack, stringResource(R.string.transfer_previous), enabled = pager.currentPage > 0, onClick = {
                scope.launch { pager.animateScrollToPage(pager.currentPage - 1) }
            })
            SectionLabel(stringResource(R.string.transfer_page, pager.currentPage + 1, entries.size))
            CtrlSquareButton(Icons.AutoMirrored.Outlined.ArrowForward, stringResource(R.string.transfer_next), enabled = pager.currentPage < entries.size - 1, onClick = {
                scope.launch { pager.animateScrollToPage(pager.currentPage + 1) }
            })
        }
    }
}

/** Google Authenticator's transfer QR codes, 10 accounts per code, scanned one after the other. */
@Composable
private fun GooglePager(links: List<String>, skipped: Int) {
    DisposableEffect(Unit) {
        AppLock.secureScreens++
        onDispose { AppLock.secureScreens-- }
    }
    val pager = rememberPagerState { links.size }
    val scope = rememberCoroutineScope()
    Column(Modifier.fillMaxSize().navigationBarsPadding(), horizontalAlignment = Alignment.CenterHorizontally) {
        WarningCard(stringResource(R.string.transfer_warning), Icons.Outlined.WarningAmber, Modifier.padding(horizontal = Gutter, vertical = 8.dp))
        Text(
            stringResource(R.string.google_export_how) + if (skipped > 0) "\n" + pluralStringResource(R.plurals.google_export_skipped, skipped, skipped) else "",
            style = MaterialTheme.typography.bodyMedium,
            color = CtrlColors.Muted,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = Gutter),
        )
        HorizontalPager(pager, Modifier.weight(1f)) { page ->
            Column(
                Modifier.fillMaxSize().padding(horizontal = Gutter),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                QrImage(links[page], stringResource(R.string.google_export_qr_description, page + 1, links.size), Modifier.widthIn(max = 360.dp).fillMaxWidth())
            }
        }
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            CtrlSquareButton(Icons.AutoMirrored.Outlined.ArrowBack, stringResource(R.string.transfer_previous), enabled = pager.currentPage > 0, onClick = {
                scope.launch { pager.animateScrollToPage(pager.currentPage - 1) }
            })
            SectionLabel(stringResource(R.string.transfer_page, pager.currentPage + 1, links.size))
            CtrlSquareButton(Icons.AutoMirrored.Outlined.ArrowForward, stringResource(R.string.transfer_next), enabled = pager.currentPage < links.size - 1, onClick = {
                scope.launch { pager.animateScrollToPage(pager.currentPage + 1) }
            })
        }
    }
}

/** A QR code for [text], black on white whatever the theme, with a quiet zone so any camera can read it. */
@Composable
private fun QrImage(text: String, description: String, modifier: Modifier = Modifier) {
    val qr = remember(text) { runCatching { QrCode.encodeText(text, QrCode.Ecc.MEDIUM) }.getOrNull() }
    Box(
        modifier
            .aspectRatio(1f)
            .clip(RoundedCornerShape(24.dp))
            .background(Color.White)
            .padding(20.dp)
            .semantics { contentDescription = description },
    ) {
        if (qr != null) {
            Canvas(Modifier.fillMaxSize()) {
                val cell = floor(size.minDimension / qr.size)
                val origin = (size.minDimension - cell * qr.size) / 2f
                val square = Size(cell, cell)
                for (y in 0 until qr.size) {
                    for (x in 0 until qr.size) {
                        if (qr.getModule(x, y)) drawRect(Color.Black, topLeft = Offset(origin + x * cell, origin + y * cell), size = square)
                    }
                }
            }
        }
    }
}
