# /// script
# dependencies = ["pyopengl", "numpy"]
# ///
"""The near volume's medium pass on the frame a floor rung changes the cell width (independent review of #824, round 2):

    uv run tools/pall_froxel_tile_change_probe.py

PallPass.volume keeps the previous medium volume (Sampler0) at its own cell width and remakes the one the frame writes at the
new width. fx_pall_froxel takes its own atlas layout (cells per slice tile, the slice of each texel) from
textureSize(Sampler0): on that frame from the previous, differently sized atlas. Each texel of the new atlas then holds the
cell and slice of the old layout, and the composite, the sums and the next frame's history read it in the new one.

Fixture: a 96 x 64 frame, an old atlas whose every slice tile holds its slice index (red), PrevViewProj = this frame's view
(a still camera), the current point's share 0 (PallFroxelFrame.z): each written texel is exactly the old volume reprojected,
red = the slice it reads (within one slice: the point's place in its slice). A correct pass writes, at texel (x, y) of the new
atlas, the slice of the new layout, (y / cellsY) * 8 + x / cellsX. Prints the share of texels off by more than one slice for
8 -> 11 px (rung 8 -> 9 at HIGH), 11 -> 8 px (9 -> 8) and the control 8 -> 8; exit 1 when a crossing has any."""
import sys

import numpy as np

import dust_wall_contract_gl as h
import nuclear_volume_warmup_gl as w

g = h.g
W, H, COLUMNS, SLICES = 96, 64, 8, 64

h.context()
program = h.link("fx_pall_froxel")
g.glUseProgram(program)
w.defaults(program, "fx_pall_froxel")
for unit, sampler in enumerate(("PallNoise", "PallOpen", "SmokeGrid", "PallBall"), 12):
    w.volume(program, unit, sampler, 1)
empty = h.texture(*h.rgba, 4, 4, np.zeros((4, 4, 4), np.float32))
for unit in range(12):
    h.bind(program, unit, empty)
# blue noise 0 everywhere (Sampler2, 64 x 64): every cell's point at the same place in it, j = fract(PallFrame.x * R3)
h.bind(program, 2, h.texture(*h.rgba, 64, 64, np.zeros((64, 64, 4), np.float32)))
JITTER = np.modf(np.array([0.8191725, 0.6710436]))[0]
inverse = np.linalg.inv(h.projection.astype(np.float64)).astype(np.float32)
g.glUniformMatrix4fv(h.loc(program, "InvViewProj"), 1, True, inverse)
g.glUniformMatrix4fv(h.loc(program, "PrevViewProj"), 1, True, h.projection)
g.glUniform3f(h.loc(program, "PallForward"), 0, 0, -1)


def cells(tile):
    return -(-W // tile), -(-H // tile)


def atlas_of(tile):
    cx, cy = cells(tile)
    return cx * COLUMNS, cy * (SLICES // COLUMNS)


def slice_map(tile):
    cx, cy = cells(tile)
    aw, ah = atlas_of(tile)
    y, x = np.mgrid[0:ah, 0:aw]
    return (y // cy) * COLUMNS + x // cx


def crossing(old, new):
    aw, ah = atlas_of(old)
    data = np.zeros((ah, aw, 4), np.float32)
    data[..., 0] = slice_map(old)
    data[..., 3] = 0.5
    before = h.texture(g.GL_RGBA16F, g.GL_RGBA, aw, ah, data)
    g.glActiveTexture(g.GL_TEXTURE0)
    g.glBindTexture(g.GL_TEXTURE_2D, before)
    g.glTexParameteri(g.GL_TEXTURE_2D, g.GL_TEXTURE_MIN_FILTER, g.GL_LINEAR)
    g.glTexParameteri(g.GL_TEXTURE_2D, g.GL_TEXTURE_MAG_FILTER, g.GL_LINEAR)
    g.glUniform1i(h.loc(program, "Sampler0"), 0)
    nw, nh = atlas_of(new)
    h.target(nw, nh, [h.rgba])
    # PallPass: PallFroxel (tile, near, far, every), PallFroxelFrame (w, h, share, past), PallReproject.w the old width
    g.glUniform4f(h.loc(program, "PallFroxel"), new, 1, 256, 1)
    g.glUniform4f(h.loc(program, "PallFroxelFrame"), W, H, 0, 1)
    g.glUniform4f(h.loc(program, "PallReproject"), 0, 0, 0, old)
    g.glUniform4f(h.loc(program, "PallFrame"), 1, 28, 2, 0)
    h.quad(program)
    out = h.read(nw, nh)
    assert g.glGetError() == g.GL_NO_ERROR
    expected = slice_map(new)
    # slice 0's point sits at the eye (no previous place), and a last column's or row's point past the frame's edge has none
    # either (a wider cell's point beyond the frame: no history in steady state too); judge the reprojected ones
    cx, cy = cells(new)
    y, x = np.mgrid[0:nh, 0:nw]
    inside = ((x % cx + JITTER[0]) * new < W) & ((y % cy + JITTER[1]) * new < H)
    judged = (expected > 0) & inside
    wrong = (np.abs(out[..., 0] - expected) > 1.0) & judged
    share = wrong.sum() / judged.sum()
    print(f"cells {old} -> {new} px: old atlas {aw}x{ah}, new {nw}x{nh}; texels off by more than one slice: "
          f"{wrong.sum()} of {judged.sum()} ({100 * share:.1f} %); e.g. texel (40, 30) reads slice {out[30, 40, 0]:.2f}, "
          f"its own is {expected[30, 40]}")
    return share


control = crossing(8, 8)
up, down = crossing(8, 11), crossing(11, 8)
ok = control == 0 and up == 0 and down == 0
print("ok" if ok else "FAILED the medium pass writes the new cell width's layout on the crossing frame")
sys.exit(0 if ok else 1)
