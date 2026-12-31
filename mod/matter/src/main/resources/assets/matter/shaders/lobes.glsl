uniform vec4 ROLL[8];   // round clouds that rise (MatterEngine.whole), two each: middle and radius; how fast it widens, rises and grows in half its height, m/s, and that half height in w. Radius 0: no more
uniform vec4 PARTS, TURNS, SMALLS;      // how far each of them has come apart into lobes, 0 to 1, and which way they stand, radians; SMALLS: how far the lobes of a grown cloud have come, 0 to 1
const float EGG = .18;                      // a rising round cloud is narrower above its middle by this share of its radius and wider under it (est., by film)
// A ring that rises comes apart into lobes with creases between them (Widnall 1974); in cells this large the air does not do it by itself, and the cap was a smooth dome under even knobs.
const int LOBES = 12; const float LOBED = .2;       // over the ball, none on its axis, or the crown is a point as an onion's; and how far they stand out and the creases go in, of its radius (est., by film of Fizeau: at .24 a cap was split in two where its creases fell so; over its top the creases are shallow, it is always round there)
// UNEVEN: one lobe stands out by so much more than another, or both sides of the cloud were alike; BULGES: a lobe goes out, and a crease in, at this share of the speed the cloud rises at: smoke slides over
// a lobed ball in the time it needs to rise by its radius, and with the ring's own wind alone it did not take the shape. None under it: they filled the neck.
const float UNEVEN = .4, BULGES = .5;
// The great lobes of a burning ball go as it cools, and the grown cap has others, that go with its gas. On the skin of a ball that rolls as Hill's vortex a place slides from the crown to the waist by
// d ln tan(angle / 2) = 1.5 a radius risen, so a lobe that does the same is always the same smoke: it is born small by the crown, is drawn wide on its way and is folded in under the waist, few and unlike, the widest at the side.
// Lobes that stood still, sixty alike, came to nothing: smoke slid over each in two seconds, was pushed out and in by turns, and the cap was a smooth egg under an even field of drawn bumps, a brain.
// BORN, SUNK: where they come and where they are gone, ln tan(angle / 2), 20 and 125 degrees from the crown; WIDE_: half the width of one at the waist, radii, LEAST_ to 1 + SPREAD_ times it; TALL_: how far it stands out, of that half
// width (est., by films of Plumbbob, 10 kt, at 12 to 25 s).
const int GOING = 22; const float BORN = -1.74, SUNK = .65, WIDE_ = .5, LEAST_ = .65, SPREAD_ = .6, TALL_ = .42, HELD_ = .4;      // HELD_: they are held against what mixing takes, by this share of their height in the time of a radius risen
uniform vec4 TURNED;                        // how far the skin of each has slid since it was a ball, in those units (MatterEngine.turned)
float chance(float n) { return fract(sin(n * 12.9898) * 43758.5453); }
// How far the skin stands out at n, radii, and how fast that grows, radii in the time of a radius risen.
vec2 going(vec3 n, float turn, float slid) {
    float high = 0., grows = 0., lowest = .1;
    for (int k = 0; k < GOING; k++) {
        float life = slid / (SUNK - BORN) + fract(.618034 * float(k)), g = floor(life), at = life - g, id = float(k) + 31. * mod(g, 64.) + 7. * turn, u = BORN + (SUNK - BORN) * at;
        float half_ = 1. / cosh(u), a = 6.2831853 * (float(k) + .7 * chance(id)) / float(GOING) * 5. + turn, own = LEAST_ + (1. + SPREAD_ - LEAST_) * pow(chance(id + 5.3), 2.); vec3 m = vec3(half_ * cos(a), -tanh(u), half_ * sin(a));
        float wide = WIDE_ * own * max(half_, .35), d = 1. - dot(n - m, n - m) / (wide * wide); if (d <= 0.) continue;
        float in_ = smoothstep(0., .35, at), out_ = 1. - smoothstep(.8, 1., at), much = TALL_ * wide * d * in_ * out_; if (much > high) { high = much; float t = clamp(at / .35, 0., 1.); grows = TALL_ * wide * d * out_ * 6. * t * (1. - t) / .35 * 1.5 / (SUNK - BORN); }
    }
    return vec2(high - lowest * smoothstep(-.4, .1, n.y) * (1. - smoothstep(.8, .95, n.y)) * .6, grows + HELD_ * high);
}
// The middle of one: even over the ball, then a little uneven.
vec3 lobed(int k, float turn) { float l = float(k), y = clamp(1. - (2. * l + 1.) / float(LOBES) + .48 / float(LOBES) * sin(5.1 * l + turn), -1., 1.), a = 2.39996 * l + .5 * sin(7.3 * l + turn) + turn; return vec3(sqrt(1. - y * y) * vec2(cos(a), sin(a)), y).xzy; }
float lobe(vec3 n, float turn, float crown, float uneven) {     // crown: how much shallower they are over its top
    if (n.y <= -.1) return 0.; float best = -1., second = -1., strong = 1.;
    for (int k = 0; k < LOBES; k++) {
        float l = float(k), near = dot(n, lobed(k, turn)) - .025 * (1. + sin(3.7 * l + turn)); if (near > best) { second = best; best = near; strong = uneven * sin(2.9 * l + turn); } else second = max(second, near);
    }
    float up = clamp(1. - (1. - best) * 10., -1., 1.); if (up > 0.) up *= 1. + strong * smoothstep(0., .04, best - second); else up *= 1. - .8 * smoothstep(.4, .85, n.y); if (up > 0.) up *= 1. - crown * smoothstep(.55, .9, n.y);
    // As strong as each other where two meet; they go out below the middle, for the lower side is drawn in under it: a lobe pushed out there hung beside the stem as a hook.
    return up * smoothstep(-.1, .4, n.y);
}
// How far cloud i stands out there, in LOBED of its radius, and how hard it is pushed out, in BULGES of the speed it rises at.
vec2 stands(vec3 n, int i) {
    vec2 o = vec2(PARTS[i] > 0. ? PARTS[i] * lobe(n, TURNS[i], .85, UNEVEN) : 0.);
    if (SMALLS[i] > 0.) { vec2 g = going(n, TURNS[i], TURNED[i]); o += SMALLS[i] * vec2(g.x / LOBED, (g.y + 6. * (1. - SMALLS[i]) * max(g.x, 0.)) / BULGES); } return o;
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
