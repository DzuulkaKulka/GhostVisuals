#version 330
#moj_import <minecraft:dynamictransforms.glsl>
#moj_import <minecraft:globals.glsl>
#moj_import <minecraft:fog.glsl>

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

float mist(vec2 p) {
    float a = 0.0, weight = 0.52;
    for (int i=0; i<5; ++i) {
        a += weight * noise(p);
        p = mat2(1.63,1.22,-1.22,1.63)*p + 13.7;
        weight *= 0.5;
    }
    return a;
}

void main() {
    int id = int(round(ColorModulator.a * 255.0));
    vec3 d = normalize(skyRay);
    float h = clamp(d.y,0.0,1.0);
    if (d.y <= 0.02) { // below the horizon the sky is one flat colour
        fragColor = vec4(FogColor.rgb,1.);
        return;
    }
    float t = GameTime * 6.2831853;
    vec2 drift = vec2(cos(t*5.0),sin(t*5.0));
    vec2 p = d.xz / (0.32 + h);
    vec3 horizon = FogColor.rgb;
    vec3 sky = mix(horizon,ColorModulator.rgb,smoothstep(0.0,1.0,pow(h,0.62)));
    // Stereographic coordinates stay continuous across the pole.
    vec2 uv = d.xz/(1.0+h);
    float grain = mist(uv*5.0+drift*0.32);
    vec3 tint = mix(ColorModulator.rgb,horizon,0.65);
    if(id==1 || id==5 || id==10) {
        vec3 light = id==1 ? vec3(.12,.95,.69) : (id==5 ? vec3(.25,.68,1.) : vec3(1.,.51,.79));
        float r = length(uv+vec2(.13,-.09));
        float phase = dot(uv,vec2(12.,5.))+drift.x;
        float fold = r-.53+.075*sin(phase)+.13*(grain-.5);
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
        sky = mix(ColorModulator.rgb*.53+rim*.22*pow(clamp(radius/.145,0.,1.),8.),sky,edge);
        sky += rim*belts*bands*step(.0,dot(axis,d))*max(edge,step(0.,q.y));
    } else {
        vec2 wind = p*vec2(1.2,5.6)+drift*.5;
        float vapor = mist(wind+grain*1.7);
        float bank = smoothstep(.41,.69,vapor);
        float silver = exp(-abs(vapor-.54)*28.);
        sky = mix(sky,tint,bank*.55);
        sky += (id==0 || id==8 ? vec3(1.,.48,.21) : vec3(.83,.82,1.))*(silver*.13+bank*.11);
    }
    fragColor = vec4(mix(horizon,sky,smoothstep(.02,.23,h)),1.);
}
