package com.arbdevai.drxtool

import com.arbdevai.drxtool.data.PackageRepository
import org.junit.Assert.assertEquals
import org.junit.Test

class PackageFormatTest {

    @Test
    fun prettyLabelUsesLastSegment() {
        assertEquals("Docs", PackageRepository.prettyLabel("com.google.android.apps.docs"))
        assertEquals("Gearhead", PackageRepository.prettyLabel("com.google.android.projection.gearhead"))
    }

    @Test
    fun prettyLabelSplitsUnderscoresAndCamelCase() {
        assertEquals("My App", PackageRepository.prettyLabel("com.foo.my_app"))
        assertEquals("My App", PackageRepository.prettyLabel("com.foo.myApp"))
    }

    @Test
    fun prettyLabelFallsBackToPackageName() {
        // Tanpa titik, segmen terakhir adalah nama paket itu sendiri —
        // tetap dirapikan (huruf pertama kapital).
        assertEquals("Com", PackageRepository.prettyLabel("com"))
    }

    @Test
    fun formatSizeUnits() {
        assertEquals("-", PackageRepository.formatSize(0))
        assertEquals("-", PackageRepository.formatSize(-5))
        assertEquals("2 KB", PackageRepository.formatSize(2048))
        assertEquals("1.4 MB", PackageRepository.formatSize(1_500_000))
        assertEquals("2.33 GB", PackageRepository.formatSize(2_500_000_000))
    }
}
