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
    vec3 g = sdgBox(localPos, halfSize, cornerRadius);
    float dist = g.x;
    float aa = max(fwidth(dist), 0.0001);
    // Derivatives require the full fragment quad, including pixels outside the lens.
    float pxPerUnit = 1.0 / max(fwidth(localPos.x), 1e-4);
#ifdef ZOOM_HUD
    float coverage = 1.0 - smoothstep(-aa * 0.85, aa * 0.85, dist);
#else
    float coverage = 1.0 - smoothstep(-aa * 0.5, aa * 0.5, dist);
#endif
    if (coverage <= 0.0) discard;

    vec2 texSize = vec2(textureSize(Sampler0, 0));
    vec2 texel = 1.0 / texSize;
    vec2 uv = gl_FragCoord.xy / texSize;

    // refraction near the rim (snell, as in ReGlass)
    float inside = max(-dist, 0.0);
    vec2 n = vec2(g.y, -g.z);
#ifdef ZOOM_HUD
    // Roll the displacement back to zero at the silhouette. No long samples across
    // the opposite edge of a thin pill when a bright object moves past it.
    float u = clamp(inside / thickness, 0.0, 1.0);
    float bend = 6.75 * u * (1.0-u) * (1.0-u);
    vec2 refr = -n * bend * min(10.0, thickness * pxPerUnit * 0.60) * texel;
#else
    float xR = 1.0 - inside / thickness;
    float thetaI = asin(pow(clamp(xR, 0.0, 1.0), 2.0));
    float thetaT = asin((1.0 / 1.45) * sin(thetaI));
    float edge = inside >= thickness ? 0.0 : -tan(thetaT - thetaI);
    vec2 refr = -n * edge * 0.08 * vec2(texSize.y / texSize.x, 1.0);
#endif
    // liquid lens: while the drop is forming its middle magnifies what is behind it
    vec2 rel = localPos / max(halfSize, vec2(1.0));
    vec2 halfPx = halfSize * pxPerUnit;
#ifdef ZOOM_HUD
    halfPx = min(halfPx, vec2(64.0)) * smoothstep(0.0, 1.0, u);
#endif
    refr -= vec2(rel.x, -rel.y) * lensAmount * 0.28 * (1.0 - dot(rel, rel) * 0.5) * (halfPx / texSize);

    float luma;
#ifdef ZOOM_HUD
    float curve = 1.0 - smoothstep(0.0, thickness * 0.83, inside);
    vec3 scene = blurred(uv + refr, texel, blurAmount * mix(32.0, 13.0, curve), vec3(0.0));
    luma = dot(scene, vec3(0.2126, 0.7152, 0.0722));
    // Preserve a hint of the world's colour. Limit brightness behind the type only.
    float through = (1.0 - tintAmount + 0.22 * curve) / (1.0 + luma * (1.20 - 0.57 * curve));
    vec3 col = mix(vertexColor.rgb, mix(vec3(luma), scene, 0.21), through);
    float sheen = rel.x + rel.y * 0.46 + 0.64;
    col += exp(-6.0 * sheen * sheen) * (0.085 + 0.03 * curve) * (0.5 - 0.5 * rel.y);
    // Narrow, directional reflections stay on the glass as the world moves.
    float reflection = rel.x + 0.32 * rel.y - 0.74;
    col += exp(-21.0 * reflection * reflection) * (0.022 + 0.03 * curve);
#elif defined(ZOOM_MENU)
    // Keep detail and contrast at the bevel, diffuse the centre behind text.
    float bevel = 1.0 - smoothstep(0.0, thickness * 0.8, inside);
    vec3 col = blurred(uv + refr, texel, blurAmount * mix(32.0, 6.0, bevel), vec3(0.0));
    luma = dot(col, vec3(0.2126, 0.7152, 0.0722));
    // Compress snow/sky highlights while retaining texture in caves.
    // Small HUD surfaces should not form a white ring against bright skies.
    float edgeLight = mix(0.26, 1.0, smoothstep(4.0, 9.0, thickness));
    bevel *= edgeLight * 0.2;
    float transmission = 1.0 - tintAmount * (1.0 - 0.34 * bevel);
    transmission /= 1.0 + 0.82 * luma * (1.0 - bevel);
    col = mix(vec3(vertexColor.b), vec3(luma), transmission);
    // Wide softbox highlight sweeping across the curved top during opening.
    float diagonal = rel.x + rel.y * 0.38 + 0.78 - lensAmount * 1.6;
    col += 0.048 * exp(-3.8 * diagonal * diagonal) * (0.5 - rel.y * 0.5);
#else
    float dispPx = edge * 2.2;
    vec3 col = blurred(uv + refr, texel, blurAmount * 32.0, vec3(-dispPx, 0.0, dispPx));

    // vibrance: glass makes what is behind it a touch richer
    luma = dot(col, vec3(0.2126, 0.7152, 0.0722));
    col = mix(vec3(luma), col, 1.2);

    // tint
    col = mix(col, vertexColor.rgb, tintAmount);
#endif

    float insidePx = inside * pxPerUnit;
    float thickPx = thickness * pxPerUnit;
    vec2 lightDir = normalize(vec2(-0.6, -0.8));      // top-left, in local (y-down) space

    // fresnel: the rim gets a little brighter (much subtler than a milky band)
    float rim = pow(clamp(1.0 - inside / (thickness * 1.15), 0.0, 1.0), 3.0);
#ifdef ZOOM_HUD
    rim *= 0.05;
#elif defined(ZOOM_MENU)
    rim *= edgeLight * 0.15;
#endif
    col = mix(col, vec3(1.0), rim * (0.07 + 0.30 * lensAmount));

    // thin specular edge: strong where the edge faces the light, faint on the far side
    float band = exp(-insidePx / max(1.4, thickPx * 0.09));
    float facing = dot(normalize(g.yz + vec2(1e-5)), lightDir);
#ifdef ZOOM_HUD
    col += band * (0.05 * pow(max(facing, 0.0), 4.0) + 0.02 * pow(max(-facing, 0.0), 5.0));
#elif defined(ZOOM_MENU)
    col += edgeLight * band * (0.05 * max(facing, 0.0) + 0.012 * max(-facing, 0.0)) * (1.0 + lensAmount);
#else
    col += band * (0.50 * max(facing, 0.0) + 0.16 * max(-facing, 0.0) + 0.06) * (1.0 + lensAmount);
#endif

    // depth: a soft inner shade just inside the rim
    float inner = (1.0 - smoothstep(thickPx * 0.25, thickPx * 1.6, insidePx)) * (1.0 - band);
    col *= 1.0 - 0.09 * inner;

    // light from above
    col += 0.03 * (0.5 - 0.5 * clamp(localPos.y / max(halfSize.y, 1.0), -1.0, 1.0));

    fragColor = vec4(col, coverage * vertexColor.a) * ColorModulator;
}
