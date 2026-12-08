package dev.loom.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import dev.loom.core.Source

enum class Mode { SYSTEM, LIGHT, DARK, AMOLED }

/** Only the mode is a choice now; the palette is the app's identity, not a setting. */
data class ThemeState(val mode: Mode = Mode.DARK)

val LocalThemeState = staticCompositionLocalOf { ThemeState() }

/** Per-source accent, so a badge or border says where a track came from. */
@Immutable
data class SourceColors(
    val youtubeMusic: Color = Loom.YouTubeCrimson,
    val spotify: Color = Loom.SpotifyEmerald,
    val soundCloud: Color = Loom.SoundCloudTangerine,
    val deezer: Color = Loom.DeezerViolet,
) {
    fun accentFor(source: Source): Color = when (source) {
        Source.YT_MUSIC -> youtubeMusic
        Source.SPOTIFY -> spotify
        Source.SOUNDCLOUD -> soundCloud
        Source.DEEZER -> deezer
    }
}

val LocalSourceColors = staticCompositionLocalOf { SourceColors() }

private val MidnightDark = darkColorScheme(
    primary = Loom.CoralSilk,
    onPrimary = Loom.ObsidianCanvas,
    primaryContainer = Color(0xFF3A1F18),
    onPrimaryContainer = Color(0xFFFFDAD2),
    secondary = Loom.WarmAmber,
    onSecondary = Loom.ObsidianCanvas,
    secondaryContainer = Color(0xFF35260C),
    onSecondaryContainer = Color(0xFFFFE5B4),
    tertiary = Loom.SpotifyEmerald,
    onTertiary = Loom.ObsidianCanvas,
    background = Loom.ObsidianCanvas,
    onBackground = Loom.SoftCream,
    surface = Loom.SlateSurface,
    onSurface = Loom.SoftCream,
    surfaceVariant = Loom.SlateSurfaceHigh,
    onSurfaceVariant = Loom.MutedSilver,
    surfaceContainerLowest = Loom.ObsidianCanvas,
    surfaceContainerLow = Loom.SlateSurface,
    surfaceContainer = Loom.SlateSurfaceHigh,
    surfaceContainerHigh = Loom.SlateSurfaceHighest,
    outline = Loom.SlateOutline,
    outlineVariant = Loom.SlateOutlineVariant,
    error = Loom.YouTubeCrimson,
    onError = Color.White,
)

/** AMOLED: same palette, surfaces go to true black. */
private val MidnightAmoled = MidnightDark.copy(
    background = Color.Black,
    surface = Color.Black,
    surfaceContainerLowest = Color.Black,
    surfaceContainerLow = Color(0xFF0A0B0F),
    surfaceContainer = Color(0xFF121319),
)

private val IvoryLight = lightColorScheme(
    primary = Loom.CoralDeep,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFFFDAD2),
    onPrimaryContainer = Color(0xFF3E0A00),
    secondary = Loom.AmberDeep,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFFFE7C2),
    onSecondaryContainer = Color(0xFF2D1600),
    tertiary = Color(0xFF14833B),
    onTertiary = Color.White,
    background = Loom.IvoryCanvas,
    onBackground = Loom.InkCharcoal,
    surface = Loom.IvorySurface,
    onSurface = Loom.InkCharcoal,
    surfaceVariant = Loom.IvorySurfaceHigh,
    onSurfaceVariant = Loom.InkMuted,
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Loom.IvorySurface,
    surfaceContainer = Loom.IvorySurfaceHigh,
    surfaceContainerHigh = Loom.IvorySurfaceHighest,
    outline = Color(0xFFB5AF9F),
    outlineVariant = Color(0xFFD7D1C4),
    error = Color(0xFFBA1A1A),
    onError = Color.White,
)

/** Numbers, durations, bitrates: anything that should not jitter as it counts up. */
val LoomMono = TextStyle(
    fontFamily = JetBrainsMono,
    fontWeight = FontWeight.Medium,
    fontSize = 12.sp,
    lineHeight = 16.sp,
    letterSpacing = 0.2.sp,
)

private val LoomType = Typography(
    displaySmall = TextStyle(
        fontFamily = SpaceGrotesk,
        fontSize = 32.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.5).sp,
        lineHeight = 38.sp,
    ),
    headlineMedium = TextStyle(
        fontFamily = SpaceGrotesk,
        fontSize = 26.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.3).sp,
        lineHeight = 32.sp,
    ),
    headlineSmall = TextStyle(
        fontFamily = SpaceGrotesk,
        fontSize = 22.sp,
        fontWeight = FontWeight.SemiBold,
        lineHeight = 28.sp,
    ),
    titleLarge = TextStyle(
        fontFamily = SpaceGrotesk,
        fontSize = 20.sp,
        fontWeight = FontWeight.SemiBold,
        lineHeight = 26.sp,
    ),
    titleMedium = TextStyle(
        fontFamily = PlusJakartaSans,
        fontSize = 16.sp,
        fontWeight = FontWeight.SemiBold,
        lineHeight = 22.sp,
    ),
    titleSmall = TextStyle(
        fontFamily = PlusJakartaSans,
        fontSize = 14.sp,
        fontWeight = FontWeight.Medium,
        lineHeight = 20.sp,
    ),
    bodyLarge = TextStyle(
        fontFamily = PlusJakartaSans,
        fontSize = 16.sp,
        fontWeight = FontWeight.Normal,
        lineHeight = 24.sp,
    ),
    bodyMedium = TextStyle(
        fontFamily = PlusJakartaSans,
        fontSize = 14.sp,
        fontWeight = FontWeight.Normal,
        lineHeight = 20.sp,
    ),
    bodySmall = TextStyle(
        fontFamily = PlusJakartaSans,
        fontSize = 12.sp,
        fontWeight = FontWeight.Normal,
        lineHeight = 16.sp,
    ),
    labelLarge = TextStyle(
        fontFamily = PlusJakartaSans,
        fontSize = 14.sp,
        fontWeight = FontWeight.SemiBold,
        lineHeight = 20.sp,
    ),
    labelMedium = TextStyle(
        fontFamily = PlusJakartaSans,
        fontSize = 12.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 0.4.sp,
        lineHeight = 16.sp,
    ),
    labelSmall = TextStyle(
        fontFamily = PlusJakartaSans,
        fontSize = 11.sp,
        fontWeight = FontWeight.Medium,
        letterSpacing = 0.4.sp,
        lineHeight = 14.sp,
    ),
)

@Composable
fun LoomTheme(state: ThemeState, content: @Composable () -> Unit) {
    val dark = when (state.mode) {
        Mode.SYSTEM -> isSystemInDarkTheme()
        Mode.LIGHT -> false
        Mode.DARK, Mode.AMOLED -> true
    }
    val scheme = when {
        state.mode == Mode.AMOLED -> MidnightAmoled
        dark -> MidnightDark
        else -> IvoryLight
    }
    CompositionLocalProvider(
        LocalThemeState provides state,
        LocalSourceColors provides SourceColors(),
    ) {
        MaterialTheme(colorScheme = scheme, typography = LoomType, content = content)
    }
}
