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

float shape(vec2 p) {
#ifdef HUMP
    // Same outline as the glass shader: a panel with a soft hill under it.
    int data = int(cornerRadius * 16.0 + 0.5);
    float depth = float(data & 127) / 8.0;
    float bumpHalf = float(data >> 7) / 2.0;
    float pillH = halfSize.y * 2.0 - depth;
    float bumpH = (depth + pillH * 0.5) * 0.5;
    float a = roundedBoxSDF(p + vec2(0.0, depth * 0.5), vec2(halfSize.x, pillH * 0.5), min(pillH * 0.5, 18.0));
    float b = roundedBoxSDF(p - vec2(0.0, halfSize.y - bumpH), vec2(bumpHalf, bumpH), min(8.0, bumpHalf));
    float k = max(min(7.0, depth), 0.001);
    float h = clamp(0.5 + 0.5 * (b - a) / k, 0.0, 1.0);
    return mix(b, a, h) - k * h * (1.0 - h);
#else
    return roundedBoxSDF(p, halfSize, cornerRadius);
#endif
}

void main() {
    float dist = shape(localPos);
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
