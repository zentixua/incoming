#version 430 core
// What the rays around each ray of this frame agree on, over a window so wide and soft that its place does not matter: for matter close by, where the few rays of a narrow
// one leave a net of dots (resolve.csh). Once for a ray, a quarter of the pixels, and only where matter is near: the join itself reads it four times.
layout(local_size_x = 8, local_size_y = 8) in;
layout(rgba16f, binding = 0) uniform image2D O;    // four pictures side by side: mean, how far rays differ from it, mean of a wider window, the later solution less the earlier
layout(rg16f, binding = 1) uniform writeonly image2D OF;     // how far a ray is from the next, share of how far from any: 1 is grain, 0 folds; below 0: nothing is known | nearest matter hereabouts, m
layout(binding = 0) uniform sampler2D NOW;
layout(binding = 1) uniform sampler2D AUX;
uniform vec4 PIX;                                           // size, angle of a pixel
uniform vec2 MIX;                                           // the later solution's share, the frame's number: march.csh
#include rays
uniform ivec4 AREA;                                         // where there may be matter: first pixel, one past the last
#include alike
#include apart
#define TILE
#include tile
// Where every second ray is enough (march.csh): what rays of a tile differ by, and how fast their mean changes, parts of its light a frame. The second is for a wave of dust that closes over
// the eye: the light falls by half in a few frames, and tiles whose rays waited stood in it as squares.
const float CALM = .03, STEADY = .006;
const int FAR = 3; const vec3 EYES = vec3(.2126, .7152, .0722);
shared uint light_, was_;      // of the tile, in this frame and the last
shared uint seen_, close_, dust_;                                  // whether any ray a pixel of the group judges by met matter; the nearest of it or of the scene, and of it alone, cm
ivec2 pixel(ivec2 r) { return r * 2 + turnOf(); }
bool outside(ivec2 p) { return any(lessThan(p, AREA.xy)) || any(greaterThanEqual(p, AREA.zw)); }
float side(ivec2 p) { return later(p, MIX.y, MIX.x) ? 1. : 0.; }
vec3 pair(vec4 v, vec4 last, float g, float lg, float w) { vec3 by = v.rgb - last.rgb; return w * vec3(dot(by * by, EYES), 1., abs(g - lg)); }
// Not for this tile, nor for those beside: what differs moves
void differs(ivec2 q) {
    for (int k = 0; k < 9; k++) { ivec2 p = (q & ~15) + 16 * (ivec2(k % 3, k / 3) - 1); if (!outside(p) && (tileOf(p) & DIFFER) == 0u) atomicOr(tile[tileAt(p)], DIFFER); }
}
void look() {
    ivec2 r = ivec2(gl_GlobalInvocationID.xy) + (AREA.xy >> 1), first_ = ivec2(gl_WorkGroupID.xy) * 8 + (AREA.xy >> 1) - FAR, q = pixel(r); int wide = 8 + 2 * FAR;
    if (gl_LocalInvocationIndex == 0u) { light_ = 0u; was_ = 0u; seen_ = 0u; close_ = 1000000u; dust_ = 900000u; }
    barrier();
    uint met = 0u, near = 1000000u, dust = 900000u; bool any_ = (tileOf(q) & NEAR) != 0u;
    for (int k = int(gl_LocalInvocationIndex); any_ && k < wide * wide; k += 64) { ivec2 p = pixel(first_ + ivec2(k % wide, k / wide)); if (outside(p)) continue; vec4 v = texelFetch(NOW, p, 0); uint x = uint(min(texelFetch(AUX, p, 0).x, 9000.) * 100.); if (v != vec4(0, 0, 0, 1)) met = 1u; if (v.a < .98) dust = min(dust, x); near = min(near, x); }
    if (met != 0u) atomicOr(seen_, 1u); atomicMin(close_, near); atomicMin(dust_, dust);
    barrier();
    ivec2 z = imageSize(OF); if (any(greaterThanEqual(r, z))) return;
    if (seen_ == 0u || float(close_) * .01 * PIX.z >= .081 || outside(q)) { imageStore(OF, r, vec4(-1)); if (gl_LocalInvocationIndex == 0u && !outside(q)) differs(q); return; }
    vec2 x = texelFetch(AUX, q, 0).xy; vec4 self = texelFetch(NOW, q, 0), wm = vec4(0), wm2 = vec4(0), wf = vec4(0), wm1 = vec4(0); float wn = 0., wfn = 0., wn1 = 0., wf1 = 0.;     // *1: the later solution's
    // How far rays side by side differ, along rows and columns: sum, weights, and those of pairs that see both solutions. The one before is kept, not read again
    vec3 rows = vec3(0), cols = vec3(0);
    for (int j = -FAR; j <= FAR; j++) {
        vec4 last = vec4(0); float lg = 0., lw = 0.;
        for (int i = -FAR; i <= FAR; i++) {
            ivec2 p = q + 2 * ivec2(i, j); if (outside(p)) { lw = 0.; continue; }
            vec4 v = texelFetch(NOW, p, 0); vec2 a = texelFetch(AUX, p, 0).xy; if (!alike(a, v.a, x, self.a)) { lw = 0.; continue; }
            float r2 = float(i * i + j * j) * 4., g = side(p), l = together(v, a.x, self, x.x), w = l * exp(-.07 * r2), u = l * exp(-.02 * r2);
            wm += w * v; wm2 += w * v * v; wn += w; wm1 += g * w * v; wn1 += g * w; wf += u * v; wfn += u; wf1 += g * u;
            rows += pair(v, last, g, lg, lw * l); last = v; lg = g; lw = w;
        }
    }
    for (int i = -2; i <= 2; i += 2) {      // every second column tells enough
        vec4 last = vec4(0); float lg = 0., lw = 0.;
        for (int j = -FAR; j <= FAR; j++) {
            ivec2 p = q + 2 * ivec2(i, j); if (outside(p)) { lw = 0.; continue; }
            vec4 v = texelFetch(NOW, p, 0); vec2 a = texelFetch(AUX, p, 0).xy; if (!alike(a, v.a, x, self.a)) { lw = 0.; continue; }
            float g = side(p), l = together(v, a.x, self, x.x); cols += pair(v, last, g, lg, lw * l); last = v; lg = g; lw = l * exp(-.28 * float(i * i + j * j));
        }
    }
    float steps = rows.y + 2. * cols.y, step_ = rows.x + 2. * cols.x, mixed = rows.z + 2. * cols.z;
    if (steps == 0.) { imageStore(OF, r, vec4(-1)); return; }
    vec4 d = wn1 > .02 * wn && wn1 < .98 * wn ? wm1 / wn1 - (wm - wm1) / (wn - wn1) : vec4(0); float of1 = wn1 / wn; step_ = max(step_ - mixed * dot(d.rgb * d.rgb, EYES), 0.);
    wm /= wn; vec4 of = max(wm2 / wn - wm * wm - of1 * (1. - of1) * d * d, 0.);
    imageStore(OF, r, vec4(min(step_ / steps / max(2. * dot(of.rgb, EYES), 1e-9), 100.), float(dust_) * .01, 0., 0.));
    vec4 mean = wm + (MIX.x - of1) * d; float l = dot(mean.rgb, EYES);
    atomicAdd(light_, uint(min(l, 500.) * 1e5)); atomicAdd(was_, uint(min(dot(imageLoad(O, r).rgb, EYES), 500.) * 1e5));
    if (wm.a < .03 && of.a < 1e-3 && dot(of.rgb, EYES) < CALM * CALM * l * l) atomicOr(tile[tileAt(q)], AGREE); else differs(q);
    imageStore(O, r, mean); imageStore(O, r + ivec2(z.x, 0), sqrt(of)); imageStore(O, r + ivec2(0, z.y), wf / wfn + (MIX.x - wf1 / wfn) * d); imageStore(O, r + z, d);
}
void main() {
    look(); barrier();
    if (gl_LocalInvocationIndex == 0u && abs(float(light_) - float(was_)) > STEADY * float(light_)) differs(pixel(ivec2(gl_GlobalInvocationID.xy) + (AREA.xy >> 1)));
}
