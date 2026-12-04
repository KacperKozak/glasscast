package dev.glasscast.app.ui.shaders

import android.graphics.RuntimeShader
import android.os.Build
import androidx.annotation.RequiresApi

/** Interactive AGSL shader presets for the Wallpaper Shader Lab & Home background. */
enum class WallpaperShaderPreset(val id: String, val label: String) {
    NONE("none", "None"),
    LIQUID("liquid", "Liquid"),
    LENS("lens", "Lens"),
    AURORA("aurora", "Aurora"),
    FLUTED("fluted", "Fluted");

    companion object {
        fun byId(id: String?): WallpaperShaderPreset =
            entries.firstOrNull { it.id == id } ?: LIQUID
    }
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
fun createWallpaperShader(preset: WallpaperShaderPreset): RuntimeShader? =
    when (preset) {
        WallpaperShaderPreset.NONE -> null
        WallpaperShaderPreset.LIQUID -> RuntimeShader(LIQUID_AGSL)
        WallpaperShaderPreset.LENS -> RuntimeShader(LENS_AGSL)
        WallpaperShaderPreset.AURORA -> RuntimeShader(AURORA_AGSL)
        WallpaperShaderPreset.FLUTED -> RuntimeShader(FLUTED_AGSL)
    }

/**
 * Expanding refractive water/glass ripple on tap + smooth liquid wake under the finger,
 * with subtle RGB chromatic dispersion and a tint-colored specular highlight.
 */
private const val LIQUID_AGSL = """
uniform shader content;
uniform float2 resolution;
uniform float time;
uniform float2 touch;
uniform float touchStrength;
uniform float2 rippleOrigin;
uniform float rippleAge;
uniform float3 tint;

half4 main(float2 fragCoord) {
    float minDim = max(min(resolution.x, resolution.y), 1.0);
    float2 maxCoord = max(resolution - float2(1.0), float2(1.0));

    // Expanding tap shockwave
    float2 rDelta = fragCoord - rippleOrigin;
    float rDist = length(rDelta) / minDim;
    float rDirLen = max(length(rDelta), 0.001);
    float2 rDir = rDelta / rDirLen;
    float waveFront = rippleAge * 0.85;
    float ring = exp(-pow((rDist - waveFront) * 11.0, 2.0)) * exp(-rippleAge * 1.9);
    float rippleWave = sin((rDist - waveFront) * 44.0) * ring;

    // Continuous liquid wake around active touch
    float2 tDelta = fragCoord - touch;
    float tDist = length(tDelta) / minDim;
    float tDirLen = max(length(tDelta), 0.001);
    float2 tDir = tDelta / tDirLen;
    float wakeEnv = exp(-tDist * 4.8) * touchStrength;
    float wakeWave = sin(tDist * 30.0 - time * 7.5) * wakeEnv;

    // Gentle ambient breathing motion
    float2 uv = fragCoord / max(resolution, float2(1.0));
    float2 drift = float2(
        sin(uv.y * 5.0 + time * 0.7) * 2.0,
        cos(uv.x * 5.0 - time * 0.6) * 2.0
    );

    float2 disp = rDir * (rippleWave * 28.0) + tDir * (wakeWave * 22.0) + drift;
    float2 chroma = (rDir * abs(rippleWave) + tDir * wakeEnv) * 4.5;

    half r = content.eval(clamp(fragCoord + disp + chroma, float2(0.0), maxCoord)).r;
    half g = content.eval(clamp(fragCoord + disp, float2(0.0), maxCoord)).g;
    half b = content.eval(clamp(fragCoord + disp - chroma, float2(0.0), maxCoord)).b;
    half a = content.eval(clamp(fragCoord + disp, float2(0.0), maxCoord)).a;

    float spec = clamp(max(rippleWave, 0.0) * 0.45 + wakeEnv * 0.22, 0.0, 0.55);
    float3 color = float3(r, g, b) + tint * spec;
    return half4(half3(color), a);
}
"""

/**
 * Physical convex glass lens following the finger: magnifies and refracts the photo underneath
 * with chromatic edge dispersion and a crisp tint-lit Fresnel rim.
 */
private const val LENS_AGSL = """
uniform shader content;
uniform float2 resolution;
uniform float time;
uniform float2 touch;
uniform float touchStrength;
uniform float2 rippleOrigin;
uniform float rippleAge;
uniform float3 tint;

half4 main(float2 fragCoord) {
    float minDim = max(min(resolution.x, resolution.y), 1.0);
    float2 maxCoord = max(resolution - float2(1.0), float2(1.0));

    // Gently orbit the center when idle so the lens is immediately discoverable
    float2 idleCenter = resolution * 0.5 + float2(cos(time * 0.8), sin(time * 1.1)) * (minDim * 0.14);
    float2 center = mix(idleCenter, touch, clamp(touchStrength, 0.0, 1.0));

    float radius = minDim * mix(0.24, 0.34, touchStrength);
    float2 delta = fragCoord - center;
    float dist = length(delta);
    float normDist = dist / max(radius, 1.0);

    float inside = 1.0 - smoothstep(0.86, 1.02, normDist);
    float dome = sqrt(max(1.0 - min(normDist * normDist, 1.0), 0.0));

    // Spherical magnification + edge refraction
    float2 sampleCoord = center + delta * mix(1.0, 0.62 + 0.38 * (1.0 - dome), inside);
    float2 dir = delta / max(dist, 0.001);
    float edgeBand = smoothstep(0.55, 0.98, normDist) * inside;
    float2 chroma = dir * (edgeBand * 6.0);

    half r = content.eval(clamp(sampleCoord + chroma, float2(0.0), maxCoord)).r;
    half g = content.eval(clamp(sampleCoord, float2(0.0), maxCoord)).g;
    half b = content.eval(clamp(sampleCoord - chroma, float2(0.0), maxCoord)).b;
    half a = content.eval(clamp(sampleCoord, float2(0.0), maxCoord)).a;

    // Fresnel rim + top-left specular glint
    float rim = exp(-pow((normDist - 0.94) * 16.0, 2.0));
    float2 lightDir = normalize(float2(-0.6, -0.8));
    float glint = pow(max(dot(dir, lightDir), 0.0), 6.0) * edgeBand;

    float3 color = float3(r, g, b);
    color += tint * (rim * 0.42 + glint * 0.35 + inside * 0.04);
    return half4(half3(color), a);
}
"""

/**
 * Organic animated aurora ribbons colored by the active GlassCast tint that flow across the
 * image and bend/brighten toward the finger.
 */
private const val AURORA_AGSL = """
uniform shader content;
uniform float2 resolution;
uniform float time;
uniform float2 touch;
uniform float touchStrength;
uniform float2 rippleOrigin;
uniform float rippleAge;
uniform float3 tint;

half4 main(float2 fragCoord) {
    float2 safeRes = max(resolution, float2(1.0));
    float2 maxCoord = max(resolution - float2(1.0), float2(1.0));
    float2 uv = fragCoord / safeRes;
    float2 tUv = touch / safeRes;

    // Pull ribbon phase slightly toward touch
    float2 toTouch = uv - tUv;
    float tDist = length(toTouch);
    float pull = exp(-tDist * 3.8) * touchStrength;

    float w1 = sin(uv.x * 4.2 + time * 0.9 + sin(uv.y * 3.1 - time * 0.5) * 1.4 - pull * 2.2);
    float w2 = cos(uv.x * 2.8 - uv.y * 3.6 - time * 0.65 + pull * 3.0);
    float band1 = exp(-pow((uv.y - 0.48 - w1 * 0.16) * 5.2, 2.0));
    float band2 = exp(-pow((uv.y - 0.58 - w2 * 0.18) * 4.5, 2.0));

    float2 warp = float2(w1, w2) * (6.0 + pull * 14.0);
    half4 base = content.eval(clamp(fragCoord + warp, float2(0.0), maxCoord));

    // Secondary complementary hue shift from tint
    float3 altTint = float3(tint.b * 0.85 + 0.15, tint.r * 0.7 + 0.2, tint.g * 0.85 + 0.15);
    float3 glow = tint * (band1 * 0.46 + pull * 0.32) + altTint * (band2 * 0.32);

    // Screen-like soft additive blend so dark photos stay rich
    float3 rgb = float3(base.rgb) + glow * (1.0 - float3(base.rgb) * 0.55);
    return half4(half3(clamp(rgb, 0.0, 1.0)), base.a);
}
"""

/**
 * Vertical fluted glass ribs that refract the photo and smoothly part into crystal-clear focus
 * around the user's finger.
 */
private const val FLUTED_AGSL = """
uniform shader content;
uniform float2 resolution;
uniform float time;
uniform float2 touch;
uniform float touchStrength;
uniform float2 rippleOrigin;
uniform float rippleAge;
uniform float3 tint;

half4 main(float2 fragCoord) {
    float minDim = max(min(resolution.x, resolution.y), 1.0);
    float2 maxCoord = max(resolution - float2(1.0), float2(1.0));

    // Clear window opens around the finger while touching
    float tDist = length(fragCoord - touch) / minDim;
    float clearMask = exp(-pow(tDist * 3.2, 2.0)) * touchStrength;
    float fluteAmount = 1.0 - clearMask;

    float ribFreq = 0.095;
    float phase = fragCoord.x * ribFreq + sin(time * 0.45) * 1.2;
    float ribWave = sin(phase);
    float ribHighlight = pow(max(cos(phase), 0.0), 8.0) * 0.14 * fluteAmount;

    float2 offset = float2(ribWave * 15.0 * fluteAmount, 0.0);
    float2 chroma = float2(2.4 * fluteAmount, 0.0);

    half r = content.eval(clamp(fragCoord + offset + chroma, float2(0.0), maxCoord)).r;
    half g = content.eval(clamp(fragCoord + offset, float2(0.0), maxCoord)).g;
    half b = content.eval(clamp(fragCoord + offset - chroma, float2(0.0), maxCoord)).b;
    half a = content.eval(clamp(fragCoord + offset, float2(0.0), maxCoord)).a;

    float3 color = float3(r, g, b) + tint * (ribHighlight + clearMask * 0.08);
    return half4(half3(color), a);
}
"""
