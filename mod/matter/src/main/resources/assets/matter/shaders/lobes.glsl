uniform vec4 ROLL[8];   // round clouds that rise (MatterEngine.whole), two each: middle and radius; how fast it widens, rises and grows in half its height, m/s, and that half height in w. Radius 0: no more
uniform vec4 PARTS, TURNS;      // how far each of them has come apart into lobes, 0 to 1, and which way they stand, radians
const float EGG = .18;                      // a rising round cloud is narrower above its middle by this share of its radius and wider under it (est., by film)
// A ring that rises comes apart into lobes with creases between them (Widnall 1974); in cells this large the air does not do it by itself, and the cap was a smooth dome under even knobs.
const int LOBES = 12; const float LOBED = .2;       // over the ball, none on its axis, or the crown is a point as an onion's; and how far they stand out and the creases go in, of its radius (est., by film of Fizeau: at .24 a cap was split in two where its creases fell so; over its top the creases are shallow, it is always round there)
// UNEVEN: one lobe stands out by so much more than another, or both sides of the cloud were alike; BULGES: a lobe goes out, and a crease in, at this share of the speed the cloud rises at: smoke slides over
// a lobed ball in the time it needs to rise by its radius, and with the ring's own wind alone it did not take the shape. None under it: they filled the neck.
const float UNEVEN = .4, BULGES = .5;
// The middle of one: even over the ball, then a little uneven.
vec3 lobed(int k, float turn) { float l = float(k), all = float(LOBES), y = clamp(1. - (2. * l + 1.) / all + .48 / all * sin(5.1 * l + turn), -1., 1.), a = 2.39996 * l + .5 * sin(7.3 * l + turn) + turn; return vec3(sqrt(1. - y * y) * vec2(cos(a), sin(a)), y).xzy; }
// How far they stand out there, in LOBED of the radius; over its top they are shallow.
float lobe(vec3 n, float turn) {
    if (n.y <= -.1) return 0.; float best = -1., second = -1., strong = 1.;
    for (int k = 0; k < LOBES; k++) {
        float l = float(k), near = dot(n, lobed(k, turn)) - .025 * (1. + sin(3.7 * l + turn)); if (near > best) { second = best; best = near; strong = UNEVEN * sin(2.9 * l + turn); } else second = max(second, near);
    }
    float up = clamp(1. - (1. - best) * 10., -1., 1.); if (up > 0.) up *= (1. + strong * smoothstep(0., .04, best - second)) * (1. - .85 * smoothstep(.55, .9, n.y)); else up *= 1. - .8 * smoothstep(.4, .85, n.y);
    // As strong as each other where two meet; they go out below the middle, for the lower side is drawn in under it: a lobe pushed out there hung beside the stem as a hook.
    return up * smoothstep(-.1, .4, n.y);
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
