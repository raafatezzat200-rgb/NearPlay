package com.nearplay.vpn.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val Accent = Color(0xFF2EE6A6)
val AccentDim = Color(0xFF1B8F69)
val Warn = Color(0xFFFFC94D)
val Danger = Color(0xFFFF5C6C)
val Bg = Color(0xFF0B0F14)
val Surface1 = Color(0xFF131A22)
val Surface2 = Color(0xFF1B2430)
val TextDim = Color(0xFF8A97A8)

private val scheme = darkColorScheme(
    primary = Accent,
    onPrimary = Color(0xFF00281A),
    secondary = Warn,
    background = Bg,
    onBackground = Color(0xFFE6EDF5),
    surface = Surface1,
    onSurface = Color(0xFFE6EDF5),
    surfaceVariant = Surface2,
    onSurfaceVariant = TextDim,
    error = Danger,
)

@Composable
fun NearPlayTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = scheme, content = content)
}
