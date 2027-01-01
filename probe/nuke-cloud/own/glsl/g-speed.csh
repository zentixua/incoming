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
layout(local_size_x = 8, local_size_y = 8, local_size_z = 4) in;
layout(rgba16f, binding = 0) uniform writeonly image3D O;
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
    float c_f;
    float w_f;
    q_f = ((z_a - s_w1[3]) / s_rs);
    b_f = ((1.0 + (s_w1[0] * sin(((q_f / 2.6) + s_w1[1])))) + ((s_w1[0] * sin(((q_f / 1.13) + s_w1[2]))) * sin(((q_f / 4.1) + (2.0 * s_w1[1])))));
    c_f = ((z_a - s_w2[0]) / (0.9 * s_rs));
    w_f = ((z_a - s_w2[2]) / (0.45 * s_b));
    return max(0.5, ((b_f + (s_w2[1] * exp(((-c_f) * c_f)))) - (s_w2[3] * exp(((-w_f) * w_f)))));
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
float rim(float x_a, float y_a, float r_a) {
    return (ft_rf * (0.8 + (0.45 * tile(vec3((((0.31 * x_a) / r_a) + 0.4), (((0.31 * y_a) / r_a) + 0.4), 0.37)))));
}
void main() { ivec3 at_ = ivec3(gl_GlobalInvocationID); int i = at_.x, j = at_.y, k = at_.z;
    vec3 p_v;
    float r_f;
    vec3 er_v;
    float R_f;
    float x_f;
    float ur_f;
    float Rv_f;
    float rc_f;
    float zc_f;
    float E_f;
    float A_f;
    float uz_f;
    vec3 u_v;
    float amp_f;
    vec3 q_v;
    float l_f;
    float g_f;
    float c_f;
    p_v = vec3(((float(i) - 127.5) * 12.0), ((float(j) - 127.5) * 12.0), ((float(k) + 0.5) * 12.0));
    r_f = max(sqrt(((p_v[0] * p_v[0]) + (p_v[1] * p_v[1]))), 1.0);
    er_v = vec3((p_v[0] / r_f), (p_v[1] / r_f), 0.0);
    R_f = rim(p_v[0], p_v[1], r_f);
    x_f = (r_f / R_f);
    ur_f = ((ft_uf * ((x_f < 1.0) ? x_f : exp(((-6.0) * (x_f - 1.0))))) * exp((((-p_v[2]) * p_v[2]) / ((2.2 * ft_H) * ft_H))));
    Rv_f = (0.75 * ft_H);
    rc_f = (R_f - Rv_f);
    zc_f = (0.6 * ft_H);
    E_f = exp(((-(((r_f - rc_f) * (r_f - rc_f)) + ((p_v[2] - zc_f) * (p_v[2] - zc_f)))) / (Rv_f * Rv_f)));
    A_f = ((((0.9 * ft_uf) + (5.0 * exp(((-ft_t) / 40.0)))) * Rv_f) / 0.858);
    ur_f += ((((A_f * 2.0) * (p_v[2] - zc_f)) / (Rv_f * Rv_f)) * E_f);
    uz_f = (((A_f * E_f) * ((1.0 / r_f) - ((2.0 * (r_f - rc_f)) / (Rv_f * Rv_f)))) + ((9.0 * (tile(((vec3(p_v[0], p_v[1], 0.0) / ((260.0 * ft_rf) / 700.0)) + vec3(0.5, 0.2, (0.02 * ft_t)))) - 0.42)) * exp(((-ft_t) / 30.0))));
    u_v = ((er_v * ur_f) + vec3(ft_wind, 0.0, uz_f));
    u_v += ((0.75 * ft_draw) * air(vec3((p_v[0] - dd[0].x), p_v[1], p_v[2])));
    amp_f = (((0.25 * ft_uf) + (9.0 * exp(((-ft_t) / 25.0)))) + 1.0);
    q_v = (p_v * (700.0 / ft_rf));
    for (int m_n1 = 0; m_n1 < 3; m_n1++) {
        l_f = (260.0 * pow(0.5, float(m_n1)));
        g_f = (amp_f * pow(0.5, (float(m_n1) / 3.0)));
        c_f = (7.5 / (64.0 * l_f));
        u_v += ((tilev(((q_v * c_f) + ft_o0)) * (g_f * ft_ph0)) + (tilev(((q_v * c_f) + ft_o1)) * (g_f * ft_ph1)));
    }
    imageStore(O, at_, vec4((vec3(u_v[0], u_v[1], (u_v[2] * smoothstep(0.0, 30.0, p_v[2]))) * (ft_dt / 12.0)), 0.));
}