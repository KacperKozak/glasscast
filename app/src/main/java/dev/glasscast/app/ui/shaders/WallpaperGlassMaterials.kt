package dev.glasscast.app.ui.shaders

internal const val FROSTED_AGSL = """
// Returns the height and slope of a continuous patch of ice.
float3 iceSurface(float2 p) {
    float2 cell = floor(p);
    float4 x = cell.x + float4(0.0, 1.0, 0.0, 1.0);
    float4 y = cell.y + float4(0.0, 0.0, 1.0, 1.0);
    float4 a = fract(x * 0.1031);
    float4 b = fract(y * 0.1030);
    float4 c = fract((x + y) * 0.0973);
    float4 seed = a * (b + 33.33) + b * (c + 33.33) + c * (a + 33.33);
    float4 corners = fract((a + b + 2.0 * seed) * (c + seed));
    float2 f = fract(p);
    float2 blend = f * f * (3.0 - 2.0 * f);
    float2 rate = 6.0 * f * (1.0 - f);
    float lower = mix(corners.x, corners.y, blend.x);
    float upper = mix(corners.z, corners.w, blend.x);
    float dx = mix(corners.y - corners.x, corners.w - corners.z, blend.y) * rate.x;
    return float3(mix(lower, upper, blend.y), dx, (upper - lower) * rate.y);
}

// Fold the height at a contour, with a rounded crest to keep thin ridges smooth.
float2 iceRidgeSlope(float3 surface, float contour) {
    float h = surface.x - contour;
    return -surface.yz * (h * inversesqrt(h * h + 0.0064));
}

half4 main(float2 fragCoord) {
    float scale = pixelScale();
    float2 p = fragCoord / (10.0 * scale * featureSize);
    float3 patch = iceSurface(p * 0.073 + 19.0);
    float thickness = smoothstep(0.20, 0.83, patch.x);
    float2 flow = float2(p.x + p.y * 0.16, p.y * 0.58) + patch.yz * 2.4;
    float3 swell = iceSurface(flow * 0.36 + 27.0);
    float2 wrinkles = flow + (swell.x - 0.5) * float2(1.55, -1.32);
    float3 ripple = iceSurface(wrinkles);
    float2 rotated = float2(wrinkles.y, -wrinkles.x) * 2.1 + ripple.zx * 1.1 + 41.0;
    float3 fine = iceSurface(rotated);
    float2 ridge = iceRidgeSlope(ripple, mix(0.37, 0.63, swell.x));
    float2 detail = iceRidgeSlope(fine, 0.51);
    float2 slope = swell.yz * 0.30 + ridge * 0.75 + float2(-detail.y, detail.x) * 0.49;

    // Both the transmitted ray and the reflected light follow the same ice surface.
    float3 view = normalize(float3(tilt * 0.22, 1.0));
    float3 normal = normalize(float3(-slope * mix(0.72, 1.55, thickness), 1.0));
    float3 ray = refract(-view, normal, 0.765);
    float2 bend = ray.xy / -ray.z + view.xy * 0.765;
    float2 offset = patch.yz * 12.0 + bend * 42.0;
    half4 diffuse = refractWallpaper(fragCoord, offset * (scale * strength));

    float3 reflected = reflect(-view, normal);
    float sheen = smoothstep(0.84, 0.99, dot(reflected, float3(-0.42, -0.33, 0.845)));
    float grazing = 1.0 - max(dot(normal, view), 0.0);
    float haze = mix(0.018, 0.10, thickness) + grazing * grazing * 0.32;
    float shade = min(dot(slope, float2(-0.42, -0.57)), 0.0) * 0.15;
    float3 frost = mix(float3(0.66, 0.81, 0.90), tint, 0.08);
    float3 color = mix(float3(diffuse.rgb) * (1.0 + shade * strength), frost, strength * haze);
    color += frost * (sheen * strength * mix(0.055, 0.18, thickness));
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
    float2 p = (fragCoord - resolution * 0.5) / (scale * featureSize) + tilt * 9.0;
    float2 bendFrequency = float2(0.008, -0.004);
    float2 swellFrequency = float2(0.010, 0.035);
    float2 crossFrequency = float2(-0.026, 0.028);
    float2 rippleFrequency = float2(0.019, 0.067);
    float longWave = dot(p, bendFrequency) + wavePhase * 3.0;
    float bend = sin(longWave);
    float2 bendSlope = bendFrequency * cos(longWave);
    float swell = dot(p, swellFrequency) + 1.65 * bend - wavePhase * 13.0;
    float crossWave = dot(p, crossFrequency) - 1.2 * bend - wavePhase * 17.0;
    float ripple = dot(p, rippleFrequency) + 0.8 * bend + wavePhase * 19.0;

    // The derivative of the wave height steers the ray through the water.
    float2 slope = (swellFrequency + 1.65 * bendSlope) * (15.0 * cos(swell))
        + (crossFrequency - 1.2 * bendSlope) * (8.5 * cos(crossWave))
        + (rippleFrequency + 0.8 * bendSlope) * (1.5 * cos(ripple));
    float2 refraction = slope * inversesqrt(1.0 + dot(slope, slope));
    float depth = 46.0 * scale * strength * min(featureSize, 1.35);
    return refractWallpaper(fragCoord, refraction * depth);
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
    float2 offset = slope * float2(14.0, 11.0) * (scale * strength * min(featureSize, 1.3));
    return refractWallpaper(fragCoord, offset);
}
"""

internal const val CROWN_GLASS_AGSL = """
half4 main(float2 fragCoord) {
    float scale = pixelScale();
    float2 p = (fragCoord - resolution * float2(0.23, 0.40)) / (scale * featureSize);
    p = (p + tilt * 18.0) * float2(1.0, 0.87);
    float radius = length(p);
    float centerSoftness = 46.0;
    float2 radial = p * inversesqrt(dot(p, p) + centerSoftness * centerSoftness);
    float bend = sin(dot(p, float2(0.007, -0.012))) * 0.58;
    float phase = radius * 0.041 + sin(radius * 0.016) * 0.85 + bend;

    // The thicker center magnifies, and the spun rings bend the image in arcs.
    float centerLens = 1.0 - smoothstep(12.0, 112.0, radius);
    float ringSlope = cos(phase) * 0.72 + cos(phase * 2.0 + bend) * 0.18;
    float lens = mix(ringSlope, -1.0, centerLens);
    float depth = (37.0 + dot(radial, tilt) * 7.0) * scale * strength * min(featureSize, 1.3);
    float2 offset = radial * lens * depth;
    return refractWallpaper(fragCoord, offset);
}
"""
