package com.nearplay.vpn.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

// ---------------- لوحة ألوان النيون (سماوي + بنفسجي) ----------------
val Accent = Color(0xFF00E5FF)      // سماوي نيون — اللون الأساسي
val AccentAlt = Color(0xFFB44CFF)   // بنفسجي نيون — اللون الثانوي
val Warn = Color(0xFFFFE14D)        // أصفر نيون للتحذير
val Danger = Color(0xFFFF3D7F)      // وردي نيون للخطأ
val Bg = Color(0xFF07060D)
val Surface1 = Color(0xFF110E1F)
val Surface2 = Color(0xFF1C1733)
val TextDim = Color(0xFF8E89B3)

/** تدرّج النيون الأساسي (سماوي ← بنفسجي) */
val NeonGradient = Brush.linearGradient(listOf(Accent, AccentAlt))

/** خلفية الشاشات: بنفسجي غامق جداً من فوق لأسود من تحت */
val BackgroundGradient = Brush.verticalGradient(listOf(Color(0xFF140C2B), Bg, Color(0xFF04040A)))

private val scheme = darkColorScheme(
    primary = Accent,
    onPrimary = Color(0xFF001F24),
    secondary = AccentAlt,
    onSecondary = Color.White,
    background = Bg,
    onBackground = Color(0xFFEDEBFF),
    surface = Surface1,
    onSurface = Color(0xFFEDEBFF),
    surfaceVariant = Surface2,
    onSurfaceVariant = TextDim,
    outline = AccentAlt,
    error = Danger,
)

@Composable
fun NearPlayTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = scheme, content = content)
}
