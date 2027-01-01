#version 430 core
const int NX = 288, NZ = 264, NB = 36, NBZ = 33, NP = 200, FX = 256, FZ = 28, CAP = 8192; const float HX = 143.5, MEAN = 0.5916435718536377;
layout(std140, binding = 0) uniform U { vec4 U_[23]; };
layout(std140, binding = 1) uniform Ar { vec4 XO[10], XL[10], KO[6], KL[6]; };
#define s_vort U_[0].xyz
#define s_w1 U_[1]
#define s_w2 U_[2]
#define ft_o0 U_[3].xyz
#define ft_o1 U_[4].xyz
#define s_wind int(U_[5].x)
#define s_w0 (U_[5].y)
#define s_w5 (U_[5].z)
#define s_zw (U_[5].w)
#define s_vmax (U_[6].x)
#define s_rc (U_[6].y)
#define s_hv (U_[6].z)
#define s_rs (U_[6].w)
#define s_b (U_[7].x)
#define s_a (U_[7].y)
#define s_zc (U_[7].z)
#define s_om (U_[7].w)
#define s_U (U_[8].x)
#define s_da (U_[8].y)
#define s_db (U_[8].z)
#define s_W (U_[8].w)
#define s_wake (U_[9].x)
#define s_pull (U_[9].y)
#define s_free (U_[9].z)
#define s_head (U_[9].w)
#define s_zf (U_[10].x)
#define s_h (U_[10].y)
#define s_grow (U_[10].z)
#define ed_cap (U_[10].w)
#define s_V (U_[11].x)
#define s_gro (U_[11].y)
#define ed_edge (U_[11].z)
#define ed_stem (U_[11].w)
#define s_late (U_[12].x)
#define ed_big (U_[12].y)
#define s_par (U_[12].z)
#define s_dt (U_[12].w)
#define sk_amp (U_[13].x)
#define s_skirt (U_[13].y)
#define s_gone (U_[13].z)
#define ed_lumps (U_[13].w)
#define s_lob (U_[14].x)
#define ed_feed (U_[14].y)
#define ed_out (U_[14].z)
#define s_sec (U_[14].w)
#define s_bell (U_[15].x)
#define s_zbell (U_[15].y)
#define ed_cool (U_[15].z)
#define s_roll (U_[15].w)
#define s_age (U_[16].x)
#define s_last (U_[16].y)
#define s_young (U_[16].z)
#define s_cold (U_[16].w)
#define s_fresh (U_[17].x)
#define s_lc (U_[17].y)
#define s_wet (U_[17].z)
#define s_edge0 (U_[17].w)
#define s_flat (U_[18].x)
#define ed_crisp (U_[18].y)
#define s_dirty (U_[18].z)
#define ed_clock (U_[18].w)
#define ed_zs (U_[19].x)
#define ft_rf (U_[19].y)
#define ft_uf (U_[19].z)
#define ft_H (U_[19].w)
#define ft_t (U_[20].x)
#define ft_wind int(U_[20].y)
#define ft_draw (U_[20].z)
#define ft_ph0 (U_[20].w)
#define ft_ph1 (U_[21].x)
#define ft_dt (U_[21].y)
#define ft_bare (U_[21].z)
#define ft_loss (U_[21].w)
#define z_zs (U_[22].x)
#define z_rs (U_[22].y)
#define z_np (U_[22].z)
#define z_many (U_[22].w)

layout(std430, binding = 0) readonly buffer B0 { vec4 dd[]; };
layout(std430, binding = 1) buffer B1 { uint old_[]; };
layout(std430, binding = 2) buffer B2 { uint new_[]; };
layout(std430, binding = 3) buffer B3 { uint list_[]; };
layout(std430, binding = 4) buffer B4 { uint call_[4]; };
layout(std430, binding = 5) buffer B5 { uint mark_[]; };
layout(binding = 8) uniform sampler3D NOISE; layout(binding = 9) uniform sampler3D TILE; layout(binding = 10) uniform sampler3D X10; layout(binding = 11) uniform sampler3D X6;
int bix(ivec3 b) { return (b.x * NB + b.y) * NBZ + b.z; }
ivec3 unbix(int n) { return ivec3(n / NBZ / NB, n / NBZ % NB, n % NBZ); }
ivec3 lies(uint s, ivec3 c) { int n = int(s) - 1; return ivec3(n & 31, n >> 5 & 31, n >> 10) * 8 + (c & 7); }
float tile(vec3 p) { return textureLod(NOISE, fract(p) + .5 / 96., 0.).x; }
vec3 tilev(vec3 p) { return textureLod(TILE, fract(p) + .5 / 64., 0.).xyz; }
vec3 drift(sampler3D X, int q, int n, vec3 c) { vec3 a = clamp((c - 3.5) / 8., vec3(0), vec3(NB, NB, NBZ) - 1.001); a.z += float(q * NBZ); return textureLod(X, (a + .5) / vec3(NB, NB, NBZ * n), 0.).xyz; }
vec3 at4(int q, vec3 c) { return drift(X10, q, 10, c); }
vec3 at4k(int q, vec3 c) { return drift(X6, q, 6, c); }
layout(local_size_x = 8, local_size_y = 8, local_size_z = 8) in;
vec4 qaxis(vec3 a, float w) { return vec4(a * sin(.5 * w), cos(.5 * w)); } vec4 qmul(vec4 a, vec4 b) { return vec4(a.w * b.xyz + b.w * a.xyz + cross(a.xyz, b.xyz), a.w * b.w - dot(a.xyz, b.xyz)); }
vec3 qback(vec4 q, vec3 v) { return v * (2. * q.w * q.w - 1.) - cross(q.xyz, v) * q.w * 2. + q.xyz * dot(q.xyz, v) * 2.; }
layout(std430, binding = 6) buffer B6 { vec4 pa[NP], pb[NP], pc[NP], pd[NP], pe[NP]; };
layout(rg16, binding = 0) uniform writeonly image3D O; shared uint near[NP]; shared uint n_;
void main() { ivec3 g_ = unbix(int(list_[gl_WorkGroupID.x])) * 8 + ivec3(gl_LocalInvocationID), at_ = lies(gl_WorkGroupID.x + 1u, g_); int i = g_.x, j = g_.y, k = g_.z;

    vec3 mid = (vec3(unbix(int(list_[gl_WorkGroupID.x])) * 8) + 3.5 - vec3(HX, HX, -.5)) * s_h; int me = int(gl_LocalInvocationIndex); if (me == 0) n_ = 0u; barrier();
    if (me < NP && s_par > 0. && pc[me].w >= .5 * s_h && distance(mid, pc[me].xyz) < 1.35 * pc[me].w + 6.1 * s_h) near[atomicAdd(n_, 1u)] = uint(me);
    barrier(); vec2 o = vec2(0); vec3 p = (vec3(g_) - vec3(HX, HX, -.5)) * s_h;
    for (uint a = 0u; a < n_; a++) { uint q = near[a]; vec3 l = (p - pc[q].xyz) / pc[q].w; float d = length(l); if (d > 1.35) continue; l = qback(pb[q], l); vec3 t = l * .24 + vec3(.137, .291, .533) * (float(q) + 5000.);
        float w = .6 * tile(t) + .4 * tile(t * 2.3), m = clamp((1.1 + .5 * (w - .5) - d) / 0.6, 0., 1.); o = max(o, vec2(m, m * pd[q].y)); }
    imageStore(O, at_, vec4(o, 0., 0.)); }