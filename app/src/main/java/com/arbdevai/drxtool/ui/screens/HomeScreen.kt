package com.arbdevai.drxtool.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.window.Dialog
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Article
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.arbdevai.drxtool.adb.AdbStatus
import com.arbdevai.drxtool.ui.AdbViewModel
import com.arbdevai.drxtool.ui.DeviceViewModel
import com.arbdevai.drxtool.ui.DrxScreen
import com.arbdevai.drxtool.ui.PackageViewModel
import com.arbdevai.drxtool.ui.UpdateViewModel
import com.arbdevai.drxtool.ui.components.InstallPermissionDialog
import com.arbdevai.drxtool.ui.components.NotificationPermissionDialog
import com.arbdevai.drxtool.ui.components.UpdateButton
import com.arbdevai.drxtool.ui.components.UpdateCard
import com.arbdevai.drxtool.ui.components.adbLimitForBrandName
import com.arbdevai.drxtool.ui.theme.Volt
import java.io.File

@Composable
private fun MenuCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer
        )
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(Volt),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    icon,
                    contentDescription = null,
                    tint = Color(0xFF000000),
                    modifier = Modifier.size(20.dp)
                )
            }
            Text(
                title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
fun HomeScreen(onNavigate: (DrxScreen) -> Unit) {
    val adbViewModel: AdbViewModel = viewModel()
    val packageViewModel: PackageViewModel = viewModel()
    val deviceViewModel: DeviceViewModel = viewModel()
    val updateViewModel: UpdateViewModel = viewModel()

    val status by adbViewModel.status.collectAsStateWithLifecycle()
    val packages by packageViewModel.packages.collectAsStateWithLifecycle()
    val deviceInfo by deviceViewModel.info.collectAsStateWithLifecycle()
    val deviceLoading by deviceViewModel.loading.collectAsStateWithLifecycle()
    val updateState by updateViewModel.state.collectAsStateWithLifecycle()

    val context = LocalContext.current
    val connected = status == AdbStatus.Connected
    val bloatCount = packages.count { it.isBloat }

    var showNotifPermissionDialog by rememberSaveable { mutableStateOf(false) }
    var showInstallPermissionDialog by rememberSaveable { mutableStateOf(false) }
    var showUpdateDialog by rememberSaveable { mutableStateOf(false) }
    var pendingApkToInstall by remember { mutableStateOf<File?>(null) }

    val notifPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { _ -> }

    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                showNotifPermissionDialog = true
            }
        }
    }

    if (showNotifPermissionDialog) {
        NotificationPermissionDialog(
            onConfirm = {
                showNotifPermissionDialog = false
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            },
            onDismiss = { showNotifPermissionDialog = false }
        )
    }

    if (showInstallPermissionDialog) {
        InstallPermissionDialog(
            onOpenSettings = {
                showInstallPermissionDialog = false
                updateViewModel.openInstallPermissionSettings()
            },
            onDismiss = { showInstallPermissionDialog = false }
        )
    }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        val apk = pendingApkToInstall
        if (apk != null && updateViewModel.canRequestPackageInstalls()) {
            pendingApkToInstall = null
            updateViewModel.triggerInstall(apk)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Volt),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    ">_",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.ExtraBold,
                    color = Color(0xFF000000)
                )
            }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 10.dp)
            ) {
                Text(
                    "DrxTool",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.ExtraBold
                )
                Text(
                    "DROID EXECUTION TOOL",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = Volt
                )
            }
            // Updater cukup tombol kecil di pojok kanan atas — kartu
            // lengkapnya muncul sebagai dialog saat diketuk.
            UpdateButton(
                state = updateState,
                onClick = { showUpdateDialog = true }
            )
        }

        if (showUpdateDialog) {
            Dialog(onDismissRequest = { showUpdateDialog = false }) {
                Card(
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainer
                    )
                ) {
                    Column(
                        modifier = Modifier
                            .verticalScroll(rememberScrollState())
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            "Pembaruan",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.ExtraBold
                        )
                        UpdateCard(
                            state = updateState,
                            onCheck = { updateViewModel.checkForUpdates() },
                            onDownload = { url, size -> updateViewModel.downloadUpdate(url, size) },
                            onInstall = { apkFile ->
                                if (!updateViewModel.canRequestPackageInstalls()) {
                                    pendingApkToInstall = apkFile
                                    showInstallPermissionDialog = true
                                } else {
                                    updateViewModel.triggerInstall(apkFile)
                                }
                            },
                            onDismissResult = { updateViewModel.resetState() }
                        )
                        TextButton(
                            onClick = { showUpdateDialog = false },
                            modifier = Modifier.align(Alignment.End)
                        ) {
                            Text("Tutup")
                        }
                    }
                }
            }
        }

        // Info perangkat langsung di Home, di bawah top app bar.
        // Dulu ini halaman sendiri (menu Perangkat) yang loading-nya muter
        // terus; sekarang datanya dimuat sekali saat connect dan info lama
        // tetap tampil saat refresh, bukan skeleton sehalaman.
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainer
            )
        ) {
            Row(
                modifier = Modifier.padding(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    val info = deviceInfo
                    when {
                        !connected -> {
                            Text(
                                "Belum terhubung",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                "Hubungkan perangkat untuk melihat info.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        info == null -> {
                            Text(
                                "Memuat info perangkat…",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                "Mengambil model, Android, dan baterai.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        else -> {
                            Text(
                                "${info.model} • ${info.brand}",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                "Android ${info.androidVersion} (SDK ${info.sdk}) • ${info.abi}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                "Baterai ${info.batteryLevel} • ${info.batteryStatus} • ${info.batteryTemp} • Uptime ${info.uptime}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
                if (connected && deviceInfo != null) {
                    TextButton(
                        onClick = { deviceViewModel.refresh() },
                        enabled = !deviceLoading
                    ) {
                        Text(if (deviceLoading) "…" else "Refresh")
                    }
                }
            }
        }

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainer
            )
        ) {
            Row(
                modifier = Modifier.padding(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(
                            if (connected) Volt
                            else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                )
                Column(modifier = Modifier.weight(1f).padding(start = 10.dp)) {
                    Text(
                        if (connected) "Terhubung" else "Belum terhubung",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        if (connected) "Shell UID 2000 aktif" else "Pair dan connect via Wireless ADB",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (connected) {
                    TextButton(onClick = { onNavigate(DrxScreen.CONNECT) }) {
                        Text("Kelola")
                    }
                } else {
                    Button(
                        onClick = { onNavigate(DrxScreen.CONNECT) },
                        shape = RoundedCornerShape(20.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Volt,
                            contentColor = Color(0xFF000000)
                        )
                    ) {
                        Text("Hubungkan", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        // Peringatan batasan ADB per merk (Shizuku: "permission of adb is
        // limited"). Muncul otomatis kalau HP yang terhubung merknya dikenal
        // membatasi shell ADB — user tinggal ketuk untuk lihat caranya.
        val adbLimit = if (connected) deviceInfo?.let { adbLimitForBrandName(it.brand) } else null
        if (adbLimit != null) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainer
                )
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Filled.Warning,
                        contentDescription = null,
                        tint = Color(0xFFFFB74D),
                        modifier = Modifier.size(22.dp)
                    )
                    Column(
                        modifier = Modifier.weight(1f).padding(start = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            "Izin ADB dibatasi di ${deviceInfo?.brand}",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            adbLimit,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    TextButton(onClick = { onNavigate(DrxScreen.CONNECT) }) {
                        Text("Caranya")
                    }
                }
            }
        }

        Text(
            "Menu",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            MenuCard(
                title = "Debloat",
                subtitle = if (connected && bloatCount > 0) "$bloatCount paket bloat" else "Hapus bloatware via ADB",
                icon = Icons.Filled.DeleteSweep,
                onClick = { onNavigate(DrxScreen.DEBLOAT) },
                modifier = Modifier.weight(1f)
            )
            MenuCard(
                title = "Terminal",
                subtitle = "Shell ADB langsung",
                icon = Icons.Filled.Terminal,
                onClick = { onNavigate(DrxScreen.TERMINAL) },
                modifier = Modifier.weight(1f)
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            MenuCard(
                title = "Sambung perangkat",
                subtitle = "HP ini atau HP lain di Wi-Fi yang sama",
                icon = Icons.Filled.Settings,
                onClick = { onNavigate(DrxScreen.CONNECT) },
                modifier = Modifier.weight(1f)
            )
            MenuCard(
                title = "Riwayat",
                subtitle = "Semua aksi debloat sebelumnya",
                icon = Icons.Filled.History,
                onClick = { onNavigate(DrxScreen.HISTORY) },
                modifier = Modifier.weight(1f)
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            MenuCard(
                title = "Disk Analyzer",
                subtitle = "Scan sampah & file besar",
                icon = Icons.Filled.Storage,
                onClick = { onNavigate(DrxScreen.DISK_ANALYZER) },
                modifier = Modifier.weight(1f)
            )
            MenuCard(
                title = "Log",
                subtitle = "Salin error buat laporan bug",
                icon = Icons.Filled.Article,
                onClick = { onNavigate(DrxScreen.LOG) },
                modifier = Modifier.weight(1f)
            )
        }
    }
}
