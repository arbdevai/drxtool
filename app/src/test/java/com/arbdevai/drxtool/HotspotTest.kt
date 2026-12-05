package com.arbdevai.drxtool

import android.net.wifi.WifiManager
import com.arbdevai.drxtool.adb.formatHotspotCredentials
import com.arbdevai.drxtool.adb.hotspotErrorMessage
import com.arbdevai.drxtool.adb.hotspotRuntimePermission
import com.arbdevai.drxtool.adb.unquoteWifiString
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Hotspot lokal (v1.4.8): pemetaan error, izin per SDK, dan format
 *  kredensial. Pemanggilan WifiManager sendiri tidak bisa di-unit-test
 *  (butuh perangkat) — yang diuji di sini helper murninya. */
class HotspotTest {

    @Test
    fun errorMessagesAreClearIndonesian() {
        assertTrue(
            hotspotErrorMessage(WifiManager.LocalOnlyHotspotCallback.ERROR_NO_CHANNEL)
                .contains("kanal WiFi")
        )
        assertTrue(
            hotspotErrorMessage(WifiManager.LocalOnlyHotspotCallback.ERROR_INCOMPATIBLE_MODE)
                .contains("tethering")
        )
        assertTrue(
            hotspotErrorMessage(WifiManager.LocalOnlyHotspotCallback.ERROR_TETHERING_DISALLOWED)
                .contains("melarang")
        )
        assertTrue(
            hotspotErrorMessage(WifiManager.LocalOnlyHotspotCallback.ERROR_GENERIC)
                .contains("gagal")
        )
        assertTrue(hotspotErrorMessage(999).contains("999"))
    }

    @Test
    fun runtimePermissionDependsOnSdk() {
        assertEquals(
            android.Manifest.permission.ACCESS_FINE_LOCATION,
            hotspotRuntimePermission(30)
        )
        assertEquals(
            android.Manifest.permission.ACCESS_FINE_LOCATION,
            hotspotRuntimePermission(32)
        )
        assertEquals(
            android.Manifest.permission.NEARBY_WIFI_DEVICES,
            hotspotRuntimePermission(33)
        )
        assertEquals(
            android.Manifest.permission.NEARBY_WIFI_DEVICES,
            hotspotRuntimePermission(34)
        )
    }

    @Test
    fun unquoteWifiStringStripsQuotes() {
        assertEquals("AndroidShare_1234", unquoteWifiString("\"AndroidShare_1234\""))
        assertEquals("abc123", unquoteWifiString("\"abc123\""))
        assertEquals("plain", unquoteWifiString("plain"))
        assertEquals("", unquoteWifiString(null))
        assertEquals("", unquoteWifiString(""))
        assertEquals("\"", unquoteWifiString("\""))
    }

    @Test
    fun formatCredentialsContainsBoth() {
        val text = formatHotspotCredentials("AndroidShare_1234", "abc123")
        assertTrue(text.contains("AndroidShare_1234"))
        assertTrue(text.contains("abc123"))
    }
}
