package com.vknxworks.authctrl.ui.icons

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vknxworks.authctrl.R
import com.vknxworks.authctrl.container
import com.vknxworks.authctrl.core.EntryIcon
import com.vknxworks.authctrl.core.IconPackFormat
import com.vknxworks.authctrl.data.icons.IconPackStore
import com.vknxworks.authctrl.ui.codes.LetterTile
import com.vknxworks.authctrl.ui.components.CtrlBottomSheet
import com.vknxworks.authctrl.ui.components.CtrlTextField
import com.vknxworks.authctrl.ui.components.FieldNote
import com.vknxworks.authctrl.ui.components.GroupRow
import com.vknxworks.authctrl.ui.components.SectionLabel
import com.vknxworks.authctrl.ui.lock.AppLock
import com.vknxworks.authctrl.ui.theme.CtrlColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Picking an account's picture: icons from the installed icon packs (suggested by the service name first, or
 * searched), a picture from the phone, or none (the letter tile).
 */
@Composable
fun IconPickerSheet(issuer: String, hasIcon: Boolean, onDismiss: () -> Unit, onPick: (EntryIcon?) -> Unit) {
    val context = LocalContext.current
    val c = context.container
    val scope = rememberCoroutineScope()
    val packs by c.iconPacks.packs.collectAsStateWithLifecycle()
    var query by remember { mutableStateOf(issuer.trim()) }
    val results = remember(packs, query) {
        val suggested = c.iconPacks.suggestions(query)
        val found = c.iconPacks.search(query)
        (suggested + found).distinctBy { it.first.pack.uuid + "/" + it.second.filename }.take(120)
    }

    val pickImage = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val icon = withContext(Dispatchers.IO) { IconImages.fromImage(context, uri) }
            if (icon == null) {
                Toast.makeText(context, context.getString(R.string.icon_image_failed), Toast.LENGTH_LONG).show()
            } else {
                onPick(icon)
            }
        }
    }

    CtrlBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = androidx.compose.material3.rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(Modifier.imePadding().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(bottom = 12.dp)) {
            Text(stringResource(R.string.icon_title), style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(horizontal = 24.dp, vertical = 4.dp))
            GroupRow(stringResource(R.string.icon_from_image), stringResource(R.string.icon_from_image_subtitle), icon = Icons.Outlined.Image, onClick = {
                AppLock.expectReturn()
                pickImage.launch(arrayOf("image/png", "image/jpeg", "image/webp"))
            })
            if (hasIcon) {
                GroupRow(stringResource(R.string.icon_remove), icon = Icons.Outlined.Delete, iconTint = CtrlColors.Error, titleColor = CtrlColors.Error, onClick = { onPick(null) })
            }
            if (packs.isEmpty()) {
                Box(Modifier.padding(horizontal = 24.dp, vertical = 8.dp)) { FieldNote(stringResource(R.string.icon_no_packs)) }
            } else {
                CtrlTextField(
                    value = query,
                    onValueChange = { query = it.take(60) },
                    placeholder = { Text(stringResource(R.string.icon_search)) },
                    leadingIcon = { Icon(Icons.Outlined.Search, null) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp),
                )
                if (results.isEmpty()) {
                    Box(Modifier.padding(horizontal = 24.dp, vertical = 8.dp)) { FieldNote(stringResource(R.string.icon_none_found)) }
                } else {
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(72.dp),
                        modifier = Modifier.fillMaxWidth().heightIn(max = 360.dp),
                        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(results, key = { it.first.pack.uuid + "/" + it.second.filename }) { (installed, icon) ->
                            PackIconCell(installed, icon) {
                                scope.launch {
                                    val e = withContext(Dispatchers.IO) { c.iconPacks.entryIcon(installed, icon) }
                                    if (e == null) Toast.makeText(context, context.getString(R.string.icon_image_failed), Toast.LENGTH_LONG).show()
                                    else onPick(e)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PackIconCell(installed: IconPackStore.Installed, icon: IconPackFormat.PackIcon, onClick: () -> Unit) {
    val bitmap by produceState<ImageBitmap?>(null, installed.dir, icon.filename) {
        value = withContext(Dispatchers.IO) {
            val f = IconPackFormat.iconFile(installed.dir, icon) ?: return@withContext null
            IconImages.decodeFile(f, icon.mime ?: return@withContext null)
        }
    }
    Column(
        Modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .semantics { contentDescription = icon.name }
            .padding(4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        val b = bitmap
        if (b != null) {
            Image(b, null, Modifier.size(48.dp).clip(RoundedCornerShape(12.dp)), contentScale = ContentScale.Fit)
        } else {
            LetterTile(icon.name, 48.dp)
        }
        SectionLabel(icon.name, modifier = Modifier.padding(top = 2.dp))
    }
}
