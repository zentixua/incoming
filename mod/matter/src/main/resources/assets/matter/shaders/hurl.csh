#include common
#include cells
#include vel
#include source
#include waves
#include thrown
// What a front that throws does to the air as it passes: under open sky drives it ahead along the ground, then swells under it in tongues, which lift what is over them; everywhere stops what still rises over the crest.
// The times are parts of what its wind blows there, by a film's wave of dust followed picture by picture: ahead to .4, up to .45, nothing thrown after .55
layout(rgba16f, binding = 0) uniform image3D O;
const float HOLDS = 17., SWELLS = 2.;   // presentation: how fast the air takes the wind's speed, in parts of that time; how much of the swell goes up and not aside
// presentation: the wall stands at its crest and does not grow over it, as the film's does: air that still rises there is stopped so fast, for so long. Left to itself
// the thrown air carried the dust to twice the crest within two seconds, and a wave that passes under an eye hid all it saw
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
        if (s > .55 || y > .55 * th.z + h.y) continue;
        if (sky < 0.) sky = sight(bi, x, x + vec3(0, 16. * h.y, 0)); if (sky == 0.) continue;
        float lies = 1. - smoothstep(.2, .55, y / th.z), hold = min(DT * HOLDS / cs.y, 1.) * lies * step(s, .55);
        vec2 to = q / max(r, 1.) * th.x * lies * smoothstep(0., .05, s) * (1. - smoothstep(.18, .4, s));
        for (int a = 0; a < 3; a += 2) if (open[a] > 0. && (only < 0 || a == only)) u[a] += (to[a >> 1] - u[a]) * hold;
        if (only < 0 && y < low) {
            u.w += SWELLS * th.y / low * smoothstep(0., .1, s) * (1. - smoothstep(.25, .45, s)) * tongues(q, th.z, s);
        }
    }
    if (any_) imageStore(O, t, unrounded(u, t));
}
