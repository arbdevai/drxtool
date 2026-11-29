package com.arbdevai.drxtool.data

import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Build
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object PackageRepository {
    suspend fun load(
        pm: PackageManager,
        uninstalledUser0: Set<String> = emptySet()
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
        // tambahkan dari daftar ADB agar bisa di-restore.
        for (pkg in uninstalledUser0) {
            if (pkg !in installedNames) {
                result.add(
                    AppPackage(
                        packageName = pkg,
                        label = pkg,
                        versionName = "",
                        isSystem = true,
                        isEnabled = false,
                        apkSizeBytes = 0L,
                        isUninstalledUser0 = true,
                        bloat = BloatCatalog.infoFor(pkg)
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
        if (kb < 1024) return "%.0f KB".format(kb)
        val mb = kb / 1024.0
        if (mb < 1024) return "%.1f MB".format(mb)
        return "%.2f GB".format(mb / 1024.0)
    }
}
