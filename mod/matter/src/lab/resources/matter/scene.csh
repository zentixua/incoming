#version 430 core
// Lab scene: blocks on flat ground under a clear sky; PASS 0 writes colour and depth along the view's axis, PASS 1 lays the matter over it.
layout(local_size_x = 8, local_size_y = 8) in;
layout(rgba16f, binding = 0) uniform image2D C;
layout(r32f, binding = 1) uniform image2D D;
layout(rgba8, binding = 2) uniform writeonly image2D OUT_;
layout(binding = 0) uniform usampler3D BL;
layout(binding = 1) uniform sampler2D M;
uniform int PASS; layout(binding = 2) uniform sampler2D K;
layout(binding = 3) uniform sampler2D HILLS; uniform vec4 HILLY;      // the hills: middle, half the side, m (0: none), the highest
float hill(vec2 x) { return textureLod(HILLS, (x - HILLY.xy) / (2. * HILLY.z) + .5, 0.).x; }
uniform vec3 TURF, EYE, SUN, SUNC, SKYC, HOR, LO; uniform float EXPO; uniform vec4 BOX[60]; uniform int BOXES; uniform vec4 BALL; uniform vec3 BALLC; uniform mat4 RAYS; uniform vec4 PIX;
uniform vec2 ENDS;      // how far off the land ends, m (0: nowhere), over the last tenth of that it goes over to the sky's colour as in the game's fog; 1: no distance of the world is told
// The game's own display (EXPO 0; shown.glsl). Linear light of matter with this share of the frame lost, in the frame's display values.
vec3 shownLight(vec3 light, float lost) {
    vec3 c = light / max(lost, 1e-4); c += .15 * max(dot(c, vec3(.2126, .7152, .0722)) - 1., 0.); c = pow(max(c, 0.), vec3(.4545455)); float k = max(max(c.r, c.g), c.b);
    if (k > .6) c *= (.6 + .4 * (1. - exp(-(k - .6) / .4))) / k;
    return c * lost;
}
float h31(vec3 p) { p = fract(p * .1031); p += dot(p, p.zyx + 31.32); return fract((p.x + p.y) * p.z); }
vec3 sky(vec3 d) { float s = max(dot(d, SUN), 0.); return mix(HOR, vec3(.62, .8, 1.2) * SKYC, pow(max(d.y, 0.), .5)) + SUNC * (.03 * pow(s, 6.) + .06 * pow(s, 64.) + 6. * smoothstep(.99996, .99999, s)); }
bool full(ivec3 c) { ivec3 q = c - ivec3(LO), s = textureSize(BL, 0); if (any(lessThan(q, ivec3(0))) || any(greaterThanEqual(q, s))) return c.y < 0; return texelFetch(BL, q, 0).r > 0u; }
// Nearest moving box on the way: distance and side.
float boxed(vec3 p, vec3 d, float most, out vec3 n) {
    n = vec3(0);
    for (int i = 0; i < BOXES; i++) {
        vec4 a = BOX[4 * i], b = BOX[4 * i + 1], c = BOX[4 * i + 2]; mat3 R = transpose(mat3(a.xyz, b.xyz, c.xyz)); vec3 o = R * p + vec3(a.w, b.w, c.w), w = R * d; w += vec3(equal(w, vec3(0))) * 1e-7;
        vec3 u = (-BOX[4 * i + 3].xyz - o) / w, v = (BOX[4 * i + 3].xyz - o) / w, lo = min(u, v), hi = max(u, v); float in_ = max(lo.x, max(lo.y, lo.z)), out_ = min(hi.x, min(hi.y, hi.z));
        if (out_ <= max(in_, 0.) || in_ <= 0. || in_ >= most) continue;
        most = in_; vec3 side = -sign(w) * vec3(equal(lo, vec3(in_))); n = transpose(R) * side;
    }
    return most;
}
uniform vec4 LAKE;      // low corner, high corner
uniform float GROUND;      // the plain beyond the lab's blocks, at the height of theirs: at 0 the foot of what stands far off was drawn 65 m under it
void main() {
    ivec2 q = ivec2(gl_GlobalInvocationID); if (any(greaterThanEqual(vec2(q), PIX.xy))) return;
    if (PASS == 1) { vec4 m = texelFetch(M, q, 0); vec3 o = (imageLoad(C, q).rgb * pow(texelFetch(K, q, 0).r, 2.2) + pow(texelFetch(K, q, 0).gba, vec3(2.2))) * m.a + m.rgb; if (EXPO == 0.) { imageStore(OUT_, q, vec4(shownLight(m.rgb, 1. - m.a) + pow(min(imageLoad(C, q).rgb, 1.), vec3(1. / 2.2)) * m.a * texelFetch(K, q, 0).r + texelFetch(K, q, 0).gba * m.a, 1)); return; }
        o = 1. - exp(-o * EXPO); imageStore(OUT_, ivec2(q.x, q.y), vec4(pow(o, vec3(1. / 2.2)), 1)); return; }
    vec4 r = RAYS * vec4((vec2(q) + .5) / PIX.xy * 2. - 1., 1, 1); vec3 d = normalize(r.xyz / r.w), n = vec3(0, 1, 0); d += vec3(equal(d, vec3(0))) * 1e-6;
    vec3 inv = 1. / d, o = sky(d); float t = 0., e = 20000.; bool hit = false, lawn = false;
    vec3 hi = LO + vec3(textureSize(BL, 0)), a = (LO - EYE) * inv, b = (hi - EYE) * inv, mn = min(a, b), mx = max(a, b); float t0 = max(max(mn.x, mn.y), max(mn.z, 0.)), t1 = min(mx.x, min(mx.y, mx.z));
    if (t1 > t0) {
        vec3 p = EYE + d * (t0 + 1e-3); ivec3 c = ivec3(floor(p)); vec3 tm = (vec3(c) + max(sign(d), 0.) - EYE) * inv, dl = abs(inv); t = t0;
        for (int i = 0; i < 700 && t < t1; i++) { if (full(c)) { hit = true; e = t; break; } int k = tm.x < tm.y ? (tm.x < tm.z ? 0 : 2) : (tm.y < tm.z ? 1 : 2); t = tm[k]; tm[k] += dl[k]; c[k] += int(sign(d[k])); n = vec3(0); n[k] = -sign(d[k]); }
    }
    float g = d.y < 0. ? (GROUND - EYE.y) / d.y : 1e6; vec3 gp = EYE + d * g;
    if (g < min(e, 15000.) && !(all(greaterThan(gp.xz, LO.xz)) && all(lessThan(gp.xz, hi.xz)))) { hit = lawn = true; e = g; n = vec3(0, 1, 0); }
    if (HILLY.z > 0.) {
        if (e == g) { hit = lawn = false; e = 20000.; o = sky(d); }
        float s_ = d.y < 0. ? max((HILLY.w - EYE.y) / d.y, 0.) : 0., was_ = s_;
        for (int i = 0; i < 600 && s_ < min(e, 9000.); i++) { vec3 p = EYE + d * s_; float up_ = p.y - hill(p.xz); if (d.y > 0. && p.y > HILLY.w) break;
            if (up_ < 0.) { for (int k = 0; k < 8; k++) { float m_ = .5 * (was_ + s_); vec3 w = EYE + d * m_; if (w.y < hill(w.xz)) s_ = m_; else was_ = m_; }
                hit = lawn = true; e = s_; vec2 x = (EYE + d * s_).xz; float c_ = 6.; n = normalize(vec3(hill(x - vec2(c_, 0)) - hill(x + vec2(c_, 0)), 2. * c_, hill(x - vec2(0, c_)) - hill(x + vec2(0, c_)))); break; }
            was_ = s_; s_ += max(max(.7 * up_, .004 * s_), .3); }
    }
    vec3 bn; float bd_ = boxed(EYE, d, e, bn); bool solid = bd_ < e; if (solid) { hit = true; lawn = false; e = bd_; n = bn; }
    if (hit) { vec3 p = EYE + d * e - n * .01; vec3 al = lawn ? (n.y > .3 ? TURF : vec3(.36, .32, .27)) : p.y > -.02 - 1. && n.y > .5 && p.y < 0. && p.y > -.5 ? TURF : (p.y < 0. ? vec3(.2, .135, .085) : vec3(.36, .32, .27)); if (solid) al = vec3(.42, .3, .2); if (n.y > .5 && p.y < GROUND && all(greaterThan(p.xz, LAKE.xy)) && all(lessThan(p.xz, LAKE.zw))) al = vec3(.05, .09, .14); float fade = exp(-e / 120.); al *= mix(1., .75 + .5 * h31(floor(p * 4.)), fade) * (.85 + .3 * h31(floor(p) + .5));
        vec3 sp = floor(p + n * .5) + .5; float sh = 1.; vec3 x = p + n * .02; vec3 iv = 1. / SUN; ivec3 c = ivec3(floor(x)); vec3 tm = (vec3(c) + max(sign(SUN), 0.) - x) * iv, dl = abs(iv); for (int i = 0; i < 60; i++) { if (full(c)) { sh = 0.; break; } int k = tm.x < tm.y ? (tm.x < tm.z ? 0 : 2) : (tm.y < tm.z ? 1 : 2); tm[k] += dl[k]; c[k] += int(sign(SUN[k])); }
        vec3 none; if (boxed(x, SUN, 60., none) < 60.) sh = 0.;
        o = al * (SUNC * max(dot(n, SUN), 0.) * sh + SKYC * (.6 + .4 * n.y)); if (BALL.w > 0.) { vec3 bl = BALL.xyz - p; float bd = max(dot(bl, bl), BALL.w * BALL.w); o += al * BALLC * max(dot(n, bl) / sqrt(bd), 0.) * BALL.w * BALL.w / bd; } o = mix(HOR, o, exp(-e / 4000.)); }
    vec4 ax = RAYS * vec4(0, 0, 1, 1); if (ENDS.x > 0.) { float far_ = e * length(d.xz); o = mix(o, HOR, smoothstep(.9 * ENDS.x, ENDS.x, far_)); if (far_ > ENDS.x || ENDS.y > 0.) e = 20000.; }
    imageStore(C, q, vec4(o, 1)); imageStore(D, q, vec4(e * dot(d, normalize(ax.xyz / ax.w))));
}
