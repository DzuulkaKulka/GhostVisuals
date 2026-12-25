#version 330

#moj_import <minecraft:fog.glsl>
#moj_import <minecraft:dynamictransforms.glsl>

// Repaints a block: the pattern of its texture stays, the colour is replaced.

uniform sampler2D Sampler0;

in vec4 tint;
in vec2 uv;
in vec2 fogDistance;
in float heat;
in float bright;

out vec4 fragColor;

void main() {
    vec4 texel = texture(Sampler0, uv);
    if (texel.a < 0.1) discard;
    // dark blocks are lifted, otherwise deepslate would only turn black
    float pattern = 0.18 + 0.95 * pow(dot(texel.rgb, vec3(0.299, 0.587, 0.114)), 0.62);
    vec3 rgb = tint.rgb * pattern * bright;
    rgb += (tint.rgb * 0.45 + 0.22) * heat * pattern;
    float alpha = tint.a * texel.a * (1.0 - total_fog_value(fogDistance.x, fogDistance.y, FogEnvironmentalStart,
            FogEnvironmentalEnd, FogRenderDistanceStart, FogRenderDistanceEnd));
    if (alpha < 0.004) discard;
    fragColor = vec4(min(rgb, vec3(1.0)), alpha) * ColorModulator;
}
