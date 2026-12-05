package com.arbdevai.drxtool.adb

import com.arbdevai.drxtool.data.CleanResult
import com.arbdevai.drxtool.data.DeepScanResult
import com.arbdevai.drxtool.data.DiskScanResult
import com.arbdevai.drxtool.data.JunkCategory
import com.arbdevai.drxtool.data.JunkItem
import com.arbdevai.drxtool.data.JunkKind
import com.arbdevai.drxtool.data.PackageRepository
import com.arbdevai.drxtool.data.StorageInfo

/**
 * Disk Analyzer: memindai sampah di penyimpanan lewat shell ADB.
 *
 * Yang dipindai (semua di /sdcard, yang bisa dibaca shell UID 2000):
 * - Sisa data aplikasi: folder di Android/data|obb|media yang nama
 *   paketnya sudah tidak terpasang lagi.
 * - Cache aplikasi: Android/data/<pkg>/cache per aplikasi.
 * - WhatsApp (dan WhatsApp Business): media terkirim, pesan suara,
 *   audio, dokumen, stiker, status yang sudah dilihat, database dan
 *   cadangan lokal. Database/cadangan ditandai hati-hati (bukan default
 *   tercentang) karena menghapusnya menghilangkan kemampuan restore chat.
 * - File besar (>50 MB, di luar folder Android dan WhatsApp).
 * - File APK di penyimpanan (di luar folder Android).
 * - Thumbnail DCIM/Pictures (dibuat ulang otomatis oleh sistem).
 * - Folder kosong (maks. 3 level di bawah /sdcard).
 *
 * /data/data TIDAK bisa dipindai: shell tidak punya izin baca data
 * privat aplikasi lain. Itu batasan ADB, bukan bug.
 *
 * Semua panggilan shell BERURUTAN (pelajaran v1.4.2: stream paralel
 * bisa macet). Setiap tahap defensif: kalau satu perintah gagal,
 * kategorinya kosong dan pemindaian lanjut ke tahap berikut.
 */
class DiskAnalyzer(private val adb: AdbRepository) {

    /** Ringkasan penyimpanan dari `df -k /storage/emulated/0`. */
    suspend fun getStorageInfo(): StorageInfo? {
        val out = adb.runShell("df -k /storage/emulated/0")
        if (!out.success) return null
        return parseDfOutput(out.output)
    }

    /** Satu kali pemindaian penuh. [onStage] dipanggil dengan nama tahap
     *  yang sedang berjalan, supaya UI bisa menampilkan progres. */
    suspend fun scan(onStage: (String) -> Unit = {}): DiskScanResult {
        onStage("Memeriksa penyimpanan…")
        val storage = try {
            getStorageInfo()
        } catch (e: Exception) {
            DrxLogger.w("Disk", "df gagal: ${e.message}")
            null
        }

        onStage("Memuat daftar paket terpasang…")
        val installed = try {
            val out = adb.runShell("pm list packages --user 0")
            if (out.success) parsePackageNames(out.output) else emptySet()
        } catch (e: Exception) {
            DrxLogger.w("Disk", "pm list packages gagal: ${e.message}")
            emptySet()
        }

        val categories = mutableListOf<JunkCategory>()

        // Rincian pemakan tempat terbesar dulu (hanya info, v1.4.7):
        // jawaban langsung untuk "kenapa penyimpanan penuh" — di HP
        // Samsung user, MLBB 702 MB + Honor of Kings 313 MB + DCIM
        // 789 MB, bukan sisa-sisa aplikasi.
        onStage("Memetakan data aplikasi terbesar…")
        scanAppDataBreakdown(installed)?.let { categories.add(it) }

        onStage("Memetakan media & unduhan…")
        scanMediaBreakdown()?.let { categories.add(it) }

        onStage("Memindai sisa data aplikasi…")
        scanLeftover(installed)?.let { categories.add(it) }

        onStage("Memindai cache aplikasi…")
        scanCache()?.let { categories.add(it) }

        onStage("Memindai WhatsApp…")
        scanWhatsApp()?.let { categories.add(it) }

        onStage("Mencari file besar…")
        scanLargeFiles()?.let { categories.add(it) }

        onStage("Mencari file APK…")
        scanApks()?.let { categories.add(it) }

        onStage("Memindai thumbnail & folder kosong…")
        scanThumbnails()?.let { categories.add(it) }
        scanEmptyFolders()?.let { categories.add(it) }

        return DiskScanResult(storage = storage, categories = categories)
    }

    /** Sisa data aplikasi: folder Android/data|obb|media yang paketnya
     *  sudah tidak terpasang. Aman dihapus — aplikasinya sudah tidak ada. */
    private suspend fun scanLeftover(installed: Set<String>): JunkCategory? {
        val items = mutableListOf<JunkItem>()
        val parents = listOf(
            "/sdcard/Android/data" to "Android/data",
            "/sdcard/Android/obb" to "Android/obb",
            "/sdcard/Android/media" to "Android/media"
        )
        for ((dir, shortParent) in parents) {
            val out = adb.runShell("ls -1 $dir 2>/dev/null")
            if (!out.success) continue
            val leftover = leftoverDirs(parseFindOutput(out.output), installed)
            if (leftover.isEmpty()) continue
            for (chunk in leftover.chunked(25)) {
                val paths = chunk.map { "$dir/$it" }
                val duOut = adb.runShell("du -sk ${paths.joinToString(" ") { "'$it'" }} 2>/dev/null")
                if (!duOut.success) continue
                for ((path, size) in parseDuOutput(duOut.output)) {
                    val pkg = path.substringAfterLast("/")
                    items.add(
                        JunkItem(
                            path = path,
                            label = PackageRepository.prettyLabel(pkg),
                            detail = "Sisa data di $shortParent • $pkg",
                            sizeBytes = size,
                            kind = JunkKind.LEFTOVER,
                            safeToDelete = true,
                            selectedByDefault = true
                        )
                    )
                }
            }
        }
        if (items.isEmpty()) return null
        return JunkCategory(
            kind = JunkKind.LEFTOVER,
            title = "Sisa data aplikasi",
            items = items.sortedByDescending { it.sizeBytes }
        )
    }

    /** Data aplikasi terbesar: ukuran tiap folder di Android data,
     *  urut terbesar (maks. 15). Hanya info — data aplikasi yang masih
     *  terpasang bukan sampah dan tidak bisa dihapus dari sini (hapus
     *  data aplikasi = aplikasi kehilangan simpanan dan file
     *  offline-nya). Keterangan terpasang/sisa data dari daftar paket
     *  terpasang yang sama dengan pemindai sisa data. */
    private suspend fun scanAppDataBreakdown(installed: Set<String>): JunkCategory? {
        val out = adb.runShell("du -sk /sdcard/Android/data/* 2>/dev/null")
        if (!out.success) return null
        val items = buildAppDataItems(out.output, installed)
        if (items.isEmpty()) return null
        return JunkCategory(
            kind = JunkKind.APP_DATA,
            title = "Data aplikasi terbesar",
            items = items
        )
    }

    /** Subfolder DCIM dan Download, urut terbesar (maks. 10). Hanya
     *  info — foto/video dan unduhan adalah konten user, bukan sampah. */
    private suspend fun scanMediaBreakdown(): JunkCategory? {
        val out = adb.runShell("du -sk /sdcard/DCIM/* /sdcard/Download/* 2>/dev/null")
        if (!out.success) return null
        val items = buildMediaItems(out.output)
        if (items.isEmpty()) return null
        return JunkCategory(
            kind = JunkKind.MEDIA_BREAKDOWN,
            title = "Media & unduhan",
            items = items
        )
    }

    /** Cache aplikasi per paket (Android/data/<pkg>/cache). */
    private suspend fun scanCache(): JunkCategory? {
        val out = adb.runShell("du -sk /sdcard/Android/data/*/cache 2>/dev/null")
        if (!out.success) return null
        val items = parseDuOutput(out.output)
            .filter { it.second > 0 }
            .map { (path, size) ->
                val pkg = path.removePrefix("/sdcard/Android/data/").substringBefore("/")
                JunkItem(
                    path = path,
                    label = PackageRepository.prettyLabel(pkg),
                    detail = "Cache • $pkg",
                    sizeBytes = size,
                    kind = JunkKind.CACHE,
                    safeToDelete = true,
                    selectedByDefault = true
                )
            }
            .sortedByDescending { it.sizeBytes }
        if (items.isEmpty()) return null
        return JunkCategory(
            kind = JunkKind.CACHE,
            title = "Cache aplikasi",
            items = items
        )
    }

    /** WhatsApp dan WhatsApp Business: hanya subfolder sampah yang
     *  dihitung (media terkirim, pesan suara, status, database, dst),
     *  bukan seluruh folder WhatsApp — gambar/video yang diterima
     *  adalah konten user, bukan sampah. */
    private suspend fun scanWhatsApp(): JunkCategory? {
        val items = mutableListOf<JunkItem>()
        val apps = listOf(
            "WhatsApp" to listOf(
                "/sdcard/Android/media/com.whatsapp/WhatsApp",
                "/sdcard/WhatsApp"
            ),
            "WhatsApp Business" to listOf(
                "/sdcard/Android/media/com.whatsapp.w4b/WhatsApp Business",
                "/sdcard/WhatsApp Business"
            )
        )
        // (subfolder relatif, label, aman dihapus, catatan, default centang)
        val subfolders = listOf(
            Subfolder("Media/WhatsApp Images/Sent", "Gambar terkirim", true, "", false),
            Subfolder("Media/WhatsApp Video/Sent", "Video terkirim", true, "", false),
            Subfolder("Media/WhatsApp Voice Notes", "Pesan suara", true, "", false),
            Subfolder("Media/WhatsApp Audio", "Audio", true, "", false),
            Subfolder("Media/WhatsApp Documents", "Dokumen", true, "", false),
            Subfolder("Media/WhatsApp Stickers", "Stiker", true, "", false),
            Subfolder("Media/.Statuses", "Status yang dilihat", true, "", true),
            Subfolder(
                "Databases", "Database chat (cadangan)", false,
                "Berisi cadangan chat. Dihapus berarti chat lama tidak bisa di-restore dari cadangan lokal.",
                false
            ),
            Subfolder(
                "Backups", "Cadangan lokal", false,
                "Cadangan chat lokal. Dihapus berarti chat lama tidak bisa di-restore dari cadangan lokal.",
                false
            )
        )
        for ((appLabel, candidates) in apps) {
            // -1 wajib: channel shell aplikasi pernah mengembalikan ls
            // dalam kolom (bukti log Samsung 2026-12-05), jadi nama bisa
            // tergabung satu baris dan base-nya salah baca.
            val lsOut = adb.runShell(
                "ls -1d ${candidates.joinToString(" ") { "'$it'" }} 2>/dev/null"
            )
            // JANGAN tulis `if (sukses) f() else null ?: continue`: cabang
            // else menyerap Elvis-nya, jadi saat ls sukses tapi kosong
            // (WhatsApp Business tidak terpasang) base jadi null tanpa
            // continue — lalu ter-interpolasi jadi string "null" dan
            // perintah du jalan dengan path 'null/Media/...' (log v1.4.4).
            if (!lsOut.success) continue
            val base = whatsappBaseDir(lsOut.output) ?: continue
            val quoted = subfolders.joinToString(" ") { "'$base/${it.relative}'" }
            val duOut = adb.runShell("du -sk $quoted 2>/dev/null")
            if (!duOut.success) continue
            for ((path, size) in parseDuOutput(duOut.output)) {
                val sub = subfolders.firstOrNull { path == "$base/${it.relative}" }
                    ?: continue
                items.add(
                    JunkItem(
                        path = path,
                        label = "$appLabel • ${sub.label}",
                        detail = path,
                        sizeBytes = size,
                        kind = JunkKind.WHATSAPP,
                        safeToDelete = sub.safe,
                        note = sub.note,
                        selectedByDefault = sub.defaultSelected
                    )
                )
            }
        }
        if (items.isEmpty()) return null
        return JunkCategory(
            kind = JunkKind.WHATSAPP,
            title = "WhatsApp",
            items = items.sortedByDescending { it.sizeBytes }
        )
    }

    private data class Subfolder(
        val relative: String,
        val label: String,
        val safe: Boolean,
        val note: String,
        val defaultSelected: Boolean
    )

    /** File >50 MB di luar folder Android (data aplikasi) dan WhatsApp. */
    private suspend fun scanLargeFiles(): JunkCategory? {
        val out = adb.runShell(
            "find /sdcard -maxdepth 5 -type f -size +50M " +
                "-not -path '*/Android/*' -not -path '*WhatsApp*' 2>/dev/null"
        )
        if (!out.success) return null
        val paths = parseFindOutput(out.output).take(100)
        if (paths.isEmpty()) return null
        val items = mutableListOf<JunkItem>()
        for (chunk in paths.chunked(25)) {
            val duOut = adb.runShell("du -sk ${chunk.joinToString(" ") { "'$it'" }} 2>/dev/null")
            if (!duOut.success) continue
            for ((path, size) in parseDuOutput(duOut.output)) {
                items.add(
                    JunkItem(
                        path = path,
                        label = path.substringAfterLast("/"),
                        detail = path,
                        sizeBytes = size,
                        kind = JunkKind.LARGE_FILE,
                        safeToDelete = true,
                        selectedByDefault = false
                    )
                )
            }
        }
        if (items.isEmpty()) return null
        return JunkCategory(
            kind = JunkKind.LARGE_FILE,
            title = "File besar (>50 MB)",
            items = items.sortedByDescending { it.sizeBytes }.take(20)
        )
    }

    /** File .apk di penyimpanan (maks. 3 level, di luar folder Android). */
    private suspend fun scanApks(): JunkCategory? {
        val out = adb.runShell(
            "find /sdcard -maxdepth 3 -name '*.apk' -type f " +
                "-not -path '*/Android/*' 2>/dev/null"
        )
        if (!out.success) return null
        val paths = parseFindOutput(out.output).take(50)
        if (paths.isEmpty()) return null
        val items = mutableListOf<JunkItem>()
        for (chunk in paths.chunked(25)) {
            val duOut = adb.runShell("du -sk ${chunk.joinToString(" ") { "'$it'" }} 2>/dev/null")
            if (!duOut.success) continue
            for ((path, size) in parseDuOutput(duOut.output)) {
                items.add(
                    JunkItem(
                        path = path,
                        label = path.substringAfterLast("/"),
                        detail = path,
                        sizeBytes = size,
                        kind = JunkKind.APK,
                        safeToDelete = true,
                        selectedByDefault = false
                    )
                )
            }
        }
        if (items.isEmpty()) return null
        return JunkCategory(
            kind = JunkKind.APK,
            title = "File APK",
            items = items.sortedByDescending { it.sizeBytes }
        )
    }

    /** Thumbnail DCIM/Pictures — dibuat ulang otomatis oleh sistem. */
    private suspend fun scanThumbnails(): JunkCategory? {
        val out = adb.runShell(
            "du -sk /sdcard/DCIM/.thumbnails /sdcard/Pictures/.thumbnails 2>/dev/null"
        )
        if (!out.success) return null
        val items = parseDuOutput(out.output)
            .filter { it.second > 0 }
            .map { (path, size) ->
                JunkItem(
                    path = path,
                    label = "Thumbnail ${path.substringAfter("/sdcard/").substringBefore("/")}",
                    detail = path,
                    sizeBytes = size,
                    kind = JunkKind.THUMBNAIL,
                    safeToDelete = true,
                    selectedByDefault = true
                )
            }
        if (items.isEmpty()) return null
        return JunkCategory(
            kind = JunkKind.THUMBNAIL,
            title = "Thumbnail",
            items = items.sortedByDescending { it.sizeBytes }
        )
    }

    /** Folder kosong (maks. 3 level di bawah /sdcard). */
    private suspend fun scanEmptyFolders(): JunkCategory? {
        val out = adb.runShell("find /sdcard -maxdepth 3 -type d -empty 2>/dev/null")
        if (!out.success) return null
        val paths = parseFindOutput(out.output)
            .filter { it != "/sdcard" }
            .take(50)
        if (paths.isEmpty()) return null
        val items = paths.map { path ->
            JunkItem(
                path = path,
                label = path.substringAfterLast("/"),
                detail = path,
                sizeBytes = 0L,
                kind = JunkKind.EMPTY_FOLDER,
                safeToDelete = true,
                selectedByDefault = true
            )
        }
        return JunkCategory(
            kind = JunkKind.EMPTY_FOLDER,
            title = "Folder kosong",
            items = items
        )
    }

    /** Hapus path yang dipilih dengan `rm -rf`. Hanya path yang lolos
     *  [isSafeToDelete] yang dieksekusi; sisanya dilaporkan gagal tanpa
     *  disentuh. Setelah hapus, dicek dengan `ls -d` mana yang masih ada. */
    suspend fun clean(paths: List<String>): CleanResult {
        val safe = paths.distinct().filter { isSafeToDelete(it) }
        val unsafe = paths.distinct() - safe.toSet()
        if (safe.isEmpty()) {
            return CleanResult(deletedPaths = emptyList(), failedPaths = unsafe)
        }
        for (chunk in safe.chunked(20)) {
            val quoted = chunk.joinToString(" ") { "'$it'" }
            adb.runShell("rm -rf -- $quoted")
        }
        val checkOut = adb.runShell(
            "ls -1d ${safe.joinToString(" ") { "'$it'" }} 2>/dev/null"
        )
        val stillThere = if (checkOut.success) {
            parseFindOutput(checkOut.output).toSet()
        } else {
            emptySet()
        }
        val deleted = safe.filter { it !in stillThere }
        val failed = (safe - deleted.toSet()) + unsafe
        return CleanResult(deletedPaths = deleted, failedPaths = failed)
    }

    /**
     * Deep Scan — replikasi cara kerja agen ADB: peta penuh /sdcard,
     * sampah tersembunyi yang tidak ketemu scan biasa, dan diagnosis
     * /data. Semua perintah shell yang sama seperti yang dijalankan
     * agen lewat `adb shell` — channel-nya sama (UID 2000), jadi apa
     * yang bisa dibaca agen bisa dibaca dari sini juga. Yang tidak
     * bisa dibaca dilaporkan sebagai tidak bisa dibaca, bukan disembunyikan.
     */
    suspend fun deepScan(onStage: (String) -> Unit = {}): DeepScanResult {
        onStage("Memetakan folder penyimpanan…")
        val breakdown = scanFolderBreakdown()

        onStage("Mencari tong sampah tersembunyi…")
        val trash = scanTrashBins()

        onStage("Mencari folder log…")
        val logs = scanLogFolders()

        onStage("Memindai cache Telegram…")
        val telegram = scanTelegramCache()

        onStage("Mencari file thumbnail…")
        val thumbdata = scanThumbdata()

        onStage("Mencari paket update…")
        val ota = scanOtaZips()

        onStage("Memeriksa folder sistem…")
        val (systemDirs, unreadable) = probeSystemDirs()

        onStage("Memeriksa profil lain…")
        val otherUsers = scanOtherUsers()

        val hidden = listOfNotNull(trash, logs, telegram, thumbdata, ota)
        return DeepScanResult(
            folderBreakdown = breakdown,
            hiddenJunk = hidden,
            systemDirs = systemDirs,
            unreadableSystemDirs = unreadable,
            otherUsers = otherUsers
        )
    }

    /** Peta /sdcard: ukuran tiap entri tingkat atas (folder + file),
     *  urut terbesar. Hanya info — bukan untuk dihapus sekali ketuk. */
    private suspend fun scanFolderBreakdown(): List<Pair<String, Long>> {
        // -1 wajib: channel shell aplikasi mengembalikan `ls -A` dalam
        // bentuk kolom (log Samsung 2026-12-05: 3 baris nama tergabung),
        // jadi `du -sk` menerima nama gabungan, hasilnya kosong, dan
        // peta folder Deep Scan kosong. `ls -A1` memaksa satu nama per
        // baris apa pun channel-nya.
        val lsOut = adb.runShell("ls -A1 /sdcard 2>/dev/null")
        if (!lsOut.success) return emptyList()
        val names = parseFindOutput(lsOut.output)
        if (names.isEmpty()) return emptyList()
        val sizes = mutableListOf<Pair<String, Long>>()
        for (chunk in names.chunked(20)) {
            val paths = chunk.map { "/sdcard/$it" }
            val duOut = adb.runShell(
                "du -sk ${paths.joinToString(" ") { "'$it'" }} 2>/dev/null"
            )
            if (!duOut.success) continue
            sizes.addAll(parseDuOutput(duOut.output))
        }
        return sizes.sortedByDescending { it.second }.take(15)
    }

    /** Ukur daftar path dan jadikan JunkItem. Dipakai semua tahap Deep
     *  Scan yang menghasilkan path untuk dihapus. */
    private suspend fun sizeItems(
        paths: List<String>,
        kind: JunkKind,
        labelFor: (String) -> String,
        safe: Boolean = true,
        defaultSelected: Boolean = false,
        note: String = ""
    ): List<JunkItem> {
        val items = mutableListOf<JunkItem>()
        for (chunk in paths.chunked(25)) {
            val duOut = adb.runShell(
                "du -sk ${chunk.joinToString(" ") { "'$it'" }} 2>/dev/null"
            )
            if (!duOut.success) continue
            for ((path, size) in parseDuOutput(duOut.output)) {
                if (size <= 0) continue
                items.add(
                    JunkItem(
                        path = path,
                        label = labelFor(path),
                        detail = path,
                        sizeBytes = size,
                        kind = kind,
                        safeToDelete = safe,
                        note = note,
                        selectedByDefault = defaultSelected
                    )
                )
            }
        }
        return items.sortedByDescending { it.sizeBytes }
    }

    /** Tong sampah tersembunyi: folder bernama trash atau recycle dan
     *  .Trash — tempat file yang sudah "dihapus" tapi masih makan
     *  tempat (galeri Samsung/Xiaomi menyimpan 30 hari). */
    private suspend fun scanTrashBins(): JunkCategory? {
        val found = mutableSetOf<String>()
        val commands = listOf(
            "find /sdcard -maxdepth 4 -type d \\( -iname '*trash*' -o -iname '*recycle*' \\) 2>/dev/null",
            "find /sdcard -maxdepth 3 -type d -name '.Trash*' 2>/dev/null"
        )
        for (cmd in commands) {
            val out = adb.runShell(cmd)
            if (!out.success) continue
            found.addAll(
                parseFindOutput(out.output)
                    .filter { isTrashDirName(it.substringAfterLast("/")) }
            )
        }
        val items = sizeItems(
            paths = found.toList(),
            kind = JunkKind.TRASH,
            labelFor = { "Tong sampah • ${it.substringAfterLast("/")}" },
            defaultSelected = true
        )
        if (items.isEmpty()) return null
        return JunkCategory(
            kind = JunkKind.TRASH,
            title = "Tong sampah",
            items = items
        )
    }

    /** Folder log di /sdcard (mis. MIUI/debug_log yang ditulis terus
     *  oleh Xiaomi). Filter nama diketatkan di Kotlin supaya "catalog"
     *  tidak ikut kehapus. */
    private suspend fun scanLogFolders(): JunkCategory? {
        val out = adb.runShell(
            "find /sdcard -maxdepth 3 -type d -iname '*log*' 2>/dev/null"
        )
        if (!out.success) return null
        val paths = parseFindOutput(out.output)
            .filter { isLogDirName(it.substringAfterLast("/")) }
        val items = sizeItems(
            paths = paths,
            kind = JunkKind.LOG_FOLDER,
            labelFor = { "Log • ${it.substringAfterLast("/")}" },
            defaultSelected = true
        )
        if (items.isEmpty()) return null
        return JunkCategory(
            kind = JunkKind.LOG_FOLDER,
            title = "Folder log",
            items = items
        )
    }

    /** Cache Telegram (video/dokumen/audio/gambar yang sudah diunduh —
     *  bisa diunduh ulang dari chat). Lokasi lama dan baru dicek. */
    private suspend fun scanTelegramCache(): JunkCategory? {
        val candidates = listOf(
            "/sdcard/Telegram/Telegram Video",
            "/sdcard/Telegram/Telegram Documents",
            "/sdcard/Telegram/Telegram Audio",
            "/sdcard/Telegram/Telegram Images",
            "/sdcard/Android/media/org.telegram.messenger/Telegram/Telegram Video",
            "/sdcard/Android/media/org.telegram.messenger/Telegram/Telegram Documents",
            "/sdcard/Android/media/org.telegram.messenger/Telegram/Telegram Audio",
            "/sdcard/Android/media/org.telegram.messenger/Telegram/Telegram Images"
        )
        val items = sizeItems(
            paths = candidates,
            kind = JunkKind.TELEGRAM_CACHE,
            labelFor = { "Telegram • ${it.substringAfterLast("/")}" },
            defaultSelected = false,
            note = "File bisa diunduh ulang dari chat."
        )
        if (items.isEmpty()) return null
        return JunkCategory(
            kind = JunkKind.TELEGRAM_CACHE,
            title = "Cache Telegram",
            items = items
        )
    }

    /** File .thumbdata* — indeks thumbnail yang bisa membengkak sampai
     *  GB-an. Dibuat ulang otomatis oleh sistem. */
    private suspend fun scanThumbdata(): JunkCategory? {
        val out = adb.runShell(
            "find /sdcard -maxdepth 4 -name '.thumbdata*' -type f 2>/dev/null"
        )
        if (!out.success) return null
        val items = sizeItems(
            paths = parseFindOutput(out.output),
            kind = JunkKind.THUMBDATA,
            labelFor = { it.substringAfterLast("/") },
            defaultSelected = true
        )
        if (items.isEmpty()) return null
        return JunkCategory(
            kind = JunkKind.THUMBDATA,
            title = "File thumbnail (.thumbdata)",
            items = items
        )
    }

    /** File .zip >200 MB di penyimpanan — biasanya paket update/OTA
     *  yang ketinggalan di Download. */
    private suspend fun scanOtaZips(): JunkCategory? {
        val out = adb.runShell(
            "find /sdcard -maxdepth 3 -name '*.zip' -type f -size +200M 2>/dev/null"
        )
        if (!out.success) return null
        val items = sizeItems(
            paths = parseFindOutput(out.output),
            kind = JunkKind.OTA_ZIP,
            labelFor = { it.substringAfterLast("/") },
            defaultSelected = false
        )
        if (items.isEmpty()) return null
        return JunkCategory(
            kind = JunkKind.OTA_ZIP,
            title = "Paket update (ZIP >200 MB)",
            items = items
        )
    }

    /** Coba ukur subfolder /data yang sering jadi biang "penyimpanan
     *  penuh tapi aplikasi sudah kosong": log, tombstone, dalvik-cache,
     *  file OTA. Yang bisa dibaca shell dilaporkan ukurannya; yang
     *  tidak bisa dibaca dilaporkan sebagai tidak bisa dibaca. */
    private suspend fun probeSystemDirs(): Pair<List<Pair<String, Long>>, List<String>> {
        val dirs = listOf(
            "/data/log", "/data/tombstones", "/data/anr", "/data/system/dropbox",
            "/data/ota_package", "/data/fota", "/data/dalvik-cache",
            "/data/misc", "/data/cache", "/data/app"
        )
        val out = adb.runShell(
            "du -sk ${dirs.joinToString(" ") { "'$it'" }} 2>/dev/null"
        )
        val readable = if (out.success) parseDuOutput(out.output) else emptyList()
        val readablePaths = readable.map { it.first }.toSet()
        return readable to dirs.filter { it !in readablePaths }
    }

    /** Profil Android lain (Secure Folder / Second Space / profil
     *  kerja) — penyimpanannya tidak terlihat dari profil utama. */
    private suspend fun scanOtherUsers(): List<String> {
        val out = adb.runShell("pm list users")
        if (!out.success) return emptyList()
        return parseUsersOutput(out.output)
    }

    /** Bersihkan cache internal semua aplikasi lewat `pm trim-caches`:
     *  sistem membebaskan cache sampai ruang kosong mencapai target
     *  (ruang kosong sekarang + 1 GB). Mengembalikan byte yang
     *  berhasil dibebaskan, atau null kalau gagal. Tanpa root. */
    suspend fun trimCaches(): Long? {
        val before = getStorageInfo() ?: return null
        val target = before.freeBytes + 1024L * 1024 * 1024
        val out = adb.runShell("pm trim-caches $target", timeoutMillis = 120_000)
        if (!out.success) return null
        val after = getStorageInfo() ?: return null
        return (after.freeBytes - before.freeBytes).coerceAtLeast(0)
    }
}

/** Parse output `pm list users`: ambil profil selain Owner (id 0).
 *  Format baris: `UserInfo{10:Secure Folder:30} running`. */
internal fun parseUsersOutput(output: String): List<String> {
    val result = mutableListOf<String>()
    val regex = Regex("""UserInfo\{(\d+):([^:}]+)""")
    for (line in output.lines()) {
        val match = regex.find(line) ?: continue
        val id = match.groupValues[1].toIntOrNull() ?: continue
        if (id == 0) continue
        result.add("$id: ${match.groupValues[2].trim()}")
    }
    return result
}

/** Nama folder tong sampah yang kuat (bukan sekadar mengandung kata
 *  "trash" — supaya folder aplikasi yang kebetulan bernama mirip tidak
 *  ikut terhapus). */
internal fun isTrashDirName(name: String): Boolean {
    val lower = name.lowercase()
    return lower == "trash" || lower == ".trash" || lower == "trashbin" ||
        lower == ".trashbin" || lower.startsWith(".trash") ||
        lower == "recycle" || lower == ".recycle" || lower == "recycle bin"
}

/** Nama folder log yang kuat. Sengaja ketat: "catalog" berakhiran
 *  "log" tapi bukan folder log, jadi tidak boleh lolos. */
internal fun isLogDirName(name: String): Boolean {
    val lower = name.lowercase()
    return lower == "log" || lower == "logs" || lower == "debug_log" ||
        lower.endsWith("_log") || lower.endsWith("_logs")
}

/** Parse output `df -k`: cari baris yang mount point-nya
 *  /storage/emulated/0, ambil total/used/available (kolom 2-4, KB). */
internal fun parseDfOutput(output: String): StorageInfo? {
    for (line in output.lines()) {
        val parts = line.trim().split(Regex("\\s+"))
        if (parts.size < 6) continue
        val mount = parts.last()
        if (mount != "/storage/emulated/0" && mount != "/sdcard") continue
        val totalKb = parts[1].toLongOrNull() ?: continue
        val usedKb = parts[2].toLongOrNull() ?: continue
        val availKb = parts[3].toLongOrNull() ?: continue
        return StorageInfo(
            totalBytes = totalKb * 1024,
            usedBytes = usedKb * 1024,
            freeBytes = availKb * 1024
        )
    }
    return null
}

/** Parse output `du -sk`: baris "ukuranKB<TAB>path". Ukuran dikali
 *  1024 jadi byte. Baris yang tidak cocok dilewati. */
internal fun parseDuOutput(output: String): List<Pair<String, Long>> {
    val result = mutableListOf<Pair<String, Long>>()
    for (line in output.lines()) {
        val trimmed = line.trim()
        if (trimmed.isEmpty()) continue
        val parts = trimmed.split(Regex("\\s+"), limit = 2)
        if (parts.size < 2) continue
        val sizeKb = parts[0].toLongOrNull() ?: continue
        val path = parts[1].trim()
        if (path.isEmpty()) continue
        result.add(path to sizeKb * 1024)
    }
    return result
}

/** Parse output perintah yang menghasilkan daftar path per baris
 *  (`ls -1`, `find`): buang baris kosong. */
internal fun parseFindOutput(output: String): List<String> =
    output.lines().map { it.trim() }.filter { it.isNotEmpty() }

/** Folder yang nama paketnya sudah tidak terpasang lagi. */
internal fun leftoverDirs(dirNames: List<String>, installed: Set<String>): List<String> =
    dirNames.filter { it !in installed }

/** Bangun item rincian data aplikasi dari output du pada folder
 *  Android data: label dari nama paket, keterangan terpasang/sisa
 *  data dari daftar paket terpasang. Urut terbesar, maks. 15. Hanya
 *  info (safeToDelete=false, tidak tercentang) — data aplikasi yang
 *  masih terpasang bukan sampah. */
internal fun buildAppDataItems(duOutput: String, installed: Set<String>): List<JunkItem> =
    parseDuOutput(duOutput)
        .filter { it.second > 0 }
        .sortedByDescending { it.second }
        .take(15)
        .map { (path, size) ->
            val pkg = path.substringAfterLast("/")
            val isInstalled = pkg in installed
            JunkItem(
                path = path,
                label = PackageRepository.prettyLabel(pkg),
                detail = if (isInstalled) "Terpasang • $pkg" else "Sisa data • $pkg",
                sizeBytes = size,
                kind = JunkKind.APP_DATA,
                safeToDelete = false,
                note = "Hanya info — data aplikasi tidak bisa dihapus dari sini.",
                selectedByDefault = false
            )
        }

/** Bangun item rincian media dari output du pada subfolder DCIM dan
 *  Download. Urut terbesar, maks. 10. Hanya info (safeToDelete=false,
 *  tidak tercentang). */
internal fun buildMediaItems(duOutput: String): List<JunkItem> =
    parseDuOutput(duOutput)
        .filter { it.second > 0 }
        .sortedByDescending { it.second }
        .take(10)
        .map { (path, size) ->
            JunkItem(
                path = path,
                label = path.substringAfterLast("/"),
                detail = path,
                sizeBytes = size,
                kind = JunkKind.MEDIA_BREAKDOWN,
                safeToDelete = false,
                note = "Hanya info — hapus manual lewat file manager kalau perlu.",
                selectedByDefault = false
            )
        }

/** Folder dasar WhatsApp yang dipakai: baris pertama hasil `ls -d`
 *  (kandidat Android/media didahulukan karena itu lokasi aktif di
 *  Android 11+; /sdcard/WhatsApp adalah lokasi lama). */
internal fun whatsappBaseDir(lsOutput: String): String? =
    parseFindOutput(lsOutput).firstOrNull()

/** Pengaman hapus: hanya path di bawah /sdcard dengan kedalaman minimal
 *  2 segmen, bukan folder tingkat atas yang dilindungi, dan tanpa "..".
 *  Ini lapisan kedua — pemindai hanya pernah menghasilkan path yang
 *  lolos aturan ini, tapi clean() tidak pernah percaya begitu saja. */
internal fun isSafeToDelete(rawPath: String): Boolean {
    val path = rawPath.trim()
    if (path.isEmpty()) return false
    if (".." in path) return false
    val normalized = if (path.startsWith("/storage/emulated/0/")) {
        "/sdcard" + path.removePrefix("/storage/emulated/0")
    } else {
        path
    }
    if (!normalized.startsWith("/sdcard/")) return false
    val rest = normalized.removePrefix("/sdcard/").trim('/')
    val segments = rest.split('/')
    if (segments.size < 2) return false
    val protected = setOf(
        "Android", "Android/data", "Android/obb", "Android/media",
        "DCIM", "Pictures", "WhatsApp", "WhatsApp Business",
        "Android/media/com.whatsapp", "Android/media/com.whatsapp.w4b",
        "Download", "Documents", "Movies", "Music"
    )
    if (rest in protected) return false
    return true
}
