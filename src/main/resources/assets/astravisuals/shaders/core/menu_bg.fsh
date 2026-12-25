#version 330

#moj_import <minecraft:dynamictransforms.glsl>

in vec2 screenPos;
flat in vec3 zenith;
flat in vec3 horizonColor;
flat in float phase;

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

float mist(vec2 p) {
    float a = 0.0, weight = 0.52;
    for (int i=0; i<5; ++i) {
        a += weight * noise(p);
        p = mat2(1.63,1.22,-1.22,1.63)*p + 13.7;
        weight *= 0.5;
    }
    return a;
}

vec3 flow() {
    vec2 drift = vec2(cos(phase*9.0), sin(phase*7.0));
    vec2 p = screenPos*0.75;
    vec2 warp = vec2(mist(p*1.3+drift*0.55), mist(p*1.3-drift.yx*0.55+7.1));
    float f = mist(p + warp*2.1);
    float g = mist(p*0.8 - warp*1.6 + 3.7);
    vec3 col = mix(zenith*0.45, zenith, smoothstep(0.28, 0.62, f));
    col = mix(col, horizonColor*0.72, smoothstep(0.48, 0.80, f)*0.85);
    vec3 other = mix(horizonColor, horizonColor.brg, 0.55);
    col = mix(col, other*0.55, smoothstep(0.50, 0.82, g)*0.6);
    return col;
}

void main() {
    vec3 col = flow();
    col *= 1.0 - 0.28*smoothstep(0.7, 2.2, length(screenPos));
    col += (hash(gl_FragCoord.xy) - 0.5)/255.0;
    fragColor = vec4(col, 1.0) * ColorModulator;
}
