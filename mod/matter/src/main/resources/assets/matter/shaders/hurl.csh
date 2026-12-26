#include common
#include cells
#include vel
#include source
#include waves
#include thrown
// What a front that throws does to the air under open sky as it passes: drives it ahead along the ground, then swells under it in tongues, which lift what is over them, then stops what still rises over the crest.
// The times are parts of what its wind blows there, by a film's wave of dust followed picture by picture: ahead at .1 to .35, up at .2 to .6, nothing thrown after .75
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
        if ((only < 0 || only == 1) && open.y > 0.) u.y -= max(u.y, 0.) * min(DT * STOPS / cs.y, 1.) * smoothstep(.4, 1., y / th.z) * (1. - smoothstep(1.2, STANDS, s));
        if (s > .75 || y > .55 * th.z + h.y) continue;
        if (sky < 0.) sky = sight(bi, x, x + vec3(0, 16. * h.y, 0)); if (sky == 0.) continue;
        float lies = 1. - smoothstep(.2, .55, y / th.z), hold = min(DT * HOLDS / cs.y, 1.) * lies * step(s, .7);
        vec2 to = q / max(r, 1.) * th.x * lies * smoothstep(0., .08, s) * (1. - smoothstep(.27, .5, s));
        for (int a = 0; a < 3; a += 2) if (open[a] > 0. && (only < 0 || a == only)) u[a] += (to[a >> 1] - u[a]) * hold;
        if (only < 0 && y < low) {
            float f = .4 * unoise(17, vec3(q / th.z, 0)) + .33 * unoise(18, vec3(q / (.4 * th.z), s * 3.)) + .27 * unoise(19, vec3(q / (.18 * th.z), s * 3.));
            u.w += SWELLS * th.y / low * smoothstep(.04, .2, s) * (1. - smoothstep(.4, .75, s)) * smoothstep(.41, .67, f);
        }
    }
    if (any_) imageStore(O, t, unrounded(u, t));
}
