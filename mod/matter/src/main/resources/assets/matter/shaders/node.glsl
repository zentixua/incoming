// What the picture needs about the gas, on nodes two cells apart: 10^3 a brick with the apron, node q at cell corner 2 q - 1.
ivec3 nodeTexel(int b, ivec3 q) { return br[b].base.xyz / 18 * 10 + q; }
vec3 nodeAt(int b, vec3 c) { return (vec3(br[b].base.xyz / 18 * 10) + .5 + (c + 1.) * .5) / (SZ / 18. * 10.); }   // c: cells of brick b
// The picture holds two solutions, the time shown lies between them (MatterPicture): a volume it keeps has two halves in z, one for each. The half's
// first node, and a place 0..1 in one half as the whole volume knows it; high: 0 or 1.
ivec3 inHalf(ivec3 t, int high) { return t + ivec3(0, 0, high * int(SZ.z / 18. * 10. + .5)); }
vec3 halfAt(vec3 t, int high) { return vec3(t.xy, (t.z + float(high)) * .5); }
