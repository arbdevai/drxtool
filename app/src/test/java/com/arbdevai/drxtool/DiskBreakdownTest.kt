package com.arbdevai.drxtool

import com.arbdevai.drxtool.adb.buildAppDataItems
import com.arbdevai.drxtool.adb.buildMediaItems
import com.arbdevai.drxtool.data.JunkKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Rincian data aplikasi terbesar + media & unduhan (v1.4.7): kategori
 *  info saja — bukan sampah, tidak bisa dihapus dari aplikasi. */
class DiskBreakdownTest {

    @Test
    fun appDataItemsSortedDescAndCappedAt15() {
        val du = (1..16).joinToString("\n") { "$it\t/sdcard/Android/data/com.example.app$it" }
        val items = buildAppDataItems(du, emptySet())
        assertEquals(15, items.size)
        assertEquals("com.example.app16", items[0].path.substringAfterLast("/"))
        assertEquals(16L * 1024, items[0].sizeBytes)
        assertEquals("com.example.app2", items.last().path.substringAfterLast("/"))
    }

    @Test
    fun appDataItemsMarkInstalledVsLeftover() {
        val du = "718725\t/sdcard/Android/data/com.mobile.legends\n" +
            "100\t/sdcard/Android/data/com.ghost.app\n"
        val items = buildAppDataItems(du, setOf("com.mobile.legends"))
        assertEquals(2, items.size)
        assertTrue(items[0].detail.startsWith("Terpasang"))
        assertTrue(items[1].detail.startsWith("Sisa data"))
    }

    @Test
    fun appDataItemsAreDisplayOnly() {
        val du = "100\t/sdcard/Android/data/com.example.app\n"
        val item = buildAppDataItems(du, setOf("com.example.app"))[0]
        assertFalse(item.safeToDelete)
        assertFalse(item.selectedByDefault)
        assertEquals(JunkKind.APP_DATA, item.kind)
    }

    @Test
    fun appDataItemsSkipZeroSize() {
        val du = "0\t/sdcard/Android/data/com.empty\n5\t/sdcard/Android/data/com.small\n"
        val items = buildAppDataItems(du, emptySet())
        assertEquals(1, items.size)
        assertEquals("com.small", items[0].path.substringAfterLast("/"))
    }

    @Test
    fun mediaItemsSortedDescAndCappedAt10() {
        val du = (1..11).joinToString("\n") { "$it\t/sdcard/DCIM/Folder$it" }
        val items = buildMediaItems(du)
        assertEquals(10, items.size)
        assertEquals("Folder11", items[0].label)
        assertEquals(11L * 1024, items[0].sizeBytes)
    }

    @Test
    fun mediaItemsUseFolderNameAsLabel() {
        val du = "807794\t/sdcard/DCIM/Camera\n345384\t/sdcard/Download/file.zip\n"
        val items = buildMediaItems(du)
        assertEquals("Camera", items[0].label)
        assertEquals("file.zip", items[1].label)
    }

    @Test
    fun mediaItemsAreDisplayOnly() {
        val du = "100\t/sdcard/DCIM/Camera\n"
        val item = buildMediaItems(du)[0]
        assertFalse(item.safeToDelete)
        assertFalse(item.selectedByDefault)
        assertEquals(JunkKind.MEDIA_BREAKDOWN, item.kind)
    }
}
