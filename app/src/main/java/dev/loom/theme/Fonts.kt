package dev.loom.theme

import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import dev.loom.R

/**
 * Space Grotesk for display, Plus Jakarta Sans for everything else, JetBrains Mono for numbers.
 * All three ship as variable fonts; the weight axis is set explicitly because the static cuts are
 * not published alongside them.
 */
@OptIn(ExperimentalTextApi::class)
private fun variable(id: Int, weight: Int) = Font(
    resId = id,
    weight = FontWeight(weight),
    style = FontStyle.Normal,
    variationSettings = FontVariation.Settings(FontVariation.weight(weight)),
)

val SpaceGrotesk = FontFamily(
    variable(R.font.space_grotesk_variable, 400),
    variable(R.font.space_grotesk_variable, 500),
    variable(R.font.space_grotesk_variable, 600),
    variable(R.font.space_grotesk_variable, 700),
)

val PlusJakartaSans = FontFamily(
    variable(R.font.plus_jakarta_sans_variable, 400),
    variable(R.font.plus_jakarta_sans_variable, 500),
    variable(R.font.plus_jakarta_sans_variable, 600),
    variable(R.font.plus_jakarta_sans_variable, 700),
)

val JetBrainsMono = FontFamily(
    variable(R.font.jetbrains_mono_variable, 400),
    variable(R.font.jetbrains_mono_variable, 500),
)
