package com.arbdevai.drxtool

import com.arbdevai.drxtool.data.AppPackage
import com.arbdevai.drxtool.data.BloatCatalog
import com.arbdevai.drxtool.data.BloatRisk
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BloatCatalogTest {

    @Test
    fun knownBloatIsClassified() {
        val docs = BloatCatalog.infoFor("com.google.android.apps.docs")
        assertNotNull(docs)
        assertEquals(BloatRisk.CAUTION, docs!!.risk)
        assertEquals("Google Docs", docs.note)
    }

    @Test
    fun expandedCatalogCoversCommonBloat() {
        // Entri yang ditambahkan di v1.4.2 (katalog dari ~45 jadi 100+).
        assertNotNull(BloatCatalog.infoFor("com.google.android.apps.maps"))
        assertNotNull(BloatCatalog.infoFor("com.android.chrome"))
        assertNotNull(BloatCatalog.infoFor("com.samsung.android.app.watchmanager"))
        assertNotNull(BloatCatalog.infoFor("com.miui.bugreport"))
        assertNotNull(BloatCatalog.infoFor("com.zhiliaoapp.musically"))
    }

    @Test
    fun criticalPackagesAreDoNotRemove() {
        for (pkg in listOf(
            "com.android.systemui",
            "com.android.phone",
            "com.google.android.gms",
            "com.android.settings",
            "com.google.android.apps.nexuslauncher",
            "com.sec.android.app.launcher"
        )) {
            val info = BloatCatalog.infoFor(pkg)
            assertNotNull("$pkg should be in the catalog", info)
            assertEquals("$pkg should be DO_NOT_REMOVE", BloatRisk.DO_NOT_REMOVE, info!!.risk)
        }
    }

    @Test
    fun unknownPackageHasNoInfo() {
        assertNull(BloatCatalog.infoFor("com.example.notbloat"))
        assertNull(BloatCatalog.infoFor(""))
    }

    @Test
    fun appPackageFlagsFollowRisk() {
        val systemUi = AppPackage(
            packageName = "com.android.systemui",
            label = "System UI",
            versionName = "",
            isSystem = true,
            isEnabled = true,
            apkSizeBytes = 0L,
            isUninstalledUser0 = false,
            bloat = BloatCatalog.infoFor("com.android.systemui")
        )
        assertTrue(systemUi.isProtected)
        assertFalse(systemUi.isBloat)

        val docs = AppPackage(
            packageName = "com.google.android.apps.docs",
            label = "Google Docs",
            versionName = "",
            isSystem = true,
            isEnabled = true,
            apkSizeBytes = 0L,
            isUninstalledUser0 = false,
            bloat = BloatCatalog.infoFor("com.google.android.apps.docs")
        )
        assertFalse(docs.isProtected)
        assertTrue(docs.isBloat)
    }
}
