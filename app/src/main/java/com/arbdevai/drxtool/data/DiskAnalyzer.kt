package com.arbdevai.drxtool.data

/** Jenis sampah yang ditemukan Disk Analyzer. */
enum class JunkKind {
    LEFTOVER,
    CACHE,
    WHATSAPP,
    LARGE_FILE,
    APK,
    THUMBNAIL,
    EMPTY_FOLDER,
    // Jenis tambahan dari Deep Scan.
    TRASH,
    LOG_FOLDER,
    TELEGRAM_CACHE,
    THUMBDATA,
    OTA_ZIP,
    // Jenis info saja (v1.4.7): bukan sampah, tidak bisa dihapus dari
    // aplikasi. Itemnya selalu safeToDelete=false dan tidak tercentang.
    APP_DATA,
    MEDIA_BREAKDOWN
}

/** Jenis kategori yang hanya info (bukan sampah): itemnya tidak boleh
 *  dipilih/dihapus dan tidak dihitung sebagai sampah terdeteksi. */
val DISPLAY_ONLY_KINDS: Set<JunkKind> = setOf(JunkKind.APP_DATA, JunkKind.MEDIA_BREAKDOWN)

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

/** Hasil satu kali pemindaian Disk Analyzer. Kategori info saja
 *  (APP_DATA, MEDIA_BREAKDOWN) TIDAK dihitung sebagai sampah —
 *  data aplikasi dan media user bukan sampah, jadi angka "sampah
 *  terdeteksi" di layar tidak boleh membengkak karenanya. */
data class DiskScanResult(
    val storage: StorageInfo?,
    val categories: List<JunkCategory>
) {
    val totalJunkBytes: Long
        get() = categories.filter { it.kind !in DISPLAY_ONLY_KINDS }.sumOf { it.totalBytes }
    val totalItems: Int
        get() = categories.filter { it.kind !in DISPLAY_ONLY_KINDS }.sumOf { it.items.size }
}

/** Hasil satu kali pembersihan. */
data class CleanResult(
    val deletedPaths: List<String>,
    val failedPaths: List<String>
)

/** Hasil Deep Scan — cara kerja agen ADB: peta penuh /sdcard, sampah
 *  tersembunyi yang tidak ketemu scan biasa, dan diagnosis /data.
 *  [hiddenJunk] adalah kategori yang bisa dihapus (digabung ke hasil
 *  scan biasa); [folderBreakdown] dan [systemDirs] hanya info
 *  (bukan untuk dihapus sekali ketuk). */
data class DeepScanResult(
    /** Ukuran tiap entri di /sdcard (folder + file), urut terbesar. */
    val folderBreakdown: List<Pair<String, Long>>,
    /** Kategori sampah tersembunyi yang bisa dihapus. */
    val hiddenJunk: List<JunkCategory>,
    /** Subfolder /data yang bisa dibaca shell, beserta ukurannya. */
    val systemDirs: List<Pair<String, Long>>,
    /** Subfolder /data yang dicoba tapi tidak bisa dibaca (perlu root). */
    val unreadableSystemDirs: List<String>,
    /** Profil Android lain yang terdeteksi (Secure Folder / Second
     *  Space / profil kerja) — penyimpanannya tidak terlihat dari
     *  profil utama. */
    val otherUsers: List<String>
)
