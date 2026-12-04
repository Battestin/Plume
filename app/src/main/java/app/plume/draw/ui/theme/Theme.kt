package app.plume.draw.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val Accent = Color(0xFF3D7BFF)

private val Dark = darkColorScheme(
    primary = Accent,
    onPrimary = Color.White,
    primaryContainer = Color(0xFF2B3A5C),
    onPrimaryContainer = Color(0xFFECEDEF),
    secondary = Color(0xFF9DBBFF),
    background = Color(0xFF1A1B1F),
    onBackground = Color(0xFFECEDEF),
    surface = Color(0xFF24262B),
    onSurface = Color(0xFFECEDEF),
    surfaceVariant = Color(0xFF2E3036),
    onSurfaceVariant = Color(0xFFB4B7BF),
    surfaceContainer = Color(0xFF24262B),
    surfaceContainerLowest = Color(0xFF1E2024),
    surfaceContainerLow = Color(0xFF27292E),
    surfaceContainerHigh = Color(0xFF2B2D33),
    surfaceContainerHighest = Color(0xFF34363D),
    outline = Color(0xFF4A4D55),
    outlineVariant = Color(0xFF34363D),
    error = Color(0xFFFF8A80),
)

private val Light = lightColorScheme(
    primary = Color(0xFF2557D6),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFDCE6FF),
    onPrimaryContainer = Color(0xFF0E1E45),
    secondary = Color(0xFF3D5A99),
    background = Color(0xFFE9EAEE),
    onBackground = Color(0xFF1A1B1F),
    surface = Color(0xFFF8F8FA),
    onSurface = Color(0xFF1A1B1F),
    surfaceVariant = Color(0xFFE4E5EA),
    onSurfaceVariant = Color(0xFF4A4D55),
    surfaceContainer = Color(0xFFF8F8FA),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF3F3F6),
    surfaceContainerHigh = Color(0xFFEFEFF3),
    surfaceContainerHighest = Color(0xFFE4E5EA),
    outline = Color(0xFF8A8D95),
    outlineVariant = Color(0xFFD0D2D8),
)

/** Follows the system dark mode setting; the app never forces a theme on the system. */
@Composable
fun PlumeTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (isSystemInDarkTheme()) Dark else Light,
        content = content,
    )
}
