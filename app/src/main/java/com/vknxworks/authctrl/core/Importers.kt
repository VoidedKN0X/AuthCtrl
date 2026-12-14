package com.vknxworks.authctrl.core

import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/** What an import found: the entries (with new UUIDs where needed), groups, and lines it couldn't read. */
data class ImportResult(val format: ImportFormat, val entries: List<Entry>, val groups: List<Group> = emptyList(), val errors: List<String> = emptyList())

enum class ImportFormat { AEGIS, TWOFAS, ANDOTP, GOOGLE, URI_LIST }

/** The first step of an import: either done, or a file that needs its password. */
sealed interface ImportStep {
    data class Done(val result: ImportResult) : ImportStep

    /** [decrypt] is slow on purpose for some formats; call it off the main thread. Throws [WrongPassword]. */
    class NeedsPassword(val format: ImportFormat, val decrypt: (CharArray) -> ImportResult) : ImportStep
}

class WrongPassword : Exception("Wrong password, or the file is damaged")

/**
 * Reads exports of other authenticator apps. Every format here is checked in the unit tests against sample
 * files from the Aegis project's test data (GPL-3.0, as AuthCtrl):
 * - Aegis: plain and encrypted vault JSON.
 * - 2FAS: `.2fas` schema 1 to 4, plain and encrypted (PBKDF2-HMAC-SHA256, 10 000 rounds, AES-256-GCM).
 * - andOTP: plain JSON, and encrypted backups (new format: PBKDF2-HMAC-SHA1 with the rounds in the file;
 *   old format: SHA-256 of the password), both AES-256-GCM.
 * - Text files with otpauth:// links (one per line), and Google Authenticator transfer links.
 */
object Importers {
    /** Works out the format of [bytes] and reads it, or asks for its password. */
    fun read(bytes: ByteArray): ImportStep {
        val text = runCatching { String(bytes, Charsets.UTF_8) }.getOrNull()
        val trimmed = text?.trim().orEmpty()
        if (trimmed.startsWith("{")) {
            val obj = runCatching { Json.parseObject(trimmed) }.getOrNull()
            if (obj != null) {
                if (obj.has("header") && obj["db"] != null) return readAegis(trimmed)
                if (obj.has("schemaVersion") || obj["services"] != null || obj.has("servicesEncrypted")) return readTwoFas(obj)
                throw FormatException("This file's format isn't supported")
            }
        }
        if (trimmed.startsWith("[")) {
            val arr = runCatching { Json.parse(trimmed) as? JArr }.getOrNull()
            if (arr != null) return ImportStep.Done(andOtpEntries(arr))
        }
        if (text != null && trimmed.lines().any { OtpUri.isOtpUri(it) || OtpUri.isMigrationUri(it) }) {
            return ImportStep.Done(readUriList(trimmed))
        }
        // andOTP's encrypted backups have no marker at all: anything else that's big enough is tried as one.
        if (bytes.size > 4 + 12 + 12 + 16) return ImportStep.NeedsPassword(ImportFormat.ANDOTP) { pw -> andOtpDecrypt(bytes, pw) }
        throw FormatException("This file's format isn't supported")
    }

    // ------------------------------------------------------------------ Aegis

    fun readAegis(text: String): ImportStep {
        val file = AegisFormat.parseFile(text)
        if (!file.encrypted) return ImportStep.Done(aegisResult(file.db as JObj))
        return ImportStep.NeedsPassword(ImportFormat.AEGIS) { pw ->
            val key = AegisFormat.unlockWithPassword(file, pw) ?: throw WrongPassword()
            try {
                val plain = AegisFormat.open(key, B64.decode((file.db as JStr).value), file.params!!)
                aegisResult(Json.parseObject(String(plain, Charsets.UTF_8)))
            } finally {
                key.fill(0)
            }
        }
    }

    private fun aegisResult(db: JObj): ImportResult {
        val (content, errors) = AegisFormat.readDbReporting(db)
        return ImportResult(ImportFormat.AEGIS, content.entries, content.groups, errors)
    }

    // ------------------------------------------------------------------ 2FAS

    private fun readTwoFas(obj: JObj): ImportStep {
        val version = obj.optInt("schemaVersion") ?: 1
        if (version > 4) throw FormatException("This 2FAS file is from a newer version (schema $version)")
        val encrypted = obj.optStr("servicesEncrypted")
        if (encrypted == null) return ImportStep.Done(twoFasEntries(obj.arr("services")))
        val parts = encrypted.split(':')
        if (parts.size < 3) throw FormatException("Damaged 2FAS file")
        val data = B64.decode(parts[0])
        val salt = B64.decode(parts[1])
        val iv = B64.decode(parts[2])
        return ImportStep.NeedsPassword(ImportFormat.TWOFAS) { pw ->
            val key = pbkdf2("HmacSHA256", AegisFormat.passwordBytes(pw), salt, 10_000, 32)
            val plain = gcmOpen(key, iv, data)
            twoFasEntries(Json.parse(String(plain, Charsets.UTF_8)) as? JArr ?: throw FormatException("Damaged 2FAS file"))
        }
    }

    private fun twoFasEntries(services: JArr): ImportResult {
        val entries = ArrayList<Entry>()
        val errors = ArrayList<String>()
        for (item in services.items) {
            val o = item as? JObj ?: continue
            try {
                val secret = Base32.decode(o.str("secret"))
                val otp = o.obj("otp")
                var issuer = o.optStr("name").orEmpty()
                if (issuer.isEmpty()) issuer = otp.optStr("issuer").orEmpty()
                val name = otp.optStr("account").orEmpty()
                val digits = otp.optInt("digits") ?: 6
                val algo = Algo.parse(otp.optStr("algorithm") ?: "SHA1")
                val info = when (val t = otp.optStr("tokenType")) {
                    null, "TOTP" -> OtpInfo(OtpType.TOTP, secret, algo, digits, otp.optInt("period") ?: 30)
                    "HOTP" -> OtpInfo(OtpType.HOTP, secret, algo, digits, 30, otp.optLong("counter") ?: 0L)
                    "STEAM" -> OtpInfo(OtpType.STEAM, secret, algo, digits, otp.optInt("period") ?: 30)
                    else -> throw FormatException("Unsupported code type $t")
                }
                info.problem()?.let { throw FormatException(it) }
                entries += Entry(name = name, issuer = issuer, info = info)
            } catch (e: Exception) {
                errors += "${o.optStr("name") ?: "?"}: ${e.message}"
            }
        }
        return ImportResult(ImportFormat.TWOFAS, entries, emptyList(), errors)
    }

    // ------------------------------------------------------------------ andOTP

    private fun andOtpEntries(arr: JArr): ImportResult {
        val entries = ArrayList<Entry>()
        val errors = ArrayList<String>()
        for (item in arr.items) {
            val o = item as? JObj ?: throw FormatException("This file's format isn't supported")
            try {
                val type = o.str("type").lowercase()
                val algo = Algo.parse(o.str("algorithm"))
                val digits = o.int("digits")
                val secret = Base32.decode(o.str("secret"))
                val info = when (type) {
                    "hotp" -> OtpInfo(OtpType.HOTP, secret, algo, digits, 30, o.long("counter"))
                    "totp" -> OtpInfo(OtpType.TOTP, secret, algo, digits, o.int("period"))
                    "steam" -> OtpInfo(OtpType.STEAM, secret, algo, digits, o.optInt("period") ?: 30)
                    else -> throw FormatException("Unsupported code type $type")
                }
                info.problem()?.let { throw FormatException(it) }
                var issuer = ""
                val name: String
                if (o.has("issuer")) {
                    name = o.str("label")
                    issuer = o.str("issuer")
                } else {
                    val parts = o.str("label").split(" - ")
                    if (parts.size > 1) {
                        issuer = parts[0]
                        name = parts[1]
                    } else {
                        name = parts[0]
                    }
                }
                entries += Entry(name = name, issuer = issuer, info = info)
            } catch (e: Exception) {
                errors += "${o.optStr("label") ?: "?"}: ${e.message}"
            }
        }
        return ImportResult(ImportFormat.ANDOTP, entries, emptyList(), errors)
    }

    /** Tries andOTP's current encrypted format first, then the old one. */
    fun andOtpDecrypt(data: ByteArray, password: CharArray): ImportResult {
        andOtpNew(data, password)?.let { return it }
        andOtpOld(data, password)?.let { return it }
        throw WrongPassword()
    }

    /** [iterations: 4 bytes][salt: 12][nonce: 12][ciphertext][tag: 16]; key PBKDF2-HMAC-SHA1. */
    private fun andOtpNew(data: ByteArray, password: CharArray): ImportResult? {
        if (data.size < 4 + 12 + 12 + 16) return null
        val iterations = java.nio.ByteBuffer.wrap(data, 0, 4).int
        if (iterations < 1 || iterations > 10_000_000) return null
        val salt = data.copyOfRange(4, 16)
        val key = runCatching { pbkdf2("HmacSHA1", AegisFormat.passwordBytes(password), salt, iterations, 32) }.getOrNull() ?: return null
        return andOtpContent(key, data, 16)
    }

    /** [nonce: 12][ciphertext][tag: 16]; key SHA-256 of the password (andOTP's first format). */
    private fun andOtpOld(data: ByteArray, password: CharArray): ImportResult? {
        val key = java.security.MessageDigest.getInstance("SHA-256").digest(AegisFormat.passwordBytes(password))
        return andOtpContent(key, data, 0)
    }

    private fun andOtpContent(key: ByteArray, data: ByteArray, offset: Int): ImportResult? {
        val nonce = data.copyOfRange(offset, offset + 12)
        val plain = runCatching { gcmOpen(key, nonce, data.copyOfRange(offset + 12, data.size)) }.getOrNull() ?: return null
        val arr = runCatching { Json.parse(String(plain, Charsets.UTF_8)) as? JArr }.getOrNull() ?: return null
        return andOtpEntries(arr)
    }

    // ------------------------------------------------------------------ links

    /** One otpauth:// or otpauth-migration:// link per line; empty lines and lines starting with # are skipped. */
    fun readUriList(text: String): ImportResult {
        val entries = ArrayList<Entry>()
        val errors = ArrayList<String>()
        var google = false
        for (raw in text.lines()) {
            val line = raw.trim()
            if (line.isEmpty() || line.startsWith("#")) continue
            try {
                when {
                    OtpUri.isMigrationUri(line) -> { entries += Migration.parse(line).entries; google = true }
                    OtpUri.isOtpUri(line) -> entries += OtpUri.parse(line)
                    else -> errors += line.take(40) + ": not an otpauth link"
                }
            } catch (e: Exception) {
                errors += line.take(40) + ": ${e.message}"
            }
        }
        return ImportResult(if (google && entries.isNotEmpty()) ImportFormat.GOOGLE else ImportFormat.URI_LIST, entries, emptyList(), errors)
    }

    // ------------------------------------------------------------------ helpers

    fun pbkdf2(macAlgo: String, password: ByteArray, salt: ByteArray, iterations: Int, length: Int): ByteArray {
        if (password.isEmpty()) throw WrongPassword()
        val mac = Mac.getInstance(macAlgo)
        mac.init(SecretKeySpec(password, macAlgo))
        val hLen = mac.macLength
        val out = ByteArray(length)
        var block = 1
        var pos = 0
        while (pos < length) {
            mac.update(salt)
            mac.update(byteArrayOf((block ushr 24).toByte(), (block ushr 16).toByte(), (block ushr 8).toByte(), block.toByte()))
            var u = mac.doFinal()
            val t = u.copyOf()
            for (i in 1 until iterations) {
                u = mac.doFinal(u)
                for (k in 0 until hLen) t[k] = (t[k].toInt() xor u[k].toInt()).toByte()
            }
            val n = minOf(hLen, length - pos)
            System.arraycopy(t, 0, out, pos, n)
            pos += n
            block++
        }
        return out
    }

    /** AES-256-GCM decryption of ciphertext-with-tag; [WrongPassword] when it doesn't open. */
    private fun gcmOpen(key: ByteArray, nonce: ByteArray, data: ByteArray): ByteArray = try {
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, nonce))
        c.doFinal(data)
    } catch (e: Exception) {
        throw WrongPassword()
    }
}

/** Exports besides the Aegis vault formats: a text file with one otpauth:// link per entry. */
object UriListExport {
    fun write(content: VaultContent): String = content.entries.joinToString("\n", postfix = "\n") { OtpUri.build(it) }
}
