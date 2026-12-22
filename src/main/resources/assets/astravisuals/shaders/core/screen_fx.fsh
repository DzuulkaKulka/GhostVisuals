#version 330

uniform sampler2D InSampler;
uniform sampler2D PrevSampler;

layout(std140) uniform FxConfig {
    vec4 Grade; // saturation, contrast, brightness, warmth
    vec4 Extra; // motion blur weight, vibrance, unused, unused
};

in vec2 texCoord;
out vec4 fragColor;

void main() {
    vec4 source = texture(InSampler, texCoord);
    vec3 c = source.rgb;
    float grey = dot(c, vec3(0.299, 0.587, 0.114));
    float spread = max(c.r, max(c.g, c.b)) - min(c.r, min(c.g, c.b));
    c = mix(vec3(grey), c, Grade.x * (1.0 + Extra.y * (1.0 - spread)));
    c = (c - 0.5) * Grade.y + 0.5;
    c *= Grade.z;
    c.r *= 1.0 + Grade.w * 0.14;
    c.b *= 1.0 - Grade.w * 0.14;
    c = clamp(c, 0.0, 1.0);
    if (Extra.x > 0.0) c = mix(c, texture(PrevSampler, texCoord).rgb, Extra.x);
    fragColor = vec4(c, source.a);
}
