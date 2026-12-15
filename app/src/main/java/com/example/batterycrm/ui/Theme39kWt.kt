package com.example.batterycrm.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val BgDark39 = Color(0xFF0D1117)
val SurfaceDark39 = Color(0xFF161B22)
val SurfaceVariant39 = Color(0xFF21262D)
val EnergyGreen39 = Color(0xFF00E5A0)
val EnergyTeal39 = Color(0xFF00B880)
val TextPrimary39 = Color(0xFFF0F6FC)
val TextSecondary39 = Color(0xFF8B949E)

private val DarkColorScheme39 = darkColorScheme(
    primary = EnergyGreen39,
    onPrimary = Color(0xFF002114),
    primaryContainer = Color(0xFF005136),
    onPrimaryContainer = Color(0xFF75F8C4),
    secondary = Color(0xFF58A6FF),
    onSecondary = Color(0xFF001D36),
    background = BgDark39,
    onBackground = TextPrimary39,
    surface = SurfaceDark39,
    onSurface = TextPrimary39,
    surfaceVariant = SurfaceVariant39,
    onSurfaceVariant = TextSecondary39,
    outline = Color(0xFF30363D)
)

@Composable
fun Theme39kWt(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = DarkColorScheme39,
        content = content
    )
}
