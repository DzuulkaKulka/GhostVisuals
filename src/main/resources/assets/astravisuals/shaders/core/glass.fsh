#version 330

// Liquid glass. Refraction, dispersion and fresnel are adapted from ReGlass by RedxAx (MIT License),
// https://github.com/RedxAx/ReGlass

#moj_import <minecraft:dynamictransforms.glsl>

uniform sampler2D Sampler0;

in vec4 vertexColor;
in vec2 localPos;
in vec2 halfSize;
in float cornerRadius;
in float thickness;
in float blurAmount;
in float tintAmount;
in float lensAmount;

out vec4 fragColor;

// signed distance + gradient of a rounded box (Inigo Quilez)
vec3 sdgBox(vec2 p, vec2 b, float r) {
    vec2 w = abs(p) - (b - r);
    vec2 s = vec2(p.x < 0.0 ? -1.0 : 1.0, p.y < 0.0 ? -1.0 : 1.0);
    float g = max(w.x, w.y);
    vec2 q = max(w, 0.0);
    float l = length(q);
    float dist = (g > 0.0) ? l - r : g - r;
    vec2 n = (g > 0.0) ? (q / max(l, 1e-6)) : ((w.x > w.y) ? vec2(1.0, 0.0) : vec2(0.0, 1.0));
    return vec3(dist, s * n);
}

vec3 shape(vec2 p) {
#ifdef HUMP
    // A panel with a soft hill under it. Radius slot: bump half width * 2 (high), depth * 8 (low 7 bits).
    int data = int(cornerRadius * 16.0 + 0.5);
    float depth = float(data & 127) / 8.0;
    float bumpHalf = float(data >> 7) / 2.0;
    float pillH = halfSize.y * 2.0 - depth;
    float bumpH = (depth + pillH * 0.5) * 0.5;
    vec3 a = sdgBox(p + vec2(0.0, depth * 0.5), vec2(halfSize.x, pillH * 0.5), min(pillH * 0.5, 18.0));
    vec3 b = sdgBox(p - vec2(0.0, halfSize.y - bumpH), vec2(bumpHalf, bumpH), min(8.0, bumpHalf));
    float k = max(min(7.0, depth), 0.001);
    float h = clamp(0.5 + 0.5 * (b.x - a.x) / k, 0.0, 1.0);
    return vec3(mix(b.x, a.x, h) - k * h * (1.0 - h), mix(b.yz, a.yz, h));
#else
    return sdgBox(p, halfSize, cornerRadius);
#endif
}

vec3 blurred(vec2 uv, vec2 texel, float radiusPx, vec3 disp) {
    if (radiusPx < 0.5) {
        return vec3(texture(Sampler0, uv + disp.x * texel).r,
                    texture(Sampler0, uv).g,
                    texture(Sampler0, uv + disp.z * texel).b);
    }
    // golden-angle spiral
    vec3 sum = vec3(0.0);
    float total = 0.0;
    const int TAPS = 28;
    bool chroma = abs(disp.x) > 0.05;
    for (int i = 0; i < TAPS; i++) {
        float f = (float(i) + 0.5) / float(TAPS);
        float r = sqrt(f) * radiusPx;
        float a = float(i) * 2.39996323;
        vec2 o = vec2(cos(a), sin(a)) * r * texel;
        float wgt = 1.0 - f * 0.6;
        if (chroma) {
            sum.r += texture(Sampler0, uv + o + disp.x * texel).r * wgt;
            sum.g += texture(Sampler0, uv + o).g * wgt;
            sum.b += texture(Sampler0, uv + o + disp.z * texel).b * wgt;
        } else {
            sum += texture(Sampler0, uv + o).rgb * wgt;   // away from the rim: one fetch per tap
        }
        total += wgt;
    }
    return sum / total;
}

void main() {
    vec3 g = shape(localPos);
    float dist = g.x;
    float aa = max(fwidth(dist), 0.0001);
    // Derivatives require the full fragment quad, including pixels outside the lens.
    float pxPerUnit = 1.0 / max(fwidth(localPos.x), 1e-4);
    float coverage = 1.0 - smoothstep(-aa * 0.5, aa * 0.5, dist);
    if (coverage <= 0.0) discard;

    vec2 texSize = vec2(textureSize(Sampler0, 0));
    vec2 texel = 1.0 / texSize;
    vec2 uv = gl_FragCoord.xy / texSize;

#ifdef FROST
    // frosted glass: a wide, even blur (no bending of light), a tint and a little grain
    vec3 frost = vec3(0.0);
    float weight = 0.0;
    for (int i = 0; i < 96; i++) {
        float f = (float(i) + 0.5) / 96.0;
        float a = float(i) * 2.39996323;
        float w = exp(-2.2 * f);
        frost += texture(Sampler0, uv + vec2(cos(a), sin(a)) * sqrt(f) * blurAmount * 30.0 * texel).rgb * w;
        weight += w;
    }
    frost /= weight;
    frost = mix(vec3(dot(frost, vec3(0.2126, 0.7152, 0.0722))), frost, 1.15);
    frost = mix(frost, vertexColor.rgb, tintAmount);
    frost += 0.025 * (0.5 - 0.5 * clamp(localPos.y / max(halfSize.y, 1.0), -1.0, 1.0));
    frost += (fract(sin(dot(gl_FragCoord.xy, vec2(12.9898, 78.233))) * 43758.5453) - 0.5) * 0.02;
    fragColor = vec4(frost, coverage * vertexColor.a) * ColorModulator;
    return;
#endif

    // refraction near the rim (snell, as in ReGlass)
    float inside = max(-dist, 0.0);
    vec2 n = vec2(g.y, -g.z);
#ifdef LIQUID_V2
    {
    // A clear slab with a rounded edge: the middle stays sharp, the rim folds the scene back in like a lens.
    // Distance and direction blend smoothly around the corners, otherwise the bent picture shows a diagonal seam.
    float soft = max(min(thickness, min(halfSize.x, halfSize.y)) * 0.38, 0.001);
    vec2 near = exp((abs(localPos) - halfSize) / soft);
    float depth = min(inside, max(-soft * log(near.x + near.y), 0.0));
    vec2 across = sign(localPos) * (near - exp(-(abs(localPos) + halfSize) / soft));
    across /= max(length(across), 1e-5);
    float t = clamp(depth / max(thickness, 0.001), 0.0, 1.0);
    float curve = 1.0 - sqrt(max(1.0 - (1.0 - t) * (1.0 - t), 0.0));
    float slope = (1.0 - t) * (1.0 - t);
    vec2 turn = mix(vec2(across.x, -across.y), n, slope * slope);
    float minHalf = min(halfSize.x, halfSize.y);
    float bend = min(thickness * 1.9, minHalf * 1.1) * lensAmount * curve;
    vec2 pos = localPos / max(halfSize, vec2(1.0));
    vec2 swell = -vec2(localPos.x, -localPos.y) * 0.07 * lensAmount * (1.0 - 0.5 * min(dot(pos, pos), 1.0));
    vec2 shift = (swell - turn * bend) * pxPerUnit * texel;
    // colours part only where light is bent
    vec2 split = -turn * (bend * 0.045 + slope * thickness * 0.05 * lensAmount) * pxPerUnit * texel;
    float radius = blurAmount * blurAmount * 20.0 * mix(1.0, 0.3, slope);
    vec3 scene = vec3(0.0);
    float total = 0.0;
    const int TAPS = 24;
    bool parted = dot(split * texSize, split * texSize) > 0.06;
    for (int i = 0; i < TAPS; i++) {
        float f = (float(i) + 0.5) / float(TAPS);
        float a = float(i) * 2.39996323;
        vec2 at = uv + shift + vec2(cos(a), sin(a)) * sqrt(f) * radius * texel;
        float w = 1.0 - f * 0.6;
        if (parted) {
            scene += vec3(texture(Sampler0, at - split).r, texture(Sampler0, at).g, texture(Sampler0, at + split).b) * w;
        } else {
            scene += texture(Sampler0, at).rgb * w;
        }
        total += w;
    }
    scene /= total;
    const vec3 LUMA = vec3(0.2126, 0.7152, 0.0722);
    // Contrast for text follows the brightness of the area, not of each pixel, so details stay crisp.
    float area = 0.0;
    for (int i = 0; i < 8; i++) {
        float a = float(i) * 2.39996323;
        area += dot(texture(Sampler0, uv + vec2(cos(a), sin(a)) * (12.0 + 7.0 * float(i)) * texel).rgb, LUMA);
    }
    area /= 8.0;
    float controls = floor(vertexColor.b * 255.0 + 0.5);
    float shine = floor(controls / 16.0) / 15.0;
    float adapt = mod(controls, 16.0) / 15.0;
    float shade = tintAmount * tintAmount * tintAmount * 1.5 + adapt * 0.42 * smoothstep(0.12, 0.85, area);
    shade *= 1.0 - 0.55 * slope;
    vec3 glassColor = max(mix(vec3(dot(scene, LUMA)), scene, 1.22), vec3(0.0));
    glassColor = mix(glassColor, vec3(0.030, 0.034, 0.046), clamp(shade, 0.0, 0.82));

    vec2 light = vertexColor.rg * 2.0 - 1.0;
    vec2 ray = normalize(vec2(-0.55, -0.85) + light * 0.55);
    float facing = dot(g.yz, ray);
    float insidePx = inside * pxPerUnit;
    float line = exp(-insidePx * insidePx / 2.6);
    float glow = exp(-insidePx / max(thickness * pxPerUnit * 0.16, 1.5));
    float lit = 0.75 * pow(max(facing, 0.0), 2.0) + 0.50 * pow(max(-facing, 0.0), 3.0);
    // shade under the bevel gives the slab its thickness, the thin lit edge sits on top of it
    glassColor *= 1.0 - 0.24 * smoothstep(0.0, 0.16, t) * slope * (0.55 - 0.45 * facing);
    glassColor += shine * (line * (0.16 + lit) + glow * lit * 0.26);
    float stripe = pos.x + 0.42 * pos.y - light.x * 0.94 - light.y * 0.33;
    glassColor += shine * exp(-7.0 * stripe * stripe) * (0.022 + 0.10 * slope);
    fragColor = vec4(glassColor, coverage * vertexColor.a) * ColorModulator;
    return;
    }
#endif
    float xR = 1.0 - inside / thickness;
    float thetaI = asin(pow(clamp(xR, 0.0, 1.0), 2.0));
    float thetaT = asin((1.0 / 1.45) * sin(thetaI));
    float edge = inside >= thickness ? 0.0 : -tan(thetaT - thetaI);
    vec2 refr = -n * edge * 0.08 * vec2(texSize.y / texSize.x, 1.0);
    // Limit sample travel on narrow pills; full-size sheets retain their original optics.
    float travel = length(refr * texSize);
    refr *= min(1.0, min(halfSize.x, halfSize.y) * pxPerUnit * 0.55 / max(travel, 0.001));
    // liquid lens: while the drop is forming its middle magnifies what is behind it
    vec2 rel = localPos / max(halfSize, vec2(1.0));
    vec2 halfPx = halfSize * pxPerUnit;
    refr -= vec2(rel.x, -rel.y) * lensAmount * 0.28 * (1.0 - dot(rel, rel) * 0.5) * (halfPx / texSize);

    float luma;
#ifdef ZOOM_MENU
    // Keep detail and contrast at the bevel, diffuse the centre behind text.
    float bevel = 1.0 - smoothstep(0.0, thickness * 0.8, inside);
    vec3 col = blurred(uv + refr, texel, blurAmount * mix(21.0, 5.0, bevel), vec3(0.0));
    luma = dot(col, vec3(0.2126, 0.7152, 0.0722));
    // Compress snow/sky highlights while retaining texture in caves.
    // Small HUD surfaces should not form a white ring against bright skies.
    float edgeLight = mix(0.26, 1.0, smoothstep(4.0, 9.0, thickness));
    bevel *= edgeLight * 0.2;
    float transmission = 1.0 - 0.70 * tintAmount * (1.0 - 0.34 * bevel);
    transmission /= 1.0 + (0.48 + 0.48 * luma) * luma * (1.0 - bevel);
    col = mix(vec3(vertexColor.b), mix(vec3(luma), col, 0.42), transmission);
    // Wide softbox highlight sweeping across the curved top during opening.
    float diagonal = rel.x + rel.y * 0.38 + 0.78 - lensAmount * 1.6;
    col += 0.048 * exp(-3.8 * diagonal * diagonal) * (0.5 - rel.y * 0.5);
#else
    float dispPx = edge * 2.2;
    vec3 col = blurred(uv + refr, texel, blurAmount * 21.0, vec3(-dispPx, 0.0, dispPx));

    // vibrance: glass makes what is behind it a touch richer
    luma = dot(col, vec3(0.2126, 0.7152, 0.0722));
    col = mix(vec3(luma), col, 1.2);

    // tint
    col = mix(col, vertexColor.rgb, tintAmount * 0.72);
#endif

    float insidePx = inside * pxPerUnit;
    float thickPx = thickness * pxPerUnit;
    vec2 lightDir = normalize(vec2(-0.6, -0.8));      // top-left, in local (y-down) space

    // fresnel: the rim gets a little brighter (much subtler than a milky band)
    float rim = pow(clamp(1.0 - inside / (thickness * 1.15), 0.0, 1.0), 3.0);
#ifdef ZOOM_MENU
    rim *= edgeLight * 0.15;
#endif
    col = mix(col, vec3(1.0), rim * (0.07 + 0.30 * lensAmount));

    // thin specular edge: strong where the edge faces the light, faint on the far side
    float band = exp(-insidePx / max(1.4, thickPx * 0.09));
    float facing = dot(normalize(g.yz + vec2(1e-5)), lightDir);
#ifdef ZOOM_MENU
    col += edgeLight * band * (0.05 * max(facing, 0.0) + 0.012 * max(-facing, 0.0)) * (1.0 + lensAmount);
#else
    col += band * (0.50 * max(facing, 0.0) + 0.16 * max(-facing, 0.0) + 0.06) * (1.0 + lensAmount);
#endif

    // depth: a soft inner shade just inside the rim
    float inner = (1.0 - smoothstep(thickPx * 0.25, thickPx * 1.6, insidePx)) * (1.0 - band);
    col *= 1.0 - 0.055 * inner;

    // light from above
    col += 0.03 * (0.5 - 0.5 * clamp(localPos.y / max(halfSize.y, 1.0), -1.0, 1.0));

    fragColor = vec4(col, coverage * vertexColor.a) * ColorModulator;
}
