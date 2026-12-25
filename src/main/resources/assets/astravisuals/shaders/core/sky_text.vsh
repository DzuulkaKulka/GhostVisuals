#version 330

#moj_import <minecraft:dynamictransforms.glsl>
#moj_import <minecraft:projection.glsl>

in vec3 Position;
in vec4 Color;
in vec2 UV0;
in ivec2 UV1;
in ivec2 UV2;
in vec3 Normal;

out vec4 textColor;
out vec2 texCoord;
out vec2 atlasSize;
out float distanceRange;
out float weight;

void main() {
    gl_Position = ProjMat * ModelViewMat * vec4(Position, 1.0);

    // Place the celestial sphere on the far plane of the reversed depth buffer.
    //#if 26.2
    gl_Position.z = 0.0;
    //#else
    //$ gl_Position.z = gl_Position.w;
    //#endif
    textColor = Color;
    texCoord = UV0;
    atlasSize = vec2(UV1);
    distanceRange = float(UV2.x) / 16.0;
    weight = Normal.x * 0.25;
}
