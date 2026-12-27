package com.example.playlistsync.system

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BluetoothAutoStartPolicyTest {

    @Test
    fun normalizationTrimsAndUppercasesAddresses() {
        assertEquals("AA:BB:CC:DD:EE:FF", BluetoothAutoStartPolicy.normalizeAddress(" aa:bb:cc:dd:ee:ff "))
        assertEquals("", BluetoothAutoStartPolicy.normalizeAddress(null))
        assertEquals("", BluetoothAutoStartPolicy.normalizeAddress("   "))
    }

    @Test
    fun launchOnlyWhenEnabledAndSelectedDeviceConnects() {
        val selected = setOf("aa:bb:cc:dd:ee:ff")
        assertTrue(
            BluetoothAutoStartPolicy.shouldLaunch(
                enabled = true,
                selectedAddresses = selected,
                connectedAddress = "AA:BB:CC:DD:EE:FF"
            )
        )
        assertFalse(
            BluetoothAutoStartPolicy.shouldLaunch(
                enabled = false,
                selectedAddresses = selected,
                connectedAddress = "AA:BB:CC:DD:EE:FF"
            )
        )
        assertFalse(
            BluetoothAutoStartPolicy.shouldLaunch(
                enabled = true,
                selectedAddresses = selected,
                connectedAddress = "11:22:33:44:55:66"
            )
        )
        assertFalse(
            BluetoothAutoStartPolicy.shouldLaunch(
                enabled = true,
                selectedAddresses = selected,
                connectedAddress = null
            )
        )
    }
}
