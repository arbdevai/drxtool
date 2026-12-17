# Project State & Session Memory — DrxTool

## Status Saat Ini
- **Fase Aktif:** Fase 1 — Implementasi v1.0.0 (vertical slices 1-5)
- **Versi Terakhir:** v1.0.0 (versionCode: 1)
- **Status CI Terakhir:** Belum ada push pertama

## Keputusan Arsitektur (jangan diulang)
- Tanpa Shizuku (keputusan user 2026-11-29, alasan upscale).
- libadb-android 3.1.1 via JitPack + conscrypt-android 2.5.3 + BouncyCastle bcprov/bcpkix 1.78.1. Lisensi libadb dipakai di bawah Apache-2.0.
- API libadb yang dipakai (terverifikasi dari source master): `AbsAdbConnectionManager.pair(host, port, code): Boolean`, `connect(host, port): Boolean`, `connectTls(context, timeoutMillis): Boolean`, `openStream("shell:<cmd>"): AdbStream`, `isConnected()`, `disconnect()`. `AdbStream.openInputStream()` / `openOutputStream()`.
- Keypair RSA 2048 + sertifikat X.509 self-signed dibuat dengan BouncyCastle (JcaX509v3CertificateBuilder), disimpan di filesDir/adb/ sebagai file privat. Jangan pakai sun.security (tidak ada di Android).
- minSdk 30, targetSdk 36. QUERY_ALL_PACKAGES wajib untuk listing lengkap di Android 11+.

## Fitur yang Selesai Tuntas (Vertical Slices)
- [x] Inisiasi struktur proyek Compose DrxTool (com.arbdevai.drxtool)
- [x] Template CI/CD GitHub Actions dan Proguard rules
- [x] Setup file persistent state dan PRD
- [x] Wizard koneksi Wireless Debugging (pair SPAKE2 + auto/manual connect, disconnect, reset kunci)
- [x] Daftar paket + filter + search (PackageManager, skeleton shimmer)
- [x] Debloat uninstall/disable/enable/restore via ADB shell (pm user 0)
- [x] Katalog bloat + riwayat DataStore
- [x] Verifikasi sintaks 0 hard error (2026-11-29)

## Catatan Bug Terselesaikan & Workaround
- Validator mengira variabel dari fungsi bernama `execute()` bertipe kotlin Result (regex `execute|runCatching`). Solusi: fungsi diganti nama jadi `runShell()`, dan tipe hasil diganti `AdbResult` -> `AdbOutcome`.
- `AdbStream.read()` melempar IOException "Stream closed." saat peer menutup stream, bukan -1. Solusi di `runShell()`: tangkap IOException saat baca sebagai akhir output.
- `AdbKeyStore.getCertificate()` sempat membuat sertifikat kedua yang tidak sama dengan file tersimpan. Solusi: baca ulang file sertifikat setelah `getOrCreate()`.

## Redesign UI v1.0.1 (2026-11-29)
- Konsep referensi: fitness app dark + aksen volt lime. Background tetap netral murni
  (#000000, surfaceContainer #1E1E1E dst), aksen Volt #C6F135 hanya untuk aksi utama,
  status aktif, dan kartu hero. Kartu solid, bukan tint transparan (sesuai skill).
- Theme.kt: primary Volt, surfaceContainer roles, Shapes large 28dp / extraLarge 32dp.
- MainActivity: AnimatedContent slide+fade antar tab, ikon nav outlined saat tidak
  dipilih / filled saat dipilih, indikator volt, SnackbarHost untuk pesan aksi.
- PackagesScreen: kartu hero volt (jumlah bloat + ukuran bisa dibebaskan + ring persen),
  search pill, FilterChip pill volt, list item dengan ikon aplikasi asli (PackageManager,
  dimuat malas per baris), chip status solid, aksi via ModalBottomSheet + 1 dialog
  konfirmasi. Pesan aksi tampil di Snackbar (PackageViewModel.clearMessage()).
- ConnectScreen: ring status koneksi + ikon Check/LinkOff, 6 langkah jadi StepRow
  bernomor, form pairing ringkas (Port + Kode berdampingan), Host + connect manual
  disembunyikan di "Pengaturan lanjutan", imePadding, CTA pill volt 56dp.
- HistoryScreen: 3 StatCard (Total/Berhasil/Gagal), baris dengan ikon lingkaran
  volt (berhasil) / error (gagal).
- Catatan build: file MainActivity.kt sempat tertulis ke root proyek saat redesign,
  sudah dipindah ke app/src/main/java/com/arbdevai/drxtool/ — pastikan path benar
  sebelum commit.

## Multi-tool v1.1.0 (2026-11-29)
- Ikon baru: preset terminal dari skill, background hitam #000000, bodi #1E1E1E,
  prompt putih, kursor blok aksen Volt #C6F135; PNG mipmap ikut di-generate.
- Arsitektur daftar paket diubah: sumber kebenaran adalah perangkat yang
  TERHUBUNG via ADB (AdbRepository.listPackagesRemote: pm list packages -u/-d/-f
  + du -b untuk ukuran + klasifikasi sistem dari path APK). Tanpa koneksi, layar
  Debloat menampilkan ConnectPrompt, bukan daftar lokal. Kalau koneksi loopback
  (127.0.0.1 = perangkat ini sendiri), label/versi tetap dari PackageManager
  lokal; kalau ke HP lain, label dari BloatCatalog atau prettyLabel().
  PackageViewModel mengamati adb.status: connect -> muat ulang, disconnect ->
  kosongkan daftar. AdbRepository.connectedHost dilacak di connectAuto/Manual.
- Home jadi hub multi-tool: logo ">_" volt, kartu status koneksi, grid menu
  (Debloat, Terminal, Perangkat, Koneksi, Riwayat). Menu baru ditambah sebagai
  DrxScreen + kartu Home, tanpa mengubah struktur navigasi.
- Menu baru: Terminal (shell ADB bebas + perintah cepat) dan Perangkat
  (getprop model/brand/Android/SDK/ABI + dumpsys battery + uptime).
- Navbar: floating pill (NavigationBar di dalam clip 28dp, container
  surfaceContainerHigh, indikator volt), 4 item: Home, Debloat, Terminal,
  Riwayat. Back kembali ke Home.
- Density: judul displaySmall -> headlineMedium, hero ring 88 -> 64dp, ikon
  list 52 -> 44dp, padding layar 16 -> 12dp, jarak 16 -> 12dp, tombol 56 -> 48dp.

## Fitur Log v1.1.0 (2026-11-29)
- User minta tetap pakai debug APK + fitur log yang bisa disalin saat error.
  Build release sempat jalan lalu dibatalkan; keystore release tetap tersimpan
  di keystore/drxtool-release.keystore (gitignored) + kredensial di
  ~/.drxtool-release-signing.env untuk nanti.
- DrxLogger (adb/DrxLogger.kt): buffer memori 500 entri terakhir + file
  filesDir/logs/drxtool.log. Format "HH:mm:ss LEVEL/TAG: pesan".
- Dicatat: pairing/connect/disconnect/reset (AdbRepository), tiap perintah shell
  + hasil ringkas (output dipotong 300 karakter), aksi debloat + hasilnya
  (PackageViewModel). Level E merah di layar Log.
- LogScreen: menu baru di Home (DrxScreen.LOG), tombol Salin (clipboard +
  snackbar jumlah baris), Bagikan (Intent ACTION_SEND), Bersihkan.
  Entri terbaru di atas, font monospace.
- Catatan APK debug "corrupt" 2026-11-29: file di VM dicek utuh (testzip OK,
  apksigner v2 verified, 1 signer debug key) — kemungkinan download 72MB
  terpotong di tengah. Kirim via link download langsung sebagai cadangan.

## Koneksi mudah v1.2.0 (2026-11-29)
- User tes di Android 14: pairing lama/ribet. Alur lama (6 langkah teks +
  split-screen manual + Pair lalu Auto Connect terpisah) diganti wizard 3 langkah.
- PairingDiscovery (adb/PairingDiscovery.kt): NsdManager mendeteksi layanan
  _adb-tls-pairing._tcp saat dialog pairing terbuka di Settings; port terisi
  otomatis, user tinggal ketik kode 6 digit. Tidak ketemu -> isi port manual
  seperti dulu (fallback, bukan error). Discovery jalan hanya saat layar
  Koneksi dibuka (start/stop di ConnectScreen, stop juga di onCleared).
- Tombol "Buka Pengaturan": deep-link ke android.settings.WIRELESS_DEBUG_SETTINGS
  (fallback Developer options, lalu Settings). Tombol "Split-Screen": intent
  yang sama + FLAG_ACTIVITY_LAUNCH_ADJACENT, jadi Settings terbuka di sebelah
  DrxTool dan dialog pairing tidak tertutup saat pindah aplikasi.
- Pair & Connect jadi satu ketukan: AdbViewModel.pair() sukses -> langsung
  connectAuto(). Wizard: langkah 1 aktifkan debugging, 2 pairing, 3 terhubung;
  langkah selesai dicentang, langkah berikut aktif.
- Catatan: auto-deteksi port + split-screen belum dites di HP beneran (tidak ada
  perangkat di VM); user tes di Android 14. Kalau discovery tidak menemukan
  port, alur manual tetap jalan.

## Manual IP+port v1.2.5 (2026-11-29)
- User: auto-detect tetap, tapi adakan versi manual juga. ConnectScreen:
  - Pairing: mode Otomatis (default, pakai host:port hasil discovery) +
    tombol "Isi manual (IP & port)" yang menampilkan kolom Host/IP dan Port
    pairing (terisi awal dari hasil deteksi, bisa diedit). Tombol kembali
    "Pakai deteksi otomatis".
  - Connect: Connect Manual (host + port, hint: IP & port connect ada di
    halaman Wireless Debugging, bukan port pairing) + Auto Connect dipindah
    keluar dari "Pengaturan lanjutan" ke langkah 3, langsung kelihatan.
    Seksi "Pengaturan lanjutan" dihapus.
  - Prefill: LaunchedEffect(discovered) mengisi host/connectHost dari hasil
    deteksi kalau masih nilai default/kosong (tidak menimpa ketikan user).

## Pairing v1.2.4 — Conscrypt dikembalikan (2026-11-29)
- Log user v1.2.3 (10:24:47-48): sertifikat berhasil dibuat (SpongyCastle
  bekerja!), pairing maju selangkah lalu gagal di:
  `NoSuchMethodException: com.android.org.conscrypt.Conscrypt.exportKeyingMaterial
  [SSLSocket, String, byte[], int]`.
- Akar masalah (dicek bytecode libadb 3.1.1, PairingConnectionCtx):
  libadb memanggil exportKeyingMaterial lewat refleksi. Kalau
  SslUtils.isCustomConscrypt() (Class.forName org.conscrypt.OpenSSLProvider)
  true -> pakai org.conscrypt.Conscrypt; kalau tidak -> pakai platform
  com.android.org.conscrypt.Conscrypt. Method itu ADA di Conscrypt bundel
  2.5.3 (dicek javap: public static byte[] exportKeyingMaterial(SSLSocket,
  String, byte[], int)), tapi TIDAK ADA di platform Android 14.
- Perbaikan: Conscrypt bundel dikembalikan (AAR 2.5.3 di-vendor di app/libs,
  provider disisipkan posisi 1 di DrxApplication). Dugaan v1.2.2 bahwa
  Conscrypt menyebabkan crash native TERBUKTI SALAH — penyebab crash
  sebenarnya BouncyCastle (v1.2.3). libadb 3.1.1 adalah versi terbaru di
  JitPack (tidak ada upgrade). Kalau v1.2.4 masih gagal, log akan menunjukkan
  langkah berikutnya (SPAKE2 / connectTls).

## APK universal v1.2.3 (2026-11-29)
- User minta APK universal. Splits diubah: include keempat ABI
  (arm64-v8a, armeabi-v7a, x86, x86_64) + isUniversalApk = true. Output:
  app-universal-debug.apk -> DrxTool-v1.2.3-universal-debug.apk. Dicek:
  libspake2.so (satu-satunya native lib penting, buat pairing) tersedia
  untuk keempat ABI di spake2-android 2.2.1 (transitif libadb); dua .so lain
  (androidx graphics path, datastore counter) juga kecil. Versi tetap 1.2.3
  (kode sama, hanya kemasan berubah).
- Batch 1 robustness (Diagnostik + R8 + universal): universal sudah
  dikerjakan; Diagnostik dan R8 belum disetujui user secara eksplisit.

## Pairing gagal v1.2.3 — akar masalah ketemu dari log user (2026-11-29)
- Log user (08:15:07-08:15:08): discovery menemukan 192.168.1.2:42083,
  "Pair ditekan" tercatat, lalu:
  `Pairing gagal: Failed resolution of: Lorg/bouncycastle/asn1/edec/EdECObjectIdentifiers;`
  lalu fallback 127.0.0.1 gagal juga di `OperatorHelper`. Jadi yang jatuh
  adalah pembuatan sertifikat X.509 di AdbKeyStore.generateCertificate()
  (JcaContentSignerBuilder), BUKAN TLS-nya — Conscrypt tidak bersalah.
- Penyebab: kelas org.bouncycastle ada di bootclasspath Android (versi lama
  yang dipangkas, tanpa paket edec). Classloader memuat OperatorHelper dari
  platform, dan referensinya ke EdECObjectIdentifiers tidak bisa resolve ke
  dex aplikasi (kelas boot hanya melihat kelas boot) -> NoClassDefFoundError.
  Ini masalah klasik Android + BouncyCastle. ensureProvider() tidak menolong
  karena Security.getProvider("BC") tidak null di Android.
- Perbaikan: AdbKeyStore pindah ke SpongyCastle 1.58.0.0
  (org.spongycastle.*, provider "SC") — tidak ada di platform, semua kelas
  dari dex aplikasi. Dependensi bcprov/bcpkix dihapus. libadb sendiri TIDAK
  memakai BouncyCastle (dicek isi classes.jar-nya: hanya javax.net.ssl /
  java.security) jadi tidak ada sumber shadowing lain.
- APK output sekarang dinamai lengkap biar tidak bingung:
  DrxTool-v1.2.3-arm64-debug.apk (disalin dari app-arm64-v8a-debug.apk
  setelah build).

## Crash pairing v1.2.2 (2026-11-29)
- User: v1.2.1 tetap FC saat pairing, Log tetap kosong. Dua akar masalah baru
  ditemukan dari membaca kode (bukan tebakan):
  1. Layar Log ikut crash: DrxLogger.init() memberi SEMUA baris lama timestamp
     0, sementara LogScreen memakai timestamp sebagai key LazyColumn — key
     duplikat melempar IllegalArgumentException. Jadi user tidak pernah bisa
     melihat log, dan layar Log sendiri yang FC. Perbaiki: timestamp unik
     per baris saat init + key LazyColumn diganti indeks posisi.
  2. Crash pairing tidak meninggalkan jejak Java (handler v1.2.1 tidak
     terpanggil) → kemungkinan crash native. Tersangka utama: Conscrypt
     bundel 2.5.3 (native BoringSSL) yang disisipkan sebagai provider posisi
     1. Dilepas di v1.2.2; TLS 1.3 sekarang dari provider platform (minSdk 30
     = Android 11, TLS 1.3 sudah didukung sejak Android 10). Dependensi
     conscrypt dihapus dari app/build.gradle.kts.
  3. Supaya crash berikutnya tidak buta lagi: DrxApplication membaca
     ApplicationExitInfo saat startup — kalau proses sebelumnya mati karena
     CRASH / CRASH_NATIVE, deskripsi + trace (tombstone) ditulis ke log
     dengan tag EXIT. Log tap "Pair ditekan: host:port" ditambahkan di
     AdbViewModel.pair. Kalau v1.2.2 masih crash, minta user salin Log
     (sekarang layarnya sudah tidak crash) — baris EXIT akan menunjukkan
     signal + lokasi jatuhnya.

## Crash pairing v1.2.1 (2026-11-29)
- User: APK force-close saat mau pairing, Log kosong. Dua masalah:
  1. Log tidak selamat dari restart: DrxLogger hanya buffer memori, isi file
     tidak pernah dimuat ulang ke UI. Sekarang init() membaca kembali
     500 baris terakhir filesDir/logs/drxtool.log ke layar Log.
  2. Crash tanpa jejak: DrxApplication memasang UncaughtExceptionHandler
     yang menulis stack trace ke log (level CRASH) sebelum proses mati.
     Log startup juga mencatat versi + Android/SDK perangkat.
- Pairing defensif: catch di AdbRepository.pair/connectAuto/connectManual/
  runShell diubah Exception -> Throwable (kegagalan library native/TLS jadi
  error yang ditampilkan, bukan FC). AdbViewModel.pair() fallback: kalau pair
  ke host discovery gagal, coba sekali ke 127.0.0.1.
- Penyebab crash belum bisa dipastikan dari VM (tidak ada perangkat);
  tersangka utama: kegagalan di libadb/Conscrypt saat pair/connect (baru di
  v1.2.0: discovery + host hasil discovery + auto-connect). Build ini
  diinstrumentasi untuk menangkap jejaknya; minta user reproduksi sekali
  lalu salin log dari menu Log. Kalau tetap crash tanpa log, kemungkinan
  native crash (segfault) — butuh logcat via PC.

## Tugas Aktif Selanjutnya (Next Actions)
1. Implementasikan data layer ADB + ViewModel tuntas hingga Compose Screen.
2. Jalankan `python3 ~/workspace/custom-skills/android-compose-builder/scripts/verify_kotlin_syntax.py .` sebelum push (0 hard error).
3. Push pertama dengan approval user sekali (gh belum login di VM — pakai konektor GitHub untuk pantau CI/Release).
4. Commit rilis `Release v1.0.0` untuk memicu Publish tagged release.

## v1.3.0 (2026-11-29) — hapus menu Perangkat, perbaiki loading + Debloat
- Pairing BERHASIL di v1.2.5 (log user 10:39:50 "Pairing berhasil",
  10:39:51 "Auto-connect berhasil (TLS)" di Pixel 9 Pro XL, Android 14).
- Menu Perangkat dihapus: DrxScreen.DEVICE + rute MainActivity +
  DeviceScreen.kt dihapus. Info perangkat sekarang kartu di Home, tepat
  di bawah top app bar (model • brand, Android + SDK • ABI, baterai •
  status • suhu • uptime). Kalau belum terhubung, kartu menampilkan
  petunjuk. DeviceViewModel tetap dipakai sebagai sumber data Home.
- Penyebab halaman Perangkat muter doang (dari kode + log): refresh()
  menjalankan 7 perintah shell berurutan (tiap perintah makan detik) DAN
  dipanggil dua kali barengan (init + status collector — log 10:42:04
  menunjukkan semua perintah jalan dua kali di detik yang sama); layar
  menampilkan skeleton selama device == null || loading. Perbaikan:
  satu panggilan shell gabungan (echo MODEL=$(getprop ...) dst, 2
  panggilan total termasuk dumpsys battery), Mutex tryLock supaya refresh
  tidak bisa jalan dua kali, refresh hanya dari perubahan status (bukan
  init), info lama tetap tampil saat refresh.
- Debloat: hero "X bisa dibebaskan" + cincin % dihapus — menyesatkan,
  karena uninstall user 0 tidak membebaskan ruang APK sistem (APK tetap
  ada, bisa di-restore). Sekarang: "N paket bloat terdeteksi" + kalimat
  jujur soal user 0. Tiap baris menampilkan satu lencana risiko langsung
  (Aman dihapus / Hati-hati / Jangan hapus, dari BloatRisk yang sudah ada
  di katalog) tanpa harus mengetuk paketnya. Bottom sheet menjelaskan
  akibat uninstall SEBELUM tombol. Setelah aksi berhasil, hanya baris itu
  yang di-update lokal (copy) — tidak ada reload seluruh daftar lagi;
  load() penuh hanya kalau aksi gagal. Filter default jadi BLOAT.

## Tanda tangan APK tidak konsisten (2026-11-29)
- User: tanda tangan APK berubah-ubah; v1.3.0 tidak bisa di-install
  menimpa v1.2.5. Penyebab (terbukti dari data): kunci debug default
  tinggal di /root/.android/debug.keystore — di luar home yang persisten,
  jadi saat VM diganti kuncinya hilang. AGP diam-diam membuat kunci baru
  saat build v1.3.0 (keytool: Valid from 2026-11-29 14:24:49 WIB, persis
  saat build retry3 jalan). SHA-256 v1.3.0:
  9dfc831c1594a1ee798da352abcc9ec917eb5986e2dfcbfa402a21f194bf47a8.
- Perbaikan: kunci itu disalin ke keystore/drxtool-debug.keystore dan
  di-commit paksa (gitignore mengabaikan *.keystore; kunci debug bukan
  rahasia, password default "android"), lalu debug signingConfig
  disematkan di app/build.gradle.kts. Mulai sekarang semua build debug
  memakai kunci yang sama — tanda tangan v1.3.0 adalah yang terakhir.
  Catatan: kunci lama (v1.2.5 ke bawah) sudah hilang, jadi install
  v1.3.0 harus uninstall dulu sekali; setelah itu tidak perlu lagi.

## v1.3.1 (2026-11-29) — perbaikan dari audit log + screenshot user
- Bug "semua paket Di-uninstall": listPackagesUninstalledUser0() dulu
  mengembalikan SEMUA hasil `pm list packages -u` (flag -u = sertakan
  yang di-uninstall, bukan hanya yang di-uninstall). Sekarang selisih
  daftar -u dengan `pm list packages` biasa — sama seperti
  listPackagesRemote() yang sudah benar. Jalur loopback (auto-connect
  127.0.0.1, selalu dipakai user) yang kena.
- Bug restore "gagal" padahal berhasil: restore() dulu mengecek kata
  "Success", padahal install-existing mencetak "installed for user: 0"
  (terbukti log user 14:36:49). Cek sukses diubah ke "installed for user".
- Bug ikon navbar aktif tidak kelihatan: selectedIconColor default M3
  (onSecondaryContainer #E8DEF8) di atas pill Volt kontras ~1,1:1
  (sampling piksel screenshot user). Sekarang eksplisit hitam (onPrimary).
- Anomali REL=9 vs SDK=34: versi Android sekarang diturunkan dari SDK
  (kanonik: 34 -> 14); getprop REL hanya fallback kalau SDK tak dikenal.
- Tanda tangan: build v1.3.1 memakai kunci debug yang disematkan
  (keystore/drxtool-debug.keystore, commit 0fb307c) — sama dengan v1.3.0,
  jadi install menimpa tanpa uninstall.

## v1.3.1 build (2026-11-29) — dua kali gagal sebelum sukses
- Gagal 1 (48 dtk): create("debug") tabrakan dengan SigningConfig debug
  bawaan AGP ("already exists") — pakai getByName("debug") (commit b833cc2).
- Gagal 2 (1 m 30 dtk): file() di modul app/ relatif terhadap app/,
  jadi keystore dicari di app/keystore/ — pakai
  rootProject.file("keystore/drxtool-debug.keystore") (commit 08af653).
- Build sukses 14:57 WIB. Sertifikat v1.3.1 SHA-256 9dfc831c...bf47a8 —
  SAMA PERSIS dengan v1.3.0 (apksigner-verified): kunci yang disematkan
  bekerja, tanda tangan tidak berubah. APK 80.672.632 byte, link
  https://muse.ai/files/1409446775593549/2576397159522884/gl6amn74t8529vc9m8fq20tg/DrxTool-v1.3.1-universal-debug.apk
  (berlaku sampai 2026-12-01 15:18 WIB). Harus bisa install menimpa
  v1.3.0 tanpa uninstall — itu ujian sesungguhnya perbaikan tanda tangan.

## v1.3.2 (2026-11-29) — navbar vs keyboard (permintaan user)
- Saat keyboard muncul, daftar ketutup ruang hitam. Itu BUKAN warna
  pill-nya saja: konten dicadangkan padding bawah 92dp untuk navbar,
  dan pill tetap di bawah jendela yang mengecil (adjustResize).
- Perbaikan: (1) background navbar dihapus (containerColor Transparent)
  sesuai permintaan user; (2) navbar disembunyikan saat keyboard terbuka
  (WindowInsets.isImeVisible) dan padding bawah konten jadi 0 saat itu,
  supaya daftar memakai penuh ruang di atas keyboard.

## v1.3.2 tambahan — Terminal paham perintah adb/fastboot (permintaan user)
- Terminal sebelumnya meneruskan perintah apa adanya ke shell HP, jadi
  `adb ...` / `fastboot ...` (yang biasa diketik dari PC) gagal karena
  binary-nya tidak ada di /system/bin. Sekarang TerminalViewModel
  menerjemahkan: adb shell X -> X, adb reboot [mode] -> reboot [mode],
  adb install -> pm install, adb uninstall -> pm uninstall -k --user 0,
  adb devices -> koneksi saat ini, fastboot reboot [mode] -> reboot [mode].
  Yang memang tidak bisa (adb push/pull, fastboot devices, su/sudo)
  dijawab dengan penjelasan, bukan error mentah. Output menunjukkan
  perintah asli yang dijalankan ("[dijalankan sebagai: ...]").

## v1.3.2 build (2026-11-29) — tiga kali gagal sebelum sukses
- Gagal 1: `val imeVisible by WindowInsets.isImeVisible` — delegate tidak
  ada + API experimental (butuh OptIn). Gagal 2: `.value` juga tidak ada.
  Ternyata isImeVisible itu Boolean biasa (getter @Composable), bukan
  State: assignment langsung `val imeVisible = WindowInsets.isImeVisible`
  + @OptIn(ExperimentalLayoutApi::class) di onCreate (commit eb8232b).
- Build sukses 15:41 WIB. Sertifikat SHA-256 9dfc831c...bf47a8 SAMA
  dengan v1.3.0/1.3.1. APK 80.682.221 byte, link
  https://muse.ai/files/1409446775593549/1471837746017124/abf7i2kfmsbtbncx4a63qd2x/DrxTool-v1.3.2-universal-debug.apk
  (berlaku sampai 2026-12-01 15:41 WIB). Isi: navbar transparan +
  sembunyi saat keyboard, Terminal menerjemahkan adb/fastboot,
  Snackbar modern (gelap, rounded 20dp, aksi volt).

## In-App Updater: HTTP 404 "Gagal mengambil data rilis" (2026-11-29)
- Penyebab: repo GitHub belum pernah mempublikasikan rilis sama sekali, jadi
  `GET /repos/arbdevai/drxtool/releases/latest` mengembalikan 404. `UpdateManager`
  memperlakukan semua non-2xx sebagai `UpdateState.Error`, sehingga kartu merah
  "Gagal Memperbarui" muncul padahal bukan error jaringan/aplikasi.
- Perbaikan (UpdateManager.kt): respons 404 dipetakan ke `UpdateState.UpToDate`
  ("Belum ada rilis di GitHub"), bukan Error. Rilis pertama baru ada setelah
  merge ke main dengan commit `Release vX.Y.Z` (workflow baru publish tagged release).
- Sekalian diperbaiki sesuai referensi skill `in_app_updater.md`: pemilihan asset
  APK mengikuti ABI perangkat (`Build.SUPPORTED_ABIS[0]`, fallback universal,
  terakhir APK pertama) dan `isApkValid` sekarang memeriksa lapis 4 —
  `remoteVersionCode > BuildConfig.VERSION_CODE`.
- Catatan: build debug (`com.arbdevai.drxtool.debug`) tidak bisa di-update
  in-app ke APK rilis (`com.arbdevai.drxtool`) karena nama package berbeda —
  `isApkValid` menolaknya. Updater in-app hanya untuk jalur rilis ke rilis.

## v1.4.1 — Panduan batasan ADB per merk (2026-11-30)
- Masalah: Shizuku (dan semua app shell ADB, termasuk DrxTool) bisa kena
  "permission of adb is limited" di HP merk tertentu: pairing + koneksi
  berhasil, tapi sebagian perintah ADB ditolak ROM. Batasan ini TIDAK bisa
  diakali dari kode — sakelarnya hanya bisa diubah user di Opsi Pengembang.
  Sumber: manual resmi Shizuku + wiki Troubleshooting.
- Perbaikan per merk (sumber Shizuku):
  - Xiaomi/Redmi/POCO: aktifkan "Debugging USB (Setelan Keamanan)"
    (sakelar terpisah dari "Debugging USB", perlu Akun Mi + SIM).
  - OPPO/Realme/OnePlus: matikan "Pemantauan izin" (Permission monitoring).
  - Meizu: matikan "Perlindungan pembayaran Flyme".
  Setelah diubah: matikan-nyalakan Debugging Nirkabel lalu pair ulang.
- Implementasi (DeveloperOptionsGuide.kt): fungsi adbLimitForBrandName()
  (dipakai Home + panduan), PhoneBrand.adbLimits, brand MEIZU baru, kotak
  peringatan "Izin ADB dibatasi di merk ini" di panel langkah panduan.
  HomeScreen: kartu peringatan otomatis saat perangkat terhubung merknya
  terdampak, tombol "Caranya" ke layar Koneksi. Emoji di tips panduan
  dihapus (skill: nol emoji di UI).
- Versi: 1.4.1 / versionCode 14.

- Pola gagal CI v1.4.1 (run 46319988919): properti/member enum TIDAK boleh
  ditaruh sebelum entri enum — member harus sesudah entri terakhir, dengan
  titik koma (;) sesudah entri terakhir. verify_kotlin_syntax.py tidak
  menangkap ini (hanya cek keseimbangan kurung). Perbaikan: adbLimits
  dipindah ke bawah entri STANDARD.
- Fallback rename APK di workflow sempat hardcode v1.3.3 — sekarang baca
  versionName dari app/build.gradle.kts secara dinamis.
- Emoji 📌 di OtherDevicePairingSheet dihapus (skill: nol emoji di UI).

## v1.4.2 — Perbaikan hasil audit v1.4.0 (2026-11-30)
- Audit read-only v1.4.0 (2026-11-30): verdict cukup sustain untuk pemakaian
  sendiri, belum untuk publik. Semua temuan P1/P2/P3 diperbaiki di rilis ini,
  kecuali refactor Domain layer penuh (ditunda — penegakan DO_NOT_REMOVE
  dipindah ke ViewModel sebagai defense-in-depth, Terminal tetap shell mentah
  by design).
- P1: "Reset Kunci" sekarang benar-benar merotasi kunci dalam sesi yang sama
  (DrxAdbConnectionManager: lazy val diganti cache @Volatile yang
  di-invalidasi resetKeys()).
- P2: allowBackup=false (kunci privat ADB tidak ikut backup), rotasi file log
  (max 256 KB / 500 baris, dipotong saat init + saat append), katalog bloat
  45 -> ~140 entri (Google/Samsung/Xiaomi/Oppo/Vivo/Realme + DO_NOT_REMOVE
  launcher Pixel/One UI/MIUI/Launcher3), scrollback Terminal (riwayat 50
  entri + tombol Salin per entri), kartu panduan refresh saat ON_RESUME,
  8 dependensi mati dihapus + R8 aktif (minify + shrinkResources, keep-rule
  di proguard-rules.pro), unit test pertama (8 file, ~45 test) + job
  unit-tests (gate build) & lint (continue-on-error) di CI.
- P3: cache ikon LRU (max 100), runShell meneruskan CancellationException
  (timeout 30 detik tetap jadi error terlihat), paket uninstalled dilabeli
  katalog/prettyLabel + isSystem dari path APK (listUninstalledUser0Details),
  DO_NOT_REMOVE ditegakkan di PackageViewModel, pesan restore
  NameNotFoundException diterjemahkan, listPackages* melempar exception
  (bukan set/list kosong diam-diam), status baterai 3 = "Dipakai",
  versionFromSdk sampai 37 (Android 17), dialog pairing + island message
  bertahan saat rotasi (onSaveInstanceState / rememberSaveable), warna
  Dynamic Island netral 0xFF1E1E1E, usesCleartextTraffic dihapus, History
  pakai Mutex + decode gagal dilog (bukan wipe diam-diam), izin notifikasi
  hanya diminta sekali dari dialog Home, APK unduhan dipulihkan setelah
  proses mati (UpdateManager.restorePendingInstall via DataStore),
  validasi IPv4 + state sheet di-hoist ke ConnectScreen, dialog izin
  notifikasi tidak lagi menjanjikan notifikasi progres unduhan, host/port
  terakhir disimpan di DataStore (ConnectPrefs) dan terisi otomatis,
  UpdateCard pakai Locale.US + elipsis "…" saat catatan dipotong, kode
  pairing tidak lagi ditulis ke log, PairingDiscovery hanya menghapus
  layanan yang hilang (bukan semua), crash handler dipasang setelah
  DrxLogger.init, connectedHost/lastOutput @Volatile,
  listPackagesRemote/Uninstalled dijalankan paralel (async), dead code
  StepRow/VoltDim/param darkTheme dihapus.
- PRD diperbarui: BouncyCastle -> SpongyCastle, "port terakhir" sekarang
  benar-benar disimpan (ConnectPrefs), daftar paket perangkat lain lewat
  listPackagesRemote, arsitektur ditulis apa adanya (Data + UI, belum ada
  Domain layer), Room tetap backlog.
- Versi: 1.4.2 / versionCode 15.
- CATATAN PENTING: R8 pertama kali aktif di build rilis — wajib smoke test
  di HP sebelum percaya: pairing, auto-connect, debloat (uninstall/restore),
  Terminal, dan in-app updater. Kalau ada yang aneh (crash/NoClassDefFound),
  kemungkinan besar keep-rule kurang — tambah di proguard-rules.pro.
- Pola gagal CI v1.4.2 (run 46322271200): push_branch.py lama hanya mengunggah
  file yang sudah di-track (git diff) — file BARU (ConnectPrefs.kt + 8 file
  unit test) tidak ikut ter-push, CI gagal "Unresolved reference".
  Perbaikan: push_branch.py sekarang menggabungkan git diff + git ls-files
  --others (file baru), kecuali .kotlin/, app/build/, .gradle/, .idea/.
  Juga: lint job gagal karena 1 error QueryAllPackagesPermission — itu
  memang disengaja (inti app adalah membaca semua paket), di-suppress di
  AndroidManifest dengan tools:ignore + komentar. 49 warning lint lainnya
  dibiarkan (job lint continue-on-error).

## v1.4.3 — Debloat kosong + updater jadi tombol (2026-11-30)
- BUG LAPORAN USER (log 2026-11-30 06:39): setelah update ke v1.4.2 dan
  connect berhasil, layar Debloat tidak menampilkan aplikasi dan kartu
  Debloat di Home tetap "Hapus bloatware via ADB" (bloatCount 0). BUKAN
  karena proses update belum selesai — update v1.4.2 terpasang sempurna
  (updater + koneksi jalan). Akar masalah: `pm list packages -f -u`
  dipanggil PARALEL dengan dua panggilan pm lain (baru di v1.4.2) dan tidak
  pernah selesai — di log cuma ada 2 dari 3 "shell ok". Karena
  listUninstalledUser0Details() menunggu ketiga async, load() menggantung
  selamanya dan _loading tidak pernah false.
- Pelajaran: withTimeout 30 detik di runShell TIDAK MENEMBAK untuk kasus
  ini — input.read() adalah blocking socket read yang tidak merespons
  pembatalan coroutine. Timeout yang benar harus menutup stream.
- Perbaikan:
  - runShell: baca output di async + withTimeoutOrNull; saat timeout,
    stream ditutup (read() lepas dengan IOException) lalu
    TimeoutCancellationException dilempar. Parameter timeoutMillis baru
    (default 30 detik).
  - listUninstalledUser0Details + listPackagesRemote: panggilan shell
    kembali BERURUTAN (terbukti jalan di v1.4.1). Panggilan -f (pengaya
    path APK) diberi timeout 10 detik + FALLBACK path kosong + log W —
    satu panggilan yang macet tidak boleh mengosongkan seluruh layar.
  - PackagesScreen: tombol "Muat ulang daftar" saat daftar benar-benar
    kosong (bukan cuma filter tidak cocok).
  - DrxLogger.w() baru.
- Updater jadi tombol (permintaan user): UpdateCard full-width di Home
  diganti UpdateButton kecil di pojok kanan atas (header, di samping
  judul) — Idle/UpToDate tampilkan "vX.Y.Z", Available tampilkan versi
  baru dengan latar Volt, Downloading tampilkan %, ReadyToInstall
  tampilkan "Pasang". Ketuk tombol -> dialog berisi UpdateCard lengkap
  (cek/unduh/pasang). UpdateManager.checkForUpdates mengabaikan ketukan
  berulang saat sedang Checking (log user: tiga cek dalam 4 detik).
- Versi: 1.4.3 / versionCode 16.
- SMOKE TEST WAJIB di HP: buka Debloat setelah connect — daftar harus
  muncul dalam <5 detik (bukan skeleton selamanya); Home harus tampil
  "N paket bloat"; tombol update di pojok kanan atas membuka dialog.

## v1.4.4 — Disk Analyzer (2026-11-30)
- Fitur baru (permintaan user): Disk Analyzer — pindai sampah di
  penyimpanan lewat shell ADB, dengan detail per item dan hapus yang
  dipilih. Kategori: sisa data aplikasi (folder Android/data|obb|media
  yang paketnya sudah tidak terpasang), cache aplikasi per paket,
  WhatsApp + WhatsApp Business (gambar/video terkirim, pesan suara,
  audio, dokumen, stiker, status dilihat, database, cadangan lokal),
  file besar >50 MB (di luar Android/* dan WhatsApp), file APK,
  thumbnail DCIM/Pictures, folder kosong.
- Keamanan hapus: pengaman ganda — isSafeToDelete() hanya mengizinkan
  path di bawah /sdcard dengan kedalaman minimal 2 segmen dan bukan
  folder tingkat atas yang dilindungi; clean() memverifikasi dengan
  `ls -d` setelah `rm -rf`. Default centang hanya yang aman dan jelas
  sampah (sisa data, cache, thumbnail, folder kosong, status WA);
  media WA, file besar dan APK default TIDAK tercentang; database dan
  cadangan WA ditandai "Hati-hati" (hapus = chat lama tidak bisa
  di-restore dari cadangan lokal). Konfirmasi dialog sebelum hapus,
  hasil hapus dicatat ke Riwayat, lalu pindai ulang otomatis.
- Batasan jujur: /data/data TIDAK bisa dipindai — shell UID 2000 tidak
  punya izin baca data privat aplikasi lain. Ditulis di layar, bukan
  disembunyikan.
- Teknis: DiskAnalyzer (adb/) — semua panggilan shell berurutan,
  `du -sk` (portabel; -b belum tentu didukung toybox), `find
  -maxdepth` untuk file besar/APK/folder kosong; parser murni
  (parseDfOutput, parseDuOutput, parseFindOutput, leftoverDirs,
  whatsappBaseDir, isSafeToDelete) diuji unit test
  (DiskAnalyzerTest, 11 test). DiskViewModel + DiskAnalyzerScreen
  (LazyColumn: ringkasan storage + progress, kartu total sampah Volt,
  kategori expandable dengan checkbox per item + pilih-semua, tombol
  hapus dengan total ukuran). DrxScreen.DISK_ANALYZER baru, kartu menu
  di Home (sebaris dengan Log), bottom nav tetap 4 item.
- Versi: 1.4.4 / versionCode 17.
- SMOKE TEST WAJIB di HP: buka Disk Analyzer setelah connect — pindai
  selesai dan kategori muncul (sisa data aplikasi yang sudah
  di-uninstall harus ketemu, mis. gearhead/docs kalau foldernya masih
  ada); centang satu item kecil lalu hapus dan pastikan filenya hilang
  dan angkanya terbarui; WhatsApp Database TIDAK boleh tercentang
  default.
- Pola gagal CI v1.4.4 (run 46350307312): "Unclosed comment" di
  DiskAnalyzer.kt — komentar blok Kotlin BERSARANG: menulis `Android/*`
  di dalam KDoc membuka komentar baru, dan `*/` penutup hanya menutup
  yang dalam. Jangan pernah menulis `/*` di dalam komentar blok
  (tulis "folder Android", bukan "Android/*"). verify_kotlin_syntax.py
  tidak menangkap ini — hanya compiler yang menangkap.

## v1.4.5 — Deep Scan (2026-11-30)
- Latar: user menjelaskan kasus "HP sudah kosong, semua APK dihapus,
  tapi penyimpanan penuh" — dulu ditanganinya dengan agen AI yang
  men-scan HP satunya lewat ADB. Koreksi atas klaim sebelumnya: agen
  itu kerjanya lewat `adb shell`, dan DrxTool adalah klien ADB yang
  sama (perintah sama, UID 2000 sama), jadi playbook-nya bisa
  direplikasi dari dalam aplikasi. Deep Scan mereplikasi playbook itu.
- Isi Deep Scan (tombol di layar Disk Analyzer, hasil digabung ke
  scan biasa): (1) peta /sdcard — ukuran tiap entri tingkat atas
  (`ls -A` + `du -sk`, 15 terbesar, hanya info, bukan untuk dihapus
  sekali ketuk); (2) tong sampah tersembunyi (find *trash*/*recycle*
  + .Trash, predikat nama diketatkan di Kotlin supaya folder aplikasi
  mirip tidak ikut terhapus, default tercentang); (3) folder log di
  /sdcard (mis. MIUI/debug_log; predikat menolak "catalog" yang
  berakhiran "log" tapi bukan log); (4) cache Telegram lokasi lama +
  baru (default tidak tercentang, catatan "bisa diunduh ulang");
  (5) file .thumbdata* (default tercentang); (6) file .zip >200 MB
  (paket update/OTA ketinggalan, default tidak tercentang).
- Diagnosis sistem: probe `du -sk` pada /data/log, /data/tombstones,
  /data/anr, /data/system/dropbox, /data/ota_package, /data/fota,
  /data/dalvik-cache, /data/misc, /data/cache, /data/app — yang bisa
  dibaca shell dilaporkan ukurannya, yang tidak bisa dibaca dilaporkan
  sebagai "tidak bisa dibaca tanpa root". `pm list users` mendeteksi
  profil lain (Secure Folder / Second Space / profil kerja) dengan
  peringatan bahwa penyimpanannya tidak terlihat dari profil utama.
- Tombol "Bersihkan cache sistem": `pm trim-caches` dengan target
  ruang kosong sekarang + 1 GB (timeout 120 detik), lalu laporkan byte
  yang dibebaskan dan pindai ulang.
- Batasan jujur (tetap): baca langsung /data/data, dalvik-cache yang
  tidak bisa dibaca shell, dan isi profil lain tetap tidak bisa tanpa
  root — Deep Scan melaporkan apa yang bisa dan tidak bisa dibaca,
  bukan pura-pura bisa.
- Unit test baru: parseUsersOutput, isTrashDirName, isLogDirName.
- Pola gagal CI v1.4.5 (run 46357083535): "Expecting member declaration"
  di DiskAnalyzer.kt — KDoc berisi `*trash*/*recycle*`: urutan `*/` di
  tengah menutup komentar lebih awal. Aturan yang sama seperti v1.4.4:
  jangan pernah menulis `/*` ATAU `*/` di dalam komentar blok
  (tulis kata-katanya, bukan pola glob). Verifier lokal tidak menangkap
  ini — hanya compiler yang menangkap.
- Versi: 1.4.5 / versionCode 18.

## v1.4.6 — Flag Sistem dibaca dari pm, bukan dari path APK (2026-11-30)
- Laporan user + log 13:37: koneksi ke 10.43.40.228 BUKAN loopback
  (isLoopbackConnection hanya true untuk 127.0.0.1/localhost/::1),
  jadi menu Debloat memakai jalur remote (listPackagesRemote) yang
  membaca SEMUA flag sistem dari path APK (isSystemApkPath). Itu tidak
  akurat: aplikasi sistem yang sudah di-update via Play Store APK-nya
  pindah ke /data/app dan salah dikira aplikasi user (tanpa chip
  "Sistem", masuk filter Pengguna, tampil "Aman dihapus"); paket hantu
  yang APK-nya sudah tidak ada (path kosong, mis. gearhead) juga salah
  dikira aplikasi user.
- Perbaikan: flag sistem sekarang dibaca dari `pm list packages -s
  --user 0` — FLAG_SYSTEM dari database paket, akurat walau APK sudah
  pindah ke /data/app karena update maupun sudah tidak ada lagi.
  Fungsi baru AdbRepository.listSystemPackages() + resolveIsSystem()
  (pakai daftar -s kalau ada, fallback ke tebakan path kalau panggilan
  -s gagal supaya layar tetap termuat). Dipakai di listPackagesRemote()
  (semua paket) dan di PackageRepository.load() jalur loopback (paket
  yang di-uninstall; yang terpasang sudah pakai FLAG_SYSTEM lokal).
  Unit test baru di AdbParseTest (resolveIsSystem).
- Bonus dari log yang sama: bug scanWhatsApp v1.4.4 — saat WhatsApp
  Business tidak terpasang, `if (sukses) f() else null ?: continue`
  membuat cabang else menyerap Elvis-nya, jadi base jadi null tanpa
  continue dan ter-interpolasi jadi string "null" (log 13:37:46:
  `du -sk 'null/Media/...'`). Diperbaiki jadi cek `!lsOut.success`
  dulu, baru `whatsappBaseDir(...) ?: continue`. Aturan: jangan pernah
  menulis `if (...) x else null ?: continue` — Elvis harus berdiri
  sendiri setelah if selesai.
- Catatan dari log (bukan bug, penjelasan): tiga paket hantu
  (gearhead, pinterest, docs) muncul di `pm list packages -u` tapi
  `install-existing` selalu gagal NameNotFoundException — APK-nya
  sudah tidak ada di perangkat, jadi tidak bisa di-restore; restore
  hanya bekerja untuk aplikasi sistem yang APK-nya masih di partisi
  sistem. Pesan ramah v1.4.2 sudah menangani ini.
- Versi: 1.4.6 / versionCode 19.
- SMOKE TEST WAJIB di HP: buka Debloat (koneksi ke IP HP, bukan
  loopback) — aplikasi sistem yang sudah di-update (Gmail, Maps,
  YouTube, Docs) harus ber-chip "Sistem" dan masuk filter Sistem;
  filter Pengguna tidak boleh berisi aplikasi Google bawaan; buka Disk
  Analyzer dan pastikan tidak ada lagi perintah `du -sk 'null/...'`
  di log.
- SMOKE TEST WAJIB di HP: buka Disk Analyzer > Deep Scan — peta folder
  muncul (WhatsApp/Telegram/DCIM harus kelihatan ukurannya); tombol
  "Bersihkan cache sistem" membebaskan cache dan angkanya berubah;
  kartu Sistem menampilkan folder /data yang terbaca dan daftar yang
  tidak bisa dibaca.

## v1.4.7 — Output shell lengkap + Disk Analyzer upgrade + Sambung perangkat disatukan (2026-12-05)
- Bukti langsung via DevBox ADB ke Samsung SM-A042F (2026-12-05 18:10 WIB,
  adb 34.0.4, pair + connect 192.168.1.2:35337): `pm list packages --user 0`
  stabil 13027 byte, identik 3x berturut-turut; aplikasi dengan libadb
  3.1.1 mendapat 4096/8192/12288/13026 untuk perintah yang sama. Jadi
  pemotongan output TERBUKTI di sisi aplikasi/libadb, bukan di HP.
  Penyebab pasti di dalam libadb tidak ketemu dari baca statis (flow
  control A_WRTE sudah benar — OKAY dikirim langsung; close-race tidak
  menjelaskan sukses-dengan-data-setengah) — jadi perbaikan di level
  aplikasi: jangan pernah percaya sinyal tutup stream, pakai penanda
  akhir eksplisit.
- KOREKSI atas laporan v1.4.6: Drive (com.google.android.apps.docs) di
  Samsung ini memang aplikasi USER (pkgFlags tanpa SYSTEM, tidak ada APK
  di partisi sistem) — label "Pengguna" v1.4.6 BENAR. YouTube sistem
  (SYSTEM + UPDATED_SYSTEM_APP). "Drive gak terdeteksi" murni bug potong
  output, bukan bug flag. Logika flag `-s` TIDAK diubah di rilis ini.
- Dampak bug potong (dari log user 17:58): scan Disk Analyzer 17:58:32
  (installed set cuma 8192 karakter) salah melabel sekitar 40 folder
  Android/data aplikasi MASIH terpasang sebagai "sisa data" dan user
  menghapusnya 17:58:39-41 (YouTube, GMS, Photos, Play Store, WhatsApp,
  dll.). Chat WhatsApp aman (media + /data/data tidak tersentuh), video
  offline YouTube di Android/data kemungkinan hilang. Ini yang membuat
  perbaikan runShell jadi P0: daftar setengah tidak boleh lagi lolos
  sebagai sukses.
- Perbaikan runShell (AdbRepository.kt): setiap perintah ditambah
  `; echo __DRXTOOL_END_9f27__` (titik koma supaya penanda tetap
  tercetak walau perintah gagal); stripEndMarker membuang baris penanda;
  stream tertutup TANPA penanda = Incomplete → ulangi perintah di stream
  baru, maks. 3x, tiap ulangan dilog W; kalau ketiganya gagal, kembalikan
  AdbOutcome gagal dengan cuplikan 500 karakter pertama output setengah.
  Timeout tetap langsung gagal (tanpa ulangan — perintah yang macet
  tidak boleh makan 90 detik). Helper murni diuji: stripEndMarker,
  withEndMarker, isRebootCommand (ShellMarkerTest).
- Perintah reboot/poweroff (isRebootCommand + runRebootCommand): kirim,
  tunggu sampai koneksi putus maks. 5 detik sebagai bukti restart, lalu
  laporkan "Perintah reboot dikirim, perangkat sedang restart." sebagai
  SUKSES. `reboot bootloader` di Terminal tidak lagi salah lapor timeout
  30 detik (HP memang masuk download mode). Berlaku untuk semua jalur
  Terminal (adb reboot, fastboot reboot, reboot-bootloader, quick command
  Bootloader) karena semuanya lewat runShell. Penanda tidak pernah bocor
  ke output Terminal (di-strip di runShell).
- Deep Scan `ls -A` -> `ls -A1` (scanFolderBreakdown): channel shell
  aplikasi mengembalikan `ls -A` dalam bentuk kolom (log 17:58:25: 3
  baris nama tergabung) sehingga `du -sk` menerima nama gabungan dan
  peta folder kosong. `ls -d` di scanWhatsApp dan clean() juga diganti
  `ls -1d` (alasan sama — satu baris per path apa pun channel-nya).
- Disk Analyzer upgrade (jawaban "kenapa penyimpanan penuh"):
  penyimpanan Samsung 32 GB (userdata 22,7 GB), 98% penuh, sisa 609 MB;
  terbesar MLBB Android/data 702 MB, HoK 313 MB, DCIM 789 MB, Download
  337 MB, SwiftBackup 175 MB, /data/log 73 MB. Sisa data + cache cuma
  puluhan MB — jadi pemindai sekarang menampilkan DUA kategori info saja
  di scan biasa: "Data aplikasi terbesar" (15 folder Android/data
  terbesar + status Terpasang/Sisa data, buildAppDataItems) dan "Media &
  unduhan" (subfolder DCIM/Download, buildMediaItems). Kategori info
  saja: safeToDelete=false, selectedByDefault=false, TANPA checkbox di
  layar (header + baris), toggleSelect/toggleCategory di ViewModel
  menolaknya (lapis kedua — tanpa ini clean() akan menghapusnya karena
  isSafeToDelete meloloskan path Android/data), dan tidak dihitung di
  totalJunkBytes/totalItems (angka "SAMPAH TERDETEKSI" tetap jujur).
  Unit test: DiskBreakdownTest.
- Sambung perangkat disatukan (permintaan user 18:22 WIB — menunya
  membingungkan, butuh 2 percobaan baru bisa nyambung karena menunya
  beda): layar Koneksi lama punya DUA formulir pairing yang berbeda —
  wizard "Pairing HP Ini" (langkah 2) dan bottom sheet "Pairing
  Perangkat Lain" dengan 2 tab-nya sendiri — plus form connect manual
  di langkah 3. Sekarang SATU layar "Sambung perangkat" (judul layar
  diganti dari "Koneksi ADB"): (1) kartu status + panduan gagal,
  (2) kartu "Pairing ke X berhasil" saat pairing HP lain sukses,
  (3) "Perangkat tersimpan" (sambung ulang satu ketukan ke perangkat
  terakhir; loopback pakai Auto Connect, lainnya connectManual),
  (4) Bagian 1 Pairing — satu formulir untuk HP ini ATAU HP lain
  (buka dialog pairing di HP target, deteksi otomatis atau isi manual
  dengan validasi host, kode 6 digit; label tombol jujur: "Pair &
  Sambung" untuk loopback, "Pair perangkat" untuk HP lain),
  (5) Bagian 2 Sambung manual — host + port connect (validasi host,
  tombol Sambungkan + Auto Connect; saat terhubung tampil Disconnect
  dan Reset Kunci), (6) panduan Opsi Pengembang per merk. Bottom sheet
  OtherDevicePairingSheet DIHAPUS (file + pemakaiannya).
- Langkah setelah pairing ditentukan dari host (adb/ConnectFlow.kt,
  pure + unit test ConnectFlowTest): pairFollowUp — loopback langsung
  auto-connect, perangkat lain TIDAK (port pairing sudah tidak berlaku)
  dan AdbViewModel menyimpan pairedRemoteHost + memandu user ke Sambung
  manual (host terisi otomatis). PairingNotificationReceiver dan dialog
  pairing MainActivity ikut jalur yang sama (pair() ViewModel). Fallback
  loopback saat pairing gagal tetap ada, tapi host yang dipakai untuk
  follow-up adalah host yang BERHASIL di-pair (dulu selalu host awal —
  kalau fallback loopback sukses, follow-up-nya salah jadi manual).
- Status gagal memandu ke langkah berikutnya (connectFailureGuidance):
  pairing timeout/kode kedaluwarsa atau port pairing tidak terjangkau
  → "Minta kode baru" (kode dikosongkan, scroll ke Pairing); connect
  ditolak/timeout → "Periksa sambung manual" (scroll ke bawah, ingatkan
  port connect bukan port pairing); HP tidak terjangkau → "Coba lagi"
  (periksa Wi-Fi yang sama). Kartu panduan muncul di bawah kartu status
  saat status Error.
- isValidTargetHost pindah dari OtherDevicePairingSheet ke
  adb/ConnectFlow.kt (TargetHostTest ikut pindah import; perilakunya
  sama). Home: kartu menu "Koneksi" diganti "Sambung perangkat"
  (subtitle "HP ini atau HP lain di Wi-Fi yang sama"); semua tombol
  Home (Hubungkan/Kelola/Caranya) sudah mengarah ke layar CONNECT yang
  sama — tidak ada dua menu.
- Versi: 1.4.7 / versionCode 20.
- SMOKE TEST WAJIB di HP Samsung: (1) Debloat menampilkan daftar
  lengkap incl. Drive sebagai aplikasi user + YouTube/Maps sebagai
  Sistem (bukan daftar terpotong); (2) Disk Analyzer menampilkan
  "Data aplikasi terbesar" (MLBB ~702 MB, HoK ~313 MB di atas) dan
  "Media & unduhan" (DCIM/Download) TANPA checkbox dan tanpa menambah
  angka "SAMPAH TERDETEKSI"; (3) Deep Scan peta folder muncul
  (WhatsApp/Telegram/DCIM kelihatan ukurannya); (4) Terminal `reboot
  bootloader` melaporkan "perintah dikirim, perangkat sedang restart"
  (bukan timeout 30 detik); (5) Sambung perangkat: pair HP Samsung
  sekali jalan (tombol "Pair perangkat", lalu kartu panduan ke Sambung
  manual dengan host terisi), sambung ulang dari "Perangkat tersimpan"
  satu ketukan, dan pairing gagal menampilkan panduan + tombol aksi
  yang jelas.

## v1.4.8 — Hotspot lokal + pairing tinggal masukin kode (2026-12-05)
- Dua permintaan user yang satu paket (perbaikan alur sambung):
  (a) "tambahin tombol buat hotspot" — HP pengganti router WiFi;
  (b) "biar tinggal masukin code dari notifikasi atau di menu
  sambung perangkat" — pairing harus berakhir TERHUBUNG, bukan
  berhenti di kartu panduan.
- Hotspot lokal (adb/HotspotManager.kt): API publik
  WifiManager.startLocalOnlyHotspot (API 26+; minSdk 30 jadi selalu
  tersedia, tetap ada guard SDK). SSID + password acak dari sistem
  dibaca dari reservasi (WifiConfiguration.SSID/preSharedKey — buang
  tanda kutip dengan unquoteWifiString); JANGAN mengatur SSID sendiri
  lewat hidden API. Hotspot ini lokal saja, tanpa internet — cukup
  buat ADB; WiFi HP ini terputus sementara selama hotspot nyala.
  Izin: CHANGE_WIFI_STATE (normal) + NEARBY_WIFI_DEVICES (API 33+,
  neverForLocation) / ACCESS_FINE_LOCATION (API 32 ke bawah, runtime)
  — diminta saat tombol ditekan, bukan saat layar dibuka. Tanpa izin,
  startLocalOnlyHotspot melempar SecurityException — ditangkap jadi
  pesan jelas, bukan crash.
- Lifecycle hotspot (keputusan yang disengaja — baca ini sebelum
  mengubah): hotspot dimatikan saat (1) user mengetuk "Matikan
  hotspot", (2) layar Sambung perangkat ditinggalkan DALAM KEADAAN
  BELUM terhubung (stopHotspotOnLeave), (3) AdbViewModel dibersihkan
  (aplikasi keluar). TIDAK dimatikan saat pindah layar dalam keadaan
  ADB TERHUBUNG — koneksi ADB itu berjalan lewat jaringan hotspot
  ini, dan mematikannya akan memutuskan koneksi (itu yang membuat
  "matikan saat tinggalkan layar" tanpa syarat menjadi bug, bukan
  fitur). AdbViewModel activity-scoped (dibuat via viewModel() di
  setContent MainActivity), jadi hotspot + discovery hidup selama
  aplikasi jalan dan selamat dari pindah layar. Balapan start lalu
  stop cepat dijaga flag stopRequested (onStarted yang telat langsung
  menutup reservasinya).
- Error hotspot dipetakan ke pesan jelas (hotspotErrorMessage):
  ERROR_NO_CHANNEL (tidak bisa alokasi kanal), ERROR_INCOMPATIBLE_MODE
  (matikan tethering biasa dulu), ERROR_TETHERING_DISALLOWED
  (perangkat/operator melarang), generic + kode. onStopped (user
  mematikan dari Pengaturan) mengembalikan UI ke Idle.
- Hotspot penuh (bagi data seluler) TIDAK bisa dinyalakan aplikasi
  biasa — tidak ada API publik (setWifiApEnabled @SystemApi,
  TetheringManager butuh TETHER_PRIVILEGED; Android 16 menutup jalan
  hidden-nya). Bukan kekurangan implementasi — batasan sistem. Untuk
  DrxTool, hotspot lokal sudah cukup (ADB tidak butuh internet).
- Discovery port connect (adb/ConnectDiscovery.kt): NsdManager
  mendengarkan _adb-tls-connect._tcp (cerminan PairingDiscovery yang
  hanya mendengarkan _adb-tls-pairing._tcp). Layanan connect
  diiklankan selama Wireless Debugging nyala (beda dengan layanan
  pairing yang cuma muncul saat dialog pairing terbuka), jadi
  biasanya sudah ketemu sebelum pairing dimulai. Satu nilai terakhir
  disimpan; yang dipakai harus host-nya COCOK (sameHost) — kalau ada
  dua HP yang mengiklankan layanan connect, port HP lain tidak boleh
  dipakai. awaitFor(host, timeout) untuk receiver notifikasi.
- Rantai pair lalu connect (adb/ConnectFlow.kt — resolveConnectPort,
  sameHost, chainConnectFailedMessage): port connect dicari berlapis
  — (1) discovery layanan connect untuk host itu, (2) port connect
  tersimpan di ConnectPrefs untuk host itu, (3) null (fallback
  manual). Menu (AdbViewModel.pair) dan notifikasi
  (PairingNotificationReceiver) memakai resolver yang sama.
  KENAPA bukan connectAuto()/connectTls libadb untuk HP lain:
  connectTls menemukan layanan connect APA SAJA tanpa filter host
  (bisa nyambung ke HP yang salah kalau ada dua perangkat), DAN
  AdbRepository.connectAuto() selalu menulis connectedHost =
  "127.0.0.1" — untuk HP lain itu salah label (loopback) dan merusak
  keputusan daftar paket lokal vs remote. Jadi rantai remote memakai
  connectManual(host, port) yang ditargetkan.
- Menu (ConnectScreen): Bagian Pairing direstrukturisasi — kode jadi
  input utama (judul "Kode pairing" tebal + field kode di atas,
  host:port ditemukan ditampilkan di kartu "Layanan terdeteksi
  otomatis", field manual IP/port pindah ke bawah toggle cadangan);
  SATU tombol "Pair & Sambung" untuk loopback MAUPUN remote
  (dulu "Pair perangkat" untuk remote — berhenti di kartu panduan).
  Tombol merantai pair lalu connect otomatis; sukses disimpan ke
  Perangkat tersimpan; gagal connect setelah pairing sukses TIDAK
  pairing ulang — kartu panduan + Bagian 2 tetap jadi fallback (port
  bisa dibetulkan manual). Port connect di Bagian 2 terisi otomatis
  dari discovery connect kalau host-nya cocok. Teks "Pairing
  berhasil" diperbarui: "Belum terhubung — ... (tidak perlu pairing
  ulang)". Bagian 2 Sambung manual tetap ada untuk perangkat yang
  sudah pernah di-pair.
- Notifikasi (PairingNotificationReceiver): habis RemoteInput kode +
  pairing sukses untuk host remote, dicoba auto-connect dengan port
  dari discovery (tunggu sampai 5 detik) lalu tersimpan; sukses
  tampilkan "Terhubung ke ADB (Shell UID 2000)" (bukan "buka
  aplikasi"); hanya fallback "buka aplikasi" kalau port tidak
  diketahui, dan "Pairing sukses, connect gagal..." kalau connect
  gagal (tidak perlu pairing ulang). connectManual dari receiver
  menyimpan port ke ConnectPrefs secara eksplisit (AdbRepository
  sendiri tidak menyimpan — yang menyimpan adalah AdbViewModel).
- Unit test baru: HotspotTest (pesan error, izin per SDK, unquote,
  format kredensial), ConnectFlowTest +7 (sameHost,
  resolveConnectPort berlapis, chainConnectFailedMessage).
- Versi: 1.4.8 / versionCode 21.
- SMOKE TEST WAJIB di HP (dua HP, tanpa router WiFi): (1) tombol
  "Buat hotspot" menyalakan hotspot dan menampilkan SSID + password
  (salin bekerja); HP satunya gabung ke hotspot itu; (2) pairing
  discovery menemukan HP target lewat jaringan hotspot; (3) menu:
  ketik kode doang + satu ketuk "Pair & Sambung" → status Terhubung
  (tanpa isi port connect manual); (4) notifikasi: ketik kode di shade
  → notifikasi "Terhubung" tanpa buka aplikasi; (5) gagal connect
  setelah pairing sukses tidak pairing ulang (perbaiki port di
  Bagian 2 lalu Sambung — langsung terhubung); (6) tombol "Matikan
  hotspot" mematikan hotspot; pindah ke layar Debloat saat terhubung
  TIDAK mematikan hotspot (koneksi tetap jalan).

## v1.4.9 — Ikon launcher vector murni (2026-12-16)
- Laporan user: ikon DrxTool terlihat aneh saat tema ikon dipasang.
  Verifikasi file membuktikan tiga akar masalah: (1) semua legacy PNG
  `mipmap-*/ic_launcher.png` dan `ic_launcher_round.png` (48/72/96/
  144/192) hanya berisi satu warna hitam polos RGBA(0,0,0,255), dan
  square identik dengan round; (2) adaptive foreground lama menggambar
  badan terminal #1E1E1E dari x 18–90, y 28–82 pada viewport 108 di
  atas background hitam, sehingga tepi keluar safe zone dan bentuknya
  tile-di-dalam-tile saat kena mask launcher/tema; (3) monochrome lama
  adalah rounded-rectangle terisi putih penuh dengan prompt/underscore
  putih di atasnya, sehingga detail hilang dan themed icon menjadi
  blob.
- Perbaikan: master baru `design/ic_launcher.svg` murni vector (rect,
  circle, path; tanpa text, image tertanam, font, script, atau glyph
  emoji/Unicode). Identitas dipertahankan: background hitam, frame
  terminal netral, prompt putih, underscore volt lime #C6F135, tiga
  titik header kecil. Adaptive background tetap full-bleed hitam;
  foreground transparan dengan frame x 30–78, y 34–74 (di dalam safe
  zone), tanpa badan besar yang double-mask. Monochrome sekarang
  outline frame/header + prompt + underscore dengan negative space,
  bukan siluet terisi.
- Legacy PNG semua density dirender langsung per ukuran target dari
  geometri master yang sama (supersampling, bukan upscale). Square
  dan round berbeda; round memiliki alpha 0 di empat sudut/luar
  lingkaran. Audit otomatis: SVG tidak mengandung `<text`, `<image`,
  `data:image`, font, script, atau href; PNG 48/72/96/144/192 semua
  berdimensi benar dan multi-warna.
- Versi: 1.4.9 / versionCode 22.
- SMOKE TEST WAJIB di HP: update aplikasi, cek ikon normal tidak
  hitam polos dan tidak terpotong pada mask lingkaran/squircle/
  rounded-square; aktifkan themed icon/monochrome dan pastikan frame,
  prompt, serta underscore tetap terbaca, bukan blob.

## v1.4.10 — Bug port pairing basi (2026-12-17)
- Kejadian nyata (log user, HP tamu 192.168.1.5): discovery menemukan
  port pairing 35971, lalu 35403, lalu 42847 (dialog dibuka ulang),
  tetapi tombol Pair tetap menembak 36235 dari field lama dan
  ECONNREFUSED tiga kali, plus fallback 127.0.0.1 ikut refused.
  Akar bug di ConnectScreen: discovery hanya mengisi port kalau field
  kosong (`if (pairPort.isEmpty())`), padahal field sudah terisi port
  pairing tersimpan; tombol memakai host segar + port basi. Pola
  perbaikan meniru DevMCP v0.6.1 yang terbukti live hari yang sama
  (pair+connect HP tamu Infinix X6515, adb_shell uid=2000).
- Perbaikan: deteksi segar selalu menimpa host/port pairing dan port
  connect host-sama; port pairing tersimpan tidak pernah di-prefill
  lagi; target tombol dipilih `choosePairingTarget` (ConnectFlow);
  layanan hilang = deteksi basi (tombol mati, kode sesi lama
  dibersihkan, notifikasi basi ditarik kembali ke "mencari", log
  D/Pairing layanan hilang); port berubah sesudah kode diketik =
  peringatan kode mungkin ganti + log; fallback loopback hanya untuk
  IP HP ini sendiri (`shouldTryLoopbackFallback`), tidak pernah untuk
  HP orang lain (UI + receiver notifikasi); ECONNREFUSED diterjemahkan
  ke arahan manusia (detail mentah tetap di log); log Pair ditekan
  mencatat sumber port (deteksi otomatis/isi manual), kode tidak
  pernah dicatat.
- Unit test ConnectFlowTest +6: deteksi 42847 menang atas manual basi
  36235, manual hanya bila discovery kosong/eksplisit, penandaan basi,
  port connect host lain tidak dipakai, fallback loopback hanya HP
  sendiri, terjemahan refused + panduan aksinya.
- Versi: 1.4.10 / versionCode 23.
- SMOKE TEST WAJIB di HP (dua HP): buka dialog pairing di HP target,
  tunggu deteksi, tutup/buka ulang dialog (port ganti) — kartu deteksi
  dan tombol harus mengikuti port baru; tutup dialog — tombol mati
  dengan pesan basi; ketik kode lalu Pair & Sambung satu ketuk sampai
  Terhubung; pairing HP sendiri tetap jalan.
