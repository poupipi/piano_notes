package com.pianonotes.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

val IndigoPrimary = Color(0xFF4F46E5)
val IndigoLight = Color(0xFFE0E7FF)
val SkyBackground = Color(0xFFF5F8FF)
val CardSurface = Color(0xFFFFFFFF)
val SlateDark = Color(0xFF1E293B)
val SlateMuted = Color(0xFF64748B)
val EmeraldSuccess = Color(0xFF10B981)
val EmeraldSoft = Color(0xFFD1FAE5)
val AmberHint = Color(0xFFEA580C)
val AmberSoft = Color(0xFFFFEDD5)
val GoldStar = Color(0xFFF59E0B)
val GoldSoft = Color(0xFFFEF3C7)

private val PianoLightColors = lightColorScheme(
    primary = IndigoPrimary,
    onPrimary = Color.White,
    primaryContainer = IndigoLight,
    onPrimaryContainer = SlateDark,
    secondary = EmeraldSuccess,
    onSecondary = Color.White,
    tertiary = GoldStar,
    background = SkyBackground,
    onBackground = SlateDark,
    surface = CardSurface,
    onSurface = SlateDark,
    surfaceVariant = Color(0xFFEEF2FF),
    onSurfaceVariant = SlateMuted
)

private val PianoTypography = Typography(
    headlineLarge = TextStyle(
        fontSize = 30.sp,
        fontWeight = FontWeight.ExtraBold,
        letterSpacing = (-0.5).sp
    ),
    headlineMedium = TextStyle(
        fontSize = 24.sp,
        fontWeight = FontWeight.Bold
    ),
    titleLarge = TextStyle(
        fontSize = 20.sp,
        fontWeight = FontWeight.Bold
    ),
    titleMedium = TextStyle(
        fontSize = 16.sp,
        fontWeight = FontWeight.SemiBold
    ),
    bodyLarge = TextStyle(
        fontSize = 16.sp,
        fontWeight = FontWeight.Normal
    ),
    bodyMedium = TextStyle(
        fontSize = 14.sp,
        fontWeight = FontWeight.Normal
    )
)

@Composable
fun PianoNotesTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = PianoLightColors,
        typography = PianoTypography,
        content = content
    )
}
