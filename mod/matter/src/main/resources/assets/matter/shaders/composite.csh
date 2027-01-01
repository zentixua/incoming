#version 430 core
// The half-resolution picture against the frame's own depth, and the matter's shadow on the world. O: light to add and the share
// of the frame kept; OS: the share of its daylight each world pixel keeps. FRAME 1: O is the finished pixel, in the frame's own
// display values (a power of 2.2: the matter's light is linear).
layout(local_size_x = 8, local_size_y = 8) in;
layout(rgba16f, binding = 0) uniform writeonly image2D O;
layout(rgba8, binding = 1) uniform writeonly image2D OS;
layout(binding = 0) uniform sampler2D DIST;
layout(binding = 1) uniform sampler2D PIC;
layout(binding = 2) uniform sampler2D AUX;
layout(binding = 3) uniform sampler2D SHADOW;
layout(binding = 4) uniform sampler2D GLASS;                 // light and transmittance of a see-through surface (scene_see)
layout(binding = 5) uniform sampler2D GLASSD;                // its depth, green
layout(rgba16f, binding = 2) uniform writeonly image2D OX;      // light in display values: what the kept share of the frame lost of clouds and panes among the matter, and there the matter's own too; how much of those clouds' light is in it (matter_front.glsl)
layout(binding = 6) uniform sampler2D WORLD;
layout(binding = 8) uniform sampler3D OPEN;                   // near the eye, a texel a block, wrapped: sky light, light of lamps, whether nothing but leaves is above
uniform vec4 OPENAT; uniform vec3 OPENWRAP;                  // its low corner, given; where that corner lies in it
uniform float DAY;                                           // light of the open sky on a surface, lamps' brightest 1
layout(binding = 9) uniform sampler2D AMONG;                 // clouds not the engine's: light in display values and transmittance, any size
layout(binding = 10) uniform sampler2D FLAME;                // flames: light in display values times cover, cover
layout(binding = 11) uniform sampler2D FLAMEAT;              // their distance and cover, of those behind them the same
layout(rgba8, binding = 4) uniform readonly image2D FLAME2;     // those behind them
layout(rgba16f, binding = 3) uniform readonly image2D PARTED; // march.csh's OF
uniform int SHINES; uniform ivec4 PARTS;                     // those four are given; half pixels that had rays
#include rays
#include tile
#include face
#include front
#include shown
#include alike
uniform vec3 EYE, SUN; uniform mat4 RAYS; uniform vec4 PIX;
// The shadow's squares of the two solutions the time shown lies between, four each; SHARE: of each
uniform vec4 AT[8]; uniform float ON[8], AHEAD[8]; uniform vec3 SU[2], SV[2]; uniform vec2 SHARE; uniform float SUNSHARE; uniform vec3 FOG; uniform ivec3 MODE;                   // glass given, frame given, clouds given
#include reach
vec3 ray(vec2 uv) { vec4 r = RAYS * vec4(uv * 2. - 1., 1., 1.); return normalize(r.xyz / r.w); }
vec3 place(ivec2 q, out float e) {
    q = clamp(q, ivec2(0), ivec2(PIX.xy) - 1); vec3 d = ray((vec2(q) + .5) / PIX.xy); e = solid(texelFetch(DIST, q, 0).x, d); return d * e;
}
float shine(float level) { return level / (4. - 3. * level); }
// Which way the surface at p, e m from the eye, faces.
vec3 side(ivec2 q, vec3 p, float e) {
    float r, l, u, d; vec3 a = place(q + ivec2(1, 0), r) - p, b = p - place(q - ivec2(1, 0), l), c = place(q + ivec2(0, 1), u) - p, f = p - place(q - ivec2(0, 1), d);
    vec3 n = cross(abs(r - e) < abs(l - e) ? a : b, abs(u - e) < abs(d - e) ? c : f); float s = length(n); n = s < 1e-9 ? -p / e : n / s; return dot(n, p) > 0. ? -n : n;
}
// Share of a surface's light that comes from the open sky: a shadow takes nothing else, in a room nothing at all.
float daylight(ivec2 q, vec3 p, float e) {
    if (OPENAT.w == 0.) return 1.;
    vec3 n = side(q, p, e), z = vec3(textureSize(OPEN, 0)), x = p + EYE + n * .5 - OPENAT.xyz;
    if (any(lessThan(x, vec3(0))) || any(greaterThanEqual(x, z))) return 1.;
    vec4 o = texelFetch(OPEN, ivec3(mod(floor(x) + OPENWRAP, z)), 0);
    float sky = DAY * shine(o.r); return smoothstep(.72, .94, o.b) * sky / max(sky + shine(o.g), 1e-4);
}
// The part of the picture c that stands before distance g, of matter seen up to e. The front volume is coarse, so it only says how
// the light and the depth divide: all of it before a surface is the whole picture, and a surface's edge leaves no line in the cloud.
// Where the picture goes on behind land that the fog of its edge hides by `hides`, it holds so much of what stands beyond.
float hides = 0.;
vec4 before(vec2 uv, float g, float e, vec4 c) {
    vec4 a = matterBefore(uv, g), w = matterBefore(uv, e); if (hides > 0.) w = mix(w, matterBefore(uv, REACH), hides);
    vec3 light = clamp((a.rgb + 1e-5) / (w.rgb + 1e-5), 0., 1.);
    return vec4(c.rgb * light, keptBefore(a.a, w.a, c.a));
}
// The part before the face of a cloud that is not the engine's, with the engine's own gas inside it, as the rays round there had it when they came to the face. The front volume cannot say: a slice of it is a
// third of its distance deep and sixteen pixels wide, and the gas inside showed on the face, cut square at its bricks; and it knows no fire: smoke before a ball that hides all changed its strength at
// the edge of the fire within, a disc in a disc. Of many rays, for each tells one mean of all it met, and by its own the edge of dust before a white ball was grain.
// Forty-nine rays a pixel, and the pixels of a group ask for nearly the same ones: it fetches each once, adds them up along the rows for each of its columns, and a pixel adds up the seven sums of its column. One by one they
// cost more than all the rest of this pass.
const int BESIDE = 11;                                       // half pixels that eight pixels ask for: four apart and three to each side
shared vec4 met[BESIDE * BESIDE], rows[8 * BESIDE]; shared float weighed[8 * BESIDE]; shared uint asked;
vec2 halfPlace(vec2 q) { return (min(q, PIX.xy - 1.) + .5) / PIX.xy * vec2(HALVED) - .5; }
void gather(ivec2 first) {                                   // all of a group together
    ivec2 low = ivec2(floor(halfPlace(vec2(first)) + .5)) - 3; int me = int(gl_LocalInvocationIndex), beyond = imageSize(PARTED).x / 3 * 2;
    for (int k = me; k < BESIDE * BESIDE; k += 64) {
        ivec2 p = low + ivec2(k % BESIDE, k / BESIDE); vec4 v = vec4(-1); if (all(greaterThanEqual(p, PARTS.xy)) && all(lessThan(p, PARTS.zw)) && rayed(p)) v = imageLoad(PARTED, p + ivec2(beyond, 0));
        met[k] = v.x >= 0. && v.y >= 0. ? vec4(v.yzw, log(max(v.x, 1e-3))) : vec4(-1);      // light below zero: no such ray
    }
    barrier();
    for (int k = me; k < 8 * BESIDE; k += 64) {
        float at = halfPlace(vec2(first + ivec2(k & 7, 0))).x; int m = int(floor(at + .5)) - 3; vec4 s = vec4(0); float sum = 0.;
        for (int i = m; i < m + 7; i++) { vec4 v = met[(k >> 3) * BESIDE + i - low.x]; float o = float(i) - at, w = v.x < 0. ? 0. : exp(-.25 * o * o); s += w * v; sum += w; }
        rows[k] = s; weighed[k] = sum;
    }
    barrier();
}
vec4 beforeFace(vec2 uv, ivec2 first, float g, float e, vec4 c) {
    int x = int(gl_LocalInvocationID.x), low = int(floor(halfPlace(vec2(first)).y + .5)) - 3; float at = halfPlace(vec2(first + ivec2(gl_LocalInvocationID.xy))).y; int m = int(floor(at + .5)) - 3; vec4 s = vec4(0); float sum = 0.;
    for (int i = m; i < m + 7; i++) { int k = (i - low) * 8 + x; float o = float(i) - at, w = exp(-.25 * o * o); s += w * rows[k]; sum += w * weighed[k]; }
    if (sum < 1e-4) return before(uv, g, e, c);
    s /= sum; float left = exp(s.a); return vec4(s.rgb, max(c.a, left * smoothstep(ENDS, .06, left)));      // a ray stops at so little (march.csh)
}
// The part of the picture c before the flame at distance g, as the rays around saw it: smoke a step before a flame and a step behind it are
// one to the coarse front volume, and flames shone through smoke in patches. The amount, not its share of the whole: a ray that ends at a
// block behind the flame has nothing but what is before it, and beside one that goes on drew the block's edge through the flame.
vec4 beforeFlame(ivec2 q, vec2 uv, float g, int layer, float e, vec4 c) {
    vec2 at = (vec2(q) + .5) * (vec2(HALVED) / PIX.xy) - .5, s = vec2(0); float sum = 0.; ivec2 m = ivec2(floor(at + .5));
    for (int j = -2; j <= 2; j++) for (int i = -2; i <= 2; i++) {
        ivec2 p = m + ivec2(i, j); if (any(lessThan(p, PARTS.xy)) || any(greaterThanEqual(p, PARTS.zw)) || !rayed(p)) continue;
        vec4 v = imageLoad(PARTED, p + ivec2(layer * (imageSize(PARTED).x / 3), 0)); if (!(v.y >= 0.)) continue;
        vec2 o = vec2(p) - at; float off = (v.z - g) / (.04 * g + .2), w = v.w * exp(-.5 * dot(o, o)) / (1. + off * off); s += w * vec2(log(max(v.x, 1e-3)), v.y); sum += w;
    }
    if (sum < 1e-4) return before(uv, g, e, c);
    s /= sum; return vec4(c.rgb * min(s.y / max(c.r + c.g + c.b, 1e-5), 1.), max(c.a, exp(s.x)));
}
// What the matter between a place and the sun takes of its light, by the shadow's squares: of each of the two solutions the time shown lies between, and then their mean. By the mean of their
// depths all the light went in the first frame after a step that brought a dense front, and walls grew dark by stairs
float shaded(vec3 at) {
    float lost = 0.;
    for (int o = 0; o < 2; o++) { float left = 1., tau = 0.; if (SHARE[o] > 0.) for (int k = 4 * o; k < 4 * o + 4 && left > .001; k++) {            // the finest square that holds the place, over its edge the next
            if (AT[k].w <= 0.) continue;
            vec3 p = at - AT[k].xyz; vec2 h = vec2(dot(p, SU[o]), dot(p, SV[o])) / AT[k].w; float on = ON[k] * smoothstep(1., .92, max(abs(h.x), abs(h.y))); if (on <= 0.) continue;
            vec4 m = textureLod(SHADOW, vec2(h.x * .25 + .25, (h.y * .5 + .5 + float(k)) / 8.), 0.); float w = AHEAD[k] - dot(p, SUN);
            tau += left * on * m.z * clamp((w - m.x) / (m.y - m.x), 0., 1.); left *= 1. - on;
        } lost += SHARE[o] * (1. - exp(-.42 * tau)); }
    return lost;
}
// presentation: over the dust of a great burst and among it the air is full of the finest of it, and it lies on all that still stands. What the solution's cells hold ends at their face, and
// the ruins above it stood clean, sharp and grey on the brown like a cutting. How far over the dust, m, beside it by a low sun less; the most it covers. It is of the surface, not of the matter's picture: in that a pane or a spark before a ruin was veiled with it.
const float HAZY = 100., DUSTY = .8;
uniform vec3 SUNC, SKYC;                                     // march.csh
// Share of the open sky the matter over a place hides, five looks some way apart: near by it hides all of it, from high above little. By the shadow's widest square but one, and towards its edge over into the widest. The
// widest alone has 11 to 51 m of land in a texel and reads the matter in cells of 16 to 128 m, twice as wide each time it grows past some size: clear land had the haze of dust a hundred metres off, and by one such step it leapt
// between dark and light within a few frames. The crossing is wide, for on land seen along the ground a narrow one is a line. The squares are
// seen along the sun, so by a low one they tell of what stands beside, not above, and are not asked. By the sun's shadow alone ruins in brown dust kept all the sky's light, and stood grey as if cut from paper.
// With it the matter's colour there, and how near the place is to it.
float roofed(vec3 at, out float amid, out vec3 hue) {
    float hid = 0.; amid = 0.; vec3 all = vec3(0);
    for (int o = 0; o < 2; o++) if (SHARE[o] > 0. && AT[4 * o + 3].w > 0.) for (int i = 0; i < 5; i++) {
        float left = .2 * SHARE[o];
        for (int k = 4 * o + 2; k < 4 * o + 4 && left > 1e-4; k++) {
            if (AT[k].w <= 0.) continue;
            vec3 p = at - AT[k].xyz; vec2 h = vec2(dot(p, SU[o]), dot(p, SV[o])); if (i > 0) h += (i < 3 ? vec2(24, 0) : vec2(0, 24)) * float(2 * (i & 1) - 1);
            h /= AT[k].w; float out_ = max(abs(h.x), abs(h.y)), on = left * (k == 4 * o + 3 ? step(out_, .99) : ON[k] * (1. - smoothstep(.6, .95, out_))); if (on <= 0.) continue;
            left -= on; vec2 uv = vec2(h.x * .25 + .25, (h.y * .5 + .5 + float(k)) / 8.);
            vec4 m = textureLod(SHADOW, uv, 0.), h4 = textureLod(SHADOW, uv + vec2(.5, 0), 0.); float w = AHEAD[k] - dot(p, SUN), up = max(w - m.y, 0.) / 150.; all += on * h4.xyw;
            if (h4.w > .001) amid += on * h4.w * exp(-max(max(h4.z - w * h4.w, w * h4.w - m.w), 0.) / (h4.w * HAZY * mix(.3, 1., smoothstep(.15, .5, SUN.y))));
            hid += on * (1. - exp(-.42 * m.z * clamp((w - m.x) / (m.y - m.x), 0., 1.))) / (1. + up * up);
        }
    }
    all.xy /= max(all.z, 1e-6); hue = vec3(all.x, .5 * (all.x + all.y), all.y); return hid;
}
const float ROOF = .5;                                       // presentation: of the sky's light, what the ground and lit dust near by do not give back (est.)
// presentation: what is turned away from the sun has none of it to lose, only the bright low sky round it, and that goes with the light on the ground near by: its shadow is that of a place so
// many m lower. By its own height the crowns of trees stood pale over ground already dark before a wave at sunset, as if cut from paper.
uniform float LOWER;                                        // the height of a tall tree; 0 but in a great burst
uniform ivec4 AREA; uniform ivec2 FROM;                     // pixels that can show matter: first, one past the last; first pixel of the dispatch
void main() {
    ivec2 q = ivec2(gl_GlobalInvocationID.xy) + FROM, first = ivec2(gl_WorkGroupID.xy) * 8 + FROM; bool beyond = any(greaterThanEqual(vec2(q), PIX.xy)); q = min(q, ivec2(PIX.xy) - 1);      // a group goes on together: gather
    ivec2 n = HALVED; vec2 uv = (vec2(q) + .5) / PIX.xy, f = uv * vec2(n) - .5, b = floor(f); f -= b;
    vec3 d = ray(uv); float far = texelFetch(DIST, q, 0).x, e = min(reach(far, d), REACH), s = 0.; vec4 c = vec4(0, 0, 0, 1); bool matter = all(greaterThanEqual(q, AREA.xy)) && all(lessThan(q, AREA.zw)) && (tileOf(ivec2(uv * vec2(HALVED))) & NEAR) != 0u; if (matter) c = vec4(0);
    if (matter) {
        // Another surface behind matters only as far as the matter reaches it (`off`), and not where the matter hides both: then the half pixel counts as the one whose surface is nearest to this pixel's
        vec4 v[4]; vec2 a[4]; float off[4]; int own = 0;
        for (int k = 0; k < 4; k++) {
            ivec2 p = clamp(ivec2(b) + ivec2(k & 1, k >> 1), ivec2(0), n - 1); a[k] = texelFetch(AUX, p, 0).zx; v[k] = texelFetch(PIC, p, 0);
            float far_ = abs(a[k].y - e) / (.04 * e + .3); off[k] = pow(far_, 4.) * max(smoothstep(.35, .9, a[k].x / min(a[k].y, e)), a[k].y < e ? smoothstep(.03, .2, v[k].a) : 0.);
            if (abs(a[k].y - e) < abs(a[own].y - e)) own = k;
        }
        for (int k = 0; k < 4; k++) {
            vec2 g = mix(1. - f, f, vec2(k & 1, k >> 1)); float w = 1. / (1. + off[k]);
            // faded, or the sky behind a chip in dark smoke drew its outline
            if (hidden(a[k], v[k].a, a[own], v[own].a)) w = mix(max(w, 1. / (1. + off[own])), w, smoothstep(.02, .06, pastEnd(a[k], v[k].a, a[own], v[own].a)));
            w *= g.x * g.y + 1e-4; c += w * v[k]; s += w;
        }
    }
    if (matter) c /= s;
    // from here on e is the distance of what stands there. The matter in c goes on beyond land that the fog of its edge hides, and that covers it by what is seen of it
    float upto = e; e = min(solid(far, d), REACH);
    if (e < upto && c.a < .999) { vec4 a = before(uv, e, upto, c); hides = faded(e, d); c = a + hides * (c - a); }
    vec4 flame[2] = vec4[2](vec4(0), vec4(0)), flameAt = vec4(0); if (SHINES == 1) { flame[0] = texelFetch(FLAME, q, 0); flame[1] = imageLoad(FLAME2, q); flameAt = texelFetch(FLAMEAT, q, 0); }
    float kept = 1., haze = 0.; vec3 fine = vec3(0);
    if (e < 11000.) {
        vec3 at = EYE + d * e; float lost = shaded(at), low = LOWER > 0. ? shaded(at - vec3(0, LOWER, 0)) : lost;
        // of what stands upright before the sun only the side turned from it is seen, whatever the ragged leaves of a crown say of their slope
        if (low > lost + .01) { vec3 n = side(q, d * e, e); lost = mix(lost, low, max(1. - smoothstep(-.25, .05, dot(n, SUN)), smoothstep(0., .4, dot(d, SUN)) * (1. - smoothstep(.4, .8, n.y)))); }
        float amid = 0., roof = LOWER > 0. ? roofed(at, amid, fine) * ROOF * smoothstep(.15, .5, SUN.y) : 0.;
        if (max(max(lost, roof), amid) > 0.) {
            // (est.) as bright as the dust by it; what comes from the sky by many grains takes their colour twice, or shaded haze is green beside brown dust
            fine *= .11 * SUNC * (1. - lost) + .24 * SKYC * (1. - .5 * roof) * fine / max(dot(fine, vec3(1. / 3.)), 1e-4);
            lost = (lost + roof * (1. / .62 - 1.)) * SUNSHARE;      // .62: SUNSHARE by day, none by night
            float seen = 1. - faded(e, d); if (FOG.y > 0.) seen = 1. - smoothstep(FOG.x, FOG.y, FOG.z > .5 ? e * max(length(d.xz), abs(d.y)) : e);      // no shadow on what the world's fog hides
            lost *= seen; haze = amid * DUSTY * seen * SUNSHARE / .62;
            if (max(lost, haze) > .004) { float sky = daylight(q, d * e, e); haze *= sky; kept = 1. - lost * sky * (1. - flame[0].a) * (1. - flame[1].a); }
        }
    }
    // Among the matter the parts are divided in the values they are laid in: a thin part before a dark cloud, brightened with the
    // whole matter's cover, would shine.
    vec3 others = vec3(0); float veil = 1., stands = 1e9, clouds = 0.; bool parted = false; vec3 own = c.rgb; if (MODE.y == 0) own = shownLight(c.rgb, 1. - c.a);
    if (MODE.z == 1) {
        vec4 x = textureLod(AMONG, uv, 0.); bool there = x.a >= 0. && x.a < .998; if (there) stands = face(d);
        // the rays round are asked only where matter may stand on both sides of the face: the mist round a great ball takes half the screen
        bool asks = there && c.a < .999 && e > stands;
        if (gl_LocalInvocationIndex == 0u) asked = 0u; barrier(); if (asks) atomicOr(asked, 1u); barrier(); if (asked != 0u) gather(first);
        if (there) {
            veil = x.a; haze *= x.a;
            vec4 a = c; if (asks) a = beforeFace(uv, first, stands, e, c); if (MODE.y == 0) a.rgb = min(shownLight(a.rgb, 1. - a.a), own);
            // Matter that shines white is seen through such a cloud wherever its face is, and no darker than it is alone: the front volume knows no fire, and divided by it a burning ball stood
            // grey while the cloud before it gave way. A cloud that still lets nothing through hides it: white patches with the edge of this test stood on a whole ball. Over white is what is white hot (march.csh: HOTTER) and thin dust against the sun
            float blaze = smoothstep(0., .4, x.a) * smoothstep(1., 1.3, c.r / max(1. - c.a, 1e-3)) * (1. - c.a); vec3 whole = own;
            own = a.rgb + x.a * (own - a.rgb); clouds = a.a - c.a; others = x.rgb * clouds; own += blaze * max(whole - own - (MODE.y == 1 ? pow(others, vec3(2.2)) : others), 0.); parted = true;
        }
    }
    if (c.a < .999) for (int k = 1; k >= 0; k--) if (flame[k].a > .004) {       // the further first. What is behind a flame shows through it, and only what is before it hides it
        float g = min(k == 0 ? flameAt.x : flameAt.z, e); bool veiled = stands < g; haze *= 1. - flame[k].a;
        vec4 a = beforeFlame(q, uv, g, k, e, c); if (MODE.y == 0) a.rgb = min(shownLight(a.rgb, 1. - a.a), own);
        own = a.rgb + (1. - flame[k].a) * (own - a.rgb); clouds *= veiled ? 1. : 1. - flame[k].a; others = (veiled ? 1. : 1. - flame[k].a) * others + (veiled ? veil : 1.) * flame[k].rgb * (a.a - c.a); parted = true;
    }
    if (MODE.x == 1) {                                          // the matter behind a pane is seen through it, its own light only by what stands before it
        float g = solid(texelFetch(GLASSD, q, 0).y, d); vec4 x = mix(texelFetch(GLASS, q, 0), vec4(0, 0, 0, 1), faded(g, d));      // water that this fog hides is the sky, and the frame has it
        if (g < e * .999 && x.a > 0.) {
            haze *= x.a;
            vec4 a = before(uv, g, e, c); if (MODE.y == 0) a.rgb = min(shownLight(a.rgb, 1. - a.a), own);
            own = a.rgb + x.a * (own - a.rgb); clouds *= x.a; others = x.a * others + x.rgb * (a.a - c.a); parted = true;
            others += x.rgb * c.a * (1. - pow(kept, .4545454) * (1. - haze));      // the shadow lies on the ground behind, not on the pane
        }
    }
    if (parted) { if (MODE.y == 1) c.rgb = own; else { c.rgb = vec3(0); others += own; } }
    if (MODE.y == 1) {
        vec3 o = pow(texelFetch(WORLD, q, 0).rgb, vec3(2.2)) * kept * c.a; o = mix(o, fine * c.a, haze); c.rgb += pow(others, vec3(2.2)); float top = max(c.r, max(c.g, c.b));
        o += c.rgb * mix(1., (1. - exp(-(top - .7) / .3) * .3) / max(top, 1e-4), step(.7, top));                // a shoulder on the brightest channel keeps the colour
        c.rgb = pow(min(o, 1.), vec3(1. / 2.2));
    }
    if (beyond) return;
    imageStore(O, q, c); imageStore(OX, q, vec4(others, clouds)); imageStore(OS, q, vec4(pow(kept, .4545454) * (1. - haze), shownLight(fine * haze, haze)));
}
