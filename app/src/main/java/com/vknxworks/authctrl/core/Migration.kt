package com.vknxworks.authctrl.core

/**
 * Google Authenticator's "Transfer accounts" QR codes: `otpauth-migration://offline?data=...`, a Base64
 * protocol buffer (MigrationPayload). Read with a small hand-written protobuf reader; no protobuf library.
 *
 * MigrationPayload: 1 = OtpParameters (repeated), 2 = version, 3 = batch_size, 4 = batch_index, 5 = batch_id.
 * OtpParameters: 1 secret (bytes), 2 name, 3 issuer, 4 algorithm (1 SHA1, 2 SHA256, 3 SHA512, 4 MD5),
 * 5 digits (1 six, 2 eight), 6 type (1 HOTP, 2 TOTP), 7 counter.
 */
object Migration {
    data class Batch(val entries: List<Entry>, val index: Int, val size: Int, val id: Int)

    /** Accounts per QR code when exporting, as Aegis does (keeps each code small enough to scan easily). */
    const val PER_CODE = 10

    /**
     * Whether Google Authenticator can take [e]: TOTP with a 30-second period or HOTP, 6 digits, SHA-1 (the same
     * rule as Aegis's export; Google Authenticator ignores other settings and would show wrong codes).
     */
    fun exportable(e: Entry): Boolean {
        val i = e.info
        return (i.type == OtpType.HOTP || (i.type == OtpType.TOTP && i.period == 30)) && i.digits == 6 && i.algo == Algo.SHA1
    }

    /** `otpauth-migration://` links for [entries] (only the [exportable] ones), [PER_CODE] per link, one batch. */
    fun build(entries: List<Entry>, batchId: Int = java.security.SecureRandom().nextInt(Int.MAX_VALUE)): List<String> {
        val chunks = entries.filter { exportable(it) }.chunked(PER_CODE)
        return chunks.mapIndexed { index, chunk ->
            val w = ProtoWriter()
            for (e in chunk) w.bytes(1, params(e))
            w.varint(2, 1)
            w.varint(3, chunks.size.toLong())
            w.varint(4, index.toLong())
            w.varint(5, batchId.toLong())
            val data = java.util.Base64.getEncoder().encodeToString(w.toByteArray())
            "${OtpUri.SCHEME_MIGRATION}://offline?data=" + java.net.URLEncoder.encode(data, "UTF-8")
        }
    }

    private fun params(e: Entry): ByteArray {
        val w = ProtoWriter()
        w.bytes(1, e.info.secret)
        w.bytes(2, e.name.toByteArray(Charsets.UTF_8))
        w.bytes(3, e.issuer.toByteArray(Charsets.UTF_8))
        w.varint(4, 1) // SHA1
        w.varint(5, 1) // six digits
        if (e.info.type == OtpType.HOTP) {
            w.varint(6, 1)
            w.varint(7, e.info.counter)
        } else {
            w.varint(6, 2)
        }
        return w.toByteArray()
    }

    fun parse(uri: String): Batch {
        val link = Link.parse(uri.trim())
        if (link.scheme != OtpUri.SCHEME_MIGRATION) throw FormatException("Not a Google Authenticator transfer link")
        if (link.host != "offline") throw FormatException("Unsupported transfer link")
        // The data parameter is Base64; '+' arrives as a space when the link wasn't encoded.
        val raw = link.query["data"] ?: throw FormatException("The transfer link has no data")
        return parsePayload(B64.decodeLenient(raw))
    }

    fun parsePayload(bytes: ByteArray): Batch {
        val r = ProtoReader(bytes)
        val entries = ArrayList<Entry>()
        var index = 0
        var size = 1
        var id = 0
        while (r.hasMore()) {
            val (field, wire) = r.tag()
            when {
                field == 1 && wire == 2 -> entries += parseParams(r.bytes())
                field == 3 && wire == 0 -> size = r.varint().toInt()
                field == 4 && wire == 0 -> index = r.varint().toInt()
                field == 5 && wire == 0 -> id = r.varint().toInt()
                else -> r.skip(wire)
            }
        }
        return Batch(entries, index, size, id)
    }

    private fun parseParams(bytes: ByteArray): Entry {
        val r = ProtoReader(bytes)
        var secret = ByteArray(0)
        var name = ""
        var issuer = ""
        var algo = 0L
        var digits = 0L
        var type = 0L
        var counter = 0L
        while (r.hasMore()) {
            val (field, wire) = r.tag()
            when {
                field == 1 && wire == 2 -> secret = r.bytes()
                field == 2 && wire == 2 -> name = String(r.bytes(), Charsets.UTF_8)
                field == 3 && wire == 2 -> issuer = String(r.bytes(), Charsets.UTF_8)
                field == 4 && wire == 0 -> algo = r.varint()
                field == 5 && wire == 0 -> digits = r.varint()
                field == 6 && wire == 0 -> type = r.varint()
                field == 7 && wire == 0 -> counter = r.varint()
                else -> r.skip(wire)
            }
        }
        if (secret.isEmpty()) throw FormatException("An account in the transfer has no secret")
        val a = when (algo) {
            0L, 1L -> Algo.SHA1
            2L -> Algo.SHA256
            3L -> Algo.SHA512
            else -> throw FormatException("Unsupported hash in the transfer: $algo")
        }
        val d = when (digits) {
            0L, 1L -> 6
            2L -> 8
            else -> throw FormatException("Unsupported digits in the transfer: $digits")
        }
        val t = when (type) {
            0L, 2L -> OtpType.TOTP
            1L -> OtpType.HOTP
            else -> throw FormatException("Unsupported code type in the transfer: $type")
        }
        // Like Aegis: an "Issuer:Account" name without a separate issuer is split.
        val colon = name.indexOf(':')
        if (issuer.isEmpty() && colon >= 0) {
            issuer = name.substring(0, colon)
            name = name.substring(colon + 1)
        }
        return Entry(name = name, issuer = issuer, info = OtpInfo(t, secret, a, d, 30, if (t == OtpType.HOTP) counter else 0L))
    }
}

/** Reads protocol buffer wire format: varints and length-delimited fields. */
internal class ProtoReader(private val b: ByteArray) {
    private var i = 0

    fun hasMore() = i < b.size

    fun tag(): Pair<Int, Int> {
        val t = varint()
        return (t ushr 3).toInt() to (t and 7).toInt()
    }

    fun varint(): Long {
        var shift = 0
        var result = 0L
        while (true) {
            if (i >= b.size) throw FormatException("Damaged transfer data")
            val v = b[i++].toInt() and 0xFF
            result = result or ((v and 0x7F).toLong() shl shift)
            if (v and 0x80 == 0) return result
            shift += 7
            if (shift > 63) throw FormatException("Damaged transfer data")
        }
    }

    fun bytes(): ByteArray {
        val len = varint()
        if (len < 0 || i + len > b.size) throw FormatException("Damaged transfer data")
        val out = b.copyOfRange(i, i + len.toInt())
        i += len.toInt()
        return out
    }

    fun skip(wire: Int) {
        when (wire) {
            0 -> varint()
            1 -> i += 8
            2 -> bytes()
            5 -> i += 4
            else -> throw FormatException("Damaged transfer data")
        }
        if (i > b.size) throw FormatException("Damaged transfer data")
    }
}

/** Writes protocol buffer wire format: varints and length-delimited fields. */
internal class ProtoWriter {
    private val out = java.io.ByteArrayOutputStream()

    private fun raw(v: Long) {
        var x = v
        while (true) {
            if (x and 0x7FL.inv() == 0L) { out.write(x.toInt()); return }
            out.write(((x and 0x7F) or 0x80).toInt())
            x = x ushr 7
        }
    }

    fun varint(field: Int, v: Long) { raw((field.toLong() shl 3) or 0); raw(v) }

    fun bytes(field: Int, b: ByteArray) { raw((field.toLong() shl 3) or 2); raw(b.size.toLong()); out.write(b) }

    fun toByteArray(): ByteArray = out.toByteArray()
}
