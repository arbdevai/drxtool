package com.arbdevai.drxtool.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.arbdevai.drxtool.data.DISPLAY_ONLY_KINDS
import com.arbdevai.drxtool.data.JunkKind
import com.arbdevai.drxtool.data.PackageRepository
import com.arbdevai.drxtool.ui.DiskViewModel
import com.arbdevai.drxtool.ui.components.ConnectPrompt
import com.arbdevai.drxtool.ui.components.SkeletonBox
import com.arbdevai.drxtool.ui.components.StatusChip
import com.arbdevai.drxtool.ui.theme.Volt

@Composable
fun DiskAnalyzerScreen(
    viewModel: DiskViewModel,
    showMessage: (String) -> Unit,
    onOpenConnect: () -> Unit
) {
    val scanning by viewModel.scanning.collectAsStateWithLifecycle()
    val scanStage by viewModel.scanStage.collectAsStateWithLifecycle()
    val result by viewModel.result.collectAsStateWithLifecycle()
    val selectedPaths by viewModel.selectedPaths.collectAsStateWithLifecycle()
    val cleaning by viewModel.cleaning.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()
    val needsConnection by viewModel.needsConnection.collectAsStateWithLifecycle()
    val deepScanning by viewModel.deepScanning.collectAsStateWithLifecycle()
    val deepResult by viewModel.deepResult.collectAsStateWithLifecycle()
    val trimming by viewModel.trimming.collectAsStateWithLifecycle()
    var showAllKinds by remember { mutableStateOf(setOf<JunkKind>()) }
    var confirmClean by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        viewModel.scanIfNeeded()
    }
    LaunchedEffect(message) {
        if (message.isNotEmpty()) {
            showMessage(message)
            viewModel.clearMessage()
        }
    }

    val selectedItems = viewModel.selectedItems()
    val selectedBytes = viewModel.selectedBytes()

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    "Disk Analyzer",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.ExtraBold
                )
                Text(
                    "Sampah & file besar di penyimpanan",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        if (needsConnection && !scanning) {
            item { ConnectPrompt(onOpenConnect = onOpenConnect) }
            return@LazyColumn
        }

        val scanResult = result
        if (scanning && scanResult == null) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            color = Volt,
                            strokeWidth = 2.dp
                        )
                        Text(
                            if (scanStage.isNotEmpty()) scanStage else "Memindai…",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    SkeletonBox(modifier = Modifier.fillMaxWidth().height(120.dp))
                }
            }
            return@LazyColumn
        }

        if (scanResult != null) {
            val storage = scanResult.storage
            if (storage != null && storage.totalBytes > 0) {
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainer
                        )
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                "Penyimpanan",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                "Terpakai ${PackageRepository.formatSize(storage.usedBytes)} " +
                                    "dari ${PackageRepository.formatSize(storage.totalBytes)} " +
                                    "• Sisa ${PackageRepository.formatSize(storage.freeBytes)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            LinearProgressIndicator(
                                progress = { storage.usedBytes.toFloat() / storage.totalBytes.toFloat() },
                                modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)),
                                color = Volt,
                                trackColor = MaterialTheme.colorScheme.surfaceContainerHigh
                            )
                        }
                    }
                }
            }

            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(containerColor = Volt)
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            "SAMPAH TERDETEKSI",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF000000).copy(alpha = 0.7f)
                        )
                        Text(
                            PackageRepository.formatSize(scanResult.totalJunkBytes),
                            style = MaterialTheme.typography.headlineLarge,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color(0xFF000000)
                        )
                        Text(
                            "${scanResult.totalItems} item sampah di penyimpanan",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            color = Color(0xFF000000)
                        )
                        Text(
                            "/data/data tidak bisa dipindai — shell tidak punya izin baca data privat aplikasi lain.",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFF000000).copy(alpha = 0.7f)
                        )
                    }
                }
            }

            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { viewModel.scan() },
                        enabled = !scanning && !deepScanning,
                        shape = RoundedCornerShape(20.dp)
                    ) {
                        Text("Pindai ulang")
                    }
                    OutlinedButton(
                        onClick = { viewModel.deepScan() },
                        enabled = !scanning && !deepScanning,
                        shape = RoundedCornerShape(20.dp)
                    ) {
                        Text("Deep Scan")
                    }
                }
            }

            if (deepScanning) {
                item {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            color = Volt,
                            strokeWidth = 2.dp
                        )
                        Text(
                            if (scanStage.isNotEmpty()) scanStage else "Deep Scan…",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            val deep = deepResult
            if (deep != null) {
                if (deep.folderBreakdown.isNotEmpty()) {
                    item {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(20.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surfaceContainer
                            )
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    "Folder penyimpanan",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    "Peta isi /sdcard, urut terbesar. Ini info saja — " +
                                        "hapus manual lewat file manager kalau perlu.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                for ((path, size) in deep.folderBreakdown) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            path.substringAfterLast("/"),
                                            style = MaterialTheme.typography.bodySmall,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Text(
                                            PackageRepository.formatSize(size),
                                            style = MaterialTheme.typography.bodySmall,
                                            fontWeight = FontWeight.Bold,
                                            color = Volt
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainer
                        )
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                "Sistem (/data)",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            if (deep.systemDirs.isEmpty()) {
                                Text(
                                    "Tidak ada folder /data yang bisa dibaca dari shell.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            for ((path, size) in deep.systemDirs) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        path,
                                        style = MaterialTheme.typography.bodySmall,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Text(
                                        PackageRepository.formatSize(size),
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.Bold,
                                        color = Volt
                                    )
                                }
                            }
                            if (deep.unreadableSystemDirs.isNotEmpty()) {
                                Text(
                                    "Tidak bisa dibaca tanpa root: " +
                                        deep.unreadableSystemDirs.joinToString(", "),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (deep.otherUsers.isNotEmpty()) {
                                Text(
                                    "Profil lain terdeteksi: " +
                                        deep.otherUsers.joinToString(", ") +
                                        " — penyimpanannya tidak terlihat dari profil utama " +
                                        "(Secure Folder / Second Space / profil kerja).",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                item {
                    Button(
                        onClick = { viewModel.trimCaches() },
                        enabled = !trimming && !scanning && !deepScanning,
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                        shape = RoundedCornerShape(24.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Volt,
                            contentColor = Color(0xFF000000)
                        )
                    ) {
                        Text(
                            if (trimming) "Membersihkan cache sistem…"
                            else "Bersihkan cache sistem",
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            if (scanResult.totalItems == 0) {
                item {
                    Text(
                        "Penyimpanan bersih — tidak ada sampah yang ditemukan.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            for (category in scanResult.categories) {
                val allSelected = category.items.all { it.path in selectedPaths }
                val showAll = category.kind in showAllKinds
                val visibleItems = if (showAll) category.items else category.items.take(5)
                // Kategori info saja (data aplikasi terbesar, media &
                // unduhan): bukan sampah, jadi tidak ada checkbox pilih
                // semua — barisnya juga tanpa checkbox (lihat di bawah).
                val isDisplayOnly = category.kind in DISPLAY_ONLY_KINDS

                item {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        if (!isDisplayOnly) {
                            Checkbox(
                                checked = allSelected,
                                onCheckedChange = { viewModel.toggleCategory(category.kind) },
                                colors = CheckboxDefaults.colors(checkedColor = Volt)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                category.title,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                "${category.items.size} item • ${PackageRepository.formatSize(category.totalBytes)}" +
                                    if (isDisplayOnly) " • hanya info" else "",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                items(visibleItems, key = { it.path }) { junk ->
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainer
                        )
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            // Item info saja tidak bisa dipilih — tidak ada
                            // checkbox, jadi tidak ada jalan ke clean().
                            if (junk.kind !in DISPLAY_ONLY_KINDS) {
                                Checkbox(
                                    checked = junk.path in selectedPaths,
                                    onCheckedChange = { viewModel.toggleSelect(junk) },
                                    colors = CheckboxDefaults.colors(checkedColor = Volt)
                                )
                            }
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(start = 6.dp),
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Text(
                                    junk.label,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    junk.detail,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                // "Hati-hati" hanya untuk sampah yang bisa
                                // dihapus tapi berisiko; item info saja
                                // sudah dijelaskan lewat catatan di bawah.
                                if (!junk.safeToDelete && junk.kind !in DISPLAY_ONLY_KINDS) {
                                    StatusChip("Hati-hati")
                                }
                                if (junk.note.isNotEmpty()) {
                                    Text(
                                        junk.note,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Text(
                                PackageRepository.formatSize(junk.sizeBytes),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = Volt
                            )
                        }
                    }
                }

                if (category.items.size > 5) {
                    item {
                        TextButton(
                            onClick = {
                                showAllKinds = if (showAll) {
                                    showAllKinds - category.kind
                                } else {
                                    showAllKinds + category.kind
                                }
                            }
                        ) {
                            Text(
                                if (showAll) "Sembunyikan"
                                else "Lihat semua (${category.items.size})"
                            )
                        }
                    }
                }
            }

            if (selectedItems.isNotEmpty()) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { confirmClean = true },
                            enabled = !cleaning,
                            modifier = Modifier.fillMaxWidth().height(48.dp),
                            shape = RoundedCornerShape(24.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Volt,
                                contentColor = Color(0xFF000000)
                            )
                        ) {
                            Text(
                                if (cleaning) "Membersihkan…"
                                else "Hapus yang dipilih (${selectedItems.size} • ${PackageRepository.formatSize(selectedBytes)})",
                                fontWeight = FontWeight.Bold
                            )
                        }
                        TextButton(
                            onClick = { viewModel.clearSelection() },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Batalkan pilihan")
                        }
                    }
                }
            }
        }
    }

    if (confirmClean) {
        AlertDialog(
            onDismissRequest = { confirmClean = false },
            title = { Text("Hapus ${selectedItems.size} item?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        "Total ${PackageRepository.formatSize(selectedBytes)} akan dihapus " +
                            "dari penyimpanan. Tindakan ini tidak bisa dibatalkan.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    for (item in selectedItems.take(5)) {
                        Text(
                            "• ${item.label} (${PackageRepository.formatSize(item.sizeBytes)})",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (selectedItems.size > 5) {
                        Text(
                            "…dan ${selectedItems.size - 5} item lainnya",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmClean = false
                    viewModel.cleanSelected()
                }) { Text("Ya, hapus") }
            },
            dismissButton = {
                TextButton(onClick = { confirmClean = false }) { Text("Batal") }
            }
        )
    }
}
