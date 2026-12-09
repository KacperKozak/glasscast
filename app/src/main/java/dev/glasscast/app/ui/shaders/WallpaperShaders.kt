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
    WATER("water", "Water");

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
    val effect = RenderEffect.createRuntimeShaderEffect(this, "content")
    if (preset != WallpaperShaderPreset.FROSTED) return effect

    val radius = 12f * (width / 1080f).coerceAtLeast(0.35f) * strength
    val diffusion = RenderEffect.createBlurEffect(radius, radius, Shader.TileMode.CLAMP)
    return RenderEffect.createChainEffect(effect, diffusion)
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

private const val FROSTED_AGSL = """
half4 main(float2 fragCoord) {
    float scale = pixelScale();
    half4 glass = sampleWallpaper(fragCoord + tilt * (3.0 * scale * strength));
    float2 grainCell = floor(fragCoord / max(2.0 * scale * featureSize, 1.0));
    float grain = fract(52.9829189 * fract(dot(grainCell, float2(0.06711056, 0.00583715)))) - 0.5;
    float3 color = mix(float3(glass.rgb), float3(0.74) + tint * 0.10, 0.12 * strength)
        + grain * (0.033 * strength);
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

private const val CRACKED_AGSL = """
float segmentDistance(float2 p, float2 start, float2 end) {
    float2 line = end - start;
    float along = clamp(dot(p - start, line) / dot(line, line), 0.0, 1.0);
    return length(p - (start + line * along));
}

half4 main(float2 fragCoord) {
    float scale = pixelScale();
    float2 impact = resolution * float2(0.73, 0.35);
    float2 p = (fragCoord - impact) / (scale * featureSize);
    float2 a = float2(-91.0, -182.0);
    float2 b = float2(94.0, -128.0);
    float2 c = float2(147.0, 34.0);
    float2 d = float2(43.0, 151.0);
    float2 e = float2(-153.0, 138.0);
    float2 f = float2(-179.0, -29.0);

    // Keep the impact point and broken edges attached to the glass.
    float distance = min(segmentDistance(p, float2(0.0), a), segmentDistance(p, a, float2(-284.0, -730.0)));
    distance = min(distance, min(segmentDistance(p, float2(0.0), b), segmentDistance(p, b, float2(361.0, -440.0))));
    distance = min(distance, min(segmentDistance(p, float2(0.0), c), segmentDistance(p, c, float2(358.0, 184.0))));
    distance = min(distance, min(segmentDistance(p, float2(0.0), d), segmentDistance(p, d, float2(242.0, 703.0))));
    distance = min(distance, min(segmentDistance(p, float2(0.0), e), segmentDistance(p, e, float2(-492.0, 647.0))));
    distance = min(distance, min(segmentDistance(p, float2(0.0), f), segmentDistance(p, f, float2(-742.0, -231.0))));
    distance = min(distance, segmentDistance(p, a, b * 0.63));
    distance = min(distance, segmentDistance(p, b * 0.63, c * 0.79));
    distance = min(distance, segmentDistance(p, c * 0.79, d * 1.29));
    distance = min(distance, segmentDistance(p, d * 0.54, e * 0.67));
    distance = min(distance, segmentDistance(p, e * 0.67, f * 0.72));
    distance = min(distance, segmentDistance(p, f * 0.72, a));
    distance = min(distance, segmentDistance(p, e * 1.54, f * 1.71));

    float bevel = 1.0 - smoothstep(0.75, 4.7, distance);
    float seam = 1.0 - smoothstep(0.45, 1.9, distance);
    float2 outward = p / max(length(p), 1.0);
    float2 refraction = (outward * 8.0 + tilt * 6.0) * (bevel * scale * strength);
    half4 glass = sampleWallpaper(fragCoord + refraction);
    float light = 0.10 + 0.065 * dot(outward, float2(-0.5, -0.6) + tilt * 0.55);
    float3 color = float3(glass.rgb) * (1.0 - (bevel - seam) * (0.14 * strength))
        + (float3(0.78) + tint * 0.22) * (seam * light * strength);
    return half4(half3(clamp(color, 0.0, 1.0)), glass.a);
}
"""

private const val WATER_AGSL = """
uniform float wavePhase;

half4 main(float2 fragCoord) {
    float scale = pixelScale();
    float2 p = fragCoord / (175.0 * scale * featureSize);
    float waveX = p.x * 0.84 + p.y * 0.67 + sin(p.y * 0.8 - wavePhase * 3.0) * 1.1;
    float waveY = p.y * 1.42 - p.x * 0.39 + cos(p.x * 1.2 + wavePhase * 2.0) * 0.7;
    float2 slope = float2(
        sin(waveX - wavePhase * 4.0) * 0.61 + sin(waveY * 1.8 + wavePhase * 5.0) * 0.39,
        cos(waveY - wavePhase * 3.0) * 0.64 + cos(waveX * 1.7 + wavePhase * 4.0) * 0.36
    );
    float2 refraction = slope * (float2(19.0, 15.0) + tilt * 7.0) * (scale * strength);
    half4 glass = sampleWallpaper(fragCoord + refraction);
    float light = dot(slope, float2(-0.41, -0.56) + tilt * 0.32);
    float ridge = max(light, 0.0);
    float3 color = float3(glass.rgb) * (1.0 + min(light, 0.0) * (0.06 * strength))
        + (float3(0.78) + tint * 0.22) * ridge * ridge * (0.055 * strength);
    return half4(half3(clamp(color, 0.0, 1.0)), glass.a);
}
"""
