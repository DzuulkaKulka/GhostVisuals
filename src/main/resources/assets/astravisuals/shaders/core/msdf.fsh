#version 330

#moj_import <minecraft:dynamictransforms.glsl>

uniform sampler2D Sampler0;

in vec4 textColor;
in vec2 texCoord;
in vec2 atlasSize;
in float distanceRange;
in float weight;

out vec4 fragColor;

float median(vec3 v) {
    return max(min(v.r, v.g), min(max(v.r, v.g), v.b));
}

float screenPxRange(vec2 uv) {
    vec2 unitRange = vec2(distanceRange) / atlasSize;
    vec2 screenTexSize = vec2(1.0) / fwidth(uv);
    return max(0.5 * dot(unitRange, screenTexSize), 1.0);
}

void main() {
    vec3 msd = texture(Sampler0, texCoord).rgb;
    float sd = median(msd) - 0.5 + weight;
    float px = screenPxRange(texCoord);
    float a = clamp(px * sd + 0.5, 0.0, 1.0);

    vec3 ink = textColor.rgb;
#ifdef LYRIC_CONTRAST
    // Glassy lettering: bright rim inside the edge and a soft tinted glow outside (no black outline).
    float d = px * sd;
    float fill = smoothstep(-0.55, 0.45, d);
    float rim = (1.0 - smoothstep(0.0, min(2.2, px * 0.28), d)) * fill;
    float reach = min(3.2, px * 0.5);
    float glow = smoothstep(-reach, 0.0, d) * (1.0 - fill);
    vec3 body = mix(ink, vec3(1.0), 0.42 * rim);
    vec3 halo = ink * 0.55 + vec3(0.06);
    ink = mix(halo, body, fill);
    a = max(fill, glow * 0.42);
#endif
    float alpha = textColor.a * a;
    if (alpha < 0.002) {
        discard;
    }
    fragColor = vec4(ink, alpha) * ColorModulator;
}
