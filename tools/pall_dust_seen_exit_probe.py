# /// script
# dependencies = ["pyopengl", "numpy"]
# ///
"""Scoped check of #824 (042427deb, 66cdc196e): the pall ray's end behind the dust's DUST_SEEN_T depth, on Mesa llvmpipe.

    uv run tools/pall_dust_seen_exit_probe.py

tools/pall_dust_seen_probe.py holds that the early end drops nothing in front of the depth. This probe holds the other
sides, on the same fixture (a cap on every ray, its matter between about 60 and 150 view blocks, total T 0.08), for the
general ray (fx_pall) and the single-burst ray (fx_pall_single, the cap from PallMushBody). The fixture's T along the ray:
1.00 at 60, 0.68 at 70, 0.35 at 80, 0.25 at 85, 0.18 at 90, 0.13 at 95, 0.09 at 100, 0.08 from 110 (the cap's matter ends
there, so a 10 % depth at 110 or beyond leaves nothing to drop):

1. the end fires: with the dust's 10 % depth inside the cap the ray ends early (T above the full ray's), else the change
   saves nothing and the probe above still passes;
2. it ends only once the ray's own T is under RAY_EXIT / DUST_SEEN_T = 0.2, and what it drops (light and T) is under 0.2,
   so behind dust that lets at most 0.1 through it reaches the eye under 0.02;
3. the single-burst program ends where the general one does (same T within 1e-4);
4. the composite's split of the rays at the dust's entry (fx_pall_composite mediumTo: the rays' light in the same ratio to
   opacity, then insertWall with the dust's T): the pixel's change against the full ray, with haze in front of the dust
   and the cap behind its entry. mediumTo's light per opacity is the whole ray's, so what the ray drops moves the medium
   drawn in front of the dust by its share of the ray's opacity, not under the dust's T. Printed, not failed: it is the
   approximation the composite already makes (the full ray's ratio includes matter the dust hides).
5. the dust's top silhouette, analytic (printed).
Exit 1 if 1-3 fail."""
import sys

import numpy as np

import dust_wall_contract_gl as h
from nuclear_volume_warmup_gl import defaults, volume

g = h.g
h.context()
size = h.size
h.target(size, size, [h.rgba])
empty = h.texture(*h.rgba, 64, 64, np.zeros((64, 64, 4), np.float32))
programs = {}
for name in ("fx_pall", "fx_pall_single"):
    p = h.link(name)
    programs[name] = p
    g.glUseProgram(p)
    defaults(p, name)
    for unit in range(12):
        h.bind(p, unit, empty)
    for unit, sampler in enumerate(("PallNoise", "PallOpen", "SmokeGrid", "PallBall"), 12):
        volume(p, unit, sampler, 1)
    g.glUniformMatrix4fv(h.loc(p, "InvViewProj"), 1, True, np.linalg.inv(h.projection))
    g.glUniform4f(h.loc(p, "PallFroxel"), 8, 1, 0, 0)
    for n in ("PallMin", "PallFireMin"):
        g.glUniform3f(h.loc(p, n), -1000, -20, -5000)
    for n in ("PallMax", "PallFireMax"):
        g.glUniform3f(h.loc(p, n), 1000, 200, 0)
    assert h.loc(p, "PallDustSeen") >= 0, name + " has no PallDustSeen"


def draw(name, depth, seen, on, frame, steps, haze=0.0):
    p = programs[name]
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
    pall = h.texture(*h.rgba, 1, 2, [(.03, 60, 0, 1), (haze, 60, 0, 0)])
    g.glUseProgram(p)
    h.bind(p, 0, scene)
    h.bind(p, 7, mushrooms)
    h.bind(p, 1, pall)
    if name == "fx_pall_single":
        g.glUniform4fv(h.loc(p, "PallMushBody[0]"), 20, cap[:20])
    g.glUniform4f(h.loc(p, "PallFrame"), frame, steps, 1, 0)
    g.glUniform1f(h.loc(p, "PallDustSeen"), on)
    slot = np.array([(0, -80, -20, 800), (0, 0, 0, 1), (1, 0, .25, .75), (0.03, 64, 0, 0)], np.float32)
    g.glUniformMatrix4fv(h.loc(p, "PallSlot0"), 1, False, slot)
    h.quad(p)
    out = h.read(size, size).copy()
    g.glDeleteTextures([scene, mushrooms, pall])
    return out


ok = True
c = size // 2
for haze in (0.0,):
    for seen in (85, 90, 95):
        fired = 0
        worst_drop = worst_single = 0.0
        exit_t = []
        for steps in (12, 28):
            for frame in range(8):
                full = draw("fx_pall", 1e9, 1e9, 0, frame, steps, haze)
                early = draw("fx_pall", 1e9, seen, 1, frame, steps, haze)
                single = draw("fx_pall_single", 1e9, seen, 1, frame, steps, haze)
                tf, te = full[c, c, 3], early[c, c, 3]
                if te > tf + 1e-3:
                    fired += 1
                    exit_t.append(float(te))
                worst_drop = max(worst_drop, float(np.abs(early[c, c] - full[c, c]).max()))
                worst_single = max(worst_single, float(np.abs(single[c, c, 3] - early[c, c, 3])))
        print(f"haze {haze}, dust's 10 % depth {seen}: early end on {fired}/16 draws, T at the end "
              f"{min(exit_t) if exit_t else float('nan'):.4f}-{max(exit_t) if exit_t else float('nan'):.4f}, "
              f"largest dropped |dRGBA| {worst_drop:.4f}, single vs general |dT| {worst_single:.2e}")
        ok &= fired > 0 and all(t < 0.2 for t in exit_t) and worst_drop < 0.2 and worst_single < 1e-4

# 4. the composite at the dust: entry at 70 view blocks (in front of most of the cap), the dust lets T_W through behind it
print("composite (mediumTo + insertWall, wallForeground off) with the dust's 10 % depth at 90, entry at 70:")
for haze in (0.0,):
    for tw in (0.1, 0.05):
        worst = 0.0
        for frame in range(8):
            full = draw("fx_pall", 1e9, 1e9, 0, frame, 28, haze)[c, c]
            early = draw("fx_pall", 1e9, 90, 1, frame, 28, haze)[c, c]
            # the medium in front of the entry, as mediumTo's noiseless depth: the ray ended at the entry
            front_t = draw("fx_pall", 70, 1e9, 0, frame, 28, haze)[c, c, 3]
            wall = np.array([0.35 * (1 - tw)] * 3 + [tw])
            pixels = []
            for rays in (full, early):
                tau = max(front_t, rays[3])
                entry_rgb = rays[:3] * np.clip((1 - tau) / max(1 - rays[3], 1e-4), 0, 1)
                entry = np.concatenate([np.minimum(entry_rgb, rays[:3]), [max(tau, rays[3])]])
                pixels.append(np.concatenate([wall[3] * rays[:3] + (1 - wall[3]) * entry[:3] + entry[3] * wall[:3],
                                              [rays[3] * wall[3]]]))
            worst = max(worst, float(np.abs(pixels[0] - pixels[1]).max()))
        print(f"  haze {haze}, dust T {tw}: largest pixel |dRGBA| full vs early {worst:.4f} (the ray's own bound: {0.2 * tw:.3f})")

# 5. the dust's silhouette against the sky (no depth edge, so the upsample mixes the four ray taps bilinearly): a ray tap
# whose dust lets under 0.1 through ended early, a full-resolution pixel beside it reads its own dust (transmittance T_w,
# the dust atlas at 1/div gathered bilinearly). That pixel shows what the tap dropped through its own T_w, not the tap's.
# Worst over the pixels between two ray taps (factor 2) for a dust ramp from 0.05 to 1 over one march pixel of div
# full-resolution pixels; the dropped share is the ray's own T at its end (under 0.2). Analytic, not failed: the rays' 2 %
# end at the dust (fx_dustwall_limit r) has the same edge with the whole of what lies behind.
for div in (4, 5, 6, 7):
    slope = 0.95 / div
    x = np.linspace(0, 2, 201)
    print(f"silhouette, dust divisor {div}: largest share of the dropped matter's light lost on screen "
          f"{float(np.max((1 - x / 2) * np.minimum(0.1 + slope * x, 1) * 0.2)):.3f}")

print("ok" if ok else "FAILED")
assert g.glGetError() == g.GL_NO_ERROR
sys.exit(0 if ok else 1)
