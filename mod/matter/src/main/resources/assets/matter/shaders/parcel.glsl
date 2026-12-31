// The drawn lumps belong to the gas. It is made of parcels, balls some six cells wide that fill it as cells fill a leaf; each has a piece of the noise for all its life and goes with the gas at its middle as one body. So no
// lump is ever drawn into hair, and none is begun again: where the gas shears, parcels slide past each other; where it widens or comes in a new one stands in the gap and goes on with the piece of the nearest, so it is
// not seen to come; one that is squeezed to nothing is gone. A node knows the parcel it lies in (coords.csh). (Lagrangian texture advection, Yu, Neyret et al. 2010, on the engine's own nodes.)
// Two volumes of whole numbers, on one lattice for all nodes of a level, so that every copy of a parcel is the same to the last bit: W0 the way from the node to its middle, W1 its middle's place in the noise.
struct Parcel { vec3 p, l; float long_; bool is; };      // m; long_: how far its lumps are drawn along the height (drawn.glsl): the share of the height taken out
const float NEAR_P = 2048., FAR_P = 64.;                 // steps in a cell of the one and of the other: 16 cells to each side, and 1024 cells round, a whole number of the noise's tiles that such cells show
vec3 nearOf(vec4 w0, float u) { return (floor(w0.xyz * 65535. + .5) - 32768.) * u / NEAR_P; }
Parcel parcelOf(vec4 w0, vec4 w1, float u) { return Parcel(nearOf(w0, u), floor(w1.xyz * 65535. + .5) * u / FAR_P, w1.w, w0.w > .5); }
vec4 toNear(Parcel a, float u) { return vec4((floor(a.p * NEAR_P / u + .5) + 32768.1) / 65535., a.is ? 1. : 0.); }
vec4 toFar(Parcel a, float u) { return vec4((mod(floor(a.l * FAR_P / u + .5), 65536.) + .1) / 65535., a.long_); }
// From node m of brick b to node n of brick a, m, by whole numbers: places far from the origin have not the figures for it.
vec3 between(int a, ivec3 n, int b, ivec3 m) {
    vec3 u = CELL[br[a].org.w], v = CELL[br[b].org.w]; ivec3 i = br[a].org.xyz * 16 + 2 * n - 1, k = br[b].org.xyz * 16 + 2 * m - 1;
    return br[b].org.w >= br[a].org.w ? vec3(k * ivec3(v / u + .5) - i) * u : vec3(k - i * ivec3(u / v + .5)) * v;
}
// The same parcel for cells of another size: what the wider lattice cannot say of its piece its middle is moved by, and the lumps stay where they are.
Parcel recut(Parcel a, float u) { vec3 l = floor(a.l * FAR_P / u + .5) * u / FAR_P; a.p += l - a.l; a.l = l; return a; }
