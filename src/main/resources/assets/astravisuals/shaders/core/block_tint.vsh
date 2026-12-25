#version 330

#moj_import <minecraft:fog.glsl>
#moj_import <minecraft:dynamictransforms.glsl>
#moj_import <minecraft:projection.glsl>

in vec3 Position;
in vec4 Color;
in vec2 UV0;
in ivec2 UV1;
in ivec2 UV2;
in vec3 Normal;

out vec4 tint;
out vec2 uv;
out vec2 fogDistance;
out float heat;
out float bright;

void main() {
    gl_Position = ProjMat * ModelViewMat * vec4(Position, 1.0);
    tint = Color;
    uv = UV0;
    fogDistance = vec2(fog_spherical_distance(Position), fog_cylindrical_distance(Position));
    heat = float(UV1.x) / 1000.0;
    bright = float(UV1.y) / 1000.0;
}
