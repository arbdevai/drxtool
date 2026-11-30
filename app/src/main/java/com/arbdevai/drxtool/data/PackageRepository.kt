package com.arbdevai.drxtool.data

import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Build
import com.arbdevai.drxtool.adb.resolveIsSystem
import java.io.File
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object PackageRepository {
    suspend fun load(
        pm: PackageManager,
        uninstalledUser0: Set<String> = emptySet(),
        /** Path APK paket yang di-uninstall (dari `pm list packages -f -u`):
         *  dipakai untuk menentukan isSystem tanpa menebak. */
        uninstalledPaths: Map<String, String> = emptyMap(),
        /** Paket sistem dari `pm list packages -s` (null = tidak ada,
         *  fallback ke tebakan dari path APK). */
        systemPackages: Set<String>? = null
    ): List<AppPackage> = withContext(Dispatchers.IO) {
        val infos = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.getInstalledPackages(PackageManager.PackageInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            pm.getInstalledPackages(0)
        }
        val installedNames = infos.map { it.packageName }.toSet()
        val result = infos.map { info ->
            val appInfo = info.applicationInfo
            val label = if (appInfo != null) {
                pm.getApplicationLabel(appInfo).toString()
            } else {
                info.packageName
            }
            val isSystem = appInfo != null &&
                (appInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0
            val size = try {
                val source = info.applicationInfo?.sourceDir
                if (source != null) File(source).length() else 0L
            } catch (_: Exception) {
                0L
            }
            AppPackage(
                packageName = info.packageName,
                label = label,
                versionName = info.versionName ?: "",
                isSystem = isSystem,
                isEnabled = appInfo?.enabled ?: true,
                apkSizeBytes = size,
                isUninstalledUser0 = false,
                bloat = BloatCatalog.infoFor(info.packageName)
            )
        }.toMutableList()
        // Paket yang sudah di-uninstall user 0 tidak muncul di PackageManager,
        // tambahkan dari daftar ADB agar bisa di-restore. Label diambil dari
        // katalog kalau ada, kalau tidak dirapikan dari nama paket (bukan
        // nama mentah). isSystem dibaca dari `pm list packages -s` kalau
        // ada — tebakan dari path APK salah untuk aplikasi sistem yang sudah
        // di-update via Play Store (APK pindah ke /data/app) dan untuk paket
        // hantu yang APK-nya sudah tidak ada (path kosong).
        for (pkg in uninstalledUser0) {
            if (pkg !in installedNames) {
                val info = BloatCatalog.infoFor(pkg)
                val path = uninstalledPaths[pkg] ?: ""
                result.add(
                    AppPackage(
                        packageName = pkg,
                        // Nama tampilan dari katalog kalau ada (mis. "Google
                        // Docs"), kalau tidak dirapikan dari nama paket.
                        label = info?.note ?: prettyLabel(pkg),
                        versionName = "",
                        isSystem = resolveIsSystem(pkg, systemPackages, path),
                        isEnabled = false,
                        apkSizeBytes = 0L,
                        isUninstalledUser0 = true,
                        bloat = info
                    )
                )
            } else {
                val index = result.indexOfFirst { it.packageName == pkg }
                if (index >= 0) {
                    result[index] = result[index].copy(isUninstalledUser0 = true)
                }
            }
        }
        result.sortedBy { it.label.lowercase() }
    }

    /** Label fallback untuk paket perangkat lain (tanpa PackageManager):
     *  segmen terakhir nama paket dirapikan, mis. com.foo.my_app -> "My App". */
    fun prettyLabel(packageName: String): String {
        val last = packageName.substringAfterLast('.')
        val spaced = last
            .replace('_', ' ')
            .replace('-', ' ')
            .replace(Regex("(?<=[a-z])(?=[A-Z])"), " ")
        return spaced.split(' ')
            .filter { it.isNotEmpty() }
            .joinToString(" ") { word ->
                word.replaceFirstChar { it.uppercase() }
            }
            .ifEmpty { packageName }
    }

    fun formatSize(bytes: Long): String {
        if (bytes <= 0) return "-"
        val kb = bytes / 1024.0
        if (kb < 1024) return String.format(Locale.US, "%.0f KB", kb)
        val mb = kb / 1024.0
        if (mb < 1024) return String.format(Locale.US, "%.1f MB", mb)
        return String.format(Locale.US, "%.2f GB", mb / 1024.0)
    }
}
