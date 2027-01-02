# /// script
# requires-python = ">=3.10"
# dependencies = ["numba", "numpy", "scipy"]
# ///
"""The smoke march's table of first steps: one byte a ray and frame, such that the join of rays (resolve.csh) averages it out best.

    uv run tools/gen_march_noise.py [--rays 32] [--frames 64] [--rounds 10] [--check]

Writes mod/matter/src/main/resources/assets/matter/noise/march.bin, frames of rays x rays bytes. --check measures the table and
today's formula on random profiles along a ray, through the same join, and writes nothing.

Written from the paper, no code of theirs: W. Donnelly, A. Wolfe, J. Buetepage, J. Valdes, "FAST: Filter-Adapted Spatio-Temporal
Sampling for Real-Time Rendering" (2024): samples are swapped while the squared error of the filtered picture, summed over test
functions, goes down. Ours are two things: the filter is the join's own, with its rays at every fourth pixel in turn, and the
test functions are periodic, for a march begun half a step later meets the same places but the first.
"""
import argparse
from pathlib import Path

import numpy as np
from numba import njit
from scipy import fft

OUT = Path(__file__).resolve().parent.parent / "mod/matter/src/main/resources/assets/matter/noise/march.bin"
TURNS = [(0, 0), (1, 1), (1, 0), (0, 1)]   # rays.glsl, turnOf: x, y by frame & 3
KEEP = 24                                  # MatterPicture.keep
WAVES = 6                                  # harmonics of the test functions
MOVING = .5                                # weight of one frame alone: in motion the past lies elsewhere


def lattice(table):
    """Every ray at its pixel of the half-resolution picture: t, y, x, and which pixels have one."""
    t, n, _ = table.shape
    full, has = np.zeros((t, 2 * n, 2 * n)), np.zeros((t, 2 * n, 2 * n))
    for f in range(t):
        x, y = TURNS[f & 3]
        full[f, y::2, x::2] = table[f]
        has[f, y::2, x::2] = 1
    return full, has


def window(n):
    """What a ray so many pixels off counts in one frame."""
    w = np.zeros((2 * n, 2 * n))
    for j in range(-2, 3):
        for i in range(-2, 3):
            w[j, i] = np.exp(-.7 * (i * i + j * j))
    return w / w.sum() * 4                 # a quarter of the pixels have a ray


def filters(t, n):
    """Spectra of the two joins: standing, a pixel's own rays and those beside over its past; moving, one frame."""
    w = window(n)
    still = np.zeros((t, 2 * n, 2 * n))
    fall = 1 - (1 + 3 * .25) / 4 / KEEP
    for f in range(4 * t):
        still[f % t] += fall ** f * .25 * w / KEEP
        still[f % t, 0, 0] += fall ** f * (1 - .25 * w[0, 0]) / KEEP
    still /= still.sum() / 4
    one = np.zeros_like(still)
    one[0] = w
    return fft.rfftn(still, workers=-1), fft.rfftn(one, workers=-1)


@njit(cache=True)
def descend(values, at, where, offs, push, near, tries, seed):
    """Swaps two rays' values wherever that lowers the error; each ray's pull is kept whole, so a trial costs nothing."""
    np.random.seed(seed)
    count, shape = len(at), near.shape
    pull, turned = np.zeros((count, WAVES), np.complex128), np.zeros((count, WAVES), np.complex128)
    for i in range(count):
        for h in range(WAVES):
            turned[i, h] = np.exp(2j * np.pi * (h + 1) * values[i])

    def spread(i, gain):
        for k in range(len(offs)):
            j = where[(at[i, 0] + offs[k, 0]) % shape[0], (at[i, 1] + offs[k, 1]) % shape[1], (at[i, 2] + offs[k, 2]) % shape[2]]
            if j >= 0:
                for h in range(WAVES):
                    pull[j, h] += gain[h] * push[k]

    for i in range(count):
        spread(i, turned[i])
    gone = 0
    for _ in range(tries * count):
        i, j = np.random.randint(count), np.random.randint(count)
        between = near[(at[i, 0] - at[j, 0]) % shape[0], (at[i, 1] - at[j, 1]) % shape[1], (at[i, 2] - at[j, 2]) % shape[2]]
        change = 0.
        for h in range(WAVES):
            g, p = turned[j, h] - turned[i, h], pull[i, h] - pull[j, h]
            change += 2 * (g.real * p.real + g.imag * p.imag + (g.real ** 2 + g.imag ** 2) * (near[0, 0, 0] - between)) / (h + 1) ** 2
        if change < -1e-9:
            gain = turned[j] - turned[i]
            spread(i, gain)
            spread(j, -gain)
            turned[i] += gain
            turned[j] -= gain
            values[i], values[j] = values[j], values[i]
            gone += 1
    return gone


def generate(t, n, rounds, seed=1):
    a, b = filters(t, n)
    _, has = lattice(np.zeros((t, n, n)))
    at = np.argwhere(has)
    where = np.full(has.shape, -1)
    where[tuple(at.T)] = np.arange(len(at))
    # from today's formula on, so that the table is never worse than it
    values = (np.argsort(np.argsort(lattice(today(t, n))[0][tuple(at.T)])) + .5) / len(at)
    power = abs(a) ** 2 / (abs(a) ** 2).mean() + MOVING * abs(b) ** 2 / (abs(b) ** 2).mean()
    near = fft.irfftn(power, has.shape)        # how much two rays so far apart are averaged together
    offs = np.argwhere(abs(near) > 1e-5 * near[0, 0, 0])
    for k in range(rounds):
        print(f"round {k}: {descend(values, at, where, offs, near[tuple(offs.T)], near, 200, seed + k)} swapped", flush=True)
    full = np.zeros(has.shape)
    full[tuple(at.T)] = values
    table = np.zeros((t, n, n))
    for f in range(t):
        x, y = TURNS[f & 3]
        table[f] = full[f, y::2, x::2]
    return np.minimum(table * 256, 255).astype(np.uint8)


def today(t, n):
    """march.csh: interleaved gradient noise, moved along each frame."""
    y, x = np.mgrid[0:n, 0:n]
    return np.stack([np.modf(52.9829189 * np.modf((x + 5.588238 * (f % 64)) * .06711056 + (y + 5.588238 * (f % 64)) * .00583715)[0])[0] for f in range(t)])


def check(table, seed=5):
    """Spread of what the join shows of random smoke marched from these first steps: standing and moving, in parts of the single ray's."""
    t, n, _ = table.shape
    rng, a, b, out = np.random.default_rng(seed), *filters(t, n), []
    for steps in (4, 8):
        errors = []
        for _ in range(24):
            c, w, d = rng.uniform(.2, 3.8, 5), rng.uniform(.15, .8, 5), rng.uniform(.1, 2, 5)
            s = (np.arange(4 * steps)[:, None] + table.reshape(1, -1)) / steps
            e = sum(d[k] * np.exp(-((s - c[k]) / w[k]) ** 2) for k in range(5))
            thick = e / steps
            T = np.exp(-np.cumsum(thick, 0))
            light = (np.concatenate([np.ones((1, T.shape[1])), T[:-1]]) - T) * (.5 + .5 * np.sin(3 * s + c[0]))
            v = light.sum(0)
            full, _ = lattice((v - v.mean()).reshape(t, n, n))
            spec = fft.rfftn(full, workers=-1)
            # of a picture of 2n x 2n x t: the still join sums to 4 over pixels of which a quarter have rays
            errors.append([fft.irfftn(spec * f, full.shape, workers=-1).std() / max(v.std(), 1e-9) for f in (a, b)])
        out.append(np.mean(errors, 0))
    return out


if __name__ == "__main__":
    p = argparse.ArgumentParser()
    p.add_argument("--rays", type=int, default=32)
    p.add_argument("--frames", type=int, default=64)
    p.add_argument("--rounds", type=int, default=10)
    p.add_argument("--check", action="store_true")
    a = p.parse_args()
    if a.check:
        made = np.fromfile(OUT, np.uint8).reshape(a.frames, a.rays, a.rays)
    else:
        made = generate(a.frames, a.rays, a.rounds)
        OUT.parent.mkdir(parents=True, exist_ok=True)
        made.tofile(OUT)
    random = np.random.default_rng(3).random(made.shape)
    for name, table in (("random", random), ("today", today(a.frames, 64)), ("made", (made + .5) / 256)):
        print(name, *(f"{s} steps: standing {e[0]:.4f} moving {e[1]:.4f};" for s, e in zip((4, 8), check(table))))
