#include common
#include cells
#include vel
#include source
#include waves
#include thrown
// What a front that throws does to the air as it passes: under open sky drives it ahead along the ground, then swells under it in tongues, which lift what is over them; everywhere stops what still rises over the crest.
// Then the wind behind the front carries what it raised on and churns it. The times are parts of what its wind blows there, by a film's wave of dust followed picture by picture: ahead to .4, up to .45,
// after that the dust goes on at a third of the edge's throw and turns over as it goes
layout(rgba16f, binding = 0) uniform image3D O;
layout(binding = 2) uniform sampler3D S;
const float HOLDS = 17., SWELLS = 2.;   // presentation: how fast the air takes the wind's speed, in parts of that time; how much of the swell goes up and not aside
// presentation: the wall stands at its crest and does not grow over it, as the film's does: air that still rises there is stopped so fast, for so long. Left to itself
// the thrown air carried the dust to twice the crest within two seconds, and a wave that passes under an eye hid all it saw
// presentation: how fast the air takes the wind behind the front, in parts of its time; how long that wind blows and how fast it dies (a real one is over in half of it, and the dust stood still
// where the film's rolls on); what is left of it at the ground; how strong its whirls are, in parts of the front's speed, of which they take no more than so much, m/s: close to a great burst they would else be faster than its own wind
const float KEEPS = 20., BLOWS = 3.2, FADES = 1.6, DRAG = .6, STIRS = 1.2, WILD = 45.;
// The slope of a smooth noise of values 0 to 1
vec3 slope(int seed, vec3 p) {
    vec3 i = floor(p), f = p - i, w = f * f * (3. - 2. * f), d = 6. * f * (1. - f), g = vec3(0);
    for (int n = 0; n < 8; n++) { vec3 o = vec3(oct(n)), a = mix(1. - w, w, o), b = (2. * o - 1.) * d; g += vec3(b.x * a.y * a.z, a.x * b.y * a.z, a.x * a.y * b.z) * uhash(seed, ivec3(i) + oct(n)); }
    return g;
}
// The same, and w: the noise less its mean
vec4 noised(int seed, vec3 p) {
    vec3 i = floor(p), f = p - i, w = f * f * (3. - 2. * f), d = 6. * f * (1. - f); vec4 v = vec4(0, 0, 0, -.5);
    for (int n = 0; n < 8; n++) { vec3 o = vec3(oct(n)), a = mix(1. - w, w, o), b = (2. * o - 1.) * d; v += vec4(b.x * a.y * a.z, a.x * b.y * a.z, a.x * a.y * b.z, a.x * a.y * a.z) * uhash(seed, ivec3(i) + oct(n)); }
    return v;
}
// Whirls about 1 strong, most of them nearly as wide as the crest is high: they turn whole billows over, where smaller ones only smear them. Without a source of their own, or the pressure would undo them
vec3 eddies(vec3 x, float top, float cell) {
    vec3 p = x / (.8 * top), o = x / (.3 * top); vec2 told = 1. - smoothstep(.2, .45, cell / (vec2(.8, .3) * top));      // cells near half a whirl wide cannot tell it: there it only mixed
    return 3.8 * told.x * cross(slope(97, p), slope(98, p)) + 1.4 * told.y * cross(slope(99, o), slope(100, o));
}
// presentation: the great rolls of the layer: air under a wind lies down in rolls along its way, and a slower one turns over across it. Each is closed in the layer: a vector potential that is nothing at the ground and at LID crests,
// so nothing goes up or down through either; whirls cut off at the layer's top by their speed drew clear air down through it to the ground, and closed over the dust's top, at 1.2 crests, they turned the clear air there in with it. WIDE crests wide, LONG times as long along the way. ROLLS: how strong, in parts of the front's speed
const float PI = 3.14159265, ROLLS = .09, LID = .8, WIDE = 1.5, LONG = 5., OVER = .3, LESS = .5;
// By the direction from the burst and not by x and z, or they could not be drawn out along the way: as many round a circle as it holds at a power of two of its radius
vec3 rolls(vec2 q, float r, float gone, float at, float top, float cell) {
    float t = at / LID, up = sin(PI * t), turn = PI * sin(2. * PI * t) * WIDE / LID; if (t >= 1. || r < 3. * WIDE * top) return vec3(0);
    vec2 dir = q / r; vec3 a = vec3(-dir.y, 0, dir.x), v = vec3(0); up *= up;
    for (int k = 0; k < 2; k++) {        // the wider ones are as fast along the ground and so slower up and down; cells far off hold them alone
        float thin = k == 0 ? 1. : 3., w = WIDE * thin * top, told = 1. - smoothstep(.17, .4, cell / w), l = log2(r / w), f = fract(l); if (told <= 0.) continue;
        for (int n = 0; n < 2; n++) {
            float many = exp2(floor(l) + n), part = n == 0 ? 1. - smoothstep(.35, .65, f) : smoothstep(.35, .65, f); if (part <= 0.) continue;
            vec3 p = vec3(dir * many, (r - gone) / (LONG * w)); vec4 one = noised(101 + 2 * k, p), two = noised(102 + 2 * k, p);
            v += (k == 0 ? LESS : 1.) * told * part * (-a * one.w * turn * r / (many * w) + vec3(dir.x, 0, dir.y) * OVER * two.w * turn + vec3(0, up / thin * (dot(one.xy, a.xz) - OVER * two.z / LONG), 0));
        }
    }
    return 2. * smoothstep(3., 5., r / (WIDE * top)) * v;
}
// The wind of a pressure wave (Friedlander's), in parts of its speed at the front, from when it has the air
float blows(float s) { float x = s / BLOWS; return max(1. - x, 0.) * exp(-FADES * x) * smoothstep(0., .12, s); }
// How far it has carried the air by then, in the same parts
float carried(float s) { float x = min(s / BLOWS, 1.); return BLOWS * (exp(-FADES * x) * (FADES * x - FADES + 1.) + FADES - 1.) / (FADES * FADES); }
// How open the four sides of a cell are, and so how freely the air there swells aside as over open ground: beside walls it had only slits to leave by and shot out of a yard at 420 m/s, of 240 in the open
float roomy(ivec3 t, vec4 open) { float f = dot(vec4(open.xz, texelFetch(A, t + ivec3(1, 0, 0), 0).x, texelFetch(A, t + ivec3(0, 0, 1), 0).z), vec4(.25)); f *= f; return f * f; }
// The other level part of the speed at this face, before this step's causes: of the four faces round it, those this level itself carries
float beside(int a) {
    int o = 2 - a; vec2 all_ = vec2(0);
    for (int n = 0; n < 4; n++) { int b = bi; ivec3 f = c; f[a] -= n & 1; f[o] += n >> 1; if (find(b, f) && !finer(b, f)) all_ += vec2(texelFetch(U, tex(b, f), 0)[o], 1); }
    return all_.x / max(all_.y, 1.);
}
// presentation: the weight of the dust such a front raised, m/s2 by its extinction: near a kilogram on a square metre of ten to fifteen depths outweighs the air by .65 (est.), taken threefold; no more than free fall. Without it
// the whirls carried the layer up for as long as they turned, to twice the crest in ten seconds, and it hid the stem. It counts so many seconds after the front, till the whirls are spent, up to four crests high and
// farther than so many crests from the burst: the cloud and its stem have a law of their own (force.csh)
const float HEAVY = 2.; const vec2 LADEN = vec2(14, 22), OFF = vec2(10, 30);
const float STOPS = 12., STANDS = 2., HELD = .3;      // HELD: the share of it that holds what goes up over all ridges as long as the wind blows
void main() {
    cell(); if (none() || covered()) return; ivec3 t = tex(bi, c); vec4 open = texelFetch(A, t, 0), u; vec3 h = CELL[br[bi].org.w], x = pos(bi, vec3(c) + .5); bool any_ = false; float sky = -1.; if (open.w <= 0.) return;
    float laden = 0.; if (only < 0 || only == 1) { vec4 s0 = texelFetch(S, t, 0), s1 = texelFetch(S, t - ivec3(0, 1, 0), 0); laden = .5 * HEAVY * (s0.y + s0.z + s1.y + s1.z); laden /= 1. + laden / 9.81; }
    for (int k = 0; k < WAVES; k++) {
        vec2 q = x.xz - WAT[k].xy; float r = length(q); if (r >= WAT[k].z) continue;
        vec4 th = thrown(k, r), cs = course(k, r); if (th.y <= 0.) continue;
        float since = WAGE[k].y - cs.x;
        if (laden > .001 && open.y > 0. && since > 0. && since < LADEN.y && r > OFF.x * th.z) {
            int n; float high = over(x.y, ground(k, q, n).x) / th.z; if (!any_) { u = imageLoad(O, t); any_ = true; }
            u.y -= DT * laden * (1. - smoothstep(LADEN.x, LADEN.y, since)) * smoothstep(OFF.x, OFF.y, r / th.z) * (1. - smoothstep(3., 4., high));
        }
        // the wind comes evenly, for so does the pressure that makes it; the throw and the whirls later in places. Age now and at the end of the step this speed is for, in parts of the time it blows
        if (WAGE[k].y < cs.x - .01 * h.x) continue;      // it is farther than half a cell away, at 50 m/s and more
        vec2 even = (WAGE[k].xy - cs.x) / cs.y, side = vec2(.5 * h.x, 0);
        // the wind of each level side of the cell is that of the place where the side is. Taken from the cell's middle the wave stood half a cell too near on one side of the burst and too far on the other: in cells of 32 m air
        // rose for half a minute south and east of it and sank north and west, and lifted the dust into a tower. in_: of the lower sides at the step's end, was: at its start; out_: of the upper ones
        vec2 at_ = vec2(course(k, length(q - side)).x, course(k, length(q - side.yx)).x), off = vec2(course(k, length(q + side)).x, course(k, length(q + side.yx)).x);
        if (WAGE[k].y <= min(min(at_.x, at_.y), min(off.x, off.y))) continue;
        vec2 in_ = vec2(blows((WAGE[k].y - at_.x) / cs.y), blows((WAGE[k].y - at_.y) / cs.y)), was = vec2(blows((WAGE[k].x - at_.x) / cs.y), blows((WAGE[k].x - at_.y) / cs.y)), out_ = vec2(blows((WAGE[k].y - off.x) / cs.y), blows((WAGE[k].y - off.y) / cs.y));
        float s = even.x - late(q, th.z), then = s + even.y - even.x; if (s > max(STANDS, BLOWS)) continue;
        int n; float y = ground(k, q, n).x; y = over(x.y, y); float low = max(.25 * th.z, h.y); if (y > 3. * th.z + h.y || y < -h.y) continue;
        if (!any_) { u = imageLoad(O, t); any_ = true; }
        float at = y / th.z, crest = y > .5 * HOLLOW * LOWEST * th.z ? smoothstep(.5, 1., at / stands(q, th.z)) : 0.;       // whether it is over the crest
        if ((only < 0 || only == 1) && open.y > 0. && u.y > 0. && s > 0.) u.y -= u.y * min(DT * STOPS / cs.y, 1.) * max(crest * (1. - smoothstep(1.2, STANDS, s)), HELD * smoothstep(1.4, 2.4, at));
        if (s > BLOWS) continue;
        if (sky < 0.) sky = sight(bi, x, x + vec3(0, 16. * h.y, 0)); if (sky == 0.) continue;
        vec2 dir = q / max(r, 1.); float force = th.x * mix(DRAG, 1., smoothstep(0., .8, at)), held = smoothstep(.1, .3, s) * (1. - smoothstep(.9, BLOWS, s));
        float lies = (1. - smoothstep(.2, .55, at)) * step(0., s) * step(s, .4), thrust = lies * smoothstep(0., .05, s) * (1. - smoothstep(.18, .4, s));
        // the front itself sets the air going and whirling, all at once; from then on it is held to it
        float starts = smoothstep(0., .25, then) - smoothstep(0., .25, s), deep = 1. - smoothstep(1.2, 1.8, at); vec3 e = vec3(0);
        // its wind drives the whirls to half of its time; then only the wind along its way is still held, and they turn on and die by the air's own law. Kept driven they mixed the hollows full, and
        // the dust was an even wool a second later; held down to a tenth they left it standing: it crept at half the speed for seconds
        float free = smoothstep(.25, .5, s);
        if (deep > 0. && (starts > 0. || held > 0.)) { e = deep * mix(1., .1, free) * STIRS * min(th.x, WILD) * eddies(x - vec3(dir.x, 0, dir.y) * th.x * cs.y * carried(max(s, 0.)), th.z, h.x); e.y = min(e.y, abs(e.y) * (1. - crest)); }
        vec2 come = dir * force * max(in_ - was, 0.); vec3 kick = e * starts + vec3(come.x, 0, come.y);
        for (int a = 0; a < 3; a++) if (open[a] > 0. && (only < 0 || a == only)) u[a] += kick[a];
        float hold = min(DT * max(HOLDS * lies, KEEPS * held) / cs.y, 1.);
        for (int a = 0; a < 3; a += 2) if (open[a] > 0. && (only < 0 || a == only)) {
            int i = a >> 1, o = 1 - i; vec2 to = e.xz * held + dir * max(th.x * thrust, force * in_[i]); float lacks = to[i] - u[a], along = lacks * dir[i];
            if (free > 0. && hold > 0.) along += (to[o] - beside(a)) * dir[o];
            u[a] += mix(lacks, along * dir[i], free) * hold;
        }
        float turns = smoothstep(.2, .6, s) * (1. - smoothstep(2., BLOWS, s));
        if (turns > 0.) { vec3 v = ROLLS * min(th.x, WILD) * rolls(q, r, th.x * cs.y * carried(max(s, 0.)), at, th.z, h.x) * turns * min(DT / cs.y, 1.); for (int a = 0; a < 3; a++) if (open[a] > 0. && (only < 0 || a == only)) u[a] += v[a]; }
        // the air is pressed at the front and widens behind it: just what the wind of its sides differs by goes in and comes out, or the pressure would take the wind for a fault and undo it
        if (only < 0) u.w += force * dot(dir, out_ - in_) / h.x;
        if (open.y > 0. && (only < 0 || only == 1)) u.y += (e.y - u.y) * min(DT * KEEPS * held * deep / cs.y, 1.) * smoothstep(.1, .3, s) * (1. - free);
        if (only < 0 && y < low && s > 0. && s < .45) {
            u.w += roomy(t, open) * SWELLS * th.y / low * smoothstep(0., .1, s) * (1. - smoothstep(.25, .45, s)) * tongues(q, th.z, s);
        }
    }
    if (any_) imageStore(O, t, unrounded(u, t));
}
