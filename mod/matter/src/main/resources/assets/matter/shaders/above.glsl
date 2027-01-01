// The parent's pressure at p. Ground has none: read with the air's, it would draw or push along the ground for good, and in a slit nothing holds that back.
// Past the brick's own cells the neighbour's are asked: the apron has what the level above guessed there, not what was found.
// none: all there that has air has not heard of changed blocks.
float level_(int b, vec3 p, out bool none) {
    none = false; bool late = false;
    vec3 s = p - .5; ivec3 i = ivec3(floor(s)); vec3 f = s - vec3(i); float sum = 0., all_ = 0.; bool air[8]; ivec3 at[8]; int n = 0; bool own = all(greaterThanEqual(i, ivec3(0))) && all(lessThan(i, ivec3(15)));
    for (int k = 0; k < 8; k++) { ivec3 c = i + oct(k); int d = b; if (!own) find(d, c); ivec3 t = tex(d, c); at[k] = t; air[k] = texelFetch(A, t, 0).w > 0.; if (air[k] && !own && unheard(d)) { air[k] = false; late = true; } if (air[k]) n++; }
    none = late && n == 0;
    if (own && n % 8 == 0) return textureLod(P, (vec3(br[b].base.xyz) + 1. + p) / SZ, 0.).x;
    for (int k = 0; k < 8; k++) if (air[k] || n == 0) { vec3 o = vec3(oct(k)), g = mix(1. - f, f, o); float w = g.x * g.y * g.z + (n < 8 ? 1e-6 : 0.); sum += w * texelFetch(P, at[k], 0).x; all_ += w; }
    return sum / all_;
}
// The same at the cell c of brick bi, from the nearest level over it that has heard of the blocks changed there; where none has, 0. A pocket that a level still held shut pushed the finer air, free by then, to 4000 m/s, and two thirds of a
// charge's soot were made in a step.
float above(int bi, ivec3 c) {
    vec3 p = vec3(c) + .5; int b = bi; float v = 0.; bool none = true;
    while (none) { p = upf(b, p); b = br[b].par; if (b < 0 || !locate(b, p)) return 0.; if (!unheard(b)) v = level_(b, p, none); }
    return v;
}
