#version 430
// Smoke probe P1 "matter grid": one half-resolution march through the strikes' sparse bricks (one indirection read and one
// trilinear read per grid a sample lies in; empty bricks and the space between grids skipped), with the matter probe's light
// (probeLight: the young cloud's law), the frame's air and display values (probeAir, probeShown, probeAirLightOf). Walls need
// no rooms here: solid cells hold no matter.
#include common
uniform sampler2D Depth;      // world distance along the view axis, m (sky 1e9)
uniform sampler3D Pool0;      // the pool's two copies: RGBA16F soot, fine, coarse extinction (1/m), 256^3
uniform sampler3D Pool1;
uniform sampler3D Noise;      // the probe's tiling value noise, 32^3 (eight features per tile)
uniform vec3 EyeWrap;         // the eye's world position modulo 4096 m (every noise period divides it)
struct Grid {
    vec4 origin;              // the box's first cell corner relative to the eye (m), cell (m)
    ivec4 box;                // box size in bricks, offset into the map
    ivec4 info;               // pool copy, 0, 0, 0
    vec4 cap;                 // detail frame: the thermal's centre relative to the eye (m), radius (m)
    vec4 move;                // its translation x, z (m/s), its rise since phase 0 and phase 1 began (m)
    vec4 phase;               // phase 0 and 1 ages (s), phase 0's weight, the grid's drawn share (the handoff from the young cloud)
};
layout(std430, binding = 10) readonly buffer Grids { Grid grids[]; };
layout(std430, binding = 11) readonly buffer Map { int map[]; };         // slot + 1 per brick of each box (0: none)
uniform int GridCount;
uniform mat4 InvViewProj;
uniform vec3 Forward;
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

const float ATLAS = 256.0;

int slotAt(int g, vec3 p, out vec3 local) {
    Grid gr = grids[g];
    vec3 q = (p - gr.origin.xyz) / gr.origin.w;
    vec3 bf = floor(q / 16.0);
    local = q - bf * 16.0;
    ivec3 b = ivec3(bf);
    if (any(lessThan(b, ivec3(0))) || any(greaterThanEqual(b, gr.box.xyz))) return -2;
    return map[gr.box.w + b.x + gr.box.x * (b.y + gr.box.y * b.z)] - 1;
}

vec3 fetchCell(int g, ivec3 cc) {
    Grid gr = grids[g];
    ivec3 b = ivec3(floor(vec3(cc) / 16.0));
    if (any(lessThan(b, ivec3(0))) || any(greaterThanEqual(b, gr.box.xyz))) return vec3(0.0);
    int s = map[gr.box.w + b.x + gr.box.x * (b.y + gr.box.y * b.z)] - 1;
    if (s < 0) return vec3(0.0);
    ivec3 at = ivec3(s % 16, (s / 16) % 16, s / 256) * 16 + (cc - b * 16);
    if (gr.info.x == 0) return texelFetch(Pool0, at, 0).xyz;
    return texelFetch(Pool1, at, 0).xyz;
}

// trilinear between cell centres; within half a cell of a brick face the neighbour brick's cells take part (8 fetches): a
// clamped read there stepped between the two bricks' edge cells, and a ray running along a face near the eye drew the step
// as a line through the cloud
vec3 sampleSlot(int g, int s, vec3 local, vec3 p) {
    if (all(greaterThanEqual(local, vec3(0.5))) && all(lessThanEqual(local, vec3(15.5)))) {
        vec3 base = vec3(float(s % 16), float((s / 16) % 16), float(s / 256)) * 16.0;
        vec3 tc = (base + local) / ATLAS;
        if (grids[g].info.x == 0) return texture(Pool0, tc).xyz;
        return texture(Pool1, tc).xyz;
    }
    vec3 q = (p - grids[g].origin.xyz) / grids[g].origin.w - 0.5;
    vec3 fl = floor(q);
    vec3 f = q - fl;
    ivec3 i0 = ivec3(fl);
    vec3 v = vec3(0.0);
    for (int n = 0; n < 8; n++) {
        ivec3 o = ivec3(n & 1, (n >> 1) & 1, (n >> 2) & 1);
        vec3 w3 = mix(1.0 - f, f, vec3(o));
        v += w3.x * w3.y * w3.z * fetchCell(g, i0 + o);
    }
    return v;
}

// presentation: billows. The drawn detail on a grid's smooth matter at p (eye-relative), as a factor of mean about one: two
// octaves anchored to the grid's own cell c (features 4 c and c, so an old coarse cloud carries structure at its own scale),
// each faded out where it is finer than the pixel's footprint foot (m). The noise rides with the matter in closed form, the
// same on every client: the wind drift of the thermal's translation, plus the thermal's rise near the cap, as two phases that
// restart in turn and crossfade (flow noise: a stored, advected reference winds into spirals). Nothing is stored.
float detail(int g, vec3 p, float foot) {
    Grid gr = grids[g];
    float c = gr.origin.w;
    float fa = smoothstep(1.0, 2.0, 4.0 * c / max(foot, 1.0e-3));
    float fb = smoothstep(1.0, 2.0, c / max(foot, 1.0e-3));
    if (fa <= 0.0) return 1.0;
    vec3 d = p - gr.cap.xyz;
    float nearCap = exp(-dot(d, d) / max(2.25 * gr.cap.w * gr.cap.w, 1.0e-3));
    vec3 world = p + EyeWrap;
    float v = 0.0;
    for (int i = 0; i < 2; i++) {
        float age = i == 0 ? gr.phase.x : gr.phase.y;
        float rise = i == 0 ? gr.move.z : gr.move.w;
        float wgt = i == 0 ? gr.phase.z : 1.0 - gr.phase.z;
        vec3 q = world - vec3(gr.move.x * age, nearCap * rise, gr.move.y * age) + float(i) * vec3(17.3, 5.1, 11.7) * c;
        float a = texture(Noise, q / (32.0 * c)).r - 0.5;
        float b = texture(Noise, q / (8.0 * c) + vec3(0.41, 0.17, 0.83)).r - 0.5;
        v += wgt * (fa * a + 0.5 * fb * b);
    }
    // the crossfade halves the variance at mid-blend: restore it (two independent phases, weights w and 1 - w)
    float w0 = gr.phase.z;
    v /= sqrt(max(w0 * w0 + (1.0 - w0) * (1.0 - w0), 0.5));
    return max(1.0 + 2.4 * v, 0.0);
}

float gFoot = 0.0;            // the pixel footprint at the current sample (m); 0: no detail (light taps)

// matter at p (eye-relative): soot, fine, coarse extinction summed over the grids; finest cell there and the distance along
// dir to the nearest brick or box edge where nothing holds matter (0 where matter is)
vec3 matterAt(vec3 p, vec3 dir, out float cell, out float skip) {
    vec3 m = vec3(0.0);
    cell = 1.0e9;
    skip = 1.0e9;
    for (int g = 0; g < GridCount; g++) {
        vec3 local;
        int s = slotAt(g, p, local);
        if (s == -2) continue;
        float c = grids[g].origin.w;
        cell = min(cell, c);
        if (s >= 0) {
            vec3 v = sampleSlot(g, s, local, p) * grids[g].phase.w;
            if (gFoot > 0.0 && v.x + v.y + v.z > 0.0) v *= detail(g, p, gFoot);
            m += v;
            skip = 0.0;
        } else {
            // out of this brick along dir
            vec3 inv = 1.0 / dir;
            vec3 lo = (vec3(0.0) - local) * c * inv;
            vec3 hi = (vec3(16.0) - local) * c * inv;
            vec3 tm = max(lo, hi);
            skip = min(skip, max(min(min(tm.x, tm.y), tm.z), 0.0) + 0.01);
        }
    }
    return m;
}

float extAt(vec3 p) {
    float c;
    float s;
    vec3 m = matterAt(p, vec3(0.0, 1.0, 0.0), c, s);
    return m.x + m.y + m.z;
}

float ign(vec2 px) {
    return fract(52.9829189 * fract(dot(px, vec2(0.06711056, 0.00583715))));
}

void main() {
    vec4 far = InvViewProj * vec4(uv * 2.0 - 1.0, 1.0, 1.0);
    vec3 dir = normalize(far.xyz / far.w);
    float along = max(dot(dir, Forward), 0.02);
    float sceneZ = texture(Depth, uv).r;
    float tScene = sceneZ > 1.0e8 ? 1.0e6 : sceneZ / along;
    // the ray's span through the grids' boxes
    float t0 = 1.0e9;
    float t1 = 0.0;
    vec3 inv = 1.0 / dir;
    for (int g = 0; g < GridCount; g++) {
        Grid gr = grids[g];
        vec3 lo = gr.origin.xyz;
        vec3 hi = lo + vec3(gr.box.xyz) * 16.0 * gr.origin.w;
        vec3 ta = lo * inv;
        vec3 tb = hi * inv;
        float tn = max(max(min(ta.x, tb.x), min(ta.y, tb.y)), min(ta.z, tb.z));
        float tf = min(min(max(ta.x, tb.x), max(ta.y, tb.y)), max(ta.z, tb.z));
        if (tf < max(tn, 0.0)) continue;
        t0 = min(t0, max(tn, 0.0));
        t1 = max(t1, tf);
    }
    t1 = min(t1, tScene);
    float jitter = fract(ign(gl_FragCoord.xy) + Frame * 0.618034);
    // one half-resolution pixel's angle (rad): the footprint per metre along the ray
    vec2 px = 2.0 / vec2(textureSize(Depth, 0));
    vec4 far2 = InvViewProj * vec4((uv + vec2(0.0, px.y)) * 2.0 - 1.0, 1.0, 1.0);
    float pixelAngle = length(normalize(far2.xyz / far2.w) - dir);
    float T = 1.0;
    vec3 L = vec3(0.0);
    float H = 0.0;
    float tauAll = 0.0;
    float tw = 0.0;
    float t = t0 + max(0.01, 1.0e-4 * t0);
    for (int i = 0; i < 384; i++) {
        if (t >= t1 || T < 0.003) break;
        float cell;
        float skip;
        vec3 probe = matterAt(dir * t, dir, cell, skip);
        if (cell > 1.0e8) {
            // between boxes: to the next box entry
            float next = 1.0e9;
            for (int g = 0; g < GridCount; g++) {
                Grid gr = grids[g];
                vec3 lo = gr.origin.xyz;
                vec3 hi = lo + vec3(gr.box.xyz) * 16.0 * gr.origin.w;
                vec3 ta = lo * inv;
                vec3 tb = hi * inv;
                float tn = max(max(min(ta.x, tb.x), min(ta.y, tb.y)), min(ta.z, tb.z));
                float tf = min(min(max(ta.x, tb.x), max(ta.y, tb.y)), max(ta.z, tb.z));
                // a box whose entry rounded to just behind t still counts: at 1 km the entry point fell outside its own
                // box and the ray ended there (a speckled, then vanished cloud)
                if (tf > t) next = min(next, max(tn, t));
            }
            t = next + max(0.01, 1.0e-4 * next);
            continue;
        }
        if (skip > 0.0 && probe.x + probe.y + probe.z <= 0.0) {
            t += max(skip, 0.25 * cell);
            continue;
        }
        // steps of 0.6 cell: the detail's finest octave (features of a cell) is read twice a feature with the jitter
        float dt = min(0.6 * cell, t1 - t);
        float ts = t + dt * jitter;
        vec3 p = dir * ts;
        float c2;
        float s2;
        gFoot = max(ts * pixelAngle, 1.0e-3);
        vec3 m = matterAt(p, dir, c2, s2);
        gFoot = 0.0;
        float ext = m.x + m.y + m.z;
        float tau = ext * dt;
        if (tau > 0.0) {
            // light paths scale with the cells: a coarse grid's cloud is as many cells deep as a fine one's
            float k = max(1.0, cell * 0.5);
            vec3 sd = SunDir.xyz;
            float toSun = extAt(p + sd * 2.0 * k) * 4.0 * k + extAt(p + sd * 7.0 * k) * 6.0 * k + extAt(p + sd * 16.0 * k) * 12.0 * k
                    + extAt(p + sd * 36.0 * k) * 28.0 * k;
            float away = extAt(p - sd * 3.0 * k) * 6.0 * k + extAt(p - sd * 12.0 * k) * 14.0 * k;
            float up = extAt(p + vec3(0.0, 3.0, 0.0) * k) * 6.0 * k + extAt(p + vec3(0.0, 12.0, 0.0) * k) * 14.0 * k;
            float down = extAt(p - vec3(0.0, 3.0, 0.0) * k) * 6.0 * k + extAt(p - vec3(0.0, 12.0, 0.0) * k) * 14.0 * k;
            vec3 light = probeLight(m.x / ext, DustAlbedo, toSun, away, up, down, dir, SunDir, SunLight, SkyLight);
            float a = 1.0 - exp(-tau);
            float air = Shown > 0.5 ? probeAir(Air, ts, dir.y) : 1.0;
            L += T * a * air * light;
            H += T * a * (1.0 - air);
            T *= 1.0 - a;
            tauAll += tau;
            tw += ts * tau;
        }
        t += dt;
    }
    if (Shown > 0.5) L = probeShown(L, max(1.0 - T - H, 0.0)) + H * probeAirLightOf(dir, AirSky, AirFog);
    fragColor = vec4(L, T);
    fragStats = vec4(tauAll, tauAll, tauAll > 0.0 ? tw / tauAll : 0.0, 1.0);
}
