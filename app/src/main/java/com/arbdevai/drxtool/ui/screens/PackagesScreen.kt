package com.arbdevai.drxtool.ui.screens

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.arbdevai.drxtool.data.AppPackage
import com.arbdevai.drxtool.data.BloatRisk
import com.arbdevai.drxtool.data.PackageRepository
import com.arbdevai.drxtool.ui.DebloatAction
import com.arbdevai.drxtool.ui.PackageFilter
import com.arbdevai.drxtool.ui.PackageViewModel
import com.arbdevai.drxtool.ui.components.AppIcon
import com.arbdevai.drxtool.ui.components.ConnectPrompt
import com.arbdevai.drxtool.ui.components.SkeletonBox
import com.arbdevai.drxtool.ui.components.StatusChip
import com.arbdevai.drxtool.ui.theme.Volt

/**
 * Satu lencana risiko yang langsung kelihatan di baris daftar, tanpa
 * harus mengetuk paketnya dulu. Paket di luar katalog tidak punya lencana
 * ini — cuma chip status (Sistem/Pengguna) yang tampil.
 */
@Composable
private fun RiskChip(pkg: AppPackage) {
    when {
        pkg.isProtected -> StatusChip("Jangan hapus")
        pkg.bloat?.risk == BloatRisk.CAUTION -> StatusChip("Hati-hati")
        pkg.bloat?.risk == BloatRisk.SAFE -> StatusChip("Aman dihapus", highlighted = true)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PackagesScreen(
    viewModel: PackageViewModel,
    showMessage: (String) -> Unit,
    onOpenConnect: () -> Unit
) {
    val loading by viewModel.loading.collectAsStateWithLifecycle()
    val packages by viewModel.packages.collectAsStateWithLifecycle()
    val query by viewModel.query.collectAsStateWithLifecycle()
    val filter by viewModel.filter.collectAsStateWithLifecycle()
    val busyPackage by viewModel.busyPackage.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()
    val needsConnection by viewModel.needsConnection.collectAsStateWithLifecycle()
    val remoteHost by viewModel.remoteHost.collectAsStateWithLifecycle()
    var sheetPackage by remember { mutableStateOf<AppPackage?>(null) }
    var confirmAction by remember { mutableStateOf<DebloatAction?>(null) }
    val list = if (loading) emptyList() else viewModel.filtered()

    LaunchedEffect(message) {
        if (message.isNotEmpty()) {
            showMessage(message)
            viewModel.clearMessage()
        }
    }

    val bloatList = packages.filter { it.isBloat }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .imePadding()
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                "Debloat",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.ExtraBold
            )
            Text(
                when {
                    remoteHost != null -> "Perangkat terhubung: $remoteHost"
                    packages.isNotEmpty() -> "${packages.size} paket di perangkat ini"
                    else -> "Daftar paket dari perangkat terhubung"
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        if (needsConnection && !loading) {
            ConnectPrompt(onOpenConnect = onOpenConnect)
            return@Column
        }

        if (loading) {
            SkeletonBox(modifier = Modifier.fillMaxWidth().height(120.dp))
        } else {
            // Jujur soal arti uninstall user 0: APK sistem tetap ada dan
            // bisa di-restore, jadi tidak ada janji "ruang dibebaskan".
            // Yang terhapus hanya data aplikasi untuk user ini.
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
                        "PAKET BLOAT",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF000000).copy(alpha = 0.7f)
                    )
                    Text(
                        bloatList.size.toString(),
                        style = MaterialTheme.typography.headlineLarge,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color(0xFF000000)
                    )
                    Text(
                        "paket bloat terdeteksi di perangkat ini",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        color = Color(0xFF000000)
                    )
                    Text(
                        "Uninstall hanya untuk user 0 — APK sistem tetap ada dan bisa di-restore.",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFF000000).copy(alpha = 0.7f)
                    )
                }
            }
        }

        OutlinedTextField(
            value = query,
            onValueChange = { viewModel.setQuery(it) },
            placeholder = { Text("Cari aplikasi atau paket") },
            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            shape = RoundedCornerShape(24.dp)
        )

        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            for (option in PackageFilter.entries) {
                FilterChip(
                    selected = filter == option,
                    onClick = { viewModel.setFilter(option) },
                    label = {
                        Text(
                            when (option) {
                                PackageFilter.ALL -> "Semua"
                                PackageFilter.SYSTEM -> "Sistem"
                                PackageFilter.USER -> "Pengguna"
                                PackageFilter.BLOAT -> "Bloat"
                                PackageFilter.DISABLED -> "Dinonaktifkan"
                                PackageFilter.UNINSTALLED -> "Di-uninstall"
                            }
                        )
                    },
                    shape = RoundedCornerShape(16.dp),
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = Volt,
                        selectedLabelColor = Color(0xFF000000)
                    )
                )
            }
        }

        Text(
            "${list.size} paket",
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        if (loading) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                repeat(6) {
                    SkeletonBox(modifier = Modifier.fillMaxWidth().height(64.dp))
                }
            }
        } else if (list.isEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "Tidak ada paket yang cocok. Coba ubah filter atau kata kunci.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (packages.isEmpty()) {
                    // Daftar benar-benar kosong (bukan cuma filter): muat
                    // ulang tidak lagi butuh keluar-masuk layar.
                    OutlinedButton(
                        onClick = { viewModel.load() },
                        shape = RoundedCornerShape(20.dp)
                    ) {
                        Text("Muat ulang daftar")
                    }
                }
            }
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                items(list, key = { it.packageName }) { pkg ->
                    Card(
                        onClick = { sheetPackage = pkg },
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
                            AppIcon(
                                packageName = pkg.packageName,
                                modifier = Modifier.size(44.dp)
                            )
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(start = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Text(
                                    pkg.label,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    pkg.packageName,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    RiskChip(pkg)
                                    if (pkg.isUninstalledUser0) {
                                        StatusChip("Di-uninstall")
                                    } else if (!pkg.isEnabled) {
                                        StatusChip("Dinonaktifkan")
                                    } else if (pkg.isSystem) {
                                        StatusChip("Sistem")
                                    }
                                }
                                Text(
                                    buildString {
                                        if (pkg.versionName.isNotEmpty()) append("v${pkg.versionName} • ")
                                        append(PackageRepository.formatSize(pkg.apkSizeBytes))
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                pkg.bloat?.let { bloat ->
                                    Text(
                                        "${bloat.category}: ${bloat.note}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            if (busyPackage == pkg.packageName) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    color = Volt,
                                    strokeWidth = 2.dp
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    val pkg = sheetPackage
    if (pkg != null) {
        ModalBottomSheet(
            onDismissRequest = { sheetPackage = null },
            sheetState = rememberModalBottomSheetState(),
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    AppIcon(packageName = pkg.packageName, modifier = Modifier.size(48.dp))
                    Column(modifier = Modifier.padding(start = 10.dp)) {
                        Text(
                            pkg.label,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Text(
                            pkg.packageName,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    RiskChip(pkg)
                    if (pkg.isUninstalledUser0) StatusChip("Di-uninstall")
                    else if (!pkg.isEnabled) StatusChip("Dinonaktifkan")
                    else if (pkg.isSystem) StatusChip("Sistem")
                }
                Text(
                    if (pkg.isProtected) {
                        "Paket sistem kritis. Uninstall dan disable diblokir agar perangkat tetap bisa boot."
                    } else if (pkg.isUninstalledUser0) {
                        "Paket ini sudah di-uninstall untuk user 0. Restore akan mengembalikannya."
                    } else if (pkg.bloat?.risk == BloatRisk.CAUTION) {
                        "Hati-hati: aplikasi ini mungkin dipakai fitur lain. Uninstall hanya untuk user 0 — APK sistem tetap ada dan bisa di-restore. Yang terhapus hanya data aplikasi untuk user ini."
                    } else {
                        "Uninstall hanya untuk user 0 — APK sistem tetap ada dan bisa di-restore. Yang terhapus hanya data aplikasi untuk user ini."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (pkg.isUninstalledUser0) {
                    Button(
                        onClick = {
                            viewModel.runAction(pkg, DebloatAction.RESTORE)
                            sheetPackage = null
                        },
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                        shape = RoundedCornerShape(24.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Volt,
                            contentColor = Color(0xFF000000)
                        )
                    ) { Text("Restore", fontWeight = FontWeight.Bold) }
                } else if (!pkg.isEnabled) {
                    Button(
                        onClick = {
                            viewModel.runAction(pkg, DebloatAction.ENABLE)
                            sheetPackage = null
                        },
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                        shape = RoundedCornerShape(24.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Volt,
                            contentColor = Color(0xFF000000)
                        )
                    ) { Text("Enable", fontWeight = FontWeight.Bold) }
                } else if (!pkg.isProtected) {
                    Button(
                        onClick = { confirmAction = DebloatAction.UNINSTALL },
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                        shape = RoundedCornerShape(24.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Volt,
                            contentColor = Color(0xFF000000)
                        )
                    ) { Text("Uninstall", fontWeight = FontWeight.Bold) }
                    OutlinedButton(
                        onClick = { confirmAction = DebloatAction.DISABLE },
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                        shape = RoundedCornerShape(24.dp)
                    ) { Text("Disable") }
                }
                TextButton(
                    onClick = { sheetPackage = null },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Tutup") }
            }
        }
    }

    val action = confirmAction
    if (pkg != null && action != null) {
        val actionLabel = if (action == DebloatAction.UNINSTALL) "Uninstall" else "Disable"
        AlertDialog(
            onDismissRequest = { confirmAction = null },
            title = { Text("Konfirmasi $actionLabel") },
            text = { Text("$actionLabel ${pkg.label} (${pkg.packageName})? Aksi ini butuh koneksi ADB aktif.") },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.runAction(pkg, action)
                    confirmAction = null
                    sheetPackage = null
                }) { Text("Ya, lanjutkan") }
            },
            dismissButton = {
                TextButton(onClick = { confirmAction = null }) { Text("Batal") }
            }
        )
    }
}
