package com.vknxworks.authctrl.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ArrangeTest {
    private fun e(issuer: String, name: String, fav: Boolean = false, groups: List<String> = emptyList(), note: String = "", secret: String = "JBSWY3DPEHPK3PXP") =
        Entry(name = name, issuer = issuer, favorite = fav, groups = groups, note = note, info = OtpInfo(OtpType.TOTP, Base32.decode(secret)))

    private val list = listOf(e("github", "me"), e("Amazon", "zed", groups = listOf("g1")), e("bank", "anna", fav = true, note = "savings"), e("Amazon", "abe"))

    @Test fun customKeepsOrderWithFavouritesFirst() {
        assertEquals(listOf("bank", "github", "Amazon", "Amazon"), Arrange.visible(list, "", null, ListOrder.CUSTOM).map { it.issuer })
    }

    @Test fun sortsIgnoringCase() {
        assertEquals(listOf("anna", "abe", "zed", "me"), Arrange.visible(list, "", null, ListOrder.ISSUER_AZ).map { it.name })
        assertEquals(listOf("anna", "me", "zed", "abe"), Arrange.visible(list, "", null, ListOrder.ISSUER_ZA).map { it.name })
        assertEquals(listOf("anna", "abe", "me", "zed"), Arrange.visible(list, "", null, ListOrder.ACCOUNT_AZ).map { it.name })
        assertEquals(listOf("anna", "zed", "me", "abe"), Arrange.visible(list, "", null, ListOrder.ACCOUNT_ZA).map { it.name })
    }

    @Test fun filters() {
        assertEquals(listOf("zed"), Arrange.visible(list, "", "g1", ListOrder.CUSTOM).map { it.name })
        assertEquals(listOf("zed", "abe"), Arrange.visible(list, "amaz", null, ListOrder.CUSTOM).map { it.name })
        assertEquals(listOf("anna"), Arrange.visible(list, "SAVINGS", null, ListOrder.CUSTOM).map { it.name })
    }

    @Test fun moves() {
        val ids = list.map { it.uuid }
        assertEquals(listOf(ids[1], ids[0], ids[2], ids[3]), Arrange.moveTo(list, ids[1], ids[0]).map { it.uuid })
        assertEquals(listOf(ids[1], ids[2], ids[3], ids[0]), Arrange.moveTo(list, ids[0], ids[3]).map { it.uuid })
        assertEquals(ids, Arrange.moveTo(list, ids[0], "nope").map { it.uuid })
    }

    @Test fun mergesGroupsAndUuids() {
        val content = VaultContent(list, listOf(Group("g1", "Work")))
        val incoming = listOf(list[0].copy(groups = listOf("x")), e("new", "n", groups = listOf("y")))
        val merged = Arrange.merge(content, incoming, listOf(Group("x", "work"), Group("y", "Home")))
        assertEquals(6, merged.entries.size)
        assertEquals(2, merged.groups.size)
        assertEquals(listOf("g1"), merged.entries[4].groups)
        assertNotEquals(list[0].uuid, merged.entries[4].uuid)
        assertEquals(merged.groups.first { it.name == "Home" }.uuid, merged.entries[5].groups.single())
        assertEquals(6, merged.entries.map { it.uuid }.toSet().size)
    }

    @Test fun duplicates() {
        assertTrue(Arrange.isDuplicate(list, e("x", "y")))
        assertFalse(Arrange.isDuplicate(list, e("x", "y", secret = "MZXW6YTBOI")))
    }

    @Test fun grouping() {
        assertEquals("123 456", Arrange.grouped("123456"))
        assertEquals("1234 5678", Arrange.grouped("12345678"))
        assertEquals("123 4567", Arrange.grouped("1234567"))
        assertEquals("C2F47", Arrange.grouped("C2F47"))
        assertEquals("umozdicq", Arrange.grouped("umozdicq"))
    }
}
