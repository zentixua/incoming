"""The great cloud's own step as GLSL 4.3 compute beside the engine's: the laws are j.py's, the smoke lies in blocks of 8 cells in one atlas. Warp draws only."""
import math, re, sys, time, numpy as np, warp as wp, moderngl
import j, glsl, gl
from j import sm, L8
NX, NZ, NB, NBZ = j.NX, j.NZ, j.NX // 8, j.NZ // 8; CAP = int(j.os.environ.get('CAP', 8192)); FX, FZ = j.FX, j.FZ
AT = 'imageStore({0}, at_, {1});'
def build(c):
    k = {n: v for n, v in vars(j).items() if isinstance(v, (int, float))}; t = glsl.T(j.__file__, k)
    t.shape = dict(f=['GX', 'GX', 'GZ'], D=['NZ'], x=['NP'], src=['NX', 'NX', 'NZ'])
    dd = dict(D=('float', 'dd[{0}].x'), Dz=('float', 'dd[{0}].y'), Dt=('float', 'dd[{0}].z')); oe = {'e.off': ('vec3', 'XO[{0}].xyz'), 'e.w': ('float', 'XO[{0}].w'), 'e.l': ('float', 'XL[{0}].x'), 'sk.off': ('vec3', 'KO[{0}].xyz'), 'sk.w': ('float', 'KO[{0}].w'), 'sk.l': ('float', 'KL[{0}].x'), 'sk.h0': ('float', 'KL[{0}].y')}
    def func(n, ty, a={}): args, b = t.fn(n, a); return f"{ty} {n}({', '.join(args)}) {{\n{b}}}\n"
    LAW = func('outside', 'vec3') + func('girth', 'float') + func('air', 'vec3') + func('capr', 'float') + func('torn', 'float')
    BIG = func('main_air', 'vec3', dd)
    STIR = func('stir', 'vec3', oe)
    here = lambda s, w: f"texelFetch({s}, at_, 0).{w}"
    PATHS = t.fn('paths', dict(dd, **oe, **{'m': ('vec4', ''), 'ue': ('vec3', ''), 'sk.nz': ('float', '')}), 4, stores=dict(cell='cell_ = {v};', lab='lab_ = {v};', hgt='hgt_ = {v};', o='v_ = {v};'), pre='i:int j:int k:int')[1]
    PATHS = PATHS.replace('sampv(', 'sampue(')
    SETTLE = t.fn('settle', {'on[b]': ('int', '(g_[{0}] / 8)')} | dict(P=('float', 'pq_.x'), Q=('float', 'pq_.y'), cell=('float', 'cl_.x'), lab=('float', 'cl_.y'), hgt=('vec2', 'vec2(cl_.z * 2.5 - .5, cl_.w)'), v=('vec3', here('V', 'xyz')), fwd=('vec4', here('F', 'xyzw')), back=('vec4', here('K', 'xyzw')), src=('vec4', 'rd({i})')), 4, stores=dict(dst='imageStore(O, at_, {v});', top='mark({0}, {1}, {2});'), pre='i:int j:int k:int')[1]
    RIDE = t.fn('ride', dict(oe, x=('vec3', 'pe[{0}].xyz'), rel=('float', 'pa[{0}].w'), rot=('vec4', 'pb[{0}]'), at=('vec3', 'pc[{0}].xyz'), rad=('float', 'pc[{0}].w'), deep=('float', 'pd[{0}].x'), q=('float', 'pd[{0}].y')), 1,
                stores=dict(x='pa[{0}].xyz = {v};', rot='pb[{0}] = {v};', q='pd[{0}].y = {v};', at='pc[{0}].xyz = {v};', rad='pc[{0}].w = {v};'), pre='i:int many:float')[1]
    FIRST = t.fn('first', {}, 1, stores=dict(dst='imageStore(O, at_, {v});', t='mark({0}, {1}, {2});'), pre='i:int j:int k:int')[1]
    RIM = func('rim', 'float'); FPATH = t.fn('fpath', dict(D=('float', 'dd[{0}].x')), 1, stores=dict(o='imageStore(O, at_, vec4({v}, 0.));'), pre='i:int j:int k:int')[1]
    FSET = t.fn('fsettle', dict(src=('float', 'texelFetch(A, {i}, 0).x'), fwd=('float', here('F', 'x')), back=('float', here('K', 'x')), v=('vec3', here('V', 'xyz'))), 1, stores=dict(dst='imageStore(O, at_, vec4({v}));'), pre='i:int j:int k:int')[1]
    SHINE = func('burn', 'float') + func('glow', 'vec3') + func('tone', 'vec3'); gk = 'i:int j:int k:int T0:float kt:float n:int'
    LAMPS = t.fn('lamps', {}, 1, stores=dict(o='o_ = {v};', w='w_ = {v};'), pre=gk)[1]; SEEP = t.fn('seep', dict(y=('float', 'texelFetch(Y, {i}, 0).x'), w=('float', 'texelFetch(Y, {i}, 0).y'), f=('float', 'texelFetch(A, {i}, 0).x')), 1, stores=dict(o='o_ = {v};'), pre=gk)[1]; SPREAD = t.fn('spread', dict(f=('float', 'texelFetch(A, {i}, 0).x')), 1, stores=dict(o='o_ = {v};'), pre=gk)[1]
    for n in ('s_h', 's_dt', 's_par', 'z_zs', 'z_rs', 'z_np', 'z_many', 's_a'): t.uni[n] = 'float'
    # --- the numbers of a step in one block
    lay, at = {}, 0
    for n, ty in sorted(t.uni.items(), key=lambda q: q[1] != 'vec4' and q[1] != 'vec3'):
        if ty in ('vec3', 'vec4'): at = (at + 3) // 4 * 4; lay[n] = (at, ty); at += 4
        else: lay[n] = (at, ty); at += 1
    nu = (at + 3) // 4; names = ''.join(f"#define {n} " + (f"U_[{a // 4}]" + ('.xyz' if ty == 'vec3' else '') if ty.startswith('vec') else f"{'int' if ty == 'int' else ''}(U_[{a // 4}].{'xyzw'[a % 4]})") + '\n' for n, (a, ty) in lay.items())
    HEAD = f"""#version 430 core
const int NX = {NX}, NZ = {NZ}, NB = {NB}, NBZ = {NBZ}, NP = {len(c.cap['rel'])}, FX = {FX}, FZ = {FZ}, CAP = {CAP}, GX = NX / 4, GZ = NZ / 4; const float HX = {j.HX}, MEAN = {j.MEAN};
layout(std140, binding = 0) uniform U {{ vec4 U_[{nu}]; }};
layout(std140, binding = 1) uniform Ar {{ vec4 XO[10], XL[10], KO[6], KL[6]; }};
{names}
layout(std430, binding = 0) readonly buffer B0 {{ vec4 dd[]; }};
layout(std430, binding = 1) buffer B1 {{ uint old_[]; }};
layout(std430, binding = 2) buffer B2 {{ uint new_[]; }};
layout(std430, binding = 3) buffer B3 {{ uint list_[]; }};
layout(std430, binding = 4) buffer B4 {{ uint call_[4]; }};
layout(std430, binding = 5) buffer B5 {{ uint mark_[]; }};
layout(binding = 8) uniform sampler3D NOISE; layout(binding = 9) uniform sampler3D TILE; layout(binding = 10) uniform sampler3D X10; layout(binding = 11) uniform sampler3D X6; layout(binding = 12) uniform sampler3D XF;
int bix(ivec3 b) {{ return (b.x * NB + b.y) * NBZ + b.z; }}
ivec3 unbix(int n) {{ return ivec3(n / NBZ / NB, n / NBZ % NB, n % NBZ); }}
ivec3 lies(uint s, ivec3 c) {{ int n = int(s) - 1; return ivec3(n & 31, n >> 5 & 31, n >> 10) * 8 + (c & 7); }}
float tile(vec3 p) {{ return textureLod(NOISE, fract(p) + .5 / 96., 0.).x; }}
vec3 tilev(vec3 p) {{ return textureLod(TILE, fract(p) + .5 / 64., 0.).xyz; }}
vec3 drift(sampler3D X, int q, int n, vec3 c) {{ vec3 a = clamp((c - 3.5) / 8., vec3(0), vec3(NB, NB, NBZ) - 1.001); a.z += float(q * NBZ); return textureLod(X, (a + .5) / vec3(NB, NB, NBZ * n), 0.).xyz; }}
vec3 at4(int q, vec3 c) {{ return drift(X10, q, 10, c); }}
vec3 at4k(int q, vec3 c) {{ return drift(X6, q, 6, c); }}
vec3 at4f(int q, vec3 c) {{ return drift(XF, q, 1, c); }}
"""
    TAPS = lambda fn, tab, tex: f"""
vec4 {fn}(ivec3 c) {{ if (any(lessThan(c, ivec3(0))) || any(greaterThanEqual(c, ivec3(NX, NX, NZ)))) return vec4(0); uint s = {tab}[bix(c >> 3)]; return s == 0u ? vec4(0) : texelFetch({tex}, lies(s, c), 0); }}
"""
    TAP4 = lambda tab, tex: f"""
vec4 tap4(vec3 c) {{
    c.z = max(c.z, 0.); ivec3 a = ivec3(floor(c)); if (a.x < 0 || a.y < 0 || any(greaterThanEqual(a + 1, ivec3(NX, NX, NZ)))) return vec4(0); vec3 x = c - vec3(a), y = 1. - x; vec4 o = vec4(0); ivec3 l = a & 7;
    if (all(lessThan(l, ivec3(7)))) {{ uint s = {tab}[bix(a >> 3)]; if (s == 0u) return o; ivec3 t = lies(s, a);
        return ((texelFetch({tex}, t, 0) * y.z + texelFetch({tex}, t + ivec3(0, 0, 1), 0) * x.z) * y.y + (texelFetch({tex}, t + ivec3(0, 1, 0), 0) * y.z + texelFetch({tex}, t + ivec3(0, 1, 1), 0) * x.z) * x.y) * y.x
             + ((texelFetch({tex}, t + ivec3(1, 0, 0), 0) * y.z + texelFetch({tex}, t + ivec3(1, 0, 1), 0) * x.z) * y.y + (texelFetch({tex}, t + ivec3(1, 1, 0), 0) * y.z + texelFetch({tex}, t + ivec3(1, 1, 1), 0) * x.z) * x.y) * x.x; }}
    for (int m = 0; m < 8; m++) {{ ivec3 d = ivec3(m & 1, m >> 1 & 1, m >> 2), b = a + d; uint s = {tab}[bix(b >> 3)]; if (s != 0u) {{ vec3 w = mix(y, x, vec3(d)); o += texelFetch({tex}, lies(s, b), 0) * (w.x * w.y * w.z); }} }}
    return o;
}}
"""
    SAMPV = """
vec3 mine;                                  // the speed at the asking cell: stands in where no block lies
vec3 sampv(vec3 c) {
    c = clamp(c, vec3(0), vec3(NX, NX, NZ) - 1.001); ivec3 a = ivec3(c); vec3 x = c - vec3(a), y = 1. - x; ivec3 l = a & 7; bool one = all(lessThan(l, ivec3(7))); uint s = new_[bix(a >> 3)]; vec3 o = vec3(0);
    if (one) { if (s == 0u) return mine; ivec3 t = lies(s, a);
        return ((texelFetch(V, t, 0).xyz * y.z + texelFetch(V, t + ivec3(0, 0, 1), 0).xyz * x.z) * y.y + (texelFetch(V, t + ivec3(0, 1, 0), 0).xyz * y.z + texelFetch(V, t + ivec3(0, 1, 1), 0).xyz * x.z) * x.y) * y.x
             + ((texelFetch(V, t + ivec3(1, 0, 0), 0).xyz * y.z + texelFetch(V, t + ivec3(1, 0, 1), 0).xyz * x.z) * y.y + (texelFetch(V, t + ivec3(1, 1, 0), 0).xyz * y.z + texelFetch(V, t + ivec3(1, 1, 1), 0).xyz * x.z) * x.y) * x.x; }
    for (int m = 0; m < 8; m++) { ivec3 d = ivec3(m & 1, m >> 1 & 1, m >> 2), b = a + d; s = new_[bix(b >> 3)]; vec3 w = mix(y, x, vec3(d)); o += (s == 0u ? mine : texelFetch(V, lies(s, b), 0).xyz) * (w.x * w.y * w.z); }
    return o;
}
"""
    UE = """layout(binding = 1) uniform sampler3D UE_;
// the eddies of every second cell, between them in a straight line; where no block lies the own cell's stand in
vec3 sampue(vec3 c) { c = clamp(c, vec3(0), vec3(NX / 2, NX / 2, NZ / 2) - 1.001); ivec3 a = ivec3(c); vec3 x = c - vec3(a), y = 1. - x, o = vec3(0); ivec3 own = unbix(int(list_[gl_WorkGroupID.x])) * 4;
    for (int m = 0; m < 8; m++) { ivec3 d = ivec3(m & 1, m >> 1 & 1, m >> 2), b = a + d; uint s = new_[bix(b >> 2)]; if (s == 0u) { b = clamp(b, own, own + 3); s = gl_WorkGroupID.x + 1u; } int n = int(s) - 1; vec3 w = mix(y, x, vec3(d)); o += texelFetch(UE_, ivec3(n & 31, n >> 5 & 31, n >> 10) * 4 + (b & 3), 0).xyz * (w.x * w.y * w.z); }
    return o; }
"""
    BLOCK = "layout(local_size_x = 8, local_size_y = 8, local_size_z = 8) in;\n"; CELL = "ivec3 g_ = unbix(int(list_[gl_WorkGroupID.x])) * 8 + ivec3(gl_LocalInvocationID), at_ = lies(gl_WorkGroupID.x + 1u, g_); int i = g_.x, j = g_.y, k = g_.z;\n"
    MARK = "void mark(int x, int y, int z) { int n = bix(ivec3(x, y, z)); if (mark_[n] == 0u) mark_[n] = 1u; }\n"; OUT = "layout(rgba16f, binding = 0) uniform writeonly image3D O;\n"; OUTM = OUT.replace('16f', '16')     # smoke lies between 0 and 1: whole numbers of 16 bits round, halves are cut off and lose a little each step
    Q = """vec4 qaxis(vec3 a, float w) { return vec4(a * sin(.5 * w), cos(.5 * w)); } vec4 qmul(vec4 a, vec4 b) { return vec4(a.w * b.xyz + b.w * a.xyz + cross(a.xyz, b.xyz), a.w * b.w - dot(a.xyz, b.xyz)); }
vec3 qback(vec4 q, vec3 v) { return v * (2. * q.w * q.w - 1.) - cross(q.xyz, v) * q.w * 2. + q.xyz * dot(q.xyz, v) * 2.; }
layout(std430, binding = 6) buffer B6 { vec4 pa[NP], pb[NP], pc[NP], pd[NP], pe[NP]; };
"""
    S = {}
    S['find'] = HEAD + """layout(local_size_x = 64) in;
void main() { int n = int(gl_GlobalInvocationID.x); if (n >= NB * NB * NBZ) return; ivec3 b = unbix(n); bool y = mark_[n] != 0u; mark_[n] = 0u;
    if (float(b.z) <= z_zs) { vec2 x = vec2(b.xy) * 8. + 3.5 - HX; if (dot(x, x) < z_rs * z_rs) y = true; }
    new_[n] = 0u; if (y) { uint a = atomicAdd(call_[0], 1u); if (a < uint(CAP)) { list_[a] = uint(n); new_[n] = a + 1u; } } }"""
    S['cap'] = HEAD + "layout(local_size_x = 1) in; void main() { call_[3] = call_[0]; call_[0] = min(call_[0], uint(CAP)); }"
    S['first'] = HEAD + BLOCK + OUTM + MARK + LAW + "void main() { " + CELL + FIRST + "}"
    rid = lambda X, W, n: HEAD + f"layout(local_size_x = 4, local_size_y = 4, local_size_z = 4) in; layout(rgba32f, binding = 0) uniform writeonly image3D O;\n" + LAW + BIG + f"""void main() {{ ivec3 g = ivec3(gl_GlobalInvocationID); if (any(greaterThanEqual(g, ivec3(NB, NB, NBZ * {n})))) return; int q = g.z / NBZ; if ({W}[q].{'y' if n == 10 else 'z'} > 0.) {{ imageStore(O, g, vec4(0)); return; }}
    vec3 c = vec3(g.xy, g.z % NBZ) * 8. + 3.5, v = main_air(c, vec3(0)) * s_dt; imageStore(O, g, vec4({X}(q, c - v) - v, 0.)); }}"""
    S['drift'] = rid('at4', 'XL', 10); S['drift6'] = rid('at4k', 'KL', 6); S['driftf'] = re.sub(r" if \(FAR.*?return; \}", "", rid('at4f', 'FAR', 1))
    GC = "layout(local_size_x = 8, local_size_y = 8, local_size_z = 8) in;\n"; GM = "void main() { ivec3 at_ = ivec3(gl_GlobalInvocationID); if (any(greaterThanEqual(at_, ivec3(GX, GX, GZ)))) return; int i = at_.x, j = at_.y, k = at_.z; "      # light from within (j.py, glowfield): its brightness and what each block lets through; then from block to block
    S['lamps'] = HEAD + GC + "layout(rg16f, binding = 0) uniform writeonly image3D O; layout(binding = 0) uniform sampler3D M; uniform vec2 FIRE;\n" + TAPS('rd', 'old_', 'M') + "vec4 at3(int i, int j, int k) { return rd(clamp(ivec3(i, j, k), ivec3(0), ivec3(NX, NX, NZ) - 1)); }\n" + SHINE + GM + "float T0 = FIRE.x, kt = FIRE.y, o_, w_;\n" + LAMPS + "imageStore(O, at_, vec4(o_, w_, 0., 0.)); }"
    S['seep'] = HEAD + GC + "layout(rg16f, binding = 0) uniform writeonly image3D O; layout(binding = 0) uniform sampler3D Y; layout(binding = 1) uniform sampler3D A;\n" + GM + "float o_;\n" + SEEP + "imageStore(O, at_, vec4(o_, 0., 0., 0.)); }"
    S['spread'] = HEAD + GC + "layout(rg16f, binding = 0) uniform writeonly image3D O; layout(binding = 1) uniform sampler3D A;\n" + GM + "const int n = 1; float o_;\n" + SPREAD + "imageStore(O, at_, vec4(o_, 0., 0., 0.)); }"
    S['parcels'] = HEAD + Q + LAW + STIR + "layout(local_size_x = 64) in; void main() { int i = int(gl_GlobalInvocationID.x); if (i >= NP) return; float many = z_many;\n" + RIDE + "}"
    S['keep'] = HEAD + Q + 'layout(local_size_x = 64) in; void main() { uint i = gl_GlobalInvocationID.x; if (i < uint(NP)) pe[i] = pa[i]; }'      # all see where the others were, whoever comes first
    S['speed'] = HEAD + BLOCK + OUT + "layout(rgba16, binding = 1) uniform writeonly image3D C; layout(binding = 0) uniform sampler3D M;\n" + TAPS('rd', 'old_', 'M') + "vec4 at3(int i, int j, int k) { return rd(clamp(ivec3(i, j, k), ivec3(0), ivec3(NX, NX, NZ) - 1)); }\n" + LAW + BIG + STIR \
        + UE + "void main() { " + CELL + "float cell_, lab_; vec2 hgt_; vec3 v_;\n" + PATHS + "    imageStore(O, at_, vec4(v_, 0.)); imageStore(C, at_, vec4(cell_, lab_, (hgt_.x + .5) * .4, hgt_.y)); }"
    S['eddies'] = HEAD + "layout(local_size_x = 4, local_size_y = 4, local_size_z = 4) in;\n" + OUT + LAW + STIR + """void main() { ivec3 l = ivec3(gl_LocalInvocationID), g = unbix(int(list_[gl_WorkGroupID.x])) * 4 + l; int n = int(gl_WorkGroupID.x);
    imageStore(O, ivec3(n & 31, n >> 5 & 31, n >> 10) * 4 + l, vec4(stir(vec3(2 * g) + .5), 0.)); }"""
    car = lambda sign, tab: HEAD + BLOCK + OUTM + "layout(binding = 0) uniform sampler3D M; layout(binding = 1) uniform sampler3D V;\n" + SAMPV + TAP4(tab, 'M') + "void main() { " + CELL + f"mine = texelFetch(V, at_, 0).xyz; vec3 c = vec3(g_); imageStore(O, at_, tap4(c - {sign} * sampv(c - .5 * {sign} * mine))); }}"
    S['there'] = car('1.', 'old_'); S['back'] = car('-1.', 'new_')
    S['lumps'] = HEAD + BLOCK + Q + "layout(rg16, binding = 0) uniform writeonly image3D O; shared uint near[NP]; shared uint n_;\n" + f"""void main() {{ {CELL}
    vec3 mid = (vec3(unbix(int(list_[gl_WorkGroupID.x])) * 8) + 3.5 - vec3(HX, HX, -.5)) * s_h; int me = int(gl_LocalInvocationIndex); if (me == 0) n_ = 0u; barrier();
    if (me < NP && s_par > 0. && pc[me].w >= .5 * s_h && distance(mid, pc[me].xyz) < 1.35 * pc[me].w + 6.1 * s_h) near[atomicAdd(n_, 1u)] = uint(me);
    barrier(); vec2 o = vec2(0); vec3 p = (vec3(g_) - vec3(HX, HX, -.5)) * s_h;
    for (uint a = 0u; a < n_; a++) {{ uint q = near[a]; vec3 l = (p - pc[q].xyz) / pc[q].w; float d = length(l); if (d > 1.35) continue; l = qback(pb[q], l); vec3 t = l * .24 + vec3(.137, .291, .533) * (float(q) + 5000.);
        float w = .6 * tile(t) + .4 * tile(t * 2.3), m = clamp(({j.TIGHT} + .5 * (w - .5) - d) / {j.SOFT}, 0., 1.); o = max(o, vec2(m, m * pd[q].y)); }}
    imageStore(O, at_, vec4(o, 0., 0.)); }}"""
    S['settle'] = HEAD + BLOCK + OUTM + MARK + "layout(binding = 0) uniform sampler3D M; layout(binding = 1) uniform sampler3D V; layout(binding = 2) uniform sampler3D F; layout(binding = 3) uniform sampler3D K; layout(binding = 4) uniform sampler3D PQ; layout(binding = 5) uniform sampler3D CL;\n" + TAPS('rd', 'old_', 'M') \
        + "vec4 at3(int i, int j, int k) { return rd(clamp(ivec3(i, j, k), ivec3(0), ivec3(NX, NX, NZ) - 1)); }\n" + SAMPV + LAW + "void main() { " + CELL + "mine = texelFetch(V, at_, 0).xyz; vec2 pq_ = texelFetch(PQ, at_, 0).xy; vec4 cl_ = texelFetch(CL, at_, 0);\n" + SETTLE.replace('mark((ivec3', 'mark((ivec3') + "}"
    FB = "layout(local_size_x = 8, local_size_y = 8, local_size_z = 4) in;\n"; FC = "ivec3 at_ = ivec3(gl_GlobalInvocationID); int i = at_.x, j = at_.y, k = at_.z;\n"; FS = f"layout(binding = 1) uniform sampler3D V; vec3 sampv(vec3 c) {{ vec3 n = vec3(FX, FX, FZ); return textureLod(V, (clamp(c, vec3(0), n - 1.001) + .5) / n, 0.).xyz; }}\n"
    S['g speed'] = HEAD + FB + OUT + LAW + RIM + "void main() { " + FC + FPATH + "}"
    fc = lambda sign: HEAD + FB + FS + "layout(r16, binding = 0) uniform writeonly image3D O; layout(binding = 0) uniform sampler3D A;\nvoid main() { " + FC + f"vec3 n = vec3(FX, FX, FZ), c = vec3(at_), a = c - {sign} * sampv(c - .5 * {sign} * texelFetch(V, at_, 0).xyz); a.z = clamp(a.z, 0., {j.FZ1}); ivec3 b = ivec3(floor(a)); imageStore(O, at_, any(lessThan(b, ivec3(0))) || any(greaterThanEqual(b + 1, ivec3(n))) ? vec4(0) : textureLod(A, (a + .5) / n, 0.)); }}"
    S['g there'] = fc('1.'); S['g back'] = fc('-1.')
    S['g settle'] = HEAD + FB + "layout(r16, binding = 0) uniform writeonly image3D O; layout(binding = 0) uniform sampler3D A; layout(binding = 1) uniform sampler3D V; layout(binding = 2) uniform sampler3D F; layout(binding = 3) uniform sampler3D K;\n" + RIM + "void main() { " + FC + FSET + "}"
    S['bricks'] = HEAD + "layout(local_size_x = 6, local_size_y = 6, local_size_z = 6) in; layout(rgba16f, binding = 0) uniform writeonly image3D O; layout(rgba16f, binding = 1) uniform writeonly image3D O2; layout(binding = 0) uniform sampler3D M; layout(binding = 1) uniform sampler3D G;\n" + TAP4('old_', 'M') + """layout(std430, binding = 7) readonly buffer B7 { vec4 bk[]; };     // low corner from the burst, m; cell across; then up, taps a side
void main() { int n = int(gl_WorkGroupID.x), g = n % 27; n /= 27; ivec3 c = ivec3(gl_LocalInvocationID) + 6 * ivec3(g % 3, g / 3 % 3, g / 9); vec4 a = bk[2 * n], b = bk[2 * n + 1]; int t = int(b.y); vec4 m = vec4(0); float f = 0.;
    for (int k = 0; k < t * t * t; k++) { vec3 x = a.xyz + (vec3(c) - 1. + (vec3(k % t, k / t % t, k / t / t) + .5) / float(t)) * vec3(a.w, b.x, a.w).xzy.xzy; vec3 p = x.xzy; p.z = max(p.z, 0.); float z = p.z / s_h - .5; int z0 = clamp(int(z), 0, NZ - 2); float lean = mix(dd[z0].x, dd[z0 + 1].x, clamp(z - float(z0), 0., 1.));
        m += tap4(vec3((p.x - lean) / s_h + HX, p.y / s_h + HX, z)); if (p.z < float(FZ) * 12.) f += textureLod(G, (vec3(p.x / 12. + float(FX) * .5, p.y / 12. + float(FX) * .5, p.z / 12.)) / vec3(FX, FX, FZ), 0.).x; }
    float w = 1. / float(t * t * t); m *= w; f *= w; float wt = clamp(m.z / max(m.x, .02), 0., 1.), og = .1 * m.x, od = .19 * m.w * (1. - .7 * m.x), e = og + od + .05 * f; vec2 rb = og * mix(vec2(.2, .135), vec2(.88), wt) + od * vec2(.3, .2) + .05 * f * vec2(.35, .22);
    ivec3 to = ivec3(n % 16, n / 16 % 16, n / 256) * 18 + c; imageStore(O, to, vec4(0., e, 0., (288. + 2000. * m.y / max(m.x, .02)) / 5000.)); imageStore(O2, to, vec4(0., 0., rb)); }"""
    return S, lay, nu

class Far:
    def __init__(f, t): f.t = t
    def numpy(f): return np.frombuffer(f.t.read(), 'f4').reshape(NBZ, NB, NB, 4).transpose(2, 1, 0, 3)[None, ..., :3]

class Own(j.Cloud):
    def __init__(c, seed, o):
        super().__init__(seed, o); c.g = g = gl.ctx(); print(g.info['GL_RENDERER'], g.version_code, flush=True); src, c.lay, nu = build(c); c.p = {}
        for n, s in src.items():
            open(f'glsl/{n.replace(" ", "-")}.csh', 'w').write(s)
            try: c.p[n] = g.compute_shader(s)
            except Exception as x: print(n, str(x)[:1500]); sys.exit(1)
        c.mem = 0
        def tex(size, k, ty, data=None, rep=False, near=False):
            q = g.texture3d(size, k, data, dtype=ty); q.filter = (moderngl.NEAREST,) * 2 if near else (moderngl.LINEAR,) * 2; q.repeat_x = q.repeat_y = q.repeat_z = rep; c.mem += size[0] * size[1] * size[2] * k * (4 if ty == 'f4' else 2); return q
        def buf(a): a = np.asarray(a); c.mem += a.nbytes; return g.buffer(a.tobytes())
        no = c.noise.numpy(); ti = c.tile.numpy(); ti = np.concatenate([ti, 0 * ti[..., :1]], -1)
        c.tn = tex((96,) * 3, 1, 'f2', no.transpose(2, 1, 0).astype('f2').tobytes(), True); c.tt = tex((64,) * 3, 4, 'f2', ti.transpose(2, 1, 0, 3).astype('f2').tobytes(), True)
        at = (256, 256, 8 * math.ceil(CAP / 1024)); c.M = [tex(at, 4, 'nu2', near=True) for _ in range(2)]; c.A = {n: tex(at, 4, 'f2' if n == 'V' else 'nu2', near=True) for n in 'VFK'}; c.A['PQ'] = tex(at, 2, 'nu2', near=True); c.A['CL'] = tex(at, 4, 'nu2', near=True)
        c.UE = tex(tuple(v // 2 for v in at), 4, 'f2', near=True)
        z = lambda n: np.zeros((NB * NB * NBZ * n, 4), 'f4').tobytes(); c.X10 = [tex((NB, NB, NBZ * 10), 4, 'f4', z(10)) for _ in range(2)]; c.X6 = [tex((NB, NB, NBZ * 6), 4, 'f4', z(6)) for _ in range(2)]
        c.XF = [tex((NB, NB, NBZ), 4, 'f4', z(1)) for _ in range(2)]; c.GF = [tex((NX // 4, NX // 4, NZ // 4), 2, 'f2', bytes((NX // 4) ** 2 * (NZ // 4) * 4)) for _ in range(3)]
        nf = np.zeros(FX * FX * FZ * 4, 'f2').tobytes(); c.G = [tex((FX, FX, FZ), 1, 'nu2', nf[:len(nf) // 4]) for _ in range(4)]; c.Gv = tex((FX, FX, FZ), 4, 'f2', nf)
        n = NB * NB * NBZ; c.old, c.new, c.list = buf(np.zeros(n, 'u4')), buf(np.zeros(n, 'u4')), buf(np.zeros(CAP, 'u4')); c.call = buf(np.array([0, 1, 1, 0], 'u4')); c.bd = buf(np.zeros((NZ, 4), 'f4')); c.ub = buf(np.zeros(nu * 4, 'f4')); c.ua = buf(np.zeros((32, 4), 'f4'))
        N = len(c.cap['rel']); C = c.cap; p = np.zeros((5, N, 4), 'f4'); p[0, :, :3] = C['x'].numpy(); p[0, :, 3] = c.rel; p[1] = C['rot'].numpy(); p[3, :, 0] = C['deep'].numpy(); p[3, :, 1] = C['q'].numpy(); c.bp = buf(p)
        # the ball: blocks that can hold some of it are asked for
        q = (np.stack(np.meshgrid(np.arange(NB), np.arange(NB), np.arange(NBZ), indexing='ij'), -1) * 8 + 3.5 - [j.HX, j.HX, -.5]) * c.s.h; q[..., 2] -= c.s.zc; R = np.sqrt((q[..., 0] ** 2 + q[..., 1] ** 2) / c.s.a ** 2 + q[..., 2] ** 2 / c.s.b ** 2)
        c.marks = buf((R < 1.25 + 7 * c.s.h / c.s.a).astype('u4')); c.cost = []; c.put(c.s, j.Ed(), {}); c.bind(); c.find(); c.p['find'].run(n // 64 + 1); g.memory_barrier(); c.p['cap'].run(1); g.memory_barrier()
        c.M[0].bind_to_image(0, True, True); c.p['first'].run_indirect(c.call); g.memory_barrier(); c.old, c.new = c.new, c.old
    def find(c): c.call.write(np.array([0, 1, 1, 0], 'u4').tobytes())
    def bind(c):
        c.ub.bind_to_uniform_block(0); c.ua.bind_to_uniform_block(1)
        for k, b in enumerate((c.bd, c.old, c.new, c.list, c.call, c.marks, c.bp)): b.bind_to_storage_buffer(k)
        c.tn.use(8); c.tt.use(9); c.X10[0].use(10); c.X6[0].use(11); c.XF[0].use(12)
    def put(c, s, e, z, f=None):
        u = np.zeros(c.ub.size // 4, 'f4')
        for n, (a, ty) in c.lay.items():
            w, k = n.split('_', 1); o = dict(s=s, ed=e, ft=f).get(w)
            if w == 'z': v = z.get(n, 0.)
            elif w == 'sk': v = z.get(n, 0.)
            elif o is None: v = 0.
            else: v = getattr(o, k)
            if ty.startswith('vec'): u[a:a + int(ty[3])] = [float(v[m]) for m in range(int(ty[3]))] if v != 0. else 0.
            else: u[a] = float(v)
        c.ub.write(u.tobytes())
    def go(c, name, n=None, out=(), read=()):
        for k, t in enumerate(out): t.bind_to_image(k, False, True)
        for k, t in enumerate(read): t.use(k)
        q = c.g.query(time=True)
        with q:
            if n is None: c.p[name].run_indirect(c.call)
            else: c.p[name].run(*n)
            c.g.memory_barrier()
        c.now.append((name, q))
    def step(c, dt):
        o = c.o; w0 = time.perf_counter(); loc = dict(globals(), c=c, dt=dt, o=o); exec(HEADPART, loc); s, D, Dz, Dt, born, sb, big = [loc[k] for k in ('s', 'D', 'Dz', 'Dt', 'born', 'sb', 'big')]
        e = j.Ed(); e.big = big; e.cap = o.cap; e.stem = o.stem; e.crisp = o.crisp; e.edge = o.edge; e.lumps = o.lumps; e.out = o.fade; e.feed = o.feed; e.cool = o.cool; e.zs = c.source(s); c.up = getattr(c, 'up', 0.) + s.W * dt / (5 * s.rs); e.clock = c.up % 1000
        f = c.front(s); c.many = min(10. * c.N0, c.N0 * s.flat ** -1.6); c.now = []
        a = np.zeros((32, 4), 'f4'); a[:10, :3] = c.off; a[:10, 3] = np.abs(np.sin(np.pi * c.ph)); a[10:20, 0] = c.el; a[10:20, 1] = born; a[20:26, :3] = c.so; a[20:26, 3] = np.abs(np.sin(np.pi * c.sp)); a[26:, 0] = c.sl; a[26:, 1] = c.sh; a[26:, 2] = sb[:6]; c.ua.write(a.tobytes())
        c.bd.write(np.stack([D, Dz, Dt, 0 * D], 1).astype('f4').tobytes()); c.put(s, e, dict(z_zs=int(1.6 * e.zs / s.h / 8), z_rs=3 * s.rs / s.h + 8, z_many=c.many), f); c.find(); c.bind(); c.far_on = c.t < 4.5 * j.TR
        if c.far_on: c.go('driftf', (-(-NB // 4), -(-NB // 4), -(-NBZ // 4)), [c.XF[1]]); c.XF.reverse(); c.XF[0].use(12)
        c.far = [Far(c.XF[0])]; c.lean = j.lean(c) if c.lean is None or (c.n % 4 == 0 and c.far_on) else c.lean; amp = j.SWELL * (1 - s.par + s.par * j.CROWN * (1 - sm(j.CROWN0, j.CROWN1, c.t / j.TR))); c.lumpy = amp > 0
        c.put(s, e, dict(z_zs=int(1.6 * e.zs / s.h / 8), z_rs=3 * s.rs / s.h + 8, z_many=c.many, sk_amp=amp, sk_hf=c.lobe_h, sk_of=wp.vec3(*[float(v) for v in c.lobe_o]), sk_lean=wp.vec4(*[float(v) for v in c.lean])), f); c.bind()
        c.go('drift', (-(-NB // 4), -(-NB // 4), -(-NBZ * 10 // 4)), [c.X10[1]]); c.X10.reverse(); c.X10[0].use(10)
        if c.lumpy: c.go('drift6', (-(-NB // 4), -(-NB // 4), -(-NBZ * 6 // 4)), [c.X6[1]]); c.X6.reverse(); c.X6[0].use(11)
        c.go('find', (NB * NB * NBZ // 64 + 1,)); c.go('cap', (1,)); c.go('keep', (-(-len(c.rel) // 64),)); c.go('parcels', (-(-len(c.rel) // 64),)); A = c.A
        if s.par < 1: c.go('eddies', None, [c.UE])
        c.go('speed', None, [A['V'], A['CL']], [c.M[0], c.UE]); c.go('there', None, [A['F']], [c.M[0], A['V']]); c.go('back', None, [A['K']], [A['F'], A['V']]); c.go('lumps', None, [A['PQ']])
        c.go('settle', None, [c.M[1]], [c.M[0], A['V'], A['F'], A['K'], A['PQ'], A['CL']])
        if GROUND: n = (FX // 8, FX // 8, FZ // 4); a, b, x, y = c.G; c.go('g speed', n, [c.Gv]); c.go('g there', n, [x], [a, c.Gv]); c.go('g back', n, [y], [x, c.Gv]); c.go('g settle', n, [b], [a, c.Gv, x, y]); c.G = [b, a, x, y]
        c.M.reverse(); c.old, c.new = c.new, c.old; c.cpu = time.perf_counter() - w0; c.t += dt; c.s = s
        r = np.frombuffer(c.call.read(), 'u4'); c.cells.append(int(r[0]) * 512); c.cost.append((c.t, dt, int(r[3]), c.cpu * 1e3, {n: q.elapsed / 1e6 for n, q in c.now}))
    def shines(c, s):
        n = (-(-NX // 32), -(-NX // 32), -(-NZ // 32)); y, a, b = c.GF; c.bind(); c.p['lamps']['FIRE'].value = (j.core_k(c.t), s.tone); c.go('lamps', n, [y], [c.M[0]]); c.go('seep', n, [a], [y, y])
        for _ in range(7): c.go('seep', n, [b], [y, a]); a, b = b, a
        c.go('spread', n, [b], [y, a]); c.GF = [y, b, a]
    def front(c, s):
        o = c.o; f = j.Ft(); f.rf, f.uf, f.H = j.front(c.t); f.t = c.t; f.dt = s.dt; f.wind = .5 * s.w0 if o.wind else 0.; f.loss = float(np.interp(c.t, [8, 30], [0, 1 / 160])) * (1 + 1.8 * j.LAW.lift); f.bare = .12 * j.LAW.lift; f.draw = 1 - .7 * sm(18, 45, c.t); c.fp += s.dt / (4 + c.t / 6)
        for q in (0, 1):
            if c.fp[q] >= 1: c.fp[q] %= 1; c.fo[q] = c.r.random(3)
        f.ph0, f.ph1 = [float(abs(math.sin(math.pi * v))) for v in c.fp]; f.o0, f.o1 = [wp.vec3(*[float(x) for x in v]) for v in c.fo]; return f
    def picture(c, *a, **k):
        """the smoke given to j.py's own picture"""
        if getattr(c, 'seen_at', None) != c.t:
            c.seen_at = c.t; tab = np.frombuffer(c.old.read(), 'u4').reshape(NB, NB, NBZ); z = c.M[0].size; p = (np.frombuffer(c.M[0].read(), 'u2') / np.float32(65535)).reshape(z[2], z[1], z[0], 4); d = np.zeros((NX, NX, NZ, 4), 'f4')
            for b in np.argwhere(tab):
                n = int(tab[tuple(b)]) - 1; x, y, q = n % 32 * 8, n // 32 % 32 * 8, n // 1024 * 8; i, m, l = b * 8; d[i:i + 8, m:m + 8, l:l + 8] = p[q:q + 8, y:y + 8, x:x + 8].transpose(2, 1, 0, 3)
            c.m = wp.array(d, dtype=wp.vec4); c.F[0] = wp.array((np.frombuffer(c.G[0].read(), 'u2') / np.float32(65535)).reshape(FZ, FX, FX).transpose(2, 1, 0).astype('f4'), dtype=float); c.dense = d
        return super().picture(*a, **k)
GROUND = True
# the numbers of a step: j.py's own lines, up to its first launch; the two launches of the drift between them are left out
import inspect, textwrap
_s = inspect.getsource(j.Cloud.step); _a = _s.index("o = c.o; s = state("); _b = _s.index("        sk = Sk()"); HEADPART = textwrap.dedent('        ' + _s[_a:_b]); HEADPART = HEADPART.replace("D, Dz, Dt = [wp.array(v.astype(np.float32), dtype=float) for v in (c.D, Dz, Dt)]", "D = c.D")
import re; HEADPART = re.sub(r"wp\.launch\(ridex[^\n]*\n", "pass\n", HEADPART); globals().update({k: v for k, v in vars(j).items() if k not in globals()})
