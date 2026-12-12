// Hero volumes of young blast clouds (client/fx/smoke/HeroShape, client/fx/layer/HeroVolumes): the cloud model's cap,
// stem and skirt as analytic density functions, marched in the pall ray (fx_pall) and lit by the same two streams as
// smoke (smokeStep). Data: mushroom table (Sampler7) row HERO_ROW, HERO_TEXELS texels per hero (layout in HeroShape),
// eye-relative positions. Included by fx_pall.glsl only in the general ray (PALL_HERO).

#moj_import <incoming:hero_list.glsl>

// soot and dust after delta-Eddington (SmokeGrid.SOOT_W, SOOT_G, DUST_G: HeroShapeTest checks them)
const float SMOKE_SOOT_W = 0.31034483;
const float SMOKE_SOOT_G = 0.33333334;
const float SMOKE_DUST_G = 0.375;

// march: at most this many samples per hero along a ray; base step = interval / HERO_SPAN
const int HERO_STEPS = 64;
const float HERO_SPAN = 40.0;
// all clouds of a pixel share PallHeroBudget samples (the setting's share × the detail rung's ray steps, PallPass.Quality.heroSamples;
// the pall's GPU budget ladder lowers the steps before it interleaves rays): each cloud takes half of what is left, between
// HERO_STEPS_MIN and the rung's share of HERO_STEPS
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
// the loaded cloud's number (its light cache block, heroLit)
int gHK = 0;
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

// the loaded cloud's ground block (LowGround: header, then the heights under its low dust)
ivec2 gGAt = ivec2(0);

void heroLoad(int k) {
    gHK = k;
    gHAt = ivec2((k % HERO_PER_ROW) * HERO_TEXELS, HERO_ROW + k / HERO_PER_ROW);
    gGAt = ivec2((k % GROUND_PER_ROW) * GROUND_TEXELS, GROUND_ROW + k / GROUND_PER_ROW);
    float kind = heroT(10).w;
    gMatter = kind > 0.5;
    gPlume = kind > 1.5;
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

// the axis at path x: rise, σy, σz, λ (knots interpolated in √(x/far)) and cos θ of its slope
vec4 plumeAxis(float x, out float cosA) {
    float far = max(heroT(13).w, 1e-3);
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
    cosA = inversesqrt(1.0 + slope * slope);
    return k;
}

// the plume's frame at eye-relative p (PlumeShape.extinction, its Java twin): out x downwind, crosswind c, n across the axis in
// the vertical plane ((y − h)·cos θ, θ the axis slope); returns σy, σz, λ·cos θ·window (the smoke's extent along the path)
vec3 plumeFrame(vec3 p, out vec3 xcn) {
    vec4 o = heroT(13);
    vec2 w = heroT(14).xy;
    vec3 q = p - o.xyz;
    float x = dot(q.xz, w), c = q.z * w.x - q.x * w.y;
    float cosA;
    vec4 k = plumeAxis(x, cosA);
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

// the ground under eye-relative xz the loaded cloud's low dust lies on (LowGround, read from the client's terrain cache over a
// grid of its discs, bilinear between nodes; past the grid its edge): x the stand, where its profile stands (the lower sixth of
// the surface over a node's cell, the heavy dust's own rule: streets and lower ground count, a pit does not), y the floor it fills
// down to (the lowest surface around). The height fog of current engines over a heightfield, density by height above the terrain
// under the point (Frostbite's and Unreal's height fog take the ground as a plane; ground-hugging fog in open worlds reads a
// terrain height map, as the nuclear pall does here, pallRelief)
vec2 heroGround(vec2 xz) {
    vec4 h = texelFetch(Sampler7, gGAt, 0);
    vec2 u = clamp((xz - h.xz) / max(h.w, 1e-3) * 0.5 + 0.5, 0.0, 1.0) * float(GROUND_N - 1);
    ivec2 i = min(ivec2(u), ivec2(GROUND_N - 2));
    vec2 f = u - vec2(i);
    // a texel holds a node and its neighbour across (LowGround.write): two reads per point (four, each a node's half by a mask,
    // took AMD's compiler 1 KB of code at every inlined read)
    ivec2 at = gGAt + ivec2(1 + i.y * (GROUND_N - 1) + i.x, 0);
    vec4 r = mix(texelFetch(Sampler7, at, 0), texelFetch(Sampler7, at + ivec2(GROUND_N - 1, 0), 0), f.y);
    return mix(r.xy, r.zw, f.x);
}

// a low part's distance in its shape (skirt, ground dust: centre c, radius c.w, height h over the ground under the point, g,
// heroGround): a flat superellipsoid over the ground, (ρ⁴ + s⁴)^¼ with s the height over its stand g.x in heights, and between
// its floor g.y and the stand its foot's (a heavy layer fills the hollows under it: a street, a crater, the lower ground past a
// terrace's edge). Its dust lies on whatever ground it covers and thins upward over its own height there: one flat shape from the
// burst's ground hung a flat floor in the air over lower ground and stood a straight wall over higher. Below the floor the
// distance is the floor's, in heights (heroGap steps by it)
float heroFlatD(vec3 p, vec4 c, float h, vec2 g) {
    float k = 1.0 / max(h, 1e-3);
    if (p.y < g.y) return 1.0 + (g.y - p.y) * k;
    vec2 r = vec2(length(p.xz - c.xz) / max(c.w, 1e-3), max(p.y - g.x, 0.0) * k);
    r *= r;
    return sqrt(sqrt(dot(r, r)));
}

float heroSkirtD(vec3 p, vec2 g) {
    return heroFlatD(p, heroT(5), heroT(6).x, g);
}

// wave-lifted ground dust: the skirt's shape with its own moments (texels 13, 14)
float heroGroundD(vec3 p, vec2 g) {
    return heroFlatD(p, heroT(13), heroT(14).x, g);
}

// the ground under p where the loaded cloud has low dust (the one read both low parts share): stand, floor
vec2 heroLowGround(vec3 p) {
    vec2 g = vec2(0.0);
    if (heroT(6).y > 0.0 || heroT(14).y > 0.0) g = heroGround(p.xz);
    return g;
}

// Strike smoke and dust are outdoor air: their share at eye-relative p from the eye's window (client/fx/layer/OpenAir, its B
// channel, pall.glsl PALL_OPEN_SIZE): the whole above the column's dust surface, which leaves and air let through as they let the
// low dust's own ground (a forest floor under a closed canopy, skylight 11 or less); below it the voxel's skylight. Inside an
// opaque block (a wall, a roof, a hill's ground) that is 0 and nothing stands there; behind a doorway or a window hole skylight
// falls a level a block, and a cloud living a minute or two reaches HERO_OPEN_REACH blocks into the room (presentation, est.:
// the pall's haze, hours old, fills a room by skylight / 15, pallOpen; a room of a house beside a cruise missile's impact stood
// in its skirt's full fog). Linear between the window's voxels for an opening's gradient (clamped half a voxel inside the window:
// the texture repeats, and past that the blend reached the opposite face), and at least its own voxel's share: a blend with the
// solid voxel under the ground would thin a skirt's lowest half-block to a clear gap. Past the window the whole: rooms far from
// the eye are behind their walls, and the low dust lies on the ground it reads (heroGround)
const float HERO_OPEN_REACH = 3.0;
float heroOpenShare(float sky) {
    return clamp((sky * 15.0 - 14.0) / HERO_OPEN_REACH + 1.0, 0.0, 1.0);
}

float heroOpen(vec3 p) {
    if (PallOpenAt.w < 0.5) return 1.0;
    vec3 q = p - PallOpenAt.xyz;
    if (any(lessThan(q, vec3(0.0))) || any(greaterThanEqual(q, PALL_OPEN_SIZE))) return 1.0;
    // its own voxel at the voxel's centre (the texture repeats: no integer wrap, whose modulo cost a few KB of AMD code a call)
    float own = textureLod(PallOpen, (floor(q) + 0.5 + PallOpenWrap) / PALL_OPEN_SIZE, 0.0).b;
    float lin = textureLod(PallOpen, (clamp(q, vec3(0.5), PALL_OPEN_SIZE - 0.5) + PallOpenWrap) / PALL_OPEN_SIZE, 0.0).b;
    return max(heroOpenShare(own), heroOpenShare(lin));
}

// heroSmooth's cap reaches the billows' extent (the screen grid's envelope samples)
bool gReach = false;
// noise-free extinction of the hero's three parts (cap, stem, skirt), 1/block
vec3 heroSmooth(vec3 p) {
    if (gMatter) {
        float pk;
        return vec3(matterSmooth(p, pk), 0.0, 0.0);
    }
    vec3 u = heroCapU(p);
    float d = heroCapD(length(u.xz), u.y, heroT(1).y);
    // the screen grid's envelope reaches as far as the billows do (heroGridCell: matter past the plateau's edge had no envelope
    // there, and the cells drew the plateau's sphere as an outline)
    if (gReach) d /= 1.0 + HERO_LOBES * heroT(2).w / 0.55;
    vec3 s = vec3(heroT(1).z * heroT(14).z * heroCapProfile(d), 0.0, 0.0);
    if (heroT(4).w > 0.0) {
        vec2 st = heroStemAt(p);
        s.y = heroStemPeak(st.y) * max(1.0 - st.x * st.x, 0.0) * (1.0 - smoothstep(0.85, 1.0, st.y));
    }
    vec2 g = heroLowGround(p);
    if (heroT(6).y > 0.0) {
        float k = heroSkirtD(p, g);
        s.z = heroT(6).y * max(1.0 - k * k, 0.0);
    }
    if (heroT(14).y > 0.0) {
        float k = heroGroundD(p, g);
        s.z += heroT(14).y * max(1.0 - k * k, 0.0);
    }
    return s;
}

float heroSmoothSum(vec3 p) {
    vec3 s = heroSmooth(p);
    return s.x + s.y + s.z;
}

// the envelope as the eye sees it: in outdoor air (heroOpen). Light depths keep the whole envelope (a wall between a point
// and the sun shades it as the dust beside it would); only seen matter takes the share, so the share is inlined where the
// ray takes its samples, not in every light path (AMD code budget of fx_pall_hero and fx_hero_froxel)
float heroSmoothSeen(vec3 p) {
    return heroSmoothSum(p) * heroOpen(p);
}

// distance to the nearest part's support (blocks), conservative (0.7 of the normalised distance by the smallest radius)
float heroGap(vec3 p) {
    if (gMatter) return matterGap(p);
    vec3 u = heroCapU(p);
    float g = (heroCapD(length(u.xz), u.y, heroT(1).y) - 1.0 - HERO_LOBES * heroT(2).w / 0.55) * min(heroT(0).w, heroT(1).x) * 0.6;
    if (heroT(4).w > 0.0) g = min(g, (heroStemAt(p).x - 1.0) * min(heroT(3).w, heroT(12).x) * 0.9);
    // a low part's normalised distance grows by at most 1/R across and (1 + slope)/h up a ground as steep as the grid's steepest
    vec2 gy = heroLowGround(p);
    float slope = 1.0 + texelFetch(Sampler7, gGAt, 0).y;
    if (heroT(6).y > 0.0) g = min(g, (heroSkirtD(p, gy) - 1.0) * min(heroT(5).w, heroT(6).x / slope) * 0.7);
    if (heroT(14).y > 0.0) g = min(g, (heroGroundD(p, gy) - 1.0) * min(heroT(13).w, heroT(14).x / slope) * 0.7);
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
// light cache nodes on each axis of a volume (PallPass.HERO_LIGHT_N; the cache below, heroLit)
const int HERO_LIGHT_N = 12;
// A fire plume's light cache nodes lie in its own frame (heroLightCell, heroLightPoint): along the path in √(x/far) as its knots,
// across within 3σy and 3σz of the axis. Over its box (every 64 m on a 770 m plume) the nodes lost the shade across a fire's
// column, a few metres between its sunlit and shaded sides (sun transmittance off by 0.08-0.15 on average at its base, PlumeLightTest); live
// depths in the ray instead cost its registers (heroLit). PlumeLightTest: the cache against each point's own depths.
// The node coordinates of the plume's last density sample (plumeAt), for its light at the same point
vec3 gPlumeCell = vec3(0.0);

// node coordinates of frame point xcn (path, crosswind, across the axis) with the axis' σy, σz there
vec3 plumeLightCell(vec3 xcn, float sy, float sz) {
    float far = max(heroT(13).w, 1e-3);
    float along = sqrt(clamp(xcn.x, 0.0, far) / far);
    vec2 across = clamp(xcn.yz / (6.0 * vec2(max(sy, 1e-3), max(sz, 1e-3))) + 0.5, 0.0, 1.0);
    return vec3(across.x, across.y, along) * float(HERO_LIGHT_N - 1);
}

// eye-relative point of node c of the loaded plume (plumeLightCell inverted)
vec3 plumeLightPoint(vec3 c) {
    vec4 o = heroT(13);
    vec2 w = heroT(14).xy;
    vec3 s = c / float(HERO_LIGHT_N - 1);
    float x = max(o.w, 1e-3) * s.z * s.z, cosA;
    vec4 k = plumeAxis(x, cosA);
    float across = (s.x - 0.5) * 6.0 * k.y, n = (s.y - 0.5) * 6.0 * k.z;
    return o.xyz + vec3(w.x * x - w.y * across, k.x + n / cosA, w.y * x + w.x * across);
}

// plume extinction with billows: the cross-section's profile eroded by noise drifting with the wind (texel 14.w the phase in
// cycles of four noise sizes, 9.y the size), divided by the erosion's mean keep over a Gaussian cross-section, so each metre of
// path carries the law's matter (presentation: billows; the matter and where it is are the law's)
float plumeAt(vec3 p) {
    vec3 xcn;
    vec3 k = plumeFrame(p, xcn);
    gPlumeCell = plumeLightCell(xcn, k.x, k.y);
    float peak = k.z / (6.2831853 * k.x * k.y);
    float g = exp(-min(0.5 * (xcn.y * xcn.y / (k.x * k.x) + xcn.z * xcn.z / (k.y * k.y)), 30.0));
    float size = max(heroT(9).y, 1.0);
    vec3 c = vec3(xcn.x / (4.0 * size) - heroT(14).w, xcn.y / (4.0 * size), (p.y - heroT(13).y) / (4.0 * size)) + vec3(0.41, 0.13, 0.67);
    float n = texture(PallNoise, c).r;
    return peak * heroErode(g, n, 0.5) / HERO_KEEP_SECTION;
}

float matterAt(vec3 p) {
    if (gPlume) return plumeAt(p);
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

// Noise-free chords along the eye ray (heroChord): each part of the loaded cloud as a quadric of its normalised distance² along
// t·dir, Q(t) = a·(t − tm)² + k2 (1 at the part's edge). A ray that crosses a cloud's box but none of its parts' bounds is skipped
// without a sample; the march takes only the parts' span (the box span drew grain over its empty part); past the pixel's samples a
// matter row is its noise-free depth (its Gaussian law integrates in closed form) lit once (heroCrowd)
// a matter capsule's support: HERO_MATTER_REACH σ around its segment (matterGap); its two Gaussian ends as the tube's own
// extension by √(π/2)·σ each (the ends' matter (2π)^{3/2}σ³ is the tube's 2πσ² over √(2π)·σ)
const float HERO_MATTER_REACH = 3.0;
const float HERO_MATTER_ENDS = 1.2533141;

// the quadric |t·m − n|² of a part with centre c and normalising map M (m = M·dir, n = M·c): (a, tm, k2)
vec3 heroQuadric(vec3 m, vec3 n) {
    float a = max(dot(m, m), 1e-12);
    float tm = dot(m, n) / a;
    return vec3(a, tm, max(dot(n, n) - a * tm * tm, 0.0));
}

// where quadric q is inside its edge (Q < 1), within [lo, hi]; empty: y ≤ x
vec2 heroInside(vec3 q, float lo, float hi) {
    if (q.z >= 1.0) return vec2(1.0, 0.0);
    float hw = sqrt((1.0 - q.z) / q.x);
    return vec2(max(q.y - hw, lo), min(q.y + hw, hi));
}

// erf(x) (Winitzki 2008, within 1.3·10⁻⁴)
float heroErf(float x) {
    // near 0 its own form rounds to 0 in float32 (1 − exp(−1.27x²) below x ~2·10⁻⁴): the series' first term
    if (abs(x) < 1e-2) return 1.1283792 * x;
    float x2 = x * x, k = 0.147 * x2;
    return sign(x) * sqrt(1.0 - exp(-x2 * (1.2732395 + k) / (1.0 + k)));
}

// the chord's running sums: depth, depth × t, the bounds' span (in, out), and the deepest part's depth, its place and its kind
// (0 cap or a matter row, 1 stem, 2 skirt, 3 ground dust) with its density there
float gChTau = 0.0, gChTauT = 0.0, gChIn = 1e9, gChOut = -1e9, gChTop = 0.0, gChAt = 0.0, gChKind = 0.0, gChSig = 0.0;
// the low parts' span (skirt and ground dust) and the other parts' (cap, stem), and the empty stretch between them where they do
// not overlap (gChGap: from, to; empty y ≤ x): heroCarve carves a wide thin ground layer or skirt the eye stands in and the cap
// past it as two crossings
float gChLoIn = 1e9, gChLoOut = -1e9, gChHiIn = 1e9, gChHiOut = -1e9;
vec2 gChGap = vec2(0.0);
// this crossing is past the pixel's samples (heroCrowd): heroStep takes these extinctions at the chord's place
bool gCrowd = false;
// light rate (heroMarch): where what lies in front lets less than HERO_LIGHT_HALF through, a sample lights itself every second
// time, under HERO_LIGHT_THIRD every third, alternating by pixel; between, a sample takes the last lit sample's light per unit
// extinction with its own extinction (gReuse, gLastS). The light varies over the billows' size, sampled more finely than that,
// and what is dim behind matter shows its error dimmed (est.; IOI's Smolder, SIGGRAPH 2026, lights dense smoke at a lower rate)
const float HERO_LIGHT_HALF = 0.6;
const float HERO_LIGHT_THIRD = 0.3;
bool gReuse = false;
bool gHaveS = false;
vec3 gLastS = vec3(0.0);
vec3 gCrowdSig = vec3(0.0);
float gCrowdSg = 0.0;

void heroChordPart(vec2 bound, float tau, float tauT, float kind, float sig) {
    if (bound.y <= bound.x) return;
    gChIn = min(gChIn, bound.x);
    gChOut = max(gChOut, bound.y);
    if (kind > 1.5) {
        gChLoIn = min(gChLoIn, bound.x);
        gChLoOut = max(gChLoOut, bound.y);
    } else {
        gChHiIn = min(gChHiIn, bound.x);
        gChHiOut = max(gChHiOut, bound.y);
    }
    gChTau += tau;
    gChTauT += tauT;
    if (tau > gChTop) {
        gChTop = tau;
        gChAt = tauT / tau;
        gChKind = kind;
        gChSig = sig;
    }
}

// a tube of radius 1 (stem, capsule) along segment a → a + ab as the raw quadric of the distance to its axis (radius 1), the
// slab of its span extended by ext at both ends within [lo, hi], and its share h of the place t along the axis
vec3 heroTubeQuadric(vec3 dir, vec3 a, vec3 ab, out vec2 slab, float ext, float lo, float hi, out float de, out float ae, out float len) {
    len = max(length(ab), 1e-3);
    vec3 e = ab / len;
    de = dot(dir, e);
    ae = dot(a, e);
    slab = vec2(lo, hi);
    if (abs(de) > 1e-5) {
        float t0 = (ae - ext) / de, t1 = (ae + len + ext) / de;
        slab = vec2(max(lo, min(t0, t1)), min(hi, max(t0, t1)));
    } else if (ae - ext > 0.0 || ae + len + ext < 0.0) {
        slab = vec2(1.0, 0.0);
    }
    return heroQuadric(dir - de * e, a - ae * e);
}

// the bounds of the skirt or the ground dust (centre and radius c, height h over the ground, heroFlatD): the upright cylinder of
// its disc between the lowest ground under the cloud's low parts (texel 10.y, the box's floor) and its own top over the highest
// stand (15.y, the low parts' larger height over it, less the other part's excess: heroFlatD is zero past h over its stand). At
// the low parts' shared top a wide thin layer's bounds reached the skirt's height (21 m round a cruise missile), and an eye in
// that layer had one crossing from itself to the cap
void heroFlatChord(vec3 dir, vec4 c, float h, float peak, float kind, float lo, float hi) {
    if (peak <= 0.0) return;
    float most = max(heroT(6).y > 0.0 ? heroT(6).x : 0.0, heroT(14).y > 0.0 ? heroT(14).x : 0.0);
    float y0 = heroT(10).y, y1 = heroT(15).y - (most - h);
    if (abs(dir.y) > 1e-5) {
        float ta = y0 / dir.y, tb = y1 / dir.y;
        lo = max(lo, min(ta, tb));
        hi = min(hi, max(ta, tb));
    } else if (y0 > 0.0 || y1 < 0.0) {
        return;
    }
    if (hi <= lo) return;
    vec3 inv = vec3(1.0, 0.0, 1.0) / max(c.w, 1e-3);
    heroChordPart(heroInside(heroQuadric(dir * inv, c.xyz * inv), lo, hi), 0.0, 0.0, kind, 0.0);
}

// the support of the loaded fire plume along t·dir within [lo, hi] (PlumeShape.span, its Java twin): each piece of the path
// between two knots holds its smoke in a box of the plume's frame (downwind x, crosswind c, height above the source): x over the
// piece (behind the source the first knot's 3σy, past the end of the path the last knot's σy, both cut at the smoke's edges),
// c within 3σy and the height within 3σz / cos θ of the axis (n = (y − h)·cos θ: the vertical cut widens on a steep axis), the
// larger σ, the slope's largest and the axis' lowest and highest of its two knots (σ, h and the central slopes are linear in
// √(x/far) between knots; a central slope lies between the chord slopes beside it). Three σ: the march's own support (plumeGap).
// The plume's whole box made every plume crossing march 770 m: the raid's rays ×2
void plumeSpan(vec3 dir, float lo, float hi) {
    vec4 o = heroT(13), m = heroT(9);
    vec2 w = heroT(14).xy;
    float far = max(o.w, 1e-3);
    // the ray in the plume's frame from the eye (eye-relative source o)
    vec3 e = vec3(-dot(o.xz, w), o.x * w.y - o.z * w.x, -o.y);
    vec3 d = vec3(dot(dir.xz, w), dir.z * w.x - dir.x * w.y, dir.y);
    vec3 inv = 1.0 / vec3(abs(d.x) > 1e-6 ? d.x : 1e-6, abs(d.y) > 1e-6 ? d.y : 1e-6, abs(d.z) > 1e-6 ? d.z : 1e-6);
    // knots i, i + 1, i + 2 and the chord slopes of pieces i − 1, i, i + 1
    vec4 a = heroT(plumeKnot(0)), b = heroT(plumeKnot(1));
    float sPrev = 0.0, sCur = (b.x - a.x) / max(plumeKnotX(1, far), 1e-3);
    int pieces = 8 + int(min(PallHeroes, 0.0));
    for (int i = 0; i < pieces; i++) {
        float x0 = plumeKnotX(i, far), x1 = plumeKnotX(i + 1, far), sNext = sCur;
        vec4 c = b;
        if (i < 7) {
            c = heroT(plumeKnot(i + 2));
            sNext = (c.x - b.x) / max(plumeKnotX(i + 2, far) - x1, 1e-3);
        }
        float sy = max(a.y, b.y), sz = max(a.z, b.z), edge = max(sy, 1.0);
        float slope = max(abs(sCur), max(i > 0 ? abs(sPrev) : 0.0, i < 7 ? abs(sNext) : 0.0));
        float xa = x0, xb = x1;
        if (i == 0) xa = -3.0 * a.y;
        if (i == 7) xb = far + edge;
        if (m.z > 0.0) xa = max(xa, m.z - edge);
        xb = min(xb, m.w + edge);
        float up = 3.0 * sz * sqrt(1.0 + slope * slope);
        vec3 bmin = vec3(xa, -3.0 * sy, min(a.x, b.x) - up), bmax = vec3(xb, 3.0 * sy, max(a.x, b.x) + up);
        if (max(a.w, b.w) > 0.0 && xb > xa) {
            vec3 t0 = (bmin - e) * inv, t1 = (bmax - e) * inv;
            vec3 tn = min(t0, t1), tf = max(t0, t1);
            heroChordPart(vec2(max(max(tn.x, tn.y), max(tn.z, lo)), min(min(tf.x, tf.y), min(tf.z, hi))), 0.0, 0.0, 0.0, 0.0);
        }
        a = b;
        b = c;
        sPrev = sCur;
        sCur = sNext;
    }
}

// the loaded cloud's noise-free chord along t·dir within [lo, hi] (gCh*): its depth, its parts' bounds (the billows' reach
// included) and its deepest part
void heroChord(vec3 dir, float lo, float hi) {
    gChTau = 0.0;
    gChTauT = 0.0;
    gChIn = 1e9;
    gChOut = -1e9;
    gChTop = 0.0;
    gChAt = 0.5 * (lo + hi);
    gChKind = 0.0;
    gChSig = 0.0;
    gChLoIn = 1e9;
    gChLoOut = -1e9;
    gChHiIn = 1e9;
    gChHiOut = -1e9;
    gChGap = vec2(0.0);
    if (gPlume) {
        // a fire plume: its span is where the ray crosses its eight path pieces' boxes (plumeSpan), its depth unknown (gChTau −1:
        // marched, two stratified samples past the pixel's samples). A closed form at the ray's crossing of its plane is local: its
        // section widens downwind as fast as the ray runs along it (σy at the end ≥ 0.04 of the path in every class), so a ray met
        // the smoke far from its crossing
        plumeSpan(dir, lo, hi);
        gChTau = -1.0;
        return;
    }
    if (gMatter) {
        // the capsules' loop is not unrolled (a bound the compiler cannot fold): unrolled, the general ray's AMD compiler memory
        // went past its budget
        int caps = 5 + int(min(PallHeroes, 0.0));
        for (int j = 0; j < caps; j++) {
            vec4 a = heroT(matterA(j)), b = heroT(matterB(j));
            if (b.w <= 0.0) continue;
            float de, ae, len;
            vec2 slab;
            // the segment a − b … a + b, its matter to HERO_MATTER_REACH σ around it
            float reach = HERO_MATTER_REACH * a.w, ext = HERO_MATTER_ENDS * a.w;
            vec3 qr = heroTubeQuadric(dir, a.xyz - b.xyz, 2.0 * b.xyz, slab, reach, lo, hi, de, ae, len);
            float r2 = reach * reach;
            vec2 bound = heroInside(vec3(qr.x / r2, qr.y, qr.z / r2), slab.x, slab.y);
            if (bound.y <= bound.x) continue;
            // the Gaussian tube over the span extended by its ends: ∫ exp(−(a(t − tm)² + k2) / 2σ²) dt; the body's slab is the
            // bounds' slab drawn in by reach − ext at both ends
            vec2 body = slab;
            if (abs(de) > 1e-5) {
                float t0 = (ae - ext) / de, t1 = (ae + len + ext) / de;
                body = vec2(max(lo, min(t0, t1)), min(hi, max(t0, t1)));
            }
            float tau = 0.0, tm = clamp(qr.y, body.x, body.y);
            if (body.y > body.x) {
                float k = sqrt(qr.x * 0.5) / a.w;
                tau = b.w * exp(-min(qr.z / (2.0 * a.w * a.w), 30.0)) * 0.88622693 / max(k, 1e-6)
                        * (heroErf(k * (body.y - qr.y)) - heroErf(k * (body.x - qr.y)));
            }
            heroChordPart(bound, tau, tau * tm, 0.0, b.w * exp(-min((qr.z + qr.x * (tm - qr.y) * (tm - qr.y)) / (2.0 * a.w * a.w), 30.0)));
        }
        return;
    }
    if (heroT(1).z > 0.0) {
        // the cap in its normalised coordinates (heroCapU without the shear's hold beyond 1.5 heights: the cap lies within one)
        float w = heroT(0).w, h = max(heroT(1).x, 1e-3);
        vec2 sh = heroT(2).xy;
        vec3 c = heroT(0).xyz;
        vec3 m = vec3((dir.x - sh.x * dir.y / h) / w, dir.y / h, (dir.z - sh.y * dir.y / h) / w);
        vec3 n = vec3((c.x - sh.x * c.y / h) / w, c.y / h, (c.z - sh.y * c.y / h) / w);
        // bounds: the unit ball holds the ring and the dome; billows push the edge out by the box's pad (HeroShape.write)
        float pad = 1.05 + HERO_LOBES * heroT(2).w / 0.55;
        vec2 bound = heroInside(heroQuadric(m / pad, n / pad), lo, hi);
        heroChordPart(bound, 0.0, 0.0, 0.0, 0.0);
    }
    if (heroT(4).w > 0.0) {
        float de, ae, len;
        vec2 slab;
        // (heroStemAt rounds the segment's ends: the slab reaches the larger radius past both)
        float rm = max(heroT(3).w, heroT(12).x);
        vec3 qr = heroTubeQuadric(dir, heroT(3).xyz, heroT(4).xyz - heroT(3).xyz, slab, rm, lo, hi, de, ae, len);
        vec2 bound = heroInside(vec3(qr.x / (rm * rm), qr.y, qr.z / (rm * rm)), slab.x, slab.y);
        heroChordPart(bound, 0.0, 0.0, 1.0, 0.0);
    }
    heroFlatChord(dir, heroT(5), heroT(6).x, heroT(6).y, 2.0, lo, hi);
    heroFlatChord(dir, heroT(13), heroT(14).x, heroT(14).y, 3.0, lo, hi);
    if (gChLoOut > gChLoIn && gChHiOut > gChHiIn) {
        if (gChLoOut < gChHiIn) gChGap = vec2(gChLoOut, gChHiIn);
        else if (gChHiOut < gChLoIn) gChGap = vec2(gChHiOut, gChLoIn);
    }
}

// Light cache (fx_hero_light, PallPass): every volume's light depths of its smooth envelope, baked once a frame at
// HERO_LIGHT_N³ nodes over its box, read by every ray sample with two bilinear reads a group. The envelope is noise-free and
// changes over tenths of the cloud's size, so a node every ~1/11 of the box draws what each sample's own ~22 envelope sums drew
// (67 % of the volume ray's time at 100 strikes); the billows' own shadow next to the sample (heroCapAt at h1, h2) stays live.
// Groups: 0 (sun, up, down, away: the envelope beyond the billow samples toward each light), 1 (ground: the sunlit ground's
// shade, fire balls 0-2: depth toward each), 2 (fire ball 3)
const int HERO_LIGHT_GROUPS = 3;
// (HeroLight: the cache, on PallPass.HERO_LIGHT_UNIT; HeroLightReady 1: it holds this frame's cache, 0: none, no envelope shade.
// Declared by the programs that include this file: fx_pall, fx_hero_light)

// the size the light samples scale with (cap radius, or a matter row's size)
float heroLightR() {
    float size = heroT(0).w;
    if (gMatter) size = heroT(9).y;
    return max(size, 1.0);
}

// envelope depths at eye-relative p of the loaded cloud for group g (cache layout above)
vec4 heroLightDepths(vec3 p, int g) {
    float R = heroLightR(), h2 = 0.15 * R, h3 = 0.3 * R;
    if (g == 0) {
        // the envelope's samples in one loop the compiler keeps a loop (each inlines the whole envelope: nine written out took
        // AMD's compiler 66 KB of code against 48): q 0-2 toward the sun, 3 away from it, 4-6 up, 7-8 down, each at its distance
        // standing for its length. The bound adds int(min(PallHeroes, 0.0)), always 0 (the frame's hero count), which the
        // compiler cannot fold: with a constant bound it unrolls the loop and inlines the envelope nine times again
        vec4 s = vec4(0.0);
        for (int q = PallSun.w > 0.0 ? 0 : 4; q < 9 + int(min(PallHeroes, 0.0)); q++) {
            vec3 dir = q < 3 ? gSun : q == 3 ? -gSun : q < 7 ? vec3(0.0, 1.0, 0.0) : vec3(0.0, -1.0, 0.0);
            float at = q == 0 || q == 4 ? h3 : q == 1 || q == 5 ? 0.6 * R : q == 2 ? 1.4 * R : q == 3 ? 0.5 * R : q == 7 ? 0.4 * R : 1.2 * R;
            float len = q == 0 || q == 4 ? h3 - h2 : q == 1 ? 0.5 * R : q == 2 ? 0.9 * R : q == 5 ? 0.4 * R : q == 7 ? 0.6 * R : R;
            float v = heroSmoothSum(p + dir * at) * len;
            if (q < 3) s.x += v;
            else if (q == 3) s.w += v;
            else if (q < 7) s.y += v;
            else s.z += v;
        }
        float sun = s.x, away = s.w, up = s.y;
        if (PallSun.w > 0.0) sun += heroCapAbove(p, gSun, 2.3 * R);
        // sky from above: a high cap hides only its share of the dome, R² / (R² + H²) (est.: a disc seen from below), so the
        // sky's depth takes the cap's depth through that share, not whole (a cap 50 m wide 200 m up hides ~6 % of the sky)
        float capUp = heroCapAbove(p, vec3(0.0, 1.0, 0.0), 2.2 * R);
        if (capUp > 0.0) {
            float H = heroT(0).y - p.y, dome = R * R / (R * R + H * H);
            up += -log(1.0 - dome + dome * exp(-min(capUp, 30.0)));
        }
        return vec4(sun, up, s.z, away);
    }
    vec4 d = vec4(0.0);
    if (g == 1 && !gMatter && gSun.y > 0.05) {
        // light from below: the sunlit ground under the point, shaded by the matter between that ground and the sun (three
        // samples up the sun's ray to the cap's top), not by the column through the point: that put every point under a thick
        // cap in the ground's full shadow, a flat black underside (street view: sRGB 16 over a quarter of the frame)
        float groundY = heroGround(p.xz).x, topY = heroT(0).y + heroT(1).x;
        vec3 g0 = vec3(p.x, groundY, p.z);
        float L = max(topY - groundY, 1.0) / gSun.y;
        d.x = (heroSmoothSum(g0 + gSun * (0.17 * L)) + heroSmoothSum(g0 + gSun * (0.5 * L)) + heroSmoothSum(g0 + gSun * (0.83 * L)))
                * (L / 3.0);
    }
    // fire balls (SmokeBalls): the envelope between ball and point, two samples
    for (int i = 0; i < 4; i++) {
        float r = SmokeBalls[i].w;
        if (r <= 0.0) continue;
        if (g == 1 && i == 3 || g == 2 && i < 3) continue;
        vec3 c = SmokeBalls[i].xyz - p;
        float gapLen = max(length(c) - r, 0.0);
        float through = (heroSmoothSum(p + 0.25 * c) + heroSmoothSum(p + 0.65 * c)) * 0.5 * gapLen;
        if (i == 0) d.y = through;
        if (i == 1) d.z = through;
        if (i == 2) d.w = through;
        if (i == 3) d.x = through;
    }
    return d;
}

// node coordinates of eye-relative p in the loaded cloud's box (0 … HERO_LIGHT_N − 1 on each axis)
vec3 heroLightCell(vec3 p) {
    // a plume's cell is its last density sample's (plumeAt): every heroLit call follows plumeAt at the same point
    if (gPlume) return gPlumeCell;
    vec3 lo = heroT(10).xyz, hi = heroT(11).xyz;
    return clamp((p - lo) / max(hi - lo, vec3(1e-3)), 0.0, 1.0) * float(HERO_LIGHT_N - 1);
}

// eye-relative point of node c of the loaded cloud (heroLightCell inverted)
vec3 heroLightPoint(vec3 c) {
    if (gPlume) return plumeLightPoint(c);
    vec3 lo = heroT(10).xyz, hi = heroT(11).xyz;
    return lo + (hi - lo) * c / float(HERO_LIGHT_N - 1);
}

// envelope depths of group g at eye-relative p: the cache, trilinear (bilinear in the two nearest height layers, never across
// a layer's edge); without one (its program or target failed) none. The ray never computes them itself: heroLightDepths inlined
// in the volume ray held it at 168 AMD VGPRs (128 without), and the rays at that occupancy cost a raid 2.2× their GPU time
// (scene bench, 100 strikes inside: 54 → 25 ms)
vec4 heroLit(vec3 p, int g) {
    if (HeroLightReady < 0.5) return vec4(0.0);
    vec3 c = heroLightCell(p);
    float layer = min(floor(c.y), float(HERO_LIGHT_N - 2));
    vec2 size = vec2(textureSize(HeroLight, 0));
    vec2 block = vec2(float((gHK % HERO_PER_ROW) * HERO_LIGHT_N * HERO_LIGHT_N),
            float(((gHK / HERO_PER_ROW) * HERO_LIGHT_GROUPS + g) * HERO_LIGHT_N));
    vec2 uv = (block + vec2(layer * float(HERO_LIGHT_N) + c.x + 0.5, c.z + 0.5)) / size;
    return mix(texture(HeroLight, uv), texture(HeroLight, uv + vec2(float(HERO_LIGHT_N) / size.x, 0.0)), c.y - layer);
}

// light of the loaded cloud's matter at p with extinctions sig (cap or a matter row, stem, skirt) and sg (ground dust): light per
// path unit (rgb, already × extinction) and the extinction (w), as heroStep returns
vec4 heroShade(vec3 p, vec3 sig, float sg, float cone) {
    float st = sig.x + sig.y + sig.z + sg;
    if (st <= 1e-7) return vec4(0.0);
    // material: cap and stem soot (shares heroT(1).w, heroT(12).y of their extinction) and dust ω' by part
    float sootShare = heroT(1).w;
    if (gMatter) sootShare = heroT(9).x;
    vec3 dustW = heroT(7).rgb;
    float capSoot = sig.x * sootShare, stemSoot = sig.y * heroT(12).y, soot = capSoot + stemSoot;
    vec3 w = (soot * vec3(SMOKE_SOOT_W) + (sig.x - capSoot) * dustW + (sig.y - stemSoot + sg) * heroT(8).rgb + sig.z * heroT(9).rgb) / st;
    float g = (soot * SMOKE_SOOT_G + (st - soot) * SMOKE_DUST_G) / st;
    // depths toward lights: own billow at the point (self-shadow over a tenth of the cap), the billows' own shadow toward the
    // sun and the sky from two cap samples with their domes (a sunlit dome top is lit, the fold behind it is not; a cloud too
    // small on screen for them takes its own billow over both), the noise-free envelope beyond them from the light cache
    float R = heroLightR(), h1 = 0.05 * R, h2 = 0.15 * R;
    float own = (sig.y + sig.z + sg) * h1;
    vec4 env = heroLit(p, 0);
    float up = own + env.y, toSun = own + env.x;
    if (gHeroFine) {
        up += heroCapAt(p + vec3(0.0, h1, 0.0), cone) * h1 + heroCapAt(p + vec3(0.0, h2, 0.0), cone) * (h2 - h1);
        if (PallSun.w > 0.0) toSun += heroCapAt(p + gSun * h1, cone) * h1 + heroCapAt(p + gSun * h2, cone) * (h2 - h1);
    } else {
        up += sig.x * h2;
        toSun += sig.x * h2;
    }
    float down = own + st * h1 + env.z;
    vec3 light = vec3(0.0);
    vec4 lit = heroLit(p, 1);
    if (PallSun.w > 0.0) {
        float away = st * h1 + env.w;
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
    // light from below: the sunlit ground under the point, shaded along the sun's ray from that ground (heroLightDepths)
    float groundTau = lit.x;
    vec3 sky = HeroSky, bottom = land * exp(-min(groundTau, 30.0));
    vec3 vertical = vec3(pallDiffuse(w.r, g, up, up + down, PALL_LAND, 1.0, 0.0, 1.0, 0.0, sky.r, bottom.r, cv),
            pallDiffuse(w.g, g, up, up + down, PALL_LAND, 1.0, 0.0, 1.0, 0.0, sky.g, bottom.g, cv),
            pallDiffuse(w.b, g, up, up + down, PALL_LAND, 1.0, 0.0, 1.0, 0.0, sky.b, bottom.b, cv));
    light += max(vertical, vec3(0.0));
    // frame fireballs and crater flames (SmokeBalls): illuminance L·R²/d² through the hero's envelope between ball and point
    // (two samples), single scattering with the phase, under the effects layer's law (fx.vsh balls): no light beyond
    // HERO_BALL_REACH radii (no shadows of the world), and no brighter than on-screen fire. Without them the crater fire
    // ~80 m below lit the whole night cap flat orange (R/B 24)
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
        float through = lit.y;
        if (i == 1) through = lit.z;
        if (i == 2) through = lit.w;
        if (i == 3) through = heroLit(p, 2).x;
        light += l * (0.25 * hg(g, dot(gDir, c / max(d, 1e-3))) * exp(-min(through, 30.0)));
    }
    return vec4(st * w * light, st);
}

// hero sample at eye-relative p: extinction with billows (w) and light per path unit (rgb), as smokeStep returns
// the loaded volume's extinction with billows at eye-relative p: cap or a matter row, stem, skirt (xyz) and ground dust (sg)
vec3 heroSig(vec3 p, float cone, out float sg) {
    vec3 sig;
    {
        float seed = heroT(6).w * 17.0;
        sig = vec3(0.0);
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
        // the low parts' billows ride over the ground under them as their dust does
        vec2 gy = vec2(0.0);
        if (!gMatter) gy = heroLowGround(p);
        if (!gMatter && heroT(6).y > 0.0) {
            float k = heroSkirtD(p, gy);
            if (k < 1.0) {
                vec3 c = (p - vec3(heroT(5).x, gy.x, heroT(5).z)) / max(2.0 * heroT(6).x, 1.0) * 0.5 + vec3(0.77, 0.19, 0.43) + seed;
                float n = texture(PallNoise, c).b;
                sig.z = heroT(6).y * heroErode(1.0 - k * k, n, 0.5) / 0.75;
            }
        }
        // wave-lifted ground dust: thin, eroded by its own noise riding with it, surface dust albedo (the stem's)
        sg = 0.0;
        if (!gMatter && heroT(14).y > 0.0) {
            float k = heroGroundD(p, gy);
            if (k < 1.0) {
                vec3 c = (p - vec3(heroT(13).x, gy.x, heroT(13).z)) / max(2.0 * heroT(14).x, 1.0) * 0.5 + vec3(0.29, 0.83, 0.57) + seed;
                float n = texture(PallNoise, c).g;
                sg = heroT(14).y * heroErode(1.0 - k * k, n, 0.5) / 0.75;
            }
        }
    }
    return sig;
}

vec4 heroStep(vec3 p, float cone) {
    // a crossing past the pixel's samples (gCrowd): its deepest part's noise-free matter, lit as any sample (one call of the
    // light: a second inlined copy took the general ray's AMD compiler memory past its budget)
    vec3 sig = gCrowdSig;
    float sg = gCrowdSg;
    if (!gCrowd) {
        // the billowed matter in outdoor air (heroOpen)
        sig = heroSig(p, cone, sg);
        float open = heroOpen(p);
        sig *= open;
        sg *= open;
    }
    if (gReuse && gHaveS) return vec4(gLastS * (sig.x + sig.y + sig.z + sg), sig.x + sig.y + sig.z + sg);
    vec4 r = heroShade(p, sig, sg, cone);
    if (r.w > 1e-7) {
        gLastS = r.rgb / r.w;
        gHaveS = true;
    }
    return r;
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
    gHaveS = false;
    int parity = int(jitter * 3.0);
    for (int i = 0; i < HERO_STEPS; i++) {
        if (samples >= steps || t >= tb || tr < 0.01) break;
        used += 1;
        vec3 p = dir * t;
        float gap = 0.0;
        if (!gCrowd) gap = heroGap(p);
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
        if (gCrowd) ts = gChAt;
        // the light rate by what lies in front of the sample (this pixel's crossings before, this one's matter so far)
        float front = gHeroTr * tr;
        int rate = 1;
        if (front < HERO_LIGHT_HALF) rate = 2;
        if (front < HERO_LIGHT_THIRD) rate = 3;
        gReuse = !gCrowd && (samples + parity) % rate != 0;
        vec4 r = heroStep(dir * ts, ts * gPixel);
        float ds = cell;
        // the crowd's one sample stands for the whole noise-free chord
        if (gCrowd && r.w > 1e-7) ds = gChTau / r.w;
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
    // the slot's share
    float wgt = heroT(7).w;
    return vec4(light * wgt, 1.0 - wgt * (1.0 - tr));
}

// a crossing past the pixel's samples (gCrowd): the loaded cloud's noise-free depth along the ray (heroChord) in one sample at its
// deepest part's depth-weighted place, lit by that part's matter there without billow light samples
void heroCrowd(vec3 dir) {
    gChAt = max(gChAt, 0.0);
    // the noise-free chord in outdoor air at its deepest place (heroOpen)
    float open = heroOpen(dir * gChAt);
    gChTau *= open;
    float d = max(gChSig, 1e-4) * open;
    gCrowdSig = vec3(0.0);
    gCrowdSg = 0.0;
    if (gChKind < 0.5) gCrowdSig.x = d;
    else if (gChKind < 1.5) gCrowdSig.y = d;
    else if (gChKind < 2.5) gCrowdSig.z = d;
    else gCrowdSg = d;
    gCrowd = true;
    gHeroFine = false;
}

// the ray's crossing at tile list pool entry e: its parts' span on the ray and its number (x, y, k; y <= x: none), loaded
// (heroLoad). heroSetup marches these; heroCuts takes their entries
vec3 heroCrossing(int e, int n, vec3 dir, float scene) {
    int k = heroListEntry(Sampler7, e);
    if (k < 0 || k >= n) return vec3(1.0, 0.0, -1.0);
    // the box before the rest of the cloud (a raid tile lists a few hundred; a ray crosses some)
    ivec2 at = ivec2((k % HERO_PER_ROW) * HERO_TEXELS, HERO_ROW + k / HERO_PER_ROW);
    vec2 sp = pallBox(dir, texelFetch(Sampler7, at + ivec2(10, 0), 0).xyz, texelFetch(Sampler7, at + ivec2(11, 0), 0).xyz);
    sp.x = max(sp.x, 0.0);
    sp.y = min(sp.y, scene);
    if (sp.y <= sp.x) return vec3(1.0, 0.0, -1.0);
    heroLoad(k);
    if (heroT(7).w <= 0.0 || heroT(11).w <= 0.0) return vec3(1.0, 0.0, -1.0);
    // the parts' span on the ray (a ray through the box beside them takes nothing)
    heroChord(dir, sp.x, sp.y);
    if (gChOut <= gChIn) return vec3(1.0, 0.0, -1.0);
    return vec3(gChIn, gChOut, float(k));
}

// pool entry e of the grid's lists: (the volume's number, −1 none; its first slice; its last slice)
ivec3 heroGridEntry(int e) {
    vec4 v = texelFetch(Sampler7, ivec2((e / 4) % 256, GRID_ROW + e / 1024), 0);
    int x = int(dot(v, vec4(equal(ivec4(e % 4), ivec4(0, 1, 2, 3)))) + 0.5);
    return ivec3((x & 1023) - 1, (x >> 10) & 63, x >> 16);
}

#ifdef PALL_HERO_ONLY
// The screen grid (HeroTiles: every volume but the near few, PallPass: the near volume's froxels, fx_hero_froxel) read along this
// pixel's ray in depth order with the near volumes: before each crossing the grid's matter between the last point taken and the
// crossing's entry, after the last the rest to the world. Its sums (froxelNear: light and the share still seen from the eye to a
// depth) give a stretch's own light and transmittance as differences, so the grid and the ray's volumes composite front to back
// as one medium (transmittances multiply in any order; a stretch's light is what it adds over what lay in front of it). The grid's
// light holds its own air (fx_pall_froxel_sum: airlight in place of the matter behind haze), as linear light like the volumes'
// (HeroGrid on Sampler10, HeroGridF its slicing as PallFroxel, HeroGridOn 0: no grid this frame)
vec4 gGridSeen = vec4(0.0, 0.0, 0.0, 1.0);
float gGridT = 0.0;
// the near crossings' entries on this pixel's ray (heroCarve's heroCuts: heroSetup's crossings, each entered past the last), the
// first GRID_CUTS (1e30 past the last): they cut the ray into the stretches heroGridTo reads, the last from the fourth on
vec4 gCutA = vec4(1e30);
// every grid crossing the walk saw: its own depth at this pixel in each stretch by its span's share (gOwnA the first four, gOwnRestM
// from the last cut on): each keeps its side of every near volume, exactly
vec4 gOwnA = vec4(0.0);
// where the walk stopped: the cells' blur past the stop bin's start of what it saw in that bin and the one before, a stretch
// (gBinA, gBinRest), and of what it saw in the bins before those, as moments (heroMoments)
vec4 gBinA = vec4(0.0);
float gBinRest = 0.0;
vec3 gPastBefore = vec3(0.0);
// the walk's own depth from the last cut on, as moments: the stretches past the last cut take it by their share of them
vec3 gOwnRestM = vec3(0.0);
// the stretch heroGridTo reads next
int gStretch = 0;
bool gCarveOn = false;
// the view depth from which the carve's walk saw no more (it stopped at a bound in the depth bin beginning there; 1e30: it saw
// every crossing): past it the cells' depth stays, less what the walk saw there
float gStopZ = 1e30;
// the grid on this pixel's whole ray (heroCarve): its light per opacity is the colour of a stretch the cells barely hold
vec4 gGridAll = vec4(0.0, 0.0, 0.0, 1.0);

// matter of depth d spread evenly over the ray's span [a, b] added to moments m (depth, its first and second moments in ray
// distance): many crossings in three numbers
vec3 heroMoments(vec3 m, float d, float a, float b) {
    float c = 0.5 * (a + b), h = b - a;
    return m + d * vec3(1.0, c, c * c + h * h / 12.0);
}

// share of the matter in moments m between ray distances from and t, taken as even over the span of the same mean and spread (a
// lone crossing's own span)
float heroMomentShare(vec3 m, float from, float t) {
    if (m.x <= 1e-6) return 0.0;
    float mean = m.y / m.x, reach = sqrt(3.0 * max(m.z / m.x - mean * mean, 0.0)) + 0.5;
    return clamp((t - mean + reach) / (2.0 * reach), 0.0, 1.0) - clamp((from - mean + reach) / (2.0 * reach), 0.0, 1.0);
}

// shares of the span [a, b] in the first GRID_CUTS stretches (before each cut), and from the last cut on (heroCutRest)
vec4 heroCutShares(float a, float b) {
    vec4 lo = vec4(0.0, gCutA.xyz), len = vec4(max(b - a, 1e-3));
    return max(min(vec4(b), gCutA) - max(vec4(a), lo), vec4(0.0)) / len;
}

float heroCutRest(float a, float b) {
    return max(b - max(a, gCutA.w), 0.0) / max(b - a, 1e-3);
}

void heroGridTo(vec3 dir, float t) {
    if (HeroGridOn < 0.5 || t <= gGridT) return;
    float from = gGridT;
    gGridT = t;
    int k = gStretch;
    gStretch += 1;
    float before = gGridSeen.a;
    if (before < 1e-4) return;
    // this pixel's full-frame place (as the main's) and depth: recomputed here, not held through the crossings' march
    vec2 low = floor(gl_FragCoord.xy) * PallInterleave.x + PallInterleave.yz + 0.5;
    vec2 pixel = floor((floor(low) + 0.5) * PallFrame.z) + 0.5;
    float axis = max(dot(dir, PallForward), 1e-3);
    vec4 g = froxelNear(HeroGrid, HeroGridF, pixel, min(t * axis, HeroGridF.z));
    vec3 light = max(g.rgb - gGridSeen.rgb, vec3(0.0)) / before;
    float seen = clamp(g.a / before, 0.0, 1.0);
    if (gCarveOn) {
        // every crossing the walk saw takes its own depth at this pixel in this stretch (the stretches past the last cut share what
        // lies there by its moments); the cells' blur of them is not drawn (a silhouette's edge stays clear, no halo)
        vec4 mask = vec4(equal(ivec4(k), ivec4(0, 1, 2, 3)));
        float rest = 1.0, ownHere = dot(gOwnA, mask), binHere = dot(gBinA, mask);
        if (k >= GRID_CUTS) {
            // by the own depth's moments (the cells' layout drew none where they held nothing, a volume new to the grid)
            rest = heroMomentShare(gOwnRestM, from, t);
            ownHere = gOwnRestM.x;
            binHere = gBinRest;
        }
        float depth = ownHere * rest;
        // past where the walk stopped, the cells' depth less their blur of what it saw there (the crossings it did not see)
        float cut = clamp(gStopZ / axis, from, t);
        if (cut < t) {
            float pastSeen = seen;
            if (cut > from) pastSeen = clamp(g.a / max(froxelNear(HeroGrid, HeroGridF, pixel, min(cut * axis, HeroGridF.z)).a, 1e-6), 0.0, 1.0);
            float blur = binHere * rest + gPastBefore.x * heroMomentShare(gPastBefore, cut, t);
            depth += max(-log(max(pastSeen, 1e-6)) - blur, 0.0);
        }
        float carved = exp(-min(depth, 30.0)), op = 1.0 - seen;
        // the stretch's light per opacity (its colour) with the carved opacity. A stretch the cells barely hold (a crossing's
        // billows past the cells' blur, converging or subsampled cells) has no colour of its own: a ratio of half-float
        // differences, it ran to 1e5 and, capped, drew pale outlines along silhouettes; there it takes the colour of the grid on
        // the whole ray
        vec3 colour = mix(gGridAll.rgb / max(1.0 - gGridAll.a, 1e-3), light / max(op, 1e-5), clamp(op / GRID_COLOURED, 0.0, 1.0));
        light = colour * (1.0 - carved);
        seen = carved;
    }
    gHeroLight += gHeroTr * light;
    gHeroTr *= seen;
    gGridSeen = g;
}

// a grid volume's billowed matter on this pixel's ray over its parts' span [a, b]: places stratified at the pixel's jitter (the
// ray's history averages them, as it does a crowd crossing's two samples), three, or for a matter row one a noise cell of its
// billows along the span (matterAt: a cell is the row's size, its tile four cells of 4·size), at most HERO_CARVE_MOST. Three
// places over a span several cells deep leave each pixel the billows three planes cut, and the history averages them into a
// flat grey slab with straight edges. A fire plume keeps three: its chord runs along its path, hundreds of metres, and would
// always take the most in every crater fire of a raid
const int HERO_CARVE_MOST = 12;
// heroCarveHere's mean billowed extinction of the low parts alone (skirt and ground dust), 1/block
float gCarveLow = 0.0;

float heroCarveHere(vec3 dir, float a, float b) {
    float sum = 0.0, low = 0.0, sg;
    int n = 3;
    if (gMatter && !gPlume) n = int(clamp(ceil((b - a) / max(heroT(9).y, 1.0)), 3.0, float(HERO_CARVE_MOST)));
    for (int q = 0; q < HERO_CARVE_MOST + int(min(PallHeroes, 0.0)); q++) {
        if (q >= n) break;
        float tq = mix(a, b, (float(q) + gJitter) / float(n));
        vec3 sq = heroSig(dir * tq, tq * gPixel, sg);
        // the billowed matter in outdoor air (heroOpen)
        float open = heroOpen(dir * tq);
        sum += (sq.x + sq.y + sq.z + sg) * open;
        low += (sq.z + sg) * open;
    }
    gCarveLow = low / float(n);
    return sum / float(n);
}

// The near crossings' entries on this pixel's ray, as heroSetup will reach them (the same crossings, heroCrossing, in the same
// order; an entry not past the last one reads no stretch of its own): the first GRID_CUTS cut the ray into the stretches the grid is
// read in. The ray's tile lists hold only the near few, so this costs a few box tests
void heroCuts(vec3 dir, float scene, vec2 ndc) {
    gCutA = vec4(1e30);
    int n = int(PallHeroes + 0.5);
    if (n <= 0) return;
    ivec2 tile = clamp(ivec2(floor((ndc * 0.5 + 0.5) * vec2(HERO_TILES_X, HERO_TILES_Y))), ivec2(0), ivec2(HERO_TILES_X - 1, HERO_TILES_Y - 1));
    int tileAt = tile.y * HERO_TILES_X + tile.x;
    vec4 head = texelFetch(Sampler7, ivec2(tileAt % 256, HERO_LIST_ROW + tileAt / 256), 0);
    int first = int(head.x + 0.5), count = int(head.y + 0.5), cuts = 0;
    float last = 0.0;
    for (int j = 0; j < count; j++) {
        if (cuts >= GRID_CUTS) break;
        vec3 c = heroCrossing(HERO_POOL * 4 + first + j, n, dir, scene);
        if (c.y <= c.x) continue;
        float t = c.x;
        if (t > last && cuts < GRID_CUTS) {
            if (cuts == 0) gCutA.x = t;
            if (cuts == 1) gCutA.y = t;
            if (cuts == 2) gCutA.z = t;
            if (cuts == 3) gCutA.w = t;
            cuts += 1;
        }
        last = max(last, t);
    }
}

// The grid's detail at this pixel. The cells hold each volume's matter averaged over a cell: blurred past its silhouette (a halo of
// thin matter, drawn as airlight far off) and its billows smoothed. The pixel's tile lists its grid volumes (each with the slices
// its boxes reach there), walked front to back: every crossing it sees takes its own depth at this pixel (its billows; thin matter
// its smooth envelope) in place of the cells' blur of it, so silhouettes and billows are their own, as the ray draws them; the cells
// are not drawn where the walk saw every crossing (a crossing whose billows miss the ray, a silhouette's edge, adds nothing: kept as
// the cells hold it, it drew a halo on 43-55 % of every grid cloud's envelope disc). Each crossing's depth goes into the stretches
// between the near crossings by its span's share (heroCuts), so it keeps its side of every near volume (four review rounds found
// rays where a bounded summary of the crossings, records, a shared gain, a weighted place, moments, put a cloud's halo or matter on
// the wrong side of a near one). One list walk a pixel, bounded (GRID_CARVE_READS entries, GRID_CARVE boxes, GRID_ENVELOPED
// crossings with envelope): where a bound stops it, the cells' depth from the depth bin it stopped in stays, less their blur of
// every crossing it saw there (a cloud's margin from the bin before running past the stop kept its halo)
// presentation: the optical depth of the crossing the eye stands in, its billowed depth moved to its noise-free envelope's by the
// dust at the eye (extinction eyeSigma per m), 1 - exp(-eyeSigma·HERO_EYE_SMOOTH); outside a cloud (eyeSigma 0) the billows stay.
// Each part by the eye's own dust of that part: the low parts (skirt and ground dust) by the low dust at the eye, the cap and stem
// by theirs. An eye in a wide ground layer or skirt leaves the cap past it its billows; smoothing the whole crossing by any dust at
// the eye filled the billows' gaps (a cruise missile's cap from 50-90 m inside its torn turf's soil drew a smooth dome with a hard
// rim at 3-10 s, with or without an empty stretch between the layer and the cap).
// From inside, the billows within sight are a few mean free paths of one fog; three billowed places over its 100-200 m span gave
// every pixel its own depth, a grey speckle, and the history's mean of their transmittances drew the dust see-through (Jensen:
// mean of exp(-τ) above exp(-mean τ)): six bunker-busters at one spot, eye 2 m up, high-pass 8.4 of 255 with history, 12.8
// without, against 1.3 for the cells alone (ShaderSourceTest.theEyesOwnCloudIsAFogNotSpeckle)
float heroEyeDepth(float billowed, float smoothDepth, float eyeSigma) {
    return mix(billowed, smoothDepth, 1.0 - exp(-eyeSigma * HERO_EYE_SMOOTH));
}

void heroCarve(vec3 dir, float scene, float axis, vec2 ndc) {
    if (HeroGridOn < 0.5 || (int(PallRayDiag + 0.5) & 65536) != 0) return;
    ivec2 tile = clamp(ivec2(floor((ndc * 0.5 + 0.5) * vec2(GRID_TX, GRID_TY))), ivec2(0), ivec2(GRID_TX - 1, GRID_TY - 1));
    int n = int(PallHeroes + 0.5);
    // the slice of the world behind the pixel: a volume whose boxes here begin past it is hidden
    float far = min(scene * axis, HeroGridF.z), firstZ = froxelBoundary(HeroGridF, 1.0);
    int last = far < firstZ ? 0 : min(int(floor(log(far / HeroGridF.y) / froxelGrowth(HeroGridF))), PALL_FROXEL_SLICES - 1);
    // nothing of the grid on this ray: no carve. A grid letting more than GRID_CLEAR through is not carved either: its blur is under
    // a hundredth of opacity, and its colour (light over 1 - a, a in half floats near 1) is noise. A ray the cells hold opaque is
    // carved like any other: the cells spread each cloud's matter over its cell and fill the gaps between a raid's billows and
    // columns, so left to them a young raid's base and flanks drew as one smooth dark mass with a flat bottom
    vec2 low = floor(gl_FragCoord.xy) * PallInterleave.x + PallInterleave.yz + 0.5;
    vec2 pixel = floor((floor(low) + 0.5) * PallFrame.z) + 0.5;
    gGridAll = froxelNear(HeroGrid, HeroGridF, pixel, far);
    float seenAll = gGridAll.a;
    if (seenAll > GRID_CLEAR) return;
    heroCuts(dir, scene, ndc);
    int taken = 0, enveloped = 0, reads = 0, perBin = PALL_FROXEL_SLICES / GRID_BINS;
    bool stopped = false;
    // the cells' blur of the crossings seen: past the current bin's start by stretch (its own and the previous bin's carried
    // over), the current bin's past the next one's start by stretch (carried), and past the start of the one after as moments
    // (blurBefore: the bins before the current one; a cloud's span reaches at most a bin or two on)
    vec3 blurBefore = vec3(0.0), blurMoments = vec3(0.0);
    vec4 blurBin = vec4(0.0), carryA = vec4(0.0);
    float blurBinRest = 0.0, carryRest = 0.0;
    // the tile's clusters front to back, to the world's slice; a volume is taken in the bin its boxes begin in (it is listed in
    // every bin they reach)
    for (int bin = 0; bin <= last / perBin; bin++) {
    if (stopped) break;
    blurBefore += blurMoments;
    blurMoments = vec3(0.0);
    blurBin = carryA;
    blurBinRest = carryRest;
    carryA = vec4(0.0);
    carryRest = 0.0;
    float next = froxelBoundary(HeroGridF, float((bin + 1) * perBin)) / axis, after = froxelBoundary(HeroGridF, float((bin + 2) * perBin)) / axis;
    int c = (bin * GRID_TY + tile.y) * GRID_TX + tile.x;
    vec4 head = texelFetch(Sampler7, ivec2(c % 256, GRID_ROW + c / 256), 0);
    // from the first entry whose boxes begin in this bin (HeroTiles.gridLists lists the ones begun in an earlier bin first)
    int first = int(head.x + 0.5), count = int(head.y + 0.5);
    for (int i = int(head.z + 0.5); i < count; i++) {
        // a bounded cost a pixel: GRID_CARVE_READS entries, GRID_CARVE volumes whose bounds it crosses (stopped there)
        if (reads >= GRID_CARVE_READS || taken >= GRID_CARVE) {
            stopped = true;
            break;
        }
        reads += 1;
        ivec3 en = heroGridEntry(GRID_POOL * 4 + first + i);
        int e = en.x;
        if (e < 0 || e >= n || en.y > last || en.y / perBin != bin) continue;
        ivec2 at = ivec2((e % HERO_PER_ROW) * HERO_TEXELS, HERO_ROW + e / HERO_PER_ROW);
        vec2 sp = pallBox(dir, texelFetch(Sampler7, at + ivec2(10, 0), 0).xyz, texelFetch(Sampler7, at + ivec2(11, 0), 0).xyz);
        sp = vec2(max(sp.x, 0.0), min(sp.y, scene));
        if (sp.y <= sp.x) continue;
        heroLoad(e);
        if (heroT(7).w <= 0.0) continue;
        taken += 1;
        heroChord(dir, sp.x, sp.y);
        if (gChOut <= gChIn) continue;
        // a crossing whose low parts (skirt, ground dust) and cap are parted by an empty stretch (gChGap) is carved as two, each with
        // its own samples: one crossing from an eye in a wide ground layer to the cap past it gave the cap a sample or two, whose
        // history converged on its envelope (a smooth dark dome with a hard rim under a cruise missile's cap from 50 m at 3-10 s; the
        // all-ray reference and the cells alone drew billows)
        vec2 gap = gChGap;
        float a0 = gChIn, b0 = gChOut;
        bool counted = false;
        for (int part = 0; part < 2 + int(min(PallHeroes, 0.0)); part++) {
        if (part == 1 && gap.y <= gap.x) break;
        float a = a0, b = b0, env = 0.0;
        if (gap.y > gap.x) {
            if (part == 0) b = gap.x;
            else a = gap.y;
        }
        // its noise-free envelope (to the billows' reach) on this ray first, three places: none, and it is not the one (a ray beside
        // a raid's smoke crosses dozens of bounds; the billowed samples are the carve's cost)
        gReach = true;
        // and a fourth at the eye where the eye stands within its parts' span (its noise-free extinction there; one loop: a second
        // inlined envelope took fx_pall_hero's code past its AMD budget)
        // (the low parts' share of each: heroSmooth's third part is skirt and ground dust)
        float atEye = 0.0, atEyeLow = 0.0, envLow = 0.0;
        int places = a > 0.0 ? 3 : 4;
        for (int q = 0; q < places + int(min(PallHeroes, 0.0)); q++) {
            float tq = q == 3 ? 0.0 : mix(a, b, (float(q) + 0.5) / 3.0);
            // the envelope as the eye sees it: in outdoor air (heroOpen, as heroSmoothSeen)
            vec3 s3 = heroSmooth(dir * tq) * heroOpen(dir * tq);
            float sq = s3.x + s3.y + s3.z;
            if (q == 3) {
                atEye = sq;
                atEyeLow = s3.z;
            } else {
                env += sq;
                envLow += s3.z;
            }
        }
        gReach = false;
        float wgt = heroT(7).w, smoothDepth = wgt * env * (b - a) / 3.0;
        if (smoothDepth <= GRID_TRACE) continue;
        // matter too thin to carve (an old raid's spread haze) is its smooth envelope's depth (smooth matter has no billows to
        // sample); a crossing with more envelope its billows' depth here (none at a silhouette's edge or a gap between billows),
        // within GRID_ENVELOPED such crossings (their billows are the carve's cost: stopped there)
        float own = smoothDepth;
        if (smoothDepth > GRID_VISIBLE) {
            // a crossing carved as two parts counts once against GRID_ENVELOPED
            if (part == 0 || !counted) {
                if (enveloped >= GRID_ENVELOPED) {
                    stopped = true;
                    break;
                }
                enveloped += 1;
                counted = true;
            }
            float billowed = wgt * heroCarveHere(dir, a, b) * (b - a), billowedLow = wgt * gCarveLow * (b - a);
            float smoothLow = wgt * envLow * (b - a) / 3.0;
            own = heroEyeDepth(billowedLow, smoothLow, wgt * atEyeLow)
                + heroEyeDepth(billowed - billowedLow, smoothDepth - smoothLow, wgt * (atEye - atEyeLow));
        }
        // its own depth into the stretches between the near crossings, the cells' blur of it (its envelope's) alike
        vec4 s = heroCutShares(a, b);
        float r = heroCutRest(a, b);
        gOwnA += own * s;
        if (r > 0.0) gOwnRestM = heroMoments(gOwnRestM, own * r, max(a, gCutA.w), b);
        blurBin += smoothDepth * s;
        blurBinRest += smoothDepth * r;
        float lo = max(a, next), hi = min(b, after);
        if (hi > lo) {
            float w = smoothDepth * (hi - lo) / max(b - a, 1e-3);
            carryA += w * heroCutShares(lo, hi);
            carryRest += w * heroCutRest(lo, hi);
        }
        if (b > after) blurMoments = heroMoments(blurMoments, smoothDepth * (b - after) / max(b - a, 1e-3), max(a, after), b);
        }
        if (stopped) break;
    }
    if (stopped) gStopZ = bin == 0 ? 0.0 : froxelBoundary(HeroGridF, float(bin * perBin));
    }
    gCarveOn = true;
    if (!stopped) {
        gStopZ = 1e30;
        return;
    }
    // the blur past the stop of what the walk saw: the stop bin's and the previous bin's carried by stretch, the moments of the bins
    // before those truncated at the stop
    gBinA = blurBin;
    gBinRest = blurBinRest;
    float cut = gStopZ / axis;
    if (blurBefore.x > 1e-6) {
        float mean = blurBefore.y / blurBefore.x, reach = sqrt(3.0 * max(blurBefore.z / blurBefore.x - mean * mean, 0.0)) + 0.5;
        if (mean + reach > cut) gPastBefore = heroMoments(vec3(0.0), blurBefore.x * heroMomentShare(blurBefore, cut, mean + reach),
                max(mean - reach, cut), mean + reach);
    }
}
#endif

#ifdef PALL_HERO_GRID

// One cell of the screen grid (fx_hero_froxel): the grid volumes of its cluster (its screen tile and the depth bin of slice k) on
// the cell's ray between t0 and t1: extinction and light per unit length
// along the ray (rgb: light per path unit × extinction, as heroStep; a: extinction), the cell's mean. Each volume within its parts'
// span inside the cell (heroChord): a matter row its Gaussian law over the span exactly, lit at its deepest place; a cloud or a
// plume its noise-free envelope at GRID_ENVELOPE jittered places over the span (its depth here) and the billows at the densest of
// them (thin plumes in deep slices: the span, not the slice, is sampled, so a slice 130 m deep at 1 km holds a 10 m plume whole
// every frame, no hit or miss; Hillaire 2015 integrates each froxel's depth analytically for the same reason). Billows finer than
// the cell average out over frames (the cone: the cell's width), the light from the volumes' cache (heroLit)
vec4 heroGridCell(vec3 dir, float t0, float t1, float jitter, vec2 ndc, int k) {
    ivec2 tile = clamp(ivec2(floor((ndc * 0.5 + 0.5) * vec2(GRID_TX, GRID_TY))), ivec2(0), ivec2(GRID_TX - 1, GRID_TY - 1));
    int c = ((k / (PALL_FROXEL_SLICES / GRID_BINS)) * GRID_TY + tile.y) * GRID_TX + tile.x;
    vec4 head = texelFetch(Sampler7, ivec2(c % 256, GRID_ROW + c / 256), 0);
    int first = int(head.x + 0.5), count = int(head.y + 0.5), n = int(PallHeroes + 0.5);
    vec4 sum = vec4(0.0);
    gHeroFine = false;
    gReuse = false;
    // a bounded cost a cell, whatever the length of its cluster's list: the nearest GRID_WALK entries whole, and GRID_MOST of the
    // rest, evenly spaced at the cell's jitter, each weighed by the rest's length over GRID_MOST (an unbiased estimate of their sum
    // the cells' blend averages over frames). A cell overhead in a raid lies in a cluster of a hundred fire plumes and more:
    // walking all of it cost 8-17 ms of cells, a hard cap on volumes left the canopy out
    int walk = min(count, GRID_WALK), samples = min(count - walk, GRID_MOST);
    float stride = float(count - walk) / float(max(samples, 1));
    for (int q = 0; q < walk + samples; q++) {
        int i = q;
        float weight = 1.0;
        if (q >= walk) {
            i = min(walk + int((float(q - walk) + fract(jitter + 0.618034 * float(q))) * stride), count - 1);
            weight = stride;
        }
        ivec3 en = heroGridEntry(GRID_POOL * 4 + first + i);
        int e = en.x;
        // outside the slices its boxes reach over this tile: nothing here
        if (e < 0 || e >= n || k < en.y || k > en.z) continue;
        ivec2 at = ivec2((e % HERO_PER_ROW) * HERO_TEXELS, HERO_ROW + e / HERO_PER_ROW);
        vec2 sp = pallBox(dir, texelFetch(Sampler7, at + ivec2(10, 0), 0).xyz, texelFetch(Sampler7, at + ivec2(11, 0), 0).xyz);
        sp = vec2(max(sp.x, t0), min(sp.y, t1));
        if (sp.y <= sp.x) continue;
        heroLoad(e);
        float wgt = heroT(7).w * weight;
        if (wgt <= 0.0) continue;
        heroChord(dir, sp.x, sp.y);
        if (gChOut <= gChIn) continue;
        float tau;
        vec4 r;
        gCrowd = false;
        if (gMatter && !gPlume) {
            // a matter row: its noise-free law over the span, lit once at its deepest place (heroCrowd, as past a pixel's samples)
            if (gChTau <= 1e-6) continue;
            heroCrowd(dir);
            r = heroStep(dir * gChAt, gChAt * gPixel);
            tau = gChTau;
            gCrowd = false;
        } else {
            // the noise-free envelope at GRID_ENVELOPE places over the span (jittered): its depth here, and the billowed sample at
            // the densest of them times the envelope's depth over its envelope there (a control variate: the span's bounds are
            // padded by the billows' reach and the parts' shapes, so one billowed sample over the span was empty most frames)
            float len = gChOut - gChIn, best = 0.0, at = 0.5 * (gChIn + gChOut), env = 0.0;
            gReach = true;
            for (int q = 0; q < GRID_ENVELOPE + int(min(PallHeroes, 0.0)); q++) {
                float tq = gChIn + len * (float(q) + jitter) / float(GRID_ENVELOPE), sq = heroSmoothSeen(dir * tq);
                env += sq;
                if (sq > best) {
                    best = sq;
                    at = tq;
                }
            }
            gReach = false;
            if (best <= 0.0) continue;
            float tauEnv = env * len / float(GRID_ENVELOPE);
            // a cloud large on screen lights its billows (their own shadow toward the sun and the sky, as the ray does past
            // HERO_FINE_PX pixels; gPixel here is a cell, PallFroxel.x pixels wide)
            gHeroFine = !gMatter && max(heroT(0).w, heroT(13).w) > HERO_FINE_PX * max(at, 1.0) * gPixel / max(PallFroxel.x, 1.0);
            r = heroStep(dir * at, at * gPixel);
            gHeroFine = false;
            tau = tauEnv * r.w / best;
        }
        if (r.w <= 1e-7 || tau <= 0.0) continue;
        sum += wgt * vec4(r.rgb / r.w, 1.0) * tau;
    }
    return sum / max(t1 - t0, 1e-3);
}
#endif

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
    int used = 0, budget = int(PallHeroBudget + 0.5), most = clamp(int(PallFrame.y + 0.5) * HERO_STEPS / 48, HERO_STEPS_MIN, HERO_STEPS);
#ifdef PALL_HERO_ONLY
    // one pass more than the list: the screen grid behind the last crossing, to the world. heroGridTo is read at this one place
    // (inlined in the loop and again after it, the volumes' ray took 256 AMD VGPRs, at one place 242)
    int passes = count + 1;
#else
    int passes = count;
#endif
    for (int j = 0; j < passes; j++) {
        if (gHeroTr < 0.01) return;
        vec3 c = vec3(scene, scene, -1.0);
        if (j < count) {
            c = heroCrossing(HERO_POOL * 4 + first + j, n, dir, scene);
            if (c.y <= c.x) continue;
        }
        int k = int(c.z);
        vec2 sp = c.xy;
#ifdef PALL_HERO_ONLY
        // the screen grid's matter in front of this crossing first (the last pass: to the world)
        heroGridTo(dir, sp.x);
        if (gHeroTr < 0.01 || j == count) return;
#endif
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
        // each crossing takes two thirds of what is left of the pixel's budget, within its bounds: the nearest cloud most (a lone
        // cloud its rung's steps), and only the ray's own crossings in front decide (counting the tile's list stepped whole tiles
        // when a cloud entered or left it: raid pops)
        int steps = clamp((budget - used) * 2 / 3, lo, hi);
        // past the pixel's budget (the crowd behind the nearest crossings: a peak tile lists ~230) every crossing takes a bounded
        // cost: its matter whole
        gCrowd = false;
        bool strat = gMatter;
        if (used >= budget) {
            if (gMatter && gChTau >= 0.0) {
                // a matter row past the pixel's samples: its noise-free Gaussian law along the ray, lit once
                if (gChTau <= 1e-5) continue;
                heroCrowd(dir);
                steps = 1;
            } else {
                // a cloud past them: two stratified samples over its parts' span, lit by the light cache alone (its billows
                // are the cloud's look: a noise-free chord drew the caps as smooth hard-edged balloons)
                steps = 2;
                gHeroFine = false;
            }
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
