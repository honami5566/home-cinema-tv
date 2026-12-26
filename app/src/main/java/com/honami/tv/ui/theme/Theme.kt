package com.honami.tv.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

object CinemaColors {
    val Background = Color(0xFF0B0F17)
    val Sidebar = Color(0xFF0F1522)
    val Surface = Color(0xFF161F30)
    val SurfaceFocused = Color(0xFF1E2B44)
    val Accent = Color(0xFF38BDF8)
    val AccentSoft = Color(0x2938BDF8)
    val Gold = Color(0xFFF59E0B)
    val NewGreen = Color(0xFF22C55E)
    val Danger = Color(0xFFEF4444)
    val TextPrimary = Color(0xFFF8FAFC)
    val TextSecondary = Color(0xFF94A3B8)
    val Divider = Color(0xFF243047)
}

private val CinemaColorScheme = darkColorScheme(
    primary = CinemaColors.Accent,
    onPrimary = Color(0xFF06121F),
    secondary = CinemaColors.Gold,
    background = CinemaColors.Background,
    onBackground = CinemaColors.TextPrimary,
    surface = CinemaColors.Surface,
    onSurface = CinemaColors.TextPrimary,
    surfaceVariant = CinemaColors.SurfaceFocused,
    onSurfaceVariant = CinemaColors.TextSecondary,
    error = CinemaColors.Danger
)

private val CinemaTypography = Typography(
    headlineMedium = TextStyle(
        fontSize = 26.sp,
        fontWeight = FontWeight.Bold,
        color = CinemaColors.TextPrimary
    ),
    titleLarge = TextStyle(
        fontSize = 21.sp,
        fontWeight = FontWeight.SemiBold,
        color = CinemaColors.TextPrimary
    ),
    titleMedium = TextStyle(
        fontSize = 17.sp,
        fontWeight = FontWeight.SemiBold,
        color = CinemaColors.TextPrimary
    ),
    bodyLarge = TextStyle(
        fontSize = 16.sp,
        color = CinemaColors.TextPrimary
    ),
    bodyMedium = TextStyle(
        fontSize = 14.sp,
        color = CinemaColors.TextSecondary
    ),
    labelLarge = TextStyle(
        fontSize = 15.sp,
        fontWeight = FontWeight.Medium,
        color = CinemaColors.TextPrimary
    )
)

@Composable
fun HomeCinemaTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = CinemaColorScheme,
        typography = CinemaTypography,
        content = content
    )
}
