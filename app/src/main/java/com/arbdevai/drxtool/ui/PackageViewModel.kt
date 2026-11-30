package com.arbdevai.drxtool.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.arbdevai.drxtool.DrxContainer
import com.arbdevai.drxtool.adb.AdbStatus
import com.arbdevai.drxtool.data.AppPackage
import com.arbdevai.drxtool.data.HistoryEntry
import com.arbdevai.drxtool.data.PackageRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

enum class PackageFilter { ALL, SYSTEM, USER, BLOAT, DISABLED, UNINSTALLED }

enum class DebloatAction { UNINSTALL, DISABLE, ENABLE, RESTORE }

class PackageViewModel(application: Application) : AndroidViewModel(application) {
    private val adb = DrxContainer.adb
    private val history = DrxContainer.history
    private val pm = application.packageManager

    private val _loading = MutableStateFlow(true)
    val loading: StateFlow<Boolean> = _loading.asStateFlow()
    private val _packages = MutableStateFlow<List<AppPackage>>(emptyList())
    val packages: StateFlow<List<AppPackage>> = _packages.asStateFlow()
    private val _query = MutableStateFlow("")
    val query: StateFlow<String> = _query.asStateFlow()
    // Default Bloat: halaman Debloat langsung menampilkan yang penting
    // (paket bloat terdeteksi), "Semua" tinggal satu ketukan.
    private val _filter = MutableStateFlow(PackageFilter.BLOAT)
    val filter: StateFlow<PackageFilter> = _filter.asStateFlow()
    private val _busyPackage = MutableStateFlow<String?>(null)
    val busyPackage: StateFlow<String?> = _busyPackage.asStateFlow()
    private val _message = MutableStateFlow("")
    val message: StateFlow<String> = _message.asStateFlow()
    /** True kalau daftar paket belum bisa dimuat karena belum ada koneksi ADB. */
    private val _needsConnection = MutableStateFlow(false)
    val needsConnection: StateFlow<Boolean> = _needsConnection.asStateFlow()
    /** Host perangkat yang daftar paketnya sedang ditampilkan (null = perangkat ini). */
    private val _remoteHost = MutableStateFlow<String?>(null)
    val remoteHost: StateFlow<String?> = _remoteHost.asStateFlow()

    init {
        load()
        // Muat ulang otomatis saat koneksi ADB berubah: connect ke perangkat
        // lain harus langsung mengganti daftar paket, disconnect mengosongkannya.
        viewModelScope.launch {
            adb.status.collect { status ->
                when (status) {
                    AdbStatus.Connected -> load()
                    AdbStatus.Disconnected -> {
                        _packages.value = emptyList()
                        _needsConnection.value = true
                        _remoteHost.value = null
                    }
                    else -> {}
                }
            }
        }
    }

    fun setQuery(value: String) {
        _query.value = value
    }

    fun setFilter(value: PackageFilter) {
        _filter.value = value
    }

    fun clearMessage() {
        _message.value = ""
    }

    fun load() {
        viewModelScope.launch {
            _loading.value = true
            try {
                if (!adb.isConnected()) {
                    // Sumber kebenaran adalah perangkat yang terhubung via ADB.
                    // Tanpa koneksi, tidak ada daftar paket yang ditampilkan.
                    _packages.value = emptyList()
                    _needsConnection.value = true
                    _remoteHost.value = null
                } else {
                    _needsConnection.value = false
                    if (adb.isLoopbackConnection()) {
                        // Perangkat yang terhubung adalah perangkat ini sendiri:
                        // label + versi dari PackageManager lokal, set
                        // uninstalled-user-0 beserta path APK-nya dari ADB.
                        // Flag sistem paket yang di-uninstall dibaca dari
                        // `pm list packages -s` (akurat); kalau gagal,
                        // fallback ke tebakan dari path APK.
                        _remoteHost.value = null
                        val uninstalledDetails = adb.listUninstalledUser0Details()
                        val systemPackages = try {
                            adb.listSystemPackages()
                        } catch (e: Exception) {
                            com.arbdevai.drxtool.adb.DrxLogger.w(
                                "Debloat",
                                "pm list packages -s gagal, fallback ke path APK: ${e.message}"
                            )
                            null
                        }
                        _packages.value = PackageRepository.load(
                            pm,
                            uninstalledDetails.keys,
                            uninstalledDetails,
                            systemPackages
                        )
                    } else {
                        // Perangkat lain: semua data dari shell ADB perangkat itu.
                        _remoteHost.value = adb.connectedHost
                        _packages.value = adb.listPackagesRemote().map { remote ->
                            val bloat = com.arbdevai.drxtool.data.BloatCatalog.infoFor(remote.packageName)
                            AppPackage(
                                packageName = remote.packageName,
                                label = bloat?.note
                                    ?: PackageRepository.prettyLabel(remote.packageName),
                                versionName = "",
                                isSystem = remote.isSystem,
                                isEnabled = remote.isEnabled,
                                apkSizeBytes = remote.apkSizeBytes,
                                isUninstalledUser0 = remote.isUninstalledUser0,
                                bloat = bloat
                            )
                        }.sortedBy { it.label.lowercase() }
                    }
                }
            } catch (e: Exception) {
                _message.value = "Gagal memuat paket: ${e.message}"
                com.arbdevai.drxtool.adb.DrxLogger.e("Debloat", "Gagal memuat paket: ${e.message}")
            }
            _loading.value = false
        }
    }

    fun filtered(): List<AppPackage> {
        val q = _query.value.trim().lowercase()
        return _packages.value.filter { pkg ->
            val matchesQuery = q.isEmpty() ||
                pkg.label.lowercase().contains(q) ||
                pkg.packageName.lowercase().contains(q)
            val matchesFilter = when (_filter.value) {
                PackageFilter.ALL -> true
                PackageFilter.SYSTEM -> pkg.isSystem
                PackageFilter.USER -> !pkg.isSystem
                PackageFilter.BLOAT -> pkg.isBloat
                PackageFilter.DISABLED -> !pkg.isEnabled && !pkg.isUninstalledUser0
                PackageFilter.UNINSTALLED -> pkg.isUninstalledUser0
            }
            matchesQuery && matchesFilter
        }
    }

    fun runAction(pkg: AppPackage, action: DebloatAction) {
        viewModelScope.launch {
            // DO_NOT_REMOVE ditegakkan di lapisan ViewModel juga, bukan cuma
            // di UI: Terminal tetap shell mentah (by design), tapi aksi dari
            // layar Debloat untuk paket kritis tidak pernah sampai ke ADB.
            if (pkg.isProtected &&
                (action == DebloatAction.UNINSTALL || action == DebloatAction.DISABLE)
            ) {
                _message.value = "${pkg.label} adalah paket sistem kritis, aksi diblokir."
                return@launch
            }
            _busyPackage.value = pkg.packageName
            val actionLabel = when (action) {
                DebloatAction.UNINSTALL -> "uninstall --user 0"
                DebloatAction.DISABLE -> "disable-user"
                DebloatAction.ENABLE -> "enable"
                DebloatAction.RESTORE -> "install-existing"
            }
            val result = when (action) {
                DebloatAction.UNINSTALL -> adb.uninstallUser0(pkg.packageName)
                DebloatAction.DISABLE -> adb.disableUser0(pkg.packageName)
                DebloatAction.ENABLE -> adb.enable(pkg.packageName)
                DebloatAction.RESTORE -> adb.restore(pkg.packageName)
            }
            _message.value = if (result.success) {
                "$actionLabel ${pkg.packageName}: berhasil."
            } else {
                "$actionLabel ${pkg.packageName}: gagal. ${friendlyError(action, result.output)}"
            }
            if (result.success) {
                com.arbdevai.drxtool.adb.DrxLogger.i("Debloat", "$actionLabel ${pkg.packageName}: berhasil.")
                // Update baris itu saja secara lokal — jangan reload seluruh
                // daftar (4 perintah pm + ukur ukuran per 50 paket, lama).
                // Status baru sudah pasti dari aksi yang baru berhasil.
                _packages.value = _packages.value.map { p ->
                    if (p.packageName != pkg.packageName) p else when (action) {
                        DebloatAction.UNINSTALL -> p.copy(isUninstalledUser0 = true)
                        DebloatAction.DISABLE -> p.copy(isEnabled = false)
                        DebloatAction.ENABLE -> p.copy(isEnabled = true)
                        DebloatAction.RESTORE -> p.copy(isUninstalledUser0 = false, isEnabled = true)
                    }
                }
            } else {
                com.arbdevai.drxtool.adb.DrxLogger.e("Debloat", "$actionLabel ${pkg.packageName}: gagal. ${result.output.take(300)}")
                // Gagal: status di perangkat belum pasti, sinkron ulang.
                load()
            }
            history.add(
                HistoryEntry(
                    packageName = pkg.packageName,
                    label = pkg.label,
                    action = actionLabel,
                    success = result.success,
                    output = result.output.take(500)
                )
            )
            _busyPackage.value = null
        }
    }

    /** Terjemahkan error mentah shell ke bahasa yang dimengerti user.
     *  install-existing hanya bekerja kalau paket masih ada sebagai
     *  "uninstalled for user 0" — kalau sudah tidak ada di sistem, pesannya
     *  begitu, bukan teks exception Java. */
    private fun friendlyError(action: DebloatAction, output: String): String {
        if (action == DebloatAction.RESTORE && "NameNotFoundException" in output) {
            return "Paket sudah tidak ada di sistem, tidak bisa di-restore."
        }
        return output.take(300)
    }
}
