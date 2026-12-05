package com.arbdevai.drxtool.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.arbdevai.drxtool.DrxContainer
import com.arbdevai.drxtool.adb.DiskAnalyzer
import com.arbdevai.drxtool.data.DISPLAY_ONLY_KINDS
import com.arbdevai.drxtool.data.DeepScanResult
import com.arbdevai.drxtool.data.DiskScanResult
import com.arbdevai.drxtool.data.HistoryEntry
import com.arbdevai.drxtool.data.JunkItem
import com.arbdevai.drxtool.data.JunkKind
import com.arbdevai.drxtool.data.PackageRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class DiskViewModel(application: Application) : AndroidViewModel(application) {
    private val adb = DrxContainer.adb
    private val history = DrxContainer.history
    private val analyzer = DiskAnalyzer(adb)

    private val _scanning = MutableStateFlow(false)
    val scanning: StateFlow<Boolean> = _scanning.asStateFlow()
    private val _scanStage = MutableStateFlow("")
    val scanStage: StateFlow<String> = _scanStage.asStateFlow()
    private val _result = MutableStateFlow<DiskScanResult?>(null)
    val result: StateFlow<DiskScanResult?> = _result.asStateFlow()
    private val _selectedPaths = MutableStateFlow<Set<String>>(emptySet())
    val selectedPaths: StateFlow<Set<String>> = _selectedPaths.asStateFlow()
    private val _cleaning = MutableStateFlow(false)
    val cleaning: StateFlow<Boolean> = _cleaning.asStateFlow()
    private val _message = MutableStateFlow("")
    val message: StateFlow<String> = _message.asStateFlow()
    /** True kalau pemindaian belum bisa jalan karena belum ada koneksi ADB. */
    private val _needsConnection = MutableStateFlow(false)
    val needsConnection: StateFlow<Boolean> = _needsConnection.asStateFlow()
    private val _deepScanning = MutableStateFlow(false)
    val deepScanning: StateFlow<Boolean> = _deepScanning.asStateFlow()
    private val _deepResult = MutableStateFlow<DeepScanResult?>(null)
    val deepResult: StateFlow<DeepScanResult?> = _deepResult.asStateFlow()
    private val _trimming = MutableStateFlow(false)
    val trimming: StateFlow<Boolean> = _trimming.asStateFlow()

    /** Pindai kalau belum pernah ada hasil dan tidak sedang memindai. */
    fun scanIfNeeded() {
        if (_result.value == null && !_scanning.value) scan()
    }

    fun scan() {
        viewModelScope.launch {
            if (!adb.isConnected()) {
                _needsConnection.value = true
                return@launch
            }
            _needsConnection.value = false
            _scanning.value = true
            try {
                val result = analyzer.scan { stage -> _scanStage.value = stage }
                _result.value = result
                // Default centang hanya yang aman dan jelas sampah.
                _selectedPaths.value = result.categories
                    .flatMap { it.items }
                    .filter { it.selectedByDefault }
                    .map { it.path }
                    .toSet()
                if (result.totalItems == 0) {
                    _message.value = "Tidak ada sampah yang ditemukan."
                }
            } catch (e: Exception) {
                _message.value = "Gagal memindai: ${e.message}"
                com.arbdevai.drxtool.adb.DrxLogger.e("Disk", "Gagal memindai: ${e.message}")
            }
            _scanning.value = false
            _scanStage.value = ""
        }
    }

    /** Deep Scan: peta penuh /sdcard + sampah tersembunyi + diagnosis
     *  /data. Kalau scan biasa belum pernah jalan, jalankan dulu supaya
     *  kategori sampah tersembunyi bisa digabung ke hasil yang sama. */
    fun deepScan() {
        viewModelScope.launch {
            if (!adb.isConnected()) {
                _needsConnection.value = true
                return@launch
            }
            _needsConnection.value = false
            _deepScanning.value = true
            try {
                if (_result.value == null) {
                    val result = analyzer.scan { stage -> _scanStage.value = stage }
                    _result.value = result
                    _selectedPaths.value = result.categories
                        .flatMap { it.items }
                        .filter { it.selectedByDefault }
                        .map { it.path }
                        .toSet()
                }
                val deep = analyzer.deepScan { stage -> _scanStage.value = stage }
                _deepResult.value = deep
                // Gabung kategori sampah tersembunyi ke hasil scan.
                val current = _result.value
                if (current != null && deep.hiddenJunk.isNotEmpty()) {
                    val merged = current.copy(
                        categories = current.categories + deep.hiddenJunk
                    )
                    _result.value = merged
                    val newDefaults = deep.hiddenJunk
                        .flatMap { it.items }
                        .filter { it.selectedByDefault }
                        .map { it.path }
                    _selectedPaths.value = _selectedPaths.value + newDefaults
                }
                _message.value = "Deep Scan selesai."
            } catch (e: Exception) {
                _message.value = "Deep Scan gagal: ${e.message}"
                com.arbdevai.drxtool.adb.DrxLogger.e("Disk", "Deep Scan gagal: ${e.message}")
            }
            _deepScanning.value = false
            _scanStage.value = ""
        }
    }

    /** Bersihkan cache internal semua aplikasi (`pm trim-caches`),
     *  lalu pindai ulang supaya angka langsung terbarui. */
    fun trimCaches() {
        viewModelScope.launch {
            if (!adb.isConnected()) {
                _needsConnection.value = true
                return@launch
            }
            _trimming.value = true
            try {
                val freed = analyzer.trimCaches()
                _message.value = if (freed == null) {
                    "Gagal membersihkan cache sistem."
                } else if (freed <= 0) {
                    "Cache sistem sudah bersih — tidak ada yang bisa dibebaskan."
                } else {
                    "Cache sistem dibersihkan: ${PackageRepository.formatSize(freed)} dibebaskan."
                }
            } catch (e: Exception) {
                _message.value = "Gagal membersihkan cache sistem: ${e.message}"
            }
            _trimming.value = false
            scan()
        }
    }

    fun toggleSelect(item: JunkItem) {
        // Kategori info saja tidak bisa dipilih — lapis pertahanan kedua
        // (lapis pertama: layar tidak menampilkan checkbox untuknya).
        // Tanpa ini, data aplikasi terbesar bisa ikut terhapus lewat
        // clean(), karena isSafeToDelete meloloskan path Android/data.
        if (item.kind in DISPLAY_ONLY_KINDS) return
        val current = _selectedPaths.value.toMutableSet()
        if (item.path in current) current.remove(item.path) else current.add(item.path)
        _selectedPaths.value = current
    }

    fun toggleCategory(kind: JunkKind) {
        if (kind in DISPLAY_ONLY_KINDS) return
        val items = _result.value?.categories
            ?.firstOrNull { it.kind == kind }?.items ?: return
        val paths = items.map { it.path }.toSet()
        val current = _selectedPaths.value.toMutableSet()
        if (paths.all { it in current }) current.removeAll(paths) else current.addAll(paths)
        _selectedPaths.value = current
    }

    fun clearSelection() {
        _selectedPaths.value = emptySet()
    }

    fun clearMessage() {
        _message.value = ""
    }

    /** Item yang sedang dipilih (path yang sama di dua kategori dihitung
     *  sekali — mis. satu APK besar yang muncul di "File besar" dan
     *  "File APK"). */
    fun selectedItems(): List<JunkItem> {
        val selected = _selectedPaths.value
        val seen = mutableSetOf<String>()
        return _result.value?.categories
            ?.flatMap { it.items }
            ?.filter { it.path in selected && seen.add(it.path) }
            ?: emptyList()
    }

    fun selectedBytes(): Long = selectedItems().sumOf { it.sizeBytes }

    /** Hapus item yang dipilih (sudah dikonfirmasi di UI), catat ke
     *  riwayat, lalu pindai ulang supaya angka langsung terbarui. */
    fun cleanSelected() {
        viewModelScope.launch {
            val items = selectedItems()
            if (items.isEmpty()) return@launch
            _cleaning.value = true
            try {
                val result = analyzer.clean(items.map { it.path })
                val deletedItems = items.filter { it.path in result.deletedPaths }
                for (item in deletedItems) {
                    history.add(
                        HistoryEntry(
                            packageName = item.path,
                            label = item.label,
                            action = "hapus sampah",
                            success = true,
                            output = "Dihapus: ${item.path}"
                        )
                    )
                }
                val freed = deletedItems.sumOf { it.sizeBytes }
                _message.value = if (result.failedPaths.isEmpty()) {
                    "Dibersihkan ${deletedItems.size} item (${PackageRepository.formatSize(freed)})."
                } else {
                    "Dibersihkan ${deletedItems.size} item, ${result.failedPaths.size} gagal."
                }
                if (result.failedPaths.isNotEmpty()) {
                    com.arbdevai.drxtool.adb.DrxLogger.w(
                        "Disk",
                        "Gagal hapus: ${result.failedPaths.joinToString()}"
                    )
                }
            } catch (e: Exception) {
                _message.value = "Gagal membersihkan: ${e.message}"
            }
            _cleaning.value = false
            scan()
        }
    }
}
