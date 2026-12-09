package dev.glasscast.app.ui.shaders

import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color

/** Wallpaper effects shared by Home and Shader Lab. */
enum class WallpaperShaderPreset(val id: String, val label: String) {
    NONE("none", "None"),
    FLUTED("fluted", "Fluted"),
    HAMMERED("hammered", "Hammered"),
    FROSTED("frosted", "Frosted"),
    PRISMATIC("prismatic", "Prismatic"),
    CRACKED("cracked", "Cracked"),
    WATER("water", "Water"),
    RAIN_GLASS("rain_glass", "Rain Glass"),
    CROSS_REEDED("cross_reeded", "Cross Reeded"),
    GLASS_BLOCKS("glass_blocks", "Glass Blocks");

    companion object {
        fun byId(id: String?): WallpaperShaderPreset =
            entries.firstOrNull { it.id == id } ?: FLUTED
    }
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
fun createWallpaperShader(preset: WallpaperShaderPreset): RuntimeShader? {
    val optics = when (preset) {
        WallpaperShaderPreset.NONE -> return null
        WallpaperShaderPreset.FLUTED -> FLUTED_AGSL
        WallpaperShaderPreset.HAMMERED -> HAMMERED_AGSL
        WallpaperShaderPreset.FROSTED -> FROSTED_AGSL
        WallpaperShaderPreset.PRISMATIC -> PRISMATIC_AGSL
        WallpaperShaderPreset.CRACKED -> CRACKED_AGSL
        WallpaperShaderPreset.WATER -> WATER_AGSL
        WallpaperShaderPreset.RAIN_GLASS -> RAIN_GLASS_AGSL
        WallpaperShaderPreset.CROSS_REEDED -> CROSS_REEDED_AGSL
        WallpaperShaderPreset.GLASS_BLOCKS -> GLASS_BLOCKS_AGSL
    }
    return RuntimeShader(WALLPAPER_UNIFORMS + optics)
}

/** Binds the same optics in the preview and on Home. */
@RequiresApi(Build.VERSION_CODES.TIRAMISU)
internal fun RuntimeShader.wallpaperEffect(
    preset: WallpaperShaderPreset,
    width: Float,
    height: Float,
    tilt: Offset,
    tint: Color,
    strength: Float,
    featureSize: Float,
    wavePhase: Float?,
): RenderEffect {
    setFloatUniform("resolution", width, height)
    setFloatUniform("tilt", tilt.x, tilt.y)
    setFloatUniform("tint", tint.red, tint.green, tint.blue)
    setFloatUniform("strength", strength)
    setFloatUniform("featureSize", featureSize)
    if (wavePhase != null) setFloatUniform("wavePhase", wavePhase)
    val optics = RenderEffect.createRuntimeShaderEffect(this, "content")
    if (preset == WallpaperShaderPreset.FROSTED) {
        val radius = width * 0.025f * strength
        val diffusion = RenderEffect.createBlurEffect(radius, radius, Shader.TileMode.CLAMP)
        return RenderEffect.createChainEffect(optics, diffusion)
    }
    return optics
}

private const val WALLPAPER_UNIFORMS = """
uniform shader content;
uniform float2 resolution;
uniform float2 tilt;
uniform float3 tint;
uniform float strength;
uniform float featureSize;

float pixelScale() {
    return max(resolution.x / 1080.0, 0.35);
}

half4 sampleWallpaper(float2 point) {
    return content.eval(clamp(point, float2(0.5), max(resolution - 0.5, float2(0.5))));
}

half4 refractWallpaper(float2 point, float2 offset) {
    // Ease outward bends into the pane boundary before they hit the texture clamp.
    float2 room = mix(point - 0.5, resolution - 0.5 - point, step(0.0, offset));
    float2 edgeFade = smoothstep(float2(0.0), max(abs(offset) * 2.0, 1.0), room);
    return sampleWallpaper(point + offset * edgeFade);
}
"""

private const val FLUTED_AGSL = """
half4 main(float2 fragCoord) {
    float ribFreq = 0.095;
    float phase = fragCoord.x * (ribFreq / featureSize) + tilt.x * 1.2;
    float ribWave = sin(phase);
    float ribHighlight = pow(max(cos(phase), 0.0), 8.0) * (0.14 * strength);

    float2 offset = float2(ribWave * 15.0, 0.0) * strength;
    float2 chroma = float2(2.4, 0.0) * strength;

    half4 glass = sampleWallpaper(fragCoord + offset);
    half r = sampleWallpaper(fragCoord + offset + chroma).r;
    half b = sampleWallpaper(fragCoord + offset - chroma).b;

    float3 color = float3(r, glass.g, b) + tint * ribHighlight;
    return half4(half3(color), glass.a);
}
"""

private const val HAMMERED_AGSL = """
half4 main(float2 fragCoord) {
    float scale = pixelScale();
    float2 p = fragCoord / (64.0 * scale * featureSize);
    // Two unevenly coupled waves give the pane shallow, irregular dimples.
    float2 slope = float2(
        sin(p.x * 4.1 + sin(p.y * 2.8) * 1.4) * 0.65
            + sin(p.x * 6.2 + p.y * 3.4) * 0.35,
        cos(p.y * 3.7 + cos(p.x * 2.3) * 1.5) * 0.65
            + cos(p.y * 5.3 - p.x * 2.6) * 0.35
    );
    float2 refraction = slope * (float2(12.0, 10.0) + tilt * 3.5) * (scale * strength);
    half4 glass = sampleWallpaper(fragCoord + refraction);
    float light = dot(slope, float2(-0.4, -0.55) + tilt * 0.25);
    float ridge = max(light, 0.0);
    float3 color = float3(glass.rgb) * (1.0 + min(light, 0.0) * (0.08 * strength))
        + (float3(0.7) + tint * 0.3) * ridge * ridge * (0.09 * strength);
    return half4(half3(clamp(color, 0.0, 1.0)), glass.a);
}
"""

private const val PRISMATIC_AGSL = """
half4 main(float2 fragCoord) {
    float scale = pixelScale();
    float2 axes = float2(
        dot(fragCoord, float2(0.8, 0.6)),
        dot(fragCoord, float2(-0.8, 0.6))
    );
    float2 facet = fract(axes / (float2(112.0, 92.0) * scale * featureSize));
    float2 nearestEdge = min(facet, 1.0 - facet);
    float bevel = 1.0 - smoothstep(0.008, 0.07, min(nearestEdge.x, nearestEdge.y));
    float2 faces = facet - 0.5;
    float2 p = fragCoord + float2(faces.x - faces.y, faces.x + faces.y)
        * (20.0 * scale * strength) * (float2(1.0) + tilt * 0.45);
    float2 spectrum = float2(3.0, 1.4) * (bevel * scale * strength);
    half4 glass = sampleWallpaper(p);
    float3 color = float3(sampleWallpaper(p + spectrum).r, glass.g, sampleWallpaper(p - spectrum).b);
    float light = 0.04 + dot(faces, float2(0.06, -0.09) + tilt * 0.04);
    color += (float3(0.65) + tint * 0.35) * (bevel * light * strength);
    return half4(half3(clamp(color, 0.0, 1.0)), glass.a);
}
"""
