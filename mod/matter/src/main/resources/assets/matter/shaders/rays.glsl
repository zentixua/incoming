// Which pixels of the half-resolution picture get a ray in a frame. HALF: 0 every one; 1 every second, a chessboard that turns over each frame;
// 2 every fourth, the places of a square of four in turn | frame number.
uniform ivec2 HALF;
ivec2 turnOf() { int f = HALF.y & 3; return ivec2(f == 1 || f == 2, f == 1 || f == 3); }
bool rayed(ivec2 p) { if (HALF.x == 0) return true; if (HALF.x == 1) return ((p.x + p.y + HALF.y) & 1) == 0; return ((p - turnOf()) & 1) == ivec2(0); }
// A place among this frame's rays: neighbours differ by 1.
vec2 gridOf(ivec2 q) { return HALF.x == 2 ? vec2(q >> 1) : HALF.x == 1 ? vec2(q.x >> 1, q.y) : vec2(q); }
// Whether the ray of pixel q sees the later of the two solutions, whose share is given: even in space, and in time it changes sides by the golden ratio.
bool later(ivec2 q, float frame, float share) { return fract(52.9829189 * fract(dot(gridOf(q), vec2(.00583715, .06711056))) + .61803399 * frame) < share; }
