package com.arbdevai.drxtool

import com.arbdevai.drxtool.ui.versionFromSdk
import org.junit.Assert.assertEquals
import org.junit.Test

class DeviceVersionTest {

    @Test
    fun knownSdksMapToAndroidVersions() {
        assertEquals("11", versionFromSdk("30"))
        assertEquals("12", versionFromSdk("31"))
        assertEquals("12L", versionFromSdk("32"))
        assertEquals("13", versionFromSdk("33"))
        assertEquals("14", versionFromSdk("34"))
        assertEquals("15", versionFromSdk("35"))
        assertEquals("16", versionFromSdk("36"))
        assertEquals("17", versionFromSdk("37"))
    }

    @Test
    fun unknownSdkReturnsEmpty() {
        assertEquals("", versionFromSdk("99"))
        assertEquals("", versionFromSdk(""))
    }
}
