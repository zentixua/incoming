// Hero volumes of young blast clouds (client/fx/smoke/HeroShape, client/fx/layer/HeroVolumes): the cloud model's cap,
// stem and skirt as analytic density functions, marched in the pall ray (fx_pall) and lit by the same two streams as
// smoke (smokeStep). Data: mushroom table (Sampler7) row HERO_ROW, HERO_TEXELS texels per hero (layout in HeroShape),
// eye-relative positions. Included by fx_pall.glsl only in the general ray (PALL_HERO).

#moj_import <incoming:hero_list.glsl>

// soot and dust after delta-Eddington (SmokeGrid.SOOT_W, SOOT_G, DUST_G: HeroShapeTest checks them)
const float SMOKE_SOOT_W = 0.31034483;
const float SMOKE_SOOT_G = 0.33333334;
const float SMOKE_DUST_G = 0.375;

// list entries whose boxes the step share counts (the share is at its floor long before: budget / 3 crossings)
const int HERO_SHARE_SCAN = 64;
// march: at most this many samples per hero along a ray; base step = interval / HERO_SPAN
const int HERO_STEPS = 64;
const float HERO_SPAN = 40.0;
// all clouds of a pixel share HERO_BUDGET_PER × the detail rung's ray steps (PallFrame.y: HIGH 48 → 192, MEDIUM 28 → 112, LOW 22
// → 88; the pall's GPU budget ladder lowers them before it interleaves rays): each cloud takes what is left over the clouds
// still to come, between HERO_STEPS_MIN and the rung's share of HERO_STEPS
const int HERO_BUDGET_PER = 4;
const int HERO_STEPS_MIN = 8;
// a cloud whose cap spans fewer pixels than this lights its matter from its smooth envelope only (no billow self-shadow:
// a billow there is under a pixel or two)
const float HERO_FINE_PX = 40.0;
// HeroShape.RING, DOME_Y, DOME_R, DOME_H
const float HERO_RING = 0.5;
const float HERO_DOME_Y = 0.35;
const float HERO_DOME_R = 0.8;
const float HERO_DOME_H = 0.65;
// presentation: billow tile in cap radii (about eight billows across the cap at any charge, self-similar growth)
const float HERO_TILE = 1.0;
// presentation: the cap's edge band in cap radii (HeroShape.EDGE). The model's Gaussian is the ensemble mean of a thermal;
// one thermal at one instant has a sharp turbulent/non-turbulent interface (Westerweel et al. 2005) with nearly even
// matter inside, so the cap is a plateau with a smooth step at its edge, the same matter
const float HERO_EDGE = 0.05;

// cap profile at normalised distance d (HeroShape.capProfile)
float heroCapProfile(float d) {
    return 1.0 - smoothstep(1.0 - HERO_EDGE, 1.0, d);
}
// fx_balls.glsl BALL_REACH; FireSmoke.FLAME_ON_SCREEN 0.8 as linear light (0.8^2.2): the puffs' fire-light law
const float HERO_BALL_REACH = 16.0;
const float HERO_FIRE_CAP = 0.612;
// presentation: billow amplitude in cap radii (the edge moves in and out by this much over the domes), young cap; it falls
// with the erosion share toward the handoff to puffs
const float HERO_LOBES = 0.32;


// the loaded cloud's texel row (heroLoad): its 15 texels are read where used, never held in an array (60 values held through
// the march, with the capsule tables below, spilled 316 dwords per lane to scratch on AMD's compiler against the pall ray's 212
// budget: the driver-crash class; read where used and the tables as code, 208)
ivec2 gHAt = ivec2(0);
vec4 heroT(int i) {
    return texelFetch(Sampler7, gHAt + ivec2(i, 0), 0);
}
// every hero of the pixel's tile, composited front to back in list order (nearest box first) with the air between each and the
// eye (as passMatter): light (already × opacity and air), transmittance, haze share; entered with the nearest (gHeroIn)
vec3 gHeroLight = vec3(0.0);
float gHeroTr = 1.0, gHeroHaze = 0.0, gHeroIn = 1e9;
// this cloud lights its billows (HERO_FINE_PX)
bool gHeroFine = true;

// a matter row (FarBlasts MatterRows, kind 1 in texel 10.w): up to five capsules, a Gaussian of σ around a segment, moment-
// matched to a source's own clumps (fire-smoke plume, ejecta curtain, condensation, spray, launch cloud, debris smoke, clouds
// past the volume cap). Capsule j: centre and σ in texel matterA(j), half-axis and peak extinction in matterB(j); 7 the
// non-soot matter's albedo ω' and the row's weight, 9.x the soot share, 9.y the size (light sample spacing). Texels as code,
// not constant arrays: an array indexed in a loop went to AMD scratch memory
int matterA(int j) {
    int a = 2 * j;
    if (j == 4) a = 12;
    return a;
}
int matterB(int j) {
    int b = 2 * j + 1;
    if (j == 3) b = 8;
    if (j == 4) b = 13;
    return b;
}
bool gMatter = false;
// a fire plume (FireSmoke, PlumeShape, kind 2 in texel 10.w): a matter row whose matter is the Gaussian plume law itself
bool gPlume = false;
// the raid's haze (HazeField, kind 3): the cloud matter no slot draws, on one grid; the material of its last sample (matterAt)
bool gHaze = false;
float gHazeSoot = 0.0;
vec3 gHazeW = vec3(0.5);

void heroLoad(int k) {
    gHAt = ivec2((k % HERO_PER_ROW) * HERO_TEXELS, HERO_ROW + k / HERO_PER_ROW);
    float kind = heroT(10).w;
    gMatter = kind > 0.5;
    gPlume = kind > 1.5 && kind < 2.5;
    gHaze = kind > 2.5;
}

// texel l of haze cell (i, j): layers 0–2 (column extinction per m², mean height, σv, soot share), 3 the albedo, 4 the layers combined
vec4 hazeCell(int i, int j, int l) {
    int idx = (j * HAZE_N + i) * 5 + l;
    return texelFetch(Sampler7, ivec2(idx % 256, HAZE_ROW + idx / 256), 0);
}

// the haze's extinction at p from its nearest cell's combined layers (the light's samples: a bilinear read in every one of them
// took the volume program toward its AMD compiler budget; light varies slowly across a 16 m cell)
float hazeNear(vec3 p) {
    vec4 o = heroT(0);
    int n = int(o.w + 0.5);
    int i = int(floor((p.x - o.x) / o.z)), j = int(floor((p.z - o.y) / o.z));
    if (i < 0 || j < 0 || i >= n || j >= n) return 0.0;
    vec4 c = hazeCell(i, j, 4);
    float sd = max(c.z, 0.5);
    return c.x / (2.5066283 * sd) * exp(-min((p.y - c.y) * (p.y - c.y) / (2.0 * sd * sd), 30.0));
}

// distance to the haze's matter, conservative: above or below its cell's combined layer by more than three σ (a ray moves at
// least as far as it climbs), a quarter cell where the cell and its row's neighbour hold none (the march skipped nothing in a
// box kilometres long: two stratified samples a crossing gave speckle)
float hazeGap(vec3 p) {
    vec4 o = heroT(0);
    int n = int(o.w + 0.5);
    int i = int(floor((p.x - o.x) / o.z)), j = int(floor((p.z - o.y) / o.z));
    if (i < 0 || j < 0 || i >= n || j >= n) return 0.0;
    vec4 c = hazeCell(i, j, 4);
    if (c.x <= 0.0) return 0.0;
    return 0.7 * max(abs(p.y - c.y) - 3.0 * max(c.z, 0.5) - o.z, 0.0);
}

// noise-free haze extinction at eye-relative p (HazeField.extinction, its Java twin): each layer's column, mean height and σv
// bilinear between the four nearest cell centres, weighted by their columns; with material, the soot share and the nearest
// cell's albedo into gHazeSoot, gHazeW
float hazeSmooth(vec3 p, bool material) {
    vec4 o = heroT(0);
    float u = (p.x - o.x) / o.z - 0.5, v = (p.z - o.y) / o.z - 0.5;
    int i0 = int(floor(u)), j0 = int(floor(v)), n = int(o.w + 0.5);
    float fu = u - float(i0), fv = v - float(j0);
    float sum = 0.0, soot = 0.0;
    for (int l = 0; l < 3; l++) {
        float e = 0.0, m = 0.0, m2 = 0.0, s = 0.0;
        for (int k = 0; k < 4; k++) {
            int i = i0 + k % 2, j = j0 + k / 2;
            if (i < 0 || j < 0 || i >= n || j >= n) continue;
            float wu = 1.0 - fu, wv = 1.0 - fv;
            if (k % 2 == 1) wu = fu;
            if (k / 2 == 1) wv = fv;
            vec4 c = hazeCell(i, j, l);
            float ce = c.x * wu * wv;
            e += ce;
            m += ce * c.y;
            m2 += ce * (c.y * c.y + c.z * c.z);
            s += ce * c.w;
        }
        if (e <= 0.0) continue;
        float mean = m / e, sd = sqrt(max(m2 / e - mean * mean, 0.25));
        float d = e / (2.5066283 * sd) * exp(-min((p.y - mean) * (p.y - mean) / (2.0 * sd * sd), 30.0));
        sum += d;
        soot += d * s / e;
    }
    if (material && sum > 0.0) {
        gHazeSoot = soot / sum;
        // the albedo bilinear between the four nearest cells (the nearest alone stepped the colour on the grid)
        vec3 w = vec3(0.0);
        float ws = 0.0;
        for (int k = 0; k < 4; k++) {
            int i = clamp(i0 + k % 2, 0, n - 1), j = clamp(j0 + k / 2, 0, n - 1);
            float wu = 1.0 - fu, wv = 1.0 - fv;
            if (k % 2 == 1) wu = fu;
            if (k / 2 == 1) wv = fv;
            w += wu * wv * hazeCell(i, j, 3).rgb;
            ws += wu * wv;
        }
        gHazeW = w / max(ws, 1e-4);
    }
    return sum;
}

// plume knots (PlumeShape.KNOT_TEXELS): rise above the source, σy, σz, extinction per metre of path; knot k at path far·(k/8)²
int plumeKnot(int k) {
    int t = k;
    if (k == 7) t = 8;
    if (k == 8) t = 12;
    return t;
}

float plumeKnotX(int k, float far) {
    float f = float(k) / 8.0;
    return far * f * f;
}

// the plume's frame at eye-relative p (PlumeShape.extinction, its Java twin): out x downwind, crosswind c, n across the axis in
// the vertical plane ((y − h)·cos θ, θ the axis slope); returns σy, σz, λ·cos θ·window (the smoke's extent along the path)
vec3 plumeFrame(vec3 p, out vec3 xcn) {
    vec4 o = heroT(13);
    vec2 w = heroT(14).xy;
    vec3 q = p - o.xyz;
    float x = dot(q.xz, w), c = q.z * w.x - q.x * w.y;
    float far = max(o.w, 1e-3);
    float u = sqrt(clamp(x, 0.0, far) / far) * 8.0;
    int i = min(int(u), 7);
    float f = u - float(i);
    vec4 a = heroT(plumeKnot(i)), b = heroT(plumeKnot(i + 1));
    vec4 k = mix(a, b, f);
    // the axis slope: the knots' central slopes, interpolated (continuous across knots)
    float x0 = plumeKnotX(i, far), x1 = plumeKnotX(i + 1, far);
    float s = (b.x - a.x) / max(x1 - x0, 1e-3), s0 = s, s1 = s;
    if (i > 0) s0 = 0.5 * (s + (a.x - heroT(plumeKnot(i - 1)).x) / max(x0 - plumeKnotX(i - 1, far), 1e-3));
    if (i < 7) s1 = 0.5 * (s + (heroT(plumeKnot(i + 2)).x - b.x) / max(plumeKnotX(i + 2, far) - x1, 1e-3));
    float slope = mix(s0, s1, f);
    float cosA = inversesqrt(1.0 + slope * slope);
    // the smoke's extent: behind the source its own width; a put-out source's near edge and the front soft over σy
    vec4 m = heroT(9);
    float e = max(k.y, 1.0);
    float nearW = 1.0;
    if (m.z > 0.0) nearW = smoothstep(m.z - e, m.z + e, x);
    else if (x < 0.0) nearW = exp(-min(x * x / (2.0 * k.y * k.y), 30.0));
    float win = nearW * (1.0 - smoothstep(m.w - e, m.w + e, x));
    xcn = vec3(x, c, (q.y - k.x) * cosA);
    return vec3(k.y, k.z, k.w * cosA * win);
}

// noise-free plume extinction at p (1/block) and its peak on the axis there
float plumeSmooth(vec3 p, out float peak) {
    vec3 xcn;
    vec3 k = plumeFrame(p, xcn);
    peak = k.z / (6.2831853 * k.x * k.y);
    return peak * exp(-min(0.5 * (xcn.y * xcn.y / (k.x * k.x) + xcn.z * xcn.z / (k.y * k.y)), 30.0));
}

// distance to the plume's support (three σ around the axis, the window's ends), conservative
float plumeGap(vec3 p) {
    vec3 xcn;
    vec3 k = plumeFrame(p, xcn);
    vec4 m = heroT(9);
    float s = max(k.x, k.y);
    float across = length(xcn.yz) - 3.0 * s;
    float along = max(max(m.z - 3.0 * s - xcn.x, xcn.x - m.w - 3.0 * s), -3.0 * s - xcn.x);
    return 0.7 * max(across, along);
}


// noise-free extinction of a matter row at p, and the largest capsule peak there (for the billows' profile)
float matterSmooth(vec3 p, out float peak) {
    if (gPlume) return plumeSmooth(p, peak);
    if (gHaze) {
        float h = hazeNear(p);
        peak = h;
        return h;
    }
    float sum = 0.0;
    peak = 0.0;
    for (int j = 0; j < 5; j++) {
        vec4 a = heroT(matterA(j)), b = heroT(matterB(j));
        if (b.w <= 0.0) continue;
        vec3 q = p - a.xyz;
        float l2 = dot(b.xyz, b.xyz), t = l2 > 1e-6 ? clamp(dot(q, b.xyz) / l2, -1.0, 1.0) : 0.0;
        vec3 d = q - b.xyz * t;
        float g = exp(-min(dot(d, d) / (2.0 * a.w * a.w), 30.0));
        sum += b.w * g;
        peak = max(peak, b.w);
    }
    return sum;
}

// distance to a matter row's support (three σ around each capsule's segment), conservative
float matterGap(vec3 p) {
    if (gPlume) return plumeGap(p);
    if (gHaze) return hazeGap(p);
    float g = 1e9;
    for (int j = 0; j < 5; j++) {
        vec4 a = heroT(matterA(j)), b = heroT(matterB(j));
        if (b.w <= 0.0) continue;
        vec3 q = p - a.xyz;
        float l2 = dot(b.xyz, b.xyz), t = l2 > 1e-6 ? clamp(dot(q, b.xyz) / l2, -1.0, 1.0) : 0.0;
        g = min(g, length(q - b.xyz * t) - 3.0 * a.w);
    }
    return 0.9 * g;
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

// cap normalised coordinates of eye-relative p: sheared with the wind (top downwind by heroT(2).xy)
vec3 heroCapU(vec3 p) {
    vec3 q = p - heroT(0).xyz;
    float s = clamp(q.y / max(heroT(1).x, 1e-3), -1.5, 1.5);
    q.xz -= heroT(2).xy * s;
    return q / vec3(heroT(0).w, heroT(1).x, heroT(0).w);
}

// stem radius at share h along its axis: the model's taper, foot radius heroT(3).w to top radius heroT(12).x (HeroShape)
float heroStemR(float h) {
    return max(mix(heroT(3).w, heroT(12).x, h), 1e-3);
}

// stem: distance across its axis (in the local stem radius) and share along it (0 base, 1 top)
vec2 heroStemAt(vec3 p) {
    vec3 a = heroT(3).xyz, ab = heroT(4).xyz - a;
    float h = clamp(dot(p - a, ab) / max(dot(ab, ab), 1e-6), 0.0, 1.0);
    return vec2(length(p - a - ab * h) / heroStemR(h), h);
}

// stem peak extinction at share h: the axis' extinction per metre heroT(4).w over the profile's area π·r²/2
float heroStemPeak(float h) {
    float r = heroStemR(h);
    return 2.0 * heroT(4).w / (3.14159265 * r * r);
}

float heroFlatD(vec3 p, vec4 c, float h) {
    vec3 q = p - c.xyz;
    if (q.y < 0.0) return 1e3;
    vec2 r = vec2(length(q.xz) / max(c.w, 1e-3), q.y / max(h, 1e-3));
    r *= r;
    return sqrt(sqrt(dot(r, r)));
}

float heroSkirtD(vec3 p) {
    return heroFlatD(p, heroT(5), heroT(6).x);
}

// wave-lifted ground dust: the skirt's shape with its own moments (texels 13, 14)
float heroGroundD(vec3 p) {
    return heroFlatD(p, heroT(13), heroT(14).x);
}

// noise-free extinction of the hero's three parts (cap, stem, skirt), 1/block
vec3 heroSmooth(vec3 p) {
    if (gMatter) {
        float pk;
        return vec3(matterSmooth(p, pk), 0.0, 0.0);
    }
    vec3 u = heroCapU(p);
    float d = heroCapD(length(u.xz), u.y, heroT(1).y);
    vec3 s = vec3(heroT(1).z * heroT(14).z * heroCapProfile(d), 0.0, 0.0);
    if (heroT(4).w > 0.0) {
        vec2 st = heroStemAt(p);
        s.y = heroStemPeak(st.y) * max(1.0 - st.x * st.x, 0.0) * (1.0 - smoothstep(0.85, 1.0, st.y));
    }
    if (heroT(6).y > 0.0) {
        float k = heroSkirtD(p);
        s.z = heroT(6).y * max(1.0 - k * k, 0.0);
    }
    if (heroT(14).y > 0.0) {
        float k = heroGroundD(p);
        s.z += heroT(14).y * max(1.0 - k * k, 0.0);
    }
    return s;
}

float heroSmoothSum(vec3 p) {
    vec3 s = heroSmooth(p);
    return s.x + s.y + s.z;
}

// distance to the nearest part's support (blocks), conservative (0.7 of the normalised distance by the smallest radius)
float heroGap(vec3 p) {
    if (gMatter) return matterGap(p);
    vec3 u = heroCapU(p);
    float g = (heroCapD(length(u.xz), u.y, heroT(1).y) - 1.0 - HERO_LOBES * heroT(2).w / 0.55) * min(heroT(0).w, heroT(1).x) * 0.6;
    if (heroT(4).w > 0.0) g = min(g, (heroStemAt(p).x - 1.0) * min(heroT(3).w, heroT(12).x) * 0.9);
    if (heroT(6).y > 0.0) g = min(g, (heroSkirtD(p) - 1.0) * min(heroT(5).w, heroT(6).x) * 0.7);
    if (heroT(14).y > 0.0) g = min(g, (heroGroundD(p) - 1.0) * min(heroT(13).w, heroT(14).x) * 0.7);
    return g;
}

// billows: erosion of the profile base (0..1, 1 inside) by noise n (0..1) and erosion e (Schneider 2015 remap)
float heroErode(float base, float n, float e) {
    float cut = e * (1.0 - n);
    return clamp((base - cut) / max(1.0 - cut, 1e-3), 0.0, 1.0);
}

// cap billow coordinates turned by angle a around the ring core (up inside, outward over the top, down outside); near the
// axis the unturned pattern (the rotation has no centre there)
vec3 heroCapTurn(vec3 u, float angle) {
    float rho = length(u.xz), a = max(HERO_RING * heroT(1).y, 0.35);
    vec2 ax = rho > 1e-4 ? u.xz / rho : vec2(1.0, 0.0);
    float c = cos(angle), s = sin(angle);
    vec2 sec = vec2(rho - a, u.y);
    sec = vec2(c * sec.x + s * sec.y, -s * sec.x + c * sec.y);
    vec3 turned = vec3(ax.x * (a + sec.x), sec.y, ax.y * (a + sec.x));
    return mix(u, turned, smoothstep(0.0, a, rho));
}

// cap billow pattern riding the roll: a rigid turn of the whole section by the accumulated roll stretched the pattern into
// streaks and drips (probe: roll off removed them), as differential circulation stretches real eddies while turbulence
// renews them. Two patterns half a roll period apart each turn at most ±HERO_ROLL_SPAN/2 from their birth and crossfade
// (Neyret 2003, as smokeClumps): the billows overturn without accumulating stretch
const float HERO_ROLL_SPAN = 0.8;

float heroDomes(vec3 c) {
    float lobes = texture(PallNoise, c).b - 0.5;
    return lobes + 0.5 * (texture(PallNoise, c * 2.0 + vec3(0.41, 0.17, 0.83)).b - 0.5);
}

float heroCapLobes(vec3 u, vec3 seed, out vec3 c0) {
    float phase = heroT(2).z / HERO_ROLL_SPAN, sum = 0.0;
    c0 = u * (0.5 / HERO_TILE) + seed;
    for (int k = 0; k < 2; k++) {
        float f = fract(phase + 0.5 * float(k)), weight = 1.0 - abs(2.0 * f - 1.0);
        // each pattern is born unturned at its own place in the tile (floor of its cycle)
        float cycle = floor(phase + 0.5 * float(k));
        vec3 c = heroCapTurn(u, (f - 0.5) * HERO_ROLL_SPAN) * (0.5 / HERO_TILE) + seed + vec3(0.37, 0.61, 0.19) * cycle;
        sum += weight * heroDomes(c);
        if (k == 0) c0 = c;
    }
    return sum;
}

// cap extinction with billows at eye-relative p (1/block): the edge distance shifted by dome noise (mushDense's law for the
// nuclear cap: a shifted edge, not a thinned density), fine domes on it while the pixel resolves them
// matter row with billows: each capsule's profile eroded by noise riding with the row's first capsule, at the row's size
// (presentation: billows, as the stem's; the matter and where it is are the source's). Each capsule against its own peak:
// against the row's largest, a bent plume's downwind capsules (peaks 1/5-1/20 of the first) sat in the erosion's tail, where
// it keeps b²: 27 % and 6 % of the law's optical depth 60 and 120 m downwind of a crater fire (FirePlumeMatterTest). The
// erosion keeps, on average over the noise, HERO_KEEP_SECTION of a Gaussian cross-section's matter (the capsule's body along
// its segment) and HERO_KEEP_BALL of a Gaussian ball's (its two ends); each capsule is divided by its own mix, so the eroded
// capsule carries the source's matter: denser at the core, carved at the edge
const float HERO_KEEP_SECTION = 0.5678;
const float HERO_KEEP_BALL = 0.4069;
// plume extinction with billows: the cross-section's profile eroded by noise drifting with the wind (texel 14.w the phase in
// cycles of four noise sizes, 9.y the size), divided by the erosion's mean keep over a Gaussian cross-section, so each metre of
// path carries the law's matter (presentation: billows; the matter and where it is are the law's)
float plumeAt(vec3 p) {
    vec3 xcn;
    vec3 k = plumeFrame(p, xcn);
    float peak = k.z / (6.2831853 * k.x * k.y);
    float g = exp(-min(0.5 * (xcn.y * xcn.y / (k.x * k.x) + xcn.z * xcn.z / (k.y * k.y)), 30.0));
    float size = max(heroT(9).y, 1.0);
    vec3 c = vec3(xcn.x / (4.0 * size) - heroT(14).w, xcn.y / (4.0 * size), (p.y - heroT(13).y) / (4.0 * size)) + vec3(0.41, 0.13, 0.67);
    float n = texture(PallNoise, c).r;
    return peak * heroErode(g, n, 0.5) / HERO_KEEP_SECTION;
}

float matterAt(vec3 p) {
    if (gPlume) return plumeAt(p);
    if (gHaze) return hazeSmooth(p, true);
    float size = max(heroT(9).y, 1.0);
    vec3 c = (p - heroT(0).xyz) / (2.0 * size) * 0.5 + vec3(0.41, 0.13, 0.67);
    float n = texture(PallNoise, c).r;
    float sum = 0.0;
    for (int j = 0; j < 5; j++) {
        vec4 a = heroT(matterA(j)), b = heroT(matterB(j));
        if (b.w <= 0.0) continue;
        vec3 q = p - a.xyz;
        float l2 = dot(b.xyz, b.xyz), t = l2 > 1e-6 ? clamp(dot(q, b.xyz) / l2, -1.0, 1.0) : 0.0;
        vec3 d = q - b.xyz * t;
        float g = exp(-min(dot(d, d) / (2.0 * a.w * a.w), 30.0));
        // body 2a·2πσ², ends (2π)^{3/2}σ³ (MatterRows.writeRow)
        float body = 2.0 * sqrt(l2), ends = 2.5066283 * a.w;
        float keep = (body * HERO_KEEP_SECTION + ends * HERO_KEEP_BALL) / (body + ends);
        sum += b.w * heroErode(g, n, 0.5) / keep;
    }
    return sum;
}

float heroCapAt(vec3 p, float cone) {
    // a matter row's billows are matterAt's, read once a sample (heroStep): its light comes from the smooth envelope
    if (gMatter) return 0.0;
    if (heroT(1).z <= 0.0) return 0.0;
    vec3 u = heroCapU(p);
    float dc = heroCapD(length(u.xz), u.y, heroT(1).y);
    float amp = HERO_LOBES * heroT(2).w / 0.55;
    if (dc > 1.0 + amp) return 0.0;
    float seed = heroT(6).w * 17.0;
    // domes: four across the cap's diameter (half a tile per cap radius), a second octave of eight on them; fine edges
    // only while the pixel resolves a 32nd of the cap
    vec3 c;
    float lobes = heroCapLobes(u, vec3(seed, 0.37 * seed, 0.71 * seed), c);
    float fine = 1.0 - smoothstep(0.5, 1.0, cone * 32.0 / max(heroT(0).w, 1e-3));
    if (fine > 0.0) lobes += 0.2 * fine * (textureLod(PallNoise, c * 4.0 + vec3(0.53, 0.29, 0.17), 0.0).g - 0.5);
    float d = dc - 2.0 * amp * lobes;
    return heroT(1).z * heroT(14).z * heroCapProfile(d);
}

// the cap's depth on a light path from p along d (d.y > 0) beyond reach blocks: one sample where the path crosses the cap's
// centre height, over the chord the cap's thickness and width allow. A point under a high cap (a 60-80 s cloud stands
// 150-300 m up, the light samples reach 1.2-1.4 cap radii) took full sun and sky in its shadow: the ground dust under a
// black cloud glowed white, brighter than the sunlit sand beside it
float heroCapAbove(vec3 p, vec3 d, float reach) {
    if (gMatter || d.y <= 0.02 || heroT(1).z <= 0.0) return 0.0;
    float s = (heroT(0).y - p.y) / d.y;
    if (s <= reach) return 0.0;
    float chord = min(2.0 * heroT(1).x / d.y, 2.0 * heroT(0).w / max(sqrt(1.0 - d.y * d.y), 0.05));
    return heroSmoothSum(p + d * s) * chord;
}

// hero sample at eye-relative p: extinction with billows (w) and light per path unit (rgb), as smokeStep returns
vec4 heroStep(vec3 p, float cone) {
    float seed = heroT(6).w * 17.0;
    vec3 sig = vec3(0.0);
    if (gMatter) sig.x = matterAt(p);
    else sig.x = heroCapAt(p, cone);
    if (!gMatter && heroT(4).w > 0.0) {
        vec2 st = heroStemAt(p);
        if (st.x < 1.0) {
            float rr = heroStemR(st.y);
            vec3 q = (p - heroT(3).xyz) / rr;
            vec3 c = vec3(q.x, 0.5 * (q.y * rr - heroT(8).w) / rr, q.z) * 0.5 + vec3(0.21, 0.63, 0.11) + seed;
            float n = texture(PallNoise, c).r;
            sig.y = heroStemPeak(st.y) * heroErode(1.0 - st.x * st.x, n, 0.5) * (1.0 - smoothstep(0.85, 1.0, st.y)) / 0.75;
        }
    }
    if (!gMatter && heroT(6).y > 0.0) {
        float k = heroSkirtD(p);
        if (k < 1.0) {
            vec3 c = (p - heroT(5).xyz) / max(2.0 * heroT(6).x, 1.0) * 0.5 + vec3(0.77, 0.19, 0.43) + seed;
            float n = texture(PallNoise, c).b;
            sig.z = heroT(6).y * heroErode(1.0 - k * k, n, 0.5) / 0.75;
        }
    }
    // wave-lifted ground dust: thin, eroded by its own noise riding with it, surface dust albedo (the stem's)
    float sg = 0.0;
    if (!gMatter && heroT(14).y > 0.0) {
        float k = heroGroundD(p);
        if (k < 1.0) {
            vec3 c = (p - heroT(13).xyz) / max(2.0 * heroT(14).x, 1.0) * 0.5 + vec3(0.29, 0.83, 0.57) + seed;
            float n = texture(PallNoise, c).g;
            sg = heroT(14).y * heroErode(1.0 - k * k, n, 0.5) / 0.75;
        }
    }
    float st = sig.x + sig.y + sig.z + sg;
    if (st <= 1e-7) return vec4(0.0);
    // material: cap and stem soot (shares heroT(1).w, heroT(12).y of their extinction) and dust ω' by part
    float sootShare = heroT(1).w;
    if (gMatter) sootShare = heroT(9).x;
    vec3 dustW = heroT(7).rgb;
    if (gHaze) {
        sootShare = gHazeSoot;
        dustW = gHazeW;
    }
    float capSoot = sig.x * sootShare, stemSoot = sig.y * heroT(12).y, soot = capSoot + stemSoot;
    vec3 w = (soot * vec3(SMOKE_SOOT_W) + (sig.x - capSoot) * dustW + (sig.y - stemSoot + sg) * heroT(8).rgb + sig.z * heroT(9).rgb) / st;
    float g = (soot * SMOKE_SOOT_G + (st - soot) * SMOKE_DUST_G) / st;
    // depths toward lights: own billow at the point (self-shadow over a tenth of the cap) and the noise-free envelope beyond
    // own billows toward the light: two cap samples with their domes (a sunlit dome top is lit, the fold behind it is not);
    // the envelope beyond them without noise
    float size = heroT(0).w;
    if (gMatter) size = heroT(9).y;
    float R = max(size, 1.0), h1 = 0.05 * R, h2 = 0.15 * R, h3 = 0.3 * R;
    float own = (sig.y + sig.z + sg) * h1;
    float up;
    // the billows' own shadow from two samples with their domes (h1, h2), the envelope beyond without noise (the third
    // billow sample at h3 cost a third of the cap's light for a shade the envelope carries)
    if (gHeroFine) up = own + heroCapAt(p + vec3(0.0, h1, 0.0), cone) * h1 + heroCapAt(p + vec3(0.0, h2, 0.0), cone) * (h2 - h1)
            + heroSmoothSum(p + vec3(0.0, h3, 0.0)) * (h3 - h2) + heroSmoothSum(p + vec3(0.0, 0.6 * R, 0.0)) * 0.4 * R + heroSmoothSum(p + vec3(0.0, 1.2 * R, 0.0)) * R;
    else up = own + sig.x * h2 + heroSmoothSum(p + vec3(0.0, h3, 0.0)) * (0.6 * R - h2) + heroSmoothSum(p + vec3(0.0, 1.2 * R, 0.0)) * R;
    // sky from above: a high cap hides only its share of the dome, R² / (R² + H²) (est.: a disc seen from below), so the sky's
    // depth takes the cap's depth through that share, not whole (a cap 50 m wide 200 m up hides ~6 % of the sky)
    float capUp = heroCapAbove(p, vec3(0.0, 1.0, 0.0), 2.2 * R);
    if (capUp > 0.0) {
        float H = heroT(0).y - p.y, dome = R * R / (R * R + H * H);
        up += -log(1.0 - dome + dome * exp(-min(capUp, 30.0)));
    }
    float down = own + st * h1 + heroSmoothSum(p - vec3(0.0, 0.4 * R, 0.0)) * 0.6 * R + heroSmoothSum(p - vec3(0.0, 1.2 * R, 0.0)) * R;
    vec3 light = vec3(0.0);
    if (PallSun.w > 0.0) {
        float toSun;
        if (gHeroFine) toSun = own + heroCapAt(p + gSun * h1, cone) * h1 + heroCapAt(p + gSun * h2, cone) * (h2 - h1)
                + heroSmoothSum(p + gSun * h3) * (h3 - h2) + heroSmoothSum(p + gSun * (0.6 * R)) * (0.5 * R)
                + heroSmoothSum(p + gSun * (1.4 * R)) * (0.9 * R);
        else toSun = own + sig.x * h2 + heroSmoothSum(p + gSun * h3) * (0.6 * R - h2) + heroSmoothSum(p + gSun * (1.4 * R)) * (0.9 * R);
        toSun += heroCapAbove(p, gSun, 2.3 * R);
        float away = st * h1 + heroSmoothSum(p - gSun * (0.5 * R)) * R;
        float cs = g * dot(-gDir, gSun);
        light += vec3(pallDiffuse(w.r, g, toSun, toSun + away, 0.0, 1.0, PallSunLight.r, 1.0, 0.0, 0.0, 0.0, cs),
                pallDiffuse(w.g, g, toSun, toSun + away, 0.0, 1.0, PallSunLight.g, 1.0, 0.0, 0.0, 0.0, cs),
                pallDiffuse(w.b, g, toSun, toSun + away, 0.0, 1.0, PallSunLight.b, 1.0, 0.0, 0.0, 0.0, cs));
        light += PallSunLight * (0.25 * hg(g, gC) * exp(-min(toSun, 30.0)));
    }
    vec3 land = PallSunLight * (PALL_LAND * max(PallSun.y, 0.0));
    float cv = g * gMv;
    // sky light by the puffs' law (HeroSky: light on matter under open sky as on blocks there), not the pall's sky colour: with
    // it the hero drew blue in daylight (cap b* −17…−27 at 40–60 s, puffs −3…−14) and a black cut-out at dusk and night
    // light from below: the sunlit ground under the point, shaded by the matter between that ground and the sun (three samples
    // up the sun's ray to the cap's top), not by the column through the point: that put every point under a thick cap in the
    // ground's full shadow, a flat black underside (street view: sRGB 16 over a quarter of the frame)
    float groundTau = 0.0;
    if (!gMatter && gSun.y > 0.05) {
        float groundY = heroT(5).y, topY = heroT(0).y + heroT(1).x;
        if (gMatter) {
            groundY = heroT(10).y;
            topY = heroT(11).y;
        }
        vec3 g0 = vec3(p.x, groundY, p.z);
        float L = max(topY - groundY, 1.0) / gSun.y;
        groundTau = (heroSmoothSum(g0 + gSun * (0.17 * L)) + heroSmoothSum(g0 + gSun * (0.5 * L)) + heroSmoothSum(g0 + gSun * (0.83 * L)))
                * (L / 3.0);
    }
    vec3 sky = HeroSky, bottom = land * exp(-min(groundTau, 30.0));
    vec3 vertical = vec3(pallDiffuse(w.r, g, up, up + down, PALL_LAND, 1.0, 0.0, 1.0, 0.0, sky.r, bottom.r, cv),
            pallDiffuse(w.g, g, up, up + down, PALL_LAND, 1.0, 0.0, 1.0, 0.0, sky.g, bottom.g, cv),
            pallDiffuse(w.b, g, up, up + down, PALL_LAND, 1.0, 0.0, 1.0, 0.0, sky.b, bottom.b, cv));
    light += max(vertical, vec3(0.0));
    // frame fireballs and crater flames (SmokeBalls): illuminance L·R²/d² through the hero's envelope between ball and point
    // (two samples), single scattering with the phase, under the puffs' law (fx_balls.glsl ballsToward): no light beyond
    // HERO_BALL_REACH radii (no shadows of the world), and no brighter than on-screen fire. Without them the crater fire
    // ~80 m below lit the whole night cap flat orange (R/B 24) where its puffs stayed moonlit (hero-report §4)
    // the balls' loop is not unrolled (a bound the compiler cannot fold): unrolled, its eight envelope samples were each inlined
    // with every kind's density, the volume program's AMD compiler memory past its budget
    int balls = 4 + int(min(PallHeroes, 0.0));
    for (int i = 0; i < balls; i++) {
        float r = SmokeBalls[i].w;
        if (r <= 0.0) continue;
        vec3 c = SmokeBalls[i].xyz - p;
        float d2 = max(dot(c, c), r * r), d = sqrt(d2), reach = HERO_BALL_REACH * r * HERO_BALL_REACH * r;
        vec3 l = SmokeBallLight[i].rgb * (r * r / d2) * (1.0 - smoothstep(0.25 * reach, reach, d2));
        l = l / (1.0 + dot(l, vec3(0.2126, 0.7152, 0.0722)) / HERO_FIRE_CAP);
        float gapLen = max(d - r, 0.0);
        float through = (heroSmoothSum(p + 0.25 * c) + heroSmoothSum(p + 0.65 * c)) * 0.5 * gapLen;
        light += l * (0.25 * hg(g, dot(gDir, c / max(d, 1e-3))) * exp(-min(through, 30.0)));
    }
    return vec4(st * w * light, st);
}

// one hero along the eye ray dir from ta to tb: light (already × opacity) and transmittance, weighted by its slot share.
// Few steps (a matter row, a crossing past the pixel's budget) are stratified: what is left of the crossing in equal cells, one
// sample at the pixel's jitter in each, the whole crossing integrated. The adaptive march (a step of optical depth 0.5,
// started a jittered step in) left the crossing's start out and ran out of samples in its core: at three samples a capsule of
// optical depth 0.67 across drew 0.50, of 3 drew 1.7 (opacity 0.39 for 0.49, 0.81 for 0.95)
vec4 heroMarch(int k, vec3 dir, float ta, float tb, float jitter, int steps, bool strat, inout int used) {
    vec3 light = vec3(0.0);
    float tr = 1.0, span = tb - ta, base = span / min(HERO_SPAN, 0.65 * float(steps));
    float t = ta + jitter * base;
    if (strat) t = ta;
    // density samples count toward the cloud's steps, the skips to its support only toward the pixel's cost (a skip that
    // took one of two steps left a cap one sample: old raid clouds drew thin)
    int samples = 0;
    for (int i = 0; i < HERO_STEPS; i++) {
        if (samples >= steps || t >= tb || tr < 0.01) break;
        used += 1;
        vec3 p = dir * t;
        float gap = heroGap(p);
        float cell = (tb - t) / float(steps - samples);
        if (strat) {
            // a skip to the support only (the cells after it share what is left); a short gap is sampled instead
            if (gap > 0.25 * cell) {
                t += gap;
                continue;
            }
        } else if (gap > 0.0) {
            t += max(gap, 0.25 * base) + jitter * 0.1 * base;
            continue;
        }
        samples += 1;
        float ts = t;
        if (strat) ts = t + jitter * cell;
        vec4 r = heroStep(dir * ts, ts * gPixel);
        float ds = cell;
        if (!strat) {
            ds = 0.5 * base;
            if (r.w > 1e-6) ds = clamp(0.5 / r.w, 0.2 * base, base);
            ds = max(ds, 0.35 * t * gPixel);
            ds = min(ds, tb - t);
        }
        if (r.w > 1e-7) {
            float a = exp(-r.w * ds);
            light += tr * r.rgb * (1.0 - a) / r.w;
            tr *= a;
        }
        t += ds;
    }
    float wgt = heroT(7).w;
    return vec4(light * wgt, 1.0 - wgt * (1.0 - tr));
}

// the heroes of the pixel's screen tile (nearest box first), marched and composited front to back with the air in front of
// each; merged into the ray when its step reaches the nearest entry (passesBefore). Stops once the pixel is opaque
void heroSetup(vec3 dir, float scene, float jitter, vec2 ndc) {
    gHeroLight = vec3(0.0);
    gHeroTr = 1.0;
    gHeroHaze = 0.0;
    gHeroIn = 1e9;
    int n = int(PallHeroes + 0.5);
    if (n <= 0) return;
    ivec2 tile = clamp(ivec2(floor((ndc * 0.5 + 0.5) * vec2(HERO_TILES_X, HERO_TILES_Y))), ivec2(0), ivec2(HERO_TILES_X - 1, HERO_TILES_Y - 1));
    int tileAt = tile.y * HERO_TILES_X + tile.x;
    vec4 head = texelFetch(Sampler7, ivec2(tileAt % 256, HERO_LIST_ROW + tileAt / 256), 0);
    int first = int(head.x + 0.5), count = int(head.y + 0.5);
    int used = 0, budget = HERO_BUDGET_PER * int(PallFrame.y + 0.5), most = clamp(int(PallFrame.y + 0.5) * HERO_STEPS / 48, HERO_STEPS_MIN, HERO_STEPS);
    // clouds whose box this ray crosses (for the step share): the ray's own, not its tile's list, so a cloud entering or
    // leaving a tile's list changes no other cloud's steps (counting the list stepped whole tiles at once: raid pops)
    // (the first HERO_SHARE_SCAN entries: past them the share is at its floor)
    int left = 0;
    int scan = min(count, HERO_SHARE_SCAN);
    for (int j = 0; j < scan; j++) {
        int e = HERO_POOL * 4 + first + j;
        int k = heroListEntry(Sampler7, e);
        if (k < 0 || k >= n) continue;
        ivec2 at = ivec2((k % HERO_PER_ROW) * HERO_TEXELS, HERO_ROW + k / HERO_PER_ROW);
        vec2 sp = pallBox(dir, texelFetch(Sampler7, at + ivec2(10, 0), 0).xyz, texelFetch(Sampler7, at + ivec2(11, 0), 0).xyz);
        left += int(min(sp.y, scene) > max(sp.x, 0.0));
    }
    for (int j = 0; j < count; j++) {
        if (gHeroTr < 0.01) return;
        int e = HERO_POOL * 4 + first + j;
        int k = heroListEntry(Sampler7, e);
        if (k < 0 || k >= n) continue;
        // the box before the rest of the cloud (a raid tile lists a few hundred; a ray crosses some)
        ivec2 at = ivec2((k % HERO_PER_ROW) * HERO_TEXELS, HERO_ROW + k / HERO_PER_ROW);
        vec2 sp = pallBox(dir, texelFetch(Sampler7, at + ivec2(10, 0), 0).xyz, texelFetch(Sampler7, at + ivec2(11, 0), 0).xyz);
        sp.x = max(sp.x, 0.0);
        sp.y = min(sp.y, scene);
        if (sp.y <= sp.x) continue;
        if (j < scan) left -= 1;
        heroLoad(k);
        if (heroT(7).w <= 0.0) continue;
        // a matter row lights from its smooth envelope (its capsules are metres to tens across: billow self-shadow there
        // cost five capsules a sample for a shade under a few pixels)
        gHeroFine = !gMatter && max(heroT(0).w, heroT(13).w) > HERO_FINE_PX * max(sp.x, 1.0) * gPixel;
        // a matter row (smooth capsules metres to tens across) needs fewer samples than a cloud's billowed cap (a raid's 770 m
        // fire plumes over its clouds crossed a ray dozens of times at eight each: the pall's rays ×2.5)
        int lo = HERO_STEPS_MIN, hi = most;
        if (gMatter) {
            lo = 3;
            hi = max(most / 2, 3);
        }
        int steps = clamp((budget - used) / (max(left, 0) + 1), lo, hi);
        bool strat = gMatter;
        // past three budgets every further crossing takes two stratified samples (a peak tile lists ~230: their matter
        // whole at a bounded cost, 3 budgets + 2 a crossing)
        if (used >= 3 * budget) {
            steps = 2;
            strat = true;
        }
        vec4 l = heroMarch(k, dir, sp.x, sp.y, jitter, steps, strat, used);
        if (l.a >= 0.9999) continue;
        float air = pallAir(PallAir, sp.x, dir.y);
        gHeroLight += gHeroTr * air * l.rgb;
        gHeroHaze += gHeroTr * (1.0 - air) * (1.0 - l.a);
        gHeroTr *= l.a;
        gHeroIn = min(gHeroIn, sp.x);
    }
}
