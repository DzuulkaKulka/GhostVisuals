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
flat out float aspect;
flat out int styleId;
flat out float time;
flat out vec2 lean;
flat out float shown;

void main() {
    gl_Position = ProjMat * ModelViewMat * vec4(Position, 1.0);
    screenPos = UV0;
    aspect = abs(UV0.x);
    styleId = int(round(Color.a * 255.0));
    vec3 t = round(Color.rgb * 255.0);
    time = t.x*65.536 + t.y*0.256 + t.z*0.001; // seconds
    lean = vec2(float(UV1.y), float(UV2.x)) / 16384.0;
    shown = clamp(Normal.x, 0.0, 1.0);
}
