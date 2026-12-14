package com.vknxworks.authctrl.core

import java.nio.CharBuffer
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * The Aegis vault format (docs/vault.md in the Aegis repository), used by AuthCtrl for its own vault file,
 * its backups and its exports, so a backup can always be opened in Aegis and an Aegis export in AuthCtrl.
 *
 * File: `{"version": 1, "header": {"slots": [...], "params": {"nonce", "tag"}}, "db": ...}`. Encrypted, `db`
 * is Base64 of AES-256-GCM ciphertext under a random 256-bit master key; every slot holds that master key,
 * wrapped with AES-256-GCM by its own credential (type 1: a key from the password through scrypt; type 2: an
 * Android Keystore key that needs a fingerprint). Plain, `slots` and `params` are null and `db` is the object.
 */
object AegisFormat {
    const val FILE_VERSION = 1
    const val DB_VERSION = 3

    const val SLOT_RAW = 0
    const val SLOT_PASSWORD = 1
    const val SLOT_BIOMETRIC = 2

    /** scrypt parameters for new password slots: exactly Aegis's (N = 2^15, r = 8, p = 1, 32-byte salt). */
    const val SCRYPT_N = 1 shl 15
    const val SCRYPT_R = 8
    const val SCRYPT_P = 1

    private val random = SecureRandom()

    // ------------------------------------------------------------------ file

    data class Params(val nonce: ByteArray, val tag: ByteArray)

    data class ScryptParams(val n: Int, val r: Int, val p: Int, val salt: ByteArray)

    /** One credential's copy of the master key. [key] is the wrapped key without its tag. */
    data class Slot(
        val type: Int,
        val uuid: String,
        val key: ByteArray,
        val keyParams: Params,
        val scrypt: ScryptParams? = null,
        val repaired: Boolean = true,
        val isBackup: Boolean = false,
    )

    /** A vault file as read or about to be written. [db] is a [JObj] when plain and a [JStr] (Base64) when encrypted. */
    data class VaultFile(val slots: List<Slot>?, val params: Params?, val db: J) {
        val encrypted: Boolean get() = slots != null && params != null && db is JStr

        fun toJson(): JObj = jsonObject(
            "version" to FILE_VERSION,
            "header" to jsonObject(
                "slots" to slots?.map { slotToJson(it) },
                "params" to params?.let { paramsToJson(it) },
            ),
            "db" to db,
        )

        fun write(): String = Json.write(toJson())

        /** The same file with only the password slots: what goes into backups and exports. */
        fun forExport(): VaultFile = copy(slots = slots?.filter { it.type == SLOT_PASSWORD })
    }

    fun parseFile(text: String): VaultFile {
        val root = Json.parseObject(text)
        val version = root.optInt("version") ?: throw FormatException("Not an Aegis vault")
        if (version != FILE_VERSION) throw FormatException("Unsupported Aegis vault version $version")
        val header = root.optObj("header") ?: throw FormatException("Not an Aegis vault")
        val db = root["db"] ?: throw FormatException("Not an Aegis vault")
        val slotsJ = header["slots"]
        val paramsJ = header["params"]
        if (slotsJ is JArr && paramsJ is JObj) {
            if (db !is JStr) throw FormatException("Damaged Aegis vault")
            return VaultFile(slotsJ.items.map { slotFromJson(it as? JObj ?: throw FormatException("Damaged slot")) }, paramsFromJson(paramsJ), db)
        }
        if (db !is JObj) throw FormatException("Damaged Aegis vault")
        return VaultFile(null, null, db)
    }

    private fun paramsToJson(p: Params) = jsonObject("nonce" to Hex.encode(p.nonce), "tag" to Hex.encode(p.tag))

    private fun paramsFromJson(o: JObj) = Params(Hex.decode(o.str("nonce")), Hex.decode(o.str("tag")))

    private fun slotToJson(s: Slot): JObj {
        val pairs = mutableListOf<Pair<String, Any?>>(
            "type" to s.type,
            "uuid" to s.uuid,
            "key" to Hex.encode(s.key),
            "key_params" to paramsToJson(s.keyParams),
        )
        if (s.type == SLOT_PASSWORD && s.scrypt != null) {
            pairs += "n" to s.scrypt.n
            pairs += "r" to s.scrypt.r
            pairs += "p" to s.scrypt.p
            pairs += "salt" to Hex.encode(s.scrypt.salt)
            pairs += "repaired" to s.repaired
            pairs += "is_backup" to s.isBackup
        }
        return jsonObject(*pairs.toTypedArray())
    }

    private fun slotFromJson(o: JObj): Slot {
        val type = o.int("type")
        val scrypt = if (type == SLOT_PASSWORD) ScryptParams(o.int("n"), o.int("r"), o.int("p"), Hex.decode(o.str("salt"))) else null
        return Slot(
            type = type,
            uuid = o.optStr("uuid") ?: newUuid(),
            key = Hex.decode(o.str("key")),
            keyParams = paramsFromJson(o.obj("key_params")),
            scrypt = scrypt,
            repaired = o.optBool("repaired") ?: false,
            isBackup = o.optBool("is_backup") ?: false,
        )
    }

    // ------------------------------------------------------------------ crypto

    /** AES-256-GCM with a fresh random 96-bit nonce. */
    fun seal(key: ByteArray, plain: ByteArray): Pair<ByteArray, Params> {
        val nonce = ByteArray(12).also(random::nextBytes)
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, nonce))
        val out = c.doFinal(plain)
        return out.copyOfRange(0, out.size - 16) to Params(nonce, out.copyOfRange(out.size - 16, out.size))
    }

    /** Opens what [seal] made; throws when the key is wrong or the data was changed. */
    fun open(key: ByteArray, data: ByteArray, params: Params): ByteArray {
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, params.nonce))
        return c.doFinal(data + params.tag)
    }

    fun newMasterKey(): ByteArray = ByteArray(32).also(random::nextBytes)

    /** Password bytes as Aegis makes them (UTF-8). */
    fun passwordBytes(password: CharArray): ByteArray {
        val buf = Charsets.UTF_8.encode(CharBuffer.wrap(password))
        val out = ByteArray(buf.limit())
        buf.get(out)
        return out
    }

    /**
     * The bytes very old Aegis versions used by mistake (the encoder's whole buffer, padding included; Aegis
     * issue #95). Only tried for slots not marked "repaired".
     */
    private fun oldPasswordBytes(password: CharArray): ByteArray = Charsets.UTF_8.encode(CharBuffer.wrap(password)).array()

    /** A new password slot holding [masterKey]. Slow on purpose (scrypt); call it off the main thread. */
    fun passwordSlot(masterKey: ByteArray, password: CharArray, n: Int = SCRYPT_N, r: Int = SCRYPT_R, p: Int = SCRYPT_P): Slot {
        val salt = ByteArray(32).also(random::nextBytes)
        val pw = passwordBytes(password)
        val kek = Scrypt.derive(pw, salt, n, r, p, 32)
        pw.fill(0)
        val (wrapped, params) = seal(kek, masterKey)
        kek.fill(0)
        return Slot(SLOT_PASSWORD, newUuid(), wrapped, params, ScryptParams(n, r, p, salt), repaired = true)
    }

    /**
     * The master key from the first password slot that [password] opens, or null when it opens none.
     * Slow on purpose (scrypt); call it off the main thread.
     */
    fun unlockWithPassword(file: VaultFile, password: CharArray): ByteArray? {
        for (slot in file.slots.orEmpty()) {
            if (slot.type != SLOT_PASSWORD || slot.scrypt == null) continue
            val attempts = if (slot.repaired) listOf(passwordBytes(password)) else listOf(passwordBytes(password), oldPasswordBytes(password))
            for (pw in attempts) {
                val s = slot.scrypt
                val kek = runCatching { Scrypt.derive(pw, s.salt, s.n, s.r, s.p, 32) }.getOrNull()
                pw.fill(0)
                if (kek == null) continue
                val key = runCatching { open(kek, slot.key, slot.keyParams) }.getOrNull()
                kek.fill(0)
                if (key != null && key.size == 32) return key
            }
        }
        return null
    }

    /** Decrypts the vault contents with [masterKey]. Throws when the key is wrong or the file damaged. */
    fun decrypt(file: VaultFile, masterKey: ByteArray): VaultContent {
        if (!file.encrypted) return readDb(file.db as JObj)
        val data = B64.decode((file.db as JStr).value)
        val plain = try {
            open(masterKey, data, file.params!!)
        } catch (e: Exception) {
            throw FormatException("The vault can't be decrypted", e)
        }
        return readDb(Json.parseObject(String(plain, Charsets.UTF_8)))
    }

    /** An encrypted vault file of [content] under [masterKey], keeping [slots]. */
    fun encrypt(content: VaultContent, masterKey: ByteArray, slots: List<Slot>): VaultFile {
        val plain = Json.write(writeDb(content), indent = 0).toByteArray(Charsets.UTF_8)
        val (ct, params) = seal(masterKey, plain)
        plain.fill(0)
        return VaultFile(slots, params, JStr(B64.encode(ct)))
    }

    /** A plain (unencrypted) vault file of [content]. */
    fun plain(content: VaultContent): VaultFile = VaultFile(null, null, writeDb(content))

    // ------------------------------------------------------------------ contents

    fun writeDb(content: VaultContent): JObj = jsonObject(
        "version" to DB_VERSION,
        "entries" to content.entries.map { entryToJson(it) },
        "groups" to content.groups.map { jsonObject("uuid" to it.uuid, "name" to it.name) },
    )

    /** Reads vault contents of versions 1 to 3 (older ones have a single group name per entry). */
    fun readDb(db: JObj): VaultContent = readDbReporting(db).first

    /** As [readDb], and the entries that couldn't be read (for imports). */
    fun readDbReporting(db: JObj): Pair<VaultContent, List<String>> {
        val version = db.optInt("version") ?: throw FormatException("Damaged vault contents")
        if (version > DB_VERSION) throw FormatException("This vault comes from a newer Aegis version ($version)")
        val groups = ArrayList<Group>()
        db.optArr("groups")?.items?.forEach { g ->
            val o = g as? JObj ?: return@forEach
            val uuid = o.optStr("uuid") ?: return@forEach
            if (groups.none { it.uuid == uuid }) groups += Group(uuid, o.optStr("name") ?: "")
        }
        val entries = ArrayList<Entry>()
        val errors = ArrayList<String>()
        for (item in db.arr("entries").items) {
            val o = item as? JObj ?: continue
            try {
                var e = entryFromJson(o)
                if (o.has("groups")) {
                    e = e.copy(groups = e.groups.filter { id -> groups.any { it.uuid == id } })
                } else {
                    val old = o.optStr("group")
                    if (!old.isNullOrBlank()) {
                        val g = groups.firstOrNull { it.name == old } ?: Group(newUuid(), old).also { groups += it }
                        e = e.copy(groups = listOf(g.uuid))
                    }
                }
                entries += e
            } catch (ex: Exception) {
                val who = listOfNotNull(o.optStr("issuer"), o.optStr("name")).filter { it.isNotBlank() }.joinToString(" / ")
                errors += "${who.ifEmpty { "?" }}: ${ex.message}"
            }
        }
        return VaultContent(entries, groups) to errors
    }

    fun entryToJson(e: Entry): JObj {
        val i = e.info
        val info = mutableListOf<Pair<String, Any?>>(
            "secret" to Base32.encode(i.secret),
            "algo" to i.algo.id,
            "digits" to i.digits,
        )
        if (i.type == OtpType.HOTP) info += "counter" to i.counter else info += "period" to i.period
        if (i.type == OtpType.YANDEX || i.type == OtpType.MOTP) info += "pin" to i.pin
        return jsonObject(
            "type" to i.type.id,
            "uuid" to e.uuid,
            "name" to e.name,
            "issuer" to e.issuer,
            "note" to e.note,
            "favorite" to e.favorite,
            "icon" to e.icon?.data,
            "icon_mime" to e.icon?.mime,
            "icon_hash" to e.icon?.hash,
            "info" to jsonObject(*info.toTypedArray()),
            "groups" to e.groups,
        )
    }

    fun entryFromJson(o: JObj): Entry {
        val type = OtpType.of(o.str("type"))
        val i = o.obj("info")
        var secret = Base32.decode(i.str("secret"))
        var algo = Algo.parse(i.optStr("algo") ?: "SHA1")
        // Aegis's own fix-up: only mOTP may use MD5.
        if (type != OtpType.MOTP && algo == Algo.MD5) algo = Algo.SHA1
        if (type == OtpType.MOTP) algo = Algo.MD5
        val digits = i.optInt("digits") ?: OtpInfo.defaultDigits(type)
        if (type == OtpType.YANDEX) secret = Yandex.parseSecret(secret)
        val info = when (type) {
            OtpType.HOTP -> OtpInfo(type, secret, algo, digits, 30, i.long("counter"))
            OtpType.TOTP, OtpType.STEAM -> OtpInfo(type, secret, algo, digits, i.int("period"))
            OtpType.YANDEX -> OtpInfo(type, secret, Algo.SHA256, Yandex_DIGITS, i.optInt("period") ?: 30, pin = i.str("pin"))
            OtpType.MOTP -> OtpInfo(type, secret, Algo.MD5, i.optInt("digits") ?: 6, i.optInt("period") ?: 10, pin = i.str("pin"))
        }
        info.problem()?.let { throw FormatException(it) }
        val icon = o.optStr("icon")?.takeIf { it.isNotEmpty() }?.let { EntryIcon(it, o.optStr("icon_mime"), o.optStr("icon_hash")) }
        val groups = o.optArr("groups")?.items?.mapNotNull { (it as? JStr)?.value }.orEmpty()
        return Entry(
            uuid = o.optStr("uuid") ?: newUuid(),
            name = o.optStr("name") ?: "",
            issuer = o.optStr("issuer") ?: "",
            note = o.optStr("note") ?: "",
            favorite = o.optBool("favorite") ?: false,
            icon = icon,
            groups = groups,
            info = info,
        )
    }

    private const val Yandex_DIGITS = 8
}
