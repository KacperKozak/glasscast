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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import dev.glasscast.app.core.settings.AppearanceStore
import dev.glasscast.app.ui.shaders.WallpaperShaderPreset
import dev.glasscast.app.ui.shaders.createWallpaperShader
import dev.glasscast.app.ui.shaders.rememberWallpaperWavePhase
import dev.glasscast.app.ui.shaders.wallpaperEffect
import dev.glasscast.app.ui.theme.LocalGlassTint
import dev.glasscast.app.ui.theme.Motion

private const val MaxWallpaperBlurPx = 72f

/**
 * Full-screen custom wallpaper with glass optics and blur synchronized with [blurProgress].
 */
@Composable
internal fun LauncherWallpaperLayer(
    appearanceStore: AppearanceStore,
    blurProgress: () -> Float,
    isActive: Boolean,
    modifier: Modifier = Modifier,
) {
    val preset by appearanceStore.wallpaperShader.collectAsState()
    val strengthPercent by appearanceStore.wallpaperStrength.collectAsState()
    val featureSizePercent by appearanceStore.wallpaperFeatureSize.collectAsState()
    val gyroEnabled by appearanceStore.wallpaperGyro.collectAsState()
    val wallpaperVersion by appearanceStore.wallpaperVersion.collectAsState()
    val tint = LocalGlassTint.current.color

    var photo by remember { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(wallpaperVersion) {
        photo = appearanceStore.loadWallpaperPhoto(maxEdge = 1920)
    }

    val tilt by rememberWallpaperTilt(enabled = gyroEnabled, isActive = isActive)
    val overscanScale by animateFloatAsState(
        targetValue = if (gyroEnabled) 1.09f else 1f,
        animationSpec = Motion.Settle,
        label = "wallpaperOverscan",
    )

    val shader = remember(preset) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) createWallpaperShader(preset) else null
    }
    val isWater = preset == WallpaperShaderPreset.WATER
    val strength = strengthPercent / 100f
    val wavePhase by rememberWallpaperWavePhase(
        animate = isWater && shader != null && strength > 0f && isActive,
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .graphicsLayer {
                val blurPx = (blurProgress().coerceIn(0f, 1f) * MaxWallpaperBlurPx)
                val shaderEffect = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                    shader != null && strength > 0f && size.width > 0f && size.height > 0f
                ) {
                    shader.wallpaperEffect(
                        preset = preset,
                        width = size.width,
                        height = size.height,
                        tilt = tilt,
                        tint = tint,
                        strength = strength,
                        featureSize = featureSizePercent / 100f,
                        wavePhase = if (isWater) wavePhase else null,
                    )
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
                translationX = tilt.x * maxShiftX
                translationY = tilt.y * maxShiftY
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
