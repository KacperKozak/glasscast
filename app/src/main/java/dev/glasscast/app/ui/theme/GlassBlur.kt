package dev.glasscast.app.ui.theme

import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect

private val SearchGlass = HazeStyle(
    backgroundColor = GlassColors.GlassBase.copy(alpha = 0.50f),
    tint = HazeTint(GlassColors.Scrim),
    blurRadius = 36.dp,
    noiseFactor = 0f,
    fallbackTint = HazeTint(GlassColors.GlassBase.copy(alpha = 0.94f)),
)

/** Full-screen frosted layer behind the search overlay. */
internal fun Modifier.searchGlass(state: HazeState) = hazeEffect(state, SearchGlass)
