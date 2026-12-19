package org.swisseph.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

// the blue of the former drawer (#4682B4) and of the title bar (#004A7F)
private val LightColors = lightColorScheme(
    primary = Color(0xFF004A7F),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFCFE5FA),
    onPrimaryContainer = Color(0xFF00304F),
    secondary = Color(0xFF33658F),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFD6E5F3),
    onSecondaryContainer = Color(0xFF0F2F48),
    tertiary = Color(0xFF8A5A00),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFFE2B5),
    onTertiaryContainer = Color(0xFF3D2700),
    background = Color(0xFFF7FAFD),
    onBackground = Color(0xFF17202A),
    surface = Color(0xFFF7FAFD),
    onSurface = Color(0xFF17202A),
    surfaceVariant = Color(0xFFDFE7EF),
    onSurfaceVariant = Color(0xFF45525F),
    outline = Color(0xFF74818E),
    outlineVariant = Color(0xFFC4CFD9),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFF0F5FA),
    surfaceContainer = Color(0xFFEAF1F7),
    surfaceContainerHigh = Color(0xFFE3EBF3),
    surfaceContainerHighest = Color(0xFFDCE6EF),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF97D2FF),
    onPrimary = Color(0xFF003352),
    primaryContainer = Color(0xFF004A7F),
    onPrimaryContainer = Color(0xFFCFE5FA),
    secondary = Color(0xFFA9CBE8),
    onSecondary = Color(0xFF0F2F48),
    secondaryContainer = Color(0xFF274963),
    onSecondaryContainer = Color(0xFFD6E5F3),
    tertiary = Color(0xFFF3BF6B),
    onTertiary = Color(0xFF412D00),
    tertiaryContainer = Color(0xFF5E4200),
    onTertiaryContainer = Color(0xFFFFE2B5),
    background = Color(0xFF0F161D),
    onBackground = Color(0xFFDEE6EE),
    surface = Color(0xFF0F161D),
    onSurface = Color(0xFFDEE6EE),
    surfaceVariant = Color(0xFF3B4752),
    onSurfaceVariant = Color(0xFFBCC8D4),
    outline = Color(0xFF87939F),
    outlineVariant = Color(0xFF3B4752),
    surfaceContainerLowest = Color(0xFF0A1016),
    surfaceContainerLow = Color(0xFF151E27),
    surfaceContainer = Color(0xFF1A242E),
    surfaceContainerHigh = Color(0xFF222D38),
    surfaceContainerHighest = Color(0xFF2B3743),
)

@Composable
fun SwissEphTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (isSystemInDarkTheme()) DarkColors else LightColors, content = content)
}
