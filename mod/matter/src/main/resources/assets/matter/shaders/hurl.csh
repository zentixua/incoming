#include common
#include cells
#include vel
#include source
#include waves
#include thrown
// What a front that throws does to the air: the great roll that runs with it (thrown.glsl). The flow is the roll's own air and what churns in it. The first is a law, set anew at each step at its new place; the second alone is
// left to the engine: carried by both, turned by the whirls' push, solved by the pressure. After its last throw the roll is gone, and the air behind it goes on by the air's own laws, with the dust's weight on it
layout(rgba16f, binding = 0) uniform image3D O;
layout(binding = 2) uniform sampler3D S;
// The slope of a smooth noise of values 0 to 1
vec3 slope(int seed, vec3 p) {
    vec3 i = floor(p), f = p - i, w = f * f * (3. - 2. * f), d = 6. * f * (1. - f), g = vec3(0);
    for (int n = 0; n < 8; n++) { vec3 o = vec3(oct(n)), a = mix(1. - w, w, o), b = (2. * o - 1.) * d; g += vec3(b.x * a.y * a.z, a.x * b.y * a.z, a.x * a.y * b.z) * uhash(seed, ivec3(i) + oct(n)); }
    return g;
}
// presentation: whirls two crests to a fifth of one wide, each about as strong as the next, by the reference's: they turn whole billows over, up and down, and go on after the roll: the mass behind the crest lives. Without a source of
// their own, or the pressure would undo them. Two sets, that take turns TURNS times a throw: so a place is driven round, and not one way for ever
const float TURNS = 2.4;
void eddies(vec3 x, float top, float cell, out vec3 one, out vec3 two) {
    one = two = vec3(0);
    for (int k = 0; k < 3; k++) {
        float wide = top * exp2(-float(k)), told = 1. - smoothstep(.35, .7, cell / wide); if (told <= 0.) continue;        // cells near half a whirl wide cannot tell it: there it only mixed
        vec3 p = x / wide, a = slope(97 + 3 * k, p), b = slope(98 + 3 * k, p), d = slope(99 + 3 * k, p); told *= 3.1 * exp2(-.2 * float(k));
        one += told * cross(a, b); two += told * cross(b, d);
    }
}
// presentation: how fast they are at the edge (its dust bursts up in lobes) and behind it, in throws, and how soon the air has their speed, times a throw. When behind the front they begin to end and have ended, throws: the reference's mass churns at
// 11 to 18 m/s of a throw of 50 for as long as it is seen, ours has to stand as still haze a quarter of a minute later.
// The air is drawn to their speed and never past it, so a step of any length gives the same. A bare push had no end: in cells of a metre nothing slows the air, and by the eye the dust stood up as a hill over a head thirty metres up
const float BURSTS = .8, STIRS = .62, RUSH = 7.; const vec2 SPENT = vec2(3., 6.);
// How fast what is not the roll's own dies in it, times a throw: at the front the air is met between two steps, and what the solver makes of that jump carried the whole mass on at 27 m/s
const float DIES = 2.;
// presentation: the mass is held to its place's own height (stands): dust over it comes down as by its weight, dust under it is driven on up, so many times a throw, by the way it has to go and never as for more than MOST_ crests; what is over it is stirred no
// more. Stopped at one height for all, the mass ended in a lid cut with a ruler. It is dust that is held, not the clear air over it, and within bounds: without them it pumped a circulation of the whole mass and drove its top on at a hundred metres a second. It ends within these throws (HOLDS), as the weight of the dust takes over: held on, places side by side with other heights drove the air up and down between them, and by the eye, in
// cells of a metre, the dust stood up in a steep hill of streaks and went over a head thirty metres up
const float FALLS = 1.6, TAKES = 6., MOST_ = .3; const vec2 LID = vec2(1., 1.6), HOLDS = vec2(1.2, 2.4);
// presentation: how much of it is left at the ground, all of it from CALM crests up: air driven down to the ground swept it bare for ten metres round, and who stood there saw the sky through the hole
const float LEAST = .12, CALM = .45;
// How open the four sides of a cell are, and so how freely the air there goes with the roll as over open ground: beside walls it had only slits to leave by and shot out of a yard at 480 m/s, of 240 in the open
float roomy(ivec3 t, vec4 open) { float f = dot(vec4(open.xz, texelFetch(A, t + ivec3(1, 0, 0), 0).x, texelFetch(A, t + ivec3(0, 0, 1), 0).z), vec4(.25)); f *= f; return f * f; }
// presentation: the weight of the dust such a front raised, m/s2 by its extinction: near a kilogram on a square metre of ten to fifteen depths outweighs the air by .65 (est.), taken threefold; no more than free fall. Without it
// the whirls carried the layer up for as long as they turned, to twice the crest in ten seconds, and it hid the stem. It counts once the roll is by, so many seconds after the front, till the whirls are spent, up to four crests high and
// farther than so many crests from the burst: the cloud and its stem have a law of their own (force.csh)
const float HEAVY = 2.; const vec2 LADEN = vec2(14, 22), OFF = vec2(10, 30);
void main() {
    cell(); if (none() || covered()) return; ivec3 t = tex(bi, c); vec4 open = texelFetch(A, t, 0), u; vec3 h = CELL[br[bi].org.w], x = pos(bi, vec3(c) + .5); bool any_ = false; float sky = -1.; if (open.w <= 0.) return;
    float laden = 0., held = 0.; if (only < 0 || only == 1) { vec4 s0 = texelFetch(S, t, 0), s1 = texelFetch(S, t - ivec3(0, 1, 0), 0); laden = .5 * HEAVY * (s0.y + s0.z + s1.y + s1.z); held = smoothstep(.01, .08, laden / HEAVY); laden /= 1. + laden / 9.81; }
    for (int k = 0; k < WAVES; k++) {
        vec2 q = x.xz - WAT[k].xy; float r = length(q); if (r >= WAT[k].z) continue;
        vec4 th = thrown(k, r), cs = course(k, r); if (th.y <= 0.) continue;
        float since = WAGE[k].y - cs.x, one = throws(th); if (since <= -h.x / 50.) continue;
        int n; float y = over(x.y, ground(k, q, n).x);
        if (laden > .001 && open.y > 0. && since > 0. && since < LADEN.y && r > OFF.x * th.z) {
            if (!any_) { u = imageLoad(O, t); any_ = true; }
            u.y -= DT * laden * smoothstep(HOLDS.x, HOLDS.y, since / one) * (1. - smoothstep(LADEN.x, LADEN.y, since)) * smoothstep(OFF.x, OFF.y, r / th.z) * (1. - smoothstep(3., 4., y / th.z));
        }
        if (since > SPENT.y * one || y > 4. * th.z + h.y || y < -h.y) continue;
        if (sky < 0.) sky = sight(bi, x, x + vec3(0, 16. * h.y, 0)); if (sky == 0.) continue;
        if (!any_) { u = imageLoad(O, t); any_ = true; }
        vec2 dir = q / max(r, 1.); float at = y / th.z, pace = paced(q, th.z), wait = late(q, th.z, h.x), s = since / one - wait, high = stands(q, th.z, max(s, 0.)), step_ = DT / one, gone = (WAGE[k].y - WAGE[k].x) / one;
        // the roll at the cell's sides, each at its own place: from the middle it stood half a cell too near on one side of the burst and too far on the other, and cells of 32 m rose for half a minute south of it and sank north
        vec2 e = vec2(.5 * h.x, 0), lo = vec2(course(k, length(q - e.xy)).x, course(k, length(q - e.yx)).x), hi = vec2(course(k, length(q + e.xy)).x, course(k, length(q + e.yx)).x);
        lo = (WAGE[k].yy - lo) / one - wait; hi = (WAGE[k].yy - hi) / one - wait;
        // a cell wider than a part of the roll holds its mean
        vec3 own = vec3(0);     // the roll's own air: the whirls are what the air has over it
        float told = 1. - smoothstep(.5, 1.5, h.y / th.z), room = roomy(t, open); if (told > 0. && min(min(lo.x, lo.y), min(hi.x, hi.y)) < LAST / pace) {
            float V = th.x * told, up_ = th.y * told, a = y / th.z, b = h.y / th.z; vec4 now;     // at the low x, low y, low z side
            now.x = rolled(lo.x * pace, a, high).x * dir.x * V; now.z = rolled(lo.y * pace, a, high).x * dir.y * V; vec2 mid = rolled(s * pace, a - .5 * b, high); now.y = mid.y * up_;
            // where the air of each side was a step ago, and the roll there: what the air now has over that is not the roll's
            vec3 was; float runs = dot(u.xz, dir) * step_ * (cs.x - course(k, max(r - th.z, 1.)).x) / th.z, down = min(u.y * DT / th.z, a);
            was.x = rolled((lo.x - gone + runs) * pace, a - down, high).x * dir.x * V; was.z = rolled((lo.y - gone + runs) * pace, a - down, high).x * dir.y * V; was.y = rolled((s - gone + runs) * pace, a - .5 * b - down, high).y * up_;
            for (int i = 0; i < 3; i++) if (open[i] > 0. && (only < 0 || i == only)) { float age_ = i == 0 ? lo.x : i == 1 ? s : lo.y; if (age_ < 0.) continue; u[i] = mix(u[i], now[i] + (u[i] - was[i]) * clamp(age_ / .12, 0., 1.) * exp(-DIES * step_), room); own[i] = now[i] * room; }
            // the roll's air has sources and sinks, for the pressure of its front is not told: just what its sides differ by goes in and comes out, or the engine's pressure would undo it
            if (only < 0) {
                vec3 far_ = vec3(rolled(hi.x * pace, a, high).x * dir.x * V, rolled(s * pace, a + .5 * b, high).y * up_, rolled(hi.y * pace, a, high).x * dir.y * V);
                u.w += room * dot((far_ - now.xyz) / h, vec3(1));
            }
        }
        if (s <= 0.) continue;
        float edge = BURSTS * smoothstep(0., .1, s) * (1. - smoothstep(.28, .46, s)), stirs = max(edge, STIRS * smoothstep(.2, .45, s) * (1. - smoothstep(SPENT.x, SPENT.y, s))), lid = 1. - smoothstep(LID.x, LID.y, at / high);
        if (stirs > 0. && lid > 0.) {
            vec3 e1, e2; eddies(x, th.z, h.x, e1, e2); float turn = TURNS * WAGE[k].y / one, drawn = 1. - exp(-RUSH * step_);
            vec3 whirl = stirs * lid * mix(LEAST, 1., smoothstep(0., CALM, at)) * sqrt(roomy(t, open)) * th.x * (e1 * cos(turn) + e2 * sin(turn));
            for (int i = 0; i < 3; i++) if (open[i] > 0. && (only < 0 || i == only)) { float has = u[i] - own[i]; if ((whirl[i] - has) * whirl[i] > 0.) u[i] += (whirl[i] - has) * drawn; }
        }
        float off = at - .95 * high, near_ = smoothstep(.45, .75, at / high) * smoothstep(.3, .7, s) * (1. - smoothstep(HOLDS.x, HOLDS.y, s));
        if (held * near_ > 0. && open.y > 0. && (only < 0 || only == 1)) { float to = -FALLS * clamp(off, -MOST_, MOST_) * th.y; if (off * (u.y - to) > 0.) u.y += (to - u.y) * held * near_ * min(TAKES * step_, 1.); }
    }
    if (any_) imageStore(O, t, unrounded(u, t));
}
