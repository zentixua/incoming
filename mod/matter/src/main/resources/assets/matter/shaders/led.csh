#include common
#include cells
#include vel
#include body
// How far the air of each cell is off the law of the clouds that rise as one ring, m/s to be made up in this step. The force takes its mean over a good part of the cloud (force.csh, `broad`): the coarser bricks have it.
layout(rgba16f, binding = 0) uniform image3D O;
uniform float MIXES;
#include roll
void main() {
    cell(); if (none()) return; vec3 h = CELL[br[bi].org.w]; ivec3 t = tex(bi, c); vec4 u = texelFetch(U, t, 0), a4 = whole(bi, t, texelFetch(A, t, 0)), o = vec4(0);
    for (int a = 0; a < 3; a++) { if (a4[a] <= 0. || only >= 0 && a != only) continue; vec3 x = vec3(c) + .5; x[a] -= .5; x = pos(bi, x); o[a] = led(x, a, u[a], mean(x, h, MIXES)[a]); }
    if (only >= 0) { vec4 w = imageLoad(O, t); w[only] = o[only]; o = w; }
    imageStore(O, t, o);
}
