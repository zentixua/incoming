// Shadows of the nuclear balls on the world (client/fx/layer/BallShadow; checked by tools/ball_shadow_gl.py). A ray goes from the lit point to a place of the
// ball's disc over the land's height maps (BallGround) and, near the eye, through the blocks themselves (Solids): both stand in the world, so a shadow is
// the same from every view.

uniform sampler3D HeatSolids;
// low corner of the block window from the eye, window there (w); that corner's place in the texture
uniform vec4 HeatSolidsAt;
uniform vec3 HeatSolidsWrap;
// height maps, one block a texel and coarser; boxes of part blocks (SolidShapes)
uniform sampler2D Sampler2;
uniform sampler2D Sampler5;
uniform sampler2D Sampler6;
uniform sampler2D Sampler7;
// eye modulo the maps' period (x, z), its height (y); highest land from the eye (w)
uniform vec4 BallMapAt;
// middle of the maps from the eye
uniform vec4 BallMapMid;

const vec3 BALL_WINDOW = vec3(192.0, 96.0, 192.0);
// how far the maps are read, blocks, each side of their middle (BallGround)
const vec3 BALL_REACH = vec3(480.0, 896.0, 3584.0);
// steps of a ray at most; a ray takes 26 in a dense town, two of a thousand along its streets go this far and count by half, as many of those are free
const int BALL_STEPS = 112;
// what a block of leaves takes from the beam: e^(-this)
const float BALL_LEAF = 0.55;

// Where a ray from a (its middle at 0) is within half of both sides: from, to
vec2 ballWithin(vec2 a, vec2 inv, float reach) {
    vec2 m = -a * inv, k = abs(inv) * reach;
    return vec2(max(m.x - k.x, m.y - k.y), min(m.x + k.x, m.y + k.y));
}

// Share of the beam the part block of this shape lets through between t0 and t1; a: start of the ray from the block's corner
float ballPart(int shape, vec3 a, vec3 inv, float t0, float t1) {
    int boxes = int(texelFetch(Sampler7, ivec2(1, shape), 0).a);
    float pass = 1.0;
    for (int i = 0; i < boxes; i++) {
        vec4 low = texelFetch(Sampler7, ivec2(2 * i, shape), 0);
        vec3 high = texelFetch(Sampler7, ivec2(2 * i + 1, shape), 0).rgb;
        vec3 p = (low.rgb - a) * inv, q = (high - a) * inv, n = min(p, q), f = max(p, q);
        float from = max(max(max(n.x, n.y), n.z), t0), to = min(min(min(f.x, f.y), f.z), t1);
        if (from < to) pass = min(pass, low.a);
    }
    return pass;
}

// Share of light that comes from p along v within far blocks. u, 0 to 1, is this ray's own place in the seams between maps: over the rays of
// a pixel's surroundings one gives way to the next gradually
float ballRay(vec3 p, vec3 v, float far, float u) {
    vec3 safe = mix(vec3(1e-6), v, step(vec3(1e-6), abs(v))), inv = 1.0 / safe;
    vec2 mid = p.xz - BallMapMid.xz, ground = p.xz + BallMapAt.xz, ahead = step(0.0, safe.xz);
    vec2 r0 = ballWithin(mid, inv.xz, BALL_REACH.x - 64.0 * u), r1 = ballWithin(mid, inv.xz, BALL_REACH.y - 128.0 * u), r2 = ballWithin(mid, inv.xz, BALL_REACH.z);
    // the block window, always this far round the eye
    vec2 near = ballWithin(p.xz, inv.xz, 78.0 - 24.0 * u);
    float high0 = (38.0 - 6.0 * u - p.y) * inv.y, high1 = (-38.0 + 6.0 * u - p.y) * inv.y;
    near = vec2(max(near.x, min(high0, high1)), min(near.y, max(high0, high1)));
    if (HeatSolidsAt.w < 0.5) near = vec2(1e9, -1e9);
    vec3 inside = p - HeatSolidsAt.xyz, scale = 1.0 / BALL_WINDOW;
    // land farther out than the maps go is not known; they wrap, and would show what lies on the other side
    float t = max(r2.x, 0.0), light = 1.0;
    int lod = 2;
    // A ray that begins inside solid blocks is not stopped by them until it has come out: for a frame or two after the wave has broken a wall the blocks are the rubble's already
    // while the picture still shows the wall, and its foot was black. A point that stands right is in the air before its face
    bool within = true;
    for (int i = 0; i < BALL_STEPS; i++) {
        if (t >= far || t >= r2.y) return light;
        float y = p.y + v.y * t;
        if (v.y >= 0.0 && y > BallMapAt.w) return light;
        // the finest map that has this place
        int map = 2;
        float cell = 16.0, end = r2.y;
        if (t < r1.y) {
            if (t >= r1.x) {
                map = 1;
                cell = 4.0;
                end = r1.y;
            } else end = min(end, r1.x);
        }
        if (t < r0.y) {
            if (t >= r0.x) {
                map = 0;
                cell = 1.0;
                end = r0.y;
            } else end = min(end, r0.x);
        }
        float size = cell * float(1 << lod);
        vec2 at = floor((ground + safe.xz * (t + 1e-3)) / size), edge = ((at + ahead) * size - ground) * inv.xz;
        float next = max(min(min(edge.x, edge.y), end), t + 2e-3), low = min(y, p.y + v.y * next), top;
        ivec2 texel = ivec2(at);
        if (map == 0) top = texelFetch(Sampler2, texel & ((1024 >> lod) - 1), lod).r;
        else if (map == 1) top = texelFetch(Sampler5, texel & ((512 >> lod) - 1), lod).r;
        else top = texelFetch(Sampler6, texel & ((512 >> lod) - 1), lod).r;
        top -= BallMapAt.y;
        if (low >= top) {
            within = false;
            t = next;
            // up only into a cell not looked at yet: the one round this is known to hold something high
            if (any(notEqual(floor(floor((ground + safe.xz * (t + 1e-3)) / size) * 0.5), floor(at * 0.5)))) lod = min(lod + 1, 8);
            continue;
        }
        if (lod > 0) {
            lod -= 1;
            continue;
        }
        if (map == 0 && t >= near.x && t < near.y) {
            // a block of this column
            vec3 block = floor(inside + safe * (t + 1e-3));
            float rise = (block.y + step(0.0, safe.y) - inside.y) * inv.y;
            next = max(min(next, rise), t + 2e-3);
            int code = int(textureLod(HeatSolids, (block + HeatSolidsWrap + 0.5) * scale, 0.0).r * 255.0 + 0.5);
            if (code == 255) {
                if (!within) return 0.0;
            } else within = false;
            if (code == 127) light *= exp(-BALL_LEAF * (next - t));
            else if (code > 0 && code < 255) light *= ballPart(code, inside - block, inv, t, next);
            if (light < 0.02) return 0.0;
        } else if (map == 0) {
            if (t > 0.0) return 0.0;
        } else if (t > 1.5 * cell && low < top - 0.5 * cell) return 0.0;
        t = next;
    }
    return 0.5 * light;
}

// The place on the disc of ball b (its centre from the eye, radius) seen from p that ray k of rays asks at texel number turn: a texel's own rays lie round the disc and at
// all depths of it, and the sixteen texels together fill it evenly. What would lie under its ground is mirrored above it: the ground
// hides no more of a ball that touches it than its light already counts
vec3 ballPlace(int turn, int k, float rays, vec4 b, float under, vec3 p) {
    vec3 v = normalize(b.xyz - p);
    vec3 side = vec3(-v.z, 0.0, v.x);
    if (dot(side, side) < 1e-6) side = vec3(1.0, 0.0, 0.0);
    side = normalize(side);
    vec3 up = cross(side, v);
    float r = b.w * sqrt((float(k) + (float(turn) + 0.5) / 16.0) / rays), a = 2.3999632 * float(turn) + 6.2831853 * float(k) / rays;
    vec3 q = b.xyz + side * (r * cos(a)) + up * (r * sin(a));
    if (q.y < under) q.y = 2.0 * under - q.y;
    return q;
}

// Which of its four rays a texel asks first, one a frame. Two bits a number: over the sixteen of each frame the disc is asked as evenly as one can (searched over edges of all slants), or
// a wide shadow's edge pulsed as the rays took turns. What is left of it goes round among neighbouring groups of sixteen, so that no larger patch pulses
int ballFirst(int turn, ivec2 group) {
    return (0x46666fc >> (2 * turn)) + group.x + 2 * group.y & 3;
}

// A texel's own number, 0 to 15: every four by four of them hold all sixteen
int ballTurn(ivec2 at) {
    int x = at.x & 3, y = at.y & 3, xy = x ^ y;
    return ((xy & 1) << 3) | ((y & 1) << 2) | ((xy & 2)) | ((y & 2) >> 1);
}
