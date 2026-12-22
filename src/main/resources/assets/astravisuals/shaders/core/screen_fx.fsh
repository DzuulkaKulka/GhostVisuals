#version 330

uniform sampler2D InSampler;
uniform sampler2D PrevSampler;

layout(std140) uniform FxConfig {
    vec4 Grade; // saturation, contrast, brightness, warmth
    vec4 Extra; // motion blur weight, vibrance, aspect, unused
    vec4 Tint;  // rgb, strength
    vec4 Drops[6]; // rain on the lens: x, y, radius (screen heights), strength
};

in vec2 texCoord;
out vec4 fragColor;

void main() {
    // A drop bends what is behind it like a small lens.
    vec2 uv = texCoord;
    float rim = 0.0, shine = 0.0;
    for (int i = 0; i < 6; i++) {
        vec4 d = Drops[i];
        if (d.w <= 0.0) continue;
        vec2 p = (texCoord - d.xy) * vec2(Extra.z, 1.0) / d.z;
        // narrower towards the top, where the water runs from
        p.x *= 1.0 + 0.35 * clamp(p.y, -0.2, 1.0);
        p.y *= 0.82;
        float r = length(p);
        if (r >= 1.0) continue;
        float inside = (1.0 - smoothstep(0.82, 1.0, r)) * d.w;
        uv -= (texCoord - d.xy) * inside * (1.55 - 0.5 * r * r);
        rim = max(rim, smoothstep(0.45, 0.9, r) * inside);
        shine = max(shine, (1.0 - smoothstep(0.05, 0.3, length(p - vec2(-0.32, 0.38)))) * d.w);
    }
    vec4 source = texture(InSampler, uv);
    vec3 c = source.rgb;
    float grey = dot(c, vec3(0.299, 0.587, 0.114));
    float spread = max(c.r, max(c.g, c.b)) - min(c.r, min(c.g, c.b));
    c = mix(vec3(grey), c, Grade.x * (1.0 + Extra.y * (1.0 - spread)));
    c = (c - 0.5) * Grade.y + 0.5;
    c *= Grade.z;
    c.r *= 1.0 + Grade.w * 0.14;
    c.b *= 1.0 - Grade.w * 0.14;
    c = clamp(c, 0.0, 1.0);
    if (Tint.a > 0.0) {
        // Recolour keeping the brightness, with a little of the colour left in the shadows.
        vec3 toned = Tint.rgb / max(dot(Tint.rgb, vec3(0.299, 0.587, 0.114)), 0.35);
        // part multiply (keeps the detail), part flat colour (reaches dark and blue places too)
        vec3 flatTint = Tint.rgb * (0.3 + 0.8 * dot(c, vec3(0.299, 0.587, 0.114)));
        vec3 target = clamp(mix(c * toned, flatTint, 0.3 + 0.3 * Tint.a), 0.0, 1.0);
        c = mix(c, target, min(1.0, sqrt(Tint.a) * 1.15));
    }
    if (Extra.x > 0.0) c = mix(c, texture(PrevSampler, texCoord).rgb, Extra.x);
    c = c * (1.0 - rim * 0.28) + vec3(shine * 0.55 + rim * max(0.0, 0.5 - texCoord.y) * 0.1);
    fragColor = vec4(c, source.a);
}
