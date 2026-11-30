package com.arbdevai.drxtool

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.arbdevai.drxtool.adb.DiscoveredPairing
import com.arbdevai.drxtool.adb.PairingNotificationManager
import com.arbdevai.drxtool.ui.AdbViewModel
import com.arbdevai.drxtool.ui.DiskViewModel
import com.arbdevai.drxtool.ui.DrxScreen
import com.arbdevai.drxtool.ui.HistoryViewModel
import com.arbdevai.drxtool.ui.LogViewModel
import com.arbdevai.drxtool.ui.PackageViewModel
import com.arbdevai.drxtool.ui.TerminalViewModel
import com.arbdevai.drxtool.ui.components.DynamicIslandNotification
import com.arbdevai.drxtool.ui.screens.ConnectScreen
import com.arbdevai.drxtool.ui.screens.DiskAnalyzerScreen
import com.arbdevai.drxtool.ui.screens.HistoryScreen
import com.arbdevai.drxtool.ui.screens.HomeScreen
import com.arbdevai.drxtool.ui.screens.LogScreen
import com.arbdevai.drxtool.ui.screens.PackagesScreen
import com.arbdevai.drxtool.ui.screens.TerminalScreen
import com.arbdevai.drxtool.ui.theme.DrxTheme
import com.arbdevai.drxtool.ui.theme.Volt

class MainActivity : ComponentActivity() {
    private var pairDialogData by mutableStateOf<DiscoveredPairing?>(null)

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handlePairIntent(intent)
    }

    // Dialog pairing harus bertahan saat rotasi layar (dulu hilang karena
    // field Activity dibuat ulang tanpa disimpan).
    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        pairDialogData?.let {
            outState.putString(KEY_PAIR_HOST, it.host)
            outState.putInt(KEY_PAIR_PORT, it.port)
        }
    }

    companion object {
        private const val KEY_PAIR_HOST = "pair_dialog_host"
        private const val KEY_PAIR_PORT = "pair_dialog_port"
    }

    private fun handlePairIntent(intent: Intent) {
        if (intent.getBooleanExtra(PairingNotificationManager.EXTRA_OPEN_PAIR_DIALOG, false)) {
            val host = intent.getStringExtra(PairingNotificationManager.EXTRA_HOST) ?: "127.0.0.1"
            val port = intent.getIntExtra(PairingNotificationManager.EXTRA_PORT, -1)
            if (port > 0) {
                pairDialogData = DiscoveredPairing(host, port)
            }
        }
    }

    @OptIn(ExperimentalLayoutApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        savedInstanceState?.let {
            val host = it.getString(KEY_PAIR_HOST)
            val port = it.getInt(KEY_PAIR_PORT, -1)
            if (host != null && port > 0) pairDialogData = DiscoveredPairing(host, port)
        }
        handlePairIntent(intent)
        setContent {
            DrxTheme {
                var screen by rememberSaveable { mutableStateOf(DrxScreen.HOME) }
                val imeVisible = WindowInsets.isImeVisible
                var islandMessage by rememberSaveable { mutableStateOf<String?>(null) }
                val showMessage: (String) -> Unit = { message ->
                    islandMessage = message
                }
                BackHandler(enabled = screen != DrxScreen.HOME) {
                    screen = DrxScreen.HOME
                }

                // Popup dialog kode pairing saat notifikasi ditekan
                val target = pairDialogData
                if (target != null) {
                    val adbVm: AdbViewModel = viewModel()
                    var codeInput by rememberSaveable { mutableStateOf("") }
                    AlertDialog(
                        onDismissRequest = { pairDialogData = null },
                        shape = RoundedCornerShape(24.dp),
                        containerColor = MaterialTheme.colorScheme.surfaceContainer,
                        title = {
                            Text("Masukkan Kode Pairing", fontWeight = FontWeight.Bold)
                        },
                        text = {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    "Layanan pairing terdeteksi di ${target.host}:${target.port}.\n" +
                                    "Masukkan kode 6-digit dari dialog Wireless Debugging:",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                OutlinedTextField(
                                    value = codeInput,
                                    onValueChange = { codeInput = it.filter { c -> c.isDigit() }.take(6) },
                                    label = { Text("Kode 6 Digit") },
                                    modifier = Modifier.fillMaxWidth(),
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    shape = RoundedCornerShape(16.dp)
                                )
                            }
                        },
                        confirmButton = {
                            Button(
                                onClick = {
                                    val code = codeInput
                                    pairDialogData = null
                                    adbVm.pair(target.host, target.port, code)
                                },
                                enabled = codeInput.length == 6,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = Volt,
                                    contentColor = Color.Black
                                )
                            ) {
                                Text("Pair & Sambungkan", fontWeight = FontWeight.Bold)
                            }
                        },
                        dismissButton = {
                            TextButton(onClick = { pairDialogData = null }) {
                                Text("Batal")
                            }
                        }
                    )
                }

                Scaffold(
                    modifier = Modifier.fillMaxSize()
                ) { innerPadding ->
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(bottom = if (imeVisible) 0.dp else 92.dp)
                        ) {
                            AnimatedContent(
                                targetState = screen,
                                transitionSpec = {
                                    (slideInHorizontally { width -> width } + fadeIn())
                                        .togetherWith(
                                            slideOutHorizontally { width -> -width } + fadeOut()
                                        )
                                },
                                label = "screenTransition"
                            ) { current ->
                                when (current) {
                                    DrxScreen.HOME -> {
                                        HomeScreen(onNavigate = { screen = it })
                                    }
                                    DrxScreen.DEBLOAT -> {
                                        val vm: PackageViewModel = viewModel()
                                        PackagesScreen(
                                            viewModel = vm,
                                            showMessage = showMessage,
                                            onOpenConnect = { screen = DrxScreen.CONNECT }
                                        )
                                    }
                                    DrxScreen.TERMINAL -> {
                                        val vm: TerminalViewModel = viewModel()
                                        TerminalScreen(
                                            viewModel = vm,
                                            onOpenConnect = { screen = DrxScreen.CONNECT }
                                        )
                                    }
                                    DrxScreen.CONNECT -> {
                                        val vm: AdbViewModel = viewModel()
                                        ConnectScreen(viewModel = vm, showMessage = showMessage)
                                    }
                                    DrxScreen.HISTORY -> {
                                        val vm: HistoryViewModel = viewModel()
                                        HistoryScreen(viewModel = vm)
                                    }
                                    DrxScreen.LOG -> {
                                        val vm: LogViewModel = viewModel()
                                        LogScreen(viewModel = vm, showMessage = showMessage)
                                    }
                                    DrxScreen.DISK_ANALYZER -> {
                                        val vm: DiskViewModel = viewModel()
                                        DiskAnalyzerScreen(
                                            viewModel = vm,
                                            showMessage = showMessage,
                                            onOpenConnect = { screen = DrxScreen.CONNECT }
                                        )
                                    }
                                }
                            }
                        }

                        // Notifikasi melayang Dynamic Island di bagian atas layar
                        DynamicIslandNotification(
                            message = islandMessage,
                            onDismiss = { islandMessage = null },
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .statusBarsPadding()
                                .padding(top = 10.dp, start = 16.dp, end = 16.dp)
                        )
                        if (!imeVisible) {
                            NavigationBar(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(start = 16.dp, end = 16.dp, bottom = 12.dp)
                                .clip(RoundedCornerShape(28.dp)),
                            // Background dihapus sesuai permintaan user: pill
                            // transparan, ikon/label melayang di atas konten.
                            containerColor = Color.Transparent
                        ) {
                            NavigationBarItem(
                                selected = screen == DrxScreen.HOME,
                                onClick = { screen = DrxScreen.HOME },
                                icon = {
                                    Icon(
                                        if (screen == DrxScreen.HOME) Icons.Filled.Home
                                        else Icons.Outlined.Home,
                                        contentDescription = null
                                    )
                                },
                                label = { Text("Home") },
                                colors = NavigationBarItemDefaults.colors(
                                    indicatorColor = MaterialTheme.colorScheme.primary,
                                    // Ikon aktif harus hitam di atas pill Volt. Default
                                    // onSecondaryContainer (#E8DEF8, nyaris putih) tidak
                                    // kelihatan di atas Volt (kontras ~1,1:1 — terbukti
                                    // dari sampling piksel screenshot user 2026-11-29).
                                    selectedIconColor = MaterialTheme.colorScheme.onPrimary
                                )
                            )
                            NavigationBarItem(
                                selected = screen == DrxScreen.DEBLOAT,
                                onClick = { screen = DrxScreen.DEBLOAT },
                                icon = {
                                    Icon(
                                        if (screen == DrxScreen.DEBLOAT) Icons.Filled.DeleteSweep
                                        else Icons.Outlined.DeleteSweep,
                                        contentDescription = null
                                    )
                                },
                                label = { Text("Debloat") },
                                colors = NavigationBarItemDefaults.colors(
                                    indicatorColor = MaterialTheme.colorScheme.primary,
                                    // Ikon aktif harus hitam di atas pill Volt. Default
                                    // onSecondaryContainer (#E8DEF8, nyaris putih) tidak
                                    // kelihatan di atas Volt (kontras ~1,1:1 — terbukti
                                    // dari sampling piksel screenshot user 2026-11-29).
                                    selectedIconColor = MaterialTheme.colorScheme.onPrimary
                                )
                            )
                            NavigationBarItem(
                                selected = screen == DrxScreen.TERMINAL,
                                onClick = { screen = DrxScreen.TERMINAL },
                                icon = {
                                    Icon(
                                        if (screen == DrxScreen.TERMINAL) Icons.Filled.Terminal
                                        else Icons.Outlined.Terminal,
                                        contentDescription = null
                                    )
                                },
                                label = { Text("Terminal") },
                                colors = NavigationBarItemDefaults.colors(
                                    indicatorColor = MaterialTheme.colorScheme.primary,
                                    // Ikon aktif harus hitam di atas pill Volt. Default
                                    // onSecondaryContainer (#E8DEF8, nyaris putih) tidak
                                    // kelihatan di atas Volt (kontras ~1,1:1 — terbukti
                                    // dari sampling piksel screenshot user 2026-11-29).
                                    selectedIconColor = MaterialTheme.colorScheme.onPrimary
                                )
                            )
                            NavigationBarItem(
                                selected = screen == DrxScreen.HISTORY,
                                onClick = { screen = DrxScreen.HISTORY },
                                icon = {
                                    Icon(
                                        if (screen == DrxScreen.HISTORY) Icons.Filled.History
                                        else Icons.Outlined.History,
                                        contentDescription = null
                                    )
                                },
                                label = { Text("Riwayat") },
                                colors = NavigationBarItemDefaults.colors(
                                    indicatorColor = MaterialTheme.colorScheme.primary,
                                    // Ikon aktif harus hitam di atas pill Volt. Default
                                    // onSecondaryContainer (#E8DEF8, nyaris putih) tidak
                                    // kelihatan di atas Volt (kontras ~1,1:1 — terbukti
                                    // dari sampling piksel screenshot user 2026-11-29).
                                    selectedIconColor = MaterialTheme.colorScheme.onPrimary
                                )
                            )
                            }
                        }
                    }
                }
            }
        }
    }
}
