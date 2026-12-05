package com.arbdevai.drxtool

import com.arbdevai.drxtool.adb.FailureAction
import com.arbdevai.drxtool.adb.PairFollowUp
import com.arbdevai.drxtool.adb.connectFailureGuidance
import com.arbdevai.drxtool.adb.isLoopbackHost
import com.arbdevai.drxtool.adb.pairFollowUp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Alur "Sambung perangkat" (v1.4.7): satu layar, langkah setelah
 *  pairing ditentukan dari host, dan status gagal memandu ke langkah
 *  berikutnya. */
class ConnectFlowTest {

    @Test
    fun loopbackHostsDetected() {
        assertTrue(isLoopbackHost("127.0.0.1"))
        assertTrue(isLoopbackHost("localhost"))
        assertTrue(isLoopbackHost("::1"))
        assertTrue(isLoopbackHost("  LOCALHOST "))
        assertFalse(isLoopbackHost("192.168.1.2"))
        assertFalse(isLoopbackHost("10.0.0.5"))
        assertFalse(isLoopbackHost(""))
    }

    @Test
    fun pairFollowUpLoopbackAutoConnects() {
        assertEquals(PairFollowUp.AutoConnect, pairFollowUp("127.0.0.1"))
        assertEquals(PairFollowUp.AutoConnect, pairFollowUp("localhost"))
    }

    @Test
    fun pairFollowUpRemoteNeedsManualConnect() {
        val followUp = pairFollowUp("192.168.1.2")
        assertTrue(followUp is PairFollowUp.ManualConnect)
        assertEquals("192.168.1.2", (followUp as PairFollowUp.ManualConnect).host)
    }

    @Test
    fun guidancePairTimeoutAsksNewCode() {
        val guidance = connectFailureGuidance("Pairing gagal: Timeout")
        assertEquals(FailureAction.REQUEST_NEW_CODE, guidance.action)
    }

    @Test
    fun guidancePairRefusedAsksNewCode() {
        val guidance = connectFailureGuidance("Pairing gagal: Connection refused")
        assertEquals(FailureAction.REQUEST_NEW_CODE, guidance.action)
    }

    @Test
    fun guidanceGenericPairingAsksNewCode() {
        val guidance = connectFailureGuidance("Pairing gagal.")
        assertEquals(FailureAction.REQUEST_NEW_CODE, guidance.action)
    }

    @Test
    fun guidanceConnectRefusedGoesManual() {
        val guidance = connectFailureGuidance("Connect gagal: Connection refused")
        assertEquals(FailureAction.GO_MANUAL_CONNECT, guidance.action)
    }

    @Test
    fun guidanceConnectTimeoutGoesManual() {
        val guidance = connectFailureGuidance("Eksekusi gagal: timeout 30 detik")
        assertEquals(FailureAction.GO_MANUAL_CONNECT, guidance.action)
    }

    @Test
    fun guidanceUnreachableChecksNetwork() {
        val guidance = connectFailureGuidance("Connect gagal: Network is unreachable")
        assertEquals(FailureAction.CHECK_NETWORK, guidance.action)
    }

    @Test
    fun guidanceGenericConnectGoesManual() {
        val guidance = connectFailureGuidance("Connect ke 192.168.1.2:35623 gagal.")
        assertEquals(FailureAction.GO_MANUAL_CONNECT, guidance.action)
    }
}
