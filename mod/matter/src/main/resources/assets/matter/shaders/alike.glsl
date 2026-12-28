// The same scene behind, or both see matter well before it, and the one that goes further meets hardly more: a ray that stopped at a chip in the air has only a part of the haze a ray beside it goes
// through, and joined they let the sky shine round every chip. a, x: distance of the matter and of the scene; ta, tx: what is left of the scene.
// The matter need only stand before the nearer of the two: held farther off it (.7), smoke before the edge of the drawn land, whose ground has the sky's colour in the fog, was cut by a straight line. Where the two let unlike shares
// through it must stand off more (WELL): dust that hugs a wall, .85 to .98 of the way to it, ends with it, and beside its corner lay on the wall in dots. The tip of a puff so near before the land's edge says just the same,
// and still ends on that row.
const float HID = .12, SHORT_OF = .98, WELL = .8;
// The share the one that goes further meets behind the other's end, at most, where both meet the same before it: it lets so much less through, and as that much lies past the end, must see its matter so much further off. By the
// first alone thin smoke, whose rows differ of themselves, was still cut.
float pastEnd(vec2 a, float ta, vec2 x, float tx) {
    bool far_ = a.y > x.y; vec2 n = far_ ? x : a; float left = far_ ? ta : tx, more = far_ ? a.x - x.x : x.x - a.x;
    return min(max(far_ ? tx - ta : ta - tx, 0.), (1. - left) * max(more, 0.) / max(n.y - n.x, 1e-3));
}
bool hidden(vec2 a, float ta, vec2 x, float tx) { return max(a.x, x.x) <= mix(SHORT_OF, WELL, smoothstep(.1, .25, abs(ta - tx))) * min(a.y, x.y) && pastEnd(a, ta, x, tx) < HID; }
bool alike(vec2 a, float ta, vec2 x, float tx) { return abs(a.y - x.y) <= .08 * max(a.y, x.y) + .3 || hidden(a, ta, x, tx); }
