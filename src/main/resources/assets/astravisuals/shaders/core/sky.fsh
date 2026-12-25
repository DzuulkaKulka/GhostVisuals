#version 330
#moj_import <minecraft:dynamictransforms.glsl>
#moj_import <minecraft:globals.glsl>
#moj_import <minecraft:fog.glsl>

// The whole sky as one round photo: straight up in the middle, the horizon at the rim.
uniform sampler2D Sampler0;

in vec3 skyRay;
out vec4 fragColor;

float hash(vec2 p) {
    vec3 q = fract(p.xyx * vec3(0.1031, 0.1030, 0.0973));
    q += dot(q, q.yzx + 33.33);
    return fract((q.x + q.y) * q.z);
}

float noise(vec2 p) {
    vec2 i = floor(p), f = fract(p);
    f = f*f*(3.0-2.0*f);
    return mix(mix(hash(i), hash(i+vec2(1,0)), f.x),
               mix(hash(i+vec2(0,1)), hash(i+1.0), f.x), f.y);
}

vec3 dome(vec3 d) {
    float side = max(length(d.xz), 1e-5);
    return textureLod(Sampler0, 0.5 + d.xz/side*(acos(clamp(d.y,0.0,1.0))/3.14159265), 0.0).rgb;
}

/** The ray after the cloud ceiling moved by w: far clouds move less, like real ones. */
vec3 windRay(vec3 d, vec2 w) {
    return normalize(vec3(d.x + w.x*d.y, d.y, d.z + w.y*d.y));
}

/** Small sharp stars on the six sides of a cube. */
vec3 starfield(vec3 d, float amount, float dust) {
    vec3 a = abs(d);
    vec2 p; float face;
    if (a.y >= a.x && a.y >= a.z) { p = d.xz/a.y; face = 0.0; }
    else if (a.x >= a.z) { p = d.zy/a.x; face = d.x > 0.0 ? 1.0 : 2.0; }
    else { p = d.xy/a.z; face = d.z > 0.0 ? 3.0 : 4.0; }
    float px = max(length(fwidth(d)), 0.0004);
    vec3 sum = vec3(0.0);
    for (int i=0; i<2; ++i) {
        float n = i==0 ? 150.0 : 46.0;
        vec2 cell = floor(p*n), at = fract(p*n);
        vec2 key = cell + face*311.0 + float(i)*97.0;
        float seed = hash(key + 0.5);
        float chance = i==0 ? 0.09 + 0.35*dust : 0.055;
        if (seed > chance) continue;
        vec2 c = 0.25 + 0.5*vec2(hash(key+3.1), hash(key+7.7));
        float size = max(px*0.62, i==0 ? 0.00042 : 0.00085);
        float far = length(at-c)/n;
        float light = exp(-far*far/(size*size)) * (i==0 ? 0.20+0.55*hash(key+11.0) : 0.65+0.6*hash(key+11.0));
        light *= 0.78 + 0.22*sin(GameTime*6.2831853*(240.0+floor(hash(key+5.0)*360.0)) + seed*900.0);
        sum += light*mix(vec3(0.72,0.84,1.0), vec3(1.0,0.90,0.78), hash(key+2.0));
    }
    return sum*amount;
}

void main() {
    int both = int(round(ColorModulator.a * 255.0));
    int id = both & 15;
    float stars = float(both >> 4) / 15.0;
    vec3 edge = ColorModulator.r+ColorModulator.g+ColorModulator.b > 0.0 ? ColorModulator.rgb : FogColor.rgb;
    vec3 d = normalize(skyRay);
    if (d.y <= 0.02) { // below the horizon the sky is one flat colour
        fragColor = vec4(edge,1.);
        return;
    }

    // clouds: two copies slide with the wind and take turns, so the movement never ends
    float speed = id==11 ? .15 : id==3 || id==9 ? .035 : id==1 ? .03 : .10;
    vec3 sun = vec3(.608,.772,.184);
    if (id==6) speed *= smoothstep(.12, .42, length(d-sun));
    float turn = fract(GameTime*20.0);
    vec2 wind = vec2(.92,.39)*speed;
    vec3 ray = d;
    if (id==1) { // the lights sway
        float az = atan(d.z,d.x), sway = GameTime*6.2831853;
        ray = normalize(d + vec3(0., .022*sin(az*5.+sway*30.)*sin(az*3.-sway*20.+1.3)*(1.-d.y), 0.));
    }
    float second = fract(turn+.5);
    vec3 sky = mix(dome(windRay(ray, wind*(second-.5))), dome(windRay(ray, wind*(turn-.5))), 1.-abs(turn*2.-1.));

    if (id==1) {
        float az = atan(d.z,d.x), sway = GameTime*6.2831853;
        float green = clamp((sky.g-max(sky.r,sky.b*.92))*5.5, 0., 1.);
        vec2 round1 = vec2(cos(az),sin(az));
        float rays = noise(round1*34.+vec2(cos(sway*4.),sin(sway*4.))*5.);
        float slow = noise(round1*2.2+vec2(cos(sway*9.),sin(sway*9.))*1.4);
        sky += sky*green*(1.5*slow + .9*rays*slow);
    }
    float light = dot(sky, vec3(.3,.6,.1));
    if (stars > 0.0) {
        float clear = id==9 ? 1. : 1.-smoothstep(.16,.42,light);
        if (id==6) clear *= smoothstep(.10,.30,length(d-sun));
        sky += starfield(d, stars*clear*smoothstep(.04,.30,d.y), id==9 ? smoothstep(.10,.32,light) : 0.);
    }
    sky = mix(edge, sky, smoothstep(.02,.15,d.y));
    sky += (hash(gl_FragCoord.xy)-.5)/170.;
    fragColor = vec4(sky,1.);
}
