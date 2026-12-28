package com.vknxworks.authctrl

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StartOverTest {
    private val done = ArrayList<String>()

    @Test
    fun theSettingsGoBeforeTheVault() = runBlocking {
        assertTrue(startOver({ done += "backups" }, { done += "settings"; true }, { done += "vault" }, { done += "rest" }))
        assertEquals(listOf("backups", "settings", "vault", "rest"), done)
    }

    @Test
    fun theVaultStaysWhenTheSettingsCantBeReset() = runBlocking {
        assertFalse(startOver({ done += "backups" }, { done += "settings"; false }, { done += "vault" }, { done += "rest" }))
        assertEquals(listOf("backups", "settings"), done)
    }

    @Test
    fun goesOnToTheEndWhenThePageCloses() = runBlocking {
        val wiping = CompletableDeferred<Unit>()
        val page = launch(Dispatchers.Default) {
            startOver({ }, { true }, { done += "vault"; wiping.complete(Unit); delay(50) }, { delay(10); done += "rest" })
        }
        wiping.await()
        page.cancelAndJoin()
        assertEquals(listOf("vault", "rest"), done)
    }
}
