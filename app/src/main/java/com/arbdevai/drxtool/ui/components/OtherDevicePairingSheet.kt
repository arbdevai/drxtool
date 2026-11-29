package com.arbdevai.drxtool.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lan
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.arbdevai.drxtool.ui.theme.Volt
import kotlinx.coroutines.launch

/** Validasi host target: kalau terlihat seperti IP (hanya digit + titik),
 *  harus IPv4 lengkap 4 oktet yang valid; kalau tidak, harus hostname tanpa
 *  spasi. "192.168.1." atau "192.168.1" tidak valid — dulu tombol Pair aktif
 *  dan pairing gagal tanpa penjelasan. */
internal fun isValidTargetHost(host: String): Boolean {
    val h = host.trim()
    if (h.isEmpty()) return false
    if (h.all { it.isDigit() || it == '.' }) {
        val parts = h.split('.')
        if (parts.size != 4) return false
        return parts.all { part ->
            part.isNotEmpty() && part.length <= 3 &&
                part.toIntOrNull()?.let { it in 0..255 } == true
        }
    }
    return h.all { it.isLetterOrDigit() || it == '.' || it == '-' } && h.any { it.isLetter() }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OtherDevicePairingSheet(
    onDismiss: () -> Unit,
    onPair: (host: String, port: Int, code: String) -> Unit,
    onConnectManual: (host: String, port: Int) -> Unit,
    busy: Boolean,
    // State field di-hoist ke ConnectScreen supaya input tidak hilang saat
    // sheet ditutup (mis. setelah pairing gagal).
    targetHost: String,
    onTargetHostChange: (String) -> Unit,
    pairPort: String,
    onPairPortChange: (String) -> Unit,
    pairCode: String,
    onPairCodeChange: (String) -> Unit,
    connectPort: String,
    onConnectPortChange: (String) -> Unit,
    selectedTab: Int, // 0: Pair, 1: Connect Langsung
    onSelectedTabChange: (Int) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()

    val quickPrefixes = listOf("192.168.1.", "192.168.0.", "10.0.0.", "127.0.0.1")

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .imePadding()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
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
                    Column {
                        Text(
                            "Pairing Perangkat Lain",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Text(
                            "HP lain / Tablet di Wi-Fi yang sama",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                IconButton(onClick = {
                    scope.launch { sheetState.hide() }.invokeOnCompletion { onDismiss() }
                }) {
                    Icon(Icons.Filled.Close, contentDescription = "Tutup")
                }
            }

            // Tab Mode
            TabRow(
                selectedTabIndex = selectedTab,
                modifier = Modifier.clip(RoundedCornerShape(16.dp)),
                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                indicator = { tabPositions ->
                    TabRowDefaults.SecondaryIndicator(
                        Modifier.tabIndicatorOffset(tabPositions[selectedTab]),
                        color = Volt,
                        height = 3.dp
                    )
                }
            ) {
                Tab(
                    selected = selectedTab == 0,
                    onClick = { onSelectedTabChange(0) },
                    text = {
                        Text(
                            "1. Pairing Baru",
                            fontWeight = if (selectedTab == 0) FontWeight.Bold else FontWeight.Normal,
                            color = if (selectedTab == 0) Volt else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                )
                Tab(
                    selected = selectedTab == 1,
                    onClick = { onSelectedTabChange(1) },
                    text = {
                        Text(
                            "2. Connect Langsung",
                            fontWeight = if (selectedTab == 1) FontWeight.Bold else FontWeight.Normal,
                            color = if (selectedTab == 1) Volt else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                )
            }

            // Quick IP Prefix Chips
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    "Awalan IP Cepat:",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    quickPrefixes.forEach { prefix ->
                        FilterChip(
                            selected = targetHost.startsWith(prefix),
                            onClick = { onTargetHostChange(prefix) },
                            label = { Text(prefix) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = Volt.copy(alpha = 0.2f),
                                selectedLabelColor = Volt
                            ),
                            shape = RoundedCornerShape(12.dp)
                        )
                    }
                }
            }

            // Target IP Field
            OutlinedTextField(
                value = targetHost,
                onValueChange = { onTargetHostChange(it.trim()) },
                label = { Text("IP Target (contoh: 192.168.1.50)") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii),
                shape = RoundedCornerShape(16.dp),
                isError = targetHost.isNotBlank() && !isValidTargetHost(targetHost)
            )
            if (targetHost.isNotBlank() && !isValidTargetHost(targetHost)) {
                Text(
                    "IP belum lengkap — contoh: 192.168.1.50",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }

            if (selectedTab == 0) {
                // Mode Pairing Baru
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh)
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            "Petunjuk Pairing di HP Kedua:",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = Volt
                        )
                        Text(
                            "1. Di HP target: Buka Opsi Pengembang > Debugging Nirkabel.\n" +
                            "2. Ketuk 'Sambungkan perangkat dengan kode penyambungan'.\n" +
                            "3. Masukkan Port Pairing & Kode 6 Digit yang tertera di dialog HP target ke bawah ini.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                OutlinedTextField(
                    value = pairPort,
                    onValueChange = { onPairPortChange(it.filter { c -> c.isDigit() }) },
                    label = { Text("Port Pairing (dari dialog HP target)") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    shape = RoundedCornerShape(16.dp)
                )

                OutlinedTextField(
                    value = pairCode,
                    onValueChange = { onPairCodeChange(it.filter { c -> c.isDigit() }.take(6)) },
                    label = { Text("Kode Pairing 6 Digit") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    shape = RoundedCornerShape(16.dp)
                )

                Button(
                    onClick = {
                        val port = pairPort.toIntOrNull()
                        if (port != null && pairCode.length == 6 && isValidTargetHost(targetHost)) {
                            onPair(targetHost.trim(), port, pairCode)
                            scope.launch { sheetState.hide() }.invokeOnCompletion { onDismiss() }
                        }
                    },
                    enabled = !busy && isValidTargetHost(targetHost) && pairPort.isNotEmpty() && pairCode.length == 6,
                    modifier = Modifier.fillMaxWidth().height(50.dp),
                    shape = RoundedCornerShape(20.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Volt,
                        contentColor = Color.Black
                    )
                ) {
                    if (busy) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), color = Color.Black, strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.Filled.Key, contentDescription = null, modifier = Modifier.size(18.dp))
                        Text("Pair & Sambungkan Perangkat", fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 8.dp))
                    }
                }
            } else {
                // Mode Connect Langsung
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh)
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            "Petunjuk Connect Langsung:",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = Volt
                        )
                        Text(
                            "Gunakan mode ini jika HP target sudah pernah dipairing dengan DrxTool sebelumnya.\n" +
                            "Lihat Port Connect yang tertera langsung di bawah tulisan 'Debugging Nirkabel' di HP target.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                OutlinedTextField(
                    value = connectPort,
                    onValueChange = { onConnectPortChange(it.filter { c -> c.isDigit() }) },
                    label = { Text("Port Connect (halaman utama Debugging Nirkabel)") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    shape = RoundedCornerShape(16.dp)
                )

                Button(
                    onClick = {
                        val port = connectPort.toIntOrNull()
                        if (port != null && isValidTargetHost(targetHost)) {
                            onConnectManual(targetHost.trim(), port)
                            scope.launch { sheetState.hide() }.invokeOnCompletion { onDismiss() }
                        }
                    },
                    enabled = !busy && isValidTargetHost(targetHost) && connectPort.isNotEmpty(),
                    modifier = Modifier.fillMaxWidth().height(50.dp),
                    shape = RoundedCornerShape(20.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Volt,
                        contentColor = Color.Black
                    )
                ) {
                    if (busy) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), color = Color.Black, strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.Filled.Lan, contentDescription = null, modifier = Modifier.size(18.dp))
                        Text("Hubungkan ke Perangkat Target", fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 8.dp))
                    }
                }
            }
        }
    }
}
