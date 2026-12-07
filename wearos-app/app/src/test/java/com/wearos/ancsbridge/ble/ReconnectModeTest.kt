package com.wearos.ancsbridge.ble

import org.junit.Assert.assertEquals
import org.junit.Test

class ReconnectModeTest {

    @Test
    fun `nothing stored keeps the autoConnect default`() {
        assertEquals(ReconnectMode.AUTO_CONNECT, ReconnectMode.fromStored(null))
    }

    @Test
    fun `stored advertise mode is read back`() {
        assertEquals(ReconnectMode.ADVERTISE, ReconnectMode.fromStored("ADVERTISE"))
    }

    @Test
    fun `unknown or differently cased values fall back to autoConnect`() {
        assertEquals(ReconnectMode.AUTO_CONNECT, ReconnectMode.fromStored("advertise"))
        assertEquals(ReconnectMode.AUTO_CONNECT, ReconnectMode.fromStored("SOME_FUTURE_MODE"))
        assertEquals(ReconnectMode.AUTO_CONNECT, ReconnectMode.fromStored(""))
    }
}
