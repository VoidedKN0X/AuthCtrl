package com.vknxworks.authctrl.data.vault

import org.junit.Assert.assertEquals
import org.junit.Test

/** The waiting time after wrong passwords, the same for the lock screen and the "confirm it's you" dialog. */
class LockoutTest {
    @Test
    fun noWaitBeforeTheFifthWrongTry() {
        for (fails in 0..4) assertEquals(0L, VaultStore.lockoutMillis(fails))
    }

    @Test
    fun thirtySecondsThenDoublingEveryFiveTriesUpToFifteenMinutes() {
        assertEquals(30_000L, VaultStore.lockoutMillis(5))
        assertEquals(30_000L, VaultStore.lockoutMillis(9))
        assertEquals(60_000L, VaultStore.lockoutMillis(10))
        assertEquals(120_000L, VaultStore.lockoutMillis(15))
        assertEquals(480_000L, VaultStore.lockoutMillis(25))
        assertEquals(900_000L, VaultStore.lockoutMillis(30))
        assertEquals(900_000L, VaultStore.lockoutMillis(500))
    }
}
