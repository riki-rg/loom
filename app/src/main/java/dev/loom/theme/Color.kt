package dev.loom.theme

import androidx.compose.ui.graphics.Color

/**
 * Midnight Loom. One identity, hand-authored for dark and light — not generated from a seed,
 * because a seed cannot say "coral primary, amber secondary, emerald tertiary" on purpose.
 */
object Loom {
    // Dark
    val ObsidianCanvas = Color(0xFF0C0D12)
    val SlateSurface = Color(0xFF14161F)
    val SlateSurfaceHigh = Color(0xFF1D202C)
    val SlateSurfaceHighest = Color(0xFF272B3A)
    val SlateOutline = Color(0xFF33384A)
    val SlateOutlineVariant = Color(0xFF232735)

    val CoralSilk = Color(0xFFFF6B4A)
    val WarmAmber = Color(0xFFF59E0B)
    val SoftCream = Color(0xFFF6F4EF)
    val MutedSilver = Color(0xFFA0A5B8)

    // Light
    val IvoryCanvas = Color(0xFFFAF8F4)
    val IvorySurface = Color(0xFFF2EFE9)
    val IvorySurfaceHigh = Color(0xFFE7E2D8)
    val IvorySurfaceHighest = Color(0xFFDCD6CA)
    val InkCharcoal = Color(0xFF151720)
    val InkMuted = Color(0xFF5D6275)
    val AmberDeep = Color(0xFFC86D00)
    val CoralDeep = Color(0xFFD9482B)

    // Source accents: a track's colour says where it came from.
    val YouTubeCrimson = Color(0xFFFF3B4E)
    val SpotifyEmerald = Color(0xFF1ED760)
    val SoundCloudTangerine = Color(0xFFFF6A00)
    val DeezerViolet = Color(0xFFA238FF)
}

/** Radius ladder. Every rounded shape in the app is one of these seven. */
object Radius {
    const val Badge = 6
    const val Thumb = 10
    const val Field = 12
    const val Row = 14
    const val Card = 18
    const val Hero = 24
    const val Artwork = 28
}
