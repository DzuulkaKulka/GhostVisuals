#version 330

#moj_import <minecraft:dynamictransforms.glsl>
#moj_import <minecraft:projection.glsl>

in vec3 Position;
in vec4 Color;
in vec2 UV0;
in ivec2 UV1;
in ivec2 UV2;
in vec3 Normal;

out vec4 vertexColor;
out vec2 localPos;
out vec2 halfSize;
out float cornerRadius;
out float thickness;
out float blurAmount;
out float tintAmount;
out float lensAmount;

void main() {
    gl_Position = ProjMat * ModelViewMat * vec4(Position, 1.0);

    vertexColor = Color;
    localPos = UV0;
    halfSize = vec2(UV1) / 16.0;
    cornerRadius = float(UV2.x) / 16.0;
    thickness = max(float(UV2.y) / 16.0, 0.5);
    blurAmount = clamp(Normal.x, 0.0, 1.0);
    tintAmount = clamp(Normal.y, 0.0, 1.0);
    lensAmount = clamp(Normal.z, 0.0, 1.0);
}
