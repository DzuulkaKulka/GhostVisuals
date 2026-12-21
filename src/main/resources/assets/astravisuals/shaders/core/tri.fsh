#version 330

#moj_import <minecraft:dynamictransforms.glsl>

in vec4 vertexColor;
in vec2 bary;

out vec4 fragColor;

void main() {
    vec3 b = vec3(1.0 - bary.x - bary.y, bary.x, bary.y);
    vec3 w = max(fwidth(b), vec3(0.00001));
    // distance (in pixels) to the nearest edge; smooth over one pixel
    float edge = min(b.x / w.x, min(b.y / w.y, b.z / w.z));
    float coverage = clamp(edge + 0.5, 0.0, 1.0);

    float alpha = vertexColor.a * coverage;
    if (alpha < 0.002) {
        discard;
    }
    fragColor = vec4(vertexColor.rgb, alpha) * ColorModulator;
}
