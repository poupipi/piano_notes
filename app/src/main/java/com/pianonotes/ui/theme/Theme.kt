package com.pianonotes.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

// Festive Christmas Palette
val ChristmasRed = Color(0xFFC41E3A)
val ChristmasRedSoft = Color(0xFFFFE4E8)
val PineGreen = Color(0xFF146B3A)
val PineGreenLight = Color(0xFF1E8E4E)
val PineGreenSoft = Color(0xFFD9F7E5)
val FestiveGold = Color(0xFFF59E0B)
val FestiveGoldBright = Color(0xFFFFD54F)
val FestiveGoldSoft = Color(0xFFFFF4D1)
val SnowyBackground = Color(0xFFF4F8FF)
val WinterNight = Color(0xFF14213D)
val CardSurface = Color(0xFFFFFFFF)
val SlateDark = Color(0xFF1E293B)
val SlateMuted = Color(0xFF5B6B82)
val WarmAmber = Color(0xFFD97706)
val WarmAmberSoft = Color(0xFFFFEDD5)

private val ChristmasColorScheme = lightColorScheme(
    primary = ChristmasRed,
    onPrimary = Color.White,
    primaryContainer = ChristmasRedSoft,
    onPrimaryContainer = SlateDark,
    secondary = PineGreen,
    onSecondary = Color.White,
    secondaryContainer = PineGreenSoft,
    onSecondaryContainer = PineGreen,
    tertiary = FestiveGold,
    onTertiary = WinterNight,
    background = SnowyBackground,
    onBackground = SlateDark,
    surface = CardSurface,
    onSurface = SlateDark,
    surfaceVariant = Color(0xFFEAF1FB),
    onSurfaceVariant = SlateMuted
)

private val PianoTypography = Typography(
    headlineLarge = TextStyle(
        fontSize = 28.sp,
        fontWeight = FontWeight.ExtraBold,
        letterSpacing = (-0.4).sp
    ),
    headlineMedium = TextStyle(
        fontSize = 22.sp,
        fontWeight = FontWeight.Bold
    ),
    titleLarge = TextStyle(
        fontSize = 19.sp,
        fontWeight = FontWeight.Bold
    ),
    titleMedium = TextStyle(
        fontSize = 15.sp,
        fontWeight = FontWeight.SemiBold
    ),
    bodyLarge = TextStyle(
        fontSize = 15.sp,
        fontWeight = FontWeight.Normal
    ),
    bodyMedium = TextStyle(
        fontSize = 13.sp,
        fontWeight = FontWeight.Normal
    )
)

@Composable
fun PianoNotesTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = ChristmasColorScheme,
        typography = PianoTypography,
        content = content
    )
}
