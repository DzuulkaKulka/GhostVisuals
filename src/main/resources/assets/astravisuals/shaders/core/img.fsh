#version 330

#moj_import <minecraft:dynamictransforms.glsl>

uniform sampler2D Sampler0;

in vec4 vertexColor;
in vec2 localPos;
in vec2 halfSize;
in float cornerRadius;
in float borderWidth;
in float blurRadius;

out vec4 fragColor;

float roundedBoxSDF(vec2 p, vec2 b, float r) {
    vec2 q = abs(p) - b + vec2(r);
    return length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - r;
}

void main() {
    float dist = roundedBoxSDF(localPos, halfSize, cornerRadius);
    float aa = max(0.5 * fwidth(dist), 0.0001);
    float coverage = 1.0 - smoothstep(-aa, aa, dist);

    vec2 uv = clamp((localPos + halfSize) / (2.0 * halfSize), vec2(0.002), vec2(0.998));

    vec4 tex = texture(Sampler0, uv);
    float alpha = tex.a * coverage * vertexColor.a;
    if (alpha < 0.002) {
        discard;
    }
    fragColor = vec4(tex.rgb * vertexColor.rgb, alpha) * ColorModulator;
}
