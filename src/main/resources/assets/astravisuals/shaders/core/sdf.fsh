#version 330

#moj_import <minecraft:dynamictransforms.glsl>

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

    float coverage;
    if (blurRadius > 0.001) {
        coverage = 1.0 - smoothstep(-blurRadius * 0.35, blurRadius, dist);
        coverage *= coverage;
    } else if (borderWidth < -0.001) {
        coverage = smoothstep(-aa, aa, dist);
    } else if (borderWidth > 0.001) {
        float outer = 1.0 - smoothstep(-aa, aa, dist);
        float inner = 1.0 - smoothstep(-aa, aa, dist + borderWidth);
        coverage = outer - inner;
    } else {
        coverage = 1.0 - smoothstep(-aa, aa, dist);
    }

    float alpha = vertexColor.a * coverage;
    if (alpha < 0.002) {
        discard;
    }
    fragColor = vec4(vertexColor.rgb, alpha) * ColorModulator;
}
