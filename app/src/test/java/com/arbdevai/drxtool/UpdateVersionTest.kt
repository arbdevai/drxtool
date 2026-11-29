package com.arbdevai.drxtool

import com.arbdevai.drxtool.updater.compareSemVer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateVersionTest {

    @Test
    fun newerVersionIsPositive() {
        assertTrue(compareSemVer("1.4.2", "1.4.1") > 0)
        assertTrue(compareSemVer("2.0.0", "1.9.9") > 0)
    }

    @Test
    fun olderVersionIsNegative() {
        assertTrue(compareSemVer("1.4.1", "1.4.2") < 0)
    }

    @Test
    fun equalVersionsAreZero() {
        assertEquals(0, compareSemVer("1.4.2", "1.4.2"))
        assertEquals(0, compareSemVer("v1.4.2", "1.4.2"))
    }

    @Test
    fun comparisonIsNumericNotLexicographic() {
        // "1.10.0" > "1.9.9" secara numerik; secara leksikografis sebaliknya.
        assertTrue(compareSemVer("1.10.0", "1.9.9") > 0)
    }

    @Test
    fun missingSegmentsCountAsZero() {
        assertEquals(0, compareSemVer("1.4", "1.4.0"))
        assertTrue(compareSemVer("1.4.1", "1.4") > 0)
    }
}
