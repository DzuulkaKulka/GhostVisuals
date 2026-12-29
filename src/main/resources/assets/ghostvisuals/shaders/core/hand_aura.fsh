#version 330

// Drawn at a third of the screen size. Red: where the hands were, so the glow can lag behind and rise like smoke.
// Green: how close the hands are, the light around them. It takes over 100 reads per pixel, too many for full size.
uniform sampler2D DepthSampler;
#ifdef PLAYERS
uniform sampler2D SceneSampler;
#endif
uniform sampler2D PrevSampler;
uniform sampler2D TileSampler;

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

float hash(vec2 p) {
    return fract(sin(dot(p, vec2(127.1, 311.7))) * 43758.5453);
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

bool close() {
    ivec2 at = ivec2(texCoord * vec2(textureSize(DepthSampler, 0)) / tileSize()), last = textureSize(TileSampler, 0) - 1;
    for (int y = -2; y <= 2; y++) {
        for (int x = -2; x <= 2; x++) {
            if (texelFetch(TileSampler, clamp(at + ivec2(x, y), ivec2(0), last), 0).r > 0.5) return true;
        }
    }
    return false;
}

float near(float hand) {
    if (Misc.z < 0.5 || Look.w <= 0.0) return 0.0;
    if (hand > 0.5) return 1.0;
    if (!close()) return 0.0;
    float radius = reach();
    vec2 size = vec2(radius / Misc.x, radius);
    float turn = hash(gl_FragCoord.xy) * 0.3927, shift = hash(gl_FragCoord.yx + 7.0) * 0.8, sum = 0.0;
    for (int i = 0; i < 16; i++) {
        float a = float(i) * 0.3926991 + turn;
        vec2 dir = vec2(cos(a), sin(a)) * size;
        float start = float(i & 1) * 0.4 + shift * 0.5;
        for (int k = 1; k <= 7; k++) {
            float d = (float(k) - start) / 7.0;
            if (body(texCoord + dir * d) > 0.5) {
                sum += 1.0 - d * 0.85;
                break;
            }
        }
    }
    return clamp(sum / 7.0, 0.0, 1.0);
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
    fragColor = vec4(max(hand, kept), near(hand), 0.0, 1.0);
}
