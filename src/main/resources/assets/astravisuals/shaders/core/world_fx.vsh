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
out vec3 second;
out vec2 uv;
out vec3 place;
out vec2 fogDistance;
flat out ivec2 what;
flat out ivec2 param;

void main() {
    gl_Position = ProjMat * ModelViewMat * vec4(Position, 1.0);
    tint = Color;
    // the normal carries the second colour of the effect
    second = Normal * 0.5 + 0.5;
    uv = UV0;
    place = Position;
    fogDistance = vec2(fog_spherical_distance(Position), fog_cylindrical_distance(Position));
    what = UV1;
    param = UV2;
}
