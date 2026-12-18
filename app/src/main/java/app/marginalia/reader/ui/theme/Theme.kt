package app.marginalia.reader.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily

// Warm paper and ink. Restrained colour: the quote is the focus.
private val LightColors = lightColorScheme(
    primary = Color(0xFF7A3E2B),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFF3DDD2),
    onPrimaryContainer = Color(0xFF3A1508),
    secondary = Color(0xFF5E6B4E),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFE4E8D6),
    onSecondaryContainer = Color(0xFF1C2412),
    tertiary = Color(0xFF4F5F73),
    onTertiary = Color(0xFFFFFFFF),
    background = Color(0xFFF7F3EA),
    onBackground = Color(0xFF2B2622),
    surface = Color(0xFFFFFCF6),
    onSurface = Color(0xFF2B2622),
    surfaceVariant = Color(0xFFEDE6D8),
    onSurfaceVariant = Color(0xFF5C544A),
    surfaceDim = Color(0xFFE5DED1),
    surfaceBright = Color(0xFFFFFCF6),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFFAF6EE),
    surfaceContainer = Color(0xFFF2ECE1),
    surfaceContainerHigh = Color(0xFFEDE6D9),
    surfaceContainerHighest = Color(0xFFE7E0D2),
    outline = Color(0xFF8C8276),
    outlineVariant = Color(0xFFDCD3C4),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFFE6AE96),
    onPrimary = Color(0xFF4A1E0F),
    primaryContainer = Color(0xFF63301F),
    onPrimaryContainer = Color(0xFFF8DED3),
    secondary = Color(0xFFC3CDB0),
    onSecondary = Color(0xFF2D3622),
    secondaryContainer = Color(0xFF434D36),
    onSecondaryContainer = Color(0xFFE0E8CC),
    tertiary = Color(0xFFB5C6DD),
    onTertiary = Color(0xFF1F3043),
    background = Color(0xFF1B1916),
    onBackground = Color(0xFFECE6DA),
    surface = Color(0xFF22201C),
    onSurface = Color(0xFFECE6DA),
    surfaceVariant = Color(0xFF3A352E),
    onSurfaceVariant = Color(0xFFCFC6B8),
    surfaceDim = Color(0xFF1B1916),
    surfaceBright = Color(0xFF3B3833),
    surfaceContainerLowest = Color(0xFF151411),
    surfaceContainerLow = Color(0xFF211F1B),
    surfaceContainer = Color(0xFF26231F),
    surfaceContainerHigh = Color(0xFF302D28),
    surfaceContainerHighest = Color(0xFF3B3833),
    outline = Color(0xFF9A9083),
    outlineVariant = Color(0xFF4A443C),
)

private val base = Typography()

private val MarginaliaTypography = Typography(
    displaySmall = base.displaySmall.copy(fontFamily = FontFamily.Serif),
    headlineLarge = base.headlineLarge.copy(fontFamily = FontFamily.Serif),
    headlineMedium = base.headlineMedium.copy(fontFamily = FontFamily.Serif),
    headlineSmall = base.headlineSmall.copy(fontFamily = FontFamily.Serif),
)

/** Reader-controlled typography for quote text (serif or sans, and size on top of system scaling). */
data class ReadingPrefs(val serif: Boolean = true, val scale: Float = 1f)

val LocalReadingPrefs = staticCompositionLocalOf { ReadingPrefs() }

@Composable
fun MarginaliaTheme(darkTheme: Boolean, content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        typography = MarginaliaTypography,
        content = content,
    )
}
