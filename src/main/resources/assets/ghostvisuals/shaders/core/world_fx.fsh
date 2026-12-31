#version 330

#moj_import <minecraft:fog.glsl>
#moj_import <minecraft:dynamictransforms.glsl>

// Every glowing world shape of TargetEffects, JumpCircles and Hats. The output is premultiplied:
// "ink" also covers what is behind it (so it reads in daylight), "halo" is mostly added light.

in vec4 tint;
in vec3 second;
in vec2 uv;
in vec3 place;
in vec2 fogDistance;
flat in ivec2 what;
flat in ivec2 param;

out vec4 fragColor;

const float TAU = 6.2831853;

float hash(float n) { return fract(sin(n * 127.1) * 43758.5453); }
float hash2(vec2 p) { return fract(sin(dot(p, vec2(127.1, 311.7))) * 43758.5453); }

float noise(vec2 p) {
    vec2 i = floor(p), f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    return mix(mix(hash2(i), hash2(i + vec2(1, 0)), f.x), mix(hash2(i + vec2(0, 1)), hash2(i + vec2(1, 1)), f.x), f.y);
}

vec3 hsv(float h) {
    vec3 k = clamp(abs(fract(h + vec3(0.0, 2.0 / 3.0, 1.0 / 3.0)) * 6.0 - 3.0) - 1.0, 0.0, 1.0);
    return mix(vec3(1.0), k, 0.75);
}

// a line of half width w at distance d, with edges one pixel soft
float line(float d, float w, float px) { return 1.0 - smoothstep(max(w - px, 0.0), w + px, abs(d)); }

vec2 turn(vec2 p, float a) { float c = cos(a), s = sin(a); return vec2(c * p.x + s * p.y, c * p.y - s * p.x); }

// folds the circle into n equal sectors, the middle of each one lying on +x
vec2 fold(vec2 p, float n, out float id) {
    float seg = TAU / n;
    id = floor(atan(p.y, p.x) / seg + 0.5);
    return turn(p, id * seg);
}

float segment(vec2 p, vec2 a, vec2 b) {
    vec2 ab = b - a;
    return length(p - a - ab * clamp(dot(p - a, ab) / dot(ab, ab), 0.0, 1.0));
}

void main() {
    int kind = what.x;
    bool rainbow = kind >= 100;
    if (rainbow) kind -= 100;
    float A = float(what.y) / 10000.0;
    float B = float(param.x) / 10000.0;
    float C = float(param.y) / 10000.0;
    vec3 base = tint.rgb;
    float ink = 0.0, halo = 0.0, hot = 0.6;
    // only for the solid looks: a colour of its own that covers what is behind
    vec3 paint = vec3(0.0);
    float cover = 0.0;
    float px = max(length(fwidth(uv)) * 0.7, 0.00001);

    if (kind == 0) {                    // soft light ball
        float r = length(uv);
        halo = pow(max(1.0 - r, 0.0), 2.4) * 0.8;
        ink = smoothstep(0.30, 0.06, r) * A;
        hot = 0.85;
    } else if (kind == 1) {             // ribbon: crisp core with a glow around it
        float v = abs(uv.y);
        float w = fwidth(uv.y);
        ink = 1.0 - smoothstep(max(A - w, 0.0), A + w, v);
        ink *= mix(1.0, 0.75, smoothstep(0.0, A + w, v));
        halo = pow(max(1.0 - v, 0.0), 2.6) * 0.5;
        hot = B;
    } else if (kind == 2) {             // four pointed twinkle
        float r = length(uv);
        float rays = exp(-abs(uv.x * uv.y) * 90.0) * pow(max(1.0 - r, 0.0), 2.0);
        ink = clamp(rays * 1.4 + smoothstep(0.16, 0.02, r), 0.0, 1.0);
        halo = pow(max(1.0 - r, 0.0), 3.0) * 0.5;
        hot = 0.9;
    } else if (kind == 3) {             // hanging light, brightest at y = 1
        float streak = 0.62 + 0.38 * sin(uv.x * TAU * 14.0 + B * TAU) * sin(uv.x * TAU * 5.0 - B * TAU * 2.0);
        halo = pow(clamp(uv.y, 0.0, 1.0), 1.9) * streak;
    } else if (kind == 4 || kind == 5) { // glass face: square, or one triangle of a crystal
        float d = kind == 4 ? min(min(uv.x, 1.0 - uv.x), min(uv.y, 1.0 - uv.y)) : ((1.0 - uv.y) - abs(uv.x)) * 0.5;
        float w = fwidth(d);
        vec3 n = normalize(cross(dFdx(place), dFdy(place)));
        float rim = pow(1.0 - abs(dot(n, normalize(place))), 2.0);
        float sweep = fract((uv.x + uv.y) * 0.5 - B);
        ink = (1.0 - smoothstep(max(A - w, 0.0), A + w, d)) * 0.95;
        halo = 0.16 + 0.42 * C + rim * 0.45 + exp(-d * 9.0) * 0.45 + smoothstep(0.86, 0.95, sweep) * smoothstep(1.0, 0.95, sweep) * 0.7;
        cover = 0.22 + 0.25 * C;
        paint = base * (0.35 + 0.5 * C);
        hot = 0.7;
    } else if (kind == 7) {             // soft light on the ground with a thin rim
        float r = length(uv), a = atan(uv.y, uv.x);
        halo = pow(max(1.0 - r, 0.0), 1.3) * 0.38 + exp(-abs(r - 0.72) * 14.0) * 0.4;
        ink = line(r - 0.72, 0.008, px) * (0.45 + 0.55 * pow(0.5 + 0.5 * cos(a * 2.0 - B * TAU), 3.0));
        base = mix(base, second, 0.5 + 0.5 * cos(a + B * TAU));
        halo *= smoothstep(1.0, 0.85, r);
    } else if (kind == 8) {             // a lit solid piece of hats and hit animations
        vec3 n = normalize(cross(dFdx(place), dFdy(place)));
        float rim = pow(1.0 - abs(dot(n, normalize(place))), 3.0);
        paint = base * (0.34 + 0.72 * C) + vec3(0.20) * smoothstep(0.72, 1.0, C);
        cover = A;
        halo = rim * 0.16;
    } else if (kind == 9) {             // aiming marker, drawn whole on one square facing the camera
        float r = length(uv);
        vec2 q = turn(uv, B * TAU);
        vec2 s = abs(q);
        if (s.y > s.x) s = s.yx;
        // four rounded brackets
        vec2 m = abs(q);
        float box = 0.60 + 0.05 * A;
        vec2 e = m - vec2(box - 0.12);
        float d = length(max(e, 0.0)) + min(max(e.x, e.y), 0.0) - 0.12;
        float arm = smoothstep(0.25, 0.25 + px * 2.0, min(m.x, m.y));
        ink = line(d, 0.030, px) * arm;
        halo = exp(-abs(d) * 13.0) * 0.6 * smoothstep(0.12, 0.34, min(m.x, m.y));
        // a dashed ring turning the other way and four darts pointing at the middle
        float id;
        vec2 f = fold(turn(uv, -B * TAU * 1.75), 12.0, id);
        float dash = smoothstep(0.075 + px, 0.075, abs(f.y));
        ink = max(ink, line(r - 0.40, 0.008, px) * dash * 0.8);
        halo += exp(-abs(r - 0.40) * 30.0) * 0.25;
        f = fold(q, 4.0, id);
        float dart = max(abs(f.y) - (f.x - 0.47 + 0.04 * A) * 0.55, f.x - 0.57 + 0.04 * A);
        ink = max(ink, 1.0 - smoothstep(-px, px, dart));
        base = mix(base, second, 0.5 + 0.5 * uv.y);
        hot = 0.45;
    } else if (kind >= 10 && kind < 20) { // circles on the ground, A is how far they have grown
        float r = length(uv), a = atan(uv.y, uv.x);
        float R = max(A, 0.001) * 0.84;
        float late = C;                 // 0 fresh .. 1 about to vanish
        float shimmer = 0.72 + 0.28 * cos(a * 3.0 - B * TAU * 2.0);
        base = rainbow ? hsv(a / TAU + B) : mix(base, second, 0.5 + 0.5 * cos(a - B * TAU));
        float d = r - R;
        if (kind == 10 || kind == 11 || kind == 12 || kind == 13) {
            float w = mix(0.020, 0.005, late);
            ink = line(d, w, px) * shimmer;
            halo = d > 0.0 ? exp(-d * 24.0) * 0.55 : pow(clamp(1.0 + d / (0.42 * R + 0.02), 0.0, 1.0), 3.2) * 0.6;
            halo *= shimmer;
        }
        if (kind == 10) {               // ring: a faint echo runs behind the main line
            ink = max(ink, line(r - R * mix(0.55, 0.86, late), 0.003, px) * 0.45);
        } else if (kind == 11) {        // double: a second ring with ticks between the two
            float R2 = R * 0.64;
            ink = max(ink, line(r - R2, mix(0.013, 0.004, late), px) * (1.44 - shimmer));
            halo += exp(-abs(r - R2) * 26.0) * 0.4;
            float id;
            vec2 q = fold(turn(uv, B * TAU * 0.5), 24.0, id);
            bool big = mod(id, 3.0) == 0.0;
            ink = max(ink, line(q.y, 0.004, px) * step(R * 0.70, q.x) * step(q.x, R * (big ? 0.92 : 0.78)) * 0.85);
        } else if (kind == 12) {        // disc: filled, with waves running outwards
            float inside = smoothstep(px, -px, d);
            float wave = pow(0.5 + 0.5 * cos((r / R) * 16.0 - late * 22.0), 5.0);
            halo += inside * (0.20 + 0.34 * wave * (r / R));
            cover += inside * 0.16;
            paint = base;
        } else if (kind == 13) {        // spikes: a star of blades around the ring
            float id;
            vec2 q = fold(turn(uv, B * TAU * 0.5), 16.0, id);
            float len = R * (mod(id, 2.0) == 0.0 ? 0.44 : 0.26);
            float along = (R - q.x) / len;
            float blade = abs(q.y) - 0.032 * (1.0 - along) * R / 0.84;
            float inside = step(0.0, along) * step(along, 1.0);
            ink = max(ink, (1.0 - smoothstep(-px, px, blade)) * inside * 0.95);
            halo += exp(-max(blade, 0.0) * 40.0) * inside * 0.3;
        } else if (kind == 14) {        // magic circle
            vec2 q = uv / R;
            float p = px / R, l = length(q), id;
            vec2 q1 = turn(q, B * TAU), q2 = turn(q, -B * TAU);
            ink = max(line(l - 1.0, 0.014, p), line(l - 0.90, 0.006, p) * 0.8);
            ink = max(ink, max(line(l - 0.60, 0.007, p), line(l - 0.22, 0.006, p) * 0.8));
            vec2 f = fold(q1, 48.0, id);
            ink = max(ink, line(f.y, 0.005, p) * step(0.92, l) * step(l, mod(id, 4.0) == 0.0 ? 0.985 : 0.95) * 0.8);
            // two triangles inside the ring make the six pointed star
            f = fold(q2, 3.0, id);
            float star = abs(f.x - 0.45);
            f = fold(-q2, 3.0, id);
            star = min(star, abs(f.x - 0.45));
            float in90 = step(l, 0.90);
            ink = max(ink, line(star, 0.008, p) * in90);
            halo = exp(-star * 26.0) * 0.28 * in90;
            // small rings on its points
            f = fold(turn(q2, TAU / 6.0), 6.0, id);
            float dot0 = length(f - vec2(0.90, 0.0));
            ink = max(ink, max(line(dot0 - 0.055, 0.008, p), smoothstep(0.026 + p, 0.026 - p, dot0)));
            // letters nobody can read
            f = fold(q1, 18.0, id);
            vec2 g = (f - vec2(0.75, 0.0)) / 0.055;
            float h = mod(id + 18.0, 18.0), gp = p / 0.055;
            float rune = segment(g, vec2(-1.0, 0.0), vec2(1.0, 0.0));
            if (hash(h) > 0.4) rune = min(rune, segment(g, vec2(1.0, 0.0), vec2(0.2, 0.8)));
            if (hash(h + 7.0) > 0.4) rune = min(rune, segment(g, vec2(0.1, 0.0), vec2(-0.6, -0.8)));
            if (hash(h + 13.0) > 0.5) rune = min(rune, segment(g, vec2(-0.8, 0.7), vec2(0.0, 0.0)));
            if (hash(h + 19.0) > 0.5) rune = min(rune, segment(g, vec2(1.0, 0.0), vec2(0.3, -0.8)));
            ink = max(ink, line(rune, 0.14, gp) * 0.9);
            halo += exp(-abs(l - 1.0) * 16.0) * 0.45 + exp(-abs(l - 0.60) * 22.0) * 0.2 + max(1.0 - l, 0.0) * 0.14;
            ink *= 0.8 + 0.2 * cos(a * 2.0 - B * TAU * 4.0);
        } else if (kind == 15) {        // ripples: like a drop falling into water
            for (int i = 0; i < 4; i++) {
                float Ri = R - float(i) * 0.17;
                if (Ri <= 0.02) break;
                float k = 1.0 - float(i) * 0.24, di = r - Ri;
                ink = max(ink, line(di, 0.009 * k, px) * k * 0.9);
                halo += (di > 0.0 ? exp(-di * 40.0) : exp(di * 13.0)) * 0.42 * k;
            }
        } else if (kind == 16) {        // hexagons lit by a passing wave
            vec2 g = uv * 6.5;
            const vec2 s = vec2(1.0, 1.7320508);
            vec4 hc = floor(vec4(g, g - vec2(0.5, 1.0)) / s.xyxy) + 0.5;
            vec4 h = vec4(g - hc.xy * s, g - (hc.zw + 0.5) * s);
            bool near = dot(h.xy, h.xy) < dot(h.zw, h.zw);
            vec2 cell = near ? h.xy : h.zw, id = near ? hc.xy : hc.zw + 7.5;
            vec2 centre = (g - cell) / 6.5;
            vec2 ab = abs(cell);
            float edge = 0.5 - max(dot(ab, s * 0.5), ab.x);
            float cr = length(centre), away = (cr - R * 1.02) * 5.5;
            float lit = away > 0.0 ? exp(-away * away * 4.0) : exp(-away * away * 0.55);
            lit *= 0.7 + 0.3 * hash2(id) ;
            lit *= smoothstep(0.86, 0.80, cr);
            float gp = px * 6.5;
            ink = line(edge - 0.07, 0.024, gp) * lit;
            halo = smoothstep(0.05, 0.10, edge) * lit * lit * (0.30 + 0.45 * hash2(id + 3.0)) + exp(-abs(edge - 0.07) * 14.0) * lit * 0.25;
        } else if (kind == 17) {        // flower
            float turnBy = B * TAU;
            for (int i = 0; i < 2; i++) {
                float n = 4.0, at = a + (i == 0 ? turnBy : -turnBy) + float(i) * 0.3927;
                float c = cos(at * n), size = R * (i == 0 ? 1.0 : 0.62);
                float rose = size * (0.62 + 0.38 * c);
                float slope = size * 0.38 * n * abs(sin(at * n)) / max(r, 0.02);
                float df = (r - rose) / sqrt(1.0 + slope * slope);
                ink = max(ink, line(df, mix(0.012, 0.004, late), px));
                halo += df > 0.0 ? exp(-df * 30.0) * 0.35 : pow(clamp(1.0 + df / (size * 0.5), 0.0, 1.0), 3.0) * 0.45;
            }
            ink = max(ink, smoothstep(R * 0.10 + px, R * 0.10 - px, r) * 0.8);
        }
        float edge = smoothstep(1.0, 0.90, r);
        ink *= edge;
        halo *= edge;
        hot = 0.5;
    } else if (kind >= 20) {            // cone hat: x runs around, y from the tip (0) to the brim (1)
        vec3 n = normalize(cross(dFdx(place), dFdy(place)));
        float facing = abs(dot(n, normalize(place)));
        float rim = pow(1.0 - facing, 2.5);
        float u = uv.x, v = uv.y;
        float inner = C;                // the side seen from below
        vec2 w = fwidth(uv);
        base = rainbow ? hsv(u + B) : mix(second, base, smoothstep(0.0, 0.85, v));
        float brim = smoothstep(0.955 - w.y, 0.965, v);
        if (kind == 20) {               // glowing glass
            float rib = abs(fract(u * 16.0) - 0.5) / 16.0;
            float sheen = pow(0.5 + 0.5 * cos(TAU * (u - B)), 14.0) + 0.6 * pow(0.5 + 0.5 * cos(TAU * (u - B * 2.0 + 0.4)), 24.0);
            float body = 0.62 + 0.38 * facing;
            cover = 0.62;
            paint = base * body;
            halo = rim * 0.55 + sheen * 0.32 * v + exp(-(1.0 - v) * 9.0) * 0.45 + exp(-v * 9.0) * 0.5;
            ink = max(line(0.5 / 16.0 - rib, 0.0008, w.x) * 0.35 * smoothstep(0.05, 0.4, v), brim * 0.95);
            ink = max(ink, line(v - 0.72, 0.004, w.y) * 0.4);
            hot = 0.55;
        } else if (kind == 21) {        // woven straw
            float lanes = 44.0, rows = 13.0;
            vec2 g = vec2(u * lanes, v * rows);
            float odd = mod(floor(g.x) + floor(g.y), 2.0);
            vec2 f = fract(g) - 0.5;
            float fine = clamp(1.0 - max(fwidth(g.x), fwidth(g.y)) * 1.2, 0.0, 1.0);
            float bump = odd > 0.5 ? 1.0 - abs(f.x) * 1.1 : 0.86 - abs(f.y) * 0.9;
            float grain = noise(vec2(floor(g.x) * 3.7, floor(g.y) * 5.1)) * 0.16;
            float fiber = noise(vec2(g.x * 6.0, g.y * 6.0)) * 0.12 * fine;
            float weave = mix(0.74, bump, 0.55 * fine) + grain + fiber - 0.12;
            vec3 straw = base * weave;
            float hoop = max(brim, max(line(v - 0.38, 0.012, w.y), line(v - 0.70, 0.012, w.y)));
            hoop = max(hoop, smoothstep(0.09, 0.07, v));
            straw = mix(straw, base * vec3(0.50, 0.40, 0.30) * (0.85 + 0.15 * sin(u * TAU * 60.0) * fine), hoop * 0.85);
            float light = (0.66 + 0.34 * facing) * mix(1.0, 0.55, inner);
            paint = straw * light * A;
            cover = 1.0;
            ink = 0.0;
        } else if (kind == 22) {        // neon wire
            float rib = abs(fract(u * 12.0 + 0.5) - 0.5) / 12.0;
            float wide = 0.0022 / max(v, 0.08);
            float row = min(min(abs(v - 0.34), abs(v - 0.62)), abs(v - 0.84));
            ink = max(line(rib, wide, w.x), line(row, 0.008, w.y));
            ink = max(ink, max(brim, smoothstep(0.05, 0.03, v)));
            float beat = 0.55 + 0.45 * cos(TAU * (v * 1.5 - B * 3.0));
            halo = (exp(-rib * v * 110.0) * 0.45 + exp(-row * 32.0) * 0.4) * (0.5 + beat) + 0.05;
            ink *= 0.55 + 0.45 * beat;
            cover = 0.10;
            paint = base * 0.25;
            hot = 0.55;
        } else {                        // a piece of night sky
            vec2 p = turn(vec2(cos(u * TAU), sin(u * TAU)) * v, B * TAU);
            float cloud = noise(p * 3.0 + 4.0) * 0.6 + noise(p * 7.0 + 9.0) * 0.3 + noise(p * 15.0) * 0.15;
            float arms = 0.5 + 0.5 * cos(atan(p.y, p.x) * 2.0 + v * 7.0);
            float dust = smoothstep(0.35, 0.95, cloud * (0.65 + 0.55 * arms));
            paint = mix(vec3(0.015, 0.012, 0.05), base * 0.75, dust) + second * dust * dust * 0.35;
            vec2 sg = p * 15.0, cell = floor(sg);
            float star = hash2(cell + 3.0);
            vec2 at = fract(sg) - 0.5 - (vec2(hash2(cell + 11.0), hash2(cell + 23.0)) - 0.5) * 0.6;
            float blink = 0.6 + 0.4 * sin(TAU * (B * 8.0 + star * 9.0));
            float sr = length(at) - 0.03;
            ink = star > 0.55 ? (smoothstep(0.10, 0.0, sr) * blink) : 0.0;
            ink = max(ink, brim * 0.9);
            halo = rim * 0.55 + exp(-(1.0 - v) * 10.0) * 0.4;
            cover = 0.94;
            hot = 0.75;
        }
        if (kind != 21) {
            float dim = mix(1.0, 0.55, inner);
            paint *= dim;
            halo *= dim;
            ink *= mix(1.0, 0.75, inner);
            // the opacity setting drives the body, the lines stay readable
            cover *= A;
            halo *= 0.45 + 0.55 * A;
        }
    }

    ink = clamp(ink, 0.0, 1.0);
    halo = max(halo, 0.0);
    vec3 light = base * halo + mix(base, vec3(1.0), hot) * ink;
    float solid = clamp(cover, 0.0, 1.0);
    vec3 rgb = paint * solid * (1.0 - ink * 0.8) + light;
    float alpha = clamp(solid + ink * 0.8 + halo * 0.35 * (1.0 - solid), 0.0, 1.0);
    float strength = tint.a * (1.0 - total_fog_value(fogDistance.x, fogDistance.y, FogEnvironmentalStart, FogEnvironmentalEnd,
            FogRenderDistanceStart, FogRenderDistanceEnd));
    vec4 result = vec4(rgb, alpha) * strength;
    if (max(max(result.r, result.g), max(result.b, result.a)) < 0.003) discard;
#ifdef DEPTH_ONLY
    if (result.a < 0.4) discard;
#endif
    fragColor = result * ColorModulator;
}
