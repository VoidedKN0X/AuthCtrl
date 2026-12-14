package com.vknxworks.authctrl.data.icons

import android.content.Context
import android.net.Uri
import com.vknxworks.authctrl.core.EntryIcon
import com.vknxworks.authctrl.core.EntryIcons
import com.vknxworks.authctrl.core.IconPackFormat
import com.vknxworks.authctrl.core.newUuid
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Icon packs installed in AuthCtrl (Aegis's icon pack ZIP format), unpacked into the app's private storage at
 * `files/icons/<pack uuid>/<version>/`. A picture picked from a pack is copied into the account itself (as Aegis
 * does), so removing a pack never changes accounts that already have a picture.
 */
class IconPackStore(context: Context) {
    private val appContext = context.applicationContext
    private val baseDir = File(appContext.filesDir, "icons")
    private val lock = Mutex()

    class Installed(val pack: IconPackFormat.Pack, val dir: File)

    private val _packs = MutableStateFlow<List<Installed>>(emptyList())
    val packs: StateFlow<List<Installed>> = _packs

    /** Reads the installed packs (call once at start, off the main thread). */
    suspend fun load() = withContext(Dispatchers.IO) {
        lock.withLock { _packs.value = IconPackFormat.installed(baseDir).map { Installed(it.first, it.second) } }
    }

    /** Installs the pack in [uri]. Throws with a reason when it can't be used. */
    suspend fun install(uri: Uri): IconPackFormat.Pack = withContext(Dispatchers.IO) {
        lock.withLock {
            val tmp = File(appContext.cacheDir, "iconpack-${newUuid()}.zip")
            try {
                appContext.contentResolver.openInputStream(uri)?.use { input ->
                    tmp.outputStream().use { out ->
                        val buf = ByteArray(64 * 1024)
                        var total = 0L
                        while (true) {
                            val n = input.read(buf)
                            if (n < 0) break
                            total += n
                            if (total > IconPackFormat.MAX_ZIP_BYTES) throw com.vknxworks.authctrl.core.FormatException("The icon pack is too big")
                            out.write(buf, 0, n)
                        }
                    }
                } ?: throw java.io.IOException("Can't read the file")
                val (pack, _) = IconPackFormat.install(tmp, baseDir)
                _packs.value = IconPackFormat.installed(baseDir).map { Installed(it.first, it.second) }
                pack
            } finally {
                tmp.delete()
            }
        }
    }

    suspend fun remove(uuid: String) = withContext(Dispatchers.IO) {
        lock.withLock {
            val dir = File(baseDir, uuid)
            if (dir.canonicalPath.startsWith(baseDir.canonicalPath + File.separator)) dir.deleteRecursively()
            _packs.value = IconPackFormat.installed(baseDir).map { Installed(it.first, it.second) }
        }
    }

    /** Icons suggested for [issuer] in every installed pack, best first (Aegis's matching rule). */
    fun suggestions(issuer: String): List<Pair<Installed, IconPackFormat.PackIcon>> =
        _packs.value.flatMap { p -> IconPackFormat.suggest(p.pack.icons, issuer).map { p to it } }

    /** Icons whose name contains [query], at most [limit]. */
    fun search(query: String, limit: Int = 90): List<Pair<Installed, IconPackFormat.PackIcon>> {
        val q = query.trim()
        if (q.isEmpty()) return emptyList()
        val out = ArrayList<Pair<Installed, IconPackFormat.PackIcon>>()
        for (p in _packs.value) for (icon in p.pack.icons) {
            if (icon.name.contains(q, ignoreCase = true) || icon.issuers.any { it.contains(q, ignoreCase = true) }) {
                out += p to icon
                if (out.size >= limit) return out
            }
        }
        return out
    }

    /** The picture for an account from [icon] (its bytes as they are in the pack, as Aegis stores them). */
    fun entryIcon(installed: Installed, icon: IconPackFormat.PackIcon): EntryIcon? {
        val file = IconPackFormat.iconFile(installed.dir, icon) ?: return null
        val mime = icon.mime ?: return null
        val bytes = runCatching { file.inputStream().use { IconPackFormat.readLimited(it, IconPackFormat.MAX_ICON_BYTES.toLong()) } }.getOrNull() ?: return null
        if (!IconPackFormat.looksLike(mime, bytes)) return null
        return EntryIcons.of(bytes, mime)
    }

    /** The best suggestion for [issuer], or null. */
    fun firstSuggestion(issuer: String): EntryIcon? =
        suggestions(issuer).firstNotNullOfOrNull { (p, icon) -> entryIcon(p, icon) }
}
