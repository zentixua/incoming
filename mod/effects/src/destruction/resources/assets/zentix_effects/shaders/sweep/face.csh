#version 430 core
// Faces of the pieces as corners the game's own block program draws: those towards the eye, in its own layout.
layout(local_size_x = 64) in;

struct Piece { vec4 at; vec4 own; };
struct Pose { vec4 at; vec4 turn; vec4 look; };
struct Face { uint n[16]; };

layout(std430, binding = 8) readonly buffer Faces { Face faces[]; };
layout(std430, binding = 9) readonly buffer Pieces { Piece pieces[]; };
layout(std430, binding = 10) readonly buffer Poses { Pose poses[]; };
layout(std430, binding = 12) writeonly buffer Corners { uint corners[]; };
layout(std430, binding = 13) buffer Draw { uint near[5], far[5], clear[5], clearFar[5], made, nears, fars, clears, clearFars, sheers; };

// Of faces one sees through, how many of each size on the screen the last frame had, and the least size there is room for: too many, and the smallest go, never one by chance.
layout(std430, binding = 11) buffer Sizes { uint least, sizes[256]; };

// what is seen this frame, in groups of 64: a box and which group of its own; boxes: first piece, pieces, first slab, first face | faces, middle of the event to its corner
layout(std430, binding = 14) readonly buffer Groups { uvec2 groups[]; };
layout(std430, binding = 15) readonly buffer Boxes { uvec4 boxes[]; };
uniform int from;
uniform int most;
uniform int mostClear;         // of those one sees through, after all others
uniform vec3 eye;             // from the middle of the event
uniform vec4 view[5];         // planes from the eye, inwards
uniform float pixel;          // size of a pixel a block away
uniform vec4 ahead;           // how far before the eye
uniform float beyond;         // from there on a face goes among the far terrain, from the end of the corners
uniform bool ours;            // drawn by our own program and not the game's
uniform bool all;             // for the sun: no matter what the eye sees

vec3 turn(vec4 q, vec3 v) { return v + 2 * cross(q.xyz, cross(q.xyz, v) + q.w * v); }
float half16(uint a[16], int o, int n) { return float(a[o + n / 2] >> ((n & 1) * 16) & 0xFFFFu); }
uint byte4(vec4 v) { return packUnorm4x8(v); }
uint sbyte4(vec4 v) { return packSnorm4x8(v); }

void main() {
    uvec2 g64 = groups[from + int(gl_WorkGroupID.x)];
    uvec4 box = boxes[g64.x * 2u];
    uint own = g64.y * 64u + gl_LocalInvocationID.x;
    if (own >= boxes[g64.x * 2u + 1u].x) return;
    Face f = faces[int(box.w + own)];
    int pi = int(box.x) + int(f.n[14]);
    Pose o = poses[pi];
    int stage = int(o.at.w);
    uint flags = f.n[10] >> 24;
    if (stage == 3 || stage == 0 && (flags & 3u) != 0u || stage == 1 && (flags & 2u) != 0u || stage == 2 && (flags & 32u) != 0u) return;
    vec3 rest = pieces[pi].at.xyz, p[4], mid = vec3(0);
    for (int i = 0; i < 4; i++) {
        vec3 c = vec3(half16(f.n, 0, i * 3), half16(f.n, 0, i * 3 + 1), half16(f.n, 0, i * 3 + 2)) / vec3(256, 128, 256) - 8;   // a chunk is taller than wide
        p[i] = o.at.xyz + turn(o.turn, (c - rest) * o.look.y) - eye;
        mid += p[i] * .25;
    }
    vec3 n = cross(p[2] - p[0], p[3] - p[1]);
    float area = length(n);
    if (area < 1e-6) return;
    n /= area;
    // a pane at the very eye would fill the screen with its frame
    if (!all && stage == 2 && o.look.y < .99 && dot(mid, mid) < 25) return;
    bool behind = false;
    if (!all) {
        if (dot(n, mid) >= 0) {
            if (stage == 0 || (flags & (stage == 2 ? 80u : 16u)) == 0u) return;
            behind = true;
            n = -n;
        }
        float r = length(p[0] - mid);
        for (int i = 0; i < 5; i++) if (dot(view[i].xyz, mid) + view[i].w < -r) return;
        if (stage == 2 && area * .5 < pixel * pixel * dot(mid, mid) * .12) return;
    }
    float opaque = float(f.n[15] >> 16 & 255u) / 255.;
    bool among = dot(ahead.xyz, mid) + ahead.w > beyond;
    uint at;
#ifndef PACK
    if ((f.n[15] >> 24 & 1u) != 0u) {
        float across = area * .5 * abs(dot(n, normalize(mid))) / (dot(mid, mid) * pixel * pixel);
        int size = clamp(int(log2(max(across, 1e-6)) * 16. + 96.), 0, 255);
        atomicAdd(sizes[size], 1u);
        if (uint(size) < least || atomicAdd(sheers, 1u) >= uint(mostClear)) return;
        at = uint(most) + (among ? uint(mostClear) - 1u - atomicAdd(clearFars, 1u) : atomicAdd(clears, 1u));
    } else
#else
    // a pack draws all of them as solid: what is mostly holes is left out
    if (opaque < .35) return;
#endif
    {
        if (atomicAdd(made, 1u) >= uint(most)) return;
        at = among ? uint(most) - 1u - atomicAdd(fars, 1u) : atomicAdd(nears, 1u);
    }
    vec2 uv[4], midUv = vec2(0);
    for (int i = 0; i < 4; i++) {
        uv[i] = vec2(half16(f.n, 6, i * 2), half16(f.n, 6, i * 2 + 1)) / 65535;
        midUv += uv[i] * .25;
    }
    vec4 dark = mix(unpackUnorm4x8(f.n[11]), vec4(1), o.look.x * .5);
    if (behind) {
        // the other way round, or the game's program leaves it out
        vec3 q = p[1]; p[1] = p[3]; p[3] = q;
        vec2 t = uv[1]; uv[1] = uv[3]; uv[3] = t;
        dark = dark.xwzy;
    }
    vec3 tint = unpackUnorm4x8(f.n[10]).bgr;
#ifndef PACK
    if ((flags & 4u) != 0u) {
        // the game's shade of a side, for a face turned anyhow
        vec3 s = n * n;
        tint *= s.x * .6 + s.z * .8 + s.y * (n.y > 0 ? 1. : .5);
    }
#endif
#ifdef PACK
    vec3 e1 = p[1] - p[0], e2 = p[2] - p[0];
    vec2 d1 = uv[1] - uv[0], d2 = uv[2] - uv[0];
    float det = d1.x * d2.y - d2.x * d1.y;
    vec3 tangent = normalize((e1 * d2.y - e2 * d1.y) * (det < 0 ? -1. : 1.) + vec3(1e-6)), bi = (e2 * d1.x - e1 * d2.x) * (det < 0 ? -1. : 1.);
    float hand = dot(cross(tangent, n), bi) < 0 ? 1. : -1.;
    const uint WORDS = 13u;
#else
    const uint WORDS = 8u;
#endif
#ifdef PACK
    const uint sharp = 0u;
#else
    uint sharp = ours ? (f.n[15] >> 25 & 1u) << 8 : 0u;   // for pieces.vsh
#endif
    uint to = at * 4u * WORDS;
    for (int i = 0; i < 4; i++) {
        int c = behind ? 4 - i & 3 : i;
        uint l = f.n[12 + c / 2] >> ((c & 1) * 16);
        float block = float(l & 255u), sky = float(l >> 8 & 255u);
        if ((flags & 8u) != 0u) block = 240;
        sky = min(248., mix(sky, max(sky, 215.), o.look.x));
        block = min(248., block * (1 - .8 * o.look.x));
        corners[to] = floatBitsToUint(p[i].x);
        corners[to + 1u] = floatBitsToUint(p[i].y);
        corners[to + 2u] = floatBitsToUint(p[i].z);
        corners[to + 3u] = byte4(vec4(tint * dark[i], opaque));
        corners[to + 4u] = floatBitsToUint(uv[i].x);
        corners[to + 5u] = floatBitsToUint(uv[i].y);
        corners[to + 6u] = uint(block) | uint(sky) << 16 | sharp;
        corners[to + 7u] = sbyte4(vec4(n, 0));
#ifdef PACK
        corners[to + 8u] = f.n[15] & 0xFFFFu | 0xFFFF0000u;
        corners[to + 9u] = floatBitsToUint(midUv.x);
        corners[to + 10u] = floatBitsToUint(midUv.y);
        corners[to + 11u] = sbyte4(vec4(tangent, hand));
        corners[to + 12u] = 0u;
#endif
        to += WORDS;
    }
}
