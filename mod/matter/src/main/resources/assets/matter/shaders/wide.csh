#version 430 core
// What the rays around each ray of this frame agree on, over a window so wide and soft that its place does not matter: for matter close by, where the few rays of a narrow
// one leave a net of dots (resolve.csh). Once for a ray, a quarter of the pixels, and only where matter is near: the join itself reads it four times.
layout(local_size_x = 8, local_size_y = 8) in;
layout(rgba16f, binding = 0) uniform writeonly image2D O;    // four pictures side by side: mean, how far rays differ from it, mean of a wider window, the later solution less the earlier
layout(r16f, binding = 1) uniform writeonly image2D OF;      // how far a ray is from the next, share of how far from any: 1 is grain, 0 folds; below 0: nothing is known
layout(binding = 0) uniform sampler2D NOW;
layout(binding = 1) uniform sampler2D AUX;
uniform vec4 PIX;                                           // size, angle of a pixel
uniform vec2 MIX;                                           // the later solution's share, the frame's number: march.csh
#include rays
uniform ivec4 AREA;                                         // where there may be matter: first pixel, one past the last
#include alike
const int FAR = 3; const vec3 EYES = vec3(.2126, .7152, .0722);
shared uint seen_, close_;                                  // whether any ray a pixel of the group judges by met matter; the nearest of it or of the scene, cm
ivec2 pixel(ivec2 r) { return r * 2 + turnOf(); }
bool outside(ivec2 p) { return any(lessThan(p, AREA.xy)) || any(greaterThanEqual(p, AREA.zw)); }
float side(ivec2 p) { return later(p, MIX.y, MIX.x) ? 1. : 0.; }
void main() {
    ivec2 r = ivec2(gl_GlobalInvocationID.xy) + (AREA.xy >> 1), first_ = ivec2(gl_WorkGroupID.xy) * 8 + (AREA.xy >> 1) - FAR, q = pixel(r); int wide = 8 + 2 * FAR;
    if (gl_LocalInvocationIndex == 0u) { seen_ = 0u; close_ = 1000000u; }
    barrier();
    uint met = 0u, near = 1000000u;
    for (int k = int(gl_LocalInvocationIndex); k < wide * wide; k += 64) { ivec2 p = pixel(first_ + ivec2(k % wide, k / wide)); if (outside(p)) continue; if (texelFetch(NOW, p, 0) != vec4(0, 0, 0, 1)) met = 1u; near = min(near, uint(min(texelFetch(AUX, p, 0).x, 9000.) * 100.)); }
    if (met != 0u) atomicOr(seen_, 1u); atomicMin(close_, near);
    barrier();
    ivec2 z = imageSize(OF); if (any(greaterThanEqual(r, z))) return;
    if (seen_ == 0u || float(close_) * .01 * PIX.z >= .081 || outside(q)) { imageStore(OF, r, vec4(-1)); return; }
    vec2 x = texelFetch(AUX, q, 0).xy; vec4 wm = vec4(0), wm2 = vec4(0), wf = vec4(0), wm1 = vec4(0); float wn = 0., wfn = 0., step_ = 0., steps = 0., wn1 = 0., wf1 = 0., mixed = 0.;     // *1: the later solution's; mixed: pairs of both
    for (int j = -FAR; j <= FAR; j++) for (int i = -FAR; i <= FAR; i++) {
        ivec2 p = q + 2 * ivec2(i, j); if (outside(p) || !alike(texelFetch(AUX, p, 0).xy, x)) continue;
        vec4 v = texelFetch(NOW, p, 0); float r2 = float(i * i + j * j) * 4., g = side(p), w = exp(-.07 * r2), u = exp(-.02 * r2);
        wm += w * v; wm2 += w * v * v; wn += w; wm1 += g * w * v; wn1 += g * w; wf += u * v; wfn += u; wf1 += g * u;
        for (int a = 0; a < 2; a++) { ivec2 o = a == 0 ? ivec2(2, 0) : ivec2(0, 2), e = p + o; if ((a == 0 ? i : j) == FAR || outside(e) || !alike(texelFetch(AUX, e, 0).xy, x)) continue; vec3 by = texelFetch(NOW, e, 0).rgb - v.rgb; step_ += w * dot(by * by, EYES); steps += w; mixed += w * abs(side(e) - g); }
    }
    if (steps == 0.) { imageStore(OF, r, vec4(-1)); return; }
    vec4 d = wn1 > .02 * wn && wn1 < .98 * wn ? wm1 / wn1 - (wm - wm1) / (wn - wn1) : vec4(0); float of1 = wn1 / wn; step_ = max(step_ - mixed * dot(d.rgb * d.rgb, EYES), 0.);
    wm /= wn; vec4 of = max(wm2 / wn - wm * wm - of1 * (1. - of1) * d * d, 0.);
    imageStore(OF, r, vec4(min(step_ / steps / max(2. * dot(of.rgb, EYES), 1e-9), 100.)));
    imageStore(O, r, wm + (MIX.x - of1) * d); imageStore(O, r + ivec2(z.x, 0), sqrt(of)); imageStore(O, r + ivec2(0, z.y), wf / wfn + (MIX.x - wf1 / wfn) * d); imageStore(O, r + z, d);
}
