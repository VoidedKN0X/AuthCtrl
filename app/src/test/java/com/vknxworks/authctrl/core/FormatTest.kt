package com.vknxworks.authctrl.core

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/** The test accounts in the Aegis project's sample files (Aegis's VaultEntries). */
object Vectors {
    data class V(val type: OtpType, val secret: String, val algo: Algo, val digits: Int, val periodOrCounter: Long, val name: String, val issuer: String)

    val all = listOf(
        V(OtpType.TOTP, "4SJHB4GSD43FZBAI7C2HLRJGPQ", Algo.SHA1, 6, 30, "Mason", "Deno"),
        V(OtpType.TOTP, "5OM4WOOGPLQEF6UGN3CPEOOLWU", Algo.SHA256, 7, 20, "James", "SPDX"),
        V(OtpType.TOTP, "7ELGJSGXNCCTV3O6LKJWYFV2RA", Algo.SHA512, 8, 50, "Elijah", "Airbnb"),
        V(OtpType.HOTP, "YOOMIXWS5GN6RTBPUFFWKTW5M4", Algo.SHA1, 6, 1, "James", "Issuu"),
        V(OtpType.HOTP, "KUVJJOM753IHTNDSZVCNKL7GII", Algo.SHA256, 7, 50, "Benjamin", "Air Canada"),
        V(OtpType.HOTP, "5VAML3X35THCEBVRLV24CGBKOY", Algo.SHA512, 8, 10300, "Mason", "WWE"),
        V(OtpType.STEAM, "JRZCL47CMXVOQMNPZR2F7J4RGI", Algo.SHA1, 5, 30, "Sophia", "Boeing"),
        V(OtpType.TOTP, "BMGRXPGFARQQF4GMT25JATL2VYLAHDBI", Algo.SHA1, 8, 30, "US-2211-2050-3346", "Battle.net"),
    )

    fun bySecret(secret: ByteArray): V = all.firstOrNull { Base32.decode(it.secret).contentEquals(secret) }
        ?: throw AssertionError("No test account with secret ${Base32.encode(secret)}")

    fun check(entries: List<Entry>, adjust: (V) -> V = { it }) {
        assertTrue("No entries", entries.isNotEmpty())
        for (e in entries) {
            val v = adjust(bySecret(e.info.secret))
            assertEquals(v.type, e.info.type)
            assertEquals(v.algo, e.info.algo)
            assertEquals(v.digits, e.info.digits)
            if (v.type == OtpType.HOTP) assertEquals(v.periodOrCounter, e.info.counter) else assertEquals(v.periodOrCounter.toInt(), e.info.period)
            assertEquals(v.name, e.name)
            assertEquals(v.issuer, e.issuer)
        }
    }
}

fun resource(name: String): ByteArray =
    (Vectors::class.java.getResourceAsStream("/importers/$name") ?: throw AssertionError("Missing test file $name")).use { it.readBytes() }

private fun done(step: ImportStep): ImportResult {
    if (step !is ImportStep.Done) fail("Expected a plain file")
    val r = (step as ImportStep.Done).result
    assertEquals(emptyList<String>(), r.errors)
    return r
}

private fun decrypt(step: ImportStep, password: String = "test"): ImportResult {
    if (step !is ImportStep.NeedsPassword) fail("Expected an encrypted file")
    val r = (step as ImportStep.NeedsPassword).decrypt(password.toCharArray())
    assertEquals(emptyList<String>(), r.errors)
    return r
}

class ImportersTest {
    @Test fun aegisPlain() {
        val r = done(Importers.read(resource("aegis_plain.json")))
        assertEquals(ImportFormat.AEGIS, r.format)
        assertEquals(7, r.entries.size)
        Vectors.check(r.entries)
    }

    @Test fun aegisEncrypted() {
        val step = Importers.read(resource("aegis_encrypted.json"))
        assertTrue(step is ImportStep.NeedsPassword)
        assertThrows { (step as ImportStep.NeedsPassword).decrypt("nope".toCharArray()) }
        val r = decrypt(step)
        assertEquals(7, r.entries.size)
        Vectors.check(r.entries)
    }

    /** Version 2 contents: a group name per entry becomes a group. */
    @Test fun aegisOldGroups() {
        val r = done(Importers.read(resource("aegis_plain_grouped_v2.json")))
        assertTrue(r.groups.isNotEmpty())
        for (e in r.entries) for (g in e.groups) assertNotNull(r.groups.firstOrNull { it.uuid == g })
        assertTrue(r.entries.any { it.groups.isNotEmpty() })
    }

    /** 2FAS schema 1 only had default TOTP settings. */
    @Test fun twoFasSchema1() {
        val r = done(Importers.read(resource("2fas_authenticator.json")))
        assertEquals(ImportFormat.TWOFAS, r.format)
        Vectors.check(r.entries) { it.copy(type = OtpType.TOTP, algo = Algo.SHA1, digits = 6, periodOrCounter = 30) }
    }

    /** 2FAS schema 2 had TOTP only (period 30 for the HOTP and Steam test accounts). */
    @Test fun twoFasSchema2() {
        val adjust = { v: Vectors.V -> v.copy(type = OtpType.TOTP, periodOrCounter = if (v.type == OtpType.TOTP) v.periodOrCounter else 30) }
        Vectors.check(done(Importers.read(resource("2fas_authenticator_plain.2fas"))).entries, adjust)
        Vectors.check(decrypt(Importers.read(resource("2fas_authenticator_encrypted.2fas"))).entries, adjust)
    }

    @Test fun twoFasSchema3And4() {
        Vectors.check(done(Importers.read(resource("2fas_authenticator_plain_v3.2fas"))).entries)
        Vectors.check(decrypt(Importers.read(resource("2fas_authenticator_encrypted_v3.2fas"))).entries)
        Vectors.check(done(Importers.read(resource("2fas_authenticator_plain_v4.2fas"))).entries)
        val step = Importers.read(resource("2fas_authenticator_encrypted_v4.2fas"))
        assertThrows { (step as ImportStep.NeedsPassword).decrypt("wrong".toCharArray()) }
        Vectors.check(decrypt(step).entries)
    }

    @Test fun andOtpPlain() {
        val r = done(Importers.read(resource("andotp_plain.json")))
        assertEquals(ImportFormat.ANDOTP, r.format)
        assertEquals(7, r.entries.size)
        Vectors.check(r.entries)
    }

    @Test fun andOtpEncrypted() {
        val step = Importers.read(resource("andotp_encrypted.bin"))
        assertThrows { (step as ImportStep.NeedsPassword).decrypt("wrong".toCharArray()) }
        Vectors.check(decrypt(step).entries)
    }

    /** andOTP's first format; it wrote "Issuer:Account" as the label (as Aegis's test notes). */
    @Test fun andOtpEncryptedOld() {
        Vectors.check(decrypt(Importers.read(resource("andotp_encrypted_old.bin"))).entries) { it.copy(name = "${it.issuer}:${it.name}") }
    }

    @Test fun uriList() {
        val r = done(Importers.read(resource("plain.txt")))
        assertEquals(ImportFormat.URI_LIST, r.format)
        assertEquals(7, r.entries.size)
        Vectors.check(r.entries)
    }

    @Test fun uriListReportsBadLines() {
        val step = Importers.read("otpauth://totp/A:b?secret=JBSWY3DPEHPK3PXP\n\notpauth://totp/x?secret=1\nhello\n".toByteArray())
        val r = (step as ImportStep.Done).result
        assertEquals(1, r.entries.size)
        assertEquals(2, r.errors.size)
    }

    @Test fun unknownFormat() {
        assertThrows { Importers.read("{\"hello\": 1}".toByteArray()) }
        assertThrows { Importers.read("tiny".toByteArray()) }
    }
}

class UriTest {
    @Test fun parseTotp() {
        val e = OtpUri.parse("otpauth://totp/ACME%20Co:john.doe@email.com?secret=HXDMVJECJJWSRB3HWIZR4IFUGFTMXBOZ&issuer=ACME%20Co&algorithm=SHA1&digits=6&period=30")
        assertEquals("ACME Co", e.issuer)
        assertEquals("john.doe@email.com", e.name)
        assertEquals(OtpType.TOTP, e.info.type)
        assertEquals(30, e.info.period)
    }

    @Test fun issuerFromParameterWhenLabelHasNone() {
        val e = OtpUri.parse("otpauth://totp/alice?secret=JBSWY3DPEHPK3PXP&issuer=Example+Inc")
        assertEquals("Example Inc", e.issuer)
        assertEquals("alice", e.name)
        assertEquals(6, e.info.digits)
        assertEquals(Algo.SHA1, e.info.algo)
    }

    @Test fun hotpNeedsCounter() {
        assertThrows { OtpUri.parse("otpauth://hotp/a?secret=JBSWY3DPEHPK3PXP") }
        assertEquals(5L, OtpUri.parse("otpauth://hotp/a?secret=JBSWY3DPEHPK3PXP&counter=5").info.counter)
    }

    @Test fun rejects() {
        assertThrows { OtpUri.parse("https://example.com/?secret=JBSWY3DPEHPK3PXP") }
        assertThrows { OtpUri.parse("otpauth://totp/a?secret=") }
        assertThrows { OtpUri.parse("otpauth://totp/a") }
        assertThrows { OtpUri.parse("otpauth://xotp/a?secret=JBSWY3DPEHPK3PXP") }
        assertThrows { OtpUri.parse("otpauth://totp/a?secret=JBSWY3DPEHPK3PXP&digits=11") }
    }

    @Test fun steamEncoder() {
        val e = OtpUri.parse("otpauth://totp/Steam:me?secret=JRZCL47CMXVOQMNPZR2F7J4RGI&encoder=steam")
        assertEquals(OtpType.STEAM, e.info.type)
        assertEquals(5, e.info.digits)
    }

    @Test fun roundTripEveryType() {
        val entries = listOf(
            Entry(name = "me@x.org", issuer = "Big & Co", info = OtpInfo(OtpType.TOTP, Base32.decode("JBSWY3DPEHPK3PXP"), Algo.SHA512, 8, 60)),
            Entry(name = "n", issuer = "", info = OtpInfo(OtpType.HOTP, Base32.decode("JBSWY3DPEHPK3PXP"), Algo.SHA256, 7, 30, 42)),
            Entry(name = "s", issuer = "Steam", info = OtpInfo(OtpType.STEAM, Base32.decode("JRZCL47CMXVOQMNPZR2F7J4RGI"), Algo.SHA1, 5, 30)),
            Entry(name = "y", issuer = "Yandex", info = OtpInfo(OtpType.YANDEX, Base32.decode("LA2V6KMCGYMWWVEW64RNP3JA3I"), Algo.SHA256, 8, 30, pin = "7586")),
            Entry(name = "m", issuer = "Corp", info = OtpInfo(OtpType.MOTP, Hex.decode("e3152afee62599c8"), Algo.MD5, 6, 10, pin = "1234")),
        )
        for (e in entries) {
            val back = OtpUri.parse(OtpUri.build(e))
            assertEquals(e.name, back.name)
            assertEquals(e.issuer, back.issuer)
            assertEquals(e.info.type, back.info.type)
            assertArrayEquals(e.info.secret, back.info.secret)
            assertEquals(e.info.algo, back.info.algo)
            assertEquals(e.info.digits, back.info.digits)
            if (e.info.type == OtpType.HOTP) assertEquals(e.info.counter, back.info.counter) else assertEquals(e.info.period, back.info.period)
            if (e.info.type == OtpType.YANDEX) assertEquals(e.info.pin, back.info.pin)
        }
    }

    /** Aegis writes links like this one (GoogleAuthInfo.getUri). */
    @Test fun buildMatchesAegisLayout() {
        val e = Entry(name = "Mason", issuer = "Deno", info = OtpInfo(OtpType.TOTP, Base32.decode("4SJHB4GSD43FZBAI7C2HLRJGPQ"), Algo.SHA1, 6, 30))
        assertEquals("otpauth://totp/Deno:Mason?period=30&digits=6&algorithm=SHA1&secret=4SJHB4GSD43FZBAI7C2HLRJGPQ&issuer=Deno", OtpUri.build(e))
    }
}

/**
 * Google Authenticator transfer links. Samples and expected results from the extract_otp_secrets project
 * (https://github.com/scito/extract_otp_secrets, example_export.txt and example_output.json, GPL-3.0).
 */
class MigrationTest {
    @Test fun totpWithIssuer() {
        val b = Migration.parse("otpauth-migration://offline?data=CjUKEPqlBekzoNEukL7qlsjBCDYSDnBpQHJhc3BiZXJyeXBpGgtyYXNwYmVycnlwaSABKAEwAhABGAEgACjr4JKK%2B%2F%2F%2F%2F%2F8B")
        assertEquals(1, b.entries.size)
        val e = b.entries[0]
        assertEquals("pi@raspberrypi", e.name)
        assertEquals("raspberrypi", e.issuer)
        assertEquals("7KSQL2JTUDIS5EF65KLMRQIIGY", Base32.encode(e.info.secret))
        assertEquals(OtpType.TOTP, e.info.type)
        assertEquals(6, e.info.digits)
    }

    @Test fun totpWithoutIssuer() {
        val e = Migration.parse("otpauth-migration://offline?data=CigKEPqlBekzoNEukL7qlsjBCDYSDnBpQHJhc3BiZXJyeXBpIAEoATACEAEYASAAKLzjp5n4%2F%2F%2F%2F%2FwE%3D").entries.single()
        assertEquals("pi@raspberrypi", e.name)
        assertEquals("", e.issuer)
        assertEquals("7KSQL2JTUDIS5EF65KLMRQIIGY", Base32.encode(e.info.secret))
    }

    @Test fun rejectsOtherLinks() {
        assertThrows { Migration.parse("otpauth-migration://online?data=AAAA") }
        assertThrows { Migration.parse("otpauth://totp/a?secret=JBSWY3DPEHPK3PXP") }
        assertThrows { Migration.parse("otpauth-migration://offline?data=CjUK") }
    }
}

class VaultFormatTest {
    private fun sample(): VaultContent {
        val g = Group(newUuid(), "Work")
        return VaultContent(
            entries = listOf(
                Entry(name = "Mason", issuer = "Deno", note = "a \"note\"\nline 2", favorite = true, groups = listOf(g.uuid),
                    icon = EntryIcon("iVBORw0KGgo=", "image/png", "ab"), info = OtpInfo(OtpType.TOTP, Base32.decode("4SJHB4GSD43FZBAI7C2HLRJGPQ"), Algo.SHA1, 6, 30)),
                Entry(name = "WWE", issuer = "", info = OtpInfo(OtpType.HOTP, Base32.decode("5VAML3X35THCEBVRLV24CGBKOY"), Algo.SHA512, 8, 30, 10300)),
                Entry(name = "s", issuer = "Steam", info = OtpInfo(OtpType.STEAM, Base32.decode("JRZCL47CMXVOQMNPZR2F7J4RGI"), Algo.SHA1, 5, 30)),
                Entry(name = "y", issuer = "Yandex", info = OtpInfo(OtpType.YANDEX, Base32.decode("LA2V6KMCGYMWWVEW64RNP3JA3I"), Algo.SHA256, 8, 30, pin = "7586")),
                Entry(name = "m", issuer = "Ünïcødé ✓", info = OtpInfo(OtpType.MOTP, Hex.decode("e3152afee62599c8"), Algo.MD5, 6, 10, pin = "1234")),
            ),
            groups = listOf(g),
        )
    }

    @Test fun plainRoundTrip() {
        val content = sample()
        val text = AegisFormat.plain(content).write()
        val file = AegisFormat.parseFile(text)
        assertFalse(file.encrypted)
        assertEquals(content, AegisFormat.decrypt(file, ByteArray(32)))
    }

    @Test fun encryptedRoundTrip() {
        val content = sample()
        val master = AegisFormat.newMasterKey()
        val slot = AegisFormat.passwordSlot(master, "hunter22".toCharArray(), n = 1024)
        val bio = AegisFormat.Slot(AegisFormat.SLOT_BIOMETRIC, newUuid(), ByteArray(32), AegisFormat.Params(ByteArray(12), ByteArray(16)))
        val text = AegisFormat.encrypt(content, master, listOf(slot, bio)).write()
        val file = AegisFormat.parseFile(text)
        assertTrue(file.encrypted)
        assertEquals(2, file.slots!!.size)
        assertEquals(1, file.forExport().slots!!.size)
        val key = AegisFormat.unlockWithPassword(file, "hunter22".toCharArray())!!
        assertEquals(content, AegisFormat.decrypt(file, key))
        assertNull(AegisFormat.unlockWithPassword(file, "hunter2".toCharArray()))
        // And it reads back through the importer, as another app's Aegis export would.
        val imported = (Importers.read(AegisFormat.encrypt(content, master, listOf(slot)).write().toByteArray()) as ImportStep.NeedsPassword).decrypt("hunter22".toCharArray())
        assertEquals(content.entries, imported.entries)
    }

    /** The fields docs/vault.md lists, with the documented names and types. */
    @Test fun documentedLayout() {
        val master = AegisFormat.newMasterKey()
        val slot = AegisFormat.passwordSlot(master, "pw".toCharArray(), n = 1024)
        val root = Json.parseObject(AegisFormat.encrypt(sample(), master, listOf(slot)).write())
        assertEquals(1, root.int("version"))
        val header = root.obj("header")
        val s = header.arr("slots").items[0] as JObj
        assertEquals(1, s.int("type"))
        assertEquals(64, s.str("key").length)
        assertEquals(24, s.obj("key_params").str("nonce").length)
        assertEquals(32, s.obj("key_params").str("tag").length)
        assertEquals(1024, s.int("n"))
        assertEquals(8, s.int("r"))
        assertEquals(1, s.int("p"))
        assertEquals(64, s.str("salt").length)
        assertEquals(24, header.obj("params").str("nonce").length)
        assertTrue(root["db"] is JStr)

        val db = AegisFormat.writeDb(sample())
        assertEquals(3, db.int("version"))
        val e = db.arr("entries").items[0] as JObj
        for (k in listOf("type", "uuid", "name", "issuer", "note", "favorite", "icon", "icon_mime", "icon_hash", "info", "groups")) assertTrue(k, e.fields.containsKey(k))
        assertEquals("totp", e.str("type"))
        assertEquals("SHA1", e.obj("info").str("algo"))
        assertEquals(30, e.obj("info").int("period"))
        val hotp = db.arr("entries").items[1] as JObj
        assertEquals(10300L, hotp.obj("info").long("counter"))
        val group = db.arr("groups").items[0] as JObj
        assertEquals("Work", group.str("name"))
    }

    @Test fun newerVersionsAreRefused() {
        assertThrows { AegisFormat.parseFile("{\"version\": 2, \"header\": {}, \"db\": {}}") }
        assertThrows { AegisFormat.readDb(Json.parseObject("{\"version\": 4, \"entries\": []}")) }
    }

    @Test fun uriListExport() {
        val text = UriListExport.write(sample())
        val back = Importers.readUriList(text)
        assertEquals(5, back.entries.size)
        assertEquals(emptyList<String>(), back.errors)
    }

    @Test fun json() {
        val o = Json.parseObject("{\"a\": [1, 2.5, -3e2, true, false, null], \"b\": \"x\\u00e9\\n\\/\", \"c\": {}}")
        assertEquals("xé\n/", o.str("b"))
        assertEquals(6, o.arr("a").items.size)
        assertEquals(o, Json.parseObject(Json.write(o)))
        assertThrows { Json.parse("{\"a\": }") }
        assertThrows { Json.parse("[1, 2") }
    }
}
