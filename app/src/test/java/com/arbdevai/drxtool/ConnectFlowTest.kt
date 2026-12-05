package com.arbdevai.drxtool

import com.arbdevai.drxtool.adb.DiscoveredConnect
import com.arbdevai.drxtool.adb.FailureAction
import com.arbdevai.drxtool.adb.PairFollowUp
import com.arbdevai.drxtool.adb.chainConnectFailedMessage
import com.arbdevai.drxtool.adb.connectFailureGuidance
import com.arbdevai.drxtool.adb.isLoopbackHost
import com.arbdevai.drxtool.adb.pairFollowUp
import com.arbdevai.drxtool.adb.resolveConnectPort
import com.arbdevai.drxtool.adb.sameHost
import com.arbdevai.drxtool.data.SavedConnect
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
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

    // v1.4.8: rantai pair lalu connect — port connect dicari berlapis.

    @Test
    fun sameHostMatchesAfterCleanup() {
        assertTrue(sameHost("192.168.1.2", "192.168.1.2"))
        assertTrue(sameHost(" 192.168.1.2 ", "192.168.1.2"))
        assertTrue(sameHost("LOCALHOST", "127.0.0.1"))
        assertTrue(sameHost("localhost", "127.0.0.1"))
        assertFalse(sameHost("192.168.1.2", "192.168.1.3"))
        assertFalse(sameHost("", "192.168.1.2"))
        assertFalse(sameHost("192.168.1.2", ""))
    }

    @Test
    fun resolveConnectPortPrefersDiscoveryForSameHost() {
        val port = resolveConnectPort(
            "192.168.1.2",
            DiscoveredConnect("192.168.1.2", 35337),
            SavedConnect(connectHost = "192.168.1.2", connectPort = 40000)
        )
        assertEquals(35337, port)
    }

    @Test
    fun resolveConnectPortIgnoresDiscoveryForOtherHost() {
        // Layanan connect HP lain tidak boleh dipakai — jatuh ke tersimpan.
        val port = resolveConnectPort(
            "192.168.1.2",
            DiscoveredConnect("192.168.1.5", 35337),
            SavedConnect(connectHost = "192.168.1.2", connectPort = 40000)
        )
        assertEquals(40000, port)
    }

    @Test
    fun resolveConnectPortFallsBackToSaved() {
        val port = resolveConnectPort(
            "192.168.1.2",
            null,
            SavedConnect(connectHost = "192.168.1.2", connectPort = 40000)
        )
        assertEquals(40000, port)
    }

    @Test
    fun resolveConnectPortNullWhenNothingKnown() {
        assertNull(resolveConnectPort("192.168.1.2", null, null))
        assertNull(
            resolveConnectPort(
                "192.168.1.2",
                DiscoveredConnect("192.168.1.5", 35337),
                SavedConnect(connectHost = "192.168.1.9", connectPort = 40000)
            )
        )
        assertNull(resolveConnectPort("", DiscoveredConnect("192.168.1.2", 35337), null))
        assertNull(
            resolveConnectPort(
                "192.168.1.2",
                DiscoveredConnect("192.168.1.2", 0),
                SavedConnect(connectHost = "192.168.1.2", connectPort = 0)
            )
        )
    }

    @Test
    fun chainConnectFailedMessageSaysNoRepairingNeeded() {
        val message = chainConnectFailedMessage("192.168.1.2", 35337)
        assertTrue(message.contains("192.168.1.2"))
        assertTrue(message.contains("35337"))
        assertTrue(message.contains("tidak perlu pairing ulang"))
    }
}
