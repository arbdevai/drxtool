package com.arbdevai.drxtool.data

enum class BloatRisk { SAFE, CAUTION, DO_NOT_REMOVE }

data class BloatInfo(
    val category: String,
    val risk: BloatRisk,
    val note: String
)

/**
 * Katalog kurasi paket bloat umum. Bukan data dummy: klasifikasi berdasarkan
 * paket yang umum diprainstal vendor dan aman di-uninstall user 0 menurut
 * dokumentasi komunitas debloat (UAD). Paket di luar katalog tampil tanpa label.
 * DO_NOT_REMOVE diblokir dari aksi uninstall di UI.
 */
object BloatCatalog {
    private val catalog: Map<String, BloatInfo> = mapOf(
        // Meta
        "com.facebook.katana" to BloatInfo("Meta", BloatRisk.SAFE, "Facebook"),
        "com.facebook.orca" to BloatInfo("Meta", BloatRisk.SAFE, "Messenger"),
        "com.facebook.lite" to BloatInfo("Meta", BloatRisk.SAFE, "Facebook Lite"),
        "com.instagram.android" to BloatInfo("Meta", BloatRisk.SAFE, "Instagram"),
        "com.facebook.services" to BloatInfo("Meta", BloatRisk.CAUTION, "Layanan Facebook di sistem"),
        "com.facebook.system" to BloatInfo("Meta", BloatRisk.CAUTION, "Layanan sistem Facebook"),
        "com.facebook.appmanager" to BloatInfo("Meta", BloatRisk.CAUTION, "App Manager Facebook"),
        // Samsung
        "com.samsung.android.bixby.agent" to BloatInfo("Samsung", BloatRisk.SAFE, "Bixby Voice"),
        "com.samsung.android.bixby.wakeup" to BloatInfo("Samsung", BloatRisk.SAFE, "Bixby Wakeup"),
        "com.samsung.android.app.spage" to BloatInfo("Samsung", BloatRisk.SAFE, "Samsung Free"),
        "com.samsung.android.aremoji" to BloatInfo("Samsung", BloatRisk.SAFE, "AR Emoji"),
        "com.samsung.android.game.gamehome" to BloatInfo("Samsung", BloatRisk.SAFE, "Game Launcher"),
        "com.samsung.android.email.provider" to BloatInfo("Samsung", BloatRisk.SAFE, "Samsung Email"),
        "com.sec.android.easyMover" to BloatInfo("Samsung", BloatRisk.SAFE, "Smart Switch Agent"),
        "com.samsung.android.voc" to BloatInfo("Samsung", BloatRisk.SAFE, "Samsung Members"),
        "com.samsung.android.oneconnect" to BloatInfo("Samsung", BloatRisk.SAFE, "SmartThings"),
        // Xiaomi / MIUI
        "com.miui.analytics" to BloatInfo("Xiaomi", BloatRisk.SAFE, "Analytics MIUI"),
        "com.xiaomi.mipicks" to BloatInfo("Xiaomi", BloatRisk.SAFE, "GetApps"),
        "com.miui.msa.global" to BloatInfo("Xiaomi", BloatRisk.SAFE, "MSA iklan sistem"),
        "com.xiaomi.glgm" to BloatInfo("Xiaomi", BloatRisk.SAFE, "Games"),
        "com.miui.player" to BloatInfo("Xiaomi", BloatRisk.SAFE, "Mi Music"),
        "com.miui.videoplayer" to BloatInfo("Xiaomi", BloatRisk.SAFE, "Mi Video"),
        "com.xiaomi.calendar" to BloatInfo("Xiaomi", BloatRisk.SAFE, "Mi Calendar"),
        "com.miui.cleanmaster" to BloatInfo("Xiaomi", BloatRisk.CAUTION, "Cleaner"),
        // Oppo / Vivo / Realme
        "com.oppo.market" to BloatInfo("Oppo", BloatRisk.SAFE, "App Market"),
        "com.heytap.msp" to BloatInfo("Oppo", BloatRisk.SAFE, "HeyTap"),
        "com.coloros.gamespace" to BloatInfo("Oppo", BloatRisk.SAFE, "Game Space"),
        "com.vivo.easyshare" to BloatInfo("Vivo", BloatRisk.SAFE, "EasyShare"),
        "com.vivo.appstore" to BloatInfo("Vivo", BloatRisk.SAFE, "V-Appstore"),
        "com.realme.store" to BloatInfo("Realme", BloatRisk.SAFE, "Realme Store"),
        // Google (aman dihapus user 0, tapi mungkin dipakai)
        "com.google.android.apps.youtube.music" to BloatInfo("Google", BloatRisk.CAUTION, "YouTube Music"),
        "com.google.android.apps.docs" to BloatInfo("Google", BloatRisk.CAUTION, "Google Docs"),
        "com.google.android.apps.photos" to BloatInfo("Google", BloatRisk.CAUTION, "Google Photos"),
        "com.google.android.play.games" to BloatInfo("Google", BloatRisk.CAUTION, "Play Games"),
        "com.google.android.apps.tachyon" to BloatInfo("Google", BloatRisk.CAUTION, "Google Duo/Meet lama"),
        "com.google.android.youtube" to BloatInfo("Google", BloatRisk.CAUTION, "YouTube"),
        // Lainnya
        "com.netflix.mediaclient" to BloatInfo("Streaming", BloatRisk.SAFE, "Netflix prainstal"),
        "com.spotify.music" to BloatInfo("Streaming", BloatRisk.SAFE, "Spotify prainstal"),
        "com.microsoft.office.officehubrow" to BloatInfo("Microsoft", BloatRisk.SAFE, "Office prainstal"),
        "com.linkedin.android" to BloatInfo("Microsoft", BloatRisk.SAFE, "LinkedIn prainstal"),
        // Jangan dihapus
        "com.android.systemui" to BloatInfo("Sistem", BloatRisk.DO_NOT_REMOVE, "System UI — jangan dihapus"),
        "com.android.phone" to BloatInfo("Sistem", BloatRisk.DO_NOT_REMOVE, "Telepon — jangan dihapus"),
        "com.google.android.gms" to BloatInfo("Sistem", BloatRisk.DO_NOT_REMOVE, "Play Services — jangan dihapus"),
        "com.android.settings" to BloatInfo("Sistem", BloatRisk.DO_NOT_REMOVE, "Settings — jangan dihapus"),
        "com.google.android.gsf" to BloatInfo("Sistem", BloatRisk.DO_NOT_REMOVE, "Google Services Framework"),
        "android" to BloatInfo("Sistem", BloatRisk.DO_NOT_REMOVE, "System — jangan dihapus")
    )

    fun infoFor(packageName: String): BloatInfo? = catalog[packageName]
}
