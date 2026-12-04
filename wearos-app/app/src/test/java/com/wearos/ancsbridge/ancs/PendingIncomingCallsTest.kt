package com.wearos.ancsbridge.ancs

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PendingIncomingCallsTest {

    @Test
    fun `call that ends before its connection is created is cancelled on creation`() {
        val calls = PendingIncomingCalls()
        calls.onReported(7)

        assertEquals(7L, calls.onCallEnded())
        assertTrue(calls.shouldCancelOnCreate(7))
    }

    @Test
    fun `call still ringing when its connection is created is kept`() {
        val calls = PendingIncomingCalls()
        calls.onReported(7)

        assertFalse(calls.shouldCancelOnCreate(7))
    }

    @Test
    fun `ending a call whose connection already exists leaves nothing pending`() {
        val calls = PendingIncomingCalls()
        calls.onReported(7)
        calls.shouldCancelOnCreate(7)

        assertNull(calls.onCallEnded())
    }

    @Test
    fun `cancellation applies once and only to the call that ended`() {
        val calls = PendingIncomingCalls()
        calls.onReported(7)
        calls.onCallEnded()
        calls.onReported(8)

        assertFalse(calls.shouldCancelOnCreate(8))
        assertTrue(calls.shouldCancelOnCreate(7))
        assertFalse(calls.shouldCancelOnCreate(7))
    }

    @Test
    fun `call refused by Telecom is not left pending`() {
        val calls = PendingIncomingCalls()
        calls.onReported(7)
        calls.onReportFailed()

        assertNull(calls.onCallEnded())
        assertFalse(calls.shouldCancelOnCreate(7))
    }
}
