package com.inkbridge

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WifiHandshakeTest {
    private fun hex(bytes: ByteArray) = bytes.joinToString("") { "%02x".format(it) }

    /** Same values as in test_wifidirectclient.cpp, so the two apps cannot drift apart. */
    @Test fun proofMatchesDesktop() {
        val tabletNonce = ByteArray(16) { it.toByte() }
        val pcNonce = ByteArray(16) { (16 + it).toByte() }
        assertEquals(
            "adac3af7e7f56c42af81a05cc16d48f469f41589b86abcd88a6ebc038d0d71d4",
            hex(WifiHandshake.mac("test-pass-2345", "pc", tabletNonce, pcNonce))
        )
        assertEquals(
            "910becd04e3e06d5817f8f2d315fb9fde6af699f039f51e9bf18673c4e28b8de",
            hex(WifiHandshake.mac("test-pass-2345", "tablet", tabletNonce, pcNonce))
        )
    }

    @Test fun credentialsAreRandomAndValidForAndroid() {
        val a = WifiCredentials.generate()
        assertNotEquals(a, WifiCredentials.generate())
        assertTrue(a.networkName.matches(Regex("DIRECT-[a-zA-Z0-9]{2}.*")))
        assertTrue(a.networkName.length <= 32)
        assertTrue(a.password.matches(Regex("[a-z0-9]{12}"))) // WPA2 needs 8 to 63
    }
}
