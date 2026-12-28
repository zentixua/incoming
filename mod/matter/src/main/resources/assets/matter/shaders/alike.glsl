// The same scene behind, or both see matter well before it, and the one that goes further meets hardly more: a ray that stopped at a chip in the air has only a part of the haze a ray beside it goes
// through, and joined they let the sky shine round every chip. a, x: distance of the matter and of the scene; ta, tx: what is left of the scene.
// The matter need only stand before the nearer of the two: held farther off it, smoke before the edge of the drawn land, whose ground has the sky's colour in the fog, was cut by a straight line.
const float HID = .12, SHORT_OF = .95;
// The share the one that goes further meets behind the other's end, at most: it lets so much less through. By that alone thin smoke, whose rows differ of themselves, was still cut; so where the two are near alike (NEAR_) the
// distance tells too: as that much lies past the end, it must see its matter so much further off. Not where they differ more: beside the corner of a wall one ray meets dust that the other has not before it at all.
const float NEAR_ = .25;
float pastEnd(vec2 a, float ta, vec2 x, float tx) {
    bool far_ = a.y > x.y; vec2 n = far_ ? x : a; float left = far_ ? ta : tx, more = far_ ? a.x - x.x : x.x - a.x, less = max(far_ ? tx - ta : ta - tx, 0.);
    return less > NEAR_ ? less : min(less, (1. - left) * max(more, 0.) / max(n.y - n.x, 1e-3));
}
bool hidden(vec2 a, float ta, vec2 x, float tx) { return max(a.x, x.x) <= SHORT_OF * min(a.y, x.y) && pastEnd(a, ta, x, tx) < HID; }
bool alike(vec2 a, float ta, vec2 x, float tx) { return abs(a.y - x.y) <= .08 * max(a.y, x.y) + .3 || hidden(a, ta, x, tx); }
