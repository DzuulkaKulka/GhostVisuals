#version 330

#moj_import <minecraft:dynamictransforms.glsl>
#moj_import <minecraft:projection.glsl>

in vec3 Position;
in vec4 Color;
in vec2 UV0;
in ivec2 UV1;
in ivec2 UV2;
in vec3 Normal;

out vec2 screenPos;
flat out vec3 zenith;
flat out vec3 horizonColor;
flat out float phase;

void main() {
    gl_Position = ProjMat * ModelViewMat * vec4(Position, 1.0);
    screenPos = UV0;
    zenith = Color.rgb;
    int packed565 = UV1.x & 0xFFFF;
    horizonColor = vec3(float(packed565 >> 11) / 31.0, float((packed565 >> 5) & 63) / 63.0, float(packed565 & 31) / 31.0);
    phase = float(UV2.y) / 32000.0 * 6.2831853;
}
