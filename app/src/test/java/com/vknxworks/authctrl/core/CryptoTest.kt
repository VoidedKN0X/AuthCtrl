package com.vknxworks.authctrl.core

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CryptoTest {
    /** RFC 7914 section 12 (the 2^20 vector needs 1 GiB and is left out). */
    @Test
    fun scryptRfc7914() {
        assertEquals(
            "77d6576238657b203b19ca42c18a0497f16b4844e3074ae8dfdffa3fede21442fcd0069ded0948f8326a753a0fc81f17e8d3e0fb2e0d3628cf35e20c38d18906",
            Hex.encode(Scrypt.derive(ByteArray(0), ByteArray(0), 16, 1, 1, 64)),
        )
        assertEquals(
            "fdbabe1c9d3472007856e7190d01e9fe7c6ad7cbc8237830e77376634b3731622eaf30d92e22a3886ff109279d9830dac727afb94a83ee6d8360cbdfa2cc0640",
            Hex.encode(Scrypt.derive("password".toByteArray(), "NaCl".toByteArray(), 1024, 8, 16, 64)),
        )
        assertEquals(
            "7023bdcb3afd7348461c06cd81fd38ebfda8fbba904f8e3ea9b543f6545da1f2d5432955613f0fcf62d49705242a9af9e61e85dc0d651e40dfcf017b45575887",
            Hex.encode(Scrypt.derive("pleaseletmein".toByteArray(), "SodiumChloride".toByteArray(), 16384, 8, 1, 64)),
        )
    }

    /** RFC 7914 section 11 (PBKDF2-HMAC-SHA256). */
    @Test
    fun pbkdf2Rfc7914() {
        assertEquals(
            "55ac046e56e3089fec1691c22544b605f94185216dde0465e68b9d57c20dacbc49ca9cccf179b645991664b39d77ef317c71b845b1e30bd509112041d3a19783",
            Hex.encode(Pbkdf2Sha256.derive("passwd".toByteArray(), "salt".toByteArray(), 1, 64)),
        )
        assertEquals(
            "4ddcd8f60b98be21830cee5ef22701f9641a4418d04c0414aeff08876b34ab56a1d425a1225833549adb841b51c9b3176a272bdebba1d078478f62b397f33c8d",
            Hex.encode(Pbkdf2Sha256.derive("Password".toByteArray(), "NaCl".toByteArray(), 80000, 64)),
        )
        // The javax.crypto version used by the importers gives the same.
        assertEquals(
            "4ddcd8f60b98be21830cee5ef22701f9641a4418d04c0414aeff08876b34ab56a1d425a1225833549adb841b51c9b3176a272bdebba1d078478f62b397f33c8d",
            Hex.encode(Importers.pbkdf2("HmacSHA256", "Password".toByteArray(), "NaCl".toByteArray(), 80000, 64)),
        )
    }

    /** RFC 6070 (PBKDF2-HMAC-SHA1, used by andOTP). */
    @Test
    fun pbkdf2Sha1Rfc6070() {
        assertEquals("0c60c80f961f0e71f3a9b524af6012062fe037a6", Hex.encode(Importers.pbkdf2("HmacSHA1", "password".toByteArray(), "salt".toByteArray(), 1, 20)))
        assertEquals("4b007901b765489abead49d926f721d065a429c1", Hex.encode(Importers.pbkdf2("HmacSHA1", "password".toByteArray(), "salt".toByteArray(), 4096, 20)))
        assertEquals(
            "3d2eec4fe41c849b80c8d83662c0e44a8b291a964cf2f07038",
            Hex.encode(Importers.pbkdf2("HmacSHA1", "passwordPASSWORDpassword".toByteArray(), "saltSALTsaltSALTsaltSALTsaltSALTsalt".toByteArray(), 4096, 25)),
        )
    }

    /** RFC 4231 test case 2 (HMAC-SHA256 with a short key). */
    @Test
    fun hmacSha256Rfc4231() {
        assertEquals(
            "5bdcc146bf60754e6a042426089575c75a003f089d2739839dec58b964ec3843",
            Hex.encode(Pbkdf2Sha256.hmac("Jefe".toByteArray(), "what do ya want for nothing?".toByteArray())),
        )
    }

    @Test
    fun gcmSealAndOpen() {
        val key = AegisFormat.newMasterKey()
        val plain = "secret codes".toByteArray()
        val (ct, params) = AegisFormat.seal(key, plain)
        assertEquals(12, params.nonce.size)
        assertEquals(16, params.tag.size)
        assertArrayEquals(plain, AegisFormat.open(key, ct, params))
        val other = AegisFormat.newMasterKey()
        assertThrows { AegisFormat.open(other, ct, params) }
        ct[0] = (ct[0].toInt() xor 1).toByte()
        assertThrows { AegisFormat.open(key, ct, params) }
    }

    /** A password slot opens with its password only, and the master key comes back unchanged. */
    @Test
    fun passwordSlot() {
        val master = AegisFormat.newMasterKey()
        // Small scrypt cost to keep the test quick; the format and the code path are the same.
        val slot = AegisFormat.passwordSlot(master, "correct horse".toCharArray(), n = 1024)
        val file = AegisFormat.encrypt(VaultContent(), master, listOf(slot))
        assertArrayEquals(master, AegisFormat.unlockWithPassword(file, "correct horse".toCharArray()))
        assertNull(AegisFormat.unlockWithPassword(file, "wrong horse".toCharArray()))
        assertNotEquals(Hex.encode(master), Hex.encode(slot.key))
    }

    @Test
    fun defaultScryptParametersAreAegis() {
        assertEquals(32768, AegisFormat.SCRYPT_N)
        assertEquals(8, AegisFormat.SCRYPT_R)
        assertEquals(1, AegisFormat.SCRYPT_P)
    }
}
