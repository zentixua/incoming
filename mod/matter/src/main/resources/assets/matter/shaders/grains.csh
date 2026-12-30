#include common
#include page
#include vel
#include source
#include waves
#include thrown
#include torn
// Grains: what carries the shape of a throwing front's dust below the cells (Grains.java). They lie in the ground round the eye on a lattice that repeats, wake as the face of the roll reaches their height, and go with the
// solved air. A cell mixes the dust with its neighbours at every step, a grain never does. They give no matter: the cells hold all of it, the grains only say how it lies inside a cell (gather.csh).
layout(local_size_x = 64) in;
layout(std430, binding = 3) buffer Grain { uvec4 of[]; };          // place, bits of floats; age in 1/4000 s, 0: asleep | weight, 1/64 | a chance of its own
layout(std430, binding = 7) buffer Counts { uint sum[]; };         // of one window, 1/256
uniform int WHAT, FIRST;                                            // 0: they wake and go on by a step, 1: they are added into their window
uniform ivec4 LATTICE; uniform float SPACE;                         // so many across, up; the first of the level; the level. Metres between them
uniform vec3 EYE; uniform float FAR;                                // farther than this from the eye, across, one sleeps again
uniform vec4 WINDOW; uniform ivec3 SIDE;                            // low corner, cell; cells
const float AGES = 4000.;
// Seconds a grain lives, by its chance: they go one by one, and the shape with them passes to the cells' own
const vec2 LIVES = vec2(4., 8.);
// presentation: whirls narrower than the cells hold, by where the grain was born, so a pattern goes with the dust and not over it: width, m, speed, m/s, turn, rad/s
const vec3 SMALL_[3] = vec3[3](vec3(3.1, 5., 4.), vec3(1.65, 3.75, 7.), vec3(.86, 2.5, 11.));
const int WAVES_ = 7;
vec3 whirls(vec3 born, float period, float age, int most) {
    vec3 v = vec3(0); float e = min(age / .12, 1.) / (1. + 2. * max(age - .55, 0.));
    for (int g = 0; g < most; g++) for (int i = 0; i < WAVES_; i++) {
        vec3 r = vec3(uhash(301 + g, ivec3(i, 0, 0)), uhash(302 + g, ivec3(i, 1, 0)), uhash(303 + g, ivec3(i, 2, 0))); float z = 2. * r.x - 1., a = 6.2832 * r.y, o = sqrt(1. - z * z);
        vec3 k = vec3(o * cos(a), z, o * sin(a)) * (.75 + .6 * r.z) / SMALL_[g].x; k.xz = floor(k.xz * period + .5) / period;       // whole waves in the lattice's period
        vec3 s = normalize(cross(k, vec3(sin(9. * r.z), cos(7. * r.x), sin(5. * r.y + 1.))));
        v += s * SMALL_[g].y * sin(6.2832 * (dot(k, born) + r.x + r.z) + SMALL_[g].z * (r.y > .5 ? age : -age));
    }
    return v * e * sqrt(2. / float(WAVES_));
}
bool open_(vec3 p) { int b = finest(0, p); return b < 0 || texelFetch(A, tex(b, ivec3(floor(p / CELL[br[b].org.w])) - br[b].org.xyz * 16), 0).w > 0.; }
vec3 air(vec3 p) { int b = finest(0, p); return b < 0 ? vec3(0) : velAt(U, b, p / CELL[br[b].org.w] - vec3(br[b].org.xyz) * 16.); }
// presentation: shreds narrower than the cells ever hold, a tenth of a crest to a fiftieth, longer along the front's way than across it, with clear air between them: as in the accepted prototype each is a property of the dust, given at its birth
float shreds(vec3 x, vec2 q, float at, float top, float cell) {
    vec4 told = 1. - smoothstep(vec4(.35), vec4(.8), cell / (top * vec4(.19, .09, .045, .02))); float lean = 1.7 * at * top; vec2 l = q * (1. + lean / max(length(q), 1.)); vec3 y = vec3(1., .6, 1.) * x / top;
    vec4 n = vec4(unoise(86, y / .19), .5 * unoise(87, y / .09) + .5 * strips(88, l, .09 * top, .3 * top), told.z > 0. ? unoise(89, y / .045) : .5, told.w > 0. ? unoise(79, y / .02) : .5) - .5;
    return .06 + 1.9 * smoothstep(-.12, .14, dot(told * n, vec4(.5, .5, .35, .25)));
}
void go(uint i) {
    int n = int(i) - LATTICE.z, across = LATTICE.x; if (n >= across * across * LATTICE.y) return;
    ivec3 q = ivec3(n % across, n / (across * across), n / across % across); vec3 chance = vec3(uhash(311 + LATTICE.w, q), uhash(312 + LATTICE.w, q), uhash(313 + LATTICE.w, q));
    vec2 home = (vec2(q.xz) + chance.xz) * SPACE; float period = float(across) * SPACE; uvec4 g = of[i]; vec3 p; float age = float(g.w & 0xffffu) / AGES, dt = DT, weight = float(g.w >> 16 & 0xffu);
    if (age == 0.) {
        vec2 at = home + period * floor((EYE.xz - home) / period + .5); bool woke = false;
        for (int k = 0; k < WAVES && !woke; k++) {
            vec2 a = at - WAT[k].xy; float r = length(a); if (r >= WAT[k].z) continue;
            vec4 th = thrown(k, r); if (th.y <= 0.) continue; float come = course(k, r).x, one = throws(th); vec2 s = (WAGE[k].xy - come) / one; if (s.y <= 0. || s.x > 2.) continue;
            s -= late(a, th.z, WINDOW.w); if (s.y <= 0.) continue;
            float high = stands(a, th.z, 0.), up = (float(q.y) + chance.y) / float(LATTICE.y) * FACE, y = up * high * th.z, round_ = ROUND_ * (course(k, r + th.z).x - come) / one;
            float when = round_ * (1. - sqrt(1. - up * up)) + .5 * COMES + APART * smoothstep(.1, .35, up) * max(unoise(85, vec3(a, y).xzy / (vec3(.35, .22, .35) * th.z)) - .3, 0.);
            if (s.x >= when || s.y < when) continue;
            int kind; vec4 l = ground(k, a, kind); if (l.y + l.z <= 0.) continue;
            p = vec3(at.x, l.x + y, at.y); weight = clamp(64. * clump(p, a, up, th.z, WINDOW.w) * shreds(p, a, up, th.z, WINDOW.w), 1., 255.); dt = clamp((s.y - when) * one, 1e-3, DT); woke = true;
        }
        if (!woke) return;
    } else p = uintBitsToFloat(g.xyz);
    vec3 v = air(p), small_ = whirls(vec3(home.x, float(q.y) / float(LATTICE.y) * 20., home.y), period, age, LATTICE.w == 0 ? 3 : LATTICE.w == 1 ? 2 : LATTICE.w == 2 ? 1 : 0); v = air(p + .5 * dt * v) + small_;
    vec3 to = p + v * dt; if (!open_(to)) to = p; age += dt;
    if (age > mix(LIVES.x, LIVES.y, chance.y) || any(greaterThan(abs(to.xz - EYE.xz), vec2(FAR)))) { of[i] = uvec4(0); return; }
    of[i] = uvec4(floatBitsToUint(to), uint(age * AGES + .5) | uint(weight) << 16);
}
void add(uint i) {
    uvec4 g = of[i]; float age = float(g.w & 0xffffu) / AGES; if (age == 0.) return;
    vec3 x = (uintBitsToFloat(g.xyz) - WINDOW.xyz) / WINDOW.w - .5, f = floor(x); ivec3 c = ivec3(f); f = x - f; if (any(lessThan(c, ivec3(0))) || any(greaterThanEqual(c, SIDE - 1))) return;
    float m = float(g.w >> 16 & 0xffu) * 4. * min(age / .05, 1.);
    for (int n = 0; n < 8; n++) { ivec3 o = oct(n), a = c + o; vec3 w = mix(1. - f, f, vec3(o)); atomicAdd(sum[(a.z * SIDE.y + a.y) * SIDE.x + a.x], uint(m * w.x * w.y * w.z + .5)); }
}
void main() { uint i = gl_GlobalInvocationID.x + uint(LATTICE.z) + uint(FIRST); if (WHAT == 0) go(i); else if (i < uint(LATTICE.z + LATTICE.x * LATTICE.x * LATTICE.y)) add(i); }
