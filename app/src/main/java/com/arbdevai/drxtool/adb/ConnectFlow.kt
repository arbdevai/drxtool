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
    val isPairing = "pair" in lower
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
        "refused" in lower -> if (isPairing) {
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
