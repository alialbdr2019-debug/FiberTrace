package com.oilfield.fibertrace.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

// Oil-field high-contrast telecom palette
val NavyPrimary = Color(0xFF0F2537)
val NavyContainer = Color(0xFF1A3A54)
val SafetyAmber = Color(0xFFE67E22)
val SafetyAmberLight = Color(0xFFFFF0E0)
val SignalTeal = Color(0xFF0E8A7D)
val SignalTealLight = Color(0xFFE0F5F2)
val FaultRed = Color(0xFFD32F2F)
val FaultRedLight = Color(0xFFFDECEC)
val HealthyGreen = Color(0xFF1E8449)
val HealthyGreenLight = Color(0xFFE6F4EC)
val WarningGold = Color(0xFFC77700)
val WarningGoldLight = Color(0xFFFFF6DF)
val SlateText = Color(0xFF475569)
val SurfaceLight = Color(0xFFF3F5F8)
val CardBorderLight = Color(0xFFDDE3EA)

private val LightColorScheme = lightColorScheme(
    primary = NavyPrimary,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFDCE6F0),
    onPrimaryContainer = NavyPrimary,
    secondary = SignalTeal,
    onSecondary = Color.White,
    secondaryContainer = SignalTealLight,
    onSecondaryContainer = Color(0xFF064E46),
    tertiary = SafetyAmber,
    onTertiary = Color.White,
    tertiaryContainer = SafetyAmberLight,
    onTertiaryContainer = Color(0xFF6B3507),
    background = SurfaceLight,
    onBackground = Color(0xFF0F172A),
    surface = Color.White,
    onSurface = Color(0xFF0F172A),
    surfaceVariant = Color(0xFFE9EEF3),
    onSurfaceVariant = SlateText,
    outline = CardBorderLight,
    error = FaultRed,
    onError = Color.White,
    errorContainer = FaultRedLight,
    onErrorContainer = Color(0xFF7F1D1D)
)

private val DarkColorScheme = darkColorScheme(
    primary = Color(0xFF7FB3D5),
    onPrimary = Color(0xFF081927),
    primaryContainer = NavyContainer,
    onPrimaryContainer = Color(0xFFDCEBF7),
    secondary = Color(0xFF4FD1C5),
    onSecondary = Color(0xFF04302C),
    secondaryContainer = Color(0xFF0E443E),
    onSecondaryContainer = Color(0xFFB2F5EA),
    tertiary = Color(0xFFF5A65B),
    onTertiary = Color(0xFF3E1F00),
    tertiaryContainer = Color(0xFF5A310B),
    onTertiaryContainer = Color(0xFFFFDFC0),
    background = Color(0xFF0B141D),
    onBackground = Color(0xFFE6EDF3),
    surface = Color(0xFF13202C),
    onSurface = Color(0xFFE6EDF3),
    surfaceVariant = Color(0xFF1E3040),
    onSurfaceVariant = Color(0xFF9FB2C5),
    outline = Color(0xFF2B4156),
    error = Color(0xFFF87171),
    onError = Color(0xFF450A0A),
    errorContainer = Color(0xFF5C1919),
    onErrorContainer = Color(0xFFFECACA)
)

@Composable
fun FiberTraceTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    MaterialTheme(
        colorScheme = colorScheme,
        content = content
    )
}
