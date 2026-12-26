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
const float HOLDS = 17., SWELLS = 2.;   // presentation: how fast the air takes the wind's speed, in parts of that time; how much of the swell goes up and not aside
// presentation: the wall stands at its crest and does not grow over it, as the film's does: air that still rises there is stopped so fast, for so long. Left to itself
// the thrown air carried the dust to twice the crest within two seconds, and a wave that passes under an eye hid all it saw
// presentation: how fast the air takes the wind behind the front, in parts of its time; how long that wind blows and how fast it dies (a real one is weaker by then, and the dust stood still
// where the film's rolls on); what is left of it at the ground; how strong its whirls are, in parts of the front's speed, of which they take no more than so much, m/s: close to a great burst they would else be faster than its own wind
const float KEEPS = 20., BLOWS = 1.6, FADES = .3, DRAG = .6, STIRS = 1.2, WILD = 45.;
// The slope of a smooth noise of values 0 to 1
vec3 slope(int seed, vec3 p) {
    vec3 i = floor(p), f = p - i, w = f * f * (3. - 2. * f), d = 6. * f * (1. - f), g = vec3(0);
    for (int n = 0; n < 8; n++) { vec3 o = vec3(oct(n)), a = mix(1. - w, w, o), b = (2. * o - 1.) * d; g += vec3(b.x * a.y * a.z, a.x * b.y * a.z, a.x * a.y * b.z) * uhash(seed, ivec3(i) + oct(n)); }
    return g;
}
// Whirls about 1 strong, most of them nearly as wide as the crest is high: they turn whole billows over, where smaller ones only smear them. Without a source of their own, or the pressure would undo them
vec3 eddies(vec3 x, float top) { vec3 p = x / (.8 * top), o = x / (.3 * top); return 3.8 * cross(slope(97, p), slope(98, p)) + 1.4 * cross(slope(99, o), slope(100, o)); }
// The wind of a pressure wave (Friedlander's), in parts of its speed at the front, from when it has the air
float blows(float s) { float x = s / BLOWS; return max(1. - x, 0.) * exp(-FADES * x) * smoothstep(0., .12, s); }
// How far it has carried the air by then, in the same parts
float carried(float s) { float x = min(s / BLOWS, 1.); return BLOWS * (exp(-FADES * x) * (FADES * x - FADES + 1.) + FADES - 1.) / (FADES * FADES); }
const float STOPS = 12., STANDS = 2.;
void main() {
    cell(); if (none() || covered()) return; ivec3 t = tex(bi, c); vec4 open = texelFetch(A, t, 0), u; vec3 h = CELL[br[bi].org.w], x = pos(bi, vec3(c) + .5); bool any_ = false; float sky = -1.; if (open.w <= 0.) return;
    for (int k = 0; k < WAVES; k++) {
        vec2 q = x.xz - WAT[k].xy; float r = length(q); if (r >= WAT[k].z) continue;
        vec4 th = thrown(k, r), cs = course(k, r); if (th.y <= 0.) continue;
        float s = (WAGE[k].x - cs.x) / cs.y - late(q, th.z); if (s <= 0. || s > STANDS) continue;
        int n; float y = x.y - ground(k, q, n).x, low = max(.25 * th.z, h.y); if (y > 3. * th.z + h.y || y < -h.y) continue;
        if (!any_) { u = imageLoad(O, t); any_ = true; }
        if ((only < 0 || only == 1) && open.y > 0. && u.y > 0. && y > .5 * HOLLOW * LOWEST * th.z) u.y -= u.y * min(DT * STOPS / cs.y, 1.) * smoothstep(.5, 1., y / (th.z * stands(q, th.z))) * (1. - smoothstep(1.2, STANDS, s));
        if (s > BLOWS) continue;
        if (sky < 0.) sky = sight(bi, x, x + vec3(0, 16. * h.y, 0)); if (sky == 0.) continue;
        float at = y / th.z, lies = (1. - smoothstep(.2, .55, at)) * step(s, .4), over = smoothstep(.1, .3, s) * (1. - smoothstep(.9, BLOWS, s)), deep = 1. - smoothstep(1.2, 1.8, at);
        vec2 dir = q / max(r, 1.); float even = (WAGE[k].x - cs.x) / cs.y, wind = blows(even) * mix(DRAG, 1., smoothstep(0., .8, at)), thrust = lies * smoothstep(0., .05, s) * (1. - smoothstep(.18, .4, s));
        vec3 e = vec3(0); if (deep > 0.) e = deep * STIRS * min(th.x, WILD) * eddies(x - vec3(dir.x, 0, dir.y) * th.x * cs.y * carried(s), th.z);
        e.y = min(e.y, abs(e.y) * (1. - smoothstep(.5, 1., y / (th.z * stands(q, th.z)))));      // none up over the crest
        // the front itself sets the air whirling, all at once; from then on it is held to it
        vec3 kick = e * (smoothstep(0., .25, s) - smoothstep(0., .25, s - DT / cs.y));
        for (int a = 0; a < 3; a++) if (open[a] > 0. && (only < 0 || a == only)) u[a] += kick[a];
        vec2 to = dir * th.x * max(thrust, wind) + e.xz * over; float hold = min(DT * max(HOLDS * lies, KEEPS * over) / cs.y, 1.);
        for (int a = 0; a < 3; a += 2) if (open[a] > 0. && (only < 0 || a == only)) u[a] += (to[a >> 1] - u[a]) * hold;
        // the air is pressed at the front and widens behind it: this much goes in and comes out where the wind changes, or the pressure would take the wind for a fault and undo it
        if (only < 0) u.w += th.x * mix(DRAG, 1., smoothstep(0., .8, at)) * (blows(even - .02) - blows(even + .02)) / .04 * max(course(k, r + 8.).x - cs.x, 0.) / (8. * cs.y);
        if (open.y > 0. && (only < 0 || only == 1)) u.y += (e.y - u.y) * min(DT * KEEPS * over * deep * smoothstep(.1, .3, s) / cs.y, 1.);
        if (only < 0 && y < low) {
            u.w += SWELLS * th.y / low * smoothstep(0., .1, s) * (1. - smoothstep(.25, .45, s)) * tongues(q, th.z, s);
        }
    }
    if (any_) imageStore(O, t, unrounded(u, t));
}
