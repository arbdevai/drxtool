package com.arbdevai.drxtool

import com.arbdevai.drxtool.ui.components.isValidTargetHost
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TargetHostTest {

    @Test
    fun validIpv4Passes() {
        assertTrue(isValidTargetHost("192.168.1.50"))
        assertTrue(isValidTargetHost("10.0.0.1"))
        assertTrue(isValidTargetHost("127.0.0.1"))
    }

    @Test
    fun incompleteIpv4Fails() {
        assertFalse(isValidTargetHost("192.168.1."))
        assertFalse(isValidTargetHost("192.168.1"))
        assertFalse(isValidTargetHost("192.168."))
    }

    @Test
    fun outOfRangeOctetFails() {
        assertFalse(isValidTargetHost("192.168.1.256"))
        assertFalse(isValidTargetHost("256.1.1.1"))
    }

    @Test
    fun tooManyOctetsFails() {
        assertFalse(isValidTargetHost("192.168.1.1.1"))
    }

    @Test
    fun hostnamePasses() {
        assertTrue(isValidTargetHost("pixel-9"))
        assertTrue(isValidTargetHost("my-phone.local"))
    }

    @Test
    fun blankHostFails() {
        assertFalse(isValidTargetHost(""))
        assertFalse(isValidTargetHost("   "))
    }
}
