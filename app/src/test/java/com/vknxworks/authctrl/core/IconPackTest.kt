package com.vknxworks.authctrl.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class IconPackTest {
    private val svg = """<svg xmlns="http://www.w3.org/2000/svg" xmlns:xlink="http://www.w3.org/1999/xlink" viewBox="0 0 10 10"><defs><linearGradient id="g"/></defs><circle cx="5" cy="5" r="5" style="fill:url(#g)"/><use xlink:href="#g"/></svg>"""
    private val png = byteArrayOf(0x89.toByte(), 'P'.code.toByte(), 'N'.code.toByte(), 'G'.code.toByte(), 13, 10, 26, 10, 0, 0)

    /** The first entries of the real aegis-icons pack.json (github.com/aegis-icons/aegis-icons), plus two made up. */
    private val definition = """
        {
            "uuid": "c1018b93-4e8c-490a-b575-30dde62a833e",
            "name": "aegis-icons",
            "version": 3,
            "icons": [
                { "name": "(ISC)2", "filename": "icons/1_Primary/(ISC)2.svg", "category": null, "issuer": ["(ISC)2"] },
                { "name": "1040.com", "filename": "icons/1_Primary/1040.com.svg", "category": null, "issuer": ["1040.com"] },
                { "name": "GitHub", "filename": "icons/1_Primary/GitHub.svg", "category": null, "issuer": ["GitHub", "GitHub Enterprise"] },
                { "name": "Git", "filename": "icons/2_Variations/Git.png", "category": "dev", "issuer": ["Git"] },
                { "name": "Evil", "filename": "../evil.svg", "category": null, "issuer": ["Evil"] },
                { "name": "Abs", "filename": "/data/abs.svg", "category": null, "issuer": ["Abs"] },
                { "name": "Script", "filename": "icons/script.svg", "category": null, "issuer": ["Script"] },
                { "name": "Text", "filename": "icons/readme.txt", "category": null, "issuer": ["Text"] },
                { "name": "Missing", "filename": "icons/missing.svg", "category": null, "issuer": ["Missing"] }
            ]
        }
    """.trimIndent()

    private fun zip(dir: File, files: Map<String, ByteArray>): File {
        val f = File(dir, "pack.zip")
        ZipOutputStream(f.outputStream()).use { z ->
            for ((name, bytes) in files) {
                z.putNextEntry(ZipEntry(name))
                z.write(bytes)
                z.closeEntry()
            }
        }
        return f
    }

    private fun tempDir(): File = kotlin.io.path.createTempDirectory("iconpack").toFile()

    @Test fun parsesAndDropsUnsafePaths() {
        val p = IconPackFormat.parseDefinition(definition)
        assertEquals("aegis-icons", p.name)
        assertEquals(3, p.version)
        val files = p.icons.map { it.filename }
        assertFalse(files.contains("../evil.svg"))
        assertFalse(files.contains("/data/abs.svg"))
        assertFalse(files.contains("icons/readme.txt"))
        assertTrue(files.contains("icons/1_Primary/(ISC)2.svg"))
        assertEquals(IconPackFormat.MIME_PNG, p.icons.first { it.name == "Git" }.mime)
    }

    @Test fun suggestionsFollowAegis() {
        val icons = IconPackFormat.parseDefinition(definition).icons
        // "git" is in "GitHub", "GitHub Enterprise" and "Git": normal matches.
        assertEquals(setOf("GitHub", "Git"), IconPackFormat.suggest(icons, "git").map { it.name }.toSet())
        // "GitHub Inc." contains "GitHub" and "Git": inverse matches only.
        assertEquals(listOf("GitHub", "Git"), IconPackFormat.suggest(icons, "GitHub Inc.").map { it.name })
        // A normal match comes before an inverse one.
        val r = IconPackFormat.suggest(icons, "GitHub")
        assertEquals("GitHub", r.first().name)
        assertEquals(listOf("GitHub", "Git"), r.map { it.name })
        assertTrue(IconPackFormat.suggest(icons, "  ").isEmpty())
        assertTrue(IconPackFormat.suggest(icons, "Nothing like it").isEmpty())
    }

    @Test fun installsOnlySafeListedFiles() {
        val dir = tempDir()
        val base = File(dir, "icons")
        val bad = """<svg xmlns="http://www.w3.org/2000/svg"><script>alert(1)</script></svg>""".toByteArray()
        val z = zip(
            dir,
            mapOf(
                "pack.json" to definition.toByteArray(),
                "icons/1_Primary/(ISC)2.svg" to svg.toByteArray(),
                "icons/1_Primary/1040.com.svg" to svg.toByteArray(),
                "icons/1_Primary/GitHub.svg" to "not an svg".toByteArray(),
                "icons/2_Variations/Git.png" to png,
                "../evil.svg" to svg.toByteArray(),
                "icons/script.svg" to bad,
                "icons/readme.txt" to "hi".toByteArray(),
            ),
        )
        val (pack, packDir) = IconPackFormat.install(z, base)
        assertEquals(listOf("(ISC)2", "1040.com", "Git"), pack.icons.map { it.name })
        assertFalse(File(dir, "evil.svg").exists())
        assertFalse(File(base, "evil.svg").exists())
        assertEquals(File(base, "c1018b93-4e8c-490a-b575-30dde62a833e/3").canonicalPath, packDir.canonicalPath)
        val installed = IconPackFormat.installed(base)
        assertEquals(1, installed.size)
        assertEquals(3, installed[0].first.icons.size)
        assertTrue(IconPackFormat.iconFile(packDir, installed[0].first.icons[0])!!.isFile)
        assertNull(IconPackFormat.iconFile(packDir, IconPackFormat.PackIcon("../pack.zip", "x", null, emptyList())))
        // Installing it again replaces it (no second copy, no temporary folders left).
        IconPackFormat.install(z, base)
        assertEquals(listOf("c1018b93-4e8c-490a-b575-30dde62a833e"), base.list()!!.toList())
        dir.deleteRecursively()
    }

    @Test fun refusesBadPacks() {
        val dir = tempDir()
        fun expectFail(files: Map<String, ByteArray>) {
            try {
                IconPackFormat.install(zip(dir, files), File(dir, "icons"))
                fail("Accepted a bad pack")
            } catch (e: FormatException) {
            }
        }
        expectFail(mapOf("icons/a.svg" to svg.toByteArray()))
        expectFail(mapOf("pack.json" to """{"uuid":"../../x","name":"x","version":1,"icons":[]}""".toByteArray()))
        expectFail(mapOf("pack.json" to definition.toByteArray(), "icons/1_Primary/GitHub.svg" to ByteArray(IconPackFormat.MAX_ICON_BYTES + 1) { 'a'.code.toByte() }))
        assertTrue(File(dir, "icons").list().orEmpty().none { it.startsWith(".install") })
        dir.deleteRecursively()
    }

    @Test fun svgSafety() {
        assertTrue(SvgSafety.isSafe(svg.toByteArray()))
        val bad = listOf(
            """<!DOCTYPE svg [<!ENTITY x "y">]><svg>&x;</svg>""",
            """<svg><script>x</script></svg>""",
            """<svg onload="x()"></svg>""",
            """<svg><image href="https://example.com/a.png"/></svg>""",
            """<svg><image xlink:href="file:///data/x.png"/></svg>""",
            """<svg><image href=data:x/></svg>""",
            """<svg><rect style="fill:url(https://example.com/x)"/></svg>""",
            """<svg><style>@import "https://example.com/x.css";</style></svg>""",
            """<svg><foreignObject/></svg>""",
            """<html>not an svg</html>""",
        )
        for (b in bad) assertFalse(b, SvgSafety.isSafe(b.toByteArray()))
    }

    @Test fun aegisIconHash() {
        val icon = EntryIcons.of("<svg/>".toByteArray(), IconPackFormat.MIME_SVG)
        // sha256("image/svg+xml" + "<svg/>"), as Aegis's VaultEntryIcon computes it.
        assertEquals("bb85a6f8605a00f2f438c657afc6f09b1c33488024cc6c975d7de9e58e069e61", icon.hash)
        assertEquals("image/svg+xml", icon.mime)
        // And it survives the vault format.
        val e = Entry(name = "a", issuer = "b", icon = icon, info = OtpInfo(OtpType.TOTP, ByteArray(10) { 1 }))
        val back = AegisFormat.entryFromJson(AegisFormat.entryToJson(e))
        assertEquals(icon, back.icon)
    }
}
