#version 330

// A coarse map of where the hands are: one pixel for each tile of the screen. Far from them hand_aura can stop early.
uniform sampler2D DepthSampler;
#ifdef PLAYERS
uniform sampler2D SceneSampler;
#endif

layout(std140) uniform ChamsConfig {
    vec4 Look;   // time, style, fill opacity, glow size
    vec4 Tint;   // glow rgb, trail strength
    vec4 Motion; // camera shift xy, decay, rise
    vec4 Misc;   // aspect, has history, outline on, unused
};

in vec2 texCoord;
out vec4 fragColor;

//#if 26.2
float nearness(float depth) { return depth; }
//#else
//$ float nearness(float depth) { return 1.0 - depth; }
//#endif

// Hands: anything with depth after the hand pass. Players: their own depth, where the world is not in front.
float body(vec2 uv) {
    float d = nearness(texture(DepthSampler, uv).r);
#ifdef PLAYERS
    return step(1e-7, d) * step(nearness(texture(SceneSampler, uv).r), d * 1.002 + 1e-7);
#else
    return step(1e-7, d);
#endif
}

// The reach of the glow in screen heights.
float reach() {
#ifdef PLAYERS
    return 0.019 * Look.w;
#else
    return 0.042 * Look.w;
#endif
}

// Side of a tile in pixels: half the reach, so a pixel only has to look two tiles around.
float tileSize() {
    return max(8.0, ceil(reach() * float(textureSize(DepthSampler, 0).y) * 0.5));
}

void main() {
    float tile = tileSize();
    vec2 size = vec2(textureSize(DepthSampler, 0)), corner = floor(gl_FragCoord.xy) * tile;
    fragColor = vec4(0.0);
    if (Misc.z < 0.5 || corner.x >= size.x || corner.y >= size.y) return;
    for (float y = 1.5; y < tile; y += 3.0) {
        for (float x = 1.5; x < tile; x += 3.0) {
            vec2 at = corner + vec2(x, y);
            if (at.x < size.x && at.y < size.y && body(at / size) > 0.5) {
                fragColor = vec4(1.0);
                return;
            }
        }
    }
}
