#version 330

#moj_import <minecraft:dynamictransforms.glsl>

in vec2 screenPos;
flat in vec3 zenith;
flat in vec3 horizonColor;
flat in int styleId;
flat in float phase;
flat in float starLight;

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

vec3 ambience() {
    vec3 d = normalize(vec3(screenPos.x*0.9, screenPos.y*0.5+0.55, -1.0));
    float h = clamp(d.y,0.0,1.0);
    int id = styleId;
    vec2 drift = vec2(cos(phase*9.0),sin(phase*9.0));
    vec2 p = d.xz / (0.32 + h);
    vec3 sky = mix(horizonColor,zenith,smoothstep(0.0,1.0,pow(h,0.62)));
    vec2 uv = d.xz/(1.0+h);
    float grain = mist(uv*5.0+drift*0.32);
    vec3 tint = mix(zenith,horizonColor,0.65);
    vec2 cell = floor(screenPos*110.0);
    float seed = hash(cell);
    vec2 inCell = fract(screenPos*110.0)-0.5;
    float star = step(0.988,seed)*smoothstep(0.32,0.0,length(inCell));
    star *= 0.55+0.45*sin(phase*420.0+seed*900.0);
    sky += vec3(star*starLight*smoothstep(0.05,0.4,h));
    if(id==1 || id==5 || id==10) {
        vec3 light = id==1 ? vec3(.12,.95,.69) : (id==5 ? vec3(.25,.68,1.) : vec3(1.,.51,.79));
        float r = length(uv+vec2(.13,-.09));
        float ph = dot(uv,vec2(12.,5.))+drift.x;
        float fold = r-.53+.075*sin(ph)+.13*(grain-.5);
        float rays = .46+.54*noise(uv*vec2(180.,24.)+drift);
        float sheet = exp(-abs(fold)*12.)*smoothstep(-.16,.025,fold);
        sky += rays*sheet*mix(light,vec3(.49,.31,.95),smoothstep(.0,.13,fold));
        sky += light*.24*exp(-abs(fold-.022)*95.);
    } else if(id==3 || id==6 || id==9 || id==11) {
        vec3 axis = normalize(vec3(.48,.44,-.76));
        float radius = length(d-axis);
        vec2 q = vec2(dot(d,normalize(cross(axis,vec3(0,1,0)))),dot(d,normalize(cross(axis,cross(axis,vec3(0,1,0))))));
        float ring = length(vec2(q.x,q.y*3.8));
        float belts = smoothstep(.19,.20,ring)*(1.-smoothstep(.32,.35,ring));
        float bands = .5+.25*sin(210.*ring)+.2*sin(470.*ring);
        vec3 rim = id==6 ? vec3(1.,.41,.12) : tint+vec3(.16,.18,.35);
        sky += rim*grain*grain*.35;
        sky += rim*exp(-abs(radius-.145)*39.)*.55;
        float edge = smoothstep(.142,.146,radius);
        sky = mix(zenith*.53+rim*.22*pow(clamp(radius/.145,0.,1.),8.),sky,edge);
        sky += rim*belts*bands*step(.0,dot(axis,d))*max(edge,step(0.,q.y));
    } else {
        vec2 wind = p*vec2(1.2,5.6)+drift*.5;
        float vapor = mist(wind+grain*1.7);
        float bank = smoothstep(.41,.69,vapor);
        float silver = exp(-abs(vapor-.54)*28.);
        sky = mix(sky,tint,bank*.55);
        sky += (id==0 || id==8 ? vec3(1.,.48,.21) : vec3(.83,.82,1.))*(silver*.13+bank*.11);
    }
    vec3 col = mix(horizonColor,sky,smoothstep(.02,.23,h));
    // Dark hills of mist under the horizon keep the lower half calm.
    float ridge = -0.62 + 0.22*mist(vec2(screenPos.x*1.7+4.0, 1.0));
    col = mix(col, zenith*0.42 + horizonColor*0.07, smoothstep(ridge+0.01, ridge-0.01, screenPos.y)*0.88);
    float ridge2 = -0.84 + 0.20*mist(vec2(screenPos.x*2.6+19.0, 4.0));
    col = mix(col, zenith*0.20, smoothstep(ridge2+0.01, ridge2-0.01, screenPos.y)*0.92);
    return col;
}

void main() {
    vec3 col = styleId >= 100 ? flow() : ambience();
    col *= 1.0 - 0.28*smoothstep(0.7, 2.2, length(screenPos));
    col += (hash(gl_FragCoord.xy) - 0.5)/255.0;
    fragColor = vec4(col, 1.0) * ColorModulator;
}
