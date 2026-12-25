#version 330

// Paints the first-person hands (every pixel with depth after the hand pass) and the glow around them.
uniform sampler2D InSampler;
uniform sampler2D DepthSampler;
#ifdef PLAYERS
uniform sampler2D SceneSampler;
#endif
uniform sampler2D AuraSampler;

layout(std140) uniform ChamsConfig {
    vec4 Look;   // time, style, fill opacity, glow size
    vec4 Tint;   // glow rgb, trail strength
    vec4 Motion; // camera shift xy, decay, rise
    vec4 Misc;   // aspect, has history, outline on, unused
};

in vec2 texCoord;
out vec4 fragColor;

float hash(vec2 p) {
    return fract(sin(dot(p, vec2(127.1, 311.7))) * 43758.5453);
}

float noise(vec2 p) {
    vec2 i = floor(p), f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    return mix(mix(hash(i), hash(i + vec2(1.0, 0.0)), f.x),
               mix(hash(i + vec2(0.0, 1.0)), hash(i + vec2(1.0, 1.0)), f.x), f.y);
}

float fbm(vec2 p) {
    float v = 0.0, a = 0.5;
    for (int i = 0; i < 4; i++) {
        v += a * noise(p);
        p = p * 2.03 + vec2(17.3, 9.1);
        a *= 0.5;
    }
    return v;
}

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

// One layer of twinkling stars: a round core with a halo, optionally with four thin rays.
vec3 stars(vec2 p, float t, float scale, float amount, float size, float rays) {
    vec2 g = p * scale;
    vec2 cell = floor(g);
    if (hash(cell) > amount) return vec3(0.0);
    vec2 d = fract(g) - 0.5 - (vec2(hash(cell + 3.1), hash(cell + 5.7)) - 0.5) * 0.3;
    float seed = hash(cell + 9.4);
    float twinkle = 0.25 + 0.75 * pow(0.5 + 0.5 * sin(t * (1.3 + 2.2 * seed) + seed * 40.0), 2.0);
    float r = length(d) / size;
    float light = exp(-r * r) + 0.35 * exp(-r * 0.9) * smoothstep(0.34, 0.1, length(d));
    vec2 ad = abs(d);
    float len = 0.34 * (0.55 + 0.45 * twinkle);
    float cross_ = exp(-ad.x * 55.0) * pow(max(1.0 - ad.y / len, 0.0), 2.0)
                 + exp(-ad.y * 55.0) * pow(max(1.0 - ad.x / len, 0.0), 2.0);
    vec3 tint = seed < 0.5 ? vec3(0.80, 0.90, 1.0) : (seed < 0.8 ? vec3(1.0, 0.80, 1.0) : vec3(1.0, 0.95, 0.80));
    return mix(tint, vec3(1.0), clamp(1.0 - r * 0.6, 0.0, 1.0)) * (light + cross_ * rays) * twinkle;
}

vec3 material(int style, vec2 p, float t) {
    if (style == 1) { // liquid metal
        vec2 q = vec2(fbm(p * 3.0 + vec2(t * 0.25, 0.0)), fbm(p * 3.0 + vec2(5.2, -t * 0.21)));
        float n = fbm(p * 2.5 + q * 2.4 + vec2(0.0, t * 0.12));
        float band = 0.5 + 0.5 * sin(n * 22.0 + t * 0.8);
        vec3 c = mix(vec3(0.10, 0.12, 0.16), vec3(0.72, 0.76, 0.84), smoothstep(0.15, 0.85, band));
        return c + vec3(0.55) * pow(band, 8.0);
    }
    if (style == 2) { // fire
        float n = fbm(vec2(p.x * 7.0, p.y * 5.0 - t * 2.2) + fbm(p * 6.0 - vec2(0.0, t * 1.4)) * 1.6);
        n = smoothstep(0.22, 0.85, n);
        vec3 c = mix(vec3(0.16, 0.0, 0.0), vec3(0.95, 0.18, 0.02), smoothstep(0.0, 0.4, n));
        c = mix(c, vec3(1.0, 0.62, 0.05), smoothstep(0.4, 0.7, n));
        return mix(c, vec3(1.0, 0.95, 0.6), smoothstep(0.7, 1.0, n));
    }
    if (style == 3) { // ocean
        vec2 q = p * 8.0 + vec2(fbm(p * 4.0 + t * 0.3), fbm(p * 4.0 - t * 0.27)) * 2.6;
        float a = 1.0 - abs(noise(q + vec2(t * 0.6, 0.0)) * 2.0 - 1.0);
        float b = 1.0 - abs(noise(q * 1.3 - vec2(0.0, t * 0.5)) * 2.0 - 1.0);
        float caustic = pow(a * b, 3.0);
        float swell = 0.5 + 0.5 * sin((p.y + fbm(p * 2.0 + t * 0.15) * 0.4) * 14.0 - t * 1.6);
        vec3 c = mix(vec3(0.01, 0.10, 0.28), vec3(0.02, 0.42, 0.62), swell);
        return c + vec3(0.55, 0.95, 1.0) * caustic * 1.3;
    }
    if (style == 4) { // lava
        float n = fbm(p * 7.0 + vec2(fbm(p * 3.0 + t * 0.08), t * -0.10) * 1.8);
        float crack = pow(1.0 - abs(n * 2.0 - 1.0), 7.0);
        float pulse = 0.8 + 0.2 * sin(t * 2.0 + n * 12.0);
        return vec3(0.09, 0.03, 0.02) + (vec3(1.0, 0.33, 0.02) * crack * 1.5 + vec3(0.9, 0.75, 0.2) * pow(crack, 3.0)) * pulse;
    }
    // galaxy
    float cloud = fbm(p * 3.0 + fbm(p * 2.0 - t * 0.05) * 2.0 + vec2(t * 0.04, 0.0));
    vec3 c = mix(vec3(0.03, 0.01, 0.10), vec3(0.45, 0.10, 0.70), smoothstep(0.3, 0.75, cloud));
    c = mix(c, vec3(0.10, 0.55, 0.95), smoothstep(0.55, 0.9, fbm(p * 4.0 - vec2(t * 0.06, 3.0))));
    return c;
}

void main() {
    vec4 source = texture(InSampler, texCoord);
    vec3 c = source.rgb;
    int style = int(Look.y + 0.5);
    float t = Look.x;
    vec2 p = vec2(texCoord.x * Misc.x, texCoord.y);
    #ifdef PLAYERS
    float radius = 0.019 * Look.w;
    float rimWidth = 0.0022;
#else
    float radius = 0.042 * Look.w;
    float rimWidth = 0.0045;
#endif
    vec2 step_ = vec2(radius / Misc.x, radius);

    if (body(texCoord) > 0.5) {
        if (style > 0) {
            float light = dot(c, vec3(0.299, 0.587, 0.114));
            #ifdef PLAYERS
            vec3 paint = material(style, p * 2.0, t)
#else
            vec3 paint = material(style, p, t)
#endif
                * (0.62 + 0.75 * light);
            c = mix(c, clamp(paint, 0.0, 1.0), Look.z);
            if (style == 5) { // stars keep their full brightness on dark sides of the hand
                vec3 sky = stars(p + vec2(t * 0.006, t * 0.003), t, 13.0, 0.45, 0.055, 1.0)
                         + stars(p + vec2(t * 0.011, 0.0) + 3.7, t, 29.0, 0.30, 0.075, 0.0) * 0.85
                         + stars(p + vec2(t * 0.017, 0.0) + 8.2, t, 70.0, 0.14, 0.12, 0.0) * 0.55;
                c = 1.0 - (1.0 - c) * (1.0 - clamp(sky * Look.z, 0.0, 1.0));
            }
        } else {
            c = mix(c, c * 0.5 + Tint.rgb * 0.35, Look.z);
        }
        if (Misc.z > 0.5 && Look.w > 0.0) {
            // bright rim just inside the silhouette
            float outside = 0.0;
            for (int i = 0; i < 8; i++) {
                float a = float(i) * 0.7853982;
                outside += 1.0 - body(texCoord + vec2(cos(a) / Misc.x, sin(a)) * rimWidth);
            }
            c = mix(c, mix(Tint.rgb, vec3(1.0), 0.55), clamp(outside / 3.0, 0.0, 1.0) * 0.9);
        }
    } else {
        float near = 0.0;
        if (Misc.z > 0.5 && Look.w > 0.0) {
            float turn = hash(gl_FragCoord.xy) * 0.3927;
            for (int i = 0; i < 16; i++) {
                float a = float(i) * 0.3926991 + turn;
                vec2 dir = vec2(cos(a), sin(a)) * step_;
                for (int k = 1; k <= 7; k++) {
                    float d = (float(k) - hash(gl_FragCoord.yx + float(i)) * 0.8) / 7.0;
                    if (body(texCoord + dir * d) > 0.5) {
                        near += 1.0 - d * 0.85;
                        break;
                    }
                }
            }
            near = clamp(near / 7.0, 0.0, 1.0);
        }
        float trail = texture(AuraSampler, texCoord).r;
        trail *= 0.55 + 0.9 * fbm(vec2(p.x * 16.0, p.y * 7.0 - t * 2.8));
        float glow = pow(near, 1.35) * 1.25;
        float amount = clamp(glow + trail * Tint.w * 1.15, 0.0, 1.0);
        vec3 light = mix(Tint.rgb, vec3(1.0), smoothstep(0.55, 1.0, glow) * 0.8);
        c = 1.0 - (1.0 - c) * (1.0 - light * amount);
    }
    fragColor = vec4(c, source.a);
}
