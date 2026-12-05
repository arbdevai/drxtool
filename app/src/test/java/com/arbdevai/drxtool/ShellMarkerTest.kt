package com.arbdevai.drxtool

import com.arbdevai.drxtool.adb.SHELL_END_MARKER
import com.arbdevai.drxtool.adb.isRebootCommand
import com.arbdevai.drxtool.adb.stripEndMarker
import com.arbdevai.drxtool.adb.withEndMarker
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Penanda akhir output shell (v1.4.7): bukti libadb 3.1.1 memotong
 *  output di kelipatan 4096 byte — output tanpa penanda tidak boleh
 *  dikembalikan sebagai sukses. */
class ShellMarkerTest {

    @Test
    fun withEndMarkerAppendsEcho() {
        assertEquals(
            "pm list packages --user 0; echo $SHELL_END_MARKER",
            withEndMarker("pm list packages --user 0")
        )
    }

    @Test
    fun withEndMarkerStripsTrailingSemicolon() {
        assertEquals(
            "echo a; echo $SHELL_END_MARKER",
            withEndMarker("echo a;")
        )
    }

    @Test
    fun withEndMarkerKeepsMarkerAfterRedirect() {
        assertEquals(
            "du -sk /sdcard 2>/dev/null; echo $SHELL_END_MARKER",
            withEndMarker("du -sk /sdcard 2>/dev/null")
        )
    }

    @Test
    fun stripEndMarkerRemovesLastLine() {
        assertEquals(
            "package:com.a\npackage:com.b",
            stripEndMarker("package:com.a\npackage:com.b\n$SHELL_END_MARKER\n")
        )
    }

    @Test
    fun stripEndMarkerMarkerOnlyGivesEmpty() {
        assertEquals("", stripEndMarker("$SHELL_END_MARKER\n"))
    }

    @Test
    fun stripEndMarkerNullWhenMissing() {
        assertNull(stripEndMarker("package:com.a\npackage:com.b\n"))
    }

    @Test
    fun stripEndMarkerNullWhenEmpty() {
        assertNull(stripEndMarker(""))
    }

    @Test
    fun stripEndMarkerNullWhenMarkerNotLast() {
        assertNull(stripEndMarker("$SHELL_END_MARKER\npackage:com.a\n"))
    }

    @Test
    fun isRebootCommandMatchesVariants() {
        assertTrue(isRebootCommand("reboot"))
        assertTrue(isRebootCommand("reboot bootloader"))
        assertTrue(isRebootCommand("reboot recovery"))
        assertTrue(isRebootCommand("reboot fastboot"))
        assertTrue(isRebootCommand("poweroff"))
        assertTrue(isRebootCommand("  Reboot Bootloader  "))
    }

    @Test
    fun isRebootCommandRejectsOthers() {
        assertFalse(isRebootCommand("pm list packages"))
        assertFalse(isRebootCommand("echo reboot"))
        assertFalse(isRebootCommand("reboot-bootloader"))
        assertFalse(isRebootCommand("getprop ro.product.model"))
        assertFalse(isRebootCommand(""))
    }
}
