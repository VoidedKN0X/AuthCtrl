package com.vknxworks.authctrl.ui.add

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import android.util.Size
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FileOpen
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.QrCodeScanner
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.vknxworks.authctrl.R
import com.vknxworks.authctrl.container
import com.vknxworks.authctrl.core.ImportFormat
import com.vknxworks.authctrl.core.ImportResult
import com.vknxworks.authctrl.core.ImportStep
import com.vknxworks.authctrl.core.Importers
import com.vknxworks.authctrl.core.Migration
import com.vknxworks.authctrl.core.OtpUri
import com.vknxworks.authctrl.core.WrongPassword
import com.vknxworks.authctrl.ui.components.CtrlAlertDialog
import com.vknxworks.authctrl.ui.components.CtrlBottomSheet
import com.vknxworks.authctrl.ui.components.CtrlButton
import com.vknxworks.authctrl.ui.components.GroupRow
import com.vknxworks.authctrl.ui.lock.AppLock
import com.vknxworks.authctrl.ui.lock.PasswordField
import com.vknxworks.authctrl.ui.nav.EditRoute
import com.vknxworks.authctrl.ui.nav.ImportPreviewRoute
import com.vknxworks.authctrl.ui.nav.LocalNavigator
import com.vknxworks.authctrl.ui.nav.Navigator
import com.vknxworks.authctrl.ui.theme.CtrlColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import zxingcpp.BarcodeReader

/**
 * What a scanned QR code or an opened link holds: one otpauth:// entry goes to the edit screen to be checked
 * and saved; a Google Authenticator transfer goes to the import preview.
 */
fun openFound(context: Context, nav: Navigator, text: String) {
    val c = context.container
    try {
        when {
            OtpUri.isMigrationUri(text) -> {
                val batch = Migration.parse(text)
                c.pendingImport = ImportResult(ImportFormat.GOOGLE, batch.entries)
                nav.navigate(ImportPreviewRoute)
                if (batch.size > 1) {
                    Toast.makeText(context, context.getString(R.string.scan_google_batch, batch.index + 1, batch.size), Toast.LENGTH_LONG).show()
                }
            }
            OtpUri.isOtpUri(text) -> {
                c.draft = OtpUri.parse(text)
                nav.navigate(EditRoute())
            }
            else -> Toast.makeText(context, context.getString(R.string.scan_not_otp), Toast.LENGTH_LONG).show()
        }
    } catch (e: Exception) {
        Toast.makeText(context, context.getString(R.string.scan_bad_link, com.vknxworks.authctrl.core.problemText(e)), Toast.LENGTH_LONG).show()
    }
}

/** The "add" sheet: scan, picture, type in, or import a file. */
@Composable
fun AddSheet(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val nav = LocalNavigator.current
    var scanning by remember { mutableStateOf(false) }
    val pickImage = rememberImageScan { text -> openFound(context, nav, text) }
    val importFile = rememberFileImport()
    CtrlBottomSheet(onDismissRequest = onDismiss) {
        Text(stringResource(R.string.add_title), style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp))
        Column(Modifier.verticalScroll(rememberScrollState()).navigationBarsPadding().padding(bottom = 16.dp)) {
            GroupRow(stringResource(R.string.add_scan), stringResource(R.string.add_scan_subtitle), icon = Icons.Outlined.QrCodeScanner, onClick = { scanning = true })
            GroupRow(stringResource(R.string.add_image), stringResource(R.string.add_image_subtitle), icon = Icons.Outlined.Image, onClick = { pickImage() })
            GroupRow(stringResource(R.string.add_manual), stringResource(R.string.add_manual_subtitle), icon = Icons.Outlined.Edit, onClick = {
                context.container.draft = null
                onDismiss()
                nav.navigate(EditRoute())
            })
            GroupRow(stringResource(R.string.add_file), stringResource(R.string.add_file_subtitle), icon = Icons.Outlined.FileOpen, onClick = { importFile() })
        }
    }
    if (scanning) {
        QrScanDialog(
            onResult = { text ->
                scanning = false
                onDismiss()
                openFound(context, nav, text)
            },
            onDismiss = { scanning = false },
        )
    }
}

/** Full-screen camera that reads one QR code with the open-source zxing-cpp decoder, on the phone. */
@Composable
fun QrScanDialog(onResult: (String) -> Unit, onDismiss: () -> Unit) {
    val context = LocalContext.current
    var granted by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED)
    }
    var denied by remember { mutableStateOf(false) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        granted = ok
        denied = !ok
    }
    LaunchedEffect(Unit) {
        if (!granted) {
            AppLock.expectReturn()
            ask.launch(Manifest.permission.CAMERA)
        }
    }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            if (granted) QrCamera(Modifier.fillMaxSize(), onResult)
            Column(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth().safeDrawingPadding().padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Text(
                    stringResource(if (denied) R.string.scan_no_camera else R.string.scan_prompt),
                    color = Color.White,
                    style = MaterialTheme.typography.bodyLarge,
                    textAlign = TextAlign.Center,
                )
                CtrlButton(stringResource(R.string.cancel), onClick = onDismiss)
            }
        }
    }
}

@Composable
private fun QrCamera(modifier: Modifier, onCode: (String) -> Unit) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val callback = rememberUpdatedState(onCode)
    val previewView = remember { PreviewView(context).apply { scaleType = PreviewView.ScaleType.FILL_CENTER } }

    DisposableEffect(lifecycleOwner) {
        val executor = Executors.newSingleThreadExecutor()
        val providerFuture = ProcessCameraProvider.getInstance(context)
        var provider: ProcessCameraProvider? = null
        val reader = BarcodeReader(BarcodeReader.Options(formats = setOf(BarcodeReader.Format.QR_CODE), tryHarder = true))
        val done = AtomicBoolean(false)
        // Closed before the camera was ready: never bind it afterwards.
        val disposed = AtomicBoolean(false)
        providerFuture.addListener({
            if (disposed.get()) return@addListener
            val p = runCatching { providerFuture.get() }.getOrNull() ?: return@addListener
            provider = p
            val preview = Preview.Builder().build().also { it.setSurfaceProvider(previewView.surfaceProvider) }
            val analysis = ImageAnalysis.Builder()
                .setResolutionSelector(
                    ResolutionSelector.Builder()
                        .setResolutionStrategy(ResolutionStrategy(Size(1280, 720), ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER))
                        .build(),
                )
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                .build()
            analysis.setAnalyzer(executor) { image ->
                if (disposed.get()) { image.close(); return@setAnalyzer }
                val text = try {
                    reader.read(image).firstNotNullOfOrNull { r -> r.text?.takeIf { it.isNotEmpty() } }
                } catch (e: Exception) {
                    null
                }
                image.close()
                if (text != null && done.compareAndSet(false, true)) {
                    ContextCompat.getMainExecutor(context).execute { callback.value(text) }
                }
            }
            runCatching {
                p.unbindAll()
                p.bindToLifecycle(lifecycleOwner, CameraSelector.DEFAULT_BACK_CAMERA, preview, analysis)
            }
        }, ContextCompat.getMainExecutor(context))
        onDispose {
            disposed.set(true)
            runCatching { provider?.unbindAll() }
            executor.shutdown()
        }
    }
    AndroidView(factory = { previewView }, modifier = modifier)
}

/** Picks a picture (a screenshot of a QR code) and reads the QR code in it. Returns the function that starts it. */
@Composable
fun rememberImageScan(onText: (String) -> Unit): () -> Unit {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val onTextNow = rememberUpdatedState(onText)
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val text = withContext(Dispatchers.IO) { runCatching { readQrFromImage(context, uri) }.getOrNull() }
            if (text == null) Toast.makeText(context, context.getString(R.string.scan_image_none), Toast.LENGTH_LONG).show()
            else onTextNow.value(text)
        }
    }
    return {
        AppLock.expectReturn()
        launcher.launch(arrayOf("image/*"))
    }
}

private fun readQrFromImage(context: Context, uri: Uri): String? {
    val source = ImageDecoder.createSource(context.contentResolver, uri)
    val bitmap = ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
        decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        val longest = maxOf(info.size.width, info.size.height)
        if (longest > MAX_IMAGE) {
            val scale = MAX_IMAGE.toFloat() / longest
            decoder.setTargetSize((info.size.width * scale).toInt().coerceAtLeast(1), (info.size.height * scale).toInt().coerceAtLeast(1))
        }
    }
    val argb = if (bitmap.config == Bitmap.Config.ARGB_8888) bitmap else bitmap.copy(Bitmap.Config.ARGB_8888, false)
    val reader = BarcodeReader(
        BarcodeReader.Options(formats = setOf(BarcodeReader.Format.QR_CODE), tryHarder = true, tryRotate = true, tryInvert = true, tryDownscale = true),
    )
    return reader.read(argb).firstNotNullOfOrNull { r -> r.text?.takeIf { it.isNotEmpty() } }
}

private const val MAX_IMAGE = 2400
private const val MAX_FILE = 16L * 1024 * 1024

/**
 * Picks an export file of another app (or of AuthCtrl) and reads it; encrypted files ask for their password.
 * What it finds goes to the import preview. Returns the function that starts it.
 */
@Composable
fun rememberFileImport(): () -> Unit {
    val context = LocalContext.current
    val c = context.container
    val nav = LocalNavigator.current
    val scope = rememberCoroutineScope()
    var needs by remember { mutableStateOf<ImportStep.NeedsPassword?>(null) }
    var busy by remember { mutableStateOf(false) }

    fun found(result: ImportResult) {
        if (result.entries.isEmpty() && result.errors.isEmpty()) {
            Toast.makeText(context, context.getString(R.string.import_empty), Toast.LENGTH_LONG).show()
            return
        }
        c.pendingImport = result
        nav.navigate(ImportPreviewRoute)
    }

    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val step = withContext(Dispatchers.IO) {
                runCatching {
                    val bytes = context.contentResolver.openInputStream(uri)?.use { input ->
                        val buf = java.io.ByteArrayOutputStream()
                        val chunk = ByteArray(64 * 1024)
                        while (true) {
                            val n = input.read(chunk)
                            if (n < 0) break
                            buf.write(chunk, 0, n)
                            if (buf.size() > MAX_FILE) throw IllegalArgumentException("too big")
                        }
                        buf.toByteArray()
                    } ?: throw IllegalArgumentException("unreadable")
                    Importers.read(bytes)
                }
            }
            step.onSuccess { s ->
                when (s) {
                    is ImportStep.Done -> found(s.result)
                    is ImportStep.NeedsPassword -> needs = s
                }
            }.onFailure {
                Toast.makeText(context, context.getString(R.string.import_unsupported), Toast.LENGTH_LONG).show()
            }
        }
    }

    needs?.let { step ->
        var password by remember(step) { mutableStateOf("") }
        var wrong by remember(step) { mutableStateOf(false) }
        fun go() {
            if (busy || password.isEmpty()) return
            busy = true
            val chars = password.toCharArray()
            scope.launch {
                val r = withContext(Dispatchers.Default) { runCatching { step.decrypt(chars) } }
                chars.fill(' ')
                busy = false
                r.onSuccess { needs = null; found(it) }.onFailure { e ->
                    if (e is WrongPassword) wrong = true
                    else { needs = null; Toast.makeText(context, context.getString(R.string.import_unsupported), Toast.LENGTH_LONG).show() }
                }
            }
        }
        CtrlAlertDialog(
            onDismissRequest = { if (!busy) needs = null },
            title = { Text(stringResource(R.string.import_password_title), style = MaterialTheme.typography.titleLarge) },
            scrolls = true,
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(stringResource(R.string.import_password_body, formatName(context, step.format)), style = MaterialTheme.typography.bodyMedium)
                    PasswordField(password, { password = it; wrong = false }, stringResource(R.string.import_password), enabled = !busy, onDone = ::go)
                    if (wrong) Text(stringResource(R.string.import_wrong_password), color = CtrlColors.Error, style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = {
                TextButton(onClick = ::go, enabled = !busy && password.isNotEmpty()) {
                    if (busy) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp) else Text(stringResource(R.string.import_open))
                }
            },
            dismissButton = { TextButton(onClick = { needs = null }, enabled = !busy) { Text(stringResource(R.string.cancel), color = CtrlColors.Text) } },
        )
    }

    return {
        AppLock.expectReturn()
        launcher.launch(arrayOf("*/*"))
    }
}

fun formatName(context: Context, format: ImportFormat): String = context.getString(
    when (format) {
        ImportFormat.AEGIS -> R.string.format_aegis
        ImportFormat.TWOFAS -> R.string.format_twofas
        ImportFormat.ANDOTP -> R.string.format_andotp
        ImportFormat.GOOGLE -> R.string.format_google
        ImportFormat.URI_LIST -> R.string.format_links
        ImportFormat.FREEOTP -> R.string.format_freeotp
        ImportFormat.FREEOTP_PLUS -> R.string.format_freeotp_plus
        ImportFormat.BITWARDEN -> R.string.format_bitwarden
        ImportFormat.PROTON -> R.string.format_proton
        ImportFormat.STRATUM -> R.string.format_stratum
        ImportFormat.ENTE -> R.string.format_ente
    },
)
