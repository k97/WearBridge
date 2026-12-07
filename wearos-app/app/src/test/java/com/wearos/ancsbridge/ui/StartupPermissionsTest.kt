package com.wearos.ancsbridge.ui

import android.Manifest
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StartupPermissionsTest {

    @Test
    fun `advertising permission is not required to start the app service`() {
        assertTrue(STARTUP_REQUIRED_PERMISSIONS.contains(Manifest.permission.BLUETOOTH_CONNECT))
        assertTrue(STARTUP_REQUIRED_PERMISSIONS.contains(Manifest.permission.BLUETOOTH_SCAN))
        assertTrue(STARTUP_REQUIRED_PERMISSIONS.contains(Manifest.permission.POST_NOTIFICATIONS))
        assertFalse(STARTUP_REQUIRED_PERMISSIONS.contains(Manifest.permission.BLUETOOTH_ADVERTISE))
    }
}
