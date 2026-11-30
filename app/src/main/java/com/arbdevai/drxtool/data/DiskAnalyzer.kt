package com.arbdevai.drxtool.data

/** Jenis sampah yang ditemukan Disk Analyzer. */
enum class JunkKind {
    LEFTOVER,
    CACHE,
    WHATSAPP,
    LARGE_FILE,
    APK,
    THUMBNAIL,
    EMPTY_FOLDER
}

/** Satu item sampah yang bisa dihapus: satu path di penyimpanan.
 *  [selectedByDefault] true hanya untuk yang aman dan jelas sampah
 *  (sisa data aplikasi yang sudah di-uninstall, cache, thumbnail,
 *  folder kosong, status WA yang sudah dilihat). Media WA, file besar
 *  dan APK default TIDAK tercentang — user yang memutuskan. */
data class JunkItem(
    val path: String,
    val label: String,
    val detail: String,
    val sizeBytes: Long,
    val kind: JunkKind,
    val safeToDelete: Boolean,
    val note: String = "",
    val selectedByDefault: Boolean = false
)

/** Satu kategori sampah (satu kartu di layar Disk Analyzer). */
data class JunkCategory(
    val kind: JunkKind,
    val title: String,
    val items: List<JunkItem>
) {
    val totalBytes: Long get() = items.sumOf { it.sizeBytes }
}

/** Ringkasan penyimpanan dari `df`. */
data class StorageInfo(
    val totalBytes: Long,
    val usedBytes: Long,
    val freeBytes: Long
)

/** Hasil satu kali pemindaian Disk Analyzer. */
data class DiskScanResult(
    val storage: StorageInfo?,
    val categories: List<JunkCategory>
) {
    val totalJunkBytes: Long get() = categories.sumOf { it.totalBytes }
    val totalItems: Int get() = categories.sumOf { it.items.size }
}

/** Hasil satu kali pembersihan. */
data class CleanResult(
    val deletedPaths: List<String>,
    val failedPaths: List<String>
)
