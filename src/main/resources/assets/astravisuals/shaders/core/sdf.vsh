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
out float borderWidth;
out float blurRadius;
#ifdef SOLID
out vec3 glow;
#endif

void main() {
    gl_Position = ProjMat * ModelViewMat * vec4(Position, 1.0);

    vertexColor = Color;
    localPos = UV0;
    halfSize = vec2(UV1) / 16.0;
    cornerRadius = float(UV2.x) / 16.0;
    borderWidth = float(UV2.y) / 16.0;
#ifdef SOLID
    // the solid surface has no blur, so the normal carries the colour of its light
    blurRadius = 0.0;
    glow = Normal;
#else
    blurRadius = Normal.x * 32.0;
#endif
}
