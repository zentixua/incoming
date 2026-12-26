// The same scene behind, or both see matter well before it, and the one that goes further meets hardly more: a ray that stopped at a chip in the air has only a part of the haze a ray beside it goes
// through, and joined they let the sky shine round every chip. a, x: distance of the matter and of the scene; ta, tx: what is left of the scene.
const float HID = .12;
bool alike(vec2 a, float ta, vec2 x, float tx) {
    return abs(a.y - x.y) <= .08 * max(a.y, x.y) + .3 || max(a.x, x.x) <= .7 * min(a.y, x.y) && (a.y < x.y ? ta - tx : tx - ta) < HID;
}
