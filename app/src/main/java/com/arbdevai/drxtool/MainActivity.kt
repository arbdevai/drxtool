package com.arbdevai.drxtool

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
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.arbdevai.drxtool.ui.AdbViewModel
import com.arbdevai.drxtool.ui.DrxScreen
import com.arbdevai.drxtool.ui.HistoryViewModel
import com.arbdevai.drxtool.ui.LogViewModel
import com.arbdevai.drxtool.ui.PackageViewModel
import com.arbdevai.drxtool.ui.TerminalViewModel
import com.arbdevai.drxtool.ui.screens.ConnectScreen
import com.arbdevai.drxtool.ui.screens.HistoryScreen
import com.arbdevai.drxtool.ui.screens.HomeScreen
import com.arbdevai.drxtool.ui.screens.LogScreen
import com.arbdevai.drxtool.ui.screens.PackagesScreen
import com.arbdevai.drxtool.ui.screens.TerminalScreen
import com.arbdevai.drxtool.ui.theme.DrxTheme
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    @OptIn(ExperimentalLayoutApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            DrxTheme(darkTheme = true) {
                var screen by rememberSaveable { mutableStateOf(DrxScreen.HOME) }
                // Keyboard terbuka -> navbar disembunyikan dan ruangnya
                // dikembalikan ke konten. Ruang hitam di screenshot user
                // saat keyboard muncul adalah padding 92dp yang dicadangkan
                // untuk navbar + window background, bukan cuma warna pill-nya.
                // isImeVisible itu Boolean biasa (getter @Composable), bukan
                // State — jadi tanpa `by` dan tanpa `.value`.
                val imeVisible = WindowInsets.isImeVisible
                val snackbarHostState = remember { SnackbarHostState() }
                val scope = rememberCoroutineScope()
                val showMessage: (String) -> Unit = { message ->
                    scope.launch { snackbarHostState.showSnackbar(message) }
                }
                BackHandler(enabled = screen != DrxScreen.HOME) {
                    screen = DrxScreen.HOME
                }
                Scaffold(
                    modifier = Modifier.fillMaxSize(),
                    snackbarHost = {
                        SnackbarHost(snackbarHostState) { data ->
                            Snackbar(
                                snackbarData = data,
                                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                contentColor = MaterialTheme.colorScheme.onSurface,
                                actionColor = MaterialTheme.colorScheme.primary,
                                dismissActionContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                shape = RoundedCornerShape(20.dp)
                            )
                        }
                    }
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
                                }
                            }
                        }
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
