#version 430
// Smoke matter probe P2: one half-resolution march over the world bricks (smoke-options section 2). The step grows with the
// distance (0.04 d, to 0.09 d from 50 m; never under the pixel's footprint), the read level is the one whose cell is
// nearest max(footprint, step / 1.33) / 2, dithered between neighbours by blue noise; where that level holds no brick the
// read goes coarser (the matter there is coarser), the eye never sets where matter is. Detail: four octaves of the brick
// noise anchored to the matter's own cell (periods 64 c, 16 c, 4 c, c; octaves finer than the footprint fade to their
// mean), riding with the wind's closed-form drift in two phases picked per sample; the erosion divided by its mean keep.
// Light: the young cloud's law (probeLight) with depths from short taps of the bricks toward the sun and up. The air
// between the eye and the matter, display values out, as the young cloud's.
#include common
#include bricks
layout(std430, binding = 6) readonly buffer BrickMeta { vec4 brickMeta[]; };   // drift (m/s), finest level under it
uniform sampler2D Depth;      // world distance along the view axis, m (sky 1e9)
uniform sampler3D Atlas;      // RGBA16F: soot ext, dust ext, dust ext x albedo, ext x scale (1/m)
uniform sampler3D Noise;      // RG8 brick noise (BrickNoise): R wavelength 32 texels, G 8, tiling 128
uniform sampler2D Keep;       // erosion mean keep by density share (x) and octave spread (y)
uniform sampler3D Occ;        // R8: gas-open share per block, toroidal 128^3
uniform sampler3D RoomIds;    // R8: room id per block (0 outdoors)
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
int reads = 0;

// one family's accessor cache: the read level, its brick, the slot found (at level k with brick bk), -1 when empty to TOP
int cacheR[2] = int[2](-1, -1);
ivec3 cacheB[2] = ivec3[2](ivec3(0), ivec3(0));
int cacheSlot[2] = int[2](-1, -1);
int cacheK[2] = int[2](0, 0);
ivec3 cacheBk[2] = ivec3[2](ivec3(0), ivec3(0));

// the field of one shape at P (origin-relative), read at level r or the first coarser level holding a brick; k: the level
// read (TOP + 1: empty to the top)
vec4 famRead(vec3 P, int shape, int r, out int k) {
    vec3 cr = brickCell(r, shape) * float(BRICK_N);
    ivec3 br = ivec3(floor(P / cr));
    int slot = -1;
    ivec3 bk = br;
    if (cacheR[shape] == r && cacheB[shape] == br) {
        slot = cacheSlot[shape];
        k = cacheK[shape];
        bk = cacheBk[shape];
    } else {
        k = BRICK_TOP + 1;
        for (int l = r; l <= BRICK_TOP; l++) {
            ivec3 b = ivec3(floor(P / (brickCell(l, shape) * float(BRICK_N))));
            reads++;
            int s = brickFind(ivec4(b, l | shape << 4));
            if (s >= 0) {
                slot = s;
                k = l;
                bk = b;
                break;
            }
        }
        cacheR[shape] = r;
        cacheB[shape] = br;
        cacheSlot[shape] = slot;
        cacheK[shape] = k;
        cacheBk[shape] = bk;
    }
    if (slot < 0) return vec4(0.0);
    vec3 cell = brickCell(k, shape);
    // the matter moved since the build: read where it was, in the brick that held that place then
    vec3 q = P - brickMeta[slot].xyz * Dt;
    ivec3 bq = ivec3(floor(q / (cell * float(BRICK_N))));
    if (bq != bk) {
        reads++;
        slot = brickFind(ivec4(bq, k | shape << 4));
        if (slot < 0) return vec4(0.0);
        bk = bq;
    }
    vec3 local = clamp((q - vec3(bk) * cell * float(BRICK_N)) / cell, vec3(-0.5), vec3(8.5));
    reads++;
    return texture(Atlas, (vec3(brickSlot3(slot) * BRICK_TEX) + 1.0 + local) / AtlasTexels);
}

// both shapes at P, at read level r; k: the finer level read
vec4 fieldAt(vec3 P, int r, out int k) {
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

// extinction only, for light taps (no cache: a separate read)
float extAt(vec3 P, int r) {
    int k;
    int saveR0 = cacheR[0], saveR1 = cacheR[1];
    cacheR[0] = -1;
    cacheR[1] = -1;
    vec4 v = fieldAt(P, r, k);
    cacheR[0] = -1;
    cacheR[1] = -1;
    return v.x + v.y;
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

// wind drift velocity at height P.y (the world wind law, closed form)
vec2 windAt(float y) {
    float z = clamp(y - Wind.w, 1.0, 1000.0);
    return Wind.xy * pow(z / 1000.0, Wind.z);
}

// the erosion factor on extinction at P: matter of extinction ext and scale (log2 of its cell over 0.5 m) s, seen with
// footprint w; pick (0..1) chooses the noise phase
float erosion(vec3 P, float ext, float coarse, float s, float w, float pick) {
    float ca = 0.5 * exp2(s);
    float lam0 = 64.0 * ca, lam2 = 4.0 * ca;
    // noise riding with the wind: two phases of period PHASE_T, one picked per sample by its weight
    float ph = NoiseTime / PHASE_T;
    float fa = fract(ph), fb = fract(ph + 0.5);
    float wa = 1.0 - abs(2.0 * fa - 1.0);
    bool useA = pick < wa;
    float f = useA ? fa : fb;
    float cycle = floor(useA ? ph : ph + 0.5) + (useA ? 0.0 : 0.5);
    vec2 drift = windAt(P.y) * f * PHASE_T;
    vec3 x = P + NoiseOrigin - vec3(drift.x, 0.0, drift.y) + cycle * vec3(37.1, 11.3, 23.7) * ca;
    vec2 n0 = texture(Noise, x / (4.0 * lam0)).rg;
    vec2 n1 = texture(Noise, x / (4.0 * lam2) + vec3(0.37, 0.71, 0.13)).rg;
    reads += 2;
    vec4 n = vec4(n0, n1);
    vec4 lam = vec4(lam0, 16.0 * ca, lam2, ca);
    vec4 amp = vec4(0.25, 0.3, 0.3, 0.15);
    vec4 fade = smoothstep(vec4(2.0 * w), vec4(4.0 * w), lam);
    float total = dot(amp, vec4(1.0));
    float spread = dot(amp, fade) / total;
    float raw = dot(amp * fade, n) / max(dot(amp, fade), 1e-4);
    float fbm = 0.5 + spread * (raw - 0.5);
    // the matter's own profile: the cell against the average eight cells wide around it (a Gaussian puff: about 2/3 at
    // its centre, 1/5 at two sigma), so the erosion carves billows at every density and scale
    float v = ext / max(ext + 2.0 * coarse, 1e-9);
    float cut = 0.7 * (1.0 - fbm);
    float e = clamp((v - cut) / max(1.0 - cut, 1e-3), 0.0, 1.0);
    float keep = texture(Keep, vec2(v, (spread * 8.0 + 0.5) / 9.0)).r;
    return e / max(v, 1e-4) / max(keep, 1e-3);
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
    for (int i = 0; i < 4 * MAX_SAMPLES; i++) {
        if (t >= t1 || T < 0.003 || samples >= MAX_SAMPLES) break;
        float w = t * PixelAngle;
        float base = max(t * mix(0.04, 0.09, smoothstep(50.0, 200.0, t)), w);
        float rf = log2(max(w, 0.5) / 0.5);
        int r = clamp(int(floor(rf + jitter2)), 0, BRICK_TOP);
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
            // empty to the top level: jump to the top brick's exit
            vec3 bs = brickCell(BRICK_TOP, 0) * float(BRICK_N);
            vec3 lo = floor(P / bs) * bs;
            vec3 ea = (lo - Eye) * inv, eb = (lo + bs - Eye) * inv;
            float exitT = min(min(max(ea.x, eb.x), max(ea.y, eb.y)), max(ea.z, eb.z));
            t = max(t + dt, exitT + 1e-3);
            continue;
        }
        samples++;
        t += dt;
        float ext = m.x + m.y;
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
        float s = ext > 0.0 ? m.w / ext : 0.0;
        if (room == 0) {
            float coarse = extAt(P, min(k + 3, BRICK_TOP));
            float f = erosion(P, ext, coarse, s, w, fract(jitter * 7.13 + float(i) * 0.618034));
            soot *= f;
            dust *= f;
            e = soot + dust;
        }
        float tau = e * dt;
        if (tau <= 0.0) continue;
        // light: depths toward the sun and up from short taps two levels coarser
        int rl = min(max(r, k) + 2, BRICK_TOP);
        float lc = 4.0 * brickCell(rl, 0).x;
        float toSun = extAt(P + SunDir.xyz * lc, rl) * 2.0 * lc + extAt(P + SunDir.xyz * 4.0 * lc, rl) * 4.0 * lc;
        float up = extAt(P + vec3(0.0, 2.0 * lc, 0.0), rl) * 4.0 * lc;
        float alb = m.y > 0.0 ? m.z / m.y : 1.0;
        vec3 dustW = clamp(DustAlbedo * alb / max(dot(DustAlbedo, vec3(1.0 / 3.0)), 1e-3), 0.0, 0.99);
        vec3 light = probeLight(soot / e, dustW, toSun, toSun, up, up, dir, SunDir, SunLight, SkyLight);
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
