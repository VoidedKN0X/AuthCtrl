package com.vknxworks.authctrl.core

import java.nio.ByteBuffer
import java.security.MessageDigest
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/** The kinds of one-time code AuthCtrl makes. [id] is the name in the Aegis vault format. */
enum class OtpType(val id: String) {
    TOTP("totp"),
    HOTP("hotp"),
    STEAM("steam"),
    YANDEX("yandex"),
    MOTP("motp");

    /** Codes that change with the clock (all but HOTP). */
    val timeBased: Boolean get() = this != HOTP

    companion object {
        fun of(id: String): OtpType = entries.firstOrNull { it.id == id.lowercase() } ?: throw FormatException("Unknown code type \"$id\"")
    }
}

/** Hash functions. [id] is the name in the Aegis vault format and in otpauth links. MD5 is for mOTP only. */
enum class Algo(val id: String, val hmac: String) {
    SHA1("SHA1", "HmacSHA1"),
    SHA256("SHA256", "HmacSHA256"),
    SHA512("SHA512", "HmacSHA512"),
    MD5("MD5", "HmacMD5");

    companion object {
        /** Reads "SHA1", "sha-1", "HmacSHA1" and the like. */
        fun parse(text: String): Algo {
            val t = text.trim().uppercase().removePrefix("HMAC").replace("-", "").replace("_", "")
            return entries.firstOrNull { it.id == t } ?: throw FormatException("Unknown hash \"$text\"")
        }
    }
}

/**
 * Everything needed to make the codes of one account.
 * - [period]: seconds per code for the time-based types (Yandex and Steam 30, mOTP 10).
 * - [counter]: HOTP only, the counter of the next code.
 * - [pin]: Yandex and mOTP only.
 */
class OtpInfo(
    val type: OtpType,
    val secret: ByteArray,
    val algo: Algo = if (type == OtpType.YANDEX) Algo.SHA256 else if (type == OtpType.MOTP) Algo.MD5 else Algo.SHA1,
    val digits: Int = defaultDigits(type),
    val period: Int = defaultPeriod(type),
    val counter: Long = 0,
    val pin: String? = null,
) {
    fun copy(
        type: OtpType = this.type,
        secret: ByteArray = this.secret,
        algo: Algo = this.algo,
        digits: Int = this.digits,
        period: Int = this.period,
        counter: Long = this.counter,
        pin: String? = this.pin,
    ) = OtpInfo(type, secret, algo, digits, period, counter, pin)

    /** Why these settings can't make a code, or null when they can. */
    fun problem(): String? = when {
        secret.isEmpty() -> "The secret is empty"
        digits !in 1..10 -> "Unsupported number of digits: $digits"
        type.timeBased && period <= 0 -> "The period must be at least one second"
        counter < 0 -> "The counter can't be negative"
        type == OtpType.YANDEX && secret.size != Yandex.SECRET_LENGTH -> "A Yandex secret has 16 bytes"
        (type == OtpType.YANDEX || type == OtpType.MOTP) && pin.isNullOrEmpty() -> "This type needs a PIN"
        type == OtpType.MOTP && algo != Algo.MD5 -> "mOTP uses MD5"
        type != OtpType.MOTP && algo == Algo.MD5 -> "MD5 is only for mOTP"
        else -> null
    }

    override fun equals(other: Any?): Boolean = other is OtpInfo && type == other.type && secret.contentEquals(other.secret) &&
        algo == other.algo && digits == other.digits && period == other.period && counter == other.counter && pin == other.pin

    override fun hashCode(): Int = (type.hashCode() * 31 + secret.contentHashCode()) * 31 + digits

    override fun toString(): String = "OtpInfo(${type.id}, ${algo.id}, $digits digits, period $period, counter $counter)"

    companion object {
        fun defaultDigits(type: OtpType) = when (type) {
            OtpType.STEAM -> 5
            OtpType.YANDEX -> 8
            else -> 6
        }

        fun defaultPeriod(type: OtpType) = if (type == OtpType.MOTP) 10 else 30
    }
}

/** Makes one-time codes: RFC 4226 (HOTP), RFC 6238 (TOTP), Steam Guard, Yandex and mOTP. */
object Otp {
    /**
     * How long to wait at [nowMs] so that the next look at the clock falls just after the next full second (never
     * less than a few milliseconds, so a clock that was read exactly on the second doesn't tick twice).
     */
    fun untilNextSecond(nowMs: Long): Long = 1000 - Math.floorMod(nowMs, 1000L) + 5

    private const val STEAM_ALPHABET = "23456789BCDFGHJKMNPQRTVWXY"

    /** The code for [info] at [unixSeconds] (time-based types) or at its counter (HOTP). */
    fun code(info: OtpInfo, unixSeconds: Long): String {
        info.problem()?.let { throw FormatException(it) }
        return when (info.type) {
            OtpType.HOTP -> decimal(truncate(hmac(info.algo, info.secret, info.counter)), info.digits)
            OtpType.TOTP -> decimal(truncate(hmac(info.algo, info.secret, step(unixSeconds, info.period))), info.digits)
            OtpType.STEAM -> steam(truncate(hmac(info.algo, info.secret, step(unixSeconds, info.period))), info.digits)
            OtpType.YANDEX -> Yandex.code(info.secret, info.pin!!, info.digits, info.period, unixSeconds)
            OtpType.MOTP -> motp(info.secret, info.pin!!, info.digits, info.period, unixSeconds)
        }
    }

    /** Seconds until the current code of a time-based [info] changes, and its share of the period left (1 = fresh). */
    fun remaining(info: OtpInfo, unixMillis: Long): Pair<Long, Float> {
        val periodMs = info.period * 1000L
        val left = periodMs - Math.floorMod(unixMillis, periodMs)
        return ((left + 999) / 1000) to (left.toFloat() / periodMs)
    }

    fun step(unixSeconds: Long, period: Int): Long = Math.floorDiv(unixSeconds, period.toLong())

    /**
     * The first second of [step] for a time-based [info] (0 for a counter-based one, which ignores the time): what
     * [code] gives for it is the code for the whole step. Lets a screen make the code once per step instead of from
     * a running clock.
     */
    fun stepStart(info: OtpInfo, step: Long): Long = if (info.type.timeBased) step * info.period else 0L

    fun hmac(algo: Algo, key: ByteArray, counter: Long): ByteArray {
        val mac = Mac.getInstance(algo.hmac)
        mac.init(SecretKeySpec(key, "RAW"))
        return mac.doFinal(ByteBuffer.allocate(8).putLong(counter).array())
    }

    /** RFC 4226 dynamic truncation: 31 bits from the offset in the last nibble. */
    fun truncate(hash: ByteArray): Int {
        val o = hash[hash.size - 1].toInt() and 0xF
        return ((hash[o].toInt() and 0x7F) shl 24) or ((hash[o + 1].toInt() and 0xFF) shl 16) or
            ((hash[o + 2].toInt() and 0xFF) shl 8) or (hash[o + 3].toInt() and 0xFF)
    }

    private fun decimal(code: Int, digits: Int): String {
        var mod = 1L
        repeat(digits) { mod *= 10 }
        return (code.toLong() % mod).toString().padStart(digits, '0')
    }

    private fun steam(code: Int, digits: Int): String {
        var c = code
        val sb = StringBuilder(digits)
        repeat(digits) {
            sb.append(STEAM_ALPHABET[c % STEAM_ALPHABET.length])
            c /= STEAM_ALPHABET.length
        }
        return sb.toString()
    }

    /** Mobile-OTP: MD5 of the time step, the secret in hex and the PIN; the first [digits] hex characters. */
    private fun motp(secret: ByteArray, pin: String, digits: Int, period: Int, unixSeconds: Long): String {
        val text = step(unixSeconds, period).toString() + Hex.encode(secret) + pin
        val digest = MessageDigest.getInstance("MD5").digest(text.toByteArray(Charsets.UTF_8))
        return Hex.encode(digest).substring(0, digits.coerceAtMost(32))
    }
}

/** Yandex Key codes (8 lower-case letters from SHA-256 over the PIN and secret). */
object Yandex {
    const val SECRET_LENGTH = 16
    const val SECRET_FULL_LENGTH = 26

    /**
     * Yandex secrets are 16 bytes; the 26-byte form typed in by hand carries a checksum, which is checked and
     * then dropped. Anything else is an error.
     */
    fun parseSecret(secret: ByteArray): ByteArray {
        if (secret.size == SECRET_LENGTH) return secret
        if (secret.size != SECRET_FULL_LENGTH) throw FormatException("A Yandex secret has 16 or 26 bytes, not ${secret.size}")
        if (!checksumValid(secret)) throw FormatException("The Yandex secret's checksum is wrong")
        return secret.copyOfRange(0, SECRET_LENGTH)
    }

    /** The 12-bit checksum at the end of a 26-byte secret (a CRC-like reduction with the polynomial 0x18F3). */
    fun checksumValid(secret: ByteArray): Boolean {
        val n = secret.size
        val original = ((secret[n - 2].toInt() and 0x0F) shl 8) or (secret[n - 1].toInt() and 0xFF)
        var accum = 0
        var accumBits = 0
        var totalBits = n * 8 - 12
        var index = 0
        var bitsLeftInByte = 8
        while (totalBits > 0) {
            var need = 13 - accumBits
            if (totalBits < need) need = totalBits
            while (need > 0) {
                var cur = secret[index].toInt() and ((1 shl bitsLeftInByte) - 1) and 0xFF
                val take = minOf(need, bitsLeftInByte)
                cur = cur shr (bitsLeftInByte - take)
                accum = ((accum shl take) or cur) and 0xFFFF
                totalBits -= take
                need -= take
                bitsLeftInByte -= take
                accumBits += take
                if (bitsLeftInByte == 0) {
                    index++
                    bitsLeftInByte = 8
                }
            }
            if (accumBits == 13) accum = accum xor 0x18F3
            accumBits = 16 - leadingZeros16(accum)
        }
        return accum == original
    }

    private fun leadingZeros16(v: Int): Int = if (v == 0) 16 else Integer.numberOfLeadingZeros(v and 0xFFFF) - 16

    fun code(secret: ByteArray, pin: String, digits: Int, period: Int, unixSeconds: Long): String {
        var key = MessageDigest.getInstance("SHA-256").digest(pin.toByteArray(Charsets.UTF_8) + secret)
        if (key[0].toInt() == 0) key = key.copyOfRange(1, key.size)
        val hash = Otp.hmac(Algo.SHA256, key, Otp.step(unixSeconds, period))
        val o = hash[hash.size - 1].toInt() and 0xF
        hash[o] = (hash[o].toInt() and 0x7F).toByte()
        var code = ByteBuffer.wrap(hash, o, 8).long
        var mod = 1L
        repeat(digits) { mod *= 26 }
        code %= mod
        val chars = CharArray(digits)
        for (i in digits - 1 downTo 0) {
            chars[i] = ('a' + (code % 26).toInt())
            code /= 26
        }
        return String(chars)
    }
}
