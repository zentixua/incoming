#include common
// One face, one openness. The bricks are read of the blocks at different times, the coarse ones last, and until then guessed from the surfaces: so two bricks side by side may know another ground, and finer cells have a street where the
// coarser ones round them have earth. A face that one side has open and the other shut is no way for the air, yet each side solved its own: air came out of the wall and went into it, and where a level ends the coarser one's
// pressure, which no flow of the finer cells could relieve, drove it faster at every step. So the faces on the sides of a brick are open only as far as both that share them know a way: of two bricks of a level the less open
// holds, and where the level ends one that is shut in the coarser cells is shut. It is written into the openness itself, so no pass has to ask. What the blocks say is kept, for it holds again once both have read them.
// Where both are read they say the same but for a room apart, whose air no coarser cell keeps. WHAT 0: keeps it, of the bricks just read; 1: the faces. AXIS: one after the other, for the low sides of a brick
// meet in cells whose faces lie in one texel, and of two groups that write it at once one would be lost.
layout(local_size_x = 64) in;               // two sides of 16 x 16 faces in two groups, four faces a word
layout(rgba8, binding = 0) uniform image3D A;
layout(rgba8, binding = 1) uniform image3D BODY;      // what the bodies take of it (solid.csh)
layout(rgba16f, binding = 2) uniform image3D V;
layout(std430, binding = 3) buffer Kept { uint kept[]; };       // a byte a face
uniform int WHAT, AXIS;
void main() {
    int side = 2 * AXIS + int(gl_WorkGroupID.x & 1u), b = list[OFS + int(gl_WorkGroupID.x >> 1)], a = side >> 1, high = side & 1, i = int(gl_LocalInvocationIndex), at = 64 * side + i; ivec3 e = ivec3(0); e[a] = 1;
    int n = br[b].nb[nbi(high == 1 ? e : -e)]; uint own = WHAT == 0 ? 0u : kept[384 * b + at], other = n < 0 || WHAT == 0 ? 0u : kept[384 * n + 64 * (side ^ 1) + i];
    if (WHAT == 1 && own == 0u) return;
    for (int k = 0; k < 4; k++) {
        ivec3 c = ivec3(0); c[a] = 16 * high; c[(a + 1) % 3] = 4 * i + k & 15; c[(a + 2) % 3] = i >> 2; ivec3 t = tex(b, c); vec4 o = imageLoad(A, t);
        if (WHAT == 0) { own |= uint(o[a] * 255. + .5) << 8 * k; continue; }
        uint is = own >> 8 * k & 255u; if (is == 0u) continue;
        if (n >= 0) is = min(is, other >> 8 * k & 255u);
        else if (br[b].par >= 0) {
            int d = br[b].par; vec3 p = upf(b, vec3(c - (1 - high) * e) + .5);      // the place past the face, in the finest cells there are
            if (locate(d, p)) { ivec3 q = tex(d, ivec3(floor(p)) + (1 - high) * e); if (imageLoad(A, q)[a] + imageLoad(BODY, q)[a] <= 0.) is = 0u; }
        }
        vec4 body = imageLoad(BODY, t); if (is == uint((o[a] + body[a]) * 255. + .5)) continue;
        o[a] = float(is) / 255.; body[a] = 0.; imageStore(A, t, o); imageStore(BODY, t, body);       // a body there takes its share again as it is drawn next, before the air is solved
        if (is == 0u) { vec4 u = imageLoad(V, t); u[a] = 0.; imageStore(V, t, u); }
    }
    if (WHAT == 0) kept[384 * b + at] = own;
}
