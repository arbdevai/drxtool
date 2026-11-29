package com.arbdevai.drxtool

import com.arbdevai.drxtool.ui.components.adbLimitForBrandName
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AdbLimitTest {

    @Test
    fun xiaomiNeedsSecuritySettingsSwitch() {
        val text = adbLimitForBrandName("Xiaomi")
        assertNotNull(text)
        assertTrue(text!!.contains("Setelan Keamanan"))
    }

    @Test
    fun redmiAndPocoAreXiaomiFamily() {
        assertNotNull(adbLimitForBrandName("Redmi"))
        assertNotNull(adbLimitForBrandName("POCO"))
    }

    @Test
    fun oppoFamilyNeedsPermissionMonitoringOff() {
        for (brand in listOf("OPPO", "realme", "OnePlus")) {
            val text = adbLimitForBrandName(brand)
            assertNotNull("$brand should have an ADB limit guide", text)
            assertTrue(text!!.contains("Pemantauan izin"))
        }
    }

    @Test
    fun meizuNeedsFlymePaymentProtectionOff() {
        val text = adbLimitForBrandName("Meizu")
        assertNotNull(text)
        assertTrue(text!!.contains("Perlindungan pembayaran"))
    }

    @Test
    fun unknownBrandsHaveNoLimit() {
        assertNull(adbLimitForBrandName("Samsung"))
        assertNull(adbLimitForBrandName("Google"))
        assertNull(adbLimitForBrandName("Nothing"))
        assertNull(adbLimitForBrandName(""))
    }
}
