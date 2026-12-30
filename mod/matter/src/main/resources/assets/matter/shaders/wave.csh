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
// presentation: dust that is thrown is born from the ground up to this part of its crest, between the tongues and in them, once this part of the time its wind blows has gone
// by, lower before: the film's wall is opaque to two thirds of its crest .12 s after its edge has come, a face of 45 degrees no thrown grain could climb so soon. A heap, several crests high, takes STEEPFAR of it
const float BORN = .85, STEEP = .16, STEEPFAR = .3, WARM = .25; // the ground's heat goes into the lowest quarter
// presentation: a place has the more dust the higher it stands, SPREAD (near by) or SPREADFAR (in heaps) of its height in crests, but no less than THIN and no more than THICK of what the ground gives, or a high ridge was a veil and a low place black. Over all places it is some .9 of that near by and once in heaps (est.). A heap has no such limit,
// for five crests high with THICK it was six times thinner than what lies round it; the lowest places in wide cells give it that dust, down to THINFAR
const float THIN = .88, THICK = 1.3, SPREAD = .8, SPREADFAR = .55, THINFAR = .68;
// The heaps, six crests wide, in crests (wide): few high ones among many low. With as many high as low they all ended in one line
float far(vec2 q, float top) { float n = .7 * unoise(97, vec3(q / (6. * top), 0)) + .3 * unoise(98, vec3(q / (2.6 * top), 0)); n = clamp((n - .32) / .5, 0., 1.); return mix(.5, HEAPED, n * n); }
// Of a heap: what of a square metre's dust is in a metre of a cell from lo up once this share of it is given. The column stands filled evenly up to a top that rises as the dust comes, so what a step adds while it rises is all where the top went, whatever the
// step. Spread over the whole height at every step the low part had of all of them and the top of the last alone: a heap's was so thin beside it that the detail left scraps of it, puffs over clean air. Near by, in narrow cells, ridges are low and thick and keep the accepted rise of STEEP
float filled(float share, float lo, float high, float surface, float top) {
    float up = clamp(top * share / lifted(STEEPFAR) /* top is no less than a cell */, max(high, .5), top); return share * within(lo, lo + high, surface, up) / (up * high);
}
void lift() {
    if ((live[list[OFS + int(gl_WorkGroupID.x >> 3)]].awake & eighthOf(int(gl_WorkGroupID.x & 7u))) == uvec2(0)) return;
    float sky = -1.; cell(); ivec3 at = tex(bi, c); vec4 s = vec4(0), s2 = vec4(0); bool any_ = false; if (texelFetch(A, at, 0).w <= 0.) return;
    vec3 h = CELL[br[bi].org.w], x = pos(bi, vec3(c) + .5);
    for (int k = 0; k < WAVES; k++) {
        vec2 q = x.xz - WAT[k].xy; float r = length(q); if (r >= WAT[k].z) continue;
        vec4 t = course(k, r), th = thrown(k, r); float broad = wide(th, h.x), heap = broad > 0. ? far(q, th.z) : 0.; if (th.y > 0.) t.x += late(q, th.z) * t.y; float given = lifted((WAGE[k].y - t.x) / t.y), had = lifted((WAGE[k].x - t.x) / t.y), share = given - had, warm = t.z > 0. ? clamp((WAGE[k].y - t.x) / t.w, 0., 1.) - clamp((WAGE[k].x - t.x) / t.w, 0., 1.) : 0.;
        if (share <= 0. && warm <= 0.) continue;
        int n; vec4 g = ground(k, q, n); vec4 kind = KIND[n]; float lo = x.y - .5 * h.y, top = max(g.w, .5), low, stood = 1., full; if (lo >= g.x + max(top * (th.y > 0. ? max(HEAPED, TALL) : 1.), h.y)) continue;
        if (th.y > 0.) { float foot = footing(bi, vec3(x.x, g.x + .1, x.z)); if (foot != h.x) { broad = wide(th, foot); heap = broad > 0. ? far(q, th.z) : 0.; } if (lo >= g.x + max(top * tallest(th, foot), h.y)) continue; }
        if (th.y > 0.) { stood = mix(min(BORN * stands(q, th.z), TALL), heap, broad); full = max(max(stood * g.w, h.y), .5); top = max(max(stood * min(((WAGE[k].y - t.x) / t.y + .02) / STEEP, 1.) * g.w, h.y), .5); }
        low = th.y > 0. ? max(max(WARM * g.w, h.y), .5) : top; float in_ = within(lo, lo + h.y, g.x, top) / (top * h.y), hot = within(lo, lo + h.y, g.x, low) / (low * h.y);
        if (broad > 0. && share > 0.) in_ = mix(in_, max(filled(given, lo, h.y, g.x, full) - filled(had, lo, h.y, g.x, full), 0.) / share, broad);
        if (in_ + hot <= 0.) continue;
        // only under open air: the map of surfaces is too coarse for the walls of a room
        if (sky < 0.) sky = sight(bi, x, x + vec3(0, 16. * h.y, 0)); if (sky == 0.) break;
        vec2 e = share * g.yz * in_ * (th.y > 0. ? clamp(mix(SPREAD, SPREADFAR, broad) * stood, mix(THIN, THINFAR, broad), mix(THICK, SPREADFAR * HEAPED, broad)) : 1.), dry = e * (1. - kind.z); s.yz += dry; s.w += warm * t.z * kind.w * hot; s2 += vec4((e.x + e.y) * kind.z, 0, (dry.x + dry.y) * kind.xy); any_ = true;
    }
    if (any_) { imageStore(O, at, grown(imageLoad(O, at), s, at)); imageStore(O2, at, grown(imageLoad(O2, at), s2, at)); if (!covered()) { float v = s.y * h.x * h.y * h.z, w = floor(v / 32.); atomicAdd(gL, uint((v - w * 32.) * 8192. + rnd(uvec3(br[bi].org.xyz * 16 + c + 40000) + uint(WAGE[0].y * 997.)))); if (w > 0.) atomicAdd(gW, uint(w)); } }
}
void add(uint n) { if (n == 0u) return; uint l = atomicAdd(low, n); if (l + n < l) atomicAdd(high, 1u); }
void main() {
    if (gl_LocalInvocationIndex == 0u) { gL = 0u; gW = 0u; }
    barrier(); lift(); barrier();
    if (gl_LocalInvocationIndex == 0u) { add(gL); add(gW << 18); if (gW >> 14 > 0u) atomicAdd(high, gW >> 14); }
}
