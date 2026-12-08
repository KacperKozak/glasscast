package dev.glasscast.app.ime

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import dev.glasscast.app.core.settings.AppearanceStore
import dev.glasscast.app.launcher.home.WallpaperProceduralBackdrop
import dev.glasscast.app.ui.theme.GlassColors
import dev.glasscast.app.ui.theme.LocalGlassTint

/** Darkens the blurred wallpaper enough for bare key labels to stay readable. */
private val KeyboardScrim = Brush.verticalGradient(
    0f to GlassColors.GlassBase.copy(alpha = 0.52f),
    1f to GlassColors.GlassBase.copy(alpha = 0.70f),
)

/**
 * The launcher's wallpaper (custom photo, else its procedural backdrop), blurred, behind the
 * keys. It is laid out at full screen height and bottom-aligned, so the keyboard shows the
 * same slice of the wallpaper that sits under it on Home.
 */
@Composable
internal fun KeyboardWallpaper(appearanceStore: AppearanceStore, modifier: Modifier) {
    val enabled by appearanceStore.wallpaperEnabled.collectAsState()
    val version by appearanceStore.wallpaperVersion.collectAsState()
    val tint = LocalGlassTint.current.color
    var photo by remember { mutableStateOf<ImageBitmap?>(null) }
    // Small decode: it is blurred anyway.
    LaunchedEffect(enabled, version) { photo = if (enabled) appearanceStore.loadWallpaperPhoto(maxEdge = 720) else null }
    val screenHeightPx = LocalContext.current.resources.displayMetrics.heightPixels

    Box(modifier.clipToBounds()) {
        Box(
            Modifier
                .layout { measurable, constraints ->
                    val w = constraints.maxWidth
                    val h = constraints.maxHeight
                    val full = maxOf(screenHeightPx, h)
                    val placeable = measurable.measure(Constraints.fixed(w, full))
                    layout(w, h) { placeable.place(0, h - full) }
                }
                .blur(30.dp, BlurredEdgeTreatment.Unbounded),
        ) {
            val p = photo
            if (p != null) {
                Image(p, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            } else {
                WallpaperProceduralBackdrop(tint = tint, modifier = Modifier.fillMaxSize())
            }
        }
        Box(Modifier.fillMaxSize().background(KeyboardScrim))
    }
}
