package dev.glasscast.app.launcher.settings

import android.content.Context
import android.graphics.BitmapFactory
import android.graphics.RenderEffect
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.glasscast.app.ui.shaders.WallpaperShaderPreset
import dev.glasscast.app.ui.shaders.createWallpaperShader
import dev.glasscast.app.ui.theme.GlassColors
import dev.glasscast.app.ui.theme.GlassShapes
import dev.glasscast.app.ui.theme.LocalGlassTint
import dev.glasscast.app.ui.theme.Motion
import dev.glasscast.app.ui.theme.SegmentedTextRow
import dev.glasscast.app.ui.theme.hairline
import dev.glasscast.app.ui.theme.quietFill
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val PreviewShape = RoundedCornerShape(18.dp)

/**
 * Interactive AGSL shader playground inside Settings > Appearance.
 * Lets the user pick any photo (via Android Photo Picker, zero permissions) or use a built-in
 * backdrop and touch/drag to test GPU shaders live.
 */
@Composable
internal fun ShaderLab(isActive: Boolean) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val tint = LocalGlassTint.current.color

    var preset by remember { mutableStateOf(WallpaperShaderPreset.LIQUID) }
    var photo by remember { mutableStateOf<ImageBitmap?>(null) }

    val photoPicker = rememberLauncherForActivityResult(PickVisualMedia()) { uri ->
        if (uri != null) {
            scope.launch {
                val decoded = loadScaledBitmap(context, uri, maxEdge = 1080)
                if (decoded != null) photo = decoded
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
                Text("Shader Lab", color = GlassColors.TextPrimary, fontSize = 15.sp)
                Text(
                    if (photo != null) "Custom photo · touch & drag" else "Interactive AGSL preview",
                    color = GlassColors.TextSubtle,
                    fontSize = 12.5.sp,
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                if (photo != null) {
                    Text(
                        "Reset",
                        color = GlassColors.TextSubtle,
                        fontSize = 13.sp,
                        modifier = Modifier
                            .clip(GlassShapes.Pill)
                            .clickable { photo = null }
                            .padding(horizontal = 6.dp, vertical = 4.dp),
                    )
                }
                Text(
                    "Pick photo",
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
            photo = photo,
            tint = tint,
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
            onSelect = { preset = WallpaperShaderPreset.entries[it] },
            compact = true,
            modifier = Modifier.padding(horizontal = SettingsInset - 4.dp),
        )
    }
}

@Composable
private fun ShaderPreviewCanvas(
    preset: WallpaperShaderPreset,
    photo: ImageBitmap?,
    tint: Color,
    isActive: Boolean,
    modifier: Modifier = Modifier,
) {
    val supportsAgsl = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
    var size by remember { mutableStateOf(IntSize.Zero) }
    var timeSeconds by remember { mutableFloatStateOf(0f) }
    var touching by remember { mutableStateOf(false) }
    var hasInteracted by remember { mutableStateOf(false) }
    var touchPos by remember { mutableStateOf(Offset.Zero) }
    var rippleOrigin by remember { mutableStateOf(Offset.Zero) }
    var rippleStartTime by remember { mutableFloatStateOf(-10f) }

    val touchStrength by animateFloatAsState(
        targetValue = if (touching) 1f else 0f,
        animationSpec = Motion.Settle,
        label = "shaderTouch",
    )
    val hintAlpha by animateFloatAsState(
        targetValue = if (hasInteracted) 0f else 1f,
        animationSpec = Motion.Settle,
        label = "shaderHint",
    )

    // Tick at display refresh rate only while Settings is visible.
    LaunchedEffect(isActive, supportsAgsl) {
        if (!isActive || !supportsAgsl) return@LaunchedEffect
        var startNanos = -1L
        while (true) {
            withFrameNanos { nanos ->
                if (startNanos < 0L) startNanos = nanos
                timeSeconds = (nanos - startNanos) / 1_000_000_000f
            }
        }
    }

    val shader = remember(preset, supportsAgsl) {
        if (supportsAgsl) createWallpaperShader(preset) else null
    }

    Box(
        modifier = modifier
            .clip(PreviewShape)
            .hairline(PreviewShape, alpha = 0.14f)
            .onSizeChanged { newSize ->
                size = newSize
                if (!hasInteracted && newSize.width > 0 && newSize.height > 0) {
                    val center = Offset(newSize.width * 0.5f, newSize.height * 0.5f)
                    touchPos = center
                    rippleOrigin = center
                }
            }
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    down.consume()
                    touching = true
                    hasInteracted = true
                    touchPos = down.position
                    rippleOrigin = down.position
                    rippleStartTime = timeSeconds
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed) {
                            change.consume()
                            break
                        }
                        change.consume()
                        touchPos = change.position
                    }
                    touching = false
                }
            },
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer {
                    if (supportsAgsl && shader != null && size.width > 0 && size.height > 0) {
                        shader.setFloatUniform("resolution", size.width.toFloat(), size.height.toFloat())
                        shader.setFloatUniform("time", timeSeconds)
                        shader.setFloatUniform("touch", touchPos.x, touchPos.y)
                        shader.setFloatUniform("touchStrength", touchStrength)
                        shader.setFloatUniform("rippleOrigin", rippleOrigin.x, rippleOrigin.y)
                        shader.setFloatUniform("rippleAge", (timeSeconds - rippleStartTime).coerceAtLeast(0f))
                        shader.setFloatUniform("tint", tint.red, tint.green, tint.blue)
                        renderEffect = RenderEffect
                            .createRuntimeShaderEffect(shader, "content")
                            .asComposeRenderEffect()
                    }
                },
        ) {
            if (photo != null) {
                Image(
                    bitmap = photo,
                    contentDescription = "Wallpaper shader preview",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                ProceduralBackdrop(tint = tint, modifier = Modifier.fillMaxSize())
            }
        }

        if (!supportsAgsl) {
            Text(
                "Requires Android 13+",
                color = GlassColors.TextMuted,
                fontSize = 12.sp,
                modifier = Modifier
                    .align(Alignment.Center)
                    .quietFill(GlassShapes.Pill, alpha = 0.55f)
                    .padding(horizontal = 12.dp, vertical = 6.dp),
            )
        } else if (hintAlpha > 0.01f) {
            Text(
                "Touch or drag to interact",
                color = GlassColors.TextPrimary.copy(alpha = 0.78f * hintAlpha),
                fontSize = 11.5.sp,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(12.dp)
                    .quietFill(GlassShapes.Pill, alpha = 0.36f * hintAlpha)
                    .padding(horizontal = 10.dp, vertical = 4.dp),
            )
        }
    }
}

/** High-contrast dark abstract backdrop so refraction and lens shaders read vividly out of the box. */
@Composable
private fun ProceduralBackdrop(tint: Color, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        drawRect(
            brush = Brush.linearGradient(
                colors = listOf(Color(0xFF0A0D14), Color(0xFF131826), Color(0xFF090B10)),
                start = Offset.Zero,
                end = Offset(size.width, size.height),
            ),
        )
        // Accent orb top-left
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(tint.copy(alpha = 0.55f), Color.Transparent),
                center = Offset(size.width * 0.28f, size.height * 0.32f),
                radius = size.minDimension * 0.68f,
            ),
            radius = size.minDimension * 0.68f,
            center = Offset(size.width * 0.28f, size.height * 0.32f),
        )
        // Warm secondary orb bottom-right
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Color(0xFFF4A261).copy(alpha = 0.38f), Color.Transparent),
                center = Offset(size.width * 0.76f, size.height * 0.72f),
                radius = size.minDimension * 0.62f,
            ),
            radius = size.minDimension * 0.62f,
            center = Offset(size.width * 0.76f, size.height * 0.72f),
        )
        // Subtle architectural grid lines so refraction/lens distortion is crisp and unmistakable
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

private suspend fun loadScaledBitmap(
    context: Context,
    uri: Uri,
    maxEdge: Int,
): ImageBitmap? = withContext(Dispatchers.IO) {
    runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, bounds)
        }
        val longest = maxOf(bounds.outWidth, bounds.outHeight)
        if (longest <= 0) return@runCatching null
        var sample = 1
        while (longest / (sample * 2) >= maxEdge) sample *= 2
        val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sample }
        context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, decodeOpts)?.asImageBitmap()
        }
    }.getOrNull()
}
