// The same scene behind, or both see matter well before it.
bool alike(vec2 a, vec2 x) { return abs(a.y - x.y) <= .08 * max(a.y, x.y) + .3 || max(a.x, x.x) <= .7 * min(a.y, x.y); }
