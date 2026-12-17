package com.arbdevai.drxtool.adb

import com.arbdevai.drxtool.data.SavedConnect

/** Logika murni alur "Sambung perangkat" — satu layar, bukan dua menu.
 *  Dipisah dari Compose supaya bisa di-unit-test tanpa Android.
 *
 *  Latar (2026-12-05): layar Koneksi lama punya DUA formulir pairing
 *  yang berbeda — wizard "Pairing HP Ini" (langkah 2) dan bottom sheet
 *  "Pairing Perangkat Lain" dengan tab-nya sendiri — plus form connect
 *  manual di langkah 3. User butuh 2 percobaan untuk menyambung ke HP
 *  Samsung karena tidak jelas formulir mana yang benar, dan pairing
 *  HP lain "berhasil" tapi auto-connect malah mencoba loopback
 *  (127.0.0.1 = HP ini). Sejak v1.4.7 hanya ada satu formulir pairing
 *  + satu bagian sambung manual di layar yang sama, dan langkah setelah
 *  pairing ditentukan dari host (bukan dari menu mana yang dipakai). */

/** Validasi host target: kalau terlihat seperti IP (hanya digit + titik),
 *  harus IPv4 lengkap 4 oktet yang valid; kalau tidak, harus hostname tanpa
 *  spasi. "192.168.1." atau "192.168.1" tidak valid — dulu tombol Pair aktif
 *  dan pairing gagal tanpa penjelasan. */
internal fun isValidTargetHost(host: String): Boolean {
    val h = host.trim()
    if (h.isEmpty()) return false
    if (h.all { it.isDigit() || it == '.' }) {
        val parts = h.split('.')
        if (parts.size != 4) return false
        return parts.all { part ->
            part.isNotEmpty() && part.length <= 3 &&
                part.toIntOrNull()?.let { it in 0..255 } == true
        }
    }
    return h.all { it.isLetterOrDigit() || it == '.' || it == '-' } && h.any { it.isLetter() }
}

/** True kalau host adalah perangkat ini sendiri (loopback). */
internal fun isLoopbackHost(host: String): Boolean {
    val h = host.trim().lowercase()
    return h == "127.0.0.1" || h == "localhost" || h == "::1"
}

/** Langkah berikut setelah pairing berhasil. Perangkat ini (loopback)
 *  langsung auto-connect; perangkat lain TIDAK — port pairing sudah
 *  tidak berlaku setelah pairing, jadi user harus memasukkan port
 *  connect HP target di bagian Sambung manual. */
internal sealed interface PairFollowUp {
    data object AutoConnect : PairFollowUp
    data class ManualConnect(val host: String) : PairFollowUp
}

internal fun pairFollowUp(host: String): PairFollowUp =
    if (isLoopbackHost(host)) PairFollowUp.AutoConnect
    else PairFollowUp.ManualConnect(host.trim())

/** Aksi yang ditawarkan saat koneksi gagal. */
internal enum class FailureAction {
    REQUEST_NEW_CODE,
    GO_MANUAL_CONNECT,
    CHECK_NETWORK,
    RETRY
}

/** Panduan saat status koneksi gagal: apa yang terjadi + langkah
 *  berikutnya + tombol aksinya. */
internal data class FailureGuidance(
    val title: String,
    val body: String,
    val action: FailureAction,
    val actionLabel: String
)

/** Klasifikasi pesan gagal jadi panduan langkah berikutnya. Pesan
 *  pairing dan connect dibedakan dari teksnya (AdbRepository menulis
 *  "Pairing gagal..." vs "Connect ... gagal"). */
internal fun connectFailureGuidance(message: String): FailureGuidance {
    val lower = message.lowercase()
    // Bukan sekadar mengandung kata "pair": pesan connect yang
    // diterjemahkan menyebut "(bukan port pairing)" dan dulu salah
    // diklasifikasikan sebagai kegagalan pairing (tes CI v1.4.10).
    val isPairing = lower.startsWith("pairing") || "pairing gagal" in lower
    return when {
        "timed out" in lower || "timeout" in lower -> if (isPairing) {
            FailureGuidance(
                title = "Waktu habis — kode mungkin kedaluwarsa",
                body = "Kode pairing hanya berlaku sebentar dan port pairing berubah tiap kali dialog dibuka. Minta kode baru di HP target, lalu masukkan lagi di bagian Pairing.",
                action = FailureAction.REQUEST_NEW_CODE,
                actionLabel = "Minta kode baru"
            )
        } else {
            FailureGuidance(
                title = "Waktu habis — HP target tidak merespons",
                body = "Periksa IP dan port connect, pastikan kedua HP di Wi-Fi yang sama dan Debugging Nirkabel masih menyala di HP target. Ingat: port connect bukan port pairing.",
                action = FailureAction.GO_MANUAL_CONNECT,
                actionLabel = "Periksa sambung manual"
            )
        }
        "refused" in lower || "ditolak" in lower -> if (isPairing) {
            FailureGuidance(
                title = "Port pairing tidak bisa dijangkau",
                body = "Dialog pairing di HP target mungkin sudah tertutup (port pairing ikut mati) atau IP/port salah. Buka dialog pairing baru di HP target, lalu masukkan port dan kode yang baru.",
                action = FailureAction.REQUEST_NEW_CODE,
                actionLabel = "Minta kode baru"
            )
        } else {
            FailureGuidance(
                title = "Koneksi ditolak HP target",
                body = "IP atau port connect salah, atau Debugging Nirkabel mati di HP target. Pakai port CONNECT dari halaman Debugging Nirkabel (bukan port pairing).",
                action = FailureAction.GO_MANUAL_CONNECT,
                actionLabel = "Periksa sambung manual"
            )
        }
        "unreachable" in lower || "no route" in lower || "network" in lower -> FailureGuidance(
            title = "HP target tidak terjangkau",
            body = "Kedua HP harus di Wi-Fi yang sama. Periksa IP HP target di Pengaturan Wi-Fi-nya, lalu coba lagi.",
            action = FailureAction.CHECK_NETWORK,
            actionLabel = "Coba lagi"
        )
        isPairing -> FailureGuidance(
            title = "Pairing gagal",
            body = "Periksa kode 6 digit dan port pairing. Kalau dialog di HP target sudah tertutup, minta kode baru — port dan kode berubah tiap kali dialog dibuka.",
            action = FailureAction.REQUEST_NEW_CODE,
            actionLabel = "Minta kode baru"
        )
        else -> FailureGuidance(
            title = "Sambungan gagal",
            body = "Periksa IP dan port connect (bukan port pairing), pastikan Debugging Nirkabel masih menyala di HP target, lalu coba lagi.",
            action = FailureAction.GO_MANUAL_CONNECT,
            actionLabel = "Periksa sambung manual"
        )
    }
}

/** Dua host dianggap sama kalau alamatnya sama setelah dibersihkan
 *  (spasi + huruf besar/kecil); "localhost" sama dengan 127.0.0.1. */
internal fun sameHost(a: String, b: String): Boolean {
    fun norm(h: String): String {
        val t = h.trim().lowercase()
        return if (t == "localhost") "127.0.0.1" else t
    }
    val na = norm(a)
    val nb = norm(b)
    return na.isNotEmpty() && na == nb
}

/** Port connect untuk host yang sudah di-pair, berlapis (v1.4.8):
 *  (1) layanan connect yang ditemukan di jaringan untuk host itu,
 *  (2) port connect yang tersimpan untuk host itu,
 *  (3) null — user isi manual di Bagian 2 Sambung manual.
 *  Port dari host LAIN tidak pernah dipakai: kalau ada dua HP yang
 *  mengiklankan layanan connect, yang salah bisa menyambung ke HP
 *  yang keliru. */
internal fun resolveConnectPort(
    host: String,
    discovered: DiscoveredConnect?,
    saved: SavedConnect?
): Int? {
    val h = host.trim()
    if (h.isEmpty()) return null
    if (discovered != null && sameHost(discovered.host, h) && discovered.port > 0) {
        return discovered.port
    }
    if (saved != null && sameHost(saved.connectHost, h) && saved.connectPort > 0) {
        return saved.connectPort
    }
    return null
}

/** Pesan saat rantai pair lalu connect gagal di langkah connect padahal
 *  pairing sudah sukses — pairing TIDAK perlu diulang, hanya connect
 *  yang perlu dicoba lagi dengan port yang dibetulkan. */
internal fun chainConnectFailedMessage(host: String, port: Int): String =
    "Pairing ke $host sukses, tapi connect ke $host:$port gagal. " +
        "Perbaiki port connect di bawah — tidak perlu pairing ulang."

/** Target pairing yang akan dipakai tombol "Pair & Sambung". */
internal data class PairingTarget(
    val host: String,
    val port: Int,
    val fromDiscovery: Boolean
)

/**
 * Pilih target pairing (v1.4.10): hasil discovery segar SELALU menang
 * atas field manual lama. Port pairing bersifat ephemeral — ganti tiap
 * dialog "Pair device with pairing code" dibuka ulang — jadi ketikan /
 * simpanan lama tidak boleh mengalahkan deteksi terbaru.
 *
 * Kejadian nyata 2026-12-17 (log user, HP tamu 192.168.1.5): discovery
 * menemukan port pairing 35971 lalu 35403 lalu 42847, tetapi tombol
 * Pair tetap memakai 36235 dari field lama (prefill tersimpan yang
 * tidak pernah ditimpa discovery) dan ECONNREFUSED tiga kali. Akar
 * bug-nya aturan "prefill tidak menimpa ketikan user" untuk port
 * ephemeral. Manual hanya dipakai bila user secara eksplisit memilih
 * mode isi manual, atau discovery belum menemukan apa-apa.
 */
internal fun choosePairingTarget(
    discovered: DiscoveredPairing?,
    manualHost: String,
    manualPort: Int?,
    useManual: Boolean = false
): PairingTarget? {
    if (!useManual && discovered != null && discovered.port > 0) {
        return PairingTarget(discovered.host, discovered.port, true)
    }
    val host = manualHost.trim()
    if (host.isNotEmpty() && manualPort != null && manualPort > 0) {
        return PairingTarget(host, manualPort, false)
    }
    if (discovered != null && discovered.port > 0) {
        return PairingTarget(discovered.host, discovered.port, true)
    }
    return null
}

/** True bila port yang akan dipakai sama dengan port deteksi yang
 *  layanannya sudah hilang (dialog ditutup/port ganti) — port basi itu
 *  tidak boleh dicoba lagi sampai ada deteksi segar atau user mengganti
 *  field-nya dengan port dari dialog baru. */
internal fun isStalePairingPort(port: Int?, stalePort: Int?): Boolean =
    port != null && stalePort != null && port == stalePort

/** True bila pesan error jaringan berarti koneksi ditolak target
 *  (ECONNREFUSED) — diterjemahkan ke bahasa manusia + langkah
 *  berikutnya, bukan ditampilkan mentah saja. */
internal fun isConnectionRefused(message: String): Boolean {
    val lower = message.lowercase()
    return "econnrefused" in lower || "connection refused" in lower
}

/** Pesan manusia saat pairing ditolak target (ECONNREFUSED). */
internal fun pairingRefusedMessage(host: String, port: Int): String =
    "Pairing ditolak HP target ($host:$port): dialog pairing kemungkinan " +
        "sudah tertutup atau port-nya berubah. Buka lagi dialog pairing di " +
        "HP target, tunggu deteksi segar, lalu ketik kode barunya."

/** Pesan manusia saat connect ditolak target (ECONNREFUSED). */
internal fun connectRefusedMessage(host: String, port: Int): String =
    "Connect ditolak HP target ($host:$port): Wireless debugging mungkin " +
        "mati atau port connect berubah. Cocokkan port connect di halaman " +
        "Wireless debugging HP target (bukan port pairing), lalu coba sambung lagi."

/**
 * Fallback loopback sesudah pairing gagal HANYA masuk akal untuk HP
 * ini sendiri: layanan pairing HP sendiri terdeteksi lewat IP WiFi-nya,
 * tetapi adbd kadang hanya menerima lewat 127.0.0.1 (dan sebaliknya).
 * Untuk HP orang lain fallback itu menembak HP sendiri dengan port HP
 * lain — pasti ECONNREFUSED dan menggandakan error yang membingungkan
 * (kejadian 2026-12-17: fallback 127.0.0.1:36235 ikut refused).
 */
internal fun shouldTryLoopbackFallback(
    host: String,
    localAddresses: Collection<String>
): Boolean {
    val h = host.trim()
    if (h.isEmpty() || isLoopbackHost(h)) return false
    return localAddresses.any { sameHost(it, h) }
}

/** Alamat IPv4 HP ini sendiri di semua antarmuka jaringan — dipakai
 *  membedakan "pairing HP sendiri lewat IP WiFi" dari HP orang lain. */
internal fun localIpv4Addresses(): List<String> = try {
    java.net.NetworkInterface.getNetworkInterfaces().toList()
        .filter { it.isUp && !it.isLoopback }
        .flatMap { it.inetAddresses.toList() }
        .filterIsInstance<java.net.Inet4Address>()
        .mapNotNull { it.hostAddress }
} catch (_: Exception) {
    emptyList()
}
