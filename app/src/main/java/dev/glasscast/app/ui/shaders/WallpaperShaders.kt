package dev.glasscast.app.ui.shaders

import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.ui.graphics.Color

/** Wallpaper effects shared by Home and Shader Lab. */
enum class WallpaperShaderPreset(val id: String, val label: String) {
    NONE("none", "None"),
    FLUTED("fluted", "Fluted");

    companion object {
        fun byId(id: String?): WallpaperShaderPreset =
            entries.firstOrNull { it.id == id } ?: FLUTED
    }
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
fun createWallpaperShader(preset: WallpaperShaderPreset): RuntimeShader? =
    when (preset) {
        WallpaperShaderPreset.NONE -> null
        WallpaperShaderPreset.FLUTED -> RuntimeShader(FLUTED_AGSL)
    }

/** Binds the same optics in the preview and on Home. */
@RequiresApi(Build.VERSION_CODES.TIRAMISU)
internal fun RuntimeShader.flutedWallpaperEffect(
    width: Float,
    height: Float,
    tilt: Float,
    tint: Color,
): RenderEffect {
    setFloatUniform("resolution", width, height)
    setFloatUniform("tilt", tilt)
    setFloatUniform("tint", tint.red, tint.green, tint.blue)
    return RenderEffect.createRuntimeShaderEffect(this, "content")
}

private const val FLUTED_AGSL = """
uniform shader content;
uniform float2 resolution;
uniform float tilt;
uniform float3 tint;

half4 main(float2 fragCoord) {
    float2 maxCoord = max(resolution - float2(1.0), float2(1.0));
    float ribFreq = 0.095;
    float phase = fragCoord.x * ribFreq + tilt * 1.2;
    float ribWave = sin(phase);
    float ribHighlight = pow(max(cos(phase), 0.0), 8.0) * 0.14;

    float2 offset = float2(ribWave * 15.0, 0.0);
    float2 chroma = float2(2.4, 0.0);

    half r = content.eval(clamp(fragCoord + offset + chroma, float2(0.0), maxCoord)).r;
    half g = content.eval(clamp(fragCoord + offset, float2(0.0), maxCoord)).g;
    half b = content.eval(clamp(fragCoord + offset - chroma, float2(0.0), maxCoord)).b;
    half a = content.eval(clamp(fragCoord + offset, float2(0.0), maxCoord)).a;

    float3 color = float3(r, g, b) + tint * ribHighlight;
    return half4(half3(color), a);
}
"""
