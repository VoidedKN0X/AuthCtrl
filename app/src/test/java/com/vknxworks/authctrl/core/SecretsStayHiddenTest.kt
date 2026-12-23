package com.vknxworks.authctrl.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Whatever is wrong with an import, the texts shown about it never hold (part of) a secret or a link. */
class SecretsStayHiddenTest {
    private val secret = "JBSWY3DPEHPK3PXPJBSWY3DPEHPK3PXP"

    /** Every run of 4 characters of the secret counts as a leak. */
    private fun assertHidden(shown: String) {
        for (i in 0..secret.length - 4) assertFalse(shown, shown.contains(secret.substring(i, i + 4), ignoreCase = true))
        assertFalse(shown, shown.contains("://"))
        assertFalse(shown, shown.contains("secret=", ignoreCase = true))
    }

    private fun links(text: String): ImportResult = (Importers.read(text.toByteArray()) as ImportStep.Done).result.also { r ->
        r.errors.forEach(::assertHidden)
        r.entries.forEach { assertHidden(it.name); assertHidden(it.issuer); assertHidden(it.toString()) }
        r.groups.forEach { assertHidden(it.name) }
    }

    private val good = "otpauth://totp/Example:alice?secret=$secret&issuer=Example"

    @Test
    fun missingLabel() {
        val r = links("otpauth://totp/?secret=$secret\notpauth://totp?secret=$secret\n$good")
        assertEquals(emptyList<String>(), r.errors)
        assertEquals(listOf("", "", "alice"), r.entries.map { it.name })
    }

    @Test
    fun unreadableLinesAreNamedByNumber() {
        val r = links(
            listOf(
                good,
                "",
                "# a note",
                "otpauth://$secret/?secret=$secret", // the secret where the type belongs
                "otpauth://newtype/Example:alice?secret=$secret",
                "otpauth://totp/Example&secret=$secret", // no "?"
                "otpauth://totp/Example&secret=$secret?secret=$secret",
                "otpauth://totp/?secret=${secret}1!&issuer=Example",
                "otpauth://totp?secret=$secret/x",
                "otpauth://totp/?secret=$secret&algorithm=$secret",
                "otpauth://totp/?secret=$secret&digits=$secret",
                "otpauth://totp/?secret=$secret&period=$secret",
                "otpauth://hotp/?secret=$secret",
                "otpauth:/totp/?secret=$secret",
                secret,
                "https://example.org/?secret=$secret",
                "otpauth-migration://offline?data=$secret%",
                "motp://Example?secret=$secret",
            ).joinToString("\n"),
        )
        assertEquals(listOf("alice"), r.entries.map { it.name })
        assertEquals((4..18).map { "Line $it" }, r.errors.map { it.substringBefore(':') })
    }

    @Test
    fun aSecretInTheLabelIsRefused() {
        val r = links("otpauth://totp/Example&secret=$secret?secret=$secret\notpauth://totp/Example&SECRET=$secret&issuer=a?secret=$secret")
        assertEquals(emptyList<Entry>(), r.entries)
        assertEquals((1..2).map { "Line $it: The link is damaged" }, r.errors)
    }

    @Test
    fun ownExportComesBackWhateverTheNames() {
        val names = listOf("my secret=1", "a&secret=b", "https://example.org", "data=1", "otpauth://totp/x", "50% off?", "")
        val content = VaultContent(names.map { Entry(name = it, issuer = it, info = OtpInfo(OtpType.TOTP, Base32.decode(secret))) }, emptyList())
        val r = (Importers.read(UriListExport.write(content).toByteArray()) as ImportStep.Done).result
        assertEquals(emptyList<String>(), r.errors)
        assertEquals(content.entries.map { it.info }, r.entries.map { it.info })
        assertEquals(names, r.entries.map { it.issuer })
    }

    @Test
    fun oneBadLinkSaysWhyWithoutQuotingIt() {
        for (link in listOf("otpauth://$secret/a?secret=$secret", "otpauth://totp/a?secret=$secret&algorithm=$secret", "otpauth://totp/a?secret=$secret-é", "otpauth://totp/$secret", "otpauth-migration://offline?data=$secret%%%")) {
            val e = runCatching { if (OtpUri.isMigrationUri(link)) Migration.parse(link) else OtpUri.parse(link) }.exceptionOrNull()
            assertTrue(link, e != null)
            assertHidden(problemText(e!!))
            // The error itself too: it is what a crash or a log would print.
            var c: Throwable? = e
            while (c != null) { assertHidden(c.toString()); c = c.cause }
        }
        assertEquals("Can't be read", problemText(NumberFormatException("For input string: \"$secret\"")))
    }

    @Test
    fun otherAppsFiles() {
        val link = "otpauth://totp/x&secret=$secret"
        val files = listOf(
            """{"schemaVersion":4,"services":[{"name":"$link","secret":"$secret!","otp":{}},{"name":"Example","secret":"$secret","otp":{"tokenType":"$secret"}}]}""",
            """[{"type":"$secret","algorithm":"SHA1","digits":6,"secret":"$secret","label":"$link","period":30},{"type":"totp","algorithm":"$secret","digits":6,"secret":"$secret","label":"Example","period":30}]""",
            """{"tokens":[{"type":"$secret","label":"$link","secret":[1,2,3]},{"type":"totp","algo":"$secret","label":"Example","secret":[1,2,3]}]}""",
            """{"items":[{"name":"$link","login":{"totp":"$secret!"}},{"name":"Example","login":{"totp":"otpauth://$secret/a?secret=$secret"}}]}""",
            """{"entries":[{"content":{"name":"$link","uri":"$link"}},{"content":{"name":"Example","uri":"otpauth://$secret/a?secret=$secret"}}]}""",
            """{"Authenticators":[{"Type":2,"Issuer":"$link","Secret":"$secret!"},{"Type":3,"Issuer":"Example","Secret":"$secret"}]}""",
            """{"version":1,"header":{"slots":null,"params":null},"db":{"version":3,"entries":[{"type":"$secret","uuid":"x","name":"$link","issuer":"","info":{"secret":"$secret","algo":"SHA1","digits":6,"period":30}},{"type":"totp","uuid":"y","name":"Example","issuer":"","info":{"secret":"$secret","algo":"$secret","digits":6,"period":30}}]}}""",
            "folder,favorite,type,name,login_username,login_totp\n,,login,$link,alice,$secret!\n,,login,Example,alice,otpauth://$secret/a?secret=$secret",
        )
        for (f in files) {
            val r = (Importers.read(f.toByteArray()) as ImportStep.Done).result
            assertEquals("$f -> ${r.errors}", 2, r.errors.size)
            r.errors.forEach(::assertHidden)
            assertTrue(r.errors.toString(), r.errors[0].startsWith("?: ") && r.errors[1].startsWith("Example: "))
        }
    }

    @Test
    fun ordinaryNamesStay() {
        for (n in listOf("Example Mail", "secret santa list", "data", "alice@example.org", "Steam: alice")) assertEquals(n, shownName(n))
        assertEquals("Example / alice", shownName("Example", "alice"))
        assertEquals("?", shownName(null, " "))
    }
}
