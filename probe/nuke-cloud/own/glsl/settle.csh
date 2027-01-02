#version 430 core
const int NX = 96, NZ = 96, NB = 12, NBZ = 12, NP = 200, FX = 256, FZ = 28, CAP = 8192; const float HX = 47.5, MEAN = 0.5916435718536377;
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
#define s_cold (U_[16].z)
#define s_fresh (U_[16].w)
#define s_lc (U_[17].x)
#define s_wet (U_[17].y)
#define s_edge0 (U_[17].z)
#define s_flat (U_[17].w)
#define ed_crisp (U_[18].x)
#define s_dirty (U_[18].y)
#define ed_clock (U_[18].z)
#define ed_zs (U_[18].w)
#define ft_rf (U_[19].x)
#define ft_uf (U_[19].y)
#define ft_H (U_[19].z)
#define ft_t (U_[19].w)
#define ft_wind int(U_[20].x)
#define ft_draw (U_[20].y)
#define ft_ph0 (U_[20].z)
#define ft_ph1 (U_[20].w)
#define ft_dt (U_[21].x)
#define ft_bare (U_[21].y)
#define ft_loss (U_[21].z)
#define z_zs (U_[21].w)
#define z_rs (U_[22].x)
#define z_np (U_[22].y)
#define z_many (U_[22].z)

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
layout(rgba16, binding = 0) uniform writeonly image3D O;
void mark(int x, int y, int z) { int n = bix(ivec3(x, y, z)); if (mark_[n] == 0u) mark_[n] = 1u; }
layout(binding = 0) uniform sampler3D M; layout(binding = 1) uniform sampler3D V; layout(binding = 2) uniform sampler3D F; layout(binding = 3) uniform sampler3D K; layout(binding = 4) uniform sampler3D PQ; layout(binding = 5) uniform sampler3D CL;

vec4 rd(ivec3 c) { if (any(lessThan(c, ivec3(0))) || any(greaterThanEqual(c, ivec3(NX, NX, NZ)))) return vec4(0); uint s = old_[bix(c >> 3)]; return s == 0u ? vec4(0) : texelFetch(M, lies(s, c), 0); }
vec4 at3(int i, int j, int k) { return rd(clamp(ivec3(i, j, k), ivec3(0), ivec3(NX, NX, NZ) - 1)); }

vec3 mine;                                  // the speed at the asking cell: stands in where no block lies
vec3 sampv(vec3 c) {
    c = clamp(c, vec3(0), vec3(NX, NX, NZ) - 1.001); ivec3 a = ivec3(c); vec3 x = c - vec3(a), y = 1. - x; ivec3 l = a & 7; bool one = all(lessThan(l, ivec3(7))); uint s = new_[bix(a >> 3)]; vec3 o = vec3(0);
    if (one) { if (s == 0u) return mine; ivec3 t = lies(s, a);
        return ((texelFetch(V, t, 0).xyz * y.z + texelFetch(V, t + ivec3(0, 0, 1), 0).xyz * x.z) * y.y + (texelFetch(V, t + ivec3(0, 1, 0), 0).xyz * y.z + texelFetch(V, t + ivec3(0, 1, 1), 0).xyz * x.z) * x.y) * y.x
             + ((texelFetch(V, t + ivec3(1, 0, 0), 0).xyz * y.z + texelFetch(V, t + ivec3(1, 0, 1), 0).xyz * x.z) * y.y + (texelFetch(V, t + ivec3(1, 1, 0), 0).xyz * y.z + texelFetch(V, t + ivec3(1, 1, 1), 0).xyz * x.z) * x.y) * x.x; }
    for (int m = 0; m < 8; m++) { ivec3 d = ivec3(m & 1, m >> 1 & 1, m >> 2), b = a + d; s = new_[bix(b >> 3)]; vec3 w = mix(y, x, vec3(d)); o += (s == 0u ? mine : texelFetch(V, lies(s, b), 0).xyz) * (w.x * w.y * w.z); }
    return o;
}
vec3 outside(vec3 p_a) {
    vec3 v_v;
    float x_f;
    float y_f;
    float r_f;
    float f_f;
    float low_f;
    v_v = vec3(0.0, 0.0, 0.0);
    if ((s_wind == 1)) {
        v_v = vec3((s_w0 + ((s_w5 - s_w0) * clamp((p_a[2] / s_zw), 0.0, 1.0))), 0.0, 0.0);
    }
    if ((s_vmax > 0.0)) {
        x_f = (p_a[0] - s_vort[0]);
        y_f = (p_a[1] - s_vort[1]);
        r_f = (sqrt(((x_f * x_f) + (y_f * y_f))) + 1.0);
        f_f = (min((r_f / s_rc), (s_rc / r_f)) * (1.0 - smoothstep((0.7 * s_hv), s_hv, p_a[2])));
        low_f = (1.0 - smoothstep((0.1 * s_hv), (0.4 * s_hv), p_a[2]));
        v_v += ((s_vmax * f_f) * vec3((((-y_f) / r_f) - (((0.4 * low_f) * x_f) / r_f)), ((x_f / r_f) - (((0.4 * low_f) * y_f) / r_f)), 0.0));
        v_v += vec3(0.0, 0.0, (((0.4 * s_vmax) * exp((((-r_f) * r_f) / ((2.0 * s_rc) * s_rc)))) * (1.0 - smoothstep((0.7 * s_hv), s_hv, p_a[2]))));
    }
    return v_v;
}
float girth(float z_a) {
    float q_f;
    float b_f;
    float w_f;
    q_f = ((z_a - s_w1[3]) / s_rs);
    b_f = ((1.0 + (s_w1[0] * sin(((q_f / 2.6) + s_w1[1])))) + ((s_w1[0] * sin(((q_f / 1.13) + s_w1[2]))) * sin(((q_f / 4.1) + (2.0 * s_w1[1])))));
    w_f = ((z_a - s_w2[2]) / (0.45 * s_b));
    return max(0.5, (b_f - (s_w2[3] * exp(((-w_f) * w_f)))));
}
vec3 air(vec3 p_a) {
    float x_f;
    float y_f;
    float z_f;
    float r2_f;
    float R2_f;
    vec3 u_v;
    float R_f;
    float q_f;
    float c_f;
    float e_f;
    float g0_f;
    float g1_f;
    float dg_f;
    float gi_f;
    float rr_f;
    float W_f;
    float k_f;
    float e0_f;
    float f_f;
    float lean_f;
    float l_f;
    float q2_f;
    float dz_f;
    float E_f;
    x_f = (p_a[0] / s_a);
    y_f = (p_a[1] / s_a);
    z_f = ((p_a[2] - s_zc) / s_b);
    r2_f = ((x_f * x_f) + (y_f * y_f));
    R2_f = (r2_f + (z_f * z_f));
    u_v = vec3(0.0, 0.0, 0.0);
    if ((R2_f < 1.0)) {
        u_v = (vec3((((s_om * z_f) * x_f) * s_a), (((s_om * z_f) * y_f) * s_a), (s_U + ((s_om * s_b) * ((1.0 - (2.0 * r2_f)) - (z_f * z_f))))) + vec3((s_da * x_f), (s_da * y_f), (s_db * z_f)));
    } else {
        R_f = sqrt(R2_f);
        q_f = ((0.5 * s_U) / (R2_f * R_f));
        u_v = (vec3(((((3.0 * q_f) * z_f) * x_f) / R2_f), ((((3.0 * q_f) * z_f) * y_f) / R2_f), (q_f * ((((3.0 * z_f) * z_f) / R2_f) - 1.0))) + (vec3((s_da * x_f), (s_da * y_f), (s_db * z_f)) / (R2_f * R_f)));
    }
    c_f = (s_zc - (0.5 * s_b));
    e_f = 20.0;
    g0_f = (smoothstep(0.0, 300.0, p_a[2]) * (1.0 - smoothstep((c_f - (0.4 * s_b)), (c_f + (0.4 * s_b)), p_a[2])));
    g1_f = (smoothstep(0.0, 300.0, (p_a[2] + e_f)) * (1.0 - smoothstep((c_f - (0.4 * s_b)), (c_f + (0.4 * s_b)), (p_a[2] + e_f))));
    dg_f = ((g1_f - g0_f) / e_f);
    for (int q_n1 = 0; q_n1 < 2; q_n1++) {
        gi_f = ((q_n1 == 0) ? girth(p_a[2]) : 1.0);
        rr_f = ((q_n1 == 0) ? ((s_rs * 1.5) * gi_f) : (0.55 * s_a));
        W_f = (((q_n1 == 0) ? (s_W - (s_wake * s_U)) : (s_wake * s_U)) * s_pull);
        k_f = (((p_a[0] * p_a[0]) + (p_a[1] * p_a[1])) / (rr_f * rr_f));
        e0_f = exp((-k_f));
        f_f = ((1.0 - e0_f) / max(k_f, 0.0001));
        if (((q_n1 == 0) && (s_free > 0.0))) {
            e0_f = mix(e0_f, (1.0 / (1.0 + (k_f * k_f))), s_free);
            f_f = mix(f_f, (atan(k_f) / max(k_f, 0.0001)), s_free);
        }
        if ((q_n1 == 0)) {
            lean_f = (((((girth((p_a[2] + e_f)) - gi_f) / (e_f * gi_f)) * W_f) * g0_f) * e0_f);
            u_v += vec3((p_a[0] * lean_f), (p_a[1] * lean_f), 0.0);
        }
        u_v += vec3((((((-0.5) * p_a[0]) * W_f) * dg_f) * f_f), (((((-0.5) * p_a[1]) * W_f) * dg_f) * f_f), ((W_f * g0_f) * e0_f));
    }
    if ((s_head > 0.0)) {
        l_f = (1.8 * s_rs);
        q2_f = (((p_a[0] * p_a[0]) + (p_a[1] * p_a[1])) / (l_f * l_f));
        dz_f = ((p_a[2] - s_zf) / l_f);
        E_f = (s_head * exp(((-q2_f) - (dz_f * dz_f))));
        u_v += vec3((((p_a[0] * dz_f) / l_f) * E_f), (((p_a[1] * dz_f) / l_f) * E_f), ((1.0 - q2_f) * E_f));
    }
    return u_v;
}
float capr(vec3 p_a) {
    float z_f;
    z_f = ((p_a[2] - s_zc) / s_b);
    return sqrt(((((p_a[0] * p_a[0]) + (p_a[1] * p_a[1])) / (s_a * s_a)) + (z_f * z_f)));
}
void main() { ivec3 g_ = unbix(int(list_[gl_WorkGroupID.x])) * 8 + ivec3(gl_LocalInvocationID), at_ = lies(gl_WorkGroupID.x + 1u, g_); int i = g_.x, j = g_.y, k = g_.z;
mine = texelFetch(V, at_, 0).xyz; vec2 pq_ = texelFetch(PQ, at_, 0).xy; vec4 cl_ = texelFetch(CL, at_, 0);
    vec3 c_v;
    vec4 f_q;
    vec4 q_q;
    vec3 o_v;
    int x_i;
    int y_i;
    int z_i;
    vec4 lo_q;
    vec4 hi_q;
    vec4 t_q;
    float w_f;
    float q0_f;
    float ra_f;
    vec3 p_v;
    float R_f;
    float zn_f;
    float g_f;
    float ht_f;
    float du_f;
    float wet_f;
    float low0_f;
    float own_f;
    float g0_f;
    float hill_f;
    float low_f;
    float rr_f;
    vec3 yb_v;
    float push_f;
    float rag_f;
    float uu_f;
    float rb_f;
    float inn_f;
    float bare_f;
    float lump_f;
    float bell_f;
    float have_f;
    float out_f;
    float cut_f;
    float q1_f;
    float big_f;
    float open_f;
    float due_f;
    float lev_f;
    float g1_f;
    float dry_f;
    vec3 u_v;
    float deep_f;
    c_v = vec3(float(i), float(j), float(k));
    f_q = texelFetch(F, at_, 0).xyzw;
    q_q = f_q;
    o_v = (c_v - sampv((c_v - (0.5 * texelFetch(V, at_, 0).xyz))));
    o_v = vec3(o_v[0], o_v[1], max(o_v[2], 0.0));
    x_i = int(floor(o_v[0]));
    y_i = int(floor(o_v[1]));
    z_i = int(floor(o_v[2]));
    if (((x_i >= 0) && (y_i >= 0) && ((x_i + 1) < NX) && ((y_i + 1) < NX) && ((z_i + 1) < NZ))) {
        lo_q = rd(ivec3(x_i, y_i, z_i));
        hi_q = lo_q;
        for (int m_n2 = 1; m_n2 < 8; m_n2++) {
            t_q = rd(ivec3((x_i + (m_n2 & 1)), (y_i + ((m_n2 >> 1) & 1)), (z_i + (m_n2 >> 2))));
            lo_q = min(lo_q, t_q);
            hi_q = max(hi_q, t_q);
        }
        q_q = min(max((f_q + (0.5 * (rd(ivec3(i, j, k)) - texelFetch(K, at_, 0).xyzw))), lo_q), hi_q);
        w_f = smoothstep(0.0, 0.12, f_q[0]);
        q0_f = (f_q[0] + (w_f * (q_q[0] - f_q[0])));
        ra_f = (f_q[1] / max(f_q[0], 0.0001));
        ra_f = mix(ra_f, clamp((q_q[1] / max(q_q[0], 0.05)), 0.0, 1.0), smoothstep(0.2, 0.6, f_q[0]));
        q_q = vec4(q0_f, (ra_f * q0_f), ((f_q[2] / max(f_q[0], 0.0001)) * q0_f), (f_q[3] + (smoothstep(0.1, 0.6, f_q[3]) * (q_q[3] - f_q[3]))));
    }
    p_v = vec3(((c_v[0] - 47.5) * s_h), ((c_v[1] - 47.5) * s_h), ((c_v[2] + 0.5) * s_h));
    R_f = capr(p_v);
    zn_f = ((p_v[2] - s_zc) / s_b);
    g_f = q_q[0];
    ht_f = q_q[1];
    du_f = q_q[3];
    wet_f = clamp((q_q[2] / max(q_q[0], 0.001)), 0.0, 1.0);
    low0_f = ((s_skirt * (1.0 - smoothstep((-1.0), (-0.8), zn_f))) * (1.0 - (0.25 * s_gone)));
    if ((ed_lumps > 0.0)) {
        w_f = (((1.0 - exp((((-s_dt) * ed_lumps) * s_om))) * smoothstep(0.6, 1.0, pq_.x)) * s_par);
        own_f = (ht_f / max(g_f, 0.001));
        g_f += (w_f * (1.0 - g_f));
        ht_f = (mix(own_f, (pq_.y / max(pq_.x, 0.01)), (w_f * 0.0)) * g_f);
        g0_f = exp((((((((((-s_dt) * ed_lumps) * s_om) * s_par) * (0.1 + (0.9 * s_lob))) * 2.0) * (1.0 - smoothstep(0.0, 0.4, pq_.x))) * smoothstep(0.5, 0.8, R_f)) * (1.0 - low0_f)));
        g_f *= g0_f;
        ht_f *= g0_f;
        if ((s_par < 1.0)) {
            hill_f = (0.65 * ((0.55 * cl_.y) + (0.45 * clamp((0.5 + (1.6 * (cl_.x - 0.5916435718536377))), 0.0, 1.0))));
            own_f = (ht_f / max(g_f, 0.001));
            w_f = (((1.0 - exp((((-s_dt) * ed_lumps) * s_om))) * (1.0 - smoothstep((0.3 + hill_f), (0.45 + hill_f), R_f))) * (1.0 - s_par));
            g_f += (w_f * (1.0 - g_f));
            g_f *= exp((((((-s_dt) * s_om) * (1.0 - s_par)) * (((1.5 * (1.0 - smoothstep(0.2, 0.4, cl_.x))) * smoothstep(0.75, 0.95, R_f)) + (10.0 * smoothstep((0.72 + hill_f), (0.86 + hill_f), R_f)))) * (1.0 - low0_f)));
            ht_f = (own_f * g_f);
        }
    } else {
        w_f = ((1.0 - exp((((-s_dt) * ed_feed) * s_om))) * (1.0 - smoothstep(0.45, 0.7, R_f)));
        g_f += (w_f * (1.0 - g_f));
        ht_f += (w_f * (1.0 - ht_f));
    }
    low_f = (s_skirt * (1.0 - smoothstep((-0.7), (-0.4), zn_f)));
    g0_f = exp((((((-s_dt) * s_om) * ed_out) * smoothstep(1.1, 1.5, R_f)) * mix(1.0, (0.25 * s_gone), low_f)));
    g_f *= g0_f;
    ht_f *= g0_f;
    if (((s_gone > 0.0) && (low_f > 0.0) && (g_f > 0.0))) {
        rr_f = sqrt(((p_v[0] * p_v[0]) + (p_v[1] * p_v[1])));
        yb_v = (vec3(p_v[0], p_v[1], (p_v[2] - s_zc)) / 206.79238573439443);
        g0_f = (max(0.0, (g_f - ((((((((s_dt * s_sec) * 4.5) * 0.8) * s_gone) * low_f) * smoothstep(1.0, 1.25, R_f)) * (0.4 + (0.6 * smoothstep(0.8, 1.8, (rr_f / s_rs))))) * max(0.0, (3.0 * (((0.6 * tile((yb_v / 2.0))) + (0.4 * tile((yb_v / 0.8)))) - 0.3)))))) / g_f);
        g_f *= g0_f;
        ht_f *= g0_f;
    }
    push_f = float(0.0);
    if (((s_bell > 0.0) && (p_v[2] < (s_zbell + (0.5 * s_b))))) {
        rr_f = sqrt(((p_v[0] * p_v[0]) + (p_v[1] * p_v[1])));
        yb_v = (vec3(p_v[0], p_v[1], (p_v[2] - s_zbell)) / s_a);
        rag_f = ((0.9 * (tile(((yb_v / 2.2) + vec3(0.3, 0.1, 0.7))) - 0.4)) + (0.6 * (tile(((yb_v / 0.9) + vec3(0.6, 0.2, 0.1))) - 0.4)));
        uu_f = (((s_zbell - p_v[2]) / (1.3 * s_b)) - (0.35 * rag_f));
        rb_f = ((s_a * ((0.4 + (0.42 * sin((3.1416 * clamp((0.05 + (0.95 * uu_f)), 0.0, 1.0))))) + (0.35 * rag_f))) * sqrt(clamp(((1.12 - uu_f) / 0.3), 0.0, 1.0)));
        inn_f = (clamp(((rb_f - rr_f) / (0.06 * s_a)), 0.0, 1.0) * smoothstep(0.0, 0.08, uu_f));
        w_f = ((1.0 - exp(((((-s_dt) * 18.0) * s_sec) * s_bell))) * inn_f);
        push_f = (((s_bell * smoothstep(1.0, 1.5, (rr_f / s_rs))) * (1.0 - smoothstep(1.2, 1.5, (rr_f / s_a)))) * smoothstep(0.0, 0.1, uu_f));
        du_f *= exp((((-s_dt) * 6.0) * push_f));
        g_f += (w_f * (1.0 - g_f));
        ht_f += (w_f * (max(ht_f, (0.78 * g_f)) - ht_f));
        g0_f = exp(((((((-s_dt) * 9.0) * s_sec) * push_f) * (1.0 - inn_f)) * smoothstep(1.02, 1.1, R_f)));
        g_f *= g0_f;
        ht_f *= g0_f;
    }
    du_f *= exp(((((-s_dt) * s_W) / (6.0 * s_rs)) * smoothstep(1.2, 3.0, (sqrt(((p_v[0] * p_v[0]) + (p_v[1] * p_v[1]))) / s_rs))));
    ht_f *= exp((((((((-s_dt) * s_om) * ed_cool) * smoothstep(0.5, 0.95, R_f)) * (1.0 + (0.6 * zn_f))) * s_roll) * s_par));
    ht_f *= exp((((((((-s_dt) * s_om) * 2.0) * s_par) * s_roll) * s_roll) * smoothstep(1.0, 1.2, R_f)));
    if ((ht_f > 0.01)) {
        bare_f = ((((((((((9.0 - at3(i, j, (k + ((zn_f > 0.0) ? 8 : (-8))))[0]) - at3(i, (j + ((p_v[1] > 0.0) ? 8 : (-8))), k)[0]) - at3((i + ((p_v[0] > 0.0) ? 8 : (-8))), j, k)[0]) - at3((i - 4), j, k)[0]) - at3((i + 4), j, k)[0]) - at3(i, (j - 4), k)[0]) - at3(i, (j + 4), k)[0]) - at3(i, j, (k - 4))[0]) - at3(i, j, (k + 4))[0]) / 6.0);
        own_f = mix(vec2(cl_.z * 2.5 - .5, cl_.w)[1], (pq_.y / max(pq_.x, 0.01)), s_par);
        lump_f = max((1.0 - s_par), smoothstep(0.1, 0.5, pq_.x));
        bell_f = ((1.0 - smoothstep((-1.1), (-0.9), zn_f)) * (1.0 - smoothstep(0.4, 1.0, s_age)));
        have_f = (s_last * exp((-pow((s_age / (1.5 * exp((2.0 * (own_f - 0.5))))), 1.7))));
        out_f = (1.0 - smoothstep(0.2, 0.4, have_f));
        cut_f = mix(1.05, 0.05, smoothstep(0.35, 1.0, have_f));
        q1_f = (ht_f / max(g_f, 0.001));
        big_f = (((s_par * (1.0 - smoothstep(0.1, 0.6, pq_.x))) * smoothstep(0.6, 0.8, R_f)) * (1.0 - smoothstep(1.0, 1.1, R_f)));
        open_f = smoothstep(0.0, 0.15, bare_f);
        due_f = ((((mix(0.25, 1.0, clamp((((vec2(cl_.z * 2.5 - .5, cl_.w)[0] + (0.15 * bell_f)) - cut_f) / 0.45), 0.0, 1.0)) * (0.8 + ((1.0 - 0.8) * have_f))) * mix(1.0, 0.78, bell_f)) * (1.0 - out_f)) * (1.0 - big_f));
        if ((due_f < q1_f)) {
            q1_f += ((1.0 - exp(((((-s_dt) * 1.0) * s_cold) * open_f))) * (due_f - q1_f));
        } else {
            q1_f += ((1.0 - exp((((((-s_dt) * 1.0) * s_fresh) * lump_f) * (1.0 - (0.0 * s_roll))))) * (due_f - q1_f));
        }
        q1_f *= exp((((-s_dt) * s_cold) * ((0.06 * open_f) + ((out_f + big_f) * (0.3 + (0.7 * open_f))))));
        ht_f = (q1_f * g_f);
    }
    lev_f = float(1000000000.0);
    if ((p_v[2] > (s_lc - (1.7 * 206.79238573439443)))) {
        lev_f = (s_lc + (206.79238573439443 * ((2.18 * (0.5 - tile((p_v / (6.8 * 206.79238573439443))))) + (1.21 * (0.5 - tile((p_v / (2.4 * 206.79238573439443))))))));
    }
    wet_f = (1.0 - ((1.0 - wet_f) * exp(((((-s_dt) / s_wet) * smoothstep(0.0, (1.21 * 206.79238573439443), (p_v[2] - lev_f))) * (1.0 - smoothstep(0.1, 0.35, (ht_f / max(g_f, 0.001))))))));
    g1_f = (g_f + ((((((s_dt * ((((s_om * 0.0) * s_roll) + s_edge0) + ((0.12 * (1.0 - s_flat)) * s_roll))) * 4.0) * g_f) * (1.0 - g_f)) * ((g_f - 0.4) - (0.04 * s_edge0))) * (1.0 - smoothstep(1.2, 1.5, R_f))));
    g1_f = clamp(g1_f, 0.0, 1.0);
    ht_f *= (g1_f / max(g_f, 0.0001));
    g_f = g1_f;
    dry_f = exp((((-s_dt) * ed_crisp) * (1.0 - smoothstep(0.0, 0.2, g_f))));
    g_f *= dry_f;
    ht_f *= dry_f;
    du_f *= exp(((-s_dt) * ((ed_crisp * (1.0 - smoothstep(0.0, 0.2, du_f))) + (s_om * (((1.5 * (1.0 - smoothstep(0.65, 0.95, R_f))) * (1.0 - ((0.97 - ((0.12 * smoothstep((-0.5), 0.8, zn_f)) * s_late)) * s_dirty))) + ((3.0 * (1.0 - s_roll)) * (1.0 - smoothstep(0.9, 1.05, R_f))))))));
    if (((s_dirty > 0.0) && (ed_lumps > 0.0))) {
        own_f = (smoothstep(0.35, 0.8, (pq_.y / max(pq_.x, 0.01))) * (0.55 + (0.45 * (1.0 - smoothstep((-0.5), 0.7, zn_f)))));
        w_f = (((1.0 - exp(((((-s_dt) * 1.5) * s_om) * (1.0 - (0.7 * s_late))))) * smoothstep(0.5, 1.0, pq_.x)) * smoothstep(0.5, 1.0, s_roll));
        du_f += (w_f * (((s_dirty * own_f) * g_f) - du_f));
        du_f *= exp((((((((-s_dt) * 6.0) * s_om) * s_roll) * (1.0 - smoothstep(0.35, 0.85, g_f))) * smoothstep((-1.25), (-0.95), zn_f)) * (1.0 - exp(((-((p_v[0] * p_v[0]) + (p_v[1] * p_v[1]))) / ((3.0 * s_rs) * s_rs))))));
    }
    u_v = ((p_v / (5.0 * s_rs)) + vec3(0.0, 0.0, (-ed_clock)));
    deep_f = float(0.0);
    if ((p_v[2] < ((2.2 * ed_zs) + (2.0 * s_h)))) {
        deep_f = (((ed_zs * 2.2) * ((0.6 * tile(u_v)) + (0.4 * tile((u_v * 2.3))))) * (1.0 - smoothstep(1.5, 3.0, (sqrt(((p_v[0] * p_v[0]) + (p_v[1] * p_v[1]))) / s_rs))));
    }
    du_f = max(du_f, (((1.0 - push_f) * smoothstep(0.0, s_h, deep_f)) * clamp((((deep_f - p_v[2]) / (2.0 * s_h)) + 0.5), 0.0, 1.0)));
    if ((g_f < 0.003)) {
        g_f = 0.0;
    }
    if ((du_f < 0.003)) {
        du_f = 0.0;
    }
    imageStore(O, at_, vec4(g_f, min(ht_f, g_f), (wet_f * g_f), du_f));
    if (((g_f + du_f) > 0.0)) {
        for (int m_n2 = 0; m_n2 < 8; m_n2++) {
            mark((clamp(((i - 5) + (10 * (m_n2 & 1))), 0, (96 - 1)) / 8), (clamp(((j - 5) + (10 * ((m_n2 >> 1) & 1))), 0, (96 - 1)) / 8), (clamp(((k - 5) + (10 * (m_n2 >> 2))), 0, (96 - 1)) / 8));
        }
        mark((g_[0] / 8), (g_[1] / 8), (g_[2] / 8));
    }
}