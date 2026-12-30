package com.vknxworks.authctrl.ui.icons

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ImageDecoder
import android.net.Uri
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.caverock.androidsvg.SVG
import com.vknxworks.authctrl.core.B64
import com.vknxworks.authctrl.core.EntryIcon
import com.vknxworks.authctrl.core.EntryIcons
import com.vknxworks.authctrl.core.IconPackFormat
import com.vknxworks.authctrl.core.PlainSvg
import com.vknxworks.authctrl.core.SvgSafety
import java.io.ByteArrayOutputStream
import java.io.File

/**
 * Turns account pictures and icon pack files into bitmaps: PNG and JPEG with Android's decoder, SVG with
 * AndroidSVG (Apache-2.0, no network, no scripts) after [SvgSafety] has passed the file. Results are kept in a
 * small memory cache, emptied when AuthCtrl locks.
 */
object IconImages {
    private const val SIZE_PX = 144
    private val cache = object : LruCache<String, ImageBitmap>(4 * 1024 * 1024) {
        override fun sizeOf(key: String, value: ImageBitmap): Int = value.width * value.height * 4
    }

    fun clear() = cache.evictAll()

    /** An account's picture, or null when it can't be shown (letter tile instead). Call off the main thread. */
    fun decode(icon: EntryIcon): ImageBitmap? {
        val key = "e:" + (icon.hash ?: icon.data.hashCode().toString())
        cache.get(key)?.let { return it }
        val bytes = runCatching { B64.decode(icon.data) }.getOrNull() ?: return null
        // Aegis treats a picture without a MIME type as JPEG.
        val bmp = decodeBytes(bytes, icon.mime?.lowercase() ?: IconPackFormat.MIME_JPEG) ?: return null
        cache.put(key, bmp)
        return bmp
    }

    /** An icon file of an installed pack. Call off the main thread. */
    fun decodeFile(file: File, mime: String): ImageBitmap? {
        val key = "f:" + file.path
        cache.get(key)?.let { return it }
        val bytes = runCatching { file.inputStream().use { IconPackFormat.readLimited(it, IconPackFormat.MAX_ICON_BYTES.toLong()) } }.getOrNull() ?: return null
        val bmp = decodeBytes(bytes, mime) ?: return null
        cache.put(key, bmp)
        return bmp
    }

    private fun decodeBytes(bytes: ByteArray, mime: String): ImageBitmap? = runCatching {
        when (mime) {
            IconPackFormat.MIME_SVG -> renderSvg(bytes)
            IconPackFormat.MIME_PNG, IconPackFormat.MIME_JPEG -> {
                val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
                if (opts.outWidth <= 0 || opts.outHeight <= 0 || opts.outWidth > 8192 || opts.outHeight > 8192) return@runCatching null
                var sample = 1
                while (opts.outWidth / (sample * 2) >= SIZE_PX && opts.outHeight / (sample * 2) >= SIZE_PX) sample *= 2
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })?.asImageBitmap()
            }
            else -> null
        }
    }.getOrNull()

    private fun renderSvg(bytes: ByteArray): ImageBitmap? {
        // (Not enough on its own: a few kilobytes can be made so that drawing them never ends.)
        if (!SvgSafety.isSafe(bytes) || !PlainSvg.isPlain(bytes)) return null
        val svg = SVG.getFromString(String(bytes, Charsets.UTF_8))
        if (svg.documentViewBox == null && svg.documentWidth > 0 && svg.documentHeight > 0) {
            svg.setDocumentViewBox(0f, 0f, svg.documentWidth, svg.documentHeight)
        }
        svg.setDocumentWidth("100%")
        svg.setDocumentHeight("100%")
        val bmp = Bitmap.createBitmap(SIZE_PX, SIZE_PX, Bitmap.Config.ARGB_8888)
        svg.renderToCanvas(Canvas(bmp))
        return bmp.asImageBitmap()
    }

    /**
     * A picture from the phone (a file the person picked) as an account picture: at most 512 by 512 pixels like
     * Aegis, PNG for PNG files and JPEG otherwise. Call off the main thread.
     */
    fun fromImage(context: Context, uri: Uri): EntryIcon? = runCatching {
        val type = context.contentResolver.getType(uri)?.lowercase()
        val source = ImageDecoder.createSource(context.contentResolver, uri)
        val bitmap = ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            val longest = maxOf(info.size.width, info.size.height)
            if (longest > MAX_DIMENS) {
                val scale = MAX_DIMENS.toFloat() / longest
                decoder.setTargetSize((info.size.width * scale).toInt().coerceAtLeast(1), (info.size.height * scale).toInt().coerceAtLeast(1))
            }
        }
        val png = type == IconPackFormat.MIME_PNG || type == "image/webp" || type == "image/gif"
        val out = ByteArrayOutputStream()
        if (png) bitmap.compress(Bitmap.CompressFormat.PNG, 100, out) else bitmap.compress(Bitmap.CompressFormat.JPEG, 90, out)
        EntryIcons.of(out.toByteArray(), if (png) IconPackFormat.MIME_PNG else IconPackFormat.MIME_JPEG)
    }.getOrNull()

    private const val MAX_DIMENS = 512
}
