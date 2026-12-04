package dev.glasscast.app.launcher.home

import android.graphics.RenderEffect
import android.graphics.Shader
import android.os.Build
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import dev.glasscast.app.core.settings.AppearanceStore
import dev.glasscast.app.ui.shaders.WallpaperShaderPreset
import dev.glasscast.app.ui.shaders.createWallpaperShader
import dev.glasscast.app.ui.theme.LocalGlassTint
import dev.glasscast.app.ui.theme.Motion

private const val MaxWallpaperBlurPx = 72f

/**
 * Non-consuming touch observer state fed from the root launcher container so the live wallpaper
 * shader reacts to real Home taps and gesture-folder drags without interfering with any gesture.
 */
class WallpaperTouchState {
    var touching by mutableStateOf(false)
    var position by mutableStateOf(Offset.Zero)
    var rippleOrigin by mutableStateOf(Offset.Zero)
    var rippleStartTime by mutableFloatStateOf(-10f)
    var currentTime by mutableFloatStateOf(0f)

    fun onDown(pos: Offset) {
        touching = true
        position = pos
        rippleOrigin = pos
        rippleStartTime = currentTime
    }

    fun onMove(pos: Offset) {
        position = pos
    }

    fun onUp() {
        touching = false
    }
}

/** Observes pointer movement in [PointerEventPass.Initial] without consuming any event. */
fun Modifier.observeWallpaperTouch(
    enabled: Boolean,
    state: WallpaperTouchState,
): Modifier = if (!enabled) {
    this
} else {
    pointerInput(state) {
        awaitPointerEventScope {
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                val active = event.changes.firstOrNull { it.pressed }
                if (active != null) {
                    if (!state.touching) state.onDown(active.position) else state.onMove(active.position)
                } else if (state.touching) {
                    state.onUp()
                }
            }
        }
    }
}

/**
 * Full-screen custom wallpaper rendered behind [LauncherHome] when enabled in Settings.
 * Supports both clean photo mode ([WallpaperShaderPreset.NONE]) and live interactive AGSL shaders,
 * plus smooth GPU blur synchronized with [blurProgress] when Search/Settings/Edit overlays open.
 */
@Composable
internal fun LauncherWallpaperLayer(
    appearanceStore: AppearanceStore,
    touchState: WallpaperTouchState,
    blurProgress: () -> Float,
    pauseAnimation: Boolean,
    modifier: Modifier = Modifier,
) {
    val preset by appearanceStore.wallpaperShader.collectAsState()
    val gyroEnabled by appearanceStore.wallpaperGyro.collectAsState()
    val wallpaperVersion by appearanceStore.wallpaperVersion.collectAsState()
    val tint = LocalGlassTint.current.color

    var photo by remember { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(wallpaperVersion) {
        photo = appearanceStore.loadWallpaperPhoto(maxEdge = 1920)
    }

    var resumed by remember { mutableStateOf(true) }
    LifecycleResumeEffect(Unit) {
        resumed = true
        onPauseOrDispose { resumed = false }
    }

    val parallax by rememberGyroParallax(enabled = gyroEnabled && resumed && !pauseAnimation)
    val overscanScale by animateFloatAsState(
        targetValue = if (gyroEnabled) 1.09f else 1f,
        animationSpec = Motion.Settle,
        label = "wallpaperOverscan",
    )

    val supportsAgsl = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
    val shaderActive = supportsAgsl && preset != WallpaperShaderPreset.NONE
    var size by remember { mutableStateOf(IntSize.Zero) }

    val touchStrength by animateFloatAsState(
        targetValue = if (touchState.touching) 1f else 0f,
        animationSpec = Motion.Settle,
        label = "homeWallpaperTouch",
    )

    // Only tick display frames while resumed, not covered by Settings, and using a live shader.
    LaunchedEffect(resumed, pauseAnimation, shaderActive) {
        if (!resumed || pauseAnimation || !shaderActive) return@LaunchedEffect
        val baseTime = touchState.currentTime
        var startNanos = -1L
        while (true) {
            withFrameNanos { nanos ->
                if (startNanos < 0L) startNanos = nanos
                touchState.currentTime = baseTime + (nanos - startNanos) / 1_000_000_000f
            }
        }
    }

    val shader = remember(preset, supportsAgsl) {
        if (supportsAgsl) createWallpaperShader(preset) else null
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .onSizeChanged { newSize ->
                size = newSize
                if (touchState.position == Offset.Zero && newSize.width > 0 && newSize.height > 0) {
                    val center = Offset(newSize.width * 0.5f, newSize.height * 0.5f)
                    touchState.position = center
                    touchState.rippleOrigin = center
                }
            }
            .graphicsLayer {
                val blurPx = (blurProgress().coerceIn(0f, 1f) * MaxWallpaperBlurPx)
                val shaderEffect = if (shaderActive && shader != null && size.width > 0 && size.height > 0) {
                    shader.setFloatUniform("resolution", size.width.toFloat(), size.height.toFloat())
                    shader.setFloatUniform("time", touchState.currentTime)
                    shader.setFloatUniform("touch", touchState.position.x, touchState.position.y)
                    shader.setFloatUniform("touchStrength", touchStrength)
                    shader.setFloatUniform("rippleOrigin", touchState.rippleOrigin.x, touchState.rippleOrigin.y)
                    shader.setFloatUniform(
                        "rippleAge",
                        (touchState.currentTime - touchState.rippleStartTime).coerceAtLeast(0f),
                    )
                    shader.setFloatUniform("tint", tint.red, tint.green, tint.blue)
                    RenderEffect.createRuntimeShaderEffect(shader, "content")
                } else {
                    null
                }
                val blurEffect = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && blurPx >= 1f) {
                    RenderEffect.createBlurEffect(blurPx, blurPx, Shader.TileMode.CLAMP)
                } else {
                    null
                }
                val combined = when {
                    blurEffect != null && shaderEffect != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
                        RenderEffect.createChainEffect(blurEffect, shaderEffect)
                    blurEffect != null -> blurEffect
                    shaderEffect != null -> shaderEffect
                    else -> null
                }
                renderEffect = combined?.asComposeRenderEffect()
            },
    ) {
        val parallaxModifier = Modifier
            .fillMaxSize()
            .graphicsLayer {
                scaleX = overscanScale
                scaleY = overscanScale
                val maxShiftX = minOf(18.dp.toPx(), size.width * (overscanScale - 1f) * 0.48f)
                val maxShiftY = minOf(18.dp.toPx(), size.height * (overscanScale - 1f) * 0.48f)
                translationX = parallax.x * maxShiftX
                translationY = parallax.y * maxShiftY
            }
        if (photo != null) {
            Image(
                bitmap = photo!!,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = parallaxModifier,
            )
        } else {
            WallpaperProceduralBackdrop(tint = tint, modifier = parallaxModifier)
        }
    }
}

/** High-contrast dark abstract backdrop used when no custom photo is selected. */
@Composable
internal fun WallpaperProceduralBackdrop(tint: Color, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        drawRect(
            brush = Brush.linearGradient(
                colors = listOf(Color(0xFF0A0D14), Color(0xFF131826), Color(0xFF090B10)),
                start = Offset.Zero,
                end = Offset(size.width, size.height),
            ),
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(tint.copy(alpha = 0.55f), Color.Transparent),
                center = Offset(size.width * 0.28f, size.height * 0.32f),
                radius = size.minDimension * 0.68f,
            ),
            radius = size.minDimension * 0.68f,
            center = Offset(size.width * 0.28f, size.height * 0.32f),
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Color(0xFFF4A261).copy(alpha = 0.38f), Color.Transparent),
                center = Offset(size.width * 0.76f, size.height * 0.72f),
                radius = size.minDimension * 0.62f,
            ),
            radius = size.minDimension * 0.62f,
            center = Offset(size.width * 0.76f, size.height * 0.72f),
        )
        val step = 28.dp.toPx()
        val lineColor = Color.White.copy(alpha = 0.09f)
        var x = step
        while (x < size.width) {
            drawLine(lineColor, Offset(x, 0f), Offset(x, size.height), strokeWidth = 1f)
            x += step
        }
        var y = step
        while (y < size.height) {
            drawLine(lineColor, Offset(0f, y), Offset(size.width, y), strokeWidth = 1f)
            y += step
        }
    }
}
