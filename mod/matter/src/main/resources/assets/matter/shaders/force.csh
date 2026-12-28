#include common
#include cells
#include vel
#include body
// Buoyancy, weight of dust, vorticity confinement, pull of the world wind, the mixing of its lowest air and the change of its eddies; the sources' push follows (push.csh).
layout(rgba16f, binding = 0) uniform image3D O;
layout(binding = 2) uniform sampler3D S;
layout(binding = 3) uniform sampler3D W;
layout(binding = 4) uniform sampler3D S2;
uniform float LOAD;     // weight of thrown grains over the air's, by their extinction, m
uniform float MIXES;    // STIRRED from now on
uniform vec4 ROLL[8];   // round clouds that rise (MatterEngine.whole), two each: middle and radius; how fast it widens, rises and grows in half its height, m/s, and that half height in w. Radius 0: no more
uniform vec4 PARTS, TURNS;      // how far each of them has come apart into lobes, 0 to 1, and which way they stand, radians
uniform float ROLLS;    // how much of its own law's motion such a cloud takes on in the time it rises by its radius
uniform vec4 FORCE;     // confinement, weight of dust, seconds to the world wind in clean air and in matter
vec3 h = vec3(0);
vec4 wF(ivec3 q) { int b = bi; ivec3 n = q; if (find(b, n)) return texelFetch(W, tex(b, n), 0); return texelFetch(W, tex(bi, clamp(q, -1, 16)), 0); }
vec3 conf(ivec3 q) {
    vec3 g = vec3(wF(q + ivec3(1, 0, 0)).w - wF(q - ivec3(1, 0, 0)).w, wF(q + ivec3(0, 1, 0)).w - wF(q - ivec3(0, 1, 0)).w, wF(q + ivec3(0, 0, 1)).w - wF(q - ivec3(0, 0, 1)).w);
    return FORCE.x * h.x * cross(g / (length(g) + 1e-4), wF(q).xyz);
}
// Air in and round a cloud that rises as one ring: Hill's vortex inside, what flows round a ball outside. xyz: m/s beside the air it is in, w: its share.
const float EGG = .18;                      // a rising round cloud is narrower above its middle by this share of its radius and wider under it (est., by film)
// A ring that rises comes apart into lobes with creases between them (Widnall 1974); in cells this large the air does not do it by itself, and the cap was a smooth dome under even knobs.
const int LOBES = 12; const float LOBED = .2;       // over the ball, none on its axis, or the crown is a point as an onion's; and how far they stand out and the creases go in, of its radius (est., by film of Fizeau: at .24 a cap was split in two where its creases fell so; over its top the creases are shallow, it is always round there)
// UNEVEN: one lobe stands out by so much more than another, or both sides of the cloud were alike; BULGES: a lobe goes out, and a crease in, at this share of the speed the cloud rises at: smoke slides over
// a lobed ball in the time it needs to rise by its radius, and with the ring's own wind alone it did not take the shape. None under it: they filled the neck.
const float UNEVEN = .4, BULGES = .5;
// DRAWS: a cloud that rises takes in air from behind (Turner 1957): at most so many times as fast as it rises air goes up its axis there. The flow has no source of its own: what goes up at a height (part x of its most)
// came in from the sides below it (y: how that part grows downwards), and in the cloud it goes out to the sides again. When more came in than went on, the rest fell, struck the ground at 80 m/s and swept
// the dust of the foot into two mounds beside the stem. Without it smoke stays under the edge as a cone that fills the neck (est., by the lab, 15 kt to 22 s). CORE: how wide that column of air is, of the cloud's radius, squared.
const float DRAWS = 2.2, CORE = .25, STEMS = .35, SOUND = 320.;   // SOUND: with the ring's own 2.5 on the axis no faster than this, m/s, or a young cloud's air outran sound
vec2 part(float down, float from, float to) { float k = clamp((down - from) / (to - from), 0., 1.); return vec2(k * k * (3. - 2. * k), 6. * k * (1. - k) / (to - from)); }
vec2 drawn(float down, float low) {     // down: under the cloud's middle, low: where the ground is, of its half height: half comes in close under it, half along the ground
    if (down < .9) return part(down, -.5, .9); vec2 near = part(down, .9, min(low, 1.9)), far = part(down, max(low - 1., .9), low); return .5 * vec2(2. - near.x - far.x, -near.y - far.y);
}
float lobe(vec3 n, float turn) {
    float best = -1., second = -1., strong = 1.;
    for (int k = 0; k < LOBES; k++) {
        float l = float(k), y = clamp(1. - (2. * l + 1.) / float(LOBES) + .04 * sin(5.1 * l + turn), -1., 1.), a = 2.39996 * l + .5 * sin(7.3 * l + turn) + turn;      // even over the ball, then a little uneven
        float near = dot(n.xz, sqrt(1. - y * y) * vec2(cos(a), sin(a))) + n.y * y - .025 * (1. + sin(3.7 * l + turn)); if (near > best) { second = best; best = near; strong = UNEVEN * sin(2.9 * l + turn); } else second = max(second, near);
    }
    float up = clamp(1. - (1. - best) * 10., -1., 1.); if (up > 0.) up *= 1. + strong * smoothstep(0., .04, best - second); else up *= 1. - .8 * smoothstep(.4, .85, n.y); return up;      // as strong as each other where two meet
}
vec4 roll(vec3 x, int i) {
    vec4 at = ROLL[i], to = ROLL[i + 1]; if (to.y <= 0.) return vec4(0); vec3 q = (x - at.xyz) / vec3(at.w, to.w, at.w); float egg = 1. - EGG * clamp(q.y, -1., 1.); q.xz /= egg; float r = dot(q, q), out_ = 0.; if (PARTS[i / 2] > 0. && r > .01 && r < 4. * (1. + LOBED * (1. + UNEVEN)) * (1. + LOBED * (1. + UNEVEN))) { out_ = PARTS[i / 2] * lobe(q / sqrt(r), TURNS[i / 2]); q /= 1. + LOBED * out_; r = dot(q, q); } vec3 o = (x - at.xyz) / vec3(at.w, to.w, at.w); float low = (at.y - WIND.y) / to.w - .3, stem = o.y < 0. && -o.y < low + .3 ? STEMS * (1. - smoothstep(1., 2.5, dot(o.xz, o.xz))) : 0.; if (r >= 4. && stem <= 0.) return vec4(0); vec3 v;
    if (r < 1.) v = vec3(1.5 * q.x * q.y, 1. + 1.5 * (1. - 2. * (q.x * q.x + q.z * q.z) - q.y * q.y), 1.5 * q.z * q.y);
    else { vec3 n = q / sqrt(r); v = .5 / (r * sqrt(r)) * (3. * n.y * n - vec3(0, 1, 0)); }
    if (r > .01) { float off = sqrt(r) - 1.; v += q / sqrt(r) * BULGES * out_ * smoothstep(-.8, -.1, q.y / sqrt(r)) * exp(-8. * off * off); }
    v.xz *= at.w / to.w * egg;
    { float much = min(DRAWS, max(SOUND / to.y - 2.5, 0.)) * smoothstep(.4, 1., low - .9), w = CORE / (dot(o.xz, o.xz) + CORE);
      vec2 d = drawn(-o.y, max(low, 1.)); v += much * vec3(.5 * o.x * d.y * at.w / to.w * w, d.x * w * w, .5 * o.z * d.y * at.w / to.w * w); }
    // and as a ball sinks flat, its lower side comes up faster than its middle: without it what was there stayed behind as a tail
    v = v * to.y + q * to.xzx * (r < 1. ? 1. : 1. / (r * sqrt(r))); return vec4(v, min(ROLLS * DT * to.y / at.w, 1.) * max(1. - smoothstep(2., 4., r), stem));
}
const float RUBS = .05;                     // a street's own drag: its walls with what stands out of them (est.)
void main() {
    cell(); if (none() || covered()) return; h = CELL[br[bi].org.w]; ivec3 t = tex(bi, c); vec4 u = texelFetch(U, t, 0), a4 = whole(bi, t, texelFetch(A, t, 0)); vec3 f = vec3(0); if (FORCE.x > 0.) f = conf(c);
    vec4 s = texelFetch(S, t, 0), s2 = texelFetch(S2, t, 0); u.w = 0.; float m = clamp((s.x + s.y + s.z + s2.x + s2.y) * h.x * 40., 0., 1.);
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
        // inside one of them the air is that one's alone: a smaller cloud that follows under a large one held its middle back, and the top sank in
        for (int i = 0; i < 8 && ROLL[i].w > 0.; i += 2) {
            vec4 to = roll(x, i); if (to.w <= 0.) continue;
            for (int j = 0; j < 8 && ROLL[j].w > 0.; j += 2) if (j != i && ROLL[j + 1].y > 0.) { vec3 q = (x - ROLL[j].xyz) / vec3(ROLL[j].w, ROLL[j + 1].w, ROLL[j].w), o = (x - ROLL[i].xyz) / vec3(ROLL[i].w, ROLL[i + 1].w, ROLL[i].w); if (dot(o, o) > dot(q, q)) to.w *= smoothstep(1., 2., dot(q, q)); }
            u[a] += (air[a] + to[a] - u[a]) * to.w;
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
