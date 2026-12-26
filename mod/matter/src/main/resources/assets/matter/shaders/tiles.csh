#include common
// Which tiles of the view may show matter (tile.glsl): what a ray walks over (walk.glsl) is laid on them. A cloud on a twentieth of the frame lies in thin dust and air that is carried far
// round it, so the box of all the bricks is most of the frame, and rays that meet nothing cost more than those in the cloud.
layout(local_size_x = 8) in;
#define TILE
#include tile
layout(std430, binding = 5) readonly buffer Seen { uint seen[]; };
uniform int JOIN;                       // before the rays: 0 the bricks' eighths, a group a brick, 1 the tiles from them, one each; after them: 2 what they met, for the tiles beside
uniform mat4 VIEW; uniform vec3 EYE;    // place from the eye to the -1..1 square
uniform float PIXEL;                    // angle of a pixel
uniform vec2 MIX;                       // the later solution's share: march.csh
uniform ivec2 HALVES;
const int STEPS = 8; const float EYE_ = .05;
int first(int k) { int s = tilesOf(0).x * tilesOf(0).y; for (int i = 0; i < k; i++) { ivec2 n = tilesOf(i); s += n.x * n.y; } return s; }     // of level k: after the tiles themselves
int levelOf(float t, float pixel, float j) { return clamp(int(floor(log2(max(t * pixel, .25) * 4.) + j)), 0, TOP); }
void lay(int b, int o) {
    int n = int(SZ.x * SZ.y * SZ.z / 5832. + .5) * 8, i = b * 8 + o, l = br[b].org.w; uint m = 0u;
    if (MIX.x < 1.) m = seen[HALVES.x * n + i]; if (MIX.x > 0.) m = max(m, seen[HALVES.y * n + i]);
    if (uintBitsToFloat(m) * CELL[l].x < 2e-5) return;
    vec3 size = CELL[l] * 8., lo = (vec3(br[b].org.xyz * 2) + vec3(oct(o))) * size - EYE, hi = lo + size;
    float near = length(max(max(lo, -hi), 0.)), far_ = length(max(abs(lo), abs(hi)));
    // a ray stops at the level the distance asks for, or where there is none finer; a finer brick as high as this one stands for both its lower and upper eighth
    if (l < levelOf(near, PIXEL, -.5) || br[b].child[l > 0 && RAT[l - 1].y < 1.5 ? o & 5 : o] >= 0 && l > levelOf(far_, 2. * PIXEL, .5)) return;
    vec2 a = vec2(0), z = vec2(1);
    if (near > 2. * EYE_) {
        a = vec2(1e9); z = vec2(-1e9);
        for (int k = 0; k < 8; k++) {
            vec4 p = VIEW * vec4(mix(lo, hi, vec3(oct(k))), 1.);
            if (p.w >= EYE_) { vec2 u = p.xy / p.w; a = min(a, u); z = max(z, u); }
            for (int e = 1; e < 8; e <<= 1) { if ((k & e) != 0) continue; vec4 q = VIEW * vec4(mix(lo, hi, vec3(oct(k | e))), 1.);       // its edges, where they pass behind the eye
                if ((p.w < EYE_) == (q.w < EYE_)) continue; vec4 x = mix(p, q, (EYE_ - p.w) / (q.w - p.w)); vec2 u = x.xy / EYE_; a = min(a, u); z = max(z, u); }
        }
        a = a * .5 + .5; z = z * .5 + .5; if (any(lessThan(z, vec2(0))) || any(greaterThan(a, vec2(1))) || z.x < a.x) return;
    }
    ivec2 t0 = ivec2(clamp(a * vec2(HALVED) - 1., vec2(0), vec2(HALVED - 1))) >> 4, t1 = ivec2(clamp(z * vec2(HALVED) + 1., vec2(0), vec2(HALVED - 1))) >> 4; int k = 0;
    while (k < STEPS - 1 && any(greaterThan((t1 >> k) - (t0 >> k), ivec2(3)))) k++;             // large ones in large tiles
    int at = first(k), wide = tilesOf(k).x; t0 >>= k; t1 >>= k;
    for (int y = t0.y; y <= t1.y; y++) for (int x = t0.x; x <= t1.x; x++) tile[at + y * wide + x] = 1u;
}
void main() {
    if (JOIN == 0) { lay(int(gl_WorkGroupID.x), int(gl_LocalInvocationID.x)); return; }
    ivec2 n = tilesOf(0); int i = int(gl_GlobalInvocationID.x); if (i >= n.x * n.y) return;
    ivec2 t = ivec2(i % n.x, i / n.x);
    if (JOIN == 1) {
        uint was = tile[i], now = 0u; for (int k = 0, at = first(0); k < STEPS; k++) { ivec2 w = tilesOf(k), q = t >> k; if (tile[at + q.y * w.x + q.x] != 0u) now = MAY; at += w.x * w.y; }
        if ((was & MAY) != 0u) now |= MAY_WAS; if ((was & NEAR) != 0u) now |= NEAR_WAS; if ((was & NEAR_WAS) != 0u) now |= NEAR_OLD; if ((was & (AGREE | DIFFER)) == AGREE) now |= min(was / RESTS + 1u, 4u) * RESTS; tile[i] = now; return;
    }
    for (int y = max(t.y - 1, 0); y <= min(t.y + 1, n.y - 1); y++) for (int x = max(t.x - 1, 0); x <= min(t.x + 1, n.x - 1); x++) if ((tile[x + y * n.x] & MET) != 0u) { atomicOr(tile[i], NEAR); return; }
}
