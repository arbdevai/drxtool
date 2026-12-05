package com.arbdevai.drxtool.ui.screens

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowForward
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.LinkOff
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.arbdevai.drxtool.adb.AdbStatus
import com.arbdevai.drxtool.adb.FailureAction
import com.arbdevai.drxtool.adb.HotspotState
import com.arbdevai.drxtool.adb.connectFailureGuidance
import com.arbdevai.drxtool.adb.formatHotspotCredentials
import com.arbdevai.drxtool.adb.hotspotRuntimePermission
import com.arbdevai.drxtool.adb.isLoopbackHost
import com.arbdevai.drxtool.adb.isValidTargetHost
import com.arbdevai.drxtool.data.SavedConnect
import com.arbdevai.drxtool.ui.AdbViewModel
import com.arbdevai.drxtool.ui.components.DeveloperOptionsGuideCard
import com.arbdevai.drxtool.ui.theme.Volt
import kotlinx.coroutines.launch

/** Buka halaman Wireless Debugging di Pengaturan sistem. */
private fun openWirelessDebugSettings(context: Context) {
    val actions = listOf(
        "android.settings.WIRELESS_DEBUG_SETTINGS",
        Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS,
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

/** Satu bagian bernomor di layar Sambung perangkat. Isinya selalu
 *  terlihat — tidak ada langkah yang disembunyikan sampai "gilirannya",
 *  supaya user bisa melihat seluruh alur dari awal. */
@Composable
private fun ConnectSection(
    number: Int,
    title: String,
    subtitle: String,
    content: @Composable () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer
        )
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clip(CircleShape)
                        .background(Volt),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        number.toString(),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color(0xFF000000)
                    )
                }
                Column(modifier = Modifier.padding(start = 12.dp)) {
                    Text(
                        title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            content()
        }
    }
}

/** Satu layar "Sambung perangkat" untuk SEMUA target — HP ini maupun
 *  HP lain di Wi-Fi yang sama (v1.4.7). Dulu ada dua formulir pairing
 *  yang berbeda (wizard "Pairing HP Ini" + bottom sheet "Pairing
 *  Perangkat Lain" dengan tab-nya sendiri) plus form connect manual
 *  di langkah 3; user butuh 2 percobaan untuk menyambung ke HP
 *  Samsung karena tidak jelas formulir mana yang benar. Sekarang:
 *  perangkat tersimpan, satu bagian Pairing, satu bagian Sambung
 *  manual — dan langkah setelah pairing ditentukan dari host, bukan
 *  dari menu mana yang dipakai. */
@Composable
fun ConnectScreen(viewModel: AdbViewModel, showMessage: (String) -> Unit) {
    val status by viewModel.status.collectAsStateWithLifecycle()
    val busy by viewModel.busy.collectAsStateWithLifecycle()
    val lastResult by viewModel.lastResult.collectAsStateWithLifecycle()
    val discovered by viewModel.discoveredPairing.collectAsStateWithLifecycle()
    val discoveredConnect by viewModel.discoveredConnect.collectAsStateWithLifecycle()
    val hotspotState by viewModel.hotspotState.collectAsStateWithLifecycle()
    val savedConnect by viewModel.savedConnect.collectAsStateWithLifecycle(initialValue = SavedConnect())
    val pairedRemoteHost by viewModel.pairedRemoteHost.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scrollState = rememberScrollState()
    val scope = rememberCoroutineScope()

    // Izin hotspot lokal (v1.4.8): API 33+ NEARBY_WIFI_DEVICES, di
    // bawahnya ACCESS_FINE_LOCATION. Diminta saat tombol ditekan —
    // bukan saat layar dibuka, supaya user tidak ditanya tanpa konteks.
    val hotspotPermission = hotspotRuntimePermission(Build.VERSION.SDK_INT)
    val hotspotPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) viewModel.startHotspot()
        else showMessage("Izin perangkat sekitar/lokasi dibutuhkan untuk menyalakan hotspot.")
    }
    fun requestHotspot() {
        if (ContextCompat.checkSelfPermission(context, hotspotPermission) == PackageManager.PERMISSION_GRANTED) {
            viewModel.startHotspot()
        } else {
            hotspotPermissionLauncher.launch(hotspotPermission)
        }
    }

    /** Salin teks ke clipboard + beri tahu user (pola yang sama
     *  dengan layar Log dan Terminal). */
    fun copyText(label: String, text: String) {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText(label, text))
        showMessage("$label disalin.")
    }

    var host by rememberSaveable { mutableStateOf("127.0.0.1") }
    var pairPort by rememberSaveable { mutableStateOf("") }
    var pairCode by rememberSaveable { mutableStateOf("") }
    var connectHost by rememberSaveable { mutableStateOf("") }
    var connectPort by rememberSaveable { mutableStateOf("") }
    var pairManual by rememberSaveable { mutableStateOf(false) }

    // Izin notifikasi HANYA diminta sekali dari dialog Home (dengan
    // penjelasan) — dulu ConnectScreen juga langsung meminta sendiri tanpa
    // penjelasan, jadi user ditanya dua kali.
    LaunchedEffect(Unit) {
        viewModel.startDiscovery()
    }
    DisposableEffect(Unit) {
        onDispose {
            viewModel.stopDiscovery()
            // Hotspot dimatikan saat layar ditinggalkan — kecuali ADB
            // sedang terhubung lewat hotspot itu (lihat
            // AdbViewModel.stopHotspotOnLeave).
            viewModel.stopHotspotOnLeave()
        }
    }

    // Isi form dari host & port terakhir yang dipakai (hanya kalau field
    // masih di nilai awal — jangan menimpa yang sedang diketik user).
    LaunchedEffect(savedConnect) {
        val saved = savedConnect
        if (saved.pairHost.isNotEmpty() && host == "127.0.0.1") host = saved.pairHost
        if (saved.pairPort > 0 && pairPort.isEmpty()) pairPort = saved.pairPort.toString()
        if (saved.connectHost.isNotEmpty() && connectHost.isEmpty()) connectHost = saved.connectHost
        if (saved.connectPort > 0 && connectPort.isEmpty()) connectPort = saved.connectPort.toString()
    }

    LaunchedEffect(discovered) {
        val found = discovered
        if (found != null) {
            if (pairPort.isEmpty()) pairPort = found.port.toString()
            if (host == "127.0.0.1") host = found.host
            if (connectHost.isEmpty()) connectHost = found.host
        }
    }

    // Port connect terisi otomatis dari layanan connect yang ditemukan
    // (v1.4.8) — hanya kalau host-nya cocok dengan host connect yang
    // sedang diisi, supaya tidak tertukar dengan HP lain yang juga
    // mengiklankan layanan connect.
    LaunchedEffect(discoveredConnect) {
        val found = discoveredConnect
        if (found != null && connectPort.isEmpty()) {
            if (connectHost.isEmpty()) connectHost = found.host
            if (connectHost == found.host) connectPort = found.port.toString()
        }
    }

    // Setelah pairing HP lain berhasil, host sambung manual otomatis
    // terisi host itu — user tinggal memasukkan port connect-nya.
    LaunchedEffect(pairedRemoteHost) {
        val remote = pairedRemoteHost
        if (remote != null) connectHost = remote
    }

    LaunchedEffect(lastResult) {
        if (lastResult.isNotEmpty()) showMessage(lastResult)
    }

    val isConnected = status == AdbStatus.Connected
    val statusText = when (status) {
        AdbStatus.Disconnected -> "Terputus"
        AdbStatus.Pairing -> "Pairing..."
        AdbStatus.Paired -> "Sudah pairing"
        AdbStatus.Connecting -> "Menghubungkan..."
        AdbStatus.Connected -> "Terhubung"
        is AdbStatus.Error -> "Gagal"
    }
    val statusDetail = when (status) {
        AdbStatus.Connected -> "Shell UID 2000 aktif — siap debloat"
        AdbStatus.Paired -> "Pairing berhasil, menghubungkan..."
        is AdbStatus.Error -> (status as AdbStatus.Error).message
        else -> "Tanpa Shizuku, tanpa PC. Pairing SPAKE2 + TLS 1.3 langsung ke adbd perangkat."
    }

    val pairDone = status is AdbStatus.Paired || status is AdbStatus.Connected
    val pairHostValid = !pairManual || host.isBlank() || isValidTargetHost(host)
    val manualHostValid = connectHost.isBlank() || isValidTargetHost(connectHost)

    val onFailureAction: (FailureAction) -> Unit = { action ->
        when (action) {
            FailureAction.REQUEST_NEW_CODE -> {
                pairCode = ""
                showMessage("Buka dialog pairing baru di HP target, lalu masukkan kode barunya di bagian Pairing.")
                scope.launch { scrollState.animateScrollTo(0) }
            }
            FailureAction.GO_MANUAL_CONNECT -> {
                showMessage("Isi port connect HP target di bagian Sambung manual di bawah.")
                scope.launch { scrollState.animateScrollTo(scrollState.maxValue) }
            }
            FailureAction.CHECK_NETWORK, FailureAction.RETRY -> {
                showMessage("Periksa Wi-Fi kedua HP, lalu coba lagi.")
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .imePadding()
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                "Sambung perangkat",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.ExtraBold
            )
            Text(
                "HP ini atau HP lain di Wi-Fi yang sama — satu alur",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        // Status Koneksi Card
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainer
            )
        ) {
            Row(
                modifier = Modifier.padding(14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier.size(56.dp),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(
                        progress = { if (isConnected) 1f else 0f },
                        modifier = Modifier.size(56.dp),
                        color = Volt,
                        trackColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        strokeWidth = 5.dp
                    )
                    Icon(
                        if (isConnected) Icons.Filled.Check else Icons.Filled.LinkOff,
                        contentDescription = null,
                        tint = if (isConnected) Volt
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(24.dp)
                    )
                }
                Column(modifier = Modifier.padding(start = 14.dp)) {
                    Text(
                        statusText,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Text(
                        statusDetail,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // Panduan saat gagal: apa yang terjadi + langkah berikutnya.
        val errorStatus = status as? AdbStatus.Error
        if (errorStatus != null) {
            val guidance = connectFailureGuidance(errorStatus.message)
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
                        guidance.title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        guidance.body,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedButton(
                        onClick = { onFailureAction(guidance.action) },
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Text(guidance.actionLabel)
                    }
                }
            }
        }

        // Setelah pairing HP lain berhasil: langkah berikutnya adalah
        // sambung manual (port pairing sudah tidak berlaku).
        val remoteHost = pairedRemoteHost
        if (remoteHost != null && !isConnected) {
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
                        "Pairing ke $remoteHost berhasil",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = Volt
                    )
                    Text(
                        "Port pairing sudah tidak berlaku. Masukkan port connect dari halaman " +
                            "Debugging Nirkabel HP target di bagian Sambung manual di bawah " +
                            "(host sudah terisi), lalu ketuk Sambung.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { scope.launch { scrollState.animateScrollTo(scrollState.maxValue) } },
                            shape = RoundedCornerShape(16.dp)
                        ) {
                            Text("Ke Sambung manual")
                        }
                        TextButton(onClick = { viewModel.clearPairedRemoteHost() }) {
                            Text("Tutup")
                        }
                    }
                }
            }
        }

        // Perangkat tersimpan: sambung ulang satu ketukan ke perangkat
        // yang terakhir dipakai.
        val saved = savedConnect
        if (saved.connectHost.isNotEmpty() && saved.connectPort > 0 && !isConnected) {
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
                        "Perangkat tersimpan",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        "Terakhir tersambung: ${saved.connectHost}:${saved.connectPort}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (saved.pairHost.isNotEmpty() && saved.pairPort > 0) {
                        Text(
                            "Pair terakhir: ${saved.pairHost}:${saved.pairPort}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Button(
                        onClick = {
                            if (isLoopbackHost(saved.connectHost)) viewModel.connectAuto()
                            else viewModel.connectManual(saved.connectHost, saved.connectPort)
                        },
                        enabled = !busy,
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                        shape = RoundedCornerShape(20.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Volt,
                            contentColor = Color(0xFF000000)
                        )
                    ) {
                        Text("Sambungkan lagi", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        // Hotspot lokal dari HP ini (v1.4.8): pengganti router WiFi.
        // HP lain gabung ke hotspot ini, lalu pairing seperti biasa —
        // discovery dan pairing jalan sama di jaringan hotspot.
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
                    "Tidak ada WiFi? Buat hotspot dari HP ini",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                when (val hs = hotspotState) {
                    is HotspotState.Idle -> {
                        Text(
                            "HP lain gabung ke hotspot ini, lalu pairing seperti biasa. Hotspot ini lokal saja, tanpa internet — cukup buat ADB. WiFi HP ini akan terputus sementara selama hotspot nyala.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Button(
                            onClick = { requestHotspot() },
                            enabled = !busy,
                            modifier = Modifier.fillMaxWidth().height(48.dp),
                            shape = RoundedCornerShape(20.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Volt,
                                contentColor = Color(0xFF000000)
                            )
                        ) {
                            Text("Buat hotspot", fontWeight = FontWeight.Bold)
                        }
                    }
                    is HotspotState.Starting -> {
                        Text(
                            "Menyalakan hotspot...",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    is HotspotState.Active -> {
                        Text(
                            "Hotspot nyala — HP lain gabung ke jaringan ini, lalu buka dialog pairing di HP itu.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                "SSID: ${hs.ssid}",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(onClick = { copyText("SSID", hs.ssid) }) {
                                Text("Salin")
                            }
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                "Password: ${hs.password}",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(onClick = { copyText("Password", hs.password) }) {
                                Text("Salin")
                            }
                        }
                        TextButton(
                            onClick = {
                                copyText("Kredensial hotspot", formatHotspotCredentials(hs.ssid, hs.password))
                            }
                        ) {
                            Text("Salin SSID + password")
                        }
                        Text(
                            "Hotspot mati sendiri kalau aplikasi ditutup. WiFi HP ini terputus sementara selama hotspot nyala.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        OutlinedButton(
                            onClick = { viewModel.stopHotspot() },
                            shape = RoundedCornerShape(16.dp)
                        ) {
                            Text("Matikan hotspot")
                        }
                    }
                    is HotspotState.Failed -> {
                        Text(
                            hs.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                        OutlinedButton(
                            onClick = { requestHotspot() },
                            shape = RoundedCornerShape(16.dp)
                        ) {
                            Text("Coba lagi")
                        }
                    }
                }
            }
        }

        // Bagian 1: Pairing — HP ini atau HP lain, formulirnya sama.
        ConnectSection(
            number = 1,
            title = "Pairing",
            subtitle = "Buka dialog pairing di HP yang mau disambung (HP ini atau HP lain)"
        ) {
            Button(
                onClick = {
                    viewModel.startDiscovery()
                    openWirelessDebugSettings(context)
                },
                modifier = Modifier.fillMaxWidth().height(48.dp),
                shape = RoundedCornerShape(20.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Volt,
                    contentColor = Color(0xFF000000)
                )
            ) {
                Icon(
                    Icons.Filled.Tune,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    "Buka Pengaturan Sekarang",
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(start = 8.dp)
                )
            }

            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                )
            ) {
                Row(
                    modifier = Modifier.padding(10.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Icon(
                        Icons.Filled.NotificationsActive,
                        contentDescription = null,
                        tint = Volt,
                        modifier = Modifier.size(20.dp).padding(top = 2.dp)
                    )
                    Text(
                        "Metode Notifikasi (Gaya Shizuku): Saat Anda mengetuk 'Sambungkan dengan kode' di Pengaturan, notifikasi DrxTool otomatis muncul di status bar HP. Cukup tarik tirai notifikasi dan masukkan kode 6-digit langsung di sana — tidak perlu split-screen!",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(start = 8.dp)
                    )
                }
            }

            if (pairDone) {
                Text(
                    "Pairing berhasil." +
                        if (pairedRemoteHost != null) " Belum terhubung — lanjut ke bagian Sambung manual di bawah (tidak perlu pairing ulang)."
                        else "",
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Bold,
                    color = Volt
                )
            } else {
                val found = discovered
                if (!pairManual && found != null) {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = Volt.copy(alpha = 0.15f)
                        )
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(Volt)
                            )
                            Text(
                                "Layanan terdeteksi otomatis: ${found.host}:${found.port}",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Bold,
                                color = Volt,
                                modifier = Modifier.padding(start = 8.dp)
                            )
                        }
                    }
                } else if (!pairManual) {
                    Text(
                        "Mencari layanan pairing... Buka dialog 'Sambungkan perangkat dengan kode' di Pengaturan HP target, atau isi manual.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                // Kode adalah input utama (v1.4.8): host:port sudah
                // ditemukan otomatis dan ditampilkan di kartu di atas —
                // user tinggal mengetik kode 6 digit lalu satu ketuk
                // "Pair & Sambung". Isi manual (IP & port) hanya cadangan
                // kalau discovery tidak menemukan layanan pairing.
                Text(
                    "Kode pairing",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                OutlinedTextField(
                    value = pairCode,
                    onValueChange = { pairCode = it.filter { c -> c.isDigit() }.take(6) },
                    label = { Text("Kode 6 digit dari dialog pairing HP target") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    shape = RoundedCornerShape(16.dp)
                )

                TextButton(
                    onClick = { pairManual = !pairManual },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(if (pairManual) "Pakai deteksi otomatis" else "Isi manual (IP & port)")
                }

                if (pairManual) {
                    OutlinedTextField(
                        value = host,
                        onValueChange = { host = it },
                        label = { Text("Host / IP HP target") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        isError = !pairHostValid
                    )
                    if (!pairHostValid) {
                        Text(
                            "IP belum lengkap — contoh: 192.168.1.50",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                    OutlinedTextField(
                        value = pairPort,
                        onValueChange = { pairPort = it.filter { c -> c.isDigit() } },
                        label = { Text("Port pairing") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        shape = RoundedCornerShape(16.dp)
                    )
                }

                Button(
                    onClick = {
                        val port = pairPort.toIntOrNull()
                        val targetHost = if (pairManual) host.trim() else found?.host ?: host
                        if (port != null && pairCode.length == 6 && targetHost.isNotEmpty()) {
                            viewModel.pair(targetHost, port, pairCode)
                        }
                    },
                    enabled = !busy && pairCode.length == 6 && pairPort.isNotEmpty() &&
                        pairHostValid && (!pairManual || host.isNotBlank()) &&
                        (pairManual || found != null),
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    shape = RoundedCornerShape(20.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Volt,
                        contentColor = Color(0xFF000000)
                    )
                ) {
                    if (busy) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            color = Color(0xFF000000),
                            strokeWidth = 2.dp
                        )
                    } else {
                        // Satu tombol untuk loopback MAUPUN HP lain
                        // (v1.4.8): rantai pair lalu connect otomatis
                        // (port connect dari discovery / tersimpan) —
                        // user tinggal mengetik kode. Kalau port connect
                        // tidak ketemu, kartu panduan + Bagian 2 tetap
                        // jadi fallback (tidak perlu pairing ulang).
                        Text(
                            "Pair & Sambung",
                            fontWeight = FontWeight.Bold
                        )
                        Icon(
                            Icons.Filled.ArrowForward,
                            contentDescription = null,
                            modifier = Modifier.padding(start = 4.dp)
                        )
                    }
                }
            }
        }

        // Bagian 2: Sambung manual — untuk perangkat yang sudah pernah
        // di-pair. Port connect BERBEDA dari port pairing.
        ConnectSection(
            number = 2,
            title = "Sambung manual",
            subtitle = "Untuk perangkat yang sudah pernah di-pair — pakai port connect, bukan port pairing"
        ) {
            if (isConnected) {
                Text(
                    "Shell UID 2000 aktif — siap debloat.",
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Bold,
                    color = Volt
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { viewModel.disconnect() },
                        enabled = !busy,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Text("Disconnect")
                    }
                    OutlinedButton(
                        onClick = { viewModel.resetKeys() },
                        enabled = !busy,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Text("Reset Kunci")
                    }
                }
            } else {
                if (status is AdbStatus.Connecting || status is AdbStatus.Pairing ||
                    status is AdbStatus.Paired
                ) {
                    Text(
                        "Menghubungkan...",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    OutlinedTextField(
                        value = connectHost,
                        onValueChange = { connectHost = it },
                        label = { Text("Host / IP HP target") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        isError = !manualHostValid
                    )
                    if (!manualHostValid) {
                        Text(
                            "IP belum lengkap — contoh: 192.168.1.50",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                    OutlinedTextField(
                        value = connectPort,
                        onValueChange = { connectPort = it.filter { c -> c.isDigit() } },
                        label = { Text("Port connect") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        shape = RoundedCornerShape(16.dp)
                    )
                    Text(
                        "IP & port connect ada di halaman Wireless Debugging, di bawah tombolnya (bukan port pairing).",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = {
                                val port = connectPort.toIntOrNull()
                                if (port != null && connectHost.isNotBlank()) {
                                    viewModel.connectManual(connectHost.trim(), port)
                                }
                            },
                            enabled = !busy && connectPort.isNotEmpty() && connectHost.isNotBlank() &&
                                manualHostValid,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(16.dp)
                        ) {
                            Text("Sambungkan")
                        }
                        OutlinedButton(
                            onClick = { viewModel.connectAuto() },
                            enabled = !busy,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(16.dp)
                        ) {
                            Text("Auto Connect")
                        }
                    }
                }
            }
        }

        // Panduan Opsi Pengembang per Merk HP (Xiaomi, Samsung, Oppo, Vivo, dll)
        DeveloperOptionsGuideCard()

        Text(
            "Setelah selesai, matikan Wireless Debugging di Settings. Kunci RSA tersimpan di file privat aplikasi dan dipakai lagi saat pairing berikutnya.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
