#version 330

#moj_import <minecraft:dynamictransforms.glsl>

uniform sampler2D Sampler0;

in vec4 vertexColor;
in vec2 texCoord;

out vec4 fragColor;

void main() {
    vec3 rgb = texture(Sampler0, texCoord).rgb;
    float alpha = vertexColor.a;
    if (alpha < 0.002) {
        discard;
    }
    fragColor = vec4(rgb * vertexColor.rgb, alpha) * ColorModulator;
}
