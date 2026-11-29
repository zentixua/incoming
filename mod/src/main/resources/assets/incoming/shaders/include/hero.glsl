// Hero volumes of young blast clouds (client/fx/smoke/HeroShape, client/fx/layer/HeroVolumes): the cloud model's cap,
// stem and skirt as analytic density functions, marched in the pall ray (fx_pall) and lit by the same two streams as
// smoke (smokeStep). Data: mushroom table (Sampler7) row HERO_ROW, HERO_TEXELS texels per hero (layout in HeroShape),
// eye-relative positions. Included by fx_pall.glsl only in the general ray (PALL_HERO).

const int HERO_ROW = 6;
const int HERO_TEXELS = 16;
const int HERO_MAX = 16;
// march: at most this many samples per hero along a ray; base step = interval / HERO_SPAN
const int HERO_STEPS = 48;
const float HERO_SPAN = 24.0;
// HeroShape.RING, DOME_Y, DOME_R, DOME_H
const float HERO_RING = 0.5;
const float HERO_DOME_Y = 0.35;
const float HERO_DOME_R = 0.8;
const float HERO_DOME_H = 0.65;
// presentation: billow tile in cap radii (about eight billows across the cap at any charge, self-similar growth)
const float HERO_TILE = 1.0;
// presentation: billow amplitude in cap radii (the edge moves in and out by this much over the domes), young cap; it falls
// with the erosion share toward the handoff to puffs
const float HERO_LOBES = 0.32;


vec4 gH[12] = vec4[12](vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0),
        vec4(0.0), vec4(0.0), vec4(0.0));
vec4 gHeroLight[HERO_MAX] = vec4[HERO_MAX](vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0),
        vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0));
float gHeroIn[HERO_MAX] = float[HERO_MAX](1e9, 1e9, 1e9, 1e9, 1e9, 1e9, 1e9, 1e9, 1e9, 1e9, 1e9, 1e9, 1e9, 1e9, 1e9, 1e9);

void heroLoad(int k) {
    for (int i = 0; i < 12; i++) gH[i] = texelFetch(Sampler7, ivec2(k * HERO_TEXELS + i, HERO_ROW), 0);
}

float heroSmin(float a, float b, float k) {
    float h = max(k - abs(a - b), 0.0) / k;
    return min(a, b) - h * h * k * 0.25;
}

// HeroShape.capDistance
float heroCapD(float rho, float y, float torus) {
    float a = HERO_RING * torus, b = 1.0 - a;
    float ring = length(vec2(rho - a, y)) / b;
    float dome = length(vec2(rho / HERO_DOME_R, (y - HERO_DOME_Y * torus) / HERO_DOME_H));
    return heroSmin(ring, dome, 0.15 * torus + 1e-3);
}

// cap normalised coordinates of eye-relative p: sheared with the wind (top downwind by gH[2].xy)
vec3 heroCapU(vec3 p) {
    vec3 q = p - gH[0].xyz;
    float s = clamp(q.y / max(gH[1].x, 1e-3), -1.5, 1.5);
    q.xz -= gH[2].xy * s;
    return q / vec3(gH[0].w, gH[1].x, gH[0].w);
}

// stem: distance across its axis (in stem radii) and share along it (0 base, 1 top)
vec2 heroStemAt(vec3 p) {
    vec3 a = gH[3].xyz, ab = gH[4].xyz - a;
    float h = clamp(dot(p - a, ab) / max(dot(ab, ab), 1e-6), 0.0, 1.0);
    return vec2(length(p - a - ab * h) / max(gH[3].w, 1e-3), h);
}

float heroSkirtD(vec3 p) {
    vec3 q = p - gH[5].xyz;
    if (q.y < 0.0) return 1e3;
    vec2 r = vec2(length(q.xz) / max(gH[5].w, 1e-3), q.y / max(gH[6].x, 1e-3));
    r *= r;
    return sqrt(sqrt(dot(r, r)));
}

// noise-free extinction of the hero's three parts (cap, stem, skirt), 1/block
vec3 heroSmooth(vec3 p) {
    vec3 u = heroCapU(p);
    float d = heroCapD(length(u.xz), u.y, gH[1].y);
    vec3 s = vec3(gH[1].z * max(1.0 - d * d, 0.0), 0.0, 0.0);
    if (gH[4].w > 0.0) {
        vec2 st = heroStemAt(p);
        s.y = gH[4].w * max(1.0 - st.x * st.x, 0.0) * smoothstep(1.0, 0.85, st.y);
    }
    if (gH[6].y > 0.0) {
        float k = heroSkirtD(p);
        s.z = gH[6].y * max(1.0 - k * k, 0.0);
    }
    return s;
}

float heroSmoothSum(vec3 p) {
    vec3 s = heroSmooth(p);
    return s.x + s.y + s.z;
}

// distance to the nearest part's support (blocks), conservative (0.7 of the normalised distance by the smallest radius)
float heroGap(vec3 p) {
    vec3 u = heroCapU(p);
    float g = (heroCapD(length(u.xz), u.y, gH[1].y) - 1.0 - HERO_LOBES * gH[2].w / 0.55) * min(gH[0].w, gH[1].x) * 0.6;
    if (gH[4].w > 0.0) g = min(g, (heroStemAt(p).x - 1.0) * gH[3].w * 0.9);
    if (gH[6].y > 0.0) g = min(g, (heroSkirtD(p) - 1.0) * min(gH[5].w, gH[6].x) * 0.7);
    return g;
}

// billows: erosion of the profile base (0..1, 1 inside) by noise n (0..1) and erosion e (Schneider 2015 remap)
float heroErode(float base, float n, float e) {
    float cut = e * (1.0 - n);
    return clamp((base - cut) / max(1.0 - cut, 1e-3), 0.0, 1.0);
}

// cap billow coordinates: the section around the ring turns by the roll angle (up inside, outward over the top, down outside),
// near the axis the unturned pattern (the rotation has no centre there); the pattern rides with the cap (normalised frame)
vec3 heroCapNoiseAt(vec3 u) {
    float rho = length(u.xz), a = max(HERO_RING * gH[1].y, 0.35);
    vec2 ax = rho > 1e-4 ? u.xz / rho : vec2(1.0, 0.0);
    float c = cos(gH[2].z), s = sin(gH[2].z);
    vec2 sec = vec2(rho - a, u.y);
    sec = vec2(c * sec.x + s * sec.y, -s * sec.x + c * sec.y);
    vec3 turned = vec3(ax.x * (a + sec.x), sec.y, ax.y * (a + sec.x));
    return mix(u, turned, smoothstep(0.0, a, rho));
}


// cap extinction with billows at eye-relative p (1/block): the edge distance shifted by dome noise (mushDense's law for the
// nuclear cap: a shifted edge, not a thinned density), fine domes on it while the pixel resolves them
float heroCapAt(vec3 p, float cone) {
    if (gH[1].z <= 0.0) return 0.0;
    vec3 u = heroCapU(p);
    float dc = heroCapD(length(u.xz), u.y, gH[1].y);
    float amp = HERO_LOBES * gH[2].w / 0.55;
    if (dc > 1.0 + amp) return 0.0;
    float seed = gH[6].w * 17.0;
    vec3 c = heroCapNoiseAt(u) / HERO_TILE + vec3(seed, 0.37 * seed, 0.71 * seed);
    vec3 n = texture(PallNoise, c).rgb;
    float lobes = 0.7 * (n.b - 0.5) + 0.3 * (n.r - 0.5);
    float fine = 1.0 - smoothstep(0.5, 1.0, cone * 24.0 / max(gH[0].w, 1e-3));
    if (fine > 0.0) lobes += 0.35 * fine * (textureLod(PallNoise, c * 4.0 + vec3(0.53, 0.29, 0.17), 0.0).b - 0.5);
    float d = dc - 2.0 * amp * lobes;
    return gH[1].z * max(1.0 - d * d, 0.0);
}

// hero sample at eye-relative p: extinction with billows (w) and light per path unit (rgb), as smokeStep returns
vec4 heroStep(vec3 p, float cone) {
    float seed = gH[6].w * 17.0;
    vec3 sig = vec3(heroCapAt(p, cone), 0.0, 0.0);
    if (gH[4].w > 0.0) {
        vec2 st = heroStemAt(p);
        if (st.x < 1.0) {
            vec3 q = (p - gH[3].xyz) / gH[3].w;
            vec3 c = vec3(q.x, 0.5 * (q.y * gH[3].w - gH[8].w) / gH[3].w, q.z) * 0.5 + vec3(0.21, 0.63, 0.11) + seed;
            float n = texture(PallNoise, c).r;
            sig.y = gH[4].w * heroErode(1.0 - st.x * st.x, n, 0.5) * smoothstep(1.0, 0.85, st.y) / 0.75;
        }
    }
    if (gH[6].y > 0.0) {
        float k = heroSkirtD(p);
        if (k < 1.0) {
            vec3 c = (p - gH[5].xyz) / max(2.0 * gH[6].x, 1.0) * 0.5 + vec3(0.77, 0.19, 0.43) + seed;
            float n = texture(PallNoise, c).b;
            sig.z = gH[6].y * heroErode(1.0 - k * k, n, 0.5) / 0.75;
        }
    }
    float st = sig.x + sig.y + sig.z;
    if (st <= 1e-7) return vec4(0.0);
    // material: cap soot (share gH[1].w of its extinction) and dust ω' by part
    float soot = sig.x * gH[1].w;
    vec3 w = (soot * vec3(SMOKE_SOOT_W) + (sig.x - soot) * gH[7].rgb + sig.y * gH[8].rgb + sig.z * gH[9].rgb) / st;
    float g = (soot * SMOKE_SOOT_G + (st - soot) * SMOKE_DUST_G) / st;
    // depths toward lights: own billow at the point (self-shadow over a tenth of the cap) and the noise-free envelope beyond
    // own billows toward the light: two cap samples with their domes (a sunlit dome top is lit, the fold behind it is not);
    // the envelope beyond them without noise
    float R = max(gH[0].w, 1.0), h1 = 0.04 * R, h2 = 0.12 * R;
    float own = (sig.y + sig.z) * h1;
    float up = own + heroCapAt(p + vec3(0.0, h1, 0.0), cone) * h1 + heroCapAt(p + vec3(0.0, h2, 0.0), cone) * (h2 - h1)
            + heroSmoothSum(p + vec3(0.0, 0.4 * R, 0.0)) * 0.5 * R + heroSmoothSum(p + vec3(0.0, 1.2 * R, 0.0)) * R;
    float down = own + st * h1 + heroSmoothSum(p - vec3(0.0, 0.4 * R, 0.0)) * 0.6 * R + heroSmoothSum(p - vec3(0.0, 1.2 * R, 0.0)) * R;
    vec3 light = vec3(0.0);
    if (PallSun.w > 0.0) {
        float toSun = own + heroCapAt(p + gSun * h1, cone) * h1 + heroCapAt(p + gSun * h2, cone) * (h2 - h1)
                + heroSmoothSum(p + gSun * (0.3 * R)) * (0.3 * R) + heroSmoothSum(p + gSun * (0.7 * R)) * (0.5 * R)
                + heroSmoothSum(p + gSun * (1.4 * R)) * (0.9 * R);
        float away = st * h1 + heroSmoothSum(p - gSun * (0.5 * R)) * R;
        float cs = g * dot(-gDir, gSun);
        light += vec3(pallDiffuse(w.r, g, toSun, toSun + away, 0.0, 1.0, PallSunLight.r, 1.0, 0.0, 0.0, 0.0, cs),
                pallDiffuse(w.g, g, toSun, toSun + away, 0.0, 1.0, PallSunLight.g, 1.0, 0.0, 0.0, 0.0, cs),
                pallDiffuse(w.b, g, toSun, toSun + away, 0.0, 1.0, PallSunLight.b, 1.0, 0.0, 0.0, 0.0, cs));
        light += PallSunLight * (0.25 * hg(g, gC) * exp(-min(toSun, 30.0)));
    }
    vec3 land = PallSunLight * (PALL_LAND * max(PallSun.y, 0.0));
    float cv = g * gMv;
    vec3 sky = PallSkyLight, bottom = land * exp(-min((up + down) / gMuS, 30.0));
    vec3 vertical = vec3(pallDiffuse(w.r, g, up, up + down, PALL_LAND, 1.0, 0.0, 1.0, 0.0, sky.r, bottom.r, cv),
            pallDiffuse(w.g, g, up, up + down, PALL_LAND, 1.0, 0.0, 1.0, 0.0, sky.g, bottom.g, cv),
            pallDiffuse(w.b, g, up, up + down, PALL_LAND, 1.0, 0.0, 1.0, 0.0, sky.b, bottom.b, cv));
    light += max(vertical, vec3(0.0));
    // frame fireballs (SmokeBalls): illuminance L·R²/d² through the hero's envelope between ball and point (two samples),
    // single scattering with the phase, as in smokeStep
    for (int i = 0; i < 4; i++) {
        float r = SmokeBalls[i].w;
        if (r <= 0.0) continue;
        vec3 c = SmokeBalls[i].xyz - p;
        float d2 = max(dot(c, c), r * r), d = sqrt(d2);
        vec3 l = SmokeBallLight[i].rgb * (r * r / d2);
        float gapLen = max(d - r, 0.0);
        float through = (heroSmoothSum(p + 0.25 * c) + heroSmoothSum(p + 0.65 * c)) * 0.5 * gapLen;
        light += l * (0.25 * hg(g, dot(gDir, c / max(d, 1e-3))) * exp(-min(through, 30.0)));
    }
    return vec4(st * w * light, st);
}

// one hero along the eye ray dir from ta to tb: light (already × opacity) and transmittance, weighted by its slot share
vec4 heroMarch(int k, vec3 dir, float ta, float tb, float jitter) {
    vec3 light = vec3(0.0);
    float tr = 1.0, span = tb - ta, base = span / HERO_SPAN;
    float t = ta + jitter * base;
    for (int i = 0; i < HERO_STEPS; i++) {
        if (t >= tb || tr < 0.01) break;
        vec3 p = dir * t;
        float cone = t * gPixel;
        float gap = heroGap(p);
        if (gap > 0.0) {
            t += max(gap, 0.25 * base) + jitter * 0.1 * base;
            continue;
        }
        vec4 r = heroStep(p, cone);
        float ds = r.w > 1e-6 ? clamp(0.5 / r.w, 0.2 * base, base) : 0.5 * base;
        ds = max(ds, 0.35 * cone);
        ds = min(ds, tb - t);
        if (r.w > 1e-7) {
            float a = exp(-r.w * ds);
            light += tr * r.rgb * (1.0 - a) / r.w;
            tr *= a;
        }
        t += ds;
    }
    float wgt = gH[7].w;
    return vec4(light * wgt, 1.0 - wgt * (1.0 - tr));
}

// every hero's ray interval and light, merged into the ray when its step reaches the entry (passesBefore)
void heroSetup(vec3 dir, float scene, float jitter) {
    int n = int(PallHeroes + 0.5);
    for (int k = 0; k < HERO_MAX; k++) {
        gHeroIn[k] = 1e9;
        if (k >= n) continue;
        heroLoad(k);
        if (gH[7].w <= 0.0) continue;
        vec2 sp = pallBox(dir, gH[10].xyz, gH[11].xyz);
        sp.x = max(sp.x, 0.0);
        sp.y = min(sp.y, scene);
        if (sp.y <= sp.x) continue;
        gHeroLight[k] = heroMarch(k, dir, sp.x, sp.y, jitter);
        if (gHeroLight[k].a < 0.9999) gHeroIn[k] = sp.x;
    }
}
