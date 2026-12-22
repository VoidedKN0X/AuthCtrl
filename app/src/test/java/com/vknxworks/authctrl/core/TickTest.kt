package com.vknxworks.authctrl.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TickTest {
    @Test
    fun nextLookFallsJustAfterTheNextSecond() {
        assertEquals(755L, Otp.untilNextSecond(1_700_000_000_250L))
        assertEquals(6L, Otp.untilNextSecond(1_700_000_000_999L))
    }

    @Test
    fun exactlyOnTheSecondWaitsAWholeSecond() {
        assertEquals(1005L, Otp.untilNextSecond(1_700_000_000_000L))
    }

    @Test
    fun neverBusy() {
        for (ms in 0L until 2000L) assertTrue(Otp.untilNextSecond(ms) in 6L..1005L)
    }
}
