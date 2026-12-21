#version 330

#moj_import <minecraft:dynamictransforms.glsl>

in vec2 screenPos;
flat in float aspect;
flat in vec3 zenith;
flat in vec3 horizonColor;
flat in int styleId;
flat in float phase;
flat in float starLight;
flat in vec2 planetShift;
flat in float planetSquash;
flat in float planetSpin;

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

bool planetary(int id) {
    return id==3 || id==6 || id==9 || id==11;
}

vec3 planet(vec3 col, int id, vec3 tint) {
    vec2 q = screenPos - vec2(aspect*0.40, 0.20) - planetShift;
    // jelly: stretched along the push, thinner across it
    vec2 axis = length(planetShift) > 0.004 ? normalize(planetShift) : vec2(1.0, 0.0);
    vec2 along = axis*dot(q, axis);
    q = along/(1.0+planetSquash) + (q-along)*(1.0+planetSquash*0.7);
    const float R = 0.31;
    float dist = length(q);
    float px = max(fwidth(q.y), 0.001);
    vec3 rim = id==6 ? vec3(1.,.41,.12) : tint+vec3(.16,.18,.35);
    col += rim*exp(-max(dist-R,0.)*13.)*.34;

    // tilted ring: the same frame turns the cloud bands on the surface
    float tilt = 0.349 + planetShift.x*0.9;
    vec2 r = mat2(cos(tilt), sin(tilt), -sin(tilt), cos(tilt)) * q;
    float disc = 1.-smoothstep(R-px, R+px, dist);
    if (disc > 0.) {
        vec2 n = q/R;
        vec3 normal = vec3(n, sqrt(max(0., 1.-dot(n,n))));
        float lit = smoothstep(-.18, .92, dot(normal, normalize(vec3(-.55,.55,.62))));
        float lat = r.y/R;
        vec2 turned = vec2(cos(planetSpin), sin(planetSpin))*2.4;
        float swirl = mist(vec2(r.x/R*1.6/(.55+.45*normal.z), lat*5.5) + phase*3. + turned - vec2(2.4, 0.));
        float stripes = mist(vec2(lat*7.0 + swirl*1.4, 3.0));
        vec3 surface = mix(horizonColor*.55 + rim*.12, rim*.78, smoothstep(.34,.70,stripes));
        surface *= .82 + .36*swirl;
        vec3 body = mix(zenith*.34, surface, lit);
        body += rim*pow(1.-normal.z, 3.)*(.20+.55*lit);
        col = mix(col, body, disc);
    }

    // the ring's own shadow and the ring: the far half hides behind the ball
    float e = length(vec2(r.x, r.y/0.24))/R;
    float pe = max(fwidth(e), 0.002);
    float belt = smoothstep(1.34-pe, 1.34+pe, e)*(1.-smoothstep(2.08-pe, 2.08+pe, e));
    float gap = 1.-.8*(1.-smoothstep(.02, .02+pe, abs(e-1.78)));
    float bands = .55+.25*sin(e*31.)+.2*sin(e*73.);
    float front = smoothstep(px, -px, r.y);
    float show = belt*gap*max(front, 1.-disc);
    vec3 ringColor = mix(rim, vec3(1.), .28) * (.62+.38*bands);
    return mix(col, ringColor, show*(.30+.55*bands));
}

vec3 ambience() {
    vec3 d = normalize(vec3(screenPos.x*0.9, screenPos.y*0.5+0.55, -1.0));
    float h = clamp(d.y,0.0,1.0);
    int id = styleId & 31;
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
        // only the haze lives in sky space; the planet is drawn flat on the screen so it stays round
        sky += (tint+vec3(.16,.18,.35))*grain*grain*.3;
    } else {
        vec2 wind = p*vec2(1.2,5.6)+drift*.5;
        float vapor = mist(wind+grain*1.7);
        float bank = smoothstep(.41,.69,vapor);
        float silver = exp(-abs(vapor-.54)*28.);
        sky = mix(sky,tint,bank*.55);
        sky += (id==0 || id==8 ? vec3(1.,.48,.21) : vec3(.83,.82,1.))*(silver*.13+bank*.11);
    }
    vec3 col = mix(horizonColor,sky,smoothstep(.02,.23,h));
    // tile pages set bit 32: a planet behind the tiles only gets in the way
    if (planetary(id) && (styleId & 32) == 0) col = planet(col, id, tint);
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
