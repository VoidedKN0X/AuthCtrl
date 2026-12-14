package com.vknxworks.authctrl.core

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

private fun plain(name: String): ImportResult {
    val step = Importers.read(resource(name))
    if (step !is ImportStep.Done) fail("Expected a plain file: $name")
    return (step as ImportStep.Done).result
}

private fun encrypted(name: String, password: String = "test"): ImportResult {
    val step = Importers.read(resource(name))
    if (step !is ImportStep.NeedsPassword) fail("Expected an encrypted file: $name")
    return (step as ImportStep.NeedsPassword).decrypt(password.toCharArray())
}

private fun wrongPassword(name: String) {
    val step = Importers.read(resource(name)) as ImportStep.NeedsPassword
    try {
        step.decrypt("wrong password".toCharArray())
        fail("A wrong password opened $name")
    } catch (e: WrongPassword) {
    }
}

private fun groupNames(r: ImportResult, e: Entry): List<String> = e.groups.map { id -> r.groups.first { it.uuid == id }.name }

/** Every new importer against real export files (Aegis's and Stratum's test data). */
class MoreImportersTest {
    @Test fun blake2bAndArgon2idVectors() {
        // RFC 7693 appendix A: BLAKE2b-512("abc").
        assertEquals(
            "ba80a53f981c4d0d6a2797b69f12f6e94c212f14685ac4b74b12bb6fdbffa2d17d87c5392aab792dc252d5de4533cc9518d38aa8dbf1925ab92386edd4009923",
            Hex.encode(Blake2b.hash("abc".toByteArray())),
        )
        // RFC 9106 section 5.3: Argon2id, t=3, m=32 KiB, p=4, with secret and associated data.
        val tag = Argon2id.hash(ByteArray(32) { 1 }, ByteArray(16) { 2 }, 3, 32, 4, 32, ByteArray(8) { 3 }, ByteArray(12) { 4 })
        assertEquals("0d640df58d78766c08c037a34a8b53c9d01ef0452d75b65eb52520e96b01e659", Hex.encode(tag))
    }

    /** FreeOTP stores the counter one lower than the other apps (as Aegis's test notes). */
    private val freeOtpCounter = { v: Vectors.V -> if (v.type == OtpType.HOTP) v.copy(periodOrCounter = v.periodOrCounter - 1) else v }

    @Test fun freeOtpXml() {
        val r = plain("freeotp.xml")
        assertEquals(ImportFormat.FREEOTP, r.format)
        assertEquals(emptyList<String>(), r.errors)
        Vectors.check(r.entries, freeOtpCounter)
    }

    @Test fun freeOtpPlus() {
        val r = plain("freeotp_plus.json")
        assertEquals(ImportFormat.FREEOTP_PLUS, r.format)
        assertEquals(emptyList<String>(), r.errors)
        Vectors.check(r.entries, freeOtpCounter)
        val s = plain("stratum/freeotpplus.json")
        assertEquals(emptyList<String>(), s.errors)
        assertTrue(s.entries.isNotEmpty())
    }

    @Test fun freeOtp2Backups() {
        for (f in listOf("freeotp_v2_api23.xml", "freeotp_v2_api25.xml", "freeotp_v2_api27.xml", "freeotp_v2_api34.xml", "freeotp_v2_null_algo.xml")) {
            val r = encrypted(f)
            assertEquals(f, emptyList<String>(), r.errors)
            assertEquals(ImportFormat.FREEOTP, r.format)
            Vectors.check(r.entries)
        }
        wrongPassword("freeotp_v2_api34.xml")
        val s = encrypted("stratum/freeotp.bin")
        assertEquals(emptyList<String>(), s.errors)
        assertTrue(s.entries.isNotEmpty())
    }

    @Test fun derNonce() {
        val nonce = ByteArray(12) { it.toByte() }
        assertArrayEquals(nonce, MoreImporters.derNonce(byteArrayOf(0x30, 17, 0x04, 12) + nonce + byteArrayOf(0x02, 1, 16)))
        assertArrayEquals(nonce, MoreImporters.derNonce(byteArrayOf(0x04, 12) + nonce))
    }

    @Test fun bitwarden() {
        for (f in listOf("bitwarden.json", "bitwarden.csv")) {
            val r = plain(f)
            assertEquals(ImportFormat.BITWARDEN, r.format)
            assertEquals(f, emptyList<String>(), r.errors)
            // As in Aegis's test: Steam entries only need the right secret.
            for (e in r.entries) {
                if (e.info.type == OtpType.STEAM) Vectors.bySecret(e.info.secret) else Vectors.check(listOf(e))
            }
        }
        // Stratum's export: 8 logins with a TOTP field (one a bare secret, one steam://), 3 in the folder "My Folder".
        val s = plain("stratum/bitwarden.unencrypted.json")
        assertEquals(emptyList<String>(), s.errors)
        assertEquals(8, s.entries.size)
        assertEquals(listOf("My Folder"), s.groups.map { it.name })
        assertEquals(3, s.entries.count { it.groups.isNotEmpty() })
        val bare = s.entries.first { Base32.encode(it.info.secret) == "JOR2VZXMNHACFNLRAOACFFRDRYAOFMLB" }
        assertEquals(OtpType.TOTP, bare.info.type)
        assertEquals("Secret", bare.issuer)
        assertTrue(s.entries.first { it.issuer == "Long" }.favorite)
        assertEquals(OtpType.STEAM, s.entries.first { it.issuer == "Steam" }.info.type)
    }

    @Test fun ente() {
        val r = plain("ente_auth.txt")
        assertEquals(ImportFormat.ENTE, r.format)
        assertEquals(emptyList<String>(), r.errors)
        Vectors.check(r.entries)
        assertEquals(emptyList<Group>(), r.groups)
        assertEquals(emptyList<String>(), plain("stratum/ente.unencrypted.txt").errors)
    }

    @Test fun proton() {
        val r = plain("proton_authenticator.json")
        assertEquals(ImportFormat.PROTON, r.format)
        assertEquals(emptyList<String>(), r.errors)
        Vectors.check(r.entries)
        val e = encrypted("proton_authenticator_encrypted.json")
        assertEquals(emptyList<String>(), e.errors)
        // Proton Authenticator forgets the name and issuer of Steam entries.
        Vectors.check(e.entries) { v -> if (v.type == OtpType.STEAM) v.copy(name = "", issuer = "Steam") else v }
        wrongPassword("proton_authenticator_encrypted.json")
        val s = plain("stratum/protonauthenticator.json")
        assertEquals(emptyList<String>(), s.errors)
        assertEquals(7, s.entries.size)
    }

    @Test fun stratum() {
        val r = plain("stratum_plain.json")
        assertEquals(ImportFormat.STRATUM, r.format)
        assertEquals(emptyList<String>(), r.errors)
        Vectors.check(r.entries)
        Vectors.check(encrypted("stratum_encrypted.bin").entries)
        Vectors.check(encrypted("stratum_encrypted_legacy.bin").entries)
        wrongPassword("stratum_encrypted.bin")
        wrongPassword("stratum_encrypted_legacy.bin")
    }

    /**
     * Stratum's own backups. The plain one: 15 accounts in 2 used categories ("Work", "Banking"); its made-up mOTP
     * secret isn't hex, so that one is listed as an error. The encrypted ones: 7 accounts, no categories.
     */
    @Test fun stratumCategories() {
        val r = plain("stratum/backup.unencrypted.authpro")
        assertEquals(14, r.entries.size)
        assertEquals(1, r.errors.size)
        assertEquals(setOf("Work", "Banking"), r.groups.map { it.name }.toSet())
        val hotp = r.entries.first { it.issuer == "HOTP example" }
        assertEquals(OtpType.HOTP, hotp.info.type)
        assertEquals(4L, hotp.info.counter)
        assertEquals(listOf("Banking"), groupNames(r, hotp))
        assertEquals(4, r.entries.count { groupNames(r, it) == listOf("Work") })
        for (f in listOf("stratum/backup.strong.authpro", "stratum/backup.legacy.authpro")) {
            val e = encrypted(f)
            assertEquals(emptyList<String>(), e.errors)
            assertEquals(7, e.entries.size)
        }
    }

    /** 2FAS groups (a real export with one group "Group" holding 2 of 6 services). */
    @Test fun twoFasGroups() {
        for (r in listOf(plain("stratum/twofas.unencrypted.2fas"), encrypted("stratum/twofas.encrypted.2fas"))) {
            assertEquals(emptyList<String>(), r.errors)
            assertEquals(6, r.entries.size)
            assertEquals(listOf("Group"), r.groups.map { it.name })
            assertEquals(2, r.entries.count { it.groups == listOf(r.groups[0].uuid) })
            assertEquals(4, r.entries.count { it.groups.isEmpty() })
        }
    }

    /** andOTP tags (a real export: 9 entries, the mOTP one can't be read, the tag "Tag" on 2 entries). */
    @Test fun andOtpTags() {
        for (r in listOf(plain("stratum/andotp.unencrypted.json"), encrypted("stratum/andotp.encrypted.bin", "testtest"))) {
            assertEquals(8, r.entries.size)
            assertEquals(1, r.errors.size)
            assertEquals(listOf("Tag"), r.groups.map { it.name })
            assertEquals(2, r.entries.count { it.groups.isNotEmpty() })
        }
    }

    @Test fun csvParser() {
        val rows = Csv.parse("a,b,c\n\"x, y\",\"say \"\"hi\"\"\",\r\nlast,\"multi\nline\",z")
        assertEquals(listOf("a", "b", "c"), rows[0])
        assertEquals(listOf("x, y", "say \"hi\"", ""), rows[1])
        assertEquals(listOf("last", "multi\nline", "z"), rows[2])
    }

    @Test fun sharedPrefsXmlRefusesEntities() {
        try {
            SharedPrefsXml.strings("<!DOCTYPE x [<!ENTITY a \"b\">]><map><string name=\"k\">&a;</string></map>")
            fail("DOCTYPE accepted")
        } catch (e: FormatException) {
        }
        assertEquals(listOf("k" to "{\"a\":1}"), SharedPrefsXml.strings("<map><string name=\"k\">{&quot;a&quot;:1}</string></map>"))
    }
}

/** Export to Google Authenticator: transfer links that read back to the same accounts, 10 per code, one batch. */
class GoogleExportTest {
    @Test fun roundTrip() {
        val accounts = (0 until 23).map { i ->
            Entry(name = "user$i@example.com", issuer = "Site $i", info = OtpInfo(if (i % 5 == 0) OtpType.HOTP else OtpType.TOTP, ByteArray(20) { (it * 7 + i).toByte() }, counter = if (i % 5 == 0) i.toLong() else 0L))
        }
        val skipped = listOf(
            Entry(name = "s", issuer = "Steam", info = OtpInfo(OtpType.STEAM, ByteArray(20) { 1 })),
            Entry(name = "e", issuer = "Eight", info = OtpInfo(OtpType.TOTP, ByteArray(20) { 2 }, digits = 8)),
            Entry(name = "p", issuer = "Period", info = OtpInfo(OtpType.TOTP, ByteArray(20) { 3 }, period = 60)),
            Entry(name = "a", issuer = "Sha256", info = OtpInfo(OtpType.TOTP, ByteArray(20) { 4 }, algo = Algo.SHA256)),
        )
        val links = Migration.build(accounts + skipped, batchId = 1234)
        assertEquals(3, links.size)
        val back = links.mapIndexed { i, l ->
            val b = Migration.parse(l)
            assertEquals(i, b.index)
            assertEquals(3, b.size)
            assertEquals(1234, b.id)
            b.entries
        }.flatten()
        assertEquals(accounts.size, back.size)
        for ((a, b) in accounts.zip(back)) {
            assertEquals(a.name, b.name)
            assertEquals(a.issuer, b.issuer)
            assertEquals(a.info, b.info)
        }
        // Also readable as a list of links (what the import of a text file does).
        assertEquals(accounts.size, Importers.readUriList(links.joinToString("\n")).entries.size)
    }
}
