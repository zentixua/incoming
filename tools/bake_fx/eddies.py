# /// script
# requires-python = ">=3.10"
# dependencies = ["numpy", "scipy", "numba", "pillow"]
# ///
"""The eddies of a rising ball of hot gas, for the matter engine (mod/matter, eddies.glsl): uv run tools/bake_fx/eddies.py <out folder> [cells across]

A ball of hot gas that rises draws in air and widens as it goes, and stays like itself (Turner 1957). So it is solved in its own measure: lengths over its
radius, speeds over its rise, time as radii risen; the box goes with it and widens with it. Incompressible flow, MacCormack advection (Selle 2008), pressure by
Fourier. After two radii its eddies are as strong as they will be. What is written is the motion less that of the ring round the axis, which the engine's own
law gives: eddies.png, FRAMES frames EVERY radii apart, SIDE^3 places over +-REACH radii, red, green and blue for east, up and south, 128 for still air and 255 for MOST rises; a row is one layer of one z; the
last frames turn into those before the first, so it goes round without a seam. Beside it ball.png: the ball itself, to look at. Three minutes on four cores for 144.
"""
import sys
from pathlib import Path

import numpy as np
import scipy.fft as fft
from numba import njit, prange
from PIL import Image
from scipy.ndimage import gaussian_filter, map_coordinates

SIDE, FRAMES, EVERY, REACH, MOST = 32, 28, 0.2, 1.6, 2.0    # as eddies.glsl reads them
BEGINS, TURNS_OVER = 2.4, 6       # radii risen at the first frame, and how many frames the seam takes
BOX = 5.2                         # radii
WARM = 0.25                       # what is still the ball, of its own heat
SIZE = 0.66                       # its smoke's mean distance from the axis, radii, of a ball whose outline is one radius


@njit(fastmath=True, inline="always")
def between(f, x, y, z, n):
    x, y, z = min(max(x, 0.0), n - 1.001), min(max(y, 0.0), n - 1.001), min(max(z, 0.0), n - 1.001)
    i, j, k = int(x), int(y), int(z)
    a, b, c = x - i, y - j, z - k
    p = (f[i, j, k], f[i, j, k + 1], f[i, j + 1, k], f[i, j + 1, k + 1], f[i + 1, j, k], f[i + 1, j, k + 1], f[i + 1, j + 1, k], f[i + 1, j + 1, k + 1])
    v = (1 - a) * ((1 - b) * ((1 - c) * p[0] + c * p[1]) + b * ((1 - c) * p[2] + c * p[3])) + a * ((1 - b) * ((1 - c) * p[4] + c * p[5]) + b * ((1 - c) * p[6] + c * p[7]))
    return v, min(p), max(p)


@njit(parallel=True, fastmath=True)
def carried(f, u, widens, dt, h):
    n = f.shape[0]
    o, low, high = np.empty_like(f), np.empty_like(f), np.empty_like(f)
    for i in prange(n):
        for j in range(n):
            for k in range(n):
                x, y, z = (i + 0.5) * h - BOX / 2, (j + 0.5) * h - BOX / 2, (k + 0.5) * h - BOX / 2
                o[i, j, k], low[i, j, k], high[i, j, k] = between(f, i - (u[0, i, j, k] - widens * x) * dt / h, j - (u[1, i, j, k] - widens * y) * dt / h, k - (u[2, i, j, k] - widens * z) * dt / h, n)
    return o, low, high


def maccormack(f, u, widens, dt, h):
    there, low, high = carried(f, u, widens, dt, h)
    return np.clip(there + 0.5 * (f - carried(there, u, widens, -dt, h)[0]), low, high)


def solve(n, frames):
    """The ball's motion at each frame's time, over +-REACH, and pictures of it."""
    h = BOX / n
    at = (np.arange(n) + 0.5) * h - BOX / 2
    x, y, z = np.meshgrid(at, at, at, indexing="ij")
    kx, kz = 2 * np.pi * np.fft.fftfreq(n, h), 2 * np.pi * np.fft.rfftfreq(n, h)
    k = np.stack(np.broadcast_arrays(kx[:, None, None], kx[None, :, None], kz[None, None])).astype("f4")
    k2 = (k**2).sum(0)
    k2[0, 0, 0] = 1
    cut = np.exp(-((np.sqrt(k2) / (0.85 * np.pi / h)) ** 16)).astype("f4")

    def project(u):
        f = fft.rfftn(u, axes=(1, 2, 3), workers=-1)
        f = (f - k * ((k * f).sum(0) / k2)) * cut
        return fft.irfftn(f, s=(n,) * 3, axes=(1, 2, 3), workers=-1).astype("f4")

    wave = np.sqrt(k2) / (2 * np.pi)
    rough = fft.irfftn(fft.rfftn(np.random.default_rng(7).standard_normal((n, n, n)).astype("f4")) * np.where((wave > 0.5) & (wave < 5), 1 / wave, 0), s=(n,) * 3)
    warm = (1 / (1 + np.exp((np.sqrt(x**2 + y**2 + z**2) - 0.8 * (1 + 0.06 * rough / rough.std())) / (1.5 * h)))).astype("f4")
    u = np.zeros((3, n, n, n), "f4")
    rim = np.clip((np.maximum(np.maximum(abs(x), abs(y)), abs(z)) - (BOX / 2 - 0.4)) / 0.4, 0, 1).astype("f4")
    places = (np.arange(SIDE) + 0.5) / SIDE * 2 * REACH - REACH
    places = (np.stack(np.meshgrid(places, places, places, indexing="ij")) + BOX / 2) / h - 0.5
    t, widens, held, ahead, out, pictures = 0.0, 0.2, 1.2, 0.0, [], []     # ahead: how far it has gone past its box, less than a cell
    while len(out) < frames:
        dt = min(0.02, 0.9 * h, 1.8 * h / max(float(abs(u).max()), 1))
        next_ = np.stack([maccormack(u[a], u, widens, dt, h) for a in range(3)])
        warm = maccormack(warm, u, widens, dt, h)
        # lift is what makes it rise by one radius in one of time; its box follows its middle, and widens as it does; its heat is kept as strong as it began, for only the lift counts
        all_ = float(warm.sum())
        speed, middle, wide = float((warm * next_[1]).sum()) / all_, float((warm * y).sum()) / all_ - ahead, float(np.sqrt((warm * (x**2 + z**2)).sum() / all_))
        held = float(np.clip(held + dt * 6 * (1 - speed), 0.5, 12))
        lift = max(held + 12 * (1 - speed), 0)
        ahead += dt * (speed + 2 * middle)
        if t > 2:
            widens = float(np.clip(widens + dt * 0.6 * (wide - SIZE), 0.02, 0.35))
        if t > 1:
            warm = np.minimum(warm * (1 + dt * (1 - min(1.0, float(np.percentile(warm[warm > 0.1], 90))))), 1)
        next_[1] += dt * lift * warm
        next_ *= 1 - np.minimum(1, dt * 8 * rim)
        warm *= 1 - np.minimum(1, dt * 8 * rim)
        u = project(next_)
        t += dt
        # it crosses the cells, and the box goes after it by whole ones: in a box that rose at its speed its front stood on one row of them for good and was cut level there
        if ahead >= h:
            ahead -= h
            u, warm = np.roll(u, -1, axis=2), np.roll(warm, -1, axis=1)
            u[:, :, -1], warm[:, -1] = 0, 0
        if t >= BEGINS + len(out) * EVERY:
            there = places + np.array([0, ahead / h, 0])[:, None, None, None]
            blur = 0.5 * 2 * REACH / SIDE / h      # no finer than the places it is kept at
            out.append(np.stack([map_coordinates(gaussian_filter(q, blur), there, order=1) for q in (*u, warm)] + [map_coordinates(q, there, order=1) for q in u]))
            print(f"{t:.2f} radii: rises at {speed:.2f}, middle {middle:+.2f}, wide {wide:.2f}, widens {widens:.2f}, fastest {abs(u).max():.1f}", flush=True)
            if len(out) % 4 == 1:
                pictures.append(seen(warm))
    return np.stack(out), pictures


def seen(warm):
    """From the side, lit from the upper left."""
    solid = warm > WARM
    deep = np.argmax(solid, axis=2)
    i, j = np.indices(deep.shape)
    n = -np.stack([q[i, j, deep] for q in np.gradient(gaussian_filter(warm, 1.0))])
    n /= np.linalg.norm(n, axis=0) + 1e-6
    lit = np.where(solid.any(axis=2), 0.2 + 0.8 * np.clip(-0.55 * n[0] + 0.6 * n[1] - 0.55 * n[2], 0, 1), 0)
    return Image.fromarray((np.flipud(lit.T) * 255).astype("u1")).resize((480, 480), Image.BICUBIC)


def eddies(motion):
    """
    Less the ring's own motion, the mean round the axis; none under the cloud, where its stem is, nor at the edge of the box. What is smaller than the places they are kept at is lost there, and the large ones are
    given its strength: by themselves they were a third too weak, and it took them twice the way to break the cloud up.
    """
    at = (np.arange(SIDE) + 0.5) / SIDE * 2 * REACH - REACH
    x, y, z = np.meshgrid(at, at, at, indexing="ij")
    r = np.maximum(np.hypot(x, z), 1e-3)
    ring = np.broadcast_to((r / (2 * REACH / SIDE)).astype(int) * SIDE + np.arange(SIDE)[None, :, None], r.shape).ravel()
    count = np.maximum(np.bincount(ring), 1)
    smooth = lambda a, b, v: (lambda q: q * q * (3 - 2 * q))(np.clip((v - a) / (b - a), 0, 1))
    here = smooth(-1.1, -0.3, y) * (1 - smooth(1.25, 1.55, np.sqrt(r**2 + y**2)))
    def less(u):
        way = [(u[0] * x + u[2] * z) / r, u[1], (u[2] * x - u[0] * z) / r]
        return np.stack([q - (np.bincount(ring, q.ravel()) / count)[ring].reshape(q.shape) for q in way])

    ways, whole = np.stack([less(u) for u in motion[:, :3]]), np.stack([less(u) for u in motion[:, 4:]])
    ball = np.broadcast_to((motion[:, 3] > WARM)[:, None], ways.shape)
    lost = np.sqrt((whole[ball] ** 2).mean() / (ways[ball] ** 2).mean())
    print(f"the large ones made {lost:.2f} times stronger")
    out = []
    for way in ways * lost:
        out.append(here * np.stack([(way[0] * x - way[2] * z) / r, way[1], (way[0] * z + way[2] * x) / r]))
    return np.stack(out)


def main():
    out, n = Path(sys.argv[1]), int(sys.argv[2]) if len(sys.argv) > 2 else 144
    out.mkdir(parents=True, exist_ok=True)
    motion, pictures = solve(n, FRAMES + TURNS_OVER)
    sheet = Image.new("L", (480 * len(pictures), 480))
    for i, p in enumerate(pictures):
        sheet.paste(p, (480 * i, 0))
    sheet.save(out / "ball.png")
    all_ = eddies(motion)
    round_ = all_[:FRAMES].copy()
    for i in range(TURNS_OVER):       # the frames past the last go over into the first ones; two unlike motions are mixed so that their strength stays
        s = (i + 0.5) / TURNS_OVER * np.pi / 2
        round_[i] = np.sin(s) * all_[i] + np.cos(s) * all_[FRAMES + i]
    ball = motion[:FRAMES, 3] > WARM
    print(f"eddies in the ball: {np.sqrt((round_**2).mean(1))[ball].mean():.2f} of its rise a way; over {MOST}: {(abs(round_) > MOST).mean():.1e}")
    kept = np.clip(np.rint(round_ / MOST * 127), -127, 127).astype("i1")
    texels = kept.transpose(0, 4, 3, 2, 1).astype(int) + 128       # frame, z, y, x, way
    Image.fromarray(texels.astype("u1").reshape(FRAMES * SIDE, SIDE * SIDE, 3), "RGB").save(out / "eddies.png", optimize=True)


if __name__ == "__main__":
    main()
