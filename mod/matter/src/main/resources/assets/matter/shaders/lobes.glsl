uniform vec4 ROLL[8];   // round clouds that rise (MatterEngine.whole), two each: middle and radius; how fast it widens, rises and grows in half its height, m/s, and that half height in w. Radius 0: no more
uniform vec4 PARTS, TURNS, SMALLS;      // how far each of them has come apart into lobes, 0 to 1, and which way they stand, radians; SMALLS: how far the small lobes of a grown cloud have come, 0 to 1
const float EGG = .18;                      // a rising round cloud is narrower above its middle by this share of its radius and wider under it (est., by film)
// A ring that rises comes apart into lobes with creases between them (Widnall 1974); in cells this large the air does not do it by itself, and the cap was a smooth dome under even knobs.
const int LOBES = 12; const float LOBED = .2;       // over the ball, none on its axis, or the crown is a point as an onion's; and how far they stand out and the creases go in, of its radius (est., by film of Fizeau: at .24 a cap was split in two where its creases fell so; over its top the creases are shallow, it is always round there)
// UNEVEN: one lobe stands out by so much more than another, or both sides of the cloud were alike; BULGES: a lobe goes out, and a crease in, at this share of the speed the cloud rises at: smoke slides over
// a lobed ball in the time it needs to rise by its radius, and with the ring's own wind alone it did not take the shape. None under it: they filled the neck.
const float UNEVEN = .4, BULGES = .5;
// The great lobes of a burning ball go as it cools, and a grown cap without any was as if cut along a smooth line: its edge is one cell thick, so the knobs drawn below the cell stand out by no more than that.
// So SMALL of them then, each some half of the radius wide, three to five cells; SMALLED: how far they stand out (est., by film of Fizeau at 13 to 23 s: at .13 and a push of .5 the line stayed smooth).
const int SMALL = 60; const float SMALLED = .2, SMALL_UNEVEN = .25, SMALL_BULGES = 1.3;     // more alike than the great ones, or one at the side was drawn out into a point with scraps flying off it, and pushed harder: they are to stand out of one cell's edge
// The middle of one: even over the ball, then a little uneven.
vec3 lobed(int k, float turn, float all) { float l = float(k), y = clamp(1. - (2. * l + 1.) / all + .48 / all * sin(5.1 * l + turn), -1., 1.), a = 2.39996 * l + .5 * sqrt(float(LOBES) / all) * sin(7.3 * l + turn) + turn; return vec3(sqrt(1. - y * y) * vec2(cos(a), sin(a)), y).xzy; }
vec3 lobed(int k, float turn) { return lobed(k, turn, float(LOBES)); }
float lobe(vec3 n, float turn, int all, float crown, float uneven) {     // crown: how much shallower they are over its top
    if (n.y <= (all == SMALL ? -.2 : -.35)) return 0.; float best = -1., second = -1., strong = 1., wide = float(LOBES) / float(all);
    for (int k = 0; k < all; k++) {
        float l = float(k), near = dot(n, lobed(k, turn, float(all))) - .025 * wide * (1. + sin(3.7 * l + turn)); if (near > best) { second = best; best = near; strong = uneven * sin(2.9 * l + turn); } else second = max(second, near);
    }
    float up = clamp(1. - (1. - best) * 10. / wide, -1., 1.); if (up > 0.) up *= 1. + strong * smoothstep(0., .04 * wide, best - second); else up *= all == SMALL ? 1. - smoothstep(.3, .75, n.y) : 1. - .8 * smoothstep(.4, .85, n.y); if (up > 0.) up *= 1. - crown * smoothstep(.55, .9, n.y);
    // As strong as each other where two meet; no creases of the small ones over the top, or the crown was cleft; they go out below the middle, for the lower side is drawn in under it: a lobe pushed out there hung beside the stem as a hook.
    return up * (all == SMALL ? smoothstep(-.2, .3, n.y) : smoothstep(-.35, .2, n.y));
}
// How far cloud i stands out there, in LOBED of its radius, and how hard it is pushed out.
vec2 stands(vec3 n, int i) {
    vec2 o = vec2(PARTS[i] > 0. ? PARTS[i] * lobe(n, TURNS[i], LOBES, .85, UNEVEN) : 0.); if (SMALLS[i] > 0.) o += vec2(1., SMALL_BULGES) * SMALLS[i] * SMALLED / LOBED * lobe(n, TURNS[i] + 1., SMALL, .7, SMALL_UNEVEN); return o;
}
// presentation: BURNS: a lobe burns, and the crease between two is dark, by this share of their heat, and by SOME more or less of it one lobe than another; WANDERS: how far their borders stray, or they were cut by a ruler.
// By the heat that the engine mixes alone fire lay as even small spots over the whole ball; on film of Fizeau at 4 to 6 s four to six great fields of it, all unlike, deep dark between them.
const float BURNS = .3, SOME = .5, WANDERS = .16;
float fiery(vec3 x) {
    float all = 1.;
    for (int i = 0; i < 4 && ROLL[2 * i].w > 0.; i++) {
        vec4 at = ROLL[2 * i], to = ROLL[2 * i + 1]; vec3 q = (x - at.xyz) / vec3(at.w, max(to.w, 1.), at.w); float r = length(q), turn = TURNS[i], in_ = PARTS[i] * (1. - smoothstep(1.4, 1.8, r)) * smoothstep(.1, .4, r); if (in_ <= 0.) continue;
        vec3 n = q / r; n = normalize(n + WANDERS * (sin(5. * n.yzx + 2. * r + turn) + .6 * sin(11. * n.zxy - 3. * r + 2. * turn)));
        float best = -1., second = -1., own = 0.;
        for (int k = 0; k < LOBES; k++) { float near = dot(n, lobed(k, turn)); if (near > best) { second = best; best = near; own = sin(2.9 * float(k) + turn); } else second = max(second, near); }
        all *= 1. + BURNS * in_ * (mix(-1., 1., smoothstep(.02, .2, best - second)) * (1. - SOME) + SOME * own);
    }
    return all;
}
