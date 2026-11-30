# Product Requirement Document (PRD) — DrxTool

## 1. Identitas Aplikasi
- **Nama Aplikasi:** DrxTool
- **Nama panjang:** Droid Execution Tool
- **Package Name:** com.arbdevai.drxtool
- **Repo:** arbdevai/drxtool
- **Min SDK / Target SDK:** 30 (Android 11) / 36 (Android 16)
- **Arsitektur:** Single-Activity, Jetpack Compose Material3, MVVM + StateFlow. Lapisan Data (AdbRepository, PackageRepository, HistoryRepository) + UI (ViewModel + layar Compose). Belum ada Domain layer terpisah — penegakan aturan bisnis (mis. blokir DO_NOT_REMOVE) saat ini di ViewModel, bukan di Domain; refactor ke Clean Architecture penuh dicatat sebagai backlog.

## 2. Keputusan Inti (disetujui user 2026-11-29)
- **Tanpa Shizuku.** Alasan: upscale lebih mudah, tidak ada dependensi aplikasi pihak ketiga, tidak ada konflik server ADB dengan Shizuku/LADB.
- **ADB wireless murni di dalam app.** Menggunakan library `libadb-android` 3.1.1 (MuntashirAkon, dual GPL-3.0 / Apache-2.0 — dipakai di bawah lisensi Apache-2.0) + `conscrypt-android` 2.5.3 (TLS 1.3) + SpongyCastle (generasi keypair RSA + sertifikat X.509 self-signed).
- **Alur:** Pairing SPAKE2+TLS 1.3 ke port pairing Wireless Debugging (kode 6 digit) -> koneksi TLS 1.3 ke port connect (auto-discovery mDNS `_adb-tls-connect._tcp` via `connectTls`, fallback input manual host 127.0.0.1 + port) -> shell UID 2000 -> `pm` commands.
- **Tanpa binary adb native.** Tidak ada bundling `adb` per-ABI seperti LADB (GPLv3, ukuran besar, lifecycle server). Semua protokol di Kotlin/Java lewat libadb. Ini yang membuat upscale mudah: tambah perintah = tambah satu fungsi `AdbRepository.runShell()`, bukan tambah binary.
- **Listing paket.** Perangkat sendiri (loopback): daftar aplikasi dibaca dari PackageManager lokal (cepat) + daftar paket yang di-uninstall user 0 beserta path APK dari ADB (`pm list packages -f -u`). Perangkat lain: semua data dari shell ADB perangkat itu (`listPackagesRemote`). ADB juga dipakai untuk eksekusi istimewa (uninstall/disable/restore). Membutuhkan `QUERY_ALL_PACKAGES` (Android 11+).

## 3. Kebutuhan Teknis & Native
- **Native Engine:** None (pure Kotlin). Conscrypt membawa native TLS per-ABI lewat Gradle, bukan kode native milik app.
- **Storage:** Jetpack DataStore Preferences — kunci ADB (RSA private + sertifikat, file privat app), host & port terakhir (ConnectPrefs, sejak v1.4.2), path APK update yang tertunda, dan riwayat aksi sebagai JSON (kotlinx-serialization). Backup aplikasi dimatikan (`allowBackup=false`) sejak v1.4.2 supaya kunci ADB tidak ikut ter-backup ke cloud. Tanpa Room di v1 untuk menjaga CI tetap hijau; migrasi ke Room dicatat sebagai backlog v1.1.
- **Network / Hardware:** Socket TCP loopback 127.0.0.1 ke adbd, NsdManager/mDNS via libadb `AdbMdns`, INTERNET + ACCESS_NETWORK_STATE + ACCESS_WIFI_STATE.

## 4. Daftar Fitur Utama (Vertical Slices)
- [ ] Fitur 1: Wizard koneksi Wireless Debugging — cek Android 11+, langkah aktifkan Wireless Debugging, input port pairing + kode 6 digit, Pair, auto-connect / manual connect, status koneksi, disconnect, reset kunci ADB.
- [ ] Fitur 2: Daftar paket — load dari PackageManager dengan skeleton shimmer, search, filter Semua / Sistem / Pengguna / Bloat / Dinonaktifkan / Sudah di-uninstall (user 0), sort nama, tampilkan label + package + versi + ukuran APK + status.
- [ ] Fitur 3: Debloat — Uninstall user 0 (`pm uninstall -k --user 0`), Disable (`pm disable-user --user 0`), Enable (`pm enable`), Restore (`cmd package install-existing`), konfirmasi sebelum aksi destruktif, hasil Success/Failure dibaca dari output shell.
- [ ] Fitur 4: Katalog bloat — daftar kurasi paket bloat umum (Meta, Samsung, Xiaomi, Oppo/Vivo, Google, operator) dengan kategori dan level risiko Aman / Hati-hati / Jangan dihapus. Bukan data dummy: ini klasifikasi kurasi, dan paket yang tidak ada di katalog tampil tanpa label bloat.
- [ ] Fitur 5: Riwayat — setiap aksi ADB tercatat (waktu, paket, aksi, hasil, output) di DataStore, bisa dilihat dan dihapus.
- [ ] Fitur 6: Keamanan — kunci ADB digenerate sekali, disimpan di file privat app saja, tidak pernah dikirim keluar; pairing code tidak disimpan; tombol putuskan koneksi; peringatan matikan Wireless Debugging setelah selesai.
- [x] Fitur 7 (v1.4.1): Panduan batasan ADB per merk — deteksi otomatis merk perangkat terhubung (Xiaomi/Redmi/POCO, OPPO/Realme/OnePlus, Meizu) yang dikenal membatasi shell ADB ("permission of adb is limited" ala Shizuku); kartu peringatan di Home + langkah perbaikan di panduan Opsi Pengembang. Batasan ini tidak bisa diakali dari kode, jadi solusinya panduan satu ketukan, bukan bypass.
- [x] Fitur 8 (v1.4.2): Perbaikan hasil audit v1.4.0 — Reset Kunci benar-benar merotasi kunci dalam sesi; allowBackup=false; rotasi file log; katalog bloat ~140 entri; scrollback Terminal; panduan refresh saat resume; 8 dependensi mati dihapus + R8 aktif; unit test pertama + job test/lint di CI; semua temuan P3 (cache ikon, validasi IPv4, pemulihan APK unduhan, host/port terakhir tersimpan, dst). Detail lengkap di docs/STATE.md.
- [x] Fitur 9 (v1.4.3): Perbaikan bug Debloat kosong — panggilan shell `pm list` kembali berurutan (paralel di v1.4.2 membuat `pm list packages -f -u` macet dan layar Debloat kosong); timeout runShell benar-benar menutup stream saat habis; panggilan -f gagal tetap memuat daftar dengan path kosong; tombol "Muat ulang daftar" saat daftar kosong. Updater di Home jadi tombol kecil pojok kanan atas (dialog berisi kartu lengkap saat diketuk); cek update berulang saat Checking diabaikan.
- [x] Fitur 10 (v1.4.4): Disk Analyzer — pindai sampah di penyimpanan: sisa data aplikasi (Android/data|obb|media yang paketnya sudah tidak terpasang), cache per aplikasi, WhatsApp + WhatsApp Business (media terkirim, pesan suara, audio, dokumen, stiker, status, database, cadangan), file besar >50 MB, file APK, thumbnail, folder kosong. Detail per item (path + ukuran), pilih yang mau dihapus, konfirmasi dialog, pengaman path isSafeToDelete, hasil dicatat ke Riwayat. Batasan: /data/data tidak bisa dipindai (izin shell). Detail lengkap di docs/STATE.md.
- [x] Fitur 11 (v1.4.5): Deep Scan — replikasi playbook agen ADB untuk kasus "HP kosong tapi penyimpanan penuh": peta ukuran tiap folder /sdcard, tong sampah tersembunyi, folder log (mis. MIUI/debug_log), cache Telegram, file .thumbdata, paket update ZIP >200 MB, diagnosis folder /data (log, dalvik-cache, OTA — yang terbaca dilaporkan, yang tidak terbaca dilaporkan sebagai perlu root), deteksi profil lain (Secure Folder / Second Space), tombol "Bersihkan cache sistem" (`pm trim-caches`). Detail lengkap di docs/STATE.md.
- [x] Fitur 12 (v1.4.6): Perbaikan akurasi flag Sistem di menu Debloat — flag dibaca dari `pm list packages -s` (FLAG_SYSTEM dari database paket), bukan ditebak dari lokasi path APK; aplikasi sistem yang di-update via Play Store (APK pindah ke /data/app) dan paket hantu (APK sudah tidak ada) kini ter-flag dengan benar. Bonus: perbaikan bug scanWhatsApp yang menjalankan `du -sk 'null/...'` saat WhatsApp Business tidak terpasang. Detail lengkap di docs/STATE.md.

## 5. Batasan & Desain Sistem
- Android 11+ wajib (Wireless Debugging tidak ada di bawah API 30). Di bawah itu app menampilkan penjelasan, bukan crash.
- Wireless Debugging mati setelah reboot — pairing ulang diperlukan, kunci RSA tetap tersimpan sehingga pairing ulang hanya butuh kode baru.
- Bebas AI slop (nol pulsing green dot, nol marquee, nol glow). Nol emoji di seluruh UI, microcopy, dan log.
- Gunakan Vector Icons resmi Material3. Tema True Dark OLED (#000000) + Material3, skala netral R=G=B.
- Shimmer skeleton loading untuk semua status tunggu, bukan spinner layar penuh.
- Semua eksekusi ADB di Dispatchers.IO dengan timeout, tidak pernah blokir UI thread.
- Aksi destruktif selalu konfirmasi. Uninstall hanya `--user 0` (data APK sistem tetap ada, bisa restore), tidak pernah `pm uninstall` tanpa user.
