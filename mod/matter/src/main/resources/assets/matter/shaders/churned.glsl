// The pattern of the eddies too small for the cells: a potential of waves l metres wide that goes with the gas and turns over at the pace of its size.
layout(binding = 4) uniform sampler3D CHURN;      // a potential whose curl is 1 in the mean, by waves of a fifth of the tile (Stir.churned)
uniform vec2 PART;                          // share of each of the two patterns; they take turns, for the gas draws out what it carries for long
uniform vec3 LAID_[2];                      // where in the tile each is laid
const float REF = 8.;
vec3 potential(vec3 x, vec3 d, float l, float turn, int k) {
    vec3 at = (x - d) / (5. * l) + LAID_[k] + l * .0137; return textureLod(CHURN, at, 0.).xyz * cos(turn) + textureLod(CHURN, at.yzx + .37, 0.).xyz * sin(turn);
}
// a, b: what the nodes carry (ride.csh); rel: l in cells. m
vec3 eddies_(vec3 x, vec4 a, vec4 b, float l, float rel) { float turn = b.w * pow(REF / rel, .667); return l * (PART.x * potential(x, a.xyz, l, turn, 0) + PART.y * potential(x, b.xyz, l, turn, 1)); }
