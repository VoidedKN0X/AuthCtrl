/*
 * The way these formats are read follows the importers of Aegis Authenticator
 * (https://github.com/beemdevelopment/Aegis, app/src/main/java/com/beemdevelopment/aegis/importers,
 * Copyright (C) Beem Development, GPL-3.0): FreeOTP / FreeOTP+ (including the parser for FreeOTP 2's
 * serialized HashMap, ported from Aegis's FreeOtpImporter), Bitwarden, Proton Authenticator and Stratum. Groups
 * from Bitwarden folders and Stratum categories follow the Stratum project's backup format
 * (https://github.com/stratumauth/app, GPL-3.0). AuthCtrl is GPL-3.0 too.
 */
package com.vknxworks.authctrl.core

import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

/** Builds groups by name for formats that only have names (tags, folders, categories), one group per name. */
internal class GroupsByName {
    val groups = ArrayList<Group>()

    fun uuid(name: String?): String? {
        val n = name?.trim().orEmpty()
        if (n.isEmpty()) return null
        groups.firstOrNull { it.name.equals(n, ignoreCase = true) }?.let { return it.uuid }
        return Group(newUuid(), n.take(40)).also { groups += it }.uuid
    }
}

object MoreImporters {
    // ------------------------------------------------------------------ FreeOTP and FreeOTP+

    /** FreeOTP+'s JSON export: `{"tokenOrder": [...], "tokens": [...]}`. */
    fun freeOtpPlus(obj: JObj): ImportResult {
        val tokens = obj.arr("tokens").items.mapNotNull { it as? JObj }
        return freeOtpTokens(ImportFormat.FREEOTP_PLUS, tokens)
    }

    /** FreeOTP 1's `tokens.xml` (Android shared preferences): one JSON token per `<string>`, plus "tokenOrder". */
    fun freeOtpXml(text: String): ImportResult {
        val tokens = ArrayList<JObj>()
        for ((name, value) in SharedPrefsXml.strings(text)) {
            if (name == "tokenOrder") continue
            tokens += runCatching { Json.parseObject(value) }.getOrNull() ?: continue
        }
        if (tokens.isEmpty()) throw FormatException("This file's format isn't supported")
        return freeOtpTokens(ImportFormat.FREEOTP, tokens)
    }

    private fun freeOtpTokens(format: ImportFormat, tokens: List<JObj>, secrets: Map<JObj, ByteArray> = emptyMap()): ImportResult {
        val entries = ArrayList<Entry>()
        val errors = ArrayList<String>()
        for (o in tokens) {
            try {
                entries += freeOtpEntry(o, secrets[o] ?: intBytes(o.arr("secret")))
            } catch (e: Exception) {
                errors += "${shownName(o.optStr("issuerExt") ?: o.optStr("label"))}: ${problemText(e)}"
            }
        }
        return ImportResult(format, entries, emptyList(), errors)
    }

    private fun freeOtpEntry(o: JObj, secret: ByteArray): Entry {
        val type = o.str("type").lowercase()
        // FreeOTP writes "null" for the algorithm of some tokens: the default then.
        val algo = o.optStr("algo")?.takeIf { it.isNotBlank() && it != "null" }?.let { Algo.parse(it) } ?: Algo.SHA1
        val digits = o.optInt("digits") ?: 6
        val issuer = o.optStr("issuerExt").orEmpty()
        val name = o.optStr("label").orEmpty()
        val info = when (type) {
            "totp" -> OtpInfo(if (issuer == "Steam") OtpType.STEAM else OtpType.TOTP, secret, algo, digits, o.optInt("period") ?: 30)
            "hotp" -> OtpInfo(OtpType.HOTP, secret, algo, digits, 30, o.long("counter"))
            else -> throw FormatException("Unsupported code type")
        }
        info.problem()?.let { throw FormatException(it) }
        return Entry(name = name, issuer = issuer, info = info)
    }

    /** FreeOTP 2's backup: a Java-serialized HashMap of strings, the secrets encrypted with a key from the password. */
    fun freeOtp2(bytes: ByteArray): ImportStep {
        val map = SerializedStringMap.parse(bytes)
        val mk = Json.parseObject(map["masterKey"] ?: throw FormatException("Damaged FreeOTP backup"))
        val kdf = mk.str("mAlgorithm")
        val mac = when (kdf.lowercase()) {
            "pbkdf2withhmacsha1" -> "HmacSHA1"
            "pbkdf2withhmacsha512" -> "HmacSHA512"
            else -> throw FormatException("Unsupported FreeOTP key derivation")
        }
        val iterations = mk.int("mIterations")
        if (iterations !in 1..10_000_000) throw FormatException("Damaged FreeOTP backup")
        val salt = intBytes(mk.arr("mSalt"))
        val encKey = mk.obj("mEncryptedKey")
        return ImportStep.NeedsPassword(ImportFormat.FREEOTP) { pw ->
            val pwKey = Importers.pbkdf2(mac, AegisFormat.passwordBytes(pw), salt, iterations, 32)
            val master = runCatching { gcmWithAad(pwKey, encKey) }.getOrNull() ?: throw WrongPassword()
            pwKey.fill(0)
            val tokens = ArrayList<JObj>()
            val secrets = HashMap<JObj, ByteArray>()
            val errors = ArrayList<String>()
            for ((k, v) in map) {
                if (k == "masterKey" || k.endsWith("-token")) continue
                val tokenText = map["$k-token"] ?: continue
                val token = runCatching { Json.parseObject(tokenText) }.getOrNull() ?: continue
                try {
                    val keyObj = Json.parseObject(Json.parseObject(v).str("key"))
                    secrets[token] = gcmWithAad(master, keyObj)
                    tokens += token
                } catch (e: Exception) {
                    errors += "${shownName(token.optStr("issuerExt"))}: ${problemText(e)}"
                }
            }
            master.fill(0)
            val r = freeOtpTokens(ImportFormat.FREEOTP, tokens, secrets)
            r.copy(errors = errors + r.errors)
        }
    }

    /** FreeOTP's encrypted values: `{mCipher, mCipherText, mParameters (DER), mToken (additional data)}`. */
    private fun gcmWithAad(key: ByteArray, o: JObj): ByteArray {
        if (o.str("mCipher") != "AES/GCM/NoPadding") throw FormatException("Unsupported FreeOTP cipher")
        val nonce = derNonce(intBytes(o.arr("mParameters")))
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, nonce))
        c.updateAAD(o.str("mToken").toByteArray(Charsets.UTF_8))
        return c.doFinal(intBytes(o.arr("mCipherText")))
    }

    /** The nonce in DER-encoded GCM parameters: the first OCTET STRING, alone or inside a SEQUENCE. */
    internal fun derNonce(der: ByteArray): ByteArray {
        var i = 0
        fun len(): Int {
            val first = der[i++].toInt() and 0xFF
            if (first < 0x80) return first
            var n = 0
            repeat(first and 0x7F) { n = (n shl 8) or (der[i++].toInt() and 0xFF) }
            return n
        }
        if (der.isEmpty()) throw FormatException("Damaged FreeOTP parameters")
        if (der[0].toInt() == 0x30) { i = 1; len() }
        if (i >= der.size || der[i].toInt() != 0x04) throw FormatException("Damaged FreeOTP parameters")
        i++
        val n = len()
        if (n <= 0 || i + n > der.size) throw FormatException("Damaged FreeOTP parameters")
        return der.copyOfRange(i, i + n)
    }

    private fun intBytes(arr: JArr): ByteArray = ByteArray(arr.items.size) { k ->
        ((arr.items[k] as? JNum)?.raw?.toIntOrNull() ?: throw FormatException("Damaged secret")).toByte()
    }

    // ------------------------------------------------------------------ Bitwarden

    /** Bitwarden's unencrypted JSON export: every login with a TOTP field; folders become groups. */
    fun bitwardenJson(obj: JObj): ImportResult {
        if (obj.optBool("encrypted") == true) throw FormatException("Password-protected Bitwarden exports aren't supported")
        val folders = HashMap<String, String>()
        obj.optArr("folders")?.items?.forEach { f ->
            val o = f as? JObj ?: return@forEach
            val id = o.optStr("id") ?: return@forEach
            folders[id] = o.optStr("name").orEmpty()
        }
        val rows = obj.arr("items").items.mapNotNull { it as? JObj }.mapNotNull { item ->
            val login = item.optObj("login") ?: return@mapNotNull null
            val totp = login.optStr("totp")?.trim().orEmpty()
            if (totp.isEmpty()) return@mapNotNull null
            BitwardenRow(item.optStr("name").orEmpty(), login.optStr("username").orEmpty(), totp, item.optBool("favorite") ?: false, item.optStr("folderId")?.let { folders[it] })
        }
        return bitwardenRows(rows)
    }

    /** Bitwarden's CSV export (columns `folder`, `favorite`, `name`, `login_username`, `login_totp`). */
    fun bitwardenCsv(text: String): ImportResult {
        val rows = Csv.parse(text)
        if (rows.isEmpty()) throw FormatException("Empty file")
        val head = rows[0].map { it.trim().lowercase() }
        val iTotp = head.indexOf("login_totp")
        if (iTotp < 0) throw FormatException("This file's format isn't supported")
        fun col(r: List<String>, name: String): String = head.indexOf(name).let { if (it >= 0 && it < r.size) r[it] else "" }
        val list = rows.drop(1).mapNotNull { r ->
            val totp = (if (iTotp < r.size) r[iTotp] else "").trim()
            if (totp.isEmpty()) null else BitwardenRow(col(r, "name"), col(r, "login_username"), totp, col(r, "favorite") == "1", col(r, "folder"))
        }
        return bitwardenRows(list)
    }

    private class BitwardenRow(val name: String, val username: String, val totp: String, val favorite: Boolean, val folder: String?)

    private fun bitwardenRows(rows: List<BitwardenRow>): ImportResult {
        val groups = GroupsByName()
        val entries = ArrayList<Entry>()
        val errors = ArrayList<String>()
        for (r in rows) {
            try {
                var e = when {
                    r.totp.lowercase().startsWith("steam://") -> {
                        val secret = Base32.decode(r.totp.substring(8))
                        Entry(name = r.username, issuer = "Steam", info = OtpInfo(OtpType.STEAM, secret, Algo.SHA1, 5, 30))
                    }
                    OtpUri.isOtpUri(r.totp) -> OtpUri.parse(r.totp)
                    // Bitwarden also takes a bare Base32 secret: a standard TOTP.
                    else -> Entry(name = r.username, issuer = r.name, info = OtpInfo(OtpType.TOTP, Base32.decode(r.totp)))
                }
                e.info.problem()?.let { throw FormatException(it) }
                if (e.issuer.isBlank()) e = e.copy(issuer = r.name)
                if (e.name.isBlank()) e = e.copy(name = r.username)
                entries += e.copy(favorite = r.favorite, groups = listOfNotNull(groups.uuid(r.folder)))
            } catch (ex: Exception) {
                errors += "${shownName(r.name)}: ${problemText(ex)}"
            }
        }
        return ImportResult(ImportFormat.BITWARDEN, entries, groups.groups, errors)
    }

    // ------------------------------------------------------------------ Proton Authenticator

    fun proton(obj: JObj): ImportStep {
        if (obj.has("salt") && obj.has("content")) {
            val version = obj.optInt("version")
            if (version != 1) throw FormatException("Unsupported Proton Authenticator export version $version")
            val salt = B64.decode(obj.str("salt"))
            val content = B64.decode(obj.str("content"))
            if (content.size < 12 + 16) throw FormatException("Damaged Proton Authenticator export")
            return ImportStep.NeedsPassword(ImportFormat.PROTON) { pw ->
                val pwBytes = AegisFormat.passwordBytes(pw)
                if (pwBytes.isEmpty()) throw WrongPassword()
                val key = Argon2id.hash(pwBytes, salt, iterations = 2, memoryKiB = 19 * 1024, parallelism = 1, length = 32)
                pwBytes.fill(0)
                val plain = try {
                    val c = Cipher.getInstance("AES/GCM/NoPadding")
                    c.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, content.copyOfRange(0, 12)))
                    c.updateAAD("proton.authenticator.export.v1".toByteArray(Charsets.UTF_8))
                    c.doFinal(content.copyOfRange(12, content.size))
                } catch (e: Exception) {
                    throw WrongPassword()
                } finally {
                    key.fill(0)
                }
                protonEntries(Json.parseObject(String(plain, Charsets.UTF_8)))
            }
        }
        return ImportStep.Done(protonEntries(obj))
    }

    private fun protonEntries(obj: JObj): ImportResult {
        val entries = ArrayList<Entry>()
        val errors = ArrayList<String>()
        for (item in obj.arr("entries").items) {
            val o = item as? JObj ?: continue
            try {
                val content = o.obj("content")
                val name = content.optStr("name").orEmpty()
                val uri = content.str("uri").trim()
                val e = if (uri.lowercase().startsWith("steam://")) {
                    Entry(name = name, issuer = "Steam", info = OtpInfo(OtpType.STEAM, Base32.decode(uri.substring(8)), Algo.SHA1, 5, 30))
                } else {
                    OtpUri.parse(uri).let { it.copy(name = name) }
                }
                e.info.problem()?.let { throw FormatException(it) }
                entries += e.copy(note = o.optStr("note").orEmpty())
            } catch (ex: Exception) {
                errors += "${shownName(o.optObj("content")?.optStr("name"))}: ${problemText(ex)}"
            }
        }
        return ImportResult(ImportFormat.PROTON, entries, emptyList(), errors)
    }

    // ------------------------------------------------------------------ Stratum / Authenticator Pro

    private const val STRATUM_HEADER = "AUTHENTICATORPRO"
    private const val STRATUM_HEADER_LEGACY = "AuthenticatorPro"

    fun isStratumEncrypted(bytes: ByteArray): Boolean {
        if (bytes.size < 16) return false
        val head = String(bytes, 0, 16, Charsets.ISO_8859_1)
        return head == STRATUM_HEADER || head == STRATUM_HEADER_LEGACY
    }

    /** Stratum's encrypted `.authpro`: Argon2id + AES-GCM, or the legacy PBKDF2-SHA1 + AES-CBC. */
    fun stratumEncrypted(bytes: ByteArray): ImportStep {
        val head = String(bytes, 0, 16, Charsets.ISO_8859_1)
        return if (head == STRATUM_HEADER) {
            if (bytes.size < 16 + 16 + 12 + 16) throw FormatException("Damaged Stratum backup")
            val salt = bytes.copyOfRange(16, 32)
            val iv = bytes.copyOfRange(32, 44)
            val data = bytes.copyOfRange(44, bytes.size)
            ImportStep.NeedsPassword(ImportFormat.STRATUM) { pw ->
                val pwBytes = AegisFormat.passwordBytes(pw)
                if (pwBytes.isEmpty()) throw WrongPassword()
                val key = Argon2id.hash(pwBytes, salt, iterations = 3, memoryKiB = 1 shl 16, parallelism = 4, length = 32)
                pwBytes.fill(0)
                val plain = try {
                    val c = Cipher.getInstance("AES/GCM/NoPadding")
                    c.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, iv))
                    c.doFinal(data)
                } catch (e: Exception) {
                    throw WrongPassword()
                } finally {
                    key.fill(0)
                }
                stratum(Json.parseObject(String(plain, Charsets.UTF_8)))
            }
        } else {
            if (bytes.size < 16 + 20 + 16 + 16) throw FormatException("Damaged Stratum backup")
            val salt = bytes.copyOfRange(16, 36)
            val iv = bytes.copyOfRange(36, 52)
            val data = bytes.copyOfRange(52, bytes.size)
            ImportStep.NeedsPassword(ImportFormat.STRATUM) { pw ->
                val key = Importers.pbkdf2("HmacSHA1", AegisFormat.passwordBytes(pw), salt, 64_000, 32)
                val plain = try {
                    val c = Cipher.getInstance("AES/CBC/PKCS5Padding")
                    c.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), IvParameterSpec(iv))
                    c.doFinal(data)
                } catch (e: Exception) {
                    throw WrongPassword()
                } finally {
                    key.fill(0)
                }
                // CBC has no tag: a wrong password usually fails the padding, otherwise the JSON.
                val obj = runCatching { Json.parseObject(String(plain, Charsets.UTF_8)) }.getOrNull() ?: throw WrongPassword()
                stratum(obj)
            }
        }
    }

    /** Stratum's plain JSON backup; categories become groups. */
    fun stratum(obj: JObj): ImportResult {
        val categories = HashMap<String, String>()
        obj.optArr("Categories")?.items?.forEach { c ->
            val o = c as? JObj ?: return@forEach
            val id = o.optStr("Id") ?: return@forEach
            categories[id] = o.optStr("Name").orEmpty()
        }
        val bySecret = HashMap<String, MutableList<String>>()
        obj.optArr("AuthenticatorCategories")?.items?.forEach { b ->
            val o = b as? JObj ?: return@forEach
            val secret = o.optStr("AuthenticatorSecret") ?: return@forEach
            val name = categories[o.optStr("CategoryId")] ?: return@forEach
            bySecret.getOrPut(secret) { ArrayList() } += name
        }
        val groups = GroupsByName()
        val entries = ArrayList<Entry>()
        val errors = ArrayList<String>()
        for (item in obj.arr("Authenticators").items) {
            val o = item as? JObj ?: continue
            try {
                val type = o.int("Type")
                val secretText = o.str("Secret")
                val algo = when (o.optInt("Algorithm") ?: 0) {
                    0 -> Algo.SHA1
                    1 -> Algo.SHA256
                    2 -> Algo.SHA512
                    else -> throw FormatException("Unsupported hash")
                }
                val digits = o.optInt("Digits") ?: 6
                val period = o.optInt("Period") ?: 30
                val pin = o.optStr("Pin")
                val info = when (type) {
                    1 -> OtpInfo(OtpType.HOTP, Base32.decode(secretText), algo, digits, 30, o.optLong("Counter") ?: 0L)
                    2 -> OtpInfo(OtpType.TOTP, Base32.decode(secretText), algo, digits, period)
                    3 -> OtpInfo(OtpType.MOTP, Hex.decode(secretText), Algo.MD5, digits, period, pin = pin)
                    4 -> OtpInfo(OtpType.STEAM, Base32.decode(secretText), Algo.SHA1, digits, period)
                    5 -> OtpInfo(OtpType.YANDEX, Yandex.parseSecret(Base32.decode(secretText)), Algo.SHA256, 8, period, pin = pin)
                    else -> throw FormatException("Unsupported code type")
                }
                info.problem()?.let { throw FormatException(it) }
                val g = bySecret[secretText].orEmpty().mapNotNull { groups.uuid(it) }.distinct()
                entries += Entry(name = o.optStr("Username").orEmpty(), issuer = o.optStr("Issuer").orEmpty(), groups = g, info = info)
            } catch (ex: Exception) {
                errors += "${shownName(o.optStr("Issuer"))}: ${problemText(ex)}"
            }
        }
        return ImportResult(ImportFormat.STRATUM, entries, groups.groups, errors)
    }
}

/** Reads the `<string name="...">value</string>` items of an Android shared-preferences XML file. */
internal object SharedPrefsXml {
    private val item = Regex("<string\\s+name=\"([^\"]*)\"\\s*>(.*?)</string>", RegexOption.DOT_MATCHES_ALL)

    fun strings(text: String): List<Pair<String, String>> {
        if (text.contains("<!DOCTYPE", ignoreCase = true) || text.contains("<!ENTITY", ignoreCase = true)) {
            throw FormatException("This file's format isn't supported")
        }
        return item.findAll(text).map { unescape(it.groupValues[1]) to unescape(it.groupValues[2]) }.toList()
    }

    fun unescape(s: String): String {
        if ('&' !in s) return s
        val sb = StringBuilder(s.length)
        var i = 0
        while (i < s.length) {
            val c = s[i]
            if (c == '&') {
                val end = s.indexOf(';', i)
                if (end > i) {
                    val name = s.substring(i + 1, end)
                    val rep: String? = when {
                        name == "quot" -> "\""
                        name == "amp" -> "&"
                        name == "lt" -> "<"
                        name == "gt" -> ">"
                        name == "apos" -> "'"
                        name.startsWith("#x") -> name.substring(2).toIntOrNull(16)?.let { String(Character.toChars(it)) }
                        name.startsWith("#") -> name.substring(1).toIntOrNull()?.let { String(Character.toChars(it)) }
                        else -> null
                    }
                    if (rep != null) {
                        sb.append(rep)
                        i = end + 1
                        continue
                    }
                }
            }
            sb.append(c)
            i++
        }
        return sb.toString()
    }
}

/** A small CSV reader (RFC 4180: commas, double quotes, "" inside quotes, line breaks inside quotes). */
internal object Csv {
    fun parse(text: String): List<List<String>> {
        val rows = ArrayList<List<String>>()
        var row = ArrayList<String>()
        val cell = StringBuilder()
        var quoted = false
        var i = 0
        val s = text.removePrefix("\uFEFF")
        while (i < s.length) {
            val c = s[i]
            if (quoted) {
                if (c == '"') {
                    if (i + 1 < s.length && s[i + 1] == '"') { cell.append('"'); i++ } else quoted = false
                } else {
                    cell.append(c)
                }
            } else {
                when (c) {
                    '"' -> quoted = true
                    ',' -> { row += cell.toString(); cell.setLength(0) }
                    '\r' -> Unit
                    '\n' -> {
                        row += cell.toString(); cell.setLength(0)
                        if (row.size > 1 || row[0].isNotEmpty()) rows += row
                        row = ArrayList()
                    }
                    else -> cell.append(c)
                }
            }
            i++
        }
        row += cell.toString()
        if (row.size > 1 || row[0].isNotEmpty()) rows += row
        return rows
    }
}

/**
 * Reads a Java-serialized `HashMap<String, String>` (what FreeOTP 2 writes as its backup) without Java
 * deserialization: only the exact layout of a HashMap of plain strings is accepted, anything else is refused.
 * Ported from Aegis's FreeOtpImporter.SerializedHashMapParser (Copyright (C) Beem Development, GPL-3.0).
 */
internal object SerializedStringMap {
    private const val MAGIC = 0xACED
    private const val VERSION = 5
    private const val SERIAL_VERSION_UID = 362498820763181265L

    fun isSerialized(bytes: ByteArray): Boolean =
        bytes.size >= 4 && ((bytes[0].toInt() and 0xFF) shl 8 or (bytes[1].toInt() and 0xFF)) == MAGIC

    fun parse(bytes: ByteArray): Map<String, String> {
        val input = java.io.DataInputStream(java.io.ByteArrayInputStream(bytes))
        try {
            if (input.readUnsignedShort() != MAGIC || input.readUnsignedShort() != VERSION) throw FormatException("Not a FreeOTP backup")
            if (input.readByte().toInt() != 0x73) throw FormatException("Not a FreeOTP backup") // TC_OBJECT
            if (input.readByte().toInt() != 0x72) throw FormatException("Not a FreeOTP backup") // TC_CLASSDESC
            if (utf(input) != "java.util.HashMap") throw FormatException("Not a FreeOTP backup")
            if (input.readLong() != SERIAL_VERSION_UID) throw FormatException("Not a FreeOTP backup")
            val flags = input.readByte().toInt()
            if (flags != 0x70) { // not TC_NULL: the class flags, then the field descriptions
                val count = input.readUnsignedShort()
                var skip = 0
                repeat(count) {
                    when (input.readByte().toInt().toChar()) {
                        'F', 'I' -> skip += 4
                        else -> throw FormatException("Not a FreeOTP backup")
                    }
                    utf(input)
                }
                input.skipBytes(skip)
                input.skipBytes(4)
            }
            input.readInt() // capacity
            val size = input.readInt()
            if (size < 0 || size > 100_000) throw FormatException("Damaged FreeOTP backup")
            val map = LinkedHashMap<String, String>()
            repeat(size) {
                val k = str(input)
                val v = str(input)
                map[k] = v
            }
            return map
        } catch (e: java.io.IOException) {
            throw FormatException("Damaged FreeOTP backup", e)
        }
    }

    private fun str(input: java.io.DataInputStream): String {
        if (input.readByte().toInt() != 0x74) throw FormatException("Damaged FreeOTP backup") // TC_STRING
        return utf(input)
    }

    private fun utf(input: java.io.DataInputStream): String {
        val len = input.readUnsignedShort()
        val b = ByteArray(len)
        input.readFully(b)
        return String(b, Charsets.UTF_8)
    }
}
