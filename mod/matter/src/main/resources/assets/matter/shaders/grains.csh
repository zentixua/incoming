#include common
#include page
#include vel
#include source
#include waves
layout(binding = 9) uniform sampler3D NOISE;
#define FIELDS
#include bank
#include thrown
#include torn
// Grains: what carries the shape of a throwing front's dust below the cells (Grains.java). They lie in the ground round the eye on a lattice that repeats, wake as its ring passes over them, and go with the
// solved air. A cell mixes the dust with its neighbours at every step, a grain never does. They give no matter: the cells hold all of it, the grains only say how it lies inside a cell (gather.csh).
layout(local_size_x = 64) in;
layout(std430, binding = 3) buffer Grain { uvec4 of[]; };          // place, bits of floats; age in 1/4000 s, 0: asleep | weight, 1/64 | a chance of its own
layout(std430, binding = 7) buffer Counts { uint sum[]; };         // of one window, 1/256
uniform ivec4 LATTICE; uniform float SPACE;                         // so many across, up; the first of the level; the level. Metres between them
// 0: those awake go on by a step, 1: they are added into their window, 2: the ring wakes them; 3, 4: the lists are begun and their groups counted; 5: all that are awake are listed (a kept state)
uniform int WHAT;
// A list of those awake for each level, two times over, the step's old one and its new one. Asleep ones between them cost as much as awake ones, for a card works in blocks of 32 and 64.
// head: groups, 1, 1 (glDispatchComputeIndirect) and how many, by half and level. LISTS: the half that is read and the one that is written; ALL: places in one
layout(std430, binding = 4) buffer Awake { uvec4 head[8]; uint awake[]; };
uniform int ALL; uniform ivec2 LISTS;
shared uint many, start;
uniform vec3 EYE; uniform float FAR;                                // farther than this from the eye, across, one sleeps again
uniform vec4 WINDOW; uniform ivec3 SIDE;                            // low corner, cell; cells
const float AGES = 4000.;
// Of the light ones only so many live, each for its neighbours too: nearly half of all had a thirtieth of the dust between them. 1/64
#ifndef LIGHT_
#define LIGHT_ 24.
#endif
// Seconds a grain lives, by its chance: they go one by one, and the shape with them passes to the cells' own
const vec2 LIVES = vec2(4., 8.);
// presentation: after so many seconds a grain has done its work on the face, and the next wave may have it
const float AGAIN = 1.;
// presentation: whirls narrower than the cells hold, by where the grain was born, so a pattern goes with the dust and not over it: width, m, speed, m/s, turn, rad/s
const vec3 SMALL_[3] = vec3[3](vec3(3.1, 5., 4.), vec3(1.65, 3.75, 7.), vec3(.86, 2.5, 11.));
const int WAVES_ = 7;
// The same for all grains of a lattice, so once for a group of 64: each grain reckoned the hashes and turns of up to 21 of them anew. xyz: turns a metre, w: where it begins; xyz: which way it blows, m/s, w: its turn, rad/s
shared vec4 ways[3 * WAVES_], blows[3 * WAVES_];
int whirling() { return LATTICE.w == 0 ? 3 : LATTICE.w == 1 ? 2 : LATTICE.w == 2 ? 1 : 0; }
void whirl(int n, float period) {
        int g = n / WAVES_, i = n % WAVES_; vec3 r = vec3(uhash(301 + g, ivec3(i, 0, 0)), uhash(302 + g, ivec3(i, 1, 0)), uhash(303 + g, ivec3(i, 2, 0))); float z = 2. * r.x - 1., a = 6.2832 * r.y, o = sqrt(1. - z * z);
        vec3 k = vec3(o * cos(a), z, o * sin(a)) * (.75 + .6 * r.z) / SMALL_[g].x; k.xz = floor(k.xz * period + .5) / period;       // whole waves in the lattice's period
        vec3 s = normalize(cross(k, vec3(sin(9. * r.z), cos(7. * r.x), sin(5. * r.y + 1.))));
        ways[n] = vec4(k, r.x + r.z); blows[n] = vec4(s * SMALL_[g].y, r.y > .5 ? SMALL_[g].z : -SMALL_[g].z);
}
vec3 whirls(vec3 born, float age) {
    vec3 v = vec3(0); float e = min(age / .12, 1.) / (1. + 2. * max(age - .55, 0.)); int all = WAVES_ * whirling();
    for (int n = 0; n < all; n++) v += blows[n].xyz * sin(6.2832 * (dot(ways[n].xyz, born) + ways[n].w) + blows[n].w * age);
    return v * e * sqrt(2. / float(WAVES_));
}
bool open_(vec3 p) { int b = finest(0, p); return b < 0 || texelFetch(A, tex(b, ivec3(floor(p / CELL[br[b].org.w])) - br[b].org.xyz * 16), 0).w > 0.; }
vec3 air(vec3 p) { int b = finest(0, p); return b < 0 ? vec3(0) : velAt(U, b, p / CELL[br[b].org.w] - vec3(br[b].org.xyz) * 16.); }
// presentation: shreds narrower than the cells ever hold, a tenth of a crest to a fiftieth, longer along the front's way than across it (q: the place as lying() has it), with clear air between them: as in the accepted prototype each is a property of the dust, given at its birth
float shreds(vec3 x, vec2 q, float at, float top, float cell) {
    vec4 told = 1. - smoothstep(vec4(.35), vec4(.8), cell / (top * vec4(.19, .09, .045, .02))); vec3 y = vec3(1., .6, 1.) * x / top;
    vec4 n = vec4(unoise(86, y / .19), .5 * unoise(87, y / .09) + .5 * unoise(88, vec3(q.x, x.y, q.y) / (.09 * top)), told.z > 0. ? unoise(89, y / .045) : .5, told.w > 0. ? unoise(79, y / .02) : .5) - .5;
    return .06 + 1.9 * smoothstep(-.12, .14, dot(told * n, vec4(.5, .5, .35, .25)));
}
bool up_(uint i) { return (of[i].w & 0xffffu) != 0u; }
bool go(uint i, bool wakes) {
    int n = int(i) - LATTICE.z, across = LATTICE.x; if (n >= across * across * LATTICE.y) return false;
    ivec3 q = ivec3(n % across, n / (across * across), n / across % across); vec3 chance = vec3(uhash(311 + LATTICE.w, q), uhash(312 + LATTICE.w, q), uhash(313 + LATTICE.w, q));
    vec2 home = (vec2(q.xz) + chance.xz) * SPACE; float period = float(across) * SPACE; uvec4 g = of[i]; vec3 p; float age = float(g.w & 0xffffu) / AGES, dt = DT, weight = float(g.w >> 16 & 0xffu);
    float up = (float(q.y) + chance.y) / float(LATTICE.y);
    // the ring of a later wave takes those that have been awake for a while too, or it found none free for the seconds they live. Such a one is in the list already
    bool again = age > AGAIN; if (wakes ? age > 0. && !again : age == 0.) return false;
    if (wakes) {
        vec2 at = home + period * floor((EYE.xz - home) / period + .5); bool woke = false;
        for (int k = 0; k < WAVES && !woke; k++) {
            vec2 a = at - WAT[k].xy; float r = length(a); if (r >= WAT[k].z) continue;
            // it wakes as the edge of the dust passes, at its share of a height that is still nothing, and goes up with the law
            vec4 way = course(k, r), th = thrown(k, r); if (th.y <= 0. || WAGE[k].y < way.x) continue;
            vec3 w_ = field(k, a); float speed = ran(k, r), when = comes(way, speed, w_, th.z); if (WAGE[k].x >= when || WAGE[k].y < when) continue;
            int kind; vec4 l = ground(k, a, kind); if (l.y + l.z <= 0.) continue;
            // where the bank reaches down into a valley they lie as thick, each for so much more of it
            float law_ = max(filled(1e6, th.z, w_), .5), under_, level_; { vec2 lies_ = lands(k, a); level_ = lies_.x; under_ = under(th.z, lies_); } float all_ = tall(law_, level_, l.x, under_), thick = gives(under_) * max(all_ / law_, VEIL);
            // its lump is that of the place it will have on the crest: by its height of now all of them would lie flat at the foot
            vec2 z = lying(a, k); p = vec3(at.x, l.x + up * all_, at.y); weight = clamp(64. * thick * clump(p, z, up, th.z, WINDOW.w) * shreds(p, z, up, th.z, WINDOW.w), 1., 255.);
            p.y = l.x + up * tall(filled((WAGE[k].y - when) * speed, th.z, w_), level_, l.x, under_);
            if (weight < LIGHT_) { if (fract(5.7 * chance.x + 3.1 * chance.y + chance.z) * LIGHT_ >= weight) return false; weight = LIGHT_; } dt = clamp(WAGE[k].y - when, 1e-3, DT); age = 0.; woke = true;
        }
        if (!woke) return false;
    } else {
        p = uintBitsToFloat(g.xyz);
        // on the face it climbs: at its age the bank stands so high, and it at its share of that. After the crest it goes with the air alone
        if (age < .6) for (int k = 0; k < WAVES; k++) {
            vec2 a = p.xz - WAT[k].xy; float r = length(a); if (r >= WAT[k].z) continue; vec4 way = course(k, r), th = thrown(k, r); if (th.y <= 0. || WAGE[k].y < way.x) continue;
            vec3 w_ = field(k, a); float speed = ran(k, r), when = comes(way, speed, w_, th.z); p.y += up * (filled((WAGE[k].y - when) * speed, th.z, w_) - filled((WAGE[k].x - when) * speed, th.z, w_));
        }
    }
    vec3 v = air(p), small_ = whirls(vec3(home.x, float(q.y) / float(LATTICE.y) * 20., home.y), age); v = air(p + .5 * dt * v) + small_;
    vec3 to = p + v * dt; if (!open_(to)) to = p; age += dt;
    if (age > mix(LIVES.x, LIVES.y, chance.y) || any(greaterThan(abs(to.xz - EYE.xz), vec2(FAR)))) { of[i] = uvec4(0); return false; }
    of[i] = uvec4(floatBitsToUint(to), uint(age * AGES + .5) | uint(weight) << 16);
    return !(wakes && again);
}
void add(uint i) {
    uvec4 g = of[i]; float age = float(g.w & 0xffffu) / AGES; if (age == 0.) return;
    vec3 x = (uintBitsToFloat(g.xyz) - WINDOW.xyz) / WINDOW.w - .5, f = floor(x); ivec3 c = ivec3(f); f = x - f; if (any(lessThan(c, ivec3(0))) || any(greaterThanEqual(c, SIDE - 1))) return;
    float m = float(g.w >> 16 & 0xffu) * 4. * min(age / .05, 1.);
    for (int n = 0; n < 8; n++) { ivec3 o = oct(n), a = c + o; vec3 w = mix(1. - f, f, vec3(o)); atomicAdd(sum[(a.z * SIDE.y + a.y) * SIDE.x + a.x], uint(m * w.x * w.y * w.z + .5)); }
}
void main() {
    uint id = gl_LocalInvocationIndex, n = gl_GlobalInvocationID.x;
    int h = 4 * LISTS.y + int(min(n, 3u));
    if (WHAT == 3) { if (n < 4u) head[h] = uvec4(0, 1, 1, 0); return; }
    if (WHAT == 4) { if (n < 4u) head[h].x = (head[h].w + 63u) / 64u; return; }
    if (WHAT != 1 && int(id) < WAVES_ * whirling()) whirl(int(id), float(LATTICE.x) * SPACE);
    if (id == 0u) many = 0u;
    memoryBarrierShared(); barrier();
    bool old = WHAT < 2, mine = n < (old ? head[4 * LISTS.x + LATTICE.w].w : uint(LATTICE.x * LATTICE.x * LATTICE.y)); uint i = 0u; if (mine) i = old ? awake[uint(LISTS.x * ALL + LATTICE.z) + n] : n + uint(LATTICE.z);
    if (WHAT == 1) { if (mine) add(i); return; }
    bool up = mine && (WHAT == 5 ? up_(i) : go(i, WHAT == 2)); uint at = up ? atomicAdd(many, 1u) : 0u;
    // the list is written by whole groups: one count for 64
    memoryBarrierShared(); barrier();
    if (id == 0u && many > 0u) start = atomicAdd(head[4 * LISTS.y + LATTICE.w].w, many);
    memoryBarrierShared(); barrier();
    if (up) awake[uint(LISTS.y * ALL + LATTICE.z) + start + at] = i;
}
