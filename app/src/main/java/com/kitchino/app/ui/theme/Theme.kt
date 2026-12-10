package com.kitchino.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color

// Фирменная палитра не зависит от обоев устройства.
internal val DarkColorScheme = darkColorScheme(
    primary = Color(0xFFAFE34B),
    onPrimary = Color(0xFF203600),
    primaryContainer = Color(0xFF345314),
    onPrimaryContainer = Color(0xFFD2F8A0),
    secondary = Color(0xFF8FDBA4),
    onSecondary = Color(0xFF07391F),
    secondaryContainer = Color(0xFF205233),
    onSecondaryContainer = Color(0xFFBAF2C8),
    tertiary = Color(0xFFFFB86B),
    onTertiary = Color(0xFF4B2800),
    tertiaryContainer = Color(0xFF673B10),
    onTertiaryContainer = Color(0xFFFFDDBA),
    background = Color(0xFF10170E),
    onBackground = Color(0xFFE8EDDE),
    surface = Color(0xFF10170E),
    onSurface = Color(0xFFE8EDDE),
    surfaceVariant = Color(0xFF3E4937),
    onSurfaceVariant = Color(0xFFC2CDB7),
    surfaceTint = Color(0xFFAFE34B),
    inverseSurface = Color(0xFFE8EDDE),
    inverseOnSurface = Color(0xFF283022),
    inversePrimary = Color(0xFF436B15),
    outline = Color(0xFF8C9882),
    outlineVariant = Color(0xFF3E4937),
    surfaceDim = Color(0xFF10170E),
    surfaceBright = Color(0xFF354030),
    surfaceContainerLowest = Color(0xFF0B1109),
    surfaceContainerLow = Color(0xFF182014),
    surfaceContainer = Color(0xFF1E281A),
    surfaceContainerHigh = Color(0xFF283323),
    surfaceContainerHighest = Color(0xFF333F2D),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6)
)

internal val LightColorScheme = lightColorScheme(
    primary = Color(0xFF436B15),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFD2F8A0),
    onPrimaryContainer = Color(0xFF172C00),
    secondary = Color(0xFF23683D),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFBAF2C8),
    onSecondaryContainer = Color(0xFF00210E),
    tertiary = Color(0xFF8A4900),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFFFDDBA),
    onTertiaryContainer = Color(0xFF2D1600),
    background = Color(0xFFFAFCEF),
    onBackground = Color(0xFF1A2315),
    surface = Color(0xFFFAFCEF),
    onSurface = Color(0xFF1A2315),
    surfaceVariant = Color(0xFFDFE8D2),
    onSurfaceVariant = Color(0xFF424D39),
    surfaceTint = Color(0xFF436B15),
    inverseSurface = Color(0xFF2F3929),
    inverseOnSurface = Color(0xFFF0F5E6),
    inversePrimary = Color(0xFFAFE34B),
    outline = Color(0xFF727F67),
    outlineVariant = Color(0xFFC2CDB7),
    surfaceDim = Color(0xFFD8DFCD),
    surfaceBright = Color(0xFFFAFCEF),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF3F7E8),
    surfaceContainer = Color(0xFFECF2E1),
    surfaceContainerHigh = Color(0xFFE5ECD9),
    surfaceContainerHighest = Color(0xFFDFE8D2),
    error = Color(0xFFBA1A1A),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF410002)
)

@Composable
fun KitchinoTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = colorScheme.background,
            contentColor = colorScheme.onBackground
        ) {
            content()
        }
    }
}
