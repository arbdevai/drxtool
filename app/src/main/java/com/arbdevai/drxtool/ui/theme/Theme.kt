package com.arbdevai.drxtool.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/** Aksen volt dari konsep referensi: dipakai hemat, hanya untuk aksi utama,
 *  status aktif, dan kartu hero. Background tetap netral murni (R=G=B). */
val Volt = Color(0xFFC6F135)
val VoltDim = Color(0xFF9DBE2B)

private val DarkColors = darkColorScheme(
    primary = Volt,
    onPrimary = Color(0xFF000000),
    primaryContainer = Volt,
    onPrimaryContainer = Color(0xFF000000),
    secondary = Color(0xFFBDBDBD),
    onSecondary = Color(0xFF000000),
    tertiary = Volt,
    background = Color(0xFF000000),
    surface = Color(0xFF000000),
    surfaceVariant = Color(0xFF1E1E1E),
    surfaceContainerLowest = Color(0xFF000000),
    surfaceContainerLow = Color(0xFF121212),
    surfaceContainer = Color(0xFF1E1E1E),
    surfaceContainerHigh = Color(0xFF2A2A2A),
    surfaceContainerHighest = Color(0xFF333333),
    onBackground = Color(0xFFFFFFFF),
    onSurface = Color(0xFFFFFFFF),
    onSurfaceVariant = Color(0xFFBDBDBD),
    outline = Color(0xFF424242),
    error = Color(0xFFFF6B61),
    onError = Color(0xFF000000)
)

private val DrxShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(28.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

@Composable
fun DrxTheme(darkTheme: Boolean = true, content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = DarkColors,
        shapes = DrxShapes,
        content = content
    )
}
