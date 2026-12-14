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
