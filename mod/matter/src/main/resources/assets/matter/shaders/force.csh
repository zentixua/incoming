#include common
#include cells
#include vel
#include body
#include node
// Buoyancy, weight of dust, vorticity confinement, pull of the world wind, the mixing of its lowest air and the change of its eddies; the sources' push follows (push.csh).
layout(rgba16f, binding = 0) uniform image3D O;
layout(binding = 2) uniform sampler3D S;
layout(binding = 3) uniform sampler3D W;
layout(binding = 4) uniform sampler3D S2;
uniform float LOAD;     // weight of thrown grains over the air's, by their extinction, m
uniform float MIXES;    // STIRRED from now on
#include roll
#include eddies
uniform vec4 FORCE;     // confinement, weight of dust, seconds to the world wind in clean air and in matter
vec3 h = vec3(0);
vec4 wF(ivec3 q) { int b = bi; ivec3 n = q; if (find(b, n)) return texelFetch(W, tex(b, n), 0); return texelFetch(W, tex(bi, clamp(q, -1, 16)), 0); }
vec3 conf(ivec3 q) {
    vec3 g = vec3(wF(q + ivec3(1, 0, 0)).w - wF(q - ivec3(1, 0, 0)).w, wF(q + ivec3(0, 1, 0)).w - wF(q - ivec3(0, 1, 0)).w, wF(q + ivec3(0, 0, 1)).w - wF(q - ivec3(0, 0, 1)).w);
    return FORCE.x * h.x * cross(g / (length(g) + 1e-4), wF(q).xyz);
}
uniform int LED;        // 1: led.csh has told what each cell is off the law of such clouds
const float LEADS = .5;                     // its mean is taken over cells of this share of its radius: waves shorter than the radius are the air's own. By a quarter those of half a radius were held too, and no lobe came (est.)
const float EASES = .1;                     // and that dies by this share of the law's hold: in the time the cloud rises by half its radius, about what such an eddy needs to turn (est.)
// How much of a place is the body of cloud i and not its stem, whose motion is the law's alone.
float its(vec3 x, int i) { vec3 q = (x - ROLL[i].xyz) / vec3(ROLL[i].w, ROLL[i + 1].w, ROLL[i].w); return smoothstep(-1.1, -.6, q.y) * (1. - smoothstep(2., 4., dot(q, q))); }
// The mean of what led.csh told round a place of this brick, over cells so wide; they are flat, so of four one over the other.
float broad(vec3 p, int a, float wide) {
    int b = bi; for (int i = 0; i < 8 && br[b].par >= 0 && CELL[br[b].org.w].x < wide; i++) { p = upf(b, p); b = br[b].par; }
    float s = 0., k = CELL[br[b].org.w].x / CELL[br[b].org.w].y; for (int i = 0; i < 4; i++) { int n = b; vec3 q = p; q.y += (float(i) - 1.5) * .25 * k; if (locate(n, q)) { q[a] += .5; s += .25 * lin(W, n, q)[a]; } } return s;
}
const float RUBS = .05;                     // a street's own drag: its walls with what stands out of them (est.)
void main() {
    cell(); if (none() || covered()) return; h = CELL[br[bi].org.w]; ivec3 t = tex(bi, c); vec4 u = texelFetch(U, t, 0), a4 = whole(bi, t, texelFetch(A, t, 0)); vec3 f = vec3(0); if (FORCE.x > 0.) f = conf(c);
    vec4 s = texelFetch(S, t, 0), s2 = texelFetch(S2, t, 0); u.w = 0.; float m = clamp((s.x + s.y + s.z + s2.x + s2.y) * h.x * 40., 0., 1.);
    float body = 0.; if (LED == 1 && FED > 0.) { vec3 x = pos(bi, vec3(c) + .5); for (int i = 0; i < 8 && ROLL[i].w > 0.; i += 2) body = max(body, SMALLS[i / 2] * its(x, i)); } vec3 drives = body > 0. ? body * fed(c) : vec3(0);
    for (int a = 0; a < 3; a++) {
        if (only >= 0 && a != only) continue;
        if (a4[a] <= 0.) { u[a] = 0.; continue; }
        ivec3 e = ivec3(0); e[a] = 1; vec3 x = vec3(c) + .5; x[a] -= .5; x = pos(bi, x);
        if (FORCE.x > 0.) u[a] += DT * .5 * (f[a] + conf(c - e)[a]);
        if (a == 1) {
            // air full of grains falls as they do: the more they outweigh it, the closer to free fall
            vec4 s1 = texelFetch(S, t - e, 0); float load = LOAD * .5 * (s2.y + texelFetch(S2, t - e, 0).y);
            u.y += DT * (.5 * (s.w + s1.w - FORCE.y * (s.y + s.z + s1.y + s1.z)) - 9.81 * load / (1. + load));
        }
        vec3 turn, air = mean(x, h, MIXES), w = air + gust(x, h.x, turn);
        // the air that is mixed has the new wind now, not as slowly as air returns to it
        u[a] += air[a] - mean(x, h)[a] + turn[a] * DT + (w[a] - u[a]) * min(DT / mix(FORCE.z, FORCE.w, m), 1.);
        u[a] += DT * drives[a];
        if (LED == 0) u[a] += led(x, a, u[a], air[a]);
        else {
            // The law of such a cloud is of its whole body: it leads what is as wide as that, and lets be what is smaller. Pulled to it whole, several times in the time of a turn, no eddy lived, and the cap was a smooth egg.
            // Not the air's mean against the law, but the mean of what parts them: else the law's own bends, which no mean holds, would push for ever
            float all = texelFetch(W, t, 0)[a], free = 0., wide = 0.; for (int i = 0; i < 8 && ROLL[i].w > 0.; i += 2) if (SMALLS[i / 2] > 0.) { float own = SMALLS[i / 2] * its(x, i); if (own > free) { free = own; wide = ROLL[i].w; } }
            if (free > 0.) { float bulk = broad(vec3(c) + .5 - .5 * vec3(e), a, LEADS * wide); all = mix(all, bulk + EASES * (all - bulk), free); } u[a] += all;
        }
        // what stands on two sides of a stream rubs on it (form drag, by the speed squared): between houses, in cells as wide as a street, nothing else did, and a jet of a blast went on for half a minute at
        // hundreds of m/s and blew the dust up as a lone smooth dome. One side, open ground, is no channel: the winds over it are laws of their own (hurl.csh)
        if (walled(bi)) {
            int i = (a + 1) % 3, j = (a + 2) % 3; ivec3 ei = ivec3(0), ej = ivec3(0); ei[i] = 1; ej[j] = 1; vec4 b4 = whole(bi, t - e, texelFetch(A, t - e, 0));
            float shut = 1. - .125 * (a4[i] + a4[j] + b4[i] + b4[j] + whole(bi, t + ei, texelFetch(A, t + ei, 0))[i] + whole(bi, t + ej, texelFetch(A, t + ej, 0))[j] + whole(bi, t - e + ei, texelFetch(A, t - e + ei, 0))[i] + whole(bi, t - e + ej, texelFetch(A, t - e + ej, 0))[j]);
            u[a] /= 1. + DT * RUBS * max(shut - .25, 0.) / .75 * abs(u[a]) / h.x;
        }
        u[a] = clamp(u[a], -400., 400.);
    }
    if (only >= 0) { vec4 o = imageLoad(O, t); o[only] = u[only]; u = o; }
    imageStore(O, t, unrounded(u, t));
}
