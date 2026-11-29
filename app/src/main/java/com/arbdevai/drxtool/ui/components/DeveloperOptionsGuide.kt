package com.arbdevai.drxtool.ui.components

import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.HelpOutline
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.arbdevai.drxtool.ui.theme.Volt

/**
 * Perbaikan untuk "permission of adb is limited" (istilah Shizuku):
 * sebagian produsen membatasi apa yang boleh dilakukan shell ADB (UID 2000),
 * jadi perintah ADB bisa ditolak walau pairing dan koneksi berhasil.
 * Tidak ada yang bisa diakali dari kode — sakelarnya hanya bisa diubah
 * user di Opsi Pengembang, sekali saja. Sumber: manual resmi Shizuku
 * (shizuku.rikka.app/guide/setup) dan wiki Troubleshooting-nya.
 */
private const val XIAOMI_ADB_LIMIT =
    "Gejala \"permission of adb is limited\": sebagian perintah ADB ditolak walau sudah pairing. " +
        "Aktifkan \"Debugging USB (Setelan Keamanan)\" di Opsi Pengembang — sakelar terpisah dari " +
        "\"Debugging USB\", perlu login Akun Mi dan kartu SIM terpasang. Setelah diubah, " +
        "matikan-nyalakan Debugging Nirkabel lalu pair ulang."
private const val OPPO_ADB_LIMIT =
    "Gejala \"permission of adb is limited\": sebagian perintah ADB ditolak walau sudah pairing. " +
        "Matikan \"Pemantauan izin\" (Permission monitoring) di Opsi Pengembang. Setelah diubah, " +
        "matikan-nyalakan Debugging Nirkabel lalu pair ulang."
private const val MEIZU_ADB_LIMIT =
    "Gejala \"permission of adb is limited\": sebagian perintah ADB ditolak walau sudah pairing. " +
        "Matikan \"Perlindungan pembayaran Flyme\" (Flyme payment protection) di Opsi Pengembang. " +
        "Setelah diubah, matikan-nyalakan Debugging Nirkabel lalu pair ulang."

/** Teks perbaikan batasan ADB untuk sebuah nama merk (mis. dari getprop ro.product.brand). Null kalau merk itu tidak dikenal punya batasan. */
fun adbLimitForBrandName(name: String): String? {
    val n = name.lowercase()
    return when {
        n.contains("xiaomi") || n.contains("redmi") || n.contains("poco") -> XIAOMI_ADB_LIMIT
        n.contains("oppo") || n.contains("realme") || n.contains("oneplus") -> OPPO_ADB_LIMIT
        n.contains("meizu") || n.contains("flyme") -> MEIZU_ADB_LIMIT
        else -> null
    }
}

enum class PhoneBrand(
    val title: String,
    val osName: String,
    val steps: List<String>,
    val tips: String? = null
) {
    XIAOMI(
        title = "Xiaomi / POCO",
        osName = "HyperOS / MIUI",
        steps = listOf(
            "Buka Pengaturan (Settings) > Tentang Telepon (About Phone).",
            "Ketuk 'Versi OS' (HyperOS) atau 'Versi MIUI' sebanyak 7 kali berturut-turut hingga muncul notifikasi: 'Anda sekarang adalah seorang developer!'.",
            "Kembali ke Pengaturan utama > Setelan Tambahan (Additional Settings) > Opsi Pengembang (Developer Options).",
            "Gulir ke bawah dan aktifkan 'Debugging Nirkabel (Wireless Debugging)'."
        ),
        tips = "Wajib Xiaomi/POCO: Jika menu debloat butuh kontrol izin penuh, aktifkan juga 'Debugging USB' dan 'Debugging USB (Setelan Keamanan)' (perlu Akun Mi & kartu SIM terpasang). Catatan keamanan: opsi 'Setelan Keamanan' itu memberi izin install aplikasi & pemberian izin via ADB — aktifkan hanya saat butuh, matikan lagi setelah selesai."
    ),
    SAMSUNG(
        title = "Samsung",
        osName = "One UI",
        steps = listOf(
            "Buka Pengaturan (Settings) > scroll ke bawah > Tentang Ponsel (About Phone).",
            "Pilih Informasi Perangkat Lunak (Software Information).",
            "Ketuk 'Nomor Versi (Build Number)' sebanyak 7 kali. Masukkan PIN / Pola layar Anda jika diminta.",
            "Kembali ke Pengaturan utama > scroll ke paling bawah > Pilihan Pengembang (Developer Options).",
            "Aktifkan tombol 'Debugging Nirkabel (Wireless Debugging)'."
        ),
        tips = "Pastikan Wi-Fi sudah tersambung agar tombol Debugging Nirkabel dapat diaktifkan."
    ),
    OPPO_REALME(
        title = "OPPO / Realme",
        osName = "ColorOS / Realme UI",
        steps = listOf(
            "Buka Pengaturan (Settings) > Tentang Perangkat (About Device).",
            "Pilih Versi (Version).",
            "Ketuk 'Nomor Kompilasi (Build Number)' sebanyak 7 kali hingga mode pengembang aktif.",
            "Kembali ke Pengaturan > Pengaturan Tambahan / Sistem > Opsi Pengembang.",
            "Aktifkan 'Debugging Nirkabel (Wireless Debugging)'."
        ),
        tips = "Pada ColorOS/Realme UI, jika tersedia opsi 'Nonaktifkan pemantauan izin', aktifkan agar eksekusi perintah ADB berjalan lancar."
    ),
    ONEPLUS(
        title = "OnePlus",
        osName = "OxygenOS",
        steps = listOf(
            "Buka Pengaturan (Settings) > Tentang Perangkat (About Device).",
            "Ketuk 'Nomor Versi (Build Number)' sebanyak 7 kali hingga mode pengembang aktif.",
            "Kembali ke Pengaturan > Sistem (System) > Opsi Pengembang.",
            "Aktifkan 'Debugging Nirkabel (Wireless Debugging)'."
        ),
        tips = "Di OxygenOS, menu Opsi Pengembang kadang ada di Pengaturan > Sistem > Opsi Pengembang. Pastikan Wi-Fi sudah tersambung."
    ),
    VIVO(
        title = "Vivo / iQOO",
        osName = "Funtouch OS / OriginOS",
        steps = listOf(
            "Buka Pengaturan (Settings) > Tentang Ponsel (About Phone).",
            "Pilih Informasi Perangkat Lunak (Software Information).",
            "Ketuk 'Nomor Versi' atau 'Versi Perangkat Lunak' sebanyak 7 kali.",
            "Kembali ke Pengaturan > Sistem (System) > Opsi Pengembang.",
            "Aktifkan 'Debugging Nirkabel (Wireless Debugging)'."
        ),
        tips = "Di beberapa tipe Vivo lama, menu Opsi Pengembang berada di Pengaturan > Pengelolaan Sistem."
    ),
    TRANSSION(
        title = "Infinix / Tecno",
        osName = "XOS / HiOS",
        steps = listOf(
            "Buka Pengaturan (Settings) > Ponsel Saya (My Phone) di paling atas.",
            "Ketuk 'Nomor Bentukan (Build Number)' sebanyak 7 kali berturut-turut.",
            "Kembali ke Pengaturan > scroll ke bawah > Sistem (System) > Opsi Pengembang.",
            "Aktifkan 'Debugging Nirkabel (Wireless Debugging)'."
        ),
        tips = "Pastikan Wi-Fi tersambung sebelum menyalakan sakelar Debugging Nirkabel."
    ),
    PIXEL_STOCK(
        title = "Pixel / Stock",
        osName = "AOSP / Pixel UI / Motorola",
        steps = listOf(
            "Buka Setelan (Settings) > Tentang Ponsel (About Phone).",
            "Scroll ke bawah, ketuk 'Nomor Versi (Build Number)' sebanyak 7 kali.",
            "Kembali ke Setelan > Sistem (System) > Opsi Pengembang.",
            "Aktifkan 'Debugging Nirkabel (Wireless Debugging)'."
        ),
        tips = "Pada Android 11 ke atas, dialog pairing akan memancarkan sinyal mDNS yang langsung terbaca otomatis oleh DrxTool."
    ),
    HUAWEI(
        title = "Huawei / Honor",
        osName = "EMUI / MagicOS",
        steps = listOf(
            "Buka Pengaturan (Settings) > Tentang Ponsel (About Phone).",
            "Ketuk 'Nomor Versi (Build Number)' sebanyak 7 kali berturut-turut.",
            "Kembali ke Pengaturan > Sistem & Pembaruan > Opsi Pengembang.",
            "Aktifkan 'Debugging Nirkabel' atau 'Debugging USB'."
        ),
        tips = "Jika opsi nirkabel tidak tersedia pada EMUI versi lama, gunakan kabel USB terlebih dahulu."
    ),
    MEIZU(
        title = "Meizu",
        osName = "Flyme",
        steps = listOf(
            "Buka Pengaturan (Settings) > Tentang Ponsel (About Phone).",
            "Ketuk 'Nomor Versi (Build Number)' sebanyak 7 kali hingga mode pengembang aktif.",
            "Kembali ke Pengaturan > Sistem (System) > Opsi Pengembang.",
            "Aktifkan 'Debugging Nirkabel (Wireless Debugging)'."
        )
    ),
    STANDARD(
        title = "Standar / Lainnya",
        osName = "Android",
        steps = listOf(
            "Buka Pengaturan (Settings) > Tentang Ponsel (About Phone).",
            "Ketuk 'Nomor Versi (Build Number)' sebanyak 7 kali hingga muncul 'Anda sekarang adalah seorang developer!'.",
            "Kembali ke Pengaturan > Sistem (System) > Opsi Pengembang.",
            "Aktifkan 'Debugging Nirkabel (Wireless Debugging)'."
        ),
        tips = "Kalau merk HP Anda tidak ada di daftar, pakai panduan standar ini — langkahnya sama di hampir semua Android 11+."
    );

    /** Perbaikan batasan ADB untuk merk ini, atau null kalau tidak ada batasan yang diketahui. */
    val adbLimits: String?
        get() = adbLimitForBrandName(title)
}

fun isDeveloperOptionsEnabled(context: Context): Boolean {
    return try {
        Settings.Global.getInt(
            context.contentResolver,
            Settings.Global.DEVELOPMENT_SETTINGS_ENABLED,
            0
        ) == 1
    } catch (_: Exception) {
        false
    }
}

fun detectDeviceBrand(): PhoneBrand {
    val b = (Build.MANUFACTURER + " " + Build.BRAND).lowercase()
    return when {
        b.contains("xiaomi") || b.contains("redmi") || b.contains("poco") -> PhoneBrand.XIAOMI
        b.contains("samsung") -> PhoneBrand.SAMSUNG
        b.contains("oneplus") -> PhoneBrand.ONEPLUS
        b.contains("oppo") || b.contains("realme") -> PhoneBrand.OPPO_REALME
        b.contains("vivo") || b.contains("iqoo") -> PhoneBrand.VIVO
        b.contains("infinix") || b.contains("tecno") || b.contains("itel") || b.contains("transsion") -> PhoneBrand.TRANSSION
        b.contains("huawei") || b.contains("honor") -> PhoneBrand.HUAWEI
        b.contains("google") || b.contains("pixel") || b.contains("motorola") -> PhoneBrand.PIXEL_STOCK
        else -> PhoneBrand.STANDARD
    }
}

fun openAboutPhoneSettings(context: Context) {
    val actions = listOf(
        Settings.ACTION_DEVICE_INFO_SETTINGS,
        Settings.ACTION_SETTINGS
    )
    for (action in actions) {
        try {
            val intent = Intent(action).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            return
        } catch (_: Exception) {
        }
    }
}

@Composable
fun DeveloperOptionsGuideCard(
    modifier: Modifier = Modifier,
    initiallyExpanded: Boolean = false
) {
    val context = LocalContext.current
    // Dibaca ulang tiap kali layar kembali ke depan: user biasanya menekan
    // tombol "Buka Pengaturan", menyalakan Opsi Pengembang di Settings, lalu
    // kembali — dulu kartu tetap menunjukkan "belum aktif" karena nilai
    // ini cuma dibaca sekali saat komposisi pertama.
    var isDevEnabled by remember { mutableStateOf(isDeveloperOptionsEnabled(context)) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        isDevEnabled = isDeveloperOptionsEnabled(context)
    }
    val detectedBrand = remember { detectDeviceBrand() }
    var selectedBrand by rememberSaveable { mutableStateOf(detectedBrand) }
    var expanded by rememberSaveable { mutableStateOf(!isDevEnabled || initiallyExpanded) }

    Card(
        modifier = modifier.fillMaxWidth().animateContentSize(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (!isDevEnabled) Color(0xFF1E1710)
            else MaterialTheme.colorScheme.surfaceContainer
        ),
        border = BorderStroke(
            1.dp,
            if (!isDevEnabled) Color(0xFFFF9800).copy(alpha = 0.5f)
            else MaterialTheme.colorScheme.outline.copy(alpha = 0.2f)
        )
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(
                            if (!isDevEnabled) Color(0xFFFF9800).copy(alpha = 0.2f)
                            else Volt.copy(alpha = 0.2f)
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (!isDevEnabled) Icons.Filled.Warning
                        else Icons.Filled.CheckCircle,
                        contentDescription = null,
                        tint = if (!isDevEnabled) Color(0xFFFFB74D) else Volt,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 10.dp)
                ) {
                    Text(
                        text = if (!isDevEnabled) "Opsi Pengembang Belum Nyala"
                        else "Panduan Opsi Pengembang",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = if (!isDevEnabled) Color(0xFFFFE0B2)
                        else MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = if (!isDevEnabled) "Wajib diaktifkan untuk menyalakan Debugging Nirkabel"
                        else "Sudah aktif di perangkat (${Build.MANUFACTURER})",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Button(
                    onClick = { expanded = !expanded },
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        contentColor = MaterialTheme.colorScheme.onSurface
                    ),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Text(if (expanded) "Tutup" else "Buka", style = MaterialTheme.typography.labelSmall)
                    Icon(
                        imageVector = if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp).padding(start = 2.dp)
                    )
                }
            }

            AnimatedVisibility(visible = expanded) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        "Pilih merk HP Anda di bawah:",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    // Horizontal Brand Chips
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        PhoneBrand.values().forEach { brand ->
                            val isSelected = brand == selectedBrand
                            val isDeviceBrand = brand == detectedBrand
                            FilterChip(
                                selected = isSelected,
                                onClick = { selectedBrand = brand },
                                label = {
                                    Text(
                                        if (isDeviceBrand) "${brand.title} ★"
                                        else brand.title,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = Volt,
                                    selectedLabelColor = Color(0xFF000000)
                                ),
                                shape = RoundedCornerShape(16.dp)
                            )
                        }
                    }

                    // Steps Panel
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                        )
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    selectedBrand.title,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(Volt.copy(alpha = 0.2f))
                                        .padding(horizontal = 8.dp, vertical = 2.dp)
                                ) {
                                    Text(
                                        selectedBrand.osName,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = Volt
                                    )
                                }
                            }

                            selectedBrand.steps.forEachIndexed { index, step ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.Top
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .padding(top = 2.dp)
                                            .size(20.dp)
                                            .clip(CircleShape)
                                            .background(Volt),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            (index + 1).toString(),
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = Color.Black
                                        )
                                    }
                                    Text(
                                        step,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.padding(start = 10.dp)
                                    )
                                }
                            }

                            // Peringatan batasan ADB khusus merk ini (mis. Shizuku:
                            // "permission of adb is limited"). Hanya muncul kalau merk
                            // yang dipilih memang punya batasan yang diketahui.
                            selectedBrand.adbLimits?.let { limit ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.Top
                                ) {
                                    Icon(
                                        Icons.Filled.Warning,
                                        contentDescription = null,
                                        tint = Color(0xFFFFB74D),
                                        modifier = Modifier.size(18.dp).padding(top = 2.dp)
                                    )
                                    Column(modifier = Modifier.padding(start = 8.dp)) {
                                        Text(
                                            "Izin ADB dibatasi di merk ini",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            limit,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }

                            selectedBrand.tips?.let { tip ->
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(Color(0xFF2A2118))
                                        .padding(8.dp)
                                ) {
                                    Text(
                                        tip,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color(0xFFFFCC80)
                                    )
                                }
                            }

                            Button(
                                onClick = { openAboutPhoneSettings(context) },
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = Volt,
                                    contentColor = Color(0xFF000000)
                                )
                            ) {
                                Icon(
                                    Icons.Filled.OpenInNew,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    "Buka Tentang Ponsel Sekarang",
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(start = 6.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
