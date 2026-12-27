#version 330

#moj_import <minecraft:dynamictransforms.glsl>

// A photo behind the menu that is alive: water, mist, snow, petals and light move in it.
uniform sampler2D Sampler0;

in vec2 screenPos;
flat in float aspect;
flat in int styleId;
flat in float time;
flat in vec2 lean;
flat in float shown;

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
    for (int i=0; i<4; ++i) {
        a += weight * noise(p);
        p = mat2(1.63,1.22,-1.22,1.63)*p + 13.7;
        weight *= 0.5;
    }
    return a;
}

float box(float v, float a, float b, float soft) {
    return smoothstep(a-soft, a+soft, v)*(1.0-smoothstep(b-soft, b+soft, v));
}

/** Specks that drift: size in screen heights, one per cell at most. */
float specks(float n, vec2 move, float size, float chance, float swing) {
    vec2 p = screenPos + lean*(0.10 + 0.5/n);
    p.x += swing*sin(time*0.7 + p.y*3.0);
    p = p*n - move*n*time;
    vec2 cell = floor(p), key = cell + n*17.0;
    if (hash(key) > chance) return 0.0;
    vec2 c = 0.3 + 0.4*vec2(hash(key+3.3), hash(key+9.1));
    float r = size*n*(0.6+0.8*hash(key+5.7));
    return smoothstep(r, r*0.25, length(fract(p)-c));
}

/** One layer of petals: thin ellipses that tumble as they fall. */
vec2 petal(float n, vec2 move, float size) {
    vec2 p = screenPos + lean*(0.12 + 0.6/n);
    p.x += 0.05*sin(time*0.5 + p.y*2.0 + n);
    p = p*n - move*n*time;
    vec2 key = floor(p) + n*31.0;
    if (hash(key) > 0.20) return vec2(0.0);
    vec2 q = fract(p) - 0.32 - 0.36*vec2(hash(key+3.3), hash(key+9.1));
    float a = time*(0.6+hash(key+1.0)) + hash(key+2.0)*6.28;
    q = mat2(cos(a),sin(a),-sin(a),cos(a))*q;
    float open = 0.35 + 0.65*abs(sin(time*(0.8+hash(key+4.0)) + hash(key+6.0)*6.28));
    float r = size*n*(0.7+0.6*hash(key+7.0));
    float d = length(vec2(q.x, q.y/(0.62*open) + q.x*q.x*1.4/r));
    return vec2(smoothstep(r, r*0.72, d), open);
}

/** The bright edges of the waves in the photo itself catch the light one after another. */
float crest(vec2 at, float edge) {
    vec2 o = vec2(.004,.009), e = vec2(.0007,.0012); // the crest itself is read softly too, or its rim turns into hard white dots
    vec3 here = texture(Sampler0,at+e).rgb + texture(Sampler0,at-e).rgb + texture(Sampler0,at+vec2(e.x,-e.y)).rgb + texture(Sampler0,at+vec2(-e.x,e.y)).rgb;
    vec3 round4 = texture(Sampler0,at+vec2(0.,o.y)).rgb + texture(Sampler0,at-vec2(0.,o.y)).rgb
                + texture(Sampler0,at+vec2(o.x,0.)).rgb + texture(Sampler0,at-vec2(o.x,0.)).rgb;
    float rise = smoothstep(0.0, edge, dot(here-round4,vec3(.3,.6,.1))*.25);
    float twinkle = noise(at*vec2(46.,90.)+vec2(time*.55,-time*.8))*noise(at*vec2(21.,34.)-vec2(time*.35,time*.2));
    return rise*rise*smoothstep(.18,.60,twinkle);
}

/** The photo itself. In a small window it is shrunk, and then four samples per pixel keep fine twigs and grass from flickering. */
vec3 photo(vec2 at, vec2 dx, vec2 dy, float shrink) {
    if (shrink < 1.15) return texture(Sampler0, at).rgb;
    vec2 a = dx*.125 + dy*.375, b = dx*.375 - dy*.125;
    return (texture(Sampler0, at+a).rgb + texture(Sampler0, at-a).rgb + texture(Sampler0, at+b).rgb + texture(Sampler0, at-b).rgb)*.25;
}

void main() {
    int id = styleId;
    const float WIDE = 16.0/9.0;
    // where the ground begins, so that the near half leans further than the far one
    float line = id==0 ? .62 : id==1 ? .50 : id==2 ? .55 : id==7 ? .58 : id==8 ? .30 : id==9 ? .80 : id==10 ? .24 : id==11 ? .62 : .60;
    vec2 p = screenPos/max(aspect/WIDE, 1.0)*0.94*(1.0 + 0.012*sin(time*0.05));
    vec2 uv = vec2(0.5 + 0.5*p.x/WIDE, 0.5 - 0.5*p.y);
    vec2 dx = dFdx(uv), dy = dFdy(uv);
    float shrink = abs(dy.y)*float(textureSize(Sampler0, 0).y);
    float near = smoothstep(line, 1.05, uv.y);
    if (id==3 || id==5) near = smoothstep(0.25, 1.0, length((uv-vec2(.62,.55))*vec2(1.0,1.2))*1.5); // caves: the walls are near
    uv += vec2(lean.x,-lean.y)*(0.004 + 0.012*near);
    vec2 at = uv;

    // water
    float wave = 0.0;
    if (id==1) wave = box(uv.y,.525,.80,.02)*box(uv.x,.17,.62,.06);
    else if (id==7) wave = smoothstep(.585,.66,uv.y);
    else if (id==10) wave = box(uv.y,.235,.80,.02)*(.35+.65*smoothstep(.2,.6,uv.y));
    else if (id==11) wave = box(uv.y,.64,.80,.02)*box(uv.x,.33,.66,.05);
    if (wave > 0.0) {
        float deep = clamp((uv.y-line)/(1.0-line), 0.02, 1.0);
        vec2 w = vec2(uv.x*22.0/(0.18+deep), uv.y*70.0/(0.25+deep));
        float a = noise(w + vec2(time*0.35, time*0.9)) - noise(w*1.7 + vec2(-time*0.45, time*0.7) + 9.0);
        at += vec2(a*0.0036, a*0.0050)*(0.25+deep)*wave;
    }
    // grass and branches in the wind
    if (id==8) at.x += 0.0022*smoothstep(.45,1.0,uv.y)*sin(time*1.1 + uv.x*9.0 + noise(uv*14.0)*4.0);
    if (id==4) at += 0.0016*vec2(sin(time*0.8+uv.y*7.0+uv.x*5.0), cos(time*0.65+uv.x*8.0))*smoothstep(.12,.42,abs(uv.x-.47));
    if (id==1) at.y += 0.008*sin(uv.x*11.0+time*0.22)*sin(uv.x*6.0-time*0.13)*(1.0-smoothstep(.22,.38,uv.y));

    float slide = id==0 ? .022 : id==6 ? .020 : id==10 ? .02 : id==8 ? .015 : 0.0;
    if (slide > 0.0) { // clouds drift slowly there and back, as one picture, so they stay sharp
        float top = id==0 ? .42 : id==6 ? .40 : id==10 ? .17 : .12;
        float amount = slide*(1.0-smoothstep(top*.6, top, uv.y));
        if (id==6) amount *= smoothstep(.09,.24,length((uv-vec2(.5,.198))*vec2(WIDE,1.0)));
        at.x += amount*.6*sin(time*.07);
    }
    vec3 col = photo(at, dx, dy, shrink);
    float light = dot(col, vec3(.3,.6,.1));

    if (id==0) {
        float haze = mist(vec2(uv.x*5.0-time*.02, uv.y*13.0+time*.006));
        col += vec3(.95,.45,.18)*box(uv.y,.52,.74,.09)*smoothstep(.40,.85,haze)*.20;
        col += vec3(1.,.62,.30)*(specks(7., vec2(.020,.012), .0032, .30, .02)+specks(12., vec2(.012,.018), .0020, .35, .02))*.45;
    } else if (id==1) {
        float green = clamp((col.g-max(col.r,col.b*.95))*6.0, 0., 1.);
        float slow = noise(vec2(uv.x*7.0+time*.10, time*.07)), rays = noise(vec2(uv.x*60.0+time*.25, time*.12));
        col += col*green*(.95*slow+.55*rays*slow);
        float haze = mist(vec2(uv.x*4.0-time*.025, uv.y*20.0));
        col += vec3(.42,.55,.60)*box(uv.y,.485,.53,.02)*smoothstep(.35,.8,haze)*.28;
        col += vec3(.85,.93,1.)*(specks(9., vec2(-.012,-.050), .0034, .30, .03)+specks(17., vec2(-.008,-.035), .0020, .35, .02)*.7)*.42;
    } else if (id==2) {
        float haze = mist(vec2(uv.x*3.0-time*.03, uv.y*8.0+time*.004));
        col = mix(col, vec3(.86,.89,.92), box(uv.y,.38,.60,.08)*smoothstep(.35,.8,haze)*.55);
    } else if (id==3) {
        vec2 cell = floor(uv*vec2(260.,146.));
        float gem = smoothstep(.10,.26,min(col.r,col.b)-col.g*.95)*smoothstep(.25,.6,light+.15);
        float spark = pow(max(0., sin(time*(.6+hash(cell+2.)*1.1)+hash(cell)*6.28)), 24.);
        spark *= (1.0-smoothstep(.05, .5, length(fract(uv*vec2(260.,146.))-.5))); // round, not a square
        col += vec3(.85,.65,1.)*gem*(spark*1.3*step(.72,hash(cell+8.))+.10*sin(time*.7+uv.x*9.));
        float glow = exp(-8.*length((uv-vec2(.665,.50))*vec2(1.3,1.6)));
        col += vec3(.50,.38,.78)*glow*(.10+.40*mist(uv*vec2(7.,6.)+vec2(-time*.05,time*.02)))*.5;
        col += vec3(.80,.70,1.)*specks(8., vec2(.007,.010), .0024, .35, .02)*.40;
    } else if (id==5) {
        float beam = exp(-7.*length((uv-vec2(.43,.86))*vec2(1.5,1.8)));
        col += vec3(.50,.80,.95)*beam*mist(uv*vec2(6.,5.)+vec2(time*.04,-time*.03))*.30;
        col *= 1.0+.16*(noise(uv*vec2(16.,12.)+vec2(time*.12,-time*.09))-.5)*smoothstep(.15,.6,light);
        col += vec3(.85,.96,1.)*specks(9., vec2(.004,-.014), .0026, .32, .02)*.40;
    } else if (id==6) {
        float haze = mist(vec2(uv.x*4.0-time*.03, uv.y*11.0+time*.005));
        col += vec3(.34,.24,.19)*box(uv.y,.56,.94,.12)*smoothstep(.45,.85,haze)*.30;
        float r = length((uv-vec2(.5,.198))*vec2(WIDE,1.0));
        col += vec3(1.,.88,.72)*exp(-r*22.)*(.10+.07*sin(time*.4));
    } else if (id==7) {
        col += col*vec3(1.0,1.15,1.1)*crest(at,.17)*wave*1.1*(1.0-.5*light);
    } else if (id==8) {
        col += vec3(1.,.80,.45)*exp(-2.6*length((uv-vec2(.02,.08))*vec2(1.4,1.)))*(.16+.05*sin(time*.3));
        col += vec3(1.,.86,.55)*(specks(6., vec2(.022,.010), .0050, .28, .04)*.5+specks(11., vec2(.014,.016), .0028, .35, .03))*.55;
    } else if (id==9) {
        float open = smoothstep(.045,.085,light)*(1.0-smoothstep(.60,.80,uv.y));
        float grain = fwidth(uv.y);
        for (int i=0; i<2; ++i) {
            float n = i==0 ? 95.0 : 34.0;
            vec2 q = vec2((uv.x-.5)*WIDE, uv.y)*n;
            vec2 cell = floor(q);
            float seed = hash(cell+float(i)*51.0), dust = smoothstep(.12,.30,light);
            if (seed > (i==0 ? .16+.30*dust : .10)) continue;
            float px = grain*n, far = length(fract(q)-.3-.4*vec2(hash(cell+3.),hash(cell+7.)));
            float size = max(px*.65, i==0 ? .055 : .030);
            float glint = exp(-far*far/(size*size))*(i==0 ? .25+.45*hash(cell+11.) : .75+.4*hash(cell+11.));
            glint *= .70+.30*sin(time*(1.0+2.4*hash(cell+5.))+seed*400.);
            col += glint*open*mix(vec3(.72,.84,1.), vec3(1.,.9,.78), hash(cell+2.));
        }
        float haze = mist(vec2(uv.x*4.0-time*.02, uv.y*14.0));
        col += vec3(.16,.21,.28)*box(uv.y,.86,.97,.05)*smoothstep(.40,.8,haze)*.35;
    } else if (id==10) {
        col += col*vec3(1.1,1.0,.98)*crest(at,.15)*wave*.6*(1.0-.5*light);
    } else if (id==11) {
        float haze = mist(vec2(uv.x*3.5-time*.04, uv.y*9.0+time*.008));
        col += vec3(.42,.46,.50)*box(uv.y,.48,.80,.10)*smoothstep(.42,.85,haze)*.24;
        col *= 1.0 - .20*(noise(vec2(uv.x*2.4-time*.05, uv.y*3.0))-.4)*(1.0-smoothstep(.45,.62,uv.y));
    }

    // white letters lie on top: the bright photos are turned down a little
    if (id==2) col = clamp((mix(vec3(light),col,1.35)-.62)*1.22+.62, 0., 1.);
    col *= id==2 ? .78 : id==4 ? .80 : id==10 ? .74 : id==8 ? .86 : id==5 ? .88 : 1.0;
    if (id==2) {
        float snow = specks(6., vec2(-.030,-.085), .0065, .34, .05)*.6 + specks(11., vec2(-.022,-.060), .0040, .38, .04)*.8 + specks(20., vec2(-.014,-.040), .0024, .40, .02);
        col = mix(col, vec3(1.), min(1., snow)*.75);
    } else if (id==4) {
        for (int i=0; i<3; ++i) {
            float n = i==0 ? 2.3 : i==1 ? 3.9 : 6.5;
            vec2 leaf = petal(n, vec2(-.045,-.075)*(i==0 ? 1.25 : i==1 ? 1. : .75), i==0 ? .016 : i==1 ? .0115 : .0075);
            col = mix(col, mix(vec3(.80,.52,.62), vec3(1.,.84,.89), leaf.y), leaf.x*(i==0 ? .75 : .88));
        }
    }
    col *= 1.0 - 0.30*smoothstep(.84, 1.0, uv.y);
    col *= 1.0 - 0.26*smoothstep(0.7, 2.2, length(screenPos));
    col += (hash(gl_FragCoord.xy) - 0.5)/170.0;
    fragColor = vec4(col, shown) * ColorModulator;
}
