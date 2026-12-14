/*
 * The icon pack format, the suggestion rule (IconPack.getSuggestedIcons) and the icon hash (VaultEntryIcon)
 * follow Aegis Authenticator's code (https://github.com/beemdevelopment/Aegis, app/src/main/java/com/
 * beemdevelopment/aegis/icons and vault/VaultEntryIcon.java, Copyright (C) Beem Development, GPL-3.0).
 * AuthCtrl is GPL-3.0 too.
 */
package com.vknxworks.authctrl.core

import java.io.File
import java.security.MessageDigest
import java.util.zip.ZipFile

/**
 * Icon packs in Aegis's format (a ZIP file with `pack.json` in its root and SVG, PNG or JPEG icons), and the
 * pictures stored with entries the way Aegis stores them (`icon`, `icon_mime`, `icon_hash`), so a vault with
 * icons still opens in Aegis. The matching rule for suggestions is Aegis's (IconPack.getSuggestedIcons).
 *
 * Packs come from files people download, so everything is checked: limits on sizes and counts, no paths
 * outside the pack's folder, only the files `pack.json` lists, and SVG files without scripts or external links.
 */
object IconPackFormat {
    const val MIME_SVG = "image/svg+xml"
    const val MIME_PNG = "image/png"
    const val MIME_JPEG = "image/jpeg"

    const val MAX_ZIP_BYTES = 64L * 1024 * 1024
    const val MAX_ZIP_ENTRIES = 20_000
    const val MAX_ICONS = 10_000
    const val MAX_ICON_BYTES = 512 * 1024
    const val MAX_TOTAL_BYTES = 128L * 1024 * 1024
    const val MAX_DEFINITION_BYTES = 8 * 1024 * 1024

    data class PackIcon(val filename: String, val name: String, val category: String?, val issuers: List<String>) {
        val mime: String? get() = mimeOf(filename)
    }

    data class Pack(val uuid: String, val name: String, val version: Int, val icons: List<PackIcon>)

    private val UUID_RE = Regex("^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$")

    fun mimeOf(filename: String): String? = when (filename.substringAfterLast('.', "").lowercase()) {
        "svg" -> MIME_SVG
        "png" -> MIME_PNG
        "jpg", "jpeg" -> MIME_JPEG
        else -> null
    }

    /** A relative path inside the pack: no "..", no absolute path, no backslashes or odd characters. */
    fun safePath(path: String): Boolean {
        if (path.isEmpty() || path.length > 300) return false
        if (path.startsWith("/") || path.contains('\\') || path.contains(':') || path.contains('\u0000')) return false
        val parts = path.split('/')
        return parts.none { it.isEmpty() || it == "." || it == ".." } && path.none { it < ' ' }
    }

    /** Reads `pack.json`. Icons with an unsafe path or an unsupported type are left out. */
    fun parseDefinition(text: String): Pack {
        val o = Json.parseObject(text)
        val uuid = o.str("uuid").trim()
        if (!UUID_RE.matches(uuid)) throw FormatException("The icon pack has no valid UUID")
        val name = o.str("name").trim().take(80)
        val version = o.int("version")
        if (version < 0) throw FormatException("The icon pack's version is negative")
        val items = o.arr("icons").items
        if (items.size > MAX_ICONS) throw FormatException("The icon pack has too many icons")
        val icons = items.mapNotNull { item ->
            val i = item as? JObj ?: return@mapNotNull null
            val file = i.optStr("filename") ?: return@mapNotNull null
            if (!safePath(file) || mimeOf(file) == null) return@mapNotNull null
            val iconName = i.optStr("name")?.takeIf { it.isNotBlank() } ?: file.substringAfterLast('/').substringBeforeLast('.')
            val issuers = i.optArr("issuer")?.items?.mapNotNull { (it as? JStr)?.value?.takeIf { s -> s.isNotBlank() } }.orEmpty()
            PackIcon(file, iconName.take(80), i.optStr("category"), issuers)
        }
        return Pack(uuid.lowercase(), name, version, icons)
    }

    /**
     * Icons suggested for [issuer], Aegis's way: an icon whose issuer list has an entry containing the entry's
     * issuer comes first; one whose issuer is contained in the entry's issuer ("inverse" match) comes last.
     */
    fun suggest(icons: List<PackIcon>, issuer: String): List<PackIcon> {
        val q = issuer.trim().lowercase()
        if (q.isEmpty()) return emptyList()
        val normal = ArrayList<PackIcon>()
        val inverse = ArrayList<PackIcon>()
        for (icon in icons) {
            var inv = false
            var hit = false
            for (s in icon.issuers) {
                val l = s.lowercase()
                if (l.contains(q)) { hit = true; break }
                if (q.contains(l)) inv = true
            }
            when {
                hit -> normal.add(0, icon)
                inv -> inverse += icon
            }
        }
        return normal + inverse
    }

    /**
     * Unpacks the pack in [zip] into a new folder under [baseDir] (`<uuid>/<version>`), replacing an installed copy
     * of the same pack. Only the files `pack.json` lists are written, each checked. Returns the pack and its folder.
     */
    fun install(zip: File, baseDir: File): Pair<Pack, File> {
        if (zip.length() > MAX_ZIP_BYTES) throw FormatException("The icon pack is too big")
        baseDir.mkdirs()
        ZipFile(zip).use { z ->
            if (z.size() > MAX_ZIP_ENTRIES) throw FormatException("The icon pack has too many files")
            val defEntry = z.getEntry("pack.json") ?: throw FormatException("This isn't an icon pack (no pack.json)")
            val defBytes = z.getInputStream(defEntry).use { readLimited(it, MAX_DEFINITION_BYTES.toLong()) }
            val pack = parseDefinition(String(defBytes, Charsets.UTF_8))
            if (pack.icons.isEmpty()) throw FormatException("The icon pack has no icons")
            val tmp = File(baseDir, ".install-" + newUuid())
            tmp.mkdirs()
            try {
                val root = tmp.canonicalPath + File.separator
                var total = 0L
                val kept = ArrayList<PackIcon>()
                for (icon in pack.icons) {
                    val entry = z.getEntry(icon.filename) ?: continue
                    if (entry.isDirectory) continue
                    val bytes = runCatching { z.getInputStream(entry).use { readLimited(it, MAX_ICON_BYTES.toLong()) } }.getOrNull() ?: continue
                    total += bytes.size
                    if (total > MAX_TOTAL_BYTES) throw FormatException("The icon pack is too big")
                    if (!looksLike(icon.mime!!, bytes)) continue
                    val dest = File(tmp, icon.filename)
                    if (!dest.canonicalPath.startsWith(root)) continue
                    dest.parentFile?.mkdirs()
                    dest.writeBytes(bytes)
                    kept += icon
                }
                if (kept.isEmpty()) throw FormatException("None of the icon pack's icons could be read")
                val final = pack.copy(icons = kept)
                File(tmp, "pack.json").writeText(writeDefinition(final), Charsets.UTF_8)
                val packDir = File(baseDir, pack.uuid)
                val target = File(packDir, pack.version.toString())
                if (!packDir.canonicalPath.startsWith(baseDir.canonicalPath + File.separator)) throw FormatException("Bad icon pack UUID")
                packDir.deleteRecursively()
                packDir.mkdirs()
                if (!tmp.renameTo(target)) throw java.io.IOException("Couldn't install the icon pack")
                return final to target
            } finally {
                if (tmp.exists()) tmp.deleteRecursively()
            }
        }
    }

    /** The installed packs under [baseDir] (the newest version of each). Damaged folders are skipped. */
    fun installed(baseDir: File): List<Pair<Pack, File>> {
        val out = ArrayList<Pair<Pack, File>>()
        for (dir in baseDir.listFiles().orEmpty()) {
            if (!dir.isDirectory || !UUID_RE.matches(dir.name)) continue
            val versionDir = dir.listFiles().orEmpty().filter { it.isDirectory && it.name.toIntOrNull() != null }.maxByOrNull { it.name.toInt() } ?: continue
            val pack = runCatching { parseDefinition(File(versionDir, "pack.json").readText(Charsets.UTF_8)) }.getOrNull() ?: continue
            if (pack.uuid != dir.name.lowercase() || pack.version.toString() != versionDir.name) continue
            out += pack to versionDir
        }
        return out.sortedBy { it.first.name.lowercase() }
    }

    /** The file of [icon] in an installed pack's folder, or null when it's missing or outside the folder. */
    fun iconFile(packDir: File, icon: PackIcon): File? {
        if (!safePath(icon.filename)) return null
        val f = File(packDir, icon.filename)
        if (!f.canonicalPath.startsWith(packDir.canonicalPath + File.separator) || !f.isFile) return null
        return f
    }

    private fun writeDefinition(p: Pack): String = Json.write(
        jsonObject(
            "uuid" to p.uuid,
            "name" to p.name,
            "version" to p.version,
            "icons" to p.icons.map { jsonObject("name" to it.name, "filename" to it.filename, "category" to it.category, "issuer" to it.issuers) },
        ),
    )

    /** Whether [bytes] are what [mime] says: PNG/JPEG magic numbers, or an SVG that passes [SvgSafety]. */
    fun looksLike(mime: String, bytes: ByteArray): Boolean = when (mime) {
        MIME_PNG -> bytes.size > 8 && bytes[0] == 0x89.toByte() && bytes[1] == 'P'.code.toByte() && bytes[2] == 'N'.code.toByte() && bytes[3] == 'G'.code.toByte()
        MIME_JPEG -> bytes.size > 3 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xD8.toByte()
        MIME_SVG -> SvgSafety.isSafe(bytes)
        else -> false
    }

    /** Reads at most [max] bytes; more is an error (a ZIP entry's declared size can't be trusted). */
    fun readLimited(input: java.io.InputStream, max: Long): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        val buf = ByteArray(16 * 1024)
        var total = 0L
        while (true) {
            val n = input.read(buf)
            if (n < 0) break
            total += n
            if (total > max) throw FormatException("A file in the icon pack is too big")
            out.write(buf, 0, n)
        }
        return out.toByteArray()
    }
}

/**
 * A strict check of SVG icons before they're drawn: SVG is XML that can point at other files, run scripts in
 * browsers or expand entities. AuthCtrl's renderer runs no scripts and the app can't go online, but an icon with
 * any of these is refused anyway: DOCTYPE or ENTITY declarations, script, foreignObject, event handler
 * attributes, links (`href`) that aren't to a part of the same file (`#id`), `url(...)` that isn't `#id`, CSS
 * `@import`, and anything bigger than [IconPackFormat.MAX_ICON_BYTES].
 */
object SvgSafety {
    private val hrefRe = Regex("(?:xlink:)?href\\s*=\\s*([\"'])(.*?)\\1", RegexOption.IGNORE_CASE)
    private val urlRe = Regex("url\\(\\s*([\"']?)(.*?)\\1\\s*\\)", RegexOption.IGNORE_CASE)
    private val eventRe = Regex("\\son[a-z]+\\s*=", RegexOption.IGNORE_CASE)

    fun isSafe(bytes: ByteArray): Boolean {
        if (bytes.size > IconPackFormat.MAX_ICON_BYTES) return false
        val text = String(bytes, Charsets.UTF_8)
        val lower = text.lowercase()
        if (!lower.contains("<svg")) return false
        val banned = listOf("<!doctype", "<!entity", "<script", "<foreignobject", "javascript:", "@import", "<?xml-stylesheet", "<iframe", "<embed", "<object")
        if (banned.any { lower.contains(it) }) return false
        if (eventRe.containsMatchIn(text)) return false
        if (hrefRe.findAll(text).any { !it.groupValues[2].trim().startsWith("#") }) return false
        if (urlRe.findAll(text).any { !it.groupValues[2].trim().startsWith("#") }) return false
        // An href without quotes, which the pattern above wouldn't see.
        if (Regex("href\\s*=\\s*[^\"'\\s]", RegexOption.IGNORE_CASE).containsMatchIn(text)) return false
        return true
    }
}

/** Entry pictures as Aegis stores them. */
object EntryIcons {
    /** Aegis's icon hash: SHA-256 of the MIME type (UTF-8) followed by the picture's bytes, in hex. */
    fun hash(bytes: ByteArray, mime: String): String {
        val md = MessageDigest.getInstance("SHA-256")
        md.update(mime.toByteArray(Charsets.UTF_8))
        return Hex.encode(md.digest(bytes))
    }

    fun of(bytes: ByteArray, mime: String): EntryIcon {
        require(mime == IconPackFormat.MIME_SVG || mime == IconPackFormat.MIME_PNG || mime == IconPackFormat.MIME_JPEG)
        return EntryIcon(B64.encode(bytes), mime, hash(bytes, mime))
    }
}
