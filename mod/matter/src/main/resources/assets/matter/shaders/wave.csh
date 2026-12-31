#include common
#include cells
#include live
#include vel
#include source
#include waves
layout(binding = 9) uniform sampler3D NOISE;
#define FIELDS
#include bank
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
const float WARM = .25; // the ground's heat goes into the lowest quarter
// presentation: a place has the more dust the higher it stands, SPREAD of its height in crests, but no less than THIN and no more than THICK of what the ground gives, or a high ridge was a veil and a low place black. Over all places it is some .9 of that (est.)
const float THIN = .88, THICK = 1.3, SPREAD = .8;
// How much of a cell lies under the bank's top, m. A high one is filled only once the top is past nine tenths of it: with a little dust in it the whole cell is seen, and far off the bank stood a cell over the law, a dark bar over its crest
// top: over the surface; from the lowest ground on where that lies far under it (LOW)
float fills(float lo, float high, float surface, float top) { return top <= 0. || high > 3. && lo > LOW && lo + .9 * high > surface + top ? 0. : max(min(lo + high, surface + top) - max(lo, LOW), 0.); }
void lift() {
    if ((live[list[OFS + int(gl_WorkGroupID.x >> 3)]].awake & eighthOf(int(gl_WorkGroupID.x & 7u))) == uvec2(0)) return;
    float sky = -1.; cell(); ivec3 at = tex(bi, c); vec4 s = vec4(0), s2 = vec4(0); bool any_ = false; if (texelFetch(A, at, 0).w <= 0.) return;
    vec3 h = CELL[br[bi].org.w], x = pos(bi, vec3(c) + .5);
    for (int k = 0; k < WAVES; k++) {
        vec2 q = x.xz - WAT[k].xy; float r = length(q); if (r >= WAT[k].z) continue;
        vec4 t = course(k, r), th = thrown(k, r); bool throws_ = th.y > 0.; vec3 w_ = vec3(0); float was = 0., now = 0.; if (throws_) { w_ = field(k, q); float speed = ran(k, r); t.x = comes(t, speed, w_, th.z); was = filled((WAGE[k].x - t.x) * speed, th.z, w_); now = filled((WAGE[k].y - t.x) * speed, th.z, w_); }
        float share = throws_ ? now - was : lifted((WAGE[k].y - t.x) / t.y) - lifted((WAGE[k].x - t.x) / t.y), warm = t.z > 0. ? clamp((WAGE[k].y - t.x) / t.w, 0., 1.) - clamp((WAGE[k].x - t.x) / t.w, 0., 1.) : 0.;
        if (share <= 0. && warm <= 0.) continue;
        int n; vec4 g = ground(k, q, n); vec4 kind = KIND[n]; float lo = x.y - .5 * h.y, top = max(g.w, .5), low, stood = 1., level_ = 0.; vec2 under_ = vec2(1); if (throws_) { vec2 lies_ = lands(k, q); level_ = lies_.x; under_ = under(th.z, lies_); was = tall(was, level_, g.x, under_); now = tall(now, level_, g.x, under_); } if (lo >= g.x + max(top, max(now, h.y))) continue;
        low = throws_ ? max(max(WARM * g.w, h.y), .5) : top; float in_, hot = within(lo, lo + h.y, g.x, low) / (low * h.y);
        // the ground's dust is shared evenly over the height it will have; a step fills the part between the height it had and the one it has
        if (throws_) { float law_ = max(filled(1e6, th.z, w_), .5), all_ = min(law_, max(tall(law_, level_, g.x, under_), .5)); in_ = gives(law_, level_, g.x, under_) * (fills(lo, h.y, g.x, now) - fills(lo, h.y, g.x, was)) / (all_ * h.y); share = 1.; stood = stands(q, th.z, k); } else in_ = within(lo, lo + h.y, g.x, top) / (top * h.y);
        if (in_ + hot <= 0.) continue;
        // only under open air: the map of surfaces is too coarse for the walls of a room
        if (sky < 0.) sky = sight(bi, x, x + vec3(0, 16. * h.y, 0)); if (sky == 0.) break;
        vec2 e = share * g.yz * in_ * (throws_ ? clamp(SPREAD * stood, THIN, THICK) : 1.), dry = e * (1. - kind.z); s.yz += dry; s.w += warm * t.z * kind.w * hot; s2 += vec4((e.x + e.y) * kind.z, 0, (dry.x + dry.y) * kind.xy * (th.y > 0. ? MIDDLE + TONE * lump(x, th.z, h.x) : 1.)); any_ = true;
    }
    if (any_) { imageStore(O, at, grown(imageLoad(O, at), s, at)); imageStore(O2, at, grown(imageLoad(O2, at), s2, at)); if (!covered()) { float v = s.y * h.x * h.y * h.z, w = floor(v / 32.); atomicAdd(gL, uint((v - w * 32.) * 8192. + rnd(uvec3(br[bi].org.xyz * 16 + c + 40000) + uint(WAGE[0].y * 997.)))); if (w > 0.) atomicAdd(gW, uint(w)); } }
}
void add(uint n) { if (n == 0u) return; uint l = atomicAdd(low, n); if (l + n < l) atomicAdd(high, 1u); }
void main() {
    if (gl_LocalInvocationIndex == 0u) { gL = 0u; gW = 0u; }
    barrier(); lift(); barrier();
    if (gl_LocalInvocationIndex == 0u) { add(gL); add(gW << 18); if (gW >> 14 > 0u) atomicAdd(high, gW >> 14); }
}
