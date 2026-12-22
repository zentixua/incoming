// A ray through the nested bricks: from brick to brick by their own links, over whole eighths that hold nothing.
layout(std430, binding = 5) readonly buffer Seen { uint seen[]; };     // densest matter of each eighth of a brick, as float bits
// The finest brick at p of level L or coarser; b is the brick before (-1 at the start) and comes back as a brick around p.
// lo, size: the eighth the ray is in; false where it holds nothing.
#ifdef OLDWALK
bool walk(vec3 p, int L, float faint, inout int b, out int l, out vec3 lo, out vec3 size) {
    l = 7;
    for (int i = 0; i < 9; i++) {
        if (b < 0) { b = brickAt(7, p); READ(1); break; }
        l = br[b].org.w; if (l >= L && ivec3(floor(p / (CELL[l] * 16.))) == br[b].org.xyz) break;
        b = br[b].par; l = 7;
    }
    if (b < 0) { size = CELL[7] * 16.; lo = floor(p / size) * size; return false; }
    for (int i = 0; i < 8; i++) {
        size = CELL[l] * 8.; vec3 f = floor(p / size); lo = f * size; ivec3 o = ivec3(f) - br[b].org.xyz * 2;
        if (uintBitsToFloat(seen[b * 8 + o.x + 2 * o.y + 4 * o.z]) * CELL[l].x < faint) return false;
        if (l <= L) return true;
        if (RAT[l - 1].y < 1.5) o.y = 0;
        int c = br[b].child[o.x + 2 * o.y + 4 * o.z];
        if (c < 0) return true;
        b = c; l -= 1;
    }
    return true;
}
#else
bool walk(vec3 p, int L, float faint, inout int b, out int l, out vec3 lo, out vec3 size) {
    int k = b; vec3 g = vec3(0); l = 7; bool in_ = false;            // g: the place in the brick, 0..1
    for (int i = 0; i < 8 && k >= 0 && !in_; i++) {
        l = br[k].org.w; g = p / (CELL[l] * 16.) - vec3(br[k].org.xyz);
        in_ = l >= L && min(g.x, min(g.y, g.z)) >= 0. && max(g.x, max(g.y, g.z)) < 1.; if (!in_) k = br[k].par;
    }
    if (!in_) { l = 7; k = brickAt(7, p); READ(1); if (k < 0) { b = k; size = CELL[7] * 16.; lo = floor(p / size) * size; return false; } g = p / (CELL[7] * 16.) - vec3(br[k].org.xyz); }
    bool holds = true;
    for (int i = 0; i < 8; i++) {
        ivec3 o = ivec3(greaterThanEqual(g, vec3(.5))); size = CELL[l] * 8.; lo = (vec3(br[k].org.xyz * 2) + vec3(o)) * size;
        if (uintBitsToFloat(seen[k * 8 + o.x + 2 * o.y + 4 * o.z]) * CELL[l].x < faint) { holds = false; break; }
        if (l <= L) break;
        g.xz = g.xz * 2. - vec2(o.xz); if (RAT[l - 1].y < 1.5) { o.y = 0; } else { g.y = g.y * 2. - float(o.y); }
        int c = br[k].child[o.x + 2 * o.y + 4 * o.z]; if (c < 0) break;
        k = c; l -= 1;
    }
    b = k; return holds;
}
#endif
// Where the ray leaves the eighth, by its three far faces and the way t it has come. A face at or behind t is passed already: hundreds
// of metres from the origin a millimetre along a face rounds back onto it, and the ray would leave the same eighth for ever.
float ahead(vec3 ex, float t) { ex += vec3(lessThanEqual(ex, vec3(t))) * 1e9; return min(ex.x, min(ex.y, ex.z)); }
