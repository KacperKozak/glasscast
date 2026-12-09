package dev.glasscast.app.launcher.settings

import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.glasscast.app.core.settings.AppearanceStore
import dev.glasscast.app.core.settings.WallpaperFeatureSizeRange
import dev.glasscast.app.launcher.home.WallpaperProceduralBackdrop
import dev.glasscast.app.launcher.home.rememberWallpaperTilt
import dev.glasscast.app.ui.shaders.WallpaperShaderPreset
import dev.glasscast.app.ui.shaders.createWallpaperShader
import dev.glasscast.app.ui.shaders.rememberWallpaperWavePhase
import dev.glasscast.app.ui.shaders.wallpaperEffect
import dev.glasscast.app.ui.theme.GlassColors
import dev.glasscast.app.ui.theme.GlassShapes
import dev.glasscast.app.ui.theme.LocalGlassTint
import dev.glasscast.app.ui.theme.Motion
import dev.glasscast.app.ui.theme.SegmentedTextRow
import dev.glasscast.app.ui.theme.hairline
import dev.glasscast.app.ui.theme.quietFill
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

private val PreviewShape = RoundedCornerShape(18.dp)

/**
 * Wallpaper preview and controls inside Settings > Appearance.
 * Persists a custom photo (via Android Photo Picker, zero permissions), lets the user toggle
 * Home wallpaper usage on/off, and switch between clean photo ("None") and glass styles.
 */
@Composable
internal fun ShaderLab(
    appearanceStore: AppearanceStore,
    isActive: Boolean,
) {
    val scope = rememberCoroutineScope()
    val tint = LocalGlassTint.current.color

    val supportsAgsl = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
    val enabled by appearanceStore.wallpaperEnabled.collectAsState()
    val preset by appearanceStore.wallpaperShader.collectAsState()
    val savedStrength by appearanceStore.wallpaperStrength.collectAsState()
    var strengthPercent by remember(savedStrength) { mutableFloatStateOf(savedStrength.toFloat()) }
    val savedFeatureSize by appearanceStore.wallpaperFeatureSize.collectAsState()
    var featureSizePercent by remember(savedFeatureSize) { mutableFloatStateOf(savedFeatureSize.toFloat()) }
    val canAdjustEffect = supportsAgsl && preset != WallpaperShaderPreset.NONE
    val gyroEnabled by appearanceStore.wallpaperGyro.collectAsState()
    val wallpaperVersion by appearanceStore.wallpaperVersion.collectAsState()

    var photo by remember { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(wallpaperVersion) {
        photo = appearanceStore.loadWallpaperPhoto(maxEdge = 1080)
    }

    val photoPicker = rememberLauncherForActivityResult(PickVisualMedia()) { uri ->
        if (uri != null) {
            scope.launch {
                val saved = appearanceStore.saveWallpaperPhoto(uri)
                if (saved && !enabled) {
                    appearanceStore.setWallpaperEnabled(true)
                }
            }
        }
    }

    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = SettingsInset, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text("Wallpaper & Shaders", color = GlassColors.TextPrimary, fontSize = 15.sp)
                Text(
                    when {
                        !enabled -> "Using system wallpaper"
                        preset == WallpaperShaderPreset.NONE || savedStrength == 0 || !supportsAgsl ->
                            "Active on Home · no effect"
                        else -> "Active on Home · ${preset.label}"
                    },
                    color = GlassColors.TextSubtle,
                    fontSize = 12.5.sp,
                )
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (photo != null) {
                    Text(
                        "Reset",
                        color = GlassColors.TextSubtle,
                        fontSize = 13.sp,
                        modifier = Modifier
                            .clip(GlassShapes.Pill)
                            .clickable {
                                scope.launch { appearanceStore.clearWallpaperPhoto() }
                            }
                            .padding(horizontal = 6.dp, vertical = 4.dp),
                    )
                }
                Text(
                    if (photo != null) "Change" else "Pick photo",
                    color = tint,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier
                        .clip(GlassShapes.Pill)
                        .clickable {
                            photoPicker.launch(PickVisualMediaRequest(PickVisualMedia.ImageOnly))
                        }
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                )
            }
        }

        ShaderPreviewCanvas(
            preset = preset,
            strength = strengthPercent / 100f,
            featureSize = featureSizePercent / 100f,
            photo = photo,
            tint = tint,
            gyroEnabled = gyroEnabled,
            isActive = isActive,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = SettingsInset)
                .height(216.dp),
        )

        Spacer(Modifier.height(10.dp))

        SegmentedTextRow(
            options = WallpaperShaderPreset.entries.map { it.label },
            selectedIndex = preset.ordinal,
            onSelect = { appearanceStore.setWallpaperShader(WallpaperShaderPreset.entries[it]) },
            compact = true,
            wrap = true,
            modifier = Modifier.padding(horizontal = SettingsInset - 4.dp),
        )

        Column(Modifier.fillMaxWidth().padding(horizontal = SettingsInset, vertical = 6.dp)) {
            WallpaperSlider(
                label = "Strength",
                value = strengthPercent,
                valueRange = 0f..100f,
                enabled = canAdjustEffect,
                tint = tint,
                onValueChange = { strengthPercent = it },
                onValueChangeFinished = {
                    val rounded = strengthPercent.roundToInt()
                    strengthPercent = rounded.toFloat()
                    appearanceStore.setWallpaperStrength(rounded)
                },
            )
            WallpaperSlider(
                label = "Feature size",
                value = featureSizePercent,
                valueRange = WallpaperFeatureSizeRange.first.toFloat()..WallpaperFeatureSizeRange.last.toFloat(),
                enabled = canAdjustEffect,
                tint = tint,
                onValueChange = { featureSizePercent = it },
                onValueChangeFinished = {
                    val rounded = featureSizePercent.roundToInt()
                    featureSizePercent = rounded.toFloat()
                    appearanceStore.setWallpaperFeatureSize(rounded)
                },
            )
        }

        Spacer(Modifier.height(6.dp))

        Row(
            Modifier
                .fillMaxWidth()
                .clickable(role = Role.Switch) { appearanceStore.setWallpaperEnabled(!enabled) }
                .padding(horizontal = SettingsInset, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text("Use on Home", color = GlassColors.TextPrimary, fontSize = 14.5.sp)
                Text(
                    if (enabled) "Replaces system wallpaper behind GlassCast" else "Off · keeps your Android wallpaper",
                    color = GlassColors.TextSubtle,
                    fontSize = 12.sp,
                )
            }
            MinimalSwitch(checked = enabled, accent = tint)
        }

        Row(
            Modifier
                .fillMaxWidth()
                .clickable(role = Role.Switch) { appearanceStore.setWallpaperGyro(!gyroEnabled) }
                .padding(horizontal = SettingsInset, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text("Gyro depth", color = GlassColors.TextPrimary, fontSize = 14.5.sp)
                Text(
                    if (gyroEnabled) "Wallpaper responds as you tilt" else "Off · tilt motion paused",
                    color = GlassColors.TextSubtle,
                    fontSize = 12.sp,
                )
            }
            MinimalSwitch(checked = gyroEnabled, accent = tint)
        }
    }
}

@Composable
private fun WallpaperSlider(
    label: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    enabled: Boolean,
    tint: Color,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, color = GlassColors.TextPrimary, fontSize = 14.5.sp)
        Text("${value.roundToInt()}%", color = GlassColors.TextPrimary, fontSize = 12.sp)
    }
    Slider(
        value = value,
        onValueChange = onValueChange,
        onValueChangeFinished = onValueChangeFinished,
        modifier = Modifier.fillMaxWidth().semantics { contentDescription = label },
        enabled = enabled,
        valueRange = valueRange,
        colors = SliderDefaults.colors(
            thumbColor = tint,
            activeTrackColor = tint,
            inactiveTrackColor = Color.White.copy(alpha = 0.16f),
        ),
    )
}

@Composable
private fun MinimalSwitch(checked: Boolean, accent: Color) {
    val thumbOffset by animateDpAsState(
        targetValue = if (checked) 18.dp else 2.dp,
        animationSpec = Motion.SettleDp,
        label = "switchThumb",
    )
    val trackColor by animateColorAsState(
        targetValue = if (checked) accent.copy(alpha = 0.28f) else Color.White.copy(alpha = 0.08f),
        label = "switchTrack",
    )
    val thumbColor by animateColorAsState(
        targetValue = if (checked) accent else GlassColors.TextMuted,
        label = "switchDot",
    )
    Box(
        Modifier
            .size(width = 40.dp, height = 24.dp)
            .clip(GlassShapes.Pill)
            .background(trackColor)
            .hairline(GlassShapes.Pill, alpha = if (checked) 0.34f else 0.14f),
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(
            Modifier
                .offset(x = thumbOffset)
                .size(20.dp)
                .clip(CircleShape)
                .background(thumbColor),
        )
    }
}

@Composable
private fun ShaderPreviewCanvas(
    preset: WallpaperShaderPreset,
    strength: Float,
    featureSize: Float,
    photo: ImageBitmap?,
    tint: Color,
    gyroEnabled: Boolean,
    isActive: Boolean,
    modifier: Modifier = Modifier,
) {
    var visible by remember { mutableStateOf(false) }
    val isVisible = isActive && visible
    val tilt by rememberWallpaperTilt(enabled = gyroEnabled, isActive = isVisible)
    val overscanScale by animateFloatAsState(
        targetValue = if (gyroEnabled) 1.09f else 1f,
        animationSpec = Motion.Settle,
        label = "previewOverscan",
    )

    val shader = remember(preset) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) createWallpaperShader(preset) else null
    }
    val isWater = preset == WallpaperShaderPreset.WATER
    val wavePhase by rememberWallpaperWavePhase(
        animate = isWater && shader != null && strength > 0f && isVisible,
    )

    Box(
        modifier = modifier
            .onGloballyPositioned { visible = !it.boundsInWindow().isEmpty }
            .clip(PreviewShape)
            .hairline(PreviewShape, alpha = 0.14f),
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer {
                    renderEffect = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                        shader != null && strength > 0f && size.width > 0f && size.height > 0f
                    ) {
                        shader.wallpaperEffect(
                            preset = preset,
                            width = size.width,
                            height = size.height,
                            tilt = tilt,
                            tint = tint,
                            strength = strength,
                            featureSize = featureSize,
                            wavePhase = if (isWater) wavePhase else null,
                        ).asComposeRenderEffect()
                    } else {
                        null
                    }
                },
        ) {
            val parallaxModifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = overscanScale
                    scaleY = overscanScale
                    val maxShiftX = minOf(10.dp.toPx(), this.size.width * (overscanScale - 1f) * 0.48f)
                    val maxShiftY = minOf(10.dp.toPx(), this.size.height * (overscanScale - 1f) * 0.48f)
                    translationX = tilt.x * maxShiftX
                    translationY = tilt.y * maxShiftY
                }
            if (photo != null) {
                Image(
                    bitmap = photo,
                    contentDescription = "Wallpaper shader preview",
                    contentScale = ContentScale.Crop,
                    modifier = parallaxModifier,
                )
            } else {
                WallpaperProceduralBackdrop(tint = tint, modifier = parallaxModifier)
            }
        }

        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU && preset != WallpaperShaderPreset.NONE) {
            Text(
                "Effects require Android 13+",
                color = GlassColors.TextMuted,
                fontSize = 12.sp,
                modifier = Modifier
                    .align(Alignment.Center)
                    .quietFill(GlassShapes.Pill, alpha = 0.55f)
                    .padding(horizontal = 12.dp, vertical = 6.dp),
            )
        }
    }
}
