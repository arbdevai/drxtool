package com.arbdevai.drxtool

import com.arbdevai.drxtool.adb.DiscoveredConnect
import com.arbdevai.drxtool.adb.DiscoveredPairing
import com.arbdevai.drxtool.adb.FailureAction
import com.arbdevai.drxtool.adb.PairFollowUp
import com.arbdevai.drxtool.adb.chainConnectFailedMessage
import com.arbdevai.drxtool.adb.choosePairingTarget
import com.arbdevai.drxtool.adb.connectRefusedMessage
import com.arbdevai.drxtool.adb.isConnectionRefused
import com.arbdevai.drxtool.adb.isStalePairingPort
import com.arbdevai.drxtool.adb.pairingRefusedMessage
import com.arbdevai.drxtool.adb.shouldTryLoopbackFallback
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

    // v1.4.10: bug port basi 2026-12-17 — discovery menemukan port
    // pairing 35971/35403/42847 tetapi tombol Pair tetap menembak
    // 36235 dari field lama dan ECONNREFUSED tiga kali.

    @Test
    fun freshDiscoveryWinsOverStaleManualPort() {
        val target = choosePairingTarget(
            DiscoveredPairing("192.168.1.5", 42847),
            manualHost = "192.168.1.5",
            manualPort = 36235
        )
        assertEquals("192.168.1.5", target?.host)
        assertEquals(42847, target?.port)
        assertTrue(target?.fromDiscovery == true)
    }

    @Test
    fun manualUsedOnlyWhenDiscoveryEmptyOrExplicit() {
        val noDiscovery = choosePairingTarget(null, "192.168.1.5", 41231)
        assertEquals(41231, noDiscovery?.port)
        assertFalse(noDiscovery?.fromDiscovery == true)
        val explicit = choosePairingTarget(
            DiscoveredPairing("192.168.1.5", 42847),
            "192.168.1.9", 40000, useManual = true
        )
        assertEquals("192.168.1.9", explicit?.host)
        assertEquals(40000, explicit?.port)
        assertNull(choosePairingTarget(null, "", null))
        assertNull(choosePairingTarget(null, "192.168.1.5", 0))
    }

    @Test
    fun stalePortMarkedAfterServiceLost() {
        assertTrue(isStalePairingPort(36235, 36235))
        assertFalse(isStalePairingPort(42847, 36235))
        assertFalse(isStalePairingPort(36235, null))
        assertFalse(isStalePairingPort(null, 36235))
    }

    @Test
    fun connectPortFromOtherHostNeverUsed() {
        val port = resolveConnectPort(
            "192.168.1.5",
            DiscoveredConnect("192.168.1.9", 35263),
            SavedConnect(connectHost = "192.168.1.5", connectPort = 0)
        )
        assertNull(port)
    }

    @Test
    fun loopbackFallbackOnlyForOwnPhone() {
        val local = listOf("192.168.1.2")
        // HP sendiri lewat IP WiFi: fallback masuk akal.
        assertTrue(shouldTryLoopbackFallback("192.168.1.2", local))
        // HP orang lain: jangan pernah fallback ke 127.0.0.1.
        assertFalse(shouldTryLoopbackFallback("192.168.1.5", local))
        assertFalse(shouldTryLoopbackFallback("127.0.0.1", local))
        assertFalse(shouldTryLoopbackFallback("", local))
    }

    @Test
    fun refusedErrorsTranslatedToGuidance() {
        assertTrue(isConnectionRefused("failed to connect: ECONNREFUSED (Connection refused)"))
        assertTrue(isConnectionRefused("Connection refused"))
        assertFalse(isConnectionRefused("Pairing gagal: Timeout"))
        val pairMsg = pairingRefusedMessage("192.168.1.5", 36235)
        assertTrue(pairMsg.contains("ditolak"))
        assertTrue(pairMsg.contains("dialog pairing"))
        assertEquals(
            FailureAction.REQUEST_NEW_CODE,
            connectFailureGuidance(pairMsg).action
        )
        val connectMsg = connectRefusedMessage("192.168.1.5", 35263)
        assertTrue(connectMsg.contains("port connect"))
        assertEquals(
            FailureAction.GO_MANUAL_CONNECT,
            connectFailureGuidance(connectMsg).action
        )
    }
}
