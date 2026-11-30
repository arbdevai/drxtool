package com.arbdevai.drxtool

import com.arbdevai.drxtool.adb.isLogDirName
import com.arbdevai.drxtool.adb.isSafeToDelete
import com.arbdevai.drxtool.adb.isTrashDirName
import com.arbdevai.drxtool.adb.leftoverDirs
import com.arbdevai.drxtool.adb.parseDfOutput
import com.arbdevai.drxtool.adb.parseDuOutput
import com.arbdevai.drxtool.adb.parseFindOutput
import com.arbdevai.drxtool.adb.parseUsersOutput
import com.arbdevai.drxtool.adb.whatsappBaseDir
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DiskAnalyzerTest {

    @Test
    fun parseDfFindsEmulatedStorage() {
        val output = """
            Filesystem           1K-blocks      Used Available Use% Mounted on
            /dev/block/dm-8      123456789  98765432  24691357  80% /data
            /storage/emulated/0  123456789  98765432  24691357  80% /storage/emulated/0
        """.trimIndent()
        val info = parseDfOutput(output)
        assertEquals(123456789L * 1024, info?.totalBytes)
        assertEquals(98765432L * 1024, info?.usedBytes)
        assertEquals(24691357L * 1024, info?.freeBytes)
    }

    @Test
    fun parseDfReturnsNullWithoutStorageLine() {
        assertNull(parseDfOutput("Filesystem 1K-blocks Used Available Use% Mounted on\n"))
    }

    @Test
    fun parseDuOutputConvertsKbToBytes() {
        val output = "1234\t/sdcard/Android/data/com.foo\n56\t/sdcard/DCIM/.thumbnails\n"
        val parsed = parseDuOutput(output)
        assertEquals(2, parsed.size)
        assertEquals("/sdcard/Android/data/com.foo" to 1234L * 1024, parsed[0])
        assertEquals("/sdcard/DCIM/.thumbnails" to 56L * 1024, parsed[1])
    }

    @Test
    fun parseDuOutputSkipsMalformedLines() {
        val output = "bukan-angka\t/sdcard/x\n42\n\n99\t/sdcard/y\n"
        val parsed = parseDuOutput(output)
        assertEquals(listOf("/sdcard/y" to 99L * 1024), parsed)
    }

    @Test
    fun parseFindOutputDropsBlankLines() {
        assertEquals(
            listOf("/sdcard/a", "/sdcard/b"),
            parseFindOutput("/sdcard/a\n\n  \n/sdcard/b\n")
        )
    }

    @Test
    fun leftoverDirsKeepsOnlyUninstalled() {
        val dirs = listOf("com.google.android.youtube", "com.pinterest", "com.arbdevai.drxtool")
        val installed = setOf("com.google.android.youtube", "com.arbdevai.drxtool")
        assertEquals(listOf("com.pinterest"), leftoverDirs(dirs, installed))
    }

    @Test
    fun whatsappBaseDirPrefersFirstCandidate() {
        val output = "/sdcard/Android/media/com.whatsapp/WhatsApp\n/sdcard/WhatsApp\n"
        assertEquals(
            "/sdcard/Android/media/com.whatsapp/WhatsApp",
            whatsappBaseDir(output)
        )
    }

    @Test
    fun whatsappBaseDirNullWhenEmpty() {
        assertNull(whatsappBaseDir("\n"))
    }

    @Test
    fun isSafeToDeleteAllowsDeepSdcardPaths() {
        assertTrue(isSafeToDelete("/sdcard/Android/data/com.foo"))
        assertTrue(isSafeToDelete("/sdcard/Android/data/com.foo/cache"))
        assertTrue(isSafeToDelete("/sdcard/WhatsApp/Media/WhatsApp Images/Sent"))
        assertTrue(isSafeToDelete("/sdcard/Download/app.apk"))
        assertTrue(isSafeToDelete("/sdcard/DCIM/.thumbnails"))
        assertTrue(isSafeToDelete("/storage/emulated/0/Download/app.apk"))
    }

    @Test
    fun parseUsersOutputKeepsOnlyOtherUsers() {
        val output = """
            Users:
            	UserInfo{0:Owner:13} running
            	UserInfo{10:Secure Folder:30} running
            	UserInfo{11:Second Space:30}
        """.trimIndent()
        assertEquals(
            listOf("10: Secure Folder", "11: Second Space"),
            parseUsersOutput(output)
        )
    }

    @Test
    fun parseUsersOutputEmptyWhenOnlyOwner() {
        assertEquals(
            emptyList<String>(),
            parseUsersOutput("Users:\n\tUserInfo{0:Owner:13} running\n")
        )
    }

    @Test
    fun isTrashDirNameAcceptsStrongMatchesOnly() {
        assertTrue(isTrashDirName(".Trash"))
        assertTrue(isTrashDirName("Trash"))
        assertTrue(isTrashDirName(".trashBin"))
        assertTrue(isTrashDirName("Recycle Bin"))
        assertTrue(isTrashDirName(".recycle"))
        assertFalse(isTrashDirName("TrashManager"))
        assertFalse(isTrashDirName("mytrashphotos"))
        assertFalse(isTrashDirName("DCIM"))
    }

    @Test
    fun isLogDirNameRejectsCatalog() {
        assertTrue(isLogDirName("log"))
        assertTrue(isLogDirName("logs"))
        assertTrue(isLogDirName("debug_log"))
        assertTrue(isLogDirName("miui_log"))
        assertFalse(isLogDirName("catalog"))
        assertFalse(isLogDirName("dialog"))
        assertFalse(isLogDirName("applog"))
        assertFalse(isLogDirName("MIUI"))
    }

    @Test
    fun isSafeToDeleteBlocksShallowAndOutsidePaths() {
        assertFalse(isSafeToDelete("/sdcard"))
        assertFalse(isSafeToDelete("/sdcard/Android"))
        assertFalse(isSafeToDelete("/sdcard/Android/data"))
        assertFalse(isSafeToDelete("/sdcard/Android/obb"))
        assertFalse(isSafeToDelete("/sdcard/WhatsApp"))
        assertFalse(isSafeToDelete("/sdcard/DCIM"))
        assertFalse(isSafeToDelete("/sdcard/Download"))
        assertFalse(isSafeToDelete("/data/data/com.foo"))
        assertFalse(isSafeToDelete("/system/app/Foo.apk"))
        assertFalse(isSafeToDelete("/sdcard/../data/data/com.foo"))
        assertFalse(isSafeToDelete(""))
        assertFalse(isSafeToDelete("/sdcard/Android/data"))
    }
}
