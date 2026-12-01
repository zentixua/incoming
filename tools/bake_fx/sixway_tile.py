"""Tileable six-way light maps cut from the interior of a simulated cloud: a smoke-tube section and an edge-free haze.

  blender --background --factory-startup --python tools/bake_fx/sixway_tile.py -- <out folder> --vdb <folder>
          --mode strip|haze --kind <name> --frames a,b,… [--period H] [--blend L] [--tau T] [--depth D] [--radius R]
          [--albedo W] [--g G]

Writes <out>/<kind>/<side>_<frame>.npy (RGBA float32, rows = z from the top, columns = x) and meta.json, read by
`pack_plume.py --tile`. Light, view and the six suns are those of sixway_np.py (single scattering with the
Henyey–Greenstein phase plus four octaves of multiple scattering, orthographic view along +y).

Each frame takes a box of the cloud's cap: its centre follows the density centroid above the ground dust (z > 25
voxels), smoothed over the picked frames by a quadratic fit so consecutive frames are continuous. A box is made periodic
by an overlap crossfade: the source is H + L voxels long, and P(z) = V(z)·s + V(z + H)·(1 − s) with s rising smoothly
from 0 to 1 over the first L voxels, so P at the top of the period continues exactly into its bottom without repeating
any slice. The deviation from the mean is divided by sqrt(s² + (1 − s)²): two uncorrelated fields mixed half and half
keep the contrast of one. Light crossing a periodic axis is computed on three periods stacked and the middle one kept,
so the light maps match at the seam too.

- strip: a vertical smoke-tube section, periodic along z (period H), seen from the side. Density is multiplied by a
  soft radial window in x/y round the box axis whose radius R·H is displaced by the box's own large billows (the
  density blurred over 8 voxels, as a z-score): the silhouette is a round tube with a billowy edge that fades out well
  inside the tile's left and right edges.
- haze: periodic along x and z (period H), a slab D voxels deep along the view through the cap's interior: no
  silhouette edge, for a veil card seen from inside smoke and wide thin haze.
Every frame has one optical depth: the median projected optical depth over the silhouette (strip) or the whole tile
(haze) is --tau; opacity and colour belong to the mod.
"""
import glob, json, math, os, re, resource, sys
import numpy as np

argv = sys.argv[sys.argv.index("--") + 1:]
OUT = os.path.abspath(argv[0])
arg = lambda k, d=None: argv[argv.index(k) + 1] if k in argv else d
SRC, MODE = arg("--vdb"), arg("--mode", "strip")
KIND = arg("--kind", MODE)
PICKS = [int(x) for x in arg("--frames").split(",")]
H = int(arg("--period", 96 if MODE == "strip" else 80))
L = int(arg("--blend", H // 2))
TAU = float(arg("--tau", 12 if MODE == "strip" else 1.5))
DEPTH = int(arg("--depth", 48))
RADIUS = float(arg("--radius", 0.27))
ALBEDO, G = float(arg("--albedo", 0.55)), float(arg("--g", 0.55))
GROUND = 25  # voxels: the ground dust layer under the cap, left out of the centroid
OCTAVES, A, B, C = 4, 0.3, 0.5, 0.5  # sixway_np.py
LIGHTS = {"right": (-1, 0, 0), "left": (1, 0, 0), "top": (0, 0, -1), "bottom": (0, 0, 1), "front": (0, 1, 0), "back": (0, -1, 0)}
VIEW = np.array([0, -1, 0])


def hg(g, cos):
    return (1 - g * g) / (4 * math.pi * (1 + g * g - 2 * g * cos) ** 1.5)


def optical_to(sig, d):
    """Optical depth from the light's entry side to each voxel centre along direction d (axis-aligned)."""
    ax = int(np.nonzero(d)[0][0])
    s = sig if d[ax] > 0 else np.flip(sig, ax)
    t = np.cumsum(s, axis=ax) - 0.5 * s
    return t if d[ax] > 0 else np.flip(t, ax)


def read(path):
    import openvdb
    d = openvdb.read(path, "density")
    a, b = d.evalActiveVoxelBoundingBox()
    arr = np.zeros((b[0] - a[0] + 1, b[1] - a[1] + 1, b[2] - a[2] + 1), np.float32)
    d.copyToArray(arr, ijk=a)
    return np.array(a), np.maximum(arr, 0)


def cut(a, arr, lo, shape):
    """The box [lo, lo + shape) of a frame, zero outside the frame's data."""
    out = np.zeros(shape, np.float32)
    s0 = np.maximum(lo, a)
    s1 = np.minimum(lo + np.array(shape), a + np.array(arr.shape))
    if np.all(s1 > s0):
        out[tuple(slice(p - q, r - q) for p, q, r in zip(s0, lo, s1))] = arr[tuple(slice(p - q, r - q) for p, q, r in zip(s0, a, s1))]
    return out


def periodic(v, ax):
    """Overlap crossfade along axis ax: length H + L → period H (module docstring)."""
    v = np.moveaxis(v, ax, 0)
    t = np.clip((np.arange(H) + 0.5) / L, 0, 1)
    s = (0.5 - 0.5 * np.cos(math.pi * t)).reshape((-1,) + (1,) * (v.ndim - 1))
    m = float(v.mean())
    p = m + ((v[:H] - m) * s + (v[L:L + H] - m) * (1 - s)) / np.sqrt(s * s + (1 - s) ** 2)
    return np.moveaxis(np.maximum(p, 0), 0, ax)


def blur(v, r, wrap_axes=()):
    """Three passes of a (2r+1) box per axis (≈ Gaussian, σ = r), wrapping along periodic axes."""
    for ax in range(v.ndim):
        for _ in range(3):
            pad = [(0, 0)] * v.ndim
            pad[ax] = (r + 1, r)
            c = np.cumsum(np.pad(v, pad, mode="wrap" if ax in wrap_axes else "edge"), axis=ax)
            n = v.shape[ax]
            v = (np.take(c, range(2 * r + 1, 2 * r + 1 + n), axis=ax) - np.take(c, range(0, n), axis=ax)) / (2 * r + 1)
    return v


def light(sig, wrap_axes):
    """Six-way radiance and opacity of a density box (x, y, z) → {side: image rows = z from the top, columns = x}."""
    tview = np.exp(-optical_to(sig, np.array([0, 1, 0])))
    alpha = 1 - np.exp(-sig.sum(axis=1))
    out = {}
    for name, dl in LIGHTS.items():
        dl = np.array(dl)
        ax = int(np.nonzero(dl)[0][0])
        if ax in wrap_axes:  # three periods stacked, the middle one kept: light enters through a whole period
            n = sig.shape[ax]
            tl = np.take(optical_to(np.concatenate([sig] * 3, axis=ax), dl), range(n, 2 * n), axis=ax)
        else:
            tl = optical_to(sig, dl)
        cos = float(np.dot(dl, VIEW))
        src = np.zeros_like(sig)
        for k in range(OCTAVES):
            src += (A ** k) * hg(G * C ** k, cos) * np.exp(-(B ** k) * tl)
        del tl
        rad = (ALBEDO * sig * src * tview).sum(axis=1) * 4 * math.pi * 0.25  # sixway_np.py's measure
        img = np.stack([rad, rad, rad, alpha], -1)
        out[name] = np.transpose(img, (1, 0, 2))[::-1].astype(np.float32)
    return out


def main():
    files = sorted(glob.glob(os.path.join(SRC, "*.vdb")), key=lambda f: int(re.findall(r"(\d+)\.vdb$", f)[0]))
    os.makedirs(os.path.join(OUT, KIND), exist_ok=True)
    cents = []
    for i in PICKS:
        a, arr = read(files[i - 1])
        z0 = max(GROUND - a[2], 0)
        w = arr[:, :, z0:]
        idx = np.indices(w.shape, dtype=np.float32)
        m = float(w.sum())
        cents.append([float((idx[k] * w).sum()) / m + a[k] + (z0 if k == 2 else 0) for k in range(3)])
        del arr, w, idx
    cents = np.array(cents)
    fit = np.stack([np.polyval(np.polyfit(PICKS, cents[:, k], min(2, len(PICKS) - 1)), PICKS) for k in range(3)], 1)
    span = H + L
    if MODE == "strip":
        shape = (H, H, span)
        wrap = (2,)
    else:
        shape = (span, DEPTH, span)
        wrap = (0, 2)
    sigmas, boxes = [], []
    for i, c in zip(PICKS, fit):
        a, arr = read(files[i - 1])
        lo = np.round(c - np.array(shape) / 2).astype(int)
        lo[2] = max(lo[2], 0)
        v = cut(a, arr, lo, shape)
        del arr
        for ax in wrap:
            v = periodic(v, ax)
        if MODE == "strip":
            # soft round window displaced by the box's own large billows
            big = blur(v, 8, wrap_axes=(2,))
            zs = (big - big.mean()) / max(float(big.std()), 1e-6)
            del big
            x = np.arange(H) - (H - 1) / 2
            r = np.hypot(x[:, None], x[None, :])[:, :, None]
            r0 = RADIUS * H
            edge = r0 * (1 + 0.35 * np.clip(zs, -2, 2) / 2)
            wnd = np.clip((edge - r) / (0.35 * r0) + 0.5, 0, 1)
            wnd = wnd * wnd * (3 - 2 * wnd)
            v = v * wnd
            del zs, wnd
        proj = v.sum(axis=1)
        sil = proj > 0.05 * proj.max() if MODE == "strip" else np.ones_like(proj, bool)
        k = TAU / float(np.median(proj[sil]))
        maps = light(v * k, wrap)
        for name, img in maps.items():
            np.save(os.path.join(OUT, KIND, f"{name}_{i:03d}.npy"), img)
        sigmas.append(round(k, 5))
        boxes.append(lo.tolist())
        print("sixway_tile", MODE, "frame", i, "box", lo.tolist(), "sigma", round(k, 4), flush=True)
        del v, maps
    with open(os.path.join(OUT, KIND, "meta.json"), "w") as f:
        json.dump({"source": SRC, "picks": PICKS, "tau": TAU, "view": "side", "mode": MODE, "period": H, "blend": L,
                   "depth": DEPTH if MODE == "haze" else H, "radius": RADIUS if MODE == "strip" else None,
                   "tile_u": MODE == "haze", "tile_v": True, "albedo": ALBEDO, "g": G, "renderer": "sixway_tile",
                   "box_lo": boxes, "sigma": sigmas}, f)
    print("sixway_tile peak RSS MB", resource.getrusage(resource.RUSAGE_SELF).ru_maxrss // 1024, flush=True)


main()
