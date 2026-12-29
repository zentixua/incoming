// The account of soot and fine dust since the air was clean (MatterEngine, Leaving): terms of two words each, one number in 2^-13 m2. What waves lifted; then of soot, then of fine dust: settled and laid down, passed into the world's haze,
// gone over a border no brick was beside; last what the sources gave, soot and fine dust.
#ifndef ACCOUNT
#define ACCOUNT 3
#endif
layout(std430, binding = ACCOUNT) buffer Account { uint account[18]; };
// Adds square metres to the term at a word; at: another number each time, for the rounding by chance.
void tell(int term, float m, uvec3 at) {
    if (!(m > 0.)) return; float w = floor(m / 524288.); uint n = uint((m - w * 524288.) * 8192. + rnd(at)), l = atomicAdd(account[term], n), up = uint(w) + (l + n < l ? 1u : 0u); if (up > 0u) atomicAdd(account[term + 1], up);
}
