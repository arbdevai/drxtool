package com.arbdevai.drxtool

import com.arbdevai.drxtool.ui.ResolvedCommand
import com.arbdevai.drxtool.ui.resolveTerminalCommand
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TerminalCommandTest {

    @Test
    fun adbShellPassesThrough() {
        val resolved = resolveTerminalCommand("adb shell pm list packages", null)
        assertTrue(resolved is ResolvedCommand.Shell)
        assertEquals("pm list packages", (resolved as ResolvedCommand.Shell).command)
    }

    @Test
    fun adbDevicesShowsCurrentConnection() {
        val resolved = resolveTerminalCommand("adb devices", "127.0.0.1:1234")
        assertTrue(resolved is ResolvedCommand.Message)
        assertTrue((resolved as ResolvedCommand.Message).text.contains("127.0.0.1:1234"))
    }

    @Test
    fun adbInstallMapsToPmInstallWithWarning() {
        val resolved = resolveTerminalCommand("adb install /sdcard/app.apk", null)
        assertTrue(resolved is ResolvedCommand.Shell)
        val shell = resolved as ResolvedCommand.Shell
        assertEquals("pm install /sdcard/app.apk", shell.command)
        assertTrue(shell.note!!.contains("sudah ada di HP"))
    }

    @Test
    fun adbUninstallMapsToPmUninstallUser0() {
        val resolved = resolveTerminalCommand("adb uninstall com.example.app", null)
        assertTrue(resolved is ResolvedCommand.Shell)
        assertEquals(
            "pm uninstall -k --user 0 com.example.app",
            (resolved as ResolvedCommand.Shell).command
        )
    }

    @Test
    fun adbPushAndPullAreExplainedNotExecuted() {
        for (cmd in listOf("adb push /pc/a /sdcard/a", "adb pull /sdcard/a /pc/a")) {
            val resolved = resolveTerminalCommand(cmd, null)
            assertTrue("$cmd should be a Message", resolved is ResolvedCommand.Message)
        }
    }

    @Test
    fun fastbootRebootBootloaderMapsToReboot() {
        val resolved = resolveTerminalCommand("fastboot reboot bootloader", null)
        assertTrue(resolved is ResolvedCommand.Shell)
        assertEquals("reboot bootloader", (resolved as ResolvedCommand.Shell).command)
    }

    @Test
    fun suIsRefusedWithExplanation() {
        val resolved = resolveTerminalCommand("su", null)
        assertTrue(resolved is ResolvedCommand.Message)
        assertTrue((resolved as ResolvedCommand.Message).text.contains("UID 2000"))
    }

    @Test
    fun plainShellCommandsPassThrough() {
        val resolved = resolveTerminalCommand("pm list packages -d", null)
        assertTrue(resolved is ResolvedCommand.Shell)
        assertEquals("pm list packages -d", (resolved as ResolvedCommand.Shell).command)
    }
}
