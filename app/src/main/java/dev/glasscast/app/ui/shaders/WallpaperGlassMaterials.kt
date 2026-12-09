package dev.glasscast.app.ui.shaders

internal const val FROSTED_AGSL = """
float3 granule(float2 cell, float2 p) {
    float3 seed = fract(float3(cell.xyx) * float3(0.1031, 0.1030, 0.0973));
    seed += dot(seed, seed.yzx + 33.33);
    seed = fract((seed.xxy + seed.yzz) * seed.zyx);
    float2 delta = p - cell - (seed.xy - 0.5) * 0.60;
    float radius = mix(0.25, 0.54, seed.z);
    float dome = max(1.0 - dot(delta, delta) / (radius * radius), 0.0);
    return float3(delta * (dome * 6.0), dome * dome * (seed.z - 0.5));
}

half4 main(float2 fragCoord) {
    float scale = pixelScale();
    float2 p = fragCoord / (13.0 * scale * featureSize);
    float2 cell = floor(p);
    // The four surrounding seeds cover every granule that can reach this pixel.
    float3 grain = granule(cell, p)
        + granule(cell + float2(1.0, 0.0), p)
        + granule(cell + float2(0.0, 1.0), p)
        + granule(cell + 1.0, p);
    half4 diffuse = sampleWallpaper(fragCoord + grain.xy * (scale * strength * 4.0));
    float3 frost = mix(float3(0.8), tint, 0.12);
    float light = dot(grain.xy, float2(-0.44, -0.58) + tilt * 0.35);
    float relief = light * 0.11 + grain.z * 0.10;
    float3 color = mix(float3(diffuse.rgb), frost, strength * 0.31) + relief * strength;
    return half4(half3(clamp(color, 0.0, 1.0)), diffuse.a);
}
"""

internal const val CRACKED_AGSL = """
float2 shardHash(float2 cell) {
    return fract(sin(float2(
        dot(cell, float2(127.1, 311.7)),
        dot(cell, float2(269.5, 183.3))
    )) * 43758.5453);
}

half4 main(float2 fragCoord) {
    float scale = pixelScale();
    float2 p = (fragCoord - resolution * 0.5) / (240.0 * scale * featureSize);
    p = float2(p.x + p.y * 0.23, p.y * 0.91) + float2(0.6, 0.15);
    float2 cell = floor(p);
    float2 local = fract(p);
    float nearD = 10.0;
    float nextD = 10.0;
    float2 nearSite = float2(0.0);
    float2 nextSite = float2(0.0);
    float2 nearCell = float2(0.0);

    // Every shard has its own orientation. At a break the whole image shifts.
    for (int y = -1; y <= 1; ++y) {
        for (int x = -1; x <= 1; ++x) {
            float2 neighbor = float2(float(x), float(y));
            float2 id = cell + neighbor;
            float2 site = neighbor + 0.20 + shardHash(id) * 0.60 - local;
            float distance = dot(site, site);
            if (distance < nearD) {
                nextD = nearD;
                nextSite = nearSite;
                nearD = distance;
                nearSite = site;
                nearCell = id;
            } else if (distance < nextD) {
                nextD = distance;
                nextSite = site;
            }
        }
    }

    float2 face = 2.0 * shardHash(nearCell + float2(19.0, 43.0)) - 1.0;
    float2 displacement = face * (float2(58.0, 49.0) + tilt * 23.0)
        + nearSite * (10.0 + face.x * 6.0);
    half4 glass = refractWallpaper(fragCoord, displacement * (scale * strength));
    float2 bisector = nextSite - nearSite;
    float separation = max(length(bisector), 0.001);
    float edge = (nextD - nearD) / (2.0 * separation);
    float bevel = 1.0 - smoothstep(0.001, 0.018 / featureSize, edge);
    float seam = 1.0 - smoothstep(0.001, 0.0045 / featureSize, edge);
    float light = dot(bisector / separation, float2(-0.52, -0.57) + tilt * 0.30);
    float3 color = float3(glass.rgb) * (1.0 - seam * 0.23 * strength)
        + (float3(0.73) + tint * 0.27) * (bevel * max(light + 0.22, 0.0) * strength * 0.25);
    return half4(half3(clamp(color, 0.0, 1.0)), glass.a);
}
"""

internal const val WATER_AGSL = """
uniform float wavePhase;

half4 main(float2 fragCoord) {
    float scale = pixelScale();
    float2 p = fragCoord / (scale * featureSize);
    float2 swellDirection = float2(0.21, 0.978);
    float2 crossingDirection = float2(-0.67, 0.742);
    float bend = sin(dot(p, float2(0.011, -0.003)) + wavePhase * 3.0) * 1.6
        + sin(dot(p, float2(0.023, 0.016)) - wavePhase * 4.0) * 0.48;
    float swell = dot(p, swellDirection) * 0.069 + bend - wavePhase * 13.0;
    float crossing = dot(p, crossingDirection) * 0.096 - bend * 0.75 - wavePhase * 17.0;
    float fine = dot(p, float2(-0.025, 0.164)) + bend * 1.6 - wavePhase * 23.0;

    // The main swell has long crests; cross ripples split and kink them.
    float crest = sin(swell);
    float2 slope = swellDirection * cos(swell) * (0.68 + crest * 0.19)
        + crossingDirection * cos(crossing) * 0.27 + float2(-0.15, 0.99) * cos(fine) * 0.11;
    float2 refraction = slope * (float2(25.0, 20.0) + tilt * 6.0) * (scale * strength);
    half4 glass = sampleWallpaper(fragCoord + refraction);
    float seam = sin(swell + sin(crossing) * 0.25 + tilt.y * 0.28);
    float highlight = smoothstep(0.942, 0.997, seam) * (0.075 + 0.065 * (0.5 + 0.5 * sin(crossing)));
    highlight += smoothstep(0.968, 1.0, sin(crossing + crest * 0.37)) * 0.043;
    float shadow = smoothstep(0.83, 0.99, sin(swell + 0.62)) * 0.072;
    float3 color = float3(glass.rgb) * (1.0 - shadow * strength)
        + mix(float3(0.63, 0.83, 0.93), tint, 0.23)
        * (highlight * strength);
    return half4(half3(clamp(color, 0.0, 1.0)), glass.a);
}
"""

internal const val RAIN_GLASS_AGSL = """
float streakRandom(float index) {
    return fract(sin(index * 127.1 + 13.7) * 43758.5453);
}

half4 main(float2 fragCoord) {
    float scale = pixelScale();
    float2 p = fragCoord / (float2(42.0, 245.0) * (scale * featureSize));
    float position = p.x + 0.13 * sin(p.y * 1.8) + 0.06 * sin(p.y * 5.3 + p.x * 0.21);
    float column = floor(position);
    float2 slope = float2(0.0);
    float glint = 0.0;
    for (int i = -1; i <= 1; ++i) {
        float index = column + float(i);
        float seed = streakRandom(index);
        float lengthSeed = streakRandom(index + 73.0);
        float axis = index + 0.5 + (seed - 0.5) * 0.62
            + sin(p.y * (1.3 + seed * 1.2) + seed * 6.28) * 0.11;
        float offset = (position - axis) / (0.18 + lengthSeed * 0.23);
        float lengthwise = sin(p.y * (0.87 + lengthSeed * 1.3) + seed * 16.0) * 0.5 + 0.5;
        float thickness = mix(0.38, 1.0, smoothstep(0.06, 0.84, lengthwise));
        float body = exp(-offset * offset * 1.75) * thickness;
        slope += float2(offset * body, body * (lengthwise - 0.5) * 0.2);
        float brightEdge = (offset + 0.39 - tilt.x * 0.24) * 3.8;
        glint += exp(-brightEdge * brightEdge) * thickness;
    }
    half4 glass = sampleWallpaper(fragCoord + slope * float2(66.0 + tilt.x * 15.0, 24.0) * (scale * strength));
    float3 color = float3(glass.rgb) * (1.0 - max(slope.x, 0.0) * strength * 0.18)
        + mix(float3(0.75), tint, 0.25) * (glint * strength * 0.095);
    return half4(half3(clamp(color, 0.0, 1.0)), glass.a);
}
"""

internal const val CROSS_REEDED_AGSL = """
half4 main(float2 fragCoord) {
    float scale = pixelScale();
    float2 phase = fragCoord / (float2(12.4, 15.7) * (scale * featureSize)) + tilt * 0.72;
    float2 slope = sin(phase);
    float2 glints = max(cos(phase), 0.0);
    float2 offset = slope * float2(18.0, 14.0) * (scale * strength);
    half4 glass = sampleWallpaper(fragCoord + offset);
    float highlights = pow(glints.x, 12.0) * 0.12 + pow(glints.y, 13.0) * 0.085;
    float grooves = max(-slope.x, 0.0) * max(-slope.y, 0.0);
    float3 color = float3(glass.rgb) * (1.0 - grooves * strength * 0.10)
        + mix(float3(0.71), tint, 0.29) * (highlights * strength);
    return half4(half3(clamp(color, 0.0, 1.0)), glass.a);
}
"""

internal const val GLASS_BLOCKS_AGSL = """
half4 main(float2 fragCoord) {
    float scale = pixelScale();
    float2 paneSize = float2(168.0, 153.0);
    float2 local = fract((fragCoord - resolution * 0.5) / (paneSize * (scale * featureSize)) + 0.5) - 0.5;
    float2 q = abs(local) - 0.35;
    float edge = length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - 0.104;
    float body = 1.0 - smoothstep(-0.02, 0.005, edge);
    float bevel = smoothstep(-0.14, -0.035, edge) * body;
    float rim = (1.0 - smoothstep(0.006, 0.038, abs(edge + 0.022))) * body;

    // The center magnifies; its rolled rim bends the image back the other way.
    float2 distortion = -local * paneSize * (0.35 * body - 0.58 * bevel)
        + tilt * (9.0 * body + 12.0 * bevel);
    half4 glass = sampleWallpaper(fragCoord + distortion * (scale * strength));
    float2 normal = local / max(length(local), 0.001);
    float light = dot(normal, float2(-0.47, -0.64) + tilt * 0.38);
    float seams = (1.0 - body) * 0.23 + max(-light, 0.0) * bevel * 0.22;
    float3 color = float3(glass.rgb) * (1.0 - seams * strength)
        + mix(float3(0.72), tint, 0.28) * (max(light + 0.24, 0.0) * rim * 0.36 * strength);
    return half4(half3(clamp(color, 0.0, 1.0)), glass.a);
}
"""
