#version 330

// Remembers where the hands were, so the glow can lag behind and rise like smoke.
uniform sampler2D DepthSampler;
#ifdef PLAYERS
uniform sampler2D SceneSampler;
#endif
uniform sampler2D PrevSampler;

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

void main() {
    float hand = body(texCoord);
    float kept = 0.0;
    if (Misc.y > 0.5) {
        float wobble = sin(texCoord.y * 38.0 - Look.x * 5.0 + sin(texCoord.x * 21.0 + Look.x * 2.0)) * 0.0022;
        vec2 from = texCoord - Motion.xy - vec2(wobble, Motion.w);
        vec2 px = 1.5 / vec2(textureSize(PrevSampler, 0));
        kept = texture(PrevSampler, from).r * 0.4
             + texture(PrevSampler, from + vec2(px.x, 0.0)).r * 0.15
             + texture(PrevSampler, from - vec2(px.x, 0.0)).r * 0.15
             + texture(PrevSampler, from + vec2(0.0, px.y)).r * 0.15
             + texture(PrevSampler, from - vec2(0.0, px.y)).r * 0.15;
        if (any(lessThan(from, vec2(0.0))) || any(greaterThan(from, vec2(1.0)))) kept = 0.0;
        kept = max(kept * Motion.z - 0.0045, 0.0);
    }
    fragColor = vec4(max(hand, kept), 0.0, 0.0, 1.0);
}
