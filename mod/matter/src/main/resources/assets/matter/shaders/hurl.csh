#include common
#include cells
#include vel
#include source
#include waves
#include thrown
// What a front that throws does to the air as it passes: while its ring is over a place, it sets the air of the layer going ahead and whirling, once; then a hump runs along under the layer, which lifts the dust from the foot of the face
// over the crest and lets it down behind. After that the layer tears and settles by the air's own law, under the weight of its dust and its drag on the ground
layout(rgba16f, binding = 0) uniform image3D O;
layout(binding = 2) uniform sampler3D S;
// presentation: AHEAD, UP: speed of the ring's air in parts of the throw; WHIRLS: of its whirls; GRIP: the share of it the air takes in a step; DRAG: how fast the dusty layer loses its way, by the time the wind blows
// The motion the hump gives the layer over it, at an age and height (crests): ahead in parts of the throw, and up in crests in the time the wind blows. Up it is one from WHOLE of a crest to the dust's top, so little air has to come in, and is spent at twice that height.
// The air gets it as its place on the way changes, and with it as much room as that motion needs (u.w below): by a push alone the pressure undid it, by room alone it ran out behind and blew the dust back from the foot
// presentation: LIFTS: the few sweeps of the pressure leave about half of the way up (est., by the lab); RUNS, SPENT_: how fast ahead and till when: dust that went up and down as fast as along stood as round pillars, and only what is carried on is drawn out
const float WHOLE = .3, LIFTS = 1.3, RUNS = .8, SPENT_ = 1.5;
vec2 rides(float s, float y, float high) {
    if (s <= 0. || s >= CLIMBS + SETTLES) return vec2(0); vec2 h_ = hump(s, high); float n = max(y, 0.) / h_.x, up = n < 1. ? min(max(y, 0.) / WHOLE, 1.) : max(2. - n, 0.);
    return vec2(RUNS * max(1. - s / SPENT_, 0.) * smoothstep(2., 1., n), LIFTS * h_.y * up);
}
const float AHEAD = .6, UP = .4, WHIRLS = 1.1, GRIP = .8, DRAG = .45, WILD = 90.;
// presentation: the weight of the dust such a front raised, m/s2 by its extinction, never over free fall. It counts so many seconds after the front, up to four crests high and farther than so many crests
// from the burst: the cloud and its stem have a law of their own (force.csh)
const float HEAVY = 15.; const vec2 LADEN = vec2(14, 22), OFF = vec2(10, 30);
// The slope of a smooth noise of values 0 to 1
vec3 slope(int seed, vec3 p) {
    vec3 i = floor(p), f = p - i, w = f * f * (3. - 2. * f), d = 6. * f * (1. - f), g = vec3(0);
    for (int n = 0; n < 8; n++) { vec3 o = vec3(oct(n)), a = mix(1. - w, w, o), b = (2. * o - 1.) * d; g += vec3(b.x * a.y * a.z, a.x * b.y * a.z, a.x * a.y * b.z) * uhash(seed, ivec3(i) + oct(n)); }
    return g;
}
// Whirls about 1 strong, a half and a quarter of a crest wide: wider ones do not turn over while one looks, they only lift a hill. Without a source of their own, or the pressure would undo them. No place has more
// than 2: the product of two slopes has a long tail, and what stood in it rose as a tower.
vec3 eddies(vec3 x, float top, float cell, int seed) {
    vec3 p = x / (.5 * top), o = x / (.26 * top); vec2 told = 1. - smoothstep(.25, .55, cell / (vec2(.5, .26) * top));      // cells near half a whirl wide cannot tell it: there it only mixed
    vec3 e = 3. * told.x * cross(slope(97 + seed, p), slope(98 + seed, p)) + 2. * told.y * cross(slope(99 + seed, o), slope(100 + seed, o)); return e / sqrt(1. + .25 * dot(e, e));
}
// The same in the frame of what lies along the front's way (lying): gone: how far that air has been carried since the front was born, m. That frame turns nothing, so what it gives is the way in the world too
vec3 laid(vec2 q, int k, float y, float gone, float top, float cell, int seed) {
    vec2 l = lying(q, k) * (1. - gone / (LONG_ * max(length(q), 1.))); return eddies(vec3(l.x, y, l.y), top, cell, seed);
}
// presentation: the murk behind the front does not calm: whirls go on pushing the air of its dust, TURNS sets in turn in the time the wind blows, by STIRS throws in that time; from FROM on, they die at TO
const float TURNS = .7, STIRS = .5, FROM = .35, TO = 6.;
void main() {
    cell(); if (none() || covered()) return; ivec3 t = tex(bi, c); vec4 open = texelFetch(A, t, 0), u; vec3 h = CELL[br[bi].org.w], x = pos(bi, vec3(c) + .5); bool any_ = false; float sky = -1.; if (open.w <= 0.) return;
    vec4 s0 = texelFetch(S, t, 0); float dust = s0.y + s0.z, laden = 0.;
    if (only < 0 || only == 1) { vec4 s1 = texelFetch(S, t - ivec3(0, 1, 0), 0); laden = .5 * HEAVY * (dust + s1.y + s1.z); laden /= 1. + laden / 9.81; }
    for (int k = 0; k < WAVES; k++) {
        vec2 q = x.xz - WAT[k].xy; float r = length(q); if (r >= WAT[k].z) continue;
        vec4 th = thrown(k, r), cs = course(k, r); if (th.y <= 0.) continue;
        float since = WAGE[k].y - cs.x; if (since < -.01 * h.x || since > LADEN.y) continue;
        int n; float y = over(x.y, ground(k, q, n).x), at = y / th.z; if (at > 4. || y < -h.y) continue;
        if (!any_) { u = imageLoad(O, t); any_ = true; }
        float old = 1. - smoothstep(LADEN.x, LADEN.y, since), away = smoothstep(OFF.x, OFF.y, r / th.z), DTY = DT / cs.y;
        if (laden > .001 && open.y > 0.) u.y -= DT * laden * old * away * (1. - smoothstep(3., 4., at));
        if (dust > .001 && since > CLIMBS * cs.y && since < 4. * cs.y) { float e = 1. / (1. + DRAG * DTY * min(dust * 20., 1.) * (1. - smoothstep(1.5, 2.5, at))); if (only < 0 || only == 0) u.x *= e; if (only < 0 || only == 2) u.z *= e; }
        {
            float lifts = 1. - whole_(th, h.x), s = since / cs.y - late(q, th.z), step_ = (WAGE[k].y - WAGE[k].x) / cs.y, high = humps(q, th.z, k);
            if (lifts > 0. && s > -.5 * h.x / (cs.y * 50.) && s - step_ < CLIMBS + SETTLES) {
                if (sky < 0.) sky = sight(bi, x, x + vec3(0, 16. * h.y, 0));
                if (sky > 0.) {
                    vec2 dir = q / max(r, 1.); float unit = th.z / cs.y;
                    for (int a = 0; a < 3; a++) if (open[a] > 0. && (only < 0 || a == only)) {
                        vec2 qa = q; if (a != 1) qa[a >> 1] -= .5 * h.x; float sa = s + (cs.x - course(k, length(qa)).x) / cs.y, ya = (y - (a == 1 ? .5 * h.y : 0.)) / th.z;
                        vec2 now = rides(sa, ya, high), was = rides(sa - step_, ya, high);
                        u[a] += lifts * (a == 1 ? (now.y - was.y) * unit : (now.x - was.x) * th.x * dir[a >> 1]);
                    }
                    if (only < 0) {
                        // what the motion given needs, or the pressure would take it for a fault and undo it: by its difference over the cell, level and upright
                        float s0 = s + (cs.x - course(k, max(r - .5 * h.x, 0.)).x) / cs.y, s1 = s + (cs.x - course(k, r + .5 * h.x).x) / cs.y;
                        u.w += lifts * ((rides(s1, at, high).x - rides(s0, at, high).x) * th.x / h.x + (rides(s, at + .5 * h.y / th.z, high).y - rides(s, at - .5 * h.y / th.z, high).y) * unit / h.y);
                    }
                }
            }
        }
        float age = since / cs.y;
        if (age > FROM && age < TO && dust > .001 && at < 1.2) {
            float turn = age * TURNS, much = DTY * STIRS * min(dust * 20., 1.) * smoothstep(FROM, 2. * FROM, age) * (1. - smoothstep(.5 * TO, TO, age)) * (1. - smoothstep(.7, 1.2, at)); int n_ = 4 * int(turn);
            if (much > 0.) {
                vec3 e = min(th.x, WILD) * mix(laid(q, k, x.y, 0., th.z, h.x, n_), laid(q, k, x.y, 0., th.z, h.x, n_ + 4), smoothstep(0., 1., fract(turn)));
                for (int a = 0; a < 3; a++) if (open[a] > 0. && (only < 0 || a == only)) u[a] += much * e[a] * (a == 1 ? .3 : 1.);
            }
        }
        // each level side of the cell by its own place: taken from the middle the wave stood half a cell too near on one side of the burst and too far on the other
        for (int a = 0; a < 3; a++) {
            if (open[a] <= 0. || (only >= 0 && a != only)) continue;
            vec2 qa = q; if (a != 1) qa[a >> 1] -= .5 * h.x; float ra = max(length(qa), 1.), s = (WAGE[k].y - course(k, ra).x) / cs.y - late(qa, th.z), step_ = (WAGE[k].y - WAGE[k].x) / cs.y;
            float in_ = clamp((min(s, LASTS + step_) - max(s - step_, 0.)) / step_, 0., 1.); if (in_ <= 0.) continue;
            float high = max(mix(FOOT, STAMPED * stands(qa, th.z, k), whole_(th, h.x)) * th.z, h.y), ya = y - (a == 1 ? .5 * h.y : 0.), low = clamp((high - ya) / h.y + .5, 0., 1.); if (low <= 0.) continue;
            if (sky < 0.) sky = sight(bi, x, x + vec3(0, 16. * h.y, 0)); if (sky == 0.) break;
            // the whirls ride with the air they are given to; uneven, by lumps a third of a crest wide
            vec3 dir = vec3(qa.x, 0, qa.y) / ra, p = x - (dir * AHEAD * th.x) * WAGE[k].y; float lump = clamp(1. + 2.4 * (unoise(99, p / (.35 * th.z)) - .5), .2, 1.5);
            float to = dir[a] * AHEAD * th.x * (lump - 1. + whole_(th, h.x)) + dir[a] * RUNS * th.x * (1. - whole_(th, h.x)) + (a == 1 ? UP * th.y * lump * whole_(th, h.x) + (1. - whole_(th, h.x)) * u.y : 0.) + WHIRLS * (a == 1 ? .2 : 1.) * min(th.x, WILD) * laid(qa, k, x.y, AHEAD * th.x * WAGE[k].y, th.z, h.x, 0)[a];
            u[a] += (to - u[a]) * GRIP * in_ * low;
        }
    }
    if (any_) imageStore(O, t, unrounded(u, t));
}
