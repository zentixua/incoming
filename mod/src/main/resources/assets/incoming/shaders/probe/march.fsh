#version 430
// Smoke matter probe P2: one half-resolution march over the world bricks (smoke-options section 2). The step grows with the
// distance (0.04 d, to 0.09 d from 50 m; never under the pixel's footprint; at most two cells of the matter it is in, a step
// entering finer matter is taken again at that size), the read level is the one whose cell is
// nearest the pixel's footprint, dithered between neighbours by blue noise; where that level holds no brick the
// read goes coarser (the matter there is coarser), the eye never sets where matter is. Detail: four octaves of the brick
// noise anchored to the matter's noise cell c = sigma/8 (periods 32 c, 16 c, 4 c, c; octaves finer than the footprint fade to their
// mean; one packed fetch), riding with the wind's closed-form drift in two phases picked per sample; the erosion carves by
// the matter's own profile (its puffs' density over their peaks, from the atlas) and its factor keeps the sample's
// transmittance over its path (BrickNoise.factor). Light: the young cloud's law (probeLight) with the smooth matter's
// depths toward and away from the sun and up and down read from the light sweeps (sweep.csh) past the near path, and the
// sample's own billowed matter over that path (their own shadow: an eroded edge lights, a kept core shades). The air
// between the eye and the matter, display values out, as the young cloud's.
#include common
#include bricks
layout(std430, binding = 6) readonly buffer BrickMeta { vec4 brickMeta[]; };   // 2 a brick: drift (m/s) and finest level; dust albedo
uniform sampler2D Depth;      // world distance along the view axis, m (sky 1e9)
uniform sampler3D Atlas;      // RGBA16F: soot ext, dust ext, ext x scale, ext x profile (1/m)
uniform sampler3D Noise;      // RGBA8 brick noise (BrickNoise): wavelengths 128, 64, 16, 4 texels, tiling 128
uniform sampler3D Keep;       // erosion factor by density share (x), octave spread (y), smooth optical depth (z)
uniform sampler3D Occ;        // R8: gas-open share per block, toroidal 128^3
uniform sampler3D RoomIds;    // R8: room id per block (0 outdoors)
uniform sampler3D SunSweep;   // RG32F: smooth optical depth from the sun's side to the cell, and beyond it (sweep.csh)
uniform sampler3D SkySweep;   // the same along the vertical: from above, and below
uniform mat3 SunBasis;        // columns u, v, w (w toward the sun); the grid's low corner and extent in that basis
uniform vec3 SunLo;
uniform vec3 SunSize;
uniform mat3 SkyBasis;
uniform vec3 SkyLo;
uniform vec3 SkySize;
uniform float SunBias;        // read offsets toward each sweep's light, share of its extent (SweepGrid.bias)
uniform float SkyBias;
uniform mat4 InvViewProj;
uniform vec3 Forward;
uniform vec3 Eye;             // eye relative to the brick set's origin, m
uniform vec3 BoxLo;           // the matter's box relative to the origin
uniform vec3 BoxHi;
uniform vec3 AtlasTexels;
uniform float Dt;             // s since the bricks' build (drift compensation)
uniform float PixelAngle;     // footprint per metre of distance (half resolution)
uniform float FlatTop;        // top of the flat bricks relative to the origin
uniform vec4 Wind;            // wind at the reference height (x, z, m/s), profile exponent, sea relative to the origin
uniform vec3 NoiseOrigin;     // the origin modulo 65536 m (noise anchored to the world)
uniform float NoiseTime;      // world time, s (mod 3600)
uniform vec3 OccEye;
uniform vec3 OccMin;
uniform vec3 OccMax;
uniform vec3 RoomOrigin;
uniform vec3 RoomSize;
uniform float RoomExt[64];
uniform vec4 SunDir;
uniform vec3 SunLight;
uniform vec3 SkyLight;
uniform vec3 DustAlbedo;
uniform float Frame;
uniform vec4 Air;
uniform vec3 AirSky;
uniform vec4 AirFog;
uniform float Shown;
in vec2 uv;
out vec4 fragColor;
out vec4 fragStats;

const int MAX_SAMPLES = 96;
const float PHASE_T = 30.0;   // noise phase period, s (old matter: below half a vortex turn)
const float NOISE_CONTRAST = 3.9;   // BrickNoise.CONTRAST: the summed octaves stretched to span the cut
const float NOISE_SOFT = 0.2;   // BrickNoise.SOFT: the cut's soft half width in density share
const float OWN_SUN_THIN = 0.1;   // optical depth toward the sun under which its billows are taken at their mean
int reads = 0;
float albW = 0.0;              // dust albedo times dust extinction of the last fieldAt

// one family's accessor cache: the read level, its brick, the slot found (at level k with brick bk), -1 when empty to TOP
int cacheR[2] = int[2](-1, -1);
ivec3 cacheB[2] = ivec3[2](ivec3(0), ivec3(0));
int cacheSlot[2] = int[2](-1, -1);
int cacheK[2] = int[2](0, 0);
ivec3 cacheBk[2] = ivec3[2](ivec3(0), ivec3(0));
// the found brick has no finer brick under it (its finest level, brickMeta .w, is its own): every brick holds its ancestors to
// the top, so a finer brick at any place in it would make it an ancestor; any read level up to k at any place in it finds it
bool cacheLeaf[2] = bool[2](false, false);

// the field of one shape at P (origin-relative), read at level r or the first coarser level holding a brick; k: the level
// read (TOP + 1: empty to the top)
vec4 famRead(vec3 P, int shape, int r, out int k) {
    vec3 cr = brickCell(r, shape) * float(BRICK_N);
    ivec3 br = ivec3(floor(P / cr));
    int slot = -1;
    ivec3 bk = br;
    bool hit = cacheR[shape] == r && cacheB[shape] == br;
    if (!hit && cacheLeaf[shape] && r <= cacheK[shape])
        hit = ivec3(floor(P / (brickCell(cacheK[shape], shape) * float(BRICK_N)))) == cacheBk[shape];
    if (hit) {
        slot = cacheSlot[shape];
        k = cacheK[shape];
        bk = cacheBk[shape];
    } else {
        k = BRICK_TOP + 1;
        // the search starts at the level the last search found (the ray's matter changes level slowly): every brick holds
        // its ancestors to the top, so no brick there means none finer, and the climb goes on from there; a brick there
        // with finer matter under it (brickMeta .w) is followed down to the first level that holds none. Exact either way;
        // from the read level each step through a coarse cloud climbed five or six levels a shape
        int l0 = cacheK[shape] > r && cacheK[shape] <= BRICK_TOP ? cacheK[shape] : r;
        bool leaf = false;
        ivec3 b0 = ivec3(floor(P / (brickCell(l0, shape) * float(BRICK_N))));
        reads += 1;
        int s0 = brickFind(ivec4(b0, l0 | shape << 4));
        if (s0 >= 0) {
            slot = s0;
            k = l0;
            bk = b0;
            reads += 1;
            float finest = brickMeta[2 * s0].w;
            leaf = finest > float(l0) - 0.5;
            for (int l = l0 - 1; l >= r && !leaf; l--) {
                ivec3 b = ivec3(floor(P / (brickCell(l, shape) * float(BRICK_N))));
                reads += 1;
                int s = brickFind(ivec4(b, l | shape << 4));
                if (s < 0) break;
                slot = s;
                k = l;
                bk = b;
                reads += 1;
                leaf = brickMeta[2 * s].w > float(l) - 0.5;
            }
        } else {
            for (int l = l0 + 1; l <= BRICK_TOP; l++) {
                ivec3 b = ivec3(floor(P / (brickCell(l, shape) * float(BRICK_N))));
                reads += 1;
                int s = brickFind(ivec4(b, l | shape << 4));
                if (s >= 0) {
                    slot = s;
                    k = l;
                    bk = b;
                    reads += 1;
                    leaf = brickMeta[2 * s].w > float(l) - 0.5;
                    break;
                }
            }
        }
        cacheLeaf[shape] = leaf;
        cacheR[shape] = r;
        cacheB[shape] = br;
        cacheSlot[shape] = slot;
        cacheK[shape] = k;
        cacheBk[shape] = bk;
    }
    if (slot < 0) return vec4(0.0);
    vec3 cell = brickCell(k, shape);
    // the matter moved since the build: read where it was, in the brick that held that place then
    vec3 q = P - brickMeta[2 * slot].xyz * Dt;
    ivec3 bq = ivec3(floor(q / (cell * float(BRICK_N))));
    if (bq != bk) {
        // the place lies in another brick: at this level, else the coarser one holding it (empty at k there meant the gap
        // of the drift's width along the face, drawn edge-on as a bright line)
        slot = -1;
        for (int l = k; l <= BRICK_TOP && slot < 0; l++) {
            cell = brickCell(l, shape);
            bq = ivec3(floor(q / (cell * float(BRICK_N))));
            reads += 1;
            slot = brickFind(ivec4(bq, l | shape << 4));
        }
        if (slot < 0) return vec4(0.0);
        bk = bq;
    }
    vec3 local = clamp((q - vec3(bk) * cell * float(BRICK_N)) / cell, vec3(-0.5), vec3(8.5));
    reads += 1;
    vec4 v = texture(Atlas, (vec3(brickSlot3(slot) * BRICK_TEX) + 1.0 + local) / AtlasTexels);
    albW += brickMeta[2 * slot + 1].x * v.y;
    return v;
}

// both shapes at P, at read level r; k: the finer level read
vec4 fieldAt(vec3 P, int r, out int k) {
    albW = 0.0;
    int kc;
    vec4 v = famRead(P, 0, r, kc);
    k = kc;
    if (P.y <= FlatTop) {
        int kf;
        v += famRead(P, 1, r, kf);
        k = min(k, kf);
    }
    return v;
}

float openAt(vec3 p) {
    if (any(lessThan(p, OccMin)) || any(greaterThan(p, OccMax))) return 1.0;
    return texture(Occ, (OccEye + p) / 128.0).r;
}

int roomAt(vec3 p) {
    vec3 q = p - RoomOrigin;
    if (any(lessThan(q, vec3(0.0))) || any(greaterThanEqual(q, RoomSize))) return 0;
    ivec3 c = ivec3(floor(q));
    return int(texelFetch(RoomIds, ivec3(c.x, c.z, c.y), 0).r * 255.0 + 0.5);
}

float ign(vec2 px) {
    return fract(52.9829189 * fract(dot(px, vec2(0.06711056, 0.00583715))));
}

// PCG hash (Jarzynski and Olano 2020)
uint pcg(uint v) {
    uint st = v * 747796405u + 2891336453u;
    uint wd = ((st >> ((st >> 28u) + 4u)) ^ st) * 277803737u;
    return (wd >> 22u) ^ wd;
}

// a uniform number per pixel, frame, sample and use, independent of the ray's jitter: a choice drawn from the jitter is a
// function of the sample's depth (the jitter places it), so each choice changed on shells around the eye (rings, the
// billows' sun shadow, the sweeps' dither)
float rnd(int i, uint salt) {
    uvec2 px = uvec2(gl_FragCoord.xy);
    return float(pcg(px.x + pcg(px.y + pcg(uint(i) * 8u + salt + pcg(uint(Frame)))))) * (1.0 / 4294967296.0);
}

// wind drift velocity at height P.y (the world wind law, closed form)
vec2 windAt(float y) {
    float z = clamp(y - Wind.w, 1.0, 1000.0);
    return Wind.xy * pow(z / 1000.0, Wind.z);
}

// the erosion factor on extinction at P: matter of density share v (its own profile), noise cell ca (m: an eighth of its
// puffs' sigma, ProbePass.scale) and smooth optical depth tau over this sample, seen with footprint w; pick (0..1) chooses
// the noise phase
float erosion(vec3 P, float v, float ca, float w, float tau, float pick) {
    // noise riding with the wind: two phases of period PHASE_T, one picked per sample by its weight
    float ph = NoiseTime / PHASE_T;
    float fa = fract(ph), fb = fract(ph + 0.5);
    float wa = 1.0 - abs(2.0 * fa - 1.0);
    bool useA = pick < wa;
    float f = fa;
    float cycle = floor(ph);
    if (!useA) {
        f = fb;
        cycle = floor(ph + 0.5) + 0.5;
    }
    vec2 drift = windAt(P.y) * f * PHASE_T;
    vec3 x = P + NoiseOrigin - vec3(drift.x, 0.0, drift.y) + cycle * vec3(37.1, 11.3, 23.7) * ca;
    // one packed fetch: the tile is 32 cells, its channels the octaves of periods 32, 16, 4 and 1 cell
    vec4 n = texture(Noise, x / (32.0 * ca));
    reads += 1;
    vec4 lam = vec4(32.0, 16.0, 4.0, 1.0) * ca;
    vec4 amp = vec4(0.25, 0.3, 0.3, 0.15);
    // each channel is itself a Worley fBm down to a quarter of its wavelength (BrickNoise.worleyFbm): it fades by that finest
    // detail against the footprint, or its sub-pixel detail aliased into a still checker the history could not average
    vec4 fade = smoothstep(vec4(2.0 * w), vec4(4.0 * w), 0.25 * lam);
    float total = dot(amp, vec4(1.0));
    float spread = dot(amp, fade) / total;
    float raw = dot(amp * fade, n) / max(dot(amp, fade), 1e-4);
    float fbm = clamp(0.5 + spread * NOISE_CONTRAST * (raw - 0.5), 0.0, 1.0);
    float cut = 0.7 * (1.0 - fbm);
    float vv = clamp(v, 1e-3, 1.0);
    float e = smoothstep(cut - NOISE_SOFT, cut + NOISE_SOFT, vv);
    // the factor keeping this sample's mean transmittance over its path (speckle of the same mean extinction passes more)
    float ti = clamp(log2(max(tau, 1e-9) / 0.004), 0.0, 15.0);
    float k = texture(Keep, vec3(vv, (spread * 8.0 + 0.5) / 9.0, (ti + 0.5) / 16.0)).r;
    return e * k;
}

void main() {
    vec4 far = InvViewProj * vec4(uv * 2.0 - 1.0, 1.0, 1.0);
    vec3 dir = normalize(far.xyz / far.w);
    float along = max(dot(dir, Forward), 0.02);
    float sceneZ = texture(Depth, uv).r;
    float tScene = sceneZ > 1.0e8 ? 1.0e6 : sceneZ / along;
    // the matter's box
    vec3 inv = 1.0 / dir;
    vec3 ta = (BoxLo - Eye) * inv, tb = (BoxHi - Eye) * inv;
    vec3 tmin = min(ta, tb), tmax = max(ta, tb);
    float t0 = max(max(max(tmin.x, tmin.y), tmin.z), 0.0);
    float t1 = min(min(min(tmax.x, tmax.y), tmax.z), tScene);
    float jitter = fract(ign(gl_FragCoord.xy) + Frame * 0.618034);
    float jitter2 = fract(ign(gl_FragCoord.yx + 17.0) + Frame * 0.7548777);
    float T = 1.0;
    vec3 L = vec3(0.0);
    float H = 0.0;
    float tauAll = 0.0;
    float tw = 0.0;
    int samples = 0;
    float t = t0;
    // the level of the matter the last sample met (BRICK_TOP + 1: none since the last empty stretch); within matter a step
    // spans at most two of its cells, so a small far cap (a Grad's from 500 m, ~10 m across against a 45 m distance step)
    // takes samples across it instead of one random point times its whole chord, whose mean passes too much light (Jensen)
    int kMatter = BRICK_TOP + 1;
    for (int i = 0; i < 4 * MAX_SAMPLES; i++) {
        if (t >= t1 || T < 0.003 || samples >= MAX_SAMPLES) break;
        float w = t * PixelAngle;
        float base = max(t * mix(0.04, 0.09, smoothstep(50.0, 200.0, t)), w);
        float rf = log2(max(w, 0.5) / 0.5);
        int r = clamp(int(floor(rf + jitter2)), 0, BRICK_TOP);
        if (kMatter <= BRICK_TOP) base = min(base, 2.0 * brickCell(kMatter, 0).x);
        float dt = max(base, 0.75 * brickCell(r, 0).x);
        // the cap: the samples left cover the rest of the box
        int left = MAX_SAMPLES - samples;
        dt = max(dt, (t1 - t) / float(left));
        dt = min(dt, t1 - t);
        float ts = t + dt * jitter;
        vec3 q = dir * ts;
        vec3 P = Eye + q;
        int k;
        vec4 m = fieldAt(P, r, k);
        if (k > BRICK_TOP) {
            // empty to the top level: jump to the top brick's exit; the flat bricks are read only below FlatTop, so the jump
            // stops where the ray crosses it going down, and below it also at the flat top brick's exit
            vec3 bs = brickCell(BRICK_TOP, 0) * float(BRICK_N);
            vec3 lo = floor(P / bs) * bs;
            vec3 ea = (lo - Eye) * inv, eb = (lo + bs - Eye) * inv;
            float exitT = min(min(max(ea.x, eb.x), max(ea.y, eb.y)), max(ea.z, eb.z));
            if (P.y > FlatTop && dir.y < 0.0) exitT = min(exitT, (FlatTop - Eye.y) * inv.y);
            if (P.y <= FlatTop) {
                vec3 fs = brickCell(BRICK_TOP, 1) * float(BRICK_N);
                vec3 flo = floor(P / fs) * fs;
                vec3 fa = (flo - Eye) * inv, fb = (flo + fs - Eye) * inv;
                exitT = min(exitT, min(min(max(fa.x, fb.x), max(fa.y, fb.y)), max(fa.z, fb.z)));
            }
            t = max(t + dt, exitT + 1e-3);
            kMatter = BRICK_TOP + 1;
            continue;
        }
        if (k < kMatter && dt > 4.0 * brickCell(k, 0).x && dt > 0.75 * brickCell(r, 0).x * 1.001
                && 2.0 * brickCell(k, 0).x > (t1 - t) / float(MAX_SAMPLES - samples)) {
            // entering finer matter on a step over twice its size: step it again from t at the matter's own size (not when the
            // samples left would take the same step anyway)
            kMatter = k;
            continue;
        }
        kMatter = k;
        samples += 1;
        t += dt;
        float ext = m.x + m.y;
        float alb = m.y > 0.0 ? albW / m.y : 1.0;
        int room = roomAt(q);
        float open = openAt(q);
        float soot = m.x * open;
        float dust = m.y * open;
        if (room > 0) {
            dust = RoomExt[room];
            soot = 0.0;
        }
        float e = soot + dust;
        if (e <= 1e-7) continue;
        // the noise cell: an eighth of the matter's sigma (atlas .z, log2 over 0.5 m), at one of the two whole octaves around
        // it picked per sample by its weight, so each octave's pattern stays put in the world while a puff grows (a scale
        // between them slid the pattern by the distance from the noise origin times the growth)
        float s = ext > 0.0 ? m.z / ext : 0.0;
        float sLo = floor(s);
        float ca = 0.5 * exp2(sLo);
        if (rnd(i, 0u) < s - sLo) ca *= 2.0;
        if (room == 0) {
            float f = erosion(P, ext > 0.0 ? m.w / ext : 0.0, ca, w, e * dt, rnd(i, 1u));
            soot *= f;
            dust *= f;
            e = soot + dust;
        }
        float tau = e * dt;
        if (tau <= 0.0) continue;
        // each sweep read toward its light past the near path (the young cloud's law: its envelope depth starts 0.15 cap radii,
        // ~0.34 sigma, from the point and the billows decide the path before it, heroShade), and at least past its own smear
        // (SweepGrid.bias, deep opacity maps' bias: a sweep holds the smooth matter at a coarse level, read between cell
        // centres). Read at the point, dense young matter (a cap at ~1/m) put its lit face in the deep shadow of its own
        // smooth matter and drew it black
        float near = 1.36 * exp2(s);
        // the near path: the sample's own billowed matter over it (the young cloud's billow samples there), at most one free
        // path: the light the eye gets from dense matter comes from within a free path of a billow's face, and the whole near
        // path of a dense young billow (~3 m at ~8/m) shaded every face black; an eroded hole lights, a kept core shades
        float own = e * min(near, 1.0 / max(e, 1e-4));
        // the billows' own shadow toward the sun (the young cloud's two cap samples at h1, h2 along the sun, heroShade): the
        // first third of the near path is the sample's own billowed matter, the rest the same smooth matter eroded at the
        // point a near path toward the sun, so a dome facing the sun lights and the fold behind it does not
        float h1 = near / 3.0;
        float ownSun = e * min(h1, 1.0 / max(e, 1e-4));
        // (thin over that path, as old smoke, the billows change the light by under a tenth: their mean, the factor 1 the
        // erosion keeps, without a fetch)
        if (room == 0 && SunDir.w > 0.0) {
            float es = (m.x + m.y) * open;
            float sunTau = es * (near - h1);
            float fs = 1.0;
            if (sunTau > OWN_SUN_THIN) fs = erosion(P + SunDir.xyz * near, ext > 0.0 ? m.w / ext : 0.0, ca, w, sunTau, rnd(i, 2u));
            ownSun += sunTau * fs;
        }
        // each read dithered over a sweep cell by numbers of its own (the history averages it): the sweeps are trilinear in
        // cells of several metres, and read at the sample's place alone their creases, met at the same depths by neighbouring
        // rays, drew rings around the eye across a dense stem
        vec3 cellJ = vec3(rnd(i, 3u), rnd(i, 4u), rnd(i, 5u)) - 0.5;
        vec2 ds = texture(SunSweep, (transpose(SunBasis) * P - SunLo) / SunSize + vec3(0.0, 0.0, max(SunBias, near / SunSize.z))
                + cellJ / vec3(textureSize(SunSweep, 0))).rg;
        vec2 dv = texture(SkySweep, (transpose(SkyBasis) * P - SkyLo) / SkySize + vec3(0.0, 0.0, max(SkyBias, near / SkySize.z))
                + cellJ / vec3(textureSize(SkySweep, 0))).rg;
        reads += 2;
        float toSun = max(ds.x + ownSun, 0.0), up = max(dv.x + own, 0.0);
        vec3 dustW = clamp(DustAlbedo * alb / max(dot(DustAlbedo, vec3(1.0 / 3.0)), 1e-3), 0.0, 0.99);
        vec3 light = probeLight(soot / e, dustW, toSun, ds.y, up, dv.y, dir, SunDir, SunLight, SkyLight);
        float a = 1.0 - exp(-tau);
        float air = Shown > 0.5 ? probeAir(Air, ts, dir.y) : 1.0;
        L += T * a * air * light;
        H += T * a * (1.0 - air);
        T *= 1.0 - a;
        tauAll += tau;
        tw += ts * tau;
    }
    if (Shown > 0.5) L = probeShown(L, max(1.0 - T - H, 0.0)) + H * probeAirLightOf(dir, AirSky, AirFog);
    fragColor = vec4(L, T);
    fragStats = vec4(float(samples), tauAll, tauAll > 0.0 ? tw / tauAll : 0.0, float(reads));
}
