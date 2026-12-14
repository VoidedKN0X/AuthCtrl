package com.vknxworks.authctrl.core

/** A secret, file or link that can't be read, or settings that can't make a code. */
class FormatException(message: String, cause: Throwable? = null) : Exception(message, cause)

/** Base32 (RFC 4648), the encoding of OTP secrets. */
object Base32 {
    private const val ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567"

    /**
     * Decodes [text], forgiving the ways people and apps write secrets: lower case, spaces, dashes and
     * `=` padding are all fine. Any other character is an error.
     */
    fun decode(text: String): ByteArray {
        val clean = StringBuilder(text.length)
        for (ch in text) {
            when {
                ch == ' ' || ch == '-' || ch == '\t' || ch == '\n' || ch == '\r' || ch == '=' -> Unit
                else -> clean.append(ch.uppercaseChar())
            }
        }
        val out = java.io.ByteArrayOutputStream(clean.length * 5 / 8)
        var buffer = 0
        var bits = 0
        for (ch in clean) {
            val v = ALPHABET.indexOf(ch)
            if (v < 0) throw FormatException("Not a Base32 character: '$ch'")
            buffer = (buffer shl 5) or v
            bits += 5
            if (bits >= 8) {
                bits -= 8
                out.write((buffer shr bits) and 0xFF)
            }
        }
        return out.toByteArray()
    }

    /** Encodes [data] without padding, the way Aegis and most authenticator apps write secrets. */
    fun encode(data: ByteArray): String {
        val sb = StringBuilder((data.size * 8 + 4) / 5)
        var buffer = 0
        var bits = 0
        for (b in data) {
            buffer = (buffer shl 8) or (b.toInt() and 0xFF)
            bits += 8
            while (bits >= 5) {
                bits -= 5
                sb.append(ALPHABET[(buffer shr bits) and 31])
            }
        }
        if (bits > 0) sb.append(ALPHABET[(buffer shl (5 - bits)) and 31])
        return sb.toString()
    }
}

/** Lower-case hexadecimal, as used in the Aegis vault header and mOTP secrets. */
object Hex {
    private const val DIGITS = "0123456789abcdef"

    fun encode(data: ByteArray): String {
        val sb = StringBuilder(data.size * 2)
        for (b in data) {
            val v = b.toInt() and 0xFF
            sb.append(DIGITS[v shr 4]).append(DIGITS[v and 15])
        }
        return sb.toString()
    }

    fun decode(text: String): ByteArray {
        val s = text.trim()
        if (s.length % 2 != 0) throw FormatException("Odd number of hex digits")
        val out = ByteArray(s.length / 2)
        for (i in out.indices) {
            val hi = Character.digit(s[2 * i], 16)
            val lo = Character.digit(s[2 * i + 1], 16)
            if (hi < 0 || lo < 0) throw FormatException("Not a hex digit")
            out[i] = ((hi shl 4) or lo).toByte()
        }
        return out
    }
}

/** Standard Base64 with padding (the Aegis vault and 2FAS files). */
object B64 {
    fun encode(data: ByteArray): String = java.util.Base64.getEncoder().encodeToString(data)

    fun decode(text: String): ByteArray = try {
        java.util.Base64.getMimeDecoder().decode(text.trim())
    } catch (e: IllegalArgumentException) {
        throw FormatException("Not Base64", e)
    }

    /** Base64 as found in links: standard or URL-safe alphabet, padding optional. */
    fun decodeLenient(text: String): ByteArray {
        var s = text.trim().replace('-', '+').replace('_', '/').replace(" ", "+")
        while (s.length % 4 != 0) s += "="
        return decode(s)
    }
}
