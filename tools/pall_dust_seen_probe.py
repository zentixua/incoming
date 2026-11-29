# /// script
# dependencies = ["pyopengl", "numpy"]
# ///
"""The pall ray's early end behind the dust's DUST_SEEN_T depth (fx_pall.glsl PALL_DUST_SEEN) against the full ray (independent
review of #824, round 2, follow-up on 042427deb):

    uv run tools/pall_dust_seen_probe.py [checkout]

The early end may drop only what lies behind the depth where the dust lets DUST_SEEN_T through (PallDustSeen and the limit
texture's g). Fixture: the shipped general ray (fx_pall) on Mesa, a mushroom cap on every ray (total transmittance 0.08, its
matter between about 60 and 150 view blocks: the world placed at 150 already gives the full ray's 0.08), an empty pall whose
box runs 5000 blocks deep (its steps are long, as a real pall's are), the sky behind. With the dust's 10 % depth at 150, 300
and 1000, all of the cap's matter lies in front of it: the ray must be the full ray. Over 12/16/28 steps and 16 frames of
jitter, prints the largest transmittance change; exit 1 above 1e-4.

The test `reached > seenT` takes the end of the step just taken: a pall step that starts in front of the depth and ends behind
it ends the ray while mushroom (or smoke) samples between its start and the depth are still to come."""
import sys

import numpy as np

import dust_wall_contract_gl as h
from nuclear_volume_warmup_gl import defaults, volume

g = h.g
h.context()
size = h.size
h.target(size, size, [h.rgba])
empty = h.texture(*h.rgba, 64, 64, np.zeros((64, 64, 4), np.float32))
p = h.link("fx_pall")
g.glUseProgram(p)
defaults(p, "fx_pall")
for unit in range(12):
    h.bind(p, unit, empty)
for unit, sampler in enumerate(("PallNoise", "PallOpen", "SmokeGrid", "PallBall"), 12):
    volume(p, unit, sampler, 1)
g.glUniformMatrix4fv(h.loc(p, "InvViewProj"), 1, True, np.linalg.inv(h.projection))
g.glUniform4f(h.loc(p, "PallFroxel"), 8, 1, 0, 0)
for name in ("PallMin", "PallFireMin"):
    g.glUniform3f(h.loc(p, name), -1000, -20, -5000)
for name in ("PallMax", "PallFireMax"):
    g.glUniform3f(h.loc(p, name), 1000, 200, 0)
assert h.loc(p, "PallDustSeen") >= 0, "fx_pall has no PallDustSeen (a checkout before 042427deb)"


def draw(depth, seen, on, frame, steps):
    # the ray's scene: r the world's view depth (the sky), g the view depth where the dust lets DUST_SEEN_T through
    scene = h.texture(g.GL_RG32F, g.GL_RG, size, size, np.tile(np.array([depth, seen], np.float32), (size, size, 1)))
    table = np.zeros((5, 256, 4), np.float32)
    cap = table[0]
    cap[0] = (0, -80, -20, 1)
    cap[1] = (0, 0, 40, 30)
    cap[2] = (20, 20, 10, 40)
    cap[3] = (10, 10, 20, 20)
    cap[4] = (20, .08, 8, 2)
    cap[5] = (0.7, 0.6, 0.5, 0.3)
    cap[10] = (300, 0, 8, 8)
    cap[16] = (1, 1, 0, 0)
    mushrooms = h.texture(*h.rgba, 256, 5, table)
    pall = h.texture(*h.rgba, 1, 2, [(.03, 60, 0, 1), (0, 60, 0, 0)])
    g.glUseProgram(p)
    h.bind(p, 0, scene)
    h.bind(p, 7, mushrooms)
    h.bind(p, 1, pall)
    g.glUniform4f(h.loc(p, "PallFrame"), frame, steps, 1, 0)
    g.glUniform1f(h.loc(p, "PallDustSeen"), on)
    slot = np.array([(0, -80, -20, 800), (0, 0, 0, 1), (1, 0, .25, .75), (0.03, 64, 0, 0)], np.float32)
    g.glUniformMatrix4fv(h.loc(p, "PallSlot0"), 1, False, slot)
    h.quad(p)
    out = h.read(size, size).copy()
    g.glDeleteTextures([scene, mushrooms, pall])
    return out


full = draw(1e9, 1e9, 0, 2, 12)
at150 = draw(150, 1e9, 0, 2, 12)
print(f"cap on the ray: full ray T {full[6, 6, 3]:.4f}, world at 150 T {at150[6, 6, 3]:.4f} (its matter ends in front of 150)")
assert abs(full[6, 6, 3] - at150[6, 6, 3]) < 1e-3 and full[6, 6, 3] < 0.2
worst = 0.0
for seen in (150, 300, 1000):
    w = (0.0, None)
    for steps in (12, 16, 28):
        for frame in range(16):
            a = draw(1e9, 1e9, 0, frame, steps)
            b = draw(1e9, seen, 1, frame, steps)
            d = float(np.abs(b[..., 3] - a[..., 3]).max())
            if d > w[0]:
                w = (d, f"{steps} steps, frame {frame}: T {a[..., 3].min():.4f} -> {b[..., 3].max():.4f}")
    worst = max(worst, w[0])
    print(f"dust's 10 % depth at {seen}, behind all of the cap: largest |dT| against the full ray {w[0]:.4f}"
          + (f" ({w[1]})" if w[1] else ""))
ok = worst <= 1e-4
print("ok" if ok else "FAILED the early end drops matter in front of the dust's DUST_SEEN_T depth")
assert g.glGetError() == g.GL_NO_ERROR
sys.exit(0 if ok else 1)
