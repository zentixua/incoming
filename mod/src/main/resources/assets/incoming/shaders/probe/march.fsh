#version 150
// Smoke matter probe: one march. Near: the clipmap (three levels in one texture, z stacked), gas occupancy and rooms,
// world-space advected detail, smooth B-spline reconstruction within 30 m. Beyond the clipmap: the froxel slices, each
// an exact optical depth. Everywhere: the widest puffs in closed form (haze). One light model. Half resolution.
#include common
uniform sampler2D Depth;      // world distance along the view axis, m (sky 1e9)
uniform sampler3D Clip;       // RG16F: extinction, soot extinction (1/m); 128 x 128 x 390 (x, z, y)
uniform sampler3D Froxel;     // RGBA16F: tau, tau * sun transmittance, tau * soot share, tau * depth across along the sun
uniform sampler3D Occ;        // R8: gas-open share per block, toroidal 128^3
uniform sampler3D RoomIds;    // R8: room id per block (0 outdoors)
uniform sampler3D Noise;      // R8: tiling value noise, 32^3
uniform mat4 InvViewProj;
uniform vec3 Forward;
uniform vec4 Level0;          // origin relative to the eye (m), cell (m)
uniform vec4 Level1;
uniform vec4 Level2;
uniform vec3 OccEye;          // eye position modulo 128 (toroidal occupancy)
uniform vec3 OccMin;          // read occupancy window relative to the eye
uniform vec3 OccMax;
uniform vec3 RoomOrigin;      // rooms window min corner relative to the eye
uniform vec3 RoomSize;
uniform float RoomExt[64];    // indoor extinction per room, 1/m
uniform vec3 FroxelSize;
uniform vec3 FroxelDepth;     // near, far, log(far / near)
uniform int HazeCount;
uniform vec4 HazeA[32];       // centre relative to the eye, sigma_h
uniform vec4 HazeB[32];       // sigma_v, extinction (m^2), floor relative to the eye, soot share
uniform vec4 SunDir;           // toward the sun, daylight (NukePall's sun: the young cloud's)
uniform vec3 SunLight;         // linear sun light on a white wall facing it (PallSunLight)
uniform vec3 SkyLight;         // linear sky light on matter in the open (HeroSky)
uniform vec3 DustAlbedo;       // dust albedo w' of the drawn strikes (their young clouds' cap dust)
uniform vec3 NoiseEye;        // eye position modulo the noise period
uniform vec3 Wind;            // m/s, for the detail's advection
uniform float Time;           // s
uniform float Frame;
uniform float Detail;         // 0 off, 1 on
uniform vec4 ClipOuter;  // origin and cell of the outermost level holding matter
uniform float ClipOn;          // 0: no clipmap matter, the near loop is skipped
uniform float FroxelOn;        // 0: no froxel matter, the froxel loop is skipped
uniform float Mode;           // 0 the whole march, 1 the haze alone (its GPU time)
in vec2 uv;
out vec4 fragColor;
out vec4 fragStats;

const float CELLS = 128.0;
const float STACK = 390.0;

vec4 levelOf(int k) {
    if (k == 0) return Level0;
    if (k == 1) return Level1;
    return Level2;
}

bool inside(vec4 lv, vec3 p) {
    vec3 q = (p - lv.xyz) / lv.w;
    return all(greaterThanEqual(q, vec3(0.5))) && all(lessThanEqual(q, vec3(CELLS - 0.5)));
}

vec2 levelAt(int k, vec3 p) {
    vec4 lv = levelOf(k);
    vec3 q = (p - lv.xyz) / lv.w;
    if (any(lessThan(q, vec3(0.0))) || any(greaterThan(q, vec3(CELLS)))) return vec2(0.0);
    vec3 tc = vec3(q.x / CELLS, q.z / CELLS, (float(k) * 130.0 + 1.0 + q.y) / STACK);
    return texture(Clip, tc).rg;
}

// cubic B-spline of level 0 by eight trilinear taps (Sigg and Hadwiger, GPU Gems 2 ch. 20)
vec2 levelSmooth(vec3 p) {
    vec3 q = (p - Level0.xyz) / Level0.w - 0.5;
    vec3 i = floor(q);
    vec3 f = q - i;
    vec3 f2 = f * f;
    vec3 f3 = f2 * f;
    vec3 w0 = (1.0 - 3.0 * f + 3.0 * f2 - f3) / 6.0;
    vec3 w1 = (4.0 - 6.0 * f2 + 3.0 * f3) / 6.0;
    vec3 w2 = (1.0 + 3.0 * f + 3.0 * f2 - 3.0 * f3) / 6.0;
    vec3 w3 = f3 / 6.0;
    vec3 g0 = w0 + w1;
    vec3 g1 = w2 + w3;
    vec3 h0 = i - 0.5 + w1 / g0;
    vec3 h1 = i + 1.5 + w3 / g1;
    vec2 sum = vec2(0.0);
    for (int c = 0; c < 8; c++) {
        vec3 h = vec3((c & 1) == 0 ? h0.x : h1.x, (c & 2) == 0 ? h0.y : h1.y, (c & 4) == 0 ? h0.z : h1.z);
        vec3 g = vec3((c & 1) == 0 ? g0.x : g1.x, (c & 2) == 0 ? g0.y : g1.y, (c & 4) == 0 ? g0.z : g1.z);
        float w = g.x * g.y * g.z;
        vec3 tc = vec3(h.x / CELLS, h.z / CELLS, (1.0 + h.y) / STACK);
        sum += w * texture(Clip, tc).rg;
    }
    return sum;
}

vec2 clipAt(vec3 p) {
    return levelAt(0, p) + levelAt(1, p) + levelAt(2, p);
}

float openAt(vec3 p) {
    if (any(lessThan(p, OccMin)) || any(greaterThan(p, OccMax))) return 1.0;
    return texture(Occ, (OccEye + p) / CELLS).r;
}

int roomAt(vec3 p) {
    vec3 q = p - RoomOrigin;
    if (any(lessThan(q, vec3(0.0))) || any(greaterThanEqual(q, RoomSize))) return 0;
    ivec3 c = ivec3(floor(q));
    // ids in Rooms order (y * nz + z) * nx + x: the texture is x, z, y
    return int(texelFetch(RoomIds, ivec3(c.x, c.z, c.y), 0).r * 255.0 + 0.5);
}

float noiseAt(vec3 p) {
    // two phases of advection crossfaded (flow-map style): the pattern moves with the wind and never stretches
    float period = 8.0;
    float a = fract(Time / period);
    float b = fract(Time / period + 0.5);
    vec3 w = NoiseEye + p;
    float na = texture(Noise, (w - Wind * a * period) / 32.0).r;
    float nb = texture(Noise, (w - Wind * b * period + vec3(13.7, 5.1, 7.3)) / 32.0).r;
    float wa = 1.0 - abs(2.0 * a - 1.0);
    return mix(nb, na, wa);
}

// optical depth from p along d: four samples to 50 m (toward the sun), or two to 20 m (the other light paths)
float depthAlong(vec3 p, vec3 d) {
    float tau = 0.0;
    tau += clipAt(p + d * 2.0).x * 4.0;
    tau += clipAt(p + d * 7.0).x * 6.0;
    tau += clipAt(p + d * 16.0).x * 12.0;
    tau += clipAt(p + d * 36.0).x * 28.0;
    return tau;
}

float depthNear(vec3 p, vec3 d) {
    return clipAt(p + d * 3.0).x * 6.0 + clipAt(p + d * 12.0).x * 14.0;
}

// detail: value noise riding the wind, 32 m tiles near, 128 m tiles from 160 m on (presentation: billow-scale texture)
float detailAt(vec3 p, float ts) {
    float n = noiseAt(p);
    float far = smoothstep(40.0, 160.0, ts);
    if (far > 0.0) n = mix(n, noiseAt(p * 0.25), far);
    return n;
}

float ign(vec2 px) {
    return fract(52.9829189 * fract(dot(px, vec2(0.06711056, 0.00583715))));
}

// light of froxel matter fx (one slice's sums): its tau-weighted sun transmittance and depth across along the sun give the
// depths toward and away from the sun; the vertical paths take the same slab (no vertical depth in the froxels)
vec3 froxelLight(vec4 fx, vec3 dir) {
    float toSun = -log(clamp(fx.y / fx.x, 1e-6, 1.0));
    float across = fx.w / fx.x;
    float away = max(across - toSun, 0.0);
    return probeLight(fx.z / fx.x, DustAlbedo, toSun, away, toSun, away, dir, SunDir, SunLight, SkyLight);
}

// detail strength: extinction times 1 + DETAIL_AMP (2 n - 1), n the noise (presentation)
const float DETAIL_AMP = 0.7;

float froxelSlice(float depth) {
    return log(max(depth, FroxelDepth.x) / FroxelDepth.x) / FroxelDepth.z * FroxelSize.z;
}

float froxelEdge(float slice) {
    return FroxelDepth.x * exp(slice / FroxelSize.z * FroxelDepth.z);
}

void main() {
    vec4 far = InvViewProj * vec4(uv * 2.0 - 1.0, 1.0, 1.0);
    vec3 dir = normalize(far.xyz / far.w);
    float along = max(dot(dir, Forward), 0.02);
    float sceneZ = texture(Depth, uv).r;
    float tScene = sceneZ > 1.0e8 ? 1.0e6 : sceneZ / along;
    // the outermost level with matter, from inside
    vec3 lo = ClipOuter.xyz;
    vec3 hi = ClipOuter.xyz + ClipOuter.w * CELLS;
    vec3 inv = 1.0 / dir;
    vec3 ta = (lo - vec3(0.0)) * inv;
    vec3 tb = (hi - vec3(0.0)) * inv;
    vec3 tmax = max(ta, tb);
    float tExit = max(0.0, min(min(tmax.x, tmax.y), tmax.z));
    float tNear = min(tScene, tExit);
    float jitter = fract(ign(gl_FragCoord.xy) + Frame * 0.618034);
    float T = 1.0;
    vec3 L = vec3(0.0);
    float tauNear = 0.0;
    float tauAll = 0.0;
    float tw = 0.0;
    float t = 0.0;
    if (Mode > 0.5 || ClipOn < 0.5) tNear = 0.0;
    // 256 steps hold the longest path through the three boxes (1, 2 and 4 m steps to the corner of the 4 m box: 221)
    for (int i = 0; i < 256; i++) {
        if (t >= tNear || T < 0.003) break;
        vec3 p0 = dir * t;
        float cell = Level2.w;
        if (inside(Level1, p0)) cell = Level1.w;
        if (inside(Level0, p0)) cell = Level0.w;
        float dt = min(cell, tNear - t);
        float ts = t + dt * jitter;
        vec3 p = dir * ts;
        // each puff lives in one level: near the eye level 0 is read smooth, the coarser levels as they are
        vec2 m = clipAt(p);
        if (ts < 30.0 && inside(Level0, p)) m = levelSmooth(p) + levelAt(1, p) + levelAt(2, p);
        int room = roomAt(p);
        float open = openAt(p);
        float ext = m.x * open;
        float soot = m.y * open;
        if (room > 0) {
            ext = RoomExt[room];
            soot = 0.0;
        } else if (Detail > 0.5 && ext > 0.0) {
            float n = detailAt(p, ts);
            float k = max(0.0, 1.0 + DETAIL_AMP * (2.0 * n - 1.0));
            ext *= k;
            soot *= k;
        }
        // froxel matter in front of the clipmap's end (big puffs near the eye)
        float s = froxelSlice(ts * along);
        float si = floor(s);
        vec4 fx = vec4(0.0);
        if (si < FroxelSize.z) {
            fx = texture(Froxel, vec3(uv, (si + 0.5) / FroxelSize.z));
            float len = (froxelEdge(si + 1.0) - froxelEdge(si)) / along;
            fx /= max(len, 1e-3);
        }
        float near = ext * dt;
        float tau = near + fx.x * dt;
        if (tau > 0.0) {
            float sootShare = (soot * dt + fx.z * dt) / tau;
            vec3 light = vec3(0.0);
            if (near > 0.0) {
                float toSun = depthAlong(p, SunDir.xyz);
                light += near * probeLight(m.x > 0.0 ? m.y / m.x : 0.0, DustAlbedo, toSun, depthNear(p, -SunDir.xyz),
                        depthNear(p, vec3(0.0, 1.0, 0.0)), depthNear(p, vec3(0.0, -1.0, 0.0)), dir, SunDir, SunLight, SkyLight);
            }
            if (fx.x > 0.0) light += fx.x * dt * froxelLight(fx, dir);
            light /= tau;
            float a = 1.0 - exp(-tau);
            L += T * a * light;
            T *= 1.0 - a;
            tauNear += near;
            tauAll += tau;
            tw += ts * tau;
        }
        t += dt;
    }
    // beyond the clipmap: froxel slices, exact optical depths (from where the clipmap loop stopped)
    if (T >= 0.003) tNear = min(tNear, t);
    float s0 = froxelSlice(tNear * along);
    float s1 = min(froxelSlice(tScene * along), FroxelSize.z);
    if (Mode > 0.5 || FroxelOn < 0.5) s1 = s0;
    for (int i = 0; i < 64; i++) {
        float si = floor(s0) + float(i);
        if (si >= s1 || T < 0.003) break;
        float a0 = max(froxelEdge(si), tNear * along);
        float a1 = min(froxelEdge(si + 1.0), tScene * along);
        float share = clamp((a1 - a0) / max(froxelEdge(si + 1.0) - froxelEdge(si), 1e-3), 0.0, 1.0);
        vec4 fx = texture(Froxel, vec3(uv, (si + 0.5) / FroxelSize.z)) * share;
        if (fx.x <= 0.0) continue;
        float ts = 0.5 * (a0 + a1) / along;
        if (Detail > 0.5) fx *= max(0.0, 1.0 + DETAIL_AMP * (2.0 * detailAt(dir * ts, ts) - 1.0));
        vec3 light = froxelLight(fx, dir);
        float a = 1.0 - exp(-fx.x);
        L += T * a * light;
        T *= 1.0 - a;
        tauAll += fx.x;
        tw += 0.5 * (a0 + a1) / along * fx.x;
    }
    // the widest puffs in closed form, each with its image under its floor (behind the near matter)
    float hazeTau = 0.0;
    float hazeSoot = 0.0;
    for (int i = 0; i < 32; i++) {
        if (i >= HazeCount) break;
        vec4 a = HazeA[i];
        vec4 b = HazeB[i];
        float tau = probeRayTau(b.y, vec3(0.0), dir, a.xyz, a.w, b.x, 0.0, tScene);
        tau += probeRayTau(b.y, vec3(0.0), dir, vec3(a.x, 2.0 * b.z - a.y, a.z), a.w, b.x, 0.0, tScene);
        hazeTau += tau;
        hazeSoot += tau * b.w;
    }
    if (hazeTau > 0.0) {
        // the widest puffs are thin: lit through half their own depth each way
        float hh = 0.5 * hazeTau;
        vec3 light = probeLight(hazeSoot / hazeTau, DustAlbedo, hh, hh, hh, hh, dir, SunDir, SunLight, SkyLight);
        float a = 1.0 - exp(-hazeTau);
        L += T * a * light;
        T *= 1.0 - a;
        tauAll += hazeTau;
    }
    fragColor = vec4(L, T);
    fragStats = vec4(tauNear, tauAll, tauAll > 0.0 ? tw / tauAll : 0.0, 1.0);
}
