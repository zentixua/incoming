// What the causes of this step give (Release.java): whole amounts shared over the open air of a shape in sight of its middle.
struct Src {
    vec4 p;         // place, radius
    vec3 ax; int kind;
    vec4 m;         // soot, fine, coarse dust, m2; heat m4/s2
    vec4 more;      // mist, thrown grains, m2; red and blue of the dust times its m2
    vec4 push;      // m4/s; w: outward
    float inner, high, uneven; int seed;
    float gas, born, x0, clear;    // m3; width of the cells it is made for, m; x0: born under a roof, 2: of what goes on and on there; clear: over this height nothing stands within its reach
};
layout(std430, binding = 2) readonly buffer Srcs { ivec4 nSrc; Src src[]; };
const float GRAIN = 1e8;            // fixed-point scale of the weights: their sum stays under 20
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
// 1 where the straight way between two points crosses open faces only, cell by cell; a cause does not act through a wall, however
// thin (a shut door is mostly air). A second point inside solid ground, as in a pit's floor, is seen through the last two cells.
// end: the share of the way past which nothing stands.
float unsure = 1.;      // what a way too long to be walked to its end says
float sight(int b0, vec3 x, vec3 to, float end) {
    vec3 h = CELL[br[b0].org.w], o = vec3(br[b0].org.xyz) * 16., g = x / h - o, d = (to - x) / h, one = 1. / max(abs(d), vec3(1e-6)), f = g - floor(g);
    vec3 t = mix(f, 1. - f, greaterThan(d, vec3(0))) * one; ivec3 q = ivec3(floor(g)), s = ivec3(sign(d)); float len = length(d), near_ = .02;
    int bt = b0; vec3 pt = to / h - o; if (locate(bt, pt)) near_ = texelFetch(A, tex(bt, ivec3(floor(pt))), 0).w > 0. ? .02 : 2.;
    int far = b0;
    for (int i = 0; i < 96; i++) {
        int a = 2; if (t.x <= t.y && t.x <= t.z) a = 0; else if (t.y <= t.z) a = 1;
        if (t[a] >= end || (1. - t[a]) * len < near_) return 1.;
        ivec3 up_ = q; q[a] += s[a]; t[a] += one[a]; if (s[a] > 0) up_ = q;
        if (all(greaterThanEqual(up_, ivec3(-1))) && all(lessThanEqual(up_, ivec3(16)))) {      // the brick's own, its apron's too
            if (texelFetch(A, tex(b0, up_), 0)[a] <= 0.) return 0.;
            continue;
        }
        // the way never comes back beside a brick it has left behind: from there on the search begins at the coarser one round it, whose finer faces it need not ask
        float side = (o[a] + float(up_[a])) * h[a], wide = CELL[br[far].org.w][a];
        if (abs(side - round(side / wide) * wide) > .01) continue;
        vec3 at = (o + vec3(up_) + .5) * h, p = at / CELL[br[far].org.w] - vec3(br[far].org.xyz) * 16.;
        while (any(greaterThan(abs(floor(p / 16.)), vec3(1)))) { far = br[far].par; if (far < 0) return unsure; p = at / CELL[br[far].org.w] - vec3(br[far].org.xyz) * 16.; }
        int b = far;
        if (!locate(b, p)) continue;
        ivec3 n = ivec3(floor(p));
        // where the cells are coarser, only their own sides are faces
        if (b != b0 && abs(float(br[b].org[a] * 16 + n[a]) * CELL[br[b].org.w][a] - (o[a] + float(up_[a])) * h[a]) > .01) continue;
        if (texelFetch(A, tex(b, n), 0)[a] <= 0.) return 0.;
    }
    return unsure;
}
float sight(int b0, vec3 x, vec3 to) { return sight(b0, x, to, 1.); }
// Weight of a point of cell c in source s, and the way out of its middle. A source is nowhere narrower than a cell, so a coarse cell beside fine ones sees
// a wider one: over() evens that out, or a cell of 64 m that a fast source's smoke hardly touches would take nearly all of it by its volume.
// And a cell coarser than the source is made for has to touch it.
float over(Src s, vec3 h) {
    float r = max(s.p.w, h.x);
    if (s.kind == DISC || s.kind == RING) { float in_ = clamp(min(s.inner, s.p.w - h.x), 0., r); return (r * r - in_ * in_) * max(s.high, h.y); }
    return s.kind == COLUMN ? r * r * (length(s.ax) + max(s.p.w, h.y)) : r * r * max(s.kind == BALL && s.high > 0. ? s.high : s.p.w, h.y);
}
float shape(Src s, int b, ivec3 c, vec3 x, out vec3 dir) {
    vec3 h = CELL[br[b].org.w], d = x - s.p.xyz; float w;
    if (s.kind == DISC || s.kind == RING) {
        float r = length(d.xz), top = max(s.high, h.y), wide = clamp((max(s.p.w, h.x) - r) / h.x + .5, 0., 1.), ring = s.kind == RING ? clamp((r - min(s.inner, s.p.w - h.x)) / h.x + .5, 0., 1.) : 1.;
        dir = vec3(d.x, 0, d.z) / (r + 1e-3); if (wide * ring <= 0.) return 0.;      // out of its reach nothing of the ground is asked
        w = wide * clamp((top - (s.x0 > 0. ? max(x.y - s.p.y, 0.) : aboveGround(b, c, h.y))) / h.y + .5, 0., 1.) * ring;
    } else {
        if (s.kind == COLUMN) { float f = clamp(dot(d, s.ax) / max(dot(s.ax, s.ax), 1e-6), 0., 1.); d -= s.ax * f; }
        d.y *= max(s.p.w, h.x) / max(s.kind == BALL && s.high > 0. ? s.high : s.p.w, h.y);      // the coarsest cells are flat
        float r = length(d); dir = d / (r + 1e-3);
        // the shell its lobes are in: farther out there is nothing, farther in all of it
        if (s.kind == BALL) { if (r >= max(s.p.w * 1.35, h.x) + .5 * h.x) return 0.; if (r <= max(s.p.w * .5, h.x) - .5 * h.x) return 1.; }
        // a ball that gives more one way reaches farther there: lobes of even density, not a round ball of uneven one
        float far = s.kind == BALL ? clamp(pow(max(lumps(s.uneven, s.seed, dir), 1e-3), .3333), .5, 1.35) : 1.;
        return clamp((max(s.p.w * far, h.x) - r) / h.x + .5, 0., 1.);
    }
    return w <= 0. ? 0. : w * max(lumps(s.uneven, s.seed, normalize(x - s.p.xyz + 1e-3)), 0.);
}
bool touches(Src s, int b, ivec3 c, vec3 h) {
    vec3 d = pos(b, vec3(c) + .5) - s.p.xyz; if (s.kind == COLUMN) d -= s.ax * clamp(dot(d, s.ax) / max(dot(s.ax, s.ax), 1e-6), 0., 1.);
    d = max(abs(d) - .5 * h, 0.); float r = s.kind == BALL ? 1.35 : 1.;
    return length(d.xz) <= max(s.p.w * r, s.born) && d.y <= max((s.kind == COLUMN || s.kind == JET || s.high <= 0. ? s.p.w : s.high) * r, s.born);
}
float form(Src s, int b, ivec3 c, vec3 x, out vec3 dir) {
    vec3 h = CELL[br[b].org.w]; float w = shape(s, b, c, x, dir); if (w <= 0. || h.x > 1.5 * s.born && !touches(s, b, c, h)) return 0.;
    return w / over(s, h);
}
// sight() to a place of source s: open air over s.clear needs no looking.
float sees_(Src s, int b, vec3 x, vec3 to) {
    if (x.y > s.clear) { if (to.y >= s.clear) return 1.; x += (to - x) * max((x.y - s.clear) / (x.y - to.y) - 1e-4, 0.); }
    else if (to.y > s.clear) return sight(b, x, to, min((s.clear - x.y) / (to.y - x.y) + 1e-4, 1.));      // nor is anything past the place where the way comes out over it
    return sight(b, x, to);
}
float seen(Src s, int b, vec3 x) {
    vec3 mid = s.p.xyz; unsure = s.x0 > 0. ? 0. : 1.;      // taken for open, dust thrown in a shut house was born 30 m off it
    // under a roof the place itself has to see the cell, or what lies on the roof would count
    if (s.x0 > 0. && s.kind != BALL && s.kind != JET) return sees_(s, b, x, mid + vec3(0, .5, 0));
    if (s.kind == DISC || s.kind == RING) mid.y = max(x.y, mid.y);
    // a stream is what left its foot: the nearest point of its axis may lie behind a wall or just over a roof
    if (s.kind == COLUMN) mid.y = clamp(x.y, mid.y, mid.y + max(s.ax.y, 0.));
    return sees_(s, b, x, mid);
}
