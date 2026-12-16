package com.vknxworks.authctrl.core

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OtpTest {
    private val seed20 = "12345678901234567890".toByteArray()
    private val seed32 = "12345678901234567890123456789012".toByteArray()
    private val seed64 = "1234567890123456789012345678901234567890123456789012345678901234".toByteArray()

    /** RFC 4226 appendix D. */
    @Test
    fun hotpRfc4226() {
        val expected = listOf("755224", "287082", "359152", "969429", "338314", "254676", "287922", "162583", "399871", "520489")
        expected.forEachIndexed { counter, code ->
            assertEquals(code, Otp.code(OtpInfo(OtpType.HOTP, seed20, Algo.SHA1, 6, 30, counter.toLong()), 0))
        }
    }

    /** RFC 4226 appendix D: the truncated 31-bit values. */
    @Test
    fun hotpTruncation() {
        val expected = listOf(1284755224, 1094287082, 137359152, 1726969429, 1640338314, 868254676, 1918287922, 82162583, 673399871, 645520489)
        expected.forEachIndexed { counter, value -> assertEquals(value, Otp.truncate(Otp.hmac(Algo.SHA1, seed20, counter.toLong()))) }
    }

    /** RFC 6238 appendix B (8 digits, 30 s). */
    @Test
    fun totpRfc6238() {
        val vectors = listOf(
            Triple(59L, Algo.SHA1, "94287082"), Triple(59L, Algo.SHA256, "46119246"), Triple(59L, Algo.SHA512, "90693936"),
            Triple(1111111109L, Algo.SHA1, "07081804"), Triple(1111111109L, Algo.SHA256, "68084774"), Triple(1111111109L, Algo.SHA512, "25091201"),
            Triple(1111111111L, Algo.SHA1, "14050471"), Triple(1111111111L, Algo.SHA256, "67062674"), Triple(1111111111L, Algo.SHA512, "99943326"),
            Triple(1234567890L, Algo.SHA1, "89005924"), Triple(1234567890L, Algo.SHA256, "91819424"), Triple(1234567890L, Algo.SHA512, "93441116"),
            Triple(2000000000L, Algo.SHA1, "69279037"), Triple(2000000000L, Algo.SHA256, "90698825"), Triple(2000000000L, Algo.SHA512, "38618901"),
            Triple(20000000000L, Algo.SHA1, "65353130"), Triple(20000000000L, Algo.SHA256, "77737706"), Triple(20000000000L, Algo.SHA512, "47863826"),
        )
        for ((t, algo, code) in vectors) {
            val seed = when (algo) { Algo.SHA256 -> seed32; Algo.SHA512 -> seed64; else -> seed20 }
            assertEquals("$algo at $t", code, Otp.code(OtpInfo(OtpType.TOTP, seed, algo, 8, 30), t))
        }
    }

    @Test
    fun totpSixDigitsAndOtherPeriods() {
        // The last six digits of the RFC 6238 values; a 60 s period gives the step of t / 60.
        assertEquals("287082", Otp.code(OtpInfo(OtpType.TOTP, seed20, Algo.SHA1, 6, 30), 59))
        assertEquals(Otp.code(OtpInfo(OtpType.HOTP, seed20, Algo.SHA1, 7, 30, 18518518), 0), Otp.code(OtpInfo(OtpType.TOTP, seed20, Algo.SHA1, 7, 60), 1111111111))
    }

    /** mOTP vectors from Aegis's MOTPTest. */
    @Test
    fun motp() {
        val vectors = listOf(
            listOf(165892298L, "e7d8b6", "1234", "e3152afee62599c8"),
            listOf(123456789L, "4ebfb2", "1234", "e3152afee62599c8"),
            listOf(1659540020L, "ced7b1", "9999", "bbb1912bb5c515be"),
            listOf(1659540022L, "ced7b1", "9999", "bbb1912bb5c515be"),
            listOf(1659539870L, "1a14f8", "9999", "bbb1912bb5c515be"),
            listOf(1659539878L, "1a14f8", "9999", "bbb1912bb5c515be"),
        )
        for (v in vectors) {
            val info = OtpInfo(OtpType.MOTP, Hex.decode(v[3] as String), Algo.MD5, 6, 10, pin = v[2] as String)
            assertEquals(v[1], Otp.code(info, v[0] as Long))
        }
    }

    /** Yandex vectors from Aegis's YAOTPTest. */
    @Test
    fun yandex() {
        val vectors = listOf(
            listOf("5239", "6SB2IKNM6OBZPAVBVTOHDKS4FAAAAAAADFUTQMBTRY", 1641559648L, "umozdicq"),
            listOf("7586", "LA2V6KMCGYMWWVEW64RNP3JA3IAAAAAAHTSG4HRZPI", 1581064020L, "oactmacq"),
            listOf("7586", "LA2V6KMCGYMWWVEW64RNP3JA3IAAAAAAHTSG4HRZPI", 1581090810L, "wemdwrix"),
            listOf("5210481216086702", "JBGSAU4G7IEZG6OY4UAXX62JU4AAAAAAHTSG4HXU3M", 1581091469L, "dfrpywob"),
            listOf("5210481216086702", "JBGSAU4G7IEZG6OY4UAXX62JU4AAAAAAHTSG4HXU3M", 1581093059L, "vunyprpd"),
        )
        for (v in vectors) {
            val secret = Yandex.parseSecret(Base32.decode(v[1] as String))
            val info = OtpInfo(OtpType.YANDEX, secret, Algo.SHA256, 8, 30, pin = v[0] as String)
            assertEquals(v[3], Otp.code(info, v[2] as Long))
        }
    }

    /** Yandex secret checksums, from Aegis's YandexInfoTest. */
    @Test
    fun yandexChecksum() {
        assertNotNull(Yandex.parseSecret(Base32.decode("LA2V6KMCGYMWWVEW64RNP3JA3IAAAAAAHTSG4HRZPI")))
        assertEquals(16, Yandex.parseSecret(Base32.decode("LA2V6KMCGYMWWVEW64RNP3JA3I")).size)
        assertFalse(Yandex.checksumValid(Base32.decode("AA2V6KMCGYMWWVEW64RNP3JA3IAAAAAAHTSG4HRZPI")))
        assertThrows { Yandex.parseSecret(Base32.decode("AA2V6KMCGYMWWVEW64RNP3JA3IAAAAAAHTSG4HRZPI")) }
        assertThrows { Yandex.parseSecret(Base32.decode("AA2V6KMCGJA3IAAAAAAHTSG4HRZPI")) }
    }

    /**
     * Steam Guard: TOTP (SHA-1, 30 s) with Steam's 26-letter alphabet, 5 characters. Expected values worked out
     * independently with Python's hmac module (no Steam test vectors are published).
     */
    @Test
    fun steam() {
        val secret = Base32.decode("JRZCL47CMXVOQMNPZR2F7J4RGI")
        val expected = mapOf(0L to "C2F47", 59L to "9WW3X", 1111111109L to "T73T6", 1234567890L to "WR5P6", 2000000000L to "G7879")
        for ((t, code) in expected) assertEquals(code, Otp.code(OtpInfo(OtpType.STEAM, secret, Algo.SHA1, 5, 30), t))
    }

    /** The codes screen makes a code once per step, from the step's first second: the same code as at any moment in it. */
    @Test
    fun stepStartGivesTheCodeOfTheWholeStep() {
        val infos = listOf(
            OtpInfo(OtpType.TOTP, seed20, Algo.SHA1, 6, 30),
            OtpInfo(OtpType.TOTP, seed32, Algo.SHA256, 8, 60),
            OtpInfo(OtpType.TOTP, seed20, Algo.SHA1, 6, 7),
            OtpInfo(OtpType.STEAM, Base32.decode("JRZCL47CMXVOQMNPZR2F7J4RGI"), Algo.SHA1, 5, 30),
            OtpInfo(OtpType.MOTP, Hex.decode("bbb1912bb5c515be"), Algo.MD5, 6, 10, pin = "9999"),
            OtpInfo(OtpType.YANDEX, Yandex.parseSecret(Base32.decode("LA2V6KMCGYMWWVEW64RNP3JA3IAAAAAAHTSG4HRZPI")), Algo.SHA256, 8, 30, pin = "7586"),
        )
        for (info in infos) {
            for (t in listOf(0L, 1L, 29L, 30L, 59L, 1581064020L, 1659540022L, 1765843199L, 1765843200L, 1765843217L)) {
                val step = Otp.step(t, info.period)
                assertEquals("$info at $t", Otp.code(info, t), Otp.code(info, Otp.stepStart(info, step)))
                // The "next code" line: the step after this one.
                assertEquals("$info next at $t", Otp.code(info, t + info.period), Otp.code(info, Otp.stepStart(info, step + 1)))
            }
        }
        // Counter-based: the time plays no part.
        val hotp = OtpInfo(OtpType.HOTP, seed20, Algo.SHA1, 6, 30, 3)
        assertEquals(0L, Otp.stepStart(hotp, 3))
        assertEquals("969429", Otp.code(hotp, Otp.stepStart(hotp, hotp.counter)))
    }

    @Test
    fun remainingTime() {
        val info = OtpInfo(OtpType.TOTP, seed20, Algo.SHA1, 6, 30)
        assertEquals(30L to 1f, Otp.remaining(info, 60_000))
        val (s, f) = Otp.remaining(info, 75_500)
        assertEquals(15L, s)
        assertTrue(f > 0.48f && f < 0.49f)
    }

    @Test
    fun invalidSettingsAreRefused() {
        assertThrows { Otp.code(OtpInfo(OtpType.TOTP, ByteArray(0)), 0) }
        assertThrows { Otp.code(OtpInfo(OtpType.TOTP, seed20, Algo.SHA1, 6, 0), 0) }
        assertThrows { Otp.code(OtpInfo(OtpType.MOTP, seed20, Algo.MD5, 6, 10, pin = null), 0) }
        assertThrows { Otp.code(OtpInfo(OtpType.TOTP, seed20, Algo.MD5, 6, 30), 0) }
    }

    /** RFC 4648 section 10. */
    @Test
    fun base32Rfc4648() {
        val vectors = listOf("" to "", "f" to "MY", "fo" to "MZXQ", "foo" to "MZXW6", "foob" to "MZXW6YQ", "fooba" to "MZXW6YTB", "foobar" to "MZXW6YTBOI")
        for ((plain, enc) in vectors) {
            assertEquals(enc, Base32.encode(plain.toByteArray()))
            assertArrayEquals(plain.toByteArray(), Base32.decode(enc))
        }
        assertArrayEquals("foobar".toByteArray(), Base32.decode("MZXW6YTBOI======"))
        assertArrayEquals("foobar".toByteArray(), Base32.decode("mzxw 6ytb-oi"))
        assertThrows { Base32.decode("MZXW1") }
    }

    @Test
    fun hex() {
        assertEquals("00ff10ab", Hex.encode(byteArrayOf(0, -1, 16, -85)))
        assertArrayEquals(byteArrayOf(0, -1, 16, -85), Hex.decode("00FF10ab"))
        assertThrows { Hex.decode("abc") }
    }
}

fun assertThrows(block: () -> Unit) {
    var thrown = false
    try {
        block()
    } catch (e: Exception) {
        thrown = true
    }
    assertTrue("Expected an exception", thrown)
}
