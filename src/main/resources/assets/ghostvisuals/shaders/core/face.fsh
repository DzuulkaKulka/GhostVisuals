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

    // blurRadius > 0.5 selects the hat layer, otherwise the face layer of a 64x64 skin.
    vec2 base = blurRadius > 0.5 ? vec2(40.0, 8.0) : vec2(8.0, 8.0);
    vec2 t = clamp((localPos + halfSize) / (2.0 * halfSize), 0.0, 1.0);
    // Sharp-bilinear: keep texels crisp but anti-alias the seams between them.
    vec2 pix = t * 8.0;
    vec2 seam = floor(pix + 0.5);
    vec2 dudv = max(fwidth(pix), vec2(0.0001));
    pix = seam + clamp((pix - seam) / dudv, -0.5, 0.5);
    pix = clamp(pix, vec2(0.02), vec2(7.98));
    vec2 uv = (base + pix) / 64.0;

    vec4 tex = texture(Sampler0, uv);
    float alpha = tex.a * coverage * vertexColor.a;
    if (alpha < 0.002) {
        discard;
    }
    fragColor = vec4(tex.rgb * vertexColor.rgb, alpha) * ColorModulator;
}
