#include common
#include cells
#include live
#include vel
#include source
#include waves
#include thrown
// The dust and heat the fronts lift from the ground they pass, in place.
layout(rgba16f, binding = 0) uniform image3D O;
layout(rgba16f, binding = 1) uniform image3D O2;
// What was lifted since the air was clean, fine dust in 2^-13 m2: low word, high word. A group adds its sum at once.
// Rounded by chance: thin dust far out lifts less than half a part a cell and step, and to the nearest all of it went uncounted.
layout(std430, binding = 3) buffer Lifted { uint low, high; };
shared uint gL, gW;       // parts, and whole 32 m2: a coarse group under a great wave lifts more than one word of parts holds
uniform vec4 KIND[16];     // by ground: red, blue of its dust; share that is mist, share of the heat it took that it gives back
float lifted(float s) { float x = clamp(s, 0., 1.), y = 1. - x; return (.25 - exp(-2. * x) * (y * y / 2. - y / 2. + .25)) / .216166; } // DustModel.lifted
// presentation: a front that throws tears its dust from the ground at its edge and stands it in the round face of its roll at once. This share of it comes after, evenly between these ages in throws, up to FLOOR crests: the roll lifts the air off
// the ground, what comes in its place is clear, and who stood there saw bare ground round him. Given while the roll still lifts it was carried up with the rest, and the mass was as thin at the ground as at its top
const float AFTER = .28, FLOOR = .2, WARM = .25; const vec2 GIVES = vec2(.25, 2.4);      // WARM: the ground's heat goes into the lowest quarter
// presentation: that dust comes in lumps of a seventh to one and a half crests with clear hollows between them, from their birth: what is seen to rise and turn over is they, and at some depth of dust a metre a hollow only thinner is no hollow. The foot of the
// face is whole. Cells that cannot hold a lump give its mean, and the detail draws it
// The lumps are shreds, twice as long along the wave's way as across it, and lean with their height
float clump(vec3 x, vec2 q, float at, float top, float cell) {
    vec3 p = x * vec3(1., .6, 1.) / top; vec4 told = 1. - smoothstep(vec4(.3), vec4(.6), cell / (top * vec4(3.2, 1.5, .6, .28))); float lean = 1.7 * at * top; vec2 l = q * (1. + lean / max(length(q), 1.));
    vec4 n = vec4(unoise(81, p / 1.6), unoise(82, p / .75), strips(83, l, .3 * top, .8 * top), 0.) - .5; if (told.w > 0.) n.w = strips(84, l, .14 * top, .4 * top) - .5;
    return mix(1., 2.2 * smoothstep(-.03, .07, .27 * dot(told * n, vec4(1.1, 1.1, 1., .8))), told.x * smoothstep(.15, .5, at));
}
// presentation: a piece of the face comes later than its neighbours by up to so many throws, in patches a quarter of a crest high: without it whole tongues stood up at once, with an upright edge
const float APART = .16;
// Throws in which it comes there. Slower, the foot of the front was a strip of thin rags, ten metres wide, before a face that stood whole
const float COMES = .05;
// Share of the dust of a part of the face that has come up by age s, throws; at: its height in parts of the roll's; round_: throws the face takes to pass
float risen(float s, float at, float round_) { return clamp((s - round_ * (1. - sqrt(max(1. - at * at, 0.)))) / COMES, 0., 1.); }
// presentation: what is torn from under the turf is darker than the dust of its top: this share of its light at the foot of the face, all of it at the crest. By day, with the sun on both, the face and the mass behind it were of one tone, and the reference's
// dark face was not to be read; the roll turns it over, and dark lumps lie among light ones
const float SOIL = .5;
void lift() {
    if ((live[list[OFS + int(gl_WorkGroupID.x >> 3)]].awake & eighthOf(int(gl_WorkGroupID.x & 7u))) == uvec2(0)) return;
    float sky = -1.; cell(); ivec3 at = tex(bi, c); vec4 more = vec4(0), more2 = vec4(0); bool any_ = false; if (texelFetch(A, at, 0).w <= 0.) return;
    vec3 h = CELL[br[bi].org.w], x = pos(bi, vec3(c) + .5);
    for (int k = 0; k < WAVES; k++) {
        vec2 q = x.xz - WAT[k].xy; float r = length(q); if (r >= WAT[k].z) continue;
        vec4 t = course(k, r), th = thrown(k, r); bool throws_ = th.y > 0.; vec2 done = (WAGE[k].xy - t.x) / t.y; if (throws_) { done = clamp(((WAGE[k].xy - t.x) / throws(th) - GIVES.x) / (GIVES.y - GIVES.x), 0., 1.); } float share = throws_ ? done.y - done.x : lifted(done.y) - lifted(done.x), warm = t.z > 0. ? clamp((WAGE[k].y - t.x) / t.w, 0., 1.) - clamp((WAGE[k].x - t.x) / t.w, 0., 1.) : 0.;
        // the face: how much of its dust comes within this step here
        vec2 s = vec2(0); float one = 1., round_ = 0.; if (throws_) { one = throws(th); s = (WAGE[k].xy - t.x) / one - late(q, th.z, h.x); if (s.y > 0.) round_ = ROUND_ * (course(k, r + th.z).x - t.x) / one; if (s.y > 0. && s.x < round_ + COMES + .7 * APART) share = max(share, 1e-9); }
        if (share <= 0. && warm <= 0.) continue;
        int n; vec4 g = ground(k, q, n); vec4 kind = KIND[n]; float lo = x.y - .5 * h.y, top = max(g.w, .5), low = top; if (lo >= g.x + max(top * tallest(th), h.y)) continue;
        float in_, hot, light = 1.;
        if (throws_) {
            low = max(max(WARM * th.z, h.y), .5); float floor_ = max(max(FLOOR * th.z, h.y), .5), high = stands(q, th.z, 0.) * th.z, face = max(FACE * high, h.y), y = over(x.y, g.x); in_ = share * AFTER * within(lo, lo + h.y, g.x, floor_) / (floor_ * h.y);
            light = .5 + .5 * SOIL; float at = clamp(y / high, 0., FACE), come = 0.; if (s.y > 0. && lo < g.x + face) { s -= APART * smoothstep(.1, .35, at) * max(unoise(85, vec3(q, y).xzy / (vec3(.35, .22, .35) * th.z)) - .3, 0.); come = risen(s.y, at, round_) - risen(s.x, at, round_); }
            if (come > 0.) { float from = in_; in_ += (1. - AFTER) * come * within(lo, lo + h.y, g.x, face) / (face * h.y) * clump(x, q, at, th.z, h.x) * high / th.z; light = mix(light, mix(SOIL, 1., smoothstep(.05, FACE, at)), 1. - from / max(in_, 1e-9)); }
        } else in_ = share * within(lo, lo + h.y, g.x, top) / (top * h.y);
        hot = within(lo, lo + h.y, g.x, low) / (low * h.y);
        // only under open air: the map of surfaces is too coarse for the walls of a room
        if (sky < 0.) sky = sight(bi, x, x + vec3(0, 16. * h.y, 0)); if (sky == 0.) break;
        vec2 e = g.yz * in_, dry = e * (1. - kind.z); more.yz += dry; more.w += warm * t.z * kind.w * hot; more2 += vec4((e.x + e.y) * kind.z, 0, (dry.x + dry.y) * kind.xy * light); any_ = true;
    }
    if (any_) { imageStore(O, at, grown(imageLoad(O, at), more, at)); imageStore(O2, at, grown(imageLoad(O2, at), more2, at)); if (!covered()) { float v = more.y * h.x * h.y * h.z, w = floor(v / 32.); atomicAdd(gL, uint((v - w * 32.) * 8192. + rnd(uvec3(br[bi].org.xyz * 16 + c + 40000) + uint(WAGE[0].y * 997.)))); if (w > 0.) atomicAdd(gW, uint(w)); } }
}
void add(uint n) { if (n == 0u) return; uint l = atomicAdd(low, n); if (l + n < l) atomicAdd(high, 1u); }
void main() {
    if (gl_LocalInvocationIndex == 0u) { gL = 0u; gW = 0u; }
    barrier(); lift(); barrier();
    if (gl_LocalInvocationIndex == 0u) { add(gL); add(gW << 18); if (gW >> 14 > 0u) atomicAdd(high, gW >> 14); }
}
