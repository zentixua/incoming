#!/usr/bin/env -S uv run --script
# /// script
# requires-python = ">=3.11"
# dependencies = [
#     "numpy>=1.26",
#     "pillow>=10",
# ]
# ///
"""Effect particle textures (sparks, flash, shock ring, ash) drawn in code; fixed seed.

  uv run tools/gen_particles.py   → mod/src/main/resources/assets/incoming/textures/fx/particle/…

  spark       — 16×16 light point (spark, stretched along velocity), flash — soft 64×64 flash (core and halo, no rays:
                rays are a lens defect, not seen by the eye), ring — 128×128 shock-wave ring (dust strip, ragged edges);
  ../halo — 64×64 halo; color premultiplied by opacity, drawn additively. (The effects layer renders the exhaust jet
  with model light, render/PlumeRenderer: it has no image.)
  flake, paper — 16×16 ash flakes and a charred paper scrap (ash after the nuclear wave, client/nuclear/NukeAsh):
                uneven spot and rectangle with a dark ragged edge; separate generator (old files unchanged).
                Only these: `uv run tools/gen_particles.py ash`.
  ../../far/disc — 32×32 soft-edged disc (projectile body, distant fireball and flash), ../../far/glow — 64×64 Gaussian
  halo (glint and veil around the flash and fireball, glow on clouds: broad soft light
  without a core; a jet's strip uses the middle row); white, vertex supplies color and brightness.
The effects layer puts particles, disc and halo on its own atlas with smoothing and mipmaps
(client/fx/layer/FxAtlas).
Requires Pillow and numpy.
"""
import os
import sys

import numpy as np
from PIL import Image, ImageFilter

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
OUT = os.path.join(ROOT, "mod", "src", "main", "resources", "assets", "incoming", "textures", "fx", "particle")
rng = np.random.default_rng(1945)


def save(arr_rgb, alpha, name):
    img = Image.fromarray(np.uint8(np.clip(np.dstack([arr_rgb, alpha]), 0, 1) * 255 + 0.5), "RGBA")
    path = os.path.normpath(os.path.join(OUT, name + ".png"))
    os.makedirs(os.path.dirname(path), exist_ok=True)
    img.save(path)


def fbm(n, octaves=5, base=4):
    """Seamless fractal noise: sum of octaves of smooth noise (random lattice interpolation)."""
    out = np.zeros((n, n))
    amp, total = 1.0, 0.0
    for o in range(octaves):
        cells = base * 2 ** o
        grid = rng.random((cells + 1, cells + 1))
        grid[-1, :] = grid[0, :]
        grid[:, -1] = grid[:, 0]
        x = np.linspace(0, cells, n, endpoint=False)
        i = x.astype(int)
        f = x - i
        f = f * f * (3 - 2 * f)
        a = grid[np.ix_(i, i)]
        b = grid[np.ix_(i, i + 1)]
        c = grid[np.ix_(i + 1, i)]
        d = grid[np.ix_(i + 1, i + 1)]
        fy, fx = np.meshgrid(f, f, indexing="ij")
        out += amp * ((a * (1 - fx) + b * fx) * (1 - fy) + (c * (1 - fx) + d * fx) * fy)
        total += amp
        amp *= 0.5
    return out / total


def smooth(e0, e1, x):
    s = np.clip((x - e0) / (e1 - e0), 0, 1)
    return s * s * (3 - 2 * s)


def blobs(n, count, spread, size):
    """Cauliflower: the main lump and the bumps around it are the density of billows."""
    v, u = np.meshgrid(np.linspace(-1, 1, n), np.linspace(-1, 1, n), indexing="ij")
    d = np.exp(-(u ** 2 + v ** 2) / (2 * 0.38 ** 2))
    for _ in range(count):
        a, r = rng.uniform(0, 2 * np.pi), rng.uniform(0.15, spread)
        sg = rng.uniform(size * 0.6, size)
        d += rng.uniform(0.45, 0.9) * np.exp(-((u - r * np.cos(a)) ** 2 + (v - r * np.sin(a)) ** 2) / (2 * sg ** 2))
    edge = smooth(0.0, 0.25, 0.97 - np.hypot(u, v))
    return d / d.max() * edge, u, v


def blur(a, radius):
    """Gaussian blur (via Pillow) - removes the “seed” of small noise."""
    img = Image.fromarray(np.uint8(np.clip(a, 0, 1) * 255))
    return np.asarray(img.filter(ImageFilter.GaussianBlur(radius)), dtype=float) / 255


def smoke(n=64):
    """Generator consumption only (smoke is volume matter, no sprite): billows of smoke and 4 stage: illuminated from above-left, shadow below, edges in shreds; towards the last stage there is a sparse haze."""
    d, u, v = blobs(n, rng.integers(7, 12), 0.5, 0.26)
    detail = fbm(n, 4, 3)
    dens = blur(d * (0.7 + 0.45 * detail), 1.2)
    gy, gx = np.gradient(blur(dens, 1.6))
    # light from above-left: slopes facing the light are brighter; bottom billows in its own shadow
    lit = (gy * 0.8 + gx * 0.45) * n / 3
    # internal "heads of cabbage" billows: average noise in brightness, without small seeds
    lum = blur(np.clip(0.8 + 0.3 * lit - 0.14 * np.clip(v, 0, 1) + 0.28 * (blur(detail, 1.5) - 0.5), 0.45, 1.0), 0.8)
    frames = []
    for k in range(4):
        thr = 0.04 + 0.09 * k
        erode = dens - thr * (0.6 + 0.8 * fbm(n, 3, 4))
        alpha = blur(smooth(0.0, 0.5 + 0.1 * k, erode), 0.8) * (0.95 - 0.1 * k)
        frames.append((np.dstack([lum] * 3), alpha))
    return frames


def fire(n=64):
    """billows of flame: temperature by density - white core, yellow, orange, red torn edges."""
    d, u, v = blobs(n, rng.integers(6, 10), 0.45, 0.24)
    turb = fbm(n, 5, 4)
    t = np.clip(d * (0.4 + 0.9 * turb) * 1.25, 0, 1)
    stops = [(0.0, (0.35, 0.04, 0.0)), (0.25, (0.75, 0.16, 0.02)), (0.5, (1.0, 0.45, 0.06)),
             (0.72, (1.0, 0.75, 0.25)), (0.9, (1.0, 0.95, 0.7)), (1.0, (1.0, 1.0, 0.95))]
    rgb = np.dstack([np.interp(t, [p for p, _ in stops], [c[i] for _, c in stops]) for i in range(3)])
    alpha = smooth(0.08, 0.35, t)
    return rgb, alpha


def spark(n=16):
    v, u = np.meshgrid(np.linspace(-1, 1, n), np.linspace(-1, 1, n), indexing="ij")
    r = np.hypot(u, v)
    a = np.clip(np.exp(-(r / 0.28) ** 2) + 0.35 * np.exp(-(r / 0.7) ** 2), 0, 1) * smooth(0, 0.15, 1 - r)
    return np.ones((n, n, 3)), a / a.max()


def flash(n=64):
    """Flash: blinding core and halo, towards the edge - zero without a step."""
    v, u = np.meshgrid(np.linspace(-1, 1, n), np.linspace(-1, 1, n), indexing="ij")
    r = np.hypot(u, v)
    a = (0.75 * np.exp(-(r / 0.12) ** 2) + 0.45 * np.exp(-(r / 0.45) ** 2)) * smooth(0, 0.2, 1 - r)
    return np.ones((n, n, 3)), np.clip(a / a.max(), 0, 1)


def ring(n=128):
    """Shock wave ring: a dusty strip around the circumference, the inner edge is clear, the outer edge is torn."""
    v, u = np.meshgrid(np.linspace(-1, 1, n), np.linspace(-1, 1, n), indexing="ij")
    r = np.hypot(u, v)
    noise = fbm(n, 5, 6)
    band = smooth(0.62, 0.8, r + 0.08 * (noise - 0.5)) * smooth(0.0, 0.14, 0.98 - r - 0.1 * noise)
    alpha = band * (0.55 + 0.6 * noise)
    lum = 0.82 + 0.18 * noise
    return np.dstack([lum] * 3), np.clip(alpha, 0, 1)


def halo(n=64):
    v, u = np.meshgrid(np.linspace(-1, 1, n), np.linspace(-1, 1, n), indexing="ij")
    r = np.hypot(u, v)
    a = (0.7 * np.exp(-(r / 0.2) ** 2) + 0.3 * np.exp(-(r / 0.55) ** 2)) * smooth(0, 0.2, 1 - r)
    a = a / a.max()
    return np.dstack([a] * 3), a


def far_disc(n=32):
    """Circle: solid up to half-size 0,85, edge up to 1 (smooth edge a pixel or two at any size)."""
    v, u = np.meshgrid(np.linspace(-1, 1, n), np.linspace(-1, 1, n), indexing="ij")
    r = np.hypot(u, v)
    return np.ones((n, n, 3)), smooth(0, 0.15, 1 - r)


def far_glow(n=64):
    """Halo: exp(−(r/0,42)²), to the edge of the square - zero without a step."""
    v, u = np.meshgrid(np.linspace(-1, 1, n), np.linspace(-1, 1, n), indexing="ij")
    r = np.hypot(u, v)
    a = np.exp(-(r / 0.42) ** 2) * smooth(0, 0.25, 1 - r)
    return np.ones((n, n, 3)), a / a.max()


# ---------------------------------------------------------------- ash and paper (own generator: old files do not change)

ash_rng = np.random.default_rng(1946)


def flake(n=16):
    """Ash flakes: an uneven gray spot with a ragged edge, lighter in the middle."""
    v, u = np.meshgrid(np.linspace(-1, 1, n), np.linspace(-1, 1, n), indexing="ij")
    ang = np.arctan2(v, u)
    wobble = sum(ash_rng.uniform(0.05, 0.14) * np.cos(k * ang + ash_rng.uniform(0, 2 * np.pi)) for k in (2, 3, 5))
    r = np.hypot(u * 1.15, v) / (0.72 + wobble)
    alpha = smooth(1.0, 0.75, r)
    lum = 0.78 + 0.2 * smooth(1.0, 0.0, r) + 0.06 * (ash_rng.random((n, n)) - 0.5)
    return np.dstack([lum] * 3), alpha


def paper(n=16):
    """A piece of paper: a light rectangle, the edge burned - darker and torn."""
    v, u = np.meshgrid(np.linspace(-1, 1, n), np.linspace(-1, 1, n), indexing="ij")
    edge = np.maximum(np.abs(u) / 0.9, np.abs(v) / 0.62) + 0.12 * (ash_rng.random((n, n)) - 0.5)
    alpha = smooth(1.02, 0.9, edge)
    burnt = smooth(0.62, 0.95, edge)
    lum = 0.95 - 0.7 * burnt
    rgb = np.dstack([lum, lum * 0.97, lum * 0.9])
    return rgb, alpha


def veil(n=64):
    """Fine dust let go from a crack: a thin wisp drawn out downwards, denser at its head below, no edge anywhere (client/nuclear/GroundTremble)."""
    global rng
    rng = np.random.default_rng(1947)
    v, u = np.meshgrid(np.linspace(-1, 1, n), np.linspace(-1, 1, n), indexing="ij")
    wide = 0.16 + 0.2 * smooth(-0.9, 0.7, v)
    sway = 0.14 * np.sin(2.1 * v + 0.6)
    body = np.exp(-((u - sway) ** 2) / (2 * wide ** 2)) * smooth(-0.95, -0.1, v) * smooth(0.95, 0.35, v)
    alpha = blur(body * (0.15 + 1.3 * smooth(0.3, 0.75, fbm(n, 3, 4))), 1.1)
    # nothing is left at the border: the layer cuts what is under a tenth close to the eye
    alpha *= smooth(1.0, 0.72, np.maximum(np.abs(u), np.abs(v)))
    return np.ones((n, n, 3)), alpha / alpha.max()


if __name__ == "__main__":
    if sys.argv[1:] == ["veil"]:
        save(*veil(), "veil")
        print("ok")
        sys.exit(0)
    if sys.argv[1:] == ["ash"]:
        save(*flake(), "flake")
        save(*paper(), "paper")
        print("ok")
        sys.exit(0)
    # the smoke billows and static flame sprites are no textures (smoke is volume matter; fire particles play baked flame frames,
    # tools/bake_fx flame-vdb): their generator consumption keeps the textures after them
    for i in range(4):
        smoke()
    for i in range(8):
        fire()
    save(*spark(), "spark")
    save(*flash(), "flash")
    save(*ring(), "ring")
    save(*halo(), "../halo")
    save(*far_disc(), "../../far/disc")
    save(*far_glow(), "../../far/glow")
    save(*flake(), "flake")
    save(*paper(), "paper")
    save(*veil(), "veil")
    print("ok")
