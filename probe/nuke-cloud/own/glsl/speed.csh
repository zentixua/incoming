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
layout(rgba16f, binding = 0) uniform writeonly image3D O;
layout(rgba16, binding = 1) uniform writeonly image3D C; layout(binding = 0) uniform sampler3D M;

vec4 rd(ivec3 c) { if (any(lessThan(c, ivec3(0))) || any(greaterThanEqual(c, ivec3(NX, NX, NZ)))) return vec4(0); uint s = old_[bix(c >> 3)]; return s == 0u ? vec4(0) : texelFetch(M, lies(s, c), 0); }
vec4 at3(int i, int j, int k) { return rd(clamp(ivec3(i, j, k), ivec3(0), ivec3(NX, NX, NZ) - 1)); }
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
vec3 main_air(vec3 c_a, vec3 e_a) {
    vec3 p_v;
    vec3 v_v;
    int k_i;
    p_v = vec3(((c_a[0] - 47.5) * s_h), ((c_a[1] - 47.5) * s_h), ((c_a[2] + 0.5) * s_h));
    v_v = (air(p_v) + e_a);
    k_i = clamp(int(c_a[2]), 0, (NZ - 1));
    v_v += outside((p_v + vec3(dd[k_i].x, 0.0, 0.0)));
    v_v -= vec3((dd[k_i].z + (v_v[2] * dd[k_i].y)), 0.0, 0.0);
    return vec3(((v_v[0] / s_h) - ((c_a[0] - 47.5) * s_grow)), ((v_v[1] / s_h) - ((c_a[1] - 47.5) * s_grow)), ((v_v[2] / s_h) - ((c_a[2] + 0.5) * s_grow)));
}
vec3 stir(vec3 c_a) {
    vec3 p_v;
    float R_f;
    float z_f;
    float r2_f;
    float wake_f;
    float ca_f;
    float st_f;
    vec3 u_v;
    float wide_f;
    int q_i;
    float l_f;
    float g_f;
    p_v = vec3(((c_a[0] - 47.5) * s_h), ((c_a[1] - 47.5) * s_h), ((c_a[2] + 0.5) * s_h));
    R_f = capr(p_v);
    z_f = ((p_v[2] - s_zc) / s_b);
    r2_f = (((p_v[0] * p_v[0]) + (p_v[1] * p_v[1])) / (s_rs * s_rs));
    wake_f = (1.0 - smoothstep((-0.6), 0.2, z_f));
    ca_f = ((((ed_cap * s_V) * s_gro) * mix(smoothstep(0.45, 0.9, R_f), 1.0, s_gro)) * (1.0 - smoothstep((0.9 + (0.3 * wake_f)), (ed_edge + (0.3 * wake_f)), R_f)));
    st_f = (((((ed_stem * ((1.0 + (0.7 * s_late)) + (0.9 * s_free))) * s_W) * exp(((-r2_f) / 9.0))) * (1.0 - smoothstep((-1.1), (-0.7), z_f))) * smoothstep(0.0, 200.0, p_v[2]));
    u_v = vec3(0.0, 0.0, 0.0);
    if (((ca_f + st_f) < 0.2)) {
        return u_v;
    }
    wide_f = ((2.5 * s_rs) / s_h);
    for (int m_n1 = 0; m_n1 < 5; m_n1++) {
        for (int t_n2 = 0; t_n2 < 2; t_n2++) {
            q_i = ((2 * m_n1) + t_n2);
            l_f = XL[q_i].x;
            if ((l_f < 4.0)) {
                continue;
            }
            g_f = (ca_f + ((st_f * pow((ed_big / wide_f), 0.3333)) * (1.0 - smoothstep(wide_f, (1.6 * wide_f), l_f))));
            g_f *= pow((l_f / ed_big), 0.45);
            if (((s_par < 1.0) && ((g_f * s_dt) < (0.05 * s_h)))) {
                continue;
            }
            u_v += (tilev((((c_a + at4(q_i, c_a)) * (7.5 / (64.0 * l_f))) + XO[q_i].xyz)) * (g_f * XO[q_i].w));
        }
    }
    return u_v;
}
layout(binding = 1) uniform sampler3D UE_;
// the eddies of every second cell, between them in a straight line; where no block lies the own cell's stand in
vec3 sampue(vec3 c) { c = clamp(c, vec3(0), vec3(NX / 2, NX / 2, NZ / 2) - 1.001); ivec3 a = ivec3(c); vec3 x = c - vec3(a), y = 1. - x, o = vec3(0); ivec3 own = unbix(int(list_[gl_WorkGroupID.x])) * 4;
    for (int m = 0; m < 8; m++) { ivec3 d = ivec3(m & 1, m >> 1 & 1, m >> 2), b = a + d; uint s = new_[bix(b >> 2)]; if (s == 0u) { b = clamp(b, own, own + 3); s = gl_WorkGroupID.x + 1u; } int n = int(s) - 1; vec3 w = mix(y, x, vec3(d)); o += texelFetch(UE_, ivec3(n & 31, n >> 5 & 31, n >> 10) * 4 + (b & 3), 0).xyz * (w.x * w.y * w.z); }
    return o; }
void main() { ivec3 g_ = unbix(int(list_[gl_WorkGroupID.x])) * 8 + ivec3(gl_LocalInvocationID), at_ = lies(gl_WorkGroupID.x + 1u, g_); int i = g_.x, j = g_.y, k = g_.z;
float cell_, lab_; vec2 hgt_; vec3 v_;
    vec3 c_v;
    vec3 u_v;
    float cr_f;
    float own_f;
    float fi_f;
    float hi_f;
    float st_f;
    float ow2_f;
    float gx_f;
    float gy_f;
    float gz_f;
    vec3 n_v;
    float q_f;
    float f_f;
    float b1_f;
    int y_i;
    vec3 x_v;
    float ww_f;
    float lm_f;
    c_v = vec3(float(i), float(j), float(k));
    u_v = ((s_par >= 1.0) ? stir(c_v) : sampue(((c_v - vec3(0.5, 0.5, 0.5)) * 0.5)));
    cr_f = float(1.0);
    own_f = float(0.0);
    fi_f = float(0.0);
    hi_f = float(1.0);
    st_f = float(0.0);
    ow2_f = float(0.0);
    if ((sk_amp > 0.0)) {
        gx_f = (at3((i - 3), j, k)[0] - at3((i + 3), j, k)[0]);
        gy_f = (at3(i, (j - 3), k)[0] - at3(i, (j + 3), k)[0]);
        gz_f = (at3(i, j, (k - 3))[0] - at3(i, j, (k + 3))[0]);
        n_v = vec3(gx_f, gy_f, gz_f);
        q_f = length(n_v);
        if ((q_f > 0.05)) {
            f_f = float(0.0);
            cr_f = 1.0;
            for (int a1_n3 = 0; a1_n3 < 3; a1_n3++) {
                b1_f = float(0.0);
                for (int t_n4 = 0; t_n4 < 2; t_n4++) {
                    y_i = ((2 * a1_n3) + t_n4);
                    x_v = (((c_v + at4k(y_i, c_v)) * ((KL[y_i].y * 0.188) / KL[y_i].x)) + KO[y_i].xyz);
                    b1_f += ((KO[y_i].w * KO[y_i].w) * tile(x_v));
                    if ((a1_n3 == 2)) {
                        fi_f += ((KO[y_i].w * KO[y_i].w) * ((tile(((x_v * 2.0) + vec3(0.21, 0.63, 0.47))) + (0.7 * tile(((x_v * 4.0) + vec3(0.83, 0.29, 0.11))))) - (1.7 * 0.5916435718536377)));
                    }
                    if ((a1_n3 == 0)) {
                        ow2_f += ((KO[y_i].w * KO[y_i].w) * tile(((x_v * 1.2) + vec3(0.37, 0.11, 0.73))));
                    }
                    if ((a1_n3 == 0)) {
                        own_f += ((KO[y_i].w * KO[y_i].w) * tile(((x_v * 0.5) + vec3(0.37, 0.11, 0.73))));
                    }
                }
                ww_f = max(0.2, ((KO[(2 * a1_n3)].w * KO[(2 * a1_n3)].w) + (KO[((2 * a1_n3) + 1)].w * KO[((2 * a1_n3) + 1)].w)));
                hi_f = min(hi_f, ((b1_f / ww_f) + (0.07 * float(a1_n3))));
                lm_f = KL[(2 * a1_n3)].x;
                if ((a1_n3 == 0)) {
                    st_f = (ow2_f / ww_f);
                }
                if ((a1_n3 == 2)) {
                    hi_f += ((0.7 * fi_f) / ww_f);
                }
                f_f += (sqrt((9.81 * lm_f)) * (b1_f - 0.5916435718536377));
                cr_f = min(cr_f, (b1_f + (0.07 * float(a1_n3))));
            }
            u_v += ((((n_v / q_f) * smoothstep(0.05, 0.5, q_f)) * sk_amp) * ((f_f > 0.0) ? f_f : (0.0 * f_f)));
        }
    }
    hgt_ = vec2(hi_f, ((own_f > 0.0) ? clamp((0.5 + (2.5 * (st_f - 0.5916435718536377))), 0.0, 1.0) : 0.5));
    cell_ = cr_f;
    lab_ = ((own_f > 0.0) ? clamp((0.5 + (2.5 * (own_f - 0.5916435718536377))), 0.0, 1.0) : 0.5);
    v_ = (s_dt * main_air(c_v, u_v));
    imageStore(O, at_, vec4(v_, 0.)); imageStore(C, at_, vec4(cell_, lab_, (hgt_.x + .5) * .4, hgt_.y)); }