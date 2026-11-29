package com.arbdevai.drxtool

import com.arbdevai.drxtool.adb.isSystemApkPath
import com.arbdevai.drxtool.adb.parsePackageNames
import com.arbdevai.drxtool.adb.parsePackagePaths
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AdbParseTest {

    @Test
    fun parsePackageNamesStripsPrefix() {
        val output = "package:com.example.one\npackage:com.example.two\n"
        assertEquals(setOf("com.example.one", "com.example.two"), parsePackageNames(output))
    }

    @Test
    fun parsePackageNamesHandlesPathForm() {
        // `pm list packages -f` tanpa flag -u tetap berisi "path=nama".
        val output = "package:/system/app/One.apk=com.example.one\n"
        assertEquals(setOf("com.example.one"), parsePackageNames(output))
    }

    @Test
    fun parsePackageNamesIgnoresBlankLines() {
        val output = "\npackage:com.example.one\n\n"
        assertEquals(setOf("com.example.one"), parsePackageNames(output))
    }

    @Test
    fun parsePackagePathsMapsNameToPath() {
        val output = "package:/system/app/One/One.apk=com.example.one\n" +
            "package:/data/app/com.example.two/base.apk=com.example.two\n"
        val paths = parsePackagePaths(output)
        assertEquals("/system/app/One/One.apk", paths["com.example.one"])
        assertEquals("/data/app/com.example.two/base.apk", paths["com.example.two"])
    }

    @Test
    fun isSystemApkPathPartitions() {
        assertTrue(isSystemApkPath("/system/app/One.apk"))
        assertTrue(isSystemApkPath("/product/app/One.apk"))
        assertTrue(isSystemApkPath("/vendor/app/One.apk"))
        assertTrue(isSystemApkPath("/system_ext/app/One.apk"))
        assertTrue(isSystemApkPath("/apex/com.android.foo/One.apk"))
        assertTrue(isSystemApkPath("/oem/app/One.apk"))
        assertFalse(isSystemApkPath("/data/app/com.example.one/base.apk"))
        assertFalse(isSystemApkPath(""))
    }
}
