// What the causes of this step give (Release.java): whole amounts shared over the open air of a shape in sight of its middle.
struct Src {
    vec4 p;         // place, radius
    vec3 ax; int kind;
    vec4 m;         // soot, fine, coarse dust, m2; heat m4/s2
    vec4 more;      // mist, thrown grains, m2; red and blue of the dust times its m2
    vec4 push;      // m4/s; w: outward
    float inner, high, uneven; int seed;
    float gas, grain, x0, x1;   // m3; fixed-point scale of the weights; x0: born under a roof
};
layout(std430, binding = 2) readonly buffer Srcs { ivec4 nSrc; Src src[]; };
const int MOST = 48;      // sources one group of cells can meet: a strike is 24 of them
shared int near[MOST]; shared int nNear;
const int BALL = 0, DISC = 1, RING = 2, COLUMN = 3, JET = 4;
// Unevenness.java: the same 32-bit hash
float uhash(int seed, ivec3 q) {
    uint h = uint(seed) * 0x27d4eb2du ^ uint(q.x) * 0x9E3779B1u ^ uint(q.y) * 0x85EBCA77u ^ uint(q.z) * 0xC2B2AE3Du;
    h = (h ^ h >> 15u) * 0x2C1B3C6Du; h = (h ^ h >> 12u) * 0x297A2D39u; h ^= h >> 15u; return float(h >> 8u) / 16777216.;
}
float unoise(int seed, vec3 p) {
    vec3 i = floor(p), f = p - i; f = f * f * (3. - 2. * f); float r = 0.;
    for (int n = 0; n < 8; n++) { vec3 w = mix(1. - f, f, vec3(oct(n))); r += w.x * w.y * w.z * uhash(seed, ivec3(i) + oct(n)); }
    return r;
}
float lumps(float uneven, int seed, vec3 d) {
    if (uneven <= 0.) return 1.;
    float s = clamp((.35 * unoise(seed, d * 1.6) + .35 * unoise(seed + 1, d * 4.) + .3 * unoise(seed + 2, d * 9.) - .25) / .5, 0., 1.);
    return 1. + uneven * (3. * s * s - 1.);
}
float aboveGround(int b, ivec3 c, float h) {
    for (int i = 0; i < 4; i++) {
        ivec3 q = c - ivec3(0, i, 0); int n = b;
        if (!find(n, q)) return 1e3;
        if (texelFetch(A, tex(n, q), 0).y <= 0.) return (float(i) + .5) * h;
    }
    return 1e3;
}
// The sources that reach this group's box of 8^3 cells; call first, all invocations.
void gather(float margin) {
    if (gl_LocalInvocationIndex == 0u) {
        int b = list[OFS + int(gl_WorkGroupID.x >> 3)]; vec3 h = CELL[br[b].org.w], lo = pos(b, vec3(8 * oct(int(gl_WorkGroupID.x & 7u)))) - margin * h, hi = lo + (8. + 2. * margin) * h; int n = 0;
        for (int i = 0; i < nSrc.x && n < MOST; i++) {
            Src s = src[i]; bool lay = s.kind == DISC || s.kind == RING; float far = s.kind == BALL ? 1.35 : 1.; vec3 r = vec3(max(s.p.w * far, h.x)), a = s.kind == COLUMN ? s.ax : vec3(0);
            if (s.kind == BALL && s.high > 0.) r.y = max(s.high, h.y);
            if (lay) r.y = s.p.w * .5 + s.high;
            if (all(lessThan(s.p.xyz + min(a, vec3(0)) - r, hi)) && all(greaterThan(s.p.xyz + max(a, vec3(0)) + r, lo))) near[n++] = i;
        }
        nNear = n;
    }
    barrier();
}
// 1 where the straight way between two points crosses open faces only, cell by cell; a cause does not act through a wall, however
// thin (a shut door is mostly air). A second point inside solid ground, as in a crater's floor, is seen through the last two cells.
float sight(int b0, vec3 x, vec3 to) {
    vec3 h = CELL[br[b0].org.w], o = vec3(br[b0].org.xyz) * 16., g = x / h - o, d = (to - x) / h, one = 1. / max(abs(d), vec3(1e-6)), f = g - floor(g);
    vec3 t = mix(f, 1. - f, greaterThan(d, vec3(0))) * one; ivec3 q = ivec3(floor(g)), s = ivec3(sign(d)); float len = length(d), near_ = .02;
    int bt = b0; vec3 pt = to / h - o; if (locate(bt, pt)) near_ = texelFetch(A, tex(bt, ivec3(floor(pt))), 0).w > 0. ? .02 : 2.;
    for (int i = 0; i < 96; i++) {
        int a = 2; if (t.x <= t.y && t.x <= t.z) a = 0; else if (t.y <= t.z) a = 1;
        if (t[a] >= 1. || (1. - t[a]) * len < near_) break;
        ivec3 up_ = q; q[a] += s[a]; t[a] += one[a]; if (s[a] > 0) up_ = q;
        if (all(greaterThanEqual(up_, ivec3(-1))) && all(lessThanEqual(up_, ivec3(16)))) {      // the brick's own, its apron's too
            if (texelFetch(A, tex(b0, up_), 0)[a] <= 0.) return 0.;
            continue;
        }
        int b = b0; vec3 p = vec3(up_) + .5;
        if (!locate(b, p)) continue;
        ivec3 n = ivec3(floor(p));
        // where the cells are coarser, only their own sides are faces
        if (b != b0 && abs(float(br[b].org[a] * 16 + n[a]) * CELL[br[b].org.w][a] - (o[a] + float(up_[a])) * h[a]) > .01) continue;
        if (texelFetch(A, tex(b, n), 0)[a] <= 0.) return 0.;
    }
    return 1.;
}
// Weight of a point of cell c in source s, and the way out of its middle.
float form(Src s, int b, ivec3 c, vec3 x, out vec3 dir) {
    vec3 h = CELL[br[b].org.w], d = x - s.p.xyz; float w;
    if (s.kind == DISC || s.kind == RING) {
        float r = length(d.xz), top = max(s.high, h.y), up = s.x0 > 0. ? max(x.y - s.p.y, 0.) : aboveGround(b, c, h.y);
        dir = vec3(d.x, 0, d.z) / (r + 1e-3);
        w = clamp((max(s.p.w, h.x) - r) / h.x + .5, 0., 1.) * clamp((top - up) / h.y + .5, 0., 1.);
        if (s.kind == RING) w *= clamp((r - min(s.inner, s.p.w - h.x)) / h.x + .5, 0., 1.);
    } else {
        if (s.kind == COLUMN) { float f = clamp(dot(d, s.ax) / max(dot(s.ax, s.ax), 1e-6), 0., 1.); d -= s.ax * f; }
        if (s.kind == BALL && s.high > 0.) d.y *= s.p.w / s.high;
        float r = length(d); dir = d / (r + 1e-3);
        // a ball that gives more one way reaches farther there: lobes of even density, not a round ball of uneven one
        float far = s.kind == BALL ? clamp(pow(max(lumps(s.uneven, s.seed, dir), 1e-3), .3333), .5, 1.35) : 1.;
        return clamp((max(s.p.w * far, h.x) - r) / h.x + .5, 0., 1.);
    }
    return w <= 0. ? 0. : w * max(lumps(s.uneven, s.seed, normalize(x - s.p.xyz + 1e-3)), 0.);
}
float seen(Src s, int b, vec3 x) {
    vec3 mid = s.p.xyz;
    // under a roof the place itself has to see the cell, or what lies on the roof would count
    if (s.x0 > 0. && s.kind != BALL && s.kind != JET) return sight(b, x, mid + vec3(0, .5, 0));
    if (s.kind == DISC || s.kind == RING) mid.y = max(x.y, mid.y);
    // a stream is what left its foot: the nearest point of its axis may lie behind a wall or just over a roof
    if (s.kind == COLUMN) mid.y = clamp(x.y, mid.y, mid.y + max(s.ax.y, 0.));
    return sight(b, x, mid);
}
