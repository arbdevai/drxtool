package com.arbdevai.drxtool.ui.screens

import android.content.Context
import android.content.Intent
import android.provider.Settings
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
import androidx.compose.material.icons.filled.Devices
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.arbdevai.drxtool.adb.AdbStatus
import com.arbdevai.drxtool.data.SavedConnect
import com.arbdevai.drxtool.ui.AdbViewModel
import com.arbdevai.drxtool.ui.components.DeveloperOptionsGuideCard
import com.arbdevai.drxtool.ui.components.OtherDevicePairingSheet
import com.arbdevai.drxtool.ui.theme.Volt

private enum class StepState { DONE, ACTIVE, PENDING }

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

@Composable
private fun WizardStep(
    number: Int,
    title: String,
    subtitle: String,
    state: StepState,
    content: @Composable () -> Unit = {}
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
                        .background(
                            if (state == StepState.PENDING) MaterialTheme.colorScheme.surfaceContainerHigh
                            else Volt
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    if (state == StepState.DONE) {
                        Icon(
                            Icons.Filled.Check,
                            contentDescription = null,
                            tint = Color(0xFF000000),
                            modifier = Modifier.size(18.dp)
                        )
                    } else {
                        Text(
                            number.toString(),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.ExtraBold,
                            color = if (state == StepState.ACTIVE) Color(0xFF000000)
                            else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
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
            if (state != StepState.PENDING) content()
        }
    }
}

@Composable
fun ConnectScreen(viewModel: AdbViewModel, showMessage: (String) -> Unit) {
    val status by viewModel.status.collectAsStateWithLifecycle()
    val busy by viewModel.busy.collectAsStateWithLifecycle()
    val lastResult by viewModel.lastResult.collectAsStateWithLifecycle()
    val discovered by viewModel.discoveredPairing.collectAsStateWithLifecycle()
    val savedConnect by viewModel.savedConnect.collectAsStateWithLifecycle(initialValue = SavedConnect())
    val context = LocalContext.current

    var host by rememberSaveable { mutableStateOf("127.0.0.1") }
    var pairPort by rememberSaveable { mutableStateOf("") }
    var pairCode by rememberSaveable { mutableStateOf("") }
    var connectHost by rememberSaveable { mutableStateOf("") }
    var connectPort by rememberSaveable { mutableStateOf("") }
    var pairManual by rememberSaveable { mutableStateOf(false) }
    var openedSettings by rememberSaveable { mutableStateOf(false) }
    var showOtherDeviceSheet by rememberSaveable { mutableStateOf(false) }
    // State sheet Perangkat Lain di-hoist ke sini supaya input tidak hilang
    // saat sheet ditutup (dulu state-nya hidup di dalam sheet dan lenyap
    // begitu sheet ditutup setelah pairing gagal).
    var otherHost by rememberSaveable { mutableStateOf("192.168.1.") }
    var otherPairPort by rememberSaveable { mutableStateOf("") }
    var otherPairCode by rememberSaveable { mutableStateOf("") }
    var otherConnectPort by rememberSaveable { mutableStateOf("") }
    var otherTab by rememberSaveable { mutableStateOf(0) }

    // Izin notifikasi HANYA diminta sekali dari dialog Home (dengan
    // penjelasan) — dulu ConnectScreen juga langsung meminta sendiri tanpa
    // penjelasan, jadi user ditanya dua kali.
    LaunchedEffect(Unit) {
        viewModel.startDiscovery()
    }
    DisposableEffect(Unit) { onDispose { viewModel.stopDiscovery() } }

    // Isi form dari host & port terakhir yang dipakai (hanya kalau field
    // masih di nilai awal — jangan menimpa yang sedang diketik user).
    LaunchedEffect(savedConnect) {
        val saved = savedConnect
        if (saved.pairHost.isNotEmpty() && host == "127.0.0.1") host = saved.pairHost
        if (saved.pairPort > 0 && pairPort.isEmpty()) pairPort = saved.pairPort.toString()
        if (saved.connectHost.isNotEmpty() && connectHost.isEmpty()) connectHost = saved.connectHost
        if (saved.connectPort > 0 && connectPort.isEmpty()) connectPort = saved.connectPort.toString()
        if (saved.pairHost.isNotEmpty() && otherHost == "192.168.1.") otherHost = saved.pairHost
    }

    LaunchedEffect(discovered) {
        val found = discovered
        if (found != null) {
            if (pairPort.isEmpty()) pairPort = found.port.toString()
            if (host == "127.0.0.1") host = found.host
            if (connectHost.isEmpty()) connectHost = found.host
        }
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
        is AdbStatus.Error -> "Error"
    }
    val statusDetail = when (status) {
        AdbStatus.Connected -> "Shell UID 2000 aktif — siap debloat"
        AdbStatus.Paired -> "Pairing berhasil, menghubungkan..."
        is AdbStatus.Error -> (status as AdbStatus.Error).message
        else -> "Tanpa Shizuku, tanpa PC. Pairing SPAKE2 + TLS 1.3 langsung ke adbd perangkat ini."
    }

    val step1Done = openedSettings || status is AdbStatus.Paired ||
        status is AdbStatus.Connected || status is AdbStatus.Connecting ||
        status is AdbStatus.Pairing
    val step2Done = status is AdbStatus.Paired || status is AdbStatus.Connected
    val step1State = if (step1Done) StepState.DONE else StepState.ACTIVE
    val step2State = when {
        step2Done -> StepState.DONE
        step1Done -> StepState.ACTIVE
        else -> StepState.PENDING
    }
    val step3State = when {
        isConnected -> StepState.DONE
        step2Done -> StepState.ACTIVE
        else -> StepState.PENDING
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .imePadding()
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                "Koneksi ADB",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.ExtraBold
            )
            Text(
                "Pairing nirkabel cepat dengan notifikasi otomatis",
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

        // 4. Panduan Opsi Pengembang per Merk HP (Xiaomi, Samsung, Oppo, Vivo, dll)
        DeveloperOptionsGuideCard()

        // 3. Menu Pairing Perangkat Lain (Other Device)
        Card(
            onClick = { showOtherDeviceSheet = true },
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
            )
        ) {
            Row(
                modifier = Modifier.padding(14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(Volt),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Filled.Devices,
                        contentDescription = null,
                        tint = Color.Black,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f).padding(start = 12.dp)) {
                    Text(
                        "Pairing Perangkat Lain (Other Device)",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        "Hubungkan HP lain, tablet, atau emulator di jaringan yang sama",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Icon(
                    Icons.Filled.ArrowForward,
                    contentDescription = null,
                    tint = Volt,
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        // Langkah 1: Buka Settings
        WizardStep(
            number = 1,
            title = "Buka Pengaturan Developer",
            subtitle = "Nyalakan Debugging Nirkabel > Sambungkan dengan kode",
            state = step1State
        ) {
            Button(
                onClick = {
                    openedSettings = true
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
        }

        // Langkah 2: Pairing
        WizardStep(
            number = 2,
            title = "Pairing HP Ini",
            subtitle = "Bisa lewat notifikasi status bar atau form di bawah",
            state = step2State
        ) {
            if (step2Done) {
                Text(
                    "Pairing berhasil.",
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
                        "Mencari layanan pairing... Buka dialog 'Sambungkan perangkat dengan kode' di Pengaturan, atau isi manual.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                if (pairManual) {
                    OutlinedTextField(
                        value = host,
                        onValueChange = { host = it },
                        label = { Text("Host / IP HP") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp)
                    )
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

                TextButton(
                    onClick = { pairManual = !pairManual },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(if (pairManual) "Pakai deteksi otomatis" else "Isi manual (IP & port)")
                }

                OutlinedTextField(
                    value = pairCode,
                    onValueChange = { pairCode = it.filter { c -> c.isDigit() }.take(6) },
                    label = { Text("Kode pairing 6 digit") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    shape = RoundedCornerShape(16.dp)
                )

                Button(
                    onClick = {
                        val port = pairPort.toIntOrNull()
                        val pairHost = if (pairManual) host.trim() else found?.host ?: host
                        if (port != null && pairCode.length == 6 && pairHost.isNotEmpty()) {
                            viewModel.pair(pairHost, port, pairCode)
                        }
                    },
                    enabled = !busy && pairCode.length == 6 && pairPort.isNotEmpty() &&
                        (!pairManual || host.isNotBlank()) && (pairManual || found != null),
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
                        Text("Pair & Connect", fontWeight = FontWeight.Bold)
                        Icon(
                            Icons.Filled.ArrowForward,
                            contentDescription = null,
                            modifier = Modifier.padding(start = 4.dp)
                        )
                    }
                }
            }
        }

        // Langkah 3: Terhubung
        WizardStep(
            number = 3,
            title = "Status Koneksi",
            subtitle = "Otomatis tersambung setelah pairing selesai",
            state = step3State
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
                        label = { Text("Host / IP HP") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp)
                    )
                    OutlinedTextField(
                        value = connectPort,
                        onValueChange = { connectPort = it.filter { c -> c.isDigit() } },
                        label = { Text("Port connect (manual)") },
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
                            enabled = !busy && connectPort.isNotEmpty() && connectHost.isNotBlank(),
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(16.dp)
                        ) {
                            Text("Connect Manual")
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

        Text(
            "Setelah selesai, matikan Wireless Debugging di Settings. Kunci RSA tersimpan di file privat aplikasi dan dipakai lagi saat pairing berikutnya.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }

    if (showOtherDeviceSheet) {
        OtherDevicePairingSheet(
            onDismiss = { showOtherDeviceSheet = false },
            onPair = { h, p, c -> viewModel.pair(h, p, c) },
            onConnectManual = { h, p -> viewModel.connectManual(h, p) },
            busy = busy,
            targetHost = otherHost,
            onTargetHostChange = { otherHost = it },
            pairPort = otherPairPort,
            onPairPortChange = { otherPairPort = it },
            pairCode = otherPairCode,
            onPairCodeChange = { otherPairCode = it },
            connectPort = otherConnectPort,
            onConnectPortChange = { otherConnectPort = it },
            selectedTab = otherTab,
            onSelectedTabChange = { otherTab = it }
        )
    }
}
