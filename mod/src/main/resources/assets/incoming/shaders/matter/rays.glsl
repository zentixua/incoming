// Which pixels of the half-resolution picture get a ray in a frame. HALF: 0 every one; 1 every second, a chessboard that turns over each frame;
// 2 every fourth, the places of a square of four in turn | frame number.
uniform ivec2 HALF;
ivec2 turnOf() { int f = HALF.y & 3; return ivec2(f == 1 || f == 2, f == 1 || f == 3); }
bool rayed(ivec2 p) { if (HALF.x == 0) return true; if (HALF.x == 1) return ((p.x + p.y + HALF.y) & 1) == 0; return ((p - turnOf()) & 1) == ivec2(0); }
